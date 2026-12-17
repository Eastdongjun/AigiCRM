package com.aigicrm.module.file.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.common.auth.PermEpochService;
import com.aigicrm.module.file.entity.BizFileFolder;
import com.aigicrm.module.file.entity.BizFolderTypeDefault;
import com.aigicrm.module.file.mapper.BizFileFolderMapper;
import com.aigicrm.module.file.mapper.BizFolderTypeDefaultMapper;
import com.aigicrm.module.system.entity.SysRole;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysRoleMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.security.SecurityUtils;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 【2026-11-10 文件权限终版】例外授权面回归:
 * 校验(对象组词表/主体/过期必填晚于当前/定向夹存在) + edit 伞归一 + upsert + 续期/删除。
 */
class FolderTypeDefaultServiceTest {

    private final BizFolderTypeDefaultMapper grantMapper = mock(BizFolderTypeDefaultMapper.class);
    private final BizFileFolderMapper folderMapper = mock(BizFileFolderMapper.class);
    private final SysRoleMapper roleMapper = mock(SysRoleMapper.class);
    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    /** 【A2 §2.5】双写协作 mock：旧表入口保存/删除/续期必须同步触发新表 upsert/清理 */
    private final LegacyFileGrantSyncService legacySync = mock(LegacyFileGrantSyncService.class);
    private final FolderTypeDefaultService svc =
            new FolderTypeDefaultService(grantMapper, folderMapper, roleMapper, userMapper,
                    mock(com.aigicrm.security.SecurityAuditService.class), legacySync);

    /** 【P4.2】把 epoch mock 绑到服务私有字段（生产由 Spring 注入）。 */
    private PermEpochService bindEpoch() {
        PermEpochService epoch = mock(PermEpochService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(svc, "permEpochService", epoch);
        return epoch;
    }

    private SysRole role(long id, String code, int status) {
        SysRole r = new SysRole(); r.setId(id); r.setRoleCode(code); r.setStatus(status); return r;
    }

    @Test
    void saveGrant_rejectsBadInput() {
        LocalDateTime exp = LocalDateTime.now().plusDays(30);
        saveGrantRejected("company", "FILE", null, null, null, "ROLE", 9L, List.of("view"), exp);
        saveGrantRejected("public", "TEAM", null, null, null, "ROLE", 9L, List.of("view"), exp);
        saveGrantRejected("public", "FOLDER", null, null, null, "ROLE", 9L, List.of("view"), exp); // FOLDER 词表不含 view
        saveGrantRejected("public", "FILE", null, null, null, "ROLE", 9L, List.of("create"), exp); // FILE 词表不含 create
        saveGrantRejected("public", "FILE", null, null, null, "ROLE", 9L, List.of(), exp);
        // 【2026-11-10 用户令】到期可选: NULL=永久不再拒绝; 填过去时间仍拒绝
        saveGrantRejected("public", "FILE", null, null, null, "ROLE", 9L, List.of("view"), LocalDateTime.now().minusDays(1));
        when(roleMapper.selectById(9L)).thenReturn(role(9L, "05", 0));
        saveGrantRejected("public", "FILE", null, null, null, "ROLE", 9L, List.of("view"), exp); // 停用角色
        when(folderMapper.selectById(500L)).thenReturn(null);
        saveGrantRejected("public", "FILE", 500L, null, null, "ROLE", 9L, List.of("view"), exp); // 定向夹不存在
    }

    @Test
    void saveGrant_normalizesEditAndPersists() {
        PermEpochService epoch = bindEpoch();
        when(userMapper.selectById(42L)).thenReturn(new SysUser());
        when(grantMapper.selectOne(any())).thenReturn(null);
        LocalDateTime exp = LocalDateTime.now().plusYears(1);
        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            m.when(SecurityUtils::getCurrentUserId).thenReturn(1L);
            svc.saveGrant(new FolderTypeDefaultService.GrantCommand("public", "FILE", null, null, null, "USER", 42L, List.of("view", "edit", "download"), exp));
        }
        ArgumentCaptor<BizFolderTypeDefault> cap = ArgumentCaptor.forClass(BizFolderTypeDefault.class);
        verify(grantMapper).insert(cap.capture());
        assertEquals("FILE", cap.getValue().getObjectType());
        assertEquals("view,rename,replace,download", cap.getValue().getPerms(), "edit 伞归一为 rename+replace");
        assertEquals(exp, cap.getValue().getExpiresAt());
        // 【A2 §2.5】旧表保存必须双写新表
        verify(legacySync).syncUpsert(any(BizFolderTypeDefault.class));
        // 【P4.2】授权写点推进权限版本
        verify(epoch).markChanged();
    }

    @Test
    void renewGrant_validatesAndUpdates() {
        PermEpochService epoch = bindEpoch();
        LocalDateTime past = LocalDateTime.now().minusDays(1);
        assertThrows(BusinessException.class, () -> svc.renewGrant(1L, past));
        assertThrows(BusinessException.class, () -> svc.renewGrant(1L, null));
        BizFolderTypeDefault g = new BizFolderTypeDefault();
        g.setId(1L); g.setPerms("view"); g.setExpiresAt(LocalDateTime.now().plusDays(1));
        when(grantMapper.selectById(1L)).thenReturn(g);
        // 【FILE-TYPE-DEFAULT-DUAL-WRITE-FIX-DELTA-20261218】先看一眼主体、锁上主体行，再用锁定读重读这一行
        when(grantMapper.selectByIdForUpdate(1L)).thenReturn(g);
        LocalDateTime later = LocalDateTime.now().plusYears(1);
        svc.renewGrant(1L, later);
        assertEquals(later, g.getExpiresAt());
        verify(grantMapper).updateById(g);
        // 【A2 §2.5】续期必须刷新新表 expire_at（upsert 同 legacy_ref 行）
        verify(legacySync).syncUpsert(g);
        // 【P4.2】只有真实续期成功才推进版本（前面的非法入参不推进）
        verify(epoch).markChanged();
    }

    @Test
    void removeGrant_deletesAndKeepsSilentOnMissing() {
        PermEpochService epoch = bindEpoch();
        svc.removeGrant(999L); // 不存在=幂等静默
        verify(grantMapper, never()).deleteById(any(Long.class));
        verify(legacySync, never()).syncDelete(any());
        BizFolderTypeDefault g = new BizFolderTypeDefault(); g.setId(5L);
        when(grantMapper.selectById(5L)).thenReturn(g);
        when(grantMapper.selectByIdForUpdate(5L)).thenReturn(g);
        svc.removeGrant(5L);
        verify(grantMapper).deleteById(5L);
        // 【A2 §2.5】删除必须清空新表 ftd:<id>: 双写行（按锁定读重读出来的那一行）
        verify(legacySync).syncDelete(g);
        // 【P4.2】仅真实删除推进一次版本（不存在=幂等不推进）
        verify(epoch, times(1)).markChanged();
    }

    // ====== 【FILE-TYPE-DEFAULT-DUAL-WRITE-FIX-DELTA-20261218 · BUG-20261218-001】同一主体的保存 / 续期 / 删除排队执行 ======

    /** 保存的第一条语句是锁主体行：角色锁角色行、人员锁人员行；之后才读旧表、写旧表 */
    @Test
    void saveGrant_takesTheSubjectRowLockBeforeAnythingElse() {
        initLambdaCache();
        LocalDateTime exp = LocalDateTime.now().plusDays(30);
        List<String> timeline = new ArrayList<>();
        when(roleMapper.selectByIdForUpdate(9L)).thenAnswer(a -> { timeline.add("lock role"); return null; });
        when(roleMapper.selectById(9L)).thenAnswer(a -> { timeline.add("check role"); return role(9L, "05", 1); });
        when(userMapper.selectByIdForUpdate(42L)).thenAnswer(a -> { timeline.add("lock user"); return null; });
        when(userMapper.selectById(42L)).thenAnswer(a -> { timeline.add("check user"); return new SysUser(); });
        when(grantMapper.selectOne(any())).thenAnswer(a -> { timeline.add("find existing"); return null; });
        when(grantMapper.insert(any(BizFolderTypeDefault.class))).thenAnswer(a -> { timeline.add("insert"); return 1; });
        doAnswer(a -> { timeline.add("sync new table"); return null; })
                .when(legacySync).syncUpsert(any(BizFolderTypeDefault.class));

        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            m.when(SecurityUtils::getCurrentUserId).thenReturn(1L);
            svc.saveGrant(new FolderTypeDefaultService.GrantCommand("public", "FILE", null, null, null,
                    "ROLE", 9L, List.of("view"), exp));
            svc.saveGrant(new FolderTypeDefaultService.GrantCommand("public", "FILE", null, null, null,
                    "USER", 42L, List.of("view"), exp));
        }
        assertEquals(List.of("lock role", "check role", "find existing", "insert", "sync new table",
                "lock user", "check user", "find existing", "insert", "sync new table"), timeline);
    }

    /** 删除：先看一眼主体是谁 → 锁主体行 → 锁定读重读这一行 → 删的是、同步到新表的都是重读出来的那一行 */
    @Test
    void removeGrant_rereadsTheRowAfterTakingTheLock() {
        initLambdaCache();
        BizFolderTypeDefault glance = new BizFolderTypeDefault();
        glance.setId(5L); glance.setSubjectType("ROLE"); glance.setSubjectId(9L); glance.setPerms("view");
        BizFolderTypeDefault locked = new BizFolderTypeDefault();
        locked.setId(5L); locked.setSubjectType("ROLE"); locked.setSubjectId(9L);
        locked.setPerms("view,rename,replace,share,delete");   // 等锁的时候别的请求把这一行改了
        List<String> timeline = new ArrayList<>();
        when(grantMapper.selectById(5L)).thenAnswer(a -> { timeline.add("look"); return glance; });
        when(roleMapper.selectByIdForUpdate(9L)).thenAnswer(a -> { timeline.add("lock role"); return null; });
        when(grantMapper.selectByIdForUpdate(5L)).thenAnswer(a -> { timeline.add("reread"); return locked; });
        when(grantMapper.deleteById(5L)).thenAnswer(a -> { timeline.add("delete"); return 1; });
        doAnswer(a -> { timeline.add("sync delete"); return null; }).when(legacySync).syncDelete(locked);

        svc.removeGrant(5L);

        assertEquals(List.of("look", "lock role", "reread", "delete", "sync delete"), timeline);
    }

    /** 等锁的时候这一行被别的请求删掉了：什么都不做（不删、不同步、不推进版本） */
    @Test
    void removeGrant_staysSilentWhenTheRowIsGoneByTheTimeTheLockArrives() {
        BizFolderTypeDefault glance = new BizFolderTypeDefault();
        glance.setId(5L); glance.setSubjectType("ROLE"); glance.setSubjectId(9L);
        when(grantMapper.selectById(5L)).thenReturn(glance);
        when(grantMapper.selectByIdForUpdate(5L)).thenReturn(null);
        svc.removeGrant(5L);
        verify(grantMapper, never()).deleteById(any(Long.class));
        verify(legacySync, never()).syncDelete(any());
        verify(roleMapper).selectByIdForUpdate(9L);
    }

    /** 三个写入口的事务隔离级别钉成「读已提交」：排队等锁的那个请求拿到锁以后要读到前一个请求提交后的旧行，并集才算得对 */
    @Test
    void writeEntriesRunInReadOnlyCommittedTransactions() {
        int found = 0;
        for (java.lang.reflect.Method m : FolderTypeDefaultService.class.getDeclaredMethods()) {
            if (!List.of("saveGrant", "renewGrant", "removeGrant").contains(m.getName())) continue;
            org.springframework.transaction.annotation.Transactional tx =
                    m.getAnnotation(org.springframework.transaction.annotation.Transactional.class);
            assertNotNull(tx, m.getName() + " 必须是事务方法");
            assertEquals(org.springframework.transaction.annotation.Isolation.READ_COMMITTED, tx.isolation(),
                    m.getName() + " 的事务隔离级别");
            found++;
        }
        assertEquals(3, found, "保存、续期、删除三个入口都要钉");
    }

    // ====== 【DEC-020 2026-12-06】私人空间仅上传者本人可访问: 这张表不再接受私人空间的授权 ======

    /** 本类的 Lambda 条件构造需要 MP 实体缓存(不依赖同一 JVM 里别的测试类先初始化) */
    private void initLambdaCache() {
        MybatisConfiguration cfg = new MybatisConfiguration();
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(cfg, ""), BizFolderTypeDefault.class);
    }

    private BizFileFolder folder(long id, String type) {
        BizFileFolder f = new BizFileFolder();
        f.setId(id);
        f.setFolderType(type);
        f.setFolderName("夹" + id);
        return f;
    }

    @Test
    void saveGrant_rejectsPrivateSpace_publicFolderTargetStillSaves() {
        initLambdaCache();
        LocalDateTime exp = LocalDateTime.now().plusDays(30);
        when(roleMapper.selectById(9L)).thenReturn(role(9L, "05", 1));
        // 三种写法都指向私人空间: 类型默认/整空间(folderType=private)、定向到私人夹 → 报裁决口径
        BusinessException typeLevel = saveGrantRejected("private", "FILE", null, null, null, "ROLE", 9L, List.of("view"), exp);
        assertTrue(typeLevel.getMessage().contains("私人空间"), "实际: " + typeLevel.getMessage());
        when(folderMapper.selectById(30L)).thenReturn(folder(30L, "private"));
        BusinessException folderLevel = saveGrantRejected("public", "FILE", 30L, null, null, "ROLE", 9L, List.of("view"), exp);
        assertTrue(folderLevel.getMessage().contains("私人空间"), "实际: " + folderLevel.getMessage());
        verify(grantMapper, never()).insert(any(BizFolderTypeDefault.class));
        verify(legacySync, never()).syncUpsert(any());
        // 定向到公共夹照旧可存(收的是私人, 不是整条授权通道)
        when(folderMapper.selectById(40L)).thenReturn(folder(40L, "public"));
        when(grantMapper.selectOne(any())).thenReturn(null);
        svc.saveGrant(new FolderTypeDefaultService.GrantCommand("public", "FILE", 40L, null, null, "ROLE", 9L, List.of("view"), exp));
        verify(grantMapper).insert(any(BizFolderTypeDefault.class));
    }

    @Test
    void renewGrant_rejectsPrivateRow() {
        // 【DEC-020】私人空间的旧行运行期已不生效: 不给续期, 只能删除
        BizFolderTypeDefault g = new BizFolderTypeDefault();
        g.setId(9L);
        g.setFolderType("private");
        g.setPerms("view");
        when(grantMapper.selectById(9L)).thenReturn(g);
        when(grantMapper.selectByIdForUpdate(9L)).thenReturn(g);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> svc.renewGrant(9L, LocalDateTime.now().plusDays(1)));
        assertTrue(ex.getMessage().contains("私人空间"), "实际: " + ex.getMessage());
        verify(grantMapper, never()).updateById(any(BizFolderTypeDefault.class));
    }

    @Test
    void listGrants_flagsPrivateRowsIneffective_publicRowsNot() {
        // 【DEC-020】私人类型行、以及定向到私人夹的行(即便 folder_type 记成了别的)都标 ineffective=true; 公共行=false
        initLambdaCache();
        BizFolderTypeDefault privateType = new BizFolderTypeDefault();
        privateType.setId(1L);
        privateType.setFolderType("private");
        privateType.setObjectType("FILE");
        privateType.setSubjectType("ROLE");
        privateType.setSubjectId(9L);
        privateType.setPerms("view");
        BizFolderTypeDefault publicType = new BizFolderTypeDefault();
        publicType.setId(2L);
        publicType.setFolderType("public");
        publicType.setObjectType("FILE");
        publicType.setSubjectType("ROLE");
        publicType.setSubjectId(9L);
        publicType.setPerms("view");
        BizFolderTypeDefault mislabeledFolderRow = new BizFolderTypeDefault();
        mislabeledFolderRow.setId(3L);
        mislabeledFolderRow.setFolderType("public");
        mislabeledFolderRow.setObjectType("FILE");
        mislabeledFolderRow.setFolderId(30L);
        mislabeledFolderRow.setSubjectType("ROLE");
        mislabeledFolderRow.setSubjectId(9L);
        mislabeledFolderRow.setPerms("view");
        when(grantMapper.selectList(any())).thenReturn(List.of(privateType, publicType, mislabeledFolderRow));
        when(folderMapper.selectById(30L)).thenReturn(folder(30L, "private"));

        java.util.Map<Long, Boolean> ineffective = new java.util.HashMap<>();
        for (java.util.Map<String, Object> row : svc.listGrants()) {
            ineffective.put((Long) row.get("id"), (Boolean) row.get("ineffective"));
        }
        assertEquals(true, ineffective.get(1L), "私人类型行 → 已失效");
        assertEquals(false, ineffective.get(2L), "公共类型行 → 正常");
        assertEquals(true, ineffective.get(3L), "定向到私人夹的行 → 已失效");
    }

    @Test
    void saveGrant_acceptsEveryRelativeTier_rejectsUnknownLevel() {
        // 【PERM-SCOPE-DELTA-20261206 R1】旧表「数据范围」与其它模块同一套档位: 每一档都能存且原样落库, 清单外的码拒绝。
        // 期望清单取自枚举而不是词表本身——词表被改窄(退回经典四档)时这里要先红。
        // 档位码不得超过列宽 20(V2026.12.06.2 加宽后的 biz_folder_type_default.scope_level): 以后新增更长的码,
        // 这里先红, 提醒先加宽列。
        initLambdaCache();
        bindEpoch();
        when(roleMapper.selectById(9L)).thenReturn(role(9L, "05", 1));
        List<String> tiers = java.util.Arrays.stream(com.aigicrm.common.enums.DataScopeType.activeTiers())
                .map(com.aigicrm.common.enums.DataScopeType::getCode)
                .filter(code -> !com.aigicrm.common.scope.ModuleScopeModels.FILE_SCOPE_LEVEL_ALL.equals(code))
                .toList();
        LocalDateTime exp = LocalDateTime.now().plusDays(30);
        for (String level : tiers) {
            assertTrue(level.length() <= 20, "档位码超过旧表列宽 20, 需要先加宽 biz_folder_type_default.scope_level: " + level);
            svc.saveGrant(new FolderTypeDefaultService.GrantCommand("public", "FILE", null, null, level, "ROLE", 9L, List.of("view"), exp));
        }
        ArgumentCaptor<BizFolderTypeDefault> cap = ArgumentCaptor.forClass(BizFolderTypeDefault.class);
        verify(grantMapper, times(tiers.size())).insert(cap.capture());
        assertEquals(tiers, cap.getAllValues().stream().map(BizFolderTypeDefault::getScopeLevel).toList());
        BusinessException bad = saveGrantRejected("public", "FILE", null, null, "bogus", "ROLE", 9L, List.of("view"), exp);
        assertTrue(bad.getMessage().contains("非法数据范围"), "实际: " + bad.getMessage());
    }

    private BusinessException saveGrantRejected(String folderType, String objectType, Long folderId,
                                                Long scopeOrgId, String scopeLevel, String subjectType,
                                                Long subjectId, List<String> perms, LocalDateTime expiresAt) {
        var cmd = new FolderTypeDefaultService.GrantCommand(folderType, objectType,
                folderId, scopeOrgId, scopeLevel, subjectType, subjectId, perms, expiresAt);
        return assertThrows(BusinessException.class, () -> svc.saveGrant(cmd));
    }
}
