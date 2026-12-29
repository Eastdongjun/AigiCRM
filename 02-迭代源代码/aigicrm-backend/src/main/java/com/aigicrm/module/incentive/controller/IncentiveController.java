package com.aigicrm.module.incentive.controller;

import com.aigicrm.common.BusinessException;
import com.aigicrm.common.Result;
import com.aigicrm.module.incentive.dto.IncentiveCategoryRequest;
import com.aigicrm.module.incentive.dto.IncentiveCategoryResponse;
import com.aigicrm.module.incentive.dto.IncentiveRecordRequest;
import com.aigicrm.module.incentive.dto.IncentiveRecordResponse;
import com.aigicrm.module.incentive.service.IncentiveCustomerRecordQuery;
import com.aigicrm.module.incentive.service.IncentiveFacade;
import com.aigicrm.module.incentive.service.IncentiveService;
import com.aigicrm.security.SecurityUser;
import com.aigicrm.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/incentive")
@RequiredArgsConstructor
public class IncentiveController {

    private final IncentiveFacade incentiveFacade;
    private final IncentiveService incentiveService;

    /** 类别树是录记录时要选的，有查看码就能读 */
    @PreAuthorize("hasAuthority('incentive:view')")
    @GetMapping("/categories")
    public Result<List<IncentiveCategoryResponse>> getCategoryTree() {
        return Result.ok(incentiveFacade.getCategoryTree());
    }

    // 【INCENTIVE-SECOND-GATE-DELTA-20261216】类别的增 / 改 / 删认「激励类别管理」，原来认「激励编辑」：
    // 「激励编辑」生产上销售员都有（录记录认的其实是「激励上传」，改 / 删自己的记录认的是「激励查看」加归属判定）——
    // 等于谁都能改全局类别和分值：把分值调高再保存一条自己的记录，分就高了。「激励编辑」随这次退役（V2026.12.16.1）
    @PreAuthorize("hasAuthority('incentive:category:manage')")
    @PostMapping("/categories")
    public Result<Void> createCategory(@RequestBody IncentiveCategoryRequest category) {
        incentiveFacade.createCategory(category);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('incentive:category:manage')")
    @PutMapping("/categories/{id}")
    public Result<Void> updateCategory(@PathVariable Long id, @RequestBody IncentiveCategoryRequest category) {
        incentiveFacade.updateCategory(id, category);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('incentive:category:manage')")
    @DeleteMapping("/categories/{id}")
    public Result<Void> deleteCategory(@PathVariable Long id) {
        incentiveService.deleteCategory(id);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('incentive:view')")
    @GetMapping("/records")
    public Result<List<IncentiveRecordResponse>> getRecords(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String period,
            @RequestParam(required = false) Long parentCategoryId,
            @RequestParam(required = false) Long customerId) {
        // 【修复 2026-08-07】不再对普通用户强制 userId=本人：
        // - 未传 userId → service 按数据范围过滤（含系统级开关，上级/负责人可见下级）
        // - 显式传 userId → service 内校验是否在可见范围内（防越权看任意人）
        // customerId 可选：客户详情 Tab 按客户过滤
        return Result.ok(incentiveFacade.getRecords(userId, period, parentCategoryId, customerId));
    }

    /** 上传新记录：incentive:add 独立权限码（设计 §3.2：上传语义从 edit 拆出） */
    @PreAuthorize("hasAuthority('incentive:add')")
    @PostMapping("/records")
    public Result<Void> addRecord(@RequestBody IncentiveRecordRequest request) {
        incentiveFacade.addRecord(request);
        return Result.ok();
    }

    /**
     * 更新记录（追加/删除文件时调用，自动重算学分）。
     * 设计 §6：归属校验全部交给方法内守卫（isAdmin ∨ can_edit 迁移授权 ∨ 记录本人）——
     * 去掉方法级 @PreAuthorize 硬码，已卸 edit 码的销售员仍可改本人记录（本人恒可）。
     * 登录保护由 SecurityConfig anyRequest().authenticated() 兜底。
     */
    // 【PR-01 N-03 2026-09-18】方法级注解做底线（本人恒可语义保留在方法内守卫），
    // 此前完全无注解，仅靠方法内单一守卫。
    @PreAuthorize("hasAuthority('incentive:view')")
    @PutMapping("/records/{id}")
    public Result<Void> updateRecord(@PathVariable Long id, @RequestBody IncentiveRecordRequest request) {
        assertCanEditRecord(id);
        incentiveFacade.updateRecord(id, request);
        return Result.ok();
    }

    /**
     * 【用户裁决 2026-10-10】编辑历史文件时可移除单个已有文件（上传错了需要修改）。
     * 服务端原子完成"槽位数组剔除该文件ID→重算学分→盖修改人章"；物理文件保留只解除引用。
     * 权限同 updateRecord：admin ∨ 授权表 can_edit(biz_incentive_grant) ∨ 本人记录。
     * 【勘误 2026-11-08】旧注释"∨ incentive:manage 授权"系 2026-08-16 授权表替代前的口径,
     * 该权限码已零消费并删除登记(V2026.11.08.2), 实际判定见 assertCanEditRecord→canEdit()。
     */
    @PreAuthorize("hasAuthority('incentive:view')")
    @PostMapping("/records/{id}/remove-file")
    public Result<Void> removeFile(@PathVariable Long id, @RequestBody RemoveFileBody body) {
        assertCanEditRecord(id);
        incentiveService.removeFile(id, body.slot(), body.fileId());
        return Result.ok();
    }

    /** remove-file 请求体：slot ∈ file/pre/mid/post/track */
    public record RemoveFileBody(String slot, Long fileId) {}

    /**
     * 【2026-08-14 RBAC 收敛】编辑归属判定：admin ∨ 授权表 can_edit(biz_incentive_grant) ∨ 本人记录。
     * 【勘误 2026-11-08】旧注释"∨ incentive:manage 授权"系授权表替代(2026-08-16)前口径, 该码已删(V2026.11.08.2)。
     * 【工作流复检修复 2026-10-10】updateRecord/removeFile 原为两段复制粘贴守卫，单边改动会
     * 造成两接口权限口径漂移——收敛为单一方法，两接口共用同一判定。
     */
    private void assertCanEditRecord(Long id) {
        SecurityUser user = SecurityUtils.getCurrentUser();
        // 【产品口径 2026-11-15】admin 默认拥有全部权限
        if (SecurityUtils.isAdmin() || incentiveService.canEdit()) return;
        IncentiveRecordResponse existing = incentiveFacade.recordById(id);
        if (existing == null || existing.getUserId() == null || !existing.getUserId().equals(user.getUserId())) {
            throw new BusinessException(403, "无权编辑他人记录");
        }
    }


    // 【死码清理 2026-11-08】POST /records/recalculate 已删除：PC/MP/scripts 全库零调用
    // （单记录重算已由 updateRecord/removeFile 内联完成；全表批重算无行锁外进度保护）。
    // 同步删除 IncentiveService.recalculateAllScores。

    /** 同 updateRecord：归属校验在方法内（admin ∨ can_delete 迁移授权 ∨ 记录本人），去方法级硬码 */
    // 【PR-01 N-03】incentive:view 底线注解，归属仍由方法内守卫判定。
    @PreAuthorize("hasAuthority('incentive:view')")
    @DeleteMapping("/records/{id}")
    public Result<Void> deleteRecord(@PathVariable Long id) {
        SecurityUser user = SecurityUtils.getCurrentUser();
        // 【产品口径 2026-11-15】admin 默认拥有全部权限；其余按授权表 can_delete ∨ 本人记录
        boolean isAdmin = SecurityUtils.isAdmin();
        if (!isAdmin && !incentiveService.canDelete()) {
            // 变量名避开受限标识符 record（SonarLint S6213）
            IncentiveRecordResponse incRecord = incentiveFacade.recordById(id);
            if (incRecord == null || incRecord.getUserId() == null || !incRecord.getUserId().equals(user.getUserId())) {
                throw new BusinessException(403, "无权删除他人记录");
            }
        }
        incentiveService.deleteRecord(id);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('incentive:view')")
    @GetMapping("/score/customer/{customerId}")
    public Result<Integer> getScoreByCustomer(@PathVariable Long customerId) {
        return Result.ok(incentiveService.getScoreByCustomerId(customerId));
    }

    // 【2026-11-04 用户令"逐功能建码"】排行数据面: 激励排行查看∨激励统计查看（统计页 PC 与排行页 MP 双端共用）
    @PreAuthorize("hasAnyAuthority('incentive:stats:view','incentive:rank:view')")
    @GetMapping("/scoreboard")
    public Result<List<Map<String, Object>>> scoreboard(@RequestParam(required = false) String period) {
        return Result.ok(incentiveService.scoreboard(period));
    }

    // 【2026-11-04 用户令"逐功能建码"】排行数据面: 激励排行查看∨激励统计查看（部门排行, 双端共用）
    @PreAuthorize("hasAnyAuthority('incentive:stats:view','incentive:rank:view')")
    @GetMapping("/ranking")
    public Result<List<Map<String, Object>>> ranking(
            @RequestParam(defaultValue = "personal") String type,
            @RequestParam(required = false) String period) {
        if ("dept".equals(type)) {
            return Result.ok(incentiveService.deptRanking(period));
        }
        return Result.ok(incentiveService.scoreboard(period));
    }

    /** 按客户分组查询激励记录（全员可见）— 支持多维度筛选 */
    @PreAuthorize("hasAuthority('incentive:view')")
    @GetMapping("/customer-records")
    public Result<List<Map<String, Object>>> customerRecords(
            @RequestParam(required = false) String industry,
            @RequestParam(required = false) Long mainCategoryId,
            @RequestParam(required = false) String customerName,
            @RequestParam(required = false) String salesperson,
            // 【2026-12-29 P2】按人员编号精确筛选（重名/前缀不再串数据；旧 salesperson 姓名参数保留兼容）
            @RequestParam(required = false) Long salespersonId,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) String period,
            @RequestParam(required = false) String orgIds,
            @RequestParam(required = false) String devType,
            @RequestParam(required = false) String product,
            @RequestParam(required = false) String keyword,
            // 【性能 2026-10-27】recordId 定位: 小程序拨盘详情页只拉该记录所属客户的一组数据,
            // 替代"全量下载所有客户记录再客户端线性查找"(生产实测全量 544KB/TTFB 0.9s)
            @RequestParam(required = false) Long recordId,
            // 【P4.1 2026-11-27】MP 四项服务页传 true: 记录内附文件行级 uploaderId/perms（与 /file/list 同源）
            @RequestParam(required = false) Boolean withFilePerms) {
        return Result.ok(incentiveService.getCustomerRecords(new IncentiveCustomerRecordQuery(industry, mainCategoryId, customerName, salesperson, salespersonId, startDate, endDate, period, orgIds, devType, product, keyword, recordId), Boolean.TRUE.equals(withFilePerms)));
    }

    @PreAuthorize("hasAuthority('incentive:view')")
    @PostMapping("/records/{id}/read")
    public Result<Void> markRead(@PathVariable Long id) {
        incentiveService.markRead(id);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('incentive:read-stats')")
    @GetMapping("/read-stats")
    public Result<List<Map<String, Object>>> readStats(@RequestParam(required = false) String period) {
        return Result.ok(incentiveService.readStats(period));
    }

    /**
     * 本月激励查询阅读排行榜（2026-09-13 新增页面数据源）
     *
     * 【需求】系统设置下新增「本月激励查询阅读排行榜」页；权限码 incentive:read-ranking:view
     *         默认只绑给系统管理员角色，管理员在角色管理里勾选后其它角色才可见（菜单与接口同码）
     * 【参数】period 形如 2026-09，缺省=当月
     */
    @PreAuthorize("hasAuthority('incentive:read-ranking:view')")
    @GetMapping("/read-ranking")
    public Result<Map<String, Object>> readRanking(@RequestParam(required = false) String period) {
        return Result.ok(incentiveService.readRanking(period));
    }

    /** 激励统计表(全员口径): 按子类聚合文件数/总学分 + 周期总计 */
    // 【2026-11-04 用户令"逐功能建码"】统计数据面: 激励统计查看（激励统计页·统计页签/PC 激励统计菜单）
    @PreAuthorize("hasAuthority('incentive:stats:view')")
    @GetMapping("/category-stats")
    public Result<Map<String, Object>> categoryStats(@RequestParam(required = false) String period) {
        return Result.ok(incentiveService.categoryStats(period));
    }

    /** 人员选择列表(公开): 用于筛选下拉框 */
    @PreAuthorize("hasAuthority('incentive:view')")
    @GetMapping("/users")
    public Result<List<Map<String, Object>>> userList() {
        return Result.ok(incentiveService.getUserList());
    }
}
