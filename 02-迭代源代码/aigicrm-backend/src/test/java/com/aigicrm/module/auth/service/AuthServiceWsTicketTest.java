package com.aigicrm.module.auth.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.common.auth.PermEpochService;
import com.aigicrm.config.SmsConfig;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.mapper.SysGroupMapper;
import com.aigicrm.module.system.mapper.SysMenuMapper;
import com.aigicrm.module.system.mapper.SysPositionMapper;
import com.aigicrm.module.system.mapper.SysRoleMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.module.system.service.RolePermScopeService;
import com.aigicrm.security.JwtTokenProvider;
import com.aigicrm.security.SecurityAuditService;
import com.aliyun.dysmsapi20170525.Client;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 【P4.3】主 JWT 换 60s WS 票；流转票不能二次换票。 */
class AuthServiceWsTicketTest {

    @SuppressWarnings("unchecked")
    private AuthService newService(JwtTokenProvider jwt) {
        return new AuthService(
                mock(SysUserMapper.class), mock(SysRoleMapper.class), mock(SysMenuMapper.class),
                mock(SysDeptMapper.class), mock(SysPositionMapper.class), mock(SysGroupMapper.class),
                jwt, mock(PasswordEncoder.class), mock(RedisTemplate.class), mock(Client.class),
                mock(SmsConfig.class), mock(SecurityAuditService.class), mock(PermEpochService.class),
                mock(RolePermScopeService.class));
    }

    @Test
    void mainToken_issuesWsTicket() {
        JwtTokenProvider jwt = mock(JwtTokenProvider.class);
        when(jwt.validateToken("main")).thenReturn(true);
        when(jwt.getScopeFromToken("main")).thenReturn(null);
        when(jwt.getUserIdFromToken("main")).thenReturn(7L);
        when(jwt.getJtiFromToken("main")).thenReturn("parent-jti");
        when(jwt.generateTransferToken(7L, "parent-jti", "ws", "perm", 1)).thenReturn("ws-ticket");

        Map<String, Object> result = newService(jwt).issueWsTicket("main");

        assertEquals("ws-ticket", result.get("ticket"));
        assertEquals(60, result.get("expiresIn"));
    }

    @Test
    void invalidToken_rejected() {
        JwtTokenProvider jwt = mock(JwtTokenProvider.class);
        when(jwt.validateToken("bad")).thenReturn(false);
        BusinessException e = assertThrows(BusinessException.class, () -> newService(jwt).issueWsTicket("bad"));
        assertEquals(401, e.getCode());
        verify(jwt, never()).generateTransferToken(org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void transferToken_cannotExchangeAgain() {
        JwtTokenProvider jwt = mock(JwtTokenProvider.class);
        when(jwt.validateToken("download-ticket")).thenReturn(true);
        when(jwt.getScopeFromToken("download-ticket")).thenReturn("download");
        BusinessException e = assertThrows(BusinessException.class,
                () -> newService(jwt).issueWsTicket("download-ticket"));
        assertEquals(401, e.getCode());
    }
}
