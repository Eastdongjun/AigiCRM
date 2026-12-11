package com.aigicrm.module.approval.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.aigicrm.module.approval.dto.ApprovalResponse;
import com.aigicrm.module.approval.entity.BizApproval;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 审批分页这一条链路的门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批）：
 * 把服务给的那一页里的记录逐条换成出参，让控制器不直接用实体。原来的 {@link ApprovalService} 不动；
 * 其余六个接口的入参出参本来就是 Map / 基本类型，照旧直接问服务、不经过这里。
 *
 * <p>别和 {@link ApprovalService} 弄混：那个是 2026-12-09 拆分时留在上面的门面（把查询、状态机这些协作类收在一起），
 * 这个只站在控制器这一侧、只做出参的转换。</p>
 */
@Service
@RequiredArgsConstructor
public class ApprovalFacade {

    private final ApprovalService approvalService;

    /** 页码、总数这些是服务给的、原样留着；记录在服务给的分页对象上原地逐条换成出参（分页对象是原地转的） */
    public IPage<ApprovalResponse> page(int current, int size, String tab, String type, String keyword, Long userId, Long deptId) {
        IPage<BizApproval> page = approvalService.page(current, size, tab, type, keyword, userId, deptId);
        return page == null ? null : page.convert(ApprovalFacade::toResponse);
    }

    /** null 进 null 出；公开静态，钉直接调它 */
    public static ApprovalResponse toResponse(BizApproval approval) {
        if (approval == null) {
            return null;
        }
        ApprovalResponse response = new ApprovalResponse();
        response.setId(approval.getId());
        response.setApprovalCode(approval.getApprovalCode());
        response.setApprovalType(approval.getApprovalType());
        response.setApplicantId(approval.getApplicantId());
        response.setCustomerId(approval.getCustomerId());
        response.setCurrentNode(approval.getCurrentNode());
        response.setActionAfterApprove(approval.getActionAfterApprove());
        response.setExtraData(approval.getExtraData());
        response.setStatus(approval.getStatus());
        response.setCreatedAt(approval.getCreatedAt());
        response.setUpdatedAt(approval.getUpdatedAt());
        response.setApplicantName(approval.getApplicantName());
        response.setCustomerName(approval.getCustomerName());
        response.setCurrentApprover(approval.getCurrentApprover());
        return response;
    }
}
