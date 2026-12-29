package com.aigicrm.module.system.controller;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.ControllerHttpSupport;
import com.aigicrm.architecture.dto.ControllerJsonPins;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.common.BusinessException;
import com.aigicrm.module.system.entity.SysRole;
import com.aigicrm.module.system.service.SysRoleFacade;
import com.aigicrm.module.system.service.SysRoleService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 角色七个接口对外的行为（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210，清控制器之前先钉）。
 * 搬之前，请求体直接读成实体交给服务、服务给的实体原样发出去（不入库的 menuIds / orgIds 两栏也在 JSON 里）；
 * 搬之后，请求体读成 Request、经门面转成实体，出参经门面转成 Response。这个文件在两种情况下都原样跑、一个字不改。
 * 【2026-12-29 D2 修订】角色 CRUD API 封旧写通道：menuIds/orgIds/dataScope 一律 400 拒收；
 * PUT /{id}/orgs 停用（400），不再写旧表 sys_role_org。
 * 完整环境里的那一层另见 {@code SysRoleControllerFullEnvIT}。
 */
class SysRoleControllerShapeTest {

    private static final String COLLECTION = "/api/system/roles";
    private static final String NAME_REQUIRED = "角色名称不能为空";
    private static final String CODE_REQUIRED = "角色编码不能为空";

    private final SysRoleService roleService = mock(SysRoleService.class);
    private final MockMvc mockMvc =
            ControllerHttpSupport.mockMvc(SysRoleController.class, Map.of(SysRoleService.class, roleService));

    @Test
    void list_isSentExactlyAsTheServiceGivesIt() {
        List<SysRole> roles = List.of(SampleValues.fill(SysRole.class), SampleValues.fill(SysRole.class));
        when(roleService.list()).thenReturn(roles);

        ControllerJsonPins.assertDataIs(roles, mockMvc, get(COLLECTION), "列表应是服务给的那两个对象");
    }

    @Test
    void list_nothing_staysAsTheServiceGaveIt() {
        when(roleService.list()).thenReturn(List.of());
        ControllerJsonPins.assertDataIs(List.of(), mockMvc, get(COLLECTION), "服务给空列表时应原样发空列表");

        when(roleService.list()).thenReturn(null);
        ControllerJsonPins.assertDataIs(null, mockMvc, get(COLLECTION), "服务给 null 时应原样发 null");
    }

    @Test
    void getById_isSentExactlyAsTheServiceGivesIt() {
        SysRole role = SampleValues.fill(SysRole.class);
        when(roleService.getById(7L)).thenReturn(role);

        ControllerJsonPins.assertDataIs(role, mockMvc, get(COLLECTION + "/7"), "详情应是服务给的那个对象");

        when(roleService.getById(7L)).thenReturn(null);
        ControllerJsonPins.assertDataIs(null, mockMvc, get(COLLECTION + "/7"), "服务找不到时应原样发 null");
    }

    @Test
    void getOrgs_sendsTheOrgIdsOfTheRoleTheServiceGives() {
        SysRole role = SampleValues.fill(SysRole.class);
        role.setOrgIds(List.of(3L, 5L));
        when(roleService.getById(7L)).thenReturn(role);

        ControllerJsonPins.assertDataIs(List.of(3L, 5L), mockMvc, get(COLLECTION + "/7/orgs"), "组织的编号列表应是角色上的那一组");
    }

    @Test
    void getOrgs_whenTheRoleIsMissing_isRejected() {
        when(roleService.getById(7L)).thenReturn(null);
        when(roleService.getById(9L)).thenThrow(new BusinessException("别处来的异常"));

        MvcResult result = ControllerHttpSupport.perform(mockMvc, get(COLLECTION + "/7/orgs"));
        ControllerJsonPins.assertRejected(result, "角色不存在");

        // 服务自己抛的异常原样变成响应，不被「角色不存在」盖掉
        ControllerJsonPins.assertRejected(ControllerHttpSupport.perform(mockMvc, get(COLLECTION + "/9/orgs")), "别处来的异常");
    }

    @Test
    void updateOrgs_legacyWriteEndpoint_isDisabled() {
        // 【2026-12-29 D2】旧组织集合写入口停用：不再写死表 sys_role_org，统一走权限中心
        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(COLLECTION + "/7/orgs"), "[3,5]");

        ControllerJsonPins.assertRejected(result, SysRoleFacade.LEGACY_ORG_WRITE_DISABLED);
        verifyNoInteractions(roleService);
    }

    @Test
    void updateOrgs_withAnEmptyList_isAlsoDisabled() {
        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(COLLECTION + "/7/orgs"), "[]");

        ControllerJsonPins.assertRejected(result, SysRoleFacade.LEGACY_ORG_WRITE_DISABLED);
        verifyNoInteractions(roleService);
    }

    @Test
    void create_handsTheServiceTheBodyReadStraightIntoTheEntity() {
        String body = editableBody();

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(COLLECTION), body);

        ControllerJsonPins.assertEmptySuccess(result, "新建成功、不带数据");
        SysRole sent = ControllerJsonPins.received(SysRole.class, captor -> verify(roleService).create(captor.capture()));
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, SysRole.class), sent,
                "服务应该收到和「把这段请求体直接读成实体」一模一样的对象");
    }

    @Test
    void create_bodyWithAnUnknownField_isIgnored() {
        String body = editableBody().replaceFirst("\\{", "{\"nope\":1,");

        ControllerJsonPins.sendJson(mockMvc, post(COLLECTION), body);

        SysRole sent = ControllerJsonPins.received(SysRole.class, captor -> verify(roleService).create(captor.capture()));
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, SysRole.class), sent, "请求体里多出来的字段应被忽略，其余照旧");
    }

    @Test
    void create_withLegacyPermissionFields_isRejectedBeforeReachingTheService() {
        // 【2026-12-29 D2】menuIds / orgIds / dataScope 不再经角色 CRUD 写入：一律 400 指向权限中心
        for (String legacy : List.of("\"menuIds\":[1,2]", "\"orgIds\":[3]", "\"dataScope\":\"all\"")) {
            String body = "{\"roleName\":\"甲\",\"roleCode\":\"r1\"," + legacy + "}";
            MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(COLLECTION), body);
            ControllerJsonPins.assertRejected(result, SysRoleFacade.LEGACY_PERM_FIELDS_DISABLED);
        }
        verifyNoInteractions(roleService);
    }

    @Test
    void create_withTheNameBlank_isRejectedBeforeReachingTheService() {
        for (String body : List.of("{\"roleCode\":\"r1\",\"roleName\":\"  \"}", "{\"roleCode\":\"r1\"}")) {
            ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, post(COLLECTION), body), NAME_REQUIRED);
        }
        verifyNoInteractions(roleService);
    }

    @Test
    void create_withTheCodeBlank_isRejectedBeforeReachingTheService() {
        for (String body : List.of("{\"roleName\":\"甲\",\"roleCode\":\" \"}", "{\"roleName\":\"甲\"}")) {
            ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, post(COLLECTION), body), CODE_REQUIRED);
        }
        verifyNoInteractions(roleService);
    }

    @Test
    void create_noBody_isRejectedBeforeReachingTheService() {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, post(COLLECTION));

        assertEquals(400, result.getResponse().getStatus());
        verifyNoInteractions(roleService);
    }

    @Test
    void update_takesTheIdFromThePath_andEverythingElseFromTheBody() {
        String body = editableBody();
        SysRole expected = ControllerJsonPins.read(body, SysRole.class);
        expected.setId(42L);

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(COLLECTION + "/42"), body);

        ControllerJsonPins.assertEmptySuccess(result, "编辑成功、不带数据");
        SysRole sent = ControllerJsonPins.received(SysRole.class, captor -> verify(roleService).update(captor.capture()));
        ControllerJsonPins.assertSameJson(expected, sent, "编号取路径上的，其余取请求体的");
    }

    @Test
    void update_withLegacyPermissionFields_isRejectedBeforeReachingTheService() {
        // 【2026-12-29 D2】编辑也不得再改 menuIds/orgIds/dataScope
        for (String legacy : List.of("\"menuIds\":[1,2]", "\"orgIds\":[3]", "\"dataScope\":\"all\"")) {
            String body = "{\"roleName\":\"甲\"," + legacy + "}";
            MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(COLLECTION + "/42"), body);
            ControllerJsonPins.assertRejected(result, SysRoleFacade.LEGACY_PERM_FIELDS_DISABLED);
        }
        verifyNoInteractions(roleService);
    }

    @Test
    void update_doesNotValidateHere_aBlankNameGoesToTheService() {
        // 既有行为：只有新增校验名称和编码，编辑不校验，原样交给服务
        String body = "{\"roleCode\":\"r1\",\"roleName\":\" \"}";

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, put(COLLECTION + "/42"), body);

        assertEquals(200, result.getResponse().getStatus());
        SysRole sent = ControllerJsonPins.received(SysRole.class, captor -> verify(roleService).update(captor.capture()));
        assertEquals(" ", sent.getRoleName());
        assertEquals(Long.valueOf(42L), sent.getId());
    }

    @Test
    void delete_passesTheIdThrough_andRepliesWithAnEmptySuccess() {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, delete(COLLECTION + "/42"));

        ControllerJsonPins.assertEmptySuccess(result, "删除成功、不带数据");
        verify(roleService).delete(42L);
    }

    /** 【2026-12-29 D2】角色 CRUD 可写字段夹具（不含已封禁的 menuIds/orgIds/dataScope） */
    private static String editableBody() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("roleName", "角色甲");
        body.put("roleCode", "role_a");
        body.put("description", "说明");
        body.put("orgId", 3L);
        body.put("groupId", 1L);
        body.put("sortOrder", 7);
        body.put("status", 1);
        return AppJson.text(body);
    }
}
