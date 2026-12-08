package com.aigicrm.module.common.controller;

import com.aigicrm.common.Result;
import com.aigicrm.module.common.service.PersonPickerService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 【PERSON-PICKER-DELTA-20261208】选人接口的参数归一：页签只能是约定里的几个、编号集合有上限、
 * 不是编号的令牌丢掉。候选集本身在 service 里强制，这里只验「前端传不进来奇怪的东西」。
 */
class PersonPickerControllerTest {

    private final PersonPickerService service = mock(PersonPickerService.class);
    private final PersonPickerController controller = new PersonPickerController(service);

    @Test
    void idsAreParsedDistinctAndInGivenOrder() {
        assertEquals(List.of(3L, 1L, 2L), List.copyOf(PersonPickerController.parseIds("3, 1,2,1", 10)));
    }

    @Test
    void tokensThatAreNotIdsAreDropped() {
        assertEquals(Set.of(5L), PersonPickerController.parseIds("5,abc,,4.5,1e3", 10));
    }

    @Test
    void tooManyIdsAreCapped() {
        StringBuilder raw = new StringBuilder();
        for (long i = 1; i <= 60; i++) {
            raw.append(i).append(',');
        }
        assertEquals(10, PersonPickerController.parseIds(raw.toString(), 10).size(), "超过上限的编号丢掉");
    }

    @Test
    void blankMeansNoIds() {
        assertTrue(PersonPickerController.parseIds(null, 10).isEmpty());
        assertTrue(PersonPickerController.parseIds("  ", 10).isEmpty());
        assertTrue(PersonPickerController.parseIds(" , ", 10).isEmpty());
    }

    @Test
    void usersRejectsAnUnknownTabWithoutTouchingTheService() {
        Result<PersonPickerService.Page> result = controller.users("bogus", null, null, null, null, false, 1, 50);

        assertEquals(400, result.getCode());
        verifyNoInteractions(service);
    }

    @Test
    void usersPassesNormalizedArgumentsToTheService() {
        when(service.users(any())).thenReturn(new PersonPickerService.Page(List.of(), 0, 1, 50, false));

        controller.users("org", 12L, " zs ", "4,4,junk", "9", true, 1, 50);

        ArgumentCaptor<PersonPickerService.Query> captor = ArgumentCaptor.forClass(PersonPickerService.Query.class);
        verify(service).users(captor.capture());
        PersonPickerService.Query query = captor.getValue();
        assertTrue(query.echo(), "带了 ids 就是回显");
        assertEquals("org", query.tab());
        assertEquals(Long.valueOf(12L), query.deptId());
        assertEquals(" zs ", query.keyword(), "关键字原样交给 service 归一");
        assertEquals(Set.of(4L), query.echoIds(), "重复的、不是编号的令牌都去掉");
        assertEquals(Set.of(9L), query.excludeIds());
        assertTrue(query.includeSelf());
        assertEquals(1, query.current());
        assertEquals(50, query.size());
    }

    @Test
    void idsThatParseToNothingStillMeanEcho() {
        when(service.users(any())).thenReturn(new PersonPickerService.Page(List.of(), 0, 1, 50, false));

        controller.users("all", null, null, "abc,1x,,", null, false, 1, 50);
        assertTrue(capturedQuery().echo(), "带了 ids 就只做回显——哪怕一个合法编号都没有，也不退回候选列表");
        assertEquals(Set.of(), capturedQuery().echoIds());
        controller.users("all", null, null, " , ", null, false, 1, 50);
        assertTrue(capturedQuery().echo(), "只有分隔符也算带了 ids");
    }

    @Test
    void missingOrBlankIdsMeansNoEcho() {
        when(service.users(any())).thenReturn(new PersonPickerService.Page(List.of(), 0, 1, 50, false));

        controller.users("all", null, null, null, null, false, 1, 50);
        assertFalse(capturedQuery().echo(), "没带 ids");
        controller.users("all", null, null, "", null, false, 1, 50);
        assertFalse(capturedQuery().echo(), "空串");
        controller.users("all", null, null, "   ", null, false, 1, 50);
        assertFalse(capturedQuery().echo(), "全是空白");
    }

    private PersonPickerService.Query capturedQuery() {
        ArgumentCaptor<PersonPickerService.Query> captor = ArgumentCaptor.forClass(PersonPickerService.Query.class);
        verify(service, atLeastOnce()).users(captor.capture());
        return captor.getValue();
    }

    @Test
    void contextPassesIncludeSelfAndExclusions() {
        controller.context(true, "7,8");

        verify(service).context(true, Set.of(7L, 8L));
    }

    @Test
    void recentReportsWhetherAnythingWasRecorded() {
        when(service.recordRecent(List.of(1L))).thenReturn(1);
        when(service.recordRecent(List.of())).thenReturn(0);

        assertTrue(controller.recordRecent(new PersonPickerController.RecentRequest(List.of(1L))).getData());
        // 请求体里没有编号：当作什么都没选
        assertFalse(controller.recordRecent(new PersonPickerController.RecentRequest(null)).getData());
    }

    @Test
    void recentDropsNullEntriesBeforeRecording() {
        when(service.recordRecent(List.of(1L))).thenReturn(1);

        controller.recordRecent(new PersonPickerController.RecentRequest(java.util.Arrays.asList(1L, null)));

        verify(service).recordRecent(List.of(1L));
    }
}
