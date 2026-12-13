package com.aigicrm.module.fabushi.service;

import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.fabushi.FabushiScopeType;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.aigicrm.module.fabushi.mapper.*;
import com.aigicrm.module.fabushi.entity.BizFabushiPost;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 法布施团队/个人统计(一期 2026-11-15, 技术设计方案 §4.2 统计端点)。
 *
 * 数据范围收口(WP7 双轨入口): resolveModuleUsers(user, "fabushi", "stats_view")——
 *   null = 全部档(契约语义); 空集 = 不可见 → 返回零数据(等价 1=0, fail-closed)。
 * 【架构评审 R2 教训落地 2026-11-13】本服务是 fail-closed 哨兵样板: 不写 "user==null→null(全量)"
 * 与 "ownerId==null→可见" 的 fail-open 家族——user 缺席只在未认证场景, 端点已有 authenticated 门,
 * 走不到这里; 走到了(定时任务误用)宁可返回零数据也不放行全量。
 */
@Service
@RequiredArgsConstructor
public class FabushiStatsService {
    // P0-5 batch A: duplicated string literals (Sonar java:S1192)
    private static final String LIT_PUBLISHED = "published";

    /** 【字典红线 2026-11-19】法布施类别字典码——全链零字面量, 跨服务共享常量(QC §四)。 */
    static final String DICT_FABUSHI_CATEGORY = "fabushi_category";


    private final OrgScopeResolver scopeResolver;
    private final BizFabushiPostMapper postMapper;
    private final BizFabushiCommentMapper commentMapper;
    private final BizFabushiLikeMapper likeMapper;
    private final BizFabushiReadStatusMapper readStatusMapper;
    private final BizFabushiSectionMapper sectionMapper;
    private final BizFabushiBookMapper bookMapper;
    private final com.aigicrm.module.system.service.SysDictService dictService;

    /**
     * 团队统计可见人员集。admin → null(全量); 非 admin → 双轨解析:
     * null=全部档(契约), 空集=不可见(fail-closed→零数据), 非空=收口过滤。
     */
    java.util.Optional<Set<Long>> visibleUserIdsOrNull(com.aigicrm.security.SecurityUser user) {
        if (user == null) {
            // fail-closed: 无会话宁可零数据也不放行全量(R2 教训)
            return java.util.Optional.of(Collections.emptySet());
        }
        if (com.aigicrm.security.SecurityUtils.isAdmin()) {
            return java.util.Optional.empty(); // 全部档
        }
        List<Long> visible = scopeResolver.resolveModuleUsers(user, "fabushi", "stats_view");
        if (visible == null) {
            return java.util.Optional.empty(); // 双轨解析=全部档(WP7 契约语义)
        }
        return java.util.Optional.of(new HashSet<>(visible));
    }

    /** 团队统计(fabushi:stats:view 门): 今日已读人数/覆盖率/内容量/木鱼量/评论量。 */
    public Map<String, Object> team() {
        Set<Long> visible = visibleUserIdsOrNull(com.aigicrm.security.SecurityUtils.getCurrentUser()).orElse(null);

        Map<String, Object> data = new LinkedHashMap<>();
        // 可见人数: null=全部(标记 -1, 前端显示"全部"); 空集=0(不可见, 全指标零)
        data.put("memberCount", visible == null ? -1 : visible.size());

        long totalPosts;
        long likesTotal;
        long commentsTotal;
        long todayReadUsers;

        if (visible != null && visible.isEmpty()) {
            // fail-closed: 不可见集 → 全指标零(等价 SQL 1=0), 不发查询
            totalPosts = likesTotal = commentsTotal = todayReadUsers = 0;
        } else {
            LambdaQueryWrapper<BizFabushiPost> pq = new LambdaQueryWrapper<BizFabushiPost>()
                    .eq(BizFabushiPost::getStatus, LIT_PUBLISHED);
            if (visible != null) {
                pq.in(BizFabushiPost::getUserId, visible);
            }
            totalPosts = postMapper.selectCount(pq);

            LambdaQueryWrapper<com.aigicrm.module.fabushi.entity.BizFabushiLike> lq =
                    new LambdaQueryWrapper<com.aigicrm.module.fabushi.entity.BizFabushiLike>();
            if (visible != null) {
                lq.in(com.aigicrm.module.fabushi.entity.BizFabushiLike::getUserId, visible);
            }
            likesTotal = likeMapper.selectCount(lq);

            LambdaQueryWrapper<com.aigicrm.module.fabushi.entity.BizFabushiComment> cq =
                    new LambdaQueryWrapper<com.aigicrm.module.fabushi.entity.BizFabushiComment>()
                            .eq(com.aigicrm.module.fabushi.entity.BizFabushiComment::getStatus, LIT_PUBLISHED);
            if (visible != null) {
                cq.in(com.aigicrm.module.fabushi.entity.BizFabushiComment::getUserId, visible);
            }
            commentsTotal = commentMapper.selectCount(cq);

            // 今日已读人数(distinct user): 读状态按行拉当日记录内存去重(全仓内存聚合惯例, 行数=人×当日内容可控)
            LambdaQueryWrapper<com.aigicrm.module.fabushi.entity.BizFabushiReadStatus> rq =
                    new LambdaQueryWrapper<com.aigicrm.module.fabushi.entity.BizFabushiReadStatus>()
                            .ge(com.aigicrm.module.fabushi.entity.BizFabushiReadStatus::getReadAt, LocalDate.now().atStartOfDay());
            List<Long> todayReaders = readStatusMapper.selectList(rq).stream()
                    .map(com.aigicrm.module.fabushi.entity.BizFabushiReadStatus::getUserId)
                    .filter(uid -> visible == null || visible.contains(uid))
                    .distinct()
                    .toList();
            todayReadUsers = todayReaders.size();
        }

        data.put("totalPosts", totalPosts);
        data.put("likesTotal", likesTotal);
        data.put("commentsTotal", commentsTotal);
        data.put("todayReadUsers", todayReadUsers);
        // 覆盖率: 全部(-1)时不计百分比(前端隐藏), 否则 今日已读/可见人数
        data.put("coveragePct", (visible == null || visible.isEmpty())
                ? null
                : Math.round(todayReadUsers * 1000.0 / visible.size()) / 10.0);
        return data;
    }

    /** 个人统计(fabushi:view 门): 本人内容/获木鱼/评论/阅读数(本人维度无需范围收口)。 */
    public Map<String, Object> personal() {
        com.aigicrm.security.SecurityUser user = com.aigicrm.security.SecurityUtils.getCurrentUser();
        Long uid = user == null ? null : user.getUserId();

        Map<String, Object> data = new LinkedHashMap<>();
        if (uid == null) {
            data.put("myPosts", 0);
            data.put("myComments", 0);
            data.put("myReadCount", 0);
            data.put("myLikesReceived", 0);
            // 【FABUSHI-DELTA-20261212 片 8 · 缺陷②】「收评论」也在，同上
            data.put("commentsReceived", 0);
            data.put("myReadDays", 0);
            data.put("myStreakDays", 0);
            data.put("myTopCategory", null);
            // 与正常分支保持同键集，前端不用判空
            data.put("monthSongdu", 0L);
            data.put("monthSuishi", 0L);
            data.put("monthZaidu", 0L);
            data.put("monthPosts", 0L);
            // 【FABUSHI-DELTA-20261212 C7 · R7a】本月「天数」也在，和正常分支同键集
            data.put("monthSongduDays", 0L);
            data.put("monthSuishiDays", 0L);
            data.put("monthZaiduDays", 0L);
            return data;
        }

        data.put("myPosts", postMapper.selectCount(new LambdaQueryWrapper<BizFabushiPost>()
                .eq(BizFabushiPost::getUserId, uid).eq(BizFabushiPost::getStatus, LIT_PUBLISHED)));

        data.put("myComments", commentMapper.selectCount(new LambdaQueryWrapper<com.aigicrm.module.fabushi.entity.BizFabushiComment>()
                .eq(com.aigicrm.module.fabushi.entity.BizFabushiComment::getUserId, uid)
                .eq(com.aigicrm.module.fabushi.entity.BizFabushiComment::getStatus, LIT_PUBLISHED)));

        data.put("myReadCount", readStatusMapper.selectCount(new LambdaQueryWrapper<com.aigicrm.module.fabushi.entity.BizFabushiReadStatus>()
                .eq(com.aigicrm.module.fabushi.entity.BizFabushiReadStatus::getUserId, uid)));

        // 获木鱼: 本人已发布内容的木鱼总数(先取本人 post ids, 再 count likes in ids)
        List<Long> myPostIds = postMapper.selectList(new LambdaQueryWrapper<BizFabushiPost>()
                        .eq(BizFabushiPost::getUserId, uid).eq(BizFabushiPost::getStatus, LIT_PUBLISHED)
                        .select(BizFabushiPost::getId))
                .stream().map(BizFabushiPost::getId).toList();
        data.put("myLikesReceived", myPostIds.isEmpty() ? 0
                : likeMapper.selectCount(new LambdaQueryWrapper<com.aigicrm.module.fabushi.entity.BizFabushiLike>()
                        .in(com.aigicrm.module.fabushi.entity.BizFabushiLike::getPostId, myPostIds)));

        // 【FABUSHI-DELTA-20261212 片 8 · 缺陷②】「收评论」：我的已发布内容下面的评论数，和每张卡片上「评论 N」是同一个算法
        // （已发布的评论）。myComments 是「我发出去的评论」，小程序觉醒页签的「收评论」一直错用了它
        data.put("commentsReceived", myPostIds.isEmpty() ? 0
                : commentMapper.selectCount(new LambdaQueryWrapper<com.aigicrm.module.fabushi.entity.BizFabushiComment>()
                        .eq(com.aigicrm.module.fabushi.entity.BizFabushiComment::getStatus, LIT_PUBLISHED)
                        .in(com.aigicrm.module.fabushi.entity.BizFabushiComment::getPostId, myPostIds)));

        // 【UI-STATS-REDESIGN-001 规格二之五与六】下方为阅读四格聚合说明文档, 非代码:
        // 累计已读天数取去重日期数, 连续天数自今日回溯到首个断日且跨月不限窗口,
        // 最常读类别为全量已读按类别累计人次的榜首, 阅读人次沿用已有字段 myReadCount
        List<com.aigicrm.module.fabushi.entity.BizFabushiReadStatus> myReads =
                readStatusMapper.selectList(new LambdaQueryWrapper<com.aigicrm.module.fabushi.entity.BizFabushiReadStatus>()
                        .eq(com.aigicrm.module.fabushi.entity.BizFabushiReadStatus::getUserId, uid));
        Set<LocalDate> dates = myReads.stream()
                .map(r -> r.getReadAt().toLocalDate())
                .collect(Collectors.toSet());
        data.put("myReadDays", dates.size());
        data.put("myStreakDays", streakDays(dates, LocalDate.now()));
        data.put("myTopCategory", topReadCategory(uid));

        // 【PROTO-AUDIT-20261123 P9】「我的本月（诵读 / 随施 / 再读）」卡：原型 P9 有此卡，
        // 之前只有全量 myPosts，拆不出三类型、也拆不出"本月"。这里一次查询按 scope_type 分组计数。
        LocalDateTime monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay();
        // 【FABUSHI-DELTA-20261212 C7 · R7a】查本月内容时多取一列创建时间：算「天数」要用
        List<BizFabushiPost> myMonthPosts = postMapper.selectList(new LambdaQueryWrapper<BizFabushiPost>()
                .eq(BizFabushiPost::getUserId, uid)
                .eq(BizFabushiPost::getStatus, LIT_PUBLISHED)
                .ge(BizFabushiPost::getCreatedAt, monthStart)
                .select(BizFabushiPost::getId, BizFabushiPost::getScopeType, BizFabushiPost::getCreatedAt));
        Map<String, Long> monthByType = myMonthPosts.stream()
                .filter(p -> p.getScopeType() != null)
                .collect(Collectors.groupingBy(BizFabushiPost::getScopeType, Collectors.counting()));
        data.put("monthSongdu", monthByType.getOrDefault("songdu", 0L));
        data.put("monthSuishi", monthByType.getOrDefault("suishi", 0L));
        data.put("monthZaidu", monthByType.getOrDefault("zaidu", 0L));
        data.put("monthPosts", (long) myMonthPosts.size());
        // 【FABUSHI-DELTA-20261212 C7 · R7a · D7】本月「天数」：同一类一天发多条算 1 天。上面的条数不动；
        // 只查已发布的，下架的不算（D6）。算法和成员榜共用一处（daysByType）
        Map<String, Long> monthDays = daysByType(myMonthPosts);
        data.put("monthSongduDays", monthDays.getOrDefault(FabushiScopeType.SONGDU.getCode(), 0L));
        data.put("monthSuishiDays", monthDays.getOrDefault(FabushiScopeType.SUISHI.getCode(), 0L));
        data.put("monthZaiduDays", monthDays.getOrDefault(FabushiScopeType.ZAIDU.getCode(), 0L));
        return data;
    }

    /**
     * 【FABUSHI-DELTA-20261212 C7 · R7a】每一类各发过几天：同人同一类，一天发多条算 1 天（口径 D6、D7）。
     * 成员榜（按人分组后调）和个人统计（本人本月）共用这一处。类型或时间缺了的行不计；调用方给进来的应已是已发布、没删除的内容。
     */
    static Map<String, Long> daysByType(List<BizFabushiPost> posts) {
        Map<String, Set<LocalDate>> days = new HashMap<>();
        for (BizFabushiPost p : posts) {
            if (p.getScopeType() != null && p.getCreatedAt() != null) {
                days.computeIfAbsent(p.getScopeType(), k -> new HashSet<>()).add(p.getCreatedAt().toLocalDate());
            }
        }
        Map<String, Long> counted = new HashMap<>();
        days.forEach((type, dates) -> counted.put(type, (long) dates.size()));
        return counted;
    }

    /** 连续阅读天数: distinct 日期集合自今日(今日无阅读则自昨日)逐日回溯至首个断日(§二-5)。包内可见供单测直钉跨月/断日。 */
    int streakDays(Set<LocalDate> dates, LocalDate today) {
        LocalDate cursor = dates.contains(today) ? today : today.minusDays(1);
        int streak = 0;
        while (dates.contains(cursor)) {
            streak++;
            cursor = cursor.minusDays(1);
        }
        return streak;
    }

    /** 最常读类别(§二-6): 本人全量已读 → post(PUBLISHED∧有 section 链)→section→book→category 累计人次 top1。 */
    private String topReadCategory(Long uid) {
        List<com.aigicrm.module.fabushi.entity.BizFabushiReadStatus> reads =
                readStatusMapper.selectList(new LambdaQueryWrapper<com.aigicrm.module.fabushi.entity.BizFabushiReadStatus>()
                        .eq(com.aigicrm.module.fabushi.entity.BizFabushiReadStatus::getUserId, uid));
        if (reads.isEmpty()) return null;
        Set<Long> postIds = reads.stream()
                .map(com.aigicrm.module.fabushi.entity.BizFabushiReadStatus::getPostId).collect(Collectors.toSet());
        Map<Long, Long> postSection = postMapper.selectByIds(postIds).stream()
                .filter(p -> LIT_PUBLISHED.equals(p.getStatus()) && p.getSectionId() != null)
                .collect(Collectors.toMap(BizFabushiPost::getId, BizFabushiPost::getSectionId));
        if (postSection.isEmpty()) return null;
        Map<Long, Long> sectionBook = sectionMapper.selectByIds(new HashSet<>(postSection.values())).stream()
                .filter(s -> s.getBookId() != null)
                .collect(Collectors.toMap(com.aigicrm.module.fabushi.entity.BizFabushiSection::getId,
                        com.aigicrm.module.fabushi.entity.BizFabushiSection::getBookId));
        Set<Long> bookIds = postSection.values().stream().map(sectionBook::get).filter(Objects::nonNull).collect(Collectors.toSet());
        if (bookIds.isEmpty()) return null;
        Map<Long, String> bookCategory = bookMapper.selectByIds(bookIds).stream()
                .filter(b -> b.getCategoryCode() != null)
                .collect(Collectors.toMap(com.aigicrm.module.fabushi.entity.BizFabushiBook::getId,
                        com.aigicrm.module.fabushi.entity.BizFabushiBook::getCategoryCode));
        Map<String, Long> byCategory = new HashMap<>();
        reads.forEach(r -> {
            Long sec = postSection.get(r.getPostId());
            if (sec == null) return;
            Long book = sectionBook.get(sec);
            if (book == null) return;
            String cat = bookCategory.get(book);
            if (cat != null) byCategory.merge(cat, 1L, Long::sum);
        });
        return byCategory.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(e -> dictService.listDataByCode(DICT_FABUSHI_CATEGORY).stream()
                        .filter(d -> e.getKey().equals(d.getDictValue()))
                        .map(com.aigicrm.module.system.entity.SysDictData::getDictLabel)
                        .findFirst().orElse(e.getKey()))
                .orElse(null);
    }
}
