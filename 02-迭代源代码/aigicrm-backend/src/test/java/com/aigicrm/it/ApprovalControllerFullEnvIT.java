package com.aigicrm.it;

import com.aigicrm.module.approval.controller.ApprovalController;
import com.aigicrm.module.approval.service.ApprovalService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批 · 完整环境的钉】审批控制器在真应用上端到端打一遍（2026-12-12）。
 * 底座和几类断言的说明见 {@link AbstractControllerFullEnvIT}。
 *
 * <p>七个接口：分页、详情、统计、提交、转交节点、审批通过、驳回。这一批要换出参的只有分页（记录是实体），
 * 其余六个的入参出参本来就是 Map / 基本类型。钉的是：登记；读 = 服务给的（分页的「我的申请」「待我审批」、不认识的页签、
 * 带全部参数；详情；统计）；别人的单子看不到（既有的统一文案）；字段规则把记录里的「申请人姓名」去掉；
 * 没给类型的提交 → 业务码 400；延期天数不是整数 → 400；没有待审节点的人点审批通过 → 400；
 * 转交一个不在这张单上的节点 → 400；没有权限码 → 七个接口都 403。</p>
 *
 * <p>没有钉的：审批通过 / 驳回 / 转交走通的那条路。要凑一整条能走通的审批流（节点、阶段、通过后执行的动作），
 * 而这三个接口连控制器的代码都不碰、这次不搬；它们对外的行为由接口级的钉（{@code ApprovalControllerShapeTest}）看着。</p>
 *
 * <p>夹具：申请单是直接放进库里的（申请人、类型、创建时间都由夹具定），状态都是「待审批」。</p>
 */
class ApprovalControllerFullEnvIT extends AbstractControllerFullEnvIT {

    private static final String BASE = "/api/approval";
    private static final String VIEW = "approval:view";
    private static final String APPROVE = "approval:approve";
    private static final String REJECT = "approval:reject";
    private static final String TRANSFER = "approval:transfer";
    /** 被隐藏的字段 */
    private static final String HIDDEN = "applicantName";
    /** 服务对「不存在 / 无权访问 / 没有节点」统一回的那一句 */
    private static final String NOT_FOUND = "资源不存在或无权访问";

    private long applicant;
    private long viewer;
    private long approver;
    private long outsider;
    private long ruleBound;
    private long mine;
    private long mineExtend;
    private long theirs;

    @BeforeAll
    void seed() {
        applicant = userWith("审批-申请人", VIEW, APPROVE, REJECT, TRANSFER);
        viewer = userWith("审批-查看", VIEW);
        approver = userWith("审批-审批人", VIEW, APPROVE, REJECT);
        outsider = userWith("审批-无权限");
        ruleBound = userWith("审批-隐藏字段", VIEW);
        bindRule(ruleBound, "审批-隐藏字段", "field_visible", "customer", "{\"hidden\":[\"" + HIDDEN + "\"]}");

        LocalDateTime at = LocalDateTime.of(2026, 1, 2, 9, 0);
        mine = fx.approval(applicant, "claim", at);
        mineExtend = fx.approval(applicant, "extend", at.plusMinutes(1));
        theirs = fx.approval(viewer, "claim", at.plusMinutes(2));
        // 配了隐藏规则的人自己的那一条：「我的」页签得有一行，那条钉才比得出东西
        fx.approval(ruleBound, "claim", at.plusMinutes(3));
    }

    // ==================== 登记 ====================

    @Test
    void registeredEndpoints_areExactlyTheRecordedOnes() {
        assertEndpoints(ApprovalController.class,
                "GET /api/approval/list=page",
                "GET /api/approval/statistics=statistics",
                "GET /api/approval/{id}=detail",
                "POST /api/approval/submit=submit",
                "POST /api/approval/{id}/approve=approve",
                "POST /api/approval/{id}/reject=reject",
                "PUT /api/approval/{id}/nodes/{nodeId}/transfer=transferNode");
    }

    // ==================== 读 ====================

    @Test
    void theListSentOut_mineTab_equalsWhatTheServiceGivesTheSameUser_andHoldsTheApplicantsOwn() throws Exception {
        Reply reply = call(applicant, get(BASE + "/list").param("tab", "mine"));

        assertDataEqualsService(applicant, reply, () -> service().page(1, 15, "mine", null, null, applicant, null), "申请人读「我的申请」");
        assertTrue(ids(assertOk(reply, "我的申请").path("data").path("records")).containsAll(List.of(mine, mineExtend)),
                "自己提的两张单都在");
    }

    @Test
    void theList_withEveryParameterGiven_equalsWhatTheServiceGives() throws Exception {
        String depts = String.valueOf(company);

        assertDataEqualsService(applicant, call(applicant, get(BASE + "/list").param("current", "2").param("size", "5").param("tab", "mine")
                .param("type", "claim").param("keyword", fx.tag()).param("deptId", depts)),
                () -> service().page(2, 5, "mine", "claim", fx.tag(), applicant, company), "带全部六个参数读审批分页");
    }

    @Test
    void theList_pendingTab_whenThereIsNothingToApprove_isEmpty_andEqualsWhatTheServiceGives() throws Exception {
        // 这个人名下没有待审节点：回一个空页（不是报错）
        Reply reply = call(applicant, get(BASE + "/list").param("tab", "pending"));

        assertDataEqualsService(applicant, reply, () -> service().page(1, 15, "pending", null, null, applicant, null), "读「待我审批」");
        assertEquals(0, assertOk(reply, "待我审批").path("data").path("records").size(), "没有待审节点时是空的");
    }

    @Test
    void theList_anUnknownTab_equalsWhatTheServiceGives() throws Exception {
        // 既有行为（2026-09-22 修）：白名单外的页签按最窄口径套本人相关的范围，不会落到「不过滤」
        assertDataEqualsService(applicant, call(applicant, get(BASE + "/list").param("tab", "x")),
                () -> service().page(1, 15, "x", null, null, applicant, null), "读一个不认识的页签");
    }

    @Test
    void theList_allTab_equalsWhatTheServiceGives() throws Exception {
        assertDataEqualsService(applicant, call(applicant, get(BASE + "/list")),
                () -> service().page(1, 15, "all", null, null, applicant, null), "读「全部」");
    }

    @Test
    void theDetailSentOut_equalsWhatTheServiceGivesTheSameUser() throws Exception {
        assertDataEqualsService(applicant, call(applicant, get(BASE + "/" + mine)), () -> service().detail(mine, applicant), "申请人读自己的单子");
    }

    @Test
    void theDetail_ofSomeoneElsesApproval_isRefused() throws Exception {
        // 既有的统一文案：不是申请人、不是节点审批人、也不在可见范围里 → 和「不存在」回同一句
        assertBusinessError(call(viewer, get(BASE + "/" + mine)), 400, 400, null, NOT_FOUND, "读别人的单子");
    }

    @Test
    void theStatisticsSentOut_equalsWhatTheServiceGivesTheSameUser() throws Exception {
        assertDataEqualsService(applicant, call(applicant, get(BASE + "/statistics")), () -> service().statistics(applicant), "读审批统计");
    }

    @Test
    void aUserWithAHiddenFieldRule_getsTheListWithoutThatField() throws Exception {
        assertFilteredLikeService(ruleBound, call(ruleBound, get(BASE + "/list").param("tab", "mine")), HIDDEN,
                () -> asUser(ruleBound, () -> service().page(1, 15, "mine", null, null, ruleBound, null)), "配了隐藏「申请人姓名」的人读审批分页");
    }

    // ==================== 写：被拒的那几条 ====================

    @Test
    void submit_withoutAType_isAnErrorResult() throws Exception {
        // 既有行为：不是抛异常，是回一个业务码 400 的结果（HTTP 状态码还是 200）
        Reply reply = call(applicant, json(post(BASE + "/submit"), Map.of("customerId", "9")));

        assertEquals(200, reply.status(), "没给类型的提交：HTTP 状态码");
        assertEquals(400, reply.json().path("code").asInt(), "没给类型的提交：业务码");
        assertEquals("审批类型不能为空", reply.json().path("message").asString(), "没给类型的提交：文案");
    }

    @Test
    void approve_withANonNumericExtendDays_isRefused_andTheApprovalIsUntouched() throws Exception {
        assertBusinessError(call(approver, json(post(BASE + "/" + mine + "/approve"), Map.of("extendDays", "abc"))),
                400, 400, null, "延期天数必须是整数", "延期天数不是整数的审批通过");

        assertEquals(1L, count("SELECT COUNT(*) FROM biz_approval WHERE id = ? AND status = 'pending'", mine), "这一张没有被动过");
    }

    @Test
    void approve_bySomeoneWhoHasNoPendingNodeOnIt_isRefused_andTheApprovalIsUntouched() throws Exception {
        assertBusinessError(call(approver, post(BASE + "/" + mine + "/approve")), 400, 400, null, NOT_FOUND, "没有待审节点的人点审批通过");

        assertEquals(1L, count("SELECT COUNT(*) FROM biz_approval WHERE id = ? AND status = 'pending'", mine), "这一张没有被动过");
    }

    @Test
    void transferNode_forANodeThatIsNotOnThisApproval_isRefused() throws Exception {
        assertBusinessError(call(applicant, json(put(BASE + "/" + mine + "/nodes/1/transfer"), Map.of("newApproverId", approver))),
                400, 400, null, "审批节点不存在或不属于该审批单", "转交一个不在这张单上的节点");
    }

    // ==================== 拒绝 ====================

    @Test
    void aUserWithoutThePermissionCode_isDeniedOnAllSevenEndpoints() throws Exception {
        assertDeniedByPermission(call(outsider, get(BASE + "/list")), "没有权限码的人读审批分页");
        assertDeniedByPermission(call(outsider, get(BASE + "/" + theirs)), "没有权限码的人读审批详情");
        assertDeniedByPermission(call(outsider, get(BASE + "/statistics")), "没有权限码的人读审批统计");
        assertDeniedByPermission(call(outsider, json(post(BASE + "/submit"), Map.of("type", "claim"))), "没有权限码的人提交审批");
        assertDeniedByPermission(call(outsider, json(put(BASE + "/" + mine + "/nodes/1/transfer"), Map.of("newApproverId", approver))),
                "没有权限码的人转交节点");
        assertDeniedByPermission(call(outsider, post(BASE + "/" + mine + "/approve")), "没有权限码的人审批通过");
        assertDeniedByPermission(call(outsider, post(BASE + "/" + mine + "/reject")), "没有权限码的人驳回");

        assertEquals(1L, count("SELECT COUNT(*) FROM biz_approval WHERE id = ? AND status = 'pending'", mine), "这一张没有被动过");
    }

    // ==================== 夹具与取数 ====================

    private ApprovalService service() {
        return applicationContext.getBean(ApprovalService.class);
    }
}
