package com.aigicrm.module.system.service;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.DtoShapeChecks;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.module.customer.service.CustomerService;
import com.aigicrm.module.system.dto.SysConfigRequest;
import com.aigicrm.module.system.dto.SysConfigResponse;
import com.aigicrm.module.system.entity.SysConfig;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 系统配置门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。接口级的钉比的是发出去的 JSON 和服务收到的实体，
 * 这里补上 JSON 看不出来的那一条：发出去的都是转过的，不是「类型强转一下、里面还是实体」。
 */
class SysConfigFacadeTest {

    private final SysConfigService configService = mock(SysConfigService.class);
    private final CustomerService customerService = mock(CustomerService.class);
    private final SysConfigFacade facade = new SysConfigFacade(configService, customerService);

    @Test
    void list_convertsEveryItem_nothingOfTheEntityIsLeft() {
        List<SysConfig> configs = List.of(SampleValues.fill(SysConfig.class));
        when(configService.list()).thenReturn(configs);

        List<SysConfigResponse> converted = facade.list();

        assertNotSame(configs, converted);
        assertEquals(AppJson.tree(configs), AppJson.tree(converted));
        DtoShapeChecks.assertNoEntityInside(converted, SysConfig.class);
    }

    @Test
    void list_nothingFromTheService_staysNull() {
        when(configService.list()).thenReturn(null);

        assertNull(facade.list());
    }

    @Test
    void storedValues_followTheServiceOrder_andALaterDuplicateKeyWins() {
        when(configService.list()).thenReturn(List.of(config("a", "1"), config("b", "2"), config("a", "3")));

        assertEquals(List.of("a", "b"), List.copyOf(facade.storedValues().keySet()), "顺序应和服务给的一样，重复的键只留一个位置");
        assertEquals("3", facade.storedValues().get("a"), "同一个键出现多次时后一个盖过前一个");
        assertEquals("2", facade.storedValues().get("b"));
    }

    @Test
    void batchUpdate_handsTheServiceTheRequestsReadAsEntities() {
        SysConfigRequest request = AppJson.mapper()
                .readValue(AppJson.text(SampleValues.fill(SysConfig.class)), SysConfigRequest.class);

        facade.batchUpdate(List.of(request), "/tmp/anywhere");

        ArgumentCaptor<List<SysConfig>> captor = listCaptor();
        verify(configService).batchUpdate(captor.capture());
        assertEquals(AppJson.tree(List.of(request)), AppJson.tree(captor.getValue()));
        verifyNoInteractions(customerService);
    }

    @Test
    void batchUpdate_withNothingAtAll_handsTheServiceAnEmptyList() {
        facade.batchUpdate(null, "/tmp/anywhere");

        verify(configService).batchUpdate(List.of());
    }

    @SuppressWarnings("unchecked")
    private static ArgumentCaptor<List<SysConfig>> listCaptor() {
        return ArgumentCaptor.forClass(List.class);
    }

    private static SysConfig config(String key, String value) {
        SysConfig config = new SysConfig();
        config.setConfigKey(key);
        config.setConfigValue(value);
        return config;
    }
}
