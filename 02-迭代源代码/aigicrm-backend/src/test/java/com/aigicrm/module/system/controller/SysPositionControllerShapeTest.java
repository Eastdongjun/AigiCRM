package com.aigicrm.module.system.controller;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.ControllerHttpSupport;
import com.aigicrm.architecture.dto.ControllerJsonPins;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.module.system.entity.SysPermissionRule;
import com.aigicrm.module.system.entity.SysPosition;
import com.aigicrm.module.system.service.SysPositionService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 岗位八个接口对外的行为（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210，清控制器之前先钉）：岗位的增改删查，加「岗位—规则」「用户—岗位」两组绑定。
 * 搬之前，请求体直接读成实体交给服务、服务给的实体原样发出去（不入库的 ruleIds 一栏也在 JSON 里），
 * 「指派带规则的岗位要 system:user:assign」这条校验写在控制器里；搬之后，请求体读成 Request、经门面转成实体，校验逐字搬进门面。
 * 这个文件在两种情况下都原样跑、一个字不改。完整环境里的那一层另见 {@code SysPositionControllerFullEnvIT}。
 */
class SysPositionControllerShapeTest {

    private static final String COLLECTION = "/api/system/positions";
    private static final String ASSIGN = "system:user:assign";

    private final SysPositionService positionService = mock(SysPositionService.class);
    private final MockMvc mockMvc =
            ControllerHttpSupport.mockMvc(SysPositionController.class, Map.of(SysPositionService.class, positionService));

    // ==================== 岗位本身 ====================

    @Test
    void list_isSentExactlyAsTheServiceGivesIt() {
        List<SysPosition> positions = List.of(SampleValues.fill(SysPosition.class), SampleValues.fill(SysPosition.class));
        when(positionService.list()).thenReturn(positions);

        ControllerJsonPins.assertDataIs(positions, mockMvc, get(COLLECTION), "列表应是服务给的那两个对象");
    }

    @Test
    void list_nothing_staysAsTheServiceGaveIt() {
        when(positionService.list()).thenReturn(List.of());
        ControllerJsonPins.assertDataIs(List.of(), mockMvc, get(COLLECTION), "服务给空列表时应原样发空列表");

        when(positionService.list()).thenReturn(null);
        ControllerJsonPins.assertDataIs(null, mockMvc, get(COLLECTION), "服务给 null 时应原样发 null");
    }

    @Test
    void create_handsTheServiceTheBodyReadStraightIntoTheEntity() {
        String body = filledBody();

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(COLLECTION), body);

        ControllerJsonPins.assertEmptySuccess(result, "新建成功、不带数据");
        SysPosition sent = ControllerJsonPins.received(SysPosition.class, captor -> verify(positionService).create(captor.capture()));
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, SysPosition.class), sent,
                "服务应该收到和「把这段请求体直接读成实体」一模一样的对象");
    }

    @Test
    void create_bodyWithAnUnknownField_isIgnored() {
        String body = filledBody().replaceFirst("\\{", "{\"nope\":1,");

        ControllerJsonPins.sendJson(mockMvc, post(COLLECTION), body);

        SysPosition sent = ControllerJsonPins.received(SysPosition.class, captor -> verify(positionService).create(captor.capture()));
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, SysPosition.class), sent, "请求体里多出来的字段应被忽略，其余照旧");
    }

    @Test
    void create_withTheNameBlank_isRejectedBeforeReachingTheService() {
        List<String> bodies = List.of("{\"code\":\"p1\",\"name\":\" \"}", "{\"code\":\"p1\"}", "{\"code\":\"p1\",\"name\":\"\"}");
        for (String body : bodies) {
            ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, post(COLLECTION), body), "岗位名称不能为空");
        }
        verifyNoInteractions(positionService);
    }

    @Test
    void create_withTheCodeBlank_isRejectedBeforeReachingTheService() {
        List<String> bodies = List.of("{\"name\":\"甲\",\"code\":\" \"}", "{\"name\":\"甲\"}");
        for (String body : bodies) {
            ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, post(COLLECTION), body), "岗位编码不能为空");
        }
        verifyNoInteractions(positionService);
    }

    @Test
    void create_noBody_isRejectedBeforeReachingTheService() {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, post(COLLECTION));

        assertEquals(400, result.getResponse().getStatus());
        verifyNoInteractions(positionService);
    }

    @Test
    void update_takesTheIdFromThePath_andEverythingElseFromTheBody() {
        String body = filledBody();
        SysPosition expected = ControllerJsonPins.read(body, SysPosition.class);
        expected.setId(42L);

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(COLLECTION + "/42"), body);

        ControllerJsonPins.assertEmptySuccess(result, "编辑成功、不带数据");
        SysPosition sent = ControllerJsonPins.received(SysPosition.class, captor -> verify(positionService).update(captor.capture()));
        ControllerJsonPins.assertSameJson(expected, sent, "编号取路径上的，其余取请求体的（带了 ruleIds 就照原样交给服务重建绑定）");
    }

    @Test
    void delete_passesTheIdThrough_andRepliesWithAnEmptySuccess() {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, delete(COLLECTION + "/42"));

        ControllerJsonPins.assertEmptySuccess(result, "删除成功、不带数据");
        verify(positionService).delete(42L);
    }

    // ==================== 岗位—规则 ====================

    @Test
    void getRules_isSentExactlyAsTheServiceGivesIt() {
        List<SysPermissionRule> rules = List.of(SampleValues.fill(SysPermissionRule.class));
        when(positionService.getRules(7L)).thenReturn(rules);

        ControllerJsonPins.assertDataIs(rules, mockMvc, get(COLLECTION + "/7/rules"), "岗位的规则应是服务给的那一列");
    }

    @Test
    void updateRules_passesThePositionIdAndTheRuleIdsThrough() {
        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(COLLECTION + "/7/rules"), "{\"ruleIds\":[1,2]}");

        ControllerJsonPins.assertEmptySuccess(result, "保存成功、不带数据");
        verify(positionService).saveRules(7L, List.of(1L, 2L));
    }

    @Test
    void updateRules_withoutRuleIds_handsNullToTheService() {
        // 既有行为：请求体里没有 ruleIds 就是 null，由服务当成「清空」
        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(COLLECTION + "/7/rules"), "{}");

        ControllerJsonPins.assertEmptySuccess(result, "保存成功、不带数据");
        verify(positionService).saveRules(7L, null);
    }

    // ==================== 用户—岗位 ====================

    @Test
    void getUserPositions_isSentExactlyAsTheServiceGivesIt() {
        List<SysPosition> positions = List.of(SampleValues.fill(SysPosition.class));
        when(positionService.getUserPositions(9L)).thenReturn(positions);

        ControllerJsonPins.assertDataIs(positions, mockMvc, get(COLLECTION + "/users/9"), "这个人的岗位应是服务给的那一列");
    }

    @Test
    void assignUserPositions_withoutTheAssignCode_positionsWithoutRulesGoThrough() {
        // 没有登录身份（也就没有 system:user:assign）：岗位不带规则时照常指派
        when(positionService.getRules(3L)).thenReturn(List.of());
        when(positionService.getRules(5L)).thenReturn(List.of());

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(COLLECTION + "/users/9"), "{\"positionIds\":[3,5]}");

        ControllerJsonPins.assertEmptySuccess(result, "指派成功、不带数据");
        verify(positionService).assignUserPositions(9L, List.of(3L, 5L));
    }

    @Test
    void assignUserPositions_withoutTheAssignCode_aRuleCarryingPositionIsRefused() {
        when(positionService.getRules(3L)).thenReturn(List.of());
        when(positionService.getRules(5L)).thenReturn(List.of(new SysPermissionRule()));

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(COLLECTION + "/users/9"), "{\"positionIds\":[3,5]}");

        ControllerJsonPins.assertRefused(result, 403, "无权指派携带权限规则的岗位");
        verify(positionService, never()).assignUserPositions(org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyList());
    }

    @Test
    void assignUserPositions_withTheAssignCode_ruleCarryingPositionsGoThrough() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("钉里的调用人", "n/a",
                List.of(new SimpleGrantedAuthority(ASSIGN))));
        try {
            when(positionService.getRules(5L)).thenReturn(List.of(new SysPermissionRule()));

            MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(COLLECTION + "/users/9"), "{\"positionIds\":[5]}");

            ControllerJsonPins.assertEmptySuccess(result, "有 system:user:assign 的人指派成功、不带数据");
            verify(positionService).assignUserPositions(9L, List.of(5L));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void assignUserPositions_withAnEmptyList_clearsTheUsersPositionsWithAnEmptyList() {
        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(COLLECTION + "/users/9"), "{\"positionIds\":[]}");

        ControllerJsonPins.assertEmptySuccess(result, "清空成功、不带数据");
        verify(positionService).assignUserPositions(9L, List.of());
    }

    @Test
    void assignUserPositions_withNoPositionIdsAtAll_clearsTheUsersPositionsWithNull() {
        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(COLLECTION + "/users/9"), "{}");

        ControllerJsonPins.assertEmptySuccess(result, "清空成功、不带数据");
        verify(positionService).assignUserPositions(9L, null);
    }

    private static String filledBody() {
        return AppJson.text(SampleValues.fill(SysPosition.class));
    }
}
