package com.aigicrm.module.statistics.controller;

import com.aigicrm.common.Result;
import com.aigicrm.module.statistics.service.StatisticsQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 统计报表接口
 *
 * 【需求】统计看板/日报/周报/指标排行/经营分析/团队动态
 * 【方法】数据查询与组装全部委托 StatisticsQueryService（分层约束：Controller 不直查 Mapper）
 * 【业务规则】统计接口权限：统一单键 statistics:view(2026-11-12 裁决A, dashboard:view 退役)；指标详情同码
 */
@RestController
@RequestMapping("/api/statistics")
@RequiredArgsConstructor
public class StatisticsController {

    private final StatisticsQueryService statisticsQueryService;

    @GetMapping("/dashboard")
    @PreAuthorize("hasAuthority('statistics:view')")
    public Result<Map<String, Object>> dashboard() {
        return Result.ok(statisticsQueryService.dashboard());
    }

    @GetMapping("/daily-stats")
    @PreAuthorize("hasAuthority('statistics:view')")
    public Result<Map<String, Object>> dailyStats() {
        return Result.ok(statisticsQueryService.dailyStats());
    }

    @GetMapping("/weekly-stats")
    @PreAuthorize("hasAuthority('statistics:view')")
    public Result<Map<String, Object>> weeklyStats() {
        return Result.ok(statisticsQueryService.weeklyStats());
    }

    @GetMapping("/indicator-stats")
    @PreAuthorize("hasAuthority('statistics:view')")
    public Result<Map<String, Object>> indicatorStats() {
        return Result.ok(statisticsQueryService.indicatorStats());
    }

    @GetMapping("/customer-rankings")
    @PreAuthorize("hasAuthority('statistics:view')")
    public Result<Map<String, Object>> customerRankings(@RequestParam(required = false) String period) {
        return Result.ok(statisticsQueryService.customerRankings(period));
    }

    @GetMapping("/analysis")
    @PreAuthorize("hasAuthority('statistics:view')")
    public Result<Map<String, Object>> analysis(@RequestParam(defaultValue = "0") int year,
                                                @RequestParam(required = false) Long officeId,
                                                @RequestParam(required = false) Long deptId) {
        return Result.ok(statisticsQueryService.analysis(year, officeId, deptId));
    }

    @GetMapping("/team-activities")
    @PreAuthorize("hasAuthority('statistics:view')")
    public Result<List<Map<String, Object>>> teamActivities() {
        return Result.ok(statisticsQueryService.teamActivities());
    }

    /** 【2026-12-29 模块看板】文件看板：文件总数/大小/月度上传/空间分布/上传人 Top8（service 内按 file:view 判权） */
    @GetMapping("/file-dashboard")
    @PreAuthorize("hasAuthority('statistics:view')")
    public Result<Map<String, Object>> fileDashboard(@RequestParam(defaultValue = "0") int year,
                                                     @RequestParam(required = false) Long officeId,
                                                     @RequestParam(required = false) Long deptId) {
        return Result.ok(statisticsQueryService.fileDashboard(year, officeId, deptId));
    }

    /** 【2026-12-29 模块看板】人员看板：人员总数/在职停用/月增/部门岗位分布（service 内按 system:user:view 判权） */
    @GetMapping("/personnel-dashboard")
    @PreAuthorize("hasAuthority('statistics:view')")
    public Result<Map<String, Object>> personnelDashboard() {
        return Result.ok(statisticsQueryService.personnelDashboard());
    }
}
