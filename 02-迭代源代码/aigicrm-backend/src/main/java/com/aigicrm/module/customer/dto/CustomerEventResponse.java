package com.aigicrm.module.customer.dto;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 客户生命线在接口上的出参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批）。
 * 字段与 {@code BizCustomerEvent} 逐个同名同类型（服务回填的操作人姓名也在），只为让控制器不直接用实体；
 * 发出去的 JSON 和原来一样。不加任何方法。
 */
@Data
public class CustomerEventResponse {
    private Long id;
    private Long customerId;
    private String eventType;
    private LocalDate eventDate;
    private String detail;
    private String oldValue;
    private String newValue;
    private Long createdBy;
    private LocalDateTime createdAt;
    private String createdByName;
}
