package com.aigicrm.module.auth.service;

import com.aliyun.dysmsapi20170525.Client;
import com.aigicrm.common.auth.PermEpochService;
import com.aigicrm.common.scope.ModuleScopeModels;
import com.aigicrm.config.SmsConfig;
import com.aigicrm.module.auth.dto.UserInfoResponse;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.mapper.SysGroupMapper;
import com.aigicrm.module.system.mapper.SysMenuMapper;
import com.aigicrm.module.system.mapper.SysPositionMapper;
import com.aigicrm.module.system.mapper.SysRoleMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.module.system.service.RolePermScopeService;
import com.aigicrm.security.JwtTokenProvider;
import com.aigicrm.security.SecurityAuditService;
import com.aigicrm.security.SecurityUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 【PERM-SCOPE-DELTA-20261202 Q3/Q4】/auth/info 下发的数据范围元数据：模块范围码/中文档位/模块中文名/
 * 11 档清单/兜底档位/范围模型/文件域相对范围——全部取后端单一源，双端据此渲染，不各自写死。
 */
class AuthServiceUserInfoScopeTest {

    @AfterEach
    void clearSecurityContext() {
        // SecurityContext 是线程级状态: 不清会让同线程后续测试假红(GlobalExceptionHandlerTest 教训)
        SecurityContextHolder.clearContext();
    }

    @SuppressWarnings("unchecked")
    private AuthService newService(SysUserMapper userMapper, RolePermScopeService rolePermScopeService,
                                   PermEpochService permEpochService) {
        return new AuthService(
                userMapper, mock(SysRoleMapper.class), mock(SysMenuMapper.class),
                mock(SysDeptMapper.class), mock(SysPositionMapper.class), mock(SysGroupMapper.class),
                mock(JwtTokenProvider.class), mock(PasswordEncoder.class), mock(RedisTemplate.class), mock(Client.class),
                mock(SmsConfig.class), mock(SecurityAuditService.class), permEpochService,
                rolePermScopeService);
    }

    private void loginAs(long userId, String dataScope) {
        SecurityUser su = new SecurityUser();
        su.setUserId(userId);
        su.setUsername("u" + userId);
        su.setDataScope(dataScope);
        su.setDataScopes(new ArrayList<>(List.of(dataScope)));
        su.setRoleCodes(new ArrayList<>(List.of("sales")));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(su, null, List.of()));
    }

    @Test
    @SuppressWarnings("unchecked")
    void getUserInfo_shipsScopeMetadataFromTheSingleSource() {
        SysUserMapper userMapper = mock(SysUserMapper.class);
        RolePermScopeService rolePermScopeService = mock(RolePermScopeService.class);
        PermEpochService permEpochService = mock(PermEpochService.class);

        SysUser user = new SysUser();
        user.setId(7L);
        user.setUsername("u7");
        user.setRealName("七");
        when(userMapper.selectById(7L)).thenReturn(user);
        when(permEpochService.current()).thenReturn(5L);
        // 角色级基础范围是"本大区及以下", 但 (customer,view) 按码配成了"本大区"(本级)——界面必须显示按码生效的那档
        when(rolePermScopeService.effectiveScopeCode(any(), eq("customer"), eq("view"))).thenReturn("region_only");
        when(rolePermScopeService.effectiveScopeCode(any(), eq("reminder"), eq("view"))).thenReturn("self");
        loginAs(7L, "region");

        UserInfoResponse r = newService(userMapper, rolePermScopeService, permEpochService).getUserInfo();

        // 模块清单与顺序 = ModuleScopeModels 模块层
        List<String> expectedModules = new ArrayList<>(ModuleScopeModels.moduleModels().keySet());
        assertEquals(expectedModules, new ArrayList<>(r.getModuleScopes().keySet()));
        assertEquals("region_only", r.getModuleScopes().get("customer"));
        assertEquals("本大区", r.getModuleScopeLabels().get("customer"), "中文档位由后端翻译");
        assertEquals("仅本人", r.getModuleScopeLabels().get("reminder"));
        assertEquals("本大区", r.getModuleScopeLabels().get("statistics"), "统计看板跟随客户查看");
        // 非档位模块不显示档位名(默认范围行的档位会按通配落到这些槽上), 显示"范围在哪配"的短标签
        assertEquals("按公海池名单", r.getModuleScopeLabels().get("sea"));
        assertEquals("按激励专项授权", r.getModuleScopeLabels().get("incentive"));
        assertEquals("按文件夹权限", r.getModuleScopeLabels().get("file"));
        assertEquals(ModuleScopeModels.shortLabels(), r.getScopeModelShortLabels());
        // 角色级字段仍保留(兼容), 但不再是界面口径
        assertEquals("region", r.getDataScope());

        assertEquals("客户", r.getScopeModuleLabels().get("customer"));
        assertEquals(ModuleScopeModels.moduleModels().keySet(), r.getScopeModuleLabels().keySet());

        assertEquals(11, r.getScopeTiers().size(), "11 档清单");
        assertEquals("all", r.getScopeTiers().get(0).get("value"), "首档=全公司");
        assertEquals(Boolean.TRUE, r.getScopeTiers().get(0).get("anchorOptional"));
        assertEquals("self", r.getScopeTiers().get(10).get("value"), "末档=仅本人");
        assertEquals(Boolean.FALSE, r.getScopeTiers().get(10).get("anchorOptional"),
                "按人的档位不可选组织锚点");
        assertEquals("self", r.getScopeDefault(), "兜底档位=仅本人");

        // 范围模型: 模块层 + 档位槽层
        assertEquals(ModuleScopeModels.TIER, r.getScopeModels().get("customer"));
        assertEquals(ModuleScopeModels.GRANT, r.getScopeModels().get("incentive"));
        assertEquals(ModuleScopeModels.TIER, r.getScopeModels().get("incentive:stats_view"),
                "四项激励统计是独立档位槽, 不能被模块层的专项授权盖掉");
        assertEquals(ModuleScopeModels.POOL, r.getScopeModels().get("sea"));
        assertEquals(ModuleScopeModels.FOLDER, r.getScopeModels().get("file"));
        assertTrue(r.getScopeModelLabels().containsKey(ModuleScopeModels.POOL));
        assertTrue(r.getScopeModelLabels().containsKey(ModuleScopeModels.GRANT));
        assertTrue(r.getScopeModelLabels().containsKey(ModuleScopeModels.FOLDER));

        // 文件授权相对范围: 不限 + 全部档位里除全公司外的 10 档(PERM-SCOPE-DELTA-20261206 R1; 顺序同枚举, 由宽到窄)
        assertEquals(11, r.getFileRelativeLevels().size());
        assertEquals(Boolean.TRUE, r.getFileRelativeLevels().get(0).get("unlimited"));
        assertEquals("本办事处及以下", r.getFileRelativeLevels().get(4).get("label"), "dept/office 文案与 11 档同源");
        assertEquals("仅本人", r.getFileRelativeLevels().get(10).get("label"), "末档=仅本人");
        assertEquals(5L, r.getPermEpoch());
    }

    @Test
    void getUserInfo_whenEffectiveCodeIsNull_labelsFallBackToDefaultTier() {
        SysUserMapper userMapper = mock(SysUserMapper.class);
        RolePermScopeService rolePermScopeService = mock(RolePermScopeService.class);
        SysUser user = new SysUser();
        user.setId(9L);
        when(userMapper.selectById(9L)).thenReturn(user);
        loginAs(9L, "self");

        UserInfoResponse r = newService(userMapper, rolePermScopeService, mock(PermEpochService.class)).getUserInfo();

        // 解析不出范围码时按兜底档位下发(码与文案都不缺), 不抛 NPE
        assertEquals(ModuleScopeModels.defaultTier(), r.getDataScope());
        assertEquals(ModuleScopeModels.defaultTier(), r.getModuleScopes().get("customer"));
        assertEquals("仅本人", r.getModuleScopeLabels().get("customer"));
        assertEquals(ModuleScopeModels.defaultTier(), r.getScopeDefault());
    }
}
