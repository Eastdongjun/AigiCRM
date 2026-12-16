package com.aigicrm.module.customer.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 写跟进日志接口的入参，多认一个可选的 {@code task}（CUSTOMER-LOG-TASK-TX-DELTA-20261216 · DEC-AIGICRM-036）。
 *
 * <p>日志那几项和 {@link CustomerLogRequest} 一模一样（继承来的），不带 {@code task} 时读进来的结果逐字相同——
 * 线上的小程序 2.0.1 不带这个字段，照旧能用。为什么不直接往 {@code CustomerLogRequest} 里加字段：那个类在登记簿里
 * 和实体逐字段对账，多出实体没有的字段钉会红；任务不是日志实体的字段，所以另立一个子类。</p>
 */
@Getter
@Setter
public class CustomerLogWithTaskRequest extends CustomerLogRequest {
    private CustomerLogTaskRequest task;
}
