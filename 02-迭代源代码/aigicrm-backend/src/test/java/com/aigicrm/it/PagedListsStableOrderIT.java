package com.aigicrm.it;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * 【LIST-ORDER-TIEBREAK-DELTA-20261208】八个分页列表在真库上验证「排序键并列时翻页不漏行」。
 *
 * <p>这些列表原先都只按创建时间倒序排，没有唯一兜底键。同一秒写入的行一多，一页页翻到底就会漏行、重行，
 * 页面上显示的总数却是对的。客户列表上的同一个问题由
 * {@link CustomerListExportParityIT#pagingShowsEveryCustomerCreatedInTheSameSecond()} 去钉，根因与实测记在变更单里。</p>
 *
 * <p>每个列表造 {@value #TIED} 条创建时间完全相同的数据，由数据的主人按电脑端与小程序各自实际用的页长、
 * 通过真实接口翻到底：翻到底看到的编号去重后应恰好等于总数。八个列表是：操作日志、文件列表、分享给我、提醒、
 * 我的申请、公海捞取记录、法布施书目、法布施内容。</p>
 *
 * <p>并列得少不会触发，所以一次造几百条；触发与否还取决于数据库当时的执行计划——排序加兜底键之前，
 * 哪些列表复现得了、哪些没有，记在变更单的实施记录里。</p>
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PagedListsStableOrderIT extends AbstractRealDbIT {

    private static final int TYPE_COMPANY = 1;
    private static final int TYPE_REGION = 2;
    private static final int TYPE_OFFICE = 3;
    private static final int TYPE_DEPT = 4;
    /** 每个列表造多少条同一秒的数据 */
    private static final int TIED = 600;
    private static final LocalDateTime SAME_SECOND = LocalDateTime.of(2026, 3, 1, 9, 0, 0);
    /** 夹具名字里共有的词，用来把它们单独筛出来 */
    private static final String MARK = "同秒";

    /** 一个列表怎么验：接口地址、固定不变的筛选参数、各端实际用的页长 */
    private record ListSpec(String path, MultiValueMap<String, String> filter, int... pageSizes) {
    }

    private ItFixtures fx;
    private String token;

    /** 列表名 → 怎么调 */
    private final Map<String, ListSpec> specs = new LinkedHashMap<>();
    /** 列表名 → 翻到底应当看到的全部编号 */
    private final Map<String, Set<Long>> expected = new LinkedHashMap<>();

    @BeforeAll
    void seed() throws Exception {
        fx = newFixtures();
        fx.ensureMainGroup();
        long company = fx.dept("公司", 0, TYPE_COMPANY);
        long region = fx.dept("大区", company, TYPE_REGION);
        long office = fx.dept("办事处", region, TYPE_OFFICE);
        long dept = fx.dept("部门", office, TYPE_DEPT);
        // 这几份数据的主人：登录以后每个列表里恰好只有它自己的数据
        long me = fx.user("视角", dept, office, null);
        long colleague = fx.user("同事", dept, office, null);
        ItFixtures.Role role = fx.role("视角", "self");
        for (String permission : List.of("customer:view", "system:log:view", "file:view", "reminder:view",
                "approval:view", "sea:view", "fabushi:view")) {
            fx.grantPermission(role, permission);
        }
        fx.grantRole(me, role);
        String myUsername = fx.usernameOf(me);
        token = login(fx, myUsername);

        // ---- 操作日志：模块名单独取一个值，只筛出这一批。只有电脑端有这个页面，每页 15 条 ----
        String logModule = "IT夹具-" + fx.tag();
        Set<Long> rows = new TreeSet<>();
        for (int i = 1; i <= TIED; i++) {
            rows.add(fx.logRow(me, myUsername, logModule, "IT夹具-" + MARK + "-" + i, SAME_SECOND));
        }
        expect("操作日志", "/api/system/logs", params("module", logModule), rows, 15);

        // ---- 文件列表（私人空间里本人上传的）：电脑端每页 30 条，小程序 10 条 ----
        rows = new TreeSet<>();
        for (int i = 1; i <= TIED; i++) {
            rows.add(fx.file(me, "private", "IT夹具-" + MARK + "-" + i, SAME_SECOND));
        }
        expect("文件列表", "/api/file/list", params("scope", "private", "keyword", MARK), rows, 30, 10);

        // ---- 分享给我（同事上传、分享给本人；本人的私人列表里不出现它们） ----
        rows = new TreeSet<>();
        for (int i = 1; i <= TIED; i++) {
            long fileId = fx.file(colleague, "private", "IT夹具-分享" + MARK + "-" + i, SAME_SECOND);
            fx.fileShare(fileId, colleague, me);
            rows.add(fileId);
        }
        expect("分享给我", "/api/file/shared-to-me", params(), rows, 30, 10);

        // ---- 提醒：电脑端每页 15 条，小程序 10 条 ----
        long customer = fx.customer("提醒的客户", me, dept, office, region);
        rows = new TreeSet<>();
        for (int i = 1; i <= TIED; i++) {
            rows.add(fx.reminder(customer, me, SAME_SECOND));
        }
        expect("提醒", "/api/reminder/list", params(), rows, 15, 10);

        // ---- 申请单：同一批「捞取」申请，既在「我的申请」里，也在「捞取记录」里 ----
        rows = new TreeSet<>();
        for (int i = 1; i <= TIED; i++) {
            rows.add(fx.approval(me, "claim", SAME_SECOND));
        }
        expect("我的申请", "/api/approval/list", params("tab", "mine"), rows, 15, 10);
        expect("捞取记录", "/api/sea/claim-records", params(), rows, 15, 10);

        // ---- 法布施书目：电脑端一次取 200 条，小程序 20 条 ----
        rows = new TreeSet<>();
        for (int i = 1; i <= TIED; i++) {
            rows.add(fx.fabushiBook(me, "IT夹具-" + MARK + "-" + i, SAME_SECOND));
        }
        expect("法布施书目", "/api/fabushi/books", params("keyword", MARK), rows, 200, 20);

        // ---- 法布施内容（再读一本）：接口默认每页 10 条，另有按 20 条取的调用方 ----
        rows = new TreeSet<>();
        for (int i = 1; i <= TIED; i++) {
            rows.add(fx.fabushiPost(me, "zaidu", "IT夹具-" + MARK + "-" + i, SAME_SECOND));
        }
        expect("法布施内容", "/api/fabushi/posts", params("scopeType", "zaidu"), rows, 10, 20);
    }

    @AfterAll
    void clean() {
        fx.cleanup();
    }

    @Test
    void operationLogsShowEveryRowWrittenInTheSameSecond() throws Exception {
        assertWalked("操作日志");
    }

    @Test
    void fileListShowsEveryFileUploadedInTheSameSecond() throws Exception {
        assertWalked("文件列表");
    }

    @Test
    void sharedToMeShowsEveryFileSharedInTheSameSecond() throws Exception {
        assertWalked("分享给我");
    }

    @Test
    void remindersShowEveryRowCreatedAtTheSameSecond() throws Exception {
        assertWalked("提醒");
    }

    @Test
    void myApprovalsShowEveryRowSubmittedInTheSameSecond() throws Exception {
        assertWalked("我的申请");
    }

    @Test
    void claimRecordsShowEveryRowSubmittedInTheSameSecond() throws Exception {
        assertWalked("捞取记录");
    }

    @Test
    void fabushiBooksShowEveryRowApprovedInTheSameSecond() throws Exception {
        assertWalked("法布施书目");
    }

    @Test
    void fabushiPostsShowEveryRowPublishedInTheSameSecond() throws Exception {
        assertWalked("法布施内容");
    }

    // ==================== 翻页 ====================

    private void expect(String list, String path, MultiValueMap<String, String> filter, Set<Long> rows, int... pageSizes) {
        assertEquals(TIED, rows.size(), list + "：夹具应造出 " + TIED + " 条互不相同的行");
        specs.put(list, new ListSpec(path, filter, pageSizes));
        expected.put(list, rows);
    }

    /** 按给定的每种页长各翻一遍到底：看到的编号去重后应恰好是夹具造的那一批 */
    private void assertWalked(String list) throws Exception {
        ListSpec spec = specs.get(list);
        for (int pageSize : spec.pageSizes()) {
            Set<Long> walked = new TreeSet<>();
            long total = 0;
            int emptyPages = 0;
            for (int pageNumber = 1; ; pageNumber++) {
                assertTrue(pageNumber <= TIED, list + "：翻页没有停下来");
                String json = getJson(token, spec.path(), withPage(spec.filter(), pageNumber, pageSize));
                List<Long> page = new ArrayList<>();
                for (Object id : JsonPath.<List<Object>>read(json, "$.data.records[*].id")) {
                    page.add(((Number) id).longValue());
                }
                total = ((Number) JsonPath.read(json, "$.data.total")).longValue();
                if (page.isEmpty()) {
                    emptyPages++;
                }
                walked.addAll(page);
                if ((long) pageNumber * pageSize >= total) {
                    break;
                }
            }

            String title = list + "（每页 " + pageSize + " 条）";
            assertEquals(TIED, total, title + "：总数应等于夹具造的条数（筛选应恰好只命中这一批；没命中就是夹具没搭对，不是列表的问题）");
            Set<Long> extra = new TreeSet<>(walked);
            extra.removeAll(expected.get(list));
            Set<Long> missing = new TreeSet<>(expected.get(list));
            missing.removeAll(walked);
            if (!extra.isEmpty() || !missing.isEmpty()) {
                fail(title + "：同一秒写入的 " + TIED + " 条，翻到底只看到 " + walked.size()
                        + " 条——漏了 " + missing.size() + " 条、多出 " + extra.size() + " 条（中间有 " + emptyPages + " 页是空的）");
            }
        }
    }

    private static MultiValueMap<String, String> withPage(MultiValueMap<String, String> filter, int pageNumber, int pageSize) {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>(filter);
        params.add("current", String.valueOf(pageNumber));
        params.add("size", String.valueOf(pageSize));
        return params;
    }
}
