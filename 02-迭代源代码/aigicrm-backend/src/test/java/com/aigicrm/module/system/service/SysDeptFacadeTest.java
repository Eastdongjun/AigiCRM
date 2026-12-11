package com.aigicrm.module.system.service;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.DtoShapeChecks;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.common.BusinessException;
import com.aigicrm.module.system.dto.SysDeptRequest;
import com.aigicrm.module.system.dto.SysDeptResponse;
import com.aigicrm.module.system.entity.SysDept;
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
 * 部门门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。接口级的钉比的是发出去的 JSON 和服务收到的实体，
 * 这里补上 JSON 看不出来的那一条：整棵树都是转过的，没有哪一层是「类型强转一下、里面还是实体」。
 */
class SysDeptFacadeTest {

    private final SysDeptService deptService = mock(SysDeptService.class);
    private final SysDeptFacade facade = new SysDeptFacade(deptService);

    @Test
    void tree_convertsEveryLevel_nothingOfTheEntityIsLeft() {
        SysDept leaf = SampleValues.fill(SysDept.class);
        SysDept branch = SampleValues.empty(SysDept.class);
        branch.setChildren(List.of(leaf));
        List<SysDept> tree = List.of(branch);
        when(deptService.tree()).thenReturn(tree);

        List<SysDeptResponse> converted = facade.tree();

        assertNotSame(tree, converted);
        assertEquals(AppJson.tree(tree), AppJson.tree(converted));
        DtoShapeChecks.assertNoEntityInside(converted, SysDept.class);
        assertSame(SysDeptResponse.class, converted.get(0).getChildren().get(0).getClass());
    }

    @Test
    void read_nothingFromTheService_staysNull() {
        when(deptService.tree()).thenReturn(null);
        when(deptService.list()).thenReturn(null);

        assertNull(facade.tree());
        assertNull(facade.list());
    }

    @Test
    void update_withABlankName_isRefusedBeforeReachingTheService() {
        SysDeptRequest blank = new SysDeptRequest();
        blank.setDeptName("  ");

        BusinessException refused = assertThrows(BusinessException.class, () -> facade.update(7L, blank));

        assertEquals("部门名称不能为空", refused.getMessage());
        verifyNoInteractions(deptService);
    }

    @Test
    void update_convertsFirst_thenOverridesTheIdWithTheOneFromThePath() {
        SysDeptRequest request = AppJson.mapper()
                .readValue(AppJson.text(SampleValues.fill(SysDept.class)), SysDeptRequest.class);
        SysDept expected = AppJson.mapper().readValue(AppJson.text(request), SysDept.class);
        expected.setId(42L);

        facade.update(42L, request);

        ArgumentCaptor<SysDept> captor = ArgumentCaptor.forClass(SysDept.class);
        verify(deptService).update(captor.capture());
        assertEquals(AppJson.tree(expected), AppJson.tree(captor.getValue()));
    }

    @Test
    void delete_passesTheIdThrough() {
        facade.delete(42L);

        verify(deptService).delete(42L);
    }
}
