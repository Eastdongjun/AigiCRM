package com.aigicrm.it;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 【优化执行计划 S3-1 · PersonPicker 接入的前置】旧的选人下拉和统一选人接口，在同一个库上对照候选集。
 *
 * <p>执行计划要求「每处先确认 PersonPicker 候选集 ≥ 旧下拉候选集」。旧下拉有两个数据源：业务选人 7 处走
 * {@code /customer/users/simple}，管理页 7 处走人员管理列表 {@code /system/users}。这里钉三件事：</p>
 * <ul>
 *   <li>旧的业务选人下拉和统一接口「全部 + 含本人」给出同一批人——业务选人 7 处接进来只差「含不含本人」一个参数；</li>
 *   <li>人员管理列表里的在用账号（去掉服务账号）统一接口全都有；停用的、服务账号统一接口不再给；</li>
 *   <li>没有客户查看、人员查看权限的人调不了旧下拉，统一接口登录即可，三个人拿到的候选集一模一样。</li>
 * </ul>
 *
 * <p>夹具里的姓名是编的，不对应任何真实的人。</p>
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PersonPickerLegacyEquivalenceIT extends AbstractRealDbIT {

    private static final int TYPE_COMPANY = 1;
    private static final int TYPE_REGION = 2;
    private static final int TYPE_OFFICE = 3;
    private static final int TYPE_DEPT = 4;

    private ItFixtures fx;
    private long coworker;
    private long disabledUser;
    private long serviceUser;
    private long otherGroupUser;
    private long me;
    private long customerViewer;
    private long peopleViewer;

    private String myToken;
    private String customerViewerToken;
    private String peopleViewerToken;

    @BeforeAll
    void seed() throws Exception {
        fx = newFixtures();
        fx.ensureMainGroup();
        long company = fx.dept("对照用公司", 0, TYPE_COMPANY);
        long region = fx.dept("对照用大区", company, TYPE_REGION);
        long office = fx.dept("对照用办事处", region, TYPE_OFFICE);
        long dept = fx.dept("对照用部门", office, TYPE_DEPT);
        long otherGroup = fx.group("对照用第二集团");
        long otherDept = fx.dept("对照用别的集团的部门", 0, TYPE_DEPT, otherGroup);

        coworker = fx.userNamed("同事", dept, null, null);
        disabledUser = fx.userNamed("已停用", dept, null, null);
        fx.disableUser(disabledUser);
        serviceUser = fx.userNamed("探针", dept, null, null);
        fx.markServiceAccount(serviceUser);
        otherGroupUser = fx.userNamed("外人", otherDept, null, null);
        me = fx.user("对照用普通人", dept, null, null);

        ItFixtures.Role customerRole = fx.role("能看客户", "self");
        fx.grantPermission(customerRole, "customer:view");
        customerViewer = fx.user("对照用能看客户的人", dept, null, null);
        fx.grantRole(customerViewer, customerRole);

        ItFixtures.Role peopleRole = fx.role("能看人员", "all");
        fx.grantPermission(peopleRole, "system:user:view");
        peopleViewer = fx.user("对照用能看人员的人", dept, null, null);
        fx.grantRole(peopleViewer, peopleRole);

        myToken = login(fx, fx.usernameOf(me));
        customerViewerToken = login(fx, fx.usernameOf(customerViewer));
        peopleViewerToken = login(fx, fx.usernameOf(peopleViewer));
    }

    @AfterAll
    void clean() {
        fx.cleanup();
    }

    /** 旧的业务选人下拉（7 处在用）和统一接口「全部 + 含本人」是同一批人；默认只少本人一个 */
    @Test
    void legacySimpleListAndUnifiedListGiveTheSamePeople() throws Exception {
        Set<Long> legacy = longSet(getJson(customerViewerToken, "/api/customer/users/simple"), "$.data[*].id");
        Set<Long> all = unified(customerViewerToken, true);

        assertEquals(legacy, all);
        assertTrue(legacy.containsAll(List.of(coworker, customerViewer, peopleViewer, me)), "两个接口都含本人和同集团的在用成员");
        assertFalse(legacy.contains(disabledUser), "停用的不列");
        assertFalse(legacy.contains(serviceUser), "服务账号不列");
        assertFalse(legacy.contains(otherGroupUser), "别的集团的不列");

        Set<Long> withoutMe = new TreeSet<>(all);
        withoutMe.remove(customerViewer);
        assertEquals(withoutMe, unified(customerViewerToken, false), "不带「含本人」时只少本人一个");
    }

    /** 管理页的旧下拉取自人员管理列表：不过滤状态、服务账号也列。统一接口 ⊇ 其中的在用账号（去掉服务账号） */
    @Test
    void unifiedListCoversActiveAccountsOfTheLegacyUserList() throws Exception {
        String json = getJson(peopleViewerToken, "/api/system/users", params("current", "1", "size", "500"));
        List<Map<String, Object>> rows = JsonPath.read(json, "$.data.records[*]");
        Set<Long> legacy = new TreeSet<>();
        Set<Long> legacyActive = new TreeSet<>();
        for (Map<String, Object> row : rows) {
            long id = ((Number) row.get("id")).longValue();
            legacy.add(id);
            if (((Number) row.get("status")).intValue() == 1) legacyActive.add(id);
        }

        assertTrue(legacy.contains(disabledUser), "人员管理列表照常列停用账号");
        assertTrue(legacy.contains(serviceUser), "人员管理列表照常列服务账号（要能管理它）");
        legacyActive.remove(serviceUser);

        Set<Long> all = unified(peopleViewerToken, true);
        List<Long> missing = new ArrayList<>(legacyActive);
        missing.removeAll(all);
        assertTrue(missing.isEmpty(), "统一接口少了人员管理列表里的在用账号：" + missing);
        assertFalse(all.contains(disabledUser), "停用的不能选");
        assertFalse(all.contains(serviceUser), "服务账号不能选");
    }

    /** 旧下拉各要一种权限（没有的人候选是空的）；统一接口登录即可，三个人拿到的候选集一模一样 */
    @Test
    void legacyListsNeedPermissionsButTheUnifiedListOnlyNeedsLogin() throws Exception {
        mockMvc.perform(get("/api/customer/users/simple").header("Authorization", "Bearer " + myToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/system/users").param("current", "1").param("size", "200")
                        .header("Authorization", "Bearer " + myToken))
                .andExpect(status().isForbidden());

        Set<Long> mine = unified(myToken, true);
        assertTrue(mine.containsAll(List.of(coworker, customerViewer, peopleViewer, me)));
        assertEquals(mine, unified(customerViewerToken, true));
        assertEquals(mine, unified(peopleViewerToken, true));
    }

    /** 统一接口「全部」页签取全（一页最多 200，夹具远不到）；含不含本人由参数定 */
    private Set<Long> unified(String token, boolean includeSelf) throws Exception {
        return longSet(getJson(token, "/api/common/picker/users",
                params("tab", "all", "size", "200", "includeSelf", String.valueOf(includeSelf))), "$.data.records[*].id");
    }
}
