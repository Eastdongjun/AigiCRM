package com.aigicrm.module.sea.dto;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 公海池里一条记录在接口上的出参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批）。
 * 字段与 {@code BizSeaPool} 逐个同名同类型（不入库的客户名、客户编号、原负责人姓名、「能不能改 / 删 / 捞」也在），
 * 只为让控制器不直接用实体；发出去的 JSON 和原来一样。不加任何方法：多一个 getter 就会多发一个字段。
 */
@Data
public class SeaPoolResponse {
    private Long id;
    private Long customerId;
    private Long poolId;
    private Long originalOwnerId;
    private String enterReason;
    private LocalDateTime enterDate;
    private Long claimUserId;
    private LocalDateTime claimDate;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private String customerName;
    private String customerCode;
    private String industry;
    private String originalOwnerName;
    private String region;
    private String poolName;
    private Boolean canEdit;
    private Boolean canDelete;
    private Boolean canClaim;
}
