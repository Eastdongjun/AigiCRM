package com.aigicrm.module.common.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.aigicrm.common.enums.RoleCode;
import com.aigicrm.common.scope.GroupScopeUtil;
import com.aigicrm.common.scope.ModuleScopeModels;
import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.common.scope.ScopeDecision;
import com.aigicrm.common.scope.ScopeRequest;
import com.aigicrm.module.system.entity.SysDept;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.module.system.service.RolePermScopeService;
import com.aigicrm.security.SecurityUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;

/** 范围感知筛选器（设计文档 §6.3）：所有模块的人员/部门下拉统一入口，按当前用户数据范围过滤 */
@Service
@RequiredArgsConstructor
public class ScopeService {

    private static final String ACTION_VIEW = "view";

    private final OrgScopeResolver resolver;
    private final SysUserMapper userMapper;
    private final SysDeptMapper deptMapper;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    private final RolePermScopeService rolePermScopeService;

    /**
     * 【PR-01 P0-03/P1-05/P1-09 2026-09-18】某集团成员用户 id（与登录 resolveGroupIds 同口径：
     * 任职组织→集团，兼本人直属组织→集团）。原生 SQL/JdbcTemplate 无法走租户拦截器（sys_user
     * 非租户表），必须显式套本方法做集团边界。admin 调用方自行决定不过滤。
     */
    public List<Long> userIdsInGroup(Long groupId) {
        return GroupScopeUtil.userIdsInGroup(jdbc, groupId);
    }

    /** 当前用户可见人员列表（基础数据范围）；deptId 非空时限定该部门子树（含全部子部门）∩ 范围 */
    public List<Map<String, Object>> visibleUsers(SecurityUser user, Long deptId) {
        return visibleUsers(user, deptId, null);
    }

    /**
     * 【FILTER-OPTIONS-DELTA-20261207】当前用户可见人员列表。
     * module 是已登记的查看档位槽（ModuleScopeModels.hasSlot）时按<b>该模块的数据范围</b>给——与该模块列表
     * 同一次解析（同一个 ScopeRequest → OrgScopeResolver.resolveScope），权限中心改了档位这里立即跟着变；
     * 否则按基础数据范围。范围=全部时维持原口径（admin 全部启用用户；非 admin 收敛为当前集团成员）。
     * deptId 非空时限定该部门子树 ∩ 范围。
     */
    public List<Map<String, Object>> visibleUsers(SecurityUser user, Long deptId, String module) {
        java.util.Set<Long> deptScope = deptId != null
                ? new java.util.LinkedHashSet<>(com.aigicrm.common.util.DeptTreeUtils.expandSubtree(deptMapper, deptId))
                : null;
        ScopeDecision decision = hasModuleSlot(module) ? moduleDecision(user, module) : baseUserDecision(user);
        if (decision.isAll()) return allEnabledUsers(user, deptScope);
        List<Long> visible = decision.getVisibleUserIds();
        if (visible == null) return allEnabledUsers(user, deptScope);
        return usersWithin(visible, deptScope);
    }

    /** 当前用户可见部门树（基础数据范围，U 聚合） */
    public List<SysDept> visibleDeptTree(SecurityUser user) {
        return visibleDeptTree(user, null);
    }

    /**
     * 【FILTER-OPTIONS-DELTA-20261207】当前用户可见部门树。
     * 范围=全部 → 当前集团内全部启用部门（不再按"是不是 admin 角色"收窄——数据范围说了算）；
     * 否则 → {@link #visibleDeptIds} 给出的部门集合；过滤 status=1、按 parent_id 组装，层内按 sortOrder 升序，
     * parent 不可见的节点提升为顶层（不补上级链，原因见 visibleDeptIds）。
     */
    public List<SysDept> visibleDeptTree(SecurityUser user, String module) {
        java.util.Optional<List<Long>> deptIdsOpt = visibleDeptIds(user, module);
        if (deptIdsOpt.isEmpty()) return allEnabledDepts();
        List<Long> deptIds = deptIdsOpt.get();
        if (deptIds.isEmpty()) return List.of();
        List<SysDept> depts = new ArrayList<>(deptMapper.selectByIds(deptIds));
        // 与"全部"分支口径一致：禁用部门不进入可见树
        depts.removeIf(d -> !Objects.equals(d.getStatus(), 1));
        depts.sort(Comparator.comparing(SysDept::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(SysDept::getId));
        return buildPartialTree(depts);
    }

    /**
     * 当前用户可见部门编号：empty=全部（不过滤）；of(list)=可见部门（list 可为空=无可见部门）。
     * <ul>
     *   <li>不带 module（或 module 不是已登记的查看档位槽）→ 基础数据范围：可见人员所在部门 ∪ 本人部门
     *       （OrgScopeResolver.resolveVisibleDeptIds）；</li>
     *   <li>带 module → 该模块的数据范围，与列表同一次解析。按组织过滤的模块（客户）取决策里的部门集合，
     *       含暂时没有人的部门；以人为锚的档位（仅本人 / 直接下级 / 下级链）没有部门集合，取范围内人员
     *       所在部门 ∪ 本人部门。</li>
     * </ul>
     * 不含上级链：上级节点只是连线用，补进来会让"只有本人部门"的人看到一棵筛谁都一样的树。
     * 组织管理 / 人员管理的部门树在本方法之上另加本人部门链与托管组织（SysDeptService.scopeFilter）。
     */
    public java.util.Optional<List<Long>> visibleDeptIds(SecurityUser user, String module) {
        if (!hasModuleSlot(module)) {
            if (user == null) return java.util.Optional.of(List.of());
            return resolver.resolveVisibleDeptIds(user);
        }
        ScopeRequest req = moduleRequest(user, module);
        ScopeDecision d = resolver.resolveScope(req);
        if (d == null) return java.util.Optional.of(List.of());
        if (d.isAll()) return java.util.Optional.empty();
        if (req.getAnchor() == ScopeRequest.AnchorType.ORG) {
            return java.util.Optional.of(d.getVisibleDeptIds() == null ? List.of() : d.getVisibleDeptIds());
        }
        return java.util.Optional.of(deptsOfUsers(d.getVisibleUserIds(), user));
    }

    // ---- 内部 ----

    private static boolean hasModuleSlot(String module) {
        return ModuleScopeModels.hasSlot(module, ACTION_VIEW);
    }

    /** 基础数据范围（OrgScopeResolver.resolve）：empty=全部 → ScopeDecision.all；否则以人为锚的决策 */
    private ScopeDecision baseUserDecision(SecurityUser user) {
        java.util.Optional<List<Long>> uOpt = resolver.resolve(user);
        if (uOpt.isEmpty()) return ScopeDecision.all();
        ScopeDecision d = new ScopeDecision();
        d.setVisibleUserIds(uOpt.get());
        d.setVisibleDeptIds(List.of());
        return d;
    }

    /** 模块数据范围：与该模块列表同一次解析；解析不出范围（无用户）= 不可见 */
    private ScopeDecision moduleDecision(SecurityUser user, String module) {
        ScopeDecision d = resolver.resolveScope(moduleRequest(user, module));
        return d != null ? d : ScopeDecision.none();
    }

    /** 与 CustomerScopeService.applyDataScopeFor 同一个请求：模块、动作、锚点都经 RolePermScopeService 单一出口 */
    private ScopeRequest moduleRequest(SecurityUser user, String module) {
        return ScopeRequest.builder()
                .user(user)
                .module(module)
                .action(ACTION_VIEW)
                .anchor(rolePermScopeService.anchorOf(user, module, ACTION_VIEW))
                .build();
    }

    /** 人员所在部门 ∪ 本人部门（与 OrgScopeResolver.resolveVisibleDeptIds 同口径） */
    private List<Long> deptsOfUsers(List<Long> userIds, SecurityUser user) {
        Set<Long> deptIds = new LinkedHashSet<>();
        if (userIds != null && !userIds.isEmpty()) {
            for (SysUser su : userMapper.selectByIds(userIds)) {
                if (su.getDeptId() != null) deptIds.add(su.getDeptId());
            }
        }
        if (user != null && user.getDeptId() != null) deptIds.add(user.getDeptId());
        return new ArrayList<>(deptIds);
    }

    /**
     * 范围=全部：全部启用用户。【PR-01 P1-09 2026-09-18】all = 当前集团全量，仅平台 admin 为跨集团全量；
     * 非 admin 必须套集团成员边界（sys_user 非租户表，拦截器管不到），取不到集团归属直接空集。
     */
    private List<Map<String, Object>> allEnabledUsers(SecurityUser user, java.util.Set<Long> deptScope) {
        if (user == null || !user.hasRole(RoleCode.ADMIN.getCode())) {
            Long g = GroupScopeUtil.currentGroupOrNull();
            List<Long> inGroup = g == null ? List.of() : GroupScopeUtil.userIdsInGroup(jdbc, g);
            if (inGroup.isEmpty()) return List.of();
            return userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                            .eq(SysUser::getDeleted, 0).eq(SysUser::getStatus, 1)
                            .in(SysUser::getId, inGroup)
                            .in(deptScope != null, SysUser::getDeptId, deptScope)
                            .orderByAsc(SysUser::getRealName))
                    .stream().map(this::toUserMap).toList();
        }
        return userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getDeleted, 0).eq(SysUser::getStatus, 1)
                        .in(deptScope != null, SysUser::getDeptId, deptScope)
                        .orderByAsc(SysUser::getRealName))
                .stream().map(this::toUserMap).toList();
    }

    /** 给定可见人员集合 → 人员列表（按 realName 升序）；deptScope 非空时只留该部门子树内的人 */
    private List<Map<String, Object>> usersWithin(List<Long> visible, java.util.Set<Long> deptScope) {
        if (visible.isEmpty()) return List.of();
        return userMapper.selectByIds(visible).stream()
                .filter(x -> deptScope == null || deptScope.contains(x.getDeptId()))
                .map(this::toUserMap)
                .sorted(Comparator.comparing(m -> String.valueOf(m.get("realName"))))
                .toList();
    }

    /**
     * 范围=全部：当前集团内全部启用部门。非 admin 取不到集团归属 → 空树（与 allEnabledUsers 的 fail-closed 一致）；
     * admin 无集团归属时由 GroupScopeUtil 落到主集团。
     */
    private List<SysDept> allEnabledDepts() {
        List<Long> groups = GroupScopeUtil.visibleGroupIds();
        if (groups.isEmpty()) return List.of();
        Set<Long> groupSet = new HashSet<>(groups);
        return buildPartialTree(deptMapper.selectList(new LambdaQueryWrapper<SysDept>()
                        .eq(SysDept::getStatus, 1).orderByAsc(SysDept::getSortOrder)).stream()
                .filter(d -> d.getGroupId() != null && groupSet.contains(d.getGroupId()))
                .toList());
    }

    private Map<String, Object> toUserMap(SysUser x) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", x.getId());
        m.put("realName", x.getRealName());
        m.put("deptId", x.getDeptId());
        return m;
    }

    /** 部分集合树组装：parent 不可见的节点提升为顶层；入参已按 sortOrder 排序，挂接顺序即层级顺序 */
    private List<SysDept> buildPartialTree(List<SysDept> depts) {
        Map<Long, SysDept> byId = new HashMap<>();
        for (SysDept d : depts) byId.put(d.getId(), d);
        List<SysDept> roots = new ArrayList<>();
        for (SysDept d : depts) {
            SysDept parent = byId.get(d.getParentId());
            if (parent == null) {
                roots.add(d);
            } else {
                if (parent.getChildren() == null) parent.setChildren(new ArrayList<>());
                parent.getChildren().add(d);
            }
        }
        return roots;
    }
}
