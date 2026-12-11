package com.aigicrm.common.engine;

import com.aigicrm.common.BusinessException;
import com.aigicrm.common.engine.PermissionRuleEngine.RuleResult;
import com.aigicrm.security.SecurityUser;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 【ACTION-GUARD-403-FIX-DELTA-20261212】动作守卫的单元用例：被规则禁了的动作 → 抛业务异常（403），控制器的方法根本不被调用；
 * 不该拦的几种情况 → 原样放行、控制器方法自己的返回原样交回。
 *
 * <p>只测切面这一个类（连接点是替身）。「抛出去之后变成什么样的响应」「三种返回类型的接口在真实链路上都是 403」
 * 由完整环境的钉盖着（{@code AbstractControllerFullEnvIT.assertDeniedByGuard}）。</p>
 *
 * <p>实体名是按控制器类名推的：去掉 Controller、首字母小写。这里的两个替身控制器就为了把这条规则也测到。</p>
 */
class ActionGuardAspectTest {

    private static final String DENIED = "操作被禁止: ";
    private static final String THROUGH = "控制器方法自己的返回";
    private static final Map<String, Boolean> EVERYTHING_DENIED =
            Map.of("create", false, "edit", false, "delete", false, "export", false, "import", false, "upload", false);

    private final ActionGuardAspect aspect = new ActionGuardAspect();
    private ProceedingJoinPoint joinPoint;
    private Signature signature;

    @BeforeEach
    void aCallToAnOrderController() throws Throwable {
        joinPoint = mock(ProceedingJoinPoint.class);
        signature = mock(Signature.class);
        when(joinPoint.getSignature()).thenReturn(signature);
        doReturn(OrderController.class).when(signature).getDeclaringType();
        when(joinPoint.proceed()).thenReturn(THROUGH);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    // ==================== 拦 ====================

    @Test
    void aDeniedAction_isRefusedWith403_andTheControllerMethodIsNeverCalled() throws Throwable {
        login(Map.of("order", Map.of("create", false)));
        calling("createOrder");

        BusinessException refused = assertThrows(BusinessException.class, () -> aspect.guard(joinPoint));

        assertEquals(403, refused.getCode(), "业务码");
        assertEquals(DENIED + "create 权限不足", refused.getMessage(), "文案");
        verify(joinPoint, never()).proceed();
    }

    @ParameterizedTest(name = "{0} 算「{1}」")
    @CsvSource({
            "addOrder, create", "saveOrder, create", "insertOrder, create",
            "updateOrder, edit", "editOrder, edit", "modifyOrder, edit",
            "deleteOrder, delete", "removeOrder, delete",
            "exportOrders, export", "downloadOrder, export",
            "importOrders, import", "uploadOrder, upload"
    })
    void theActionIsReadFromTheMethodNamePrefix(String methodName, String action) throws Throwable {
        login(Map.of("order", EVERYTHING_DENIED));
        calling(methodName);

        BusinessException refused = assertThrows(BusinessException.class, () -> aspect.guard(joinPoint));

        assertEquals(DENIED + action + " 权限不足", refused.getMessage(), "文案里应是这个方法名对应的动作");
        verify(joinPoint, never()).proceed();
    }

    @Test
    void theEntityIsReadFromTheControllerName_firstLetterLowercased() throws Throwable {
        doReturn(SysUserController.class).when(signature).getDeclaringType();
        calling("deleteUser");

        login(Map.of("sysUser", Map.of("delete", false)));
        assertThrows(BusinessException.class, () -> aspect.guard(joinPoint), "规则配在 sysUser 上：拦");

        login(Map.of("sysuser", Map.of("delete", false)));
        assertEquals(THROUGH, aspect.guard(joinPoint), "规则配在 sysuser（全小写）上：不是这个控制器，放行");
    }

    // ==================== 放行 ====================

    @Test
    void anExplicitlyAllowedAction_goesThrough() throws Throwable {
        login(Map.of("order", Map.of("create", true)));
        calling("createOrder");

        assertEquals(THROUGH, aspect.guard(joinPoint));
        verify(joinPoint).proceed();
    }

    @Test
    void anActionTheRuleSaysNothingAbout_goesThrough() throws Throwable {
        login(Map.of("order", Map.of("delete", false)));
        calling("createOrder");

        assertEquals(THROUGH, aspect.guard(joinPoint));
        verify(joinPoint).proceed();
    }

    @Test
    void aMethodTheGuardDoesNotRecognise_goesThrough() throws Throwable {
        login(Map.of("order", EVERYTHING_DENIED));
        calling("renameOrder");

        assertEquals(THROUGH, aspect.guard(joinPoint));
        verify(joinPoint).proceed();
    }

    @Test
    void anEntityWithoutRules_goesThrough() throws Throwable {
        login(Map.of("customer", Map.of("create", false)));
        calling("createOrder");

        assertEquals(THROUGH, aspect.guard(joinPoint));
        verify(joinPoint).proceed();
    }

    @Test
    void aLoginWithoutRules_goesThrough() throws Throwable {
        login(RuleResult.builder().build());
        calling("createOrder");

        assertEquals(THROUGH, aspect.guard(joinPoint));
        verify(joinPoint).proceed();
    }

    @Test
    void withoutALogin_goesThrough() throws Throwable {
        calling("createOrder");

        assertEquals(THROUGH, aspect.guard(joinPoint));
        verify(joinPoint).proceed();
    }

    // ==================== 夹具 ====================

    private static void login(RuleResult ruleResult) {
        SecurityUser user = new SecurityUser();
        user.setRuleResult(ruleResult);
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    private static void login(Map<String, Map<String, Boolean>> actionsByEntity) {
        login(RuleResult.builder().actionsByEntity(actionsByEntity).build());
    }

    private void calling(String methodName) {
        doReturn(methodName).when(signature).getName();
    }

    /** 替身控制器：只为类名（守卫从类名推实体名 order）；方法是给「声明类型」看的，不会被真的调用 */
    private static final class OrderController {
        Object createOrder() {
            return null;
        }
    }

    /** 替身控制器：只为类名（→ sysUser，首字母小写、其余不动） */
    private static final class SysUserController {
        Object deleteUser() {
            return null;
        }
    }
}
