package com.aigicrm.common.util;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Bearer 令牌提取的行为钉：与原 AuthController 内联写法逐字等价（无头/非 Bearer → null）。 */
class AuthHeadersTest {

    private MockHttpServletRequest requestWith(String authorization) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (authorization != null) request.addHeader(AuthHeaders.HEADER_AUTHORIZATION, authorization);
        return request;
    }

    @Test
    void extractsTokenFromBearerHeader() {
        assertEquals("abc.def.ghi", AuthHeaders.bearerTokenOf(requestWith("Bearer abc.def.ghi")));
    }

    @Test
    void missingHeaderYieldsNull() {
        assertNull(AuthHeaders.bearerTokenOf(requestWith(null)));
    }

    @Test
    void nonBearerSchemeYieldsNull() {
        assertNull(AuthHeaders.bearerTokenOf(requestWith("Basic dXNlcjpwYXNz")));
        assertNull(AuthHeaders.bearerTokenOf(requestWith("BearerX abc")));
    }

    @Test
    void bareSchemeKeepsOriginalEmptyTokenBehaviour() {
        // 原内联写法对 "Bearer " 返回空串（substring(7)），这里保持逐字一致
        assertEquals("", AuthHeaders.bearerTokenOf(requestWith("Bearer ")));
    }
}
