package com.aigicrm.module.system.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.DtoShapeChecks;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.module.system.dto.SysLogResponse;
import com.aigicrm.module.system.entity.SysLog;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 操作日志门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。接口级的钉比的是发出去的 JSON，
 * 这里补上 JSON 看不出来的那一条：分页里的记录都是转过的，不是「类型强转一下、里面还是实体」。
 */
class SysLogFacadeTest {

    private final SysLogService logService = mock(SysLogService.class);
    private final SysLogFacade facade = new SysLogFacade(logService);

    @Test
    void page_convertsTheRecords_thePagingWrapperIsTheOneTheServiceGave() {
        Page<SysLog> page = new Page<>(2, 5, 37);
        page.setRecords(List.of(SampleValues.fill(SysLog.class)));
        when(logService.page(2, 5, "客户", null, null, null, null)).thenReturn(page);
        JsonNode expected = AppJson.tree(page);

        IPage<SysLogResponse> converted = facade.page(2, 5, "客户", null, null, null, null);

        assertEquals(expected, AppJson.tree(converted));
        DtoShapeChecks.assertNoEntityInside(converted, SysLog.class);
    }

    @Test
    void page_nothingFromTheService_staysNull() {
        when(logService.page(1, 15, null, null, null, null, null)).thenReturn(null);

        assertNull(facade.page(1, 15, null, null, null, null, null));
    }

    @Test
    void counts_areHandedOverUnchanged() {
        Map<String, Long> counts = Map.of("全部", 5L);
        when(logService.countByModule("a", "b")).thenReturn(counts);

        assertSame(counts, facade.countByModule("a", "b"));
    }
}
