package com.aigicrm.common.engine;

import com.aigicrm.common.BusinessException;
import com.aigicrm.common.annotation.ActionGuard;
import com.aigicrm.common.engine.PermissionRuleEngine.RuleResult;
import com.aigicrm.security.SecurityUser;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 【ACTION-GUARD-403-FIX-DELTA-20261212】动作守卫的单元用例：被规则禁了的动作 → 抛业务异常（403），控制器的方法根本不被调用；
 * 不该拦的几种情况 → 原样放行、控制器方法自己的返回原样交回。
 *
 * <p>【ACTION-GUARD-COVERAGE-DELTA-20261212】算哪个动作：方法上标了 {@link ActionGuard} 以它为准（哪怕和方法名前缀说的不一样），
 * 没标的按前缀推；前缀里没有、又没标的，守卫管不着。哪个接口算什么只看 {@link ActionGuardAspect#resolveAction}。</p>
 *
 * <p>只测切面这一个类（连接点是替身）。「抛出去之后变成什么样的响应」「三种返回类型的接口在真实链路上都是 403」
 * 由完整环境的钉盖着（{@code AbstractControllerFullEnvIT.assertDeniedByGuard}）；「哪些接口还没被守卫认得」
 * 由覆盖钉盖着（{@code ActionGuardCoverageTest}）。</p>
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
    private MethodSignature signature;

    @BeforeEach
    void aCallToAController() throws Throwable {
        joinPoint = mock(ProceedingJoinPoint.class);
        signature = mock(MethodSignature.class);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(joinPoint.proceed()).thenReturn(THROUGH);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    // ==================== 拦：按方法名前缀 ====================

    @Test
    void aDeniedAction_isRefusedWith403_andTheControllerMethodIsNeverCalled() throws Throwable {
        login(Map.of("order", Map.of("create", false)));
        calling(OrderController.class, "createOrder");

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
        calling(OrderController.class, methodName);

        BusinessException refused = assertThrows(BusinessException.class, () -> aspect.guard(joinPoint));

        assertEquals(DENIED + action + " 权限不足", refused.getMessage(), "文案里应是这个方法名对应的动作");
        verify(joinPoint, never()).proceed();
    }

    @Test
    void theEntityIsReadFromTheControllerName_firstLetterLowercased() throws Throwable {
        calling(SysUserController.class, "deleteUser");

        login(Map.of("sysUser", Map.of("delete", false)));
        assertThrows(BusinessException.class, () -> aspect.guard(joinPoint), "规则配在 sysUser 上：拦");

        login(Map.of("sysuser", Map.of("delete", false)));
        assertEquals(THROUGH, aspect.guard(joinPoint), "规则配在 sysuser（全小写）上：不是这个控制器，放行");
    }

    // ==================== 拦：按方法上的注解 ====================

    @Test
    void aMethodThePrefixDoesNotKnow_isGuardedUnderItsDeclaredAction() throws Throwable {
        login(Map.of("order", Map.of("edit", false)));
        calling(OrderController.class, "archiveOrder");

        BusinessException refused = assertThrows(BusinessException.class, () -> aspect.guard(joinPoint));

        assertEquals(403, refused.getCode(), "业务码");
        assertEquals(DENIED + "edit 权限不足", refused.getMessage(), "文案里是注解标的那个动作");
        verify(joinPoint, never()).proceed();
    }

    @Test
    void theDeclaredActionWinsOverTheMethodNamePrefix() throws Throwable {
        calling(OrderController.class, "exportAuditTrail");

        login(Map.of("order", Map.of("export", false)));
        assertEquals(THROUGH, aspect.guard(joinPoint), "按方法名前缀算是导出，但注解说这是删除：禁了导出不拦它");

        login(Map.of("order", Map.of("delete", false)));
        BusinessException refused = assertThrows(BusinessException.class, () -> aspect.guard(joinPoint));
        assertEquals(DENIED + "delete 权限不足", refused.getMessage(), "按注解算删除：禁了删除就拦");
        verify(joinPoint, times(1)).proceed();   // 只有放行的那一次进了控制器方法，被拦的那次没有
    }

    @Test
    void resolveAction_readsTheAnnotationFirst_andThePrefixOtherwise() {
        assertEquals("edit", ActionGuardAspect.resolveAction(method("archiveOrder")), "标了的：以注解为准");
        assertEquals("delete", ActionGuardAspect.resolveAction(method("exportAuditTrail")), "注解和前缀不一致：听注解");
        assertEquals("export", ActionGuardAspect.resolveAction(method("downloadOrder")), "没标的：按前缀");
        assertEquals("create", ActionGuardAspect.resolveAction(method("saveOrder")), "没标的：按前缀");
        assertNull(ActionGuardAspect.resolveAction(method("renameOrder")), "前缀里没有、又没标：不算任何动作");
    }

    // ==================== 放行 ====================

    @Test
    void anExplicitlyAllowedAction_goesThrough() throws Throwable {
        login(Map.of("order", Map.of("create", true)));
        calling(OrderController.class, "createOrder");

        assertEquals(THROUGH, aspect.guard(joinPoint));
        verify(joinPoint).proceed();
    }

    @Test
    void anActionTheRuleSaysNothingAbout_goesThrough() throws Throwable {
        login(Map.of("order", Map.of("delete", false)));
        calling(OrderController.class, "createOrder");

        assertEquals(THROUGH, aspect.guard(joinPoint));
        verify(joinPoint).proceed();
    }

    @Test
    void aMethodTheGuardDoesNotRecognise_goesThrough() throws Throwable {
        login(Map.of("order", EVERYTHING_DENIED));
        calling(OrderController.class, "renameOrder");

        assertEquals(THROUGH, aspect.guard(joinPoint));
        verify(joinPoint).proceed();
    }

    @Test
    void anEntityWithoutRules_goesThrough() throws Throwable {
        login(Map.of("customer", Map.of("create", false)));
        calling(OrderController.class, "createOrder");

        assertEquals(THROUGH, aspect.guard(joinPoint));
        verify(joinPoint).proceed();
    }

    @Test
    void aLoginWithoutRules_goesThrough() throws Throwable {
        login(RuleResult.builder().build());
        calling(OrderController.class, "createOrder");

        assertEquals(THROUGH, aspect.guard(joinPoint));
        verify(joinPoint).proceed();
    }

    @Test
    void withoutALogin_goesThrough() throws Throwable {
        calling(OrderController.class, "createOrder");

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

    /** 这次调用打在哪个控制器的哪个方法上：类名和方法都取替身控制器上真的那一个（注解就在它身上） */
    private void calling(Class<?> controller, String methodName) throws NoSuchMethodException {
        doReturn(controller).when(signature).getDeclaringType();
        doReturn(controller.getDeclaredMethod(methodName)).when(signature).getMethod();
    }

    private static java.lang.reflect.Method method(String name) {
        try {
            return OrderController.class.getDeclaredMethod(name);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException("替身控制器上没有这个方法: " + name, e);
        }
    }

    /** 替身控制器：只为类名（守卫从类名推实体名 order）和方法上的注解；方法体不会被真的调用 */
    private static final class OrderController {
        Object createOrder() { return null; }
        Object addOrder() { return null; }
        Object saveOrder() { return null; }
        Object insertOrder() { return null; }
        Object updateOrder() { return null; }
        Object editOrder() { return null; }
        Object modifyOrder() { return null; }
        Object deleteOrder() { return null; }
        Object removeOrder() { return null; }
        Object exportOrders() { return null; }
        Object downloadOrder() { return null; }
        Object importOrders() { return null; }
        Object uploadOrder() { return null; }

        /** 名字不在前缀里、也没标：守卫管不着 */
        Object renameOrder() { return null; }

        /** 名字不在前缀里，标了「编辑」 */
        @ActionGuard(ActionGuard.EDIT)
        Object archiveOrder() { return null; }

        /** 前缀说「导出」，注解说「删除」 */
        @ActionGuard(ActionGuard.DELETE)
        Object exportAuditTrail() { return null; }
    }

    /** 替身控制器：只为类名（→ sysUser，首字母小写、其余不动） */
    private static final class SysUserController {
        Object deleteUser() { return null; }
    }
}
