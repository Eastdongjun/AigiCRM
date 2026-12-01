package com.aigicrm.module.customer.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

import java.math.BigDecimal;

/** 【客户导出变更单 2026-12-01】阶段金额导出行(工作簿 sheet5)。
 *  编辑制(2026-10-10 裁决): 一客户一周期一行, 无删除/作废状态机, 金额单位与台账一致。 */
@Data
public class CustomerStageAmountExportRow {
    @ExcelProperty("客户编号")
    private String customerCode;
    @ExcelProperty("客户名称")
    private String customerName;
    @ExcelProperty("年度")
    private Integer periodYear;
    @ExcelProperty("期间类型")
    private String periodType;
    @ExcelProperty("期间标签")
    private String periodLabel;
    @ExcelProperty("开票额")
    private BigDecimal invoiceAmount;
    @ExcelProperty("回款额")
    private BigDecimal paymentAmount;
}
