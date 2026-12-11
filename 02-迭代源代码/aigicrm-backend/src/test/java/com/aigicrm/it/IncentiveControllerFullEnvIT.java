package com.aigicrm.it;

import com.aigicrm.module.incentive.controller.IncentiveController;
import com.aigicrm.module.incentive.entity.BizIncentiveCategory;
import com.aigicrm.module.incentive.entity.BizIncentiveRecord;
import com.aigicrm.module.incentive.service.IncentiveCustomerRecordQuery;
import com.aigicrm.module.incentive.service.IncentiveService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批 · 完整环境的钉】激励控制器在真应用上端到端打一遍（2026-12-12）。
 * 底座和几类断言的说明见 {@link AbstractControllerFullEnvIT}。
 *
 * <p>十八个接口：类别树和类别的新建 / 编辑 / 删除；记录列表、上传、编辑、移除佐证、删除、标记已读；客户的激励分、个人学分榜、排行、
 * 按客户分组的记录、阅读统计、阅读排行、类别统计、人员列表。这一批要换入参出参的是类别树、记录列表两个读接口和类别 / 记录的新建编辑四个写接口，
 * 其余的入参出参本来就是 Map / 基本类型——一并钉登记和「读 = 服务给的」，是为了证明搬的时候别的接口一行没变。</p>
 *
 * <p>钉的是：登记；读 = 以同一个人的身份直接问服务得到的；类别：新建逐列落库、没给上级按顶层算、类别名只有空格 / 没给 → 400 且库里不写、
 * 挂在不存在的上级下 → 400、编辑逐列落库、删除后这一行不在了、下面还有子类别或还有记录 → 400；
 * 记录：上传人按登录人算（请求体里冒充别人不算）、任一槽有佐证就得分的类别和「安装前 / 中 / 后三份齐全」才得分的类别各钉一次计分、
 * 缺类别 / 缺客户 / 缺佐证 / 引用别人上传的佐证 → 400 且库里不写；编辑、移除佐证、删除三条写接口的归属判定（管理员 ∨ 专项授权 ∨ 记录本人）每一条分支都钉，
 * 本人把记录改挂到别的客户 → 403，移除最后一份佐证 → 400；删除是软删 + 进回收站 + 清掉已读标记；
 * 标记已读同一个人对同一条记录只记一行、看不见的记录 → 404；只能看的人调四个写接口 → 403；没有权限码 → 18 个都 403；
 * 配了守卫规则 → 七个写接口被拦（标记已读的方法名不在守卫认的前缀里，不拦）；字段规则把「类别名」去掉（连嵌套的子类别里）。</p>
 *
 * <p>既有行为、钉的是现状的四处（要改的话另起变更单）：操作日志里这个模块记在「文件」下；上传记录的详情是空串；
 * 移除佐证、标记已读都记成「创建」——前端打开一条记录的详情就会调「标记已读」，也就是每打开一次操作日志多一行；
 * 被拒的写调用也进操作日志（记失败的那条路写的是失败原因，所以「最新一行」要看清是成功的那次还是被拒的那次）。</p>
 *
 * <p>夹具：类别、记录都是经接口建的（守卫那条用例里的记录是直接放进库的——传它的人配了禁止新建的规则，经接口建不出来），都夹在一个没人用过的周期上。
 * 类别的排序号、记录的创建时间每建一个加一：两个列表各按这一列排，值不并列时「接口发出来的」和「直接问服务得到的」两次读顺序才一定一样。</p>
 */
class IncentiveControllerFullEnvIT extends AbstractControllerFullEnvIT {

    private static final String BASE = "/api/incentive";
    private static final String CATEGORIES = BASE + "/categories";
    private static final String RECORDS = BASE + "/records";
    private static final String VIEW = "incentive:view";
    private static final String EDIT = "incentive:edit";
    private static final String ADD = "incentive:add";
    /** 动作守卫认的实体名：控制器类名去掉 Controller、首字母小写 */
    private static final String GUARD_ENTITY = "incentive";
    /** 被隐藏的字段 */
    private static final String HIDDEN = "categoryName";
    /** 操作日志切面按地址认模块：/incentive 记在「文件」下 */
    private static final String MODULE = "文件";
    /** 记录都夹在这个周期上 */
    private static final String PERIOD = "2099-12";
    /** 阅读统计、阅读排行的周期形如 2026-12，按记录的创建时间算 */
    private static final String MONTH = YearMonth.now().toString();
    private static final String CATEGORY_TABLE = "biz_incentive_category";
    private static final String RECORD_TABLE = "biz_incentive_record";
    private static final LocalDateTime UPLOADED_AT = LocalDateTime.of(2026, 1, 1, 0, 0);
    private static final LocalDateTime CREATED_BASE = LocalDateTime.of(2026, 2, 1, 0, 0);
    private static final AtomicInteger SEQ = new AtomicInteger();

    private long editor;
    private long colleague;
    private long viewer;
    private long grantHolder;
    private long admin;
    private long statViewer;
    private long rankViewer;
    private long readStatsViewer;
    private long readRankViewer;
    private long outsider;
    private long denied;
    private long ruleBound;

    @BeforeAll
    void seed() {
        editor = userWith("激励-编辑", VIEW, EDIT, ADD);
        colleague = userWith("激励-同事", VIEW, ADD);
        viewer = userWith("激励-只读", VIEW);
        grantHolder = userWith("激励-有授权", VIEW);
        fx.incentiveGrant(grantHolder, true, true);
        admin = adminIn(company, "激励-管理员", VIEW);
        statViewer = userWith("激励-统计", "incentive:stats:view");
        rankViewer = userWith("激励-排行", "incentive:rank:view");
        readStatsViewer = userWith("激励-阅读统计", "incentive:read-stats");
        readRankViewer = userWith("激励-阅读排行", "incentive:read-ranking:view");
        outsider = userWith("激励-无权限");
        denied = userWith("激励-守卫", VIEW, EDIT, ADD);
        denyActions(denied, "激励-守卫", GUARD_ENTITY, "create", "edit", "delete");
        ruleBound = userWith("激励-隐藏类别名", VIEW);
        bindRule(ruleBound, "激励-隐藏类别名", "field_visible", "customer", "{\"hidden\":[\"" + HIDDEN + "\"]}");
    }

    // ==================== 登记 ====================

    @Test
    void registeredEndpoints_areExactlyTheRecordedOnes() {
        assertEndpoints(IncentiveController.class,
                "DELETE /api/incentive/categories/{id}=deleteCategory",
                "DELETE /api/incentive/records/{id}=deleteRecord",
                "GET /api/incentive/categories=getCategoryTree",
                "GET /api/incentive/category-stats=categoryStats",
                "GET /api/incentive/customer-records=customerRecords",
                "GET /api/incentive/ranking=ranking",
                "GET /api/incentive/read-ranking=readRanking",
                "GET /api/incentive/read-stats=readStats",
                "GET /api/incentive/records=getRecords",
                "GET /api/incentive/score/customer/{customerId}=getScoreByCustomer",
                "GET /api/incentive/scoreboard=scoreboard",
                "GET /api/incentive/users=userList",
                "POST /api/incentive/categories=createCategory",
                "POST /api/incentive/records/{id}/read=markRead",
                "POST /api/incentive/records/{id}/remove-file=removeFile",
                "POST /api/incentive/records=addRecord",
                "PUT /api/incentive/categories/{id}=updateCategory",
                "PUT /api/incentive/records/{id}=updateRecord");
    }

    // ==================== 读 ====================

    @Test
    void theCategoryTreeSentOut_equalsWhatTheServiceGivesTheSameUser_andHoldsTheCreatedTreeWithItsBadges() throws Exception {
        long parent = threeSlotCategory("树-父");
        BizIncentiveCategory childBody = categoryBody("树-子");
        childBody.setParentId(parent);
        long child = createCategory(editor, childBody);
        long customer = fx.customer("激励-树", editor, company, null, null);
        long file = fx.file(editor, "incentive", evidence("树"), UPLOADED_AT);
        add(editor, child, customer, "树", List.of(file));

        Reply reply = call(editor, get(CATEGORIES));

        assertDataEqualsService(editor, reply, () -> service().getCategoryTree(), "读类别树");
        JsonNode parentNode = categoryNode(assertOk(reply, "读类别树").path("data"), parent);
        assertEquals(List.of(child), ids(parentNode.path("children")), "子类别应挂在父类别下面");
        assertEquals(1, categoryNode(parentNode.path("children"), child).path("_recordCount").asInt(-1), "子类别的角标是这个类别上的记录数");
        assertEquals(1, parentNode.path("_recordCount").asInt(-1), "父类别的角标把自己的和子类别的记录数加在一起");
    }

    @Test
    void theRecordsSentOut_equalWhatTheServiceGivesTheSameUser_withAndWithoutTheFourParameters() throws Exception {
        Uploaded mine = upload(editor, "读-甲");
        upload(editor, "读-乙");

        Reply all = call(editor, get(RECORDS));
        assertDataEqualsService(editor, all, () -> service().getRecords(null, null, null, null), "不带参数读激励记录");
        JsonNode row = itemWithId(assertOk(all, "不带参数读激励记录").path("data"), mine.id());
        assertEquals(categoryNameOf(mine.category()), row.path("categoryName").asString(), "记录上应带类别名");
        assertEquals(List.of(mine.file()), longs(row.path("filePreIds")), "记录上应带安装前佐证的编号列表（实体上不带字段的取值方法算出来的）");

        Reply narrowed = call(editor, get(RECORDS).param("userId", String.valueOf(editor)).param("period", PERIOD)
                .param("parentCategoryId", String.valueOf(mine.category())).param("customerId", String.valueOf(mine.customer())));
        assertDataEqualsService(editor, narrowed, () -> service().getRecords(editor, PERIOD, mine.category(), mine.customer()), "带四个参数读激励记录");
        assertEquals(List.of(mine.id()), ids(assertOk(narrowed, "带四个参数读激励记录").path("data")), "按类别和客户收窄之后只剩这一条");
    }

    @Test
    void theScoreOfACustomer_countsOnlyTheRecordsTheReaderMaySee() throws Exception {
        Uploaded mine = upload(editor, "算分");

        Reply own = call(editor, get(BASE + "/score/customer/" + mine.customer()));
        assertDataEqualsService(editor, own, () -> service().getScoreByCustomerId(mine.customer()), "上传的人读这个客户的激励分");
        assertEquals(7, assertOk(own, "上传的人读这个客户的激励分").path("data").asInt(-1), "一条得了满分的记录");

        Reply other = call(colleague, get(BASE + "/score/customer/" + mine.customer()));
        assertDataEqualsService(colleague, other, () -> service().getScoreByCustomerId(mine.customer()), "别人读这个客户的激励分");
        assertEquals(0, assertOk(other, "别人读这个客户的激励分").path("data").asInt(-1), "没分享的记录不算给别人");
    }

    @Test
    void scoreboardAndRanking_areSentExactlyAsTheServiceGivesThem() throws Exception {
        upload(editor, "排行");

        assertDataEqualsService(statViewer, call(statViewer, get(BASE + "/scoreboard").param("period", PERIOD)),
                () -> service().scoreboard(PERIOD), "有统计码的人读个人学分榜");
        assertDataEqualsService(statViewer, call(statViewer, get(BASE + "/ranking").param("type", "dept").param("period", PERIOD)),
                () -> service().deptRanking(PERIOD), "有统计码的人读部门排行");
        assertDataEqualsService(rankViewer, call(rankViewer, get(BASE + "/ranking").param("period", PERIOD)),
                () -> service().scoreboard(PERIOD), "有排行码的人不带类型读（是个人学分榜）");

        Reply reply = call(admin, get(BASE + "/scoreboard").param("period", PERIOD));
        assertDataEqualsService(admin, reply, () -> service().scoreboard(PERIOD), "管理员读个人学分榜");
        JsonNode me = itemWhere(assertOk(reply, "管理员读个人学分榜").path("data"), "userId", editor);
        assertEquals(scoreSumOf(editor), me.path("totalScore").asInt(-1), "榜上这个人的总分 = 库里他这个周期的记录分数之和");
    }

    @Test
    void customerRecords_areSentExactlyAsTheServiceGivesThem_withAndWithoutTheFilePermissionFlag() throws Exception {
        Uploaded mine = upload(editor, "按客户");
        IncentiveCustomerRecordQuery located = new IncentiveCustomerRecordQuery(null, null, null, null, null, null, PERIOD, null, null, null, null, mine.id());

        Reply withPerms = call(admin, get(BASE + "/customer-records").param("recordId", String.valueOf(mine.id())).param("period", PERIOD)
                .param("withFilePerms", "true"));
        assertDataEqualsService(admin, withPerms, () -> service().getCustomerRecords(located, true), "按记录定位读这个客户的记录（带文件权限）");
        JsonNode data = assertOk(withPerms, "按记录定位读这个客户的记录（带文件权限）").path("data");
        assertEquals(1, data.size(), "只应出记录所属的那一个客户");
        assertEquals(mine.customer(), data.get(0).path("customerId").asLong(), "客户编号");
        JsonNode access = recordItem(data, mine.id()).path("fileAccess").path(String.valueOf(mine.file()));
        assertEquals(editor, access.path("uploaderId").asLong(-1), "带文件权限时每份佐证应写明是谁上传的");

        Reply plain = call(admin, get(BASE + "/customer-records").param("recordId", String.valueOf(mine.id())).param("period", PERIOD));
        assertDataEqualsService(admin, plain, () -> service().getCustomerRecords(located, false), "按记录定位读这个客户的记录（不带文件权限）");
    }

    @Test
    void categoryStats_areSentExactlyAsTheServiceGivesThem_andAddUpTheUploadedRecord() throws Exception {
        Uploaded mine = upload(editor, "统计");

        Reply reply = call(admin, get(BASE + "/category-stats").param("period", PERIOD));

        assertDataEqualsService(admin, reply, () -> service().categoryStats(PERIOD), "管理员读类别统计");
        JsonNode line = itemWhere(assertOk(reply, "管理员读类别统计").path("data").path("byCategory"), "categoryId", mine.category());
        assertEquals(1, line.path("fileCount").asInt(-1), "这个类别上的佐证份数");
        assertEquals(7, line.path("totalScore").asInt(-1), "这个类别上的总学分");
    }

    @Test
    void readStats_readRanking_andTheUserList_areSentExactlyAsTheServiceGivesThem() throws Exception {
        assertDataEqualsService(readStatsViewer, call(readStatsViewer, get(BASE + "/read-stats").param("period", MONTH)),
                () -> service().readStats(MONTH), "读阅读统计");
        assertDataEqualsService(readRankViewer, call(readRankViewer, get(BASE + "/read-ranking").param("period", MONTH)),
                () -> service().readRanking(MONTH), "读阅读排行");

        Reply users = call(viewer, get(BASE + "/users"));

        assertDataEqualsService(viewer, users, () -> service().getUserList(), "读人员列表");
        assertTrue(ids(assertOk(users, "读人员列表").path("data")).contains(viewer), "人员列表里应有本人");
    }

    @Test
    void aUserWithAHiddenFieldRule_getsTheTreeAndTheRecordListWithoutThatField() throws Exception {
        threeSlotCategory("隐藏-只在树里");
        upload(editor, "隐藏", true);

        assertFilteredLikeService(ruleBound, call(ruleBound, get(CATEGORIES)), HIDDEN,
                () -> asUser(ruleBound, () -> service().getCategoryTree()), "配了隐藏「类别名」的人读类别树");
        assertFilteredLikeService(ruleBound, call(ruleBound, get(RECORDS)), HIDDEN,
                () -> asUser(ruleBound, () -> service().getRecords(null, null, null, null)), "配了隐藏「类别名」的人读激励记录");
    }

    // ==================== 写：类别 ====================

    @Test
    void createCategory_landsEveryFieldInTheRow_asATopLevelOne_andIsLogged() throws Exception {
        BizIncentiveCategory body = categoryBody("新建");
        long logs = logCount(editor);

        long id = createCategory(editor, body);

        assertRowMatches(BizIncentiveCategory.class, id, body, "新建类别");
        assertEquals(0L, count("SELECT parent_id FROM biz_incentive_category WHERE id = ?", id), "没给上级时按顶层算");
        assertEquals(logs + 1, logCount(editor), "新建类别进操作日志");
        assertLatestLog(editor, MODULE, "创建", body.getCategoryName(), "新建类别");
    }

    @Test
    void createCategory_withABlankName_orUnderAMissingParent_isRefused_andNothingIsWritten() throws Exception {
        assertBusinessError(call(editor, json(post(CATEGORIES), Map.of("categoryName", "  "))), 400, 400, null, "类别名称不能为空", "类别名只有空格的新建");
        assertBusinessError(call(editor, json(post(CATEGORIES), Map.of())), 400, 400, null, "类别名称不能为空", "没给类别名的新建");
        BizIncentiveCategory orphan = categoryBody("上级不存在");
        orphan.setParentId(missingCategoryId());
        assertBusinessError(call(editor, json(post(CATEGORIES), orphan)), 400, 400, null, "上级类别不存在", "挂在一个不存在的上级下新建");

        assertEquals(0L, count("SELECT COUNT(*) FROM biz_incentive_category WHERE category_name = ?", orphan.getCategoryName()), "被拒的那次新建没有落库");
    }

    @Test
    void updateCategory_landsEveryGivenFieldInTheRow_andIsLogged() throws Exception {
        long target = threeSlotCategory("被改的");
        BizIncentiveCategory body = categoryBody("改过的");
        body.setScore(9);
        long logs = logCount(editor);

        assertOk(call(editor, json(put(CATEGORIES + "/" + target), body)), "编辑类别");

        assertRowMatches(BizIncentiveCategory.class, target, body, "编辑类别（编号取路径上的）");
        assertEquals(logs + 1, logCount(editor), "编辑类别进操作日志");
        assertLatestLog(editor, MODULE, "编辑", body.getCategoryName(), "编辑类别");
    }

    @Test
    void deleteCategory_takesTheRowAway_andIsLogged() throws Exception {
        long target = threeSlotCategory("被删的");
        long logs = logCount(editor);

        assertOk(call(editor, delete(CATEGORIES + "/" + target)), "删除类别");

        assertEquals(0L, count("SELECT COUNT(*) FROM biz_incentive_category WHERE id = ?", target), "删除后这一行不在了");
        assertEquals(logs + 1, logCount(editor), "删除类别进操作日志");
        assertLatestLog(editor, MODULE, "删除", "ID:" + target, "删除类别");
    }

    @Test
    void deleteCategory_withAChildLeft_orWithARecordLeft_isRefused() throws Exception {
        long parent = threeSlotCategory("删-有子项的");
        BizIncentiveCategory childBody = categoryBody("删-子项");
        childBody.setParentId(parent);
        createCategory(editor, childBody);
        assertBusinessError(call(editor, delete(CATEGORIES + "/" + parent)), 400, 400, null, "该类别下有 1 个子项，请先删除子项", "删除下面还有子类别的类别");

        Uploaded used = upload(editor, "删-有记录的");
        assertBusinessError(call(editor, delete(CATEGORIES + "/" + used.category())), 400, 400, null,
                "该分类下仍有 1 条激励记录，请先处理记录后再删除分类", "删除下面还有记录的类别");

        assertEquals(2L, count("SELECT COUNT(*) FROM biz_incentive_category WHERE id IN (?, ?)", parent, used.category()), "两次被拒的删除都没有执行");
    }

    // ==================== 写：记录 ====================

    @Test
    void addRecord_landsTheRowForTheOneWhoIsLoggedIn_withTheScore_andIsLogged() throws Exception {
        long category = anySlotCategory("上传");
        long customer = fx.customer("激励-上传", editor, company, null, null);
        long file = fx.file(editor, "incentive", evidence("上传"), UPLOADED_AT);
        Map<String, Object> body = newRecord(category, customer, "上传");
        body.put("filePreIds", List.of(file));
        body.put("userId", colleague);
        long logs = logCount(editor);

        long target = add(editor, body);

        BizIncentiveRecord expected = new BizIncentiveRecord();
        expected.setUserId(editor);
        expected.setCategoryId(category);
        expected.setCustomerId(customer);
        expected.setPeriod(PERIOD);
        expected.setFilePreId("[" + file + "]");
        expected.setScore(7);
        assertRowMatches(BizIncentiveRecord.class, target, expected, "上传记录（请求体里冒充别人当上传人，不算）");
        assertEquals(logs + 1, logCount(editor), "上传记录进操作日志");
        // 既有行为：请求体上取不出名字、地址里也没有编号段，详情是空串
        assertLatestLog(editor, MODULE, "创建", "", "上传记录");
    }

    @Test
    void addRecord_onAThreeFileCategory_scoresOnlyWhenInstallationBeforeMiddleAndAfterAreAllThere() throws Exception {
        long category = threeSlotCategory("三份");
        long customer = fx.customer("激励-三份", editor, company, null, null);
        long file = fx.file(editor, "incentive", evidence("三份"), UPLOADED_AT);
        Map<String, Object> partial = newRecord(category, customer, "只有安装前");
        partial.put("filePreId", "[" + file + "]");
        Map<String, Object> complete = newRecord(category, customer, "三份齐全");
        complete.put("filePreIds", List.of(file));
        complete.put("fileMidIds", List.of(file));
        complete.put("filePostIds", List.of(file));

        long first = add(editor, partial);
        long second = add(editor, complete);

        assertEquals(0, scoreOf(first), "只有安装前一份：不得分");
        assertEquals(7, scoreOf(second), "安装前 / 中 / 后三份齐全：得这个类别的分值");
    }

    @Test
    void addRecord_withSomethingMissing_orWithSomeoneElsesFile_isRefused_andNothingIsWritten() throws Exception {
        long category = anySlotCategory("缺项");
        long customer = fx.customer("激励-缺项", editor, company, null, null);
        long mine = fx.file(editor, "incentive", evidence("缺项"), UPLOADED_AT);
        long theirs = fx.file(colleague, "incentive", evidence("别人的"), UPLOADED_AT);
        Map<String, Object> valid = newRecord(category, customer, "缺项");
        valid.put("filePreIds", List.of(mine));

        assertRefused(valid, "categoryId", null, "请选择激励分类", "没给类别的上传");
        assertRefused(valid, "categoryId", missingCategoryId(), "激励分类不存在或已删除", "类别不存在的上传");
        assertRefused(valid, "customerId", null, "请选择关联客户", "没给客户的上传");
        assertRefused(valid, "customerId", missingCustomerId(), "关联客户不存在或已删除", "客户不存在的上传");
        assertRefused(valid, "filePreIds", null, "请至少上传一个文件", "一份佐证都没有的上传");
        assertRefused(valid, "filePreIds", List.of(theirs), "包含无效文件引用，请重新上传", "引用别人上传的佐证");

        assertEquals(0L, count("SELECT COUNT(*) FROM biz_incentive_record WHERE remark = ?", valid.get("remark")), "六次都被拒了，库里不应有这一条");
    }

    @Test
    void updateRecord_byTheOwner_landsTheGivenFields_andStampsTheEditor() throws Exception {
        Uploaded mine = upload(editor, "编辑");
        String remark = "IT夹具-" + fx.tag() + "-记录-改过的备注";
        long logs = logCount(editor);

        assertOk(call(editor, json(put(RECORDS + "/" + mine.id()), Map.of("remark", remark, "relatedProducts", "IT夹具-产品"))), "本人编辑自己的记录");

        BizIncentiveRecord expected = new BizIncentiveRecord();
        expected.setUserId(editor);
        expected.setCustomerId(mine.customer());
        expected.setRemark(remark);
        expected.setRelatedProducts("IT夹具-产品");
        expected.setUpdatedBy(editor);
        expected.setScore(7);
        assertRowMatches(BizIncentiveRecord.class, mine.id(), expected, "本人编辑自己的记录");
        assertEquals(logs + 1, logCount(editor), "编辑记录进操作日志");
        // 既有行为：请求体是 Map、键不在切面取名字的名单里，详情取地址里的编号段
        assertLatestLog(editor, MODULE, "编辑", "ID:" + mine.id(), "本人编辑自己的记录");
    }

    @Test
    void updateRecord_byTheOwner_switchingToAnotherCustomer_isRefused() throws Exception {
        Uploaded mine = upload(editor, "换客户");
        long another = fx.customer("激励-另一个客户", editor, company, null, null);

        assertBusinessError(call(editor, json(put(RECORDS + "/" + mine.id()), Map.of("customerId", another))), 403, 403, "PERM_DENIED",
                "无权修改记录归属客户", "本人把记录改挂到别的客户");

        assertEquals(mine.customer(), customerIdOf(mine.id()), "被拒的那次没有改");
    }

    @Test
    void updateRecord_ofSomeoneElsesRecord_isRefused_unlessTheEditorHasTheGrantOrIsAnAdmin() throws Exception {
        Uploaded theirs = upload(colleague, "别人的-编辑");
        String original = remarkOf(theirs.id());
        String byGrant = "IT夹具-" + fx.tag() + "-记录-有授权的人改的";
        String byAdmin = "IT夹具-" + fx.tag() + "-记录-管理员改的";
        String path = RECORDS + "/" + theirs.id();

        assertBusinessError(call(editor, json(put(path), Map.of("remark", "IT夹具-改不动"))), 403, 403, "PERM_DENIED", "无权编辑他人记录", "没有授权的人编辑别人的记录");
        assertEquals(original, remarkOf(theirs.id()), "被拒的那次没有改");

        assertOk(call(grantHolder, json(put(path), Map.of("remark", byGrant))), "有编辑授权的人编辑别人的记录");
        assertEquals(byGrant, remarkOf(theirs.id()), "有编辑授权的人改的备注落库");
        assertEquals(grantHolder, updatedByOf(theirs.id()), "最后修改人是有编辑授权的人");

        assertOk(call(admin, json(put(path), Map.of("remark", byAdmin))), "管理员编辑别人的记录");
        assertEquals(byAdmin, remarkOf(theirs.id()), "管理员改的备注落库");
        assertEquals(admin, updatedByOf(theirs.id()), "最后修改人是管理员");
    }

    @Test
    void removeFile_takesTheFileOutOfTheSlot_keepsTheScore_andRefusesToEmptyTheRecord() throws Exception {
        long category = anySlotCategory("移除");
        long customer = fx.customer("激励-移除", editor, company, null, null);
        long first = fx.file(editor, "incentive", evidence("移除-甲"), UPLOADED_AT);
        long second = fx.file(editor, "incentive", evidence("移除-乙"), UPLOADED_AT);
        long third = fx.file(editor, "incentive", evidence("移除-丙"), UPLOADED_AT);
        long target = add(editor, category, customer, "移除", List.of(first, second, third));
        String path = RECORDS + "/" + target + "/remove-file";

        assertBusinessError(call(colleague, json(post(path), Map.of("slot", "pre", "fileId", first))), 403, 403, "PERM_DENIED", "无权编辑他人记录", "别人移除这份佐证");
        assertOk(call(editor, json(post(path), Map.of("slot", "pre", "fileId", first))), "本人移除一份佐证");
        assertEquals("[" + second + "," + third + "]", preSlotOf(target), "安装前槽里应少了这一份");
        assertEquals(7, scoreOf(target), "还留着佐证，分数不变");
        // 既有行为：方法名以 remove 开头，但切面按「POST」记成「创建」
        assertLatestLog(editor, MODULE, "创建", "ID:" + target, "移除佐证进操作日志");

        assertOk(call(editor, json(post(path), Map.of("slot", "pre", "fileId", second))), "本人再移除一份");
        assertBusinessError(call(editor, json(post(path), Map.of("slot", "pre", "fileId", third))), 400, 400, null, "记录至少须保留一份文件", "移除最后一份佐证");
        assertEquals("[" + third + "]", preSlotOf(target), "被拒的那次没有改槽位");
        // 被拒的那一次也进了操作日志：记失败的那条路写的是失败原因
        assertLatestLog(editor, MODULE, "创建", "失败 BusinessException: 记录至少须保留一份文件；如需删除整条记录请使用「删除」", "被拒的移除也进操作日志");
    }

    @Test
    void deleteRecord_byTheOwner_marksTheRowDeleted_putsItInTheRecycleBin_clearsTheReadMarks_andIsLogged() throws Exception {
        Uploaded mine = upload(editor, "删除");
        assertOk(call(editor, post(RECORDS + "/" + mine.id() + "/read")), "删除之前先标记已读");
        fx.cleanupLater("biz_incentive_read", mine.id());
        long logs = logCount(editor);

        assertOk(call(editor, delete(RECORDS + "/" + mine.id())), "本人删除自己的记录");

        assertEquals(1L, count("SELECT COUNT(*) FROM biz_incentive_record WHERE id = ? AND deleted = 1 AND deleted_by = ? AND deleted_reason = '用户删除'",
                mine.id(), editor), "这一行标成已删除，记下是谁删的");
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_incentive_read WHERE record_id = ?", mine.id()), "这条记录上的已读标记一并清掉");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_recycle_bin WHERE biz_type = 'incentive' AND biz_id = ?", mine.id()), "回收站多一行");
        registerRecycleBin(mine.id());
        assertEquals(logs + 1, logCount(editor), "删除记录进操作日志");
        assertLatestLog(editor, MODULE, "删除", "ID:" + mine.id(), "删除记录");
    }

    @Test
    void deleteRecord_ofSomeoneElsesRecord_isRefused_unlessTheDeleterHasTheGrantOrIsAnAdmin() throws Exception {
        Uploaded byGrant = upload(colleague, "别人的-删-授权");
        Uploaded byAdmin = upload(colleague, "别人的-删-管理员");

        assertBusinessError(call(editor, delete(RECORDS + "/" + byGrant.id())), 403, 403, "PERM_DENIED", "无权删除他人记录", "没有授权的人删除别人的记录");
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_incentive_record WHERE id = ? AND deleted = 1", byGrant.id()), "被拒的那次没有删");

        assertOk(call(grantHolder, delete(RECORDS + "/" + byGrant.id())), "有删除授权的人删除别人的记录");
        assertOk(call(admin, delete(RECORDS + "/" + byAdmin.id())), "管理员删除别人的记录");

        assertEquals(0L, count("SELECT COUNT(*) FROM biz_incentive_record WHERE id IN (?, ?) AND deleted = 0", byGrant.id(), byAdmin.id()), "两次都删掉了");
        registerRecycleBin(byGrant.id());
        registerRecycleBin(byAdmin.id());
    }

    @Test
    void deleteRecord_ofAMissingRecord_isRefused_bothForAnOrdinaryUserAndForAnAdmin() throws Exception {
        long missing = missingRecordId();

        assertBusinessError(call(editor, delete(RECORDS + "/" + missing)), 403, 403, "PERM_DENIED", "无权删除他人记录", "没有授权的人删除一条不存在的记录（归属判定那一步就拦下）");
        assertBusinessError(call(admin, delete(RECORDS + "/" + missing)), 404, 404, null, "激励记录不存在或已删除", "管理员删除一条不存在的记录");
    }

    @Test
    void markRead_remembersTheReaderOnce_andTheRecordThenShowsAsRead() throws Exception {
        Uploaded mine = upload(editor, "已读");
        Uploaded theirs = upload(colleague, "别人的-已读");
        String located = BASE + "/customer-records";
        assertTrue(recordItem(call(editor, get(located).param("recordId", String.valueOf(mine.id()))), mine.id()).path("unread").asBoolean(), "没标记过时是未读");

        assertBusinessError(call(editor, post(RECORDS + "/" + theirs.id() + "/read")), 404, 404, null, "记录不存在或无权访问", "标记一条自己看不见的记录");
        assertOk(call(editor, post(RECORDS + "/" + mine.id() + "/read")), "标记已读");
        assertOk(call(editor, post(RECORDS + "/" + mine.id() + "/read")), "再标记一次也不报错");

        assertEquals(1L, count("SELECT COUNT(*) FROM biz_incentive_read WHERE user_id = ? AND record_id = ?", editor, mine.id()), "同一个人对同一条记录只记一行");
        assertFalse(recordItem(call(editor, get(located).param("recordId", String.valueOf(mine.id()))), mine.id()).path("unread").asBoolean(true), "标记之后这条记录算已读");
        fx.cleanupLater("biz_incentive_read", mine.id());
        // 既有行为：标记已读是个写接口，操作日志里跟着多一行「文件 / 创建」
        assertLatestLog(editor, MODULE, "创建", "ID:" + mine.id(), "标记已读进操作日志");
    }

    // ==================== 拒绝 ====================

    @Test
    void aViewer_withoutTheEditAndAddCodes_isDeniedOnTheFourCategoryAndUploadWrites() throws Exception {
        long target = threeSlotCategory("只读");
        BizIncentiveCategory body = categoryBody("只读改不动");

        assertDeniedByPermission(call(viewer, json(post(CATEGORIES), body)), "只能看的人新建类别");
        assertDeniedByPermission(call(viewer, json(put(CATEGORIES + "/" + target), body)), "只能看的人编辑类别");
        assertDeniedByPermission(call(viewer, delete(CATEGORIES + "/" + target)), "只能看的人删除类别");
        assertDeniedByPermission(call(viewer, json(post(RECORDS), newRecord(target, target, "只读"))), "只能看的人上传记录");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_incentive_category WHERE id = ? AND category_name <> ?", target, body.getCategoryName()), "只能看的人动不了这个类别");
    }

    @Test
    void theRankingAndTheReadStatistics_needTheirOwnCodes() throws Exception {
        assertDeniedByPermission(call(viewer, get(BASE + "/scoreboard").param("period", PERIOD)), "只有查看码的人读个人学分榜");
        assertDeniedByPermission(call(viewer, get(BASE + "/ranking").param("period", PERIOD)), "只有查看码的人读排行");
        assertDeniedByPermission(call(viewer, get(BASE + "/category-stats").param("period", PERIOD)), "只有查看码的人读类别统计");
        assertDeniedByPermission(call(viewer, get(BASE + "/read-stats")), "只有查看码的人读阅读统计");
        assertDeniedByPermission(call(viewer, get(BASE + "/read-ranking")), "只有查看码的人读阅读排行");
        assertDeniedByPermission(call(statViewer, get(BASE + "/read-stats")), "有统计码、没有阅读统计码的人读阅读统计");
        assertDeniedByPermission(call(rankViewer, get(BASE + "/category-stats")), "有排行码、没有统计码的人读类别统计");
    }

    @Test
    void aUserWithoutThePermissionCode_isDeniedOnAllEighteenEndpoints() throws Exception {
        long category = threeSlotCategory("无权限-只在树里");
        Uploaded mine = upload(editor, "无权限");
        BizIncentiveCategory categoryBody = categoryBody("无权限改不动");
        String target = RECORDS + "/" + mine.id();

        assertDeniedByPermission(call(outsider, get(CATEGORIES)), "没有权限码的人读类别树");
        assertDeniedByPermission(call(outsider, json(post(CATEGORIES), categoryBody)), "没有权限码的人新建类别");
        assertDeniedByPermission(call(outsider, json(put(CATEGORIES + "/" + category), categoryBody)), "没有权限码的人编辑类别");
        assertDeniedByPermission(call(outsider, delete(CATEGORIES + "/" + category)), "没有权限码的人删除类别");
        assertDeniedByPermission(call(outsider, get(RECORDS)), "没有权限码的人读激励记录");
        assertDeniedByPermission(call(outsider, json(post(RECORDS), newRecord(category, mine.customer(), "无权限"))), "没有权限码的人上传记录");
        assertDeniedByPermission(call(outsider, json(put(target), Map.of("remark", "IT夹具-无权限"))), "没有权限码的人编辑记录");
        assertDeniedByPermission(call(outsider, json(post(target + "/remove-file"), Map.of("slot", "pre", "fileId", mine.file()))), "没有权限码的人移除佐证");
        assertDeniedByPermission(call(outsider, delete(target)), "没有权限码的人删除记录");
        assertDeniedByPermission(call(outsider, post(target + "/read")), "没有权限码的人标记已读");
        assertDeniedByPermission(call(outsider, get(BASE + "/score/customer/" + mine.customer())), "没有权限码的人读客户的激励分");
        assertDeniedByPermission(call(outsider, get(BASE + "/scoreboard")), "没有权限码的人读个人学分榜");
        assertDeniedByPermission(call(outsider, get(BASE + "/ranking")), "没有权限码的人读排行");
        assertDeniedByPermission(call(outsider, get(BASE + "/customer-records")), "没有权限码的人读按客户分组的记录");
        assertDeniedByPermission(call(outsider, get(BASE + "/read-stats")), "没有权限码的人读阅读统计");
        assertDeniedByPermission(call(outsider, get(BASE + "/read-ranking")), "没有权限码的人读阅读排行");
        assertDeniedByPermission(call(outsider, get(BASE + "/category-stats")), "没有权限码的人读类别统计");
        assertDeniedByPermission(call(outsider, get(BASE + "/users")), "没有权限码的人读人员列表");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_incentive_record WHERE id = ? AND deleted = 0", mine.id()), "没有权限码的人删不掉这一条");
    }

    @Test
    void aUserWithDenyRules_isStoppedByTheActionGuardOnTheSevenGuardedWrites() throws Exception {
        long category = anySlotCategory("守卫");
        long customer = fx.customer("激励-守卫", denied, company, null, null);
        long file = fx.file(denied, "incentive", evidence("守卫"), UPLOADED_AT);
        // 这个人配了「禁止新建」，记录经接口建不出来：直接放进库里，让他自己是上传人——不然编辑 / 删除被拒也分不清是守卫拦的还是归属判定拦的
        long target = fx.incentiveRecord(denied, category, customer, PERIOD,
                new ItFixtures.IncentiveSlots(null, "[" + file + "]", null, null, null), 7);
        String renamed = "IT夹具-" + fx.tag() + "-类别-守卫-改";
        long logs = logCount(denied);

        assertDeniedByGuard(call(denied, json(post(RECORDS), newRecord(category, customer, "守卫"))), "create", "配了禁止新建的人上传记录");
        assertDeniedByGuard(call(denied, json(post(CATEGORIES), categoryBody("守卫"))), "create", "配了禁止新建的人新建类别");
        assertDeniedByGuard(call(denied, json(put(RECORDS + "/" + target), Map.of("remark", "IT夹具-守卫"))), "edit", "配了禁止编辑的人编辑自己的记录");
        assertDeniedByGuard(call(denied, json(put(CATEGORIES + "/" + category), categoryBody("守卫-改"))), "edit", "配了禁止编辑的人编辑类别");
        assertDeniedByGuard(call(denied, json(post(RECORDS + "/" + target + "/remove-file"), Map.of("slot", "pre", "fileId", file))), "delete",
                "配了禁止删除的人移除自己记录里的佐证（方法名以 remove 开头，守卫算作删除）");
        assertDeniedByGuard(call(denied, delete(RECORDS + "/" + target)), "delete", "配了禁止删除的人删除自己的记录");
        assertDeniedByGuard(call(denied, delete(CATEGORIES + "/" + category)), "delete", "配了禁止删除的人删除类别");

        assertEquals(logs, logCount(denied), "被守卫拦下的调用不进操作日志");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_incentive_record WHERE id = ? AND deleted = 0 AND remark IS NULL", target), "被拦下的编辑、移除、删除都没有执行");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_incentive_category WHERE id = ? AND category_name <> ?", category, renamed), "被拦下的编辑、删除都没有动这个类别");
        assertEquals(0L, count("SELECT COUNT(*) FROM biz_incentive_record WHERE remark = ?", "IT夹具-" + fx.tag() + "-记录-守卫"), "被拦下的那次上传没有执行");
        // 标记已读的方法名不在守卫认的前缀里：不拦
        assertOk(call(denied, post(RECORDS + "/" + target + "/read")), "标记已读不受这几条规则影响");
        fx.cleanupLater("biz_incentive_read", target);
    }

    // ==================== 夹具与取数 ====================

    /** 一段每个字段都填了的类别请求体：分值 7，排序号每建一个加一 */
    private BizIncentiveCategory categoryBody(String mark) {
        BizIncentiveCategory body = new BizIncentiveCategory();
        body.setCategoryName("IT夹具-" + fx.tag() + "-类别-" + mark);
        body.setCategoryCode("it-" + fx.tag() + "-" + mark);
        body.setScore(7);
        body.setSortOrder(SEQ.incrementAndGet());
        body.setStatus(1);
        return body;
    }

    /** 一段没分享的记录请求体 */
    private Map<String, Object> newRecord(long categoryId, long customerId, String mark) {
        return newRecord(categoryId, customerId, mark, false);
    }

    /** 一段记录请求体：categoryId / customerId / 周期 / 备注，share 为真时这条是分享出去的 */
    private Map<String, Object> newRecord(long categoryId, long customerId, String mark, boolean share) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("categoryId", categoryId);
        body.put("customerId", customerId);
        body.put("period", PERIOD);
        body.put("remark", "IT夹具-" + fx.tag() + "-记录-" + mark);
        if (share) {
            body.put("shared", 1);
        }
        return body;
    }

    /** 一个「安装前 / 中 / 后三份齐全才得分」的类别（编码不在计分规则认的那几个大类里） */
    private long threeSlotCategory(String mark) throws Exception {
        return createCategory(editor, categoryBody(mark));
    }

    /** 一个「任一槽有佐证就得满分」的类别：编码 visit 是计分规则认的「外出参观」大类 */
    private long anySlotCategory(String mark) throws Exception {
        BizIncentiveCategory body = categoryBody(mark);
        body.setCategoryCode("visit");
        return createCategory(editor, body);
    }

    /** 经接口建一个类别（断言成功），登记收尾时删。新建的响应不带编号，按名字找回来（名字带标记和用途，不会重） */
    private long createCategory(long userId, BizIncentiveCategory body) throws Exception {
        assertOk(call(userId, json(post(CATEGORIES), body)), "建一个激励类别");
        long id = appJdbc.queryForObject("SELECT id FROM biz_incentive_category WHERE category_name = ?", Long.class, body.getCategoryName());
        fx.cleanupLater(CATEGORY_TABLE, id);
        return id;
    }

    /** 一个人自己的一条记录，这条用例专用：「任一槽有佐证就得 7 分」的类别、客户、一份安装前佐证都是新建的 */
    private Uploaded upload(long ownerId, String mark) throws Exception {
        return upload(ownerId, mark, false);
    }

    /** 同上；share 为真时这条记录是分享出去的（别人也看得到） */
    private Uploaded upload(long ownerId, String mark, boolean share) throws Exception {
        long category = anySlotCategory(mark);
        long customer = fx.customer("激励-" + mark, ownerId, company, null, null);
        long file = fx.file(ownerId, "incentive", evidence(mark), UPLOADED_AT);
        Map<String, Object> body = newRecord(category, customer, mark, share);
        body.put("filePreIds", List.of(file));
        return new Uploaded(add(ownerId, body), category, customer, file);
    }

    /** 经「上传记录」建一条：安装前槽放这几份佐证 */
    private long add(long userId, long categoryId, long customerId, String mark, List<Long> preFiles) throws Exception {
        Map<String, Object> body = newRecord(categoryId, customerId, mark);
        body.put("filePreIds", preFiles);
        return add(userId, body);
    }

    /** 发出去、断言成功，按备注（带标记和用途，不会重）把编号找回来，登记收尾时删 */
    private long add(long userId, Map<String, Object> body) throws Exception {
        assertOk(call(userId, json(post(RECORDS), body)), "上传一条激励记录");
        long id = appJdbc.queryForObject("SELECT id FROM biz_incentive_record WHERE user_id = ? AND remark = ?", Long.class, userId, body.get("remark"));
        fx.cleanupLater(RECORD_TABLE, id);
        // 列表按创建时间倒序，这一列只精确到秒：每条钉一个不重复的时刻，免得并列的两条在两次读之间换位置
        appJdbc.update("UPDATE biz_incentive_record SET created_at = ? WHERE id = ?", CREATED_BASE.plusHours(SEQ.incrementAndGet()), id);
        return id;
    }

    /** 把请求体的这一项换成这个值（null = 去掉这一项）再发出去，应被拒 */
    private void assertRefused(Map<String, Object> body, String key, Object value, String message, String what) throws Exception {
        Map<String, Object> attempt = new LinkedHashMap<>(body);
        attempt.remove(key);
        if (value != null) {
            attempt.put(key, value);
        }
        assertBusinessError(call(editor, json(post(RECORDS), attempt)), 400, 400, null, message, what);
    }

    /** 这条记录删除后进回收站的那一行，登记给收尾 */
    private void registerRecycleBin(long recordId) {
        for (Long binId : appJdbc.queryForList("SELECT id FROM biz_recycle_bin WHERE biz_type = 'incentive' AND biz_id = ?", Long.class, recordId)) {
            fx.cleanupLater("biz_recycle_bin", binId);
        }
    }

    private String evidence(String mark) {
        return "IT夹具-" + fx.tag() + "-佐证-" + mark + ".bin";
    }

    private String categoryNameOf(long id) {
        return appJdbc.queryForObject("SELECT category_name FROM biz_incentive_category WHERE id = ?", String.class, id);
    }

    private int scoreOf(long id) {
        return appJdbc.queryForObject("SELECT score FROM biz_incentive_record WHERE id = ?", Integer.class, id);
    }

    private int scoreSumOf(long userId) {
        return appJdbc.queryForObject("SELECT COALESCE(SUM(score), 0) FROM biz_incentive_record WHERE user_id = ? AND period = ? AND deleted = 0",
                Integer.class, userId, PERIOD);
    }

    private String preSlotOf(long id) {
        return appJdbc.queryForObject("SELECT file_pre_id FROM biz_incentive_record WHERE id = ?", String.class, id);
    }

    private String remarkOf(long id) {
        return appJdbc.queryForObject("SELECT remark FROM biz_incentive_record WHERE id = ?", String.class, id);
    }

    private long updatedByOf(long id) {
        return appJdbc.queryForObject("SELECT updated_by FROM biz_incentive_record WHERE id = ?", Long.class, id);
    }

    private long customerIdOf(long id) {
        return appJdbc.queryForObject("SELECT customer_id FROM biz_incentive_record WHERE id = ?", Long.class, id);
    }

    /** 三个肯定不存在的编号 */
    private long missingCategoryId() {
        return appJdbc.queryForObject("SELECT COALESCE(MAX(id), 0) + 100000 FROM biz_incentive_category", Long.class);
    }

    private long missingCustomerId() {
        return appJdbc.queryForObject("SELECT COALESCE(MAX(id), 0) + 100000 FROM biz_customer", Long.class);
    }

    private long missingRecordId() {
        return appJdbc.queryForObject("SELECT COALESCE(MAX(id), 0) + 100000 FROM biz_incentive_record", Long.class);
    }

    /** 数组里「这个键的值是这个编号」的那一项 */
    private static JsonNode itemWhere(JsonNode array, String key, long id) {
        for (JsonNode item : array) {
            if (item.path(key).asLong() == id) {
                return item;
            }
        }
        throw new AssertionError("数组里没有 " + key + "=" + id + " 的那一项: " + array);
    }

    private static JsonNode itemWithId(JsonNode array, long id) {
        return itemWhere(array, "id", id);
    }

    /** 一串编号 */
    private static List<Long> longs(JsonNode array) {
        List<Long> values = new ArrayList<>();
        for (JsonNode item : array) {
            values.add(item.asLong());
        }
        return values;
    }

    /** 类别树（连嵌套的子类别）里编号是这一个的节点 */
    private static JsonNode categoryNode(JsonNode tree, long id) {
        JsonNode found = findCategory(tree, id);
        assertNotNull(found, () -> "类别树里没有编号 " + id + " 的类别");
        return found;
    }

    private static JsonNode findCategory(JsonNode tree, long id) {
        for (JsonNode node : tree) {
            if (node.path("id").asLong() == id) {
                return node;
            }
            JsonNode deeper = findCategory(node.path("children"), id);
            if (deeper != null) {
                return deeper;
            }
        }
        return null;
    }

    /** 按客户分组的接口发出来的数据里，编号是这一条的那条记录 */
    private JsonNode recordItem(Reply reply, long id) {
        return recordItem(assertOk(reply, "按客户分组的记录").path("data"), id);
    }

    /** 按客户分组的列表里，编号是这一条的那条记录 */
    private static JsonNode recordItem(JsonNode grouped, long id) {
        for (JsonNode customer : grouped) {
            for (JsonNode row : customer.path("records")) {
                if (row.path("id").asLong() == id) {
                    return row;
                }
            }
        }
        throw new AssertionError("按客户分组的记录里没有编号 " + id + " 的记录");
    }

    private IncentiveService service() {
        return applicationContext.getBean(IncentiveService.class);
    }

    /** 一条经「上传记录」建出来的记录，和它这条用例专用的类别、客户、安装前佐证 */
    private record Uploaded(long id, long category, long customer, long file) {
    }
}
