package com.aigicrm.it;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 【QUALITY-BASE-DELTA-20261208 S2】数据范围的 11 个档位，在真库上按真实链路验：
 * 真登录 → 带令牌调客户列表和选人接口 → 结果与「按档位语义手写出来的期望」逐个比对。
 *
 * <p>为什么必须是真库：范围解析这一段（{@code OrgScopeResolver}、{@code RolePermScopeService}、{@code CustomerScopeService}）
 * 全是直接写 SQL 查组织、人员、汇报关系，靠模拟对象验不出「SQL 在 MySQL 上到底返回了什么」；
 * 登录时装载的配置也只有真走一遍才知道对不对。</p>
 *
 * <p>夹具（每次运行随机命名，用完整份删除）：</p>
 * <pre>
 *   公司 C
 *   ├─ 大区一 R1 ─ 办事处一 O1 ─ 部门一 D1 ─ 部门一甲 D1a（几条汇报链挂在这里）
 *   │             │             ├─ 部门二 D2
 *   │             │             └─ 视角部门 V   ← 多数场景的视角账号都放在这里
 *   │             └─ 办事处二 O2 ─ 部门三 D3
 *   └─ 大区二 R2 ─ 办事处三 O3 ─ 部门四 D4
 *   独立部门 X（上面没有大区 / 办事处）      无集团部门 NG（不属于任何集团）
 * </pre>
 * 每个人员各有自己负责的一个客户；另有几个客户挂在部门上、负责人是公司账号——用来分清「按负责人」和「按客户归属组织」两种锚点。
 *
 * <p>期望集合是按档位的定义手写的（「本办事处及以下 = 办事处整棵子树里的人」），不是照着实现的逻辑再算一遍。</p>
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ScopeResolutionIT extends AbstractRealDbIT {

    private static final String MODULE = "customer";
    private static final String VIEW = "view";
    private static final String OWNER = "OWNER";
    private static final String ORG = "ORG";
    private static final int TYPE_COMPANY = 1;
    private static final int TYPE_REGION = 2;
    private static final int TYPE_OFFICE = 3;
    private static final int TYPE_DEPT = 4;

    private ItFixtures fx;

    // ---- 组织 ----
    private long c;
    private long r1;
    private long r2;
    private long o1;
    private long o2;
    private long o3;
    private long d1;
    private long d2;
    private long d3;
    private long d4;
    private long d1a;
    private long d1b;
    private long v;
    private long x;
    private long ng;

    // ---- 人员 ----
    private long uC;
    private long uR1;
    private long uR2;
    private long uO1;
    private long uO2;
    private long uO3;
    private long uD1;
    private long uD2;
    private long uD3;
    private long uD4;
    private long uD1a;
    private long uD1b;
    private long uT1;
    private long uT2;
    private long uT3;
    private long uT4;
    private long uT5;
    private long uT6;
    private long uT7;
    private long uT8;
    private long uDis;
    private long uNG;

    /** 每个夹具人员自己负责的那个客户 */
    private final Map<Long, Long> ownCustomer = new HashMap<>();
    /** 挂在部门上、负责人是公司账号的客户 */
    private final Map<Long, Long> customerOfDept = new HashMap<>();
    /** 客户编号 → 人话名字（断言失败时打印用） */
    private final Map<Long, String> customerLabel = new HashMap<>();
    private long deletedCustomer;

    /** 场景 → 视角账号（所在部门用于算期望集合） */
    private final Map<String, Viewer> viewers = new LinkedHashMap<>();
    private final Map<String, ItFixtures.Role> roles = new HashMap<>();
    private final Map<String, String> tokens = new HashMap<>();

    private record Viewer(long userId, long deptId) {
    }

    @BeforeAll
    void seed() throws Exception {
        fx = newFixtures();
        fx.ensureMainGroup();
        c = fx.dept("公司", 0, TYPE_COMPANY);
        r1 = fx.dept("大区一", c, TYPE_REGION);
        r2 = fx.dept("大区二", c, TYPE_REGION);
        o1 = fx.dept("办事处一", r1, TYPE_OFFICE);
        o2 = fx.dept("办事处二", r1, TYPE_OFFICE);
        o3 = fx.dept("办事处三", r2, TYPE_OFFICE);
        d1 = fx.dept("部门一", o1, TYPE_DEPT);
        d2 = fx.dept("部门二", o1, TYPE_DEPT);
        d3 = fx.dept("部门三", o2, TYPE_DEPT);
        d4 = fx.dept("部门四", o3, TYPE_DEPT);
        d1a = fx.dept("部门一甲", d1, TYPE_DEPT);
        d1b = fx.dept("部门一乙", d1, TYPE_DEPT);
        v = fx.dept("视角部门", o1, TYPE_DEPT);
        x = fx.dept("独立部门", 0, TYPE_DEPT);
        ng = fx.dept("无集团部门", 0, TYPE_DEPT, null);

        uC = person("公司账号", c, null, null);
        uR1 = person("大区一负责人", r1, null, uC);
        uR2 = person("大区二负责人", r2, null, uC);
        uO1 = person("办事处一负责人", o1, o1, uR1);
        uO2 = person("办事处二负责人", o2, o2, uR1);
        uO3 = person("办事处三负责人", o3, o3, uR2);
        uD1 = person("部门一负责人", d1, o1, uO1);
        uD2 = person("部门二负责人", d2, o1, uO1);
        uD3 = person("部门三负责人", d3, o2, uO2);
        uD4 = person("部门四负责人", d4, o3, uO3);
        uD1a = person("部门一甲的人", d1a, o1, uD1);
        uD1b = person("部门一乙的人", d1b, o1, uD1);
        // 这个人只作为「部门独立、没有办事处」的背景数据存在，没有用例按它的编号取数
        person("独立部门的人", x, null, uC);
        uDis = person("已停用的人", d1, o1, uD1);
        fx.disableUser(uDis);
        uNG = person("无集团部门的人", ng, null, null);

        // 挂在部门上的客户：负责人是公司账号，按组织看的人能看到、按负责人看的人看不到
        attachToDept(d1, "挂部门一", o1, r1);
        attachToDept(o1, "挂办事处一", o1, r1);
        attachToDept(r1, "挂大区一", null, r1);
        attachToDept(d2, "挂部门二", o1, r1);
        attachToDept(o3, "挂办事处三", o3, r2);
        deletedCustomer = fx.customer("已删除的客户", uD2, d2, o1, r1);
        customerLabel.put(deletedCustomer, "已删除的客户");
        fx.softDeleteCustomer(deletedCustomer);

        // ---- 视角账号：一个场景一个账号一个角色，互不干扰 ----
        // 按负责人解析的档位
        tierViewer("self", v, "self", OWNER);
        tierViewer("org", v, "org", OWNER);
        tierViewer("dept", v, "dept", OWNER);
        tierViewer("office_only", v, "office_only", OWNER);
        tierViewer("office", v, "office", OWNER);
        tierViewer("region_only", v, "region_only", OWNER);
        tierViewer("region", v, "region", OWNER);
        tierViewer("all", v, "all", OWNER);
        tierViewer("custom", v, "custom", OWNER);
        fx.customOrg(roles.get("custom"), d2, false);
        fx.customOrg(roles.get("custom"), r2, true);

        // 按客户归属组织解析的档位
        tierViewer("org@ORG", v, "org", ORG);
        tierViewer("dept@ORG", v, "dept", ORG);
        tierViewer("office_only@ORG", v, "office_only", ORG);
        tierViewer("office@ORG", v, "office", ORG);
        tierViewer("region_only@ORG", v, "region_only", ORG);
        tierViewer("region@ORG", v, "region", ORG);
        tierViewer("custom@ORG", v, "custom", ORG);
        fx.customOrg(roles.get("custom@ORG"), d2, false);
        fx.customOrg(roles.get("custom@ORG"), r2, true);
        // 配了「按组织」也没用：以人为锚的档位恒按负责人解析
        tierViewer("self@ORG", v, "self", ORG);

        // 以人为锚的档位：视角账号放在部门一甲，各自带一条汇报链
        tierViewer("direct", d1a, "direct", OWNER);
        tierViewer("team", d1a, "team", OWNER);

        // 并集与优先级规则
        ruleViewer("union_officeOnly_regionOnly", v);
        fx.grantRole(viewers.get("union_officeOnly_regionOnly").userId(), singleTierRole("并集-本办事处", "office_only", OWNER));
        fx.grantRole(viewers.get("union_officeOnly_regionOnly").userId(), singleTierRole("并集-本大区", "region_only", OWNER));
        ruleViewer("any_role_all", v);
        fx.grantRole(viewers.get("any_role_all").userId(), singleTierRole("任一角色全公司-本人", "self", OWNER));
        fx.grantRole(viewers.get("any_role_all").userId(), singleTierRole("任一角色全公司-全公司", "all", OWNER));
        wildcardViewer("wildcard_default_region", "region", null);
        wildcardViewer("exact_beats_wildcard_self", "all", "self");
        ItFixtures.Role roleOfUserOverride = singleTierRole("用户级覆盖-角色全公司", "all", OWNER);
        ruleViewer("user_over_role_self", v);
        fx.grantRole(viewers.get("user_over_role_self").userId(), roleOfUserOverride);
        fx.userScope(viewers.get("user_over_role_self").userId(), MODULE, VIEW, "self", OWNER);

        // 岗位级：岗位挂在办事处一
        ItFixtures.Role roleOfPositionCase = singleTierRole("岗位级覆盖-角色全公司", "all", OWNER);
        ruleViewer("position_over_role_office_only", v);
        fx.grantRole(viewers.get("position_over_role_office_only").userId(), roleOfPositionCase);
        long position = fx.position("岗位级范围", o1);
        fx.assignPosition(viewers.get("position_over_role_office_only").userId(), position);
        fx.positionScope(position, MODULE, VIEW, "office_only", OWNER);

        ruleViewer("user_over_position_self", v);
        fx.grantRole(viewers.get("user_over_position_self").userId(), roleOfPositionCase);
        // 岗位级的档位行一行就够（主体 + 模块 + 动作上有唯一约束），两个场景共用同一个岗位
        fx.assignPosition(viewers.get("user_over_position_self").userId(), position);
        fx.userScope(viewers.get("user_over_position_self").userId(), MODULE, VIEW, "self", OWNER);

        // 没配权限中心档位时回退角色的兜底档
        ruleViewer("fallback_role_data_scope_dept", v);
        fx.grantRole(viewers.get("fallback_role_data_scope_dept").userId(), fallbackRole("兜底-本部门及以下", "dept"));
        ruleViewer("fallback_multi_role_scopes", v);
        fx.grantRole(viewers.get("fallback_multi_role_scopes").userId(), fallbackRole("兜底-多角色-仅本人", "self"));
        fx.grantRole(viewers.get("fallback_multi_role_scopes").userId(), fallbackRole("兜底-多角色-本办事处及以下", "office"));

        // 失败关闭：独立部门（上面没有大区 / 办事处）、无集团部门（租户层恒空）
        tierViewer("standalone_region", x, "region", OWNER);
        tierViewer("standalone_office", x, "office", OWNER);
        tierViewer("standalone_region_only", x, "region_only", OWNER);
        tierViewer("standalone_all", x, "all", OWNER);
        tierViewer("nogroup_all", ng, "all", OWNER);
        tierViewer("nogroup_self", ng, "self", OWNER);

        // 汇报链与用户级覆盖（视角账号要先建好，汇报对象才填得上）
        ruleViewer("fallback_user_override_direct", d1a);
        long directViewer = viewers.get("direct").userId();
        long teamViewer = viewers.get("team").userId();
        long overrideViewer = viewers.get("fallback_user_override_direct").userId();
        fx.grantRole(overrideViewer, fallbackRole("兜底-本人加用户级覆盖", "self"));
        fx.overrideDataScope(overrideViewer, "direct");
        uT1 = person("汇报链1", d1b, o1, teamViewer);
        uT2 = person("汇报链2", d1b, o1, uT1);
        uT3 = person("汇报链3", d1b, o1, uT2);
        uT4 = person("汇报链4", d1b, o1, uT3);
        uT5 = person("汇报链5", d1b, o1, uT4);
        uT6 = person("汇报链6", d1b, o1, uT5);
        uT7 = person("直接下级", d1b, o1, directViewer);
        uT8 = person("覆盖后的直接下级", d1b, o1, overrideViewer);

        // 夹具角色靠菜单表里的 customer:view 拿到客户查看权限；库里没有这个码时后面全是 403，先在这里说清楚
        Integer bound = appJdbc.queryForObject("SELECT COUNT(*) FROM sys_role_menu WHERE role_id = ?", Integer.class,
                roles.get("self").id());
        if (bound == null || bound == 0) {
            throw new IllegalStateException("菜单表里找不到权限码 customer:view，夹具角色拿不到客户查看权限");
        }

        // 所有东西都建完之后再登录：登录时一次性装载角色、岗位和档位配置
        for (Map.Entry<String, Viewer> entry : viewers.entrySet()) {
            tokens.put(entry.getKey(), login(fx, fx.usernameOf(entry.getValue().userId())));
        }
    }

    @AfterAll
    void clean() {
        fx.cleanup();
    }

    // ==================== 期望 ====================

    private long person(String name, long deptId, Long officeId, Long managerId) {
        long userId = fx.user(name, deptId, officeId, managerId);
        ownCustomer.put(userId, fx.customer(name + "的客户", userId, deptId, officeId, regionOf(deptId)));
        customerLabel.put(ownCustomer.get(userId), name + "的客户");
        return userId;
    }

    private void attachToDept(long deptId, String name, Long officeId, Long regionId) {
        long customerId = fx.customer(name, uC, deptId, officeId, regionId);
        customerOfDept.put(deptId, customerId);
        customerLabel.put(customerId, name);
    }

    /** 部门所在的办事处（人员的 office_id）：办事处本身与它下面的部门 */
    private Long officeOf(long deptId) {
        if (List.of(o1, d1, d2, d1a, d1b, v).contains(deptId)) {
            return o1;
        }
        if (deptId == o2 || deptId == d3) {
            return o2;
        }
        if (deptId == o3 || deptId == d4) {
            return o3;
        }
        return null;
    }

    /** 部门所在的大区（客户归属用） */
    private Long regionOf(long deptId) {
        if (List.of(r1, o1, o2, d1, d2, d3, d1a, d1b, v).contains(deptId)) {
            return r1;
        }
        if (List.of(r2, o3, d4).contains(deptId)) {
            return r2;
        }
        return null;
    }

    /** 建视角账号：一个人 + 它自己负责的一个客户 */
    private long viewerAccount(String key, long deptId) {
        long userId = person("视角-" + key, deptId, officeOf(deptId), null);
        viewers.put(key, new Viewer(userId, deptId));
        return userId;
    }

    /** 建一个只有「customer×view = 某档」的角色（带客户查看权限） */
    private ItFixtures.Role singleTierRole(String name, String level, String anchor) {
        ItFixtures.Role role = fx.role(name, "self");
        fx.grantPermission(role, "customer:view");
        fx.roleScope(role, MODULE, VIEW, level, anchor);
        return role;
    }

    private void tierViewer(String key, long deptId, String level, String anchor) {
        long userId = viewerAccount(key, deptId);
        ItFixtures.Role role = singleTierRole(key, level, anchor);
        fx.grantRole(userId, role);
        roles.put(key, role);
    }

    /** 回退场景用的角色：不配权限中心的档位，只带客户查看权限和角色的兜底档 */
    private ItFixtures.Role fallbackRole(String name, String dataScope) {
        ItFixtures.Role role = fx.role(name, dataScope);
        fx.grantPermission(role, "customer:view");
        return role;
    }

    /** 只建账号、不配角色的场景：规则由调用处自己配 */
    private void ruleViewer(String key, long deptId) {
        viewerAccount(key, deptId);
    }

    /** 默认范围行（模块通配 + 动作通配），可另配一条精确行 */
    private void wildcardViewer(String key, String wildcardLevel, String exactLevel) {
        long userId = viewerAccount(key, v);
        ItFixtures.Role role = fx.role(key, "self");
        fx.grantRole(userId, role);
        fx.grantPermission(role, "customer:view");
        fx.roleScope(role, "*", "*", wildcardLevel, OWNER);
        if (exactLevel != null) {
            fx.roleScope(role, MODULE, VIEW, exactLevel, OWNER);
        }
    }

    private long id(String key) {
        return viewers.get(key).userId();
    }

    private Set<Long> own(long... userIds) {
        Set<Long> out = new TreeSet<>();
        for (long userId : userIds) {
            out.add(ownCustomer.get(userId));
        }
        return out;
    }

    private Set<Long> viewersIn(long deptId) {
        List<Long> userIds = new ArrayList<>();
        for (Viewer viewer : viewers.values()) {
            if (viewer.deptId() == deptId) {
                userIds.add(viewer.userId());
            }
        }
        long[] array = new long[userIds.size()];
        for (int i = 0; i < array.length; i++) {
            array[i] = userIds.get(i);
        }
        return own(array);
    }

    private Set<Long> customersOfDepts(long... deptIds) {
        Set<Long> out = new TreeSet<>();
        for (long deptId : deptIds) {
            out.add(customerOfDept.get(deptId));
        }
        return out;
    }

    /** 办事处一整棵子树里的人的客户（不含已停用的） */
    private Set<Long> office1People() {
        return own(uO1, uD1, uD2, uD1a, uD1b, uT1, uT2, uT3, uT4, uT5, uT6, uT7, uT8);
    }

    /** 大区一整棵子树里的人的客户（不含已停用的） */
    private Set<Long> region1People() {
        return union(own(uR1), office1People(), own(uO2, uD3));
    }

    private Set<Long> customPeople() {
        return own(uD2, uR2, uO3, uD4);
    }

    /** 全部在用的夹具客户（已删除的除外） */
    private Set<Long> everythingActive() {
        Set<Long> out = union(new TreeSet<>(ownCustomer.values()), new TreeSet<>(customerOfDept.values()));
        out.remove(deletedCustomer);
        return out;
    }

    private Set<Long> activeFixtureUsersInGroup1() {
        Set<Long> out = new TreeSet<>(ownCustomer.keySet());
        out.remove(uDis);
        out.remove(uNG);
        out.removeAll(viewerUserIds(ng));
        return out;
    }

    private List<Long> viewerUserIds(long deptId) {
        List<Long> out = new ArrayList<>();
        for (Viewer viewer : viewers.values()) {
            if (viewer.deptId() == deptId) {
                out.add(viewer.userId());
            }
        }
        return out;
    }

    @SafeVarargs
    private static Set<Long> union(Set<Long>... sets) {
        Set<Long> out = new TreeSet<>();
        for (Set<Long> set : sets) {
            out.addAll(set);
        }
        return out;
    }

    private String describe(Set<Long> customerIds) {
        List<String> names = new ArrayList<>();
        for (Long customerId : customerIds) {
            names.add(customerLabel.getOrDefault(customerId, "客户" + customerId));
        }
        return names.toString();
    }

    // ==================== 用例 ====================

    @Test
    void ownerAnchorTiers() throws Exception {
        assertVisible("按负责人解析的档位", List.of("self", "org", "dept", "office_only", "office", "region_only", "region",
                "custom"));
        assertVisible("按负责人解析的全公司档", List.of("all"), true);
    }

    @Test
    void orgAnchorTiers() throws Exception {
        assertVisible("按客户归属组织解析的档位", List.of("org@ORG", "dept@ORG", "office_only@ORG", "office@ORG",
                "region_only@ORG", "region@ORG", "custom@ORG", "self@ORG"));
    }

    @Test
    void personAnchoredTiers() throws Exception {
        assertVisible("以人为锚的档位", List.of("direct", "team", "self@ORG"));
    }

    @Test
    void unionAndPriorityRules() throws Exception {
        assertVisible("并集与优先级", List.of("union_officeOnly_regionOnly", "wildcard_default_region",
                "exact_beats_wildcard_self", "user_over_role_self", "position_over_role_office_only",
                "user_over_position_self"));
        assertVisible("任一角色是全公司就是全公司", List.of("any_role_all"), true);
    }

    @Test
    void fallbackToRoleDataScope() throws Exception {
        assertVisible("没配档位时回退角色的兜底档", List.of("fallback_role_data_scope_dept", "fallback_multi_role_scopes",
                "fallback_user_override_direct"));
    }

    @Test
    void failClosedCases() throws Exception {
        assertVisible("推不出去就只剩自己", List.of("standalone_region", "standalone_office", "standalone_region_only"));
        assertVisible("全公司档不受组织位置影响", List.of("standalone_all"), true);
        assertVisible("不属于任何集团的账号连自己的客户都看不到（租户层恒空）", List.of("nogroup_all", "nogroup_self"));
    }

    @Test
    void disabledOwnersAndDeletedCustomersStayHidden() throws Exception {
        // 按负责人看：停用的人不在任何组织档位里，他负责的客户也就看不到
        Set<Long> byOwner = visibleCustomerIds(tokens.get("office"));
        assertFalse(byOwner.contains(ownCustomer.get(uDis)), "已停用的人负责的客户不应出现在按负责人的办事处档里");
        // 按组织看：范围是部门，不看负责人的状态——停用的人的客户仍在部门里，看得到
        Set<Long> byDept = visibleCustomerIds(tokens.get("office@ORG"));
        assertTrue(byDept.contains(ownCustomer.get(uDis)), "按客户归属组织解析时不看负责人状态");
        // 已删除的客户任何档位都不出现
        assertFalse(byOwner.contains(deletedCustomer));
        assertFalse(byDept.contains(deletedCustomer));
        Set<Long> everything = visibleCustomerIds(tokens.get("all"));
        assertFalse(everything.contains(deletedCustomer));
    }

    @Test
    void scopeUsersEndpointFollowsTheSameDecision() throws Exception {
        Map<String, Set<Long>> expected = new LinkedHashMap<>();
        expected.put("self", Set.of(id("self")));
        expected.put("direct", Set.of(id("direct"), uT7));
        expected.put("team", ids(id("team"), uT1, uT2, uT3, uT4, uT5));
        expected.put("office_only", ids(id("office_only"), uO1));
        expected.put("office_only@ORG", Set.of(uO1));
        expected.put("region_only", ids(id("region_only"), uR1));
        expected.put("region_only@ORG", Set.of(uR1));
        expected.put("standalone_region", Set.of(id("standalone_region")));

        List<String> mismatches = new ArrayList<>();
        for (Map.Entry<String, Set<Long>> entry : expected.entrySet()) {
            Set<Long> actual = longSet(getJson(tokens.get(entry.getKey()), "/api/common/scope/users?module=customer"),
                    "$.data[*].id");
            if (!actual.equals(entry.getValue())) {
                mismatches.add(entry.getKey() + "：选人接口应给 " + entry.getValue().size() + " 人，实际 " + actual.size()
                        + " 人；多出 " + difference(actual, entry.getValue()) + "，缺少 " + difference(entry.getValue(), actual));
            }
        }
        // 全公司档：当前集团里全部在用账号
        Set<Long> all = longSet(getJson(tokens.get("all"), "/api/common/scope/users?module=customer"), "$.data[*].id");
        Set<Long> activeFixtureUsers = activeFixtureUsersInGroup1();
        if (!all.containsAll(activeFixtureUsers)) {
            mismatches.add("all：选人接口缺少在用的夹具账号 " + difference(activeFixtureUsers, all));
        }
        if (ENV.mode() == ItEnvironment.Mode.EMPTY && !all.equals(activeFixtureUsers)) {
            mismatches.add("all：空库里选人接口应正好是在用的夹具账号，多出 " + difference(all, activeFixtureUsers));
        }
        assertTrue(mismatches.isEmpty(), () -> "选人接口的范围与期望不一致：\n" + String.join("\n", mismatches));
    }

    private static Set<Long> ids(long... userIds) {
        Set<Long> out = new TreeSet<>();
        for (long userId : userIds) {
            out.add(userId);
        }
        return out;
    }

    private static Set<Long> difference(Set<Long> from, Set<Long> other) {
        Set<Long> out = new TreeSet<>(from);
        out.removeAll(other);
        return out;
    }

    // ==================== 断言 ====================

    private void assertVisible(String title, List<String> keys, boolean... supersetOnly) throws Exception {
        List<String> mismatches = new ArrayList<>();
        for (String key : keys) {
            Set<Long> expected = expectedCustomersFor(key);
            Set<Long> actual = visibleCustomerIds(tokens.get(key));
            boolean superset = supersetOnly.length > 0 && supersetOnly[0];
            boolean ok = superset && ENV.mode() != ItEnvironment.Mode.EMPTY ? actual.containsAll(expected)
                    : actual.equals(expected);
            if (!ok) {
                mismatches.add(key + "：应看到 " + describe(expected) + "；实际 " + describe(actual));
            }
        }
        assertTrue(mismatches.isEmpty(), () -> title + "：客户列表的范围与期望不一致：\n" + String.join("\n", mismatches));
    }

    /** 按档位的定义手写的期望（「本办事处及以下 = 办事处整棵子树里的人的客户」，以此类推） */
    private Set<Long> expectedCustomersFor(String key) {
        return switch (key) {
            case "self", "self@ORG", "exact_beats_wildcard_self", "user_over_role_self", "user_over_position_self",
                 "standalone_region", "standalone_office", "standalone_region_only" -> own(id(key));
            case "org", "dept", "org@ORG", "dept@ORG", "fallback_role_data_scope_dept" -> viewersIn(v);
            case "office_only", "position_over_role_office_only" -> union(own(uO1), own(id(key)));
            case "office", "fallback_multi_role_scopes" -> union(office1People(), viewersIn(v), viewersIn(d1a));
            case "region_only" -> union(own(uR1), own(id(key)));
            case "region", "wildcard_default_region" -> union(region1People(), viewersIn(v), viewersIn(d1a));
            case "custom" -> union(customPeople(), own(id(key)));
            case "office_only@ORG" -> union(own(uO1), customersOfDepts(o1));
            case "office@ORG" -> union(office1People(), own(uDis), viewersIn(v), viewersIn(d1a),
                    customersOfDepts(d1, o1, d2));
            case "region_only@ORG" -> union(own(uR1), customersOfDepts(r1));
            case "region@ORG" -> union(region1People(), own(uDis), viewersIn(v), viewersIn(d1a),
                    customersOfDepts(d1, o1, d2, r1));
            case "custom@ORG" -> union(customPeople(), customersOfDepts(d2, o3));
            case "direct" -> own(id("direct"), uT7);
            case "team" -> own(id("team"), uT1, uT2, uT3, uT4, uT5);
            case "union_officeOnly_regionOnly" -> union(own(uO1), own(uR1), own(id(key)));
            case "fallback_user_override_direct" -> own(id(key), uT8);
            case "all", "standalone_all", "any_role_all" -> everythingActive();
            case "nogroup_all", "nogroup_self" -> Set.of();
            default -> throw new IllegalArgumentException("没有为场景写期望: " + key);
        };
    }
}
