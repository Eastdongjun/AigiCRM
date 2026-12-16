package com.aigicrm.architecture;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 【TEST-GAP-PC-DEFECTS-DELTA-20261216 ⑤-6】可重现构建的钉：同一个提交打出来的 jar 要一模一样。
 *
 * <p>Spring Boot 的父 pom 已经把各插件配好了，只差 pom 里写上 {@code project.build.outputTimestamp}。
 * 没有它，包里每个条目的时间都是打包那一刻——2026-12-16 实测：同一份代码（工作区干净）连打两次包，
 * 大小相同、条目相同、内容逐条相同，只有 830 个条目的时间不同，sha256 就不一样。写上之后两次的 sha256 相同。</p>
 *
 * <p>这里只钉「属性在、而且是个能解析的时间点」。「连打两次比指纹」本身太慢，不进单测，做法见变更单。</p>
 */
class BuildOutputTimestampPinTest {

    private static final Pattern PROPERTY = Pattern.compile("<project\\.build\\.outputTimestamp>([^<]+)</project\\.build\\.outputTimestamp>");

    @Test
    void pom_declaresAFixedBuildTimestamp_soTheSameSourceBuildsTheSameJar() throws Exception {
        Path pom = Path.of("pom.xml");
        assertTrue(Files.exists(pom), "单测的工作目录应是后端模块的根目录（找不到 pom.xml）");
        Matcher matcher = PROPERTY.matcher(Files.readString(pom));

        assertTrue(matcher.find(), "pom.xml 里要写 project.build.outputTimestamp（固定值）：没有它，同一份代码打两次包指纹不一样");
        assertDoesNotThrow(() -> Instant.parse(matcher.group(1).trim()),
                "值要是 ISO-8601 的 UTC 时间点（如 2026-12-16T14:20:51Z），Maven 才认；实际: " + matcher.group(1));
    }
}
