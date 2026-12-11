package com.aigicrm.it;

import com.aigicrm.module.system.controller.SysPositionController;
import com.aigicrm.module.system.entity.SysPosition;
import com.aigicrm.module.system.service.SysPositionService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 完整环境的钉】岗位控制器在真应用上端到端打一遍（2026-12-11）。
 * 底座和几类断言的说明见 {@link AbstractControllerFullEnvIT}。
 *
 * <p>八个接口：读列表、新建、编辑、删除，岗位的规则（读、保存），用户的岗位（读、指派）。
 * 钉的是登记；列表、岗位的规则、用户的岗位 = 服务给的；
 * 新建：名称留空、编码留空各自 400、编码重复 400、往别的集团建 403，库里都不写；成功时库里那一行逐列相同、
 * 集团默认落到建的人所在的集团、操作日志多一行；
 * 编辑：库里对了，带了规则编号就重建绑定（不带就不动，带一个空列表是清空）；删除：连带清掉规则绑定和用户分配；
 * 规则：保存是清空重建，请求体里不带规则编号就是清空；
 * 指派：没有「指派」权限码的人，不带规则的岗位照常、带规则的岗位 → 403（提权防护）；有这个权限码的照常；
 * 第一个指派的是主岗位；岗位不存在 → 400、原来的分配不动；
 * 只能看的人调写接口 → 403；没有权限码 → 403（「查看人员」那个权限码也能读用户的岗位，但列表、指派不行）；
 * 配了守卫规则 → 新建、编辑、保存规则、删除、指派五个写接口都被拦（指派靠方法上的 @ActionGuard，ACTION-GUARD-COVERAGE-DELTA-20261212）；
 * 字段规则把说明那一栏去掉。</p>
 *
 * <p>夹具：岗位都是经接口建的（收尾时删）；规则用夹具直接插，只绑在夹具岗位上；指派只指给夹具账号。</p>
 */
class SysPositionControllerFullEnvIT extends AbstractControllerFullEnvIT {

    private static final String COLLECTION = "/api/system/positions";
    private static final String VIEW = "system:position:view";
    private static final String ADD = "system:position:add";
    private static final String EDIT = "system:position:edit";
    private static final String REMOVE = "system:position:delete";
    private static final String RULE_EDIT = "system:position:rule:edit";
    private static final String USER_EDIT = "system:user:edit";
    private static final String ASSIGN = "system:user:assign";
    private static final String TABLE = "sys_position";
    private static final String POSITION_RULES = "sys_position_rule";
    private static final String USER_POSITIONS = "sys_user_position";
    /** 动作守卫认的实体名：控制器类名去掉 Controller、首字母小写 */
    private static final String GUARD_ENTITY = "sysPosition";
    /** 被隐藏的字段 */
    private static final String HIDDEN = "description";
    /** 一条「藏一个谁都没有的字段」的规则取值：绑给谁都改变不了任何人的行为 */
    private static final String HARMLESS_RULE = "{\"hidden\":[\"noSuchField\"]}";

    private long editor;
    private long viewer;
    private long userViewer;
    private long assigner;
    private long outsider;
    private long admin;
    private long denied;
    private long ruleBound;
    /** 建夹具时经接口建的一个岗位 */
    private long seeded;
    /** 两条规则：甲的优先级在前 */
    private long ruleA;
    private long ruleB;
    /** 经接口建出来的岗位，收尾时先清掉它们的绑定 */
    private final List<Long> created = new ArrayList<>();
    private int seq;

    @BeforeAll
    void seed() throws Exception {
        editor = userWith("岗位-编辑", VIEW, ADD, EDIT, REMOVE, RULE_EDIT, USER_EDIT);
        viewer = userWith("岗位-查看", VIEW);
        userViewer = userWith("岗位-看人员", "system:user:view");
        assigner = userWith("岗位-指派", ASSIGN);
        outsider = userWith("岗位-无权限");
        admin = adminIn(company, "岗位-管理员", VIEW, ADD, EDIT, REMOVE, RULE_EDIT, ASSIGN);
        denied = userWith("岗位-守卫", VIEW, ADD, EDIT, REMOVE, RULE_EDIT, USER_EDIT);
        denyActions(denied, "岗位-守卫", GUARD_ENTITY, "create", "edit", "delete");
        ruleBound = userWith("岗位-隐藏说明", VIEW);
        bindRule(ruleBound, "岗位-隐藏说明", "field_visible", "customer", "{\"hidden\":[\"" + HIDDEN + "\"]}");
        seeded = create(editor, "已有", "seed");
        ruleA = fx.freeRule("field_visible", "customer", HARMLESS_RULE, 1);
        ruleB = fx.freeRule("field_visible", "customer", HARMLESS_RULE, 2);
    }

    /** 经接口建出来的绑定（岗位—规则、用户—岗位）夹具没登记过，基类收尾不知道要先删它们 */
    @AfterAll
    void cleanBindings() {
        for (long position : created) {
            appJdbc.update("DELETE FROM " + POSITION_RULES + " WHERE position_id = ?", position);
            appJdbc.update("DELETE FROM " + USER_POSITIONS + " WHERE position_id = ?", position);
        }
        for (long user : List.of(editor, viewer, userViewer, assigner, outsider, admin, denied, ruleBound)) {
            appJdbc.update("DELETE FROM " + USER_POSITIONS + " WHERE user_id = ?", user);
        }
    }

    // ==================== 登记 ====================

    @Test
    void registeredEndpoints_areExactlyTheRecordedOnes() {
        assertEndpoints(SysPositionController.class,
                "DELETE /api/system/positions/{id}=delete",
                "GET /api/system/positions=list",
                "GET /api/system/positions/{positionId}/rules=getRules",
                "GET /api/system/positions/users/{userId}=getUserPositions",
                "POST /api/system/positions=create",
                "PUT /api/system/positions/{id}=update",
                "PUT /api/system/positions/{positionId}/rules=updateRules",
                "PUT /api/system/positions/users/{userId}=assignUserPositions");
    }

    // ==================== 读 ====================

    @Test
    void theListSentOut_equalsWhatTheServiceGivesTheSameUser() throws Exception {
        Reply reply = call(viewer, get(COLLECTION));

        assertDataEqualsService(viewer, reply, () -> service().list(), "有权限码的人调岗位列表");
        assertTrue(ids(assertOk(reply, "岗位列表").path("data")).contains(seeded), "建夹具时建的那个岗位应在列表里");
    }

    @Test
    void aUserWithAHiddenFieldRule_getsTheListWithoutThatField() throws Exception {
        assertFilteredLikeService(ruleBound, call(ruleBound, get(COLLECTION)), HIDDEN, () -> service().list(),
                "配了隐藏「说明」的人调岗位列表");
    }

    @Test
    void thePositionsRules_areSentExactlyAsTheServiceGivesThem() throws Exception {
        long target = create(editor, "有规则的", "rules");
        assertOk(saveRules(editor, target, List.of(ruleB, ruleA)), "先绑两条规则");

        Reply reply = call(viewer, get(COLLECTION + "/" + target + "/rules"));

        assertDataEqualsService(viewer, reply, () -> service().getRules(target), "有权限码的人读岗位的规则");
        assertEquals(List.of(ruleA, ruleB), ids(assertOk(reply, "岗位的规则").path("data")), "按优先级排：甲在前、乙在后");
    }

    // ==================== 写：岗位本身 ====================

    @Test
    void create_landsEveryFieldInTheRow_defaultsTheGroupToTheCreators_andIsLogged() throws Exception {
        SysPosition body = request("新建", "create");
        body.setOrgId(company);
        long logs = logCount(editor);

        long id = create(editor, body);

        assertRowMatches(SysPosition.class, id, body, "新建岗位");
        assertEquals(1L, count("SELECT group_id FROM " + TABLE + " WHERE id = ?", id), "没带集团时落到建的人所在的集团（主集团）");
        assertEquals(logs + 1, logCount(editor), "新建进操作日志");
        assertLatestLog(editor, "系统", "创建", body.getName(), "新建岗位（详情是岗位名称；12-11 钉的还是空串）");
    }

    @Test
    void create_withTheNameOrTheCodeMissing_isRejectedWithThatFieldsMessage_andNothingIsWritten() throws Exception {
        long before = count("SELECT COUNT(*) FROM " + TABLE);

        assertBusinessError(call(editor, json(post(COLLECTION), Map.of())), 400, 400, null, "岗位名称不能为空", "空请求体的新建");
        assertBusinessError(call(editor, json(post(COLLECTION), Map.of("code", "it-blank"))), 400, 400, null, "岗位名称不能为空", "没带名称的新建");
        assertBusinessError(call(editor, json(post(COLLECTION), Map.of("code", "it-blank", "name", " "))), 400, 400, null, "岗位名称不能为空", "名称留空的新建");
        assertBusinessError(call(editor, json(post(COLLECTION), Map.of("name", "甲"))), 400, 400, null, "岗位编码不能为空", "没带编码的新建");
        assertBusinessError(call(editor, json(post(COLLECTION), Map.of("name", "甲", "code", " "))), 400, 400, null, "岗位编码不能为空", "编码留空的新建");

        assertEquals(before, count("SELECT COUNT(*) FROM " + TABLE), "五次都被拒了，库里不应多出行");
    }

    @Test
    void create_withACodeAlreadyInUse_isRefused() throws Exception {
        SysPosition body = request("重复编码", "dup");
        body.setCode(codeOf(seeded));

        assertBusinessError(call(editor, json(post(COLLECTION), body)), 400, 400, null, "岗位编码已存在", "编码重复的新建");
        assertEquals(0L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE name = ?", body.getName()), "被拒了，库里不应有这一行");
    }

    @Test
    void create_intoAnotherGroup_isRefused() throws Exception {
        long elsewhere = fx.group("别的集团");
        SysPosition body = request("别的集团的", "other");
        body.setGroupId(elsewhere);

        assertBusinessError(call(editor, json(post(COLLECTION), body)), 403, 403, null, "无权在该集团创建岗位", "往别的集团建岗位");
        assertEquals(0L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE name = ?", body.getName()), "被拒了，库里不应有这一行");
    }

    @Test
    void update_landsInTheRow_andIsLogged() throws Exception {
        long target = create(editor, "被改的", "edit");
        SysPosition body = new SysPosition();
        body.setName("IT夹具-" + fx.tag() + "-岗位-改过的");
        body.setDescription("IT夹具-" + fx.tag() + "-改过的说明");
        body.setSort(9);
        long logs = logCount(editor);

        assertOk(call(editor, json(put(COLLECTION + "/" + target), body)), "编辑岗位");

        assertRowMatches(SysPosition.class, target, body, "编辑岗位");
        assertEquals(logs + 1, logCount(editor), "编辑进操作日志");
        assertLatestLog(editor, "系统", "编辑", body.getName(), "编辑岗位（详情是岗位名称，12-11 钉的还是 ID）");
    }

    @Test
    void update_rebuildsTheRulesOnlyWhenTheBodyCarriesThem() throws Exception {
        long target = create(editor, "编辑带规则的", "edit-rules");
        SysPosition withRules = new SysPosition();
        withRules.setRuleIds(List.of(ruleB, ruleA));

        assertOk(call(editor, json(put(COLLECTION + "/" + target), withRules)), "编辑岗位时带规则编号");
        assertEquals(List.of(ruleA, ruleB), rulesOf(target), "带了规则编号：绑定重建");

        assertOk(call(editor, json(put(COLLECTION + "/" + target), Map.of("name", "IT夹具-" + fx.tag() + "-岗位-改了名"))),
                "编辑岗位时不带规则编号");
        assertEquals(List.of(ruleA, ruleB), rulesOf(target), "不带规则编号（既有行为）：已有的绑定不动");

        assertOk(call(editor, json(put(COLLECTION + "/" + target), Map.of("ruleIds", List.of()))), "编辑岗位时带一个空的规则编号列表");
        assertEquals(List.of(), rulesOf(target), "带一个空的列表：绑定清空");
    }

    @Test
    void delete_removesTheRow_itsRuleBindings_andTheUsersAssignments_andIsLogged() throws Exception {
        long target = create(editor, "被删的", "del");
        assertOk(saveRules(editor, target, List.of(ruleA)), "给岗位绑一条规则");
        // 指派交给管理员：岗位带了规则，没有「指派」权限码的人指派不了（见下面那条用例）
        assertOk(assign(admin, viewer, List.of(target, seeded)), "把这个岗位和一个别的岗位指派给别人");
        assertEquals(List.of(target + ":1", seeded + ":0"), assignmentsOf(viewer), "先确认这个岗位已经分配给了人");
        long logs = logCount(editor);

        assertOk(call(editor, delete(COLLECTION + "/" + target)), "删除岗位");

        assertEquals(0L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE id = ?", target), "删除是真删：库里不应再有这一行");
        assertEquals(List.of(), rulesOf(target), "连带清掉这个岗位的规则绑定");
        assertEquals(List.of(seeded + ":0"), assignmentsOf(viewer), "连带清掉这个岗位的用户分配，别的岗位留着");
        assertEquals(logs + 1, logCount(editor), "删除进操作日志");
        assertLatestLog(editor, "系统", "删除", "ID:" + target, "删除岗位");
    }

    // ==================== 写：岗位的规则 ====================

    @Test
    void saveRules_rebuildsTheBindings_andIsLogged() throws Exception {
        long target = create(editor, "存规则的", "save");
        long logs = logCount(editor);

        assertOk(saveRules(editor, target, List.of(ruleA, ruleB)), "绑两条规则");
        assertEquals(List.of(ruleA, ruleB), rulesOf(target), "两条都绑上");

        assertOk(saveRules(editor, target, List.of(ruleB)), "换成一条");
        assertEquals(List.of(ruleB), rulesOf(target), "保存是清空重建");

        assertOk(saveRulesWithoutIds(editor, target), "请求体里不带规则编号");
        assertEquals(List.of(), rulesOf(target), "请求体里不带规则编号（既有行为）：清空");

        assertEquals(logs + 3, logCount(editor), "三次保存都进操作日志");
        assertLatestLog(editor, "系统", "编辑", "ID:" + target, "保存岗位的规则");
    }

    // ==================== 写：用户的岗位 ====================

    @Test
    void aUsersPositions_areSentExactlyAsTheServiceGivesThem_andTheFirstOneAssignedIsPrimary() throws Exception {
        long first = create(editor, "第一个", "first");
        long second = create(editor, "第二个", "second");
        long logs = logCount(admin);

        assertOk(assign(admin, viewer, List.of()), "先清空");
        assertOk(assign(admin, viewer, List.of(first)), "管理员指派一个岗位");

        assertEquals(List.of(first + ":1"), assignmentsOf(viewer), "这一条是主岗位");
        assertDataEqualsService(viewer, call(viewer, get(COLLECTION + "/users/" + viewer)), () -> service().getUserPositions(viewer),
                "读自己的岗位");
        assertEquals(logs + 2, logCount(admin), "指派进操作日志");
        assertLatestLog(admin, "系统", "编辑", "ID:" + viewer, "管理员指派岗位");

        assertOk(assign(admin, viewer, List.of(second, first)), "再指派两个");
        assertEquals(List.of(second + ":1", first + ":0"), assignmentsOf(viewer), "清空重建，第一个是主岗位");
        JsonNode both = assertOk(call(viewer, get(COLLECTION + "/users/" + viewer)), "读自己的两个岗位").path("data");
        assertEquals(Stream.of(first, second).sorted().toList(), ids(both).stream().sorted().toList(), "两个岗位都在");

        assertOk(assign(admin, viewer, List.of()), "带一个空的岗位编号列表");
        assertEquals(List.of(), assignmentsOf(viewer), "带一个空的列表：清空");
        assertOk(assign(admin, viewer, List.of(first)), "再指派一个");
        assertOk(assignWithoutIds(admin, viewer), "请求体里不带岗位编号");
        assertEquals(List.of(), assignmentsOf(viewer), "请求体里不带岗位编号（既有行为）：清空");
    }

    @Test
    void readingSomeonesPositions_alsoTakesTheUserViewCode_onItsOwnItCanNeitherListNorAssign() throws Exception {
        assertOk(call(userViewer, get(COLLECTION + "/users/" + viewer)), "只有「查看人员」权限码的人读别人的岗位");
        assertDeniedByPermission(call(userViewer, get(COLLECTION)), "只有「查看人员」权限码的人调岗位列表");
        assertDeniedByPermission(assign(userViewer, viewer, List.of()), "只有「查看人员」权限码的人指派岗位");
    }

    @Test
    void assigning_withoutTheAssignCode_onlyPositionsWithoutRulesGoThrough() throws Exception {
        long plain = create(editor, "不带规则的", "plain");
        long carrying = create(editor, "带规则的", "carrying");
        assertOk(saveRules(editor, carrying, List.of(ruleA)), "给一个岗位绑上规则");
        assertOk(assign(editor, editor, List.of()), "先清空自己的岗位");

        // 没有「指派」权限码（提权防护）：不带规则的岗位照常指派给自己
        assertOk(assign(editor, editor, List.of(plain)), "指派不带规则的岗位");
        assertEquals(List.of(plain + ":1"), assignmentsOf(editor), "不带规则的岗位指派上了");

        assertBusinessError(assign(editor, editor, List.of(carrying)), 403, 403, null, "无权指派携带权限规则的岗位", "指派带规则的岗位");
        assertBusinessError(assign(editor, editor, List.of(plain, carrying)), 403, 403, null, "无权指派携带权限规则的岗位", "列表里混了一个带规则的");
        assertEquals(List.of(plain + ":1"), assignmentsOf(editor), "被拒了，原来的分配不动");

        // 有「指派」权限码：带规则的岗位照常
        assertOk(assign(assigner, assigner, List.of(carrying)), "有权限码的人指派带规则的岗位给自己");
        assertEquals(List.of(carrying + ":1"), assignmentsOf(assigner), "指派上了");
        assertOk(assign(admin, viewer, List.of(carrying)), "管理员指派带规则的岗位给别人");
        assertEquals(List.of(carrying + ":1"), assignmentsOf(viewer), "指派上了");

        assertOk(assign(editor, editor, List.of()), "收尾：清空自己的岗位");
        assertOk(assign(admin, viewer, List.of()), "收尾：清空别人的");
    }

    @Test
    void assigningAnUnknownPosition_isRefused_andTheOldAssignmentsStay() throws Exception {
        long before = assignmentsOf(viewer).size();

        assertBusinessError(assign(admin, viewer, List.of(999_999_999L)), 400, 400, null, "岗位不存在", "指派一个不存在的岗位");
        assertEquals(before, assignmentsOf(viewer).size(), "被拒了，原来的分配不动");
    }

    // ==================== 拒绝 ====================

    @Test
    void aViewer_cannotWrite() throws Exception {
        long target = create(editor, "只读用例的", "viewer");

        assertDeniedByPermission(call(viewer, json(post(COLLECTION), request("只读建不出", "viewer-new"))), "只能看的人新建岗位");
        assertDeniedByPermission(call(viewer, json(put(COLLECTION + "/" + target), request("只读改不动", "viewer-edit"))), "只能看的人编辑岗位");
        assertDeniedByPermission(call(viewer, delete(COLLECTION + "/" + target)), "只能看的人删除岗位");
        assertDeniedByPermission(saveRules(viewer, target, List.of(ruleA)), "只能看的人保存岗位的规则");
        assertDeniedByPermission(assign(viewer, viewer, List.of(target)), "只能看的人指派岗位");
        assertEquals(1L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE id = ?", target), "删不掉这一行");
        assertEquals(List.of(), rulesOf(target), "规则也没绑上");
        assertEquals(List.of(), assignmentsOf(viewer), "岗位也没指派上");
    }

    @Test
    void aUserWithoutThePermissionCode_isDeniedOnAllEightEndpoints() throws Exception {
        long target = create(editor, "无权限用例的", "outsider");

        assertDeniedByPermission(call(outsider, get(COLLECTION)), "没有权限码的人调岗位列表");
        assertDeniedByPermission(call(outsider, json(post(COLLECTION), request("无权限建不出", "outsider-new"))), "没有权限码的人新建岗位");
        assertDeniedByPermission(call(outsider, json(put(COLLECTION + "/" + target), request("无权限改不动", "outsider-edit"))), "没有权限码的人编辑岗位");
        assertDeniedByPermission(call(outsider, delete(COLLECTION + "/" + target)), "没有权限码的人删除岗位");
        assertDeniedByPermission(call(outsider, get(COLLECTION + "/" + target + "/rules")), "没有权限码的人读岗位的规则");
        assertDeniedByPermission(saveRules(outsider, target, List.of(ruleA)), "没有权限码的人保存岗位的规则");
        assertDeniedByPermission(call(outsider, get(COLLECTION + "/users/" + viewer)), "没有权限码的人读别人的岗位");
        assertDeniedByPermission(assign(outsider, viewer, List.of(target)), "没有权限码的人指派岗位");
        assertEquals(1L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE id = ?", target), "没有权限码的人删不掉这一行");
    }

    @Test
    void aUserWithDenyRules_isStoppedByTheActionGuardOnAllFiveWrites() throws Exception {
        long target = create(editor, "守卫用例的", "guard");
        long before = count("SELECT COUNT(*) FROM " + TABLE);

        assertDeniedByGuard(call(denied, json(post(COLLECTION), request("守卫建不出", "guard-new"))), "create", "配了禁止新建的人新建岗位");
        assertDeniedByGuard(call(denied, json(put(COLLECTION + "/" + target), request("守卫改不动", "guard-edit"))), "edit", "配了禁止编辑的人编辑岗位");
        // 保存规则的方法名以 update 开头，守卫算它是「编辑」
        assertDeniedByGuard(saveRules(denied, target, List.of(ruleA)), "edit", "配了禁止编辑的人保存岗位的规则");
        assertDeniedByGuard(call(denied, delete(COLLECTION + "/" + target)), "delete", "配了禁止删除的人删除岗位");
        // 【ACTION-GUARD-COVERAGE-DELTA-20261212】指派的方法名（assign…）不在守卫认的前缀里，12-11 钉的还是「配了规则也照样能指派」；
        // 现在方法上标了 @ActionGuard("edit")
        assertDeniedByGuard(assign(denied, denied, List.of(target)), "edit", "配了禁止编辑的人指派岗位");

        assertEquals(before, count("SELECT COUNT(*) FROM " + TABLE), "被守卫拦下的那次新建没有执行");
        assertEquals(1L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE id = ?", target), "被守卫拦下的那次删除没有执行");
        assertEquals(List.of(), rulesOf(target), "被守卫拦下的那次保存规则没有执行");
        assertEquals(List.of(), positionsOf(denied, target), "被守卫拦下的那次指派没有执行");
    }

    // ==================== 夹具与取数 ====================

    /** 一段请求体：不带集团、不带组织，排序号每个岗位一个（列表按它排，不并列） */
    private SysPosition request(String mark, String codeSuffix) {
        SysPosition position = new SysPosition();
        position.setName("IT夹具-" + fx.tag() + "-岗位-" + mark);
        position.setCode("it-" + fx.tag() + "-position-" + codeSuffix);
        position.setDescription("IT夹具-" + fx.tag() + "-岗位说明-" + mark);
        position.setStatus(1);
        seq = seq + 1;
        position.setSort(100 + seq);
        return position;
    }

    /** 经接口建一个岗位（断言成功），登记收尾时删。返回它的编号——新建接口不带数据回传，按编码从库里找 */
    private long create(long userId, String mark, String codeSuffix) throws Exception {
        return create(userId, request(mark, codeSuffix));
    }

    private long create(long userId, SysPosition body) throws Exception {
        assertOk(call(userId, json(post(COLLECTION), body)), "建一个岗位");
        long id = appJdbc.queryForObject("SELECT id FROM " + TABLE + " WHERE code = ?", Long.class, body.getCode());
        fx.cleanupLater(TABLE, id);
        created.add(id);
        return id;
    }

    private Reply saveRules(long userId, long positionId, List<Long> ruleIds) throws Exception {
        return call(userId, json(put(COLLECTION + "/" + positionId + "/rules"), Map.of("ruleIds", ruleIds)));
    }

    private Reply saveRulesWithoutIds(long userId, long positionId) throws Exception {
        return call(userId, json(put(COLLECTION + "/" + positionId + "/rules"), Map.of()));
    }

    private Reply assign(long userId, long targetUser, List<Long> positionIds) throws Exception {
        return call(userId, json(put(COLLECTION + "/users/" + targetUser), Map.of("positionIds", positionIds)));
    }

    private Reply assignWithoutIds(long userId, long targetUser) throws Exception {
        return call(userId, json(put(COLLECTION + "/users/" + targetUser), Map.of()));
    }

    private String codeOf(long id) {
        return appJdbc.queryForObject("SELECT code FROM " + TABLE + " WHERE id = ?", String.class, id);
    }

    /** 一个岗位现在绑的规则编号（从小到大） */
    private List<Long> rulesOf(long positionId) {
        return appJdbc.queryForList("SELECT rule_id FROM " + POSITION_RULES + " WHERE position_id = ? ORDER BY rule_id",
                Long.class, positionId);
    }

    /** 一个人的岗位分配，每条写成「岗位编号:是不是主岗位」，按建的先后 */
    private List<String> assignmentsOf(long userId) {
        return appJdbc.queryForList("SELECT CONCAT(position_id, ':', is_primary) FROM " + USER_POSITIONS
                + " WHERE user_id = ? ORDER BY id", String.class, userId);
    }

    /** 一个人身上某一个岗位的分配，写法同 {@link #assignmentsOf}（这个人别的岗位不算） */
    private List<String> positionsOf(long userId, long positionId) {
        return appJdbc.queryForList("SELECT CONCAT(position_id, ':', is_primary) FROM " + USER_POSITIONS
                + " WHERE user_id = ? AND position_id = ? ORDER BY id", String.class, userId, positionId);
    }

    private SysPositionService service() {
        return applicationContext.getBean(SysPositionService.class);
    }
}
