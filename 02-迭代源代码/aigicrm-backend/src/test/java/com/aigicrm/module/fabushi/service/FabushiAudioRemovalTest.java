package com.aigicrm.module.fabushi.service;

import com.aigicrm.module.file.entity.BizFile;
import com.aigicrm.module.file.mapper.BizFileMapper;
import com.aigicrm.module.system.service.RecycleBinService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 【FABUSHI-DELTA-20261212 C9】「录音进回收站」抽成一处之后的钉（3 条）。
 * 期望是从 FabushiRecitationTest 里移除那几条搬过来的，另加一条「文件上标了删除人和时间」。
 */
class FabushiAudioRemovalTest {

    private final BizFileMapper fileMapper = mock(BizFileMapper.class);
    private final RecycleBinService recycleBinService = mock(RecycleBinService.class);

    private BizFile file(int deleted) {
        BizFile f = new BizFile();
        f.setId(600L);
        f.setFileName("recite.mp3");
        f.setFileSize(4096L);
        f.setFileScope("fabushi");
        f.setUploaderId(8L);
        f.setDeleted(deleted);
        return f;
    }

    @Test
    void aFileThatIsStillThere_isMarkedWithWhoDeletedItAndWhen_theRowIsRemoved_andTheRecycleBinGetsALine() {
        when(fileMapper.selectById(600L)).thenReturn(file(0));
        ArgumentCaptor<BizFile> patch = ArgumentCaptor.forClass(BizFile.class);
        ArgumentCaptor<Map<String, Object>> snapshot = ArgumentCaptor.captor();

        // 删除人（9）故意和上传者（8）不是同一个，原因也故意不用「复诵移除」：写死哪一个都会在这里露出来
        FabushiAudioRemoval.moveToRecycleBin(fileMapper, recycleBinService, 600L, 9L, "测试原因");

        verify(fileMapper).updateById(patch.capture());
        assertEquals(600L, patch.getValue().getId(), "标的是这一个文件");
        assertEquals(9L, patch.getValue().getDeletedBy(), "删除人是谁（录音进的是这个人的回收站）");
        assertNotNull(patch.getValue().getDeletedAt(), "删除时间");
        verify(fileMapper).deleteById(600L);
        verify(recycleBinService).record(eq("file"), eq(600L), snapshot.capture(), eq("测试原因"), eq("user"));
        assertEquals(600L, snapshot.getValue().get("id"), "回收站那一行里的编号（搬过来时存的就是数，其余几项是文字）");
        assertEquals("recite.mp3", snapshot.getValue().get("fileName"), "回收站那一行里的文件名");
        assertEquals("4096", snapshot.getValue().get("fileSize"), "回收站那一行里的大小");
        assertEquals("fabushi", snapshot.getValue().get("fileScope"), "回收站那一行里的空间");
        assertEquals("8", snapshot.getValue().get("uploaderId"), "回收站那一行里的上传者（是传文件的人，不是删的人）");
        assertEquals(5, snapshot.getValue().size(), "回收站那一行就这五项");
    }

    @Test
    void aFileThatIsAlreadyGone_doesNothing() {
        when(fileMapper.selectById(600L)).thenReturn(null);

        FabushiAudioRemoval.moveToRecycleBin(fileMapper, recycleBinService, 600L, 9L, "复诵移除");

        verify(fileMapper, never()).updateById(any(BizFile.class));
        verify(fileMapper, never()).deleteById(anyLong());
        verifyNoInteractions(recycleBinService);
    }

    @Test
    void aFileThatWasDeletedBefore_isNotProcessedAgain() {
        when(fileMapper.selectById(600L)).thenReturn(file(1));

        FabushiAudioRemoval.moveToRecycleBin(fileMapper, recycleBinService, 600L, 9L, "复诵移除");

        verify(fileMapper, never()).updateById(any(BizFile.class));
        verify(fileMapper, never()).deleteById(anyLong());
        verifyNoInteractions(recycleBinService);
    }
}
