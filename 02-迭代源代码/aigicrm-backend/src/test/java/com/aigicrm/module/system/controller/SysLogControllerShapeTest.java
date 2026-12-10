package com.aigicrm.module.system.controller;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.ControllerHttpSupport;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.module.system.entity.SysLog;
import com.aigicrm.module.system.service.SysLogService;
import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * 操作日志两个接口对外的 JSON（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210，清控制器之前先钉）。
 * 搬之前，控制器把服务给的实体（外面裹着分页对象）原样发出去；搬之后，分页里的记录经门面转成 Response。
 * 这个文件在两种情况下都原样跑、一个字不改。
 */
class SysLogControllerShapeTest {

    private final SysLogService logService = mock(SysLogService.class);
    private final MockMvc mockMvc =
            ControllerHttpSupport.mockMvc(SysLogController.class, Map.of(SysLogService.class, logService));

    @Test
    void page_isSentExactlyAsTheServiceGivesIt_pagingWrapperIncluded() {
        Page<SysLog> page = new Page<>(2, 5, 37);
        page.setRecords(List.of(SampleValues.fill(SysLog.class), SampleValues.fill(SysLog.class)));
        // 分页对象上这些开关平时都是默认值；特意拨到非默认，确认外面这层的 JSON 也是原样的
        page.setSearchCount(false);
        page.setOptimizeCountSql(false);
        page.setMaxLimit(100L);
        page.setCountId("c1");
        page.setOrders(List.of(OrderItem.desc("id")));
        when(logService.page(2, 5, "客户", "u1", "2026-01-01", "2026-12-31", "kw")).thenReturn(page);
        // 先把「应该发出去的 JSON」定下来再看控制器发出来的（万一转换时动了同一个对象，也骗不过去）
        JsonNode expected = AppJson.tree(page);

        JsonNode data = ControllerHttpSupport.data(mockMvc, get("/api/system/logs")
                .param("current", "2").param("size", "5").param("module", "客户").param("username", "u1")
                .param("startDate", "2026-01-01").param("endDate", "2026-12-31").param("keyword", "kw"));

        assertEquals(expected, data, "查询条件要原样传给服务，分页对象（连同里面的记录）要原样发出去");
    }

    @Test
    void page_noParameters_usesTheSameDefaults() {
        Page<SysLog> page = new Page<>(1, 15);
        when(logService.page(1, 15, null, null, null, null, null)).thenReturn(page);
        JsonNode expected = AppJson.tree(page);

        assertEquals(expected, ControllerHttpSupport.data(mockMvc, get("/api/system/logs")));
    }

    @Test
    void page_nothingFromTheService_staysNull() {
        when(logService.page(anyInt(), anyInt(), any(), any(), any(), any(), any())).thenReturn(null);

        assertEquals(AppJson.tree(null), ControllerHttpSupport.data(mockMvc, get("/api/system/logs")));
    }

    @Test
    void counts_isSentExactlyAsTheServiceGivesIt() {
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("全部", 5L);
        counts.put("登录", 2L);
        when(logService.countByModule("2026-01-01", "2026-12-31")).thenReturn(counts);
        JsonNode expected = AppJson.tree(counts);

        assertEquals(expected, ControllerHttpSupport.data(mockMvc, get("/api/system/logs/counts")
                .param("startDate", "2026-01-01").param("endDate", "2026-12-31")));
    }

    @Test
    void counts_noParameters_passesNulls() {
        Map<String, Long> counts = new LinkedHashMap<>();
        when(logService.countByModule(null, null)).thenReturn(counts);
        JsonNode expected = AppJson.tree(counts);

        assertEquals(expected, ControllerHttpSupport.data(mockMvc, get("/api/system/logs/counts")));
    }
}
