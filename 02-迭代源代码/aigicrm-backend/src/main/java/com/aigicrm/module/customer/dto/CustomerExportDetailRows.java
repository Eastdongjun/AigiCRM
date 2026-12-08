package com.aigicrm.module.customer.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 【客户导出变更单 2026-12-01】多 sheet 打包的四类明细行集合(工作簿 sheet2–5), 由
 *  CustomerDetailExportService 装配、CustomerExportWorkbook 写出。
 *  <p>【EXPORT-FIELD-SCOPE-DELTA-20261208】两个标记决定明细页签写不写：当前账号有 contact:view
 *  才带「联系人」，有 finance:view 才带开票记录 / 回款记录 / 阶段金额。标记默认为假——没有显式
 *  打开就不生成明细页签。</p> */
@Data
public class CustomerExportDetailRows {

    /** 是否带「联系人」页签；为假时联系人也不查库 */
    private boolean includeContacts = false;
    /** 是否带财务类页签（开票记录 / 回款记录 / 阶段金额）；为假时三类都不查库 */
    private boolean includeFinance = false;

    private List<CustomerContactExportRow> contacts = new ArrayList<>();
    private List<CustomerInvoiceExportRow> invoices = new ArrayList<>();
    private List<CustomerPaymentExportRow> payments = new ArrayList<>();
    private List<CustomerStageAmountExportRow> stageAmounts = new ArrayList<>();

    /** 【EXPORT-FIELD-SCOPE-DELTA-20261208】因缺字段码被裁掉的页签名（按原页签顺序）；权限齐全为空列表。 */
    public List<String> excludedSheets() {
        List<String> excluded = new ArrayList<>();
        if (!includeContacts) {
            excluded.add("联系人");
        }
        if (!includeFinance) {
            excluded.add("开票记录");
            excluded.add("回款记录");
            excluded.add("阶段金额");
        }
        return excluded;
    }
}
