package com.aigicrm.module.sea.service;

import com.aigicrm.common.engine.ExportAuditService;
import com.aigicrm.module.customer.dto.CustomerContactExportRow;
import com.aigicrm.module.customer.dto.CustomerExportDetailRows;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.customer.mapper.BizCustomerMapper;
import com.aigicrm.module.customer.service.CustomerDetailExportService;
import com.aigicrm.module.sea.dto.SeaPoolExportRow;
import com.aigicrm.module.sea.entity.BizSeaPool;
import com.aigicrm.module.system.entity.SysDept;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.service.SysDictService;
import com.aigicrm.security.SecurityUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 【SEA-EXPORT-DELTA-20261201】公海导出装配钉：行映射(入池天数/池状态字典/缺码透出/办事处大区联查)
 *  + 工作簿页签镜像(公海列表+四明细=客户导出同一 Row 模型)+明细委托。 */
class SeaExportServiceTest {

    private BizSeaPool pool(long id, long customerId, String status, String reason, int daysAgo) {
        BizSeaPool sp = new BizSeaPool();
        sp.setId(id);
        sp.setCustomerId(customerId);
        sp.setPoolId(7L);
        sp.setStatus(status);
        sp.setEnterReason(reason);
        sp.setEnterDate(LocalDateTime.now().minusDays(daysAgo).withNano(0));
        sp.setCustomerCode("KH00" + id);
        sp.setCustomerName("公海公司" + id);
        sp.setIndustry("冶金");
        sp.setPoolName("山西公海池");
        sp.setOriginalOwnerName("李原负责");
        return sp;
    }

    private SeaExportService newService(SeaService seaService, SysDictService dictService,
                                        BizCustomerMapper customerMapper, SysDeptMapper deptMapper) {
        return new SeaExportService(seaService, allSheetsDetailService(), dictService, customerMapper, deptMapper,
                mock(ExportAuditService.class));
    }

    /** 明细装配的替身: 不管开关是什么, 都回「两个标记都打开」的明细(前几条用例只看公海主表与页签镜像)。 */
    private static CustomerDetailExportService allSheetsDetailService() {
        CustomerDetailExportService detailService = mock(CustomerDetailExportService.class);
        when(detailService.buildRows(any(), anyBoolean(), anyBoolean())).thenReturn(detail(true, true));
        return detailService;
    }

    /** 【EXPORT-FIELD-SCOPE-DELTA-20261208】明细对象: 两个标记按参数置位, 明细行留空。 */
    private static CustomerExportDetailRows detail(boolean contacts, boolean finance) {
        CustomerExportDetailRows d = new CustomerExportDetailRows();
        d.setIncludeContacts(contacts);
        d.setIncludeFinance(finance);
        return d;
    }

    @Test
    void rows_mappedWithDictLabelsAndDaysCalc() {
        BizSeaPool available = pool(1L, 100L, "available", "保护期满", 3);
        BizSeaPool weird = pool(2L, 101L, "weird_status", "放弃客户", 0);
        SeaService seaService = mock(SeaService.class);
        when(seaService.exportList(null, null, null, null, null, null))
                .thenReturn(new ArrayList<>(List.of(available, weird)));

        BizCustomer c1 = new BizCustomer();
        c1.setId(100L);
        c1.setOfficeId(11L);
        c1.setRegionId(12L);
        BizCustomer c2 = new BizCustomer();
        c2.setId(101L);
        BizCustomerMapper customerMapper = mock(BizCustomerMapper.class);
        when(customerMapper.selectBatchIds(anyCollection())).thenReturn(List.of(c1, c2));
        SysDeptMapper deptMapper = mock(SysDeptMapper.class);
        SysDept office = new SysDept();
        office.setDeptName("山西办事处");
        SysDept region = new SysDept();
        region.setDeptName("华北 大区");
        when(deptMapper.selectById(11L)).thenReturn(office);
        when(deptMapper.selectById(12L)).thenReturn(region);
        when(deptMapper.selectById(21L)).thenReturn(null);
        c2.setOfficeId(21L);
        c2.setRegionId(21L);
        SysDictService dictService = mock(SysDictService.class);
        when(dictService.labelMapByCode(SeaExportService.DICT_SEA_POOL_STATUS))
                .thenReturn(Map.of("available", "待捞取"));

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        SeaExportService svc = newService(seaService, dictService, customerMapper, deptMapper);
        svc.writeExport(out, null, null, null, null, null, null);

        // 直接经 POI 校验写出结果(与模板/客户导出测试同款手法)
        try (XSSFWorkbook wb = new XSSFWorkbook(new java.io.ByteArrayInputStream(out.toByteArray()))) {
            assertEquals(5, wb.getNumberOfSheets(), "公海列表+四明细页签");
            assertEquals("公海列表", wb.getSheetName(0));
            Row head = wb.getSheetAt(0).getRow(0);
            assertEquals(11, head.getLastCellNum(), "公海视角 11 列");
            assertEquals("客户编号", head.getCell(0).getStringCellValue());
            assertEquals("池状态", head.getCell(10).getStringCellValue());
            // 行 1: available → 待捞取, 入池天数=3(导出当日-进入日), 办事处/大区联查
            Row row1 = wb.getSheetAt(0).getRow(1);
            assertEquals("KH001", row1.getCell(0).getStringCellValue());
            assertEquals("山西公海池", row1.getCell(3).getStringCellValue());
            assertEquals("山西办事处", row1.getCell(4).getStringCellValue());
            assertEquals("华北 大区", row1.getCell(5).getStringCellValue());
            assertEquals(3, (int) row1.getCell(8).getNumericCellValue(), "入池天数=导出当日-进入日");
            assertEquals("保护期满", row1.getCell(9).getStringCellValue(), "入池原因已是中文原样导出");
            assertEquals("待捞取", row1.getCell(10).getStringCellValue(), "池状态经字典出中文");
            // 行 2: 字典缺码原样透出(R4 口径); 部门查无→空单元格(EasyExcel null→空白)
            Row row2 = wb.getSheetAt(0).getRow(2);
            assertEquals("weird_status", row2.getCell(10).getStringCellValue());
            assertTrue(row2.getCell(4) == null || row2.getCell(4).getStringCellValue().isEmpty(),
                    "部门查无时办事处为空单元格");
            // 明细页签列头=客户导出同一 Row 模型
            Row contactHead = wb.getSheetAt(1).getRow(0);
            assertNotNull(contactHead, "明细页签带列头空表");
            int contactCols = 0;
            for (java.lang.reflect.Field f : CustomerContactExportRow.class.getDeclaredFields()) {
                if (f.isAnnotationPresent(com.alibaba.excel.annotation.ExcelProperty.class)) contactCols++;
            }
            assertEquals(contactCols, contactHead.getLastCellNum(), "联系人列头=导出同一模型");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void rows_emptySea_skipsCustomerQueries() {
        SeaService seaService = mock(SeaService.class);
        when(seaService.exportList(any(), any(), any(), any(), any(), any())).thenReturn(List.of());
        BizCustomerMapper customerMapper = mock(BizCustomerMapper.class);
        SeaExportService svc = newService(seaService, mock(SysDictService.class), customerMapper, mock(SysDeptMapper.class));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        svc.writeExport(out, null, null, null, null, null, null);
        // 空结果不查客户/明细; 工作簿仍写出(空表头)
        org.mockito.Mockito.verifyNoInteractions(customerMapper);
        try (XSSFWorkbook wb = new XSSFWorkbook(new java.io.ByteArrayInputStream(out.toByteArray()))) {
            assertEquals(5, wb.getNumberOfSheets());
            assertEquals(1, wb.getSheetAt(0).getPhysicalNumberOfRows(), "仅表头一行(空数据)");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void workbook_directWrite_producesDataRow() {
        SeaPoolExportRow r = new SeaPoolExportRow();
        r.setCustomerCode("KH001");
        r.setCustomerName("手工公司");
        r.setEnterDate(LocalDate.now());
        r.setDaysInSea(3);
        r.setStatus("待捞取");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        SeaExportWorkbook.write(out, List.of(r), new CustomerExportDetailRows());
        List<?> easyRows = com.alibaba.excel.EasyExcelFactory
                .read(new java.io.ByteArrayInputStream(out.toByteArray())).sheet(0).doReadSync();
        assertEquals(1, easyRows.size(), "直写单行(含 LocalDate)应产出 1 数据行");
    }

    @Test
    void rows_customerDetailWiredThroughDetailService() {
        // 明细页签数据来自 CustomerDetailExportService.buildRows(同一装配/熔断口径)
        CustomerDetailExportService detailService = mock(CustomerDetailExportService.class);
        when(detailService.buildRows(any(), anyBoolean(), anyBoolean())).thenReturn(detail(true, true));
        BizCustomer c1 = new BizCustomer();
        c1.setId(100L);
        BizSeaPool available = pool(1L, 100L, "available", "离职交接", 1);
        SeaService seaService = mock(SeaService.class);
        when(seaService.exportList(any(), any(), any(), any(), any(), any()))
                .thenReturn(new ArrayList<>(List.of(available)));
        BizCustomerMapper customerMapper = mock(BizCustomerMapper.class);
        when(customerMapper.selectBatchIds(anyCollection())).thenReturn(List.of(c1));
        SysDictService dictService = mock(SysDictService.class);
        when(dictService.labelMapByCode(SeaExportService.DICT_SEA_POOL_STATUS)).thenReturn(Map.of());
        SeaExportService svc = new SeaExportService(seaService, detailService, dictService,
                customerMapper, mock(SysDeptMapper.class), mock(ExportAuditService.class));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // 测试线程没有登录态: 两个字段码都没有 → 两个开关都是假, 原样透传给装配
        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            svc.writeExport(out, null, null, null, null, null, null);
        }
        org.mockito.Mockito.verify(detailService).buildRows(any(), eq(false), eq(false));
        try (XSSFWorkbook wb = new XSSFWorkbook(new java.io.ByteArrayInputStream(out.toByteArray()))) {
            assertNotNull(wb.getSheetAt(2).getRow(0), "替身回的是全量明细: 开票记录页签列头照常写出(写出只认标记)");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    // ===== 【EXPORT-FIELD-SCOPE-DELTA-20261208】开关按字段码透传 + 明细页签随标记 + 导出留痕 =====

    private SeaExportService serviceWithAnsweringDetail(SeaService seaService, BizCustomerMapper customerMapper,
                                                        CustomerDetailExportService detailService,
                                                        ExportAuditService exportAudit) {
        // 替身按传入的开关回明细对象(模拟真实装配: 标记=开关, 明细行留空)
        when(detailService.buildRows(any(), anyBoolean(), anyBoolean()))
                .thenAnswer(inv -> detail(inv.getArgument(1), inv.getArgument(2)));
        SysDictService dictService = mock(SysDictService.class);
        when(dictService.labelMapByCode(SeaExportService.DICT_SEA_POOL_STATUS)).thenReturn(Map.of());
        return new SeaExportService(seaService, detailService, dictService, customerMapper,
                mock(SysDeptMapper.class), exportAudit);
    }

    @Test
    void exportSwitches_followFieldCodes_andAuditRecordsTrimmedSheets() {
        BizSeaPool available = pool(1L, 100L, "available", "保护期满", 3);
        SeaService seaService = mock(SeaService.class);
        when(seaService.exportList(any(), any(), any(), any(), any(), any()))
                .thenReturn(new ArrayList<>(List.of(available)));
        BizCustomerMapper customerMapper = mock(BizCustomerMapper.class);
        CustomerDetailExportService detailService = mock(CustomerDetailExportService.class);
        ExportAuditService exportAudit = mock(ExportAuditService.class);
        SeaExportService svc = serviceWithAnsweringDetail(seaService, customerMapper, detailService, exportAudit);
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        // 只有 contact:view、没有 finance:view
        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            sec.when(() -> SecurityUtils.hasAuthority("contact:view")).thenReturn(true);
            sec.when(() -> SecurityUtils.hasAuthority("finance:view")).thenReturn(false);
            svc.writeExport(out, null, null, null, null, null, null);

            verify(detailService).buildRows(any(), eq(true), eq(false));
        }
        List<String> sheets;
        try (XSSFWorkbook wb = new XSSFWorkbook(new java.io.ByteArrayInputStream(out.toByteArray()))) {
            sheets = new ArrayList<>();
            for (int i = 0; i < wb.getNumberOfSheets(); i++) {
                sheets.add(wb.getSheetName(i));
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        assertEquals(List.of("公海列表", "联系人"), sheets, "缺 finance:view: 文件里不生成财务类页签");
        ArgumentCaptor<ExportAuditService.RowCounts> counts = ArgumentCaptor.forClass(ExportAuditService.RowCounts.class);
        verify(exportAudit).recordExport(eq(ExportAuditService.MODULE_CUSTOMER), eq("公海导出"), any(), counts.capture(),
                eq("页签已按权限裁剪（不含：开票记录、回款记录、阶段金额）"));
        assertEquals(Map.of("公海列表", 1, "联系人", 0), counts.getValue().asMap(),
                "行数只列实际写出的页签(联系人页签没有数据行记 0; 被裁的财务类页签不列)");
    }

    @Test
    void exportAudit_fullCodes_noTrimNote() {
        BizSeaPool available = pool(1L, 100L, "available", "保护期满", 3);
        SeaService seaService = mock(SeaService.class);
        when(seaService.exportList(any(), any(), any(), any(), any(), any()))
                .thenReturn(new ArrayList<>(List.of(available)));
        CustomerDetailExportService detailService = mock(CustomerDetailExportService.class);
        ExportAuditService exportAudit = mock(ExportAuditService.class);
        SeaExportService svc = serviceWithAnsweringDetail(seaService, mock(BizCustomerMapper.class), detailService,
                exportAudit);
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            sec.when(() -> SecurityUtils.hasAuthority("contact:view")).thenReturn(true);
            sec.when(() -> SecurityUtils.hasAuthority("finance:view")).thenReturn(true);
            svc.writeExport(out, null, null, null, null, null, null);
        }

        verify(detailService).buildRows(any(), eq(true), eq(true));
        verify(exportAudit).recordExport(eq(ExportAuditService.MODULE_CUSTOMER), eq("公海导出"), eq(List.of()), any(),
                org.mockito.ArgumentMatchers.isNull());
        try (XSSFWorkbook wb = new XSSFWorkbook(new java.io.ByteArrayInputStream(out.toByteArray()))) {
            assertEquals(5, wb.getNumberOfSheets(), "权限齐全: 公海列表 + 四个明细页签");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
