package com.aigicrm.module.system.controller;

import com.aigicrm.common.BusinessException;
import com.aigicrm.common.Result;
import com.aigicrm.module.system.service.PermCenterService;
import com.aigicrm.module.system.service.PermissionMetadataService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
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
        return Result.ok(permCenterService.preview(userId));
    }
}
