package com.aigicrm.architecture.dto;

import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.yaml.snakeyaml.Yaml;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * 钉里用的 JSON 序列化：取应用自己的配置，不另抄一份。
 * 配置来自 src/main/resources/application.yml 的 spring.jackson 段，经 Spring Boot 的 JacksonAutoConfiguration
 * 生成 JsonMapper——应用对外发 JSON 用的就是这一套。
 * 按文件读主配置，是因为测试资源里另有一份 application.yml 会盖住它。
 * （CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 的钉底座）
 */
public final class AppJson {

    private static final Path MAIN_YML = Path.of("src/main/resources/application.yml");
    private static final String PREFIX = "spring.jackson.";
    private static final String SOURCE_NAME = "main-application-yml-jackson";

    private static JsonMapper mapper;

    private AppJson() {
    }

    public static JsonMapper mapper() {
        if (mapper == null) {
            mapper = build();
        }
        return mapper;
    }

    /**
     * 对象 → JSON 树；传 null 得到的是「值为 null」的节点。
     * 经文本往返一次：接口发出去的是文本，解析回来的数字节点类型和直接从对象生成的不同（1031 一个是整型、一个是长整型），
     * 不往返的话「应该发的」和「实际发的」文本一样也比不相等。
     */
    public static JsonNode tree(Object value) {
        return mapper().readValue(text(value), JsonNode.class);
    }

    public static String text(Object value) {
        return mapper().writeValueAsString(value);
    }

    /** 应用对外发 JSON 用的那个消息转换器 */
    public static JacksonJsonHttpMessageConverter converter() {
        return new JacksonJsonHttpMessageConverter(mapper());
    }

    private static JsonMapper build() {
        Map<String, Object> settings = jacksonSettings();
        try (AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext()) {
            if (!settings.isEmpty()) {
                ctx.getEnvironment().getPropertySources()
                        .addFirst(new MapPropertySource(SOURCE_NAME, settings));
            }
            ctx.register(JsonOnly.class);
            ctx.refresh();
            return ctx.getBean(JsonMapper.class);
        }
    }

    /** 主配置第一个文档里 spring.jackson 段，摊平成 spring.jackson.xxx 形式 */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> jacksonSettings() {
        try (InputStream in = Files.newInputStream(MAIN_YML)) {
            Map<String, Object> root = (Map<String, Object>) new Yaml().loadAll(in).iterator().next();
            Map<String, Object> spring = (Map<String, Object>) root.get("spring");
            Object raw = spring == null ? null : spring.get("jackson");
            Map<String, Object> section = raw == null ? Map.of() : (Map<String, Object>) raw;
            Map<String, Object> flat = new HashMap<>();
            for (Map.Entry<String, Object> entry : section.entrySet()) {
                flat.put(PREFIX + entry.getKey(), String.valueOf(entry.getValue()));
            }
            return flat;
        } catch (IOException e) {
            throw new IllegalStateException("读不到主配置 " + MAIN_YML.toAbsolutePath(), e);
        }
    }

    /** 只装配 Jackson 这一项自动配置。故意不标 @Configuration：免得被别的测试的组件扫描捎带进去 */
    @ImportAutoConfiguration(JacksonAutoConfiguration.class)
    static class JsonOnly {
    }
}
