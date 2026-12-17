package com.aigicrm.it;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.jdbc.support.GeneratedKeyHolder;

import java.sql.PreparedStatement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 【FILE-TYPE-DEFAULT-DUAL-WRITE-FIX-DELTA-20261218 · BUG-20261218-001】「文件权限」页保存时旧表往新表的同步，在真库上验 INV-14。
 *
 * <p>生产 r18 上（2026-12-18 02:43–02:46）管理员在「系统设置 → 文件权限」保存 11 次都回「数据访问异常」：同一个角色、空间、数据范围下，
 * 「文件动作」行和「文件夹动作」行里的改名（都归并成动作项 {@code edit}）、删除在新表 {@code biz_file_grant} 里是同一个位置，
 * 唯一键只容一行；同步按「旧行编号 + 动作」认行，后保存的那一行去插入就撞键。</p>
 *
 * <p>这里必须是真库：撞不撞得到由 {@code uk_file_grant_scope} 和 {@code uk_file_grant_legacy} 说了算，用替身写的单测、
 * 没有唯一键的 H2 表都碰不到。请求照页面的发法：管理员真登录、带令牌调接口，每勾一下是两个请求并行。</p>
 *
 * <p>口径：同一组旧配置（同主体 + 同空间 / 夹 + 同数据范围）在新表里每个动作项至多一行，有哪几个 = 动作的并集。</p>
 *
 * <p>夹具：角色、人员、文件夹由基类的夹具建、用完删；{@code biz_folder_type_default} 和 {@code biz_file_grant} 里用例写的行
 * 夹具不认识，由本类收尾时按夹具的角色编码、账号名前缀清掉。</p>
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FileTypeDefaultDualWriteIT extends AbstractControllerFullEnvIT {

    private static final String TYPE_DEFAULTS = "/api/file/folders/type-defaults";
    private static final String PUBLIC = "public";
    private static final String FILE = "FILE";
    private static final String FOLDER = "FOLDER";
    private static final DateTimeFormatter API_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 「管理者」预设的两行：文件动作 7 项、文件夹动作 3 项（两组都带改名、删除） */
    private static final List<String> MANAGER_FILE =
            List.of("view", "upload", "download", "rename", "replace", "share", "delete");
    private static final List<String> MANAGER_FOLDER = List.of("create", "rename", "delete");
    private static final Set<String> MANAGER_UNION =
            Set.of("view", "download", "upload", "edit", "share", "delete", "create");

    /** 一个具体的档位码（文件域词表里的「本人」，词表里没有就取第一个）：改范围的用例把两行从不限改到它 */
    private static final String SOME_TIER = com.aigicrm.common.scope.ModuleScopeModels.FILE_RELATIVE_LEVELS.contains("self")
            ? "self" : com.aigicrm.common.scope.ModuleScopeModels.FILE_RELATIVE_LEVELS.get(0);

    private long admin;

    @BeforeAll
    void seedAdmin() throws Exception {
        admin = adminIn(company, "文件权限-管理员", "file:acl:manage", "file:folder:manage");
        // 也把令牌备好：并行的用例在两个线程里同时用它
        assertOk(call(admin, get(TYPE_DEFAULTS)), "管理员读授权列表");
    }

    @AfterAll
    void cleanGrantRows() {
        // 这两张表夹具不认：先按夹具的角色编码、账号名前缀清掉用例写的行，基类收尾时再删角色、人员、夹
        String rolePrefix = "it-" + fx.tag() + "-%";
        String userPrefix = "it-" + fx.tag() + "-%";
        appJdbc.update("DELETE FROM biz_file_grant WHERE (subject_type = ? AND subject_id IN "
                + "(SELECT id FROM sys_role WHERE role_code LIKE ?)) OR (subject_type = ? AND subject_id IN "
                + "(SELECT id FROM sys_user WHERE username LIKE ?))", "ROLE", rolePrefix, "USER", userPrefix);
        appJdbc.update("DELETE FROM biz_folder_type_default WHERE (subject_type = ? AND subject_id IN "
                + "(SELECT id FROM sys_role WHERE role_code LIKE ?)) OR (subject_type = ? AND subject_id IN "
                + "(SELECT id FROM sys_user WHERE username LIKE ?))", "ROLE", rolePrefix, "USER", userPrefix);
    }

    // ==================== 用例 ====================

    /** 1. 生产的场景：两组动作都带改名、删除，先存哪一组都要能存；新表每个动作项一行 */
    @Test
    void bothActionGroupsWithRenameAndDeleteCanBeSavedInEitherOrder() throws Exception {
        long fileFirst = fx.role("先文件后文件夹", "self").id();
        assertOk(saveRole(fileFirst, FILE, MANAGER_FILE, null, null), "先存文件动作");
        assertOk(saveRole(fileFirst, FOLDER, MANAGER_FOLDER, null, null), "再存文件夹动作（和文件动作共用改名、删除）");
        assertEquals(MANAGER_UNION, actions(spaceRows(fileFirst)), "先文件后文件夹：动作项 = 并集");

        long folderFirst = fx.role("先文件夹后文件", "self").id();
        assertOk(saveRole(folderFirst, FOLDER, MANAGER_FOLDER, null, null), "先存文件夹动作");
        assertOk(saveRole(folderFirst, FILE, MANAGER_FILE, null, null), "再存文件动作");
        assertEquals(MANAGER_UNION, actions(spaceRows(folderFirst)), "先文件夹后文件：动作项 = 并集");

        List<Map<String, Object>> both = listRowsOf(folderFirst);
        assertEquals(2, both.size(), "授权列表里这个角色有文件、文件夹两行");
    }

    /** 2. 页面每勾一下就是两个请求并行：两个都要成功，结果 = 并集（重复 8 轮） */
    @Test
    void theTwoParallelRequestsOfOneClickBothSucceed() throws Exception {
        List<String> failures = new ArrayList<>();
        for (int round = 1; round <= 8; round++) {
            long roleId = fx.role("并行-" + round, "self").id();
            int which = round;
            for (Reply reply : saveBothAtOnce(roleId)) {
                if (reply.status() != 200 || reply.json().path("code").asInt() != 200) {
                    failures.add("第 " + which + " 轮有一个请求没成功：HTTP " + reply.status() + " " + reply.body());
                }
            }
            Set<String> got = actions(spaceRows(roleId));
            if (!MANAGER_UNION.equals(got)) {
                failures.add("第 " + which + " 轮的动作项不是并集：" + got);
            }
        }
        assertTrue(failures.isEmpty(), () -> String.join("\n", failures));
    }

    /** 3. 迁移存量的样子（生产上的角色 1）：共用的「改名」挂在文件夹行名下。原样再保存文件动作不能报错，行的编号、挂靠都不变 */
    @Test
    void resavingARowWhoseSharedActionIsFiledUnderTheOtherRowSucceeds() throws Exception {
        long roleId = fx.role("迁移存量", "self").id();
        long folderRow = insertOldRow(roleId, FOLDER, "create,rename");
        long fileRow = insertOldRow(roleId, FILE, "view,upload,download,rename,replace,share,delete");
        // 迁移 V2026.11.18.2 的结果：每个动作项一行，挂在提供它的旧行里编号最小的那一行下
        insertLegacyGrant(roleId, "create", "ftd:" + folderRow + ":create");
        insertLegacyGrant(roleId, "edit", "ftd:" + folderRow + ":edit");
        for (String action : List.of("view", "download", "upload", "share", "delete")) {
            insertLegacyGrant(roleId, action, "ftd:" + fileRow + ":" + action);
        }
        Map<String, String> before = snapshot(spaceRows(roleId));

        assertOk(saveRole(roleId, FILE, MANAGER_FILE, null, null), "原样再保存文件动作");

        assertEquals(before, snapshot(spaceRows(roleId)), "行的编号、挂靠都不变，不多出重复行");
    }

    /** 4. 一边取消「改名」、另一行还有：那一行留着；两边都取消才删 */
    @Test
    void anActionKeptByTheOtherRowSurvivesWhenOneSideDropsIt() throws Exception {
        long roleId = fx.role("单边取消", "self").id();
        assertOk(saveRole(roleId, FILE, List.of("view", "rename", "replace", "share"), null, null), "存文件动作");
        assertOk(saveRole(roleId, FOLDER, List.of("create", "rename", "delete"), null, null), "存文件夹动作");
        assertEquals(Set.of("view", "edit", "share", "delete", "create"), actions(spaceRows(roleId)), "两组动作的并集");

        assertOk(saveRole(roleId, FILE, List.of("view", "share"), null, null), "文件动作取消改名、替换");
        assertEquals(Set.of("view", "edit", "share", "delete", "create"), actions(spaceRows(roleId)),
                "文件夹动作还要改名：edit 留着");

        assertOk(saveRole(roleId, FOLDER, List.of("create", "delete"), null, null), "文件夹动作也取消改名");
        assertEquals(Set.of("view", "share", "delete", "create"), actions(spaceRows(roleId)), "两边都不要了：edit 删掉");
    }

    /** 5. 删掉其中一行：另一行还要的动作留着，并且改挂到剩下的那一行；之后那边也取消才删 */
    @Test
    void removingOneRowKeepsTheActionsTheOtherRowStillNeeds() throws Exception {
        long roleId = fx.role("删一行", "self").id();
        assertOk(saveRole(roleId, FILE, List.of("view", "rename", "replace", "share", "delete"), null, null), "存文件动作");
        assertOk(saveRole(roleId, FOLDER, List.of("create", "rename"), null, null), "存文件夹动作");
        long fileRow = oldRowId(roleId, FILE);
        long folderRow = oldRowId(roleId, FOLDER);
        assertEquals("ftd:" + fileRow + ":edit", rowOf(spaceRows(roleId), "edit").get("legacy_ref"),
                "两行都在：先存的文件行名下的「改名」不因为后存文件夹行而被改挂");

        assertOk(call(admin, delete(TYPE_DEFAULTS + "/" + fileRow)), "删掉文件动作那一行");

        List<Map<String, Object>> rows = spaceRows(roleId);
        assertEquals(Set.of("edit", "create"), actions(rows), "文件夹动作还要的改名、新建留着");
        assertEquals("ftd:" + folderRow + ":edit", rowOf(rows, "edit").get("legacy_ref"), "留下来的那一行改挂到剩下的旧行名下");

        assertOk(saveRole(roleId, FOLDER, List.of("create"), null, null), "文件夹动作取消改名");
        assertEquals(Set.of("create"), actions(spaceRows(roleId)), "两边都不要了，这时才删掉 edit");
    }

    /** 6. 改数据范围：两行一起改，这一组的动作项都挪到新范围，旧范围下一行不留 */
    @Test
    void changingTheScopeMovesEveryActionItemOfBothRows() throws Exception {
        long roleId = fx.role("改范围", "self").id();
        assertOk(saveRole(roleId, FILE, List.of("view", "rename"), null, null), "存文件动作（不限）");
        assertOk(saveRole(roleId, FOLDER, List.of("create", "rename", "delete"), null, null), "存文件夹动作（不限）");

        assertOk(saveRole(roleId, FILE, List.of("view", "rename"), SOME_TIER, null), "文件动作改范围");
        assertOk(saveRole(roleId, FOLDER, List.of("create", "rename", "delete"), SOME_TIER, null), "文件夹动作改范围");

        List<Map<String, Object>> rows = spaceRows(roleId);
        assertEquals(Set.of("view", "edit", "delete", "create"), actions(rows), "动作项齐全");
        for (Map<String, Object> row : rows) {
            assertEquals("RELATIVE", row.get("scope_mode"), "都挪到新范围上");
            assertEquals(SOME_TIER, row.get("scope_level"), "档位是新选的那一档");
        }
    }

    /** 7. 共用动作项的到期：有一边是永久就是永久；只有一边提供的动作跟那一边走，续期也跟着走 */
    @Test
    void aSharedActionItemIsPermanentWhileAnyRowHoldsItPermanently() throws Exception {
        LocalDateTime inThreeDays = LocalDateTime.now().plusDays(3).withNano(0);

        long shared = fx.role("共用动作的到期", "self").id();
        assertOk(saveRole(shared, FILE, List.of("view", "rename"), null, null), "文件动作：永久");
        assertOk(saveRole(shared, FOLDER, List.of("create", "rename"), null, inThreeDays), "文件夹动作：3 天后到期");
        assertEquals(Set.of("view", "edit", "create"), actions(spaceRows(shared)));
        assertNull(rowOf(spaceRows(shared), "edit").get("expire_at"), "改名：有一边是永久，这一行就是永久");
        assertEquals(inThreeDays, timeOf(rowOf(spaceRows(shared), "create")), "新建只有文件夹行给：跟它 3 天后到期");

        long alone = fx.role("一边有的动作的到期", "self").id();
        assertOk(saveRole(alone, FILE, List.of("view"), null, null), "文件动作：只有查看");
        assertOk(saveRole(alone, FOLDER, List.of("create", "rename"), null, inThreeDays), "文件夹动作：3 天后到期");
        assertEquals(inThreeDays, timeOf(rowOf(spaceRows(alone), "edit")), "改名只有文件夹行给：3 天后到期");

        LocalDateTime inThirtyDays = LocalDateTime.now().plusDays(30).withNano(0);
        assertOk(call(admin, json(put(TYPE_DEFAULTS + "/" + oldRowId(alone, FOLDER) + "/renew"),
                Map.of("expiresAt", API_TIME.format(inThirtyDays)))), "文件夹那一行续期 30 天");
        assertEquals(inThirtyDays, timeOf(rowOf(spaceRows(alone), "edit")), "续期跟到它名下的动作项上");

        // 顺序反过来：先存的是带期限的文件夹动作（编号小），后存的文件动作是永久——共用的改名照样是永久
        long reversed = fx.role("到期反过来", "self").id();
        assertOk(saveRole(reversed, FOLDER, List.of("create", "rename"), null, inThreeDays), "文件夹动作：3 天后到期");
        assertOk(saveRole(reversed, FILE, List.of("view", "rename"), null, null), "文件动作：永久");
        assertNull(timeOf(rowOf(spaceRows(reversed), "edit")), "后存的那一行是永久的：改名就是永久的");
        assertEquals(inThreeDays, timeOf(rowOf(spaceRows(reversed), "create")), "新建只有文件夹行给：3 天后到期");
    }

    /** 8. 「添加授权」向导的用法：定向到某个文件夹、按人员授权，两行都带改名也要能存 */
    @Test
    void aFolderTargetedGrantForOneUserBehavesTheSame() throws Exception {
        long folderId = createPublicFolder();
        long userId = fx.user("被授权的人", company, null, null);
        assertOk(call(admin, json(post(TYPE_DEFAULTS),
                body("USER", userId, folderId, FILE, List.of("view", "rename", "replace", "share", "delete"), null, null))),
                "存文件动作");
        assertOk(call(admin, json(post(TYPE_DEFAULTS),
                body("USER", userId, folderId, FOLDER, MANAGER_FOLDER, null, null))), "存文件夹动作");

        List<Map<String, Object>> rows = appJdbc.queryForList("SELECT action, object_id, inherit, space_type "
                + "FROM biz_file_grant WHERE subject_type = ? AND subject_id = ? AND object_type = 'FOLDER' ORDER BY action",
                "USER", userId);
        assertEquals(Set.of("view", "edit", "share", "delete", "create"), actions(rows), "动作项 = 并集");
        for (Map<String, Object> row : rows) {
            assertEquals(folderId, ((Number) row.get("object_id")).longValue(), "定向到这个夹");
            assertEquals(1, ((Number) row.get("inherit")).intValue(), "定向到夹的行 inherit=1");
            assertNull(row.get("space_type"), "定向到夹的行不带空间类型");
        }
    }

    /** 9. 只配一组动作（以前就支持的用法）照旧：存、改、删 */
    @Test
    void aSingleActionGroupStillBehavesAsBefore() throws Exception {
        long roleId = fx.role("只有文件动作", "self").id();
        assertOk(saveRole(roleId, FILE, List.of("view", "download"), null, null), "存文件动作");
        assertEquals(Set.of("view", "download"), actions(spaceRows(roleId)));

        assertOk(saveRole(roleId, FILE, List.of("view"), null, null), "去掉下载");
        assertEquals(Set.of("view"), actions(spaceRows(roleId)));

        assertOk(call(admin, delete(TYPE_DEFAULTS + "/" + oldRowId(roleId, FILE))), "删掉这一行");
        assertEquals(Set.of(), actions(spaceRows(roleId)), "新表跟着清空");
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_folder_type_default WHERE subject_type = ? AND subject_id = ?",
                "ROLE", roleId), "旧表也没有了");
    }

    /** 10. 新表里有一行迁移来的，它挂的那条旧配置早就不在了（旧配置删掉时新表还不跟着清的年代留下的）。
     *  给同一个位置新存一条配置：不报错，接着用这一行，并改挂到新的旧配置下 */
    @Test
    void aMigratedRowWhoseOldConfigIsGoneIsAdoptedByTheNextSave() throws Exception {
        long roleId = fx.role("孤儿迁移行", "self").id();
        long deadRow = 900_000L;    // 一条不存在的旧配置编号（下面先核实库里确实没有）
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_folder_type_default WHERE id = ?", deadRow), "这个编号不能是现存的旧配置");
        insertLegacyGrant(roleId, "edit", "ftd:" + deadRow + ":edit");
        long migratedId = ((Number) rowOf(spaceRows(roleId), "edit").get("id")).longValue();

        assertOk(saveRole(roleId, FOLDER, List.of("create", "rename"), null, null), "存文件夹动作（同一个位置的改名）");

        List<Map<String, Object>> rows = spaceRows(roleId);
        assertEquals(Set.of("edit", "create"), actions(rows), "动作项没有多出来");
        assertEquals(migratedId, ((Number) rowOf(rows, "edit").get("id")).longValue(), "接着用迁移来的那一行");
        assertEquals("ftd:" + oldRowId(roleId, FOLDER) + ":edit", rowOf(rows, "edit").get("legacy_ref"), "改挂到新的旧配置下");
        assertEquals("legacy", rowOf(rows, "edit").get("source"), "来源不动");
    }

    /** 11. 新引擎里手工配的行占着同一个位置：旧页面存同样的动作不报错，那一行原样不动；原样再存也不报错 */
    @Test
    void aManualRowOnTheSameKeyIsLeftAlone() throws Exception {
        long roleId = fx.role("手工行占位", "self").id();
        appJdbc.update("INSERT INTO biz_file_grant (tenant_id, subject_type, subject_id, object_type, object_id, space_type, "
                        + "action, effect, inherit, scope_org_id, scope_level, scope_mode, created_by, legacy_ref, source) "
                        + "VALUES (1, 'ROLE', ?, 'SPACE', NULL, ?, 'edit', 'ALLOW', 0, NULL, NULL, 'ANY', ?, NULL, 'manual')",
                roleId, PUBLIC, admin);
        long manualId = ((Number) rowOf(spaceRows(roleId), "edit").get("id")).longValue();

        assertOk(saveRole(roleId, FILE, List.of("view", "rename"), null, null), "存文件动作（带改名）");
        assertOk(saveRole(roleId, FILE, List.of("view", "rename"), null, null), "原样再存");

        List<Map<String, Object>> rows = spaceRows(roleId);
        assertEquals(Set.of("view", "edit"), actions(rows), "动作项没有多出来");
        Map<String, Object> edit = rowOf(rows, "edit");
        assertEquals(manualId, ((Number) edit.get("id")).longValue(), "还是手工配的那一行");
        assertEquals("manual", edit.get("source"));
        assertNull(edit.get("legacy_ref"), "手工行不被改挂");
        assertEquals("dual_write", rowOf(rows, "view").get("source"), "名下没有的照常插");
    }

    // ==================== 调接口 ====================

    /** 照页面的请求存一行：角色、公共空间、不定向到夹；scopeLevel 为空 = 不限 */
    private Reply saveRole(long roleId, String objectType, List<String> perms, String scopeLevel,
                           LocalDateTime expiresAt) throws Exception {
        return call(admin, json(post(TYPE_DEFAULTS), body("ROLE", roleId, null, objectType, perms, scopeLevel, expiresAt)));
    }

    private Map<String, Object> body(String subjectType, long subjectId, Long folderId, String objectType,
                                     List<String> perms, String scopeLevel, LocalDateTime expiresAt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("folderType", PUBLIC);
        body.put("objectType", objectType);
        if (folderId != null) {
            body.put("folderId", folderId);
        }
        body.put("subjectType", subjectType);
        body.put("subjectId", subjectId);
        body.put("perms", perms);
        body.put("scopeLevel", scopeLevel);
        if (expiresAt != null) {
            body.put("expiresAt", API_TIME.format(expiresAt));
        }
        return body;
    }

    /** 两个请求同时发（页面每勾一下就是文件行、文件夹行两个请求并行） */
    private List<Reply> saveBothAtOnce(long roleId) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch go = new CountDownLatch(1);
            Future<Reply> file = pool.submit(() -> {
                go.await();
                return saveRole(roleId, FILE, MANAGER_FILE, null, null);
            });
            Future<Reply> folder = pool.submit(() -> {
                go.await();
                return saveRole(roleId, FOLDER, MANAGER_FOLDER, null, null);
            });
            go.countDown();
            return List.of(file.get(60, TimeUnit.SECONDS), folder.get(60, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
    }

    /** 经接口建一个公共夹，登记收尾时删；返回它的编号 */
    private long createPublicFolder() throws Exception {
        String name = "IT夹具-" + fx.tag() + "-授权用的夹";
        assertOk(call(admin, json(post("/api/file/folders"),
                Map.of("folderName", name, "folderType", PUBLIC, "parentId", 0L))), "建一个公共夹");
        long id = appJdbc.queryForObject("SELECT id FROM biz_file_folder WHERE folder_name = ?", Long.class, name);
        fx.cleanupLater("biz_file_folder", id);
        return id;
    }

    // ==================== 看库 ====================

    /** 某个角色在整个公共空间上的新表行（不定向到夹的那些） */
    private List<Map<String, Object>> spaceRows(long roleId) {
        return appJdbc.queryForList("SELECT id, action, scope_mode, scope_level, inherit, expire_at, legacy_ref, source "
                + "FROM biz_file_grant WHERE subject_type = ? AND subject_id = ? AND object_type = 'SPACE' ORDER BY action",
                "ROLE", roleId);
    }

    /** 授权列表接口里某个角色的行（文件、文件夹各一行） */
    private List<Map<String, Object>> listRowsOf(long roleId) throws Exception {
        List<Map<String, Object>> out = new ArrayList<>();
        List<Map<String, Object>> listed = com.jayway.jsonpath.JsonPath.read(
                call(admin, get(TYPE_DEFAULTS)).body(), "$.data[*]");
        for (Map<String, Object> row : listed) {
            if (((Number) row.get("subjectId")).longValue() == roleId) {
                out.add(row);
            }
        }
        return out;
    }

    private long oldRowId(long roleId, String objectType) {
        return appJdbc.queryForObject("SELECT id FROM biz_folder_type_default WHERE subject_type = ? AND subject_id = ? "
                + "AND folder_type = ? AND folder_id IS NULL AND object_type = ?", Long.class,
                "ROLE", roleId, PUBLIC, objectType);
    }

    private static Set<String> actions(List<Map<String, Object>> rows) {
        return rows.stream().map(row -> (String) row.get("action"))
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private static Map<String, Object> rowOf(List<Map<String, Object>> rows, String action) {
        return rows.stream().filter(row -> action.equals(row.get("action"))).findFirst()
                .orElseThrow(() -> new AssertionError("新表里没有 " + action + " 这一行"));
    }

    /** 到期时间：MySQL 驱动给的是 LocalDateTime，别的驱动可能给 Timestamp */
    private static LocalDateTime timeOf(Map<String, Object> row) {
        Object raw = row.get("expire_at");
        if (raw instanceof java.sql.Timestamp timestamp) return timestamp.toLocalDateTime();
        return (LocalDateTime) raw;
    }

    /** 动作项 → 「编号:挂靠:范围模式」，用来比「修前修后一行都没变」 */
    private static Map<String, String> snapshot(List<Map<String, Object>> rows) {
        Map<String, String> out = new TreeMap<>();
        for (Map<String, Object> row : rows) {
            out.put((String) row.get("action"),
                    row.get("id") + ":" + row.get("legacy_ref") + ":" + row.get("scope_mode"));
        }
        return out;
    }

    // ==================== 直接放库：造迁移存量的样子 ====================

    /** 旧表放一行（照迁移前的老数据），返回编号 */
    private long insertOldRow(long roleId, String objectType, String perms) {
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        appJdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("INSERT INTO biz_folder_type_default (folder_type, object_type, "
                    + "folder_id, scope_level, subject_type, subject_id, perms, created_by) "
                    + "VALUES (?, ?, NULL, NULL, ?, ?, ?, ?)", new String[]{"id"});
            ps.setString(1, PUBLIC);
            ps.setString(2, objectType);
            ps.setString(3, "ROLE");
            ps.setLong(4, roleId);
            ps.setString(5, perms);
            ps.setLong(6, admin);
            return ps;
        }, key);
        return key.getKey().longValue();
    }

    /** 新表放一行迁移来的（source=legacy）：整个公共空间、不限范围 */
    private void insertLegacyGrant(long roleId, String action, String legacyRef) {
        appJdbc.update("INSERT INTO biz_file_grant (tenant_id, subject_type, subject_id, object_type, object_id, "
                + "space_type, action, effect, inherit, scope_org_id, scope_level, scope_mode, created_by, legacy_ref, source) "
                + "VALUES (?, ?, ?, ?, NULL, ?, ?, ?, ?, NULL, NULL, ?, ?, ?, ?)",
                1L, "ROLE", roleId, "SPACE", PUBLIC, action, "ALLOW", 0, "ANY", admin, legacyRef, "legacy");
    }
}
