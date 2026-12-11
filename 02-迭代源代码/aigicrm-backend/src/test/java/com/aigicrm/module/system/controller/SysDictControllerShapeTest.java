package com.aigicrm.module.system.controller;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.ControllerHttpSupport;
import com.aigicrm.architecture.dto.ControllerJsonPins;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.module.system.entity.SysDictData;
import com.aigicrm.module.system.entity.SysDictType;
import com.aigicrm.module.system.service.SysDictService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 字典十个接口对外的行为（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210，清控制器之前先钉）：字典类型的增改删查、模块下拉、字典数据的增改删查。
 * 搬之前，请求体直接读成实体交给服务、服务给的实体原样发出去，必填项的校验写在控制器里；
 * 搬之后，请求体读成 Request、经门面转成实体，校验逐字搬进门面。这个文件在两种情况下都原样跑、一个字不改。
 * 完整环境里的那一层另见 {@code SysDictControllerFullEnvIT}。
 */
class SysDictControllerShapeTest {

    private static final String BASE = "/api/system/dict";
    private static final String TYPES = BASE + "/types";
    private static final String DATA = BASE + "/data";

    private final SysDictService dictService = mock(SysDictService.class);
    private final MockMvc mockMvc =
            ControllerHttpSupport.mockMvc(SysDictController.class, Map.of(SysDictService.class, dictService));

    // ==================== 读 ====================

    @Test
    void reads_areSentExactlyAsTheServiceGivesThem() {
        List<SysDictType> types = List.of(SampleValues.fill(SysDictType.class));
        List<Map<String, Object>> modules = List.of(Map.of("code", "customer", "name", "样本模块"));
        List<SysDictData> byCode = List.of(SampleValues.fill(SysDictData.class));
        List<SysDictData> byType = List.of(SampleValues.fill(SysDictData.class), SampleValues.fill(SysDictData.class));
        when(dictService.listTypes()).thenReturn(types);
        when(dictService.listModules()).thenReturn(modules);
        when(dictService.listDataByCode("industry")).thenReturn(byCode);
        when(dictService.listDataByTypeId(7L)).thenReturn(byType);

        ControllerJsonPins.assertDataIs(types, mockMvc, get(TYPES), "字典类型应是服务给的那一列");
        ControllerJsonPins.assertDataIs(modules, mockMvc, get(BASE + "/modules"), "模块下拉应是服务给的那一列");
        ControllerJsonPins.assertDataIs(byCode, mockMvc, get(DATA + "/industry"), "按编码取字典数据应是服务给的那一列");
        ControllerJsonPins.assertDataIs(byType, mockMvc, get(DATA + "/type/7"), "按类型编号取字典数据应是服务给的那一列");
    }

    @Test
    void reads_nothing_stayAsTheServiceGaveThem() {
        when(dictService.listTypes()).thenReturn(null);
        when(dictService.listModules()).thenReturn(List.of());
        when(dictService.listDataByCode("industry")).thenReturn(List.of());
        when(dictService.listDataByTypeId(7L)).thenReturn(null);

        ControllerJsonPins.assertDataIs(null, mockMvc, get(TYPES), "服务给 null 时应原样发 null");
        ControllerJsonPins.assertDataIs(List.of(), mockMvc, get(BASE + "/modules"), "服务给空列表时应原样发空列表");
        ControllerJsonPins.assertDataIs(List.of(), mockMvc, get(DATA + "/industry"), "服务给空列表时应原样发空列表");
        ControllerJsonPins.assertDataIs(null, mockMvc, get(DATA + "/type/7"), "服务给 null 时应原样发 null");
    }

    // ==================== 字典类型 ====================

    @Test
    void createType_handsTheServiceTheBodyReadStraightIntoTheEntity() {
        String body = AppJson.text(SampleValues.fill(SysDictType.class));

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(TYPES), body);

        ControllerJsonPins.assertEmptySuccess(result, "新建成功、不带数据");
        SysDictType sent = ControllerJsonPins.received(SysDictType.class, captor -> verify(dictService).createType(captor.capture()));
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, SysDictType.class), sent,
                "服务应该收到和「把这段请求体直接读成实体」一模一样的对象");
    }

    @Test
    void createType_withTheNameBlank_isRejectedBeforeReachingTheService() {
        List<String> bodies = List.of("{\"dictCode\":\"d1\",\"dictName\":\" \"}", "{\"dictCode\":\"d1\"}");
        for (String body : bodies) {
            ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, post(TYPES), body), "字典名称不能为空");
        }
        verifyNoInteractions(dictService);
    }

    @Test
    void createType_withTheCodeBlank_isRejectedBeforeReachingTheService() {
        List<String> bodies = List.of("{\"dictName\":\"甲\",\"dictCode\":\" \"}", "{\"dictName\":\"甲\"}");
        for (String body : bodies) {
            ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, post(TYPES), body), "字典编码不能为空");
        }
        verifyNoInteractions(dictService);
    }

    @Test
    void createType_noBody_isRejectedBeforeReachingTheService() {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, post(TYPES));

        assertEquals(400, result.getResponse().getStatus());
        verifyNoInteractions(dictService);
    }

    @Test
    void updateType_takesTheIdFromThePath_andEverythingElseFromTheBody() {
        String body = AppJson.text(SampleValues.fill(SysDictType.class));
        SysDictType expected = ControllerJsonPins.read(body, SysDictType.class);
        expected.setId(42L);

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(TYPES + "/42"), body);

        ControllerJsonPins.assertEmptySuccess(result, "编辑成功、不带数据");
        SysDictType sent = ControllerJsonPins.received(SysDictType.class, captor -> verify(dictService).updateType(captor.capture()));
        ControllerJsonPins.assertSameJson(expected, sent, "编号取路径上的，其余取请求体的");
    }

    @Test
    void updateType_withTheNameBlank_isRejectedBeforeReachingTheService() {
        // 和新增不一样：编辑只校验名称，不校验编码
        ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, put(TYPES + "/42"), "{\"dictName\":\" \"}"),
                "字典名称不能为空");
        ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, put(TYPES + "/42"), "{}"), "字典名称不能为空");
        verifyNoInteractions(dictService);
    }

    @Test
    void deleteType_passesTheIdThrough_andRepliesWithAnEmptySuccess() {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, delete(TYPES + "/42"));

        ControllerJsonPins.assertEmptySuccess(result, "删除成功、不带数据");
        verify(dictService).deleteType(42L);
    }

    // ==================== 字典数据 ====================

    @Test
    void createData_handsTheServiceTheBodyReadStraightIntoTheEntity() {
        String body = AppJson.text(SampleValues.fill(SysDictData.class));

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(DATA), body);

        ControllerJsonPins.assertEmptySuccess(result, "新建成功、不带数据");
        SysDictData sent = ControllerJsonPins.received(SysDictData.class, captor -> verify(dictService).createData(captor.capture()));
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, SysDictData.class), sent,
                "服务应该收到和「把这段请求体直接读成实体」一模一样的对象");
    }

    @Test
    void createData_withoutAType_isRejectedBeforeReachingTheService() {
        for (String body : List.of("{\"dictLabel\":\"甲\"}", "{\"dictLabel\":\"甲\",\"dictTypeId\":null}")) {
            ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, post(DATA), body), "所属字典类型不能为空");
        }
        verifyNoInteractions(dictService);
    }

    @Test
    void createData_withTheLabelBlank_isRejectedBeforeReachingTheService() {
        List<String> bodies = List.of("{\"dictTypeId\":3}", "{\"dictTypeId\":3,\"dictLabel\":\" \"}", "{\"dictTypeId\":3,\"dictLabel\":\"\"}");
        for (String body : bodies) {
            ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, post(DATA), body), "字典标签不能为空");
        }
        verifyNoInteractions(dictService);
    }

    @Test
    void updateData_takesTheIdFromThePath_andEverythingElseFromTheBody() {
        String body = AppJson.text(SampleValues.fill(SysDictData.class));
        SysDictData expected = ControllerJsonPins.read(body, SysDictData.class);
        expected.setId(42L);

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(DATA + "/42"), body);

        ControllerJsonPins.assertEmptySuccess(result, "编辑成功、不带数据");
        SysDictData sent = ControllerJsonPins.received(SysDictData.class, captor -> verify(dictService).updateData(captor.capture()));
        ControllerJsonPins.assertSameJson(expected, sent, "编号取路径上的，其余取请求体的");
    }

    @Test
    void updateData_withTheLabelBlank_isRejectedBeforeReachingTheService() {
        for (String body : List.of("{\"dictTypeId\":3}", "{\"dictTypeId\":3,\"dictLabel\":\" \"}")) {
            ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, put(DATA + "/42"), body), "字典标签不能为空");
        }
        verifyNoInteractions(dictService);
    }

    @Test
    void deleteData_passesTheIdThrough_andRepliesWithAnEmptySuccess() {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, delete(DATA + "/42"));

        ControllerJsonPins.assertEmptySuccess(result, "删除成功、不带数据");
        verify(dictService).deleteData(42L);
    }
}
