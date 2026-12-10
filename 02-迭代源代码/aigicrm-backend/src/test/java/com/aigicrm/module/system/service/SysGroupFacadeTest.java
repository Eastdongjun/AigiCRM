package com.aigicrm.module.system.service;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.DtoShapeChecks;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.module.system.dto.SysGroupRequest;
import com.aigicrm.module.system.dto.SysGroupResponse;
import com.aigicrm.module.system.entity.SysGroup;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.JsonNode;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 集团门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。接口级的钉比的是发出去的 JSON 和服务收到的实体，
 * 这里补上 JSON 看不出来的那一条：列表里都是转过的，不是「类型强转一下、里面还是实体」。
 */
class SysGroupFacadeTest {

    private final SysGroupService groupService = mock(SysGroupService.class);
    private final SysGroupFacade facade = new SysGroupFacade(groupService);

    @Test
    void list_convertsEveryItem_nothingOfTheEntityIsLeft() {
        List<SysGroup> groups = List.of(SampleValues.fill(SysGroup.class));
        when(groupService.list()).thenReturn(groups);
        JsonNode expected = AppJson.tree(groups);

        List<SysGroupResponse> converted = facade.list();

        assertNotSame(groups, converted);
        assertEquals(expected, AppJson.tree(converted));
        DtoShapeChecks.assertNoEntityInside(converted, SysGroup.class);
    }

    @Test
    void list_nothingFromTheService_staysNull() {
        when(groupService.list()).thenReturn(null);

        assertNull(facade.list());
    }

    @Test
    void update_convertsFirst_thenOverridesTheIdWithTheOneFromThePath() {
        SysGroupRequest request = AppJson.mapper()
                .readValue(AppJson.text(SampleValues.fill(SysGroup.class)), SysGroupRequest.class);
        SysGroup expected = AppJson.mapper().readValue(AppJson.text(request), SysGroup.class);
        expected.setId(42L);

        facade.update(42L, request);

        ArgumentCaptor<SysGroup> captor = ArgumentCaptor.forClass(SysGroup.class);
        verify(groupService).update(captor.capture());
        assertEquals(AppJson.tree(expected), AppJson.tree(captor.getValue()));
    }

    @Test
    void delete_passesTheIdThrough() {
        facade.delete(42L);

        verify(groupService).delete(42L);
    }
}
