package com.aigicrm.module.system.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.common.auth.PermEpochService;
import com.aigicrm.common.enums.DataScopeType;
import com.aigicrm.common.enums.RoleCode;
import com.aigicrm.security.PermissionCacheService;
import com.aigicrm.security.SecurityAuditService;
import com.aigicrm.security.SecurityUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 【PERM-CENTER-UNIFY-DELTA-20261228】权限中心统一保存 / 树 / 主体状态。
 *
 * 一个保存按钮 = 一个事务：
 *   校验（+ expectedEpoch 乐观锁）→ 写功能授权（ROLE: sys_role_menu；USER: sys_perm_grant USER 行）
 *   → 写/删数据范围（sys_perm_grant）→ evictAll（afterCommit 自动 epoch+1 / 清 Redis / 广播）
 *   → 受影响用户 perm_version+1 → 审计。
 * 单轨：范围只写 sys_perm_grant，不写 role_perm_scope。
 *
 * 【单集团前提锚注释】本服务用裸 JdbcTemplate 且硬编码 {@code tenant_id = 1}（与 MybatisPlusConfig 的单集团假设一致，
 * 见 docs/TECH_DEBT.md「单集团假设：开通第二集团前的阻断项」MG-4）；开通第二集团前必须把本文件全部
 * {@code tenant_id = 1} 裸 SQL 改为动态租户，不得沿用当前写法。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PermCenterGrantService {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Set<String> SCOPE_TYPES = Set.of(
            "SELF", "MY_TEAM", "MY_DIRECT_REPORTS", "ALL",
            "MY_DEPT", "MY_DEPT_SUB", "MY_PRIMARY_DEPT", "MY_PRIMARY_DEPT_SUB",
            "MY_OFFICE", "MY_OFFICE_SUB", "MY_REGION", "MY_REGION_SUB", "CUSTOM");
    /** 【2026-12-29 P0-1】数据范围档位宽松度排序（与 DataScopeType.rank() 同序：越小越宽），非超管不得授出比自身更宽的档位 */
    private static final Map<String, Integer> SCOPE_RANK = Map.ofEntries(
            Map.entry("ALL", 0), Map.entry("CUSTOM", 1),
            Map.entry("MY_REGION_SUB", 2), Map.entry("MY_REGION", 3),
            Map.entry("MY_OFFICE_SUB", 4), Map.entry("MY_OFFICE", 5),
            Map.entry("MY_DEPT_SUB", 6), Map.entry("MY_PRIMARY_DEPT_SUB", 6),
            Map.entry("MY_DEPT", 8), Map.entry("MY_PRIMARY_DEPT", 8),
            Map.entry("MY_TEAM", 9), Map.entry("MY_DIRECT_REPORTS", 10),
            Map.entry("SELF", 11));
    private static final Map<String, String> MODULE_LABELS = Map.ofEntries(
            Map.entry("customer", "客户管理"), Map.entry("file", "文件管理"),
            Map.entry("incentive", "四项激励"), Map.entry("fabushi", "法布施"),
            Map.entry("approval", "审批"), Map.entry("reminder", "提醒"),
            Map.entry("score", "学分管理"), Map.entry("sea", "公海管理"),
            Map.entry("system", "系统管理"), Map.entry("task", "任务"),
            Map.entry("statistics", "统计分析"), Map.entry("contact", "联系人"),
            Map.entry("finance", "财务"));

    private final JdbcTemplate jdbc;
    private final PermEpochService permEpochService;
    private final PermissionCacheService permissionCacheService;
    private final SecurityAuditService securityAuditService;

    // ==================== 统一保存 ====================

    @Transactional
    public Map<String, Object> saveGrant(Map<String, Object> req) {
        if (req == null) throw new BusinessException(400, "请求体不能为空");
        String subjectType = str(req.get("subjectType")).toUpperCase();
        String subjectKey = str(req.get("subjectKey"));
        if (!"ROLE".equals(subjectType) && !"USER".equals(subjectType)) {
            throw new BusinessException(400, "仅支持 ROLE / USER");
        }
        if (subjectKey.isEmpty()) throw new BusinessException(400, "缺少主体");
        List<String> grants = strList(req.get("grants"));
        List<String> revokes = strList(req.get("revokes"));
        List<Map<String, Object>> scopes = mapList(req.get("scopes"));
        List<String> scopeRemovals = strList(req.get("scopeRemovals"));

        // 【2026-12-29 P0-1】调用者权限校验（先于主体存在性/乐观锁）：分项鉴权 + 非超管授予上限（码子集/范围档位/不得动 admin 主体）
        assertCallerAllowed(subjectType, subjectKey, grants, revokes, scopes, scopeRemovals);

        // 【2026-12-29 P1】expectedEpoch 必填：原先缺省可跳过乐观锁。行锁内比对后在本事务内即自增 epoch，
        // 堵住「T1 提交后、afterCommit 的 markChanged 尚未执行，T2 拿旧 epoch 通过比对」的并发丢更新窗口；
        // afterCommit 的 markChanged 会再推进一次（双跳无害，WS 广播/清缓存照旧）。
        long expectedEpoch = longVal(req.get("expectedEpoch"), -1L);
        if (expectedEpoch <= 0) {
            throw new BusinessException(400, "缺少 expectedEpoch（请刷新页面后重试）");
        }
        Long dbEpoch = jdbc.queryForObject("SELECT epoch FROM sys_perm_epoch WHERE id = 1 FOR UPDATE", Long.class);
        if (dbEpoch == null) {
            throw new BusinessException(503, "权限版本表未就绪，请稍后重试");
        }
        if (dbEpoch != expectedEpoch) {
            throw new BusinessException(409, "配置已被他人修改，请刷新后重试");
        }
        jdbc.update("UPDATE sys_perm_epoch SET epoch = epoch + 1 WHERE id = 1");
        // 【2026-12-29 修复】本事务已自增一次 epoch，提交后收尾走 evictAllAfterEpochBump(newEpoch) 不再二次自增
        // （原 evictAll→afterCommit markChanged 会再 +1 → 一次保存 epoch 跳 2，响应里的 epoch 与库内差 1）
        long newEpoch = expectedEpoch + 1;

        Long roleId = null;
        if ("ROLE".equals(subjectType)) {
            List<Long> ids = jdbc.queryForList(
                    "SELECT id FROM sys_role WHERE role_code = ? AND status = 1", Long.class, subjectKey);
            roleId = ids.isEmpty() ? null : ids.get(0);
            if (roleId == null) throw new BusinessException(400, "角色不存在或已停用");
            if (isRoleInUseByOtherGroup(roleId)) throw new BusinessException(403, "无权操作其他集团的角色");
        } else {
            if (!subjectKey.matches("\\d+")) throw new BusinessException(400, "用户编号不合法");
            Integer n = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM sys_user WHERE id = ? AND deleted = 0", Integer.class, Long.valueOf(subjectKey));
            if (n == null || n == 0) throw new BusinessException(400, "用户不存在");
            // 【2026-12-29 P1】集团边界：非超管不得改其他集团人员的个人授权
            if (isUserInUseByOtherGroup(Long.valueOf(subjectKey))) throw new BusinessException(403, "无权操作其他集团的人员");
        }

        // 权限码必须存在（sys_action）；系统内部码（基础范围 / 法布施文件查看）由系统维护，授权树不展示也不可经统一保存修改
        Set<String> codes = new LinkedHashSet<>();
        codes.addAll(grants);
        codes.addAll(revokes);
        codes.addAll(scopeRemovals);
        for (Map<String, Object> sc : scopes) codes.add(str(sc.get("actionCode")));
        for (String code : codes) {
            if (PermMetaService.INTERNAL_CODES.contains(code)) {
                throw new BusinessException(400, "系统内部码不可在授权树修改: " + code);
            }
            Integer n = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM sys_action WHERE code = ? AND status = 1", Integer.class, code);
            if (n == null || n == 0) throw new BusinessException(400, "未知权限码: " + code);
        }

        // 【PERM-CENTER-UNIFY-DELTA-20261228】依赖码校验：新勾选的码若有 depends_on，依赖码必须在最终授予集合中
        java.util.Set<String> finalCodes = new LinkedHashSet<>(heldCodes(subjectType, subjectKey, roleId));
        finalCodes.removeAll(revokes);
        finalCodes.addAll(grants);
        for (String code : grants) {
            List<String> deps = List.of();
            try {
                deps = jdbc.queryForList("SELECT depends_on FROM sys_permission_meta WHERE code = ?", String.class, code);
            } catch (Exception ignore) { /* 元数据缺失不阻断 */ }
            for (String d : deps) {
                if (d == null || d.isBlank()) continue;
                for (String dep : d.split(",")) {
                    String depCode = dep.trim();
                    if (!depCode.isEmpty() && !finalCodes.contains(depCode)) {
                        throw new BusinessException(400, "需先勾选依赖权限码 " + depCode + "（授予 " + code + " 前）");
                    }
                }
            }
        }
        // 【2026-12-29 P2】取消父码时，依赖它的子码一并移除（PermissionDependencyRules + sys_permission_meta.depends_on
        // 同口径），避免留下「子码在、父码没」的孤儿授权
        java.util.Set<String> cascadeRevoked = cascadeDependents(finalCodes);
        if (!cascadeRevoked.isEmpty()) revokes.addAll(cascadeRevoked);

        // 【PERM-CENTER-UNIFY-DELTA-20261228】adminOnly 码仅系统管理员可授予
        for (String code : grants) {
            Integer ao = null;
            try {
                ao = jdbc.queryForObject("SELECT admin_only FROM sys_permission_meta WHERE code = ?", Integer.class, code);
            } catch (Exception ignore) { /* 元数据缺失不阻断 */ }
            if (ao != null && ao == 1 && !isAdminSubject(subjectType, subjectKey)) {
                throw new BusinessException(400, "权限码仅系统管理员可授予: " + code);
            }
        }

        // ---- 功能授权（ROLE: sys_role_menu；USER: sys_perm_grant 行）----
        if ("ROLE".equals(subjectType)) {
            for (String code : grants) {
                jdbc.update("INSERT INTO sys_role_menu (role_id, menu_id) "
                                + "SELECT ?, m.id FROM sys_menu m WHERE m.permission = ? "
                                + "AND NOT EXISTS (SELECT 1 FROM sys_role_menu rm WHERE rm.role_id = ? AND rm.menu_id = m.id)",
                        roleId, code, roleId);
                // 【2026-12-29 修复】补目录锚点行（menu_type=1 父目录，逐级向上找）：原 SQL 取的是
                // p.parent_id（目录的父节点，通常为 0）且只判父级是否目录，既插出 menu_id=0 垃圾行，
                // 又漏掉「按钮行 → 页面菜单(type2) → 目录(type1)」这种常见层级。
                addDirectoryAnchors(roleId, code);
                ensureRoleGrantRow(subjectKey, code, null);
            }
            for (String code : revokes) {
                jdbc.update("DELETE FROM sys_role_menu WHERE role_id = ? AND menu_id IN "
                        + "(SELECT id FROM sys_menu WHERE permission = ?)", roleId, code);
                jdbc.update("DELETE FROM sys_perm_grant WHERE tenant_id = 1 AND subject_type = 'ROLE' "
                        + "AND subject_id = ? AND action_code = ?", subjectKey, code);
            }
        } else {
            for (String code : grants) {
                // 【2026-12-29 修复】个人级动作授权：无论是否带数据范围语义都必须落 USER 行并标 grant_kind=ACTION
                // （原实现只对 scope_required=1 调 ensureRoleGrantRow 插行，随后 UPDATE grant_kind='ACTION' 匹配 0 行 →
                //  非范围码（菜单/按钮码）按用户页勾选保存返回 200 但不落行、不生效）
                ensureUserActionGrantRow(subjectKey, code);
            }
            for (String code : revokes) {
                jdbc.update("DELETE FROM sys_perm_grant WHERE tenant_id = 1 AND subject_type = 'USER' "
                        + "AND subject_id = ? AND action_code = ?", subjectKey, code);
            }
        }

        // ---- 数据范围 upsert ----
        for (Map<String, Object> sc : scopes) {
            String code = str(sc.get("actionCode"));
            // 【2026-12-29 Phase1】只有 TIER（独立档位）可写范围；FOLLOW/SPECIAL/NONE 在授权树不可单独配范围
            assertScopeSourceWritable(code);
            String scopeType = normalizeScopeType(str(sc.get("scopeType")));
            String anchor = str(sc.get("anchor")).toUpperCase();
            if (anchor.isEmpty()) anchor = "OWNER";
            if (scopeType == null) throw new BusinessException(400, "非法范围档位: " + str(sc.get("scopeType")));
            if (!"OWNER".equals(anchor) && !"ORG".equals(anchor)) throw new BusinessException(400, "非法锚点: " + anchor);
            Object cfgVal = sc.get("scopeConfig");
            String cfg = cfgVal == null ? null : (cfgVal instanceof String ? (String) cfgVal : toJson(cfgVal));
            if ("CUSTOM".equals(scopeType) && (cfg == null || cfg.isBlank() || "null".equals(cfg))) {
                throw new BusinessException(400, "自定义组织范围必须选择组织");
            }
            if (!"CUSTOM".equals(scopeType)) cfg = null;
            // 【2026-12-29 P1】自定义组织：解析并校验 orgId 存在且属于调用者可见集团
            if ("CUSTOM".equals(scopeType)) validateCustomOrgConfig(cfg);
            if ("ROLE".equals(subjectType)) {
                assertRoleHasCode(roleId, code);
                upsertGrant("ROLE", subjectKey, code, scopeType, cfg, anchor);
            } else {
                assertUserHasCode(subjectKey, code, grants);
                upsertGrant("USER", subjectKey, code, scopeType, cfg, anchor);
            }
        }

        // ---- 删除个人范围覆盖（回落角色）----
        // 【2026-12-29 修复】只删 grant_kind='SCOPE' 的范围覆盖行；个人级动作授权（ACTION）只能经 revokes 收回，
        // 否则「清除范围覆盖」会把同一行的个人功能授权一起删掉。
        if ("USER".equals(subjectType)) {
            for (String code : scopeRemovals) {
                jdbc.update("DELETE FROM sys_perm_grant WHERE tenant_id = 1 AND subject_type = 'USER' "
                        + "AND subject_id = ? AND action_code = ? AND grant_kind = 'SCOPE'", subjectKey, code);
            }
        }

        // ---- 版本 / 缓存 / 审计 ----
        // 【2026-12-29 修复】epoch 已在事务内自增（newEpoch），提交后只清缓存/内核缓存/广播，不再自增
        permissionCacheService.evictAllAfterEpochBump(newEpoch);
        // 【2026-12-29 修复】权限写点沿用旧轨不变量「每次范围保存全员 perm_version +1」（缓存漏清/Redis 写失败时的兜底自愈，
        // ScopeWritesBumpPermVersionIT 钉住）；单轨后原实现只 bump 受影响主体，漏掉兜底面。
        jdbc.update("UPDATE sys_user SET perm_version = perm_version + 1");
        securityAuditService.permissionChange("perm_center_save",
                "subject=" + subjectType + ":" + subjectKey + " grants=" + grants
                        + " revokes=" + revokes + " scopes=" + scopes.size()
                        + " scopeRemovals=" + scopeRemovals);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("saved", true);
        out.put("subjectType", subjectType);
        out.put("subjectKey", subjectKey);
        out.put("grants", grants);
        out.put("revokes", revokes);
        out.put("scopes", scopes.size());
        out.put("scopeRemovals", scopeRemovals);
        out.put("epoch", newEpoch);
        return out;
    }

    /**
     * 【2026-12-29 修复】给已授权主体补一行默认 grant（仅范围码 scope_required=1，默认 SELF；已有行不覆盖）。
     * 非范围码不落 sys_perm_grant（其 scope 语义恒为 ALL/no-op，落行只会制造噪音并挡住动作项删除）。
     */
    private void ensureRoleGrantRow(String subjectKey, String code, String subjectTypeOverride) {
        String st = subjectTypeOverride != null ? subjectTypeOverride : "ROLE";
        Integer scopeReq = jdbc.queryForObject(
                "SELECT scope_required FROM sys_action WHERE code = ?", Integer.class, code);
        if (scopeReq == null || scopeReq != 1) return;
        jdbc.update("INSERT INTO sys_perm_grant (tenant_id, subject_type, subject_id, action_code, scope_type, anchor, effect) "
                        + "SELECT 1, ?, ?, ?, 'SELF', 'OWNER', 'ALLOW' FROM DUAL "
                        + "WHERE NOT EXISTS (SELECT 1 FROM sys_perm_grant g WHERE g.tenant_id = 1 AND g.subject_type = ? "
                        + "AND g.subject_id = ? AND g.action_code = ?)",
                st, subjectKey, code, st, subjectKey, code);
    }

    /**
     * 【2026-12-29 修复】按用户页显式勾选动作项 → 确保 USER 行存在并标 grant_kind='ACTION'（计入 SecurityUser.permissions
     * 与 /auth/info 个人授权码）。带范围语义的码默认 SELF；无范围语义的码以 ALL 占位（scope() 对非范围码恒 no-op，不读该列）。
     * 已存在同主体同码行（如个人范围覆盖 SCOPE）时只改 grant_kind/effect/expire_at，保留其范围配置。
     */
    private void ensureUserActionGrantRow(String subjectKey, String code) {
        Integer scopeReq = null;
        try {
            scopeReq = jdbc.queryForObject("SELECT scope_required FROM sys_action WHERE code = ?", Integer.class, code);
        } catch (Exception ignore) { /* 元数据缺失按无范围语义兜底 */ }
        String defaultScope = (scopeReq != null && scopeReq == 1) ? "SELF" : "ALL";
        jdbc.update("INSERT INTO sys_perm_grant (tenant_id, subject_type, subject_id, action_code, scope_type, anchor, effect, grant_kind) "
                        + "VALUES (1, 'USER', ?, ?, ?, 'OWNER', 'ALLOW', 'ACTION') "
                        + "ON DUPLICATE KEY UPDATE grant_kind = 'ACTION', effect = 'ALLOW', expire_at = NULL",
                subjectKey, code, defaultScope);
    }

    /**
     * 【2026-12-29 修复】给角色补目录锚点（menu_type=1）：从该权限码命中的每条 sys_menu 行逐级向上，
     * 把祖先链上的目录行写入 sys_role_menu（已存在不重复）。不自动补 menu_type=2 页面菜单（它们是真实权限载体，
     * 按既有契约须由用户显式勾选对应权限码）。失败不阻断授权主流程。
     */
    private void addDirectoryAnchors(Long roleId, String code) {
        if (roleId == null || code == null || code.isEmpty()) return;
        try {
            List<Long> menuIds = jdbc.queryForList(
                    "SELECT id FROM sys_menu WHERE permission = ?", Long.class, code);
            if (menuIds == null || menuIds.isEmpty()) return;
            for (Long menuId : menuIds) {
                Long cur = menuId;
                int guard = 0;
                while (cur != null && guard++ < 20) {
                    List<Map<String, Object>> curRows = jdbc.queryForList(
                            "SELECT parent_id FROM sys_menu WHERE id = ?", cur);
                    if (curRows == null || curRows.isEmpty()) break;
                    Object pidObj = curRows.get(0).get("parent_id");
                    if (!(pidObj instanceof Number)) break;
                    long pid = ((Number) pidObj).longValue();
                    if (pid == 0L) break;
                    List<Map<String, Object>> pRows = jdbc.queryForList(
                            "SELECT menu_type FROM sys_menu WHERE id = ?", pid);
                    if (pRows == null || pRows.isEmpty()) break;
                    Object typeObj = pRows.get(0).get("menu_type");
                    if (typeObj instanceof Number && ((Number) typeObj).intValue() == 1) {
                        jdbc.update("INSERT INTO sys_role_menu (role_id, menu_id) "
                                        + "SELECT ?, ? FROM DUAL WHERE NOT EXISTS "
                                        + "(SELECT 1 FROM sys_role_menu rm WHERE rm.role_id = ? AND rm.menu_id = ?)",
                                roleId, pid, roleId, pid);
                    }
                    cur = pid;
                }
            }
        } catch (Exception ignore) {
            // 目录锚点补齐失败不阻断授权主流程（权限码与 grant 仍已写入）
        }
    }

    private void upsertGrant(String subjectType, String subjectKey, String code,
                             String scopeType, String scopeConfig, String anchor) {
        // 【2026-12-29 P0-2】USER 行经范围覆盖写入时标 grant_kind=SCOPE（仅范围语义，不计入功能权限码）；
        // 已存在行（如 ACTION 个人授权）由 ON DUPLICATE KEY 只改范围字段，不动 grant_kind
        String kind = "USER".equals(subjectType) ? "SCOPE" : null;
        jdbc.update("INSERT INTO sys_perm_grant (tenant_id, subject_type, subject_id, action_code, scope_type, scope_config, anchor, effect, grant_kind) "
                        + "VALUES (1, ?, ?, ?, ?, ?, ?, 'ALLOW', ?) "
                        + "ON DUPLICATE KEY UPDATE scope_type = VALUES(scope_type), scope_config = VALUES(scope_config), "
                        + "anchor = VALUES(anchor), effect = 'ALLOW', expire_at = NULL",
                subjectType, subjectKey, code, scopeType, scopeConfig, anchor, kind);
    }

    /**
     * 【2026-12-29 P0-1】统一保存的调用者权限校验（对齐 SysRoleService.validateGrantableRole / SysUserService 的提权防护）：
     * <ul>
     *   <li>分项鉴权：grants/revokes 需 system:role:grant 或 system:role:edit；scopes/scopeRemovals 需 system:scope:grant；</li>
     *   <li>持 system:role:grant 视为超管级授权码，不做子集/上限限制（与 SysRoleService 同口径）；</li>
     *   <li>其他调用者：不得动 admin 角色/账号；授予的码（含范围条目）必须是自己持有的码；
     *       新设数据范围档位不得比调用者自身档位更宽。</li>
     * </ul>
     */
    private void assertCallerAllowed(String subjectType, String subjectKey, List<String> grants, List<String> revokes,
                                     List<Map<String, Object>> scopes, List<String> scopeRemovals) {
        boolean canRoleWrite = SecurityUtils.hasAuthority("system:role:grant") || SecurityUtils.hasAuthority("system:role:edit");
        boolean canScopeWrite = SecurityUtils.hasAuthority("system:scope:grant");
        if ((!grants.isEmpty() || !revokes.isEmpty()) && !canRoleWrite) {
            throw new BusinessException(403, "无权修改功能授权（需要 system:role:grant 或 system:role:edit）");
        }
        if ((!scopes.isEmpty() || !scopeRemovals.isEmpty()) && !canScopeWrite) {
            throw new BusinessException(403, "无权修改数据范围（需要 system:scope:grant）");
        }
        if (SecurityUtils.hasAuthority("system:role:grant")) return;
        if (SecurityUtils.getCurrentUser() == null) throw new BusinessException(403, "未登录或无权执行该操作");
        if ("ROLE".equals(subjectType) && RoleCode.ADMIN.getCode().equals(subjectKey)) {
            throw new BusinessException(403, "无权操作系统管理员角色");
        }
        if ("USER".equals(subjectType) && subjectKey.matches("\\d+") && isAdminSubject("USER", subjectKey)) {
            throw new BusinessException(403, "无权操作系统管理员账号");
        }
        Set<String> callerPerms = SecurityUtils.getCurrentUser().getPermissions() == null
                ? Set.of() : SecurityUtils.getCurrentUser().getPermissions();
        for (String code : grants) {
            if (!callerPerms.contains(code)) throw new BusinessException(403, "无权授予权限: " + code);
        }
        int callerRank = DataScopeType.fromCode(SecurityUtils.getCurrentDataScope()).rank();
        for (Map<String, Object> sc : scopes) {
            String code = str(sc.get("actionCode"));
            if (!callerPerms.contains(code)) throw new BusinessException(403, "无权配置该权限码的数据范围: " + code);
            String st = normalizeScopeType(str(sc.get("scopeType")));
            Integer rank = st == null ? null : SCOPE_RANK.get(st);
            if (rank != null && rank < callerRank) {
                throw new BusinessException(403, "无权授予超出自身数据范围的范围档位: " + st);
            }
        }
    }

    /**
     * 【2026-12-29 P1】读接口集团边界：角色必须存在且属于调用者可见集团。
     * 与 saveGrant 的写边界同口径（isRoleInUseByOtherGroup / GroupScopeUtil.canAccessGroup）。
     */
    public void assertRoleAccessible(String roleCode) {
        List<Long> ids = jdbc.queryForList(
                "SELECT id FROM sys_role WHERE role_code = ? AND status = 1", Long.class, roleCode);
        if (ids.isEmpty()) throw new BusinessException(404, "角色不存在或已停用");
        for (Long id : ids) {
            if (isRoleInUseByOtherGroup(id)) throw new BusinessException(403, "无权查看其他集团的角色");
        }
    }

    /** 【2026-12-29 P1】读接口集团边界：用户必须存在（未删除）且属于调用者可见集团 */
    public void assertUserAccessible(Long userId) {
        if (userId == null) throw new BusinessException(400, "用户编号不合法");
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE id = ? AND deleted = 0", Integer.class, userId);
        if (n == null || n == 0) throw new BusinessException(404, "用户不存在");
        if (isUserInUseByOtherGroup(userId)) throw new BusinessException(403, "无权查看其他集团的人员");
    }

    /** 【2026-12-29 P1】自定义组织范围 scope_config 校验：必须是 orgId 列表，组织存在且属于调用者可见集团（多集团边界） */
    private void validateCustomOrgConfig(String cfg) {
        try {
            List<Map<String, Object>> arr = MAPPER.readValue(cfg,
                    new com.fasterxml.jackson.core.type.TypeReference<List<Map<String, Object>>>() { });
            if (arr == null || arr.isEmpty()) throw new BusinessException(400, "自定义组织范围必须选择组织");
            for (Map<String, Object> o : arr) {
                Object oid = o == null ? null : o.get("orgId");
                if (oid == null) throw new BusinessException(400, "自定义组织范围格式不合法");
                Long orgId = Long.valueOf(String.valueOf(oid));
                List<Long> gs = jdbc.queryForList("SELECT group_id FROM sys_dept WHERE id = ?", Long.class, orgId);
                if (gs.isEmpty()) throw new BusinessException(400, "自定义组织不存在: " + orgId);
                Long gid = gs.get(0);
                if (SecurityUtils.getCurrentUser() != null && !SecurityUtils.isAdmin()
                        && !com.aigicrm.common.scope.GroupScopeUtil.canAccessGroup(gid)) {
                    throw new BusinessException(403, "无权选择其他集团的组织: " + orgId);
                }
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(400, "自定义组织范围格式不合法");
        }
    }

    /**
     * 【2026-12-29 P1】目标人员是否属于其他集团（无登录上下文不拦；非超管按可见集团集判定）。
     * 【2026-12-29 P1 修复】fail-closed：取不到可见集团 / 归属查询异常一律按「属其他集团」拒绝（原 catch 返回 false 放行）。
     * 返回 true=应拒绝（403）。
     */
    private boolean isUserInUseByOtherGroup(Long userId) {
        try {
            if (userId == null || SecurityUtils.getCurrentUser() == null || SecurityUtils.isAdmin()) return false;
            List<Long> groups = com.aigicrm.common.scope.GroupScopeUtil.visibleGroupIds();
            // visibleGroupIds() 契约非 null（非 admin 无集团时返回空集合）；null 兜底同样 fail-closed
            if (groups == null || groups.isEmpty()) return true;
            for (Long g : groups) {
                if (com.aigicrm.common.scope.GroupScopeUtil.userIdsInGroup(jdbc, g).contains(userId)) return false;
            }
            return true;
        } catch (Exception e) {
            log.warn("校验用户集团归属失败, fail-closed 拒绝 userId={}: {}", userId, e.getMessage());
            return true;
        }
    }

    /** 【2026-12-29 Phase1】范围来源必须为 TIER 才允许经统一保存写 scopes（FOLLOW 跟随目标码，POOL/GRANT/FOLDER 走专项面板，SELF/ADMIN/FLOW/NONE 固定语义）。 */
    private void assertScopeSourceWritable(String code) {
        List<String> src = jdbc.queryForList(
                "SELECT scope_source FROM sys_permission_meta WHERE code = ?", String.class, code);
        if (src != null && !src.isEmpty() && src.get(0) != null && !src.get(0).isBlank()
                && !"TIER".equalsIgnoreCase(src.get(0).trim())) {
            throw new BusinessException(400, "该权限码的数据范围由跟随/专项规则控制，不能在授权树单独配置: " + code);
        }
    }

    private void assertRoleHasCode(Long roleId, String code) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM sys_role_menu rm JOIN sys_menu m ON m.id = rm.menu_id "
                + "WHERE rm.role_id = ? AND m.permission = ?", Integer.class, roleId, code);
        if (n == null || n == 0) throw new BusinessException(400, "该角色未勾选权限码，不能配置数据范围: " + code);
    }

    private void assertUserHasCode(String userId, String code, List<String> grantsNow) {
        if (grantsNow.contains(code)) return;
        Integer personal = jdbc.queryForObject("SELECT COUNT(*) FROM sys_perm_grant WHERE tenant_id = 1 "
                + "AND subject_type = 'USER' AND subject_id = ? AND action_code = ? AND grant_kind = 'ACTION'", Integer.class, userId, code);
        if (personal != null && personal > 0) return;
        Integer fromRole = jdbc.queryForObject("SELECT COUNT(*) FROM sys_user_role ur "
                + "JOIN sys_role_menu rm ON rm.role_id = ur.role_id JOIN sys_menu m ON m.id = rm.menu_id "
                + "WHERE ur.user_id = ? AND m.permission = ?", Integer.class, Long.valueOf(userId), code);
        if (fromRole == null || fromRole == 0) throw new BusinessException(400, "该用户未拥有权限码，不能配置数据范围: " + code);
    }

    /**
     * 【2026-12-29 P1 修复】角色是否属于其他集团（无会话上下文不拦）。
     * fail-closed：集团归属查询异常按「属其他集团」拒绝（原 catch 返回 false 放行）。返回 true=应拒绝（403）。
     */
    private boolean isRoleInUseByOtherGroup(Long roleId) {
        try {
            List<Long> g = jdbc.queryForList("SELECT group_id FROM sys_role WHERE id = ?", Long.class, roleId);
            Long gid = g.isEmpty() ? null : g.get(0);
            // 【PERM-CENTER-UNIFY-DELTA-20261228】集团边界改用统一口径 GroupScopeUtil.canAccessGroup
            // 无会话上下文（单测/系统调用）不拦；有登录人时按集团可访问性判定
            if (com.aigicrm.security.SecurityUtils.getCurrentUser() == null) return false;
            return gid != null && !com.aigicrm.common.scope.GroupScopeUtil.canAccessGroup(gid);
        } catch (Exception e) {
            log.warn("校验角色集团归属失败, fail-closed 拒绝 roleId={}: {}", roleId, e.getMessage());
            return true;
        }
    }


    private java.util.Set<String> heldCodes(String subjectType, String subjectKey, Long roleId) {
        java.util.Set<String> out = new LinkedHashSet<>();
        try {
            if ("ROLE".equals(subjectType)) {
                out.addAll(jdbc.queryForList("SELECT DISTINCT m.permission FROM sys_role_menu rm JOIN sys_menu m ON m.id = rm.menu_id "
                        + "WHERE rm.role_id = ? AND m.permission IS NOT NULL AND m.permission <> ''", String.class, roleId));
            } else {
                out.addAll(jdbc.queryForList("SELECT DISTINCT m.permission FROM sys_user_role ur JOIN sys_role_menu rm ON rm.role_id = ur.role_id "
                        + "JOIN sys_menu m ON m.id = rm.menu_id WHERE ur.user_id = ? AND m.permission IS NOT NULL AND m.permission <> ''",
                        String.class, Long.valueOf(subjectKey)));
                out.addAll(jdbc.queryForList("SELECT action_code FROM sys_perm_grant WHERE tenant_id = 1 "
                        + "AND subject_type = 'USER' AND subject_id = ? AND effect = 'ALLOW' AND grant_kind = 'ACTION'", String.class, subjectKey));
            }
        } catch (Exception ignore) { /* 读取失败按空集合，依赖校验对 grants 仍生效 */ }
        return out;
    }

    private boolean isAdminSubject(String subjectType, String subjectKey) {
        if ("ROLE".equals(subjectType)) return com.aigicrm.common.enums.RoleCode.ADMIN.getCode().equals(subjectKey);
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM sys_user_role ur JOIN sys_role r ON r.id = ur.role_id "
                + "WHERE ur.user_id = ? AND r.role_code = ?", Integer.class, Long.valueOf(subjectKey), com.aigicrm.common.enums.RoleCode.ADMIN.getCode());
        return n != null && n > 0;
    }

    // ==================== 树（模块 → 菜单 → 动作项） ====================

    public List<Map<String, Object>> tree() {
        // 【PERM-CENTER-UNIFY-DELTA-20261228】隐藏内部码（base scope / fabushi:file_view 由系统维护）；
        // 动作名优先 sys_action.name，空/等于码时回退 sys_permission_meta.name
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT a.code, a.action_code, a.category, COALESCE(NULLIF(a.name, a.code), NULLIF(pm.name, ''), a.code) AS action_name, "
                        + "a.scope_required, COALESCE(pm.admin_only, 0) AS admin_only, pm.depends_on AS depends_on, "
                        + "COALESCE(pm.scope_source, 'NONE') AS scope_source, pm.scope_follow_code AS scope_follow_code, "
                        + "r.module_code, r.resource_code, r.name AS resource_name, "
                        + "COALESCE(pm2.name, '') AS module_name, COALESCE(pm2.sort_order, 999) AS module_sort "
                        + "FROM sys_action a JOIN sys_resource r ON r.id = a.resource_id "
                        + "LEFT JOIN sys_permission_meta pm ON pm.code = a.code "
                        + "LEFT JOIN sys_perm_module pm2 ON pm2.module_code = r.module_code "
                        + "LEFT JOIN (SELECT a2.resource_id AS rid, MIN(CASE WHEN a2.code LIKE '%:view' THEN m.sort_order END) AS vsort "
                        + "  FROM sys_action a2 LEFT JOIN sys_menu m ON m.permission = a2.code GROUP BY a2.resource_id) rs ON rs.rid = r.id "
                        + "WHERE a.status = 1 AND r.status = 1 AND COALESCE(pm2.status, 1) = 1 "
                        + "AND a.code NOT IN ('system:base:scope','fabushi:file_view') "
                        + "ORDER BY COALESCE(pm2.sort_order, 999), r.module_code, COALESCE(rs.vsort, 999), r.id, "
                        + PermMetaService.ACTION_SORT_SQL + ", a.id");
        Map<String, Map<String, Object>> modMap = new LinkedHashMap<>();
        for (Map<String, Object> r : rows) {
            String mod = String.valueOf(r.get("module_code"));
            String res = String.valueOf(r.get("resource_code"));
            String moduleName = String.valueOf(r.getOrDefault("module_name", ""));
            Map<String, Object> module = modMap.computeIfAbsent(mod, k -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("module", k);
                m.put("label", moduleName.isBlank() ? MODULE_LABELS.getOrDefault(k, k) : moduleName);
                m.put("menus", new LinkedHashMap<String, Map<String, Object>>());
                return m;
            });
            @SuppressWarnings("unchecked")
            Map<String, Map<String, Object>> menus = (Map<String, Map<String, Object>>) module.get("menus");
            Map<String, Object> menu = menus.computeIfAbsent(res, k -> {
                Map<String, Object> mm = new LinkedHashMap<>();
                mm.put("menu", k);
                mm.put("label", r.get("resource_name"));
                mm.put("items", new ArrayList<Map<String, Object>>());
                return mm;
            });
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> items = (List<Map<String, Object>>) menu.get("items");
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("code", r.get("code"));
            item.put("label", r.get("action_name"));
            item.put("scopeRequired", ((Number) r.get("scope_required")).intValue() == 1);
            // 【2026-12-29】动作类型分类（查看/创建/更新/删除/分享/…；存 sys_action.category，空则按 action_code 推导）：前端按此分组显示
            String actionCode = String.valueOf(r.get("action_code"));
            String cat = r.get("category") == null ? "" : String.valueOf(r.get("category"));
            if (cat.isBlank()) cat = PermMetaService.categoryOf(actionCode);
            item.put("category", cat);
            item.put("categoryLabel", PermMetaService.categoryLabelByKey(cat));
            // 【2026-12-29 Phase1】范围来源标注（sys_permission_meta.scope_source）：
            // TIER=独立 11 档槽；FOLLOW=跟随 scope_follow_code；POOL/GRANT/FOLDER/SELF/ADMIN/FLOW=专项/固定；NONE=全局/配置动作
            String scopeSource = str(r.get("scope_source"));
            if (scopeSource.isEmpty()) scopeSource = "NONE";
            item.put("scopeSource", scopeSource);
            // 【2026-12-28】范围模型（前端据此决定该行给不给 11 档下拉）：
            // 只在槽层显式登记了非档位模型（如 sea:view → pool 公海池名单按办事处划分）时返回非 tier；
            // 【2026-12-29 Phase1】专项范围来源直接给对应模型（POOL/GRANT/FOLDER），不依赖槽登记。
            item.put("scopeModel", scopeModelFor(scopeSource, String.valueOf(r.get("module_code")), String.valueOf(r.get("action_code"))));
            // 【2026-12-29】权限目录元数据透传：adminOnly / 依赖父码 / 跟随目标码（FOLLOW 标注优先，兼容旧视图别名）
            Object ao = r.get("admin_only");
            item.put("adminOnly", ao instanceof Number && ((Number) ao).intValue() == 1);
            Object dep = r.get("depends_on");
            if (dep != null && !String.valueOf(dep).isBlank()) item.put("dependsOn", String.valueOf(dep));
            String followCode = str(r.get("scope_follow_code"));
            if (followCode.isEmpty()) {
                followCode = com.aigicrm.common.auth.AuthorizationService.viewAliasOf(String.valueOf(r.get("code")));
            }
            if (followCode != null && !followCode.isEmpty()) item.put("scopeFollows", followCode);
            items.add(item);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> m : modMap.values()) {
            @SuppressWarnings("unchecked")
            Map<String, Map<String, Object>> menus = (Map<String, Map<String, Object>>) m.get("menus");
            m.put("menus", new ArrayList<>(menus.values()));
            out.add(m);
        }
        return out;
    }

    /** 档位槽范围模型：槽层显式登记且非 tier 才返回非 tier（sea:view→pool）；未登记按 tier（含 file:* 组织矩阵档位） */
    private static String scopeModelOf(String module, String actionCode) {
        if (module == null || actionCode == null) return com.aigicrm.common.scope.ModuleScopeModels.TIER;
        if (!com.aigicrm.common.scope.ModuleScopeModels.hasSlot(module, actionCode)) {
            return com.aigicrm.common.scope.ModuleScopeModels.TIER;
        }
        return com.aigicrm.common.scope.ModuleScopeModels.modelOf(module, actionCode);
    }

    /** 【2026-12-29 Phase1】专项范围来源返回对应模型（POOL/GRANT/FOLDER），其余沿用槽模型 */
    private static String scopeModelFor(String scopeSource, String module, String actionCode) {
        if ("POOL".equals(scopeSource)) return com.aigicrm.common.scope.ModuleScopeModels.POOL;
        if ("GRANT".equals(scopeSource)) return com.aigicrm.common.scope.ModuleScopeModels.GRANT;
        if ("FOLDER".equals(scopeSource)) return com.aigicrm.common.scope.ModuleScopeModels.FOLDER;
        return scopeModelOf(module, actionCode);
    }

    // ==================== 主体当前状态（供按角色/按用户页加载） ====================

    public Map<String, Object> subjectState(String type, String key) {
        String st = type == null ? "" : type.toUpperCase();
        // 【2026-12-29 P1】仅支持 ROLE / USER；USER 的 key 必须是数字编号（原来任意非 ROLE 都当 USER 并 Long.valueOf → 500）
        if (!"ROLE".equals(st) && !"USER".equals(st)) throw new BusinessException(400, "仅支持 ROLE / USER");
        if ("USER".equals(st) && (key == null || !key.matches("\\d+"))) throw new BusinessException(400, "用户编号不合法");
        // 【2026-12-29 P1 修复】读接口补集团边界：跨集团角色/用户的主体状态不可读（与写边界同口径）
        if ("ROLE".equals(st)) assertRoleAccessible(key);
        else assertUserAccessible(Long.valueOf(key));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("subjectType", st);
        out.put("subjectKey", key);
        out.put("epoch", permEpochService.current());
        // 【2026-12-29】前端按 adminOnly 行禁用勾选：提交前告知本主体是否系统管理员角色/账号
        out.put("adminSubject", "ROLE".equals(st)
                ? RoleCode.ADMIN.getCode().equals(key)
                : (key != null && key.matches("\\d+") && isAdminSubject("USER", key)));
        List<String> codes = new ArrayList<>();
        if ("ROLE".equals(st)) {
            codes = jdbc.queryForList(
                    "SELECT DISTINCT m.permission FROM sys_role r JOIN sys_role_menu rm ON rm.role_id = r.id "
                            + "JOIN sys_menu m ON m.id = rm.menu_id WHERE r.role_code = ? "
                            + "AND m.permission IS NOT NULL AND m.permission <> ''", String.class, key);
            List<Map<String, Object>> grants = jdbc.queryForList(
                    "SELECT action_code, scope_type, anchor, scope_config FROM sys_perm_grant "
                            + "WHERE tenant_id = 1 AND subject_type = 'ROLE' AND subject_id = ?", key);
            out.put("codes", codes);
            out.put("grants", grants);
        } else {
            List<String> roleCodes = jdbc.queryForList(
                    "SELECT DISTINCT m.permission FROM sys_user_role ur JOIN sys_role_menu rm ON rm.role_id = ur.role_id "
                            + "JOIN sys_menu m ON m.id = rm.menu_id WHERE ur.user_id = ? "
                            + "AND m.permission IS NOT NULL AND m.permission <> ''", String.class, Long.valueOf(key));
            Set<String> all = new LinkedHashSet<>(roleCodes);
            List<String> personal = jdbc.queryForList(
                    "SELECT action_code FROM sys_perm_grant WHERE tenant_id = 1 AND subject_type = 'USER' "
                            + "AND subject_id = ? AND effect = 'ALLOW' AND grant_kind = 'ACTION'", String.class, key);
            all.addAll(personal);
            codes = new ArrayList<>(all);
            List<Map<String, Object>> userGrants = jdbc.queryForList(
                    "SELECT action_code, scope_type, anchor, scope_config, grant_kind FROM sys_perm_grant "
                            + "WHERE tenant_id = 1 AND subject_type = 'USER' AND subject_id = ?", key);
            // 角色级 grant 用于展示“随角色”的值（前端按 个人 > 角色 合并）
            List<Map<String, Object>> roleGrants = jdbc.queryForList(
                    "SELECT action_code, scope_type, anchor FROM sys_perm_grant WHERE tenant_id = 1 "
                            + "AND subject_type = 'ROLE' AND subject_id IN (SELECT r.role_code FROM sys_user_role ur "
                            + "JOIN sys_role r ON r.id = ur.role_id WHERE ur.user_id = ?)", Long.valueOf(key));
            out.put("codes", codes);
            out.put("roleCodes", roleCodes);
            out.put("personalCodes", personal);
            out.put("grants", userGrants);
            out.put("roleGrants", roleGrants);
        }
        return out;
    }

    // ==================== helpers ====================

    /** 前端档位值（旧档位词 all/self/office… 或新 scope_type 大写）统一成新 scope_type；非法返回 null */
    private static String normalizeScopeType(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (SCOPE_TYPES.contains(s)) return s;
        String up = s.toUpperCase();
        if (SCOPE_TYPES.contains(up)) return up;
        return switch (s.toLowerCase()) {
            case "all" -> "ALL";
            case "self" -> "SELF";
            case "team" -> "MY_TEAM";
            case "direct", "direct_reports" -> "MY_DIRECT_REPORTS";
            case "office" -> "MY_OFFICE_SUB";
            case "office_only" -> "MY_OFFICE";
            case "region" -> "MY_REGION_SUB";
            case "region_only" -> "MY_REGION";
            case "dept", "dept_and_children", "org_and_children" -> "MY_DEPT_SUB";
            case "org" -> "MY_DEPT";
            case "custom" -> "CUSTOM";
            default -> null;
        };
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }

    private static long longVal(Object o, long def) {
        if (o == null) return def;
        if (o instanceof Number) return ((Number) o).longValue();
        try {
            return Long.parseLong(String.valueOf(o).trim());
        } catch (Exception e) {
            return def;
        }
    }

    /** 【2026-12-29 P2】反复裁剪：finalCodes 中依赖码已不在集合内的子码逐个移除，返回被移除的码集（含传递依赖） */
    private java.util.Set<String> cascadeDependents(java.util.Set<String> finalCodes) {
        java.util.Map<String, java.util.Set<String>> deps = new java.util.HashMap<>();
        com.aigicrm.common.auth.PermissionDependencyRules.REQUIRES.forEach((child, parent) ->
                deps.computeIfAbsent(child, k -> new java.util.LinkedHashSet<>()).add(parent));
        try {
            for (Map<String, Object> r : jdbc.queryForList(
                    "SELECT code, depends_on FROM sys_permission_meta WHERE depends_on IS NOT NULL AND depends_on <> ''")) {
                String code = str(r.get("code"));
                if (code.isEmpty()) continue;
                for (String dep : str(r.get("depends_on")).split(",")) {
                    String d = dep.trim();
                    if (!d.isEmpty()) deps.computeIfAbsent(code, k -> new java.util.LinkedHashSet<>()).add(d);
                }
            }
        } catch (Exception ignore) { /* 元数据缺失不影响代码内规则 */ }
        java.util.Set<String> removed = new java.util.LinkedHashSet<>();
        boolean changed = true;
        int guard = 0;
        while (changed && guard++ < 10) {
            changed = false;
            for (String code : new ArrayList<>(finalCodes)) {
                for (String dep : deps.getOrDefault(code, java.util.Set.of())) {
                    if (!finalCodes.contains(dep)) {
                        finalCodes.remove(code);
                        removed.add(code);
                        changed = true;
                        break;
                    }
                }
            }
        }
        return removed;
    }

    private static List<String> strList(Object o) {
        List<String> out = new ArrayList<>();
        if (o instanceof List<?> l) {
            for (Object x : l) {
                String s = str(x);
                if (!s.isEmpty()) out.add(s);
            }
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> mapList(Object o) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (o instanceof List<?> l) {
            for (Object x : l) {
                if (x instanceof Map<?, ?> m) out.add((Map<String, Object>) m);
            }
        }
        return out;
    }

    private static String toJson(Object o) {
        try {
            return MAPPER.writeValueAsString(o);
        } catch (Exception e) {
            throw new BusinessException(400, "scopeConfig 不是合法 JSON");
        }
    }
}
