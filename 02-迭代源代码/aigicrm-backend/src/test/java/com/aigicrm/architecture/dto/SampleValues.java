package com.aigicrm.architecture.dto;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;

/**
 * 给对象每个字段填上互不相同的样例值（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 的钉底座）。
 * 值按「字段在对象里的位置」算，位置不同值就不同：转换时把两个字段的来源弄反、抄错，序列化出来就对不上。
 * 遇到不认识的字段类型直接报错并列出是哪个字段——要支持新类型就来这里加，不要悄悄留空。
 * 唯一的例外是嵌套到了上限的对象型字段，留 null（递归类型如 children 不能无限展开）。
 */
public final class SampleValues {

    /** 对象嵌套最多几层，根是第 0 层 */
    static final int MAX_DEPTH = 2;

    private static final Object UNFILLED = new Object();
    private static final Object TOO_DEEP = new Object();
    private static final List<String> JDK_PACKAGES = List.of("java.", "javax.", "jakarta.", "com.fasterxml.", "tools.jackson.");

    private static final Map<Class<?>, IntFunction<Object>> SIMPLE = simpleValues();

    private SampleValues() {
    }

    /** 一个每个字段都有值的对象 */
    public static <T> T fill(Class<T> type) {
        return type.cast(bean(type, 0, 1));
    }

    /** 一个刚 new 出来、字段全是默认值的对象 */
    public static <T> T empty(Class<T> type) {
        return type.cast(newInstance(type));
    }

    private static Map<Class<?>, IntFunction<Object>> simpleValues() {
        Map<Class<?>, IntFunction<Object>> m = new HashMap<>();
        m.put(String.class, i -> "样本" + i);
        m.put(Object.class, i -> "样本" + i);
        m.put(Integer.class, i -> i);
        m.put(int.class, i -> i);
        m.put(Long.class, i -> 1000L + i);
        m.put(long.class, i -> 1000L + i);
        m.put(Short.class, i -> (short) (i % 30000));
        m.put(short.class, i -> (short) (i % 30000));
        m.put(Byte.class, i -> (byte) (i % 100));
        m.put(byte.class, i -> (byte) (i % 100));
        m.put(Boolean.class, i -> i % 2 == 0);
        m.put(boolean.class, i -> i % 2 == 0);
        m.put(Double.class, i -> i + 0.5d);
        m.put(double.class, i -> i + 0.5d);
        m.put(Float.class, i -> i + 0.25f);
        m.put(float.class, i -> i + 0.25f);
        m.put(Character.class, i -> (char) ('A' + i % 26));
        m.put(char.class, i -> (char) ('A' + i % 26));
        m.put(BigDecimal.class, i -> BigDecimal.valueOf(i + 1, 2));
        m.put(BigInteger.class, BigInteger::valueOf);
        m.put(LocalDateTime.class, i -> LocalDateTime.of(2026, 12, 10, 8, 30, i % 60, i % 1_000_000_000));
        m.put(LocalDate.class, i -> LocalDate.of(2026, 1 + i % 12, 1 + i % 28));
        m.put(LocalTime.class, i -> LocalTime.of(8, i % 60, i % 60));
        m.put(Instant.class, i -> Instant.ofEpochSecond(1_700_000_000L + i));
        m.put(Date.class, i -> new Date(1_700_000_000_000L + i * 60_000L));
        return Map.copyOf(m);
    }

    /** 造一个填满的对象。index 是这个对象的位置号，各字段的值由它和字段序号算出来 */
    private static Object bean(Class<?> type, int depth, int index) {
        Object target = newInstance(type);
        Field[] fields = type.getDeclaredFields();
        List<String> unfilled = new ArrayList<>();
        for (int i = 0; i < fields.length; i++) {
            Field field = fields[i];
            if (Modifier.isStatic(field.getModifiers()) || field.isSynthetic()) {
                continue;
            }
            Object value = value(field.getType(), field.getGenericType(), index * 31 + i, depth);
            if (value == UNFILLED) {
                unfilled.add(field.getName() + ": " + field.getGenericType().getTypeName());
                continue;
            }
            set(field, target, value == TOO_DEEP ? null : value);
        }
        if (!unfilled.isEmpty()) {
            throw new IllegalStateException(type.getName() + " 里有填不了的字段: " + String.join("; ", unfilled));
        }
        return target;
    }

    private static Object value(Class<?> raw, Type generic, int index, int depth) {
        IntFunction<Object> simple = SIMPLE.get(raw);
        if (simple != null) {
            return simple.apply(index);
        }
        if (raw.isEnum()) {
            Object[] constants = raw.getEnumConstants();
            return constants[index % constants.length];
        }
        if (raw.isArray()) {
            Class<?> component = raw.getComponentType();
            Object element = value(component, component, index, depth);
            if (element == UNFILLED) {
                return UNFILLED;
            }
            if (element == TOO_DEEP) {
                return Array.newInstance(component, 0);
            }
            Object array = Array.newInstance(component, 1);
            Array.set(array, 0, element);
            return array;
        }
        if (Collection.class.isAssignableFrom(raw)) {
            return collection(raw, generic, index, depth);
        }
        if (Map.class.isAssignableFrom(raw)) {
            return map(generic, index, depth);
        }
        return plainObject(raw, depth, index);
    }

    private static Object collection(Class<?> raw, Type generic, int index, int depth) {
        Class<?> element = argument(generic, 0);
        if (element == null) {
            return UNFILLED;
        }
        Object item = value(element, element, index, depth);
        if (item == UNFILLED) {
            return UNFILLED;
        }
        Collection<Object> items = Set.class.isAssignableFrom(raw) ? new HashSet<>() : new ArrayList<>();
        // 嵌套到了上限：给空集合，不放 null 元素进去
        if (item != TOO_DEEP) {
            items.add(item);
        }
        return items;
    }

    private static Object map(Type generic, int index, int depth) {
        Class<?> key = argument(generic, 0);
        Class<?> valueType = argument(generic, 1);
        if (key == null || valueType == null) {
            return UNFILLED;
        }
        Object key1 = value(key, key, index, depth);
        Object value1 = value(valueType, valueType, index + 1, depth);
        if (key1 == UNFILLED || value1 == UNFILLED) {
            return UNFILLED;
        }
        Map<Object, Object> result = new LinkedHashMap<>();
        result.put(key1, value1 == TOO_DEEP ? null : value1);
        return result;
    }

    /** 其它类型都当「对象」：得有公开或非公开的无参构造；JDK 和框架自带的类型不往里钻 */
    private static Object plainObject(Class<?> raw, int depth, int index) {
        String name = raw.getName();
        boolean fromJdkOrFramework = JDK_PACKAGES.stream().anyMatch(name::startsWith);
        boolean constructible = !raw.isInterface() && !Modifier.isAbstract(raw.getModifiers())
                && !fromJdkOrFramework && hasNoArgConstructor(raw);
        if (!constructible) {
            return UNFILLED;
        }
        return depth >= MAX_DEPTH ? TOO_DEEP : bean(raw, depth + 1, index);
    }

    /** 泛型里第 pos 个类型参数；不是泛型或者拿不到具体类，返回 null */
    private static Class<?> argument(Type generic, int pos) {
        if (!(generic instanceof ParameterizedType parameterized)
                || parameterized.getActualTypeArguments().length <= pos
                || !(parameterized.getActualTypeArguments()[pos] instanceof Class<?> argument)) {
            return null;
        }
        return argument;
    }

    private static boolean hasNoArgConstructor(Class<?> type) {
        try {
            type.getDeclaredConstructor();
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private static Object newInstance(Class<?> type) {
        try {
            Constructor<?> constructor = type.getDeclaredConstructor();
            constructor.setAccessible(true);
            return constructor.newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("造不出 " + type.getName() + " 的实例", e);
        }
    }

    private static void set(Field field, Object target, Object value) {
        try {
            field.setAccessible(true);
            field.set(target, value);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("给 " + field + " 赋值失败", e);
        }
    }
}
