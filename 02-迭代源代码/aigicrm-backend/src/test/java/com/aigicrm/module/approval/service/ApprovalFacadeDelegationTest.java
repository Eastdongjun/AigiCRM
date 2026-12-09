package com.aigicrm.module.approval.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.aigicrm.common.BusinessException;
import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.approval.entity.BizApproval;
import com.aigicrm.module.approval.entity.BizApprovalNode;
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
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 【2026-12-09 拆分】审批门面上三个只读入口的委托测试。
 *
 * <p>门面把实现搬给了协作类，每个公开入口只剩一行委托。提交、通过、驳回、转交、统计的委托本来就有用例经门面走过；
 * 下面三个只读入口没有（变异自证时把 hasPendingStorageApply 的委托取反，105 条用例无一变红）：</p>
 * <ul>
 *   <li>page：只有真库用例经接口走到它；</li>
 *   <li>detail：此前只有读源码文本的钉，没有按行为断言的用例；</li>
 *   <li>hasPendingStorageApply：唯一的调用方（文件模块的申请信息接口）在测试里把整个服务 mock 掉了。</li>
 * </ul>
 * <p>这里经门面调用，断言它们确实把事情交给了查询、结果与查询一致；详情的可见性守卫顺便按行为钉一次。</p>
 */
class ApprovalFacadeDelegationTest {

    @BeforeAll
    static void initMybatisPlusTableInfo() {
        // 单测环境无 Spring 容器：手动初始化 MyBatis-Plus 的 lambda 缓存（条件构造器要用），与 ApprovalServiceTest 同款
        for (Class<?> entity : List.of(BizApproval.class, BizApprovalNode.class)) {
            TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), entity);
        }
    }

    private BizApprovalMapper approvalMapper;
    private BizApprovalNodeMapper approvalNodeMapper;
    private OrgScopeResolver scopeResolver;
    private ApprovalService facade;

    @BeforeEach
    void setUp() {
        // 别的用例可能留下登录身份；详情的可见性回退会读当前用户，这里从「没有登录身份」开始
        SecurityContextHolder.clearContext();
        approvalMapper = mock(BizApprovalMapper.class);
        approvalNodeMapper = mock(BizApprovalNodeMapper.class);
        scopeResolver = mock(OrgScopeResolver.class);
        facade = new ApprovalService(
                mock(BizApprovalConfigMapper.class),
                approvalMapper,
                approvalNodeMapper,
                mock(BizApprovalFlowMapper.class),
                mock(BizCustomerMapper.class),
                mock(SysUserMapper.class),
                mock(SysUserRoleMapper.class),
                mock(SysDeptMapper.class),
                mock(BizSeaPoolMapper.class),
                mock(SeaService.class),
                scopeResolver,
                mock(SeaConfigService.class),
                mock(com.aigicrm.common.engine.CustomerAccessService.class),
                mock(SysUserService.class),
                mock(com.aigicrm.module.customer.service.CustomerService.class),
                mock(com.aigicrm.module.customer.service.CustomerEventService.class),
                mock(ApprovalConfigService.class),
                mock(com.aigicrm.module.system.service.SysConfigService.class),
                mock(org.springframework.jdbc.core.JdbcTemplate.class),
                mock(com.aigicrm.security.SecurityAuditService.class));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void page_delegatesToTheQueryAndReturnsItsPage() {
        Page<BizApproval> queried = new Page<>(2, 20);
        queried.setRecords(List.of(approval(5L, 8L)));
        when(approvalMapper.selectPage(any(), any())).thenReturn(queried);

        IPage<BizApproval> returned = facade.page(2, 20, "mine", null, null, 8L, null);

        assertSame(queried, returned, "门面必须把查询的结果原样交回去");
        assertEquals(1, returned.getRecords().size());
        verify(approvalMapper, times(1)).selectPage(any(), any());
    }

    @Test
    void detail_isVisibleToTheApplicant() {
        BizApproval approval = approval(5L, 8L);
        when(approvalMapper.selectById(5L)).thenReturn(approval);

        Map<String, Object> detail = facade.detail(5L, 8L);

        assertSame(approval, detail.get("approval"), "详情里的审批主记录必须就是查到的那一条");
        assertTrue(((List<?>) detail.get("nodes")).isEmpty(), "没有节点时给空列表");
        assertEquals(Boolean.FALSE, detail.get("currentApprover"), "没有待我审批的节点");
        verify(scopeResolver, never()).resolveModuleUsers(any(), any());
    }

    @Test
    void detail_isRejectedForSomebodyWhoIsNeitherApplicantNorApprover() {
        when(approvalMapper.selectById(5L)).thenReturn(approval(5L, 8L));
        when(approvalNodeMapper.selectCount(any())).thenReturn(0L); // 不是这张单的审批人
        when(scopeResolver.resolveModuleUsers(any(), any())).thenReturn(List.of(9L)); // 数据范围里也看不到申请人

        BusinessException ex = assertThrows(BusinessException.class, () -> facade.detail(5L, 7L));

        assertEquals("资源不存在或无权访问", ex.getMessage(), "申请人、审批人、数据范围三样都不沾的必须拒绝，且文案与「单据不存在」相同");
    }

    @Test
    void hasPendingStorageApply_reportsWhatTheQueryFinds() {
        when(approvalMapper.selectCount(any())).thenReturn(1L);
        assertTrue(facade.hasPendingStorageApply(8L), "有一张在途存储申请时应为 true");

        when(approvalMapper.selectCount(any())).thenReturn(0L);
        assertFalse(facade.hasPendingStorageApply(8L), "没有在途存储申请时应为 false");
        verify(approvalMapper, times(2)).selectCount(any());

        assertFalse(facade.hasPendingStorageApply(null), "申请人为空时直接 false，不查库");
        verify(approvalMapper, times(2)).selectCount(any());
    }

    private static BizApproval approval(Long id, Long applicantId) {
        BizApproval approval = new BizApproval();
        approval.setId(id);
        approval.setApplicantId(applicantId);
        approval.setApprovalType("storage");
        approval.setStatus("reviewing");
        return approval;
    }
}
