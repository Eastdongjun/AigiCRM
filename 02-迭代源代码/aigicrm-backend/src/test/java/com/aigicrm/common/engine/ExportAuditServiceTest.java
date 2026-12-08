package com.aigicrm.common.engine;

import com.aigicrm.module.customer.dto.CustomerExportDetailRows;
import com.aigicrm.module.system.service.SysLogService;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 【EXPORT-FIELD-SCOPE-DELTA-20261208】导出留痕：一次导出 = 操作日志里一行（模块 / 动作「导出」/ 导出类型 /
 * 详情）；筛选项只记名字不记值；写日志失败不影响导出。
 */
class ExportAuditServiceTest {

    private static final String FULL_NOTE = "页签已按权限裁剪（不含：开票记录、回款记录、阶段金额）";

    private final SysLogService sysLogService = mock(SysLogService.class);
    private final ExportAuditService service = new ExportAuditService(sysLogService);

    @AfterEach
    void clearRequestContext() {
        RequestContextHolder.resetRequestAttributes();
        SecurityContextHolder.clearContext();
    }

    private static MockHttpServletRequest bindGetRequest(String uri, String... namesAndValues) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
        for (int i = 0; i < namesAndValues.length; i += 2) {
            request.addParameter(namesAndValues[i], namesAndValues[i + 1]);
        }
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        return request;
    }

    private String recordedDetail() {
        ArgumentCaptor<String> detail = ArgumentCaptor.forClass(String.class);
        verify(sysLogService).log(any(), any(), any(), any(), detail.capture(), any());
        return detail.getValue();
    }

    // ===== 一行日志的内容 =====

    @Test
    void record_writesOneLogRow_moduleActionTypeDetailAndRequest() {
        MockHttpServletRequest request = bindGetRequest("/api/customer/export",
                "keyword", "某客户的名称", "status", "normal");

        service.recordExport(ExportAuditService.MODULE_CUSTOMER, "客户导出",
                ExportAuditService.queryParameterNames(),
                new ExportAuditService.RowCounts().add("客户列表", 120).add("联系人", 300),
                FULL_NOTE);

        verify(sysLogService).log(org.mockito.ArgumentMatchers.eq("客户"), org.mockito.ArgumentMatchers.eq("导出"),
                org.mockito.ArgumentMatchers.eq("客户导出"), isNull(),
                org.mockito.ArgumentMatchers.eq("客户导出；筛选项：keyword、status；行数：客户列表 120、联系人 300；" + FULL_NOTE),
                same(request));
    }

    @Test
    void record_filterNamesOnly_neverFilterValues() {
        // 用户裁决 D2: 只记筛选项的名字。值(这里是客户名称)不进日志
        bindGetRequest("/api/customer/export", "keyword", "张三丰的公司", "ownerName", "李四");

        service.recordExport(ExportAuditService.MODULE_CUSTOMER, "客户导出", ExportAuditService.queryParameterNames(), null);

        String detail = recordedDetail();
        assertEquals("客户导出；筛选项：keyword、ownerName", detail, "筛选项按字典序、只有名字; 没给行数就不写「行数」段");
        assertFalse(detail.contains("张三丰") || detail.contains("李四"), "筛选值不得出现在日志里");
    }

    @Test
    void record_noFilters_saysSo() {
        service.recordExport(ExportAuditService.MODULE_SYSTEM, "法布施统计导出", List.of(), null);

        verify(sysLogService).log(org.mockito.ArgumentMatchers.eq("系统"), org.mockito.ArgumentMatchers.eq("导出"),
                org.mockito.ArgumentMatchers.eq("法布施统计导出"), isNull(),
                org.mockito.ArgumentMatchers.eq("法布施统计导出；筛选项：无"), isNull());
    }

    @Test
    void record_withLedgerId_passesItAsTargetId() {
        service.recordExport(ExportAuditService.MODULE_SYSTEM, "回收站导出", 42L, List.of("deletedFrom"),
                new ExportAuditService.RowCounts().add("客户", 3), null);

        verify(sysLogService).log(org.mockito.ArgumentMatchers.eq("系统"), org.mockito.ArgumentMatchers.eq("导出"),
                org.mockito.ArgumentMatchers.eq("回收站导出"), org.mockito.ArgumentMatchers.eq(42L),
                org.mockito.ArgumentMatchers.eq("回收站导出；筛选项：deletedFrom；行数：客户 3"), isNull());
    }

    @Test
    void record_shortOverloads_areTheSameRowWithoutLedgerIdAndNote() {
        service.recordExport(ExportAuditService.MODULE_CUSTOMER, "公海导出", List.of("status"), new ExportAuditService.RowCounts());

        verify(sysLogService).log(org.mockito.ArgumentMatchers.eq("客户"), org.mockito.ArgumentMatchers.eq("导出"),
                org.mockito.ArgumentMatchers.eq("公海导出"), isNull(),
                org.mockito.ArgumentMatchers.eq("公海导出；筛选项：status"), isNull());
    }

    @Test
    void record_outsideRequestThread_stillLogs() {
        // 不在请求线程里(没有请求对象)也要记下这一行, 请求与 IP 留空
        service.recordExport(ExportAuditService.MODULE_SYSTEM, "学分导出", List.of("period"), null);

        assertEquals("学分导出；筛选项：period", recordedDetail());
        verify(sysLogService).log(any(), any(), any(), any(), any(), isNull());
    }

    @Test
    void detail_isCappedToColumnLength() {
        ExportAuditService.RowCounts counts = new ExportAuditService.RowCounts();
        for (int i = 0; i < 200; i++) {
            counts.add("类型" + i, 100_000);
        }

        String detail = ExportAuditService.detail("回收站导出", List.of(), counts, null);

        assertEquals(ExportAuditService.DETAIL_MAX_LENGTH, detail.length(), "sys_log.detail 是 varchar(1000), 超长截断");
        assertTrue(detail.startsWith("回收站导出；筛选项：无；行数：类型0 100000"), "截断保开头(导出类型在最前)");
    }

    // ===== 写日志失败不影响导出 =====

    @Test
    void record_logWriteFails_onlyWarns() {
        doThrow(new RuntimeException("db down")).when(sysLogService)
                .log(any(), any(), any(), any(), any(), any());
        Logger auditLogger = (Logger) LoggerFactory.getLogger(ExportAuditService.class);
        ListAppender<ILoggingEvent> events = new ListAppender<>();
        events.start();
        auditLogger.addAppender(events);
        try {
            assertDoesNotThrow(() -> service.recordExport(ExportAuditService.MODULE_CUSTOMER, "客户导出", List.of(), null),
                    "留痕失败必须被吞掉: 文件已经导出, 不能因此报错");
        } finally {
            auditLogger.detachAppender(events);
        }
        assertTrue(events.list.stream().anyMatch(e -> e.getLevel() == Level.WARN
                && e.getFormattedMessage().contains("导出留痕写入失败") && e.getFormattedMessage().contains("客户导出")),
                "失败要留一条告警");
    }

    // ===== 组装行数与附加说明的辅助 =====

    @Test
    void addDetailSheetCounts_listsOnlyWrittenSheets() {
        CustomerExportDetailRows both = new CustomerExportDetailRows();
        both.setIncludeContacts(true);
        both.setIncludeFinance(true);
        both.getInvoices().add(new com.aigicrm.module.customer.dto.CustomerInvoiceExportRow());

        ExportAuditService.RowCounts counts = new ExportAuditService.RowCounts().add("客户列表", 7);
        ExportAuditService.addDetailSheetCounts(counts, both);

        assertEquals(Map.of("客户列表", 7, "联系人", 0, "开票记录", 1, "回款记录", 0, "阶段金额", 0), counts.asMap());
        assertEquals(List.of("客户列表", "联系人", "开票记录", "回款记录", "阶段金额"),
                new java.util.ArrayList<>(counts.asMap().keySet()), "顺序与页签顺序一致");

        CustomerExportDetailRows contactsOnly = new CustomerExportDetailRows();
        contactsOnly.setIncludeContacts(true);
        contactsOnly.getInvoices().add(new com.aigicrm.module.customer.dto.CustomerInvoiceExportRow());
        ExportAuditService.RowCounts trimmed = new ExportAuditService.RowCounts().add("公海列表", 2);
        ExportAuditService.addDetailSheetCounts(trimmed, contactsOnly);

        assertEquals(Map.of("公海列表", 2, "联系人", 0), trimmed.asMap(), "被裁的页签不列行数");
    }

    @Test
    void trimmedNote_namesDroppedSheets_onlyWhenTrimmed() {
        assertNull(ExportAuditService.trimmedNote(List.of()), "权限齐全: 没有附加说明");
        assertNull(ExportAuditService.trimmedNote(null));
        assertEquals(FULL_NOTE, ExportAuditService.trimmedNote(List.of("开票记录", "回款记录", "阶段金额")));
    }

    @Test
    void queryParameterNames_emptyOutsideRequestThread() {
        assertTrue(ExportAuditService.queryParameterNames().isEmpty());
        verifyNoInteractions(sysLogService);
    }
}
