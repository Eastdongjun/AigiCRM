package com.aigicrm.it;

import com.alibaba.excel.EasyExcelFactory;
import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.event.AnalysisEventListener;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 【QUALITY-BASE-DELTA-20261208 S2】客户「列表」与「导出」在真库上对账。
 *
 * <p>页面上翻到底看到的客户，和导出文件里的客户，必须是同一批；导出里带的联系人、开票、回款、阶段金额，
 * 只能是这批客户的，而且只跟着字段权限码走。这一段此前只有模拟对象的单元测试：
 * 「共用同一个条件构造」在真库上到底成不成立、超过一页还准不准，只有真跑一遍才知道。</p>
 *
 * <p>验的几件事：</p>
 * <ul>
 *   <li>同一组筛选下，列表翻页取全的客户编号 = 导出主表的客户编号（不筛选、关键词、相关人员、部门、只看我的、含归档、只要归档）；</li>
 *   <li>客户比列表单页上限（500 条）多的时候，导出一条不少——此前出过「只取第一页、被分页上限静默截断」的事故；</li>
 *   <li>导出受数据范围约束：范围外的、已删除的、进了公海的、已归档的都不出现；</li>
 *   <li>明细页签按字段权限码裁剪（联系人看 contact:view，三个财务页签看 finance:view），明细只属于导出的客户；</li>
 *   <li>没有 customer:export 的人导不了；每次导出留一条操作日志——只记筛选项的名字，不记值。</li>
 * </ul>
 *
 * <p>夹具：办事处一下面两个部门，部门三在办事处二。视角账号都在部门一，客户范围是「本办事处及以下」（按负责人）。
 * 夹具客户的创建时间互不相同——列表按创建时间倒序，值并列时翻页会漏行（BUG-20261208-002，已修），
 * 那件事由 {@link #pagingShowsEveryCustomerCreatedInTheSameSecond()} 单独去钉。</p>
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CustomerListExportParityIT extends AbstractRealDbIT {

    private static final String MODULE = "customer";
    private static final String VIEW = "view";
    private static final String OWNER = "OWNER";
    private static final int TYPE_COMPANY = 1;
    private static final int TYPE_REGION = 2;
    private static final int TYPE_OFFICE = 3;
    private static final int TYPE_DEPT = 4;
    /** 客户列表单页的上限：分页拦截器钉死的 500 条 */
    private static final int LIST_PAGE_CAP = 500;
    /** 批量客户的条数：比单页上限多 5 条，逼列表翻到第二页 */
    private static final int BULK = LIST_PAGE_CAP + 5;
    /** 批量客户名字里共有的词，用来把它们单独筛出来 */
    private static final String BULK_KEYWORD = "批量";
    /** 只命中「东一」「东二」的筛选词 */
    private static final String KEYWORD_A = "东";
    /** 「同一秒创建」那组客户的条数与筛选词（并列得少不触发，所以要一次造几百个） */
    private static final int TIED = 600;
    private static final String TIED_KEYWORD = "同秒";

    private static final String SHEET_CUSTOMERS = "客户列表";
    private static final List<String> FINANCE_SHEETS = List.of("开票记录", "回款记录", "阶段金额");

    private ItFixtures fx;

    private long r1;
    private long o1;
    private long d1;
    private long d2;
    /** 「东一」「东二」和批量客户的负责人 */
    private long uA;

    /** 视角范围内、默认就能看到的客户 */
    private final List<Long> visibleCustomers = new ArrayList<>();
    private long cA1;
    private long cA2;
    private long cB1;
    private long cMine;
    private long cArchived;
    private String contactName;

    /** 视角名 → 账号编号 */
    private final Map<String, Long> viewers = new LinkedHashMap<>();
    private final Map<String, String> tokens = new HashMap<>();

    @BeforeAll
    void seed() throws Exception {
        fx = newFixtures();
        fx.ensureMainGroup();
        long c = fx.dept("公司", 0, TYPE_COMPANY);
        r1 = fx.dept("大区", c, TYPE_REGION);
        o1 = fx.dept("办事处一", r1, TYPE_OFFICE);
        long o2 = fx.dept("办事处二", r1, TYPE_OFFICE);
        d1 = fx.dept("部门一", o1, TYPE_DEPT);
        d2 = fx.dept("部门二", o1, TYPE_DEPT);
        long d3 = fx.dept("部门三", o2, TYPE_DEPT);

        long uB = fx.user("乙", d2, o1, null);
        uA = fx.user("甲", d1, o1, null);
        long uOut = fx.user("范围外", d3, o2, null);

        // 视角账号先建：其中一个要有自己负责的客户
        viewer("全码", "customer:view", "customer:export", "contact:view", "finance:view");
        viewer("只有联系人", "customer:view", "customer:export", "contact:view");
        viewer("只有财务", "customer:view", "customer:export", "finance:view");
        viewer("都没有", "customer:view", "customer:export");
        viewer("不能导出", "customer:view");

        // ---- 视角范围内的客户 ----
        cA1 = fx.customer("东一", uA, d1, o1, r1);
        cA2 = fx.customer("东二", uA, d1, o1, r1);
        cB1 = fx.customer("西一", uB, d2, o1, r1);
        cMine = fx.customer("自己的", viewers.get("全码"), d1, o1, r1);
        visibleCustomers.addAll(List.of(cA1, cA2, cB1, cMine));
        // 比一页多的批量客户
        for (int i = 1; i <= BULK; i++) {
            visibleCustomers.add(fx.customer(BULK_KEYWORD + "-" + String.format("%03d", i), uA, d1, o1, r1));
        }

        // ---- 负责人在范围内、但默认不该出现的客户 ----
        cArchived = fx.customer("已归档", uA, d1, o1, r1);
        fx.setCustomerStatus(cArchived, "archived");
        long inSea = fx.customer("已进公海", uA, d1, o1, r1);
        fx.setCustomerStatus(inSea, "sea");
        long deleted = fx.customer("已删除", uA, d1, o1, r1);
        fx.softDeleteCustomer(deleted);

        // ---- 范围外的客户（负责人在办事处二） ----
        long cOut = fx.customer("北一", uOut, d3, o2, r1);

        // ---- 明细：范围内、范围外的客户各挂一份 ----
        contactName = "IT夹具-" + fx.customerCodeOf(cA1) + "-联系人";
        fx.contact(cA1, contactName, "13800000001");
        fx.contact(cOut, "IT夹具-" + fx.customerCodeOf(cOut) + "-联系人", "13800000002");
        fx.invoice(cA2, LocalDate.of(2026, 1, 15), "IT-INV-" + fx.customerCodeOf(cA2), new BigDecimal("1200.50"));
        fx.invoice(cOut, LocalDate.of(2026, 1, 16), "IT-INV-" + fx.customerCodeOf(cOut), new BigDecimal("99.00"));
        fx.payment(cB1, LocalDate.of(2026, 2, 20), new BigDecimal("300.00"));
        fx.payment(cOut, LocalDate.of(2026, 2, 21), new BigDecimal("88.00"));
        fx.stageAmount(cA1, 2026, "FY", new BigDecimal("1200.50"), new BigDecimal("300.00"));
        fx.stageAmount(cOut, 2026, "FY", new BigDecimal("99.00"), new BigDecimal("88.00"));

        for (Map.Entry<String, Long> entry : viewers.entrySet()) {
            tokens.put(entry.getKey(), login(fx, fx.usernameOf(entry.getValue())));
        }
    }

    @AfterAll
    void clean() {
        fx.cleanup();
    }

    // ==================== 列表 = 导出 ====================

    @Test
    void exportRowsEqualListRowsUnderEveryFilter() throws Exception {
        String token = tokens.get("全码");

        // 两组接口都认的筛选项。列表另有的 ownerId 导出不认（导出走 userIds），不在这里比
        Map<String, MultiValueMap<String, String>> filters = new LinkedHashMap<>();
        filters.put("不筛选", params());
        filters.put("关键词", params("keyword", KEYWORD_A));
        filters.put("相关人员", params("userIds", String.valueOf(uA)));
        filters.put("部门", params("deptId", String.valueOf(d2)));
        filters.put("只看我的", params("scope", "mine"));
        filters.put("含已归档", params("status", "include_archived"));
        filters.put("只要归档", params("status", "archived"));

        for (Map.Entry<String, MultiValueMap<String, String>> filter : filters.entrySet()) {
            // 每页 2 条：逼每种筛选都多翻几页
            Set<String> fromList = listCodes(token, filter.getValue(), 2);
            Set<String> fromExport = mainSheetCodes(export(token, filter.getValue()));
            assertSameSet(filter.getKey() + "：列表翻页取全与导出的客户应是同一批", fromList, fromExport);
            assertFalse(fromList.isEmpty(), filter.getKey() + "：这组筛选不该是空的，否则对账没有意义");
        }

        assertSameSet("关键词只应命中「东一」「东二」", codes(cA1, cA2), mainSheetCodes(export(token, filters.get("关键词"))));
        assertSameSet("只看我的", codes(cMine), mainSheetCodes(export(token, filters.get("只看我的"))));
        assertSameSet("只要归档", codes(cArchived), mainSheetCodes(export(token, filters.get("只要归档"))));
        assertEquals(visibleCustomers.size() + 1, mainSheetCodes(export(token, filters.get("含已归档"))).size(),
                "含已归档：比默认多出那一个已归档的客户");
    }

    @Test
    void exportDoesNotStopAtTheListPageCap() throws Exception {
        String token = tokens.get("全码");
        MultiValueMap<String, String> filter = params("keyword", BULK_KEYWORD);

        // 先证明上限是真的：要 5000 条也只给 500 条
        MultiValueMap<String, String> oversized = new LinkedMultiValueMap<>(filter);
        oversized.add("current", "1");
        oversized.add("size", "5000");
        String oversizedJson = getJson(token, "/api/customer/list", oversized);
        assertEquals(LIST_PAGE_CAP, JsonPath.<List<Object>>read(oversizedJson, "$.data.records[*]").size(),
                "列表单页最多 " + LIST_PAGE_CAP + " 条");
        assertEquals(BULK, ((Number) JsonPath.read(oversizedJson, "$.data.total")).longValue(), "批量客户应全部在范围内");

        Set<String> fromList = listCodes(token, filter, LIST_PAGE_CAP);
        Set<String> fromExport = mainSheetCodes(export(token, filter));
        assertEquals(BULK, fromExport.size(), "导出应一条不少");
        assertSameSet("超过一页时，列表翻页取全与导出仍是同一批", fromList, fromExport);
    }

    @Test
    void exportStaysInsideDataScope() throws Exception {
        Set<String> exported = mainSheetCodes(export(tokens.get("全码"), params()));
        assertSameSet("导出应恰好是：范围内、没删除、没进公海、没归档的客户", codes(visibleCustomers), exported);
    }

    /**
     * BUG-20261208-002：客户列表只按创建时间倒序，没有唯一兜底键。排序键大量并列时，翻页会漏行、重行，
     * 而且每次都漏同样的行（不是偶发）。2026-12-08 走真实接口实测：600 个客户钉在同一秒，每页 15 条翻到底
     * 只看到 420 个（漏 180 个）；只把排序改成「创建时间倒序、编号倒序」，每页 15 / 50 / 2 条都是 600 个。
     * 并列得少时不触发（572 个各不相同、中间夹 32 个并列：不漏），所以这条用例一次造 600 个。
     * 列表与导出的排序已加上主键兜底（LIST-ORDER-TIEBREAK-DELTA-20261208）；把兜底键去掉，这一条就变红。
     * 另外八个分页列表的同类验证见 {@link PagedListsStableOrderIT}。
     */
    @Test
    void pagingShowsEveryCustomerCreatedInTheSameSecond() throws Exception {
        long owner = fx.user("同秒批量", d1, o1, null);
        LocalDateTime sameSecond = LocalDateTime.of(2026, 3, 1, 9, 0, 0);
        Set<String> expected = new TreeSet<>();
        for (int i = 1; i <= TIED; i++) {
            long customerId = fx.customer(TIED_KEYWORD + "-" + i, owner, d1, o1, r1);
            fx.pinCustomerCreatedAt(customerId, sameSecond);
            expected.add(fx.customerCodeOf(customerId));
        }
        for (int pageSize : new int[]{15, 50, 2}) {
            Set<String> walked = listCodes(tokens.get("全码"), params("keyword", TIED_KEYWORD), pageSize);
            assertSameSet("同一秒创建的 " + TIED + " 个客户，按每页 " + pageSize + " 条翻到底应一个不少", expected, walked);
        }
    }

    // ==================== 明细页签 ====================

    @Test
    void detailSheetsFollowFieldCodes() throws Exception {
        assertEquals(List.of(SHEET_CUSTOMERS, "联系人", "开票记录", "回款记录", "阶段金额"),
                sheetNames(export(tokens.get("全码"), params())), "两个码都有：五个页签");
        assertEquals(List.of(SHEET_CUSTOMERS, "联系人"), sheetNames(export(tokens.get("只有联系人"), params())),
                "只有 contact:view：不带财务页签");
        assertEquals(concat(SHEET_CUSTOMERS, FINANCE_SHEETS), sheetNames(export(tokens.get("只有财务"), params())),
                "只有 finance:view：不带联系人页签");
        assertEquals(List.of(SHEET_CUSTOMERS), sheetNames(export(tokens.get("都没有"), params())), "两个码都没有：只有主表");
    }

    @Test
    void detailRowsBelongToExportedCustomersOnly() throws Exception {
        Workbook workbook = readWorkbook(export(tokens.get("全码"), params()));
        assertSameSet("联系人页签", codes(cA1), column(workbook, "联系人", "客户编号"));
        assertSameSet("开票记录页签", codes(cA2), column(workbook, "开票记录", "客户编号"));
        assertSameSet("回款记录页签", codes(cB1), column(workbook, "回款记录", "客户编号"));
        assertSameSet("阶段金额页签", codes(cA1), column(workbook, "阶段金额", "客户编号"));
        // 内容也对得上，不只是编号对了
        assertEquals(Set.of(contactName), column(workbook, "联系人", "姓名"), "联系人页签应带出那条联系人的姓名");
    }

    // ==================== 权限与留痕 ====================

    @Test
    void exportWithoutThePermissionCodeIsForbidden() throws Exception {
        mockMvc.perform(get("/api/customer/export").params(params("keyword", KEYWORD_A))
                        .header("Authorization", "Bearer " + tokens.get("不能导出")))
                .andExpect(status().isForbidden());
        assertEquals(0, exportLogCount(viewers.get("不能导出")), "被拒绝的导出不写导出日志");
    }

    @Test
    void everyExportLeavesAnAuditRowWithoutFilterValues() throws Exception {
        long viewer = viewers.get("只有联系人");
        String token = tokens.get("只有联系人");

        long before = exportLogCount(viewer);
        listCodes(token, params("keyword", KEYWORD_A), 2);
        assertEquals(before, exportLogCount(viewer), "查列表不算导出，不写导出日志");

        export(token, params("keyword", KEYWORD_A, "userIds", String.valueOf(uA)));
        assertEquals(before + 1, exportLogCount(viewer), "导出一次记一条");

        String detail = lastExportLog(viewer);
        assertEquals("客户导出；筛选项：keyword、userIds；行数：客户列表 2、联系人 1；"
                + "页签已按权限裁剪（不含：开票记录、回款记录、阶段金额）", detail);
        assertFalse(detail.contains(KEYWORD_A), "日志里只记筛选项的名字，不记筛选词的值");
    }

    @Test
    void exportWithEveryFieldCodeLogsEverySheetRowCount() throws Exception {
        long viewer = viewers.get("全码");
        long before = exportLogCount(viewer);
        export(tokens.get("全码"), params());
        assertEquals(before + 1, exportLogCount(viewer));
        assertEquals("客户导出；筛选项：无；行数：客户列表 " + visibleCustomers.size()
                + "、联系人 1、开票记录 1、回款记录 1、阶段金额 1", lastExportLog(viewer));
    }

    // ==================== 视角账号 ====================

    /** 一个视角账号：放在办事处一的部门一里，客户范围「本办事处及以下」（按负责人），另带给定的功能权限码 */
    private void viewer(String key, String... permissions) {
        long userId = fx.user("视角-" + key, d1, o1, null);
        ItFixtures.Role role = fx.role("视角-" + key, "self");
        for (String permission : permissions) {
            fx.grantPermission(role, permission);
        }
        fx.roleScope(role, MODULE, VIEW, "office", OWNER);
        fx.grantRole(userId, role);
        viewers.put(key, userId);
    }

    // ==================== 调接口 ====================

    /** 导出：走完整的安全过滤链，拿回文件内容 */
    private byte[] export(String token, MultiValueMap<String, String> params) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/customer/export").params(params)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return result.getResponse().getContentAsByteArray();
    }

    /** 列表翻页取全：每页 pageSize 条，一直取到总数为止 */
    private Set<String> listCodes(String token, MultiValueMap<String, String> filter, int pageSize) throws Exception {
        Set<String> codes = new TreeSet<>();
        for (int pageNumber = 1; ; pageNumber++) {
            MultiValueMap<String, String> params = new LinkedMultiValueMap<>(filter);
            params.add("current", String.valueOf(pageNumber));
            params.add("size", String.valueOf(pageSize));
            String json = getJson(token, "/api/customer/list", params);
            List<String> page = JsonPath.read(json, "$.data.records[*].customerCode");
            long total = ((Number) JsonPath.read(json, "$.data.total")).longValue();
            final int current = pageNumber;
            assertTrue(!page.isEmpty() || total == 0,
                    () -> "第 " + current + " 页没有数据，但总数是 " + total + "：翻页取全会漏掉后面的客户");
            codes.addAll(page);
            if ((long) pageNumber * pageSize >= total) {
                return codes;
            }
        }
    }

    // ==================== 读文件 ====================

    /** 读出来的工作簿：页签名，以及每个页签的行（第一行是表头；单元格按列号取） */
    private record Workbook(List<String> sheetNames, Map<String, List<Map<Integer, String>>> sheets) {
    }

    /** 一次把整个工作簿读进来 */
    private static Workbook readWorkbook(byte[] bytes) {
        List<String> names = new ArrayList<>();
        Map<String, List<Map<Integer, String>>> sheets = new LinkedHashMap<>();
        EasyExcelFactory.read(new ByteArrayInputStream(bytes))
                .headRowNumber(0)
                .registerReadListener(new AnalysisEventListener<Map<Integer, String>>() {
                    @Override
                    public void invoke(Map<Integer, String> row, AnalysisContext context) {
                        rowsOf(context.readSheetHolder().getSheetName()).add(row);
                    }

                    @Override
                    public void doAfterAllAnalysed(AnalysisContext context) {
                        // 连表头都没有的空页签也要出现在页签清单里
                        rowsOf(context.readSheetHolder().getSheetName());
                    }

                    private List<Map<Integer, String>> rowsOf(String sheet) {
                        List<Map<Integer, String>> rows = sheets.get(sheet);
                        if (rows == null) {
                            rows = new ArrayList<>();
                            names.add(sheet);
                            sheets.put(sheet, rows);
                        }
                        return rows;
                    }
                })
                .doReadAll();
        return new Workbook(List.copyOf(names), sheets);
    }

    private static List<String> sheetNames(byte[] bytes) {
        return readWorkbook(bytes).sheetNames();
    }

    private static Set<String> mainSheetCodes(byte[] bytes) {
        return column(readWorkbook(bytes), SHEET_CUSTOMERS, "编号");
    }

    /** 某个页签里某一列的值（去掉表头行与空格子） */
    private static Set<String> column(Workbook workbook, String sheet, String header) {
        List<Map<Integer, String>> rows = workbook.sheets().get(sheet);
        assertNotNull(rows, () -> "导出里没有「" + sheet + "」页签，实际页签：" + workbook.sheetNames());
        assertFalse(rows.isEmpty(), () -> "「" + sheet + "」页签连表头都没有");
        Integer index = null;
        for (Map.Entry<Integer, String> cell : rows.get(0).entrySet()) {
            if (header.equals(cell.getValue())) {
                index = cell.getKey();
            }
        }
        assertNotNull(index, () -> "「" + sheet + "」页签的表头里没有「" + header + "」列：" + rows.get(0).values());
        Set<String> values = new TreeSet<>();
        for (int i = 1; i < rows.size(); i++) {
            String value = rows.get(i).get(index);
            if (value != null && !value.isBlank()) {
                values.add(value);
            }
        }
        return values;
    }

    // ==================== 操作日志 ====================

    private long exportLogCount(long userId) {
        Long count = appJdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_log WHERE user_id = ? AND module = ? AND action = ?",
                Long.class, userId, "客户", "导出");
        return count == null ? 0 : count;
    }

    private String lastExportLog(long userId) {
        List<String> details = appJdbc.queryForList(
                "SELECT detail FROM sys_log WHERE user_id = ? AND module = ? AND action = ? ORDER BY id DESC LIMIT 1",
                String.class, userId, "客户", "导出");
        assertEquals(1, details.size(), "这个账号应有一条导出日志");
        return details.get(0);
    }

    // ==================== 小工具 ====================

    private Set<String> codes(long... customerIds) {
        Set<String> codes = new TreeSet<>();
        for (long customerId : customerIds) {
            codes.add(fx.customerCodeOf(customerId));
        }
        return codes;
    }

    private Set<String> codes(List<Long> customerIds) {
        Set<String> codes = new TreeSet<>();
        for (long customerId : customerIds) {
            codes.add(fx.customerCodeOf(customerId));
        }
        return codes;
    }

    /** 集合相等；不相等时报「多出几个、缺了几个」，不把上千个编号全打出来 */
    private static void assertSameSet(String title, Set<String> expected, Set<String> actual) {
        Set<String> extra = new TreeSet<>(actual);
        extra.removeAll(expected);
        Set<String> missing = new TreeSet<>(expected);
        missing.removeAll(actual);
        if (!extra.isEmpty() || !missing.isEmpty()) {
            fail(title + "：多出 " + extra.size() + " 个 " + preview(extra) + "；缺少 " + missing.size() + " 个 " + preview(missing));
        }
    }

    private static String preview(Set<String> codes) {
        return codes.size() <= 5 ? codes.toString() : codes.stream().limit(5).toList() + " …";
    }

    private static List<String> concat(String head, List<String> tail) {
        List<String> out = new ArrayList<>();
        out.add(head);
        out.addAll(tail);
        return List.copyOf(out);
    }
}
