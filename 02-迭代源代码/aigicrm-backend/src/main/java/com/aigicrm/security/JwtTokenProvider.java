package com.aigicrm.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;
import java.time.Duration;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtTokenProvider {
    // P0-5 batch A: duplicated string literals (Sonar java:S1192)
    private static final String LIT_USERNAME = "username";
    private static final String LIT_CURRENTGROUPID = "currentGroupId";
    /** 【AUTH-01 2026-12-30】签发时刻毫秒精度声明：JWT 标准 iat 只到秒，同秒改密无法区分新旧 token */
    private static final String CLAIM_IAT_MS = "iat_ms";


    @Value("${jwt.secret}")
    private String secret;

    @Value("${jwt.expiration}")
    private long expiration;

    @Value("${jwt.remember-expiration}")
    private long rememberExpiration;

    private final RedisTemplate<String, Object> redisTemplate;
    /** 【2026-08-14 安全 P0】撤销落库兜底：Redis 故障时黑名单改走 DB 查询，撤销不再 fail-open */
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    private static final String BLACKLIST_PREFIX = "jwt:blacklist:";

    /** 下载专用 token 有效期(1h)：够列表浏览/导出窗口，泄漏影响面有界 */
    private static final long DOWNLOAD_TOKEN_TTL_MS = 3600_000L;

    @PostConstruct
    public void init() {
        if ("dev-jwt-secret-do-not-use-in-production".equals(secret)) {
            log.warn("============================================");
            log.warn("⚠️  使用了开发环境默认 JWT 密钥，不安全！");
            log.warn("⚠️  生产环境请设置环境变量 JWT_SECRET");
            log.warn("============================================");
        }
        // 【2026-08-15 安全审计】jjwt 0.13.0 强制 HMAC 密钥 ≥256 位: 短密钥不在启动期报错,
        // 而是拖到首次登录才抛 WeakKeyException→500(测试环境实测踩坑)。启动即校验, 部署时 fail-fast
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                    "JWT_SECRET 长度不足 32 字节(256 位): jjwt 0.13.0 拒绝弱密钥, 请配置 ≥256 位随机密钥");
        }
    }

    private SecretKey getSigningKey() {
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        return Keys.hmacShaKeyFor(keyBytes);
    }

    public String generateToken(Long userId, String username, boolean rememberMe) {
        return generateToken(userId, username, rememberMe, null);
    }

    /** 【批④ 2026-08-10】带会话集团签发(多集团: 每个 token 独立当前集团, 切换=重签) */
    public String generateToken(Long userId, String username, boolean rememberMe, Long currentGroupId) {
        long exp = rememberMe ? rememberExpiration : expiration;
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + exp);

        var builder = Jwts.builder()
                .id(UUID.randomUUID().toString()) // jti: 会话撤销/黑名单用
                .subject(String.valueOf(userId))
                .claim(LIT_USERNAME, username)
                .issuedAt(now)
                .claim(CLAIM_IAT_MS, now.getTime())
                .expiration(expiryDate);
        if (currentGroupId != null) {
            builder.claim(LIT_CURRENTGROUPID, currentGroupId);
        }
        // 【2026-11-05 用户选 C"保持登录"】记住续期策略: 滑动续期(JwtAuthFilter 半寿命重签)需知道
        // 原 token 是 24h 还是 7d 档, 签发时写入 rm 声明(旧 token 无此声明=非保持登录档)
        if (rememberMe) {
            builder.claim("rm", true);
        }
        return builder.signWith(getSigningKey()).compact();
    }

    /** 【批④】token 携带的会话集团(旧 token 无 claim 返回 null, 由调用方回退最小集团) */
    /** token 是否为"保持登录"档(签发时 rememberMe=true; 旧 token 无 rm 声明=false) */
    public boolean isRememberMeFromToken(String token) {
        Claims claims = getClaims(token);
        return Boolean.TRUE.equals(claims.get("rm", Boolean.class));
    }

    /**
     * 【2026-11-05 用户选 C"保持登录"】滑动续期判定: 剩余寿命 < 该档半周期时续签。
     * 24h 档 = 活跃 12h 后开始换发; 7d 档 = 活跃 3.5 天后开始换发。活跃即续 ⇒ 掉线窗口=半周期不活跃。
     */
    public boolean shouldRenew(String token) {
        Claims claims = getClaims(token);
        java.util.Date exp = claims.getExpiration();
        if (exp == null) return false;
        long ttl = Boolean.TRUE.equals(claims.get("rm", Boolean.class)) ? rememberExpiration : expiration;
        long remaining = exp.getTime() - System.currentTimeMillis();
        return remaining > 0 && remaining < ttl / 2;
    }

    /** 滑动续期: 按 token 内原策略(userId/username/rm/当前集团)签发新 token(新 jti; 旧 token 自然到期) */
    public String renewToken(String token) {
        Claims claims = getClaims(token);
        boolean rm = Boolean.TRUE.equals(claims.get("rm", Boolean.class));
        Long groupId = claims.get(LIT_CURRENTGROUPID, Long.class);
        return generateToken(Long.parseLong(claims.getSubject()), claims.get(LIT_USERNAME, String.class), rm, groupId);
    }

    public Long getCurrentGroupIdFromToken(String token) {
        try {
            Claims claims = getClaims(token);
            Object v = claims.get(LIT_CURRENTGROUPID);
            return v == null ? null : Long.parseLong(String.valueOf(v));
        } catch (Exception e) {
            return null;
        }
    }

    public Long getUserIdFromToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
        return Long.parseLong(claims.getSubject());
    }

    /** token 内 username 声明(滑动续期/审计用) */
    public String getUsernameFromToken(String token) {
        Claims claims = getClaims(token);
        return claims != null ? claims.get(LIT_USERNAME, String.class) : null;
    }

    // ==================== 会话撤销/黑名单 (M2 2026-08-10) ====================

    private Claims getClaims(String token) {
        return Jwts.parser().verifyWith(getSigningKey()).build().parseSignedClaims(token).getPayload();
    }

    /** token 的 jti 声明(无则 null) */
    public String getJtiFromToken(String token) {
        Claims claims = getClaims(token);
        return claims != null ? claims.getId() : null;
    }

    /** jti 是否已被拉黑(注销后的会话立即失效)。
     *  【2026-08-14 安全 P0】DB 为权威判定：Redis 命中直接 true；miss/故障一律回查 DB 黑名单表——
     *  消除"Redis 重启/淘汰后 DB 黑名单行被忽略、已撤销 token 复活"的 fail-open 窗口（评审 P1-2 修复） */
    public boolean isBlacklisted(String jti) {
        // 【G3 2026-09-21 fail-closed】无 jti 的 token 永不可拉黑也无处追溯——自身签发恒有 jti,
        // 缺失即外来/伪造 token, 按已拉黑拒绝(纵深收紧, 原样放行属旁路)
        if (jti == null) return true;
        try {
            if (Boolean.TRUE.equals(redisTemplate.hasKey(BLACKLIST_PREFIX + jti))) {
                return true;
            }
        } catch (Exception e) {
            log.warn("isBlacklisted Redis 查询失败，回退 DB: {}", e.getMessage());
        }
        // Redis miss/异常 → DB 权威判定（uk_jti 索引命中，jti 行仅存活至 token 过期，代价可控）
        try {
            Integer n = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM sys_token_blacklist WHERE jti=? AND expires_at>NOW()",
                    Integer.class, jti);
            return n != null && n > 0;
        } catch (Exception dbEx) {
            // 【PR-01 P1-07 2026-09-18 fail-closed】撤销状态未知不得按"未拉黑"放行：
            // 返回 true 使 JwtAuthFilter 拒绝该 token（不可用≠可信任）。
            log.error("isBlacklisted DB 查询失败(撤销状态未知，按已拉黑拒绝): {}", dbEx.getMessage());
            return true;
        }
    }

    /** 拉黑一个 token(按 jti, TTL=剩余有效期)——注销即失效, 被盗 token 无法复用。
     *  【2026-08-14 安全 P0】DB 落库为主、Redis 为辅：落库失败视为撤销失败(抛异常, 不可静默) */
    public void blacklistToken(String token) {
        try {
            Claims claims = getClaims(token);
            String jti = claims.getId();
            long ttlMs = claims.getExpiration().getTime() - System.currentTimeMillis();
            if (jti == null || ttlMs <= 0) return;
            try {
                jdbc.update("INSERT INTO sys_token_blacklist (jti, user_id, expires_at) VALUES (?,?,?) " +
                                "ON DUPLICATE KEY UPDATE expires_at=VALUES(expires_at)",
                        jti, Long.parseLong(claims.getSubject()),
                        new java.sql.Timestamp(claims.getExpiration().getTime()));
                // 顺带清理过期行，防表无限增长
                jdbc.update("DELETE FROM sys_token_blacklist WHERE expires_at < NOW()");
            } catch (Exception dbEx) {
                log.error("拉黑 token 落库失败(撤销未完成): {}", dbEx.getMessage());
                throw new RuntimeException("注销失败：撤销服务暂不可用，请稍后重试", dbEx);
            }
            try {
                redisTemplate.opsForValue().set(BLACKLIST_PREFIX + jti, "1", Duration.ofMillis(ttlMs));
            } catch (Exception e) {
                log.warn("拉黑 token Redis 写失败(已落库, DB 兜底生效): {}", e.getMessage());
            }
        } catch (RuntimeException re) {
            throw re;
        } catch (Exception e) {
            log.error("解析 token 失败，无法拉黑: {}", e.getMessage());
        }
    }

    /** 【F3a-1b】java:S1192——JWT claim 键常量化(scope 达阈值; scene/pjti 顺手一并防后续再触)。 */
    private static final String CLAIM_SCOPE = "scope";
    private static final String CLAIM_SCENE = "scene";
    private static final String CLAIM_PJTI = "pjti";

    /** 短时下载专用 token：scope=download，1h 有效（<img> 缩略图/导出无法带 header，避免主 JWT 进 URL/日志）。
     *  【2026-10-27 深度检查修复】嵌入签发时主 token 的 jti(pjti)——主 token 注销拉黑后,
     *  其派生的下载 token 随之失效(JwtAuthFilter 联检), 不再"登出后 1h 内仍可下载" */
    public String generateDownloadToken(Long userId) {
        return generateDownloadToken(userId, null);
    }

    public String generateDownloadToken(Long userId, String parentJti) {
        Date now = new Date();
        JwtBuilder builder = Jwts.builder()
                .id(UUID.randomUUID().toString()) // 【修复 2026-08-10 P1-07】补充 jti，黑名单机制对下载 token 生效
                .subject(String.valueOf(userId))
                .claim(CLAIM_SCOPE, "download")
                .issuedAt(now)
                .claim(CLAIM_IAT_MS, now.getTime())
                .expiration(new Date(now.getTime() + DOWNLOAD_TOKEN_TTL_MS))
                .signWith(getSigningKey());
        if (parentJti != null && !parentJti.isBlank()) {
            builder.claim(CLAIM_PJTI, parentJti);
        }
        return builder.compact();
    }

    /** 下载 token 携带的父(主)token jti; 无该声明(历史 token)返回 null */
    public String getParentJtiFromToken(String token) {
        try {
            Claims claims = Jwts.parser().verifyWith(getSigningKey()).build().parseSignedClaims(token).getPayload();
            return claims.get(CLAIM_PJTI, String.class);
        } catch (JwtException | IllegalArgumentException e) {
            return null;
        }
    }

    /** 【F3a 2026-11-19】通用短时流转票: scope(download/upload) + scene(业务场景) + 自定义 TTL(分);
     *  与 download token 同签名体系, 主 token 撤销经 pjti 联检(黑名单机制对流转票同样生效)。 */
    public String generateTransferToken(Long userId, String parentJti, String scope, String scene, long ttlMinutes) {
        Date now = new Date();
        JwtBuilder builder = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(String.valueOf(userId))
                .claim(CLAIM_SCOPE, scope)
                .issuedAt(now)
                .claim(CLAIM_IAT_MS, now.getTime())
                .expiration(new Date(now.getTime() + ttlMinutes * 60_000L))
                .signWith(getSigningKey());
        if (parentJti != null && !parentJti.isBlank()) {
            builder.claim(CLAIM_PJTI, parentJti);
        }
        if (scene != null && !scene.isBlank()) {
            builder.claim(CLAIM_SCENE, scene);
        }
        return builder.compact();
    }

    /** 流转票的 scene 声明(无则 null)——upload 票消费端校验 scene=fabushi 用。 */
    public String getSceneFromToken(String token) {
        try {
            Claims claims = Jwts.parser().verifyWith(getSigningKey()).build().parseSignedClaims(token).getPayload();
            return claims.get(CLAIM_SCENE, String.class);
        } catch (JwtException | IllegalArgumentException e) {
            return null;
        }
    }

    // ==================== 改密后旧 token 失效 (P2-13 2026-08-10) ====================

    private static final String PWD_CHANGED_PREFIX = "jwt:pwd-changed:";
    /** 改密标记 TTL：覆盖"记住我"最长有效期，防 Redis 残留永久失效 */
    private static final long PWD_CHANGED_TTL_MS = 8L * 24 * 3600_000L;

    /** 记录用户密码变更时间(变更后所有早于该时刻签发的 token 立即失效)。
     *  【2026-08-14 安全 P0】Redis 写失败不再静默——撤销的权威依据已下沉到 sys_user.pwd_changed_at(DB 校验, JwtAuthFilter) */
    public void markPasswordChanged(Long userId) {
        if (userId == null) return;
        try {
            redisTemplate.opsForValue().set(PWD_CHANGED_PREFIX + userId,
                    String.valueOf(System.currentTimeMillis()), Duration.ofMillis(PWD_CHANGED_TTL_MS));
        } catch (Exception e) {
            log.error("markPasswordChanged Redis 写失败(已由 DB pwd_changed_at 兜底撤销): {}", e.getMessage());
        }
    }

    /** token 是否因"改密时间晚于签发时间"而失效。
     * 【PR-01 N-01 2026-09-18 fail-closed】Redis 故障时回查 DB pwd_changed_at；
     * 撤销状态未知一律按失效处理（与黑名单降级一致，不再"降级不失效"）。 */
    public boolean isInvalidatedByPasswordChange(String token) {
        Claims claims;
        try {
            claims = getClaims(token);
        } catch (Exception e) {
            // token 本身无法解析 → 调用方(JwtAuthFilter)按无效拒绝
            return true;
        }
        Long userId;
        try {
            userId = Long.parseLong(claims.getSubject());
        } catch (Exception e) {
            return true;
        }
        Long issuedMs = issuedAtMs(claims);
        // 【G3 2026-09-21 fail-closed】无 iat 无法证明签发晚于改密时刻——自身签发恒有 iat,
        // 缺失即外来/伪造 token, 按已失效拒绝(原 return false 属逃逸改密撤销的旁路)
        if (issuedMs == null) return true;
        try {
            Object changedAt = redisTemplate.opsForValue().get(PWD_CHANGED_PREFIX + userId);
            if (changedAt == null) return false;
            long changed = Long.parseLong(String.valueOf(changedAt));
            // 【AUTH-01 2026-12-30】毫秒精度比对（不再下取整到秒）：同秒改密旧 token 失效；
            // 新 token 的 iat_ms 晚于改密毫秒 → 同秒内新登录不被误判。历史 token 无 iat_ms 时退回 iat 秒值(秒初)。
            return issuedMs <= changed;
        } catch (Exception e) {
            log.warn("isInvalidatedByPasswordChange Redis 检查失败，回查 DB pwd_changed_at: {}", e.getMessage());
        }
        // Redis 不可用 → DB 落库时刻为权威（与改密/重置写库口径一致，见 AuthService.resetPassword）
        try {
            java.time.LocalDateTime dbChanged = jdbc.queryForObject(
                    "SELECT pwd_changed_at FROM sys_user WHERE id=? AND deleted=0",
                    java.time.LocalDateTime.class, userId);
            if (dbChanged == null) return false;
            long changedMs = dbChanged.atZone(java.time.ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli();
            return issuedMs <= changedMs;
        } catch (Exception dbEx) {
            log.error("isInvalidatedByPasswordChange DB 回查失败(改密撤销状态未知，按失效拒绝): {}", dbEx.getMessage());
            return true;
        }
    }

    /** 从 claims 取签发毫秒：优先 iat_ms；历史 token 退回 iat(秒精度)；都缺失返回 null。 */
    private static Long issuedAtMs(Claims claims) {
        Object iatMs = claims.get(CLAIM_IAT_MS);
        if (iatMs instanceof Number n) return n.longValue();
        Date iat = claims.getIssuedAt();
        return iat == null ? null : iat.getTime();
    }

    /** token 的签发毫秒时刻（解析失败返回 null；用于 DB 级改密撤销校验）。 */
    public Long getIssuedAtMsFromToken(String token) {
        try {
            return issuedAtMs(getClaims(token));
        } catch (Exception e) {
            return null;
        }
    }

    /** token 的签发时刻（解析失败返回 null；用于 DB 级改密撤销校验） */
    public java.util.Date getIssuedAtFromToken(String token) {
        try {
            return getClaims(token).getIssuedAt();
        } catch (Exception e) {
            return null;
        }
    }

    /** token 的 scope 声明（无则返回 null） */
    public String getScopeFromToken(String token) {
        try {
            Claims claims = Jwts.parser().verifyWith(getSigningKey()).build().parseSignedClaims(token).getPayload();
            return claims.get(CLAIM_SCOPE, String.class);
        } catch (JwtException | IllegalArgumentException e) {
            return null;
        }
    }

    public boolean validateToken(String token) {
        try {
            Jwts.parser().verifyWith(getSigningKey()).build().parseSignedClaims(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }
}
