package com.aigicrm.module.score.controller;
import org.springframework.security.access.prepost.PreAuthorize;

import com.aigicrm.common.BusinessException;
import com.aigicrm.common.Result;
import com.aigicrm.module.score.dto.ScoreItemRequest;
import com.aigicrm.module.score.dto.ScoreItemResponse;
import com.aigicrm.module.score.service.ScoreFacade;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/score")
@RequiredArgsConstructor
public class ScoreController {

    private final ScoreFacade scoreFacade;

    // ====== 学分项 ======

    @PostMapping("/items")
    @PreAuthorize("hasAuthority('score:manage')")
    public Result<ScoreItemResponse> addItem(@RequestBody ScoreItemRequest item) {
        // 【六层验收 2026-11-08】空body 500 修复：空对象缺类别/产品直达 DB NOT NULL 报 500，前置 400
        // 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210】2026-12-12：这两处校验原样搬进了 ScoreFacade.addItem
        return Result.ok(scoreFacade.addItem(item));
    }

    @PutMapping("/items/{id}")
    @PreAuthorize("hasAuthority('score:manage')")
    public Result<Void> updateItem(@PathVariable Long id, @RequestBody ScoreItemRequest item) {
        scoreFacade.updateItem(id, item);
        return Result.ok();
    }

    @DeleteMapping("/items/{id}")
    @PreAuthorize("hasAuthority('score:manage')")
    public Result<Void> deleteItem(@PathVariable Long id) {
        scoreFacade.deleteItem(id);
        return Result.ok();
    }

    // ====== 评分表格 ======

    @GetMapping("/grid")
    @PreAuthorize("hasAuthority('score:view')")
    public Result<Map<String, Object>> getGrid(@RequestParam String period) {
        return Result.ok(scoreFacade.getGrid(period));
    }

    @PreAuthorize("hasAuthority('score:entry')")
    @PostMapping("/entries/batch")
    @SuppressWarnings("unchecked")
    public Result<Void> batchSave(@RequestBody Map<String, Object> body) {
        // 【六层验收 2026-11-08】空body 500 修复：空对象缺周期/数据, entries=null 在 Service 层 NPE 报 500，前置 400
        String period = body == null ? null : (String) body.get("period");
        List<Map<String, Object>> entries = body == null ? null : (List<Map<String, Object>>) body.get("entries");
        if (period == null || period.isBlank()) {
            throw new BusinessException(400, "评分周期不能为空");
        }
        if (entries == null || entries.isEmpty()) {
            throw new BusinessException(400, "评分数据不能为空");
        }
        List<Long> participantIds = new java.util.ArrayList<>();
        Object pids = body.get("participantIds");
        if (pids instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Number n) participantIds.add(n.longValue());
            }
        }
        scoreFacade.batchSave(period, entries, participantIds);
        return Result.ok();
    }

    // ====== 排行榜 ======

    @GetMapping("/ranking")
    @PreAuthorize("hasAuthority('score:view')")
    public Result<List<Map<String, Object>>> ranking(
            @RequestParam(required = false) String period,
            @RequestParam(defaultValue = "personal") String type) {
        if ("dept".equals(type)) {
            return Result.ok(scoreFacade.deptRanking(period));
        }
        return Result.ok(scoreFacade.ranking(period));
    }

    @GetMapping("/ranking/stats")
    @PreAuthorize("hasAuthority('score:view')")
    public Result<Map<String, Object>> rankingStats(
            @RequestParam(required = false) String period) {
        return Result.ok(scoreFacade.rankingStats(period));
    }

    /** 【2026-11-07 用户令"部门排行做成明细, PC端也一样"】部门成员明细: 部门行点开看成员得分,
     *  双端(MP 明细页 dept 模式 / PC 排行页部门行弹窗)共用; 与排行同门 score:view */
    @GetMapping("/ranking/dept-members")
    @PreAuthorize("hasAuthority('score:view')")
    public Result<Map<String, Object>> deptMembers(
            @RequestParam(required = false) String period,
            @RequestParam String deptName) {
        return Result.ok(scoreFacade.deptMembers(period, deptName));
    }

    // ====== 导出 ======

    @GetMapping("/export/grid")
    // 【修复 2026-10-08 需求对齐】导出与前端按钮同门(score:manage,录入页仅管理员可见导出按钮);
    // 原挂 score:view 使只读查看者可直连 API 导出全量学分
    @PreAuthorize("hasAuthority('score:manage')")
    public void exportGrid(@RequestParam String period, HttpServletResponse response) throws Exception {
        scoreFacade.exportGrid(period, response);
    }
}
