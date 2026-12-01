package com.aigicrm.module.file.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.file.entity.BizFile;
import com.aigicrm.module.file.mapper.BizFileMapper;
import com.aigicrm.module.file.mapper.BizFileShareMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.security.SecurityUtils;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/** 【P4.1 2026-11-27】公共/四项服务无夹文件分享走对象授权链；private 仍仅上传者。 */
class FileShareServiceConfigTest {

    private final BizFileMapper fileMapper = mock(BizFileMapper.class);
    private final FolderPermissionService permissionService = mock(FolderPermissionService.class);
    private final FileShareService svc = new FileShareService(
            fileMapper, mock(BizFileShareMapper.class), mock(SysUserMapper.class),
            permissionService, mock(JdbcTemplate.class));

    private BizFile file(String scope, long uploader) {
        BizFile f = new BizFile();
        f.setId(1L);
        f.setFileScope(scope);
        f.setUploaderId(uploader);
        return f;
    }

    @Test
    void publicNoFolder_usesCheckFile() {
        when(fileMapper.selectById(1L)).thenReturn(file("public", 9L));
        when(permissionService.checkFile(1L, FolderPermissionService.P_SHARE, 2L)).thenReturn(true);
        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            m.when(SecurityUtils::getCurrentUserId).thenReturn(2L);
            assertDoesNotThrow(() -> svc.shareFile(1L, List.of()));
        }
        when(permissionService.checkFile(1L, FolderPermissionService.P_SHARE, 2L)).thenReturn(false);
        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            m.when(SecurityUtils::getCurrentUserId).thenReturn(2L);
            BusinessException e = assertThrows(BusinessException.class, () -> svc.shareFile(1L, List.of()));
            assertEquals(403, e.getCode());
        }
    }

    @Test
    void privateNoFolder_staysUploaderOnly() {
        when(fileMapper.selectById(1L)).thenReturn(file("private", 9L));
        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            m.when(SecurityUtils::getCurrentUserId).thenReturn(2L);
            BusinessException e = assertThrows(BusinessException.class, () -> svc.shareFile(1L, List.of()));
            assertEquals(403, e.getCode());
        }
        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            m.when(SecurityUtils::getCurrentUserId).thenReturn(9L);
            assertDoesNotThrow(() -> svc.shareFile(1L, List.of()));
        }
    }
}
