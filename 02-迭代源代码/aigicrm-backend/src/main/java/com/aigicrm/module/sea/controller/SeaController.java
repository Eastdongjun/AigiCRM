package com.aigicrm.module.sea.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.aigicrm.common.Result;
import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.customer.dto.CustomerImportResult;
import com.aigicrm.module.approval.entity.BizApproval;
import com.aigicrm.module.approval.entity.BizApprovalNode;
import com.aigicrm.module.approval.mapper.BizApprovalMapper;
import com.aigicrm.module.approval.mapper.BizApprovalNodeMapper;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.customer.mapper.BizCustomerMapper;
import com.aigicrm.module.sea.entity.BizSeaConfig;
import com.aigicrm.module.sea.entity.BizSeaPool;
import com.aigicrm.module.sea.service.SeaConfigService;
import com.aigicrm.module.sea.service.SeaExportService;
import com.aigicrm.module.sea.service.SeaService;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.*;

@RestController
@RequestMapping("/api/sea")
@RequiredArgsConstructor
public class SeaController {
    // P0-5 batch A: duplicated string literals (Sonar java:S1192)
    private static final String LIT_CLAIM = "claim";


    private final SeaService seaService;
    private final SeaConfigService seaConfigService;
    private final BizApprovalMapper approvalMapper;
    private final BizApprovalNodeMapper approvalNodeMapper;
    private final BizCustomerMapper customerMapper;
    private final SysUserMapper userMapper;
    private final OrgScopeResolver scopeResolver;
    private final SeaExportService seaExportService;

    // ===== 公海池列表 =====

    // 【死码清理 2026-11-08】officeId 参数已删：service 函数体从未使用，PC/MP/scripts 全库无调用方传它。
    @PreAuthorize("hasAuthority('sea:view')")
    @GetMapping("/list")
    public Result<IPage<BizSeaPool>> page(
            @RequestParam(defaultValue = "1") int current,
            @RequestParam(defaultValue = "15") int size,
            @RequestParam(required = false) String industry,
            @RequestParam(required = false) Long deptId,
            @RequestParam(required = false) String enterReason,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long poolId,
            @RequestParam(required = false) String status) {
        return Result.ok(seaService.page(current, size, industry, enterReason, keyword, poolId, deptId, status));
    }

    @PreAuthorize("hasAuthority('sea:view')")
    @GetMapping("/statistics")
    public Result<Map<String, Long>> statistics() {
        return Result.ok(seaService.statistics());
    }

    /** 删除公海池客户（仅待捞取状态可删，逻辑删客户+删公海记录） */
    @PreAuthorize("hasAuthority('sea:view')")
    @DeleteMapping("/pool/{id}")
    // 【2026-08-10 池级权限】sea:view 仅作公海入口门禁；池级删除权限在 SeaService.deletePool 内判定(admin 恒有)
    public Result<Void> deletePool(@PathVariable Long id) {
        seaService.deletePool(id);
        return Result.ok();
    }

    /** 公海池批量导入（模板同客户导入，导入即新建客户并直接入公海） */
    @PostMapping("/import")
    // 【权限修复 2026-08-09】统一导入权限码为 sea:import（0805 新增码），废弃旧的 sea:pool:import 双轨
    @PreAuthorize("hasAuthority('sea:import')")
    public Result<CustomerImportResult> importToSea(@RequestParam("file") MultipartFile file) {
        // 【六层验收 2026-11-08】空body 500 修复：非 multipart/缺 file part 由 GlobalExceptionHandler
        // 统一回 400(MultipartException/MissingServletRequestPartException)；空文件仍由下方 ImportGuard 拦截
        // 【BS-D 2026-09-19】导入资源上限统一收口(非空/扩展名/大小 5MB)
        com.aigicrm.common.util.ImportGuard.checkFile(file);
        return Result.ok(seaService.importToSea(file));
    }

    // ===== 公海列表导出（SEA-EXPORT-DELTA-20261201）=====

    /** 公海列表导出：主表「公海列表」11 列公海视角 + 明细 4 页签（联系人/开票记录/回款记录/阶段金额，
     *  列头与客户导出同一 Row 模型）。参数=列表同款筛选，所见即所得；数据范围=可见公海池。 */
    @PreAuthorize("hasAuthority('sea:export')")
    @GetMapping("/export")
    public void export(
            @RequestParam(required = false) String industry,
            @RequestParam(required = false) String enterReason,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long poolId,
            @RequestParam(required = false) Long deptId,
            @RequestParam(required = false) String status,
            jakarta.servlet.http.HttpServletResponse response) throws java.io.IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment;filename=" +
                java.net.URLEncoder.encode("公海客户导出.xlsx", StandardCharsets.UTF_8));
        seaExportService.writeExport(response.getOutputStream(), industry, enterReason, keyword, poolId, deptId, status);
    }

    // ===== 公海池配置 =====

    @PreAuthorize("hasAuthority('sea:config:view')")
    @GetMapping("/configs")
    public Result<List<BizSeaConfig>> listConfigs() {
        return Result.ok(seaConfigService.list());
    }

    /** 当前用户可见的公海池(公海池页面选择器/列表用)
     *  【修复 2026-08-10】sea:config:view → sea:view——此接口是公海页(销售员用)的池选择器,
     *  非配置管理; 原 sea:config:view 门槛使销售员(无配置权限)公海页池下拉 403/空 */
    @PreAuthorize("hasAuthority('sea:view')")
    @GetMapping("/configs/visible")
    public Result<List<BizSeaConfig>> listVisibleConfigs() {
        return Result.ok(seaConfigService.listVisible());
    }

    /** 组织机构树(部门+人员可选,办事处/总部灰显),供"可见部门/人员"树选择器。
     *  【修复 2026-08-09 B3】仅公海配置编辑者可用——返回全组织+全人员,原 sea:view 会泄露给普通销售员 */
    @PreAuthorize("hasAuthority('sea:config:view')")
    @GetMapping("/org-tree")
    public Result<List<Map<String, Object>>> orgTree() {
        return Result.ok(seaConfigService.buildOrgTree());
    }

    @PreAuthorize("hasAuthority('sea:config:edit')")
    @PostMapping("/configs")
    public Result<Void> createConfig(@RequestBody BizSeaConfig config) {
        seaConfigService.create(config);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('sea:config:edit')")
    @PutMapping("/configs/{id}")
    public Result<Void> updateConfig(@PathVariable Long id, @RequestBody BizSeaConfig config) {
        // 【六层验收 2026-11-08】空body 500 修复：空对象拼出空 SET 的 UPDATE(MybatisPlusException)报 500，前置 400
        if (config == null || config.getPoolName() == null || config.getPoolName().isBlank()) {
            throw new com.aigicrm.common.BusinessException(400, "公海池名称不能为空");
        }
        config.setId(id);
        seaConfigService.update(config);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('sea:config:edit')")
    @DeleteMapping("/configs/{id}")
    public Result<Void> deleteConfig(@PathVariable Long id) {
        seaConfigService.delete(id);
        return Result.ok();
    }

    // ===== 捞取记录 =====

    @PreAuthorize("hasAuthority('sea:view')")
    @GetMapping("/claim-records")
    public Result<Map<String, Object>> claimRecords(
            @RequestParam(defaultValue = "1") int current,
            @RequestParam(defaultValue = "15") int size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String dateFrom,
            @RequestParam(required = false) String dateTo,
            @RequestParam(required = false) String keyword) {

        LambdaQueryWrapper<BizApproval> wrapper = new LambdaQueryWrapper<>();
        // 【LIST-ORDER-TIEBREAK 2026-12-08】排序键必须唯一：只按时间排，同一秒提交的申请一多翻页会漏行
        wrapper.eq(BizApproval::getApprovalType, LIT_CLAIM)
                .eq(BizApproval::getApplicantId, SecurityUtils.getCurrentUserId())
                .orderByDesc(BizApproval::getCreatedAt).orderByDesc(BizApproval::getId);

        applyClaimFilters(wrapper, status, dateFrom, dateTo);

        IPage<BizApproval> page = approvalMapper.selectPage(new Page<>(current, size), wrapper);
        // S7: keyword 涉及申请人/客户/审批人名(关联字段+嵌套审批节点),无法下推 SQL;本接口仅"我的捞取申请"(数据量小),
        //      keyword 场景改为全量构建→内存过滤→手工分页,保证 total 与记录一致
        List<BizApproval> source = StringUtils.hasText(keyword) ? approvalMapper.selectList(wrapper) : page.getRecords();

        List<Map<String, Object>> records = new ArrayList<>();
        for (BizApproval a : source) {
            records.add(toClaimRecord(a));
        }

        ClaimPage claimPage = filterAndPage(records, keyword, current, size, page.getTotal());
        records = claimPage.records();

        // 统计（【修复 2026-08-08 统计泄漏】按数据范围过滤申请人，上级/负责人可见下级捞取统计；
        // 2026-09-19 接入权限矩阵：(sea,view) 显式配置优先，未配置回退角色数据范围）
        Map<String, Object> stats = claimStats();

        Map<String, Object> result = new HashMap<>();
        result.put("records", records);
        result.put("total", claimPage.total());
        result.put("stats", stats);

        return Result.ok(result);
    }

    private void applyClaimFilters(LambdaQueryWrapper<BizApproval> wrapper, String status,
                                   String dateFrom, String dateTo) {
        if (StringUtils.hasText(status)) {
            wrapper.eq(BizApproval::getStatus, status);
        }
        if (StringUtils.hasText(dateFrom)) {
            wrapper.ge(BizApproval::getCreatedAt, dateFrom + " 00:00:00");
        }
        if (StringUtils.hasText(dateTo)) {
            wrapper.le(BizApproval::getCreatedAt, dateTo + " 23:59:59");
        }
    }

    private Map<String, Object> toClaimRecord(BizApproval a) {
        Map<String, Object> row = new HashMap<>();
        row.put("id", a.getId());
        row.put("applyDate", a.getCreatedAt());
        row.put("status", a.getStatus());

        // 客户信息
        if (a.getCustomerId() != null) {
            BizCustomer c = customerMapper.selectById(a.getCustomerId());
            if (c != null) {
                row.put("customerName", c.getCustomerName());
                row.put("industry", c.getIndustry());
            }
        }

        // 申请人
        if (a.getApplicantId() != null) {
            SysUser applicant = userMapper.selectById(a.getApplicantId());
            if (applicant != null) row.put("applicantName", applicant.getRealName());
        }

        // 审批人（取第一个审批节点）
        List<BizApprovalNode> nodes = approvalNodeMapper.selectList(
                new LambdaQueryWrapper<BizApprovalNode>()
                        .eq(BizApprovalNode::getApprovalId, a.getId())
                        .orderByAsc(BizApprovalNode::getNodeOrder));
        if (!nodes.isEmpty()) {
            BizApprovalNode node = nodes.get(0);
            if (node.getApproverId() != null) {
                SysUser approver = userMapper.selectById(node.getApproverId());
                if (approver != null) row.put("approverName", approver.getRealName());
            }
            row.put("approveTime", node.getOperatedAt());
        }
        return row;
    }

    private record ClaimPage(List<Map<String, Object>> records, long total) {}

    private ClaimPage filterAndPage(List<Map<String, Object>> records, String keyword,
                                    int current, int size, long defaultTotal) {
        if (!StringUtils.hasText(keyword)) return new ClaimPage(records, defaultTotal);
        // 关键字过滤
        records.removeIf(r -> {
            String cn = (String) r.get("customerName");
            String an = (String) r.get("applicantName");
            String avn = (String) r.get("approverName");
            return (cn == null || !cn.contains(keyword))
                    && (an == null || !an.contains(keyword))
                    && (avn == null || !avn.contains(keyword));
        });
        // 手工分页（全量过滤后）：total = 匹配数
        int from = (current - 1) * size;
        int total = records.size();
        List<Map<String, Object>> pageRows = from >= total ? new ArrayList<>()
                : new ArrayList<>(records.subList(from, Math.min(from + size, total)));
        return new ClaimPage(pageRows, total);
    }

    private Map<String, Object> claimStats() {
        // 统计（【修复 2026-08-08 统计泄漏】按数据范围过滤申请人，上级/负责人可见下级捞取统计；
        // 2026-09-19 接入权限矩阵：(sea,view) 显式配置优先，未配置回退角色数据范围）
        LambdaQueryWrapper<BizApproval> claimBase = new LambdaQueryWrapper<BizApproval>()
                .eq(BizApproval::getApprovalType, LIT_CLAIM);
        List<Long> visibleApplicants = scopeResolver.resolveModuleUsers(SecurityUtils.getCurrentUser(), "sea");
        if (visibleApplicants != null) claimBase.in(BizApproval::getApplicantId, visibleApplicants);
        long totalAll = approvalMapper.selectCount(claimBase);
        long approved = countClaim("approved", visibleApplicants);
        long rejected = countClaim("rejected", visibleApplicants);
        long pending = countClaim("reviewing", visibleApplicants);
        return Map.of("total", totalAll, "approved", approved, "rejected", rejected, "pending", pending);
    }

    private long countClaim(String status, List<Long> visibleApplicants) {
        return approvalMapper.selectCount(new LambdaQueryWrapper<BizApproval>()
                .eq(BizApproval::getApprovalType, LIT_CLAIM).eq(BizApproval::getStatus, status)
                .in(visibleApplicants != null, BizApproval::getApplicantId, visibleApplicants));
    }
}
