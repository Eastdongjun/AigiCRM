package com.aigicrm.it;

import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.security.UserDetailsServiceImpl;
import com.baomidou.mybatisplus.core.metadata.TableFieldInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.BeanWrapper;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 完整环境的钉】控制器在真应用上端到端打一遍的底座（2026-12-11）。
 *
 * <p>接口级钉（{@code XxxControllerShapeTest}）用的是最小调用环境：控制器单独装配、服务是替身，动作守卫
 * （{@code ActionGuardAspect}）、操作日志切面（{@code LogAspect}）、字段过滤器（{@code FieldFilterAdvice}）都不在场。
 * 这里补的是第三层：应用整个启动、连真库，带着令牌真打接口。清控制器搬之前先加上这一层，搬之后它必须原样还绿。</p>
 *
 * <p>钉四件事：</p>
 * <ul>
 *   <li><b>登记</b>：控制器在应用的映射表里登记的每个接口（HTTP 方法、路径、处理方法的名字）和记下来的清单一模一样。
 *       守卫按「控制器类名 + 方法名前缀」匹配，所以方法名也是对外契约；</li>
 *   <li><b>读</b>：有权限的人调 → 成功，发出去的数据 = 以同一个人的身份直接问服务、服务给的对象按应用配置写成的 JSON；</li>
 *   <li><b>写</b>：有权限的人调 → 成功；请求体里填了的字段，库里那一行逐列相同；操作日志多一行（切面在场）；
 *       配了「禁止这个动作」规则的人调 → 被动作守卫拦下，动作不执行（响应现在是什么样见 {@link #assertDeniedByGuard}）；
 *       没有权限码的人调 → 403；</li>
 *   <li><b>字段规则</b>：配了「隐藏某字段」的人调读接口 → 照样成功，数据里（连嵌套的）不再有这个字段。</li>
 * </ul>
 *
 * <p>两条使用上的约束：</p>
 * <ul>
 *   <li><b>规则要在这个人第一次调接口之前绑好。</b>登录人身上的规则在应用装载登录人时求值，求值结果进权限缓存，
 *       之后每个请求都从缓存重建——人已经调过接口再绑规则，请求里的登录人看不到它；</li>
 *   <li><b>不相等时只报位置、不报值。</b>比对响应和库里的数据的断言，失败信息里只列哪些位置不同——生产副本模式下
 *       库里是真实数据，不往测试报告里抄。</li>
 * </ul>
 *
 * <p>夹具：每个测试类一份，基类建好、用完整份删掉；账号默认挂在夹具公司的根部门下，名字带「IT夹具-标记-用途」。</p>
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
abstract class AbstractControllerFullEnvIT extends AbstractRealDbIT {

    private static final String GUARD_MESSAGE = "操作被禁止: ";

    protected ItFixtures fx;

    /** 夹具公司的根部门：账号默认挂在这里 */
    protected long company;

    private JsonMapper json;
    private final Map<Long, String> tokens = new HashMap<>();

    @BeforeAll
    void seedBase() {
        json = applicationContext.getBean(JsonMapper.class);
        fx = newFixtures();
        fx.ensureMainGroup();
        company = fx.dept("公司", 0, OrgScopeResolver.TYPE_COMPANY);
    }

    @AfterAll
    void cleanBase() {
        fx.cleanup();
    }

    /** 每条用例跑完把安全上下文清掉：带令牌打完接口、或者用 asUser 换过身份之后，登录身份会留在这个线程的上下文里
     *  （MockMvc 不替测试清），留给后面跑的测试类就是「无端多了一个登录身份」——12-10 CI 上红过的那一种 */
    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    // ==================== 夹具 ====================

    /** 一个在用账号，挂在夹具公司的根部门：角色带这几个权限码（数据范围只看自己）。返回账号编号 */
    protected long userWith(String name, String... permissions) {
        return userIn(company, name, permissions);
    }

    /** 一个在用账号，挂在 deptId 这个部门：角色带这几个权限码（数据范围只看自己）。返回账号编号 */
    protected long userIn(long deptId, String name, String... permissions) {
        long userId = fx.user(name, deptId, null, null);
        fx.grantRole(userId, roleWith(name, permissions));
        return userId;
    }

    /** 一个系统管理员，挂在 deptId 这个部门：带库里现成的 admin 角色（集团这类「仅平台管理员」的接口看的是它），
     *  另挂一个带这几个权限码的角色。admin 角色不登记清理——它是迁移链种进去的，不是夹具 */
    protected long adminIn(long deptId, String name, String... permissions) {
        long userId = fx.user(name, deptId, null, null);
        Long adminRoleId = appJdbc.queryForObject("SELECT id FROM sys_role WHERE role_code = 'admin'", Long.class);
        fx.grantRole(userId, new ItFixtures.Role(adminRoleId, "admin"));
        fx.grantRole(userId, roleWith(name, permissions));
        return userId;
    }

    private ItFixtures.Role roleWith(String name, String... permissions) {
        ItFixtures.Role role = fx.role(name, "self");
        for (String permission : permissions) {
            fx.grantPermission(role, permission);
        }
        return role;
    }

    /** 给这个人绑一条启用的权限规则（挂在一个新岗位上）。动作守卫、字段过滤都从岗位取规则。
     *  要在这个人第一次调接口之前绑（见类注释）。岗位挂在本人所在的部门：集团归属是「有岗位的从岗位的组织推」，
     *  挂到别的部门去会把人的集团改掉 */
    protected void bindRule(long userId, String name, String type, String entity, String ruleValue) {
        Long orgId = appJdbc.queryForObject("SELECT org_id FROM sys_user WHERE id = ?", Long.class, userId);
        long position = fx.position(name, orgId);
        fx.assignPosition(userId, position);
        fx.rule(position, type, entity, ruleValue);
    }

    /** 让动作守卫拒绝这个人对这个实体的这几个动作。entity 是守卫认的名字：控制器类名去掉 Controller、首字母小写 */
    protected void denyActions(long userId, String name, String entity, String... actions) {
        List<String> pairs = new ArrayList<>();
        for (String action : actions) {
            pairs.add("\"" + action + "\":false");
        }
        bindRule(userId, name, "action_control", entity, "{" + String.join(",", pairs) + "}");
    }

    // ==================== 调接口 ====================

    /** 带这个人的令牌发一个请求，返回状态码和正文 */
    protected Reply call(long userId, AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
        MvcResult result = perform(userId, request);
        return new Reply(json, result.getResponse().getStatus(),
                result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    /** 带这个人的令牌发一个请求，返回整个结果（要看响应头、或者响应体是文件字节的时候用） */
    protected MvcResult perform(long userId, AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer " + tokenOf(userId))).andReturn();
    }

    /** 不带令牌发一个请求（匿名可读的接口、或者看「没登录会怎样」），返回状态码和正文 */
    protected Reply callWithoutLogin(AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
        MvcResult result = mockMvc.perform(request).andReturn();
        return new Reply(json, result.getResponse().getStatus(),
                result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    /** 不带令牌发一个请求，返回整个结果（要看响应头、内容类型的时候用：发文件的接口） */
    protected MvcResult performAnonymously(AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
        return mockMvc.perform(request).andReturn();
    }

    /** 一个对象按应用的配置写成请求体文本 */
    protected String jsonBody(Object value) {
        return json.writeValueAsString(value);
    }

    /** 带一段 JSON 请求体的写请求（还要加 .param 之类就在返回值上接着写）。普通的和上传文件的请求都能给 */
    protected <B extends AbstractMockHttpServletRequestBuilder<B>> B json(B request, Object body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(jsonBody(body));
    }

    /** 一句计数查询（看「动作没执行」「多了 / 少了一行」） */
    protected long count(String sql, Object... args) {
        return appJdbc.queryForObject(sql, Long.class, args);
    }

    /** 一个 JSON 数组里每一项的编号 */
    protected static List<Long> ids(JsonNode array) {
        List<Long> ids = new ArrayList<>();
        for (JsonNode item : array) {
            ids.add(item.path("id").asLong());
        }
        return ids;
    }

    private String tokenOf(long userId) throws Exception {
        String token = tokens.get(userId);
        if (token == null) {
            token = login(fx, fx.usernameOf(userId));
            tokens.put(userId, token);
        }
        return token;
    }

    /** 以这个人的身份跑一段代码。登录人是应用按库里的数据装载的那一个，和带着令牌的请求里拿到的是同一个 */
    protected <T> T asUser(long userId, Supplier<T> action) {
        UserDetails principal = applicationContext.getBean(UserDetailsServiceImpl.class)
                .loadUserByUsername(String.valueOf(userId));
        Authentication previous = SecurityContextHolder.getContext().getAuthentication();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        try {
            return action.get();
        } finally {
            SecurityContextHolder.getContext().setAuthentication(previous);
        }
    }

    /** 一个对象按应用的配置写成 JSON 树（经文本往返一次，和从响应正文里解析出来的是同一种节点） */
    protected JsonNode treeOf(Object value) {
        return json.readValue(json.writeValueAsString(value), JsonNode.class);
    }

    // ==================== 断言 ====================

    /** 这个控制器登记的全部接口，和记下来的清单一模一样（一条写一个：「GET /api/x=方法名」） */
    protected void assertEndpoints(Class<?> controllerType, String... expected) {
        assertEquals(Stream.of(expected).sorted().toList(), endpointsOf(controllerType),
                controllerType.getSimpleName() + " 登记的接口变了（HTTP 方法、路径、处理方法的名字，任何一样都算）");
    }

    /** 应用映射表里这个控制器的全部接口，写成「GET /api/x=方法名」，按文本排序。
     *  按名字取映射表：上下文里还有 actuator 端点的那一个，也是同一个类型。路径取模式原文（带 {id} 这种的也算一条） */
    protected List<String> endpointsOf(Class<?> controllerType) {
        RequestMappingHandlerMapping mapping =
                applicationContext.getBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class);
        List<String> endpoints = new ArrayList<>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : mapping.getHandlerMethods().entrySet()) {
            if (entry.getValue().getBeanType() != controllerType) {
                continue;
            }
            for (RequestMethod method : entry.getKey().getMethodsCondition().getMethods()) {
                for (String path : entry.getKey().getPatternValues()) {
                    endpoints.add(method + " " + path + "=" + entry.getValue().getMethod().getName());
                }
            }
        }
        return endpoints.stream().sorted().toList();
    }

    /** 成功：HTTP 200、业务码 200。返回整棵响应 */
    protected JsonNode assertOk(Reply reply, String what) {
        assertEquals(200, reply.status(), () -> what + "：HTTP 状态码不对，响应正文: " + reply.body());
        JsonNode body = reply.json();
        assertEquals(200, body.path("code").asInt(), () -> what + "：业务码不对，响应正文: " + reply.body());
        return body;
    }

    /** 读接口发出去的数据 = 以同一个人的身份直接问服务、服务给的对象写成的 JSON */
    protected void assertDataEqualsService(long userId, Reply reply, Supplier<?> serviceCall, String what) {
        JsonNode body = assertOk(reply, what);
        assertSameJson(treeOf(asUser(userId, serviceCall)), body.path("data"), what + "：发出去的数据应和服务给的一模一样");
    }

    /** 没有权限码：HTTP 403、业务码 403（方法上的 @PreAuthorize 拒的） */
    protected void assertDeniedByPermission(Reply reply, String what) {
        assertEquals(403, reply.status(), () -> what + "：没有权限码的人应被拒，响应正文: " + reply.body());
        assertEquals(403, reply.json().path("code").asInt(), what + "：业务码");
    }

    /**
     * 动作守卫拒掉的调用现在是什么样（【既有缺陷，2026-12-11 登记，见 TECH_DEBT】）：守卫返回的是 {@code ResponseEntity}，
     * 而控制器方法声明的返回类型是 {@code Result}——应用套在控制器上的代理往回转类型时抛 {@code ClassCastException}，
     * 落到全局兜底：HTTP 500 + 「系统异常，支持编号 S-…」。设计上是 403 + 「操作被禁止: 动作 权限不足」。
     * 被拦的动作确实没有执行，这一点由调用方自己断言（库没变）。
     * 守卫修好之后，把这里改成断言 403 那一段。
     */
    protected void assertDeniedByGuard(Reply reply, String action, String what) {
        assertEquals(500, reply.status(), () -> what + "：被动作守卫拒掉的调用，现在的 HTTP 状态码不对"
                + "（守卫修好后这里应改成 403），响应正文: " + reply.body());
        assertTrue(reply.json().path("message").asString().startsWith("系统异常，支持编号 S-"),
                () -> what + "：被动作守卫拒掉的调用，现在落到的是兜底的「系统异常」"
                        + "（守卫修好后应是「" + GUARD_MESSAGE + action + " 权限不足」）");
    }

    /** 业务异常：全局异常处理把它变成了这个 HTTP 状态码 + 业务码；文案以这句开头（403 的文案后面还会接一句权限中心的指引）。
     *  errorCode 为 null 表示不断言错误码 */
    protected void assertBusinessError(Reply reply, int httpStatus, int code, String errorCode, String messageStarts, String what) {
        assertEquals(httpStatus, reply.status(), () -> what + "：HTTP 状态码不对，响应正文: " + reply.body());
        assertEquals(code, reply.json().path("code").asInt(), what + "：业务码");
        if (errorCode != null) {
            assertEquals(errorCode, reply.json().path("errorCode").asString(), what + "：错误码");
        }
        assertTrue(reply.json().path("message").asString().startsWith(messageStarts),
                () -> what + "：文案应以「" + messageStarts + "」开头，实际: " + reply.json().path("message").asString());
    }

    /** 两棵 JSON 树应相等。不相等时只报哪些位置不同（见类注释） */
    protected static void assertSameJson(JsonNode expected, JsonNode actual, String what) {
        List<String> differences = differences(expected, actual, "$");
        assertTrue(differences.isEmpty(), () -> what + "：两份 JSON 不同，不同的位置: " + differences);
    }

    private static List<String> differences(JsonNode expected, JsonNode actual, String path) {
        if (expected.equals(actual)) {
            return List.of();
        }
        if (expected instanceof ObjectNode left && actual instanceof ObjectNode right) {
            return fieldDifferences(left, right, path);
        }
        if (expected.isArray() && actual.isArray()) {
            return itemDifferences(expected, actual, path);
        }
        return List.of(path + "（值或类型不同）");
    }

    /** 两个对象：一边有的字段，和两边都有、值不一样的字段 */
    private static List<String> fieldDifferences(ObjectNode left, ObjectNode right, String path) {
        Set<String> names = new TreeSet<>();
        left.propertyNames().forEach(names::add);
        right.propertyNames().forEach(names::add);
        List<String> differences = new ArrayList<>();
        for (String name : names) {
            String at = path + "." + name;
            if (!right.has(name)) {
                differences.add(at + "（只在期望里有）");
            } else if (!left.has(name)) {
                differences.add(at + "（只在实际里有）");
            } else {
                differences.addAll(differences(left.get(name), right.get(name), at));
            }
        }
        return differences;
    }

    /** 两个数组：长度，和逐项 */
    private static List<String> itemDifferences(JsonNode expected, JsonNode actual, String path) {
        List<String> differences = new ArrayList<>();
        if (expected.size() != actual.size()) {
            differences.add(path + "（长度 " + expected.size() + " 对 " + actual.size() + "）");
        }
        for (int i = 0; i < Math.min(expected.size(), actual.size()); i++) {
            differences.addAll(differences(expected.get(i), actual.get(i), path + "[" + i + "]"));
        }
        return differences;
    }

    /** 操作日志里这个人的行数 */
    protected long logCount(long userId) {
        return appJdbc.queryForObject("SELECT COUNT(*) FROM sys_log WHERE user_id = ?", Long.class, userId);
    }

    /** 这个人最新的一行操作日志的模块、动作、详情应是这样（写接口经操作日志切面落的） */
    protected void assertLatestLog(long userId, String module, String action, String detail, String what) {
        Map<String, Object> row = appJdbc.queryForMap("SELECT module, action, detail FROM sys_log "
                + "WHERE user_id = ? ORDER BY id DESC LIMIT 1", userId);
        assertEquals(module, row.get("module"), what + "：操作日志的模块");
        assertEquals(action, row.get("action"), what + "：操作日志的动作");
        assertEquals(detail, row.get("detail"), what + "：操作日志的详情");
    }

    /** expected 里填了的字段（按实体在库里的列），库里那一行必须逐列相同；没填的字段不比 */
    protected <E> void assertRowMatches(Class<E> entityType, long id, E expected, String what) {
        TableInfo table = TableInfoHelper.getTableInfo(entityType);
        Map<String, Object> row = appJdbc.queryForMap(
                "SELECT * FROM " + table.getTableName() + " WHERE " + table.getKeyColumn() + " = ?", id);
        List<String> differences = new ArrayList<>();
        BeanWrapper bean = new BeanWrapperImpl(expected);
        for (TableFieldInfo field : table.getFieldList()) {
            Object expectedValue = bean.getPropertyValue(field.getProperty());
            if (expectedValue != null && !sameValue(expectedValue, row.get(field.getColumn()))) {
                differences.add(field.getProperty());
            }
        }
        assertTrue(differences.isEmpty(), () -> what + "：库里那一行和请求体不同的列: " + differences);
    }

    /** 库里取回来的值和对象里的值算不算同一个：时间、数字这些经 JDBC 取回来类型不一样 */
    private static boolean sameValue(Object expected, Object actual) {
        if (actual == null) {
            return false;
        }
        if (expected instanceof LocalDateTime time) {
            return actual instanceof java.sql.Timestamp stamp
                    && stamp.toLocalDateTime().withNano(0).equals(time.withNano(0));
        }
        if (expected instanceof LocalDate date) {
            return actual instanceof java.sql.Date day && day.toLocalDate().equals(date);
        }
        if (expected instanceof BigDecimal decimal) {
            return new BigDecimal(actual.toString()).compareTo(decimal) == 0;
        }
        if (expected instanceof Number number) {
            return actual instanceof Number && ((Number) actual).longValue() == number.longValue();
        }
        if (expected instanceof Boolean flag) {
            return actual instanceof Number count ? (count.intValue() != 0) == flag : flag.equals(actual);
        }
        return expected.toString().equals(String.valueOf(actual));
    }

    /** 配了「隐藏这个字段」的人调读接口：照样成功；数据里（连嵌套的）这个字段一个都不剩；除此之外，
     *  发出去的数据 = 以同一个人的身份直接问服务得到的、去掉这个字段之后的那份。对照取同一个人的，各人看到的本来就不同。
     *  返回数据 */
    protected JsonNode assertFilteredLikeService(long userId, Reply reply, String field, Supplier<?> serviceCall, String what) {
        JsonNode data = assertOk(reply, what).path("data");
        List<String> leftovers = placesOf(data, field);
        assertTrue(leftovers.isEmpty(), () -> what + "：配了隐藏「" + field + "」，这些地方还在: " + leftovers);

        JsonNode expected = treeOf(asUser(userId, serviceCall));
        List<String> places = placesOf(expected, field);
        assertFalse(places.isEmpty(), () -> what + "：服务给的数据里得有这个字段，否则比不出「被隐藏」");
        removeEverywhere(expected, field);
        assertSameJson(expected, data, what + "：除了被隐藏的字段，发出去的数据应和服务给的一样");
        return data;
    }

    /** 这棵树里（连嵌套的）哪些位置有这个字段 */
    protected static List<String> placesOf(JsonNode node, String field) {
        List<String> found = new ArrayList<>();
        collectPlaces(node, field, "$", found);
        return found;
    }

    private static void collectPlaces(JsonNode node, String field, String path, List<String> found) {
        if (node instanceof ObjectNode object) {
            if (object.has(field)) {
                found.add(path + "." + field);
            }
            object.properties().forEach(entry -> collectPlaces(entry.getValue(), field, path + "." + entry.getKey(), found));
        } else if (node.isArray()) {
            for (int i = 0; i < node.size(); i++) {
                collectPlaces(node.get(i), field, path + "[" + i + "]", found);
            }
        }
    }

    /** 就地去掉这个字段，连子节点里的也去 */
    protected static void removeEverywhere(JsonNode node, String field) {
        if (node instanceof ObjectNode object) {
            object.remove(field);
            object.forEach(child -> removeEverywhere(child, field));
        } else if (node.isArray()) {
            node.forEach(item -> removeEverywhere(item, field));
        }
    }

    /** 造请求体用：一个填满值的样例对象 */
    protected static <E> E sample(Class<E> type) {
        return SampleValues.fill(type);
    }

    /** 一次调用的状态码与正文 */
    protected static final class Reply {
        private final JsonMapper json;
        private final int status;
        private final String body;

        Reply(JsonMapper json, int status, String body) {
            this.json = json;
            this.status = status;
            this.body = body;
        }

        int status() {
            return status;
        }

        String body() {
            return body;
        }

        /** 响应正文当成 JSON 读；不是 JSON 时是空对象 */
        JsonNode json() {
            if (body == null || body.isBlank() || body.charAt(0) != '{') {
                return json.readValue("{}", JsonNode.class);
            }
            return json.readValue(body, JsonNode.class);
        }
    }
}
