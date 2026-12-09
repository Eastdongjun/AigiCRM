package com.aigicrm.module.approval.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.approval.entity.BizApproval;
import com.aigicrm.module.approval.mapper.BizApprovalConfigMapper;
import com.aigicrm.module.approval.mapper.BizApprovalFlowMapper;
import com.aigicrm.module.approval.mapper.BizApprovalMapper;
import com.aigicrm.module.approval.mapper.BizApprovalNodeMapper;
import com.aigicrm.module.customer.mapper.BizCustomerMapper;
import com.aigicrm.module.sea.mapper.BizSeaPoolMapper;
import com.aigicrm.module.sea.service.SeaConfigService;
import com.aigicrm.module.sea.service.SeaService;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.module.system.mapper.SysUserRoleMapper;
import com.aigicrm.module.system.service.SysUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * 审批域的门面。对外的公开方法签名和事务边界({@code @Transactional})从 2026-12-09 拆分起没有变;
 * 实现按流程放在同包的协作类里, 由这里按需创建(它们不是 Spring Bean):
 * {@link ApprovalQuery} 审批的查询与统计: 列表页签与数据范围、关键字过滤、详情可见性、名称回填、统计口径、在途存储申请判定。
 * {@link ApprovalExtraData} 审批单 extraData(JSON)的解析、校验与合并, 以及延期天数的配置兜底。
 * {@link ApprovalActionExecutor} 审批通过后的业务回写: 公海捞取完成、保护期延期、客户转移、存储空间配额。
 * {@link ApprovalStateMachine} 审批的流转: 通过、驳回、管理员转交, 以及阶段感知的节点推进与整单收尾。
 * {@link ApprovalSubmitFlow} 审批的提交: 类型白名单、各类型的提交侧校验、取号与落单、审批节点实例化。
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

    public IPage<BizApproval> page(int current, int size, String tab, String type, String keyword, Long userId, Long deptId) {
        return query().page(current, size, tab, type, keyword, userId, deptId);
    }

    public Map<String, Object> detail(Long approvalId, Long userId) {
        return query().detail(approvalId, userId);
    }

    @Transactional
    public void submit(String type, Long customerId, String actionAfterApprove, String extraData) {
        submitFlow().submit(type, customerId, actionAfterApprove, extraData);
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

    private ApprovalSubmitFlow submitFlow() {
        return new ApprovalSubmitFlow(approvalConfigMapper, approvalMapper, approvalNodeMapper, approvalFlowMapper, customerMapper, userMapper, userRoleMapper, deptMapper, seaPoolMapper, seaConfigService, customerAccessService, userService, approvalConfigService, jdbc, extraJson(), query());
    }
}
