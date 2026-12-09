package com.aigicrm.it;

import com.aigicrm.module.customer.mapper.BizCustomerMapper;
import com.aigicrm.module.incentive.mapper.BizIncentiveRecordMapper;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 【P0 2026-12-09】激励统计表在真库上的口径，与它读库的范围。
 *
 * <p>统计表只算「当前登录人看得见的客户」上的记录：在用（不在公海、没归档、没删除），并且没有负责人、
 * 或者负责人在可见人员里。可见客户原来是把全部在用客户整行读进内存再逐个判断；现在让数据库先筛、
 * 只取编号与负责人两列。期望值按这条口径手写，不照着实现再算一遍。</p>
 *
 * <p>夹具里特意放了几种不该算进来的：在公海的、已归档的、已删除的客户，没挂客户的记录，进了回收站的记录。
 * 「不该算进来」只对范围被收口的人成立；范围不收口的人（全公司）看统计表时不按客户筛，这是既有口径，原样钉住。</p>
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class IncentiveCategoryStatsIT extends AbstractRealDbIT {

    private static final int TYPE_COMPANY = 1;
    private static final int TYPE_REGION = 2;
    private static final int TYPE_OFFICE = 3;
    private static final String PERIOD = "2026-09";
    private static final String EARLIER_PERIOD = "2026-08";
    private static final String MODULE = "incentive";
    private static final String ACTION = "stats_view";
    private static final String OWNER = "OWNER";
    private static final String PATH = "/api/incentive/category-stats";
    private static final String ME = "本人";
    private static final String COLLEAGUE = "同事";
    private static final String WIDE = "全公司";

    /** 一张统计表：各分类的一行（文件数 / 总学分 / 期初 / 期中 / 期末）与合计 */
    private record Table(Map<Long, Line> byCategory, Line total) {
    }

    private record Line(int files, int score, int pre, int mid, int post) {
    }

    private ItFixtures fx;
    private long region;
    private long office;
    private long categoryOne;
    private long categoryTwo;
    private final Map<String, String> tokens = new LinkedHashMap<>();
    private SqlLogProbe sql;

    @BeforeAll
    void seed() throws Exception {
        fx = newFixtures();
        fx.ensureMainGroup();
        long company = fx.dept("公司", 0, TYPE_COMPANY);
        region = fx.dept("大区", company, TYPE_REGION);
        office = fx.dept("办事处", region, TYPE_OFFICE);
        long me = fx.user(ME, office, office, null);
        long colleague = fx.user(COLLEAGUE, office, office, null);
        long wide = fx.user(WIDE, office, office, null);

        long mine = customer("我负责的", me);
        long theirs = customer("同事负责的", colleague);
        long unowned = customer("没有负责人的", me);
        fx.unownCustomer(unowned);
        long inSea = customer("在公海的", me);
        fx.setCustomerStatus(inSea, "sea");
        long archived = customer("已归档的", me);
        fx.setCustomerStatus(archived, "archived");
        long removed = customer("已删除的", me);
        fx.softDeleteCustomer(removed);
        long earlierPeriod = customer("只有更早周期的记录的", me);
        long unownedInSea = customer("在公海且没有负责人的", me);
        fx.unownCustomer(unownedInSea);
        fx.setCustomerStatus(unownedInSea, "sea");
        long theirsArchived = customer("同事的已归档客户", colleague);
        fx.setCustomerStatus(theirsArchived, "archived");

        categoryOne = fx.incentiveCategory("分类一");
        categoryTwo = fx.incentiveCategory("分类二");

        incentiveRow(me, categoryOne, mine, PERIOD, 5, null, "[1]", null, null, null);
        incentiveRow(colleague, categoryTwo, theirs, PERIOD, 7, null, null, "[2]", null, null);
        incentiveRow(me, categoryOne, unowned, PERIOD, 3, null, null, null, "[3]", null);
        incentiveRow(me, categoryTwo, inSea, PERIOD, 2, null, null, null, null, "[4]");
        incentiveRow(me, categoryOne, archived, PERIOD, 11, null, "[5]", null, null, null);
        incentiveRow(me, categoryOne, removed, PERIOD, 13, null, "[6]", null, null, null);
        incentiveRow(me, categoryOne, mine, EARLIER_PERIOD, 4, null, "[7]", null, null, null);
        incentiveRow(me, categoryOne, null, PERIOD, 6, null, "[8]", null, null, null);
        incentiveRow(me, categoryOne, mine, PERIOD, 9);
        incentiveRow(colleague, categoryTwo, unowned, PERIOD, 8, null, null, "[9]", null, null);
        incentiveRow(me, categoryTwo, mine, PERIOD, 1, "10,11", null, null, null, null);
        long recycled = incentiveRow(me, categoryOne, earlierPeriod, PERIOD, 5, null, "[12]", null, null, null);
        fx.softDeleteIncentiveRecord(recycled);
        incentiveRow(colleague, categoryOne, unownedInSea, PERIOD, 3, null, "[13]", null, null, null);
        incentiveRow(me, categoryOne, theirsArchived, PERIOD, 3, null, "[14]", null, null, null);
        incentiveRow(me, categoryTwo, mine, PERIOD, 2, null, "[15]", "[16]", "[17]", "[18]");

        ItFixtures.Role ownOnly = fx.role("只看自己负责的和没有负责人的", "self");
        fx.grantPermission(ownOnly, "incentive:stats:view");
        fx.roleScope(ownOnly, MODULE, ACTION, "self", OWNER);
        fx.grantRole(me, ownOnly);
        fx.grantRole(colleague, ownOnly);
        ItFixtures.Role wholeCompany = fx.role("全公司", "all");
        fx.grantPermission(wholeCompany, "incentive:stats:view");
        fx.roleScope(wholeCompany, MODULE, ACTION, "all", OWNER);
        fx.grantRole(wide, wholeCompany);

        // 角色与档位都在登录时装载，所以最后再登录
        tokens.put(ME, login(fx, fx.usernameOf(me)));
        tokens.put(COLLEAGUE, login(fx, fx.usernameOf(colleague)));
        tokens.put(WIDE, login(fx, fx.usernameOf(wide)));
        sql = SqlLogProbe.listenTo(BizCustomerMapper.class, BizIncentiveRecordMapper.class);
    }

    @AfterAll
    void clean() {
        sql.close();
        fx.cleanup();
    }

    @Test
    void aSalespersonCountsOwnAndUnownedCustomersOnly() throws Exception {
        Table expected = new Table(Map.of(
                categoryOne, new Line(2, 8, 1, 0, 1),
                categoryTwo, new Line(3, 11, 1, 2, 1)),
                new Line(5, 19, 2, 2, 2));

        assertEquals(expected, stats(ME, PERIOD));
    }

    @Test
    void theColleagueCountsTheirsAndTheSameUnownedCustomers() throws Exception {
        Table expected = new Table(Map.of(
                categoryOne, new Line(1, 3, 0, 0, 1),
                categoryTwo, new Line(2, 15, 0, 2, 0)),
                new Line(3, 18, 0, 2, 1));

        assertEquals(expected, stats(COLLEAGUE, PERIOD));
    }

    /** 既有口径：范围不收口的人看统计表时不按客户筛——公海的、归档的、已删除的客户上的记录、没挂客户的记录都算 */
    @Test
    void anUnrestrictedScopeIsNotNarrowedByCustomer() throws Exception {
        Table expected = new Table(Map.of(
                categoryOne, new Line(7, 44, 6, 0, 1),
                categoryTwo, new Line(5, 20, 1, 3, 1)),
                new Line(12, 64, 7, 3, 2));

        assertEquals(expected, stats(WIDE, PERIOD));
    }

    @Test
    void thePeriodNarrowsTheRecords() throws Exception {
        Table expected = new Table(Map.of(categoryOne, new Line(1, 4, 1, 0, 0)), new Line(1, 4, 1, 0, 0));

        assertEquals(expected, stats(ME, EARLIER_PERIOD));
    }

    @Test
    void withoutAPeriodAllPeriodsAreAddedUp() throws Exception {
        Table expected = new Table(Map.of(
                categoryOne, new Line(3, 12, 2, 0, 1),
                categoryTwo, new Line(3, 11, 1, 2, 1)),
                new Line(6, 23, 3, 2, 2));

        assertEquals(expected, stats(ME, null));
    }

    @Test
    void theDatabaseNarrowsTheCustomersBeforeTheyAreRead() throws Exception {
        sql.clear();

        stats(ME, PERIOD);

        List<String> customerQueries = sql.selectsFrom("biz_customer");
        assertEquals(1, customerQueries.size(), "算一次统计只读一次客户：" + customerQueries);
        String customerQuery = customerQueries.get(0);
        assertTrue(customerQuery.startsWith("selectid,owner_idfrombiz_customer"), "只取编号和负责人：" + customerQuery);
        assertTrue(customerQuery.contains("owner_idisnullorowner_idin("), "数据库先按负责人筛：" + customerQuery);
        assertFalse(customerQuery.contains("customer_name"), "不读其它列：" + customerQuery);
        List<String> recordQueries = sql.selectsFrom("biz_incentive_record");
        assertEquals(1, recordQueries.size(), "算一次统计只读一次记录：" + recordQueries);
        String recordQuery = recordQueries.get(0);
        assertTrue(recordQuery.startsWith("selectcategory_id,customer_id,score,file_id,file_pre_id,file_mid_id,"
                + "file_post_id,file_track_idfrombiz_incentive_record"), "只取聚合用得上的列：" + recordQuery);
        assertFalse(recordQuery.contains("related_products"), "不读长文本列：" + recordQuery);
    }

    // ==================== 辅助 ====================

    private Table stats(String viewer, String period) throws Exception {
        String json = getJson(tokens.get(viewer), PATH + (period == null ? "" : "?period=" + period));
        Map<Long, Line> byCategory = new HashMap<>();
        for (Object item : JsonPath.<List<Object>>read(json, "$.data.byCategory")) {
            Map<String, Object> row = object(item);
            byCategory.put(((Number) row.get("categoryId")).longValue(), new Line(number(row, "fileCount"),
                    number(row, "totalScore"), number(row, "preCount"), number(row, "midCount"), number(row, "postCount")));
        }
        Map<String, Object> data = object(JsonPath.read(json, "$.data"));
        return new Table(byCategory, new Line(number(data, "totalFiles"), number(data, "totalScore"),
                number(data, "totalPre"), number(data, "totalMid"), number(data, "totalPost")));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> object(Object value) {
        return (Map<String, Object>) value;
    }

    private static int number(Map<String, Object> row, String key) {
        return ((Number) row.get(key)).intValue();
    }

    private long customer(String name, long owner) {
        return fx.customer(name, owner, office, office, region);
    }

    /** 五个槽位依次是 fileId / filePreId / fileMidId / filePostId / fileTrackId，没给到的留空 */
    private long incentiveRow(long uploader, long category, Long customer, String period, int score, String... fiveSlots) {
        String[] padded = new String[5];
        System.arraycopy(fiveSlots, 0, padded, 0, fiveSlots.length);
        return fx.incentiveRecord(uploader, category, customer, period,
                new ItFixtures.IncentiveSlots(padded[0], padded[1], padded[2], padded[3], padded[4]), score);
    }
}
