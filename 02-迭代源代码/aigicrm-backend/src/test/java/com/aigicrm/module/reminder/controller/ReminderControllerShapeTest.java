package com.aigicrm.module.reminder.controller;

import com.aigicrm.architecture.dto.ControllerHttpSupport;
import com.aigicrm.architecture.dto.ControllerJsonPins;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.module.reminder.entity.BizReminder;
import com.aigicrm.module.reminder.service.ReminderService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 提醒七个接口对外的行为（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210，清控制器之前先钉）：
 * 两个带查询条件的分页、详情、待处理数、批量生成、处理、删除。
 * 搬之前，服务给的分页对象原样发出去；搬之后，分页对象上的记录经门面换成 Response，分页对象本身还是那个。
 * 这个文件在两种情况下都原样跑、一个字不改——所以每个查询参数都按名字验一遍，默认值也验。
 * 完整环境里的那一层另见 {@code ReminderControllerFullEnvIT}。
 */
class ReminderControllerShapeTest {

    private static final String BASE = "/api/reminder";
    private static final String EXPIRING = BASE + "/expiring-list";
    private static final String LIST = BASE + "/list";

    private final ReminderService reminderService = mock(ReminderService.class);
    private final MockMvc mockMvc =
            ControllerHttpSupport.mockMvc(ReminderController.class, Map.of(ReminderService.class, reminderService));

    // ==================== 读 ====================

    @Test
    void expiringList_isSentExactlyAsTheServiceGivesIt_withEveryParameterByItsName() {
        Page<Map<String, Object>> servicePage = new Page<>(2, 5);
        servicePage.setRecords(List.of(Map.of("customerId", 3L, "customerName", "样本客户")));
        servicePage.setTotal(11);
        when(reminderService.expiringPage(2, 5, "关键", 7L, 8L, 9L)).thenReturn(servicePage);

        ControllerJsonPins.assertDataIs(servicePage, mockMvc, get(EXPIRING)
                .param("current", "2").param("size", "5").param("keyword", "关键")
                .param("officeId", "7").param("ownerId", "8").param("deptId", "9"), "到期提醒分页应是服务给的那个对象");
    }

    @Test
    void expiringList_withoutParameters_usesTheDefaults() {
        Page<Map<String, Object>> servicePage = new Page<>(1, 15);
        when(reminderService.expiringPage(1, 15, null, null, null, null)).thenReturn(servicePage);

        ControllerJsonPins.assertDataIs(servicePage, mockMvc, get(EXPIRING), "不带条件时页码 1、每页 15");
    }

    @Test
    void page_isSentExactlyAsTheServiceGivesIt_withEveryParameterByItsName() {
        Page<BizReminder> servicePage = new Page<>(3, 20);
        servicePage.setRecords(List.of(SampleValues.fill(BizReminder.class)));
        servicePage.setTotal(41);
        when(reminderService.page(3, 20, "protect", "关键", 7L, 8L, "pending", 9L)).thenReturn(servicePage);

        ControllerJsonPins.assertDataIs(servicePage, mockMvc, get(LIST)
                .param("current", "3").param("size", "20").param("type", "protect").param("keyword", "关键")
                .param("officeId", "7").param("ownerId", "8").param("status", "pending").param("deptId", "9"),
                "提醒列表分页应是服务给的那个对象");
    }

    @Test
    void page_withoutParameters_usesTheDefaults() {
        Page<BizReminder> servicePage = new Page<>(1, 15);
        when(reminderService.page(1, 15, null, null, null, null, null, null)).thenReturn(servicePage);

        ControllerJsonPins.assertDataIs(servicePage, mockMvc, get(LIST), "不带条件时页码 1、每页 15");
    }

    @Test
    void detail_isSentExactlyAsTheServiceGivesIt() {
        Map<String, Object> detail = Map.of("id", 7L, "customerName", "样本客户", "status", "pending");
        when(reminderService.detail(7L)).thenReturn(detail);

        ControllerJsonPins.assertDataIs(detail, mockMvc, get(BASE + "/7"), "详情应是服务给的那个对象");

        when(reminderService.detail(8L)).thenReturn(null);
        ControllerJsonPins.assertDataIs(null, mockMvc, get(BASE + "/8"), "服务找不到时应原样发 null");
    }

    @Test
    void pendingCount_isSentExactlyAsTheServiceGivesIt() {
        when(reminderService.pendingCount()).thenReturn(12L);

        ControllerJsonPins.assertDataIs(12L, mockMvc, get(BASE + "/pending-count"), "待处理数应是服务给的那个数");

        when(reminderService.pendingCount()).thenReturn(0L);
        ControllerJsonPins.assertDataIs(0L, mockMvc, get(BASE + "/pending-count"), "没有待处理的是 0，不是 null");
    }

    // ==================== 写 ====================

    @Test
    void ensureExpiring_justCallsTheService() {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, post(BASE + "/ensure-expiring"));

        ControllerJsonPins.assertEmptySuccess(result, "生成成功、不带数据");
        verify(reminderService).ensureExpiring();
    }

    @Test
    void process_passesTheIdThrough() {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, post(BASE + "/7/process"));

        ControllerJsonPins.assertEmptySuccess(result, "处理成功、不带数据");
        verify(reminderService).process(7L);
    }

    @Test
    void delete_passesTheIdAndTheReasonThrough() {
        MockHttpServletRequestBuilder withReason = delete(BASE + "/7").param("reason", "样本原因");
        ControllerJsonPins.assertEmptySuccess(ControllerHttpSupport.perform(mockMvc, withReason), "删除成功、不带数据");
        verify(reminderService).delete(7L, "样本原因");

        // 不带原因就是 null，由服务自己兜底
        ControllerJsonPins.assertEmptySuccess(ControllerHttpSupport.perform(mockMvc, delete(BASE + "/7")), "删除成功、不带数据");
        verify(reminderService).delete(7L, null);
    }
}
