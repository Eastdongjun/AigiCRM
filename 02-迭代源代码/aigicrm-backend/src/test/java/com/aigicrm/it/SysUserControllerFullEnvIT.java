package com.aigicrm.it;

import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.system.controller.SysUserController;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.service.SysUserService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批 · 完整环境的钉】人员控制器在真应用上端到端打一遍（2026-12-12）。
 * 底座和几类断言的说明见 {@link AbstractControllerFullEnvIT}。
 *
 * <p>七个接口：分页、详情、新增、编辑、重置密码、本人改密、删除。这一批要换入参出参的是前四个（请求体是实体、返回的也是实体），
 * 后三个本来就不是，一并钉登记和「写进去的是什么」，是为了证明搬的时候别的接口一行没变。钉的是：登记；
 * 读 = 服务给的（分页带全部五个参数、详情）；详情不能跨集团看、查不到回成功不带数据；
 * 新增：库里那一行逐列相同、返回的是随机初始口令（库里存的是它的散列）、首登强制改密、默认配额、角色和任职行各落一行、操作日志「创建」；
 * 请求体里硬带的口令和微信编号不落库；账号名重复 / 没给角色 → 400 且库里不写；管理员可以建服务账号；
 * 编辑：给的列落库、角色整批换、「直接上级」没给就清空、口令的散列不动、操作日志「编辑」；
 * 重置密码：换一个随机口令、首登强制改密、操作日志「重置密码」；本人改密：原口令不对 → 400，对的上 → 新口令生效；
 * 删除：这一行不再在用、角色绑定和任职行一并清掉、回收站多一行、操作日志「删除」；
 * 有权限码、没配档位的人调不了四个管理接口（档位退回角色的数据范围，按人划）；有权限码 + 档位覆盖目标部门的人管得了范围内的，
 * 范围外的拒（2026-12-15 起，此前入口上看的是「是不是管理员」）；没有权限码 → 403；
 * 配了守卫规则 → 新增 / 编辑 / 删除被拦；字段规则把「手机号」去掉。</p>
 *
 * <p>夹具：经接口建出来的人员都登记给收尾（连同应用替他们写的角色绑定、任职行、回收站行）。
 * 应用替这些写操作记的安全审计行删不掉，会留在库里（见 {@link ItFixtures#cleanup()}）。
 * 断言里不打印口令：只比「是不是同一个」。口令每次运行现生成，不写固定的。</p>
 */
class SysUserControllerFullEnvIT extends AbstractControllerFullEnvIT {

    private static final String BASE = "/api/system/users";
    private static final String VIEW = "system:user:view";
    private static final String ADD = "system:user:add";
    private static final String EDIT = "system:user:edit";
    private static final String DELETE = "system:user:delete";
    /** 动作守卫认的实体名：控制器类名去掉 Controller、首字母小写 */
    private static final String GUARD_ENTITY = "sysUser";
    /** 被隐藏的字段 */
    private static final String HIDDEN = "phone";
    /** 操作日志切面给 /api/system/users 定的模块 */
    private static final String MODULE = "人员";
    /** 【PERM-CODE-TIER-DELTA-20261215】只有权限码不够：目标要在操作人的「用户管理」档位里（不再是「仅平台管理员或组织管理员」） */
    private static final String REFUSE_CREATE = "无权在该部门下新增用户：该部门不在你的「用户管理」范围内";
    private static final String REFUSE_CREATE_PERSON = "无权新增用户：你的「用户管理」范围是按人划的，没有部门维度";
    private static final String REFUSE_USER = "无权操作该用户：该用户不在你的「用户管理」范围内";
    private static final String CARRIED_SECRET = "IT夹具-不该落库的口令";
    /** 本人改密用例要换上的新口令：每次运行随机生成（夹具账号只活在本机这份用完即弃的库里） */
    private static final String NEW_PASSWORD = freshPassword();
    /** 本人改密用例里故意给错的那个原口令：和夹具账号真正的不一样就行 */
    private static final String WRONG_OLD_PASSWORD = freshPassword();

    private long admin;
    private long editor;
    private long deptManager;
    private long viewer;
    private long outsider;
    private long denied;
    private long ruleBound;
    private long selfChanger;
    private long stranger;
    private ItFixtures.Role grantable;
    private ItFixtures.Role secondRole;

    @BeforeAll
    void seed() {
        admin = adminIn(company, "用户-管理员", VIEW, ADD, EDIT, DELETE);
        editor = userWith("用户-编辑", VIEW, ADD, EDIT, DELETE);
        // 【PERM-CODE-TIER-DELTA-20261215】同样四个权限码 + 「用户管理」档位 = 本部门（夹具公司的根部门）：
        // 不是平台管理员、也不是组织管理员，范围内的人管得了
        deptManager = userWith("用户-按档位管人", VIEW, ADD, EDIT, DELETE);
        fx.roleScope(new ItFixtures.Role(0L, roleNameOf(deptManager)), "system", "user_manage", "dept", "ORG");
        viewer = userWith("用户-查看", VIEW);
        outsider = userWith("用户-无权限");
        denied = adminIn(company, "用户-守卫", VIEW, ADD, EDIT, DELETE);
        denyActions(denied, "用户-守卫", GUARD_ENTITY, "create", "edit", "delete");
        ruleBound = userWith("用户-隐藏字段", VIEW);
        bindRule(ruleBound, "用户-隐藏字段", "field_visible", "customer", "{\"hidden\":[\"" + HIDDEN + "\"]}");
        // 本人改密会让这个人手里的令牌作废，所以单独给一个账号，别的用例不用它
        selfChanger = userWith("用户-自己改密");
        long otherGroup = fx.group("用户-别的集团");
        stranger = userIn(fx.dept("用户-别的集团的部门", 0, OrgScopeResolver.TYPE_COMPANY, otherGroup), "用户-别的集团的人", VIEW);
        grantable = fx.role("用户-可授的角色", "self");
        secondRole = fx.role("用户-可授的角色二", "self");
    }

    // ==================== 登记 ====================

    @Test
    void registeredEndpoints_areExactlyTheRecordedOnes() {
        assertEndpoints(SysUserController.class,
                "DELETE /api/system/users/{id}=delete",
                "GET /api/system/users=page",
                "GET /api/system/users/{id}=getById",
                "POST /api/system/users=create",
                "POST /api/system/users/change-password=changePassword",
                "POST /api/system/users/{id}/reset-password=resetPassword",
                "PUT /api/system/users/{id}=update");
    }

    // ==================== 读 ====================

    @Test
    void thePageSentOut_equalsWhatTheServiceGivesTheSameUser_andHoldsTheFixtureAccounts() throws Exception {
        Reply reply = call(viewer, get(BASE).param("keyword", fx.tag()));

        assertDataEqualsService(viewer, reply, () -> service().page(1, 15, fx.tag(), null, null), "有权限码的人读人员分页");
        assertTrue(ids(assertOk(reply, "人员分页").path("data").path("records")).containsAll(List.of(editor, viewer)),
                "夹具账号应在分页里");
    }

    @Test
    void thePage_withEveryParameterGiven_equalsWhatTheServiceGives() throws Exception {
        String depts = String.valueOf(company);

        assertDataEqualsService(viewer, call(viewer, get(BASE).param("current", "1").param("size", "50").param("keyword", fx.tag())
                .param("deptIds", depts).param("status", "1")),
                () -> service().page(1, 50, fx.tag(), depts, 1), "带全部五个参数读人员分页");
    }

    @Test
    void theDetailSentOut_equalsWhatTheServiceGivesTheSameUser() throws Exception {
        Reply reply = call(viewer, get(BASE + "/" + viewer));

        assertDataEqualsService(viewer, reply, () -> service().getById(viewer), "有权限码的人读人员详情");
        assertEquals(viewer, assertOk(reply, "人员详情").path("data").path("id").asLong(), "读的是这个人的详情");
    }

    @Test
    void theDetail_ofSomeoneInAnotherGroup_isRefused() throws Exception {
        // 【修复 2026-08-10 P1-01】详情按可见组织校验，不能按编号枚举别的集团的人
        assertBusinessError(call(viewer, get(BASE + "/" + stranger)), 403, 403, null, "无权查看该用户", "读别的集团的人的详情");
    }

    @Test
    void theDetail_ofNobody_isAnEmptySuccess() throws Exception {
        // 既有行为：查不到时回成功、不带数据（不是 404）
        assertTrue(assertOk(call(viewer, get(BASE + "/" + missingId())), "读一个不存在的人的详情").path("data").isNull(), "不带数据");
    }

    @Test
    void aUserWithAHiddenFieldRule_getsThePageAndTheDetailWithoutThatField() throws Exception {
        assertFilteredLikeService(ruleBound, call(ruleBound, get(BASE).param("keyword", fx.tag())), HIDDEN,
                () -> asUser(ruleBound, () -> service().page(1, 15, fx.tag(), null, null)), "配了隐藏「手机号」的人读人员分页");
        assertFilteredLikeService(ruleBound, call(ruleBound, get(BASE + "/" + editor)), HIDDEN,
                () -> asUser(ruleBound, () -> service().getById(editor)), "配了隐藏「手机号」的人读人员详情");
    }

    // ==================== 写：新增 ====================

    @Test
    void create_landsTheGivenFields_andSetsTheTemporaryPassword_theDefaultQuota_theRoleAndTheEmployment_andIsLogged() throws Exception {
        SysUser body = request("new", editor);
        long logs = logCount(admin);

        JsonNode data = assertOk(call(admin, json(post(BASE), body)), "新建人员").path("data");
        long id = remember(body.getUsername());

        assertRowMatches(SysUser.class, id, body, "新建人员");
        assertTrue(data.isString() && data.asString().length() >= 8, "新建人员：随机初始口令应随响应返回");
        assertTrue(encoder().matches(data.asString(), hashOf(id)), "新建人员：库里存的应是返回的那个口令的散列");
        assertEquals(1L, count("SELECT pwd_reset_required FROM sys_user WHERE id = ?", id), "新建人员：首登强制改密");
        assertEquals(0L, count("SELECT storage_used FROM sys_user WHERE id = ?", id), "新建人员：已用空间从 0 起");
        assertTrue(count("SELECT storage_quota FROM sys_user WHERE id = ?", id) > 0, "新建人员：有默认配额");
        assertEquals(List.of(grantable.id()), roleIdsOf(id), "新建人员：角色落库");
        assertEquals(1L, count("SELECT COUNT(*) FROM sys_employment WHERE user_id = ? AND org_id = ?", id, company), "新建人员：任职行落一行");
        assertEquals(logs + 1, logCount(admin), "新建人员进操作日志");
        // 详情是姓名：切面从入参取名，人员的入参上姓名排在最前
        assertLatestLog(admin, MODULE, "创建", body.getRealName(), "新建人员");
    }

    @Test
    void create_ignoresThePasswordAndTheWechatIdsCarriedInTheBody() throws Exception {
        SysUser body = request("secret", null);

        assertOk(call(admin, carryingSecrets(post(BASE), body)), "新建人员（请求体里硬带了口令）");
        long id = remember(body.getUsername());

        assertEquals(0L, count("SELECT COUNT(*) FROM sys_user WHERE id = ? AND (password = ? OR wechat_openid IS NOT NULL "
                + "OR wechat_unionid IS NOT NULL)", id, CARRIED_SECRET), "请求体里硬带的口令和微信编号都没有落库");
    }

    @Test
    void create_mayMarkTheAccountAsAServiceAccount() throws Exception {
        SysUser body = request("service", null);
        body.setAccountKind(SysUser.ACCOUNT_KIND_SERVICE);

        assertOk(call(admin, json(post(BASE), body)), "新建服务账号");
        long id = remember(body.getUsername());

        assertEquals(SysUser.ACCOUNT_KIND_SERVICE, appJdbc.queryForObject("SELECT account_kind FROM sys_user WHERE id = ?", String.class, id),
                "管理员新建时可以把账号标成服务账号");
    }

    @Test
    void create_withAUsernameThatAlreadyExists_isRefused_andNothingIsWritten() throws Exception {
        SysUser body = request("dup", null);
        assertOk(call(admin, json(post(BASE), body)), "第一次新建");
        remember(body.getUsername());

        assertBusinessError(call(admin, json(post(BASE), body)), 400, 400, null, "用户名已存在", "账号名重复的新建");

        assertEquals(1L, count("SELECT COUNT(*) FROM sys_user WHERE username = ?", body.getUsername()), "第二次没有写进库");
    }

    /**
     * 【TEST-GAP-PC-DEFECTS-DELTA-20261216 · CHK-20261216-02】账号名被一个「已删除的账号」占着：新建要回一句说清楚的话（400）。
     * 用户名上有唯一键、软删的账号还占着它；此前重名检查只数未删除的行，一路走到插库撞键，回的是 500 加支持编号。
     */
    @Test
    void create_withTheUsernameOfADeletedAccount_isRefusedWithAClearMessage_andNothingIsWritten() throws Exception {
        SysUser body = request("gone", null);
        long first = create(admin, body);
        assertOk(call(admin, delete(BASE + "/" + first)), "先把这个人删掉");
        for (Long binId : appJdbc.queryForList("SELECT id FROM biz_recycle_bin WHERE biz_type = 'user' AND biz_id = ?", Long.class, first)) {
            fx.cleanupLater("biz_recycle_bin", binId);
        }
        assertEquals(1L, count("SELECT COUNT(*) FROM sys_user WHERE id = ? AND deleted = 1", first), "这一行是软删：账号名还占着");

        assertBusinessError(call(admin, json(post(BASE), body)), 400, 400, null, "用户名已被一个已删除的账号占用", "用已删账号的名字新建");

        assertEquals(1L, count("SELECT COUNT(*) FROM sys_user WHERE username = ?", body.getUsername()), "库里还是只有已删的那一行，没有新建");
    }

    @Test
    void create_withNoRole_isRefused() throws Exception {
        SysUser body = request("norole", null);
        body.setRoleIds(List.of());

        assertBusinessError(call(admin, json(post(BASE), body)), 400, 400, null, "角色不能为空", "没给角色的新建");

        assertEquals(0L, count("SELECT COUNT(*) FROM sys_user WHERE username = ?", body.getUsername()), "库里不应有这一行");
    }

    // ==================== 写：编辑、口令 ====================

    @Test
    void update_landsTheGivenFields_theRolesAndClearsTheManager_keepsThePassword_andIsLogged() throws Exception {
        long target = create(admin, request("edit", editor));
        String hashBefore = hashOf(target);
        SysUser body = changes("edited");
        long logs = logCount(admin);

        assertOk(call(admin, json(put(BASE + "/" + target), body)), "编辑人员");

        rememberRoles(target);
        assertRowMatches(SysUser.class, target, body, "编辑人员");
        assertEquals(List.of(grantable.id(), secondRole.id()), roleIdsOf(target), "编辑人员：角色整批换成给的这两个");
        assertEquals(0L, count("SELECT COUNT(*) FROM sys_user WHERE id = ? AND manager_id IS NOT NULL", target), "编辑人员：没给直接上级就清空");
        assertTrue(hashBefore.equals(hashOf(target)), "编辑人员：口令的散列不动");
        assertEquals(logs + 1, logCount(admin), "编辑人员进操作日志");
        assertLatestLog(admin, MODULE, "编辑", body.getRealName(), "编辑人员");
    }

    @Test
    void update_ignoresThePasswordAndTheWechatIdsCarriedInTheBody() throws Exception {
        long target = create(admin, request("secret2", null));
        String hashBefore = hashOf(target);

        assertOk(call(admin, carryingSecrets(put(BASE + "/" + target), changes("edited"))), "编辑人员（请求体里硬带了口令）");

        assertTrue(hashBefore.equals(hashOf(target)), "编辑人员：口令的散列不动");
        assertEquals(0L, count("SELECT COUNT(*) FROM sys_user WHERE id = ? AND (wechat_openid IS NOT NULL OR wechat_unionid IS NOT NULL)",
                target), "编辑人员：请求体里硬带的微信编号没有落库");
    }

    @Test
    void resetPassword_setsANewTemporaryPassword_andIsLogged() throws Exception {
        long target = create(admin, request("reset", null));
        String hashBefore = hashOf(target);
        long logs = logCount(admin);

        JsonNode data = assertOk(call(admin, post(BASE + "/" + target + "/reset-password")), "重置密码").path("data");

        assertTrue(data.isString() && data.asString().length() >= 8, "重置密码：新的随机口令应随响应返回");
        assertFalse(hashBefore.equals(hashOf(target)), "重置密码：口令的散列应换掉");
        assertTrue(encoder().matches(data.asString(), hashOf(target)), "重置密码：库里存的是返回的那个口令的散列");
        assertEquals(1L, count("SELECT pwd_reset_required FROM sys_user WHERE id = ?", target), "重置密码：首登强制改密");
        assertEquals(1L, count("SELECT COUNT(*) FROM sys_user WHERE id = ? AND pwd_changed_at IS NOT NULL", target), "重置密码：记下改密时刻");
        assertEquals(logs + 1, logCount(admin), "重置密码进操作日志");
        assertLatestLog(admin, MODULE, "重置密码", "ID:" + target, "重置密码");
    }

    @Test
    void changePassword_withTheOldOneWrong_isRefused_thenWithTheRightOne_changesIt() throws Exception {
        assertBusinessError(call(selfChanger, json(post(BASE + "/change-password"),
                Map.of("oldPassword", WRONG_OLD_PASSWORD, "newPassword", NEW_PASSWORD))), 400, 400, null, "原密码错误", "原口令不对的本人改密");
        assertTrue(encoder().matches(fx.password(), hashOf(selfChanger)), "原口令不对时口令没动");

        assertOk(call(selfChanger, json(post(BASE + "/change-password"),
                Map.of("oldPassword", fx.password(), "newPassword", NEW_PASSWORD))), "本人改密");

        assertTrue(encoder().matches(NEW_PASSWORD, hashOf(selfChanger)), "本人改密：新口令生效");
        assertEquals(0L, count("SELECT pwd_reset_required FROM sys_user WHERE id = ?", selfChanger), "本人改密：不再强制改密");
        // 既有行为：地址里带 change-password，切面把动作记成「修改密码」；入参是 Map 取不到名字，详情是空串
        assertLatestLog(selfChanger, MODULE, "修改密码", "", "本人改密");
    }

    // ==================== 写：删除 ====================

    @Test
    void delete_takesTheUserOutOfUse_withTheRolesAndTheEmployment_andIsLogged() throws Exception {
        long target = create(admin, request("deleted", null));
        long logs = logCount(admin);

        JsonNode reply = assertOk(call(admin, delete(BASE + "/" + target)), "删除人员");

        // 【SEA-ARCHIVED-REFUSE-DELTA-20261216 · DEC-AIGICRM-030】发出去的是「名下没进公海的归档客户数」：没有就是 0
        assertEquals(0, reply.path("data").asInt(), "删除人员：名下没有归档客户时发出去的是 0");
        for (Long binId : appJdbc.queryForList("SELECT id FROM biz_recycle_bin WHERE biz_type = 'user' AND biz_id = ?", Long.class, target)) {
            fx.cleanupLater("biz_recycle_bin", binId);
        }
        assertEquals(0L, count("SELECT COUNT(*) FROM sys_user WHERE id = ? AND deleted = 0", target), "删除人员：这一行不再在用");
        assertEquals(List.of(), roleIdsOf(target), "删除人员：角色绑定一并清掉");
        assertEquals(0L, count("SELECT COUNT(*) FROM sys_employment WHERE user_id = ?", target), "删除人员：任职行一并清掉");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_recycle_bin WHERE biz_type = 'user' AND biz_id = ?", target), "删除人员：回收站多一行");
        assertEquals(logs + 1, logCount(admin), "删除人员进操作日志");
        assertLatestLog(admin, MODULE, "删除", "ID:" + target, "删除人员");
    }

    /**
     * 【SEA-ARCHIVED-REFUSE-DELTA-20261216 · DEC-AIGICRM-030】删除一个名下有归档客户的账号：账号照常删除，普通客户进了公海，
     * 归档客户没进、还在、状态不变、负责人没换；发出去的数就是没进公海的归档客户数。
     */
    @Test
    void delete_leavesTheArchivedCustomersOfTheUserWhereTheyAre_andSaysHowMany() throws Exception {
        long leaving = create(admin, request("leaving", null));
        long office = fx.dept("用户-有池的办事处", company, OrgScopeResolver.TYPE_OFFICE);
        fx.seaConfig("用户-删除用", office);
        long plain = fx.customer("用户的普通客户", leaving, company, office, null);
        long archived = fx.customer("用户的归档客户", leaving, company, office, null);
        fx.setCustomerStatus(archived, "archived");
        fx.customerShare(archived, leaving, editor);

        JsonNode reply = assertOk(call(admin, delete(BASE + "/" + leaving)), "删除一个名下有归档客户的账号");

        assertEquals(1, reply.path("data").asInt(), "发出去的应是没进公海的归档客户数");
        assertEquals(0L, count("SELECT COUNT(*) FROM sys_user WHERE id = ? AND deleted = 0", leaving), "账号照常删除");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_sea_pool WHERE customer_id = ? AND enter_reason = '离职交接'", plain),
                "普通客户进了公海");
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_sea_pool WHERE customer_id = ?", archived), "归档客户没进公海");
        assertEquals("archived", appJdbc.queryForObject("SELECT status FROM biz_customer WHERE id = ?", String.class, archived),
                "归档客户状态不变");
        assertEquals(Long.valueOf(leaving), appJdbc.queryForObject("SELECT owner_id FROM biz_customer WHERE id = ?", Long.class, archived),
                "归档客户负责人没换");
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_customer_share WHERE customer_id = ?", archived), "归档客户的分享照清");

        for (Long id : appJdbc.queryForList("SELECT id FROM biz_sea_pool WHERE customer_id = ?", Long.class, plain)) {
            fx.cleanupLater("biz_sea_pool", id);
        }
        for (Long binId : appJdbc.queryForList("SELECT id FROM biz_recycle_bin WHERE biz_type = 'user' AND biz_id = ?", Long.class, leaving)) {
            fx.cleanupLater("biz_recycle_bin", binId);
        }
    }

    // ==================== 拒绝 ====================

    @Test
    void aCodeOnlyUser_isRefusedOnCreateUpdateResetAndDelete_andNothingChanges() throws Exception {
        // 【PERM-CODE-TIER-DELTA-20261215】只有权限码、没配「用户管理」档位的人：档位退回角色的数据范围（只看自己），
        // 按人划——新增不了人，别人也管不了（2026-09-22 / 11-15 两次修出来的「只有权限码不够」在这里继续成立）
        long target = create(admin, request("protected", null));
        SysUser body = request("never", null);
        SysUser changes = changes("never");

        assertBusinessError(call(editor, json(post(BASE), body)), 403, 403, null, REFUSE_CREATE_PERSON, "只有权限码的人新建人员");
        assertBusinessError(call(editor, json(put(BASE + "/" + target), changes)), 403, 403, null, REFUSE_USER, "只有权限码的人编辑人员");
        assertBusinessError(call(editor, post(BASE + "/" + target + "/reset-password")), 403, 403, null, REFUSE_USER, "只有权限码的人重置密码");
        assertBusinessError(call(editor, delete(BASE + "/" + target)), 403, 403, null, REFUSE_USER, "只有权限码的人删除人员");

        assertEquals(0L, count("SELECT COUNT(*) FROM sys_user WHERE username = ?", body.getUsername()), "被拒的新建没有写进库");
        assertEquals(0L, count("SELECT COUNT(*) FROM sys_user WHERE id = ? AND (deleted = 1 OR real_name = ?)", target, changes.getRealName()),
                "被拒的编辑、删除都没有动这一行");
    }

    @Test
    void aCodeHolderWhoseUserManageTierCoversTheDept_managesPeopleInIt_andIsRefusedOutside() throws Exception {
        // 【PERM-CODE-TIER-DELTA-20261215】有权限码 + 「用户管理」档位（本部门）的人：不是任何一种管理员，照样能建、改、删；
        // 范围外（别的集团的部门）的目标：入口上就拒，库里不动
        SysUser body = request("scoped", null);
        long logs = logCount(deptManager);

        assertOk(call(deptManager, json(post(BASE), body)), "有档位的人新建人员");
        long created = remember(body.getUsername());
        assertEquals(logs + 1, logCount(deptManager), "有档位的人新建人员进操作日志");
        assertOk(call(deptManager, json(put(BASE + "/" + created), changes("scoped-edited"))), "有档位的人编辑人员");
        rememberRoles(created);
        assertOk(call(deptManager, delete(BASE + "/" + created)), "有档位的人删除人员");
        for (Long binId : appJdbc.queryForList("SELECT id FROM biz_recycle_bin WHERE biz_type = 'user' AND biz_id = ?", Long.class, created)) {
            fx.cleanupLater("biz_recycle_bin", binId);
        }

        SysUser outside = request("scoped-outside", null);
        outside.setDeptId(deptOf(stranger));
        outside.setOrgId(deptOf(stranger));
        assertBusinessError(call(deptManager, json(post(BASE), outside)), 403, 403, null, REFUSE_CREATE, "有档位的人往范围外的部门新建人员");
        assertBusinessError(call(deptManager, json(put(BASE + "/" + stranger), changes("never"))), 403, 403, null, REFUSE_USER, "有档位的人编辑范围外的人");
        assertBusinessError(call(deptManager, post(BASE + "/" + stranger + "/reset-password")), 403, 403, null, REFUSE_USER, "有档位的人重置范围外人的密码");
        assertBusinessError(call(deptManager, delete(BASE + "/" + stranger)), 403, 403, null, REFUSE_USER, "有档位的人删除范围外的人");
        assertEquals(0L, count("SELECT COUNT(*) FROM sys_user WHERE username = ?", outside.getUsername()), "被拒的新建没有写进库");
        assertEquals(1L, count("SELECT COUNT(*) FROM sys_user WHERE id = ? AND deleted = 0", stranger), "范围外的人没有被删");
    }

    @Test
    void aUserWithoutThePermissionCode_isDeniedOnTheSixProtectedEndpoints() throws Exception {
        long target = create(admin, request("outsider", null));
        SysUser body = request("never", null);
        String untouched = appJdbc.queryForObject("SELECT real_name FROM sys_user WHERE id = ?", String.class, target);

        assertDeniedByPermission(call(outsider, get(BASE)), "没有权限码的人读人员分页");
        assertDeniedByPermission(call(outsider, get(BASE + "/" + target)), "没有权限码的人读人员详情");
        assertDeniedByPermission(call(outsider, json(post(BASE), body)), "没有权限码的人新建人员");
        assertDeniedByPermission(call(outsider, json(put(BASE + "/" + target), changes("never"))), "没有权限码的人编辑人员");
        assertDeniedByPermission(call(outsider, post(BASE + "/" + target + "/reset-password")), "没有权限码的人重置密码");
        assertDeniedByPermission(call(outsider, delete(BASE + "/" + target)), "没有权限码的人删除人员");

        assertEquals(0L, count("SELECT COUNT(*) FROM sys_user WHERE username = ?", body.getUsername()), "没有权限码的人建不了人");
        assertEquals(1L, count("SELECT COUNT(*) FROM sys_user WHERE id = ? AND deleted = 0 AND real_name = ?", target, untouched),
                "没有权限码的人改不了、删不掉这个人");
    }

    @Test
    void aUserWithDenyRules_isStoppedByTheActionGuardOnCreateUpdateAndDelete() throws Exception {
        // 这个人是平台管理员、也有权限码——拦住他的只有守卫规则
        long target = create(admin, request("guarded", null));
        SysUser body = request("never", null);
        String untouched = appJdbc.queryForObject("SELECT real_name FROM sys_user WHERE id = ?", String.class, target);

        assertDeniedByGuard(call(denied, json(post(BASE), body)), "create", "配了禁止新建的人新建人员");
        assertDeniedByGuard(call(denied, json(put(BASE + "/" + target), changes("never"))), "edit", "配了禁止编辑的人编辑人员");
        assertDeniedByGuard(call(denied, delete(BASE + "/" + target)), "delete", "配了禁止删除的人删除人员");

        assertEquals(0L, count("SELECT COUNT(*) FROM sys_user WHERE username = ?", body.getUsername()), "被守卫拦下的那次新建没有执行");
        assertEquals(1L, count("SELECT COUNT(*) FROM sys_user WHERE id = ? AND deleted = 0 AND real_name = ?", target, untouched),
                "被守卫拦下的那次编辑、删除都没有执行");
    }

    // ==================== 夹具与取数 ====================

    /** 一个用完即弃的口令：大小写、数字、符号都有，过得了口令策略 */
    private static String freshPassword() {
        return "Fw" + UUID.randomUUID().toString().replace("-", "").substring(0, 14) + "9!";
    }

    /** 一段新建人员的请求体：账号名带标记（只用 ASCII），挂在夹具公司下，带一个角色 */
    private SysUser request(String mark, Long managerId) {
        SysUser user = new SysUser();
        user.setUsername("it-" + fx.tag() + "-u-" + mark);
        user.setRealName("IT夹具-" + fx.tag() + "-用户-" + mark);
        user.setPhone("13900000000");
        user.setEmail("it-" + fx.tag() + "-" + mark + "@example.invalid");
        user.setDeptId(company);
        user.setOrgId(company);
        user.setManagerId(managerId);
        user.setRoleIds(List.of(grantable.id()));
        user.setStatus(1);
        return user;
    }

    /** 一段编辑人员的请求体：只放编辑会落的列（账号名编辑时不动，所以不给） */
    private SysUser changes(String mark) {
        SysUser user = new SysUser();
        user.setRealName("IT夹具-" + fx.tag() + "-用户-" + mark);
        user.setPhone("13900000001");
        user.setEmail("it-" + fx.tag() + "-" + mark + "@example.invalid");
        user.setDeptId(company);
        user.setRoleIds(List.of(grantable.id(), secondRole.id()));
        user.setStatus(1);
        return user;
    }

    /** 请求体里硬带上口令和两个微信编号：它们靠实体上的 @JsonIgnore 既不收也不发，所以得直接往 JSON 里塞 */
    private MockHttpServletRequestBuilder carryingSecrets(MockHttpServletRequestBuilder request, SysUser body) {
        ObjectNode carried = (ObjectNode) treeOf(body);
        carried.put("password", CARRIED_SECRET);
        carried.put("wechatOpenid", CARRIED_SECRET);
        carried.put("wechatUnionid", CARRIED_SECRET);
        return request.contentType(MediaType.APPLICATION_JSON).content(carried.toString());
    }

    /** 经接口建一个人员（断言成功），登记收尾时删。返回它的编号 */
    private long create(long userId, SysUser body) throws Exception {
        assertOk(call(userId, json(post(BASE), body)), "建一个人员");
        return remember(body.getUsername());
    }

    /** 记住应用替用例建出来的这个人员：本人、角色绑定都登记给收尾 */
    private long remember(String username) {
        long id = appJdbc.queryForObject("SELECT id FROM sys_user WHERE username = ?", Long.class, username);
        fx.cleanupLater("sys_user", id);
        rememberRoles(id);
        return id;
    }

    /** 这个人当前的角色绑定行（编辑会整批换掉，换完要重新登记） */
    private void rememberRoles(long userId) {
        for (Long rowId : appJdbc.queryForList("SELECT id FROM sys_user_role WHERE user_id = ?", Long.class, userId)) {
            fx.cleanupLater("sys_user_role", rowId);
        }
    }

    private List<Long> roleIdsOf(long userId) {
        return appJdbc.queryForList("SELECT role_id FROM sys_user_role WHERE user_id = ? ORDER BY role_id", Long.class, userId);
    }

    /** 这个人自己的角色（夹具建的、不是库里现成的 admin）——给这个角色配档位用 */
    private String roleNameOf(long userId) {
        return appJdbc.queryForObject("SELECT MIN(r.role_code) FROM sys_role r JOIN sys_user_role ur ON ur.role_id = r.id "
                + "WHERE ur.user_id = ? AND r.role_code <> 'admin'", String.class, userId);
    }

    private long deptOf(long userId) {
        return appJdbc.queryForObject("SELECT dept_id FROM sys_user WHERE id = ?", Long.class, userId);
    }

    /** 库里存的口令散列。只拿来比「是不是同一个」，不往断言文案里放 */
    private String hashOf(long userId) {
        return appJdbc.queryForObject("SELECT password FROM sys_user WHERE id = ?", String.class, userId);
    }

    private PasswordEncoder encoder() {
        return applicationContext.getBean(PasswordEncoder.class);
    }

    /** 一个肯定不存在的人员编号 */
    private long missingId() {
        return appJdbc.queryForObject("SELECT COALESCE(MAX(id), 0) + 100000 FROM sys_user", Long.class);
    }

    private SysUserService service() {
        return applicationContext.getBean(SysUserService.class);
    }
}
