package com.aigicrm.architecture.dto;

import com.aigicrm.common.GlobalExceptionHandler;
import com.aigicrm.security.PermissionHintService;
import com.aigicrm.security.SecurityAuditService;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.ResourceHttpMessageConverter;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.JsonNode;

import java.io.UnsupportedEncodingException;
import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.mock;

/**
 * 给「控制器对外的 JSON」钉搭一个最小的接口调用环境（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。
 * <ul>
 *   <li>控制器按构造函数组装：给了替身的参数用替身；名字以 Facade 结尾的类按它自己的构造函数递归组装；
 *       其余没给替身的（服务之类）自动挂替身。</li>
 *   <li>JSON 用应用自己的消息转换器（{@link AppJson}）。</li>
 *   <li>异常按应用自己的 {@link GlobalExceptionHandler} 变成响应。</li>
 * </ul>
 * 这样同一份钉在控制器搬之前（直接依赖服务）和搬之后（依赖门面）都能原样跑，一个字不用改。
 */
public final class ControllerHttpSupport {

    private static final String FACADE_SUFFIX = "Facade";

    private ControllerHttpSupport() {
    }

    /** 组装一个控制器。doubles：参数类型 → 给它用的替身（没给的按上面的规矩自动挂） */
    public static <T> T build(Class<T> controllerType, Map<Class<?>, Object> doubles) {
        return assemble(controllerType, new HashMap<>(doubles));
    }

    public static MockMvc mockMvc(Class<?> controllerType, Map<Class<?>, Object> doubles) {
        return mockMvc((Object) build(controllerType, doubles));
    }

    /** 给一个已经组装好的控制器搭环境（要先往它身上设字段的时候用） */
    public static MockMvc mockMvc(Object controller) {
        return mockMvc(controller, new HttpMessageConverter<?>[0]);
    }

    /** 同上，另外再挂几个消息转换器（接口要发文件的时候用：资源、字节数组） */
    public static MockMvc mockMvc(Object controller, HttpMessageConverter<?>... extraConverters) {
        List<HttpMessageConverter<?>> converters = new ArrayList<>();
        converters.add(new StringHttpMessageConverter(StandardCharsets.UTF_8));
        converters.add(AppJson.converter());
        converters.addAll(Arrays.asList(extraConverters));
        return MockMvcBuilders.standaloneSetup(controller)
                .setMessageConverters(converters.toArray(new HttpMessageConverter<?>[0]))
                .setControllerAdvice(
                        new GlobalExceptionHandler(mock(PermissionHintService.class), mock(SecurityAuditService.class)))
                .build();
    }

    /** 发请求，返回整个结果（看状态码、头用它） */
    public static MvcResult perform(MockMvc mvc, RequestBuilder request) {
        try {
            return mvc.perform(request).andReturn();
        } catch (Exception e) {
            throw new IllegalStateException("请求没发出去", e);
        }
    }

    /** 发请求，取响应体的 JSON 树 */
    public static JsonNode body(MockMvc mvc, RequestBuilder request) {
        return AppJson.mapper().readValue(text(perform(mvc, request)), JsonNode.class);
    }

    /** 发请求，取响应里 data 的 JSON 树 */
    public static JsonNode data(MockMvc mvc, RequestBuilder request) {
        return body(mvc, request).get("data");
    }

    /** 发请求，取响应体文本（按 UTF-8 读） */
    public static String text(MvcResult result) {
        try {
            return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException("读不出响应体", e);
        }
    }

    private static <T> T assemble(Class<T> type, Map<Class<?>, Object> doubles) {
        Constructor<?>[] constructors = type.getDeclaredConstructors();
        if (constructors.length != 1) {
            throw new IllegalStateException(type.getSimpleName() + " 的构造函数不是恰好一个（"
                    + constructors.length + " 个），这里组装不了");
        }
        Class<?>[] parameterTypes = constructors[0].getParameterTypes();
        Object[] arguments = new Object[parameterTypes.length];
        for (int i = 0; i < parameterTypes.length; i++) {
            arguments[i] = argument(parameterTypes[i], doubles);
        }
        try {
            constructors[0].setAccessible(true);
            return type.cast(constructors[0].newInstance(arguments));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("组装不了 " + type.getName(), e);
        }
    }

    private static Object argument(Class<?> type, Map<Class<?>, Object> doubles) {
        if (doubles.containsKey(type)) {
            return doubles.get(type);
        }
        if (type.getSimpleName().endsWith(FACADE_SUFFIX)) {
            return assemble(type, doubles);
        }
        Object created = mock(type);
        doubles.put(type, created);
        return created;
    }
}
