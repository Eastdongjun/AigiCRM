package com.aigicrm.module.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 权限规则列表接口的出参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。
 * 字段与 {@code SysPermissionRule} 逐个同名同类型，只为让控制器不直接用实体；发出去的 JSON 和原来一样。
 * 不加任何方法：多一个 getter 就会多发一个字段。
 */
@Data
public class SysPermissionRuleResponse {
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
