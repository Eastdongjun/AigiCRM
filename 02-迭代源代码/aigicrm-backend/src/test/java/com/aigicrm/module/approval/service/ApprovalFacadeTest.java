package com.aigicrm.module.approval.service;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.DtoShapeChecks;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.module.approval.dto.ApprovalResponse;
import com.aigicrm.module.approval.entity.BizApproval;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 审批门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210，高风险批）。接口级的钉比的是发出去的 JSON，
 * 这里补上 JSON 看不出来的那一条：发出去的都是转过的，不是「类型强转一下、里面还是实体」；页码、总数照服务给的原样留着。
 */
class ApprovalFacadeTest {

    private final ApprovalService approvalService = mock(ApprovalService.class);
    private final ApprovalFacade facade = new ApprovalFacade(approvalService);

    @Test
    void page_passesTheSevenParametersThrough_convertsEveryRecord_andKeepsThePageItself() {
        Page<BizApproval> page = new Page<>(2, 10, 11);
        page.setRecords(List.of(filled(7L), filled(8L)));
        when(approvalService.page(2, 10, "mine", "claim", "甲", 5L, 3L)).thenReturn(page);
        // 先记下服务给的那一页长什么样：门面转完之后，这个分页对象里的记录就已经被换成出参了
        JsonNode expected = AppJson.tree(page);

        IPage<ApprovalResponse> converted = facade.page(2, 10, "mine", "claim", "甲", 5L, 3L);

        verify(approvalService).page(2, 10, "mine", "claim", "甲", 5L, 3L);
        DtoShapeChecks.assertNoEntityInside(converted, BizApproval.class);
        assertEquals(expected, AppJson.tree(converted), "分页对象本身和每一条记录都应和服务给的一样");
    }

    @Test
    void page_whenTheServiceGivesNothing_isNull() {
        assertNull(facade.page(1, 15, "all", null, null, 5L, null), "服务没给分页对象时门面也回 null");
    }

    @Test
    void toResponse_carriesTheNamesAndTheFlagTheServiceFilled_andIsNullForNull() {
        BizApproval approval = SampleValues.fill(BizApproval.class);
        approval.setApplicantName("IT夹具-申请人");
        approval.setCustomerName("IT夹具-客户");
        approval.setCurrentApprover(true);

        ApprovalResponse converted = ApprovalFacade.toResponse(approval);

        DtoShapeChecks.assertNoEntityInside(converted, BizApproval.class);
        assertEquals(AppJson.tree(approval), AppJson.tree(converted), "转出来的出参和服务给的那一张单子应一模一样");
        assertEquals(Boolean.TRUE, converted.getCurrentApprover(), "不入库的「当前该不该我审」也要带过去");
        assertNull(ApprovalFacade.toResponse(null), "null 进 null 出");
    }

    private static BizApproval filled(long id) {
        BizApproval approval = SampleValues.fill(BizApproval.class);
        approval.setId(id);
        return approval;
    }
}
