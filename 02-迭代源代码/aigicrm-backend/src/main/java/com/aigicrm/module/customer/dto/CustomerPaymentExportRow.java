package com.aigicrm.module.customer.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** 【客户导出变更单 2026-12-01】回款记录导出行(工作簿 sheet4)。
 *  作废(voided)记录一并导出含作废原因(Q3=导出, 对账流水完整)。 */
@Data
public class CustomerPaymentExportRow {
    @ExcelProperty("客户编号")
    private String customerCode;
    @ExcelProperty("客户名称")
    private String customerName;
    @ExcelProperty("回款日期")
    private LocalDate paymentDate;
    @ExcelProperty("金额")
    private BigDecimal paymentAmount;
    @ExcelProperty("方式")
    private String paymentMethod;
    @ExcelProperty("状态")
    private String status;
    @ExcelProperty("来源")
    private String source;
    @ExcelProperty("录入人")
    private String createdByName;
    @ExcelProperty("确认时间")
    private LocalDateTime confirmedAt;
    @ExcelProperty("作废原因")
    private String voidedReason;
    @ExcelProperty("备注")
    private String remark;
}
