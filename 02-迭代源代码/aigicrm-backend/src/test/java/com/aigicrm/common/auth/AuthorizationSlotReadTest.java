package com.aigicrm.common.auth;

import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.common.scope.ScopeRequest;
import com.aigicrm.module.system.entity.SysPosition;
import com.aigicrm.module.system.service.RolePermScopeService;
import com.aigicrm.security.SecurityUser;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 【2026-12-29 P1 修复】AuthorizationService 读值口径回归：
 * grantRowsForUser 补 POSITION 主体（与 GrantReader.subjectsOf 同口径）、主体优先级 USER>POSITION>ROLE、
 * 槽级展示（legacyScopeCodeForSlot/anchorForSlot）与鉴权 grantsForSlot 同源。
 */
class AuthorizationSlotReadTest {

    private static Map<String, Object> row(String subjectType, String subjectId, String scopeType, String anchor) {
        Map<String, Object> m = new HashMap<>();
        m.put("subject_type", subjectType);
        m.put("subject_id", subjectId);
        m.put("scope_type", scopeType);
        m.put("anchor", anchor);
        return m;
    }

    private static SecurityUser userWithPosition() {
        SecurityUser u = new SecurityUser();
        u.setUserId(7L);
        u.setUsername("u7");
        u.setRoleCodes(List.of("06"));
        u.setPermissions(new java.util.LinkedHashSet<>(List.of("customer:view")));
        SysPosition p = new SysPosition();
        p.setId(77L);
        p.setName("大区经理");
        u.setPositions(List.of(p));
        return u;
    }

    @Test
    void grantRowsForUser_includesPositionSubject_andPrefersPositionOverRole() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        PermActionRegistry registry = mock(PermActionRegistry.class);
        GrantReader reader = mock(GrantReader.class);
        AuthorizationService svc = new AuthorizationService(registry, reader, mock(ScopeSpecResolver.class),
                mock(OrgScopeResolver.class), mock(RolePermScopeService.class), mock(com.aigicrm.module.system.service.SysConfigService.class), jdbc);
        SecurityUser u = userWithPosition();
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(List.of(
                row("ROLE", "06", "ALL", "ORG"),
                row("POSITION", "77", "SELF", "OWNER")));

        assertEquals("self", svc.legacyScopeCodeForCode(u, "customer:view"), "岗位级覆盖角色级（USER>POSITION>ROLE）");
        assertEquals(ScopeRequest.AnchorType.OWNER, svc.anchorForUser(u, "customer:view"));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc, org.mockito.Mockito.atLeastOnce()).queryForList(sql.capture(), args.capture());
        assertTrue(sql.getAllValues().stream().anyMatch(s -> s.contains("POSITION")), "SQL 应包含 POSITION 主体条件");
        List<Object> flat = java.util.Arrays.asList(args.getAllValues().get(args.getAllValues().size() - 1));
        assertTrue(flat.contains("77"), "应绑定岗位编号 77: " + flat);
    }

    @Test
    void slotRead_usesSlotAggregationAndSubjectPriority() {
        PermActionRegistry registry = mock(PermActionRegistry.class);
        GrantReader reader = mock(GrantReader.class);
        AuthorizationService svc = new AuthorizationService(registry, reader, mock(ScopeSpecResolver.class),
                mock(OrgScopeResolver.class), mock(RolePermScopeService.class),
                mock(com.aigicrm.module.system.service.SysConfigService.class), mock(JdbcTemplate.class));
        SecurityUser u = userWithPosition();
        when(registry.codeOf("customer", "view")).thenReturn("customer:view");
        when(registry.slotOf("customer:view")).thenReturn(new String[]{"customer", "view"});
        when(registry.codesOf("customer", "view")).thenReturn(List.of("customer:view"));
        when(reader.grantsOf(any(), eq("customer:view"))).thenReturn(List.of(
                new GrantReader.GrantRow("ALL", "ORG", "ROLE", "06", "customer:view", null),
                new GrantReader.GrantRow("MY_DEPT_SUB", "ORG", "POSITION", "77", "customer:view", null)));

        assertEquals("dept", svc.legacyScopeCodeForSlot(u, "customer", "view"), "槽级展示=岗位级覆盖角色级");
        assertEquals(ScopeRequest.AnchorType.ORG, svc.anchorForSlot(u, "customer", "view"));
    }
}
