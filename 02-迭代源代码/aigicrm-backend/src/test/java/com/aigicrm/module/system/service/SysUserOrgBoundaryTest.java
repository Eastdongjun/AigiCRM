package com.aigicrm.module.system.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.common.scope.ScopeDecision;
import com.aigicrm.common.scope.ScopeRequest;
import com.aigicrm.module.common.service.FormDraftService;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 【P0 2026-10-17 用户创建/更新越界 → PERM-CODE-TIER-DELTA-20261215】回归钉：
 * 非 admin 建人/改人时，目标 deptId/officeId/orgId（前端不传 orgId，随部门重算）必须在调用人
 * 「用户管理」档位 (system, user_manage) 的部门范围内——以前按「可见部门」判，行政的可视范围是本办事处，
 * 配了「用户管理 = 本大区及以下」也管不到大区里别的办事处，所以换成档位。
 * 授权角色必须是调用者权限子集，禁止借用户管理横向提权（这一条没动）。
 */
class SysUserOrgBoundaryTest {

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
    private final FormDraftService formDraftService = mock(FormDraftService.class);

    private SysUserService service;

    @BeforeEach
    void setUp() {
        service = new SysUserService(userMapper, userRoleMapper, passwordEncoder, configService,
                customerMapper, shareMapper, jdbc, roleMapper, seaService, deptMapper, userOrgMapper,
                permissionCacheService, jwtTokenProvider, scopeResolver, securityAudit, formDraftService);
    }

    private SysUser createPayload(Long deptId, Long officeId, Long roleId) {
        SysUser user = new SysUser();
        user.setUsername("u_" + deptId + "_" + officeId);
        user.setRealName("测试用户");
        user.setPhone("13800000000");
        user.setDataScopeOverride("self");
        user.setDeptId(deptId);
        user.setOfficeId(officeId);
        user.setRoleId(roleId);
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

    private SecurityUser caller(Set<String> permissions) {
        SecurityUser user = new SecurityUser();
        user.setUserId(7L);
        user.setDeptId(100L);
        user.setDataScope("self");
        user.setPermissions(permissions);
        return user;
    }

    /** 按部门划的「用户管理」档位: 部门 100 */
    private static ScopeDecision dept100Only() {
        ScopeDecision d = new ScopeDecision();
        d.setVisibleDeptIds(List.of(100L));
        d.setVisibleUserIds(List.of());
        return d;
    }

    /** 以人为锚的「用户管理」档位(仅本人): 没有部门维度 */
    private static ScopeDecision selfOnly() {
        ScopeDecision d = new ScopeDecision();
        d.setVisibleUserIds(List.of(7L));
        d.setVisibleDeptIds(List.of());
        return d;
    }

    /** 只对 (system, user_manage) 这一个槽解析; 别的槽一律「没有范围」 */
    private void userManageTier(ScopeDecision decision) {
        when(scopeResolver.resolveScope(any(ScopeRequest.class))).thenAnswer(inv -> {
            ScopeRequest req = inv.getArgument(0);
            return "user_manage".equals(req.getAction()) ? decision : ScopeDecision.none();
        });
    }

    @Test
    void create_withDeptOutsideUserManageScope_rejected() {
        when(roleMapper.selectById(11L)).thenReturn(role(11L));
        when(deptMapper.selectById(200L)).thenReturn(dept(200L, 1L));
        userManageTier(dept100Only());

        try (MockedStatic<SecurityUtils> sec = org.mockito.Mockito.mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(false);
            sec.when(SecurityUtils::getCurrentUser).thenReturn(caller(Set.of()));
            sec.when(SecurityUtils::getCurrentDataScope).thenReturn("self");

            BusinessException ex = createRejected(createPayload(200L, null, 11L));
            assertTrue(ex.getMessage().contains("用户管理"), "实际=" + ex.getMessage());
        }
        verify(userMapper, never()).insert(any(SysUser.class));
    }

    @Test
    void create_withOfficeOutsideUserManageScope_rejected() {
        when(roleMapper.selectById(11L)).thenReturn(role(11L));
        when(deptMapper.selectById(100L)).thenReturn(dept(100L, 1L));
        userManageTier(dept100Only());

        try (MockedStatic<SecurityUtils> sec = org.mockito.Mockito.mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(false);
            sec.when(SecurityUtils::getCurrentUser).thenReturn(caller(Set.of()));
            sec.when(SecurityUtils::getCurrentDataScope).thenReturn("self");

            // 部门在档位内、办事处不在: 仍然拒绝(三个目标都要在范围内)
            createRejected(createPayload(100L, 300L, 11L));
        }
        verify(userMapper, never()).insert(any(SysUser.class));
    }

    @Test
    void create_withBothTargetsInsideUserManageScope_passes() {
        when(roleMapper.selectById(11L)).thenReturn(role(11L));
        when(deptMapper.selectById(100L)).thenReturn(dept(100L, 1L));
        userManageTier(dept100Only());

        try (MockedStatic<SecurityUtils> sec = org.mockito.Mockito.mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(false);
            sec.when(SecurityUtils::getCurrentUser).thenReturn(caller(Set.of()));
            sec.when(SecurityUtils::getCurrentDataScope).thenReturn("self");

            assertDoesNotThrow(() -> service.create(createPayload(100L, 100L, 11L)));
        }
        verify(userMapper).insert(any(SysUser.class));
    }

    @Test
    void create_byAPersonScopedTier_isRejected() {
        // 以人为锚的档位(仅本人 / 直接下级 / 下级链)没有部门维度: 新增用户做不了
        when(roleMapper.selectById(11L)).thenReturn(role(11L));
        when(deptMapper.selectById(100L)).thenReturn(dept(100L, 1L));
        userManageTier(selfOnly());

        try (MockedStatic<SecurityUtils> sec = org.mockito.Mockito.mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(false);
            sec.when(SecurityUtils::getCurrentUser).thenReturn(caller(Set.of()));
            sec.when(SecurityUtils::getCurrentDataScope).thenReturn("self");

            BusinessException ex = createRejected(createPayload(100L, 100L, 11L));
            assertTrue(ex.getMessage().contains("按人划"), "实际=" + ex.getMessage());
        }
        verify(userMapper, never()).insert(any(SysUser.class));
    }

    @Test
    void create_withRoleExceedingCallerPermissions_rejected() {
        when(roleMapper.selectById(11L)).thenReturn(role(11L));
        when(deptMapper.selectById(100L)).thenReturn(dept(100L, 1L));
        userManageTier(dept100Only());
        when(jdbc.queryForList(anyString(), eq(String.class), eq(11L)))
                .thenReturn(List.of("system:role:edit"));

        try (MockedStatic<SecurityUtils> sec = org.mockito.Mockito.mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(false);
            sec.when(SecurityUtils::getCurrentUser).thenReturn(caller(Set.of("system:user:add")));
            sec.when(SecurityUtils::getCurrentDataScope).thenReturn("self");

            BusinessException ex = createRejected(createPayload(100L, 100L, 11L));
            assertEquals("无权授予权限: system:role:edit", ex.getMessage());
        }
        verify(userMapper, never()).insert(any(SysUser.class));
    }

    @Test
    void create_checksTheOrgDerivedFromTheDeptToo() {
        // 前端不传 orgId: 服务按部门推导出来的组织也要在档位内(部门在、推导出的组织不在 → 拒绝)
        when(roleMapper.selectById(11L)).thenReturn(role(11L));
        SysDept deptWithoutGroup = dept(100L, null);
        when(deptMapper.selectById(100L)).thenReturn(deptWithoutGroup);
        // 推导不出去时兜底成根组织 1: 档位里没有它
        userManageTier(dept100Only());

        try (MockedStatic<SecurityUtils> sec = org.mockito.Mockito.mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(false);
            sec.when(SecurityUtils::getCurrentUser).thenReturn(caller(Set.of()));
            sec.when(SecurityUtils::getCurrentDataScope).thenReturn("self");

            createRejected(createPayload(100L, null, 11L));
        }
        verify(userMapper, never()).insert(any(SysUser.class));
    }

    @Test
    void update_withDeptOutsideUserManageScope_rejected() {
        SysUser existing = new SysUser();
        existing.setId(5L);
        when(userMapper.selectById(5L)).thenReturn(existing);
        when(deptMapper.selectById(200L)).thenReturn(dept(200L, 1L));
        userManageTier(dept100Only());

        SysUser payload = new SysUser();
        payload.setId(5L);
        payload.setDeptId(200L);
        payload.setDataScopeOverride("self");

        try (MockedStatic<SecurityUtils> sec = org.mockito.Mockito.mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(false);
            sec.when(SecurityUtils::getCurrentUser).thenReturn(caller(Set.of()));
            sec.when(SecurityUtils::getCurrentDataScope).thenReturn("self");

            assertThrows(BusinessException.class, () -> service.update(payload),
                    "更新目标部门越界应拒绝");
        }
        verify(userMapper, never()).updateById(any(SysUser.class));
    }

    @Test
    void update_withOfficeOutsideUserManageScope_rejected() {
        SysUser existing = new SysUser();
        existing.setId(5L);
        when(userMapper.selectById(5L)).thenReturn(existing);
        when(deptMapper.selectById(100L)).thenReturn(dept(100L, 1L));
        userManageTier(dept100Only());

        SysUser payload = new SysUser();
        payload.setId(5L);
        payload.setDeptId(100L);
        payload.setOfficeId(300L);
        payload.setDataScopeOverride("self");

        try (MockedStatic<SecurityUtils> sec = org.mockito.Mockito.mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(false);
            sec.when(SecurityUtils::getCurrentUser).thenReturn(caller(Set.of()));
            sec.when(SecurityUtils::getCurrentDataScope).thenReturn("self");

            assertThrows(BusinessException.class, () -> service.update(payload),
                    "更新目标办事处越界应拒绝");
        }
        verify(userMapper, never()).updateById(any(SysUser.class));
    }

    @Test
    void update_intoADeptInsideUserManageScope_passes() {
        SysUser existing = new SysUser();
        existing.setId(5L);
        when(userMapper.selectById(5L)).thenReturn(existing);
        when(deptMapper.selectById(100L)).thenReturn(dept(100L, 1L));
        userManageTier(dept100Only());

        SysUser payload = new SysUser();
        payload.setId(5L);
        payload.setDeptId(100L);
        payload.setDataScopeOverride("self");

        try (MockedStatic<SecurityUtils> sec = org.mockito.Mockito.mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(false);
            sec.when(SecurityUtils::getCurrentUser).thenReturn(caller(Set.of()));
            sec.when(SecurityUtils::getCurrentDataScope).thenReturn("self");

            assertDoesNotThrow(() -> service.update(payload));
        }
        verify(userMapper).updateById(any(SysUser.class));
    }

    @Test
    void update_byAPersonScopedTier_isNotBoundByDept() {
        // 按人划的档位: 入口已经按人判过「管不管得了这个人」, 部门不另限(否则改个名字都会被拒)
        SysUser existing = new SysUser();
        existing.setId(5L);
        when(userMapper.selectById(5L)).thenReturn(existing);
        when(deptMapper.selectById(200L)).thenReturn(dept(200L, 1L));
        userManageTier(selfOnly());

        SysUser payload = new SysUser();
        payload.setId(5L);
        payload.setDeptId(200L);
        payload.setDataScopeOverride("self");

        try (MockedStatic<SecurityUtils> sec = org.mockito.Mockito.mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(false);
            sec.when(SecurityUtils::getCurrentUser).thenReturn(caller(Set.of()));
            sec.when(SecurityUtils::getCurrentDataScope).thenReturn("self");

            assertDoesNotThrow(() -> service.update(payload));
        }
        verify(userMapper).updateById(any(SysUser.class));
    }

    @Test
    void admin_isNotBoundByTheTier() {
        SysUser existing = new SysUser();
        existing.setId(5L);
        when(userMapper.selectById(5L)).thenReturn(existing);
        when(deptMapper.selectById(200L)).thenReturn(dept(200L, 1L));
        userManageTier(ScopeDecision.none());

        SysUser payload = new SysUser();
        payload.setId(5L);
        payload.setDeptId(200L);
        payload.setDataScopeOverride("self");

        try (MockedStatic<SecurityUtils> sec = org.mockito.Mockito.mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(true);

            assertDoesNotThrow(() -> service.update(payload));
        }
        verify(userMapper).updateById(any(SysUser.class));
    }

    private BusinessException createRejected(SysUser user) {
        return assertThrows(BusinessException.class, () -> service.create(user));
    }
}
