package com.aigicrm.module.customer.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 客情指标在接口上的出参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批）。
 * 字段与 {@code BizCustomerIndicator} 逐个同名同类型，只为让控制器不直接用实体；发出去的 JSON 和原来一样。不加任何方法。
 */
@Data
public class CustomerIndicatorResponse {
    private Long id;
    private Long customerId;
    private Integer relationshipScore;
    private Integer indicator02;
    private Integer indicator03;
    private Integer indicator04;
    private Integer indicator05;
    private Integer indicator06;
    private Integer isCore;
    private String coreType;
    private Long updatedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
