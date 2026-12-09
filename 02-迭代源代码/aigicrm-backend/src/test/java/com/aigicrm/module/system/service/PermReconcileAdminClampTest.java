package com.aigicrm.module.system.service;

import com.aigicrm.common.auth.AuthorizationService;
import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.common.scope.ScopeDecision;
import com.aigicrm.common.scope.ScopeRequest;
import com.aigicrm.security.SecurityUser;
import com.aigicrm.security.SecurityUtils;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * 【2026-12-10】权限对账里「集团内」槽的旧轨口径（批次 2b 变异自证带出来的缺口：此前没有用例）。
 * 旧轨解析出「全部」时，系统管理员保留全部；别的账号收口到本集团成员，对账行里不能再显示成「全量」。
 */
class PermReconcileAdminClampTest {

    @Test
    void withinGroupSlot_oldTrackAll_adminKeepsAll_othersAreClampedToTheGroup() {
        OrgScopeResolver legacyResolver = mock(OrgScopeResolver.class);
        AuthorizationService authService = mock(AuthorizationService.class);
        PermReconcileService svc = new PermReconcileService(
                legacyResolver,
                authService,
                mock(RolePermScopeService.class),
                mock(org.springframework.jdbc.core.JdbcTemplate.class),
                mock(org.springframework.beans.factory.ObjectProvider.class));
        // system 模块的槽不走按码配置的锚点，固定 OWNER，省得再桩一个锚点服务
        PermReconcileService.Slot slot = new PermReconcileService.Slot("system", "view", true,
                ScopeRequest.AnchorType.OWNER);
        when(legacyResolver.resolveScopeLegacy(any())).thenReturn(ScopeDecision.all());
        when(authService.actionCodeOf("system", "view")).thenReturn("system:view");
        when(authService.scopeWithinGroupForUser(any(SecurityUser.class), eq("system:view"), any()))
                .thenReturn(ScopeDecision.all());

        Map<String, Object> adminRow = svc.reconcileUser(user(7L, "admin"), slot);
        assertEquals(true, (Boolean) adminRow.get("oldAll"), "系统管理员：旧轨的「全部」原样保留");
        assertEquals("全量", adminRow.get("oldSize"));

        SecurityUser sales = user(8L, "06");
        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            m.when(SecurityUtils::getCurrentUser).thenReturn(sales);
            m.when(SecurityUtils::isAdmin).thenReturn(false);
            Map<String, Object> salesRow = svc.reconcileUser(sales, slot);
            assertEquals(false, (Boolean) salesRow.get("oldAll"), "别的账号：旧轨的「全部」收口到本集团成员");
            // 收口后可见的人是本集团成员；这里的库是替身，查出来是空的
            assertEquals(0, (int) salesRow.get("oldSize"));
        }
    }

    private static SecurityUser user(long id, String roleCode) {
        SecurityUser user = new SecurityUser();
        user.setUserId(id);
        user.setUsername("u" + id);
        user.setRoleCodes(List.of(roleCode));
        user.setCurrentGroupId(3L);
        return user;
    }
}
