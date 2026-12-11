package com.aigicrm.module.incentive.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 激励类别新建、编辑接口的入参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批）。
 * 字段与 {@code BizIncentiveCategory} 逐个同名同类型——不入库的子类别和角标记录数也在：请求体里给了它们，原来也是照读不误。
 * 只为让控制器不直接用实体；同一段请求体读进来、转成实体之后的结果和原来一样。不加任何方法。
 */
@Data
public class IncentiveCategoryRequest {
    private Long id;
    private Long parentId;
    private String categoryName;
    private String categoryCode;
    private Integer score;
    private Integer sortOrder;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private List<IncentiveCategoryRequest> children;
    @JsonProperty("_recordCount")
    private Integer recordCount;
}
