package com.aigicrm.module.approval.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.aigicrm.common.BusinessException;
import com.aigicrm.module.approval.entity.BizApproval;
import com.aigicrm.module.approval.entity.BizApprovalNode;
import com.aigicrm.module.approval.entity.BizApprovalConfig;
import com.aigicrm.module.approval.mapper.BizApprovalConfigMapper;
import com.aigicrm.module.approval.mapper.BizApprovalMapper;
import com.aigicrm.module.approval.mapper.BizApprovalNodeMapper;
import com.aigicrm.module.sea.entity.BizSeaPool;
import com.aigicrm.module.sea.mapper.BizSeaPoolMapper;
import com.aigicrm.module.sea.service.SeaService;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import java.time.LocalDateTime;
import java.util.List;
import static com.aigicrm.module.approval.service.ApprovalService.LIT_APPROVED;
import static com.aigicrm.module.approval.service.ApprovalService.LIT_CLAIM;
import static com.aigicrm.module.approval.service.ApprovalService.LIT_EXTEND;
import static com.aigicrm.module.approval.service.ApprovalService.LIT_EXTENDDAYS;
import static com.aigicrm.module.approval.service.ApprovalService.LIT_PENDING;
import static com.aigicrm.module.approval.service.ApprovalService.LIT_PENDING_APPROVAL;
import static com.aigicrm.module.approval.service.ApprovalService.LIT_REJECTED;
import static com.aigicrm.module.approval.service.ApprovalService.LIT_REVIEWING;
import static com.aigicrm.module.approval.service.ApprovalService.LIT_WAITING;
import static com.aigicrm.module.approval.service.ApprovalService.LIT_X;

/**
 * 审批的流转: 通过、驳回、管理员转交, 以及阶段感知的节点推进与整单收尾。
 *
 * <p>【2026-12-09 拆分】从 {@link ApprovalService} 原样搬来: 方法体逐字不变, 日志名、异常文案都不变。
 * 不是 Spring Bean, 由门面按需创建; 事务边界留在门面的入口方法上, 这里的代码都在那个事务里跑。</p>
 */
@RequiredArgsConstructor
final class ApprovalStateMachine {

    private final BizApprovalMapper approvalMapper;
    private final BizApprovalNodeMapper approvalNodeMapper;
    private final BizApprovalConfigMapper approvalConfigMapper;
    private final SysUserMapper userMapper;
    private final BizSeaPoolMapper seaPoolMapper;
    private final SeaService seaService;
    private final com.aigicrm.security.SecurityAuditService securityAudit;
    /** 拆分时引入的协作对象(同样由门面创建) */
    private final ApprovalExtraData extraJson;
    /** 拆分时引入的协作对象(同样由门面创建) */
    private final ApprovalActionExecutor executor;

    /**
     * 【议题二.1 裁决 2026-09-19】管理员手动转交:把待办(pending/waiting)节点的审批人
     * 换成指定有效用户。仅平台 admin;审批主行锁(与 approve/reject 同款防死锁);
     * 新审批人须存在且启用;审计留痕。
     */
    void transferNode(Long approvalId, Long nodeId, Long newApproverId) {
        if (!SecurityUtils.hasAuthority("approval:transfer")) {
            throw new BusinessException(403, "无审批节点转交权限(approval:transfer)");
        }
        BizApproval approval = approvalMapper.selectByIdForUpdate(approvalId);
        if (approval == null
                || LIT_APPROVED.equals(approval.getStatus()) || LIT_REJECTED.equals(approval.getStatus())) {
            throw new BusinessException("审批不存在或已结束,无法转交");
        }
        BizApprovalNode node = approvalNodeMapper.selectById(nodeId);
        if (node == null || !approvalId.equals(node.getApprovalId())) {
            throw new BusinessException("审批节点不存在或不属于该审批单");
        }
        if (!LIT_PENDING.equals(node.getStatus()) && !LIT_WAITING.equals(node.getStatus())) {
            throw new BusinessException("仅待审批(pending/waiting)节点可转交");
        }
        SysUser target = userMapper.selectById(newApproverId);
        if (target == null || target.getStatus() == null || target.getStatus() != 1
                || (target.getDeleted() != null && target.getDeleted() == 1)) {
            throw new BusinessException("目标审批人不存在或已停用");
        }
        Long oldApproverId = node.getApproverId();
        node.setApproverId(newApproverId);
        approvalNodeMapper.updateById(node);
        securityAudit.userAdminEvent("approval_transfer", newApproverId, target.getUsername());
        org.slf4j.LoggerFactory.getLogger(ApprovalService.class).info(
                "审批节点转交 approvalId={} nodeId={} {} -> {} actor={}",
                approvalId, nodeId, oldApproverId, newApproverId, SecurityUtils.getCurrentUserId());
    }

    /**
     * 【延期B 2026-10-17 用户裁决】审批人可改延期天数:
     * extendDaysOverride 非 null 时仅限 extend 单,校验 1~3650 后合并进 extraData.extendDays
     * (执行侧单源读取)。串行/会签多节点下以最后一次带调整的审批为准;节点流转注释追加天数留痕。
     */
    void approve(Long approvalId, String comment, Integer extendDaysOverride) {
        Long approverId = SecurityUtils.getCurrentUserId();
        // 【PR-22 活体发现 2026-09-19】先锁审批主行再操作节点:串行化同单并发,
        // 消除双人各自锁自己节点再互取消对方的 AB-BA 死锁;败者等锁后看到节点已被取消,
        // 走统一 404 文案而非 500 死锁
        BizApproval approval = approvalMapper.selectByIdForUpdate(approvalId);
        // 【2026-08-14 404 防探测】单条语义接口统一文案: 不存在/已结束/无审批节点均返回同一消息, 消除存在性 oracle
        if (approval == null) throw new BusinessException(LIT_X);

        // 【P0 审批状态机】终态守卫：已驳回/已通过的审批不得再操作（防驳回后复活）。
        // 合法态含 pending(库默认值/历史存量) 与 reviewing(发起时写入)，终态仅 approved/rejected。
        if (LIT_APPROVED.equals(approval.getStatus()) || LIT_REJECTED.equals(approval.getStatus())) {
            throw new BusinessException(LIT_X);
        }

        BizApprovalNode node = approvalNodeMapper.selectOne(
                new LambdaQueryWrapper<BizApprovalNode>()
                        .eq(BizApprovalNode::getApprovalId, approvalId)
                        .eq(BizApprovalNode::getApproverId, approverId)
                        .eq(BizApprovalNode::getStatus, LIT_PENDING)
        );
        if (node == null) throw new BusinessException(LIT_X);

        // 【L1 2026-10-12 测试报告】自审自批闸门(审批侧兜底): 申请人不得审批自己发起的申请
        // (此前 extend 未配置独立流程时节点回退到直属领导, 领导本人发起即可自批 +360 真实生效)。
        // 卡死单据由管理员 transferNode 转交处置; 提交侧同批已加"唯一审批人=本人"拒单。
        if (approverId.equals(approval.getApplicantId())) {
            throw new BusinessException("申请人不能审批自己发起的申请(自审自批已被禁止)；请联系管理员转交审批节点");
        }

        // 【延期B 2026-10-17】审批人调整延期天数:先校验(类型/范围)后生效,失败随事务回滚不留半态;
        // 调整值合并进 extraData 并在节点意见中留痕
        Integer adjustedExtendDays = null;
        if (extendDaysOverride != null) {
            if (!LIT_EXTEND.equals(approval.getApprovalType())) {
                throw new BusinessException("仅延期审批可调整延期天数");
            }
            adjustedExtendDays = extraJson.validateExtendDays(extendDaysOverride);
            comment = (comment == null || comment.isBlank() ? "" : comment.trim())
                    + "；延期天数: " + adjustedExtendDays + " 天";
        }

        // 【PR-02 2026-09-19 并发/重复点击】条件流转:仅 pending 可被审批。affected=0 说明
        // 重复点击或并发竞争中他人已处理,直接拒绝——多人同时通过结果唯一。
        int transitioned = approvalNodeMapper.update(null, new LambdaUpdateWrapper<BizApprovalNode>()
                .set(BizApprovalNode::getAction, "approve")
                .set(BizApprovalNode::getComment, comment)
                .set(BizApprovalNode::getOperatedAt, LocalDateTime.now())
                .set(BizApprovalNode::getStatus, LIT_APPROVED)
                .eq(BizApprovalNode::getId, node.getId())
                .eq(BizApprovalNode::getStatus, LIT_PENDING));
        if (transitioned != 1) {
            throw new BusinessException("该审批已处理，请刷新后查看");
        }
        node.setStatus(LIT_APPROVED);
        // 【延期B】调整值持久化进审批单(执行侧单源读 extraData.extendDays;多节点下后调整者覆盖)
        if (adjustedExtendDays != null) {
            approval.setExtraData(extraJson.mergeExtraDataField(approval.getExtraData(), LIT_EXTENDDAYS, adjustedExtendDays));
            approvalMapper.updateById(approval);
        }
        advanceApproval(approval, node);
    }

    /**
     * 【PR-02 2026-09-19】阶段感知推进(或签/会签/串行统一执行):
     * <ul>
     *   <li>存量在途单(节点均无 configId)维持原扁平会签口径:全部 pending 清零即整单通过;</li>
     *   <li>新式节点按 nodeOrder 分阶段:阶段内 ANY(或签)任一合格审批人通过即完成该节点组,
     *       其余待办取消;ALL(会签)需本阶段全部通过;阶段完成后激活下一 waiting 阶段(串行按序),
     *       无下一阶段则整单通过并回写业务(条件更新保证并发下只回写一次)。</li>
     * </ul>
     */
    private void advanceApproval(BizApproval approval, BizApprovalNode approvedNode) {
        List<BizApprovalNode> nodes = approvalNodeMapper.selectList(
                new LambdaQueryWrapper<BizApprovalNode>()
                        .eq(BizApprovalNode::getApprovalId, approval.getId())
                        .orderByAsc(BizApprovalNode::getNodeOrder).orderByAsc(BizApprovalNode::getId));

        if (handleLegacyApproval(approval, nodes)) return;

        int myStage = approvedNode.getNodeOrder() != null ? approvedNode.getNodeOrder() : 1;
        boolean anySignMode = "ANY".equalsIgnoreCase(approvedNode.getSignMode());
        List<BizApprovalNode> stageNodes = nodes.stream()
                .filter(n -> n.getNodeOrder() != null && n.getNodeOrder() == myStage).toList();
        // 或签:本人已通过(条件流转保证唯一)即阶段完成;会签:本阶段 pending 清零
        boolean stageDone = anySignMode
                || stageNodes.stream().noneMatch(n -> LIT_PENDING.equals(n.getStatus()));
        if (!stageDone) return;

        cancelPendingStageNodes(stageNodes);
        int nextStage = findNextStage(nodes, myStage);
        if (nextStage == Integer.MAX_VALUE) {
            // 无后续阶段:确认全单无未完结节点(防御性,串行下自然成立)
            boolean anyOpen = nodes.stream()
                    .anyMatch(n -> LIT_PENDING.equals(n.getStatus()) || LIT_WAITING.equals(n.getStatus()));
            if (!anyOpen) {
                finalizeApproval(approval);
            }
            return;
        }
        activateStage(nodes, nextStage);
        updateCurrentNode(approval, nodes, nextStage);
    }

    /** 存量扁平会签：全部 pending 清零即整单通过；返回 true 表示已按 legacy 处理。 */
    private boolean handleLegacyApproval(BizApproval approval, List<BizApprovalNode> nodes) {
        boolean legacy = nodes.stream().noneMatch(n -> n.getConfigId() != null);
        if (!legacy) return false;
        long pendingCount = nodes.stream().filter(n -> LIT_PENDING.equals(n.getStatus())).count();
        if (pendingCount == 0) {
            finalizeApproval(approval);
        }
        return true;
    }

    private void cancelPendingStageNodes(List<BizApprovalNode> stageNodes) {
        for (BizApprovalNode s : stageNodes) {
            if (LIT_PENDING.equals(s.getStatus())) {
                approvalNodeMapper.update(null, new LambdaUpdateWrapper<BizApprovalNode>()
                        .set(BizApprovalNode::getStatus, LIT_REJECTED)
                        .set(BizApprovalNode::getAction, "cancelled")
                        .set(BizApprovalNode::getComment, "或签已完成，本节点自动取消")
                        .set(BizApprovalNode::getOperatedAt, LocalDateTime.now())
                        .eq(BizApprovalNode::getId, s.getId())
                        .eq(BizApprovalNode::getStatus, LIT_PENDING));
                s.setStatus(LIT_REJECTED); // 内存态与库同步,后续"全单是否完结"判定不吃过期快照
            }
        }
    }

    private int findNextStage(List<BizApprovalNode> nodes, int myStage) {
        int nextStage = Integer.MAX_VALUE;
        for (BizApprovalNode n : nodes) {
            if (n.getNodeOrder() != null && n.getNodeOrder() > myStage && n.getNodeOrder() < nextStage) {
                nextStage = n.getNodeOrder();
            }
        }
        return nextStage;
    }

    private void activateStage(List<BizApprovalNode> nodes, int nextStage) {
        for (BizApprovalNode n : nodes) {
            if (n.getNodeOrder() == nextStage && LIT_WAITING.equals(n.getStatus())) {
                approvalNodeMapper.update(null, new LambdaUpdateWrapper<BizApprovalNode>()
                        .set(BizApprovalNode::getStatus, LIT_PENDING)
                        .eq(BizApprovalNode::getId, n.getId())
                        .eq(BizApprovalNode::getStatus, LIT_WAITING));
            }
        }
    }

    private void updateCurrentNode(BizApproval approval, List<BizApprovalNode> nodes, int activatedStage) {
        Long nextConfigId = nodes.stream()
                .filter(n -> n.getNodeOrder() != null && n.getNodeOrder() == activatedStage && n.getConfigId() != null)
                .map(BizApprovalNode::getConfigId).findFirst().orElse(null);
        if (nextConfigId != null) {
            BizApprovalConfig cfg = approvalConfigMapper.selectById(nextConfigId);
            if (cfg != null) {
                approval.setCurrentNode(cfg.getFlowName());
                approvalMapper.updateById(approval);
            }
        }
    }

    /** 【PR-02】整单通过:reviewing→approved 条件更新,并发竞争下仅一个事务执行业务回写(只回写一次) */
    private void finalizeApproval(BizApproval approval) {
        int won = approvalMapper.update(null, new LambdaUpdateWrapper<BizApproval>()
                .set(BizApproval::getStatus, LIT_APPROVED)
                .eq(BizApproval::getId, approval.getId())
                .in(BizApproval::getStatus, LIT_REVIEWING, LIT_PENDING));
        if (won == 1) {
            approval.setStatus(LIT_APPROVED);
            executor.executeApprovalAction(approval);
        }
    }

    void reject(Long approvalId, String comment) {
        Long approverId = SecurityUtils.getCurrentUserId();
        // 【PR-22 活体发现】与 approve 同款主行锁:同单驳回/通过并发也须串行
        BizApproval approval = approvalMapper.selectByIdForUpdate(approvalId);
        // 【2026-08-14 404 防探测】与 approve 同款统一文案(不存在/已结束/无审批节点), 防存在性探测
        if (approval == null) throw new BusinessException(LIT_X);

        // 【P0 审批状态机】终态守卫：已通过/已驳回的审批不得再操作（防反向状态翻转）
        if (LIT_APPROVED.equals(approval.getStatus()) || LIT_REJECTED.equals(approval.getStatus())) {
            throw new BusinessException(LIT_X);
        }

        BizApprovalNode node = approvalNodeMapper.selectOne(
                new LambdaQueryWrapper<BizApprovalNode>()
                        .eq(BizApprovalNode::getApprovalId, approvalId)
                        .eq(BizApprovalNode::getApproverId, approverId)
                        .eq(BizApprovalNode::getStatus, LIT_PENDING)
        );
        if (node == null) throw new BusinessException(LIT_X);

        // 【PR-02 并发/重复点击】与 approve 同款条件流转
        int transitioned = approvalNodeMapper.update(null, new LambdaUpdateWrapper<BizApprovalNode>()
                .set(BizApprovalNode::getAction, "reject")
                .set(BizApprovalNode::getComment, comment)
                .set(BizApprovalNode::getOperatedAt, LocalDateTime.now())
                .set(BizApprovalNode::getStatus, LIT_REJECTED)
                .eq(BizApprovalNode::getId, node.getId())
                .eq(BizApprovalNode::getStatus, LIT_PENDING));
        if (transitioned != 1) {
            throw new BusinessException("该审批已处理，请刷新后查看");
        }

        // 【PR-02】整单驳回条件更新:并发下仅一个事务执行公海释放等业务回写
        int won = approvalMapper.update(null, new LambdaUpdateWrapper<BizApproval>()
                .set(BizApproval::getStatus, LIT_REJECTED)
                .eq(BizApproval::getId, approval.getId())
                .in(BizApproval::getStatus, LIT_REVIEWING, LIT_PENDING));
        if (won == 1) {
            approval.setStatus(LIT_REJECTED);
            releaseSeaClaimLock(approval, approvalId);
        }

        // 【P0 审批状态机】级联作废其他待审批节点，防终态后残留 pending 脏数据;
        // 【PR-02】串行未激活的 waiting 节点一并作废
        List<BizApprovalNode> siblings = approvalNodeMapper.selectList(
                new LambdaQueryWrapper<BizApprovalNode>()
                        .eq(BizApprovalNode::getApprovalId, approvalId)
                        .in(BizApprovalNode::getStatus, LIT_PENDING, LIT_WAITING));
        for (BizApprovalNode s : siblings) {
            s.setStatus(LIT_REJECTED);
            s.setAction("cancelled");
            s.setComment("审批已驳回，本节点自动作废");
            s.setOperatedAt(LocalDateTime.now());
            approvalNodeMapper.updateById(s);
        }
    }

    /** 捞取被拒绝时，释放公海锁定，其他人可以再捞取（整单驳回胜出的事务里调用，与 approve 的业务回写同样只做一次） */
    private void releaseSeaClaimLock(BizApproval approval, Long approvalId) {
        if (LIT_CLAIM.equals(approval.getApprovalType()) && approval.getCustomerId() != null) {
            BizSeaPool pool = seaPoolMapper.selectOne(
                    new LambdaQueryWrapper<BizSeaPool>()
                            .eq(BizSeaPool::getCustomerId, approval.getCustomerId())
                            .eq(BizSeaPool::getStatus, LIT_PENDING_APPROVAL)
            );
            if (pool != null) {
                // 【BUG-20261205-029】认领字段要显式 SET NULL(updateById 跳过 null), 释放口径收敛到 SeaService
                int released = seaService.releaseClaimLock(pool.getId());
                if (released != 1) {
                    org.slf4j.LoggerFactory.getLogger(ApprovalService.class).warn(
                            "捞取审批 {} 驳回，但池行 {} 已不在审批中，未释放认领字段", approvalId, pool.getId());
                }
            }
        }
    }
}
