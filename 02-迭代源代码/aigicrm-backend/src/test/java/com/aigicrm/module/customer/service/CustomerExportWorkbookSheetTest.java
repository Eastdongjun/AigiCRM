package com.aigicrm.module.customer.service;

import com.aigicrm.module.customer.dto.CustomerContactExportRow;
import com.aigicrm.module.customer.dto.CustomerExportDetailRows;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.sea.dto.SeaPoolExportRow;
import com.aigicrm.module.sea.service.SeaExportWorkbook;
import com.alibaba.excel.EasyExcelFactory;
import com.alibaba.excel.ExcelReader;
import com.alibaba.excel.read.metadata.ReadSheet;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 【EXPORT-FIELD-SCOPE-DELTA-20261208】导出工作簿的明细页签随标记变化——用表格库把文件读回来核对页签名与行数。
 * 客户导出与公海导出共用同一处写出逻辑（{@link CustomerExportWorkbook#writeDetailSheets}），两个工作簿都验。
 * 开关怎么从字段码算出来，分别在装配侧（CustomerExportMultiSheetTest）与接口侧（PermissionBehaviorMatrixTest）验。
 */
class CustomerExportWorkbookSheetTest {

    private static final List<String> ALL_DETAIL = List.of("联系人", "开票记录", "回款记录", "阶段金额");

    private static CustomerExportDetailRows detail(boolean contacts, boolean finance) {
        CustomerExportDetailRows d = new CustomerExportDetailRows();
        d.setIncludeContacts(contacts);
        d.setIncludeFinance(finance);
        return d;
    }

    private static CustomerExportDetailRows detailWithOneContact(boolean contacts, boolean finance) {
        CustomerExportDetailRows d = detail(contacts, finance);
        CustomerContactExportRow row = new CustomerContactExportRow();
        row.setCustomerCode("KH001");
        row.setCustomerName("甲公司");
        d.getContacts().add(row);
        return d;
    }

    private static BizCustomer customer() {
        BizCustomer c = new BizCustomer();
        c.setId(1L);
        c.setCustomerCode("KH001");
        c.setCustomerName("甲公司");
        return c;
    }

    private static SeaPoolExportRow seaRow() {
        SeaPoolExportRow r = new SeaPoolExportRow();
        r.setCustomerCode("KH001");
        r.setCustomerName("甲公司");
        return r;
    }

    private static byte[] customerExport(CustomerExportDetailRows detail) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        CustomerExportWorkbook.write(out, List.of(customer()), detail);
        return out.toByteArray();
    }

    private static byte[] seaExport(CustomerExportDetailRows detail) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        SeaExportWorkbook.write(out, List.of(seaRow()), detail);
        return out.toByteArray();
    }

    /** 把工作簿读回来，返回页签名（按顺序）。 */
    private static List<String> sheetNames(byte[] workbook) {
        try (ExcelReader reader = EasyExcelFactory.read(new ByteArrayInputStream(workbook)).build()) {
            return reader.excelExecutor().sheetList().stream().map(ReadSheet::getSheetName).toList();
        }
    }

    /** 读回指定页签的数据行数（不含表头）。 */
    private static int dataRows(byte[] workbook, String sheetName) {
        return EasyExcelFactory.read(new ByteArrayInputStream(workbook)).sheet(sheetName).doReadSync().size();
    }

    // ===== 客户导出 =====

    @Test
    void customerExport_bothCodes_keepsFiveSheetsInLegacyOrder() {
        // 权限齐全的账号: 与裁剪前逐页签一致
        assertEquals(List.of("客户列表", "联系人", "开票记录", "回款记录", "阶段金额"),
                sheetNames(customerExport(detail(true, true))));
    }

    @Test
    void customerExport_contactsOnly_hasListAndContacts() {
        byte[] workbook = customerExport(detailWithOneContact(true, false));

        assertEquals(List.of("客户列表", "联系人"), sheetNames(workbook), "缺 finance:view: 不生成财务类页签");
        assertEquals(1, dataRows(workbook, "联系人"), "联系人页签仍是「表头 + 1 行」");
        assertEquals(1, dataRows(workbook, "客户列表"), "主表行数不受裁剪影响");
    }

    @Test
    void customerExport_financeOnly_hasListAndThreeFinanceSheets() {
        byte[] workbook = customerExport(detail(false, true));

        assertEquals(List.of("客户列表", "开票记录", "回款记录", "阶段金额"), sheetNames(workbook),
                "缺 contact:view: 不生成联系人页签, 财务类页签序号顺排前移");
    }

    @Test
    void customerExport_neitherCode_hasListOnly() {
        assertEquals(List.of("客户列表"), sheetNames(customerExport(detail(false, false))));
    }

    // ===== 公海导出（与客户导出共用同一处明细写出） =====

    @Test
    void seaExport_sheetsFollowFlags() {
        assertEquals(List.of("公海列表", "联系人", "开票记录", "回款记录", "阶段金额"),
                sheetNames(seaExport(detail(true, true))), "权限齐全: 5 个页签");
        assertEquals(List.of("公海列表", "联系人"), sheetNames(seaExport(detail(true, false))), "只有联系人查看");
        assertEquals(List.of("公海列表", "开票记录", "回款记录", "阶段金额"),
                sheetNames(seaExport(detail(false, true))), "只有财务查看");
        assertEquals(List.of("公海列表"), sheetNames(seaExport(detail(false, false))), "两个码都没有");
    }

    // ===== 标记是唯一的开关 =====

    @Test
    void excludedSheet_isNotWritten_evenIfRowsWerePopulated() {
        // 即使明细行集合里有数据(比如调用方没按开关裁), 只要标记为假就不写出——标记是写不写页签的唯一依据
        byte[] workbook = customerExport(detailWithOneContact(false, true));

        assertEquals(List.of("客户列表", "开票记录", "回款记录", "阶段金额"), sheetNames(workbook));
    }

    @Test
    void includedSheet_carriesItsRows() {
        byte[] workbook = customerExport(detailWithOneContact(true, false));

        assertEquals(1, dataRows(workbook, "联系人"), "标记为真时联系人行照常写出");
    }

    @Test
    void defaultDetail_writesNoDetailSheets() {
        // 新建的明细对象两个标记默认都是假: 没有显式打开就不生成明细页签
        assertEquals(List.of("客户列表"), sheetNames(customerExport(new CustomerExportDetailRows())));
        assertEquals(List.of("公海列表"), sheetNames(seaExport(new CustomerExportDetailRows())));
    }

    @Test
    void writeDetailSheets_returnsNextSheetNo() {
        com.alibaba.excel.ExcelWriter writer = EasyExcelFactory.write(new ByteArrayOutputStream()).build();
        try {
            assertEquals(1, CustomerExportWorkbook.writeDetailSheets(writer, detail(false, false), 1), "没写页签: 序号不动");
            assertEquals(2, CustomerExportWorkbook.writeDetailSheets(writer, detail(true, false), 1), "只写联系人: 下一个序号是 2");
        } finally {
            writer.finish();
        }
        com.alibaba.excel.ExcelWriter fullWriter = EasyExcelFactory.write(new ByteArrayOutputStream()).build();
        try {
            assertEquals(5, CustomerExportWorkbook.writeDetailSheets(fullWriter, detail(true, true), 1), "四个明细页签: 下一个序号是 5");
        } finally {
            fullWriter.finish();
        }
    }

    @Test
    void excludedSheets_namesTheDroppedSheetsInLegacyOrder() {
        assertEquals(List.of(), detail(true, true).excludedSheets(), "权限齐全: 没有被裁的页签");
        assertEquals(List.of("开票记录", "回款记录", "阶段金额"), detail(true, false).excludedSheets());
        assertEquals(List.of("联系人"), detail(false, true).excludedSheets());
        assertEquals(ALL_DETAIL, detail(false, false).excludedSheets());
    }
}
