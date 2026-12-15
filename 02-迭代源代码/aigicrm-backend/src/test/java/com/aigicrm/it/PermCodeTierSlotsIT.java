package com.aigicrm.it;

import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.common.scope.ScopeDecision;
import com.aigicrm.common.scope.UserManageScope;
import com.aigicrm.module.customer.dto.CustomerImportDTO;
import com.aigicrm.security.SecurityUtils;
import com.alibaba.excel.EasyExcelFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.JsonNode;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 【PERM-CODE-TIER-DELTA-20261215】权限一律「权限码 + 数据范围档位」：五个新档位槽在真库上按真实链路验。
 *
 * <p>两层：</p>
 * <ul>
 *   <li><b>档位层</b>：每个新槽 × 11 档 × 两种锚点（外加用户级覆盖、默认范围行、独立部门这几条规则），
 *       用应用自己的解析器算「这个档里有哪些人 / 哪些部门」，与按档位定义手写的期望逐个比对。
 *       期望不是照实现再算一遍：是「本办事处及以下 = 办事处整棵子树里在用的人」这种人话。</li>
 *   <li><b>接口层</b>：带着令牌真打接口——改注册日 / 最近开票日、批量导入指定负责人、管用户、看激励排行。
 *       同一个操作人，客户编辑的档是「本大区及以下」，两个日期的档故意配得不一样，看每个码是不是各按各的档判。</li>
 * </ul>
 *
 * <p>夹具（每次运行随机命名）：</p>
 * <pre>
 *   公司 C
 *   ├─ 大区一 R1 ─ 办事处一 O1 ─ 部门一 D1 ─ 部门一甲 D1a（几条汇报链挂在这里）
 *   │             │             ├─ 部门二 D2
 *   │             │             └─ 视角部门 V ─ 视角部门下级 W
 *   │             └─ 办事处二 O2 ─ 部门三 D3
 *   └─ 大区二 R2 ─ 办事处三 O3 ─ 部门四 D4
 *   独立部门 X（上面没有大区 / 办事处）
 * </pre>
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PermCodeTierSlotsIT extends AbstractControllerFullEnvIT {

    private static final String VIEW = "customer:view";
    private static final String EDIT = "customer:edit";
    private static final String DATE = "customer:date:edit";
    private static final String INVOICE_DATE = "customer:invoice-date:edit";
    private static final String IMPORT = "customer:import";
    private static final String USER_VIEW = "system:user:view";
    private static final String USER_ADD = "system:user:add";
    private static final String USER_EDIT = "system:user:edit";
    private static final String USER_DELETE = "system:user:delete";
    private static final String RANK = "incentive:rank:view";
    private static final String OWNER = "OWNER";
    private static final String ORG = "ORG";
    private static final int TYPE_REGION = 2;
    private static final int TYPE_OFFICE = 3;
    private static final int TYPE_DEPT = 4;
    private static final String CUSTOMERS = "/api/customer";
    private static final String USERS = "/api/system/users";
    private static final String RANK_PERIOD = "2026-12";

    /** 五个新档位槽：注册日·修改、最近开票日·修改、客户导入、用户管理、激励·排行 */
    private static final String[][] SLOTS = {
            {"customer", "date_edit"}, {"customer", "invoice_date_edit"}, {"customer", "import"},
            {"system", "user_manage"}, {"incentive", "rank_view"}};

    // ---- 组织 ----
    private long r1;
    private long r2;
    private long o1;
    private long o2;
    private long o3;
    private long d1;
    private long d2;
    private long d3;
    private long d4;
    private long d1a;
    private long v;
    private long w;
    private long x;

    // ---- 人员 ----
    private long uR1;
    private long uO1;
    private long uD2;
    private long uD3;
    private long uD1a;
    private long uT1;
    private long uT2;
    private long uT3;
    private long uT4;
    private long uT5;
    private long uT7;
    private long uT8;
    private long uT9;
    private long uT10;
    private long uT11;

    /** 场景 → 视角账号 */
    private final Map<String, Long> viewers = new LinkedHashMap<>();
    private final Map<String, ItFixtures.Role> viewerRoles = new HashMap<>();

    /** 这个客户名下应用替用例写的行都登记给收尾（它们带着指向客户的外键，排在客户前面删） */
    private static final List<String> UNDER_CUSTOMER = List.of("biz_customer_log", "biz_customer_event", "biz_customer_share",
            "biz_customer_indicator", "biz_contact", "biz_invoice", "biz_payment", "biz_customer_stage_amount", "biz_reminder");

    @BeforeAll
    void seed() {
        r1 = fx.dept("大区一", company, TYPE_REGION);
        r2 = fx.dept("大区二", company, TYPE_REGION);
        o1 = fx.dept("办事处一", r1, TYPE_OFFICE);
        o2 = fx.dept("办事处二", r1, TYPE_OFFICE);
        o3 = fx.dept("办事处三", r2, TYPE_OFFICE);
        d1 = fx.dept("部门一", o1, TYPE_DEPT);
        d2 = fx.dept("部门二", o1, TYPE_DEPT);
        d3 = fx.dept("部门三", o2, TYPE_DEPT);
        d4 = fx.dept("部门四", o3, TYPE_DEPT);
        d1a = fx.dept("部门一甲", d1, TYPE_DEPT);
        v = fx.dept("视角部门", o1, TYPE_DEPT);
        w = fx.dept("视角部门下级", v, TYPE_DEPT);
        x = fx.dept("独立部门", 0, TYPE_DEPT);

        uR1 = person("大区一负责人", r1);
        person("大区二负责人", r2);
        uO1 = person("办事处一负责人", o1);
        person("办事处二负责人", o2);
        person("办事处三负责人", o3);
        person("部门一负责人", d1);
        uD2 = person("部门二负责人", d2);
        uD3 = person("部门三负责人", d3);
        person("部门四负责人", d4);
        uD1a = person("部门一甲的人", d1a);
        person("视角部门下级的人", w);
        long disabled = person("已停用的人", d1);
        fx.disableUser(disabled);

        // ---- 视角账号：一个场景一个账号一个角色，五个新档位槽各配同一档、同一锚点 ----
        for (String[] tier : new String[][]{{"self", "self"}, {"org", "org"}, {"dept", "dept"}, {"office_only", "office_only"},
                {"office", "office"}, {"region_only", "region_only"}, {"region", "region"}, {"all", "all"}, {"custom", "custom"}}) {
            tierViewer(tier[0], v, tier[1], OWNER);
        }
        customOrgsOf("custom");
        // 配了「按组织」的部门类档位
        for (String[] tier : new String[][]{{"org@ORG", "org"}, {"dept@ORG", "dept"}, {"office_only@ORG", "office_only"},
                {"office@ORG", "office"}, {"region_only@ORG", "region_only"}, {"region@ORG", "region"}, {"custom@ORG", "custom"}}) {
            tierViewer(tier[0], v, tier[1], ORG);
        }
        customOrgsOf("custom@ORG");
        // 以人为锚的档位：存量也可能写着 ORG——照样按人解析
        tierViewer("self@ORG", v, "self", ORG);
        tierViewer("direct@ORG", d1a, "direct", ORG);
        tierViewer("team@ORG", d1a, "team", ORG);
        tierViewer("direct", d1a, "direct", OWNER);
        tierViewer("team", d1a, "team", OWNER);
        // 独立部门（上面没有大区 / 办事处）：推不出去就只剩自己
        for (String[] tier : new String[][]{{"standalone_region", "region"}, {"standalone_office", "office"},
                {"standalone_region_only", "region_only"}, {"standalone_office_only", "office_only"}}) {
            tierViewer(tier[0], x, tier[1], OWNER);
        }
        // 用户级覆盖角色级：角色上是「仅本人」，个人级配「本大区及以下」
        tierViewer("user_over_role", v, "self", OWNER);
        for (String[] slot : SLOTS) {
            fx.userScope(viewers.get("user_over_role"), slot[0], slot[1], "region", OWNER);
        }
        // 只有默认范围行（模块通配 + 动作通配）、没有任何精确行：新槽跟着默认行走
        long wildcard = fx.user("视角-wildcard_region", v, o1, null);
        viewers.put("wildcard_region", wildcard);
        ItFixtures.Role wildcardRole = fx.role("视角-wildcard_region", "self");
        fx.grantRole(wildcard, wildcardRole);
        fx.roleScope(wildcardRole, "*", "*", "region", OWNER);

        // 汇报链（视角账号要先建好）
        uT7 = fx.user("直接下级", v, o1, viewers.get("direct"));
        uT1 = fx.user("汇报链1", v, o1, viewers.get("team"));
        uT2 = fx.user("汇报链2", v, o1, uT1);
        uT3 = fx.user("汇报链3", v, o1, uT2);
        uT4 = fx.user("汇报链4", v, o1, uT3);
        uT5 = fx.user("汇报链5", v, o1, uT4);
        fx.user("汇报链6", v, o1, uT5);
        uT8 = fx.user("带ORG的直接下级", v, o1, viewers.get("direct@ORG"));
        uT9 = fx.user("带ORG的汇报链1", v, o1, viewers.get("team@ORG"));
        uT10 = fx.user("带ORG的汇报链2", v, o1, uT9);
        uT11 = fx.user("带ORG的汇报链3", v, o1, uT10);
    }

    // ==================== 档位层 ====================

    /** 五个新槽 × 全部场景：档里有哪些人，与按档位定义手写的期望一致 */
    @Test
    void everyNewSlotPutsTheSamePeopleInTheSameTierAsTheTierDefinitionSays() {
        OrgScopeResolver resolver = applicationContext.getBean(OrgScopeResolver.class);
        List<String> mismatches = new ArrayList<>();
        for (String[] slot : SLOTS) {
            for (String key : viewers.keySet()) {
                List<Long> actual = asUser(viewers.get(key), () ->
                        resolver.resolveModuleUsers(SecurityUtils.getCurrentUser(), slot[0], slot[1]));
                Set<Long> expected = expectedPeople(key);
                if (!samePeople(expected, actual)) {
                    mismatches.add(slot[0] + "×" + slot[1] + " / " + key + "：应为 " + describe(expected) + "，实际 " + describe(actual));
                }
            }
        }
        assertTrue(mismatches.isEmpty(), () -> "新档位槽的按人范围与期望不一致（共 " + mismatches.size() + " 处）：\n"
                + String.join("\n", mismatches));
        // 这条用例不是空的：五个槽都算过，场景数也对得上（9 种按人锚的档 + 7 种按组织的档 + 3 个存量写成按组织的人档
        // + 直接下级 / 下级链 + 4 个独立部门 + 用户级覆盖 + 只有默认范围行）
        assertEquals(27, viewers.size(), "场景数");
    }

    /** 用户管理还要按部门判（新增用户、调动）：带部门的档给部门集合，按人的档没有部门维度 */
    @Test
    void userManageSlot_resolvesDepartmentsForDeptBasedTiers_andHasNoDepartmentsForPeopleTiers() {
        OrgScopeResolver resolver = applicationContext.getBean(OrgScopeResolver.class);
        List<String> mismatches = new ArrayList<>();
        for (String key : viewers.keySet()) {
            ScopeDecision decision = asUser(viewers.get(key), () ->
                    UserManageScope.deptScope(resolver, SecurityUtils.getCurrentUser()));
            String actual = decision.getVisibleDeptIds() == null ? "ALL" : new TreeSet<>(decision.getVisibleDeptIds()).toString();
            String expected = expectedDepartments(key);
            if (!expected.equals(actual)) {
                mismatches.add(key + "：部门范围应为 " + expected + "，实际 " + actual);
            }
        }
        assertTrue(mismatches.isEmpty(), () -> "「用户管理」档的部门范围与期望不一致：\n" + String.join("\n", mismatches));
    }

    // ==================== 接口层：注册日 / 最近开票日 ====================

    /** 客户编辑 = 本大区及以下；注册日 = 本办事处及以下；最近开票日 = 仅本人 */
    @Test
    void dates_followTheirOwnTiers_notTheCustomerEditTier() throws Exception {
        long actor = actorAt(v, "日期-经办", VIEW, EDIT, DATE, INVOICE_DATE);
        ItFixtures.Role role = actorRoles.get(actor);
        fx.roleScope(role, "customer", "edit", "region", OWNER);
        fx.roleScope(role, "customer", "date_edit", "office", OWNER);
        fx.roleScope(role, "customer", "invoice_date_edit", "self", OWNER);
        long own = fx.customer("日期-自己的", actor, v, o1, r1);
        long inOffice = fx.customer("日期-办事处内别人的", uD2, d2, o1, r1);
        long inRegionOnly = fx.customer("日期-大区内办事处外的", uD3, d3, o2, r1);

        // 客户能编辑（本大区及以下）≠ 两个日期能改（各按各的档）
        assertBusinessError(call(actor, json(put(CUSTOMERS + "/" + inRegionOnly), Map.of("registerDate", "2026-05-20"))),
                403, 403, "DATA_SCOPE_DENIED", "该客户不在你的「注册日·修改」数据范围内", "大区内、办事处外的客户改注册日");
        assertBusinessError(call(actor, json(put(CUSTOMERS + "/" + inOffice), Map.of("lastInvoiceDate", "2026-06-01"))),
                403, 403, "DATA_SCOPE_DENIED", "该客户不在你的「最近开票日·修改」数据范围内", "办事处内别人的客户改最近开票日");
        assertEquals(count("SELECT COUNT(*) FROM biz_customer WHERE id = ? AND register_date IS NOT NULL", inRegionOnly), 0L,
                "被拒的注册日没有落库");

        assertOk(call(actor, json(put(CUSTOMERS + "/" + inOffice), Map.of("registerDate", "2026-05-20"))), "办事处内的客户改注册日");
        assertEquals("2026-05-20", String.valueOf(registerDateOf(inOffice)), "注册日落库");
        assertOk(call(actor, json(put(CUSTOMERS + "/" + own), Map.of("lastInvoiceDate", "2026-06-01"))), "自己的客户改最近开票日");
        assertEquals("2026-06-01", String.valueOf(invoiceDateOf(own)), "最近开票日落库");
        trail(inOffice);
        trail(own);

        // 两个日期一起改：注册日在档里、最近开票日不在 → 整次拒绝，注册日也不落库
        assertBusinessError(call(actor, json(put(CUSTOMERS + "/" + inOffice),
                        Map.of("registerDate", "2026-07-01", "lastInvoiceDate", "2026-07-01"))),
                403, 403, "DATA_SCOPE_DENIED", "该客户不在你的「最近开票日·修改」数据范围内", "两个日期一起改、其中一个不在档里");
        assertEquals("2026-05-20", String.valueOf(registerDateOf(inOffice)), "整次被拒：注册日还是上一次改成的值");

        // 没改日期、只改别的字段：不看日期的档（大区内办事处外的客户照样能改备注）
        assertOk(call(actor, json(put(CUSTOMERS + "/" + inRegionOnly), Map.of("remark", realNamePrefix() + "只改备注"))), "只改备注");
        assertEquals(realNamePrefix() + "只改备注",
                appJdbc.queryForObject("SELECT remark FROM biz_customer WHERE id = ?", String.class, inRegionOnly), "备注落库");
        trail(inRegionOnly);
    }

    /** 没有日期码的人：提示语点出要哪个权限（不再点角色名） */
    @Test
    void dates_withoutTheCode_theMessageNamesThePermission() throws Exception {
        long actor = actorAt(v, "日期-无码", VIEW, EDIT);
        long own = fx.customer("日期-无码-自己的", actor, v, o1, r1);

        assertBusinessError(call(actor, json(put(CUSTOMERS + "/" + own), Map.of("registerDate", "2026-05-20"))),
                400, 400, "FIELD_PERM_REQUIRED", "注册日录入后，只有被授予「修改客户保护日期」权限的人可以修改", "没有注册日码");
        assertBusinessError(call(actor, json(put(CUSTOMERS + "/" + own), Map.of("lastInvoiceDate", "2026-06-01"))),
                400, 400, "FIELD_PERM_REQUIRED", "最近开票日由开票记录自动推导，只有被授予「最近开票日编辑」权限的人可以修改", "没有最近开票日码");
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_customer WHERE id = ? AND register_date IS NOT NULL", own), "没有落库");
    }

    // ==================== 接口层：客户导入 ====================

    /** 导入人的「客户导入」档 = 自定义组织（只有部门二）：指定的负责人要在档里，不在这一行失败；不写负责人归自己。
     *  导入人挂在公司根部门：客户编号按大区编码生成，夹具部门的编码太长，会超出编号列的宽度（和生产数据无关的夹具限制） */
    @Test
    void import_namedOwnerMustBeInsideTheImportersImportTier() throws Exception {
        long actor = actorAt(company, "导入-经办", VIEW, IMPORT);
        fx.roleScope(actorRoles.get(actor), "customer", "import", "custom", OWNER);
        fx.customOrg(actorRoles.get(actor), d2, false);
        // 被指定的人要有客户查看权限，否则那一行会因为别的原因失败
        grantViewTo(uD2, "部门二负责人");
        grantViewTo(uD3, "部门三负责人");
        String inside = realNamePrefix() + "导入-办事处内的";
        String outside = realNamePrefix() + "导入-办事处外的";
        String blank = realNamePrefix() + "导入-不写负责人";

        JsonNode result = data(call(actor, multipart(CUSTOMERS + "/import").file(new MockMultipartFile("file", "客户.xlsx",
                "application/octet-stream", importWorkbook(inside, realNameOf(uD2), outside, realNameOf(uD3), blank, null)))), "批量导入");

        // 先把导入建出来的客户登记给收尾再断言：断言失败时它们也删得掉（客户带着指向负责人的外键，不删会挡住删人）
        for (String name : List.of(inside, outside, blank)) {
            for (Long id : appJdbc.queryForList("SELECT id FROM biz_customer WHERE customer_name = ?", Long.class, name)) {
                fx.cleanupLater("biz_customer", id);
                trail(id);
            }
        }

        assertEquals(3, result.path("totalCount").asInt(-1), "总行数");
        assertEquals(2, result.path("successCount").asInt(-1), "成功的行数");
        assertEquals(1, result.path("failCount").asInt(-1), "失败的行数");
        JsonNode failure = result.path("failures").get(0);
        assertEquals(3, failure.path("rowNum").asInt(-1), "失败的是第 3 行（第 1 行是表头）");
        assertEquals(outside, failure.path("customerName").asString(), "失败行的客户名");
        assertTrue(failure.path("reason").asString().contains("负责人不在你的「客户导入」范围内"), () -> "失败原因应点出「客户导入」范围，实际: "
                + failure.path("reason").asString());
        assertTrue(failure.path("reason").asString().contains(realNameOf(uD3)), "失败原因应带上那个负责人的名字");

        long insideId = customerNamed(inside);
        long blankId = customerNamed(blank);
        assertEquals(uD2, ownerIdOf(insideId), "办事处内的负责人：客户归他");
        assertEquals(actor, ownerIdOf(blankId), "不写负责人：客户归导入人");
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_customer WHERE customer_name = ?", outside), "办事处外的那一行没有建客户");
    }

    // ==================== 接口层：用户管理 ====================

    /** 「用户管理」档 = 本人及直接下级：不是任何一种管理员，管得了直接下级、管不了同部门别人、新增不了 */
    @Test
    void userManage_personTier_managesTheDirectReports_only() throws Exception {
        long manager = actorAt(d1a, "管人-直接下级", USER_VIEW, USER_ADD, USER_EDIT, USER_DELETE);
        ItFixtures.Role role = actorRoles.get(manager);
        fx.roleScope(role, "system", "user_manage", "direct", OWNER);
        long report = fx.user("管人-他的直接下级", v, o1, manager);

        assertOk(call(manager, json(put(USERS + "/" + report), userChanges(role.id(), "改过的"))), "管得了直接下级");
        assertEquals(realNamePrefix() + "管人-他的直接下级改过的",
                appJdbc.queryForObject("SELECT real_name FROM sys_user WHERE id = ?", String.class, report), "姓名落库");
        rememberRoles(report);
        assertBusinessError(call(manager, json(put(USERS + "/" + uD1a), userChanges(role.id(), "never"))),
                403, 403, null, "无权操作该用户：该用户不在你的「用户管理」范围内", "同部门、但不是直接下级的人");
        assertBusinessError(call(manager, json(post(USERS), newUser(role.id(), "never"))),
                403, 403, null, "无权新增用户：你的「用户管理」范围是按人划的，没有部门维度", "按人划的档新增不了用户");
        assertEquals(0L, count("SELECT COUNT(*) FROM sys_user WHERE username = ?",
                newUser(role.id(), "never").get("username")), "被拒的新建没有写进库");
    }

    // ==================== 接口层：激励排行 ====================

    /** 两个人都有「激励排行查看」码，档不同：一个本办事处及以下、一个仅本人——榜单各按各的档 */
    @Test
    void rank_followsTheRankViewTier() throws Exception {
        long officeViewer = actorAt(v, "排行-本办事处", RANK);
        fx.roleScope(actorRoles.get(officeViewer), "incentive", "rank_view", "office", OWNER);
        long selfViewer = actorAt(v, "排行-仅本人", RANK);
        fx.roleScope(actorRoles.get(selfViewer), "incentive", "rank_view", "self", OWNER);
        long category = fx.incentiveCategory("排行-分类");
        fx.incentiveRecord(uD2, category, null, RANK_PERIOD, ItFixtures.IncentiveSlots.NONE, 5);
        fx.incentiveRecord(uD3, category, null, RANK_PERIOD, ItFixtures.IncentiveSlots.NONE, 3);

        Set<Long> officeBoard = scoreboardUsers(officeViewer);
        Set<Long> selfBoard = scoreboardUsers(selfViewer);

        assertTrue(officeBoard.contains(uD2), () -> "本办事处及以下：办事处一里的人应在榜上，实际 " + officeBoard);
        assertFalse(officeBoard.contains(uD3), () -> "本办事处及以下：办事处二里的人不应在榜上，实际 " + officeBoard);
        assertFalse(selfBoard.contains(uD2) || selfBoard.contains(uD3), () -> "仅本人：别人的记录都不应在榜上，实际 " + selfBoard);
    }

    // ==================== 夹具 ====================

    private long person(String name, long deptId) {
        return fx.user(name, deptId, officeOf(deptId), null);
    }

    /** 部门所在的办事处（人员的 office_id） */
    private Long officeOf(long deptId) {
        if (List.of(o1, d1, d2, d1a, v, w).contains(deptId)) {
            return o1;
        }
        if (deptId == o2 || deptId == d3) {
            return o2;
        }
        if (deptId == o3 || deptId == d4) {
            return o3;
        }
        return null;
    }

    /** 建视角账号：一个人 + 一个角色，角色上五个新档位槽各配这一档、这一锚点 */
    private void tierViewer(String key, long deptId, String level, String anchor) {
        long userId = person("视角-" + key, deptId);
        viewers.put(key, userId);
        ItFixtures.Role role = fx.role("视角-" + key, "self");
        fx.grantRole(userId, role);
        for (String[] slot : SLOTS) {
            fx.roleScope(role, slot[0], slot[1], level, anchor);
        }
        viewerRoles.put(key, role);
    }

    private void customOrgsOf(String key) {
        fx.customOrg(viewerRoles.get(key), d2, false);
        fx.customOrg(viewerRoles.get(key), r2, true);
    }

    /** 接口层用的操作人：挂在 deptId，角色带这几个权限码。返回账号编号；角色记在 {@link #actorRoles} */
    private final Map<Long, ItFixtures.Role> actorRoles = new HashMap<>();

    private long actorAt(long deptId, String name, String... permissions) {
        long userId = person(name, deptId);
        ItFixtures.Role role = fx.role(name, "self");
        for (String permission : permissions) {
            fx.grantPermission(role, permission);
        }
        fx.grantRole(userId, role);
        actorRoles.put(userId, role);
        return userId;
    }

    private void grantViewTo(long userId, String name) {
        ItFixtures.Role role = fx.role(name + "-有客户查看", "self");
        fx.grantPermission(role, VIEW);
        fx.grantRole(userId, role);
    }

    private String realNamePrefix() {
        return "IT夹具-" + fx.tag() + "-";
    }

    private String realNameOf(long userId) {
        return appJdbc.queryForObject("SELECT real_name FROM sys_user WHERE id = ?", String.class, userId);
    }

    /** 一段编辑人员的请求体：只放编辑会落的列，角色还是操作人自己的那一个（授出去的角色不能超过自己有的） */
    private Map<String, Object> userChanges(long roleId, String mark) {
        Map<String, Object> body = new HashMap<>();
        body.put("realName", realNamePrefix() + "管人-他的直接下级" + mark);
        body.put("phone", "13900000001");
        body.put("roleIds", List.of(roleId));
        body.put("status", 1);
        return body;
    }

    private Map<String, Object> newUser(long roleId, String mark) {
        Map<String, Object> body = new HashMap<>();
        body.put("username", "it-" + fx.tag() + "-u-never-" + mark);
        body.put("realName", realNamePrefix() + "想建的人-" + mark);
        body.put("phone", "13900000000");
        body.put("deptId", d1a);
        body.put("orgId", d1a);
        body.put("roleIds", List.of(roleId));
        body.put("status", 1);
        return body;
    }

    /** 一份导入文件：每两参一行（客户名, 负责人姓名；姓名可为空） */
    private byte[] importWorkbook(String... rows) {
        List<CustomerImportDTO> list = new ArrayList<>();
        for (int i = 0; i < rows.length; i += 2) {
            CustomerImportDTO row = new CustomerImportDTO();
            row.setCustomerName(rows[i]);
            row.setOwnerName(rows[i + 1]);
            row.setIndustry("冶金");
            list.add(row);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        EasyExcelFactory.write(out).head(CustomerImportDTO.class).sheet("客户列表").doWrite(list);
        return out.toByteArray();
    }

    /** 带令牌取一次激励榜单，返回榜上的人 */
    private Set<Long> scoreboardUsers(long userId) throws Exception {
        JsonNode board = data(call(userId, get("/api/incentive/scoreboard").param("period", RANK_PERIOD)), "激励榜单");
        Set<Long> users = new TreeSet<>();
        for (JsonNode item : board) {
            users.add(item.path("userId").asLong());
        }
        return users;
    }

    /** 这个人当前的角色绑定行（编辑会整批换掉，换完要重新登记） */
    private void rememberRoles(long userId) {
        for (Long rowId : appJdbc.queryForList("SELECT id FROM sys_user_role WHERE user_id = ?", Long.class, userId)) {
            fx.cleanupLater("sys_user_role", rowId);
        }
    }

    /** 这个客户名下应用替用例写的行都登记给收尾 */
    private void trail(long customerId) {
        for (String table : UNDER_CUSTOMER) {
            for (Long id : appJdbc.queryForList("SELECT id FROM " + table + " WHERE customer_id = ?", Long.class, customerId)) {
                fx.cleanupLater(table, id);
            }
        }
    }

    private long customerNamed(String name) {
        return appJdbc.queryForObject("SELECT id FROM biz_customer WHERE customer_name = ?", Long.class, name);
    }

    private long ownerIdOf(long customerId) {
        return appJdbc.queryForObject("SELECT owner_id FROM biz_customer WHERE id = ?", Long.class, customerId);
    }

    /** 库里的注册日 / 最近开票日（没有就是空串） */
    private Object registerDateOf(long customerId) {
        return appJdbc.queryForObject("SELECT register_date FROM biz_customer WHERE id = ?", java.sql.Date.class, customerId);
    }

    private Object invoiceDateOf(long customerId) {
        return appJdbc.queryForObject("SELECT last_invoice_date FROM biz_customer WHERE id = ?", java.sql.Date.class, customerId);
    }

    /** 响应里的 data（先断言成功） */
    private JsonNode data(Reply reply, String what) {
        return assertOk(reply, what).path("data");
    }

    // ==================== 期望 ====================

    /** 这个部门里在用的夹具人员 */
    private Set<Long> peopleIn(long deptId) {
        return new TreeSet<>(appJdbc.queryForList(
                "SELECT id FROM sys_user WHERE dept_id = ? AND deleted = 0 AND status = 1", Long.class, deptId));
    }

    @SafeVarargs
    private static Set<Long> union(Set<Long>... sets) {
        Set<Long> out = new TreeSet<>();
        for (Set<Long> set : sets) {
            out.addAll(set);
        }
        return out;
    }

    private static Set<Long> ids(long... userIds) {
        Set<Long> out = new TreeSet<>();
        for (long userId : userIds) {
            out.add(userId);
        }
        return out;
    }

    private Set<Long> officeOnePeople() {
        return union(peopleIn(o1), peopleIn(d1), peopleIn(d2), peopleIn(d1a), peopleIn(v), peopleIn(w));
    }

    /** 大区一整棵子树里在用的人 */
    private Set<Long> regionOnePeople() {
        return union(officeOnePeople(), peopleIn(r1), peopleIn(o2), peopleIn(d3));
    }

    /**
     * 按档位的定义手写的期望（null = 全公司，不限人）：
     * 仅本人 = 自己；直接下级 = 自己 + 直接汇报给自己的人；下级链 = 自己 + 五层以内；
     * 本部门 = 这个部门里在用的人；本部门及以下 = 再加下级部门；本办事处（及以下）= 办事处这一级（整棵子树）；
     * 自定义组织 = 勾的组织（勾了含下级的再展开）；独立部门没有大区 / 办事处，推不出去只剩自己。
     */
    private Set<Long> expectedPeople(String key) {
        long me = viewers.get(key);
        return switch (key) {
            case "self", "self@ORG", "standalone_region", "standalone_office", "standalone_region_only", "standalone_office_only" -> Set.of(me);
            case "direct" -> ids(me, uT7);
            case "direct@ORG" -> ids(me, uT8);
            case "team" -> ids(me, uT1, uT2, uT3, uT4, uT5);
            case "team@ORG" -> ids(me, uT9, uT10, uT11);
            case "org", "org@ORG" -> peopleIn(v);
            case "dept", "dept@ORG" -> union(peopleIn(v), peopleIn(w));
            case "office_only", "office_only@ORG" -> ids(uO1, me);
            case "office", "office@ORG" -> officeOnePeople();
            case "region_only", "region_only@ORG" -> ids(uR1, me);
            case "region", "region@ORG", "wildcard_region", "user_over_role" -> regionOnePeople();
            case "custom", "custom@ORG" -> union(peopleIn(d2), peopleIn(r2), peopleIn(o3), peopleIn(d4), Set.of(me));
            case "all" -> null;
            default -> throw new IllegalArgumentException("没有为场景写按人范围的期望: " + key);
        };
    }

    /** 「用户管理」按部门判时的期望（"ALL" = 全公司；"[]" = 这个档没有部门维度） */
    private String expectedDepartments(String key) {
        return switch (key) {
            case "all" -> "ALL";
            case "org", "org@ORG" -> sorted(List.of(v));
            case "dept", "dept@ORG" -> sorted(List.of(v, w));
            case "office_only", "office_only@ORG" -> sorted(List.of(o1));
            case "office", "office@ORG" -> sorted(List.of(o1, d1, d2, d1a, v, w));
            case "region_only", "region_only@ORG" -> sorted(List.of(r1));
            case "region", "region@ORG", "wildcard_region", "user_over_role" -> sorted(List.of(r1, o1, d1, d2, d1a, v, w, o2, d3));
            case "custom", "custom@ORG" -> sorted(List.of(d2, r2, o3, d4));
            default -> "[]";   // 以人为锚的档、独立部门推不出去的档
        };
    }

    private static String sorted(List<Long> deptIds) {
        return new TreeSet<>(deptIds).toString();
    }

    private static boolean samePeople(Set<Long> expected, List<Long> actual) {
        if (expected == null) {
            return actual == null;
        }
        return actual != null && new TreeSet<>(actual).equals(expected);
    }

    private static String describe(Set<Long> userIds) {
        return userIds == null ? "ALL" : new TreeSet<>(userIds).toString();
    }

    private static String describe(List<Long> userIds) {
        return userIds == null ? "ALL" : new TreeSet<>(userIds).toString();
    }
}
