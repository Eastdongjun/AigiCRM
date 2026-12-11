package com.aigicrm.module.customer.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 客情指标保存接口的入参、组合提交里的指标那一段（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批）。
 * 字段与 {@code BizCustomerIndicator} 逐个同名同类型，只为让控制器不直接用实体；
 * 同一段请求体读进来、转成实体之后的结果和原来一样。不加任何方法。
 */
@Data
public class CustomerIndicatorRequest {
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
