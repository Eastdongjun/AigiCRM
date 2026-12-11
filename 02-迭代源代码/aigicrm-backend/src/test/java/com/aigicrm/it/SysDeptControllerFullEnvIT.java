package com.aigicrm.it;

import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.system.controller.SysDeptController;
import com.aigicrm.module.system.entity.SysDept;
import com.aigicrm.module.system.service.SysDeptService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 完整环境的钉】部门控制器在真应用上端到端打一遍（2026-12-11）。
 * 底座和几类断言的说明见 {@link AbstractControllerFullEnvIT}。
 *
 * <p>八个接口：读树、读列表（这两个只要登录）、新建、编辑、删除，以及挂在部门上的组织管理员（读 / 任命 / 移除）。
 * 钉的是登记；树和列表 = 服务给的，树上带着负责人姓名、新部门挂在它的上级下面；
 * 新建 / 编辑：名称留空 → 400、库里不写；成功时库里那一行逐列相同、操作日志多一行；
 * 只有新增权限码的人能新建、不能编辑删除；删除：下面还有子部门 / 还有人的时候拒绝，干净的时候才删；
 * 组织管理员：不是管理员任命不了，有权限的能任命、能列出来、能移除；
 * 没有权限码 → 403（读树和列表除外）；配了守卫规则 → 五个写接口都被拦；字段规则把部门编码那一栏去掉。</p>
 *
 * <p>夹具：部门都是经接口建的（收尾时删），组织管理员那一行也登记收尾时删。</p>
 */
class SysDeptControllerFullEnvIT extends AbstractControllerFullEnvIT {

    private static final String COLLECTION = "/api/system/depts";
    private static final String VIEW = "system:dept:view";
    private static final String EDIT = "system:dept:edit";
    private static final String TABLE = "sys_dept";
    private static final String ORG_ADMINS = "sys_org_admin";
    /** 动作守卫认的实体名：控制器类名去掉 Controller、首字母小写 */
    private static final String GUARD_ENTITY = "sysDept";
    /** 被隐藏的字段 */
    private static final String HIDDEN = "deptCode";

    private long editor;
    private long adder;
    private long viewer;
    private long outsider;
    private long admin;
    private long denied;
    private long ruleBound;
    /** 一个现成的上级部门 */
    private long parent;

    @BeforeAll
    void seed() {
        editor = userWith("部门-编辑", VIEW, EDIT, "system:dept:delete");
        adder = userWith("部门-只新增", "system:dept:add");
        viewer = userWith("部门-查看", VIEW);
        outsider = userWith("部门-无权限");
        admin = adminIn(company, "部门-管理员", VIEW, EDIT, "system:org:admin");
        denied = userWith("部门-守卫", VIEW, EDIT, "system:dept:delete");
        denyActions(denied, "部门-守卫", GUARD_ENTITY, "create", "edit", "delete");
        ruleBound = userWith("部门-隐藏编码", VIEW);
        bindRule(ruleBound, "部门-隐藏编码", "field_visible", "customer", "{\"hidden\":[\"" + HIDDEN + "\"]}");
        parent = fx.dept("上级", company, OrgScopeResolver.TYPE_DEPT);
    }

    // ==================== 登记 ====================

    @Test
    void registeredEndpoints_areExactlyTheRecordedOnes() {
        assertEndpoints(SysDeptController.class,
                "DELETE /api/system/depts/{deptId}/admins/{id}=removeAdmin",
                "DELETE /api/system/depts/{id}=delete",
                "GET /api/system/depts=list",
                "GET /api/system/depts/{deptId}/admins=getAdmins",
                "GET /api/system/depts/tree=tree",
                "POST /api/system/depts=create",
                "POST /api/system/depts/{deptId}/admins=addAdmin",
                "PUT /api/system/depts/{id}=update");
    }

    // ==================== 读 ====================

    @Test
    void theTreeSentOut_equalsWhatTheServiceGivesTheSameUser_andHangsTheCreatedDeptUnderItsParent() throws Exception {
        long ownParent = create(editor, "这条用例自己的上级", company, null);
        long child = create(editor, "树上的", ownParent, null);

        // 用管理员来读：只看自己的人的树上只有自己那一条部门链，看不到别的部门（数据范围过滤，见 SysDeptService.scopeFilter）
        Reply reply = call(admin, get(COLLECTION + "/tree"));

        assertDataEqualsService(admin, reply, () -> service().tree(), "管理员调部门树");
        JsonNode tree = assertOk(reply, "部门树").path("data");
        assertTrue(ids(tree).contains(company), "夹具公司应在树上");
        assertEquals(List.of(child), ids(nodeOf(tree, ownParent).path("children")), "新建的部门应挂在它的上级下面");
    }

    @Test
    void theTree_carriesTheLeadersName_theListDoesNot() throws Exception {
        long withLeader = create(editor, "有负责人的", parent, editor);

        JsonNode treeNode = nodeOf(assertOk(call(admin, get(COLLECTION + "/tree")), "部门树").path("data"), withLeader);
        JsonNode listNode = nodeOf(assertOk(call(admin, get(COLLECTION)), "部门列表").path("data"), withLeader);

        assertEquals(realNameOf(editor), treeNode.path("leaderName").asString(), "树上带负责人的姓名");
        assertTrue(listNode.path("leaderName").isNull() || listNode.path("leaderName").isMissingNode(), "列表不带负责人的姓名（既有行为）");
    }

    @Test
    void theListSentOut_equalsWhatTheServiceGivesTheSameUser() throws Exception {
        long created = create(editor, "列表里的", parent, null);

        Reply reply = call(admin, get(COLLECTION));

        assertDataEqualsService(admin, reply, () -> service().list(), "管理员调部门列表");
        assertTrue(ids(assertOk(reply, "部门列表").path("data")).contains(created), "新建的部门应在列表里");
    }

    @Test
    void theTreeAndTheList_onlyNeedALogin_andAreNarrowedToWhatTheCallerMaySee() throws Exception {
        long elsewhere = create(editor, "别处的", parent, null);

        JsonNode tree = assertOk(call(outsider, get(COLLECTION + "/tree")), "没有部门权限码的人也能读部门树").path("data");
        JsonNode list = assertOk(call(outsider, get(COLLECTION)), "没有部门权限码的人也能读部门列表").path("data");

        assertTrue(ids(tree).contains(company) && ids(list).contains(company), "自己所在的部门在");
        assertFalse(ids(tree).contains(elsewhere) || ids(list).contains(elsewhere), "只看自己的人看不到别的部门（既有行为：按数据范围过滤）");
    }

    @Test
    void aUserWithAHiddenFieldRule_getsTheListWithoutThatField() throws Exception {
        assertFilteredLikeService(ruleBound, call(ruleBound, get(COLLECTION)), HIDDEN, () -> service().list(),
                "配了隐藏「" + HIDDEN + "」的人调部门列表");
    }

    // ==================== 写 ====================

    @Test
    void create_landsEveryFieldInTheRow_defaultsTheGroupToTheCreators_andIsLogged() throws Exception {
        SysDept body = request("新建", parent, null);
        long logs = logCount(editor);

        long id = create(editor, body);

        assertRowMatches(SysDept.class, id, body, "新建部门");
        assertEquals(1L, count("SELECT group_id FROM " + TABLE + " WHERE id = ?", id), "没带集团时落到建的人所在的集团");
        assertEquals(logs + 1, logCount(editor), "新建进操作日志");
        assertLatestLog(editor, "系统", "创建", body.getDeptName(), "新建部门（详情是部门名；12-11 钉的还是空串）");
    }

    @Test
    void create_withABlankName_isRefused_andNothingIsWritten() throws Exception {
        SysDept body = request("没名字", parent, null);
        body.setDeptName("  ");
        long before = count("SELECT COUNT(*) FROM " + TABLE);

        assertBusinessError(call(editor, json(post(COLLECTION), body)), 400, 400, null, "部门名称不能为空", "名称留空的新建");

        assertEquals(before, count("SELECT COUNT(*) FROM " + TABLE), "被拒了，库里不应多出行");
    }

    @Test
    void aUserWithOnlyTheAddCode_canCreate_butCannotEditOrDelete() throws Exception {
        long target = create(adder, "只新增的人建的", parent, null);

        assertDeniedByPermission(call(adder, json(put(COLLECTION + "/" + target), request("改不动", parent, null))), "只有新增权限码的人编辑部门");
        assertDeniedByPermission(call(adder, delete(COLLECTION + "/" + target)), "只有新增权限码的人删除部门");
        assertEquals(1L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE id = ?", target), "删不掉这一行");
    }

    @Test
    void update_landsInTheRow_andIsLogged_andABlankNameIsRefused() throws Exception {
        long target = create(editor, "被改的", parent, null);
        SysDept body = new SysDept();
        body.setDeptName("IT夹具-" + fx.tag() + "-部门-改过的");
        body.setSortOrder(9);
        long logs = logCount(editor);

        assertOk(call(editor, json(put(COLLECTION + "/" + target), body)), "编辑部门");

        assertRowMatches(SysDept.class, target, body, "编辑部门");
        assertEquals(logs + 1, logCount(editor), "编辑进操作日志");
        assertLatestLog(editor, "系统", "编辑", body.getDeptName(), "编辑部门（详情是部门名，12-11 钉的还是 ID）");

        SysDept blank = new SysDept();
        blank.setDeptName("  ");
        assertBusinessError(call(editor, json(put(COLLECTION + "/" + target), blank)),
                400, 400, null, "部门名称不能为空", "名称留空的编辑");
    }

    @Test
    void delete_isRefusedWhileTheDeptStillHasChildrenOrUsers_andOtherwiseRemovesTheRow() throws Exception {
        long withChild = create(editor, "还有下级的", parent, null);
        create(editor, "下级", withChild, null);
        assertBusinessError(call(editor, delete(COLLECTION + "/" + withChild)), 400, 400, null,
                "该部门下存在子部门，请先删除或转移子部门", "删一个还有下级的部门");

        long withUser = create(editor, "还有人的", parent, null);
        userIn(withUser, "挂在部门里的人");
        assertBusinessError(call(editor, delete(COLLECTION + "/" + withUser)), 400, 400, null,
                "该部门下存在用户，请先转移用户后再删除", "删一个还有人的部门");

        long clean = create(editor, "干净的", parent, null);
        long logs = logCount(editor);
        assertOk(call(editor, delete(COLLECTION + "/" + clean)), "删除部门");
        assertEquals(0L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE id = ?", clean), "删除是真删：库里不应再有这一行");
        assertEquals(logs + 1, logCount(editor), "删除进操作日志");
        assertLatestLog(editor, "系统", "删除", "ID:" + clean, "删除部门");
    }

    @Test
    void orgAdmins_needTheRightToAppoint_andCanBeListedAndRemoved() throws Exception {
        long dept = create(admin, "有人管的", parent, null);

        assertBusinessError(call(editor, post(COLLECTION + "/" + dept + "/admins").param("userId", String.valueOf(viewer))),
                403, 403, null, "无权在该组织任命管理员", "不是组织管理员的人任命");
        assertEquals(0L, count("SELECT COUNT(*) FROM " + ORG_ADMINS + " WHERE org_id = ?", dept), "被拒了，不应多出任命");

        long logs = logCount(admin);
        assertOk(call(admin, post(COLLECTION + "/" + dept + "/admins").param("userId", String.valueOf(viewer))), "任命组织管理员");
        long row = appJdbc.queryForObject("SELECT id FROM " + ORG_ADMINS + " WHERE org_id = ? AND user_id = ?", Long.class, dept, viewer);
        fx.cleanupLater(ORG_ADMINS, row);
        assertEquals(logs + 1, logCount(admin), "任命进操作日志");
        assertLatestLog(admin, "系统", "创建", "ID:" + dept, "任命组织管理员");

        JsonNode admins = assertOk(call(editor, get(COLLECTION + "/" + dept + "/admins")), "读组织管理员").path("data");
        assertEquals(1, admins.size(), "这个部门应有且只有一个组织管理员");
        assertEquals(row, admins.get(0).path("id").asLong(), "那一行的编号");
        assertEquals(dept, admins.get(0).path("orgId").asLong(), "挂在哪个部门");
        assertEquals(viewer, admins.get(0).path("userId").asLong(), "是谁");
        assertEquals(realNameOf(viewer), admins.get(0).path("userName").asString(), "带姓名");

        assertBusinessError(call(editor, delete(COLLECTION + "/" + dept + "/admins/" + row)), 403, 403, null, "无权移除该组织的管理员",
                "不是组织管理员的人移除");
        assertOk(call(admin, delete(COLLECTION + "/" + dept + "/admins/" + row)), "移除组织管理员");
        assertEquals(0L, count("SELECT COUNT(*) FROM " + ORG_ADMINS + " WHERE id = ?", row), "移除后不应再有这一行");
        assertLatestLog(admin, "系统", "删除", "ID:" + row, "移除组织管理员");
    }

    // ==================== 拒绝 ====================

    @Test
    void aUserWithoutThePermissionCode_canOnlyRead_theSixOthersAreDenied() throws Exception {
        long target = create(editor, "无权限用例的", parent, null);

        assertDeniedByPermission(call(outsider, json(post(COLLECTION), request("无权限建不出", parent, null))), "没有权限码的人新建部门");
        assertDeniedByPermission(call(outsider, json(put(COLLECTION + "/" + target), request("无权限改不动", parent, null))), "没有权限码的人编辑部门");
        assertDeniedByPermission(call(outsider, delete(COLLECTION + "/" + target)), "没有权限码的人删除部门");
        assertDeniedByPermission(call(outsider, get(COLLECTION + "/" + target + "/admins")), "没有权限码的人读组织管理员");
        assertDeniedByPermission(call(outsider, post(COLLECTION + "/" + target + "/admins").param("userId", String.valueOf(viewer))),
                "没有权限码的人任命组织管理员");
        assertDeniedByPermission(call(outsider, delete(COLLECTION + "/" + target + "/admins/1")), "没有权限码的人移除组织管理员");
    }

    @Test
    void aViewer_cannotWrite() throws Exception {
        long target = create(editor, "只读用例的", parent, null);

        assertDeniedByPermission(call(viewer, json(post(COLLECTION), request("只读建不出", parent, null))), "只能看的人新建部门");
        assertDeniedByPermission(call(viewer, json(put(COLLECTION + "/" + target), request("只读改不动", parent, null))), "只能看的人编辑部门");
        assertDeniedByPermission(call(viewer, delete(COLLECTION + "/" + target)), "只能看的人删除部门");
        assertDeniedByPermission(call(viewer, post(COLLECTION + "/" + target + "/admins").param("userId", String.valueOf(viewer))),
                "只能看的人任命组织管理员");
        assertDeniedByPermission(call(viewer, delete(COLLECTION + "/" + target + "/admins/1")), "只能看的人移除组织管理员");
    }

    @Test
    void aUserWithDenyRules_isStoppedByTheActionGuardOnAllFiveWrites() throws Exception {
        long target = create(editor, "守卫用例的", parent, null);
        long before = count("SELECT COUNT(*) FROM " + TABLE);

        assertDeniedByGuard(call(denied, json(post(COLLECTION), request("守卫建不出", parent, null))), "create", "配了禁止新建的人新建部门");
        assertDeniedByGuard(call(denied, json(put(COLLECTION + "/" + target), request("守卫改不动", parent, null))), "edit", "配了禁止编辑的人编辑部门");
        assertDeniedByGuard(call(denied, delete(COLLECTION + "/" + target)), "delete", "配了禁止删除的人删除部门");
        // 任命按方法名前缀（add…）算「新建」，移除算「删除」——都在守卫的覆盖范围内
        assertDeniedByGuard(call(denied, post(COLLECTION + "/" + target + "/admins").param("userId", String.valueOf(viewer))), "create",
                "配了禁止新建的人任命组织管理员");
        assertDeniedByGuard(call(denied, delete(COLLECTION + "/" + target + "/admins/1")), "delete", "配了禁止删除的人移除组织管理员");

        assertEquals(before, count("SELECT COUNT(*) FROM " + TABLE), "被守卫拦下的那次新建没有执行");
        assertEquals(0L, count("SELECT COUNT(*) FROM " + ORG_ADMINS + " WHERE org_id = ?", target), "被守卫拦下的那次任命没有执行");
    }

    // ==================== 夹具与取数 ====================

    /** 一段请求体：挂在 parentId 下；leaderId 为 null 表示不设负责人 */
    private SysDept request(String mark, long parentId, Long leaderId) {
        SysDept dept = new SysDept();
        dept.setParentId(parentId);
        dept.setDeptName("IT夹具-" + fx.tag() + "-部门-" + mark);
        dept.setDeptType(OrgScopeResolver.TYPE_DEPT);
        dept.setLeaderId(leaderId);
        dept.setSortOrder(5);
        dept.setStatus(1);
        return dept;
    }

    /** 经接口建一个部门（断言成功），登记收尾时删。返回它的编号——新建接口不带数据回传，按名称从库里找 */
    private long create(long userId, String mark, long parentId, Long leaderId) throws Exception {
        return create(userId, request(mark, parentId, leaderId));
    }

    private long create(long userId, SysDept body) throws Exception {
        assertOk(call(userId, json(post(COLLECTION), body)), "建一个部门");
        long id = appJdbc.queryForObject("SELECT id FROM " + TABLE + " WHERE dept_name = ?", Long.class, body.getDeptName());
        fx.cleanupLater(TABLE, id);
        return id;
    }

    /** 树里编号为 id 的那个节点（连嵌套的一起找） */
    private static JsonNode nodeOf(JsonNode tree, long id) {
        for (JsonNode node : tree) {
            if (node.path("id").asLong() == id) {
                return node;
            }
            JsonNode deeper = nodeOf(node.path("children"), id);
            if (!deeper.isMissingNode()) {
                return deeper;
            }
        }
        return tools.jackson.databind.node.MissingNode.getInstance();
    }

    private String realNameOf(long userId) {
        return appJdbc.queryForObject("SELECT real_name FROM sys_user WHERE id = ?", String.class, userId);
    }

    private SysDeptService service() {
        return applicationContext.getBean(SysDeptService.class);
    }
}
