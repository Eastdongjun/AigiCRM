package com.aigicrm.module.approval.service;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.DtoShapeChecks;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.module.approval.dto.ApprovalConfigRequest;
import com.aigicrm.module.approval.dto.ApprovalConfigResponse;
import com.aigicrm.module.approval.entity.BizApprovalConfig;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 审批配置门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。接口级的钉比的是发出去的 JSON 和服务收到的实体，
 * 这里补上 JSON 看不出来的那一条：发出去的都是转过的，不是「类型强转一下、里面还是实体」。
 */
class ApprovalConfigFacadeTest {

    private final ApprovalConfigService configService = mock(ApprovalConfigService.class);
    private final ApprovalConfigFacade facade = new ApprovalConfigFacade(configService);

    @Test
    void list_convertsEveryItem_nothingOfTheEntityIsLeft() {
        List<BizApprovalConfig> configs = List.of(SampleValues.fill(BizApprovalConfig.class));
        when(configService.list()).thenReturn(configs);

        List<ApprovalConfigResponse> converted = facade.list();

        assertNotSame(configs, converted);
        assertEquals(AppJson.tree(configs), AppJson.tree(converted));
        DtoShapeChecks.assertNoEntityInside(converted, BizApprovalConfig.class);
    }

    @Test
    void list_nothingFromTheService_staysNull() {
        when(configService.list()).thenReturn(null);

        assertNull(facade.list());
    }

    @Test
    void create_handsOverTheRequestReadAsAnEntity_andConvertsWhatTheServiceGivesBack() {
        ApprovalConfigRequest request = AppJson.mapper()
                .readValue(AppJson.text(SampleValues.fill(BizApprovalConfig.class)), ApprovalConfigRequest.class);
        BizApprovalConfig stored = AppJson.mapper().readValue(AppJson.text(request), BizApprovalConfig.class);
        stored.setId(99L);
        when(configService.create(any())).thenReturn(stored);

        ApprovalConfigResponse response = facade.create(request);

        ArgumentCaptor<BizApprovalConfig> captor = ArgumentCaptor.forClass(BizApprovalConfig.class);
        verify(configService).create(captor.capture());
        assertEquals(AppJson.tree(request), AppJson.tree(captor.getValue()), "交给服务的应是请求体那一段读成的实体");
        assertEquals(AppJson.tree(stored), AppJson.tree(response), "发回去的应是服务给回来的那一行");
        DtoShapeChecks.assertNoEntityInside(response, BizApprovalConfig.class);
    }

    @Test
    void update_convertsFirst_thenOverridesTheIdWithTheOneFromThePath() {
        ApprovalConfigRequest request = AppJson.mapper()
                .readValue(AppJson.text(SampleValues.fill(BizApprovalConfig.class)), ApprovalConfigRequest.class);
        BizApprovalConfig expected = AppJson.mapper().readValue(AppJson.text(request), BizApprovalConfig.class);
        expected.setId(42L);

        facade.update(42L, request);

        ArgumentCaptor<BizApprovalConfig> captor = ArgumentCaptor.forClass(BizApprovalConfig.class);
        verify(configService).update(captor.capture());
        assertEquals(AppJson.tree(expected), AppJson.tree(captor.getValue()));
    }

    @Test
    void delete_passesTheIdThrough() {
        facade.delete(42L);

        verify(configService).delete(42L);
    }
}
