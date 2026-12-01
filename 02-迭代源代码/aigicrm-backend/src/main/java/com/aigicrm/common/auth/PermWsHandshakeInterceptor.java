package com.aigicrm.common.auth;

import com.aigicrm.security.JwtTokenProvider;
import com.aigicrm.security.SecurityUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;

/**
 * 【P4.3 2026-11-27】/api/ws/perm 握手鉴权。
 *
 * <p>浏览器 WebSocket 不能带 Authorization header，因此用主 JWT 换 60s 一次性
 * scope=ws ticket（ticket 只进 URL，主 JWT 不进日志）。除签名/过期外还校验：
 * 票自身 jti 未被拉黑、父 token jti 未被拉黑（注销联检）、改密撤销、用户启用、首登未改密。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PermWsHandshakeInterceptor implements HandshakeInterceptor {

    private final JwtTokenProvider jwtTokenProvider;
    private final UserDetailsService userDetailsService;

    @Value("${aigicrm.permission.realtime.enabled:false}")
    private boolean realtimeEnabled;

    @Override
    public boolean beforeHandshake(org.springframework.http.server.ServerHttpRequest request,
                                   org.springframework.http.server.ServerHttpResponse response,
                                   org.springframework.web.socket.WebSocketHandler wsHandler,
                                   Map<String, Object> attributes) {
        if (!realtimeEnabled) {
            response.setStatusCode(HttpStatus.NOT_FOUND);
            return false;
        }
        String ticket = UriComponentsBuilder.fromUri(request.getURI()).build()
                .getQueryParams().getFirst("ticket");
        if (!StringUtils.hasText(ticket) || !jwtTokenProvider.validateToken(ticket)
                || !"ws".equals(jwtTokenProvider.getScopeFromToken(ticket))) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
        try {
            String ownJti = jwtTokenProvider.getJtiFromToken(ticket);
            if (ownJti == null || jwtTokenProvider.isBlacklisted(ownJti)) {
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                return false;
            }
            String parentJti = jwtTokenProvider.getParentJtiFromToken(ticket);
            if (parentJti == null || jwtTokenProvider.isBlacklisted(parentJti)) {
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                return false;
            }
            if (jwtTokenProvider.isInvalidatedByPasswordChange(ticket)) {
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                return false;
            }
            Long userId = jwtTokenProvider.getUserIdFromToken(ticket);
            UserDetails user = userDetailsService.loadUserByUsername(String.valueOf(userId));
            if (user == null || !user.isEnabled()
                    || (user instanceof SecurityUser su && Integer.valueOf(1).equals(su.getPwdResetRequired()))) {
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                return false;
            }
            attributes.put(PermWebSocketHandler.ATTR_USER_ID, userId);
            return true;
        } catch (Exception e) {
            log.warn("权限 WS 握手票校验失败: {}", e.getMessage());
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
    }

    @Override
    public void afterHandshake(org.springframework.http.server.ServerHttpRequest request,
                               org.springframework.http.server.ServerHttpResponse response,
                               org.springframework.web.socket.WebSocketHandler wsHandler,
                               Exception exception) {
        // no-op
    }
}
