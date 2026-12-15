package com.aigicrm.module.system.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisMapperBuilderAssistant;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.aigicrm.common.BusinessException;
import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.customer.mapper.BizCustomerMapper;
import com.aigicrm.module.customer.mapper.BizCustomerShareMapper;
import com.aigicrm.module.sea.service.SeaService;
import com.aigicrm.module.system.entity.SysDept;
import com.aigicrm.module.system.entity.SysRole;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.mapper.SysRoleMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.module.system.mapper.SysUserOrgMapper;
import com.aigicrm.module.system.mapper.SysUserRoleMapper;
import com.aigicrm.security.JwtTokenProvider;
import com.aigicrm.security.PermissionCacheService;
import com.aigicrm.security.SecurityAuditService;
import com.aigicrm.security.SecurityUser;
import com.aigicrm.security.SecurityUtils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 【PERSON-PICKER-DELTA-20261208】人员表新增「账号类型」后的两条规则，和一条补上的校验：
 * <ul>
 *   <li>账号类型（normal / service）只有管理员能定、能改；不是管理员的，前端传了也当没传；</li>
 *   <li>直接上级不能是自己，也不能绕一圈回到自己——此前 update 没有任何校验，
 *       而选人组件的「我的下属」正是按 manager_id 取下级，环会让两个人互为下级。</li>
 * </ul>
 */
class SysUserAccountKindAndManagerGuardTest {

    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final SysUserRoleMapper userRoleMapper = mock(SysUserRoleMapper.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final SysConfigService configService = mock(SysConfigService.class);
    private final BizCustomerMapper customerMapper = mock(BizCustomerMapper.class);
    private final BizCustomerShareMapper shareMapper = mock(BizCustomerShareMapper.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final SysRoleMapper roleMapper = mock(SysRoleMapper.class);
    private final SeaService seaService = mock(SeaService.class);
    private final SysDeptMapper deptMapper = mock(SysDeptMapper.class);
    private final SysUserOrgMapper userOrgMapper = mock(SysUserOrgMapper.class);
    private final PermissionCacheService permissionCacheService = mock(PermissionCacheService.class);
    private final JwtTokenProvider jwtTokenProvider = mock(JwtTokenProvider.class);
    private final OrgScopeResolver scopeResolver = mock(OrgScopeResolver.class);
    private final SecurityAuditService securityAudit = mock(SecurityAuditService.class);
    private final com.aigicrm.module.common.service.FormDraftService formDraftService =
            mock(com.aigicrm.module.common.service.FormDraftService.class);

    private SysUserService service;

    @BeforeAll
    static void initTableInfo() {
        // create 里的用户名唯一性查询用了 Lambda 条件构造器，需要实体的列映射先登记
        MybatisMapperBuilderAssistant assistant =
                new MybatisMapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, SysUser.class);
    }

    @BeforeEach
    void setUp() {
        service = new SysUserService(userMapper, userRoleMapper, passwordEncoder, configService,
                customerMapper, shareMapper, jdbc, roleMapper, seaService, deptMapper, userOrgMapper,
                permissionCacheService, jwtTokenProvider, scopeResolver, securityAudit, formDraftService);
    }

    // ------------------------------------------------------------------ 账号类型

    @Test
    void createByNonAdminIgnoresARequestedServiceFlag() {
        SysUser payload = newPayload();
        payload.setAccountKind(SysUser.ACCOUNT_KIND_SERVICE);

        createAs(false, payload);

        assertNull(inserted().getAccountKind(),
                "不是管理员就不能建服务账号：传了 service 也当没传（落库默认 normal）");
    }

    @Test
    void createByAdminMayMarkAServiceAccount() {
        SysUser payload = newPayload();
        payload.setAccountKind(SysUser.ACCOUNT_KIND_SERVICE);

        createAs(true, payload);

        assertEquals(SysUser.ACCOUNT_KIND_SERVICE, inserted().getAccountKind(), "管理员可以建服务账号");
    }

    @Test
    void createTreatsUnknownAccountKindAsNormal() {
        SysUser payload = newPayload();
        payload.setAccountKind("robot");

        createAs(true, payload);

        assertNull(inserted().getAccountKind(), "不认识的取值不落库，按默认的普通账号");
    }

    @Test
    void updateKeepsAccountKindWhenCallerIsNotAdmin() {
        SysUser existing = existing(1L);
        existing.setAccountKind(SysUser.ACCOUNT_KIND_NORMAL);
        when(userMapper.selectById(1L)).thenReturn(existing);
        SysUser change = changeOf(1L);
        change.setAccountKind(SysUser.ACCOUNT_KIND_SERVICE);

        service.update(change);

        assertEquals(SysUser.ACCOUNT_KIND_NORMAL, updated().getAccountKind(),
                "不是管理员改不了账号类型：传了 service 也保持原值");
    }

    @Test
    void updateLetsAdminChangeAccountKindBothWays() {
        SysUser existing = existing(1L);
        existing.setAccountKind(SysUser.ACCOUNT_KIND_NORMAL);
        when(userMapper.selectById(1L)).thenReturn(existing);
        SysUser change = changeOf(1L);
        change.setAccountKind(SysUser.ACCOUNT_KIND_SERVICE);

        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(true);
            service.update(change);
        }

        assertEquals(SysUser.ACCOUNT_KIND_SERVICE, updated().getAccountKind(), "管理员能把普通账号改成服务账号");
    }

    @Test
    void updateKeepsAccountKindWhenNothingIsPassed() {
        SysUser existing = existing(1L);
        existing.setAccountKind(SysUser.ACCOUNT_KIND_SERVICE);
        when(userMapper.selectById(1L)).thenReturn(existing);

        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(true);
            service.update(changeOf(1L));
        }

        assertEquals(SysUser.ACCOUNT_KIND_SERVICE, updated().getAccountKind(), "没传账号类型就保持原值");
    }

    // ------------------------------------------------------------------ 直接上级

    @Test
    void updateRejectsOneselfAsManager() {
        when(userMapper.selectById(1L)).thenReturn(existing(1L));
        SysUser change = changeOf(1L);
        change.setManagerId(1L);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.update(change));

        assertEquals("直接上级不能是自己", ex.getMessage());
        verify(userMapper, never()).updateById(any(SysUser.class));
    }

    @Test
    void updateRejectsACircularReportingChain() {
        when(userMapper.selectById(1L)).thenReturn(existing(1L));
        // 2 的上级是 1：把 1 的上级设成 2，两个人就互为下级
        when(jdbc.queryForList(anyString(), eq(Long.class), eq(2L))).thenReturn(List.of(1L));
        SysUser change = changeOf(1L);
        change.setManagerId(2L);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.update(change));

        assertEquals("直接上级不能形成循环汇报", ex.getMessage());
        verify(userMapper, never()).updateById(any(SysUser.class));
    }

    @Test
    void updateRejectsALongerCircularChain() {
        when(userMapper.selectById(1L)).thenReturn(existing(1L));
        when(jdbc.queryForList(anyString(), eq(Long.class), eq(2L))).thenReturn(List.of(3L));
        when(jdbc.queryForList(anyString(), eq(Long.class), eq(3L))).thenReturn(List.of(1L));
        SysUser change = changeOf(1L);
        change.setManagerId(2L);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.update(change));

        assertEquals("直接上级不能形成循环汇报", ex.getMessage());
        verify(userMapper, never()).updateById(any(SysUser.class));
    }

    @Test
    void updateAcceptsAnOrdinaryManager() {
        when(userMapper.selectById(1L)).thenReturn(existing(1L));
        when(jdbc.queryForList(anyString(), eq(Long.class), eq(2L))).thenReturn(List.of(3L));
        when(jdbc.queryForList(anyString(), eq(Long.class), eq(3L))).thenReturn(List.of());
        SysUser change = changeOf(1L);
        change.setManagerId(2L);

        assertDoesNotThrow(() -> service.update(change));

        assertEquals(2L, updated().getManagerId());
    }

    @Test
    void updateStillAcceptsAManagerWhoseChainIsNotKnown() {
        // 单元测试里查不到上级链（库里没有这个上级）时不断言成环：交给落库后的数据说话
        when(userMapper.selectById(1L)).thenReturn(existing(1L));
        SysUser change = changeOf(1L);
        change.setManagerId(2L);

        assertDoesNotThrow(() -> service.update(change));
        assertEquals(2L, updated().getManagerId());
    }

    // ------------------------------------------------------------------ 夹具

    private SysUser existing(Long id) {
        SysUser u = new SysUser();
        u.setId(id);
        u.setUsername("it-user");
        return u;
    }

    private SysUser changeOf(Long id) {
        SysUser u = new SysUser();
        u.setId(id);
        u.setDataScopeOverride("self");
        return u;
    }

    private SysUser newPayload() {
        SysUser u = new SysUser();
        u.setUsername("it-new");
        u.setRealName("测试用户");
        u.setPhone("13800000000");
        u.setDataScopeOverride("self");
        u.setDeptId(100L);
        u.setOfficeId(100L);
        u.setRoleId(11L);
        return u;
    }

    /** 以管理员或普通用户的身份走一遍 create（照 SysUserOrgBoundaryTest 里「用户管理档位」那条的打桩） */
    private void createAs(boolean admin, SysUser payload) {
        when(roleMapper.selectById(11L)).thenReturn(role(11L));
        when(deptMapper.selectById(100L)).thenReturn(dept(100L, 1L));
        // 【PERM-CODE-TIER-DELTA-20261215】非管理员建人按「用户管理」档位的部门范围判: 这里给「部门 100」
        com.aigicrm.common.scope.ScopeDecision dept100 = new com.aigicrm.common.scope.ScopeDecision();
        dept100.setVisibleDeptIds(List.of(100L));
        dept100.setVisibleUserIds(List.of());
        when(scopeResolver.resolveScope(any())).thenReturn(dept100);
        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(admin);
            sec.when(() -> SecurityUtils.hasAuthority(anyString())).thenReturn(admin);
            sec.when(SecurityUtils::getCurrentUser).thenReturn(caller());
            sec.when(SecurityUtils::getCurrentManagedOrgIds).thenReturn(List.of());
            sec.when(SecurityUtils::getCurrentDataScope).thenReturn("self");

            assertDoesNotThrow(() -> service.create(payload));
        }
    }

    private SysUser inserted() {
        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userMapper).insert(captor.capture());
        return captor.getValue();
    }

    private SysUser updated() {
        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userMapper).updateById(captor.capture());
        return captor.getValue();
    }

    private SecurityUser caller() {
        SecurityUser user = new SecurityUser();
        user.setUserId(7L);
        user.setDeptId(100L);
        user.setDataScope("self");
        user.setPermissions(Set.of());
        return user;
    }

    private SysDept dept(Long id, Long groupId) {
        SysDept dept = new SysDept();
        dept.setId(id);
        dept.setGroupId(groupId);
        return dept;
    }

    private SysRole role(Long id) {
        SysRole role = new SysRole();
        role.setId(id);
        role.setRoleCode("sales");
        role.setDataScope("self");
        return role;
    }
}
