package com.aigicrm.it;

import com.aigicrm.module.fabushi.controller.FabushiPostController;
import com.aigicrm.module.fabushi.controller.FabushiRecitationController;
import com.aigicrm.module.fabushi.controller.FabushiStatsController;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 【FABUSHI-DELTA-20261212 · 完整环境的钉】法布施内容和复诵两个接口在真应用上端到端打一遍（2026-12-12）。
 * 底座和几类断言的说明见 {@link AbstractControllerFullEnvIT}。
 *
 * <p>C6（内容列表的两个可选项，不传就是原来的样子）：登记两个接口各有哪些路径；
 * {@code owner=others} 在真库上确实不含自己的、{@code owner=me} 只有自己的；
 * 25 条同一秒的内容按「前至后」翻页不重不漏；都不传时和原来一样（自己的和别人的都在、最新在前）；
 * 传错回 400；没有查看权限码回 403。</p>
 *
 * <p>C7（成员榜加「天数」）：统计接口的路径登记；真库上成员榜的天数按发布日算，已下架的内容不进天数；个人统计的天数同样按发布日算。</p>
 *
 * <p>C10（删评论、复诵删除放宽）：多登记一条「删评论」；本人删自己的语音评论后库里那一行标了删除、录音标了删除、回收站多一行、
 * 操作日志多一行；内容管理员能删别人的评论和复诵，录音进管理员自己的回收站；没有管理权限的删别人的回 403、库里没变；
 * 配了「禁止删除」规则的人被动作守卫拦下回 403、动作没执行、不进操作日志。</p>
 *
 * <p>片 8 · 缺陷②（个人统计的「收评论」）：真库上「收到的评论」数的是我的已发布内容下面的评论——删掉的不算、已下架内容下面的不算，
 * 不是「我发出去的评论」；没发过内容的人是 0。</p>
 *
 * <p>夹具：C6 用两个账号，本人 25 条同一秒的内容、别人 1 条晚一秒的，都是诵读这一类。筛选带上本次运行的标记，只命中这两个人发的内容
 * （两个人的名字里也带着这个标记，按关键词搜会连他们发的一起命中）。C7、C10 的夹具用别的类型（随施、再读一本），互不影响。
 * 内容都走夹具直接放进库里，收尾时整份删掉；回收站里替这几段录音写的行由用例自己登记给收尾。</p>
 */
class FabushiContentFullEnvIT extends AbstractControllerFullEnvIT {

    private static final String POSTS = "/api/fabushi/posts";
    private static final String STATS = "/api/fabushi/stats";
    private static final String VIEW = "fabushi:view";
    private static final String CREATE = "fabushi:create";
    private static final String MANAGE = "fabushi:content:manage";
    /** 同一秒的内容造几条：每页 10 条要翻 3 页 */
    private static final int TIED = 25;
    /** 每页几条 */
    private static final int PAGE_SIZE = 10;
    /** 这一批内容都落在这一秒：按时间分不出先后，翻页看的是编号兜底和方向 */
    private static final LocalDateTime SAME_SECOND = LocalDateTime.of(2026, 2, 1, 9, 0, 0);

    private long me;
    private long other;
    private long outsider;
    /** 本人发的那 25 条同一秒的内容的编号，按建的先后 */
    private final List<Long> tied = new ArrayList<>();
    private long otherPost;

    @BeforeAll
    void seed() {
        me = userWith("内容-本人", VIEW, CREATE);
        other = userWith("内容-别人", VIEW, CREATE);
        outsider = userWith("内容-无权限");
        for (int i = 1; i <= TIED; i++) {
            tied.add(fx.fabushiPost(me, "songdu", "IT夹具-" + fx.tag() + "-同一秒-" + i, SAME_SECOND));
        }
        otherPost = fx.fabushiPost(other, "songdu", "IT夹具-" + fx.tag() + "-别人的", SAME_SECOND.plusSeconds(1));
    }

    // ==================== 登记 ====================

    @Test
    void registeredEndpoints_ofBothControllers_areExactlyTheRecordedOnes() {
        assertEndpoints(FabushiPostController.class,
                "DELETE /api/fabushi/posts/{id}=deleteOwn",
                "DELETE /api/fabushi/posts/{id}/comments/{cid}=removeComment",
                "DELETE /api/fabushi/posts/{postId}/attachments/{attachmentId}=removeAttachment",
                "GET /api/fabushi/posts=page",
                "GET /api/fabushi/posts/deleted=deletedPage",
                "GET /api/fabushi/posts/{id}=detail",
                "GET /api/fabushi/posts/{id}/comments=listComments",
                "POST /api/fabushi/posts=create",
                "POST /api/fabushi/posts/{id}/attachments=addAttachment",
                "POST /api/fabushi/posts/{id}/comments=addComment",
                "POST /api/fabushi/posts/{id}/like=toggleLike",
                "PUT /api/fabushi/posts/{id}=updateOwn",
                "PUT /api/fabushi/posts/{id}/offline=offline",
                "PUT /api/fabushi/posts/{id}/restore=restore",
                "PUT /api/fabushi/posts/{id}/restore-deleted=restoreDeleted");
        assertEndpoints(FabushiRecitationController.class,
                "DELETE /api/fabushi/posts/{id}/recitations/{rid}=remove",
                "GET /api/fabushi/posts/{id}/recitations=list",
                "POST /api/fabushi/posts/{id}/recitations=create");
    }

    // ==================== C6：只看谁的、哪个方向 ====================

    @Test
    void ownerOthers_leavesOutTheViewersOwnRows() throws Exception {
        // 本人看别人的：只剩别人那一条
        JsonNode seenByMe = list(me, query("owner", "others")).path("data");
        assertEquals(1, seenByMe.path("total").asLong(-1), "本人看「别人的」：自己那 25 条都不在");
        assertEquals(List.of(otherPost), ids(seenByMe.path("records")), "本人看「别人的」：只有别人发的那一条");

        // 别人看「别人的」：25 条全是本人的，一条都不是他自己的
        JsonNode seenByOther = list(other, query("owner", "others", "size", String.valueOf(TIED))).path("data");
        assertEquals(TIED, seenByOther.path("total").asLong(-1), "别人看「别人的」：恰好是本人那 25 条");
        for (JsonNode row : seenByOther.path("records")) {
            assertEquals(me, row.path("userId").asLong(-1), "「别人的」里出现的内容都应是本人发的");
            assertNotEquals(other, row.path("userId").asLong(-1), "「别人的」里不应有自己发的");
        }
    }

    @Test
    void ownerMe_showsOnlyTheViewersOwnRows() throws Exception {
        JsonNode data = list(other, query("owner", "me")).path("data");

        assertEquals(1, data.path("total").asLong(-1), "只看自己的：本人那 25 条不算");
        assertEquals(List.of(otherPost), ids(data.path("records")), "只看自己的：只有自己发的那一条");
    }

    @Test
    void ascendingOrder_walksTheSameSecondRowsOldestFirst_withoutRepeatsOrGaps() throws Exception {
        List<Long> walked = new ArrayList<>();
        long total = -1;
        for (int page = 1; page <= (TIED + PAGE_SIZE - 1) / PAGE_SIZE; page++) {
            MultiValueMap<String, String> params = query("owner", "me", "order", "asc", "size", String.valueOf(PAGE_SIZE));
            params.add("current", String.valueOf(page));
            JsonNode data = list(me, params).path("data");
            total = data.path("total").asLong(-1);
            walked.addAll(ids(data.path("records")));
        }
        assertEquals(TIED, total, "只看自己的：恰好是那 25 条");
        List<Long> oldestFirst = new ArrayList<>(tied);
        Collections.sort(oldestFirst);
        assertEquals(oldestFirst, walked, "同一秒的 25 条按「前至后」翻到底：编号从小到大，不重不漏");
    }

    @Test
    void noOwnerNoOrder_showsEverybody_newestFirst_asItAlwaysDid() throws Exception {
        JsonNode data = list(me, query("size", String.valueOf(PAGE_SIZE))).path("data");

        assertEquals(TIED + 1, data.path("total").asLong(-1), "不传 owner：自己的和别人的都在");
        // 别人的那一条晚一秒，最新在前就是它排第一；后面是本人那 25 条，编号从大到小
        List<Long> newestFirst = new ArrayList<>();
        newestFirst.add(otherPost);
        for (long id : tied.reversed()) {
            newestFirst.add(id);
        }
        assertEquals(newestFirst.subList(0, PAGE_SIZE), ids(data.path("records")), "不传 order：最新在前，同一秒里编号大的在前");
    }

    @Test
    void aBadOwnerOrOrder_isRefused_asABadRequest() throws Exception {
        assertBusinessError(call(me, get(POSTS).params(query("owner", "everyone"))),
                400, 400, null, "owner 取值不合法", "owner 传错");
        assertBusinessError(call(me, get(POSTS).params(query("order", "newest"))),
                400, 400, null, "order 取值不合法", "order 传错");
    }

    @Test
    void aUserWithoutTheViewCode_isDenied() throws Exception {
        assertDeniedByPermission(call(outsider, get(POSTS).params(query("owner", "others"))), "没有权限码的人读内容列表");
    }

    // ==================== C7：月统计的「天数」 ====================

    /** 统计接口在这里只钉了「下架的不进天数」那一条读接口，它的路径也一并登记 */
    @Test
    void registeredEndpoints_ofTheStatsController_areExactlyTheRecordedOnes() {
        assertEndpoints(FabushiStatsController.class,
                "GET /api/fabushi/stats/dashboard=dashboard",
                "GET /api/fabushi/stats/export=export",
                "GET /api/fabushi/stats/monthly=monthly",
                "GET /api/fabushi/stats/monthly/export=monthlyExport",
                "GET /api/fabushi/stats/personal=personal",
                "GET /api/fabushi/stats/team=team");
    }

    /** 【FABUSHI-DELTA-20261212 C7 · R7a · D7】真库上：个人统计的「天数」按发布日算（同一天发多条算 1 天），条数照旧按条数。
     *  个人统计只看当月（没有月份入参），所以夹具按运行当天造：今天两条随施、一条诵读，本月更早的一天再一条随施——
     *  运行当天正好是 1 号时没有更早的日子，条数和天数的期望跟着变。这一个账号只在这里用 */
    @Test
    void personalStats_monthDays_countOnePerDay_postCountsStayPerPost() throws Exception {
        long poster = userWith("个人月统计-发布人", VIEW);
        LocalDateTime today = LocalDate.now().atTime(8, 0);
        LocalDateTime earlier = today.minusDays(1);
        boolean earlierIsThisMonth = !earlier.isBefore(today.withDayOfMonth(1));
        String mark = "IT夹具-" + fx.tag() + "-个人月统计-";
        fx.fabushiPost(poster, "suishi", mark + "1", today);
        fx.fabushiPost(poster, "suishi", mark + "2", today.plusHours(4));
        if (earlierIsThisMonth) fx.fabushiPost(poster, "suishi", mark + "3", earlier);
        fx.fabushiPost(poster, "songdu", mark + "诵读", today);

        JsonNode data = assertOk(call(poster, get(STATS + "/personal")), "读个人统计").path("data");

        long suishiPosts = earlierIsThisMonth ? 3 : 2;
        assertEquals(suishiPosts, data.path("monthSuishi").asLong(-1), "随施条数：发了几条就是几条");
        assertEquals(suishiPosts - 1, data.path("monthSuishiDays").asLong(-1), "随施天数：同一天发多条算 1 天（今天算 1 天，本月更早的那天再算 1 天）");
        assertEquals(1L, data.path("monthSongduDays").asLong(-1), "诵读天数：三类各算各的");
        assertEquals(0L, data.path("monthZaiduDays").asLong(-1), "没发过的那一类是 0");
    }

    /** 【FABUSHI-DELTA-20261212 C7 · R7a · D6】真库上：成员榜的「天数」按发布日算（同一天发多条算 1 天）；经接口下架的内容不进天数、也不进条数。
     *  夹具用「随施」这一类，和上面列表用例的诵读内容隔开 */
    @Test
    void offlineContent_isNotCountedInTheDays() throws Exception {
        long poster = userWith("月统计-发布人", VIEW);
        long manager = userWith("月统计-管理员", VIEW, MANAGE);
        // 读月报的用系统管理员：不限可见范围，成员榜里一定有这个发布人
        long reader = adminIn(company, "月统计-看板", "fabushi:stats:view");
        // 二日两条（算 1 天）、三日一条（1 天）；六日一条随后下架——在的话会是第 3 天
        LocalDateTime second = LocalDateTime.of(2026, 2, 2, 10, 0);
        String mark = "IT夹具-" + fx.tag() + "-月统计-";
        fx.fabushiPost(poster, "suishi", mark + "1", second);
        fx.fabushiPost(poster, "suishi", mark + "2", second.plusHours(5));
        fx.fabushiPost(poster, "suishi", mark + "3", second.plusDays(1));
        long taken = fx.fabushiPost(poster, "suishi", mark + "要下架", second.plusDays(4));
        assertOk(call(manager, json(put(POSTS + "/" + taken + "/offline"), Map.of("reason", mark + "测试下架"))), "下架一条内容");

        JsonNode row = null;
        for (JsonNode candidate : assertOk(call(reader, get(STATS + "/monthly").param("month", "2026-02")), "读月报")
                .path("data").path("ranking")) {
            if (candidate.path("userId").asLong(-1) == poster) {
                row = candidate;
            }
        }

        assertNotNull(row, "成员榜里应有这个发布人（读的人是系统管理员，不限范围）");
        assertEquals(2L, row.path("suishiDays").asLong(-1), "随施天数：二日（两条算 1 天）+ 三日 = 2 天；六日那条已下架不算（算了就是 3）");
        assertEquals(3L, row.path("suishiCount").asLong(-1), "条数：只算还在发布的 3 条");
        assertEquals(0L, row.path("songduDays").asLong(-1), "没发过的那一类是 0");
    }

    // ==================== 片 8 · 缺陷②：个人统计的「收评论」 ====================

    /** 【FABUSHI-DELTA-20261212 片 8 · 缺陷②】真库上：「收评论」数的是我的已发布内容下面的评论，不是「我发出去的评论」。
     *  作者发三条随施：第一条下面三条评论（管理员删掉一条，剩两条）、第二条下面一条评论（内容随后下架）、第三条没有；
     *  作者去评论人的一条内容下评论了一条。两个人的「收到的」和「发出的」都不相等——错读成哪一个都对不上。
     *  另外看一个没发过内容的人：是 0，不报错。账号只在这一条用例里用 */
    @Test
    void personalStats_commentsReceived_countsTheCommentsUnderMyPublishedContent_notTheOnesIPosted() throws Exception {
        // 局部变量不叫 author：这个类里已经有一个同名字段（下面删评论那几条用的），重名 Sonar 会报
        long writer = userWith("收评论-作者", VIEW, CREATE);
        long commenter = userWith("收评论-评论人", VIEW, CREATE);
        long manager = userWith("收评论-管理员", VIEW, MANAGE);
        long newcomer = userWith("收评论-新人", VIEW);
        LocalDateTime at = LocalDateTime.of(2026, 3, 1, 9, 0);
        String mark = "IT夹具-" + fx.tag() + "-收评论-";
        long first = fx.fabushiPost(writer, "suishi", mark + "一", at);
        long second = fx.fabushiPost(writer, "suishi", mark + "二", at.plusHours(1));
        fx.fabushiPost(writer, "suishi", mark + "三", at.plusHours(2));
        long removed = fx.fabushiComment(first, commenter, "text", null);
        fx.fabushiComment(first, commenter, "text", null);
        fx.fabushiComment(first, commenter, "text", null);
        fx.fabushiComment(second, commenter, "text", null);
        assertOk(call(manager, delete(POSTS + "/" + first + "/comments/" + removed)), "管理员删掉一条评论");
        assertOk(call(manager, json(put(POSTS + "/" + second + "/offline"), Map.of("reason", mark + "测试下架"))), "下架一条内容");
        fx.fabushiComment(fx.fabushiPost(commenter, "suishi", mark + "评论人的", at.plusHours(3)), writer, "text", null);

        JsonNode mine = assertOk(call(writer, get(STATS + "/personal")), "作者读个人统计").path("data");
        JsonNode theirs = assertOk(call(commenter, get(STATS + "/personal")), "评论人读个人统计").path("data");
        JsonNode fresh = assertOk(call(newcomer, get(STATS + "/personal")), "没发过内容的人读个人统计").path("data");

        assertEquals(2L, mine.path("commentsReceived").asLong(-1), "作者收到的评论：第一条下面删剩的两条；已下架那条下面的不算（算了就是 3）");
        assertEquals(1L, mine.path("myComments").asLong(-1), "作者发出的评论：他去评论人那里评论的那一条——改之前「收评论」显示的是这个数");
        assertEquals(1L, theirs.path("commentsReceived").asLong(-1), "评论人收到的评论：只有作者去他那里评论的那一条");
        assertEquals(3L, theirs.path("myComments").asLong(-1), "评论人发出的评论：删剩的两条 + 已下架内容下面的那一条");
        assertEquals(0L, fresh.path("commentsReceived").asLong(-1), "没发过内容的人：收到的评论是 0（没有内容编号，拼不出 IN 也不报错）");
        assertEquals(0L, fresh.path("myComments").asLong(-1), "没发过内容的人：发出的评论也是 0");
    }

    // ==================== C10：删评论、删复诵——本人或内容管理员 ====================

    private static final String RECITE = "复诵移除";
    private static final String COMMENT = "语音评论删除";
    private long author;
    private long speaker;
    private long moderator;
    private long stranger;
    private long viewOnly;
    private long denied;

    /** 这几条用例共用的账号：规则要在这个人第一次调接口之前绑好（见底座的说明），所以放在用例自己里、按需建一次 */
    private void seedRemoval() {
        if (author != 0) return;
        author = userWith("删除-作者", VIEW, CREATE);
        speaker = userWith("删除-评论人", VIEW, CREATE);
        moderator = userWith("删除-管理员", VIEW, CREATE, MANAGE);
        stranger = userWith("删除-普通人", VIEW, CREATE);
        viewOnly = userWith("删除-只读", VIEW);
        denied = userWith("删除-守卫", VIEW, CREATE);
        // 动作守卫认的实体名是「控制器类名去掉 Controller、首字母小写」：删评论在内容控制器里，删复诵在复诵控制器里
        denyActions(denied, "删除-守卫-评论", "fabushiPost", "delete");
        denyActions(denied, "删除-守卫-复诵", "fabushiRecitation", "delete");
    }

    /** 一条「再读一本」的内容，挂在作者名下（和上面列表、月统计用例的夹具隔开） */
    private long postForRemoval() {
        return fx.fabushiPost(author, "zaidu", "IT夹具-" + fx.tag() + "-删除用", LocalDateTime.of(2026, 5, 1, 9, 0));
    }

    /** 一段录音的文件记录（法布施空间），归 uploader */
    private long recording(long uploader, String mark) {
        return fx.file(uploader, "fabushi", "IT夹具-" + fx.tag() + "-" + mark + ".mp3", LocalDateTime.of(2026, 5, 1, 9, 30));
    }

    /** 回收站里这个文件的那几行登记给收尾（经接口替我们写的，夹具自己不知道编号） */
    private void recycleBinRowsFollowCleanup(long fileId) {
        for (Long id : appJdbc.queryForList("SELECT id FROM biz_recycle_bin WHERE biz_type = 'file' AND biz_id = ?", Long.class, fileId)) {
            fx.cleanupLater("biz_recycle_bin", id);
        }
    }

    @Test
    void removingOwnAudioComment_deletesTheRowAndTheRecording_addsARecycleBinRow_andIsLogged() throws Exception {
        seedRemoval();
        long post = postForRemoval();
        long voice = recording(speaker, "语音-自删");
        long comment = fx.fabushiComment(post, speaker, "audio", voice);
        long logs = logCount(speaker);

        JsonNode data = assertOk(call(speaker, delete(POSTS + "/" + post + "/comments/" + comment)), "本人删自己的语音评论").path("data");

        assertEquals(comment, data.path("id").asLong(-1), "返回被删的那条评论的编号");
        assertEquals(1L, count("SELECT deleted FROM biz_fabushi_comment WHERE id = ?", comment), "评论那一行标了删除");
        assertEquals(1L, count("SELECT deleted FROM biz_file WHERE id = ? AND deleted_by = ?", voice, speaker), "录音标了删除，删除人是本人");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_recycle_bin WHERE biz_type = 'file' AND biz_id = ? AND reason = ? AND deleted_by = ?",
                voice, COMMENT, speaker), "回收站多一行，原因写「语音评论删除」");
        assertEquals(logs + 1, logCount(speaker), "删评论进操作日志");
        recycleBinRowsFollowCleanup(voice);
    }

    @Test
    void aContentManager_mayRemoveSomebodyElsesCommentAndRecitation_theRecordingsGoToTheManagersRecycleBin() throws Exception {
        seedRemoval();
        long post = postForRemoval();
        long commentVoice = recording(speaker, "语音-被管理员删的评论");
        long comment = fx.fabushiComment(post, speaker, "audio", commentVoice);
        long recitationVoice = recording(speaker, "语音-被管理员删的复诵");
        long recitation = fx.fabushiRecitation(post, speaker, recitationVoice);

        // 复诵放在前面：改之前管理员删别人的复诵是 403（只有发布权限过不了门），「先红」要落在这一句上
        assertOk(call(moderator, delete(POSTS + "/" + post + "/recitations/" + recitation)), "管理员删别人的复诵");
        assertOk(call(moderator, delete(POSTS + "/" + post + "/comments/" + comment)), "管理员删别人的语音评论");

        assertEquals(1L, count("SELECT deleted FROM biz_fabushi_comment WHERE id = ?", comment), "评论那一行标了删除");
        assertEquals(1L, count("SELECT deleted FROM biz_fabushi_recitation WHERE id = ?", recitation), "复诵那一行标了删除");
        assertEquals(2L, count("SELECT COUNT(*) FROM biz_file WHERE id IN (?, ?) AND deleted = 1 AND deleted_by = ?",
                commentVoice, recitationVoice, moderator), "两段录音都标了删除，删除人是管理员（录音进的是管理员自己的回收站）");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_recycle_bin WHERE biz_type = 'file' AND biz_id = ? AND reason = ? AND deleted_by = ?",
                commentVoice, COMMENT, moderator), "评论的录音在回收站里，是管理员删的");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_recycle_bin WHERE biz_type = 'file' AND biz_id = ? AND reason = ? AND deleted_by = ?",
                recitationVoice, RECITE, moderator), "复诵的录音在回收站里，是管理员删的");
        recycleBinRowsFollowCleanup(commentVoice);
        recycleBinRowsFollowCleanup(recitationVoice);
    }

    /**
     * 系统管理员也能删别人的评论和复诵，录音进自己（删除人）的回收站。
     * 这一条只说明「系统管理员走全程没问题」：admin 角色在迁移链里就带着全部法布施权限码（含内容管理），
     * 所以这里的系统管理员同时持有内容管理码——「只凭管理员身份、没有内容管理码」在完整环境里造不出来，由 FabushiRemovalDoorTest 钉。
     */
    @Test
    void aSystemAdministrator_canRemoveSomebodyElses_commentAndRecitation() throws Exception {
        seedRemoval();
        long superAdmin = adminIn(company, "删除-超管", VIEW, CREATE);
        long post = postForRemoval();
        long voice = recording(speaker, "语音-被系统管理员删的复诵");
        long comment = fx.fabushiComment(post, speaker, "text", null);
        long recitation = fx.fabushiRecitation(post, speaker, voice);

        // 同上：复诵在前
        assertOk(call(superAdmin, delete(POSTS + "/" + post + "/recitations/" + recitation)), "系统管理员删别人的复诵");
        assertOk(call(superAdmin, delete(POSTS + "/" + post + "/comments/" + comment)), "系统管理员删别人的评论");

        assertEquals(1L, count("SELECT deleted FROM biz_fabushi_comment WHERE id = ?", comment), "评论那一行标了删除");
        assertEquals(1L, count("SELECT deleted FROM biz_fabushi_recitation WHERE id = ?", recitation), "复诵那一行标了删除");
        assertEquals(1L, count("SELECT deleted FROM biz_file WHERE id = ? AND deleted = 1 AND deleted_by = ?",
                voice, superAdmin), "录音标了删除，删除人是系统管理员");
        recycleBinRowsFollowCleanup(voice);
    }

    @Test
    void aUserWithoutManagePermission_cannotRemoveSomebodyElses_andNothingChanges() throws Exception {
        seedRemoval();
        long post = postForRemoval();
        long voice = recording(speaker, "语音-删不掉的复诵");
        long comment = fx.fabushiComment(post, speaker, "text", null);
        long recitation = fx.fabushiRecitation(post, speaker, voice);

        assertBusinessError(call(stranger, delete(POSTS + "/" + post + "/comments/" + comment)),
                403, 403, null, "只能删除自己的评论", "没有管理权限的人删别人的评论");
        assertBusinessError(call(stranger, delete(POSTS + "/" + post + "/recitations/" + recitation)),
                403, 403, null, "只能移除自己的复诵", "没有管理权限的人删别人的复诵");
        assertDeniedByPermission(call(viewOnly, delete(POSTS + "/" + post + "/comments/" + comment)), "只有查看权限的人删评论");
        assertDeniedByPermission(call(viewOnly, delete(POSTS + "/" + post + "/recitations/" + recitation)), "只有查看权限的人删复诵");

        assertEquals(0L, count("SELECT deleted FROM biz_fabushi_comment WHERE id = ?", comment), "评论还在");
        assertEquals(0L, count("SELECT deleted FROM biz_fabushi_recitation WHERE id = ?", recitation), "复诵还在");
        assertEquals(0L, count("SELECT deleted FROM biz_file WHERE id = ?", voice), "录音还在");
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_recycle_bin WHERE biz_type = 'file' AND biz_id = ?", voice), "回收站里没有它");
    }

    @Test
    void aUserWithADenyRule_isStoppedByTheActionGuard_andNothingIsRemoved() throws Exception {
        seedRemoval();
        long post = postForRemoval();
        long voice = recording(denied, "语音-守卫");
        long comment = fx.fabushiComment(post, denied, "text", null);
        long recitation = fx.fabushiRecitation(post, denied, voice);
        long logs = logCount(denied);

        assertDeniedByGuard(call(denied, delete(POSTS + "/" + post + "/comments/" + comment)), "delete", "配了禁止删除的人删自己的评论");
        assertDeniedByGuard(call(denied, delete(POSTS + "/" + post + "/recitations/" + recitation)), "delete", "配了禁止删除的人删自己的复诵");

        assertEquals(0L, count("SELECT deleted FROM biz_fabushi_comment WHERE id = ?", comment), "被守卫拦下了，评论还在");
        assertEquals(0L, count("SELECT deleted FROM biz_fabushi_recitation WHERE id = ?", recitation), "被守卫拦下了，复诵还在");
        assertEquals(0L, count("SELECT deleted FROM biz_file WHERE id = ?", voice), "被守卫拦下了，录音还在");
        assertEquals(logs, logCount(denied), "被守卫拦下的调用不进操作日志");
    }

    // ==================== 取数 ====================

    /** 列表的筛选：只看诵读这一类，带上本次运行的标记（只命中名字里带着这个标记的夹具账号发的内容——按关键词搜会连他们发的一起命中）。
     *  按类型隔开：这几条列表用例只看诵读；后面往这个类里加的夹具用别的类型，互不影响。key、value 成对 */
    private MultiValueMap<String, String> query(String... pairs) {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("scopeType", "songdu");
        params.add("keyword", "IT夹具-" + fx.tag() + "-");
        for (int i = 0; i < pairs.length; i += 2) {
            params.add(pairs[i], pairs[i + 1]);
        }
        return params;
    }

    private JsonNode list(long userId, MultiValueMap<String, String> params) throws Exception {
        return assertOk(call(userId, get(POSTS).params(params)), "读内容列表");
    }
}
