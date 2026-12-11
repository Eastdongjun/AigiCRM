package com.aigicrm.module.approval.service;

import com.aigicrm.module.approval.dto.ApprovalConfigRequest;
import com.aigicrm.module.approval.dto.ApprovalConfigResponse;
import com.aigicrm.module.approval.entity.BizApprovalConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

/**
 * 审批流程配置四个接口的门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）：
 * 入参、出参和实体之间做转换，让控制器不直接用实体。原来的 {@link ApprovalConfigService} 不动。
 */
@Service
@RequiredArgsConstructor
public class ApprovalConfigFacade {

    private final ApprovalConfigService configService;

    public List<ApprovalConfigResponse> list() {
        return toResponses(configService.list());
    }

    /** 新建：把服务给回来的那一行（已经带上自增编号）转成出参 */
    public ApprovalConfigResponse create(ApprovalConfigRequest config) {
        return toResponse(configService.create(toEntity(config)));
    }

    public void update(Long id, ApprovalConfigRequest config) {
        // 请求体是 null 时照样抛空指针（和搬之前控制器里的写法一样）。真实链路上到不了这一步：没有请求体，进控制器之前就被拒了
        BizApprovalConfig entity = Objects.requireNonNull(toEntity(config));
        entity.setId(id);
        configService.update(entity);
    }

    public void delete(Long id) {
        configService.delete(id);
    }

    /** 下面三个是转换。null 进 null 出；公开静态，钉直接调它们 */
    public static BizApprovalConfig toEntity(ApprovalConfigRequest request) {
        if (request == null) {
            return null;
        }
        BizApprovalConfig entity = new BizApprovalConfig();
        entity.setId(request.getId());
        entity.setFlowName(request.getFlowName());
        entity.setFlowType(request.getFlowType());
        entity.setApproverType(request.getApproverType());
        entity.setApproverIds(request.getApproverIds());
        entity.setSignMode(request.getSignMode());
        entity.setSortOrder(request.getSortOrder());
        entity.setStatus(request.getStatus());
        entity.setCreatedAt(request.getCreatedAt());
        entity.setUpdatedAt(request.getUpdatedAt());
        return entity;
    }

    public static ApprovalConfigResponse toResponse(BizApprovalConfig config) {
        if (config == null) {
            return null;
        }
        ApprovalConfigResponse response = new ApprovalConfigResponse();
        response.setId(config.getId());
        response.setFlowName(config.getFlowName());
        response.setFlowType(config.getFlowType());
        response.setApproverType(config.getApproverType());
        response.setApproverIds(config.getApproverIds());
        response.setSignMode(config.getSignMode());
        response.setSortOrder(config.getSortOrder());
        response.setStatus(config.getStatus());
        response.setCreatedAt(config.getCreatedAt());
        response.setUpdatedAt(config.getUpdatedAt());
        return response;
    }

    public static List<ApprovalConfigResponse> toResponses(List<BizApprovalConfig> configs) {
        if (configs == null) {
            return null;
        }
        return configs.stream().map(ApprovalConfigFacade::toResponse).toList();
    }
}
