package com.aigicrm.module.customer.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.security.SecurityUtils;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;

/** 字段码行为：有码放行，无码 400 + FIELD_PERM_REQUIRED；导出里的明细页签跟各自的字段码。 */
class FieldPermissionServiceTest {

    @Test
    void registerDate_withCode_passes() {
        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            sec.when(() -> SecurityUtils.hasAuthority("customer:date:edit")).thenReturn(true);
            assertDoesNotThrow(FieldPermissionService::requireRegisterDate);
        }
    }

    @Test
    void registerDate_withoutCode_400WithErrorCode() {
        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            sec.when(() -> SecurityUtils.hasAuthority("customer:date:edit")).thenReturn(false);
            BusinessException ex = assertThrows(BusinessException.class, FieldPermissionService::requireRegisterDate);
            assertEquals(400, ex.getCode());
            assertEquals("FIELD_PERM_REQUIRED", ex.getErrorCode());
            // 【PERM-CODE-TIER-DELTA-20261215】提示语点出要哪个权限(与权限中心里的名称一致), 不再点角色名
            assertEquals("注册日录入后，只有被授予「修改客户保护日期」权限的人可以修改", ex.getMessage());
        }
    }

    @Test
    void invoiceDate_withoutCode_400WithErrorCode() {
        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            sec.when(() -> SecurityUtils.hasAuthority("customer:invoice-date:edit")).thenReturn(false);
            BusinessException ex = assertThrows(BusinessException.class, FieldPermissionService::requireInvoiceDate);
            assertEquals(400, ex.getCode());
            assertEquals("FIELD_PERM_REQUIRED", ex.getErrorCode());
            assertEquals("最近开票日由开票记录自动推导，只有被授予「最近开票日编辑」权限的人可以修改", ex.getMessage());
        }
    }

    /** 【PERM-CODE-TIER-DELTA-20261215】提示语里不得再出现角色名: 谁能改由权限中心的勾选决定 */
    @Test
    void messages_doNotNameRoles() {
        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            String register = assertThrows(BusinessException.class, FieldPermissionService::requireRegisterDate).getMessage();
            String invoice = assertThrows(BusinessException.class, FieldPermissionService::requireInvoiceDate).getMessage();
            for (String role : new String[] {"总监", "行政", "管理员", "销售员", "组织管理员"}) {
                assertFalse(register.contains(role), "注册日提示语不该点角色: " + register);
                assertFalse(invoice.contains(role), "最近开票日提示语不该点角色: " + invoice);
            }
        }
    }

    // ===== 【EXPORT-FIELD-SCOPE-DELTA-20261208】导出里的明细页签跟各自的字段码 =====

    @Test
    void exportSheetSwitches_followTheirOwnFieldCodes() {
        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            sec.when(() -> SecurityUtils.hasAuthority("contact:view")).thenReturn(true);
            sec.when(() -> SecurityUtils.hasAuthority("finance:view")).thenReturn(false);

            assertTrue(FieldPermissionService.canExportContacts(), "有 contact:view 才带联系人页签");
            assertFalse(FieldPermissionService.canExportFinance(), "没有 finance:view 不带财务类页签");
        }
    }

    @Test
    void exportSheetSwitches_withoutLogin_orWithoutCodes_areOff() {
        // 没有登录态: 两个开关都是关(宁可少导, 不可多导)。先清上下文: 同一 JVM 里别的用例可能留下登录态
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        assertFalse(FieldPermissionService.canExportContacts());
        assertFalse(FieldPermissionService.canExportFinance());

        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            // 只有财务查看: 联系人开关不跟着亮(两个码各管各的)
            sec.when(() -> SecurityUtils.hasAuthority("finance:view")).thenReturn(true);
            assertFalse(FieldPermissionService.canExportContacts());
            assertTrue(FieldPermissionService.canExportFinance());
        }
    }
}
