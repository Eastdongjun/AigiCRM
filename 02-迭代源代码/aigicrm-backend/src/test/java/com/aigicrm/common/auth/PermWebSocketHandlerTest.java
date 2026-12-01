package com.aigicrm.common.auth;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 【P4.3】连接建立即下发 epoch，后续广播；断开后不再发送。 */
class PermWebSocketHandlerTest {

    @SuppressWarnings("unchecked")
    private PermWebSocketHandler newHandler(PermEpochService epoch) {
        ObjectProvider<PermEpochService> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(epoch);
        return new PermWebSocketHandler(provider);
    }

    private WebSocketSession session() {
        WebSocketSession session = mock(WebSocketSession.class);
        Map<String, Object> attrs = new HashMap<>();
        attrs.put(PermWebSocketHandler.ATTR_USER_ID, 7L);
        when(session.getAttributes()).thenReturn(attrs);
        when(session.isOpen()).thenReturn(true);
        return session;
    }

    @Test
    void sendsInitialEpochAndBroadcasts() throws Exception {
        PermEpochService epoch = mock(PermEpochService.class);
        when(epoch.current()).thenReturn(5L);
        PermWebSocketHandler handler = newHandler(epoch);
        WebSocketSession session = session();

        handler.afterConnectionEstablished(session);
        handler.broadcast(6L);

        ArgumentCaptor<WebSocketMessage<?>> captor = ArgumentCaptor.forClass(WebSocketMessage.class);
        verify(session, times(2)).sendMessage(captor.capture());
        assertEquals("{\"type\":\"perm\",\"epoch\":5}", ((TextMessage) captor.getAllValues().get(0)).getPayload());
        assertEquals("{\"type\":\"perm\",\"epoch\":6}", ((TextMessage) captor.getAllValues().get(1)).getPayload());
        assertEquals(1, handler.sessionCount());
    }

    @Test
    void closedSession_stopsBroadcast() throws Exception {
        PermEpochService epoch = mock(PermEpochService.class);
        when(epoch.current()).thenReturn(1L);
        PermWebSocketHandler handler = newHandler(epoch);
        WebSocketSession session = session();
        handler.afterConnectionEstablished(session);
        handler.afterConnectionClosed(session, CloseStatus.NORMAL);

        handler.broadcast(2L);

        verify(session, times(1)).sendMessage(any());
        assertEquals(0, handler.sessionCount());
    }

    /**
     * Spring 装配冒烟：类有两个构造函数，Spring 不会自动挑选——必须在公开构造函数上标 @Autowired。
     * 12-01 漏标让测试服后端启动即退出（No default constructor found）；本用例真走容器装配，漏标必红。
     */
    @Test
    void springCanInstantiateHandlerAsBean() {
        try (AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("permEpochService", PermEpochService.class, () -> mock(PermEpochService.class));
            ctx.register(PermWebSocketHandler.class);
            ctx.refresh();
            assertNotNull(ctx.getBean(PermWebSocketHandler.class));
        }
    }

    /** 多线程同时广播：每条都经装饰器送达，不丢、不关连接（Sonar S2445 改造的回归钉）。 */
    @Test
    void concurrentBroadcasts_allDeliveredWithoutClosing() throws Exception {
        PermEpochService epoch = mock(PermEpochService.class);
        when(epoch.current()).thenReturn(1L);
        PermWebSocketHandler handler = newHandler(epoch);
        WebSocketSession session = session();
        doAnswer(inv -> {
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(20));
            return null;
        }).when(session).sendMessage(any());
        handler.afterConnectionEstablished(session);

        Thread[] broadcasters = new Thread[4];
        for (int i = 0; i < broadcasters.length; i++) {
            long value = 10L + i;
            broadcasters[i] = new Thread(() -> handler.broadcast(value));
            broadcasters[i].start();
        }
        for (Thread t : broadcasters) t.join(5_000);

        verify(session, times(1 + broadcasters.length)).sendMessage(any());
        verify(session, never()).close(any());
        assertEquals(1, handler.sessionCount());
    }

    /** 慢消费者：发送超时被装饰器以 SESSION_NOT_RELIABLE 关闭，断开回调后从登记表移除。 */
    @Test
    void slowConsumer_closedAsNotReliable() throws Exception {
        PermEpochService epoch = mock(PermEpochService.class);
        when(epoch.current()).thenReturn(1L);
        @SuppressWarnings("unchecked")
        ObjectProvider<PermEpochService> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(epoch);
        PermWebSocketHandler handler = new PermWebSocketHandler(provider, 0, 64 * 1024);
        WebSocketSession session = session();
        CountDownLatch sending = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(inv -> {
            sending.countDown();
            release.await(5, TimeUnit.SECONDS);
            return null;
        }).when(session).sendMessage(any());

        Thread first = new Thread(() -> handler.afterConnectionEstablished(session));
        first.start();
        assertTrue(sending.await(5, TimeUnit.SECONDS), "首条消息应已进入底层发送");
        // 限额为 0ms：只要"发送已开始"过去 ≥1ms（时钟毫秒粒度），下一次发送尝试就会触发关闭
        LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(5));

        handler.broadcast(2L);

        verify(session).close(CloseStatus.SESSION_NOT_RELIABLE);
        release.countDown();
        first.join(5_000);
        handler.afterConnectionClosed(session, CloseStatus.NORMAL);
        assertEquals(0, handler.sessionCount());
    }
}
