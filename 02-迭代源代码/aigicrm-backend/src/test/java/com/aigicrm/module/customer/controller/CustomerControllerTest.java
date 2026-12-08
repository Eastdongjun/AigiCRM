package com.aigicrm.module.customer.controller;

import com.aigicrm.common.BusinessException;
import com.aigicrm.common.engine.CustomerAccessService;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.customer.service.CustomerService;
import com.aigicrm.module.sea.service.SeaService;
import com.aigicrm.security.SecurityUtils;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.Map;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

// 【EXPORT-FIELD-SCOPE-DELTA-20261208】/export 导出留痕后 CustomerController 构造多一个 ExportAuditService,
// 下面每处构造的最后一个 mock 即它(本类测的是 release/财务掩码/幂等解析, 不走导出留痕)
class CustomerControllerTest {

    @Test
    void release_rejectsNonOwnerBeforeSeaMutation() {
        CustomerService customerService = mock(CustomerService.class);
        SeaService seaService = mock(SeaService.class);
        CustomerAccessService accessService = mock(CustomerAccessService.class);
        BizCustomer customer = customer(11L, 200L);
        when(customerService.getById(11L)).thenReturn(customer);
        CustomerController controller = new CustomerController(customerService, seaService, mock(com.aigicrm.common.idempotency.IdempotencyService.class), accessService, mock(com.aigicrm.module.customer.service.CustomerEventService.class), mock(com.aigicrm.module.customer.service.CustomerDetailExportService.class), mock(com.aigicrm.common.engine.ExportAuditService.class));

        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::getCurrentUserId).thenReturn(100L);
            security.when(SecurityUtils::getCurrentDataScope).thenReturn("self");

            releaseRejected(controller, Map.of("reason", "放弃客户"));
        }
        verifyNoInteractions(seaService);
        verify(customerService, never()).removeAllShares(11L);
    }

    @Test
    void release_rejectsWhenOfficeHasNoEnabledPool() {
        CustomerService customerService = mock(CustomerService.class);
        SeaService seaService = mock(SeaService.class);
        CustomerAccessService accessService = mock(CustomerAccessService.class);
        BizCustomer customer = customer(11L, 100L);
        customer.setOfficeId(7L);
        when(customerService.getById(11L)).thenReturn(customer);
        when(seaService.matchSeaConfig(7L)).thenReturn(null);
        CustomerController controller = new CustomerController(customerService, seaService, mock(com.aigicrm.common.idempotency.IdempotencyService.class), accessService, mock(com.aigicrm.module.customer.service.CustomerEventService.class), mock(com.aigicrm.module.customer.service.CustomerDetailExportService.class), mock(com.aigicrm.common.engine.ExportAuditService.class));

        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::getCurrentUserId).thenReturn(100L);
            security.when(SecurityUtils::getCurrentDataScope).thenReturn("self");

            releaseRejected(controller, Map.of());
        }
        verify(seaService, never()).addToSea(anyLong(), anyString());
        verify(customerService, never()).removeAllShares(11L);
    }

    @Test
    void release_movesCustomerAndRemovesSharesAfterGuardsPass() {
        CustomerService customerService = mock(CustomerService.class);
        SeaService seaService = mock(SeaService.class);
        CustomerAccessService accessService = mock(CustomerAccessService.class);
        BizCustomer customer = customer(11L, 100L);
        customer.setOfficeId(7L);
        when(customerService.getById(11L)).thenReturn(customer);
        when(seaService.matchSeaConfig(7L)).thenReturn(1L);
        CustomerController controller = new CustomerController(customerService, seaService, mock(com.aigicrm.common.idempotency.IdempotencyService.class), accessService, mock(com.aigicrm.module.customer.service.CustomerEventService.class), mock(com.aigicrm.module.customer.service.CustomerDetailExportService.class), mock(com.aigicrm.common.engine.ExportAuditService.class));

        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::getCurrentUserId).thenReturn(100L);
            security.when(SecurityUtils::getCurrentDataScope).thenReturn("self");

            controller.release(11L, Map.of("reason", "客户主动放弃"));
        }
        verify(seaService).addToSea(11L, "客户主动放弃");
        verify(customerService).removeAllShares(11L);
    }

    @Test
    void financeEndpoints_redactDataWithoutFinancePermission() {
        CustomerService customerService = mock(CustomerService.class);
        SeaService seaService = mock(SeaService.class);
        CustomerAccessService accessService = mock(CustomerAccessService.class);
        when(customerService.getInvoices(11L)).thenReturn(List.of());
        when(customerService.getInvoiceSummary(11L)).thenReturn(Map.of("totalCount", 4, "totalAmount", 120));
        CustomerController controller = new CustomerController(customerService, seaService, mock(com.aigicrm.common.idempotency.IdempotencyService.class), accessService, mock(com.aigicrm.module.customer.service.CustomerEventService.class), mock(com.aigicrm.module.customer.service.CustomerDetailExportService.class), mock(com.aigicrm.common.engine.ExportAuditService.class));

        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(() -> SecurityUtils.hasAuthority("finance:view")).thenReturn(false);
            controller.getInvoices(11L);
            controller.getInvoiceSummary(11L);
        }
        verify(customerService, never()).getInvoices(11L);
        verify(customerService, never()).getInvoiceSummary(11L);
    }

    @Test
    void contactsEndpoint_doesNotQueryWithoutContactPermission() {
        CustomerService customerService = mock(CustomerService.class);
        CustomerController controller = new CustomerController(customerService, mock(SeaService.class),
                mock(com.aigicrm.common.idempotency.IdempotencyService.class), mock(CustomerAccessService.class),
                mock(com.aigicrm.module.customer.service.CustomerEventService.class), mock(com.aigicrm.module.customer.service.CustomerDetailExportService.class), mock(com.aigicrm.common.engine.ExportAuditService.class));
        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(() -> SecurityUtils.hasAuthority("contact:view")).thenReturn(false);
            controller.getContacts(11L);
        }
        verify(customerService, never()).getContacts(11L);
    }

    @Test
    void groupNamesEndpoint_delegatesToService() {
        CustomerService customerService = mock(CustomerService.class);
        when(customerService.listGroupNames()).thenReturn(List.of("陕煤集团"));
        CustomerController controller = new CustomerController(customerService, mock(SeaService.class),
                mock(com.aigicrm.common.idempotency.IdempotencyService.class), mock(CustomerAccessService.class),
                mock(com.aigicrm.module.customer.service.CustomerEventService.class), mock(com.aigicrm.module.customer.service.CustomerDetailExportService.class), mock(com.aigicrm.common.engine.ExportAuditService.class));

        assertEquals(List.of("陕煤集团"), controller.groupNames().getData());
        verify(customerService).listGroupNames();
    }

    private BizCustomer customer(Long id, Long ownerId) {
        BizCustomer customer = new BizCustomer();
        customer.setId(id);
        customer.setOwnerId(ownerId);
        return customer;
    }

    /**
     * 【L3 2026-10-08】userIds/officeIds CSV 解析:去重(officeIds 下游 in 条件此前不去重)
     * + 上限 200 截断(防构造巨型 IN 放大查询);脏值跳过/空串返回 null 的既有容错语义不变。
     */
    @Test
    void parseLongCsv_dedupesAndCapsAtTwoHundred() {
        assertEquals(List.of(1L, 2L), CustomerController.parseLongCsv("1,2,1"), "重复 id 必须去重");
        assertEquals(List.of(3L), CustomerController.parseLongCsv("3,x,"), "脏值跳过(既有容错)");
        assertEquals(List.of(), CustomerController.parseLongCsv(null));
        assertEquals(List.of(), CustomerController.parseLongCsv("x"));

        StringBuilder csv = new StringBuilder();
        for (int i = 1; i <= 250; i++) {
            if (i > 1) csv.append(',');
            csv.append(i);
        }
        List<Long> capped = CustomerController.parseLongCsv(csv.toString());
        assertEquals(200, capped.size(), "250 个 id 必须截断到 200");
        assertEquals(200L, capped.get(199), "截断保序取前 200");
    }

    // ===== 【E1 2026-10-21】阶段总额保存与发票端点统一 assertCanManageFinance =====
    // @PreAuthorize 本层不参与纯单测(无 Spring Security 过滤链), 断言落在曾实际拒绝
    // "仅持 finance:manage"用户的服务层对象校验上: gate 必须从 assertCanEdit 换成
    // assertCanManageFinance(CustomerAccessService: finance:manage 放行, 否则回退 assertCanEdit)。

    @Test
    void saveStageAmount_usesFinanceManageGate_notPlainEditGate() {
        CustomerService customerService = mock(CustomerService.class);
        CustomerAccessService accessService = mock(CustomerAccessService.class);
        CustomerController controller = new CustomerController(customerService, mock(SeaService.class),
                mock(com.aigicrm.common.idempotency.IdempotencyService.class), accessService,
                mock(com.aigicrm.module.customer.service.CustomerEventService.class), mock(com.aigicrm.module.customer.service.CustomerDetailExportService.class), mock(com.aigicrm.common.engine.ExportAuditService.class));

        controller.saveStageAmount(11L, stageAmountRequest());

        // gate 换成 assertCanManageFinance: "仅持 finance:manage"用户(非负责人)由此放行保存
        verify(accessService).assertCanManageFinance(11L);
        verify(accessService, never()).assertCanEdit(anyLong());
        // gate 通过即落服务(200 路径)
        verify(customerService).saveStageAmount(eq(11L), any(com.aigicrm.module.customer.dto.StageAmountRequest.class));
    }

    @Test
    void saveStageAmount_rejectedBeforeServiceWhenFinanceGateFails() {
        CustomerService customerService = mock(CustomerService.class);
        CustomerAccessService accessService = mock(CustomerAccessService.class);
        doThrow(new BusinessException("无权编辑该客户"))
                .when(accessService).assertCanManageFinance(11L);
        CustomerController controller = new CustomerController(customerService, mock(SeaService.class),
                mock(com.aigicrm.common.idempotency.IdempotencyService.class), accessService,
                mock(com.aigicrm.module.customer.service.CustomerEventService.class), mock(com.aigicrm.module.customer.service.CustomerDetailExportService.class), mock(com.aigicrm.common.engine.ExportAuditService.class));

        stageAmountRejected(controller, stageAmountRequest());
        verify(customerService, never())
                .saveStageAmount(anyLong(), any(com.aigicrm.module.customer.dto.StageAmountRequest.class));
    }

    private com.aigicrm.module.customer.dto.StageAmountRequest stageAmountRequest() {
        return new com.aigicrm.module.customer.dto.StageAmountRequest(
                java.time.LocalDate.now().getYear(), "H1",
                new java.math.BigDecimal("12.5"), null);
    }

    private BusinessException releaseRejected(CustomerController controller, Map<String, String> body) {
        return assertThrows(BusinessException.class, () -> controller.release(11L, body));
    }

    private BusinessException stageAmountRejected(CustomerController controller,
                                                   com.aigicrm.module.customer.dto.StageAmountRequest req) {
        return assertThrows(BusinessException.class, () -> controller.saveStageAmount(11L, req));
    }

    @Test
    void importTemplate_mirrorsExportWorkbookSheets() throws Exception {
        // 【导入模板=导出五页签一致 2026-12-01 用户拍板】模板镜像导出工作簿:
        // 客户列表(28 列=导入主表)+四明细空表(列头=导出同一 Row 模型)+填写说明; 导入解析只读 index 0。
        CustomerController controller = new CustomerController(
                mock(CustomerService.class), mock(SeaService.class),
                mock(com.aigicrm.common.idempotency.IdempotencyService.class),
                mock(com.aigicrm.common.engine.CustomerAccessService.class),
                mock(com.aigicrm.module.customer.service.CustomerEventService.class),
                mock(com.aigicrm.module.customer.service.CustomerDetailExportService.class), mock(com.aigicrm.common.engine.ExportAuditService.class));
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        controller.writeTemplateWorkbook(out);

        try (org.apache.poi.xssf.usermodel.XSSFWorkbook wb = new org.apache.poi.xssf.usermodel.XSSFWorkbook(
                new java.io.ByteArrayInputStream(out.toByteArray()))) {
            assertEquals(6, wb.getNumberOfSheets(), "模板应镜像导出的 5 页签+填写说明");
            assertEquals("客户列表", wb.getSheetName(0));
            assertEquals("联系人", wb.getSheetName(1));
            assertEquals("开票记录", wb.getSheetName(2));
            assertEquals("回款记录", wb.getSheetName(3));
            assertEquals("阶段金额", wb.getSheetName(4));
            assertEquals("填写说明", wb.getSheetName(5));
            // 主表表头 28 列, 与导出主表(BizCustomer @ExcelProperty)字面一致
            org.apache.poi.ss.usermodel.Row head = wb.getSheetAt(0).getRow(0);
            assertEquals(28, head.getLastCellNum(), "主表 28 列=导出主表字面一致(Q1=C)");
            assertEquals("编号", head.getCell(0).getStringCellValue());
            assertEquals("大区", head.getCell(27).getStringCellValue());
            // 示例行在数据行(列2=客户名称)
            assertEquals("示例：山西XX钢铁有限公司", wb.getSheetAt(0).getRow(1).getCell(1).getStringCellValue());
            // 明细页签列头数=导出同一 Row 模型的 @ExcelProperty 数
            assertEquals(countExcelProps(com.aigicrm.module.customer.dto.CustomerContactExportRow.class),
                    wb.getSheetAt(1).getRow(0).getLastCellNum(), "联系人列头=导出同一模型");
            assertEquals(countExcelProps(com.aigicrm.module.customer.dto.CustomerStageAmountExportRow.class),
                    wb.getSheetAt(4).getRow(0).getLastCellNum(), "阶段金额列头=导出同一模型");
            // 填写说明=表头+28 字段行
            assertEquals(29, wb.getSheetAt(5).getLastRowNum() + 1, "填写说明 28 字段逐行对应模板列序");
        }
    }

    private static int countExcelProps(Class<?> clazz) {
        int n = 0;
        for (java.lang.reflect.Field f : clazz.getDeclaredFields()) {
            if (f.isAnnotationPresent(com.alibaba.excel.annotation.ExcelProperty.class)) {
                n++;
            }
        }
        return n;
    }
}
