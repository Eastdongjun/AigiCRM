package com.aigicrm.module.system.service;

import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.system.entity.SysDept;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.security.PermissionCacheService;
import com.aigicrm.security.SecurityUser;
import com.aigicrm.security.SecurityUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * 【N-06 2026-09-19】部门查询数据范围回归:
 * 集团边界加固(先按所属集团收窄,脏数据 parent 跨集团不带出别集团部门;无集团 fail-closed)。
 * 【FILTER-OPTIONS-DELTA-20261207】可见范围改为按数据范围给(取代"非 admin 一律本人部门+祖先链"):
 * 数据范围=全部 → 集团内全部;其他人 → 范围内人员所在部门 ∪ 托管组织子树 ∪ 本人部门链。
 */
class SysDeptServiceTest {

    private final SysDeptMapper deptMapper = mock(SysDeptMapper.class);
    private final OrgScopeResolver scopeResolver = mock(OrgScopeResolver.class);
    private final SysDeptService svc = new SysDeptService(
            deptMapper, mock(SysUserMapper.class), mock(PermissionCacheService.class), mock(JdbcTemplate.class),
            scopeResolver);

    private static SysDept dept(long id, Long parentId, long groupId) {
        SysDept d = new SysDept();
        d.setId(id);
        d.setParentId(parentId);
        d.setGroupId(groupId);
        d.setStatus(1);
        d.setDeptName("部门" + id);
        return d;
    }

    private static SecurityUser user(Long deptId) {
        SecurityUser u = new SecurityUser();
        u.setUserId(9L);
        u.setDeptId(deptId);
        return u;
    }

    /** 集团 1 的全部启用部门: 1(根) → 2(大区) → 3(本部门); 4/5 = 兄弟部门; 9002 = 别集团 */
    private void groupDepts() {
        when(deptMapper.selectList(any())).thenReturn(List.of(
                dept(1L, 0L, 1L), dept(2L, 1L, 1L), dept(3L, 2L, 1L), dept(4L, 1L, 1L), dept(5L, 1L, 1L),
                dept(9002L, 0L, 9002L)));
    }

    private static void asNonAdminInGroup1(MockedStatic<SecurityUtils> sec, SecurityUser current) {
        sec.when(SecurityUtils::isAdmin).thenReturn(false);
        sec.when(SecurityUtils::getCurrentGroupIds).thenReturn(List.of(1L));
        sec.when(SecurityUtils::getCurrentUser).thenReturn(current);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    /** 仅本人范围：可见部门只有本部门 → 树 = 本部门+祖先链（与原表现一致） */
    @Test
    void list_selfScope_returnsOwnDeptAndAncestorsWithinGroup() {
        groupDepts();
        when(scopeResolver.resolveVisibleDeptIds(any())).thenReturn(Optional.of(List.of(3L)));

        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            asNonAdminInGroup1(sec, user(3L));

            List<SysDept> result = svc.list();
            assertEquals(List.of(1L, 2L, 3L), result.stream().map(SysDept::getId).toList(),
                    "仅本人范围只见本部门+祖先链;兄弟部门与别集团部门均不可见");
        }
    }

    /** 【FILTER-OPTIONS-DELTA-20261207】数据范围=全部的非管理员：集团内全部启用部门（不再是"本人部门+祖先链"） */
    @Test
    void list_allScopeNonAdmin_returnsWholeGroup() {
        groupDepts();
        when(scopeResolver.resolveVisibleDeptIds(any())).thenReturn(Optional.empty());

        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            asNonAdminInGroup1(sec, user(3L));

            List<SysDept> result = svc.list();
            assertEquals(List.of(1L, 2L, 3L, 4L, 5L), result.stream().map(SysDept::getId).toList(),
                    "范围=全部 → 集团内全部部门;别集团部门仍不可见");
        }
    }

    /** 【FILTER-OPTIONS-DELTA-20261207】团队范围：范围内人员所在部门（兄弟部门 4）+ 本人部门链；范围外的 5 不出现 */
    @Test
    void list_teamScope_returnsVisibleDeptsPlusOwnChain() {
        groupDepts();
        when(scopeResolver.resolveVisibleDeptIds(any())).thenReturn(Optional.of(List.of(4L)));

        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            asNonAdminInGroup1(sec, user(3L));

            List<SysDept> result = svc.list();
            assertEquals(List.of(1L, 2L, 3L, 4L), result.stream().map(SysDept::getId).toList(),
                    "下级所在的兄弟部门要出现,范围外的部门不出现");
        }
    }

    /** 【FILTER-OPTIONS-DELTA-20261207】组织管理员：托管组织及其子树并入（与人员列表的管人范围一致） */
    @Test
    void list_orgAdmin_includesManagedOrgSubtree() {
        when(deptMapper.selectList(any())).thenReturn(List.of(
                dept(1L, 0L, 1L), dept(2L, 1L, 1L), dept(3L, 2L, 1L), dept(4L, 1L, 1L), dept(5L, 4L, 1L),
                dept(6L, 1L, 1L), dept(9002L, 0L, 9002L)));
        when(scopeResolver.resolveVisibleDeptIds(any())).thenReturn(Optional.of(List.of()));
        SecurityUser orgAdmin = user(3L);
        orgAdmin.setManagedOrgIds(List.of(4L));

        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            asNonAdminInGroup1(sec, orgAdmin);

            List<SysDept> result = svc.list();
            assertEquals(List.of(1L, 2L, 3L, 4L, 5L), result.stream().map(SysDept::getId).toList(),
                    "托管组织 4 及其子部门 5 要出现;与托管无关的 6 不出现");
        }
    }

    @Test
    void list_adminAlsoLimitedToCurrentGroup() {
        when(deptMapper.selectList(any())).thenReturn(java.util.List.of(
                dept(1L, 0L, 1L), dept(9002L, 0L, 9002L)));

        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(true);
            sec.when(SecurityUtils::getCurrentGroupIds).thenReturn(java.util.List.of(1L));

            assertEquals(1, svc.list().size(), "单集团 admin 也只能看当前集团部门");
        }
    }

    @Test
    void list_noDept_empty() {
        when(deptMapper.selectList(any())).thenReturn(java.util.List.of(dept(1L, 0L, 1L)));

        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            asNonAdminInGroup1(sec, user(null));

            assertTrue(svc.list().isEmpty(), "无部门归属 → 空(fail-closed)");
        }
    }

    @Test
    void list_noGroup_failClosed() {
        when(deptMapper.selectList(any())).thenReturn(java.util.List.of(dept(1L, 0L, 1L), dept(3L, 2L, 1L)));

        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            sec.when(SecurityUtils::isAdmin).thenReturn(false);
            sec.when(SecurityUtils::getCurrentGroupIds).thenReturn(List.of());

            assertTrue(svc.list().isEmpty(), "无集团归属 → 空(fail-closed,不退回任何部门)");
        }
    }

    @Test
    void list_crossGroupParentChain_stopsAtGroupBoundary() {
        // 脏数据:本部门 3 的 parent 指向别集团节点 9002(集团守卫须先剔除 9002,链在 3 截断)
        when(deptMapper.selectList(any())).thenReturn(java.util.List.of(
                dept(9002L, 0L, 9002L), dept(3L, 9002L, 1L), dept(4L, 1L, 1L)));
        when(scopeResolver.resolveVisibleDeptIds(any())).thenReturn(Optional.of(List.of(3L)));

        try (MockedStatic<SecurityUtils> sec = mockStatic(SecurityUtils.class)) {
            asNonAdminInGroup1(sec, user(3L));

            List<SysDept> result = svc.list();
            assertEquals(List.of(3L), result.stream().map(SysDept::getId).toList(),
                    "parent 链跨集团时止于集团边界,不带出别集团部门");
        }
    }
}
