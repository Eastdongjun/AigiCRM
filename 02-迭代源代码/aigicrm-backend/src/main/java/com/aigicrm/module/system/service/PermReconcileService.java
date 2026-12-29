package com.aigicrm.module.system.service;

import com.aigicrm.common.auth.AuthorizationService;
import com.aigicrm.common.enums.RoleCode;
import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.common.scope.ScopeDecision;
import com.aigicrm.common.scope.ScopeRequest;
import com.aigicrm.security.SecurityUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 【WP8 对账 2026-11-13】旧/新轨范围对账服务(规格 WP8: 抽样用户比较旧/新可见集, 差异告警)。
 * 切流门槛: 抽样对账 0 差异(规格 §WP8 切流检查单)。
 * 双轨显式调用(绕过读开关): 旧轨=resolveScope(customer,view,anchorOf 配置);
 * 新轨=授予表并集+开关(view_like)。人数按 visibleCustomers 同口径(ownerId 过滤+未分配保持可见)。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PermReconcileService {
    // P0-5 batch A: duplicated string literals (Sonar java:S1192)
    private static final String LIT_MATCH = "match";


    private final OrgScopeResolver legacyResolver;
    private final AuthorizationService authorizationService;
    private final RolePermScopeService rolePermScopeService;
    private final JdbcTemplate jdbc;

    /** 对账槽清单(【P1-10 修复 2026-11-13】全模块; withinGroup=消费走 WithinGroup 集团收口) */
    /**
     * 对账槽清单。anchor 字段【FILE-13 P2 2026-11-14】: 显式锚=该槽**生产消费方实际请求锚**
     * (file manage/delete 的 ORG 行对齐 FolderPermissionService.matrixDeptSet 固定 ORG 的
     * 文件夹矩阵通道; OWNER 行对齐 matrixSet 无夹文件/上传人维度), null=动态
     * (customer 按 anchorOf 配置, 其余 OWNER)。同槽双行=同槽双消费锚各对一次,
     * 防"对账 0 差异只覆盖 OWNER 通道"的验证盲区(FILE-07 的 ORG 通道回归对账抓不到)。
     */
    private static final List<Slot> SLOTS = List.of(
            new Slot("customer", "view", false, null, "customer:view"),
            new Slot("customer", "edit", false, null, "customer:edit"),
            new Slot("customer", "delete", false, null, "customer:delete"),
            new Slot("customer", "export", false, null, "customer:export"),
            new Slot("customer", "import", false, null, "customer:import"),
            new Slot("customer", "date_edit", false, null, "customer:date:edit"),
            new Slot("customer", "finance_edit", false, null, "customer:finance:edit"),
            new Slot("customer", "invoice_date_edit", false, null, "customer:invoice-date:edit"),
            new Slot("file", "view", false, null, "file:view"),
            // file (file,manage) 槽 5 码，ORG / OWNER 两种消费锚各对一次
            new Slot("file", "manage", false, ScopeRequest.AnchorType.ORG, "file:upload"),
            new Slot("file", "manage", false, ScopeRequest.AnchorType.OWNER, "file:upload"),
            new Slot("file", "manage", false, ScopeRequest.AnchorType.ORG, "file:edit"),
            new Slot("file", "manage", false, ScopeRequest.AnchorType.OWNER, "file:edit"),
            new Slot("file", "manage", false, ScopeRequest.AnchorType.ORG, "file:share"),
            new Slot("file", "manage", false, ScopeRequest.AnchorType.OWNER, "file:share"),
            new Slot("file", "manage", false, ScopeRequest.AnchorType.ORG, "file:folder:manage"),
            new Slot("file", "manage", false, ScopeRequest.AnchorType.OWNER, "file:folder:manage"),
            new Slot("file", "manage", false, ScopeRequest.AnchorType.ORG, "file:acl:manage"),
            new Slot("file", "manage", false, ScopeRequest.AnchorType.OWNER, "file:acl:manage"),
            new Slot("file", "delete", false, ScopeRequest.AnchorType.ORG, "file:delete"),
            new Slot("file", "delete", false, ScopeRequest.AnchorType.OWNER, "file:delete"),
            // 【2026-12-29 修复】补齐 V2026.12.28.10 转为 scope_required=1 的两个码与系统基础范围码
            // （此前对账槽清单只有 28 个范围码，这 3 个码从未参与双轨对账）
            new Slot("file", "version_rollback", false, ScopeRequest.AnchorType.OWNER, "file:version:rollback"),
            new Slot("fabushi", "file_delete", false, ScopeRequest.AnchorType.OWNER, "fabushi:file:delete"),
            new Slot("approval", "view", false, null, "approval:view"),
            new Slot("reminder", "view", false, null, "reminder:view"),
            new Slot("sea", "view", false, null, "sea:view"),
            new Slot("incentive", "stats_view", false, null, "incentive:stats:view"),
            new Slot("incentive", "rank_view", false, null, "incentive:rank:view"),
            new Slot("fabushi", "stats_view", false, null, "fabushi:stats:view"),
            new Slot("fabushi", "file_view", false, null, "fabushi:file_view"),
            new Slot("task", "view", true, null, "task:view"),
            new Slot("score", "view", true, null, "score:view"),
            new Slot("system", "view", true, null, "system:log:view"),
            // 【2026-12-29 修复】旧轨默认基础范围码也纳入对账（旧轨=resolveLegacyDefault，新轨=system:base:scope grant）
            new Slot("system", "base_scope", false, ScopeRequest.AnchorType.OWNER, "system:base:scope"),
            // system (system,user_manage) 槽 3 码（旧轨锚 ORG，对齐 UserManageScope.deptScope）
            new Slot("system", "user_manage", false, ScopeRequest.AnchorType.ORG, "system:user:add"),
            new Slot("system", "user_manage", false, ScopeRequest.AnchorType.ORG, "system:user:edit"),
            new Slot("system", "user_manage", false, ScopeRequest.AnchorType.ORG, "system:user:delete"));

    /** 包级可见: reconcileUser 是 public 方法, 参数类型不得是 private(测试需构造同款槽钉锚点同源) */
    record Slot(String module, String action, boolean withinGroup,
                ScopeRequest.AnchorType anchor, String code) {
        Slot(String module, String action, boolean withinGroup, ScopeRequest.AnchorType anchor) {
            this(module, action, withinGroup, anchor, null);
        }
    }

    /** 抽样对账: N 个在职用户 × 全部 9 槽, 旧/新轨可见负责人集对比(P1-10: 不再只对 customer) */
    public Map<String, Object> reconcile(int sample, Long onlyUserId) {
        List<Long> targets;
        if (onlyUserId != null) {
            targets = List.of(onlyUserId);
        } else {
            targets = jdbc.queryForList(
                    "SELECT id FROM sys_user WHERE deleted = 0 AND status = 1 ORDER BY id LIMIT ?",
                    Long.class, Math.clamp(sample, 1, 200));
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        int diff = 0;
        for (Long uid : targets) {
            try {
                SecurityUser su = (SecurityUser) userDetailsService().loadUserByUsername(String.valueOf(uid));
                for (Slot slot : SLOTS) {
                    Map<String, Object> row = reconcileUser(su, slot);
                    boolean same = Boolean.TRUE.equals(row.get(LIT_MATCH));
                    if (!same) diff++;
                    rows.add(row);
                }
            } catch (Exception e) {
                rows.add(Map.of("userId", uid, "error", String.valueOf(e.getMessage())));
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("sampled", targets.size());
        out.put("slots", SLOTS.size());
        out.put("diffCount", diff);
        out.put(LIT_MATCH, diff == 0);
        out.put("rows", rows);
        return out;
    }

    /** 单用户单槽双轨对比 */
    public Map<String, Object> reconcileUser(SecurityUser su, Slot slot) {
        // 【2026-12-29 修复】以权限中心配置为准：用户（角色菜单码 ∪ 个人级 ACTION 授权）未持有的权限码不参与范围对账
        // （权限中心未勾选=无此功能；新轨 fail-closed none 与旧轨按角色默认回落出的 self 不是差异——如 t_auto_mp_trial_role
        //  未持 file:version:rollback / fabushi:file:delete 时的 2 条假差异）。系统内部范围码恒参与。
        String slotCode = codeOf(slot);
        if (!appliesToUser(su, slotCode)) {
            return skippedRow(su, slot, slotCode);
        }
        // 【FILE-13 P2】对账锚=槽显式锚优先(ORG 行与生产矩阵消费方同源); null=动态
        // (customer 按 anchorOf 配置, 其余 OWNER)——新旧两轨同锚, 防锚点不同出假差异
        ScopeRequest.AnchorType slotAnchor = resolveSlotAnchor(su, slot);
        // 旧轨: customer 域锚点读 role_perm_scope 配置(P2-3 口径), 其余 OWNER; WithinGroup 槽走集团收口
        ScopeDecision oldD = resolveOldDecision(su, slot, slotAnchor);
        // 新轨(授予表; 绕过读开关显式对比; WithinGroup 槽用收口版)
        // 【FILE-07/13】对账锚点与旧轨 req 同源(槽显式锚/动态锚), 防双轨假差异。
        ScopeDecision newD = resolveNewDecision(su, slot, slotAnchor);
        return buildReconcileRow(su, slot, slotAnchor, oldD, newD);
    }

    private ScopeRequest.AnchorType resolveSlotAnchor(SecurityUser su, Slot slot) {
        if (slot.anchor() != null) return slot.anchor();
        if ("customer".equals(slot.module())) {
            ScopeRequest.AnchorType archived = rolePermScopeService.anchorOf(su, slot.module(), slot.action());
            // 【2026-12-29 修复】customer 生产消费方走 OrgScopeResolver.effectiveAnchor（新轨=授予表 anchor，
            // 旧轨回落归档 role_perm_scope）；对账槽若继续固定读归档锚，会与真实生效锚点分叉。
            if (legacyResolver != null) {
                ScopeRequest.AnchorType effective = legacyResolver.effectiveAnchor(su, slot.module(), slot.action(), archived);
                if (effective != null) return effective;
            }
            return archived;
        }
        return ScopeRequest.AnchorType.OWNER;
    }

    private ScopeDecision resolveOldDecision(SecurityUser su, Slot slot, ScopeRequest.AnchorType slotAnchor) {
        ScopeDecision oldD;
        if ("system:base:scope".equals(slot.code())) {
            // 旧轨默认基础范围=SecurityUser.dataScopes/dataScope（不经 role_perm_scope 槽），显式绕过读开关
            oldD = legacyResolver.resolveLegacyDefault(su);
            if (oldD == null) oldD = ScopeDecision.none();
        } else {
            ScopeRequest req = ScopeRequest.builder()
                    .user(su)
                    .module(slot.module())
                    .action(slot.action())
                    .anchor(slotAnchor)
                    .build();
            // 【P1-6 三轮修复】强制旧轨(切 new 后 resolveScope 已是新轨, 直调会假 0 差异)
            oldD = legacyResolver.resolveScopeLegacy(req);
            if (oldD == null) oldD = ScopeDecision.none();
        }
        if (slot.withinGroup() && oldD.isAll() && !hasAdminRole(su)) {
            return clampToGroup();
        }
        return oldD;
    }

    private ScopeDecision clampToGroup() {
        Long g = com.aigicrm.common.scope.GroupScopeUtil.currentGroupOrNull();
        if (g == null) return ScopeDecision.none();
        List<Long> members = com.aigicrm.common.scope.GroupScopeUtil.userIdsInGroup(jdbc, g);
        ScopeDecision clamped = new ScopeDecision();
        clamped.setVisibleUserIds(members.isEmpty() ? List.of() : members);
        clamped.setVisibleDeptIds(List.of());
        return clamped;
    }

    private ScopeDecision resolveNewDecision(SecurityUser su, Slot slot, ScopeRequest.AnchorType slotAnchor) {
        return slot.withinGroup()
                ? authorizationService.scopeWithinGroupForUser(su, codeOf(slot), slotAnchor)
                : authorizationService.scopeForUser(su, codeOf(slot), slotAnchor);
    }

    /**
     * 【2026-12-29 修复】该范围槽是否适用于此用户：权限中心未授予的权限码没有范围语义，不参与对账。
     * 系统内部范围码（system:base:scope / fabushi:file_view）恒参与；权限集未装载（单测直构 null）保持原口径不跳过。
     */
    private boolean appliesToUser(SecurityUser su, String code) {
        if (code == null) return true;
        if (PermMetaService.INTERNAL_CODES.contains(code)) return true;
        if (su == null || su.getPermissions() == null) return true;
        return su.getPermissions().contains(code);
    }

    private Map<String, Object> skippedRow(SecurityUser su, Slot slot, String code) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("userId", su == null ? null : su.getUserId());
        row.put("username", su == null ? null : su.getUsername());
        row.put("slot", slot.module() + ":" + slot.action());
        row.put("code", code);
        row.put("skipped", true);
        row.put(LIT_MATCH, true);
        return row;
    }

    private Map<String, Object> buildReconcileRow(SecurityUser su, Slot slot, ScopeRequest.AnchorType slotAnchor,
                                                  ScopeDecision oldD, ScopeDecision newD) {
        Set<Long> oldOwners = ownerSetOrNull(oldD);
        Set<Long> newOwners = ownerSetOrNull(newD);

        Map<String, Object> row = new LinkedHashMap<>();
        row.put("userId", su.getUserId());
        row.put("username", su.getUsername());
        row.put("slot", slot.module() + ":" + slot.action());
        row.put("anchor", String.valueOf(slotAnchor)); // 【FILE-13】同槽 OWNER/ORG 两行靠此区分
        row.put("oldAll", oldOwners == null);
        row.put("newAll", newOwners == null);
        row.put("oldSize", oldOwners == null ? "全量" : oldOwners.size());
        row.put("newSize", newOwners == null ? "全量" : newOwners.size());
        // 【PERM-CENTER-UNIFY-DELTA-20261228】admin 旁路等价化：旧轨 resolver 无旁路(消费方 isAdmin 放行)，新轨恒 ALL
        boolean match = hasAdminRole(su) || reconcileMatch(oldOwners, newOwners);
        row.put(LIT_MATCH, match);
        if (!match) {
            fillDiff(row, oldOwners, newOwners);
        }
        return row;
    }

    private Set<Long> ownerSetOrNull(ScopeDecision d) {
        return d.isAll() || d.getVisibleUserIds() == null ? null : new HashSet<>(d.getVisibleUserIds());
    }

    private boolean reconcileMatch(Set<Long> oldOwners, Set<Long> newOwners) {
        if (oldOwners == null || newOwners == null) {
            if (oldOwners == null && newOwners == null) return true;
            // 【PERM-CENTER-UNIFY-DELTA-20261228】旧轨 all 常解析为“全集团在职用户显式集合”，新轨为 ALL(null)；
            // 等价化：一方为 ALL 时，另一方若等于全部在职用户集合即视为一致
            Set<Long> other = oldOwners == null ? newOwners : oldOwners;
            try {
                Set<Long> all = new HashSet<>(jdbc.queryForList(
                        "SELECT id FROM sys_user WHERE deleted = 0 AND status = 1", Long.class));
                return all.equals(other);
            } catch (Exception e) {
                return false;
            }
        }
        return oldOwners.equals(newOwners);
    }

    private void fillDiff(Map<String, Object> row, Set<Long> oldOwners, Set<Long> newOwners) {
        Set<Long> onlyOld = oldOwners == null || newOwners == null ? new HashSet<>() : new HashSet<>(oldOwners);
        Set<Long> onlyNew = oldOwners == null || newOwners == null ? new HashSet<>() : new HashSet<>(newOwners);
        if (oldOwners != null && newOwners != null) {
            onlyOld.removeAll(newOwners);
            onlyNew.removeAll(oldOwners);
        }
        row.put("onlyOld", onlyOld);
        row.put("onlyNew", onlyNew);
    }

    private String codeOf(Slot slot) {
        // 【PERM-CENTER-UNIFY-DELTA-20261228】槽清单覆盖全部 31 个 scope_required 码（含 2026-12-29 补的 3 个）：显式码优先（一槽多码各对一个）
        return slot.code() != null ? slot.code() : authorizationService.actionCodeOf(slot.module(), slot.action());
    }

    private boolean hasAdminRole(SecurityUser su) {
        return su != null && su.hasRole(RoleCode.ADMIN.getCode());
    }

    /** 避免直接注入 UserDetailsService 类型(实现类注入), 经 provider 惰性取 */
    private org.springframework.security.core.userdetails.UserDetailsService userDetailsService() {
        return userDetailProvider.getIfAvailable();
    }

    private final org.springframework.beans.factory.ObjectProvider<org.springframework.security.core.userdetails.UserDetailsService> userDetailProvider;
}
