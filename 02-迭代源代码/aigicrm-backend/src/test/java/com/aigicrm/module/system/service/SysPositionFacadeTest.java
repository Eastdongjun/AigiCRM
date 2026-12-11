package com.aigicrm.module.system.service;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.DtoShapeChecks;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.common.BusinessException;
import com.aigicrm.module.system.dto.SysPermissionRuleResponse;
import com.aigicrm.module.system.dto.SysPositionRequest;
import com.aigicrm.module.system.dto.SysPositionResponse;
import com.aigicrm.module.system.entity.SysPermissionRule;
import com.aigicrm.module.system.entity.SysPosition;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 岗位门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。接口级的钉比的是发出去的 JSON 和服务收到的实体，
 * 这里补上 JSON 看不出来的那一条：发出去的都是转过的，不是「类型强转一下、里面还是实体」；
 * 「指派带规则的岗位要 system:user:assign」那条校验搬过来之后还在。
 */
class SysPositionFacadeTest {

    private static final String ASSIGN = "system:user:assign";

    private final SysPositionService positionService = mock(SysPositionService.class);
    private final SysPositionFacade facade = new SysPositionFacade(positionService);

    // 指派的校验看登录身份：前后都清一遍，不带别的测试类留下的身份进来、也不往外带
    @BeforeEach
    @AfterEach
    void clearLogin() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void list_convertsEveryItem_nothingOfTheEntityIsLeft() {
        List<SysPosition> positions = List.of(SampleValues.fill(SysPosition.class));
        when(positionService.list()).thenReturn(positions);

        List<SysPositionResponse> converted = facade.list();

        assertNotSame(positions, converted);
        assertEquals(AppJson.tree(positions), AppJson.tree(converted));
        DtoShapeChecks.assertNoEntityInside(converted, SysPosition.class);
    }

    @Test
    void getUserPositions_convertsEveryItem_aMissingListStaysNull() {
        List<SysPosition> positions = List.of(SampleValues.fill(SysPosition.class));
        when(positionService.getUserPositions(9L)).thenReturn(positions);
        when(positionService.getUserPositions(8L)).thenReturn(null);

        List<SysPositionResponse> converted = facade.getUserPositions(9L);

        assertNotSame(positions, converted);
        assertEquals(AppJson.tree(positions), AppJson.tree(converted));
        DtoShapeChecks.assertNoEntityInside(converted, SysPosition.class);
        assertNull(facade.getUserPositions(8L));
    }

    @Test
    void getRules_convertsEveryRule_nothingOfTheRuleEntityIsLeft() {
        List<SysPermissionRule> rules = List.of(SampleValues.fill(SysPermissionRule.class));
        when(positionService.getRules(7L)).thenReturn(rules);

        List<SysPermissionRuleResponse> converted = facade.getRules(7L);

        assertNotSame(rules, converted);
        assertEquals(AppJson.tree(rules), AppJson.tree(converted));
        DtoShapeChecks.assertNoEntityInside(converted, SysPermissionRule.class);
    }

    @Test
    void create_handsTheServiceTheRequestTurnedIntoTheEntity() {
        SysPositionRequest request = filledRequest();

        facade.create(request);

        assertEquals(AppJson.tree(asEntity(request)), AppJson.tree(receivedByCreate()), "服务应该收到和「把这段请求体直接读成实体」一模一样的对象");
    }

    @Test
    void create_withTheNameOrTheCodeBlank_isRefusedBeforeReachingTheService() {
        SysPositionRequest noName = filledRequest();
        noName.setName("  ");
        BusinessException refusedName = assertThrows(BusinessException.class, () -> facade.create(noName));
        assertEquals("岗位名称不能为空", refusedName.getMessage());

        SysPositionRequest noCode = filledRequest();
        noCode.setCode(null);
        BusinessException refusedCode = assertThrows(BusinessException.class, () -> facade.create(noCode));
        assertEquals("岗位编码不能为空", refusedCode.getMessage());

        verifyNoInteractions(positionService);
    }

    @Test
    void update_convertsFirst_thenOverridesTheIdWithTheOneFromThePath() {
        SysPositionRequest request = filledRequest();
        request.setId(1L);

        facade.update(42L, request);

        ArgumentCaptor<SysPosition> captor = ArgumentCaptor.forClass(SysPosition.class);
        verify(positionService).update(captor.capture());
        assertEquals(42L, captor.getValue().getId(), "编号取路径上的");
        SysPosition expected = asEntity(request);
        expected.setId(42L);
        assertEquals(AppJson.tree(expected), AppJson.tree(captor.getValue()),
                "除了编号，其余和请求体一模一样（带了 ruleIds 就照原样交给服务重建绑定）");
    }

    @Test
    void delete_passesTheIdThrough() {
        facade.delete(42L);

        verify(positionService).delete(42L);
    }

    @Test
    void saveRules_passesTheIdsThrough_missingOnesBecomeNull() {
        facade.saveRules(7L, List.of(1L, 2L));
        facade.saveRules(8L, null);

        verify(positionService).saveRules(7L, List.of(1L, 2L));
        verify(positionService).saveRules(8L, null);
    }

    @Test
    void assignUserPositions_withoutTheAssignCode_aRuleCarryingPositionIsRefused() {
        when(positionService.getRules(3L)).thenReturn(List.of());
        when(positionService.getRules(5L)).thenReturn(List.of(new SysPermissionRule()));

        BusinessException refused = assertThrows(BusinessException.class,
                () -> facade.assignUserPositions(9L, List.of(3L, 5L)));

        assertEquals(403, refused.getCode());
        assertEquals("无权指派携带权限规则的岗位", refused.getMessage());
        verify(positionService, never()).assignUserPositions(org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyList());
    }

    @Test
    void assignUserPositions_withTheAssignCode_aRuleCarryingPositionGoesThrough() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("门面用例的调用人", "n/a",
                List.of(new SimpleGrantedAuthority(ASSIGN))));
        when(positionService.getRules(5L)).thenReturn(List.of(new SysPermissionRule()));

        facade.assignUserPositions(9L, List.of(5L));

        verify(positionService).assignUserPositions(9L, List.of(5L));
    }

    private SysPosition receivedByCreate() {
        ArgumentCaptor<SysPosition> captor = ArgumentCaptor.forClass(SysPosition.class);
        verify(positionService).create(captor.capture());
        return captor.getValue();
    }

    private static SysPositionRequest filledRequest() {
        SysPositionRequest request = AppJson.mapper()
                .readValue(AppJson.text(SampleValues.fill(SysPosition.class)), SysPositionRequest.class);
        request.setRuleIds(List.of(3L, 5L));
        return request;
    }

    /** 「把这段请求体直接读成实体」得到的那一个 */
    private static SysPosition asEntity(SysPositionRequest request) {
        return AppJson.mapper().readValue(AppJson.text(request), SysPosition.class);
    }
}
