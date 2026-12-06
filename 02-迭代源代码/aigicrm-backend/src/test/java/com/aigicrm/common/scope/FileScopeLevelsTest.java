package com.aigicrm.common.scope;

import com.aigicrm.security.SecurityUser;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 文件授权「相对范围」命中判定（PERM-SCOPE-DELTA-20261206 R1：文件授权数据范围放开到全部档位）。
 * 新表引擎与旧表判定共用这一处，这里按档位 × 目标形态钉住整张命中矩阵。
 */
class FileScopeLevelsTest {

    private final OrgScopeResolver resolver = mock(OrgScopeResolver.class);

    private static SecurityUser viewer() {
        SecurityUser u = new SecurityUser();
        u.setUserId(2L);
        return u;
    }

    @Test
    void unlimitedLevels_coverEverything() {
        SecurityUser viewer = viewer();
        assertTrue(FileScopeLevels.covers(null, viewer, null, 5L, 3L));
        assertTrue(FileScopeLevels.covers(null, viewer, "", 5L, 3L));
        assertTrue(FileScopeLevels.covers(null, viewer, "all", 5L, 3L));
        assertTrue(FileScopeLevels.covers(null, null, "all", null, null), "不限: 没有查看人也成立(与旧口径一致)");
    }

    @Test
    void self_coversOnlyOwnUploads() {
        assertTrue(FileScopeLevels.covers(null, viewer(), "self", 5L, 2L));
        assertFalse(FileScopeLevels.covers(null, viewer(), "self", 5L, 3L));
        assertFalse(FileScopeLevels.covers(null, viewer(), "self", 5L, null));
        assertFalse(FileScopeLevels.covers(resolver, null, "self", 5L, 2L), "没有查看人: 不命中");
    }

    @Test
    void personTiers_matchByUploader_neverByDepartment() {
        SecurityUser viewer = viewer();
        when(resolver.resolveScope(viewer, "direct")).thenReturn(Optional.of(List.of(2L, 9L)));
        when(resolver.resolveScope(viewer, "team")).thenReturn(Optional.of(List.of(2L, 9L, 10L)));

        // 夹内文件, 上传人是同部门的同事(7): 不命中——不能因为"本部门 + 下级所在部门"就把同部门的文件都放进来
        assertFalse(FileScopeLevels.covers(resolver, viewer, "direct", 5L, 7L));
        // 夹内文件, 上传人是直接下级(9), 但文件的归属组织在本人部门之外(8): 仍命中——按人为锚, 不看部门
        assertTrue(FileScopeLevels.covers(resolver, viewer, "direct", 8L, 9L));
        // 无夹文件: 上传人=直接下级 命中; 第二层下级(10) 对 direct 不命中, 对 team 命中
        assertTrue(FileScopeLevels.covers(resolver, viewer, "direct", null, 9L));
        assertFalse(FileScopeLevels.covers(resolver, viewer, "direct", null, 10L));
        assertTrue(FileScopeLevels.covers(resolver, viewer, "team", null, 10L));
        // 没有上传人可判: 不命中
        assertFalse(FileScopeLevels.covers(resolver, viewer, "direct", 5L, null));
        // 解析不出人员集: 不命中(fail-closed)
        when(resolver.resolveScope(viewer, "team")).thenReturn(Optional.empty());
        assertFalse(FileScopeLevels.covers(resolver, viewer, "team", null, 2L));
        // 以人为锚的档位全程不查部门集
        verify(resolver, never()).resolveDeptScope(any(), eq("direct"));
        verify(resolver, never()).resolveDeptScope(any(), eq("team"));
    }

    @Test
    void orgTiers_matchByOrganization_thenByUploader() {
        SecurityUser viewer = viewer();
        when(resolver.resolveDeptScope(viewer, "office_only")).thenReturn(List.of(5L));
        when(resolver.resolveScope(viewer, "office_only")).thenReturn(Optional.of(List.of(2L, 3L)));
        // 夹内对象: 按归属组织
        assertTrue(FileScopeLevels.covers(resolver, viewer, "office_only", 5L, 77L));
        assertFalse(FileScopeLevels.covers(resolver, viewer, "office_only", 6L, 2L), "夹在范围外: 不因上传人在范围内而命中");
        // 无夹文件: 按上传人
        assertTrue(FileScopeLevels.covers(resolver, viewer, "office_only", null, 3L));
        assertFalse(FileScopeLevels.covers(resolver, viewer, "office_only", null, 4L));
        // resolver 返回 null=不限制, 放行(与授权"不限"语义一致, 2026-11-10 C 区验收口径)
        when(resolver.resolveDeptScope(viewer, "office_only")).thenReturn(null);
        assertTrue(FileScopeLevels.covers(resolver, viewer, "office_only", 6L, 4L));
    }

    @Test
    void custom_withoutOrganizationSet_coversNothing() {
        SecurityUser viewer = viewer();
        when(resolver.resolveDeptScope(viewer, "custom")).thenReturn(List.of());
        when(resolver.resolveScope(viewer, "custom")).thenReturn(Optional.of(List.of(2L))); // 解析器的兜底: 退化成"本人"
        assertFalse(FileScopeLevels.covers(resolver, viewer, "custom", null, 2L), "没勾组织: 连本人上传的也不命中");
        assertFalse(FileScopeLevels.covers(resolver, viewer, "custom", 5L, 2L));
        verify(resolver, never()).resolveScope(any(), eq("custom"));
    }

    @Test
    void custom_withOrganizationSet_matchesLikeOtherOrgTiers() {
        SecurityUser viewer = viewer();
        when(resolver.resolveDeptScope(viewer, "custom")).thenReturn(List.of(5L, 6L));
        when(resolver.resolveScope(viewer, "custom")).thenReturn(Optional.of(List.of(2L, 3L)));
        assertTrue(FileScopeLevels.covers(resolver, viewer, "custom", 6L, 77L));
        assertFalse(FileScopeLevels.covers(resolver, viewer, "custom", 7L, 3L));
        assertTrue(FileScopeLevels.covers(resolver, viewer, "custom", null, 3L));
        assertFalse(FileScopeLevels.covers(resolver, viewer, "custom", null, 4L));
    }

    @Test
    void unknownLevel_missingResolver_orNoTarget_failClosed() {
        SecurityUser viewer = viewer();
        assertFalse(FileScopeLevels.covers(resolver, viewer, "nope", 5L, 2L), "未知档位码");
        assertFalse(FileScopeLevels.covers(resolver, viewer, "dept_and_child", 5L, 2L), "像档位码但不是: 同样不命中");
        assertFalse(FileScopeLevels.covers(null, viewer, "dept", 5L, 2L), "解析器缺席");
        assertFalse(FileScopeLevels.covers(null, viewer, "direct", null, 2L));
        assertFalse(FileScopeLevels.covers(resolver, viewer, "dept", null, null), "既无归属组织也无上传人");
        assertFalse(FileScopeLevels.covers(resolver, null, "dept", 5L, 2L), "没有查看人");
    }
}
