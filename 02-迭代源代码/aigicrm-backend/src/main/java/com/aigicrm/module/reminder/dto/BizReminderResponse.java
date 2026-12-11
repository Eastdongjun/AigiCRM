package com.aigicrm.module.reminder.dto;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 提醒列表接口的出参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。
 * 字段与 {@code BizReminder} 逐个同名同类型（不入库的客户名、负责人姓名、部门名、最近开票日期也在），
 * 只为让控制器不直接用实体；发出去的 JSON 和原来一样。不加任何方法：多一个 getter 就会多发一个字段。
 */
@Data
public class BizReminderResponse {
    private Long id;
    private Long customerId;
    private String reminderType;
    private Long ownerId;
    private Long officeId;
    private Integer overdueDays;
    private String status;
    private LocalDateTime processedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private Integer deleted;
    private LocalDateTime deletedAt;
    private Long deletedBy;
    private String deletedReason;
    private String customerName;
    private String ownerName;
    private String officeName;
    private LocalDate lastInvoiceDate;
}
