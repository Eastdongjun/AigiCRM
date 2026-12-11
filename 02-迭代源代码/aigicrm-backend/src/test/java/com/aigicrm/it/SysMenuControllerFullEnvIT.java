package com.aigicrm.it;

import com.aigicrm.module.system.controller.SysMenuController;
import com.aigicrm.module.system.entity.SysMenu;
import com.aigicrm.module.system.service.SysMenuService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 完整环境的钉】菜单控制器在真应用上端到端打一遍（2026-12-11）。
 * 底座和四类断言的说明见 {@link AbstractControllerFullEnvIT}。
 *
 * <p>菜单控制器只有一个读接口，钉的是：登记没变；有权限码的人拿到的树 = 服务给的同一个人的树（在真库的菜单数据上、
 * 经应用登记的消息转换器发出来，带子菜单）；没有权限码的人 403；配了字段规则的人照样拿得到树、被隐藏的字段
 * 连子菜单里都不剩。</p>
 */
class SysMenuControllerFullEnvIT extends AbstractControllerFullEnvIT {

    private static final String VIEW = "system:menu:view";
    private static final String TREE = "/api/system/menus/tree";
    /** 被隐藏的字段：菜单的前端组件路径 */
    private static final String HIDDEN = "component";

    private long viewer;
    private long outsider;
    private long ruleBound;

    @BeforeAll
    void seed() {
        viewer = userWith("菜单查看", VIEW);
        outsider = userWith("菜单无权限");
        ruleBound = userWith("菜单隐藏组件", VIEW);
        bindRule(ruleBound, "菜单隐藏组件", "field_visible", "customer", "{\"hidden\":[\"" + HIDDEN + "\"]}");
    }

    @Test
    void registeredEndpoints_areExactlyTheRecordedOnes() {
        assertEndpoints(SysMenuController.class, "GET /api/system/menus/tree=tree");
    }

    @Test
    void theTreeSentOut_equalsWhatTheServiceGivesTheSameUser() throws Exception {
        Reply reply = call(viewer, get(TREE));

        assertDataEqualsService(viewer, reply, this::tree, "有权限码的人调菜单树");
        assertTreeIsReal(assertOk(reply, "菜单树").path("data"));
    }

    @Test
    void aUserWithoutThePermissionCode_isDenied() throws Exception {
        assertDeniedByPermission(call(outsider, get(TREE)), "没有权限码的人调菜单树");
    }

    @Test
    void aUserWithAHiddenFieldRule_getsTheTreeWithoutThatFieldAnywhere() throws Exception {
        assertFilteredLikeService(ruleBound, call(ruleBound, get(TREE)), HIDDEN, this::tree, "配了隐藏「" + HIDDEN + "」的人调菜单树");
    }

    /** 这棵树得是真的菜单数据：根一层非空、根下面有子菜单——否则「发出去的 = 服务给的」比的是两棵空树 */
    private static void assertTreeIsReal(JsonNode tree) {
        assertTrue(tree.isArray() && tree.size() > 0, "菜单树的根一层应是一个非空数组");
        boolean nested = false;
        for (JsonNode root : tree) {
            nested = nested || (root.path("children").isArray() && root.path("children").size() > 0);
        }
        assertTrue(nested, "根菜单下面应有子菜单");
    }

    private List<SysMenu> tree() {
        return applicationContext.getBean(SysMenuService.class).tree();
    }
}
