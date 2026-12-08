package com.aigicrm.module.sea.service;

import com.aigicrm.module.customer.dto.CustomerExportDetailRows;
import com.aigicrm.module.customer.service.CustomerExportWorkbook;
import com.aigicrm.module.sea.dto.SeaPoolExportRow;
import com.alibaba.excel.EasyExcelFactory;
import com.alibaba.excel.ExcelWriter;
import com.alibaba.excel.write.metadata.WriteSheet;

import java.io.OutputStream;
import java.util.List;

/** 【SEA-EXPORT-DELTA-20261201】公海列表导出多 sheet 工作簿写出：
 *  sheet1 公海列表(11 列公海视角, SeaPoolExportRow)
 *  + sheet2-5 联系人/开票记录/回款记录/阶段金额——列头=客户导出同一 Row 模型(格式一致)。
 *  静态工具便于测试直写内存流; 权限(sea:export)与数据范围(可见公海池)由调用方(/export)保证。
 *  池状态中文化由上游 SeaExportService 经数据字典完成, 本类保持纯写出。
 *  <p>【EXPORT-FIELD-SCOPE-DELTA-20261208】明细页签随 {@link CustomerExportDetailRows} 的标记写出
 *  （与客户导出同一处实现）：没有权限的页签不生成。</p> */
public final class SeaExportWorkbook {

    private SeaExportWorkbook() {
    }

    public static void write(OutputStream out, List<SeaPoolExportRow> rows, CustomerExportDetailRows detail) {
        ExcelWriter writer = EasyExcelFactory.write(out).build();
        try {
            WriteSheet seaSheet = EasyExcelFactory.writerSheet(0, "公海列表")
                    .head(SeaPoolExportRow.class)
                    .build();
            writer.write(rows, seaSheet);
            CustomerExportWorkbook.writeDetailSheets(writer, detail, 1);
        } finally {
            writer.finish();
        }
    }
}
