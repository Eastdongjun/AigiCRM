package com.aigicrm.module.common.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.aigicrm.common.scope.GroupScopeUtil;
import com.aigicrm.common.util.PinyinMatcher;
import com.aigicrm.module.system.entity.SysDept;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.security.SecurityUser;
import com.aigicrm.security.SecurityUtils;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * 统一选人接口。【PERSON-PICKER-DELTA-20261208】
 *
 * <p>口径（变更单第二节）：</p>
 * <ul>
 *   <li><b>候选集只有一种，在服务端定</b>：当前集团的成员里在用、未删除的账号，去掉服务账号，默认不含本人。
 *       不接收前端传来的任何「范围」条件——前端只能说要哪个页签、搜什么、排除谁、含不含本人。</li>
 *   <li><b>搜索</b>：姓名按包含，拼音按前缀（{@link PinyinMatcher}）；账号只对有人员查看权限或是组织管理员的人开放搜索。</li>
 *   <li><b>快捷页签</b>：最近 / 同部门 / 我的下属；哪个是空的由前端按 {@code context} 给的人数决定显示不显示。</li>
 *   <li><b>账号披露</b>：账号只下发给有人员查看权限或是组织管理员的人（沿用 {@code /system/users} 的口径）。</li>
 *   <li><b>回显不退化</b>：按编号回显时，已停用、已删除的人也给姓名，只是标成不可再选；回显同样不出本集团。</li>
 *   <li><b>排序带唯一键</b>（INV-13）：部门排序号、编号；只有「最近」按最近选中时间倒序，编号兜底。</li>
 * </ul>
 *
 * <p>取不到集团归属时一律空结果（fail-closed，与 {@link GroupScopeUtil} 一致）。</p>
 */
@Service
@RequiredArgsConstructor
public class PersonPickerService {

    /** 账号类型：服务账号（监控、冒烟等），不进选人 */
    static final String ACCOUNT_KIND_SERVICE = SysUser.ACCOUNT_KIND_SERVICE;
    /** 一页最多返回这么多 */
    public static final int MAX_PAGE_SIZE = 200;
    /** 回显、排除一次最多带这么多编号，超出的丢掉 */
    public static final int MAX_ID_COUNT = 200;
    /** 「最近」每人留这么多 */
    public static final int RECENT_KEEP = 10;
    /** 一次最多记这么多「最近」 */
    public static final int MAX_RECENT_PER_REQUEST = 50;
    /** 汇报链往下数这么多层（与 OrgScopeResolver.resolveTeam 相同） */
    public static final int TEAM_MAX_DEPTH = 5;
    /** 部门树往下找这么多层就停（防脏数据成环） */
    private static final int MAX_TREE_DEPTH = 32;

    public static final String TAB_ALL = "all";
    public static final String TAB_RECENT = "recent";
    public static final String TAB_DEPT = "dept";
    public static final String TAB_SUB = "sub";
    public static final String TAB_ORG = "org";

    /** 约定的页签 */
    public static final Set<String> TABS = Set.of(TAB_ALL, TAB_RECENT, TAB_DEPT, TAB_SUB, TAB_ORG);

    private final SysUserMapper userMapper;
    private final SysDeptMapper deptMapper;
    private final JdbcTemplate jdbc;

    /** 一个人。username 只在调用者有权限看账号时才有 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Person(long id, String realName, Long deptId, String deptName, String username, boolean selectable) {
    }

    /** 一页 */
    public record Page(List<Person> records, long total, int current, int size, boolean hasMore) {
    }

    /** 打开选人时取一次的东西 */
    public record Context(boolean showUsername, Map<String, Long> counts, List<Map<String, Object>> deptTree) {
    }

    /** 查询条件：全部来自接口参数，已在控制器里归一（编号集合有上限、关键字已截断）。
     *  {@code echo} = 调用方带了 ids 参数要求回显——带了就只做回显，哪怕一个合法编号都没解析出来（返回空，不退回候选列表） */
    public record Query(boolean echo, String tab, Long deptId, String keyword, Set<Long> echoIds, Set<Long> excludeIds,
                        boolean includeSelf, int current, int size) {
    }

    /** 是否给这个人看账号：有人员查看权限，或是组织管理员（与 /system/users 的放行口径一致） */
    static boolean maySeeUsername(SecurityUser user) {
        if (user == null) {
            return false;
        }
        Set<String> permissions = user.getPermissions();
        boolean permitted = permissions != null
                && (permissions.contains("system:user:view") || permissions.contains("system:org:admin"));
        return permitted || user.isOrgAdmin();
    }

    // ------------------------------------------------------------------ 对外的三个入口

    /** 打开选人时调一次：要不要显示账号、三个快捷页签各有几个人、组织树 */
    public Context context(boolean includeSelf, Set<Long> excludeIds) {
        SecurityUser me = SecurityUtils.getCurrentUser();
        if (me == null) {
            // 没有登录态（正常请求走不到这里）：一律空结果
            return new Context(false, emptyCounts(), List.of());
        }
        Scope scope = openScope(me);
        boolean showUsername = maySeeUsername(me);
        if (scope == null) {
            return new Context(showUsername, emptyCounts(), List.of());
        }
        List<SysUser> candidates = scope.candidates(includeSelf, excludeIds);
        Long myDept = me.getDeptId();
        Map<String, Long> counts = new HashMap<>();
        counts.put(TAB_RECENT, countOf(candidates, scope.recentIds()));
        counts.put(TAB_DEPT, myDept == null ? 0L
                : candidates.stream().filter(u -> myDept.equals(u.getDeptId())).count());
        counts.put(TAB_SUB, countOf(candidates, subordinatesOf(me.getUserId())));
        return new Context(showUsername, counts, scope.deptTree());
    }

    /** 候选列表与搜索 */
    public Page users(Query query) {
        SecurityUser me = SecurityUtils.getCurrentUser();
        boolean showUsername = maySeeUsername(me);
        int current = Math.max(1, query.current());
        int size = Math.max(1, Math.min(MAX_PAGE_SIZE, query.size()));
        if (me == null) {
            // 没有登录态（正常请求走不到这里）：一律空结果
            return new Page(List.of(), 0, current, size, false);
        }

        if (query.echo()) {
            // 回显：不看状态，但不出本集团；能不能再选由 selectable 说明。没解析出合法编号就是空结果
            List<Person> echoed = echo(query.echoIds(), me, showUsername,
                    selectableFor(me, query.includeSelf(), query.excludeIds()));
            return new Page(echoed, echoed.size(), current, size, false);
        }

        Scope scope = openScope(me);
        if (scope == null || !TABS.contains(query.tab())) {
            return new Page(List.of(), 0, current, size, false);
        }
        List<SysUser> candidates = scope.candidates(query.includeSelf(), query.excludeIds());

        // 页签
        List<SysUser> inTab;
        if (TAB_RECENT.equals(query.tab())) {
            inTab = scope.inRecentOrder(candidates);
        } else if (TAB_DEPT.equals(query.tab())) {
            Long myDept = me.getDeptId();
            inTab = myDept == null ? List.of()
                    : candidates.stream().filter(u -> myDept.equals(u.getDeptId())).toList();
        } else if (TAB_SUB.equals(query.tab())) {
            Set<Long> subs = subordinatesOf(me.getUserId());
            inTab = candidates.stream().filter(u -> subs.contains(u.getId())).toList();
        } else if (TAB_ORG.equals(query.tab())) {
            Set<Long> subtree = scope.subtreeOf(query.deptId());
            inTab = candidates.stream().filter(u -> subtree.contains(u.getDeptId())).toList();
        } else {
            inTab = candidates;
        }

        // 搜索
        String keyword = PinyinMatcher.normalizeKeyword(query.keyword());
        List<SysUser> hit = keyword.isEmpty() ? inTab
                : inTab.stream().filter(u -> matchesKeyword(u, keyword, showUsername)).toList();

        // 排序：「最近」保持最近在前的顺序，其余按部门排序号、编号
        if (!TAB_RECENT.equals(query.tab())) {
            hit = scope.sortByDeptThenId(hit);
        }

        int from = (int) Math.min((long) (current - 1) * size, hit.size());
        int to = Math.min(from + size, hit.size());
        List<Person> records = hit.subList(from, to).stream()
                .map(u -> toPerson(u, scope.deptNameOf(u.getDeptId()), showUsername, true))
                .toList();
        return new Page(records, hit.size(), current, size, to < hit.size());
    }

    /** 记「最近」：只记当前登录人自己选的，只记还在候选集里的人。返回实际记下的人数 */
    @Transactional
    public int recordRecent(List<Long> pickedIds) {
        SecurityUser me = SecurityUtils.getCurrentUser();
        Scope scope = openScope(me);
        if (scope == null || pickedIds == null || pickedIds.isEmpty()) {
            return 0;
        }
        Set<Long> candidates = scope.candidates(false, Set.of()).stream()
                .map(SysUser::getId).collect(Collectors.toSet());
        List<Long> toRecord = pickedIds.stream()
                .filter(Objects::nonNull)
                .filter(candidates::contains)
                .distinct()
                .limit(MAX_RECENT_PER_REQUEST)
                .toList();
        if (toRecord.isEmpty()) {
            return 0;
        }
        for (Long picked : toRecord) {
            // 先删再插，不写「有则更新」：重新选一次要排到最前，而 picked_at 只精确到秒，同一秒里分不出先后，
            // 靠新行的编号最大来保证顺序（ORDER BY picked_at DESC, id DESC）
            jdbc.update("DELETE FROM sys_user_pick_recent WHERE user_id = ? AND picked_user_id = ?", me.getUserId(), picked);
            jdbc.update("INSERT INTO sys_user_pick_recent (user_id, picked_user_id, picked_at) VALUES (?, ?, NOW())",
                    me.getUserId(), picked);
        }
        // 每人只留最近的一批：按「最近选中时间倒序、编号倒序」留下前几条，其余删掉
        jdbc.update("DELETE FROM sys_user_pick_recent WHERE user_id = ? AND id NOT IN "
                        + "(SELECT id FROM (SELECT id FROM sys_user_pick_recent WHERE user_id = ? "
                        + "ORDER BY picked_at DESC, id DESC LIMIT ?) keep)",
                me.getUserId(), me.getUserId(), RECENT_KEEP);
        return toRecord.size();
    }

    // ------------------------------------------------------------------ 内部

    /** 一次请求的「可见范围」：当前集团的成员、候选集、部门 */
    private final class Scope {
        private final SecurityUser me;
        private final List<Long> members;
        private final Map<Long, SysDept> deptsById;

        private Scope(SecurityUser me, List<Long> members, List<SysDept> depts) {
            this.me = me;
            this.members = members;
            this.deptsById = new HashMap<>();
            for (SysDept d : depts) {
                deptsById.put(d.getId(), d);
            }
        }

        /** 候选集：集团成员里在用、未删除、不是服务账号的；默认去掉本人；再扣掉要排除的 */
        private List<SysUser> candidates(boolean includeSelf, Set<Long> excludeIds) {
            if (members.isEmpty()) {
                return List.of();
            }
            Set<Long> excluded = excludeIds == null ? Set.of() : excludeIds;
            return userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                            .select(SysUser::getId, SysUser::getRealName, SysUser::getUsername, SysUser::getDeptId)
                            .in(SysUser::getId, members)
                            .eq(SysUser::getStatus, 1)
                            .and(w -> w.isNull(SysUser::getAccountKind).or().ne(SysUser::getAccountKind, ACCOUNT_KIND_SERVICE))
                            .orderByAsc(SysUser::getId))
                    .stream()
                    .filter(u -> includeSelf || !u.getId().equals(me.getUserId()))
                    .filter(u -> !excluded.contains(u.getId()))
                    .toList();
        }

        /** 「最近」页签：按最近选中的顺序 */
        private List<SysUser> inRecentOrder(List<SysUser> candidates) {
            Map<Long, SysUser> byId = candidates.stream().collect(Collectors.toMap(SysUser::getId, u -> u));
            List<SysUser> out = new ArrayList<>();
            for (Long id : recentIds()) {
                SysUser u = byId.get(id);
                if (u != null) {
                    out.add(u);
                }
            }
            return out;
        }

        /** 我最近选过的人（最近在前） */
        private List<Long> recentIds() {
            return jdbc.queryForList(
                    "SELECT picked_user_id FROM sys_user_pick_recent WHERE user_id = ? "
                            + "ORDER BY picked_at DESC, id DESC LIMIT ?",
                    Long.class, me.getUserId(), RECENT_KEEP);
        }

        private List<SysUser> sortByDeptThenId(List<SysUser> users) {
            return users.stream()
                    .sorted(Comparator
                            .comparing((SysUser u) -> deptSortOf(u.getDeptId()))
                            .thenComparing(SysUser::getId))
                    .toList();
        }

        private int deptSortOf(Long deptId) {
            SysDept d = deptId == null ? null : deptsById.get(deptId);
            return d == null || d.getSortOrder() == null ? Integer.MAX_VALUE : d.getSortOrder();
        }

        private String deptNameOf(Long deptId) {
            SysDept d = deptId == null ? null : deptsById.get(deptId);
            return d == null ? null : d.getDeptName();
        }

        /** 某个部门连同它的全部下级（不在本集团的部门 → 空集） */
        private Set<Long> subtreeOf(Long rootId) {
            Set<Long> out = new LinkedHashSet<>();
            if (rootId == null || !deptsById.containsKey(rootId)) {
                return out;
            }
            out.add(rootId);
            Map<Long, List<Long>> children = childrenByParent();
            List<Long> level = List.of(rootId);
            for (int depth = 0; depth < MAX_TREE_DEPTH && !level.isEmpty(); depth++) {
                level = addChildren(children, level, out);
            }
            return out;
        }

        /** 上级编号 → 直接下级 */
        private Map<Long, List<Long>> childrenByParent() {
            Map<Long, List<Long>> children = new HashMap<>();
            for (SysDept d : deptsById.values()) {
                if (d.getParentId() != null) {
                    children.computeIfAbsent(d.getParentId(), k -> new ArrayList<>()).add(d.getId());
                }
            }
            return children;
        }

        /** 把这一层的下级加进结果集，返回其中新出现的（作为下一层） */
        private static List<Long> addChildren(Map<Long, List<Long>> children, List<Long> level, Set<Long> out) {
            List<Long> next = new ArrayList<>();
            for (Long id : level) {
                for (Long child : children.getOrDefault(id, List.of())) {
                    if (out.add(child)) {
                        next.add(child);
                    }
                }
            }
            return next;
        }

        /** 组织树：本集团启用的部门，只给编号、上级、名称（不带负责人等别的东西） */
        private List<Map<String, Object>> deptTree() {
            Map<Long, List<Map<String, Object>>> childrenOf = new HashMap<>();
            List<Map<String, Object>> roots = new ArrayList<>();
            List<SysDept> enabled = deptsById.values().stream()
                    .filter(d -> d.getStatus() != null && d.getStatus() == 1)
                    .sorted(Comparator.comparing((SysDept d) -> d.getSortOrder() == null ? Integer.MAX_VALUE : d.getSortOrder())
                            .thenComparing(SysDept::getId))
                    .toList();
            Map<Long, Map<String, Object>> nodes = new HashMap<>();
            for (SysDept d : enabled) {
                Map<String, Object> node = new HashMap<>();
                node.put("id", d.getId());
                node.put("parentId", d.getParentId());
                node.put("name", d.getDeptName());
                nodes.put(d.getId(), node);
            }
            for (SysDept d : enabled) {
                Map<String, Object> node = nodes.get(d.getId());
                Map<Long, Map<String, Object>> finalNodes = nodes;
                Map<String, Object> parent = d.getParentId() == null ? null : finalNodes.get(d.getParentId());
                if (parent == null) {
                    // 上级不在树里（没有上级，或上级已停用）：提到顶层
                    roots.add(node);
                } else {
                    childrenOf.computeIfAbsent((Long) parent.get("id"), k -> new ArrayList<>()).add(node);
                }
            }
            for (Map.Entry<Long, List<Map<String, Object>>> e : childrenOf.entrySet()) {
                nodes.get(e.getKey()).put("children", e.getValue());
            }
            return roots;
        }
    }

    /** 打开可见范围：取不到集团归属 → null（一律空结果） */
    private Scope openScope(SecurityUser me) {
        if (me == null || me.getUserId() == null) {
            return null;
        }
        Long groupId = GroupScopeUtil.currentGroupOrNull();
        if (groupId == null) {
            return null;
        }
        List<Long> members = GroupScopeUtil.userIdsInGroup(jdbc, groupId);
        if (members.isEmpty()) {
            return null;
        }
        List<SysDept> depts = deptMapper.selectList(new LambdaQueryWrapper<SysDept>()
                .select(SysDept::getId, SysDept::getParentId, SysDept::getDeptName, SysDept::getSortOrder, SysDept::getStatus)
                .eq(SysDept::getGroupId, groupId));
        return new Scope(me, members, depts);
    }

    /** 回显：按编号取人，不出本集团；停用的、已删除的也给姓名，标成不可再选 */
    private List<Person> echo(Set<Long> ids, SecurityUser me, boolean showUsername, Predicate<SysUser> selectable) {
        Long groupId = GroupScopeUtil.currentGroupOrNull();
        if (me == null || groupId == null || ids == null || ids.isEmpty()) {
            return List.of();
        }
        Set<Long> members = new LinkedHashSet<>(GroupScopeUtil.userIdsInGroup(jdbc, groupId));
        List<Long> wanted = ids.stream().filter(Objects::nonNull).filter(members::contains)
                .limit(MAX_ID_COUNT).toList();
        if (wanted.isEmpty()) {
            return List.of();
        }
        // 原生 SQL：已软删除的人也要能回显出姓名，所以不走带逻辑删除的通用查询
        String sql = "SELECT u.id, u.real_name, u.username, u.dept_id, u.status, u.deleted, u.account_kind "
                + "FROM sys_user u WHERE u.id IN (" + String.join(",", Collections.nCopies(wanted.size(), "?")) + ")";
        Map<Long, SysDept> depts = deptMapper.selectList(new LambdaQueryWrapper<SysDept>()
                        .select(SysDept::getId, SysDept::getDeptName, SysDept::getGroupId)
                        .eq(SysDept::getGroupId, groupId))
                .stream().collect(Collectors.toMap(SysDept::getId, d -> d, (a, b) -> a));
        List<SysUser> rows = jdbc.query(sql, (rs, i) -> fromEchoRow(rs), wanted.toArray());
        Map<Long, SysUser> byId = rows.stream().collect(Collectors.toMap(SysUser::getId, u -> u, (a, b) -> a));
        // 按传进来的顺序回显
        List<Person> out = new ArrayList<>();
        for (Long id : wanted) {
            SysUser u = byId.get(id);
            if (u == null) {
                continue;
            }
            SysDept d = u.getDeptId() == null ? null : depts.get(u.getDeptId());
            out.add(toPerson(u, d == null ? null : d.getDeptName(), showUsername, selectable.test(u)));
        }
        return out;
    }

    private SysUser fromEchoRow(ResultSet rs) throws SQLException {
        SysUser u = new SysUser();
        u.setId(rs.getLong("id"));
        u.setRealName(rs.getString("real_name"));
        u.setUsername(rs.getString("username"));
        long deptId = rs.getLong("dept_id");
        u.setDeptId(rs.wasNull() ? null : deptId);
        u.setStatus((Integer) rs.getObject("status"));
        u.setDeleted((Integer) rs.getObject("deleted"));
        u.setAccountKind(rs.getString("account_kind"));
        return u;
    }

    /** 这个人现在还能不能被选：在用、未删除、不是服务账号、不是本人（除非允许）、不在排除名单里 */
    private Predicate<SysUser> selectableFor(SecurityUser me, boolean includeSelf, Set<Long> excludeIds) {
        Set<Long> excluded = excludeIds == null ? Set.of() : excludeIds;
        return u -> u.getStatus() != null && u.getStatus() == 1
                && (u.getDeleted() == null || u.getDeleted() == 0)
                && !ACCOUNT_KIND_SERVICE.equals(u.getAccountKind())
                && (includeSelf || !u.getId().equals(me.getUserId()))
                && !excluded.contains(u.getId());
    }

    private static Person toPerson(SysUser u, String deptName, boolean showUsername, boolean selectable) {
        return new Person(u.getId(), u.getRealName(), u.getDeptId(), deptName, showUsername ? u.getUsername() : null, selectable);
    }

    /** 姓名按包含、拼音按前缀；有权限看账号的人还能按账号搜 */
    static boolean matchesKeyword(SysUser u, String keyword, boolean showUsername) {
        if (PinyinMatcher.matches(u.getRealName(), keyword)) {
            return true;
        }
        return showUsername && u.getUsername() != null && u.getUsername().toLowerCase().contains(keyword);
    }

    /** 我的下属：汇报链上最多 TEAM_MAX_DEPTH 层，只算在用、未删除的 */
    private Set<Long> subordinatesOf(Long userId) {
        Set<Long> result = new LinkedHashSet<>();
        List<Long> level = List.of(userId);
        for (int depth = 0; depth < TEAM_MAX_DEPTH && !level.isEmpty(); depth++) {
            List<Long> subs = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                            .select(SysUser::getId)
                            .in(SysUser::getManagerId, level)
                            .eq(SysUser::getStatus, 1))
                    .stream().map(SysUser::getId).toList();
            level = subs.stream().filter(result::add).toList();
        }
        return result;
    }

    private static long countOf(List<SysUser> candidates, Set<Long> ids) {
        return candidates.stream().filter(u -> ids.contains(u.getId())).count();
    }

    private static long countOf(List<SysUser> candidates, List<Long> ids) {
        return countOf(candidates, new LinkedHashSet<>(ids));
    }

    private static Map<String, Long> emptyCounts() {
        Map<String, Long> counts = new HashMap<>();
        counts.put(TAB_RECENT, 0L);
        counts.put(TAB_DEPT, 0L);
        counts.put(TAB_SUB, 0L);
        return counts;
    }
}
