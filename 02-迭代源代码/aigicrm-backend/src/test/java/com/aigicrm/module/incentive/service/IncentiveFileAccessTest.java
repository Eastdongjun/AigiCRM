package com.aigicrm.module.incentive.service;

import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.customer.mapper.BizCustomerMapper;
import com.aigicrm.module.file.entity.BizFile;
import com.aigicrm.module.file.mapper.BizFileMapper;
import com.aigicrm.module.file.service.FolderPermissionService;
import com.aigicrm.module.incentive.entity.BizIncentiveRecord;
import com.aigicrm.module.incentive.mapper.BizIncentiveCategoryMapper;
import com.aigicrm.module.incentive.mapper.BizIncentiveRecordMapper;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.security.SecurityUtils;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 【P4.1 2026-11-27】withFilePerms：fileAccess 与 /file/list 行级权限同源；无 file:view 不计算。 */
class IncentiveFileAccessTest {

    private IncentiveStatsService newStats(BizFileMapper fileMapper, FolderPermissionService folderPermissionService) {
        return new IncentiveStatsService(
                mock(BizIncentiveCategoryMapper.class),
                mock(BizIncentiveRecordMapper.class),
                mock(SysUserMapper.class),
                mock(BizCustomerMapper.class),
                fileMapper,
                mock(SysDeptMapper.class),
                mock(OrgScopeResolver.class),
                mock(JdbcTemplate.class),
                mock(IncentiveAccessService.class),
                folderPermissionService);
    }

    @Test
    void attachesUploaderAndRowPerms() {
        BizIncentiveRecord record = new BizIncentiveRecord();
        record.setId(1L);
        record.setFileId("100");
        BizFile file = new BizFile();
        file.setId(100L);
        file.setUploaderId(99L);
        BizFileMapper fileMapper = mock(BizFileMapper.class);
        when(fileMapper.selectByIds(any())).thenReturn(List.of(file));
        FolderPermissionService fps = mock(FolderPermissionService.class);
        when(fps.permsForFiles(any(), eq(7L)))
                .thenReturn(Map.of(100L, List.of("view", "rename", "delete")));
        IncentiveStatsService stats = newStats(fileMapper, fps);

        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            m.when(SecurityUtils::isAdmin).thenReturn(false);
            m.when(SecurityUtils::getCurrentUserId).thenReturn(7L);
            m.when(() -> SecurityUtils.hasAuthority("file:view")).thenReturn(true);
            Map<Long, BizFile> fileMap = stats.fillFileNames(List.of(record));
            stats.applyFileAccess(List.of(record), fileMap);
        }

        assertNotNull(record.getFileAccess(), "有 file:view 时应回填 fileAccess");
        assertEquals(99L, record.getFileAccess().get(100L).getUploaderId(), "uploaderId 必须是文件上传人");
        assertEquals(List.of("view", "rename", "delete"),
                record.getFileAccess().get(100L).getPerms(), "perms 应与 /file/list 行级同源");
    }

    @Test
    void withoutFileView_doesNotComputeRowPerms() {
        BizIncentiveRecord record = new BizIncentiveRecord();
        record.setId(2L);
        record.setFileId("101");
        BizFile file = new BizFile();
        file.setId(101L);
        file.setUploaderId(99L);
        BizFileMapper fileMapper = mock(BizFileMapper.class);
        when(fileMapper.selectByIds(any())).thenReturn(List.of(file));
        FolderPermissionService fps = mock(FolderPermissionService.class);
        IncentiveStatsService stats = newStats(fileMapper, fps);

        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            m.when(SecurityUtils::isAdmin).thenReturn(false);
            m.when(SecurityUtils::getCurrentUserId).thenReturn(7L);
            m.when(() -> SecurityUtils.hasAuthority("file:view")).thenReturn(false);
            Map<Long, BizFile> fileMap = stats.fillFileNames(List.of(record));
            stats.applyFileAccess(List.of(record), fileMap);
        }

        assertNull(record.getFileAccess(), "无 file:view 不得返回文件动作元数据");
        verify(fps, never()).permsForFiles(any(), any());
    }
}
