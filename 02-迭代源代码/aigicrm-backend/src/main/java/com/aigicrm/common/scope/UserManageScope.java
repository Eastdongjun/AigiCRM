package com.aigicrm.common.scope;

import com.aigicrm.security.SecurityUser;

import java.util.List;

/**
 * 【PERM-CODE-TIER-DELTA-20261215】「用户管理」档位 (system, user_manage) 的判定——一处算、各处用：
 * 用户新增 / 编辑 / 删除 / 重置密码（OrgAdminService.canManageUser / canCreateUserIn）、
 * 服务层兜底（SysUserService 的新增与调动）、离职交接 / 组织移动 / 回滚（LifecycleService）。
 *
 * <p>判法：档位带部门维度（全公司 / 大区 / 办事处 / 部门 / 自定义组织）→ 按目标人所在部门判；
 * 以人为锚的档位（仅本人 / 直接下级 / 下级链）没有部门维度 → 按人判（与列表、详情同一个解析器）。
 * 新增用户、把人调动到某个部门时目标是部门：只有带部门维度的档位能做，按人的档位做不了。</p>
 *
 * <p>管理员（admin 角色）的放行不在这里判，由各调用方先判 isAdmin。</p>
 */
public final class UserManageScope {

    public static final String MODULE = "system";
    public static final String ACTION = "user_manage";

    private UserManageScope() {
    }

    /** 档位按部门解析的结果（以人为锚的档位在这里部门集合为空） */
    public static ScopeDecision deptScope(OrgScopeResolver resolver, SecurityUser user) {
        return resolver.resolveScope(ScopeRequest.builder()
                .user(user).module(MODULE).action(ACTION)
                .anchor(ScopeRequest.AnchorType.ORG).build());
    }

    /** 这份结果是不是「按部门」判（部门集合非空）；全公司和按人的档位都不是 */
    public static boolean isDeptBased(ScopeDecision d) {
        return d.getVisibleDeptIds() != null && !d.getVisibleDeptIds().isEmpty();
    }

    /** 档位是不是「按人」划的（仅本人 / 直接下级 / 下级链）：没有部门维度，新增用户、调动到别的部门都做不了 */
    public static boolean isPersonScoped(OrgScopeResolver resolver, SecurityUser user) {
        if (user == null) return false;
        ScopeDecision d = deptScope(resolver, user);
        return !d.isAll() && !isDeptBased(d);
    }

    /**
     * 目标人在不在档位里。
     *
     * @param targetDeptId 目标人所在部门（没有部门的按所属组织算，由调用方兜底后传入）
     */
    public static boolean coversUser(OrgScopeResolver resolver, SecurityUser user, Long targetUserId, Long targetDeptId) {
        if (user == null || targetUserId == null) return false;
        ScopeDecision d = deptScope(resolver, user);
        if (d.isAll()) return true;
        if (isDeptBased(d)) return d.canAccessDept(targetDeptId);
        List<Long> people = resolver.resolveModuleUsers(user, MODULE, ACTION);
        return people != null && people.contains(targetUserId);
    }

    /**
     * 目标部门们（部门 / 办事处 / 组织，各自可为空）是不是都落在档位的部门范围里。
     * 非管理员至少要带一个目标；按人的档位没有部门维度，一律不算在内。
     */
    public static boolean coversDepts(OrgScopeResolver resolver, SecurityUser user,
                                      Long deptId, Long officeId, Long orgId) {
        if (user == null) return false;
        if (deptId == null && officeId == null && orgId == null) return false;
        ScopeDecision d = deptScope(resolver, user);
        if (d.isAll()) return true;
        if (!isDeptBased(d)) return false;
        return inDeptScope(d, deptId) && inDeptScope(d, officeId) && inDeptScope(d, orgId);
    }

    private static boolean inDeptScope(ScopeDecision d, Long deptId) {
        return deptId == null || d.canAccessDept(deptId);
    }
}
