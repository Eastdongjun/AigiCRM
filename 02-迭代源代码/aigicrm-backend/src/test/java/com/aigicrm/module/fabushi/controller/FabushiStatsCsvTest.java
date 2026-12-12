package com.aigicrm.module.fabushi.controller;

import com.aigicrm.common.engine.ExportAuditService;
import com.aigicrm.module.fabushi.service.FabushiDashboardService;
import com.aigicrm.module.fabushi.service.FabushiStatsService;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 【FABUSHI-DELTA-20261212 C7 · R7a】法布施月报导出（CSV）：成员榜后面多三列「诵读天数 / 随施天数 / 再读天数」。
 * 看板给的数据是替身——这里只看控制器怎么把数据写成 CSV；天数怎么算在 FabushiStatsRedesignTest / FabushiMonthlyReportTest。
 */
class FabushiStatsCsvTest {

    private static final String MONTH = "2026-11";
    private static final String HEADING = "成员,部门,已读天数,已读人次,发布,获木鱼,诵读天数,随施天数,再读天数";

    private final FabushiDashboardService dashboardService = mock(FabushiDashboardService.class);
    private final FabushiStatsController controller = new FabushiStatsController(
            mock(FabushiStatsService.class), dashboardService, mock(ExportAuditService.class));

    @Test
    void monthlyExport_memberRows_endWithTheThreeDayCounts() {
        when(dashboardService.monthly(MONTH)).thenReturn(Map.of("month", MONTH, "ranking", List.of(
                member("甲", "一部", 3, 5, 6, 2, 2, 1, 0),
                member("乙,平", "二部", 1, 1, 1, 0, 0, 1, 0))));

        String csv = monthlyExport();

        assertTrue(csv.contains(HEADING), "成员榜的表头应多三列，实际: " + csv);
        assertTrue(csv.contains("\n甲,一部,3,5,6,2,2,1,0\n"), "每行的最后应是三个天数，实际: " + csv);
        assertTrue(csv.contains("\n\"乙,平\",二部,1,1,1,0,0,1,0\n"), "带逗号的名字照旧加引号，后面仍是三个天数，实际: " + csv);
    }

    @Test
    void monthlyExport_aRowWithoutTheDayCounts_leavesTheThreeCellsEmpty() {
        when(dashboardService.monthly(MONTH)).thenReturn(Map.of("month", MONTH,
                "ranking", List.of(member("丙", "三部", 3, 5, 6, 2, null, null, null))));

        String csv = monthlyExport();

        assertTrue(csv.contains("\n丙,三部,3,5,6,2,,,\n"), "缺的天数应留空格，不该写成 null，实际: " + csv);
    }

    private String monthlyExport() {
        return new String(controller.monthlyExport(MONTH).getBody(), StandardCharsets.UTF_8);
    }

    /** 成员榜的一行：姓名、部门，后面依次是已读天数、已读人次、发布、获木鱼、诵读天数、随施天数、再读天数（缺的给 null） */
    private static Map<String, Object> member(String name, String dept, Object... numbers) {
        String[] keys = {"readDays", "readCount", "postCount", "likesReceived", "songduDays", "suishiDays", "zaiduDays"};
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("userName", name);
        row.put("deptName", dept);
        for (int i = 0; i < keys.length; i++) {
            row.put(keys[i], i < numbers.length ? numbers[i] : null);
        }
        return row;
    }
}
