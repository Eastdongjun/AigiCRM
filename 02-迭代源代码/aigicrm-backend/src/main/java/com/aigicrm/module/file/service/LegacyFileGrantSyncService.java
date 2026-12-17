package com.aigicrm.module.file.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.file.entity.BizFileGrant;
import com.aigicrm.module.file.entity.BizFolderTypeDefault;
import com.aigicrm.module.file.mapper.BizFileGrantMapper;
import com.aigicrm.module.file.mapper.BizFolderTypeDefaultMapper;
import com.aigicrm.security.SecurityUser;
import com.aigicrm.security.SecurityUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * 【A2 §2.5 2026-11-18】旧配置入口双写 biz_file_grant。
 *
 * <p>旧表 {@code biz_folder_type_default} 仍由“文件权限”页保存；切换期（mode=legacy/dual）必须双写，
 * 否则管理员新配置只进旧表、新引擎看不到。映射与迁移 V2026.11.18.2 逐口径一致（含附录 A 修订）：</p>
 *
 * <ul>
 *   <li>FILE/FOLDER + folder_id NULL → SPACE（object_id=NULL；space_type=folder_type，blank→NULL）；</li>
 *   <li>folder_id 非空 → FOLDER（object_id=folder_id，inherit=1）；SPACE 行 inherit=0；</li>
 *   <li>perms 展开：create 保留；rename/replace 归并 edit；去重；</li>
 *   <li>scope_level NULL/blank/all → scope_mode=ANY、scope_level=NULL；其余档位码 → RELATIVE 原样保留
 *       （词表单一源 {@code ModuleScopeModels.FILE_RELATIVE_LEVELS}，PERM-SCOPE-DELTA-20261206 起是全部档位）；</li>
 *   <li>旧 scope_org_id 被旧引擎忽略 → 新行 scope_org_id=NULL；effect=ALLOW；</li>
 *   <li>legacy_ref='ftd:&lt;旧id&gt;:&lt;动作&gt;'，source='dual_write'（迁移来的行是 legacy，一并认）。</li>
 * </ul>
 *
 * <p>【FILE-TYPE-DEFAULT-DUAL-WRITE-FIX-DELTA-20261218 · BUG-20261218-001】按「一组旧配置」对齐，不按单行。
 * 同一个主体、空间类型（或定向夹）、数据范围下的「文件动作」行和「文件夹动作」行是一组：两行里的改名
 * （都归并成 edit）、删除在新表是同一个动作项、同一个唯一键位置，只能有一行。迁移存量本来就是按并集合并的
 * （挂在编号最小的旧行下），这里同口径：每个动作项至多一行，有哪几个 = 这一组动作的并集；名下没有的先按唯一键找，
 * 找到就接着用，找不到才插。此前按 {@code ftd:<本行编号>:<动作>} 认行，共用的动作挂在另一行名下时后保存的那一行
 * 去插入，撞 uk_file_grant_scope（2026-12-18 生产上 11 次「数据访问异常」）；删一行时还会把另一行还要的动作一起删掉。</p>
 *
 * <p>事务由调用方（FolderTypeDefaultService 保存/续期/删除入口 @Transactional，第一条语句先锁主体行）保证：
 * 旧表与新表同数据源同事务，双写失败回滚整个保存，不允许“旧表成功/新表失败”。</p>
 */
@Service
@RequiredArgsConstructor
public class LegacyFileGrantSyncService {

    /** perms 展开词表（与迁移 SQL JOIN 集一致；也是落表时的动作顺序） */
    private static final List<String> ACTION_VOCAB = List.of(
            "view", "download", "upload", "edit", "rename", "replace",
            "delete", "share", "manage", "create");
    private static final String SOURCE_LEGACY = "legacy";
    private static final String SOURCE_DUAL_WRITE = "dual_write";
    private static final String EFFECT_ALLOW = "ALLOW";
    private static final Set<String> LEGACY_SOURCES = Set.of(SOURCE_LEGACY, SOURCE_DUAL_WRITE);
    private static final String REF_PREFIX = "ftd:";

    private final BizFileGrantMapper grantMapper;
    /** 同组的其它旧行（「文件动作」行 / 「文件夹动作」行）从这里取 */
    private final BizFolderTypeDefaultMapper defaultMapper;

    /** 保存/续期后：按这一组旧行动作的并集把新表对齐（每个动作项至多一行）。 */
    public void syncUpsert(BizFolderTypeDefault old) {
        if (old == null || old.getId() == null) return;
        List<BizFolderTypeDefault> group = groupOf(old);
        if (group.stream().noneMatch(d -> Objects.equals(d.getId(), old.getId()))) {
            // 传进来的这一行在库里读不到时（直构的单测里旧表是替身），按传进来的这一行算
            group.add(old);
        }
        reconcile(old, group);
    }

    /** 旧行删除后：按这一组剩下的旧行重算——另一行还要的动作留着（改挂到剩下的旧行名下），都不要了才删。 */
    public void syncDelete(BizFolderTypeDefault removed) {
        if (removed == null || removed.getId() == null) return;
        reconcile(removed, groupOf(removed));
    }

    // ==================== 对齐 ====================

    /** trigger：这一次保存 / 续期 / 刚删掉的那一行（新行的空间、范围按它映射）；group：这一组现存的旧行（编号升序） */
    private void reconcile(BizFolderTypeDefault trigger, List<BizFolderTypeDefault> group) {
        Long tenant = tenantId();
        Set<Long> liveIds = liveIdsOf(group);
        Map<String, BizFileGrant> owned = ownedRowsOf(liveIds, trigger.getId());
        Map<String, List<BizFolderTypeDefault>> providers = providersOf(group);

        for (BizFileGrant row : new ArrayList<>(owned.values())) {
            if (!providers.containsKey(actionOf(row.getLegacyRef()))) {
                grantMapper.deleteById(row.getId());
                owned.remove(row.getLegacyRef());
            }
        }
        for (Map.Entry<String, List<BizFolderTypeDefault>> entry : providers.entrySet()) {
            alignAction(entry.getKey(), entry.getValue(), trigger, tenant, liveIds, owned);
        }
    }

    /** 并集里的一个动作项：留一行——名下有的接着用；名下没有的按键找；都没有才插。 */
    private void alignAction(String action, List<BizFolderTypeDefault> sources, BizFolderTypeDefault trigger,
                             Long tenant, Set<Long> liveIds, Map<String, BizFileGrant> owned) {
        LocalDateTime expireAt = expireOf(sources);
        String canonicalRef = refOf(sources.get(0).getId(), action);

        BizFileGrant keep = keepOneOwnedRow(action, owned, trigger, tenant);
        boolean fromOwned = keep != null;
        if (!fromOwned) {
            keep = selectByKey(trigger, action, tenant);
            if (keep != null && !LEGACY_SOURCES.contains(sourceOf(keep))) {
                return;     // 手工在新引擎里配的行占着这个位置：不碰
            }
        }
        if (keep == null) {
            grantMapper.insert(mapRow(sources.get(0), action,
                    freeRef(canonicalRef, refOf(trigger.getId(), action), tenant), tenant, expireAt));
            return;
        }
        if (fromOwned && !atKey(keep, trigger, tenant) && occupiedByOther(trigger, action, tenant, keep)) {
            // 这一行要挪过去的位置上有别的行（不在这一组名下的手工行）：这一行冗余，删掉
            grantMapper.deleteById(keep.getId());
            owned.remove(keep.getLegacyRef());
            return;
        }
        // 挂靠的旧行已经被删（删一行那一回留下的）→ 改挂到这一组里编号最小的那一行名下
        boolean rePoint = !isLive(keep.getLegacyRef(), liveIds)
                && !owned.containsKey(canonicalRef) && refFree(canonicalRef, tenant);
        writeRow(keep.getId(), trigger, action, expireAt, tenant, rePoint ? canonicalRef : null);
    }

    /** 这个位置上有没有不是 keep 的行 */
    private boolean occupiedByOther(BizFolderTypeDefault trigger, String action, Long tenant, BizFileGrant keep) {
        BizFileGrant occupant = selectByKey(trigger, action, tenant);
        return occupant != null && !Objects.equals(occupant.getId(), keep.getId());
    }

    /** 名下这个动作项的行只留一行：已经在当前位置上的优先，否则留后遇到的那一行；多出来的（停在旧范围上的）删掉。 */
    private BizFileGrant keepOneOwnedRow(String action, Map<String, BizFileGrant> owned,
                                         BizFolderTypeDefault trigger, Long tenant) {
        BizFileGrant keep = null;
        for (BizFileGrant row : new ArrayList<>(owned.values())) {
            if (!action.equals(actionOf(row.getLegacyRef()))) continue;
            BizFileGrant stale = null;
            if (keep == null) {
                keep = row;
            } else if (atKey(keep, trigger, tenant)) {
                stale = row;
            } else {
                stale = keep;
                keep = row;
            }
            if (stale != null) {
                grantMapper.deleteById(stale.getId());
                owned.remove(stale.getLegacyRef());
            }
        }
        return keep;
    }

    // ==================== 取数 ====================

    /** 同一组的旧行：同主体、同空间类型、同定向夹（都为空也算同）、同数据范围；编号升序 */
    private List<BizFolderTypeDefault> groupOf(BizFolderTypeDefault old) {
        List<BizFolderTypeDefault> out = new ArrayList<>();
        if (old.getSubjectType() == null || old.getSubjectId() == null) return out;
        String level = scopeLevelOf(old);
        for (BizFolderTypeDefault d : defaultMapper.selectList(new LambdaQueryWrapper<BizFolderTypeDefault>()
                .eq(old.getFolderType() != null, BizFolderTypeDefault::getFolderType, old.getFolderType())
                .isNull(old.getFolderType() == null, BizFolderTypeDefault::getFolderType)
                .eq(BizFolderTypeDefault::getSubjectType, old.getSubjectType())
                .eq(BizFolderTypeDefault::getSubjectId, old.getSubjectId())
                .isNull(old.getFolderId() == null, BizFolderTypeDefault::getFolderId)
                .eq(old.getFolderId() != null, BizFolderTypeDefault::getFolderId, old.getFolderId()))) {
            if (d.getId() != null && Objects.equals(scopeLevelOf(d), level)) out.add(d);
        }
        out.sort(Comparator.comparing(BizFolderTypeDefault::getId));
        return out;
    }

    private static Set<Long> liveIdsOf(List<BizFolderTypeDefault> group) {
        Set<Long> ids = new TreeSet<>();
        for (BizFolderTypeDefault d : group) {
            if (d.getId() != null) ids.add(d.getId());
        }
        return ids;
    }

    /** 这几行旧配置名下的新表行（各自的 ftd:<编号>: 前缀，只认迁移和双写的行）：legacy_ref → 行 */
    private Map<String, BizFileGrant> ownedRowsOf(Set<Long> liveIds, Long triggerId) {
        Map<String, BizFileGrant> owned = new LinkedHashMap<>();
        Set<Long> ownerIds = new TreeSet<>(liveIds);
        ownerIds.add(triggerId);
        for (Long ownerId : ownerIds) {
            for (BizFileGrant row : grantMapper.selectList(new LambdaQueryWrapper<BizFileGrant>()
                    .likeRight(BizFileGrant::getLegacyRef, REF_PREFIX + ownerId + ":")
                    .in(BizFileGrant::getSource, LEGACY_SOURCES))) {
                if (row.getId() != null && row.getLegacyRef() != null) owned.put(row.getLegacyRef(), row);
            }
        }
        return owned;
    }

    /** 并集：动作项 → 提供它的旧行（编号升序）；顺序按词表，落表的顺序才稳定 */
    private Map<String, List<BizFolderTypeDefault>> providersOf(List<BizFolderTypeDefault> group) {
        Map<String, List<BizFolderTypeDefault>> providers = new LinkedHashMap<>();
        Map<BizFolderTypeDefault, Set<String>> actionsOf = new LinkedHashMap<>();
        for (BizFolderTypeDefault d : group) actionsOf.put(d, expandActions(d.getPerms()));
        for (String action : ACTION_VOCAB) {
            List<BizFolderTypeDefault> sources = new ArrayList<>();
            for (BizFolderTypeDefault d : group) {
                if (actionsOf.get(d).contains(action)) sources.add(d);
            }
            if (!sources.isEmpty()) providers.put(action, sources);
        }
        return providers;
    }

    /** 这个位置（唯一键）上现有的行，不分来源；没有就返回 null */
    private BizFileGrant selectByKey(BizFolderTypeDefault model, String action, Long tenant) {
        String spaceType = spaceTypeOf(model);
        String scopeLevel = scopeLevelOf(model);
        return grantMapper.selectOne(new LambdaQueryWrapper<BizFileGrant>()
                .eq(BizFileGrant::getTenantId, tenant)
                .eq(BizFileGrant::getSubjectType, model.getSubjectType())
                .eq(BizFileGrant::getSubjectId, model.getSubjectId())
                .eq(BizFileGrant::getObjectType, objectTypeOf(model))
                .isNull(model.getFolderId() == null, BizFileGrant::getObjectId)
                .eq(model.getFolderId() != null, BizFileGrant::getObjectId, model.getFolderId())
                .isNull(spaceType == null, BizFileGrant::getSpaceType)
                .eq(spaceType != null, BizFileGrant::getSpaceType, spaceType)
                .eq(BizFileGrant::getAction, action)
                .eq(BizFileGrant::getScopeMode, scopeModeOf(model))
                .isNull(scopeLevel == null, BizFileGrant::getScopeLevel)
                .eq(scopeLevel != null, BizFileGrant::getScopeLevel, scopeLevel)
                .isNull(BizFileGrant::getScopeOrgId));
    }

    private boolean refFree(String ref, Long tenant) {
        return grantMapper.selectOne(new LambdaQueryWrapper<BizFileGrant>()
                .eq(BizFileGrant::getTenantId, tenant)
                .eq(BizFileGrant::getLegacyRef, ref)) == null;
    }

    /** 挂靠标识优先用编号最小的旧行；被这一组名下的行占着时退回用当前这一行的编号 */
    private String freeRef(String preferred, String fallback, Long tenant) {
        if (refFree(preferred, tenant)) return preferred;
        if (refFree(fallback, tenant)) return fallback;
        throw new BusinessException("文件授权同步失败：挂靠标识被占用（" + preferred + "）");
    }

    // ==================== 写 ====================

    /** 按行更新（显式逐列 set，null 也写入）；newRef 非空时改挂 */
    private void writeRow(Long id, BizFolderTypeDefault model, String action, LocalDateTime expireAt,
                          Long tenant, String newRef) {
        LambdaUpdateWrapper<BizFileGrant> update = new LambdaUpdateWrapper<BizFileGrant>()
                .eq(BizFileGrant::getId, id)
                .set(BizFileGrant::getTenantId, tenant)
                .set(BizFileGrant::getSubjectType, model.getSubjectType())
                .set(BizFileGrant::getSubjectId, model.getSubjectId())
                .set(BizFileGrant::getObjectType, objectTypeOf(model))
                .set(BizFileGrant::getObjectId, model.getFolderId())
                .set(BizFileGrant::getSpaceType, spaceTypeOf(model))
                .set(BizFileGrant::getAction, action)
                .set(BizFileGrant::getEffect, EFFECT_ALLOW)
                .set(BizFileGrant::getInherit, model.getFolderId() != null ? 1 : 0)
                .set(BizFileGrant::getScopeOrgId, null)
                .set(BizFileGrant::getScopeLevel, scopeLevelOf(model))
                .set(BizFileGrant::getScopeMode, scopeModeOf(model))
                .set(BizFileGrant::getExpireAt, expireAt);
        if (newRef != null) update.set(BizFileGrant::getLegacyRef, newRef);
        grantMapper.update(null, update);
    }

    /** 插一行：主体、空间、范围按 sources.get(0)（这一组里编号最小的那一行）映射 */
    private BizFileGrant mapRow(BizFolderTypeDefault anchor, String action, String ref, Long tenant,
                                LocalDateTime expireAt) {
        BizFileGrant g = new BizFileGrant();
        g.setTenantId(tenant);
        g.setSubjectType(anchor.getSubjectType());
        g.setSubjectId(anchor.getSubjectId());
        g.setObjectType(objectTypeOf(anchor));
        g.setObjectId(anchor.getFolderId());
        g.setSpaceType(spaceTypeOf(anchor));
        g.setAction(action);
        g.setEffect(EFFECT_ALLOW);
        g.setInherit(anchor.getFolderId() != null ? 1 : 0);
        g.setScopeOrgId(null);                      // 旧引擎忽略旧 scope_org_id，迁移不得当绝对组织
        g.setScopeLevel(scopeLevelOf(anchor));
        g.setScopeMode(scopeModeOf(anchor));
        g.setExpireAt(expireAt);
        g.setCreatedBy(anchor.getCreatedBy());
        g.setCreatedAt(anchor.getCreatedAt());
        g.setLegacyRef(ref);
        g.setSource(SOURCE_DUAL_WRITE);
        return g;
    }

    // ==================== 映射（与 V2026.11.18.2 迁移草案逐口径一致） ====================

    private static String objectTypeOf(BizFolderTypeDefault old) {
        return old.getFolderId() == null ? FileGrantService.OBJ_SPACE : FileGrantService.OBJ_FOLDER;
    }

    /** B-3 同款 blank 归一：空串/纯空白 → NULL（=任意空间）。 */
    private static String spaceTypeOf(BizFolderTypeDefault old) {
        if (old.getFolderId() != null) return null;
        String t = old.getFolderType();
        return t == null || t.trim().isEmpty() ? null : t.trim();
    }

    /** NULL/blank/all → NULL；其余原样（全部档位，不在旧引擎里再判一次词表——保存入口已校验）。 */
    private static String scopeLevelOf(BizFolderTypeDefault old) {
        String lv = old.getScopeLevel();
        return lv == null || lv.isBlank() || "all".equals(lv) ? null : lv;
    }

    private static String scopeModeOf(BizFolderTypeDefault old) {
        return scopeLevelOf(old) == null ? FileGrantService.SCOPE_ANY : FileGrantService.SCOPE_RELATIVE;
    }

    /** 共用动作项的到期：提供它的旧行里任一永久则永久，否则取最晚的（同迁移口径） */
    private static LocalDateTime expireOf(List<BizFolderTypeDefault> sources) {
        LocalDateTime latest = null;
        for (BizFolderTypeDefault d : sources) {
            if (d.getExpiresAt() == null) return null;
            if (latest == null || d.getExpiresAt().isAfter(latest)) latest = d.getExpiresAt();
        }
        return latest;
    }

    /** perms CSV 展开：词表过滤 + rename/replace→edit 归并 + 保序去重（create 保留）。 */
    Set<String> expandActions(String perms) {
        Set<String> out = new LinkedHashSet<>();
        if (perms == null || perms.isBlank()) return out;
        String csv = perms.replace(" ", "");
        for (String a : ACTION_VOCAB) {
            if (!indexInCsv(csv, a)) continue;
            // rename/replace 归并 edit；LinkedHashSet 保序去重（edit 仅占一席）
            out.add("rename".equals(a) || "replace".equals(a) ? "edit" : a);
        }
        return out;
    }

    /** CSV 词级匹配（与 SQL FIND_IN_SET 等价）：按逗号切分精确比较。 */
    private boolean indexInCsv(String csv, String action) {
        for (String token : csv.split(",")) {
            if (action.equals(token)) return true;
        }
        return false;
    }

    // ==================== 挂靠标识 ====================

    private static String refOf(Long oldId, String action) {
        return REF_PREFIX + oldId + ":" + action;
    }

    /** ftd:<编号>:<动作> 里的动作 */
    private static String actionOf(String ref) {
        return ref.substring(ref.lastIndexOf(':') + 1);
    }

    /** 挂靠的旧行还在这一组里 */
    private static boolean isLive(String ref, Set<Long> liveIds) {
        if (ref == null || !ref.startsWith(REF_PREFIX)) return false;
        int cut = ref.lastIndexOf(':');
        if (cut <= REF_PREFIX.length()) return false;
        try {
            return liveIds.contains(Long.valueOf(ref.substring(REF_PREFIX.length(), cut)));
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static String sourceOf(BizFileGrant row) {
        return row.getSource() == null ? "" : row.getSource();
    }

    /** 这一行是否已经在这个位置上（主体、对象、空间、范围都相同） */
    private boolean atKey(BizFileGrant row, BizFolderTypeDefault model, Long tenant) {
        return Objects.equals(row.getTenantId(), tenant)
                && Objects.equals(row.getSubjectType(), model.getSubjectType())
                && Objects.equals(row.getSubjectId(), model.getSubjectId())
                && objectTypeOf(model).equals(row.getObjectType())
                && Objects.equals(row.getObjectId(), model.getFolderId())
                && Objects.equals(row.getSpaceType(), spaceTypeOf(model))
                && scopeModeOf(model).equals(row.getScopeMode())
                && Objects.equals(row.getScopeLevel(), scopeLevelOf(model))
                && row.getScopeOrgId() == null;
    }

    /** 与 FileGrantService 同口径：当前集团，缺席默认 1（旧表 tenant DB 默认 1）。 */
    private Long tenantId() {
        SecurityUser u = SecurityUtils.getCurrentUser();
        Long id = u == null ? null : u.getCurrentGroupId();
        return id == null ? 1L : id;
    }
}
