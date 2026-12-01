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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 【P4.2 2026-11-27】权限语义配置变更：读模式/范围开关缓存必须同步失效并推进 epoch。 */
class SysConfigServicePermCacheTest {

    private final SysConfigMapper configMapper = mock(SysConfigMapper.class);
    private final SysRuleVersionMapper ruleVersionMapper = mock(SysRuleVersionMapper.class);
    private final AuthorizationService authorizationService = mock(AuthorizationService.class);
    private final OrgScopeResolver orgScopeResolver = mock(OrgScopeResolver.class);
    private final SecurityAuditService securityAudit = mock(SecurityAuditService.class);
    private final PermEpochService epoch = mock(PermEpochService.class);

    @SuppressWarnings("unchecked")
    private SysConfigService newService() {
        ObjectProvider<AuthorizationService> authProvider = mock(ObjectProvider.class);
        ObjectProvider<OrgScopeResolver> scopeProvider = mock(ObjectProvider.class);
        ObjectProvider<PermEpochService> epochProvider = mock(ObjectProvider.class);
        when(authProvider.getIfAvailable()).thenReturn(authorizationService);
        when(scopeProvider.getIfAvailable()).thenReturn(orgScopeResolver);
        when(epochProvider.getIfAvailable()).thenReturn(epoch);
        return new SysConfigService(configMapper, ruleVersionMapper, authProvider, scopeProvider, securityAudit, epochProvider);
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
        verify(orgScopeResolver).evictSwitchCache();
        verify(epoch).markChanged();
    }

    @Test
    void scopeSwitchChange_evictsSwitchCacheAndBumpsEpoch() {
        SysConfigService svc = newService();
        SysConfig existing = new SysConfig();
        existing.setConfigKey(OrgScopeResolver.KEY_SUPERIOR_SEE_SUBORDINATE);
        existing.setConfigValue("false");
        SysConfig incoming = new SysConfig();
        incoming.setConfigKey(OrgScopeResolver.KEY_SUPERIOR_SEE_SUBORDINATE);
        incoming.setConfigValue("true");

        ReflectionTestUtils.invokeMethod(svc, "applyExistingConfig", incoming, existing);

        verify(orgScopeResolver).evictSwitchCache();
        verify(epoch).markChanged();
        verify(securityAudit).permissionChange(argThat("perm_switch_changed"::equals), org.mockito.ArgumentMatchers.anyString());
    }
}
