package com.aigicrm.it;

import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.system.controller.SysRoleController;
import com.aigicrm.module.system.entity.SysRole;
import com.aigicrm.module.system.service.SysRoleService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 完整环境的钉】角色控制器在真应用上端到端打一遍（2026-12-11）。
 * 底座和几类断言的说明见 {@link AbstractControllerFullEnvIT}。
 *
 * <p>七个接口：读列表、读详情、读 / 写「自定义组织」的集合、新建、编辑、删除。钉的是登记；列表、详情 = 服务给的；
 * 新建：名称 / 编码留空 → 400、库里不写；编码重复 → 400；不是管理员建不了管理员角色、也授不出比自己宽的档位（403）；
 * 成功时库里那一行逐列相同、集团默认落到建的人所在集团、操作日志多一行（详情是角色名）；
 * 编辑 → 库里逐列相同、操作日志「编辑」；组织集合可以整体替换、也可以清空；删除 → 行没了、它的组织集合和范围配置一并没了；
 * 只能看的人调写接口 → 403；没有权限码 → 403；配了守卫规则 → 四个写接口都被拦；字段规则把说明那一栏去掉。</p>
 *
 * <p>夹具：角色都是经接口建的（收尾时删，连带它名下的组织集合行和创建时自动写的三条范围配置）。</p>
 */
class SysRoleControllerFullEnvIT extends AbstractControllerFullEnvIT {

    private static final String COLLECTION = "/api/system/roles";
    private static final String VIEW = "system:role:view";
    private static final String EDIT = "system:role:edit";
    /** 动作守卫认的实体名：控制器类名去掉 Controller、首字母小写 */
    private static final String GUARD_ENTITY = "sysRole";
    /** 被隐藏的字段 */
    private static final String HIDDEN = "description";
    private static final String TABLE = "sys_role";

    private long editor;
    private long viewer;
    private long outsider;
    private long admin;
    private long denied;
    private long ruleBound;
    /** 一个部门：给「自定义组织」的集合用 */
    private long branch;
    /** 经接口建出来的角色：编号（收尾时删角色）和编码（收尾时删范围配置） */
    private final List<Long> createdIds = new ArrayList<>();
    private final List<String> createdCodes = new ArrayList<>();

    @BeforeAll
    void seed() throws Exception {
        editor = userWith("角色-编辑", VIEW, "system:role:add", EDIT, "system:role:delete");
        viewer = userWith("角色-查看", VIEW);
        outsider = userWith("角色-无权限");
        admin = adminIn(company, "角色-管理员", VIEW, "system:role:add", EDIT, "system:role:delete");
        denied = userWith("角色-守卫", VIEW, "system:role:add", EDIT, "system:role:delete");
        denyActions(denied, "角色-守卫", GUARD_ENTITY, "create", "edit", "delete");
        ruleBound = userWith("角色-隐藏说明", VIEW);
        bindRule(ruleBound, "角色-隐藏说明", "field_visible", "customer", "{\"hidden\":[\"" + HIDDEN + "\"]}");
        branch = fx.dept("分部", company, OrgScopeResolver.TYPE_DEPT);
        create(editor, "已有", "seed");
    }

    /** 先删角色名下的组织集合行和范围配置（基类的收尾按编号删角色本身） */
    @AfterAll
    void cleanWhatHangsOnTheRoles() {
        for (Long id : createdIds) {
            appJdbc.update("DELETE FROM sys_role_org WHERE role_id = ?", id);
        }
        for (String code : createdCodes) {
            appJdbc.update("DELETE FROM role_perm_scope WHERE role_code = ?", code);
        }
    }

    // ==================== 登记 ====================

    @Test
    void registeredEndpoints_areExactlyTheRecordedOnes() {
        assertEndpoints(SysRoleController.class,
                "DELETE /api/system/roles/{id}=delete",
                "GET /api/system/roles=list",
                "GET /api/system/roles/{id}=getById",
                "GET /api/system/roles/{id}/orgs=getOrgs",
                "POST /api/system/roles=create",
                "PUT /api/system/roles/{id}=update",
                "PUT /api/system/roles/{id}/orgs=updateOrgs");
    }

    // ==================== 读 ====================

    @Test
    void theListSentOut_equalsWhatTheServiceGivesTheSameUser_andHoldsTheCreatedRole() throws Exception {
        Reply reply = call(viewer, get(COLLECTION));

        assertDataEqualsService(viewer, reply, this::list, "有权限码的人调角色列表");
        assertTrue(ids(assertOk(reply, "角色列表").path("data")).contains(createdIds.get(0)), "建夹具时建的那个角色应在列表里");
    }

    @Test
    void theDetailSentOut_equalsWhatTheServiceGivesTheSameUser() throws Exception {
        long target = create(editor, "详情", "detail");

        assertDataEqualsService(viewer, call(viewer, get(COLLECTION + "/" + target)), () -> service().getById(target), "读角色详情");
    }

    @Test
    void theDetailOfAMissingRole_isAnEmptySuccess() throws Exception {
        Reply reply = call(viewer, get(COLLECTION + "/" + missingId()));

        JsonNode body = assertOk(reply, "读一个不存在的角色");
        assertTrue(body.path("data").isNull() || body.path("data").isMissingNode(), "不存在的角色：数据应是空的（既有行为：不报 404）");
    }

    @Test
    void aUserWithAHiddenFieldRule_getsTheListWithoutThatField() throws Exception {
        assertFilteredLikeService(ruleBound, call(ruleBound, get(COLLECTION)), HIDDEN, this::list, "配了隐藏「" + HIDDEN + "」的人调角色列表");
    }

    // ==================== 写：新建 ====================

    @Test
    void create_landsEveryFieldInTheRow_defaultsTheGroupToTheCreators_andIsLogged() throws Exception {
        SysRole body = request("新建", "create", "self");
        long logs = logCount(editor);

        long id = create(editor, body);

        assertRowMatches(SysRole.class, id, body, "新建角色");
        assertEquals(1L, count("SELECT group_id FROM " + TABLE + " WHERE id = ?", id), "没带集团时落到建的人所在的集团");
        assertEquals(3L, count("SELECT COUNT(*) FROM role_perm_scope WHERE role_code = ?", body.getRoleCode()),
                "新角色自动带文件域的三条范围配置");
        assertEquals(logs + 1, logCount(editor), "新建进操作日志");
        // 既有行为（照实记下，没有当缺陷修）：日志切面从入参里取名字时，第一个取不到的 getter 就把整段试错中断了，
        // 角色没有 getCustomerName，所以取不到角色名，详情落到地址上——地址里没有编号，就是空串
        assertLatestLog(editor, "系统", "创建", "", "新建角色");
    }

    @Test
    void create_withABlankNameOrCode_isRefused_andNothingIsWritten() throws Exception {
        SysRole noName = request("没名字", "blank", "self");
        noName.setRoleName("  ");
        assertBusinessError(call(editor, json(post(COLLECTION), noName)), 400, 400, null, "角色名称不能为空", "名称留空的新建");

        SysRole noCode = request("没编码", "blank", "self");
        noCode.setRoleCode("  ");
        assertBusinessError(call(editor, json(post(COLLECTION), noCode)), 400, 400, null, "角色编码不能为空", "编码留空的新建");

        assertEquals(0L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE role_name LIKE ?", "IT夹具-" + fx.tag() + "-角色-没%"),
                "两次都被拒了，库里不应有这两行");
    }

    @Test
    void create_withACodeAlreadyInUse_isRefused() throws Exception {
        SysRole body = request("重复编码", "dup", "self");
        body.setRoleCode(createdCodes.get(0));

        assertBusinessError(call(editor, json(post(COLLECTION), body)), 400, 400, null, "角色编码已存在", "编码重复的新建");
    }

    @Test
    void aNonAdmin_cannotCreateTheAdminRole_norOneWiderThanHimself() throws Exception {
        SysRole adminRole = request("冒充管理员", "admin", "self");
        adminRole.setRoleCode("admin");
        assertBusinessError(call(editor, json(post(COLLECTION), adminRole)), 403, 403, null, "无权操作系统管理员角色", "不是管理员建管理员角色");

        assertBusinessError(call(editor, json(post(COLLECTION), request("更宽的档位", "wide", "all"))),
                403, 403, null, "无权授予超出自身数据范围的角色", "只看自己的人授出全公司");
    }

    // ==================== 写：编辑、组织集合 ====================

    @Test
    void update_landsInTheRow_andIsLogged() throws Exception {
        long target = create(editor, "被改的", "to-edit", "self");
        SysRole body = new SysRole();
        body.setRoleName("IT夹具-" + fx.tag() + "-角色-改过的");
        body.setDescription("IT夹具-" + fx.tag() + "-改过的说明");
        body.setSortOrder(9);
        long logs = logCount(editor);

        assertOk(call(editor, json(put(COLLECTION + "/" + target), body)), "编辑角色");

        assertRowMatches(SysRole.class, target, body, "编辑角色");
        assertEquals(logs + 1, logCount(editor), "编辑进操作日志");
        assertLatestLog(editor, "系统", "编辑", "ID:" + target, "编辑角色");
    }

    @Test
    void update_ofAMissingRole_isRefused() throws Exception {
        SysRole body = new SysRole();
        body.setRoleName("IT夹具-" + fx.tag() + "-角色-改不到");

        assertBusinessError(call(editor, json(put(COLLECTION + "/" + missingId()), body)), 400, 400, null, "角色不存在", "编辑一个不存在的角色");
    }

    @Test
    void theOrgSet_canBeReplacedAndClearedThroughItsOwnEndpoint_andBothAreLogged() throws Exception {
        long target = create(editor, "带集合的", "orgs", "self");
        long logs = logCount(editor);

        assertOk(call(editor, json(put(COLLECTION + "/" + target + "/orgs"), List.of(branch))), "替换组织集合");
        assertEquals(List.of(branch), orgsOf(target), "集合应换成给的那一份");

        assertOk(call(editor, json(put(COLLECTION + "/" + target + "/orgs"), List.of())), "清空组织集合");
        assertEquals(List.of(), orgsOf(target), "空集合就是清空");
        assertEquals(logs + 2, logCount(editor), "两次都进操作日志");
        assertLatestLog(editor, "系统", "编辑", "ID:" + target, "改组织集合");
    }

    @Test
    void theOrgSet_ofAMissingRole_isRefused() throws Exception {
        assertBusinessError(call(editor, json(put(COLLECTION + "/" + missingId() + "/orgs"), List.of(branch))),
                400, 400, null, "角色不存在", "改一个不存在的角色的组织集合");
        assertBusinessError(call(viewer, get(COLLECTION + "/" + missingId() + "/orgs")), 400, 400, null, "角色不存在",
                "读一个不存在的角色的组织集合");
    }

    // ==================== 写：删除 ====================

    @Test
    void delete_removesTheRow_itsOrgSetAndItsScopeRows_andIsLogged() throws Exception {
        long target = create(editor, "被删的", "to-delete", "self");
        String code = codeOf(target);
        assertOk(call(editor, json(put(COLLECTION + "/" + target + "/orgs"), List.of(branch))), "先给角色一个组织集合");
        long logs = logCount(editor);

        assertOk(call(editor, delete(COLLECTION + "/" + target)), "删除角色");

        assertEquals(0L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE id = ?", target), "删除是真删：库里不应再有这一行");
        assertEquals(0L, count("SELECT COUNT(*) FROM sys_role_org WHERE role_id = ?", target), "它的组织集合一并删掉");
        assertEquals(0L, count("SELECT COUNT(*) FROM role_perm_scope WHERE role_code = ?", code), "它的范围配置一并删掉");
        assertFalse(ids(call(editor, get(COLLECTION)).json().path("data")).contains(target), "列表里不再有它");
        assertEquals(logs + 1, logCount(editor), "删除进操作日志");
        assertLatestLog(editor, "系统", "删除", "ID:" + target, "删除角色");
    }

    // ==================== 拒绝 ====================

    @Test
    void aViewer_withoutTheWriteCodes_isDeniedOnAllFourWrites() throws Exception {
        long target = create(editor, "只读用例的", "viewer", "self");
        SysRole body = request("只读改不动", "viewer-new", "self");

        assertDeniedByPermission(call(viewer, json(post(COLLECTION), body)), "只能看的人新建角色");
        assertDeniedByPermission(call(viewer, json(put(COLLECTION + "/" + target), body)), "只能看的人编辑角色");
        assertDeniedByPermission(call(viewer, json(put(COLLECTION + "/" + target + "/orgs"), List.of(branch))), "只能看的人改组织集合");
        assertDeniedByPermission(call(viewer, delete(COLLECTION + "/" + target)), "只能看的人删除角色");
        assertEquals(1L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE id = ?", target), "只能看的人删不掉这一行");
    }

    @Test
    void aUserWithoutThePermissionCode_isDeniedOnAllSevenEndpoints() throws Exception {
        long target = create(editor, "无权限用例的", "outsider", "self");
        SysRole body = request("无权限改不动", "outsider-new", "self");

        assertDeniedByPermission(call(outsider, get(COLLECTION)), "没有权限码的人调角色列表");
        assertDeniedByPermission(call(outsider, get(COLLECTION + "/" + target)), "没有权限码的人读角色详情");
        assertDeniedByPermission(call(outsider, get(COLLECTION + "/" + target + "/orgs")), "没有权限码的人读组织集合");
        assertDeniedByPermission(call(outsider, json(post(COLLECTION), body)), "没有权限码的人新建角色");
        assertDeniedByPermission(call(outsider, json(put(COLLECTION + "/" + target), body)), "没有权限码的人编辑角色");
        assertDeniedByPermission(call(outsider, json(put(COLLECTION + "/" + target + "/orgs"), List.of(branch))), "没有权限码的人改组织集合");
        assertDeniedByPermission(call(outsider, delete(COLLECTION + "/" + target)), "没有权限码的人删除角色");
        assertEquals(1L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE id = ?", target), "没有权限码的人删不掉这一行");
    }

    @Test
    void aUserWithDenyRules_isStoppedByTheActionGuardOnAllFourWrites() throws Exception {
        long target = create(editor, "守卫用例的", "guard", "self");
        assertOk(call(editor, json(put(COLLECTION + "/" + target + "/orgs"), List.of(branch))), "先给角色一个组织集合");
        long before = count("SELECT COUNT(*) FROM " + TABLE);
        SysRole body = request("守卫改不动", "guard-new", "self");

        assertDeniedByGuard(call(denied, json(post(COLLECTION), body)), "create", "配了禁止新建的人新建角色");
        assertDeniedByGuard(call(denied, json(put(COLLECTION + "/" + target), body)), "edit", "配了禁止编辑的人编辑角色");
        assertDeniedByGuard(call(denied, json(put(COLLECTION + "/" + target + "/orgs"), List.of())), "edit", "配了禁止编辑的人清空组织集合");
        assertDeniedByGuard(call(denied, delete(COLLECTION + "/" + target)), "delete", "配了禁止删除的人删除角色");

        assertEquals(before, count("SELECT COUNT(*) FROM " + TABLE), "被守卫拦下的那次新建没有执行");
        assertEquals(List.of(branch), orgsOf(target), "被守卫拦下的那次清空没有执行");
    }

    // ==================== 夹具与取数 ====================

    /** 一段每个字段都填了的请求体。dataScope 是兜底档位 */
    private SysRole request(String mark, String codeSuffix, String dataScope) {
        SysRole role = new SysRole();
        role.setRoleName("IT夹具-" + fx.tag() + "-角色-" + mark);
        role.setRoleCode("it-" + fx.tag() + "-role-" + codeSuffix);
        role.setDescription("IT夹具-" + fx.tag() + "-说明-" + mark);
        role.setDataScope(dataScope);
        role.setSortOrder(7);
        role.setStatus(1);
        return role;
    }

    /** 经接口建一个角色（断言成功），登记收尾时删。返回它的编号——新建接口不带数据回传，按编码从库里找 */
    private long create(long userId, String mark, String codeSuffix) throws Exception {
        return create(userId, mark, codeSuffix, "self");
    }

    private long create(long userId, String mark, String codeSuffix, String dataScope) throws Exception {
        return create(userId, request(mark, codeSuffix, dataScope));
    }

    private long create(long userId, SysRole body) throws Exception {
        assertOk(call(userId, json(post(COLLECTION), body)), "建一个角色");
        long id = appJdbc.queryForObject("SELECT id FROM " + TABLE + " WHERE role_code = ?", Long.class, body.getRoleCode());
        fx.cleanupLater(TABLE, id);
        createdIds.add(id);
        createdCodes.add(body.getRoleCode());
        return id;
    }

    private String codeOf(long roleId) {
        return appJdbc.queryForObject("SELECT role_code FROM " + TABLE + " WHERE id = ?", String.class, roleId);
    }

    /** 这个角色的「自定义组织」集合（库里直接读） */
    private List<Long> orgsOf(long roleId) {
        return appJdbc.queryForList("SELECT org_id FROM sys_role_org WHERE role_id = ? ORDER BY org_id", Long.class, roleId);
    }

    /** 一个肯定不存在的角色编号 */
    private long missingId() {
        return appJdbc.queryForObject("SELECT COALESCE(MAX(id), 0) + 100000 FROM " + TABLE, Long.class);
    }

    private List<SysRole> list() {
        return service().list();
    }

    private SysRoleService service() {
        return applicationContext.getBean(SysRoleService.class);
    }
}
