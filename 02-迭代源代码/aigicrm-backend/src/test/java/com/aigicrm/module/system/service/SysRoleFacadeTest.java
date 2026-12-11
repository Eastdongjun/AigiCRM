package com.aigicrm.module.system.service;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.DtoShapeChecks;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.common.BusinessException;
import com.aigicrm.module.system.dto.SysRoleRequest;
import com.aigicrm.module.system.dto.SysRoleResponse;
import com.aigicrm.module.system.entity.SysRole;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 角色门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。接口级的钉比的是发出去的 JSON 和服务收到的实体，
 * 这里补上 JSON 看不出来的那一条：发出去的都是转过的，不是「类型强转一下、里面还是实体」。
 */
class SysRoleFacadeTest {

    private final SysRoleService roleService = mock(SysRoleService.class);
    private final SysRoleFacade facade = new SysRoleFacade(roleService);

    @Test
    void list_convertsEveryItem_nothingOfTheEntityIsLeft() {
        List<SysRole> roles = List.of(SampleValues.fill(SysRole.class));
        when(roleService.list()).thenReturn(roles);

        List<SysRoleResponse> converted = facade.list();

        assertNotSame(roles, converted);
        assertEquals(AppJson.tree(roles), AppJson.tree(converted));
        DtoShapeChecks.assertNoEntityInside(converted, SysRole.class);
    }

    @Test
    void getById_convertsItself_andItsLists_aMissingRoleStaysNull() {
        SysRole role = SampleValues.fill(SysRole.class);
        when(roleService.getById(7L)).thenReturn(role);
        when(roleService.getById(9L)).thenReturn(null);

        SysRoleResponse converted = facade.getById(7L);

        assertNotSame(role, converted);
        assertEquals(AppJson.tree(role), AppJson.tree(converted));
        DtoShapeChecks.assertNoEntityInside(converted, SysRole.class);
        assertNull(facade.getById(9L));
    }

    @Test
    void orgIdsOf_handsOutTheVeryListTheServicePutOnTheRole() {
        SysRole role = SampleValues.empty(SysRole.class);
        role.setOrgIds(List.of(3L, 5L));
        when(roleService.getById(7L)).thenReturn(role);

        assertSame(role.getOrgIds(), facade.orgIdsOf(7L));
    }

    @Test
    void create_withTheCodeBlank_isRefusedBeforeReachingTheService() {
        SysRoleRequest blank = AppJson.mapper()
                .readValue(AppJson.text(SampleValues.fill(SysRole.class)), SysRoleRequest.class);
        blank.setRoleCode("  ");

        BusinessException refused = assertThrows(BusinessException.class, () -> facade.create(blank));

        assertEquals("角色编码不能为空", refused.getMessage());
        verifyNoInteractions(roleService);
    }

    @Test
    void update_convertsFirst_thenOverridesTheIdWithTheOneFromThePath() {
        SysRoleRequest request = AppJson.mapper()
                .readValue(AppJson.text(SampleValues.fill(SysRole.class)), SysRoleRequest.class);
        SysRole expected = AppJson.mapper().readValue(AppJson.text(request), SysRole.class);
        expected.setId(42L);

        facade.update(42L, request);

        ArgumentCaptor<SysRole> captor = ArgumentCaptor.forClass(SysRole.class);
        verify(roleService).update(captor.capture());
        assertEquals(AppJson.tree(expected), AppJson.tree(captor.getValue()));
    }

    @Test
    void delete_passesTheIdThrough() {
        facade.delete(42L);

        verify(roleService).delete(42L);
    }
}
