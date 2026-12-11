package com.aigicrm.common.engine;

import com.aigicrm.common.BusinessException;
import com.aigicrm.common.Result;
import com.aigicrm.common.engine.PermissionRuleEngine.RuleResult;
import com.aigicrm.security.SecurityUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.ByteArrayHttpMessageConverter;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.ResourceHttpMessageConverter;
import org.springframework.http.converter.ResourceRegionHttpMessageConverter;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.http.converter.support.AllEncompassingFormHttpMessageConverter;
import org.springframework.http.converter.yaml.MappingJackson2YamlHttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 响应字段过滤拦截器
 *
 * 根据规则引擎计算的 hiddenFields/visibleFields，
 * 在写 JSON 响应之前过滤掉无权限看到的字段。
 *
 * 用法：只需添加此 @ControllerAdvice，无需修改 Controller
 *
 * 【FIELD-FILTER-ADVICE-FIX-DELTA-20261211】过滤改在 JSON 树上做，树由应用对外发 JSON 用的那一个 JsonMapper 生成
 * （构造注入），所以日期时间是什么格式、null 发不发，都和不配规则的登录人拿到的一样。原来是用另一套默认配置的
 * Jackson 2 把对象转成 Map 再过滤：日期时间被写成数字数组，它又把所有集合里的每一项都当成对象再去转换，
 * 转不了就抛「响应数据处理异常」——登录人只要配了字段规则，带日期时间字段或标量列表的接口就全部报错。
 * 现在树上只有「对象」这一种节点按规则增删字段，数字、文字、日期时间、布尔、null 原样留着。
 */
@ControllerAdvice
public class FieldFilterAdvice implements ResponseBodyAdvice<Object> {

    /** 不发 JSON 的消息转换器：文件下载、导出的文件这类字节流，纯文本，表单。字段规则只管 JSON 里的字段，这些原样放行 */
    private static final List<Class<? extends HttpMessageConverter<?>>> PASS_THROUGH = List.of(
            ByteArrayHttpMessageConverter.class,
            StringHttpMessageConverter.class,
            ResourceHttpMessageConverter.class,
            ResourceRegionHttpMessageConverter.class,
            AllEncompassingFormHttpMessageConverter.class);

    /** YAML 是另一套 Jackson（2）写的：过滤好的 JSON 树按文本读进它那边，再交给它写。这里只读文本，不带任何格式设置 */
    private static final ObjectMapper YAML_READER = new ObjectMapper();

    /** 一个消息转换器写出来的正文，过滤器怎么处理 */
    public enum Treatment {
        /** JSON：按规则增删字段 */
        JSON,
        /** YAML：同样按规则增删字段 */
        YAML,
        /** 字节流、纯文本、表单：原样放行 */
        PASS_THROUGH,
        /** 认不出的：配了字段规则的登录人调到它写的接口时，宁可报错也不原样返回 */
        REFUSE
    }

    /** 应用对外发 JSON 用的那一个 */
    private final JsonMapper jsonMapper;

    public FieldFilterAdvice(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    @Override
    public boolean supports(MethodParameter returnType,
                            Class<? extends HttpMessageConverter<?>> converterType) {
        return true; // 对所有响应生效；发的是不是 JSON，由 beforeBodyWrite 按消息转换器分别处理
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType,
                                   MediaType selectedContentType,
                                   Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                   ServerHttpRequest request, ServerHttpResponse response) {

        // 未登录或无规则则不处理
        RuleResult ruleResult = SecurityUtils.getCurrentRuleResult();
        if (ruleResult == null) return body;
        if (body == null) return null;

        Set<String> hidden = ruleResult.getHiddenFields();
        Set<String> visible = ruleResult.getVisibleFields();

        // 无字段级规则则不处理
        if (hidden.isEmpty() && visible.isEmpty()) return body;

        Treatment treatment = treatment(selectedConverterType);
        if (treatment == Treatment.REFUSE) {
            throw rejected();
        }
        if (treatment == Treatment.PASS_THROUGH) {
            return body;
        }
        if (body instanceof Result<?> result) {
            return withFilteredData(result, treatment, hidden, visible);
        }
        return writtenAs(filtered(treeOf(body), hidden, visible), treatment);
    }

    /** 这个消息转换器写的正文，过滤器怎么处理。没有转换器类型（不经消息转换器、直接调用过滤器）按 JSON 算 */
    public static Treatment treatment(Class<?> converterType) {
        if (converterType == null || JacksonJsonHttpMessageConverter.class.isAssignableFrom(converterType)) {
            return Treatment.JSON;
        }
        if (MappingJackson2YamlHttpMessageConverter.class.isAssignableFrom(converterType)) {
            return Treatment.YAML;
        }
        boolean plain = PASS_THROUGH.stream().anyMatch(kind -> kind.isAssignableFrom(converterType));
        return plain ? Treatment.PASS_THROUGH : Treatment.REFUSE;
    }

    /** 站内响应几乎都是 Result{code,message,data}——必须在 data 内部过滤（只过滤顶层的话脱敏完全失效） */
    private Object withFilteredData(Result<?> result, Treatment treatment, Set<String> hidden, Set<String> visible) {
        Object data = result.getData();
        if (data != null) {
            @SuppressWarnings("unchecked")
            Result<Object> holder = (Result<Object>) result;
            holder.setData(writtenAs(filtered(treeOf(data), hidden, visible), treatment));
        }
        return result;
    }

    /** 交给消息转换器写出去的那份数据：发 JSON 就是这棵树；发 YAML 要换成那边那一套的树 */
    private Object writtenAs(JsonNode tree, Treatment treatment) {
        if (treatment != Treatment.YAML) {
            return tree;
        }
        try {
            return YAML_READER.readTree(jsonMapper.writeValueAsString(tree));
        } catch (RuntimeException | IOException e) {
            throw rejected();
        }
    }

    /** 数据 → JSON 树。控制器直接交出来的是树时复制一份再改，不在它身上就地删字段（同一个对象别处可能还在用） */
    private JsonNode treeOf(Object value) {
        if (value instanceof JsonNode node) {
            return node.deepCopy();
        }
        try {
            return jsonMapper.valueToTree(value);
        } catch (RuntimeException e) {
            throw rejected();
        }
    }

    /** 按规则增删字段，就地改这棵树。数组里的每个元素、对象里的每个子节点各走一遍，标量原样留着 */
    private static JsonNode filtered(JsonNode node, Set<String> hidden, Set<String> visible) {
        if (node instanceof ObjectNode object) {
            filterObject(object, hidden, visible);
        } else if (node instanceof ArrayNode array) {
            for (JsonNode item : array) {
                filtered(item, hidden, visible);
            }
        }
        return node;
    }

    /** 有明确可见列表时只留可见的，否则去掉隐藏的；之后每个子节点再各走一遍。
     *  分页包装（{records:[业务对象], total, size...}）例外：它自己的字段不动，只过滤 records 里的业务对象 */
    private static void filterObject(ObjectNode object, Set<String> hidden, Set<String> visible) {
        boolean pageWrapper = object.get("records") instanceof ArrayNode;
        if (!pageWrapper) {
            if (visible.isEmpty()) {
                object.remove(hidden);
            } else {
                object.retain(visible);
            }
        }
        for (Map.Entry<String, JsonNode> entry : object.properties()) {
            filtered(entry.getValue(), hidden, visible);
        }
    }

    // 【PR-01 N-08 2026-09-18 fail-closed】转换不了、认不出时不得原样返回 body（脱敏会被整体跳过，敏感字段裸奔）
    private static BusinessException rejected() {
        return new BusinessException(500, "响应数据处理异常");
    }
}
