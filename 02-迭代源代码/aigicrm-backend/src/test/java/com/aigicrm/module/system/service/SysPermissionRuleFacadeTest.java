package com.aigicrm.module.system.service;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.DtoShapeChecks;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.common.BusinessException;
import com.aigicrm.module.system.dto.SysPermissionRuleRequest;
import com.aigicrm.module.system.dto.SysPermissionRuleResponse;
import com.aigicrm.module.system.entity.SysPermissionRule;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 权限规则门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。接口级的钉比的是发出去的 JSON 和服务收到的实体，
 * 这里补上 JSON 看不出来的那一条：发出去的都是转过的，不是「类型强转一下、里面还是实体」。
 */
class SysPermissionRuleFacadeTest {

    private final SysPermissionRuleService ruleService = mock(SysPermissionRuleService.class);
    private final SysPermissionRuleFacade facade = new SysPermissionRuleFacade(ruleService);

    @Test
    void list_convertsEveryItem_nothingOfTheEntityIsLeft() {
        List<SysPermissionRule> rules = List.of(SampleValues.fill(SysPermissionRule.class));
        when(ruleService.list()).thenReturn(rules);

        List<SysPermissionRuleResponse> converted = facade.list();

        assertNotSame(rules, converted);
        assertEquals(AppJson.tree(rules), AppJson.tree(converted));
        DtoShapeChecks.assertNoEntityInside(converted, SysPermissionRule.class);
    }

    @Test
    void list_nothingFromTheService_staysNull() {
        when(ruleService.list()).thenReturn(null);

        assertNull(facade.list());
    }

    @Test
    void create_withARequiredFieldBlank_isRefusedBeforeReachingTheService() {
        SysPermissionRuleRequest blank = AppJson.mapper()
                .readValue(AppJson.text(SampleValues.fill(SysPermissionRule.class)), SysPermissionRuleRequest.class);
        blank.setRuleType("  ");

        BusinessException refused = assertThrows(BusinessException.class, () -> facade.create(blank));

        assertEquals("规则类型不能为空", refused.getMessage());
        verifyNoInteractions(ruleService);
    }

    @Test
    void update_convertsFirst_thenOverridesTheIdWithTheOneFromThePath() {
        SysPermissionRuleRequest request = AppJson.mapper()
                .readValue(AppJson.text(SampleValues.fill(SysPermissionRule.class)), SysPermissionRuleRequest.class);
        SysPermissionRule expected = AppJson.mapper().readValue(AppJson.text(request), SysPermissionRule.class);
        expected.setId(42L);

        facade.update(42L, request);

        ArgumentCaptor<SysPermissionRule> captor = ArgumentCaptor.forClass(SysPermissionRule.class);
        verify(ruleService).update(captor.capture());
        assertEquals(AppJson.tree(expected), AppJson.tree(captor.getValue()));
    }

    @Test
    void delete_passesTheIdThrough() {
        facade.delete(42L);

        verify(ruleService).delete(42L);
    }
}
