package com.aigicrm.common.auth;

import com.aigicrm.security.JwtTokenProvider;
import org.junit.jupiter.api.Test;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 【P4.3】WS 握手只认 60s scope=ws 票 + 父 token 未撤销。 */
class PermWsHandshakeInterceptorTest {

    private final JwtTokenProvider jwt = mock(JwtTokenProvider.class);
    private final UserDetailsService users = mock(UserDetailsService.class);
    private final PermWsHandshakeInterceptor interceptor = new PermWsHandshakeInterceptor(jwt, users);

    private ServerHttpRequest request() {
        MockHttpServletRequest raw = new MockHttpServletRequest("GET", "/api/ws/perm");
        raw.setQueryString("ticket=one-time-ticket");
        return new ServletServerHttpRequest(raw);
    }

    private ServerHttpResponse response(MockHttpServletResponse raw) {
        return new ServletServerHttpResponse(raw);
    }

    @Test
    void validWsTicket_authenticates() {
        ReflectionTestUtils.setField(interceptor, "realtimeEnabled", true);
        when(jwt.validateToken("one-time-ticket")).thenReturn(true);
        when(jwt.getScopeFromToken("one-time-ticket")).thenReturn("ws");
        when(jwt.getJtiFromToken("one-time-ticket")).thenReturn("ticket-jti");
        when(jwt.isBlacklisted("ticket-jti")).thenReturn(false);
        when(jwt.getParentJtiFromToken("one-time-ticket")).thenReturn("parent-jti");
        when(jwt.isBlacklisted("parent-jti")).thenReturn(false);
        when(jwt.isInvalidatedByPasswordChange("one-time-ticket")).thenReturn(false);
        when(jwt.getUserIdFromToken("one-time-ticket")).thenReturn(7L);
        UserDetails user = mock(UserDetails.class);
        when(user.isEnabled()).thenReturn(true);
        when(users.loadUserByUsername("7")).thenReturn(user);

        Map<String, Object> attrs = new HashMap<>();
        MockHttpServletResponse rawResp = new MockHttpServletResponse();
        assertTrue(interceptor.beforeHandshake(request(), response(rawResp), mock(org.springframework.web.socket.WebSocketHandler.class), attrs));
        assertEquals(7L, attrs.get(PermWebSocketHandler.ATTR_USER_ID));
    }

    @Test
    void nonWsScope_rejected() {
        ReflectionTestUtils.setField(interceptor, "realtimeEnabled", true);
        when(jwt.validateToken("one-time-ticket")).thenReturn(true);
        when(jwt.getScopeFromToken("one-time-ticket")).thenReturn("upload");

        Map<String, Object> attrs = new HashMap<>();
        MockHttpServletResponse rawResp = new MockHttpServletResponse();
        assertFalse(interceptor.beforeHandshake(request(), response(rawResp), mock(org.springframework.web.socket.WebSocketHandler.class), attrs));
        assertEquals(401, rawResp.getStatus());
        assertTrue(attrs.isEmpty());
    }

    @Test
    void revokedParentToken_rejected() {
        ReflectionTestUtils.setField(interceptor, "realtimeEnabled", true);
        when(jwt.validateToken("one-time-ticket")).thenReturn(true);
        when(jwt.getScopeFromToken("one-time-ticket")).thenReturn("ws");
        when(jwt.getJtiFromToken("one-time-ticket")).thenReturn("ticket-jti");
        when(jwt.isBlacklisted("ticket-jti")).thenReturn(false);
        when(jwt.getParentJtiFromToken("one-time-ticket")).thenReturn("parent-jti");
        when(jwt.isBlacklisted("parent-jti")).thenReturn(true);

        MockHttpServletResponse rawResp = new MockHttpServletResponse();
        assertFalse(interceptor.beforeHandshake(request(), response(rawResp), mock(org.springframework.web.socket.WebSocketHandler.class), new HashMap<>()));
        assertEquals(401, rawResp.getStatus());
    }
}
