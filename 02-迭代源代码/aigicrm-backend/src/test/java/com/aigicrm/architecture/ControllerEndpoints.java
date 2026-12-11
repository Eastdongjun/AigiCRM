package com.aigicrm.architecture;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * 控制器接口的静态清单（测试用，不起应用）：哪些类是业务控制器、哪个方法是 HTTP 接口、哪个是写接口。
 * 权限矩阵（{@code PermissionMatrixTest}）和动作守卫的覆盖钉（{@code ActionGuardCoverageTest}）共用——扫描只写这一处。
 */
final class ControllerEndpoints {

    private ControllerEndpoints() {
    }

    /** 全部业务控制器：标了 @RestController、包名里带 controller 的类 */
    static List<Class<?>> controllerClasses() {
        JavaClasses classes = new ClassFileImporter().importPackages("com.aigicrm");
        return classes.stream()
                .filter(jc -> jc.isAnnotatedWith(RestController.class))
                .filter(jc -> jc.getPackageName().contains("controller"))
                .map(JavaClass::reflect)
                .toList();
    }

    /** 全部控制器的接口方法：带任意一个映射注解的声明方法（不含桥接方法和合成方法） */
    static List<Method> endpoints() {
        List<Method> result = new ArrayList<>();
        for (Class<?> controller : controllerClasses()) {
            for (Method method : controller.getDeclaredMethods()) {
                if (!method.isBridge() && !method.isSynthetic() && isEndpoint(method)) {
                    result.add(method);
                }
            }
        }
        return result;
    }

    /** 全部控制器的写接口方法（POST / PUT / DELETE / PATCH） */
    static List<Method> writeMethods() {
        return endpoints().stream().filter(method -> writeMappingName(method) != null).toList();
    }

    /** 这个方法带任意一个映射注解（是一个 HTTP 接口） */
    static boolean isEndpoint(Method m) {
        return m.isAnnotationPresent(GetMapping.class) || writeMappingName(m) != null || m.isAnnotationPresent(RequestMapping.class);
    }

    /** 判断方法是否为 HTTP 写方法，返回注解名；非写方法返回 null（含 @RequestMapping(method=...) 组合形态） */
    static String writeMappingName(Method m) {
        if (m.isAnnotationPresent(PostMapping.class)) return "@PostMapping";
        if (m.isAnnotationPresent(PutMapping.class)) return "@PutMapping";
        if (m.isAnnotationPresent(DeleteMapping.class)) return "@DeleteMapping";
        if (m.isAnnotationPresent(PatchMapping.class)) return "@PatchMapping";
        RequestMapping rm = m.getAnnotation(RequestMapping.class);
        if (rm != null) {
            for (RequestMethod httpMethod : rm.method()) {
                if (httpMethod == RequestMethod.POST || httpMethod == RequestMethod.PUT
                        || httpMethod == RequestMethod.DELETE || httpMethod == RequestMethod.PATCH) {
                    return "@RequestMapping(method=" + httpMethod + ")";
                }
            }
        }
        return null;
    }
}
