package com.aigicrm.module.system.controller;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.ControllerHttpSupport;
import com.aigicrm.architecture.dto.ControllerJsonPins;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.common.Result;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.service.OrgAdminService;
import com.aigicrm.module.system.service.SysUserService;
import com.aigicrm.security.SecurityUtils;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 人员控制器七个接口对外的行为（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批，清控制器之前先钉）。
 * 搬之前，新增 / 编辑的请求体直接读成实体交给服务，分页和详情把实体原样发出去；
 * 搬之后，请求体读成 Request、经门面转成实体，出参经门面转成 Response。这个文件在两种情况下都原样跑、一个字不改。
 *
 * <p>这个控制器高风险的地方有两处，都单独钉：一是口令和两个微信编号靠实体上的 {@code @JsonIgnore} 既不收也不发
 * （请求体里带了也不绑，服务返回的对象里填了也不发出去）；二是控制器入口上的两道判定——新增看目标部门 / 办事处 / 组织
 * 在不在操作人的「用户管理」档位内（PERM-CODE-TIER-DELTA-20261215 起不再要求组织管理员身份），
 * 编辑 / 重置密码 / 删除要先过「管不管得了这个人」。判定留在控制器里，搬的时候不动。
 * 完整环境里的那一层另见 {@code SysUserControllerFullEnvIT}。</p>
 */
class SysUserControllerShapeTest {

    private static final String BASE = "/api/system/users";
    private static final String REFUSE_CREATE = "无权在该部门下新增用户：该部门不在你的「用户管理」范围内";
    private static final String REFUSE_USER = "无权操作该用户：该用户不在你的「用户管理」范围内";
    private static final String CARRIED_SECRET = "不该被绑定";

    private final SysUserService userService = mock(SysUserService.class);
    private final OrgAdminService orgAdminService = mock(OrgAdminService.class);
    private final MockMvc mockMvc = ControllerHttpSupport.mockMvc(SysUserController.class,
            Map.of(SysUserService.class, userService, OrgAdminService.class, orgAdminService));

    // ==================== 读：分页、详情 ====================

    @Test
    void page_withoutParameters_usesTheRecordedDefaults() {
        Page<SysUser> page = pageOf();
        when(userService.page(1, 15, null, null, null)).thenReturn(page);

        ControllerJsonPins.assertDataIs(page, mockMvc, get(BASE), "不带参数时应是第 1 页、每页 15 条、不筛");
    }

    @Test
    void page_passesTheFiveParametersThrough_andSendsBackTheServicePage() {
        Page<SysUser> page = pageOf();
        when(userService.page(2, 10, "甲", "1,2", 1)).thenReturn(page);
        // 先记下服务给的那一页长什么样：控制器转完之后，这个分页对象里的记录已经被换成出参了（分页对象是原地转的）
        JsonNode expected = AppJson.tree(page);

        MvcResult result = ControllerHttpSupport.perform(mockMvc, get(BASE).param("current", "2").param("size", "10")
                .param("keyword", "甲").param("deptIds", "1,2").param("status", "1"));

        assertEquals(expected, ControllerJsonPins.json(result).get("data"), "分页应是服务给的那一份");
    }

    @Test
    void page_neverSendsThePasswordOrTheWechatIds() {
        when(userService.page(1, 15, null, null, null)).thenReturn(pageOf());

        JsonNode data = ControllerHttpSupport.data(mockMvc, get(BASE));

        assertEquals(2, data.path("records").size(), "两条记录都在");
        assertNoSecrets(data.path("records").get(0), "分页里的每一条");
        assertNoSecrets(data.path("records").get(1), "分页里的每一条");
    }

    @Test
    void getById_isSentExactlyAsTheServiceGivesIt_andNeverSendsThePasswordOrTheWechatIds() {
        SysUser user = filled(7L);
        when(userService.getById(7L)).thenReturn(user);

        MvcResult result = ControllerHttpSupport.perform(mockMvc, get(BASE + "/7"));

        ControllerJsonPins.assertDataIs(user, result, "详情应是服务给的那一个");
        assertNoSecrets(ControllerJsonPins.json(result).get("data"), "详情");
    }

    @Test
    void getById_ofNobody_isAnEmptySuccess() {
        // 既有行为：查不到时回成功、不带数据（不是 404）
        when(userService.getById(7L)).thenReturn(null);

        ControllerJsonPins.assertSameJson(Result.ok(null),
                ControllerJsonPins.json(ControllerHttpSupport.perform(mockMvc, get(BASE + "/7"))), "查不到的人");
    }

    // ==================== 写：新增 ====================

    @Test
    void create_handsTheServiceTheBodyReadStraightIntoTheEntity_andSendsBackTheTemporaryPassword() {
        String body = AppJson.text(filled(7L));
        when(userService.create(any(SysUser.class))).thenReturn("Temp@123456");

        MvcResult result = sendAsPlatformAdmin(post(BASE), body);

        assertEquals("Temp@123456", ControllerJsonPins.json(result).get("data").asString(), "临时口令随响应返回");
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, SysUser.class), receivedCreated(), "服务应收到和请求体一样的实体");
    }

    @Test
    void create_bodyWithAnUnknownField_isIgnored() {
        String body = AppJson.text(filled(7L)).replaceFirst("\\{", "{\"nope\":1,");

        sendAsPlatformAdmin(post(BASE), body);

        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, SysUser.class), receivedCreated(), "请求体里多出来的字段应被忽略");
    }

    @Test
    void create_ignoresThePasswordAndTheWechatIdsEvenWhenTheBodyCarriesThem() {
        SysUser sample = filled(7L);
        when(userService.create(any(SysUser.class))).thenReturn("Temp@123456");

        sendAsPlatformAdmin(post(BASE), bodyCarryingSecrets(sample));

        SysUser sent = receivedCreated();
        assertNoSecrets(sent);
        assertEquals(sample.getRealName(), sent.getRealName(), "其余字段照旧绑上");
    }

    @Test
    void create_byAPlatformAdmin_doesNotAskTheOrgAdminService() {
        when(userService.create(any(SysUser.class))).thenReturn("Temp@123456");

        sendAsPlatformAdmin(post(BASE), AppJson.text(filled(7L)));

        verify(userService).create(any(SysUser.class));
        verifyNoInteractions(orgAdminService);
    }

    // 【PERM-CODE-TIER-DELTA-20261215】新增不再看「是不是组织管理员」, 看目标部门 / 办事处 / 组织在不在
    // 操作人的「用户管理」档位内(canCreateUserIn); 是不是组织管理员这个身份不再参与。
    @Test
    void create_byANonAdmin_whoseTierCoversNoneOfTheTargets_isRefused() {
        when(orgAdminService.canCreateUserIn(any(), any(), any())).thenReturn(false);

        MvcResult result = sendAsNonAdmin(post(BASE), AppJson.text(filled(7L)));

        ControllerJsonPins.assertRefused(result, 403, REFUSE_CREATE);
        verifyNoInteractions(userService);
    }

    @Test
    void create_byANonAdmin_isRefusedEvenWhenHeIsAnOrgAdmin() {
        // 组织管理员这个身份不再让任何人能新增用户: 判定只看档位
        when(orgAdminService.canCreateUserIn(any(), any(), any())).thenReturn(false);

        MvcResult result = sendAsOrgAdmin(post(BASE), AppJson.text(filled(7L)));

        ControllerJsonPins.assertRefused(result, 403, REFUSE_CREATE);
        verifyNoInteractions(userService);
    }

    @Test
    void create_byANonAdmin_whenTheBodyNamesNoDeptOfficeOrOrg_isRefused() {
        MvcResult result = sendAsNonAdmin(post(BASE), "{\"realName\":\"甲\"}");

        ControllerJsonPins.assertRefused(result, 403, REFUSE_CREATE);
        verifyNoInteractions(userService);
        verify(orgAdminService).canCreateUserIn(null, null, null);
    }

    @Test
    void create_passesTheThreeTargetsFromTheBodyToTheTierCheck() {
        SysUser sample = filled(7L);
        when(orgAdminService.canCreateUserIn(sample.getDeptId(), sample.getOfficeId(), sample.getOrgId())).thenReturn(true);
        when(userService.create(any(SysUser.class))).thenReturn("Temp@123456");

        MvcResult result = sendAsNonAdmin(post(BASE), AppJson.text(sample));

        assertEquals("Temp@123456", ControllerJsonPins.json(result).get("data").asString(), "临时口令随响应返回");
        ControllerJsonPins.assertSameJson(sample, receivedCreated(), "服务应收到和请求体一样的实体");
    }

    @Test
    void create_byANonAdmin_asksAboutAllThreeTargets_notJustTheDept() {
        // 只放行部门、不放行办事处: 仍然拒绝(三个目标都要在档位内)
        SysUser sample = filled(7L);
        when(orgAdminService.canCreateUserIn(sample.getDeptId(), sample.getOfficeId(), sample.getOrgId())).thenReturn(false);

        MvcResult result = sendAsNonAdmin(post(BASE), AppJson.text(sample));

        ControllerJsonPins.assertRefused(result, 403, REFUSE_CREATE);
        verifyNoInteractions(userService);
    }

    @Test
    void create_byANonAdmin_whoseTierIsDrawnByPeople_namesThatAsTheReason() {
        // 按人划的档位(仅本人 / 直接下级 / 下级链)哪来的部门都不在范围内: 提示语要说出真实原因, 不说「该部门不在范围内」
        SysUser sample = filled(7L);
        when(orgAdminService.canCreateUserIn(any(), any(), any())).thenReturn(false);
        when(orgAdminService.userManageIsPersonScoped()).thenReturn(true);

        MvcResult result = sendAsNonAdmin(post(BASE), AppJson.text(sample));

        ControllerJsonPins.assertRefused(result, 403, "无权新增用户：你的「用户管理」范围是按人划的，没有部门维度");
        verifyNoInteractions(userService);
    }

    @Test
    void create_refusedByADeptBasedTier_namesTheDept_notTheWayTheTierIsDrawn() {
        SysUser sample = filled(7L);
        when(orgAdminService.canCreateUserIn(any(), any(), any())).thenReturn(false);
        when(orgAdminService.userManageIsPersonScoped()).thenReturn(false);

        MvcResult result = sendAsNonAdmin(post(BASE), AppJson.text(sample));

        ControllerJsonPins.assertRefused(result, 403, REFUSE_CREATE);
        verify(orgAdminService).userManageIsPersonScoped();
    }

    // ==================== 写：编辑、重置密码、删除 ====================

    @Test
    void update_takesTheIdFromThePath_andEverythingElseFromTheBody() {
        String body = AppJson.text(filled(7L));
        SysUser expected = ControllerJsonPins.read(body, SysUser.class);
        expected.setId(42L);
        when(orgAdminService.canManageUser(42L)).thenReturn(true);

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(BASE + "/42"), body);

        ControllerJsonPins.assertEmptySuccess(result, "编辑成功、不带数据");
        ControllerJsonPins.assertSameJson(expected, receivedUpdated(), "编号取路径上的，其余取请求体的");
    }

    @Test
    void update_ignoresThePasswordAndTheWechatIdsEvenWhenTheBodyCarriesThem() {
        SysUser sample = filled(7L);
        when(orgAdminService.canManageUser(42L)).thenReturn(true);

        ControllerJsonPins.sendJson(mockMvc, put(BASE + "/42"), bodyCarryingSecrets(sample));

        SysUser sent = receivedUpdated();
        assertNoSecrets(sent);
        assertEquals(sample.getRealName(), sent.getRealName(), "其余字段照旧绑上");
    }

    @Test
    void update_ofAUserOutsideTheManagedScope_isRefused() {
        when(orgAdminService.canManageUser(42L)).thenReturn(false);

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(BASE + "/42"), AppJson.text(filled(7L)));

        ControllerJsonPins.assertRefused(result, 403, REFUSE_USER);
        verifyNoInteractions(userService);
    }

    @Test
    void resetPassword_ofAUserOutsideTheManagedScope_isRefused() {
        when(orgAdminService.canManageUser(42L)).thenReturn(false);

        ControllerJsonPins.assertRefused(ControllerHttpSupport.perform(mockMvc, post(BASE + "/42/reset-password")), 403, REFUSE_USER);

        verifyNoInteractions(userService);
    }

    @Test
    void resetPassword_sendsBackWhatTheServiceGives() {
        when(orgAdminService.canManageUser(42L)).thenReturn(true);
        when(userService.resetPassword(42L)).thenReturn("New@123456");

        MvcResult result = ControllerHttpSupport.perform(mockMvc, post(BASE + "/42/reset-password"));

        assertEquals("New@123456", ControllerJsonPins.json(result).get("data").asString(), "临时口令随响应返回");
    }

    @Test
    void delete_ofAUserOutsideTheManagedScope_isRefused() {
        when(orgAdminService.canManageUser(42L)).thenReturn(false);

        ControllerJsonPins.assertRefused(ControllerHttpSupport.perform(mockMvc, delete(BASE + "/42")), 403, REFUSE_USER);

        verifyNoInteractions(userService);
    }

    /** 【SEA-ARCHIVED-REFUSE-DELTA-20261216 · DEC-AIGICRM-030】删除账号发出去的是「名下没进公海的归档客户数」：服务说几个就是几个 */
    @Test
    void delete_passesTheIdThrough_andRepliesWithHowManyArchivedCustomersWereLeftBehind() {
        when(orgAdminService.canManageUser(42L)).thenReturn(true);
        when(userService.deleteUser(42L)).thenReturn(2);

        MvcResult result = ControllerHttpSupport.perform(mockMvc, delete(BASE + "/42"));

        ControllerJsonPins.assertDataIs(2, result, "删除成功，带出没进公海的归档客户数");
        verify(userService).deleteUser(42L);
    }

    // ==================== 写：本人改密 ====================

    @Test
    void changePassword_handsTheOldAndTheNewPasswordToTheServiceForTheCurrentUser() {
        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::getCurrentUserId).thenReturn(5L);

            MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(BASE + "/change-password"),
                    "{\"oldPassword\":\"旧口令A1\",\"newPassword\":\"新口令A1\"}");

            ControllerJsonPins.assertEmptySuccess(result, "改密成功、不带数据");
        }
        verify(userService).changePassword(5L, "旧口令A1", "新口令A1");
    }

    @Test
    void changePassword_withoutTheOldOne_handsNullToTheService() {
        // 既有行为：控制器不校验，原样交给服务
        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::getCurrentUserId).thenReturn(5L);

            ControllerJsonPins.sendJson(mockMvc, post(BASE + "/change-password"), "{\"newPassword\":\"新口令A1\"}");
        }
        verify(userService).changePassword(5L, null, "新口令A1");
    }

    // ==================== 辅助 ====================

    private static Page<SysUser> pageOf() {
        Page<SysUser> page = new Page<>(2, 10, 11);
        page.setRecords(List.of(filled(7L), filled(8L)));
        return page;
    }

    /** 一个每个字段都填了值的实体：口令和两个微信编号也有值，正好看它们有没有被发出去 */
    private static SysUser filled(long id) {
        SysUser user = SampleValues.fill(SysUser.class);
        user.setId(id);
        return user;
    }

    /** 把口令和两个微信编号硬塞进请求体 */
    private static String bodyCarryingSecrets(SysUser sample) {
        return AppJson.text(sample).replaceFirst("\\{", "{\"password\":\"" + CARRIED_SECRET + "\",\"wechatOpenid\":\""
                + CARRIED_SECRET + "\",\"wechatUnionid\":\"" + CARRIED_SECRET + "\",");
    }

    /** 发出去的 JSON 里不能有口令和两个微信编号 */
    private static void assertNoSecrets(JsonNode sent, String what) {
        assertFalse(sent.has("password"), what + "：发出去的 JSON 里不该有口令");
        assertFalse(sent.has("wechatOpenid"), what + "：发出去的 JSON 里不该有微信 openid");
        assertFalse(sent.has("wechatUnionid"), what + "：发出去的 JSON 里不该有微信 unionid");
    }

    /** 交给服务的实体里不能带上口令和两个微信编号 */
    private static void assertNoSecrets(SysUser sent) {
        assertNull(sent.getPassword(), "请求体里的口令不该被绑定");
        assertNull(sent.getWechatOpenid(), "请求体里的微信 openid 不该被绑定");
        assertNull(sent.getWechatUnionid(), "请求体里的微信 unionid 不该被绑定");
    }

    private SysUser receivedCreated() {
        return ControllerJsonPins.received(SysUser.class, captor -> verify(userService).create(captor.capture()));
    }

    private SysUser receivedUpdated() {
        return ControllerJsonPins.received(SysUser.class, captor -> verify(userService).update(captor.capture()));
    }

    private MvcResult sendAsPlatformAdmin(MockHttpServletRequestBuilder request, String body) {
        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::isAdmin).thenReturn(true);
            return ControllerJsonPins.sendJson(mockMvc, request, body);
        }
    }

    /** 非管理员（是不是组织管理员对这个控制器的判定已经没有影响，另见 sendAsOrgAdmin） */
    private MvcResult sendAsNonAdmin(MockHttpServletRequestBuilder request, String body) {
        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::isAdmin).thenReturn(false);
            security.when(SecurityUtils::isOrgAdmin).thenReturn(false);
            return ControllerJsonPins.sendJson(mockMvc, request, body);
        }
    }

    /** 非管理员、但是组织管理员：这个身份不该再带来任何额外放行 */
    private MvcResult sendAsOrgAdmin(MockHttpServletRequestBuilder request, String body) {
        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::isAdmin).thenReturn(false);
            security.when(SecurityUtils::isOrgAdmin).thenReturn(true);
            return ControllerJsonPins.sendJson(mockMvc, request, body);
        }
    }
}
