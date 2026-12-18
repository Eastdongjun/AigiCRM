package com.aigicrm.it;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 【FABUSHI-FILE-DELETE-GUARD-DELTA-20261218】给 {@code biz_fabushi_comment.audio_file_id} 加索引的那支迁移：
 * 空库重放完索引在、只建在录音文件这一列上；库里已经有了再跑一遍什么都不变；库里没有（被人删了）再跑一遍会补回来。
 *
 * <p>索引为什么要有：{@code FabushiFileGuard} 每判一次都要按这一列查语音评论表，另外三张表的文件列建表时就有索引。</p>
 */
class FabushiCommentAudioIndexMigrationIT extends AbstractRealDbIT {

    private static final String MIGRATION = "V2026.12.18.1__fabushi_comment_audio_index.sql";
    private static final String INDEX = "idx_fb_cmt_audio";

    @Test
    void theChainLeavesOneIndexOnTheAudioFileColumn() {
        assertEquals(List.of("audio_file_id"), indexedColumns(), "重放完整条迁移链之后，这个索引应在、且只在录音文件这一列上");
    }

    @Test
    void runningItAgainWhereTheIndexAlreadyExistsChangesNothing() {
        String fakeVersion = "9999.99.99.31";
        try {
            List<String> before = indexedColumns();

            EmptyDbReplayer.rerunAlone(ENV, migrationFile(), fakeVersion);

            assertEquals(before, indexedColumns(), "已有索引时再跑一遍不应报错、也不应多出一个");
        } finally {
            // 这一行历史只是这次重跑留下的，删掉，库里只留真正的重放记录
            ENV.admin().update("DELETE FROM flyway_schema_history WHERE version = ?", fakeVersion);
        }
    }

    @Test
    void runningItWhereTheIndexIsMissingCreatesIt() {
        String fakeVersion = "9999.99.99.32";
        String rescueVersion = "9999.99.99.33";
        try {
            ENV.admin().update("DROP INDEX idx_fb_cmt_audio ON biz_fabushi_comment");
            assertEquals(List.of(), indexedColumns(), "索引应已删掉（少了说明前面的断言没在看真的索引）");

            EmptyDbReplayer.rerunAlone(ENV, migrationFile(), fakeVersion);

            assertEquals(List.of("audio_file_id"), indexedColumns(), "库里没有索引时，这支迁移应把它建出来");
        } finally {
            // 半路断言失败时索引可能还缺着：再跑一遍把它补回来，免得后面的用例类在没有这个索引的库上跑
            if (indexedColumns().isEmpty()) {
                EmptyDbReplayer.rerunAlone(ENV, migrationFile(), rescueVersion);
            }
            ENV.admin().update("DELETE FROM flyway_schema_history WHERE version IN (?, ?)", fakeVersion, rescueVersion);
        }
    }

    // ==================== 辅助 ====================

    private Path migrationFile() {
        Path migration = ENV.mainResources().resolve("db/migration/" + MIGRATION);
        assertTrue(Files.isRegularFile(migration), () -> "找不到这支迁移：" + migration);
        return migration;
    }

    /** 这个索引盖着的列（按列在索引里的顺序） */
    private List<String> indexedColumns() {
        return appJdbc.queryForList("SELECT COLUMN_NAME FROM information_schema.STATISTICS "
                + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_fabushi_comment' "
                + "AND INDEX_NAME = ? ORDER BY SEQ_IN_INDEX", String.class, INDEX);
    }
}
