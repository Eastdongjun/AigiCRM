package com.aigicrm.module.customer.dto;

import lombok.Data;

/**
 * 「客户 + 客情指标」组合提交的请求体（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批）。
 * 原来是控制器里的嵌套类、两段直接用实体；现在搬到这里，两段各换成 Request。请求体的 JSON 形状没变：
 * customer 必填，indicator 可空（空 = 只存客户）。不加任何方法。
 */
@Data
public class CustomerWithIndicatorRequest {
    private CustomerRequest customer;
    private CustomerIndicatorRequest indicator;
}
