package com.aigicrm.architecture.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Function;

/**
 * 钉自己灵不灵，拿这一组「对的」和「错的」试（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。
 * 结构照着要清的实体来：普通字段、一个 @JsonIgnore 字段、一个递归的子节点列表。
 * 每个「错的」对应一种真实会犯的错；{@link DtoShapePinTest} 断言三枚钉对它们都会红。
 */
final class ShapeSamples {

    private ShapeSamples() {
    }

    static DtoPair correct() {
        return DtoPair.of(Entity.class, Request.class, Response.class, ShapeSamples::toEntity, ShapeSamples::toResponse);
    }

    /** Response 少一个字段 */
    static DtoPair responseMissingField() {
        return DtoPair.of(Entity.class, Request.class, ResponseWithoutCount.class, ShapeSamples::toEntity,
                ShapeSamples::toResponseWithoutCount);
    }

    /** Response 多一个字段 */
    static DtoPair responseWithExtraField() {
        return DtoPair.of(Entity.class, Request.class, ResponseWithNote.class, ShapeSamples::toEntity,
                ShapeSamples::toResponseWithNote);
    }

    /** Response 里一个字段的类型变了：JSON 里数字长得一样，只有字段对账钉看得出来 */
    static DtoPair responseFieldTypeChanged() {
        return DtoPair.of(Entity.class, Request.class, ResponseCountIsLong.class, ShapeSamples::toEntity,
                ShapeSamples::toResponseCountIsLong);
    }

    /** Response 里一个字段抄错了来源 */
    static DtoPair responseCopiedFromWrongField() {
        return DtoPair.of(Entity.class, Request.class, Response.class, ShapeSamples::toEntity, entity -> {
            Response response = toResponse(entity);
            response.setCount(entity.getAge());
            return response;
        });
    }

    /** 子节点列表没转：类型名换了，里面放的还是实体 */
    static DtoPair childrenNotConverted() {
        return DtoPair.of(Entity.class, Request.class, Response.class, ShapeSamples::toEntity, entity -> {
            Response response = toResponse(entity);
            response.setChildren(unchanged(entity.getChildren()));
            return response;
        });
    }

    /** 子节点列表丢了 */
    static DtoPair childrenDropped() {
        return DtoPair.of(Entity.class, Request.class, Response.class, ShapeSamples::toEntity, entity -> {
            Response response = toResponse(entity);
            response.setChildren(null);
            return response;
        });
    }

    /** null 进来会炸（改之前这个位置传 null 出去的就是 null） */
    static DtoPair nullNotSafe() {
        return DtoPair.of(Entity.class, Request.class, Response.class, ShapeSamples::toEntity, entity -> {
            Long id = entity.getId();
            Response response = toResponse(entity);
            response.setId(id);
            return response;
        });
    }

    /** 实体上标了 @JsonIgnore 的字段，Response 上忘了标，发了出去 */
    static DtoPair responseExposesIgnoredField() {
        return DtoPair.of(Entity.class, Request.class, ResponseSecretExposed.class, ShapeSamples::toEntity,
                ShapeSamples::toResponseSecretExposed);
    }

    /** Request 少一个字段 */
    static DtoPair requestMissingField() {
        return DtoPair.of(Entity.class, RequestWithoutName.class, Response.class, ShapeSamples::toEntityFromIncompleteRequest,
                ShapeSamples::toResponse);
    }

    /** Request 转成实体时一个字段抄错了来源 */
    static DtoPair requestCopiedFromWrongField() {
        return DtoPair.of(Entity.class, Request.class, Response.class, request -> {
            Entity entity = toEntity(request);
            entity.setCount(request.getAge());
            return entity;
        }, ShapeSamples::toResponse);
    }

    static Entity toEntity(Request request) {
        if (request == null) {
            return null;
        }
        Entity entity = new Entity();
        BeanUtils.copyProperties(request, entity);
        entity.setChildren(each(request.getChildren(), ShapeSamples::toEntity));
        return entity;
    }

    static Response toResponse(Entity entity) {
        if (entity == null) {
            return null;
        }
        Response response = new Response();
        BeanUtils.copyProperties(entity, response);
        response.setChildren(each(entity.getChildren(), ShapeSamples::toResponse));
        return response;
    }

    private static ResponseWithoutCount toResponseWithoutCount(Entity entity) {
        ResponseWithoutCount response = new ResponseWithoutCount();
        BeanUtils.copyProperties(entity, response);
        response.setChildren(each(entity.getChildren(), ShapeSamples::toResponse));
        return response;
    }

    private static ResponseWithNote toResponseWithNote(Entity entity) {
        ResponseWithNote response = new ResponseWithNote();
        BeanUtils.copyProperties(entity, response);
        response.setChildren(each(entity.getChildren(), ShapeSamples::toResponseWithNote));
        return response;
    }

    private static ResponseCountIsLong toResponseCountIsLong(Entity entity) {
        ResponseCountIsLong response = new ResponseCountIsLong();
        BeanUtils.copyProperties(entity, response);
        response.setCount(entity.getCount() == null ? null : entity.getCount().longValue());
        response.setChildren(each(entity.getChildren(), ShapeSamples::toResponseCountIsLong));
        return response;
    }

    private static ResponseSecretExposed toResponseSecretExposed(Entity entity) {
        ResponseSecretExposed response = new ResponseSecretExposed();
        BeanUtils.copyProperties(entity, response);
        response.setChildren(each(entity.getChildren(), ShapeSamples::toResponseSecretExposed));
        return response;
    }

    private static Entity toEntityFromIncompleteRequest(RequestWithoutName request) {
        Entity entity = new Entity();
        BeanUtils.copyProperties(request, entity);
        entity.setChildren(each(request.getChildren(), ShapeSamples::toEntity));
        return entity;
    }

    /** 子节点逐个转；原来是 null 就还是 null */
    private static <S, T> List<T> each(List<S> source, Function<S, T> convert) {
        if (source == null) {
            return null;
        }
        return source.stream().map(convert).toList();
    }

    @SuppressWarnings("unchecked")
    private static <T> List<T> unchanged(List<Entity> source) {
        return (List<T>) source;
    }

    @Data
    static class Entity {
        private Long id;
        private String name;
        private Integer count;
        private Integer age;
        private LocalDateTime at;
        @JsonIgnore
        private String secret;
        private List<Entity> children;
    }

    @Data
    static class Request {
        private Long id;
        private String name;
        private Integer count;
        private Integer age;
        private LocalDateTime at;
        @JsonIgnore
        private String secret;
        private List<Request> children;
    }

    @Data
    static class Response {
        private Long id;
        private String name;
        private Integer count;
        private Integer age;
        private LocalDateTime at;
        @JsonIgnore
        private String secret;
        private List<Response> children;
    }

    @Data
    static class ResponseWithoutCount {
        private Long id;
        private String name;
        private Integer age;
        private LocalDateTime at;
        @JsonIgnore
        private String secret;
        private List<Response> children;
    }

    @Data
    static class ResponseWithNote {
        private Long id;
        private String name;
        private Integer count;
        private Integer age;
        private LocalDateTime at;
        @JsonIgnore
        private String secret;
        private List<ResponseWithNote> children;
        private String note;
    }

    @Data
    static class ResponseCountIsLong {
        private Long id;
        private String name;
        private Long count;
        private Integer age;
        private LocalDateTime at;
        @JsonIgnore
        private String secret;
        private List<ResponseCountIsLong> children;
    }

    @Data
    static class ResponseSecretExposed {
        private Long id;
        private String name;
        private Integer count;
        private Integer age;
        private LocalDateTime at;
        private String secret;
        private List<ResponseSecretExposed> children;
    }

    @Data
    static class RequestWithoutName {
        private Long id;
        private Integer count;
        private Integer age;
        private LocalDateTime at;
        @JsonIgnore
        private String secret;
        private List<Request> children;
    }
}
