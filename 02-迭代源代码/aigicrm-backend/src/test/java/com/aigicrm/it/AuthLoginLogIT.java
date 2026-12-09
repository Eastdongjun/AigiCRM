package com.aigicrm.it;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 【P0 2026-12-09】登录成功后写一行登录日志——在真库上走一遍。
 *
 * <p>写库这一步从控制器搬进了 SysLogService.recordLogin。单测里接的是替身；这里走真实的登录接口，
 * 确认应用上下文里新的接线是通的：登录照样签发令牌，操作日志表里多出这一行，内容与搬之前相同。</p>
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AuthLoginLogIT extends AbstractRealDbIT {

    private static final int TYPE_COMPANY = 1;

    private ItFixtures fx;
    private String username;

    @BeforeAll
    void seed() {
        fx = newFixtures();
        fx.ensureMainGroup();
        long company = fx.dept("公司", 0, TYPE_COMPANY);
        username = fx.usernameOf(fx.user("登录人", company, null, null));
    }

    @AfterAll
    void clean() {
        fx.cleanup();
    }

    @Test
    void aSuccessfulLoginLeavesOneLogRow() throws Exception {
        long before = logRows().size();

        String token = login(fx, username);

        assertNotNull(token, "登录照样签发令牌");
        List<Map<String, Object>> rows = logRows();
        assertEquals(before + 1, rows.size(), "登录一次写一行");
        Map<String, Object> row = rows.get(rows.size() - 1);
        assertEquals(username, row.get("username"));
        assertEquals("登录", row.get("module"));
        assertEquals("登录", row.get("action"));
        assertEquals("Unknown", row.get("detail"), "模拟的请求没带浏览器标识");
        assertEquals("127.0.0.1", row.get("ip"));
        assertNull(row.get("user_id"), "登录时还没有登录态，不记操作人编号");
    }

    /** 操作日志表只增不删（库一级有触发器拦着），所以按账号名取，看最后一次登录写的那一行 */
    private List<Map<String, Object>> logRows() {
        return appJdbc.queryForList(
                "SELECT username, module, action, detail, ip, user_id FROM sys_log WHERE username = ? ORDER BY id",
                username);
    }
}
