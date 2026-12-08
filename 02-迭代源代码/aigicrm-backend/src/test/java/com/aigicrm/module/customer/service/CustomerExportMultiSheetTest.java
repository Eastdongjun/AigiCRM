package com.aigicrm.module.customer.service;

import com.aigicrm.module.customer.dto.CustomerExportDetailRows;
import com.aigicrm.module.customer.entity.BizContact;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.customer.entity.BizCustomerStageAmount;
import com.aigicrm.module.customer.entity.BizInvoice;
import com.aigicrm.module.customer.entity.BizPayment;
import com.aigicrm.module.customer.mapper.BizContactMapper;
import com.aigicrm.module.customer.mapper.BizCustomerStageAmountMapper;
import com.aigicrm.module.customer.mapper.BizInvoiceMapper;
import com.aigicrm.module.customer.mapper.BizPaymentMapper;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.alibaba.excel.EasyExcelFactory;
import com.alibaba.excel.ExcelReader;
import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.read.metadata.ReadSheet;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 【客户导出变更单 2026-12-01】多 sheet 打包(Q1)+列名统一(R2)的装配与写出自证：
 * 五 sheet 结构、明细客户集合严格子集、分批 IN、10 万行熔断(Q4)、录入人回填、期间标签。
 */
class CustomerExportMultiSheetTest {

    private final BizContactMapper contactMapper = mock(BizContactMapper.class);
    private final BizInvoiceMapper invoiceMapper = mock(BizInvoiceMapper.class);
    private final BizPaymentMapper paymentMapper = mock(BizPaymentMapper.class);
    private final BizCustomerStageAmountMapper stageAmountMapper = mock(BizCustomerStageAmountMapper.class);
    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final com.aigicrm.module.system.service.SysDictService dictService =
            mock(com.aigicrm.module.system.service.SysDictService.class);

    private CustomerDetailExportService newService() {
        return new CustomerDetailExportService(contactMapper, invoiceMapper, paymentMapper, stageAmountMapper,
                userMapper, dictService);
    }

    @BeforeAll
    static void initTableInfo() {
        // LambdaQueryWrapper 依赖实体列缓存(单跑必挂的老坑, 自足 init)
        for (Class<?> t : List.of(BizCustomer.class, BizContact.class, BizInvoice.class,
                BizPayment.class, BizCustomerStageAmount.class)) {
            if (TableInfoHelper.getTableInfo(t) == null) {
                TableInfoHelper.initTableInfo(
                        new com.baomidou.mybatisplus.core.MybatisMapperBuilderAssistant(new MybatisConfiguration(), ""), t);
            }
        }
    }

    private BizCustomer customer(Long id, String code, String name) {
        BizCustomer c = new BizCustomer();
        c.setId(id);
        c.setCustomerCode(code);
        c.setCustomerName(name);
        return c;
    }

    /** 【EXPORT-FIELD-SCOPE-DELTA-20261208】两个标记都打开 = 权限齐全的账号(与裁剪前的五页签行为一致) */
    private static CustomerExportDetailRows allSheets() {
        CustomerExportDetailRows detail = new CustomerExportDetailRows();
        detail.setIncludeContacts(true);
        detail.setIncludeFinance(true);
        return detail;
    }

    // ===== R2: 列名统一 =====

    @Test
    void sheet1Header_renamesLastInvoiceColumn() throws Exception {
        Field f = BizCustomer.class.getDeclaredField("lastInvoiceDate");
        ExcelProperty anno = f.getAnnotation(ExcelProperty.class);
        // @ExcelProperty.value() 是 String[](多级表头), 单级取 [0]
        assertEquals("最近开票日期", anno.value()[0], "R2: 主表导出列名须与导入模板一致(最近开票日期)");
    }

    // ===== Q1: 五 sheet 结构与行内容 =====

    @Test
    void workbook_writesFiveSheetsInDeclaredOrder() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        BizCustomer c = customer(1L, "KH001", "甲公司");
        CustomerExportWorkbook.write(out, List.of(c), allSheets());

        try (ExcelReader reader = EasyExcelFactory.read(new ByteArrayInputStream(out.toByteArray())).build()) {
            List<ReadSheet> sheets = reader.excelExecutor().sheetList();
            assertEquals(5, sheets.size(), "工作簿应为 5 个 sheet");
            assertEquals("客户列表", sheets.get(0).getSheetName());
            assertEquals("联系人", sheets.get(1).getSheetName());
            assertEquals("开票记录", sheets.get(2).getSheetName());
            assertEquals("回款记录", sheets.get(3).getSheetName());
            assertEquals("阶段金额", sheets.get(4).getSheetName());
        }
    }

    @Test
    void workbook_emptyDetailSheetsStillHaveHeaders() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        CustomerExportWorkbook.write(out, new ArrayList<>(), allSheets());
        for (int i = 0; i < 5; i++) {
            List<?> rows = EasyExcelFactory.read(new ByteArrayInputStream(out.toByteArray()))
                    .sheet(i).doReadSync();
            assertEquals(0, rows.size(), "无数据时 sheet" + i + " 只应有表头无数据行");
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void workbook_customerStatusCells_translatedToChinese() {
        // 中文化走数据字典: translateCustomers 就地转换后由 workbook 纯写出(2026-12-01 裁决)
        when(dictService.labelMapByCode(CustomerDetailExportService.DICT_CUSTOMER_STATUS))
                .thenReturn(java.util.Map.of("normal", "正常", "warning", "预警", "expired", "已超期", "archived", "已归档"));
        when(dictService.labelMapByCode(CustomerDetailExportService.DICT_PROTECTION_STATUS))
                .thenReturn(java.util.Map.of("active", "保护期内"));

        BizCustomer c = customer(1L, "KH001", "甲公司");
        c.setStatus("normal");
        c.setProtectionStatus("active");
        newService().translateCustomers(List.of(c));

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        CustomerExportWorkbook.write(out, List.of(c), new CustomerExportDetailRows());

        // 主表列序: …备注(21), 状态(22), 保护状态(23), 负责人(24)…(与 BizCustomer @ExcelProperty 声明序一致)
        List<?> rows = EasyExcelFactory
                .read(new ByteArrayInputStream(out.toByteArray())).sheet(0).doReadSync();
        assertEquals(1, rows.size());
        java.util.Map<?, ?> row = (java.util.Map<?, ?>) rows.get(0);
        assertEquals("正常", row.get(22), "状态列须出字典中文标签(2026-12-01 中文化裁决)");
        assertEquals("保护期内", row.get(23), "保护状态列须出字典中文标签");
    }

    @Test
    void translateCustomers_missingDictEntries_passthroughRawCodes() {
        // 字典缺码/空字典 → 原样透出(新状态码上线不至于导出丢值); null 保持 null
        when(dictService.labelMapByCode(CustomerDetailExportService.DICT_CUSTOMER_STATUS))
                .thenReturn(java.util.Map.of());
        when(dictService.labelMapByCode(CustomerDetailExportService.DICT_PROTECTION_STATUS))
                .thenReturn(java.util.Map.of());
        BizCustomer c = customer(1L, "KH001", "甲公司");
        c.setStatus("weird_new_code");
        c.setProtectionStatus(null);
        newService().translateCustomers(List.of(c));
        assertEquals("weird_new_code", c.getStatus(), "字典缺码原样透出");
        assertNull(c.getProtectionStatus(), "空值保持空, 不产生字符串 'null'");
    }

    // ===== 明细装配: 联入客户编号/名称、排序、录入人回填、期间标签 =====

    @Test
    void buildRows_joinsCustomerCodeNameAndSortsDeterministically() {
        BizCustomer c1 = customer(1L, "KH001", "甲公司");
        BizCustomer c2 = customer(2L, "KH002", "乙公司");
        BizContact contactOf2 = new BizContact();
        contactOf2.setCustomerId(2L);
        contactOf2.setId(21L);
        contactOf2.setName("李四");
        BizContact contactOf1 = new BizContact();
        contactOf1.setCustomerId(1L);
        contactOf1.setId(11L);
        contactOf1.setName("张三");

        BizInvoice invoiceVoided = new BizInvoice();
        invoiceVoided.setCustomerId(1L);
        invoiceVoided.setId(31L);
        invoiceVoided.setInvoiceDate(LocalDate.of(2026, 5, 1));
        invoiceVoided.setAmount(new BigDecimal("100.50"));
        invoiceVoided.setStatus("voided");
        invoiceVoided.setVoidedReason("发票抬头开错");
        invoiceVoided.setCreatedBy(9L);

        BizPayment payment = new BizPayment();
        payment.setCustomerId(1L);
        payment.setId(41L);
        payment.setPaymentDate(LocalDate.of(2026, 6, 1));
        payment.setPaymentAmount(new BigDecimal("80.00"));
        payment.setCreatedBy(9L);

        BizCustomerStageAmount stage = new BizCustomerStageAmount();
        stage.setCustomerId(2L);
        stage.setId(51L);
        stage.setPeriodYear(2026);
        stage.setPeriodType("H1");
        stage.setInvoiceAmount(new BigDecimal("300"));

        when(contactMapper.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(new ArrayList<>(List.of(contactOf2, contactOf1)));
        when(invoiceMapper.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(new ArrayList<>(List.of(invoiceVoided)));
        when(paymentMapper.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(new ArrayList<>(List.of(payment)));
        when(stageAmountMapper.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(new ArrayList<>(List.of(stage)));
        // 台账状态标签来自数据字典(2026-12-01 中文化), mock 三码映射
        when(dictService.labelMapByCode(CustomerDetailExportService.DICT_FINANCE_STATUS))
                .thenReturn(java.util.Map.of("pending", "待确认", "confirmed", "已确认", "voided", "已作废"));
        SysUser u = new SysUser();
        u.setId(9L);
        u.setRealName("王录入");
        when(userMapper.selectBatchIds(anyCollection())).thenReturn(List.of(u));

        CustomerExportDetailRows rows = newService().buildRows(new ArrayList<>(List.of(c1, c2)), true, true);

        // 联系人按 customerId 升序(入参乱序), 编号/名称联自主表
        assertEquals(2, rows.getContacts().size());
        assertEquals("KH001", rows.getContacts().get(0).getCustomerCode());
        assertEquals("张三", rows.getContacts().get(0).getName());
        assertEquals("乙公司", rows.getContacts().get(1).getCustomerName());
        // 作废开票一并导出(Q3), 状态出中文(2026-12-01 中文化裁决), 带作废原因与录入人姓名
        assertEquals(1, rows.getInvoices().size());
        assertEquals("已作废", rows.getInvoices().get(0).getStatus());
        assertEquals("发票抬头开错", rows.getInvoices().get(0).getVoidedReason());
        assertEquals("王录入", rows.getInvoices().get(0).getCreatedByName());
        assertEquals(1, rows.getPayments().size());
        assertEquals("王录入", rows.getPayments().get(0).getCreatedByName());
        // 期间标签(H1=上半年)
        assertEquals(1, rows.getStageAmounts().size());
        assertEquals("2026年上半年", rows.getStageAmounts().get(0).getPeriodLabel());
    }

    @Test
    void buildRows_sourceTranslatedViaLedgerSourceDict() {
        // 【客户导出中文化 2026-12-01 补种】来源列走 ledger_source 字典; 字典缺码原样透出
        BizCustomer c1 = customer(1L, "KH001", "甲公司");
        BizInvoice inv = new BizInvoice();
        inv.setCustomerId(1L);
        inv.setId(1L);
        inv.setStatus("confirmed");
        inv.setSource("manual");
        inv.setCreatedBy(9L);
        inv.setInvoiceDate(LocalDate.of(2026, 6, 1));
        BizPayment pay = new BizPayment();
        pay.setCustomerId(1L);
        pay.setId(2L);
        pay.setStatus("confirmed");
        pay.setSource("weird_channel");
        pay.setCreatedBy(9L);
        pay.setPaymentDate(LocalDate.of(2026, 6, 2));
        pay.setPaymentAmount(new BigDecimal("1.00"));
        when(invoiceMapper.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(new ArrayList<>(List.of(inv)));
        when(paymentMapper.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(new ArrayList<>(List.of(pay)));
        when(stageAmountMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(new ArrayList<>());
        when(dictService.labelMapByCode(CustomerDetailExportService.DICT_LEDGER_SOURCE))
                .thenReturn(java.util.Map.of("manual", "手工录入"));
        when(dictService.labelMapByCode(CustomerDetailExportService.DICT_FINANCE_STATUS))
                .thenReturn(java.util.Map.of("confirmed", "已确认"));
        when(userMapper.selectBatchIds(anyCollection())).thenReturn(List.of());

        CustomerExportDetailRows rows = newService().buildRows(new ArrayList<>(List.of(c1)), true, true);

        assertEquals("手工录入", rows.getInvoices().get(0).getSource(), "来源列经 ledger_source 字典出中文");
        assertEquals("已确认", rows.getInvoices().get(0).getStatus());
        assertEquals("weird_channel", rows.getPayments().get(0).getSource(), "字典缺码原样透出");
    }

    @Test
    void buildRows_dropsDetailsForCustomersMissingFromMainTable() {
        BizCustomer c1 = customer(1L, "KH001", "甲公司");
        BizContact orphan = new BizContact();
        orphan.setCustomerId(999L); // 不在主表行内(模拟并发可见性变更)
        orphan.setId(1L);
        when(contactMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(new ArrayList<>(List.of(orphan)));

        CustomerExportDetailRows rows = newService().buildRows(new ArrayList<>(List.of(c1)), true, true);
        assertTrue(rows.getContacts().isEmpty(), "明细客户集合须为主表集合的严格子集");
    }

    // ===== 分批 IN 与熔断(Q4) =====

    @Test
    void buildRows_batchesCustomerIdsEvery500() {
        List<BizCustomer> customers = new ArrayList<>();
        for (long i = 1; i <= 1200; i++) {
            customers.add(customer(i, "KH" + i, "公司" + i));
        }
        when(contactMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(new ArrayList<>());
        when(invoiceMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(new ArrayList<>());
        when(paymentMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(new ArrayList<>());
        when(stageAmountMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(new ArrayList<>());

        newService().buildRows(customers, true, true);

        // 1200 客户 → 每表 500/500/200 三批
        verify(contactMapper, times(3)).selectList(any(LambdaQueryWrapper.class));
        verify(invoiceMapper, times(3)).selectList(any(LambdaQueryWrapper.class));
        verify(paymentMapper, times(3)).selectList(any(LambdaQueryWrapper.class));
        verify(stageAmountMapper, times(3)).selectList(any(LambdaQueryWrapper.class));
    }

    @Test
    void buildRows_capsSheetAt100kAndWarns() {
        BizCustomer c1 = customer(1L, "KH001", "甲公司");
        List<BizInvoice> tooMany = new ArrayList<>();
        for (long i = 1; i <= CustomerDetailExportService.SHEET_ROW_CAP + 1; i++) {
            BizInvoice inv = new BizInvoice();
            inv.setCustomerId(1L);
            inv.setId(i);
            tooMany.add(inv);
        }
        when(invoiceMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(tooMany);

        Logger svcLogger = (Logger) LoggerFactory.getLogger(CustomerDetailExportService.class);
        ListAppender<ILoggingEvent> events = new ListAppender<>();
        events.start();
        svcLogger.addAppender(events);
        try {
            CustomerExportDetailRows rows = newService().buildRows(new ArrayList<>(List.of(c1)), true, true);
            assertEquals(CustomerDetailExportService.SHEET_ROW_CAP, rows.getInvoices().size(),
                    "开票明细须在 10 万行熔断截断(Q4)");
            assertTrue(events.list.stream().anyMatch(e -> e.getLevel() == Level.WARN
                    && e.getFormattedMessage().contains("开票记录")), "熔断须落 WARN 日志");
        } finally {
            svcLogger.detachAppender(events);
        }
    }

    @Test
    void buildRows_noCustomers_skipsAllDetailQueries() {
        CustomerExportDetailRows rows = newService().buildRows(new ArrayList<>(), true, true);
        assertEquals(0, rows.getContacts().size());
        verifyNoInteractions(contactMapper, invoiceMapper, paymentMapper, stageAmountMapper, userMapper);
        verify(contactMapper, never()).selectList(any(LambdaQueryWrapper.class));
    }

    // ===== 【EXPORT-FIELD-SCOPE-DELTA-20261208】明细页签按字段码裁剪: 开关为假时该类明细不查库 =====

    @Test
    void buildRows_contactsOnly_skipsFinanceQueriesAndReportsFlags() {
        BizCustomer c1 = customer(1L, "KH001", "甲公司");
        BizContact contact = new BizContact();
        contact.setCustomerId(1L);
        contact.setId(11L);
        when(contactMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(new ArrayList<>(List.of(contact)));

        CustomerExportDetailRows rows = newService().buildRows(new ArrayList<>(List.of(c1)), true, false);

        assertTrue(rows.isIncludeContacts(), "联系人开关照传入值置位");
        assertEquals(1, rows.getContacts().size());
        assertFalse(rows.isIncludeFinance(), "财务开关为假(写出时不生成财务类页签)");
        // 财务类三类明细一次都不查库, 也不取台账状态字典
        verifyNoInteractions(invoiceMapper, paymentMapper, stageAmountMapper);
        verify(dictService, never()).labelMapByCode(CustomerDetailExportService.DICT_FINANCE_STATUS);
    }

    @Test
    void buildRows_financeOnly_skipsContactQueriesAndReportsFlags() {
        BizCustomer c1 = customer(1L, "KH001", "甲公司");
        BizInvoice invoice = new BizInvoice();
        invoice.setCustomerId(1L);
        invoice.setId(31L);
        when(invoiceMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(new ArrayList<>(List.of(invoice)));

        CustomerExportDetailRows rows = newService().buildRows(new ArrayList<>(List.of(c1)), false, true);

        assertFalse(rows.isIncludeContacts(), "联系人开关为假(写出时不生成联系人页签)");
        assertTrue(rows.isIncludeFinance());
        assertEquals(1, rows.getInvoices().size());
        assertEquals(0, rows.getContacts().size());
        verifyNoInteractions(contactMapper);
    }

    @Test
    void buildRows_neitherSwitch_queriesNoDetailAtAll() {
        BizCustomer c1 = customer(1L, "KH001", "甲公司");

        CustomerExportDetailRows rows = newService().buildRows(new ArrayList<>(List.of(c1)), false, false);

        assertFalse(rows.isIncludeContacts());
        assertFalse(rows.isIncludeFinance());
        assertTrue(rows.getContacts().isEmpty() && rows.getInvoices().isEmpty()
                && rows.getPayments().isEmpty() && rows.getStageAmounts().isEmpty());
        verifyNoInteractions(contactMapper, invoiceMapper, paymentMapper, stageAmountMapper, userMapper, dictService);
    }

    @Test
    void buildRows_noCustomers_stillReportsSwitches() {
        // 空结果也要把标记带回去: 工作簿据此决定写不写空表头的明细页签(与有数据时一致)
        CustomerExportDetailRows rows = newService().buildRows(new ArrayList<>(), true, false);
        assertTrue(rows.isIncludeContacts());
        assertFalse(rows.isIncludeFinance());
    }
}
