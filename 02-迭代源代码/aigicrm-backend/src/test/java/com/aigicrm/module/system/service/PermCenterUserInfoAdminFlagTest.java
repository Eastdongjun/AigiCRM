package com.aigicrm.module.system.service;

import com.aigicrm.security.SecurityUser;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 【2026-12-10】权限中心预览里「是不是管理员」这个标记的行为用例（批次 2b 变异自证带出来的缺口：此前没有用例）。
 * 前端权限中心靠这个标记决定「仅管理员可用的码」能不能勾，标记错了等于把拦截交给前端猜。
 */
class PermCenterUserInfoAdminFlagTest {

    private static Map<String, Object> userInfoOf(RolePermScopeService scopeService, String... roleCodes) {
        PermCenterService svc = new PermCenterService(null, null, scopeService, null, null, null, null, null, null, null);
        SecurityUser target = new SecurityUser();
        target.setUserId(5L);
        target.setRoleCodes(List.of(roleCodes));
        return ReflectionTestUtils.invokeMethod(svc, "buildUserInfo", target);
    }

    @Test
    void adminFlag_isTrueOnlyWhenTheUserHasTheAdminRole() {
        RolePermScopeService scopeService = mock(RolePermScopeService.class);
        when(scopeService.effectiveScopeCode(any(), any(), any())).thenReturn("self");

        assertEquals(true, userInfoOf(scopeService, "admin").get("admin"), "有 admin 角色 → true");
        assertEquals(false, userInfoOf(scopeService, "06").get("admin"), "只有别的角色 → false");
        assertEquals(false, userInfoOf(scopeService).get("admin"), "一个角色都没有 → false");
    }
}
