package com.aigicrm.module.system.service;

import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.system.entity.SysLog;
import com.aigicrm.module.system.mapper.SysLogMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 登录日志那一行怎么写（2026-12-09 从 AuthController 原样搬来，解析规则没有改）。
 *
 * <p>浏览器与系统的写法钉的是现状：安卓浏览器的标识里同时带 Linux，记成「Linux」；iPhone 的标识里带
 * 「like Mac OS X」，记成「macOS」。这两条是搬之前就有的样子，这里如实钉住，要改另说。</p>
 */
@ExtendWith(MockitoExtension.class)
class SysLogServiceLoginLogTest {

    @Mock private SysLogMapper logMapper;
    @Mock private OrgScopeResolver scopeResolver;

    @ParameterizedTest(name = "[{index}] {1}")
    @MethodSource("userAgents")
    void describesTheBrowserAndTheSystemFromTheUserAgent(String userAgent, String expectedDetail) {
        new SysLogService(logMapper, scopeResolver).recordLogin("dongjun", "203.0.113.9", userAgent);

        ArgumentCaptor<SysLog> captor = ArgumentCaptor.forClass(SysLog.class);
        verify(logMapper).insert(captor.capture());
        SysLog row = captor.getValue();
        assertEquals("dongjun", row.getUsername());
        assertEquals("登录", row.getModule());
        assertEquals("登录", row.getAction());
        assertEquals(expectedDetail, row.getDetail());
        assertEquals("203.0.113.9", row.getIp());
    }

    static Stream<Arguments> userAgents() {
        return Stream.of(
                Arguments.of(null, "Unknown"),
                Arguments.of("curl/8.4.0", "Unknown / Unknown"),
                Arguments.of("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) "
                        + "Chrome/130.0.0.0 Safari/537.36", "Chrome / Windows"),
                Arguments.of("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) "
                        + "Chrome/130.0.0.0 Safari/537.36 Edg/130.0.0.0", "Edge / Windows"),
                Arguments.of("Mozilla/5.0 (X11; Linux x86_64; rv:131.0) Gecko/20100101 Firefox/131.0",
                        "Firefox / Linux"),
                Arguments.of("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) "
                        + "Version/18.0 Safari/605.1.15", "Safari / macOS"),
                // 现状：安卓浏览器的标识里带 Linux，按先后顺序先记成 Linux
                Arguments.of("Mozilla/5.0 (Linux; Android 14; K) AppleWebKit/537.36 (KHTML, like Gecko) "
                        + "Chrome/130.0.0.0 Mobile Safari/537.36", "Chrome / Linux"),
                // 现状：iPhone 的标识里带「like Mac OS X」，先记成 macOS
                Arguments.of("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 "
                        + "(KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1", "Safari / macOS"),
                // 不带 Linux 的安卓、不带 Mac OS 的 iOS 才会落到各自的名字上
                Arguments.of("AIGICRM-MiniProgram/1.0 (Android 14)", "Unknown / Android"),
                Arguments.of("AIGICRM-MiniProgram/1.0 (iOS 17)", "Unknown / iOS"));
    }

    @Test
    void aFailedWriteIsSwallowedHereSoTheCallerNeedNotGuardIt() {
        when(logMapper.insert(any(SysLog.class))).thenThrow(new IllegalStateException("库不可用"));
        SysLogService service = new SysLogService(logMapper, scopeResolver);

        // 这里不抛，用例就是过的；写库确实试过了
        service.recordLogin("dongjun", "203.0.113.9", null);

        verify(logMapper).insert(any(SysLog.class));
    }
}
