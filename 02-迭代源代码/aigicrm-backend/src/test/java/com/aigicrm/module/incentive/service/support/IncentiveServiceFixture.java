package com.aigicrm.module.incentive.service.support;

import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.customer.mapper.BizCustomerMapper;
import com.aigicrm.module.customer.service.CustomerVisibilityService;
import com.aigicrm.module.file.mapper.BizFileMapper;
import com.aigicrm.module.file.service.FolderPermissionService;
import com.aigicrm.module.incentive.mapper.BizIncentiveCategoryMapper;
import com.aigicrm.module.incentive.mapper.BizIncentiveRecordMapper;
import com.aigicrm.module.incentive.service.IncentiveAccessService;
import com.aigicrm.module.incentive.service.IncentiveCategoryService;
import com.aigicrm.module.incentive.service.IncentiveStatsService;
import com.aigicrm.module.incentive.service.IncentiveService;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.mockito.Mockito.mock;

/**
 * IncentiveService 测试装配单一入口。S5.3 拆分期间只改本文件，测试调用点不动。
 */
public final class IncentiveServiceFixture {

    private IncentiveServiceFixture() {
    }

    public static IncentiveService create(
            BizIncentiveCategoryMapper categoryMapper,
            BizIncentiveRecordMapper recordMapper,
            SysUserMapper userMapper,
            BizFileMapper fileMapper,
            BizCustomerMapper customerMapper,
            SysDeptMapper deptMapper,
            OrgScopeResolver scopeResolver,
            CustomerVisibilityService customerVisibilityService,
            JdbcTemplate jdbc) {
        return create(categoryMapper, recordMapper, userMapper, fileMapper, customerMapper, deptMapper,
                scopeResolver, customerVisibilityService, jdbc, mock(FolderPermissionService.class));
    }

    /** 【P4.1】需要验证 withFilePerms 行级权限的测试显式传入 mock/真实 FolderPermissionService。 */
    public static IncentiveService create(
            BizIncentiveCategoryMapper categoryMapper,
            BizIncentiveRecordMapper recordMapper,
            SysUserMapper userMapper,
            BizFileMapper fileMapper,
            BizCustomerMapper customerMapper,
            SysDeptMapper deptMapper,
            OrgScopeResolver scopeResolver,
            CustomerVisibilityService customerVisibilityService,
            JdbcTemplate jdbc,
            FolderPermissionService folderPermissionService) {
        IncentiveAccessService accessService = new IncentiveAccessService(recordMapper, userMapper,
                customerMapper, customerVisibilityService, jdbc);
        IncentiveStatsService statsService = new IncentiveStatsService(categoryMapper, recordMapper, userMapper,
                customerMapper, fileMapper, deptMapper, scopeResolver, jdbc, accessService, folderPermissionService);
        IncentiveCategoryService categoryService = new IncentiveCategoryService(categoryMapper, recordMapper,
                accessService);
        return new IncentiveService(categoryMapper, recordMapper, userMapper, fileMapper, customerMapper,
                deptMapper, scopeResolver, accessService, statsService, categoryService, jdbc);
    }
}
