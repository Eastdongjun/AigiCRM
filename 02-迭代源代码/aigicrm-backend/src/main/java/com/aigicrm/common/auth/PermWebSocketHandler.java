package com.aigicrm.common.auth;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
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
 *
 * <p>同一连接的并发发送由 {@link ConcurrentWebSocketSessionDecorator} 串行化（不锁定容器持有的
 * session 对象）；发送过慢或积压超限的连接会被关闭，客户端自动落回 1s 轮询。</p>
 */
@Slf4j
@Component
public class PermWebSocketHandler extends TextWebSocketHandler {

    public static final String ATTR_USER_ID = "permWsUserId";

    /** 单条消息发送超过此时长仍未发完 → 判定连接不可靠并关闭。 */
    static final int DEFAULT_SEND_TIME_LIMIT_MS = 5_000;
    /** 待发缓冲上限：慢连接积压超过即关闭，避免内存被单个连接拖住。 */
    static final int DEFAULT_BUFFER_SIZE_LIMIT_BYTES = 512 * 1024;

    private final ObjectProvider<PermEpochService> epochProvider;
    private final int sendTimeLimitMs;
    private final int bufferSizeLimitBytes;

    /** userId → 会话集合；同一用户多端同时在线都保留。 */
    private final Map<Long, Set<WebSocketSession>> sessions = new ConcurrentHashMap<>();
    /** sessionId → 已登记的会话；容器回调拿到的是原始会话，发送前按 id 找回包装实例。 */
    private final Map<String, WebSocketSession> sessionsById = new ConcurrentHashMap<>();

    /**
     * Spring 装配用。类里有多个构造函数时 Spring 不会自动挑选，必须显式标注——
     * 12-01 漏标导致测试服后端启动即退出（No default constructor found），单测里都是直接 new 所以没暴露。
     */
    @Autowired
    public PermWebSocketHandler(ObjectProvider<PermEpochService> epochProvider) {
        this(epochProvider, DEFAULT_SEND_TIME_LIMIT_MS, DEFAULT_BUFFER_SIZE_LIMIT_BYTES);
    }

    PermWebSocketHandler(ObjectProvider<PermEpochService> epochProvider, int sendTimeLimitMs, int bufferSizeLimitBytes) {
        this.epochProvider = epochProvider;
        this.sendTimeLimitMs = sendTimeLimitMs;
        this.bufferSizeLimitBytes = bufferSizeLimitBytes;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        Long userId = userIdOf(session);
        if (userId == null) {
            closeQuietly(session, CloseStatus.POLICY_VIOLATION);
            return;
        }
        WebSocketSession registered = new ConcurrentWebSocketSessionDecorator(session, sendTimeLimitMs, bufferSizeLimitBytes);
        sessions.computeIfAbsent(userId, k -> ConcurrentHashMap.newKeySet()).add(registered);
        sessionsById.put(keyOf(registered), registered);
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
        return sessionsById.size();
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
        WebSocketSession target = registered(session);
        if (target == null) {
            remove(session);
            return;
        }
        try {
            target.sendMessage(new TextMessage(payload));
        } catch (Exception e) {
            log.debug("权限 WS 发送失败，关闭连接: {}", e.getMessage());
            remove(session);
            closeQuietly(target, CloseStatus.SERVER_ERROR);
        }
    }

    /** 已登记的会话用包装实例发送（串行化 + 限流）；未登记的原样返回；已关闭的返回 null。 */
    private WebSocketSession registered(WebSocketSession session) {
        if (session == null) return null;
        WebSocketSession target = sessionsById.getOrDefault(keyOf(session), session);
        return target.isOpen() ? target : null;
    }

    private void remove(WebSocketSession session) {
        if (session == null) return;
        WebSocketSession registered = sessionsById.remove(keyOf(session));
        if (registered != null) {
            sessions.values().forEach(set -> set.remove(registered));
        }
        sessions.entrySet().removeIf(entry -> entry.getValue().isEmpty());
    }

    private void closeQuietly(WebSocketSession session, CloseStatus status) {
        try {
            if (session != null && session.isOpen()) session.close(status);
        } catch (Exception e) {
            log.debug("权限 WS 关闭失败: {}", e.getMessage());
        }
    }

    private static String keyOf(WebSocketSession session) {
        String id = session.getId();
        return id == null ? "" : id;
    }
}
