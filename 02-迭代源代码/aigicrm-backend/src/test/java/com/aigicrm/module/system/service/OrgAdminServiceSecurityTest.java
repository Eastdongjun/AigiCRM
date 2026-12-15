package com.aigicrm.module.system.service;

import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.common.scope.ScopeDecision;
import com.aigicrm.common.scope.ScopeRequest;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysOrgAdminMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.security.SecurityUser;
import com.aigicrm.security.SecurityUtils;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 【安全回归 H3 → PERM-CODE-TIER-DELTA-20261215】用户管理的范围守卫：
 * 用户新增 / 编辑 / 删除 / 重置密码按「用户管理」档位 (system, user_manage) 判，不再要求组织管理员身份；
 * 两道闸保留——管理员全通、非管理员不得操作 admin 角色账号（重置密码拿临时口令 / 删除即接管全系统）。
 * 以前持 system:org:admin 就能管任何用户（还在 H1 之前短路），现在这个码不再是用户管理的替代入口。
 */
class OrgAdminServiceSecurityTest {

    private static final long ME = 77L;
    private static final long TARGET = 9L;

    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final SysOrgAdminMapper orgAdminMapper = mock(SysOrgAdminMapper.class);
    private final org.springframework.jdbc.core.JdbcTemplate jdbc = mock(org.springframework.jdbc.core.JdbcTemplate.class);
    private final OrgScopeResolver scopeResolver = mock(OrgScopeResolver.class);
    private final OrgAdminService svc = new OrgAdminService(orgAdminMapper, userMapper,
            mock(com.aigicrm.security.PermissionCacheService.class), jdbc, scopeResolver);

    private SysUser user(long id, Long deptId) {
        SysUser u = new SysUser();
        u.setId(id);
        u.setDeptId(deptId);
        u.setOrgId(deptId);
        return u;
    }

    /** 档位解析只认「用户管理」这一个槽，别的槽返回"没有范围" */
    private void tier(ScopeDecision decision) {
        when(scopeResolver.resolveScope(any(ScopeRequest.class))).thenAnswer(inv -> {
            ScopeRequest req = inv.getArgument(0);
            return "user_manage".equals(req.getAction()) ? decision : ScopeDecision.none();
        });
    }

    private void caller(long userId) {
        SecurityUser su = new SecurityUser();
        su.setUserId(userId);
        when(SecurityUtils.getCurrentUser()).thenReturn(su);
    }

    /** 按部门划的档位（如本大区及以下）：部门集合 */
    private static ScopeDecision depts(Long... ids) {
        ScopeDecision d = new ScopeDecision();
        d.setVisibleDeptIds(List.of(ids));
        d.setVisibleUserIds(List.of());
        return d;
    }

    /** 以人为锚的档位（仅本人 / 直接下级 / 下级链）：没有部门维度 */
    private static ScopeDecision people(Long... ids) {
        ScopeDecision d = new ScopeDecision();
        d.setVisibleUserIds(List.of(ids));
        d.setVisibleDeptIds(List.of());
        return d;
    }

    private void targetIsAdminRoleAccount() {
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(TARGET), eq("admin"))).thenReturn(1);
    }

    @Test
    void admin_canManageAnyUser_withoutResolvingTheTier() {
        try (MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class)) {
            s.when(SecurityUtils::isAdmin).thenReturn(true);
            assertTrue(svc.canManageUser(TARGET));
            assertTrue(svc.canCreateUserIn(null, null, null));
        }
    }

    @Test
    void allTier_canManageAnyUser() {
        try (MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class)) {
            s.when(SecurityUtils::isAdmin).thenReturn(false);
            caller(ME);
            tier(ScopeDecision.all());
            when(userMapper.selectById(TARGET)).thenReturn(user(TARGET, 3L));
            assertTrue(svc.canManageUser(TARGET));
            assertTrue(svc.canCreateUserIn(3L, null, null));
        }
    }

    @Test
    void orgAdminCodeAlone_noLongerLetsYouManageUsers() {
        // 以前: 持 system:org:admin → canManageUser 直接放行; 现在只认档位, 没配档位 = 仅本人
        try (MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class)) {
            s.when(SecurityUtils::isAdmin).thenReturn(false);
            s.when(() -> SecurityUtils.hasAuthority("system:org:admin")).thenReturn(true);
            s.when(SecurityUtils::isOrgAdmin).thenReturn(true);
            s.when(SecurityUtils::getCurrentManagedOrgIds).thenReturn(List.of(1L, 3L));
            caller(ME);
            tier(people(ME));
            when(userMapper.selectById(TARGET)).thenReturn(user(TARGET, 3L));
            when(scopeResolver.resolveModuleUsers(any(), eq("system"), eq("user_manage"))).thenReturn(List.of(ME));
            assertFalse(svc.canManageUser(TARGET));
            assertFalse(svc.canCreateUserIn(3L, null, null));
        }
    }

    @Test
    void deptTier_targetInManagedDepts_canManage_evenWhenDisabled() {
        // 带部门维度的档位按目标人所在部门判: 停用账号也要能管（启用它本身就是用户管理的事）
        try (MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class)) {
            s.when(SecurityUtils::isAdmin).thenReturn(false);
            caller(ME);
            tier(depts(3L, 30L));
            SysUser disabled = user(TARGET, 30L);
            disabled.setStatus(0);
            when(userMapper.selectById(TARGET)).thenReturn(disabled);
            assertTrue(svc.canManageUser(TARGET));
        }
    }

    @Test
    void deptTier_targetOutsideManagedDepts_cannotManage() {
        try (MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class)) {
            s.when(SecurityUtils::isAdmin).thenReturn(false);
            caller(ME);
            tier(depts(3L));
            when(userMapper.selectById(TARGET)).thenReturn(user(TARGET, 4L));
            assertFalse(svc.canManageUser(TARGET));
        }
    }

    @Test
    void deptTier_targetWithoutDept_fallsBackToItsOrg() {
        try (MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class)) {
            s.when(SecurityUtils::isAdmin).thenReturn(false);
            caller(ME);
            tier(depts(3L));
            SysUser noDept = user(TARGET, null);
            noDept.setOrgId(3L);
            when(userMapper.selectById(TARGET)).thenReturn(noDept);
            assertTrue(svc.canManageUser(TARGET));
        }
    }

    @Test
    void deptTier_ignoresThePersonList() {
        // 带部门维度的档位只看部门: 人员清单（只列在职）里没有这个停用账号, 一样能管
        try (MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class)) {
            s.when(SecurityUtils::isAdmin).thenReturn(false);
            caller(ME);
            tier(depts(3L));
            when(userMapper.selectById(TARGET)).thenReturn(user(TARGET, 3L));
            when(scopeResolver.resolveModuleUsers(any(), anyString(), anyString())).thenReturn(List.of());
            assertTrue(svc.canManageUser(TARGET));
        }
    }

    @Test
    void personTier_targetInVisiblePeople_canManage() {
        try (MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class)) {
            s.when(SecurityUtils::isAdmin).thenReturn(false);
            caller(ME);
            tier(people(ME, TARGET));
            when(userMapper.selectById(TARGET)).thenReturn(user(TARGET, 4L));
            when(scopeResolver.resolveModuleUsers(any(), eq("system"), eq("user_manage"))).thenReturn(List.of(ME, TARGET));
            assertTrue(svc.canManageUser(TARGET));
        }
    }

    @Test
    void personTier_targetNotInVisiblePeople_cannotManage() {
        try (MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class)) {
            s.when(SecurityUtils::isAdmin).thenReturn(false);
            caller(ME);
            tier(people(ME));
            when(userMapper.selectById(TARGET)).thenReturn(user(TARGET, 4L));
            when(scopeResolver.resolveModuleUsers(any(), eq("system"), eq("user_manage"))).thenReturn(List.of(ME));
            assertFalse(svc.canManageUser(TARGET));
        }
    }

    @Test
    void personTier_unresolvableList_failClosed() {
        // 解析器交不出人员清单(null 只在"全公司"时出现, 而全公司在上面已经判过): 这里按「谁都不行」处理, 不放大
        try (MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class)) {
            s.when(SecurityUtils::isAdmin).thenReturn(false);
            caller(ME);
            tier(people(ME));
            when(userMapper.selectById(TARGET)).thenReturn(user(TARGET, 4L));
            when(scopeResolver.resolveModuleUsers(any(), eq("system"), eq("user_manage"))).thenReturn(null);
            assertFalse(svc.canManageUser(TARGET));
        }
    }

    @Test
    void personTier_cannotCreateUsers() {
        // 以人为锚的档位没有部门维度: 新增用户做不了（做不了不等于能建到任何部门）
        try (MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class)) {
            s.when(SecurityUtils::isAdmin).thenReturn(false);
            caller(ME);
            tier(people(ME));
            assertFalse(svc.canCreateUserIn(3L, null, null));
            assertTrue(svc.userManageIsPersonScoped(), "按人划的档位: 提示语要说「范围是按人划的」");
        }
    }

    @Test
    void personScoped_isNamedOnlyForPersonTiers() {
        // 全公司和按部门的档位都不是「按人划的」
        try (MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class)) {
            s.when(SecurityUtils::isAdmin).thenReturn(false);
            caller(ME);
            tier(ScopeDecision.all());
            assertFalse(svc.userManageIsPersonScoped(), "全公司");
            tier(depts(3L, 30L));
            assertFalse(svc.userManageIsPersonScoped(), "按部门");
            tier(ScopeDecision.none());
            assertTrue(svc.userManageIsPersonScoped(), "解析不出范围: 既不是全公司也没有部门维度");
        }
    }

    @Test
    void deptTier_create_onlyInsideTheManagedDepts() {
        try (MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class)) {
            s.when(SecurityUtils::isAdmin).thenReturn(false);
            caller(ME);
            tier(depts(3L, 30L));
            assertTrue(svc.canCreateUserIn(30L, 3L, null));
            assertFalse(svc.canCreateUserIn(30L, 4L, null), "办事处 / 组织也要在范围内");
            assertFalse(svc.canCreateUserIn(null, null, null), "一个目标都没带, 非管理员不能建");
        }
    }

    @Test
    void allTier_create_skipsTheTargetsThatAreNotGiven() {
        try (MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class)) {
            s.when(SecurityUtils::isAdmin).thenReturn(false);
            caller(ME);
            tier(ScopeDecision.all());
            assertFalse(svc.canCreateUserIn(null, null, null));
            assertTrue(svc.canCreateUserIn(null, 5L, null));
        }
    }

    @Test
    void targetUserMissing_rejects() {
        try (MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class)) {
            s.when(SecurityUtils::isAdmin).thenReturn(false);
            caller(ME);
            tier(ScopeDecision.all());
            when(userMapper.selectById(999L)).thenReturn(null);
            assertFalse(svc.canManageUser(999L));
        }
    }

    @Test
    void nonAdmin_cannotManageAdminRoleUser_evenInsideTheTier() {
        // 【2026-08-15 安全审计 H1 回归】目标只要持 admin 角色, 非管理员一律不可操作, 与范围无关
        try (MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class)) {
            s.when(SecurityUtils::isAdmin).thenReturn(false);
            caller(ME);
            tier(ScopeDecision.all());
            when(userMapper.selectById(TARGET)).thenReturn(user(TARGET, 3L));
            targetIsAdminRoleAccount();
            assertFalse(svc.canManageUser(TARGET));
        }
    }

    @Test
    void nonAdmin_adminRoleTarget_isRefusedBeforeTheTierIsConsulted() {
        // H1 在范围之前: 非管理员遇到 admin 角色账号连档位都不用看
        try (MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class)) {
            s.when(SecurityUtils::isAdmin).thenReturn(false);
            caller(ME);
            when(userMapper.selectById(TARGET)).thenReturn(user(TARGET, 3L));
            targetIsAdminRoleAccount();
            assertFalse(svc.canManageUser(TARGET));
            verify(scopeResolver, never()).resolveScope(any());
        }
    }

    @Test
    void noCaller_thereIsNoRange() {
        try (MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class)) {
            s.when(SecurityUtils::isAdmin).thenReturn(false);
            s.when(SecurityUtils::getCurrentUser).thenReturn(null);
            assertFalse(svc.canManageUser(TARGET));
            assertFalse(svc.canCreateUserIn(3L, null, null));
        }
    }

    @Test
    void unresolvableTier_failClosed() {
        try (MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class)) {
            s.when(SecurityUtils::isAdmin).thenReturn(false);
            caller(ME);
            tier(ScopeDecision.none());
            when(userMapper.selectById(TARGET)).thenReturn(user(TARGET, 3L));
            when(scopeResolver.resolveModuleUsers(any(), anyString(), anyString())).thenReturn(List.of());
            assertFalse(svc.canManageUser(TARGET));
        }
    }

    @Test
    void targetIdNull_isRefused() {
        try (MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class)) {
            s.when(SecurityUtils::isAdmin).thenReturn(false);
            caller(ME);
            assertFalse(svc.canManageUser(null));
        }
    }

    @Test
    void canManageOrg_stillHonoursTheOrgAdminIdentity() {
        // 组织管理员这个身份只管部门这一块: 任命 / 移除组织管理员照旧按它判
        try (MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class)) {
            s.when(SecurityUtils::isAdmin).thenReturn(false);
            s.when(() -> SecurityUtils.hasAuthority("system:org:admin")).thenReturn(false);
            s.when(SecurityUtils::isOrgAdmin).thenReturn(true);
            s.when(SecurityUtils::getCurrentManagedOrgIds).thenReturn(List.of(1L, 3L));
            assertTrue(svc.canManageOrg(3L));
            assertFalse(svc.canManageOrg(4L));
        }
    }

    @Test
    void selfIsNotSpecialOutOfTheTier() {
        // 档位是"仅本人"时自己当然在内; 档位划到了别的部门时自己也不在内——一切按档位, 不另开后门
        try (MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class)) {
            s.when(SecurityUtils::isAdmin).thenReturn(false);
            caller(ME);
            tier(depts(3L));
            when(userMapper.selectById(ME)).thenReturn(user(ME, 4L));
            assertFalse(svc.canManageUser(ME));
        }
    }

    @Test
    void onlyTheUserManageSlotIsConsulted() {
        // 解析请求必须是 (system, user_manage): 模块或动作写错, 别的槽就会替它"背"范围
        try (MockedStatic<SecurityUtils> s = mockStatic(SecurityUtils.class)) {
            s.when(SecurityUtils::isAdmin).thenReturn(false);
            caller(ME);
            tier(ScopeDecision.all());
            when(userMapper.selectById(TARGET)).thenReturn(user(TARGET, 3L));
            assertTrue(svc.canManageUser(TARGET));
            ArgumentCaptor<ScopeRequest> captor = ArgumentCaptor.forClass(ScopeRequest.class);
            verify(scopeResolver).resolveScope(captor.capture());
            assertEquals("system", captor.getValue().getModule());
            assertEquals("user_manage", captor.getValue().getAction());
            assertEquals(ScopeRequest.AnchorType.ORG, captor.getValue().getAnchor());
        }
    }
}
