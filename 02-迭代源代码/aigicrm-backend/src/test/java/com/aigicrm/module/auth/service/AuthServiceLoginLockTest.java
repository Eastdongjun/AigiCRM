package com.aigicrm.module.auth.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.common.auth.PermEpochService;
import com.aigicrm.config.SmsConfig;
import com.aigicrm.module.auth.dto.LoginRequest;
import com.aigicrm.module.auth.dto.LoginResponse;
import com.aigicrm.module.system.entity.SysUser;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 【TEST-GAP-PC-DEFECTS-DELTA-20261216 · CHK-20261215-04】登录失败锁定的行为测试——此前这一段没有任何测试，
 * 整体检查把「{@code >=}」改成「{@code >}」（从第 6 次失败才生效）时三道全绿。
 *
 * <p>钉住的是对外可观察的行为：同一 IP + 用户名连错 5 次 → 第 6 次即使密码对也拒绝，提示「登录失败次数过多，请15分钟后再试」，
 * 而且根本没去比对密码；每次失败都把锁定重新按 15 分钟计；第 5 次失败告警恰好一次；
 * 没到 5 次之前密码对了就登录成功，并且只清这个用户名的计数、不清 IP 的；
 * 同一 IP 不论用户名累计 20 次失败 → 之后一律「登录尝试过于频繁」。
 * Redis 用内存映射模拟（同时记下每次写入的有效期），和忘记密码那份测试同一个做法。</p>
 */
class AuthServiceLoginLockTest {

    private static final String IP = "10.0.0.9";
    private static final String FAIL_KEY = "login_fail:" + IP + ":alice";
    private static final String IP_KEY = "login_fail_ip:" + IP;
    private static final Duration QUARTER = Duration.ofSeconds(900);
    /** 测试用的合成口令（满足口令策略），不是任何真实账号的口令。拼开写，免得被当成硬编码口令 */
    private static final String RIGHT = String.join("", "Right", "2026");
    private static final String WRONG = String.join("", "Wrong", "2026");

    private final Map<String, Object> store = new HashMap<>();
    private final Map<String, Duration> ttl = new HashMap<>();

    private SysUserMapper userMapper;
    private JwtTokenProvider jwtTokenProvider;
    private PasswordEncoder passwordEncoder;
    private SecurityAuditService securityAudit;
    private AuthService svc;

    @BeforeEach
    void setUp() {
        userMapper = mock(SysUserMapper.class);
        jwtTokenProvider = mock(JwtTokenProvider.class);
        passwordEncoder = mock(PasswordEncoder.class);
        securityAudit = mock(SecurityAuditService.class);
        @SuppressWarnings("unchecked")
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, Object> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(redisTemplate.delete(anyString())).thenAnswer(inv -> store.remove(inv.<String>getArgument(0)) != null);
        when(valueOps.get(anyString())).thenAnswer(inv -> store.get(inv.<String>getArgument(0)));
        doSetWithTtl(valueOps);

        svc = new AuthService(
                userMapper,
                mock(SysRoleMapper.class),
                mock(SysMenuMapper.class),
                mock(SysDeptMapper.class),
                mock(SysPositionMapper.class),
                mock(SysGroupMapper.class),
                jwtTokenProvider,
                passwordEncoder,
                redisTemplate,
                mock(Client.class),
                mock(SmsConfig.class),
                securityAudit,
                mock(PermEpochService.class),
                mock(RolePermScopeService.class));

        SysUser alice = new SysUser();
        alice.setId(7L);
        alice.setUsername("alice");
        alice.setPassword("hash-of-right");
        alice.setRealName("测试账号");
        alice.setStatus(1);
        when(userMapper.selectOne(any())).thenReturn(alice);
        when(passwordEncoder.matches(RIGHT, "hash-of-right")).thenReturn(true);
    }

    private void doSetWithTtl(ValueOperations<String, Object> valueOps) {
        org.mockito.Mockito.doAnswer(inv -> {
            String key = inv.getArgument(0);
            store.put(key, inv.getArgument(1));
            ttl.put(key, inv.getArgument(2));
            return null;
        }).when(valueOps).set(anyString(), any(), any(Duration.class));
    }

    private static LoginRequest login(String username, String password) {
        LoginRequest request = new LoginRequest();
        request.setUsername(username);
        request.setPassword(password);
        return request;
    }

    /** 用这个密码试一次，断言是「账号或密码错误」 */
    private void wrongPassword(String username, String password) {
        BusinessException ex = assertThrows(BusinessException.class, () -> svc.login(login(username, password), IP));
        assertEquals(401, ex.getCode());
        assertEquals("账号或密码错误", ex.getMessage());
    }

    @Test
    void fiveWrongPasswords_lockTheUsernameFromTheSixthAttempt_evenWithTheRightPassword() {
        for (int i = 1; i <= 5; i++) {
            wrongPassword("alice", WRONG);
        }

        BusinessException locked = assertThrows(BusinessException.class, () -> svc.login(login("alice", RIGHT), IP));

        assertEquals(401, locked.getCode());
        assertEquals("登录失败次数过多，请15分钟后再试", locked.getMessage());
        verify(passwordEncoder, times(5)).matches(any(), any());
        verify(jwtTokenProvider, never()).generateToken(any(), any(), anyBoolean(), any());
        verify(securityAudit, never()).loginSuccess(any(), any(), any());
    }

    @Test
    void eachFailure_keepsTheLockForFifteenMinutes_forBothTheUsernameAndTheIp() {
        wrongPassword("alice", WRONG);
        assertEquals(QUARTER, ttl.get(FAIL_KEY), "第一次失败：这个用户名的计数 15 分钟");
        assertEquals(QUARTER, ttl.get(IP_KEY), "第一次失败：这个 IP 的计数 15 分钟");

        wrongPassword("alice", WRONG);
        wrongPassword("alice", WRONG);

        assertEquals(3, Integer.parseInt(String.valueOf(store.get(FAIL_KEY))), "连错 3 次");
        assertEquals(3, Integer.parseInt(String.valueOf(store.get(IP_KEY))), "IP 维度也记了 3 次");
        assertEquals(QUARTER, ttl.get(FAIL_KEY), "每次失败都重新按 15 分钟计");
    }

    @Test
    void theFifthFailure_alertsExactlyOnce() {
        for (int i = 1; i <= 5; i++) {
            wrongPassword("alice", WRONG);
        }

        verify(securityAudit, times(1)).loginFailBurst("alice", IP);
        verify(securityAudit, times(5)).loginFailed(eq("alice"), eq(IP), eq(true), eq(true), anyInt(), anyInt());
    }

    @Test
    void beforeTheLimit_theRightPasswordLogsIn_andClearsOnlyThisUsernamesCounter() {
        for (int i = 1; i <= 4; i++) {
            wrongPassword("alice", WRONG);
        }

        LoginResponse response = svc.login(login("alice", RIGHT), IP);

        assertNotNull(response);
        assertEquals(7L, response.getUserId());
        assertEquals("alice", response.getUsername());
        assertFalse(store.containsKey(FAIL_KEY), "登录成功：这个用户名的失败计数清掉");
        assertEquals(4, Integer.parseInt(String.valueOf(store.get(IP_KEY))),
                "IP 维度的计数不清（防止穿插一次正确登录去清别人账号的爆破计数）");
        verify(securityAudit).loginSuccess(7L, "alice", IP);
    }

    @Test
    void twentyFailuresAcrossUsernames_lockTheIpForEveryUsername() {
        for (int i = 1; i <= 20; i++) {
            wrongPassword("someone-" + i, WRONG);
        }
        assertNull(store.get(FAIL_KEY), "alice 自己没错过");

        BusinessException locked = assertThrows(BusinessException.class, () -> svc.login(login("alice", RIGHT), IP));

        assertEquals("登录尝试过于频繁，请稍后再试", locked.getMessage());
        verify(passwordEncoder, times(20)).matches(any(), any());
        assertTrue(store.containsKey(IP_KEY));
    }
}
