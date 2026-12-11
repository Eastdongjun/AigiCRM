package com.aigicrm.module.system.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.system.dto.SysPermissionRuleRequest;
import com.aigicrm.module.system.dto.SysPermissionRuleResponse;
import com.aigicrm.module.system.entity.SysPermissionRule;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

/**
 * 权限规则四个接口的门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）：
 * 入参、出参和实体之间做转换，原来控制器里落在实体上的那点校验原样搬到这里，
 * 让控制器不直接用实体。原来的 {@link SysPermissionRuleService} 不动。
 */
@Service
@RequiredArgsConstructor
public class SysPermissionRuleFacade {

    private final SysPermissionRuleService ruleService;

    public List<SysPermissionRuleResponse> list() {
        return toResponses(ruleService.list());
    }

    public void create(SysPermissionRuleRequest rule) {
        // 【六层验收 2026-11-08】空body 500 修复：空对象缺名/编码/实体/类型直达 DB NOT NULL 报 500，前置 400
        if (rule == null || rule.getName() == null || rule.getName().isBlank()) {
            throw new BusinessException(400, "规则名称不能为空");
        }
        if (rule.getCode() == null || rule.getCode().isBlank()) {
            throw new BusinessException(400, "规则编码不能为空");
        }
        if (rule.getTargetEntity() == null || rule.getTargetEntity().isBlank()) {
            throw new BusinessException(400, "目标实体不能为空");
        }
        if (rule.getRuleType() == null || rule.getRuleType().isBlank()) {
            throw new BusinessException(400, "规则类型不能为空");
        }
        ruleService.create(toEntity(rule));
    }

    public void update(Long id, SysPermissionRuleRequest rule) {
        SysPermissionRule entity = Objects.requireNonNull(toEntity(rule));
        entity.setId(id);
        ruleService.update(entity);
    }

    public void delete(Long id) {
        ruleService.delete(id);
    }

    /** 下面三个是转换。null 进 null 出；公开静态，钉直接调它们 */
    public static SysPermissionRule toEntity(SysPermissionRuleRequest request) {
        if (request == null) {
            return null;
        }
        SysPermissionRule entity = new SysPermissionRule();
        entity.setId(request.getId());
        entity.setName(request.getName());
        entity.setCode(request.getCode());
        entity.setTargetEntity(request.getTargetEntity());
        entity.setRuleType(request.getRuleType());
        entity.setTargetColumn(request.getTargetColumn());
        entity.setOperator(request.getOperator());
        entity.setRuleValue(request.getRuleValue());
        entity.setExtraConfig(request.getExtraConfig());
        entity.setDescription(request.getDescription());
        entity.setPriority(request.getPriority());
        entity.setStatus(request.getStatus());
        entity.setCreateTime(request.getCreateTime());
        entity.setUpdateTime(request.getUpdateTime());
        return entity;
    }

    public static SysPermissionRuleResponse toResponse(SysPermissionRule rule) {
        if (rule == null) {
            return null;
        }
        SysPermissionRuleResponse response = new SysPermissionRuleResponse();
        response.setId(rule.getId());
        response.setName(rule.getName());
        response.setCode(rule.getCode());
        response.setTargetEntity(rule.getTargetEntity());
        response.setRuleType(rule.getRuleType());
        response.setTargetColumn(rule.getTargetColumn());
        response.setOperator(rule.getOperator());
        response.setRuleValue(rule.getRuleValue());
        response.setExtraConfig(rule.getExtraConfig());
        response.setDescription(rule.getDescription());
        response.setPriority(rule.getPriority());
        response.setStatus(rule.getStatus());
        response.setCreateTime(rule.getCreateTime());
        response.setUpdateTime(rule.getUpdateTime());
        return response;
    }

    public static List<SysPermissionRuleResponse> toResponses(List<SysPermissionRule> rules) {
        if (rules == null) {
            return null;
        }
        return rules.stream().map(SysPermissionRuleFacade::toResponse).toList();
    }
}
