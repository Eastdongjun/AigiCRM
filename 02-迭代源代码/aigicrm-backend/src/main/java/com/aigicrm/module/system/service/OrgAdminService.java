package com.aigicrm.module.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.aigicrm.common.enums.RoleCode;
import com.aigicrm.module.system.entity.SysOrgAdmin;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysOrgAdminMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;


/**
 * 组织管理员服务（sys_org_admin）。
 * 自旧 SysOrgService 迁移：只保留组织管理员相关方法，组织树 CRUD 已并入 SysDeptService。
 * 守卫逻辑、去重、返回结构与原实现完全一致。
 *
 * <p>【PERM-CODE-TIER-DELTA-20261215】组织管理员这个身份只管部门这一块（任命 / 移除组织管理员，
 * 部门增删改见 SysDeptService），不再决定谁能管用户。用户新增 / 编辑 / 删除 / 重置密码改按
 * 「用户管理」档位 (system, user_manage) 判——管理员在权限中心勾码、选档位，勾给谁谁生效；
 * 判法在 {@link com.aigicrm.common.scope.UserManageScope}，本类的 canManageUser / canCreateUserIn
 * 只负责加上「管理员放行」「不得操作系统管理员账号」两道闸。</p>
 */
@Service
@RequiredArgsConstructor
public class OrgAdminService {
    // P0-5 batch A: duplicated string literals (Sonar java:S1192)
    private static final String LIT_SYSTEM_ORG_ADMIN = "system:org:admin";


    private final SysOrgAdminMapper orgAdminMapper;
    private final SysUserMapper userMapper;
    private final com.aigicrm.security.PermissionCacheService permissionCacheService;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    private final com.aigicrm.common.scope.OrgScopeResolver scopeResolver;

    /** 【2026-08-14 缓存自愈】用户级权限版本递增：evict 漏网/Redis 写失败时缓存与 DB 版本比对自愈 */
    private void bumpPermVersion(Long userId) {
        jdbc.update("UPDATE sys_user SET perm_version = perm_version + 1 WHERE id=?", userId);
    }

    /** 获取组织管理员列表 */
    public List<Map<String, Object>> getOrgAdmins(Long orgId) {
        List<SysOrgAdmin> admins = orgAdminMapper.selectList(
                new LambdaQueryWrapper<SysOrgAdmin>().eq(SysOrgAdmin::getOrgId, orgId));
        List<Map<String, Object>> result = new ArrayList<>();
        for (SysOrgAdmin admin : admins) {
            var user = userMapper.selectById(admin.getUserId());
            Map<String, Object> m = new HashMap<>();
            m.put("id", admin.getId());
            m.put("orgId", admin.getOrgId());
            m.put("userId", admin.getUserId());
            m.put("userName", user != null ? user.getRealName() : "");
            result.add(m);
        }
        return result;
    }

    /** 添加组织管理员 */
    @Transactional
    public void addOrgAdmin(Long orgId, Long userId) {
        // 【安全 2026-08-08】仅能在调用者管辖的组织内任命管理员
        if (!canManageOrg(orgId)) {
            throw new com.aigicrm.common.BusinessException(403, "无权在该组织任命管理员");
        }
        // 检查是否已存在
        Long count = orgAdminMapper.selectCount(
                new LambdaQueryWrapper<SysOrgAdmin>()
                        .eq(SysOrgAdmin::getOrgId, orgId)
                        .eq(SysOrgAdmin::getUserId, userId));
        if (count > 0) return;

        SysOrgAdmin admin = new SysOrgAdmin();
        admin.setOrgId(orgId);
        admin.setUserId(userId);
        orgAdminMapper.insert(admin);
        // 【Redis 权限缓存】组织管理员变更影响该用户 managedOrgIds/dataScope 升级，立即失效
        permissionCacheService.evict(userId);
        // 【2026-08-14 缓存自愈】版本递增兜底：evict 漏网/Redis 写失败时缓存与 DB 版本比对自愈
        bumpPermVersion(userId);
    }

    /** 移除组织管理员 */
    @Transactional
    public void removeOrgAdmin(Long id) {
        // 【安全 2026-08-08】移除前校验被移除记录的 org 在调用者管辖范围内
        SysOrgAdmin existing = orgAdminMapper.selectById(id);
        if (existing == null) return;
        if (!canManageOrg(existing.getOrgId())) {
            throw new com.aigicrm.common.BusinessException(403, "无权移除该组织的管理员");
        }
        orgAdminMapper.deleteById(id);
        // 【Redis 权限缓存】组织管理员移除立即失效该用户
        permissionCacheService.evict(existing.getUserId());
        // 【2026-08-14 缓存自愈】版本递增兜底：evict 漏网/Redis 写失败时缓存与 DB 版本比对自愈
        bumpPermVersion(existing.getUserId());
    }

    /** 获取用户管理的组织ID列表（含下级） */
    public List<Long> getManagedOrgIds(Long userId) {
        return orgAdminMapper.selectManagedOrgIds(userId);
    }

    /**
     * 当前用户能不能管这个目标用户（编辑 / 删除 / 重置密码，以及离职交接 / 组织移动 / 回滚）。
     * 【PERM-CODE-TIER-DELTA-20261215】改按「用户管理」档位判，不再要求组织管理员身份。
     * 两道闸不随这次改：
     * 管理员（admin 角色）全通；
     * 【2026-08-15 安全审计 H1】不得操作 admin 角色账号（重置密码拿临时口令 / 删除即接管全系统），
     * 角色硬校验放在范围之前——与目标在不在范围内无关，任何 admin 角色账号一律拒绝
     * （此前持 system:org:admin 者在这道闸前短路放行，现同样受限）。
     */
    public boolean canManageUser(Long targetUserId) {
        if (SecurityUtils.isAdmin()) return true;
        if (targetUserId == null) return false;
        if (hasAdminRole(targetUserId)) return false;
        SysUser target = userMapper.selectById(targetUserId);
        if (target == null) return false;
        return com.aigicrm.common.scope.UserManageScope.coversUser(scopeResolver, SecurityUtils.getCurrentUser(),
                targetUserId, target.getDeptId() != null ? target.getDeptId() : target.getOrgId());
    }

    /**
     * 当前用户能不能在这些目标（部门 / 办事处 / 组织，新用户还没有人，所以按部门判）下新增用户。
     * 【PERM-CODE-TIER-DELTA-20261215】按「用户管理」档位的部门范围判；按人划的档位不能新增。
     */
    public boolean canCreateUserIn(Long deptId, Long officeId, Long orgId) {
        if (SecurityUtils.isAdmin()) return true;
        return com.aigicrm.common.scope.UserManageScope.coversDepts(scopeResolver, SecurityUtils.getCurrentUser(),
                deptId, officeId, orgId);
    }

    /** 操作人的「用户管理」档位是不是按人划的（按人划的档位新增不了用户——提示语要说出真实原因） */
    public boolean userManageIsPersonScoped() {
        return com.aigicrm.common.scope.UserManageScope.isPersonScoped(scopeResolver, SecurityUtils.getCurrentUser());
    }

    /** 目标用户是否持有系统管理员角色（角色码经绑定参数传入，走 sys_user_role 关联查询） */
    private boolean hasAdminRole(Long userId) {
        if (userId == null) return false;
        Integer cnt = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_role r JOIN sys_user_role ur ON ur.role_id = r.id " +
                        "WHERE ur.user_id = ? AND r.role_code = ?", Integer.class, userId, RoleCode.ADMIN.getCode());
        return cnt != null && cnt > 0;
    }

    /** 检查当前用户是否能管理目标组织（只用于任命 / 移除组织管理员） */
    public boolean canManageOrg(Long targetOrgId) {
        if (SecurityUtils.hasAuthority(LIT_SYSTEM_ORG_ADMIN)) return true;
        if (!SecurityUtils.isOrgAdmin()) return false;
        return SecurityUtils.getCurrentManagedOrgIds().contains(targetOrgId);
    }
}
