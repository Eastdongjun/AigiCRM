package com.aigicrm.architecture;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 守卫钉（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）：控制器对外的行为里有两样不看参数类型、只看名字——
 * <ul>
 *   <li>动作守卫 {@code ActionGuardAspect}：按「控制器类名 + 方法名前缀（create / update / delete / export / import / upload …）」匹配，
 *       方法上标了 {@code @ActionGuard} 的以注解为准（2026-12-12 起）；</li>
 *   <li>操作日志切面 {@code LogAspect}：按方法上的 Post / Put / Delete 映射注解匹配。</li>
 * </ul>
 * 所以清实体、换入参出参类型的时候，控制器类名和方法名一个都不能动。这里把 18 个控制器各自的公开方法名
 * 冻在资源文件里；清掉一个控制器后它仍留在这里，名字照旧要冻住。
 */
class ControllerMethodPinTest {

    private static final Path PIN = Path.of("src/test/resources/controller-shape/controller-methods.txt");

    static Stream<PinnedController> pinned() throws IOException {
        return PinnedController.read(PIN).stream();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("pinned")
    void publicMethodNames_areFrozen(PinnedController pinned) throws ClassNotFoundException {
        Class<?> controller = Class.forName(pinned.className());
        Set<String> actual = Arrays.stream(controller.getDeclaredMethods())
                .filter(method -> Modifier.isPublic(method.getModifiers()) && !method.isSynthetic() && !method.isBridge())
                .map(Method::getName)
                .collect(Collectors.toCollection(TreeSet::new));

        assertEquals(pinned.methods(), actual,
                () -> pinned.simpleName() + " 的公开方法名和冻住的不一样：改名或增删方法都会让动作守卫、操作日志对不上号");
    }

    @Test
    void everyControllerThatStillUsesEntities_isInThePin() throws IOException {
        Set<String> pinnedNames = PinnedController.read(PIN).stream()
                .map(PinnedController::simpleName)
                .collect(Collectors.toSet());

        assertTrue(pinnedNames.containsAll(ArchitectureTest.TECH_DEBT_ENTITY),
                "还在直接用实体的控制器必须都在这份清单里");
    }

    /** 资源文件里的一行：全类名 + 公开方法名 */
    static final class PinnedController {
        private static final String SEPARATOR = ": ";
        private static final String CONTROLLER_PACKAGE_PREFIX = "com.aigicrm.module.";

        private final String className;
        private final Set<String> methods;

        private PinnedController(String className, Set<String> methods) {
            this.className = className;
            this.methods = methods;
        }

        static List<PinnedController> read(Path file) throws IOException {
            try (Stream<String> lines = Files.lines(file, StandardCharsets.UTF_8)) {
                return lines.map(String::trim)
                        .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                        .map(PinnedController::parse)
                        .toList();
            }
        }

        private static PinnedController parse(String line) {
            int at = line.indexOf(SEPARATOR);
            if (at < 0) {
                throw new IllegalStateException("资源文件这一行没有「类名: 方法名」: " + line);
            }
            String className = line.substring(0, at);
            // 只认这批控制器：类名限定在业务的控制器包里、以 Controller 结尾
            if (!className.startsWith(CONTROLLER_PACKAGE_PREFIX) || !className.endsWith("Controller")) {
                throw new IllegalStateException("资源文件里的类名不是业务控制器: " + className);
            }
            Set<String> names = Arrays.stream(line.substring(at + SEPARATOR.length()).split(","))
                    .map(String::trim)
                    .collect(Collectors.toCollection(TreeSet::new));
            return new PinnedController(className, names);
        }

        String className() {
            return className;
        }

        Set<String> methods() {
            return methods;
        }

        String simpleName() {
            return className.substring(className.lastIndexOf('.') + 1);
        }

        @Override
        public String toString() {
            return simpleName();
        }
    }
}
