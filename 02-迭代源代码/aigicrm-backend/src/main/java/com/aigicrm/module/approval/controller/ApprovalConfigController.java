package com.aigicrm.module.approval.controller;

import com.aigicrm.common.Result;
import com.aigicrm.module.approval.dto.ApprovalConfigRequest;
import com.aigicrm.module.approval.dto.ApprovalConfigResponse;
import com.aigicrm.module.approval.service.ApprovalConfigFacade;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/approval/config")
@RequiredArgsConstructor
public class ApprovalConfigController {

    private final ApprovalConfigFacade configFacade;

    /** 获取所有审批流程配置 */
    @PreAuthorize("hasAuthority('system:config:view')")
    @GetMapping("/list")
    public Result<List<ApprovalConfigResponse>> list() {
        return Result.ok(configFacade.list());
    }

    /** 创建审批配置 */
    @PreAuthorize("hasAuthority('system:config:edit')")
    @PostMapping
    public Result<ApprovalConfigResponse> create(@RequestBody ApprovalConfigRequest config) {
        return Result.ok(configFacade.create(config));
    }

    /** 更新审批配置 */
    @PreAuthorize("hasAuthority('system:config:edit')")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody ApprovalConfigRequest config) {
        configFacade.update(id, config);
        return Result.ok();
    }

    /** 删除审批配置 */
    @PreAuthorize("hasAuthority('system:config:edit')")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        configFacade.delete(id);
        return Result.ok();
    }
}
