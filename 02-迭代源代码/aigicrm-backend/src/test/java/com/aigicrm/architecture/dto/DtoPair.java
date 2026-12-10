package com.aigicrm.architecture.dto;

import java.util.Objects;
import java.util.function.Function;

/**
 * 一对「实体 ↔ Request / Response」的登记（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。
 * 每清掉一个控制器，就在 {@link DtoPairs} 里登记一行，三枚钉逐行跑。
 * request / toEntity 都填 null 表示这个实体只做出参；response / toResponse 都填 null 表示只做入参。
 */
public final class DtoPair {

    private final Class<?> entity;
    private final Class<?> request;
    private final Class<?> response;
    private final Function<Object, Object> toEntity;
    private final Function<Object, Object> toResponse;

    private DtoPair(Class<?> entity, Class<?> request, Class<?> response,
                    Function<Object, Object> toEntity, Function<Object, Object> toResponse) {
        this.entity = Objects.requireNonNull(entity, "entity");
        this.request = request;
        this.response = response;
        this.toEntity = toEntity;
        this.toResponse = toResponse;
        if ((request == null) != (toEntity == null) || (response == null) != (toResponse == null)) {
            throw new IllegalArgumentException("类和转换方法要成对给出: " + entity.getName());
        }
    }

    public static <E, Q, R> DtoPair of(Class<E> entity, Class<Q> request, Class<R> response,
                                       Function<Q, E> toEntity, Function<E, R> toResponse) {
        return new DtoPair(entity, request, response, widen(toEntity), widen(toResponse));
    }

    /** 调用方按各自的类型写转换方法（可以直接用方法引用）；类型擦除只在这里做一次 */
    @SuppressWarnings("unchecked")
    private static <A, B> Function<Object, Object> widen(Function<A, B> function) {
        return function == null ? null : input -> function.apply((A) input);
    }

    Class<?> entity() {
        return entity;
    }

    Class<?> request() {
        return request;
    }

    Class<?> response() {
        return response;
    }

    Function<Object, Object> toEntity() {
        return toEntity;
    }

    Function<Object, Object> toResponse() {
        return toResponse;
    }

    @Override
    public String toString() {
        StringBuilder text = new StringBuilder(entity.getSimpleName());
        if (request != null) {
            text.append(" ← ").append(request.getSimpleName());
        }
        if (response != null) {
            text.append(" → ").append(response.getSimpleName());
        }
        return text.toString();
    }
}
