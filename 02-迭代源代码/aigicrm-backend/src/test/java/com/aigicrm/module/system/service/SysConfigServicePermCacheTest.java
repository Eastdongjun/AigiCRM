package com.aigicrm.module.system.service;

import com.aigicrm.common.auth.AuthorizationService;
import com.aigicrm.common.auth.PermEpochService;
import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.system.entity.SysConfig;
import com.aigicrm.module.system.mapper.SysConfigMapper;
import com.aigicrm.module.system.mapper.SysRuleVersionMapper;
import com.aigicrm.security.SecurityAuditService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 权限语义配置变更：读模式缓存必须同步失效并推进 epoch。
 * 【PERM-SCOPE-DELTA-20261202 Q1】上级/负责人两个系统级开关已下线：解析器不再读取、配置服务不再依赖
 * OrgScopeResolver；对这两键的写入只剩 admin-only 守卫 + 审计 + epoch 推进（兼容旧客户端）。
 */
class SysConfigServicePermCacheTest {

    private final SysConfigMapper configMapper = mock(SysConfigMapper.class);
    private final SysRuleVersionMapper ruleVersionMapper = mock(SysRuleVersionMapper.class);
    private final AuthorizationService authorizationService = mock(AuthorizationService.class);
    private final SecurityAuditService securityAudit = mock(SecurityAuditService.class);
    private final PermEpochService epoch = mock(PermEpochService.class);

    @SuppressWarnings("unchecked")
    private SysConfigService newService() {
        ObjectProvider<AuthorizationService> authProvider = mock(ObjectProvider.class);
        ObjectProvider<PermEpochService> epochProvider = mock(ObjectProvider.class);
        when(authProvider.getIfAvailable()).thenReturn(authorizationService);
        when(epochProvider.getIfAvailable()).thenReturn(epoch);
        return new SysConfigService(configMapper, ruleVersionMapper, authProvider, securityAudit, epochProvider);
    }

    @Test
    void permReadSwitchChange_evictsReadModeAndBumpsEpoch() {
        SysConfigService svc = newService();
        SysConfig existing = new SysConfig();
        existing.setConfigKey("perm.read.customer");
        existing.setConfigValue("old");
        SysConfig incoming = new SysConfig();
        incoming.setConfigKey("perm.read.customer");
        incoming.setConfigValue("new");

        ReflectionTestUtils.invokeMethod(svc, "applyExistingConfig", incoming, existing);

        verify(authorizationService).evictReadMode();
        verify(epoch).markChanged();
    }

    @Test
    void retiredSwitchWrite_isAuditedAndBumpsEpoch() {
        SysConfigService svc = newService();
        SysConfig existing = new SysConfig();
        existing.setConfigKey(OrgScopeResolver.KEY_SUPERIOR_SEE_SUBORDINATE);
        existing.setConfigValue("false");
        SysConfig incoming = new SysConfig();
        incoming.setConfigKey(OrgScopeResolver.KEY_SUPERIOR_SEE_SUBORDINATE);
        incoming.setConfigValue("true");

        ReflectionTestUtils.invokeMethod(svc, "applyExistingConfig", incoming, existing);

        // 旧客户端写已下线的开关: 仍留审计痕迹并推进 epoch(双端刷新一次无害), 但不会再改变任何人的可见范围
        verify(epoch).markChanged();
        verify(securityAudit).permissionChange(argThat("perm_switch_changed"::equals), anyString());
    }
}
