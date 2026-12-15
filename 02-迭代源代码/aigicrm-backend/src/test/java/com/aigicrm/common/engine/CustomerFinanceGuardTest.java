package com.aigicrm.common.engine;

import com.aigicrm.common.BusinessException;
import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.customer.mapper.BizCustomerMapper;
import com.aigicrm.module.customer.mapper.BizCustomerShareMapper;
import com.aigicrm.module.sea.mapper.BizSeaPoolMapper;
import com.aigicrm.module.sea.service.SeaConfigService;
import com.aigicrm.module.system.service.RolePermScopeService;
import com.aigicrm.security.SecurityUtils;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 【审查 backend-4 2026-10-18】财务写路径的客户对象校验：
 * 客户必须存在、未删除、且非 admin 不得跨集团。
 * 【PERM-CODE-TIER-DELTA-20261215 方案甲】finance:manage(持码不看范围)退役: 录财务只剩两通道——
 * 「开票回款编辑」+ 它的数据范围, 或 (客户编辑 + 编辑范围)。
 */
class CustomerFinanceGuardTest {

    private final BizCustomerMapper customerMapper = mock(BizCustomerMapper.class);
    private final CustomerAccessService svc = new CustomerAccessService(
            customerMapper, mock(BizCustomerShareMapper.class), mock(OrgScopeResolver.class),
            mock(BizSeaPoolMapper.class), mock(SeaConfigService.class),
            mock(RolePermScopeService.class));

    private static BizCustomer customer(long id) {
        BizCustomer c = new BizCustomer();
        c.setId(id);
        return c;
    }

    /** 以前: 只持 finance:manage 就能对同集团的任何客户录财务; 现在这个码不再放行, 落回「客户编辑」通道被拒 */
    @Test
    void retiredFinanceManageCode_alone_noLongerPasses() {
        when(customerMapper.selectTenantIdById(1L)).thenReturn(1L);
        when(customerMapper.selectById(1L)).thenReturn(customer(1L));

        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(false);
            sec.when(SecurityUtils::getCurrentGroupIds).thenReturn(List.of(1L));
            sec.when(() -> SecurityUtils.hasAuthority("finance:manage")).thenReturn(true);
            sec.when(() -> SecurityUtils.hasAuthority("customer:finance:edit")).thenReturn(false);
            sec.when(() -> SecurityUtils.hasAuthority("customer:edit")).thenReturn(false);

            BusinessException ex = assertThrows(BusinessException.class,
                    () -> svc.assertCanManageFinance(1L));
            assertEquals(403, ex.getCode());
            assertTrue(ex.getMessage().contains("无权编辑该客户"), "实际: " + ex.getMessage());
        }
    }

    @Test
    void financeManage_crossGroupCustomer_rejected403() {
        when(customerMapper.selectTenantIdById(1L)).thenReturn(2L);

        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(false);
            sec.when(SecurityUtils::getCurrentGroupIds).thenReturn(List.of(1L));
            sec.when(() -> SecurityUtils.hasAuthority("finance:manage")).thenReturn(true);

            BusinessException ex = assertThrows(BusinessException.class,
                    () -> svc.assertCanManageFinance(1L));
            assertEquals(403, ex.getCode());
            assertTrue(ex.getMessage().contains("其他集团"), "实际: " + ex.getMessage());
        }
        verify(customerMapper, never()).selectById(1L);
    }

    @Test
    void financeManage_deletedOrMissingCustomer_rejected() {
        when(customerMapper.selectTenantIdById(1L)).thenReturn(null);
        when(customerMapper.selectById(1L)).thenReturn(null);

        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(false);
            sec.when(SecurityUtils::getCurrentGroupIds).thenReturn(List.of(1L));
            sec.when(() -> SecurityUtils.hasAuthority("finance:manage")).thenReturn(true);

            BusinessException ex = assertThrows(BusinessException.class,
                    () -> svc.assertCanManageFinance(1L));
            assertTrue(ex.getMessage().contains("不存在或已删除"), "实际: " + ex.getMessage());
        }
    }

    @Test
    void admin_alsoChecksCurrentGroup() {
        when(customerMapper.selectTenantIdById(1L)).thenReturn(1L);
        when(customerMapper.selectById(1L)).thenReturn(customer(1L));
        OrgScopeResolver scopeResolver = mock(OrgScopeResolver.class);
        when(scopeResolver.canAccess(any())).thenReturn(true);
        CustomerAccessService svc2 = new CustomerAccessService(customerMapper, mock(BizCustomerShareMapper.class),
                scopeResolver, mock(BizSeaPoolMapper.class), mock(SeaConfigService.class), mock(RolePermScopeService.class));

        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(true);
            sec.when(SecurityUtils::getCurrentGroupIds).thenReturn(List.of(1L));
            sec.when(SecurityUtils::getCurrentUser).thenReturn(new com.aigicrm.security.SecurityUser());
            sec.when(() -> SecurityUtils.hasAuthority("finance:manage")).thenReturn(true);
            sec.when(() -> SecurityUtils.hasAuthority("customer:finance:edit")).thenReturn(true);

            assertDoesNotThrow(() -> svc2.assertCanManageFinance(1L));
        }
        // 全系统 admin 收口: admin 也必须按当前集团校验 tenant_id
        verify(customerMapper).selectTenantIdById(1L);
    }

    /** 管理员只持已退役的 finance:manage、也没有「开票回款编辑」: 落回客户编辑通道(管理员本来就有) */
    @Test
    void admin_withOnlyTheRetiredCode_fallsBackToCustomerEdit() {
        when(customerMapper.selectTenantIdById(1L)).thenReturn(1L);
        when(customerMapper.selectById(1L)).thenReturn(customer(1L));
        OrgScopeResolver scopeResolver = mock(OrgScopeResolver.class);
        when(scopeResolver.canAccess(any())).thenReturn(true);
        CustomerAccessService svc2 = new CustomerAccessService(customerMapper, mock(BizCustomerShareMapper.class),
                scopeResolver, mock(BizSeaPoolMapper.class), mock(SeaConfigService.class), mock(RolePermScopeService.class));

        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(true);
            sec.when(SecurityUtils::getCurrentGroupIds).thenReturn(List.of(1L));
            sec.when(SecurityUtils::getCurrentUser).thenReturn(new com.aigicrm.security.SecurityUser());
            sec.when(() -> SecurityUtils.hasAuthority("finance:manage")).thenReturn(true);
            sec.when(() -> SecurityUtils.hasAuthority("customer:finance:edit")).thenReturn(false);
            sec.when(() -> SecurityUtils.hasAuthority("customer:edit")).thenReturn(true);

            assertDoesNotThrow(() -> svc2.assertCanManageFinance(1L));
            // 走的是客户编辑范围(action=edit), 不是别的槽
            verify(scopeResolver).canAccess(org.mockito.ArgumentMatchers.argThat(
                    req -> req != null && "edit".equals(req.getAction())));
        }
    }

    @Test
    void noFinanceManage_fallsBackToCanEdit() {
        when(customerMapper.selectTenantIdById(1L)).thenReturn(1L);
        when(customerMapper.selectById(1L)).thenReturn(customer(1L));

        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(false);
            sec.when(SecurityUtils::getCurrentGroupIds).thenReturn(List.of(1L));
            sec.when(() -> SecurityUtils.hasAuthority("finance:manage")).thenReturn(false);
            sec.when(() -> SecurityUtils.hasAuthority("customer:edit")).thenReturn(true);

            // 统一层判定(scopeResolver)默认拒绝
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> svc.assertCanManageFinance(1L));
            assertTrue(ex.getMessage().contains("无权编辑该客户"), "实际: " + ex.getMessage());
        }
    }

    /** 【2026-11-03 拆码】仅持 customer:finance:edit(无 manage/无 customer:edit): 走独立 finance_edit 范围通道 */
    @Test
    void financeEditCode_inScope_passesWithoutCustomerEdit() {
        when(customerMapper.selectTenantIdById(1L)).thenReturn(1L);
        when(customerMapper.selectById(1L)).thenReturn(customer(1L));
        OrgScopeResolver scopeResolver = mock(OrgScopeResolver.class);
        when(scopeResolver.canAccess(any())).thenReturn(true);
        CustomerAccessService svc2 = new CustomerAccessService(customerMapper, mock(BizCustomerShareMapper.class),
                scopeResolver, mock(BizSeaPoolMapper.class), mock(SeaConfigService.class), mock(RolePermScopeService.class));

        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(false);
            sec.when(SecurityUtils::getCurrentGroupIds).thenReturn(List.of(1L));
            com.aigicrm.security.SecurityUser su = new com.aigicrm.security.SecurityUser();
            su.setUserId(7L);
            sec.when(SecurityUtils::getCurrentUser).thenReturn(su);
            sec.when(() -> SecurityUtils.hasAuthority("finance:manage")).thenReturn(false);
            sec.when(() -> SecurityUtils.hasAuthority("customer:finance:edit")).thenReturn(true);
            sec.when(() -> SecurityUtils.hasAuthority("customer:edit")).thenReturn(false);

            assertDoesNotThrow(() -> svc2.assertCanManageFinance(1L));
            // 判定走的是 customer×finance_edit(独立范围 action), 不是 edit
            verify(scopeResolver).canAccess(org.mockito.ArgumentMatchers.argThat(
                    req -> req != null && "finance_edit".equals(req.getAction())));
        }
    }

    /** 【2026-11-03 拆码】持码但目标在 finance_edit 范围外 → 落回旧通道, 无 customer:edit → 拒 */
    @Test
    void financeEditCode_outOfScope_fallsBackAndRejected() {
        when(customerMapper.selectTenantIdById(1L)).thenReturn(1L);
        when(customerMapper.selectById(1L)).thenReturn(customer(1L));

        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(false);
            sec.when(SecurityUtils::getCurrentGroupIds).thenReturn(List.of(1L));
            sec.when(() -> SecurityUtils.hasAuthority("finance:manage")).thenReturn(false);
            sec.when(() -> SecurityUtils.hasAuthority("customer:finance:edit")).thenReturn(true);
            sec.when(() -> SecurityUtils.hasAuthority("customer:edit")).thenReturn(false);

            BusinessException ex = assertThrows(BusinessException.class,
                    () -> svc.assertCanManageFinance(1L));
            assertTrue(ex.getMessage().contains("无权编辑该客户"), "实际: " + ex.getMessage());
        }
    }
}
