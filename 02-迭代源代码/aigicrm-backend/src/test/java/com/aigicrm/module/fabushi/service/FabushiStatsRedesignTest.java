package com.aigicrm.module.fabushi.service;

import com.aigicrm.module.fabushi.entity.BizFabushiBook;
import com.aigicrm.module.fabushi.entity.BizFabushiComment;
import com.aigicrm.module.fabushi.entity.BizFabushiLike;
import com.aigicrm.module.fabushi.entity.BizFabushiPost;
import com.aigicrm.module.fabushi.entity.BizFabushiReadStatus;
import com.aigicrm.module.fabushi.entity.BizFabushiRecitation;
import com.aigicrm.module.fabushi.entity.BizFabushiSection;
import com.aigicrm.module.fabushi.entity.BizFabushiUserSetting;
import com.aigicrm.module.fabushi.mapper.BizFabushiBookMapper;
import com.aigicrm.module.fabushi.mapper.BizFabushiCommentMapper;
import com.aigicrm.module.fabushi.mapper.BizFabushiLikeMapper;
import com.aigicrm.module.fabushi.mapper.BizFabushiPostMapper;
import com.aigicrm.module.fabushi.mapper.BizFabushiReadStatusMapper;
import com.aigicrm.module.fabushi.mapper.BizFabushiRecitationMapper;
import com.aigicrm.module.fabushi.mapper.BizFabushiSectionMapper;
import com.aigicrm.module.fabushi.mapper.BizFabushiUserSettingMapper;
import com.aigicrm.module.system.entity.SysDictData;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.module.system.service.SysDictService;
import com.aigicrm.security.SecurityUser;
import com.aigicrm.security.SecurityUtils;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 【UI-STATS-REDESIGN-001 §四】阅读优先重构聚合矩阵钉(fixture: 多用户×多书×多日、断日/跨月 streak、
 * 达成率分母规则、feed 帖排除、可见集收口=全部档)。QC 复算口径见批规格 §二。
 */
class FabushiStatsRedesignTest {

    private final FabushiStatsService statsService = mock(FabushiStatsService.class);
    private final BizFabushiPostMapper postMapper = mock(BizFabushiPostMapper.class);
    private final BizFabushiLikeMapper likeMapper = mock(BizFabushiLikeMapper.class);
    private final BizFabushiCommentMapper commentMapper = mock(BizFabushiCommentMapper.class);
    private final BizFabushiReadStatusMapper readStatusMapper = mock(BizFabushiReadStatusMapper.class);
    private final BizFabushiBookMapper bookMapper = mock(BizFabushiBookMapper.class);
    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final SysDeptMapper deptMapper = mock(SysDeptMapper.class);
    private final SysDictService dictService = mock(SysDictService.class);
    private final BizFabushiSectionMapper sectionMapper = mock(BizFabushiSectionMapper.class);
    private final BizFabushiUserSettingMapper settingMapper = mock(BizFabushiUserSettingMapper.class);
    private final BizFabushiRecitationMapper recitationMapper = mock(BizFabushiRecitationMapper.class);

    private final FabushiDashboardService svc = new FabushiDashboardService(
            statsService, postMapper, likeMapper, commentMapper, readStatusMapper, bookMapper,
            userMapper, deptMapper, dictService, sectionMapper, settingMapper, recitationMapper);

    private MockedStatic<SecurityUtils> sec;

    /** 【字典红线 §四-④】fixture 字典单一源: 断言一律从此派生, 不硬编码中文 label。 */
    private static final Map<String, String> DICT = Map.of(
            "guoxue", "国学建议书目", "tuanduibidu", "团队必读书目");

    @BeforeEach
    void setUp() {
        // Lambda wrapper 缓存预热(本套件标准坑: MP 条件 SQL 懒渲染前需 TableInfo)
        com.baomidou.mybatisplus.core.MybatisConfiguration cfg = new com.baomidou.mybatisplus.core.MybatisConfiguration();
        org.apache.ibatis.builder.MapperBuilderAssistant assistant =
                new org.apache.ibatis.builder.MapperBuilderAssistant(cfg, "");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(assistant, BizFabushiPost.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(assistant, BizFabushiReadStatus.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(assistant,
                com.aigicrm.module.fabushi.entity.BizFabushiLike.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(assistant,
                com.aigicrm.module.fabushi.entity.BizFabushiComment.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(assistant, BizFabushiUserSetting.class);
        // 【P12 2026-11-23】成员榜新增「被复诵」指标，buildRanking 会建 recitation 的 Lambda wrapper
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(assistant, BizFabushiRecitation.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(assistant, SysUser.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(assistant,
                com.aigicrm.module.system.entity.SysDept.class);
        sec = org.mockito.Mockito.mockStatic(SecurityUtils.class);
        SecurityUser su = new SecurityUser();
        su.setUserId(1L);
        su.setUsername("admin");
        sec.when(SecurityUtils::getCurrentUser).thenReturn(su);
        lenient().when(statsService.visibleUserIdsOrNull(any())).thenReturn(java.util.Optional.empty()); // 全部档
        lenient().when(dictService.listDataByCode(anyString())).thenReturn(DICT.entrySet().stream()
                .map(e -> dict(e.getKey(), e.getValue())).toList());
        lenient().when(postMapper.selectList(any())).thenReturn(List.<BizFabushiPost>of());
        lenient().when(likeMapper.selectList(any())).thenReturn(List.of());
        lenient().when(commentMapper.selectList(any())).thenReturn(List.of());
        lenient().when(readStatusMapper.selectList(any())).thenReturn(List.<BizFabushiReadStatus>of());
        lenient().when(settingMapper.selectList(any())).thenReturn(List.<BizFabushiUserSetting>of());
        lenient().when(recitationMapper.selectList(any())).thenReturn(List.<BizFabushiRecitation>of());
        lenient().when(userMapper.selectByIds(any())).thenReturn(List.<SysUser>of());
        lenient().when(deptMapper.selectByIds(any())).thenReturn(List.of());
        lenient().when(postMapper.selectCount(any())).thenReturn(0L);
        lenient().when(likeMapper.selectCount(any())).thenReturn(0L);
        lenient().when(commentMapper.selectCount(any())).thenReturn(0L);
    }

    @AfterEach
    void tearDown() {
        sec.close();
    }

    private SysDictData dict(String value, String label) {
        SysDictData d = new SysDictData();
        d.setDictValue(value);
        d.setDictLabel(label);
        return d;
    }

    private BizFabushiPost post(long id, Long sectionId, String status) {
        BizFabushiPost p = new BizFabushiPost();
        p.setId(id);
        p.setUserId(5L);
        p.setSectionId(sectionId);
        p.setStatus(status);
        return p;
    }

    private BizFabushiReadStatus read(long postId, long userId, LocalDateTime at) {
        BizFabushiReadStatus r = new BizFabushiReadStatus();
        r.setPostId(postId);
        r.setUserId(userId);
        r.setReadAt(at);
        return r;
    }

    // ===== §二-2 书目阅读 rollup: 链路/feed 排除/仅 PUBLISHED/distinct 与人次 =====

    @Test
    @SuppressWarnings("unchecked")
    void bookRollup_feedAndUnpublishedExcluded_distinctUsersCountLatest() {
        // 帖 10(published, section 100→book 1) / 11(feed 无 section) / 12(offline, section 101→book 2)
        when(postMapper.selectByIds(any())).thenReturn(List.of(
                post(10L, 100L, "published"), post(11L, null, "published"), post(12L, 101L, "offline")));
        when(sectionMapper.selectByIds(any())).thenReturn(List.of(section(100L, 1L)));
        when(bookMapper.selectByIds(any())).thenReturn(List.of(book(1L, "了凡四训", "tuanduibidu")));
        LocalDateTime t1 = LocalDateTime.now().minusDays(1);
        LocalDateTime t2 = LocalDateTime.now();
        when(readStatusMapper.selectList(any())).thenReturn(List.of(
                read(10L, 5L, t1), read(10L, 6L, t2), read(10L, 5L, t2),   // book1: 2 人 3 人次
                read(11L, 5L, t2),                                            // feed 帖: 排除
                read(12L, 5L, t2)));                                          // offline 帖: 排除
        SysUser u5 = user(5L);
        SysUser u6 = user(6L);
        when(userMapper.selectByIds(any())).thenReturn(List.of(u5, u6));
        Map<String, Object> data = svc.dashboard("week");
        List<Map<String, Object>> books = (List<Map<String, Object>>) data.get("bookRanking");
        assertEquals(1, books.size(), "仅章节链 PUBLISHED 帖计入(feed/offline 排除)");
        Map<String, Object> row = books.get(0);
        assertEquals("了凡四训", row.get("title"));
        assertEquals(DICT.get("tuanduibidu"), row.get("categoryName"));
        assertEquals(2L, row.get("readUsers"), "distinct 用户=2");
        assertEquals(3L, row.get("readCount"), "人次=3");
        assertEquals(t2.toString(), row.get("latestReadAt"), "最新阅读=max(readAt)");
        // 成员榜行扩 readCount(规格 #3: 全量阅读口径——feed/offline 帖的阅读也计入个人人次)
        List<Map<String, Object>> ranking = (List<Map<String, Object>>) data.get("ranking");
        assertTrue(ranking.stream().anyMatch(r -> Long.valueOf(4L).equals(r.get("readCount"))),
                "榜行含已读人次(u5 全量阅读=4, 含 feed 帖)");
    }

    private SysUser user(long id) {
        SysUser u = new SysUser();
        u.setId(id);
        u.setRealName("用户" + id);
        u.setDeptId(null);
        return u;
    }

    // ===== 【BUGFIX 2026-11-23】可见集=全部(null) 时「获木鱼 / 被复诵」必须真算，不能恒 0 =====
    // 原写法把 visible==null 当成「只查 userId=-1」，作者帖集合恒空 ⇒ 两项指标永远 0。
    // 这里用 null 可见集 + 真实点赞/复诵行钉住修复后的归属口径。
    @Test
    @SuppressWarnings("unchecked")
    void ranking_likesAndRecitations_countedWhenVisibleScopeIsAll() {
        BizFabushiPost mine = post(10L, null, "published"); // userId=5
        when(postMapper.selectList(any())).thenReturn(List.of(mine));
        LocalDateTime now = LocalDateTime.now();
        BizFabushiLike l1 = new BizFabushiLike();
        l1.setPostId(10L);
        l1.setUserId(6L);
        l1.setCreatedAt(now);
        BizFabushiLike l2 = new BizFabushiLike();
        l2.setPostId(10L);
        l2.setUserId(7L);
        l2.setCreatedAt(now);
        when(likeMapper.selectList(any())).thenReturn(List.of(l1, l2));
        BizFabushiRecitation rec = new BizFabushiRecitation();
        rec.setPostId(10L);
        rec.setUserId(6L);
        rec.setCreatedAt(now);
        when(recitationMapper.selectList(any())).thenReturn(List.of(rec));
        when(userMapper.selectByIds(any())).thenReturn(List.of(user(5L)));

        Map<String, Object> data = svc.dashboard("week");

        List<Map<String, Object>> ranking = (List<Map<String, Object>>) data.get("ranking");
        assertTrue(!ranking.isEmpty(), "全集团档也必须有榜行");
        Map<String, Object> row = ranking.get(0);
        assertEquals(5L, row.get("userId"));
        assertEquals(2L, row.get("likesReceived"), "获木鱼按内容作者归属，全集团档不得恒 0");
        assertEquals(1L, row.get("recitationsReceived"), "被复诵按内容作者归属，全集团档不得恒 0");
    }

    private BizFabushiSection section(long id, long bookId) {
        BizFabushiSection s = new BizFabushiSection();
        s.setId(id);
        s.setBookId(bookId);
        return s;
    }

    private BizFabushiBook book(long id, String title, String category) {
        BizFabushiBook b = new BizFabushiBook();
        b.setId(id);
        b.setTitle(title);
        b.setCategoryCode(category);
        return b;
    }

    // ===== §二-3 类别已读口径 =====

    @Test
    @SuppressWarnings("unchecked")
    void categoryReads_byReadCountNotPosts() {
        when(postMapper.selectByIds(any())).thenReturn(List.of(post(10L, 100L, "published")));
        when(sectionMapper.selectByIds(any())).thenReturn(List.of(section(100L, 1L)));
        when(bookMapper.selectByIds(any())).thenReturn(List.of(book(1L, "大学", "guoxue")));
        when(readStatusMapper.selectList(any())).thenReturn(List.of(
                read(10L, 5L, LocalDateTime.now()), read(10L, 5L, LocalDateTime.now().minusDays(1))));
        Map<String, Object> data = svc.dashboard("week");
        List<Map<String, Object>> cats = (List<Map<String, Object>>) data.get("categoryReads");
        assertEquals(1, cats.size());
        assertEquals("guoxue", cats.get(0).get("categoryCode"));
        assertEquals(2L, cats.get(0).get("readCount"), "已读人次口径(同帖两次阅读计 2)");
    }

    // ===== §二-4 达成率: 分母规则(开提醒∧频率匹配)与分子 =====

    @Test
    @SuppressWarnings("unchecked")
    void dailyGoalRate_denominatorRules() {
        LocalDate today = LocalDate.now();
        LocalDate monday = today.with(java.time.DayOfWeek.MONDAY);
        long pastDays = java.time.temporal.ChronoUnit.DAYS.between(monday, today) + 1;
        // u5: daily 开提醒, 今/昨有读 → 贡献分母 pastDays, 分子 2
        // u6: daily 开提醒, 零阅读 → 分母 pastDays, 分子 0
        // u7: 提醒关闭但有读 → 不入分母
        // u8: 无设置行但有读 → 不入分母
        when(settingMapper.selectList(any())).thenReturn(List.of(
                setting(5L, 1, "daily"), setting(6L, 1, "daily"), setting(7L, 0, "daily")));
        // 【修复 2026-11-23】原第二条 read 用 today-1——自然周边界(周一)上 yesterday 落入上周窗口,
        // 分子从 2 人日缩为 1, 期望公式仍按 2 算 → 每逢周一必红(时间敏感既有缺陷, 基线实测复现)。
        // 改为两条同日(今日)不同时刻: 分子=distinct(user,day)=1 人日, 期望公式与星期无关。
        when(readStatusMapper.selectList(any())).thenReturn(List.of(
                read(10L, 5L, today.atTime(9, 0)),
                read(10L, 5L, today.atTime(21, 30)),
                read(10L, 7L, today.atTime(9, 0)),
                read(10L, 8L, today.atTime(9, 0))));
        Map<String, Object> data = svc.dashboard("week");
        double expected = Math.round(1 * 1000.0 / (2 * pastDays)) / 10.0;
        assertEquals(expected, data.get("dailyGoalRate"), "分母=开提醒人日(7/8 排除), 分子=其中实读人日(distinct user-day)");
    }

    @Test
    void dailyGoalRate_noAudience_null() {
        when(settingMapper.selectList(any())).thenReturn(List.of(setting(9L, 0, "daily")));
        assertNull(svc.dashboard("week").get("dailyGoalRate"), "无人开提醒 → null(前端显示 —)");
    }

    private BizFabushiUserSetting setting(long userId, int enabled, String freq) {
        BizFabushiUserSetting s = new BizFabushiUserSetting();
        s.setUserId(userId);
        s.setReminderEnabled(enabled);
        s.setFreqCode(freq);
        return s;
    }

    // ===== §二-5/6 personal: streak(断日/跨月/今日未读) + 最常读类别 =====

    @Test
    void streak_breakCrossMonthTodayAbsent() {
        FabushiStatsService real = new FabushiStatsService(
                null, postMapper, commentMapper, likeMapper, readStatusMapper, sectionMapper, bookMapper, dictService);
        // 断日: 有 today-1, today-3 无 today-2 → 自昨日回溯 1 天
        assertEquals(1, real.streakDays(java.util.Set.of(today(1), today(3)), LocalDate.now()));
        // 连续: today-2..today → 3
        assertEquals(3, real.streakDays(java.util.Set.of(today(0), today(1), today(2)), LocalDate.now()));
        // 跨月(固定日期): 10-30,10-31,11-01,11-02 连续 4 天
        assertEquals(4, real.streakDays(java.util.Set.of(
                LocalDate.of(2026, 10, 30), LocalDate.of(2026, 10, 31),
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 2)), LocalDate.of(2026, 11, 2)));
        // 今日未读但昨日止连 2
        assertEquals(2, real.streakDays(java.util.Set.of(
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 2)), LocalDate.of(2026, 11, 3)));
        assertEquals(0, real.streakDays(java.util.Set.of(), LocalDate.now()));
    }

    private LocalDate today(int minus) {
        return LocalDate.now().minusDays(minus);
    }

    @Test
    void personal_topCategoryAndReadDays() {
        SecurityUser me = new SecurityUser();
        me.setUserId(5L);
        me.setUsername("NO005");
        sec.when(SecurityUtils::getCurrentUser).thenReturn(me);
        when(postMapper.selectList(any())).thenReturn(List.<BizFabushiPost>of()); // myPosts ids 空
        when(postMapper.selectByIds(any())).thenReturn(List.of(post(10L, 100L, "published"), post(11L, null, "published")));
        when(sectionMapper.selectByIds(any())).thenReturn(List.of(section(100L, 1L)));
        when(bookMapper.selectByIds(any())).thenReturn(List.of(book(1L, "大学", "guoxue")));
        when(readStatusMapper.selectList(any())).thenReturn(List.of(
                read(10L, 5L, LocalDateTime.now()), read(10L, 5L, LocalDateTime.now().minusDays(1)),
                read(11L, 5L, LocalDateTime.now())));
        FabushiStatsService real = new FabushiStatsService(
                null, postMapper, commentMapper, likeMapper, readStatusMapper, sectionMapper, bookMapper, dictService);
        Map<String, Object> p = real.personal();
        assertEquals(2, ((Number) p.get("myReadDays")).intValue(), "累计 distinct 日期=2");
        assertEquals(DICT.get("guoxue"), p.get("myTopCategory"), "最常读类别=人次 top1(feed 帖不计)");
        assertEquals(2, p.get("myStreakDays"), "今日+昨日连续 → 2");
    }

    // ===== monthly 扩字段(CSV 任意月口径) =====

    @Test
    @SuppressWarnings("unchecked")
    void monthly_containsBookRollup() {
        when(postMapper.selectByIds(any())).thenReturn(List.of(post(10L, 100L, "published")));
        when(sectionMapper.selectByIds(any())).thenReturn(List.of(section(100L, 1L)));
        when(bookMapper.selectByIds(any())).thenReturn(List.of(book(1L, "大学", "guoxue")));
        when(readStatusMapper.selectList(any())).thenReturn(List.of(read(10L, 5L, LocalDateTime.now())));
        Map<String, Object> data = svc.monthly(null);
        List<Map<String, Object>> books = (List<Map<String, Object>>) data.get("bookRanking");
        assertEquals(1, books.size(), "月报含书目阅读榜(任意月 rollup, CSV 同源)");
        assertEquals(1L, ((List<Map<String, Object>>) data.get("categoryReads")).get(0).get("readCount"));
    }

    // ===== 【FABUSHI-DELTA-20261212 C7 · R7a】「天数」：同人同一类一天发多条算 1 天，三类各算各的 =====

    private BizFabushiPost published(long id, long userId, String scopeType, LocalDateTime at) {
        BizFabushiPost p = post(id, null, "published");
        p.setUserId(userId);
        p.setScopeType(scopeType);
        p.setCreatedAt(at);
        return p;
    }

    private Map<String, Object> rowOf(List<Map<String, Object>> ranking, long userId) {
        return ranking.stream().filter(r -> Long.valueOf(userId).equals(r.get("userId"))).findFirst()
                .orElseThrow(() -> new AssertionError("成员榜里没有这个人: " + userId));
    }

    @Test
    @SuppressWarnings("unchecked")
    void ranking_eachRowCarriesTheThreeDayCounts_nextToThePostCounts() {
        LocalDateTime day1 = LocalDateTime.of(2026, 11, 10, 9, 0);
        LocalDateTime day2 = LocalDateTime.of(2026, 11, 11, 9, 0);
        when(postMapper.selectList(any())).thenReturn(List.of(
                published(101L, 5L, "songdu", day1),               // 同一天同类 3 条 → 1 天
                published(102L, 5L, "songdu", day1.plusHours(3)),
                published(103L, 5L, "songdu", day1.plusHours(9)),
                published(104L, 5L, "songdu", day2),               // 隔天 1 条 → 共 2 天
                published(105L, 5L, "suishi", day1),               // 另一类同一天 2 条 → 1 天
                published(106L, 5L, "suishi", day1.plusHours(1)),
                published(107L, 5L, "zaidu", day1),                // 第三类 1 条 → 1 天
                published(108L, 6L, "songdu", day1),               // 别人的，各算各的
                published(110L, 5L, "songdu", null),               // 时间缺了的行：不计天数
                post(109L, null, "published")));                  // 类型和时间都没有：不计，也不报错
        when(userMapper.selectByIds(any())).thenReturn(List.of(user(5L), user(6L)));

        List<Map<String, Object>> ranking = (List<Map<String, Object>>) svc.monthly("2026-11").get("ranking");

        Map<String, Object> row5 = rowOf(ranking, 5L);
        assertEquals(2L, row5.get("songduDays"), "诵读：同一天 3 条 + 隔天 1 条 = 2 天");
        assertEquals(1L, row5.get("suishiDays"), "随施：同一天 2 条 = 1 天");
        assertEquals(1L, row5.get("zaiduDays"), "再读一本：1 条 = 1 天");
        assertEquals(5L, row5.get("songduCount"), "条数那一列不动：仍是条数（时间缺了的那一条条数照算，只是不计天数）");
        assertEquals(2L, row5.get("suishiCount"));
        assertEquals(1L, row5.get("zaiduCount"));
        Map<String, Object> row6 = rowOf(ranking, 6L);
        assertEquals(1L, row6.get("songduDays"), "另一人的天数只算他自己的");
        assertEquals(0L, row6.get("suishiDays"), "没发过的那一类也有这一列，是 0");
    }

    @Test
    void personal_monthDays_countOnePerDayAndType_thePostCountsStayAsTheyAre() {
        SecurityUser me = new SecurityUser();
        me.setUserId(5L);
        me.setUsername("NO005");
        sec.when(SecurityUtils::getCurrentUser).thenReturn(me);
        // 都落在今天：不管是几号跑，「今天」一定在本月里
        LocalDateTime today = LocalDate.now().atTime(9, 0);
        when(postMapper.selectList(any())).thenReturn(List.of(
                published(201L, 5L, "songdu", today),
                published(202L, 5L, "songdu", today.plusHours(1)),
                published(203L, 5L, "songdu", today.plusHours(2)),
                published(204L, 5L, "suishi", today),
                published(205L, 5L, "zaidu", today)));
        FabushiStatsService real = new FabushiStatsService(
                null, postMapper, commentMapper, likeMapper, readStatusMapper, sectionMapper, bookMapper, dictService);

        Map<String, Object> p = real.personal();

        assertEquals(1L, p.get("monthSongduDays"), "同一天发 3 条诵读算 1 天");
        assertEquals(1L, p.get("monthSuishiDays"));
        assertEquals(1L, p.get("monthZaiduDays"));
        assertEquals(3L, p.get("monthSongdu"), "条数不动：仍是 3 条");
        assertEquals(1L, p.get("monthSuishi"));
        assertEquals(1L, p.get("monthZaidu"));
    }

    @Test
    void personal_withoutASession_stillCarriesTheThreeDayCounts() {
        sec.when(SecurityUtils::getCurrentUser).thenReturn(null);
        FabushiStatsService real = new FabushiStatsService(
                null, postMapper, commentMapper, likeMapper, readStatusMapper, sectionMapper, bookMapper, dictService);

        Map<String, Object> p = real.personal();

        assertEquals(0L, p.get("monthSongduDays"), "没登录那一支也带这三个键（和正常那一支同键集，前端不用判空）");
        assertEquals(0L, p.get("monthSuishiDays"));
        assertEquals(0L, p.get("monthZaiduDays"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void personal_monthQuery_alsoAsksForThePublishTime() {
        SecurityUser me = new SecurityUser();
        me.setUserId(5L);
        me.setUsername("NO005");
        sec.when(SecurityUtils::getCurrentUser).thenReturn(me);
        when(postMapper.selectList(any())).thenReturn(List.of());
        FabushiStatsService real = new FabushiStatsService(
                null, postMapper, commentMapper, likeMapper, readStatusMapper, sectionMapper, bookMapper, dictService);

        real.personal();

        // 替身给什么就是什么，所以这里看的是查询声明了哪几列：少取创建时间，天数在真库上全是 0
        ArgumentCaptor<Wrapper<BizFabushiPost>> captor = ArgumentCaptor.forClass(Wrapper.class);
        verify(postMapper, atLeastOnce()).selectList((Wrapper<BizFabushiPost>) captor.capture());
        assertTrue(captor.getAllValues().stream()
                        .map(w -> ((LambdaQueryWrapper<BizFabushiPost>) w).getSqlSelect())
                        .anyMatch(columns -> columns != null && columns.contains("created_at")),
                "查本月内容的那一句应多取一列创建时间");
    }

    // ===== 【FABUSHI-DELTA-20261212 片 8 · 缺陷②】个人统计的「收评论」 =====

    /** 评论表的两句计数靠条件认：数「收到的」那一句限在我的内容上（IN post_id），数「我发出的」那一句按人（user_id） */
    private static boolean isTheReceivedCount(Wrapper<?> wrapper) {
        return wrapper.getSqlSegment().contains("post_id IN");
    }

    /** 评论表的两次计数各给一个数。两个数故意不一样：一样的话「收评论」错读成「我发出的」也看不出来 */
    private void theCommentCountsAnswer(long received, long posted) {
        when(commentMapper.selectCount(any()))
                .thenAnswer(call -> isTheReceivedCount(call.getArgument(0)) ? received : posted);
    }

    @Test
    void personal_commentsReceived_countsTheCommentsUnderMyPublishedContent_notTheOnesIPosted() {
        SecurityUser me = new SecurityUser();
        me.setUserId(5L);
        me.setUsername("NO005");
        sec.when(SecurityUtils::getCurrentUser).thenReturn(me);
        when(postMapper.selectList(any())).thenReturn(List.of(published(301L, 5L, "songdu", LocalDateTime.now())));
        theCommentCountsAnswer(7L, 2L);
        FabushiStatsService real = new FabushiStatsService(
                null, postMapper, commentMapper, likeMapper, readStatusMapper, sectionMapper, bookMapper, dictService);

        Map<String, Object> p = real.personal();

        assertEquals(7L, p.get("commentsReceived"), "收评论：我的内容下面的评论数");
        assertEquals(2L, p.get("myComments"), "myComments 还是「我发出的评论」，没变");

        // 数「收到」的那一句问的是什么：只数已发布的评论、限在我的内容（301）上
        ArgumentCaptor<Wrapper<BizFabushiComment>> captor = ArgumentCaptor.forClass(Wrapper.class);
        verify(commentMapper, times(2)).selectCount((Wrapper<BizFabushiComment>) captor.capture());
        List<Wrapper<BizFabushiComment>> receivedQueries = captor.getAllValues().stream()
                .filter(FabushiStatsRedesignTest::isTheReceivedCount).toList();
        assertEquals(1, receivedQueries.size(), "评论表被问了两次，其中一句是数「收到的」");
        String where = receivedQueries.get(0).getSqlSegment();
        assertTrue(where.contains("status =") && where.contains("post_id IN"), "数「收到的」那一句带了评论状态和内容的编号：" + where);
        Map<String, Object> bound = ((LambdaQueryWrapper<?>) receivedQueries.get(0)).getParamNameValuePairs();
        assertTrue(bound.containsValue(301L), "限在我的内容上：" + bound);
        assertTrue(bound.containsValue("published"), "只数已发布的评论：" + bound);
    }

    @Test
    void personal_withoutPublishedContent_commentsReceivedIsZero_andNothingIsCounted() {
        SecurityUser me = new SecurityUser();
        me.setUserId(5L);
        me.setUsername("NO005");
        sec.when(SecurityUtils::getCurrentUser).thenReturn(me);
        // 没有已发布的内容（查内容的两句都拿回空的）：替身对评论表的计数一律回 9，收评论必须仍是 0
        when(commentMapper.selectCount(any())).thenReturn(9L);
        FabushiStatsService real = new FabushiStatsService(
                null, postMapper, commentMapper, likeMapper, readStatusMapper, sectionMapper, bookMapper, dictService);

        Map<String, Object> p = real.personal();

        assertEquals(0L, p.get("commentsReceived"), "没有已发布的内容就没有收到的评论：不去数，直接是 0（内容编号是空的，拼不出 IN）");
        assertEquals(9L, p.get("myComments"), "myComments 照旧去数");
        ArgumentCaptor<Wrapper<BizFabushiComment>> captor = ArgumentCaptor.forClass(Wrapper.class);
        verify(commentMapper, times(1)).selectCount((Wrapper<BizFabushiComment>) captor.capture());
        assertEquals(0, captor.getAllValues().stream().filter(FabushiStatsRedesignTest::isTheReceivedCount).count(),
                "没有内容可数时不问「收到的」那一句");
    }

    /** 代码里写着「没登录那一支与正常分支保持同键集，前端不用判空」：这里把这句话钉成真的，新加的键两边都要有 */
    @Test
    void personal_withoutASession_carriesTheSameKeysInTheSameOrder_asWithOne() {
        FabushiStatsService real = new FabushiStatsService(
                null, postMapper, commentMapper, likeMapper, readStatusMapper, sectionMapper, bookMapper, dictService);

        sec.when(SecurityUtils::getCurrentUser).thenReturn(null);
        List<String> signedOut = new java.util.ArrayList<>(real.personal().keySet());
        SecurityUser me = new SecurityUser();
        me.setUserId(5L);
        me.setUsername("NO005");
        sec.when(SecurityUtils::getCurrentUser).thenReturn(me);
        List<String> signedIn = new java.util.ArrayList<>(real.personal().keySet());

        assertTrue(signedIn.contains("commentsReceived"), "正常那一支带 commentsReceived");
        assertEquals(signedIn, signedOut, "没登录那一支和正常那一支同键集、同顺序");
    }
}
