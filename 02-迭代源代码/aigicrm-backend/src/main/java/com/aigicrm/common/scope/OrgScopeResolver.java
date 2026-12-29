package com.aigicrm.common.scope;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.aigicrm.module.system.entity.SysDept;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.security.SecurityUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 数据范围统一解析器（设计文档 §4.2；档位清单见 {@link com.aigicrm.common.enums.DataScopeType}，共 11 档）。
 * 输出可见用户集合 U：null=本集团不过滤(all)；空=仅本人；其余=可见 userIds（恒含本人）。
 *
 * <p>【PERM-SCOPE-DELTA-20261202 Q1】系统级"上级看下属/组织负责人看本组织"两个开关已下线：
 * 可见范围只来自显式配置的档位（要下属就配 本人及下级/本人及直接下级），本类不再读取任何系统开关。</p>
 */
@Component
@RequiredArgsConstructor
public class OrgScopeResolver {
    // P0-5 batch A: duplicated string literals (Sonar java:S1192)
    private static final String LIT_ORG_AND_CHILDREN = "org_and_children";
    private static final String LIT_REGION_ONLY = "region_only";
    private static final String LIT_OFFICE_ONLY = "office_only";
    private static final String LIT_DIRECT = "direct";

    /** 以"人"为锚的档位：本人/直接下级/下级链——这些档位下 ORG 锚点没有意义，恒按负责人解析（Q2：仅本人严格=本人） */
    private static final java.util.Set<String> PERSON_SCOPES = java.util.Set.of("self", LIT_DIRECT, "team");


    /** 团队递归上限（manager_id 链） */
    public static final int TEAM_MAX_DEPTH = 5;

    /** 大区/办事处 deptType 标记值（与组织管理页字典一致） */
    public static final int TYPE_COMPANY = 1;
    public static final int TYPE_REGION = 2;
    public static final int TYPE_OFFICE = 3;
    public static final int TYPE_DEPT = 4;

    // 【PERM-SCOPE-DELTA-20261202 Q1】两个系统级开关(perm.superior.see.subordinate / perm.org.leader.see.org)已下线:
    // 本类不再有任何读取入口, 也不保留常量——配置写入口的 admin-only 守卫见 SysConfigService.ADMIN_ONLY_KEYS。

    /**
     * 动作是否 view_like。保留给调用方判断动作语义（写动作不得被任何"看"类规则放宽）。
     */
    private static final java.util.Set<String> VIEW_LIKE_ACTIONS =
            java.util.Set.of("view", "stats_view", "export", "rank_view");

    /** 动作是否 view_like（null/空白动作按查看语义处理——存量调用多为查看路径） */
    public static boolean isViewLikeAction(String action) {
        return action == null || action.isBlank() || VIEW_LIKE_ACTIONS.contains(action);
    }

    /** 档位是否以"人"为锚（仅本人/本人及直接下级/本人及下级） */
    public static boolean isPersonScoped(String scope) {
        return scope != null && PERSON_SCOPES.contains(scope);
    }

    private final SysUserMapper userMapper;
    private final SysDeptMapper deptMapper;
    private final com.aigicrm.module.system.mapper.SysRoleOrgMapper roleOrgMapper;
    private final org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    /** 解析当前用户可见 userIds（恒含本人；all 返回 null）；不再叠加任何系统级开关 */
    /** @return empty=all（不过滤），of(list)=可见 userIds（list 可为空=无人可见） */
    public Optional<List<Long>> resolve(SecurityUser user) {
        // 【PERM-CENTER-UNIFY-DELTA-20261228】单轨：以专用基础范围码 system:base:scope 承接旧默认档（resolveVisibleDeptIds/DataScopeGuard 等基础范围）
        com.aigicrm.common.auth.AuthorizationService auth = authServiceProvider == null ? null : authServiceProvider.getIfAvailable();
        if (auth != null && auth.isNewTrack("system")) {
            ScopeDecision bd = auth.scopeForUser(user, "system:base:scope", ScopeRequest.AnchorType.OWNER);
            if (bd.isAll()) return Optional.empty();
            return Optional.of(bd.getVisibleUserIds() == null ? List.of() : bd.getVisibleUserIds());
        }
        return resolveLegacyVisible(user);
    }

    /**
     * 【2026-12-29】旧轨默认基础范围（dataScopes 并集 / 单 dataScope）：显式绕过读开关，
     * 供对账旧基线（system:base:scope 槽）使用，口径与 {@link #resolve(SecurityUser)} 旧轨分支逐字一致。
     */
    public Optional<List<Long>> resolveLegacyVisible(SecurityUser user) {
        if (user == null) return Optional.of(List.of());
        List<String> scopes = user.getDataScopes();
        if (scopes != null && scopes.size() > 1) {
            return resolveUnion(user, scopes);
        }
        return resolveSingle(user, user.getDataScope() != null ? user.getDataScope() : "self");
    }

    /** 【2026-12-29】对账用旧轨默认范围的 ScopeDecision 形态（空/全量对齐 ScopeDecision.all()） */
    public ScopeDecision resolveLegacyDefault(SecurityUser user) {
        if (user == null) return ScopeDecision.none();
        Optional<List<Long>> visible = resolveLegacyVisible(user);
        if (visible.isEmpty()) return ScopeDecision.all();
        ScopeDecision d = new ScopeDecision();
        d.setVisibleUserIds(visible.get());
        d.setVisibleDeptIds(List.of());
        return d;
    }

    /** 按指定范围 code 解析可见 userIds（empty=全部）——每模块/动作独立范围；不再叠加系统级开关 */
    public Optional<List<Long>> resolveScope(SecurityUser user, String scope) {
        if (user == null || scope == null) return Optional.of(List.of());
        // 【PERM-CENTER-UNIFY-DELTA-20261228】file 模块切新轨后按档位字符串走统一引擎（FileScopeLevels 消费）
        com.aigicrm.common.auth.AuthorizationService auth = authServiceProvider == null ? null : authServiceProvider.getIfAvailable();
        if (auth != null && auth.isNewTrack("file")) {
            ScopeDecision d = auth.scopeForLegacyLevel(user, scope, ScopeRequest.AnchorType.OWNER);
            if (d.isAll()) return Optional.empty();
            return Optional.of(d.getVisibleUserIds() == null ? List.of() : d.getVisibleUserIds());
        }
        return resolveSingle(user, scope);
    }

    // ==================== 统一数据访问层入口(批② 2026-08-10) ====================

    /**
     * 【权限矩阵统一消费入口 2026-09-19】按模块解析查看范围(OWNER 锚点)。
     * 优先级: role_perm_scope (module, view) 显式配置(USER>POSITION>ROLE, 精确>通配)
     * → 未配置回退角色 dataScope 默认(多角色并集; 不叠加系统开关——PERM-SCOPE-DELTA-20261202 Q1 已下线)。
     * 供以"负责人"维度过滤数据的模块(学分/提醒/审批/公海等)统一接入权限矩阵,
     * 使系统设置→权限管理勾选的范围对本模块立即生效(变更走 evictAll+permVersion 自愈)。
     *
     * @return 可见 userIds;null=全量不过滤(all);空=仅本人语义由调用方兜底
     */
    public List<Long> resolveModuleUsers(SecurityUser user, String module) {
        return resolveModuleUsers(user, module, "view");
    }

    /**
     * 【2026-12-29 修复】调用方锚点口径统一：新轨（perm.read.&lt;module&gt;=new）下锚点以
     * `sys_perm_grant.anchor` 为准（AuthorizationService.anchorForUser，与 scope()/预览同源）；
     * 旧轨或解析不出时回退调用方给的 legacyFallback（归档 role_perm_scope 的 anchorOf）。
     * 修「权限中心按码改锚点后，客户列表/详情/统计缓存键仍读归档旧锚点」的口径分叉。
     */
    public ScopeRequest.AnchorType effectiveAnchor(SecurityUser user, String module, String action,
                                                   ScopeRequest.AnchorType legacyFallback) {
        com.aigicrm.common.auth.AuthorizationService auth =
                authServiceProvider == null ? null : authServiceProvider.getIfAvailable();
        if (auth != null && auth.isNewTrack(module)) {
            String code = auth.actionCodeOf(module, action);
            if (code != null) {
                ScopeRequest.AnchorType a = auth.anchorForUser(user, code);
                if (a != null) return a;
            }
        }
        return legacyFallback;
    }

    /**
     * 【2026-11-05 用户拍板 B"四项激励独立数据范围"】指定动作版:
     * 四项激励统计/排行页(incentive:stats:view/rank:view)的可见人员改读 (incentive, stats_view)
     * 独立档位, 不再跟随 (statistics, view); 存量由 V2026.11.05.7 回填拷贝, 行为不变。
     */
    public List<Long> resolveModuleUsers(SecurityUser user, String module, String action) {
        // 【WP7 模块接入 2026-11-13】双轨读开关(统一入口守卫, 调用点/单测桩零迁移):
        // perm.read.<module>=new → 内核授予表(sys_perm_grant 经 AuthorizationService);
        // old(默认/内核未就绪/无槽码) → 本方法既有解析逐字节不变。
        // WithinGroup 消费方内部走本方法, 新轨的 all 已是"本集团"语义(决策#6)。
        com.aigicrm.common.auth.AuthorizationService auth =
                authServiceProvider == null ? null : authServiceProvider.getIfAvailable();
        if (auth != null && auth.isNewTrack(module)) {
            String code = auth.actionCodeOf(module, action);
            if (code != null) {
                // 【FILE-07 P0 修复 2026-11-14】旧轨路径(下方)固定 .anchor(OWNER) 拿**用户维**;
                // 新轨同口径显式传 OWNER——若按配置锚(可能被管理员改成 ORG), 本方法返回的
                // visibleUserIds 会漂移成空/部门集, 消费方(WithinGroup/统计卡片)口径断裂。
                var d = auth.scopeForUser(user, code, ScopeRequest.AnchorType.OWNER);
                return d.isAll() ? null : d.getVisibleUserIds();
            }
        }
        ScopeRequest req = ScopeRequest.builder()
                .user(user)
                .module(module)
                .action(action)
                .anchor(ScopeRequest.AnchorType.OWNER)
                .build();
        ScopeDecision d = resolveScope(req);
        return d.isAll() ? null : d.getVisibleUserIds();
    }

    // ==================== 【WP7 模块接入 2026-11-13】双轨基建 ====================

    /** 内核门面(经 ObjectProvider 惰性获取, 打破 Resolver↔AuthorizationService 构造循环;
     *  测试直构/内核未就绪时为 null → 恒走旧轨) */
    private final org.springframework.beans.factory.ObjectProvider<com.aigicrm.common.auth.AuthorizationService> authServiceProvider;

    /**
     * 【GPT三轮 ACL-P1-001 修复 2026-09-22】全局表安全版。
     * resolveModuleUsers 的 null(=all 不过滤)语义只在租户拦截表上安全; sys_user/sys_log 等
     * 无 tenant_id 的全局表直接消费 null 会把"当前集团全部"放大为"全平台"。
     * 统一收口(与 ScopeService.visibleUsers 同口径):
     *   非 admin 的 all → 当前集团成员集(无集团归属=空集 fail-closed);
     *   admin 的 all → 保持 null(平台全量,平台管理员语义);
     *   非 null 集合 → 原样返回。
     */
    public List<Long> resolveModuleUsersWithinGroup(SecurityUser user, String module) {
        List<Long> visible = resolveModuleUsers(user, module);
        if (visible != null) return visible;
        Long g = GroupScopeUtil.currentGroupOrNull();
        if (g == null) return List.of();
        List<Long> inGroup = GroupScopeUtil.userIdsInGroup(jdbcTemplate, g);
        return inGroup.isEmpty() ? List.of() : inGroup;
    }

    /**
     * 统一解析: 列表/统计/单条判定共用。
     * OWNER 锚点 → visibleUserIds(负责人集合, null=全部); ORG 锚点 → visibleDeptIds(部门集合)。
     * 多角色并集; 任一 all → 全量; 以"人"为锚的档位(self/direct/team)即使带 ORG 锚也按负责人解析(Q2)。
     * 【A6 2026-10-20 审计】ORG 锚点同时把 visibleDeptIds 展开为部门下在职用户集(deleted=0,status=1)
     * 写入 visibleUserIds——旧实现固定 List.of(), 使按负责人维度消费 ScopeDecision 的链路
     * (CustomerService.getCurrentScopeUserIds → 统计 applyCustomerScope/applyFileScope)在管理员
     * 配置 ORG 锚点后拿到空集: 无守卫时生成 IN () 语法错误 500, 有守卫时统计全 0。
     * 展开口径: 空部门集 → 空 userIds(不可见); all(deptIds==null) → null(不过滤); 其余 → 部门在职用户。
     * 消费方按部门过滤的列表路径(CustomerService.applyDataScope ORG 分支读 visibleDeptIds)不变。
     */
    public ScopeDecision resolveScope(ScopeRequest req) {
        if (req == null || req.getUser() == null) return ScopeDecision.none();
        // 【P0-6 修复 2026-11-13】双轨守卫(与 resolveModuleUsers 同款): 直查消费者
        // (CustomerService.applyDataScope 客户列表 / CustomerAccessService 详情判定)在
        // perm.read.<module>=new 时走内核授予表——保证 统计(已切)=列表=详情 同轨,
        // 卡片=列表=导出 验收红线不因切轨破裂。旧轨(默认)逐字节不变。
        com.aigicrm.common.auth.AuthorizationService auth =
                authServiceProvider == null ? null : authServiceProvider.getIfAvailable();
        if (auth != null && auth.isNewTrack(req.getModule())) {
            String code = auth.actionCodeOf(req.getModule(),
                    req.getAction() == null || req.getAction().isBlank() ? "view" : req.getAction());
            if (code != null) {
                // 【FILE-07 P0 修复 2026-11-14】请求锚点透传: ScopeRequest.anchor 是调用方显式语义
                // (FolderPermissionService.matrixDeptSet 固定 ORG 拿部门集); 新轨不得丢弃,
                // 否则配置锚=OWNER 时 ORG 通道 visibleDeptIds 恒空 → 文件夹矩阵全 403。
                // 【FILE-11 P2 修复 2026-11-14】null 兜底 OWNER 与旧轨 resolveScopeLegacy 同口径——
                // 未来调用方省略 anchor 时, 双轨不得分叉(新轨配置锚 vs 旧轨 OWNER 的静默漂移)。
                ScopeRequest.AnchorType requested = req.getAnchor() != null
                        ? req.getAnchor() : ScopeRequest.AnchorType.OWNER;
                return auth.scopeForUser(req.getUser(), code, requested);
            }
        }
        return resolveScopeLegacy(req);
    }

    /**
     * 【PERM-SCOPE-DELTA-20261202 Q2】强制旧轨解析(绕过双轨守卫)——供对账工具使用:
     * 切 new 后 resolveScope 已走新轨, 对账若再用它当"旧轨"则 diffCount=0 是假象;
     * 对账必须显式调本方法才能拿到真正的旧轨基线。
     * 以"人"为锚的档位(仅本人/直接下级/下级链)即使请求带 ORG 锚也按负责人解析——
     * 否则 ORG 锚会把"仅本人"放大成"本部门"(E2-S3 实测)，单一出口守住 Q2 语义。
     */
    public ScopeDecision resolveScopeLegacy(ScopeRequest req) {
        if (req == null || req.getUser() == null) return ScopeDecision.none();
        ScopeRequest.AnchorType anchor = req.getAnchor() != null ? req.getAnchor() : ScopeRequest.AnchorType.OWNER;
        // 并集里只要有一档按人就整体按负责人: ORG 锚下"仅本人"只能退化成"本人所在部门", 会放大成同部门可见
        if (anchor == ScopeRequest.AnchorType.ORG && anyPersonScoped(scopeCodes(req))) {
            anchor = ScopeRequest.AnchorType.OWNER;
        }
        if (anchor == ScopeRequest.AnchorType.ORG) return resolveLegacyOrg(req);
        return resolveLegacyOwner(req);
    }

    private boolean anyPersonScoped(List<String> codes) {
        for (String code : codes) {
            if (isPersonScoped(code)) return true;
        }
        return false;
    }

    private ScopeDecision resolveLegacyOrg(ScopeRequest req) {
        SecurityUser user = req.getUser();
        List<Long> deptIds = null;
        for (String scope : scopeCodes(req)) {
            List<Long> part = resolveDeptScope(user, scope);
            if (part == null) { deptIds = null; break; } // all
            if (deptIds == null) deptIds = new ArrayList<>(part);
            else deptIds.addAll(part);
        }
        ScopeDecision d = new ScopeDecision();
        d.setVisibleDeptIds(deptIds);
        d.setVisibleUserIds(deptIds == null ? null : usersInDepts(new LinkedHashSet<>(deptIds)));
        return d;
    }

    private ScopeDecision resolveLegacyOwner(ScopeRequest req) {
        SecurityUser user = req.getUser();
        List<Long> visible = null;
        for (String scope : scopeCodes(req)) {
            Optional<List<Long>> partOpt = resolveSingle(user, scope);
            if (partOpt.isEmpty()) { visible = null; break; }
            List<Long> part = partOpt.get();
            if (visible == null) visible = new ArrayList<>(part);
            else visible.addAll(part);
        }
        ScopeDecision d = new ScopeDecision();
        d.setVisibleUserIds(visible);
        d.setVisibleDeptIds(visible == null ? null : List.of());
        return d;
    }

    /** 单条访问判定: 与列表解析共用同一链路(根治 P1-05 口径分裂) */
    public boolean canAccess(ScopeRequest req) {
        if (req == null || req.getUser() == null) return false;
        ScopeDecision d = resolveScope(req);
        if (d == null) return false;
        if (d.isAll()) return true;
        ScopeRequest.AnchorType anchor = req.getAnchor() != null ? req.getAnchor() : ScopeRequest.AnchorType.OWNER;
        if (anchor == ScopeRequest.AnchorType.ORG) {
            return d.canAccessDept(req.getTargetDeptId());
        }
        // OWNER: 本人恒可(兼容现状)
        Long ownerId = req.getTargetOwnerId();
        if (ownerId != null && ownerId.equals(req.getUser().getUserId())) return true;
        return d.canAccessOwner(ownerId);
    }

    /**
     * 范围 code 列表: 批② 直接取 SecurityUser.dataScopes(配置层批③替换为 scopeConfigs)。
     *
     * 【安全 2026-08-11 P2 修复】接入 role_perm_scope.scope_level——优先读登录时装载的
     * scopeConfigs(内存, 无热路径 DB): 匹配 (module, action) 的显式配置(精确优先于通配 `*`),
     * 按 USER>POSITION>ROLE 装载顺序取首个匹配; 无匹配时回退 dataScopes/dataScope(角色 data_scope)。
     * 使权限范围管理器(PermScopeManager)配置的范围真正参与运行时数据范围解析。
     */
    private List<String> scopeCodes(ScopeRequest req) {
        SecurityUser user = req.getUser();
        List<String> configured = configuredScopeCodes(req);
        if (!configured.isEmpty()) {
            return configured;
        }
        if (user.getDataScopes() != null && user.getDataScopes().size() > 1) {
            return user.getDataScopes();
        }
        return List.of(user.getDataScope() != null ? user.getDataScope() : "self");
    }

    /**
     * 从内存 scopeConfigs 匹配 (module,action) 的范围 code 列表。
     * 优先级: 主体层级 USER>POSITION>ROLE(loadScopeConfigs 装载序即隐含, 用户显式配置覆盖角色)——
     * 取第一个有匹配的 assigneeType; 该主体内 精确(module,action)>通配(* *)。
     * 注: 之前实现按"精确>通配"全局排序, 会把 USER 级 `* *` 通配压到 ROLE 级精确之下,
     * 违反"用户级覆盖角色级"设计(如 NM100: USER * * custom vs ROLE customer view region 应取 custom)。
     */
    private List<String> configuredScopeCodes(ScopeRequest req) {
        SecurityUser user = req.getUser();
        if (user == null || user.getScopeConfigs() == null || user.getScopeConfigs().isEmpty()) {
            return List.of();
        }
        String module = req.getModule() != null ? req.getModule() : "";
        String action = req.getAction() != null ? req.getAction() : "";
        ScopeCodes codes = collectScopeCodes(user.getScopeConfigs(), module, action);
        if (codes.seenType() == null) return List.of();
        // 该主体内 精确匹配优先(如 dashboard view 覆盖 * *); 否则通配
        if (!codes.exact().isEmpty()) return codes.exact();
        return codes.wildcard();
    }

    private record ScopeCodes(String seenType, List<String> exact, List<String> wildcard) {}

    private ScopeCodes collectScopeCodes(List<com.aigicrm.common.scope.ScopeConfig> configs,
                                         String module, String action) {
        String seenType = null;
        List<String> exact = new ArrayList<>();
        List<String> wildcard = new ArrayList<>();
        for (com.aigicrm.common.scope.ScopeConfig c : configs) {
            String type = matchedScopeType(c, module, action);
            if (type == null) continue;
            if (seenType == null) {
                seenType = type; // 首个有匹配的主体(USER>POSITION>ROLE 装载序)
            }
            if (seenType.equals(type)) {
                if (isExactScope(c, module, action)) exact.add(c.getScopeLevel());
                else wildcard.add(c.getScopeLevel());
            }
        }
        return new ScopeCodes(seenType, exact, wildcard);
    }

    /** 配置行是否匹配 (module,action) 且范围码非空；匹配返回主体类型，否则 null。 */
    private String matchedScopeType(com.aigicrm.common.scope.ScopeConfig c, String module, String action) {
        String cMod = c.getModule() != null ? c.getModule() : "";
        String cAct = c.getAction() != null ? c.getAction() : "";
        boolean matched = (cMod.equals(module) || "*".equals(cMod))
                && (cAct.equals(action) || "*".equals(cAct))
                && c.getScopeLevel() != null && !c.getScopeLevel().isBlank();
        if (!matched) return null;
        return c.getAssigneeType() != null ? c.getAssigneeType() : "ROLE";
    }

    private boolean isExactScope(com.aigicrm.common.scope.ScopeConfig c, String module, String action) {
        String cMod = c.getModule() != null ? c.getModule() : "";
        String cAct = c.getAction() != null ? c.getAction() : "";
        return cMod.equals(module) && cAct.equals(action);
    }

    /**
     * ORG 锚点: 按组织维度解析可见部门集合(null=全部; 空=不可见; 非空=可见部门)。
     * 直接部门树解析, 不依赖部门内是否有用户("部门无人则客户不可见"的坑)。
     */
    public List<Long> resolveDeptScope(SecurityUser user, String scope) {
        com.aigicrm.common.auth.AuthorizationService authDept = authServiceProvider == null ? null : authServiceProvider.getIfAvailable();
        if (authDept != null && authDept.isNewTrack("file")) {
            ScopeDecision dd = authDept.scopeForLegacyLevel(user, scope, ScopeRequest.AnchorType.ORG);
            if (dd.isAll()) return null;
            return dd.getVisibleDeptIds() == null ? List.of() : dd.getVisibleDeptIds();
        }
        if (user == null || scope == null) return List.of();
        return switch (scope) {
            case "all" -> null;
            case "custom" -> resolveCustomScope(user);
            case "region" -> resolveAncestorScope(user, TYPE_REGION);
            case "office" -> resolveAncestorScope(user, TYPE_OFFICE);
            // 【PERM-SCOPE-DELTA-20261202】"本级"档: 只取该类型祖先部门本身(不含其子树)
            case LIT_REGION_ONLY -> resolveAncestorOnlyScope(user, TYPE_REGION);
            case LIT_OFFICE_ONLY -> resolveAncestorOnlyScope(user, TYPE_OFFICE);
            case "dept", "dept_and_children", LIT_ORG_AND_CHILDREN -> resolveDeptTreeScope(user, scope);
            case "org" -> resolveOwnDept(user);
            case "team" -> resolveTeamScope(user);
            // 直接下级: 本人部门 + 直接下级所在部门
            case LIT_DIRECT -> resolveDirectScope(user);
            case "self" -> resolveOwnDept(user);
            default -> resolveOwnDept(user);
        };
    }

    private List<Long> resolveAncestorOnlyScope(SecurityUser user, int type) {
        Long deptId = user.getDeptId();
        Long anchor = deptId == null ? null : findAncestorOfType(deptId, type);
        // 与 region/office 同口径 fail-closed: 无该类型祖先 → 不可见
        return anchor == null ? List.of() : List.of(anchor);
    }

    private List<Long> resolveDirectScope(SecurityUser user) {
        Long deptId = user.getDeptId();
        if (deptId == null) return List.of();
        Set<Long> deptIds = new LinkedHashSet<>();
        for (Long sub : directReportsOf(user.getUserId())) {
            SysUser u = userMapper.selectById(sub);
            if (u != null && u.getDeptId() != null) deptIds.add(u.getDeptId());
        }
        deptIds.add(deptId); // 恒含本人部门
        return new ArrayList<>(deptIds);
    }

    private List<Long> resolveOwnDept(SecurityUser user) {
        Long deptId = user.getDeptId();
        return deptId == null ? List.of() : List.of(deptId);
    }

    private List<Long> resolveCustomScope(SecurityUser user) {
        // 【WP1.2 2026-11-13】严格按原始行 includeChildren: true 才展开子树, false 仅本组织。
        // 旧实现消费预展开的 managedOrgIds 平铺表并对每个 id 无条件再展开 ⇒ 0 标志行越权放宽到子树。
        java.util.List<com.aigicrm.security.ManagedOrgRef> refs = user.getManagedOrgRefs();
        if (refs == null || refs.isEmpty()) {
            refs = loadRoleOrgRefs(user); // P1-06 回退(与 OWNER 口径一致)
        }
        if (refs == null || refs.isEmpty()) return List.of();
        Set<Long> deptIds = new LinkedHashSet<>();
        for (com.aigicrm.security.ManagedOrgRef ref : refs) {
            if (ref == null || ref.getOrgId() == null) continue;
            if (ref.expandChildren()) collectSubtree(ref.getOrgId(), deptIds);
            else deptIds.add(ref.getOrgId());
        }
        return new ArrayList<>(deptIds);
    }

    /** 【WP1.3 2026-11-13 fail-closed】无指定类型祖先 → 不可见(空集), 不再回退 findRoot。 */
    private List<Long> resolveAncestorScope(SecurityUser user, int type) {
        Long deptId = user.getDeptId();
        Long anchor = deptId == null ? null : findAncestorOfType(deptId, type);
        if (anchor == null) return List.of();
        return collectSubtreeList(anchor);
    }

    private List<Long> resolveDeptTreeScope(SecurityUser user, String scope) {
        Long deptId = user.getDeptId();
        if (deptId == null) return List.of();
        Set<Long> deptIds = new LinkedHashSet<>();
        collectSubtree(deptId, deptIds);
        if (LIT_ORG_AND_CHILDREN.equals(scope) && user.getManagedOrgIds() != null) {
            for (Long orgId : user.getManagedOrgIds()) {
                if (orgId != null) collectSubtree(orgId, deptIds);
            }
        }
        return new ArrayList<>(deptIds);
    }

    private List<Long> resolveTeamScope(SecurityUser user) {
        Long deptId = user.getDeptId();
        if (deptId == null) return List.of();
        List<Long> teamUsers = resolveTeam(user.getUserId());
        Set<Long> deptIds = new LinkedHashSet<>();
        if (!teamUsers.isEmpty()) {
            List<SysUser> users = userMapper.selectByIds(teamUsers);
            for (SysUser u : users) {
                if (u.getDeptId() != null) deptIds.add(u.getDeptId());
            }
        }
        if (!deptIds.contains(deptId)) deptIds.add(deptId); // 恒含本人部门
        return new ArrayList<>(deptIds);
    }

    private List<Long> collectSubtreeList(Long rootId) {
        Set<Long> acc = new LinkedHashSet<>();
        collectSubtree(rootId, acc);
        return new ArrayList<>(acc);
    }

    /** 多角色并集合并（逐 code 各自解析；任一角色为 all → 本集团不过滤） */
    private Optional<List<Long>> resolveUnion(SecurityUser user, List<String> scopes) {
        Set<Long> merged = new LinkedHashSet<>();
        for (String code : scopes) {
            if (code == null) continue;
            Optional<List<Long>> part = resolveSingle(user, code);
            if (part.isEmpty()) return Optional.empty(); // all：短路
            merged.addAll(part.get());
        }
        if (user.getUserId() != null) merged.add(user.getUserId()); // 恒含本人
        return Optional.of(new ArrayList<>(merged));
    }

    /** 单 code 解析（resolve 与并集共用） */
    private Optional<List<Long>> resolveSingle(SecurityUser user, String scope) {
        Long userId = user.getUserId();
        Long deptId = user.getDeptId() != null ? user.getDeptId() : user.getOfficeId();

        switch (scope) {
            case "all": return Optional.empty();
            case "custom": return Optional.of(resolveCustom(user, userId));
            case "region": return Optional.of(resolveByAncestorType(userId, deptId, TYPE_REGION));
            case "office": return Optional.of(resolveByAncestorType(userId, deptId, TYPE_OFFICE));
            // 【PERM-SCOPE-DELTA-20261202】"本级"档: 只看直接挂在该层级部门上的人(不含其下属办事处/部门)
            case LIT_REGION_ONLY: return Optional.of(resolveByAncestorTypeOnly(userId, deptId, TYPE_REGION));
            case LIT_OFFICE_ONLY: return Optional.of(resolveByAncestorTypeOnly(userId, deptId, TYPE_OFFICE));
            case "dept": return Optional.of(resolveDeptTree(userId, deptId));
            // 【修复 2026-08-10 P2-03】dept_and_children 是 V7 注释允许值, 此前落入 default 静默降级 self;
            // 与 applyDataScope 的 dept_and_children 分支同语义(本部门及子部门)
            case "dept_and_children": return Optional.of(resolveDeptTree(userId, deptId));
            case "team": return Optional.of(resolveTeam(userId));
            // 旧码兼容（DataScopeType @Deprecated）：org_and_children=本组织及下级 → 部门树含子级；
            // org=仅本部门（不含子级）。PERM-SCOPE-DELTA-20261206 起没有代码再产生 org_and_children
            //（组织管理员通道不再提升档位），这里只为读出库存配置保留。
            case LIT_ORG_AND_CHILDREN: return Optional.of(resolveOrgAndChildren(user, userId, deptId));
            case "org": return Optional.of(resolveDeptOnly(userId, deptId));
            // 本人及直接下级(只 1 层)
            case LIT_DIRECT: return Optional.of(resolveDirect(userId));
            case "self":
            default: return Optional.of(List.of(userId));
        }
    }

    /** 该类型祖先部门(不含子树)内的在职用户——"本大区"/"本办事处"本级档; 无祖先 fail-closed 仅本人 */
    private List<Long> resolveByAncestorTypeOnly(Long userId, Long deptId, int targetType) {
        if (deptId == null) return List.of(userId);
        Long anchor = findAncestorOfType(deptId, targetType);
        if (anchor == null) return List.of(userId);
        List<Long> u = usersInDepts(new LinkedHashSet<>(List.of(anchor)));
        if (!u.contains(userId)) u.add(userId);
        return u;
    }

    /** 本人 + 直接汇报给本人的人(manager_id=本人, 在职启用)——只 1 层 */
    private List<Long> resolveDirect(Long userId) {
        Set<Long> result = new LinkedHashSet<>();
        result.addAll(directReportsOf(userId));
        result.add(userId);
        return new ArrayList<>(result);
    }

    private List<Long> directReportsOf(Long userId) {
        if (userId == null) return List.of();
        return userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getManagerId, userId)
                        .eq(SysUser::getDeleted, 0)
                        .eq(SysUser::getStatus, 1))
                .stream().map(SysUser::getId).toList();
    }

    /** 仅本部门（不含子级）—— 旧码 org 语义 */
    private List<Long> resolveDeptOnly(Long userId, Long deptId) {
        if (deptId == null) return List.of(userId);
        List<Long> u = usersInDepts(new LinkedHashSet<>(List.of(deptId)));
        if (!u.contains(userId)) u.add(userId);
        return u;
    }

    /** 可见部门集合（scope 接口用）：U 中用户所属 deptId 去重 + 本人部门 */
    public Optional<List<Long>> resolveVisibleDeptIds(SecurityUser user) {
        Optional<List<Long>> uOpt = resolve(user);
        if (uOpt.isEmpty()) return Optional.empty(); // all：不过滤
        List<Long> u = uOpt.get();
        Set<Long> deptIds = new LinkedHashSet<>();
        if (!u.isEmpty()) {
            List<SysUser> users = userMapper.selectByIds(u);
            for (SysUser su : users) {
                if (su.getDeptId() != null) deptIds.add(su.getDeptId());
            }
        }
        if (user.getDeptId() != null) deptIds.add(user.getDeptId());
        return Optional.of(new ArrayList<>(deptIds));
    }

    // ---- 各级别实现 ----

    private List<Long> resolveTeam(Long userId) {
        Set<Long> result = new LinkedHashSet<>();
        result.add(userId);
        List<Long> currentLevel = List.of(userId);
        for (int depth = 0; depth < TEAM_MAX_DEPTH && !currentLevel.isEmpty(); depth++) {
            List<Long> subs = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                            .in(SysUser::getManagerId, currentLevel)
                            .eq(SysUser::getDeleted, 0)
                            .eq(SysUser::getStatus, 1))
                    .stream().map(SysUser::getId).toList();
            List<Long> fresh = subs.stream().filter(id -> result.add(id)).toList();
            currentLevel = fresh;
        }
        return new ArrayList<>(result);
    }

    private List<Long> resolveDeptTree(Long userId, Long deptId) {
        if (deptId == null) return List.of(userId);
        Set<Long> deptIds = collectSubtree(deptId, null);
        List<Long> u = usersInDepts(deptIds);
        if (!u.contains(userId)) u.add(userId);
        return u;
    }

    private List<Long> resolveByAncestorType(Long userId, Long deptId, int targetType) {
        if (deptId == null) return List.of(userId);
        Long anchor = findAncestorOfType(deptId, targetType);
        // 【WP1.3 2026-11-13 fail-closed】无对应 dept_type 祖先 → 空集(本解析器契约: 空=仅本人),
        // 不再回退(office 退化 dept 树 / region 沿根放大全集团)。验收: 总部用户选"本大区"→0 条他人数据。
        if (anchor == null) return List.of(userId);
        Set<Long> deptIds = collectSubtree(anchor, null);
        List<Long> u = usersInDepts(deptIds);
        if (!u.contains(userId)) u.add(userId);
        return u;
    }

    /** 【WP1.2】custom 解析: 严格按原始行 includeChildren(true 展开子树/false 仅本组织) */
    private List<Long> resolveCustom(SecurityUser user, Long userId) {
        java.util.List<com.aigicrm.security.ManagedOrgRef> refs = user.getManagedOrgRefs();
        if (refs == null || refs.isEmpty()) {
            // 【修复 2026-08-10 P1-06】新模型 role_perm_scope 配 custom 时 refs 未装载
            // (装载仅在 dataScope=custom / override=custom 时发生)——按用户角色现查 sys_role_org 回退,
            // 否则自定义范围对新模型配置静默退化为仅本人
            refs = loadRoleOrgRefs(user);
            if (refs.isEmpty()) return List.of(userId);
        }
        Set<Long> deptIds = new LinkedHashSet<>();
        for (com.aigicrm.security.ManagedOrgRef ref : refs) {
            if (ref == null || ref.getOrgId() == null) continue; // 脏数据防御
            if (ref.expandChildren()) {
                deptIds.addAll(collectSubtree(ref.getOrgId(), null));
            } else {
                deptIds.add(ref.getOrgId());
            }
        }
        List<Long> u = usersInDepts(deptIds);
        if (!u.contains(userId)) u.add(userId);
        return u;
    }

    /** 【WP1.2】按用户全部角色现查 sys_role_org 授权组织**原始行**(不预展开)——custom 范围装载回退 */
    private java.util.List<com.aigicrm.security.ManagedOrgRef> loadRoleOrgRefs(SecurityUser user) {
        if (user.getUserId() == null) return java.util.List.of();
        java.util.List<com.aigicrm.module.system.entity.SysRoleOrg> rows = roleOrgMapper.selectByUserId(user.getUserId());
        if (rows == null || rows.isEmpty()) return java.util.List.of();
        java.util.List<com.aigicrm.security.ManagedOrgRef> refs = new ArrayList<>();
        for (com.aigicrm.module.system.entity.SysRoleOrg ro : rows) {
            if (ro.getOrgId() == null) continue;
            refs.add(new com.aigicrm.security.ManagedOrgRef(ro.getOrgId(), ro.getIncludeChildren()));
        }
        return refs;
    }

    /** org_and_children(库存兼容码) = 本人部门树 ∪ 托管/自定义授权组织子树(与列表 applyDataScope 同口径) */
    private List<Long> resolveOrgAndChildren(SecurityUser user, Long userId, Long deptId) {
        Set<Long> deptIds = new LinkedHashSet<>();
        if (deptId != null) collectSubtree(deptId, deptIds);
        if (user.getManagedOrgIds() != null) {
            for (Long orgId : user.getManagedOrgIds()) {
                if (orgId == null) continue; // 脏数据防御
                collectSubtree(orgId, deptIds);
            }
        }
        if (deptIds.isEmpty()) return List.of(userId);
        List<Long> u = usersInDepts(deptIds);
        if (!u.contains(userId)) u.add(userId);
        return u;
    }

    private Set<Long> collectSubtree(Long rootId, Set<Long> acc) {
        if (acc == null) acc = new LinkedHashSet<>();
        acc.add(rootId);
        List<Long> children = deptMapper.selectList(new LambdaQueryWrapper<SysDept>()
                        .eq(SysDept::getParentId, rootId)
                        .eq(SysDept::getStatus, 1))
                .stream().map(SysDept::getId).toList();
        // 环保护：已收集过的节点不再递归，防止 parent_id 环数据死循环
        for (Long c : children) {
            if (acc.add(c)) collectSubtree(c, acc);
        }
        return acc;
    }

    private Long findAncestorOfType(Long deptId, int type) {
        Long cur = deptId;
        for (int i = 0; i < 20 && cur != null; i++) {
            SysDept d = deptMapper.selectById(cur);
            if (d == null) return null;
            if (d.getDeptType() != null && d.getDeptType() == type) return d.getId();
            cur = d.getParentId();
        }
        return null;
    }

    // 【WP1.3 2026-11-13】findRoot 已随 region/office fail-closed 一并退役（唯一调用方是旧回退路径）

    private List<Long> usersInDepts(Set<Long> deptIds) {
        if (deptIds.isEmpty()) return new ArrayList<>();
        // 注意：Stream.toList() 返回不可变列表，调用方需要 add(本人)，必须包一层可变 ArrayList
        return new ArrayList<>(userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                        .in(SysUser::getDeptId, deptIds)
                        .eq(SysUser::getDeleted, 0)
                        .eq(SysUser::getStatus, 1))
                .stream().map(SysUser::getId).toList());
    }
}
