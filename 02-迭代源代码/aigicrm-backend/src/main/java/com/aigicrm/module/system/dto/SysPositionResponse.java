package com.aigicrm.module.system.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 岗位列表、用户的岗位这两个读接口的出参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。
 * 字段与 {@code SysPosition} 逐个同名同类型，只为让控制器不直接用实体；发出去的 JSON 和原来一样。
 * 不加任何方法：多一个 getter 就会多发一个字段。
 */
@Data
public class SysPositionResponse {
    private Long id;
    /** 岗位名称（如：华东大区经理） */
    private String name;
    /** 岗位编码（唯一标识） */
    private String code;
    private String description;
    private Long orgId;
    /** 集团归属ID(默认1=主集团;列表按集团边界过滤) */
    private Long groupId;
    /** 状态 0=禁用 1=启用 */
    private Integer status;
    private Integer sort;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    /** 关联的规则ID列表（非数据库字段） */
    private List<Long> ruleIds;
}
