package com.aigicrm.module.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 权限规则新增、编辑接口的入参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。
 * 字段与 {@code SysPermissionRule} 逐个同名同类型，只为让控制器不直接用实体；同一段请求体读进来的结果和原来一样。
 * 不加任何方法。
 */
@Data
public class SysPermissionRuleRequest {
    private Long id;
    private String name;
    private String code;
    private String targetEntity;
    private String ruleType;
    private String targetColumn;
    private String operator;
    private String ruleValue;
    private String extraConfig;
    private String description;
    private Integer priority;
    private Integer status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
