package com.aigicrm.module.approval.controller;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.ControllerHttpSupport;
import com.aigicrm.architecture.dto.ControllerJsonPins;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.common.BusinessException;
import com.aigicrm.module.approval.entity.BizApprovalConfig;
import com.aigicrm.module.approval.service.ApprovalConfigService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 审批流程配置四个接口对外的行为（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210，清控制器之前先钉）。
 * 搬之前，请求体直接读成实体交给服务、服务给的实体原样发出去；搬之后，请求体读成 Request、经门面转成实体，
 * 出参经门面转成 Response。这个文件在两种情况下都原样跑、一个字不改：
 * 服务收到的实体、发出去的 JSON、被拒绝时的响应，都必须和搬之前一模一样。
 * 完整环境里的那一层（权限码、守卫、操作日志、库里那一行）另见 {@code ApprovalConfigControllerFullEnvIT}。
 */
class ApprovalConfigControllerShapeTest {

    private static final String COLLECTION = "/api/approval/config";
    private static final String LIST = COLLECTION + "/list";

    private final ApprovalConfigService configService = mock(ApprovalConfigService.class);
    private final MockMvc mockMvc =
            ControllerHttpSupport.mockMvc(ApprovalConfigController.class, Map.of(ApprovalConfigService.class, configService));

    @Test
    void list_isSentExactlyAsTheServiceGivesIt() {
        List<BizApprovalConfig> configs = List.of(SampleValues.fill(BizApprovalConfig.class), SampleValues.fill(BizApprovalConfig.class));
        when(configService.list()).thenReturn(configs);

        ControllerJsonPins.assertDataIs(configs, mockMvc, get(LIST), "列表应是服务给的那两个对象");
    }

    @Test
    void list_nothing_staysAsTheServiceGaveIt() {
        when(configService.list()).thenReturn(List.of());
        ControllerJsonPins.assertDataIs(List.of(), mockMvc, get(LIST), "服务给空列表时应原样发空列表");

        when(configService.list()).thenReturn(null);
        ControllerJsonPins.assertDataIs(null, mockMvc, get(LIST), "服务给 null 时应原样发 null");
    }

    @Test
    void create_handsTheServiceTheBodyReadStraightIntoTheEntity() {
        String body = filledBody();

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(COLLECTION), body);

        assertEquals(200, result.getResponse().getStatus());
        BizApprovalConfig sent = ControllerJsonPins.received(BizApprovalConfig.class,
                captor -> verify(configService).create(captor.capture()));
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, BizApprovalConfig.class), sent,
                "服务应该收到和「把这段请求体直接读成实体」一模一样的对象");
    }

    @Test
    void create_sendsBackWhatTheServiceReturns() {
        BizApprovalConfig created = SampleValues.fill(BizApprovalConfig.class);
        created.setId(77L);
        when(configService.create(any())).thenReturn(created);

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(COLLECTION), "{}");

        ControllerJsonPins.assertDataIs(created, result, "新建之后发回去的应是服务返回的那个对象");
    }

    @Test
    void create_bodyWithAnUnknownField_isIgnored() {
        String body = filledBody().replaceFirst("\\{", "{\"nope\":1,");

        ControllerJsonPins.sendJson(mockMvc, post(COLLECTION), body);

        BizApprovalConfig sent = ControllerJsonPins.received(BizApprovalConfig.class,
                captor -> verify(configService).create(captor.capture()));
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, BizApprovalConfig.class), sent,
                "请求体里多出来的字段应被忽略，其余照旧");
    }

    @Test
    void create_noBody_isRejectedBeforeReachingTheService() {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, post(COLLECTION));

        assertEquals(400, result.getResponse().getStatus());
        verifyNoInteractions(configService);
    }

    @Test
    void create_whenTheServiceRefuses_isSentAsTheExceptionHandlerRendersIt() {
        // 流程类型的校验在服务里；控制器不吞异常、不另包装
        when(configService.create(any())).thenThrow(new BusinessException("流程类型仅支持: claim/transfer"));

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(COLLECTION), "{}");

        ControllerJsonPins.assertRejected(result, "流程类型仅支持: claim/transfer");
    }

    @Test
    void update_takesTheIdFromThePath_andEverythingElseFromTheBody() {
        String body = filledBody();
        BizApprovalConfig expected = ControllerJsonPins.read(body, BizApprovalConfig.class);
        expected.setId(42L);

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(COLLECTION + "/42"), body);

        ControllerJsonPins.assertEmptySuccess(result, "编辑成功、不带数据");
        BizApprovalConfig sent = ControllerJsonPins.received(BizApprovalConfig.class,
                captor -> verify(configService).update(captor.capture()));
        ControllerJsonPins.assertSameJson(expected, sent, "编号取路径上的，其余取请求体的");
    }

    @Test
    void delete_passesTheIdThrough_andRepliesWithAnEmptySuccess() {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, delete(COLLECTION + "/42"));

        ControllerJsonPins.assertEmptySuccess(result, "删除成功、不带数据");
        verify(configService).delete(42L);
    }

    private static String filledBody() {
        return AppJson.text(SampleValues.fill(BizApprovalConfig.class));
    }
}
