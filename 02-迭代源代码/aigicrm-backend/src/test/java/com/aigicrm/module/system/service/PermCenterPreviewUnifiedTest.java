package com.aigicrm.module.system.service;

import com.aigicrm.module.file.service.FileGrantService;
import com.aigicrm.security.SecurityUser;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 【2026-12-29 修复】生效预览补齐：
 * ① 文件/内部基础范围槽行（此前 SCOPE_TARGETS 漏掉 file:*、fabushi:file_view / file:delete、system:base:scope）；
 * ② FILE_GRANT_MODE=new/dual 时文件授权读统一表 biz_file_grant（不再恒读旧表 biz_folder_type_default）；
 * ③ 菜单可见性并入个人级 ACTION 授权菜单及上级目录链（与 AuthService 同口径）。
 */
class PermCenterPreviewUnifiedTest {

    private static Map<String, Object> row(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put(String.valueOf(kv[i]), kv[i + 1]);
        return m;
    }

    @Test
    void extraScopeTargets_coverFileAndBaseScopeRows() {
        String[][] extra = PermCenterService.extraScopeTargets();
        java.util.Set<String> pairs = new java.util.HashSet<>();
        for (String[] t : extra) pairs.add(t[0] + ":" + t[1]);
        assertTrue(pairs.containsAll(List.of("file:view", "file:manage", "file:delete", "file:version_rollback",
                "fabushi:file_view", "fabushi:file_delete", "system:base_scope")), "预览必须覆盖文件/基础范围槽");
        // file 槽在单轨后按 11 档消费（预览与权限中心授权树同口径），不能落"非档位"分支
        assertEquals("tier", ReflectionTestUtils.invokeMethod(PermCenterService.class, "previewModelOf", "file", "view"));
        assertEquals("pool", ReflectionTestUtils.invokeMethod(PermCenterService.class, "previewModelOf", "sea", "view"));
    }

    @Test
    void fileGrants_newMode_readsUnifiedTable_withEffectAndPrivateFlag() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        FileGrantService fgs = mock(FileGrantService.class);
        when(fgs.mode()).thenReturn("new");
        PermCenterService svc = new PermCenterService(null, null, null, null, null, null, jdbc, null, null, null);
        ReflectionTestUtils.setField(svc, "fileGrantService", fgs);
        SecurityUser target = new SecurityUser();
        target.setUserId(5L);
        target.setRealName("测试");

        LocalDateTime expire = LocalDateTime.now().plusDays(3);
        when(jdbc.queryForList(contains("FROM biz_file_grant"), any(Object[].class))).thenReturn(List.of(
                row("id", 1L, "subject_type", "USER", "subject_id", 5L, "object_type", "SPACE", "space_type", "public",
                        "action", "view", "effect", "ALLOW", "scope_mode", "ANY", "expire_at", Timestamp.valueOf(expire)),
                row("id", 2L, "subject_type", "USER", "subject_id", 5L, "object_type", "SPACE", "space_type", "private",
                        "action", "delete", "effect", "ALLOW", "scope_mode", "ANY", "expire_at", null),
                row("id", 3L, "subject_type", "USER", "subject_id", 5L, "object_type", "FOLDER", "object_id", 30L,
                        "action", "download", "effect", "DENY", "scope_mode", "SUBTREE", "scope_org_id", 10L,
                        "expire_at", null, "target_folder_type", "public")));

        List<Map<String, Object>> rows = ReflectionTestUtils.invokeMethod(svc, "buildFileGrants", target, 5L);
        assertEquals(3, rows.size());
        assertEquals("ALLOW", rows.get(0).get("effect"));
        assertEquals("view", rows.get(0).get("perms"));
        assertEquals(false, rows.get(0).get("ineffective"));
        assertEquals(false, rows.get(0).get("expired"));
        assertEquals(true, rows.get(1).get("ineffective"), "指向私人空间的 ALLOW 行标记失效");
        assertEquals("DENY:download", rows.get(2).get("perms"));
        assertEquals("DENY", rows.get(2).get("effect"));
        assertEquals(30L, rows.get(2).get("folderId"));
        assertEquals(false, rows.get(2).get("ineffective"), "DENY 行不受私人空间失效标记影响");
    }

    @Test
    void menuVisibility_includesPersonalActionMenusAndAncestors() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        PermCenterService svc = new PermCenterService(null, null, null, null, null, null, jdbc, null, null, null);
        when(jdbc.queryForList(contains("JOIN sys_role_menu"), any(Object[].class))).thenReturn(List.of(
                row("id", 11L, "parent_id", 1L, "menu_name", "客户", "path", "/customer", "menu_type", 2, "sort_order", 1)));
        when(jdbc.queryForList(contains("SELECT DISTINCT action_code FROM sys_perm_grant"), eq(String.class), eq("5")))
                .thenReturn(List.of("file:delete"));
        when(jdbc.queryForList(contains("WHERE m.permission = ?"), eq("file:delete"))).thenReturn(List.of(
                row("id", 20L, "parent_id", 10L, "menu_name", "删除文件", "path", null, "menu_type", 3, "sort_order", 9)));
        when(jdbc.queryForList(contains("WHERE id = ? AND status = 1"), eq(10L))).thenReturn(List.of(
                row("id", 10L, "parent_id", 0L, "menu_name", "文件管理", "path", "/file", "menu_type", 2, "sort_order", 2)));

        Map<String, Object> mv = ReflectionTestUtils.invokeMethod(svc, "buildMenuVisibility", 5L);
        assertEquals(3, mv.get("menuCount"));
        List<Map<String, Object>> menus = (List<Map<String, Object>>) mv.get("menus");
        List<String> names = menus.stream().map(m -> String.valueOf(m.get("menu_name"))).toList();
        assertEquals(List.of("客户", "文件管理", "删除文件"), names, "按 sort_order 排序且含个人菜单的上级目录链");
    }
}
