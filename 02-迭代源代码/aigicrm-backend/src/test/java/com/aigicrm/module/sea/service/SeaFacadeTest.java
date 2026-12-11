package com.aigicrm.module.sea.service;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.DtoShapeChecks;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.common.BusinessException;
import com.aigicrm.module.sea.dto.SeaConfigRequest;
import com.aigicrm.module.sea.dto.SeaConfigResponse;
import com.aigicrm.module.sea.dto.SeaPoolResponse;
import com.aigicrm.module.sea.entity.BizSeaConfig;
import com.aigicrm.module.sea.entity.BizSeaPool;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.JsonNode;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 公海门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210，高风险批）。接口级的钉比的是发出去的 JSON 和服务收到的实体，
 * 这里补上 JSON 看不出来的那几条：发出去的都是转过的，不是「类型强转一下、里面还是实体」；两个列表各问各的服务方法；
 * 编辑时那道「池名不能为空」是进服务之前拦的，新建时没有这道。
 */
class SeaFacadeTest {

    private final SeaService seaService = mock(SeaService.class);
    private final SeaConfigService seaConfigService = mock(SeaConfigService.class);
    private final SeaFacade facade = new SeaFacade(seaService, seaConfigService);

    @Test
    void page_passesTheEightParametersThrough_convertsEveryRecord_andKeepsThePageItself() {
        Page<BizSeaPool> page = new Page<>(2, 10, 11);
        page.setRecords(List.of(pool(7L), pool(8L)));
        when(seaService.page(2, 10, "化工", "到期", "甲", 3L, 4L, "pending")).thenReturn(page);
        // 先记下服务给的那一页长什么样：门面转完之后，这个分页对象里的记录就已经被换成出参了
        JsonNode expected = AppJson.tree(page);

        IPage<SeaPoolResponse> converted = facade.page(
                new SeaFacade.PageQuery(2, 10, "化工", "到期", "甲", 3L, 4L, "pending"));

        verify(seaService).page(2, 10, "化工", "到期", "甲", 3L, 4L, "pending");
        DtoShapeChecks.assertNoEntityInside(converted, BizSeaPool.class);
        assertEquals(expected, AppJson.tree(converted), "分页对象本身和每一条记录都应和服务给的一样");
    }

    @Test
    void page_whenTheServiceGivesNothing_isNull() {
        assertNull(facade.page(new SeaFacade.PageQuery(1, 15, null, null, null, null, null, null)),
                "服务没给分页对象时门面也回 null");
    }

    @Test
    void theTwoConfigLists_eachAskTheirOwnServiceMethod_andConvertEveryPool() {
        when(seaConfigService.list()).thenReturn(List.of(config(7L), config(8L)));
        when(seaConfigService.listVisible()).thenReturn(List.of(config(7L)));

        List<SeaConfigResponse> every = facade.listConfigs();
        List<SeaConfigResponse> visible = facade.listVisibleConfigs();

        DtoShapeChecks.assertNoEntityInside(every, BizSeaConfig.class);
        DtoShapeChecks.assertNoEntityInside(visible, BizSeaConfig.class);
        assertEquals(List.of(7L, 8L), every.stream().map(SeaConfigResponse::getId).toList(), "配置列表是全部的池");
        assertEquals(List.of(7L), visible.stream().map(SeaConfigResponse::getId).toList(), "可见的池是服务筛过的那一份");
    }

    @Test
    void createConfig_handsTheServiceTheRequestTurnedBackIntoTheEntity_blankNameOrNot() {
        SeaConfigRequest named = request();
        SeaConfigRequest nameless = request();
        nameless.setPoolName("  ");

        facade.createConfig(named);
        facade.createConfig(nameless);

        ArgumentCaptor<BizSeaConfig> captor = ArgumentCaptor.forClass(BizSeaConfig.class);
        verify(seaConfigService, times(2)).create(captor.capture());
        List<BizSeaConfig> sent = captor.getAllValues();
        assertEquals(AppJson.tree(named), AppJson.tree(sent.get(0)), "服务应收到和请求体一样的实体");
        assertEquals(AppJson.tree(nameless), AppJson.tree(sent.get(1)), "新建不拦空白的池名：原样交给服务（既有行为）");
    }

    @Test
    void updateConfig_takesTheIdFromThePath_andRefusesABlankNameBeforeReachingTheService() {
        SeaConfigRequest spaces = request();
        spaces.setPoolName("  ");
        BusinessException refused = assertThrows(BusinessException.class, () -> facade.updateConfig(42L, spaces));
        assertEquals(400, refused.getCode(), "池名只有空白：业务码");
        assertEquals("公海池名称不能为空", refused.getMessage(), "池名只有空白：文案");
        assertThrows(BusinessException.class, () -> facade.updateConfig(42L, null), "没有请求体");
        verifyNoInteractions(seaConfigService);

        SeaConfigRequest body = request();
        body.setId(99L);
        BizSeaConfig expected = AppJson.mapper().readValue(AppJson.text(body), BizSeaConfig.class);
        expected.setId(42L);

        facade.updateConfig(42L, body);

        ArgumentCaptor<BizSeaConfig> captor = ArgumentCaptor.forClass(BizSeaConfig.class);
        verify(seaConfigService).update(captor.capture());
        assertEquals(AppJson.tree(expected), AppJson.tree(captor.getValue()), "编号取路径上的，其余取请求体的");
    }

    private static BizSeaPool pool(long id) {
        BizSeaPool pool = SampleValues.fill(BizSeaPool.class);
        pool.setId(id);
        return pool;
    }

    private static BizSeaConfig config(long id) {
        BizSeaConfig config = SampleValues.fill(BizSeaConfig.class);
        config.setId(id);
        return config;
    }

    /** 一段每个字段都填了的请求：和「把配置实体写成 JSON、再读成 Request」是同一个东西 */
    private static SeaConfigRequest request() {
        return AppJson.mapper().readValue(AppJson.text(config(99L)), SeaConfigRequest.class);
    }
}
