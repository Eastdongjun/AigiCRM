package com.aigicrm.module.score.service;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.DtoShapeChecks;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.common.BusinessException;
import com.aigicrm.module.score.dto.ScoreItemRequest;
import com.aigicrm.module.score.dto.ScoreItemResponse;
import com.aigicrm.module.score.entity.BizScoreItem;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 学分门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210，高风险批）。接口级的钉比的是发出去的 JSON 和服务收到的实体，
 * 这里补上 JSON 看不出来的那一条：发出去的都是转过的，不是「类型强转一下、里面还是实体」。
 */
class ScoreFacadeTest {

    private final ScoreService scoreService = mock(ScoreService.class);
    private final ScoreFacade facade = new ScoreFacade(scoreService);

    @Test
    void addItem_convertsBothWays_nothingOfTheEntityIsLeft() {
        ScoreItemRequest request = request();
        BizScoreItem saved = SampleValues.fill(BizScoreItem.class);
        when(scoreService.addItem(any(BizScoreItem.class))).thenReturn(saved);

        ScoreItemResponse converted = facade.addItem(request);

        assertNotSame(saved, converted);
        assertEquals(AppJson.tree(saved), AppJson.tree(converted));
        DtoShapeChecks.assertNoEntityInside(converted, BizScoreItem.class);
        ArgumentCaptor<BizScoreItem> captor = ArgumentCaptor.forClass(BizScoreItem.class);
        verify(scoreService).addItem(captor.capture());
        assertEquals(AppJson.tree(request), AppJson.tree(captor.getValue()), "服务应该收到和请求体一样的实体");
    }

    @Test
    void addItem_withTheCategoryOrTheProductBlank_isRefusedBeforeReachingTheService() {
        ScoreItemRequest noCategory = request();
        noCategory.setCategory("  ");
        assertEquals("学分类别不能为空", assertThrows(BusinessException.class, () -> facade.addItem(noCategory)).getMessage());

        ScoreItemRequest noProduct = request();
        noProduct.setProduct("");
        assertEquals("学分产品不能为空", assertThrows(BusinessException.class, () -> facade.addItem(noProduct)).getMessage());

        verifyNoInteractions(scoreService);
    }

    @Test
    void updateItem_convertsFirst_thenOverridesTheIdWithTheOneFromThePath() {
        ScoreItemRequest request = request();
        request.setId(1L);
        BizScoreItem expected = AppJson.mapper().readValue(AppJson.text(request), BizScoreItem.class);
        expected.setId(42L);

        facade.updateItem(42L, request);

        ArgumentCaptor<BizScoreItem> captor = ArgumentCaptor.forClass(BizScoreItem.class);
        verify(scoreService).updateItem(captor.capture());
        assertEquals(AppJson.tree(expected), AppJson.tree(captor.getValue()));
    }

    @Test
    void deleteItem_passesTheIdThrough() {
        facade.deleteItem(42L);

        verify(scoreService).deleteItem(42L);
    }

    /** 一段每个字段都填了的请求：和「把实体样例写成 JSON、再读成 Request」是同一个东西 */
    private static ScoreItemRequest request() {
        return AppJson.mapper().readValue(AppJson.text(SampleValues.fill(BizScoreItem.class)), ScoreItemRequest.class);
    }
}
