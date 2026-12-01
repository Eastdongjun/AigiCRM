package com.aigicrm.module.customer.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

/** 【客户导出变更单 2026-12-01】联系人导出行(工作簿 sheet2), 客户编号/名称由主表行联入。 */
@Data
public class CustomerContactExportRow {
    @ExcelProperty("客户编号")
    private String customerCode;
    @ExcelProperty("客户名称")
    private String customerName;
    @ExcelProperty("姓名")
    private String name;
    @ExcelProperty("职务")
    private String position;
    @ExcelProperty("电话")
    private String phone;
    @ExcelProperty("备注")
    private String remark;
}
