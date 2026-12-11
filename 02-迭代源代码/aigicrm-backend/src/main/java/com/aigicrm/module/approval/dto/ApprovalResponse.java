package com.aigicrm.module.approval.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 审批单在接口上的出参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批）。
 * 字段与 {@code BizApproval} 逐个同名同类型（不入库的申请人姓名、客户姓名、「当前该不该我审」也在），只为让控制器不直接用实体；
 * 发出去的 JSON 和原来一样。不加任何方法：多一个 getter 就会多发一个字段。
 */
@Data
public class ApprovalResponse {
    private Long id;
    private String approvalCode;
    private String approvalType;
    private Long applicantId;
    private Long customerId;
    private String currentNode;
    private String actionAfterApprove;
    private String extraData;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private String applicantName;
    private String customerName;
    private Boolean currentApprover;
}
