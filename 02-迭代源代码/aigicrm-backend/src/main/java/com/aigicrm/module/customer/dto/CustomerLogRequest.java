package com.aigicrm.module.customer.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 加跟进日志接口的入参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批）。
 * 字段与 {@code BizCustomerLog} 逐个同名同类型——不入库的记录人姓名也在：请求体里给了它，原来也是照读不误（入库时被服务改写成登录人）。
 * 只为让控制器不直接用实体；同一段请求体读进来、转成实体之后的结果和原来一样。不加任何方法。
 */
@Data
public class CustomerLogRequest {
    private Long id;
    private Long customerId;
    private Long userId;
    private String logType;
    private String content;
    private LocalDateTime createdAt;
    private String userName;
}
