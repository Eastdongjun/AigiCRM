package com.aigicrm.module.customer.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 开票记录在接口上的出参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批）。
 * 字段与 {@code BizInvoice} 逐个同名同类型（服务回填的创建人姓名也在），只为让控制器不直接用实体；
 * 发出去的 JSON 和原来一样。不加任何方法。
 */
@Data
public class InvoiceResponse {
    private Long id;
    private Long customerId;
    private LocalDate invoiceDate;
    private String invoiceNumber;
    private String invoiceType;
    private String invoiceCompany;
    private BigDecimal amount;
    private Long createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private Integer deleted;
    private String createdByName;
    private String status;
    private String source;
    private Long confirmedBy;
    private LocalDateTime confirmedAt;
    private String voidedReason;
}
