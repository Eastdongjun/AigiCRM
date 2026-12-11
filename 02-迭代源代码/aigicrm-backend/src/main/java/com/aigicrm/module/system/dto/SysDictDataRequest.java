package com.aigicrm.module.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 字典数据新增、编辑接口的入参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。
 * 字段与 {@code SysDictData} 逐个同名同类型，只为让控制器不直接用实体；同一段请求体读进来的结果和原来一样。
 * 不加任何方法。
 */
@Data
public class SysDictDataRequest {
    private Long id;
    private Long dictTypeId;
    private String dictLabel;
    private String dictValue;
    private Integer sortOrder;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
