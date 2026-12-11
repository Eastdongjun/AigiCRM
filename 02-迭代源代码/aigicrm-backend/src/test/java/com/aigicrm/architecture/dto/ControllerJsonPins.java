package com.aigicrm.architecture.dto;

import com.aigicrm.common.Result;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 「控制器对外的 JSON」钉里每个控制器都要走的那几步（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。
 * 写在一个地方，各控制器的钉只留自己那几条断言——同一段辅助代码抄九遍，Sonar 会把重复行算进新代码。
 * JSON 一律按应用自己的配置写（{@link AppJson}），并且经文本往返：接口发出去的是文本。
 */
public final class ControllerJsonPins {

    private ControllerJsonPins() {
    }

    /** 响应里 data 的 JSON 树 = 这个对象按应用配置写出来的 JSON 树 */
    public static void assertDataIs(Object expected, MockMvc mockMvc, RequestBuilder request, String message) {
        assertEquals(AppJson.tree(expected), ControllerHttpSupport.data(mockMvc, request), message);
    }

    /** 同上，请求已经发过、手里有结果的时候用 */
    public static void assertDataIs(Object expected, MvcResult result, String message) {
        assertEquals(AppJson.tree(expected), json(result).get("data"), message);
    }

    /** 两个对象按应用配置写出来的 JSON 树相等 */
    public static void assertSameJson(Object expected, Object actual, String message) {
        assertEquals(AppJson.tree(expected), AppJson.tree(actual), message);
    }

    /** 一段 JSON 文本读成对象 */
    public static <T> T read(String json, Class<T> type) {
        return AppJson.mapper().readValue(json, type);
    }

    /** 一段 JSON 数组文本读成列表 */
    public static <T> List<T> readList(String json, Class<T> type) {
        return AppJson.mapper().readValue(json,
                AppJson.mapper().getTypeFactory().constructCollectionType(List.class, type));
    }

    /** 响应正文读成 JSON 树 */
    public static JsonNode json(MvcResult result) {
        return read(ControllerHttpSupport.text(result), JsonNode.class);
    }

    /** 带一段 JSON 请求体发出去 */
    public static MvcResult sendJson(MockMvc mockMvc, MockHttpServletRequestBuilder request, String body) {
        return ControllerHttpSupport.perform(mockMvc, request.contentType(MediaType.APPLICATION_JSON).content(body));
    }

    /** 取出服务实际收到的那一个对象。verification 里写 verify(服务).方法(captor.capture()) */
    public static <T> T received(Class<T> type, Consumer<ArgumentCaptor<T>> verification) {
        ArgumentCaptor<T> captor = ArgumentCaptor.forClass(type);
        verification.accept(captor);
        return captor.getValue();
    }

    /** 同上，服务收到的是一个列表 */
    @SuppressWarnings("unchecked")
    public static <T> List<T> receivedList(Consumer<ArgumentCaptor<List<T>>> verification) {
        ArgumentCaptor<List<T>> captor = ArgumentCaptor.forClass((Class<List<T>>) (Class<?>) List.class);
        verification.accept(captor);
        return captor.getValue();
    }

    /** 成功、不带数据：HTTP 200，响应和 Result.ok() 写出来的一样 */
    public static void assertEmptySuccess(MvcResult result, String message) {
        assertEquals(200, result.getResponse().getStatus(), message);
        assertSameJson(Result.ok(), json(result), message);
    }

    /** 被业务校验拒绝时的响应：HTTP 400、业务码 400、同一条文案 */
    public static void assertRejected(MvcResult result, String message) {
        assertEquals(400, result.getResponse().getStatus(), message);
        JsonNode body = json(result);
        assertEquals(400, body.get("code").asInt(), message);
        assertEquals(message, body.get("message").asString());
    }

    /** 被业务规则拒绝：HTTP 状态码和业务码都是 status，文案以这句开头（403 的文案后面会接一句权限中心的指引） */
    public static void assertRefused(MvcResult result, int status, String messageStart) {
        assertEquals(status, result.getResponse().getStatus(), messageStart);
        JsonNode body = json(result);
        assertEquals(status, body.get("code").asInt(), messageStart);
        assertTrue(body.get("message").asString().startsWith(messageStart),
                () -> "文案应以「" + messageStart + "」开头，实际: " + body.get("message").asString());
    }
}
