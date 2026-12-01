package com.aigicrm.common.util;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Authorization 头的单一出处：头名、Bearer 方案前缀与取令牌逻辑。
 *
 * <p>此前各控制器各写一遍 {@code "Authorization"} / {@code "Bearer "} 字面量
 * （Sonar java:S1192），截取长度还靠手数 7；这里统一成常量 + 一个方法，
 * 非 Bearer 方案一律按"未带令牌"处理，由调用方决定是 401 还是匿名放行。</p>
 */
public final class AuthHeaders {

    /** 标准 JWT / OAuth 承载头名。 */
    public static final String HEADER_AUTHORIZATION = "Authorization";
    /** Bearer 方案前缀（含尾随空格）。 */
    public static final String PREFIX_BEARER = "Bearer ";

    private AuthHeaders() {
    }

    /** 取 Bearer 令牌；没有头、或方案不是 Bearer 时返回 null。 */
    public static String bearerTokenOf(HttpServletRequest request) {
        String auth = request.getHeader(HEADER_AUTHORIZATION);
        return auth != null && auth.startsWith(PREFIX_BEARER)
                ? auth.substring(PREFIX_BEARER.length())
                : null;
    }
}
