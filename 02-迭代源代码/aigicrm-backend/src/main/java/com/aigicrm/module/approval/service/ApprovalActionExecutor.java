package com.aigicrm.module.approval.service;

import com.aigicrm.module.approval.service.ApprovalExtraData.StorageQuotaRequest;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.aigicrm.common.BusinessException;
import com.aigicrm.module.approval.entity.BizApproval;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.customer.mapper.BizCustomerMapper;
import com.aigicrm.module.sea.service.SeaService;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.module.system.service.SysUserService;
import com.aigicrm.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import static com.aigicrm.module.approval.service.ApprovalService.LIT_CLAIM;
import static com.aigicrm.module.approval.service.ApprovalService.LIT_EXTEND;
import static com.aigicrm.module.approval.service.ApprovalService.LIT_STORAGE;
import static com.aigicrm.module.approval.service.ApprovalService.LIT_TRANSFER;

/**
 * 审批通过后的业务回写: 公海捞取完成、保护期延期、客户转移、存储空间配额。
 *
 * <p>【2026-12-09 拆分】从 {@link ApprovalService} 原样搬来: 方法体逐字不变, 日志名、异常文案都不变。
 * 不是 Spring Bean, 由门面按需创建; 事务边界留在门面的入口方法上, 这里的代码都在那个事务里跑。</p>
 */
@RequiredArgsConstructor
final class ApprovalActionExecutor {

    private final BizCustomerMapper customerMapper;
    private final SysUserMapper userMapper;
    private final SeaService seaService;
    private final com.aigicrm.module.customer.service.CustomerService customerService;
    private final com.aigicrm.module.customer.service.CustomerEventService customerEventService;
    private final SysUserService userService;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    /** 拆分时引入的协作对象(同样由门面创建) */
    private final ApprovalExtraData extraJson;

    void executeApprovalAction(BizApproval approval) {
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
        int extendDays = extraJson.resolveExtendDays(approval);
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
        StorageQuotaRequest request = extraJson.parseStorageQuotaRequest(approval.getExtraData());
        userService.applyStorageQuota(approval.getApplicantId(), request.quota(), approval.getId());
    }
}
