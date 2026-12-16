package com.aigicrm.module.customer.service;

import cn.idev.excel.FastExcel;
import cn.idev.excel.context.AnalysisContext;
import cn.idev.excel.read.listener.ReadListener;
import com.aigicrm.module.customer.dto.CustomerContactExportRow;
import com.aigicrm.module.customer.dto.CustomerExportDetailRows;
import com.aigicrm.module.customer.dto.CustomerImportDTO;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.sea.dto.SeaPoolExportRow;
import com.aigicrm.module.sea.service.SeaExportWorkbook;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 【DEPENDENCY-CI-SCAN-DELTA-20261216】换 FastExcel（POI 5）之后，导出的 xlsx 在压缩包内部有一处不同：
 * 条目是流式写出的，大小和校验值写在条目后面的「数据描述符」里，而且是 8 字节（ZIP64）的写法。
 * 按压缩包末尾目录读的都读得了（Excel、WPS、解压工具、Commons Compress、POI）；
 * JDK 自带的 java.util.zip.ZipInputStream / ZipFile 按流顺序读、不查目录，在 JDK 21 上读不了这种写法。
 *
 * <p>这条测试钉住两件必须成立的事：导出的文件能被按目录读的 POI 整本打开、每一页每一格都在
 * （Excel 一类软件就是这么读的）；也能被导入那条路用的本库流式读取读回。
 * 以后要读 xlsx 只走 FastExcel.read(...) 或 POI，不要用 JDK 的 ZipInputStream / ZipFile。</p>
 */
class ExportedWorkbookReadersPinTest {

    private static final LocalDate REGISTER_DATE = LocalDate.of(2026, 1, 15);

    private static byte[] customerExport() {
        BizCustomer c = new BizCustomer();
        c.setCustomerCode("KH001");
        c.setCustomerName("甲公司");
        c.setHasTerminal(1);
        c.setRegisterDate(REGISTER_DATE);
        CustomerExportDetailRows d = new CustomerExportDetailRows();
        d.setIncludeContacts(true);
        CustomerContactExportRow contact = new CustomerContactExportRow();
        contact.setCustomerCode("KH001");
        contact.setCustomerName("甲公司");
        contact.setName("王五");
        d.getContacts().add(contact);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        CustomerExportWorkbook.write(out, List.of(c), d);
        return out.toByteArray();
    }

    private static byte[] seaExport() {
        SeaPoolExportRow r = new SeaPoolExportRow();
        r.setCustomerCode("KH001");
        r.setCustomerName("甲公司");
        r.setDaysInSea(15);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        SeaExportWorkbook.write(out, List.of(r), new CustomerExportDetailRows());
        return out.toByteArray();
    }

    private static List<String> sheetNames(Workbook wb) {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < wb.getNumberOfSheets(); i++) {
            names.add(wb.getSheetAt(i).getSheetName());
        }
        return names;
    }

    private static String text(Sheet sheet, int row, int col) {
        return sheet.getRow(row).getCell(col).getStringCellValue();
    }

    // ===== 按压缩包末尾目录读（POI；Excel 一类软件也是这么读的） =====

    @Test
    void exportedWorkbook_opensWithTheCentralDirectoryReader_everySheetAndCellIsThere() throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(customerExport()))) {
            assertEquals(List.of("客户列表", "联系人"), sheetNames(wb));
            Sheet list = wb.getSheetAt(0);
            assertEquals("编号", text(list, 0, 0));
            assertEquals("大区", text(list, 0, 27), "主表 28 列, 最后一列是「大区」");
            assertEquals("KH001", text(list, 1, 0));
            assertEquals("甲公司", text(list, 1, 1));
            assertEquals(CellType.NUMERIC, list.getRow(1).getCell(14).getCellType(), "「终端」是数字格");
            assertEquals(1.0, list.getRow(1).getCell(14).getNumericCellValue());
            assertEquals(CellType.NUMERIC, list.getRow(1).getCell(15).getCellType(), "「注册日」是日期格");
            assertTrue(DateUtil.isCellDateFormatted(list.getRow(1).getCell(15)), "注册日带日期格式");
            assertEquals(REGISTER_DATE, list.getRow(1).getCell(15).getLocalDateTimeCellValue().toLocalDate());
            Sheet contacts = wb.getSheetAt(1);
            Row head = contacts.getRow(0);
            assertEquals(List.of("客户编号", "客户名称", "姓名", "职务", "电话", "备注"),
                    List.of(text(contacts, 0, 0), text(contacts, 0, 1), text(contacts, 0, 2),
                            text(contacts, 0, 3), text(contacts, 0, 4), text(contacts, 0, 5)));
            assertEquals("王五", text(contacts, 1, 2));
        }
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(seaExport()))) {
            assertEquals(List.of("公海列表"), sheetNames(wb));
            assertEquals("入池天数", text(wb.getSheetAt(0), 0, 8));
            assertEquals(15.0, wb.getSheetAt(0).getRow(1).getCell(8).getNumericCellValue());
        }
    }

    // ===== 按流读（导入那条路用的就是本库的流式读取） =====

    @Test
    void exportedWorkbook_readsBackThroughTheStreamingReaderTheImportUses() {
        // headRowNumber(0): 连表头一起当数据读回来, 第 0 行就是表头
        List<Map<Integer, Object>> rows = FastExcel.read(new ByteArrayInputStream(customerExport()))
                .sheet(0).headRowNumber(0).doReadSync();

        assertEquals(2, rows.size(), "表头 + 1 行");
        assertEquals(List.of("编号", "客户名称"), List.of(rows.get(0).get(0), rows.get(0).get(1)));
        assertEquals(List.of("KH001", "甲公司"), List.of(rows.get(1).get(0), rows.get(1).get(1)));
    }

    @Test
    void exportedWorkbook_readsBackWithTheImportModel_theHeadersLineUp() {
        // 导入模型按表头名认列：导出主表的表头和导入模型逐字一致，所以导出的文件能原样走一遍导入解析
        List<String> codes = new ArrayList<>();
        FastExcel.read(new ByteArrayInputStream(customerExport()), CustomerImportDTO.class,
                        new ReadListener<CustomerImportDTO>() {
                            @Override
                            public void invoke(CustomerImportDTO dto, AnalysisContext context) {
                                codes.add(dto.getCustomerCode() + "/" + dto.getCustomerName());
                            }

                            @Override
                            public void doAfterAllAnalysed(AnalysisContext context) {
                            }
                        })
                .sheet(0).doRead();

        assertEquals(List.of("KH001/甲公司"), codes);
    }
}
