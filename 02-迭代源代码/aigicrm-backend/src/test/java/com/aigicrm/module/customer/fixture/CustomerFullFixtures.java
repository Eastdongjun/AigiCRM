package com.aigicrm.module.customer.fixture;

import com.aigicrm.module.customer.dto.CustomerRequest;
import com.aigicrm.module.customer.dto.CustomerWithIndicatorRequest;

/**
 * 【PR-05 残余 20260921】组合提交测试夹具。
 * 架构守卫禁止 controller 包(含测试)依赖实体——实体的构造统一收敛到本夹具包。
 * 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210】请求体从控制器里的嵌套类搬成 dto 包里的 {@link CustomerWithIndicatorRequest}，
 * 客户那一段是 {@link CustomerRequest}：这里不再碰实体，调用方不用改。
 */
public final class CustomerFullFixtures {

    private CustomerFullFixtures() {
    }

    public static CustomerWithIndicatorRequest request(String customerName) {
        CustomerWithIndicatorRequest req = new CustomerWithIndicatorRequest();
        CustomerRequest c = new CustomerRequest();
        c.setCustomerName(customerName);
        req.setCustomer(c);
        return req;
    }
}
