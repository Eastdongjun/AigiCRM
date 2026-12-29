package com.aigicrm.module.system.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisMapperBuilderAssistant;
import com.baomidou.mybatisplus.core.metadata.TableFieldInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.aigicrm.common.BusinessException;
import com.aigicrm.module.customer.mapper.BizCustomerMapper;
import com.aigicrm.module.customer.mapper.BizCustomerShareMapper;
import com.aigicrm.module.sea.service.SeaService;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.mapper.SysRoleMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.module.system.mapper.SysUserRoleMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.util.List;
import com.aigicrm.security.SecurityUtils;
import com.aigicrm.module.system.entity.SysRole;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Task 8 数据范围覆盖的持久化与校验测试。
 *
 * 背景（审查 Important-1）：MyBatis-Plus 默认字段策略 NOT_NULL，
 * updateById 时 null 字段不进入 SET 子句 → "清空=跟随角色" 无法回写 NULL，旧值残留。
 * 修复：SysUser.dataScopeOverride 加 @TableField(updateStrategy = FieldStrategy.ALWAYS)。
 *
 * 覆盖：
 *   1. 实体注解策略 = ALWAYS（可回写 NULL）
 *   2. 生成的 SET 片段对 data_scope_override 无 "!= null" 守卫（null 会写入）
 *   3. 对比：普通字段（real_name）默认 NOT_NULL 有守卫（证明断言有效区分策略）
 *   4. 服务层：非法 override 取值在 create/update 均被拒绝
 *   5. 服务层：update 载荷 override=null 时透传 null 给 updateById（配合 ALWAYS 落库清空）
 */
@ExtendWith(MockitoExtension.class)
class SysUserDataScopeOverrideTest {

    @Mock SysUserMapper userMapper;
    @Mock SysUserRoleMapper userRoleMapper;
    @Mock PasswordEncoder passwordEncoder;
    @Mock SysConfigService configService;
    @Mock BizCustomerMapper customerMapper;
    @Mock BizCustomerShareMapper shareMapper;
    @Mock JdbcTemplate jdbc;
    @Mock SysRoleMapper roleMapper;
    @Mock SeaService seaService;
    @Mock SysDeptMapper deptMapper;
    @Mock com.aigicrm.common.scope.OrgScopeResolver scopeResolver;

    @BeforeAll
    static void initTableInfo() {
        MybatisMapperBuilderAssistant assistant =
                new MybatisMapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, SysUser.class);
    }

    private TableFieldInfo fieldOf(String column) {
        TableInfo tableInfo = TableInfoHelper.getTableInfo(SysUser.class);
        return tableInfo.getFieldList().stream()
                .filter(f -> column.equals(f.getColumn()))
                .findFirst().orElseThrow(() -> new AssertionError("列不存在: " + column));
    }

    @Test
    void overrideFieldUsesAlwaysStrategy() {
        assertEquals(FieldStrategy.ALWAYS, fieldOf("data_scope_override").getUpdateStrategy(),
                "data_scope_override 必须是 ALWAYS 策略，null 才能进入 SET 子句回写 NULL");
    }

    @Test
    void overrideFieldSqlSetHasNoNullGuard() {
        // MP 3.5.6 的 SET 片段格式：column=#{...}，守卫以 ['property'] 形式出现
        String sqlSet = fieldOf("data_scope_override").getSqlSet("dataScopeOverride");
        assertTrue(sqlSet.contains("data_scope_override=#{"),
                "SET 片段应包含该列: " + sqlSet);
        assertFalse(sqlSet.contains("['dataScopeOverride']"),
                "ALWAYS 策略不应有 null 守卫（否则清空无法回写 NULL）: " + sqlSet);
    }

    @Test
    void defaultStrategyFieldKeepsNullGuard() {
        // 对比用例：默认 NOT_NULL 字段应有守卫，证明本测试能区分策略差异
        String sqlSet = fieldOf("real_name").getSqlSet("realName");
        assertTrue(sqlSet.contains("['realName']"), "默认 NOT_NULL 字段应有守卫: " + sqlSet);
    }

    private SysUserService newService() {
        return new SysUserService(userMapper, userRoleMapper, passwordEncoder, configService,
                customerMapper, shareMapper, jdbc, roleMapper, seaService, deptMapper, mock(com.aigicrm.module.system.mapper.SysUserOrgMapper.class),
                mock(com.aigicrm.security.PermissionCacheService.class),
                mock(com.aigicrm.security.JwtTokenProvider.class),
                scopeResolver,
                mock(com.aigicrm.security.SecurityAuditService.class),
                mock(com.aigicrm.module.common.service.FormDraftService.class));
    }

    private SysUser validCreatePayload() {
        SysUser user = new SysUser();
        user.setUsername("test99");
        user.setRealName("测试用户");
        user.setRoleId(10L);
        user.setPhone("13800000000");
        user.setDataScopeOverride("self"); // 【2026-08-08】数据范围必选
        return user;
    }

    @Test
    void createRejectsIllegalOverride() {
        SysUserService service = newService();
        SysUser user = validCreatePayload();
        user.setDataScopeOverride("hacker_scope");

        assertThrows(BusinessException.class, () -> service.create(user));
        verify(userMapper, never()).insert(any(SysUser.class));
    }

    // ===== 安全 2026-08-08：提权防护（授予角色/范围不得超过调用者自身权限） =====

    /** 非超管授予 admin 角色 → 拒绝（防自我提权为系统超管） */
    @Test
    void createRejectsAdminRoleForNonAdmin() {
        SysRole adminRole = new SysRole();
        adminRole.setId(99L);
        adminRole.setRoleCode("admin");
        adminRole.setDataScope("all");
        when(roleMapper.selectById(99L)).thenReturn(adminRole);

        SysUserService service = newService();
        SysUser user = validCreatePayload();
        user.setRoleId(99L);
        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            m.when(SecurityUtils::isAdmin).thenReturn(false);
            // 【2026-12-10 收紧】只断言「抛了 BusinessException」不够：把「不许动系统管理员角色」这道拦拆掉，
            // 下一条「数据范围不得宽于自身」照样抛同类异常，用例还是绿的（批次 2b 变异自证带出来的）。
            // 改成连拒绝的理由一起断言。
            BusinessException ex = assertThrows(BusinessException.class, () -> service.create(user),
                    "非超管不可授予系统管理员角色");
            assertEquals("无权授予系统管理员角色", ex.getMessage());
        }
        verify(userMapper, never()).insert(any(SysUser.class));
    }

    /** 非超管把 dataScopeOverride 设成比自身更宽(all) → 拒绝 */
    @Test
    void createRejectsBroaderScopeOverrideForNonAdmin() {
        SysRole salesRole = new SysRole();
        salesRole.setId(11L);
        salesRole.setRoleCode("sales");
        salesRole.setDataScope("self");
        when(roleMapper.selectById(11L)).thenReturn(salesRole);

        SysUserService service = newService();
        SysUser user = validCreatePayload();
        user.setRoleId(11L);
        user.setDataScopeOverride("all");
        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            m.when(SecurityUtils::isAdmin).thenReturn(false);
            m.when(SecurityUtils::getCurrentDataScope).thenReturn("self");
            assertThrows(BusinessException.class, () -> service.create(user),
                    "非超管不可把数据范围设为比自身更宽");
        }
        verify(userMapper, never()).insert(any(SysUser.class));
    }

    /** 超管可授予 admin 角色（不受限；validateGrantableRoleAndScope 对超管直接放行，不查角色） */
    @Test
    void createAllowsAdminRoleForAdmin() {
        SysUserService service = newService();
        SysUser user = validCreatePayload();
        user.setRoleId(99L);
        // 【PERM-CODE-TIER-DELTA-20261215】超管不问「用户管理」档位(以前这里给可见部门打桩, 现在不再被读到)
        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            m.when(SecurityUtils::isAdmin).thenReturn(true);
            m.when(() -> SecurityUtils.hasAuthority("system:role:grant")).thenReturn(true);
            service.create(user); // 不应抛异常
        }
        verify(userMapper).insert(any(SysUser.class));
        verify(roleMapper, never()).selectById(99L); // 超管不查角色直接放行
    }

    @Test
    void updateRejectsIllegalOverride() {
        SysUserService service = newService();
        SysUser existing = new SysUser();
        existing.setId(1L);
        when(userMapper.selectById(1L)).thenReturn(existing);

        SysUser user = new SysUser();
        user.setId(1L);
        user.setDataScopeOverride("ALL"); // 大写非法（合法码均为小写）
        assertThrows(BusinessException.class, () -> service.update(user));

        user.setDataScopeOverride("hacker_scope");
        assertThrows(BusinessException.class, () -> service.update(user));
    }

    @Test
    void updateBlankOverride_followsRolesAndNormalizesNull() {
        // 【WP1.1 2026-11-13】"数据范围不能为空"强制校验退役(规格 1.1): 空白覆盖=跟随角色并集(合法配置),
        // update 照常执行且归一为 null(配合 FieldStrategy.ALWAYS 落库清空)
        SysUserService service = newService();
        SysUser existing = new SysUser();
        existing.setId(1L);
        existing.setDataScopeOverride("team");
        when(userMapper.selectById(1L)).thenReturn(existing);

        SysUser user = new SysUser();
        user.setId(1L);
        user.setDataScopeOverride("  ");
        service.update(user);
        verify(userMapper).updateById(any(SysUser.class));
        // 【PERM-CENTER-UNIFY-DELTA-20261228】停写 data_scope_override 后：update 不再改写该列（范围由权限中心 sys_perm_grant 管理）
        org.junit.jupiter.api.Assertions.assertEquals("team", existing.getDataScopeOverride(),
                "更新用户不应再覆盖 data_scope_override（旧值保留，范围由权限中心管理）");
    }

    // ===== 【2026-12-10 补】没有「角色授予」权限的人，不能重置系统管理员角色账号的口令（服务层独立兜底） =====
    // 角色码经绑定参数传进 SQL：这条同时钉住「查的是不是 admin」这个参数（删除那道守卫另有 SysUserDeleteOrderTest）

    @Test
    void resetPassword_rejectsAdminRoleTargetForCallerWithoutRoleGrant() {
        SysUser adminTarget = new SysUser();
        adminTarget.setId(99L);
        adminTarget.setUsername("target99");
        when(userMapper.selectById(99L)).thenReturn(adminTarget);
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(99L), eq("admin"))).thenReturn(1);
        SysUserService service = newService();
        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            m.when(() -> SecurityUtils.hasAuthority("system:role:grant")).thenReturn(false);
            BusinessException ex = assertThrows(BusinessException.class, () -> service.resetPassword(99L),
                    "没有角色授予权限的人不能重置 admin 角色账号的口令");
            assertEquals("无权操作该用户", ex.getMessage());
        }
        verify(userMapper, never()).updateById(any(SysUser.class));
    }
}
