package com.aigicrm.module.system.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 部门新增、编辑接口的入参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。
 * 字段与 {@code SysDept} 逐个同名同类型（子节点那一个换成这同一个类），只为让控制器不直接用实体；
 * 同一段请求体读进来的结果和原来一样。不加任何方法。
 */
@Data
public class SysDeptRequest {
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
    private List<SysDeptRequest> children;
    private String leaderName;
}
