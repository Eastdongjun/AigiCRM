package com.aigicrm.module.system.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.common.scope.ScopeConfig;
import com.aigicrm.common.scope.ScopeRequest;
import com.aigicrm.security.SecurityUser;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 角色-模块-动作 数据范围(权限体系重构 2026-08-10)。
 * 核心: 每个权限 = 功能(谁能做, RBAC) × 范围(对谁的数据, 本服务)。
 * 未配置某(角色,模块,动作) → 查看沿用角色 data_scope; 编辑/删除/分享等默认 self(仅本人, 兼容现状)。
 */
@Service
@RequiredArgsConstructor
public class RolePermScopeService {
    // P0-5 batch A: duplicated string literals (Sonar java:S1192)
    private static final String LIT_REGION = "region";
    private static final String LIT_OFFICE = "office";
    private static final String LIT_CUSTOM = "custom";
    private static final String LIT_SCOPE_LEVEL = "scope_level";
    private static final String LIT_ANCHOR = "anchor";
    private static final String LIT_OWNER = "OWNER";
    private static final String LIT_MODULE = "module";
    private static final String LIT_ACTION = "action";
    private static final String LIT_X = "权限范围配置读取失败，暂不可用";
    private static final String LIT_WILDCARD = "*";
    private static final String LIT_REGION_ONLY = "region_only";
    private static final String LIT_OFFICE_ONLY = "office_only";
    private static final String LIT_DIRECT = "direct";
    private static final String LIT_TEAM = "team";
    private static final String LIT_SELF = "self";

    /**
     * 合法范围级别（与 DataScopeType 的 11 档一致; dept_and_children/org_and_children 为历史遗留值,
     * 解析器按 dept/org_and_children 语义处理）。档位清单以 DataScopeType 为单一源，这里只做白名单。
     */
    private static final java.util.Set<String> VALID_SCOPES = java.util.Set.of(
            "all", LIT_CUSTOM, LIT_REGION, LIT_REGION_ONLY, LIT_OFFICE, LIT_OFFICE_ONLY,
            "dept", "dept_and_children", "org", "org_and_children", LIT_TEAM, LIT_DIRECT, LIT_SELF);

    /** 以"人"为锚的档位：保存时锚点恒为 OWNER（Q2：仅本人严格=本人，ORG 锚会把它放大成本部门） */
    private static final java.util.Set<String> PERSON_SCOPES = java.util.Set.of(LIT_SELF, LIT_DIRECT, LIT_TEAM);

    /** 短 TTL 本地缓存(30s): effectiveScopes 在 canView/canEdit/canDelete 热路径上, 避免每判定 1 条 JDBC */
    private static final long CACHE_TTL_MS = 30_000L;
    private final ConcurrentHashMap<String, CacheEntry> cache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AnchorCacheEntry> anchorCache = new ConcurrentHashMap<>();

    private record CacheEntry(String value, long expireAt) {
        boolean expired() { return System.currentTimeMillis() >= expireAt; }
    }

    private record AnchorCacheEntry(ScopeRequest.AnchorType anchor, long expireAt) {
        boolean expired() { return System.currentTimeMillis() >= expireAt; }
    }

    /**
     * 【T7 2026-11-12】动作轴消费档白名单(与 scripts/check-scope-axis-contract.sh 声明表同源,
     * 契约④双向对账防两处漂移): 写入面校验——后端永不消费的 (module,action) 档位拒绝入库,
     * 防"勾了不生效"的死配置新增(存量死档清单见 docs/permission/role-perm-scope-dead-configs.md,
     * 属数据治理另走清理迁移)。`*` 通配仅限历史存量行, 配置面禁写。
     */
    private static final java.util.Set<String> CONSUMED_AXIS = java.util.Set.of(
            "customer|view", "customer|edit", "customer|delete", "customer|finance_edit",
            // 【PERM-CODE-TIER-DELTA-20261215】注册日 / 最近开票日 / 客户导入 三个独立档位(V2026.12.15.1 回填)
            "customer|date_edit", "customer|invoice_date_edit", "customer|import",
            "file|view", "file|manage", "file|delete", "file|version_rollback",
            "fabushi|file_view", "fabushi|file_delete",
            // 【WP1.5 2026-11-13 锁定决策#7】statistics|view 数据范围档退役: statistics:view 只做入口码,
            // 统计项按来源动作(customer:view 等)过滤——本表移除后写入面拒绝新增该档(存量行走清理迁移)
            "sea|view", "incentive|stats_view",
            // 【PERM-CODE-TIER-DELTA-20261215】激励排行独立档位(V2026.12.15.1 从 stats_view 逐行拷贝回填)
            "incentive|rank_view",
            "task|view", "score|view", "system|view",
            // 【PERM-CODE-TIER-DELTA-20261215】用户管理档位: 用户新增 / 编辑 / 删除按它判, 不再要求组织管理员身份
            "system|user_manage",
            "approval|view", "reminder|view",
            // 【法布施一期 2026-11-15】团队统计独立数据范围档(照 incentive stats_view 拍板 B 模式,
            // V2026.11.16.1 从 (incentive,stats_view) 逐行拷贝回填; 内容流社区型全员可见不设范围档)
            "fabushi|stats_view");

    private final JdbcTemplate jdbc;
    private final com.aigicrm.security.PermissionCacheService permissionCacheService;
    // 【2026-11-03 权限中心 B2】范围配置变更记 sys_rule_version(审计时间线)
    private final com.aigicrm.module.system.mapper.SysRuleVersionMapper ruleVersionMapper;

    /** 【B2 审计】记一条范围变更版本(old 须在写入前读出; 失败不阻断主流程) */
    private void recordScopeVersion(String assigneeType, String assigneeKey, String module, String action,
                                     String oldValue, String newValue) {
        try {
            com.aigicrm.module.system.entity.SysRuleVersion rv = new com.aigicrm.module.system.entity.SysRuleVersion();
            rv.setRuleKey("perm_scope:" + assigneeType + ":" + assigneeKey + ":" + module + ":" + action);
            rv.setOldValue(oldValue);
            rv.setNewValue(newValue);
            rv.setRemark("数据范围/锚点配置");
            try {
                var user = com.aigicrm.security.SecurityUtils.getCurrentUser();
                if (user != null) {
                    rv.setOperatorId(user.getUserId());
                    rv.setOperatorName(user.getUsername());
                }
            } catch (Exception ignore) {
                // 无会话上下文时 operator 为空
            }
            ruleVersionMapper.insert(rv);
        } catch (Exception e) {
            // 版本记录失败不阻断配置变更(旁路降级, 与 SysConfigService.recordRuleVersion 同口径)
        }
    }

    /** 【2026-08-14 缓存自愈】全局权限版本递增：范围配置变更影响所有用户，evict 漏网/Redis 写失败时缓存与 DB 版本比对自愈 */
    private void bumpAllPermVersions() {
        jdbc.update("UPDATE sys_user SET perm_version = perm_version + 1");
    }

    /** 【批③ 正交配置层】按用户装载全量范围配置(USER/POSITION/ROLE 三级; 登录时写入 SecurityUser.scopeConfigs)。
     *  装载序 USER→POSITION→ROLE 即优先级编码——OrgScopeResolver.configuredScopeCodes 取首个有匹配的主体
     *  (2026-08-11 P2 已接入解析链路)。注: effectiveScopes/configsFor 当前无生产调用方(运行时解析走 OrgScopeResolver)。 */
    public List<ScopeConfig> loadScopeConfigs(Long userId, List<String> roleCodes, List<Long> positionIds) {
        List<ScopeConfig> all = new ArrayList<>();
        try {
            if (userId != null) {
                all.addAll(queryConfigs("assignee_type='USER' AND assignee_key=?", String.valueOf(userId)));
            }
            if (positionIds != null) {
                for (Long pid : positionIds) {
                    all.addAll(queryConfigs("assignee_type='POSITION' AND assignee_key=?", String.valueOf(pid)));
                }
            }
            if (roleCodes != null) {
                for (String rc : roleCodes) {
                    all.addAll(queryConfigs("assignee_type='ROLE' AND assignee_key=?", rc));
                }
            }
        } catch (Exception e) {
            // 【PR-01 P1-08 2026-09-18 fail-closed】配置表缺失/查询失败不再降级为空
            // （此前返回已加载/空配置，后续回退角色旧 dataScope，可能放宽到更宽范围）。
            // 授权元数据不可用即明确 503，调用方不得用未经证实的默认范围继续放行。
            throw new BusinessException(503, LIT_X);
        }
        return all;
    }

    private List<ScopeConfig> queryConfigs(String where, String key) {
        // 【审查 perm-5 2026-10-18】确定性排序: 同键历史重复行取最早一条(id ASC), 消除读序漂移
        return jdbc.query("SELECT assignee_type, assignee_key, module, action, scope_level, anchor FROM role_perm_scope WHERE " + where + " ORDER BY id ASC",
                (rs, i) -> {
                    ScopeConfig c = new ScopeConfig();
                    c.setAssigneeType(rs.getString("assignee_type"));
                    c.setAssigneeKey(rs.getString("assignee_key"));
                    c.setModule(rs.getString(LIT_MODULE));
                    c.setAction(rs.getString(LIT_ACTION));
                    c.setScopeLevel(rs.getString(LIT_SCOPE_LEVEL));
                    c.setAnchor(rs.getString(LIT_ANCHOR));
                    return c;
                }, key);
    }

    /** 从 SecurityUser 内存配置读取 (module,action) 的显式配置(三级按装载序;
     *  运行时优先级判定由 OrgScopeResolver.configuredScopeCodes 承担——此处为并集读取, 供非解析场景/审计用) */
    public List<ScopeConfig> configsFor(SecurityUser user, String module, String action) {
        if (user == null || user.getScopeConfigs() == null) return List.of();
        List<ScopeConfig> out = new ArrayList<>();
        for (ScopeConfig c : user.getScopeConfigs()) {
            if (module.equals(c.getModule()) && action.equals(c.getAction())) out.add(c);
        }
        return out;
    }

    /** 有效范围 code 列表(多主体并集; 空=未配置走默认) */
    public List<String> effectiveScopes(SecurityUser user, String module, String action) {
        // 【批③ 正交配置层】读内存配置(scopeConfigs 三级并集, 无优先级)——热路径零 DB
        List<String> codes = memoryScopes(user, module, action);
        // 内存未命中(如缓存重组前/规则引擎直调)回退查库(30s JDBC 缓存)
        if (codes.isEmpty() && user != null && user.getRoleCodes() != null) {
            codes = roleScopes(user, module, action);
        }
        if (!codes.isEmpty()) return codes;
        return defaultScopes(user, action);
    }

    /** 内存配置: 与解析器同口径——首条命中的主体类型决定, 同主体内精确行优先、没有则跟「默认范围行」(模块通配+动作通配) */
    private List<String> memoryScopes(SecurityUser user, String module, String action) {
        if (user == null || user.getScopeConfigs() == null || user.getScopeConfigs().isEmpty()) return new ArrayList<>();
        return new ArrayList<>(collectScopedCodes(user, module, action));
    }

    /**
     * 库读兜底(内存配置未装载时): 各角色的精确行优先; 都没有精确行时跟各角色的默认范围行。
     * 【PERM-SCOPE-DELTA-20261202 UI 端到端实测补】此前只认精确行——权限中心生效预览里, 没单独配置的权限码
     * 显示"仅本人", 而实际解析按默认范围行走; anchorOf 的按人档判断也跟着看错。
     */
    private List<String> roleScopes(SecurityUser user, String module, String action) {
        if (user == null || user.getRoleCodes() == null) return new ArrayList<>();
        List<String> codes = new ArrayList<>();
        for (String roleCode : user.getRoleCodes()) {
            String scope = lookup(roleCode, module, action);
            if (scope != null) codes.add(scope);
        }
        if (!codes.isEmpty()) return codes;
        for (String roleCode : user.getRoleCodes()) {
            String scope = lookup(roleCode, "*", "*");
            if (scope != null) codes.add(scope);
        }
        return codes;
    }

    private List<String> defaultScopes(SecurityUser user, String action) {
        if ("view".equals(action)) {
            if (user != null && user.getDataScopes() != null && !user.getDataScopes().isEmpty()) {
                return new ArrayList<>(user.getDataScopes());
            }
            return List.of(user != null && user.getDataScope() != null ? user.getDataScope() : "self");
        }
        return List.of("self"); // 编辑/删除/分享等默认仅本人(兼容现状)
    }

    /** 查询单个 (角色,模块,动作) 的范围; 无配置返回 null(30s 本地缓存) */
    public String lookup(String roleCode, String module, String action) {
        String key = roleCode + ":" + module + ":" + action;
        CacheEntry hit = cache.get(key);
        if (hit != null && !hit.expired()) {
            return hit.value();
        }
        try {
            List<String> rows = jdbc.queryForList(
                    "SELECT scope_level FROM role_perm_scope WHERE role_code=? AND module=? AND action=? ORDER BY id ASC LIMIT 1",
                    String.class, roleCode, module, action);
            String value = rows.isEmpty() ? null : rows.get(0);
            cache.put(key, new CacheEntry(value, System.currentTimeMillis() + CACHE_TTL_MS));
            return value;
        } catch (Exception e) {
            // 【PR-01 N-04 2026-09-18 fail-closed】DB 异常不再返 null 伪装"未配置"
            // （调用方会回退默认 dataScope，可能比显式配置更宽）。未知即 503。
            throw new BusinessException(503, LIT_X);
        }
    }

    /** 当前用户任一角色是否显式配置了 (module,action) 范围(用于区分"配置了"与"未配置走默认") */
    public boolean hasConfigured(SecurityUser user, String module, String action) {
        if (user == null || user.getRoleCodes() == null) return false;
        for (String roleCode : user.getRoleCodes()) {
            if (lookup(roleCode, module, action) != null) return true;
        }
        return false;
    }

    /** 有效范围 code 列表(多角色并集; 空=未配置走默认) —— 供统一数据访问层直接获取配置码 */
    public List<String> configuredScopes(SecurityUser user, String module, String action) {
        List<String> codes = new ArrayList<>();
        if (user != null && user.getRoleCodes() != null) {
            for (String roleCode : user.getRoleCodes()) {
                String scope = lookup(roleCode, module, action);
                if (scope != null) codes.add(scope);
            }
        }
        return codes;
    }

    /**
     * 【2026-11-15 小程序范围摘要】返回用户在指定模块/动作上的有效范围 code。
     * 优先级与 OrgScopeResolver 一致：USER > POSITION > ROLE；精确(module,action) > 通配(*,*)；
     * 同层多角色取最宽；无显式配置回退用户最宽基础范围。
     */
    public String effectiveScopeCode(SecurityUser user, String module, String action) {
        if (user == null) return null;
        if (user.getScopeConfigs() != null && !user.getScopeConfigs().isEmpty()) {
            List<String> codes = collectScopedCodes(user, module, action);
            if (!codes.isEmpty()) {
                return widestScopeCode(codes);
            }
        }
        return user.getWidestDataScope();
    }

    /** 同类型主体下，(module,action) 精确优先、通配兜底的范围码集合。 */
    private List<String> collectScopedCodes(SecurityUser user, String module, String action) {
        String seenType = null;
        List<String> exact = new ArrayList<>();
        List<String> wildcard = new ArrayList<>();
        for (ScopeConfig c : user.getScopeConfigs()) {
            if (scopeConfigMatches(c, module, action) && hasScopeLevel(c)) {
                seenType = collectFromConfig(c, module, action, seenType, exact, wildcard);
            }
        }
        return !exact.isEmpty() ? exact : wildcard;
    }

    /** 首条命中的主体类型决定全量口径；同类型才收集（精确/通配分桶），返回当前生效类型。 */
    private String collectFromConfig(ScopeConfig c, String module, String action, String seenType,
                                     List<String> exact, List<String> wildcard) {
        String type = c.getAssigneeType() != null ? c.getAssigneeType() : "ROLE";
        String effectiveType = seenType == null ? type : seenType;
        if (effectiveType.equals(type)) {
            if (isExactScopeConfig(c, module, action)) {
                exact.add(c.getScopeLevel());
            } else {
                wildcard.add(c.getScopeLevel());
            }
        }
        return effectiveType;
    }

    private boolean scopeConfigMatches(ScopeConfig c, String module, String action) {
        String cMod = c.getModule() != null ? c.getModule() : "";
        String cAct = c.getAction() != null ? c.getAction() : "";
        return (cMod.equals(module) || "*".equals(cMod)) && (cAct.equals(action) || "*".equals(cAct));
    }

    private boolean hasScopeLevel(ScopeConfig c) {
        return c.getScopeLevel() != null && !c.getScopeLevel().isBlank();
    }

    private boolean isExactScopeConfig(ScopeConfig c, String module, String action) {
        return c.getModule().equals(module) && c.getAction().equals(action);
    }

    private String widestScopeCode(List<String> codes) {
        com.aigicrm.common.enums.DataScopeType widest = com.aigicrm.common.enums.DataScopeType.fromCode(codes.get(0));
        for (String code : codes) {
            com.aigicrm.common.enums.DataScopeType t = com.aigicrm.common.enums.DataScopeType.fromCode(code);
            if (t.rank() < widest.rank()) widest = t;
        }
        return widest.getCode();
    }

    /** 模块级锚点: 配置行 anchor 列(OWNER/ORG), 未配置默认 OWNER(批②: 客户模块可配 ORG)。
     *  【PERM-SCOPE-DELTA-20261202 Q2】生效档位里只要有一档以"人"为锚(仅本人/直接下级/下级链)就恒返回 OWNER——
     *  ORG 锚按客户归属部门过滤, 会把"仅本人"放大成"本部门"(E2-S3 实测); 多角色并集里混有一档按人也不例外
     *  (并集无法同时表达"部门 ∈ X 或 负责人 ∈ Y", 按负责人解析是唯一不放大"仅本人"的选择)。
     *  单一出口: 列表/单条判定/统计/预览都经这里取锚, 解析器 resolveScopeLegacy 另有同口径守卫兜底。 */
    public ScopeRequest.AnchorType anchorOf(SecurityUser user, String module, String action) {
        if (user == null) return ScopeRequest.AnchorType.OWNER;
        for (String code : effectiveScopes(user, module, action)) {
            if (PERSON_SCOPES.contains(code)) return ScopeRequest.AnchorType.OWNER;
        }
        // 【批③】优先内存配置(登录装载)
        ScopeRequest.AnchorType memoryAnchor = anchorFromMemory(user, module, action);
        if (memoryAnchor != null) return memoryAnchor;
        if (user.getRoleCodes() != null) {
            for (String roleCode : user.getRoleCodes()) {
                ScopeRequest.AnchorType roleAnchor = anchorFromRole(roleCode, module, action);
                if (roleAnchor != null) return roleAnchor;
            }
        }
        return ScopeRequest.AnchorType.OWNER;
    }

    private static ScopeRequest.AnchorType anchorOfRow(String anchor) {
        return "ORG".equalsIgnoreCase(anchor) ? ScopeRequest.AnchorType.ORG : ScopeRequest.AnchorType.OWNER;
    }

    /**
     * 锚点读取与档位读取同口径（PERM-SCOPE-DELTA-20261202，UI 端到端实测补）：首条命中的主体类型决定口径
     * （USER&gt;POSITION&gt;ROLE，即 loadScopeConfigs 的装载序），同主体内精确行优先，没有精确行就取
     * 「默认范围行」（模块通配+动作通配）的锚点。此前只认精确行——管理员在默认范围行选了"按客户归属组织"，
     * 没单独配置的权限码却仍按负责人解析（档位跟默认行走、锚点不跟，配的和看的不一样）。
     */
    private ScopeRequest.AnchorType anchorFromMemory(SecurityUser user, String module, String action) {
        if (user.getScopeConfigs() == null) return null;
        String seenType = null;
        ScopeRequest.AnchorType wildcard = null;
        for (ScopeConfig c : user.getScopeConfigs()) {
            String type = matchingAssigneeType(c, module, action);
            if (type == null || (seenType != null && !seenType.equals(type))) continue;
            if (seenType == null) seenType = type;
            if (isExactScopeConfig(c, module, action)) return anchorOfRow(c.getAnchor());
            if (wildcard == null) wildcard = anchorOfRow(c.getAnchor());
        }
        return wildcard;
    }

    /** 配置行匹配 (module,action)（精确或通配）时返回其主体类型，否则 null */
    private String matchingAssigneeType(ScopeConfig c, String module, String action) {
        if (!scopeConfigMatches(c, module, action)) return null;
        return c.getAssigneeType() != null ? c.getAssigneeType() : ScopeConfig.ASSIGNEE_ROLE;
    }

    /** 库读兜底：精确行优先，没有则取默认范围行（模块通配+动作通配），与 anchorFromMemory 同口径 */
    private ScopeRequest.AnchorType anchorFromRole(String roleCode, String module, String action) {
        AnchorCacheEntry hit = anchorCache.get(roleCode + ":" + module + ":" + action);
        if (hit != null && !hit.expired()) return hit.anchor();
        try {
            List<String> rows = jdbc.queryForList(
                    "SELECT anchor FROM role_perm_scope WHERE role_code=? AND module=? AND action=? ORDER BY id ASC LIMIT 1",
                    String.class, roleCode, module, action);
            if (rows.isEmpty()) {
                rows = jdbc.queryForList(
                        "SELECT anchor FROM role_perm_scope WHERE role_code=? AND module='*' AND action='*' ORDER BY id ASC LIMIT 1",
                        String.class, roleCode);
            }
            ScopeRequest.AnchorType a = rows.isEmpty() ? ScopeRequest.AnchorType.OWNER : anchorOfRow(rows.get(0));
            anchorCache.put(roleCode + ":" + module + ":" + action, new AnchorCacheEntry(a, System.currentTimeMillis() + CACHE_TTL_MS));
            return a;
        } catch (Exception e) {
            // 【G3 2026-09-21 fail-closed】锚点读取失败不得静默回退 OWNER(故障期 ORG 配置被悄悄换口径,
            // 可能更宽)——与全服务 role_perm_scope 读点统一按 503 拒绝
            throw new BusinessException(503, "权限范围锚点读取失败，暂不可用");
        }
    }

    /** 某角色的全部范围配置 */
    public List<Map<String, Object>> getRoleScopes(String roleCode) {
        return jdbc.queryForList(
                "SELECT id, module, action, scope_level, anchor FROM role_perm_scope WHERE role_code=? ORDER BY module, action, id ASC",
                roleCode);
    }

    /** 【批③】按主体(岗位/用户)查范围配置(含锚点) */
    public List<Map<String, Object>> getAssigneeScopes(String assigneeType, String assigneeKey) {
        return jdbc.queryForList(
                "SELECT id, module, action, scope_level, anchor FROM role_perm_scope WHERE assignee_type=? AND assignee_key=? ORDER BY module, action, id ASC",
                assigneeType, assigneeKey);
    }

    /**
     * 保存某角色的范围配置(UPSERT, 角色级兼容入口); configs = [{module, action, scopeLevel, anchor?}]。
     * 【修复 2026-08-10 P2-07】configs 为空列表 = 删除该角色全部配置(恢复"未配置"默认语义);
     * 【修复 P2-05】scopeLevel 不在合法集合内直接拒绝。
     */
    /** 【批③ 正交配置层】通用保存(主体三级 ROLE/POSITION/USER + 锚点) */
    @Transactional
    public void updateScopes(String assigneeType, String assigneeKey, List<Map<String, Object>> configs) {
        if (configs == null) return;
        // 【P1-5 2026-11-15】角色级范围写按 role_code 行锁串行化
        if (ScopeConfig.ASSIGNEE_ROLE.equals(assigneeType)) {
            jdbc.queryForList("SELECT id FROM sys_role WHERE role_code = ? FOR UPDATE", Long.class, assigneeKey);
        }
        if (configs.isEmpty()) {
            clearScopes(assigneeType, assigneeKey);
            return;
        }
        rejectUserPositionWildcard(assigneeType, configs);
        for (Map<String, Object> cfg : configs) {
            saveScopeConfig(assigneeType, assigneeKey, cfg);
        }
        // 【2026-08-14 评审 P2】evictAll/bump 提升到循环外：批量 N 条配置只做一次全量失效+全表版本递增
        // （循环内会 N 次 UPDATE sys_user 全表行锁）
        permissionCacheService.evictAll();
        bumpAllPermVersions();
    }

    /**
     * 【R2-FABUSHI-SCOPE-001 防复发 2026-11-22】USER/POSITION 级通配（module=*、action=*）会整体遮蔽
     * ROLE 级模块精确配置（优先级 USER>POSITION>ROLE，同层精确>通配）：历史上 7 个账号的通配
     * 行遮蔽了角色 06 的 fabushi/file_view=all，造成“书可见、PDF 403”。
     * T7 白名单（CONSUMED_AXIS）已禁写通配档；此处补一条针对性显式拒绝，避免调用方只拿到
     * “该档位后端未消费”的泛化提示后改用 SQL 直写绕过。ROLE 级不拦：同层精确本就优先于通配。
     */
    private void rejectUserPositionWildcard(String assigneeType, List<Map<String, Object>> configs) {
        if (ScopeConfig.ASSIGNEE_ROLE.equals(assigneeType)) return;
        for (Map<String, Object> cfg : configs) {
            String m = cfg.get(LIT_MODULE) != null ? cfg.get(LIT_MODULE).toString() : "";
            String a = cfg.get(LIT_ACTION) != null ? cfg.get(LIT_ACTION).toString() : "";
            if (LIT_WILDCARD.equals(m) && LIT_WILDCARD.equals(a)) {
                throw new BusinessException(400, "SCOPE_WILDCARD_FORBIDDEN",
                        "用户/岗位级通配范围(*/*)未开放配置：它会整体遮蔽角色模块级范围"
                                + "（历史曾导致法布施书籍 PDF 403），请按模块分别配置");
            }
        }
    }

    /** 空列表=删除该主体全部配置（恢复"未配置"默认语义）并清理授予表。 */
    private void clearScopes(String assigneeType, String assigneeKey) {
        // 【B2 审计】清空=恢复默认, 逐 (module,action) 记旧值→默认
        for (var row : jdbc.queryForList(
                "SELECT module, action, scope_level, anchor FROM role_perm_scope WHERE assignee_type=? AND assignee_key=?",
                assigneeType, assigneeKey)) {
            recordScopeVersion(assigneeType, assigneeKey, String.valueOf(row.get(LIT_MODULE)), String.valueOf(row.get(LIT_ACTION)),
                    row.get(LIT_SCOPE_LEVEL) + "/" + row.get(LIT_ANCHOR), "默认(未配置)");
        }
        jdbc.update("DELETE FROM role_perm_scope WHERE assignee_type=? AND assignee_key=?", assigneeType, assigneeKey);
        // 【P1-2 三轮修复 2026-11-13】清空范围的授予表语义按主体分型:
        // ROLE = "恢复默认" → 重置为 data_scope 档(菜单仍绑码, 全删会让新轨范围恒空);
        // USER/POSITION = 显式附加行 → 清除即移除
        if (ScopeConfig.ASSIGNEE_ROLE.equals(assigneeType)) {
            resetRoleGrantsToDefault(assigneeKey);
        } else {
            dualDeleteGrants(assigneeType, assigneeKey);
        }
        invalidate(assigneeKey);
        // 【BUG-20261205-035】事务内直接调 evictAll：它自己会在事务内注册到 afterCommit 再执行（与 updateScopes 非空分支一致）。
        // 不要再套一层 AfterCommit.run：回调里 isSynchronizationActive 仍为 true，evictAll 二次注册的 afterCommit 永远不会执行，
        // 权限缓存不清、版本号不递增、已登录的 PC/小程序收不到刷新（与 SysRoleService 11-30 的同类修复同理）。
        permissionCacheService.evictAll();
        // 【2026-08-14 缓存自愈】版本递增兜底：evict 漏网/Redis 写失败时缓存与 DB 版本比对自愈
        bumpAllPermVersions();
    }

    /** 单条 (module,action) 配置：校验→清旧锚点→upsert→版本/授予双写。 */
    private void saveScopeConfig(String assigneeType, String assigneeKey, Map<String, Object> cfg) {
        Object module = cfg.get(LIT_MODULE);
        Object action = cfg.get(LIT_ACTION);
        Object scopeLevel = cfg.get("scopeLevel");
        if (module == null || action == null || scopeLevel == null) return;
        String scope = scopeLevel.toString();
        validateScopeValue(assigneeType, assigneeKey, scope);
        // 【T7 2026-11-12】写入面档位校验: 后端未消费的 (module,action) 拒绝配置(防新增死配置)
        // 【P1 2026-12-01】ROLE 级 */* 是“角色全局默认范围”，不是死配置；允许管理员改它，
        // 否则角色默认只能靠 sys_role.data_scope，却被存量 */* 行遮蔽（行政 office→region 即此问题）。
        String axisKey = module + "|" + action;
        boolean roleWildcard = ScopeConfig.ASSIGNEE_ROLE.equals(assigneeType)
                && "*".equals(String.valueOf(module)) && "*".equals(String.valueOf(action));
        if (!CONSUMED_AXIS.contains(axisKey) && !roleWildcard) {
            throw new com.aigicrm.common.BusinessException(400,
                    "该档位(" + axisKey + ")后端未消费，禁止配置——请选择有效的功能×范围档");
        }
        // 【WP1.3 2026-11-13 fail-closed】USER 级 大区/办事处(及以下/本级) 档写入面拦截
        if (ScopeConfig.ASSIGNEE_USER.equals(assigneeType) && isAncestorScope(scope)) {
            validateUserAncestorScope(assigneeKey, scope);
        }
        String anchor;
        if (PERSON_SCOPES.contains(scope)) {
            // 【PERM-SCOPE-DELTA-20261202 Q2】以人为锚的档位锚点恒 OWNER(忽略请求里的 ORG, 界面也不再提供选择)
            anchor = LIT_OWNER;
        } else {
            anchor = cfg.get(LIT_ANCHOR) != null ? cfg.get(LIT_ANCHOR).toString() : LIT_OWNER;
            if (!LIT_OWNER.equalsIgnoreCase(anchor) && !"ORG".equalsIgnoreCase(anchor)) {
                throw new com.aigicrm.common.BusinessException("非法的范围锚点取值: " + anchor);
            }
        }
        // role_code 列同步写(兼容 V7 查询/回滚窗口)
        String roleCode = ScopeConfig.ASSIGNEE_ROLE.equals(assigneeType) ? assigneeKey : "";
        // 【审查 perm-5 2026-10-18】同一 (assignee,module,action) 只允许一个锚点:
        // 旧唯一键含 anchor, 切换 OWNER/ORG 时旧行不会被 upsert 命中, 会遗留两条锚点
        // (anchorOf 取第一条无排序 → 口径漂移)。写入前先清掉同键其它锚点, 保留本锚点行
        // 走下方 upsert(保留 id/created_at); 迁移 V2026.10.18.4 同键去重并加四列唯一索引。
        // 【B2 审计】旧值在清锚点/upsert 前读出
        String oldScope = readOldScope(assigneeType, assigneeKey, module, action);
        jdbc.update("DELETE FROM role_perm_scope WHERE assignee_type=? AND assignee_key=? "
                        + "AND module=? AND action=? AND anchor<>?",
                assigneeType, assigneeKey, module.toString(), action.toString(), anchor.toUpperCase());
        jdbc.update(
                "INSERT INTO role_perm_scope (role_code, assignee_type, assignee_key, module, action, scope_level, anchor) VALUES (?,?,?,?,?,?,?) " +
                "ON DUPLICATE KEY UPDATE scope_level=VALUES(scope_level), anchor=VALUES(anchor), role_code=VALUES(role_code)",
                roleCode, assigneeType, assigneeKey, module.toString(), action.toString(), scope, anchor.toUpperCase());
        recordScopeVersion(assigneeType, assigneeKey, module.toString(), action.toString(), oldScope, scope + "/" + anchor.toUpperCase());
        dualUpsertGrants(assigneeType, assigneeKey, module.toString(), action.toString(), scope, anchor.toUpperCase()); // 【WP8 双写】
        invalidate(assigneeKey);
    }

    private void validateScopeValue(String assigneeType, String assigneeKey, String scope) {
        if (!VALID_SCOPES.contains(scope)) {
            throw new com.aigicrm.common.BusinessException("非法的数据范围取值: " + scope);
        }
        // 【P1-4 2026-11-15】保存期校验: 避免“配置成功但运行期恒空”的死范围
        validateRoleScopeForSave(assigneeType, assigneeKey, scope);
    }

    /** 依赖"大区/办事处祖先"的档位(本级与及以下) */
    private static boolean isAncestorScope(String scope) {
        return LIT_REGION.equals(scope) || LIT_REGION_ONLY.equals(scope)
                || LIT_OFFICE.equals(scope) || LIT_OFFICE_ONLY.equals(scope);
    }

    /** 该档位要求的祖先部门类型: 大区=2 / 办事处=3 */
    private static int ancestorTypeOf(String scope) {
        return (LIT_REGION.equals(scope) || LIT_REGION_ONLY.equals(scope)) ? 2 : 3;
    }

    private void validateUserAncestorScope(String assigneeKey, String scope) {
        // 【WP1.3 2026-11-13 fail-closed】USER 级 大区/办事处(及以下/本级) 档写入面拦截:
        // 目标用户任职组织无对应 dept_type 祖先(大区=2/办事处=3)时拒绝配置(400)——
        // 否则运行时解析 fail-closed 返回空集, 勾了等于没勾("配置成功但不生效"体验)
        int wantType = ancestorTypeOf(scope);
        if (!userHasAncestorOfType(assigneeKey, wantType)) {
            throw new com.aigicrm.common.BusinessException(400, wantType == 2
                    ? "该用户不在任何大区下，无法配置“本大区”范围"
                    : "该用户不在任何办事处下，无法配置“本办事处”范围");
        }
    }

    private String readOldScope(String assigneeType, String assigneeKey, Object module, Object action) {
        String oldScope = null;
        for (var row : jdbc.queryForList(
                "SELECT scope_level, anchor FROM role_perm_scope WHERE assignee_type=? AND assignee_key=? AND module=? AND action=?",
                assigneeType, assigneeKey, module.toString(), action.toString())) {
            oldScope = row.get(LIT_SCOPE_LEVEL) + "/" + row.get(LIT_ANCHOR);
        }
        return oldScope;
    }

    // ==================== 【WP8 双写 2026-11-13】旧表保存同步写 sys_perm_grant ====================
    // 切流(WP8)前 sys_perm_grant 非权威——双写保证新轨数据新鲜, 读开关翻转时零回填等待。
    // 锚点保真: ROLE 级授权与 role_perm_scope 行一一对应; scope_type 映射与 V2026.11.13.3 同表。

    private final com.aigicrm.common.auth.PermActionRegistry permActionRegistry;

    private static String scopeTypeOfLegacy(String legacyScope) {
        if (legacyScope == null) return "SELF";
        switch (legacyScope) {
            case "all": return "ALL";
            case LIT_CUSTOM: return "CUSTOM";
            case LIT_REGION: return "MY_REGION_SUB";
            case LIT_REGION_ONLY: return "MY_REGION";
            case LIT_OFFICE: return "MY_OFFICE_SUB";
            case LIT_OFFICE_ONLY: return "MY_OFFICE";
            case "dept":
            case "dept_and_children":
            case "org_and_children": return "MY_DEPT_SUB";
            case "org": return "MY_DEPT";
            case LIT_TEAM: return "MY_TEAM";
            case LIT_DIRECT: return "MY_DIRECT_REPORTS";
            default: return "SELF";
        }
    }

    /** 槽保存 → 授予表 upsert(槽的全部码; effect=ALLOW; tenant=1) */
    private void dualUpsertGrants(String assigneeType, String assigneeKey, String module, String action,
                                   String scopeLevel, String anchor) {
        try {
            List<String> codes = permActionRegistry.codesOf(module, action);
            for (String code : codes) {
                jdbc.update(
                        "INSERT INTO sys_perm_grant (tenant_id, subject_type, subject_id, action_code, scope_type, anchor, effect) " +
                        "VALUES (1, ?, ?, ?, ?, ?, 'ALLOW') " +
                        "ON DUPLICATE KEY UPDATE scope_type = VALUES(scope_type), anchor = VALUES(anchor)",
                        assigneeType, assigneeKey, code, scopeTypeOfLegacy(scopeLevel), anchor);
            }
        } catch (Exception e) {
            // 授予表未就绪/写失败不阻断旧表主流程(旧轨权威; 对账工具兜底差异)
            logDualWriteFailure("upsert", assigneeType, assigneeKey, e);
        }
    }

    /**
     * 槽清空 → 授予表删除。
     * 【三轮检查 P2 语义声明】USER/POSITION 按主体全删 = **明确语义**: 该两类的 grant 全部
     * 来自显式范围配置行(方案二下无其他来源), "清空=移除全部显式附加行"; ROLE 不走本方法
     * (走 resetRoleGrantsToDefault 重置为 data_scope 默认档); deleteRoleScopes(角色删除)=全删。
     */
    private void dualDeleteGrants(String assigneeType, String assigneeKey) {
        try {
            jdbc.update("DELETE FROM sys_perm_grant WHERE tenant_id = 1 AND subject_type = ? AND subject_id = ?",
                    assigneeType, assigneeKey);
        } catch (Exception e) {
            logDualWriteFailure("delete", assigneeType, assigneeKey, e);
        }
    }

    private void logDualWriteFailure(String op, String assigneeType, String assigneeKey, Exception e) {
        org.slf4j.LoggerFactory.getLogger(RolePermScopeService.class)
                .warn("双写失败({}) {}/{}: {}", op, assigneeType, assigneeKey, e.getMessage());
    }

    /**
     * 【P1-2 三轮修复】角色清空范围 → 重置为 data_scope 默认档(菜单绑定的槽码逐码 upsert+
     * 剪枝, 复用 dualUpsertRoleSlotGrants; 角色不存在则全删兜底)。
     */
    private void resetRoleGrantsToDefault(String roleCode) {
        try {
            Map<String, Object> role = jdbc.queryForMap(
                    "SELECT id, data_scope FROM sys_role WHERE role_code = ?", roleCode);
            String dataScope = String.valueOf(role.get("data_scope"));
            List<String> boundCodes = jdbc.queryForList(
                    "SELECT DISTINCT m.permission FROM sys_role_menu rm " +
                    "JOIN sys_menu m ON m.id = rm.menu_id " +
                    "JOIN sys_role r ON r.id = rm.role_id " +
                    "WHERE r.role_code = ? AND m.permission IS NOT NULL AND m.permission <> ''",
                    String.class, roleCode);
            dualUpsertRoleSlotGrants(roleCode, dataScope, boundCodes);
        } catch (org.springframework.dao.IncorrectResultSizeDataAccessException e) {
            // 角色已不存在(queryForMap 空/多行) → 该主体授予行全删兜底
            dualDeleteGrants("ROLE", roleCode);
        } catch (Exception e) {
            logDualWriteFailure("reset-default", "ROLE", roleCode, e);
        }
    }

    /**
     * 【P0-5 修复 2026-11-13 方案二】角色菜单绑定的槽码授权 upsert + 【P1-2 三轮修复】取消勾选剪枝。
     * 供 SysRoleService.saveRoleMenus 调用: 动作轴权威仍在 sys_role_menu(本批不迁移);
     * 新轨 perm.read.*=new 时范围解析按 sys_perm_grant——
     * ① 新绑槽码 upsert(scope=匹配 role_perm_scope 行 → 角色 data_scope → SELF, 与回填同优先级);
     * ② 被移除的槽码 DELETE grant(取消勾选即收权, 防幽灵授权)。
     * 【P1-2 四轮修复】codes 为空(取消**全部**勾选)不再 early return——照样全量剪枝,
     * 否则 sys_role_menu 清空后 sys_perm_grant 留下幽灵授权(动作轴迁移后会变成真权限)。
     */
    private boolean isSlotEmpty(String[] slot) {
        return slot == null || slot.length == 0;
    }

    public void dualUpsertRoleSlotGrants(String roleCode, String dataScope, java.util.Collection<String> codes) {
        try {
            java.util.Set<String> kept = codes == null ? java.util.Set.of() : new java.util.HashSet<>(codes);
            java.util.List<String> allSlotCodes = permActionRegistry.allSlotCodes();
            for (String code : kept) {
                String[] slot = permActionRegistry.slotOf(code);
                if (isSlotEmpty(slot)) continue; // 非槽码(入口/路由)无范围语义, 无需授权行
                String scopeLevel = null;
                String anchor = LIT_OWNER;
                for (var row : jdbc.queryForList(
                        "SELECT scope_level, anchor FROM role_perm_scope WHERE assignee_type='ROLE' AND assignee_key=? AND module=? AND action=?",
                        roleCode, slot[0], slot[1])) {
                    scopeLevel = String.valueOf(row.get(LIT_SCOPE_LEVEL));
                    anchor = String.valueOf(row.get(LIT_ANCHOR));
                }
                String mapped = scopeLevel != null ? scopeTypeOfLegacy(scopeLevel)
                        : scopeTypeOfLegacy(dataScope != null ? dataScope : "self");
                jdbc.update(
                        "INSERT INTO sys_perm_grant (tenant_id, subject_type, subject_id, action_code, scope_type, anchor, effect) " +
                        "VALUES (1, 'ROLE', ?, ?, ?, ?, 'ALLOW') " +
                        "ON DUPLICATE KEY UPDATE scope_type = VALUES(scope_type), anchor = VALUES(anchor)",
                        roleCode, code, mapped, anchor);
            }
            // 剪枝: 槽码中不在本次勾选集的 → 删 grant(取消勾选即收权; 空勾选集=全剪)
            for (String slotCode : allSlotCodes) {
                if (!kept.contains(slotCode)) {
                    jdbc.update("DELETE FROM sys_perm_grant WHERE tenant_id=1 AND subject_type='ROLE' AND subject_id=? AND action_code=?",
                            roleCode, slotCode);
                }
            }
        } catch (Exception e) {
            logDualWriteFailure("slot-grants", "ROLE", roleCode, e);
        }
    }

    /** 删除某角色的全部范围配置(角色删除/重置时) */
    @Transactional
    public void deleteRoleScopes(String roleCode) {
        jdbc.update("DELETE FROM role_perm_scope WHERE assignee_type='ROLE' AND assignee_key=?", roleCode);
        dualDeleteGrants("ROLE", roleCode); // 【WP8 双写】
        invalidate(roleCode);
        // 【BUG-20261205-035】同 clearScopes：事务内直接调，不套 AfterCommit.run
        permissionCacheService.evictAll();
        // 【2026-08-14 缓存自愈】版本递增兜底：evict 漏网/Redis 写失败时缓存与 DB 版本比对自愈
        bumpAllPermVersions();
    }

    /**
     * 【P1-4 2026-11-15】角色级范围保存校验:
     * custom 必须有 sys_role_org 组织绑定; region/office 至少一名启用成员具备对应祖先,
     * 否则运行期 fail-closed 恒空, 属于“配置成功但不生效”的死配置。
     */
    private void validateRoleScopeForSave(String assigneeType, String assigneeKey, String scope) {
        if (!ScopeConfig.ASSIGNEE_ROLE.equals(assigneeType)) return;
        if (LIT_CUSTOM.equals(scope)) {
            Integer bound = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM sys_role_org ro JOIN sys_role r ON r.id = ro.role_id WHERE r.role_code = ?",
                    Integer.class, assigneeKey);
            if (bound == null || bound == 0) {
                // 【PERM-SCOPE-DELTA-20261206 R3】组织集合的可写入口已从角色管理弹窗迁到权限中心, 报错指到现在的入口
                throw new BusinessException(400, "DATA_SCOPE_INVALID", "自定义范围需先在权限中心的「自定义组织集合」里勾选组织");
            }
        }
        if (isAncestorScope(scope)) {
            int wantType = ancestorTypeOf(scope);
            if (!roleHasMemberWithAncestor(assigneeKey, wantType)) {
                throw new BusinessException(400, "DATA_SCOPE_INVALID",
                        "该角色成员均无" + (wantType == 2 ? "大区" : "办事处")
                                + "归属，无法配置该范围（请改用自定义/全部或先调整组织）");
            }
        }
    }

    /** 角色下是否存在至少一名启用成员, 其部门链上具备指定 dept_type 祖先 */
    private boolean roleHasMemberWithAncestor(String roleCode, int deptType) {
        List<Long> userIds = jdbc.queryForList(
                "SELECT u.id FROM sys_user u JOIN sys_user_role ur ON ur.user_id = u.id "
                        + "JOIN sys_role r ON r.id = ur.role_id "
                        + "WHERE r.role_code = ? AND u.deleted = 0 AND u.status = 1",
                Long.class, roleCode);
        if (userIds == null) return false;
        for (Long id : userIds) {
            if (id != null && userHasAncestorOfType(String.valueOf(id), deptType)) return true;
        }
        return false;
    }

    /**
     * 【WP1.3 2026-11-13】用户任职组织链上是否存在指定 dept_type 祖先(大区=2/办事处=3)。
     * 与 OrgScopeResolver.findAncestorOfType 同算法(parent_id 上行, 20 层防环), 独立 JDBC
     * 实现避免反向依赖(Resolver 不依赖本服务, 本服务不注入 Mapper 树)。
     */
    private boolean userHasAncestorOfType(String userId, int deptType) {
        try {
            List<Long> deptIds = jdbc.queryForList(
                    "SELECT dept_id FROM sys_user WHERE id=? AND deleted=0", Long.class, Long.valueOf(userId));
            if (deptIds.isEmpty() || deptIds.get(0) == null) return false;
            Long cur = deptIds.get(0);
            for (int i = 0; i < 20 && cur != null; i++) {
                List<Map<String, Object>> rows = jdbc.queryForList(
                        "SELECT id, parent_id, dept_type FROM sys_dept WHERE id=?", cur);
                if (rows.isEmpty()) return false;
                Object t = rows.get(0).get("dept_type");
                if (t != null && ((Number) t).intValue() == deptType) return true;
                Object p = rows.get(0).get("parent_id");
                cur = p != null ? ((Number) p).longValue() : null;
            }
            return false;
        } catch (NumberFormatException e) {
            return false; // assigneeKey 非法 → 视为无锚(fail-closed)
        }
    }

    /** role_code 改名时迁移其全部范围配置(防止旧 code 孤儿化, 新 code 意外收紧) */
    @Transactional
    public void renameRoleCode(String oldCode, String newCode) {
        jdbc.update("UPDATE role_perm_scope SET role_code=?, assignee_key=? WHERE assignee_type='ROLE' AND assignee_key=?",
                newCode, newCode, oldCode);
        try { // 【WP8 双写】授予表主体改名
            jdbc.update("UPDATE sys_perm_grant SET subject_id=? WHERE tenant_id=1 AND subject_type='ROLE' AND subject_id=?",
                    newCode, oldCode);
        } catch (Exception e) {
            logDualWriteFailure("rename", oldCode, newCode, e);
        }
        invalidate(oldCode);
        invalidate(newCode);
        // 【BUG-20261205-035】同 clearScopes：事务内直接调，不套 AfterCommit.run
        permissionCacheService.evictAll();
        // 【2026-08-14 缓存自愈】版本递增兜底：evict 漏网/Redis 写失败时缓存与 DB 版本比对自愈
        bumpAllPermVersions();
    }

    /** 是否有任意范围配置(判断"是否已进入新模式")。
     * 【PR-01 N-04】DB 异常不再返 false 伪装"无配置"（会退回旧 dataScope 路径），未知即 503。 */
    public boolean hasAnyConfig() {
        try {
            Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM role_perm_scope", Integer.class);
            return n != null && n > 0;
        } catch (Exception e) {
            throw new BusinessException(503, LIT_X);
        }
    }

    /** 角色级缓存失效(该角色所有 (module,action) 条目) */
    private void invalidate(String roleCode) {
        cache.entrySet().removeIf(e -> e.getKey().startsWith(roleCode + ":"));
        anchorCache.entrySet().removeIf(e -> e.getKey().startsWith(roleCode + ":"));
    }
}
