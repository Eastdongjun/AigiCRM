package com.aigicrm.module.system.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.common.auth.AuthorizationService;
import com.aigicrm.security.PermissionCacheService;
import com.aigicrm.security.SecurityAuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 【PERM-CENTER-UNIFY-DELTA-20261228】权限目录元数据 CRUD 单测（校验 / 删除引用保护 / 同步副作用） */
class PermMetaServiceTest {

    private JdbcTemplate jdbc;
    private PermissionCacheService cache;
    private SecurityAuditService audit;
    private AuthorizationService auth;
    private ObjectProvider<AuthorizationService> authProvider;
    private PermMetaService svc;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        cache = mock(PermissionCacheService.class);
        audit = mock(SecurityAuditService.class);
        auth = mock(AuthorizationService.class);
        authProvider = mock(ObjectProvider.class);
        when(authProvider.getIfAvailable()).thenReturn(auth);
        svc = new PermMetaService(jdbc, cache, audit, authProvider);
    }

    private static Map<String, Object> row(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put(String.valueOf(kv[i]), kv[i + 1]);
        return m;
    }

    @Test
    void createModule_rejectsBadCodeAndDuplicate() {
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("moduleCode", "Bad Code");
        req.put("name", "x");
        BusinessException e = assertThrows(BusinessException.class, () -> svc.createModule(req));
        assertEquals(400, e.getCode());

        req.put("moduleCode", "contract");
        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM sys_perm_module WHERE module_code"), eq(Integer.class), any(Object[].class)))
                .thenReturn(1);
        assertThrows(BusinessException.class, () -> svc.createModule(req));
    }

    @Test
    void createModule_inserts_evicts_and_audits() {
        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM sys_perm_module WHERE module_code"), eq(Integer.class), any(Object[].class)))
                .thenReturn(0);
        when(jdbc.queryForObject(contains("SELECT COALESCE(MAX(sort_order), 0) FROM sys_perm_module"), eq(Integer.class)))
                .thenReturn(130);
        when(jdbc.queryForList(contains("FROM sys_perm_module WHERE module_code = ?"), eq("contract"))).thenReturn(List.of());
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("moduleCode", "contract");
        req.put("name", "合同管理");
        svc.createModule(req);
        verify(jdbc).update(contains("INSERT INTO sys_perm_module"), eq("contract"), eq("合同管理"), eq(140), eq(1));
        // 【2026-12-29 D1】新建模块必须把读开关写成 new 并清读模式缓存，否则运行期走旧轨、范围不生效
        verify(jdbc).update(contains("INSERT INTO sys_config"), eq("perm.read.contract"), contains("权限中心新轨读开关"));
        verify(auth).evictReadMode();
        verify(cache).evictAll();
        verify(audit).permissionChange(eq("perm_meta_module_add"), contains("contract"));
    }

    @Test
    void createMenu_rejectsUnknownModule() {
        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM sys_perm_module WHERE module_code = ?"), eq(Integer.class), eq("nope")))
                .thenReturn(0);
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("moduleCode", "nope");
        req.put("resourceCode", "thing");
        req.put("name", "东西");
        BusinessException e = assertThrows(BusinessException.class, () -> svc.createMenu(req));
        assertEquals(400, e.getCode());
    }

    @Test
    void deleteModule_blocksWhenMenusExist() {
        when(jdbc.queryForList(contains("FROM sys_perm_module WHERE module_code = ?"), eq("file")))
                .thenReturn(List.of(row("module_code", "file", "name", "文件管理", "sort_order", 50, "status", 1)));
        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM sys_resource WHERE module_code = ?"), eq(Integer.class), eq("file")))
                .thenReturn(2);
        assertThrows(BusinessException.class, () -> svc.deleteModule("file"));
    }

    @Test
    void deleteAction_blocksWhenGranted() {
        when(jdbc.queryForList(contains("FROM sys_action WHERE id = ?"), eq(7L)))
                .thenReturn(List.of(row("id", 7L, "resource_id", 2L, "action_code", "upload", "code", "file:upload",
                        "name", "文件上传", "scope_required", 1, "view_like", 0, "audit_level", 0, "status", 1)));
        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM sys_perm_grant WHERE action_code = ?"), eq(Integer.class), eq("file:upload")))
                .thenReturn(3);
        assertThrows(BusinessException.class, () -> svc.deleteAction(7L));
    }

    @Test
    void createAction_rejectsCodeNotPrefixedByModule() {
        when(jdbc.queryForList(contains("FROM sys_resource WHERE id = ?"), eq(3L)))
                .thenReturn(List.of(row("id", 3L, "module_code", "file", "resource_code", "folder", "name", "文件夹", "status", 1)));
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("resourceId", 3);
        req.put("code", "other:view");
        req.put("name", "查看");
        BusinessException e = assertThrows(BusinessException.class, () -> svc.createAction(req));
        assertEquals(400, e.getCode());
    }

    @Test
    void updateAction_syncsMenuRowAndMeta_andEvicts() {
        when(jdbc.queryForList(contains("FROM sys_action WHERE id = ?"), eq(9L)))
                .thenReturn(List.of(row("id", 9L, "resource_id", 2L, "action_code", "upload", "code", "file:upload",
                        "name", "文件上传", "scope_required", 1, "view_like", 0, "audit_level", 0, "status", 1)));
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("name", "文件上传(新)");
        svc.updateAction(9L, req);
        verify(jdbc).update(contains("UPDATE sys_action SET name=?"), eq("文件上传(新)"), eq(1), eq(0), eq(0), eq(1), eq("upload"), eq(9L));
        // 【2026-12-29】名称只同步按钮行；状态同步全部菜单行（含页面级码的 menu_type=2 行）
        verify(jdbc).update(contains("UPDATE sys_menu SET menu_name=?"), eq("文件上传(新)"), eq("file:upload"));
        verify(jdbc).update(contains("UPDATE sys_menu SET status=?"), eq(1), eq("file:upload"));
        verify(jdbc).update(contains("UPDATE sys_permission_meta SET name=?"), eq("文件上传(新)"), eq("file:upload"));
        verify(cache).evictAll();
        verify(audit).permissionChange(eq("perm_meta_action_edit"), contains("file:upload"));
    }

    @Test
    void updateAction_scopeRequiredFlipRejected() {
        // 【2026-12-29 P0-3】权限目录不可翻转「是否带数据范围」（1→0 旁路范围 / 0→1 让 ALL 占位行放大成全公司）
        when(jdbc.queryForList(contains("FROM sys_action WHERE id = ?"), eq(9L)))
                .thenReturn(List.of(row("id", 9L, "resource_id", 2L, "action_code", "upload", "code", "file:upload",
                        "name", "文件上传", "scope_required", 1, "view_like", 0, "audit_level", 0, "status", 1)));
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("scopeRequired", 0);
        BusinessException e = assertThrows(BusinessException.class, () -> svc.updateAction(9L, req));
        assertEquals(400, e.getCode());
        assertTrue(String.valueOf(e.getMessage()).contains("数据范围标记不可通过权限目录修改"));
    }
}
