package com.aigicrm.module.customer.controller;

import cn.idev.excel.FastExcel;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.ControllerHttpSupport;
import com.aigicrm.architecture.dto.ControllerJsonPins;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.common.engine.CustomerAccessService;
import com.aigicrm.common.engine.ExportAuditService;
import com.aigicrm.common.idempotency.IdempotencyService;
import com.aigicrm.module.customer.dto.CustomerExportDetailRows;
import com.aigicrm.module.customer.dto.CustomerImportResult;
import com.aigicrm.module.customer.dto.StageAmountRequest;
import com.aigicrm.module.customer.entity.BizContact;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.customer.entity.BizCustomerEvent;
import com.aigicrm.module.customer.entity.BizCustomerIndicator;
import com.aigicrm.module.customer.entity.BizCustomerLog;
import com.aigicrm.module.customer.entity.BizCustomerShare;
import com.aigicrm.module.customer.entity.BizInvoice;
import com.aigicrm.module.customer.entity.BizPayment;
import com.aigicrm.module.customer.service.CustomerDetailExportService;
import com.aigicrm.module.customer.service.CustomerEventService;
import com.aigicrm.module.customer.service.CustomerListFilter;
import com.aigicrm.module.customer.service.CustomerService;
import com.aigicrm.module.customer.service.FieldPermissionService;
import com.aigicrm.module.sea.service.SeaService;
import com.aigicrm.module.task.entity.BizTask;
import com.aigicrm.security.SecurityUtils;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 客户控制器三十八个接口对外的行为（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批，清控制器之前先钉）。
 * 搬之前，列表 / 详情 / 跟进日志 / 生命线 / 开票 / 回款 / 指标 / 分享 / 联系人这些读接口把实体原样发出去，
 * 新建 / 编辑客户、组合提交、跟进日志、指标、联系人的请求体直接拿实体，释放和导出在控制器里读实体；
 * 搬之后，请求体读成 Request、经门面转成实体，出参经门面转成 Response。这个文件在两种情况下都原样跑、一个字不改。
 *
 * <p>这个控制器高风险的地方：列表条件的组装（二十来个参数、人员 / 办事处编号的逗号串要去重、截断、容错）、
 * 没有财务码 / 联系人码时不问服务、发出去的是空的；组合提交的幂等；释放客户前的那几道检查；导出留痕。都单独钉。</p>
 *
 * <p>「有没有某个权限码」「当前是谁、数据范围是什么」取自 {@link SecurityUtils}，能不能看 / 改 / 删这个客户问的是
 * {@link CustomerAccessService}，这里都用替身给定。完整环境里的那一层另见 {@code CustomerControllerFullEnvIT}。</p>
 */
class CustomerControllerShapeTest {

    private static final String BASE = "/api/customer";
    private static final String XLSX_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final String FULL_BODY = "{\"customer\":{\"customerName\":\"甲公司\"},\"indicator\":{\"relationshipScore\":3}}";

    private final CustomerService customerService = mock(CustomerService.class);
    private final SeaService seaService = mock(SeaService.class);
    private final CustomerAccessService accessService = mock(CustomerAccessService.class);
    private final IdempotencyService idempotencyService = mock(IdempotencyService.class);
    private final CustomerEventService customerEventService = mock(CustomerEventService.class);
    private final CustomerDetailExportService detailExportService = mock(CustomerDetailExportService.class);
    private final ExportAuditService exportAuditService = mock(ExportAuditService.class);
    private final com.aigicrm.module.task.service.TaskService taskService = mock(com.aigicrm.module.task.service.TaskService.class);
    private final MockMvc mockMvc = ControllerHttpSupport.mockMvc(CustomerController.class, Map.of(
            CustomerService.class, customerService, SeaService.class, seaService, CustomerAccessService.class, accessService,
            IdempotencyService.class, idempotencyService, CustomerEventService.class, customerEventService,
            CustomerDetailExportService.class, detailExportService, ExportAuditService.class, exportAuditService,
            com.aigicrm.module.task.service.TaskService.class, taskService));

    // ==================== 读：列表 ====================

    @Test
    void page_withoutParameters_passesAnEmptyFilterAndTheDefaultPaging_andSendsBackTheServicePage() {
        Page<BizCustomer> page = new Page<>(1, 15, 1);
        page.setRecords(List.of(customer(7L)));
        when(customerService.pageList(any(), eq(1), eq(15))).thenReturn(page);
        // 先记下服务给的那一页长什么样：分页对象是原地转的，控制器发完之后里面的记录就已经不是实体了
        JsonNode expected = AppJson.tree(page);

        JsonNode data = ControllerHttpSupport.data(mockMvc, get(BASE + "/list"));

        assertEquals(expected, data, "客户列表应是服务给的那一页");
        assertEquals(filter(null, List.of()), listFilter(1, 15), "不带参数时条件全空");
    }

    @Test
    void page_withEveryParameterGiven_buildsTheFilter_andPassesThePagingThrough() {
        when(customerService.pageList(any(), eq(3), eq(50))).thenReturn(new Page<>(3, 50));

        ControllerHttpSupport.perform(mockMvc, get(BASE + "/list")
                .param("current", "3").param("size", "50")
                .param("keyword", "甲").param("industry", "化工").param("officeId", "11").param("regionId", "12")
                .param("status", "normal").param("ownerId", "13").param("scope", "self").param("devType", "突破开拓")
                .param("groupName", "集团甲").param("deptId", "14").param("protectionStatus", "protecting")
                .param("province", "山西省").param("city", "太原市")
                .param("regDateStart", "2026-01-02").param("regDateEnd", "2026-03-04")
                .param("expDateStart", "2026-05-06").param("expDateEnd", "2026-07-08")
                .param("userIds", "13").param("officeIds", "11").param("ownerName", "负责人甲"));

        assertEquals(new CustomerListFilter("甲", "化工", 11L, 12L, 14L, "normal", 13L, "self", "突破开拓", "集团甲",
                "protecting", "山西省", "太原市", LocalDate.of(2026, 1, 2), LocalDate.of(2026, 3, 4),
                LocalDate.of(2026, 5, 6), LocalDate.of(2026, 7, 8), List.of(13L), List.of(11L), "负责人甲"),
                listFilter(3, 50), "带全部参数时的条件");
    }

    @Test
    void page_csvIds_areDeduplicatedCappedAtTwoHundred_andDirtIsSkipped() {
        StringBuilder ids = new StringBuilder("9, 7,abc,7");
        for (int i = 100; i < 350; i++) {
            ids.append(',').append(i);
        }
        List<Long> expected = new ArrayList<>(List.of(9L, 7L));
        for (int i = 100; i < 298; i++) {
            expected.add((long) i);
        }
        when(customerService.pageList(any(), eq(1), eq(15))).thenReturn(new Page<>(1, 15));

        ControllerHttpSupport.perform(mockMvc, get(BASE + "/list").param("userIds", ids.toString()).param("officeIds", " x ,"));

        CustomerListFilter filter = listFilter(1, 15);
        assertEquals(expected, filter.userIds(), "人员编号：去重、脏值跳过、保序截到 200 个");
        assertEquals(List.of(), filter.officeIds(), "办事处编号：一个能用的都没有时是空列表");
    }

    @Test
    void countsByFilter_buildsTheFilterWithoutTheTab_andSendsBackWhatTheServiceGives() {
        Map<String, Long> counts = Map.of("全部", 3L);
        when(customerService.countByDevType(any())).thenReturn(counts);

        ControllerJsonPins.assertDataIs(counts, mockMvc, get(BASE + "/list/counts-by-filter")
                .param("keyword", "甲").param("devType", "突破开拓").param("userIds", "5"), "各开发类型页签的计数");

        CustomerListFilter filter = ControllerJsonPins.received(CustomerListFilter.class,
                captor -> verify(customerService).countByDevType(captor.capture()));
        assertEquals(filter("甲", List.of(5L)), filter, "页签计数和列表共用条件，但不按开发类型收窄");
        assertNull(filter.devType(), "带了 devType 也不进条件");
    }

    @Test
    void listCounts_groupNames_simpleUserList_andStatistics_areSentExactlyAsTheServiceGivesThem() {
        Map<String, Long> scopeCounts = Map.of("mine", 2L);
        List<String> groups = List.of("集团甲", "集团乙");
        List<Map<String, Object>> users = List.of(Map.of("id", 1, "name", "甲"));
        Map<String, Object> statistics = Map.of("total", 9);
        when(customerService.listScopeCounts()).thenReturn(scopeCounts);
        when(customerService.listGroupNames()).thenReturn(groups);
        when(customerService.getSimpleUserList()).thenReturn(users);
        when(customerService.getStatistics()).thenReturn(statistics);

        ControllerJsonPins.assertDataIs(scopeCounts, mockMvc, get(BASE + "/list/counts"), "各范围的客户数");
        ControllerJsonPins.assertDataIs(groups, mockMvc, get(BASE + "/group-names"), "所属集团的候选");
        ControllerJsonPins.assertDataIs(users, mockMvc, get(BASE + "/users/simple"), "分享选人用的简易人员列表");
        ControllerJsonPins.assertDataIs(statistics, mockMvc, get(BASE + "/statistics"), "客户统计");
    }

    // ==================== 读：单个客户名下的东西 ====================

    @Test
    void theDetail_isSentAsTheServiceGivesIt_afterTheViewCheck() {
        BizCustomer found = customer(7L);
        when(customerService.getById(7L)).thenReturn(found);

        ControllerJsonPins.assertDataIs(found, mockMvc, get(BASE + "/7"), "客户详情");

        verify(accessService).assertCanView(7L);
    }

    @Test
    void theListsUnderACustomer_areSentAsTheServiceGivesThem_afterTheViewCheck() {
        List<BizCustomerLog> logs = List.of(SampleValues.fill(BizCustomerLog.class));
        List<BizCustomerEvent> events = List.of(SampleValues.fill(BizCustomerEvent.class));
        BizCustomerIndicator indicator = SampleValues.fill(BizCustomerIndicator.class);
        List<BizCustomerShare> shares = List.of(SampleValues.fill(BizCustomerShare.class));
        when(customerService.getLogs(7L)).thenReturn(logs);
        when(customerEventService.listByCustomer(7L)).thenReturn(events);
        when(customerService.getIndicator(7L)).thenReturn(indicator);
        when(customerService.getShares(7L)).thenReturn(shares);

        ControllerJsonPins.assertDataIs(logs, mockMvc, get(BASE + "/7/logs"), "跟进日志");
        ControllerJsonPins.assertDataIs(events, mockMvc, get(BASE + "/7/events"), "客户生命线");
        ControllerJsonPins.assertDataIs(indicator, mockMvc, get(BASE + "/7/indicator"), "客情指标");
        ControllerJsonPins.assertDataIs(shares, mockMvc, get(BASE + "/7/shares"), "分享给谁");

        verify(accessService, times(4)).assertCanView(7L);
    }

    @Test
    void financeAndContacts_withTheCodes_areSentAsTheServiceGivesThem() {
        List<BizInvoice> invoices = List.of(SampleValues.fill(BizInvoice.class));
        Map<String, Object> invoiceSummary = Map.of("totalCount", 1, "totalAmount", 12);
        Map<String, Object> stages = Map.of("rows", List.of(), "coreType", "core");
        List<BizPayment> payments = List.of(SampleValues.fill(BizPayment.class));
        Map<String, Object> paymentSummary = Map.of("totalCount", 2, "totalAmount", 30);
        List<BizContact> contacts = List.of(SampleValues.fill(BizContact.class));
        when(customerService.getInvoices(7L)).thenReturn(invoices);
        when(customerService.getInvoiceSummary(7L)).thenReturn(invoiceSummary);
        when(customerService.getStageAmountSummary(7L)).thenReturn(stages);
        when(customerService.getPayments(7L)).thenReturn(payments);
        when(customerService.getPaymentSummary(7L)).thenReturn(paymentSummary);
        when(customerService.getContacts(7L)).thenReturn(contacts);

        try (MockedStatic<SecurityUtils> security = withCodes("finance:view", "contact:view")) {
            ControllerJsonPins.assertDataIs(invoices, mockMvc, get(BASE + "/7/invoices"), "开票记录");
            ControllerJsonPins.assertDataIs(invoiceSummary, mockMvc, get(BASE + "/7/invoices/summary"), "开票汇总");
            ControllerJsonPins.assertDataIs(stages, mockMvc, get(BASE + "/7/stage-amounts"), "阶段金额");
            ControllerJsonPins.assertDataIs(payments, mockMvc, get(BASE + "/7/payments"), "回款记录");
            ControllerJsonPins.assertDataIs(paymentSummary, mockMvc, get(BASE + "/7/payments/summary"), "回款汇总");
            ControllerJsonPins.assertDataIs(contacts, mockMvc, get(BASE + "/7/contacts"), "联系人");
        }
        verify(accessService, times(6)).assertCanView(7L);
    }

    @Test
    void financeAndContacts_withoutTheCodes_doNotAskTheService_andSendTheEmptyShapes() {
        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            ControllerJsonPins.assertDataIs(List.of(), mockMvc, get(BASE + "/7/invoices"), "没有财务码：开票记录是空的");
            ControllerJsonPins.assertDataIs(Map.of("totalCount", 0, "totalAmount", 0), mockMvc, get(BASE + "/7/invoices/summary"),
                    "没有财务码：开票汇总是 0");
            ControllerJsonPins.assertDataIs(Map.of("rows", List.of(), "coreType", "", "baseYear", 0, "annualInvoiceAmount", 0,
                    "annualPaymentAmount", 0), mockMvc, get(BASE + "/7/stage-amounts"), "没有财务码：阶段金额是空骨架");
            ControllerJsonPins.assertDataIs(List.of(), mockMvc, get(BASE + "/7/payments"), "没有财务码：回款记录是空的");
            ControllerJsonPins.assertDataIs(Map.of("totalCount", 0, "totalAmount", 0), mockMvc, get(BASE + "/7/payments/summary"),
                    "没有财务码：回款汇总是 0");
            ControllerJsonPins.assertDataIs(List.of(), mockMvc, get(BASE + "/7/contacts"), "没有联系人码：联系人是空的");
        }

        verify(customerService, never()).getInvoices(anyLong());
        verify(customerService, never()).getInvoiceSummary(anyLong());
        verify(customerService, never()).getStageAmountSummary(anyLong());
        verify(customerService, never()).getPayments(anyLong());
        verify(customerService, never()).getPaymentSummary(anyLong());
        verify(customerService, never()).getContacts(anyLong());
        verify(accessService, times(6)).assertCanView(7L);
    }

    @Test
    void checkName_tellsWhetherTheNameIsTaken_andByWhom() {
        Map<String, Object> taken = Map.of("createdBy", "甲", "createdAt", "2026-01-01");
        when(customerService.existsByName("甲公司", 7L)).thenReturn(false);
        when(customerService.existsByName("乙公司", 7L)).thenReturn(true);
        when(customerService.getDuplicateInfo("乙公司")).thenReturn(java.util.Optional.of(taken));

        ControllerJsonPins.assertDataIs(Map.of("exists", false), mockMvc,
                get(BASE + "/check-name").param("name", "甲公司").param("excludeId", "7"), "没被占用");
        ControllerJsonPins.assertDataIs(Map.of("exists", true, "createdBy", "甲", "createdAt", "2026-01-01"), mockMvc,
                get(BASE + "/check-name").param("name", "乙公司").param("excludeId", "7"), "被占用：带创建人和时间");
    }

    // ==================== 写：客户 ====================

    @Test
    void create_handsTheServiceTheBodyReadStraightIntoTheEntity_andSendsBackItsId() {
        String body = AppJson.text(customer(99L));
        doAnswer(call -> {
            ((BizCustomer) call.getArgument(0)).setId(77L);
            return null;
        }).when(customerService).create(any(BizCustomer.class));

        ControllerJsonPins.assertDataIs(77, ControllerJsonPins.sendJson(mockMvc, post(BASE + "/add"), body), "新建客户的编号");

        // 服务把编号填在它收到的那同一个对象上，所以服务收到的实体带的就是这个编号
        BizCustomer expected = ControllerJsonPins.read(body, BizCustomer.class);
        expected.setId(77L);
        ControllerJsonPins.assertSameJson(expected,
                ControllerJsonPins.received(BizCustomer.class, captor -> verify(customerService).create(captor.capture())),
                "服务应收到和请求体一样的实体");
    }

    @Test
    void create_withABlankOrMissingName_isRejectedBeforeReachingTheService() {
        for (String body : List.of("{\"customerName\":\"  \"}", "{}")) {
            ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, post(BASE + "/add"), body), "客户名称不能为空");
        }

        verifyNoInteractions(customerService);
    }

    @Test
    void update_takesTheIdFromThePath_andEverythingElseFromTheBody_afterTheEditCheck() {
        String body = AppJson.text(customer(99L));
        BizCustomer expected = ControllerJsonPins.read(body, BizCustomer.class);
        expected.setId(42L);

        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, put(BASE + "/42"), body), "编辑客户");

        ControllerJsonPins.assertSameJson(expected,
                ControllerJsonPins.received(BizCustomer.class, captor -> verify(customerService).update(captor.capture())),
                "编号取路径上的，其余取请求体的");
        verify(accessService).assertCanEdit(42L);
    }

    @Test
    void createFull_handsTheCustomerAndTheIndicatorToTheService_andSendsBackTheId_withoutAKeyThereIsNoIdempotency() {
        when(customerService.createWithIndicator(any(BizCustomer.class), any(BizCustomerIndicator.class))).thenReturn(77L);

        MvcResult result = asUser(5L, "self", () -> ControllerJsonPins.sendJson(mockMvc, post(BASE + "/full"), FULL_BODY),
                "customer:edit");
        ControllerJsonPins.assertDataIs(77, result, "组合提交新建");

        BizCustomer customer = ControllerJsonPins.received(BizCustomer.class,
                captor -> verify(customerService).createWithIndicator(captor.capture(), any(BizCustomerIndicator.class)));
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read("{\"customerName\":\"甲公司\"}", BizCustomer.class), customer,
                "客户部分：和请求体里那段读成实体一样");
        verify(idempotencyService, never()).scope(any(), any(), any());
    }

    @Test
    void fullSubmit_withoutACustomer_isRefused() {
        ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, post(BASE + "/full"), "{\"indicator\":{}}"), "缺少客户信息");
        ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, put(BASE + "/42/full"), "{}"), "缺少客户信息");

        verifyNoInteractions(customerService, idempotencyService);
    }

    @Test
    void createFull_withAnIndicator_butWithoutTheEditCode_isRefused() {
        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(BASE + "/full"), FULL_BODY);

            ControllerJsonPins.assertRefused(result, 403, "保存客情指标需要客户编辑权限");
        }

        verifyNoInteractions(customerService, idempotencyService);
    }

    @Test
    void createFull_withoutAnIndicator_needsNoEditCode() {
        when(customerService.createWithIndicator(any(BizCustomer.class), isNull())).thenReturn(78L);

        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {   // 一个权限码都没有
            ControllerJsonPins.assertDataIs(78,
                    ControllerJsonPins.sendJson(mockMvc, post(BASE + "/full"), "{\"customer\":{\"customerName\":\"甲公司\"}}"),
                    "只存客户：指标那一段是空的，不看客户编辑码");
        }
    }

    @Test
    void createFull_withAKey_thatWasUsedBefore_replaysTheFirstResult() {
        when(idempotencyService.isValidKey("k1")).thenReturn(true);
        when(idempotencyService.scope("customer:full", 5L, "k1")).thenReturn("scoped");
        when(idempotencyService.awaitResult("scoped", 0)).thenReturn("77");

        MvcResult result = asUser(5L, "self", () -> ControllerJsonPins.sendJson(mockMvc,
                post(BASE + "/full").header("Idempotency-Key", "k1"), FULL_BODY), "customer:edit");

        ControllerJsonPins.assertDataIs(77, result, "同一个键再提交：拿回第一次的编号");
        assertEquals("true", result.getResponse().getHeader("Idempotent-Replay"), "响应头要说明这是一次回放");
        verifyNoInteractions(customerService);
    }

    @Test
    void createFull_withAKey_theFirstTime_finishesTheKeyWithTheNewId() {
        when(idempotencyService.isValidKey("k1")).thenReturn(true);
        when(idempotencyService.scope("customer:full", 5L, "k1")).thenReturn("scoped");
        when(idempotencyService.tryBegin("scoped")).thenReturn(true);
        when(customerService.createWithIndicator(any(BizCustomer.class), any())).thenReturn(77L);

        MvcResult result = asUser(5L, "self", () -> ControllerJsonPins.sendJson(mockMvc,
                post(BASE + "/full").header("Idempotency-Key", "k1"), FULL_BODY), "customer:edit");

        ControllerJsonPins.assertDataIs(77, result, "第一次提交");
        assertNull(result.getResponse().getHeader("Idempotent-Replay"), "第一次不是回放");
        verify(idempotencyService).finish("scoped", "77");
    }

    @Test
    void createFull_withAKey_whenTheServiceThrows_releasesTheKey() {
        when(idempotencyService.isValidKey("k1")).thenReturn(true);
        when(idempotencyService.scope("customer:full", 5L, "k1")).thenReturn("scoped");
        when(idempotencyService.tryBegin("scoped")).thenReturn(true);
        when(customerService.createWithIndicator(any(BizCustomer.class), any())).thenThrow(new IllegalStateException("库里写不进去"));

        MvcResult result = asUser(5L, "self", () -> ControllerJsonPins.sendJson(mockMvc,
                post(BASE + "/full").header("Idempotency-Key", "k1"), FULL_BODY), "customer:edit");

        assertEquals(500, result.getResponse().getStatus(), "服务抛了异常：原样抛出去");
        verify(idempotencyService).abort("scoped");
        verify(idempotencyService, never()).finish(any(), any());
    }

    @Test
    void updateFull_passesTheIdTheCustomerAndTheIndicatorToTheService_afterTheEditCheck() {
        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, put(BASE + "/42/full"), FULL_BODY), "组合提交编辑");

        ArgumentCaptor<BizCustomer> customer = ArgumentCaptor.forClass(BizCustomer.class);
        ArgumentCaptor<BizCustomerIndicator> indicator = ArgumentCaptor.forClass(BizCustomerIndicator.class);
        verify(customerService).updateWithIndicator(eq(42L), customer.capture(), indicator.capture());
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read("{\"customerName\":\"甲公司\"}", BizCustomer.class), customer.getValue(),
                "客户部分");
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read("{\"relationshipScore\":3}", BizCustomerIndicator.class),
                indicator.getValue(), "指标部分");
        verify(accessService).assertCanEdit(42L);
    }

    @Test
    void archive_restore_andDelete_passTheIdThrough_deleteChecksFirst() {
        ControllerJsonPins.assertEmptySuccess(ControllerHttpSupport.perform(mockMvc, post(BASE + "/7/archive")), "归档");
        ControllerJsonPins.assertEmptySuccess(ControllerHttpSupport.perform(mockMvc, post(BASE + "/7/restore")), "从归档恢复");
        ControllerJsonPins.assertEmptySuccess(ControllerHttpSupport.perform(mockMvc, delete(BASE + "/7")), "删除");

        verify(customerService).archive(7L);
        verify(customerService).restore(7L);
        verify(customerService).delete(7L);
        verify(accessService).assertCanDelete(7L);
    }

    // ==================== 写：客户名下的东西 ====================

    @Test
    void addLog_withABlankOrMissingContent_isRefusedBeforeTheAccessCheck() {
        ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, post(BASE + "/7/logs"), "{\"content\":\"  \"}"), "跟进内容不能为空");
        ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, post(BASE + "/7/logs"), "{}"), "跟进内容不能为空");

        verifyNoInteractions(customerService, accessService);
    }

    @Test
    void addLog_takesTheCustomerFromThePath_andTheRestFromTheBody_afterTheEditCheck() {
        String body = AppJson.text(SampleValues.fill(BizCustomerLog.class));
        BizCustomerLog expected = ControllerJsonPins.read(body, BizCustomerLog.class);
        expected.setCustomerId(42L);

        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, post(BASE + "/42/logs"), body), "加一条跟进日志");

        ControllerJsonPins.assertSameJson(expected,
                ControllerJsonPins.received(BizCustomerLog.class, captor -> verify(customerService).addLog(captor.capture())),
                "客户编号取路径上的，其余取请求体的");
        verify(accessService).assertCanEdit(42L);
        // 【CUSTOMER-LOG-TASK-TX-DELTA-20261216 · DEC-AIGICRM-036】不带 task：和原来逐字相同，不碰任务服务
        verifyNoInteractions(taskService);
    }

    /** 【CUSTOMER-LOG-TASK-TX-DELTA-20261216 · DEC-AIGICRM-036】带了 task、没有「任务管理」码：403，日志也不落（不再「日志记了、任务没建成」） */
    @Test
    void addLog_withATask_isRefusedWithoutTheTaskCode_andNothingIsWritten() {
        MvcResult refused = asUser(100L, "all", () -> ControllerJsonPins.sendJson(mockMvc, post(BASE + "/42/logs"),
                "{\"content\":\"已沟通\",\"task\":{\"title\":\"提交方案\"}}"));

        ControllerJsonPins.assertRefused(refused, 403, "跟进记录带任务需要「任务管理」权限");
        verify(customerService, never()).addLog(any(BizCustomerLog.class));
        verifyNoInteractions(taskService);
    }

    /** 带了 task、有「任务管理」码：走带事务的那个门面入口——日志、任务各写一次，任务指着这条日志，责任人没传就是当前登录人 */
    @Test
    void addLog_withATask_andTheTaskCode_writesTheLogAndTheTaskTogether() {
        doAnswer(call -> { ((BizCustomerLog) call.getArgument(0)).setId(9001L); return null; }).when(customerService).addLog(any());

        ControllerJsonPins.assertEmptySuccess(asUser(100L, "all", () -> ControllerJsonPins.sendJson(mockMvc, post(BASE + "/42/logs"),
                "{\"content\":\"已沟通\",\"task\":{\"title\":\"提交方案\",\"dueDate\":\"2026-12-31\"}}"), "task:manage"), "带任务写日志");

        BizCustomerLog writtenLog = ControllerJsonPins.received(BizCustomerLog.class,
                captor -> verify(customerService).addLog(captor.capture()));
        assertEquals("已沟通", writtenLog.getContent());
        assertEquals(42L, writtenLog.getCustomerId());
        BizTask created = ControllerJsonPins.received(BizTask.class, captor -> verify(taskService).create(captor.capture()));
        assertEquals("提交方案", created.getTitle(), "任务的标题取请求体里 task 那一段");
        assertEquals(java.time.LocalDate.of(2026, 12, 31), created.getDueDate());
        assertEquals(9001L, created.getSourceLogId(), "任务的来源日志就是刚写的那条");
        assertEquals(42L, created.getCustomerId());
        assertEquals(100L, created.getAssigneeId(), "责任人没传就是当前登录人");
        verify(accessService).assertCanEdit(42L);
    }

    @Test
    void saveStageAmount_indicator_relationship_andShares_passWhatTheyAreGiven_afterTheChecks() {
        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, post(BASE + "/7/stage-amounts"),
                "{\"periodYear\":2026,\"periodType\":\"H1\",\"invoiceAmount\":12.5,\"paymentAmount\":3}"), "保存阶段金额");
        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, post(BASE + "/7/indicator"),
                AppJson.text(SampleValues.fill(BizCustomerIndicator.class))), "保存客情指标");
        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, put(BASE + "/7/relationship"), "{\"score\":3}"), "关系评分");
        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, put(BASE + "/8/relationship"), "{}"), "关系评分：没给就是 0");
        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, post(BASE + "/7/shares"), "{\"userIds\":[1,2]}"), "分享");
        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, post(BASE + "/8/shares"), "{}"), "分享：没给就是空");
        ControllerJsonPins.assertEmptySuccess(ControllerHttpSupport.perform(mockMvc, delete(BASE + "/7/shares/9")), "取消分享");

        verify(customerService).saveStageAmount(7L, new StageAmountRequest(2026, "H1", new BigDecimal("12.5"), new BigDecimal("3")));
        verify(customerService).saveIndicator(eq(7L), any(BizCustomerIndicator.class));
        verify(customerService).saveRelationshipScore(7L, 3);
        verify(customerService).saveRelationshipScore(8L, 0);
        verify(customerService).addShares(7L, List.of(1L, 2L));
        verify(customerService).addShares(8L, List.of());
        verify(customerService).removeShare(7L, 9L);
        verify(accessService).assertCanManageFinance(7L);
        verify(accessService, times(4)).assertCanEdit(7L);
        verify(accessService, times(2)).assertCanEdit(8L);
    }

    @Test
    void addAndUpdateContact_passTheCustomerAndTheContactThrough_afterTheEditCheck() {
        String body = AppJson.text(SampleValues.fill(BizContact.class));
        BizContact expected = ControllerJsonPins.read(body, BizContact.class);

        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, post(BASE + "/7/contacts"), body), "加联系人");
        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, put(BASE + "/7/contacts/9"), body), "改联系人");
        ControllerJsonPins.assertEmptySuccess(ControllerHttpSupport.perform(mockMvc, delete(BASE + "/7/contacts/9")), "删联系人");

        ControllerJsonPins.assertSameJson(expected,
                ControllerJsonPins.received(BizContact.class, captor -> verify(customerService).addContact(eq(7L), captor.capture())),
                "新建联系人");
        ControllerJsonPins.assertSameJson(expected,
                ControllerJsonPins.received(BizContact.class, captor -> verify(customerService).updateContact(eq(7L), eq(9L), captor.capture())),
                "编辑联系人");
        verify(customerService).deleteContact(7L, 9L);
        verify(accessService, times(3)).assertCanEdit(7L);
    }

    // ==================== 释放 ====================

    @Test
    void release_isRefusedForSomeoneWhoIsNotTheOwner_unlessTheySeeEverything() {
        when(customerService.getById(7L)).thenReturn(ownerIs(200L, 11L));
        when(seaService.matchSeaConfig(11L)).thenReturn(3L);

        MvcResult refused = asUser(100L, "self", () -> ControllerJsonPins.sendJson(mockMvc, post(BASE + "/7/release"), "{\"reason\":\"不要了\"}"));
        ControllerJsonPins.assertRejected(refused, "只有客户负责人才能释放客户");
        verify(seaService, never()).addToSea(anyLong(), any());

        asUser(100L, "all", () -> ControllerJsonPins.sendJson(mockMvc, post(BASE + "/7/release"), "{\"reason\":\"不要了\"}"));
        verify(seaService).addToSea(7L, "不要了");
        // 池是按客户自己的办事处去找的（替身对没打桩的调用回 0 而不是空，所以这里要点名参数核对一次）
        verify(seaService).matchSeaConfig(11L);
    }

    @Test
    void release_isRefusedWhenTheOfficeHasNoSeaPool_andForAMissingCustomer() {
        when(customerService.getById(7L)).thenReturn(ownerIs(100L, 11L));
        when(customerService.getById(8L)).thenReturn(null);
        when(seaService.matchSeaConfig(11L)).thenReturn(null);

        MvcResult noPool = asUser(100L, "self", () -> ControllerJsonPins.sendJson(mockMvc, post(BASE + "/7/release"), "{}"));
        ControllerJsonPins.assertRejected(noPool, "该客户所属办事处未配置公海池，无法释放");

        MvcResult missing = asUser(100L, "self", () -> ControllerJsonPins.sendJson(mockMvc, post(BASE + "/8/release"), "{}"));
        ControllerJsonPins.assertRefused(missing, 404, "客户不存在或无权访问");

        verify(seaService, never()).addToSea(anyLong(), any());
        verify(customerService, never()).removeAllShares(anyLong());
    }

    @Test
    void release_byTheOwner_checksApprovals_movesTheCustomer_andRemovesTheShares() {
        when(customerService.getById(7L)).thenReturn(ownerIs(100L, 11L));
        when(seaService.matchSeaConfig(11L)).thenReturn(3L);

        MvcResult released = asUser(100L, "self", () -> ControllerJsonPins.sendJson(mockMvc, post(BASE + "/7/release"), "{}"));
        ControllerJsonPins.assertEmptySuccess(released, "本人释放");

        verify(customerService).assertNoActiveApprovals(7L);
        verify(seaService).addToSea(7L, "放弃客户");
        // 池是按客户自己的办事处去找的（同上，点名参数核对一次）
        verify(seaService).matchSeaConfig(11L);
        verify(customerService).removeAllShares(7L);
        verify(accessService).assertCanEdit(7L);
    }

    /** 【SEA-ARCHIVED-REFUSE-DELTA-20261216 · DEC-AIGICRM-030】归档客户不入公海：直接调释放接口回同一句提示，不去找池、不问审批、不进公海 */
    @Test
    void release_isRefusedForAnArchivedCustomer_beforeThePoolIsLookedUp() {
        BizCustomer archived = ownerIs(100L, 11L);
        archived.setStatus("archived");
        when(customerService.getById(7L)).thenReturn(archived);
        // 池是配好的：拒绝只能是因为归档，不是因为没池
        when(seaService.matchSeaConfig(11L)).thenReturn(3L);

        MvcResult refused = asUser(100L, "self", () -> ControllerJsonPins.sendJson(mockMvc, post(BASE + "/7/release"), "{}"));

        ControllerJsonPins.assertRejected(refused, "归档客户不入公海，请先恢复");
        verify(seaService, never()).matchSeaConfig(anyLong());
        verify(customerService, never()).assertNoActiveApprovals(anyLong());
        verify(seaService, never()).addToSea(anyLong(), any());
        verify(customerService, never()).removeAllShares(anyLong());
    }

    // ==================== 导入、导出 ====================

    @Test
    void import_handsTheFileToTheService_andSendsBackTheResult_anEmptyFileIsRefused() {
        MockMultipartFile file = new MockMultipartFile("file", "客户.xlsx", "application/octet-stream", workbookBytes());
        CustomerImportResult imported = new CustomerImportResult();
        imported.setTotalCount(3);
        imported.setSuccessCount(2);
        imported.setFailCount(1);
        when(customerService.importCustomers(file)).thenReturn(imported);

        ControllerJsonPins.assertDataIs(imported, mockMvc, multipart(BASE + "/import").file(file), "批量导入");
        ControllerJsonPins.assertRejected(ControllerHttpSupport.perform(mockMvc, multipart(BASE + "/import")
                .file(new MockMultipartFile("file", "空.xlsx", "application/octet-stream", new byte[0]))), "请选择要导入的文件");

        verify(customerService, times(1)).importCustomers(any());
    }

    @Test
    void importTemplate_isAnXlsxWithTheSixSheets() throws Exception {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, get(BASE + "/import/template"));

        assertEquals(200, result.getResponse().getStatus(), "下载导入模板");
        assertEquals(XLSX_TYPE, result.getResponse().getContentType(), "内容类型");
        assertEquals("attachment;filename=" + java.net.URLEncoder.encode("客户导入模板.xlsx", java.nio.charset.StandardCharsets.UTF_8),
                result.getResponse().getHeader("Content-Disposition"), "文件名");
        assertEquals(List.of("客户列表", "联系人", "开票记录", "回款记录", "阶段金额", "填写说明"), sheetNames(result), "模板的六个页签");
    }

    @Test
    void export_asksForTheSameRowsAsTheList_writesTheWorkbook_andRecordsTheAudit() throws Exception {
        List<BizCustomer> rows = List.of(customer(7L), customer(8L));
        when(customerService.exportList(filter("甲", List.of()))).thenReturn(rows);
        CustomerExportDetailRows detail = new CustomerExportDetailRows();
        detail.setIncludeFinance(true);
        when(detailExportService.buildRows(rows, false, true)).thenReturn(detail);

        MvcResult result;
        try (MockedStatic<FieldPermissionService> permissions = mockStatic(FieldPermissionService.class)) {
            permissions.when(FieldPermissionService::canExportContacts).thenReturn(false);
            permissions.when(FieldPermissionService::canExportFinance).thenReturn(true);

            result = ControllerHttpSupport.perform(mockMvc, get(BASE + "/export").param("keyword", "甲"));
        }

        assertEquals(XLSX_TYPE, result.getResponse().getContentType(), "导出：内容类型");
        assertEquals("attachment;filename=" + java.net.URLEncoder.encode("客户列表.xlsx", java.nio.charset.StandardCharsets.UTF_8),
                result.getResponse().getHeader("Content-Disposition"), "导出：文件名");
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(result.getResponse().getContentAsByteArray()))) {
            assertEquals("客户列表", workbook.getSheetName(0), "导出：第一个页签是客户列表");
            assertEquals(rows.size(), workbook.getSheetAt(0).getLastRowNum(), "导出：表头之外每个客户一行");
            assertEquals(List.of("客户列表", "开票记录", "回款记录", "阶段金额"), sheetNames(result), "有财务码才带财务页签，没有联系人码不带联系人");
        }
        verify(customerService).exportList(filter("甲", List.of()));
        verify(detailExportService).translateCustomers(rows);
        ArgumentCaptor<ExportAuditService.RowCounts> counts = ArgumentCaptor.forClass(ExportAuditService.RowCounts.class);
        verify(exportAuditService).recordExport(eq("客户"), eq("客户导出"), eq(List.of("keyword")), counts.capture(),
                eq("页签已按权限裁剪（不含：联系人）"));
        assertEquals(Map.of("客户列表", 2, "开票记录", 0, "回款记录", 0, "阶段金额", 0), counts.getValue().asMap(), "留痕里各页签的行数");
    }

    // ==================== 辅助 ====================

    private static BizCustomer customer(long id) {
        BizCustomer customer = SampleValues.fill(BizCustomer.class);
        customer.setId(id);
        return customer;
    }

    private static BizCustomer ownerIs(long ownerId, long officeId) {
        BizCustomer customer = customer(7L);
        customer.setOwnerId(ownerId);
        customer.setOfficeId(officeId);
        return customer;
    }

    /** 条件里只给关键词和人员编号，其余全空（空的逗号串解析出来就是空列表） */
    private static CustomerListFilter filter(String keyword, List<Long> userIds) {
        return new CustomerListFilter(keyword, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, userIds, List.of(), null);
    }

    private CustomerListFilter listFilter(int current, int size) {
        return ControllerJsonPins.received(CustomerListFilter.class,
                captor -> verify(customerService).pageList(captor.capture(), eq(current), eq(size)));
    }

    /** 当前是谁、数据范围是什么，另外有哪几个权限码（不给就是一个都没有） */
    private static <T> T asUser(long userId, String dataScope, java.util.function.Supplier<T> action, String... codes) {
        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::getCurrentUserId).thenReturn(userId);
            security.when(SecurityUtils::getCurrentDataScope).thenReturn(dataScope);
            for (String code : codes) {
                security.when(() -> SecurityUtils.hasAuthority(code)).thenReturn(true);
            }
            return action.get();
        }
    }

    /** 当前的人有这几个权限码 */
    private static MockedStatic<SecurityUtils> withCodes(String... codes) {
        MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class);
        for (String code : codes) {
            security.when(() -> SecurityUtils.hasAuthority(code)).thenReturn(true);
        }
        return security;
    }

    private static byte[] workbookBytes() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        FastExcel.write(out).sheet("客户列表").doWrite(List.of(List.of("客户名称"), List.of("甲公司")));
        return out.toByteArray();
    }

    private static List<String> sheetNames(MvcResult result) throws Exception {
        List<String> names = new ArrayList<>();
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(result.getResponse().getContentAsByteArray()))) {
            for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
                names.add(workbook.getSheetName(i));
            }
        }
        return names;
    }
}
