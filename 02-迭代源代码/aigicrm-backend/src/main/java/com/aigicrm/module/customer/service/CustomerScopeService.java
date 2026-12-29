package com.aigicrm.module.customer.service;

import com.aigicrm.common.engine.PermissionRuleEngine;
import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.system.entity.SysDept;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.service.RolePermScopeService;
import com.aigicrm.security.SecurityUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 客户数据范围。
 *
 * <p>S5.3 从 {@link CustomerService} 抽出。数据范围以 OrgScopeResolver +
 * CustomerAccessService 的口径为单一来源；本类只负责把范围拼成 LambdaQueryWrapper 条件。</p>
 *
 * <p>【PERM-SCOPE-DELTA-20261206 R4】"客户默认共享规则"（customer.auto_share）已下线：此前客户列表会在任何档位上
 * 并入直接下级 / 指定角色的客户（含"仅本人"），且只作用于列表、不作用于详情判定。现在列表、页签计数与详情 / 编辑 / 删除
 * 走同一条解析链——能看到哪些客户只由权限中心的档位决定。</p>
 */
@Service
@RequiredArgsConstructor
public class CustomerScopeService {

    private static final String LIT_CUSTOMER = "customer";

    private final RolePermScopeService rolePermScopeService;
    private final OrgScopeResolver scopeResolver;
    private final SysDeptMapper deptMapper;
    private final CustomerVisibilityService customerVisibilityService;

    // ====== 数据范围核心方法（升级版：支持组织层级） ======

    void applyDataScope(LambdaQueryWrapper<BizCustomer> wrapper) {
        applyDataScopeFor(wrapper, SecurityUtils.getCurrentUser());
    }

    /** 【D2 修复】数据范围按指定用户解析，预览计数与列表共用本方法。 */
    void applyDataScopeFor(LambdaQueryWrapper<BizCustomer> wrapper, com.aigicrm.security.SecurityUser scopeUser) {
        // 【批② 2026-08-10 统一数据访问层】列表/统计/导出统一走 OrgScopeResolver.resolveScope(ScopeRequest),
        // 与详情/编辑/删除判定(CustomerAccessService.canAccess)共用同一链路, 根治 P1-05 口径分裂。
        // 旧的分支式数据范围实现已整体删除，
        // 全部由统一层的 OWNER/ORG 双锚点解析取代；未配置 role_perm_scope 时回退默认语义。
        if (scopeUser == null) {
            wrapper.eq(BizCustomer::getOwnerId, -1L);
            return;
        }
        com.aigicrm.common.scope.ScopeRequest.AnchorType legacyAnchor =
                rolePermScopeService.anchorOf(scopeUser, LIT_CUSTOMER, "view");
        com.aigicrm.common.scope.ScopeRequest.AnchorType anchor =
                scopeResolver.effectiveAnchor(scopeUser, LIT_CUSTOMER, "view", legacyAnchor);
        com.aigicrm.common.scope.ScopeRequest req = com.aigicrm.common.scope.ScopeRequest.builder()
                .user(scopeUser)
                .module(LIT_CUSTOMER)
                .action("view")
                .anchor(anchor != null ? anchor : legacyAnchor)
                .build();
        com.aigicrm.common.scope.ScopeDecision d = scopeResolver.resolveScope(req);
        if (d == null) {
            wrapper.eq(BizCustomer::getOwnerId, -1L); // 解析不出范围: 不可见(沿用原列表路径的 fail-closed)
            return;
        }
        if (d.isAll()) {
            // all: 本集团不过滤
        } else if (req.getAnchor() == com.aigicrm.common.scope.ScopeRequest.AnchorType.ORG) {
            java.util.List<Long> deptIds = d.getVisibleDeptIds();
            if (deptIds != null && !deptIds.isEmpty()) wrapper.in(BizCustomer::getDeptId, deptIds);
            else if (deptIds != null) wrapper.eq(BizCustomer::getDeptId, -1L); // 空集合: 不可见
        } else {
            java.util.List<Long> userIds = d.getVisibleUserIds();
            if (userIds != null && !userIds.isEmpty()) wrapper.in(BizCustomer::getOwnerId, userIds);
            else if (userIds != null) wrapper.eq(BizCustomer::getOwnerId, -1L); // 空集合: 不可见
        }

        // 规则引擎：追加运行时 WHERE 条件（与统一层 AND 合并，追加条件层）
        applyRuleEngineFilter(wrapper, scopeUser);
    }

    /** 注入权限规则引擎的 WHERE 条件（仅注入 target_entity='customer' 的规则） */
    private void applyRuleEngineFilter(LambdaQueryWrapper<BizCustomer> wrapper, com.aigicrm.security.SecurityUser user) {
        if (user == null || user.getPermissionRules() == null || user.getPermissionRules().isEmpty()) return;
        // 按 target_entity 过滤，只取 customer 的 column_filter/org_filter/time_range 规则
        String ruleWhere = PermissionRuleEngine.evaluateForEntity(user.getPermissionRules(), user, LIT_CUSTOMER);
        if (ruleWhere != null && !ruleWhere.isEmpty()) {
            wrapper.apply(ruleWhere);
        }
    }

    /**
     * 解析当前用户按数据范围可见的用户 ID 集合；返回 null 表示全部可见（all 范围）
     * 【用途】统计/报表等跨实体查询复用与 applyDataScope 同一口径（self/dept/dept_and_children/org/custom）
     * 【修复 FEAT-20260804-DICT-DEPT-READ】经营分析/日报周报此前全量查询，销售员可见全公司数据
     * 【WP1.5 2026-11-13】口径切换: (statistics, view) 数据范围退役(锁定决策#7), 统一走
     * CustomerVisibilityService 的 (customer, view) 单一源——可见负责人=客户可见负责人。
     */
    public List<Long> getCurrentScopeUserIds() {
        return customerVisibilityService.visibleOwnerIds();
    }

    /**
     * 递归获取所有下级部门ID
     */
    List<Long> getDescendantDeptIds(Long parentId) {
        List<SysDept> allDepts = deptMapper.selectList(
                new LambdaQueryWrapper<SysDept>().eq(SysDept::getStatus, 1));
        List<Long> result = new ArrayList<>();
        collectChildren(allDepts, parentId, result);
        return result;
    }

    private void collectChildren(List<SysDept> all, Long parentId, List<Long> result) {
        for (SysDept dept : all) {
            if (Objects.equals(dept.getParentId(), parentId)) {
                result.add(dept.getId());
                collectChildren(all, dept.getId(), result);
            }
        }
    }

}
