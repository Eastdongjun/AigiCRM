package com.aigicrm.module.system.service;

import com.aigicrm.common.auth.PermissionDependencyRules;
import com.aigicrm.module.system.entity.SysMenu;
import com.aigicrm.module.system.mapper.SysMenuMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 权限点元数据(2026-11-15 权限体系收口·注册表轻量版)。
 *
 * <p>以 sys_menu 为数据源, 叠加运行期语义: 类型(菜单/按钮/字段)、父码、数据范围轴、
 * adminOnly/requiresOrgAdmin、废弃/无端点标记、字段码依赖。前端权限中心据此渲染标签、
 * 置灰依赖与范围控件, 不再各自硬编码。</p>
 *
 * <p>P1 后续可落 sys_permission_meta 表做单一事实源; 本类先保证“码有元数据、前后端同源”。</p>
 */
@Service
@RequiredArgsConstructor
public class PermissionMetadataService {
    // P0-5 batch A: duplicated string literals (Sonar java:S1192)
    private static final String LIT_STATS_VIEW = "stats_view";
    private static final String LIT_FABUSHI = "fabushi";
    private static final String LIT_CUSTOMER = "customer";
    private static final String LIT_SYSTEM = "system";
    private static final String LIT_USER_MANAGE = "user_manage";
    private static final String LIT_MODULE = "module";
    private static final String LIT_SCOPE_AXIS = "scopeAxis";
    private static final String LIT_DEPRECATED = "deprecated";


    private final SysMenuMapper menuMapper;
    private final JdbcTemplate jdbc;

    /** 权限码 → 后端真实消费的 (module, action) 数据范围轴(与 RolePermScopeService.CONSUMED_AXIS 对齐) */
    public static final Map<String, String[]> SCOPE_AXIS = Map.ofEntries(
            Map.entry("customer:view", new String[]{LIT_CUSTOMER, "view"}),
            Map.entry("customer:edit", new String[]{LIT_CUSTOMER, "edit"}),
            Map.entry("customer:delete", new String[]{LIT_CUSTOMER, "delete"}),
            Map.entry("customer:finance:edit", new String[]{LIT_CUSTOMER, "finance_edit"}),
            // 【PERM-CODE-TIER-DELTA-20261215】三个码从「跟随客户·编辑 / 无范围」改成各有自己的档位
            Map.entry("customer:date:edit", new String[]{LIT_CUSTOMER, "date_edit"}),
            Map.entry("customer:invoice-date:edit", new String[]{LIT_CUSTOMER, "invoice_date_edit"}),
            Map.entry("customer:import", new String[]{LIT_CUSTOMER, "import"}),
            Map.entry("reminder:view", new String[]{"reminder", "view"}),
            Map.entry("approval:view", new String[]{"approval", "view"}),
            Map.entry("task:view", new String[]{"task", "view"}),
            Map.entry("sea:view", new String[]{"sea", "view"}),
            Map.entry("system:log:view", new String[]{LIT_SYSTEM, "view"}),
            // 【PERM-CODE-TIER-DELTA-20261215】用户管理档位: 三个码共用 (system, user_manage)
            Map.entry("system:user:add", new String[]{LIT_SYSTEM, LIT_USER_MANAGE}),
            Map.entry("system:user:edit", new String[]{LIT_SYSTEM, LIT_USER_MANAGE}),
            Map.entry("system:user:delete", new String[]{LIT_SYSTEM, LIT_USER_MANAGE}),
            Map.entry("score:view", new String[]{"score", "view"}),
            Map.entry("incentive:stats:view", new String[]{"incentive", LIT_STATS_VIEW}),
            // 【PERM-CODE-TIER-DELTA-20261215】激励排行查看改读独立档 rank_view(原与统计共用 stats_view)
            Map.entry("incentive:rank:view", new String[]{"incentive", "rank_view"}),
            Map.entry("fabushi:stats:view", new String[]{LIT_FABUSHI, LIT_STATS_VIEW}),
            Map.entry("fabushi:view", new String[]{LIT_FABUSHI, "file_view"}),
            Map.entry("fabushi:file:delete", new String[]{LIT_FABUSHI, "file_delete"}),
            Map.entry("file:version:rollback", new String[]{"file", "version_rollback"}));

    /** 仅平台管理员可用的功能码(授权给非 admin 角色 = 死配置) */
    public static final Set<String> ADMIN_ONLY = Set.of(
            "system:group:add", "system:group:edit", "system:group:delete", "system:task:run",
            "system:recycle:restore", "system:recycle:purge", "system:recycle:export", "file:acl:manage");

    /**
     * 持码仍需组织管理员身份(canManageUser)。
     * 【PERM-CODE-TIER-DELTA-20261215】2026-12-15 起为空: 用户新增 / 编辑 / 删除不再要求组织管理员身份,
     * 改按档位槽 (system, user_manage) 判(管理员在权限中心给这三个码选档位, 勾给谁谁生效)。
     * 常量保留: /auth/info 的元数据里仍有 requiresOrgAdmin 这一栏, 前端据此画「需组织管理员」标签。
     */
    public static final Set<String> REQUIRES_ORG_ADMIN = Set.of();

    /** 无独立后端端点/纯前端或旁路码(契约校验白名单) */
    public static final Set<String> NO_ENDPOINT = Set.of(
            "incentive:view-all", "incentive:view-shared",
            "incentive:person-rank:export", "incentive:rank:export",
            "system:role:grant", "system:menu:edit");

    private static final Set<String> FIELD_CODES = Set.of(
            "customer:date:edit", "customer:invoice-date:edit");

    private static final Map<String, String> GROUP_OF_PREFIX = Map.of(
            "finance", "客户管理", "contact", "客户管理", "ranking", "统计分析", LIT_FABUSHI, "法布施");

    /** 全部权限点元数据(优先读 sys_permission_meta 注册表, 表未就绪时回退 sys_menu 推导) */
    public List<Map<String, Object>> list() {
        List<Map<String, Object>> fromTable = readRegistryTable();
        if (!fromTable.isEmpty()) return fromTable;
        return buildFromMenu();
    }

    /** 读 sys_permission_meta(表未建/查询失败 → 空, 调用方回退) */
    private List<Map<String, Object>> readRegistryTable() {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT code, name, type, module, parent_code, scope_module, scope_action, scope_mode, "
                            + "admin_only, requires_org_admin, deprecated, no_endpoint, depends_on "
                            + "FROM sys_permission_meta ORDER BY code");
            List<Map<String, Object>> out = new ArrayList<>();
            for (Map<String, Object> row : rows) {
                String code = str(row.get("code"));
                if (code == null || code.isBlank()) continue;
                String scopeModule = str(row.get("scope_module"));
                String scopeAction = str(row.get("scope_action"));
                Map<String, Object> meta = new LinkedHashMap<>();
                meta.put("code", code);
                meta.put("name", str(row.get("name")));
                meta.put("type", str(row.get("type")));
                meta.put(LIT_MODULE, str(row.get(LIT_MODULE)));
                meta.put("group", GROUP_OF_PREFIX.get(str(row.get(LIT_MODULE))));
                meta.put("parentCode", str(row.get("parent_code")));
                if (scopeModule == null) {
                    meta.put(LIT_SCOPE_AXIS, null);
                } else {
                    meta.put(LIT_SCOPE_AXIS, Map.of(LIT_MODULE, scopeModule, "action",
                            scopeAction == null ? "view" : scopeAction));
                }
                meta.put("scopeMode", str(row.get("scope_mode")));
                meta.put("adminOnly", bool(row.get("admin_only")));
                meta.put("requiresOrgAdmin", bool(row.get("requires_org_admin")));
                meta.put(LIT_DEPRECATED, bool(row.get(LIT_DEPRECATED)));
                meta.put("noEndpoint", bool(row.get("no_endpoint")));
                meta.put("dependsOn", str(row.get("depends_on")));
                out.add(meta);
            }
            return out;
        } catch (Exception e) {
            return List.of();
        }
    }

    private static String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    private static boolean bool(Object v) {
        if (v == null) return false;
        if (v instanceof Boolean b) return b;
        if (v instanceof Number n) return n.intValue() != 0;
        return "1".equals(String.valueOf(v)) || "true".equalsIgnoreCase(String.valueOf(v));
    }

    /** 注册表未就绪时的回退: 从 sys_menu + 静态语义推导 */
    private List<Map<String, Object>> buildFromMenu() {
        List<SysMenu> all = menuMapper.selectList(null);
        Map<Long, SysMenu> byId = new LinkedHashMap<>();
        for (SysMenu m : all) {
            if (m.getId() != null) byId.put(m.getId(), m);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (SysMenu m : all) {
            menuMeta(m, byId).ifPresent(out::add);
        }
        return out;
    }

    /** 单条菜单 → 权限元数据；无权限码返回 null（S3776 拆分，语义原样）。 */
    private java.util.Optional<Map<String, Object>> menuMeta(SysMenu m, Map<Long, SysMenu> byId) {
        String code = m.getPermission();
        if (code == null || code.isBlank()) return java.util.Optional.empty();
        String prefix = code.contains(":") ? code.substring(0, code.indexOf(':')) : code;
        String parentCode = parentPermission(m, byId);
        String type = resolveType(m, code);
        String[] axis = SCOPE_AXIS.get(code);
        String dependsOn = PermissionDependencyRules.REQUIRES.get(code);
        String scopeMode = axis != null ? "DIRECT" : (dependsOn != null ? "INHERIT" : "NONE");

        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("code", code);
        meta.put("name", m.getMenuName());
        meta.put("type", type);
        meta.put(LIT_MODULE, prefix);
        meta.put("group", GROUP_OF_PREFIX.getOrDefault(prefix, null));
        meta.put("parentCode", parentCode);
        meta.put(LIT_SCOPE_AXIS, axis == null ? null : Map.of(LIT_MODULE, axis[0], "action", axis[1]));
        meta.put("scopeMode", scopeMode);
        meta.put("adminOnly", ADMIN_ONLY.contains(code));
        meta.put("requiresOrgAdmin", REQUIRES_ORG_ADMIN.contains(code));
        meta.put(LIT_DEPRECATED, m.getStatus() != null && m.getStatus() == 0);
        meta.put("noEndpoint", NO_ENDPOINT.contains(code));
        meta.put("dependsOn", dependsOn);
        return java.util.Optional.of(meta);
    }

    private String parentPermission(SysMenu m, Map<Long, SysMenu> byId) {
        if (m.getParentId() == null || byId.get(m.getParentId()) == null) return null;
        String p = byId.get(m.getParentId()).getPermission();
        return (p != null && !p.isBlank()) ? p : null;
    }

    private String resolveType(SysMenu m, String code) {
        if (FIELD_CODES.contains(code)) return "FIELD";
        Integer t = m.getMenuType();
        if (t != null && t == 1) return "MENU";
        return "BUTTON";
    }
}
