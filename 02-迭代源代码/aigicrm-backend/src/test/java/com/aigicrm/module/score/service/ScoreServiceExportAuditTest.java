package com.aigicrm.module.score.service;

import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.common.engine.ExportAuditService;
import com.aigicrm.module.score.entity.BizScoreEntry;
import com.aigicrm.module.score.entity.BizScoreItem;
import com.aigicrm.module.score.mapper.BizScoreEntryMapper;
import com.aigicrm.module.score.mapper.BizScoreItemMapper;
import com.aigicrm.module.score.mapper.BizScoreParticipantMapper;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.module.system.service.SysDictService;
import com.aigicrm.module.system.service.SysLogService;
import com.aigicrm.security.SecurityUtils;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisMapperBuilderAssistant;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 【EXPORT-FIELD-SCOPE-DELTA-20261208】学分网格导出留痕：文件写出成功后记一条（数据行数 + 人员列数 = 导出了
 * 多少人的学分），周期只记筛选项名；写文件途中出错不记。
 */
class ScoreServiceExportAuditTest {

    private final BizScoreItemMapper itemMapper = mock(BizScoreItemMapper.class);
    private final BizScoreEntryMapper entryMapper = mock(BizScoreEntryMapper.class);
    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final SysDictService dictService = mock(SysDictService.class);
    private final OrgScopeResolver scopeResolver = mock(OrgScopeResolver.class);
    private final SysLogService sysLogService = mock(SysLogService.class);

    @BeforeAll
    static void initTableInfo() {
        // LambdaQueryWrapper 依赖实体列缓存(单跑必挂的老坑, 自足 init)
        for (Class<?> t : List.of(BizScoreItem.class, BizScoreEntry.class, SysUser.class)) {
            if (TableInfoHelper.getTableInfo(t) == null) {
                TableInfoHelper.initTableInfo(
                        new MybatisMapperBuilderAssistant(new MybatisConfiguration(), ""), t);
            }
        }
    }

    private ScoreService newService() {
        return new ScoreService(itemMapper, entryMapper, mock(BizScoreParticipantMapper.class), userMapper,
                mock(SysDeptMapper.class), dictService, scopeResolver, new ExportAuditService(sysLogService));
    }

    private static BizScoreItem item(long id) {
        BizScoreItem item = new BizScoreItem();
        item.setId(id);
        item.setCategory("cat");
        item.setProduct("产品" + id);
        item.setScoreMin(0);
        item.setScoreMax(10);
        return item;
    }

    private static SysUser user(long id) {
        SysUser u = new SysUser();
        u.setId(id);
        u.setRealName("成员" + id);
        return u;
    }

    @Test
    void exportGrid_writesFileThenLogsDataRowsAndUserColumns() throws Exception {
        when(itemMapper.selectList(any())).thenReturn(new ArrayList<>(List.of(item(1L), item(2L))));
        when(userMapper.selectList(any())).thenReturn(new ArrayList<>(List.of(user(11L), user(12L), user(13L))));
        MockHttpServletResponse response = new MockHttpServletResponse();

        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            newService().exportGrid("2026-12", response);
        }

        assertTrue(response.getContentAsByteArray().length > 0, "文件照常写出");
        assertTrue(response.getHeader("Content-Disposition").contains("2026-12"), "文件名里的周期不受影响");
        verify(sysLogService).log(eq(ExportAuditService.MODULE_SYSTEM), eq("导出"), eq("学分导出"), isNull(),
                eq("学分导出；筛选项：period；行数：数据行 2、人员列 3"), isNull());
    }

    @Test
    void exportGrid_failsBeforeWriting_noLogRow() {
        // 取可见范围就出错 → 文件没有导出成功 → 不留痕(留痕只记成功的导出)
        when(scopeResolver.resolveModuleUsersWithinGroup(any(), any())).thenThrow(new IllegalStateException("scope down"));

        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            assertThrows(IllegalStateException.class,
                    () -> newService().exportGrid("2026-12", new MockHttpServletResponse()));
        }
        verifyNoInteractions(sysLogService);
    }
}
