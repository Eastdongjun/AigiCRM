package com.aigicrm.it;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 【P0 2026-12-09】公海捞取记录在真库上的行为。查询、拼行、统计从控制器原样搬进了 SeaClaimRecordService；
 * 翻页不漏行由 {@link PagedListsStableOrderIT#claimRecordsShowEveryRowSubmittedInTheSameSecond} 钉着，
 * 这里补的是替身验不出来的部分：审批节点按顺序取第一个、关键字过滤后总数怎么算、统计怎么按数据范围收口。
 *
 * <p>期望按口径手写：只列本人提交的捞取申请，按申请时间倒序；客户名 / 申请人 / 审批人任一含关键字就算命中；
 * 四格统计按 (sea, view) 的数据范围收口申请人，「待审批」数的是状态为 reviewing 的申请。</p>
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SeaClaimRecordsIT extends AbstractRealDbIT {

    private static final int TYPE_COMPANY = 1;
    private static final int TYPE_REGION = 2;
    private static final int TYPE_OFFICE = 3;
    private static final LocalDateTime DAY1 = LocalDateTime.of(2026, 9, 1, 10, 0);
    private static final LocalDateTime DAY2 = LocalDateTime.of(2026, 9, 2, 10, 0);
    private static final LocalDateTime DAY3 = LocalDateTime.of(2026, 9, 3, 10, 0);
    private static final String PATH = "/api/sea/claim-records";

    private ItFixtures fx;
    private long office;
    private long steel;
    private long chemical;
    private long me;
    private long colleague;
    private long approver;
    private long approvedWithNodes;
    private long rejectedWithoutNodes;
    private long reviewingWithoutCustomer;
    private long colleaguesApproval;
    private final Map<String, String> tokens = new LinkedHashMap<>();
    /** 造数之前库里已经有的捞取申请（按状态），全公司范围的人会把它们一起数进去 */
    private final Map<String, Long> claimsAlreadyThere = new LinkedHashMap<>();

    @BeforeAll
    void seed() throws Exception {
        fx = newFixtures();
        fx.ensureMainGroup();
        for (String status : List.of("approved", "rejected", "reviewing")) {
            claimsAlreadyThere.put(status, appJdbc.queryForObject(
                    "SELECT COUNT(*) FROM biz_approval WHERE approval_type = 'claim' AND status = ? AND tenant_id = ?",
                    Long.class, status, ItFixtures.GROUP));
        }
        long company = fx.dept("公司", 0, TYPE_COMPANY);
        long region = fx.dept("大区", company, TYPE_REGION);
        office = fx.dept("办事处", region, TYPE_OFFICE);
        long boss = fx.user("上级", office, office, null);
        approver = fx.user("审批人", office, office, null);
        me = fx.user("申请人", office, office, boss);
        colleague = fx.user("别的申请人", office, office, boss);

        steel = customer("甲钢铁", me);
        chemical = customer("乙化工", me);
        long machinery = customer("丙机械", colleague);
        approvedWithNodes = fx.approvalOf(me, steel, "claim", "approved", DAY1);
        fx.approvalNode(approvedWithNodes, approver, 1, "approve", DAY1.plusHours(2));
        fx.approvalNode(approvedWithNodes, boss, 2, "approve", DAY1.plusHours(3));
        rejectedWithoutNodes = fx.approvalOf(me, chemical, "claim", "rejected", DAY2);
        reviewingWithoutCustomer = fx.approvalOf(me, null, "claim", "reviewing", DAY3);
        fx.approvalNode(reviewingWithoutCustomer, approver, 1, null, null);
        colleaguesApproval = fx.approvalOf(colleague, machinery, "claim", "approved", DAY1);
        // 别的类型的申请：不是捞取，不该出现在捞取记录里
        fx.approvalOf(me, steel, "transfer", "approved", DAY1);

        ItFixtures.Role ownClaims = fx.role("只看自己的", "self");
        fx.grantPermission(ownClaims, "sea:view");
        fx.roleScope(ownClaims, "sea", "view", "self", "OWNER");
        fx.grantRole(me, ownClaims);
        fx.grantRole(colleague, ownClaims);
        ItFixtures.Role everyones = fx.role("全公司", "all");
        fx.grantPermission(everyones, "sea:view");
        fx.roleScope(everyones, "sea", "view", "all", "OWNER");
        fx.grantRole(boss, everyones);

        tokens.put("me", login(fx, fx.usernameOf(me)));
        tokens.put("colleague", login(fx, fx.usernameOf(colleague)));
        tokens.put("boss", login(fx, fx.usernameOf(boss)));
    }

    @AfterAll
    void clean() {
        fx.cleanup();
    }

    @Test
    void listsMyClaimsNewestFirstWithCustomerApplicantAndTheFirstApprover() throws Exception {
        String json = getJson(tokens.get("me"), PATH);
        List<Map<String, Object>> rows = rows(json);

        assertEquals(List.of(reviewingWithoutCustomer, rejectedWithoutNodes, approvedWithNodes), ids(json));
        assertEquals(3L, total(json));
        Map<String, Object> reviewing = row(rows, reviewingWithoutCustomer);
        assertEquals("reviewing", reviewing.get("status"));
        assertFalse(reviewing.containsKey("customerName"), "申请没挂客户就没有客户名");
        assertEquals(realNameOf(me), reviewing.get("applicantName"));
        assertEquals(realNameOf(approver), reviewing.get("approverName"));
        Map<String, Object> rejected = row(rows, rejectedWithoutNodes);
        assertEquals("rejected", rejected.get("status"));
        assertEquals(customerName(chemical), rejected.get("customerName"));
        assertFalse(rejected.containsKey("approverName"), "没有审批节点就没有审批人");
        assertFalse(rejected.containsKey("approveTime"), "没有审批节点就没有审批时间");
        Map<String, Object> approved = row(rows, approvedWithNodes);
        assertEquals("approved", approved.get("status"));
        assertEquals(customerName(steel), approved.get("customerName"));
        assertEquals(realNameOf(approver), approved.get("approverName"), "取第一个节点上的审批人，不是最后一个");
        assertNotNull(approved.get("approveTime"));

        assertEquals(Map.of("total", 3L, "approved", 1L, "rejected", 1L, "pending", 1L), stats(json));
    }

    @Test
    void keywordNarrowsToMatchingNamesAndCountsTheMatches() throws Exception {
        String byCustomer = getJson(tokens.get("me"), PATH, params("keyword", "钢铁"));
        assertEquals(List.of(approvedWithNodes), ids(byCustomer));
        assertEquals(1L, total(byCustomer), "带关键字时总数是匹配的条数");

        String byApprover = getJson(tokens.get("me"), PATH, params("keyword", "审批人"));
        assertEquals(List.of(reviewingWithoutCustomer, approvedWithNodes), ids(byApprover),
                "审批人含关键字也算命中");
        assertEquals(2L, total(byApprover));

        String byApplicant = getJson(tokens.get("me"), PATH, params("keyword", "申请人", "size", "2"));
        assertEquals(List.of(reviewingWithoutCustomer, rejectedWithoutNodes), ids(byApplicant), "匹配的条数超过一页时按页给");
        assertEquals(3L, total(byApplicant));

        String nothing = getJson(tokens.get("me"), PATH, params("keyword", "没有这个名字"));
        assertEquals(List.of(), ids(nothing));
        assertEquals(0L, total(nothing));
    }

    @Test
    void statusFilterNarrowsTheList() throws Exception {
        String json = getJson(tokens.get("me"), PATH, params("status", "approved"));

        assertEquals(List.of(approvedWithNodes), ids(json));
        assertEquals(1L, total(json));
    }

    @Test
    void statisticsFollowTheSeaScope() throws Exception {
        String colleagueView = getJson(tokens.get("colleague"), PATH);
        assertEquals(List.of(colleaguesApproval), ids(colleagueView), "只看到自己的申请");
        assertEquals(Map.of("total", 1L, "approved", 1L, "rejected", 0L, "pending", 0L), stats(colleagueView));

        String bossView = getJson(tokens.get("boss"), PATH);
        assertEquals(List.of(), ids(bossView), "上级自己的捞取记录里只有上级自己提交的申请");
        assertEquals(0L, total(bossView));
        assertEquals(Map.of(
                "total", claimsAlreadyThere.get("approved") + claimsAlreadyThere.get("rejected")
                        + claimsAlreadyThere.get("reviewing") + 4L,
                "approved", claimsAlreadyThere.get("approved") + 2L,
                "rejected", claimsAlreadyThere.get("rejected") + 1L,
                "pending", claimsAlreadyThere.get("reviewing") + 1L), stats(bossView), "全公司范围的人把大家的捞取都数进去");
    }

    // ==================== 辅助 ====================

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> rows(String json) {
        return (List<Map<String, Object>>) JsonPath.read(json, "$.data.records");
    }

    private static List<Long> ids(String json) {
        List<Long> ids = new ArrayList<>();
        for (Map<String, Object> row : rows(json)) {
            ids.add(((Number) row.get("id")).longValue());
        }
        return ids;
    }

    private static long total(String json) {
        return ((Number) JsonPath.read(json, "$.data.total")).longValue();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> stats(String json) {
        Map<String, Object> stats = new LinkedHashMap<>();
        ((Map<String, Object>) JsonPath.read(json, "$.data.stats"))
                .forEach((key, value) -> stats.put(key, ((Number) value).longValue()));
        return stats;
    }

    private static Map<String, Object> row(List<Map<String, Object>> rows, long id) {
        return rows.stream().filter(row -> ((Number) row.get("id")).longValue() == id).findFirst()
                .orElseThrow(() -> new AssertionError("记录里没有申请单 " + id));
    }

    private long customer(String name, long owner) {
        return fx.customer(name, owner, office, office, office);
    }

    /** 夹具客户的名字（夹具会自动加上本次运行的前缀） */
    private String customerName(long customerId) {
        return appJdbc.queryForObject("SELECT customer_name FROM biz_customer WHERE id = ?", String.class, customerId);
    }

    private String realNameOf(long userId) {
        return appJdbc.queryForObject("SELECT real_name FROM sys_user WHERE id = ?", String.class, userId);
    }
}
