package com.aigicrm.it;

import com.aigicrm.module.sea.controller.SeaController;
import com.aigicrm.module.sea.entity.BizSeaConfig;
import com.aigicrm.module.sea.service.SeaClaimRecordService;
import com.aigicrm.module.sea.service.SeaConfigService;
import com.aigicrm.module.sea.service.SeaService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批 · 完整环境的钉】公海控制器在真应用上端到端打一遍（2026-12-12）。
 * 底座和几类断言的说明见 {@link AbstractControllerFullEnvIT}。
 *
 * <p>十二个接口：公海列表、统计、删除池里的客户、导入、导出、池配置的列表 / 可见的池 / 组织树 / 新建 / 编辑 / 删除、捞取记录。
 * 这一批要换入参出参的是列表（记录是实体）和池配置（两个列表的出参、新建 / 编辑的请求体）。钉的是：登记；
 * 列表 = 服务给的（带全部参数；池对这个人不可见时是空页）；统计；池配置的两个列表（谁看得到哪些池）、组织树；
 * 新建：库里那一行、默认启用、操作日志「创建」详情是池名；名称只有空格 / 完全没给也能建成（既有缺陷，钉的是现状）；
 * 编辑：给的列落库、名称留空 → 400、操作日志「编辑」；
 * 删除：空池删得掉、池里还有客户 → 400；删除池里的客户：池记录没了、客户进了回收站；
 * 导出回表格；导入空文件 / 扩展名不对 → 400；捞取记录 = 服务给的；字段规则把列表里的「客户名称」去掉；
 * 没有权限码 → 十二个接口都 403；平台管理员配了守卫规则 → 池配置的三个写接口和删除池里的客户被拦。</p>
 *
 * <p>没有钉的：导入走通的那条路（要一份真能导的客户表，导入自己另有一组用例看着）；导出只钉了状态码、内容类型和有内容。</p>
 *
 * <p>夹具：两个公海池是经接口建的（可见范围按人给），池里的记录和客户是直接放进库里的。</p>
 */
class SeaControllerFullEnvIT extends AbstractControllerFullEnvIT {

    private static final String BASE = "/api/sea";
    private static final String VIEW = "sea:view";
    private static final String EXPORT = "sea:export";
    private static final String IMPORT = "sea:import";
    private static final String CONFIG_VIEW = "sea:config:view";
    private static final String CONFIG_EDIT = "sea:config:edit";
    /** 动作守卫认的实体名：控制器类名去掉 Controller、首字母小写 */
    private static final String GUARD_ENTITY = "sea";
    /** 被隐藏的字段 */
    private static final String HIDDEN = "customerName";
    /** 操作日志切面给 /api/sea 定的模块 */
    private static final String MODULE = "客户";
    private static final String REASON = "protection_expired";
    private static final LocalDateTime ENTERED = LocalDateTime.of(2026, 1, 2, 9, 0);

    private long admin;
    private long manager;
    private long viewer;
    private long stranger;
    private long outsider;
    private long denied;
    private long ruleBound;
    private long owner;
    private long pool;
    private long otherPool;
    private long first;
    private long second;
    private long claimed;
    private long otherRow;
    private int rows;

    @BeforeAll
    void seed() throws Exception {
        admin = adminIn(company, "公海-管理员", VIEW, EXPORT, IMPORT, CONFIG_VIEW, CONFIG_EDIT);
        manager = userWith("公海-配置管理员", CONFIG_VIEW, CONFIG_EDIT);
        viewer = userWith("公海-查看", VIEW);
        stranger = userWith("公海-看不到池的人", VIEW);
        outsider = userWith("公海-无权限");
        denied = adminIn(company, "公海-守卫", VIEW, EXPORT, IMPORT, CONFIG_VIEW, CONFIG_EDIT);
        denyActions(denied, "公海-守卫", GUARD_ENTITY, "create", "edit", "delete");
        ruleBound = userWith("公海-隐藏字段", VIEW);
        bindRule(ruleBound, "公海-隐藏字段", "field_visible", "customer", "{\"hidden\":[\"" + HIDDEN + "\"]}");
        owner = userWith("公海-原负责人");

        // 池的可见范围、四个操作权限都是按「人」给的，没被列进去的管理员一样看不到、动不了——所以把要动它的管理员也列进去
        pool = createPool(admin, "甲", viewer + "," + ruleBound + "," + admin);
        otherPool = createPool(admin, "乙", String.valueOf(stranger));
        first = inPool("甲一", pool, "available");
        second = inPool("甲二", pool, "available");
        claimed = inPool("甲三", pool, "claimed");
        otherRow = inPool("乙一", otherPool, "available");
    }

    // ==================== 登记 ====================

    @Test
    void registeredEndpoints_areExactlyTheRecordedOnes() {
        assertEndpoints(SeaController.class,
                "DELETE /api/sea/configs/{id}=deleteConfig",
                "DELETE /api/sea/pool/{id}=deletePool",
                "GET /api/sea/claim-records=claimRecords",
                "GET /api/sea/configs=listConfigs",
                "GET /api/sea/configs/visible=listVisibleConfigs",
                "GET /api/sea/export=export",
                "GET /api/sea/list=page",
                "GET /api/sea/org-tree=orgTree",
                "GET /api/sea/statistics=statistics",
                "POST /api/sea/configs=createConfig",
                "POST /api/sea/import=importToSea",
                "PUT /api/sea/configs/{id}=updateConfig");
    }

    // ==================== 读：列表、统计、捞取记录 ====================

    @Test
    void theListSentOut_equalsWhatTheServiceGivesTheSameUser_andHoldsTheFixtureRows() throws Exception {
        Reply reply = call(viewer, get(BASE + "/list").param("keyword", fx.tag()));

        assertDataEqualsService(viewer, reply, () -> service().page(1, 15, null, null, fx.tag(), null, null, null), "有权限码的人读公海列表");
        List<Long> shown = ids(assertOk(reply, "公海列表").path("data").path("records"));
        assertTrue(shown.containsAll(List.of(first, second)), "这个池里待捞取的两条都在");
        assertFalse(shown.contains(claimed), "已捞取的那条不在");
        assertFalse(shown.contains(otherRow), "别的池的那条不在");
    }

    @Test
    void theList_withEveryParameterGiven_equalsWhatTheServiceGives() throws Exception {
        String depts = String.valueOf(company);
        String poolId = String.valueOf(pool);

        assertDataEqualsService(viewer, call(viewer, get(BASE + "/list").param("current", "1").param("size", "5").param("enterReason", REASON)
                .param("keyword", fx.tag()).param("poolId", poolId).param("deptId", depts).param("status", "available")),
                () -> service().page(1, 5, null, REASON, fx.tag(), pool, company, "available"), "带全部参数读公海列表");
    }

    @Test
    void theList_askingForAClaimedRow_isSentExactlyAsTheServiceGivesIt() throws Exception {
        assertDataEqualsService(viewer, call(viewer, get(BASE + "/list").param("keyword", fx.tag()).param("status", "claimed")),
                () -> service().page(1, 15, null, null, fx.tag(), null, null, "claimed"), "只要已捞取的");
    }

    @Test
    void theList_forSomeoneNoPoolIsVisibleTo_isAnEmptyPage() throws Exception {
        Reply reply = call(stranger, get(BASE + "/list").param("keyword", fx.tag()).param("poolId", String.valueOf(pool)));

        assertDataEqualsService(stranger, reply, () -> service().page(1, 15, null, null, fx.tag(), pool, null, null), "指定一个自己看不到的池");
        assertEquals(0, assertOk(reply, "指定一个自己看不到的池").path("data").path("records").size(), "应是空的");
    }

    @Test
    void theStatisticsSentOut_equalsWhatTheServiceGivesTheSameUser() throws Exception {
        assertDataEqualsService(viewer, call(viewer, get(BASE + "/statistics")), () -> service().statistics(), "读公海统计");
    }

    @Test
    void theClaimRecordsSentOut_equalsWhatTheServiceGivesTheSameUser() throws Exception {
        assertDataEqualsService(viewer, call(viewer, get(BASE + "/claim-records").param("keyword", fx.tag())),
                () -> applicationContext.getBean(SeaClaimRecordService.class).claimRecords(1, 15, null, null, null, fx.tag()), "读捞取记录");
    }

    @Test
    void aUserWithAHiddenFieldRule_getsTheListWithoutThatField() throws Exception {
        assertFilteredLikeService(ruleBound, call(ruleBound, get(BASE + "/list").param("keyword", fx.tag())), HIDDEN,
                () -> asUser(ruleBound, () -> service().page(1, 15, null, null, fx.tag(), null, null, null)), "配了隐藏「客户名称」的人读公海列表");
    }

    // ==================== 读：池配置 ====================

    @Test
    void listConfigs_sendsEveryPool_toTheOneWhoMayConfigure() throws Exception {
        Reply reply = call(manager, get(BASE + "/configs"));

        assertDataEqualsService(manager, reply, () -> configService().list(), "配置管理员读池配置");
        assertTrue(ids(assertOk(reply, "池配置").path("data")).containsAll(List.of(pool, otherPool)), "两个池都在");
    }

    @Test
    void listVisibleConfigs_sendsOnlyThePoolsVisibleToTheCaller() throws Exception {
        assertDataEqualsService(viewer, call(viewer, get(BASE + "/configs/visible")), () -> configService().listVisible(), "读自己可见的池");
        assertEquals(List.of(pool), ids(call(viewer, get(BASE + "/configs/visible")).json().path("data")), "只看得到按人授给自己的那一个");
        assertEquals(List.of(otherPool), ids(call(stranger, get(BASE + "/configs/visible")).json().path("data")), "另一个池只对授给的那个人可见");
    }

    @Test
    void orgTree_isSentExactlyAsTheServiceGivesIt() throws Exception {
        assertDataEqualsService(manager, call(manager, get(BASE + "/org-tree")), () -> configService().buildOrgTree(), "读组织树");
    }

    // ==================== 写：池配置 ====================

    @Test
    void createConfig_landsTheRow_enabledByDefault_andIsLogged() throws Exception {
        BizSeaConfig body = new BizSeaConfig();
        body.setPoolName("IT夹具-" + fx.tag() + "-池-丙");
        long logs = logCount(manager);

        assertOk(call(manager, json(post(BASE + "/configs"), body)), "新建公海池");

        long id = rememberPool(body.getPoolName());
        assertRowMatches(BizSeaConfig.class, id, body, "新建公海池");
        assertEquals(1L, count("SELECT status FROM biz_sea_config WHERE id = ?", id), "新建公海池：没给状态时默认启用");
        assertEquals(logs + 1, logCount(manager), "新建公海池进操作日志");
        assertLatestLog(manager, MODULE, "创建", body.getPoolName(), "新建公海池");
    }

    @Test
    void createConfig_withABlankOrMissingName_createsThePoolAnyway_today() throws Exception {
        // 既有缺陷（2026-12-12 登记）：「公海池名称不能为空」是 2026-11-08 给编辑加的，新建没有加——
        // 名称只有空格、甚至完全没给，都能建成一个池（名称那一列允许为空）。
        // 要补的话另起变更单；补上之后这条要改成：两种都是 400「公海池名称不能为空」、库里不写。
        long newest = appJdbc.queryForObject("SELECT COALESCE(MAX(id), 0) FROM biz_sea_config", Long.class);

        assertOk(call(manager, json(post(BASE + "/configs"), Map.of("poolName", "  "))), "名称只有空格的新建");
        assertOk(call(manager, json(post(BASE + "/configs"), Map.of())), "没给名称的新建");

        for (Long id : appJdbc.queryForList("SELECT id FROM biz_sea_config WHERE id > ?", Long.class, newest)) {
            fx.cleanupLater("biz_sea_config", id);
        }
        assertEquals(2L, count("SELECT COUNT(*) FROM biz_sea_config WHERE id > ? AND (pool_name = '  ' OR pool_name IS NULL)", newest),
                "两个没有名字的池都建成了");
    }

    @Test
    void updateConfig_landsTheGivenFields_andIsLogged() throws Exception {
        long target = createPool(manager, "丁", null);
        BizSeaConfig body = new BizSeaConfig();
        body.setPoolName("IT夹具-" + fx.tag() + "-池-丁-改");
        body.setVisibleUserIds(String.valueOf(manager));
        body.setStatus(1);
        long logs = logCount(manager);

        assertOk(call(manager, json(put(BASE + "/configs/" + target), body)), "编辑公海池");

        assertRowMatches(BizSeaConfig.class, target, body, "编辑公海池");
        assertEquals(logs + 1, logCount(manager), "编辑公海池进操作日志");
        assertLatestLog(manager, MODULE, "编辑", body.getPoolName(), "编辑公海池");
    }

    @Test
    void updateConfig_withABlankName_isRefused_andTheRowIsUntouched() throws Exception {
        long target = createPool(manager, "戊", null);
        String before = appJdbc.queryForObject("SELECT pool_name FROM biz_sea_config WHERE id = ?", String.class, target);

        assertBusinessError(call(manager, json(put(BASE + "/configs/" + target), Map.of("poolName", "  "))), 400, 400, null,
                "公海池名称不能为空", "名称留空的编辑");

        assertEquals(before, appJdbc.queryForObject("SELECT pool_name FROM biz_sea_config WHERE id = ?", String.class, target), "名称没动");
    }

    @Test
    void deleteConfig_ofAnEmptyPool_takesItOut_andIsLogged() throws Exception {
        long target = createPool(manager, "己", null);
        long logs = logCount(manager);

        assertOk(call(manager, delete(BASE + "/configs/" + target)), "删除空池");

        assertEquals(0L, count("SELECT COUNT(*) FROM biz_sea_config WHERE id = ?", target), "删除空池：这一行没了");
        assertEquals(logs + 1, logCount(manager), "删除空池进操作日志");
        assertLatestLog(manager, MODULE, "删除", "ID:" + target, "删除空池");
    }

    @Test
    void deleteConfig_ofAPoolThatStillHasCustomers_isRefused() throws Exception {
        assertBusinessError(call(manager, delete(BASE + "/configs/" + pool)), 400, 400, null, "该公海池下仍有", "删除池里还有客户的池");

        assertEquals(1L, count("SELECT COUNT(*) FROM biz_sea_config WHERE id = ?", pool), "这个池还在");
    }

    // ==================== 写：池里的客户、导入、导出 ====================

    @Test
    void deletePool_takesTheRowOut_andTheCustomerGoesToTheRecycleBin() throws Exception {
        long victim = inPool("待删", pool, "available");
        long customer = customerOf(victim);
        long logs = logCount(admin);

        assertOk(call(admin, delete(BASE + "/pool/" + victim)), "删除池里的客户");

        for (Long binId : appJdbc.queryForList("SELECT id FROM biz_recycle_bin WHERE biz_id = ?", Long.class, customer)) {
            fx.cleanupLater("biz_recycle_bin", binId);
        }
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_sea_pool WHERE id = ?", victim), "删除池里的客户：池记录没了");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_customer WHERE id = ? AND deleted = 1", customer), "客户不再在用");
        // 既有行为：这里进两行——操作日志切面一行，客户删除留痕一行（删除是终态、必须可追溯）
        assertEquals(logs + 2, logCount(admin), "删除池里的客户进操作日志");
        assertLatestLog(admin, MODULE, "删除", "ID:" + victim, "删除池里的客户");
    }

    @Test
    void deletePool_ofAnAlreadyClaimedRow_isRefused() throws Exception {
        // 既有的统一文案：状态不符和不存在回同一句
        assertBusinessError(call(admin, delete(BASE + "/pool/" + claimed)), 400, 400, null, "资源不存在或无权访问", "删除已捞取的那条");
    }

    @Test
    void export_writesASpreadsheetForTheOneWhoMayExport() throws Exception {
        MvcResult result = perform(admin, get(BASE + "/export").param("keyword", fx.tag()));

        assertEquals(200, result.getResponse().getStatus(), "导出：状态码");
        assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", result.getResponse().getContentType(), "导出：内容类型");
        assertTrue(result.getResponse().getContentAsByteArray().length > 0, "导出：应有内容");
    }

    @Test
    void importToSea_withAnEmptyFile_orAWrongExtension_isRefused() throws Exception {
        assertBusinessError(call(admin, upload("海.xlsx", new byte[0])), 400, 400, null, "请选择要导入的文件", "空文件的导入");
        assertBusinessError(call(admin, upload("海.csv", new byte[]{1})), 400, 400, null, "仅支持 .xlsx 或 .xls 格式的文件", "扩展名不对的导入");
    }

    // ==================== 拒绝 ====================

    @Test
    void aUserWithoutThePermissionCode_isDeniedOnAllTwelveEndpoints() throws Exception {
        assertDeniedByPermission(call(outsider, get(BASE + "/list")), "没有权限码的人读公海列表");
        assertDeniedByPermission(call(outsider, get(BASE + "/statistics")), "没有权限码的人读公海统计");
        assertDeniedByPermission(call(outsider, get(BASE + "/claim-records")), "没有权限码的人读捞取记录");
        assertDeniedByPermission(call(outsider, get(BASE + "/configs")), "没有权限码的人读池配置");
        assertDeniedByPermission(call(outsider, get(BASE + "/configs/visible")), "没有权限码的人读可见的池");
        assertDeniedByPermission(call(outsider, get(BASE + "/org-tree")), "没有权限码的人读组织树");
        assertDeniedByPermission(call(outsider, get(BASE + "/export")), "没有权限码的人导出");
        assertDeniedByPermission(call(outsider, json(post(BASE + "/configs"), poolBody("庚", null))), "没有权限码的人新建公海池");
        assertDeniedByPermission(call(outsider, json(put(BASE + "/configs/" + pool), poolBody("庚", null))), "没有权限码的人编辑公海池");
        assertDeniedByPermission(call(outsider, delete(BASE + "/configs/" + pool)), "没有权限码的人删除公海池");
        assertDeniedByPermission(call(outsider, delete(BASE + "/pool/" + first)), "没有权限码的人删除池里的客户");
        assertDeniedByPermission(call(outsider, upload("海.xlsx", new byte[]{1})), "没有权限码的人导入");

        assertEquals(1L, count("SELECT COUNT(*) FROM biz_sea_pool WHERE id = ?", first), "没有权限码的人删不掉这一条");
    }

    @Test
    void aUserWithDenyRules_isStoppedByTheActionGuardOnTheFourWrites() throws Exception {
        // 这个人是平台管理员、也有权限码——拦住他的只有守卫规则
        long pools = count("SELECT COUNT(*) FROM biz_sea_config");

        assertDeniedByGuard(call(denied, json(post(BASE + "/configs"), poolBody("庚", null))), "create", "配了禁止新建的人新建公海池");
        assertDeniedByGuard(call(denied, json(put(BASE + "/configs/" + pool), poolBody("庚", null))), "edit", "配了禁止编辑的人编辑公海池");
        assertDeniedByGuard(call(denied, delete(BASE + "/configs/" + pool)), "delete", "配了禁止删除的人删除公海池");
        assertDeniedByGuard(call(denied, delete(BASE + "/pool/" + first)), "delete", "配了禁止删除的人删除池里的客户");

        assertEquals(pools, count("SELECT COUNT(*) FROM biz_sea_config"), "被守卫拦下的新建、删除都没有执行");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_sea_pool WHERE id = ?", first), "被守卫拦下的删除没有执行");
    }

    // ==================== 夹具与取数 ====================

    /** 一段公海池配置的请求体：名字带标记，可见范围按人给 */
    private BizSeaConfig poolBody(String mark, String visibleUserIds) {
        BizSeaConfig body = new BizSeaConfig();
        body.setPoolName("IT夹具-" + fx.tag() + "-池-" + mark);
        body.setVisibleUserIds(visibleUserIds);
        body.setStatus(1);
        body.setSortOrder(1);
        return body;
    }

    /** 经接口建一个公海池（断言成功），登记收尾时删。返回它的编号 */
    private long createPool(long userId, String mark, String visibleUserIds) throws Exception {
        BizSeaConfig body = poolBody(mark, visibleUserIds);
        assertOk(call(userId, json(post(BASE + "/configs"), body)), "建一个公海池");
        return rememberPool(body.getPoolName());
    }

    private long rememberPool(String poolName) {
        long id = appJdbc.queryForObject("SELECT id FROM biz_sea_config WHERE pool_name = ?", Long.class, poolName);
        fx.cleanupLater("biz_sea_config", id);
        return id;
    }

    /** 一个在公海里的客户和它在这个池里的那一条记录。进入时间逐条错开。返回记录的编号 */
    private long inPool(String mark, long poolId, String status) {
        long customer = fx.customer(mark, owner, company, company, null);
        fx.setCustomerStatus(customer, "sea");
        return fx.seaPool(customer, poolId, owner, REASON, ENTERED.plusSeconds(rows++), status);
    }

    private long customerOf(long poolRowId) {
        return appJdbc.queryForObject("SELECT customer_id FROM biz_sea_pool WHERE id = ?", Long.class, poolRowId);
    }

    private static org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder upload(String filename, byte[] bytes) {
        return multipart(BASE + "/import").file(new MockMultipartFile("file", filename, "application/octet-stream", bytes));
    }

    private SeaService service() {
        return applicationContext.getBean(SeaService.class);
    }

    private SeaConfigService configService() {
        return applicationContext.getBean(SeaConfigService.class);
    }
}
