package com.aigicrm.module.sea.dto;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 公海池配置在接口上的出参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批）：池配置的列表、当前人可见的池。
 * 字段与 {@code BizSeaConfig} 逐个同名同类型（不入库的展示用名称也在：办事处、角色、可见范围和四个操作权限的名字），
 * 只为让控制器不直接用实体；发出去的 JSON 和原来一样。不加任何方法：多一个 getter 就会多发一个字段。
 */
@Data
public class SeaConfigResponse {
    private Long id;
    private String poolName;
    private String regionIds;
    private String viewRoleIds;
    private String visibleDeptIds;
    private String visibleUserIds;
    private String editDeptIds;
    private String editUserIds;
    private String deleteDeptIds;
    private String deleteUserIds;
    private String importDeptIds;
    private String importUserIds;
    private String claimDeptIds;
    private String claimUserIds;
    private String editRoleIds;
    private String deleteRoleIds;
    private String importRoleIds;
    private String claimRoleIds;
    private Integer sortOrder;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private String regionNames;
    private String viewRoleNames;
    private String visibleNames;
    private String editNames;
    private String deleteNames;
    private String importNames;
    private String claimNames;
}
