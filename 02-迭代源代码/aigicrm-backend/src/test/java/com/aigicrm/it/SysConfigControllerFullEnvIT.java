package com.aigicrm.it;

import com.aigicrm.module.customer.service.CustomerService;
import com.aigicrm.module.system.controller.SysConfigController;
import com.aigicrm.module.system.entity.SysConfig;
import com.aigicrm.module.system.service.SysConfigService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 完整环境的钉】系统配置控制器在真应用上端到端打一遍（2026-12-11）。
 * 底座和几类断言的说明见 {@link AbstractControllerFullEnvIT}。
 *
 * <p>四个接口：读列表、整表保存、公开配置、登录页 logo。钉的是登记；列表 = 服务给的；
 * 保存：库里没有的键新建一行、已有的键改值（没带说明就不动说明）、操作日志多一行；
 * 门槛取值不对 → 400、库里不写；改 logo 要管理员、管理员也只能指到 public 下的文件；下线的两个权限开关不是管理员改不了；
 * 匿名读得到公开配置（只带公开名单里的键）和 logo（没配是占位图、指到 public 下的文件就发那个文件、库里存的是外链就跳过去）；
 * 没有权限码 → 403；配了守卫规则 → 整表保存被拦（靠方法上的 {@code @ActionGuard}，ACTION-GUARD-COVERAGE-DELTA-20261212）；没登录 → 401；
 * 系统名称里存着生肖占位符（FABUSHI-DELTA-20261212 C8）→ 读出来是「运筹」加一个生肖加「年」。</p>
 *
 * <p>夹具：只动本类自己经接口建的一个配置键（收尾时删）；logo 和系统名称这两行用完按原样写回（库里原来没有这一行就删掉）。</p>
 */
class SysConfigControllerFullEnvIT extends AbstractControllerFullEnvIT {

    private static final String COLLECTION = "/api/system/configs";
    private static final String VIEW = "system:config:view";
    private static final String EDIT = "system:config:edit";
    private static final String HIDDEN = "configValue";
    private static final String LOGO_KEY = "system.logo";
    private static final String NAME_KEY = "system.name";
    /** 【FABUSHI-DELTA-20261212 C8】十二生肖按年份的顺序，2020 年是鼠年。期望值在这里自己算，不拿被测的那个类当期望 */
    private static final String ZODIAC = "鼠牛虎兔龙蛇马羊猴鸡狗猪";
    private static final String MINOR_KEY = CustomerService.CORE_MINOR_WAN_KEY;
    private static final String MAJOR_KEY = CustomerService.CORE_MAJOR_WAN_KEY;
    /** 已下线的两个权限开关之一：写入口只剩「仅管理员」的守卫 */
    private static final String RETIRED_SWITCH = "perm.superior.see.subordinate";
    /** 公开配置接口允许带的键 */
    private static final List<String> PUBLIC_KEYS = List.of("system.name", LOGO_KEY, "system.subtitle",
            "customer.protection.days", "customer.warning.days", "customer.adjust.days",
            "invoice.overdue.days", "onboarding.completed");
    private static final String PLACEHOLDER = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"1\" height=\"1\"/>";
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};
    private static final String TABLE = "sys_config";
    /** 动作守卫认的实体名：控制器类名去掉 Controller、首字母小写 */
    private static final String GUARD_ENTITY = "sysConfig";

    private long editor;
    private long viewer;
    private long outsider;
    private long admin;
    private long denied;
    private long ruleBound;
    /** 本类自己的两个配置键：一个反复改，一个只在「新建」那条用例里建（保证那条用例跑的时候库里没有它）。
     *  都不属于公开名单，也不是规则键（改了不会记版本） */
    private String ownKey;
    private String freshKey;
    private Long logoIdBefore;
    private String logoValueBefore;
    private String logoDescriptionBefore;
    /** 系统名称那一行的原样：生肖占位符那条用例要改它，用完按原样写回（【FABUSHI-DELTA-20261212 C8】） */
    private Long nameIdBefore;
    private String nameValueBefore;
    private String nameDescriptionBefore;

    @BeforeAll
    void seed() {
        editor = userWith("配置-编辑", VIEW, EDIT);
        viewer = userWith("配置-查看", VIEW);
        outsider = userWith("配置-无权限");
        admin = adminIn(company, "配置-管理员", VIEW, EDIT);
        ruleBound = userWith("配置-隐藏取值", VIEW);
        bindRule(ruleBound, "配置-隐藏取值", "field_visible", "customer", "{\"hidden\":[\"" + HIDDEN + "\"]}");
        denied = userWith("配置-守卫", VIEW, EDIT);
        denyActions(denied, "配置-守卫", GUARD_ENTITY, "edit");
        ownKey = "it-" + fx.tag() + "-setting";
        freshKey = "it-" + fx.tag() + "-fresh";
        rememberLogo();
        rememberName();
    }

    /** logo 那一行按原样写回：库里有就改回去，没有就删掉。系统名称那一行同样（兜底：用例自己也会写回） */
    @AfterAll
    void restoreLogo() {
        if (logoIdBefore == null) {
            appJdbc.update("DELETE FROM " + TABLE + " WHERE config_key = ?", LOGO_KEY);
        } else {
            appJdbc.update("UPDATE " + TABLE + " SET config_value = ?, description = ? WHERE id = ?",
                    logoValueBefore, logoDescriptionBefore, logoIdBefore);
        }
        if (nameIdBefore == null) {
            appJdbc.update("DELETE FROM " + TABLE + " WHERE config_key = ?", NAME_KEY);
        } else {
            appJdbc.update("UPDATE " + TABLE + " SET config_value = ?, description = ? WHERE id = ?",
                    nameValueBefore, nameDescriptionBefore, nameIdBefore);
        }
    }

    // ==================== 登记 ====================

    @Test
    void registeredEndpoints_areExactlyTheRecordedOnes() {
        assertEndpoints(SysConfigController.class,
                "GET /api/system/configs=list",
                "GET /api/system/configs/logo=logo",
                "GET /api/system/configs/public=publicConfig",
                "PUT /api/system/configs=batchUpdate");
    }

    // ==================== 读 ====================

    @Test
    void theListSentOut_equalsWhatTheServiceGivesTheSameUser() throws Exception {
        Reply reply = call(viewer, get(COLLECTION));

        assertDataEqualsService(viewer, reply, this::list, "有权限码的人调配置列表");
    }

    @Test
    void aUserWithAHiddenFieldRule_getsTheListWithoutThatField() throws Exception {
        assertFilteredLikeService(ruleBound, call(ruleBound, get(COLLECTION)), HIDDEN, this::list, "配了隐藏「" + HIDDEN + "」的人调配置列表");
    }

    // ==================== 写：整表保存 ====================

    @Test
    void savingAKeyThatIsNotThereYet_createsTheRow_andIsLogged() throws Exception {
        long before = count("SELECT COUNT(*) FROM " + TABLE);
        long logs = logCount(editor);

        save(editor, config(freshKey, "1", "IT夹具-" + fx.tag() + "-说明"));

        assertEquals(before + 1, count("SELECT COUNT(*) FROM " + TABLE), "库里没有的键应新建一行");
        assertEquals("1", valueOfKey(freshKey), "新建的那一行的值");
        assertEquals("IT夹具-" + fx.tag() + "-说明", descriptionOfKey(freshKey), "新建的那一行带的说明");
        assertEquals(logs + 1, logCount(editor), "保存进操作日志");
        assertLatestLog(editor, "系统", "编辑", "", "保存配置");
    }

    @Test
    void savingAnExistingKey_updatesTheValue_andTheDescriptionOnlyWhenOneIsSent() throws Exception {
        save(editor, config(ownKey, "1", "原来的说明"));
        save(editor, config(ownKey, "2", null));

        assertEquals("2", valueOfKey(ownKey), "已有的键应改掉值");
        assertEquals("原来的说明", descriptionOfKey(ownKey), "没带说明就不动原来的说明");

        save(editor, config(ownKey, "3", "改过的说明"));

        assertEquals("3", valueOfKey(ownKey));
        assertEquals("改过的说明", descriptionOfKey(ownKey), "带了说明就改掉");
    }

    @Test
    void savingAThresholdThatIsNotANumber_isRefused_andNothingIsWritten() throws Exception {
        long before = count("SELECT COUNT(*) FROM " + TABLE);

        assertBusinessError(call(editor, json(put(COLLECTION), List.of(config(MINOR_KEY, "很多", null)))),
                400, 400, null, "核心客户争核心门槛需为正数字(万元)", "争核心门槛不是数字");
        assertBusinessError(call(editor, json(put(COLLECTION), List.of(config(MAJOR_KEY, "很多", null)))),
                400, 400, null, "核心客户真核心门槛需为正数字(万元)", "真核心门槛不是数字");

        assertEquals(before, count("SELECT COUNT(*) FROM " + TABLE), "被拒了，库里不应多出行");
    }

    @Test
    void savingThresholdsOutOfRange_orWithTheMinorAboveTheMajor_isRefused() throws Exception {
        String minorBefore = valueOfKey(MINOR_KEY);
        String majorBefore = valueOfKey(MAJOR_KEY);
        String range = "核心客户争核心门槛需为大于 0 且不超过 1000000 的数字(万元)";

        assertBusinessError(call(editor, json(put(COLLECTION), List.of(config(MINOR_KEY, "0", null)))),
                400, 400, null, range, "争核心门槛是 0");
        assertBusinessError(call(editor, json(put(COLLECTION), List.of(config(MINOR_KEY, "1000001", null)))),
                400, 400, null, range, "争核心门槛超过上限");
        // 两个门槛都在请求里：按请求里的这一对比较，不看库里存着的
        assertBusinessError(call(editor, json(put(COLLECTION),
                List.of(config(MINOR_KEY, "999999", null), config(MAJOR_KEY, "1", null)))),
                400, 400, null, "核心客户门槛不合法：争核心门槛(万)不能大于真核心门槛(万)", "争核心门槛比真核心门槛大");

        assertEquals(minorBefore, valueOfKey(MINOR_KEY), "被拒了，库里的门槛不应变");
        assertEquals(majorBefore, valueOfKey(MAJOR_KEY), "被拒了，库里的门槛不应变");
    }

    // ==================== 写：logo 和下线的开关 ====================

    @Test
    void changingTheLogo_needsAnAdmin() throws Exception {
        String current = valueOfKey(LOGO_KEY);
        String next = "/api/file/download/public/it-" + fx.tag() + ".png";

        save(editor, config(LOGO_KEY, current, null));
        assertBusinessError(call(editor, json(put(COLLECTION), List.of(config(LOGO_KEY, next, null)))),
                403, 403, null, "仅系统管理员可修改系统 Logo", "不是管理员改 logo");
        assertEquals(current, valueOfKey(LOGO_KEY), "被拒了，logo 不应变");

        save(admin, config(LOGO_KEY, next, null));

        assertEquals(next, valueOfKey(LOGO_KEY), "管理员改 logo 应成功");
    }

    @Test
    void anAdminMayOnlyPointTheLogoAtAPublicFile() throws Exception {
        String before = valueOfKey(LOGO_KEY);

        for (String outside : List.of("https://logo.example/x.png", "/api/file/download/private/x.png",
                "/api/file/download/public/../x.png")) {
            assertBusinessError(call(admin, json(put(COLLECTION), List.of(config(LOGO_KEY, outside, null)))),
                    400, 400, null, "Logo 仅支持 /api/file/download/public/ 开头的公共文件地址", "管理员把 logo 指到别处: " + outside);
        }

        assertEquals(before, valueOfKey(LOGO_KEY), "三次都被拒了，logo 不应变");
    }

    @Test
    void theRetiredPermissionSwitches_areClosedToOrdinaryEditors() throws Exception {
        long before = count("SELECT COUNT(*) FROM " + TABLE + " WHERE config_key = ?", RETIRED_SWITCH);

        assertBusinessError(call(editor, json(put(COLLECTION), List.of(config(RETIRED_SWITCH, "1", null)))),
                400, 400, null, "该开关仅系统管理员可修改", "不是管理员改下线的权限开关");

        assertEquals(before, count("SELECT COUNT(*) FROM " + TABLE + " WHERE config_key = ?", RETIRED_SWITCH), "被拒了，库里不应多出行");
        assertLatestLog(editor, "系统", "编辑", "失败 BusinessException: 该开关仅系统管理员可修改", "被拒的那次也进了操作日志");
    }

    // ==================== 匿名可读的两个 ====================

    @Test
    void thePublicConfig_canBeReadWithoutLogin_andHoldsOnlyPublicKeys() throws Exception {
        save(editor, config(ownKey, "9", null));
        String storedName = valueOfKey("system.name");

        JsonNode data = assertOk(callWithoutLogin(get(COLLECTION + "/public")), "匿名读公开配置").path("data");

        List<String> keys = new ArrayList<>();
        data.propertyNames().forEach(keys::add);
        assertTrue(PUBLIC_KEYS.containsAll(keys), () -> "公开配置里出现了不在公开名单里的键: " + keys);
        assertFalse(data.has(ownKey), "自己建的那个键不在公开名单里，不应出现");
        assertEquals(withTodaysZodiac(storedName == null ? "AIGICRM" : storedName), data.path("system.name").asString(),
                "库里有值以库为准，没有就是内置的那一个");
    }

    /** 【FABUSHI-DELTA-20261212 C8 · R7c】库里存「运筹{生肖}年」，匿名读出来是「运筹」加一个生肖加「年」。
     *  不断言具体哪个生肖（用例不依赖今天）；算法本身在 ZodiacNameResolverTest 里用固定日期钉 */
    @Test
    void thePublicConfig_resolvesTheZodiacPlaceholderInTheStoredName() throws Exception {
        forceName("运筹{生肖}年");
        try {
            String name = assertOk(callWithoutLogin(get(COLLECTION + "/public")), "匿名读公开配置")
                    .path("data").path("system.name").asString();

            assertTrue(name.matches("运筹[" + ZODIAC + "]年"),
                    () -> "存的是「运筹{生肖}年」，读出来应是「运筹」加一个生肖加「年」，实际: " + name);
        } finally {
            restoreName();
        }
    }

    @Test
    void theLogo_whenNothingIsConfigured_isTheTransparentPlaceholder() throws Exception {
        save(admin, config(LOGO_KEY, "  ", null));

        MvcResult result = performAnonymously(get(COLLECTION + "/logo"));

        assertEquals(200, result.getResponse().getStatus());
        assertEquals("image/svg+xml", result.getResponse().getContentType());
        assertEquals(PLACEHOLDER, result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }

    @Test
    void theLogo_whenItPointsAtAFileUnderPublic_isThatFile() throws Exception {
        Path file = ENV.uploadDir().resolve("public").resolve("it-" + fx.tag() + ".png");
        Files.createDirectories(file.getParent());
        try {
            Files.write(file, PNG);
            save(admin, config(LOGO_KEY, "/api/file/download/public/" + file.getFileName(), null));

            MvcResult result = performAnonymously(get(COLLECTION + "/logo"));

            assertEquals(200, result.getResponse().getStatus());
            assertEquals("image/png", result.getResponse().getContentType());
            assertEquals("no-cache", result.getResponse().getHeader(org.springframework.http.HttpHeaders.CACHE_CONTROL));
            assertTrue(java.util.Arrays.equals(PNG, result.getResponse().getContentAsByteArray()), "发出来的应是那个文件的内容");
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    void theLogo_whenTheStoredAddressIsOutsideThisSystem_redirectsThere() throws Exception {
        String elsewhere = "https://logo.example/" + fx.tag() + ".png";
        forceLogo(elsewhere);

        MvcResult result = performAnonymously(get(COLLECTION + "/logo"));

        assertEquals(302, result.getResponse().getStatus());
        assertEquals(elsewhere, result.getResponse().getHeader(org.springframework.http.HttpHeaders.LOCATION));
    }

    // ==================== 拒绝 ====================

    @Test
    void aViewer_withoutTheEditCode_cannotSave() throws Exception {
        assertDeniedByPermission(call(viewer, json(put(COLLECTION), List.of(config(ownKey, "x", null)))), "只能看的人保存配置");
    }

    @Test
    void aUserWithoutThePermissionCode_isDeniedOnBothProtectedEndpoints() throws Exception {
        assertDeniedByPermission(call(outsider, get(COLLECTION)), "没有权限码的人调配置列表");
        assertDeniedByPermission(call(outsider, json(put(COLLECTION), List.of(config(ownKey, "x", null)))), "没有权限码的人保存配置");
    }

    @Test
    void aUserWithADenyRule_isStoppedByTheActionGuard_onTheWholeTableSave() throws Exception {
        long before = count("SELECT COUNT(*) FROM " + TABLE);

        // 【ACTION-GUARD-COVERAGE-DELTA-20261212】整表保存的方法名（batchUpdate…）不在守卫认的前缀里，之前配了规则也管不着；
        // 现在方法上标了 @ActionGuard("edit")
        assertDeniedByGuard(call(denied, json(put(COLLECTION), List.of(config("it-" + fx.tag() + "-guard", "1", null)))),
                "edit", "配了禁止编辑的人整表保存");

        assertEquals(before, count("SELECT COUNT(*) FROM " + TABLE), "被守卫拦下的那次保存没有执行（库里不应多出行）");
        assertOk(call(denied, get(COLLECTION)), "配了守卫规则的人调配置列表（读接口不受守卫影响）");
    }

    @Test
    void withoutALogin_theListIsClosed() throws Exception {
        Reply reply = callWithoutLogin(get(COLLECTION));

        assertEquals(401, reply.status(), () -> "没登录调配置列表应被拒，响应正文: " + reply.body());
        assertEquals(401, reply.json().path("code").asInt(), "业务码");
    }

    // ==================== 夹具与取数 ====================

    /** 整表保存（断言成功）。本类自己的键（带本次运行的标记）登记收尾时删 */
    private void save(long userId, SysConfig... configs) throws Exception {
        assertOk(call(userId, json(put(COLLECTION), List.of(configs))), "保存配置");
        for (SysConfig config : configs) {
            if (config.getConfigKey().startsWith("it-" + fx.tag())) {
                fx.cleanupLater(TABLE, idOfKey(config.getConfigKey()));
            }
        }
    }

    private static SysConfig config(String key, String value, String description) {
        SysConfig config = new SysConfig();
        config.setConfigKey(key);
        config.setConfigValue(value);
        config.setDescription(description);
        return config;
    }

    private void rememberLogo() {
        List<Map<String, Object>> rows = appJdbc.queryForList(
                "SELECT id, config_value, description FROM " + TABLE + " WHERE config_key = ?", LOGO_KEY);
        if (rows.isEmpty()) {
            return;
        }
        logoIdBefore = ((Number) rows.get(0).get("id")).longValue();
        logoValueBefore = (String) rows.get(0).get("config_value");
        logoDescriptionBefore = (String) rows.get(0).get("description");
    }

    /** 直接改库里 logo 的值（模拟库里存着旧的外链——现在的保存接口已经不允许存成外链） */
    private void forceLogo(String value) {
        int changed = appJdbc.update("UPDATE " + TABLE + " SET config_value = ? WHERE config_key = ?", value, LOGO_KEY);
        if (changed == 0) {
            appJdbc.update("INSERT INTO " + TABLE + " (config_key, config_value) VALUES (?, ?)", LOGO_KEY, value);
        }
    }

    // ==================== 系统名称（生肖占位符） ====================

    /** 系统名称那一行的原样（同 rememberLogo） */
    private void rememberName() {
        List<Map<String, Object>> rows = appJdbc.queryForList(
                "SELECT id, config_value, description FROM " + TABLE + " WHERE config_key = ?", NAME_KEY);
        if (rows.isEmpty()) {
            return;
        }
        nameIdBefore = ((Number) rows.get(0).get("id")).longValue();
        nameValueBefore = (String) rows.get(0).get("config_value");
        nameDescriptionBefore = (String) rows.get(0).get("description");
    }

    /** 把系统名称改成这个值（同 forceLogo） */
    private void forceName(String value) {
        int changed = appJdbc.update("UPDATE " + TABLE + " SET config_value = ? WHERE config_key = ?", value, NAME_KEY);
        if (changed == 0) {
            appJdbc.update("INSERT INTO " + TABLE + " (config_key, config_value) VALUES (?, ?)", NAME_KEY, value);
        }
    }

    /** 系统名称那一行按原样写回：库里有就改回去，没有就删掉 */
    private void restoreName() {
        if (nameIdBefore == null) {
            appJdbc.update("DELETE FROM " + TABLE + " WHERE config_key = ?", NAME_KEY);
        } else {
            appJdbc.update("UPDATE " + TABLE + " SET config_value = ?, description = ? WHERE id = ?",
                    nameValueBefore, nameDescriptionBefore, nameIdBefore);
        }
    }

    /** 把文本里的占位符换成今天的生肖（公历年份减 4 对 12 取余，按上海时区算哪一天） */
    private static String withTodaysZodiac(String text) {
        if (text == null || !text.contains("{生肖}")) {
            return text;
        }
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        return text.replace("{生肖}", String.valueOf(ZODIAC.charAt(Math.floorMod(today.getYear() - 4, ZODIAC.length()))));
    }

    private long idOfKey(String key) {
        return appJdbc.queryForObject("SELECT id FROM " + TABLE + " WHERE config_key = ?", Long.class, key);
    }

    private String valueOfKey(String key) {
        return firstColumn("SELECT config_value FROM " + TABLE + " WHERE config_key = ?", key);
    }

    private String descriptionOfKey(String key) {
        return firstColumn("SELECT description FROM " + TABLE + " WHERE config_key = ?", key);
    }

    private String firstColumn(String sql, Object... args) {
        List<String> rows = appJdbc.query(sql, (row, index) -> row.getString(1), args);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private List<SysConfig> list() {
        return applicationContext.getBean(SysConfigService.class).list();
    }
}
