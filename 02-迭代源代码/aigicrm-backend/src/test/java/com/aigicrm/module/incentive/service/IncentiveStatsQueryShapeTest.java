package com.aigicrm.module.incentive.service;

import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.customer.mapper.BizCustomerMapper;
import com.aigicrm.module.file.mapper.BizFileMapper;
import com.aigicrm.module.file.service.FolderPermissionService;
import com.aigicrm.module.incentive.entity.BizIncentiveRecord;
import com.aigicrm.module.incentive.mapper.BizIncentiveCategoryMapper;
import com.aigicrm.module.incentive.mapper.BizIncentiveRecordMapper;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.security.SecurityUser;
import com.aigicrm.security.SecurityUtils;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisMapperBuilderAssistant;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 激励统计表读库的范围。
 *
 * <p>统计表的口径由 {@link IncentiveServiceStatsScopeTest} 钉着（哪些客户的记录算进来）；这里钉的是「为了得到同样的结果，
 * 读多少回来」：可见客户只取编号和负责人两列、由数据库先按基线筛一遍；激励记录只取聚合用得上的列。
 * 替身不执行 SQL，所以验的是交给数据库的查询本身。</p>
 */
@ExtendWith(MockitoExtension.class)
class IncentiveStatsQueryShapeTest {

    private static final Long ME = 72L;
    private static final Long REPORT = 81L;

    @Mock private BizIncentiveCategoryMapper categoryMapper;
    @Mock private BizIncentiveRecordMapper recordMapper;
    @Mock private SysUserMapper userMapper;
    @Mock private BizCustomerMapper customerMapper;
    @Mock private BizFileMapper fileMapper;
    @Mock private SysDeptMapper deptMapper;
    @Mock private OrgScopeResolver scopeResolver;
    @Mock private JdbcTemplate jdbc;
    @Mock private IncentiveAccessService incentiveAccessService;
    @Mock private FolderPermissionService folderPermissionService;

    private IncentiveStatsService statsService;

    @BeforeAll
    static void initTableInfo() {
        for (Class<?> entity : List.of(BizIncentiveRecord.class, BizCustomer.class)) {
            if (TableInfoHelper.getTableInfo(entity) == null) {
                TableInfoHelper.initTableInfo(
                        new MybatisMapperBuilderAssistant(new MybatisConfiguration(), ""), entity);
            }
        }
    }

    @BeforeEach
    void setUp() {
        statsService = new IncentiveStatsService(categoryMapper, recordMapper, userMapper, customerMapper,
                fileMapper, deptMapper, scopeResolver, jdbc, incentiveAccessService, folderPermissionService);
    }

    @Test
    void visibleCustomersAreNarrowedByTheDatabaseBeforeTheyAreRead() {
        when(customerMapper.selectList(any())).thenReturn(List.of());
        when(recordMapper.selectList(any())).thenReturn(List.of());
        when(scopeResolver.resolveModuleUsers(any(), anyString(), anyString())).thenReturn(List.of(ME, REPORT));

        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::getCurrentUser).thenReturn(me());
            statsService.categoryStats(null);
        }

        LambdaQueryWrapper<BizCustomer> query = capturedCustomerQuery();
        assertEquals("id,owner_id", query.getSqlSelect(), "只取编号和负责人两列");
        String where = query.getSqlSegment();
        assertTrue(where.contains("deleted = #{"), where);
        assertTrue(where.contains("status NOT IN ("), where);
        assertTrue(where.contains("owner_id IS NULL OR owner_id IN ("), "数据库先按「没有负责人，或负责人在可见人员里」筛：" + where);
        assertEquals(Set.of(ME, REPORT), boundIds(query), "可见人员作为参数交给数据库");
    }

    @Test
    void whenNobodyIsVisibleOnlyUnownedCustomersAreAskedFor() {
        when(customerMapper.selectList(any())).thenReturn(List.of());
        when(recordMapper.selectList(any())).thenReturn(List.of());
        when(scopeResolver.resolveModuleUsers(any(), anyString(), anyString())).thenReturn(List.of());

        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::getCurrentUser).thenReturn(me());
            statsService.categoryStats(null);
        }

        String where = capturedCustomerQuery().getSqlSegment();
        assertTrue(where.contains("owner_id IS NULL"), where);
        assertFalse(where.contains("owner_id IN ("), "一个人都不可见时不拼空的 IN：" + where);
    }

    @Test
    void withoutAScopeRestrictionNoCustomerIsRead() {
        when(recordMapper.selectList(any())).thenReturn(List.of());
        when(scopeResolver.resolveModuleUsers(any(), anyString(), anyString())).thenReturn(null);

        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::getCurrentUser).thenReturn(me());
            statsService.categoryStats(null);
        }

        verify(customerMapper, never()).selectList(any());
    }

    @Test
    void recordsAreReadWithOnlyTheColumnsTheTableAggregates() {
        when(customerMapper.selectList(any())).thenReturn(List.of());
        when(recordMapper.selectList(any())).thenReturn(List.of());

        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::getCurrentUser).thenReturn(me());
            statsService.categoryStats("2026-09");
        }

        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaQueryWrapper<BizIncentiveRecord>> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(recordMapper).selectList(captor.capture());
        LambdaQueryWrapper<BizIncentiveRecord> query = captor.getValue();
        assertEquals("category_id,customer_id,score,file_id,file_pre_id,file_mid_id,file_post_id,file_track_id",
                query.getSqlSelect(), "聚合只用到这几列");
        assertTrue(query.getSqlSegment().contains("period = #{"), "周期过滤照旧");
        assertTrue(query.getParamNameValuePairs().containsValue("2026-09"));
    }

    private static SecurityUser me() {
        SecurityUser user = new SecurityUser();
        user.setUserId(ME);
        user.setUsername("it_stats_viewer");
        return user;
    }

    @SuppressWarnings("unchecked")
    private LambdaQueryWrapper<BizCustomer> capturedCustomerQuery() {
        ArgumentCaptor<LambdaQueryWrapper<BizCustomer>> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(customerMapper).selectList(captor.capture());
        return captor.getValue();
    }

    /** 查询里绑定的编号（其余参数是 0 和两个状态字面量） */
    private static Set<Long> boundIds(LambdaQueryWrapper<BizCustomer> query) {
        Set<Long> ids = new HashSet<>();
        for (Object value : query.getParamNameValuePairs().values()) {
            if (value instanceof Long id && id != 0L) {
                ids.add(id);
            }
        }
        return ids;
    }
}
