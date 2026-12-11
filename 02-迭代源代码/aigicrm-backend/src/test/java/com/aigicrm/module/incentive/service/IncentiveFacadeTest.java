package com.aigicrm.module.incentive.service;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.ControllerJsonPins;
import com.aigicrm.architecture.dto.DtoShapeChecks;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.common.BusinessException;
import com.aigicrm.module.incentive.dto.IncentiveCategoryRequest;
import com.aigicrm.module.incentive.dto.IncentiveCategoryResponse;
import com.aigicrm.module.incentive.dto.IncentiveRecordRequest;
import com.aigicrm.module.incentive.dto.IncentiveRecordResponse;
import com.aigicrm.module.incentive.entity.BizIncentiveCategory;
import com.aigicrm.module.incentive.entity.BizIncentiveRecord;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 激励门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批）：控制器交出去的请求、服务给回来的实体，经门面之后是什么样。
 * 期望值不拿门面自己的转换算：请求体按「直接读成实体」算（和搬之前控制器交给服务的同一个东西），出参按「实体原样发出去」算。
 * 字段逐个对账、全空和 null、字段过滤那一路，由 {@code DtoShapePinTest} 对登记簿逐行钉，这里不重复。
 */
class IncentiveFacadeTest {

    private final IncentiveService incentiveService = mock(IncentiveService.class);
    private final IncentiveFacade facade = new IncentiveFacade(incentiveService);

    // ==================== 类别 ====================

    @Test
    void getCategoryTree_asksTheServiceOnce_convertsEveryNode_includingTheNestedOnes() {
        BizIncentiveCategory parent = category(1L);
        parent.setChildren(List.of(category(2L)));
        when(incentiveService.getCategoryTree()).thenReturn(List.of(parent));

        List<IncentiveCategoryResponse> tree = facade.getCategoryTree();

        ControllerJsonPins.assertSameJson(List.of(parent), tree, "类别树应和服务给的那一份一样");
        DtoShapeChecks.assertNoEntityInside(tree, BizIncentiveCategory.class);
        verify(incentiveService).getCategoryTree();
    }

    @Test
    void getCategoryTree_whenTheServiceGivesNothing_isNull() {
        when(incentiveService.getCategoryTree()).thenReturn(null);   // 替身对列表默认回空列表，要明确给 null

        assertNull(facade.getCategoryTree(), "服务什么都没给时，门面也什么都没有（和搬之前控制器原样发出的一样）");
    }

    @Test
    void createCategory_withABlankOrMissingName_isRejectedBeforeReachingTheService() {
        for (String body : List.of("{\"categoryName\":\"  \"}", "{}")) {
            IncentiveCategoryRequest request = ControllerJsonPins.read(body, IncentiveCategoryRequest.class);

            BusinessException ex = assertThrows(BusinessException.class, () -> facade.createCategory(request));

            assertEquals(400, ex.getCode(), body);
            assertEquals("类别名称不能为空", ex.getMessage(), body);
        }
        verifyNoInteractions(incentiveService);
    }

    @Test
    void createCategory_handsTheServiceTheRequestTurnedBackIntoTheEntity() {
        String body = AppJson.text(category(99L));

        facade.createCategory(ControllerJsonPins.read(body, IncentiveCategoryRequest.class));

        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, BizIncentiveCategory.class),
                ControllerJsonPins.received(BizIncentiveCategory.class, captor -> verify(incentiveService).createCategory(captor.capture())),
                "服务应收到和请求体一样的实体");
    }

    @Test
    void updateCategory_takesTheIdFromThePath_andEverythingElseFromTheRequest() {
        String body = AppJson.text(category(99L));
        BizIncentiveCategory expected = ControllerJsonPins.read(body, BizIncentiveCategory.class);
        expected.setId(42L);

        facade.updateCategory(42L, ControllerJsonPins.read(body, IncentiveCategoryRequest.class));

        ControllerJsonPins.assertSameJson(expected,
                ControllerJsonPins.received(BizIncentiveCategory.class, captor -> verify(incentiveService).updateCategory(captor.capture())),
                "编号取路径上的，其余取请求体的");
    }

    // ==================== 记录 ====================

    @Test
    void getRecords_passesTheFourParametersThrough_andConvertsEveryRecord() {
        List<BizIncentiveRecord> items = List.of(item(7L, 5L), item(8L, 6L));
        when(incentiveService.getRecords(2L, "2026-12", 3L, 4L)).thenReturn(items);

        List<IncentiveRecordResponse> sent = facade.getRecords(2L, "2026-12", 3L, 4L);

        ControllerJsonPins.assertSameJson(items, sent, "记录列表应和服务给的那一份一样");
        DtoShapeChecks.assertNoEntityInside(sent, BizIncentiveRecord.class);
    }

    @Test
    void getRecords_whenTheServiceGivesNothing_isNull() {
        when(incentiveService.getRecords(null, null, null, null)).thenReturn(null);

        assertNull(facade.getRecords(null, null, null, null), "服务什么都没给时，门面也什么都没有（和搬之前控制器原样发出的一样）");
    }

    @Test
    void addRecord_handsTheServiceTheRequestTurnedBackIntoTheEntity_includingTheFiveFileIdLists() {
        // 五个槽位的编号列表是请求体上的属性：各存成实体那种编号串。五个都给，少转任何一个都对不上
        String body = "{\"remark\":\"甲\",\"fileIds\":[1],\"filePreIds\":[2,3],\"fileMidIds\":[4],\"filePostIds\":[5],\"fileTrackIds\":[6]}";

        facade.addRecord(ControllerJsonPins.read(body, IncentiveRecordRequest.class));

        BizIncentiveRecord sent = ControllerJsonPins.received(BizIncentiveRecord.class,
                captor -> verify(incentiveService).addRecord(captor.capture()));
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, BizIncentiveRecord.class), sent, "服务应收到和请求体一样的实体");
        assertEquals("[1]", sent.getFileId(), "编号列表应存成实体原来的那种编号串");
        assertEquals("[2,3]", sent.getFilePreId(), "编号列表应存成实体原来的那种编号串");
        assertEquals("[4]", sent.getFileMidId(), "编号列表应存成实体原来的那种编号串");
        assertEquals("[5]", sent.getFilePostId(), "编号列表应存成实体原来的那种编号串");
        assertEquals("[6]", sent.getFileTrackId(), "编号列表应存成实体原来的那种编号串");
    }

    @Test
    void updateRecord_passesTheIdAndTheRequestTurnedBackIntoTheEntity() {
        String body = AppJson.text(item(99L, 5L));

        facade.updateRecord(7L, ControllerJsonPins.read(body, IncentiveRecordRequest.class));

        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, BizIncentiveRecord.class),
                ControllerJsonPins.received(BizIncentiveRecord.class,
                        captor -> verify(incentiveService).updateRecord(eq(7L), captor.capture())),
                "服务应收到和请求体一样的实体");
    }

    @Test
    void recordById_whenTheServiceGivesNothing_isNull_otherwiseItIsTheRecordAsSentOut() {
        when(incentiveService.getRecordById(7L)).thenReturn(item(7L, 5L));
        when(incentiveService.getRecordById(8L)).thenReturn(null);

        ControllerJsonPins.assertSameJson(item(7L, 5L), facade.recordById(7L), "转出去的那条记录应和实体原样发出去的一样");
        assertNull(facade.recordById(8L), "记录不存在时是 null");
    }

    // ==================== 辅助 ====================

    private static BizIncentiveCategory category(long id) {
        BizIncentiveCategory category = SampleValues.fill(BizIncentiveCategory.class);
        category.setId(id);
        category.setChildren(null);
        return category;
    }

    private static BizIncentiveRecord item(long id, long uploaderId) {
        BizIncentiveRecord item = SampleValues.fill(BizIncentiveRecord.class);
        item.setId(id);
        item.setUserId(uploaderId);
        return item;
    }
}
