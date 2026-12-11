package com.aigicrm.module.system.controller;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.ControllerHttpSupport;
import com.aigicrm.architecture.dto.ControllerJsonPins;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.module.system.entity.SysDept;
import com.aigicrm.module.system.service.OrgAdminService;
import com.aigicrm.module.system.service.SysDeptService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 部门八个接口对外的行为（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210，清控制器之前先钉）：部门树、部门列表、增改删，加组织管理员三件。
 * 搬之前，请求体直接读成实体交给服务、服务给的实体原样发出去（不入库的 children / leaderName 两栏也在 JSON 里）；
 * 搬之后，请求体读成 Request、经门面转成实体，出参经门面转成 Response。这个文件在两种情况下都原样跑、一个字不改。
 * 完整环境里的那一层另见 {@code SysDeptControllerFullEnvIT}。
 */
class SysDeptControllerShapeTest {

    private static final String COLLECTION = "/api/system/depts";
    private static final String NAME_REQUIRED = "部门名称不能为空";

    private final SysDeptService deptService = mock(SysDeptService.class);
    private final OrgAdminService orgAdminService = mock(OrgAdminService.class);
    private final MockMvc mockMvc = ControllerHttpSupport.mockMvc(SysDeptController.class,
            Map.of(SysDeptService.class, deptService, OrgAdminService.class, orgAdminService));

    // ==================== 读 ====================

    @Test
    void tree_isSentExactlyAsTheServiceGivesIt_childrenIncluded() {
        SysDept root = SampleValues.fill(SysDept.class);
        when(deptService.tree()).thenReturn(List.of(root));

        ControllerJsonPins.assertDataIs(List.of(root), mockMvc, get(COLLECTION + "/tree"),
                "部门树应是服务给的那棵（子部门、负责人姓名都在内）");
    }

    @Test
    void list_isSentExactlyAsTheServiceGivesIt() {
        List<SysDept> depts = List.of(SampleValues.fill(SysDept.class), SampleValues.fill(SysDept.class));
        when(deptService.list()).thenReturn(depts);

        ControllerJsonPins.assertDataIs(depts, mockMvc, get(COLLECTION), "列表应是服务给的那两个对象");
    }

    @Test
    void treeAndList_nothing_stayAsTheServiceGaveThem() {
        when(deptService.tree()).thenReturn(null);
        when(deptService.list()).thenReturn(List.of());

        ControllerJsonPins.assertDataIs(null, mockMvc, get(COLLECTION + "/tree"), "服务给 null 时应原样发 null");
        ControllerJsonPins.assertDataIs(List.of(), mockMvc, get(COLLECTION), "服务给空列表时应原样发空列表");
    }

    @Test
    void getAdmins_isSentExactlyAsTheServiceGivesIt() {
        List<Map<String, Object>> admins = List.of(Map.of("userId", 3L, "realName", "样本甲"));
        when(orgAdminService.getOrgAdmins(7L)).thenReturn(admins);

        ControllerJsonPins.assertDataIs(admins, mockMvc, get(COLLECTION + "/7/admins"), "组织管理员应是服务给的那一列");
    }

    // ==================== 写 ====================

    @Test
    void create_handsTheServiceTheBodyReadStraightIntoTheEntity() {
        String body = filledBody();

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(COLLECTION), body);

        ControllerJsonPins.assertEmptySuccess(result, "新建成功、不带数据");
        SysDept sent = ControllerJsonPins.received(SysDept.class, captor -> verify(deptService).create(captor.capture()));
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, SysDept.class), sent,
                "服务应该收到和「把这段请求体直接读成实体」一模一样的对象");
    }

    @Test
    void create_bodyWithAnUnknownField_isIgnored() {
        String body = filledBody().replaceFirst("\\{", "{\"nope\":1,");

        ControllerJsonPins.sendJson(mockMvc, post(COLLECTION), body);

        SysDept sent = ControllerJsonPins.received(SysDept.class, captor -> verify(deptService).create(captor.capture()));
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, SysDept.class), sent, "请求体里多出来的字段应被忽略，其余照旧");
    }

    @Test
    void create_withTheNameBlank_isRejectedBeforeReachingTheService() {
        List<String> bodies = List.of("{\"deptCode\":\"d1\",\"deptName\":\" \"}", "{\"deptCode\":\"d1\"}", "{\"deptCode\":\"d1\",\"deptName\":\"\"}");
        for (String body : bodies) {
            ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, post(COLLECTION), body), NAME_REQUIRED);
        }
        verifyNoInteractions(deptService);
    }

    @Test
    void create_noBody_isRejectedBeforeReachingTheService() {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, post(COLLECTION));

        assertEquals(400, result.getResponse().getStatus());
        verifyNoInteractions(deptService);
    }

    @Test
    void update_takesTheIdFromThePath_andEverythingElseFromTheBody() {
        String body = filledBody();
        SysDept expected = ControllerJsonPins.read(body, SysDept.class);
        expected.setId(42L);

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(COLLECTION + "/42"), body);

        ControllerJsonPins.assertEmptySuccess(result, "编辑成功、不带数据");
        SysDept sent = ControllerJsonPins.received(SysDept.class, captor -> verify(deptService).update(captor.capture()));
        ControllerJsonPins.assertSameJson(expected, sent, "编号取路径上的，其余取请求体的");
    }

    @Test
    void update_withTheNameBlank_isRejectedBeforeReachingTheService() {
        List<String> bodies = List.of("{\"deptCode\":\"d1\",\"deptName\":\" \"}", "{\"deptCode\":\"d1\"}");
        for (String body : bodies) {
            ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, put(COLLECTION + "/42"), body), NAME_REQUIRED);
        }
        verifyNoInteractions(deptService);
    }

    @Test
    void delete_passesTheIdThrough_andRepliesWithAnEmptySuccess() {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, delete(COLLECTION + "/42"));

        ControllerJsonPins.assertEmptySuccess(result, "删除成功、不带数据");
        verify(deptService).delete(42L);
    }

    @Test
    void addAdmin_passesTheDeptIdAndTheUserIdThrough() {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, post(COLLECTION + "/7/admins").param("userId", "9"));

        ControllerJsonPins.assertEmptySuccess(result, "添加成功、不带数据");
        verify(orgAdminService).addOrgAdmin(7L, 9L);
    }

    @Test
    void addAdmin_withoutTheUserId_isRejectedBeforeReachingTheService() {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, post(COLLECTION + "/7/admins"));

        ControllerJsonPins.assertRejected(result, "缺少必要参数：userId");
        verifyNoInteractions(orgAdminService);
    }

    @Test
    void removeAdmin_passesTheAdminIdThrough_theDeptIdIsNotUsed() {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, delete(COLLECTION + "/7/admins/55"));

        ControllerJsonPins.assertEmptySuccess(result, "移除成功、不带数据");
        verify(orgAdminService).removeOrgAdmin(55L);
    }

    private static String filledBody() {
        return AppJson.text(SampleValues.fill(SysDept.class));
    }
}
