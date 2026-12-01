package com.aigicrm.common.auth;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

import java.nio.charset.StandardCharsets;

/**
 * 【P4.3 2026-11-27】权限实时通道装配：
 * ① /api/ws/perm 原生 WebSocket（开关关闭时不注册，客户端自动落 1s 轮询）；
 * ② Redis perm:changed 订阅，多实例/单容器都能把其他实例的写点扇出到本机 WS。
 */
@Slf4j
@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class PermRealtimeConfig implements WebSocketConfigurer {

    private final PermWebSocketHandler handler;
    private final PermWsHandshakeInterceptor handshakeInterceptor;
    private final PermEpochService epochService;

    @Value("${aigicrm.permission.realtime.enabled:false}")
    private boolean realtimeEnabled;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        if (!realtimeEnabled) {
            log.info("权限实时通道关闭(aigicrm.permission.realtime.enabled=false)，客户端使用 1s 轮询");
            return;
        }
        registry.addHandler(handler, "/api/ws/perm")
                .addInterceptors(handshakeInterceptor)
                // 微信小程序 WS 无 Origin；鉴权靠 60s ticket，不能只信 Origin。
                .setAllowedOriginPatterns("*");
    }

    @Bean
    @ConditionalOnProperty(name = "aigicrm.permission.realtime.enabled", havingValue = "true")
    public RedisMessageListenerContainer permEpochListenerContainer(RedisConnectionFactory factory) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(factory);
        container.addMessageListener((message, pattern) -> {
            String raw = new String(message.getBody(), StandardCharsets.UTF_8).trim();
            if (raw.startsWith("\"") && raw.endsWith("\"") && raw.length() > 1) {
                raw = raw.substring(1, raw.length() - 1);
            }
            try {
                epochService.acceptBroadcast(Long.parseLong(raw));
            } catch (NumberFormatException e) {
                log.warn("忽略非法 perm:changed payload: {}", raw);
            }
        }, new ChannelTopic(PermEpochService.CHANNEL_PERM_CHANGED));
        return container;
    }
}
