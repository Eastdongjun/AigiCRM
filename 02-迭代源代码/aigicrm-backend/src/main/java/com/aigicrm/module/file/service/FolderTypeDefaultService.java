package com.aigicrm.module.file.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.aigicrm.common.BusinessException;
import com.aigicrm.module.file.entity.BizFileFolder;
import com.aigicrm.module.file.entity.BizFolderTypeDefault;
import com.aigicrm.module.file.mapper.BizFileFolderMapper;
import com.aigicrm.module.file.mapper.BizFolderTypeDefaultMapper;
import com.aigicrm.module.system.entity.SysRole;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysRoleMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 【2026-11-10 文件权限终版】例外授权(唯一加授通道, 授权必须过期):
 * 谁(人|角色) × 空间(公共/四项激励) × 对象组(FOLDER: create/rename/delete | FILE: view/upload/download/rename/replace/share/delete)
 * × 逐夹定向(可选) × 组织范围(可选) × 期限(expires_at 必填, 到期自动收回)。
 * 组织矩阵是底座(零配置), 本表只做跨范围特批; 逐夹 ACL 已退役(V2026.11.10.1 转换为 folder_id 定向行)。
 *
 * <p>【DEC-020 2026-12-06】私人空间仅上传者本人可访问, 不再接受针对私人空间(类型默认/整空间/私人夹)的授权:
 * 保存与续期直接报错, 不留「配了不生效」的行; 发布前已有的私人空间行在运行期不生效
 * (FolderPermissionService 先判私人), 列表里标 {@code ineffective=true} 只留删除入口。</p>
 */
@Service
@RequiredArgsConstructor
public class FolderTypeDefaultService {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(FolderTypeDefaultService.class);


    public static final String SUBJECT_ROLE = "ROLE";
    public static final String SUBJECT_USER = "USER";
    private static final Set<String> FOLDER_ACTIONS = Set.of(
            FolderPermissionService.P_CREATE, FolderPermissionService.P_RENAME, FolderPermissionService.P_DELETE);
    private static final Set<String> FILE_ACTIONS = Set.of(
            FolderPermissionService.P_VIEW, FolderPermissionService.P_UPLOAD,
            FolderPermissionService.P_RENAME, FolderPermissionService.P_REPLACE,
            FolderPermissionService.P_DELETE, FolderPermissionService.P_SHARE,
            FolderPermissionService.P_DOWNLOAD);
    private static final String TYPE_INCENTIVE = "incentive";
    private static final String TYPE_PRIVATE = "private";
    /** 【DEC-020】私人空间不可配置授权时统一用这句话报错(保存/续期) */
    private static final String MSG_PRIVATE_NOT_GRANTABLE = "私人空间仅上传者本人可访问，不支持配置授权";
    private static final Set<String> TYPES = Set.of("public", TYPE_PRIVATE, TYPE_INCENTIVE);
    /** 可选的数据范围 = "不限" + 文件域相对范围档位(词表单一源在 ModuleScopeModels, 与例外授权同词表) */
    private static final Set<String> SCOPES;
    static {
        Set<String> scopes = new java.util.HashSet<>(com.aigicrm.common.scope.ModuleScopeModels.FILE_RELATIVE_LEVELS);
        scopes.add(com.aigicrm.common.scope.ModuleScopeModels.FILE_SCOPE_LEVEL_ALL);
        SCOPES = java.util.Collections.unmodifiableSet(scopes);
    }

    private final BizFolderTypeDefaultMapper grantMapper;
    private final BizFileFolderMapper folderMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserMapper userMapper;
    private final com.aigicrm.security.SecurityAuditService securityAudit;
    /** 【A2 §2.5】旧配置入口双写 biz_file_grant（同事务：失败整回滚，不允许旧表成功/新表失败）。 */
    private final LegacyFileGrantSyncService legacySync;
    /** 【P4.2 2026-11-27】授权写点推进权限版本；单测直构时缺省跳过（可选依赖走 setter 注入，Sonar S6813）。 */
    private com.aigicrm.common.auth.PermEpochService permEpochService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setPermEpochService(com.aigicrm.common.auth.PermEpochService permEpochService) {
        this.permEpochService = permEpochService;
    }

    /** 授权列表(含主体名/定向夹名/过期状态) */
    public List<Map<String, Object>> listGrants() {
        List<Map<String, Object>> rows = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        for (BizFolderTypeDefault g : grantMapper.selectList(
                new LambdaQueryWrapper<BizFolderTypeDefault>()
                        .orderByAsc(BizFolderTypeDefault::getFolderType)
                        .orderByAsc(BizFolderTypeDefault::getObjectType)
                        .orderByAsc(BizFolderTypeDefault::getSubjectType)
                        .orderByAsc(BizFolderTypeDefault::getSubjectId))) {
            Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("id", g.getId());
            row.put("folderType", g.getFolderType());
            row.put("objectType", g.getObjectType());
            row.put("folderId", g.getFolderId());
            BizFileFolder target = null;
            if (g.getFolderId() != null) {
                target = folderMapper.selectById(g.getFolderId());
                row.put("folderName", target != null ? target.getFolderName() : "未知文件夹");
            }
            // 【DEC-020】私人空间的行运行期不生效: 列表如实标出, 界面只留删除入口
            row.put("ineffective", targetsPrivateSpace(g, target));
            row.put("scopeOrgId", g.getScopeOrgId());
            row.put("scopeLevel", g.getScopeLevel());
            row.put("subjectType", g.getSubjectType());
            row.put("subjectId", g.getSubjectId());
            row.put("subjectName", subjectNameOf(g));
            row.put("perms", List.of(g.getPerms().split(",")));
            row.put("expiresAt", g.getExpiresAt());
            row.put("expired", g.getExpiresAt() != null && g.getExpiresAt().isBefore(now));
            rows.add(row);
        }
        return rows;
    }

    /** 【FILE-TYPE-DEFAULT-DUAL-WRITE-FIX-DELTA-20261218】同一主体的保存 / 续期 / 删除排队执行：先锁角色行（人员行）。
     *  只在事务里、并且是事务的第一条语句时才有用——等锁的请求拿到锁以后读到的才是前一个请求提交后的数据
     *  （页面每勾一下就并行发「文件动作」「文件夹动作」两个请求，两行动作的并集才算得对）。 */
    private void lockSubject(String subjectType, Long subjectId) {
        if (subjectId == null) return;
        if (SUBJECT_ROLE.equals(subjectType)) roleMapper.selectByIdForUpdate(subjectId);
        else if (SUBJECT_USER.equals(subjectType)) userMapper.selectByIdForUpdate(subjectId);
    }

    /** 保存授权: 词表按对象组校验; 'edit' 伞归一 rename+replace; 过期时间必填且须晚于当前
     *  【A2 §2.5】事务内双写 biz_file_grant（legacy/dual 模式均执行，为切换积累数据）。
     *  【FILE-TYPE-DEFAULT-DUAL-WRITE-FIX-DELTA-20261218】读已提交 + 第一条语句先锁主体行（见 {@link #lockSubject}）。 */
    /** 授权保存参数：收口 9 参签名，避免 S107。 */
    public record GrantCommand(String folderType, String objectType, Long folderId, Long scopeOrgId,
                               String scopeLevel, String subjectType, Long subjectId,
                               List<String> perms, LocalDateTime expiresAt) {}

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void saveGrant(GrantCommand cmd) {
        String folderType = cmd.folderType();
        String objectType = cmd.objectType();
        Long folderId = cmd.folderId();
        Long scopeOrgId = cmd.scopeOrgId();
        String scopeLevel = cmd.scopeLevel();
        String subjectType = cmd.subjectType();
        Long subjectId = cmd.subjectId();
        List<String> perms = cmd.perms();
        LocalDateTime expiresAt = cmd.expiresAt();
        lockSubject(subjectType, subjectId);
        validateGrantShape(folderType, objectType, folderId, scopeLevel, subjectId, expiresAt);
        validatePerms(objectType, perms);
        validateSubject(subjectType, subjectId);
        String joined = String.join(",", normalizePerms(perms));
        BizFolderTypeDefault existing = grantMapper.selectOne(new LambdaQueryWrapper<BizFolderTypeDefault>()
                .eq(BizFolderTypeDefault::getFolderType, folderType)
                .eq(BizFolderTypeDefault::getObjectType, objectType)
                .eq(folderId != null, BizFolderTypeDefault::getFolderId, folderId)
                .isNull(folderId == null, BizFolderTypeDefault::getFolderId)
                .eq(BizFolderTypeDefault::getSubjectType, subjectType)
                .eq(BizFolderTypeDefault::getSubjectId, subjectId));
        if (existing != null) {
            // 【2026-11-10 C区验收修复】updateById 默认 NOT_NULL 策略跳过 null 字段 →
            // 范围切回 all(null)与到期改永久(null)均不落库(实证: office→all 勾选后 scope_level 仍 office)。
            // 改显式 UpdateWrapper 逐列 set, null 也写入。
            grantMapper.update(null,
                    new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<BizFolderTypeDefault>()
                            .eq(BizFolderTypeDefault::getId, existing.getId())
                            .set(BizFolderTypeDefault::getPerms, joined)
                            .set(BizFolderTypeDefault::getExpiresAt, expiresAt)
                            .set(BizFolderTypeDefault::getScopeOrgId, scopeOrgId)
                            .set(BizFolderTypeDefault::getScopeLevel, scopeLevel));
            existing.setPerms(joined);
            existing.setExpiresAt(expiresAt);
            existing.setScopeOrgId(scopeOrgId);
            existing.setScopeLevel(scopeLevel);
            legacySync.syncUpsert(existing);
        } else {
            BizFolderTypeDefault g = new BizFolderTypeDefault();
            g.setFolderType(folderType);
            g.setObjectType(objectType);
            g.setFolderId(folderId);
            g.setScopeOrgId(scopeOrgId);
            g.setScopeLevel(scopeLevel);
            g.setSubjectType(subjectType);
            g.setSubjectId(subjectId);
            g.setPerms(joined);
            g.setExpiresAt(expiresAt);
            g.setCreatedBy(SecurityUtils.getCurrentUserId());
            g.setCreatedAt(LocalDateTime.now());
            grantMapper.insert(g);
            legacySync.syncUpsert(g);
        }
        try { securityAudit.permissionChange("file_grant_save",
                "fileGrant:" + folderType + "/" + objectType + (folderId != null ? "#" + folderId : "")
                        + " subject:" + subjectType + ":" + subjectId + " perms:" + joined
                        + " scope:" + scopeLevel + " expires:" + expiresAt); }
        catch (Exception e) { log.warn("权限审计留痕失败(不阻断业务) file_grant_save folderType={} subject={}:{}", folderType, subjectType, subjectId, e); }
        markPermissionChanged();
    }

    /** 【P4.2】授权写点提交后推进 epoch；双端已打开页面下一次比对即感知。 */
    private void markPermissionChanged() {
        if (permEpochService != null) {
            com.aigicrm.common.tx.AfterCommit.run(permEpochService::markChanged);
        }
    }

    private void validateGrantShape(String folderType, String objectType, Long folderId,
                                    String scopeLevel, Long subjectId, LocalDateTime expiresAt) {
        // 【DEC-020】私人空间不可授权: 判在词表校验之前, 报的是裁决口径而不是「不支持的类型」
        if (TYPE_PRIVATE.equals(folderType)) throw new BusinessException(MSG_PRIVATE_NOT_GRANTABLE);
        if (!TYPES.contains(folderType)) throw new BusinessException("不支持的文件夹类型");
        if (!FolderPermissionService.OBJ_FOLDER.equals(objectType) && !FolderPermissionService.OBJ_FILE.equals(objectType)) {
            throw new BusinessException("动作对象必须是 FOLDER 或 FILE");
        }
        // 四项激励=纯文件域(无文件夹层)
        if (TYPE_INCENTIVE.equals(folderType) && FolderPermissionService.OBJ_FOLDER.equals(objectType)) {
            throw new BusinessException("四项激励类型只有文件动作");
        }
        if (scopeLevel != null && !SCOPES.contains(scopeLevel)) throw new BusinessException("非法数据范围: " + scopeLevel);
        validateFolderTarget(folderId);
        if (subjectId == null) throw new BusinessException("授权主体不能为空");
        // 【2026-11-10 用户令】到期可选: NULL=永久(勾选即生效); 填了才校验须晚于当前
        if (expiresAt != null && !expiresAt.isAfter(LocalDateTime.now())) throw new BusinessException("到期时间必须晚于当前时间");
    }

    /** 定向文件夹(可空=不定向): 必须存在, 且不能是私人夹(DEC-020: 私人空间不可授权) */
    private void validateFolderTarget(Long folderId) {
        if (folderId == null) return;
        BizFileFolder target = folderMapper.selectById(folderId);
        if (target == null) throw new BusinessException("定向文件夹不存在");
        if (FolderPermissionService.isPrivateFolder(target)) throw new BusinessException(MSG_PRIVATE_NOT_GRANTABLE);
    }

    /** 【DEC-020】该行是否针对私人空间(私人类型, 或定向到私人夹)——这类行运行期不生效。target=已查到的定向夹, 可空 */
    private static boolean targetsPrivateSpace(BizFolderTypeDefault g, BizFileFolder target) {
        return TYPE_PRIVATE.equals(g.getFolderType())
                || (g.getFolderId() != null && FolderPermissionService.isPrivateFolder(target));
    }

    private void validatePerms(String objectType, List<String> perms) {
        if (perms == null || perms.isEmpty()) throw new BusinessException("权限不能为空");
        Set<String> allowed = new java.util.HashSet<>(FolderPermissionService.OBJ_FOLDER.equals(objectType) ? FOLDER_ACTIONS : FILE_ACTIONS);
        allowed.add(FolderPermissionService.P_EDIT); // 旧调用方 'edit' 伞: 校验放行, 落库归一 rename+replace
        for (String p : perms) if (!allowed.contains(p)) throw new BusinessException("非法权限项: " + p);
    }

    private void validateSubject(String subjectType, Long subjectId) {
        if (!SUBJECT_ROLE.equals(subjectType) && !SUBJECT_USER.equals(subjectType)) {
            throw new BusinessException("授权主体类型必须是 ROLE 或 USER");
        }
        if (subjectType.equals(SUBJECT_ROLE)) {
            SysRole role = roleMapper.selectById(subjectId);
            if (role == null || role.getStatus() == null || role.getStatus() != 1) throw new BusinessException("角色不存在或已停用");
        } else {
            if (userMapper.selectById(subjectId) == null) throw new BusinessException("用户不存在");
        }
    }

    private Set<String> normalizePerms(List<String> perms) {
        Set<String> normalized = new LinkedHashSet<>();
        for (String p : perms) {
            if (FolderPermissionService.P_EDIT.equals(p)) {
                normalized.add(FolderPermissionService.P_RENAME);
                normalized.add(FolderPermissionService.P_REPLACE);
            } else normalized.add(p);
        }
        return normalized;
    }

    /** 按 id 删除授权(立即收回)——【A2 §2.5】事务内同步清空新表 ftd:<id>: 双写行
     *  （【FILE-TYPE-DEFAULT-DUAL-WRITE-FIX-DELTA-20261218】另一行还要的动作留着，见 LegacyFileGrantSyncService.syncDelete）。
     *  先看一眼主体是谁、锁上主体行，再用锁定读重读这一行。 */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void removeGrant(Long id) {
        BizFolderTypeDefault glance = grantMapper.selectById(id);
        if (glance == null) return;
        lockSubject(glance.getSubjectType(), glance.getSubjectId());
        BizFolderTypeDefault g = grantMapper.selectByIdForUpdate(id);
        if (g == null) return;    // 等锁的时候被别的请求删掉了
        grantMapper.deleteById(id);
        legacySync.syncDelete(g);
        try { securityAudit.permissionChange("file_grant_remove",
                "fileGrant:" + g.getFolderType() + "/" + g.getObjectType() + "#" + id
                        + " subject:" + g.getSubjectType() + ":" + g.getSubjectId()); }
        catch (Exception e) { log.warn("权限审计留痕失败(不阻断业务) file_grant_remove grantId={}", id, e); }
        markPermissionChanged();
    }

    /** 续期(顺延至指定时刻; 审计留痕)——【A2 §2.5】事务内 upsert 刷新新表 expire_at。
     *  先看一眼主体是谁、锁上主体行，再用锁定读重读这一行（同 removeGrant）。 */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void renewGrant(Long id, LocalDateTime expiresAt) {
        if (expiresAt == null || !expiresAt.isAfter(LocalDateTime.now())) throw new BusinessException("续期时间必须晚于当前时间");
        BizFolderTypeDefault glance = grantMapper.selectById(id);
        if (glance == null) throw new BusinessException("授权不存在");
        lockSubject(glance.getSubjectType(), glance.getSubjectId());
        BizFolderTypeDefault g = grantMapper.selectByIdForUpdate(id);
        if (g == null) throw new BusinessException("授权不存在");
        // 【DEC-020】私人空间的旧行已不生效, 不给续期(只能删除)
        if (targetsPrivateSpace(g, g.getFolderId() == null ? null : folderMapper.selectById(g.getFolderId()))) {
            throw new BusinessException(MSG_PRIVATE_NOT_GRANTABLE);
        }
        g.setExpiresAt(expiresAt);
        grantMapper.updateById(g);
        legacySync.syncUpsert(g);
        try { securityAudit.permissionChange("file_grant_renew", "fileGrant#" + id + " expires:" + expiresAt); }
        catch (Exception e) { log.warn("权限审计留痕失败(不阻断业务) file_grant_renew grantId={}", id, e); }
        markPermissionChanged();
    }

    private String subjectNameOf(BizFolderTypeDefault g) {
        if (SUBJECT_USER.equals(g.getSubjectType())) {
            SysUser u = userMapper.selectById(g.getSubjectId());
            return u != null ? u.getRealName() + "（" + u.getUsername() + "）" : "未知用户";
        }
        SysRole role = roleMapper.selectById(g.getSubjectId());
        return role != null ? role.getRoleName() : "未知角色";
    }
}
