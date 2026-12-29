package com.aigicrm.module.system.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.security.PermissionCacheService;
import com.aigicrm.security.SecurityAuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 【PERM-CENTER-UNIFY-DELTA-20261228 · 元数据 CRUD】权限中心「模块 → 菜单(资源) → 动作项」本身的管理。
 *
 * <p>三层数据：模块 = sys_perm_module（本单新增；名称/排序/启停）；菜单 = sys_resource（模块下分组，如 文件/文件夹）；
 * 动作项 = sys_action（权限码 + 名称 + 是否带数据范围 scope_required）。动作项是否带数据范围 = 授权树里该行是否出现
 * 11 档下拉；带数据范围时，档位按主体（角色/用户）在授权树里逐码选择（sys_perm_grant）。</p>
 *
 * <p>写操作同步副作用：
 * ① 新建/改名/删除动作项时同步 sys_menu 的按钮行（permission=code）——sys_role_menu 授权绑定按 sys_menu.permission
 *    匹配，没有这行「勾选授予」不会真正生效；② 同步 sys_permission_meta（/meta 的权限点元数据）；
 * ③ 写后 evictAll（清 GrantReader/PermActionRegistry 等缓存 + 推进 epoch，授权树/鉴权即时可见）；
 * ④ 删除有引用保护：模块下有菜单、菜单下有动作项、动作项已被授予（角色菜单或 grant）时拒绝删除，提示先清引用；
 * ⑤ 新建模块自动写读开关 {@code perm.read.<module>=new} 并清读模式缓存——否则新模块的权限码在运行期走旧轨
 *    （{@code AuthorizationService.readMode} 缺失键默认 old），权限中心勾选的范围不生效（2026-12-29 D1 修复）。</p>
 */
@Service
@RequiredArgsConstructor
public class PermMetaService {

    /**
     * 动作项业务排序（同一菜单内）：查看 → 管理 → 新增 → 编辑/改名 → 删除 → 导出 → 导入 → 下载 → 上传/分享 → 其它；
     * 同档按 sys_action.id 兜底。授权树 tree() 与权限目录 overview() 共用同一排序，避免「按 id 排 → 看着是乱的」。
     */
    public static final String ACTION_SORT_SQL =
            "CASE COALESCE(NULLIF(a.category, ''), 'other')"
                    + " WHEN 'view' THEN 10 WHEN 'create' THEN 20 WHEN 'update' THEN 30 WHEN 'delete' THEN 40"
                    + " WHEN 'share' THEN 50 WHEN 'export' THEN 60 WHEN 'import' THEN 70 WHEN 'download' THEN 80"
                    + " WHEN 'upload' THEN 85 WHEN 'manage' THEN 90 ELSE 95 END,"
                    + " CASE WHEN a.action_code = 'edit' THEN 0 WHEN a.action_code LIKE '%rename%' THEN 1 ELSE 2 END";

    /** 合法动作类型 key（顺序即分组展示顺序） */
    public static final List<String> CATEGORY_KEYS = List.of("view", "create", "update", "delete", "share",
            "export", "import", "download", "upload", "manage", "other");

    /** 动作类型分类（前端按此分组：查看/创建/更新/删除/分享/导出/导入/下载/上传/管理/其他）——与 ACTION_SORT_SQL 同口径 */
    public static String categoryOf(String actionCode) {
        if (actionCode == null) return "other";
        String c = actionCode.toLowerCase();
        if (c.endsWith("view")) return "view";
        if (c.equals("add") || c.equals("create") || c.endsWith("add") || c.endsWith("create")) return "create";
        if (c.equals("edit") || c.contains("rename") || c.endsWith("edit")) return "update";
        if (c.endsWith("delete") || c.endsWith("purge")) return "delete";
        if (c.equals("share")) return "share";
        if (c.endsWith("export")) return "export";
        if (c.endsWith("import")) return "import";
        if (c.equals("download")) return "download";
        if (c.equals("upload") || c.equals("replace")) return "upload";
        if (c.equals("manage") || c.endsWith("manage")) return "manage";
        return "other";
    }

    private static final Map<String, String> CATEGORY_LABELS = Map.ofEntries(
            Map.entry("view", "查看"), Map.entry("create", "创建"), Map.entry("update", "更新"),
            Map.entry("delete", "删除"), Map.entry("share", "分享"), Map.entry("export", "导出"),
            Map.entry("import", "导入"), Map.entry("download", "下载"), Map.entry("upload", "上传"),
            Map.entry("manage", "管理"), Map.entry("other", "其他"));

    /** 分类 key → 中文名；未知 key 回「其他」 */
    public static String categoryLabelByKey(String key) {
        return CATEGORY_LABELS.getOrDefault(key == null ? "other" : key, "其他");
    }

    /** 动作类型中文名（查看/创建/更新/删除/分享/…）：按 action_code 推导（无存储分类时的回退） */
    public static String categoryLabel(String actionCode) {
        return categoryLabelByKey(categoryOf(actionCode));
    }

    /** 归一化动作类型入参：合法 key 用之；缺省/非法按 action_code 推导 */
    public static String normalizeCategory(Object raw, String actionCode) {
        String s = raw == null ? "" : String.valueOf(raw).trim().toLowerCase();
        if (CATEGORY_KEYS.contains(s)) return s;
        return categoryOf(actionCode);
    }

    /** 模块/菜单编码：小写字母开头，字母数字下划线，≤30 位 */
    private static final Pattern CODE_PATTERN = Pattern.compile("^[a-z][a-z0-9_]{0,29}$");
    /** 权限码：module:action 或 module:sub:action（至少两段） */
    private static final Pattern PERMISSION_CODE_PATTERN = Pattern.compile("^[a-z][a-z0-9_]*(:[a-z0-9_-]+)+$");
    /** 【2026-12-29】系统内部维护码：授权树不展示、权限目录只读（停用会打瘫基础范围/法布施文件范围） */
    public static final java.util.Set<String> INTERNAL_CODES = java.util.Set.of(
            "system:base:scope", "fabushi:file_view");
    private static final int MAX_PERMISSION_CODE_LEN = 150;

    private final JdbcTemplate jdbc;
    private final PermissionCacheService permissionCacheService;
    private final SecurityAuditService securityAuditService;
    /** 【2026-12-29 D1】新建模块写 perm.read.<module>=new 后清读模式缓存（ObjectProvider 防依赖环） */
    private final org.springframework.beans.factory.ObjectProvider<com.aigicrm.common.auth.AuthorizationService> authorizationServiceProvider;

    // ==================== 管理视图：模块 → 菜单 → 动作项（含停用行） ====================

    public List<Map<String, Object>> overview() {
        Map<String, Map<String, Object>> mods = new LinkedHashMap<>();
        List<Map<String, Object>> mrows = jdbc.queryForList(
                "SELECT module_code, name, sort_order, status FROM sys_perm_module ORDER BY sort_order, module_code");
        for (Map<String, Object> r : mrows) {
            mods.put(str(r.get("module_code")), newModule(str(r.get("module_code")), str(r.get("name")),
                    intVal(r.get("sort_order"), 0), intVal(r.get("status"), 1)));
        }
        // 菜单顺序与主菜单一致：按该菜单下 *:view 动作在主菜单的 sort_order（联系人97 < 财务98；无 view 码的排后按 id）
        List<Map<String, Object>> rrows = jdbc.queryForList(
                "SELECT r.id, r.module_code, r.resource_code, r.name, r.status "
                        + "FROM sys_resource r "
                        + "LEFT JOIN (SELECT a2.resource_id AS rid, MIN(CASE WHEN a2.code LIKE '%:view' THEN m.sort_order END) AS vsort "
                        + "  FROM sys_action a2 LEFT JOIN sys_menu m ON m.permission = a2.code GROUP BY a2.resource_id) rs ON rs.rid = r.id "
                        + "ORDER BY r.module_code, COALESCE(rs.vsort, 999), r.id");
        Map<Long, Map<String, Object>> menusById = new LinkedHashMap<>();
        for (Map<String, Object> r : rrows) {
            String mcode = str(r.get("module_code"));
            Map<String, Object> module = mods.computeIfAbsent(mcode,
                    k -> newModule(k, k, 999, 1)); // 未登记模块的存量资源：按编码占位展示，便于补登记/删除
            Map<String, Object> menu = new LinkedHashMap<>();
            long rid = ((Number) r.get("id")).longValue();
            menu.put("id", rid);
            menu.put("moduleCode", mcode);
            menu.put("resourceCode", str(r.get("resource_code")));
            menu.put("name", str(r.get("name")));
            menu.put("status", intVal(r.get("status"), 1));
            menu.put("actions", new ArrayList<Map<String, Object>>());
            moduleMenus(module).add(menu);
            menusById.put(rid, menu);
        }
        // 【2026-12-28】名称与授权树同口径回退（sys_action.name 多等于码 → sys_permission_meta.name 中文名），
        // 并按「查看 → 管理 → 新增 → 编辑 → 删除 → 导出/导入/下载/上传 → 其它」业务序排（原先按 id → 看起来是乱的）
        List<Map<String, Object>> arows = jdbc.queryForList(
                "SELECT a.id, a.resource_id, a.action_code, a.code, "
                        + "COALESCE(NULLIF(a.name, a.code), NULLIF(pm.name, ''), a.code) AS display_name, "
                        + "a.category, a.scope_required, a.view_like, a.audit_level, a.status "
                        + "FROM sys_action a LEFT JOIN sys_permission_meta pm ON pm.code = a.code "
                        + "ORDER BY a.resource_id, " + ACTION_SORT_SQL + ", a.id");
        for (Map<String, Object> a : arows) {
            Map<String, Object> menu = menusById.get(((Number) a.get("resource_id")).longValue());
            if (menu == null) continue;
            String actionCode = str(a.get("action_code"));
            String cat = str(a.get("category"));
            if (cat.isEmpty()) cat = categoryOf(actionCode); // 存量未回填行按码推导
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", ((Number) a.get("id")).longValue());
            item.put("resourceId", ((Number) a.get("resource_id")).longValue());
            item.put("actionCode", actionCode);
            item.put("code", str(a.get("code")));
            item.put("category", cat);
            item.put("categoryLabel", categoryLabelByKey(cat));
            item.put("name", str(a.get("display_name")));
            item.put("scopeRequired", intVal(a.get("scope_required"), 0) == 1);
            item.put("viewLike", intVal(a.get("view_like"), 0) == 1);
            item.put("auditLevel", intVal(a.get("audit_level"), 0));
            item.put("status", intVal(a.get("status"), 1));
            item.put("protected", INTERNAL_CODES.contains(str(a.get("code"))));
            menuActions(menu).add(item);
        }
        return new ArrayList<>(mods.values());
    }

    private Map<String, Object> newModule(String code, String name, int sortOrder, int status) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("moduleCode", code);
        m.put("name", name);
        m.put("sortOrder", sortOrder);
        m.put("status", status);
        m.put("menus", new ArrayList<Map<String, Object>>());
        return m;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> moduleMenus(Map<String, Object> module) {
        return (List<Map<String, Object>>) module.get("menus");
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> menuActions(Map<String, Object> menu) {
        return (List<Map<String, Object>>) menu.get("actions");
    }

    // ==================== 模块 CRUD ====================

    @Transactional
    public Map<String, Object> createModule(Map<String, Object> body) {
        String code = str(body.get("moduleCode")).toLowerCase();
        String name = str(body.get("name"));
        if (!CODE_PATTERN.matcher(code).matches()) {
            throw new BusinessException(400, "模块编码不合法（小写字母开头，字母/数字/下划线，≤30 位）");
        }
        if (name.isEmpty()) throw new BusinessException(400, "模块名称不能为空");
        Integer dup = jdbc.queryForObject("SELECT COUNT(*) FROM sys_perm_module WHERE module_code = ?", Integer.class, code);
        if (dup != null && dup > 0) throw new BusinessException(400, "模块编码已存在: " + code);
        Integer maxSort = jdbc.queryForObject("SELECT COALESCE(MAX(sort_order), 0) FROM sys_perm_module", Integer.class);
        int sortOrder = intVal(body.get("sortOrder"), (maxSort == null ? 0 : maxSort) + 10);
        int status = intVal(body.get("status"), 1) == 0 ? 0 : 1;
        jdbc.update("INSERT INTO sys_perm_module (module_code, name, sort_order, status) VALUES (?,?,?,?)",
                code, name, sortOrder, status);
        // 【2026-12-29 D1】新模块默认走权限中心新轨：缺 perm.read.<module>=new 时 readMode 返回 old，勾选的范围不生效
        ensureReadModeNew(code);
        afterMetaChange("perm_meta_module_add", code + " " + name);
        return moduleView(code);
    }

    @Transactional
    public Map<String, Object> updateModule(String code, Map<String, Object> body) {
        Map<String, Object> row = moduleRow(code);
        if (row == null) throw new BusinessException(404, "模块不存在: " + code);
        String name = str(body.get("name"));
        if (name.isEmpty()) throw new BusinessException(400, "模块名称不能为空");
        int sortOrder = intVal(body.get("sortOrder"), intVal(row.get("sort_order"), 0));
        int status = intVal(body.get("status"), intVal(row.get("status"), 1)) == 0 ? 0 : 1;
        jdbc.update("UPDATE sys_perm_module SET name=?, sort_order=?, status=? WHERE module_code=?", name, sortOrder, status, code);
        afterMetaChange("perm_meta_module_edit", code + " " + name);
        return moduleView(code);
    }

    @Transactional
    public void deleteModule(String code) {
        if (moduleRow(code) == null) throw new BusinessException(404, "模块不存在: " + code);
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM sys_resource WHERE module_code = ?", Integer.class, code);
        if (n != null && n > 0) throw new BusinessException(400, "模块下还有菜单，请先删除菜单");
        jdbc.update("DELETE FROM sys_perm_module WHERE module_code = ?", code);
        // 清理新建模块时自动写的读开关（无菜单/动作引用后才可删），避免残留孤儿配置
        jdbc.update("DELETE FROM sys_config WHERE config_key = ?",
                com.aigicrm.common.auth.AuthorizationService.READ_SWITCH_PREFIX + code);
        evictReadModeCache();
        afterMetaChange("perm_meta_module_del", code);
    }

    /** 【2026-12-29 D1】新建模块的读开关 upsert 为 new（已存在同键也覆盖），并清 AuthorizationService 30s 读模式缓存。 */
    private void ensureReadModeNew(String moduleCode) {
        jdbc.update("INSERT INTO sys_config (config_key, config_value, description) VALUES (?, 'new', ?) "
                        + "ON DUPLICATE KEY UPDATE config_value = VALUES(config_value), description = VALUES(description)",
                com.aigicrm.common.auth.AuthorizationService.READ_SWITCH_PREFIX + moduleCode,
                "权限中心新轨读开关（模块新建自动置 new）");
        evictReadModeCache();
    }

    private void evictReadModeCache() {
        com.aigicrm.common.auth.AuthorizationService auth = authorizationServiceProvider.getIfAvailable();
        if (auth != null) auth.evictReadMode();
    }

    private Map<String, Object> moduleRow(String code) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT module_code, name, sort_order, status FROM sys_perm_module WHERE module_code = ?", code);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private Map<String, Object> moduleView(String code) {
        Map<String, Object> row = moduleRow(code);
        if (row == null) return Map.of();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("moduleCode", str(row.get("module_code")));
        m.put("name", str(row.get("name")));
        m.put("sortOrder", intVal(row.get("sort_order"), 0));
        m.put("status", intVal(row.get("status"), 1));
        return m;
    }

    // ==================== 菜单（sys_resource）CRUD ====================

    @Transactional
    public Map<String, Object> createMenu(Map<String, Object> body) {
        String moduleCode = str(body.get("moduleCode"));
        String resourceCode = str(body.get("resourceCode")).toLowerCase();
        String name = str(body.get("name"));
        if (moduleCode.isEmpty()) throw new BusinessException(400, "请选择模块");
        if (!CODE_PATTERN.matcher(resourceCode).matches()) {
            throw new BusinessException(400, "菜单编码不合法（小写字母开头，字母/数字/下划线，≤30 位）");
        }
        if (name.isEmpty()) throw new BusinessException(400, "菜单名称不能为空");
        Integer mn = jdbc.queryForObject("SELECT COUNT(*) FROM sys_perm_module WHERE module_code = ?", Integer.class, moduleCode);
        if (mn == null || mn == 0) throw new BusinessException(400, "模块不存在: " + moduleCode);
        Integer dup = jdbc.queryForObject("SELECT COUNT(*) FROM sys_resource WHERE module_code = ? AND resource_code = ?",
                Integer.class, moduleCode, resourceCode);
        if (dup != null && dup > 0) throw new BusinessException(400, "该模块下菜单编码已存在: " + resourceCode);
        int status = intVal(body.get("status"), 1) == 0 ? 0 : 1;
        jdbc.update("INSERT INTO sys_resource (module_code, resource_code, name, tenant_column, default_anchor, object_policy, status) "
                        + "VALUES (?,?,?,'tenant_id','OWNER','NONE',?)",
                moduleCode, resourceCode, name, status);
        Long id = jdbc.queryForObject("SELECT id FROM sys_resource WHERE module_code = ? AND resource_code = ?",
                Long.class, moduleCode, resourceCode);
        afterMetaChange("perm_meta_menu_add", moduleCode + "/" + resourceCode + " " + name);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", id);
        out.put("moduleCode", moduleCode);
        out.put("resourceCode", resourceCode);
        return out;
    }

    @Transactional
    public Map<String, Object> updateMenu(Long id, Map<String, Object> body) {
        Map<String, Object> row = resourceRow(id);
        if (row == null) throw new BusinessException(404, "菜单不存在");
        String name = body.get("name") == null ? str(row.get("name")) : str(body.get("name"));
        if (name.isEmpty()) throw new BusinessException(400, "菜单名称不能为空");
        int status = intVal(body.get("status"), intVal(row.get("status"), 1)) == 0 ? 0 : 1;
        jdbc.update("UPDATE sys_resource SET name=?, status=? WHERE id=?", name, status, id);
        afterMetaChange("perm_meta_menu_edit", str(row.get("module_code")) + "/" + str(row.get("resource_code")) + " " + name);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", id);
        out.put("moduleCode", str(row.get("module_code")));
        out.put("resourceCode", str(row.get("resource_code")));
        out.put("name", name);
        out.put("status", status);
        return out;
    }

    @Transactional
    public void deleteMenu(Long id) {
        Map<String, Object> row = resourceRow(id);
        if (row == null) throw new BusinessException(404, "菜单不存在");
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM sys_action WHERE resource_id = ?", Integer.class, id);
        if (n != null && n > 0) throw new BusinessException(400, "菜单下还有动作项，请先删除动作项");
        jdbc.update("DELETE FROM sys_resource WHERE id = ?", id);
        afterMetaChange("perm_meta_menu_del", str(row.get("module_code")) + "/" + str(row.get("resource_code")));
    }

    private Map<String, Object> resourceRow(Long id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, module_code, resource_code, name, status FROM sys_resource WHERE id = ?", id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    // ==================== 动作项（sys_action + sys_menu 按钮行）CRUD ====================

    @Transactional
    public Map<String, Object> createAction(Map<String, Object> body) {
        Long resourceId = longVal(body.get("resourceId"));
        String code = str(body.get("code"));
        String name = str(body.get("name"));
        if (resourceId == null) throw new BusinessException(400, "请选择菜单");
        Map<String, Object> res = resourceRow(resourceId);
        if (res == null) throw new BusinessException(404, "菜单不存在");
        String moduleCode = str(res.get("module_code"));
        if (code.isEmpty() || code.length() > MAX_PERMISSION_CODE_LEN || !PERMISSION_CODE_PATTERN.matcher(code).matches()) {
            throw new BusinessException(400, "权限码不合法（示例: customer:view / customer:date:edit）");
        }
        if (!code.startsWith(moduleCode + ":")) {
            throw new BusinessException(400, "权限码必须以模块编码开头: " + moduleCode + ":");
        }
        if (name.isEmpty()) throw new BusinessException(400, "动作项名称不能为空");
        Integer dup = jdbc.queryForObject("SELECT COUNT(*) FROM sys_action WHERE code = ?", Integer.class, code);
        if (dup != null && dup > 0) throw new BusinessException(400, "权限码已存在: " + code);
        String actionCode = code.substring(moduleCode.length() + 1).replace(':', '_').replace('-', '_');
        Integer dup2 = jdbc.queryForObject("SELECT COUNT(*) FROM sys_action WHERE resource_id = ? AND action_code = ?",
                Integer.class, resourceId, actionCode);
        if (dup2 != null && dup2 > 0) throw new BusinessException(400, "同菜单下动作编码重复: " + actionCode);
        int scopeRequired = intVal(body.get("scopeRequired"), 0) == 1 ? 1 : 0;
        int viewLike = intVal(body.get("viewLike"), 0) == 1 ? 1 : 0;
        int status = intVal(body.get("status"), 1) == 0 ? 0 : 1;
        // 【2026-12-29】动作类型分类：入参合法值优先，否则按 action_code 推导（查看/创建/更新/删除/分享/…）
        String category = normalizeCategory(body.get("category"), actionCode);
        jdbc.update("INSERT INTO sys_action (resource_id, action_code, code, name, scope_required, view_like, audit_level, status, category) "
                        + "VALUES (?,?,?,?,?,?,0,?,?)",
                resourceId, actionCode, code, name, scopeRequired, viewLike, status, category);
        // 同步 sys_menu 按钮行（授权绑定按 sys_menu.permission 匹配；无此行则「勾选授予」不生效）
        Integer menuRows = jdbc.queryForObject("SELECT COUNT(*) FROM sys_menu WHERE permission = ?", Integer.class, code);
        if (menuRows == null || menuRows == 0) {
            Long parentId = siblingMenuParent(resourceId, code);
            jdbc.update("INSERT INTO sys_menu (parent_id, menu_name, menu_type, permission, sort_order, visible, status) "
                            + "VALUES (?,?,3,?,0,1,?)",
                    parentId, name, code, status);
        }
        // 同步权限点元数据（/meta 从 sys_permission_meta 读；表缺失时不阻断）
        // 【2026-12-29 Phase1】范围来源标注：新建带数据范围的动作为 TIER（独立档位），否则 NONE（全局/入口）
        try {
            jdbc.update("INSERT IGNORE INTO sys_permission_meta (code, name, type, module, scope_mode, scope_source) VALUES (?,?,'BUTTON',?,'NONE',?)",
                    code, name, moduleCode, scopeRequired == 1 ? "TIER" : "NONE");
        } catch (Exception ignore) {
            // 元数据表未就绪：权限码本身已入库，不影响授权树
        }
        afterMetaChange("perm_meta_action_add", code + " " + name);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("code", code);
        out.put("actionCode", actionCode);
        out.put("resourceId", resourceId);
        out.put("category", category);
        return out;
    }

    /** 新动作项的 sys_menu 按钮行挂到同菜单（resource）已有兄弟动作项所在父菜单下；没有兄弟则挂根（0） */
    private Long siblingMenuParent(Long resourceId, String selfCode) {
        try {
            List<Long> pid = jdbc.queryForList(
                    "SELECT m.parent_id FROM sys_menu m JOIN sys_action a ON a.code = m.permission "
                            + "WHERE a.resource_id = ? AND a.code <> ? AND m.menu_type = 3 AND m.parent_id IS NOT NULL LIMIT 1",
                    Long.class, resourceId, selfCode);
            if (!pid.isEmpty() && pid.get(0) != null) return pid.get(0);
        } catch (Exception ignore) {
            // 兄弟查询失败：回退根挂（0）
        }
        return 0L;
    }

    @Transactional
    public Map<String, Object> updateAction(Long id, Map<String, Object> body) {
        Map<String, Object> row = actionRow(id);
        if (row == null) throw new BusinessException(404, "动作项不存在");
        String code = str(row.get("code"));
        if (INTERNAL_CODES.contains(code)) throw new BusinessException(400, "系统内部码不可通过权限目录修改: " + code);
        String name = body.get("name") == null ? str(row.get("name")) : str(body.get("name"));
        if (name.isEmpty()) throw new BusinessException(400, "动作项名称不能为空");
        int oldScopeRequired = intVal(row.get("scope_required"), 0) == 1 ? 1 : 0;
        int scopeRequired = intVal(body.get("scopeRequired"), oldScopeRequired) == 1 ? 1 : 0;
        // 【2026-12-29 P0-3】不允许在权限目录里翻转「是否带数据范围」：1→0 会让 scope() 直接返回 all 旁路范围，
        // 0→1 会让既有 ALL 占位行把持有人放大成全公司；需要变更须走迁移并重置既有 grant。
        if (scopeRequired != oldScopeRequired) {
            throw new BusinessException(400, "动作项的数据范围标记不可通过权限目录修改（如需变更请走迁移并重置既有授权范围）");
        }
        int viewLike = intVal(body.get("viewLike"), intVal(row.get("view_like"), 0)) == 1 ? 1 : 0;
        int auditLevel = intVal(body.get("auditLevel"), intVal(row.get("audit_level"), 0));
        int status = intVal(body.get("status"), intVal(row.get("status"), 1)) == 0 ? 0 : 1;
        // 【2026-12-29】动作类型分类：未传保持原值（空则按码推导），传了按合法 key 归一
        String actionCode = str(row.get("action_code"));
        String storedCat = str(row.get("category"));
        if (storedCat.isEmpty()) storedCat = categoryOf(actionCode);
        String category = body.get("category") == null ? storedCat : normalizeCategory(body.get("category"), actionCode);
        jdbc.update("UPDATE sys_action SET name=?, scope_required=?, view_like=?, audit_level=?, status=?, category=? WHERE id=?",
                name, scopeRequired, viewLike, auditLevel, status, category, id);
        // 名称/状态同步到 sys_menu 与权限点元数据
        // 【2026-12-29 P2】名称只同步按钮行（menu_type=3），页面菜单行（menu_type=2）的标题不被动
        jdbc.update("UPDATE sys_menu SET menu_name=? WHERE permission=? AND menu_type=3", name, code);
        // 【2026-12-29 修复】状态同步全部菜单行：此前只改 menu_type=3，页面级码（如 customer:view）停用后
        // sys_menu 仍 status=1 → selectPermissionsByUserId 继续放行、注册表却掉码 → 静默回退旧轨/失控。
        jdbc.update("UPDATE sys_menu SET status=? WHERE permission=?", status, code);
        try {
            jdbc.update("UPDATE sys_permission_meta SET name=? WHERE code=?", name, code);
        } catch (Exception ignore) {
            // 元数据表未就绪：不阻断
        }
        afterMetaChange("perm_meta_action_edit", code + " " + name);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", id);
        out.put("code", code);
        out.put("name", name);
        out.put("scopeRequired", scopeRequired);
        out.put("status", status);
        out.put("category", category);
        out.put("categoryLabel", categoryLabelByKey(category));
        return out;
    }

    @Transactional
    public void deleteAction(Long id) {
        Map<String, Object> row = actionRow(id);
        if (row == null) throw new BusinessException(404, "动作项不存在");
        String code = str(row.get("code"));
        if (INTERNAL_CODES.contains(code)) throw new BusinessException(400, "系统内部码不可通过权限目录删除: " + code);
        Integer grants = jdbc.queryForObject("SELECT COUNT(*) FROM sys_perm_grant WHERE action_code = ?", Integer.class, code);
        if (grants != null && grants > 0) {
            throw new BusinessException(400, "该动作项已有数据范围授权，请先在授权树取消勾选/范围后再删除");
        }
        Integer bound = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_role_menu rm JOIN sys_menu m ON m.id = rm.menu_id WHERE m.permission = ?",
                Integer.class, code);
        if (bound != null && bound > 0) {
            throw new BusinessException(400, "该动作项已授予角色，请先在授权树取消勾选后再删除");
        }
        jdbc.update("DELETE FROM sys_action WHERE id = ?", id);
        // 【2026-12-29 P2】只删按钮行（menu_type=3），不删页面菜单行
        jdbc.update("DELETE FROM sys_menu WHERE permission = ? AND menu_type = 3", code);
        try {
            jdbc.update("DELETE FROM sys_permission_meta WHERE code = ?", code);
        } catch (Exception ignore) {
            // 元数据表未就绪：不阻断
        }
        afterMetaChange("perm_meta_action_del", code);
    }

    private Map<String, Object> actionRow(Long id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, resource_id, action_code, code, name, scope_required, view_like, audit_level, status, category "
                        + "FROM sys_action WHERE id = ?", id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    // ==================== helpers ====================

    private void afterMetaChange(String action, String detail) {
        permissionCacheService.evictAll();
        securityAuditService.permissionChange(action, detail);
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }

    private static Long longVal(Object o) {
        if (o == null) return null;
        if (o instanceof Number num) return num.longValue();
        try {
            String s = String.valueOf(o).trim();
            return s.isEmpty() ? null : Long.valueOf(s);
        } catch (Exception e) {
            return null;
        }
    }

    private static int intVal(Object o, int def) {
        if (o == null) return def;
        if (o instanceof Boolean b) return b ? 1 : 0;
        if (o instanceof Number num) return num.intValue();
        try {
            return Integer.parseInt(String.valueOf(o).trim());
        } catch (Exception e) {
            return def;
        }
    }
}
