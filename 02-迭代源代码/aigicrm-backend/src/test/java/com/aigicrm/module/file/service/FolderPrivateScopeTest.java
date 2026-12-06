package com.aigicrm.module.file.service;

import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.common.scope.ScopeDecision;
import com.aigicrm.module.file.entity.BizFile;
import com.aigicrm.module.file.entity.BizFileFolder;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.security.SecurityUser;
import com.aigicrm.security.SecurityUtils;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * 【DEC-020 用户裁决 2026-11-27，落地 2026-12-06】私人空间只属于本人。
 *
 * <p>裁决原文: private 是个人空间、仅个人；admin 不看他人 private 内容；上级链不可读。
 * 取代 2026-11-14 拍板 A 的「本人 ∪ 上级链 ∪ 例外授权」——现在别人的私人夹/私人文件对任何人
 * 都不可见不可管: admin、上级链、组织矩阵、权限中心配的授权(旧表 biz_folder_type_default 与
 * 统一授权引擎 biz_file_grant)在 private 上一律不参与。唯一通路是上传者本人主动分享
 * (biz_file_share, 见 FileServicePermissionTest 的被分享者用例), 不经过本类。</p>
 *
 * <p>本测试用旧轨桩: 同部门同事的部门集**含**私人夹 org, 上级链与授权都给最宽的放行——
 * 只要「私人先拒」这一道被删掉, 下面任何一条都会红。同时钉 public 不受影响(收的是私人, 不是矩阵通道)。</p>
 */
class FolderPrivateScopeTest {

    /** 组装 FolderPermissionService: 数据侧 mapper 可控 + 解析侧 resolver mock(部门/用户集可控) */
    private record Ctx(FolderPermissionService fps, com.aigicrm.module.file.mapper.BizFileFolderMapper folderMapper,
                       com.aigicrm.module.file.mapper.BizFileMapper fileMapper,
                       com.aigicrm.module.system.mapper.SysUserMapper userMapper) {}

    private Ctx ctx(OrgScopeResolver resolverMock) {
        com.aigicrm.module.system.mapper.SysUserMapper userMapper = mock(com.aigicrm.module.system.mapper.SysUserMapper.class);
        com.aigicrm.module.file.mapper.BizFileFolderMapper folderMapper =
                mock(com.aigicrm.module.file.mapper.BizFileFolderMapper.class);
        com.aigicrm.module.file.mapper.BizFileMapper fileMapper = mock(com.aigicrm.module.file.mapper.BizFileMapper.class);
        FolderPermissionService fps = new FolderPermissionService(folderMapper, fileMapper, userMapper,
                mock(com.aigicrm.module.system.mapper.SysDeptMapper.class),
                mock(com.aigicrm.module.system.mapper.SysRoleMapper.class),
                mock(com.aigicrm.module.file.mapper.BizFolderTypeDefaultMapper.class), resolverMock);
        return new Ctx(fps, folderMapper, fileMapper, userMapper);
    }

    private SecurityUser su(Long id) {
        SecurityUser u = new SecurityUser();
        u.setUserId(id);
        u.setPermissions(new HashSet<>(List.of("file:view")));
        u.setEmploymentOrgIds(List.of(10L));
        u.setPrimaryEmploymentOrgId(10L);
        return u;
    }

    /** 非 admin 的静态桩: 当前人=id, 无角色(授权行的 ROLE 主体不命中) */
    private void stubUser(MockedStatic<SecurityUtils> m, Long id) {
        m.when(SecurityUtils::isAdmin).thenReturn(false);
        m.when(SecurityUtils::getCurrentUser).thenReturn(su(id));
        m.when(SecurityUtils::getCurrentUserId).thenReturn(id);
        m.when(SecurityUtils::getCurrentRoleCodes).thenReturn(List.of());
    }

    /** admin 且持有全部 file 码的静态桩——DEC-020 要钉的正是「码全有也进不了别人的私人空间」 */
    private void stubAdminWithEveryCode(MockedStatic<SecurityUtils> m, Long id) {
        m.when(SecurityUtils::isAdmin).thenReturn(true);
        m.when(SecurityUtils::getCurrentUser).thenReturn(su(id));
        m.when(SecurityUtils::getCurrentUserId).thenReturn(id);
        m.when(SecurityUtils::getCurrentRoleCodes).thenReturn(List.of());
        for (String code : List.of("file:view", "file:upload", "file:edit", "file:share", "file:delete",
                "file:folder:manage", "file:version:rollback")) {
            m.when(() -> SecurityUtils.hasAuthority(code)).thenReturn(true);
        }
    }

    /** 最宽的组织矩阵桩: 部门集含私人夹 org=10, 用户集含上传人 99 */
    private OrgScopeResolver widestMatrix() {
        OrgScopeResolver resolver = mock(OrgScopeResolver.class);
        ScopeDecision decision = new ScopeDecision();
        decision.setVisibleDeptIds(List.of(10L, 11L));
        decision.setVisibleUserIds(List.of(7L, 88L, 99L));
        when(resolver.resolveScope(any())).thenReturn(decision);
        when(resolver.resolveScopeLegacy(any())).thenReturn(decision);
        when(resolver.resolveModuleUsers(any(), eq("file"), any())).thenReturn(List.of(7L, 88L, 99L));
        return resolver;
    }

    private BizFileFolder folder(long id, Long owner, String type) {
        BizFileFolder f = new BizFileFolder();
        f.setId(id);
        f.setOwnerId(owner);
        f.setFolderType(type);
        f.setOrgId(10L);
        return f;
    }

    private BizFile privateFile(long id, Long folderId, Long uploader) {
        BizFile f = new BizFile();
        f.setId(id);
        f.setFileScope("private");
        f.setFolderId(folderId);
        f.setUploaderId(uploader);
        f.setOrgId(10L);
        return f;
    }

    /** 99 的私人夹 30 + 无夹私人文件 500; 7 是 99 的 manager */
    private Ctx subordinatesPrivateSpace() {
        Ctx c = ctx(widestMatrix());
        when(c.folderMapper().selectById(30L)).thenReturn(folder(30L, 99L, "private"));
        when(c.fileMapper().selectById(500L)).thenReturn(privateFile(500L, null, 99L));
        SysUser subordinate = new SysUser();
        subordinate.setId(99L);
        subordinate.setManagerId(7L);
        when(c.userMapper().selectById(99L)).thenReturn(subordinate);
        return c;
    }

    @Test
    void privateFolder_sameDeptColleague_denied_ownerAllowed_publicStillMatrix() {
        Ctx c = subordinatesPrivateSpace();
        when(c.folderMapper().selectById(40L)).thenReturn(folder(40L, 99L, "public"));

        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            stubUser(m, 7L);
            // ① 同部门同事: 他人私人夹 view/upload=false(收口核心; 修复前=true)
            assertFalse(c.fps().check(30L, FolderPermissionService.P_VIEW, 7L),
                    "私人夹: 同部门同事不得因 dept 档看到他人私人夹");
            assertFalse(c.fps().check(30L, FolderPermissionService.P_UPLOAD, 7L),
                    "私人夹: 同部门同事不得上传到他人私人夹");
            // ② public 夹不受影响: 组织矩阵通道照常(收的是私人不是公共)
            assertTrue(c.fps().check(40L, FolderPermissionService.P_VIEW, 7L),
                    "public 夹(同部门)仍走组织矩阵=可见");
            // ③ 本人恒可
            assertTrue(c.fps().check(30L, FolderPermissionService.P_VIEW, 99L), "私人夹 owner 恒可");
        }
    }

    @Test
    void managerChain_cannotReadOrManageSubordinatePrivate() {
        Ctx c = subordinatesPrivateSpace();

        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            stubUser(m, 7L);
            assertTrue(c.fps().isManagerChain(7L, 99L), "测试前提: 7 确实是 99 的上级");
            // 【DEC-020 取代拍板 A 的「上级可见下属私人夹」】上级链对私人空间不再放行
            assertFalse(c.fps().check(30L, FolderPermissionService.P_VIEW, 7L), "私人夹: 上级链不可见下属私人夹");
            assertFalse(c.fps().check(30L, FolderPermissionService.P_DELETE, 7L), "私人夹: 上级链不可删下属私人夹");
            for (String action : List.of(FolderPermissionService.P_VIEW, FolderPermissionService.P_DOWNLOAD,
                    FolderPermissionService.P_DELETE, FolderPermissionService.P_SHARE,
                    FolderPermissionService.P_RENAME, FolderPermissionService.P_REPLACE)) {
                assertFalse(c.fps().checkFile(500L, action, 7L), "私人文件: 上级链不可 " + action);
            }
            assertTrue(c.fps().checkFile(500L, FolderPermissionService.P_DELETE, 99L), "上传者本人恒可管");
        }
    }

    @Test
    void admin_holdsEveryCode_cannotTouchOthersPrivate_ownPrivateAndPublicUnchanged() {
        Ctx c = subordinatesPrivateSpace();
        when(c.folderMapper().selectById(31L)).thenReturn(folder(31L, 7L, "private"));
        when(c.folderMapper().selectById(40L)).thenReturn(folder(40L, 99L, "public"));
        when(c.fileMapper().selectById(501L)).thenReturn(privateFile(501L, 31L, 7L));
        BizFileFolder othersPrivate = folder(30L, 99L, "private");

        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            stubAdminWithEveryCode(m, 7L);
            // ① 夹: 动作码全有也进不了别人的私人夹(判定与按钮视图同口径)
            for (String action : List.of(FolderPermissionService.P_VIEW, FolderPermissionService.P_UPLOAD,
                    FolderPermissionService.P_DOWNLOAD, FolderPermissionService.P_RENAME,
                    FolderPermissionService.P_DELETE, FolderPermissionService.P_CREATE)) {
                assertFalse(c.fps().check(30L, action, 7L), "admin 不可对别人私人夹 " + action);
            }
            assertTrue(c.fps().permsFor(30L, 7L).isEmpty(), "admin 看别人私人夹: 单夹动作为空");
            assertEquals(List.of(), c.fps().permsForBatch(List.of(othersPrivate), 7L).get(30L), "admin: 批量夹动作为空");
            assertEquals(List.of(), c.fps().folderActionsForBatch(List.of(othersPrivate), 7L).get(30L),
                    "admin: 夹行动作为空");
            // ② 文件
            for (String action : List.of(FolderPermissionService.P_VIEW, FolderPermissionService.P_DOWNLOAD,
                    FolderPermissionService.P_DELETE, FolderPermissionService.P_SHARE,
                    FolderPermissionService.P_RENAME, FolderPermissionService.P_REPLACE)) {
                assertFalse(c.fps().checkFile(500L, action, 7L), "admin 不可对别人私人文件 " + action);
            }
            assertEquals(List.of(), c.fps().permsForFiles(List.of(privateFile(500L, null, 99L)), 7L).get(500L),
                    "admin: 别人私人文件的行级动作为空");
            assertFalse(c.fps().canRollbackVersion(privateFile(500L, null, 99L), 7L), "admin 不可回滚别人私人文件的版本");
            // ③ admin 自己的私人空间照旧全权
            assertTrue(c.fps().check(31L, FolderPermissionService.P_VIEW, 7L), "admin 自己的私人夹照旧");
            assertTrue(c.fps().checkFile(501L, FolderPermissionService.P_DELETE, 7L), "admin 自己的私人文件照旧");
            // ④ admin 的跨组织数据面不受影响(DEC-020 只收私人)
            assertTrue(c.fps().check(40L, FolderPermissionService.P_VIEW, 7L), "public 夹: admin 数据面全通不变");
        }
    }

    @Test
    void configuredGrants_doNotOpenOthersPrivate_legacyRowsAndUnifiedEngine() {
        Ctx c = subordinatesPrivateSpace();
        // 旧表: USER 级 FILE 定向授权(整个私人空间, view,download,rename,replace,delete,share, 永久)
        com.aigicrm.module.file.mapper.BizFolderTypeDefaultMapper grantMapper =
                (com.aigicrm.module.file.mapper.BizFolderTypeDefaultMapper)
                        org.springframework.test.util.ReflectionTestUtils.getField(c.fps(), "grantMapper");
        com.aigicrm.module.file.entity.BizFolderTypeDefault grant = new com.aigicrm.module.file.entity.BizFolderTypeDefault();
        grant.setObjectType(FolderPermissionService.OBJ_FILE);
        grant.setFolderType("private");
        grant.setSubjectType("USER");
        grant.setSubjectId(7L);
        grant.setPerms("view,download,rename,replace,delete,share");
        when(grantMapper.selectList(any(Wrapper.class))).thenReturn(List.of(grant));
        // 统一授权引擎: 一律 ALLOW
        FileGrantService engine = mock(FileGrantService.class);
        when(engine.decideFile(any(), any(), any())).thenReturn(FileGrantService.Decision.ALLOW);
        when(engine.decideFolder(any(), any(), any())).thenReturn(FileGrantService.Decision.ALLOW);
        when(engine.decideFoldersMulti(any(), any(), any())).thenReturn(
                Map.of(30L, Map.of("rename", FileGrantService.Decision.ALLOW, "delete", FileGrantService.Decision.ALLOW)));
        org.springframework.test.util.ReflectionTestUtils.setField(c.fps(), "fileGrantService", engine);

        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            stubUser(m, 7L);
            // 【拍板 A 的「例外授权仍放行」已随 DEC-020 回收】权限中心配的授权打不开别人的私人空间
            assertFalse(c.fps().checkFile(500L, FolderPermissionService.P_VIEW, 7L),
                    "私人文件: 旧表类型授权不生效(grantGranted 排在私人判定之后)");
            assertFalse(c.fps().checkFile(500L, FolderPermissionService.P_DELETE, 7L), "私人文件: 引擎 ALLOW 不生效");
            assertFalse(c.fps().check(30L, FolderPermissionService.P_VIEW, 7L), "私人夹: 引擎 ALLOW 不生效");
            assertFalse(c.fps().check(30L, FolderPermissionService.P_DELETE, 7L), "私人夹: 旧表授权不生效");
            assertEquals(List.of(), c.fps().permsForFiles(List.of(privateFile(500L, null, 99L)), 7L).get(500L),
                    "私人文件: 授权不点亮行级按钮");
            assertEquals(List.of(), c.fps().folderActionsForBatch(List.of(folder(30L, 99L, "private")), 7L).get(30L),
                    "私人夹: 引擎 ALLOW 不点亮夹行动作");
        }
    }

    @Test
    void privateFile_noGrant_matrixUserDenied_evenSameDept() {
        Ctx c = subordinatesPrivateSpace();
        com.aigicrm.module.file.mapper.BizFolderTypeDefaultMapper grantMapper =
                (com.aigicrm.module.file.mapper.BizFolderTypeDefaultMapper)
                        org.springframework.test.util.ReflectionTestUtils.getField(c.fps(), "grantMapper");
        when(grantMapper.selectList(any(Wrapper.class))).thenReturn(List.of());
        SysUser peer = new SysUser(); // 非上级链
        when(c.userMapper().selectById(99L)).thenReturn(peer);

        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            stubUser(m, 7L);
            assertFalse(c.fps().checkFile(500L, FolderPermissionService.P_VIEW, 7L),
                    "私人无夹文件: 同部门同事即使用户矩阵含上传人也不可见(收口核心; 修复前=true)");
        }
    }

    @Test
    void folderOwner_getsFullActionsForFilesInOwnPrivateFolder() {
        Ctx c = ctx(widestMatrix());
        when(c.folderMapper().selectById(30L)).thenReturn(folder(30L, 7L, "private"));
        when(c.folderMapper().selectByIds(any())).thenReturn(List.of(folder(30L, 7L, "private")));
        // 历史数据: 88(非夹主)当年经上级链/授权把文件传进了 7 的私人夹
        BizFile legacy = privateFile(600L, 30L, 88L);
        when(c.fileMapper().selectById(600L)).thenReturn(legacy);
        SysUser outsider = new SysUser();
        when(c.userMapper().selectById(88L)).thenReturn(outsider);

        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            stubUser(m, 7L);
            // 夹主的夹=本人的空间: 夹内文件全动作
            assertTrue(c.fps().checkFile(600L, FolderPermissionService.P_DELETE, 7L), "私人夹主可管夹内文件");
            List<String> own = c.fps().permsForFiles(List.of(legacy), 7L).get(600L);
            assertTrue(own.containsAll(List.of("view", "download", "rename", "replace", "share", "delete")),
                    "私人夹主: 行级全动作, 实际=" + own);
            // 上传者本人仍可管自己传的文件
            assertTrue(c.fps().checkFile(600L, FolderPermissionService.P_DELETE, 88L), "上传者恒可管");
            // 第三人: 既不是夹主也不是上传者 → 不可见
            assertFalse(c.fps().checkFile(600L, FolderPermissionService.P_VIEW, 9L), "第三人对私人夹内文件不可见");
            assertEquals(List.of(), c.fps().permsForFiles(List.of(legacy), 9L).get(600L), "第三人: 行级动作为空");
        }
    }

    @Test
    void ownerlessPrivateFolder_visibleToNobody_uploaderOfItsFilesStillManagesOwn() {
        Ctx c = ctx(widestMatrix());
        BizFileFolder orphan = folder(32L, null, "private"); // owner_id 为空的历史脏数据
        when(c.folderMapper().selectById(32L)).thenReturn(orphan);
        when(c.fileMapper().selectById(700L)).thenReturn(privateFile(700L, 32L, 99L));

        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            stubAdminWithEveryCode(m, 7L);
            assertFalse(c.fps().check(32L, FolderPermissionService.P_VIEW, 7L), "无主私人夹: admin 也看不到");
            assertTrue(c.fps().permsFor(32L, 7L).isEmpty(), "无主私人夹: 动作为空");
            assertFalse(c.fps().checkFile(700L, FolderPermissionService.P_VIEW, 7L), "无主私人夹里的文件: admin 也看不到");
            assertTrue(c.fps().checkFile(700L, FolderPermissionService.P_VIEW, 99L), "上传者本人仍可管");
        }
    }

    @Test
    void missingFolderOrFile_failsClosed_evenForAdmin() {
        Ctx c = ctx(widestMatrix());

        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            stubAdminWithEveryCode(m, 7L);
            // DEC-020 把「先查对象再判私人」放在 admin 旁路之前: 对象不存在时不再按动作码放行
            assertFalse(c.fps().check(404L, FolderPermissionService.P_DELETE, 7L), "夹不存在: 拒绝");
            assertFalse(c.fps().checkFile(404L, FolderPermissionService.P_DELETE, 7L), "文件不存在: 拒绝");
        }
    }
}
