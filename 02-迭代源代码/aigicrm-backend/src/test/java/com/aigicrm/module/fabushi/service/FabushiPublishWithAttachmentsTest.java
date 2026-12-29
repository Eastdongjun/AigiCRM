package com.aigicrm.module.fabushi.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.fabushi.entity.BizFabushiBook;
import com.aigicrm.module.fabushi.entity.BizFabushiPost;
import com.aigicrm.module.fabushi.entity.BizFabushiPostAttachment;
import com.aigicrm.module.fabushi.mapper.BizFabushiBookMapper;
import com.aigicrm.module.fabushi.mapper.BizFabushiCommentMapper;
import com.aigicrm.module.fabushi.mapper.BizFabushiLikeMapper;
import com.aigicrm.module.fabushi.mapper.BizFabushiPostAttachmentMapper;
import com.aigicrm.module.fabushi.mapper.BizFabushiPostMapper;
import com.aigicrm.module.fabushi.mapper.BizFabushiReadStatusMapper;
import com.aigicrm.module.fabushi.mapper.BizFabushiSectionMapper;
import com.aigicrm.module.file.entity.BizFile;
import com.aigicrm.module.file.mapper.BizFileMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.security.SecurityAuditService;
import com.aigicrm.security.SecurityUser;
import com.aigicrm.security.SecurityUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 【TEST-GAP-PC-DEFECTS-DELTA-20261216 5b】发布时一并带附件（{@link FabushiPostService#createData}）：
 * 每一项按事后追加的规则校验、按给的顺序挂到新内容上；写坏的列表在写任何东西之前拒掉；坏的一项停在它那里——
 * 排在它前面的好附件已经写进去了，靠方法上的事务回滚（真库上的回滚见 FabushiPublishAttachmentsIT）。
 */
class FabushiPublishWithAttachmentsTest {

    private final FabushiRecitationService recitationService = mock(FabushiRecitationService.class);
    private final BizFabushiPostMapper postMapper = mock(BizFabushiPostMapper.class);
    private final BizFabushiBookMapper bookMapper = mock(BizFabushiBookMapper.class);
    private final BizFabushiCommentMapper commentMapper = mock(BizFabushiCommentMapper.class);
    private final BizFabushiLikeMapper likeMapper = mock(BizFabushiLikeMapper.class);
    private final BizFabushiReadStatusMapper readStatusMapper = mock(BizFabushiReadStatusMapper.class);
    private final BizFabushiPostAttachmentMapper attachmentMapper = mock(BizFabushiPostAttachmentMapper.class);
    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final BizFileMapper fileMapper = mock(BizFileMapper.class);
    private final SecurityAuditService auditService = mock(SecurityAuditService.class);
    private final FabushiPostService svc = new FabushiPostService(
            postMapper, bookMapper, commentMapper, likeMapper, recitationService, readStatusMapper,
            attachmentMapper, userMapper, fileMapper, auditService,
            mock(BizFabushiSectionMapper.class));

    /** 替身「库」里已经写进去的附件行：插入往里加，查列表、数条数都从这里读——限额才能把同一次请求里前面的也算进去 */
    private final List<BizFabushiPostAttachment> written = new ArrayList<>();
    private MockedStatic<SecurityUtils> sec;

    @BeforeEach
    void setUp() {
        com.baomidou.mybatisplus.core.MybatisConfiguration cfg = new com.baomidou.mybatisplus.core.MybatisConfiguration();
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(cfg, ""),
                BizFabushiPost.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(cfg, ""),
                BizFabushiPostAttachment.class);
        sec = org.mockito.Mockito.mockStatic(SecurityUtils.class);
        SecurityUser u = new SecurityUser();
        u.setUserId(5L);
        sec.when(SecurityUtils::getCurrentUser).thenReturn(u);
        sec.when(SecurityUtils::getCurrentUserId).thenReturn(5L);

        // mock insert 不回填自增 id——补 id；新内容写完后按编号能查回来（限额要看它的类型）
        BizFabushiPost[] lastPost = new BizFabushiPost[1];
        doAnswer(inv -> {
            BizFabushiPost p = inv.getArgument(0);
            p.setId(501L);
            lastPost[0] = p;
            return 1;
        }).when(postMapper).insert(any(BizFabushiPost.class));
        when(postMapper.selectById(501L)).thenAnswer(inv -> lastPost[0]);
        doAnswer(inv -> {
            BizFabushiPostAttachment a = inv.getArgument(0);
            a.setId(900L + written.size());
            written.add(a);
            return 1;
        }).when(attachmentMapper).insert(any(BizFabushiPostAttachment.class));
        when(attachmentMapper.selectList(any())).thenReturn(written);
        when(attachmentMapper.selectCount(any())).thenAnswer(inv -> (long) written.size());
    }

    @AfterEach
    void tearDown() {
        sec.close();
    }

    private static BizFile file(long id, String scope) {
        BizFile f = new BizFile();
        f.setId(id);
        f.setFileName("a.bin");
        f.setFileScope(scope);
        f.setDeleted(0);
        return f;
    }

    private static Map<String, Object> item(long fileId, String type, Integer durationSeconds) {
        Map<String, Object> m = new HashMap<>();
        m.put("fileId", fileId);
        m.put("fileType", type);
        if (durationSeconds != null) m.put("durationSeconds", durationSeconds);
        return m;
    }

    /** 一份发布请求体：随施带一句话；诵读挂一本已通过的书、带标题。attachments 为 null 表示不带这个键 */
    private Map<String, Object> body(String scopeType, Object attachments) {
        if ("songdu".equals(scopeType)) {
            when(bookMapper.selectById(5L)).thenReturn(approvedBook());
        }
        Map<String, Object> m = new HashMap<>();
        m.put("scopeType", scopeType);
        if ("songdu".equals(scopeType)) {
            m.put("bookId", 5L);
            m.put("title", "诵读");
        } else {
            m.put("content", "一句话");
        }
        if (attachments != null) m.put("attachments", attachments);
        return m;
    }

    private static BizFabushiBook approvedBook() {
        BizFabushiBook b = new BizFabushiBook();
        b.setId(5L);
        b.setStatus("approved");
        b.setDeleted(0);
        return b;
    }

    private static List<Map<String, Object>> images(long firstFileId, int howMany) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (int i = 0; i < howMany; i++) {
            items.add(item(firstFileId + i, "image", null));
        }
        return items;
    }

    private BusinessException rejected(Map<String, Object> body) {
        return assertThrows(BusinessException.class, () -> svc.createData(body));
    }

    /** 一行附件写成「内容|文件|类型|第几条|时长」 */
    private static String row(BizFabushiPostAttachment a) {
        return a.getPostId() + "|" + a.getFileId() + "|" + a.getFileType() + "|" + a.getSortOrder() + "|" + a.getDurationSeconds();
    }

    @Test
    void attachmentsInTheBody_areCheckedAndHungOnTheNewPost_inTheOrderGiven() {
        when(fileMapper.selectById(2696L)).thenReturn(file(2696L, "fabushi"));
        when(fileMapper.selectById(2697L)).thenReturn(file(2697L, "fabushi"));

        Map<String, Object> reply = svc.createData(body("suishi", List.of(item(2696L, "image", null), item(2697L, "audio", 12))));

        assertEquals(501L, reply.get("id"), "返回的还是新内容的编号（响应的样子没变）");
        assertEquals(List.of("501|2696|image|0|null", "501|2697|audio|1|12"), written.stream().map(FabushiPublishWithAttachmentsTest::row).toList(),
                "两个附件都挂在新内容下，顺序和给的顺序一样，语音带着时长");
    }

    @Test
    void attachmentUploadedBySomeoneElse_isRefused_403() {
        // 【2026-12-29 P1-4】只能挂本人上传的法布施文件（管理员除外）：防枚举 fileId 把他人的法布施文件挂到自己帖子
        BizFile f = file(2696L, "fabushi");
        f.setUploaderId(99L);
        when(fileMapper.selectById(2696L)).thenReturn(f);
        BusinessException ex = rejected(body("suishi", List.of(item(2696L, "image", null))));
        assertEquals(403, ex.getCode());
        assertEquals("只能使用本人在法布施空间上传的文件", ex.getMessage());
        assertTrue(written.isEmpty());
    }

    @Test
    void withoutTheKey_orWithAnEmptyList_thePostIsWrittenAlone() {
        svc.createData(body("suishi", null));
        svc.createData(body("suishi", List.of()));

        verify(postMapper, times(2)).insert(any(BizFabushiPost.class));
        assertTrue(written.isEmpty(), "没有附件行");
    }

    @Test
    void aGarbledList_isRefused_beforeAnythingIsWritten() {
        BusinessException notAList = rejected(body("suishi", "x"));
        BusinessException notObjects = rejected(body("suishi", List.of(1)));

        assertEquals(400, notAList.getCode());
        assertEquals("附件格式不合法", notAList.getMessage());
        assertEquals("附件格式不合法", notObjects.getMessage());
        verify(postMapper, never()).insert(any(BizFabushiPost.class));
        assertTrue(written.isEmpty());
    }

    @Test
    void aBadItem_stopsRightThere_andTheMethodIsTransactional_soWhatCameBeforeIsTakenBack() throws Exception {
        when(fileMapper.selectById(2696L)).thenReturn(file(2696L, "fabushi"));
        // 2698：查不到文件

        BusinessException ex = rejected(body("suishi", List.of(item(2696L, "image", null), item(2698L, "image", null))));

        assertEquals(404, ex.getCode());
        assertEquals("文件不存在", ex.getMessage());
        assertEquals(1, written.size(), "好附件写了、坏附件那一条没写——已经写的那一行靠事务回滚");
        assertNotNull(FabushiPostService.class.getMethod("createData", Map.class).getAnnotation(Transactional.class),
                "发布方法必须带着事务：没有它，上面那一行就留在库里了");
    }

    @Test
    void aFileOutsideTheFabushiSpace_isRefused() {
        when(fileMapper.selectById(2696L)).thenReturn(file(2696L, "private"));

        BusinessException ex = rejected(body("suishi", List.of(item(2696L, "image", null))));

        assertEquals(400, ex.getCode());
        assertEquals("附件须上传到法布施空间", ex.getMessage());
        assertTrue(written.isEmpty());
    }

    @Test
    void theLimitCountsTheEarlierItemsOfTheSameRequest_andFollowsTheType() {
        when(fileMapper.selectById(anyLong())).thenAnswer(inv -> file(inv.getArgument(0), "fabushi"));

        svc.createData(body("suishi", images(2696L, 9)));
        assertEquals(9, written.size(), "随施：9 张放行");

        written.clear();
        assertEquals("图片已达上限9张", rejected(body("suishi", images(2700L, 10))).getMessage(), "随施：同一次请求里的第 10 张拒");
        assertEquals(9, written.size(), "前 9 张写了、第 10 张没写（真库上这一整次由事务回滚）");

        written.clear();
        svc.createData(body("songdu", images(2696L, 5)));
        assertEquals(5, written.size(), "诵读：5 张放行");

        written.clear();
        assertEquals("图片已达上限5张", rejected(body("songdu", images(2700L, 6))).getMessage(), "诵读：同一次请求里的第 6 张拒");

        written.clear();
        assertEquals("单段语音不得超过5分钟", rejected(body("suishi", List.of(item(2696L, "audio", 301)))).getMessage(), "语音超过 5 分钟");
        assertEquals("附件类型或文件不合法", rejected(body("suishi", List.of(item(2696L, "pdf", null)))).getMessage(), "类型不在三类里");
        assertTrue(written.isEmpty());
    }
}
