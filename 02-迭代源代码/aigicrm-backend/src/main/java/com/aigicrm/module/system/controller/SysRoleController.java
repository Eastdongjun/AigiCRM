package com.aigicrm.module.system.controller;

import com.aigicrm.common.Result;
import com.aigicrm.module.system.dto.SysRoleRequest;
import com.aigicrm.module.system.dto.SysRoleResponse;
import com.aigicrm.module.system.service.SysRoleFacade;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/system/roles")
@RequiredArgsConstructor
public class SysRoleController {

    private final SysRoleFacade roleFacade;

    @GetMapping
    @PreAuthorize("hasAuthority('system:role:view')")
    public Result<List<SysRoleResponse>> list() {
        return Result.ok(roleFacade.list());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('system:role:view')")
    public Result<SysRoleResponse> getById(@PathVariable Long id) {
        return Result.ok(roleFacade.getById(id));
    }

    @GetMapping("/{id}/orgs")
    @PreAuthorize("hasAuthority('system:role:view')")
    public Result<List<Long>> getOrgs(@PathVariable Long id) {
        return Result.ok(roleFacade.orgIdsOf(id));
    }

    @PutMapping("/{id}/orgs")
    @PreAuthorize("hasAuthority('system:role:edit')")
    public Result<Void> updateOrgs(@PathVariable Long id, @RequestBody List<Long> orgIds) {
        roleFacade.updateOrgs(id, orgIds);
        return Result.ok();
    }

    @PostMapping
    @PreAuthorize("hasAuthority('system:role:add')")
    public Result<Void> create(@RequestBody SysRoleRequest role) {
        roleFacade.create(role);
        return Result.ok();
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('system:role:edit')")
    public Result<Void> update(@PathVariable Long id, @RequestBody SysRoleRequest role) {
        roleFacade.update(id, role);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('system:role:delete')")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        roleFacade.delete(id);
        return Result.ok();
    }
}
