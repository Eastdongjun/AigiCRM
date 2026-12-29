package com.aigicrm.common.engine;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.aigicrm.common.BusinessException;
import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.customer.entity.BizCustomerShare;
import com.aigicrm.module.customer.mapper.BizCustomerMapper;
import com.aigicrm.module.customer.mapper.BizCustomerShareMapper;
import com.aigicrm.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 客户统一访问控制服务
 *
 * 解决审计报告的"ID 越权"问题：
 *   - 列表过滤了，但 getById / 子资源没做归属校验
 *   - 所有涉及 customerId 的操作必须先过本服务
 *
 * 权限判断优先级：
 *   1. 管理员 → 全通过
 *   2. 负责人 (ownerId) → 通过
 *   3. 共享关系 → 可读通过
 *   4. 数据范围 → 按 DataScopeType 判断
 *   5. 否则 → 拒绝
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CustomerAccessService {

    private final BizCustomerMapper customerMapper;
    private final BizCustomerShareMapper shareMapper;
    private final OrgScopeResolver scopeResolver;
    private final com.aigicrm.module.sea.mapper.BizSeaPoolMapper seaPoolMapper;
    private final com.aigicrm.module.sea.service.SeaConfigService seaConfigService;
    private final com.aigicrm.module.system.service.RolePermScopeService rolePermScopeService;

    // ==================== 判断方法 ====================

    /** 是否有权限查看该客户 */
    public boolean canView(Long customerId) {
        BizCustomer customer = customerMapper.selectById(customerId);
        if (customer == null) return false;

        Long userId = SecurityUtils.getCurrentUserId();

        // 1. 是负责人
        if (userId.equals(customer.getOwnerId())) return true;

        // 2. 被共享(共享制专属授权模型, 不并入统一层)
        if (isSharedWith(customerId, userId)) return true;

        // 3. 【批② 统一数据访问层】数据范围判定(OWNER/ORG 双锚点, 与列表同一链路)
        if (canAccessCustomer(SecurityUtils.getCurrentUser(), "view", customer)) return true;

        // 【2026-08-10 池级权限】客户在公海池内(status!=claimed)时, 池"可见"即可读详情——
        // 与列表可见范围一致(列表按 PERM_VIEW 过滤且客户名可点); 编辑/捞取/删除者自然可读。
        com.aigicrm.module.sea.entity.BizSeaPool pool = findActivePool(customerId);
        if (pool != null && pool.getPoolId() != null) {
            var user = SecurityUtils.getCurrentUser();
            return seaConfigService.hasPoolPerm(pool.getPoolId(), com.aigicrm.module.sea.service.SeaConfigService.PERM_VIEW, user)
                    || seaConfigService.hasPoolPerm(pool.getPoolId(), com.aigicrm.module.sea.service.SeaConfigService.PERM_EDIT, user)
                    || seaConfigService.hasPoolPerm(pool.getPoolId(), com.aigicrm.module.sea.service.SeaConfigService.PERM_CLAIM, user)
                    || seaConfigService.hasPoolPerm(pool.getPoolId(), com.aigicrm.module.sea.service.SeaConfigService.PERM_DELETE, user);
        }

        return false;
    }

    /** 是否有权限编辑该客户 */
    public boolean canEdit(Long customerId) {
        BizCustomer customer = customerMapper.selectById(customerId);
        if (customer == null) return false;

        // 【2026-08-10 池级权限】客户在公海池内(status!=claimed)时, 编辑按池的编辑权限判定;
        // 【2026-08-14 功能码收紧】池内编辑 = customer:edit 功能码 AND 池 PERM_EDIT 对象权限
        // (此前仅判池权限, 缺 customer:edit 的用户也可编辑池内客户, 已与生产角色绑定对齐: 4 角色均有该码, 零影响)
        com.aigicrm.module.sea.entity.BizSeaPool pool = findActivePool(customerId);
        if (pool != null && pool.getPoolId() != null) {
            if (!SecurityUtils.hasAuthority("customer:edit")) return false;
            return seaConfigService.hasPoolPerm(pool.getPoolId(), com.aigicrm.module.sea.service.SeaConfigService.PERM_EDIT,
                    SecurityUtils.getCurrentUser());
        }
        // 非池客户: 需具备 customer:edit 能力 且 目标在"编辑范围"内(统一层判定, 与列表同源)
        if (!SecurityUtils.hasAuthority("customer:edit")) return false;
        return canAccessCustomer(SecurityUtils.getCurrentUser(), "edit", customer);
    }

    /** 客户是否在公海池内(存在未捞取的池记录) */
    public boolean isInSeaPool(Long customerId) {
        return findActivePool(customerId) != null;
    }

    /** 查找客户当前未捞取的公海池记录(按入池时间倒序取最近一条) */
    private com.aigicrm.module.sea.entity.BizSeaPool findActivePool(Long customerId) {
        return seaPoolMapper.selectOne(
                new LambdaQueryWrapper<com.aigicrm.module.sea.entity.BizSeaPool>()
                        .eq(com.aigicrm.module.sea.entity.BizSeaPool::getCustomerId, customerId)
                        .ne(com.aigicrm.module.sea.entity.BizSeaPool::getStatus, "claimed")
                        .orderByDesc(com.aigicrm.module.sea.entity.BizSeaPool::getEnterDate)
                        .last("LIMIT 1"));
    }

    /** 是否有权限删除该客户 */
    public boolean canDelete(Long customerId) {
        BizCustomer customer = customerMapper.selectById(customerId);
        if (customer == null) return false;

        // 【2026-08-10 池级权限】客户在公海池内时, 删除按池的删除权限判定(与 SeaController.deletePool/PERM_DELETE 一致);
        // 否则回退统一层判定——防止原负责人(释放未清 ownerId)经客户模块 DELETE 绕过公海删除治理
        com.aigicrm.module.sea.entity.BizSeaPool pool = findActivePool(customerId);
        if (pool != null && pool.getPoolId() != null) {
            return seaConfigService.hasPoolPerm(pool.getPoolId(), com.aigicrm.module.sea.service.SeaConfigService.PERM_DELETE,
                    SecurityUtils.getCurrentUser());
        }
        // 非池客户: 目标在"删除范围"内(统一层判定)
        return canAccessCustomer(SecurityUtils.getCurrentUser(), "delete", customer);
    }

    /** 【批② 统一数据访问层】单条客户访问判定: 与列表 applyDataScope 共用 OrgScopeResolver 同一链路 */
    private boolean canAccessCustomer(com.aigicrm.security.SecurityUser user, String action, BizCustomer customer) {
        if (user == null) return false;
        com.aigicrm.common.scope.ScopeRequest.AnchorType legacyAnchor =
                rolePermScopeService.anchorOf(user, LIT_CUSTOMER, action);
        com.aigicrm.common.scope.ScopeRequest.AnchorType anchor =
                scopeResolver.effectiveAnchor(user, LIT_CUSTOMER, action, legacyAnchor);
        com.aigicrm.common.scope.ScopeRequest req = com.aigicrm.common.scope.ScopeRequest.builder()
                .user(user)
                .module(LIT_CUSTOMER)
                .action(action)
                .anchor(anchor != null ? anchor : legacyAnchor)
                .targetOwnerId(customer.getOwnerId())
                .targetDeptId(customer.getDeptId())
                .build();
        return scopeResolver.canAccess(req);
    }

    /** 是否有权限导出该客户（敏感字段如营收等） */
    public boolean canExport(Long customerId) {
        BizCustomer customer = customerMapper.selectById(customerId);
        if (customer == null) return false;

        Long userId = SecurityUtils.getCurrentUserId();

        if (userId.equals(customer.getOwnerId())) return true;
        if (isSharedWith(customerId, userId)) return true;

        return false;
    }

    // ==================== 断言方法（抛出异常） ====================

    public void assertCanView(Long customerId) {
        if (!canView(customerId)) {
            log.warn("用户 {} 尝试越权查看客户 {}", SecurityUtils.getCurrentUserId(), customerId);
            throw new BusinessException(403, "无权查看该客户");
        }
    }

    public void assertCanEdit(Long customerId) {
        if (!canEdit(customerId)) {
            log.warn("用户 {} 尝试越权编辑客户 {}", SecurityUtils.getCurrentUserId(), customerId);
            throw new BusinessException(403, "无权编辑该客户");
        }
    }

    public void assertCanDelete(Long customerId) {
        if (!canDelete(customerId)) {
            log.warn("用户 {} 尝试越权删除客户 {}", SecurityUtils.getCurrentUserId(), customerId);
            throw new BusinessException(403, "无权删除该客户");
        }
    }

    private static final String LIT_CUSTOMER = "customer";
    private static final String LIT_FINANCE_EDIT = "customer:finance:edit";
    private static final String LIT_REGISTER_DATE = "注册日";
    private static final String LIT_INVOICE_DATE = "最近开票日";

    /**
     * 财务记录(发票/回款)写路径的对象校验。
     * 【PERM-CODE-TIER-DELTA-20261215 用户裁决 2026-12-15】finance:manage(持码可对任意客户录财务、不看范围)退役:
     * 录财务一律走「开票回款编辑」(customer:finance:edit) + 它自己的数据范围, 或 (customer:edit ∧ 编辑范围)。
     * 【审查 backend-4 2026-10-18】权限码放行前必须先过客户存在/未删/同集团校验——
     * 否则可对任意 id（含已删/他集团）落发票回款，并把孤儿数据写进台账。
     * 【2026-11-03 用户裁决拆码】独立通道 customer:finance:edit(开票回款编辑):
     * 带自己的数据范围(role_perm_scope customer×finance_edit, 未配置默认 OWNER/self),
     * 行政场景正解=勾该码+范围大区, 不再借道 customer:edit 获得整卡编辑权。
     * 历史注释: 2026-10-18 决策6 曾让持 finance:manage 的财务专责不看范围全通, 2026-12-15 起不再有这一支。
     */
    public void assertCanManageFinance(Long customerId) {
        assertFinanceCustomerWritable(customerId);
        if (SecurityUtils.hasAuthority(LIT_FINANCE_EDIT) && canFinanceEdit(customerId)) {
            return;
        }
        assertCanEdit(customerId);
    }

    /**
     * 【PERM-CODE-TIER-DELTA-20261215】注册日的范围校验: customer:date:edit 有独立档位槽 (customer, date_edit)。
     * 功能码由 FieldPermissionService 判, 这里只判「这个客户在不在这个码的档位里」。
     * 池内客户沿用池的编辑权限(与 canEdit 同口径); 非池客户按档位槽判定(锚点取这一行配置的锚, 未配置默认按人)。
     * 调用前提: update 已先过 assertCanEdit(保存整张客户表单仍要「客户编辑」)。
     */
    public void assertCanEditRegisterDate(BizCustomer customer) {
        assertDateFieldInRange(customer,
                () -> canAccessCustomer(SecurityUtils.getCurrentUser(), "date_edit", customer), LIT_REGISTER_DATE);
    }

    /** 【PERM-CODE-TIER-DELTA-20261215】最近开票日的范围校验: 档位槽 (customer, invoice_date_edit), 口径同注册日 */
    public void assertCanEditInvoiceDate(BizCustomer customer) {
        assertDateFieldInRange(customer,
                () -> canAccessCustomer(SecurityUtils.getCurrentUser(), "invoice_date_edit", customer), LIT_INVOICE_DATE);
    }

    /** 池内客户先按池的编辑权限判(不去问档位——池内客户的归属本来就不按档位走), 非池客户才按档位槽判 */
    private void assertDateFieldInRange(BizCustomer customer, java.util.function.BooleanSupplier inTier, String fieldLabel) {
        if (poolEditAllowed(customer.getId()) || inTier.getAsBoolean()) {
            return;
        }
        log.warn("用户 {} 尝试修改客户 {} 的{}: 该客户不在这个码的数据范围内",
                SecurityUtils.getCurrentUserId(), customer.getId(), fieldLabel);
        throw new BusinessException(403, "DATA_SCOPE_DENIED",
                "该客户不在你的「" + fieldLabel + "·修改」数据范围内，不能修改" + fieldLabel);
    }

    /** 客户在公海池内且操作人有这个池的编辑权限(与 canEdit 的池分支同口径) */
    private boolean poolEditAllowed(Long customerId) {
        com.aigicrm.module.sea.entity.BizSeaPool pool = findActivePool(customerId);
        return pool != null && pool.getPoolId() != null
                && seaConfigService.hasPoolPerm(pool.getPoolId(), com.aigicrm.module.sea.service.SeaConfigService.PERM_EDIT,
                        SecurityUtils.getCurrentUser());
    }

    /**
     * 【PERM-CODE-TIER-DELTA-20261215】客户导入: 模板里指定的负责人必须在导入人「客户导入」档位
     * (customer, import) 内——以前只看码, 有码就能把客户导给全公司任何一个人。
     * 档位按人解析(没单独配过的按默认范围行 = 仅本人), null = 不限。
     * 留空负责人(归导入人本人)不走这里。
     */
    public void assertImportOwnerInRange(Long ownerId) {
        List<Long> visible = scopeResolver.resolveModuleUsers(SecurityUtils.getCurrentUser(), LIT_CUSTOMER, "import");
        if (visible == null || (ownerId != null && visible.contains(ownerId))) {
            return;
        }
        throw new BusinessException(403, "DATA_SCOPE_DENIED", "负责人不在你的「客户导入」范围内，不能把客户导给这个人");
    }

    /**
     * 【2026-11-03 拆码】customer:finance:edit 的对象级判定(与 canEdit 同构, 仅码与范围 action 不同):
     * 池内客户=功能码 ∧ 池 PERM_EDIT; 非池客户=统一层 finance_edit 范围判定(锚点未配置默认按人)。
     */
    private boolean canFinanceEdit(Long customerId) {
        BizCustomer customer = customerMapper.selectById(customerId);
        if (customer == null) return false;
        com.aigicrm.module.sea.entity.BizSeaPool pool = findActivePool(customerId);
        if (pool != null && pool.getPoolId() != null) {
            return seaConfigService.hasPoolPerm(pool.getPoolId(), com.aigicrm.module.sea.service.SeaConfigService.PERM_EDIT,
                    SecurityUtils.getCurrentUser());
        }
        return canAccessCustomer(SecurityUtils.getCurrentUser(), "finance_edit", customer);
    }

    /**
     * 【审查 backend-4 2026-10-18】财务写路径的客户对象校验（存在、未逻辑删除、集团边界）。
     * 非 admin 用 GroupScopeUtil.canAccessGroup 校验客户 tenant_id（显式绕过租户拦截器取真实值，
     * 否则跨集团客户会被拦截器改写成"不存在"，无法给出明确 403）。admin 可跨集团。
     * 供 assertCanManageFinance 与 CustomerService.addInvoice/addPayment 共用。
     */
    public void assertFinanceCustomerWritable(Long customerId) {
        if (customerId == null) {
            throw new BusinessException("客户不存在或已删除，无法录入财务记录");
        }
        Long tenantId = customerMapper.selectTenantIdById(customerId);
        if (tenantId != null && !com.aigicrm.common.scope.GroupScopeUtil.canAccessGroup(tenantId)) {
            throw new BusinessException(403, "无权操作其他集团的客户财务记录");
        }
        if (customerMapper.selectById(customerId) == null) {
            throw new BusinessException("客户不存在或已删除，无法录入财务记录");
        }
    }

    // ==================== 批量方法 ====================

    /** 获取当前用户可查看的客户 ID 集合 */
    public Set<Long> getAccessibleCustomerIds() {
        Long userId = SecurityUtils.getCurrentUserId();
        Set<Long> ids = new HashSet<>();

        // 自己负责的客户
        List<BizCustomer> owned = customerMapper.selectList(
                new LambdaQueryWrapper<BizCustomer>().eq(BizCustomer::getOwnerId, userId));
        owned.forEach(c -> ids.add(c.getId()));

        // 被共享的客户
        List<BizCustomerShare> shares = shareMapper.selectList(
                new LambdaQueryWrapper<BizCustomerShare>().eq(BizCustomerShare::getSharedToUserId, userId));
        shares.forEach(s -> ids.add(s.getCustomerId()));

        // 数据范围内的客户（统一走 OrgScopeResolver，含系统级开关并集；null=all 不过滤）
        // 【2026-08-07】由"仅 ORG/ORG_AND_CHILDREN"扩展为全范围，team/office/region/self+开关 一并生效
        java.util.Optional<List<Long>> visibleOpt = scopeResolver.resolve(SecurityUtils.getCurrentUser());
        if (visibleOpt.isPresent() && !visibleOpt.get().isEmpty()) {
            List<BizCustomer> scopedCustomers = customerMapper.selectList(
                    new LambdaQueryWrapper<BizCustomer>().in(BizCustomer::getOwnerId, visibleOpt.get()));
            scopedCustomers.forEach(c -> ids.add(c.getId()));
        }

        return ids;
    }

    // ==================== 辅助方法 ====================

    /** 检查客户是否被共享给指定用户 */
    private boolean isSharedWith(Long customerId, Long userId) {
        return shareMapper.selectCount(new LambdaQueryWrapper<BizCustomerShare>()
                .eq(BizCustomerShare::getCustomerId, customerId)
                .eq(BizCustomerShare::getSharedToUserId, userId)) > 0;
    }

    /** 【批② 2026-08-10】废弃方法已删除: isInGroupScope(基于从未回填的 group_id, 由租户插件物理隔离取代)、
     *  isInOrgDataScope/isOwnerInScope(由统一层 canAccess 取代, 与列表同源)、
     *  getOwnerDeptId/getDeptUserIds(未被统一层使用, 语义由 OrgScopeResolver.resolveDeptScope 覆盖) */
}
