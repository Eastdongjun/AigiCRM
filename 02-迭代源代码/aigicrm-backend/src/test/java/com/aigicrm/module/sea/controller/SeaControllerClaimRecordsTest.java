package com.aigicrm.module.sea.controller;

import com.aigicrm.common.Result;
import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.approval.entity.BizApproval;
import com.aigicrm.module.approval.entity.BizApprovalNode;
import com.aigicrm.module.approval.mapper.BizApprovalMapper;
import com.aigicrm.module.approval.mapper.BizApprovalNodeMapper;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.customer.mapper.BizCustomerMapper;
import com.aigicrm.module.sea.service.SeaClaimRecordService;
import com.aigicrm.module.sea.service.SeaConfigService;
import com.aigicrm.module.sea.service.SeaExportService;
import com.aigicrm.module.sea.service.SeaFacade;
import com.aigicrm.module.sea.service.SeaService;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.security.SecurityUser;
import com.aigicrm.security.SecurityUtils;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisMapperBuilderAssistant;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 「公海捞取记录」接口的行为。查询与组装原先写在控制器里、直接查四个 Mapper；2026-12-09 原样搬进
 * {@link SeaClaimRecordService}。这些用例在搬之前先对着旧实现跑绿，搬完只改装配、断言不动，
 * 用来证明接口的返回与交给数据库的查询都没有变。
 *
 * <p>替身不执行 SQL：交回什么行由用例自己安排，这里验的是控制器（经服务）怎么筛选、怎么拼行、怎么分页、怎么统计。</p>
 */
@ExtendWith(MockitoExtension.class)
class SeaControllerClaimRecordsTest {

    private static final Long ME = 72L;
    private static final Long OTHER = 39L;
    private static final LocalDateTime DAY1 = LocalDateTime.of(2026, 9, 1, 10, 0);
    private static final LocalDateTime DAY2 = LocalDateTime.of(2026, 9, 2, 10, 0);
    private static final LocalDateTime DAY3 = LocalDateTime.of(2026, 9, 3, 10, 0);

    @Mock private SeaService seaService;
    @Mock private SeaConfigService seaConfigService;
    @Mock private BizApprovalMapper approvalMapper;
    @Mock private BizApprovalNodeMapper approvalNodeMapper;
    @Mock private BizCustomerMapper customerMapper;
    @Mock private SysUserMapper userMapper;
    @Mock private OrgScopeResolver scopeResolver;
    @Mock private SeaExportService seaExportService;

    private SeaController controller;

    @BeforeAll
    static void initTableInfo() {
        for (Class<?> entity : List.of(BizApproval.class, BizApprovalNode.class)) {
            if (TableInfoHelper.getTableInfo(entity) == null) {
                TableInfoHelper.initTableInfo(
                        new MybatisMapperBuilderAssistant(new MybatisConfiguration(), ""), entity);
            }
        }
    }

    @BeforeEach
    void setUp() {
        SeaClaimRecordService claimRecordService = new SeaClaimRecordService(approvalMapper, approvalNodeMapper,
                customerMapper, userMapper, scopeResolver);
        // 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210】控制器多了一个门面依赖（这个接口不经它）：装配跟着补上，断言不动
        controller = new SeaController(new SeaFacade(seaService, seaConfigService), seaService, seaConfigService,
                claimRecordService, seaExportService);
    }

    @Test
    void listsMyClaimApplicationsNewestFirst() {
        BizApproval newer = approval(2L, 11L, ME, "reviewing", DAY2);
        BizApproval older = approval(1L, 11L, ME, "approved", DAY1);
        stubPage(2L, newer, older);
        stubNodes(Map.of());
        when(customerMapper.selectById(11L)).thenReturn(customer(11L, "甲公司", "冶金"));
        when(userMapper.selectById(ME)).thenReturn(user(ME, "本人"));
        when(scopeResolver.resolveModuleUsers(any(), eq("sea"))).thenReturn(List.of(ME));
        when(approvalMapper.selectCount(any())).thenReturn(2L);

        Result<Map<String, Object>> result = claim(1, 15, null, null, null, null);

        Map<String, Object> data = result.getData();
        List<Map<String, Object>> rows = rows(data);
        assertEquals(2, rows.size());
        assertEquals(2L, rows.get(0).get("id"));
        assertEquals(DAY2, rows.get(0).get("applyDate"));
        assertEquals("reviewing", rows.get(0).get("status"));
        assertEquals("甲公司", rows.get(0).get("customerName"));
        assertEquals("冶金", rows.get(0).get("industry"));
        assertEquals("本人", rows.get(0).get("applicantName"));
        assertFalse(rows.get(0).containsKey("approverName"), "没有审批节点就没有审批人");
        assertFalse(rows.get(0).containsKey("approveTime"), "没有审批节点就没有审批时间");
        assertEquals(1L, rows.get(1).get("id"));
        assertEquals(2L, data.get("total"));

        LambdaQueryWrapper<BizApproval> query = capturedPageQuery().query();
        String where = query.getSqlSegment();
        assertTrue(where.contains("approval_type = #{") && where.contains("applicant_id = #{"), where);
        assertTrue(where.endsWith("ORDER BY created_at DESC,id DESC"), "先按申请时间倒序，同一秒的再按编号倒序：" + where);
        assertTrue(query.getParamNameValuePairs().containsValue("claim"));
        assertTrue(query.getParamNameValuePairs().containsValue(ME));
    }

    @Test
    void appliesStatusAndDateFiltersAndPaging() {
        stubPage(0L);
        when(scopeResolver.resolveModuleUsers(any(), eq("sea"))).thenReturn(List.of(ME));
        when(approvalMapper.selectCount(any())).thenReturn(0L);

        claim(2, 10, "approved", "2026-09-01", "2026-09-30", null);

        CapturedQuery captured = capturedPageQuery();
        String where = captured.query().getSqlSegment();
        assertTrue(where.contains("status = #{"), where);
        assertTrue(where.contains("created_at >= #{") && where.contains("created_at <= #{"), where);
        assertTrue(captured.query().getParamNameValuePairs().containsValue("approved"));
        assertTrue(captured.query().getParamNameValuePairs().containsValue("2026-09-01 00:00:00"));
        assertTrue(captured.query().getParamNameValuePairs().containsValue("2026-09-30 23:59:59"));
        assertEquals(2L, captured.page().getCurrent());
        assertEquals(10L, captured.page().getSize());
    }

    @Test
    void approverAndApproveTimeComeFromTheFirstNode() {
        BizApproval withNodes = approval(3L, null, ME, "approved", DAY1);
        BizApproval approverGone = approval(4L, null, OTHER, "approved", DAY2);
        stubPage(2L, withNodes, approverGone);
        stubNodes(Map.of(
                3L, List.of(node(3L, 7L, 1, DAY1.plusHours(1)), node(3L, 8L, 2, DAY3)),
                4L, List.of(node(4L, 99L, 1, DAY2.plusDays(1)))));
        when(userMapper.selectById(ME)).thenReturn(user(ME, "本人"));
        when(userMapper.selectById(7L)).thenReturn(user(7L, "一审"));
        // 第二张申请单的申请人和审批人，账号都已经不在了
        when(userMapper.selectById(OTHER)).thenReturn(null);
        when(userMapper.selectById(99L)).thenReturn(null);
        when(scopeResolver.resolveModuleUsers(any(), eq("sea"))).thenReturn(List.of(ME));
        when(approvalMapper.selectCount(any())).thenReturn(2L);

        List<Map<String, Object>> rows = rows(claim(1, 15, null, null, null, null).getData());

        Map<String, Object> first = rows.get(0);
        assertEquals("一审", first.get("approverName"), "取第一个节点上的审批人，不是最后一个");
        assertEquals(DAY1.plusHours(1), first.get("approveTime"));
        assertFalse(first.containsKey("customerName"), "申请没挂客户就没有客户名");
        Map<String, Object> second = rows.get(1);
        assertFalse(second.containsKey("applicantName"), "申请人账号已经不在，就不显示名字");
        assertFalse(second.containsKey("approverName"), "审批人账号已经不在，就不显示名字");
        assertEquals(DAY2.plusDays(1), second.get("approveTime"), "审批时间照记");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaQueryWrapper<BizApprovalNode>> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(approvalNodeMapper, times(2)).selectList(captor.capture());
        for (LambdaQueryWrapper<BizApprovalNode> query : captor.getAllValues()) {
            assertTrue(query.getSqlSegment().endsWith("ORDER BY node_order ASC"), "节点按顺序取：" + query.getSqlSegment());
        }
        verify(customerMapper, never()).selectById(any());
    }

    @Test
    void keywordFiltersOnCustomerApplicantAndApproverNamesAndPagesByHand() {
        when(approvalMapper.selectList(any())).thenReturn(List.of(
                approval(1L, 11L, ME, "approved", DAY1),
                approval(2L, 12L, 21L, "approved", DAY2),
                approval(3L, 13L, 22L, "approved", DAY3)));
        stubPage(0L);
        stubNodes(Map.of(3L, List.of(node(3L, 31L, 1, DAY3))));
        when(customerMapper.selectById(11L)).thenReturn(customer(11L, "甲公司", null));
        when(customerMapper.selectById(12L)).thenReturn(customer(12L, "乙公司", null));
        when(customerMapper.selectById(13L)).thenReturn(customer(13L, "丙公司", null));
        when(userMapper.selectById(ME)).thenReturn(user(ME, "本人"));
        when(userMapper.selectById(21L)).thenReturn(user(21L, "张三"));
        when(userMapper.selectById(22L)).thenReturn(user(22L, "李四"));
        when(userMapper.selectById(31L)).thenReturn(user(31L, "王五"));
        when(scopeResolver.resolveModuleUsers(any(), eq("sea"))).thenReturn(List.of(ME));
        when(approvalMapper.selectCount(any())).thenReturn(3L);

        Map<String, Object> firstPage = claim(1, 2, null, null, null, "公司").getData();
        Map<String, Object> secondPage = claim(2, 2, null, null, null, "公司").getData();
        Map<String, Object> beyond = claim(3, 2, null, null, null, "公司").getData();
        Map<String, Object> byApprover = claim(1, 15, null, null, null, "王五").getData();
        Map<String, Object> nothing = claim(1, 15, null, null, null, "没有这个名字").getData();

        assertEquals(List.of(1L, 2L), ids(firstPage));
        assertEquals(3L, firstPage.get("total"), "带关键字时总数是匹配的条数，不是整批的条数");
        assertEquals(List.of(3L), ids(secondPage));
        assertEquals(List.of(), ids(beyond));
        assertEquals(3L, beyond.get("total"));
        assertEquals(List.of(3L), ids(byApprover), "客户名、申请人、审批人任一含关键字就算命中");
        assertEquals(1L, byApprover.get("total"));
        assertEquals(List.of(), ids(nothing));
        assertEquals(0L, nothing.get("total"));
    }

    @Test
    void statsCountMyClaimsByStatusWithinTheVisibleApplicants() {
        stubPage(0L);
        when(scopeResolver.resolveModuleUsers(any(), eq("sea"))).thenReturn(List.of(ME, OTHER));
        when(approvalMapper.selectCount(any())).thenReturn(37L, 12L, 3L, 5L);

        Map<String, Object> data = claim(1, 15, null, null, null, null).getData();

        assertEquals(Map.of("total", 37L, "approved", 12L, "rejected", 3L, "pending", 5L), data.get("stats"));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaQueryWrapper<BizApproval>> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(approvalMapper, times(4)).selectCount(captor.capture());
        List<LambdaQueryWrapper<BizApproval>> queries = captor.getAllValues();
        // 第二格起是三种状态各自的计数；「待审批」那一格数的是状态为 reviewing 的申请
        String[] statuses = {"", "approved", "rejected", "reviewing"};
        for (int i = 0; i < queries.size(); i++) {
            LambdaQueryWrapper<BizApproval> query = queries.get(i);
            String where = query.getSqlSegment();
            assertTrue(where.contains("approval_type = #{"), where);
            assertTrue(where.contains("applicant_id IN ("), "统计只算数据范围内的人：" + where);
            assertTrue(query.getParamNameValuePairs().containsValue("claim"));
            assertTrue(query.getParamNameValuePairs().containsValue(ME));
            assertTrue(query.getParamNameValuePairs().containsValue(OTHER));
            assertEquals(!statuses[i].isEmpty(), where.contains("status = #{"), where);
            if (!statuses[i].isEmpty()) {
                assertTrue(query.getParamNameValuePairs().containsValue(statuses[i]));
            }
        }
    }

    @Test
    void statsCoverEverybodyWhenTheScopeIsUnrestricted() {
        stubPage(0L);
        SecurityUser me = me();
        when(scopeResolver.resolveModuleUsers(any(), eq("sea"))).thenReturn(null);
        when(approvalMapper.selectCount(any())).thenReturn(9L, 4L, 2L, 3L);

        Result<Map<String, Object>> result;
        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::getCurrentUserId).thenReturn(ME);
            security.when(SecurityUtils::getCurrentUser).thenReturn(me);
            result = controller.claimRecords(1, 15, null, null, null, null);
        }

        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaQueryWrapper<BizApproval>> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(approvalMapper, times(4)).selectCount(captor.capture());
        for (LambdaQueryWrapper<BizApproval> query : captor.getAllValues()) {
            assertFalse(query.getSqlSegment().contains("applicant_id"), "不限范围时不按申请人收口：" + query.getSqlSegment());
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> stats = (Map<String, Object>) result.getData().get("stats");
        assertEquals(9L, stats.get("total"));
        verify(scopeResolver).resolveModuleUsers(me, "sea");
    }

    // ==================== 调用与断言用的辅助 ====================

    private Result<Map<String, Object>> claim(int current, int size, String status, String dateFrom, String dateTo,
                                              String keyword) {
        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::getCurrentUserId).thenReturn(ME);
            security.when(SecurityUtils::getCurrentUser).thenReturn(me());
            return controller.claimRecords(current, size, status, dateFrom, dateTo, keyword);
        }
    }

    private static SecurityUser me() {
        SecurityUser user = new SecurityUser();
        user.setUserId(ME);
        user.setUsername("it_claim_viewer");
        return user;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> rows(Map<String, Object> data) {
        return (List<Map<String, Object>>) data.get("records");
    }

    private static List<Long> ids(Map<String, Object> data) {
        return rows(data).stream().map(row -> (Long) row.get("id")).toList();
    }

    /** 分页查询交出去的东西：页码与查询条件 */
    private record CapturedQuery(Page<BizApproval> page, LambdaQueryWrapper<BizApproval> query) {
    }

    @SuppressWarnings("unchecked")
    private CapturedQuery capturedPageQuery() {
        ArgumentCaptor<Page<BizApproval>> page = ArgumentCaptor.forClass(Page.class);
        ArgumentCaptor<LambdaQueryWrapper<BizApproval>> query = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(approvalMapper).selectPage(page.capture(), query.capture());
        return new CapturedQuery(page.getValue(), query.getValue());
    }

    private void stubPage(long total, BizApproval... records) {
        when(approvalMapper.selectPage(any(), any())).thenAnswer(invocation -> {
            Page<BizApproval> page = invocation.getArgument(0);
            page.setRecords(List.of(records));
            page.setTotal(total);
            return page;
        });
    }

    /** 每张申请单的审批节点，按数据库交回来的顺序（节点顺序升序）给 */
    private void stubNodes(Map<Long, List<BizApprovalNode>> nodesByApproval) {
        when(approvalNodeMapper.selectList(any())).thenAnswer(invocation -> {
            LambdaQueryWrapper<BizApprovalNode> query = invocation.getArgument(0);
            // 条件里的参数要到渲染语句时才登记；替身不执行 SQL，先渲染一次才看得到申请单编号
            query.getSqlSegment();
            return nodesByApproval.entrySet().stream()
                    .filter(entry -> query.getParamNameValuePairs().containsValue(entry.getKey()))
                    .map(Map.Entry::getValue)
                    .findFirst()
                    .orElse(List.of());
        });
    }

    private static BizApproval approval(long id, Long customerId, long applicantId, String status,
                                        LocalDateTime createdAt) {
        BizApproval approval = new BizApproval();
        approval.setId(id);
        approval.setApprovalType("claim");
        approval.setApplicantId(applicantId);
        approval.setCustomerId(customerId);
        approval.setStatus(status);
        approval.setCreatedAt(createdAt);
        return approval;
    }

    private static BizApprovalNode node(long approvalId, long approverId, int order, LocalDateTime operatedAt) {
        BizApprovalNode node = new BizApprovalNode();
        node.setApprovalId(approvalId);
        node.setApproverId(approverId);
        node.setNodeOrder(order);
        node.setOperatedAt(operatedAt);
        return node;
    }

    private static BizCustomer customer(long id, String name, String industry) {
        BizCustomer customer = new BizCustomer();
        customer.setId(id);
        customer.setCustomerName(name);
        customer.setIndustry(industry);
        return customer;
    }

    private static SysUser user(long id, String realName) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setRealName(realName);
        return user;
    }
}
