package com.aigicrm.it;

import com.aigicrm.common.engine.FieldFilterAdvice;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.http.converter.xml.Jaxb2RootElementHttpMessageConverter;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerAdapter;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 【FIELD-FILTER-ADVICE-FIX-DELTA-20261211】响应字段过滤器认得应用登记的每一个消息转换器——环境钉。
 *
 * <p>{@link FieldFilterAdvice} 是按「选中的消息转换器是哪一个」决定怎么处理正文的（{@code FieldFilterAdvice.treatment}）。
 * 这里钉两件事：</p>
 * <ul>
 *   <li>应用登记的消息转换器就是清单里这 9 个、就是这个顺序。以后多一个、少一个、换顺序，这里就红——
 *       新来的要先在过滤器里归类，再改这份清单。认不出的转换器，配了字段规则的登录人调到它写的接口时会被拒；</li>
 *   <li>发 JSON 的转换器用的就是应用的那一个 {@code JsonMapper}，也就是过滤器生成树用的那一个
 *       （否则过滤后的日期时间格式、字段顺序会和别的响应对不上）。</li>
 * </ul>
 *
 * <p>过滤器对各类转换器、各种形状的数据怎么处理，见 {@link FieldFilterAdviceIT} 和单元用例 {@code FieldFilterAdviceTest}。</p>
 */
class FieldFilterConvertersIT extends AbstractRealDbIT {

    /** 应用登记的消息转换器，按登记顺序（2026-12-11 实测） */
    private static final List<String> REGISTERED = List.of(
            "org.springframework.data.web.ProjectingJacksonHttpMessageConverter",
            "org.springframework.http.converter.ByteArrayHttpMessageConverter",
            "org.springframework.http.converter.StringHttpMessageConverter",
            "org.springframework.http.converter.ResourceHttpMessageConverter",
            "org.springframework.http.converter.ResourceRegionHttpMessageConverter",
            "org.springframework.http.converter.support.AllEncompassingFormHttpMessageConverter",
            "org.springframework.http.converter.json.JacksonJsonHttpMessageConverter",
            "org.springframework.http.converter.yaml.MappingJackson2YamlHttpMessageConverter",
            "org.springframework.http.converter.xml.Jaxb2RootElementHttpMessageConverter");

    @Test
    void theMessageConvertersRegisteredInTheApplication_areExactlyTheOnesTheFilterKnows() {
        List<HttpMessageConverter<?>> converters =
                applicationContext.getBean(RequestMappingHandlerAdapter.class).getMessageConverters();
        List<String> registered = converters.stream().map(converter -> converter.getClass().getName()).toList();
        assertEquals(REGISTERED, registered,
                "应用登记的消息转换器和这份清单对不上：新来的先在 FieldFilterAdvice.treatment 里归类，再改这份清单");

        // XML 那个只写带 JAXB 注解的类型，应用的出参里一个都没有，选不到它；真选到了，配了字段规则的人会被拒
        for (HttpMessageConverter<?> converter : converters) {
            boolean xml = converter instanceof Jaxb2RootElementHttpMessageConverter;
            boolean known = FieldFilterAdvice.treatment(converter.getClass()) != FieldFilterAdvice.Treatment.REFUSE;
            assertTrue(known || xml, () -> "过滤器认不出这个转换器: " + converter.getClass().getName());
        }

        JsonMapper theOne = applicationContext.getBean(JsonMapper.class);
        for (HttpMessageConverter<?> converter : converters) {
            if (converter instanceof JacksonJsonHttpMessageConverter writing) {
                assertEquals(theOne, writing.getMapper(), "发 JSON 的转换器用的就是过滤器生成树用的那一个: "
                        + converter.getClass().getSimpleName());
            }
        }
    }
}
