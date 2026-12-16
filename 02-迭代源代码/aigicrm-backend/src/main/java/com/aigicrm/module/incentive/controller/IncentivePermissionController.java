package com.aigicrm.module.incentive.controller;

import com.aigicrm.common.Result;
import com.aigicrm.common.BusinessException;
import com.aigicrm.module.incentive.service.IncentiveService;
import com.aigicrm.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 激励授权面板（2026-08-16 授权表化）：
 * 由"载体角色绑定"（2026-08-14 M1）改为"用户级授权表 biz_incentive_grant"——
 * "激励-分享可见/激励-全量查看"不是角色概念，激励专项授权（看分享/看全部/编辑/删除）
 * 按人勾选存储，判定由 IncentiveService 查表完成（不走全局权限码/缓存）。
 * 权限码 incentive:view-shared/view-all/manage 已废弃（菜单行保留仅作字典存档）。
 */
@RestController
@RequestMapping("/api/incentive/permission")
@RequiredArgsConstructor
public class IncentivePermissionController {

    private final JdbcTemplate jdbc;
    private final IncentiveService incentiveService;
    // 【2026-11-03 权限中心 B2】授权变更记 sys_rule_version(审计时间线; 走 service, 控制器不依赖 mapper)
    private final com.aigicrm.module.system.service.SysRuleVersionService ruleVersionService;
    // 【11-08 修复清单5】授权保存同步写 sys_audit_log(操作人审计; 与 LOGIN_SUCCESS 同一 service/mapper, 旁路失败不阻断)
    private final com.aigicrm.security.SecurityAuditService securityAuditService;
    /** 【P4.2 2026-11-27】授权写点推进权限版本；单测可缺省（可选依赖走 setter 注入，Sonar S6813）。 */
    private com.aigicrm.common.auth.PermEpochService permEpochService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setPermEpochService(com.aigicrm.common.auth.PermEpochService permEpochService) {
        this.permEpochService = permEpochService;
    }

    /**
     * 激励授权面板列表：所有存在专项授权记录的用户及其四个开关
     *
     * 【需求】系统设置→激励专项权限 表格数据源
     * 【方法】biz_incentive_grant JOIN sys_user，按 user_id 排序
     * 【业务规则】仅 system:config:view 权限可看；无授权记录的用户不出现
     * （默认语义由 Service 处理，无需逐人列行）
     * 【参数】无
     * 【返回】[{id=userId, userId, username, realName, canViewShared, canViewAll, canEdit, canDelete}]
     * 【注意】只读
     * 【PR-01 P1-05 2026-09-18】非平台管理员仅返回当前集团成员（sys_user 非租户表，
     * 原生 SQL 必须显式套集团边界）；无集团归属返回空集。grant/revoke 本就仅超管可操作。
     */
    @PreAuthorize("hasAuthority('system:config:view')")
    @GetMapping("/list")
    public Result<List<Map<String, Object>>> list() {
        String base = "SELECT g.user_id AS id, g.user_id AS userId, u.username, u.real_name AS realName, " +
            "g.can_view_shared AS canViewShared, g.can_view_all AS canViewAll, " +
            "g.can_edit AS canEdit, g.can_delete AS canDelete " +
            "FROM biz_incentive_grant g " +
            "JOIN sys_user u ON u.id = g.user_id AND u.deleted = 0 ";
        Long g = com.aigicrm.common.scope.GroupScopeUtil.currentGroupOrNull();
        if (g == null) return Result.ok(List.of());
        List<Long> inGroup = com.aigicrm.common.scope.GroupScopeUtil.userIdsInGroup(jdbc, g);
        if (inGroup.isEmpty()) return Result.ok(List.of());
        List<Object> args = new ArrayList<>(inGroup);
        String holders = String.join(",", Collections.nCopies(inGroup.size(), "?"));
        return Result.ok(jdbc.queryForList(
                base + "AND u.id IN (" + holders + ") ORDER BY g.user_id", args.toArray()));
    }

    /**
     * 批量授予激励专项权限（按人勾选四个开关）
     *
     * 【需求】激励授权面板"添加授权"：谁能看分享/看全部/编辑/删除他人记录
     * 【方法】对每个 userId upsert biz_incentive_grant 行（幂等）
     * 【业务规则】认「激励专项授权」(incentive:grant:manage)，不再认「系统配置编辑」——看全部 / 编辑 / 删除是敏感能力，
     *             原来跟着「系统配置编辑」走，那个码落到非超管角色（如销售总监）后可以给自己开（局部提权）；
     *             canViewShared 未传默认 1（开）。【INCENTIVE-SECOND-GATE-DELTA-20261216】
     * 【参数】body: userIds[] 或 userId；canViewShared/canViewAll/canEdit/canDelete (0/1)
     * 【返回】无
     * 【注意】表驱动判定实时生效，无需清权限缓存
     */
    @PreAuthorize("hasAuthority('incentive:grant:manage')")
    @PostMapping("/grant")
    public Result<Void> grant(@RequestBody Map<String, Object> body) {
        int canViewShared = toInt(body.get("canViewShared"), 1);
        int canViewAll = toInt(body.get("canViewAll"), 0);
        int canEdit = toInt(body.get("canEdit"), 0);
        int canDelete = toInt(body.get("canDelete"), 0);
        java.util.List<Long> userIds = parseTargetUserIds(body);
        if (userIds.isEmpty()) throw new BusinessException("请选择要授权的人员或角色");

        Long operator = SecurityUtils.getCurrentUserId();
        String newFlags = canViewShared + "," + canViewAll + "," + canEdit + "," + canDelete;
        for (Long userId : userIds) {
            upsertGrant(userId, canViewShared, canViewAll, canEdit, canDelete, operator, newFlags);
        }
        markPermissionChanged();
        return Result.ok();
    }

    private java.util.List<Long> parseTargetUserIds(Map<String, Object> body) {
        java.util.List<Long> userIds = new java.util.ArrayList<>();
        Object uids = body.get("userIds");
        if (uids instanceof java.util.List && !((java.util.List<?>) uids).isEmpty()) {
            for (Object o : (java.util.List<?>) uids) {
                if (o != null) userIds.add(Long.valueOf(o.toString()));
            }
        } else if (body.get("userId") != null) {
            userIds.add(Long.valueOf(body.get("userId").toString()));
        }
        Object rids = body.get("roleIds");
        if (rids instanceof java.util.List) {
            for (Object o : (java.util.List<?>) rids) {
                if (o == null) continue;
                Long roleId = Long.valueOf(o.toString());
                userIds.addAll(jdbc.queryForList(
                        "SELECT ur.user_id FROM sys_user_role ur " +
                                "JOIN sys_role r ON r.id = ur.role_id " +
                                "JOIN sys_user u ON u.id = ur.user_id " +
                                "WHERE ur.role_id = ? AND r.status = 1 AND u.status = 1 AND u.deleted = 0",
                        Long.class, roleId));
            }
            userIds = new java.util.ArrayList<>(new java.util.LinkedHashSet<>(userIds));
        }
        return userIds;
    }

    private void upsertGrant(Long userId, int canViewShared, int canViewAll, int canEdit, int canDelete,
                             Long operator, String newFlags) {
        // 【B2 审计】旧值须在 upsert 前读(顺序不可颠倒)
        String oldFlags = null;
        var oldRows = jdbc.queryForList(
                "SELECT can_view_shared, can_view_all, can_edit, can_delete FROM biz_incentive_grant WHERE user_id = ?", userId);
        if (!oldRows.isEmpty()) {
            Map<String, Object> o = oldRows.get(0);
            oldFlags = o.get("can_view_shared") + "," + o.get("can_view_all") + "," + o.get("can_edit") + "," + o.get("can_delete");
        }
        jdbc.update("INSERT INTO biz_incentive_grant " +
                "(user_id, can_view_shared, can_view_all, can_edit, can_delete, updated_by) " +
                "VALUES (?,?,?,?,?,?) " +
                "ON DUPLICATE KEY UPDATE can_view_shared=VALUES(can_view_shared), " +
                "can_view_all=VALUES(can_view_all), can_edit=VALUES(can_edit), " +
                "can_delete=VALUES(can_delete), updated_by=VALUES(updated_by)",
                userId, canViewShared, canViewAll, canEdit, canDelete, operator);
        recordGrantVersion(userId, oldFlags, newFlags);
        // 【11-08 修复清单5】sys_audit_log 操作人审计留痕(INCENTIVE_GRANT_SAVE, 四 flag 终态 JSON)
        securityAuditService.incentiveGrantSaved(userId, canViewShared, canViewAll, canEdit, canDelete);
    }

    /**
     * 【2026-11-03 权限中心 B2】激励授权变更记 sys_rule_version(权限中心审计时间线消费)。
     * 无旧值=首次授予; 审计失败不阻断授权主流程(SysRuleVersionService.record 同口径)。
     */
    private void recordGrantVersion(Long userId, String oldFlags, String newFlags) {
        ruleVersionService.record("incentive_grant:" + userId, oldFlags, newFlags, "激励专项授权");
    }

    private int toInt(Object v, int defaultValue) {
        if (v instanceof Boolean) return (Boolean) v ? 1 : 0;
        if (v instanceof Number) return ((Number) v).intValue();
        return defaultValue;
    }

    /**
     * 撤销某人的全部激励专项授权（恢复默认：分享可见=开，其余=关）
     *
     * 【需求】激励授权面板"撤销"
     * 【方法】删除 biz_incentive_grant 行（无行=默认语义由 Service 处理）
     * 【业务规则】认「激励专项授权」(incentive:grant:manage)，与授权同一个码；撤销后该用户只能看本人记录+他人已分享记录
     * 【参数】id 即 userId（与 /list 的 id 契约一致）
     * 【返回】无
     * 【注意】表驱动判定实时生效
     */
    @PreAuthorize("hasAuthority('incentive:grant:manage')")
    @DeleteMapping("/{id}")
    public Result<Void> revoke(@PathVariable Long id) {
        // 【B2 审计】删除前读旧值; 无行时撤销幂等直接成功不记版本
        String oldFlags = null;
        var oldRows = jdbc.queryForList(
                "SELECT can_view_shared, can_view_all, can_edit, can_delete FROM biz_incentive_grant WHERE user_id = ?", id);
        if (!oldRows.isEmpty()) {
            Map<String, Object> o = oldRows.get(0);
            oldFlags = o.get("can_view_shared") + "," + o.get("can_view_all") + "," + o.get("can_edit") + "," + o.get("can_delete");
        }
        jdbc.update("DELETE FROM biz_incentive_grant WHERE user_id = ?", id);
        if (oldFlags != null) {
            recordGrantVersion(id, oldFlags, "默认(分享可见=开,其余=关)");
            markPermissionChanged();
        }
        return Result.ok();
    }

    /** 【P4.2】激励授权变更推进权限版本；事务提交后执行（无事务时立即）。 */
    private void markPermissionChanged() {
        if (permEpochService != null) {
            com.aigicrm.common.tx.AfterCommit.run(permEpochService::markChanged);
        }
    }

    /**
     * 当前登录人的激励专项权限自检（前端上传页/统计页判定按钮与数据范围）
     *
     * 【需求】前端知道当前用户 canViewAll/canViewShared/canEdit/canDelete
     * 【方法】复用 IncentiveService 的表驱动判定，与业务过滤口径完全一致
     * 【业务规则】admin 的 canViewAll/canEdit/canDelete 恒 true（isAdmin 兜底）
     * 【参数】无
     * 【返回】{canViewAll, canViewShared, canEdit, canDelete}
     * 【注意】无权限注解（登录即可自检）
     */
    @GetMapping("/check")
    public Result<Map<String, Boolean>> check() {
        Map<String, Boolean> result = new HashMap<>();
        result.put("canViewAll", incentiveService.canViewAll());
        result.put("canViewShared", incentiveService.canViewShared());
        result.put("canEdit", incentiveService.canEdit());
        result.put("canDelete", incentiveService.canDelete());
        return Result.ok(result);
    }
}
