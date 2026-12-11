package com.aigicrm.it;

import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.system.controller.SysGroupController;
import com.aigicrm.module.system.dto.SysGroupRequest;
import com.aigicrm.module.system.entity.SysGroup;
import com.aigicrm.module.system.service.SysGroupService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 完整环境的钉】集团控制器在真应用上端到端打一遍（2026-12-11）。
 * 底座和四类断言的说明见 {@link AbstractControllerFullEnvIT}。
 *
 * <p>集团控制器是一个读接口加三个写接口，是三个样板里唯一能把「写」这一类钉全的：</p>
 * <ul>
 *   <li>登记：四个接口的 HTTP 方法、路径、处理方法的名字；</li>
 *   <li>读：有权限码的人拿到的列表 = 服务给的同一个人的列表，而且只有这个人所在集团里的集团；</li>
 *   <li>写：管理员改集团 → 库里那一行逐列相同、操作日志多一行（模块 / 动作 / 详情）；管理员删集团 → 停用、操作日志多一行；
 *       写接口失败（这里是「单集团部署仅允许一个集团」）也进操作日志；有权限码但不是管理员 → 403；
 *       改编码、改不存在的集团 → 各自的业务码；配了「禁止这个动作」规则的管理员 → 三个写接口都被动作守卫拦下
 *       （动作不执行、不进操作日志；响应现在是什么样见底座的 {@code assertDeniedByGuard}）、读接口不受影响；
 *       没有权限码的人四个接口都 403；</li>
 *   <li>字段规则：配了「隐藏说明」的人拿到的列表里没有说明这一栏。</li>
 * </ul>
 *
 * <p><b>夹具集团为什么这么建</b>：删除是停用，「不能删除唯一集团」的守卫看的是启用集团的总数——夹具集团启用着，
 * 守卫就不拦了。所以这里每条写请求只指向本次建的夹具集团，发请求之前核对它的编码带夹具标记；
 * 要走「删除成功」的那条用例另建一个管理员，把他放在被删的那个集团下面（不在那个集团里的人删它会被拒）。</p>
 *
 * <p>账号：都挂在夹具集团下的一个部门里。管理员两个（一个另绑了动作守卫规则），有权限码但不是管理员的一个，
 * 只能看的一个，没有权限码的一个，绑了字段规则的一个。</p>
 */
class SysGroupControllerFullEnvIT extends AbstractControllerFullEnvIT {

    private static final String BASE = "/api/system/groups";
    private static final String VIEW = "system:group:view";
    private static final String ADD = "system:group:add";
    private static final String EDIT = "system:group:edit";
    private static final String DELETE = "system:group:delete";
    /** 动作守卫认的实体名：控制器类名去掉 Controller、首字母小写 */
    private static final String GUARD_ENTITY = "sysGroup";
    /** 被隐藏的字段 */
    private static final String HIDDEN = "description";
    /** 库里不会有这个编号的集团 */
    private static final long MISSING_ID = 987_654_321L;

    /** 账号所在的夹具集团和它下面的部门 */
    private long home;
    private long homeDept;
    private long admin;
    private long notAdmin;
    private long viewer;
    private long outsider;
    private long denied;
    private long ruleBound;

    @BeforeAll
    void seed() {
        home = fixtureGroup("账号所在集团");
        homeDept = fx.dept("账号所在部门", 0, OrgScopeResolver.TYPE_COMPANY, home);
        admin = adminIn(homeDept, "集团管理员", VIEW, ADD, EDIT, DELETE);
        notAdmin = userIn(homeDept, "集团有码非管理员", VIEW, ADD, EDIT, DELETE);
        viewer = userIn(homeDept, "集团查看", VIEW);
        outsider = userIn(homeDept, "集团无权限");
        denied = adminIn(homeDept, "集团守卫管理员", VIEW, ADD, EDIT, DELETE);
        denyActions(denied, "集团守卫管理员", GUARD_ENTITY, "create", "edit", "delete");
        ruleBound = userIn(homeDept, "集团隐藏说明", VIEW);
        bindRule(ruleBound, "集团隐藏说明", "field_visible", "customer", "{\"hidden\":[\"" + HIDDEN + "\"]}");
    }

    // ==================== 登记 ====================

    @Test
    void registeredEndpoints_areExactlyTheRecordedOnes() {
        assertEndpoints(SysGroupController.class,
                "DELETE /api/system/groups/{id}=delete",
                "GET /api/system/groups=list",
                "POST /api/system/groups=create",
                "PUT /api/system/groups/{id}=update");
    }

    // ==================== 读 ====================

    @Test
    void theListSentOut_equalsWhatTheServiceGivesTheSameUser_andHoldsOnlyTheUsersOwnGroups() throws Exception {
        Reply reply = call(viewer, get(BASE));

        assertDataEqualsService(viewer, reply, this::list, "有权限码的人调集团列表");
        assertEquals(List.of(home), ids(reply.json().path("data")), "列表只列这个人所在集团里的集团（夹具集团）");
    }

    @Test
    void theListSentToAnAdmin_equalsWhatTheServiceGivesTheSameAdmin() throws Exception {
        Reply reply = call(admin, get(BASE));

        assertDataEqualsService(admin, reply, this::list, "管理员调集团列表");
    }

    @Test
    void aUserWithAHiddenFieldRule_getsTheListWithoutThatField() throws Exception {
        assertFilteredLikeService(ruleBound, call(ruleBound, get(BASE)), HIDDEN, this::list, "配了隐藏「" + HIDDEN + "」的人调集团列表");
    }

    // ==================== 写：新建 ====================

    @Test
    void creatingAGroup_asAdmin_isRefusedBecauseOnlyOneGroupIsAllowed_andTheRefusalIsLogged() throws Exception {
        long groups = groupCount();
        long logs = logCount(admin);

        Reply reply = call(admin, post(BASE).contentType(MediaType.APPLICATION_JSON)
                .content(jsonBody(request("新集团", "it-" + fx.tag() + "-new"))));

        assertBusinessError(reply, 400, 400, "SINGLE_GROUP_ONLY", "单集团部署仅允许一个集团", "管理员新建集团");
        assertEquals(groups, groupCount(), "被拒了，库里不应多出集团");
        assertEquals(logs + 1, logCount(admin), "写接口失败了也进操作日志");
        assertLatestLog(admin, "系统", "创建", "失败 BusinessException: 单集团部署仅允许一个集团", "管理员新建集团");
    }

    @Test
    void creatingAGroup_withThePermissionCodeButNotAsAdmin_isRefused() throws Exception {
        Reply reply = call(notAdmin, post(BASE).contentType(MediaType.APPLICATION_JSON)
                .content(jsonBody(request("新集团", "it-" + fx.tag() + "-new"))));

        assertBusinessError(reply, 403, 403, "ADMIN_ONLY", "仅系统管理员可管理集团", "有权限码但不是管理员的人新建集团");
    }

    @Test
    void creatingAGroupWithoutAName_isABadRequest() throws Exception {
        Reply reply = call(admin, post(BASE).contentType(MediaType.APPLICATION_JSON)
                .content("{\"groupCode\":\"" + "it-" + fx.tag() + "-new" + "\"}"));

        assertBusinessError(reply, 400, 400, null, "集团名称不能为空", "不带名称新建集团");
    }

    // ==================== 写：编辑 ====================

    @Test
    void updatingAGroup_asAdmin_landsInTheRow_andIsLogged() throws Exception {
        long target = fixtureGroup("被改的集团");
        SysGroupRequest body = new SysGroupRequest();
        body.setGroupName("IT夹具-" + fx.tag() + "-改名");
        body.setDescription("IT夹具-" + fx.tag() + "-改过的说明");
        body.setSortOrder(7);
        long logs = logCount(admin);

        Reply reply = call(admin, put(BASE + "/" + target).contentType(MediaType.APPLICATION_JSON).content(jsonBody(body)));

        assertOk(reply, "管理员改集团");
        assertRowMatches(SysGroup.class, target, sameFields(body), "管理员改集团");
        assertEquals(logs + 1, logCount(admin), "写成功进操作日志");
        assertLatestLog(admin, "系统", "编辑", "ID:" + target, "管理员改集团");
    }

    @Test
    void updatingAGroup_withAnotherCode_isRefused() throws Exception {
        long target = fixtureGroup("被改编码的集团");

        Reply reply = call(admin, put(BASE + "/" + target).contentType(MediaType.APPLICATION_JSON)
                .content(jsonBody(request("IT夹具-" + fx.tag() + "-改名", "it-" + fx.tag() + "-another"))));

        assertBusinessError(reply, 400, 400, null, "集团编码创建后不可修改", "改集团的编码");
    }

    @Test
    void updatingAMissingGroup_isNotFound() throws Exception {
        Reply reply = call(admin, put(BASE + "/" + MISSING_ID).contentType(MediaType.APPLICATION_JSON)
                .content(jsonBody(request("IT夹具-" + fx.tag() + "-改名", "it-" + fx.tag() + "-missing"))));

        assertBusinessError(reply, 404, 404, null, "集团不存在", "改一个不存在的集团");
    }

    @Test
    void updatingAGroup_withThePermissionCodeButNotAsAdmin_isRefused() throws Exception {
        long target = fixtureGroup("非管理员要改的集团");

        Reply reply = call(notAdmin, put(BASE + "/" + target).contentType(MediaType.APPLICATION_JSON)
                .content(jsonBody(request("IT夹具-" + fx.tag() + "-改名", null))));

        assertBusinessError(reply, 403, 403, "ADMIN_ONLY", "仅系统管理员可管理集团", "有权限码但不是管理员的人改集团");
    }

    // ==================== 写：删除 ====================

    @Test
    void deletingAGroup_asAnAdminOfThatGroup_disablesIt_andIsLogged() throws Exception {
        long target = fixtureGroup("被删的集团");
        long dept = fx.dept("被删集团的部门", 0, OrgScopeResolver.TYPE_COMPANY, target);
        long owner = adminIn(dept, "被删集团的管理员", VIEW, ADD, EDIT, DELETE);
        long logs = logCount(owner);

        Reply reply = call(owner, delete(BASE + "/" + target));

        assertOk(reply, "管理员删集团");
        assertEquals(0, statusOf(target), "删除是停用：库里这一行的状态应为 0");
        assertEquals(logs + 1, logCount(owner), "写成功进操作日志");
        assertLatestLog(owner, "系统", "删除", "ID:" + target, "管理员删集团");
    }

    @Test
    void deletingAGroupOutsideTheUsersOwnGroups_isRefused() throws Exception {
        long target = fixtureGroup("别的集团的集团");

        Reply reply = call(admin, delete(BASE + "/" + target));

        assertBusinessError(reply, 403, 403, "PERM_DENIED", "无权操作其他集团", "删一个不在自己所在集团里的集团");
        assertEquals(1, statusOf(target), "被拒了，这一行不应被改动");
    }

    // ==================== 拒绝 ====================

    @Test
    void anAdminWithDenyRules_isStoppedByTheActionGuardOnAllThreeWrites_butCanStillRead() throws Exception {
        long target = fixtureGroup("守卫用例的集团");
        long groups = groupCount();
        long logs = logCount(denied);
        String body = jsonBody(request("IT夹具-" + fx.tag() + "-守卫", "it-" + fx.tag() + "-guard"));

        assertDeniedByGuard(call(denied, post(BASE).contentType(MediaType.APPLICATION_JSON).content(body)), "create",
                "配了禁止新建的管理员新建集团");
        assertDeniedByGuard(call(denied, put(BASE + "/" + target).contentType(MediaType.APPLICATION_JSON).content(body)), "edit",
                "配了禁止编辑的管理员改集团");
        assertDeniedByGuard(call(denied, delete(BASE + "/" + target)), "delete", "配了禁止删除的管理员删集团");

        assertEquals(groups, groupCount(), "被守卫拦下的那次新建没有执行");
        assertEquals(logs, logCount(denied), "被守卫拦下的三次调用没有进操作日志");
        assertEquals(1, statusOf(target), "被守卫拦下的那次删除没有执行");
        assertOk(call(denied, get(BASE)), "配了守卫规则的管理员调集团列表（读接口不受守卫影响）");
    }

    @Test
    void aUserWithoutThePermissionCode_isDeniedOnAllFourEndpoints() throws Exception {
        long target = fixtureGroup("无权限用例的集团");
        String body = jsonBody(request("IT夹具-" + fx.tag() + "-无权限", "it-" + fx.tag() + "-noperm"));

        assertDeniedByPermission(call(outsider, get(BASE)), "没有权限码的人调集团列表");
        assertDeniedByPermission(call(outsider, post(BASE).contentType(MediaType.APPLICATION_JSON).content(body)),
                "没有权限码的人新建集团");
        assertDeniedByPermission(call(outsider, put(BASE + "/" + target).contentType(MediaType.APPLICATION_JSON).content(body)),
                "没有权限码的人改集团");
        assertDeniedByPermission(call(outsider, delete(BASE + "/" + target)), "没有权限码的人删集团");
        assertEquals(1, statusOf(target), "没有权限码的人删不掉这一行");
    }

    // ==================== 夹具与取数 ====================

    /** 一个启用的夹具集团，说明一栏填上值（字段规则的用例要比得出「被隐藏」）。编码带夹具标记，核对过了才返回编号：
     *  夹具集团启用着，库里就有两个启用的集团，「不能删除唯一集团」的守卫不再拦——写请求指向谁只能靠这里核对 */
    private long fixtureGroup(String name) {
        long id = fx.group(name);
        String code = appJdbc.queryForObject("SELECT group_code FROM sys_group WHERE id = ?", String.class, id);
        assertTrue(code.startsWith("it-" + fx.tag() + "-"), "编号 " + id + " 的集团编码不是本次夹具的，不能拿它发写请求");
        appJdbc.update("UPDATE sys_group SET description = ?, sort_order = 5 WHERE id = ?",
                "IT夹具-" + fx.tag() + "-" + name, id);
        return id;
    }

    /** 新建、编辑接口的请求体：groupCode 为 null 时不带这一栏 */
    private static SysGroupRequest request(String groupName, String groupCode) {
        SysGroupRequest request = new SysGroupRequest();
        request.setGroupName(groupName);
        request.setGroupCode(groupCode);
        return request;
    }

    /** 请求体里填了的三个字段，按实体再摆一份（期望值自己写，不经门面的转换） */
    private static SysGroup sameFields(SysGroupRequest body) {
        SysGroup expected = new SysGroup();
        expected.setGroupName(body.getGroupName());
        expected.setDescription(body.getDescription());
        expected.setSortOrder(body.getSortOrder());
        return expected;
    }

    private List<SysGroup> list() {
        return applicationContext.getBean(SysGroupService.class).list();
    }

    private long groupCount() {
        return appJdbc.queryForObject("SELECT COUNT(*) FROM sys_group", Long.class);
    }

    private int statusOf(long groupId) {
        return appJdbc.queryForObject("SELECT status FROM sys_group WHERE id = ?", Integer.class, groupId);
    }

    private static List<Long> ids(JsonNode groups) {
        List<Long> ids = new ArrayList<>();
        groups.forEach(group -> ids.add(group.path("id").asLong()));
        return ids;
    }
}
