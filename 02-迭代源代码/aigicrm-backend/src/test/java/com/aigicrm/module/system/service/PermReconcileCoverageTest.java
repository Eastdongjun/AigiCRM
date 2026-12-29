package com.aigicrm.module.system.service;

import com.aigicrm.common.auth.AuthorizationService;
import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.common.scope.ScopeDecision;
import com.aigicrm.common.scope.ScopeRequest;
import com.aigicrm.security.SecurityUser;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 【2026-12-29 修复】对账槽覆盖全部 scope_required 码（此前漏 3 个：fabushi:file:delete / file:version:rollback /
 * system:base:scope），customer 槽锚点改读生产同源 effectiveAnchor，基础范围槽旧基线走 resolveLegacyDefault。
 */
class PermReconcileCoverageTest {

    private static PermReconcileService svc(OrgScopeResolver legacy, AuthorizationService auth) {
        return new PermReconcileService(legacy, auth, mock(RolePermScopeService.class),
                mock(JdbcTemplate.class), mock(org.springframework.beans.factory.ObjectProvider.class));
    }

    @Test
    void slot_notHeldByUser_isSkippedAsMatch_andInternalCodesAlwaysCompared() {
        // 【2026-12-29 修复】权限中心为准：用户未持有的权限码不参与范围对账（未勾选=无此功能，不算差异）
        OrgScopeResolver legacy = mock(OrgScopeResolver.class);
        AuthorizationService auth = mock(AuthorizationService.class);
        PermReconcileService s = svc(legacy, auth);
        SecurityUser su = new SecurityUser();
        su.setUserId(991203L);
        su.setUsername("trial_user");
        su.setPermissions(new HashSet<>(List.of("customer:view")));

        var skipped = s.reconcileUser(su, new PermReconcileService.Slot(
                "file", "version_rollback", false, ScopeRequest.AnchorType.OWNER, "file:version:rollback"));
        assertTrue((Boolean) skipped.get("match"), "未持有码 → 跳过且记为 match");
        assertEquals(true, skipped.get("skipped"));
        assertEquals("file:version:rollback", skipped.get("code"));
        verify(legacy, never()).resolveScopeLegacy(any());
        verify(auth, never()).scopeForUser(any(SecurityUser.class), eq("file:version:rollback"), any());

        // 系统内部范围码（不在菜单权限集里）恒参与对账，不被跳过
        ScopeDecision d = new ScopeDecision();
        d.setVisibleUserIds(List.of(991203L));
        d.setVisibleDeptIds(List.of());
        when(legacy.resolveLegacyDefault(su)).thenReturn(d);
        when(auth.scopeForUser(any(SecurityUser.class), eq("system:base:scope"), eq(ScopeRequest.AnchorType.OWNER)))
                .thenReturn(d);
        var internalRow = s.reconcileUser(su, new PermReconcileService.Slot(
                "system", "base_scope", false, ScopeRequest.AnchorType.OWNER, "system:base:scope"));
        assertTrue((Boolean) internalRow.get("match"));
        assertTrue(internalRow.get("skipped") == null, "内部范围码不被跳过");
        verify(legacy).resolveLegacyDefault(su);
    }

    @Test
    @SuppressWarnings("unchecked")
    void slots_coverAll31ScopeRequiredCodes() {
        PermReconcileService s = svc(mock(OrgScopeResolver.class), mock(AuthorizationService.class));
        List<PermReconcileService.Slot> slots =
                (List<PermReconcileService.Slot>) ReflectionTestUtils.getField(s, "SLOTS");
        Set<String> codes = new HashSet<>();
        for (PermReconcileService.Slot slot : slots) {
            if (slot.code() != null) codes.add(slot.code());
        }
        // 【2026-12-29】sea:export 为视图别名（范围跟随 sea:view，由 sea:view 槽覆盖），不单独对账；
        // 直配范围码 31 个（DB 中 scope_required=1 含别名共 32 个）
        assertEquals(31, codes.size(), "应覆盖全部 31 个直配 scope_required=1 动作码");
        assertTrue(codes.containsAll(List.of("fabushi:file:delete", "file:version:rollback", "system:base:scope")));
        assertTrue(codes.contains("sea:view"), "公海槽由 sea:view 覆盖");
        assertTrue(!codes.contains("sea:export"), "sea:export 为视图别名跟随 sea:view，不单独对账");
    }

    @Test
    void customerSlot_anchorFollowsEffectiveAnchor() {
        OrgScopeResolver legacy = mock(OrgScopeResolver.class);
        AuthorizationService auth = mock(AuthorizationService.class);
        RolePermScopeService roleScope = mock(RolePermScopeService.class);
        PermReconcileService s = new PermReconcileService(legacy, auth, roleScope,
                mock(JdbcTemplate.class), mock(org.springframework.beans.factory.ObjectProvider.class));
        SecurityUser su = new SecurityUser();
        su.setUserId(7L);
        su.setUsername("NO007");
        when(roleScope.anchorOf(su, "customer", "view")).thenReturn(ScopeRequest.AnchorType.OWNER);
        when(legacy.effectiveAnchor(su, "customer", "view", ScopeRequest.AnchorType.OWNER))
                .thenReturn(ScopeRequest.AnchorType.ORG);
        ScopeDecision d = new ScopeDecision();
        d.setVisibleUserIds(List.of(7L, 88L));
        d.setVisibleDeptIds(List.of(10L));
        when(legacy.resolveScopeLegacy(any())).thenReturn(d);
        when(auth.actionCodeOf("customer", "view")).thenReturn("customer:view");
        when(auth.scopeForUser(any(SecurityUser.class), eq("customer:view"), eq(ScopeRequest.AnchorType.ORG)))
                .thenReturn(d);

        var row = s.reconcileUser(su, new PermReconcileService.Slot("customer", "view", false, null, "customer:view"));
        assertEquals("ORG", row.get("anchor"), "customer 对账锚点=生产同源 effectiveAnchor（授予表锚）");
        assertTrue((Boolean) row.get("match"));
        verify(auth).scopeForUser(any(SecurityUser.class), eq("customer:view"), eq(ScopeRequest.AnchorType.ORG));
    }

    @Test
    void baseScopeSlot_oldTrackUsesLegacyDefault_andNewTrackUsesGrantCode() {
        OrgScopeResolver legacy = mock(OrgScopeResolver.class);
        AuthorizationService auth = mock(AuthorizationService.class);
        PermReconcileService s = svc(legacy, auth);
        SecurityUser su = new SecurityUser();
        su.setUserId(7L);
        su.setUsername("NO007");
        ScopeDecision d = new ScopeDecision();
        d.setVisibleUserIds(List.of(7L));
        d.setVisibleDeptIds(List.of());
        when(legacy.resolveLegacyDefault(su)).thenReturn(d);
        when(auth.scopeForUser(any(SecurityUser.class), eq("system:base:scope"), eq(ScopeRequest.AnchorType.OWNER)))
                .thenReturn(d);

        var row = s.reconcileUser(su, new PermReconcileService.Slot(
                "system", "base_scope", false, ScopeRequest.AnchorType.OWNER, "system:base:scope"));
        assertTrue((Boolean) row.get("match"));
        verify(legacy).resolveLegacyDefault(su);
        verify(legacy, never()).resolveScopeLegacy(any());
    }
}
