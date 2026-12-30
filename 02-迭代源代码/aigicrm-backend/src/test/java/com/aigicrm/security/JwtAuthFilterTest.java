package com.aigicrm.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 2026-08-11 注释审计发现: URL token 曾在下载/导出路径接受任意 token(含主 JWT)。
 *  修复后 URL token 必须为 scope=download 的短时下载 token——主 JWT 出现在下载路径 URL 中被拒绝。 */
class JwtAuthFilterTest {

    private static final String SECRET = "test-secret-key-for-jwt-hmac-256-bytes-long-enough";

    private JwtAuthFilter filterWith(JwtTokenProvider p) {
        return new JwtAuthFilter(p, mock(UserDetailsService.class));
    }

    @SuppressWarnings("unchecked")
    private JwtTokenProvider provider() {
        // 【2026-08-14】构造器新增 DB 兜底 JdbcTemplate(黑名单撤销 fail-closed)
        JwtTokenProvider p = new JwtTokenProvider(mock(RedisTemplate.class), mock(JdbcTemplate.class));
        ReflectionTestUtils.setField(p, "secret", SECRET);
        ReflectionTestUtils.setField(p, "expiration", 7200000L);
        ReflectionTestUtils.setField(p, "rememberExpiration", 86400000L);
        return p;
    }

    private String tokenFrom(JwtAuthFilter f, MockHttpServletRequest req) {
        return ReflectionTestUtils.invokeMethod(f, "getTokenFromRequest", (Object) req);
    }

    @Test
    void downloadPath_downloadToken_accepted() {
        JwtTokenProvider p = provider();
        JwtAuthFilter f = filterWith(p);
        String dl = p.generateDownloadToken(42L);

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/file/download/123");
        req.setParameter("token", dl);
        assertEquals(dl, tokenFrom(f, req), "scope=download 的短时下载 token 应被接受");

        MockHttpServletRequest req2 = new MockHttpServletRequest("GET", "/api/score/export/grid");
        req2.setParameter("token", dl);
        assertEquals(dl, tokenFrom(f, req2), "导出路径同样应接受下载 token");
    }

    @Test
    void readerTicket_bookmarksAllowed_otherPathsRejected() {
        JwtTokenProvider p = provider();
        JwtAuthFilter f = filterWith(p);
        String reader = p.generateTransferToken(42L, null, "download", "fabushi-reader", 60L);
        Boolean bookmarksGet = ReflectionTestUtils.invokeMethod(f, "isScopedTokenMisused", reader,
                new MockHttpServletRequest("GET", "/api/fabushi/bookmarks"));
        assertFalse(Boolean.TRUE.equals(bookmarksGet), "阅读器票可读书签");
        Boolean bookmarksPost = ReflectionTestUtils.invokeMethod(f, "isScopedTokenMisused", reader,
                new MockHttpServletRequest("POST", "/api/fabushi/bookmarks"));
        assertFalse(Boolean.TRUE.equals(bookmarksPost), "阅读器票可加书签");
        Boolean bookmarksDelete = ReflectionTestUtils.invokeMethod(f, "isScopedTokenMisused", reader,
                new MockHttpServletRequest("DELETE", "/api/fabushi/bookmarks/9"));
        assertFalse(Boolean.TRUE.equals(bookmarksDelete), "阅读器票可删自己的书签");
        Boolean otherPath = ReflectionTestUtils.invokeMethod(f, "isScopedTokenMisused", reader,
                new MockHttpServletRequest("GET", "/api/customer/list"));
        assertTrue(Boolean.TRUE.equals(otherPath), "阅读器票不得访问书签以外接口");
        String plainDownload = p.generateDownloadToken(42L);
        Boolean plainBookmarks = ReflectionTestUtils.invokeMethod(f, "isScopedTokenMisused", plainDownload,
                new MockHttpServletRequest("GET", "/api/fabushi/bookmarks"));
        assertTrue(Boolean.TRUE.equals(plainBookmarks), "普通下载票不得访问书签接口");
    }

    @Test
    void downloadPath_mainJwt_rejected() {
        JwtTokenProvider p = provider();
        JwtAuthFilter f = filterWith(p);
        String main = p.generateToken(1L, "admin", false);

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/file/download/123");
        req.setParameter("token", main);
        assertNull(tokenFrom(f, req), "主 JWT(无 scope)出现在下载路径 URL 必须被拒绝, 防经 URL 复用");
    }

    @Test
    void nonDownloadPath_urlToken_notAccepted() {
        JwtTokenProvider p = provider();
        JwtAuthFilter f = filterWith(p);
        String main = p.generateToken(1L, "admin", false);
        String dl = p.generateDownloadToken(42L);

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/customer/list");
        req.setParameter("token", main);
        assertNull(tokenFrom(f, req), "非下载路径不接受 URL token");

        MockHttpServletRequest req2 = new MockHttpServletRequest("GET", "/api/system/users");
        req2.setParameter("token", dl);
        assertNull(tokenFrom(f, req2), "非下载路径不接受下载 token");
    }

    @Test
    void downloadPath_mainJwtViaHeader_stillAccepted() {
        // 防回归: 收紧只针对 URL query token, Authorization header 携带主 JWT 的下载(fetch blob)必须不受影响
        JwtTokenProvider p = provider();
        JwtAuthFilter f = filterWith(p);
        String main = p.generateToken(1L, "admin", false);

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/file/download/123");
        req.addHeader("Authorization", "Bearer " + main);
        assertEquals(main, tokenFrom(f, req), "header 携带主 JWT 走下载路径仍应被接受(header 分支不受 URL 收紧影响)");
    }

    @Test
    void downloadPath_emptyOrGarbageToken_rejected() {
        JwtTokenProvider p = provider();
        JwtAuthFilter f = filterWith(p);

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/file/download/123");
        req.setParameter("token", "");
        assertNull(tokenFrom(f, req), "空 token 应被拒绝");

        MockHttpServletRequest req2 = new MockHttpServletRequest("GET", "/api/file/download/123");
        req2.setParameter("token", "not-a-valid-jwt");
        assertNull(tokenFrom(f, req2), "非法 token 应被拒绝");
    }

    /** 【2026-08-14 安全 P0】改密晚于签发 → DB 级撤销：旧 token 401（不依赖 Redis） */
    @Test
    void passwordChangedAfterTokenIssued_returns401() throws Exception {
        JwtTokenProvider p = provider();
        UserDetailsService uds = mock(UserDetailsService.class);
        JwtAuthFilter f = new JwtAuthFilter(p, uds);

        String token = p.generateToken(1L, "admin", false);
        com.aigicrm.security.SecurityUser su = new com.aigicrm.security.SecurityUser();
        su.setUserId(1L);
        su.setUsername("admin");
        // 【CI 修复 2026-10-07】生产比对(JwtAuthFilter:70)将 pwdChanged_at 按 Asia/Shanghai 墙钟
        // 转 epoch——本测试此前用系统默认时区构造 LocalDateTime，UTC 跑(如 GitHub Actions)时
        // 墙钟差 8 小时导致改密时刻恒早于签发、401 变 200。改为与生产同口径的上海墙钟，时区无关。
        su.setPwdChangedAt(java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai")).plusSeconds(30));
        when(uds.loadUserByUsername("1")).thenReturn(su);

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/customer/list");
        req.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse resp = new MockHttpServletResponse();
        f.doFilter(req, resp, new MockFilterChain());

        assertEquals(401, resp.getStatus(), "改密后早于改密时刻签发的 token 必须 401");
    }

    /** 【AUTH-01 2026-12-30】同一秒内改密：DB 级 pwd_changed_at 按毫秒精度比对，旧 token 也必须 401。 */
    @Test
    void passwordChangedInSameSecondAsTokenIssued_returns401() throws Exception {
        JwtTokenProvider p = provider();
        UserDetailsService uds = mock(UserDetailsService.class);
        JwtAuthFilter f = new JwtAuthFilter(p, uds);

        String token = p.generateToken(1L, "admin", false);
        io.jsonwebtoken.Claims claims = io.jsonwebtoken.Jwts.parser()
                .verifyWith(io.jsonwebtoken.security.Keys.hmacShaKeyFor(SECRET.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                .build().parseSignedClaims(token).getPayload();
        Object iatMsClaim = claims.get("iat_ms");
        long issuedMs = iatMsClaim instanceof Number n ? n.longValue() : claims.getIssuedAt().getTime();

        com.aigicrm.security.SecurityUser su = new com.aigicrm.security.SecurityUser();
        su.setUserId(1L);
        su.setUsername("admin");
        // 改密时刻与签发同一毫秒（必然同一秒）
        su.setPwdChangedAt(java.time.LocalDateTime.ofInstant(
                java.time.Instant.ofEpochMilli(issuedMs), java.time.ZoneId.of("Asia/Shanghai")));
        when(uds.loadUserByUsername("1")).thenReturn(su);

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/customer/list");
        req.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse resp = new MockHttpServletResponse();
        f.doFilter(req, resp, new MockFilterChain());

        assertEquals(401, resp.getStatus(), "同秒内改密后旧 token 必须 401（旧实现按秒取整会误放行）");
    }

    /** 【2026-08-14 安全 P0】改密早于签发（改密后新登录）→ 正常放行 */
    @Test
    void passwordChangedBeforeTokenIssued_passesThrough() throws Exception {
        JwtTokenProvider p = provider();
        UserDetailsService uds = mock(UserDetailsService.class);
        JwtAuthFilter f = new JwtAuthFilter(p, uds);

        String token = p.generateToken(1L, "admin", false);
        com.aigicrm.security.SecurityUser su = new com.aigicrm.security.SecurityUser();
        su.setUserId(1L);
        su.setUsername("admin");
        su.setPwdChangedAt(java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai")).minusSeconds(60));
        when(uds.loadUserByUsername("1")).thenReturn(su);

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/customer/list");
        req.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse resp = new MockHttpServletResponse();
        f.doFilter(req, resp, new MockFilterChain());

        assertEquals(200, resp.getStatus(), "改密前签发的 token 不受影响");
    }

    /** 【2026-08-14 安全 P0】pwd_reset_required=1 服务端强制：普通路径 403，改密/注销/信息端点放行（非仅前端提示） */
    @Test
    void pwdResetRequired_enforcedServerSide() throws Exception {
        JwtTokenProvider p = provider();
        UserDetailsService uds = mock(UserDetailsService.class);
        JwtAuthFilter f = new JwtAuthFilter(p, uds);

        String token = p.generateToken(1L, "admin", false);
        com.aigicrm.security.SecurityUser su = new com.aigicrm.security.SecurityUser();
        su.setUserId(1L);
        su.setUsername("admin");
        su.setPwdResetRequired(1);
        when(uds.loadUserByUsername("1")).thenReturn(su);

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/customer/list");
        req.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse resp = new MockHttpServletResponse();
        f.doFilter(req, resp, new MockFilterChain());
        assertEquals(403, resp.getStatus(), "首登未改密时业务路径必须服务端 403");

        MockHttpServletRequest req2 = new MockHttpServletRequest("POST", "/api/system/users/change-password");
        req2.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse resp2 = new MockHttpServletResponse();
        f.doFilter(req2, resp2, new MockFilterChain());
        assertEquals(200, resp2.getStatus(), "改密端点必须放行");
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    /** 【PR-22 活体验证 2026-09-19 归属撤销 fail-closed】集团声明不在当前归属集合 → 回退最小当前集团 */
    @Test
    void sessionGroupClaimRevoked_fallsBackToCurrentMembership() throws Exception {
        JwtTokenProvider p = provider();
        UserDetailsService uds = mock(UserDetailsService.class);
        JwtAuthFilter f = new JwtAuthFilter(p, uds);

        String token = p.generateToken(76L, "pr22a", false, 1L);
        com.aigicrm.security.SecurityUser su = new com.aigicrm.security.SecurityUser();
        su.setUserId(76L);
        su.setUsername("pr22a");
        su.setGroupIds(List.of(2L));
        when(uds.loadUserByUsername("76")).thenReturn(su);

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/customer/list");
        req.addHeader("Authorization", "Bearer " + token);
        f.doFilter(req, new MockHttpServletResponse(), new MockFilterChain());

        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        assertEquals(2L, ((com.aigicrm.security.SecurityUser) principal).getCurrentGroupId(),
                "失效声明(集团1)必须被丢弃,回退到当前归属的最小集团(2)");
    }

    /** 完全无集团归属 → 会话集团置 null(fail-closed, 不复活旧声明) */
    @Test
    void sessionGroupClaimRevoked_noMembership_null() throws Exception {
        JwtTokenProvider p = provider();
        UserDetailsService uds = mock(UserDetailsService.class);
        JwtAuthFilter f = new JwtAuthFilter(p, uds);

        String token = p.generateToken(76L, "pr22a", false, 1L);
        com.aigicrm.security.SecurityUser su = new com.aigicrm.security.SecurityUser();
        su.setUserId(76L);
        su.setUsername("pr22a");
        su.setGroupIds(List.of());
        when(uds.loadUserByUsername("76")).thenReturn(su);

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/customer/list");
        req.addHeader("Authorization", "Bearer " + token);
        f.doFilter(req, new MockHttpServletResponse(), new MockFilterChain());

        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        assertNull(((com.aigicrm.security.SecurityUser) principal).getCurrentGroupId(),
                "无任何集团归属时不得保留旧 token 声明");
    }

    /** 声明仍属于当前归属 → 原样保留(switch-group 多 tab 会话不受影响) */
    @Test
    void sessionGroupClaimValid_kept() throws Exception {
        JwtTokenProvider p = provider();
        UserDetailsService uds = mock(UserDetailsService.class);
        JwtAuthFilter f = new JwtAuthFilter(p, uds);

        String token = p.generateToken(76L, "pr22a", false, 2L);
        com.aigicrm.security.SecurityUser su = new com.aigicrm.security.SecurityUser();
        su.setUserId(76L);
        su.setUsername("pr22a");
        su.setGroupIds(List.of(1L, 2L));
        when(uds.loadUserByUsername("76")).thenReturn(su);

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/customer/list");
        req.addHeader("Authorization", "Bearer " + token);
        f.doFilter(req, new MockHttpServletResponse(), new MockFilterChain());

        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        assertEquals(2L, ((com.aigicrm.security.SecurityUser) principal).getCurrentGroupId(),
                "合法声明(∈当前归属)必须保留");
    }

    @Test
    void transferTickets_onlyAllowedOnOwnPath() {
        // 【P4.3】ws/upload 票也只能访问自身场景路径，不能当全 API 会话 Bearer。
        JwtTokenProvider p = provider();
        JwtAuthFilter f = filterWith(p);
        String ws = p.generateTransferToken(42L, null, "ws", "perm", 1);
        String upload = p.generateTransferToken(42L, null, "upload", "files", 5);

        assertFalse((Boolean) ReflectionTestUtils.invokeMethod(f, "isScopedTokenMisused", ws,
                new MockHttpServletRequest("GET", "/api/ws/perm")), "ws 票必须允许握手路径");
        assertTrue((Boolean) ReflectionTestUtils.invokeMethod(f, "isScopedTokenMisused", ws,
                new MockHttpServletRequest("GET", "/api/customer/list")), "ws 票不得访问普通 API");
        assertFalse((Boolean) ReflectionTestUtils.invokeMethod(f, "isScopedTokenMisused", upload,
                new MockHttpServletRequest("POST", "/api/file/upload/h5")), "upload 票必须允许 H5 上传端点");
        assertTrue((Boolean) ReflectionTestUtils.invokeMethod(f, "isScopedTokenMisused", upload,
                new MockHttpServletRequest("GET", "/api/auth/info")), "upload 票不得换取会话信息");
    }
}
