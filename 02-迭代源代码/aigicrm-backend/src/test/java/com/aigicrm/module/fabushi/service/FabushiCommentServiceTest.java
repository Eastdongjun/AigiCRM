package com.aigicrm.module.fabushi.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.fabushi.entity.BizFabushiComment;
import com.aigicrm.module.fabushi.mapper.BizFabushiCommentMapper;
import com.aigicrm.module.file.entity.BizFile;
import com.aigicrm.module.file.mapper.BizFileMapper;
import com.aigicrm.module.system.service.RecycleBinService;
import com.aigicrm.security.SecurityAuditService;
import com.aigicrm.security.SecurityUser;
import com.aigicrm.security.SecurityUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 【FABUSHI-DELTA-20261212 C10 · R3】删评论的矩阵钉：本人删文字评论、本人删语音评论（录音进回收站）、
 * 内容管理员删别人的、别人且没有管理权限 403、评论不属于这张内容 404、评论不在 404、没登录 401。
 */
class FabushiCommentServiceTest {

    private final BizFabushiCommentMapper commentMapper = mock(BizFabushiCommentMapper.class);
    private final BizFileMapper fileMapper = mock(BizFileMapper.class);
    private final SecurityAuditService auditService = mock(SecurityAuditService.class);
    private final RecycleBinService recycleBinService = mock(RecycleBinService.class);
    private final FabushiCommentService svc = new FabushiCommentService(commentMapper, fileMapper, auditService, recycleBinService);

    private MockedStatic<SecurityUtils> sec;

    @BeforeEach
    void setUp() {
        sec = org.mockito.Mockito.mockStatic(SecurityUtils.class);
        SecurityUser u = new SecurityUser();
        u.setUserId(9L);
        sec.when(SecurityUtils::getCurrentUser).thenReturn(u);
    }

    @AfterEach
    void tearDown() {
        sec.close();
    }

    private BizFabushiComment comment(Long id, Long userId, String type, Long audioFileId) {
        BizFabushiComment c = new BizFabushiComment();
        c.setId(id);
        c.setPostId(31L);
        c.setUserId(userId);
        c.setType(type);
        c.setAudioFileId(audioFileId);
        return c;
    }

    @Test
    void remove_ownTextComment_ok_nothingToDoWithFiles() {
        when(commentMapper.selectById(77L)).thenReturn(comment(77L, 9L, "text", null));

        Map<String, Object> removed = svc.removeData(31L, 77L, false);

        assertEquals(77L, removed.get("id"), "返回被删的那条评论的编号");
        verify(commentMapper).deleteById(77L);
        verifyNoInteractions(fileMapper, recycleBinService);
        verify(auditService).permissionChange(eq("fabushi_comment_remove"), eq("post:31 comment:77 by:9"));
    }

    @Test
    void remove_ownAudioComment_ok_theRecordingGoesToTheRecycleBin() {
        when(commentMapper.selectById(77L)).thenReturn(comment(77L, 9L, "audio", 600L));
        BizFile audio = new BizFile();
        audio.setId(600L);
        audio.setFileScope("fabushi");
        when(fileMapper.selectById(600L)).thenReturn(audio);
        ArgumentCaptor<BizFile> patch = ArgumentCaptor.forClass(BizFile.class);

        assertDoesNotThrow(() -> svc.removeData(31L, 77L, false));

        verify(commentMapper).deleteById(77L);
        verify(fileMapper).updateById(patch.capture());
        assertEquals(9L, patch.getValue().getDeletedBy(), "删除人是谁");
        verify(fileMapper).deleteById(600L);
        verify(recycleBinService).record(eq("file"), eq(600L), any(), eq("语音评论删除"), eq("user"));
    }

    @Test
    void remove_byContentManager_ok_somebodyElsesComment_theRecordingGoesToTheManagersRecycleBin() {
        when(commentMapper.selectById(77L)).thenReturn(comment(77L, 8L, "audio", 600L));
        BizFile audio = new BizFile();
        audio.setId(600L);
        audio.setFileScope("fabushi");
        when(fileMapper.selectById(600L)).thenReturn(audio);
        ArgumentCaptor<BizFile> patch = ArgumentCaptor.forClass(BizFile.class);

        assertDoesNotThrow(() -> svc.removeData(31L, 77L, true));

        verify(commentMapper).deleteById(77L);
        verify(fileMapper).updateById(patch.capture());
        assertEquals(9L, patch.getValue().getDeletedBy(), "管理员删别人的：录音进管理员自己的回收站");
        verify(recycleBinService).record(eq("file"), eq(600L), any(), eq("语音评论删除"), eq("user"));
        verify(auditService).permissionChange(eq("fabushi_comment_remove"), eq("post:31 comment:77 by:9"));
    }

    @Test
    void remove_byOtherWithoutManage_403_andNothingIsDeleted() {
        when(commentMapper.selectById(77L)).thenReturn(comment(77L, 8L, "text", null));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> svc.removeData(31L, 77L, false));

        assertEquals(403, ex.getCode());
        assertEquals("只能删除自己的评论", ex.getMessage());
        verify(commentMapper, never()).deleteById(anyLong());
        verifyNoInteractions(fileMapper, recycleBinService, auditService);
    }

    @Test
    void remove_commentOfAnotherPost_404() {
        BizFabushiComment c = comment(77L, 9L, "text", null);
        c.setPostId(99L);
        when(commentMapper.selectById(77L)).thenReturn(c);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> svc.removeData(31L, 77L, false));

        assertEquals(404, ex.getCode());
        assertEquals("评论不存在", ex.getMessage());
        verify(commentMapper, never()).deleteById(anyLong());
    }

    @Test
    void remove_missing_404() {
        when(commentMapper.selectById(77L)).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> svc.removeData(31L, 77L, true));

        assertEquals(404, ex.getCode());
        assertEquals("评论不存在", ex.getMessage());
        verifyNoInteractions(fileMapper, recycleBinService, auditService);
    }

    @Test
    void remove_nobodySignedIn_401_andNothingIsLookedUp() {
        sec.when(SecurityUtils::getCurrentUser).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> svc.removeData(31L, 77L, true));

        assertEquals(401, ex.getCode());
        verifyNoInteractions(commentMapper, fileMapper, recycleBinService, auditService);
    }
}
