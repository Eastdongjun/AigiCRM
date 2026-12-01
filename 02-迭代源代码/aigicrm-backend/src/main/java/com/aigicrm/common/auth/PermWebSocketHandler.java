package com.aigicrm.common.auth;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 【P4.3 2026-11-27】权限版本实时通道（原生 WebSocket，不用 STOMP）。
 *
 * <p>握手由 {@link PermWsHandshakeInterceptor} 用 60s scope=ws 一次性票鉴权；
 * 连接建立即下发当前 epoch，之后每次权限写点（本机或 Redis 广播）推送新 epoch。
 * 客户端只拿 epoch 做单调比对，权限本体仍走 /auth/info，避免在通道里复制权限数据。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PermWebSocketHandler extends TextWebSocketHandler {

    public static final String ATTR_USER_ID = "permWsUserId";

    private final ObjectProvider<PermEpochService> epochProvider;
    /** userId → sessions；同一用户多端同时在线都保留。 */
    private final Map<Long, Set<WebSocketSession>> sessions = new ConcurrentHashMap<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        Long userId = userIdOf(session);
        if (userId == null) {
            closeQuietly(session, CloseStatus.POLICY_VIOLATION);
            return;
        }
        sessions.computeIfAbsent(userId, k -> ConcurrentHashMap.newKeySet()).add(session);
        PermEpochService epoch = epochProvider.getIfAvailable();
        send(session, payload(epoch == null ? 0L : epoch.current()));
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        // 客户端心跳：服务端容器也支持协议层 ping，这里兼容应用层 "ping" 文本。
        if (message != null && "ping".equals(message.getPayload())) {
            send(session, "{\"type\":\"pong\"}");
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        remove(session);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        log.debug("权限 WS 传输异常: {}", exception == null ? "unknown" : exception.getMessage());
        remove(session);
        closeQuietly(session, CloseStatus.SERVER_ERROR);
    }

    /** 广播 epoch；单条发送失败只清理该连接，不影响其他用户。 */
    public void broadcast(long epoch) {
        String message = payload(epoch);
        sessions.values().forEach(set -> set.forEach(session -> send(session, message)));
    }

    /** 当前在线连接数（健康检查/测试用）。 */
    public int sessionCount() {
        return sessions.values().stream().mapToInt(Set::size).sum();
    }

    private String payload(long epoch) {
        return "{\"type\":\"perm\",\"epoch\":" + epoch + "}";
    }

    private Long userIdOf(WebSocketSession session) {
        Object value = session.getAttributes().get(ATTR_USER_ID);
        if (value instanceof Long id) return id;
        if (value instanceof Number n) return n.longValue();
        return null;
    }

    private void send(WebSocketSession session, String payload) {
        if (session == null || !session.isOpen()) {
            remove(session);
            return;
        }
        try {
            // 原始 session 不允许并发 send；多写点同时广播时串行化同一连接。
            synchronized (session) {
                session.sendMessage(new TextMessage(payload));
            }
        } catch (Exception e) {
            log.debug("权限 WS 发送失败，关闭连接: {}", e.getMessage());
            remove(session);
            closeQuietly(session, CloseStatus.SERVER_ERROR);
        }
    }

    private void remove(WebSocketSession session) {
        if (session == null) return;
        sessions.values().forEach(set -> set.remove(session));
        sessions.entrySet().removeIf(entry -> entry.getValue().isEmpty());
    }

    private void closeQuietly(WebSocketSession session, CloseStatus status) {
        try {
            if (session != null && session.isOpen()) session.close(status);
        } catch (Exception e) {
            log.debug("权限 WS 关闭失败: {}", e.getMessage());
        }
    }
}
