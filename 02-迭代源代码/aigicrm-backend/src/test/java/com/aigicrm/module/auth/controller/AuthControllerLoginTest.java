package com.aigicrm.module.auth.controller;

import com.aigicrm.common.Result;
import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.auth.dto.LoginRequest;
import com.aigicrm.module.auth.dto.LoginResponse;
import com.aigicrm.module.auth.service.AuthService;
import com.aigicrm.module.system.entity.SysLog;
import com.aigicrm.module.system.mapper.SysLogMapper;
import com.aigicrm.module.system.service.SysLogService;
import com.aigicrm.security.SecurityAuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 登录接口写登录日志的行为。写日志这一步 2026-12-09 从控制器原样搬进 SysLogService；
 * 这里让真的 SysLogService 接上 Mapper 替身，所以在搬之前和搬之后，下面这些断言一个字不用改：
 * 登录成功后写一行日志（谁、从哪个可信 IP、用什么浏览器和系统），写不进去也不影响登录。
 */
@ExtendWith(MockitoExtension.class)
class AuthControllerLoginTest {

    /** 不在可信代理网段里的直连 IP */
    private static final String DIRECT_IP = "203.0.113.9";
    private static final String WINDOWS_CHROME = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36";

    @Mock private AuthService authService;
    @Mock private SysLogMapper logMapper;
    @Mock private OrgScopeResolver scopeResolver;
    @Mock private SecurityAuditService securityAudit;

    private AuthController controller;

    @BeforeEach
    void setUp() {
        controller = new AuthController(authService, new SysLogService(logMapper, scopeResolver), securityAudit);
    }

    @Test
    void loginWritesOneLogRowWithWhoFromWhereAndWithWhat() {
        LoginRequest request = request("dongjun");
        LoginResponse response = new LoginResponse();
        response.setToken("token");
        when(authService.login(request, DIRECT_IP)).thenReturn(response);
        MockHttpServletRequest httpRequest = new MockHttpServletRequest();
        httpRequest.setRemoteAddr(DIRECT_IP);
        httpRequest.addHeader("User-Agent", WINDOWS_CHROME);

        Result<LoginResponse> result = controller.login(request, httpRequest);

        assertSame(response, result.getData());
        ArgumentCaptor<SysLog> captor = ArgumentCaptor.forClass(SysLog.class);
        verify(logMapper).insert(captor.capture());
        SysLog row = captor.getValue();
        assertEquals("dongjun", row.getUsername());
        assertEquals("登录", row.getModule());
        assertEquals("登录", row.getAction());
        assertEquals("Chrome / Windows", row.getDetail());
        assertEquals(DIRECT_IP, row.getIp());
        assertNull(row.getUserId(), "登录时还没有登录态，日志行不记操作人编号");
    }

    @Test
    void withoutAUserAgentTheLogSaysUnknown() {
        LoginRequest request = request("dongjun");
        when(authService.login(request, DIRECT_IP)).thenReturn(new LoginResponse());
        MockHttpServletRequest httpRequest = new MockHttpServletRequest();
        httpRequest.setRemoteAddr(DIRECT_IP);

        controller.login(request, httpRequest);

        ArgumentCaptor<SysLog> captor = ArgumentCaptor.forClass(SysLog.class);
        verify(logMapper).insert(captor.capture());
        assertEquals("Unknown", captor.getValue().getDetail());
    }

    @Test
    void theLogRecordsTheSameTrustedIpTheLoginWasLimitedBy() {
        LoginRequest request = request("dongjun");
        when(authService.login(request, "198.51.100.7")).thenReturn(new LoginResponse());
        MockHttpServletRequest httpRequest = new MockHttpServletRequest();
        // 直连的是可信代理，真实 IP 取代理带过来的那一个
        httpRequest.setRemoteAddr("10.0.0.1");
        httpRequest.addHeader("X-Real-IP", "198.51.100.7");

        controller.login(request, httpRequest);

        ArgumentCaptor<SysLog> captor = ArgumentCaptor.forClass(SysLog.class);
        verify(logMapper).insert(captor.capture());
        assertEquals("198.51.100.7", captor.getValue().getIp());
    }

    @Test
    void aFailedLogWriteDoesNotFailTheLogin() {
        LoginRequest request = request("dongjun");
        LoginResponse response = new LoginResponse();
        response.setToken("token");
        when(authService.login(request, DIRECT_IP)).thenReturn(response);
        when(logMapper.insert(any(SysLog.class))).thenThrow(new IllegalStateException("库不可用"));
        MockHttpServletRequest httpRequest = new MockHttpServletRequest();
        httpRequest.setRemoteAddr(DIRECT_IP);

        Result<LoginResponse> result = controller.login(request, httpRequest);

        assertSame(response, result.getData(), "日志写不进去，登录照样成功");
    }

    private static LoginRequest request(String username) {
        LoginRequest request = new LoginRequest();
        request.setUsername(username);
        request.setPassword("it-password");
        return request;
    }
}
