package com.aigicrm.common.auth;

import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.common.scope.ScopeDecision;
import com.aigicrm.common.scope.ScopeRequest;
import com.aigicrm.module.system.service.RolePermScopeService;
import com.aigicrm.security.SecurityUser;
import com.aigicrm.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 【WP3 鉴权内核 2026-11-13】统一鉴权门面(规格 §3.1 "一个鉴权门面")。
 *
 * can(action) / assertAction(action) / scope(action) / assertData(action, ownerId, deptId) / isAdmin()
 *
 * 双轨读开关(规格 WP8 perm.read.<module>=old|new, 默认 old):
 *   old → 委托旧链 OrgScopeResolver.resolveScope(现有 role_perm_scope+dataScopes 并集权威, 行为零变化)
 *   new → sys_perm_grant 授权逐行经 ScopeSpecResolver 12 档解析后并集(锁定决策#1) + 开关追加(仅 view_like)
 * 模块灰度切流在 WP8; WP3-WP7 期间默认 old=零行为变化(禁止大爆炸, 规格 §7)。
 *
 * 错误语义(规格 §3.4): 401 未登录(框架层); assertAction 无动作 → 403; assertData 无权 → 403。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthorizationService {

    /** 读开关键前缀: perm.read.customer=old|new (默认 old) */
    public static final String READ_SWITCH_PREFIX = "perm.read.";
    private static final long SWITCH_TTL_MS = 30_000L;

    private final PermActionRegistry registry;
    private final GrantReader grantReader;
    private final ScopeSpecResolver specResolver;
    private final OrgScopeResolver legacyResolver;
    private final RolePermScopeService rolePermScopeService;
    private final com.aigicrm.module.system.service.SysConfigService configService;
    private final JdbcTemplate jdbc;

    private volatile long switchCacheExpire = 0L;
    private final java.util.concurrent.ConcurrentHashMap<String, String> readModeCache = new java.util.concurrent.ConcurrentHashMap<>();

    // ==================== 动作判定 ====================

    public boolean isAdmin() {
        return SecurityUtils.isAdmin();
    }

    /** 动作可判(与 @PreAuthorize hasAuthority 同语义; admin 也必须实际持有权限码) */
    public boolean can(String actionCode) {
        SecurityUser user = SecurityUtils.getCurrentUser();
        return user != null && user.getPermissions() != null && user.getPermissions().contains(actionCode);
    }

    /** 无动作即 403(规格 §3.4) */
    public void assertAction(String actionCode) {
        if (!can(actionCode)) {
            throw new com.aigicrm.common.BusinessException(403, "无权执行该操作");
        }
    }

    // ==================== 双轨包装器(WP7 模块接入统一入口) ====================

    /**
     * 【WP7 模块接入】可见用户集双轨: 读开关=old(默认) → 执行 legacyFallback(现有调用原样闭包,
     * 锚点/集团语义由调用方保留, 测试桩不迁移); =new → 内核授予表解析(scope(actionCode))。
     * 语义契约: 返回 null=全量不过滤; 空集=范围无人(fail-closed); 非空=可见负责人集合。
     */
    public List<Long> visibleUsersDualTrack(String actionCode, java.util.function.Supplier<List<Long>> legacyFallback) {
        PermActionRegistry.ActionDef def = registry.of(actionCode);
        if (def != null && "new".equals(readMode(def.getModule()))) {
            ScopeDecision d = scope(actionCode);
            return d.isAll() ? null : d.getVisibleUserIds();
        }
        return legacyFallback.get();
    }

    /** 【WP7】WithinGroup 变体: 同上, 集团收口语义由 legacyFallback 闭包保留 */
    public List<Long> visibleUsersWithinGroupDualTrack(String actionCode, java.util.function.Supplier<List<Long>> legacyFallback) {
        PermActionRegistry.ActionDef def = registry.of(actionCode);
        if (def != null && "new".equals(readMode(def.getModule()))) {
            ScopeDecision d = scopeWithinGroup(actionCode);
            return d.isAll() ? null : d.getVisibleUserIds();
        }
        return legacyFallback.get();
    }

    /** 【WP7】范围判定双轨(供"加了范围条件没有?"的模块本地分支): true=走了内核新轨(调用方跳过旧逻辑) */
    public boolean isNewTrack(String module) {
        return "new".equals(readMode(module));
    }

    // ==================== 槽→码映射(双轨守卫用) ====================

    /** 【P2-12】视图别名(导出/排行跟随列表授权; 锁定决策#9): 自身无授权按别名码解析 */
    private static final java.util.Map<String, String> VIEW_ALIASES = java.util.Map.of(
            "customer:export", "customer:view",
            // 【2026-12-29】公海导出数据范围跟随公海列表（公海池名单可见池；V2026.12.29.7 把 sea:export 置为带范围码）
            "sea:export", "sea:view");

    /** 【2026-12-29】视图别名（某码范围恒跟随另一码）：权限中心树据此把该码下拉标成"跟随 xx"，
     * 避免展示一个保存后不生效的范围下拉。 */
    public static String viewAliasOf(String actionCode) {
        return actionCode == null ? null : VIEW_ALIASES.get(actionCode);
    }

    /**
     * 【WP7】(module, action) 槽 → 动作码(注册表首个命中); 无槽码返回 null(双轨恒旧轨)。
     * 覆盖表: (file,manage) 的两个门码(码 file:manage 已退役, 槽仍由 V2026.11.13.3 回填挂两码)。
     */
    public String actionCodeOf(String module, String action) {
        return registry.codeOf(module, action);
    }

    // ==================== 范围解析 ====================

    /**
     * 按动作解析数据范围(仅 scope_required=1 的动作有范围语义, 其余返回 all=no-op)。
     * 码未注册(注册表空/灰度前) → fail-closed 空集(不放大不报错); 旧轨默认不受影响(old 优先)。
     */
    public ScopeDecision scope(String actionCode) {
        SecurityUser user = SecurityUtils.getCurrentUser();
        if (user == null) return ScopeDecision.none();
        PermActionRegistry.ActionDef def = registry.of(actionCode);
        if (def == null) {
            // 注册表未就绪: 走旧轨(与现状一致), 不产生新行为
            return legacyScope(user, actionCode);
        }
        if (!def.isScopeRequired()) {
            return ScopeDecision.all(); // 入口/路由码: 无范围语义(规格 §3.3 no-op)
        }
        // 【PERM-CENTER-UNIFY-DELTA-20261228】admin 旁路与旧轨一致：admin 角色恒全量（不依赖 grant 行）
        if (user.hasRole(com.aigicrm.common.enums.RoleCode.ADMIN.getCode())) {
            return ScopeDecision.all();
        }
        if (!"new".equals(readMode(def.getModule()))) {
            return legacyScope(user, actionCode);
        }
        return newTrackScope(user, def, null);
    }

    /** 单条判定(OWNER/ORG 维度按主导锚点; 仅本人自己的记录恒可) */
    public boolean assertData(String actionCode, Long targetOwnerId, Long targetDeptId) {
        ScopeDecision d = scope(actionCode);
        if (d == null) return false;
        if (d.isAll()) return true;
        // 【P0-2 修复 2026-11-13】"本人恒可"仅指目标记录是本人的——旧写法
        // canAccessOwner(self) || canAccessOwner(target) 中 self 恒在可见集(SELF/部门/团队都含本人),
        // || 短路导致对任意目标放行(越权漏洞)。现只放行"目标=本人"。
        Long self = SecurityUtils.getCurrentUserId();
        if (self != null && self.equals(targetOwnerId)) return true;
        PermActionRegistry.ActionDef def = registry.of(actionCode);
        ScopeRequest.AnchorType anchor = dominantAnchor(actionCode, def);
        if (anchor == ScopeRequest.AnchorType.ORG) {
            return d.canAccessDept(targetDeptId);
        }
        return d.canAccessOwner(targetOwnerId);
    }

    /**
     * 组织集合 → 在职用户集(维度补齐; 【P1-4 三轮修复】改走 sys_employment——决策#2 多任职:
     * 按 sys_user.dept_id 会漏"兼职在 B 部门"的用户; 任职表由 KernelOrgSyncService 保鲜)。
     * 【四轮 P2 修复】employment 与 sys_user.dept_id **恒并集**(不再"employment 空才回退")——
     * 部分同步失败的用户由 dept_id 权威列兜底, 不漏人; dept_id 本是主职权威列, 并集不放大。
     */
    private List<Long> usersInDepts(Set<Long> deptIds) {
        if (deptIds == null || deptIds.isEmpty()) return List.of();
        try {
            String ph = String.join(",", deptIds.stream().map(x -> "?").toList());
            java.util.LinkedHashSet<Long> out = new java.util.LinkedHashSet<>();
            try {
                out.addAll(jdbc.queryForList(
                        "SELECT DISTINCT e.user_id FROM sys_employment e " +
                        "WHERE e.org_id IN (" + ph + ") AND e.status = 1 " +
                        "AND (e.valid_from IS NULL OR e.valid_from <= CURDATE()) " +
                        "AND (e.valid_to IS NULL OR e.valid_to >= CURDATE())",
                        Long.class, deptIds.toArray()));
            } catch (Exception inner) {
                log.warn("任职表用户展开失败(表未就绪?): {}", inner.getMessage());
            }
            out.addAll(jdbc.queryForList(
                    "SELECT id FROM sys_user WHERE dept_id IN (" + ph + ") AND deleted = 0 AND status = 1",
                    Long.class, deptIds.toArray()));
            return new ArrayList<>(out);
        } catch (Exception e) {
            log.warn("部门用户展开失败: {}", e.getMessage());
            return List.of();
        }
    }

    /** 用户集合 → 其所属组织集(维度补齐; 【P1-4】employment ∪ sys_user.dept_id) */
    private Set<Long> deptsOfUsers(Set<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) return Set.of();
        try {
            String ph = String.join(",", userIds.stream().map(x -> "?").toList());
            java.util.LinkedHashSet<Long> out = new java.util.LinkedHashSet<>();
            out.addAll(jdbc.queryForList(
                    "SELECT DISTINCT e.org_id FROM sys_employment e " +
                    "WHERE e.user_id IN (" + ph + ") AND e.status = 1",
                    Long.class, userIds.toArray()));
            out.addAll(jdbc.queryForList(
                    "SELECT DISTINCT dept_id FROM sys_user WHERE id IN (" + ph + ") AND deleted = 0 AND dept_id IS NOT NULL",
                    Long.class, userIds.toArray()));
            return out;
        } catch (Exception e) {
            log.warn("用户部门回查失败: {}", e.getMessage());
            return Set.of();
        }
    }

    // ==================== 新轨(授予表)解析 ====================

    /** 【P0-6 修复】按指定用户的新轨解析(resolveScope 双轨守卫用——预览/对账等非会话用户)。
     *  锚点=role_perm_scope 配置锚(dominantAnchor)。 */
    public ScopeDecision scopeForUser(SecurityUser user, String actionCode) {
        return scopeForUser(user, actionCode, null);
    }

    /**
     * 【FILE-07 P0 修复 2026-11-14】带调用方锚点覆盖的新轨解析。
     * anchorOverride != null 时**优先于** role_perm_scope 配置锚——resolveScope 的
     * ScopeRequest.anchor 是调用方的显式语义(如 FolderPermissionService.matrixDeptSet
     * 固定传 ORG 拿部门集), 新轨不得因配置锚=OWNER 把它丢掉, 否则 ORG 通道
     * (visibleDeptIds)恒空 → 文件夹矩阵全 403(功能回归)。scope(actionCode) 无请求
     * 锚点, 仍走配置锚, 行为不变。
     */
    public ScopeDecision scopeForUser(SecurityUser user, String actionCode,
                                      ScopeRequest.AnchorType anchorOverride) {
        PermActionRegistry.ActionDef def = registry.of(actionCode);
        if (def == null) return ScopeDecision.none();
        if (!def.isScopeRequired()) return ScopeDecision.all();
        // 【PERM-CENTER-UNIFY-DELTA-20261228】admin 旁路与旧轨一致（预览/对账/双轨守卫共用）
        if (user != null && user.hasRole(com.aigicrm.common.enums.RoleCode.ADMIN.getCode())) return ScopeDecision.all();
        return newTrackScope(user, def, anchorOverride);
    }

    // ==================== 【PERM-CENTER-UNIFY-DELTA-20261228】统一引擎读值（供 /auth/info、预览、锚点使用） ====================

    private static String legacyCodeOfScopeType(String st) {
        if (st == null) return "self";
        return switch (st) {
            case "ALL" -> "all";
            case "MY_TEAM" -> "team";
            case "MY_DIRECT_REPORTS" -> "direct";
            case "MY_OFFICE_SUB" -> "office";
            case "MY_OFFICE" -> "office_only";
            case "MY_REGION_SUB" -> "region";
            case "MY_REGION" -> "region_only";
            case "MY_DEPT_SUB", "MY_PRIMARY_DEPT_SUB" -> "dept";
            case "MY_DEPT", "MY_PRIMARY_DEPT" -> "org";
            case "CUSTOM" -> "custom";
            default -> "self";
        };
    }

    private static int legacyRank(String code) {
        return switch (code) {
            case "all" -> 0;
            case "region" -> 1;
            case "region_only" -> 2;
            case "office" -> 3;
            case "office_only" -> 4;
            case "dept" -> 5;
            case "org_and_children" -> 6;
            case "org" -> 7;
            case "team" -> 8;
            case "direct" -> 9;
            default -> 10;
        };
    }

    private List<java.util.Map<String, Object>> grantRowsForUser(SecurityUser user, String actionCode) {
        if (user == null || actionCode == null || jdbc == null) return List.of();
        try {
            List<Object> args = new java.util.ArrayList<>();
            StringBuilder sb = new StringBuilder(
                    "SELECT subject_type, scope_type, anchor FROM sys_perm_grant "
                            + "WHERE tenant_id = 1 AND action_code = ? AND effect = 'ALLOW' "
                            + "AND (expire_at IS NULL OR expire_at > NOW()) AND (");
            args.add(actionCode);
            boolean any = false;
            if (user.getUserId() != null) {
                sb.append("(subject_type = 'USER' AND subject_id = ?)");
                args.add(String.valueOf(user.getUserId()));
                any = true;
            }
            // 【2026-12-29 修复】按会话主体补齐 POSITION 行（与 GrantReader.subjectsOf 同口径；此前漏岗位主体，
            // 导致 /auth/info 展示档位、预览标签/锚点、dominantAnchor 对岗位级授权视而不见）
            if (user.getPositions() != null) {
                for (var p : user.getPositions()) {
                    if (p == null || p.getId() == null) continue;
                    if (any) sb.append(" OR ");
                    sb.append("(subject_type = 'POSITION' AND subject_id = ?)");
                    args.add(String.valueOf(p.getId()));
                    any = true;
                }
            }
            if (user.getRoleCodes() != null && !user.getRoleCodes().isEmpty()) {
                if (any) sb.append(" OR ");
                sb.append("(subject_type = 'ROLE' AND subject_id IN (");
                for (int i = 0; i < user.getRoleCodes().size(); i++) {
                    if (i > 0) sb.append(",");
                    sb.append("?");
                    args.add(user.getRoleCodes().get(i));
                }
                sb.append("))");
                any = true;
            }
            if (!any) return List.of();
            sb.append(") ORDER BY id");
            return jdbc.queryForList(sb.toString(), args.toArray());
        } catch (Exception e) {
            log.warn("读取授予表范围失败 action={}: {}", actionCode, e.getMessage());
            return List.of();
        }
    }

    /** 【2026-12-29】主体优先级 USER > POSITION > ROLE（与 grantsForSlot 同口径）：只保留最高优先级主体的行 */
    private static List<java.util.Map<String, Object>> preferredSubjectRows(List<java.util.Map<String, Object>> rows) {
        if (rows == null || rows.isEmpty()) return List.of();
        for (String st : new String[]{"USER", "POSITION"}) {
            List<java.util.Map<String, Object>> hit = rows.stream()
                    .filter(r -> st.equals(String.valueOf(r.get("subject_type")))).toList();
            if (!hit.isEmpty()) return hit;
        }
        return rows;
    }

    /** 按动作码从 sys_perm_grant 取“最宽”的旧档位词（供 /auth/info 展示与预览 label 用） */
    public String legacyScopeCodeForCode(SecurityUser user, String actionCode) {
        List<java.util.Map<String, Object>> rows = preferredSubjectRows(grantRowsForUser(user, actionCode));
        if (rows.isEmpty()) return "self";
        List<String> codes = new java.util.ArrayList<>();
        for (java.util.Map<String, Object> r : rows) {
            codes.add(legacyCodeOfScopeType(String.valueOf(r.get("scope_type"))));
        }
        if (codes.isEmpty()) return "self";
        codes.sort(java.util.Comparator.comparingInt(AuthorizationService::legacyRank));
        return codes.get(0);
    }

    /** 【2026-12-29】槽级聚合后的展示档位码（供预览；一槽多码按主体优先级+持有码合并，与鉴权 grantsForSlot 同源） */
    public String legacyScopeCodeForSlot(SecurityUser user, String module, String action) {
        String rep = actionCodeOf(module, action);
        if (rep == null) return "self";
        List<GrantReader.GrantRow> rows = grantsForSlot(user, rep);
        if (rows.isEmpty()) return "self";
        List<String> codes = new java.util.ArrayList<>();
        for (GrantReader.GrantRow r : rows) codes.add(legacyCodeOfScopeType(r.getScopeType()));
        if (codes.isEmpty()) return "self";
        codes.sort(java.util.Comparator.comparingInt(AuthorizationService::legacyRank));
        return codes.get(0);
    }

    /** 【2026-12-29】槽级聚合后的主导锚点（任一 ORG 即 ORG；供预览） */
    public ScopeRequest.AnchorType anchorForSlot(SecurityUser user, String module, String action) {
        String rep = actionCodeOf(module, action);
        if (rep == null) return ScopeRequest.AnchorType.OWNER;
        for (GrantReader.GrantRow r : grantsForSlot(user, rep)) {
            if ("ORG".equals(String.valueOf(r.getAnchor()))) return ScopeRequest.AnchorType.ORG;
        }
        return ScopeRequest.AnchorType.OWNER;
    }

    /** 模块 → 该模块展示用范围（module=incentive/fabushi 分别取各自统计码；statistics 跟随 customer） */
    public String legacyScopeCodeFor(SecurityUser user, String module) {
        String code;
        if ("incentive".equals(module)) code = "incentive:stats:view";
        else if ("fabushi".equals(module)) code = "fabushi:stats:view";
        else if ("statistics".equals(module)) code = "customer:view";
        else code = registry == null ? null : registry.codeOf(module, "view");
        if (code == null || code.isEmpty()) return "self";
        return legacyScopeCodeForCode(user, code);
    }

    /** 【PERM-CENTER-UNIFY-DELTA-20261228】按旧档位字符串（FileScopeLevels 等专项面板的档位）走新引擎 ScopeSpecResolver 解析 */
    public ScopeDecision scopeForLegacyLevel(SecurityUser user, String legacyLevel, ScopeRequest.AnchorType anchorOverride) {
        if (user == null || legacyLevel == null || legacyLevel.isBlank()) return ScopeDecision.none();
        String st = normalizeLegacyLevel(legacyLevel);
        if (st == null) return ScopeDecision.none();
        try {
            // 【PERM-CENTER-UNIFY-DELTA-20261228】旧档位 "custom" 的组织仍取自旧表 sys_user_org/sys_role_org：
            // 新轨 grant 的 CUSTOM 只认 scope_config（不再回退旧表），旧档位桥接这里按旧口径自带 scopeConfig。
            String scopeConfig = "CUSTOM".equals(st) ? legacyCustomConfigJson(user) : null;
            GrantReader.GrantRow row = new GrantReader.GrantRow(st, "OWNER", "USER",
                    String.valueOf(user.getUserId()), null, scopeConfig);
            ScopeSpec spec = specResolver.resolve(user, row);
            if (spec == null) return ScopeDecision.none();
            if (spec.isAll()) return ScopeDecision.all();
            java.util.Set<Long> owners = new java.util.HashSet<>();
            if (spec.getOwnerIds() != null) owners.addAll(spec.getOwnerIds());
            owners.add(user.getUserId());
            java.util.Set<Long> depts = new java.util.HashSet<>();
            if (spec.getDeptIds() != null) depts.addAll(spec.getDeptIds());
            if (anchorOverride == ScopeRequest.AnchorType.ORG) {
                return buildOrgDecision(new ScopeSets(owners, depts));
            }
            return buildOwnerDecision(user, owners);
        } catch (Exception e) {
            log.warn("旧档位字符串新引擎解析失败 level={}: {}", legacyLevel, e.getMessage());
            return ScopeDecision.none();
        }
    }

    /** 旧档位 "custom" 的组织集合（用户级 sys_user_org → 角色级 sys_role_org 回退）转 scope_config JSON；无则 null */
    private String legacyCustomConfigJson(SecurityUser user) {
        if (user == null || user.getUserId() == null) return null;
        try {
            java.util.List<java.util.Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT org_id, include_children FROM sys_user_org WHERE user_id = ?", user.getUserId());
            if (rows.isEmpty() && user.getRoleCodes() != null && !user.getRoleCodes().isEmpty()) {
                String ph = String.join(",", user.getRoleCodes().stream().map(r -> "?").toList());
                rows = jdbc.queryForList(
                        "SELECT DISTINCT org_id, include_children FROM sys_role_org WHERE role_code IN (" + ph + ")",
                        user.getRoleCodes().toArray());
            }
            if (rows.isEmpty()) return null;
            StringBuilder sb = new StringBuilder("[");
            for (java.util.Map<String, Object> r : rows) {
                Object orgId = r.get("org_id");
                if (orgId == null) continue;
                Object ic = r.get("include_children");
                boolean includeChildren = ic instanceof Number n ? n.intValue() == 1
                        : Boolean.TRUE.equals(ic) || "1".equals(String.valueOf(ic));
                if (sb.length() > 1) sb.append(',');
                sb.append("{\"orgId\":").append(orgId)
                        .append(",\"includeChildren\":").append(includeChildren).append('}');
            }
            sb.append(']');
            return sb.length() > 2 ? sb.toString() : null;
        } catch (Exception e) {
            log.warn("旧档位 custom 组织装载失败: {}", e.getMessage());
            return null;
        }
    }

    private static String normalizeLegacyLevel(String lvl) {
        String s = lvl.trim();
        String up = s.toUpperCase();
        java.util.Set<String> known = java.util.Set.of("ALL", "SELF", "MY_TEAM", "MY_DIRECT_REPORTS", "MY_DEPT", "MY_DEPT_SUB",
                "MY_PRIMARY_DEPT", "MY_PRIMARY_DEPT_SUB", "MY_OFFICE", "MY_OFFICE_SUB", "MY_REGION", "MY_REGION_SUB", "CUSTOM");
        if (known.contains(up)) return up;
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

    /** 从 sys_perm_grant 取锚点（主体优先级 USER>POSITION>ROLE；同主体任一 ORG 即 ORG）；无行回落 OWNER */
    public ScopeRequest.AnchorType anchorForUser(SecurityUser user, String actionCode) {
        List<java.util.Map<String, Object>> rows = preferredSubjectRows(grantRowsForUser(user, actionCode));
        if (rows.isEmpty()) return ScopeRequest.AnchorType.OWNER;
        for (java.util.Map<String, Object> r : rows) {
            if ("ORG".equals(String.valueOf(r.get("anchor")))) return ScopeRequest.AnchorType.ORG;
        }
        return ScopeRequest.AnchorType.OWNER;
    }

    /** 【P1-10 修复】新轨+集团收口(对账 WithinGroup 槽用; 与 scopeWithinGroup 同口径, 显式绕过读开关) */
    public ScopeDecision scopeWithinGroupForUser(SecurityUser user, String actionCode) {
        return scopeWithinGroupForUser(user, actionCode, null);
    }

    /** 【FILE-07】带锚点覆盖的集团收口版(对账锚点与旧轨 req 同源, 防双轨假差异) */
    public ScopeDecision scopeWithinGroupForUser(SecurityUser user, String actionCode,
                                                 ScopeRequest.AnchorType anchorOverride) {
        ScopeDecision d = scopeForUser(user, actionCode, anchorOverride);
        if (d == null || !d.isAll()) return d;
        Long g = com.aigicrm.common.scope.GroupScopeUtil.currentGroupOrNull();
        if (g == null) return ScopeDecision.none();
        List<Long> members = com.aigicrm.common.scope.GroupScopeUtil.userIdsInGroup(jdbc, g);
        ScopeDecision out = new ScopeDecision();
        out.setVisibleUserIds(members.isEmpty() ? List.of() : members);
        out.setVisibleDeptIds(List.of());
        return out;
    }

    /** 【WP8 对账】显式新轨解析(绕过读开关, 供对账工具/测试对比) */
    public ScopeDecision scopeNewTrack(SecurityUser user, String actionCode) {
        return scopeForUser(user, actionCode);
    }

    private ScopeDecision newTrackScope(SecurityUser user, PermActionRegistry.ActionDef def,
                                        ScopeRequest.AnchorType anchorOverride) {
        String resolveCode = resolveGrantCode(def);
        // 【文件专项 P0 修复】槽级聚合: (file,manage) 槽五个动作码共享同一槽配置
        List<GrantReader.GrantRow> grants = grantsForSlot(user, resolveCode);
        if (grants.isEmpty()) {
            return ScopeDecision.none(); // 无授权=无范围(fail-closed, 规格 §3.2 empty→NONE)
        }
        GrantGroups groups = groupGrants(user, grants);
        if (groups == null) return ScopeDecision.none(); // 未知 scope_type fail-closed
        if (groups.anyAll()) return ScopeDecision.all(); // 任一 all → 本集团不过滤(锁定决策#6)

        ScopeSets sets = buildScopeSets(user, groups);
        if (sets.owners().isEmpty() && sets.depts().isEmpty()) return ScopeDecision.none();

        // 【FILE-07】调用方显式锚点优先; 无请求锚点(会话入口 scope())按配置锚
        ScopeRequest.AnchorType anchor = anchorOverride != null
                ? anchorOverride : dominantAnchor(resolveCode, def);
        // 【PERM-CENTER-UNIFY-DELTA-20261228 Q2 对齐旧轨】以人为锚的档位(self/team/direct)即使带 ORG 锚也按负责人解析
        // （旧轨 resolveScopeLegacy anyPersonScoped 同款；否则 ORG 锚下 SELF 会被放大成本部门，E2-S3 教训）
        if (anchor == ScopeRequest.AnchorType.ORG && groups.deptBased().isEmpty()) {
            anchor = ScopeRequest.AnchorType.OWNER;
        }
        ScopeDecision d = anchor == ScopeRequest.AnchorType.ORG
                ? buildOrgDecision(sets)
                : buildOwnerDecision(user, sets.owners());
        return hasVisibleScope(d) ? d : ScopeDecision.none();
    }

    /** 视图别名无条件生效: 导出跟随列表(锁定决策#9 卡片=列表=导出)。 */
    private String resolveGrantCode(PermActionRegistry.ActionDef def) {
        String resolveCode = def.getCode();
        String alias = VIEW_ALIASES.get(resolveCode);
        return alias != null ? alias : resolveCode;
    }

    private record GrantGroups(List<ScopeSpec> deptBased, List<ScopeSpec> ownerBased, boolean anyAll) {}

    private record ScopeSets(Set<Long> owners, Set<Long> depts) {}

    /**
     * 【P0 三轮二修复 2026-11-13】按 grant 维度来源分组解析（DEPT 型 vs OWNER 型），
     * 未知 scope_type 直接返回 null（fail-closed）。任一 all 记录 anyAll。
     */
    private GrantGroups groupGrants(SecurityUser user, List<GrantReader.GrantRow> grants) {
        List<ScopeSpec> deptBased = new ArrayList<>();
        List<ScopeSpec> ownerBased = new ArrayList<>();
        boolean anyAll = false;
        for (GrantReader.GrantRow g : grants) {
            if (!isKnownScopeType(g.getScopeType())) {
                log.warn("[PermEpochKernel] 未知 scope_type={} action={} → fail-closed none", g.getScopeType(), g.getActionCode());
                return null;
            }
            ScopeSpec s = specResolver.resolve(user, g);
            if (s.isAll()) {
                anyAll = true;
                break;
            }
            if (isDeptBasedScope(g.getScopeType())) deptBased.add(s);
            else ownerBased.add(s);
        }
        return new GrantGroups(deptBased, ownerBased, anyAll);
    }

    /**
     * 单向补齐（各一次，无回灌）：DEPT 型部门 → 在职用户并入 OWNER 集合；
     * OWNER 型人员 → 兼职部门反查并入部门集合。nativeOwners 只含 OWNER 型+本人。
     */
    private ScopeSets buildScopeSets(SecurityUser user, GrantGroups groups) {
        Set<Long> nativeOwners = new HashSet<>();
        for (ScopeSpec s : groups.ownerBased()) nativeOwners.addAll(s.getOwnerIds());
        nativeOwners.add(user.getUserId());             // 本人恒含(旧轨 resolveUnion 同款)
        Set<Long> owners = new HashSet<>(nativeOwners);
        Set<Long> depts = new HashSet<>();
        for (ScopeSpec s : groups.deptBased()) depts.addAll(s.getDeptIds());
        owners.addAll(usersInDepts(depts));
        depts.addAll(deptsOfUsers(nativeOwners));
        return new ScopeSets(owners, depts);
    }

    private ScopeDecision buildOrgDecision(ScopeSets sets) {
        // ORG 锚: 部门维=DEPT 型部门 ∪ OWNER 型人员所属部门; 用户维=部门在职用户(A6 口径)
        ScopeDecision d = new ScopeDecision();
        d.setVisibleDeptIds(new ArrayList<>(sets.depts()));
        d.setVisibleUserIds(new ArrayList<>(usersInDepts(sets.depts())));
        return d;
    }

    private ScopeDecision buildOwnerDecision(SecurityUser user, Set<Long> owners) {
        // OWNER 锚: 用户维=OWNER 型人员 ∪ DEPT 型部门用户 ∪ 本人。
        // 【PERM-SCOPE-DELTA-20261202 Q1】上级/负责人两个系统级开关已下线——新轨同样只按授予表解析, 不再追加。
        ScopeDecision d = new ScopeDecision();
        owners.add(user.getUserId());
        d.setVisibleUserIds(new ArrayList<>(owners));
        d.setVisibleDeptIds(List.of()); // 镜像旧轨 OWNER 分支(deptIds 恒空 list)
        return d;
    }

    private boolean hasVisibleScope(ScopeDecision d) {
        List<Long> users = d.getVisibleUserIds();
        List<Long> depts = d.getVisibleDeptIds();
        return users == null || !users.isEmpty() || (depts != null && !depts.isEmpty());
    }

    /**
     * 【文件专项 P0 修复 2026-11-13】槽级授权聚合: 一槽多码(如 (file,manage) 五码)时,
     * 合并槽内全部码的 grant 行(去重)——任一码有 grant 即代表槽配置生效;
     * 单码槽退化为 grantsOf(code) 原语义。
     */
    private List<GrantReader.GrantRow> grantsForSlot(SecurityUser user, String actionCode) {
        String[] slot = registry.slotOf(actionCode);
        if (slot == null || slot.length == 0) return grantReader.grantsOf(user, actionCode);
        List<GrantReader.GrantRow> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        List<String> slotCodes = registry.codesOf(slot[0], slot[1]);
        // 【2026-12-29 修复】一槽多码聚合只认主体**实际持有**的槽码：迁移给所有角色回填了未持有码的 grant
        // （如 role 06 未持 file:acl:manage 却有 MY_DEPT_SUB 行），若把它并进来，在权限中心把其他 4 码收窄后
        // 仍会被遗留行拉回宽档。主体一个槽码都不持有（预览/对账/单测桩等非鉴权场景）时保持原全量聚合语义。
        Set<String> held = user != null && user.getPermissions() != null
                ? user.getPermissions() : Set.of();
        List<String> heldSlotCodes = slotCodes.stream().filter(held::contains).toList();
        List<String> aggregateCodes = heldSlotCodes.isEmpty() ? slotCodes : heldSlotCodes;
        for (String c : aggregateCodes) {
            for (GrantReader.GrantRow g : grantReader.grantsOf(user, c)) {
                String key = g.getSubjectType() + ":" + g.getSubjectId() + ":" + g.getScopeType() + ":" + g.getAnchor();
                if (seen.add(key)) out.add(g);
            }
        }
        // 【PERM-CENTER-UNIFY-DELTA-20261228】主体优先级 USER > POSITION > ROLE（与旧轨「首个匹配主体类型决定口径」一致：
        // 用户级覆盖角色级，不能因角色级 grant 更宽(如 ALL)被并集盖掉）
        boolean hasUser = out.stream().anyMatch(g -> "USER".equals(g.getSubjectType()));
        boolean hasPos = out.stream().anyMatch(g -> "POSITION".equals(g.getSubjectType()));
        if (hasUser) return out.stream().filter(g -> "USER".equals(g.getSubjectType())).toList();
        if (hasPos) return out.stream().filter(g -> "POSITION".equals(g.getSubjectType())).toList();
        return out;
    }

    /** DEPT 维授权(组织档): 解析产出部门集合, OWNER 锚消费时展开为部门用户 */
    private static boolean isDeptBasedScope(String scopeType) {
        return switch (scopeType == null ? "" : scopeType) {
            case "MY_DEPT", "MY_DEPT_SUB", "MY_PRIMARY_DEPT", "MY_PRIMARY_DEPT_SUB",
                 "MY_OFFICE", "MY_OFFICE_SUB", "MY_REGION", "MY_REGION_SUB", "CUSTOM" -> true;
            default -> false; // SELF / MY_TEAM / ALL / 未知
        };
    }

    /** 【P2 四轮修复】已知 scope_type 全集(12 档; 未知 → fail-closed none) */
    private static boolean isKnownScopeType(String scopeType) {
        return switch (scopeType == null ? "" : scopeType) {
            case "SELF", "MY_TEAM", "MY_DIRECT_REPORTS", "ALL",
                 "MY_DEPT", "MY_DEPT_SUB", "MY_PRIMARY_DEPT", "MY_PRIMARY_DEPT_SUB",
                 "MY_OFFICE", "MY_OFFICE_SUB", "MY_REGION", "MY_REGION_SUB", "CUSTOM" -> true;
            default -> false;
        };
    }

    // ==================== 旧轨(现有链路, WP8 前权威) ====================

    private ScopeDecision legacyScope(SecurityUser user, String actionCode) {
        PermActionRegistry.ActionDef def = registry.of(actionCode);
        String module = def != null ? def.getModule() : legacyModuleOf(actionCode);
        String action = legacySlotAction(actionCode);
        try {
            ScopeRequest req = ScopeRequest.builder()
                    .user(user)
                    .module(module)
                    .action(action)
                    // 【WP7 锚点保真】旧轨逐模块复刻现有锚点语义: 仅 customer 域读 anchorOf
                    // (P2-3 起列表/统计同源); 其余模块现有消费=resolveModuleUsers 2参 OWNER 硬编码,
                    // 切轨不得改变默认行为, 否则"默认轨=零行为变化"承诺即破。
                    .anchor(legacyAnchor(module, action))
                    .build();
            return legacyResolver.resolveScope(req);
        } catch (Exception e) {
            log.warn("旧轨范围解析失败 code={}: {}", actionCode, e.getMessage());
            return ScopeDecision.none();
        }
    }

    /** 旧轨锚点保真: customer=anchorOf 配置; 其余模块=OWNER(与 resolveModuleUsers 2参现状一致) */
    private ScopeRequest.AnchorType legacyAnchor(String module, String action) {
        if ("customer".equals(module)) {
            SecurityUser u = SecurityUtils.getCurrentUser();
            return rolePermScopeService.anchorOf(u, module, action);
        }
        return ScopeRequest.AnchorType.OWNER;
    }

    // ==================== 集团收口(复刻 resolveModuleUsersWithinGroup) ====================

    /**
     * scope() + WithinGroup 语义: 非 admin 的 all 收口到本集团成员集(无集团 fail-closed 空集);
     * admin 的 all 保持 null(平台全量)。供 task/score/system 等现有 WithinGroup 消费方切轨。
     */
    public ScopeDecision scopeWithinGroup(String actionCode) {
        ScopeDecision d = scope(actionCode);
        if (d == null || !d.isAll()) return d;
        Long g = com.aigicrm.common.scope.GroupScopeUtil.currentGroupOrNull();
        if (g == null) return ScopeDecision.none();
        ScopeDecision out = new ScopeDecision();
        List<Long> members = com.aigicrm.common.scope.GroupScopeUtil.userIdsInGroup(jdbc, g);
        out.setVisibleUserIds(members.isEmpty() ? List.of() : members);
        out.setVisibleDeptIds(List.of());
        return out;
    }

    /**
     * 码→旧轨 (module, action) 槽动作映射(消费面=role_perm_scope 14 轴; 与 V2026.11.13.3 回填同表)。
     * 未列出的码走注册表 action_code 兜底(其 scope_required=0 时本方法不会被消费)。
     */
    private String legacySlotAction(String code) {
        switch (code) {
            case "customer:view": return "view";
            case "customer:edit": return "edit";
            case "customer:delete": return "delete";
            case "customer:finance:edit": return "finance_edit";
            // 【PERM-CODE-TIER-DELTA-20261215】三个码各有独立档位(通用规则会把日期码算成 edit、把导入算成 import 以外的尾段)
            case "customer:date:edit": return "date_edit";
            case "customer:invoice-date:edit": return "invoice_date_edit";
            case "customer:import": return "import";
            // 【PERM-CODE-TIER-DELTA-20261215】用户管理三码共用「用户管理」档位(不再要求组织管理员身份)
            case "system:user:add":
            case "system:user:edit":
            case "system:user:delete": return "user_manage";
            case "file:view": return "view";
            // 【文件专项 P0 修复】manage 组五码(matrixActionOf 同表): upload/edit/share 旧表漏列,
            // 槽锚(dominantAnchor/legacyScope)须与 FolderPermissionService 消费一致
            case "file:upload":
            case "file:edit":
            case "file:share":
            case "file:acl:manage":
            case "file:folder:manage": return "manage";
            case "file:delete": return "delete";
            // 【PERM-CODE-TIER-DELTA-20261215】激励排行查看改读独立档 rank_view(统计仍读 stats_view)
            case "incentive:stats:view": return "stats_view";
            case "incentive:rank:view": return "rank_view";
            case "approval:view":
            case "reminder:view":
            case "sea:view":
            case "score:view":
            case "task:view":
            case "system:log:view": return "view";
            default:
                // 未列出的码: 走注册表 action_code 兜底(其 scope_required=0 时不会被旧轨消费)
                return actionCodeTail(code);
        }
    }

    private String actionCodeTail(String code) {
        int i = code.lastIndexOf(':');
        return i < 0 ? code : code.substring(i + 1);
    }

    private String legacyModuleOf(String code) {
        PermActionRegistry.ActionDef def = registry.of(code);
        if (def != null) return def.getModule();
        int i = code.indexOf(':');
        return i < 0 ? code : code.substring(0, i);
    }

    // ==================== 主导锚点 ====================

    /** 【ScopeQuery 消费】主导锚点判定单一入口(防两处实现漂移) */
    public ScopeRequest.AnchorType dominantAnchorForQuery(String actionCode, PermActionRegistry.ActionDef def) {
        return dominantAnchor(actionCode, def);
    }

    /** 主导锚点: 镜像旧轨 P2-3 口径——锚点以 role_perm_scope.anchorOf 配置为准(grant 行 anchor 仅双写参考) */
    private ScopeRequest.AnchorType dominantAnchor(String actionCode, PermActionRegistry.ActionDef def) {
        // 【PERM-CENTER-UNIFY-DELTA-20261228】优先从 sys_perm_grant 读锚点；授予表无行（未迁移/单测桩）回落旧配置锚点
        SecurityUser user = SecurityUtils.getCurrentUser();
        if (!grantRowsForUser(user, actionCode).isEmpty()) {
            return anchorForUser(user, actionCode);
        }
        String module = def != null ? def.getModule() : legacyModuleOf(actionCode);
        return rolePermScopeService.anchorOf(user, module, legacySlotAction(actionCode));
    }

    // ==================== 读开关 ====================

    /** perm.read.<module>: 'new' 走新轨, 其余(缺失/old/脏值)一律旧轨 */
    public String readMode(String module) {
        if (module == null || module.isBlank()) return "old";
        long now = System.currentTimeMillis();
        if (now >= switchCacheExpire) {
            synchronized (this) {
                if (now >= switchCacheExpire) {
                    readModeCache.clear();
                    switchCacheExpire = now + SWITCH_TTL_MS;
                }
            }
        }
        return readModeCache.computeIfAbsent(module, m -> {
            try {
                String v = configService.getValue(READ_SWITCH_PREFIX + m);
                return "new".equalsIgnoreCase(v == null ? "" : v.trim()) ? "new" : "old";
            } catch (Exception e) {
                return "old";
            }
        });
    }

    /** 模块读开关切换(管理端, WP8); 变更即失效缓存 */
    public void evictReadMode() {
        synchronized (this) {
            switchCacheExpire = 0;
            readModeCache.clear();
        }
    }
}
