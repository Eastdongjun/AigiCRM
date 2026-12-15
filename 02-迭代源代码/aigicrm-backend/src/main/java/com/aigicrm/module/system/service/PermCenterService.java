package com.aigicrm.module.system.service;

import com.aigicrm.common.enums.RoleCode;
import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.common.scope.ScopeDecision;
import com.aigicrm.common.scope.ScopeRequest;
import com.aigicrm.module.customer.service.CustomerService;
import com.aigicrm.module.incentive.service.IncentiveService;
import com.aigicrm.module.sea.entity.BizSeaConfig;
import com.aigicrm.module.sea.service.SeaConfigService;
import com.aigicrm.security.SecurityUser;
import com.aigicrm.security.UserDetailsServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 【统一权限配置中心 2026-11-03 用户裁决"门面统一"】生效预览(只读)。
 *
 * 【需求】管理员配完权限立刻看到"某个用户真实拥有什么", 不用猜、不用拿真人账号试
 * 【方法】对目标 userId 用 UserDetailsServiceImpl 重建完整 SecurityUser(与每请求鉴权同链路),
 *         再喂给各引擎现成的解析方法(OrgScopeResolver/SeaConfigService/IncentiveService)
 * 【业务规则】只读不落库; 管理员目标用户全量可见; 数字=范围口径如实呈现
 *             (可见客户数不含运行时规则引擎条件, 预览只表达范围维度)
 * 【注意】不做任何写操作; 范围/功能/公海/激励/文件授权/菜单可见性走真实引擎同源解析;
 *         对象级(本人恒管/上级链)与规则条件不在预览计算(notCovered 如实标注)——
 *         【T8 2026-11-12】原"与真实请求判定零漂移"表述已改为上述诚实口径(未覆盖项显式列出)
 */
@Service
@RequiredArgsConstructor
public class PermCenterService {
    // P0-5 batch A: duplicated string literals (Sonar java:S1192)
    private static final String LIT_CUSTOMER = "customer";
    private static final String LIT_INCENTIVE = "incentive";
    // 预览行的三个计数键(与前端生效预览表列一致)
    private static final String KEY_VISIBLE_USERS = "visibleUserCount";
    private static final String KEY_VISIBLE_DEPTS = "visibleDeptCount";
    private static final String KEY_VISIBLE_CUSTOMERS = "visibleCustomerCount";


    private final UserDetailsServiceImpl userDetailsService;
    private final OrgScopeResolver scopeResolver;
    private final RolePermScopeService rolePermScopeService;
    private final SeaConfigService seaConfigService;
    private final IncentiveService incentiveService;
    private final CustomerService customerService;
    // 【T8 2026-11-12】预览补齐三块: 文件授权/菜单可见性/规则指纹(此前只 5 键, 注释却称"零漂移")
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    private final com.aigicrm.module.file.mapper.BizFolderTypeDefaultMapper folderTypeDefaultMapper;
    private final com.aigicrm.module.system.mapper.SysRoleMapper roleMapper;
    private final com.aigicrm.module.system.mapper.SysPermissionRuleMapper permissionRuleMapper;

    /** 预览的范围解析目标(与前端权限矩阵 PERMISSION_SCOPE_TARGETS 映射同源; 2026-11-03 对账=摘死配置+补漏配) */
    private static final String[][] SCOPE_TARGETS = {
            {LIT_CUSTOMER, "view", "客户·查看"},
            {LIT_CUSTOMER, "edit", "客户·编辑"},
            {LIT_CUSTOMER, "delete", "客户·删除"},
            {LIT_CUSTOMER, "finance_edit", "开票回款·编辑"},
            // 【PERM-CODE-TIER-DELTA-20261215】三个新档位槽: 注册日 / 最近开票日各按自己的档判,
            // 客户导入只能把客户导给档位内的人(与前端 PermScopeManager.PERMISSION_SCOPE_TARGETS 同步)
            {LIT_CUSTOMER, "date_edit", "注册日·修改(customer:date:edit)"},
            {LIT_CUSTOMER, "invoice_date_edit", "最近开票日·修改(customer:invoice-date:edit)"},
            {LIT_CUSTOMER, "import", "客户导入(customer:import)"},
            {"reminder", "view", "提醒·查看"},
            {"approval", "view", "审批·查看"},
            {"task", "view", "任务·查看"},
            {"sea", "view", "公海·查看"},
            {"system", "view", "日志·查看(system:log:view, 审计日志共用)"},
            // 【PERM-CODE-TIER-DELTA-20261215】用户管理: 用户新增 / 编辑 / 删除按这一档判
            {"system", "user_manage", "用户管理(system:user:add / edit / delete)"},
            // 【2026-11-03 范围对账】摘 incentive/file 死配置行, 补 score 真消费行。
            // 【WP1.5 2026-11-13 锁定决策#7】(statistics,view) 数据范围档退役: statistics:view
            // 只做入口码, 统计可见人员改按来源动作 (customer,view) 单一源(CustomerVisibilityService),
            // 与 PermScopeManager 前端映射/CONSUMED_AXIS/V2026.11.13.1 存量清理四处同步
            {"score", "view", "学分·查看"},
            // 【2026-11-05 用户拍板 B"四项激励独立数据范围"】激励统计查看改读 stats_view 这一档
            // 【PERM-CODE-TIER-DELTA-20261215】激励排行查看改读独立的 rank_view 档，两码各选各的档位
            {LIT_INCENTIVE, "stats_view", "四项激励·统计数据范围(激励统计查看)"},
            {LIT_INCENTIVE, "rank_view", "四项激励·排行数据范围(激励排行查看)"},
            // 【法布施一期 2026-11-15】团队统计独立档(照 incentive stats_view 模式), 与前端
            // PermScopeManager.PERMISSION_SCOPE_TARGETS 的 fabushi:stats:view 行 parity 同步
            {"fabushi", "stats_view", "法布施·团队统计数据范围"},
    };

    /** 范围解析目标清单的只读副本；ModuleScopeModelsTest 据此对账"每个槽都登记了范围模型"(新增槽只改这里会红) */
    public static String[][] scopeTargets() {
        String[][] copy = new String[SCOPE_TARGETS.length][];
        for (int i = 0; i < SCOPE_TARGETS.length; i++) {
            copy[i] = SCOPE_TARGETS[i].clone();
        }
        return copy;
    }

    public Map<String, Object> preview(Long userId) {
        SecurityUser target = (SecurityUser) userDetailsService.loadUserByUsername(String.valueOf(userId));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("user", buildUserInfo(target));
        data.put("permissions", new ArrayList<>(target.getPermissions()));
        // 范围解析表: 每个真实消费范围的权限码 → 生效范围/锚点/可见人数(可见客户数仅客户查看行)
        data.put("scopes", buildScopeRows(target));
        // 公海各池判定(引擎方法本就接受任意 SecurityUser)
        data.put("seaPools", buildPoolRows(target));
        // 激励专项授权四开关(无行=默认: 分享可见开, 其余关)
        data.put(LIT_INCENTIVE, buildIncentiveGrant(target));
        // 【T8 2026-11-12】文件授权清单: 该用户命中的类型/夹例外授权行
        data.put("fileGrants", buildFileGrants(target, userId));
        data.put("menuVisibility", buildMenuVisibility(userId));
        data.put("ruleEngine", buildRuleEngine(target));
        // 【T8】诚实标注: 对象级(本人恒管/上级链)不在本预览计算——实际以文件页行级判定为准
        data.put("notCovered", List.of(
                "对象级授权(上传者本人恒管/上级链可管)：未在预览计算，实际以文件页行级判定(row.perms)为准",
                "逐夹 ACL 历史转换行：已由类型默认授权体系取代，存量行只读展示于文件权限页"));
        return data;
    }

    private Map<String, Object> buildUserInfo(SecurityUser target) {
        Map<String, Object> userInfo = new LinkedHashMap<>();
        userInfo.put("userId", target.getUserId());
        userInfo.put("username", target.getUsername());
        userInfo.put("realName", target.getRealName());
        userInfo.put("roleCodes", target.getRoleCodes());
        userInfo.put("dataScope", target.getDataScope());
        // 【PERM-SCOPE-DELTA-20261202】预览给管理员看中文档位, 不再让人翻译裸码; 标签来自后端枚举单一源
        userInfo.put("dataScopeLabel", labelOf(target.getDataScope()));
        Map<String, String> moduleScopes = new LinkedHashMap<>();
        for (String module : com.aigicrm.common.scope.ModuleScopeModels.moduleModels().keySet()) {
            moduleScopes.put(module, rolePermScopeService.effectiveScopeCode(target, module, "view"));
        }
        moduleScopes.put("statistics", moduleScopes.get(LIT_CUSTOMER));
        userInfo.put("moduleScopes", moduleScopes);
        userInfo.put("moduleScopeLabels", labelMapOf(moduleScopes));
        userInfo.put("scopeModuleLabels", com.aigicrm.common.scope.ModuleScopeModels.moduleLabels());
        userInfo.put("scopeModels", com.aigicrm.common.scope.ModuleScopeModels.asMap());
        userInfo.put("scopeModelLabels", com.aigicrm.common.scope.ModuleScopeModels.labels());
        userInfo.put("scopeModelShortLabels", com.aigicrm.common.scope.ModuleScopeModels.shortLabels());
        userInfo.put("scopeTiers", com.aigicrm.common.scope.ModuleScopeModels.tiers());
        userInfo.put("scopeDefault", com.aigicrm.common.scope.ModuleScopeModels.defaultTier());
        userInfo.put("admin", target.hasRole(RoleCode.ADMIN.getCode()));
        return userInfo;
    }

    private static String labelOf(String code) {
        return code == null ? null : com.aigicrm.common.enums.DataScopeType.fromCode(code).getLabel();
    }

    /** 模块 → 展示文案: 走档位的模块=中文档位; 公海/激励/文件=模型短标签(与 /auth/info 同口径) */
    private static Map<String, String> labelMapOf(Map<String, String> scopesByModule) {
        Map<String, String> out = new LinkedHashMap<>();
        scopesByModule.forEach((module, code) -> out.put(module,
                com.aigicrm.common.scope.ModuleScopeModels.displayLabel(module, "view", labelOf(code))));
        return out;
    }

    private List<Map<String, Object>> buildScopeRows(SecurityUser target) {
        List<Map<String, Object>> scopes = new ArrayList<>();
        for (String[] t : SCOPE_TARGETS) {
            scopes.add(buildScopeRow(target, t));
        }
        return scopes;
    }

    private Map<String, Object> buildScopeRow(SecurityUser target, String[] t) {
        String module = t[0];
        String action = t[1];
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("module", module);
        row.put("action", action);
        row.put("label", t[2]);
        List<String> effective = rolePermScopeService.effectiveScopes(target, module, action);
        String tierLabel = effective == null || effective.isEmpty() ? "默认"
                : effective.stream().map(PermCenterService::labelOf).distinct().collect(java.util.stream.Collectors.joining("、"));
        String model = com.aigicrm.common.scope.ModuleScopeModels.modelOf(module, action);
        row.put("scopeModel", model);
        if (!com.aigicrm.common.scope.ModuleScopeModels.TIER.equals(model)) {
            // 公海(池名单)这类非档位模型: 档位名/锚点/可见人数对它没有意义, 显示"范围在哪配"的短标签, 其余留空让前端画"—"
            // (默认范围行的档位会按通配落到这些槽上, 把它当档位显示会误导——UI 端到端实测补)
            row.put("scope", model);
            row.put("scopeLabel", com.aigicrm.common.scope.ModuleScopeModels.displayLabel(module, action, tierLabel));
            row.put("anchor", null);
            row.put(KEY_VISIBLE_USERS,null);
            row.put(KEY_VISIBLE_DEPTS,null);
            return row;
        }
        // 【PERM-SCOPE-DELTA-20261202】中文档位(多码并集逐个翻译), 管理员核对不用再查枚举
        row.put("scope", effective == null || effective.isEmpty() ? "默认" : String.join(",", effective));
        row.put("scopeLabel", tierLabel);
        ScopeRequest.AnchorType anchor = rolePermScopeService.anchorOf(target, module, action);
        row.put("anchor", anchor.name());
        ScopeRequest req = ScopeRequest.builder().user(target).module(module).action(action).anchor(anchor).build();
        applyVisibleCounts(row, scopeResolver.resolveScope(req));
        if (LIT_CUSTOMER.equals(module) && "view".equals(action)) {
            row.put(KEY_VISIBLE_CUSTOMERS,customerService.countByScopeFor(target));
        }
        return row;
    }

    private void applyVisibleCounts(Map<String, Object> row, ScopeDecision d) {
        if (d.isAll()) {
            row.put(KEY_VISIBLE_USERS,-1); // -1 = 全部(前端显示"全部")
            return;
        }
        List<Long> uids = d.getVisibleUserIds();
        row.put(KEY_VISIBLE_USERS,uids == null ? 0 : uids.size());
        List<Long> deptIds = d.getVisibleDeptIds();
        row.put(KEY_VISIBLE_DEPTS,deptIds == null ? 0 : deptIds.size());
    }

    private List<Map<String, Object>> buildPoolRows(SecurityUser target) {
        List<Map<String, Object>> pools = new ArrayList<>();
        for (BizSeaConfig pool : seaConfigService.list()) {
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("poolId", pool.getId());
            p.put("poolName", pool.getPoolName());
            p.put("status", pool.getStatus());
            p.put("view", seaConfigService.hasPoolPerm(pool.getId(), SeaConfigService.PERM_VIEW, target));
            p.put("edit", seaConfigService.hasPoolPerm(pool.getId(), SeaConfigService.PERM_EDIT, target));
            p.put("delete", seaConfigService.hasPoolPerm(pool.getId(), SeaConfigService.PERM_DELETE, target));
            p.put("claim", seaConfigService.hasPoolPerm(pool.getId(), SeaConfigService.PERM_CLAIM, target));
            pools.add(p);
        }
        return pools;
    }

    private Map<String, Object> buildIncentiveGrant(SecurityUser target) {
        Map<String, Object> grant = new LinkedHashMap<>();
        Map<String, Object> row = incentiveService.grantRow(target.getUserId());
        grant.put("canViewShared", row.isEmpty() ? Boolean.TRUE : flag(row, "can_view_shared", true));
        grant.put("canViewAll", row.isEmpty() ? Boolean.FALSE : flag(row, "can_view_all", false));
        grant.put("canEdit", row.isEmpty() ? Boolean.FALSE : flag(row, "can_edit", false));
        grant.put("canDelete", row.isEmpty() ? Boolean.FALSE : flag(row, "can_delete", false));
        return grant;
    }

    /** 【T8 2026-11-12】文件授权清单: ROLE 按角色码匹配 / USER 按 id，含已过期行如实展示 expired=true。 */
    private List<Map<String, Object>> buildFileGrants(SecurityUser target, Long userId) {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        java.util.Set<Long> roleIds = new java.util.HashSet<>();
        java.util.Map<Long, String> roleNames = new java.util.HashMap<>();
        for (com.aigicrm.module.system.entity.SysRole r : roleMapper.selectList(null)) {
            roleNames.put(r.getId(), r.getRoleName());
            if (r.getRoleCode() != null && target.getRoleCodes().contains(r.getRoleCode())) roleIds.add(r.getId());
        }
        List<Map<String, Object>> fileGrants = new ArrayList<>();
        for (com.aigicrm.module.file.entity.BizFolderTypeDefault g : folderTypeDefaultMapper.selectList(null)) {
            if (matchesGrantSubject(g, roleIds, userId)) {
                fileGrants.add(buildFileGrantRow(g, target, roleNames, now));
            }
        }
        return fileGrants;
    }

    private boolean matchesGrantSubject(com.aigicrm.module.file.entity.BizFolderTypeDefault g,
                                        java.util.Set<Long> roleIds, Long userId) {
        if ("USER".equals(g.getSubjectType())) return userId.equals(g.getSubjectId());
        return "ROLE".equals(g.getSubjectType()) && roleIds.contains(g.getSubjectId());
    }

    private Map<String, Object> buildFileGrantRow(com.aigicrm.module.file.entity.BizFolderTypeDefault g,
                                                  SecurityUser target, java.util.Map<Long, String> roleNames,
                                                  java.time.LocalDateTime now) {
        Map<String, Object> fg = new LinkedHashMap<>();
        fg.put("objectType", g.getObjectType());
        fg.put("folderType", g.getFolderType());
        fg.put("folderId", g.getFolderId());
        fg.put("scopeLevel", g.getScopeLevel());
        fg.put("perms", g.getPerms());
        fg.put("subjectType", g.getSubjectType());
        fg.put("subjectName", "USER".equals(g.getSubjectType()) ? target.getRealName() : roleNames.get(g.getSubjectId()));
        fg.put("expiresAt", g.getExpiresAt());
        fg.put("expired", g.getExpiresAt() != null && g.getExpiresAt().isBefore(now));
        // 【DEC-020 2026-12-06】私人空间仅上传者本人可访问: 这类授权行运行期不生效, 预览如实标出(旧表行的 folder_type
        // 对「私人类型」与「定向到私人夹」两种行都是 private)
        fg.put("ineffective", "private".equals(g.getFolderType()));
        return fg;
    }

    /** 【T8】菜单可见性: 该用户 role_menu 可见菜单行(名称/路径/类型), 与侧栏渲染同源(status=1)。 */
    private Map<String, Object> buildMenuVisibility(Long userId) {
        // 【D1 修复 2026-11-16】ORDER BY 的 sort_order/id 不在 SELECT 列表 → MySQL 3065
        // (DISTINCT 与排序列必须同列表)。包一层派生表：内层去重并携带排序列，外层只回传三列。
        List<Map<String, Object>> menus = jdbc.queryForList(
                "SELECT t.menu_name, t.path, t.menu_type FROM (" +
                "SELECT DISTINCT m.menu_name, m.path, m.menu_type, m.sort_order, m.id FROM sys_menu m " +
                "JOIN sys_role_menu rm ON rm.menu_id = m.id " +
                "JOIN sys_user_role ur ON ur.role_id = rm.role_id " +
                "WHERE ur.user_id = ? AND m.status = 1" +
                ") t ORDER BY t.sort_order, t.id", userId);
        Map<String, Object> menuVisibility = new LinkedHashMap<>();
        menuVisibility.put("menuCount", menus.size());
        menuVisibility.put("menus", menus);
        return menuVisibility;
    }

    /** 【T8】规则引擎指纹: 生产实况=零绑定(权限维度全面核查 2026-11-09 实证), 指纹恒空属正常。 */
    private Map<String, Object> buildRuleEngine(SecurityUser target) {
        List<com.aigicrm.module.system.entity.SysPermissionRule> rules = permissionRuleMapper.selectList(null);
        Map<String, Object> ruleEngine = new LinkedHashMap<>();
        ruleEngine.put("boundRules", rules == null ? 0 : rules.size());
        ruleEngine.put("fingerprint", com.aigicrm.common.engine.PermissionRuleEngine
                .evaluateForEntity(rules == null ? List.of() : rules, target, LIT_CUSTOMER));
        ruleEngine.put("note", "规则条件不参与上方范围数字；当前规则绑定数为 0 时指纹恒空属正常(生产实况)");
        return ruleEngine;
    }

    private boolean flag(Map<String, Object> row, String column, boolean defaultValue) {
        Object v = row.get(column);
        if (v == null) return defaultValue;
        return Integer.valueOf(1).equals(((Number) v).intValue());
    }
}
