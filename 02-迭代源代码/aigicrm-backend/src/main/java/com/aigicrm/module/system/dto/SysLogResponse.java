package com.aigicrm.module.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 操作日志列表接口的出参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。
 * 字段与 {@code SysLog} 逐个同名同类型，只为让控制器不直接用实体；发出去的 JSON 和原来一样。
 * 不加任何方法：多一个 getter 就会多发一个字段。
 */
@Data
public class SysLogResponse {
    private Long id;
    private Long userId;
    private String username;
    private String module;
    private String action;
    private String targetType;
    private Long targetId;
    private String detail;
    private String ip;
    private LocalDateTime createdAt;
}
