package com.aigicrm.module.customer.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 联系人在接口上的出参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批）。
 * 字段与 {@code BizContact} 逐个同名同类型，只为让控制器不直接用实体；发出去的 JSON 和原来一样。不加任何方法。
 */
@Data
public class ContactResponse {
    private Long id;
    private Long customerId;
    private String name;
    private String position;
    private String phone;
    private String remark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private Integer deleted;
}
