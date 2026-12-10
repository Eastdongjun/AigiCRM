package com.aigicrm.module.system.controller;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.ControllerHttpSupport;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.module.system.entity.SysMenu;
import com.aigicrm.module.system.service.SysMenuService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * 菜单树接口对外的 JSON（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210，清控制器之前先钉）。
 * 搬之前，控制器把服务给的实体原样发出去；搬之后，经门面转成 Response 再发出去。
 * 这个文件在两种情况下都原样跑、一个字不改：发出去的 JSON 必须和服务给的那份一模一样。
 */
class SysMenuControllerShapeTest {

    private final SysMenuService menuService = mock(SysMenuService.class);
    private final MockMvc mockMvc =
            ControllerHttpSupport.mockMvc(SysMenuController.class, Map.of(SysMenuService.class, menuService));

    @Test
    void tree_isSentExactlyAsTheServiceGivesIt() {
        List<SysMenu> tree = List.of(SampleValues.fill(SysMenu.class));
        when(menuService.tree()).thenReturn(tree);
        JsonNode expected = AppJson.tree(tree);

        assertEquals(expected, ControllerHttpSupport.data(mockMvc, get("/api/system/menus/tree")),
                "服务给的树里有子节点、有各种类型的字段，发出去应该逐字段一样");
    }

    @Test
    void tree_noMenus_isAnEmptyArray() {
        when(menuService.tree()).thenReturn(List.of());

        assertEquals(AppJson.tree(List.of()), ControllerHttpSupport.data(mockMvc, get("/api/system/menus/tree")));
    }

    @Test
    void tree_nothingFromTheService_staysNull() {
        when(menuService.tree()).thenReturn(null);

        assertEquals(AppJson.tree(null), ControllerHttpSupport.data(mockMvc, get("/api/system/menus/tree")));
    }
}
