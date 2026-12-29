package com.aigicrm.module.sea.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.approval.entity.BizApproval;
import com.aigicrm.module.approval.entity.BizApprovalNode;
import com.aigicrm.module.approval.mapper.BizApprovalMapper;
import com.aigicrm.module.approval.mapper.BizApprovalNodeMapper;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.customer.mapper.BizCustomerMapper;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 公海捞取记录：当前登录人提交的捞取申请，以及按数据范围收口的四格统计。
 *
 * 【需求】公海页的「捞取记录」：列出我的捞取申请（可按状态、申请日期、关键字筛选），页首给出总数与各状态的条数
 * 【方法】2026-12-09 从 SeaController 原样搬来（分层收口：控制器不再直接查 Mapper）。查询、拼行、统计逐行未改；
 *         仍逐张申请单去取客户、申请人、审批节点与审批人（每页条数不大，没有改成批量）
 * 【业务规则】只列本人提交的捞取申请，按申请时间倒序、同一秒提交的按编号倒序；带关键字时在全量结果里按
 *             客户名 / 申请人 / 审批人过滤后手工分页，总数是匹配的条数；统计（总数 / 已通过 / 已驳回 / 待审批）
 *             按 (sea, view) 的数据范围收口申请人——上级能看到下级的捞取，待审批一格数的是状态为 reviewing 的申请
 * 【返回】{ records: 每行的编号 / 申请时间 / 状态 / 客户名 / 行业 / 申请人 / 审批人 / 审批时间,
 *           total: 条数, stats: { total, approved, rejected, pending } }
 * 【注意】只读服务，不落库；入口的权限（sea:view）由 SeaController 上的注解把关
 */
@Service
@RequiredArgsConstructor
public class SeaClaimRecordService {

    // P0-5 batch A: duplicated string literals (Sonar java:S1192)
    private static final String LIT_CLAIM = "claim";

    private final BizApprovalMapper approvalMapper;
    private final BizApprovalNodeMapper approvalNodeMapper;
    private final BizCustomerMapper customerMapper;
    private final SysUserMapper userMapper;
    private final OrgScopeResolver scopeResolver;

    /** 捞取记录：一页记录 + 四格统计 */
    public Map<String, Object> claimRecords(int current, int size, String status, String dateFrom, String dateTo,
                                            String keyword) {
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

        return result;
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
        // 【2026-12-29 P2】可见集为空 → 直接全 0（MyBatis-Plus 对空 list 的 in() 会渲染成 IN ()，MySQL 语法错 500）
        if (visibleApplicants != null && visibleApplicants.isEmpty()) {
            return Map.of("total", 0L, "approved", 0L, "rejected", 0L, "pending", 0L);
        }
        if (visibleApplicants != null) claimBase.in(BizApproval::getApplicantId, visibleApplicants);
        long totalAll = approvalMapper.selectCount(claimBase);
        long approved = countClaim("approved", visibleApplicants);
        long rejected = countClaim("rejected", visibleApplicants);
        long pending = countClaim("reviewing", visibleApplicants);
        return Map.of("total", totalAll, "approved", approved, "rejected", rejected, "pending", pending);
    }

    private long countClaim(String status, List<Long> visibleApplicants) {
        if (visibleApplicants != null && visibleApplicants.isEmpty()) return 0L;
        return approvalMapper.selectCount(new LambdaQueryWrapper<BizApproval>()
                .eq(BizApproval::getApprovalType, LIT_CLAIM).eq(BizApproval::getStatus, status)
                .in(visibleApplicants != null, BizApproval::getApplicantId, visibleApplicants));
    }
}
