package com.aigicrm.it;

import com.aigicrm.module.system.controller.SysDictController;
import com.aigicrm.module.system.entity.SysDictData;
import com.aigicrm.module.system.entity.SysDictType;
import com.aigicrm.module.system.service.SysDictService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 完整环境的钉】字典控制器在真应用上端到端打一遍（2026-12-11）。
 * 底座和几类断言的说明见 {@link AbstractControllerFullEnvIT}。
 *
 * <p>十个接口：字典类型（读列表、读模块下拉、新建、编辑、删除）和字典数据（按编码读、按类型读、新建、编辑、删除）。
 * 钉的是登记；读 = 服务给的（按编码读只带启用的、按类型读全带；这两个只要登录）；
 * 新建：名称 / 编码 / 标签留空、没带所属类型 → 400、库里不写；编码重复 → 400；模块不认识 → 400，没带模块归到 common；
 * 同一个类型下标签、键值不能重复 → 400；内置的字典类型删不掉；删除类型连带删它的数据；
 * 写成功时库里那一行逐列相同、操作日志多一行；没有权限码 → 403（按编码 / 按类型读除外）；配了守卫规则 → 六个写接口都被拦；
 * 字段规则把备注那一栏去掉。</p>
 *
 * <p>夹具：类型和数据都是经接口建的（收尾时删）。</p>
 */
class SysDictControllerFullEnvIT extends AbstractControllerFullEnvIT {

    private static final String BASE = "/api/system/dict";
    private static final String TYPES = BASE + "/types";
    private static final String DATA = BASE + "/data";
    private static final String VIEW = "system:config:view";
    private static final String EDIT = "system:config:edit";
    /** 动作守卫认的实体名：控制器类名去掉 Controller、首字母小写 */
    private static final String GUARD_ENTITY = "sysDict";
    /** 被隐藏的字段 */
    private static final String HIDDEN = "remark";

    private long editor;
    private long viewer;
    private long outsider;
    private long denied;
    private long ruleBound;

    @BeforeAll
    void seed() {
        editor = userWith("字典-编辑", VIEW, EDIT);
        viewer = userWith("字典-查看", VIEW);
        outsider = userWith("字典-无权限");
        denied = userWith("字典-守卫", VIEW, EDIT);
        denyActions(denied, "字典-守卫", GUARD_ENTITY, "create", "edit", "delete");
        ruleBound = userWith("字典-隐藏备注", VIEW);
        bindRule(ruleBound, "字典-隐藏备注", "field_visible", "customer", "{\"hidden\":[\"" + HIDDEN + "\"]}");
    }

    // ==================== 登记 ====================

    @Test
    void registeredEndpoints_areExactlyTheRecordedOnes() {
        assertEndpoints(SysDictController.class,
                "DELETE /api/system/dict/data/{id}=deleteData",
                "DELETE /api/system/dict/types/{id}=deleteType",
                "GET /api/system/dict/data/{dictCode}=listData",
                "GET /api/system/dict/data/type/{typeId}=listDataByTypeId",
                "GET /api/system/dict/modules=modules",
                "GET /api/system/dict/types=listTypes",
                "POST /api/system/dict/data=createData",
                "POST /api/system/dict/types=createType",
                "PUT /api/system/dict/data/{id}=updateData",
                "PUT /api/system/dict/types/{id}=updateType");
    }

    // ==================== 读 ====================

    @Test
    void theTypeListAndTheModuleList_equalWhatTheServiceGivesTheSameUser() throws Exception {
        long type = createType(editor, "列表里的", null);

        Reply reply = call(viewer, get(TYPES));
        assertDataEqualsService(viewer, reply, () -> service().listTypes(), "有权限码的人调字典类型列表");
        assertTrue(ids(assertOk(reply, "字典类型列表").path("data")).contains(type), "建出来的那个类型应在列表里");
        assertDataEqualsService(viewer, call(viewer, get(BASE + "/modules")), () -> service().listModules(), "模块下拉");
    }

    @Test
    void dataByCode_holdsOnlyTheEnabledItems_dataByTypeHoldsThemAll_bothNeedOnlyALogin() throws Exception {
        long type = createType(editor, "带数据的", null);
        long on = createData(editor, type, "启用的", "on", 1);
        long off = createData(editor, type, "停用的", "off", 0);

        Reply byCode = call(outsider, get(DATA + "/" + codeOfType(type)));
        assertDataEqualsService(outsider, byCode, () -> service().listDataByCode(codeOfType(type)), "按编码读字典数据");

        List<Long> shown = ids(assertOk(byCode, "按编码读").path("data"));
        assertTrue(shown.contains(on), "启用的那一项应在");
        assertFalse(shown.contains(off), "停用的那一项不在");

        Reply byType = call(outsider, get(DATA + "/type/" + type));
        assertDataEqualsService(outsider, byType, () -> service().listDataByTypeId(type), "按类型读字典数据");
        List<Long> all = ids(assertOk(byType, "按类型读").path("data"));
        assertTrue(all.contains(on) && all.contains(off), "按类型读时启用的、停用的都在");
    }

    @Test
    void dataOfAnUnknownCode_isAnEmptyList() throws Exception {
        JsonNode body = assertOk(call(outsider, get(DATA + "/it-" + fx.tag() + "-no-such-code")), "读一个不存在的字典编码");

        assertEquals(0, body.path("data").size(), "不存在的编码：空列表（既有行为：不报 404）");
    }

    @Test
    void aUserWithAHiddenFieldRule_getsTheTypeListWithoutThatField() throws Exception {
        assertFilteredLikeService(ruleBound, call(ruleBound, get(TYPES)), HIDDEN, () -> service().listTypes(),
                "配了隐藏「" + HIDDEN + "」的人调字典类型列表");
    }

    // ==================== 写：字典类型 ====================

    @Test
    void createType_landsInTheRow_sortsAnUnspecifiedModuleIntoCommon_andIsLogged() throws Exception {
        SysDictType body = type("新建", null);
        long logs = logCount(editor);

        long id = createType(editor, body);

        assertRowMatches(SysDictType.class, id, body, "新建字典类型");
        assertEquals("common", appJdbc.queryForObject("SELECT module_code FROM sys_dict_type WHERE id = ?", String.class, id),
                "没带模块的归到 common");
        assertEquals(logs + 1, logCount(editor), "新建进操作日志");
        assertLatestLog(editor, "系统", "创建", body.getDictName(), "新建字典类型（详情是字典名称；12-11 钉的还是空串）");
    }

    @Test
    void createType_withARequiredFieldBlank_orAModuleNobodyKnows_isRefused() throws Exception {
        long before = count("SELECT COUNT(*) FROM sys_dict_type");
        SysDictType noName = type("没名字", null);
        noName.setDictName("  ");
        assertBusinessError(call(editor, json(post(TYPES), noName)), 400, 400, null, "字典名称不能为空", "名称留空的新建");

        SysDictType noCode = type("没编码", null);
        noCode.setDictCode("  ");
        assertBusinessError(call(editor, json(post(TYPES), noCode)), 400, 400, null, "字典编码不能为空", "编码留空的新建");

        SysDictType oddModule = type("怪模块", "no-such-module");
        assertBusinessError(call(editor, json(post(TYPES), oddModule)), 400, 400, null, "未知字典模块: no-such-module", "模块不认识的新建");

        assertEquals(before, count("SELECT COUNT(*) FROM sys_dict_type"), "三次都被拒了，库里不应多出行");
    }

    @Test
    void createType_withACodeAlreadyInUse_isRefused() throws Exception {
        long existing = createType(editor, "已有的", null);
        SysDictType body = type("重复编码", null);
        body.setDictCode(codeOfType(existing));

        assertBusinessError(call(editor, json(post(TYPES), body)), 400, 400, null, "字典编码已存在", "编码重复的新建");
    }

    @Test
    void updateType_landsInTheRow_andIsLogged_andABlankNameIsRefused() throws Exception {
        long target = createType(editor, "被改的", "customer");
        SysDictType body = new SysDictType();
        body.setDictName("IT夹具-" + fx.tag() + "-字典-改过的");
        body.setRemark("IT夹具-" + fx.tag() + "-备注-改过的");
        long logs = logCount(editor);

        assertOk(call(editor, json(put(TYPES + "/" + target), body)), "编辑字典类型");

        assertRowMatches(SysDictType.class, target, body, "编辑字典类型");
        assertEquals("customer", appJdbc.queryForObject("SELECT module_code FROM sys_dict_type WHERE id = ?", String.class, target),
                "没带模块就保留原来的模块");
        assertEquals(logs + 1, logCount(editor), "编辑进操作日志");
        assertLatestLog(editor, "系统", "编辑", body.getDictName(), "编辑字典类型（详情是字典名称，12-11 钉的还是 ID）");

        // 显式传空串的模块：服务把它归到 common 再落库（所以不拿它去逐列比，单独看库里那一列）
        SysDictType blankModule = new SysDictType();
        blankModule.setDictName(body.getDictName());
        blankModule.setModuleCode("");
        assertOk(call(editor, json(put(TYPES + "/" + target), blankModule)), "模块传空串的编辑");
        assertEquals("common", appJdbc.queryForObject("SELECT module_code FROM sys_dict_type WHERE id = ?", String.class, target),
                "模块传空串归到 common");

        SysDictType blank = new SysDictType();
        blank.setDictName("  ");
        assertBusinessError(call(editor, json(put(TYPES + "/" + target), blank)), 400, 400, null, "字典名称不能为空", "名称留空的编辑");
    }

    @Test
    void deleteType_removesTheRow_andItsData_andIsLogged_butABuiltInTypeIsKept() throws Exception {
        long target = createType(editor, "被删的", null);
        long item = createData(editor, target, "跟着走的", "x", 1);
        long logs = logCount(editor);

        assertOk(call(editor, delete(TYPES + "/" + target)), "删除字典类型");

        assertEquals(0L, count("SELECT COUNT(*) FROM sys_dict_type WHERE id = ?", target), "删除是真删：库里不应再有这一行");
        assertEquals(0L, count("SELECT COUNT(*) FROM sys_dict_data WHERE id = ?", item), "它的数据一并删掉");
        assertEquals(logs + 1, logCount(editor), "删除进操作日志");
        assertLatestLog(editor, "系统", "删除", "ID:" + target, "删除字典类型");

        Long builtIn = appJdbc.query("SELECT id FROM sys_dict_type WHERE built_in = 1 ORDER BY id LIMIT 1", (row, index) -> row.getLong(1))
                .stream().findFirst().orElse(null);
        if (builtIn != null) {
            assertBusinessError(call(editor, delete(TYPES + "/" + builtIn)), 400, 400, null, "系统内置字典不允许删除", "删一个内置的字典类型");
            assertEquals(1L, count("SELECT COUNT(*) FROM sys_dict_type WHERE id = ?", builtIn), "内置的那个还在");
        }
    }

    // ==================== 写：字典数据 ====================

    @Test
    void createData_landsInTheRow_andIsLogged() throws Exception {
        long type = createType(editor, "数据所属的", null);
        SysDictData body = item(type, "新建", "new", 1);
        long logs = logCount(editor);

        long id = createData(editor, body);

        assertRowMatches(SysDictData.class, id, body, "新建字典数据");
        assertEquals(logs + 1, logCount(editor), "新建进操作日志");
        assertLatestLog(editor, "系统", "创建", body.getDictLabel(), "新建字典数据（详情是字典标签；12-11 钉的还是空串）");
    }

    @Test
    void createData_withoutAType_orWithABlankLabel_orWithARepeatedLabelOrValue_isRefused() throws Exception {
        long type = createType(editor, "查重用的", null);
        createData(editor, type, "已有的", "v1", 1);
        long before = count("SELECT COUNT(*) FROM sys_dict_data");

        SysDictData noType = new SysDictData();
        noType.setDictLabel("IT夹具-" + fx.tag() + "-项-没类型");
        assertBusinessError(call(editor, json(post(DATA), noType)), 400, 400, null, "所属字典类型不能为空", "没带所属类型的新建");

        SysDictData noLabel = item(type, "空标签", "v2", 1);
        noLabel.setDictLabel("  ");
        assertBusinessError(call(editor, json(post(DATA), noLabel)), 400, 400, null, "字典标签不能为空", "标签留空的新建");
        assertBusinessError(call(editor, json(post(DATA), item(type, "已有的", "v3", 1))), 400, 400, null,
                "字典标签「IT夹具-" + fx.tag() + "-项-已有的」在该类型下已存在", "标签重复的新建");
        assertBusinessError(call(editor, json(post(DATA), item(type, "键值重复", "v1", 1))), 400, 400, null, "字典键值「v1」在该类型下已存在",
                "键值重复的新建");

        assertEquals(before, count("SELECT COUNT(*) FROM sys_dict_data"), "四次都被拒了，库里不应多出行");
    }

    @Test
    void updateData_landsInTheRow_andIsLogged_andABlankLabelIsRefused() throws Exception {
        long type = createType(editor, "改数据用的", null);
        long target = createData(editor, type, "被改的", "before", 1);
        SysDictData body = new SysDictData();
        body.setDictLabel("IT夹具-" + fx.tag() + "-项-改过的");
        body.setSortOrder(8);
        long logs = logCount(editor);

        assertOk(call(editor, json(put(DATA + "/" + target), body)), "编辑字典数据");

        assertRowMatches(SysDictData.class, target, body, "编辑字典数据");
        assertEquals(logs + 1, logCount(editor), "编辑进操作日志");
        assertLatestLog(editor, "系统", "编辑", body.getDictLabel(), "编辑字典数据（详情是字典标签，12-11 钉的还是 ID）");

        SysDictData blank = new SysDictData();
        blank.setDictLabel("  ");
        assertBusinessError(call(editor, json(put(DATA + "/" + target), blank)), 400, 400, null, "字典标签不能为空", "标签留空的编辑");
    }

    @Test
    void deleteData_removesTheRow_andIsLogged() throws Exception {
        long type = createType(editor, "删数据用的", null);
        long target = createData(editor, type, "被删的", "gone", 1);
        long logs = logCount(editor);

        assertOk(call(editor, delete(DATA + "/" + target)), "删除字典数据");

        assertEquals(0L, count("SELECT COUNT(*) FROM sys_dict_data WHERE id = ?", target), "删除是真删：库里不应再有这一行");
        assertEquals(logs + 1, logCount(editor), "删除进操作日志");
        assertLatestLog(editor, "系统", "删除", "ID:" + target, "删除字典数据");
    }

    // ==================== 拒绝 ====================

    @Test
    void aUserWithoutThePermissionCode_canReadDataOnly() throws Exception {
        long type = createType(editor, "无权限用例的", null);
        long item = createData(editor, type, "无权限用例的项", "x", 1);

        assertDeniedByPermission(call(outsider, get(TYPES)), "没有权限码的人调字典类型列表");
        assertDeniedByPermission(call(outsider, get(BASE + "/modules")), "没有权限码的人调模块下拉");
        assertDeniedByPermission(call(outsider, json(post(TYPES), type("无权限建不出", null))), "没有权限码的人新建字典类型");
        assertDeniedByPermission(call(outsider, json(put(TYPES + "/" + type), type("无权限改不动", null))), "没有权限码的人编辑字典类型");
        assertDeniedByPermission(call(outsider, delete(TYPES + "/" + type)), "没有权限码的人删除字典类型");
        assertDeniedByPermission(call(outsider, json(post(DATA), item(type, "无权限建不出", "y", 1))), "没有权限码的人新建字典数据");
        assertDeniedByPermission(call(outsider, json(put(DATA + "/" + item), item(type, "无权限改不动", "z", 1))), "没有权限码的人编辑字典数据");
        assertDeniedByPermission(call(outsider, delete(DATA + "/" + item)), "没有权限码的人删除字典数据");
        assertOk(call(outsider, get(DATA + "/type/" + type)), "按类型读只要登录");
    }

    @Test
    void aViewer_cannotWrite() throws Exception {
        long type = createType(editor, "只读用例的", null);
        long item = createData(editor, type, "只读用例的项", "x", 1);

        assertDeniedByPermission(call(viewer, json(post(TYPES), type("只读建不出", null))), "只能看的人新建字典类型");
        assertDeniedByPermission(call(viewer, json(put(TYPES + "/" + type), type("只读改不动", null))), "只能看的人编辑字典类型");
        assertDeniedByPermission(call(viewer, delete(TYPES + "/" + type)), "只能看的人删除字典类型");
        assertDeniedByPermission(call(viewer, json(post(DATA), item(type, "只读建不出", "y", 1))), "只能看的人新建字典数据");
        assertDeniedByPermission(call(viewer, json(put(DATA + "/" + item), item(type, "只读改不动", "z", 1))), "只能看的人编辑字典数据");
        assertDeniedByPermission(call(viewer, delete(DATA + "/" + item)), "只能看的人删除字典数据");
    }

    @Test
    void aUserWithDenyRules_isStoppedByTheActionGuardOnAllSixWrites() throws Exception {
        long type = createType(editor, "守卫用例的", null);
        long item = createData(editor, type, "守卫用例的项", "x", 1);
        long typesBefore = count("SELECT COUNT(*) FROM sys_dict_type");
        long dataBefore = count("SELECT COUNT(*) FROM sys_dict_data");

        assertDeniedByGuard(call(denied, json(post(TYPES), type("守卫建不出", null))), "create", "配了禁止新建的人新建字典类型");
        assertDeniedByGuard(call(denied, json(post(DATA), item(type, "守卫建不出", "y", 1))), "create", "配了禁止新建的人新建字典数据");
        assertDeniedByGuard(call(denied, json(put(TYPES + "/" + type), type("守卫改不动", null))), "edit", "配了禁止编辑的人编辑字典类型");
        assertDeniedByGuard(call(denied, json(put(DATA + "/" + item), item(type, "守卫改不动", "z", 1))), "edit", "配了禁止编辑的人编辑字典数据");
        assertDeniedByGuard(call(denied, delete(TYPES + "/" + type)), "delete", "配了禁止删除的人删除字典类型");
        assertDeniedByGuard(call(denied, delete(DATA + "/" + item)), "delete", "配了禁止删除的人删除字典数据");

        assertEquals(typesBefore, count("SELECT COUNT(*) FROM sys_dict_type"), "被守卫拦下的那次新建没有执行");
        assertEquals(dataBefore, count("SELECT COUNT(*) FROM sys_dict_data"), "被守卫拦下的写都没有执行");
        assertEquals(1L, count("SELECT COUNT(*) FROM sys_dict_type WHERE id = ?", type), "被守卫拦下的那次删除没有执行");
    }

    // ==================== 夹具与取数 ====================

    /** 一段字典类型的请求体。moduleCode 为 null 表示不带模块 */
    private SysDictType type(String mark, String moduleCode) {
        SysDictType type = new SysDictType();
        type.setDictName("IT夹具-" + fx.tag() + "-字典-" + mark);
        type.setDictCode("it-" + fx.tag() + "-dict-" + mark);
        type.setModuleCode(moduleCode);
        type.setStatus(1);
        type.setRemark("IT夹具-" + fx.tag() + "-备注-" + mark);
        return type;
    }

    /** 一段字典数据的请求体 */
    private SysDictData item(long typeId, String mark, String value, int status) {
        SysDictData data = new SysDictData();
        data.setDictTypeId(typeId);
        data.setDictLabel("IT夹具-" + fx.tag() + "-项-" + mark);
        data.setDictValue(value);
        data.setSortOrder(3);
        data.setStatus(status);
        return data;
    }

    /** 经接口建一个字典类型（断言成功），登记收尾时删。返回它的编号 */
    private long createType(long userId, SysDictType body) throws Exception {
        assertOk(call(userId, json(post(TYPES), body)), "建一个字典类型");
        long id = appJdbc.queryForObject("SELECT id FROM sys_dict_type WHERE dict_code = ?", Long.class, body.getDictCode());
        fx.cleanupLater("sys_dict_type", id);
        return id;
    }

    private long createType(long userId, String mark, String moduleCode) throws Exception {
        return createType(userId, type(mark, moduleCode));
    }

    /** 经接口建一条字典数据（断言成功），登记收尾时删。返回它的编号 */
    private long createData(long userId, SysDictData body) throws Exception {
        assertOk(call(userId, json(post(DATA), body)), "建一条字典数据");
        long id = appJdbc.queryForObject("SELECT id FROM sys_dict_data WHERE dict_label = ?", Long.class, body.getDictLabel());
        fx.cleanupLater("sys_dict_data", id);
        return id;
    }

    private long createData(long userId, long typeId, String mark, String value, int status) throws Exception {
        return createData(userId, item(typeId, mark, value, status));
    }

    private String codeOfType(long typeId) {
        return appJdbc.queryForObject("SELECT dict_code FROM sys_dict_type WHERE id = ?", String.class, typeId);
    }

    private SysDictService service() {
        return applicationContext.getBean(SysDictService.class);
    }
}
