package com.aigicrm.it;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 【PERSON-PICKER-DELTA-20261208】统一选人接口，在真库上验。
 *
 * <p>钉的是变更单第二节的口径：候选集只有一种（当前集团的在用成员、去掉服务账号、默认不含本人）；
 * 姓名按包含、拼音按前缀；账号只对有人员查看权限的人下发和开放搜索；回显不出本集团、已停用的标成不可再选；
 * 「最近」只记候选集里的人、每人留 10 个、重新选排到最前。</p>
 *
 * <p>夹具里的姓名是编的常见姓名，用来验拼音搜索；不是任何真实的人。</p>
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PersonPickerIT extends AbstractRealDbIT {

    private static final int TYPE_COMPANY = 1;
    private static final int TYPE_REGION = 2;
    private static final int TYPE_OFFICE = 3;
    private static final int TYPE_DEPT = 4;

    private ItFixtures fx;
    private long group2;
    private long company;
    private long region;
    private long office;
    private long deptA;
    private long deptB;
    private long deptChild;
    private long deptOtherGroup;
    private long deptDisabled;

    private long me;
    private long zhangsan;
    private long lisi;
    private long wangwu;
    private long zhaoliu;
    private long shanliqing;
    private long lvbu;
    private long serviceUser;
    private long disabledUser;
    private long deletedUser;
    private long otherGroupUser;
    private long canSee;
    private long customerViewer;
    private long recentUser;
    private final List<Long> extras = new ArrayList<>();

    private String myToken;
    private String canSeeToken;
    private String customerViewerToken;
    private String recentUserToken;

    @BeforeAll
    void seed() throws Exception {
        fx = newFixtures();
        fx.ensureMainGroup();
        group2 = fx.group("第二集团");
        company = fx.dept("公司", 0, TYPE_COMPANY);
        region = fx.dept("大区", company, TYPE_REGION);
        office = fx.dept("办事处", region, TYPE_OFFICE);
        deptA = fx.dept("部门甲", office, TYPE_DEPT);
        deptB = fx.dept("部门乙", office, TYPE_DEPT);
        deptChild = fx.dept("部门甲下的组", deptA, TYPE_DEPT);
        deptOtherGroup = fx.dept("别的集团的部门", 0, TYPE_DEPT, group2);
        deptDisabled = fx.dept("已停用部门", office, TYPE_DEPT);
        fx.disableDept(deptDisabled);
        // 部门排序号：部门乙(1) < 部门甲下的组(3) < 部门甲(5)，用来验「按部门排序号、再按编号」
        appJdbc.update("UPDATE sys_dept SET sort_order = 1 WHERE id = ?", deptB);
        appJdbc.update("UPDATE sys_dept SET sort_order = 3 WHERE id = ?", deptChild);
        appJdbc.update("UPDATE sys_dept SET sort_order = 5 WHERE id = ?", deptA);

        me = fx.user("我", deptA, null, null);
        lisi = fx.userNamed("李四", deptA, null, me);
        zhangsan = fx.userNamed("张三", deptA, null, lisi);
        wangwu = fx.userNamed("王五", deptA, null, null);
        serviceUser = fx.userNamed("监控探针", deptA, null, null);
        fx.markServiceAccount(serviceUser);
        disabledUser = fx.userNamed("已停用", deptA, null, null);
        fx.disableUser(disabledUser);
        deletedUser = fx.userNamed("已删除", deptA, null, null);
        fx.softDeleteUser(deletedUser);
        zhaoliu = fx.userNamed("赵六", deptB, null, null);
        for (int i = 1; i <= 12; i++) {
            extras.add(fx.userNamed("备选" + i, deptB, null, null));
        }
        shanliqing = fx.userNamed("单立青", deptChild, null, null);
        lvbu = fx.userNamed("吕布", deptChild, null, null);
        otherGroupUser = fx.userNamed("外人", deptOtherGroup, null, null);

        ItFixtures.Role canSeeRole = fx.role("能看账号", "self");
        fx.grantPermission(canSeeRole, "system:user:view");
        canSee = fx.userNamed("能看账号的人", deptA, null, null);
        fx.grantRole(canSee, canSeeRole);

        ItFixtures.Role customerRole = fx.role("能看客户", "self");
        fx.grantPermission(customerRole, "customer:view");
        customerViewer = fx.user("能看客户的人", deptB, null, null);
        fx.grantRole(customerViewer, customerRole);

        recentUser = fx.user("最近测试", deptB, null, null);

        myToken = login(fx, fx.usernameOf(me));
        canSeeToken = login(fx, fx.usernameOf(canSee));
        customerViewerToken = login(fx, fx.usernameOf(customerViewer));
        recentUserToken = login(fx, fx.usernameOf(recentUser));
    }

    @AfterAll
    void clean() {
        fx.cleanup();
    }

    // ------------------------------------------------------------------ 候选集

    /** 【口径 1】候选集 = 当前集团的在用成员，去掉服务账号，默认不含本人 */
    @Test
    void candidateSetIsEnabledGroupMembersWithoutServiceAccountsOrMyself() throws Exception {
        Set<Long> got = ids(myToken, "tab", "all", "size", "200");
        assertEquals(expectedCandidatesForMe(), got);
        assertFalse(got.contains(me), "默认不含本人");
        assertFalse(got.contains(serviceUser), "服务账号不进选人（BUG-20261207-006）");
        assertFalse(got.contains(disabledUser), "停用的账号不能选");
        assertFalse(got.contains(deletedUser), "已删除的账号不能选");
        assertFalse(got.contains(otherGroupUser), "别的集团的人不能选");
    }

    @Test
    void includeSelfAddsOnlyMe() throws Exception {
        Set<Long> got = ids(myToken, "tab", "all", "size", "200", "includeSelf", "true");
        Set<Long> expected = new TreeSet<>(expectedCandidatesForMe());
        expected.add(me);
        assertEquals(expected, got);
        assertFalse(got.contains(serviceUser), "含本人的时候，服务账号仍然不进选人");
    }

    @Test
    void excludedIdsAreLeftOut() throws Exception {
        Set<Long> got = ids(myToken, "tab", "all", "size", "200", "excludeIds", lisi + "," + zhangsan);
        Set<Long> expected = new TreeSet<>(expectedCandidatesForMe());
        expected.remove(lisi);
        expected.remove(zhangsan);
        assertEquals(expected, got);
    }

    /** 【口径 8 / INV-13】按部门排序号、再按编号：两次调用顺序相同 */
    @Test
    void candidatesAreOrderedByDepartmentSortOrderThenId() throws Exception {
        List<Long> first = orderedIds(myToken, "tab", "all", "size", "200");
        assertEquals(first, orderedIds(myToken, "tab", "all", "size", "200"), "两次调用的顺序应相同");

        List<Long> deptBUsers = new ArrayList<>();
        deptBUsers.add(zhaoliu);
        deptBUsers.addAll(extras);
        deptBUsers.add(customerViewer);
        deptBUsers.add(recentUser);
        List<Long> expected = new ArrayList<>(deptBUsers);                 // 部门乙：排序号 1
        expected.addAll(List.of(shanliqing, lvbu));                         // 部门甲下的组：排序号 3
        expected.addAll(List.of(lisi, zhangsan, wangwu, canSee));           // 部门甲：排序号 5（按编号）
        assertEquals(expected, first);
    }

    // ------------------------------------------------------------------ 账号披露

    /** 【口径 4】账号只下发给有人员查看权限的人 */
    @Test
    void usernameIsOnlyDisclosedToThoseAllowedToSeeIt() throws Exception {
        List<?> usernames = JsonPath.read(list(myToken, "tab", "all", "size", "200"), "$.data.records[*].username");
        assertTrue(usernames.isEmpty(), "没有人员查看权限的人拿不到任何账号");

        String json = list(canSeeToken, "tab", "all", "size", "200");
        List<?> disclosed = JsonPath.read(json, "$.data.records[*].username");
        long total = ((Number) JsonPath.read(json, "$.data.total")).longValue();
        assertEquals(total, disclosed.size(), "有权限的人每一条都带账号");
        assertEquals(fx.usernameOf(zhangsan), usernameOf(json, zhangsan), "张三那一条带着他的账号");
        assertTrue(fx.usernameOf(zhangsan).startsWith("it-"), "账号是带标记的夹具账号名");
    }

    /** 从候选列表的响应里找出某个人的账号（找不到返回 null） */
    private static String usernameOf(String json, long userId) {
        List<Map<String, Object>> records = JsonPath.read(json, "$.data.records");
        for (Map<String, Object> row : records) {
            if (((Number) row.get("id")).longValue() == userId) {
                return (String) row.get("username");
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ 搜索

    /** 【口径 2】姓名按包含；拼音按前缀（全拼、首字母、混着写都算）；多音字每个读音都算 */
    @Test
    void searchMatchesNameByContainsAndPinyinByPrefix() throws Exception {
        assertEquals(Set.of(zhangsan), ids(myToken, "keyword", "张"));
        assertEquals(Set.of(zhangsan), ids(myToken, "keyword", "zs"));
        assertEquals(Set.of(zhangsan), ids(myToken, "keyword", "zhang"));
        assertEquals(Set.of(zhangsan), ids(myToken, "keyword", "ZS"));
        assertEquals(Set.of(), ids(myToken, "keyword", "san"), "名字中间的一段搜不到");
        assertEquals(Set.of(), ids(myToken, "keyword", "hs"));
        assertEquals(Set.of(shanliqing), ids(myToken, "keyword", "slq"), "多音字姓氏「单」按 shan 的首字母");
        assertEquals(Set.of(shanliqing), ids(myToken, "keyword", "shan"));
        assertEquals(Set.of(shanliqing), ids(myToken, "keyword", "dlq"), "读 dan 也能搜到");
        assertEquals(Set.of(lvbu), ids(myToken, "keyword", "lvbu"));
        assertEquals(Set.of(lvbu), ids(myToken, "keyword", "lubu"), "ü 写成 v 或 u 都行");
        assertEquals(Set.of(wangwu), ids(myToken, "keyword", "王"));
    }

    /** 【口径 2】按账号搜索只对有人员查看权限的人开放 */
    @Test
    void searchByUsernameNeedsPermission() throws Exception {
        String username = fx.usernameOf(zhangsan);
        assertEquals(Set.of(), ids(myToken, "keyword", username), "没有权限的人按账号搜不到");
        assertEquals(Set.of(zhangsan), ids(canSeeToken, "keyword", username));
    }

    // ------------------------------------------------------------------ 页签

    @Test
    void sameDepartmentTabListsOnlyMyDepartment() throws Exception {
        assertEquals(Set.of(lisi, zhangsan, wangwu, canSee), ids(myToken, "tab", "dept", "size", "200"));
        // 别人看「同部门」是别人自己的部门
        assertEquals(Set.of(lisi, zhangsan, wangwu, me), ids(canSeeToken, "tab", "dept", "size", "200"));
    }

    /** 【口径 3】「我的下属」= 汇报链上的下级（本人不算） */
    @Test
    void subordinatesTabFollowsTheReportingChain() throws Exception {
        assertEquals(Set.of(lisi, zhangsan), ids(myToken, "tab", "sub", "size", "200"));
        assertEquals(Set.of(lisi, zhangsan), ids(myToken, "tab", "sub", "size", "200", "includeSelf", "true"),
                "「我的下属」不含本人，即使这个入口允许选本人");
    }

    @Test
    void orgTabIncludesTheWholeSubtree() throws Exception {
        Set<Long> all = expectedCandidatesForMe();
        assertEquals(all, ids(myToken, "tab", "org", "deptId", String.valueOf(office), "size", "200"), "办事处含全部下级");
        assertEquals(all, ids(myToken, "tab", "org", "deptId", String.valueOf(company), "size", "200"), "公司含全部下级");
        assertEquals(Set.of(lisi, zhangsan, wangwu, canSee, shanliqing, lvbu),
                ids(myToken, "tab", "org", "deptId", String.valueOf(deptA), "size", "200"), "部门甲含它下面的组");
        assertEquals(Set.of(shanliqing, lvbu),
                ids(myToken, "tab", "org", "deptId", String.valueOf(deptChild), "size", "200"));
        assertEquals(Set.of(), ids(myToken, "tab", "org", "deptId", String.valueOf(deptOtherGroup), "size", "200"),
                "别的集团的部门：空");
        assertEquals(Set.of(), ids(myToken, "tab", "org", "deptId", "999999999", "size", "200"), "不存在的部门：空");
    }

    @Test
    void tabAndKeywordCombine() throws Exception {
        assertEquals(Set.of(zhangsan), ids(myToken, "tab", "dept", "keyword", "zs"));
        assertEquals(Set.of(), ids(myToken, "tab", "dept", "keyword", "zl"), "赵六不在我的部门");
    }

    // ------------------------------------------------------------------ context

    @Test
    void contextGivesTabCountsAndTheGroupDepartmentTree() throws Exception {
        String json = getJson(myToken, "/api/common/picker/context");
        assertEquals(4L, ((Number) JsonPath.read(json, "$.data.counts.dept")).longValue(), "同部门：除我之外部门甲的 4 个人");
        assertEquals(2L, ((Number) JsonPath.read(json, "$.data.counts.sub")).longValue(), "我的下属：李四、张三");
        long recentCounted = ((Number) JsonPath.read(json, "$.data.counts.recent")).longValue();
        assertEquals(recentCounted, total(myToken, "tab", "recent"), "「最近」的人数与页签里的一致");
        assertEquals(false, JsonPath.read(json, "$.data.showUsername"), "我没有人员查看权限");
        assertEquals(true, JsonPath.read(getJson(canSeeToken, "/api/common/picker/context"), "$.data.showUsername"));

        assertEquals(company, ((Number) JsonPath.read(json, "$.data.deptTree[0].id")).longValue(), "根是公司");
        assertEquals(region, ((Number) JsonPath.read(json, "$.data.deptTree[0].children[0].id")).longValue());
        String officeNode = "$.data.deptTree[0].children[0].children[0]";
        assertEquals(office, ((Number) JsonPath.read(json, officeNode + ".id")).longValue());
        assertEquals(List.of(deptB, deptA), longs(JsonPath.read(json, officeNode + ".children[*].id")),
                "同级按部门排序号排");
        assertEquals(List.of(deptChild), longs(JsonPath.read(json, "$.data.deptTree..[?(@.id == " + deptA + ")].children[*].id")));
        Set<Long> inTree = new TreeSet<>(longs(JsonPath.read(json, "$.data.deptTree..id")));
        Set<Long> expectedDepts = new TreeSet<>(List.of(company, region, office, deptA, deptB, deptChild));
        assertEquals(expectedDepts, inTree, "启用的部门都在；已停用的、别的集团的不在");
        Set<String> keys = JsonPath.read(json, "$.data.deptTree[0].keys()");
        assertTrue(keys.containsAll(List.of("id", "parentId", "name")), "节点有编号、上级、名称");
        assertEquals(new TreeSet<>(List.of("id", "parentId", "name", "children")), new TreeSet<>(keys),
                "节点只带编号、上级、名称、下级——不带负责人等别的东西");
    }

    // ------------------------------------------------------------------ 回显

    /** 【口径 5】回显不退化：已停用、已删除的人也给姓名，标成不可再选；不出本集团 */
    @Test
    void echoReturnsUnselectablePeopleWithinTheGroupOnly() throws Exception {
        String idsParam = lisi + "," + disabledUser + "," + deletedUser + "," + serviceUser + "," + otherGroupUser + ",999999999";
        String json = list(myToken, "ids", idsParam);
        assertEquals(List.of(lisi, disabledUser, deletedUser, serviceUser), orderedIds(myToken, "ids", idsParam),
                "按传进来的顺序回显；别的集团的、不存在的编号不回显");
        assertEquals(true, JsonPath.read(json, "$.data.records[0].selectable"), "在用的李四可以再选");
        assertEquals(false, JsonPath.read(json, "$.data.records[1].selectable"), "已停用的不能再选");
        assertEquals(false, JsonPath.read(json, "$.data.records[2].selectable"), "已删除的不能再选");
        assertEquals(false, JsonPath.read(json, "$.data.records[3].selectable"), "服务账号不能再选");
        for (int i = 0; i < 4; i++) {
            Object name = JsonPath.read(json, "$.data.records[" + i + "].realName");
            assertFalse(String.valueOf(name).isBlank(), "第 " + i + " 条回显应有姓名");
        }
        assertTrue(((List<?>) JsonPath.read(json, "$.data.records[*].username")).isEmpty(), "回显也不给账号");

        assertFalse((Boolean) JsonPath.read(list(myToken, "ids", String.valueOf(me)), "$.data.records[0].selectable"),
                "默认不含本人：回显里的我不可再选");
        assertTrue((Boolean) JsonPath.read(list(myToken, "ids", String.valueOf(me), "includeSelf", "true"),
                "$.data.records[0].selectable"), "含本人的入口：我可以被选");
    }

    // ------------------------------------------------------------------ 最近

    /** 【口径 3】「最近」只记候选集里的人；每人留 10 个；重新选排到最前 */
    @Test
    void recentKeepsTheLatestTenPicksOfSelectablePeople() throws Exception {
        // 自己清前提：别的用例可能已经替这个人记过「最近」
        ENV.admin().update("DELETE FROM sys_user_pick_recent WHERE user_id = ?", recentUser);
        assertEquals(0L, total(recentUserToken, "tab", "recent"));

        // 服务账号、本人（这里本人是「最近测试」）不在候选集里，不会记
        assertTrue(recordRecent(recentUserToken, wangwu, zhangsan, serviceUser, lisi, recentUser), "记下了 3 个人");
        assertEquals(List.of(lisi, zhangsan, wangwu), orderedIds(recentUserToken, "tab", "recent"),
                "服务账号、本人不在候选集里，没记；最近记下的排最前");
        assertEquals(3L, total(recentUserToken, "tab", "recent"));

        Long[] twelve = extras.toArray(new Long[0]);
        assertTrue(recordRecent(recentUserToken, twelve));
        assertEquals(10L, total(recentUserToken, "tab", "recent"), "每人只留 10 个");
        Set<Long> expectedAfterTrim = new TreeSet<>();
        for (int i = 3; i <= 12; i++) {
            expectedAfterTrim.add(extras.get(i - 1));
        }
        assertEquals(expectedAfterTrim, ids(recentUserToken, "tab", "recent"), "最早记的 3 个和最旧的 2 个被挤掉");
        List<Long> ordered = orderedIds(recentUserToken, "tab", "recent");
        assertEquals(extras.get(11), ordered.get(0), "同一次确认里，后记的排前面");

        assertTrue(recordRecent(recentUserToken, zhangsan));
        ordered = orderedIds(recentUserToken, "tab", "recent");
        assertEquals(zhangsan, ordered.get(0), "重新选过的人排到最前");
        assertEquals(10L, total(recentUserToken, "tab", "recent"));
        Set<Long> expectedAfterRepick = new TreeSet<>();
        for (int i = 4; i <= 12; i++) {
            expectedAfterRepick.add(extras.get(i - 1));
        }
        expectedAfterRepick.add(zhangsan);
        assertEquals(expectedAfterRepick, new TreeSet<>(ordered));

        assertFalse(recordRecent(recentUserToken), "什么都没选：不记");
        assertFalse(recordRecent(recentUserToken, serviceUser, recentUser), "只有不能选的人（服务账号、本人）：不记");
        assertEquals(expectedAfterRepick, ids(recentUserToken, "tab", "recent"), "两次空操作没改动「最近」");

        // 「最近」只属于本人：别人看不到我记的
        assertEquals(Set.of(), intersect(ids(myToken, "tab", "recent"), expectedAfterRepick.stream()
                .filter(id -> id.equals(zhangsan) || id.equals(wangwu)).toList()));
    }

    /** 记「最近」是偏好记录、不是业务操作：不进操作日志（转移客户、分享这些真正的操作由各自的接口记） */
    @Test
    void recordingRecentPicksDoesNotWriteAnOperationLog() throws Exception {
        long before = operationLogCount(recentUser);

        assertTrue(recordRecent(recentUserToken, wangwu, zhangsan), "记下了 2 个人");

        assertEquals(before, operationLogCount(recentUser), "记「最近」不写操作日志");
    }

    private long operationLogCount(long userId) {
        return ENV.admin().queryForObject("SELECT COUNT(*) FROM sys_log WHERE user_id = ?", Long.class, userId);
    }

    // ------------------------------------------------------------------ 参数与登录

    @Test
    void endpointsNeedLogin() throws Exception {
        mockMvc.perform(get("/api/common/picker/users")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/common/picker/context")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/common/picker/recent").contentType(MediaType.APPLICATION_JSON).content("{\"userIds\":[1]}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void oddParametersNeverTurnIntoErrors() throws Exception {
        mockMvc.perform(get("/api/common/picker/users").param("tab", "bogus")
                        .header("Authorization", "Bearer " + myToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("tab 只能是 all / recent / dept / sub / org"));

        assertEquals(Set.of(), ids(myToken, "ids", "abc,1x,,"), "不是编号的令牌丢掉");
        String json = getJson(myToken, "/api/common/picker/users", params("size", "5000"));
        assertEquals(200, ((Number) JsonPath.read(json, "$.data.size")).intValue(), "一页最多 200");
        assertEquals(expectedCandidatesForMe(), ids(myToken, "keyword", "   "), "空白关键字 = 不筛");
        assertEquals(List.of(zhaoliu), orderedIds(myToken, "current", "0", "size", "0"),
                "页码、页长不合法时按 1 处理：第 1 页、每页 1 条");
        assertEquals(List.of(zhaoliu), orderedIds(myToken, "current", "-7", "size", "-1"),
                "负数的页码、页长同样按 1 处理");
        assertEquals(Set.of(), ids(myToken, "current", "2", "size", "200"), "第 2 页：一共不到一页，是空的");
    }

    // ------------------------------------------------------------------ 旧接口与迁移

    /** 旧的下拉接口留给旧版小程序，但同样不列服务账号 */
    @Test
    void legacySimpleUserListLeavesServiceAccountsOut() throws Exception {
        Set<Long> got = longSet(getJson(customerViewerToken, "/api/customer/users/simple"), "$.data[*].id");
        assertTrue(got.contains(zhangsan));
        assertFalse(got.contains(serviceUser), "BUG-20261207-006：服务账号不该出现在旧下拉里");
        assertFalse(got.contains(disabledUser));
    }

    /** 这支迁移再跑一遍（换个版本号）：什么都不改，也不报错 */
    @Test
    void migrationCanBeRunAgainWithoutChangingAnything() {
        String fakeVersion = "9999.99.99.2";
        Path migration = ENV.mainResources().resolve(
                "db/migration/V2026.12.08.2__user_account_kind_and_picker_recent.sql");
        assertTrue(java.nio.file.Files.isRegularFile(migration), "找不到迁移：" + migration);

        Integer serviceBefore = ENV.admin().queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE account_kind = 'service'", Integer.class);
        Integer recentBefore = ENV.admin().queryForObject("SELECT COUNT(*) FROM sys_user_pick_recent", Integer.class);

        String output = EmptyDbReplayer.rerunAlone(ENV, migration, fakeVersion);

        assertEquals(1, ENV.admin().queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE version = ? AND success = 1", Integer.class, fakeVersion),
                () -> "重跑应成功并记下历史。迁移工具的输出：\n" + output);
        assertEquals(serviceBefore, ENV.admin().queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE account_kind = 'service'", Integer.class), "服务账号标记没被改动");
        assertEquals(recentBefore, ENV.admin().queryForObject("SELECT COUNT(*) FROM sys_user_pick_recent", Integer.class),
                "「最近」没被改动");
        assertEquals("service", ENV.admin().queryForObject(
                "SELECT account_kind FROM sys_user WHERE id = ?", String.class, serviceUser), "夹具的服务账号标记还在");
        ENV.admin().update("DELETE FROM flyway_schema_history WHERE version = ?", fakeVersion);
    }

    // ------------------------------------------------------------------ 期望值与辅助

    /** 我（在部门甲）能选的人：部门甲里除我、服务账号、停用、删除之外的 4 个，加部门乙的 15 个，加下面的组里 2 个 */
    private Set<Long> expectedCandidatesForMe() {
        Set<Long> expected = new TreeSet<>();
        expected.add(lisi);
        expected.add(zhangsan);
        expected.add(wangwu);
        expected.add(canSee);
        expected.add(zhaoliu);
        expected.add(customerViewer);
        expected.add(recentUser);
        expected.addAll(extras);
        expected.add(shanliqing);
        expected.add(lvbu);
        return expected;
    }

    private String list(String token, String... pairs) throws Exception {
        return getJson(token, "/api/common/picker/users", params(pairs));
    }

    private Set<Long> ids(String token, String... pairs) throws Exception {
        return longSet(list(token, pairs), "$.data.records[*].id");
    }

    private List<Long> orderedIds(String token, String... pairs) throws Exception {
        return longs(JsonPath.read(list(token, pairs), "$.data.records[*].id"));
    }

    private long total(String token, String... pairs) throws Exception {
        return ((Number) JsonPath.read(list(token, pairs), "$.data.total")).longValue();
    }

    /** 点「确定」：POST /api/common/picker/recent，返回有没有记下人 */
    private boolean recordRecent(String token, Long... picked) throws Exception {
        String body = JsonPath.parse(Map.of("userIds", Arrays.asList(picked))).jsonString();
        MvcResult result = mockMvc.perform(post("/api/common/picker/recent")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        return Boolean.TRUE.equals(JsonPath.read(result.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.data"));
    }

    private static List<Long> longs(List<?> values) {
        List<Long> out = new ArrayList<>();
        for (Object value : values) {
            out.add(((Number) value).longValue());
        }
        return out;
    }

    private static Set<Long> intersect(Collection<Long> a, Collection<Long> b) {
        Set<Long> out = new LinkedHashSet<>(a);
        out.retainAll(b);
        return out;
    }
}
