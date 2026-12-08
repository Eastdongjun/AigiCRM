package com.aigicrm.it;

import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 【QUALITY-BASE-DELTA-20261208 S2】迁移链在真库上跑完之后，应用能不能按生产的样子起来、库和代码对不对得上。
 *
 * <p>继承 {@link AbstractRealDbIT}：这个类的用例能跑到，本身就说明迁移重放完、应用带着租户隔离开关启动成功了
 * （启动自检会逐张表查 tenant_id 列，缺一张就拒绝启动）。</p>
 *
 * <p>「实体映射的列在库里都有」是拿真库替掉原来那一步：仓库里有个对照脚本 {@code check_schema_entity.py}，
 * 要一份本地导出的库结构才跑得起来，所以 CI 上一直是跳过的。</p>
 *
 * <p>另外三段钉的是「按迁移链建出来的库 = 生产库的结构」里补上的那 13 个对象
 * （{@code V2026.12.08.1}，见 MIGRATION-CHAIN-GAP-DELTA-20261208）：重放完都有、这支迁移重跑不改任何东西、
 * 操作日志确实改不了删不掉。</p>
 */
class EmptyReplayIT extends AbstractRealDbIT {

    @Test
    void migrationsAllAppliedWithoutFailure() {
        Integer failed = appJdbc.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 0", Integer.class);
        assertEquals(0, failed, "迁移历史里不该有失败的记录");
    }

    @Test
    void everyStagedMigrationIsApplied() {
        Set<String> staged = ENV.stagedVersions();
        assertFalse(staged.isEmpty(), "重放之后应该记下重放集");
        for (String version : staged) {
            assertTrue(ENV.appliedVersions().contains(version), "迁移 V" + version + " 在库里没有成功应用的记录");
        }
        if (ENV.mode() == ItEnvironment.Mode.EMPTY) {
            // 空库是从头跑的：库里有的应该正好是重放集，不多也不少
            assertEquals(staged, ENV.appliedVersions(), "空库重放后已应用的版本集合应与重放集一致");
        }
    }

    @Test
    void appBootsWithTenantIsolationLikeProduction() {
        assertTrue(List.of(environment.getActiveProfiles()).contains("prod"), "应按生产档启动");
        assertEquals("true", environment.getProperty("aigicrm.tenant.enable"), "生产档下租户隔离必须是开着的");

        MybatisPlusInterceptor interceptor = applicationContext.getBean(MybatisPlusInterceptor.class);
        boolean tenantInterceptorPresent = interceptor.getInterceptors().stream()
                .anyMatch(inner -> inner.getClass().getSimpleName().equals("TenantLineInnerInterceptor"));
        assertTrue(tenantInterceptorPresent, "租户隔离开着时，拦截器链里必须有租户拦截器");

        // 应用连库用的账号：与生产同名，不是 root
        String currentUser = appJdbc.queryForObject("SELECT CURRENT_USER()", String.class);
        assertTrue(currentUser.startsWith(ItEnvironment.APP_USER + "@"), "应用应以 " + ItEnvironment.APP_USER
                + " 连库，实际是 " + currentUser);
    }

    @Test
    void appAccountHasNoDdlPrivilege() {
        try {
            // 生产上应用账号没有建表权限；测试环境也一样，否则「线上跑不过的语句」在这里测不出来
            DataAccessException ex = assertThrows(DataAccessException.class,
                    () -> appJdbc.execute("CREATE TABLE it_grant_probe (id INT PRIMARY KEY)"),
                    "应用账号不应该能建表");
            // 必须是因为「没有权限」而被拒，不是因为别的错误（比如 SQL 写错）才失败
            assertTrue(ex.getCause() instanceof java.sql.SQLException,
                    "底层应当是数据库返回的错误，实际: " + ex.getCause());
            java.sql.SQLException sql = (java.sql.SQLException) ex.getCause();
            assertEquals(1142, sql.getErrorCode(),
                    "应当是 MySQL 的「没有该权限」(1142)，实际: " + sql.getMessage());
        } finally {
            // 万一真建出来了（说明授权不对），用管理连接收掉，不留给后面的用例
            ENV.admin().execute("DROP TABLE IF EXISTS it_grant_probe");
        }
    }

    @Test
    void everyEntityColumnExistsInRealDatabase() {
        List<TableInfo> tables = TableInfoHelper.getTableInfos();
        assertTrue(tables.size() > 0, "应用启动后应该登记了实体与表的映射");
        Map<String, Set<String>> columnsByTable = new HashMap<>();
        List<String> missing = new ArrayList<>();
        for (TableInfo table : tables) {
            Set<String> columns = columnsByTable.computeIfAbsent(table.getTableName(), this::loadColumns);
            if (table.getKeyColumn() != null) {
                checkColumn(table, table.getKeyColumn(), columns, missing);
            }
            for (var field : table.getFieldList()) {
                checkColumn(table, field.getColumn(), columns, missing);
            }
        }
        assertTrue(missing.isEmpty(), () -> "实体映射了库里没有的列（共 " + missing.size() + " 处）：\n"
                + String.join("\n", missing));
    }

    @Test
    void publicEndpointsOpenAndProtectedOnesNeedLogin() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());

        mockMvc.perform(get("/api/customer/list")).andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/system/configs/public"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data['system.name']").exists());
    }

    // ==================== 【MIGRATION-CHAIN-GAP-DELTA-20261208】生产有、迁移链此前没有的对象 ====================

    /** 补缺口那支迁移的文件名（换个版本号重跑时要用） */
    private static final String GAP_MIGRATION = "V2026.12.08.1__prod_only_indexes_and_sys_log_triggers.sql";

    /** 生产库早就有、迁移链此前缺的 13 个对象：11 个索引（表.索引名 → 列的顺序 与 是否唯一）加操作日志的 2 个触发器。
     *  取值照 12-07 的生产结构快照原样抄 */
    private static final Map<String, String> GAP_OBJECTS = Map.ofEntries(
            Map.entry("biz_approval_node.idx_node_approval_status", "approval_id,status,node_order 普通"),
            Map.entry("biz_approval_node.idx_node_approver_status", "approver_id,status 普通"),
            Map.entry("biz_customer.idx_cust_dept", "dept_id,deleted 普通"),
            Map.entry("biz_customer.idx_cust_expire", "deleted,status,expire_date 普通"),
            Map.entry("biz_customer.idx_cust_office", "office_id,deleted 普通"),
            Map.entry("biz_customer.idx_cust_owner", "owner_id,deleted 普通"),
            Map.entry("biz_sea_pool.idx_pool_customer_status", "customer_id,status 普通"),
            Map.entry("biz_sea_pool.idx_pool_pool_status", "pool_id,status,enter_date 普通"),
            Map.entry("sys_org_admin.uk_org_admin", "user_id,org_id 唯一"),
            Map.entry("sys_role_org.uk_role_org", "role_id,org_id 唯一"),
            Map.entry("sys_user_org.uk_user_org", "user_id,org_id 唯一"),
            Map.entry("触发器 trg_sys_log_no_upd", "BEFORE UPDATE"),
            Map.entry("触发器 trg_sys_log_no_del", "BEFORE DELETE"));

    @Test
    void databaseHasTheObjectsProductionAlreadyHas() {
        Map<String, String> found = objectsOfGapTables();
        List<String> wrong = new ArrayList<>();
        for (Map.Entry<String, String> expected : GAP_OBJECTS.entrySet()) {
            if (!expected.getValue().equals(found.get(expected.getKey()))) {
                wrong.add(expected.getKey() + " 应为「" + expected.getValue() + "」，库里是「" + found.get(expected.getKey()) + "」");
            }
        }
        assertTrue(wrong.isEmpty(), () -> "库里缺生产库已有的对象（共 " + wrong.size() + " 处）：\n" + String.join("\n", wrong));
    }

    /** 补缺口那支迁移再跑一遍（换个版本号，照部署脚本的方式）：对象已经在了，应当什么都不改 */
    @Test
    void gapMigrationChangesNothingWhenObjectsAlreadyExist() {
        Path migration = ENV.mainResources().resolve("db/migration/" + GAP_MIGRATION);
        assertTrue(Files.isRegularFile(migration), () -> "找不到补缺口的迁移：" + migration);
        Map<String, String> before = objectsOfGapTables();
        String fakeVersion = "9999.99.99.1";

        String output = EmptyDbReplayer.rerunAlone(ENV, migration, fakeVersion);

        assertEquals(before, objectsOfGapTables(), "重跑之后这些对象应原样不动");
        Integer applied = ENV.admin().queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE version = ? AND success = 1", Integer.class, fakeVersion);
        assertEquals(1, applied, () -> "重跑应成功并记下历史。迁移工具的输出：\n" + output);
        // 这一行历史只是这次重跑留下的，删掉，库里只留真正的重放记录
        ENV.admin().update("DELETE FROM flyway_schema_history WHERE version = ?", fakeVersion);
    }

    /** 操作日志只增：应用账号、管理账号去改它、删它，都被库拒绝 */
    @Test
    void operationLogRejectsUpdateAndDelete() {
        ENV.admin().update("INSERT INTO sys_log (user_id, username, module, action, detail) "
                + "VALUES (NULL, 'it-probe', 'IT夹具', '探针', '触发器用例')");
        Long id = ENV.admin().queryForObject("SELECT MAX(id) FROM sys_log WHERE detail = '触发器用例'", Long.class);

        assertRejectedByTrigger("UPDATE sys_log SET detail = '改过' WHERE id = ?", id);
        assertRejectedByTrigger("DELETE FROM sys_log WHERE id = ?", id);

        assertEquals("触发器用例", appJdbc.queryForObject("SELECT detail FROM sys_log WHERE id = ?", String.class, id),
                "被拒绝的修改没有生效");
    }

    private void assertRejectedByTrigger(String statement, Long id) {
        DataAccessException asApp = assertThrows(DataAccessException.class, () -> appJdbc.update(statement, id),
                "应用账号不应能执行：" + statement);
        DataAccessException asRoot = assertThrows(DataAccessException.class, () -> ENV.admin().update(statement, id),
                "管理账号同样不应能执行（触发器对任何账号生效）：" + statement);
        for (DataAccessException rejected : List.of(asApp, asRoot)) {
            Throwable cause = rejected;
            while (!(cause instanceof java.sql.SQLException) && cause.getCause() != null) {
                cause = cause.getCause();
            }
            assertTrue(cause instanceof java.sql.SQLException, () -> "底层应是数据库返回的错误，实际: " + rejected);
            java.sql.SQLException sql = (java.sql.SQLException) cause;
            assertEquals("45000", sql.getSQLState(), statement + " 应被触发器拒绝，实际: " + sql.getMessage());
            assertTrue(sql.getMessage().contains("sys_log 审计日志不可"), () -> "拒绝的话应是触发器里那句，实际: " + sql.getMessage());
        }
    }

    /** 库里现有的全部索引（表.索引名 → 列的顺序 是否唯一）与操作日志表上的触发器 */
    private Map<String, String> objectsOfGapTables() {
        Map<String, String> found = new HashMap<>();
        for (Map<String, Object> row : ENV.admin().queryForList(
                "SELECT TABLE_NAME, INDEX_NAME, GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) AS cols, "
                        + "MAX(NON_UNIQUE) AS non_unique FROM information_schema.STATISTICS "
                        + "WHERE TABLE_SCHEMA = DATABASE() GROUP BY TABLE_NAME, INDEX_NAME")) {
            String unique = "0".equals(String.valueOf(row.get("non_unique"))) ? " 唯一" : " 普通";
            found.put(row.get("TABLE_NAME") + "." + row.get("INDEX_NAME"), row.get("cols") + unique);
        }
        for (Map<String, Object> row : ENV.admin().queryForList(
                "SELECT TRIGGER_NAME, ACTION_TIMING, EVENT_MANIPULATION FROM information_schema.TRIGGERS "
                        + "WHERE TRIGGER_SCHEMA = DATABASE() AND EVENT_OBJECT_TABLE = 'sys_log'")) {
            found.put("触发器 " + row.get("TRIGGER_NAME"), row.get("ACTION_TIMING") + " " + row.get("EVENT_MANIPULATION"));
        }
        return found;
    }

    private Set<String> loadColumns(String tableName) {
        return Set.copyOf(appJdbc.queryForList(
                "SELECT LOWER(COLUMN_NAME) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ?",
                String.class, tableName));
    }

    private static void checkColumn(TableInfo table, String column, Set<String> columns, List<String> missing) {
        if (!columns.contains(column.toLowerCase(Locale.ROOT))) {
            missing.add(table.getEntityType().getSimpleName() + "." + column + "  →  表 " + table.getTableName());
        }
    }
}
