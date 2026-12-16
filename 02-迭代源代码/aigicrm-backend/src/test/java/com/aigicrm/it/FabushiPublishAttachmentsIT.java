package com.aigicrm.it;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 【TEST-GAP-PC-DEFECTS-DELTA-20261216 5b · 完整环境的钉】发帖时把附件一并带上：内容和附件同一次请求、同一个事务（2026-12-16）。
 * 底座的说明见 {@link AbstractControllerFullEnvIT}。
 *
 * <p>改之前：先发内容（一个请求），再逐个挂附件（每个一个请求、各自一个事务）。从第二个请求起任何一个失败——文件没了、
 * 不在法布施空间、超出分型限额、网络断——内容已经落库，留下一条没有附件（或缺几张）的内容；电脑端还会把失败再提示一遍，
 * 小程序端重试会再发一条重复的。</p>
 *
 * <p>改之后：POST /api/fabushi/posts 的请求体里可以带 attachments（每一项 fileId / fileType / durationSeconds）。
 * 任何一个附件不合法，整次发布回滚：内容那一行、排在它前面的好附件的行，都不留。事后追加的那个接口
 * （POST /{id}/attachments）照旧可用，两条路走同一套校验、限额合在一起数。</p>
 *
 * <p>夹具：一个带发布权限的账号，几个法布施空间的文件记录（磁盘上没有文件）、一个别的空间的。经接口发出来的内容和附件
 * 由用例登记给收尾；每条用例的文件和正文都不一样，互不串数。</p>
 */
class FabushiPublishAttachmentsIT extends AbstractControllerFullEnvIT {

    private static final String POSTS = "/api/fabushi/posts";
    private static final String ATTACHMENTS = "/attachments";
    private static final String IMAGE = "image";
    private static final LocalDateTime AT = LocalDateTime.of(2026, 5, 1, 9, 0);
    /** 库里不会有这个编号的文件 */
    private static final long NO_SUCH_FILE = 4_000_000_000L;

    private long author;

    @BeforeAll
    void seed() {
        author = userWith("发布-作者", "fabushi:view", "fabushi:create");
    }

    // ==================== 带进去的都落库 ====================

    @Test
    void attachmentsBroughtAtPublish_areWrittenWithThePost_inTheOrderGiven() throws Exception {
        long image = file("发布-图");
        long voice = file("发布-录音");
        Map<String, Object> body = suishi("带附件发布");
        body.put("attachments", List.of(attachment(image, IMAGE, null), attachment(voice, "audio", 12)));

        long postId = assertOk(publish(body), "带两个附件发一条随施").path("data").path("id").asLong(-1L);
        followCleanup(postId);

        assertEquals(1L, postsWritten("带附件发布"), "内容写进去了");
        assertEquals(List.of(image + "|0|null", voice + "|1|12"), attachmentRows(postId),
                "两个附件都挂在这条内容下，顺序和给的顺序一样，语音带着时长");

        JsonNode detail = assertOk(call(author, get(POSTS + "/" + postId)), "读这条内容的详情").path("data");
        assertEquals(List.of(image, voice), fileIds(detail.path("attachments")), "详情里读到这两个附件，顺序同上");
    }

    // ==================== 一个坏附件，整次发布回滚 ====================

    @Test
    void aBadAttachment_takesBackTheWholePublish_evenWhenValidOnesCameBeforeIt() throws Exception {
        long good = file("回滚-好附件");
        long elsewhere = file("回滚-别处的", "private");
        long voice = file("回滚-录音");

        Map<String, Object> missing = suishi("附件不存在");
        missing.put("attachments", List.of(attachment(good, IMAGE, null), attachment(NO_SUCH_FILE, IMAGE, null)));
        assertBusinessError(publish(missing), 404, 404, null, "文件不存在", "附件的文件不存在");

        Map<String, Object> wrongSpace = suishi("附件不在法布施空间");
        wrongSpace.put("attachments", List.of(attachment(good, IMAGE, null), attachment(elsewhere, IMAGE, null)));
        assertBusinessError(publish(wrongSpace), 400, 400, null, "附件须上传到法布施空间", "附件传在别的空间");

        Map<String, Object> tooLong = suishi("语音超长");
        tooLong.put("attachments", List.of(attachment(good, IMAGE, null), attachment(voice, "audio", 301)));
        assertBusinessError(publish(tooLong), 400, 400, null, "单段语音不得超过5分钟", "语音超过 5 分钟");

        Map<String, Object> wrongType = suishi("附件类型不合法");
        wrongType.put("attachments", List.of(attachment(good, IMAGE, null), attachment(voice, "pdf", null)));
        assertBusinessError(publish(wrongType), 400, 400, null, "附件类型或文件不合法", "附件类型不在三类里");

        for (String mark : List.of("附件不存在", "附件不在法布施空间", "语音超长", "附件类型不合法")) {
            assertEquals(0L, postsWritten(mark), "被拒的那一次（" + mark + "）没有留下内容");
        }
        assertEquals(0L, attachmentRowsOf(good), "排在坏附件前面的好附件也没有留下行——整次发布都回滚了");
        assertEquals(0L, attachmentRowsOf(elsewhere) + attachmentRowsOf(voice), "坏附件自己也没留下行");
    }

    @Test
    void overTheLimitOfOneType_isRefusedByThatTypesLimit_andNothingIsWritten() throws Exception {
        List<Long> pics = files(10, "限额");
        Map<String, Object> ten = suishi("随施十张");
        ten.put("attachments", eachType(pics, IMAGE));
        assertBusinessError(publish(ten), 400, 400, null, "图片已达上限9张", "随施带 10 张图");

        Map<String, Object> six = new LinkedHashMap<>();
        six.put("scopeType", "songdu");
        six.put("bookId", fx.fabushiBook(author, "IT夹具-" + fx.tag() + "-诵读用书", AT));
        six.put("title", "诵读");
        six.put("content", mark("诵读六张"));
        six.put("attachments", eachType(pics.subList(0, 6), IMAGE));
        assertBusinessError(publish(six), 400, 400, null, "图片已达上限5张", "诵读带 6 张图");

        assertEquals(0L, postsWritten("随施十张"), "随施超限：没有留下内容");
        assertEquals(0L, postsWritten("诵读六张"), "诵读超限：没有留下内容");
        assertEquals(0L, attachmentRowsOf(pics.get(0)), "超限那两次里排在后面的那几张之前的好图也没留下");

        // 恰好到上限：放行
        Map<String, Object> nine = suishi("随施九张");
        nine.put("attachments", eachType(pics.subList(0, 9), IMAGE));
        long postId = assertOk(publish(nine), "随施带 9 张").path("data").path("id").asLong(-1L);
        followCleanup(postId);
        assertEquals(9, attachmentRows(postId).size(), "9 张都挂上了");
    }

    @Test
    void withoutAttachments_publishingIsAsBefore_andAGarbledListIsRefused() throws Exception {
        long plain = assertOk(publish(suishi("不带附件")), "不带 attachments").path("data").path("id").asLong(-1L);
        followCleanup(plain);
        assertEquals(List.of(), attachmentRows(plain), "不带 attachments：没有附件行");

        Map<String, Object> empty = suishi("空附件");
        empty.put("attachments", List.of());
        long none = assertOk(publish(empty), "attachments 是空列表").path("data").path("id").asLong(-1L);
        followCleanup(none);
        assertEquals(List.of(), attachmentRows(none), "空列表：没有附件行");

        Map<String, Object> notAList = suishi("附件不是列表");
        notAList.put("attachments", "x");
        assertBusinessError(publish(notAList), 400, 400, null, "附件格式不合法", "attachments 不是列表");

        Map<String, Object> notObjects = suishi("附件项不是对象");
        notObjects.put("attachments", List.of(1));
        assertBusinessError(publish(notObjects), 400, 400, null, "附件格式不合法", "attachments 里有一项不是对象");

        assertEquals(0L, postsWritten("附件不是列表"), "写坏的附件列表：没有留下内容");
        assertEquals(0L, postsWritten("附件项不是对象"), "写坏的附件项：没有留下内容");
    }

    // ==================== 事后追加照旧，限额合在一起数 ====================

    @Test
    void attachmentsAddedLater_stillWork_andTheLimitCountsTheOnesBroughtAtPublish() throws Exception {
        List<Long> pics = files(8, "追加前");
        Map<String, Object> body = suishi("先带八张");
        body.put("attachments", eachType(pics, IMAGE));
        long postId = assertOk(publish(body), "带 8 张发布").path("data").path("id").asLong(-1L);
        followCleanup(postId);

        long ninth = file("第九张");
        assertOk(call(author, json(post(POSTS + "/" + postId + ATTACHMENTS), attachment(ninth, IMAGE, null))), "事后追加第 9 张");
        long tenth = file("第十张");
        assertBusinessError(call(author, json(post(POSTS + "/" + postId + ATTACHMENTS), attachment(tenth, IMAGE, null))),
                400, 400, null, "图片已达上限9张", "事后追加第 10 张——限额把带进来的 8 张也算在内");

        assertEquals(9, attachmentRows(postId).size(), "8 张带进来的 + 1 张事后追加的");
        assertEquals(ninth, count("SELECT file_id FROM biz_fabushi_post_attachment WHERE post_id = ? AND sort_order = 8", postId),
                "事后追加的那张排在最后");
    }

    // ==================== 夹具与取数 ====================

    private String mark(String tail) {
        return "IT夹具-" + fx.tag() + "-" + tail;
    }

    /** 一条法布施空间的文件记录（scope 可以换成别的空间） */
    private long file(String tail) {
        return file(tail, "fabushi");
    }

    private long file(String tail, String scope) {
        return fx.file(author, scope, mark(tail) + ".png", AT);
    }

    private List<Long> files(int howMany, String tail) {
        List<Long> ids = new ArrayList<>();
        for (int i = 1; i <= howMany; i++) {
            ids.add(file(tail + "-" + i));
        }
        return ids;
    }

    /** 一条随施的请求体：不设标题、不挂书 */
    private Map<String, Object> suishi(String tail) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("scopeType", "suishi");
        body.put("content", mark(tail));
        return body;
    }

    private static Map<String, Object> attachment(long fileId, String fileType, Integer durationSeconds) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("fileId", fileId);
        item.put("fileType", fileType);
        if (durationSeconds != null) {
            item.put("durationSeconds", durationSeconds);
        }
        return item;
    }

    private static List<Map<String, Object>> eachType(List<Long> fileIds, String fileType) {
        return fileIds.stream().map(id -> attachment(id, fileType, null)).toList();
    }

    private Reply publish(Map<String, Object> body) throws Exception {
        return call(author, json(post(POSTS), body));
    }

    /** 经接口发出来的内容：它和它名下的附件行由用例登记给收尾（后登记的先删，所以先登记内容、再登记附件） */
    private void followCleanup(long postId) {
        fx.cleanupLater("biz_fabushi_post", postId);
        for (Long id : appJdbc.queryForList("SELECT id FROM biz_fabushi_post_attachment WHERE post_id = ?", Long.class, postId)) {
            fx.cleanupLater("biz_fabushi_post_attachment", id);
        }
    }

    private long postsWritten(String tail) {
        return count("SELECT COUNT(*) FROM biz_fabushi_post WHERE user_id = ? AND content = ?", author, mark(tail));
    }

    private long attachmentRowsOf(long fileId) {
        return count("SELECT COUNT(*) FROM biz_fabushi_post_attachment WHERE file_id = ?", fileId);
    }

    /** 一条内容名下的附件行：「文件编号|第几条|时长」，按第几条排 */
    private List<String> attachmentRows(long postId) {
        return appJdbc.queryForList("SELECT CONCAT_WS('|', file_id, sort_order, IFNULL(duration_seconds, 'null')) "
                + "FROM biz_fabushi_post_attachment WHERE post_id = ? ORDER BY sort_order", String.class, postId);
    }

    /** 详情里附件这一段的文件编号，按出现的先后 */
    private static List<Long> fileIds(JsonNode attachments) {
        List<Long> ids = new ArrayList<>();
        for (JsonNode item : attachments) {
            ids.add(item.path("fileId").asLong());
        }
        return ids;
    }
}
