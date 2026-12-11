package com.aigicrm.module.approval.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 审批流程配置新增、编辑接口的入参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。
 * 字段与 {@code BizApprovalConfig} 逐个同名同类型，只为让控制器不直接用实体；同一段请求体读进来的结果和原来一样。
 * 不加任何方法。
 */
@Data
public class ApprovalConfigRequest {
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
