package com.aigicrm.it;

import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.common.util.ImportGuard;
import com.aigicrm.module.customer.controller.CustomerController;
import com.aigicrm.module.customer.dto.CustomerImportDTO;
import com.aigicrm.module.customer.entity.BizContact;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.customer.service.CustomerEventService;
import com.aigicrm.module.customer.service.CustomerListFilter;
import com.aigicrm.module.customer.service.CustomerService;
import cn.idev.excel.FastExcel;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 客户控制器三十八个接口在完整环境里端到端的行为（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批，清控制器之前先钉）。
 * 应用整个启动、连真库，动作守卫、操作日志切面、字段过滤器都在场。搬之前写，搬之后原样跑、一个字不改。
 *
 * <p>钉的东西：登记；读 = 以同一个人的身份直接问服务得到的；写 = 请求体里填了的字段逐列落库、操作日志多一行、
 * 被动作守卫拦下时 403 且动作没执行；没有权限码 403；字段规则把「地址」去掉。</p>
 *
 * <p>这个控制器自己的几处高风险：列表条件（逗号串去重、截断、容错）、组合提交的幂等（同一个键再提交拿回同一个编号、不重复建客）、
 * 释放客户前的检查、阶段金额的三条权限通道、没有财务码 / 联系人码时发出去的是空的、导出留痕。</p>
 *
 * <p>账号的数据范围都是「只看自己」，所以「别人」读不了被测的这些客户；分享、范围的口径由各自的用例管，这里不重复。</p>
 *
 * <p>既有行为、钉的是现状（要改的话另起变更单）：归档 / 恢复 / 释放的方法名不带守卫认的前缀，配了「禁止新建 / 编辑 / 删除」也拦不住它们。</p>
 *
 * <p>夹具：客户经夹具直接放进库里；经接口建出来的客户和它名下的东西（日志、生命线、指标、分享、回收站、公海行）用例里登记给收尾。</p>
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CustomerControllerFullEnvIT extends AbstractControllerFullEnvIT {

    private static final String BASE = "/api/customer";
    private static final String VIEW = "customer:view";
    private static final String EDIT = "customer:edit";
    private static final String ADD = "customer:add";
    private static final String DELETE = "customer:delete";
    private static final String EXPORT = "customer:export";
    private static final String IMPORT = "customer:import";
    private static final String CONTACT = "contact:view";
    private static final String FINANCE = "finance:view";
    private static final String MODULE = "客户";
    /** 被隐藏的字段 */
    private static final String HIDDEN = "address";
    /** 动作守卫认的实体名：控制器类名去掉 Controller、首字母小写 */
    private static final String GUARD_ENTITY = "customer";
    private static final String XLSX_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final LocalDate BOOKED_ON = LocalDate.of(2026, 1, 1);
    /** 客户名下这几张表带着指向客户的外键（或逻辑上属于它），收尾时要排在客户前面删。
     *  到期提醒也是应用替用例生成的（客户日期一变它就跟着生成），带着指向客户的外键 */
    private static final List<String> UNDER_CUSTOMER = List.of("biz_customer_log", "biz_customer_event", "biz_customer_share",
            "biz_customer_indicator", "biz_contact", "biz_invoice", "biz_payment", "biz_customer_stage_amount", "biz_reminder");

    private long owner;
    private long adder;
    private long editor;
    private long viewer;
    private long financer;
    private long financeEditor;
    private long retiredFinancer;
    private long stranger;
    private long colleague;
    private long secondColleague;
    private long outsider;
    private long denied;
    private long ruleBound;

    private long mine;
    private long theirs;
    private long plain;
    private long noPool;
    private long toRelease;
    private long withReason;
    private long denieds;
    private long hiddenFrom;
    private long financeOwn;
    private long fullEdit;
    /** 有公海池的那个办事处（释放用例和归档用例共用） */
    private long poolOffice;
    /** 【CUSTOMER-LOG-TASK-TX-DELTA-20261216】写日志带任务的两个人和他们的客户 */
    private long taskMaker;
    private long logOnly;
    private long taskCustomer;
    private long logOnlyCustomer;
    /** 【TEST-GAP-PC-DEFECTS-DELTA-20261216】只读账号自己名下的客户 */
    private long viewerOwn;

    @BeforeAll
    void seed() {
        owner = userWith("客户-负责人", VIEW, EDIT, ADD, DELETE, EXPORT, IMPORT, CONTACT, FINANCE);
        adder = userWith("客户-只能新建", VIEW, ADD);
        editor = userWith("客户-编辑", VIEW, EDIT, ADD);
        viewer = userWith("客户-只读", VIEW);
        // 【PERM-CODE-TIER-DELTA-20261215】财务主管 = 「开票回款编辑」码 + 这个码自己的档位（全公司）：不是管理员，照样能录别人的客户。
        // 旧的 finance:manage 已废弃（菜单停用、不再是任何入口的通行证）
        financer = fx.user("客户-财务主管", company, null, null);
        ItFixtures.Role financerRole = fx.role("客户-财务主管", "self");
        fx.grantRole(financer, financerRole);
        for (String permission : new String[] {VIEW, FINANCE, "customer:finance:edit"}) {
            fx.grantPermission(financerRole, permission);
        }
        fx.roleScope(financerRole, "customer", "finance_edit", "all", "OWNER");
        financeEditor = userWith("客户-财务编辑", VIEW, FINANCE, "customer:finance:edit");
        // 只持旧码 finance:manage 的人：这个码停用后登录态里已经没有它，等于没有财务编辑的入口
        retiredFinancer = userWith("客户-只持旧财务码", VIEW, FINANCE, "finance:manage");
        stranger = userWith("客户-别人", VIEW, EDIT, ADD, DELETE);
        colleague = userWith("客户-同事", VIEW);
        secondColleague = userWith("客户-第二个同事", VIEW);
        outsider = userWith("客户-无权限");
        denied = userWith("客户-守卫", VIEW, EDIT, ADD, DELETE);
        denyActions(denied, "客户-守卫", GUARD_ENTITY, "create", "edit", "delete");
        ruleBound = userWith("客户-隐藏地址", VIEW);
        bindRule(ruleBound, "客户-隐藏地址", "field_visible", "customer", "{\"hidden\":[\"" + HIDDEN + "\"]}");

        mine = fx.customer("我的", owner, company, null, null);
        fx.customerLog(mine, owner, mark("跟进"));
        fx.customerEvent(mine, "created", "客户建档", owner);
        fx.customerIndicator(mine, 3, 0);
        fx.customerShare(mine, owner, colleague);
        fx.contact(mine, mark("联系人"), "13800000001");
        fx.invoice(mine, BOOKED_ON, mark("发票"), new BigDecimal("12.50"));
        fx.payment(mine, BOOKED_ON, new BigDecimal("5.00"));
        fx.stageAmount(mine, 2026, "H1", new BigDecimal("12.50"), new BigDecimal("5.00"));
        theirs = fx.customer("别人的", stranger, company, null, null);
        fx.invoice(theirs, BOOKED_ON, mark("别人的发票"), new BigDecimal("1.00"));
        fx.contact(theirs, mark("别人的联系人"), "13800000002");
        plain = fx.customer("没业务数据的", owner, company, null, null);
        long noPoolOffice = fx.dept("客户-没池的办事处", company, OrgScopeResolver.TYPE_OFFICE);
        poolOffice = fx.dept("客户-有池的办事处", company, OrgScopeResolver.TYPE_OFFICE);
        noPool = fx.customer("没池", owner, company, noPoolOffice, null);
        fx.seaConfig("释放用", poolOffice);
        toRelease = fx.customer("要释放的", owner, company, poolOffice, null);
        fx.customerShare(toRelease, owner, colleague);
        withReason = fx.customer("带原因释放", owner, company, poolOffice, null);
        denieds = fx.customer("守卫", denied, company, null, null);
        hiddenFrom = fx.customer("隐藏地址", ruleBound, company, null, null);
        appJdbc.update("UPDATE biz_customer SET address = ? WHERE id = ?", mark("地址"), hiddenFrom);
        financeOwn = fx.customer("财务编辑自己的", financeEditor, company, null, null);
        fullEdit = fx.customer("组合编辑", owner, company, null, null);
        fx.customerIndicator(fullEdit, 3, 0);
        // 【CUSTOMER-LOG-TASK-TX-DELTA-20261216 · DEC-AIGICRM-036】写日志带任务要「客户编辑」+「任务管理」两个码；另一个人只有「客户编辑」
        taskMaker = userWith("客户-带任务码", VIEW, EDIT, "task:manage");
        logOnly = userWith("客户-只写日志", VIEW, EDIT);
        taskCustomer = fx.customer("带任务的跟进", taskMaker, company, null, null);
        logOnlyCustomer = fx.customer("只写日志的跟进", logOnly, company, null, null);
        // 【TEST-GAP-PC-DEFECTS-DELTA-20261216】只读账号自己名下的一个客户：验「删客户认的是删除码」时，这个人得先看得到它
        viewerOwn = withIndustry(fx.customer("只读名下的", viewer, company, null, null));
        // 客户统计那个接口只取「行业」「办事处」两列：两列都空的客户会让它报系统异常（既有缺陷，单独有一条用例钉着）。
        // 除了那一条用的，别的夹具客户都给上行业，免得这个缺陷把别的用例带红
        for (long id : List.of(mine, theirs, plain, noPool, toRelease, withReason, denieds, hiddenFrom, financeOwn, fullEdit,
                taskCustomer, logOnlyCustomer)) {
            withIndustry(id);
        }
    }

    // ==================== 登记 ====================

    @Test
    void registeredEndpoints_areExactlyTheRecordedOnes() {
        assertEndpoints(CustomerController.class,
                "DELETE /api/customer/{id}=delete",
                "DELETE /api/customer/{id}/contacts/{contactId}=deleteContact",
                "DELETE /api/customer/{id}/shares/{userId}=removeShare",
                "GET /api/customer/{id}=getById",
                "GET /api/customer/{id}/contacts=getContacts",
                "GET /api/customer/{id}/events=getEvents",
                "GET /api/customer/{id}/indicator=getIndicator",
                "GET /api/customer/{id}/invoices=getInvoices",
                "GET /api/customer/{id}/invoices/summary=getInvoiceSummary",
                "GET /api/customer/{id}/logs=getLogs",
                "GET /api/customer/{id}/payments=getPayments",
                "GET /api/customer/{id}/payments/summary=getPaymentSummary",
                "GET /api/customer/{id}/shares=getShares",
                "GET /api/customer/{id}/stage-amounts=getStageAmounts",
                "GET /api/customer/check-name=checkName",
                "GET /api/customer/export=export",
                "GET /api/customer/group-names=groupNames",
                "GET /api/customer/import/template=downloadTemplate",
                "GET /api/customer/list=page",
                "GET /api/customer/list/counts=listCounts",
                "GET /api/customer/list/counts-by-filter=countsByFilter",
                "GET /api/customer/statistics=statistics",
                "GET /api/customer/users/simple=simpleUserList",
                "POST /api/customer/{id}/archive=archive",
                "POST /api/customer/{id}/contacts=addContact",
                "POST /api/customer/{id}/indicator=saveIndicator",
                "POST /api/customer/{id}/logs=addLog",
                "POST /api/customer/{id}/release=release",
                "POST /api/customer/{id}/restore=restore",
                "POST /api/customer/{id}/shares=addShares",
                "POST /api/customer/{id}/stage-amounts=saveStageAmount",
                "POST /api/customer/add=create",
                "POST /api/customer/full=createFull",
                "POST /api/customer/import=importCustomers",
                "PUT /api/customer/{id}=update",
                "PUT /api/customer/{id}/contacts/{contactId}=updateContact",
                "PUT /api/customer/{id}/full=updateFull",
                "PUT /api/customer/{id}/relationship=saveRelationship");
    }

    // ==================== 读 ====================

    @Test
    void theListSentOut_equalsWhatTheServiceGivesTheSameUser_withAndWithoutFilters() throws Exception {
        Reply unfiltered = call(owner, get(BASE + "/list"));
        assertDataEqualsService(owner, unfiltered, () -> service().pageList(emptyFilter(), 1, 15), "不带条件读客户列表");
        assertTrue(ids(assertOk(unfiltered, "不带条件读客户列表").path("data").path("records")).contains(mine), "第一页里应有自己名下的客户");

        Reply filtered = call(owner, get(BASE + "/list").param("keyword", fx.tag())
                .param("userIds", owner + "," + owner + ",x").param("current", "2").param("size", "2"));
        assertDataEqualsService(owner, filtered, () -> service().pageList(keywordFilter(fx.tag(), List.of(owner)), 2, 2),
                "带条件、翻到第二页");
        assertEquals(2, assertOk(filtered, "带条件、翻到第二页").path("data").path("current").asInt(), "页码是传进去的那个");
        assertTrue(assertOk(filtered, "带条件、翻到第二页").path("data").path("records").size() <= 2, "一页最多两条");
    }

    @Test
    void aUserWithAHiddenFieldRule_getsTheListAndTheDetailWithoutThatField() throws Exception {
        assertFilteredLikeService(ruleBound, call(ruleBound, get(BASE + "/list")), HIDDEN,
                () -> service().pageList(emptyFilter(), 1, 15), "配了隐藏「地址」的人读客户列表");
        assertFilteredLikeService(ruleBound, call(ruleBound, get(BASE + "/" + hiddenFrom)), HIDDEN,
                () -> service().getById(hiddenFrom), "配了隐藏「地址」的人读客户详情");
    }

    @Test
    void countsByFilter_listCounts_groupNames_statistics_andTheUserList_areSentExactlyAsTheServiceGives() throws Exception {
        assertDataEqualsService(owner, call(owner, get(BASE + "/list/counts-by-filter").param("keyword", fx.tag())),
                () -> service().countByDevType(keywordFilter(fx.tag(), List.of())), "各开发类型页签的计数");
        assertDataEqualsService(owner, call(owner, get(BASE + "/list/counts")), () -> service().listScopeCounts(), "各范围的客户数");
        assertDataEqualsService(owner, call(owner, get(BASE + "/group-names")), () -> service().listGroupNames(), "所属集团的候选");
        assertDataEqualsService(owner, call(owner, get(BASE + "/statistics")), () -> service().getStatistics(), "客户统计");
        assertDataEqualsService(owner, call(owner, get(BASE + "/users/simple")), () -> service().getSimpleUserList(), "分享选人用的简易人员列表");
    }

    /**
     * 钉的是现状，不是应该怎样（待定，见运行记录 W11）：客户统计只取「行业」「办事处」两列，
     * 两列都空的客户查出来是一个 null 元素，接口直接报系统异常。PC 客户列表页每次加载都会调它（useCustomerList.js，错误被前端吞掉），
     * 目前没有页面显示这份统计。修掉之后这条用例要改向。
     */
    @Test
    void statistics_todaysOutcomes_areASystemError_asSoonAsOneCustomerHasNeitherIndustryNorOffice() throws Exception {
        assertDataEqualsService(owner, call(owner, get(BASE + "/statistics")), () -> service().getStatistics(), "还没有两列都空的客户");
        long blank = fx.customer("行业办事处都空", owner, company, null, null);

        assertBusinessError(call(owner, get(BASE + "/statistics")), 500, 500, null, "系统异常", "名下多了一个行业、办事处都没填的客户");

        // 把行业补上就恢复了：确认就是它引起的；别的用例再读统计也不受影响
        appJdbc.update("UPDATE biz_customer SET industry = ? WHERE id = ?", "冶金", blank);
        assertDataEqualsService(owner, call(owner, get(BASE + "/statistics")), () -> service().getStatistics(), "补上行业之后");
    }

    @Test
    void theDetailSentOut_isWhatTheServiceGives_andOnlyForCustomersYouMaySee() throws Exception {
        assertDataEqualsService(owner, call(owner, get(BASE + "/" + mine)), () -> service().getById(mine), "读自己的客户");
        assertBusinessError(call(stranger, get(BASE + "/" + mine)), 403, 403, null, "无权查看该客户", "读别人的客户");
        // 既有行为：编号不存在时先过访问校验，那边就拒了（403）；控制器里服务那句「客户不存在或无权访问」的 404 走不到
        assertBusinessError(call(owner, get(BASE + "/" + missingCustomerId())), 403, 403, null, "无权查看该客户", "读不存在的客户");
    }

    @Test
    void theListsUnderACustomer_areWhatTheServiceGives_andOnlyForCustomersYouMaySee() throws Exception {
        assertDataEqualsService(owner, call(owner, get(BASE + "/" + mine + "/logs")), () -> service().getLogs(mine), "跟进日志");
        assertDataEqualsService(owner, call(owner, get(BASE + "/" + mine + "/events")),
                () -> applicationContext.getBean(CustomerEventService.class).listByCustomer(mine), "客户生命线");
        assertDataEqualsService(owner, call(owner, get(BASE + "/" + mine + "/indicator")), () -> service().getIndicator(mine), "客情指标");
        assertDataEqualsService(owner, call(owner, get(BASE + "/" + mine + "/shares")), () -> service().getShares(mine), "分享给谁");

        for (String tail : List.of("/logs", "/events", "/indicator", "/shares")) {
            assertBusinessError(call(stranger, get(BASE + "/" + mine + tail)), 403, 403, null, "无权查看该客户", "别人读" + tail);
        }
    }

    @Test
    void financeReads_needTheFinanceCode_andContactsNeedTheContactCode() throws Exception {
        assertDataEqualsService(owner, call(owner, get(BASE + "/" + mine + "/invoices")), () -> service().getInvoices(mine), "开票记录");
        assertDataEqualsService(owner, call(owner, get(BASE + "/" + mine + "/invoices/summary")), () -> service().getInvoiceSummary(mine), "开票汇总");
        assertDataEqualsService(owner, call(owner, get(BASE + "/" + mine + "/payments")), () -> service().getPayments(mine), "回款记录");
        assertDataEqualsService(owner, call(owner, get(BASE + "/" + mine + "/payments/summary")), () -> service().getPaymentSummary(mine), "回款汇总");
        assertDataEqualsService(owner, call(owner, get(BASE + "/" + mine + "/stage-amounts")),
                () -> service().getStageAmountSummary(mine), "阶段金额");
        assertDataEqualsService(owner, call(owner, get(BASE + "/" + mine + "/contacts")), () -> service().getContacts(mine), "联系人");

        Map<String, Integer> zeros = Map.of("totalCount", 0, "totalAmount", 0);
        assertDataIs(stranger, "/" + theirs + "/invoices", List.of(), "没有财务码：开票记录是空的");
        assertDataIs(stranger, "/" + theirs + "/invoices/summary", zeros, "没有财务码：开票汇总是 0");
        assertDataIs(stranger, "/" + theirs + "/stage-amounts", Map.of("rows", List.of(), "coreType", "", "baseYear", 0,
                "annualInvoiceAmount", 0, "annualPaymentAmount", 0), "没有财务码：阶段金额是空骨架");
        assertDataIs(stranger, "/" + theirs + "/payments", List.of(), "没有财务码：回款记录是空的");
        assertDataIs(stranger, "/" + theirs + "/payments/summary", zeros, "没有财务码：回款汇总是 0");
        assertDataIs(stranger, "/" + theirs + "/contacts", List.of(), "没有联系人码：联系人是空的");
    }

    @Test
    void checkName_tellsWhetherTheNameIsTaken() throws Exception {
        String name = customerNameOf(mine);

        assertTrue(data(call(owner, get(BASE + "/check-name").param("name", name)), "查一个已被占用的名字")
                .path("exists").asBoolean(false), "已被占用的名字");
        assertFalse(data(call(owner, get(BASE + "/check-name").param("name", name).param("excludeId", String.valueOf(mine))),
                "编辑时排除自己").path("exists").asBoolean(true), "编辑时排除自己：不算被占用");
        assertFalse(data(call(owner, get(BASE + "/check-name").param("name", mark("没人用的名字"))), "查一个没人用的名字")
                .path("exists").asBoolean(true), "没人用的名字");
    }

    // ==================== 写：客户 ====================

    @Test
    void create_landsTheGivenFields_forTheOneWhoIsLoggedIn_recordsTheEvent_andIsLogged() throws Exception {
        Map<String, Object> body = newCustomer("新建");
        body.put("ownerId", stranger);   // 请求体里指定别人当负责人：不是管理员，不算
        long logs = logCount(editor);

        long id = created(editor, body);

        BizCustomer expected = new BizCustomer();
        expected.setCustomerName(body.get("customerName").toString());
        expected.setIndustry(body.get("industry").toString());
        expected.setAddress(body.get("address").toString());
        expected.setRemark(body.get("remark").toString());
        expected.setOwnerId(editor);
        expected.setStatus("normal");
        assertRowMatches(BizCustomer.class, id, expected, "新建客户");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_customer_event WHERE customer_id = ? AND event_type = 'created'", id), "建档事件");
        assertEquals(logs + 1, logCount(editor), "新建客户进操作日志");
        assertLatestLog(editor, MODULE, "创建", body.get("customerName").toString(), "新建客户");
    }

    @Test
    void create_withABlankName_orWithATakenName_isRefused_andNothingIsWritten() throws Exception {
        long before = count("SELECT COUNT(*) FROM biz_customer");

        assertBusinessError(call(editor, json(post(BASE + "/add"), Map.of("customerName", "  "))), 400, 400, null, "客户名称不能为空", "名字只有空格");
        assertBusinessError(call(editor, json(post(BASE + "/add"), Map.of())), 400, 400, null, "客户名称不能为空", "没给名字");
        // 查重比的是归一化之后的名字：前后多了空格的同一个名字也算重名
        String taken = mark("客户-已占用");
        created(editor, newCustomer("已占用"));
        assertBusinessError(call(editor, json(post(BASE + "/add"), Map.of("customerName", " " + taken + " "))), 400, 400, null,
                "客户名称已存在", "名字已被占用（前后多了空格也算同一个）");

        assertEquals(before + 1, count("SELECT COUNT(*) FROM biz_customer"), "被拒的那几次没有写库，只有占名字的那一个建出来了");
    }

    @Test
    void create_handsTheServiceTheNameExactlyAsGiven_onlyTheServiceTrimsIt_andTheDuplicateCheckIgnoresCase() throws Exception {
        // 请求体里的名字原样交给服务：落库的展示名只去首尾空格，中间的写法和大小写照旧
        String name = mark("客户-Abc  公司");
        Map<String, Object> body = newCustomer("占位");
        body.put("customerName", "  " + name + "  ");

        long id = created(call(editor, json(post(BASE + "/add"), body)), name);
        assertEquals(name, customerNameOf(id), "首尾空格去掉了，中间的双空格和大小写没动");

        // 查重按归一化之后的名字比：只有大小写不同也算重名
        assertBusinessError(call(editor, json(post(BASE + "/add"), Map.of("customerName", mark("客户-ABC  公司")))), 400, 400, null,
                "客户名称已存在", "只有大小写不同");
    }

    @Test
    void update_landsTheGivenFields_andIsLogged_andOnlyForCustomersYouMayEdit() throws Exception {
        long target = withIndustry(fx.customer("要改的", owner, company, null, null));
        String renamed = mark("客户-改过的名字");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("customerName", renamed);
        body.put("remark", mark("改过的备注"));
        body.put("id", missingCustomerId());   // 编号取路径上的
        long logs = logCount(owner);

        assertOk(call(owner, json(put(BASE + "/" + target), body)), "编辑客户");

        assertEquals(renamed, customerNameOf(target), "名字落库");
        assertEquals(mark("改过的备注"), stringOf("SELECT remark FROM biz_customer WHERE id = ?", target), "备注落库");
        assertEquals(logs + 1, logCount(owner), "编辑客户进操作日志");
        assertLatestLog(owner, MODULE, "编辑", renamed, "编辑客户");
        assertBusinessError(call(stranger, json(put(BASE + "/" + mine), body)), 403, 403, null, "无权编辑该客户", "改别人的客户");
    }

    @Test
    void createFull_savesTheCustomerAndTheIndicatorTogether_andTheSameKeyReplaysTheSameId() throws Exception {
        String key = "it-key-" + fx.tag() + "-0001";
        MvcResult first = perform(owner, json(post(BASE + "/full").header("Idempotency-Key", key), fullBody("组合")));

        long id = created(first, mark("客户-组合"));
        assertNull(first.getResponse().getHeader("Idempotent-Replay"), "第一次不是回放");
        assertEquals(3, relationshipScoreOf(id), "指标和客户一起存了");

        MvcResult again = perform(owner, json(post(BASE + "/full").header("Idempotency-Key", key), fullBody("组合")));
        assertEquals(id, data(replyOf(again), "同一个键再提交").asLong(), "拿回第一次的编号");
        assertEquals("true", again.getResponse().getHeader("Idempotent-Replay"), "响应头说明这是一次回放");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_customer WHERE customer_name = ?", mark("客户-组合")), "没有重复建客");

        assertBusinessError(call(owner, json(post(BASE + "/full"), Map.of("indicator", Map.of("relationshipScore", 1)))), 400, 400, null,
                "缺少客户信息", "没带客户");
        assertBusinessError(call(owner, json(put(BASE + "/" + mine + "/full"), Map.of("indicator", Map.of()))), 400, 400, null,
                "缺少客户信息", "编辑时没带客户");
        assertBusinessError(call(adder, json(post(BASE + "/full"), fullBody("只能新建"))), 403, 403, null,
                "保存客情指标需要客户编辑权限", "没有编辑码的人带指标提交");
        long onlyCustomer = created(call(adder, json(post(BASE + "/full"), Map.of("customer", Map.of("customerName", mark("客户-只建客户"))))),
                mark("客户-只建客户"));
        assertEquals(adder, ownerIdOf(onlyCustomer), "只带客户：新建码就够，客户归提交的人");

        assertOk(call(owner, json(put(BASE + "/" + fullEdit + "/full"), fullBody("改指标"))), "组合提交编辑");
        assertEquals(mark("客户-改指标"), customerNameOf(fullEdit), "编辑时客户也一起存了");
        assertEquals(3, relationshipScoreOf(fullEdit), "编辑时指标也一起存了");
        trail(fullEdit);
    }

    @Test
    void archiveAndRestore_changeTheStatus_andDelete_softDeletesWithARecycleBinRow() throws Exception {
        assertOk(call(owner, post(BASE + "/" + plain + "/archive")), "归档");
        assertEquals("archived", statusOf(plain), "归档后");
        assertOk(call(owner, post(BASE + "/" + plain + "/restore")), "从归档恢复");
        assertEquals("normal", statusOf(plain), "恢复后");

        assertBusinessError(call(stranger, delete(BASE + "/" + plain)), 403, 403, null, "无权删除该客户", "删别人的客户");
        assertOk(call(owner, delete(BASE + "/" + plain)), "删除");
        assertEquals(1L, count("SELECT deleted FROM biz_customer WHERE id = ?", plain), "软删：行还在、打了删除标记");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_recycle_bin WHERE biz_type = 'customer' AND biz_id = ?", plain), "回收站里有一行");
        trail(plain);
    }

    // ==================== 写：客户名下的东西 ====================

    @Test
    void addLog_stampsTheCustomerAndTheWriter_andNeedsContent() throws Exception {
        assertBusinessError(call(owner, json(post(BASE + "/" + mine + "/logs"), Map.of("content", "  "))), 400, 400, null,
                "跟进内容不能为空", "内容只有空格");
        assertBusinessError(call(stranger, json(post(BASE + "/" + mine + "/logs"), Map.of("content", mark("写不进去")))), 403, 403, null,
                "无权编辑该客户", "别人加日志");
        String content = mark("跟进-新加的");

        assertOk(call(owner, json(post(BASE + "/" + mine + "/logs"), Map.of("content", content, "logType", "终端考察"))), "加一条跟进日志");

        assertEquals(1L, count("SELECT COUNT(*) FROM biz_customer_log WHERE customer_id = ? AND user_id = ? AND content = ? AND log_type = ?",
                mine, owner, content, "终端考察"), "日志落在路径上那个客户名下、记录人是登录人");
        trail(mine);
    }

    /**
     * 【CUSTOMER-LOG-TASK-TX-DELTA-20261216 · DEC-AIGICRM-036】写日志带任务：日志和任务同一事务——
     * 成功时两个表各多一行、任务的 source_log_id 就是新日志；计划时间早于今天 → 两个表都不变、提示那句话（日志跟着回滚）；
     * 只有「客户编辑」码的人带任务 → 403、日志不落，不带任务照旧能写。这是真库里第一批任务相关的用例。
     */
    @Test
    void addLog_withATask_writesBothInOneTransaction_orNeither() throws Exception {
        long tasksBefore = count("SELECT COUNT(*) FROM biz_task WHERE customer_id = ?", taskCustomer);
        Map<String, Object> withTask = new LinkedHashMap<>();
        withTask.put("content", mark("带任务的跟进"));
        withTask.put("task", Map.of("title", mark("提交方案"), "dueDate", LocalDate.now().plusDays(3).toString()));

        assertOk(call(taskMaker, json(post(BASE + "/" + taskCustomer + "/logs"), withTask)), "带任务写日志");

        long newLogId = appJdbc.queryForObject("SELECT id FROM biz_customer_log WHERE customer_id = ? AND content = ?",
                Long.class, taskCustomer, mark("带任务的跟进"));
        assertEquals(tasksBefore + 1, count("SELECT COUNT(*) FROM biz_task WHERE customer_id = ?", taskCustomer), "任务多了一行");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_task WHERE customer_id = ? AND source_log_id = ? AND title = ? "
                        + "AND assignee_id = ? AND status = 'pending' AND due_date = ?",
                taskCustomer, newLogId, mark("提交方案"), taskMaker, LocalDate.now().plusDays(3)),
                "任务指着这条日志、责任人没传就是登录人、待处理、计划时间是给的那天");

        // 计划时间早于今天：建任务那道校验不过，日志也一起回滚
        Map<String, Object> yesterday = new LinkedHashMap<>();
        yesterday.put("content", mark("不该落的跟进"));
        yesterday.put("task", Map.of("title", mark("昨天的任务"), "dueDate", LocalDate.now().minusDays(1).toString()));
        assertBusinessError(call(taskMaker, json(post(BASE + "/" + taskCustomer + "/logs"), yesterday)), 400, 400, null,
                "计划时间不能早于今天", "计划时间早于今天");
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_customer_log WHERE customer_id = ? AND content = ?", taskCustomer, mark("不该落的跟进")),
                "日志跟着回滚了，没有单独留下");
        assertEquals(tasksBefore + 1, count("SELECT COUNT(*) FROM biz_task WHERE customer_id = ?", taskCustomer), "任务也没多");

        // 任务标题是空的：同样整单不落
        Map<String, Object> noTitle = new LinkedHashMap<>();
        noTitle.put("content", mark("没标题的跟进"));
        noTitle.put("task", Map.of("title", "  "));
        assertBusinessError(call(taskMaker, json(post(BASE + "/" + taskCustomer + "/logs"), noTitle)), 400, 400, null,
                "任务标题不能为空", "任务没有标题");
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_customer_log WHERE customer_id = ? AND content = ?", taskCustomer, mark("没标题的跟进")),
                "任务标题不合规时日志也没落");

        // 只有「客户编辑」码的人带任务：403、日志不落；不带任务照旧能写
        Map<String, Object> withoutTaskCode = new LinkedHashMap<>();
        withoutTaskCode.put("content", mark("没有任务码"));
        withoutTaskCode.put("task", Map.of("title", mark("建不了的任务")));
        assertBusinessError(call(logOnly, json(post(BASE + "/" + logOnlyCustomer + "/logs"), withoutTaskCode)), 403, 403, "PERM_DENIED",
                "跟进记录带任务需要「任务管理」权限", "没有任务码的人带任务");
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_customer_log WHERE customer_id = ? AND content = ?", logOnlyCustomer, mark("没有任务码")),
                "被拒的那次日志没落");
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_task WHERE customer_id = ?", logOnlyCustomer), "任务也没建");
        assertOk(call(logOnly, json(post(BASE + "/" + logOnlyCustomer + "/logs"), Map.of("content", mark("不带任务")))), "同一个人不带任务照旧能写");

        for (Long id : appJdbc.queryForList("SELECT id FROM biz_task WHERE customer_id = ?", Long.class, taskCustomer)) {
            fx.cleanupLater("biz_task", id);
        }
        trail(taskCustomer);
        trail(logOnlyCustomer);
    }

    @Test
    void saveStageAmount_landsTheRow_throughEachOfTheThreeChannels_andShowsInTheSummary() throws Exception {
        Map<String, Object> firstHalf = Map.of("periodYear", 2026, "periodType", "H2", "invoiceAmount", 20.5, "paymentAmount", 8);

        assertOk(call(owner, json(post(BASE + "/" + mine + "/stage-amounts"), firstHalf)), "负责人（有编辑码和财务查看码）保存");
        assertOk(call(financer, json(post(BASE + "/" + mine + "/stage-amounts"), Map.of("periodYear", 2026, "periodType", "FY", "invoiceAmount", 1))),
                "持开票回款编辑码、档位是全公司的人保存别人的客户");
        assertOk(call(financeEditor, json(post(BASE + "/" + financeOwn + "/stage-amounts"), Map.of("periodYear", 2026, "periodType", "H2", "paymentAmount", 2))),
                "持财务编辑码的人保存自己范围内的客户");
        assertBusinessError(call(financeEditor, json(post(BASE + "/" + mine + "/stage-amounts"), firstHalf)), 403, 403, null,
                "无权编辑该客户", "持财务编辑码的人保存范围外的客户");
        assertDeniedByPermission(call(editor, json(post(BASE + "/" + mine + "/stage-amounts"), firstHalf)), "没有财务码、只有编辑码的人");
        // 【PERM-CODE-TIER-DELTA-20261215】旧的 finance:manage 不再是入口：只持它的人连入口都进不去
        assertDeniedByPermission(call(retiredFinancer, json(post(BASE + "/" + mine + "/stage-amounts"), firstHalf)), "只持已废弃的 finance:manage 的人");

        assertEquals(0, new BigDecimal("20.50").compareTo(amountOf(mine, "H2", "invoice_amount")), "负责人保存的那一行");
        assertEquals(0, new BigDecimal("1.00").compareTo(amountOf(mine, "FY", "invoice_amount")), "财务主管保存的那一行");
        assertEquals(0, new BigDecimal("2.00").compareTo(amountOf(financeOwn, "H2", "payment_amount")), "财务编辑保存的那一行");
        assertDataEqualsService(owner, call(owner, get(BASE + "/" + mine + "/stage-amounts")),
                () -> service().getStageAmountSummary(mine), "阶段金额汇总");
        trail(mine);
        trail(financeOwn);
    }

    @Test
    void indicator_relationship_shares_andContacts_areSavedAsGiven() throws Exception {
        assertOk(call(owner, json(post(BASE + "/" + mine + "/indicator"), Map.of("relationshipScore", 3, "indicator02", 2))), "保存客情指标");
        assertEquals(3, relationshipScoreOf(mine), "客情指标里的关系评分");
        assertOk(call(owner, json(put(BASE + "/" + mine + "/relationship"), Map.of("score", 2))), "关系评分");
        assertEquals(2, relationshipScoreOf(mine), "单独保存的关系评分");
        assertOk(call(owner, json(put(BASE + "/" + mine + "/relationship"), Map.of())), "关系评分：没给就是 0");
        assertEquals(0, relationshipScoreOf(mine), "没给就是 0");
        // 五项指标每项只许 0 到 3：越界的不落库
        assertBusinessError(call(owner, json(post(BASE + "/" + mine + "/indicator"), Map.of("relationshipScore", 3, "indicator02", 4))), 400, 400, null,
                "五项指标分值须在 0-3 之间(每项四档)", "有一项越界");
        assertBusinessError(call(owner, json(put(BASE + "/" + mine + "/relationship"), Map.of("score", 4))), 400, 400, null,
                "客情·商务关系深度分值须在 0-3 之间", "关系评分越界");
        assertOk(call(owner, json(post(BASE + "/" + mine + "/indicator"), Map.of("relationshipScore", 3, "indicator02", 2))), "保存客情指标");
        assertEquals(3, relationshipScoreOf(mine), "客情指标里的关系评分");
        assertDataEqualsService(owner, call(owner, get(BASE + "/" + mine + "/indicator")), () -> service().getIndicator(mine), "读回指标");

        assertOk(call(owner, json(post(BASE + "/" + mine + "/shares"), Map.of("userIds", List.of(secondColleague)))), "分享");
        assertTrue(sharedTo(mine).contains(secondColleague), "分享给第二位同事");
        assertOk(call(owner, delete(BASE + "/" + mine + "/shares/" + secondColleague)), "取消分享");
        assertFalse(sharedTo(mine).contains(secondColleague), "取消之后");

        String contactName = mark("新联系人");
        assertOk(call(owner, json(post(BASE + "/" + mine + "/contacts"), Map.of("name", contactName, "position", mark("职务"),
                "phone", "13800000009", "remark", mark("联系人备注")))), "加联系人");
        long contactId = appJdbc.queryForObject("SELECT id FROM biz_contact WHERE customer_id = ? AND name = ?", Long.class, mine, contactName);
        BizContact expected = new BizContact();
        expected.setCustomerId(mine);
        expected.setName(contactName);
        expected.setPosition(mark("职务"));
        expected.setPhone("13800000009");
        expected.setRemark(mark("联系人备注"));
        assertRowMatches(BizContact.class, contactId, expected, "新建的联系人");
        assertDataEqualsService(owner, call(owner, get(BASE + "/" + mine + "/contacts")), () -> service().getContacts(mine), "读回联系人");

        assertOk(call(owner, json(put(BASE + "/" + mine + "/contacts/" + contactId), Map.of("phone", "13800000010"))), "改联系人");
        assertEquals("13800000010", stringOf("SELECT phone FROM biz_contact WHERE id = ?", contactId), "改过的电话");
        assertOk(call(owner, delete(BASE + "/" + mine + "/contacts/" + contactId)), "删联系人");
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_contact WHERE id = ? AND deleted = 0", contactId), "删掉之后");
        trail(mine);
    }

    // ==================== 释放 ====================

    @Test
    void release_movesTheCustomerIntoTheSea_andRemovesTheShares() throws Exception {
        assertBusinessError(call(owner, json(post(BASE + "/" + noPool + "/release"), Map.of())), 400, 400, null,
                "该客户所属办事处未配置公海池，无法释放", "办事处没有公海池");
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_sea_pool WHERE customer_id = ?", noPool), "被拒的那次没有入池");

        assertOk(call(owner, json(post(BASE + "/" + toRelease + "/release"), Map.of())), "本人释放");
        assertEquals("sea", statusOf(toRelease), "客户进了公海");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_sea_pool WHERE customer_id = ? AND enter_reason = '放弃客户' AND status <> 'claimed'",
                toRelease), "公海里有一行，原因没给就是「放弃客户」");
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_customer_share WHERE customer_id = ?", toRelease), "释放后分享都没了");

        assertOk(call(owner, json(post(BASE + "/" + withReason + "/release"), Map.of("reason", mark("客户主动放弃")))), "带原因释放");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_sea_pool WHERE customer_id = ? AND enter_reason = ?", withReason, mark("客户主动放弃")),
                "带了原因就按给的原因");

        assertBusinessError(call(stranger, json(post(BASE + "/" + toRelease + "/release"), Map.of())), 403, 403, null, "无权编辑该客户",
                "别人释放不了");
        trail(toRelease);
        trail(withReason);
    }

    /**
     * 【SEA-ARCHIVED-REFUSE-DELTA-20261216 · DEC-AIGICRM-030】归档客户不入公海：本人、有池、有编辑码，释放照样被拒，
     * 池表没多行、状态还是归档；恢复之后就能释放（正例）。反过来，进了公海的客户不能归档。
     */
    @Test
    void release_isRefusedForAnArchivedCustomer_untilItIsRestored_andACustomerInTheSeaCannotBeArchived() throws Exception {
        long archived = withIndustry(fx.customer("归档后释放", owner, company, poolOffice, null));
        fx.customerShare(archived, owner, colleague);
        assertOk(call(owner, post(BASE + "/" + archived + "/archive")), "先归档");
        assertEquals("archived", statusOf(archived));

        assertBusinessError(call(owner, json(post(BASE + "/" + archived + "/release"), Map.of())), 400, 400, null,
                "归档客户不入公海，请先恢复", "归档客户释放");
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_sea_pool WHERE customer_id = ?", archived), "被拒的那次没有入池");
        assertEquals("archived", statusOf(archived), "状态还是归档");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_customer_share WHERE customer_id = ?", archived), "被拒的那次没动分享");

        assertOk(call(owner, post(BASE + "/" + archived + "/restore")), "恢复");
        assertOk(call(owner, json(post(BASE + "/" + archived + "/release"), Map.of())), "恢复后释放");
        assertEquals("sea", statusOf(archived), "恢复之后释放就进了公海");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_sea_pool WHERE customer_id = ? AND status <> 'claimed'", archived), "公海里有一行");

        assertBusinessError(call(owner, post(BASE + "/" + archived + "/archive")), 400, 400, null,
                "公海里的客户不能归档，请先捞取", "归档公海里的客户");
        assertEquals("sea", statusOf(archived), "状态没被改成归档");

        trail(archived);
        for (Long id : appJdbc.queryForList("SELECT id FROM biz_sea_pool WHERE customer_id = ?", Long.class, archived)) {
            fx.cleanupLater("biz_sea_pool", id);
        }
    }

    // ==================== 导入、导出 ====================

    @Test
    void import_readsTheFirstSheet_byHeaderNames_andTheTemplateHasSixSheets() throws Exception {
        String name = mark("客户-导入的");
        long logs = logCount(owner);

        JsonNode result = data(call(owner, multipart(BASE + "/import").file(new MockMultipartFile("file", "客户.xlsx",
                "application/octet-stream", importWorkbook(name)))), "批量导入");

        assertEquals(1, result.path("totalCount").asInt(-1), "总行数");
        assertEquals(1, result.path("successCount").asInt(-1), "成功的行数");
        assertEquals(0, result.path("failCount").asInt(-1), "失败的行数");
        long id = customerIdNamed(name);
        assertEquals(owner, ownerIdOf(id), "导入的客户归导入人");
        fx.cleanupLater("biz_customer", id);
        trail(id);
        assertEquals(logs + 1, logCount(owner), "导入进操作日志");

        MvcResult template = perform(owner, get(BASE + "/import/template"));
        assertEquals(XLSX_TYPE, template.getResponse().getContentType(), "下载导入模板：内容类型");
        assertEquals(List.of("客户列表", "联系人", "开票记录", "回款记录", "阶段金额", "填写说明"), sheetNames(template), "模板的六个页签");
    }

    /**
     * 【DEPENDENCY-CI-SCAN-DELTA-20261216】压缩包里带重名条目的文件要被拒、整份不入库、提示说人话。
     * 换成 FastExcel（POI 5.4.1）之前，POI 4.1.2 读到重名条目会取其中的一个继续读（GHSA-gmg8-593g-7mv3）；
     * 5.4.0 起一律当坏文件。这条在换库之前的代码上是红的（当时这种文件照样导入成功）。
     */
    @Test
    void import_rejectsAWorkbookWithDuplicateEntries_andInsertsNothing() throws Exception {
        String name = mark("客户-重名条目");
        byte[] poisoned = ZipPoison.duplicatingFirstEntry(importWorkbook(name));

        Reply reply = call(owner, multipart(BASE + "/import").file(xlsx(poisoned)));

        assertBusinessError(reply, 400, 400, null, ImportGuard.UNREADABLE_MESSAGE, "导入带重名条目的文件");
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_customer WHERE customer_name = ?", name), "整份不入库");
    }

    @Test
    void export_isAnXlsxOfWhatTheListWouldGive_andIsLogged() throws Exception {
        int expected = asUser(owner, () -> service().exportList(keywordFilter(fx.tag(), List.of()))).size();

        MvcResult result = perform(owner, get(BASE + "/export").param("keyword", fx.tag()));

        assertEquals(XLSX_TYPE, result.getResponse().getContentType(), "导出：内容类型");
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(result.getResponse().getContentAsByteArray()))) {
            assertEquals(List.of("客户列表", "联系人", "开票记录", "回款记录", "阶段金额"), names(workbook), "权限齐全：五个页签");
            assertEquals(expected, workbook.getSheetAt(0).getLastRowNum(), "表头之外每个客户一行，和列表能给的一致");
        }
        Map<String, Object> latest = latestLog(owner);
        assertEquals(MODULE, latest.get("module"), "导出留痕：模块");
        assertEquals("导出", latest.get("action"), "导出留痕：动作");
        assertTrue(String.valueOf(latest.get("detail")).startsWith("客户导出；筛选项：keyword；行数：客户列表 " + expected), "导出留痕：详情");
        assertDeniedByPermission(call(editor, get(BASE + "/export")), "没有导出码的人");
    }

    // ==================== 权限码、动作守卫 ====================

    @Test
    void writesNeedTheirCodes() throws Exception {
        assertDeniedByPermission(call(viewer, json(post(BASE + "/add"), newCustomer("只读-新建"))), "只有查看码的人新建客户");
        assertDeniedByPermission(call(viewer, json(put(BASE + "/" + mine), Map.of())), "只有查看码的人编辑客户");
        assertDeniedByPermission(call(viewer, delete(BASE + "/" + mine)), "只有查看码的人删除客户");
        assertDeniedByPermission(call(viewer, post(BASE + "/" + mine + "/archive")), "只有查看码的人归档");
        assertDeniedByPermission(call(viewer, post(BASE + "/" + mine + "/restore")), "只有查看码的人恢复");
        assertDeniedByPermission(call(viewer, json(post(BASE + "/" + mine + "/logs"), Map.of("content", mark("写不进去")))), "只有查看码的人加日志");
        assertDeniedByPermission(call(viewer, json(post(BASE + "/" + mine + "/indicator"), Map.of())), "只有查看码的人保存指标");
        assertDeniedByPermission(call(viewer, json(put(BASE + "/" + mine + "/relationship"), Map.of())), "只有查看码的人打关系评分");
        assertDeniedByPermission(call(viewer, json(post(BASE + "/" + mine + "/shares"), Map.of())), "只有查看码的人分享");
        assertDeniedByPermission(call(viewer, delete(BASE + "/" + mine + "/shares/" + colleague)), "只有查看码的人取消分享");
        assertDeniedByPermission(call(viewer, json(post(BASE + "/" + mine + "/contacts"), Map.of())), "只有查看码的人加联系人");
        assertDeniedByPermission(call(viewer, json(put(BASE + "/" + mine + "/contacts/1"), Map.of())), "只有查看码的人改联系人");
        assertDeniedByPermission(call(viewer, delete(BASE + "/" + mine + "/contacts/1")), "只有查看码的人删联系人");
        assertDeniedByPermission(call(viewer, json(post(BASE + "/" + mine + "/release"), Map.of())), "只有查看码的人释放客户");
        assertDeniedByPermission(call(viewer, json(post(BASE + "/" + mine + "/stage-amounts"),
                Map.of("periodYear", 2026, "periodType", "H1", "invoiceAmount", 1))), "只有查看码的人保存阶段金额");
        assertDeniedByPermission(call(viewer, json(post(BASE + "/full"), fullBody("只读"))), "只有查看码的人组合提交新建");
        assertDeniedByPermission(call(viewer, json(put(BASE + "/" + mine + "/full"), fullBody("只读"))), "只有查看码的人组合提交编辑");
        assertDeniedByPermission(call(viewer, multipart(BASE + "/import").file(xlsx(new byte[]{1}))), "只有查看码的人导入");
        assertDeniedByPermission(call(viewer, get(BASE + "/import/template")), "只有查看码的人下载导入模板");
        assertDeniedByPermission(call(viewer, get(BASE + "/export")), "只有查看码的人导出");
    }

    /**
     * 【TEST-GAP-PC-DEFECTS-DELTA-20261216 · CHK-20261215-04】删客户接口认的是「删除」码、不是「查看」码。
     * 上面那条里的只读账号看不到那个客户，先被数据范围挡住——把接口上的码换成查看码，它照样 403，拦不住。
     * 这里让它删「自己名下、自己看得到」的客户：先断言看得到，再断言删不掉、客户还在。
     */
    @Test
    void deletingNeedsTheDeleteCode_evenOnACustomerTheViewerCanSee() throws Exception {
        assertOk(call(viewer, get(BASE + "/" + viewerOwn)), "只有查看码的人看自己名下的客户");

        assertDeniedByPermission(call(viewer, delete(BASE + "/" + viewerOwn)), "只有查看码的人删除自己名下的客户");
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_recycle_bin WHERE biz_type = 'customer' AND biz_id = ?", viewerOwn),
                "客户没有被删（回收站里没有它）");
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_customer WHERE id = ? AND deleted = 1", viewerOwn), "也没有被标成已删除");
    }

    /**
     * 【TEST-GAP-PC-DEFECTS-DELTA-20261216 · CHK-20261215-04】回款汇总不数作废的。
     * 此前只有一道「数源码里 voided 出现几次」的契约守着——把 SQL 里的 status <> 'voided' 去掉它照样绿。
     * 回款的写接口 2026-10-10 已退役，所以行是直接插的：一笔正常、一笔作废、一笔已删。
     */
    @Test
    void paymentSummary_leavesVoidedAndDeletedPaymentsOut_ofBothTheCountAndTheAmount() throws Exception {
        long customer = withIndustry(fx.customer("回款汇总", owner, company, null, null));
        fx.payment(customer, BOOKED_ON, new BigDecimal("10.00"));
        long voided = fx.payment(customer, BOOKED_ON.plusDays(1), new BigDecimal("999.00"));
        long deleted = fx.payment(customer, BOOKED_ON.plusDays(2), new BigDecimal("777.00"));
        appJdbc.update("UPDATE biz_payment SET status = 'voided' WHERE id = ?", voided);
        appJdbc.update("UPDATE biz_payment SET deleted = 1 WHERE id = ?", deleted);
        trail(customer);

        JsonNode summary = data(call(owner, get(BASE + "/" + customer + "/payments/summary")), "回款汇总");
        assertEquals(1, summary.path("totalCount").asInt(), "笔数：只有正常的那一笔");
        assertEquals(0, new BigDecimal("10.00").compareTo(new BigDecimal(summary.path("totalAmount").asText())),
                "金额：只有正常的那一笔");
    }

    @Test
    void aUserWithoutThePermissionCode_isDeniedOnAllThirtyEightEndpoints() throws Exception {
        List<AbstractMockHttpServletRequestBuilder<?>> requests = List.of(
                get(BASE + "/list"), get(BASE + "/list/counts-by-filter"), get(BASE + "/list/counts"), get(BASE + "/group-names"),
                get(BASE + "/" + mine), json(post(BASE + "/add"), newCustomer("无权限")), json(put(BASE + "/" + mine), Map.of()),
                json(post(BASE + "/full"), fullBody("无权限")), json(put(BASE + "/" + mine + "/full"), fullBody("无权限")),
                post(BASE + "/" + mine + "/archive"), post(BASE + "/" + mine + "/restore"), delete(BASE + "/" + mine),
                get(BASE + "/" + mine + "/logs"), get(BASE + "/" + mine + "/events"), json(post(BASE + "/" + mine + "/logs"), Map.of("content", "x")),
                get(BASE + "/statistics"), get(BASE + "/" + mine + "/invoices"), get(BASE + "/" + mine + "/invoices/summary"),
                get(BASE + "/" + mine + "/stage-amounts"), json(post(BASE + "/" + mine + "/stage-amounts"),
                        Map.of("periodYear", 2026, "periodType", "H1", "invoiceAmount", 1)),
                get(BASE + "/" + mine + "/indicator"), json(post(BASE + "/" + mine + "/indicator"), Map.of()),
                json(put(BASE + "/" + mine + "/relationship"), Map.of()),
                get(BASE + "/" + mine + "/shares"), json(post(BASE + "/" + mine + "/shares"), Map.of()),
                delete(BASE + "/" + mine + "/shares/" + colleague),
                json(post(BASE + "/" + mine + "/release"), Map.of()), get(BASE + "/users/simple"), get(BASE + "/" + mine + "/contacts"),
                json(post(BASE + "/" + mine + "/contacts"), Map.of()), json(put(BASE + "/" + mine + "/contacts/1"), Map.of()),
                delete(BASE + "/" + mine + "/contacts/1"),
                get(BASE + "/" + mine + "/payments"), get(BASE + "/" + mine + "/payments/summary"),
                multipart(BASE + "/import").file(xlsx(new byte[]{1})),
                get(BASE + "/import/template"), get(BASE + "/export"), get(BASE + "/check-name").param("name", "x"));
        assertEquals(38, requests.size(), "清单本身：三十八个接口");

        for (int i = 0; i < requests.size(); i++) {
            assertDeniedByPermission(call(outsider, requests.get(i)), "第 " + (i + 1) + " 个接口");
        }
    }

    @Test
    void aUserWithDenyRules_isStoppedByTheActionGuard_onTheGuardedWrites_andNotOnTheUnprefixedOnes() throws Exception {
        long logs = logCount(denied);

        assertDeniedByGuard(call(denied, json(post(BASE + "/add"), newCustomer("守卫-新建"))), "create", "新建客户");
        assertDeniedByGuard(call(denied, json(put(BASE + "/" + denieds), Map.of("remark", mark("改不动")))), "edit", "编辑客户");
        assertDeniedByGuard(call(denied, delete(BASE + "/" + denieds)), "delete", "删除客户");
        assertDeniedByGuard(call(denied, json(post(BASE + "/" + denieds + "/logs"), Map.of("content", mark("写不进去")))), "create", "加跟进日志");
        // 既有行为（待定，见运行记录 W12）：守卫按方法名的前缀认动作，「保存」开头的这几个都被当成「新建」，
        // 所以只禁了「新建」的规则连「保存客情指标」「保存阶段金额」也一起拦住；只禁「编辑」的规则反而拦不住它们
        assertDeniedByGuard(call(denied, json(post(BASE + "/" + denieds + "/indicator"), Map.of("relationshipScore", 1))), "create", "保存客情指标");
        assertDeniedByGuard(call(denied, json(put(BASE + "/" + denieds + "/relationship"), Map.of("score", 1))), "create", "单独保存关系评分");
        // 「保存阶段金额」同理也是「新建」，但它先要过权限码那一关（财务三通道），这个账号过不了，走不到守卫
        assertDeniedByGuard(call(denied, json(post(BASE + "/" + denieds + "/shares"), Map.of("userIds", List.of(colleague)))), "create", "分享");
        assertDeniedByGuard(call(denied, json(post(BASE + "/" + denieds + "/contacts"), Map.of("name", mark("写不进去")))), "create", "加联系人");
        assertDeniedByGuard(call(denied, json(put(BASE + "/" + denieds + "/contacts/1"), Map.of("name", mark("改不动")))), "edit", "改联系人");
        assertDeniedByGuard(call(denied, json(put(BASE + "/" + denieds + "/full"), fullBody("守卫"))), "edit", "组合提交编辑");
        assertDeniedByGuard(call(denied, delete(BASE + "/" + denieds + "/contacts/1")), "delete", "删联系人");
        assertDeniedByGuard(call(denied, delete(BASE + "/" + denieds + "/shares/" + colleague)), "delete", "取消分享");
        assertEquals(logs, logCount(denied), "被拦下的调用不进操作日志");
        assertEquals(0L, count("SELECT COALESCE(deleted, 0) FROM biz_customer WHERE id = ?", denieds), "动作没有执行");

        // 既有行为（待定）：归档 / 恢复 / 释放的方法名不带守卫认的前缀，这三条禁止规则拦不住它们
        assertOk(call(denied, post(BASE + "/" + denieds + "/archive")), "归档");
        assertEquals("archived", statusOf(denieds), "归档照样执行了");
        assertOk(call(denied, post(BASE + "/" + denieds + "/restore")), "从归档恢复");
        assertEquals("normal", statusOf(denieds), "恢复照样执行了");
        assertBusinessError(call(denied, json(post(BASE + "/" + denieds + "/release"), Map.of())), 400, 400, null,
                "该客户所属办事处未配置公海池，无法释放", "释放：守卫没拦，是走到了后面的业务校验才被拒的");
    }

    // ==================== 辅助 ====================

    /** 给一个夹具客户补上行业：客户统计那个接口见不得「行业、办事处都空」的客户（另有用例钉着这个缺陷），别的用例不要去踩 */
    private long withIndustry(long customerId) {
        appJdbc.update("UPDATE biz_customer SET industry = ? WHERE id = ?", "冶金", customerId);
        return customerId;
    }

    private CustomerService service() {
        return applicationContext.getBean(CustomerService.class);
    }

    /** 名字、备注这类带标记的取值：一次运行里互不重名 */
    private String mark(String what) {
        return "IT夹具-" + fx.tag() + "-" + what;
    }

    /** 一段新建客户的请求体 */
    private Map<String, Object> newCustomer(String what) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("customerName", mark("客户-" + what));
        body.put("industry", "冶金");
        body.put("address", mark("地址-" + what));
        body.put("remark", mark("备注-" + what));
        return body;
    }

    /** 一段组合提交的请求体：客户带名字、行业和备注，指标带关系评分 3（五项指标每项只许 0 到 3） */
    private Map<String, Object> fullBody(String what) {
        return Map.of("customer", Map.of("customerName", mark("客户-" + what), "industry", "冶金", "remark", mark("备注-" + what)),
                "indicator", Map.of("relationshipScore", 3));
    }

    /** 条件全空（空的逗号串解析出来就是空列表） */
    private static CustomerListFilter emptyFilter() {
        return keywordFilter(null, List.of());
    }

    /** 条件里只给关键词和人员编号 */
    private static CustomerListFilter keywordFilter(String keyword, List<Long> userIds) {
        return new CustomerListFilter(keyword, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, userIds, List.of(), null);
    }

    /** 经接口新建客户（断言成功），登记收尾时删它和它名下的东西 */
    private long created(long userId, Map<String, Object> body) throws Exception {
        return created(call(userId, json(post(BASE + "/add"), body)), body.get("customerName").toString());
    }

    /** 同上，响应已经在手上：按响应里的编号登记 */
    private long created(Reply reply, String name) {
        long id = assertOk(reply, "新建客户").path("data").asLong();
        assertEquals(name, customerNameOf(id), "建出来的就是请求体里那个名字的客户");
        fx.cleanupLater("biz_customer", id);
        trail(id);
        return id;
    }

    /** 同上，组合提交的响应（要看响应头，所以手里是整个结果） */
    private long created(MvcResult result, String name) throws Exception {
        return created(replyOf(result), name);
    }

    /** 这个客户名下应用替用例写的行都登记给收尾：它们排在客户前面删（后登记的先删） */
    private void trail(long customerId) {
        for (String table : UNDER_CUSTOMER) {
            for (Long id : appJdbc.queryForList("SELECT id FROM " + table + " WHERE customer_id = ?", Long.class, customerId)) {
                fx.cleanupLater(table, id);
            }
        }
        for (Long id : appJdbc.queryForList("SELECT id FROM biz_recycle_bin WHERE biz_type = 'customer' AND biz_id = ?", Long.class, customerId)) {
            fx.cleanupLater("biz_recycle_bin", id);
        }
        for (Long id : appJdbc.queryForList("SELECT id FROM biz_sea_pool WHERE customer_id = ?", Long.class, customerId)) {
            fx.cleanupLater("biz_sea_pool", id);
        }
    }

    /** 响应里的 data（先断言成功） */
    private JsonNode data(Reply reply, String what) {
        return assertOk(reply, what).path("data");
    }

    private void assertDataIs(long userId, String path, Object expected, String what) throws Exception {
        assertSameJson(treeOf(expected), data(call(userId, get(BASE + path)), what), what);
    }

    /** 整个结果变成 Reply（要看响应头的时候用） */
    private Reply replyOf(MvcResult result) throws Exception {
        return new Reply(applicationContext.getBean(JsonMapper.class), result.getResponse().getStatus(),
                result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private Map<String, Object> latestLog(long userId) {
        return appJdbc.queryForMap("SELECT module, action, detail FROM sys_log WHERE user_id = ? ORDER BY id DESC LIMIT 1", userId);
    }

    private long missingCustomerId() {
        return appJdbc.queryForObject("SELECT COALESCE(MAX(id), 0) + 100000 FROM biz_customer", Long.class);
    }

    private String customerNameOf(long customerId) {
        return stringOf("SELECT customer_name FROM biz_customer WHERE id = ?", customerId);
    }

    private long customerIdNamed(String name) {
        return appJdbc.queryForObject("SELECT id FROM biz_customer WHERE customer_name = ?", Long.class, name);
    }

    private String statusOf(long customerId) {
        return stringOf("SELECT status FROM biz_customer WHERE id = ?", customerId);
    }

    private long ownerIdOf(long customerId) {
        return appJdbc.queryForObject("SELECT owner_id FROM biz_customer WHERE id = ?", Long.class, customerId);
    }

    private int relationshipScoreOf(long customerId) {
        return appJdbc.queryForObject("SELECT relationship_score FROM biz_customer_indicator WHERE customer_id = ?", Integer.class, customerId);
    }

    private List<Long> sharedTo(long customerId) {
        return appJdbc.queryForList("SELECT shared_to_user_id FROM biz_customer_share WHERE customer_id = ?", Long.class, customerId);
    }

    private BigDecimal amountOf(long customerId, String periodType, String column) {
        return appJdbc.queryForObject("SELECT " + column + " FROM biz_customer_stage_amount WHERE customer_id = ? AND period_year = 2026 "
                + "AND period_type = ?", BigDecimal.class, customerId, periodType);
    }

    private String stringOf(String sql, long id) {
        return appJdbc.queryForObject(sql, String.class, id);
    }

    private MockMultipartFile xlsx(byte[] bytes) {
        return new MockMultipartFile("file", "客户.xlsx", "application/octet-stream", bytes);
    }

    /** 一份只有一个客户的导入文件：表头取导入模型上的名字 */
    private byte[] importWorkbook(String customerName) {
        CustomerImportDTO row = new CustomerImportDTO();
        row.setCustomerName(customerName);
        row.setIndustry("冶金");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        FastExcel.write(out).head(CustomerImportDTO.class).sheet("客户列表").doWrite(List.of(row));
        return out.toByteArray();
    }

    private static List<String> names(XSSFWorkbook workbook) {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
            names.add(workbook.getSheetName(i));
        }
        return names;
    }

    private List<String> sheetNames(MvcResult result) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(result.getResponse().getContentAsByteArray()))) {
            return names(workbook);
        }
    }
}
