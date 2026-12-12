package com.aigicrm.it;

import com.aigicrm.module.fabushi.controller.FabushiPostController;
import com.aigicrm.module.fabushi.controller.FabushiRecitationController;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * 【FABUSHI-DELTA-20261212 · 完整环境的钉】法布施内容和复诵两个接口在真应用上端到端打一遍（2026-12-12）。
 * 底座和几类断言的说明见 {@link AbstractControllerFullEnvIT}。
 *
 * <p>C6（内容列表的两个可选项，不传就是原来的样子）：登记两个接口各有哪些路径；
 * {@code owner=others} 在真库上确实不含自己的、{@code owner=me} 只有自己的；
 * 25 条同一秒的内容按「前至后」翻页不重不漏；都不传时和原来一样（自己的和别人的都在、最新在前）；
 * 传错回 400；没有查看权限码回 403。</p>
 *
 * <p>夹具：两个账号，本人 25 条同一秒的内容、别人 1 条晚一秒的，都是诵读这一类。筛选带上本次运行的标记，只命中这两个人发的内容
 * （两个人的名字里也带着这个标记，按关键词搜会连他们发的一起命中）。都走夹具直接放进库里，收尾时整份删掉。</p>
 */
class FabushiContentFullEnvIT extends AbstractControllerFullEnvIT {

    private static final String POSTS = "/api/fabushi/posts";
    private static final String VIEW = "fabushi:view";
    private static final String CREATE = "fabushi:create";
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
