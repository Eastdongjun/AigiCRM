package com.aigicrm.module.score.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 学分项新增、编辑接口的入参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210，高风险批）。
 * 字段与 {@code BizScoreItem} 逐个同名同类型，只为让控制器不直接用实体；同一段请求体读进来的结果和原来一样。
 * 不加任何方法。
 */
@Data
public class ScoreItemRequest {
    private Long id;
    private String category;
    private String product;
    private Integer scoreMin;
    private Integer scoreMax;
    private Integer sortOrder;
    private Integer deleted;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    /** 大类显示名（不入库） */
    private String categoryName;
}
