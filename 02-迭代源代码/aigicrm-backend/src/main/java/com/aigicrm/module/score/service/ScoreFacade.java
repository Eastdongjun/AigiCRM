package com.aigicrm.module.score.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.score.dto.ScoreItemRequest;
import com.aigicrm.module.score.dto.ScoreItemResponse;
import com.aigicrm.module.score.entity.BizScoreItem;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 学分控制器九个接口的门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210，高风险批）：
 * 学分项的入参、出参和实体之间做转换，原来控制器里落在入参上的那点校验原样搬到这里，让控制器不直接用实体。
 * 表格、批量保存、排行、导出本来就不碰实体的入参出参，这里只是原样转给服务。原来的 {@link ScoreService} 不动。
 */
@Service
@RequiredArgsConstructor
public class ScoreFacade {

    private final ScoreService scoreService;

    public ScoreItemResponse addItem(ScoreItemRequest item) {
        // 【六层验收 2026-11-08】空body 500 修复：空对象缺类别/产品直达 DB NOT NULL 报 500，前置 400
        if (item == null || item.getCategory() == null || item.getCategory().isBlank()) {
            throw new BusinessException(400, "学分类别不能为空");
        }
        if (item.getProduct() == null || item.getProduct().isBlank()) {
            throw new BusinessException(400, "学分产品不能为空");
        }
        return toResponse(scoreService.addItem(toEntity(item)));
    }

    /** 编号取路径上的那一个，其余取请求体的 */
    public void updateItem(Long id, ScoreItemRequest item) {
        BizScoreItem entity = Objects.requireNonNull(toEntity(item));
        entity.setId(id);
        scoreService.updateItem(entity);
    }

    public void deleteItem(Long id) {
        scoreService.deleteItem(id);
    }

    public Map<String, Object> getGrid(String period) {
        return scoreService.getGrid(period);
    }

    public void batchSave(String period, List<Map<String, Object>> entries, List<Long> participantIds) {
        scoreService.batchSave(period, entries, participantIds);
    }

    public List<Map<String, Object>> ranking(String period) {
        return scoreService.ranking(period);
    }

    public List<Map<String, Object>> deptRanking(String period) {
        return scoreService.deptRanking(period);
    }

    public Map<String, Object> rankingStats(String period) {
        return scoreService.rankingStats(period);
    }

    public Map<String, Object> deptMembers(String period, String deptName) {
        return scoreService.deptMembers(period, deptName);
    }

    public void exportGrid(String period, HttpServletResponse response) throws Exception {
        scoreService.exportGrid(period, response);
    }

    /** 下面两个是转换。null 进 null 出；公开静态，钉直接调它们 */
    public static BizScoreItem toEntity(ScoreItemRequest request) {
        if (request == null) {
            return null;
        }
        BizScoreItem entity = new BizScoreItem();
        entity.setId(request.getId());
        entity.setCategory(request.getCategory());
        entity.setProduct(request.getProduct());
        entity.setScoreMin(request.getScoreMin());
        entity.setScoreMax(request.getScoreMax());
        entity.setSortOrder(request.getSortOrder());
        entity.setDeleted(request.getDeleted());
        entity.setCreatedAt(request.getCreatedAt());
        entity.setUpdatedAt(request.getUpdatedAt());
        entity.setCategoryName(request.getCategoryName());
        return entity;
    }

    public static ScoreItemResponse toResponse(BizScoreItem item) {
        if (item == null) {
            return null;
        }
        ScoreItemResponse response = new ScoreItemResponse();
        response.setId(item.getId());
        response.setCategory(item.getCategory());
        response.setProduct(item.getProduct());
        response.setScoreMin(item.getScoreMin());
        response.setScoreMax(item.getScoreMax());
        response.setSortOrder(item.getSortOrder());
        response.setDeleted(item.getDeleted());
        response.setCreatedAt(item.getCreatedAt());
        response.setUpdatedAt(item.getUpdatedAt());
        response.setCategoryName(item.getCategoryName());
        return response;
    }
}
