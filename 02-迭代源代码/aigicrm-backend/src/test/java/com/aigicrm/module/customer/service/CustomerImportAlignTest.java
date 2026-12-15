package com.aigicrm.module.customer.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.customer.dto.CustomerImportDTO;
import com.aigicrm.module.customer.dto.CustomerImportResult;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.customer.listener.CustomerImportListener;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysMenuMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.alibaba.excel.annotation.ExcelProperty;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.aigicrm.security.SecurityUtils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

/**
 * 【客户导入对齐 2026-12-01】字面一致(Q1=C)+负责人按姓名指定(Q2=B)的契约与行为自证：
 * 导入模板列序=导出主表列序(28 列)、别名可导入、负责人解析四类失败、M1 双路径。
 */
class CustomerImportAlignTest {

    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final SysMenuMapper menuMapper = mock(SysMenuMapper.class);

    @BeforeAll
    static void initTableInfo() {
        // LambdaQueryWrapper 依赖实体列缓存(单跑必挂的老坑, 自足 init)
        for (Class<?> t : List.of(com.aigicrm.module.customer.entity.BizCustomer.class, SysUser.class)) {
            if (TableInfoHelper.getTableInfo(t) == null) {
                TableInfoHelper.initTableInfo(
                        new com.baomidou.mybatisplus.core.MybatisMapperBuilderAssistant(new MybatisConfiguration(), ""), t);
            }
        }
    }

    /** 只为拿到真实 WriteService 调包内方法: 其余依赖对本测试无用, 传 null(不经 Spring) */
    private CustomerWriteService writeServiceWithOwnerResolvers() {
        return new CustomerWriteService(null, userMapper, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, menuMapper);
    }

    // ===== Q1=C: 导入模板列序=导出主表列序(字面一致契约) =====

    @Test
    void importTemplateColumns_matchExportMainTableOrder() {
        List<String> importHeaders = declaredHeaders(CustomerImportDTO.class);
        List<String> exportHeaders = declaredHeaders(com.aigicrm.module.customer.entity.BizCustomer.class);
        assertEquals(28, exportHeaders.size(), "导出主表应为 28 列(排除 id/审计字段后带 @ExcelProperty 的全部字段)");
        assertEquals(exportHeaders, importHeaders, "导入模板列序与列名必须与导出主表逐列一致(Q1=C 字面一致)");
    }

    private List<String> declaredHeaders(Class<?> clazz) {
        List<String> headers = new ArrayList<>();
        for (Field f : clazz.getDeclaredFields()) {
            ExcelProperty anno = f.getAnnotation(ExcelProperty.class);
            if (anno != null) {
                headers.add(anno.value()[0]);
            }
        }
        return headers;
    }

    // ===== Q2=B: 负责人按姓名解析的四类失败/成功 =====

    @Test
    void resolveOwner_uniqueNameWithCustomerViewPerm_returnsId() {
        SysUser owner = new SysUser();
        owner.setId(55L);
        owner.setRealName("李四");
        owner.setStatus(1);
        when(userMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(owner));
        when(menuMapper.selectPermissionsByUserId(55L)).thenReturn(Set.of("customer:view", "customer:add"));

        Long id = writeServiceWithOwnerResolvers().resolveOwnerByName("李四");
        assertEquals(55L, id);
    }

    @Test
    void resolveOwner_missingUser_fails() {
        when(userMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());
        BusinessException ex = assertThrows(BusinessException.class,
                () -> writeServiceWithOwnerResolvers().resolveOwnerByName("王五"));
        assertTrue(ex.getMessage().contains("负责人不存在或已停用"));
    }

    @Test
    void resolveOwner_duplicateName_fails() {
        SysUser a = new SysUser();
        a.setId(1L);
        a.setRealName("李四");
        SysUser b = new SysUser();
        b.setId(2L);
        b.setRealName("李四");
        when(userMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(a, b));
        BusinessException ex = assertThrows(BusinessException.class,
                () -> writeServiceWithOwnerResolvers().resolveOwnerByName("李四"));
        assertTrue(ex.getMessage().contains("负责人姓名不唯一"));
    }

    @Test
    void resolveOwner_disabledUser_fails() {
        SysUser disabled = new SysUser();
        disabled.setId(66L);
        disabled.setRealName("李四");
        disabled.setStatus(0);
        when(userMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(disabled));
        BusinessException ex = assertThrows(BusinessException.class,
                () -> writeServiceWithOwnerResolvers().resolveOwnerByName("李四"));
        assertTrue(ex.getMessage().contains("负责人已停用"));
    }

    @Test
    void resolveOwner_withoutCustomerViewPerm_fails() {
        SysUser owner = new SysUser();
        owner.setId(77L);
        owner.setRealName("李四");
        owner.setStatus(1);
        when(userMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(owner));
        when(menuMapper.selectPermissionsByUserId(77L)).thenReturn(Set.of("task:view"));
        BusinessException ex = assertThrows(BusinessException.class,
                () -> writeServiceWithOwnerResolvers().resolveOwnerByName("李四"));
        assertTrue(ex.getMessage().contains("负责人无客户查看权限"));
    }

    @Test
    void resolveOwner_blank_returnsNullFallsBackToImporter() {
        assertNull(writeServiceWithOwnerResolvers().resolveOwnerByName(null));
        assertNull(writeServiceWithOwnerResolvers().resolveOwnerByName("   "));
    }

    // ===== 监听器: 别名映射 / 负责人回落 / 失败行 / 最近开票日期不落值 =====

    @Test
    void listener_mapsAliasAndResolvedOwner() {
        CustomerWriteService service = mock(CustomerWriteService.class);
        when(service.existsByNameGlobal("别名客户", null)).thenReturn(false);
        when(service.resolveOwnerByName("李四")).thenReturn(55L);
        doNothing().when(service).create(any(BizCustomer.class), anyBoolean());

        CustomerImportDTO dto = new CustomerImportDTO();
        dto.setCustomerName("别名客户");
        dto.setAlias("晋钢");
        dto.setOwnerName("李四");

        CustomerImportResult result = new CustomerImportResult();
        new CustomerImportListener(service, 7L, 3L, result).invoke(dto, null);

        ArgumentCaptor<BizCustomer> captor = ArgumentCaptor.forClass(BizCustomer.class);
        verify(service).create(captor.capture(), eq(true));
        assertEquals("晋钢", captor.getValue().getAlias(), "别名须随导入落库(Q1=C 新开放)");
        assertEquals(55L, captor.getValue().getOwnerId(), "负责人按姓名解析后落库(Q2=B)");
        assertEquals(1, result.getSuccessCount());
    }

    @Test
    void listener_blankOwner_fallsBackToImporter() {
        CustomerWriteService service = mock(CustomerWriteService.class);
        when(service.existsByNameGlobal("自建客户", null)).thenReturn(false);
        when(service.resolveOwnerByName(null)).thenReturn(null);
        doNothing().when(service).create(any(BizCustomer.class), anyBoolean());

        CustomerImportDTO dto = new CustomerImportDTO();
        dto.setCustomerName("自建客户");

        CustomerImportResult result = new CustomerImportResult();
        new CustomerImportListener(service, 7L, 3L, result).invoke(dto, null);

        ArgumentCaptor<BizCustomer> captor = ArgumentCaptor.forClass(BizCustomer.class);
        verify(service).create(captor.capture(), eq(true));
        assertEquals(7L, captor.getValue().getOwnerId(), "负责人留空=导入操作人本人");
    }

    @Test
    void listener_ownerResolutionFailure_failsRowWithoutCreate() {
        CustomerWriteService service = mock(CustomerWriteService.class);
        when(service.existsByNameGlobal("挂单客户", null)).thenReturn(false);
        when(service.resolveOwnerByName("赵六")).thenThrow(new BusinessException("负责人姓名不唯一(共 2 人): 赵六，请在系统内改名后重试"));

        CustomerImportDTO dto = new CustomerImportDTO();
        dto.setCustomerName("挂单客户");
        dto.setOwnerName("赵六");

        CustomerImportResult result = new CustomerImportResult();
        new CustomerImportListener(service, 7L, 3L, result).invoke(dto, null);

        assertEquals(0, result.getSuccessCount());
        assertEquals(1, result.getFailures().size());
        assertTrue(result.getFailures().get(0).getReason().contains("负责人姓名不唯一"));
        verify(service, never()).create(any(BizCustomer.class), anyBoolean());
    }

    // ===== 【PERM-CODE-TIER-DELTA-20261215】模板里指定的负责人必须在导入人「客户导入」档位内 =====

    @Test
    void listener_specifiedOwner_isCheckedAgainstTheImportTier_beforeAnythingIsCreated() {
        CustomerWriteService service = mock(CustomerWriteService.class);
        when(service.existsByNameGlobal("档内客户", null)).thenReturn(false);
        when(service.resolveOwnerByName("李四")).thenReturn(55L);
        doNothing().when(service).create(any(BizCustomer.class), anyBoolean());

        CustomerImportDTO dto = new CustomerImportDTO();
        dto.setCustomerName("档内客户");
        dto.setOwnerName("李四");

        CustomerImportResult result = new CustomerImportResult();
        new CustomerImportListener(service, 7L, 3L, result).invoke(dto, null);

        org.mockito.InOrder order = org.mockito.Mockito.inOrder(service);
        order.verify(service).assertImportOwnerInRange(55L);
        order.verify(service).create(any(BizCustomer.class), eq(true));
        assertEquals(1, result.getSuccessCount());
    }

    @Test
    void listener_ownerOutsideImportTier_failsRowWithoutCreate() {
        // 以前只看码: 有导入码就能把客户导给全公司任何一个人; 现在不在档位内 → 这一行失败
        CustomerWriteService service = mock(CustomerWriteService.class);
        when(service.existsByNameGlobal("越界客户", null)).thenReturn(false);
        when(service.resolveOwnerByName("王五")).thenReturn(66L);
        org.mockito.Mockito.doThrow(new BusinessException(403, "DATA_SCOPE_DENIED", "负责人不在你的「客户导入」范围内"))
                .when(service).assertImportOwnerInRange(66L);

        CustomerImportDTO dto = new CustomerImportDTO();
        dto.setCustomerName("越界客户");
        dto.setOwnerName("王五");

        CustomerImportResult result = new CustomerImportResult();
        new CustomerImportListener(service, 7L, 3L, result).invoke(dto, null);

        assertEquals(0, result.getSuccessCount());
        assertEquals(1, result.getFailures().size());
        assertTrue(result.getFailures().get(0).getReason().contains("客户导入"), "实际: " + result.getFailures().get(0).getReason());
        // 拒绝的话后面带上负责人姓名: 一份文件里可能有好几行, 要让人看得出是哪个人不在范围内
        assertTrue(result.getFailures().get(0).getReason().endsWith("：王五"), "实际: " + result.getFailures().get(0).getReason());
        assertEquals("越界客户", result.getFailures().get(0).getCustomerName(), "失败行要带上客户名, 方便在结果里找");
        verify(service, never()).create(any(BizCustomer.class), anyBoolean());
    }

    @Test
    void listener_blankOwner_doesNotConsultTheImportTier() {
        // 留空 = 归导入人自己, 自己永远在自己的档位里: 不判、也不会因为档位配窄了连自己都导不进去
        CustomerWriteService service = mock(CustomerWriteService.class);
        when(service.existsByNameGlobal("自建客户", null)).thenReturn(false);
        when(service.resolveOwnerByName(null)).thenReturn(null);
        doNothing().when(service).create(any(BizCustomer.class), anyBoolean());

        CustomerImportDTO dto = new CustomerImportDTO();
        dto.setCustomerName("自建客户");

        CustomerImportResult result = new CustomerImportResult();
        new CustomerImportListener(service, 7L, 3L, result).invoke(dto, null);

        verify(service, never()).assertImportOwnerInRange(any());
        assertEquals(1, result.getSuccessCount());
    }

    @Test
    void listener_lastInvoiceDate_neverLands() {
        CustomerWriteService service = mock(CustomerWriteService.class);
        when(service.existsByNameGlobal("带开票日客户", null)).thenReturn(false);
        when(service.resolveOwnerByName(null)).thenReturn(null);
        doNothing().when(service).create(any(BizCustomer.class), anyBoolean());

        CustomerImportDTO dto = new CustomerImportDTO();
        dto.setCustomerName("带开票日客户");
        dto.setLastInvoiceDate(java.time.LocalDate.of(2026, 6, 20));

        CustomerImportResult result = new CustomerImportResult();
        new CustomerImportListener(service, 7L, 3L, result).invoke(dto, null);

        ArgumentCaptor<BizCustomer> captor = ArgumentCaptor.forClass(BizCustomer.class);
        verify(service).create(captor.capture(), eq(true));
        assertNull(captor.getValue().getLastInvoiceDate(),
                "最近开票日期为纯推导字段(2026-09-24 裁决), 导入不落值; 模板已标「系统自动请留空」");
        assertEquals(1, result.getSuccessCount());
    }

    // ===== M1 双路径: applyOwnerPolicy =====

    @Test
    void applyOwnerPolicy_nonAdminImportAllowed_keepsSpecifiedOwner() {
        CustomerWriteService svc = writeServiceWithOwnerResolvers();
        BizCustomer c = new BizCustomer();
        c.setOwnerId(55L);
        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(false);
            sec.when(SecurityUtils::getCurrentUserId).thenReturn(7L);
            svc.applyOwnerPolicy(c, true);
            assertEquals(55L, c.getOwnerId(), "导入路径(Q2=B)非 admin 也可按姓名指定负责人");
        }
    }

    @Test
    void applyOwnerPolicy_nonAdminNotAllowed_forcesCurrentUser() {
        CustomerWriteService svc = writeServiceWithOwnerResolvers();
        BizCustomer c = new BizCustomer();
        c.setOwnerId(55L);
        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(false);
            sec.when(SecurityUtils::getCurrentUserId).thenReturn(7L);
            svc.applyOwnerPolicy(c, false);
            assertEquals(7L, c.getOwnerId(), "PC 表单路径维持 M1: 非 admin 指定被强制回当前用户");
        }
    }

    @Test
    void applyOwnerPolicy_adminShortCircuit_keepsSpecifiedOwner() {
        CustomerWriteService svc = writeServiceWithOwnerResolvers();
        BizCustomer c = new BizCustomer();
        c.setOwnerId(55L);
        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(true);
            svc.applyOwnerPolicy(c, false);
            assertEquals(55L, c.getOwnerId(), "admin 代建/挂单短路放行(M1 2026-08-10 原语义)");
        }
    }

    @Test
    void applyOwnerPolicy_nullOwner_forcesCurrentUser() {
        CustomerWriteService svc = writeServiceWithOwnerResolvers();
        BizCustomer c = new BizCustomer();
        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(false);
            sec.when(SecurityUtils::getCurrentUserId).thenReturn(7L);
            svc.applyOwnerPolicy(c, true);
            assertEquals(7L, c.getOwnerId(), "ownerId 缺省一律回落当前用户");
        }
    }
}
