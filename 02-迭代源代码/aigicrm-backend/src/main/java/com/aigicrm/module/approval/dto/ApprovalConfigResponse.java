package com.aigicrm.module.approval.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 审批流程配置接口的出参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。
 * 字段与 {@code BizApprovalConfig} 逐个同名同类型，只为让控制器不直接用实体；发出去的 JSON 和原来一样。
 * 不加任何方法：多一个 getter 就会多发一个字段。
 */
@Data
public class ApprovalConfigResponse {
    private Long id;
    private String flowName;
    private String flowType;
    private String approverType;
    private String approverIds;
    private String signMode;
    private Integer sortOrder;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
