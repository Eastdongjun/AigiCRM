package com.aigicrm.module.system.controller;
import com.aigicrm.common.BusinessException;
import com.aigicrm.common.annotation.AigicrmLog;
import com.aigicrm.security.SecurityUtils;
import com.aigicrm.module.system.dto.SysUserRequest;
import com.aigicrm.module.system.dto.SysUserResponse;
import com.aigicrm.module.system.service.OrgAdminService;
import com.aigicrm.module.system.service.SysUserFacade;
import java.util.Map;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.aigicrm.common.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/system/users")
@RequiredArgsConstructor
public class SysUserController {
    // P0-5 batch A: duplicated string literals (Sonar java:S1192)
    private static final String LIT_X = "无权操作该用户";


    // 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210】2026-12-12：入参出参换成 Request / Response，经 SysUserFacade 转换；
    // 入口上「是不是管理员、管不管得了这个人」的判定照旧留在这里（下面的守卫一行没动）
    private final SysUserFacade userFacade;
    private final OrgAdminService orgAdminService;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('system:user:view','system:org:admin')")
    public Result<IPage<SysUserResponse>> page(
            @RequestParam(defaultValue = "1") int current,
            @RequestParam(defaultValue = "15") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String deptIds,
            @RequestParam(required = false) Integer status) {
        return Result.ok(userFacade.page(current, size, keyword, deptIds, status));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('system:user:view','system:org:admin')")
    public Result<SysUserResponse> getById(@PathVariable Long id) {
        return Result.ok(userFacade.getById(id));
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('system:user:add','system:org:admin')")
    public Result<String> create(@RequestBody SysUserRequest user) {
        // 【P1 修复 2026-11-15】requiresOrgAdmin 必须在入口强制：非平台 admin 且非组织管理员，
        // 即使持有 system:user:add 也不得创建（此前仅 isOrgAdmin 时校验，code-only 用户可绕过）。
        if (!SecurityUtils.isAdmin()) {
            if (!SecurityUtils.isOrgAdmin()) {
                throw new BusinessException(403, "仅平台管理员或组织管理员可新增用户");
            }
            // 组织管理员只能在管理范围内创建用户（新用户无 id，按目标组织校验）
            if (user.getOrgId() == null || !orgAdminService.canManageOrg(user.getOrgId())) {
                throw new BusinessException(403, "无权在该组织下创建用户");
            }
        }
        // 【2026-08-14 安全 P0】随机初始口令随响应返回，管理员转交用户并提醒首登改密
        return Result.ok(userFacade.create(user));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('system:user:edit','system:org:admin')")
    public Result<Void> update(@PathVariable Long id, @RequestBody SysUserRequest user) {
        // 【DeepSeek四审 P0-1 修复 2026-09-22】旧守卫 isOrgAdmin()&&!canManageUser 对非 orgAdmin 调用方
        // 整体短路——持 system:user:edit 的行政角色实测可 PUT /api/system/users/1 禁用/篡改 admin。
        // 反转为: 非平台 admin 一律过 canManageUser(内部: 非 orgAdmin 恒 false / orgAdmin 受组织范围+
        // H1 admin 目标保护), 语义与 create 的 canManageOrg 同构
        if (!orgAdminService.canManageUser(id)) throw new BusinessException(403, LIT_X);
        userFacade.update(id, user);
        return Result.ok();
    }

    @PostMapping("/{id}/reset-password")
    @PreAuthorize("hasAnyAuthority('system:user:edit','system:org:admin')")
    @AigicrmLog(module = "人员", action = "重置密码", targetType = "user")
    public Result<String> resetPassword(@PathVariable Long id) {
        // 同 P0-1: 非 admin 一律过 canManageUser(服务层另有 H1 admin 目标兜底, 此处双闸)
        if (!orgAdminService.canManageUser(id)) throw new BusinessException(403, LIT_X);
        // 【2026-08-14 安全 P0】随机临时口令随响应返回，管理员转交用户并提醒首登改密
        return Result.ok(userFacade.resetPassword(id));
    }

    @PostMapping("/change-password")
    public Result<Void> changePassword(@RequestBody Map<String, String> params) {
        userFacade.changePassword(SecurityUtils.getCurrentUserId(),
                params.get("oldPassword"), params.get("newPassword"));
        return Result.ok();
    }

    @PreAuthorize("hasAnyAuthority('system:user:delete','system:org:admin')")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        // 同 P0-1: 非 admin 一律过 canManageUser
        if (!orgAdminService.canManageUser(id)) throw new BusinessException(403, LIT_X);
        userFacade.deleteUser(id);
        return Result.ok();
    }
}
