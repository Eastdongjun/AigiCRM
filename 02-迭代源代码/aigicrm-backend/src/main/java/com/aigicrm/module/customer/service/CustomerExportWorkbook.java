package com.aigicrm.module.customer.service;

import com.aigicrm.module.customer.dto.CustomerContactExportRow;
import com.aigicrm.module.customer.dto.CustomerExportDetailRows;
import com.aigicrm.module.customer.dto.CustomerInvoiceExportRow;
import com.aigicrm.module.customer.dto.CustomerPaymentExportRow;
import com.aigicrm.module.customer.dto.CustomerStageAmountExportRow;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.alibaba.excel.EasyExcelFactory;
import com.alibaba.excel.ExcelWriter;
import com.alibaba.excel.write.metadata.WriteSheet;

import java.io.OutputStream;
import java.util.List;

/** 【客户导出变更单 2026-12-01】客户导出多 sheet 工作簿写出(Q1=列表级打包):
 *  sheet1 客户列表(主表, 列口径与旧单 sheet 完全一致, 仅 R2 列名「最近开票」→「最近开票日期」)
 *  + sheet2 联系人 + sheet3 开票记录 + sheet4 回款记录 + sheet5 阶段金额, 按客户编号关联。
 *  静态工具便于测试直写内存流; 权限(customer:export)与数据范围由调用方(/export)保证(Q2)。
 *  <p>【EXPORT-FIELD-SCOPE-DELTA-20261208】明细页签只在 {@link CustomerExportDetailRows} 的对应标记
 *  打开时才写出，见 {@link #writeDetailSheets}。</p> */
public final class CustomerExportWorkbook {

    /** 与旧单 sheet 导出完全一致的排除列(id/审计字段) */
    private static final List<String> EXCLUDED_CUSTOMER_FIELDS = List.of("deleted", "createdAt", "updatedAt", "id");

    private CustomerExportWorkbook() {
    }

    public static void write(OutputStream out, List<BizCustomer> customers, CustomerExportDetailRows detail) {
        // 状态列中文化由上游 CustomerDetailExportService.translateCustomers 经数据字典完成(2026-12-01),
        // 本类保持纯写出, 不做任何值转换。
        ExcelWriter writer = EasyExcelFactory.write(out).build();
        try {
            WriteSheet customersSheet = EasyExcelFactory.writerSheet(0, "客户列表")
                    .head(BizCustomer.class)
                    .excludeColumnFieldNames(EXCLUDED_CUSTOMER_FIELDS)
                    .build();
            writer.write(customers, customersSheet);
            writeDetailSheets(writer, detail, 1);
        } finally {
            writer.finish();
        }
    }

    /** 【EXPORT-FIELD-SCOPE-DELTA-20261208】明细页签按标记写出：没有权限的页签不生成（不是留一个空页签），
     *  页签序号从 from 起顺排——被裁剪的账号，后面的页签会前移。客户导出与公海导出共用这一处。
     *
     *  @return 下一个可用的页签序号
     */
    public static int writeDetailSheets(ExcelWriter writer, CustomerExportDetailRows detail, int from) {
        int next = from;
        if (detail == null) {
            return next;
        }
        if (detail.isIncludeContacts()) {
            writer.write(detail.getContacts(), EasyExcelFactory.writerSheet(next++, "联系人")
                    .head(CustomerContactExportRow.class).build());
        }
        if (detail.isIncludeFinance()) {
            writer.write(detail.getInvoices(), EasyExcelFactory.writerSheet(next++, "开票记录")
                    .head(CustomerInvoiceExportRow.class).build());
            writer.write(detail.getPayments(), EasyExcelFactory.writerSheet(next++, "回款记录")
                    .head(CustomerPaymentExportRow.class).build());
            writer.write(detail.getStageAmounts(), EasyExcelFactory.writerSheet(next++, "阶段金额")
                    .head(CustomerStageAmountExportRow.class).build());
        }
        return next;
    }
}
