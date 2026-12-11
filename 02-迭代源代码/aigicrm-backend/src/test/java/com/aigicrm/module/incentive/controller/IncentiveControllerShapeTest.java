package com.aigicrm.module.incentive.controller;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.ControllerHttpSupport;
import com.aigicrm.architecture.dto.ControllerJsonPins;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.module.incentive.entity.BizIncentiveCategory;
import com.aigicrm.module.incentive.entity.BizIncentiveRecord;
import com.aigicrm.module.incentive.service.IncentiveCustomerRecordQuery;
import com.aigicrm.module.incentive.service.IncentiveService;
import com.aigicrm.security.SecurityUser;
import com.aigicrm.security.SecurityUtils;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 激励控制器十八个接口对外的行为（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批，清控制器之前先钉）。
 * 搬之前，类别树和记录列表把实体原样发出去，类别 / 记录的新建编辑直接拿实体当请求体，控制器还为了判归属去读一条记录实体；
 * 搬之后，请求体读成 Request、经门面转成实体，出参经门面转成 Response，归属判定读的是转过的 Response。这个文件在两种情况下都原样跑、一个字不改。
 *
 * <p>这个控制器高风险的地方是编辑 / 移除文件 / 删除三条写接口的归属判定（管理员 ∨ 授权 ∨ 记录本人），每一条分支都单独钉；
 * 记录实体上还有几对「不带字段的取值 / 设值方法」（fileIds 这类），请求体和发出去的 JSON 里都有它们，也钉。</p>
 *
 * <p>「当前是谁、是不是管理员」取自 {@link SecurityUtils}，「有没有授权」问的是服务，这里都用替身给定。
 * 完整环境里的那一层另见 {@code IncentiveControllerFullEnvIT}。</p>
 */
class IncentiveControllerShapeTest {

    private static final String BASE = "/api/incentive";
    private static final String RECORDS = BASE + "/records";
    private static final long ME = 5L;
    private static final String REFUSE_EDIT = "无权编辑他人记录";
    private static final String REFUSE_DELETE = "无权删除他人记录";

    private final IncentiveService incentiveService = mock(IncentiveService.class);
    private final MockMvc mockMvc = ControllerHttpSupport.mockMvc(IncentiveController.class, Map.of(IncentiveService.class, incentiveService));

    // ==================== 读：类别、记录 ====================

    @Test
    void getCategoryTree_isSentExactlyAsTheServiceGivesIt() {
        BizIncentiveCategory parent = category(1L);
        parent.setChildren(List.of(category(2L)));

        when(incentiveService.getCategoryTree()).thenReturn(List.of(parent));

        ControllerJsonPins.assertDataIs(List.of(parent), mockMvc, get(BASE + "/categories"), "类别树应是服务给的那一份");
    }

    @Test
    void getRecords_withoutParameters_passesNulls_andSendsBackExactlyWhatTheServiceGives() {
        List<BizIncentiveRecord> records = List.of(aRecord(7L, 5L), aRecord(8L, 6L));
        when(incentiveService.getRecords(null, null, null, null)).thenReturn(records);

        ControllerJsonPins.assertDataIs(records, mockMvc, get(RECORDS), "不带参数时应是服务给的那一份");
    }

    @Test
    void getRecords_passesTheFourParametersThrough_andSendsBackExactlyWhatTheServiceGives() {
        List<BizIncentiveRecord> records = List.of(aRecord(7L, 5L));
        when(incentiveService.getRecords(2L, "2026-12", 3L, 4L)).thenReturn(records);

        ControllerJsonPins.assertDataIs(records, mockMvc, get(RECORDS).param("userId", "2").param("period", "2026-12")
                .param("parentCategoryId", "3").param("customerId", "4"), "激励记录应是服务给的那一份");
    }

    @Test
    void theRecordsSentOut_carryTheFileIdListsTheEntityComputes() {
        // 实体上有几对不带字段的取值方法（fileIds、filePreIds …），发出去的 JSON 里也有它们：搬之后要原样还在
        BizIncentiveRecord withFiles = aRecord(7L, 5L);
        withFiles.setFilePreIds(List.of(3L, 4L));
        withFiles.setFileIds(List.of(9L));
        when(incentiveService.getRecords(null, null, null, null)).thenReturn(List.of(withFiles));

        JsonNode data = ControllerHttpSupport.data(mockMvc, get(RECORDS));

        assertEquals(AppJson.tree(List.of(withFiles)), data, "带文件编号列表的记录应原样发出去");
        assertEquals(AppJson.mapper().readValue("[3,4]", JsonNode.class), data.get(0).get("filePreIds"), "filePreIds 应按实体上的取值方法发出去");
    }

    @Test
    void getScoreByCustomer_passesTheCustomerIdThrough() {
        when(incentiveService.getScoreByCustomerId(9L)).thenReturn(12);

        ControllerJsonPins.assertDataIs(12, mockMvc, get(BASE + "/score/customer/9"), "这个客户的激励分应是服务给的那个数");
    }

    @Test
    void scoreboard_andRanking_passThePeriodThrough_rankingIsTheDepartmentOneOnlyWhenAsked() {
        List<Map<String, Object>> personal = List.of(Map.of("rank", 1, "total", 9));
        List<Map<String, Object>> department = List.of(Map.of("rank", 1, "total", 40));
        when(incentiveService.scoreboard("2026-12")).thenReturn(personal);
        when(incentiveService.deptRanking("2026-12")).thenReturn(department);

        ControllerJsonPins.assertDataIs(personal, mockMvc, get(BASE + "/scoreboard").param("period", "2026-12"), "排行榜应是服务给的那一份");
        ControllerJsonPins.assertDataIs(personal, mockMvc, get(BASE + "/ranking").param("period", "2026-12"), "不带 type 时是个人排行");
        ControllerJsonPins.assertDataIs(department, mockMvc, get(BASE + "/ranking").param("type", "dept").param("period", "2026-12"),
                "type=dept 时是部门排行");
    }

    @Test
    void customerRecords_passesTheTwelveFiltersAndTheFlagToTheService() {
        List<Map<String, Object>> rows = List.of(Map.of("customerId", 1, "rows", 2));
        IncentiveCustomerRecordQuery query = new IncentiveCustomerRecordQuery("化工", 3L, "甲公司", "乙", "2026-01-01", "2026-01-31",
                "2026-01", "1,2", "A", "丙", "丁", 9L);
        when(incentiveService.getCustomerRecords(query, true)).thenReturn(rows);

        ControllerJsonPins.assertDataIs(rows, mockMvc, get(BASE + "/customer-records").param("industry", "化工").param("mainCategoryId", "3")
                .param("customerName", "甲公司").param("salesperson", "乙").param("startDate", "2026-01-01").param("endDate", "2026-01-31")
                .param("period", "2026-01").param("orgIds", "1,2").param("devType", "A").param("product", "丙").param("keyword", "丁")
                .param("recordId", "9").param("withFilePerms", "true"), "按客户分组的记录应是服务给的那一份");
    }

    @Test
    void customerRecords_withoutTheFlag_handsTheServiceFalse() {
        IncentiveCustomerRecordQuery query = new IncentiveCustomerRecordQuery(null, null, null, null, null, null, null, null, null,
                null, "丁", null);
        when(incentiveService.getCustomerRecords(query, false)).thenReturn(List.of());

        ControllerJsonPins.assertDataIs(List.of(), mockMvc, get(BASE + "/customer-records").param("keyword", "丁"), "没带标记时按 false 问服务");

        verify(incentiveService).getCustomerRecords(query, false);
    }

    @Test
    void markRead_passesTheIdThrough() {
        ControllerJsonPins.assertEmptySuccess(ControllerHttpSupport.perform(mockMvc, post(RECORDS + "/7/read")), "标记已读成功、不带数据");

        verify(incentiveService).markRead(7L);
    }

    @Test
    void readStats_readRanking_categoryStats_andUserList_areSentExactlyAsTheServiceGivesThem() {
        List<Map<String, Object>> stats = List.of(Map.of("userId", 1, "read", 2));
        Map<String, Object> ranking = Map.of("month", "2026-12", "rows", 3);
        Map<String, Object> categories = Map.of("total", 9);
        List<Map<String, Object>> users = List.of(Map.of("id", 1, "name", "甲"));
        when(incentiveService.readStats("2026-12")).thenReturn(stats);
        when(incentiveService.readRanking("2026-12")).thenReturn(ranking);
        when(incentiveService.categoryStats("2026-12")).thenReturn(categories);
        when(incentiveService.getUserList()).thenReturn(users);

        ControllerJsonPins.assertDataIs(stats, mockMvc, get(BASE + "/read-stats").param("period", "2026-12"), "阅读统计应是服务给的那一份");
        ControllerJsonPins.assertDataIs(ranking, mockMvc, get(BASE + "/read-ranking").param("period", "2026-12"), "阅读排行应是服务给的那一份");
        ControllerJsonPins.assertDataIs(categories, mockMvc, get(BASE + "/category-stats").param("period", "2026-12"), "类别统计应是服务给的那一份");
        ControllerJsonPins.assertDataIs(users, mockMvc, get(BASE + "/users"), "人员列表应是服务给的那一份");
    }

    // ==================== 写：类别 ====================

    @Test
    void createCategory_handsTheServiceTheBodyReadStraightIntoTheEntity() {
        String body = AppJson.text(category(99L));

        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, post(BASE + "/categories"), body), "新建类别成功、不带数据");

        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, BizIncentiveCategory.class),
                ControllerJsonPins.received(BizIncentiveCategory.class, captor -> verify(incentiveService).createCategory(captor.capture())),
                "服务应收到和请求体一样的实体");
    }

    @Test
    void createCategory_withABlankName_isRejectedBeforeReachingTheService() {
        for (String body : List.of("{\"categoryName\":\"  \"}", "{}")) {
            ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, post(BASE + "/categories"), body), "类别名称不能为空");
        }

        verifyNoInteractions(incentiveService);
    }

    @Test
    void updateCategory_takesTheIdFromThePath_andEverythingElseFromTheBody() {
        String body = AppJson.text(category(99L));
        BizIncentiveCategory expected = ControllerJsonPins.read(body, BizIncentiveCategory.class);
        expected.setId(42L);

        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, put(BASE + "/categories/42"), body), "编辑类别成功、不带数据");

        ControllerJsonPins.assertSameJson(expected,
                ControllerJsonPins.received(BizIncentiveCategory.class, captor -> verify(incentiveService).updateCategory(captor.capture())),
                "编号取路径上的，其余取请求体的");
    }

    @Test
    void deleteCategory_passesTheIdThrough() {
        ControllerJsonPins.assertEmptySuccess(ControllerHttpSupport.perform(mockMvc, delete(BASE + "/categories/42")), "删除类别成功、不带数据");

        verify(incentiveService).deleteCategory(42L);
    }

    // ==================== 写：记录 ====================

    @Test
    void addRecord_handsTheServiceTheBodyReadStraightIntoTheEntity_includingTheFileIdLists() {
        // filePreIds 是实体上一对不带字段的设值 / 取值方法：请求体里给了，服务收到的实体上就有（存成编号串）
        String body = "{\"remark\":\"甲\",\"filePreIds\":[3,4]}";

        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, post(RECORDS), body), "上传记录成功、不带数据");

        BizIncentiveRecord sent = ControllerJsonPins.received(BizIncentiveRecord.class, captor -> verify(incentiveService).addRecord(captor.capture()));
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, BizIncentiveRecord.class), sent, "服务应收到和请求体一样的实体");
        assertEquals("[3,4]", sent.getFilePreId(), "编号列表应存成实体原来的那种编号串");
    }

    @Test
    void updateRecord_byTheOwner_passesTheIdAndTheBodyToTheService() {
        String body = AppJson.text(aRecord(99L, ME));
        BizIncentiveRecord expected = ControllerJsonPins.read(body, BizIncentiveRecord.class);
        when(incentiveService.getRecordById(7L)).thenReturn(aRecord(7L, ME));

        runAs(ME, false, false, false, () -> ControllerJsonPins.assertEmptySuccess(
                ControllerJsonPins.sendJson(mockMvc, put(RECORDS + "/7"), body), "本人编辑自己的记录"));

        ControllerJsonPins.assertSameJson(expected, receivedUpdated(), "编号取路径上的，其余取请求体的");
    }

    @Test
    void updateRecord_byAnAdmin_doesNotNeedToOwnTheRecord_andDoesNotReadIt() {
        when(incentiveService.getRecordById(7L)).thenReturn(aRecord(7L, 9L));

        runAs(ME, true, false, false, () -> ControllerJsonPins.sendJson(mockMvc, put(RECORDS + "/7"), AppJson.text(aRecord(99L, ME))));

        verify(incentiveService).updateRecord(eq(7L), any(BizIncentiveRecord.class));
        verify(incentiveService, never()).getRecordById(anyLong());
    }

    @Test
    void updateRecord_bySomeoneWithTheEditGrant_doesNotNeedToOwnTheRecord() {
        when(incentiveService.getRecordById(7L)).thenReturn(aRecord(7L, 9L));

        runAs(ME, false, true, false, () -> ControllerJsonPins.sendJson(mockMvc, put(RECORDS + "/7"), AppJson.text(aRecord(99L, ME))));

        verify(incentiveService).updateRecord(eq(7L), any(BizIncentiveRecord.class));
    }

    @Test
    void updateRecord_ofSomeoneElsesRecord_isRefused() {
        when(incentiveService.getRecordById(7L)).thenReturn(aRecord(7L, 9L));

        MvcResult result = as(ME, false, false, false, () -> ControllerJsonPins.sendJson(mockMvc, put(RECORDS + "/7"), "{}"));

        ControllerJsonPins.assertRefused(result, 403, REFUSE_EDIT);
        verify(incentiveService, never()).updateRecord(anyLong(), any());
    }

    @Test
    void updateRecord_ofAMissingRecord_isRefused() {
        when(incentiveService.getRecordById(7L)).thenReturn(null);

        MvcResult result = as(ME, false, false, false, () -> ControllerJsonPins.sendJson(mockMvc, put(RECORDS + "/7"), "{}"));

        ControllerJsonPins.assertRefused(result, 403, REFUSE_EDIT);
        verify(incentiveService, never()).updateRecord(anyLong(), any());
    }

    @Test
    void removeFile_byTheOwner_passesTheSlotAndTheFileIdToTheService() {
        when(incentiveService.getRecordById(7L)).thenReturn(aRecord(7L, ME));

        runAs(ME, false, false, false, () -> ControllerJsonPins.assertEmptySuccess(
                ControllerJsonPins.sendJson(mockMvc, post(RECORDS + "/7/remove-file"), "{\"slot\":\"pre\",\"fileId\":3}"), "移除文件成功、不带数据"));

        verify(incentiveService).removeFile(7L, "pre", 3L);
    }

    @Test
    void removeFile_ofSomeoneElsesRecord_isRefused() {
        when(incentiveService.getRecordById(7L)).thenReturn(aRecord(7L, 9L));

        MvcResult result = as(ME, false, false, false,
                () -> ControllerJsonPins.sendJson(mockMvc, post(RECORDS + "/7/remove-file"), "{\"slot\":\"pre\",\"fileId\":3}"));

        ControllerJsonPins.assertRefused(result, 403, REFUSE_EDIT);
        verify(incentiveService, never()).removeFile(anyLong(), any(), any());
    }

    @Test
    void deleteRecord_byTheOwner_passesTheIdThrough() {
        when(incentiveService.getRecordById(7L)).thenReturn(aRecord(7L, ME));

        runAs(ME, false, false, false, () -> ControllerJsonPins.assertEmptySuccess(
                ControllerHttpSupport.perform(mockMvc, delete(RECORDS + "/7")), "本人删除自己的记录"));

        verify(incentiveService).deleteRecord(7L);
    }

    @Test
    void deleteRecord_byAnAdmin_orBySomeoneWithTheDeleteGrant_doesNotNeedToOwnTheRecord() {
        when(incentiveService.getRecordById(7L)).thenReturn(aRecord(7L, 9L));

        runAs(ME, true, false, false, () -> ControllerHttpSupport.perform(mockMvc, delete(RECORDS + "/7")));
        runAs(ME, false, false, true, () -> ControllerHttpSupport.perform(mockMvc, delete(RECORDS + "/7")));

        verify(incentiveService, times(2)).deleteRecord(7L);
        verify(incentiveService, never()).getRecordById(anyLong());
    }

    @Test
    void deleteRecord_ofSomeoneElsesRecord_isRefused() {
        when(incentiveService.getRecordById(7L)).thenReturn(aRecord(7L, 9L));

        MvcResult result = as(ME, false, false, false, () -> ControllerHttpSupport.perform(mockMvc, delete(RECORDS + "/7")));

        ControllerJsonPins.assertRefused(result, 403, REFUSE_DELETE);
        verify(incentiveService, never()).deleteRecord(anyLong());
    }

    // ==================== 辅助 ====================

    private static BizIncentiveCategory category(long id) {
        BizIncentiveCategory category = SampleValues.fill(BizIncentiveCategory.class);
        category.setId(id);
        category.setChildren(null);
        return category;
    }

    private static BizIncentiveRecord aRecord(long id, long ownerId) {
        BizIncentiveRecord item = SampleValues.fill(BizIncentiveRecord.class);
        item.setId(id);
        item.setUserId(ownerId);
        return item;
    }

    private BizIncentiveRecord receivedUpdated() {
        return ControllerJsonPins.received(BizIncentiveRecord.class,
                captor -> verify(incentiveService).updateRecord(eq(7L), captor.capture()));
    }

    /** 以给定的身份跑一段、拿回一个结果：当前是 userId 这个人，是不是管理员、有没有编辑 / 删除授权都由参数定 */
    private <T> T as(long userId, boolean admin, boolean editGrant, boolean deleteGrant, Supplier<T> action) {
        SecurityUser user = new SecurityUser();
        user.setUserId(userId);
        when(incentiveService.canEdit()).thenReturn(editGrant);
        when(incentiveService.canDelete()).thenReturn(deleteGrant);
        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::getCurrentUser).thenReturn(user);
            security.when(SecurityUtils::isAdmin).thenReturn(admin);
            return action.get();
        }
    }

    /** 同上，不返回东西的写法 */
    private void runAs(long userId, boolean admin, boolean editGrant, boolean deleteGrant, Runnable action) {
        as(userId, admin, editGrant, deleteGrant, () -> {
            action.run();
            return null;
        });
    }
}
