package com.aigicrm.module.system.controller;

import com.aigicrm.common.Result;
import com.aigicrm.module.system.dto.SysPermissionRuleRequest;
import com.aigicrm.module.system.dto.SysPermissionRuleResponse;
import com.aigicrm.module.system.service.SysPermissionRuleFacade;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/system/rules")
@RequiredArgsConstructor
public class SysPermissionRuleController {

    private final SysPermissionRuleFacade ruleFacade;

    @GetMapping
    @PreAuthorize("hasAuthority('system:rule:view')")
    public Result<List<SysPermissionRuleResponse>> list() {
        return Result.ok(ruleFacade.list());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('system:rule:add')")
    public Result<Void> create(@RequestBody SysPermissionRuleRequest rule) {
        ruleFacade.create(rule);
        return Result.ok();
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('system:rule:edit')")
    public Result<Void> update(@PathVariable Long id, @RequestBody SysPermissionRuleRequest rule) {
        ruleFacade.update(id, rule);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('system:rule:delete')")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        ruleFacade.delete(id);
        return Result.ok();
    }
}
