package com.aigicrm.common.engine;

import com.aigicrm.common.BusinessException;
import com.aigicrm.common.annotation.ActionGuard;
import com.aigicrm.common.engine.PermissionRuleEngine.RuleResult;
import com.aigicrm.security.SecurityUtils;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.*;

/**
 * 操作控制切面
 *
 * 根据规则引擎按 target_entity 分组的 actions（如 {"create":false,"delete":false}），
 * 拦截对应实体 Controller 的方法，拒绝无权限的操作。未配置守卫规则的实体不受影响。
 *
 * 用法：Controller 类名推断实体（CustomerController → customer），方法算哪个动作见 {@link #resolveAction}：
 *   方法上标了 {@link ActionGuard} 的以注解为准；没标的按方法名前缀推
 *   createXxx / addXxx / saveXxx / insertXxx → 需要 actions.create = true
 *   deleteXxx  → 需要 actions.delete = true
 *   exportXxx / downloadXxx → 需要 actions.export = true
 *
 * 【ACTION-GUARD-403-FIX-DELTA-20261212】拒绝时抛业务异常（403），由 GlobalExceptionHandler 统一生成响应——
 * 控制器方法声明的返回类型是 Result、void 还是 ResponseEntity，回给调用方的都是同一个 403。
 * 此前是直接 return 一个 ResponseEntity：声明类型不是它的接口接不住，Result 的回 500「系统异常」、void 的回空的 200。
 *
 * 【ACTION-GUARD-COVERAGE-DELTA-20261212】名字不在那些前缀里的写接口（改名、替换、指派、处理这类）在方法上标
 * {@link ActionGuard}；不标就守卫管不着——哪些接口还没标，由覆盖钉 ActionGuardCoverageTest 登记着。
 */
@Aspect
@Component
public class ActionGuardAspect {

    /** 拦截所有 controller 包下的方法 */
    @Around("execution(* com.aigicrm.module..controller.*.*(..))")
    public Object guard(ProceedingJoinPoint joinPoint) throws Throwable {
        RuleResult ruleResult = SecurityUtils.getCurrentRuleResult();
        if (ruleResult == null || ruleResult.getActionsByEntity().isEmpty()) {
            return joinPoint.proceed();
        }

        // 按当前 Controller 推断 target_entity，未配置该实体的守卫规则则放行
        String entity = resolveEntity(joinPoint.getSignature().getDeclaringType().getSimpleName());
        if (entity.isEmpty()) {
            return joinPoint.proceed();
        }
        Map<String, Boolean> actions = ruleResult.getActionsByEntity().get(entity);
        if (actions == null || actions.isEmpty()) {
            return joinPoint.proceed();
        }

        // 检查是否需要拦截（合并嵌套 if，SonarLint S1066：动作存在且显式禁止时拒绝）
        String action = resolveAction(((MethodSignature) joinPoint.getSignature()).getMethod());
        if (action != null && actions.containsKey(action) && Boolean.FALSE.equals(actions.get(action))) {
            throw new BusinessException(403, "操作被禁止: " + action + " 权限不足");
        }

        return joinPoint.proceed();
    }

    /**
     * 这个接口算哪个动作：方法上标了 {@link ActionGuard} 以它为准，没标按方法名前缀推；推不出返回 null。
     * 公开是给覆盖钉（ActionGuardCoverageTest）用的——「算哪个动作」只在这一处判定，守卫和钉不会各说各的。
     */
    public static String resolveAction(Method method) {
        ActionGuard declared = method.getAnnotation(ActionGuard.class);
        return declared != null ? declared.value() : actionOfMethodName(method.getName());
    }

    /** 从 Controller 类名推断 target_entity：CustomerController → customer */
    private String resolveEntity(String className) {
        if (className == null || className.isBlank()) return "";
        String name = className.endsWith("Controller")
                ? className.substring(0, className.length() - "Controller".length())
                : className;
        if (name.isEmpty()) return "";
        return Character.toLowerCase(name.charAt(0)) + name.substring(1);
    }

    /** 从方法名提取操作类型 */
    private static String actionOfMethodName(String methodName) {
        String lower = methodName.toLowerCase();
        if (lower.startsWith("create") || lower.startsWith("add") || lower.startsWith("save") || lower.startsWith("insert"))
            return "create";
        if (lower.startsWith("update") || lower.startsWith("edit") || lower.startsWith("modify"))
            return "edit";
        if (lower.startsWith("delete") || lower.startsWith("remove"))
            return "delete";
        if (lower.startsWith("export") || lower.startsWith("download"))
            return "export";
        if (lower.startsWith("import"))
            return "import";
        if (lower.startsWith("upload"))
            return "upload";
        return null;
    }
}
