package com.aigicrm.module.file.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.DtoShapeChecks;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.common.BusinessException;
import com.aigicrm.module.file.dto.BizFileFolderRequest;
import com.aigicrm.module.file.dto.BizFileFolderResponse;
import com.aigicrm.module.file.dto.BizFileResponse;
import com.aigicrm.module.file.entity.BizFile;
import com.aigicrm.module.file.entity.BizFileFolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 文件门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。接口级的钉比的是发出去的 JSON 和服务收到的参数，
 * 这里补上 JSON 看不出来的那几条：发出去的都是转过的（连文件夹的子夹），不是「类型强转一下、里面还是实体」；
 * 分页对象本身还是服务给的那一个；上传时的落夹规则、空文件的兜底搬过来之后还在；
 * 按存储键取文件时，拿去问「能不能下载」的就是取回来的那一个实体。
 */
class FileFacadeTest {

    private final FileService fileService = mock(FileService.class);
    private final FabushiFolderService fabushiFolderService = mock(FabushiFolderService.class);
    private final FileFacade facade = new FileFacade(fileService, fabushiFolderService);
    private final MockMultipartFile file = new MockMultipartFile("file", "a.txt", "text/plain", new byte[]{1});

    // 上传的落夹规则看登录身份：前后都清一遍，不带别的测试类留在当前线程上的身份进来、也不往外带
    @BeforeEach
    @AfterEach
    void noLogin() {
        SecurityContextHolder.clearContext();
    }

    // ==================== 文件夹 ====================

    @Test
    void folderTree_convertsEveryLevel_nothingOfTheEntityIsLeft_anEmptyOneStaysEmpty() {
        BizFileFolder root = SampleValues.empty(BizFileFolder.class);
        root.setId(1L);
        BizFileFolder child = SampleValues.fill(BizFileFolder.class);
        child.setId(2L);
        child.setChildren(null);
        root.setChildren(List.of(child));
        when(fileService.getFolderTree("private", 7L)).thenReturn(List.of(root));
        when(fileService.getFolderTree("nope", 7L)).thenReturn(List.of());

        List<BizFileFolderResponse> converted = facade.getFolderTree("private", 7L);

        assertEquals(AppJson.tree(List.of(root)), AppJson.tree(converted), "JSON 和原来一样");
        assertSame(BizFileFolderResponse.class, converted.get(0).getChildren().get(0).getClass(), "子夹也是转过的");
        DtoShapeChecks.assertNoEntityInside(converted, BizFileFolder.class);
        assertTrue(facade.getFolderTree("nope", 7L).isEmpty(), "服务给空列表时交回空列表");
    }

    @Test
    void createFolder_handsTheServiceTheBodyReadStraightIntoTheEntity() {
        String body = "{\"folderName\":\"甲\",\"folderType\":\"private\",\"parentId\":0,"
                + "\"children\":[{\"folderName\":\"乙\",\"sortOrder\":4}]}";
        BizFileFolderRequest request = AppJson.mapper().readValue(body, BizFileFolderRequest.class);

        facade.createFolder(request);

        ArgumentCaptor<BizFileFolder> captor = ArgumentCaptor.forClass(BizFileFolder.class);
        verify(fileService).createFolder(captor.capture());
        assertEquals(AppJson.tree(AppJson.mapper().readValue(body, BizFileFolder.class)), AppJson.tree(captor.getValue()),
                "服务应该收到和「把这段请求体直接读成实体」一模一样的对象（连子夹）");
    }

    // ==================== 文件 ====================

    @Test
    void bothLists_keepTheVeryPageObjectTheServiceGave_andSwapEveryRecord() {
        List<BizFile> rows = List.of(SampleValues.fill(BizFile.class));
        Page<BizFile> servicePage = new Page<>(2, 5, 41);
        servicePage.setRecords(rows);
        // 「分享给我的」另给一个分页对象：真跑时服务每次给的都是新的；同一个对象转完一次，记录已经不是实体了
        Page<BizFile> sharedPage = new Page<>(2, 5, 41);
        sharedPage.setRecords(rows);
        when(fileService.pageFiles(2, 5, 3L, "private", "关键", 7L)).thenReturn(servicePage);
        when(fileService.pageSharedToMe(2, 5, "关键")).thenReturn(sharedPage);
        when(fileService.pageSharedToMe(1, 10, null)).thenReturn(null);

        IPage<BizFileResponse> mine = facade.pageFiles(2, 5, 3L, "private", "关键", 7L);
        IPage<BizFileResponse> shared = facade.pageSharedToMe(2, 5, "关键");

        assertSame(servicePage, mine, "分页对象本身还是服务给的那一个");
        assertSame(sharedPage, shared, "「分享给我的」也是");
        assertEquals(AppJson.tree(rows), AppJson.tree(mine.getRecords()), "记录换成转过的，JSON 和原来一样");
        assertEquals(AppJson.tree(rows), AppJson.tree(shared.getRecords()));
        DtoShapeChecks.assertNoEntityInside(mine.getRecords(), BizFile.class);
        assertEquals(41, mine.getTotal(), "总数不动");
        assertNull(facade.pageSharedToMe(1, 10, null), "服务给 null 时交回 null");
    }

    @Test
    void upload_handsTheFileToTheService_andSendsBackWhatItReturns() {
        BizFile stored = SampleValues.fill(BizFile.class);
        when(fileService.upload(file, 3L, "private")).thenReturn(stored);

        BizFileResponse made = facade.upload(file, 3L, "private");

        assertEquals(AppJson.tree(stored), AppJson.tree(made));
        DtoShapeChecks.assertNoEntityInside(made, BizFile.class);
    }

    @Test
    void upload_withAnEmptyFile_isRefusedBeforeReachingTheService() {
        MockMultipartFile empty = new MockMultipartFile("file", "空的.txt", "text/plain", new byte[0]);

        BusinessException refused = assertThrows(BusinessException.class, () -> facade.upload(empty, null, "private"));

        assertEquals(400, refused.getCode());
        assertEquals("请选择要上传的文件", refused.getMessage());
        verifyNoInteractions(fileService, fabushiFolderService);
    }

    @Test
    void upload_intoFabushiSpace_followsTheFolderRules() {
        when(fabushiFolderService.shareFolderId()).thenReturn(11L);
        when(fabushiFolderService.isSystemFolder(5L)).thenReturn(false);
        when(fabushiFolderService.isSystemFolder(12L)).thenReturn(true);
        when(fabushiFolderService.isSystemFolder(13L)).thenReturn(true);
        when(fabushiFolderService.bookFolderId()).thenReturn(12L);

        facade.upload(file, null, "fabushi");
        verify(fileService).upload(file, 11L, "fabushi");

        BusinessException ordinary = assertThrows(BusinessException.class, () -> facade.upload(file, 5L, "fabushi"));
        assertEquals("法布施空间仅接受系统文件夹（书籍/分享心得）", ordinary.getMessage());

        BusinessException book = assertThrows(BusinessException.class, () -> facade.upload(file, 12L, "fabushi"));
        assertEquals(403, book.getCode());
        assertEquals("书籍文件夹仅限书目管理挂载 PDF 上传", book.getMessage());

        facade.upload(file, 13L, "fabushi");
        verify(fileService).upload(file, 13L, "fabushi");
        verify(fileService, never()).upload(file, 5L, "fabushi");
    }

    @Test
    void replace_withAnEmptyFile_isRefused_otherwiseSendsBackWhatTheServiceReturns() {
        MockMultipartFile empty = new MockMultipartFile("file", "空的.txt", "text/plain", new byte[0]);
        BusinessException refused = assertThrows(BusinessException.class, () -> facade.replaceFile(9L, empty));
        assertEquals("请选择要替换的文件", refused.getMessage());

        BizFile replaced = SampleValues.fill(BizFile.class);
        when(fileService.replaceFile(9L, file)).thenReturn(replaced);

        assertEquals(AppJson.tree(replaced), AppJson.tree(facade.replaceFile(9L, file)));
        verify(fileService, never()).replaceFile(9L, empty);
    }

    @Test
    void rollback_passesBothNumbersThrough_andSendsBackWhatTheServiceReturns() {
        BizFile rolled = SampleValues.fill(BizFile.class);
        when(fileService.rollbackToVersion(9L, 2)).thenReturn(rolled);

        assertEquals(AppJson.tree(rolled), AppJson.tree(facade.rollbackToVersion(9L, 2)));
        DtoShapeChecks.assertNoEntityInside(facade.rollbackToVersion(9L, 2), BizFile.class);
    }

    @Test
    void publicFileByKey_aMissingRowStaysNull_otherwiseItsConverted() {
        assertNull(facade.publicFileByKey("public/nope.txt"), "查不到回 null");

        BizFile row = SampleValues.fill(BizFile.class);
        when(fileService.getPublicFileByKey("public/7/a.txt")).thenReturn(row);

        assertEquals(AppJson.tree(row), AppJson.tree(facade.publicFileByKey("public/7/a.txt")));
    }

    @Test
    void keyedFile_looksTheFileUpThenAsksWithThatVeryFile_aMissingOneIsNull() {
        BizFile row = SampleValues.fill(BizFile.class);
        when(fileService.getFileByKey("private/7/a.txt")).thenReturn(row);
        when(fileService.canDownloadFile(row, 7L)).thenReturn(true);

        FileFacade.KeyedFile keyed = facade.keyedFileFor("private/7/a.txt", 7L);

        assertTrue(keyed.downloadable());
        assertEquals(AppJson.tree(row), AppJson.tree(keyed.file()));
        InOrder inOrder = inOrder(fileService);
        inOrder.verify(fileService).getFileByKey("private/7/a.txt");
        inOrder.verify(fileService).canDownloadFile(row, 7L);

        assertNull(facade.keyedFileFor("private/7/nope.txt", 7L), "查不到回 null");
        verify(fileService, times(1)).canDownloadFile(any(), any());
    }
}
