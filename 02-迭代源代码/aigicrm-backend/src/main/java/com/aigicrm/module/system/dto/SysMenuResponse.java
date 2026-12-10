package com.aigicrm.module.system.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 菜单树接口的出参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。
 * 字段与 {@code SysMenu} 逐个同名同类型，只为让控制器不直接用实体；发出去的 JSON 和原来一样。
 * 不加任何方法：多一个 getter 就会多发一个字段。
 */
@Data
public class SysMenuResponse {
    private Long id;
    private Long parentId;
    private String menuName;
    private Integer menuType;
    private String path;
    private String component;
    private String permission;
    private String icon;
    private Integer sortOrder;
    private Integer visible;
    private Integer status;
    private LocalDateTime createdAt;
    private List<SysMenuResponse> children;
}
