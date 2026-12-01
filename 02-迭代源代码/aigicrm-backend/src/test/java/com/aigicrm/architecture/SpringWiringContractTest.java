package com.aigicrm.architecture;

import com.tngtech.archunit.core.domain.JavaAnnotation;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaConstructor;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Controller;
import org.springframework.stereotype.Repository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 【2026-12-01 事故沉淀】Spring bean 的构造函数装配契约。
 *
 * <p>背景：PermWebSocketHandler 为测试加了第二个包级构造函数而没有在公开构造函数上标 @Autowired，
 * Spring 在多构造函数且无默认构造时拒绝实例化（No default constructor found）——单测里都是直接 new，
 * 全部测试全绿，到测试服部署时后端启动即退出。本仓库没有任何测试真正启动完整 Spring 上下文，
 * 这类装配错误此前只能靠部署发现。</p>
 *
 * <p>规则：带 Spring 构造型注解的类，构造函数多于一个时必须恰好标一个 {@code @Autowired}（或 JSR-330 的
 * {@code @Inject}；Lombok {@code @RequiredArgsConstructor} 生成的构造函数同样计入）。规则被改动时测试变红。</p>
 */
class SpringWiringContractTest {

    private static final Set<String> STEREOTYPES = Set.of(
            Component.class.getName(), Service.class.getName(), Controller.class.getName(),
            Repository.class.getName(), Configuration.class.getName(),
            "org.springframework.web.bind.annotation.RestController");

    private static final Set<String> INJECTION_MARKERS = Set.of(
            Autowired.class.getName(), "jakarta.inject.Inject", "javax.inject.Inject");

    @Test
    void springBeans_withMultipleConstructors_markExactlyOneForInjection() {
        JavaClasses classes = new ClassFileImporter().importPackages("com.aigicrm");
        List<String> violations = new ArrayList<>();
        int beans = 0;
        for (JavaClass clazz : classes) {
            if (clazz.isInterface() || !isSpringBean(clazz)) continue;
            beans++;
            Set<JavaConstructor> ctors = clazz.getConstructors();
            if (ctors.size() <= 1) continue;
            long marked = ctors.stream().filter(SpringWiringContractTest::isMarkedForInjection).count();
            if (marked != 1) {
                violations.add(clazz.getSimpleName() + " 有 " + ctors.size() + " 个构造函数，但只标了 "
                        + marked + " 个 @Autowired/@Inject（Spring 不知道该用哪个）");
            }
        }
        assertTrue(beans > 100, "应扫描到 Spring bean（实际 " + beans + "），否则导入范围出了问题");
        assertTrue(violations.isEmpty(), "Spring 装配契约违例: " + violations);
    }

    private static boolean isSpringBean(JavaClass clazz) {
        return STEREOTYPES.stream().anyMatch(clazz::isAnnotatedWith);
    }

    private static boolean isMarkedForInjection(JavaConstructor ctor) {
        return ctor.getAnnotations().stream().map(JavaAnnotation::getRawType)
                .anyMatch(type -> INJECTION_MARKERS.contains(type.getName()));
    }
}
