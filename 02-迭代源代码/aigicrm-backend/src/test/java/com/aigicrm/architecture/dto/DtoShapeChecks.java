package com.aigicrm.architecture.dto;

import com.aigicrm.common.Result;
import com.aigicrm.common.engine.FieldFilterAdvice;
import com.aigicrm.common.engine.PermissionRuleEngine.RuleResult;
import com.aigicrm.security.SecurityUser;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.StringNode;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.time.temporal.Temporal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 四枚钉的判定（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。
 * 测试类 {@link DtoShapePinTest} 对登记簿里每一对调用它们；同一组判定也拿 {@link ShapeSamples} 里
 * 那些「错的」试，证明钉改坏了会红。判定只写在这里一处，测试类里不重复。
 * 类公开只为了 {@link #assertNoEntityInside(Object, Class)}（各模块的门面用例要用）；四枚钉的判定是包内可见。
 */
public final class DtoShapeChecks {

    private static final int WALK_LIMIT = 6;
    private static final int VISIBLE_FIELDS = 3;
    private static final List<String> PACKAGINGS = List.of("单个对象", "列表", "分页对象");
    private static final String JACKSON_ANNOTATIONS = "com.fasterxml.jackson.annotation.";
    private static final List<String> JDK_PACKAGES = List.of("java.", "javax.", "jakarta.");

    private DtoShapeChecks() {
    }

    /**
     * 钉一 · 出参形状：填满值的、全空的、null，实体经门面转成 Response 之后，
     * JSON 树必须和实体本身一样；转换出来的对象里不能再藏着实体实例。
     */
    static void responseJsonMatchesEntity(DtoPair pair) {
        Object filled = SampleValues.fill(pair.entity());
        Object converted = pair.toResponse().apply(filled);
        assertNoEntityInside(converted, pair.entity(), 0, Collections.newSetFromMap(new IdentityHashMap<>()));
        assertSameJson(AppJson.tree(filled), AppJson.tree(converted), "填满值的实体经转换后");

        Object empty = SampleValues.empty(pair.entity());
        assertSameJson(AppJson.tree(empty), AppJson.tree(pair.toResponse().apply(empty)), "全空的实体经转换后");
        assertSameJson(AppJson.tree(null), AppJson.tree(pair.toResponse().apply(null)), "null 经转换后");
    }

    /** 钉二 · 入参绑定：同一段请求体，直接读成实体，和读成 Request 再转回实体，两边必须一样 */
    static void requestBindingMatchesEntity(DtoPair pair) {
        assertSameBinding(pair, AppJson.text(SampleValues.fill(pair.entity())), "填满值的");
        assertSameBinding(pair, AppJson.text(SampleValues.empty(pair.entity())), "全空的");
        assertSameJson(AppJson.tree(null), AppJson.tree(pair.toEntity().apply(null)), "null 经转换后");
    }

    /** 钉三 · 字段对账：Request / Response 的字段与实体逐个同名同类型，不多不少，Jackson 注解也一致 */
    static void fieldsMatch(DtoPair pair) {
        Map<String, Field> entityFields = fields(pair.entity());
        if (pair.request() != null) {
            assertMirrors(pair.request(), pair.entity(), entityFields);
        }
        if (pair.response() != null) {
            assertMirrors(pair.response(), pair.entity(), entityFields);
        }
    }

    /**
     * 钉四 · 字段过滤那一路：登录人配了「隐藏字段」或「只可见字段」时，{@link FieldFilterAdvice} 会把响应对象
     * 先经另一套 Jackson 2 转成 Map 再过滤，发出去的是那个 Map。同一条规则下，实体和它转出来的 Response
     * 经这道过滤之后发出去的 JSON 必须一样（单个对象、列表、分页对象三种装法都比），并且这条规则必须真的生效了。
     *
     * 只比不带日期时间的数据：现有过滤器处理不了带日期时间字段的对象（Jackson 2 把日期时间写成数字数组，
     * 它把数组里的数字当对象去转，抛「响应数据处理异常」）。这一层等过滤器修好再比，到时去掉 {@link #withoutDateTimes}。
     */
    static void fieldFilterKeepsTheSameJson(DtoPair pair) {
        Object filled = withoutDateTimes(SampleValues.fill(pair.entity()));
        Object converted = pair.toResponse().apply(filled);
        List<String> names = keys(AppJson.tree(filled));
        String hidden = names.get(Math.min(1, names.size() - 1));
        RuleResult hideOne = RuleResult.builder().hiddenFields(Set.of(hidden)).build();
        Set<String> visible = new LinkedHashSet<>(names.subList(0, Math.min(VISIBLE_FIELDS, names.size())));
        RuleResult onlySome = RuleResult.builder().visibleFields(visible).build();
        try {
            loginWith(hideOne);
            assertSameFilteredJson(filled, converted, hideOne, "隐藏「" + hidden + "」时");
            loginWith(onlySome);
            assertSameFilteredJson(filled, converted, onlySome, "只可见前 " + visible.size() + " 个字段时");
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    /** 自检用：规则是挂在登录人身上的。没登录就去比，{@link #assertSameFilteredJson} 里「规则生效了」那一句必须红 */
    static void fieldFilterPin_goesRedWhenTheRuleIsNotApplied(DtoPair pair) {
        SecurityContextHolder.clearContext();
        Object filled = withoutDateTimes(SampleValues.fill(pair.entity()));
        String hidden = keys(AppJson.tree(filled)).get(0);
        assertSameFilteredJson(filled, pair.toResponse().apply(filled),
                RuleResult.builder().hiddenFields(Set.of(hidden)).build(), "没登录时");
    }

    /** 同一条规则下，实体和它转出来的 Response 经真实的字段过滤器之后发出去的 JSON 必须一样 */
    static void assertSameFilteredJson(Object entity, Object response, RuleResult rule, String label) {
        List<JsonNode> left = outcomes(entity);
        List<JsonNode> right = outcomes(response);
        for (int i = 0; i < PACKAGINGS.size(); i++) {
            String what = label + "，" + PACKAGINGS.get(i);
            JsonNode entitySide = left.get(i);
            assertTrue(entitySide.isObject(), () -> what + "：过滤器没有放行（" + entitySide + "），这道钉比不出东西");
            assertSameJson(entitySide, right.get(i), what);
        }
        Set<String> expected = new HashSet<>(keys(AppJson.tree(entity)));
        expected.removeAll(rule.getHiddenFields());
        if (!rule.getVisibleFields().isEmpty()) {
            expected.retainAll(rule.getVisibleFields());
        }
        assertEquals(expected, new HashSet<>(keys(left.get(0).path("data"))),
                label + "：规则没有生效（该看不见的字段还在），这道钉就是空跑");
    }

    /** 同一个值按三种装法各过一遍真实的字段过滤器，再按应用发出去的那一套（Jackson 3）写成 JSON 树；被拒绝的记成一个字符串节点 */
    private static List<JsonNode> outcomes(Object value) {
        List<Object> bodies = List.of(Result.ok(value), Result.ok(List.of(value)), Result.ok(pageOf(value)));
        List<JsonNode> results = new ArrayList<>();
        for (Object body : bodies) {
            JsonNode result;
            try {
                result = AppJson.tree(new FieldFilterAdvice().beforeBodyWrite(body, null, null, null, null, null));
            } catch (RuntimeException e) {
                result = StringNode.valueOf("被拒绝 " + e.getClass().getSimpleName() + ": " + e.getMessage());
            }
            results.add(result);
        }
        return results;
    }

    private static Page<Object> pageOf(Object record) {
        Page<Object> page = new Page<>(2, 10);
        page.setTotal(11);
        page.setRecords(List.of(record));
        return page;
    }

    private static void loginWith(RuleResult rule) {
        SecurityUser user = new SecurityUser();
        user.setRuleResult(rule);
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    /** 把对象里（连子节点）的日期时间字段置空，就地改 */
    private static <T> T withoutDateTimes(T bean) {
        blankDateTimes(bean, 0);
        return bean;
    }

    private static void blankDateTimes(Object node, int depth) {
        if (node == null || depth > WALK_LIMIT || isJdkType(node.getClass())) {
            return;
        }
        for (Field field : fields(node.getClass()).values()) {
            Object value = read(field, node);
            if (Temporal.class.isAssignableFrom(field.getType())) {
                write(field, node, null);
            } else if (value instanceof Collection<?> items) {
                for (Object item : items) {
                    blankDateTimes(item, depth + 1);
                }
            } else {
                blankDateTimes(value, depth + 1);
            }
        }
    }

    private static void write(Field field, Object target, Object value) {
        try {
            field.setAccessible(true);
            field.set(target, value);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("写不了字段 " + field, e);
        }
    }

    private static List<String> keys(JsonNode object) {
        List<String> names = new ArrayList<>();
        object.properties().forEach(entry -> names.add(entry.getKey()));
        return names;
    }

    private static void assertSameBinding(DtoPair pair, String json, String label) {
        Object straight = AppJson.mapper().readValue(json, pair.entity());
        Object viaRequest = pair.toEntity().apply(AppJson.mapper().readValue(json, pair.request()));
        assertSameJson(AppJson.tree(straight), AppJson.tree(viaRequest), label + "请求体，直接读成实体对比经 Request 转成实体");
    }

    private static void assertMirrors(Class<?> dto, Class<?> entity, Map<String, Field> entityFields) {
        Map<String, Field> dtoFields = fields(dto);
        String side = dto.getSimpleName();
        for (Map.Entry<String, Field> entry : entityFields.entrySet()) {
            String name = entry.getKey();
            Field onDto = dtoFields.get(name);
            assertNotNull(onDto, side + " 里缺字段: " + name);
            if (onDto == null) {
                continue;
            }
            assertEquals(expectedTypeName(entry.getValue(), entity, dto), onDto.getGenericType().getTypeName(),
                    side + " 里字段「" + name + "」的类型和实体不同");
            assertEquals(jacksonAnnotations(entry.getValue()), jacksonAnnotations(onDto),
                    side + " 里字段「" + name + "」的 Jackson 注解和实体不同");
        }
        for (String name : dtoFields.keySet()) {
            assertTrue(entityFields.containsKey(name), side + " 里多出实体没有的字段: " + name);
        }
    }

    /** 实体字段的类型名，把其中出现这个实体的地方换成 DTO 的类名（List<实体> → List<Response>、递归的父节点同理） */
    private static String expectedTypeName(Field entityField, Class<?> entity, Class<?> dto) {
        Pattern entityName = Pattern.compile(Pattern.quote(entity.getName()) + "(?![\\w$])");
        // 嵌套类名里带 $，直接当替换串会被当成正则的分组引用
        return entityName.matcher(entityField.getGenericType().getTypeName())
                .replaceAll(Matcher.quoteReplacement(dto.getName()));
    }

    private static List<String> jacksonAnnotations(Field field) {
        return Arrays.stream(field.getAnnotations())
                .map(annotation -> annotation.annotationType().getName())
                .filter(name -> name.startsWith(JACKSON_ANNOTATIONS))
                .sorted()
                .toList();
    }

    /** 给门面用例用：转换出来的整棵对象（列表、分页对象、树都行）里不能再有实体实例 */
    public static void assertNoEntityInside(Object converted, Class<?> entity) {
        assertNoEntityInside(converted, entity, 0, Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    /** 转换出来的对象里不能再藏着实体实例（比如 children 只换了类型名、里面放的还是实体） */
    private static void assertNoEntityInside(Object node, Class<?> entity, int depth, Set<Object> seen) {
        if (node == null || depth > WALK_LIMIT) {
            return;
        }
        assertFalse(entity.isInstance(node), () -> "转换后的对象里还有实体实例 " + entity.getName() + ": " + node);
        if (!seen.add(node)) {
            return;
        }
        if (node instanceof Collection<?> items) {
            items.forEach(item -> assertNoEntityInside(item, entity, depth + 1, seen));
            return;
        }
        if (node instanceof Map<?, ?> map) {
            map.values().forEach(value -> assertNoEntityInside(value, entity, depth + 1, seen));
            return;
        }
        if (isJdkType(node.getClass())) {
            return;
        }
        for (Field field : fields(node.getClass()).values()) {
            assertNoEntityInside(read(field, node), entity, depth + 1, seen);
        }
    }

    private static boolean isJdkType(Class<?> type) {
        String name = type.getName();
        return JDK_PACKAGES.stream().anyMatch(name::startsWith);
    }

    private static Object read(Field field, Object target) {
        try {
            field.setAccessible(true);
            return field.get(target);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("读不到字段 " + field, e);
        }
    }

    /** 类自己声明的、连同父类的实例字段，按声明顺序；静态字段和编译器生成的字段不算 */
    private static Map<String, Field> fields(Class<?> type) {
        Map<String, Field> result = new LinkedHashMap<>();
        for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers()) && !field.isSynthetic()) {
                    result.putIfAbsent(field.getName(), field);
                }
            }
        }
        return result;
    }

    private static void assertSameJson(JsonNode expected, JsonNode actual, String label) {
        List<String> differences = JsonDiff.between(expected, actual);
        assertTrue(differences.isEmpty(), () -> label + " 的 JSON 和实体不一样: " + String.join("; ", differences)
                + "\n实体: " + expected + "\n另一边: " + actual);
    }
}
