package com.aigicrm.module.file.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.aigicrm.common.BusinessException;
import com.aigicrm.module.file.entity.BizFileFolder;
import com.aigicrm.module.file.entity.BizFolderAcl;
import com.aigicrm.module.file.mapper.BizFileFolderMapper;
import com.aigicrm.module.file.mapper.BizFolderAclMapper;
import com.aigicrm.module.system.entity.SysRole;
import com.aigicrm.module.system.mapper.SysRoleMapper;
import com.aigicrm.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;


@Service
@RequiredArgsConstructor
public class FolderAclService {
    // P0-5 batch A: duplicated string literals (Sonar java:S1192)
    private static final String LIT_PERMS = "perms";
    private static final String LIT_FOLDERACL = "folderAcl:";

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(FolderAclService.class);

    private static final Set<String> ALLOWED = Set.of(
        FolderPermissionService.P_VIEW, FolderPermissionService.P_UPLOAD,
        FolderPermissionService.P_EDIT, FolderPermissionService.P_DELETE,
        FolderPermissionService.P_SHARE, FolderPermissionService.P_DOWNLOAD);

    private final BizFolderAclMapper aclMapper;
    private final BizFileFolderMapper folderMapper;
    private final SysRoleMapper roleMapper;
    private final FolderPermissionService permissionService;
    // 【体检P4 2026-11-09】ACL 写口=权限等价写操作, 补操作人审计
    private final com.aigicrm.security.SecurityAuditService securityAudit;
    /** 【P4.2 2026-11-27】下载开关变更推进权限版本；单测直构时缺省跳过（可选依赖走 setter 注入，Sonar S6813）。 */
    private com.aigicrm.common.auth.PermEpochService permEpochService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setPermEpochService(com.aigicrm.common.auth.PermEpochService permEpochService) {
        this.permEpochService = permEpochService;
    }

    public List<Map<String, Object>> listAcl(Long folderId) {
        requireEdit(folderId);
        return aclMapper.selectList(new LambdaQueryWrapper<BizFolderAcl>()
                .eq(BizFolderAcl::getFolderId, folderId)).stream().map(acl -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("roleId", acl.getRoleId());
            SysRole role = roleMapper.selectById(acl.getRoleId());
            row.put("roleName", role != null ? role.getRoleName() : "未知角色");
            row.put(LIT_PERMS, Arrays.asList(acl.getPerms().split(",")));
            return row;
        }).toList();
    }

    /**
     * 【体检 P1 2026-10-12】ACL 授权面轻量角色字典: /system/roles 要求 system:role:view
     * (仅 admin/0), 而 file:acl:manage 持有者(05/06、非 admin 夹主/上级链)打开弹窗时角色
     * 下拉 403 恒空、保存恒禁用——新增授权路径断裂。本端点按 ACL 自身权限放行, 只暴露
     * 启用角色的 id+名称(最小暴露面, 供授权下拉选择)。
     */
    public List<Map<String, Object>> listAclRoles() {
        return roleMapper.selectList(new LambdaQueryWrapper<SysRole>()
                        .eq(SysRole::getStatus, 1)
                        .orderByAsc(SysRole::getId)).stream().map(r -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", r.getId());
                    row.put("roleName", r.getRoleName());
                    return row;
                }).toList();
    }

    /**
     * 【Task 5 审查遗留】controller 原始 body 解析入口：body/roleId/perms 缺省或类型非法
     * （roleId 非数字 / perms 非数组）一律抛 BusinessException("参数错误")，
     * 避免 NumberFormatException/ClassCastException/NPE 冒泡成 500；解析成功后走 saveAcl 原有校验。
     */
    public void saveAclFromBody(Long folderId, Map<String, Object> body) {
        if (body == null) throw new BusinessException("参数错误");
        Object rawRoleId = body.get("roleId");
        if (rawRoleId == null) throw new BusinessException("参数错误");
        Long roleId;
        try {
            roleId = Long.valueOf(rawRoleId.toString().trim());
        } catch (NumberFormatException e) {
            throw new BusinessException("参数错误");
        }
        Object rawPerms = body.get(LIT_PERMS);
        if (!(rawPerms instanceof List)) {
            throw new BusinessException("参数错误");
        }
        List<String> perms = ((List<?>) rawPerms).stream().map(String::valueOf).toList();
        saveAcl(folderId, roleId, perms);
    }

    public void saveAcl(Long folderId, Long roleId, List<String> perms) {
        requireEdit(folderId);
        if (roleId == null) throw new BusinessException("角色不能为空");
        if (perms == null || perms.isEmpty()) throw new BusinessException("权限不能为空");
        for (String p : perms) if (!ALLOWED.contains(p)) throw new BusinessException("非法权限项: " + p);
        // upsert
        BizFolderAcl existing = aclMapper.selectOne(new LambdaQueryWrapper<BizFolderAcl>()
                .eq(BizFolderAcl::getFolderId, folderId).eq(BizFolderAcl::getRoleId, roleId));
        String joined = String.join(",", perms);
        if (existing != null) { existing.setPerms(joined); aclMapper.updateById(existing); }
        else {
            BizFolderAcl acl = new BizFolderAcl();
            acl.setFolderId(folderId); acl.setRoleId(roleId); acl.setPerms(joined);
            acl.setCreatedBy(SecurityUtils.getCurrentUserId()); acl.setCreatedAt(LocalDateTime.now());
            aclMapper.insert(acl);
        }
        // 【体检P4】ACL 授权留痕(失败不阻断)
        try { securityAudit.permissionChange("folder_acl_save", LIT_FOLDERACL + folderId + " role:" + roleId + " perms:" + joined); }
        catch (Exception e) { log.warn("权限审计留痕失败(不阻断业务) folder_acl_save folderId={} roleId={}", folderId, roleId, e); }
    }

    public void removeAcl(Long folderId, Long roleId) {
        requireEdit(folderId);
        aclMapper.delete(new LambdaQueryWrapper<BizFolderAcl>()
                .eq(BizFolderAcl::getFolderId, folderId).eq(BizFolderAcl::getRoleId, roleId));
        // 【体检P4】ACL 撤销留痕(失败不阻断)
        try { securityAudit.permissionChange("folder_acl_remove", LIT_FOLDERACL + folderId + " role:" + roleId); }
        catch (Exception e) { log.warn("权限审计留痕失败(不阻断业务) folder_acl_remove folderId={} roleId={}", folderId, roleId, e); }
    }

    public void setDownloadable(Long folderId, Integer downloadable) {
        requireEdit(folderId);
        if (downloadable == null || (downloadable != 0 && downloadable != 1)) throw new BusinessException("非法开关值");
        BizFileFolder folder = folderMapper.selectById(folderId);
        if (folder == null) throw new BusinessException("文件夹不存在");
        folder.setDownloadable(downloadable);
        folderMapper.updateById(folder);
        // 【体检P4】下载开关留痕(失败不阻断)
        try { securityAudit.permissionChange("folder_download_switch", LIT_FOLDERACL + folderId + " downloadable:" + downloadable); }
        catch (Exception e) { log.warn("权限审计留痕失败(不阻断业务) folder_download_switch folderId={}", folderId, e); }
        markPermissionChanged();
    }

    /** 【P4.2】下载开关变更推进权限版本；无事务时立即执行。 */
    private void markPermissionChanged() {
        if (permEpochService != null) {
            com.aigicrm.common.tx.AfterCommit.run(permEpochService::markChanged);
        }
    }

    /**
     * 文件夹行级权限查询（页面按钮态）。
     * 【D4a 修复 2026-11-16】此前对任意 folderId 都返回 200（perms 为空 + downloadable），
     * 私有夹的存在性/可下载标记对无权限用户可见。现补可见性校验：不存在 404、不可见 403。
     */
    public Map<String, Object> permissions(Long folderId, Long userId) {
        BizFileFolder folder = folderMapper.selectById(folderId);
        if (folder == null) throw new BusinessException(404, "文件夹不存在");
        if (!permissionService.check(folderId, FolderPermissionService.P_VIEW, userId)) {
            throw new BusinessException(403, "没有访问权限，请联系管理员授权");
        }
        Map<String, Object> row = new LinkedHashMap<>();
        row.put(LIT_PERMS, permissionService.permsFor(folderId, userId));
        row.put("downloadable", folder.getDownloadable() != null ? folder.getDownloadable() : 1);
        return row;
    }

    private void requireEdit(Long folderId) {
        if (folderId == null) throw new BusinessException("文件夹不能为空");
        if (!permissionService.check(folderId, FolderPermissionService.P_EDIT, SecurityUtils.getCurrentUserId())) {
            throw new BusinessException(403, "没有访问权限，请联系管理员授权");
        }
    }
}
