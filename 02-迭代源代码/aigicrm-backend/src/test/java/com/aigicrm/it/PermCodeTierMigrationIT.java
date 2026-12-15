package com.aigicrm.it;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 【PERM-CODE-TIER-DELTA-20261215】迁移 {@code V2026.12.15.1}（权限一律「权限码 + 数据范围档位」）在真库上的三件事：
 * 重放完之后退役的码从所有地方摘干净、元数据指向各自的档位槽；照生产的样子放几行配置再把这支迁移跑一遍，
 * 拷出来的行、按持码补的行和承诺的一样；这支迁移换个版本号再跑一遍，除了权限版本号什么都不变。
 *
 * <p>继承 {@link AbstractRealDbIT}：用例能跑到，说明整条迁移链（含这一支）在空库上重放成功、应用起来了。</p>
 *
 * <p>为什么要自己放配置再跑一遍：空库里「客户·编辑」「激励·统计」的范围行是 0 行——生产上这些行是管理员在权限中心
 * 配出来的，不在迁移链里。只看重放完的库，「原样拷贝」这一步根本没跑过。拿生产配置的只读副本做的逐行预演
 * （新增 21 行 / 改写 1 行 / 幂等）记在变更单第十一节，这里钉的是规则本身。</p>
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PermCodeTierMigrationIT extends AbstractRealDbIT {

    private static final String MIGRATION = "V2026.12.15.1__perm_code_tier_delta.sql";
    private static final String OWNER = "OWNER";
    /** 这次迁移动到的权限码（两个日期码、客户导入、三个用户码、激励排行查看）加退役的 finance:manage */
    private static final List<String> CODES = List.of("customer:date:edit", "customer:invoice-date:edit", "customer:import",
            "system:user:add", "system:user:edit", "system:user:delete", "incentive:rank:view", "finance:manage");
    /** 同一份清单写成 SQL 里的 IN (...)：只从 CODES 来，不另抄一份 */
    private static final String CODE_LIST =
            CODES.stream().map(code -> "'" + code + "'").collect(Collectors.joining(", "));

    private ItFixtures fx;
    /** 本类自己放进去的范围行的主体（角色编码 / 用户编号文本），收尾时连同迁移拷出来的行一起删 */
    private final List<String> seededAssignees = new ArrayList<>();

    @BeforeAll
    void seed() {
        fx = newFixtures();
    }

    @AfterAll
    void clean() {
        for (String assignee : seededAssignees) {
            ENV.admin().update("DELETE FROM role_perm_scope WHERE assignee_key = ?", assignee);
        }
        fx.cleanup();
    }

    // ==================== 重放完之后 ====================

    @Test
    void financeManageIsRetiredEverywhere() {
        List<Integer> menuStatus = appJdbc.queryForList("SELECT status FROM sys_menu WHERE permission = 'finance:manage'", Integer.class);
        assertFalse(menuStatus.isEmpty(), "菜单表里应还有 finance:manage 这一行（停用，不删）");
        for (Integer status : menuStatus) {
            assertEquals(0, status, "finance:manage 的菜单行应停用（权限中心、角色授权树都不再出现）");
        }
        assertEquals(0L, count("SELECT COUNT(*) FROM sys_role_menu rm JOIN sys_menu m ON m.id = rm.menu_id WHERE m.permission = 'finance:manage'"),
                "finance:manage 应从所有角色上解绑");
        assertEquals(0L, count("SELECT COUNT(*) FROM sys_perm_grant WHERE action_code = 'finance:manage'"),
                "新轨授予表里不应再有 finance:manage 的行");
        assertEquals(0, appJdbc.queryForObject("SELECT status FROM sys_action WHERE code = 'finance:manage'", Integer.class),
                "动作注册表里的 finance:manage 应停用");
        assertEquals(1, appJdbc.queryForObject("SELECT deprecated FROM sys_permission_meta WHERE code = 'finance:manage'", Integer.class),
                "权限点注册表里的 finance:manage 应标废弃");
    }

    @Test
    void permissionMetadataPointsEachCodeAtItsOwnSlot() {
        Map<String, String> expected = new LinkedHashMap<>();
        expected.put("customer:date:edit", "customer|date_edit|DIRECT|0|0");
        expected.put("customer:invoice-date:edit", "customer|invoice_date_edit|DIRECT|0|0");
        expected.put("customer:import", "customer|import|DIRECT|0|0");
        expected.put("system:user:add", "system|user_manage|DIRECT|0|0");
        expected.put("system:user:edit", "system|user_manage|DIRECT|0|0");
        expected.put("system:user:delete", "system|user_manage|DIRECT|0|0");
        expected.put("incentive:rank:view", "incentive|rank_view|DIRECT|0|0");
        List<String> wrong = new ArrayList<>();
        for (Map.Entry<String, String> entry : expected.entrySet()) {
            List<String> found = appJdbc.queryForList(
                    "SELECT CONCAT(scope_module, '|', scope_action, '|', scope_mode, '|', requires_org_admin, '|', deprecated) "
                            + "FROM sys_permission_meta WHERE code = ?", String.class, entry.getKey());
            if (!found.equals(List.of(entry.getValue()))) {
                wrong.add(entry.getKey() + " 应是 " + entry.getValue() + "（范围模块|动作|模式|需组织管理员|废弃），库里是 " + found);
            }
        }
        assertTrue(wrong.isEmpty(), () -> String.join("\n", wrong));
    }

    @Test
    void actionRegistryMarksTheCodesAsScopeBound() {
        for (String code : List.of("customer:date:edit", "customer:invoice-date:edit", "customer:import",
                "system:user:add", "system:user:edit", "system:user:delete", "incentive:rank:view")) {
            assertEquals(1, appJdbc.queryForObject("SELECT scope_required FROM sys_action WHERE code = ?", Integer.class, code),
                    code + " 在动作注册表里应标成「参与数据范围」");
        }
    }

    @Test
    void userManageSlotGivesEveryCodeHoldingRoleItsTier() {
        List<Map<String, Object>> roles = appJdbc.queryForList(
                "SELECT sr.role_code, sr.data_scope FROM sys_role sr WHERE sr.status = 1 AND sr.role_code IS NOT NULL AND EXISTS ("
                        + "SELECT 1 FROM sys_role_menu rm JOIN sys_menu m ON m.id = rm.menu_id "
                        + "WHERE rm.role_id = sr.id AND m.permission IN ('system:user:add','system:user:edit','system:user:delete'))");
        assertFalse(roles.isEmpty(), "空库里应有持有用户管理码的角色（迁移链种进去的），否则这条用例是空的");
        List<String> wrong = new ArrayList<>();
        for (Map<String, Object> role : roles) {
            String expected = "all".equals(String.valueOf(role.get("data_scope"))) ? "all" : "region";
            List<String> rows = appJdbc.queryForList(
                    "SELECT CONCAT(scope_level, '/', anchor) FROM role_perm_scope WHERE assignee_type = 'ROLE' AND assignee_key = ? AND module = 'system' AND action = 'user_manage'",
                    String.class, role.get("role_code"));
            if (!rows.equals(List.of(expected + "/ORG"))) {
                wrong.add("角色 " + role.get("role_code") + " 的「用户管理」档应是 " + expected + "/ORG，库里是 " + rows);
            }
        }
        assertTrue(wrong.isEmpty(), () -> String.join("\n", wrong));
    }

    // ==================== 照生产的样子放几行，再跑一遍这支迁移 ====================

    /**
     * 放进去的行照生产配置里的几种形态：角色级的「客户·编辑」（大区 / 按组织）、「激励·统计」（办事处 / 按人），
     * 个人级的「客户·编辑」（仅本人），数据范围是全公司的角色留着一行很窄的「客户导入」旧配置（以前没人读），
     * 有个人级默认范围行的持码人。跑完迁移之后：
     * 两个日期档 = 原客户·编辑的档；激励·排行 = 原激励·统计的档；客户导入、用户管理按持码补行；
     * 全公司角色的那行旧配置摆回全公司（锚点不动）；有默认范围行的人另补个人级的行。
     */
    @Test
    void runningTheMigrationOnProdLikeRows_producesThePromisedRows() {
        ItFixtures.Role sales = fx.role("迁移-大区角色", "self");
        ItFixtures.Role boss = fx.role("迁移-全公司角色", "all");
        long salesUser = fx.user("迁移-大区的人", null, null, null);
        seededAssignees.add(sales.code());
        seededAssignees.add(boss.code());
        seededAssignees.add(String.valueOf(salesUser));

        fx.roleScope(sales, "customer", "edit", "region", "ORG");
        fx.roleScope(sales, "incentive", "stats_view", "office", OWNER);
        fx.userScope(salesUser, "customer", "edit", "self", OWNER);
        // 这个档以前没人读，库里留着一行很窄的旧配置
        fx.roleScope(boss, "customer", "import", "office", OWNER);
        for (String code : List.of("customer:import", "system:user:edit")) {
            fx.grantPermission(sales, code);
            fx.grantPermission(boss, code);
        }
        long wildcardUser = fx.user("迁移-有默认范围行的人", null, null, null);
        fx.grantRole(wildcardUser, sales);
        fx.userScope(wildcardUser, "*", "*", "self", OWNER);
        seededAssignees.add(String.valueOf(wildcardUser));

        String output = EmptyDbReplayer.rerunAlone(ENV, migrationFile(), "9999.99.99.3");

        List<String> wrong = new ArrayList<>();
        String salesUserKey = String.valueOf(salesUser);
        String wildcardKey = String.valueOf(wildcardUser);
        // 原样拷贝：主体、档、锚点、role_code 列都要相同（夹具的 USER 行 role_code 列存的就是用户编号文本）
        expectRow(wrong, "ROLE", sales.code(), "customer", "date_edit", "region/ORG/" + sales.code());
        expectRow(wrong, "ROLE", sales.code(), "customer", "invoice_date_edit", "region/ORG/" + sales.code());
        expectRow(wrong, "USER", salesUserKey, "customer", "date_edit", "self/OWNER/" + salesUserKey);
        expectRow(wrong, "USER", salesUserKey, "customer", "invoice_date_edit", "self/OWNER/" + salesUserKey);
        expectRow(wrong, "ROLE", sales.code(), "incentive", "rank_view", "office/OWNER/" + sales.code());
        // 按持码补行
        expectRow(wrong, "ROLE", sales.code(), "customer", "import", "region/ORG/" + sales.code());
        expectRow(wrong, "ROLE", sales.code(), "system", "user_manage", "region/ORG/" + sales.code());
        expectRow(wrong, "ROLE", boss.code(), "system", "user_manage", "all/ORG/" + boss.code());
        expectRow(wrong, "USER", wildcardKey, "customer", "import", "region/ORG/" + wildcardKey);
        expectRow(wrong, "USER", wildcardKey, "system", "user_manage", "region/ORG/" + wildcardKey);
        // 全公司角色留着的那行旧的「客户导入」配置：档位摆回全公司，锚点原样不动
        expectRow(wrong, "ROLE", boss.code(), "customer", "import", "all/OWNER/" + boss.code());
        // 没有持码的角色不补行（全公司角色本来就没有「客户·编辑」的行，也不会凭空拷出日期档）
        assertEquals(0L, count("SELECT COUNT(*) FROM role_perm_scope WHERE assignee_key = ? AND module = 'customer' AND action IN ('date_edit','invoice_date_edit')",
                boss.code()), "没有「客户·编辑」范围行的角色不应凭空多出日期档");
        assertTrue(wrong.isEmpty(), () -> "这支迁移跑完之后的范围行与承诺的不一样：\n" + String.join("\n", wrong)
                + "\n迁移工具的输出：\n" + output);

        // 这一行历史只是这次重跑留下的，删掉，库里只留真正的重放记录
        ENV.admin().update("DELETE FROM flyway_schema_history WHERE version = ?", "9999.99.99.3");
    }

    /** 这支迁移再跑一遍（换个版本号，照部署脚本的方式）：除了权限版本号全员再加一，什么都不该变 */
    @Test
    void rerunningTheMigrationChangesNothingButThePermissionVersion() {
        Map<String, List<String>> before = touchedRows();
        long versionSumBefore = appJdbc.queryForObject("SELECT COALESCE(SUM(perm_version), 0) FROM sys_user", Long.class);
        long users = appJdbc.queryForObject("SELECT COUNT(*) FROM sys_user", Long.class);
        String fakeVersion = "9999.99.99.4";

        String output = EmptyDbReplayer.rerunAlone(ENV, migrationFile(), fakeVersion);

        assertEquals(before, touchedRows(), "重跑之后这次迁移动到的行应原样不动。迁移工具的输出：\n" + output);
        assertEquals(versionSumBefore + users,
                appJdbc.queryForObject("SELECT COALESCE(SUM(perm_version), 0) FROM sys_user", Long.class),
                "重跑应让每个人的权限版本号正好再加一（登录态里的档位配置靠它自愈）");
        Integer applied = ENV.admin().queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE version = ? AND success = 1", Integer.class, fakeVersion);
        assertEquals(1, applied, () -> "重跑应成功并记下历史。迁移工具的输出：\n" + output);
        // 这一行历史只是这次重跑留下的，删掉，库里只留真正的重放记录
        ENV.admin().update("DELETE FROM flyway_schema_history WHERE version = ?", fakeVersion);
    }

    // ==================== 取数 ====================

    private Path migrationFile() {
        Path migration = ENV.mainResources().resolve("db/migration/" + MIGRATION);
        assertTrue(Files.isRegularFile(migration), () -> "找不到这支迁移：" + migration);
        return migration;
    }

    /** 这一行范围配置应正好是这一种（档/锚点/role_code 列）；不是就把差异记下来 */
    private void expectRow(List<String> wrong, String assigneeType, String assigneeKey, String module, String action, String expected) {
        List<String> found = appJdbc.queryForList(
                "SELECT CONCAT(IFNULL(scope_level, '-'), '/', IFNULL(anchor, '-'), '/', IFNULL(role_code, '-')) FROM role_perm_scope "
                        + "WHERE assignee_type = ? AND assignee_key = ? AND module = ? AND action = ?",
                String.class, assigneeType, assigneeKey, module, action);
        if (!found.equals(List.of(expected))) {
            wrong.add(assigneeType + " " + assigneeKey + " 的 " + module + "×" + action + " 应是 " + expected + "（档/锚点/role_code），库里是 " + found);
        }
    }

    private long count(String sql, Object... args) {
        return appJdbc.queryForObject(sql, Long.class, args);
    }

    /** 这次迁移动到的六张表里、和这次改动有关的行：表 → 每行的规范文本（排序后）。条件里的权限码清单取自 CODES（和迁移动到的码一个出处） */
    private Map<String, List<String>> touchedRows() {
        Map<String, List<String>> out = new LinkedHashMap<>();
        out.put("role_perm_scope", appJdbc.queryForList(
                "SELECT CONCAT(assignee_type, '|', assignee_key, '|', module, '|', action, '|', anchor, '|', scope_level, '|', role_code) "
                        + "FROM role_perm_scope ORDER BY assignee_type, assignee_key, module, action, anchor", String.class));
        out.put("sys_menu", appJdbc.queryForList(
                "SELECT CONCAT(id, '|', permission, '|', status) FROM sys_menu WHERE permission IN (" + CODE_LIST + ") ORDER BY id",
                String.class));
        out.put("sys_role_menu", appJdbc.queryForList(
                "SELECT CONCAT(rm.role_id, '|', m.permission) FROM sys_role_menu rm JOIN sys_menu m ON m.id = rm.menu_id "
                        + "WHERE m.permission IN (" + CODE_LIST + ") ORDER BY rm.role_id, m.permission", String.class));
        out.put("sys_action", appJdbc.queryForList(
                "SELECT CONCAT(code, '|', status, '|', scope_required) FROM sys_action WHERE code IN (" + CODE_LIST + ") ORDER BY code",
                String.class));
        out.put("sys_perm_grant", appJdbc.queryForList(
                "SELECT CONCAT(action_code, '|', COUNT(*)) FROM sys_perm_grant WHERE action_code IN (" + CODE_LIST + ") "
                        + "GROUP BY action_code ORDER BY action_code", String.class));
        out.put("sys_permission_meta", appJdbc.queryForList(
                "SELECT CONCAT(code, '|', scope_module, '|', scope_action, '|', scope_mode, '|', requires_org_admin, '|', deprecated) "
                        + "FROM sys_permission_meta WHERE code IN (" + CODE_LIST + ") ORDER BY code", String.class));
        return out;
    }
}
