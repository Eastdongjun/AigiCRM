package com.aigicrm.module.sea.service;

import cn.idev.excel.FastExcel;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import com.aigicrm.common.BusinessException;
import com.aigicrm.common.util.ImportGuard;
import com.aigicrm.it.ZipPoison;
import com.aigicrm.module.customer.dto.CustomerImportDTO;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.customer.mapper.BizCustomerMapper;
import com.aigicrm.module.customer.service.CustomerService;
import com.aigicrm.module.reminder.entity.BizReminder;
import com.aigicrm.module.sea.entity.BizSeaConfig;
import com.aigicrm.module.sea.entity.BizSeaPool;
import com.aigicrm.module.sea.mapper.BizSeaConfigMapper;
import com.aigicrm.module.sea.mapper.BizSeaPoolMapper;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.security.SecurityUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import org.mockito.ArgumentCaptor;

/**
 * 【修复 2026-08-09 复核 B1】all 数据范围用户也不得看到禁用池(status=0)的存量客户。
 * 回归保护: visiblePoolIds(2026-10-19 前名 visiblePoolIdsOrNull) 不对 all 返回 null(不过滤),而是返回全部启用池 ID。
 */
class SeaServiceTest {

    @BeforeAll
    static void initMybatisPlusTableInfo() {
        // 单测环境无 Spring 容器：手动初始化 MyBatis-Plus lambda 缓存(LambdaQueryWrapper 依赖)
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), BizSeaPool.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), BizSeaConfig.class);
        // completeClaim 用 LambdaUpdateWrapper<BizCustomer> 显式置空开票基准(2026-10-08 修复)
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), BizCustomer.class);
        // removeAllShares/cleanPendingShareReminders 走 LambdaQueryWrapper<BizReminder>；
        // 单独跑本类时缓存未初始化会抛 "can not find lambda cache"，补上以消除测试顺序依赖。
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), BizReminder.class);
    }

    private void setCurrentUser(SecurityUser u) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(u, null, List.of()));
    }

    /** 【2026-12-10】每条用例跑完清掉登录身份：不清会留给后面在同一个线程里跑的测试类（CI 上因此红过一次，有钉） */
    @AfterEach
    void clearLogin() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void allDataScopeUser_seesOnlyEnabledPools() {
        // all 数据范围用户(通常管理员)
        SecurityUser u = new SecurityUser();
        u.setUserId(1L);
        u.setDataScope("all");
        setCurrentUser(u);

        // 两个池: 启用(1) + 禁用(0)
        BizSeaConfig enabled = new BizSeaConfig();
        enabled.setId(10L);
        enabled.setStatus(1);
        BizSeaConfig disabled = new BizSeaConfig();
        disabled.setId(20L);
        disabled.setStatus(0);

        BizSeaConfigMapper configMapper = mock(BizSeaConfigMapper.class);
        when(configMapper.selectList(any())).thenReturn(List.of(enabled, disabled));
        SysDeptMapper deptMapper = mock(SysDeptMapper.class);
        SysUserMapper userMapper = mock(SysUserMapper.class);
        BizSeaPoolMapper poolMapper = mock(BizSeaPoolMapper.class);

        // page() 的 selectPage 返回一条属于启用池的待捞取记录
        BizSeaPool pool = new BizSeaPool();
        pool.setId(100L);
        pool.setCustomerId(500L);
        pool.setPoolId(10L); // 启用池
        pool.setStatus("available");
        Page<BizSeaPool> pageResult = new Page<>(1, 15);
        pageResult.setRecords(List.of(pool));
        pageResult.setTotal(1);
        when(poolMapper.selectPage(any(), any())).thenReturn(pageResult);
        when(poolMapper.selectCount(any())).thenReturn(1L);

        CustomerService customerService = mock(CustomerService.class);
        BizCustomerMapper custMapper = customerMapper();
        SeaConfigService configService = new SeaConfigService(configMapper, poolMapper, deptMapper, userMapper,
                mock(com.aigicrm.module.system.mapper.SysRoleMapper.class),
                mock(com.aigicrm.security.SecurityAuditService.class)); // 体检P4 审计新增依赖
        // SeaService 字段顺序: seaPoolMapper, seaConfigMapper, customerMapper, userMapper, deptMapper, seaConfigService, customerService, configService
        SeaService seaService = new SeaService(poolMapper, configMapper, custMapper,
                userMapper, deptMapper, configService, customerService,
                mock(com.aigicrm.module.customer.service.CustomerEventService.class));

        // page() 内部: visiblePoolIds() = [10](启用池), 禁用池 20 被排除
        IPage<BizSeaPool> result = seaService.page(1, 15, null, null, null, null, null, "available");
        assertEquals(1, result.getRecords().size());
        assertEquals(10L, result.getRecords().get(0).getPoolId());
        // 关键断言: 查询条件含 pool_id IN(启用池过滤生效), 且参数值只有启用池 id 10、无禁用池 20。
        // 修复前 all 用户旧名 visiblePoolIdsOrNull 返回 null → SQL 无 pool_id IN 条件(禁用池也可见)。
        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaQueryWrapper<BizSeaPool>> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(poolMapper).selectPage(any(), captor.capture());
        String sql = captor.getValue().getExpression().getSqlSegment();
        assertTrue(sql.contains("pool_id IN"), "all 用户也应受启用池过滤(含 pool_id IN): " + sql);
        // 参数值: IN 列表应只含启用池 id 10
        java.util.Map<String, Object> params = captor.getValue().getParamNameValuePairs();
        String joined = String.valueOf(params.values());
        assertTrue(joined.contains("10"), "IN 参数应含启用池 id 10: " + joined);
        assertFalse(joined.contains("20"), "IN 参数不应含禁用池 id 20: " + joined);
    }

    /** 【2026-12-29】公海导出（sea:export）数据范围与列表同一可见池口径：禁用池不进导出查询，与 page() 共用 seaListWrapper */
    @Test
    void exportList_usesSameVisiblePoolScopeAsList() {
        SecurityUser u = new SecurityUser();
        u.setUserId(1L);
        u.setDataScope("all");
        setCurrentUser(u);
        BizSeaConfig enabled = new BizSeaConfig();
        enabled.setId(10L);
        enabled.setStatus(1);
        BizSeaConfig disabled = new BizSeaConfig();
        disabled.setId(20L);
        disabled.setStatus(0);

        BizSeaConfigMapper configMapper = mock(BizSeaConfigMapper.class);
        when(configMapper.selectList(any())).thenReturn(List.of(enabled, disabled));
        when(configMapper.selectById(10L)).thenReturn(enabled);
        SysDeptMapper deptMapper = mock(SysDeptMapper.class);
        SysUserMapper userMapper = mock(SysUserMapper.class);
        BizSeaPoolMapper poolMapper = mock(BizSeaPoolMapper.class);
        BizSeaPool pool = new BizSeaPool();
        pool.setId(100L);
        pool.setCustomerId(500L);
        pool.setPoolId(10L);
        pool.setStatus("available");
        when(poolMapper.selectList(any())).thenReturn(List.of(pool));
        SeaConfigService configService = new SeaConfigService(configMapper, poolMapper, deptMapper, userMapper,
                mock(com.aigicrm.module.system.mapper.SysRoleMapper.class),
                mock(com.aigicrm.security.SecurityAuditService.class));
        SeaService seaService = new SeaService(poolMapper, configMapper, customerMapper(),
                userMapper, deptMapper, configService, mock(CustomerService.class),
                mock(com.aigicrm.module.customer.service.CustomerEventService.class));

        List<BizSeaPool> rows = seaService.exportList(null, null, null, null, null, null);

        assertEquals(1, rows.size());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaQueryWrapper<BizSeaPool>> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(poolMapper).selectList(captor.capture());
        String sql = captor.getValue().getExpression().getSqlSegment();
        assertTrue(sql.contains("pool_id IN"), "导出也必须走可见池过滤: " + sql);
        String joined = String.valueOf(captor.getValue().getParamNameValuePairs().values());
        assertTrue(joined.contains("10"), "导出 IN 参数应含可见启用池 10: " + joined);
        assertFalse(joined.contains("20"), "导出 IN 参数不应含禁用池 20: " + joined);
    }

    private BizCustomerMapper customerMapper() {
        BizCustomerMapper m = mock(BizCustomerMapper.class);
        BizCustomer c = new BizCustomer();
        c.setId(500L);
        c.setCustomerName("测试客户");
        c.setOfficeId(4L);
        when(m.selectById(500L)).thenReturn(c);
        return m;
    }

    @Test
    void page_returnsPoolOperationFlagsFromPoolPermissions() {
        SecurityUser user = new SecurityUser();
        user.setUserId(7L);
        user.setDataScope("all");
        setCurrentUser(user);

        BizSeaConfig enabled = new BizSeaConfig();
        enabled.setId(10L);
        enabled.setStatus(1);
        BizSeaConfigMapper configMapper = mock(BizSeaConfigMapper.class);
        when(configMapper.selectList(any())).thenReturn(List.of(enabled));

        BizSeaPool first = new BizSeaPool();
        first.setId(100L);
        first.setPoolId(10L);
        first.setCustomerId(500L);
        first.setStatus("available");
        Page<BizSeaPool> result = new Page<>(1, 15);
        result.setRecords(List.of(first));
        BizSeaPoolMapper poolMapper = mock(BizSeaPoolMapper.class);
        when(poolMapper.selectPage(any(), any())).thenReturn(result);

        SeaConfigService configService = mock(SeaConfigService.class);
        when(configService.listVisible()).thenReturn(List.of(enabled));
        when(configService.hasPoolPerm(any(), any(), any())).thenAnswer(invocation -> {
            String permission = invocation.getArgument(1);
            return SeaConfigService.PERM_EDIT.equals(permission)
                    || SeaConfigService.PERM_CLAIM.equals(permission);
        });
        SeaService service = new SeaService(poolMapper, configMapper, customerMapper(),
                mock(SysUserMapper.class), mock(SysDeptMapper.class), configService, mock(CustomerService.class),
                mock(com.aigicrm.module.customer.service.CustomerEventService.class));

        IPage<BizSeaPool> page = service.page(1, 15, null, null, null, null, null, "available");

        assertTrue(page.getRecords().get(0).getCanEdit());
        assertFalse(page.getRecords().get(0).getCanDelete());
        assertTrue(page.getRecords().get(0).getCanClaim());
        verify(configService, times(3)).hasPoolPerm(eq(10L), any(), eq(user));
    }

    // ===== deletePool 消息统一（2026-08-14 防探测: 不存在/状态不符/无权限统一文案） =====

    private SeaService newSeaService(BizSeaPoolMapper poolMapper, SeaConfigService configService) {
        return new SeaService(poolMapper, mock(BizSeaConfigMapper.class), customerMapper(),
                mock(SysUserMapper.class), mock(SysDeptMapper.class), configService, mock(CustomerService.class),
                mock(com.aigicrm.module.customer.service.CustomerEventService.class));
    }

    @Test
    void deletePool_missingPool_unifiedMessage() {
        BizSeaPoolMapper poolMapper = mock(BizSeaPoolMapper.class);
        when(poolMapper.selectById(1L)).thenReturn(null);
        SeaService svc = newSeaService(poolMapper, mock(SeaConfigService.class));
        BusinessException ex = assertThrows(BusinessException.class, () -> svc.deletePool(1L));
        assertEquals("资源不存在或无权访问", ex.getMessage(), "池不存在必须与无权限统一文案");
    }

    @Test
    void deletePool_notAvailableStatus_unifiedMessage() {
        BizSeaPoolMapper poolMapper = mock(BizSeaPoolMapper.class);
        BizSeaPool claimed = new BizSeaPool();
        claimed.setId(1L);
        claimed.setPoolId(10L);
        claimed.setStatus("claimed");
        when(poolMapper.selectById(1L)).thenReturn(claimed);
        SeaService svc = newSeaService(poolMapper, mock(SeaConfigService.class));
        BusinessException ex = assertThrows(BusinessException.class, () -> svc.deletePool(1L));
        assertEquals("资源不存在或无权访问", ex.getMessage(), "状态不符(已捞取)必须与不存在统一文案");
    }

    @Test
    void deletePool_noPoolPerm_unifiedMessage403() {
        BizSeaPoolMapper poolMapper = mock(BizSeaPoolMapper.class);
        BizSeaPool available = new BizSeaPool();
        available.setId(1L);
        available.setPoolId(10L);
        available.setStatus("available");
        when(poolMapper.selectById(1L)).thenReturn(available);
        SeaConfigService configService = mock(SeaConfigService.class);
        when(configService.hasPoolPerm(any(), any(), any())).thenReturn(false);
        SeaService svc = newSeaService(poolMapper, configService);
        BusinessException ex = assertThrows(BusinessException.class, () -> svc.deletePool(1L));
        assertEquals(403, ex.getCode());
        assertEquals("资源不存在或无权访问", ex.getMessage());
    }

    // ===== 删除一致性(2026-10-18): 公海管理删除是池行+客户的唯一成对删除路径 =====

    /** 负向: 客户有票款/在途审批(customerService.assertDeletable 拒绝) → 池行与客户都不得删除 */
    @Test
    void deletePool_customerNotDeletable_keepsPoolAndCustomer() {
        BizSeaPoolMapper poolMapper = mock(BizSeaPoolMapper.class);
        BizSeaPool available = new BizSeaPool();
        available.setId(1L);
        available.setPoolId(10L);
        available.setCustomerId(500L);
        available.setStatus("available");
        when(poolMapper.selectById(1L)).thenReturn(available);

        BizSeaConfig enabled = new BizSeaConfig();
        enabled.setId(10L);
        SeaConfigService configService = mock(SeaConfigService.class);
        when(configService.hasPoolPerm(any(), any(), any())).thenReturn(true);
        when(configService.listVisible()).thenReturn(List.of(enabled));

        CustomerService customerService = mock(CustomerService.class);
        doThrow(new BusinessException("该客户有 1 笔开票,不允许删除"))
                .when(customerService).assertDeletable(500L);
        BizCustomerMapper custMapper = customerMapper();
        SeaService svc = new SeaService(poolMapper, mock(BizSeaConfigMapper.class), custMapper,
                mock(SysUserMapper.class), mock(SysDeptMapper.class), configService, customerService,
                mock(com.aigicrm.module.customer.service.CustomerEventService.class));

        assertThrows(BusinessException.class, () -> svc.deletePool(1L));
        verify(custMapper, never()).deleteById(org.mockito.ArgumentMatchers.anyLong());
        verify(poolMapper, never()).delete(any());
    }

    /** 正向: available 且客户可删 → 先条件结束池行, 再走 CustomerService 统一删除(分享/提醒/快照) */
    @Test
    void deletePool_availableCustomer_endsPoolThenUnifiedCustomerDelete() {
        BizSeaPoolMapper poolMapper = mock(BizSeaPoolMapper.class);
        BizSeaPool available = new BizSeaPool();
        available.setId(1L);
        available.setPoolId(10L);
        available.setCustomerId(500L);
        available.setStatus("available");
        when(poolMapper.selectById(1L)).thenReturn(available);
        when(poolMapper.delete(any())).thenReturn(1);

        BizSeaConfig enabled = new BizSeaConfig();
        enabled.setId(10L);
        SeaConfigService configService = mock(SeaConfigService.class);
        when(configService.hasPoolPerm(any(), any(), any())).thenReturn(true);
        when(configService.listVisible()).thenReturn(List.of(enabled));

        BizCustomerMapper custMapper = customerMapper();
        CustomerService customerService = mock(CustomerService.class);
        SeaService svc = new SeaService(poolMapper, mock(BizSeaConfigMapper.class), custMapper,
                mock(SysUserMapper.class), mock(SysDeptMapper.class), configService, customerService,
                mock(com.aigicrm.module.customer.service.CustomerEventService.class));

        svc.deletePool(1L);

        // 池行条件删除(status=available) 先于统一客户删除; 客户删除的唯一写入口是 CustomerService
        ArgumentCaptor<LambdaQueryWrapper<BizSeaPool>> cap = ArgumentCaptor.forClass((Class) LambdaQueryWrapper.class);
        verify(poolMapper).delete(cap.capture());
        assertTrue(cap.getValue().getSqlSegment().contains("status"), "池行删除必须带状态条件: " + cap.getValue().getSqlSegment());
        assertTrue(cap.getValue().getParamNameValuePairs().containsValue("available"));
        verify(customerService).deleteFromSeaPool(500L);
        verify(custMapper, never()).deleteById(org.mockito.ArgumentMatchers.anyLong());
    }

    // ===== completeClaim 捞取重置口径（2026-10-08 需求对齐 P1 修复） =====

    @Test
    void completeClaim_resetsProtectionFromConfigAndClearsExtension() {
        // 捞取=归新负责人重新起算:①天数走 sys_config(原硬编码360/180,管理员改配置不生效);
        // ②清零 approvedExtendDays(原残留延期在下次开票重算时叠加,公海回收被架空);
        // ③显式置空 lastInvoiceDate(updateById 的 NOT_NULL 策略不写 null,必须 wrapper set)
        SecurityUser admin = new SecurityUser();
        admin.setUserId(7L);
        setCurrentUser(admin);

        BizSeaPool pool = new BizSeaPool();
        pool.setId(100L);
        pool.setCustomerId(500L);
        pool.setStatus("pending_approval");
        BizSeaPoolMapper poolMapper = mock(BizSeaPoolMapper.class);
        when(poolMapper.selectOne(any())).thenReturn(pool);

        BizCustomer customer = new BizCustomer();
        customer.setId(500L);
        customer.setApprovedExtendDays(360); // 原负责人任内审批的延期(残留源)
        customer.setLastInvoiceDate(java.time.LocalDate.now().minusDays(200));
        BizCustomerMapper custMapper = mock(BizCustomerMapper.class);
        when(custMapper.selectById(500L)).thenReturn(customer);

        com.aigicrm.module.system.service.SysConfigService sysConfig =
                mock(com.aigicrm.module.system.service.SysConfigService.class);
        when(sysConfig.getValue("customer.protection.days")).thenReturn("180"); // 管理员改过配置
        when(sysConfig.getValue("customer.adjust.days")).thenReturn("90");

        // 【2026-11-02 裁决B 收敛】completeClaim 经 CustomerService.applyClaimReset 真公式重置
        // (捞取线=捞取日+adjust.days), 注入 spy 包裹的真实例: 公式走真逻辑, removeAllShares/
        // cleanPendingReminders 仍可 verify(末尾两断言依赖)
        CustomerService customerService = org.mockito.Mockito.spy(com.aigicrm.module.customer.service.support.CustomerServiceFixture.create(
                custMapper,
                null,
                mock(com.aigicrm.module.customer.mapper.BizCustomerLogMapper.class),
                mock(com.aigicrm.module.customer.mapper.BizInvoiceMapper.class),
                mock(com.aigicrm.module.customer.mapper.BizCustomerShareMapper.class),
                mock(com.aigicrm.module.customer.mapper.BizCustomerIndicatorMapper.class),
                mock(com.aigicrm.module.customer.mapper.BizContactMapper.class),
                mock(com.aigicrm.module.customer.mapper.BizPaymentMapper.class),
                mock(com.aigicrm.module.customer.mapper.BizCustomerStageAmountMapper.class),
                mock(BizSeaPoolMapper.class),
                mock(SysUserMapper.class), mock(SysDeptMapper.class),
                mock(com.aigicrm.module.reminder.mapper.BizReminderMapper.class),
                mock(org.springframework.jdbc.core.JdbcTemplate.class),
                sysConfig,
                mock(com.aigicrm.common.scope.OrgScopeResolver.class),
                mock(com.aigicrm.common.engine.CustomerAccessService.class),
                mock(com.aigicrm.module.system.service.RolePermScopeService.class),
                mock(com.aigicrm.module.approval.mapper.BizApprovalMapper.class),
                mock(com.aigicrm.module.system.mapper.SysLogMapper.class),
                mock(com.aigicrm.module.customer.service.CustomerEventService.class)));
        SeaService svc = new SeaService(poolMapper, mock(BizSeaConfigMapper.class), custMapper,
                mock(SysUserMapper.class), mock(SysDeptMapper.class), mock(SeaConfigService.class),
                customerService,
                mock(com.aigicrm.module.customer.service.CustomerEventService.class));

        svc.completeClaim(500L, 7L);

        java.time.LocalDate today = java.time.LocalDate.now();
        ArgumentCaptor<BizCustomer> cap = ArgumentCaptor.forClass(BizCustomer.class);
        verify(custMapper).updateById(cap.capture());
        BizCustomer saved = cap.getValue();
        assertEquals(7L, saved.getOwnerId());
        assertEquals(today, saved.getClaimDate(), "捞取日期=当天(裁决B, 独立字段)");
        org.junit.jupiter.api.Assertions.assertNull(saved.getRegisterDate(), "注册日不再被捞取覆写(裁决B, 本用例未设注册日应保持空)");
        assertEquals(today.plusDays(90), saved.getExpireDate(), "到期日=捞取日+adjust.days(90, 裁决B短保护)");
        assertEquals(today.plusDays(90), saved.getAdjustDate(), "捞取到期日=捞取日+adjust.days(90, 裁决C)");
        assertEquals(java.lang.Integer.valueOf(0), saved.getApprovedExtendDays(), "捞取必须清零历史延期,防叠加架空公海回收");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.Wrapper<BizCustomer>> wcap =
                ArgumentCaptor.forClass(com.baomidou.mybatisplus.core.conditions.Wrapper.class);
        verify(custMapper).update(isNull(), wcap.capture());
        com.baomidou.mybatisplus.core.conditions.AbstractWrapper<BizCustomer, ?, ?> w =
                (com.baomidou.mybatisplus.core.conditions.AbstractWrapper<BizCustomer, ?, ?>) wcap.getValue();
        assertTrue(w.getSqlSet().contains("last_invoice_date"),
                "必须显式 set last_invoice_date(开票推导基准随新周期重置): " + w.getSqlSet());
        assertTrue(w.getParamNameValuePairs().containsValue(null), "last_invoice_date 应置 null");
        verify(customerService).removeAllShares(500L);
        // 【体检 P1 2026-10-12】INV-05 四路径全量口径: 捞取完成同样清全部类型 pending 提醒
        verify(customerService).cleanPendingReminders(500L);
    }

    @Test
    void completeClaim_rejectsWhenPoolClaimedByAnotherUser() {
        // 【B2 加固 2026-10-21·backend-customer 域移交】completeClaim 按 customerId+pending_approval
        // 定位池行后原样覆写 claimUserId——若行已被他人重新认领(锁超时释放后他人接管), 审批通过
        // 会把客户判给错误的人。守卫: 行上申请人非空且≠审批人 → 抛错回滚, 不写池不写客户。
        BizSeaPool pool = new BizSeaPool();
        pool.setId(100L);
        pool.setCustomerId(500L);
        pool.setStatus("pending_approval");
        pool.setClaimUserId(8L); // 池行现属申请人 8, 而本审批申请人是 7
        BizSeaPoolMapper poolMapper = mock(BizSeaPoolMapper.class);
        when(poolMapper.selectOne(any())).thenReturn(pool);
        BizCustomerMapper custMapper = mock(BizCustomerMapper.class);
        SeaService svc = new SeaService(poolMapper, mock(BizSeaConfigMapper.class), custMapper,
                mock(SysUserMapper.class), mock(SysDeptMapper.class), mock(SeaConfigService.class),
                mock(CustomerService.class), mock(com.aigicrm.module.customer.service.CustomerEventService.class));

        BusinessException ex = assertThrows(BusinessException.class, () -> svc.completeClaim(500L, 7L));
        assertTrue(String.valueOf(ex.getMessage()).contains("已被他人申请"), "报错须指明认领冲突: " + ex.getMessage());
        verify(poolMapper, never()).updateById(any(BizSeaPool.class));
        verify(custMapper, never()).updateById(any(BizCustomer.class));
        verify(custMapper, never()).update(any(), any());
    }

    @Test
    void completeClaim_claimedEventOperator_isApplicantNotApprover() {
        // 【BUG-20261205-030 Owner 裁决 2026-12-05】生命线「捞取」事件的操作人记申请人(新负责人), 不记审批人。
        // 延期/转移记的是审批人, 这条是明确不同的选择, 所以申请人(8)与当前登录的审批人(7)故意取不同的 id。
        SecurityUser approver = new SecurityUser();
        approver.setUserId(7L);
        setCurrentUser(approver);

        BizSeaPool pool = new BizSeaPool();
        pool.setId(100L);
        pool.setCustomerId(500L);
        pool.setStatus("pending_approval");
        pool.setClaimUserId(8L);
        BizSeaPoolMapper poolMapper = mock(BizSeaPoolMapper.class);
        when(poolMapper.selectOne(any())).thenReturn(pool);
        BizCustomerMapper custMapper = mock(BizCustomerMapper.class);
        when(custMapper.selectById(500L)).thenReturn(new BizCustomer());
        com.aigicrm.module.customer.service.CustomerEventService eventService =
                mock(com.aigicrm.module.customer.service.CustomerEventService.class);
        SeaService svc = new SeaService(poolMapper, mock(BizSeaConfigMapper.class), custMapper,
                mock(SysUserMapper.class), mock(SysDeptMapper.class), mock(SeaConfigService.class),
                mock(CustomerService.class), eventService);

        svc.completeClaim(500L, 8L);

        ArgumentCaptor<Long> operator = ArgumentCaptor.forClass(Long.class);
        verify(eventService).record(org.mockito.ArgumentMatchers.eq(500L),
                org.mockito.ArgumentMatchers.eq(com.aigicrm.module.customer.service.CustomerEventService.TYPE_CLAIMED),
                any(), any(), any(), any(), operator.capture());
        assertEquals(8L, operator.getValue(), "捞取事件操作人=申请人(新负责人), 不是审批人");
    }

    // ===== releaseClaimLock 捞取锁释放（BUG-20261205-029） =====

    @Test
    void releaseClaimLock_setsClaimFieldsNullExplicitly_andOnlyTouchesPendingRow() {
        // 审批驳回与锁超时任务都经这里释放。认领字段必须作为 SET 项发往数据库: updateById 默认跳过
        // null 字段, 原先"set null + updateById"在 mock 单测里实体字段看着已清, 库里却一直残留上一位
        // 认领人。所以这条用例钉的是发往数据库的 SET 片段与绑定值, 不是实体对象上的字段值。
        BizSeaPoolMapper poolMapper = mock(BizSeaPoolMapper.class);
        SeaService svc = new SeaService(poolMapper, mock(BizSeaConfigMapper.class), mock(BizCustomerMapper.class),
                mock(SysUserMapper.class), mock(SysDeptMapper.class), mock(SeaConfigService.class),
                mock(CustomerService.class), mock(com.aigicrm.module.customer.service.CustomerEventService.class));
        when(poolMapper.update(isNull(), any())).thenReturn(1);

        assertEquals(1, svc.releaseClaimLock(100L));

        verify(poolMapper, never()).updateById(any(BizSeaPool.class));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.Wrapper<BizSeaPool>> wcap =
                ArgumentCaptor.forClass(com.baomidou.mybatisplus.core.conditions.Wrapper.class);
        verify(poolMapper).update(isNull(), wcap.capture());
        com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<BizSeaPool> w =
                (com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<BizSeaPool>) wcap.getValue();
        String sqlSet = w.getSqlSet();
        assertTrue(sqlSet.contains("status="), "释放必须写回状态: " + sqlSet);
        assertTrue(sqlSet.contains("claim_user_id="), "必须显式 SET claim_user_id: " + sqlSet);
        assertTrue(sqlSet.contains("claim_date="), "必须显式 SET claim_date: " + sqlSet);
        java.util.Collection<Object> params = w.getParamNameValuePairs().values();
        assertTrue(params.contains("available"), "状态应置 available: " + params);
        // 三个 SET 里只有两个认领字段的值是 null(状态值、行 id、状态条件都非空)
        assertEquals(2, params.stream().filter(java.util.Objects::isNull).count(),
                "claim_user_id / claim_date 的 SET 值应为 null: " + params);
        // 只释放审批中的行: 并发下已被人捞走(claimed)的行不会被冲回 available
        assertTrue(w.getSqlSegment().contains("status"), "WHERE 条件必须限定 status: " + w.getSqlSegment());
        assertTrue(params.contains("pending_approval"), "status 条件必须是 pending_approval: " + params);
        assertTrue(params.contains(100L), "条件必须限定池行 id: " + params);
    }

    /**
     * 【DEPENDENCY-CI-SCAN-DELTA-20261216】公海导入读到「压缩包里带重名条目」的文件：拒掉、回一句说人话的提示、
     * 一行都不建。客户导入的同一条路在完整环境里钉着（CustomerControllerFullEnvIT），这条是服务层的。
     * 换库之前（POI 4.1.2）这种文件照读不误，所以这条在换库之前的代码上是红的。
     */
    @Test
    void importToSea_withAWorkbookWithDuplicateEntries_isRefused_andCreatesNothing() throws Exception {
        SecurityUser user = new SecurityUser();
        user.setUserId(7L);
        user.setOfficeId(4L);
        setCurrentUser(user);
        // 导入人所在办事处（4）路由到池 10，并且有这个池的导入权限——这两道都过了才轮到读文件
        BizSeaConfig routed = new BizSeaConfig();
        routed.setId(10L);
        routed.setStatus(1);
        routed.setRegionIds("4");
        BizSeaConfigMapper configMapper = mock(BizSeaConfigMapper.class);
        when(configMapper.selectList(any())).thenReturn(List.of(routed));
        BizSeaPoolMapper poolMapper = mock(BizSeaPoolMapper.class);
        CustomerService customerService = mock(CustomerService.class);
        SeaConfigService configService = mock(SeaConfigService.class);
        when(configService.hasPoolPerm(10L, SeaConfigService.PERM_IMPORT, user)).thenReturn(true);
        SeaService svc = new SeaService(poolMapper, configMapper, mock(BizCustomerMapper.class),
                mock(SysUserMapper.class), mock(SysDeptMapper.class), configService, customerService,
                mock(com.aigicrm.module.customer.service.CustomerEventService.class));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> svc.importToSea(new MockMultipartFile("file", "海.xlsx", "application/octet-stream",
                        ZipPoison.duplicatingFirstEntry(oneRowWorkbook("公海导入-重名条目")))));

        assertEquals(ImportGuard.UNREADABLE_MESSAGE, ex.getMessage());
        verify(customerService, never()).create(any(BizCustomer.class));
        verify(poolMapper, never()).insert(any(BizSeaPool.class));
    }

    /** 一份只有一个客户的导入文件：表头取导入模型上的名字 */
    private static byte[] oneRowWorkbook(String customerName) {
        CustomerImportDTO row = new CustomerImportDTO();
        row.setCustomerName(customerName);
        row.setIndustry("冶金");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        FastExcel.write(out).head(CustomerImportDTO.class).sheet("客户列表").doWrite(List.of(row));
        return out.toByteArray();
    }

    // ==================== 【SEA-ARCHIVED-REFUSE-DELTA-20261216 · DEC-AIGICRM-030】addToSea 是进公海的唯一口子 ====================

    /** 归档客户不入公海：抛那句提示，池表没写、客户状态没动（放在「已有池行就把状态改成公海」那段之前，连那段也不碰归档客户） */
    @Test
    void addToSea_refusesAnArchivedCustomer_andWritesNothing() {
        BizCustomerMapper custMapper = customerMapper();
        BizCustomer archived = new BizCustomer();
        archived.setId(500L);
        archived.setCustomerName("测试客户");
        archived.setOfficeId(4L);
        archived.setStatus("archived");
        when(custMapper.selectById(500L)).thenReturn(archived);
        BizSeaPoolMapper poolMapper = mock(BizSeaPoolMapper.class);
        BizSeaConfigMapper configMapper = mock(BizSeaConfigMapper.class);
        // 池是配好的：拒绝只能是因为归档（和下面那条对照用例只差客户状态）
        BizSeaConfig officePool = new BizSeaConfig();
        officePool.setId(10L);
        officePool.setStatus(1);
        officePool.setRegionIds("4");
        when(configMapper.selectList(any())).thenReturn(List.of(officePool));
        CustomerService customerService = mock(CustomerService.class);
        SeaService seaService = new SeaService(poolMapper, configMapper, custMapper,
                mock(SysUserMapper.class), mock(SysDeptMapper.class),
                mock(SeaConfigService.class), customerService,
                mock(com.aigicrm.module.customer.service.CustomerEventService.class));

        BusinessException ex = assertThrows(BusinessException.class, () -> seaService.addToSea(500L, "放弃客户"));

        assertEquals(400, ex.getCode());
        assertEquals("归档客户不入公海，请先恢复", ex.getMessage());
        verify(poolMapper, never()).insert(any(BizSeaPool.class));
        verify(custMapper, never()).updateById(any(BizCustomer.class));
        verify(customerService, never()).removeAllShares(anyLong());
    }

    /** 对照：同一个客户、同一个池，没归档就照旧入池、状态改成公海 */
    @Test
    void addToSea_stillTakesTheSameCustomerWhenItIsNotArchived() {
        BizCustomerMapper custMapper = customerMapper();
        BizSeaPoolMapper poolMapper = mock(BizSeaPoolMapper.class);
        BizSeaConfigMapper configMapper = mock(BizSeaConfigMapper.class);
        BizSeaConfig officePool = new BizSeaConfig();
        officePool.setId(10L);
        officePool.setStatus(1);
        officePool.setRegionIds("4");
        when(configMapper.selectList(any())).thenReturn(List.of(officePool));
        CustomerService customerService = mock(CustomerService.class);
        SeaService seaService = seaServiceWithPoolForOffice4(poolMapper, configMapper, custMapper, customerService);

        seaService.addToSea(500L, "放弃客户");

        ArgumentCaptor<BizSeaPool> pool = ArgumentCaptor.forClass(BizSeaPool.class);
        verify(poolMapper).insert(pool.capture());
        assertEquals(500L, pool.getValue().getCustomerId());
        assertEquals("放弃客户", pool.getValue().getEnterReason());
        ArgumentCaptor<BizCustomer> updated = ArgumentCaptor.forClass(BizCustomer.class);
        verify(custMapper).updateById(updated.capture());
        assertEquals("sea", updated.getValue().getStatus());
    }

    private SeaService seaServiceWithPoolForOffice4(BizSeaPoolMapper poolMapper, BizSeaConfigMapper configMapper,
                                                     BizCustomerMapper custMapper, CustomerService customerService) {
        return new SeaService(poolMapper, configMapper, custMapper,
                mock(SysUserMapper.class), mock(SysDeptMapper.class),
                mock(SeaConfigService.class), customerService,
                mock(com.aigicrm.module.customer.service.CustomerEventService.class));
    }
}
