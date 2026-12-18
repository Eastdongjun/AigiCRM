package com.aigicrm.module.file.service;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 【FABUSHI-FILE-DELETE-GUARD-DELTA-20261218】文件是不是被法布施内容引用——替身只钉「问的是什么」：
 * 一条语句问四张表、哪几张带「没删」、哪几张不带、值是不是参数绑定。
 * 判定结果本身在真库上验（{@code FabushiFileGuardIT}），替身验不出 SQL 在 MySQL 上成不成立。
 */
class FabushiFileGuardTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final FabushiFileGuard guard = new FabushiFileGuard(jdbc);

    @Test
    void asksTheFourTablesInOneStatement() {
        when(jdbc.queryForObject(anyString(), eq(Boolean.class), any(Object[].class))).thenReturn(false);

        guard.isReferencedByFabushiContent(77L);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForObject(sql.capture(), eq(Boolean.class), any(Object[].class));
        String statement = sql.getValue();
        for (String table : List.of("biz_fabushi_post_attachment", "biz_fabushi_book", "biz_fabushi_recitation", "biz_fabushi_comment")) {
            assertTrue(statement.contains(table), "四张表都要问，缺了：" + table + "；语句：" + statement);
        }
        // 帖子那一条件连着帖子表：帖子行不在了就不再为它保护文件
        assertTrue(statement.contains("JOIN biz_fabushi_post p ON p.id = a.post_id"), statement);
        // 复诵、语音评论只算没删的
        assertTrue(statement.contains("r.audio_file_id = ? AND r.deleted = 0"), statement);
        assertTrue(statement.contains("c.audio_file_id = ? AND c.deleted = 0"), statement);
        // 帖子附件、书目 PDF 不带删除条件：在回收站的帖子、书目还能恢复，照样保护
        assertFalse(statement.contains("a.deleted"), statement);
        assertFalse(statement.contains("b.deleted"), statement);
        assertFalse(statement.contains("p.deleted"), statement);
        // 文件编号不拼进语句
        assertFalse(statement.contains("77"), statement);
    }

    @Test
    void passesTheSameFileIdToEveryCondition() {
        when(jdbc.queryForObject(anyString(), eq(Boolean.class), any(Object[].class))).thenReturn(false);

        guard.isReferencedByFabushiContent(77L);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).queryForObject(anyString(), eq(Boolean.class), args.capture());
        assertEquals(List.of(77L, 77L, 77L, 77L), List.of(args.getValue()), "四个条件用的应是同一个文件编号");
    }

    @Test
    void nullFileIdIsNeverReferencedAndNeverAsksTheDatabase() {
        assertFalse(guard.isReferencedByFabushiContent(null));

        verifyNoInteractions(jdbc);
    }

    @Test
    void theDatabaseAnswerDecides_andNoAnswerCountsAsNotReferenced() {
        when(jdbc.queryForObject(anyString(), eq(Boolean.class), any(Object[].class)))
                .thenReturn(true, false, null);

        assertTrue(guard.isReferencedByFabushiContent(1L));
        assertFalse(guard.isReferencedByFabushiContent(1L));
        assertFalse(guard.isReferencedByFabushiContent(1L), "查不到结果（空）不能当成「被引用」抛空指针，也不能当成真");
    }
}
