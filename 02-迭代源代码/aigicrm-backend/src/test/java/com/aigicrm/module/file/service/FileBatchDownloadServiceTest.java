package com.aigicrm.module.file.service;

import com.aliyun.oss.OSS;
import com.aigicrm.common.BusinessException;
import com.aigicrm.config.OssConfig;
import com.aigicrm.module.file.entity.BizFile;
import com.aigicrm.module.file.entity.BizFileFolder;
import com.aigicrm.module.file.mapper.BizFileFolderMapper;
import com.aigicrm.module.file.mapper.BizFileMapper;
import com.aigicrm.module.file.mapper.BizFileShareMapper;
import com.aigicrm.module.file.mapper.BizFileVersionMapper;
import com.aigicrm.module.incentive.mapper.BizIncentiveRecordMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.security.SecurityUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 【FILE-DOWNLOAD-SCOPE-ALIGN-DELTA-20261218】批量下载和单个下载是同一处判定。
 *
 * <p>修之前批量下载自己问一遍「文件夹下载权限」，不看夹内文件的下载开关（单个下载回「仅预览」的文件，批量照样
 * 打进包里），也不认「分享给我」（单个下得到，批量被剔掉）。修之后只问 {@link FileQueryService#canDownloadFile}。</p>
 *
 * <p>装配走 {@code FileServiceFixture}：批量下载 bean 是 FileService 里那一个真实的，判定链一路是真的，
 * 只有文件夹权限服务和数据访问是替身；文件内容落在用例自己的临时目录里。</p>
 */
class FileBatchDownloadServiceTest {

    private final BizFileMapper fileMapper = mock(BizFileMapper.class);
    private final BizFileFolderMapper folderMapper = mock(BizFileFolderMapper.class);
    private final BizFileShareMapper fileShareMapper = mock(BizFileShareMapper.class);
    private final BizFileVersionMapper fileVersionMapper = mock(BizFileVersionMapper.class);
    private final com.aigicrm.module.system.service.SysConfigService configService =
            mock(com.aigicrm.module.system.service.SysConfigService.class);
    private final BizIncentiveRecordMapper incentiveRecordMapper = mock(BizIncentiveRecordMapper.class);
    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final OSS ossClient = mock(OSS.class);
    private final OssConfig ossConfig = mock(OssConfig.class);
    private final FolderPermissionService folderPermissionService = mock(FolderPermissionService.class);
    private final org.springframework.jdbc.core.JdbcTemplate jdbc = mock(org.springframework.jdbc.core.JdbcTemplate.class);
    private final FileService svc = com.aigicrm.module.file.service.support.FileServiceFixture.create(fileMapper,
            folderMapper, fileShareMapper, fileVersionMapper, configService, incentiveRecordMapper, userMapper,
            com.aigicrm.module.file.service.support.FileServiceFixture.providerOf(ossClient), ossConfig,
            folderPermissionService,
            mock(com.aigicrm.security.SecurityAuditService.class), jdbc,
            mock(com.aigicrm.module.incentive.service.IncentiveService.class));

    @TempDir
    Path uploadDir;

    @BeforeEach
    void storageOnDisk() throws Exception {
        FileStorageService storage = com.aigicrm.module.file.service.support.FileServiceFixture.storageOf(svc);
        ReflectionTestUtils.setField(storage, "storageType", "local");
        ReflectionTestUtils.setField(storage, "uploadDir", uploadDir.toString());
        for (String key : List.of("private/1/我的.txt", "public/2/仅预览.txt", "private/2/分享给我的.txt")) {
            Path file = uploadDir.resolve(key);
            Files.createDirectories(file.getParent());
            Files.writeString(file, "内容", StandardCharsets.UTF_8);
        }
        // 「内容丢了」那个只建台账行，磁盘上不放东西
    }

    @Test
    void aFileInAPreviewOnlyFolder_isLeftOut_evenThoughTheFolderPermissionSaysYes() {
        // 夹允许下载与否的开关是关的：单个下载回「仅预览」。文件夹权限判定本身给的是「有权限」——
        // 修之前批量下载只问这一句，所以会把它打进包里
        BizFile previewOnly = stored(11L, 2L, "public", "public/2/仅预览.txt");
        previewOnly.setFolderId(100L);
        when(fileMapper.selectById(11L)).thenReturn(previewOnly);
        when(folderMapper.selectById(100L)).thenReturn(folder(100L, 0));
        when(folderPermissionService.checkFile(11L, FolderPermissionService.P_DOWNLOAD, 1L)).thenReturn(true);

        assertEquals(List.of(), downloadable(List.of(11L), 1L), "仅预览的文件不进包");
    }

    @Test
    void aFileSharedToMe_isInThePackage() {
        // 分享给我的：单个下载走「被分享者」快速放行，下得到。文件夹权限判定对它没有结论（给的是 false）——
        // 修之前批量下载只问这一句，所以会把它剔掉
        BizFile shared = stored(12L, 2L, "private", "private/2/分享给我的.txt");
        when(fileMapper.selectById(12L)).thenReturn(shared);
        when(fileShareMapper.selectCount(any())).thenReturn(1L);
        when(folderPermissionService.checkFile(12L, FolderPermissionService.P_DOWNLOAD, 1L)).thenReturn(false);

        assertEquals(List.of(12L), ids(downloadable(List.of(12L), 1L)), "分享给我的进包");
    }

    @Test
    void thePackageHoldsExactlyWhatTheSingleDownloadWouldHandOut() {
        BizFile mine = stored(13L, 1L, "private", "private/1/我的.txt");
        BizFile previewOnly = stored(11L, 2L, "public", "public/2/仅预览.txt");
        previewOnly.setFolderId(100L);
        BizFile contentGone = stored(14L, 1L, "private", "private/1/内容丢了.txt");
        when(fileMapper.selectById(13L)).thenReturn(mine);
        when(fileMapper.selectById(11L)).thenReturn(previewOnly);
        when(fileMapper.selectById(14L)).thenReturn(contentGone);
        when(fileMapper.selectById(99L)).thenReturn(null);
        when(folderMapper.selectById(100L)).thenReturn(folder(100L, 0));
        when(fileShareMapper.selectCount(any())).thenReturn(0L);
        when(folderPermissionService.checkFile(11L, FolderPermissionService.P_DOWNLOAD, 1L)).thenReturn(true);

        List<BizFile> packed = downloadable(List.of(13L, 11L, 14L, 99L), 1L);

        assertEquals(List.of(13L), ids(packed), "自己的进包；仅预览的、内容丢了的、不存在的都不进");
        // 逐个对得上单个下载的结论
        assertTrue(svc.canDownloadFile(mine, 1L), "自己的：单个下载给");
        assertFalse(svc.canDownloadFile(previewOnly, 1L), "仅预览的：单个下载不给");
    }

    @Test
    void whenEverythingIsLeftOut_itSaysSoWith400() {
        BizFile previewOnly = stored(11L, 2L, "public", "public/2/仅预览.txt");
        previewOnly.setFolderId(100L);
        when(fileMapper.selectById(11L)).thenReturn(previewOnly);
        when(folderMapper.selectById(100L)).thenReturn(folder(100L, 0));
        when(folderPermissionService.checkFile(11L, FolderPermissionService.P_DOWNLOAD, 1L)).thenReturn(true);

        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            m.when(SecurityUtils::getCurrentUserId).thenReturn(1L);
            m.when(SecurityUtils::isAdmin).thenReturn(false);
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> batch().batchDownload(List.of(11L), new MockHttpServletResponse()));
            assertEquals(400, ex.getCode(), "全被剔除回 400");
            assertTrue(ex.getMessage().contains("无可下载文件"), ex.getMessage());
        }
    }

    // ==================== 支撑 ====================

    /** 一个磁盘上有内容的文件：id、上传人、范围、存储键 */
    private static BizFile stored(long id, long uploaderId, String scope, String ossKey) {
        BizFile file = new BizFile();
        file.setId(id);
        file.setUploaderId(uploaderId);
        file.setFileScope(scope);
        file.setOssKey(ossKey);
        file.setFileName(ossKey.substring(ossKey.lastIndexOf('/') + 1));
        return file;
    }

    private static BizFileFolder folder(long id, int downloadable) {
        BizFileFolder folder = new BizFileFolder();
        folder.setId(id);
        folder.setDownloadable(downloadable);
        return folder;
    }

    private FileBatchDownloadService batch() {
        return com.aigicrm.module.file.service.support.FileServiceFixture.batchOf(svc);
    }

    private List<BizFile> downloadable(List<Long> fileIds, long userId) {
        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            m.when(SecurityUtils::isAdmin).thenReturn(false);
            return batch().collectDownloadable(fileIds, userId);
        }
    }

    private static List<Long> ids(List<BizFile> files) {
        return files.stream().map(BizFile::getId).toList();
    }
}
