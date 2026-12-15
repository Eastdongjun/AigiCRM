package com.aigicrm.common.engine;

import com.aigicrm.common.BusinessException;
import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.common.scope.ScopeRequest;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.customer.mapper.BizCustomerMapper;
import com.aigicrm.module.customer.mapper.BizCustomerShareMapper;
import com.aigicrm.module.sea.entity.BizSeaPool;
import com.aigicrm.module.sea.mapper.BizSeaPoolMapper;
import com.aigicrm.module.sea.service.SeaConfigService;
import com.aigicrm.module.system.service.RolePermScopeService;
import com.aigicrm.security.SecurityUser;
import com.aigicrm.security.SecurityUtils;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 【PERM-CODE-TIER-DELTA-20261215】三个「码 + 档位」在客户访问服务里的范围判定：
 * <ul>
 *   <li>注册日 / 最近开票日：持码还要这个客户在该码自己的档位里才能改（公海池里的客户照旧按池的编辑权限）；</li>
 *   <li>客户导入：模板里指定的负责人必须在导入人的「客户导入」档位内。</li>
 * </ul>
 * 功能码本身不在这里判（FieldPermissionService / 控制器），这里只判「在不在档位里」。
 */
class CustomerAccessServiceTierTest {

    private static final long ME = 7L;

    private final BizCustomerMapper customerMapper = mock(BizCustomerMapper.class);
    private final OrgScopeResolver scopeResolver = mock(OrgScopeResolver.class);
    private final BizSeaPoolMapper seaPoolMapper = mock(BizSeaPoolMapper.class);
    private final SeaConfigService seaConfigService = mock(SeaConfigService.class);
    private final RolePermScopeService rolePermScopeService = mock(RolePermScopeService.class);
    private final CustomerAccessService svc = new CustomerAccessService(customerMapper,
            mock(BizCustomerShareMapper.class), scopeResolver, seaPoolMapper, seaConfigService, rolePermScopeService);

    private static BizCustomer customer(long id) {
        BizCustomer c = new BizCustomer();
        c.setId(id);
        c.setOwnerId(200L);
        c.setDeptId(3L);
        return c;
    }

    private MockedStatic<SecurityUtils> signedIn() {
        MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class);
        SecurityUser me = new SecurityUser();
        me.setUserId(ME);
        s.when(SecurityUtils::getCurrentUser).thenReturn(me);
        return s;
    }

    // ==================== 客户导入 ====================

    @Test
    void importOwner_unboundedTier_passes() {
        try (MockedStatic<SecurityUtils> s = signedIn()) {
            when(scopeResolver.resolveModuleUsers(any(), eq("customer"), eq("import"))).thenReturn(null);
            assertDoesNotThrow(() -> svc.assertImportOwnerInRange(999L));
        }
    }

    @Test
    void importOwner_insideTheTier_passes() {
        try (MockedStatic<SecurityUtils> s = signedIn()) {
            when(scopeResolver.resolveModuleUsers(any(), eq("customer"), eq("import"))).thenReturn(List.of(ME, 55L));
            assertDoesNotThrow(() -> svc.assertImportOwnerInRange(55L));
        }
    }

    @Test
    void importOwner_outsideTheTier_refused403() {
        try (MockedStatic<SecurityUtils> s = signedIn()) {
            when(scopeResolver.resolveModuleUsers(any(), eq("customer"), eq("import"))).thenReturn(List.of(ME));
            BusinessException ex = assertThrows(BusinessException.class, () -> svc.assertImportOwnerInRange(66L));
            assertEquals(403, ex.getCode());
            assertEquals("DATA_SCOPE_DENIED", ex.getErrorCode());
            assertTrue(ex.getMessage().contains("客户导入"), "实际: " + ex.getMessage());
        }
    }

    @Test
    void importOwner_tierThatCoversNobody_refusesEveryone() {
        // 档位解析成「谁都不在」(空清单): 不能把它当成不限
        try (MockedStatic<SecurityUtils> s = signedIn()) {
            when(scopeResolver.resolveModuleUsers(any(), eq("customer"), eq("import"))).thenReturn(List.of());
            assertThrows(BusinessException.class, () -> svc.assertImportOwnerInRange(66L));
        }
    }

    @Test
    void importOwner_consultsTheImportSlotOnly() {
        try (MockedStatic<SecurityUtils> s = signedIn()) {
            when(scopeResolver.resolveModuleUsers(any(), eq("customer"), eq("import"))).thenReturn(null);
            svc.assertImportOwnerInRange(55L);
            verify(scopeResolver).resolveModuleUsers(any(), eq("customer"), eq("import"));
            verify(scopeResolver, never()).resolveModuleUsers(any(), eq("customer"), eq("view"));
        }
    }

    // ==================== 注册日 / 最近开票日 ====================

    @Test
    void registerDate_customerInsideTheTier_passes_andReadsTheDateEditSlot() {
        try (MockedStatic<SecurityUtils> s = signedIn()) {
            when(scopeResolver.canAccess(any())).thenReturn(true);
            svc.assertCanEditRegisterDate(customer(1L));
            ArgumentCaptor<ScopeRequest> captor = ArgumentCaptor.forClass(ScopeRequest.class);
            verify(scopeResolver).canAccess(captor.capture());
            assertEquals("customer", captor.getValue().getModule());
            assertEquals("date_edit", captor.getValue().getAction(), "读的是注册日自己的档, 不是客户·编辑");
            assertEquals(200L, captor.getValue().getTargetOwnerId());
            assertEquals(3L, captor.getValue().getTargetDeptId());
        }
    }

    @Test
    void registerDate_customerOutsideTheTier_refused403() {
        try (MockedStatic<SecurityUtils> s = signedIn()) {
            when(scopeResolver.canAccess(any())).thenReturn(false);
            BusinessException ex = assertThrows(BusinessException.class, () -> svc.assertCanEditRegisterDate(customer(1L)));
            assertEquals(403, ex.getCode());
            assertEquals("DATA_SCOPE_DENIED", ex.getErrorCode());
            assertTrue(ex.getMessage().contains("注册日"), "实际: " + ex.getMessage());
        }
    }

    @Test
    void invoiceDate_readsItsOwnSlot_notTheRegisterDateOne() {
        try (MockedStatic<SecurityUtils> s = signedIn()) {
            when(scopeResolver.canAccess(any())).thenReturn(true);
            svc.assertCanEditInvoiceDate(customer(1L));
            ArgumentCaptor<ScopeRequest> captor = ArgumentCaptor.forClass(ScopeRequest.class);
            verify(scopeResolver).canAccess(captor.capture());
            assertEquals("invoice_date_edit", captor.getValue().getAction());
        }
    }

    @Test
    void invoiceDate_customerOutsideTheTier_refused403() {
        try (MockedStatic<SecurityUtils> s = signedIn()) {
            when(scopeResolver.canAccess(any())).thenReturn(false);
            BusinessException ex = assertThrows(BusinessException.class, () -> svc.assertCanEditInvoiceDate(customer(1L)));
            assertEquals(403, ex.getCode());
            assertTrue(ex.getMessage().contains("最近开票日"), "实际: " + ex.getMessage());
        }
    }

    @Test
    void dates_inheritTheConfiguredAnchorOfTheirOwnSlot() {
        // 锚点取这一行自己配置的锚(按人 / 按客户归属组织), 不是写死的
        try (MockedStatic<SecurityUtils> s = signedIn()) {
            when(rolePermScopeService.anchorOf(any(), eq("customer"), eq("date_edit")))
                    .thenReturn(ScopeRequest.AnchorType.ORG);
            when(scopeResolver.canAccess(any())).thenReturn(true);
            svc.assertCanEditRegisterDate(customer(1L));
            ArgumentCaptor<ScopeRequest> captor = ArgumentCaptor.forClass(ScopeRequest.class);
            verify(scopeResolver).canAccess(captor.capture());
            assertEquals(ScopeRequest.AnchorType.ORG, captor.getValue().getAnchor());
        }
    }

    @Test
    void dates_poolCustomer_followsThePoolEditPermission_likeCustomerEdit() {
        // 公海池里的客户: 「客户编辑」按池的编辑权限判, 两个日期也一样(不看档位)
        BizSeaPool pool = new BizSeaPool();
        pool.setPoolId(5L);
        when(seaPoolMapper.selectOne(any())).thenReturn(pool);
        when(seaConfigService.hasPoolPerm(eq(5L), eq(SeaConfigService.PERM_EDIT), any())).thenReturn(true);
        try (MockedStatic<SecurityUtils> s = signedIn()) {
            when(scopeResolver.canAccess(any())).thenReturn(false);
            assertDoesNotThrow(() -> svc.assertCanEditRegisterDate(customer(1L)));
            assertDoesNotThrow(() -> svc.assertCanEditInvoiceDate(customer(1L)));
            verify(scopeResolver, never()).canAccess(any());
        }
    }

    @Test
    void dates_poolCustomer_withoutPoolEditPermission_refused() {
        BizSeaPool pool = new BizSeaPool();
        pool.setPoolId(5L);
        when(seaPoolMapper.selectOne(any())).thenReturn(pool);
        when(seaConfigService.hasPoolPerm(anyLong(), any(), any())).thenReturn(false);
        try (MockedStatic<SecurityUtils> s = signedIn()) {
            when(scopeResolver.canAccess(any())).thenReturn(false);
            assertThrows(BusinessException.class, () -> svc.assertCanEditRegisterDate(customer(1L)));
        }
    }
}
