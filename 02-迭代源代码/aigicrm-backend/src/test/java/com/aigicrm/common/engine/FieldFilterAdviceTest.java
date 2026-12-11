package com.aigicrm.common.engine;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.common.BusinessException;
import com.aigicrm.common.Result;
import com.aigicrm.common.engine.PermissionRuleEngine.RuleResult;
import com.aigicrm.security.SecurityUser;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.support.ResourceRegion;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpOutputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.AbstractHttpMessageConverter;
import org.springframework.http.converter.ByteArrayHttpMessageConverter;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.ResourceHttpMessageConverter;
import org.springframework.http.converter.ResourceRegionHttpMessageConverter;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.http.converter.support.AllEncompassingFormHttpMessageConverter;
import org.springframework.http.converter.yaml.MappingJackson2YamlHttpMessageConverter;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.cfg.JsonNodeFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 【FIELD-FILTER-ADVICE-FIX-DELTA-20261211】响应字段过滤器：登录人配了字段规则时，响应按规则增删字段，别的一概不变。
 *
 * <p>对照的做法：同一条数据不经过滤器、直接按应用的配置写成 JSON 树，再去掉该隐藏的（或只留可见的）字段——
 * 过滤器的输出必须和它一模一样。所以日期时间是什么格式、null 发不发、字段什么顺序，都跟着应用走，这里不另抄一份。</p>
 *
 * <p>完整链路（真的规则行、真的登录人、应用真正登记的那些消息转换器）见 {@code FieldFilterAdviceIT}；
 * 这里把各种形状的数据和各种消息转换器逐个过一遍。</p>
 */
class FieldFilterAdviceTest {

    private static final String HIDDEN = "address";
    private static final Set<String> VISIBLE = Set.of("id", "createdAt");
    /** 比较用的：写字段时排序 */
    private static final JsonMapper ORDER_BLIND = JsonMapper.builder()
            .enable(JsonNodeFeature.WRITE_PROPERTIES_SORTED).build();

    private final FieldFilterAdvice advice = new FieldFilterAdvice(AppJson.mapper());

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    // ==================== 隐藏字段 ====================

    @Test
    void aHiddenFieldIsRemoved_andDateTimesKeepTheFormatTheApplicationUses() {
        login(hide(HIDDEN));
        Result<Object> body = Result.ok(new Customer());
        JsonNode expected = expected(body, HIDDEN);

        JsonNode out = sent(body);

        assertEquals(expected, out);
        assertEquals("2026-12-11 10:12:25", out.path("data").path("legacyTime").asString(),
                "java.util.Date 按应用配置的格式和时区发——树是用应用那一个映射器生成的");
    }

    @Test
    void aListIsFilteredRecordByRecord() {
        login(hide(HIDDEN));
        Result<Object> body = Result.ok(List.of(new Customer(), new Customer()));
        JsonNode expected = expected(body, null);
        strip(expected.path("data"), HIDDEN);

        assertEquals(expected, sent(body));
    }

    @Test
    void insideAPage_onlyRecordsAreFiltered_theWrappersOwnFieldsStay() {
        login(hide(HIDDEN));
        Result<Object> body = Result.ok(pageOf(new Customer()));
        JsonNode expected = expected(body, null);
        strip(expected.path("data").path("records"), HIDDEN);

        assertEquals(expected, sent(body));
    }

    @Test
    void theWrappersOwnFieldsAreNotSubjectToTheRule() {
        login(hide("total"));
        Result<Object> body = Result.ok(pageOf(new Customer()));

        assertEquals(AppJson.tree(Result.ok(pageOf(new Customer()))), sent(body));
    }

    @Test
    void anObjectNestedInsideAMapIsFilteredToo() {
        login(hide(HIDDEN));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("count", 2);
        data.put("customer", new Customer());
        Result<Object> body = Result.ok(data);
        JsonNode expected = expected(body, null);
        strip(expected.path("data"), HIDDEN);

        assertEquals(expected, sent(body));
    }

    // ==================== 只可见字段 ====================

    @Test
    void withAnOnlyVisibleRule_anObjectKeepsJustThoseFields() {
        login(RuleResult.builder().visibleFields(VISIBLE).build());
        Result<Object> body = Result.ok(new Customer());
        JsonNode expected = expected(body, null);
        ((ObjectNode) expected.path("data")).retain(VISIBLE);

        assertEquals(expected, sent(body));
    }

    @Test
    void withAnOnlyVisibleRule_recordsKeepJustThoseFields_andThePageWrapperKeepsItsOwn() {
        login(RuleResult.builder().visibleFields(VISIBLE).build());
        Result<Object> body = Result.ok(pageOf(new Customer()));
        JsonNode expected = expected(body, null);
        for (JsonNode row : expected.path("data").path("records")) {
            ((ObjectNode) row).retain(VISIBLE);
        }

        assertEquals(expected, sent(body));
    }

    // ==================== 修之前会报错的几种数据 ====================

    @Test
    void scalarDataAndListsOfScalarsGoThroughUntouched() {
        login(hide(HIDDEN));
        List<Object> samples = List.of(true, 5L, "文本", List.of("a", "b"), List.of(1L, 2L), List.of());
        for (Object sample : samples) {
            assertEquals(AppJson.tree(Result.ok(sample)), sent(Result.ok(sample)), () -> "数据是 " + sample);
        }
    }

    @Test
    void bodiesThatAreNotJsonGoThroughUntouched() {
        login(hide(HIDDEN));
        byte[] bytes = {1, 2, 3};
        ByteArrayResource file = new ByteArrayResource(bytes);
        ResourceRegion part = new ResourceRegion(file, 0, 3);
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("a", "b");

        assertSame(bytes, call(bytes, ByteArrayHttpMessageConverter.class), "文件下载、导出的文件");
        assertSame("纯文本", call("纯文本", StringHttpMessageConverter.class), "纯文本");
        assertSame(file, call(file, ResourceHttpMessageConverter.class), "文件资源");
        assertSame(part, call(part, ResourceRegionHttpMessageConverter.class), "分段下载");
        assertSame(form, call(form, AllEncompassingFormHttpMessageConverter.class), "表单");
    }

    @Test
    void aYamlResponseIsFilteredTheSameWay() throws Exception {
        login(hide(HIDDEN));
        Result<Object> body = Result.ok(new Customer());
        JsonNode expected = expected(body, HIDDEN);

        Object out = call(body, MappingJackson2YamlHttpMessageConverter.class);

        assertSame(body, out, "还是原来那个响应对象，只是数据换成了 YAML 那套 Jackson 的树");
        String asJson = new ObjectMapper().writeValueAsString(out);
        assertEquals(canonical(expected), canonical(AppJson.mapper().readValue(asJson, JsonNode.class)));
    }

    // ==================== 宁可报错也不原样返回 ====================

    @Test
    void aConverterTheFilterDoesNotKnowIsRefused_notPassedThrough() {
        login(hide(HIDDEN));
        List<Class<? extends HttpMessageConverter<?>>> unknown = List.of(
                MappingJackson2HttpMessageConverter.class, Unknown.class);

        for (Class<? extends HttpMessageConverter<?>> converter : unknown) {
            BusinessException refused = assertThrows(BusinessException.class,
                    () -> call(Result.ok(new Customer()), converter), converter.getSimpleName());
            assertEquals("响应数据处理异常", refused.getMessage());
        }
    }

    @Test
    void dataThatCannotBeTurnedIntoJsonIsRefused_notSentAsIs() {
        login(hide(HIDDEN));

        BusinessException refused = assertThrows(BusinessException.class, () -> sent(Result.ok(new Broken())));

        assertEquals("响应数据处理异常", refused.getMessage());
    }

    // ==================== 没有要守的规则时 ====================

    @Test
    void withoutAFieldRule_theBodyIsHandedBackUntouched() {
        Customer data = new Customer();
        Result<Object> body = Result.ok(data);

        assertSame(body, call(body, null), "没登录");
        login(RuleResult.builder().build());
        assertSame(body, call(body, null), "规则里没有字段");
        assertSame(data, body.getData(), "数据还是原来那个对象，没有换成树");
        assertSame(data, call(data, MappingJackson2HttpMessageConverter.class),
                "没有要守的规则，认不出的转换器也没有东西可拒，照样放行");
        assertNull(call(null, null));
    }

    @Test
    void nothingHandedInIsModified() {
        login(hide(HIDDEN));
        Customer data = new Customer();
        sent(Result.ok(data));
        assertEquals("IT夹具-地址", data.address, "数据对象本身不被改（它可能被缓存、被别的请求复用）");

        Map<String, Object> map = new LinkedHashMap<>(Map.of("customer", data));
        sent(map);
        assertSame(data, map.get("customer"), "Map 里放的对象没有被换成别的");

        ObjectNode shared = (ObjectNode) AppJson.tree(data);
        JsonNode sentTree = AppJson.tree(call(shared, null));
        assertFalse(sentTree.has(HIDDEN), "交出去的那份里字段已经去掉");
        assertTrue(shared.has(HIDDEN), "直接交出来的是 JSON 树时在副本上过滤，原来那棵不被动");
    }

    // ==================== 工具 ====================

    private static void login(RuleResult rule) {
        SecurityUser user = new SecurityUser();
        user.setRuleResult(rule);
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    private static RuleResult hide(String field) {
        return RuleResult.builder().hiddenFields(Set.of(field)).build();
    }

    private static Page<Customer> pageOf(Customer row) {
        Page<Customer> page = new Page<>(2, 10);
        page.setTotal(11);
        page.setRecords(List.of(row));
        return page;
    }

    /** 这个响应不经过滤器时应用会发的那一份；hidden 不为空时从数据（单个对象）上去掉它 */
    private static JsonNode expected(Result<?> body, String hidden) {
        JsonNode tree = AppJson.tree(body);
        if (hidden != null) {
            strip(tree.path("data"), hidden);
        }
        return tree;
    }

    /** 就地去掉这个字段，连子节点里的也去：规则按字段名生效，不分它嵌在第几层 */
    private static void strip(JsonNode node, String field) {
        if (node instanceof ObjectNode object) {
            object.remove(field);
            object.forEach(child -> strip(child, field));
        } else if (node instanceof ArrayNode array) {
            array.forEach(item -> strip(item, field));
        }
    }

    /** 两棵树按「字段排序后的文本」比：字段先后不算数（YAML 那一套写字段的顺序和应用的不同） */
    private static String canonical(JsonNode tree) {
        return ORDER_BLIND.writeValueAsString(tree);
    }

    private Object call(Object body, Class<? extends HttpMessageConverter<?>> converter) {
        return advice.beforeBodyWrite(body, null, null, converter, null, null);
    }

    /** 过滤器处理之后的响应，按应用的配置写成 JSON 树 */
    private JsonNode sent(Object body) {
        return AppJson.tree(call(body, null));
    }

    /** 一条像客户列表记录的数据：有日期时间（新式的三种 + 旧式的 java.util.Date）、有标量列表、有嵌套对象。
     *  带上 java.util.Date 是为了让「跟着应用的配置走」比得出来：应用配的日期格式和时区（yyyy-MM-dd HH:mm:ss、Asia/Shanghai）
     *  只对它生效，LocalDateTime / LocalDate / LocalTime 发出去是不带时区的 ISO 文本，换一个默认配置的映射器输出也一样 */
    public static class Customer {
        public Long id = 1031L;
        public String customerName = "IT夹具-客户";
        public String address = "IT夹具-地址";
        public LocalDateTime createdAt = LocalDateTime.of(2026, 12, 11, 10, 12, 25);
        public LocalDate registerDate = LocalDate.of(2026, 12, 10);
        public LocalTime openAt = LocalTime.of(8, 30, 5);
        public Date legacyTime = Date.from(createdAt.atZone(ZoneId.of("Asia/Shanghai")).toInstant());
        public List<Long> tagIds = List.of(7L, 8L);
        public Owner owner = new Owner();
    }

    public static class Owner {
        public Long id = 5L;
        public String address = "IT夹具-负责人地址";
    }

    /** 一取值就出错的数据：它本来就没法变成 JSON */
    public static class Broken {
        public String getValue() {
            throw new IllegalStateException("取不到");
        }
    }

    /** 一个过滤器没见过的消息转换器 */
    private static final class Unknown extends AbstractHttpMessageConverter<Object> {
        Unknown() {
            super(MediaType.ALL);
        }

        @Override
        protected boolean supports(Class<?> clazz) {
            return true;
        }

        @Override
        protected Object readInternal(Class<?> clazz, HttpInputMessage input) {
            throw new UnsupportedOperationException();
        }

        @Override
        protected void writeInternal(Object o, HttpOutputMessage output) {
            throw new UnsupportedOperationException();
        }
    }
}
