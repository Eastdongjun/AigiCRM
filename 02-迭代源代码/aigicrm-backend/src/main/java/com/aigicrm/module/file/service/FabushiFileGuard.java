package com.aigicrm.module.file.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 文件是不是还被法布施内容引用着（帖子附件 / 复诵录音 / 语音评论的录音 / 书目的 PDF）的判定。
 *
 * <p>【FABUSHI-FILE-DELETE-GUARD-DELTA-20261218】和 {@link FileEvidenceGuard}（激励佐证）是一对。
 * 激励那边早有「被引用就不许替换、不许彻底删除」，法布施这边此前没有任何保护：帖子附件、复诵录音、
 * 语音评论的录音、书目的 PDF 都能从文件中心删掉，也能从回收站彻底删掉，留下悬挂引用
 * （帖子里附件点不开、语音放不了、书打不开）。文件中心的删除、回收站的彻底删除、回收站的到期清理
 * 三处都先问这里。</p>
 *
 * <p>口径：</p>
 * <ul>
 *   <li>帖子附件：附件行在、<b>并且那条帖子还在</b>就算。在回收站的帖子也算——帖子能恢复，恢复后附件得还在。
 *       带上「帖子还在」是因为帖子从库里清掉之后附件行未必跟着删，帖子都没了就不该再为它保护文件；</li>
 *   <li>书目 PDF：书目行在就算。在回收站的书目也算，道理同上；</li>
 *   <li>复诵录音、语音评论的录音：只算没删的——删复诵、删评论的时候录音自己就进了回收站，不需要再保护。</li>
 * </ul>
 *
 * <p>用 JdbcTemplate 直接查，不走实体：到期清理在定时任务线程里跑，那里没有登录态，实体查询会被集团过滤改成恒空。
 * 这里不带集团条件，宁可多保护。</p>
 */
@Service
@RequiredArgsConstructor
public class FabushiFileGuard {

    /**
     * 四个条件写在同一条语句里；文件编号走参数绑定，四处都是同一个值。
     * native-sql-audit[1]: 「这个文件能不能删」是保护性判断，按「有引用就拦」取宽口径，刻意不按集团收窄——
     * 多拦只会不删，少拦才可能删掉别人正在用的文件。被查的五张表（帖子、附件、书目、复诵、语音评论）只按文件编号
     * 查「有没有引用」，不返回业务行；它们都在租户白名单里（MybatisPlusConfig，同 isFabushiCommunityFile）。
     */
    private static final String REFERENCED_SQL = """
            SELECT EXISTS(SELECT 1 FROM biz_fabushi_post_attachment a
                              JOIN biz_fabushi_post p ON p.id = a.post_id
                             WHERE a.file_id = ?)
                OR EXISTS(SELECT 1 FROM biz_fabushi_book b WHERE b.pdf_file_id = ?)
                OR EXISTS(SELECT 1 FROM biz_fabushi_recitation r
                             WHERE r.audio_file_id = ? AND r.deleted = 0)
                OR EXISTS(SELECT 1 FROM biz_fabushi_comment c
                             WHERE c.audio_file_id = ? AND c.deleted = 0)
            """;

    private final JdbcTemplate jdbc;

    /** 这个文件有没有被法布施内容引用。文件编号为空一律算没有，也不去问数据库。 */
    public boolean isReferencedByFabushiContent(Long fileId) {
        if (fileId == null) {
            return false;
        }
        Boolean referenced = jdbc.queryForObject(REFERENCED_SQL, Boolean.class, fileId, fileId, fileId, fileId);
        return Boolean.TRUE.equals(referenced);
    }
}
