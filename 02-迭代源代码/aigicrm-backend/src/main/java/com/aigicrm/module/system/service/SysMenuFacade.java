package com.aigicrm.module.system.service;

import com.aigicrm.module.system.dto.SysMenuResponse;
import com.aigicrm.module.system.entity.SysMenu;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 菜单树接口的门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）：
 * 把 {@link SysMenuService} 给的实体转成出参，让控制器不直接用实体。原来的服务不动；这里只做转换。
 */
@Service
@RequiredArgsConstructor
public class SysMenuFacade {

    private final SysMenuService menuService;

    public List<SysMenuResponse> tree() {
        return toResponses(menuService.tree());
    }

    /** null 进 null 出；空的照旧是空的。公开静态，钉直接调它 */
    public static List<SysMenuResponse> toResponses(List<SysMenu> menus) {
        if (menus == null) {
            return null;
        }
        return menus.stream().map(SysMenuFacade::toResponse).toList();
    }

    public static SysMenuResponse toResponse(SysMenu menu) {
        if (menu == null) {
            return null;
        }
        SysMenuResponse response = new SysMenuResponse();
        response.setId(menu.getId());
        response.setParentId(menu.getParentId());
        response.setMenuName(menu.getMenuName());
        response.setMenuType(menu.getMenuType());
        response.setPath(menu.getPath());
        response.setComponent(menu.getComponent());
        response.setPermission(menu.getPermission());
        response.setIcon(menu.getIcon());
        response.setSortOrder(menu.getSortOrder());
        response.setVisible(menu.getVisible());
        response.setStatus(menu.getStatus());
        response.setCreatedAt(menu.getCreatedAt());
        response.setChildren(toResponses(menu.getChildren()));
        return response;
    }
}
