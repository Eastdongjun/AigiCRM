package com.aigicrm.common.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 【P4.3 2026-11-27】epoch 本机广播 + Redis 订阅去重。 */
class PermEpochServiceTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final GrantReader grantReader = mock(GrantReader.class);
    private final PermActionRegistry registry = mock(PermActionRegistry.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final PermWebSocketHandler handler = mock(PermWebSocketHandler.class);

    @SuppressWarnings("unchecked")
    private PermEpochService newService() {
        ObjectProvider<PermWebSocketHandler> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(handler);
        return new PermEpochService(jdbc, grantReader, registry, redis, provider);
    }

    @Test
    void markChanged_broadcastsLocallyAndPublishes() {
        when(jdbc.update(anyString())).thenReturn(1);
        when(jdbc.queryForObject(anyString(), eq(Long.class))).thenReturn(7L);
        when(redis.convertAndSend(anyString(), anyString())).thenReturn(1L);
        PermEpochService svc = newService();

        assertEquals(7L, svc.markChanged());
        verify(handler).broadcast(7L);
        verify(redis).convertAndSend(PermEpochService.CHANNEL_PERM_CHANGED, "7");
        verify(grantReader).evictAll();
        verify(registry).invalidate();
    }

    @Test
    void acceptBroadcast_isMonotonicAndSkipsOwnEcho() {
        when(jdbc.queryForObject(anyString(), eq(Long.class))).thenReturn(5L);
        PermEpochService svc = newService();
        assertEquals(5L, svc.current());

        svc.acceptBroadcast(6L);
        verify(handler).broadcast(6L);
        svc.acceptBroadcast(6L); // 自己发布的回显/重复消息：不再广播
        svc.acceptBroadcast(4L); // 旧版本：不回退
        verify(handler, times(1)).broadcast(6L);
        verify(handler, times(0)).broadcast(4L);
    }
}
