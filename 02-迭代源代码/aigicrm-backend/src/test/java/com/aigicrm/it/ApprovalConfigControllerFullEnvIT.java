package com.aigicrm.it;

import com.aigicrm.module.approval.controller.ApprovalConfigController;
import com.aigicrm.module.approval.entity.BizApprovalConfig;
import com.aigicrm.module.approval.service.ApprovalConfigService;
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
 * 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 完整环境的钉】审批流程配置控制器在真应用上端到端打一遍（2026-12-11）。
 * 底座和几类断言的说明见 {@link AbstractControllerFullEnvIT}。
 *
 * <p>四个接口：读列表、新建、编辑、删除（删除是停用）。钉的是登记；列表 = 服务给的（只有启用的）；
 * 新建：发回去的是请求体那一段加自增编号、库里那一行逐列相同、操作日志多一行；流程类型不在名单里 → 400、库里不写；
 * 编辑 → 库里逐列相同、操作日志多一行；删除 → 停用、列表里不再有它、操作日志多一行；
 * 只能看的人调写接口 → 403；没有权限码 → 403；配了守卫规则 → 三个写接口都被拦；字段规则把审批人那一栏去掉。</p>
 *
 * <p>夹具：能看能改的一个、只能看的一个、没有权限码的一个、绑了守卫规则的能改的一个、绑了字段规则的能看的一个。
 * 行都是经接口建出来的（收尾时删）。</p>
 */
class ApprovalConfigControllerFullEnvIT extends AbstractControllerFullEnvIT {

    private static final String COLLECTION = "/api/approval/config";
    private static final String LIST = COLLECTION + "/list";
    private static final String VIEW = "system:config:view";
    private static final String EDIT = "system:config:edit";
    /** 动作守卫认的实体名：控制器类名去掉 Controller、首字母小写 */
    private static final String GUARD_ENTITY = "approvalConfig";
    /** 被隐藏的字段 */
    private static final String HIDDEN = "approverIds";
    private static final String TABLE = "biz_approval_config";

    private long editor;
    private long viewer;
    private long outsider;
    private long denied;
    private long ruleBound;
    /** 建夹具时经接口建的一条配置 */
    private long seeded;

    @BeforeAll
    void seed() throws Exception {
        editor = userWith("审批配置-编辑", VIEW, EDIT);
        viewer = userWith("审批配置-查看", VIEW);
        outsider = userWith("审批配置-无权限");
        denied = userWith("审批配置-守卫", VIEW, EDIT);
        denyActions(denied, "审批配置-守卫", GUARD_ENTITY, "create", "edit", "delete");
        ruleBound = userWith("审批配置-隐藏审批人", VIEW);
        bindRule(ruleBound, "审批配置-隐藏审批人", "field_visible", "customer", "{\"hidden\":[\"" + HIDDEN + "\"]}");
        seeded = create("已有", "claim");
    }

    // ==================== 登记 ====================

    @Test
    void registeredEndpoints_areExactlyTheRecordedOnes() {
        assertEndpoints(ApprovalConfigController.class,
                "DELETE /api/approval/config/{id}=delete",
                "GET /api/approval/config/list=list",
                "POST /api/approval/config=create",
                "PUT /api/approval/config/{id}=update");
    }

    // ==================== 读 ====================

    @Test
    void theListSentOut_equalsWhatTheServiceGivesTheSameUser_andHoldsTheEnabledConfigs() throws Exception {
        Reply reply = call(viewer, get(LIST));

        assertDataEqualsService(viewer, reply, this::list, "有权限码的人调审批配置列表");
        assertTrue(ids(assertOk(reply, "审批配置列表").path("data")).contains(seeded), "建夹具时建的那条配置应在列表里");
    }

    @Test
    void aUserWithAHiddenFieldRule_getsTheListWithoutThatField() throws Exception {
        assertFilteredLikeService(ruleBound, call(ruleBound, get(LIST)), HIDDEN, this::list, "配了隐藏「" + HIDDEN + "」的人调审批配置列表");
    }

    // ==================== 写：新建 ====================

    @Test
    void create_sendsBackWhatWasAskedFor_withTheNewIdOnIt() throws Exception {
        Reply reply = call(editor, json(post(COLLECTION), request("新建-发回", "transfer")));

        JsonNode data = assertOk(reply, "新建审批配置").path("data");
        fx.cleanupLater(TABLE, data.path("id").asLong());
        BizApprovalConfig expected = request("新建-发回", "transfer");
        expected.setId(data.path("id").asLong());
        assertSameJson(treeOf(expected), data, "发回去的应是请求体那一段，加上这一行在库里的编号");
    }

    @Test
    void create_landsEveryFieldInTheRow_andIsLogged() throws Exception {
        BizApprovalConfig body = request("新建-落库", "extend");
        long logs = logCount(editor);

        Reply reply = call(editor, json(post(COLLECTION), body));

        long id = assertOk(reply, "新建审批配置").path("data").path("id").asLong();
        fx.cleanupLater(TABLE, id);
        assertRowMatches(BizApprovalConfig.class, id, body, "新建审批配置");
        assertEquals(logs + 1, logCount(editor), "新建进操作日志");
        assertLatestLog(editor, "客户", "创建", body.getFlowName(), "新建审批配置（详情是流程名称；12-11 钉的还是空串）");
    }

    @Test
    void create_withAnUnsupportedFlowType_isRefused_andNothingIsWritten() throws Exception {
        long before = count("SELECT COUNT(*) FROM " + TABLE);

        Reply reply = call(editor, json(post(COLLECTION), request("新建-类型不对", "something-else")));

        // 【TEST-GAP-PC-DEFECTS-DELTA-20261216 ⑤-6】整句逐字对：名单以前是个不保证遍历顺序的 Set，这句提示每次重启后顺序都不一样
        assertBusinessError(reply, 400, 400, null, "流程类型仅支持: claim/transfer/extend/storage/handover/org_move", "流程类型不在名单里的新建");
        assertEquals(before, count("SELECT COUNT(*) FROM " + TABLE), "被拒了，库里不应多出行");
    }

    // ==================== 写：编辑、删除 ====================

    @Test
    void update_landsInTheRow_andIsLogged() throws Exception {
        long target = create("被改的", "claim");
        BizApprovalConfig body = request("改过的", "storage");
        long logs = logCount(editor);

        Reply reply = call(editor, json(put(COLLECTION + "/" + target), body));

        assertOk(reply, "编辑审批配置");
        assertRowMatches(BizApprovalConfig.class, target, body, "编辑审批配置");
        assertEquals(logs + 1, logCount(editor), "编辑进操作日志");
        assertLatestLog(editor, "客户", "编辑", body.getFlowName(), "编辑审批配置（详情是流程名称，12-11 钉的还是 ID）");
    }

    @Test
    void delete_disablesTheRow_dropsItFromTheList_andIsLogged() throws Exception {
        long target = create("被删的", "claim");
        long logs = logCount(editor);

        Reply reply = call(editor, delete(COLLECTION + "/" + target));

        assertOk(reply, "删除审批配置");
        assertEquals(0, statusOf(target), "删除是停用：库里这一行的状态应为 0");
        assertFalse(ids(call(editor, get(LIST)).json().path("data")).contains(target), "停用的配置不在列表里");
        assertEquals(logs + 1, logCount(editor), "删除进操作日志");
        assertLatestLog(editor, "客户", "删除", "ID:" + target, "删除审批配置");
    }

    // ==================== 拒绝 ====================

    @Test
    void aViewer_withoutTheEditCode_isDeniedOnAllThreeWrites() throws Exception {
        long target = create("只读用例的", "claim");
        BizApprovalConfig body = request("只读改不动", "claim");

        assertDeniedByPermission(call(viewer, json(post(COLLECTION), body)), "只能看的人新建审批配置");
        assertDeniedByPermission(call(viewer, json(put(COLLECTION + "/" + target), body)), "只能看的人编辑审批配置");
        assertDeniedByPermission(call(viewer, delete(COLLECTION + "/" + target)), "只能看的人删除审批配置");
        assertEquals(1, statusOf(target), "只能看的人删不掉这一行");
    }

    @Test
    void aUserWithoutThePermissionCode_isDeniedOnAllFourEndpoints() throws Exception {
        long target = create("无权限用例的", "claim");
        BizApprovalConfig body = request("无权限改不动", "claim");

        assertDeniedByPermission(call(outsider, get(LIST)), "没有权限码的人调审批配置列表");
        assertDeniedByPermission(call(outsider, json(post(COLLECTION), body)), "没有权限码的人新建审批配置");
        assertDeniedByPermission(call(outsider, json(put(COLLECTION + "/" + target), body)), "没有权限码的人编辑审批配置");
        assertDeniedByPermission(call(outsider, delete(COLLECTION + "/" + target)), "没有权限码的人删除审批配置");
        assertEquals(1, statusOf(target), "没有权限码的人删不掉这一行");
    }

    @Test
    void aUserWithDenyRules_isStoppedByTheActionGuardOnAllThreeWrites() throws Exception {
        long target = create("守卫用例的", "claim");
        long before = count("SELECT COUNT(*) FROM " + TABLE);
        BizApprovalConfig body = request("守卫改不动", "claim");

        assertDeniedByGuard(call(denied, json(post(COLLECTION), body)), "create", "配了禁止新建的人新建审批配置");
        assertDeniedByGuard(call(denied, json(put(COLLECTION + "/" + target), body)), "edit", "配了禁止编辑的人编辑审批配置");
        assertDeniedByGuard(call(denied, delete(COLLECTION + "/" + target)), "delete", "配了禁止删除的人删除审批配置");

        assertEquals(before, count("SELECT COUNT(*) FROM " + TABLE), "被守卫拦下的那次新建没有执行");
        assertEquals(1, statusOf(target), "被守卫拦下的那次删除没有执行");
    }

    // ==================== 夹具与取数 ====================

    /** 经接口建一条启用的配置（收尾时删）。返回它的编号 */
    private long create(String mark, String flowType) throws Exception {
        JsonNode data = assertOk(call(editor, json(post(COLLECTION), request(mark, flowType))), "建一条审批配置").path("data");
        fx.cleanupLater(TABLE, data.path("id").asLong());
        return data.path("id").asLong();
    }

    /** 一段每个字段都填了的请求体 */
    private BizApprovalConfig request(String mark, String flowType) {
        BizApprovalConfig config = new BizApprovalConfig();
        config.setFlowName("IT夹具-" + fx.tag() + "-" + mark);
        config.setFlowType(flowType);
        config.setApproverType("USER");
        config.setApproverIds("[1]");
        config.setSignMode("ANY");
        config.setSortOrder(3);
        config.setStatus(1);
        return config;
    }

    private List<BizApprovalConfig> list() {
        return applicationContext.getBean(ApprovalConfigService.class).list();
    }

    private int statusOf(long id) {
        return appJdbc.queryForObject("SELECT status FROM " + TABLE + " WHERE id = ?", Integer.class, id);
    }
}
