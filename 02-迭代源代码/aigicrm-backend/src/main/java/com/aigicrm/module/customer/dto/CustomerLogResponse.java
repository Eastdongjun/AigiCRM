package com.aigicrm.module.customer.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 跟进日志在接口上的出参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批）。
 * 字段与 {@code BizCustomerLog} 逐个同名同类型（服务回填的记录人姓名也在），只为让控制器不直接用实体；
 * 发出去的 JSON 和原来一样。不加任何方法。
 */
@Data
public class CustomerLogResponse {
    private Long id;
    private Long customerId;
    private Long userId;
    private String logType;
    private String content;
    private LocalDateTime createdAt;
    private String userName;
}
