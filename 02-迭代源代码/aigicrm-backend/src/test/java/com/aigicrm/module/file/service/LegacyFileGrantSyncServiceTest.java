package com.aigicrm.module.file.service;

import com.aigicrm.module.file.entity.BizFileGrant;
import com.aigicrm.module.file.entity.BizFolderTypeDefault;
import com.aigicrm.module.file.mapper.BizFileGrantMapper;
import com.aigicrm.module.file.mapper.BizFolderTypeDefaultMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 【A2 §2.5】双写服务单测（QC 复审结论 §二③ 清单）：
 * ①改配置后 legacy_ref 不被改成新行（更新原行、保留 source）②动作集变化删旧插新
 * ③删除旧行后 ftd:&lt;id&gt;: 全清 ④create 保留、rename/replace 归并 edit
 * ⑤映射与迁移草案逐口径一致（SPACE/blank 归一/scope_mode/scope_org_id=NULL/inherit）。
 *
 * <p>【FILE-TYPE-DEFAULT-DUAL-WRITE-FIX-DELTA-20261218 · BUG-20261218-001】按「一组旧配置」对齐（INV-14）：
 * ⑥同组两行的共用动作项只留一行——挂在另一行名下时接着用，不插 ⑦一边取消、另一行还有的不删
 * ⑧删一行后留下的行改挂到剩下的那一行 ⑨新插的行挂在编号最小的旧行下 ⑩到期：任一永久则永久，否则最晚
 * ⑪手工行占着位置时不碰。唯一键撞不撞得到只有真库能证明，见 {@code FileTypeDefaultDualWriteIT}。</p>
 */
class LegacyFileGrantSyncServiceTest {

    /** 文件动作那一行（编号小）与文件夹动作那一行（编号大）：生产上角色 10 / 11 的样子 */
    private static final long FILE_ROW = 165L;
    private static final long FOLDER_ROW = 185L;
    private static final String FILE_FULL = "view,download,replace,share,rename,upload";
    private static final String FOLDER_ALL = "create,rename,delete";
    private static final String SELF = "self";

    private final BizFileGrantMapper grantMapper = mock(BizFileGrantMapper.class);
    private final BizFolderTypeDefaultMapper defaultMapper = mock(BizFolderTypeDefaultMapper.class);
    private final LegacyFileGrantSyncService svc = new LegacyFileGrantSyncService(grantMapper, defaultMapper);

    @BeforeEach
    void initLambdaCache() {
        MybatisConfiguration cfg = new MybatisConfiguration();
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(cfg, ""), BizFileGrant.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(cfg, ""), BizFolderTypeDefault.class);
    }

    private BizFolderTypeDefault old(long id, String folderType, String objectType, Long folderId,
                                     String scopeLevel, String perms, LocalDateTime expires) {
        BizFolderTypeDefault g = new BizFolderTypeDefault();
        g.setId(id);
        g.setFolderType(folderType);
        g.setObjectType(objectType);
        g.setFolderId(folderId);
        g.setScopeLevel(scopeLevel);
        g.setSubjectType("ROLE");
        g.setSubjectId(9L);
        g.setPerms(perms);
        g.setExpiresAt(expires);
        g.setCreatedBy(1L);
        return g;
    }

    /** 新表里一行：公共空间（scopeLevel 传 null = 不限），字段都对得上这个位置 */
    private BizFileGrant row(long id, String ref, String source, String scopeLevel) {
        BizFileGrant g = new BizFileGrant();
        g.setId(id);
        g.setTenantId(1L);
        g.setSubjectType("ROLE");
        g.setSubjectId(9L);
        g.setObjectType("SPACE");
        g.setSpaceType("public");
        g.setAction(ref == null ? "edit" : ref.substring(ref.lastIndexOf(':') + 1));   // 手工行没有挂靠标识
        g.setEffect("ALLOW");
        g.setInherit(0);
        g.setScopeOrgId(null);
        g.setScopeMode(scopeLevel == null ? FileGrantService.SCOPE_ANY : FileGrantService.SCOPE_RELATIVE);
        g.setScopeLevel(scopeLevel);
        g.setLegacyRef(ref);
        g.setSource(source);
        return g;
    }

    /** 这一组旧行（旧表是替身，按传进来的清单回） */
    private void siblings(BizFolderTypeDefault... rows) {
        when(defaultMapper.selectList(any(Wrapper.class))).thenReturn(List.of(rows));
    }

    /** 名下现在有的新表行 */
    private void owned(BizFileGrant... rows) {
        when(grantMapper.selectList(any(Wrapper.class))).thenReturn(List.of(rows));
    }

    /** 这个位置上没有别的行 */
    private void nothingAtKey() {
        when(grantMapper.selectOne(any(Wrapper.class))).thenReturn(null);
    }

    @SuppressWarnings("unchecked")
    private List<LambdaUpdateWrapper<BizFileGrant>> capturedUpdates() {
        ArgumentCaptor<LambdaUpdateWrapper<BizFileGrant>> cap = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(grantMapper, atLeast(0)).update(any(), cap.capture());
        return cap.getAllValues();
    }

    /** 捕获下来的 update 是按编号改一行的：取出改 rowId 这一行的那个 */
    private static LambdaUpdateWrapper<BizFileGrant> updateOf(List<LambdaUpdateWrapper<BizFileGrant>> updates, long rowId) {
        Pattern where = Pattern.compile("paramNameValuePairs\\.(\\w+)}");
        for (LambdaUpdateWrapper<BizFileGrant> update : updates) {
            String segment = update.getSqlSegment();
            String set = update.getSqlSet();
            Matcher m = where.matcher(segment);
            if (m.find() && Objects.equals(update.getParamNameValuePairs().get(m.group(1)), rowId)) {
                return update;
            }
            assertNotNull(set, "update 必须带 set");
        }
        throw new AssertionError("没有改编号 " + rowId + " 这一行的 update");
    }

    /** 这一行有没有 set 某一列 */
    private static boolean setsColumn(LambdaUpdateWrapper<BizFileGrant> update, String column) {
        String sqlSet = update.getSqlSet();
        return sqlSet != null && Pattern.compile(column + "=#\\{ew\\.paramNameValuePairs\\.(\\w+)}").matcher(sqlSet).find();
    }

    /** 这一行给某一列 set 的值 */
    private static Object setValue(LambdaUpdateWrapper<BizFileGrant> update, String column) {
        String sqlSet = update.getSqlSet();
        Matcher m = Pattern.compile(column + "=#\\{ew\\.paramNameValuePairs\\.(\\w+)}").matcher(sqlSet);
        assertTrue(m.find(), "这一行没有 set " + column + "：" + sqlSet);
        return update.getParamNameValuePairs().get(m.group(1));
    }

    private static BizFileGrant inserted(String action, List<BizFileGrant> rows) {
        return rows.stream().filter(g -> action.equals(g.getAction())).findFirst()
                .orElseThrow(() -> new AssertionError("没有插 " + action + " 这一行"));
    }

    @Test
    void insertMapsRowPerActionAndMergesEdit() {
        // 旧行 perms=view,upload,rename,replace,create → 4 个动作行（rename+replace 归并 edit 一行，create 保留）
        owned();
        nothingAtKey();
        svc.syncUpsert(old(160L, "public", "FILE", null, null,
                "view,upload,rename,replace,create", null));
        ArgumentCaptor<BizFileGrant> cap = ArgumentCaptor.forClass(BizFileGrant.class);
        verify(grantMapper, times(4)).insert(cap.capture());
        List<BizFileGrant> rows = cap.getAllValues();
        assertEquals(4, rows.size());
        // SPACE 行映射口径（与 V2026.11.18.2 逐项对齐）
        for (BizFileGrant g : rows) {
            assertEquals("SPACE", g.getObjectType());
            assertNull(g.getObjectId());
            assertEquals("public", g.getSpaceType());
            assertEquals("ROLE", g.getSubjectType());
            assertEquals(9L, g.getSubjectId());
            assertEquals("ALLOW", g.getEffect());
            assertEquals(0, g.getInherit(), "SPACE 行 inherit=0（B-2）");
            assertNull(g.getScopeOrgId(), "旧 scope_org_id 被旧引擎忽略，迁移置 NULL");
            assertEquals(FileGrantService.SCOPE_ANY, g.getScopeMode());
            assertNull(g.getScopeLevel());
            assertEquals("dual_write", g.getSource());
            assertTrue(g.getLegacyRef().startsWith("ftd:160:"));
        }
        // 动作集合 = view/upload/edit/create（rename/replace 归并）
        assertEquals(List.of("view", "upload", "edit", "create"),
                rows.stream().map(BizFileGrant::getAction).toList());
        assertEquals("ftd:160:view", rows.get(0).getLegacyRef());
        assertEquals("ftd:160:edit", rows.get(2).getLegacyRef());
    }

    @Test
    void relativeLevelKeptAndBlankFolderTypeNormalized() {
        owned();
        nothingAtKey();
        // scope_level=region → RELATIVE 保留；folder_type 空白 → space_type=NULL（B-3 归一）
        svc.syncUpsert(old(161L, " ", "FILE", null, "region", "view", null));
        ArgumentCaptor<BizFileGrant> cap = ArgumentCaptor.forClass(BizFileGrant.class);
        verify(grantMapper).insert(cap.capture());
        assertEquals(FileGrantService.SCOPE_RELATIVE, cap.getValue().getScopeMode());
        assertEquals("region", cap.getValue().getScopeLevel());
        assertNull(cap.getValue().getSpaceType(), "blank folder_type 归一 NULL=任意空间");
    }

    @Test
    void everyRelativeTierPassesThroughUnchanged() {
        // 【PERM-SCOPE-DELTA-20261206 R1】旧表档位放开到全部档位后, 双写逐档原样透传(RELATIVE + 同一个档位码),
        // 新旧两套判定才能"同码同义"。期望清单取自枚举而不是词表本身——词表被改窄时这里要先红。
        owned();
        nothingAtKey();
        List<String> tiers = java.util.Arrays.stream(com.aigicrm.common.enums.DataScopeType.activeTiers())
                .map(com.aigicrm.common.enums.DataScopeType::getCode)
                .filter(code -> !com.aigicrm.common.scope.ModuleScopeModels.FILE_SCOPE_LEVEL_ALL.equals(code))
                .toList();
        for (int i = 0; i < tiers.size(); i++) {
            svc.syncUpsert(old(200L + i, "public", "FILE", null, tiers.get(i), "view", null));
        }
        ArgumentCaptor<BizFileGrant> cap = ArgumentCaptor.forClass(BizFileGrant.class);
        verify(grantMapper, times(tiers.size())).insert(cap.capture());
        assertEquals(tiers, cap.getAllValues().stream().map(BizFileGrant::getScopeLevel).toList());
        for (BizFileGrant g : cap.getAllValues()) {
            assertEquals(FileGrantService.SCOPE_RELATIVE, g.getScopeMode());
        }
    }

    @Test
    void folderTargetedRowMapsToFolderInherit1() {
        owned();
        nothingAtKey();
        svc.syncUpsert(old(162L, "public", "FILE", 7L, null, "view", LocalDateTime.now().plusDays(3)));
        ArgumentCaptor<BizFileGrant> cap = ArgumentCaptor.forClass(BizFileGrant.class);
        verify(grantMapper).insert(cap.capture());
        assertEquals("FOLDER", cap.getValue().getObjectType());
        assertEquals(7L, cap.getValue().getObjectId());
        assertEquals(1, cap.getValue().getInherit());
        assertNull(cap.getValue().getSpaceType());
        assertNotNull(cap.getValue().getExpireAt());
    }

    @Test
    void existingRowIsUpdatedInPlaceKeepingSourceAndRef() {
        // 已有迁移行（source=legacy）：改配置后按行更新，legacy_ref/source 不漂移、不新插
        owned();
        when(grantMapper.selectOne(any(Wrapper.class))).thenReturn(row(900L, "ftd:163:view", "legacy", null));
        svc.syncUpsert(old(163L, "public", "FILE", null, null, "view",
                LocalDateTime.now().plusDays(9)));
        verify(grantMapper, never()).insert(any(BizFileGrant.class));
        verify(grantMapper).update(any(), any(Wrapper.class));
        // legacy_ref 恒定（幂等键），source 保留：断言无 delete/insert、仅 update
        verify(grantMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void actionSetChangeDeletesStaleAndUpsertsNew() {
        // 上次双写有 view+edit 两行；本次 perms 只剩 download → view/edit 行删除，插 download 行
        owned(row(901L, "ftd:164:view", "dual_write", null), row(902L, "ftd:164:edit", "legacy", null));
        nothingAtKey();
        svc.syncUpsert(old(164L, "public", "FILE", null, null, "download", null));
        verify(grantMapper).deleteById(901L);
        verify(grantMapper).deleteById(902L);
        ArgumentCaptor<BizFileGrant> cap = ArgumentCaptor.forClass(BizFileGrant.class);
        verify(grantMapper).insert(cap.capture());
        assertEquals("download", cap.getValue().getAction());
        assertEquals("ftd:164:download", cap.getValue().getLegacyRef());
    }

    @Test
    void syncDeleteClearsAllPrefixRows() {
        owned(row(910L, "ftd:165:view", "legacy", null), row(911L, "ftd:165:edit", "dual_write", null));
        svc.syncDelete(old(165L, "public", "FILE", null, null, "view,rename", null));
        verify(grantMapper).deleteById(910L);
        verify(grantMapper).deleteById(911L);
        verify(grantMapper, never()).insert(any(BizFileGrant.class));
    }

    @Test
    void editUmbrellaInPermsMergesToSingleEditRow() {
        // 'edit' 伞词（旧 ACL 转换行遗留）与 rename/replace 同归并：只有一行 edit
        owned();
        nothingAtKey();
        svc.syncUpsert(old(166L, "private", "FILE", null, null, "edit,rename", null));
        ArgumentCaptor<BizFileGrant> cap = ArgumentCaptor.forClass(BizFileGrant.class);
        verify(grantMapper, times(1)).insert(cap.capture());
        assertEquals("edit", cap.getValue().getAction());
    }

    // ====== 【FILE-TYPE-DEFAULT-DUAL-WRITE-FIX-DELTA-20261218】按一组旧配置对齐（INV-14） ======

    /** ⑥ 生产的场景（角色 11）：存文件夹动作时，「改名」那一行已经挂在文件动作那一行名下——接着用，不能再插一行 */
    @Test
    void sharedActionHeldByTheSiblingRowIsReusedNotInserted() {
        BizFolderTypeDefault file = old(FILE_ROW, "public", "FILE", null, SELF, FILE_FULL, null);
        BizFolderTypeDefault folder = old(FOLDER_ROW, "public", "FOLDER", null, SELF, FOLDER_ALL, null);
        siblings(file, folder);
        owned(row(206L, "ftd:165:view", "legacy", SELF), row(205L, "ftd:165:download", "legacy", SELF),
                row(204L, "ftd:165:upload", "legacy", SELF), row(203L, "ftd:165:edit", "legacy", SELF),
                row(202L, "ftd:165:share", "legacy", SELF),
                row(512L, "ftd:185:create", "dual_write", SELF), row(514L, "ftd:185:delete", "dual_write", SELF));
        nothingAtKey();

        svc.syncUpsert(folder);

        verify(grantMapper, never()).insert(any(BizFileGrant.class));
        verify(grantMapper, never()).deleteById(any(Long.class));
        List<LambdaUpdateWrapper<BizFileGrant>> updates = capturedUpdates();
        assertEquals(7, updates.size(), "7 个动作项各更新一行");
        LambdaUpdateWrapper<BizFileGrant> edit = updateOf(updates, 203L);
        assertFalse(setsColumn(edit, "legacy_ref"), "挂在另一行名下的那一行不改挂");
        assertEquals(SELF, setValue(edit, "scope_level"));
    }

    /** 反过来（生产上角色 1 的样子）：迁移把共用的动作挂在编号更小的文件夹行下，原样再存文件动作也不插、不删 */
    @Test
    void resavingTheOtherRowReusesTheMigratedRowFiledUnderTheSmallerId() {
        BizFolderTypeDefault folder = old(159L, "public", "FOLDER", null, null, "create,rename", null);
        BizFolderTypeDefault file = old(161L, "public", "FILE", null, null,
                "view,upload,download,rename,replace,share,delete", null);
        siblings(folder, file);
        owned(row(181L, "ftd:159:create", "legacy", null), row(182L, "ftd:159:edit", "legacy", null),
                row(186L, "ftd:161:delete", "legacy", null), row(188L, "ftd:161:download", "legacy", null),
                row(185L, "ftd:161:share", "legacy", null), row(187L, "ftd:161:upload", "legacy", null),
                row(189L, "ftd:161:view", "legacy", null));
        nothingAtKey();

        svc.syncUpsert(file);

        verify(grantMapper, never()).insert(any(BizFileGrant.class));
        verify(grantMapper, never()).deleteById(any(Long.class));
        List<LambdaUpdateWrapper<BizFileGrant>> updates = capturedUpdates();
        assertEquals(7, updates.size(), "7 个动作项各更新一行");
        assertFalse(setsColumn(updateOf(updates, 182L), "legacy_ref"), "迁移挂好的那一行原样保留");
    }

    /** ⑦ 文件动作取消了改名 / 替换 / 上传，文件夹动作还要改名：upload 删、edit 留 */
    @Test
    void anActionDroppedByOneRowButKeptByTheOtherIsNotDeleted() {
        BizFolderTypeDefault file = old(FILE_ROW, "public", "FILE", null, null, "view,download,share", null);
        BizFolderTypeDefault folder = old(FOLDER_ROW, "public", "FOLDER", null, null, FOLDER_ALL, null);
        siblings(file, folder);
        owned(row(189L, "ftd:165:view", "legacy", null), row(188L, "ftd:165:download", "legacy", null),
                row(187L, "ftd:165:upload", "legacy", null), row(182L, "ftd:165:edit", "legacy", null),
                row(185L, "ftd:165:share", "legacy", null));
        nothingAtKey();

        svc.syncUpsert(file);

        verify(grantMapper).deleteById(187L);
        verify(grantMapper, never()).deleteById(182L);
        ArgumentCaptor<BizFileGrant> cap = ArgumentCaptor.forClass(BizFileGrant.class);
        verify(grantMapper, times(2)).insert(cap.capture());
        assertEquals(List.of("delete", "create"), cap.getAllValues().stream().map(BizFileGrant::getAction).toList(),
                "文件夹动作独有的删除、新建按键找不到才插");
        assertTrue(cap.getAllValues().stream().allMatch(g -> g.getLegacyRef().startsWith("ftd:" + FOLDER_ROW + ":")));
    }

    /** ⑧ 删掉文件动作那一行：文件夹动作还要的「改名」留着，并改挂到文件夹那一行名下；别的不留 */
    @Test
    void removingOneOldRowRepointsTheKeptRowToTheRemainingOne() {
        BizFolderTypeDefault folder = old(FOLDER_ROW, "public", "FOLDER", null, null, "create,rename", null);
        BizFolderTypeDefault removedFile = old(FILE_ROW, "public", "FILE", null, null,
                "view,rename,replace,share,delete", null);
        siblings(folder);
        owned(row(202L, "ftd:165:share", "legacy", null), row(204L, "ftd:165:upload", "legacy", null),
                row(205L, "ftd:165:download", "legacy", null), row(206L, "ftd:165:view", "legacy", null),
                row(203L, "ftd:165:edit", "legacy", null), row(186L, "ftd:165:delete", "legacy", null),
                row(181L, "ftd:" + FOLDER_ROW + ":create", "dual_write", null));
        nothingAtKey();

        svc.syncDelete(removedFile);

        for (long gone : new long[]{202L, 204L, 205L, 206L, 186L}) {
            verify(grantMapper).deleteById(gone);
        }
        verify(grantMapper, never()).insert(any(BizFileGrant.class));
        List<LambdaUpdateWrapper<BizFileGrant>> updates = capturedUpdates();
        assertEquals("ftd:" + FOLDER_ROW + ":edit", setValue(updateOf(updates, 203L), "legacy_ref"), "改挂到剩下的那一行");
        assertEquals(2, updates.size(), "只更新留下来的两行（改名、新建）");
    }

    /** ⑨ 新插的行挂在提供这个动作的旧行里编号最小的那一行下（同迁移口径）；落表顺序按词表 */
    @Test
    void aNewRowIsFiledUnderTheSmallestOldRowThatProvidesTheAction() {
        BizFolderTypeDefault folder = old(FOLDER_ROW, "public", "FOLDER", null, null, "create,rename", null);
        BizFolderTypeDefault file = old(FILE_ROW, "public", "FILE", null, null, FILE_FULL, null);
        siblings(file, folder);
        owned();
        nothingAtKey();

        svc.syncUpsert(folder);

        ArgumentCaptor<BizFileGrant> cap = ArgumentCaptor.forClass(BizFileGrant.class);
        // 并集 = view, download, upload, edit, share（文件行）+ create（文件夹行）
        verify(grantMapper, times(6)).insert(cap.capture());
        assertEquals("ftd:" + FILE_ROW + ":edit", inserted("edit", cap.getAllValues()).getLegacyRef(),
                "两行都提供改名：挂在编号小的文件行下");
        assertEquals("ftd:" + FOLDER_ROW + ":create", inserted("create", cap.getAllValues()).getLegacyRef());
        assertEquals("edit", cap.getAllValues().get(3).getAction(), "落表顺序按词表：view, download, upload, edit, …");
    }

    /** ⑩ 到期：提供这个动作的旧行里任一永久则永久，否则取最晚的 */
    @Test
    void aSharedActionIsPermanentWhileAnyRowHoldsItPermanentlyOtherwiseLatest() {
        LocalDateTime inThreeDays = LocalDateTime.of(2027, 3, 1, 10, 0, 0);
        LocalDateTime inTenDays = LocalDateTime.of(2027, 3, 8, 10, 0, 0);

        // 文件动作永久、文件夹动作 3 天后到期：共用的改名是永久的；只由文件夹行提供的「新建」跟它走
        siblings(old(FILE_ROW, "public", "FILE", null, null, "view,rename", null),
                old(FOLDER_ROW, "public", "FOLDER", null, null, "create,rename", inThreeDays));
        owned();
        nothingAtKey();
        svc.syncUpsert(old(FOLDER_ROW, "public", "FOLDER", null, null, "create,rename", inThreeDays));
        ArgumentCaptor<BizFileGrant> first = ArgumentCaptor.forClass(BizFileGrant.class);
        verify(grantMapper, times(3)).insert(first.capture());
        assertNull(inserted("edit", first.getAllValues()).getExpireAt(), "有一边永久就是永久");
        assertEquals(inThreeDays, inserted("create", first.getAllValues()).getExpireAt(), "只由文件夹行提供的动作跟它走");

        // 两边都有期限：取最晚的
        reset(grantMapper);
        siblings(old(FILE_ROW, "public", "FILE", null, null, "rename", inThreeDays),
                old(FOLDER_ROW, "public", "FOLDER", null, null, "create,rename", inTenDays));
        owned();
        nothingAtKey();
        svc.syncUpsert(old(FOLDER_ROW, "public", "FOLDER", null, null, "create,rename", inTenDays));
        ArgumentCaptor<BizFileGrant> second = ArgumentCaptor.forClass(BizFileGrant.class);
        verify(grantMapper, times(2)).insert(second.capture());
        assertEquals(inTenDays, inserted("edit", second.getAllValues()).getExpireAt(), "都有期限时取最晚的");
    }

    /** ⑪ 新引擎里手工配的行占着同一个位置：不插、不改、不删 */
    @Test
    void aManualRowOnTheSameKeyIsLeftAlone() {
        owned();
        when(grantMapper.selectOne(any(Wrapper.class))).thenReturn(row(700L, null, "manual", null));
        svc.syncUpsert(old(FILE_ROW, "public", "FILE", null, null, "rename", null));
        verify(grantMapper, never()).insert(any(BizFileGrant.class));
        verify(grantMapper, never()).update(any(), any(Wrapper.class));
        verify(grantMapper, never()).deleteById(any(Long.class));
    }

    /** 位置上有一行迁移来的，它挂的旧行早就不在了：接着用，并改挂到这一组名下 */
    @Test
    void aStrayLegacyRowOnTheKeyIsAdopted() {
        BizFolderTypeDefault folder = old(FOLDER_ROW, "public", "FOLDER", null, null, "create,rename", null);
        siblings(folder);
        owned(row(181L, "ftd:" + FOLDER_ROW + ":create", "dual_write", null));
        when(grantMapper.selectOne(any(Wrapper.class)))
                .thenReturn(row(184L, "ftd:160:edit", "legacy", null))   // 按键找
                .thenReturn(null);                                       // 查挂靠标识是否空闲
        svc.syncUpsert(folder);
        verify(grantMapper, never()).insert(any(BizFileGrant.class));
        List<LambdaUpdateWrapper<BizFileGrant>> updates = capturedUpdates();
        assertEquals("ftd:" + FOLDER_ROW + ":edit", setValue(updateOf(updates, 184L), "legacy_ref"), "改挂到这一组名下");
        assertEquals(2, updates.size());
    }

    /** 同组只认主体、空间、定向夹、数据范围，不认「文件动作 / 文件夹动作」：两行各提供各的，各挂各的 */
    @Test
    void eachActionIsFiledUnderTheOldRowThatProvidesIt() {
        BizFolderTypeDefault file = old(FILE_ROW, "public", "FILE", null, null, "rename", null);
        BizFolderTypeDefault folder = old(FOLDER_ROW, "public", "FOLDER", null, null, "create", null);
        siblings(file, folder);
        owned();
        nothingAtKey();
        svc.syncUpsert(file);
        ArgumentCaptor<BizFileGrant> cap = ArgumentCaptor.forClass(BizFileGrant.class);
        verify(grantMapper, times(2)).insert(cap.capture());
        assertEquals(Map.of("edit", "ftd:" + FILE_ROW + ":edit", "create", "ftd:" + FOLDER_ROW + ":create"),
                cap.getAllValues().stream().collect(java.util.stream.Collectors.toMap(
                        BizFileGrant::getAction, BizFileGrant::getLegacyRef)));
    }
}
