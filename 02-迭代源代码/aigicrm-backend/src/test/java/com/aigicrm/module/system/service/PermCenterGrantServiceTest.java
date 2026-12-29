package com.aigicrm.module.system.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.common.auth.PermEpochService;
import com.aigicrm.security.PermissionCacheService;
import com.aigicrm.security.SecurityAuditService;
import com.aigicrm.security.SecurityUser;
import com.aigicrm.security.SecurityUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 【PERM-CENTER-UNIFY-DELTA-20261228】统一保存单测（ROLE 勾选+范围、adminOnly 拒绝） */
class PermCenterGrantServiceTest {

    private JdbcTemplate jdbc;
    private PermEpochService epoch;
    private PermissionCacheService cache;
    private SecurityAuditService audit;
    private PermCenterGrantService svc;

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        epoch = mock(PermEpochService.class);
        cache = mock(PermissionCacheService.class);
        audit = mock(SecurityAuditService.class);
        when(epoch.current()).thenReturn(5L);
        when(jdbc.queryForObject(contains("SELECT epoch FROM sys_perm_epoch"), eq(Long.class))).thenReturn(5L);
        svc = new PermCenterGrantService(jdbc, epoch, cache, audit);
        loginAs("admin", "system:role:grant", "system:scope:grant");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    /** 造一个登录态：roleCodes 含传入角色、权限集=authorities（hasAuthority 走 Authentication.authorities） */
    private void loginAs(String roleCode, String... authorities) {
        SecurityUser u = new SecurityUser();
        u.setUserId(1L);
        u.setUsername("tester");
        u.setRoleCodes(List.of(roleCode));
        u.setPermissions(new java.util.LinkedHashSet<>(Arrays.asList(authorities)));
        u.setDataScope("all");
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(u, null,
                Arrays.stream(authorities).map(SimpleGrantedAuthority::new).toList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private void stubRoleBase(String roleCode, long roleId, int adminOnly, String dependsOn) {
        when(jdbc.queryForList(contains("SELECT id FROM sys_role WHERE role_code"), eq(Long.class), eq(roleCode)))
                .thenReturn(List.of(roleId));
        when(jdbc.queryForList(contains("SELECT group_id FROM sys_role"), eq(Long.class), eq(roleId)))
                .thenReturn(List.of(1L));
        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM sys_action"), eq(Integer.class), any(Object[].class)))
                .thenReturn(1);
        doReturn(adminOnly).when(jdbc).queryForObject(contains("SELECT admin_only"), eq(Integer.class), any(Object[].class));
        when(jdbc.queryForList(contains("SELECT depends_on"), eq(String.class), any(Object[].class)))
                .thenReturn(dependsOn == null ? List.of() : List.of(dependsOn));
        when(jdbc.queryForList(contains("SELECT DISTINCT m.permission FROM sys_role_menu"), eq(String.class), any(Object[].class)))
                .thenReturn(List.of());
        when(jdbc.queryForList(contains("SELECT scope_required"), eq(Integer.class), any(Object[].class)))
                .thenReturn(List.of(1));
        when(jdbc.queryForObject(contains("SELECT scope_required"), eq(Integer.class), any(Object[].class)))
                .thenReturn(1);
        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM sys_role_menu rm JOIN sys_menu m"), eq(Integer.class), any(Object[].class)))
                .thenReturn(1);
    }

    @Test
    void saveGrant_role_grant_and_scope_writes_and_bumps() {
        stubRoleBase("06", 11L, 0, null);
        Map<String, Object> sc = new LinkedHashMap<>();
        sc.put("actionCode", "customer:view");
        sc.put("scopeType", "office");
        sc.put("anchor", "ORG");
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("subjectType", "ROLE");
        req.put("subjectKey", "06");
        req.put("expectedEpoch", 5L);
        req.put("grants", List.of("customer:view"));
        req.put("revokes", List.of());
        req.put("scopes", List.of(sc));
        req.put("scopeRemovals", List.of());

        Map<String, Object> out = svc.saveGrant(req);

        assertTrue(Boolean.TRUE.equals(out.get("saved")));
        assertEquals(6L, ((Number) out.get("epoch")).longValue());
        verify(jdbc, org.mockito.Mockito.atLeastOnce()).update(contains("INSERT INTO sys_role_menu"), eq(11L), eq("customer:view"), eq(11L));
        verify(jdbc, org.mockito.Mockito.atLeastOnce()).update(contains("INSERT INTO sys_perm_grant"), any(Object[].class));
        // 【2026-12-29】乐观锁串行化：事务内自增 epoch（堵 afterCommit 之前的并发丢更新窗口）
        verify(jdbc).update(contains("UPDATE sys_perm_epoch SET epoch = epoch + 1"));
        // 【2026-12-29 修复】一次保存 epoch 只 +1：提交后收尾用 evictAllAfterEpochBump(新值)，不得再调 evictAll（会二次 +1）
        verify(cache).evictAllAfterEpochBump(6L);
        verify(cache, Mockito.never()).evictAll();
        verify(audit).permissionChange(eq("perm_center_save"), anyString());
    }

    @Test
    void saveGrant_role_adminOnly_code_rejected_for_non_admin() {
        stubRoleBase("05", 9L, 1, null);
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("subjectType", "ROLE");
        req.put("subjectKey", "05");
        req.put("expectedEpoch", 5L);
        req.put("grants", List.of("customer:view"));

        BusinessException ex = assertThrows(BusinessException.class, () -> svc.saveGrant(req));
        assertTrue(String.valueOf(ex.getMessage()).contains("仅系统管理员可授予"));
    }

    @Test
    void saveGrant_role_dependency_missing_rejected() {
        stubRoleBase("06", 11L, 0, "customer:edit");
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("subjectType", "ROLE");
        req.put("subjectKey", "06");
        req.put("expectedEpoch", 5L);
        req.put("grants", List.of("customer:view"));

        BusinessException ex = assertThrows(BusinessException.class, () -> svc.saveGrant(req));
        assertTrue(String.valueOf(ex.getMessage()).contains("依赖权限码"));
    }

    @Test
    void saveGrant_nonAdmin_roleEdit_cannotGrantUnownedCode() {
        // 【2026-12-29 P0-1】持 system:role:edit 的非超管只能授出自己持有的码
        loginAs("0", "system:role:edit");
        stubRoleBase("06", 11L, 0, null);
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("subjectType", "ROLE");
        req.put("subjectKey", "06");
        req.put("grants", List.of("system:user:edit"));
        BusinessException ex = assertThrows(BusinessException.class, () -> svc.saveGrant(req));
        assertEquals(403, ex.getCode());
        assertTrue(String.valueOf(ex.getMessage()).contains("无权授予权限"));
    }

    @Test
    void saveGrant_nonAdmin_roleEdit_cannotModifyAdminRole() {
        loginAs("0", "system:role:edit");
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("subjectType", "ROLE");
        req.put("subjectKey", "admin");
        req.put("revokes", List.of("customer:view"));
        BusinessException ex = assertThrows(BusinessException.class, () -> svc.saveGrant(req));
        assertEquals(403, ex.getCode());
        assertTrue(String.valueOf(ex.getMessage()).contains("系统管理员角色"));
    }

    @Test
    void saveGrant_nonAdmin_roleEdit_scopeWriteRejected() {
        // 分项鉴权：只有 role:edit（无 scope:grant）不能改数据范围
        loginAs("0", "system:role:edit", "customer:view");
        stubRoleBase("06", 11L, 0, null);
        Map<String, Object> sc = new LinkedHashMap<>();
        sc.put("actionCode", "customer:view");
        sc.put("scopeType", "all");
        sc.put("anchor", "OWNER");
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("subjectType", "ROLE");
        req.put("subjectKey", "06");
        req.put("scopes", List.of(sc));
        BusinessException ex = assertThrows(BusinessException.class, () -> svc.saveGrant(req));
        assertEquals(403, ex.getCode());
        assertTrue(String.valueOf(ex.getMessage()).contains("无权修改数据范围"));
    }

    @Test
    void saveGrant_nonAdmin_scopeWiderThanSelfRejected() {
        // 非超管不得授出比自身数据范围更宽的档位
        loginAs("0", "system:role:edit", "system:scope:grant", "customer:view");
        SecurityUser u = (SecurityUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        u.setDataScope("self");
        stubRoleBase("06", 11L, 0, null);
        Map<String, Object> sc = new LinkedHashMap<>();
        sc.put("actionCode", "customer:view");
        sc.put("scopeType", "all");
        sc.put("anchor", "OWNER");
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("subjectType", "ROLE");
        req.put("subjectKey", "06");
        req.put("scopes", List.of(sc));
        BusinessException ex = assertThrows(BusinessException.class, () -> svc.saveGrant(req));
        assertEquals(403, ex.getCode());
        assertTrue(String.valueOf(ex.getMessage()).contains("超出自身数据范围"));
    }

    @Test
    void saveGrant_role_editOnly_canGrantScopeCodeWithoutScopes() {
        // 【2026-12-29】仅 role:edit（无 scope:grant）可以只发 grants 勾选范围码：后端补默认 SELF grant
        loginAs("0", "system:role:edit", "customer:view");
        ((SecurityUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal()).setGroupIds(List.of(1L));
        stubRoleBase("06", 11L, 0, null);
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("subjectType", "ROLE");
        req.put("subjectKey", "06");
        req.put("expectedEpoch", 5L);
        req.put("grants", List.of("customer:view"));
        Map<String, Object> out = svc.saveGrant(req);
        assertTrue(Boolean.TRUE.equals(out.get("saved")));
    }

    @Test
    void saveGrant_role_addsDirectoryAnchorsForMenus() {
        // 【2026-12-29 修复】目录锚点：菜单行 11（page，父 10=目录）→ 必须插 directory 10 而不是 0
        stubRoleBase("06", 11L, 0, null);
        when(jdbc.queryForList(contains("SELECT id FROM sys_menu WHERE permission"), eq(Long.class), eq("customer:view")))
                .thenReturn(List.of(11L));
        when(jdbc.queryForList(contains("SELECT parent_id FROM sys_menu WHERE id"), eq(11L)))
                .thenReturn(List.of(Map.of("parent_id", 10L)));
        when(jdbc.queryForList(contains("SELECT menu_type FROM sys_menu WHERE id"), eq(10L)))
                .thenReturn(List.of(Map.of("menu_type", 1)));
        when(jdbc.queryForList(contains("SELECT parent_id FROM sys_menu WHERE id"), eq(10L)))
                .thenReturn(List.of(Map.of("parent_id", 0L)));
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("subjectType", "ROLE");
        req.put("subjectKey", "06");
        req.put("expectedEpoch", 5L);
        req.put("grants", List.of("customer:view"));
        svc.saveGrant(req);
        verify(jdbc, org.mockito.Mockito.atLeastOnce()).update(
                contains("INSERT INTO sys_role_menu (role_id, menu_id) SELECT ?, ? FROM DUAL"),
                eq(11L), eq(10L), eq(11L), eq(10L));
    }

    @Test
    void saveGrant_user_scopeRemovalOnlyDeletesScopeRows() {
        // 【2026-12-29 修复】scopeRemovals 只删 grant_kind='SCOPE' 覆盖行，不误删个人 ACTION 授权
        when(jdbc.queryForList(contains("SELECT id FROM sys_role WHERE role_code"), eq(Long.class), any())).thenReturn(List.of());
        when(jdbc.queryForList(contains("SELECT id FROM sys_role WHERE role_code"), eq(Long.class), eq("06"))).thenReturn(List.of(11L));
        when(jdbc.queryForList(contains("SELECT group_id FROM sys_role"), eq(Long.class), eq(11L))).thenReturn(List.of(1L));
        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM sys_action"), eq(Integer.class), any(Object[].class))).thenReturn(1);
        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM sys_user WHERE id"), eq(Integer.class), any(Object[].class))).thenReturn(1);
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("subjectType", "USER");
        req.put("subjectKey", "88");
        req.put("expectedEpoch", 5L);
        req.put("scopeRemovals", List.of("customer:view"));
        svc.saveGrant(req);
        verify(jdbc).update(contains("DELETE FROM sys_perm_grant") , eq("88"), eq("customer:view"));
    }

    @Test
    void saveGrant_user_grant_marksActionKind() {
        // 【2026-12-29 P0-2】按用户页显式勾选动作项 → USER 行标 grant_kind=ACTION（范围码：默认 SELF 占位）
        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM sys_action"), eq(Integer.class), any(Object[].class))).thenReturn(1);
        doReturn(0).when(jdbc).queryForObject(contains("SELECT admin_only"), eq(Integer.class), any(Object[].class));
        when(jdbc.queryForList(contains("SELECT depends_on"), eq(String.class), any(Object[].class))).thenReturn(List.of());
        when(jdbc.queryForList(contains("SELECT DISTINCT m.permission FROM sys_role_menu"), eq(String.class), any(Object[].class))).thenReturn(List.of());
        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM sys_user WHERE id"), eq(Integer.class), any(Object[].class))).thenReturn(1);
        when(jdbc.queryForObject(contains("SELECT scope_required"), eq(Integer.class), any(Object[].class))).thenReturn(1);
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("subjectType", "USER");
        req.put("subjectKey", "88");
        req.put("expectedEpoch", 5L);
        req.put("grants", List.of("customer:view"));
        Map<String, Object> out = svc.saveGrant(req);
        assertTrue(Boolean.TRUE.equals(out.get("saved")));
        verify(jdbc, org.mockito.Mockito.atLeastOnce()).update(contains("grant_kind = 'ACTION'"), eq("88"), eq("customer:view"), eq("SELF"));
    }

    @Test
    void saveGrant_user_nonScopeGrant_insertsActionRowWithAllPlaceholder() {
        // 【2026-12-29 修复】非范围码（scope_required=0，菜单/按钮码）个人级授权也必须 INSERT USER 行并标 ACTION：
        // 原实现只对范围码插行，非范围码 UPDATE grant_kind 匹配 0 行 → 保存 200 但不生效
        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM sys_action"), eq(Integer.class), any(Object[].class))).thenReturn(1);
        doReturn(0).when(jdbc).queryForObject(contains("SELECT admin_only"), eq(Integer.class), any(Object[].class));
        when(jdbc.queryForList(contains("SELECT depends_on"), eq(String.class), any(Object[].class))).thenReturn(List.of());
        when(jdbc.queryForList(contains("SELECT DISTINCT m.permission FROM sys_role_menu"), eq(String.class), any(Object[].class))).thenReturn(List.of());
        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM sys_user WHERE id"), eq(Integer.class), any(Object[].class))).thenReturn(1);
        when(jdbc.queryForObject(contains("SELECT scope_required"), eq(Integer.class), any(Object[].class))).thenReturn(0);
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("subjectType", "USER");
        req.put("subjectKey", "88");
        req.put("expectedEpoch", 5L);
        req.put("grants", List.of("system:role:view"));
        Map<String, Object> out = svc.saveGrant(req);
        assertTrue(Boolean.TRUE.equals(out.get("saved")));
        verify(jdbc, org.mockito.Mockito.atLeastOnce()).update(
                org.mockito.ArgumentMatchers.argThat((String sql) -> sql != null && sql.contains("INSERT INTO sys_perm_grant") && sql.contains("grant_kind") && sql.contains("'ACTION'")),
                eq("88"), eq("system:role:view"), eq("ALL"));
    }

    @Test
    void saveGrant_internalCode_rejected() {
        // 【2026-12-29】系统内部码（授权树隐藏、由系统维护）不可经统一保存授予/修改
        stubRoleBase("06", 11L, 0, null);
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("subjectType", "ROLE");
        req.put("subjectKey", "06");
        req.put("expectedEpoch", 5L);
        req.put("grants", List.of("system:base:scope"));
        BusinessException ex = assertThrows(BusinessException.class, () -> svc.saveGrant(req));
        assertEquals(400, ex.getCode());
        assertTrue(String.valueOf(ex.getMessage()).contains("系统内部码"));
    }

    @Test
    void saveGrant_scopeRemovalInternalCode_rejected() {
        // scopeRemovals 同样纳入权限码校验，不能借清除个人范围覆盖操作内部码
        stubRoleBase("06", 11L, 0, null);
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("subjectType", "ROLE");
        req.put("subjectKey", "06");
        req.put("expectedEpoch", 5L);
        req.put("scopeRemovals", List.of("fabushi:file_view"));
        BusinessException ex = assertThrows(BusinessException.class, () -> svc.saveGrant(req));
        assertEquals(400, ex.getCode());
        assertTrue(String.valueOf(ex.getMessage()).contains("系统内部码"));
    }

    @Test
    void saveGrant_missingExpectedEpoch_rejected() {
        // 【2026-12-29 P1】expectedEpoch 必填：不允许绕过乐观锁
        stubRoleBase("06", 11L, 0, null);
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("subjectType", "ROLE");
        req.put("subjectKey", "06");
        req.put("grants", List.of("customer:view"));
        BusinessException ex = assertThrows(BusinessException.class, () -> svc.saveGrant(req));
        assertEquals(400, ex.getCode());
        assertTrue(String.valueOf(ex.getMessage()).contains("expectedEpoch"));
    }

    @Test
    void saveGrant_staleExpectedEpoch_returns409() {
        // 【2026-12-29 P1】行锁读到已推进的 epoch → 409，不落任何写
        when(jdbc.queryForObject(contains("SELECT epoch FROM sys_perm_epoch"), eq(Long.class))).thenReturn(9L);
        stubRoleBase("06", 11L, 0, null);
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("subjectType", "ROLE");
        req.put("subjectKey", "06");
        req.put("expectedEpoch", 5L);
        req.put("grants", List.of("customer:view"));
        BusinessException ex = assertThrows(BusinessException.class, () -> svc.saveGrant(req));
        assertEquals(409, ex.getCode());
        assertTrue(String.valueOf(ex.getMessage()).contains("已被他人修改"));
    }

    @Test
    void assertUserAccessible_groupBoundaryQueryThrows_failClosedDenies() {
        // 【2026-12-29 P1 修复】用户集团边界查询异常必须 fail-closed 拒绝（原 catch return false = 放行）
        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM sys_user WHERE id"), eq(Integer.class), eq(123L)))
                .thenReturn(1);
        when(jdbc.queryForList(contains("SELECT up.user_id FROM sys_user_position"), eq(Long.class), eq(1L), eq(1L)))
                .thenThrow(new RuntimeException("db down"));
        SecurityUser caller = new SecurityUser();
        caller.setUserId(7L);
        caller.setUsername("group_admin");
        caller.setRoleCodes(List.of("0"));
        try (MockedStatic<SecurityUtils> st = mockStatic(SecurityUtils.class)) {
            st.when(SecurityUtils::getCurrentUser).thenReturn(caller);
            st.when(SecurityUtils::isAdmin).thenReturn(false);
            st.when(SecurityUtils::getCurrentGroupIds).thenReturn(List.of(1L));
            BusinessException ex = assertThrows(BusinessException.class, () -> svc.assertUserAccessible(123L));
            assertEquals(403, ex.getCode());
            assertTrue(String.valueOf(ex.getMessage()).contains("其他集团"));
        }
    }

    @Test
    void assertRoleAccessible_groupQueryThrows_failClosedDenies() {
        // 【2026-12-29 P1 修复】角色集团归属查询异常必须 fail-closed 拒绝（原 catch return false = 放行）
        stubRoleBase("06", 11L, 0, null);
        when(jdbc.queryForList(contains("SELECT group_id FROM sys_role WHERE id"), eq(Long.class), eq(11L)))
                .thenThrow(new RuntimeException("db down"));
        SecurityUser caller = new SecurityUser();
        caller.setUserId(7L);
        caller.setUsername("group_admin");
        caller.setRoleCodes(List.of("0"));
        try (MockedStatic<SecurityUtils> st = mockStatic(SecurityUtils.class)) {
            st.when(SecurityUtils::getCurrentUser).thenReturn(caller);
            st.when(SecurityUtils::isAdmin).thenReturn(false);
            BusinessException ex = assertThrows(BusinessException.class, () -> svc.assertRoleAccessible("06"));
            assertEquals(403, ex.getCode());
            assertTrue(String.valueOf(ex.getMessage()).contains("其他集团"));
        }
    }

    @Test
    void tree_exposesScopeSource_followAndSpecialModel() {
        // 【2026-12-29 Phase1】树透出范围来源：TIER / FOLLOW(跟随码) / GRANT/POOL(专项模型) / NONE
        Map<String, Object> customerView = treeRow("customer:view", "view", "customer", "customer", "客户查看", 1, "TIER", null);
        Map<String, Object> taskManage = treeRow("task:manage", "manage", "task", "task", "任务管理", 0, "FOLLOW", "task:view");
        Map<String, Object> incentiveView = treeRow("incentive:view", "view", "incentive", "incentive", "四项激励", 0, "GRANT", null);
        Map<String, Object> seaClaim = treeRow("sea:claim", "claim", "sea", "sea_pool", "公海捞取", 0, "POOL", null);
        when(jdbc.queryForList(contains("SELECT a.code, a.action_code"))).thenReturn(List.of(customerView, taskManage, incentiveView, seaClaim));
        List<Map<String, Object>> tree = svc.tree();
        Map<String, Map<String, Object>> byCode = new LinkedHashMap<>();
        for (Map<String, Object> mod : tree) {
            for (Map<String, Object> menu : (List<Map<String, Object>>) mod.get("menus")) {
                for (Map<String, Object> it : (List<Map<String, Object>>) menu.get("items")) {
                    byCode.put(String.valueOf(it.get("code")), it);
                }
            }
        }
        assertEquals("TIER", byCode.get("customer:view").get("scopeSource"));
        assertEquals(Boolean.TRUE, byCode.get("customer:view").get("scopeRequired"));
        assertEquals("tier", byCode.get("customer:view").get("scopeModel"));
        assertEquals("FOLLOW", byCode.get("task:manage").get("scopeSource"));
        assertEquals("task:view", byCode.get("task:manage").get("scopeFollows"));
        assertEquals(Boolean.FALSE, byCode.get("task:manage").get("scopeRequired"));
        assertEquals("GRANT", byCode.get("incentive:view").get("scopeSource"));
        assertEquals("grant", byCode.get("incentive:view").get("scopeModel"));
        assertEquals("POOL", byCode.get("sea:claim").get("scopeSource"));
        assertEquals("pool", byCode.get("sea:claim").get("scopeModel"));
    }

    @Test
    void saveGrant_scopeOnFollowCode_rejected() {
        // 【2026-12-29 Phase1】FOLLOW 码范围由目标码控制，不能经统一保存单独写 scopes
        stubRoleBase("06", 11L, 0, null);
        when(jdbc.queryForList(contains("SELECT scope_source"), eq(String.class), eq("task:manage")))
                .thenReturn(List.of("FOLLOW"));
        Map<String, Object> sc = new LinkedHashMap<>();
        sc.put("actionCode", "task:manage");
        sc.put("scopeType", "SELF");
        sc.put("anchor", "OWNER");
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("subjectType", "ROLE");
        req.put("subjectKey", "06");
        req.put("expectedEpoch", 5L);
        req.put("scopes", List.of(sc));
        BusinessException ex = assertThrows(BusinessException.class, () -> svc.saveGrant(req));
        assertEquals(400, ex.getCode());
        assertTrue(String.valueOf(ex.getMessage()).contains("不能在授权树单独配置"));
    }

    private static Map<String, Object> treeRow(String code, String actionCode, String module, String resource,
                                               String label, int scopeRequired, String scopeSource, String follow) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("action_code", actionCode);
        m.put("category", actionCode);
        m.put("action_name", label);
        m.put("scope_required", scopeRequired);
        m.put("admin_only", 0);
        m.put("depends_on", null);
        m.put("module_code", module);
        m.put("resource_code", resource);
        m.put("resource_name", resource);
        m.put("module_name", module);
        m.put("module_sort", 10);
        m.put("scope_source", scopeSource);
        m.put("scope_follow_code", follow);
        return m;
    }

    @Test
    void subjectState_missingUserOrRole_returns404() {
        // 【2026-12-29 P1】读接口集团边界：不存在的用户/角色直接 404（不返回空壳状态）
        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM sys_user WHERE id"), eq(Integer.class), any(Object[].class)))
                .thenReturn(0);
        BusinessException u = assertThrows(BusinessException.class, () -> svc.subjectState("USER", "501"));
        assertEquals(404, u.getCode());
        when(jdbc.queryForList(contains("SELECT id FROM sys_role WHERE role_code"), eq(Long.class), eq("ghost")))
                .thenReturn(List.of());
        BusinessException r = assertThrows(BusinessException.class, () -> svc.subjectState("ROLE", "ghost"));
        assertEquals(404, r.getCode());
    }
}
