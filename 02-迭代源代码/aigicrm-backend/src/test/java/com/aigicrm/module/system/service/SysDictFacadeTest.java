package com.aigicrm.module.system.service;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.DtoShapeChecks;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.common.BusinessException;
import com.aigicrm.module.system.dto.SysDictDataRequest;
import com.aigicrm.module.system.dto.SysDictDataResponse;
import com.aigicrm.module.system.dto.SysDictTypeRequest;
import com.aigicrm.module.system.dto.SysDictTypeResponse;
import com.aigicrm.module.system.entity.SysDictData;
import com.aigicrm.module.system.entity.SysDictType;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 字典门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。接口级的钉比的是发出去的 JSON 和服务收到的实体，
 * 这里补上 JSON 看不出来的那一条：发出去的都是转过的，不是「类型强转一下、里面还是实体」——类型、数据各查一遍。
 */
class SysDictFacadeTest {

    private final SysDictService dictService = mock(SysDictService.class);
    private final SysDictFacade facade = new SysDictFacade(dictService);

    // ==================== 字典类型 ====================

    @Test
    void listTypes_convertsEveryItem_nothingOfTheEntityIsLeft() {
        List<SysDictType> types = List.of(SampleValues.fill(SysDictType.class));
        when(dictService.listTypes()).thenReturn(types);

        List<SysDictTypeResponse> converted = facade.listTypes();

        assertNotSame(types, converted);
        assertEquals(AppJson.tree(types), AppJson.tree(converted));
        DtoShapeChecks.assertNoEntityInside(converted, SysDictType.class);
    }

    @Test
    void createType_handsTheServiceTheRequestTurnedIntoTheEntity() {
        SysDictTypeRequest request = filledType();

        facade.createType(request);

        ArgumentCaptor<SysDictType> captor = ArgumentCaptor.forClass(SysDictType.class);
        verify(dictService).createType(captor.capture());
        assertEquals(AppJson.tree(asType(request)), AppJson.tree(captor.getValue()),
                "服务应该收到和「把这段请求体直接读成实体」一模一样的对象");
    }

    @Test
    void createType_withTheNameOrTheCodeBlank_isRefusedBeforeReachingTheService() {
        SysDictTypeRequest noName = filledType();
        noName.setDictName("  ");
        BusinessException refusedName = assertThrows(BusinessException.class, () -> facade.createType(noName));
        assertEquals("字典名称不能为空", refusedName.getMessage());

        SysDictTypeRequest noCode = filledType();
        noCode.setDictCode("");
        BusinessException refusedCode = assertThrows(BusinessException.class, () -> facade.createType(noCode));
        assertEquals("字典编码不能为空", refusedCode.getMessage());

        verifyNoInteractions(dictService);
    }

    @Test
    void updateType_convertsFirst_thenOverridesTheIdWithTheOneFromThePath_andABlankNameIsRefused() {
        SysDictTypeRequest request = filledType();
        request.setId(1L);

        facade.updateType(42L, request);

        ArgumentCaptor<SysDictType> captor = ArgumentCaptor.forClass(SysDictType.class);
        verify(dictService).updateType(captor.capture());
        assertEquals(42L, captor.getValue().getId(), "编号取路径上的");
        SysDictType expectedType = asType(request);
        expectedType.setId(42L);
        assertEquals(AppJson.tree(expectedType), AppJson.tree(captor.getValue()), "除了编号，其余和请求体一模一样");

        SysDictTypeRequest blank = filledType();
        blank.setDictName(null);
        BusinessException refused = assertThrows(BusinessException.class, () -> facade.updateType(42L, blank));
        assertEquals("字典名称不能为空", refused.getMessage());
    }

    @Test
    void deleteType_passesTheIdThrough() {
        facade.deleteType(42L);

        verify(dictService).deleteType(42L);
    }

    // ==================== 字典数据 ====================

    @Test
    void listDataByCodeAndByType_convertsEveryItem_nothingOfTheEntityIsLeft() {
        List<SysDictData> byCode = List.of(SampleValues.fill(SysDictData.class));
        List<SysDictData> byType = List.of(SampleValues.fill(SysDictData.class), SampleValues.fill(SysDictData.class));
        when(dictService.listDataByCode("industry")).thenReturn(byCode);
        when(dictService.listDataByTypeId(7L)).thenReturn(byType);
        when(dictService.listDataByTypeId(8L)).thenReturn(null);

        List<SysDictDataResponse> convertedByCode = facade.listDataByCode("industry");
        List<SysDictDataResponse> convertedByType = facade.listDataByTypeId(7L);

        assertNotSame(byCode, convertedByCode);
        assertEquals(AppJson.tree(byCode), AppJson.tree(convertedByCode));
        assertEquals(AppJson.tree(byType), AppJson.tree(convertedByType));
        DtoShapeChecks.assertNoEntityInside(convertedByCode, SysDictData.class);
        DtoShapeChecks.assertNoEntityInside(convertedByType, SysDictData.class);
        assertNull(facade.listDataByTypeId(8L));
    }

    @Test
    void createData_handsTheServiceTheRequestTurnedIntoTheEntity() {
        SysDictDataRequest request = filledData();

        facade.createData(request);

        ArgumentCaptor<SysDictData> captor = ArgumentCaptor.forClass(SysDictData.class);
        verify(dictService).createData(captor.capture());
        assertEquals(AppJson.tree(asData(request)), AppJson.tree(captor.getValue()),
                "服务应该收到和「把这段请求体直接读成实体」一模一样的对象");
    }

    @Test
    void createData_withoutATypeOrWithABlankLabel_isRefusedBeforeReachingTheService() {
        SysDictDataRequest noType = filledData();
        noType.setDictTypeId(null);
        BusinessException refusedType = assertThrows(BusinessException.class, () -> facade.createData(noType));
        assertEquals("所属字典类型不能为空", refusedType.getMessage());

        SysDictDataRequest noLabel = filledData();
        noLabel.setDictLabel("  ");
        BusinessException refusedLabel = assertThrows(BusinessException.class, () -> facade.createData(noLabel));
        assertEquals("字典标签不能为空", refusedLabel.getMessage());

        verifyNoInteractions(dictService);
    }

    @Test
    void updateData_convertsFirst_thenOverridesTheIdWithTheOneFromThePath_andABlankLabelIsRefused() {
        SysDictDataRequest request = filledData();
        request.setId(1L);

        facade.updateData(42L, request);

        ArgumentCaptor<SysDictData> captor = ArgumentCaptor.forClass(SysDictData.class);
        verify(dictService).updateData(captor.capture());
        assertEquals(42L, captor.getValue().getId(), "编号取路径上的");
        SysDictData expectedData = asData(request);
        expectedData.setId(42L);
        assertEquals(AppJson.tree(expectedData), AppJson.tree(captor.getValue()), "除了编号，其余和请求体一模一样");

        SysDictDataRequest blank = filledData();
        blank.setDictLabel("");
        BusinessException refused = assertThrows(BusinessException.class, () -> facade.updateData(42L, blank));
        assertEquals("字典标签不能为空", refused.getMessage());
    }

    @Test
    void deleteData_passesTheIdThrough() {
        facade.deleteData(42L);

        verify(dictService).deleteData(42L);
    }

    private static SysDictTypeRequest filledType() {
        return AppJson.mapper().readValue(AppJson.text(SampleValues.fill(SysDictType.class)), SysDictTypeRequest.class);
    }

    private static SysDictDataRequest filledData() {
        return AppJson.mapper().readValue(AppJson.text(SampleValues.fill(SysDictData.class)), SysDictDataRequest.class);
    }

    /** 「把这段请求体直接读成实体」得到的那一个（类型、数据各一个）——不走门面自己的转换，免得自己比自己 */
    private static SysDictType asType(SysDictTypeRequest request) {
        return AppJson.mapper().readValue(AppJson.text(request), SysDictType.class);
    }

    private static SysDictData asData(SysDictDataRequest request) {
        return AppJson.mapper().readValue(AppJson.text(request), SysDictData.class);
    }
}
