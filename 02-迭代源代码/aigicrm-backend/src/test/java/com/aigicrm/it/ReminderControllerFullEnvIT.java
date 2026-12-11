package com.aigicrm.it;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.aigicrm.module.reminder.controller.ReminderController;
import com.aigicrm.module.reminder.entity.BizReminder;
import com.aigicrm.module.reminder.service.ReminderService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 完整环境的钉】提醒控制器在真应用上端到端打一遍（2026-12-11）。
 * 底座和几类断言的说明见 {@link AbstractControllerFullEnvIT}。
 *
 * <p>七个接口：提醒列表、到期提醒列表（两个带条件的分页）、详情、待处理数、生成今日到期提醒、处理、删除。
 * 钉的是登记；四个读接口 = 以同一个人的身份直接问服务得到的；列表按数据范围收窄（只看自己的人只看得到自己负责的），
 * 行上带着客户名、负责人姓名；
 * 生成：给快到期的客户建一条待处理的到期提醒，已有待处理的、或者当天处理过的就不再建；
 * 处理：状态改成已处理、记下处理时间，重复处理不改时间；别人负责的处理、删除、读详情 → 403；
 * 删除：软删（删的人、原因、时间都记下），进回收站台账，删掉的详情回「提醒不存在」、列表里也没有；
 * 不存在的提醒：详情 → 400「提醒不存在」，处理、删除照样成功、什么都不做（既有行为）；
 * 没有权限码 → 七个接口都 403；生成要另一个权限码；配了守卫规则 → 删除、处理、生成都被拦（处理、生成靠方法上的
 * {@code @ActionGuard}，ACTION-GUARD-COVERAGE-DELTA-20261212）；字段规则把负责人姓名那一栏去掉。</p>
 *
 * <p>夹具：提醒没有「新建」接口，都是夹具直接插的（收尾时删）；经接口生成出来的提醒、写进回收站的台账，收尾时也删。
 * 「生成」只会由只看自己的夹具账号来调——它的可见范围里只有夹具客户，不会碰到库里别人的数据。</p>
 */
class ReminderControllerFullEnvIT extends AbstractControllerFullEnvIT {

    private static final String BASE = "/api/reminder";
    private static final String LIST = BASE + "/list";
    private static final String EXPIRING = BASE + "/expiring-list";
    private static final String VIEW = "reminder:view";
    private static final String ENSURE = "reminder:ensure";
    private static final String TABLE = "biz_reminder";
    private static final String RECYCLE_BIN = "biz_recycle_bin";
    /** 动作守卫认的实体名：控制器类名去掉 Controller、首字母小写 */
    private static final String GUARD_ENTITY = "reminder";
    /** 被隐藏的字段 */
    private static final String HIDDEN = "ownerName";
    /** 库里不会有的一条提醒 */
    private static final long UNKNOWN = 999_999_999L;

    private long owner;
    private long other;
    private long outsider;
    private long admin;
    private long denied;
    private long ruleBound;
    private long ownerCustomer;
    private long otherCustomer;
    private long deniedCustomer;
    private long ruleBoundCustomer;
    /** 经接口生成出来、已经登记收尾时删的提醒 */
    private final Set<Long> remembered = new HashSet<>();
    /** 已经登记收尾时删的回收站台账 */
    private final Set<Long> binRemembered = new HashSet<>();
    private int seq;

    @BeforeAll
    void seed() {
        owner = userWith("提醒-负责人", VIEW, ENSURE);
        other = userWith("提醒-别人", VIEW);
        outsider = userWith("提醒-无权限");
        admin = adminIn(company, "提醒-管理员", VIEW);
        denied = userWith("提醒-守卫", VIEW, ENSURE);
        // 删除按方法名前缀就能认出来；处理、生成靠方法上的 @ActionGuard（ACTION-GUARD-COVERAGE-DELTA-20261212）
        denyActions(denied, "提醒-守卫", GUARD_ENTITY, "delete", "edit", "create");
        ruleBound = userWith("提醒-隐藏负责人", VIEW);
        bindRule(ruleBound, "提醒-隐藏负责人", "field_visible", "customer", "{\"hidden\":[\"" + HIDDEN + "\"]}");
        ownerCustomer = fx.customer("负责人的", owner, company, null, null);
        otherCustomer = fx.customer("别人的", other, company, null, null);
        deniedCustomer = fx.customer("守卫的", denied, company, null, null);
        ruleBoundCustomer = fx.customer("隐藏字段那个人的", ruleBound, company, null, null);
    }

    /** 接口生成出来的提醒、写进回收站的台账不是夹具插的：哪条用例半路断了，也别把它们留在库里（先于基类收尾执行） */
    @AfterAll
    void cleanWhatTheApiMade() {
        rememberGenerated(owner);
        rememberGenerated(denied);
        for (long row : appJdbc.queryForList("SELECT id FROM " + RECYCLE_BIN + " WHERE biz_type = 'reminder' AND deleted_by IN (?, ?)",
                Long.class, owner, denied)) {
            if (binRemembered.add(row)) {
                fx.cleanupLater(RECYCLE_BIN, row);
            }
        }
    }

    // ==================== 登记 ====================

    @Test
    void registeredEndpoints_areExactlyTheRecordedOnes() {
        assertEndpoints(ReminderController.class,
                "DELETE /api/reminder/{id}=delete",
                "GET /api/reminder/{id}=detail",
                "GET /api/reminder/expiring-list=expiringList",
                "GET /api/reminder/list=page",
                "GET /api/reminder/pending-count=pendingCount",
                "POST /api/reminder/ensure-expiring=ensureExpiring",
                "POST /api/reminder/{id}/process=process");
    }

    // ==================== 读 ====================

    @Test
    void theList_equalsWhatTheServiceGivesTheSameUser_isNarrowedToWhatTheCallerMaySee_andCarriesTheNames() throws Exception {
        long own = reminder(ownerCustomer, owner);
        long elsewhere = reminder(otherCustomer, other);

        Reply reply = call(owner, get(LIST));

        assertDataEqualsService(owner, reply, () -> wholeFirstPage(), "负责人调提醒列表");
        JsonNode ownRows = records(assertOk(reply, "提醒列表"));
        assertTrue(ids(ownRows).contains(own), "自己负责的提醒应在");
        assertFalse(ids(ownRows).contains(elsewhere), "别人负责的提醒不在（既有行为：按数据范围过滤）");
        JsonNode row = rowWhere(ownRows, "id", own);
        assertEquals(customerNameOf(ownerCustomer), row.path("customerName").asString(), "行上带着客户名");
        assertEquals(realNameOf(owner), row.path(HIDDEN).asString(), "行上带着负责人姓名");
        assertTrue(row.path("officeName").isNull() || row.path("officeName").isMissingNode(), "提醒没挂部门时这一栏是空的");

        Reply allOfTheOwner = call(admin, get(LIST).param("ownerId", String.valueOf(owner)));
        assertDataEqualsService(admin, allOfTheOwner, () -> page(1, 15, null, null, null, owner, null, null), "管理员按负责人调提醒列表");
        assertTrue(ids(records(assertOk(allOfTheOwner, "管理员调提醒列表"))).contains(own), "管理员看得到");
    }

    @Test
    void theList_withFilters_equalsWhatTheServiceGivesWithTheSameOnes() throws Exception {
        long pending = reminder(ownerCustomer, owner);
        long done = reminder(ownerCustomer, owner);
        assertOk(call(owner, post(BASE + "/" + done + "/process")), "先处理掉一条");

        Reply byStatus = call(owner, get(LIST).param("status", "processed"));
        assertDataEqualsService(owner, byStatus, () -> page(1, 15, null, null, null, null, "processed", null), "只看已处理的");
        List<Long> processed = ids(records(assertOk(byStatus, "只看已处理的")));
        assertTrue(processed.contains(done), "处理掉的那条在");
        assertFalse(processed.contains(pending), "没处理的那条不在");

        Reply byKeyword = call(owner, get(LIST).param("keyword", fx.tag()).param("current", "1").param("size", "2"));
        assertDataEqualsService(owner, byKeyword, () -> page(1, 2, null, fx.tag(), null, null, null, null), "按客户名搜、每页两条");
        assertTrue(ids(records(assertOk(byKeyword, "按客户名搜"))).contains(pending), "按客户名搜得到");
    }

    @Test
    void theExpiringList_equalsWhatTheServiceGivesTheSameUser() throws Exception {
        // 用这个用例自己的客户：别的用例会给「负责人的」那个客户生成今日提醒，这里要的是「还没生成」的样子
        long customer = fx.customer("到期列表的", owner, company, null, null);
        expiringIn(customer, 10);

        Reply reply = call(owner, get(EXPIRING));

        assertDataEqualsService(owner, reply, () -> service().expiringPage(1, 15, null, null, null, null), "负责人调到期提醒");
        JsonNode row = rowWhere(records(assertOk(reply, "到期提醒")), "customerId", customer);
        assertEquals(10, row.path("remainingDays").asInt(), "还有 10 天到期");
        assertEquals(customerNameOf(customer), row.path("customerName").asString(), "带着客户名");
        assertTrue(row.path("reminderId").isNull() || row.path("reminderId").isMissingNode(), "还没生成今日提醒时这一栏是空的");
    }

    @Test
    void detail_equalsWhatTheServiceGivesTheSameUser_refusesWhatTheCallerMayNotSee_andAnUnknownOne() throws Exception {
        long own = reminder(ownerCustomer, owner);

        assertDataEqualsService(owner, call(owner, get(BASE + "/" + own)), () -> service().detail(own), "负责人读提醒详情");
        assertBusinessError(call(other, get(BASE + "/" + own)), 403, 403, "PERM_DENIED", "无权查看该提醒", "别人读这条提醒");
        assertBusinessError(call(owner, get(BASE + "/" + UNKNOWN)), 400, 400, null, "提醒不存在", "读一条不存在的提醒");
    }

    @Test
    void pendingCount_equalsWhatTheServiceComputesForTheSameUser() throws Exception {
        expiringIn(ownerCustomer, 5);

        assertDataEqualsService(owner, call(owner, get(BASE + "/pending-count")), () -> service().pendingCount(), "负责人读待处理数");
        assertDataEqualsService(admin, call(admin, get(BASE + "/pending-count")), () -> service().pendingCount(), "管理员读待处理数");
    }

    @Test
    void aUserWithAHiddenFieldRule_getsTheListWithoutThatField() throws Exception {
        reminder(ruleBoundCustomer, ruleBound);

        assertFilteredLikeService(ruleBound, call(ruleBound, get(LIST)), HIDDEN, this::wholeFirstPage,
                "配了隐藏「负责人姓名」的人调提醒列表");
    }

    // ==================== 写 ====================

    @Test
    void ensureExpiring_materializesTodaysReminderOnce_andNotAgainOnceItIsProcessed() throws Exception {
        expiringIn(ownerCustomer, 5);
        long logs = logCount(owner);

        assertOk(call(owner, post(BASE + "/ensure-expiring")), "生成今日到期提醒");

        List<Long> made = generatedFor(ownerCustomer);
        assertEquals(1, made.size(), "给这个客户建了一条");
        assertEquals("pending", statusOf(made.get(0)), "是待处理的");
        assertEquals(logs + 1, logCount(owner), "生成进操作日志");
        assertLatestLog(owner, "系统", "创建", "", "生成今日到期提醒");

        assertOk(call(owner, post(BASE + "/ensure-expiring")), "再生成一次");
        assertEquals(List.of(made.get(0)), pendingExpiringOf(ownerCustomer), "已经有待处理的就不再建（幂等）");

        JsonNode row = rowWhere(records(assertOk(call(owner, get(EXPIRING)), "到期提醒")), "customerId", ownerCustomer);
        assertEquals(made.get(0).longValue(), row.path("reminderId").asLong(), "到期提醒列表指回这一条");
        assertFalse(row.path("todayFollowedUp").asBoolean(), "今天还没处理");

        assertOk(call(owner, post(BASE + "/" + made.get(0) + "/process")), "处理掉");
        assertOk(call(owner, post(BASE + "/ensure-expiring")), "处理之后再生成");
        assertEquals(List.of(), pendingExpiringOf(ownerCustomer), "当天处理过的不再建");
    }

    @Test
    void process_marksItProcessed_isIdempotent_andRefusesWhatTheCallerMayNotSee() throws Exception {
        long own = reminder(ownerCustomer, owner);
        long logs = logCount(owner);

        assertBusinessError(call(other, post(BASE + "/" + own + "/process")), 403, 403, "PERM_DENIED", "无权处理该提醒", "别人处理这条提醒");
        assertEquals("pending", statusOf(own), "被拒了，状态没动");

        assertOk(call(owner, post(BASE + "/" + own + "/process")), "处理自己负责的提醒");

        assertEquals("processed", statusOf(own), "状态改成已处理");
        LocalDateTime processedAt = processedAtOf(own);
        assertNotNull(processedAt, "记下处理时间");
        assertEquals(logs + 1, logCount(owner), "处理进操作日志");
        assertLatestLog(owner, "系统", "创建", "ID:" + own, "处理提醒（写接口是 POST，操作日志按 POST 记成「创建」）");

        assertOk(call(owner, post(BASE + "/" + own + "/process")), "重复处理");
        assertEquals(processedAt, processedAtOf(own), "重复处理不改处理时间");

        assertOk(call(owner, post(BASE + "/" + UNKNOWN + "/process")), "处理一条不存在的提醒：照样成功、什么都不做（既有行为）");
    }

    @Test
    void delete_softDeletesTheReminder_andRecordsItInTheRecycleBin() throws Exception {
        long own = reminder(ownerCustomer, owner);

        assertBusinessError(call(other, delete(BASE + "/" + own).param("reason", "手滑")), 403, 403, "PERM_DENIED", "无权删除该提醒",
                "别人删这条提醒");
        assertEquals(0, deletedOf(own), "被拒了，没删");

        long logs = logCount(owner);
        assertOk(call(owner, delete(BASE + "/" + own).param("reason", "  手滑  ")), "删自己负责的提醒");

        assertSoftDeletedBy(owner, own, "手滑");
        assertEquals(logs + 1, logCount(owner), "删除进操作日志");
        assertLatestLog(owner, "系统", "删除", "ID:" + own, "删除提醒");
        assertInRecycleBin(owner, own, "手滑");

        assertBusinessError(call(owner, get(BASE + "/" + own)), 400, 400, null, "提醒不存在", "读一条删掉的提醒");
        assertFalse(ids(records(assertOk(call(owner, get(LIST)), "删掉之后的提醒列表"))).contains(own), "列表里也没有了");

        long withoutReason = reminder(ownerCustomer, owner);
        assertOk(call(owner, delete(BASE + "/" + withoutReason)), "不带原因删");
        assertSoftDeletedBy(owner, withoutReason, "用户删除");
        assertInRecycleBin(owner, withoutReason, "用户删除");

        assertOk(call(owner, delete(BASE + "/" + UNKNOWN)), "删一条不存在的提醒：照样成功、什么都不做（既有行为）");
    }

    // ==================== 拒绝 ====================

    @Test
    void aUserWithoutThePermissionCode_isDeniedOnAllSeven_andGeneratingNeedsItsOwnCode() throws Exception {
        long own = reminder(ownerCustomer, owner);

        assertDeniedByPermission(call(outsider, get(LIST)), "没有权限码的人调提醒列表");
        assertDeniedByPermission(call(outsider, get(EXPIRING)), "没有权限码的人调到期提醒");
        assertDeniedByPermission(call(outsider, get(BASE + "/" + own)), "没有权限码的人读提醒详情");
        assertDeniedByPermission(call(outsider, get(BASE + "/pending-count")), "没有权限码的人读待处理数");
        assertDeniedByPermission(call(outsider, post(BASE + "/ensure-expiring")), "没有权限码的人生成今日到期提醒");
        assertDeniedByPermission(call(outsider, post(BASE + "/" + own + "/process")), "没有权限码的人处理提醒");
        assertDeniedByPermission(call(outsider, delete(BASE + "/" + own)), "没有权限码的人删除提醒");
        assertEquals("pending", statusOf(own), "提醒没被动过");

        assertOk(call(other, get(BASE + "/pending-count")), "只有查看权限码的人读待处理数");
        assertDeniedByPermission(call(other, post(BASE + "/ensure-expiring")), "只有查看权限码的人生成今日到期提醒");
    }

    @Test
    void aUserWithADenyRule_isStoppedByTheActionGuardOnDeleteProcessAndGenerating() throws Exception {
        long own = reminder(deniedCustomer, denied);
        expiringIn(deniedCustomer, 5);

        assertDeniedByGuard(call(denied, delete(BASE + "/" + own)), "delete", "配了禁止删除的人删提醒");
        assertEquals(0, deletedOf(own), "被守卫拦下的那次删除没有执行");

        // 【ACTION-GUARD-COVERAGE-DELTA-20261212】处理（process…）、生成（ensureExpiring…）的方法名不在守卫认的前缀里，
        // 12-11 钉的还是「配了规则也照样能处理」；现在方法上标了 @ActionGuard（处理算编辑、生成算新建）
        assertDeniedByGuard(call(denied, post(BASE + "/" + own + "/process")), "edit", "配了禁止编辑的人处理提醒");
        assertEquals("pending", statusOf(own), "被守卫拦下的那次处理没有执行");
        assertDeniedByGuard(call(denied, post(BASE + "/ensure-expiring")), "create", "配了禁止新建的人生成到期提醒");
        assertEquals(List.of(), generatedFor(deniedCustomer), "被守卫拦下的那次生成没有建出提醒（这个客户 5 天后到期，放行的话会建一条）");
    }

    // ==================== 夹具与取数 ====================

    /** 夹具直接插一条待处理的提醒（创建时间每个错开，列表按它排）。返回它的编号 */
    private long reminder(long customerId, long ownerId) {
        seq = seq + 1;
        return fx.reminder(customerId, ownerId, LocalDateTime.of(2026, 1, 1, 0, 0).plusMinutes(seq));
    }

    /** 让这个夹具客户在 days 天之后到期（夹具插的客户没有到期日） */
    private void expiringIn(long customerId, int days) {
        appJdbc.update("UPDATE biz_customer SET expire_date = ? WHERE id = ?", LocalDate.now().plusDays(days), customerId);
    }

    /** 这个客户名下接口生成出来的到期提醒（按建的先后） */
    private List<Long> generatedFor(long customerId) {
        return appJdbc.queryForList("SELECT id FROM " + TABLE + " WHERE customer_id = ? AND reminder_type = 'expiring' ORDER BY id",
                Long.class, customerId);
    }

    /** 把接口替这个负责人生成出来的提醒登记收尾时删：他名下每个客户的都算——「生成」按负责人的可见范围走，
     *  别的用例给他名下放过快到期的客户时，这里也会替那些客户建 */
    private void rememberGenerated(long ownerId) {
        for (long id : appJdbc.queryForList("SELECT r.id FROM " + TABLE + " r JOIN biz_customer c ON c.id = r.customer_id "
                + "WHERE c.owner_id = ? AND r.reminder_type = 'expiring'", Long.class, ownerId)) {
            if (remembered.add(id)) {
                fx.cleanupLater(TABLE, id);
            }
        }
    }

    private List<Long> pendingExpiringOf(long customerId) {
        return appJdbc.queryForList("SELECT id FROM " + TABLE
                + " WHERE customer_id = ? AND reminder_type = 'expiring' AND status = 'pending' ORDER BY id", Long.class, customerId);
    }

    private String statusOf(long id) {
        return appJdbc.queryForObject("SELECT status FROM " + TABLE + " WHERE id = ?", String.class, id);
    }

    private int deletedOf(long id) {
        return appJdbc.queryForObject("SELECT deleted FROM " + TABLE + " WHERE id = ?", Integer.class, id);
    }
    private LocalDateTime processedAtOf(long id) {
        return appJdbc.queryForObject("SELECT processed_at FROM " + TABLE + " WHERE id = ?", LocalDateTime.class, id);
    }

    /** 这条提醒被这个人软删了，原因记成 reason（两头的空白去掉） */
    private void assertSoftDeletedBy(long userId, long id, String reason) {
        Map<String, Object> row = appJdbc.queryForMap(
                "SELECT deleted, deleted_by, deleted_reason, deleted_at FROM " + TABLE + " WHERE id = ?", id);
        assertEquals(1, ((Number) row.get("deleted")).intValue(), "删除是软删：deleted 应为 1");
        assertEquals(userId, ((Number) row.get("deleted_by")).longValue(), "记下是谁删的");
        assertEquals(reason, row.get("deleted_reason"), "记下原因");
        assertNotNull(row.get("deleted_at"), "记下删除时间");
        assertEquals("pending", statusOf(id), "软删不改原状态（可恢复）");
    }

    /** 回收站台账里有这条。台账是接口写出来的，登记收尾时删 */
    private void assertInRecycleBin(long userId, long id, String reason) {
        Map<String, Object> row = appJdbc.queryForMap("SELECT id, deleted_by, reason, status FROM " + RECYCLE_BIN
                + " WHERE biz_type = 'reminder' AND biz_id = ?", id);
        if (binRemembered.add(((Number) row.get("id")).longValue())) {
            fx.cleanupLater(RECYCLE_BIN, ((Number) row.get("id")).longValue());
        }
        assertEquals(userId, ((Number) row.get("deleted_by")).longValue(), "回收站台账里记的是谁删的");
        assertEquals(reason, row.get("reason"), "回收站台账里的原因");
        assertEquals("deleted", row.get("status"), "回收站台账里的状态");
    }

    private IPage<BizReminder> page(int current, int size, String type, String keyword,
                                    Long officeId, Long ownerId, String status, Long deptId) {
        return service().page(current, size, type, keyword, officeId, ownerId, status, deptId);
    }

    /** 不带任何条件时接口实际去问服务的那一次（页码 1、每页 15） */
    private IPage<BizReminder> wholeFirstPage() {
        return page(1, 15, null, null, null, null, null, null);
    }

    /** 一页数据里的记录（分页对象的 records） */
    private static JsonNode records(JsonNode body) {
        return body.path("data").path("records");
    }

    /** 记录里 field 这一栏等于 value 的那一条（没有的话是空节点） */
    private static JsonNode rowWhere(JsonNode records, String field, long value) {
        for (JsonNode row : records) {
            if (row.path(field).asLong() == value) {
                return row;
            }
        }
        return tools.jackson.databind.node.MissingNode.getInstance();
    }

    private String customerNameOf(long customerId) {
        return appJdbc.queryForObject("SELECT customer_name FROM biz_customer WHERE id = ?", String.class, customerId);
    }

    private String realNameOf(long userId) {
        return appJdbc.queryForObject("SELECT real_name FROM sys_user WHERE id = ?", String.class, userId);
    }

    private ReminderService service() {
        return applicationContext.getBean(ReminderService.class);
    }
}
