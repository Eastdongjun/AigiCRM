package com.aigicrm.module.system.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 部门树、部门列表接口的出参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。
 * 字段与 {@code SysDept} 逐个同名同类型（子节点那一个换成这同一个类），只为让控制器不直接用实体；
 * 发出去的 JSON 和原来一样。不加任何方法：多一个 getter 就会多发一个字段。
 */
@Data
public class SysDeptResponse {
    private Long id;
    private Long parentId;
    /** 所属集团ID */
    private Long groupId;
    /** 所属法人公司ID */
    private Long legalEntityId;
    private String deptName;
    private String deptCode;
    private Integer deptType;
    private Long leaderId;
    private Integer sortOrder;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private List<SysDeptResponse> children;
    private String leaderName;
}
