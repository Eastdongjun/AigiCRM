package com.aigicrm.module.reminder.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.aigicrm.common.Result;
import com.aigicrm.common.annotation.ActionGuard;
import com.aigicrm.module.reminder.dto.BizReminderResponse;
import com.aigicrm.module.reminder.service.ReminderFacade;
import com.aigicrm.module.reminder.service.ReminderService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/reminder")
@RequiredArgsConstructor
public class ReminderController {

    private final ReminderFacade reminderFacade;
    /** 其余六个接口不碰实体，照旧直接问服务 */
    private final ReminderService reminderService;

    @PreAuthorize("hasAuthority('reminder:view')")
    @GetMapping("/expiring-list")
    public Result<IPage<Map<String, Object>>> expiringList(
            @RequestParam(defaultValue = "1") int current,
            @RequestParam(defaultValue = "15") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long officeId,
            @RequestParam(required = false) Long ownerId,
            @RequestParam(required = false) Long deptId) {
        return Result.ok(reminderService.expiringPage(current, size, keyword, officeId, ownerId, deptId));
    }

    @PreAuthorize("hasAuthority('reminder:view')")
    @GetMapping("/list")
    public Result<IPage<BizReminderResponse>> page(
            @RequestParam(defaultValue = "1") int current,
            @RequestParam(defaultValue = "15") int size,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long officeId,
            @RequestParam(required = false) Long ownerId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long deptId) {
        return Result.ok(reminderFacade.page(
                new ReminderFacade.PageQuery(current, size, type, keyword, officeId, ownerId, status, deptId)));
    }

    /** 提醒详情（提醒管理列表行点击下钻）；字面路径 /list、/expiring-list 匹配优先级高于本模板路径，不会冲突 */
    @PreAuthorize("hasAuthority('reminder:view')")
    @GetMapping("/{id}")
    public Result<Map<String, Object>> detail(@PathVariable Long id) {
        return Result.ok(reminderService.detail(id));
    }

    @PreAuthorize("hasAuthority('reminder:view')")
    @GetMapping("/pending-count")
    public Result<Long> pendingCount() {
        return Result.ok(reminderService.pendingCount());
    }

    /** 【GPT复审 P1-09 2026-09-21】批量生成到期提醒属系统管理动作(非查看), 收紧为 admin
     *  (与 ScheduledTaskController 同模式); process 保留 view+对象守卫(仅本人范围内提醒可处理) */
    @PreAuthorize("hasAuthority('reminder:ensure')")
    @PostMapping("/ensure-expiring")
    @ActionGuard(ActionGuard.CREATE)
    public Result<Void> ensureExpiring() {
        reminderService.ensureExpiring();
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('reminder:view')")
    @PostMapping("/{id}/process")
    @ActionGuard(ActionGuard.EDIT)
    public Result<Void> process(@PathVariable Long id) {
        reminderService.process(id);
        return Result.ok();
    }

    /** 【2026-11-17 阶段三】删除提醒（软删进回收站） */
    @PreAuthorize("hasAuthority('reminder:view')")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id,
                               @RequestParam(required = false) String reason) {
        reminderService.delete(id, reason);
        return Result.ok();
    }
}
