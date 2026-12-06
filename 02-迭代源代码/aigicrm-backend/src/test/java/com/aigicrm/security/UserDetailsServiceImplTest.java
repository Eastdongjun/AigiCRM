package com.aigicrm.security;

import com.aigicrm.module.system.entity.SysRole;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * UserDetailsServiceImpl 数据范围测试。
 * 聚焦 Task 8 的"用户级覆盖"分支（角色聚合后 data_scope_override 覆盖 dataScope）：
 *   - override 非空 → 覆盖角色级 dataScope
 *   - override 为 null / 空白 → 跟随角色聚合结果
 */
@ExtendWith(MockitoExtension.class)
class UserDetailsServiceImplTest {

    @Mock SysUserMapper userMapper;
    @Mock SysMenuMapper menuMapper;
    @Mock SysRoleMapper roleMapper;
    @Mock SysDeptMapper deptMapper;
    @Mock SysOrgAdminMapper orgAdminMapper;
    @Mock SysRoleOrgMapper roleOrgMapper;
    @Mock SysPositionMapper positionMapper;
    @Mock SysPermissionRuleMapper permissionRuleMapper;
    @Mock PermissionCacheService permissionCacheService;

    private UserDetailsServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new UserDetailsServiceImpl(userMapper, menuMapper, roleMapper, deptMapper,
                orgAdminMapper, roleOrgMapper, mock(com.aigicrm.module.system.mapper.SysUserOrgMapper.class),
                positionMapper, permissionRuleMapper, permissionCacheService,
                mock(com.aigicrm.module.system.service.RolePermScopeService.class),
                mock(org.springframework.jdbc.core.JdbcTemplate.class));
    }

    /** 构造基础用户：id=1、正常状态、无组织归属（跳过 2b 的 org 查询） */
    private SysUser baseUser() {
        SysUser user = new SysUser();
        user.setId(1L);
        user.setUsername("test01");
        user.setPassword("x");
        user.setRealName("测试");
        user.setStatus(1);
        return user;
    }

    /** 构造角色：dataScope=dept（角色级默认"本部门及以下"） */
    private SysRole roleWithDeptScope() {
        SysRole role = new SysRole();
        role.setId(10L);
        role.setRoleCode("sales");
        role.setDataScope("dept");
        return role;
    }

    private void stubCommonLoad(SysUser user, SysRole role) {
        when(userMapper.selectById(1L)).thenReturn(user);
        when(menuMapper.selectPermissionsByUserId(1L)).thenReturn(Set.of("system:user:view"));
        when(roleMapper.selectRolesByUserId(1L)).thenReturn(List.of(role));
        when(positionMapper.selectByUserId(1L)).thenReturn(List.of());
        when(permissionRuleMapper.selectByRoleId(role.getId())).thenReturn(List.of());
        when(orgAdminMapper.selectManagedOrgIds(1L)).thenReturn(List.of());
    }

    @Test
    void overrideAppendsWhenNonBlank() {
        SysUser user = baseUser();
        user.setDataScopeOverride("team");
        stubCommonLoad(user, roleWithDeptScope());

        SecurityUser securityUser = (SecurityUser) service.loadUserByUsername("1");

        // 【WP1.1 2026-11-13 并集语义】覆盖=追加: dataScopes=[dept,team] 逐 code 并集解析;
        // 展示字段取最宽值 dept(4)<team(7)。旧"override 整体取代角色"语义随锁定决策#1 退役。
        assertEquals("dept", securityUser.getDataScope());
        assertEquals(List.of("dept", "team"), securityUser.getDataScopes());
    }

    @Test
    void followsRoleWhenOverrideNull() {
        SysUser user = baseUser();
        user.setDataScopeOverride(null);
        stubCommonLoad(user, roleWithDeptScope());

        SecurityUser securityUser = (SecurityUser) service.loadUserByUsername("1");

        // 未配置 override → 跟随角色聚合结果
        assertEquals("dept", securityUser.getDataScope());
    }

    @Test
    void followsRoleWhenOverrideBlank() {
        SysUser user = baseUser();
        user.setDataScopeOverride("   ");
        stubCommonLoad(user, roleWithDeptScope());

        SecurityUser securityUser = (SecurityUser) service.loadUserByUsername("1");

        // 空白 override 视为未配置 → 跟随角色聚合结果
        assertEquals("dept", securityUser.getDataScope());
    }

    // ==================== I2：多角色并集数据收集（设计 §4.2） ====================

    /** 双角色（dept+team）：dataScopes 收集所有角色 code；dataScope 单值保留 min-rank（dept） */
    @Test
    void multiRoleCollectsAllScopeCodes() {
        SysUser user = baseUser();
        SysRole deptRole = roleWithDeptScope();
        SysRole teamRole = new SysRole();
        teamRole.setId(11L);
        teamRole.setRoleCode("manager");
        teamRole.setDataScope("team");

        when(userMapper.selectById(1L)).thenReturn(user);
        when(menuMapper.selectPermissionsByUserId(1L)).thenReturn(Set.of("system:user:view"));
        when(roleMapper.selectRolesByUserId(1L)).thenReturn(List.of(deptRole, teamRole));
        when(positionMapper.selectByUserId(1L)).thenReturn(List.of());
        when(permissionRuleMapper.selectByRoleId(deptRole.getId())).thenReturn(List.of());
        when(permissionRuleMapper.selectByRoleId(teamRole.getId())).thenReturn(List.of());
        when(orgAdminMapper.selectManagedOrgIds(1L)).thenReturn(List.of());

        SecurityUser securityUser = (SecurityUser) service.loadUserByUsername("1");

        assertEquals(List.of("dept", "team"), securityUser.getDataScopes(),
                "dataScopes 必须收集所有角色的 code（OrgScopeResolver 并集用）");
        assertEquals("dept", securityUser.getDataScope(),
                "单值兼容字段保留 min-rank 结果：dept(4) < team(7)");
    }

    /** 【WP1.1 2026-11-13 并集语义】用户级覆盖=追加到角色并集("额外范围只能加"), 不再清空 dataScopes;
     *  展示用 dataScope 取并集最宽值(dept rank4 < team rank7 → dept) */
    @Test
    void overrideAppendsToMultiRoleDataScopes() {
        SysUser user = baseUser();
        user.setDataScopeOverride("team");
        SysRole deptRole = roleWithDeptScope();
        SysRole teamRole = new SysRole();
        teamRole.setId(11L);
        teamRole.setRoleCode("manager");
        teamRole.setDataScope("team");

        when(userMapper.selectById(1L)).thenReturn(user);
        when(menuMapper.selectPermissionsByUserId(1L)).thenReturn(Set.of("system:user:view"));
        when(roleMapper.selectRolesByUserId(1L)).thenReturn(List.of(deptRole, teamRole));
        when(positionMapper.selectByUserId(1L)).thenReturn(List.of());
        when(permissionRuleMapper.selectByRoleId(deptRole.getId())).thenReturn(List.of());
        when(permissionRuleMapper.selectByRoleId(teamRole.getId())).thenReturn(List.of());
        when(orgAdminMapper.selectManagedOrgIds(1L)).thenReturn(List.of());

        SecurityUser securityUser = (SecurityUser) service.loadUserByUsername("1");

        assertEquals("dept", securityUser.getDataScope(),
                "展示字段取并集最宽值: dept(4) < team(7)");
        assertEquals(List.of("dept", "team"), securityUser.getDataScopes(),
                "覆盖改为追加(去重), 不再清空并集列表——锁定决策#1 数据范围并集");
    }

    // ==================== PERM-SCOPE-DELTA-20261206 R2：组织管理员通道只留"管人" ====================

    /** 角色兜底"仅本人"的装载桩（与 stubCommonLoad 同口径，只是不桩托管组织——由各用例自己给） */
    private void stubSelfRoleLoad(SysUser user, SysRole selfRole) {
        when(userMapper.selectById(1L)).thenReturn(user);
        when(menuMapper.selectPermissionsByUserId(1L)).thenReturn(Set.of("system:user:view"));
        when(roleMapper.selectRolesByUserId(1L)).thenReturn(List.of(selfRole));
        when(positionMapper.selectByUserId(1L)).thenReturn(List.of());
        when(permissionRuleMapper.selectByRoleId(selfRole.getId())).thenReturn(List.of());
    }

    private SysRole selfRole() {
        SysRole role = new SysRole();
        role.setId(12L);
        role.setRoleCode("clerk");
        role.setDataScope("self");
        return role;
    }

    /** 组织管理员(托管组织非空) + 角色兜底仅本人: 档位不再被提升到 org_and_children——能看到什么只由权限中心的档位决定;
     *  托管组织照常并入 managedOrgIds(管人通道保留) */
    @Test
    void orgAdmin_keepsDataScopeAndStillGetsManagedOrgs() {
        SysUser user = baseUser();
        stubSelfRoleLoad(user, selfRole());
        when(orgAdminMapper.selectManagedOrgIds(1L)).thenReturn(List.of(50L, 51L));

        SecurityUser securityUser = (SecurityUser) service.loadUserByUsername("1");

        assertEquals("self", securityUser.getDataScope(), "组织管理员身份不得提升档位");
        assertEquals(List.of("self"), securityUser.getDataScopes(), "并集列表不得追加 org_and_children");
        assertTrue(securityUser.isOrgAdmin(), "托管组织仍并入 managedOrgIds——管人通道保留");
        assertEquals(Set.of(50L, 51L), new java.util.HashSet<>(securityUser.getManagedOrgIds()));
    }

    /** 多角色并集路径同样不追加: 组织管理员的角色并集保持 [dept, self]，不再混入 org_and_children */
    @Test
    void orgAdmin_multiRoleUnionHasNoLegacyTier() {
        SysUser user = baseUser();
        SysRole deptRole = roleWithDeptScope();
        when(userMapper.selectById(1L)).thenReturn(user);
        when(menuMapper.selectPermissionsByUserId(1L)).thenReturn(Set.of("system:user:view"));
        when(roleMapper.selectRolesByUserId(1L)).thenReturn(List.of(deptRole, selfRole()));
        when(positionMapper.selectByUserId(1L)).thenReturn(List.of());
        when(permissionRuleMapper.selectByRoleId(deptRole.getId())).thenReturn(List.of());
        when(permissionRuleMapper.selectByRoleId(selfRole().getId())).thenReturn(List.of());
        when(orgAdminMapper.selectManagedOrgIds(1L)).thenReturn(List.of(60L));

        SecurityUser securityUser = (SecurityUser) service.loadUserByUsername("1");

        assertEquals(List.of("dept", "self"), securityUser.getDataScopes());
        assertEquals("dept", securityUser.getDataScope(), "展示字段仍是并集里最宽的档");
        assertTrue(securityUser.isOrgAdmin());
    }

    // ==================== Redis 权限缓存：命中重组（2026-08-09）+ 版本自愈（2026-08-14） ====================

    /** cache-hit 时从 PermissionContext 重组 SecurityUser：authorities 由 permissions 重建、字段完整 */
    @Test
    void cacheHit_rebuildsSecurityUserFromContext() {
        SysUser user = baseUser();
        // 【2026-08-14 缓存自愈】命中要求缓存 permVersion 与 DB 一致（防 evict 漏网残留）
        user.setPermVersion(3);
        when(userMapper.selectById(1L)).thenReturn(user);

        // 构造缓存上下文（模拟已缓存）
        PermissionContext ctx = new PermissionContext();
        ctx.setUserId(1L);
        ctx.setUsername("test01");
        ctx.setRealName("测试");
        ctx.setDataScope("team");
        ctx.setRoleCodes(List.of("sales"));
        ctx.setPermissions(Set.of("system:user:view", "customer:view"));
        ctx.setPermVersion(3);
        when(permissionCacheService.get(1L)).thenReturn(ctx);

        SecurityUser securityUser = (SecurityUser) service.loadUserByUsername("1");

        // 重组字段正确
        assertEquals("team", securityUser.getDataScope());
        assertEquals(1L, securityUser.getUserId());
        assertEquals("test01", securityUser.getUsername());
        assertEquals(1, securityUser.getRoleCodes().size());
        assertEquals(3, securityUser.getPermVersion());
        // authorities 由 permissions 重建（SimpleGrantedAuthority 不落 Redis）
        assertEquals(2, securityUser.getAuthorities().size());
        assertTrue(securityUser.getAuthorities().stream()
                .anyMatch(a -> "customer:view".equals(a.getAuthority())));
    }

    /** 【2026-08-14 缓存自愈】缓存 permVersion 与 DB 不一致 → 放弃缓存全量重建（旧权限最长残留 ≤1 个请求） */
    @Test
    void cacheHit_versionMismatch_rebuildsFromDb() {
        SysUser user = baseUser();
        user.setPermVersion(5); // DB 已递增（如角色被改）
        when(userMapper.selectById(1L)).thenReturn(user);

        PermissionContext ctx = new PermissionContext();
        ctx.setUserId(1L);
        ctx.setUsername("stale");
        ctx.setDataScope("all"); // 旧缓存里的宽松范围——绝不能使用
        ctx.setPermissions(Set.of("customer:delete")); // 旧权限——绝不能使用
        ctx.setPermVersion(2);
        when(permissionCacheService.get(1L)).thenReturn(ctx);

        // 重建路径的依赖桩：无角色 → 默认 self、无权限
        when(menuMapper.selectPermissionsByUserId(1L)).thenReturn(Set.of());
        when(roleMapper.selectRolesByUserId(1L)).thenReturn(List.of());
        when(positionMapper.selectByUserId(1L)).thenReturn(List.of());
        when(orgAdminMapper.selectManagedOrgIds(1L)).thenReturn(List.of());

        SecurityUser securityUser = (SecurityUser) service.loadUserByUsername("1");

        assertEquals("self", securityUser.getDataScope(), "版本不一致必须重建，不得使用旧缓存的 all");
        assertTrue(securityUser.getPermissions().isEmpty(), "版本不一致必须重建，不得使用旧缓存的权限集");
        assertEquals(5, securityUser.getPermVersion());
    }
}
