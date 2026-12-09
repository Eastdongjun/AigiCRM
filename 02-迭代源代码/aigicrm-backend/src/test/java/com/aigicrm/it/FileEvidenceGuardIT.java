package com.aigicrm.it;

import com.aigicrm.module.file.service.FileEvidenceGuard;
import com.aigicrm.module.incentive.entity.BizIncentiveRecord;
import com.aigicrm.module.incentive.mapper.BizIncentiveRecordMapper;
import com.aigicrm.security.SecurityUser;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 【P0 2026-12-09】文件是不是激励计分佐证——在真库上验「查询收窄以后，判定结果与原来逐条相同」。
 *
 * <p>判定从「整表读进内存逐条解析」改成了「数据库先筛候选行，再对候选行逐条解析」。替身验不出三件事：
 * 候选条件在 MySQL 上是不是真的成立、逻辑删除与集团范围的过滤是不是还跟着、会不会漏掉本该命中的行。
 * 这里造一批各种写法的槽位（数组文本、旧版逗号串、带空格、带引号、括号不配对、已删除、别的集团），
 * 另有两百条与被探文件无关的记录，然后把新判定与「把能看到的行全读回来逐条解析」这个原判定逐个比对。</p>
 *
 * <p>查询线程里没有登录态，集团过滤会是「什么都看不到」；所以每条用例先放一个登录态再判。</p>
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FileEvidenceGuardIT extends AbstractRealDbIT {

    private static final int TYPE_COMPANY = 1;
    private static final long MAIN_GROUP = ItFixtures.GROUP;
    private static final long OTHER_GROUP = 2L;
    /** 与被探文件无关的记录条数：原来每判一次都要把它们整行读回来 */
    private static final int UNRELATED = 200;
    /**
     * 槽位里除了数字、逗号、空格、方括号还混了别的字符的记录（带引号的、混了字母的）。数据库没法证明它们不是引用，
     * 所以每次都会把它们交回来，由解析去否——判定结果不受影响，读回来的行数有下限。
     */
    private static final int ROWS_SQL_CANNOT_RULE_OUT = 2;
    private static final String RECORD_TABLE = "biz_incentive_record";

    /** 被探的文件编号，与「集团 1 的在用成员」应当得到的答案 */
    private static final Map<Long, Boolean> EXPECTED_FOR_MEMBER = expectedForMember();

    @Autowired
    private FileEvidenceGuard guard;
    @Autowired
    private BizIncentiveRecordMapper recordMapper;

    private ItFixtures fx;
    private long member;
    /** 造完数以后，集团 1 里没删的激励记录一共多少行（原判定每次都要读回这么多） */
    private long visibleRows;
    private SqlLogProbe sql;

    private static Map<Long, Boolean> expectedForMember() {
        Map<Long, Boolean> expected = new LinkedHashMap<>();
        expected.put(19L, true);      // "[19]"、"7,19"、"[ 12 , 19 ]"
        expected.put(7L, true);       // 旧版的逗号串
        expected.put(12L, true);      // 带空格的数组文本
        expected.put(190L, true);     // "[190]"
        expected.put(119L, true);     // "[119]"
        expected.put(9L, true);       // "[9]"
        expected.put(109L, true);     // "[109]"
        expected.put(1_034L, true);   // 批量那批里的 "[1034]"
        expected.put(1_191L, true);   // 批量那批里的 "[1191]"
        expected.put(34L, false);     // 数字串里含「34」的只有 "[1034]"、"[1134]"，元素都不是 34
        expected.put(888L, false);    // 没有任何记录提到它
        expected.put(777L, false);    // 只被别的集团的记录引用
        return expected;
    }

    @BeforeAll
    void seed() {
        fx = newFixtures();
        fx.ensureMainGroup();
        long company = fx.dept("公司", 0, TYPE_COMPANY);
        long uploader = fx.user("上传人", company, null, null);
        member = fx.user("查看人", company, null, null);
        long customer = fx.customer("客户", uploader, company, null, null);
        long category = fx.incentiveCategory("分类");

        incentiveRow(uploader, category, customer, "[19]", null, null, null, null);          // 现在的存法
        incentiveRow(uploader, category, customer, null, "7,19", null, null, null);          // 旧版的逗号串
        incentiveRow(uploader, category, customer, null, null, "[ 12 , 19 ]", null, null);   // 带空格
        incentiveRow(uploader, category, customer, null, null, null, "[190]", null);         // 数字串相同、元素不同
        incentiveRow(uploader, category, customer, null, null, null, null, "[119]");
        incentiveRow(uploader, category, customer, "[9]", null, null, null, null);
        incentiveRow(uploader, category, customer, null, null, null, null, "[109]");
        incentiveRow(uploader, category, customer, "[\"19\"]", null, null, null, null);       // 带引号：解析不出编号
        incentiveRow(uploader, category, customer, null, "19,x", null, null, null);          // 混了别的字符
        incentiveRow(uploader, category, customer, "[[19]", null, null, null, null);         // 括号不配对
        long deleted = incentiveRow(uploader, category, customer, "[19]", null, null, null, null);
        fx.softDeleteIncentiveRecord(deleted);
        long foreign = incentiveRow(uploader, category, customer, "[777]", null, null, null, null);
        fx.moveIncentiveRecordToGroup(foreign, OTHER_GROUP);
        for (int i = 1; i <= UNRELATED; i++) {
            incentiveRow(uploader, category, customer, "[" + (1000 + i) + "]", null, null, null, null);
        }
        visibleRows = appJdbc.queryForObject(
                "SELECT COUNT(*) FROM biz_incentive_record WHERE deleted = 0 AND tenant_id = ?", Long.class, MAIN_GROUP);
        sql = SqlLogProbe.listenTo(BizIncentiveRecordMapper.class);
    }

    @AfterAll
    void clean() {
        sql.close();
        SecurityContextHolder.clearContext();
        fx.cleanup();
    }

    @Test
    void referencesInEveryWrittenFormAreRecognisedAndLookalikesAreNot() {
        signInAs(member, MAIN_GROUP, false);

        for (Map.Entry<Long, Boolean> probe : EXPECTED_FOR_MEMBER.entrySet()) {
            assertEquals(probe.getValue(), guard.isIncentiveEvidence(probe.getKey()),
                    "文件 " + probe.getKey() + " 是不是佐证");
        }
    }

    @Test
    void theAnswerIsTheSameAsReadingEveryVisibleRecordAndParsingIt() {
        List<Long> probes = new ArrayList<>(EXPECTED_FOR_MEMBER.keySet());
        probes.add(11L);
        probes.add(1_200L);
        Map<String, Runnable> viewers = new LinkedHashMap<>();
        viewers.put("集团 1 的在用成员", () -> signInAs(member, MAIN_GROUP, false));
        viewers.put("不属于任何集团的人（什么都看不到）", () -> signInAs(member, null, false));
        viewers.put("集团 1 的管理员", () -> signInAs(member, MAIN_GROUP, true));

        for (Map.Entry<String, Runnable> viewer : viewers.entrySet()) {
            viewer.getValue().run();
            for (Long probe : probes) {
                assertEquals(referenceAnswer(probe), guard.isIncentiveEvidence(probe),
                        viewer.getKey() + "看文件 " + probe + "：新判定应与原判定相同");
            }
        }
    }

    @Test
    void theDatabaseIsAskedForSlotColumnsOfCandidateRowsOnly() {
        signInAs(member, MAIN_GROUP, false);
        sql.clear();

        assertFalse(guard.isIncentiveEvidence(888L));

        List<String> statements = sql.selectsFrom(RECORD_TABLE);
        assertEquals(1, statements.size(), "判一次只查一次：" + statements);
        String statement = statements.get(0);
        assertTrue(statement.startsWith("selectfile_id,file_pre_id,file_mid_id,file_post_id,file_track_idfrom" + RECORD_TABLE),
                "只取五个槽位列：" + statement);
        assertTrue(statement.contains("deleted=0"), "回收站里的记录不算：" + statement);
        assertTrue(statement.contains("tenant_id"), "集团范围的过滤照旧：" + statement);
        assertTrue(statement.contains("like") && statement.contains("regexp"), "候选条件在数据库里判：" + statement);
        assertEquals(List.of(ROWS_SQL_CANNOT_RULE_OUT), sql.rowCounts(),
                "没有记录提到 888：只该交回那 " + ROWS_SQL_CANNOT_RULE_OUT + " 行数据库没法判的：" + statement);
    }

    @Test
    void rowsThatOnlyShareDigitsComeBackAndAreRejectedByParsing() {
        signInAs(member, MAIN_GROUP, false);

        // 数字串里含「34」的槽位只有 [1034] 与 [1134]，另外两行是数据库没法判的
        assertEquals(2 + ROWS_SQL_CANNOT_RULE_OUT, candidatesFor(34L), "只交回数字串里含 34 的行，和数据库没法判的那两行");
        assertFalse(guard.isIncentiveEvidence(34L), "交回来的行解析出的编号是 1034、1134，都不是 34");

        int referenced = candidatesFor(19L);
        assertTrue(referenced >= 1, "引用了 19 的行要在候选里");
        assertTrue(referenced < UNRELATED, "候选只是少数，不是整表：" + referenced);
        assertTrue(guard.isIncentiveEvidence(19L));
    }

    @Test
    void theOriginalCheckReadsEveryVisibleRowWhileTheNewOneDoesNot() {
        signInAs(member, MAIN_GROUP, false);
        sql.clear();

        referenceAnswer(888L);
        List<String> original = sql.selectsFrom(RECORD_TABLE);
        assertEquals(1, original.size());
        assertTrue(original.get(0).contains("related_products"), "原判定把整行都读回来：" + original.get(0));
        assertEquals(List.of((int) visibleRows), sql.rowCounts(), "原判定一次读回集团 1 里全部在用的记录");

        sql.clear();
        guard.isIncentiveEvidence(888L);
        assertEquals(List.of(ROWS_SQL_CANNOT_RULE_OUT), sql.rowCounts(),
                "新判定只读回那 " + ROWS_SQL_CANNOT_RULE_OUT + " 行数据库没法判的");
        List<String> narrowed = sql.selectsFrom(RECORD_TABLE);
        assertEquals(1, narrowed.size());
        assertFalse(narrowed.get(0).contains("related_products"), "新判定不读长文本列");
    }

    // ==================== 辅助 ====================

    /** 原判定：把当前登录态能看到的记录整行读回来，逐条解析五个槽位比对 */
    private boolean referenceAnswer(Long fileId) {
        for (BizIncentiveRecord r : recordMapper.selectList(new LambdaQueryWrapper<>())) {
            if (r.getFileIds().contains(fileId) || r.getFilePreIds().contains(fileId)
                    || r.getFileMidIds().contains(fileId) || r.getFilePostIds().contains(fileId)
                    || r.getFileTrackIds().contains(fileId)) {
                return true;
            }
        }
        return false;
    }

    private long incentiveRow(long uploader, long category, long customer, String... fiveSlots) {
        String[] padded = new String[5];
        System.arraycopy(fiveSlots, 0, padded, 0, fiveSlots.length);
        return fx.incentiveRecord(uploader, category, customer, "2026-09",
                new ItFixtures.IncentiveSlots(padded[0], padded[1], padded[2], padded[3], padded[4]), 1);
    }

    /** 放一个登录态：集团为空表示不属于任何集团；admin 表示带管理员角色 */
    private static void signInAs(long userId, Long groupId, boolean admin) {
        SecurityUser user = new SecurityUser();
        user.setUserId(userId);
        user.setUsername("it-evidence-viewer");
        user.setCurrentGroupId(groupId);
        user.setGroupIds(groupId == null ? List.of() : List.of(groupId));
        if (admin) {
            user.setRoleCodes(List.of("admin"));
        }
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                user, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
    }

    /** 判一次，返回数据库交回来的行数 */
    private int candidatesFor(long fileId) {
        sql.clear();
        guard.isIncentiveEvidence(fileId);
        return sql.rowCounts().get(0);
    }
}
