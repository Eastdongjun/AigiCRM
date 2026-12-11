package com.aigicrm.module.system.controller;

import com.aigicrm.common.Result;
import com.aigicrm.common.annotation.ActionGuard;
import com.aigicrm.module.system.dto.SysPermissionRuleResponse;
import com.aigicrm.module.system.dto.SysPositionRequest;
import com.aigicrm.module.system.dto.SysPositionResponse;
import com.aigicrm.module.system.service.SysPositionFacade;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/system/positions")
@RequiredArgsConstructor
public class SysPositionController {

    private final SysPositionFacade positionFacade;

    @GetMapping
    @PreAuthorize("hasAuthority('system:position:view')")
    public Result<List<SysPositionResponse>> list() {
        return Result.ok(positionFacade.list());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('system:position:add')")
    public Result<Void> create(@RequestBody SysPositionRequest position) {
        positionFacade.create(position);
        return Result.ok();
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('system:position:edit')")
    public Result<Void> update(@PathVariable Long id, @RequestBody SysPositionRequest position) {
        positionFacade.update(id, position);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('system:position:delete')")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        positionFacade.delete(id);
        return Result.ok();
    }

    // ==================== 岗位-规则绑定 ====================

    @GetMapping("/{positionId}/rules")
    @PreAuthorize("hasAuthority('system:position:view')")
    public Result<List<SysPermissionRuleResponse>> getRules(@PathVariable Long positionId) {
        return Result.ok(positionFacade.getRules(positionId));
    }

    @PutMapping("/{positionId}/rules")
    @PreAuthorize("hasAuthority('system:position:rule:edit')")
    public Result<Void> updateRules(@PathVariable Long positionId, @RequestBody Map<String, List<Long>> body) {
        // 岗位规则=权限定义本身；由 system:position:rule:edit 显式授权，不再用 isAdmin 隐式放行。
        positionFacade.saveRules(positionId, body.get("ruleIds"));
        return Result.ok();
    }

    // ==================== 用户-岗位分配 ====================

    @GetMapping("/users/{userId}")
    @PreAuthorize("hasAnyAuthority('system:position:view','system:user:view')")
    public Result<List<SysPositionResponse>> getUserPositions(@PathVariable Long userId) {
        return Result.ok(positionFacade.getUserPositions(userId));
    }

    @PutMapping("/users/{userId}")
    @PreAuthorize("hasAnyAuthority('system:user:edit','system:user:assign')")
    @ActionGuard(ActionGuard.EDIT)
    public Result<Void> assignUserPositions(@PathVariable Long userId, @RequestBody Map<String, List<Long>> body) {
        positionFacade.assignUserPositions(userId, body.get("positionIds"));
        return Result.ok();
    }
}
