package com.aigicrm.module.approval.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.aigicrm.common.BusinessException;
import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.approval.entity.BizApproval;
import com.aigicrm.module.approval.entity.BizApprovalFlow;
import com.aigicrm.module.approval.entity.BizApprovalNode;
import com.aigicrm.module.approval.entity.BizApprovalConfig;
import com.aigicrm.module.approval.mapper.BizApprovalConfigMapper;
import com.aigicrm.module.approval.mapper.BizApprovalFlowMapper;
import com.aigicrm.module.approval.mapper.BizApprovalMapper;
import com.aigicrm.module.approval.mapper.BizApprovalNodeMapper;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.customer.mapper.BizCustomerMapper;
import com.aigicrm.module.sea.entity.BizSeaPool;
import com.aigicrm.module.sea.mapper.BizSeaPoolMapper;
import com.aigicrm.module.sea.service.SeaConfigService;
import com.aigicrm.module.sea.service.SeaService;
import com.aigicrm.module.system.entity.SysDept;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.entity.SysUserRole;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.module.system.mapper.SysUserRoleMapper;
import com.aigicrm.module.system.service.SysUserService;
import com.aigicrm.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Year;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ApprovalService {
    // P0-5 batch A: duplicated string literals (Sonar java:S1192)
    private static final String LIT_PENDING = "pending";
    private static final String LIT_STORAGE = "storage";
    private static final String LIT_EXTEND = "extend";
    private static final String LIT_CLAIM = "claim";
    private static final String LIT_TRANSFER = "transfer";
    private static final String LIT_REVIEWING = "reviewing";
    private static final String LIT_EXTENDDAYS = "extendDays";
    private static final String LIT_APPROVED = "approved";
    private static final String LIT_REJECTED = "rejected";
    private static final String LIT_APPROVAL = "approval";
    private static final String LIT_WAITING = "waiting";
    private static final String LIT_X = "资源不存在或无权访问";
    private static final String LIT_PENDING_APPROVAL = "pending_approval";
    private static final String LIT_AVAILABLE = "available";


    private final BizApprovalConfigMapper approvalConfigMapper;
    private final BizApprovalMapper approvalMapper;
    private final BizApprovalNodeMapper approvalNodeMapper;
    private final BizApprovalFlowMapper approvalFlowMapper;
    private final BizCustomerMapper customerMapper;
    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysDeptMapper deptMapper;
    private final BizSeaPoolMapper seaPoolMapper;
    private final SeaService seaService;
    private final OrgScopeResolver scopeResolver;
    private final SeaConfigService seaConfigService;
    // 【P0 2026-10-16 体检修复】延期审批 extend 分支的归属/查看权限校验
    private final com.aigicrm.common.engine.CustomerAccessService customerAccessService;
    private final SysUserService userService;
    /** 【2026-11-02 副本收敛】延期公式统一走 CustomerService(CustomerService 不依赖本服务, 无环) */
    private final com.aigicrm.module.customer.service.CustomerService customerService;
    /** 【生命线 2026-11-02 裁决D】延期/转移事件记录 */
    private final com.aigicrm.module.customer.service.CustomerEventService customerEventService;
    /** 【PR-02】节点实例化收敛到 ApprovalConfigService.createNodes(唯一的实例化入口) */
    private final ApprovalConfigService approvalConfigService;
    /** 【议题一裁决】延期/保护期天数走系统配置(管理员可改) */
    private final com.aigicrm.module.system.service.SysConfigService configService;
    /** 【PR-09】集团成员查询(转移边界校验) */
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    /** 【议题二.1 裁决】转交审计 */
    private final com.aigicrm.security.SecurityAuditService securityAudit;

    /** 【D1=A 2026-10-18】审批类型白名单: 未知类型在提交入口一律 400, 不落无法执行的单据 */
    private static final java.util.Set<String> SUPPORTED_APPROVAL_TYPES =
            java.util.Set.of(LIT_CLAIM, LIT_TRANSFER, LIT_EXTEND, LIT_STORAGE);

    public IPage<BizApproval> page(int current, int size, String tab, String type, String keyword, Long userId, Long deptId) {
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

    public Map<String, Object> detail(Long approvalId, Long userId) {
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

    @Transactional
    public void submit(String type, Long customerId, String actionAfterApprove, String extraData) {
        Long applicantId = SecurityUtils.getCurrentUserId();
        // 【D1=A 2026-10-18】类型白名单: 未知类型 400, 防落"永远无法执行"的脏单
        type = normalizeApprovalType(type);
        // 【DEF-EXTRADATA-001 2026-11-18】空串/空白 extraData 规范化为 "{}"：
        // biz_approval.extra_data 为 MySQL JSON 列，"" 直插触发 Invalid JSON text → 500；
        // 无 extraData 语义的类型(如 claim)按空对象落库，需要参数的类型仍由各自解析器给出业务 400。
        extraData = (extraData == null || extraData.isBlank()) ? "{}" : extraData;

        // 【D1=A 存储空间】申请与客户无关: 忽略客户端 customerId;
        // 忽略客户端 oldQuota, 从库重新取当前配额后规范化 extraData
        // {"quota":new,"oldQuota":old,"reason":...} 落单(审批详情/执行侧单源读取)。
        if (LIT_STORAGE.equals(type)) {
            extraData = prepareStorageSubmit(applicantId, extraData);
            customerId = null;
        }

        // 公海捞取：检查是否已被他人申请
        if (LIT_CLAIM.equals(type) && customerId != null) {
            validateClaimSubmit(customerId, applicantId);
        }

        // 【体检 P1 2026-10-12】公海守卫(提交侧): 池内客户禁止发起延期/转移
        validateCustomerGuard(type, customerId);

        // 【2026-09-23 转移校验前移】接收人有效性+集团边界+归属校验前移到提交时 fail-fast
        if (LIT_TRANSFER.equals(type)) {
            validateTransferSubmit(customerId, extraData);
        }

        // 【延期B 2026-10-17 用户裁决】天数进审批单:提交时把申请天数快照进 extraData
        if (LIT_EXTEND.equals(type)) {
            extraData = snapshotExtendDays(extraData);
        }

        String prefix = "P" + Year.now().getValue() + "-";

        BizApproval approval = new BizApproval();
        approval.setApprovalType(type);
        approval.setApplicantId(applicantId);
        approval.setCustomerId(customerId);
        approval.setActionAfterApprove(actionAfterApprove);
        approval.setExtraData(extraData);
        approval.setStatus(LIT_REVIEWING);
        // 【A3 2026-10-20/21 复核修复】取号+插入改为"集团行 FOR UPDATE 取号锁 + 锁定读 +
        // 唯一键冲突有限重试": MAX+1 取号原本无行锁, 并发提交会算出同一编号, 后提交方撞
        // uk_tenant_approval_code 直接 500; 详见 insertWithCodeGenerationRetry 注释
        // (死锁刻意不捕获: InnoDB 死锁回滚整个事务, 事务内重试会造成部分提交)。
        insertWithCodeGenerationRetry(approval, prefix);

        instantiateApprovalNodes(approval, type);
        approvalMapper.updateById(approval);
    }

    private static String normalizeApprovalType(String type) {
        String normalized = type == null ? null : type.trim();
        if (normalized == null || !SUPPORTED_APPROVAL_TYPES.contains(normalized)) {
            throw new BusinessException(400, "不支持的审批类型: " + normalized);
        }
        return normalized;
    }

    /** 存储空间申请提交：锁申请人行→校验配额/在途单→规范化 extraData（客户置空由调用方处理）。 */
    private String prepareStorageSubmit(Long applicantId, String extraData) {
        StorageQuotaRequest request = parseStorageQuotaRequest(extraData);
        String reason = userService.validateStorageApplyReason(request.reason());
        // 串行化同一申请人的并发提交: 在任何普通读(会建立 RR 快照)之前先锁用户行,
        // 保证等锁返回后重新建立的快照能看到前一笔已提交的在途单, 避免并发落两张。
        jdbc.queryForList("SELECT id FROM sys_user WHERE id = ? AND deleted = 0 FOR UPDATE",
                Long.class, applicantId);
        SysUser current = userService.validateStorageQuotaRequest(applicantId, request.quota());
        if (hasPendingStorageApply(applicantId)) {
            throw new BusinessException("您已有进行中的存储空间申请，请等待审批完成后再提交");
        }
        return buildStorageExtraData(request.quota(), current.getStorageQuota(), reason);
    }

    /** 公海捞取提交校验：池行、池级权限、可见范围、在途单，最后原子条件更新锁池。 */
    private void validateClaimSubmit(Long customerId, Long applicantId) {
        BizSeaPool pool = seaPoolMapper.selectOne(
                new LambdaQueryWrapper<BizSeaPool>()
                        .eq(BizSeaPool::getCustomerId, customerId)
                        .in(BizSeaPool::getStatus, List.of(LIT_AVAILABLE, LIT_PENDING_APPROVAL))
                        .orderByDesc(BizSeaPool::getEnterDate)
                        .last("LIMIT 1")
        );
        if (pool == null) {
            throw new BusinessException("该客户不在公海中");
        }
        // 【2026-08-10 池级权限】捞取权限按池判定(admin 恒有; 兼容存量 sea:claim 角色码)
        if (!seaConfigService.hasPoolPerm(pool.getPoolId(), SeaConfigService.PERM_CLAIM, SecurityUtils.getCurrentUser())
                && !SecurityUtils.hasAuthority("sea:claim")) {
            throw new BusinessException(403, "没有公海捞取权限");
        }
        // 可见范围校验：非 all 数据范围用户，必须可见该客户所在公海池，防止绕过前端捞取不可见池客户
        if (!"all".equals(SecurityUtils.getCurrentDataScope())
                && (pool.getPoolId() == null || seaConfigService.listVisible().stream()
                        .noneMatch(c -> c.getId().equals(pool.getPoolId())))) {
            throw new BusinessException("您没有该公海池的可见权限，无法捞取");
        }
        if (LIT_PENDING_APPROVAL.equals(pool.getStatus())) {
            throw new BusinessException("该客户已被他人申请捞取，正在审批中");
        }
        // 原子锁定：条件更新防止并发双捞（仅 status=available 可更新，affected==1 才成功）
        // 【体检 H5 2026-10-12】锁定同时写入 claim_date——超时释放任务(CustomerExpireTask
        // .releaseStaleClaimLocks)以 lt(claim_date, 截止) 筛超时行, 不写时间戳则 NULL 永不命中,
        // 无人审批的锁永久 pending_approval 锁死池行(此前生产 0 行受害, 纯代码修复)
        int locked = seaPoolMapper.update(null, new LambdaUpdateWrapper<BizSeaPool>()
                .set(BizSeaPool::getStatus, LIT_PENDING_APPROVAL)
                .set(BizSeaPool::getClaimUserId, applicantId)
                .set(BizSeaPool::getClaimDate, LocalDateTime.now())
                .eq(BizSeaPool::getId, pool.getId())
                .eq(BizSeaPool::getStatus, LIT_AVAILABLE));
        if (locked != 1) {
            throw new BusinessException("该客户已被他人申请捞取，正在审批中");
        }
    }

    /** 延期/转移的池内客户守卫；延期再校验可见性与在途单（客户行锁串行化并发）。 */
    private void validateCustomerGuard(String type, Long customerId) {
        if (!(LIT_EXTEND.equals(type) || LIT_TRANSFER.equals(type)) || customerId == null) return;
        // 【体检 P1 2026-10-12】池内客户禁止发起延期/转移——审批通过会把客户拉回私海口径
        // (延期直接 setStatus(normal)、转移盲改属主), 而池行仍 available 可被他人再捞, 造成双归属。
        BizCustomer guard = customerMapper.selectById(customerId);
        if (guard != null && "sea".equals(guard.getStatus())) {
            throw new BusinessException("客户已在公海池中，不能发起"
                    + (LIT_EXTEND.equals(type) ? "保护期延期" : "客户转移") + "；请先捞取回私海再操作");
        }
        if (LIT_EXTEND.equals(type)) {
            validateExtendSubmit(customerId, guard);
        }
    }

    private void validateExtendSubmit(Long customerId, BizCustomer guard) {
        // 【P0 2026-10-16 体检修复】extend 提交侧归属校验: 发起人必须对该客户有查看权限
        // (负责人/被分享/数据范围/公海池可见, 与详情页 canView 同链路)。
        // 旧实现只拦"池内客户", 任何持 incentive:view 者可对无权限客户发起 +360 天延期,
        // 审批人误批即生效(体检 P0-2 / 测试报告 M1)。
        if (guard == null) {
            throw new BusinessException("客户不存在, 无法发起保护期延期");
        }
        if (!customerAccessService.canView(customerId)) {
            throw new BusinessException(403, "您没有该客户的查看权限, 无法发起保护期延期");
        }
        // 【审查 backend-3 2026-10-18】同一客户只允许一张在途延期单:
        // 先对客户行加锁(事务内)串行化并发提交, 再数 reviewing/pending 单据;
        // 否则双击/并发可落两张单, 审批通过时同一天数会累加两次。
        jdbc.queryForList("SELECT id FROM biz_customer WHERE id = ? AND deleted = 0 FOR UPDATE",
                Long.class, customerId);
        Long activeExtend = approvalMapper.selectCount(
                new LambdaQueryWrapper<BizApproval>()
                        .eq(BizApproval::getCustomerId, customerId)
                        .eq(BizApproval::getApprovalType, LIT_EXTEND)
                        .in(BizApproval::getStatus, LIT_REVIEWING, LIT_PENDING));
        if (activeExtend != null && activeExtend > 0) {
            throw new BusinessException("该客户已有进行中的保护期延期审批，请等待审批完成后再提交");
        }
    }

    /** 【2026-09-23 转移校验前移】接收人有效性+集团边界+发起人归属校验，错误口径与审批执行侧一致。 */
    private void validateTransferSubmit(Long customerId, String extraData) {
        if (customerId == null) throw new BusinessException("转移必须指定客户");
        Long newOwnerId = parseTransferNewOwner(extraData);
        SysUser newOwner = userMapper.selectById(newOwnerId);
        if (newOwner == null || newOwner.getStatus() == null || newOwner.getStatus() != 1
                || (newOwner.getDeleted() != null && newOwner.getDeleted() == 1)) {
            throw new BusinessException("接收人不存在或已停用,转移失败;请转交后重试");
        }
        Long sessionGroup = com.aigicrm.common.scope.GroupScopeUtil.currentGroupOrNull();
        if (sessionGroup != null) {
            List<Long> groupMembers = com.aigicrm.common.scope.GroupScopeUtil
                    .userIdsInGroup(jdbc, sessionGroup);
            if (!groupMembers.contains(newOwnerId)) {
                throw new BusinessException("接收人不在当前集团");
            }
        }
        // 【P0 2026-10-17 体检修复】transfer 提交侧归属校验(与 extend 同口径):
        // 发起人必须能查看该客户; 客户不存在直接拒绝。放在接收人校验之后, 保持既有错误优先级。
        BizCustomer transferGuard = customerMapper.selectById(customerId);
        if (transferGuard == null) {
            throw new BusinessException("客户不存在, 无法发起客户转移");
        }
        if (!customerAccessService.canView(customerId)) {
            throw new BusinessException(403, "您没有该客户的查看权限, 无法发起客户转移");
        }
    }

    private String snapshotExtendDays(String extraData) {
        // 【延期B 2026-10-17 用户裁决】天数进审批单:提交时把申请天数快照进 extraData(审批人可见、
        // 审批通过前可调整,approve 侧 extendDays 参数覆盖此值)。默认取 sys_config
        // customer.extend.days;申请人显式传 extendDays 时校验 1~3650 后采用。存量/未带天数的
        // 在途单由执行侧回退 sys_config,兼容 2026-10-17 前发起的单据。
        Integer requestedDays = extractExtendDaysOrNull(extraData);
        // 兜底 365 = 2026-11-02 裁决A 终值(V2026.11.02.4 已把种子 360→365),配置缺失/脏值时与配置现值同口径
        int days = requestedDays != null ? requestedDays : getConfigInt("customer.extend.days", 365);
        return mergeExtraDataField(extraData, LIT_EXTENDDAYS, days);
    }

    /** 节点实例化：优先管理员配置流程（BizApprovalConfig），否则旧版按角色+直属领导。 */
    private void instantiateApprovalNodes(BizApproval approval, String type) {
        // 1. 优先查找管理员配置的审批流程（BizApprovalConfig，多行=串行阶段）
        Long activeConfigCount = approvalConfigMapper.selectCount(
                new LambdaQueryWrapper<BizApprovalConfig>()
                        .eq(BizApprovalConfig::getFlowType, type)
                        .eq(BizApprovalConfig::getStatus, 1)
        );
        if (activeConfigCount != null && activeConfigCount > 0) {
            instantiateFromConfig(approval, type);
        } else {
            // 2. 兜底：旧版流程配置（BizApprovalFlow），按角色+直属领导
            instantiateLegacyNodes(approval, type);
        }
        // 【L1 2026-10-12 测试报告】自审自批封堵(提交侧): 节点解析结果全部是申请人本人时,
        // 单据生而无人可审(本人被 approve 侧闸门拦、admin 非节点审批人 400)——直接拒绝提交并
        // 随事务回滚(含公海锁定释放), 提示走管理员配置独立审批人。混合场景(本人+他人)放行,
        // 由他人正常审批; approve 侧闸门兜底拦本人。
        List<BizApprovalNode> created = approvalNodeMapper.selectList(
                new LambdaQueryWrapper<BizApprovalNode>()
                        .eq(BizApprovalNode::getApprovalId, approval.getId()));
        if (!created.isEmpty() && created.stream().allMatch(n -> approval.getApplicantId().equals(n.getApproverId()))) {
            throw new BusinessException("审批流程解析出的审批人全部是申请人本人(自审自批已被禁止)，请联系管理员配置独立审批人后再提交");
        }
    }

    private void instantiateFromConfig(BizApproval approval, String type) {
        // 【PR-02 2026-09-19】节点实例化收敛到 ApprovalConfigService.createNodes:
        // 串行阶段(首阶段 pending、后续 waiting)+ 阶段内或签/会签(signMode 落节点)。
        List<Long> approverUserIds = approvalConfigService.createNodes(approval.getId(), type);
        if (approverUserIds.isEmpty()) {
            // 【PR-02/PR-03 前置】配置了流程但解析不出任何有效审批人:拒绝提交并随事务回滚,
            // 不产生无人可办的"审批中"假成功单据(完整提交预检属 PR-03,此处只堵串行引擎死锁)
            throw new BusinessException("审批流程已配置但无有效审批人，请联系管理员检查流程配置");
        }
        BizApprovalConfig first = approvalConfigMapper.selectOne(
                new LambdaQueryWrapper<BizApprovalConfig>()
                        .eq(BizApprovalConfig::getFlowType, type)
                        .eq(BizApprovalConfig::getStatus, 1)
                        .orderByAsc(BizApprovalConfig::getSortOrder)
                        .last("LIMIT 1")
        );
        approval.setCurrentNode(first != null ? first.getFlowName() : "");
    }

    private void instantiateLegacyNodes(BizApproval approval, String type) {
        List<BizApprovalFlow> flows = approvalFlowMapper.selectList(
                new LambdaQueryWrapper<BizApprovalFlow>()
                        .eq(BizApprovalFlow::getFlowType, type)
                        .eq(BizApprovalFlow::getStatus, 1)
                        .orderByAsc(BizApprovalFlow::getSortOrder)
        );
        SysUser applicant = userMapper.selectById(approval.getApplicantId());
        Long leaderId = findDirectLeader(applicant != null ? applicant.getDeptId() : null);
        int createdNodes = createLegacyNodes(approval.getId(), flows, leaderId);
        // 【PR-03 2026-09-19 零审批人封堵】legacy 路径与配置路径同口径:解析不出任何节点
        // 直接拒绝并随事务回滚(含公海锁定释放)——此前会静默落一张 reviewing 且零节点的
        // 永久卡死单(诊断 F03"假成功单据")。
        if (createdNodes == 0) {
            throw new BusinessException("审批流程未配置或无有效审批人，请联系管理员配置后再提交");
        }
        approval.setCurrentNode(flows.isEmpty() ? "" : flows.get(0).getFlowName());
    }

    private int createLegacyNodes(Long approvalId, List<BizApprovalFlow> flows, Long leaderId) {
        int createdNodes = 0;
        for (BizApprovalFlow flow : flows) {
            if (leaderId != null) {
                insertApprovalNode(approvalId, leaderId, flow.getSortOrder());
                createdNodes++;
            } else {
                List<SysUserRole> userRoles = userRoleMapper.selectList(
                        new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getRoleId, flow.getApproverRoleId())
                );
                for (SysUserRole ur : userRoles) {
                    insertApprovalNode(approvalId, ur.getUserId(), flow.getSortOrder());
                    createdNodes++;
                }
            }
        }
        return createdNodes;
    }

    private void insertApprovalNode(Long approvalId, Long approverId, Integer sortOrder) {
        BizApprovalNode node = new BizApprovalNode();
        node.setApprovalId(approvalId);
        node.setApproverId(approverId);
        node.setNodeOrder(sortOrder);
        node.setStatus(LIT_PENDING);
        approvalNodeMapper.insert(node);
    }

    /** 【A3 2026-10-20】审批编号取号重试上限: 首次 + 2 次退让(并发提交常见为 2~3 方同抢一号) */
    private static final int CODE_GEN_MAX_ATTEMPTS = 3;

    /**
     * 【A3 2026-10-20 取号行锁 + 有限重试；2026-10-21 复核修复】审批编号 MAX+1 取号
     * (selectMaxCodeByPrefix 普通 SELECT)并发兜底, 与 CustomerService 客户编号同款:
     * <ul>
     *   <li>【取号行锁】先对集团行 SELECT ... FOR UPDATE(本文件 :226/:300 的 jdbc 行锁先例
     *       同款写法), 同集团并发提交在取号前串行化, 取号读数即最新已提交值; 无集团上下文
     *       (null)时不加锁, 退让重试兜底。</li>
     *   <li>【有限重试】仅捕获 DuplicateKeyException(1062, MySQL 语句级失败, 事务完整,
     *       同事务内重试安全——submit 在 insert 前已有池行/客户行写锁的场景下, 1062 重试
     *       不会丢失这些前序写)。按 bump 递增退让, 上限 {@link #CODE_GEN_MAX_ATTEMPTS} 次,
     *       超限抛原始异常(不吞错)。
     *       <b>刻意不捕获 ConcurrencyFailureException(死锁 1213)</b>: InnoDB 死锁回滚整个
     *       事务而非单条语句, 在 @Transactional 内捕获继续执行会造成"前序写(如 claim 的
     *       池行锁定)已回滚、审批单与节点随提交重新生效"的部分提交——池行静默回到 available
     *       而审批单在途。死锁必须原样传播, 不做事务内重试。</li>
     * </ul>
     * 真实并发集成测试受限于仓库无 Testcontainers/H2(审计 F7, P2): 已补真实多线程 +
     * 模拟唯一索引的并发单测钉"各方全部成功且编号互不相同"。
     */
    private void insertWithCodeGenerationRetry(BizApproval approval, String prefix) {
        // 【A3 2026-10-21 取号行锁】集团行锁(同租户串行取号); 无集团上下文时无锁降级,
        // 由唯一键冲突退让重试兜底。
        Long tenantId = com.aigicrm.common.scope.GroupScopeUtil.currentGroupOrNull();
        if (tenantId != null) {
            jdbc.queryForList("SELECT id FROM sys_group WHERE id = ? FOR UPDATE", Long.class, tenantId);
        }
        RuntimeException last = null;
        for (int attempt = 1; attempt <= CODE_GEN_MAX_ATTEMPTS; attempt++) {
            try {
                // 锁定读读最新已提交值(不受本事务 RR 旧快照影响); 无集团上下文退回普通读+退让重试
                int maxCode = tenantId != null
                        ? java.util.Objects.requireNonNullElse(
                                approvalMapper.selectMaxCodeByPrefixForUpdate(prefix, tenantId), 0)
                        : approvalMapper.selectMaxCodeByPrefix(prefix, tenantId);
                approval.setApprovalCode(prefix + String.format("%03d", maxCode + 1 + (attempt - 1)));
                approvalMapper.insert(approval);
                return;
            } catch (org.springframework.dao.DuplicateKeyException e) {
                last = e;
            }
        }
        if (last != null) throw last;
    }

    /**
     * 【议题二.1 裁决 2026-09-19】管理员手动转交:把待办(pending/waiting)节点的审批人
     * 换成指定有效用户。仅平台 admin;审批主行锁(与 approve/reject 同款防死锁);
     * 新审批人须存在且启用;审计留痕。
     */
    @Transactional
    public void transferNode(Long approvalId, Long nodeId, Long newApproverId) {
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
    @Transactional
    public void approve(Long approvalId, String comment, Integer extendDaysOverride) {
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
            adjustedExtendDays = validateExtendDays(extendDaysOverride);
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
            approval.setExtraData(mergeExtraDataField(approval.getExtraData(), LIT_EXTENDDAYS, adjustedExtendDays));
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
            executeApprovalAction(approval);
        }
    }

    @Transactional
    public void reject(Long approvalId, String comment) {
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

    public Map<String, Long> statistics(Long userId) {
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

    private void executeApprovalAction(BizApproval approval) {
        switch (approval.getApprovalType()) {
            case LIT_CLAIM -> // 公海捞取 - 通过后客户归属变更（completeClaim 内部按 customerId 定位公海行）
                seaService.completeClaim(approval.getCustomerId(), approval.getApplicantId());
            case LIT_EXTEND -> executeExtendAction(approval);
            case LIT_TRANSFER -> executeTransferAction(approval);
            case LIT_STORAGE -> executeStorageAction(approval);
            default -> { /* 未知审批类型：无动作 */ }
        }
    }

    /** 延期执行：客户行悲观锁内累加已批天数并重算到期日。 */
    private void executeExtendAction(BizApproval approval) {
        // 【议题一裁决 2026-09-19 保护期决策表】延期天数走 sys_config(customer.extend.days,
        // 管理员可改,与保护期同口径);approved_extend_days 累加后由统一公式重算到期日
        // (=开票推导+累计已批延期)——删票回算开票部分不收回已批延期。
        // 【延期B 2026-10-17】天数改从审批单 extraData.extendDays 读取(提交快照+审批人
        // 可调整的最终值);2026-10-17 前的存量在途单无此键,回退 sys_config 保持旧行为。
        // 【审查 backend-3 2026-10-18】客户行悲观锁后再读改写 approved_extend_days:
        // 两张在途延期单并发通过时, 旧 selectById→内存加→updateById 会互相覆盖(少加天数);
        // 锁内累加保证串行、每单只加一次。approve 为 @Transactional, 锁持有到提交。
        BizCustomer customer = customerMapper.selectByIdForUpdate(approval.getCustomerId());
        if (customer == null) return;
        // 【体检 P1 2026-10-12】公海守卫(执行侧): 在途期间客户被释放进公海时,
        // 延期执行无条件 setStatus(normal) 会把客户拉回私海而池行残留——双归属。
        // 拒绝执行并随事务回滚(approve 是 @Transactional), 审批人应改走驳回。
        if ("sea".equals(customer.getStatus())) {
            throw new BusinessException("客户已进入公海，该延期审批不再适用；请驳回此单（捞取回私海后再发起）");
        }
        int extendDays = resolveExtendDays(approval);
        // 【2026-11-02 副本收敛】延期累加+到期日重算统一走 CustomerService.applyExtendApproval:
        // 原此处内联公式与 CustomerService.calculateExpireDates 为双副本(2026-10-09 公海死循环
        // 修复时两处同改的教训), 三线口径批(365/捞取180)收敛为单一来源。
        // 悲观锁语义不变: selectByIdForUpdate 的行锁在本 approve 事务内持有到提交,
        // applyExtendApproval 的读改写全部发生在锁内。
        java.time.LocalDate expireBefore = customer.getExpireDate();
        customerService.applyExtendApproval(customer, extendDays);
        // 【生命线 2026-11-02 裁决D】延期事件(操作人=批准人)
        customerEventService.record(customer.getId(),
                com.aigicrm.module.customer.service.CustomerEventService.TYPE_EXTEND,
                LocalDate.now(), "延期审批通过(+" + extendDays + " 天)",
                expireBefore != null ? expireBefore.toString() : null,
                customer.getExpireDate() != null ? customer.getExpireDate().toString() : null,
                SecurityUtils.getCurrentUserId());
    }

    /** 转移执行：解析接收人→有效性/集团边界校验→改属主与部门→记录转移事件。 */
    private void executeTransferAction(BizApproval approval) {
        // 转移 - 负责人变更（解析失败必须显式报错，随事务回滚，不得静默成功）
        if (approval.getExtraData() == null) return;
        try {
            Long newOwnerId = parseExecuteTransferOwner(approval.getExtraData());
            BizCustomer customer = customerMapper.selectById(approval.getCustomerId());
            if (customer != null) {
                applyTransferChange(customer, newOwnerId);
            }
        } catch (BusinessException be) {
            throw be; // 业务校验失败直接透传(不走通用 catch 拼接)
        } catch (Exception e) {
            throw new BusinessException("审批通过后客户转移处理失败: " + e.getMessage());
        }
    }

    private Long parseExecuteTransferOwner(String extraData) throws com.fasterxml.jackson.core.JsonProcessingException {
        com.fasterxml.jackson.databind.ObjectMapper om = new com.fasterxml.jackson.databind.ObjectMapper();
        @SuppressWarnings("unchecked")
        Map<String, Object> data = om.readValue(extraData, Map.class);
        return Long.valueOf(data.get("newOwnerId").toString());
    }

    private void applyTransferChange(BizCustomer customer, Long newOwnerId) {
        // 【体检 P1 2026-10-12】公海守卫(执行侧): 在途期间客户入海后, 转移执行
        // 直接改属主绕过"池内禁改属主"防线(编辑接口同款守卫见 CustomerService),
        // 且新负责人列表看不到 sea 客户、池行仍可被他人捞走属主被静默覆盖。
        if ("sea".equals(customer.getStatus())) {
            throw new BusinessException("客户已进入公海，该转移审批不再适用；请驳回此单（捞取回私海后再发起）");
        }
        // 【PR-09】接收人有效性:必须存在、启用、未删除
        SysUser newOwner = userMapper.selectById(newOwnerId);
        if (newOwner == null || newOwner.getStatus() == null || newOwner.getStatus() != 1
                || (newOwner.getDeleted() != null && newOwner.getDeleted() == 1)) {
            throw new BusinessException("接收人不存在或已停用,转移失败;请转交后重试");
        }
        // 【PR-09】集团边界:接收人须与当前会话同集团
        Long sessionGroup = com.aigicrm.common.scope.GroupScopeUtil.currentGroupOrNull();
        if (sessionGroup != null) {
            List<Long> groupMembers = com.aigicrm.common.scope.GroupScopeUtil
                    .userIdsInGroup(jdbc, sessionGroup);
            if (!groupMembers.contains(newOwnerId)) {
                throw new BusinessException("接收人不在当前集团");
            }
        }
        customer.setOwnerId(newOwnerId);
        customer.setTransferDate(LocalDate.now());
        // 部门同步:客户归属部门=新负责人部门(与创建/编辑 persistCustomerDeptId 同口径)。
        // 【修复 2026-10-08 需求对齐】接收人无部门时必须显式清空——updateById 的
        // NOT_NULL 策略不写 null 字段,仅条件 set 会残留旧负责人部门,ORG 锚点
        // (biz_customer.dept_id)据此错误关联;2026-08-12 A3 已在创建/编辑路径补齐
        // 同款问题,本处为转移分支补齐。
        customerMapper.update(null, new LambdaUpdateWrapper<BizCustomer>()
                .eq(BizCustomer::getId, customer.getId())
                .set(BizCustomer::getOwnerId, newOwnerId)
                .set(BizCustomer::getTransferDate, LocalDate.now())
                .set(BizCustomer::getDeptId, newOwner.getDeptId()));
        // 【生命线 2026-11-02 裁决D】转移事件(变更前后=新旧负责人名)
        String oldOwnerName = resolveRecordedOldOwnerName(customer);
        customerEventService.record(customer.getId(),
                com.aigicrm.module.customer.service.CustomerEventService.TYPE_TRANSFERRED,
                LocalDate.now(), "转移审批通过, 负责人变更",
                oldOwnerName, newOwner.getRealName(),
                SecurityUtils.getCurrentUserId());
    }

    /** 事件里的"变更前负责人名"（保持原实现取值时机：此时 customer.ownerId 已置为新负责人）。 */
    private String resolveRecordedOldOwnerName(BizCustomer customer) {
        SysUser oldOwner = customer.getOwnerId() != null
                ? userMapper.selectById(customer.getOwnerId()) : null;
        return oldOwner != null ? oldOwner.getRealName() : null;
    }

    /** 存储空间执行：从库锁行取当前值并"只升不降"复核（applyStorageQuota 内校验）。 */
    private void executeStorageAction(BizApproval approval) {
        // 【D1=A 2026-10-18】存储空间配额调整: 执行侧从库锁行取当前值并做"只升不降"复核,
        // 并发导致 newQuota<=current 时抛明确业务异常, approve 事务整体回滚(不得静默成功)。
        StorageQuotaRequest request = parseStorageQuotaRequest(approval.getExtraData());
        userService.applyStorageQuota(approval.getApplicantId(), request.quota(), approval.getId());
    }

    private int getConfigInt(String key, int defaultValue) {
        String val = configService.getValue(key);
        if (val != null) {
            try {
                return Integer.parseInt(val.trim());
            } catch (NumberFormatException ignored) {
                // 配置脏值回退默认值
            }
        }
        return defaultValue;
    }

    /** 【D1=A 2026-10-18】申请人在途 storage 单(供 apply-info 与提交侧共用同一口径)。 */
    public boolean hasPendingStorageApply(Long applicantId) {
        if (applicantId == null) return false;
        Long active = approvalMapper.selectCount(
                new LambdaQueryWrapper<BizApproval>()
                        .eq(BizApproval::getApplicantId, applicantId)
                        .eq(BizApproval::getApprovalType, LIT_STORAGE)
                        .in(BizApproval::getStatus, LIT_REVIEWING, LIT_PENDING));
        return active != null && active > 0;
    }

    // ===== 【D1=A 2026-10-18】存储空间申请: extraData 解析/规范化 =====

    /** 提交侧/执行侧共用的 storage extraData 视图(quota=新总配额 bytes, reason=申请理由) */
    private record StorageQuotaRequest(Long quota, String reason) {}

    /**
     * 解析 storage extraData 的 quota(整数 bytes, 必填且 >0)。缺失/小数/非数字均显式报错,
     * 不静默放行(提交侧拒绝; 执行侧随审批事务回滚)。oldQuota 仅展示用, 一律忽略客户端值。
     */
    private StorageQuotaRequest parseStorageQuotaRequest(String extraData) {
        if (extraData == null || extraData.isBlank()) {
            throw new BusinessException("存储空间申请缺少配额信息，请重新发起");
        }
        Map<String, Object> data;
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> parsed = new com.fasterxml.jackson.databind.ObjectMapper()
                    .readValue(extraData, Map.class);
            data = parsed;
        } catch (Exception e) {
            throw new BusinessException("存储空间申请信息格式错误，请重新发起");
        }
        Object rawQuota = data != null ? data.get("quota") : null;
        if (rawQuota == null) {
            throw new BusinessException("存储空间申请缺少配额信息，请重新发起");
        }
        Long quota;
        try {
            if (rawQuota instanceof Number number) {
                double asDouble = number.doubleValue();
                if (!Double.isFinite(asDouble) || asDouble != Math.floor(asDouble)
                        || asDouble > Long.MAX_VALUE) {
                    throw new NumberFormatException("not an integer");
                }
                quota = number.longValue();
            } else {
                quota = Long.parseLong(String.valueOf(rawQuota).trim());
            }
        } catch (Exception e) {
            throw new BusinessException("存储空间申请配额格式错误，须为整数(bytes)");
        }
        if (quota == null || quota <= 0) {
            throw new BusinessException("存储空间申请配额必须是正整数(bytes)");
        }
        Object rawReason = data.get("reason");
        return new StorageQuotaRequest(quota, rawReason == null ? null : String.valueOf(rawReason));
    }

    /** 规范化 storage extraData: 仅保留 {quota(new), oldQuota(库内当前值), reason(trim 后)} */
    private String buildStorageExtraData(Long newQuota, Long oldQuota, String reason) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("quota", newQuota);
        data.put("oldQuota", oldQuota);
        data.put("reason", reason);
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(data);
        } catch (Exception e) {
            throw new BusinessException("存储空间申请信息生成失败，请重试");
        }
    }

    // ===== 【延期B 2026-10-17】天数进审批单的三件辅助:提取/校验/合并 extraData =====

    /** 校验延期天数:1~3650 整数(3650=10年硬顶,防误输巨值把到期日推到不可预期纪元) */
    private int validateExtendDays(Integer raw) {
        int d = raw;
        if (d < 1 || d > 3650) {
            throw new BusinessException("延期天数须在 1~3650 天之间");
        }
        return d;
    }

    /** 从 extraData JSON 提取 extendDays;无 extraData/无键/脏格式返回 null(调用方回退默认) */
    private Integer extractExtendDaysOrNull(String extraData) {
        if (extraData == null || extraData.isBlank()) return null;
        try {
            Map<String, Object> data = new com.fasterxml.jackson.databind.ObjectMapper()
                    .readValue(extraData, Map.class);
            Object v = data.get(LIT_EXTENDDAYS);
            if (v == null) return null;
            return validateExtendDays(v instanceof Number n ? n.intValue()
                    : Integer.parseInt(String.valueOf(v).trim()));
        } catch (BusinessException be) {
            throw be;
        } catch (Exception e) {
            // extraData 非 JSON 或格式脏:按未携带处理(提交侧快照默认值),与转移解析的显式报错口径不同——
            // 延期 extraData 申请人不直接构造,脏值来源只有历史数据,不阻断主流程
            return null;
        }
    }

    /** 执行侧取延期天数:审批单 extraData.extendDays 优先,存量单无此键回退 sys_config(兜底 365=2026-11-02 裁决A 终值) */
    private int resolveExtendDays(BizApproval approval) {
        Integer fromApproval = extractExtendDaysOrNull(approval.getExtraData());
        return fromApproval != null ? fromApproval : getConfigInt("customer.extend.days", 365);
    }

    /** 合并字段进 extraData JSON(保留其他键,如转移的 newOwnerId);输入脏 JSON 时以新对象重建 */
    private String mergeExtraDataField(String extraData, String key, Object value) {
        try {
            Map<String, Object> data = (extraData == null || extraData.isBlank())
                    ? new java.util.HashMap<>()
                    : new com.fasterxml.jackson.databind.ObjectMapper().readValue(extraData, Map.class);
            data.put(key, value);
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(data);
        } catch (Exception e) {
            Map<String, Object> fresh = new java.util.HashMap<>();
            fresh.put(key, value);
            try {
                return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(fresh);
            } catch (Exception impossible) {
                return "{\"" + key + "\":" + value + "}";
            }
        }
    }

    /**
     * 解析转移审批 extraData 中的 newOwnerId(缺失/脏值显式报错,不静默放行到审批执行侧才失败)。
     * 与 applyApprovalAction transfer 分支的解析口径一致,仅位置前移。
     */
    private Long parseTransferNewOwner(String extraData) {
        if (extraData == null || extraData.isBlank()) {
            throw new BusinessException("转移申请缺少接收人信息,请重新发起");
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> data = new com.fasterxml.jackson.databind.ObjectMapper()
                    .readValue(extraData, Map.class);
            Object v = data.get("newOwnerId");
            if (v == null || v.toString().isBlank()) {
                throw new BusinessException("转移申请缺少接收人信息,请重新发起");
            }
            return Long.valueOf(v.toString());
        } catch (BusinessException be) {
            throw be;
        } catch (Exception e) {
            throw new BusinessException("转移申请接收人信息格式错误,请重新发起");
        }
    }

    /**
     * 沿部门树向上查找直属领导：本部门leader → 父部门leader → ...
     */
    private Long findDirectLeader(Long deptId) {
        if (deptId == null) return null;
        int maxDepth = 5; // 防无限循环
        Long currentDeptId = deptId;
        while (currentDeptId != null && currentDeptId > 0 && maxDepth-- > 0) {
            SysDept dept = deptMapper.selectById(currentDeptId);
            if (dept == null) break;
            if (dept.getLeaderId() != null) {
                return dept.getLeaderId();
            }
            currentDeptId = dept.getParentId();
        }
        return null;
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
