package com.aigicrm.module.score.controller;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.ControllerHttpSupport;
import com.aigicrm.architecture.dto.ControllerJsonPins;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.module.score.entity.BizScoreItem;
import com.aigicrm.module.score.service.ScoreService;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 学分控制器九个接口对外的行为（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批，清控制器之前先钉）。
 * 搬之前，学分项的请求体直接读成实体交给服务、服务给的实体原样发出去；
 * 搬之后，请求体读成 Request、经门面转成实体，出参经门面转成 Response。这个文件在两种情况下都原样跑、一个字不改。
 * 表格、排行、导出、批量保存的入参出参本来就是 Map / 响应流，不在要换的范围里，一并钉住是为了证明搬的时候别的接口一行没变。
 * 完整环境里的那一层另见 {@code ScoreControllerFullEnvIT}。
 */
class ScoreControllerShapeTest {

    private static final String BASE = "/api/score";
    private static final String ITEMS = BASE + "/items";
    private static final String BATCH = BASE + "/entries/batch";
    private static final String PERIOD = "2026-12";

    private final ScoreService scoreService = mock(ScoreService.class);
    private final MockMvc mockMvc =
            ControllerHttpSupport.mockMvc(ScoreController.class, Map.of(ScoreService.class, scoreService));

    // ==================== 学分项：新建 ====================

    @Test
    void addItem_handsTheServiceTheBodyReadStraightIntoTheEntity_andSendsBackWhatTheServiceReturns() {
        String body = filledBody();
        BizScoreItem saved = SampleValues.fill(BizScoreItem.class);
        saved.setId(99L);
        when(scoreService.addItem(any(BizScoreItem.class))).thenReturn(saved);

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(ITEMS), body);

        ControllerJsonPins.assertDataIs(saved, result, "新增应把服务返回的对象原样发出去");
        BizScoreItem sent = ControllerJsonPins.received(BizScoreItem.class, captor -> verify(scoreService).addItem(captor.capture()));
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, BizScoreItem.class), sent,
                "服务应该收到和「把这段请求体直接读成实体」一模一样的对象");
    }

    @Test
    void addItem_bodyWithAnUnknownField_isIgnored() {
        String body = filledBody().replaceFirst("\\{", "{\"nope\":1,");

        ControllerJsonPins.sendJson(mockMvc, post(ITEMS), body);

        BizScoreItem sent = ControllerJsonPins.received(BizScoreItem.class, captor -> verify(scoreService).addItem(captor.capture()));
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, BizScoreItem.class), sent, "请求体里多出来的字段应被忽略，其余照旧");
    }

    @Test
    void addItem_withTheCategoryBlank_isRejectedBeforeReachingTheService() {
        for (String body : List.of("{\"category\":\" \",\"product\":\"甲\"}", "{\"product\":\"甲\"}")) {
            ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, post(ITEMS), body), "学分类别不能为空");
        }
        verifyNoInteractions(scoreService);
    }

    @Test
    void addItem_withTheProductBlank_isRejectedBeforeReachingTheService() {
        for (String body : List.of("{\"category\":\"甲\",\"product\":\" \"}", "{\"category\":\"甲\"}")) {
            ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, post(ITEMS), body), "学分产品不能为空");
        }
        verifyNoInteractions(scoreService);
    }

    @Test
    void addItem_noBody_isRejectedBeforeReachingTheService() {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, post(ITEMS));

        assertEquals(400, result.getResponse().getStatus());
        verifyNoInteractions(scoreService);
    }

    // ==================== 学分项：编辑、删除 ====================

    @Test
    void updateItem_takesTheIdFromThePath_andEverythingElseFromTheBody() {
        String body = filledBody();
        BizScoreItem expected = ControllerJsonPins.read(body, BizScoreItem.class);
        expected.setId(42L);

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(ITEMS + "/42"), body);

        ControllerJsonPins.assertEmptySuccess(result, "编辑成功、不带数据");
        BizScoreItem sent = ControllerJsonPins.received(BizScoreItem.class, captor -> verify(scoreService).updateItem(captor.capture()));
        ControllerJsonPins.assertSameJson(expected, sent, "编号取路径上的，其余取请求体的");
    }

    @Test
    void updateItem_withABlankCategory_goesToTheServiceUnchecked() {
        // 既有行为：只有新建校验类别和产品，编辑不校验，原样交给服务
        ControllerJsonPins.sendJson(mockMvc, put(ITEMS + "/42"), "{\"category\":\" \"}");

        BizScoreItem sent = ControllerJsonPins.received(BizScoreItem.class, captor -> verify(scoreService).updateItem(captor.capture()));
        assertEquals(" ", sent.getCategory());
        assertEquals(Long.valueOf(42L), sent.getId());
    }

    @Test
    void deleteItem_passesTheIdThrough_andRepliesWithAnEmptySuccess() {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, delete(ITEMS + "/42"));

        ControllerJsonPins.assertEmptySuccess(result, "删除成功、不带数据");
        verify(scoreService).deleteItem(42L);
    }

    // ==================== 读：表格、排行 ====================

    @Test
    void getGrid_isSentExactlyAsTheServiceGivesIt() {
        Map<String, Object> grid = Map.of("period", PERIOD, "rows", List.of(Map.of("itemId", 1, "score", 5)), "total", 7);
        when(scoreService.getGrid(PERIOD)).thenReturn(grid);

        ControllerJsonPins.assertDataIs(grid, mockMvc, get(BASE + "/grid").param("period", PERIOD), "表格应是服务给的那一份");
    }

    @Test
    void ranking_isThePersonalOneByDefault_andTheDepartmentOneWhenAsked() {
        List<Map<String, Object>> personal = List.of(Map.of("rank", 1, "total", 9.5));
        List<Map<String, Object>> department = List.of(Map.of("rank", 1, "total", 40));
        when(scoreService.ranking(null)).thenReturn(personal);
        when(scoreService.deptRanking(PERIOD)).thenReturn(department);

        ControllerJsonPins.assertDataIs(personal, mockMvc, get(BASE + "/ranking"), "不带参数时是个人排行");
        ControllerJsonPins.assertDataIs(department, mockMvc, get(BASE + "/ranking").param("type", "dept").param("period", PERIOD),
                "type=dept 时是部门排行");
    }

    @Test
    void rankingStats_andDeptMembers_areSentExactlyAsTheServiceGivesThem() {
        Map<String, Object> stats = Map.of("entries", 12, "average", 6.25);
        Map<String, Object> members = Map.of("deptName", "销售一部", "rows", List.of(Map.of("userId", 3, "total", 8)));
        when(scoreService.rankingStats(PERIOD)).thenReturn(stats);
        when(scoreService.deptMembers(PERIOD, "销售一部")).thenReturn(members);

        ControllerJsonPins.assertDataIs(stats, mockMvc, get(BASE + "/ranking/stats").param("period", PERIOD), "统计应是服务给的那一份");
        ControllerJsonPins.assertDataIs(members, mockMvc, get(BASE + "/ranking/dept-members").param("period", PERIOD).param("deptName", "销售一部"),
                "部门成员明细应是服务给的那一份");
    }

    // ==================== 写：批量保存 ====================

    @Test
    void batchSave_passesTheThreePartsThrough_andRepliesWithAnEmptySuccess() {
        String body = "{\"period\":\"" + PERIOD + "\",\"entries\":[{\"itemId\":1,\"score\":5},{\"itemId\":2,\"score\":3}],\"participantIds\":[7,8]}";

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(BATCH), body);

        ControllerJsonPins.assertEmptySuccess(result, "保存成功、不带数据");
        List<Map<String, Object>> entries = ControllerJsonPins.receivedList(
                captor -> verify(scoreService).batchSave(eq(PERIOD), captor.capture(), eq(List.of(7L, 8L))));
        ControllerJsonPins.assertSameJson(List.of(Map.of("itemId", 1, "score", 5), Map.of("itemId", 2, "score", 3)), entries,
                "评分明细应原样交给服务");
    }

    @Test
    void batchSave_withoutParticipantIds_handsTheServiceAnEmptyList() {
        String body = "{\"period\":\"" + PERIOD + "\",\"entries\":[{\"itemId\":1,\"score\":5}]}";

        ControllerJsonPins.sendJson(mockMvc, post(BATCH), body);

        verify(scoreService).batchSave(eq(PERIOD), any(), eq(List.of()));
    }

    @Test
    void batchSave_withThePeriodOrTheEntriesMissing_isRejectedBeforeReachingTheService() {
        for (String body : List.of("{\"entries\":[]}", "{\"entries\":[{\"itemId\":1}]}")) {
            ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, post(BATCH), body), "评分周期不能为空");
        }
        for (String body : List.of("{\"period\":\"" + PERIOD + "\"}", "{\"period\":\"" + PERIOD + "\",\"entries\":[]}")) {
            ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, post(BATCH), body), "评分数据不能为空");
        }
        verifyNoInteractions(scoreService);
    }

    // ==================== 导出 ====================

    @Test
    void exportGrid_handsThePeriodAndTheResponseToTheService() throws Exception {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, get(BASE + "/export/grid").param("period", PERIOD));

        assertEquals(200, result.getResponse().getStatus(), "导出接口自己往响应里写，状态码是 200");
        verify(scoreService).exportGrid(eq(PERIOD), any(HttpServletResponse.class));
    }

    private static String filledBody() {
        return AppJson.text(SampleValues.fill(BizScoreItem.class));
    }
}
