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
    private static final String LIT_X = "无权操作该用户：该用户不在你的「用户管理」范围内";
    private static final String LIT_X_CREATE = "无权在该部门下新增用户：该部门不在你的「用户管理」范围内";
    private static final String LIT_X_CREATE_PERSON = "无权新增用户：你的「用户管理」范围是按人划的，没有部门维度";


    // 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210】2026-12-12：入参出参换成 Request / Response，经 SysUserFacade 转换；
    // 入口上「管不管得了这个人 / 这个部门」的判定照旧留在这里（PERM-CODE-TIER-DELTA-20261215 起按「用户管理」档位判）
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

    // 【PERM-CODE-TIER-DELTA-20261215】四个写入口的入口码只认功能码：system:org:admin 不再是替代入口
    // （权限一律按码勾选 + 档位，不挂在组织管理员这个身份上；生产上持 system:org:admin 的角色同时持有这三个功能码）。
    @PostMapping
    @PreAuthorize("hasAuthority('system:user:add')")
    public Result<String> create(@RequestBody SysUserRequest user) {
        // 【PERM-CODE-TIER-DELTA-20261215】新增用户不再要求组织管理员身份：新用户还没有人，按目标部门 /
        // 办事处 / 组织判——都要落在「用户管理」档位的部门范围内（按人划的档位不能新增）。管理员不问档位。
        if (!SecurityUtils.isAdmin()
                && !orgAdminService.canCreateUserIn(user.getDeptId(), user.getOfficeId(), user.getOrgId())) {
            // 按人划的档位（仅本人 / 直接下级 / 下级链）哪来的部门都不在范围内——提示语说出真实原因
            throw new BusinessException(403, orgAdminService.userManageIsPersonScoped() ? LIT_X_CREATE_PERSON : LIT_X_CREATE);
        }
        // 【2026-08-14 安全 P0】随机初始口令随响应返回，管理员转交用户并提醒首登改密
        return Result.ok(userFacade.create(user));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('system:user:edit')")
    public Result<Void> update(@PathVariable Long id, @RequestBody SysUserRequest user) {
        // 【DeepSeek四审 P0-1 修复 2026-09-22】旧守卫只让「组织管理员」身份过、别的调用方整体短路——
        // 持 system:user:edit 的行政角色实测可 PUT /api/system/users/1 禁用/篡改 admin。
        // 非 admin 一律过 canManageUser（范围 + H1 admin 目标保护），语义与 create 的目标范围校验同构。
        // 【PERM-CODE-TIER-DELTA-20261215】范围改按「用户管理」档位判，H1 不变。
        if (!orgAdminService.canManageUser(id)) throw new BusinessException(403, LIT_X);
        userFacade.update(id, user);
        return Result.ok();
    }

    @PostMapping("/{id}/reset-password")
    @PreAuthorize("hasAuthority('system:user:edit')")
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

    @PreAuthorize("hasAuthority('system:user:delete')")
    @DeleteMapping("/{id}")
    public Result<Integer> delete(@PathVariable Long id) {
        // 同 P0-1: 非 admin 一律过 canManageUser
        if (!orgAdminService.canManageUser(id)) throw new BusinessException(403, LIT_X);
        // 【SEA-ARCHIVED-REFUSE-DELTA-20261216 · DEC-AIGICRM-030】发出的是「名下没进公海的归档客户数」，0 就是照旧
        return Result.ok(userFacade.deleteUser(id));
    }
}
