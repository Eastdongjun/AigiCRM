package com.aigicrm.it;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * 【FIELD-FILTER-ADVICE-FIX-DELTA-20261211】登录人配了字段规则时，响应照样发得出来、规则照样生效——在真库上走完整的链路。
 *
 * <p>字段规则是{@code FieldFilterAdvice}按登录人身上的规则求值结果（{@code RuleResult}）实施的。规则求值发生在
 * 应用装载登录人的时候（登录、以及之后每个请求从令牌重建登录人），单测里手工搭的登录人走不到这一段。
 * 这里用真的规则行：一条启用的 {@code field_visible} 规则绑在岗位上，岗位再指派给人，
 * 然后调客户列表——记录带创建时间（{@code LocalDateTime}），这正是修复前过滤器处理不了的数据。</p>
 *
 * <p>验的几件事（配了规则的人拿到的东西，都拿没配规则的人拿到的当对照）：</p>
 * <ul>
 *   <li>「隐藏某字段」：接口成功，每条记录都没有这个字段；除了被隐藏的字段，响应和对照逐字段相同
 *       （分页包装自己的字段、日期时间的格式都在内）；</li>
 *   <li>同一个登录人多请求几次，规则一直在（第二次起登录人多半取自权限缓存）；</li>
 *   <li>「只可见某几个字段」：每条记录只剩这几个字段，分页包装自己的字段不增不减；</li>
 *   <li>同一个登录人要 YAML、取 logo 文件、导出 CSV，也都拿得到，和对照一字不差——过滤器修好之前，
 *       后两种数据会被它当成对象去转换，直接报错。</li>
 * </ul>
 *
 * <p>应用登记的消息转换器、发 JSON 的转换器用的是不是过滤器那一个映射器，另见 {@link FieldFilterConvertersIT}。</p>
 *
 * <p>夹具：办事处下两个部门，负责人在部门一；三个视角账号都在部门一，角色能看客户、能导出法布施统计，
 * 范围是「本办事处及以下」（按负责人）。两个客户归负责人，地址一栏填了值（被隐藏的就是它，要有值才比得出「被隐藏」）。</p>
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FieldFilterAdviceIT extends AbstractRealDbIT {

    private static final String MODULE = "customer";
    private static final String VIEW = "view";
    private static final String OWNER = "OWNER";
    private static final int TYPE_COMPANY = 1;
    private static final int TYPE_REGION = 2;
    private static final int TYPE_OFFICE = 3;
    private static final int TYPE_DEPT = 4;

    private static final String LIST = "/api/customer/list?current=1&size=10";
    /** 登录页的 logo：没配 logo 时发一张透明的占位图（文件资源，不是 JSON） */
    private static final String LOGO = "/api/system/configs/logo";
    /** 法布施统计导出：CSV 文件（字节数组，不是 JSON） */
    private static final String CSV_EXPORT = "/api/fabushi/stats/export?period=week";
    private static final String YAML = "application/yaml";
    /** 被隐藏的字段 */
    private static final String HIDDEN = "address";
    /** 「只可见」规则留下的字段：两个业务字段 + 一个日期时间字段 */
    private static final List<String> VISIBLE = List.of("id", "customerName", "createdAt");
    /** 分页对象自己的字段（records 里的每条记录另算） */
    private static final List<String> WRAPPER_FIELDS = List.of("total", "size", "current", "pages");

    private ItFixtures fx;
    private JsonMapper json;

    /** 视角名 → 令牌 */
    private final Map<String, String> tokens = new LinkedHashMap<>();

    @BeforeAll
    void seed() throws Exception {
        json = applicationContext.getBean(JsonMapper.class);
        fx = newFixtures();
        fx.ensureMainGroup();
        long c = fx.dept("公司", 0, TYPE_COMPANY);
        long r = fx.dept("大区", c, TYPE_REGION);
        long o = fx.dept("办事处", r, TYPE_OFFICE);
        long d = fx.dept("部门一", o, TYPE_DEPT);
        fx.dept("部门二", o, TYPE_DEPT);
        long owner = fx.user("负责人", d, o, null);

        long c1 = fx.customer("东一", owner, d, o, r);
        long c2 = fx.customer("东二", owner, d, o, r);
        appJdbc.update("UPDATE biz_customer SET address = ? WHERE id = ?", "IT夹具-" + fx.tag() + "-地址", c1);
        appJdbc.update("UPDATE biz_customer SET address = ? WHERE id = ?", "IT夹具-" + fx.tag() + "-地址", c2);

        viewer("没配规则", d, o, null);
        viewer("隐藏地址", d, o, "{\"hidden\":[\"" + HIDDEN + "\"]}");
        viewer("只可见三个字段", d, o, "{\"visible\":[\"id\",\"customerName\",\"createdAt\"]}");
    }

    @AfterAll
    void clean() {
        fx.cleanup();
    }

    /** 一个视角账号：角色能看客户、能导出法布施统计。ruleValue 不为空时再给一个岗位，把一条启用的字段规则绑在这个岗位上 */
    private void viewer(String key, long dept, long office, String ruleValue) throws Exception {
        long userId = fx.user("视角-" + key, dept, office, null);
        ItFixtures.Role role = fx.role("视角-" + key, "self");
        fx.grantPermission(role, "customer:view");
        fx.grantPermission(role, "fabushi:stats:export");
        fx.roleScope(role, MODULE, VIEW, "office", OWNER);
        fx.grantRole(userId, role);
        if (ruleValue != null) {
            long position = fx.position("视角-" + key, dept);
            fx.assignPosition(userId, position);
            fx.fieldRule(position, ruleValue);
        }
        tokens.put(key, login(fx, fx.usernameOf(userId)));
    }

    // ==================== 隐藏字段 ====================

    @Test
    void aHiddenFieldRule_noLongerBreaksTheList_andNothingElseChanges() throws Exception {
        JsonNode filtered = ok(list("隐藏地址"));

        List<JsonNode> records = records(filtered);
        assertEquals(2, records.size(), "两条夹具客户都要在列表里");
        for (JsonNode row : records) {
            assertFalse(row.has(HIDDEN), () -> "配了隐藏「" + HIDDEN + "」，这个字段还在: " + row);
            assertTrue(row.path("createdAt").isString(), () -> "创建时间照旧按文本发: " + row.path("createdAt"));
        }
        assertSameExceptHidden(ok(list("没配规则")), filtered);
    }

    @Test
    void aHiddenFieldRule_staysOnLaterRequestsOfTheSameLogin() throws Exception {
        JsonNode first = ok(list("隐藏地址"));
        for (int i = 2; i <= 4; i++) {
            assertEquals(first, ok(list("隐藏地址")), "同一个登录人第 " + i + " 次请求，结果应和第一次一样");
        }
    }

    @Test
    void aUserWithoutAnyRule_getsEverythingAsBefore() throws Exception {
        JsonNode plain = ok(list("没配规则"));

        assertEquals(2, records(plain).size(), "两条夹具客户都要在列表里");
        for (JsonNode row : records(plain)) {
            assertEquals("IT夹具-" + fx.tag() + "-地址", row.path(HIDDEN).asString(), "没配规则的人照旧看得到");
        }
    }

    // ==================== 只可见字段 ====================

    @Test
    void anOnlyVisibleRule_keepsThoseFieldsOnEveryRecord_andLeavesThePageWrapperAlone() throws Exception {
        JsonNode filtered = ok(list("只可见三个字段"));
        JsonNode plain = ok(list("没配规则"));

        List<JsonNode> records = records(filtered);
        assertEquals(2, records.size(), "两条夹具客户都要在列表里");
        for (JsonNode row : records) {
            assertEquals(new TreeSet<>(VISIBLE), new TreeSet<>(names(row)), "只可见规则：每条记录只剩可见的那几个字段");
        }
        assertEquals(names(plain.path("data")), names(filtered.path("data")), "分页包装自己的字段不增不减");
        for (String field : WRAPPER_FIELDS) {
            assertEquals(plain.path("data").path(field), filtered.path("data").path(field), "分页包装字段 " + field);
        }
    }

    // ==================== 发的不是 JSON ====================

    @Test
    void aYamlRequestFromAUserWithTheRule_getsTheFilteredListToo() throws Exception {
        Reply reply = call("隐藏地址", LIST, YAML);

        assertEquals(200, reply.status(), () -> "要 YAML 时客户列表的 HTTP 状态码不对，响应正文: " + reply.body());
        assertTrue(reply.body().contains("customerName"), "数据在（YAML 文本）: " + reply.body());
        assertTrue(reply.body().contains("createdAt"), "带日期时间的字段也在: " + reply.body());
        assertFalse(reply.body().contains(HIDDEN), () -> "配了隐藏「" + HIDDEN + "」，YAML 里这个字段还在: " + reply.body());
    }

    @Test
    void aLogoFetchedWithTheRuleUsersToken_isDeliveredAsIs() throws Exception {
        assertSameDelivery(LOGO, "<svg", "透明占位图（没配 logo）");
    }

    @Test
    void aCsvExportRequestedByAUserWithTheRule_isDeliveredAsIs() throws Exception {
        assertSameDelivery(CSV_EXPORT, "\uFEFF指标,值", "CSV 文件");
    }

    /**
     * 配了字段规则的人取这个地址，拿到的必须和没配规则的人拿到的一字不差。先确认对照那份本身是对的，
     * 免得两边都是同一个报错、却比成了「相同」
     */
    private void assertSameDelivery(String path, String startsWith, String what) throws Exception {
        Reply plain = call("没配规则", path, null);
        Reply filtered = call("隐藏地址", path, null);

        assertEquals(200, plain.status(), () -> "没配规则的人取 " + path + "（应拿到" + what + "）: " + plain.body());
        assertTrue(plain.body().startsWith(startsWith), () -> "没配规则的人拿到的应是" + what + ": " + plain.body());
        assertEquals(plain.status(), filtered.status(), () -> "配了字段规则的人取同一个地址的 HTTP 状态码（正文: " + filtered.body() + "）");
        assertEquals(plain.body(), filtered.body(), "配了字段规则的人拿到的" + what + "应和没配规则的人一字不差");
    }

    // ==================== 调接口 ====================

    /** 带令牌调客户列表（要 JSON），返回状态码和正文。这里不断言成功：修复前出错的就是这一步，要把实际的响应亮出来 */
    private Reply list(String viewer) throws Exception {
        return call(viewer, LIST, null);
    }

    private Reply call(String viewer, String path, String accept) throws Exception {
        MockHttpServletRequestBuilder request = get(path).header("Authorization", "Bearer " + tokens.get(viewer));
        if (accept != null) {
            request = request.accept(accept);
        }
        MvcResult result = mockMvc.perform(request).andReturn();
        return new Reply(result.getResponse().getStatus(), result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    /** 成功的响应：HTTP 200、业务码 200。别的情况把实际的状态码和正文亮出来 */
    private JsonNode ok(Reply reply) {
        assertEquals(200, reply.status(), () -> "客户列表的 HTTP 状态码不对，响应正文: " + reply.body());
        JsonNode body = json.readValue(reply.body(), JsonNode.class);
        assertEquals(200, body.path("code").asInt(), () -> "客户列表的业务码不对，响应正文: " + reply.body());
        return body;
    }

    /** 没配规则的人拿到的那份，把被隐藏的字段从每条记录里去掉之后，必须和配了规则的人拿到的一模一样 */
    private void assertSameExceptHidden(JsonNode plain, JsonNode filtered) {
        JsonNode expected = plain.deepCopy();
        for (JsonNode row : records(expected)) {
            assertEquals("IT夹具-" + fx.tag() + "-地址", row.path(HIDDEN).asString(),
                    "对照的那份里每条记录都带着这个字段，否则比不出「被隐藏」");
            ((ObjectNode) row).remove(HIDDEN);
        }
        assertEquals(expected, filtered, "除了被隐藏的字段，两份响应应逐字段相同（分页包装自己的字段也在内）");
    }

    private static List<JsonNode> records(JsonNode response) {
        List<JsonNode> records = new ArrayList<>();
        response.path("data").path("records").forEach(records::add);
        return records;
    }

    private static List<String> names(JsonNode object) {
        List<String> names = new ArrayList<>();
        object.propertyNames().forEach(names::add);
        return names;
    }

    /** 一次调用的状态码与正文 */
    private static final class Reply {
        private final int status;
        private final String body;

        Reply(int status, String body) {
            this.status = status;
            this.body = body;
        }

        int status() {
            return status;
        }

        String body() {
            return body;
        }
    }
}
