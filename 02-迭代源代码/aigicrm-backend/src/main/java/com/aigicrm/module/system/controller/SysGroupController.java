package com.aigicrm.module.system.controller;

import com.aigicrm.common.Result;
import com.aigicrm.module.system.dto.SysGroupRequest;
import com.aigicrm.module.system.dto.SysGroupResponse;
import com.aigicrm.module.system.service.SysGroupFacade;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/system/groups")
@RequiredArgsConstructor
public class SysGroupController {

    private final SysGroupFacade groupFacade;

    @GetMapping
    @PreAuthorize("hasAuthority('system:group:view')")
    public Result<List<SysGroupResponse>> list() {
        // 【产品口径 2026-11-15】集团信息可见: system:group:view 由迁移默认授予所有角色(只读);
        // 写操作仅平台管理员
        return Result.ok(groupFacade.list());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('system:group:add')")
    public Result<Void> create(@RequestBody SysGroupRequest group) {
        groupFacade.create(group);
        return Result.ok();
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('system:group:edit')")
    public Result<Void> update(@PathVariable Long id, @RequestBody SysGroupRequest group) {
        groupFacade.update(id, group);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('system:group:delete')")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        groupFacade.delete(id);
        return Result.ok();
    }
}
