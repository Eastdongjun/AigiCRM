package com.aigicrm.module.system.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.system.dto.SysPermissionRuleResponse;
import com.aigicrm.module.system.dto.SysPositionRequest;
import com.aigicrm.module.system.dto.SysPositionResponse;
import com.aigicrm.module.system.entity.SysPosition;
import com.aigicrm.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

/**
 * 岗位八个接口的门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）：
 * 入参、出参和实体之间做转换，原来控制器里落在实体上的校验原样搬到这里，
 * 让控制器不直接用实体。原来的 {@link SysPositionService} 不动。
 */
@Service
@RequiredArgsConstructor
public class SysPositionFacade {

    private final SysPositionService positionService;

    // ==================== 岗位本身 ====================

    public List<SysPositionResponse> list() {
        return toResponses(positionService.list());
    }

    public void create(SysPositionRequest position) {
        // 【六层验收 2026-11-08】空body 500 修复：空对象缺名/编码直达 DB NOT NULL 报 500，前置 400
        if (position == null || position.getName() == null || position.getName().isBlank()) {
            throw new BusinessException(400, "岗位名称不能为空");
        }
        if (position.getCode() == null || position.getCode().isBlank()) {
            throw new BusinessException(400, "岗位编码不能为空");
        }
        positionService.create(toEntity(position));
    }

    public void update(Long id, SysPositionRequest position) {
        SysPosition entity = Objects.requireNonNull(toEntity(position));
        entity.setId(id);
        positionService.update(entity);
    }

    public void delete(Long id) {
        positionService.delete(id);
    }

    // ==================== 岗位-规则绑定 ====================

    public List<SysPermissionRuleResponse> getRules(Long positionId) {
        return SysPermissionRuleFacade.toResponses(positionService.getRules(positionId));
    }

    public void saveRules(Long positionId, List<Long> ruleIds) {
        positionService.saveRules(positionId, ruleIds);
    }

    // ==================== 用户-岗位分配 ====================

    public List<SysPositionResponse> getUserPositions(Long userId) {
        return toResponses(positionService.getUserPositions(userId));
    }

    public void assignUserPositions(Long userId, List<Long> positionIds) {
        // 【安全 2026-08-08 提权防护】岗位携带权限规则视为特权：仅超管可指派。
        // 防"先给岗位配宽松规则、再指派给自己"的提权路径（规则在登录时并入 RuleResult 生效）。
        if (positionIds != null && !positionIds.isEmpty() && !SecurityUtils.hasAuthority("system:user:assign")) {
            boolean hasRulePosition = positionIds.stream()
                    .anyMatch(id -> !positionService.getRules(id).isEmpty());
            if (hasRulePosition) throw new BusinessException(403, "无权指派携带权限规则的岗位");
        }
        positionService.assignUserPositions(userId, positionIds);
    }

    /** 下面三个是转换。null 进 null 出；公开静态，钉直接调它们 */
    public static SysPosition toEntity(SysPositionRequest request) {
        if (request == null) {
            return null;
        }
        SysPosition entity = new SysPosition();
        entity.setId(request.getId());
        entity.setName(request.getName());
        entity.setCode(request.getCode());
        entity.setDescription(request.getDescription());
        entity.setOrgId(request.getOrgId());
        entity.setGroupId(request.getGroupId());
        entity.setStatus(request.getStatus());
        entity.setSort(request.getSort());
        entity.setCreateTime(request.getCreateTime());
        entity.setUpdateTime(request.getUpdateTime());
        entity.setRuleIds(request.getRuleIds());
        return entity;
    }

    public static SysPositionResponse toResponse(SysPosition position) {
        if (position == null) {
            return null;
        }
        SysPositionResponse response = new SysPositionResponse();
        response.setId(position.getId());
        response.setName(position.getName());
        response.setCode(position.getCode());
        response.setDescription(position.getDescription());
        response.setOrgId(position.getOrgId());
        response.setGroupId(position.getGroupId());
        response.setStatus(position.getStatus());
        response.setSort(position.getSort());
        response.setCreateTime(position.getCreateTime());
        response.setUpdateTime(position.getUpdateTime());
        response.setRuleIds(position.getRuleIds());
        return response;
    }

    public static List<SysPositionResponse> toResponses(List<SysPosition> positions) {
        if (positions == null) {
            return null;
        }
        return positions.stream().map(SysPositionFacade::toResponse).toList();
    }
}
