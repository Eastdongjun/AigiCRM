package com.aigicrm.module.customer.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 加、改联系人接口的入参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批）。
 * 字段与 {@code BizContact} 逐个同名同类型，只为让控制器不直接用实体；
 * 同一段请求体读进来、转成实体之后的结果和原来一样。不加任何方法。
 */
@Data
public class ContactRequest {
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
