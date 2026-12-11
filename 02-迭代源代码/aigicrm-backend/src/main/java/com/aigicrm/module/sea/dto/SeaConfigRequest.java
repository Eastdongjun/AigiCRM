package com.aigicrm.module.sea.dto;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 公海池配置在接口上的入参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批）：新建、编辑的请求体。
 * 字段与 {@code BizSeaConfig} 逐个同名同类型，只为让控制器不直接用实体；请求体怎么读、读进来是什么，和原来一样。
 * 不加任何方法：多一个 getter 就多发一个字段。校验不在这里——原来控制器里只有编辑时那一道，逐字搬进了 {@code SeaFacade}。
 */
@Data
public class SeaConfigRequest {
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
