package com.aigicrm.module.fabushi.controller;

import com.aigicrm.architecture.dto.ControllerHttpSupport;
import com.aigicrm.module.fabushi.service.FabushiCommentService;
import com.aigicrm.module.fabushi.service.FabushiRecitationService;
import com.aigicrm.security.SecurityUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.aigicrm.architecture.dto.ControllerHttpSupport.perform;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;

/**
 * 【FABUSHI-DELTA-20261212 C10 · D3】「删复诵」「删评论」两个接口交给服务的「能不能删别人的」= 系统管理员，或持内容管理权限。
 * 完整环境的用例看不到「系统管理员」这一半：admin 角色在迁移链里就带着全部法布施权限码（含内容管理），
 * 系统管理员只凭权限码也能过。这里把两个判定拆开，各给一种取值。
 * 两个接口都按地址调（不按方法名直接调）：方法名是动作守卫和接口登记认的东西，改坏了要由用例看出来，不能变成编译不过。
 */
class FabushiRemovalDoorTest {

    private static final String MANAGE = "fabushi:content:manage";
    private static final String CREATE = "fabushi:create";
    private static final String RECITATIONS = "/api/fabushi/posts/31/recitations/7";
    private static final String COMMENTS = "/api/fabushi/posts/31/comments/9";

    private final FabushiRecitationService recitationService = mock(FabushiRecitationService.class);
    private final FabushiCommentService commentService = mock(FabushiCommentService.class);
    private final MockMvc recitations = ControllerHttpSupport.mockMvc(new FabushiRecitationController(recitationService));
    private final MockMvc comments =
            ControllerHttpSupport.mockMvc(FabushiPostController.class, Map.of(FabushiCommentService.class, commentService));

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    /** 以一个身份各删一次：带不带系统管理员角色、带哪几个权限码，单独给 */
    private void removeAs(boolean systemAdmin, String... authorities) {
        SecurityUser user = new SecurityUser();
        user.setUserId(77L);
        user.setRoleCodes(systemAdmin ? List.of("admin") : List.of("sales"));
        List<SimpleGrantedAuthority> granted = new ArrayList<>();
        for (String authority : authorities) {
            granted.add(new SimpleGrantedAuthority(authority));
        }
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, granted));
        assertEquals(200, perform(recitations, delete(RECITATIONS)).getResponse().getStatus(), "删复诵：接口走通");
        assertEquals(200, perform(comments, delete(COMMENTS)).getResponse().getStatus(), "删评论：接口走通");
    }

    @Test
    void aSystemAdmin_whoDoesNotHoldTheManageCode_isStillTreatedAsManager() {
        removeAs(true, CREATE);
        assertEquals(true, manageFlagPassedToRecitationService(), "删复诵：系统管理员即使没有内容管理码，也算管理员");
        assertEquals(true, manageFlagPassedToCommentService(), "删评论：系统管理员即使没有内容管理码，也算管理员");
    }

    @Test
    void whoeverHoldsTheManageCode_isTreatedAsManager_whateverTheirRole() {
        removeAs(false, CREATE, MANAGE);
        assertEquals(true, manageFlagPassedToRecitationService(), "删复诵：持内容管理权限的算管理员，不看是不是系统管理员");
        assertEquals(true, manageFlagPassedToCommentService(), "删评论：持内容管理权限的算管理员，不看是不是系统管理员");
    }

    @Test
    void anybodyElse_isNotTreatedAsManager() {
        removeAs(false, CREATE);
        assertEquals(false, manageFlagPassedToRecitationService(), "删复诵：既不是系统管理员、也没有内容管理权限的，不算管理员");
        assertEquals(false, manageFlagPassedToCommentService(), "删评论：既不是系统管理员、也没有内容管理权限的，不算管理员");
    }

    private boolean manageFlagPassedToRecitationService() {
        ArgumentCaptor<Boolean> flag = ArgumentCaptor.forClass(Boolean.class);
        verify(recitationService).removeData(eq(31L), eq(7L), flag.capture());
        return flag.getValue();
    }

    private boolean manageFlagPassedToCommentService() {
        ArgumentCaptor<Boolean> flag = ArgumentCaptor.forClass(Boolean.class);
        verify(commentService).removeData(eq(31L), eq(9L), flag.capture());
        return flag.getValue();
    }
}
