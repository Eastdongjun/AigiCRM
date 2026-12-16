package com.aigicrm.module.customer.dto;

import lombok.Data;

import java.time.LocalDate;

/**
 * 写跟进日志接口里可选的那一段「任务」（CUSTOMER-LOG-TASK-TX-DELTA-20261216 · DEC-AIGICRM-036）。
 * 请求体里带了 {@code task}：日志和任务在同一事务里落库——要么都成，要么都不成。
 * 责任人不传就是当前登录人（和电脑端原来建任务的做法一样）；计划时间不早于今天。
 */
@Data
public class CustomerLogTaskRequest {
    private String title;
    private LocalDate dueDate;
    private Long assigneeId;
}
