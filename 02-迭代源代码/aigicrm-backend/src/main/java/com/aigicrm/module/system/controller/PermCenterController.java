package com.aigicrm.module.system.controller;

import com.aigicrm.common.BusinessException;
import com.aigicrm.common.Result;
import com.aigicrm.module.system.service.PermCenterGrantService;
import com.aigicrm.module.system.service.PermCenterService;
import com.aigicrm.module.system.service.PermMetaService;
import com.aigicrm.module.system.service.PermissionMetadataService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 【统一权限配置中心 2026-11-03 用户裁决"门面统一+收口单入口"】生效预览端点。
 *
 * 【需求】权限中心页签③: 管理员搜任意人 → 引擎实时算出其"真实拥有的一切"
 *         (功能码/各模块范围/公海逐池判定/激励四开关), 配完立刻看到效果
 * 【方法】PermCenterService 复用每请求鉴权同链路重建目标用户, 只读不落库
 * 【业务规则】读挂 system:config:view(与权限矩阵同域); 无写端点(配置写仍走各既有端点)
 */
@RestController
@RequestMapping("/api/system/perm-center")
@RequiredArgsConstructor
public class PermCenterController {

    private final PermCenterService permCenterService;
    private final PermissionMetadataService permissionMetadataService;
    private final PermCenterGrantService permCenterGrantService;
    private final PermMetaService permMetaService;

    /** 【PERM-CENTER-UNIFY-DELTA-20261228】权限中心授权配置树：模块 → 菜单(资源) → 动作项（带 scopeRequired） */
    @GetMapping("/tree")
    @PreAuthorize("hasAnyAuthority('system:menu:view','system:role:view','system:scope:grant','system:role:edit')")
    public Result<List<Map<String, Object>>> tree() {
        return Result.ok(permCenterGrantService.tree());
    }

    /** 【PERM-CENTER-UNIFY-DELTA-20261228】按角色/按用户加载当前授权与范围（统一保存页初始值） */
    @GetMapping("/subject/{type}/{key}")
    @PreAuthorize("hasAnyAuthority('system:menu:view','system:role:view','system:scope:grant','system:role:edit')")
    public Result<Map<String, Object>> subjectState(@PathVariable String type, @PathVariable String key) {
        return Result.ok(permCenterGrantService.subjectState(type, key));
    }

    // ==================== 【PERM-CENTER-UNIFY-DELTA-20261228】权限目录元数据 CRUD：模块 → 菜单(资源) → 动作项 ====================

    /** 权限目录管理视图（含停用行）：模块 → 菜单(sys_resource) → 动作项(sys_action) 全字段 */
    @GetMapping("/meta/overview")
    @PreAuthorize("hasAnyAuthority('system:menu:view','system:role:view','system:scope:grant','system:role:edit')")
    public Result<List<Map<String, Object>>> metaOverview() {
        return Result.ok(permMetaService.overview());
    }

    /** 新增模块（moduleCode/name/sortOrder/status） */
    @PostMapping("/meta/module")
    @PreAuthorize("hasAuthority('system:role:grant')")
    public Result<Map<String, Object>> createModule(@RequestBody Map<String, Object> body) {
        return Result.ok(permMetaService.createModule(body));
    }

    /** 编辑模块（name/sortOrder/status；模块编码不可改） */
    @PutMapping("/meta/module/{code}")
    @PreAuthorize("hasAuthority('system:role:grant')")
    public Result<Map<String, Object>> updateModule(@PathVariable String code, @RequestBody Map<String, Object> body) {
        return Result.ok(permMetaService.updateModule(code, body));
    }

    /** 删除模块（模块下有菜单时拒绝） */
    @DeleteMapping("/meta/module/{code}")
    @PreAuthorize("hasAuthority('system:role:grant')")
    public Result<Void> deleteModule(@PathVariable String code) {
        permMetaService.deleteModule(code);
        return Result.ok();
    }

    /** 新增菜单（sys_resource：moduleCode/resourceCode/name/status） */
    @PostMapping("/meta/menu")
    @PreAuthorize("hasAuthority('system:role:grant')")
    public Result<Map<String, Object>> createMenu(@RequestBody Map<String, Object> body) {
        return Result.ok(permMetaService.createMenu(body));
    }

    /** 编辑菜单（name/status） */
    @PutMapping("/meta/menu/{id}")
    @PreAuthorize("hasAuthority('system:role:grant')")
    public Result<Map<String, Object>> updateMenu(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return Result.ok(permMetaService.updateMenu(id, body));
    }

    /** 删除菜单（菜单下有动作项时拒绝） */
    @DeleteMapping("/meta/menu/{id}")
    @PreAuthorize("hasAuthority('system:role:grant')")
    public Result<Void> deleteMenu(@PathVariable Long id) {
        permMetaService.deleteMenu(id);
        return Result.ok();
    }

    /** 新增动作项（resourceId/code/name/scopeRequired/viewLike/status；同步 sys_menu 按钮行） */
    @PostMapping("/meta/action")
    @PreAuthorize("hasAuthority('system:role:grant')")
    public Result<Map<String, Object>> createAction(@RequestBody Map<String, Object> body) {
        return Result.ok(permMetaService.createAction(body));
    }

    /** 编辑动作项（name/scopeRequired/viewLike/auditLevel/status；权限码不可改） */
    @PutMapping("/meta/action/{id}")
    @PreAuthorize("hasAuthority('system:role:grant')")
    public Result<Map<String, Object>> updateAction(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return Result.ok(permMetaService.updateAction(id, body));
    }

    /** 删除动作项（已被授权/授予角色时拒绝） */
    @DeleteMapping("/meta/action/{id}")
    @PreAuthorize("hasAuthority('system:role:grant')")
    public Result<Void> deleteAction(@PathVariable Long id) {
        permMetaService.deleteAction(id);
        return Result.ok();
    }

    /**
     * 【PERM-CENTER-UNIFY-DELTA-20261228】权限中心统一保存（一个保存按钮 → 一个事务 → 立即生效）。
     * body: subjectType(ROLE|USER), subjectKey, expectedEpoch, grants[], revokes[],
     *       scopes[{actionCode,scopeType,anchor,scopeConfig}], scopeRemovals[]
     */
    @PutMapping("/grant")
    @PreAuthorize("hasAnyAuthority('system:role:grant','system:role:edit','system:scope:grant')")
    public Result<Map<String, Object>> saveGrant(@RequestBody Map<String, Object> body) {
        return Result.ok(permCenterGrantService.saveGrant(body));
    }

    /** 权限点元数据(2026-11-15): 类型/父码/范围轴/adminOnly/requiresOrgAdmin/废弃/依赖, 供权限中心渲染 */
    @GetMapping("/meta")
    @PreAuthorize("hasAnyAuthority('system:menu:view','system:role:view','system:scope:grant')")
    public Result<List<Map<String, Object>>> meta() {
        return Result.ok(permissionMetadataService.list());
    }

    /**
     * 【PERM-SCOPE-DELTA-20261202 Q3/Q4】数据范围 11 档 + 模块范围模型, 后端枚举单一源。
     * 权限中心的档位下拉、角色默认范围、文件权限面板都从这里取, 不在 PC 写死档位文案。
     */
    @GetMapping("/scope-tiers")
    @PreAuthorize("hasAnyAuthority('system:menu:view','system:role:view','system:scope:grant')")
    public Result<Map<String, Object>> scopeTiers() {
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        out.put("tiers", com.aigicrm.common.scope.ModuleScopeModels.tiers());
        out.put("models", com.aigicrm.common.scope.ModuleScopeModels.asMap());
        out.put("modelLabels", com.aigicrm.common.scope.ModuleScopeModels.labels());
        out.put("modelShortLabels", com.aigicrm.common.scope.ModuleScopeModels.shortLabels());
        out.put("default", com.aigicrm.common.scope.ModuleScopeModels.defaultTier());
        out.put("fileRelativeLevels", com.aigicrm.common.scope.ModuleScopeModels.fileRelativeLevelOptions());
        return Result.ok(out);
    }

    @GetMapping("/preview")
    @PreAuthorize("hasAuthority('system:config:view')")
    public Result<Map<String, Object>> preview(@RequestParam Long userId) {
        if (userId == null || userId <= 0) {
            throw new BusinessException("请指定要预览的用户");
        }
        // 【2026-12-29 P1 修复】预览读接口补集团边界：不得预览其他集团的人员
        permCenterGrantService.assertUserAccessible(userId);
        return Result.ok(permCenterService.preview(userId));
    }

    /** 【PERM-CENTER-UNIFY-DELTA-20261228】控制器级业务异常→HTTP 状态映射（409 等；不动全局 GlobalExceptionHandler） */
    @org.springframework.web.bind.annotation.ExceptionHandler(com.aigicrm.common.BusinessException.class)
    public org.springframework.http.ResponseEntity<java.util.Map<String, Object>> handleBiz(com.aigicrm.common.BusinessException e) {
        int code = e.getCode();
        org.springframework.http.HttpStatus st = switch (code) {
            case 401 -> org.springframework.http.HttpStatus.UNAUTHORIZED;
            case 403 -> org.springframework.http.HttpStatus.FORBIDDEN;
            case 404 -> org.springframework.http.HttpStatus.NOT_FOUND;
            case 409 -> org.springframework.http.HttpStatus.CONFLICT;
            case 429 -> org.springframework.http.HttpStatus.TOO_MANY_REQUESTS;
            case 503 -> org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
            default -> org.springframework.http.HttpStatus.BAD_REQUEST;
        };
        java.util.Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("code", code);
        body.put("message", e.getMessage());
        body.put("errorCode", e.getErrorCode());
        return org.springframework.http.ResponseEntity.status(st).body(body);
    }
}
