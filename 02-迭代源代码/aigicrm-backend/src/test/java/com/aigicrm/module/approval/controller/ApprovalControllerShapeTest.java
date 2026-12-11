package com.aigicrm.module.approval.controller;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.ControllerHttpSupport;
import com.aigicrm.architecture.dto.ControllerJsonPins;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.common.Result;
import com.aigicrm.module.approval.entity.BizApproval;
import com.aigicrm.module.approval.service.ApprovalService;
import com.aigicrm.security.SecurityUtils;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 审批控制器七个接口对外的行为（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批，清控制器之前先钉）。
 * 搬之前，分页把实体原样发出去，其余六个接口的入参出参本来就是 Map / 基本类型；
 * 搬之后，分页的记录经门面转成 Response。这个文件在两种情况下都原样跑、一个字不改——
 * 其余六个一并钉住，是为了证明搬的时候它们一行没变。
 * 「当前是谁」取自 {@link SecurityUtils}，这里用静态替身给定。完整环境里的那一层另见 {@code ApprovalControllerFullEnvIT}。
 */
class ApprovalControllerShapeTest {

    private static final String BASE = "/api/approval";
    private static final long ME = 5L;

    private final ApprovalService approvalService = mock(ApprovalService.class);
    private final MockMvc mockMvc = ControllerHttpSupport.mockMvc(ApprovalController.class, Map.of(ApprovalService.class, approvalService));

    // ==================== 读 ====================

    @Test
    void page_withoutParameters_usesTheRecordedDefaults() {
        Page<BizApproval> page = pageOf();
        when(approvalService.page(1, 15, "all", null, null, ME, null)).thenReturn(page);

        runAsCurrentUser(() -> ControllerJsonPins.assertDataIs(page, mockMvc, get(BASE + "/list"), "不带参数时应是第 1 页、每页 15 条、全部页签"));
    }

    @Test
    void page_passesTheSevenParametersThrough_includingTheCurrentUser_andSendsBackTheServicePage() {
        Page<BizApproval> page = pageOf();
        when(approvalService.page(2, 10, "mine", "claim", "甲", ME, 3L)).thenReturn(page);
        // 先记下服务给的那一页长什么样：控制器转完之后，这个分页对象里的记录已经被换成出参了（分页对象是原地转的）
        JsonNode expected = AppJson.tree(page);

        MvcResult result = asCurrentUser(() -> ControllerHttpSupport.perform(mockMvc, get(BASE + "/list").param("current", "2").param("size", "10")
                .param("tab", "mine").param("type", "claim").param("keyword", "甲").param("deptId", "3")));

        assertEquals(expected, ControllerJsonPins.json(result).get("data"), "分页应是服务给的那一份");
    }

    @Test
    void detail_passesTheIdAndTheCurrentUser_andSendsBackWhatTheServiceGives() {
        Map<String, Object> detail = Map.of("approvalCode", "AP-1", "nodes", List.of(Map.of("nodeId", 1)));
        when(approvalService.detail(7L, ME)).thenReturn(detail);

        runAsCurrentUser(() -> ControllerJsonPins.assertDataIs(detail, mockMvc, get(BASE + "/7"), "详情应是服务给的那一份"));
    }

    @Test
    void statistics_passesTheCurrentUser_andSendsBackWhatTheServiceGives() {
        Map<String, Long> statistics = Map.of("pending", 2L, "approved", 1L);
        when(approvalService.statistics(ME)).thenReturn(statistics);

        runAsCurrentUser(() -> ControllerJsonPins.assertDataIs(statistics, mockMvc, get(BASE + "/statistics"), "统计应是服务给的那一份"));
    }

    // ==================== 写：提交、转交 ====================

    @Test
    void submit_passesTheTypeTheCustomerTheActionAndTheExtraDataToTheService() {
        String body = "{\"type\":\"claim\",\"customerId\":\"9\",\"actionAfterApprove\":\"执行\",\"extraData\":\"{\\\"a\\\":1}\"}";

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(BASE + "/submit"), body);

        ControllerJsonPins.assertEmptySuccess(result, "提交成功、不带数据");
        verify(approvalService).submit("claim", 9L, "执行", "{\"a\":1}");
    }

    @Test
    void submit_acceptsTheOldKeyNameForTheType_andLeavesTheRestNull() {
        // 既有行为：类型也可以用旧键名 approvalType 传；其余没给的都是 null
        ControllerJsonPins.sendJson(mockMvc, post(BASE + "/submit"), "{\"approvalType\":\"extend\"}");

        verify(approvalService).submit("extend", null, null, null);
    }

    @Test
    void submit_withoutAType_isAnErrorResult_andTheServiceIsNotCalled() {
        // 既有行为：这个校验不是抛异常，是直接回一个业务码 400 的结果（HTTP 状态码还是 200）
        MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(BASE + "/submit"), "{\"customerId\":\"9\"}");

        assertEquals(200, result.getResponse().getStatus(), "HTTP 状态码");
        ControllerJsonPins.assertSameJson(Result.error(400, "审批类型不能为空"), ControllerJsonPins.json(result), "没给类型的提交");
        verifyNoInteractions(approvalService);
    }

    @Test
    void transferNode_passesTheThreeIdsThrough() {
        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(BASE + "/1/nodes/2/transfer"), "{\"newApproverId\":8}");

        ControllerJsonPins.assertEmptySuccess(result, "转交成功、不带数据");
        verify(approvalService).transferNode(1L, 2L, 8L);
    }

    @Test
    void transferNode_withoutANewApprover_passesNull() {
        // 既有行为：控制器不校验，交给服务去拒
        ControllerJsonPins.sendJson(mockMvc, put(BASE + "/1/nodes/2/transfer"), "{}");

        verify(approvalService).transferNode(1L, 2L, null);
    }

    // ==================== 写：审批通过、驳回 ====================

    @Test
    void approve_passesTheComment_andTheParsedExtendDays() {
        MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(BASE + "/7/approve"), "{\"comment\":\"同意\",\"extendDays\":\" 3 \"}");

        ControllerJsonPins.assertEmptySuccess(result, "审批成功、不带数据");
        verify(approvalService).approve(7L, "同意", 3);
    }

    @Test
    void approve_withoutABody_passesNulls() {
        ControllerJsonPins.assertEmptySuccess(ControllerHttpSupport.perform(mockMvc, post(BASE + "/7/approve")), "没有请求体的审批");

        verify(approvalService).approve(7L, null, null);
    }

    @Test
    void approve_withABlankExtendDays_passesNull() {
        ControllerJsonPins.sendJson(mockMvc, post(BASE + "/7/approve"), "{\"extendDays\":\"   \"}");

        verify(approvalService).approve(7L, null, null);
    }

    @Test
    void approve_withANonNumericExtendDays_isRejectedBeforeReachingTheService() {
        ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, post(BASE + "/7/approve"), "{\"extendDays\":\"abc\"}"),
                "延期天数必须是整数");

        verifyNoInteractions(approvalService);
    }

    @Test
    void reject_passesTheComment() {
        MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(BASE + "/7/reject"), "{\"comment\":\"不同意\"}");

        ControllerJsonPins.assertEmptySuccess(result, "驳回成功、不带数据");
        verify(approvalService).reject(7L, "不同意");
    }

    @Test
    void reject_withoutABody_passesNull() {
        ControllerJsonPins.assertEmptySuccess(ControllerHttpSupport.perform(mockMvc, post(BASE + "/7/reject")), "没有请求体的驳回");

        verify(approvalService).reject(7L, null);
    }

    // ==================== 辅助 ====================

    private static Page<BizApproval> pageOf() {
        Page<BizApproval> page = new Page<>(2, 10, 11);
        page.setRecords(List.of(filled(7L), filled(8L)));
        return page;
    }

    private static BizApproval filled(long id) {
        BizApproval approval = SampleValues.fill(BizApproval.class);
        approval.setId(id);
        return approval;
    }

    /** 以「当前是 5 号」的身份跑一段、拿回一个结果（取当前人走的是静态方法） */
    private static <T> T asCurrentUser(Supplier<T> action) {
        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::getCurrentUserId).thenReturn(ME);
            return action.get();
        }
    }

    /** 同上，不返回东西的写法 */
    private static void runAsCurrentUser(Runnable action) {
        asCurrentUser(() -> {
            action.run();
            return null;
        });
    }
}
