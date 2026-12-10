package com.aigicrm.module.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 集团列表接口的出参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。
 * 字段与 {@code SysGroup} 逐个同名同类型，只为让控制器不直接用实体；发出去的 JSON 和原来一样。
 * 不加任何方法：多一个 getter 就会多发一个字段。
 */
@Data
public class SysGroupResponse {
    private Long id;
    private String groupName;
    private String groupCode;
    private String description;
    private Integer sortOrder;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
