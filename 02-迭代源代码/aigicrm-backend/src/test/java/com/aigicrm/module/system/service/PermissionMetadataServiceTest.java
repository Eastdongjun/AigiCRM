package com.aigicrm.module.system.service;

import com.aigicrm.module.system.entity.SysMenu;
import com.aigicrm.module.system.mapper.SysMenuMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 权限点元数据：类型/父码/范围轴/adminOnly/依赖/废弃。 */
class PermissionMetadataServiceTest {

    private static SysMenu menu(long id, Long parent, String name, String perm, int type, int status) {
        SysMenu m = new SysMenu();
        m.setId(id); m.setParentId(parent); m.setMenuName(name);
        m.setPermission(perm); m.setMenuType(type); m.setStatus(status);
        return m;
    }

    @Test
    void buildsFieldAndAdminOnlyMetadata() {
        SysMenuMapper mapper = mock(SysMenuMapper.class);
        when(mapper.selectList(null)).thenReturn(List.of(
                menu(41, 10L, "客户编辑", "customer:edit", 3, 1),
                menu(128, 41L, "修改客户保护日期（字段）", "customer:date:edit", 3, 1),
                menu(78, 77L, "新增集团", "system:group:add", 3, 1),
                menu(158, 34L, "触发到期任务", "system:task:run", 3, 1),
                menu(122, 15L, "激励查看(全部)", "incentive:view-all", 3, 0)));
        org.springframework.jdbc.core.JdbcTemplate jdbc = mock(org.springframework.jdbc.core.JdbcTemplate.class);
        when(jdbc.queryForList(anyString())).thenReturn(java.util.List.of());
        PermissionMetadataService svc = new PermissionMetadataService(mapper, jdbc);
        List<Map<String, Object>> meta = svc.list();
        Map<String, Map<String, Object>> byCode = new java.util.HashMap<>();
        for (Map<String, Object> m : meta) byCode.put((String) m.get("code"), m);

        assertEquals("FIELD", byCode.get("customer:date:edit").get("type"));
        assertEquals("customer:edit", byCode.get("customer:date:edit").get("parentCode"));
        // 【PERM-CODE-TIER-DELTA-20261215】两个日期码从「跟随客户编辑」变成各有自己的档位(仍然是客户编辑的从属码)
        assertEquals("DIRECT", byCode.get("customer:date:edit").get("scopeMode"));
        assertEquals("customer:edit", byCode.get("customer:date:edit").get("dependsOn"));
        assertEquals(Map.of("module", "customer", "action", "date_edit"),
                byCode.get("customer:date:edit").get("scopeAxis"));
        assertTrue((Boolean) byCode.get("system:group:add").get("adminOnly"));
        assertTrue((Boolean) byCode.get("system:task:run").get("adminOnly"));
        assertTrue((Boolean) byCode.get("incentive:view-all").get("deprecated"));
        assertEquals("DIRECT", byCode.get("customer:edit").get("scopeMode"));
    }

    /**
     * 【PERM-CODE-TIER-DELTA-20261215】五个新档位槽的回退口径（注册表没就绪时从码表推导）：
     * 两个日期码、客户导入、三个用户码、激励排行各自指向自己的槽；用户码不再要求组织管理员身份。
     */
    @Test
    void newSlots_haveTheirOwnAxisInTheMenuFallback() {
        SysMenuMapper mapper = mock(SysMenuMapper.class);
        when(mapper.selectList(null)).thenReturn(List.of(
                menu(128, 41L, "修改客户保护日期（字段）", "customer:date:edit", 3, 1),
                menu(144, 41L, "最近开票日编辑（字段）", "customer:invoice-date:edit", 3, 1),
                menu(80, 0L, "客户导入", "customer:import", 3, 1),
                menu(49, 0L, "用户新增", "system:user:add", 3, 1),
                menu(50, 0L, "用户编辑", "system:user:edit", 3, 1),
                menu(91, 0L, "删除用户", "system:user:delete", 3, 1),
                menu(148, 0L, "激励排行查看", "incentive:rank:view", 3, 1)));
        org.springframework.jdbc.core.JdbcTemplate jdbc = mock(org.springframework.jdbc.core.JdbcTemplate.class);
        when(jdbc.queryForList(anyString())).thenReturn(java.util.List.of());
        Map<String, Map<String, Object>> byCode = new java.util.HashMap<>();
        for (Map<String, Object> m : new PermissionMetadataService(mapper, jdbc).list()) {
            byCode.put((String) m.get("code"), m);
        }

        assertEquals(Map.of("module", "customer", "action", "invoice_date_edit"),
                byCode.get("customer:invoice-date:edit").get("scopeAxis"));
        assertEquals(Map.of("module", "customer", "action", "import"), byCode.get("customer:import").get("scopeAxis"));
        assertEquals(Map.of("module", "incentive", "action", "rank_view"), byCode.get("incentive:rank:view").get("scopeAxis"));
        for (String code : List.of("system:user:add", "system:user:edit", "system:user:delete")) {
            assertEquals(Map.of("module", "system", "action", "user_manage"), byCode.get(code).get("scopeAxis"), code);
            assertEquals("DIRECT", byCode.get(code).get("scopeMode"), code);
            assertEquals(false, byCode.get(code).get("requiresOrgAdmin"), code);
        }
        assertTrue(PermissionMetadataService.REQUIRES_ORG_ADMIN.isEmpty(), "没有任何码再要求组织管理员身份");
    }

    @Test
    void readsRegistryTableWhenAvailable() {
        SysMenuMapper mapper = mock(SysMenuMapper.class);
        org.springframework.jdbc.core.JdbcTemplate jdbc = mock(org.springframework.jdbc.core.JdbcTemplate.class);
        java.util.Map<String, Object> row = new java.util.HashMap<>();
        row.put("code", "customer:date:edit"); row.put("name", "修改客户保护日期（字段）");
        row.put("type", "FIELD"); row.put("module", "customer"); row.put("parent_code", "customer:edit");
        row.put("scope_module", null); row.put("scope_action", null); row.put("scope_mode", "INHERIT");
        row.put("admin_only", 0); row.put("requires_org_admin", 0); row.put("deprecated", 0);
        row.put("no_endpoint", 0); row.put("depends_on", "customer:edit");
        when(jdbc.queryForList(anyString())).thenReturn(java.util.List.of(row));
        PermissionMetadataService svc = new PermissionMetadataService(mapper, jdbc);
        java.util.List<java.util.Map<String, Object>> meta = svc.list();
        assertEquals(1, meta.size());
        assertEquals("FIELD", meta.get(0).get("type"));
        assertEquals("customer:edit", meta.get(0).get("parentCode"));
        assertEquals("INHERIT", meta.get(0).get("scopeMode"));
    }
}
