package com.aigicrm.module.system.controller;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.ControllerHttpSupport;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.common.Result;
import com.aigicrm.module.system.entity.SysGroup;
import com.aigicrm.module.system.service.SysGroupService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 集团四个接口对外的行为（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210，清控制器之前先钉）。
 * 搬之前，请求体直接读成实体交给服务、服务给的实体原样发出去；搬之后，请求体读成 Request、经门面转成实体，
 * 出参经门面转成 Response。这个文件在两种情况下都原样跑、一个字不改：
 * 服务收到的实体、发出去的 JSON、被拒绝时的响应，都必须和搬之前一模一样。
 */
class SysGroupControllerShapeTest {

    private static final String NAME_REQUIRED = "集团名称不能为空";
    private static final String CODE_REQUIRED = "集团编码不能为空";
    private static final String COLLECTION = "/api/system/groups";

    private final SysGroupService groupService = mock(SysGroupService.class);
    private final MockMvc mockMvc =
            ControllerHttpSupport.mockMvc(SysGroupController.class, Map.of(SysGroupService.class, groupService));

    @Test
    void list_isSentExactlyAsTheServiceGivesIt() {
        List<SysGroup> groups = List.of(SampleValues.fill(SysGroup.class), SampleValues.fill(SysGroup.class));
        when(groupService.list()).thenReturn(groups);
        JsonNode expected = AppJson.tree(groups);

        assertEquals(expected, ControllerHttpSupport.data(mockMvc, MockMvcRequestBuilders.get(COLLECTION)));
    }

    @Test
    void list_nothing_staysAsTheServiceGaveIt() {
        when(groupService.list()).thenReturn(List.of());
        assertEquals(AppJson.tree(List.of()), ControllerHttpSupport.data(mockMvc, MockMvcRequestBuilders.get(COLLECTION)));

        when(groupService.list()).thenReturn(null);
        assertEquals(AppJson.tree(null), ControllerHttpSupport.data(mockMvc, MockMvcRequestBuilders.get(COLLECTION)));
    }

    @Test
    void create_handsTheServiceTheSameEntityAsReadingTheBodyStraight() {
        String body = AppJson.text(SampleValues.fill(SysGroup.class));

        assertEquals(200, postJson(body).getResponse().getStatus());

        assertEquals(AppJson.tree(read(body)), AppJson.tree(capturedCreate()),
                "服务应该收到和「把这段请求体直接读成实体」一模一样的对象");
    }

    @Test
    void create_bodyWithAnUnknownField_itIsIgnored() {
        String body = AppJson.text(SampleValues.fill(SysGroup.class)).replaceFirst("\\{", "{\"nope\":1,");
        JsonNode expected = AppJson.tree(read(body));

        postJson(body);

        assertEquals(expected, AppJson.tree(capturedCreate()));
    }

    @Test
    void create_blankName_isRejectedWith400() {
        List<String> bodies = List.of("{\"groupCode\":\"G1\",\"groupName\":\"  \"}",
                "{\"groupCode\":\"G1\"}", "{\"groupCode\":\"G1\",\"groupName\":\"\"}");
        for (String body : bodies) {
            assertRejected(postJson(body), NAME_REQUIRED);
        }
        verifyNoInteractions(groupService);
    }

    @Test
    void create_blankCode_isRejectedWith400() {
        List<String> bodies = List.of("{\"groupName\":\"甲\",\"groupCode\":\" \"}", "{\"groupName\":\"甲\"}");
        for (String body : bodies) {
            assertRejected(postJson(body), CODE_REQUIRED);
        }
        verifyNoInteractions(groupService);
    }

    @Test
    void create_noBody_isRejectedBeforeReachingTheService() {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, MockMvcRequestBuilders.post(COLLECTION));

        assertEquals(400, result.getResponse().getStatus());
        verifyNoInteractions(groupService);
    }

    @Test
    void update_takesTheIdFromThePath_andEverythingElseFromTheBody() {
        String body = AppJson.text(SampleValues.fill(SysGroup.class));
        SysGroup expected = read(body);
        expected.setId(42L);

        MvcResult result = ControllerHttpSupport.perform(mockMvc,
                MockMvcRequestBuilders.put(COLLECTION + "/42").contentType(MediaType.APPLICATION_JSON).content(body));

        assertEquals(200, result.getResponse().getStatus());
        assertEquals(AppJson.tree(expected), AppJson.tree(capturedUpdate()));
    }

    @Test
    void update_doesNotValidateHere_aBlankNameGoesToTheService() {
        // 既有行为：只有新增校验名称和编码，编辑不校验，原样交给服务
        String body = "{\"groupCode\":\"G1\",\"groupName\":\" \"}";

        assertEquals(200, ControllerHttpSupport.perform(mockMvc,
                MockMvcRequestBuilders.put(COLLECTION + "/42").contentType(MediaType.APPLICATION_JSON).content(body))
                .getResponse().getStatus());

        assertEquals(" ", capturedUpdate().getGroupName());
        assertEquals(Long.valueOf(42L), capturedUpdate().getId());
    }

    @Test
    void delete_passesTheIdThrough_andRepliesWithAnEmptySuccess() {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, MockMvcRequestBuilders.delete(COLLECTION + "/42"));

        assertEquals(200, result.getResponse().getStatus());
        assertEquals(AppJson.tree(Result.ok()), readJson(ControllerHttpSupport.text(result)));
        verify(groupService).delete(42L);
    }

    private MvcResult postJson(String body) {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.post(COLLECTION)
                .contentType(MediaType.APPLICATION_JSON).content(body);
        return ControllerHttpSupport.perform(mockMvc, request);
    }

    private SysGroup read(String body) {
        return AppJson.mapper().readValue(body, SysGroup.class);
    }

    private SysGroup capturedCreate() {
        ArgumentCaptor<SysGroup> captor = ArgumentCaptor.forClass(SysGroup.class);
        verify(groupService).create(captor.capture());
        return captor.getValue();
    }

    private SysGroup capturedUpdate() {
        ArgumentCaptor<SysGroup> captor = ArgumentCaptor.forClass(SysGroup.class);
        verify(groupService).update(captor.capture());
        return captor.getValue();
    }

    /** 被业务校验拒绝时，响应应该和搬之前一样：HTTP 400、code 400、同一条文案 */
    private static void assertRejected(MvcResult result, String message) {
        assertEquals(400, result.getResponse().getStatus());
        JsonNode body = readJson(ControllerHttpSupport.text(result));
        assertEquals(400, body.get("code").asInt());
        assertEquals(message, body.get("message").asString());
    }

    private static JsonNode readJson(String json) {
        return AppJson.mapper().readValue(json, JsonNode.class);
    }
}
