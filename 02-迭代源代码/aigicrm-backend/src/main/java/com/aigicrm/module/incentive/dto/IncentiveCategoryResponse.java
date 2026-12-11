package com.aigicrm.module.incentive.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 激励类别在接口上的出参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批）：类别树（子类别一层层挂在里面）。
 * 字段与 {@code BizIncentiveCategory} 逐个同名同类型，只为让控制器不直接用实体；发出去的 JSON 和原来一样。
 * 不加任何方法：多一个 getter 就会多发一个字段。
 */
@Data
public class IncentiveCategoryResponse {
    private Long id;
    private Long parentId;
    private String categoryName;
    private String categoryCode;
    private Integer score;
    private Integer sortOrder;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private List<IncentiveCategoryResponse> children;
    @JsonProperty("_recordCount")
    private Integer recordCount;
}
