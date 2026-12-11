package com.aigicrm.module.reminder.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.DtoShapeChecks;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.module.reminder.dto.BizReminderResponse;
import com.aigicrm.module.reminder.entity.BizReminder;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 提醒门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。接口级的钉比的是发出去的 JSON，
 * 这里补上 JSON 看不出来的那两条：分页对象本身还是服务给的那一个（只换了记录）；
 * 记录都是转过的，不是「类型强转一下、里面还是实体」。
 */
class ReminderFacadeTest {

    private final ReminderService reminderService = mock(ReminderService.class);
    private final ReminderFacade facade = new ReminderFacade(reminderService);

    @Test
    void page_keepsTheVeryPageObjectTheServiceGave_andSwapsEveryRecord() {
        List<BizReminder> rows = List.of(SampleValues.fill(BizReminder.class), SampleValues.fill(BizReminder.class));
        Page<BizReminder> servicePage = new Page<>(2, 5, 41);
        servicePage.setRecords(rows);
        when(reminderService.page(2, 5, "expire", "关键", 7L, 8L, "pending", 9L)).thenReturn(servicePage);

        IPage<BizReminderResponse> converted = facade.page(
                new ReminderFacade.PageQuery(2, 5, "expire", "关键", 7L, 8L, "pending", 9L));

        assertSame(servicePage, converted, "分页对象本身还是服务给的那一个");
        assertEquals(AppJson.tree(rows), AppJson.tree(converted.getRecords()), "记录换成转过的，JSON 和原来一样");
        DtoShapeChecks.assertNoEntityInside(converted.getRecords(), BizReminder.class);
        assertEquals(41, converted.getTotal(), "总数不动");
    }

    @Test
    void page_withoutRecords_staysAsTheServiceGaveIt_aMissingPageStaysNull() {
        Page<BizReminder> empty = new Page<>(1, 15);
        when(reminderService.page(1, 15, null, null, null, null, null, null)).thenReturn(empty);
        when(reminderService.page(1, 15, "x", null, null, null, null, null)).thenReturn(null);

        IPage<BizReminderResponse> converted = facade.page(new ReminderFacade.PageQuery(1, 15, null, null, null, null, null, null));

        assertSame(empty, converted, "没有记录的分页对象原样交回");
        assertEquals(0, converted.getRecords().size(), "空列表转完还是空的");
        assertNull(facade.page(new ReminderFacade.PageQuery(1, 15, "x", null, null, null, null, null)), "服务给 null 时交回 null");
    }

    @Test
    void everyParameter_reachesTheServiceByItsPosition() {
        facade.page(new ReminderFacade.PageQuery(3, 7, "follow", "名", 11L, 12L, "processed", 13L));

        verify(reminderService).page(3, 7, "follow", "名", 11L, 12L, "processed", 13L);
    }

    @Test
    void toResponse_copiesEveryField_nullStaysNull() {
        BizReminder reminder = SampleValues.fill(BizReminder.class);

        BizReminderResponse response = ReminderFacade.toResponse(reminder);

        assertEquals(AppJson.tree(reminder), AppJson.tree(response));
        assertNull(ReminderFacade.toResponse(null));
    }
}
