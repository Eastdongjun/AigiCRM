package com.aigicrm.it;

import com.aigicrm.module.system.entity.SysRole;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 【TEST-GAP-PC-DEFECTS-DELTA-20261216 · CHK-20261215-04】范围配置每保存一次，全员的 {@code perm_version} 都要变大——真库、真链路。
 *
 * <p>这一列是缓存漏清、Redis 写失败时的兜底：登录态里的版本号和库里对不上，下次请求就重新装载。
 * 此前只断言过「权限纪元」变了（Redis 里那一份），没有人看过这一列——整体检查把那句 UPDATE 去掉，三道全绿。
 * 单元那一份在 {@code RolePermScopeServiceTest}；这里走接口：保存若干条、清空、用户级保存、角色编码改名、删除角色。</p>
 *
 * <p>只断言「变大」、不断言具体的数：别的路径（比如建角色）也可能让全员 +1，钉死数字会把不相干的改动也判红。</p>
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ScopeWritesBumpPermVersionIT extends AbstractControllerFullEnvIT {

    private static final String GRANT = "/api/system/perm-center/grant";
    private static final String ROLES = "/api/system/roles";

    private long admin;
    private long alice;
    private long bob;
    /** 第一条用例改动的角色 */
    private ItFixtures.Role role;
    /** 第二条用例用的另一个角色：两条用例各用各的，谁先跑、跑到一半都不串 */
    private ItFixtures.Role untouchedRole;
    /** 经接口建的角色和它改名后的编码：收尾时把这两个编码名下的范围配置行删掉（角色本身基类按编号删） */
    private String createdCode;
    private String renamedCode;

    @BeforeAll
    void seed() {
        admin = adminIn(company, "版本-管理员", "system:scope:grant", "system:role:view", "system:role:add",
                "system:role:edit", "system:role:delete");
        alice = userWith("版本-甲", "customer:view");
        bob = userWith("版本-乙", "customer:view");
        role = fx.role("版本-被改的角色", "self");
        fx.grantPermission(role, "customer:view");
        untouchedRole = fx.role("版本-没被改的角色", "self");
    }

    @org.junit.jupiter.api.AfterAll
    void cleanWhatHangsOnTheRoles() {
        // 经接口保存会换一行新的配置、写授予表：这两样不是夹具插的，按角色编码清掉（夹具那一个 + 经接口建的那一个）
        for (String code : new String[] {role.code(), createdCode, renamedCode}) {
            if (code == null) {
                continue;
            }
            appJdbc.update("DELETE FROM role_perm_scope WHERE assignee_type = 'ROLE' AND assignee_key = ?", code);
            appJdbc.update("DELETE FROM sys_perm_grant WHERE subject_type = 'ROLE' AND subject_id = ?", code);
        }
        appJdbc.update("DELETE FROM sys_perm_grant WHERE subject_type = 'USER' AND subject_id = ?", String.valueOf(alice));
        if (renamedCode != null) {
            appJdbc.update("DELETE FROM sys_role_org WHERE role_id IN (SELECT id FROM sys_role WHERE role_code = ?)", renamedCode);
        }
    }

    /** 两个夹具账号库里的 perm_version（按编号排序） */
    private List<Long> versions() {
        return appJdbc.queryForList("SELECT perm_version FROM sys_user WHERE id IN (?, ?) ORDER BY id", Long.class, alice, bob);
    }

    /** 【2026-12-29】统一保存要求必填 expectedEpoch（乐观锁）；每次保存前取当前版本 */
    private long epoch() {
        Long e = appJdbc.queryForObject("SELECT epoch FROM sys_perm_epoch WHERE id = 1", Long.class);
        return e == null ? 1L : e;
    }

    private List<Long> bumpedSince(List<Long> before, String what) {
        List<Long> after = versions();
        assertEquals(2, after.size(), "两个夹具账号都在");
        for (int i = 0; i < after.size(); i++) {
            assertTrue(after.get(i) > before.get(i),
                    what + "：全员的 perm_version 都要变大（" + before + " → " + after + "），第 " + i + " 个没变");
        }
        return after;
    }

    @Test
    void scopeSaves_roleRenamesAndRoleDeletes_eachMakeEveryUsersPermVersionGrow() throws Exception {
        List<Long> seen = versions();
        Map<String, Object> viewAll = Map.of("actionCode", "customer:view", "scopeType", "all", "anchor", "OWNER");
        Map<String, Object> viewSelf = Map.of("actionCode", "customer:view", "scopeType", "self", "anchor", "OWNER");

        // 【2026-12-29】旧 /api/system/perm-scopes 写入口已停用，改走权限中心统一保存接口
        assertOk(call(admin, json(put(GRANT), Map.of("subjectType", "ROLE", "subjectKey", role.code(),
                "expectedEpoch", epoch(), "scopes", List.of(viewAll)))), "给角色保存一条范围配置");
        seen = bumpedSince(seen, "保存范围配置");

        assertOk(call(admin, json(put(GRANT), Map.of("subjectType", "ROLE", "subjectKey", role.code(),
                "expectedEpoch", epoch(), "scopes", List.of(viewSelf)))), "改角色的范围配置");
        seen = bumpedSince(seen, "改范围配置");

        assertOk(call(admin, json(put(GRANT), Map.of("subjectType", "USER", "subjectKey", String.valueOf(alice),
                "expectedEpoch", epoch(), "scopes", List.of(viewSelf)))), "给用户保存一条范围配置");
        // 这里的返回值不接：下一段（建角色）开头会重新取一次基线
        bumpedSince(seen, "用户级范围配置");

        SysRole body = new SysRole();
        body.setRoleName("IT夹具-" + fx.tag() + "-角色-要改名的");
        body.setRoleCode("it-" + fx.tag() + "-role-bump");
        // 【2026-12-29 D2】dataScope 不再经角色 API 写入（400）；新建角色由库默认 self 兜底
        body.setStatus(1);
        assertOk(call(admin, json(post(ROLES), body)), "建一个角色");
        createdCode = body.getRoleCode();
        long roleId = appJdbc.queryForObject("SELECT id FROM sys_role WHERE role_code = ?", Long.class, createdCode);
        fx.cleanupLater("sys_role", roleId);
        seen = versions();

        SysRole rename = new SysRole();
        rename.setRoleCode(createdCode + "-renamed");
        assertOk(call(admin, json(put(ROLES + "/" + roleId), rename)), "改角色编码");
        renamedCode = rename.getRoleCode();
        seen = bumpedSince(seen, "角色编码改名（迁移它的范围配置）");

        assertOk(call(admin, delete(ROLES + "/" + roleId)), "删除角色");
        bumpedSince(seen, "删除角色（清掉它的范围配置）");
        assertEquals(0L, count("SELECT COUNT(*) FROM role_perm_scope WHERE role_code = ?", createdCode), "旧编码名下没有范围配置留着");
        assertEquals(0L, count("SELECT COUNT(*) FROM role_perm_scope WHERE role_code = ?", renamedCode), "新编码名下也没有");
    }

    /** 没有保存范围配置的码的人调不了：没有写发生，版本号也不动 */
    @Test
    void withoutTheGrantCode_nothingIsWritten_andTheVersionStays() throws Exception {
        List<Long> before = versions();

        assertDeniedByPermission(call(alice, json(put(GRANT), Map.of(
                "subjectType", "ROLE", "subjectKey", untouchedRole.code(),
                "scopes", List.of(Map.of("actionCode", "customer:view", "scopeType", "all", "anchor", "OWNER"))))),
                "没有授权码的人保存范围配置");

        assertEquals(before, versions(), "没有写发生：版本号不动");
        assertEquals(0L, count("SELECT COUNT(*) FROM role_perm_scope WHERE assignee_type = 'ROLE' AND assignee_key = ?", untouchedRole.code()),
                "配置也没写进去");
        assertEquals(0L, count("SELECT COUNT(*) FROM sys_perm_grant WHERE subject_type = 'ROLE' AND subject_id = ?", untouchedRole.code()),
                "新轨授权表也没写进去");
    }
}
