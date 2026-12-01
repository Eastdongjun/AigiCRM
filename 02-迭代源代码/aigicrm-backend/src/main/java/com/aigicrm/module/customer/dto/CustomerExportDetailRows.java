package com.aigicrm.module.customer.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 【客户导出变更单 2026-12-01】多 sheet 打包的四类明细行集合(工作簿 sheet2–5), 由
 *  CustomerDetailExportService 装配、CustomerExportWorkbook 写出。 */
@Data
public class CustomerExportDetailRows {
    private List<CustomerContactExportRow> contacts = new ArrayList<>();
    private List<CustomerInvoiceExportRow> invoices = new ArrayList<>();
    private List<CustomerPaymentExportRow> payments = new ArrayList<>();
    private List<CustomerStageAmountExportRow> stageAmounts = new ArrayList<>();
}
