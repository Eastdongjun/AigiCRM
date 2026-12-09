package com.aigicrm.module.approval.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.aigicrm.common.BusinessException;
import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.approval.entity.BizApproval;
import com.aigicrm.module.approval.entity.BizApprovalNode;
import com.aigicrm.module.approval.mapper.BizApprovalMapper;
import com.aigicrm.module.approval.mapper.BizApprovalNodeMapper;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.customer.mapper.BizCustomerMapper;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static com.aigicrm.module.approval.service.ApprovalService.LIT_APPROVAL;
import static com.aigicrm.module.approval.service.ApprovalService.LIT_APPROVED;
import static com.aigicrm.module.approval.service.ApprovalService.LIT_PENDING;
import static com.aigicrm.module.approval.service.ApprovalService.LIT_REJECTED;
import static com.aigicrm.module.approval.service.ApprovalService.LIT_REVIEWING;
import static com.aigicrm.module.approval.service.ApprovalService.LIT_STORAGE;
import static com.aigicrm.module.approval.service.ApprovalService.LIT_WAITING;
import static com.aigicrm.module.approval.service.ApprovalService.LIT_X;

/**
 * 审批的查询与统计: 列表页签与数据范围、关键字过滤、详情可见性、名称回填、统计口径、在途存储申请判定。
 *
 * <p>【2026-12-09 拆分】从 {@link ApprovalService} 原样搬来: 方法体逐字不变, 日志名、异常文案都不变。
 * 不是 Spring Bean, 由门面按需创建; 事务边界留在门面的入口方法上, 这里的代码都在那个事务里跑。</p>
 */
@RequiredArgsConstructor
final class ApprovalQuery {

    private final BizApprovalMapper approvalMapper;
    private final BizApprovalNodeMapper approvalNodeMapper;
    private final BizCustomerMapper customerMapper;
    private final SysUserMapper userMapper;
    private final SysDeptMapper deptMapper;
    private final OrgScopeResolver scopeResolver;

    IPage<BizApproval> page(int current, int size, String tab, String type, String keyword, Long userId, Long deptId) {
        LambdaQueryWrapper<BizApproval> wrapper = new LambdaQueryWrapper<>();

        if (LIT_PENDING.equals(tab)) {
            // 待我审批的
            List<BizApprovalNode> nodes = approvalNodeMapper.selectList(
                    new LambdaQueryWrapper<BizApprovalNode>()
                            .eq(BizApprovalNode::getApproverId, userId)
                            .eq(BizApprovalNode::getStatus, LIT_PENDING)
            );
            if (nodes.isEmpty()) {
                return new Page<>(current, size);
            }
            List<Long> approvalIds = nodes.stream().map(BizApprovalNode::getApprovalId).toList();
            wrapper.in(BizApproval::getId, approvalIds);
        } else if ("mine".equals(tab)) {
            wrapper.eq(BizApproval::getApplicantId, userId);
        } else if (LIT_REVIEWING.equals(tab) || LIT_APPROVED.equals(tab) || LIT_REJECTED.equals(tab)) {
            wrapper.eq(BizApproval::getStatus, tab);
            // 历史/进行中数据范围：所有人（含 admin）都按角色数据范围过滤
            applyDataScope(wrapper, userId);
        } else if ("all".equals(tab)) {
            // 所有人（含 admin）都按角色数据范围过滤
            applyDataScope(wrapper, userId);
        } else {
            // 【DeepSeek四审 P1 修复 2026-09-22】未知/空 tab 不再落入"无范围过滤"分支
            // (旧代码传 tab=x 可越过个人过滤看全集团列表)。白名单外按最窄口径套本人相关范围
            applyDataScope(wrapper, userId);
        }

        if (StringUtils.hasText(type)) {
            wrapper.eq(BizApproval::getApprovalType, type);
        }
        applyKeywordFilter(wrapper, keyword);
        if (deptId != null) {
            // 部门筛选：申请人所属组织在子树内（含全部子部门）
            java.util.List<Long> deptIds = com.aigicrm.common.util.DeptTreeUtils.expandSubtree(deptMapper, deptId);
            java.util.List<Long> uids = userMapper.selectList(
                    new LambdaQueryWrapper<SysUser>().in(SysUser::getDeptId, deptIds))
                    .stream().map(SysUser::getId).toList();
            if (uids.isEmpty()) return new Page<>(current, size);
            wrapper.in(BizApproval::getApplicantId, uids);
        }
        // 【LIST-ORDER-TIEBREAK 2026-12-08】排序键必须唯一：只按时间排，同一秒提交的单据一多翻页会漏行
        wrapper.orderByDesc(BizApproval::getCreatedAt).orderByDesc(BizApproval::getId);

        IPage<BizApproval> page = approvalMapper.selectPage(new Page<>(current, size), wrapper);
        for (BizApproval a : page.getRecords()) {
            fillApprovalNames(a);
        }
        // 【11-08 修复清单9】列表行带 currentApprover(当前节点审批人==登录用户, MP 同批消费)
        markCurrentApprover(page.getRecords(), userId);
        return page;
    }

    /**
     * 【11-08 修复清单9】currentApprover 标记: 当前节点(状态=pending)的审批人是否为登录用户。
     * 批量查本页所有单据的 pending 节点(与审批引擎推进语义一致: 同一时刻至多一个 pending 节点,
     * 防御性兼容并行节点的 anyMatch), 非当前审批人置 false, 无 pending 节点(已终态)置 false。
     */
    private void markCurrentApprover(List<BizApproval> records, Long userId) {
        if (records.isEmpty()) return;
        List<Long> ids = records.stream().map(BizApproval::getId).toList();
        List<BizApprovalNode> pendingNodes = approvalNodeMapper.selectList(
                new LambdaQueryWrapper<BizApprovalNode>()
                        .in(BizApprovalNode::getApprovalId, ids)
                        .eq(BizApprovalNode::getStatus, LIT_PENDING)
                        .orderByAsc(BizApprovalNode::getNodeOrder).orderByAsc(BizApprovalNode::getId));
        Map<Long, List<BizApprovalNode>> byApproval = new HashMap<>();
        for (BizApprovalNode n : pendingNodes) {
            byApproval.computeIfAbsent(n.getApprovalId(), k -> new java.util.ArrayList<>()).add(n);
        }
        for (BizApproval a : records) {
            List<BizApprovalNode> cur = byApproval.get(a.getId());
            a.setCurrentApprover(userId != null && cur != null && cur.stream()
                    .anyMatch(n -> userId.equals(n.getApproverId())));
        }
    }

    private void applyKeywordFilter(LambdaQueryWrapper<BizApproval> wrapper, String keyword) {
        if (!StringUtils.hasText(keyword)) {
            return;
        }
        String normalized = keyword.trim();
        List<Long> customerIds = customerMapper.selectList(new LambdaQueryWrapper<BizCustomer>()
                        .like(BizCustomer::getCustomerName, normalized)
                        .or()
                        .like(BizCustomer::getCustomerCode, normalized))
                .stream()
                .map(BizCustomer::getId)
                .toList();
        List<Long> applicantIds = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                        .like(SysUser::getRealName, normalized)
                        .or()
                        .like(SysUser::getUsername, normalized))
                .stream()
                .map(SysUser::getId)
                .toList();
        wrapper.and(matched -> {
            matched.like(BizApproval::getApprovalCode, normalized);
            if (!customerIds.isEmpty()) {
                matched.or().in(BizApproval::getCustomerId, customerIds);
            }
            if (!applicantIds.isEmpty()) {
                matched.or().in(BizApproval::getApplicantId, applicantIds);
            }
        });
    }

    private void fillNodeApproverNames(List<BizApprovalNode> nodes) {
        for (BizApprovalNode node : nodes) {
            if (node.getApproverId() != null) {
                SysUser approver = userMapper.selectById(node.getApproverId());
                if (approver == null) {
                    markApproverInvalidIfPending(node);
                } else {
                    node.setApproverName(approver.getRealName());
                    if (isInvalidApprover(approver)) markApproverInvalidIfPending(node);
                }
            }
        }
    }

    private boolean isInvalidApprover(SysUser approver) {
        return (approver.getStatus() == null || approver.getStatus() != 1)
                || (approver.getDeleted() != null && approver.getDeleted() == 1);
    }

    private void markApproverInvalidIfPending(BizApprovalNode node) {
        if (LIT_PENDING.equals(node.getStatus()) || LIT_WAITING.equals(node.getStatus())) {
            node.setApproverInvalid(true);
        }
    }

    Map<String, Object> detail(Long approvalId, Long userId) {
        BizApproval approval = approvalMapper.selectById(approvalId);
        if (approval == null || !canViewApproval(approval, userId)) {
            throw new BusinessException(LIT_X);
        }
        fillApprovalNames(approval);
        List<BizApprovalNode> nodes = approvalNodeMapper.selectList(new LambdaQueryWrapper<BizApprovalNode>()
                .eq(BizApprovalNode::getApprovalId, approvalId)
                .orderByAsc(BizApprovalNode::getNodeOrder).orderByAsc(BizApprovalNode::getId));
        fillNodeApproverNames(nodes);
        Map<String, Object> result = new HashMap<>();
        result.put(LIT_APPROVAL, approval);
        result.put("nodes", nodes);
        // 【11-08 修复清单9】详情同批带 currentApprover(与列表行同口径: 当前 pending 节点审批人==登录用户)
        boolean currentApprover = nodes.stream()
                .filter(n -> LIT_PENDING.equals(n.getStatus()))
                .anyMatch(n -> userId != null && userId.equals(n.getApproverId()));
        approval.setCurrentApprover(currentApprover);
        result.put("currentApprover", currentApprover);
        return result;
    }

    private boolean canViewApproval(BizApproval approval, Long userId) {
        if (userId.equals(approval.getApplicantId())) return true;
        if (approvalNodeMapper.selectCount(new LambdaQueryWrapper<BizApprovalNode>()
                .eq(BizApprovalNode::getApprovalId, approval.getId())
                .eq(BizApprovalNode::getApproverId, userId)) > 0) return true;
        // 【2026-09-19 接入权限矩阵】(approval,view) 显式配置优先，未配置回退角色数据范围
        List<Long> visible = scopeResolver.resolveModuleUsers(SecurityUtils.getCurrentUser(), LIT_APPROVAL);
        return visible == null || visible.contains(approval.getApplicantId());
    }

    /**
     * 应用审批数据范围
     *
     * 【需求】非 admin 仅见本人申请或本人参与的审批；空范围时不生成 IN () 语法错误
     * 【方法】本人参与列表为空时退化为"仅本人申请"，保证 SQL 合法且语义正确
     * 【业务规则】admin 不走本方法（全量可见）
     */
    private void applyDataScope(LambdaQueryWrapper<BizApproval> w, Long userId) {
        // 【修复 2026-08-08 审批范围】在"本人申请 ∨ 本人参与"基础上并入数据范围可见用户(含系统级开关)，
        // 上级/组织负责人可见下级审批；all 范围(null)不过滤。
        // 【2026-09-19 接入权限矩阵】(approval,view) 显式配置优先，未配置回退角色数据范围
        // 【WP7】双轨读开关已内置于 resolveModuleUsers 入口(perm.read.approval=new 切内核)
        List<Long> visible = scopeResolver.resolveModuleUsers(SecurityUtils.getCurrentUser(), LIT_APPROVAL);
        if (visible == null) return; // all 范围：全量可见
        List<Long> involved = myInvolvedApprovalIds(userId);
        boolean hasVisible = !visible.isEmpty();
        boolean hasInvolved = !involved.isEmpty();
        if (!hasVisible && !hasInvolved) return; // 防御：两者皆空时不生成 IN () 语法错误
        w.and(x -> {
            if (hasVisible) x.in(BizApproval::getApplicantId, visible); // 本人恒在 visible 中
            if (hasInvolved) {
                if (hasVisible) x.or().in(BizApproval::getId, involved); // 本人参与的审批
                else x.in(BizApproval::getId, involved);
            }
        });
    }

    Map<String, Long> statistics(Long userId) {
        Map<String, Long> stats = new HashMap<>();

        long pending = approvalNodeMapper.selectCount(
                new LambdaQueryWrapper<BizApprovalNode>()
                        .eq(BizApprovalNode::getApproverId, userId)
                        .eq(BizApprovalNode::getStatus, LIT_PENDING)
        );
        stats.put(LIT_PENDING, pending);

        stats.put("mine", approvalMapper.selectCount(
                new LambdaQueryWrapper<BizApproval>().eq(BizApproval::getApplicantId, userId)));

        // 数据范围：所有人（含 admin）都按角色数据范围统计（与列表口径一致）
        LambdaQueryWrapper<BizApproval> scoped = new LambdaQueryWrapper<>();
        applyDataScope(scoped, userId);

        stats.put(LIT_REVIEWING, approvalMapper.selectCount(
                scoped.clone().eq(BizApproval::getStatus, LIT_REVIEWING)));

        stats.put("all", approvalMapper.selectCount(scoped.clone()));

        LocalDateTime monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay();
        stats.put("approvedThisMonth", approvalMapper.selectCount(
                scoped.clone().eq(BizApproval::getStatus, LIT_APPROVED)
                        .ge(BizApproval::getUpdatedAt, monthStart)));
        stats.put("rejectedThisMonth", approvalMapper.selectCount(
                scoped.clone().eq(BizApproval::getStatus, LIT_REJECTED)
                        .ge(BizApproval::getUpdatedAt, monthStart)));
        // 【工作流复核确认修复】补全量口径键: 页签角标原用 ThisMonth 而列表 tab=approved/rejected 返回
        // 全部历史,凡有历史单据角标与分页 total 必对不上(INV-12)。前端角标换用全量键,ThisMonth 保留给指标条。
        stats.put("approvedTotal", approvalMapper.selectCount(
                scoped.clone().eq(BizApproval::getStatus, LIT_APPROVED)));
        stats.put("rejectedTotal", approvalMapper.selectCount(
                scoped.clone().eq(BizApproval::getStatus, LIT_REJECTED)));
        return stats;
    }

    /** 当前用户参与过的审批ID（任一审批节点归属），用于数据范围过滤 */
    private List<Long> myInvolvedApprovalIds(Long userId) {
        return approvalNodeMapper.selectList(
                        new LambdaQueryWrapper<BizApprovalNode>()
                                .eq(BizApprovalNode::getApproverId, userId))
                .stream().map(BizApprovalNode::getApprovalId).distinct().toList();
    }

    /** 【D1=A 2026-10-18】申请人在途 storage 单(供 apply-info 与提交侧共用同一口径)。 */
    boolean hasPendingStorageApply(Long applicantId) {
        if (applicantId == null) return false;
        Long active = approvalMapper.selectCount(
                new LambdaQueryWrapper<BizApproval>()
                        .eq(BizApproval::getApplicantId, applicantId)
                        .eq(BizApproval::getApprovalType, LIT_STORAGE)
                        .in(BizApproval::getStatus, LIT_REVIEWING, LIT_PENDING));
        return active != null && active > 0;
    }

    private void fillApprovalNames(BizApproval approval) {
        if (approval.getApplicantId() != null) {
            SysUser user = userMapper.selectById(approval.getApplicantId());
            if (user != null) approval.setApplicantName(user.getRealName());
        }
        if (approval.getCustomerId() != null) {
            BizCustomer customer = customerMapper.selectById(approval.getCustomerId());
            if (customer != null) approval.setCustomerName(customer.getCustomerName());
        }
    }
}
