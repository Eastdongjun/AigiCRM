package com.aigicrm.architecture;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.EvaluationResult;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 分层架构约束
 *
 * 【需求】防止分层腐化：Controller 直查 Mapper / 直用 Entity 等越层访问
 * 【方法】ArchUnit 静态依赖分析，随 mvn test 执行；只扫描生产类(DO_NOT_INCLUDE_TESTS)，
 *           测试脚手架(如 controller 包内构造 entity 夹具的回归测试)不是分层规则的治理对象
 * 【业务规则】controller -> service -> mapper/entity；禁止跳层；
 *             已知技术债见 docs/TECH_DEBT.md，重构一个移除一个。
 *             两条规则各有一份放行清单：清掉哪一类债务，就从哪一份里移除，移除后再犯就会红
 */
public class ArchitectureTest {

    /**
     * 仍直接用实体的控制器。【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210】清一个移除一个，移除后再犯就会红；
     * 方法名的冻结另见 ControllerMethodPinTest。
     */
    private static final List<String> STILL_USE_ENTITY = List.of(
            "ApprovalController", "ApprovalConfigController",
            "CustomerController", "FileController", "IncentiveController",
            "ReminderController", "ScoreController",
            "SysConfigController", "SysDeptController", "SysDictController",
            "SysGroupController", "SysLogController",
            "SysMenuController", "SysPermissionRuleController",
            "SysPositionController", "SysRoleController", "SysUserController");

    /**
     * 仍直接查 Mapper 的控制器：已经清零，不再放行。
     * 2026-12-09 清掉最后两个：AuthController（登录日志写库搬进 SysLogService）、
     * SeaController（捞取记录搬进 SeaClaimRecordService）。
     * 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210】清单清空：以前它和实体清单是同一份，
     * 现在谁再直查 Mapper 就直接红。
     */
    static final Set<String> TECH_DEBT_MAPPER = Set.of();

    /** 仍直接用实体的控制器：上面那些，加上入参和出参还是实体类的 SeaController */
    static final Set<String> TECH_DEBT_ENTITY = Stream.concat(STILL_USE_ENTITY.stream(), Stream.of("SeaController"))
            .collect(Collectors.toUnmodifiableSet());

    private static List<String> newViolations(EvaluationResult result, Set<String> knownDebt) {
        return result.getFailureReport().getDetails().stream()
                .filter(detail -> knownDebt.stream().noneMatch(detail::contains))
                .toList();
    }

    @Test
    void controller_must_not_depend_on_mapper() {
        JavaClasses classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.aigicrm");
        EvaluationResult result = noClasses()
                .that().resideInAPackage("..controller..")
                .should().dependOnClassesThat().resideInAPackage("..mapper..")
                .because("分层约束：Controller 不得直查 Mapper（技术债清单见 docs/TECH_DEBT.md）")
                .evaluate(classes);
        List<String> violations = newViolations(result, TECH_DEBT_MAPPER);
        assertTrue(violations.isEmpty(),
                () -> "新增违规（非技术债清单）：\n" + String.join("\n", violations));
    }

    @Test
    void controller_must_not_depend_on_entity() {
        JavaClasses classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.aigicrm");
        EvaluationResult result = noClasses()
                .that().resideInAPackage("..controller..")
                .should().dependOnClassesThat().resideInAPackage("..entity..")
                .because("分层约束：Controller 不得直用 Entity（技术债清单见 docs/TECH_DEBT.md）")
                .evaluate(classes);
        List<String> violations = newViolations(result, TECH_DEBT_ENTITY);
        assertTrue(violations.isEmpty(),
                () -> "新增违规（非技术债清单）：\n" + String.join("\n", violations));
    }

    @Test
    void service_must_not_depend_on_controller() {
        JavaClasses classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.aigicrm");
        EvaluationResult result = noClasses()
                .that().resideInAPackage("..service..")
                .should().dependOnClassesThat().resideInAPackage("..controller..")
                .because("分层约束：Service 不得反向依赖 Controller")
                .evaluate(classes);
        assertTrue(result.getFailureReport().getDetails().isEmpty(),
                () -> "Service 依赖 Controller 违规：\n"
                        + String.join("\n", result.getFailureReport().getDetails()));
    }
}
