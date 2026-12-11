package com.aigicrm.module.system.controller;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.system.service.SysPositionFacade;
import com.aigicrm.module.system.service.SysPositionService;
import com.aigicrm.security.SecurityUtils;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * 【P1 2026-09-29 复审修复】岗位权限规则 admin-only 守卫(控制器层)。
 * 旁路口径: 持 system:position:edit 的非 admin 经 PUT /{positionId}/rules
 * 绑定/解绑规则 = 改写岗位下用户数据/字段权限, 绕过 assignUserPositions 提权防护。
 */
class SysPositionRuleGuardControllerTest {

    private final SysPositionService positionService = mock(SysPositionService.class);
    /** 控制器现在经门面调服务（2026-12-11，CONTROLLER-ENTITY-CLEANUP-DELTA）：门面是真的，服务是替身 */
    private final SysPositionController controller = new SysPositionController(new SysPositionFacade(positionService));

    private static Map<String, List<Long>> body(List<Long> ruleIds) {
        Map<String, List<Long>> m = new HashMap<>();
        m.put("ruleIds", ruleIds);
        return m;
    }

    @Test
    void updateRules_codeHolder_passesThrough() {
        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(() -> SecurityUtils.hasAuthority("system:position:rule:edit")).thenReturn(true);
            controller.updateRules(9L, body(List.of(1L, 2L)));
        }
        verify(positionService).saveRules(9L, List.of(1L, 2L));
    }

    @Test
    void updateRules_admin_passesThrough() {
        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::isAdmin).thenReturn(true);
            controller.updateRules(9L, body(List.of(1L)));
        }
        verify(positionService).saveRules(9L, List.of(1L));
    }

    @Test
    void updateRules_admin_clearingRules_alsoAllowed() {
        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::isAdmin).thenReturn(true);
            controller.updateRules(9L, body(List.of()));
        }
        verify(positionService).saveRules(9L, List.of());
    }
}
