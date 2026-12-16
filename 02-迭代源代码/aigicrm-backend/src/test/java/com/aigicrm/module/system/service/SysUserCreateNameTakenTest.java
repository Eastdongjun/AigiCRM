package com.aigicrm.module.system.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.common.service.FormDraftService;
import com.aigicrm.module.customer.mapper.BizCustomerMapper;
import com.aigicrm.module.customer.mapper.BizCustomerShareMapper;
import com.aigicrm.module.sea.service.SeaService;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.mapper.SysRoleMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.module.system.mapper.SysUserOrgMapper;
import com.aigicrm.module.system.mapper.SysUserRoleMapper;
import com.aigicrm.security.JwtTokenProvider;
import com.aigicrm.security.PermissionCacheService;
import com.aigicrm.security.SecurityAuditService;
import com.aigicrm.security.SecurityUtils;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
 * 【TEST-GAP-PC-DEFECTS-DELTA-20261216 · CHK-20261216-02】新建人员时的重名检查——账号名被一个「已删除的账号」占着的情况。
 *
 * <p>用户名上有唯一键，软删的账号还占着它；{@code SysUser.deleted} 是 {@code @TableLogic}，经 Mapper 数不到已删的行。
 * 此前只数未删除的：撞上已删账号的名字一路走到插库、撞键、回 500「数据访问异常，支持编号 S-…」。
 * 钉住：在用的重名照旧「用户名已存在」；已删的占着 → 一句说清楚的话、不插库；已删的那一份是用显式 SQL 数的。</p>
 */
class SysUserCreateNameTakenTest {

    private static final String USERNAME = "zhangsan";

    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);

    private SysUserService newService() {
        return new SysUserService(userMapper, mock(SysUserRoleMapper.class),
                mock(PasswordEncoder.class), mock(SysConfigService.class),
                mock(BizCustomerMapper.class), mock(BizCustomerShareMapper.class), jdbc, mock(SysRoleMapper.class),
                mock(SeaService.class), mock(SysDeptMapper.class), mock(SysUserOrgMapper.class),
                mock(PermissionCacheService.class), mock(JwtTokenProvider.class),
                mock(com.aigicrm.common.scope.OrgScopeResolver.class),
                mock(SecurityAuditService.class), mock(FormDraftService.class));
    }

    /** 一段必填项都给了的新建请求（重名检查排在必填校验之后） */
    private static SysUser request() {
        SysUser user = new SysUser();
        user.setUsername(USERNAME);
        user.setRealName("测试账号");
        user.setPhone("13900000000");
        user.setRoleIds(List.of(3L));
        return user;
    }

    /** 以「有授角色权限的人」的身份跑一段代码：「能不能授这个角色」那段校验排在重名检查前面，不在这一条的范围里 */
    private static void asSomebodyWhoMayGrantRoles(Runnable action) {
        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(() -> SecurityUtils.hasAuthority("system:role:grant")).thenReturn(true);
            action.run();
        }
    }

    @Test
    void aUsernameTakenByAnAccountInUse_isRefusedWithTheUsualMessage() {
        when(userMapper.selectCount(any())).thenReturn(1L);
        SysUserService service = newService();

        BusinessException ex = assertThrows(BusinessException.class,
                () -> asSomebodyWhoMayGrantRoles(() -> service.create(request())));

        assertEquals("用户名已存在", ex.getMessage());
        verify(userMapper, never()).insert(any(SysUser.class));
    }

    @Test
    void aUsernameTakenByADeletedAccount_isRefusedWithAMessageThatSaysSo_andNothingIsInserted() {
        when(userMapper.selectCount(any())).thenReturn(0L);
        when(jdbc.queryForObject(anyString(), eq(Long.class), eq(USERNAME))).thenReturn(1L);
        SysUserService service = newService();

        BusinessException ex = assertThrows(BusinessException.class, () -> asSomebodyWhoMayGrantRoles(() -> service.create(request())));

        assertTrue(ex.getMessage().startsWith("用户名已被一个已删除的账号占用"), "提示要说清是已删除的账号占着: " + ex.getMessage());
        assertTrue(ex.getMessage().contains("回收站"), "提示要告诉怎么办: " + ex.getMessage());
        verify(userMapper, never()).insert(any(SysUser.class));
    }

    /** 已删的那一份必须用显式 SQL 数：SysUser.deleted 是 @TableLogic，经 Mapper 的查询会自动带上 deleted = 0、永远数不到 */
    @Test
    void deletedAccountsAreCounted_withSqlThatTheLogicDeleteFilterCannotHide() {
        when(userMapper.selectCount(any())).thenReturn(0L);
        when(jdbc.queryForObject(anyString(), eq(Long.class), eq(USERNAME))).thenReturn(0L);
        SysUserService service = newService();

        // 没重名时后面还要过「能不能在这个部门建人」等校验，那些不在这一条的范围里：这里只看查重用的 SQL
        asSomebodyWhoMayGrantRoles(() -> {
            try {
                service.create(request());
            } catch (RuntimeException ignored) {
                // 同上
            }
        });

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForObject(sql.capture(), eq(Long.class), eq(USERNAME));
        assertTrue(sql.getValue().contains("sys_user"), "查的是人员表: " + sql.getValue());
        assertTrue(sql.getValue().contains("username"), "按账号名查: " + sql.getValue());
        assertTrue(sql.getValue().matches("(?s).*deleted\\s*(<>|!=)\\s*0.*"), "条件要是「没删除的除外」: " + sql.getValue());
        assertFalse(sql.getValue().replaceAll("\\s+", " ").contains("deleted = 0"),
                "不能带 deleted = 0（那样已删的永远数不到）: " + sql.getValue());
    }
}
