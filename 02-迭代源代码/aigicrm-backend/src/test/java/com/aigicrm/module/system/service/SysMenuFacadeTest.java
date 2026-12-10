package com.aigicrm.module.system.service;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.DtoShapeChecks;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.module.system.dto.SysMenuResponse;
import com.aigicrm.module.system.entity.SysMenu;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 菜单门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。接口级的钉比的是发出去的 JSON，
 * 这里补上 JSON 看不出来的那一条：整棵树都是转过的，没有哪一层是「类型强转一下、里面还是实体」。
 */
class SysMenuFacadeTest {

    private final SysMenuService menuService = mock(SysMenuService.class);
    private final SysMenuFacade facade = new SysMenuFacade(menuService);

    @Test
    void tree_convertsEveryLevel_nothingOfTheEntityIsLeft() {
        List<SysMenu> tree = List.of(SampleValues.fill(SysMenu.class));
        when(menuService.tree()).thenReturn(tree);
        JsonNode expected = AppJson.tree(tree);

        List<SysMenuResponse> converted = facade.tree();

        assertNotSame(tree, converted);
        assertEquals(expected, AppJson.tree(converted));
        DtoShapeChecks.assertNoEntityInside(converted, SysMenu.class);
    }

    @Test
    void tree_nothingFromTheService_staysNull() {
        when(menuService.tree()).thenReturn(null);

        assertNull(facade.tree());
    }
}
