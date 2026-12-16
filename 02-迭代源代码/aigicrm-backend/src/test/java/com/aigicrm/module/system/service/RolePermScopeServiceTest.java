package com.aigicrm.module.system.service;

import com.aigicrm.security.SecurityUser;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 角色-模块-动作 数据范围: effectiveScopes 默认/配置逻辑 */
class RolePermScopeServiceTest {

    private SecurityUser user(String... roleCodes) {
        SecurityUser u = new SecurityUser();
        u.setUserId(1L);
        u.setRoleCodes(new java.util.ArrayList<>(List.of(roleCodes)));
        u.setDataScopes(List.of("dept"));
        u.setDataScope("dept");
        return u;
    }

    @Test
    void effectiveScopes_noConfig_view_fallsBackToRoleDataScope() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(contains("scope_level"), eq(String.class), eq("admin"), eq("customer"), eq("view")))
                .thenReturn(List.of());
        RolePermScopeService svc = new RolePermScopeService(jdbc, mock(com.aigicrm.security.PermissionCacheService.class),
                mock(com.aigicrm.module.system.mapper.SysRuleVersionMapper.class),
                mock(com.aigicrm.common.auth.PermActionRegistry.class));
        assertEquals(List.of("dept"), svc.effectiveScopes(user("admin"), "customer", "view"),
                "查看未配置范围 → 沿用角色 data_scope");
    }

    @Test
    void effectiveScopes_noConfig_edit_defaultsSelf() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(contains("scope_level"), eq(String.class), eq("admin"), eq("customer"), eq("edit")))
                .thenReturn(List.of());
        RolePermScopeService svc = new RolePermScopeService(jdbc, mock(com.aigicrm.security.PermissionCacheService.class),
                mock(com.aigicrm.module.system.mapper.SysRuleVersionMapper.class),
                mock(com.aigicrm.common.auth.PermActionRegistry.class));
        assertEquals(List.of("self"), svc.effectiveScopes(user("admin"), "customer", "edit"),
                "编辑未配置范围 → 默认仅本人(兼容现状)");
    }

    @Test
    void effectiveScopes_configured_usesRoleScope() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(contains("scope_level"), eq(String.class), eq("xingzheng"), eq("customer"), eq("delete")))
                .thenReturn(List.of("dept"));
        RolePermScopeService svc = new RolePermScopeService(jdbc, mock(com.aigicrm.security.PermissionCacheService.class),
                mock(com.aigicrm.module.system.mapper.SysRuleVersionMapper.class),
                mock(com.aigicrm.common.auth.PermActionRegistry.class));
        assertEquals(List.of("dept"), svc.effectiveScopes(user("xingzheng"), "customer", "delete"),
                "已配置范围 → 用配置值");
    }

    @Test
    void updateRoleScopes_upsertsConfig() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RolePermScopeService svc = new RolePermScopeService(jdbc, mock(com.aigicrm.security.PermissionCacheService.class),
                mock(com.aigicrm.module.system.mapper.SysRuleVersionMapper.class),
                mock(com.aigicrm.common.auth.PermActionRegistry.class));
        svc.updateScopes(com.aigicrm.common.scope.ScopeConfig.ASSIGNEE_ROLE, "xingzheng", List.of(
                Map.of("module", "customer", "action", "delete", "scopeLevel", "dept")));
        verify(jdbc).update(contains("INSERT INTO role_perm_scope"),
                eq("xingzheng"), eq("ROLE"), eq("xingzheng"), eq("customer"), eq("delete"), eq("dept"), eq("OWNER"));
    }

    /**
     * 【审查 perm-5 2026-10-18】同键切换锚点: 写入前必须清理其它锚点旧行,
     * 否则旧唯一键(含 anchor)不会命中, 两条锚点并存 → anchorOf 取第一条无排序。
     */
    @Test
    void updateScopes_switchingAnchor_removesConflictingAnchorRows() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RolePermScopeService svc = new RolePermScopeService(jdbc, mock(com.aigicrm.security.PermissionCacheService.class),
                mock(com.aigicrm.module.system.mapper.SysRuleVersionMapper.class),
                mock(com.aigicrm.common.auth.PermActionRegistry.class));

        svc.updateScopes(com.aigicrm.common.scope.ScopeConfig.ASSIGNEE_ROLE, "xingzheng",
                List.of(Map.of("module", "customer", "action", "view",
                        "scopeLevel", "dept", "anchor", "ORG")));

        org.mockito.InOrder inOrder = org.mockito.Mockito.inOrder(jdbc);
        inOrder.verify(jdbc).update(contains("DELETE FROM role_perm_scope"),
                eq("ROLE"), eq("xingzheng"), eq("customer"), eq("view"), eq("ORG"));
        inOrder.verify(jdbc).update(contains("INSERT INTO role_perm_scope"),
                eq("xingzheng"), eq("ROLE"), eq("xingzheng"), eq("customer"), eq("view"), eq("dept"), eq("ORG"));
    }

    /** 读取锚点带确定性排序(id ASC), 历史重复行取最早一条 */
    @Test
    void anchorOf_readsEarliestDeterministically() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RolePermScopeService svc = new RolePermScopeService(jdbc, mock(com.aigicrm.security.PermissionCacheService.class),
                mock(com.aigicrm.module.system.mapper.SysRuleVersionMapper.class),
                mock(com.aigicrm.common.auth.PermActionRegistry.class));
        when(jdbc.queryForList(contains("SELECT anchor"), eq(String.class), eq("xingzheng"), eq("customer"), eq("view")))
                .thenReturn(List.of("ORG"));

        com.aigicrm.common.scope.ScopeRequest.AnchorType anchor =
                svc.anchorOf(user("xingzheng"), "customer", "view");

        assertEquals(com.aigicrm.common.scope.ScopeRequest.AnchorType.ORG, anchor);
        // 【PERM-SCOPE-DELTA-20261202】anchorOf 先读生效档位(判断是否按人档)再读锚点: 两次读表都必须确定性排序
        org.mockito.ArgumentCaptor<String> sql = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(jdbc, org.mockito.Mockito.atLeastOnce()).queryForList(sql.capture(), eq(String.class), eq("xingzheng"), eq("customer"), eq("view"));
        org.junit.jupiter.api.Assertions.assertFalse(sql.getAllValues().isEmpty());
        for (String s : sql.getAllValues()) {
            org.junit.jupiter.api.Assertions.assertTrue(s.contains("ORDER BY id ASC"),
                    "范围/锚点读取必须确定性排序: " + s);
        }
        org.junit.jupiter.api.Assertions.assertTrue(
                sql.getAllValues().stream().anyMatch(s -> s.contains("SELECT anchor")), "其中一次是锚点读取");
    }

    /** 范围读取同样带确定性排序(id ASC) */
    @Test
    void lookup_readsEarliestDeterministically() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RolePermScopeService svc = new RolePermScopeService(jdbc, mock(com.aigicrm.security.PermissionCacheService.class),
                mock(com.aigicrm.module.system.mapper.SysRuleVersionMapper.class),
                mock(com.aigicrm.common.auth.PermActionRegistry.class));
        when(jdbc.queryForList(contains("SELECT scope_level"), eq(String.class), eq("xingzheng"), eq("customer"), eq("view")))
                .thenReturn(List.of("dept"));

        assertEquals("dept", svc.lookup("xingzheng", "customer", "view"));
        org.mockito.ArgumentCaptor<String> sql = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForList(sql.capture(), eq(String.class), eq("xingzheng"), eq("customer"), eq("view"));
        org.junit.jupiter.api.Assertions.assertTrue(sql.getValue().contains("ORDER BY id ASC"),
                "范围读取必须确定性排序: " + sql.getValue());
    }

    // ===== 【T7 2026-11-12】写入面档位校验: 死档拒配 400, 活档(15)全放行 =====

    @Test
    void updateScopes_deadAxisRejectedWith400() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RolePermScopeService svc = new RolePermScopeService(jdbc, mock(com.aigicrm.security.PermissionCacheService.class),
                mock(com.aigicrm.module.system.mapper.SysRuleVersionMapper.class),
                mock(com.aigicrm.common.auth.PermActionRegistry.class));
        // incentive|view 是生产死档(激励可见性走 grant 表)——写入面必须 400 拒绝, 防新增死配置
        List<Map<String, Object>> dead = List.of(Map.of("module", "incentive", "action", "view", "scopeLevel", "dept"));
        com.aigicrm.common.BusinessException ex = org.junit.jupiter.api.Assertions.assertThrows(
                com.aigicrm.common.BusinessException.class, () -> svc.updateScopes("ROLE", "06", dead));
        org.junit.jupiter.api.Assertions.assertTrue(String.valueOf(ex.getMessage()).contains("后端未消费"),
                "死档拒绝文案应说明原因: " + ex.getMessage());
    }

    @Test
    void updateScopes_consumedAxisAccepted() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RolePermScopeService svc = new RolePermScopeService(jdbc, mock(com.aigicrm.security.PermissionCacheService.class),
                mock(com.aigicrm.module.system.mapper.SysRuleVersionMapper.class),
                mock(com.aigicrm.common.auth.PermActionRegistry.class));
        // 活档抽样(incentive|stats_view 拍板B档 + approval|view/reminder|view 两个易漏档)不抛且落库
        svc.updateScopes("ROLE", "06", List.of(
                Map.of("module", "incentive", "action", "stats_view", "scopeLevel", "dept"),
                Map.of("module", "approval", "action", "view", "scopeLevel", "self"),
                Map.of("module", "reminder", "action", "view", "scopeLevel", "all")));
        org.mockito.Mockito.verify(jdbc, org.mockito.Mockito.atLeast(3)).update(
                org.mockito.ArgumentMatchers.contains("INSERT INTO role_perm_scope"),
                org.mockito.ArgumentMatchers.<Object>any(), org.mockito.ArgumentMatchers.<Object>any(),
                org.mockito.ArgumentMatchers.<Object>any(), org.mockito.ArgumentMatchers.<Object>any(),
                org.mockito.ArgumentMatchers.<Object>any(), org.mockito.ArgumentMatchers.<Object>any(),
                org.mockito.ArgumentMatchers.<Object>any());
    }


    @Test
    void updateScopes_roleCustomWithoutOrgs_rejected400() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RolePermScopeService svc = new RolePermScopeService(jdbc, mock(com.aigicrm.security.PermissionCacheService.class),
                mock(com.aigicrm.module.system.mapper.SysRuleVersionMapper.class),
                mock(com.aigicrm.common.auth.PermActionRegistry.class));
        when(jdbc.queryForObject(contains("sys_role_org"), eq(Integer.class), eq("06"))).thenReturn(0);
        com.aigicrm.common.BusinessException ex = org.junit.jupiter.api.Assertions.assertThrows(
                com.aigicrm.common.BusinessException.class, () -> svc.updateScopes("ROLE", "06",
                        List.of(Map.of("module", "customer", "action", "view", "scopeLevel", "custom"))));
        org.junit.jupiter.api.Assertions.assertEquals(400, ex.getCode());
        // 【PERM-SCOPE-DELTA-20261206 R3】报错指到组织集合现在的入口(权限中心), 不再指向已不可写的角色管理弹窗
        String msg = String.valueOf(ex.getMessage());
        org.junit.jupiter.api.Assertions.assertTrue(msg.contains("自定义范围需先"));
        org.junit.jupiter.api.Assertions.assertTrue(msg.contains("权限中心"), "实际: " + msg);
        org.junit.jupiter.api.Assertions.assertFalse(msg.contains("角色管理"), "实际: " + msg);
    }

    @Test
    void updateScopes_roleRegionWithoutAncestor_rejected400() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RolePermScopeService svc = new RolePermScopeService(jdbc, mock(com.aigicrm.security.PermissionCacheService.class),
                mock(com.aigicrm.module.system.mapper.SysRuleVersionMapper.class),
                mock(com.aigicrm.common.auth.PermActionRegistry.class));
        when(jdbc.queryForList(contains("SELECT u.id"), eq(Long.class), eq("06")))
                .thenReturn(java.util.List.of());
        com.aigicrm.common.BusinessException ex = org.junit.jupiter.api.Assertions.assertThrows(
                com.aigicrm.common.BusinessException.class, () -> svc.updateScopes("ROLE", "06",
                        List.of(Map.of("module", "customer", "action", "view", "scopeLevel", "region"))));
        org.junit.jupiter.api.Assertions.assertEquals(400, ex.getCode());
        org.junit.jupiter.api.Assertions.assertTrue(String.valueOf(ex.getMessage()).contains("大区"));
    }

    /**
     * 【R2-FABUSHI-SCOPE-001 防复发 2026-11-22】USER/POSITION 级通配（module=*、action=*）会遮蔽角色模块级
     * 范围（历史导致法布施书籍 PDF 403），写入面必须显式拒绝并给出可操作原因。
     */
    @Test
    void updateScopes_userWildcardRejectedWithSpecificReason() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RolePermScopeService svc = new RolePermScopeService(jdbc, mock(com.aigicrm.security.PermissionCacheService.class),
                mock(com.aigicrm.module.system.mapper.SysRuleVersionMapper.class),
                mock(com.aigicrm.common.auth.PermActionRegistry.class));
        com.aigicrm.common.BusinessException ex = org.junit.jupiter.api.Assertions.assertThrows(
                com.aigicrm.common.BusinessException.class, () -> svc.updateScopes(
                        com.aigicrm.common.scope.ScopeConfig.ASSIGNEE_USER, "40",
                        List.of(Map.of("module", "*", "action", "*", "scopeLevel", "team"))));
        org.junit.jupiter.api.Assertions.assertEquals(400, ex.getCode());
        org.junit.jupiter.api.Assertions.assertEquals("SCOPE_WILDCARD_FORBIDDEN", ex.getErrorCode());
        org.junit.jupiter.api.Assertions.assertTrue(String.valueOf(ex.getMessage()).contains("遮蔽角色模块级范围"));
        org.mockito.Mockito.verifyNoInteractions(jdbc);
    }

    /** POSITION 级与 USER 同权（USER>POSITION>ROLE），同样拒绝通配。 */
    @Test
    void updateScopes_positionWildcardRejectedWithSpecificReason() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RolePermScopeService svc = new RolePermScopeService(jdbc, mock(com.aigicrm.security.PermissionCacheService.class),
                mock(com.aigicrm.module.system.mapper.SysRuleVersionMapper.class),
                mock(com.aigicrm.common.auth.PermActionRegistry.class));
        com.aigicrm.common.BusinessException ex = org.junit.jupiter.api.Assertions.assertThrows(
                com.aigicrm.common.BusinessException.class, () -> svc.updateScopes(
                        com.aigicrm.common.scope.ScopeConfig.ASSIGNEE_POSITION, "7",
                        List.of(Map.of("module", "*", "action", "*", "scopeLevel", "self"))));
        org.junit.jupiter.api.Assertions.assertEquals("SCOPE_WILDCARD_FORBIDDEN", ex.getErrorCode());
        org.mockito.Mockito.verifyNoInteractions(jdbc);
    }

    // ===== 【BUG-20261205-035】清空 / 删除 / 改名范围配置后，权限失效必须在提交后真的执行 =====

    /** 真实的 PermissionCacheService（Redis 与组织同步给桩）：版本号递增只发生在它注册的 afterCommit 回调里 */
    @SuppressWarnings("unchecked")
    private static com.aigicrm.security.PermissionCacheService realCacheService(
            com.aigicrm.common.auth.PermEpochService epochService) {
        org.springframework.beans.factory.ObjectProvider<com.aigicrm.common.auth.PermEpochService> epochProvider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(epochProvider.getIfAvailable()).thenReturn(epochService);
        return new com.aigicrm.security.PermissionCacheService(
                mock(org.springframework.data.redis.core.RedisTemplate.class),
                mock(com.aigicrm.module.system.mapper.SysRoleMapper.class),
                mock(com.aigicrm.module.system.mapper.SysUserPositionMapper.class),
                epochProvider,
                mock(org.springframework.beans.factory.ObjectProvider.class));
    }

    /** 模拟 Spring 提交：只触发「这一刻已注册」的回调快照，回调里新注册的不会再执行（真实容器的语义）；清理由调用方的 finally 做 */
    private static void commitNow() {
        for (org.springframework.transaction.support.TransactionSynchronization s
                : org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations()) {
            s.afterCommit();
        }
    }

    private void assertPermEpochBumpsAfterCommit(java.util.function.Consumer<RolePermScopeService> write) {
        com.aigicrm.common.auth.PermEpochService epochService = mock(com.aigicrm.common.auth.PermEpochService.class);
        RolePermScopeService svc = new RolePermScopeService(mock(JdbcTemplate.class), realCacheService(epochService),
                mock(com.aigicrm.module.system.mapper.SysRuleVersionMapper.class),
                mock(com.aigicrm.common.auth.PermActionRegistry.class));
        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        try {
            write.accept(svc);
            // 事务内不提前失效：提交前清缓存会被并发请求用旧数据重建
            verify(epochService, org.mockito.Mockito.never()).markChanged();
            commitNow();
            // 提交后版本号必须递增：双端据此刷新范围显示（此前三处写法在回调里二次注册，这一步永远不发生）
            verify(epochService).markChanged();
        } finally {
            if (org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
                org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
            }
        }
    }

    /** 恢复默认范围（空列表保存）：提交后权限版本号必须递增 */
    @Test
    void clearScopes_bumpsPermEpochAfterCommit() {
        assertPermEpochBumpsAfterCommit(svc -> svc.updateScopes(
                com.aigicrm.common.scope.ScopeConfig.ASSIGNEE_ROLE, "sales", List.of()));
    }

    /** 角色删除 / 重置时清掉全部范围配置：提交后权限版本号必须递增 */
    @Test
    void deleteRoleScopes_bumpsPermEpochAfterCommit() {
        assertPermEpochBumpsAfterCommit(svc -> svc.deleteRoleScopes("sales"));
    }

    /** 角色码改名迁移范围配置：提交后权限版本号必须递增 */
    @Test
    void renameRoleCode_bumpsPermEpochAfterCommit() {
        assertPermEpochBumpsAfterCommit(svc -> svc.renameRoleCode("old_code", "new_code"));
    }

    /** 没有事务时（同步未激活）清空范围：失效立即执行，不必等提交 */
    @Test
    void clearScopes_withoutTransaction_evictsImmediately() {
        com.aigicrm.common.auth.PermEpochService epochService = mock(com.aigicrm.common.auth.PermEpochService.class);
        RolePermScopeService svc = new RolePermScopeService(mock(JdbcTemplate.class), realCacheService(epochService),
                mock(com.aigicrm.module.system.mapper.SysRuleVersionMapper.class),
                mock(com.aigicrm.common.auth.PermActionRegistry.class));
        svc.updateScopes(com.aigicrm.common.scope.ScopeConfig.ASSIGNEE_ROLE, "sales", List.of());
        verify(epochService).markChanged();
    }

    // ===== 【TEST-GAP-PC-DEFECTS-DELTA-20261216 · CHK-20261215-04】perm_version 列 =====

    private static final String BUMP_EVERYONE = "UPDATE sys_user SET perm_version = perm_version + 1";

    /**
     * 范围配置的四个保存入口都要把全员的 perm_version + 1（缓存漏清 / Redis 写失败时的兜底：登录态里的版本号和库里对不上就重新装载）。
     * 上面几条只断言了「权限纪元」变了、没断言这一列——整体检查把 bumpAllPermVersions 里那句 SQL 去掉，那几条照样绿。
     * 每个入口各写一次，而且只写一次（批量保存 N 条配置不在循环里重复 UPDATE）。
     */
    @org.junit.jupiter.params.ParameterizedTest(name = "{0}")
    @org.junit.jupiter.params.provider.MethodSource("scopeWrites")
    void everyScopeWrite_bumpsEveryUsersPermVersionColumn_once(String what,
                                                               java.util.function.Consumer<RolePermScopeService> write) {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RolePermScopeService svc = new RolePermScopeService(jdbc, mock(com.aigicrm.security.PermissionCacheService.class),
                mock(com.aigicrm.module.system.mapper.SysRuleVersionMapper.class),
                mock(com.aigicrm.common.auth.PermActionRegistry.class));

        write.accept(svc);

        verify(jdbc, org.mockito.Mockito.times(1)).update(BUMP_EVERYONE);
    }

    static java.util.stream.Stream<org.junit.jupiter.params.provider.Arguments> scopeWrites() {
        String role = com.aigicrm.common.scope.ScopeConfig.ASSIGNEE_ROLE;
        return java.util.stream.Stream.of(
                org.junit.jupiter.params.provider.Arguments.of("保存若干条范围配置",
                        (java.util.function.Consumer<RolePermScopeService>) svc -> svc.updateScopes(role, "sales", List.of(
                                Map.of("module", "customer", "action", "view", "scopeLevel", "dept")))),
                org.junit.jupiter.params.provider.Arguments.of("空列表保存 = 恢复默认",
                        (java.util.function.Consumer<RolePermScopeService>) svc -> svc.updateScopes(role, "sales", List.of())),
                org.junit.jupiter.params.provider.Arguments.of("删除角色的全部范围配置",
                        (java.util.function.Consumer<RolePermScopeService>) svc -> svc.deleteRoleScopes("sales")),
                org.junit.jupiter.params.provider.Arguments.of("角色码改名迁移范围配置",
                        (java.util.function.Consumer<RolePermScopeService>) svc -> svc.renameRoleCode("old_code", "new_code")));
    }

    // ===== 【PERM-SCOPE-DELTA-20261202】Q2 以人为锚档位恒 OWNER / Q3 三个新档位 / 角色默认范围行 =====

    private RolePermScopeService svc(JdbcTemplate jdbc) {
        return new RolePermScopeService(jdbc, mock(com.aigicrm.security.PermissionCacheService.class),
                mock(com.aigicrm.module.system.mapper.SysRuleVersionMapper.class),
                mock(com.aigicrm.common.auth.PermActionRegistry.class));
    }

    /** 多角色并集里只要有一档按人(仅本人/直接下级/下级链), anchorOf 恒 OWNER——即使配置行存的是 ORG */
    @Test
    void anchorOf_personTierMixedWithOrgTier_returnsOwner() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RolePermScopeService svc = svc(jdbc);
        // 角色 sales=仅本人, manager=本办事处(及以下); 两个角色的锚点行存的都是 ORG
        when(jdbc.queryForList(contains("SELECT scope_level"), eq(String.class), eq("sales"), eq("customer"), eq("view")))
                .thenReturn(List.of("self"));
        when(jdbc.queryForList(contains("SELECT scope_level"), eq(String.class), eq("manager"), eq("customer"), eq("view")))
                .thenReturn(List.of("office"));
        when(jdbc.queryForList(contains("SELECT anchor"), eq(String.class), eq("sales"), eq("customer"), eq("view")))
                .thenReturn(List.of("ORG"));
        when(jdbc.queryForList(contains("SELECT anchor"), eq(String.class), eq("manager"), eq("customer"), eq("view")))
                .thenReturn(List.of("ORG"));
        SecurityUser u = user("sales", "manager");
        assertEquals(com.aigicrm.common.scope.ScopeRequest.AnchorType.OWNER,
                svc.anchorOf(u, "customer", "view"), "并集含按人档 → 按负责人(不把'仅本人'放大成本部门)");
    }

    /** 纯组织档位并集仍尊重配置的 ORG 锚(按客户归属组织过滤是可选项) */
    @Test
    void anchorOf_orgTiersOnly_keepsConfiguredOrgAnchor() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RolePermScopeService svc = svc(jdbc);
        when(jdbc.queryForList(contains("SELECT scope_level"), eq(String.class), eq("sales"), eq("customer"), eq("view")))
                .thenReturn(List.of("region_only"));
        when(jdbc.queryForList(contains("SELECT scope_level"), eq(String.class), eq("manager"), eq("customer"), eq("view")))
                .thenReturn(List.of("office"));
        when(jdbc.queryForList(contains("SELECT anchor"), eq(String.class), eq("sales"), eq("customer"), eq("view")))
                .thenReturn(List.of("ORG"));
        assertEquals(com.aigicrm.common.scope.ScopeRequest.AnchorType.ORG,
                svc.anchorOf(user("sales", "manager"), "customer", "view"));
    }

    /** 三个按人档位逐个验证: 存量把锚点写成 ORG 也按 OWNER 回 */
    @Test
    void anchorOf_eachPersonTierForcesOwner() {
        for (String tier : List.of("self", "direct", "team")) {
            JdbcTemplate jdbc = mock(JdbcTemplate.class);
            RolePermScopeService svc = svc(jdbc);
            when(jdbc.queryForList(contains("SELECT scope_level"), eq(String.class), eq("xingzheng"), eq("customer"), eq("view")))
                    .thenReturn(List.of(tier));
            when(jdbc.queryForList(contains("SELECT anchor"), eq(String.class), eq("xingzheng"), eq("customer"), eq("view")))
                    .thenReturn(List.of("ORG"));
            assertEquals(com.aigicrm.common.scope.ScopeRequest.AnchorType.OWNER,
                    svc.anchorOf(user("xingzheng"), "customer", "view"), "档位 " + tier);
        }
    }

    /** 未单独配置时回退角色基础范围: 角色是"仅本人"→锚点恒 OWNER(E2-S3 场景) */
    @Test
    void anchorOf_unconfiguredRoleWithSelfDataScope_returnsOwner() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RolePermScopeService svc = svc(jdbc);
        when(jdbc.queryForList(contains("SELECT scope_level"), eq(String.class), eq("sales"), eq("customer"), eq("view")))
                .thenReturn(List.of());
        SecurityUser u = user("sales");
        u.setDataScope("self");
        u.setDataScopes(List.of("self"));
        assertEquals(com.aigicrm.common.scope.ScopeRequest.AnchorType.OWNER,
                svc.anchorOf(u, "customer", "view"));
        assertEquals("self", svc.effectiveScopeCode(u, "customer", "view"));
    }

    /** 保存: 按人档位即使请求带 ORG 也落 OWNER; 组织档位保留请求的锚点 */
    @Test
    void updateScopes_personTierIgnoresOrgAnchor() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RolePermScopeService svc = svc(jdbc);
        for (String tier : List.of("self", "direct", "team")) {
            svc.updateScopes(com.aigicrm.common.scope.ScopeConfig.ASSIGNEE_ROLE, "sales", List.of(Map.of(
                    "module", "customer", "action", "view", "scopeLevel", tier, "anchor", "ORG")));
            verify(jdbc).update(contains("INSERT INTO role_perm_scope"),
                    eq("sales"), eq("ROLE"), eq("sales"), eq("customer"), eq("view"), eq(tier), eq("OWNER"));
        }
    }

    /** 保存: 三个新档位(本大区·本级/本办事处·本级/本人及直接下级)与"本部门"精确档都放行落库 */
    @Test
    void updateScopes_newTiersAccepted() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RolePermScopeService svc = svc(jdbc);
        // 角色成员 1 在部门 10(办事处 3 之下): 大区/办事处祖先齐全 → 本级档的角色保存面校验通过
        when(jdbc.queryForList(contains("SELECT u.id"), eq(Long.class), eq("sales"))).thenReturn(List.of(1L));
        when(jdbc.queryForList(contains("SELECT dept_id FROM sys_user"), eq(Long.class), eq(1L))).thenReturn(List.of(10L));
        when(jdbc.queryForList(contains("FROM sys_dept WHERE id=?"), eq(10L)))
                .thenReturn(List.of(Map.of("id", 10L, "parent_id", 3L, "dept_type", 4)));
        when(jdbc.queryForList(contains("FROM sys_dept WHERE id=?"), eq(3L)))
                .thenReturn(List.of(Map.of("id", 3L, "parent_id", 2L, "dept_type", 3)));
        when(jdbc.queryForList(contains("FROM sys_dept WHERE id=?"), eq(2L)))
                .thenReturn(List.of(Map.of("id", 2L, "parent_id", 1L, "dept_type", 2)));
        svc.updateScopes(com.aigicrm.common.scope.ScopeConfig.ASSIGNEE_ROLE, "sales", List.of(
                Map.of("module", "customer", "action", "view", "scopeLevel", "region_only"),
                Map.of("module", "customer", "action", "view", "scopeLevel", "office_only", "anchor", "ORG"),
                Map.of("module", "customer", "action", "edit", "scopeLevel", "direct"),
                Map.of("module", "customer", "action", "delete", "scopeLevel", "org")));
        verify(jdbc).update(contains("INSERT INTO role_perm_scope"),
                eq("sales"), eq("ROLE"), eq("sales"), eq("customer"), eq("view"), eq("region_only"), eq("OWNER"));
        verify(jdbc).update(contains("INSERT INTO role_perm_scope"),
                eq("sales"), eq("ROLE"), eq("sales"), eq("customer"), eq("view"), eq("office_only"), eq("ORG"));
        verify(jdbc).update(contains("INSERT INTO role_perm_scope"),
                eq("sales"), eq("ROLE"), eq("sales"), eq("customer"), eq("edit"), eq("direct"), eq("OWNER"));
        verify(jdbc).update(contains("INSERT INTO role_perm_scope"),
                eq("sales"), eq("ROLE"), eq("sales"), eq("customer"), eq("delete"), eq("org"), eq("OWNER"));
    }

    /** 保存: 未知档位码仍拒绝(新档位要先进枚举/词表) */
    @Test
    void updateScopes_unknownTierRejected() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RolePermScopeService svc = svc(jdbc);
        com.aigicrm.common.BusinessException ex = org.junit.jupiter.api.Assertions.assertThrows(
                com.aigicrm.common.BusinessException.class, () -> svc.updateScopes("ROLE", "sales",
                        List.of(Map.of("module", "customer", "action", "view", "scopeLevel", "galaxy"))));
        org.junit.jupiter.api.Assertions.assertTrue(String.valueOf(ex.getMessage()).contains("非法的数据范围"));
    }

    /** 角色默认范围行: ROLE 级"模块通配+动作通配"放行落库(权限中心默认范围行写的就是它) */
    @Test
    void updateScopes_roleWildcardDefaultRowAccepted() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RolePermScopeService svc = svc(jdbc);
        svc.updateScopes(com.aigicrm.common.scope.ScopeConfig.ASSIGNEE_ROLE, "sales", List.of(Map.of(
                "module", "*", "action", "*", "scopeLevel", "dept", "anchor", "OWNER")));
        verify(jdbc).update(contains("INSERT INTO role_perm_scope"),
                eq("sales"), eq("ROLE"), eq("sales"), eq("*"), eq("*"), eq("dept"), eq("OWNER"));
    }

    /** 保存: 按人员配"本办事处·本级"但该人不在任何办事处下(任职部门链查不到) → 400 并说明原因 */
    @Test
    void updateScopes_userOfficeOnlyWithoutAncestor_rejected400() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RolePermScopeService svc = svc(jdbc);
        when(jdbc.queryForList(contains("SELECT dept_id FROM sys_user"), eq(Long.class), eq(40L))).thenReturn(List.of());
        com.aigicrm.common.BusinessException ex = org.junit.jupiter.api.Assertions.assertThrows(
                com.aigicrm.common.BusinessException.class, () -> svc.updateScopes("USER", "40",
                        List.of(Map.of("module", "customer", "action", "view", "scopeLevel", "office_only"))));
        org.junit.jupiter.api.Assertions.assertEquals(400, ex.getCode());
        org.junit.jupiter.api.Assertions.assertTrue(String.valueOf(ex.getMessage()).contains("本办事处"));
        org.mockito.Mockito.verify(jdbc, org.mockito.Mockito.never()).update(
                org.mockito.ArgumentMatchers.contains("INSERT INTO role_perm_scope"),
                org.mockito.ArgumentMatchers.<Object>any(), org.mockito.ArgumentMatchers.<Object>any(),
                org.mockito.ArgumentMatchers.<Object>any(), org.mockito.ArgumentMatchers.<Object>any(),
                org.mockito.ArgumentMatchers.<Object>any(), org.mockito.ArgumentMatchers.<Object>any(),
                org.mockito.ArgumentMatchers.<Object>any());
    }

    // ===== 锚点跟默认范围行走（UI 端到端实测补：档位跟了、锚点没跟）=====

    private static com.aigicrm.common.scope.ScopeConfig cfg(String type, String module, String action, String scope, String anchor) {
        com.aigicrm.common.scope.ScopeConfig c = new com.aigicrm.common.scope.ScopeConfig();
        c.setAssigneeType(type);
        c.setAssigneeKey("k");
        c.setModule(module);
        c.setAction(action);
        c.setScopeLevel(scope);
        c.setAnchor(anchor);
        return c;
    }

    /** 没有精确行时, 锚点取「默认范围行」(模块通配+动作通配)的——否则管理员在默认行选"按客户归属组织"对未单独配置的码不生效 */
    @Test
    void anchorOf_inheritsWildcardDefaultRow_fromMemory() {
        RolePermScopeService svc = svc(mock(JdbcTemplate.class));
        SecurityUser u = user("sales");
        u.setScopeConfigs(new java.util.ArrayList<>(List.of(
                cfg("ROLE", "*", "*", "region", "ORG"))));
        assertEquals(com.aigicrm.common.scope.ScopeRequest.AnchorType.ORG,
                svc.anchorOf(u, "customer", "view"), "没有精确行 → 跟默认范围行的锚点");
        assertEquals(com.aigicrm.common.scope.ScopeRequest.AnchorType.ORG,
                svc.anchorOf(u, "customer", "edit"), "任何未单独配置的码都跟默认行");
        // 精确行优先于默认行
        u.setScopeConfigs(new java.util.ArrayList<>(List.of(
                cfg("ROLE", "*", "*", "region", "ORG"), cfg("ROLE", "customer", "view", "office", "OWNER"))));
        assertEquals(com.aigicrm.common.scope.ScopeRequest.AnchorType.OWNER,
                svc.anchorOf(u, "customer", "view"), "精确行赢");
        assertEquals(com.aigicrm.common.scope.ScopeRequest.AnchorType.ORG,
                svc.anchorOf(u, "customer", "delete"), "没精确行的码仍跟默认行");
        // 用户级通配压过角色级精确(与档位读取同口径: 首条命中的主体类型决定)
        u.setScopeConfigs(new java.util.ArrayList<>(List.of(
                cfg("USER", "*", "*", "team", "OWNER"), cfg("ROLE", "customer", "view", "office", "ORG"))));
        assertEquals(com.aigicrm.common.scope.ScopeRequest.AnchorType.OWNER,
                svc.anchorOf(u, "customer", "view"), "用户级默认行(按人档)赢过角色级精确行");
        // 默认行是按人档位时恒按负责人, 即使行上残留 ORG
        u.setScopeConfigs(new java.util.ArrayList<>(List.of(cfg("ROLE", "*", "*", "self", "ORG"))));
        assertEquals(com.aigicrm.common.scope.ScopeRequest.AnchorType.OWNER,
                svc.anchorOf(u, "customer", "view"));
    }

    /** 库读兜底同样: 精确行查不到就查默认范围行 */
    @Test
    void anchorOf_inheritsWildcardDefaultRow_fromDb() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RolePermScopeService svc = svc(jdbc);
        when(jdbc.queryForList(contains("SELECT anchor"), eq(String.class), eq("sales"), eq("customer"), eq("view")))
                .thenReturn(List.of());
        when(jdbc.queryForList(contains("module='*' AND action='*'"), eq(String.class), eq("sales")))
                .thenReturn(List.of("ORG"));
        // effectiveScopes 也走库(精确/通配两条都为空 → 默认档), anchorOf 落到库读兜底
        SecurityUser u = user("sales");
        assertEquals(com.aigicrm.common.scope.ScopeRequest.AnchorType.ORG,
                svc.anchorOf(u, "customer", "view"), "精确行没有 → 默认范围行的 ORG");
        verify(jdbc).queryForList(contains("module='*' AND action='*'"), eq(String.class), eq("sales"));
    }
}
