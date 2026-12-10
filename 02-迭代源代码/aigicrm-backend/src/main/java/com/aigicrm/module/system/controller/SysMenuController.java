package com.aigicrm.module.system.controller;
import org.springframework.security.access.prepost.PreAuthorize;

import com.aigicrm.common.Result;
import com.aigicrm.module.system.dto.SysMenuResponse;
import com.aigicrm.module.system.service.SysMenuFacade;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/system/menus")
@RequiredArgsConstructor
public class SysMenuController {

    private final SysMenuFacade menuFacade;

    @PreAuthorize("hasAuthority('system:menu:view')")
    @GetMapping("/tree")
    public Result<List<SysMenuResponse>> tree() {
        return Result.ok(menuFacade.tree());
    }
}
