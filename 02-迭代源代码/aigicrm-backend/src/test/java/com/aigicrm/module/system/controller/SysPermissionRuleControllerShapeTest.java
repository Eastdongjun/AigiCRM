package com.aigicrm.module.system.controller;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.ControllerHttpSupport;
import com.aigicrm.architecture.dto.ControllerJsonPins;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.common.BusinessException;
import com.aigicrm.module.system.entity.SysPermissionRule;
import com.aigicrm.module.system.service.SysPermissionRuleService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 权限规则四个接口对外的行为（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210，清控制器之前先钉）。
 * 搬之前，请求体直接读成实体交给服务、服务给的实体原样发出去，新增时四个必填项的校验写在控制器里；
 * 搬之后，请求体读成 Request、经门面转成实体，校验逐字搬进门面。这个文件在两种情况下都原样跑、一个字不改。
 * 完整环境里的那一层另见 {@code SysPermissionRuleControllerFullEnvIT}。
 */
class SysPermissionRuleControllerShapeTest {

    private static final String COLLECTION = "/api/system/rules";

    /** 新增时必填的四项：哪一栏、留空时的文案 */
    private static final List<Blank> REQUIRED = List.of(
            new Blank(SysPermissionRule::setName, "规则名称不能为空"),
            new Blank(SysPermissionRule::setCode, "规则编码不能为空"),
            new Blank(SysPermissionRule::setTargetEntity, "目标实体不能为空"),
            new Blank(SysPermissionRule::setRuleType, "规则类型不能为空"));

    private final SysPermissionRuleService ruleService = mock(SysPermissionRuleService.class);
    private final MockMvc mockMvc =
            ControllerHttpSupport.mockMvc(SysPermissionRuleController.class, Map.of(SysPermissionRuleService.class, ruleService));

    @Test
    void list_isSentExactlyAsTheServiceGivesIt() {
        List<SysPermissionRule> rules = List.of(SampleValues.fill(SysPermissionRule.class), SampleValues.fill(SysPermissionRule.class));
        when(ruleService.list()).thenReturn(rules);

        ControllerJsonPins.assertDataIs(rules, mockMvc, get(COLLECTION), "列表应是服务给的那两个对象");
    }

    @Test
    void list_nothing_staysAsTheServiceGaveIt() {
        when(ruleService.list()).thenReturn(List.of());
        ControllerJsonPins.assertDataIs(List.of(), mockMvc, get(COLLECTION), "服务给空列表时应原样发空列表");

        when(ruleService.list()).thenReturn(null);
        ControllerJsonPins.assertDataIs(null, mockMvc, get(COLLECTION), "服务给 null 时应原样发 null");
    }

    @Test
    void create_handsTheServiceTheBodyReadStraightIntoTheEntity() {
        String body = filledBody();

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(COLLECTION), body);

        ControllerJsonPins.assertEmptySuccess(result, "新建成功、不带数据");
        SysPermissionRule sent = ControllerJsonPins.received(SysPermissionRule.class,
                captor -> verify(ruleService).create(captor.capture()));
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, SysPermissionRule.class), sent,
                "服务应该收到和「把这段请求体直接读成实体」一模一样的对象");
    }

    @Test
    void create_bodyWithAnUnknownField_isIgnored() {
        String body = filledBody().replaceFirst("\\{", "{\"nope\":1,");

        ControllerJsonPins.sendJson(mockMvc, post(COLLECTION), body);

        SysPermissionRule sent = ControllerJsonPins.received(SysPermissionRule.class,
                captor -> verify(ruleService).create(captor.capture()));
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, SysPermissionRule.class), sent,
                "请求体里多出来的字段应被忽略，其余照旧");
    }

    @Test
    void create_withARequiredFieldBlank_isRejectedBeforeReachingTheService() {
        for (Blank required : REQUIRED) {
            for (String value : List.of("", " ")) {
                SysPermissionRule rule = SampleValues.fill(SysPermissionRule.class);
                required.set().accept(rule, value);

                MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(COLLECTION), AppJson.text(rule));

                ControllerJsonPins.assertRejected(result, required.message());
            }
        }
        verifyNoInteractions(ruleService);
    }

    @Test
    void create_withARequiredFieldMissing_altogether_isRejectedToo() {
        MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(COLLECTION), "{\"code\":\"r1\"}");

        ControllerJsonPins.assertRejected(result, "规则名称不能为空");
        verifyNoInteractions(ruleService);
    }

    @Test
    void create_noBody_isRejectedBeforeReachingTheService() {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, post(COLLECTION));

        assertEquals(400, result.getResponse().getStatus());
        verifyNoInteractions(ruleService);
    }

    @Test
    void create_whenTheServiceRefuses_isSentAsTheExceptionHandlerRendersIt() {
        // 编码唯一的校验在服务里；控制器不吞异常、不另包装
        doThrow(new BusinessException("规则编码已存在")).when(ruleService).create(any());

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(COLLECTION), filledBody());

        ControllerJsonPins.assertRejected(result, "规则编码已存在");
    }

    @Test
    void update_takesTheIdFromThePath_andEverythingElseFromTheBody() {
        String body = filledBody();
        SysPermissionRule expected = ControllerJsonPins.read(body, SysPermissionRule.class);
        expected.setId(42L);

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(COLLECTION + "/42"), body);

        ControllerJsonPins.assertEmptySuccess(result, "编辑成功、不带数据");
        SysPermissionRule sent = ControllerJsonPins.received(SysPermissionRule.class,
                captor -> verify(ruleService).update(captor.capture()));
        ControllerJsonPins.assertSameJson(expected, sent, "编号取路径上的，其余取请求体的");
    }

    @Test
    void update_doesNotValidateHere_aBlankNameGoesToTheService() {
        // 既有行为：只有新增校验必填项，编辑不校验，原样交给服务
        SysPermissionRule rule = SampleValues.empty(SysPermissionRule.class);
        rule.setName(" ");

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(COLLECTION + "/42"), AppJson.text(rule));

        assertEquals(200, result.getResponse().getStatus());
        SysPermissionRule sent = ControllerJsonPins.received(SysPermissionRule.class,
                captor -> verify(ruleService).update(captor.capture()));
        assertEquals(" ", sent.getName());
        assertEquals(Long.valueOf(42L), sent.getId());
    }

    @Test
    void delete_passesTheIdThrough_andRepliesWithAnEmptySuccess() {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, delete(COLLECTION + "/42"));

        ControllerJsonPins.assertEmptySuccess(result, "删除成功、不带数据");
        verify(ruleService).delete(42L);
    }

    private static String filledBody() {
        return AppJson.text(SampleValues.fill(SysPermissionRule.class));
    }

    /** 一栏必填项：怎么设它、留空时的文案 */
    private record Blank(BiConsumer<SysPermissionRule, String> set, String message) {
    }
}
