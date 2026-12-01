package com.aigicrm.module.customer.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** 【客户导出变更单 2026-12-01】开票记录导出行(工作簿 sheet3)。
 *  作废(voided)记录一并导出含作废原因(Q3=导出, 对账流水完整); 台账状态机见 CustomerFinanceService(PR-18)。 */
@Data
public class CustomerInvoiceExportRow {
    @ExcelProperty("客户编号")
    private String customerCode;
    @ExcelProperty("客户名称")
    private String customerName;
    @ExcelProperty("开票日期")
    private LocalDate invoiceDate;
    @ExcelProperty("发票号")
    private String invoiceNumber;
    @ExcelProperty("发票类型")
    private String invoiceType;
    @ExcelProperty("开票公司")
    private String invoiceCompany;
    @ExcelProperty("金额")
    private BigDecimal amount;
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
}
