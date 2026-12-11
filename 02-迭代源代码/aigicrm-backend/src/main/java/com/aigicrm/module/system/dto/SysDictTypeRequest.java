package com.aigicrm.module.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 字典类型新增、编辑接口的入参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。
 * 字段与 {@code SysDictType} 逐个同名同类型，只为让控制器不直接用实体；同一段请求体读进来的结果和原来一样。
 * 不加任何方法。
 */
@Data
public class SysDictTypeRequest {
    private Long id;
    private String dictName;
    private String dictCode;
    /** 【2026-11-16】字典模块分类：customer/file/incentive/service/sea/workflow/score/fabushi/statistics/system/common */
    private String moduleCode;
    private Integer status;
    private Integer builtIn;
    private String remark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
