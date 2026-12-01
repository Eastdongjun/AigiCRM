package com.aigicrm.module.incentive.controller;

import com.aigicrm.common.auth.PermEpochService;
import com.aigicrm.module.incentive.service.IncentiveService;
import com.aigicrm.module.system.service.SysRuleVersionService;
import com.aigicrm.security.SecurityAuditService;
import com.aigicrm.security.SecurityUtils;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 【P4.2 2026-11-27】激励专项授权写点必须推进权限版本，否则双端已开页面不会刷新。 */
class IncentivePermissionControllerEpochTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final IncentiveService incentiveService = mock(IncentiveService.class);
    private final SysRuleVersionService ruleVersionService = mock(SysRuleVersionService.class);
    private final SecurityAuditService securityAuditService = mock(SecurityAuditService.class);
    private final IncentivePermissionController controller = new IncentivePermissionController(
            jdbc, incentiveService, ruleVersionService, securityAuditService);

    @Test
    void grantAndRevoke_markPermissionEpoch() {
        PermEpochService epoch = mock(PermEpochService.class);
        ReflectionTestUtils.setField(controller, "permEpochService", epoch);
        Map<String, Object> oldRow = new HashMap<>();
        oldRow.put("can_view_shared", 1);
        oldRow.put("can_view_all", 0);
        oldRow.put("can_edit", 1);
        oldRow.put("can_delete", 0);
        when(jdbc.queryForList(anyString(), any(Object[].class)))
                .thenReturn(List.of(), List.of(oldRow));

        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            m.when(SecurityUtils::getCurrentUserId).thenReturn(1L);
            Map<String, Object> body = new HashMap<>();
            body.put("userIds", List.of(7L));
            body.put("canViewShared", 1);
            body.put("canViewAll", 1);
            body.put("canEdit", 1);
            body.put("canDelete", 1);
            controller.grant(body);
            controller.revoke(7L);
        }

        verify(epoch, times(2)).markChanged();
    }
}
