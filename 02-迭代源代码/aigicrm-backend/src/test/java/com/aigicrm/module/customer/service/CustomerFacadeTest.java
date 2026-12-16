package com.aigicrm.module.customer.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.ControllerJsonPins;
import com.aigicrm.architecture.dto.DtoShapeChecks;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.common.BusinessException;
import com.aigicrm.module.customer.dto.ContactRequest;
import com.aigicrm.module.customer.dto.ContactResponse;
import com.aigicrm.module.customer.dto.CustomerEventResponse;
import com.aigicrm.module.customer.dto.CustomerExportDetailRows;
import com.aigicrm.module.customer.dto.CustomerIndicatorRequest;
import com.aigicrm.module.customer.dto.CustomerIndicatorResponse;
import com.aigicrm.module.customer.dto.CustomerLogRequest;
import com.aigicrm.module.customer.dto.CustomerLogResponse;
import com.aigicrm.module.customer.dto.CustomerLogTaskRequest;
import com.aigicrm.module.customer.dto.CustomerLogWithTaskRequest;
import com.aigicrm.module.customer.dto.CustomerRequest;
import com.aigicrm.module.customer.dto.CustomerResponse;
import com.aigicrm.module.customer.dto.CustomerShareResponse;
import com.aigicrm.module.customer.dto.InvoiceResponse;
import com.aigicrm.module.customer.dto.PaymentResponse;
import com.aigicrm.module.customer.entity.BizContact;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.customer.entity.BizCustomerEvent;
import com.aigicrm.module.customer.entity.BizCustomerIndicator;
import com.aigicrm.module.customer.entity.BizCustomerLog;
import com.aigicrm.module.customer.entity.BizCustomerShare;
import com.aigicrm.module.customer.entity.BizInvoice;
import com.aigicrm.module.customer.entity.BizPayment;
import com.aigicrm.module.task.entity.BizTask;
import com.aigicrm.module.task.service.TaskService;
import com.aigicrm.security.SecurityUtils;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 客户门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批）：控制器交出去的请求、服务给回来的实体，经门面之后是什么样。
 * 期望值不拿门面自己的转换算：请求体按「直接读成实体」算（和搬之前控制器交给服务的同一个东西），出参按「实体原样发出去」算。
 * 字段逐个对账、全空和 null、字段过滤那一路，由 {@code DtoShapePinTest} 对登记簿逐行钉，这里不重复。
 */
class CustomerFacadeTest {

    private static final CustomerListFilter FILTER = new CustomerListFilter("甲", null, null, null, null, null, null,
            null, null, null, null, null, null, null, null, null, null, List.of(5L), null, "乙");

    private final CustomerService customerService = mock(CustomerService.class);
    private final CustomerEventService customerEventService = mock(CustomerEventService.class);
    private final CustomerDetailExportService customerDetailExportService = mock(CustomerDetailExportService.class);
    private final TaskService taskService = mock(TaskService.class);
    private final CustomerFacade facade = new CustomerFacade(customerService, customerEventService, customerDetailExportService, taskService);

    // ==================== 列表、详情 ====================

    @Test
    void page_convertsTheRecordsOnThePageTheServiceGave_andHandsBackThatSamePage() {
        Page<BizCustomer> page = new Page<>(2, 10);
        page.setTotal(11);
        page.setRecords(List.of(customer(7L), customer(8L)));
        when(customerService.pageList(FILTER, 2, 10)).thenReturn(page);
        // 先记下服务给的那一页长什么样：门面转完之后，这个分页对象里的记录就已经被换成出参了
        JsonNode expected = AppJson.tree(page);

        IPage<CustomerResponse> sent = facade.page(FILTER, 2, 10);

        ControllerJsonPins.assertSameJson(expected, sent, "列表那一页应和服务给的那一页一样");
        assertEquals(11L, sent.getTotal(), "总条数不动");
        assertSame(page, sent, "还是服务给的那个分页对象");
        DtoShapeChecks.assertNoEntityInside(sent, BizCustomer.class);
    }

    @Test
    void page_whenTheServiceGivesNothing_isNull() {
        when(customerService.pageList(FILTER, 1, 15)).thenReturn(null);

        assertNull(facade.page(FILTER, 1, 15), "服务什么都没给时，门面也什么都没有（和搬之前控制器原样发出的一样）");
    }

    @Test
    void getById_whenTheServiceGivesNothing_isNull_otherwiseItIsTheCustomerAsSentOut() {
        when(customerService.getById(7L)).thenReturn(customer(7L));
        when(customerService.getById(8L)).thenReturn(null);

        ControllerJsonPins.assertSameJson(customer(7L), facade.getById(7L), "转出去的那条客户应和实体原样发出去的一样");
        assertNull(facade.getById(8L), "客户不存在时是 null");
    }

    // ==================== 新建、编辑 ====================

    @Test
    void create_withABlankOrMissingName_isRejectedBeforeReachingTheService() {
        for (String body : List.of("{\"customerName\":\"  \"}", "{}")) {
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> facade.create(ControllerJsonPins.read(body, CustomerRequest.class)));

            assertEquals(400, ex.getCode(), body);
            assertEquals("客户名称不能为空", ex.getMessage(), body);
        }
        BusinessException forNothing = assertThrows(BusinessException.class, () -> facade.create(null));
        assertEquals("客户名称不能为空", forNothing.getMessage(), "没有请求体");
        verifyNoInteractions(customerService);
    }

    @Test
    void create_handsTheServiceTheRequestTurnedBackIntoTheEntity_andReturnsTheIdLeftOnIt() {
        String body = AppJson.text(customer(99L));
        doAnswer(call -> {
            BizCustomer entity = call.getArgument(0);
            entity.setId(77L);
            return null;
        }).when(customerService).create(any(BizCustomer.class));

        Long id = facade.create(ControllerJsonPins.read(body, CustomerRequest.class));

        assertEquals(77L, id, "回给控制器的是服务落在实体上的编号");
        // 服务把编号填在它收到的那同一个对象上
        BizCustomer expected = ControllerJsonPins.read(body, BizCustomer.class);
        expected.setId(77L);
        ControllerJsonPins.assertSameJson(expected,
                ControllerJsonPins.received(BizCustomer.class, captor -> verify(customerService).create(captor.capture())),
                "服务应收到和请求体一样的实体");
    }

    @Test
    void update_takesTheIdFromThePath_andEverythingElseFromTheRequest() {
        String body = AppJson.text(customer(99L));
        BizCustomer expected = ControllerJsonPins.read(body, BizCustomer.class);
        expected.setId(42L);

        facade.update(42L, ControllerJsonPins.read(body, CustomerRequest.class));

        ControllerJsonPins.assertSameJson(expected,
                ControllerJsonPins.received(BizCustomer.class, captor -> verify(customerService).update(captor.capture())),
                "编号取路径上的，其余取请求体的");
    }

    @Test
    void createWithIndicator_handsBothPartsToTheServiceTurnedBackIntoTheEntities_andRelaysTheId() {
        String customerBody = AppJson.text(customer(99L));
        String indicatorBody = AppJson.text(SampleValues.fill(BizCustomerIndicator.class));
        when(customerService.createWithIndicator(any(), any())).thenReturn(501L);

        Long id = facade.createWithIndicator(ControllerJsonPins.read(customerBody, CustomerRequest.class),
                ControllerJsonPins.read(indicatorBody, CustomerIndicatorRequest.class));

        assertEquals(501L, id, "服务给的编号原样回给控制器");
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(customerBody, BizCustomer.class),
                ControllerJsonPins.received(BizCustomer.class,
                        captor -> verify(customerService).createWithIndicator(captor.capture(), any())),
                "客户那一段应和请求体读成实体的一样");
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(indicatorBody, BizCustomerIndicator.class),
                ControllerJsonPins.received(BizCustomerIndicator.class,
                        captor -> verify(customerService).createWithIndicator(any(), captor.capture())),
                "指标那一段应和请求体读成实体的一样");
    }

    @Test
    void createWithIndicator_withoutAnIndicator_handsTheServiceNothingForIt() {
        when(customerService.createWithIndicator(any(), isNull())).thenReturn(701L);

        assertEquals(701L, facade.createWithIndicator(new CustomerRequest(), null), "只存客户，服务给的编号原样回给控制器");
        verify(customerService).createWithIndicator(any(BizCustomer.class), isNull());
    }

    @Test
    void updateWithIndicator_passesTheIdAndBothPartsTurnedBackIntoTheEntities() {
        String customerBody = AppJson.text(customer(99L));
        String indicatorBody = AppJson.text(SampleValues.fill(BizCustomerIndicator.class));

        facade.updateWithIndicator(7L, ControllerJsonPins.read(customerBody, CustomerRequest.class),
                ControllerJsonPins.read(indicatorBody, CustomerIndicatorRequest.class));

        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(customerBody, BizCustomer.class),
                ControllerJsonPins.received(BizCustomer.class,
                        captor -> verify(customerService).updateWithIndicator(eq(7L), captor.capture(), any())),
                "客户那一段应和请求体读成实体的一样");
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(indicatorBody, BizCustomerIndicator.class),
                ControllerJsonPins.received(BizCustomerIndicator.class,
                        captor -> verify(customerService).updateWithIndicator(eq(7L), any(), captor.capture())),
                "指标那一段应和请求体读成实体的一样");
    }

    // ==================== 读 ====================

    @Test
    void getLogs_asksTheServiceWithThatCustomer_andConvertsEveryLog() {
        List<BizCustomerLog> logs = List.of(log(7L), log(8L));
        when(customerService.getLogs(7L)).thenReturn(logs);

        List<CustomerLogResponse> sent = facade.getLogs(7L);

        ControllerJsonPins.assertSameJson(logs, sent, "跟进日志应和服务给的那一份一样");
        DtoShapeChecks.assertNoEntityInside(sent, BizCustomerLog.class);
    }

    @Test
    void getEvents_asksTheEventServiceWithThatCustomer_andConvertsEveryEvent() {
        List<BizCustomerEvent> events = List.of(SampleValues.fill(BizCustomerEvent.class));
        when(customerEventService.listByCustomer(7L)).thenReturn(events);

        List<CustomerEventResponse> sent = facade.getEvents(7L);

        ControllerJsonPins.assertSameJson(events, sent, "生命线应和事件服务给的那一份一样");
        DtoShapeChecks.assertNoEntityInside(sent, BizCustomerEvent.class);
        verify(customerEventService).listByCustomer(7L);
    }

    @Test
    void getInvoices_andPayments_askTheServiceWithThatCustomer_andConvertEveryRow() {
        List<BizInvoice> invoices = List.of(SampleValues.fill(BizInvoice.class));
        List<BizPayment> payments = List.of(SampleValues.fill(BizPayment.class));
        when(customerService.getInvoices(7L)).thenReturn(invoices);
        when(customerService.getPayments(7L)).thenReturn(payments);

        List<InvoiceResponse> sentInvoices = facade.getInvoices(7L);
        List<PaymentResponse> sentPayments = facade.getPayments(7L);

        ControllerJsonPins.assertSameJson(invoices, sentInvoices, "开票记录应和服务给的那一份一样");
        ControllerJsonPins.assertSameJson(payments, sentPayments, "回款记录应和服务给的那一份一样");
        DtoShapeChecks.assertNoEntityInside(sentInvoices, BizInvoice.class);
        DtoShapeChecks.assertNoEntityInside(sentPayments, BizPayment.class);
    }

    @Test
    void getIndicator_getShares_getContacts_askTheServiceWithThatCustomer_andGiveItBackAsSentOut() {
        BizCustomerIndicator indicator = SampleValues.fill(BizCustomerIndicator.class);
        List<BizCustomerShare> shares = List.of(SampleValues.fill(BizCustomerShare.class));
        List<BizContact> contacts = List.of(SampleValues.fill(BizContact.class));
        when(customerService.getIndicator(7L)).thenReturn(indicator);
        when(customerService.getShares(7L)).thenReturn(shares);
        when(customerService.getContacts(7L)).thenReturn(contacts);

        CustomerIndicatorResponse sentIndicator = facade.getIndicator(7L);
        List<CustomerShareResponse> sentShares = facade.getShares(7L);
        List<ContactResponse> sentContacts = facade.getContacts(7L);

        ControllerJsonPins.assertSameJson(indicator, sentIndicator, "客情指标应和服务给的那一条一样");
        ControllerJsonPins.assertSameJson(shares, sentShares, "分享应和服务给的那一份一样");
        ControllerJsonPins.assertSameJson(contacts, sentContacts, "联系人应和服务给的那一份一样");
        DtoShapeChecks.assertNoEntityInside(sentIndicator, BizCustomerIndicator.class);
        DtoShapeChecks.assertNoEntityInside(sentShares, BizCustomerShare.class);
        DtoShapeChecks.assertNoEntityInside(sentContacts, BizContact.class);
    }

    @Test
    void reads_whenTheServiceGivesNothing_giveNothing() {
        // 替身对列表默认回空列表，要明确给 null
        when(customerService.getLogs(7L)).thenReturn(null);
        when(customerEventService.listByCustomer(7L)).thenReturn(null);
        when(customerService.getInvoices(7L)).thenReturn(null);
        when(customerService.getIndicator(7L)).thenReturn(null);
        when(customerService.getShares(7L)).thenReturn(null);
        when(customerService.getContacts(7L)).thenReturn(null);
        when(customerService.getPayments(7L)).thenReturn(null);

        assertNull(facade.getLogs(7L), "跟进日志");
        assertNull(facade.getEvents(7L), "生命线");
        assertNull(facade.getInvoices(7L), "开票记录");
        assertNull(facade.getIndicator(7L), "客情指标");
        assertNull(facade.getShares(7L), "分享");
        assertNull(facade.getContacts(7L), "联系人");
        assertNull(facade.getPayments(7L), "回款记录");
    }

    // ==================== 写 ====================

    @Test
    void addLog_stampsTheCustomerFromThePath_andHandsTheServiceTheRestFromTheRequest() {
        String body = AppJson.text(SampleValues.fill(BizCustomerLog.class));
        BizCustomerLog expected = ControllerJsonPins.read(body, BizCustomerLog.class);
        expected.setCustomerId(7L);

        facade.addLog(7L, ControllerJsonPins.read(body, CustomerLogRequest.class));

        ControllerJsonPins.assertSameJson(expected,
                ControllerJsonPins.received(BizCustomerLog.class, captor -> verify(customerService).addLog(captor.capture())),
                "编号取路径上的，其余取请求体的");
    }

    @Test
    void saveIndicator_passesTheCustomerAndTheRequestTurnedBackIntoTheEntity() {
        String body = AppJson.text(SampleValues.fill(BizCustomerIndicator.class));

        facade.saveIndicator(7L, ControllerJsonPins.read(body, CustomerIndicatorRequest.class));

        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, BizCustomerIndicator.class),
                ControllerJsonPins.received(BizCustomerIndicator.class,
                        captor -> verify(customerService).saveIndicator(eq(7L), captor.capture())),
                "服务应收到和请求体一样的实体");
    }

    @Test
    void addContact_andUpdateContact_passTheCustomerFromThePath_andTheContactFromTheRequest() {
        String body = AppJson.text(SampleValues.fill(BizContact.class));
        BizContact expected = ControllerJsonPins.read(body, BizContact.class);

        facade.addContact(7L, ControllerJsonPins.read(body, ContactRequest.class));
        facade.updateContact(7L, 9L, ControllerJsonPins.read(body, ContactRequest.class));

        ControllerJsonPins.assertSameJson(expected,
                ControllerJsonPins.received(BizContact.class,
                        captor -> verify(customerService).addContact(eq(7L), captor.capture())),
                "新增联系人：服务应收到和请求体一样的实体");
        ControllerJsonPins.assertSameJson(expected,
                ControllerJsonPins.received(BizContact.class,
                        captor -> verify(customerService).updateContact(eq(7L), eq(9L), captor.capture())),
                "编辑联系人：服务应收到和请求体一样的实体");
    }

    // ==================== 写日志 + 建任务，同一事务（CUSTOMER-LOG-TASK-TX-DELTA-20261216 · DEC-AIGICRM-036） ====================

    /** 带 task：日志先写、任务后建；任务的 sourceLogId 就是刚写的那条日志，客户取路径上的，责任人没传就是当前登录人 */
    @Test
    void addLogWithTask_writesTheLog_thenCreatesTheTaskPointingAtIt() {
        CustomerLogWithTaskRequest request = logWithTask("已沟通，下周提交方案", "提交选型方案", LocalDate.of(2026, 12, 31));
        // 服务写完日志会把编号填在实体上（自增主键回填）
        doAnswer(call -> { ((BizCustomerLog) call.getArgument(0)).setId(9001L); return null; }).when(customerService).addLog(any());

        try (MockedStatic<SecurityUtils> current = mockStatic(SecurityUtils.class)) {
            current.when(SecurityUtils::getCurrentUserId).thenReturn(100L);
            facade.addLogWithTask(42L, request);
        }

        InOrder order = inOrder(customerService, taskService);
        order.verify(customerService).addLog(any(BizCustomerLog.class));
        order.verify(taskService).create(any(BizTask.class));
        BizCustomerLog writtenLog = ControllerJsonPins.received(BizCustomerLog.class,
                captor -> verify(customerService).addLog(captor.capture()));
        assertEquals(42L, writtenLog.getCustomerId(), "日志挂在路径上的那个客户");
        assertEquals("已沟通，下周提交方案", writtenLog.getContent());
        BizTask created = ControllerJsonPins.received(BizTask.class, captor -> verify(taskService).create(captor.capture()));
        assertEquals("提交选型方案", created.getTitle());
        assertEquals(9001L, created.getSourceLogId(), "任务的来源日志就是刚写的那条");
        assertEquals(42L, created.getCustomerId());
        assertEquals(100L, created.getAssigneeId(), "责任人没传就是当前登录人");
        assertEquals(LocalDate.of(2026, 12, 31), created.getDueDate());
    }

    /** 责任人传了就用传的 */
    @Test
    void addLogWithTask_keepsTheAssigneeWhenOneIsGiven() {
        CustomerLogWithTaskRequest request = logWithTask("内容", "任务", null);
        request.getTask().setAssigneeId(7L);

        facade.addLogWithTask(42L, request);

        assertEquals(7L, ControllerJsonPins.received(BizTask.class, captor -> verify(taskService).create(captor.capture())).getAssigneeId());
    }

    /** 建任务抛异常（任何一道校验不过）：异常原样往外抛、不吞——外层事务靠它回滚，日志不会单独留下 */
    @Test
    void addLogWithTask_letsTheTaskFailureOut_soTheTransactionRollsTheLogBack() {
        CustomerLogWithTaskRequest request = logWithTask("内容", "任务", null);
        when(taskService.create(any())).thenThrow(new BusinessException("计划时间不能早于今天"));

        BusinessException ex = assertThrows(BusinessException.class, () -> facade.addLogWithTask(42L, request));

        assertEquals("计划时间不能早于今天", ex.getMessage());
        verify(customerService).addLog(any(BizCustomerLog.class));
    }

    /** 事务边界在门面入口：方法上必须有 @Transactional（去掉这条注解这条钉就红；真正回不回滚由真库用例验） */
    @Test
    void addLogWithTask_isTransactional() throws Exception {
        Method method = CustomerFacade.class.getMethod("addLogWithTask", Long.class, CustomerLogWithTaskRequest.class);

        Transactional transactional = method.getAnnotation(Transactional.class);

        assertNotNull(transactional, "日志 + 任务要同一事务，门面入口上必须有 @Transactional");
    }

    /** 对照：不带 task 的老入口不碰任务服务 */
    @Test
    void addLog_withoutATask_neverTouchesTheTaskService() {
        CustomerLogRequest request = new CustomerLogRequest();
        request.setContent("只写日志");

        facade.addLog(42L, request);

        verify(customerService).addLog(any(BizCustomerLog.class));
        verifyNoInteractions(taskService);
    }

    private static CustomerLogWithTaskRequest logWithTask(String content, String title, LocalDate dueDate) {
        CustomerLogWithTaskRequest request = new CustomerLogWithTaskRequest();
        request.setContent(content);
        CustomerLogTaskRequest task = new CustomerLogTaskRequest();
        task.setTitle(title);
        task.setDueDate(dueDate);
        request.setTask(task);
        return request;
    }

    // ==================== 导出 ====================

    @Test
    void export_queriesTheRows_cropsTheDetailByTheFieldCodes_writesTheWorkbook_andReturnsTheCountAndTheDetail() {
        List<BizCustomer> rows = List.of(customer(7L), customer(8L));
        // 工作簿写哪些明细页签看的是 buildRows 交回来的那份明细上的两个标记（替身不会自己按入参置位）
        CustomerExportDetailRows detail = new CustomerExportDetailRows();
        detail.setIncludeFinance(true);
        when(customerService.exportList(FILTER)).thenReturn(rows);
        when(customerDetailExportService.buildRows(any(), anyBoolean(), anyBoolean())).thenReturn(detail);
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        CustomerFacade.Exported exported;
        try (MockedStatic<FieldPermissionService> codes = mockStatic(FieldPermissionService.class)) {
            codes.when(FieldPermissionService::canExportContacts).thenReturn(false);
            codes.when(FieldPermissionService::canExportFinance).thenReturn(true);
            exported = facade.export(FILTER, out);
        }

        assertEquals(2, exported.customers(), "主表行数");
        assertSame(detail, exported.detail(), "明细原样回给控制器，留痕要从它取页签计数和被裁掉的页签");
        InOrder order = inOrder(customerService, customerDetailExportService);
        order.verify(customerService).exportList(FILTER);
        order.verify(customerDetailExportService).buildRows(rows, false, true);
        order.verify(customerDetailExportService).translateCustomers(rows);
        assertEquals(List.of("客户列表", "开票记录", "回款记录", "阶段金额"), sheetNames(out),
                "没有联系人字段码就不带联系人页签；有财务字段码，三类财务页签都在");
    }

    // ==================== 辅助 ====================

    private static BizCustomer customer(long id) {
        BizCustomer customer = SampleValues.fill(BizCustomer.class);
        customer.setId(id);
        return customer;
    }

    private static BizCustomerLog log(long id) {
        BizCustomerLog log = SampleValues.fill(BizCustomerLog.class);
        log.setId(id);
        return log;
    }

    /** 写出来的那份工作簿有哪些页签（从上到下） */
    private static List<String> sheetNames(ByteArrayOutputStream out) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(out.toByteArray()))) {
            List<String> names = new ArrayList<>();
            for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
                names.add(workbook.getSheetName(i));
            }
            return names;
        } catch (IOException e) {
            throw new IllegalStateException("导出写出来的不是一份能打开的工作簿", e);
        }
    }
}
