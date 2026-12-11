package com.aigicrm.it;

import com.aigicrm.module.system.controller.SysPermissionRuleController;
import com.aigicrm.module.system.entity.SysPermissionRule;
import com.aigicrm.module.system.service.SysPermissionRuleService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 完整环境的钉】权限规则控制器在真应用上端到端打一遍（2026-12-11）。
 * 底座和几类断言的说明见 {@link AbstractControllerFullEnvIT}。
 *
 * <p>四个接口：读列表、新建、编辑、删除（真删）。钉的是登记；列表 = 服务给的；
 * 新建：四个必填项留空各自 400、库里不写；编码重复 400；成功时库里那一行逐列相同、操作日志多一行；
 * 编辑、删除：库里对了、操作日志多一行；只能看的人调写接口 → 403；没有权限码 → 403；
 * 配了守卫规则 → 三个写接口都被拦；字段规则把规则取值那一栏去掉。</p>
 *
 * <p>夹具建的都是「列过滤」类型的规则，不绑给任何人——绑了的规则会改变别人的行为。
 * 行都是经接口建出来的（收尾时删）。</p>
 */
class SysPermissionRuleControllerFullEnvIT extends AbstractControllerFullEnvIT {

    private static final String COLLECTION = "/api/system/rules";
    private static final String VIEW = "system:rule:view";
    private static final String ADD = "system:rule:add";
    private static final String EDIT = "system:rule:edit";
    private static final String REMOVE = "system:rule:delete";
    /** 动作守卫认的实体名：控制器类名去掉 Controller、首字母小写 */
    private static final String GUARD_ENTITY = "sysPermissionRule";
    /** 被隐藏的字段 */
    private static final String HIDDEN = "ruleValue";
    private static final String TABLE = "sys_permission_rule";

    /** 新增时必填的四项：哪一栏、留空时的文案 */
    private static final List<Required> REQUIRED = List.of(
            new Required("name", SysPermissionRule::setName, "规则名称不能为空"),
            new Required("code", SysPermissionRule::setCode, "规则编码不能为空"),
            new Required("targetEntity", SysPermissionRule::setTargetEntity, "目标实体不能为空"),
            new Required("ruleType", SysPermissionRule::setRuleType, "规则类型不能为空"));

    private long editor;
    private long viewer;
    private long outsider;
    private long denied;
    private long ruleBound;
    /** 建夹具时经接口建的一条规则 */
    private long seeded;

    @BeforeAll
    void seed() throws Exception {
        editor = userWith("规则-编辑", VIEW, ADD, EDIT, REMOVE);
        viewer = userWith("规则-查看", VIEW);
        outsider = userWith("规则-无权限");
        denied = userWith("规则-守卫", VIEW, ADD, EDIT, REMOVE);
        denyActions(denied, "规则-守卫", GUARD_ENTITY, "create", "edit", "delete");
        ruleBound = userWith("规则-隐藏取值", VIEW);
        bindRule(ruleBound, "规则-隐藏取值", "field_visible", "customer", "{\"hidden\":[\"" + HIDDEN + "\"]}");
        seeded = create("已有", "seed");
    }

    // ==================== 登记 ====================

    @Test
    void registeredEndpoints_areExactlyTheRecordedOnes() {
        assertEndpoints(SysPermissionRuleController.class,
                "DELETE /api/system/rules/{id}=delete",
                "GET /api/system/rules=list",
                "POST /api/system/rules=create",
                "PUT /api/system/rules/{id}=update");
    }

    // ==================== 读 ====================

    @Test
    void theListSentOut_equalsWhatTheServiceGivesTheSameUser() throws Exception {
        Reply reply = call(viewer, get(COLLECTION));

        assertDataEqualsService(viewer, reply, this::list, "有权限码的人调规则列表");
        assertTrue(ids(assertOk(reply, "规则列表").path("data")).contains(seeded), "建夹具时建的那条规则应在列表里（停用的也在）");
    }

    @Test
    void aUserWithAHiddenFieldRule_getsTheListWithoutThatField() throws Exception {
        assertFilteredLikeService(ruleBound, call(ruleBound, get(COLLECTION)), HIDDEN, this::list, "配了隐藏「" + HIDDEN + "」的人调规则列表");
    }

    // ==================== 写：新建 ====================

    @Test
    void create_landsEveryFieldInTheRow_andIsLogged() throws Exception {
        SysPermissionRule body = request("新建-落库", "create");
        long logs = logCount(editor);

        assertOk(call(editor, json(post(COLLECTION), body)), "新建规则");

        assertRowMatches(SysPermissionRule.class, remember(body), body, "新建规则");
        assertEquals(logs + 1, logCount(editor), "新建进操作日志");
        assertLatestLog(editor, "系统", "创建", body.getName(), "新建规则（详情是规则名称；12-11 钉的还是空串）");
    }

    @Test
    void create_withARequiredFieldBlank_isRejectedWithThatFieldsMessage() throws Exception {
        for (Required required : REQUIRED) {
            SysPermissionRule body = request("留空-" + required.field(), "blank-" + required.field());
            required.set().accept(body, "  ");

            Reply reply = call(editor, json(post(COLLECTION), body));

            assertBusinessError(reply, 400, 400, null, required.message(), "新建规则时「" + required.field() + "」留空");
        }
        assertEquals(0L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE code LIKE ?", "it-" + fx.tag() + "-rule-blank-%"),
                "四次都被拒了，库里不应多出行");
    }

    @Test
    void create_withACodeAlreadyInUse_isRefused() throws Exception {
        SysPermissionRule body = request("重复编码", "dup");
        body.setCode(codeOf(seeded));

        Reply reply = call(editor, json(post(COLLECTION), body));

        assertBusinessError(reply, 400, 400, null, "规则编码已存在", "编码重复的新建");
        assertEquals(0L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE name = ?", body.getName()), "被拒了，库里不应有这一行");
    }

    // ==================== 写：编辑、删除 ====================

    @Test
    void update_landsInTheRow_andIsLogged() throws Exception {
        long target = create("被改的", "edit");
        SysPermissionRule body = new SysPermissionRule();
        body.setName("IT夹具-" + fx.tag() + "-规则-改过的");
        body.setDescription("IT夹具-" + fx.tag() + "-改过的说明");
        body.setPriority(9);
        long logs = logCount(editor);

        Reply reply = call(editor, json(put(COLLECTION + "/" + target), body));

        assertOk(reply, "编辑规则");
        assertRowMatches(SysPermissionRule.class, target, body, "编辑规则");
        assertEquals(logs + 1, logCount(editor), "编辑进操作日志");
        assertLatestLog(editor, "系统", "编辑", body.getName(), "编辑规则（详情是规则名称，12-11 钉的还是 ID）");
    }

    @Test
    void delete_removesTheRow_andIsLogged() throws Exception {
        long target = create("被删的", "del");
        long logs = logCount(editor);

        Reply reply = call(editor, delete(COLLECTION + "/" + target));

        assertOk(reply, "删除规则");
        assertEquals(0L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE id = ?", target), "删除是真删：库里不应再有这一行");
        assertEquals(logs + 1, logCount(editor), "删除进操作日志");
        assertLatestLog(editor, "系统", "删除", "ID:" + target, "删除规则");
    }

    // ==================== 拒绝 ====================

    @Test
    void aViewer_withoutTheWriteCodes_isDeniedOnAllThreeWrites() throws Exception {
        long target = create("只读用例的", "viewer");
        SysPermissionRule body = request("只读建不出", "viewer-new");

        assertDeniedByPermission(call(viewer, json(post(COLLECTION), body)), "只能看的人新建规则");
        assertDeniedByPermission(call(viewer, json(put(COLLECTION + "/" + target), body)), "只能看的人编辑规则");
        assertDeniedByPermission(call(viewer, delete(COLLECTION + "/" + target)), "只能看的人删除规则");
        assertEquals(1L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE id = ?", target), "只能看的人删不掉这一行");
    }

    @Test
    void aUserWithoutThePermissionCode_isDeniedOnAllFourEndpoints() throws Exception {
        long target = create("无权限用例的", "outsider");
        SysPermissionRule body = request("无权限建不出", "outsider-new");

        assertDeniedByPermission(call(outsider, get(COLLECTION)), "没有权限码的人调规则列表");
        assertDeniedByPermission(call(outsider, json(post(COLLECTION), body)), "没有权限码的人新建规则");
        assertDeniedByPermission(call(outsider, json(put(COLLECTION + "/" + target), body)), "没有权限码的人编辑规则");
        assertDeniedByPermission(call(outsider, delete(COLLECTION + "/" + target)), "没有权限码的人删除规则");
        assertEquals(1L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE id = ?", target), "没有权限码的人删不掉这一行");
    }

    @Test
    void aUserWithDenyRules_isStoppedByTheActionGuardOnAllThreeWrites() throws Exception {
        long target = create("守卫用例的", "guard");
        long before = count("SELECT COUNT(*) FROM " + TABLE);
        SysPermissionRule body = request("守卫建不出", "guard-new");

        assertDeniedByGuard(call(denied, json(post(COLLECTION), body)), "create", "配了禁止新建的人新建规则");
        assertDeniedByGuard(call(denied, json(put(COLLECTION + "/" + target), body)), "edit", "配了禁止编辑的人编辑规则");
        assertDeniedByGuard(call(denied, delete(COLLECTION + "/" + target)), "delete", "配了禁止删除的人删除规则");

        assertEquals(before, count("SELECT COUNT(*) FROM " + TABLE), "被守卫拦下的那次新建没有执行");
        assertEquals(1L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE id = ?", target), "被守卫拦下的那次删除没有执行");
    }

    // ==================== 夹具与取数 ====================

    /** 一条「列过滤」规则的请求体：每个业务字段都填了，停用、不绑给任何人 */
    private SysPermissionRule request(String mark, String codeSuffix) {
        SysPermissionRule rule = new SysPermissionRule();
        rule.setName("IT夹具-" + fx.tag() + "-规则-" + mark);
        rule.setCode("it-" + fx.tag() + "-rule-" + codeSuffix);
        rule.setTargetEntity("customer");
        rule.setRuleType("column_filter");
        rule.setTargetColumn("status");
        rule.setOperator("eq");
        rule.setRuleValue("1");
        rule.setDescription("IT夹具-" + fx.tag() + "-规则说明-" + mark);
        rule.setPriority(5);
        rule.setStatus(0);
        return rule;
    }

    /** 经接口建一条规则（收尾时删）。返回它的编号。新建接口不带数据回传，编号按编码从库里找 */
    private long create(String mark, String codeSuffix) throws Exception {
        SysPermissionRule body = request(mark, codeSuffix);
        assertOk(call(editor, json(post(COLLECTION), body)), "建一条规则");
        return remember(body);
    }

    /** 按编码找出刚建出来的那一行，登记收尾时删 */
    private long remember(SysPermissionRule body) {
        long id = appJdbc.queryForObject("SELECT id FROM " + TABLE + " WHERE code = ?", Long.class, body.getCode());
        fx.cleanupLater(TABLE, id);
        return id;
    }

    private String codeOf(long id) {
        return appJdbc.queryForObject("SELECT code FROM " + TABLE + " WHERE id = ?", String.class, id);
    }

    private List<SysPermissionRule> list() {
        return applicationContext.getBean(SysPermissionRuleService.class).list();
    }

    /** 一栏必填项：名字、怎么设它、留空时的文案 */
    private record Required(String field, BiConsumer<SysPermissionRule, String> set, String message) {
    }
}
