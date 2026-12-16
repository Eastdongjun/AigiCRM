package com.aigicrm.common.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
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
    /** 【TEST-GAP-PC-DEFECTS-DELTA-20261216】跟着权限一起清的按人缓存：激励榜单 */
    private final com.aigicrm.module.incentive.service.IncentiveStatsService incentiveStats =
            mock(com.aigicrm.module.incentive.service.IncentiveStatsService.class);

    @SuppressWarnings("unchecked")
    private PermEpochService newService() {
        ObjectProvider<PermWebSocketHandler> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(handler);
        ObjectProvider<com.aigicrm.module.incentive.service.IncentiveStatsService> statsProvider = mock(ObjectProvider.class);
        when(statsProvider.getIfAvailable()).thenReturn(incentiveStats);
        return new PermEpochService(jdbc, grantReader, registry, redis, provider, statsProvider);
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

    // ===== 【TEST-GAP-PC-DEFECTS-DELTA-20261216 · CHK-20261216-03】权限一变，激励榜单缓存跟着清 =====

    /** 本机写权限（范围档位、角色、专项授权……都汇聚到 markChanged）：榜单缓存清一次 */
    @Test
    void markChanged_evictsTheIncentiveScoreboardCache() {
        when(jdbc.update(anyString())).thenReturn(1);
        when(jdbc.queryForObject(anyString(), eq(Long.class))).thenReturn(2L);

        newService().markChanged();

        verify(incentiveStats, times(1)).evictScoreboardCacheAfterPermChange();
    }

    /** 别的实例写权限、经 Redis 频道收到更新的版本：本机的榜单缓存也要清 */
    @Test
    void acceptBroadcast_ofANewerEpoch_evictsTheIncentiveScoreboardCacheToo() {
        when(jdbc.queryForObject(anyString(), eq(Long.class))).thenReturn(5L);
        PermEpochService svc = newService();
        assertEquals(5L, svc.current());

        svc.acceptBroadcast(6L);

        verify(incentiveStats, times(1)).evictScoreboardCacheAfterPermChange();
    }

    /** 对照：自己刚发布的那一版的回显、比现在旧的版本，都不算权限变了，不清 */
    @Test
    void acceptBroadcast_ofAnEchoOrAnOlderEpoch_doesNotEvict() {
        when(jdbc.queryForObject(anyString(), eq(Long.class))).thenReturn(5L);
        PermEpochService svc = newService();
        assertEquals(5L, svc.current());

        svc.acceptBroadcast(5L);
        svc.acceptBroadcast(4L);

        verify(incentiveStats, never()).evictScoreboardCacheAfterPermChange();
    }

    /** 清榜单缓存时出了岔子（取不到、或它自己抛了）：权限失效本身照常做完 */
    @Test
    void whenEvictingTheScoreboardFails_thePermInvalidationStillCompletes() {
        when(jdbc.update(anyString())).thenReturn(1);
        when(jdbc.queryForObject(anyString(), eq(Long.class))).thenReturn(3L);
        org.mockito.Mockito.doThrow(new IllegalStateException("boom"))
                .when(incentiveStats).evictScoreboardCacheAfterPermChange();
        PermEpochService svc = newService();

        assertEquals(3L, svc.markChanged());

        verify(grantReader).evictAll();
        verify(registry).invalidate();
        verify(handler).broadcast(3L);
    }

    /** 上下文里没有激励统计这个服务（子上下文 / 单测）：跳过，不报错 */
    @Test
    @SuppressWarnings("unchecked")
    void withoutAnIncentiveStatsService_markChangedStillWorks() {
        when(jdbc.update(anyString())).thenReturn(1);
        when(jdbc.queryForObject(anyString(), eq(Long.class))).thenReturn(1L);
        ObjectProvider<PermWebSocketHandler> provider = mock(ObjectProvider.class);
        ObjectProvider<com.aigicrm.module.incentive.service.IncentiveStatsService> statsProvider = mock(ObjectProvider.class);
        PermEpochService svc = new PermEpochService(jdbc, grantReader, registry, redis, provider, statsProvider);

        assertEquals(1L, svc.markChanged());

        verify(grantReader).evictAll();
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
