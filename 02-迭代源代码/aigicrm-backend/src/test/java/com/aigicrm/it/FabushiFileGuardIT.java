package com.aigicrm.it;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.file.service.FabushiFileGuard;
import com.aigicrm.module.file.service.FileMutationService;
import com.aigicrm.module.system.service.RecycleService;
import com.aigicrm.security.SecurityUser;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 【FABUSHI-FILE-DELETE-GUARD-DELTA-20261218】「被法布施内容引用的文件不许删」在真库上验。
 *
 * <p>替身（{@code FabushiFileGuardTest}、{@code RecycleServiceTest}）只钉「问了哪几张表、拒绝之后动了什么」；
 * 这里验三件替身验不出的事：那条语句在 MySQL 上成不成立、四种引用各自的口径对不对
 * （在回收站的帖子 / 书目还算不算、已删的复诵 / 评论算不算、帖子行没了但附件行还留着算不算——两张表之间没有外键，
 * 这种没主的附件行是可能有的，夹具真的留了一条，并且有一条用例自证它还在），
 * 以及文件中心的删除和回收站的彻底删除走真实链路时确实被挡住、引用移掉以后确实放行。</p>
 *
 * <p>每条会改状态的用例自己建自己要动的行，不依赖用例之间的先后。</p>
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FabushiFileGuardIT extends AbstractRealDbIT {

    private static final int TYPE_COMPANY = 1;
    private static final String FABUSHI = "fabushi";
    private static final String DELETE_FABUSHI_FILE = "fabushi:file:delete";
    private static final LocalDateTime AT = LocalDateTime.of(2026, 1, 1, 0, 0);
    private static final long ATTACHMENT_SIZE = 2048L;
    private static final long STORAGE_USED = 5120L;
    private static final String PURGED = "文件已彻底删除（不可恢复）";

    /** 一种情形：被探的文件，和它应不应受保护 */
    private record Probe(long fileId, boolean referenced) {
    }

    @Autowired
    private FabushiFileGuard guard;
    @Autowired
    private FileMutationService fileMutationService;
    @Autowired
    private RecycleService recycleService;

    private ItFixtures fx;
    private long uploader;
    /** 情形的名字 → 文件与答案 */
    private final Map<String, Probe> probes = new LinkedHashMap<>();

    @BeforeAll
    void seed() {
        fx = newFixtures();
        fx.ensureMainGroup();
        long company = fx.dept("公司", 0, TYPE_COMPANY);
        uploader = fx.user("上传人", company, null, null);

        long post = fx.fabushiPost(uploader, "suishi", "在用的帖子", AT);
        long trashedPost = fx.fabushiPost(uploader, "suishi", "回收站里的帖子", AT);
        long gonePost = fx.fabushiPost(uploader, "suishi", "要清掉的帖子", AT);
        long book = fx.fabushiBook(uploader, "在用的书目", AT);
        long trashedBook = fx.fabushiBook(uploader, "回收站里的书目", AT);

        long attachmentFile = fx.file(uploader, FABUSHI, "帖子附件.jpg", AT);
        long trashedPostAttachmentFile = fx.file(uploader, FABUSHI, "回收站帖子的附件.jpg", AT);
        long gonePostAttachmentFile = fx.file(uploader, FABUSHI, "已清掉帖子的附件.jpg", AT);
        long pdfFile = fx.file(uploader, FABUSHI, "在用书目的.pdf", AT);
        long trashedBookPdfFile = fx.file(uploader, FABUSHI, "回收站书目的.pdf", AT);
        long recitationAudio = fx.file(uploader, FABUSHI, "在用复诵的录音.mp3", AT);
        long trashedRecitationAudio = fx.file(uploader, FABUSHI, "已删复诵的录音.mp3", AT);
        long commentAudio = fx.file(uploader, FABUSHI, "在用语音评论的录音.mp3", AT);
        long trashedCommentAudio = fx.file(uploader, FABUSHI, "已删语音评论的录音.mp3", AT);
        long freeFile = fx.file(uploader, FABUSHI, "没人引用.mp4", AT);

        fx.fabushiPostAttachment(post, "image", attachmentFile);
        fx.fabushiPostAttachment(trashedPost, "image", trashedPostAttachmentFile);
        fx.fabushiPostAttachment(gonePost, "image", gonePostAttachmentFile);
        appJdbc.update("UPDATE biz_fabushi_book SET pdf_file_id = ? WHERE id = ?", pdfFile, book);
        appJdbc.update("UPDATE biz_fabushi_book SET pdf_file_id = ? WHERE id = ?", trashedBookPdfFile, trashedBook);
        long trashedRecitation = fx.fabushiRecitation(post, uploader, trashedRecitationAudio);
        fx.fabushiRecitation(post, uploader, recitationAudio);
        long trashedComment = fx.fabushiComment(post, uploader, "audio", trashedCommentAudio);
        fx.fabushiComment(post, uploader, "audio", commentAudio);

        // 进回收站的：只标删除，行还在（能恢复）
        appJdbc.update("UPDATE biz_fabushi_post SET deleted = 1 WHERE id = ?", trashedPost);
        appJdbc.update("UPDATE biz_fabushi_book SET deleted = 1 WHERE id = ?", trashedBook);
        appJdbc.update("UPDATE biz_fabushi_recitation SET deleted = 1 WHERE id = ?", trashedRecitation);
        appJdbc.update("UPDATE biz_fabushi_comment SET deleted = 1 WHERE id = ?", trashedComment);
        // 帖子行整个没了，附件行留着——两张表之间没有外键，清帖子的时候不一定会带着清附件行。
        // 守卫靠「帖子还在」那半句不再为它保护文件；夹具必须真的留下这条没主的附件行，否则真库上验不到那半句
        appJdbc.update("DELETE FROM biz_fabushi_post WHERE id = ?", gonePost);

        probes.put("在用帖子的附件", new Probe(attachmentFile, true));
        probes.put("在用书目的 PDF", new Probe(pdfFile, true));
        probes.put("在用复诵的录音", new Probe(recitationAudio, true));
        probes.put("在用语音评论的录音", new Probe(commentAudio, true));
        probes.put("在回收站的帖子的附件（帖子能恢复）", new Probe(trashedPostAttachmentFile, true));
        probes.put("在回收站的书目的 PDF（书目能恢复）", new Probe(trashedBookPdfFile, true));
        probes.put("已删复诵的录音（录音自己进了回收站）", new Probe(trashedRecitationAudio, false));
        probes.put("已删语音评论的录音（同上）", new Probe(trashedCommentAudio, false));
        probes.put("帖子行没了、附件行还留着的", new Probe(gonePostAttachmentFile, false));
        probes.put("没有任何内容指向它的文件", new Probe(freeFile, false));
    }

    @AfterAll
    void clean() {
        SecurityContextHolder.clearContext();
        fx.cleanup();
    }

    @Test
    void liveContentProtectsItsFiles() {
        assertProtected("在用帖子的附件", "在用书目的 PDF", "在用复诵的录音", "在用语音评论的录音");
    }

    @Test
    void contentInTheRecycleBinStillProtectsAttachmentsAndPdfs() {
        assertProtected("在回收站的帖子的附件（帖子能恢复）", "在回收站的书目的 PDF（书目能恢复）");
    }

    @Test
    void removedAudioAndContentThatIsGoneProtectNothing() {
        assertNotProtected("已删复诵的录音（录音自己进了回收站）", "已删语音评论的录音（同上）",
                "帖子行没了、附件行还留着的", "没有任何内容指向它的文件");
        assertFalse(guard.isReferencedByFabushiContent(-1L), "不存在的文件");
        assertFalse(guard.isReferencedByFabushiContent(null), "没有编号");
    }

    @Test
    void theFixtureReallyLeftAnAttachmentRowWhosePostIsGone() {
        // 夹具自证：「帖子行没了、附件行还留着」这一条必须真的是没主的附件行——
        // 要是夹具把附件行也删了，上一条用例对「守卫连不连帖子表」就是瞎的（12-18 变异自证时就是这样溜过去的）
        Probe orphan = probes.get("帖子行没了、附件行还留着的");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_fabushi_post_attachment a "
                + "WHERE a.file_id = ? AND NOT EXISTS (SELECT 1 FROM biz_fabushi_post p WHERE p.id = a.post_id)", orphan.fileId()),
                "这一条应当恰好是一条没主的附件行");
    }

    @Test
    void theAnswerDoesNotDependOnWhoIsAsking() {
        // 这一条把全部情形都问一遍：往 probes 里加的行，至少在这里被看到
        Map<String, Runnable> viewers = new LinkedHashMap<>();
        viewers.put("没有登录态（定时任务线程就是这样）", SecurityContextHolder::clearContext);
        viewers.put("别的集团的在用成员", () -> signInAs(uploader, 2L, false));
        viewers.put("带法布施删除码的管理员", () -> signInAs(uploader, ItFixtures.GROUP, true, DELETE_FABUSHI_FILE));
        for (Map.Entry<String, Runnable> viewer : viewers.entrySet()) {
            viewer.getValue().run();
            for (Map.Entry<String, Probe> probe : probes.entrySet()) {
                assertEquals(probe.getValue().referenced(), guard.isReferencedByFabushiContent(probe.getValue().fileId()),
                        viewer.getKey() + "看「" + probe.getKey() + "」");
            }
        }
    }

    @Test
    void deletingFromTheFileCenterIsRefusedWhileReferenced_andSucceedsOnceTheAttachmentIsRemoved() {
        long post = fx.fabushiPost(uploader, "suishi", "附件待删的帖子", AT);
        long file = fx.file(uploader, FABUSHI, "待删的附件.jpg", AT);
        appJdbc.update("UPDATE biz_file SET file_size = ? WHERE id = ?", ATTACHMENT_SIZE, file);
        appJdbc.update("UPDATE sys_user SET storage_used = ? WHERE id = ?", STORAGE_USED, uploader);
        fx.fabushiPostAttachment(post, "image", file);
        signInAs(uploader, ItFixtures.GROUP, true, DELETE_FABUSHI_FILE);

        BusinessException ex = assertThrows(BusinessException.class, () -> fileMutationService.deleteFile(file));

        assertEquals(400, ex.getCode());
        assertTrue(ex.getMessage().contains("法布施内容引用"), "实际: " + ex.getMessage());
        assertEquals(0, deletedFlag(file), "被拒绝时文件不能被标删");
        assertEquals(STORAGE_USED, storageUsed(), "被拒绝时配额不能动");
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_recycle_bin WHERE biz_type = 'file' AND biz_id = ?", file),
                "被拒绝时不进回收站");

        // 在法布施里移除这条附件以后就能删了：进回收站、归还配额
        appJdbc.update("DELETE FROM biz_fabushi_post_attachment WHERE file_id = ?", file);
        assertFalse(guard.isReferencedByFabushiContent(file));

        fileMutationService.deleteFile(file);

        for (Long row : appJdbc.queryForList(
                "SELECT id FROM biz_recycle_bin WHERE biz_type = 'file' AND biz_id = ?", Long.class, file)) {
            fx.cleanupLater("biz_recycle_bin", row);
        }
        assertEquals(1, deletedFlag(file), "引用移掉以后照旧进回收站");
        assertEquals(STORAGE_USED - ATTACHMENT_SIZE, storageUsed(), "照旧归还配额");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_recycle_bin WHERE biz_type = 'file' AND biz_id = ? AND deleted_by = ?",
                file, uploader), "回收站台账里有一行，是本人删的");
    }

    @Test
    void purgingFromTheRecycleBinIsRefusedWhileTheContentCanBeRestored_andAllowedForAudioWhoseRecitationWasRemoved() {
        // 守卫上线之前，这些文件是能被删进回收站的：直接摆成「已在回收站」
        long trashedPost = fx.fabushiPost(uploader, "suishi", "附件已进回收站的帖子", AT);
        long trashedBook = fx.fabushiBook(uploader, "PDF 已进回收站的书目", AT);
        long post = fx.fabushiPost(uploader, "suishi", "录音已进回收站的帖子", AT);
        long postAttachmentFile = fx.file(uploader, FABUSHI, "回收站里的附件.jpg", AT);
        long bookPdfFile = fx.file(uploader, FABUSHI, "回收站里的.pdf", AT);
        long audioFile = fx.file(uploader, FABUSHI, "回收站里的录音.mp3", AT);
        fx.fabushiPostAttachment(trashedPost, "image", postAttachmentFile);
        appJdbc.update("UPDATE biz_fabushi_book SET pdf_file_id = ? WHERE id = ?", bookPdfFile, trashedBook);
        fx.fabushiRecitation(post, uploader, audioFile);
        appJdbc.update("UPDATE biz_fabushi_post SET deleted = 1 WHERE id = ?", trashedPost);
        appJdbc.update("UPDATE biz_fabushi_book SET deleted = 1 WHERE id = ?", trashedBook);
        appJdbc.update("UPDATE biz_fabushi_recitation SET deleted = 1 WHERE post_id = ?", post);
        appJdbc.update("UPDATE biz_file SET deleted = 1, deleted_at = ?, deleted_by = ? WHERE id IN (?, ?, ?)",
                AT, uploader, postAttachmentFile, bookPdfFile, audioFile);

        BusinessException forAttachment = assertThrows(BusinessException.class,
                () -> recycleService.hardDeleteFile(postAttachmentFile));
        BusinessException forPdf = assertThrows(BusinessException.class,
                () -> recycleService.hardDeleteFile(bookPdfFile));

        assertTrue(forAttachment.getMessage().contains("法布施内容引用"), "实际: " + forAttachment.getMessage());
        assertTrue(forPdf.getMessage().contains("法布施内容引用"), "实际: " + forPdf.getMessage());
        assertEquals(1, deletedFlag(postAttachmentFile), "被拒绝时台账要留着（以后恢复帖子要用）");
        assertEquals(1, deletedFlag(bookPdfFile));

        // 复诵已经删了的录音不受保护：照旧可以彻底删除
        assertEquals(PURGED, recycleService.hardDeleteFile(audioFile));
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_file WHERE id = ?", audioFile), "录音的台账行已清掉");
    }

    // ==================== 辅助 ====================

    private void assertProtected(String... cases) {
        for (String name : cases) {
            Probe probe = probes.get(name);
            assertTrue(probe != null && probe.referenced(), "用例点名的情形不存在，或本来就不该受保护：" + name);
            assertTrue(guard.isReferencedByFabushiContent(probe.fileId()), name);
        }
    }

    private void assertNotProtected(String... cases) {
        for (String name : cases) {
            Probe probe = probes.get(name);
            assertTrue(probe != null && !probe.referenced(), "用例点名的情形不存在，或本来就该受保护：" + name);
            assertFalse(guard.isReferencedByFabushiContent(probe.fileId()), name);
        }
    }

    private int deletedFlag(long fileId) {
        return appJdbc.queryForObject("SELECT deleted FROM biz_file WHERE id = ?", Integer.class, fileId);
    }

    private long storageUsed() {
        return appJdbc.queryForObject("SELECT storage_used FROM sys_user WHERE id = ?", Long.class, uploader);
    }

    private long count(String sql, Object... args) {
        return appJdbc.queryForObject(sql, Long.class, args);
    }

    /** 放一个登录态：groupId 为空表示不属于任何集团；admin 表示带管理员角色；其余是要带的权限码 */
    private void signInAs(long userId, Long groupId, boolean admin, String... authorities) {
        SecurityUser user = new SecurityUser();
        user.setUserId(userId);
        user.setUsername(fx.usernameOf(userId));
        user.setCurrentGroupId(groupId);
        user.setGroupIds(groupId == null ? List.of() : List.of(groupId));
        if (admin) {
            user.setRoleCodes(List.of("admin"));
        }
        List<SimpleGrantedAuthority> granted = new ArrayList<>();
        granted.add(new SimpleGrantedAuthority("ROLE_USER"));
        for (String authority : authorities) {
            granted.add(new SimpleGrantedAuthority(authority));
        }
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, granted));
    }
}
