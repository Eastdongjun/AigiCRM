package com.aigicrm.module.approval.service;

import com.aigicrm.module.approval.service.ApprovalExtraData.StorageQuotaRequest;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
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

import java.time.LocalDateTime;
import java.time.Year;
import java.util.List;
import java.util.Map;

/**
 * 审批域的门面。对外的公开方法签名和事务边界({@code @Transactional})从 2026-12-09 拆分起没有变;
 * 实现按流程放在同包的协作类里, 由这里按需创建(它们不是 Spring Bean):
 * {@link ApprovalQuery} 审批的查询与统计: 列表页签与数据范围、关键字过滤、详情可见性、名称回填、统计口径、在途存储申请判定。
 * {@link ApprovalExtraData} 审批单 extraData(JSON)的解析、校验与合并, 以及延期天数的配置兜底。
 * {@link ApprovalActionExecutor} 审批通过后的业务回写: 公海捞取完成、保护期延期、客户转移、存储空间配额。
 * {@link ApprovalStateMachine} 审批的流转: 通过、驳回、管理员转交, 以及阶段感知的节点推进与整单收尾。
 */
@Service
@RequiredArgsConstructor
public class ApprovalService {
    // P0-5 batch A: duplicated string literals (Sonar java:S1192)
    static final String LIT_PENDING = "pending";
    static final String LIT_STORAGE = "storage";
    static final String LIT_EXTEND = "extend";
    static final String LIT_CLAIM = "claim";
    static final String LIT_TRANSFER = "transfer";
    static final String LIT_REVIEWING = "reviewing";
    static final String LIT_EXTENDDAYS = "extendDays";
    static final String LIT_APPROVED = "approved";
    static final String LIT_REJECTED = "rejected";
    static final String LIT_APPROVAL = "approval";
    static final String LIT_WAITING = "waiting";
    static final String LIT_X = "资源不存在或无权访问";
    static final String LIT_PENDING_APPROVAL = "pending_approval";
    static final String LIT_AVAILABLE = "available";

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
        return query().page(current, size, tab, type, keyword, userId, deptId);
    }

    public Map<String, Object> detail(Long approvalId, Long userId) {
        return query().detail(approvalId, userId);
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
        stateMachine().transferNode(approvalId, nodeId, newApproverId);
    }

    /**
     * 【延期B 2026-10-17 用户裁决】审批人可改延期天数:
     * extendDaysOverride 非 null 时仅限 extend 单,校验 1~3650 后合并进 extraData.extendDays
     * (执行侧单源读取)。串行/会签多节点下以最后一次带调整的审批为准;节点流转注释追加天数留痕。
     */
    @Transactional
    public void approve(Long approvalId, String comment, Integer extendDaysOverride) {
        stateMachine().approve(approvalId, comment, extendDaysOverride);
    }

    @Transactional
    public void reject(Long approvalId, String comment) {
        stateMachine().reject(approvalId, comment);
    }

    public Map<String, Long> statistics(Long userId) {
        return query().statistics(userId);
    }

    /** 【D1=A 2026-10-18】申请人在途 storage 单(供 apply-info 与提交侧共用同一口径)。 */
    public boolean hasPendingStorageApply(Long applicantId) {
        return query().hasPendingStorageApply(applicantId);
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

    // ===== 【2026-12-09 拆分·过渡】还没搬走的代码要用的转发; 调用方搬走后随之删除 =====

    private int getConfigInt(String key, int defaultValue) {
        return extraJson().getConfigInt(key, defaultValue);
    }

    private StorageQuotaRequest parseStorageQuotaRequest(String extraData) {
        return extraJson().parseStorageQuotaRequest(extraData);
    }

    private String buildStorageExtraData(Long newQuota, Long oldQuota, String reason) {
        return extraJson().buildStorageExtraData(newQuota, oldQuota, reason);
    }

    private Integer extractExtendDaysOrNull(String extraData) {
        return extraJson().extractExtendDaysOrNull(extraData);
    }

    private String mergeExtraDataField(String extraData, String key, Object value) {
        return extraJson().mergeExtraDataField(extraData, key, value);
    }

    private Long parseTransferNewOwner(String extraData) {
        return extraJson().parseTransferNewOwner(extraData);
    }

    // ===== 【2026-12-09 拆分】按需创建协作对象(它们不是 Spring Bean; 事务边界在上面各入口方法的 @Transactional 上) =====

    private ApprovalQuery query() {
        return new ApprovalQuery(approvalMapper, approvalNodeMapper, customerMapper, userMapper, deptMapper, scopeResolver);
    }

    private ApprovalExtraData extraJson() {
        return new ApprovalExtraData(configService);
    }

    private ApprovalActionExecutor executor() {
        return new ApprovalActionExecutor(customerMapper, userMapper, seaService, customerService, customerEventService, userService, jdbc, extraJson());
    }

    private ApprovalStateMachine stateMachine() {
        return new ApprovalStateMachine(approvalMapper, approvalNodeMapper, approvalConfigMapper, userMapper, seaPoolMapper, seaService, securityAudit, extraJson(), executor());
    }
}
