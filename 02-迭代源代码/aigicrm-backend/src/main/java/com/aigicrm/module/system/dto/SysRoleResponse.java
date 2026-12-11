package com.aigicrm.module.system.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 角色列表、详情接口的出参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。
 * 字段与 {@code SysRole} 逐个同名同类型，只为让控制器不直接用实体；发出去的 JSON 和原来一样。
 * 不加任何方法：多一个 getter 就会多发一个字段。
 */
@Data
public class SysRoleResponse {
    private Long id;
    private String roleName;
    private String roleCode;
    private String description;
    private String dataScope;
    private Long orgId;
    /** 集团归属ID(默认1=主集团;列表按集团边界过滤) */
    private Long groupId;
    private Integer sortOrder;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private List<Long> menuIds;
    /** custom 类型时选中的组织ID列表 */
    private List<Long> orgIds;
}
