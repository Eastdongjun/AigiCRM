package com.aigicrm.common.auth;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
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
}
