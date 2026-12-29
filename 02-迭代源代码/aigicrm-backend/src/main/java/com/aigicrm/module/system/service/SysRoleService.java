package com.aigicrm.module.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.aigicrm.common.BusinessException;
import com.aigicrm.common.enums.DataScopeType;
import com.aigicrm.common.enums.RoleCode;
import com.aigicrm.common.scope.GroupScopeUtil;
import com.aigicrm.module.system.entity.SysMenu;
import com.aigicrm.module.system.entity.SysRole;
import com.aigicrm.module.system.entity.SysRoleMenu;
import com.aigicrm.module.system.entity.SysRoleOrg;
import com.aigicrm.module.system.entity.SysUserRole;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.mapper.SysMenuMapper;
import com.aigicrm.module.system.mapper.SysRoleMapper;
import com.aigicrm.module.system.mapper.SysRoleMenuMapper;
import com.aigicrm.module.system.mapper.SysRoleOrgMapper;
import com.aigicrm.security.PermissionCacheService;
import com.aigicrm.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class SysRoleService {
    // P0-5 batch A: duplicated string literals (Sonar java:S1192)
    private static final String LIT_SYSTEM_ROLE_GRANT = "system:role:grant";
    private static final String LIT_X = "角色不存在";


    private final SysRoleMapper roleMapper;
    private final SysRoleMenuMapper roleMenuMapper;
    private final SysMenuMapper menuMapper;
    private final SysRoleOrgMapper roleOrgMapper;
    private final SysDeptMapper deptMapper;
    private final PermissionCacheService permissionCacheService;
    private final RolePermScopeService rolePermScopeService;
    private final com.aigicrm.module.system.mapper.SysUserRoleMapper userRoleMapper;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    private final com.aigicrm.security.SecurityAuditService securityAudit;

    /**
     * 角色列表（按集团边界过滤）。
     * 【修复 角色列表集团边界】非 admin 仅见本集团角色;admin 全量。
     * 口径见 {@link GroupScopeUtil}（与人员列表 applyGroupScope 一致）。
     */
    public List<SysRole> list() {
        LambdaQueryWrapper<SysRole> wrapper = new LambdaQueryWrapper<SysRole>().orderByAsc(SysRole::getSortOrder);
        List<Long> groupIds = GroupScopeUtil.visibleGroupIds();
        // 【PR-01 P0-02 fail-closed】无集团归属直接空集，不下发任何记录
        if (groupIds != null && groupIds.isEmpty()) return java.util.List.of();
        if (groupIds != null) {
            wrapper.in(SysRole::getGroupId, groupIds);
        }
        return roleMapper.selectList(wrapper);
    }

    /** 角色详情（含菜单权限与「自定义组织」的组织集合；非 admin 越权集团返回 null，防 id 枚举） */
    public SysRole getById(Long id) {
        SysRole role = roleMapper.selectById(id);
        if (role != null) {
            // 【修复 角色详情集团边界】与列表同口径：非 admin 无权读取其他集团角色
            if (!GroupScopeUtil.canAccessGroup(role.getGroupId())) {
                return null;
            }
            role.setMenuIds(menuMapper.selectMenuIdsByRoleId(id));
            // 【PERM-SCOPE-DELTA-20261206 R3】组织集合不再只属于"兜底档位=自定义组织"的角色——任何角色都可能有
            // (供权限中心按码选的「自定义组织」档解析), 详情总是带出 orgIds; 权限中心读集合走 GET /system/roles/{id}/orgs。
            role.setOrgIds(roleOrgMapper.selectByRoleId(id).stream()
                    .map(SysRoleOrg::getOrgId)
                    .toList());
        }
        return role;
    }

    /**
     * 【安全 2026-08-08 提权防护】非超管创建/修改角色时：
     * 1) 不可创建/篡改 admin 角色；2) dataScope 不得宽于调用者自身；3) 授予的菜单权限必须是自身权限子集。
     * @param existing 更新场景的目标角色（create 传 null）
     */
    private void validateGrantableRole(SysRole role, SysRole existing) {
        if (SecurityUtils.hasAuthority(LIT_SYSTEM_ROLE_GRANT)) return;
        requireNotAdminRole(role, existing);
        requireGrantableDataScope(role);
        requireGrantableMenus(role);
    }

    private void requireNotAdminRole(SysRole role, SysRole existing) {
        if (RoleCode.ADMIN.getCode().equals(role.getRoleCode())
                || (existing != null && RoleCode.ADMIN.getCode().equals(existing.getRoleCode()))) {
            throw new BusinessException(403, "无权操作系统管理员角色");
        }
    }

    private void requireGrantableDataScope(SysRole role) {
        if (role.getDataScope() == null) return;
        DataScopeType caller = DataScopeType.fromCode(SecurityUtils.getCurrentDataScope());
        if (DataScopeType.fromCode(role.getDataScope()).rank() < caller.rank()) {
            throw new BusinessException(403, "无权授予超出自身数据范围的角色");
        }
    }

    private void requireGrantableMenus(SysRole role) {
        if (role.getMenuIds() == null || role.getMenuIds().isEmpty()) return;
        Set<String> callerPerms = SecurityUtils.getCurrentUser() != null
                ? SecurityUtils.getCurrentUser().getPermissions() : Set.of();
        for (SysMenu m : menuMapper.selectByIds(role.getMenuIds())) {
            if (m.getPermission() != null && !m.getPermission().isBlank()
                    && !callerPerms.contains(m.getPermission())) {
                throw new BusinessException(403, "无权授予权限: " + m.getPermission());
            }
        }
    }

    /**
     * 【权限审计 2026-11-30】非超管编辑自己所属角色时，禁止移除自己当前持有的权限码。
     *
     * <p>否则会出现：移除成功 → 调用者立即失去该码 → 再次提交原集合时
     * {@link #requireGrantableMenus} 因当前权限不足而 403，无法自助恢复。
     * 此守卫只拦截“目标角色是调用者自己的角色，且被移除的码是调用者当前持有的码”；
     * 超管（system:role:grant）不做此限制。</p>
     */
    private void assertNoSelfPrivilegeRemoval(SysRole requested) {
        if (SecurityUtils.hasAuthority(LIT_SYSTEM_ROLE_GRANT)) return;
        if (requested == null || requested.getId() == null || requested.getMenuIds() == null) return;
        Long uid = SecurityUtils.getCurrentUserId();
        if (uid == null) return;
        boolean ownsRole = roleMapper.selectRolesByUserId(uid).stream()
                .anyMatch(r -> requested.getId().equals(r.getId()));
        if (!ownsRole) return;
        Set<String> callerPerms = SecurityUtils.getCurrentUser() != null
                ? SecurityUtils.getCurrentUser().getPermissions() : Set.of();
        if (callerPerms == null || callerPerms.isEmpty()) return;
        Set<String> before = menuCodesOfRole(requested.getId());
        Set<String> after = new java.util.HashSet<>();
        for (SysMenu m : menuMapper.selectByIds(requested.getMenuIds())) {
            if (m != null && m.getPermission() != null && !m.getPermission().isBlank()) {
                after.add(m.getPermission());
            }
        }
        Set<String> removed = new java.util.HashSet<>(before);
        removed.removeAll(after);
        removed.retainAll(callerPerms);
        if (!removed.isEmpty()) {
            throw new BusinessException(400, "SELF_PERM_LOCKOUT",
                    "不能移除自己当前持有的权限码（会失去自助恢复能力），请由系统管理员调整: "
                            + String.join(",", new java.util.TreeSet<>(removed)));
        }
    }

    /** 新增角色（编码唯一校验 + 菜单/组织关联保存；集团归属兜底，越权集团拒绝） */
    @Transactional
    public void create(SysRole role) {
        securityAudit.permissionChange("role_create", role.getId(), role.getRoleName(),
                com.aigicrm.security.SecurityUtils.getCurrentUserId());
        validateGrantableRole(role, null);
        // 【修复 角色创建集团边界】未传 groupId 时显式兜底：非 admin=当前用户集团，admin=主集团 1；
        // 传了但越权（非 admin 建到其他集团）→ 拒绝
        if (role.getGroupId() == null) {
            List<Long> g = GroupScopeUtil.visibleGroupIds();
            // 【PR-01 P0-02 fail-closed】无集团归属账号不再默认建到主集团 1，直接拒绝
            if (g != null && g.isEmpty()) throw new BusinessException("当前账号无有效集团归属，无法创建角色");
            role.setGroupId(g == null ? GroupScopeUtil.DEFAULT_GROUP_ID : g.get(0));
        } else if (!GroupScopeUtil.canAccessGroup(role.getGroupId())) {
            throw new BusinessException(403, "无权在该集团创建角色");
        }
        Long count = roleMapper.selectCount(
                new LambdaQueryWrapper<SysRole>().eq(SysRole::getRoleCode, role.getRoleCode())
        );
        if (count > 0) throw new BusinessException("角色编码已存在");
        roleMapper.insert(role);
        saveRoleMenus(role.getId(), role.getMenuIds(), java.util.Set.of());
        // 【PERM-SCOPE-DELTA-20261206 R3】只有请求显式带了组织集合才保存（新建时没有集合可清）
        if (role.getOrgIds() != null && !role.getOrgIds().isEmpty()) {
            saveRoleOrgs(role);
        }
        // 【2026-12-29 修复】原实现在这里给新角色预插 7 条 file 码 grant（含未持有的 file:acl:manage）。
        // 未持有码的 grant 会在槽级聚合/删除保护/预览里制造噪音，且会污染 (file,manage) 槽的范围并集；
        // 改为不预插：真正授予某个范围码时由 saveGrant / syncRoleGrantsAfterMenuWrite 按需补默认 SELF 行。
        // 【Redis 权限缓存】新角色已绑定用户（前端可能同时授用户），立即失效该角色下用户缓存
        permissionCacheService.evictByRole(role.getId());
    }

    /** 更新角色（有实际字段才更新；菜单/dataScope 变更时同步重建关联；越权集团拒绝） */
    @Transactional
    public void update(SysRole role) {
        securityAudit.permissionChange("role_update", role.getId(), role.getRoleName(),
                com.aigicrm.security.SecurityUtils.getCurrentUserId());
        // 【收口 2026-08-12】未知 roleId 直接拒绝——对齐 updateOrgs, 收口孤儿 role_org 写
        // (此前 existing==null 时守卫跳过, saveRoleOrgs 仍会写 role_org(role_id=不存在))
        if (role.getId() == null) {
            throw new BusinessException("角色ID不能为空");
        }
        // 【P1-5 2026-11-15】串行化同一角色的菜单/范围写: 行锁避免并发保存互相覆盖与缓存读到中间态
        jdbc.queryForList("SELECT id FROM sys_role WHERE id = ? FOR UPDATE", Long.class, role.getId());
        SysRole existing = roleMapper.selectById(role.getId());
        if (existing == null) {
            throw new BusinessException(LIT_X);
        }
        // 【修复 角色更新集团边界】目标角色越权不可操作；新 groupId 越权不可归属
        if (!GroupScopeUtil.canAccessGroup(existing.getGroupId())) {
            throw new BusinessException(403, "无权操作其他集团的角色");
        }
        // 【权限审计 2026-11-30】非超管不得移除自己当前持有的权限码：
        // 原实现允许 system:role:edit 持有者把自己角色上的码删掉，但删完后
        // requireGrantableMenus 会因“调用者已不再持有该码”拒绝再次提交，造成
        // 无法自助恢复（403 自助锁死）。在删除发生前 fail-closed。
        assertNoSelfPrivilegeRemoval(role);
        validateGrantableRole(role, existing);
        if (role.getGroupId() != null && !GroupScopeUtil.canAccessGroup(role.getGroupId())) {
            throw new BusinessException(403, "无权将角色归属到其他集团");
        }
        // 仅当有实际字段需要更新时才执行 updateById
        boolean hasRoleFields = role.getRoleName() != null || role.getRoleCode() != null
                || role.getDescription() != null || role.getDataScope() != null
                || role.getSortOrder() != null || role.getStatus() != null
                || role.getGroupId() != null;
        if (hasRoleFields) {
            // 【修复 2026-08-10 P2-09】role_code 改名时同步迁移 role_perm_scope 范围配置,
            // 否则旧 code 配置成孤儿、新 code 无配置回落默认(edit/delete 意外收紧为 self)
            // 【P1 2026-12-01】只有本次显式传了 roleCode 且确实改名才迁移范围配置；
            // 只改 dataScope/状态等字段时 roleCode 为 null，旧写法会把 null 传给
            // renameRoleCode → role_perm_scope.role_code NOT NULL 500，阻断管理员改数据范围。
            if (role.getRoleCode() != null && existing.getRoleCode() != null
                    && !existing.getRoleCode().equals(role.getRoleCode())) {
                rolePermScopeService.renameRoleCode(existing.getRoleCode(), role.getRoleCode());
            }
            roleMapper.updateById(role);
        }
        if (role.getMenuIds() != null) {
            // 【字段码依赖 2026-11-15】删除前记录旧码：父码被主动移除时子字段码一并移除；否则子码单独提交=400
            java.util.Set<String> previousCodes = menuCodesOfRole(role.getId());
            roleMenuMapper.delete(new LambdaQueryWrapper<SysRoleMenu>().eq(SysRoleMenu::getRoleId, role.getId()));
            saveRoleMenus(role.getId(), role.getMenuIds(), previousCodes);
        }
        // 【PERM-SCOPE-DELTA-20261206 R3】只有请求显式带了非空 orgIds 才替换组织集合；不带或空集合都不动。
        // 组织集合现在由权限中心维护（PUT /{id}/orgs），与兜底档位无关——不能因为改了名称/兜底档位就把它清掉。
        // 空集合也按"没带"处理：清空集合只走 PUT /{id}/orgs，这样还没刷新页面的旧版角色弹窗（对非自定义角色恒传 []）清不掉它。
        if (role.getOrgIds() != null && !role.getOrgIds().isEmpty()) {
            saveRoleOrgs(role);
        }
        // 【P1-5 2026-11-15】缓存失效由 evictByRole 内部注册 afterCommit；
        // 不要再套一层 AfterCommit.run：afterCommit 回调内 isSynchronizationActive 仍为 true，
        // 二次注册的 afterCommit 永远不会执行，导致 sys_perm_epoch 不推进（2026-11-30 测试服实证）。
        permissionCacheService.evictByRole(role.getId());
        // 【2026-08-14 缓存自愈】版本递增兜底：evict 漏网/Redis 写失败时缓存与 DB 版本比对自愈
        bumpUserPermVersionsByRole(role.getId());
    }

    /**
     * 更新角色-组织关联 =「自定义组织」档位用的组织集合
     *
     * 【入口】权限中心「自定义组织集合 · 维护」（PERM-SCOPE-DELTA-20261206 R3 起）；角色管理页的组织矩阵只读
     * 【方法】清空后按 orgIds 重建关联（saveRoleOrgs 幂等）
     * 【业务规则】与角色的兜底档位无关，任何角色都可以有集合；orgIds 为空则清空
     * 【参数】roleId 角色ID；orgIds 选中组织ID集合
     * 【注意】调用方需有 system:role:edit 权限
     */
    @Transactional
    public void updateOrgs(Long roleId, List<Long> orgIds) {
        // 【修复 2026-08-11 P2 集团边界】对齐 update/delete/create: 目标角色越权不可操作。
        // 此前缺此校验, 持 system:role:edit 的非超管可对任意集团角色写 role_org(扩大 custom 数据范围);
        // 且 sys_role_org 不在租户白名单, 跨集团写入会真实生效。
        SysRole existing = roleMapper.selectById(roleId);
        // 【收口 2026-08-12】未知 roleId 直接拒绝——此前 existing==null 跳过校验仍写孤儿 role_org
        if (existing == null) {
            throw new BusinessException(LIT_X);
        }
        if (!GroupScopeUtil.canAccessGroup(existing.getGroupId())) {
            throw new BusinessException(403, "无权操作其他集团的角色");
        }
        SysRole role = new SysRole();
        role.setId(roleId);
        role.setOrgIds(orgIds);
        saveRoleOrgs(role);
        // 【Redis 权限缓存】custom 数据范围组织集变更立即失效
        permissionCacheService.evictByRole(roleId);
        // 【2026-08-14 缓存自愈】版本递增兜底
        bumpUserPermVersionsByRole(roleId);
    }

    /** 删除角色（连带清理菜单/组织/范围配置/用户绑定；越权集团拒绝） */
    @Transactional
    public void delete(Long id) {
        // 【修复 角色删除集团边界】非 admin 无权删除其他集团角色
        SysRole existing = roleMapper.selectById(id);
        securityAudit.permissionChange("role_delete", id,
                existing != null ? existing.getRoleName() : null,
                com.aigicrm.security.SecurityUtils.getCurrentUserId());
        if (existing == null) {
            // 【2026-08-13 收口】删除不存在的角色不再静默成功（与 update/updateOrgs 存在性校验对齐）
            throw new BusinessException(LIT_X);
        }
        if (!GroupScopeUtil.canAccessGroup(existing.getGroupId())) {
            throw new BusinessException(403, "无权删除其他集团的角色");
        }
        // 【修复 2026-08-14 缓存审计 G2(P0)】先捕获受影响用户并递增版本，再删绑定——
        // evictByRole 反查依赖 sys_user_role，原"先删绑定后反查"导致反查为空、evict 静默失效、旧权限残留至 TTL
        java.util.List<Long> affectedUserIds = userRoleMapper.selectList(
                        new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getRoleId, id))
                .stream().map(SysUserRole::getUserId).distinct().toList();
        bumpUserPermVersionsByRole(id);
        roleMapper.deleteById(id);
        roleMenuMapper.delete(new LambdaQueryWrapper<SysRoleMenu>().eq(SysRoleMenu::getRoleId, id));
        roleOrgMapper.deleteByRoleId(id);
        // 【修复 2026-08-10 P2-06/P2-08】删除角色连带清理:
        // 1. role_perm_scope 范围配置(否则同 role_code 重建角色时旧范围复活)
        // 2. sys_user_role 用户绑定(无外键残留, 返聘/重建 ID 场景埋雷)
        if (existing.getRoleCode() != null) {
            rolePermScopeService.deleteRoleScopes(existing.getRoleCode());
        }
        userRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getRoleId, id));
        // 【修复 2026-08-10 P3-06】角色删除连带清理 biz_folder_acl(角色维度授权, 防 ID 复用权限复活)
        // 【PR-01 N-07 2026-09-18】原生 DELETE 同样受租户边界约束(biz_folder_acl 在白名单内)，
        // 按被删角色自身集团限定，避免跨集团误删同 role_id 行。
        if (existing.getGroupId() != null) {
            jdbc.update("DELETE FROM biz_folder_acl WHERE role_id=? AND tenant_id=?",
                    id, existing.getGroupId());
        } else {
            jdbc.update("DELETE FROM biz_folder_acl WHERE role_id=?", id);
        }
        // 【Redis 权限缓存】删除角色立即失效其用户缓存（用删除前捕获的用户列表，反查已不可用）
        for (Long uid : affectedUserIds) {
            permissionCacheService.evict(uid);
        }
    }

    /** 【2026-08-14 缓存自愈】角色级权限版本递增：evict 漏网/Redis 写失败时，缓存与 DB 版本比对自愈 */
    private void bumpUserPermVersionsByRole(Long roleId) {
        jdbc.update("UPDATE sys_user SET perm_version = perm_version + 1 " +
                "WHERE id IN (SELECT user_id FROM sys_user_role WHERE role_id=?)", roleId);
    }

    /**
     * 保存角色-菜单绑定(含祖先闭包)。
     *
     * 【修复 2026-08-10 P1-10】祖先闭包: 勾选子菜单未勾父分组时, 权限生效但菜单不显示(孤儿菜单)。
     * 保存时补入每个选中节点的目录行锚点(menu_type=1, permission 为空, 不产生 RBAC),
     * 保证侧边栏目录可见; 但**不**静默补入带真实权限码的 menu_type=2 父菜单——
     * 父菜单须由用户显式勾选(权限分配弹窗以 check-strictly 树展示, 层级可见)。
     *
     * 【安全 2026-08-11 P0/P1 修复】
     * 1) 前端 role.vue 已加 check-strictly(回显精确, 杜绝"打开即全选、保存即全量授权");
     * 2) 【P0 2026-08-12 对齐审计修复方向】闭包只补 menu_type=1 目录行(permission 空, 无 RBAC),
     *    不再补带真实权限码的 menu_type=2 父菜单——此前闭包注入父菜单权限码, 非超管构造
     *    "只含子节点"请求会经闭包静默获得父权限(提权旁路), 靠下方 expanded 重校验兜底;
     *    改为不注入后, 该旁路从构造上消除, 下方重校验降级为纵深防御(现仅校验提交集)。
     */
    private void saveRoleMenus(Long roleId, List<Long> menuIds, java.util.Set<String> previousCodes) {
        // 【P1-2 四轮修复 2026-11-13】null=未提供(保持现状); 空集合=取消全部勾选——**必须继续走**,
        // 让 includedCodes 为空的剪枝逻辑清掉 sys_perm_grant 幽灵授权(此前 early return 导致残留)
        if (menuIds == null) return;
        java.util.Set<Long> expanded = expandDirectoryAnchors(menuIds);
        // 【安全 2026-08-11】闭包后的集合也要过权限子集校验(非超管)——纵深防御
        if (!SecurityUtils.hasAuthority(LIT_SYSTEM_ROLE_GRANT)) {
            assertCallerCanGrant(expanded);
        }
        java.util.Set<String> includedCodes = collectIncludedCodes(expanded);
        pruneOrRejectFieldDependencies(includedCodes, expanded, previousCodes);
        assertNoAdminOnlyCodes(roleId, includedCodes);
        expandByCode(expanded, includedCodes);
        insertRoleMenus(roleId, expanded);
        // 【PERM-CENTER-UNIFY-DELTA-20261228】停用角色菜单编辑对新轨 sys_perm_grant 的旧式双写（读旧表取范围）
        // dualUpsertSlotGrants(roleId, includedCodes);
        // 【2026-12-29 P2】但旧写接口仍会改 sys_role_menu：同步维护新轨 ROLE grant 行（新增码补默认范围、移除码删行），
        // 否则经角色编辑新勾的范围码没有 grant 行 → 新轨解析为空（列表全空）
        syncRoleGrantsAfterMenuWrite(roleId, includedCodes, previousCodes);
    }

    /** 【2026-12-29 P2】角色菜单写接口与单轨授权表同步：新增码补默认 grant（范围码 SELF / 非范围码 ALL），移除码删 ROLE 行 */
    private void syncRoleGrantsAfterMenuWrite(Long roleId, java.util.Set<String> includedCodes,
                                             java.util.Set<String> previousCodes) {
        SysRole role = roleMapper.selectById(roleId);
        if (role == null || role.getRoleCode() == null) return;
        String roleCode = role.getRoleCode();
        java.util.Set<String> prev = previousCodes == null ? java.util.Set.of() : previousCodes;
        for (String code : includedCodes) {
            if (prev.contains(code)) continue;
            Integer scopeReq = null;
            try {
                scopeReq = jdbc.queryForObject("SELECT scope_required FROM sys_action WHERE code = ?", Integer.class, code);
            } catch (Exception ignore) { /* 元数据缺失按非范围码处理 */ }
            // 【2026-12-29 修复】非范围码不落 grant 行（scope 语义恒 ALL/no-op；落行只会制造噪音并挡删除）
            if (scopeReq == null || scopeReq != 1) continue;
            jdbc.update("INSERT INTO sys_perm_grant (tenant_id, subject_type, subject_id, action_code, scope_type, anchor, effect) "
                            + "SELECT 1, 'ROLE', ?, ?, 'SELF', 'OWNER', 'ALLOW' FROM DUAL "
                            + "WHERE NOT EXISTS (SELECT 1 FROM sys_perm_grant g WHERE g.tenant_id = 1 AND g.subject_type = 'ROLE' "
                            + "AND g.subject_id = ? AND g.action_code = ?)",
                    roleCode, code, roleCode, code);
        }
        for (String code : prev) {
            if (includedCodes.contains(code)) continue;
            jdbc.update("DELETE FROM sys_perm_grant WHERE tenant_id = 1 AND subject_type = 'ROLE' AND subject_id = ? AND action_code = ?",
                    roleCode, code);
        }
    }

    /** 提交集补全目录锚点父链（仅 menu_type=1 目录行，环保护 20 层）。 */
    private java.util.Set<Long> expandDirectoryAnchors(List<Long> menuIds) {
        java.util.Set<Long> expanded = new java.util.LinkedHashSet<>(menuIds);
        for (Long menuId : menuIds) {
            Long cur = menuId;
            int guard = 0;
            while (cur != null && guard++ < 20) { // 环保护
                cur = climbDirectoryAnchor(cur, expanded);
            }
        }
        return expanded;
    }

    /** 向上爬一层目录锚点；返回 null 表示父链结束/已含（原实现的 break 语义）。 */
    private Long climbDirectoryAnchor(Long cur, java.util.Set<Long> expanded) {
        com.aigicrm.module.system.entity.SysMenu m = menuMapper.selectById(cur);
        if (m == null || m.getParentId() == null || m.getParentId() == 0L) return null;
        Long parentId = m.getParentId();
        com.aigicrm.module.system.entity.SysMenu parent = menuMapper.selectById(parentId);
        // 【P0 2026-08-12】只补 menu_type=1 目录行锚点(permission 空, 无 RBAC);
        // menu_type=2/3 父菜单是真实权限载体, 不静默注入, 须用户显式勾选
        if (parent != null && parent.getMenuType() != null && parent.getMenuType() == 1
                && !expanded.add(parentId)) {
            return null; // 目录锚点已含则父链已完整
        }
        return parentId;
    }

    /** 非超管调用者的权限子集校验：提交集内任一权限码调用者不具备即拒绝。 */
    private void assertCallerCanGrant(java.util.Set<Long> expanded) {
        Set<String> callerPerms = SecurityUtils.getCurrentUser() != null
                ? SecurityUtils.getCurrentUser().getPermissions() : Set.of();
        for (Long menuId : expanded) {
            com.aigicrm.module.system.entity.SysMenu m = menuMapper.selectById(menuId);
            if (m != null && m.getPermission() != null && !m.getPermission().isBlank()
                    && !callerPerms.contains(m.getPermission())) {
                throw new BusinessException(403, "无权授予权限: " + m.getPermission());
            }
        }
    }

    private java.util.Set<String> collectIncludedCodes(java.util.Set<Long> expanded) {
        // 【H-1 2026-11-12 外部审计 HIGH 修复】码级收敛: 同一 permission 码在 sys_menu 有多行时
        // (如 customer:view 页面行×2+按钮行), 只提交其中一行=码已授予 → 自动补全所有同码行。
        java.util.Set<String> includedCodes = new java.util.HashSet<>();
        for (Long menuId : expanded) {
            com.aigicrm.module.system.entity.SysMenu m = menuMapper.selectById(menuId);
            if (m != null && m.getPermission() != null && !m.getPermission().isBlank()) {
                includedCodes.add(m.getPermission());
            }
        }
        return includedCodes;
    }

    /** 【P1-3 2026-11-15】adminOnly 码不得授予非 admin 角色(授了也是运行期 403, 属死配置)。 */
    private void assertNoAdminOnlyCodes(Long roleId, java.util.Set<String> includedCodes) {
        if (includedCodes.isEmpty()) return;
        SysRole target = roleMapper.selectById(roleId);
        boolean targetAdmin = target != null && RoleCode.ADMIN.getCode().equals(target.getRoleCode());
        if (targetAdmin) return;
        for (String code : includedCodes) {
            if (PermissionMetadataService.ADMIN_ONLY.contains(code)) {
                throw new BusinessException(400, "ADMIN_ONLY",
                        "权限码 " + code + " 仅系统管理员角色可授予");
            }
        }
    }

    /** 码为原子单位: 提交集中任一码生效 → 补全所有同码菜单行（全有或全无）。 */
    private void expandByCode(java.util.Set<Long> expanded, java.util.Set<String> includedCodes) {
        if (includedCodes.isEmpty()) return;
        // 全量拉取按码过滤(避免 LambdaQueryWrapper 在测试上下文需 TableInfo 预初始化)
        for (com.aigicrm.module.system.entity.SysMenu m : menuMapper.selectList(null)) {
            if (m.getPermission() != null && !m.getPermission().isBlank()
                    && includedCodes.contains(m.getPermission())) {
                expanded.add(m.getId());
            }
        }
    }

    private void insertRoleMenus(Long roleId, java.util.Set<Long> expanded) {
        for (Long menuId : expanded) {
            SysRoleMenu rm = new SysRoleMenu();
            rm.setRoleId(roleId);
            rm.setMenuId(menuId);
            roleMenuMapper.insert(rm);
        }
    }

    private void dualUpsertSlotGrants(Long roleId, java.util.Set<String> includedCodes) {
        // 【P0-5 修复 2026-11-13 方案二】槽码授权双写: 动作轴权威仍在 sys_role_menu(本期不迁移),
        // 但新轨范围解析按 sys_perm_grant——新绑槽码的角色必须即时有授权行(否则切轨后范围恒空)。
        // scope 取 匹配 role_perm_scope → 角色 data_scope → SELF(与回填迁移同优先级)。
        // 【P1-2 四轮修复】无条件调用: includedCodes 为空(取消全部勾选)时全量剪枝幽灵授权。
        com.aigicrm.module.system.entity.SysRole role = roleMapper.selectById(roleId);
        rolePermScopeService.dualUpsertRoleSlotGrants(
                role != null ? role.getRoleCode() : null,
                role != null ? role.getDataScope() : null,
                includedCodes);
    }

    /** 字段/附属码依赖校验：统一规则见 PermissionDependencyRules（2026-11-15） */
    private void pruneOrRejectFieldDependencies(java.util.Set<String> includedCodes,
                                                java.util.Set<Long> expanded,
                                                java.util.Set<String> previousCodes) {
        if (includedCodes.isEmpty()) return;
        java.util.Map<Long, String> codeById = new java.util.HashMap<>();
        for (SysMenu m : menuMapper.selectList(null)) {
            if (m != null && m.getId() != null && m.getPermission() != null) {
                codeById.put(m.getId(), m.getPermission());
            }
        }
        com.aigicrm.common.auth.PermissionDependencyRules.resolve(
                includedCodes, expanded, previousCodes, codeById);
    }

    /** 角色当前绑定的权限码集合（删除前读取，用于字段码依赖判定） */
    private java.util.Set<String> menuCodesOfRole(Long roleId) {
        java.util.Set<String> codes = new java.util.HashSet<>();
        List<SysRoleMenu> rows = roleMenuMapper.selectList(
                new LambdaQueryWrapper<SysRoleMenu>().eq(SysRoleMenu::getRoleId, roleId));
        if (rows == null || rows.isEmpty()) return codes;
        java.util.Set<Long> ids = new java.util.HashSet<>();
        for (SysRoleMenu r : rows) if (r.getMenuId() != null) ids.add(r.getMenuId());
        if (ids.isEmpty()) return codes;
        for (SysMenu m : menuMapper.selectList(null)) {
            if (m != null && m.getId() != null && ids.contains(m.getId())
                    && m.getPermission() != null && !m.getPermission().isBlank()) {
                codes.add(m.getPermission());
            }
        }
        return codes;
    }

    /**
     * 保存角色-组织关联 =「自定义组织」档位用的组织集合（整体替换：先清空，再按 orgIds 重建）。
     *
     * <p>【PERM-SCOPE-DELTA-20261206 R3】集合与角色的兜底档位无关：任何角色都可以有集合，供权限中心里按码选的
     * 「自定义组织」档解析。只有显式带了非空 orgIds 的保存才会走到这里——不带 orgIds 的保存（如角色弹窗只改名称）
     * 不动集合。此前"兜底档位不是自定义组织就清空"的写法，会把权限中心维护好的集合在角色弹窗里改个名字就清掉。</p>
     */
    private void saveRoleOrgs(SysRole role) {
        // 先清空
        roleOrgMapper.deleteByRoleId(role.getId());

        List<Long> orgIds = role.getOrgIds();
        if (orgIds == null || orgIds.isEmpty()) return;

        // 【修复 2026-08-11 P2(c) 组织集团归属校验】orgIds 必须都在当前用户可操作集团内。
        // 此前零校验: 同集团非超管可把其他集团 orgId 挂到本集团 custom 角色 role_org;
        // sys_dept 不在租户白名单 + OrgScopeResolver.collectSubtree 装载子树 → 跨集团数据范围扩大真实生效。
        // create/update/updateOrgs 三入口共享此方法, 此处为唯一收口。
        // 目标角色实际集团: create 已设 groupId; update/updateOrgs 未传时回查库
        Long roleGroup = role.getGroupId();
        if (roleGroup == null && role.getId() != null) {
            SysRole existingRole = roleMapper.selectById(role.getId());
            if (existingRole != null) roleGroup = existingRole.getGroupId();
        }
        validateRoleOrgsGroup(orgIds, roleGroup);

        for (Long orgId : orgIds) {
            SysRoleOrg ro = new SysRoleOrg();
            ro.setRoleId(role.getId());
            ro.setOrgId(orgId);
            ro.setIncludeChildren(1); // 默认含下级，前端可传具体值
            roleOrgMapper.insert(ro);
        }
    }

    /** org→集团归属校验: admin 全集团放行; 非 admin 要求每个 org 有效集团==角色集团且子树不跨集团(fail-closed) */
    private void validateRoleOrgsGroup(List<Long> orgIds, Long roleGroup) {
        if (SecurityUtils.hasAuthority(LIT_SYSTEM_ROLE_GRANT)) {
            return;
        }
        for (Long orgId : orgIds) {
            validateRoleOrg(orgId, roleGroup);
        }
    }

    private void validateRoleOrg(Long orgId, Long roleGroup) {
        // P2(c)-r3: null orgId 直接拒收, 避免写 role_org(org_id=NULL) 脏行
        if (orgId == null) {
            throw new BusinessException("数据范围包含空组织(orgId=null)");
        }
        // 存在性: 查不到(已删除/伪造) → 拒绝
        if (deptMapper.selectById(orgId) == null) {
            throw new BusinessException(403, "无权将不存在的组织纳入数据范围(orgId=" + orgId + ")");
        }
        // 有效集团 = 自身或最近祖先的 group_id(历史未回填多为 NULL); 全空退主集团 1(GroupScopeUtil 同口径)
        Long effective = deptMapper.selectEffectiveGroupId(orgId);
        if (effective == null) effective = GroupScopeUtil.DEFAULT_GROUP_ID;
        // P2(c)-r1: org 有效集团必须与目标角色集团一致(纵深防御)——可访问多集团的高权用户
        // 不得把其他集团 org 挂到本集团角色; 角色集团未知(roleGroup=null)时退回调用者可访问集团校验
        if (roleGroup != null && !effective.equals(roleGroup)) {
            throw new BusinessException(403, "无权将其他集团的组织纳入数据范围(orgId=" + orgId + ")");
        }
        if (!GroupScopeUtil.canAccessGroup(effective)) {
            throw new BusinessException(403, "无权将其他集团的组织纳入数据范围(orgId=" + orgId + ")");
        }
        validateRoleOrgSubtree(orgId, effective);
    }

    private void validateRoleOrgSubtree(Long orgId, Long effective) {
        // include_children=1 固定展开整棵子树: 子树内任何显式归属其他集团的组织 → 拒绝
        // (P2(c) 子树旁路: 锚点 org 同集团但子树含跨集团节点仍会扩大数据范围)
        for (Long g : deptMapper.selectDescendantGroupIds(orgId)) {
            if (g != null && !g.equals(effective)) {
                throw new BusinessException(403, "无权将包含其他集团组织的子树纳入数据范围(orgId=" + orgId + ")");
            }
        }
    }
}
