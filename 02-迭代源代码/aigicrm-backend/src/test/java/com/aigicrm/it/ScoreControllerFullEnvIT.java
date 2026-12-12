package com.aigicrm.it;

import com.aigicrm.module.score.controller.ScoreController;
import com.aigicrm.module.score.entity.BizScoreItem;
import com.aigicrm.module.score.service.ScoreService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批 · 完整环境的钉】学分控制器在真应用上端到端打一遍（2026-12-12）。
 * 底座和几类断言的说明见 {@link AbstractControllerFullEnvIT}。
 *
 * <p>九个接口：读表格 / 个人排行 / 部门排行 / 排行统计 / 部门成员明细、导出、批量保存、学分项的新建 / 编辑 / 删除。
 * 这一批要换入参出参的只有学分项的三个写接口（请求体是实体、新建的返回也是实体），其余的入参出参本来就是 Map / 响应流——
 * 一并钉登记和「读 = 服务给的」，是为了证明搬的时候别的接口一行没变。钉的是：登记；
 * 新建：类别 / 产品留空 → 400、库里不写；成功时库里那一行逐列相同、没给排序号时排到最后、操作日志多一行（详情是产品名）；
 * 编辑 → 库里逐列相同、操作日志「编辑」；编辑一个不存在的编号不报错（既有行为）；删除 → 行不再在用、操作日志「删除」；
 * 批量保存缺周期 / 缺明细 → 400、成功时评分明细和参与名单落库；没有任何评分的周期读四个排行 / 统计接口 → 成功、数据是空的
 * （【SCORE-RANKING-EMPTY-PERIOD-FIX-DELTA-20261212】修之前是四个 500）；
 * 只能看的人调写接口 → 403；没有权限码 → 403；
 * 配了守卫规则 → 学分项的三个写接口都被拦（批量保存的方法名不在守卫认的前缀里，这一条不在这里钉，见
 * {@code ActionGuardCoverageTest}）；字段规则把表格里学分项的「最高分」去掉。</p>
 *
 * <p>夹具：学分项都是经接口建的；评分明细和参与名单是经「批量保存」建的，都夹在两个没人用过的年份上（收尾时删）。</p>
 */
class ScoreControllerFullEnvIT extends AbstractControllerFullEnvIT {

    private static final String BASE = "/api/score";
    private static final String ITEMS = BASE + "/items";
    private static final String BATCH = BASE + "/entries/batch";
    /** 有评分的周期（周期名和前端一致：年份 + 全年）：评分夹具都夹在这上面 */
    private static final String PERIOD = "2099全年";
    /** 一个肯定没有任何评分的周期：拿来钉「没有评分的周期四个排行 / 统计接口成功、数据是空的」 */
    private static final String EMPTY_PERIOD = "2098全年";
    private static final String VIEW = "score:view";
    private static final String MANAGE = "score:manage";
    private static final String ENTRY = "score:entry";
    /** 动作守卫认的实体名：控制器类名去掉 Controller、首字母小写 */
    private static final String GUARD_ENTITY = "score";
    /** 被隐藏的字段 */
    private static final String HIDDEN = "scoreMax";
    private static final String TABLE = "biz_score_item";

    private long editor;
    private long viewer;
    private long outsider;
    private long denied;
    private long ruleBound;
    private String companyDeptName;

    @BeforeAll
    void seed() {
        editor = userWith("学分-编辑", VIEW, MANAGE, ENTRY);
        viewer = userWith("学分-查看", VIEW);
        outsider = userWith("学分-无权限");
        denied = userWith("学分-守卫", VIEW, MANAGE, ENTRY);
        denyActions(denied, "学分-守卫", GUARD_ENTITY, "create", "edit", "delete");
        ruleBound = userWith("学分-隐藏区间", VIEW);
        bindRule(ruleBound, "学分-隐藏区间", "field_visible", "customer", "{\"hidden\":[\"" + HIDDEN + "\"]}");
        companyDeptName = appJdbc.queryForObject("SELECT dept_name FROM sys_dept WHERE id = ?", String.class, company);
    }

    // ==================== 登记 ====================

    @Test
    void registeredEndpoints_areExactlyTheRecordedOnes() {
        assertEndpoints(ScoreController.class,
                "DELETE /api/score/items/{id}=deleteItem",
                "GET /api/score/export/grid=exportGrid",
                "GET /api/score/grid=getGrid",
                "GET /api/score/ranking=ranking",
                "GET /api/score/ranking/dept-members=deptMembers",
                "GET /api/score/ranking/stats=rankingStats",
                "POST /api/score/entries/batch=batchSave",
                "POST /api/score/items=addItem",
                "PUT /api/score/items/{id}=updateItem");
    }

    // ==================== 读 ====================

    @Test
    void theGridSentOut_equalsWhatTheServiceGivesTheSameUser_andHoldsTheCreatedItem() throws Exception {
        long item = create(editor, "读表格用");
        // 这个周期上得先有评过分的同事和分数：不然换一个周期读出来的表格一模一样，比不出「周期传对了」。
        // 读的人就用打分的这个人自己：表格按读的人的数据范围收口，别人打的分他不一定看得到
        score(editor, item);

        Reply reply = call(editor, get(BASE + "/grid").param("period", PERIOD));

        assertDataEqualsService(editor, reply, () -> service().getGrid(PERIOD), "有权限码的人读学分表格");
        JsonNode data = assertOk(reply, "学分表格").path("data");
        assertTrue(ids(data.path("items")).contains(item), "刚建的学分项应在表格的学分项列表里");
        assertTrue(ids(data.path("users")).contains(editor), "在这个周期上评过分的人应在表格的同事名单里");
        assertFalse(data.path("scores").isEmpty(), "这个周期的分数应在表格里");
    }

    @Test
    void theRankingsAndStats_forAPeriodWithScores_areSentExactlyAsTheServiceGivesThem() throws Exception {
        score(editor, create(editor, "排行用"));

        assertDataEqualsService(viewer, call(viewer, get(BASE + "/ranking").param("period", PERIOD)), () -> service().ranking(PERIOD), "读个人排行");
        assertDataEqualsService(viewer, call(viewer, get(BASE + "/ranking").param("type", "dept").param("period", PERIOD)),
                () -> service().deptRanking(PERIOD), "读部门排行");
        assertDataEqualsService(viewer, call(viewer, get(BASE + "/ranking/stats").param("period", PERIOD)),
                () -> service().rankingStats(PERIOD), "读排行统计");
        assertDataEqualsService(viewer, call(viewer, get(BASE + "/ranking/dept-members").param("period", PERIOD).param("deptName", companyDeptName)),
                () -> service().deptMembers(PERIOD, companyDeptName), "读部门成员明细");
    }

    @Test
    void theFourRankingReads_forAPeriodNobodyHasScored_succeedWithEmptyData_exactlyAsTheServiceGivesThem() throws Exception {
        // 【SCORE-RANKING-EMPTY-PERIOD-FIX-DELTA-20261212】这个周期一条评分都没有时，四个读接口都成功，数据是空的（空列表 / 零）。
        // 12-12 上午补钉时这里是四个 500：ScoreService.ranking 拿一个空的编号集合去查用户名，拼出 IN ()；缺陷修掉后这条改向。
        assertDataEqualsService(viewer, call(viewer, get(BASE + "/ranking").param("period", EMPTY_PERIOD)),
                () -> service().ranking(EMPTY_PERIOD), "读一个没有任何评分的周期的个人排行");
        assertDataEqualsService(viewer, call(viewer, get(BASE + "/ranking").param("type", "dept").param("period", EMPTY_PERIOD)),
                () -> service().deptRanking(EMPTY_PERIOD), "读一个没有任何评分的周期的部门排行");
        assertDataEqualsService(viewer, call(viewer, get(BASE + "/ranking/stats").param("period", EMPTY_PERIOD)),
                () -> service().rankingStats(EMPTY_PERIOD), "读一个没有任何评分的周期的排行统计");
        assertDataEqualsService(viewer, call(viewer, get(BASE + "/ranking/dept-members").param("period", EMPTY_PERIOD).param("deptName", companyDeptName)),
                () -> service().deptMembers(EMPTY_PERIOD, companyDeptName), "读一个没有任何评分的周期的部门成员明细");

        // 再钉一遍「是空的」本身——只和服务比的话，服务哪天对空周期给出别的东西，上面四条也照样过
        JsonNode personal = assertOk(call(viewer, get(BASE + "/ranking").param("period", EMPTY_PERIOD)), "空周期的个人排行").path("data");
        assertTrue(personal.isArray() && personal.isEmpty(), "个人排行是空列表");
        JsonNode departments = assertOk(call(viewer, get(BASE + "/ranking").param("type", "dept").param("period", EMPTY_PERIOD)),
                "空周期的部门排行").path("data");
        assertTrue(departments.isArray() && departments.isEmpty(), "部门排行是空列表");
        JsonNode stats = assertOk(call(viewer, get(BASE + "/ranking/stats").param("period", EMPTY_PERIOD)), "空周期的排行统计").path("data");
        assertEquals(0, stats.path("participantCount").asInt(-1), "参与人数是 0");
        assertEquals(0, stats.path("deptCount").asInt(-1), "部门数是 0");
        assertEquals(0, stats.path("topScore").asInt(-1), "最高分是 0");
        JsonNode detail = assertOk(call(viewer, get(BASE + "/ranking/dept-members").param("period", EMPTY_PERIOD).param("deptName", companyDeptName)),
                "空周期的部门成员明细").path("data");
        assertTrue(detail.path("members").isArray() && detail.path("members").isEmpty(), "成员是空列表");
        assertEquals(0, detail.path("totalScore").asInt(-1), "总分是 0");
    }

    @Test
    void exportGrid_writesASpreadsheetForTheOneWhoMayExport() throws Exception {
        create(editor, "导出用");

        MvcResult result = perform(editor, get(BASE + "/export/grid").param("period", PERIOD));

        assertEquals(200, result.getResponse().getStatus(), "导出：状态码");
        assertTrue(result.getResponse().getContentAsByteArray().length > 0, "导出：应有内容");
    }

    @Test
    void aUserWithAHiddenFieldRule_getsTheGridWithoutThatField() throws Exception {
        create(editor, "字段规则用");

        assertFilteredLikeService(ruleBound, call(ruleBound, get(BASE + "/grid").param("period", PERIOD)), HIDDEN,
                () -> asUser(ruleBound, () -> service().getGrid(PERIOD)), "配了隐藏「" + HIDDEN + "」的人读学分表格");
    }

    // ==================== 写：学分项 ====================

    @Test
    void addItem_landsEveryFieldInTheRow_andIsLogged() throws Exception {
        BizScoreItem body = request("新建");
        long logs = logCount(editor);

        long id = create(editor, body);

        assertRowMatches(BizScoreItem.class, id, body, "新建学分项");
        assertEquals(logs + 1, logCount(editor), "新建进操作日志");
        // 详情是产品名：切面从入参取名，学分项的入参上只有产品名在它的名单里
        assertLatestLog(editor, "系统", "创建", body.getProduct(), "新建学分项");
    }

    @Test
    void addItem_withoutASortOrder_isPutLast() throws Exception {
        long before = count("SELECT COUNT(*) FROM " + TABLE + " WHERE deleted = 0");
        BizScoreItem body = request("排最后");
        body.setSortOrder(null);

        long id = create(editor, body);

        assertEquals(before + 1, count("SELECT sort_order FROM " + TABLE + " WHERE id = ?", id), "没给排序号时应排到最后（现有条数 + 1）");
    }

    @Test
    void addItem_withTheCategoryOrProductBlank_isRefused_andNothingIsWritten() throws Exception {
        BizScoreItem noCategory = request("没类别");
        noCategory.setCategory("  ");
        assertBusinessError(call(editor, json(post(ITEMS), noCategory)), 400, 400, null, "学分类别不能为空", "类别留空的新建");

        BizScoreItem noProduct = request("没产品");
        noProduct.setProduct(" ");
        assertBusinessError(call(editor, json(post(ITEMS), noProduct)), 400, 400, null, "学分产品不能为空", "产品留空的新建");

        assertEquals(0L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE product LIKE ?", "IT夹具-" + fx.tag() + "-产品-没%"),
                "两次都被拒了，库里不应有这两行");
    }

    @Test
    void updateItem_landsEveryGivenFieldInTheRow_andIsLogged() throws Exception {
        long target = create(editor, "被改的");
        BizScoreItem body = request("改过的");
        long logs = logCount(editor);

        assertOk(call(editor, json(put(ITEMS + "/" + target), body)), "编辑学分项");

        assertRowMatches(BizScoreItem.class, target, body, "编辑学分项");
        assertEquals(logs + 1, logCount(editor), "编辑进操作日志");
        assertLatestLog(editor, "系统", "编辑", body.getProduct(), "编辑学分项");
    }

    @Test
    void updateItem_ofAMissingItem_isAnEmptySuccess() throws Exception {
        // 既有行为：编辑不查这一行在不在，库里没有这个编号时什么也不改、照旧回成功
        assertOk(call(editor, json(put(ITEMS + "/" + missingId()), request("改不到"))), "编辑一个不存在的学分项");
    }

    @Test
    void deleteItem_takesTheRowOutOfUse_andIsLogged() throws Exception {
        long target = create(editor, "被删的");
        long logs = logCount(editor);

        assertOk(call(editor, delete(ITEMS + "/" + target)), "删除学分项");

        assertEquals(0L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE id = ? AND deleted = 0", target), "删除后这一行不再在用");
        assertEquals(logs + 1, logCount(editor), "删除进操作日志");
        assertLatestLog(editor, "系统", "删除", "ID:" + target, "删除学分项");
    }

    @Test
    void batchSave_withThePeriodOrTheEntriesMissing_isRefused() throws Exception {
        assertBusinessError(call(editor, json(post(BATCH), java.util.Map.of("entries", List.of()))), 400, 400, null, "评分周期不能为空", "缺周期的批量保存");
        assertBusinessError(call(editor, json(post(BATCH), java.util.Map.of("period", PERIOD))), 400, 400, null, "评分数据不能为空", "缺明细的批量保存");
    }

    @Test
    void batchSave_landsTheScoreAndTheParticipant_andIsLogged() throws Exception {
        long item = create(editor, "批量用");
        long logs = logCount(editor);

        score(editor, item);

        assertEquals(1L, count("SELECT COUNT(*) FROM biz_score_entry WHERE period = ? AND item_id = ? AND user_id = ? AND deleted = 0", PERIOD, item, editor),
                "评分明细落库");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_score_participant WHERE period = ? AND user_id = ?", PERIOD, editor), "参与名单落库");
        assertEquals(logs + 1, logCount(editor), "批量保存进操作日志");
        // 入参是 Map，键不在切面取名字的名单里，地址里也没有数字段：详情是空串
        assertLatestLog(editor, "系统", "批量保存", "", "批量保存");
    }

    // ==================== 拒绝 ====================

    @Test
    void aViewer_withoutTheWriteCodes_isDeniedOnTheFourWrites() throws Exception {
        long target = create(editor, "只读用例的");
        BizScoreItem body = request("只读改不动");

        assertDeniedByPermission(call(viewer, json(post(ITEMS), body)), "只能看的人新建学分项");
        assertDeniedByPermission(call(viewer, json(put(ITEMS + "/" + target), body)), "只能看的人编辑学分项");
        assertDeniedByPermission(call(viewer, delete(ITEMS + "/" + target)), "只能看的人删除学分项");
        assertDeniedByPermission(call(viewer, get(BASE + "/export/grid").param("period", PERIOD)), "只能看的人导出");
        assertDeniedByPermission(call(viewer, json(post(BATCH), java.util.Map.of("period", PERIOD, "entries", List.of()))),
                "只能看的人批量保存");
        assertEquals(1L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE id = ? AND deleted = 0", target), "只能看的人删不掉这一行");
    }

    @Test
    void aUserWithoutThePermissionCode_isDeniedOnAllNineEndpoints() throws Exception {
        long target = create(editor, "无权限用例的");
        BizScoreItem body = request("无权限改不动");

        assertDeniedByPermission(call(outsider, get(BASE + "/grid").param("period", PERIOD)), "没有权限码的人读学分表格");
        assertDeniedByPermission(call(outsider, get(BASE + "/ranking").param("period", PERIOD)), "没有权限码的人读个人排行");
        assertDeniedByPermission(call(outsider, get(BASE + "/ranking/dept-members").param("period", PERIOD).param("deptName", companyDeptName)),
                "没有权限码的人读部门成员明细");
        assertDeniedByPermission(call(outsider, get(BASE + "/ranking/stats").param("period", PERIOD)), "没有权限码的人读排行统计");
        assertDeniedByPermission(call(outsider, get(BASE + "/export/grid").param("period", PERIOD)), "没有权限码的人导出");
        assertDeniedByPermission(call(outsider, json(post(ITEMS), body)), "没有权限码的人新建学分项");
        assertDeniedByPermission(call(outsider, json(put(ITEMS + "/" + target), body)), "没有权限码的人编辑学分项");
        assertDeniedByPermission(call(outsider, delete(ITEMS + "/" + target)), "没有权限码的人删除学分项");
        assertDeniedByPermission(call(outsider, json(post(BATCH), java.util.Map.of("period", PERIOD, "entries", List.of()))),
                "没有权限码的人批量保存");
        assertEquals(1L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE id = ? AND deleted = 0", target), "没有权限码的人删不掉这一行");
    }

    @Test
    void aUserWithDenyRules_isStoppedByTheActionGuardOnTheThreeItemWrites() throws Exception {
        long target = create(editor, "守卫用例的");
        long before = count("SELECT COUNT(*) FROM " + TABLE);
        BizScoreItem body = request("守卫改不动");

        assertDeniedByGuard(call(denied, json(post(ITEMS), body)), "create", "配了禁止新建的人新建学分项");
        assertDeniedByGuard(call(denied, json(put(ITEMS + "/" + target), body)), "edit", "配了禁止编辑的人编辑学分项");
        assertDeniedByGuard(call(denied, delete(ITEMS + "/" + target)), "delete", "配了禁止删除的人删除学分项");

        assertEquals(before, count("SELECT COUNT(*) FROM " + TABLE), "被守卫拦下的那次新建没有执行");
        assertEquals(1L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE id = ? AND deleted = 0 AND product <> ?", target, body.getProduct()),
                "被守卫拦下的那次编辑、删除都没有执行");
    }

    // ==================== 夹具与取数 ====================

    /** 一段每个字段都填了的请求体 */
    private BizScoreItem request(String mark) {
        BizScoreItem item = new BizScoreItem();
        item.setCategory("IT夹具-" + fx.tag() + "-分类-" + mark);
        item.setProduct("IT夹具-" + fx.tag() + "-产品-" + mark);
        item.setScoreMin(1);
        item.setScoreMax(9);
        item.setSortOrder(7);
        return item;
    }

    /** 经接口建一个学分项（断言成功），登记收尾时删。返回它的编号 */
    private long create(long userId, String mark) throws Exception {
        return create(userId, request(mark));
    }

    private long create(long userId, BizScoreItem body) throws Exception {
        JsonNode data = assertOk(call(userId, json(post(ITEMS), body)), "建一个学分项").path("data");
        long id = data.path("id").asLong();
        fx.cleanupLater(TABLE, id);
        return id;
    }

    /** 经「批量保存」给这个人自己在这个周期上给某个学分项打 5 分（重复调是覆盖、不新增行）。建出来的明细和名单行登记给收尾 */
    private void score(long userId, long itemId) throws Exception {
        java.util.Map<String, Object> body = java.util.Map.of("period", PERIOD,
                "entries", List.of(java.util.Map.of("itemId", itemId, "userId", userId, "score", 5)), "participantIds", List.of(userId));
        assertOk(call(userId, json(post(BATCH), body)), "批量保存");
        for (Long id : appJdbc.queryForList("SELECT id FROM biz_score_entry WHERE period = ?", Long.class, PERIOD)) {
            fx.cleanupLater("biz_score_entry", id);
        }
        for (Long id : appJdbc.queryForList("SELECT id FROM biz_score_participant WHERE period = ?", Long.class, PERIOD)) {
            fx.cleanupLater("biz_score_participant", id);
        }
    }

    /** 一个肯定不存在的学分项编号 */
    private long missingId() {
        return appJdbc.queryForObject("SELECT COALESCE(MAX(id), 0) + 100000 FROM " + TABLE, Long.class);
    }

    private ScoreService service() {
        return applicationContext.getBean(ScoreService.class);
    }
}
