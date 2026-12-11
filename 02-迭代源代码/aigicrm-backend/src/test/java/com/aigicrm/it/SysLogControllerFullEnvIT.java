package com.aigicrm.it;

import com.aigicrm.module.system.controller.SysLogController;
import com.aigicrm.module.system.service.SysLogService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 完整环境的钉】操作日志控制器在真应用上端到端打一遍（2026-12-11）。
 * 底座和四类断言的说明见 {@link AbstractControllerFullEnvIT}。
 *
 * <p>操作日志控制器是两个带查询条件的读接口，钉的是：登记没变；发出去的分页、统计 = 以同一个人的身份直接问服务得到的；
 * 每个查询参数都按名字绑上了（少绑一个、名字改了，结果就和带着这个条件问服务不一样）；没有权限码的人 403；
 * 参数类型不对是 400；配了字段规则的人照样拿得到、被隐藏的字段连分页里的记录都不剩。</p>
 *
 * <p>夹具：两个「只看自己」的账号，各自名下用 SQL 放了几行操作日志（操作日志只增，放的是夹具账号自己的行）。
 * 看日志的人名下三行，另一人名下一行、时间最新——它不该出现在看日志的人的结果里。</p>
 */
class SysLogControllerFullEnvIT extends AbstractControllerFullEnvIT {

    private static final String VIEW = "system:log:view";
    private static final String PAGE = "/api/system/logs";
    private static final String COUNTS = "/api/system/logs/counts";
    /** 被隐藏的字段：每行日志都记了 IP */
    private static final String HIDDEN = "ip";

    private long viewer;
    private long colleague;
    private long outsider;
    private long ruleBound;
    /** 看日志的人名下的三行，按时间先后 */
    private List<Long> ownRows;

    @BeforeAll
    void seed() {
        viewer = userWith("日志查看", VIEW);
        colleague = userWith("日志同事", VIEW);
        outsider = userWith("日志无权限");
        ruleBound = userWith("日志隐藏地址", VIEW);
        bindRule(ruleBound, "日志隐藏地址", "field_visible", "customer", "{\"hidden\":[\"" + HIDDEN + "\"]}");
        ownRows = seedOwnRows(viewer);
        seedOwnRows(ruleBound);
        seedLog(colleague, "客户", "创建", "同事", "2026-01-04 10:00:00");
    }

    @Test
    void registeredEndpoints_areExactlyTheRecordedOnes() {
        assertEndpoints(SysLogController.class, "GET /api/system/logs=page", "GET /api/system/logs/counts=counts");
    }

    @Test
    void thePageSentOutByDefault_equalsWhatTheServiceGivesTheSameUser_andHoldsOnlyTheUsersOwnRows() throws Exception {
        Reply reply = call(viewer, get(PAGE));

        assertDataEqualsService(viewer, reply, () -> page(1, 15, null, null, null, null, null), "日志列表（不带条件）");
        assertEquals(List.of(ownRows.get(2), ownRows.get(1), ownRows.get(0)), ids(reply.json().path("data").path("records")),
                "不带条件的第一页：这个人自己的三行，新的在前（另一人那行更新的不在内）");
    }

    @Test
    void everyQueryParameter_isBoundByName() throws Exception {
        List<Filter> filters = List.of(
                new Filter("模块", "?module=系统", List.of(ownRows.get(2), ownRows.get(1)),
                        () -> page(1, 15, "系统", null, null, null, null)),
                new Filter("关键字", "?keyword=三", List.of(ownRows.get(2)),
                        () -> page(1, 15, null, null, null, null, "三")),
                new Filter("起止日期", "?startDate=2026-01-02&endDate=2026-01-02", List.of(ownRows.get(1)),
                        () -> page(1, 15, null, null, "2026-01-02", "2026-01-02", null)),
                new Filter("页码和页长", "?current=2&size=2", List.of(ownRows.get(0)),
                        () -> page(2, 2, null, null, null, null, null)),
                new Filter("账号名", "?username=" + fx.usernameOf(colleague), List.of(),
                        () -> page(1, 15, null, fx.usernameOf(colleague), null, null, null)));

        for (Filter filter : filters) {
            Reply reply = call(viewer, get(PAGE + filter.query()));

            assertDataEqualsService(viewer, reply, filter.serviceCall(), "日志列表（" + filter.what() + "）");
            assertEquals(filter.expectedIds(), ids(reply.json().path("data").path("records")),
                    "日志列表（" + filter.what() + "）：这个条件要真的生效");
        }
    }

    @Test
    void countsSentOut_equalWhatTheServiceGivesTheSameUser() throws Exception {
        Reply reply = call(viewer, get(COUNTS));

        assertDataEqualsService(viewer, reply, () -> service().countByModule(null, null), "日志统计（不带条件）");
        assertEquals(3, reply.json().path("data").path("全部").asInt(), "统计的是这个人自己的行（另一人的那行不在内）");
        assertEquals(2, reply.json().path("data").path("系统").asInt(), "按模块统计");
    }

    @Test
    void countsWithADateRange_equalWhatTheServiceGivesTheSameUser() throws Exception {
        Reply reply = call(viewer, get(COUNTS + "?startDate=2026-01-03&endDate=2026-01-03"));

        assertDataEqualsService(viewer, reply, () -> service().countByModule("2026-01-03", "2026-01-03"), "日志统计（带起止日期）");
        assertEquals(1, reply.json().path("data").path("全部").asInt(), "起止日期要真的生效");
    }

    @Test
    void aUserWithoutThePermissionCode_isDeniedOnBothEndpoints() throws Exception {
        assertDeniedByPermission(call(outsider, get(PAGE)), "没有权限码的人调日志列表");
        assertDeniedByPermission(call(outsider, get(COUNTS)), "没有权限码的人调日志统计");
    }

    @Test
    void aWronglyTypedPageNumber_isABadRequest() throws Exception {
        assertBusinessError(call(viewer, get(PAGE + "?current=abc")), 400, 400, null, "参数类型不正确：current 应为int",
                "页码不是数字");
    }

    @Test
    void aUserWithAHiddenFieldRule_getsThePageWithoutThatFieldAnywhere() throws Exception {
        assertFilteredLikeService(ruleBound, call(ruleBound, get(PAGE)), HIDDEN,
                () -> page(1, 15, null, null, null, null, null), "配了隐藏「" + HIDDEN + "」的人调日志列表");
    }

    // ==================== 夹具与取数 ====================

    /** 给一个人名下放三行（按时间先后）。返回这三行的编号 */
    private List<Long> seedOwnRows(long userId) {
        List<Long> ids = new ArrayList<>();
        ids.add(seedLog(userId, "客户", "创建", "一", "2026-01-01 10:00:00"));
        ids.add(seedLog(userId, "系统", "编辑", "二", "2026-01-02 10:00:00"));
        ids.add(seedLog(userId, "系统", "删除", "三", "2026-01-03 10:00:00"));
        return ids;
    }

    /** 直接往操作日志里放一行。返回这行的编号 */
    private long seedLog(long userId, String module, String action, String mark, String createdAt) {
        String detail = "IT夹具-" + fx.tag() + "-日志" + mark;
        appJdbc.update("INSERT INTO sys_log (user_id, username, module, action, target_type, target_id, detail, ip, created_at) "
                        + "VALUES (?, ?, ?, ?, 'customer', 1, ?, '10.0.0.1', ?)",
                userId, fx.usernameOf(userId), module, action, detail, createdAt);
        return appJdbc.queryForObject("SELECT id FROM sys_log WHERE user_id = ? AND detail = ?", Long.class, userId, detail);
    }

    private SysLogService service() {
        return applicationContext.getBean(SysLogService.class);
    }

    private Object page(int current, int size, String module, String username, String startDate, String endDate, String keyword) {
        return service().page(current, size, module, username, startDate, endDate, keyword);
    }

    private static List<Long> ids(JsonNode records) {
        List<Long> ids = new ArrayList<>();
        records.forEach(row -> ids.add(row.path("id").asLong()));
        return ids;
    }

    /** 一个查询条件：带的参数、应当剩下的行、带着同样的条件问服务 */
    private record Filter(String what, String query, List<Long> expectedIds, Supplier<?> serviceCall) {
    }
}
