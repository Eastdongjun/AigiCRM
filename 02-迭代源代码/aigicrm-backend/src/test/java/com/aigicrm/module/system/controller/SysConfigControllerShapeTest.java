package com.aigicrm.module.system.controller;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.ControllerHttpSupport;
import com.aigicrm.architecture.dto.ControllerJsonPins;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.module.customer.service.CustomerService;
import com.aigicrm.module.file.service.FileService;
import com.aigicrm.module.system.entity.SysConfig;
import com.aigicrm.module.system.service.SysConfigService;
import com.aigicrm.security.SecurityUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpHeaders;
import org.springframework.http.converter.ByteArrayHttpMessageConverter;
import org.springframework.http.converter.ResourceHttpMessageConverter;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 系统配置四个接口对外的行为（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210，清控制器之前先钉）：读列表、整表保存、公开配置、登录页 logo。
 * 搬之前，请求体直接读成实体列表交给服务；整表保存时「谁能改 logo、logo 只能指向哪、核心客户双门槛的取值、门槛变了才重算」
 * 这几段校验写在控制器里；公开配置和 logo 直接读服务给的实体。搬之后，请求体读成 Request、经门面转成实体，校验逐字搬进门面。
 * 这个文件在两种情况下都原样跑、一个字不改。完整环境里的那一层另见 {@code SysConfigControllerFullEnvIT}。
 */
class SysConfigControllerShapeTest {

    private static final String BASE = "/api/system/configs";
    private static final String LOGO_KEY = "system.logo";
    private static final String MINOR_KEY = CustomerService.CORE_MINOR_WAN_KEY;
    private static final String MAJOR_KEY = CustomerService.CORE_MAJOR_WAN_KEY;
    private static final String PUBLIC_PREFIX = "/api/file/download/public/";
    private static final String LOGO_URL = PUBLIC_PREFIX + "logo.png";
    private static final String PLACEHOLDER = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"1\" height=\"1\"/>";
    private static final String LOGO_ADMIN_ONLY = "仅系统管理员可修改系统 Logo";
    private static final String LOGO_PUBLIC_ONLY = "Logo 仅支持 /api/file/download/public/ 开头的公共文件地址";
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};

    @TempDir
    Path uploadDir;

    private final SysConfigService configService = mock(SysConfigService.class);
    private final CustomerService customerService = mock(CustomerService.class);
    private final SysConfigController controller = ControllerHttpSupport.build(SysConfigController.class, Map.of(
            SysConfigService.class, configService,
            FileService.class, mock(FileService.class),
            CustomerService.class, customerService));
    /** logo 接口发的是文件：最小环境里要另挂发资源、发字节的两个消息转换器 */
    private final MockMvc mockMvc = ControllerHttpSupport.mockMvc(controller,
            new ResourceHttpMessageConverter(), new ByteArrayHttpMessageConverter());

    @BeforeEach
    void pointAtTheUploadDirectory() {
        ReflectionTestUtils.setField(controller, "uploadDir", uploadDir.toString());
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    // ==================== 读列表 ====================

    @Test
    void list_isSentExactlyAsTheServiceGivesIt() {
        List<SysConfig> configs = List.of(SampleValues.fill(SysConfig.class), SampleValues.fill(SysConfig.class));
        when(configService.list()).thenReturn(configs);

        ControllerJsonPins.assertDataIs(configs, mockMvc, get(BASE), "列表应是服务给的那两个对象");

        when(configService.list()).thenReturn(null);
        ControllerJsonPins.assertDataIs(null, mockMvc, get(BASE), "服务给 null 时应原样发 null");
    }

    // ==================== 整表保存：把什么交给服务 ====================

    @Test
    void batchUpdate_handsTheServiceTheListReadStraightFromTheBody() {
        String body = AppJson.text(List.of(SampleValues.fill(SysConfig.class), SampleValues.fill(SysConfig.class)));

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(BASE), body);

        ControllerJsonPins.assertEmptySuccess(result, "保存成功、不带数据");
        List<SysConfig> sent = ControllerJsonPins.receivedList(captor -> verify(configService).batchUpdate(captor.capture()));
        ControllerJsonPins.assertSameJson(ControllerJsonPins.readList(body, SysConfig.class), sent,
                "服务应该收到和「把这段请求体直接读成实体列表」一模一样的对象");
        verify(customerService, never()).recalculateAllCoreStatuses();
    }

    @Test
    void batchUpdate_noBody_isRejectedBeforeReachingTheService() {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, put(BASE));

        assertEquals(400, result.getResponse().getStatus());
        verify(configService, never()).batchUpdate(anyList());
    }

    // ==================== 整表保存：logo ====================

    @Test
    void batchUpdate_changingTheLogo_withoutBeingAdmin_isRefused() {
        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(BASE), config(LOGO_KEY, LOGO_URL));

        ControllerJsonPins.assertRefused(result, 403, LOGO_ADMIN_ONLY);
        verify(configService, never()).batchUpdate(anyList());
    }

    @Test
    void batchUpdate_sendingTheLogoBackUnchanged_isNotAChange() {
        when(configService.getValue(LOGO_KEY)).thenReturn(LOGO_URL);

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(BASE), config(LOGO_KEY, LOGO_URL));

        ControllerJsonPins.assertEmptySuccess(result, "没改 logo，不是管理员也能保存别的");
        verify(configService).batchUpdate(anyList());
    }

    @Test
    void batchUpdate_asAdmin_acceptsTheLogoUnderPublic_andAClearingBlank() {
        signInAsAdmin();

        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, put(BASE), config(LOGO_KEY, LOGO_URL)),
                "管理员把 logo 指到 public 下的文件");
        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, put(BASE), config(LOGO_KEY, "  ")),
                "留空就是清除 logo");
    }

    @Test
    void batchUpdate_asAdmin_rejectsALogoThatIsNotAPublicFileAddress() {
        signInAsAdmin();
        List<String> outside = List.of("https://elsewhere.example/logo.png", "/api/file/download/private/logo.png",
                PUBLIC_PREFIX + "../private/logo.png");

        for (String logo : outside) {
            MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(BASE), config(LOGO_KEY, logo));

            ControllerJsonPins.assertRejected(result, LOGO_PUBLIC_ONLY);
        }
        verify(configService, never()).batchUpdate(anyList());
    }

    // ==================== 整表保存：核心客户双门槛 ====================

    @Test
    void batchUpdate_withAThresholdThatIsNotANumber_isRejected() {
        ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, put(BASE), config(MINOR_KEY, "很多")),
                "核心客户争核心门槛需为正数字(万元)");
        ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, put(BASE), config(MAJOR_KEY, "很多")),
                "核心客户真核心门槛需为正数字(万元)");
        verify(configService, never()).batchUpdate(anyList());
    }

    @Test
    void batchUpdate_withAThresholdOutOfRange_isRejected() {
        for (String value : List.of("0", "-1", "1000001")) {
            ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, put(BASE), config(MINOR_KEY, value)),
                    "核心客户争核心门槛需为大于 0 且不超过 1000000 的数字(万元)");
        }
        verify(configService, never()).batchUpdate(anyList());
    }

    @Test
    void batchUpdate_withTheMinorThresholdAboveTheMajor_isRejected() {
        when(configService.getValue(MAJOR_KEY)).thenReturn("50");

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(BASE), config(MINOR_KEY, "60"));

        ControllerJsonPins.assertRejected(result, "核心客户门槛不合法：争核心门槛(万)不能大于真核心门槛(万)");
        verify(configService, never()).batchUpdate(anyList());
    }

    @Test
    void batchUpdate_withBothThresholdsInTheBody_checksThePairAsSent() {
        when(configService.getValue(MINOR_KEY)).thenReturn("10");
        when(configService.getValue(MAJOR_KEY)).thenReturn("50");

        String body = AppJson.text(List.of(row(MINOR_KEY, "20"), row(MAJOR_KEY, "15")));

        ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, put(BASE), body),
                "核心客户门槛不合法：争核心门槛(万)不能大于真核心门槛(万)");
        verify(configService, never()).batchUpdate(anyList());
    }

    @Test
    void batchUpdate_withAThresholdThatIsValid_savesIt() {
        when(configService.getValue(MINOR_KEY)).thenReturn("10");
        when(configService.getValue(MAJOR_KEY)).thenReturn("50");

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(BASE), config(MAJOR_KEY, "80"));

        ControllerJsonPins.assertEmptySuccess(result, "门槛取值合法");
        verify(configService).batchUpdate(anyList());
    }

    // ==================== 整表保存：门槛真的变了才重算 ====================

    @Test
    void batchUpdate_recalculatesCoreStatuses_onlyWhenAThresholdReallyChanges() {
        when(configService.getValue(MINOR_KEY)).thenReturn("10");
        when(configService.getValue(MAJOR_KEY)).thenReturn("50");

        ControllerJsonPins.sendJson(mockMvc, put(BASE), AppJson.text(List.of(row(MINOR_KEY, "10.0"), row(MAJOR_KEY, "50"))));
        verify(customerService, never()).recalculateAllCoreStatuses();

        ControllerJsonPins.sendJson(mockMvc, put(BASE), config("some.other.key", "x"));
        verify(customerService, never()).recalculateAllCoreStatuses();

        ControllerJsonPins.sendJson(mockMvc, put(BASE), config(MINOR_KEY, "20"));
        verify(customerService, times(1)).recalculateAllCoreStatuses();

        ControllerJsonPins.sendJson(mockMvc, put(BASE), config(MAJOR_KEY, "60"));
        verify(customerService, times(2)).recalculateAllCoreStatuses();
    }

    @Test
    void batchUpdate_withOneThresholdMissingInTheBody_pairsItWithTheStoredOne() {
        when(configService.getValue(MINOR_KEY)).thenReturn("40");
        when(configService.getValue(MAJOR_KEY)).thenReturn("50");

        // 只回传了真核心门槛 30：和库里的争核心门槛 40 一比就大了
        ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, put(BASE), config(MAJOR_KEY, "30")),
                "核心客户门槛不合法：争核心门槛(万)不能大于真核心门槛(万)");
        verify(configService, never()).batchUpdate(anyList());
    }

    @Test
    void batchUpdate_whenAStoredThresholdIsMissing_countsAsAChange() {
        when(configService.getValue(MAJOR_KEY)).thenReturn("50");

        ControllerJsonPins.sendJson(mockMvc, put(BASE), config(MINOR_KEY, "20"));

        verify(customerService).recalculateAllCoreStatuses();
    }

    @Test
    void batchUpdate_somethingGoesWrongWhileRecalculating_theSaveIsAlreadyDone() {
        // 既有行为：重算在保存之后，不包在事务里；这里只钉「控制器不吞它的异常」
        when(configService.getValue(MAJOR_KEY)).thenReturn("50");
        org.mockito.Mockito.doThrow(new IllegalStateException("重算失败")).when(customerService).recalculateAllCoreStatuses();

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(BASE), config(MINOR_KEY, "20"));

        assertEquals(500, result.getResponse().getStatus());
        verify(configService).batchUpdate(anyList());
    }

    // ==================== 公开配置 ====================

    @Test
    void publicConfig_holdsThePublicKeysOverTheTwoBuiltInOnes() {
        when(configService.list()).thenReturn(List.of(
                row(LOGO_KEY, LOGO_URL), row("customer.protection.days", "30"), row("some.private.key", "秘密")));

        ControllerJsonPins.assertDataIs(Map.of("system.name", "AIGICRM", "system.subtitle", "市场资源管理系统",
                LOGO_KEY, LOGO_URL, "customer.protection.days", "30"),
                ControllerHttpSupport.perform(mockMvc, get(BASE + "/public")), "公开配置只带公开的那几项");
    }

    @Test
    void publicConfig_storedValuesOverrideTheBuiltInOnes_aNullValueToo() {
        when(configService.list()).thenReturn(List.of(row("system.name", "别的名字"), row(LOGO_KEY, null)));
        Map<String, String> expected = new HashMap<>();
        expected.putAll(Map.of("system.name", "别的名字", "system.subtitle", "市场资源管理系统"));
        expected.put(LOGO_KEY, null);

        MvcResult result = ControllerHttpSupport.perform(mockMvc, get(BASE + "/public"));

        ControllerJsonPins.assertDataIs(expected, result, "库里有值的以库为准（值是 null 也以库为准）");
    }

    /** 【FABUSHI-DELTA-20261212 R7c · D12】十二生肖按年份的顺序，2020 年是鼠年。期望值在这里自己算一遍，不拿被测的那个类当期望 */
    private static final String ZODIAC = "鼠牛虎兔龙蛇马羊猴鸡狗猪";

    @Test
    void publicConfig_storedNameWithTheZodiacPlaceholder_isReadWithTodaysZodiac() {
        when(configService.list()).thenReturn(List.of(
                row("system.name", "运筹{生肖}年"), row("system.subtitle", "{生肖}年·市场资源管理系统")));
        char zodiac = ZODIAC.charAt(Math.floorMod(LocalDate.now(ZoneId.of("Asia/Shanghai")).getYear() - 4, ZODIAC.length()));

        MvcResult result = ControllerHttpSupport.perform(mockMvc, get(BASE + "/public"));

        // 不断言具体是哪个生肖（用例不依赖今天）；只看占位符换成了当年的生肖、其余文字原样
        ControllerJsonPins.assertDataIs(Map.of("system.name", "运筹" + zodiac + "年",
                "system.subtitle", zodiac + "年·市场资源管理系统"), result, "名称里的占位符应换成当年的生肖");
        assertFalse(ControllerHttpSupport.text(result).contains("{生肖}"), "读出来的公开配置里不应再留占位符");
    }

    // ==================== 登录页 logo ====================

    @Test
    void logo_whenNoneIsConfigured_isTheTransparentPlaceholder() {
        when(configService.getValue(LOGO_KEY)).thenReturn(null);

        assertPlaceholder(ControllerHttpSupport.perform(mockMvc, get(BASE + "/logo")));
    }

    @Test
    void logo_pointingAtAFileUnderPublic_isThatFile() throws IOException {
        Files.createDirectories(uploadDir.resolve("public"));
        Files.write(uploadDir.resolve("public/logo.png"), PNG);
        when(configService.getValue(LOGO_KEY)).thenReturn(LOGO_URL);

        MvcResult result = ControllerHttpSupport.perform(mockMvc, get(BASE + "/logo"));

        assertEquals(200, result.getResponse().getStatus());
        assertEquals("image/png", result.getResponse().getContentType());
        assertEquals("no-cache", result.getResponse().getHeader(HttpHeaders.CACHE_CONTROL));
        assertArrayEquals(PNG, result.getResponse().getContentAsByteArray());
    }

    @Test
    void logo_pointingOutsidePublic_isThePlaceholderEvenIfTheFileExists() throws IOException {
        Files.write(uploadDir.resolve("secret.png"), PNG);
        List<String> outside = List.of("/api/file/download/private/secret.png", "/api/file/download/public/../secret.png");
        for (String logo : outside) {
            when(configService.getValue(LOGO_KEY)).thenReturn(logo);

            assertPlaceholder(ControllerHttpSupport.perform(mockMvc, get(BASE + "/logo")));
        }
    }

    @Test
    void logo_pointingSomewhereElse_redirectsThere() {
        when(configService.getValue(LOGO_KEY)).thenReturn("https://cdn.example/logo.png");

        MvcResult result = ControllerHttpSupport.perform(mockMvc, get(BASE + "/logo"));

        assertEquals(302, result.getResponse().getStatus());
        assertEquals("https://cdn.example/logo.png", result.getResponse().getHeader(HttpHeaders.LOCATION));
    }

    @Test
    void logo_whenTheConfigCannotBeRead_isThePlaceholder() {
        when(configService.getValue(LOGO_KEY)).thenThrow(new IllegalStateException("读不到"));

        assertPlaceholder(ControllerHttpSupport.perform(mockMvc, get(BASE + "/logo")));
    }

    // ==================== 辅助 ====================

    private static String config(String key, String value) {
        return AppJson.text(List.of(row(key, value)));
    }

    private static SysConfig row(String key, String value) {
        SysConfig config = new SysConfig();
        config.setConfigKey(key);
        config.setConfigValue(value);
        return config;
    }

    private static void assertPlaceholder(MvcResult result) {
        assertEquals(200, result.getResponse().getStatus());
        assertEquals("image/svg+xml", result.getResponse().getContentType());
        assertEquals(PLACEHOLDER, ControllerHttpSupport.text(result));
    }

    /** 一个系统管理员登录人（只有角色码用得上） */
    private static void signInAsAdmin() {
        SecurityUser admin = new SecurityUser();
        admin.setRoleCodes(List.of("admin"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(admin, "n/a", List.of()));
    }
}
