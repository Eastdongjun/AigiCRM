package com.aigicrm.config;

import com.aigicrm.module.system.service.SysLogService;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * LogAspect 单元测试（纯 mock，无 Spring 上下文）：
 * - 失败操作(写方法抛异常)也必须写 sys_log——安全审计闭环；
 * - @AigicrmLog 注解值覆盖 URL 推断的 module/action。
 */
class LogAspectTest {

    private SysLogService logService;
    private LogAspect aspect;
    private HttpServletRequest request;

    @BeforeEach
    void setUp() {
        logService = mock(SysLogService.class);
        aspect = new LogAspect(logService);
        request = mock(HttpServletRequest.class);
        when(request.getRequestURI()).thenReturn("/api/system/users/5/reset-password");
        when(request.getMethod()).thenReturn("POST");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    private JoinPoint joinPoint(Object... args) {
        JoinPoint jp = mock(JoinPoint.class);
        when(jp.getArgs()).thenReturn(args);
        return jp;
    }

    @Test
    void writeFailure_stillLogged() {
        JoinPoint jp = joinPoint();

        aspect.logWriteFailure(jp, new RuntimeException("审批已结束，无法操作"));

        ArgumentCaptor<String> module = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> action = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> detail = ArgumentCaptor.forClass(String.class);
        verify(logService).log(module.capture(), action.capture(), isNull(), isNull(),
                detail.capture(), any());
        assertEquals("人员", module.getValue());
        assertEquals("重置密码", action.getValue());
        assertTrue(detail.getValue().contains("审批已结束"),
                "失败日志应含异常消息: " + detail.getValue());
    }

    @Test
    void writeSuccess_isLogged() {
        aspect.logWriteOperation(joinPoint());

        verify(logService).log(eq("人员"), eq("重置密码"), isNull(), isNull(), any(), any());
    }

    /**
     * 【PERSON-PICKER-DELTA-20261208】选人「最近」是偏好记录、不是业务操作：谁每次在弹窗里选人都会调，
     * 记进去只会在操作日志里堆「系统 / 创建 / 空详情」，把真正的操作挤出去。成功、失败两条路都不记。
     */
    @Test
    void recentPicksAreNotLoggedOnSuccessOrFailure() {
        when(request.getRequestURI()).thenReturn("/api/common/picker/recent");

        aspect.logWriteOperation(joinPoint());
        aspect.logWriteFailure(joinPoint(), new RuntimeException("x"));

        verify(logService, never()).log(any(), any(), any(), any(), any(), any());
    }

    @Test
    void writeFailure_withoutRequest_noLogNoException() {
        RequestContextHolder.resetRequestAttributes();
        JoinPoint jp = joinPoint();

        aspect.logWriteFailure(jp, new RuntimeException("x"));

        verify(logService, never()).log(any(), any(), any(), any(), any(), any());
    }

    @Test
    // getMethod 按名反射会抛 NoSuchMethodException（受检异常），必须声明；其余测试方法已按语言服务提示移除多余 throws
    void aigicrmLogAnnotation_overridesUrlInference() throws Exception {
        java.lang.reflect.Method m = com.aigicrm.module.system.controller.SysUserController.class
                .getMethod("resetPassword", Long.class);
        MethodSignature sig = mock(MethodSignature.class);
        when(sig.getMethod()).thenReturn(m);
        JoinPoint jp = joinPoint();
        when(jp.getSignature()).thenReturn(sig);

        com.aigicrm.common.annotation.AigicrmLog ann = aspect.findAigicrmLog(jp);
        assertNotNull(ann, "resetPassword 应带 @AigicrmLog 注解");
        assertEquals("人员", ann.module());
        assertEquals("重置密码", ann.action());
    }
}
