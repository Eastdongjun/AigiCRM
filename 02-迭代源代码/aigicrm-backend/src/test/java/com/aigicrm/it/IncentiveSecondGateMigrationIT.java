package com.aigicrm.it;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 【INCENTIVE-SECOND-GATE-DELTA-20261216】迁移 {@code V2026.12.16.1}（激励的两个「第二道闸」）在真库上的四件事：
 * 两个新码登记在「四项激励」下、各绑给说好的角色、权限点注册表的行是对的；「激励编辑」从所有地方摘干净；
 * 这支迁移换个版本号再跑一遍，除了权限版本号什么都不变；有人把绑定删了再跑一遍，绑定会回来（兜底语句真的在兜底）。
 *
 * <p>继承 {@link AbstractRealDbIT}：用例能跑到，说明整条迁移链（含这一支）在空库上重放成功、应用起来了。</p>
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class IncentiveSecondGateMigrationIT extends AbstractRealDbIT {

    private static final String MIGRATION = "V2026.12.16.1__incentive_second_gate_codes.sql";
    private static final String CATEGORY_MANAGE = "incentive:category:manage";
    private static final String GRANT_MANAGE = "incentive:grant:manage";
    private static final String EDIT = "incentive:edit";
    /** 这次迁移动到的三个码；同一份清单写成 SQL 里的 IN (...) */
    private static final List<String> CODES = List.of(CATEGORY_MANAGE, GRANT_MANAGE, EDIT);
    private static final String CODE_LIST = "'" + CATEGORY_MANAGE + "','" + GRANT_MANAGE + "','" + EDIT + "'";

    // ==================== 重放完之后 ====================

    @Test
    void bothNewCodes_areButtonsUnderTheIncentiveGroup() {
        Map<String, Object> group = appJdbc.queryForList(
                "SELECT id FROM sys_menu WHERE menu_name = '四项激励' AND menu_type = 2 AND permission = 'incentive:view' AND status = 1")
                .stream().findFirst().orElseThrow(() -> new AssertionError("库里应有「四项激励」这个菜单行"));
        for (String code : List.of(CATEGORY_MANAGE, GRANT_MANAGE)) {
            List<String> rows = appJdbc.queryForList(
                    "SELECT CONCAT(menu_type, '|', parent_id, '|', status) FROM sys_menu WHERE permission = ?", String.class, code);
            assertEquals(List.of("3|" + group.get("id") + "|1"), rows, code + " 应正好是一行：按钮（3）、挂在「四项激励」下、在用");
        }
    }

    @Test
    void categoryManage_isBoundToAdminDirectorAndAffairs_andGrantManageOnlyToAdmin() {
        assertEquals(List.of("0", "05", "admin"), rolesBoundTo(CATEGORY_MANAGE),
                "「激励类别管理」上线时给系统管理员、销售总监（role_code 是 '0'）、行政（'05'）");
        assertEquals(List.of("admin"), rolesBoundTo(GRANT_MANAGE), "「激励专项授权」上线时只给系统管理员");
    }

    @Test
    void permissionMetadata_rowsAreAsPromised() {
        for (String code : List.of(CATEGORY_MANAGE, GRANT_MANAGE)) {
            List<String> rows = appJdbc.queryForList(
                    "SELECT CONCAT(type, '|', module, '|', IFNULL(parent_code, '-'), '|', IFNULL(scope_mode, '-'), '|', admin_only, '|', "
                            + "requires_org_admin, '|', deprecated, '|', no_endpoint, '|', IFNULL(depends_on, '-')) "
                            + "FROM sys_permission_meta WHERE code = ?", String.class, code);
            assertEquals(List.of("BUTTON|incentive|incentive:view|NONE|0|0|0|0|incentive:view"), rows,
                    code + " 的注册表行应是：按钮、激励模块、依附激励查看、不带档位、不需要组织管理员、不是仅管理员、没废弃、有接口（类型|模块|父码|范围模式|仅管理员|需组织管理员|废弃|无接口|依赖）");
        }
    }

    @Test
    void theEditCode_isRetiredEverywhere() {
        assertEditRetired("");
    }

    /** 「激励编辑」退役的四步各管各的地方：注册表标废弃、动作注册表停用、从所有角色解绑、菜单行停用（外加新轨授予表清掉） */
    private void assertEditRetired(String output) {
        List<Integer> menuStatus = appJdbc.queryForList("SELECT status FROM sys_menu WHERE permission = ?", Integer.class, EDIT);
        assertTrue(!menuStatus.isEmpty(), "菜单表里应还有「激励编辑」这一行（停用，不删）");
        for (Integer status : menuStatus) {
            assertEquals(0, status, "「激励编辑」的菜单行应停用（权限中心、角色授权树都不再出现）。迁移工具的输出：\n" + output);
        }
        assertEquals(List.of(), rolesBoundTo(EDIT), "「激励编辑」应从所有角色上解绑。迁移工具的输出：\n" + output);
        assertEquals(1, appJdbc.queryForObject("SELECT deprecated FROM sys_permission_meta WHERE code = ?", Integer.class, EDIT),
                "权限点注册表里的「激励编辑」应标废弃。迁移工具的输出：\n" + output);
        assertEquals(0, appJdbc.queryForObject("SELECT status FROM sys_action WHERE code = ?", Integer.class, EDIT),
                "动作注册表里的「激励编辑」应停用。迁移工具的输出：\n" + output);
        assertEquals(0L, appJdbc.queryForObject("SELECT COUNT(*) FROM sys_perm_grant WHERE action_code = ?", Long.class, EDIT),
                "新轨授予表里不应再有「激励编辑」的行。迁移工具的输出：\n" + output);
    }

    // ==================== 再跑一遍这支迁移 ====================

    /** 换个版本号照部署脚本的方式再跑一遍：除了权限版本号全员再加一，什么都不该变 */
    @Test
    void rerunningTheMigrationChangesNothingButThePermissionVersion() {
        Map<String, List<String>> before = touchedRows();
        long versionSumBefore = appJdbc.queryForObject("SELECT COALESCE(SUM(perm_version), 0) FROM sys_user", Long.class);
        long users = appJdbc.queryForObject("SELECT COUNT(*) FROM sys_user", Long.class);
        String fakeVersion = "9999.99.99.21";

        String output = EmptyDbReplayer.rerunAlone(ENV, migrationFile(), fakeVersion);

        assertEquals(before, touchedRows(), "重跑之后这次迁移动到的行应原样不动。迁移工具的输出：\n" + output);
        assertEquals(versionSumBefore + users,
                appJdbc.queryForObject("SELECT COALESCE(SUM(perm_version), 0) FROM sys_user", Long.class),
                "重跑应让每个人的权限版本号正好再加一（登录态里的权限靠它自愈）");
        // 这一行历史只是这次重跑留下的，删掉，库里只留真正的重放记录
        ENV.admin().update("DELETE FROM flyway_schema_history WHERE version = ?", fakeVersion);
    }

    /** 绑定被人在库里删掉之后（比如误删）：再跑一遍这支迁移，说好给的角色会回来——「空库重放将全员 403」那道契约防的就是这个 */
    @Test
    void runningTheMigrationAgain_restoresBindingsThatWereLost() {
        String fakeVersion = "9999.99.99.22";
        try {
            int removed = ENV.admin().update(
                    "DELETE rm FROM sys_role_menu rm JOIN sys_menu m ON m.id = rm.menu_id WHERE m.permission IN (?, ?)", CATEGORY_MANAGE, GRANT_MANAGE);
            assertEquals(4, removed, "库里应有 3 + 1 条绑定可删（少了说明前面的断言没在看真的行）");
            assertEquals(List.of(), rolesBoundTo(CATEGORY_MANAGE));
            assertEquals(List.of(), rolesBoundTo(GRANT_MANAGE));

            String output = EmptyDbReplayer.rerunAlone(ENV, migrationFile(), fakeVersion);

            assertEquals(List.of("0", "05", "admin"), rolesBoundTo(CATEGORY_MANAGE), "「激励类别管理」的绑定应回来。迁移工具的输出：\n" + output);
            assertEquals(List.of("admin"), rolesBoundTo(GRANT_MANAGE), "「激励专项授权」的绑定应回来。迁移工具的输出：\n" + output);
        } finally {
            // 半路断言失败时绑定可能还缺着：再跑一遍把它补回来，免得后面的用例类在「管理员也没有这两个码」的库上跑
            if (!rolesBoundTo(CATEGORY_MANAGE).equals(List.of("0", "05", "admin")) || !rolesBoundTo(GRANT_MANAGE).equals(List.of("admin"))) {
                EmptyDbReplayer.rerunAlone(ENV, migrationFile(), "9999.99.99.23");
                ENV.admin().update("DELETE FROM flyway_schema_history WHERE version = ?", "9999.99.99.23");
            }
            // 这一行历史只是这次重跑留下的，删掉，库里只留真正的重放记录
            ENV.admin().update("DELETE FROM flyway_schema_history WHERE version = ?", fakeVersion);
        }
    }

    /**
     * 照生产的样子把库摆回上线前，再跑一遍这支迁移。为什么要摆：空库重放出来的库里「激励编辑」没人持有也不奇怪，
     * 只看重放完的库，「从所有角色解绑」这一步根本没跑过。生产的样子取自 12-16 生产配置的只读副本：
     * 系统管理员、销售总监、行政、销售员四个角色都持有它。
     */
    @Test
    void runningTheMigrationOnProdLikeRows_retiresTheEditCodeThatIsStillBound() {
        String fakeVersion = "9999.99.99.24";
        String rescueVersion = "9999.99.99.25";
        try {
            int rebound = ENV.admin().update(
                    "INSERT INTO sys_role_menu (role_id, menu_id) SELECT r.id, m.id FROM sys_role r JOIN sys_menu m ON m.permission = ? "
                            + "WHERE r.role_code IN ('admin', '0', '05', '06') AND r.status = 1", EDIT);
            assertEquals(4, rebound, "应正好给四个角色各绑一行（库里「激励编辑」应只有一行菜单）");
            ENV.admin().update("UPDATE sys_menu SET status = 1 WHERE permission = ?", EDIT);
            ENV.admin().update("UPDATE sys_action SET status = 1 WHERE code = ?", EDIT);
            ENV.admin().update("UPDATE sys_permission_meta SET deprecated = 0 WHERE code = ?", EDIT);
            ENV.admin().update("INSERT INTO sys_perm_grant (tenant_id, subject_type, subject_id, action_code) VALUES (1, 'USER', '999901', ?)", EDIT);
            assertEquals(List.of("0", "05", "06", "admin"), rolesBoundTo(EDIT), "库里应已是上线前的样子：四个角色都持有「激励编辑」");
            List<String> newCodes = List.of(CATEGORY_MANAGE, GRANT_MANAGE);
            Map<String, List<String>> newCodeRowsBefore = rowsOf(newCodes);

            String output = EmptyDbReplayer.rerunAlone(ENV, migrationFile(), fakeVersion);

            assertEditRetired(output);
            assertEquals(newCodeRowsBefore, rowsOf(newCodes), "两个新码的行应原样不动。迁移工具的输出：\n" + output);
        } finally {
            // 半路断言失败时库里可能还留着摆回去的行：再跑一遍把它收干净，免得后面的用例类在「销售员持有激励编辑」的库上跑
            if (!rolesBoundTo(EDIT).isEmpty()) {
                EmptyDbReplayer.rerunAlone(ENV, migrationFile(), rescueVersion);
            }
            // 这两行历史只是重跑留下的，删掉，库里只留真正的重放记录
            ENV.admin().update("DELETE FROM flyway_schema_history WHERE version IN (?, ?)", fakeVersion, rescueVersion);
        }
    }

    // ==================== 取数 ====================

    private Path migrationFile() {
        Path migration = ENV.mainResources().resolve("db/migration/" + MIGRATION);
        assertTrue(Files.isRegularFile(migration), () -> "找不到这支迁移：" + migration);
        return migration;
    }

    /** 持有这个码的启用角色，按 role_code 排序 */
    private List<String> rolesBoundTo(String code) {
        return appJdbc.queryForList(
                "SELECT r.role_code FROM sys_role r WHERE r.status = 1 AND EXISTS ("
                        + "SELECT 1 FROM sys_role_menu rm JOIN sys_menu m ON m.id = rm.menu_id WHERE rm.role_id = r.id AND m.permission = ?) "
                        + "ORDER BY r.role_code", String.class, code);
    }

    /** 这次迁移动到的表里、和这次改动有关的行：表 → 每行的规范文本（排序后） */
    private Map<String, List<String>> touchedRows() {
        return rowsOf(CODES);
    }

    private Map<String, List<String>> rowsOf(List<String> codes) {
        String list = codes.stream().map(c -> "'" + c + "'").collect(java.util.stream.Collectors.joining(","));
        Map<String, List<String>> out = new LinkedHashMap<>();
        out.put("sys_menu", appJdbc.queryForList(
                "SELECT CONCAT(id, '|', permission, '|', parent_id, '|', menu_type, '|', status) FROM sys_menu WHERE permission IN (" + list + ") ORDER BY id",
                String.class));
        out.put("sys_role_menu", appJdbc.queryForList(
                "SELECT CONCAT(rm.role_id, '|', m.permission) FROM sys_role_menu rm JOIN sys_menu m ON m.id = rm.menu_id "
                        + "WHERE m.permission IN (" + list + ") ORDER BY rm.role_id, m.permission", String.class));
        out.put("sys_action", appJdbc.queryForList(
                "SELECT CONCAT(code, '|', status) FROM sys_action WHERE code IN (" + list + ") ORDER BY code", String.class));
        out.put("sys_perm_grant", appJdbc.queryForList(
                "SELECT CONCAT(action_code, '|', COUNT(*)) FROM sys_perm_grant WHERE action_code IN (" + list + ") "
                        + "GROUP BY action_code ORDER BY action_code", String.class));
        out.put("sys_permission_meta", appJdbc.queryForList(
                "SELECT CONCAT(code, '|', IFNULL(parent_code, '-'), '|', IFNULL(depends_on, '-'), '|', admin_only, '|', requires_org_admin, '|', deprecated) "
                        + "FROM sys_permission_meta WHERE code IN (" + list + ") ORDER BY code", String.class));
        return out;
    }
}
