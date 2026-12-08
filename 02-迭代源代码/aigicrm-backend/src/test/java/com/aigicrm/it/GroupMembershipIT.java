package com.aigicrm.it;

import com.aigicrm.common.scope.GroupScopeUtil;
import com.aigicrm.module.common.service.ScopeService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 【QUALITY-BASE-DELTA-20261208 S2】集团成员口径，在真库上验。
 *
 * <p>「谁属于哪个集团」有两条路必须给出同一个答案：</p>
 * <ul>
 *   <li>选人下拉、统计、提醒这些地方用的 {@code GroupScopeUtil.userIdsInGroup}（一段原生 SQL）；</li>
 *   <li>登录时的集团推导（{@code AuthService.resolveGroupIds}，一条一条查出来再算）。</li>
 * </ul>
 *
 * <p>口径：启用的岗位能推出集团，就用岗位的；一个都推不出，才回退本人所在部门。</p>
 *
 * <p>成员查询<b>不看账号状态</b>（停用、已删除的账号只要组织关系还在，仍是成员）——它回答的是「哪些人的数据属于本集团」。
 *  「只能选在用账号」由选人接口自己过滤。这两条各有用例钉着。</p>
 *
 * <p>此前只有一份 H2（MySQL 兼容模式）上的用例；这里换成真登录 + 真 MySQL——SQL 在两种库上的行为、
 * 登录链路真正装载的东西，都只有真库能证明。</p>
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class GroupMembershipIT extends AbstractRealDbIT {

    private static final int TYPE_DEPT = 4;

    private ItFixtures fx;
    private long group2;
    private long deptOfGroup1;
    private long deptOfGroup2;
    private long deptWithoutGroup;
    private long userWithoutPosition;
    private long userWithPositionInGroup2;
    private long userWithPositionWithoutOrg;
    private long userWithDisabledPosition;
    private long userOfGroup2;
    private long userWithoutGroup;
    private long userWithoutDept;
    private long userActive;
    private long userDisabled;
    private long userDeleted;
    private long customerOfActive;
    private long customerOfDisabled;
    private String logModule;
    private String allScopeToken;

    @BeforeAll
    void seed() throws Exception {
        fx = newFixtures();
        fx.ensureMainGroup();
        group2 = fx.group("第二集团");
        deptOfGroup1 = fx.dept("集团一部门", 0, TYPE_DEPT);
        deptOfGroup2 = fx.dept("集团二部门", 0, TYPE_DEPT, group2);
        deptWithoutGroup = fx.dept("无集团部门", 0, TYPE_DEPT, null);

        long positionInGroup2 = fx.position("挂在集团二", deptOfGroup2);
        long positionWithoutOrg = fx.position("没挂组织", null);
        long positionDisabled = fx.position("已停用-挂在集团二", deptOfGroup2);
        fx.disablePosition(positionDisabled);

        userWithoutPosition = fx.user("无岗位", deptOfGroup1, null, null);
        userWithPositionInGroup2 = fx.user("岗位在集团二", deptOfGroup1, null, null);
        fx.assignPosition(userWithPositionInGroup2, positionInGroup2);
        userWithPositionWithoutOrg = fx.user("岗位没挂组织", deptOfGroup1, null, null);
        fx.assignPosition(userWithPositionWithoutOrg, positionWithoutOrg);
        userWithDisabledPosition = fx.user("岗位已停用", deptOfGroup1, null, null);
        fx.assignPosition(userWithDisabledPosition, positionDisabled);
        userOfGroup2 = fx.user("集团二的人", deptOfGroup2, null, null);
        userWithoutGroup = fx.user("部门没有集团", deptWithoutGroup, null, null);
        userWithoutDept = fx.user("没有部门", null, null, null);

        // ---- 「成员 = 归属」那两条用例：一个在用、一个停用、一个已删除的账号，各有一个客户、一条操作日志 ----
        userActive = fx.user("在用", deptOfGroup1, null, null);
        userDisabled = fx.user("已停用", deptOfGroup1, null, null);
        fx.disableUser(userDisabled);
        userDeleted = fx.user("已删除", deptOfGroup1, null, null);
        fx.softDeleteUser(userDeleted);
        customerOfActive = fx.customer("在用账号的客户", userActive, deptOfGroup1, null, null);
        customerOfDisabled = fx.customer("停用账号的客户", userDisabled, deptOfGroup1, null, null);
        logModule = "IT夹具-" + fx.tag();
        fx.logRow(userActive, fx.usernameOf(userActive), logModule, "IT夹具-在用", LocalDateTime.of(2026, 3, 2, 9, 0, 0));
        fx.logRow(userDisabled, fx.usernameOf(userDisabled), logModule, "IT夹具-停用", LocalDateTime.of(2026, 3, 2, 9, 0, 1));
        ItFixtures.Role allRole = fx.role("全公司", "all");
        fx.grantPermission(allRole, "customer:view");
        fx.grantPermission(allRole, "system:log:view");
        long viewer = fx.user("视角-全公司", deptOfGroup1, null, null);
        fx.grantRole(viewer, allRole);
        allScopeToken = login(fx, fx.usernameOf(viewer));
    }

    @AfterAll
    void clean() {
        fx.cleanup();
    }

    /** 【口径 QUALITY-BASE-DELTA-20261208 S2-F2】成员 = 归属，不看账号状态：停用的、已删除的账号只要组织关系还在，仍是集团成员。
     *  离职人员的客户、日志要留在集团的可见范围里，所以这条查询不能按状态过滤 */
    @Test
    void disabledAndDeletedAccountsAreStillMembers() {
        Set<Long> inGroup1 = Set.copyOf(GroupScopeUtil.userIdsInGroup(appJdbc, ItFixtures.GROUP));
        assertTrue(inGroup1.contains(userActive), "在用的账号是集团成员");
        assertTrue(inGroup1.contains(userDisabled), "停用的账号仍是集团成员");
        assertTrue(inGroup1.contains(userDeleted), "已删除的账号仍是集团成员");
    }

    /** 同一个停用账号的两面。把「在用」写进成员查询的后果（2026-12-08 变异实测）：全公司范围的同事就查不到停用账号写的操作日志——
     *  操作日志表没有租户列，非管理员的「全部」要靠成员集合收口。客户那一条与成员查询无关（客户表按租户隔离，「全部」不收口），
     *  一并钉着：人一停用，名下的客户不该从同事的列表里消失。选人下拉则不该出现停用的账号——
     *  「只能选在用账号」是选人接口自己做的过滤，不在成员查询里 */
    @Test
    void dataScopeKeepsADisabledAccountsWorkWhilePickersLeaveTheAccountOut() throws Exception {
        Set<Long> visible = visibleCustomerIds(allScopeToken);
        assertTrue(visible.contains(customerOfActive), "在用账号的客户应在可见范围内");
        assertTrue(visible.contains(customerOfDisabled), "停用账号的客户仍应在集团同事的可见范围内（否则人一停用，客户就从列表里消失）");

        Set<Long> logAuthors = longSet(getJson(allScopeToken, "/api/system/logs", params("module", logModule, "size", "50")),
                "$.data.records[*].userId");
        assertEquals(Set.of(userActive, userDisabled), logAuthors, "操作日志：停用账号写的日志仍应查得到");

        Set<Long> pickable = longSet(getJson(allScopeToken, "/api/customer/users/simple"), "$.data[*].id");
        assertTrue(pickable.contains(userActive), "选人下拉应有在用的账号");
        assertFalse(pickable.contains(userDisabled), "选人下拉不应出现停用的账号");
        assertFalse(pickable.contains(userDeleted), "选人下拉不应出现已删除的账号");
    }

    @Test
    void membershipFollowsEnabledPositionThenOwnDept() {
        Set<Long> inGroup1 = Set.copyOf(GroupScopeUtil.userIdsInGroup(appJdbc, ItFixtures.GROUP));
        assertTrue(inGroup1.contains(userWithoutPosition), "部门在集团一、没有岗位 → 属于集团一");
        assertTrue(inGroup1.contains(userWithPositionWithoutOrg), "岗位推不出集团 → 回退本人部门 → 集团一");
        assertTrue(inGroup1.contains(userWithDisabledPosition), "岗位已停用不算数 → 回退本人部门 → 集团一");
        assertFalse(inGroup1.contains(userWithPositionInGroup2), "岗位在集团二 → 不再按本人部门算");
        assertFalse(inGroup1.contains(userOfGroup2), "集团二的人不属于集团一");
        assertFalse(inGroup1.contains(userWithoutGroup), "部门没有集团 → 不属于任何集团");
        assertFalse(inGroup1.contains(userWithoutDept), "没有部门 → 不属于任何集团");

        Set<Long> inGroup2 = Set.copyOf(GroupScopeUtil.userIdsInGroup(appJdbc, group2));
        assertTrue(inGroup2.contains(userWithPositionInGroup2), "岗位在集团二 → 属于集团二（本人部门在集团一也一样）");
        assertTrue(inGroup2.contains(userOfGroup2), "部门在集团二 → 属于集团二");
        assertFalse(inGroup2.contains(userWithDisabledPosition), "已停用的岗位推不出集团二");
        assertFalse(inGroup2.contains(userWithoutPosition));
        assertFalse(inGroup2.contains(userWithoutGroup));
    }

    @Test
    void scopeServiceDelegatesToTheSameQuery() {
        ScopeService scopeService = applicationContext.getBean(ScopeService.class);
        for (long group : new long[]{ItFixtures.GROUP, group2}) {
            assertEquals(Set.copyOf(GroupScopeUtil.userIdsInGroup(appJdbc, group)),
                    Set.copyOf(scopeService.userIdsInGroup(group)), "选人接口用的成员集合应与上面的查询一致");
        }
    }

    @Test
    void realLoginDerivesTheSameGroups() throws Exception {
        Map<Long, Set<Long>> expected = new LinkedHashMap<>();
        expected.put(userWithoutPosition, Set.of(ItFixtures.GROUP));
        expected.put(userWithPositionInGroup2, Set.of(group2));
        expected.put(userWithPositionWithoutOrg, Set.of(ItFixtures.GROUP));
        expected.put(userWithDisabledPosition, Set.of(ItFixtures.GROUP));
        expected.put(userOfGroup2, Set.of(group2));
        expected.put(userWithoutGroup, Set.of());
        expected.put(userWithoutDept, Set.of());

        List<String> mismatches = new ArrayList<>();
        for (Map.Entry<Long, Set<Long>> entry : expected.entrySet()) {
            String json = loginResponse(fx, fx.usernameOf(entry.getKey()));
            Set<Long> groupIds = longSet(json, "$.data.groupIds[*]");
            if (!groupIds.equals(entry.getValue())) {
                mismatches.add("账号 " + fx.usernameOf(entry.getKey()) + " 登录推出的集团是 " + groupIds
                        + "，按成员查询应是 " + entry.getValue());
            }
            Object currentGroupId = com.jayway.jsonpath.JsonPath.read(json, "$.data.currentGroupId");
            Long expectedCurrent = entry.getValue().isEmpty() ? null : entry.getValue().iterator().next();
            Long actualCurrent = currentGroupId == null ? null : ((Number) currentGroupId).longValue();
            if (!java.util.Objects.equals(expectedCurrent, actualCurrent)) {
                mismatches.add("账号 " + fx.usernameOf(entry.getKey()) + " 的当前集团是 " + actualCurrent
                        + "，应是 " + expectedCurrent);
            }
        }
        assertTrue(mismatches.isEmpty(), () -> "登录推导的集团与成员查询不一致：\n" + String.join("\n", mismatches));
    }
}
