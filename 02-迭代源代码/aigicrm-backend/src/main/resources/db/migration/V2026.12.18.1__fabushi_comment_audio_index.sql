-- 【FABUSHI-FILE-DELETE-GUARD-DELTA-20261218】法布施语音评论的录音文件列加索引。
-- 背景：「被法布施内容引用的文件不许删」这道守卫（FabushiFileGuard）每次都要按文件编号查四张表。
--   帖子附件、复诵、书目三张表的文件列建表时就有索引（idx_fb_att_file / idx_fb_recite_audio / idx_fb_book_pdf），
--   只有语音评论这张没有——每次判都要把 biz_fabushi_comment 整表扫一遍。
-- 做法：先到 information_schema 里按名字查，已存在就跳过，不存在才建（与 V2026.12.08.1 同一个写法）。
-- 只加索引，不动数据，不动列。
-- 回滚：DROP INDEX idx_fb_cmt_audio ON biz_fabushi_comment;（回滚后守卫照样工作，只是这一张表又变回全表扫）

SET @idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_fabushi_comment'
    AND INDEX_NAME = 'idx_fb_cmt_audio');
SET @sql := IF(@idx = 0,
  'ALTER TABLE biz_fabushi_comment ADD INDEX idx_fb_cmt_audio (audio_file_id)',
  'SELECT ''idx_fb_cmt_audio 已存在''');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;
