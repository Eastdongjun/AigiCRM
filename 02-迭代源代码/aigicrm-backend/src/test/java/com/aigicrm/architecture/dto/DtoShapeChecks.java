package com.aigicrm.architecture.dto;

import tools.jackson.databind.JsonNode;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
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
 * 三枚钉的判定（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。
 * 测试类 {@link DtoShapePinTest} 对登记簿里每一对调用它们；同一组判定也拿 {@link ShapeSamples} 里
 * 那些「错的」试，证明钉改坏了会红。判定只写在这里一处，测试类里不重复。
 * 类公开只为了 {@link #assertNoEntityInside(Object, Class)}（各模块的门面用例要用）；三枚钉的判定是包内可见。
 */
public final class DtoShapeChecks {

    private static final int WALK_LIMIT = 6;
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
