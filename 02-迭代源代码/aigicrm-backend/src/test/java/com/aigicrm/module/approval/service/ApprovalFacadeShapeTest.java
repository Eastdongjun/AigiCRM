package com.aigicrm.module.approval.service;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Controller;
import org.springframework.stereotype.Repository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.ObjectUtils;
import org.springframework.util.ReflectionUtils;

import java.lang.annotation.Annotation;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 【2026-12-09 拆分】审批门面的形状钉。
 *
 * <p>2026-12-09 把 ApprovalService 的实现按流程原样搬进了同包的五个协作类(普通对象, 由门面按需创建), 门面只剩委托。
 * 6 个测试类直接 new ApprovalService(20 个参数), 审批的入口也都经门面进 Spring 的事务代理; 下面几件事改坏了
 * 没有任何测试会红, 只会在运行时出事, 所以钉在这里:</p>
 * <ul>
 *   <li>公开方法就是这 8 个, 签名不变;</li>
 *   <li>事务边界: 只有提交、转交、通过、驳回四个入口带 @Transactional(属性都是默认值);
 *       实现搬走之后事务只能从门面的入口进来, 协作类自己不带事务注解;</li>
 *   <li>构造参数还是那 20 个依赖, 顺序不变;</li>
 *   <li>门面仍是 Spring Bean; 协作类不是 Bean、包内可见、final、只有一个构造器。</li>
 * </ul>
 */
class ApprovalFacadeShapeTest {

    /** 8 个公开方法: 方法名(参数类型的简单名): 返回类型的简单名, 与拆分前逐字相同 */
    private static final Set<String> PUBLIC_METHODS = Set.of(
            "page(int,int,String,String,String,Long,Long):IPage",
            "detail(Long,Long):Map",
            "submit(String,Long,String,String):void",
            "transferNode(Long,Long,Long):void",
            "approve(Long,String,Integer):void",
            "reject(Long,String):void",
            "statistics(Long):Map",
            "hasPendingStorageApply(Long):boolean");

    /** 带事务的入口 */
    private static final Set<String> TRANSACTIONAL = Set.of("submit", "transferNode", "approve", "reject");

    /** 20 个依赖字段按声明顺序(@RequiredArgsConstructor 按这个顺序生成构造参数) */
    private static final List<String> DEPENDENCIES = List.of(
            "com.aigicrm.module.approval.mapper.BizApprovalConfigMapper",
            "com.aigicrm.module.approval.mapper.BizApprovalMapper",
            "com.aigicrm.module.approval.mapper.BizApprovalNodeMapper",
            "com.aigicrm.module.approval.mapper.BizApprovalFlowMapper",
            "com.aigicrm.module.customer.mapper.BizCustomerMapper",
            "com.aigicrm.module.system.mapper.SysUserMapper",
            "com.aigicrm.module.system.mapper.SysUserRoleMapper",
            "com.aigicrm.module.system.mapper.SysDeptMapper",
            "com.aigicrm.module.sea.mapper.BizSeaPoolMapper",
            "com.aigicrm.module.sea.service.SeaService",
            "com.aigicrm.common.scope.OrgScopeResolver",
            "com.aigicrm.module.sea.service.SeaConfigService",
            "com.aigicrm.common.engine.CustomerAccessService",
            "com.aigicrm.module.system.service.SysUserService",
            "com.aigicrm.module.customer.service.CustomerService",
            "com.aigicrm.module.customer.service.CustomerEventService",
            "com.aigicrm.module.approval.service.ApprovalConfigService",
            "com.aigicrm.module.system.service.SysConfigService",
            "org.springframework.jdbc.core.JdbcTemplate",
            "com.aigicrm.security.SecurityAuditService");

    /** 与 SpringWiringContractTest 同一份清单 */
    private static final Set<String> STEREOTYPES = Set.of(
            Component.class.getName(), Service.class.getName(), Controller.class.getName(),
            Repository.class.getName(), Configuration.class.getName(),
            "org.springframework.web.bind.annotation.RestController");

    private static final List<Class<?>> COLLABORATORS = List.of(
            ApprovalQuery.class, ApprovalExtraData.class, ApprovalActionExecutor.class,
            ApprovalStateMachine.class, ApprovalSubmitFlow.class);

    @Test
    void publicApiIsExactlyTheEightEntryPoints() {
        assertEquals(PUBLIC_METHODS, publicSignatures(), "门面的公开方法: 多一个、少一个、签名变一个都算回归");
    }

    @Test
    void transactionBoundaryStaysOnTheFourWriteEntriesOnly() {
        Set<String> transactional = new TreeSet<>();
        for (Method entry : publicEntries()) {
            Transactional tx = entry.getAnnotation(Transactional.class);
            if (tx == null) {
                continue;
            }
            transactional.add(entry.getName());
            assertTrue(hasOnlyDefaultAttributes(tx), entry.getName() + " 的 @Transactional 属性应是默认值(与拆分前相同)");
        }
        assertEquals(TRANSACTIONAL, transactional,
                "事务边界: 只有提交、转交、通过、驳回四个入口带 @Transactional(实现在协作类里, 事务只能从门面入口进来)");
    }

    @Test
    void constructorStillTakesTheTwentyDependenciesInTheOriginalOrder() {
        Constructor<?>[] constructors = ApprovalService.class.getDeclaredConstructors();
        assertEquals(1, constructors.length, "门面只应有一个构造器");
        assertEquals(DEPENDENCIES, typeNames(constructors[0].getParameterTypes()),
                "构造参数的个数与顺序不能变: 6 个测试类按这个顺序直接 new");
        assertEquals(DEPENDENCIES, instanceFieldTypes(), "依赖字段的声明顺序(它决定构造参数的顺序)");
    }

    @Test
    void facadeStaysTheSpringBeanAndCollaboratorsStayPlainObjects() {
        assertTrue(ApprovalService.class.isAnnotationPresent(Service.class), "门面必须仍是 @Service");
        for (Class<?> collaborator : COLLABORATORS) {
            String name = collaborator.getSimpleName();
            assertFalse(Modifier.isPublic(collaborator.getModifiers()), name + " 应是包内可见的普通类");
            assertTrue(Modifier.isFinal(collaborator.getModifiers()), name + " 应是 final");
            assertFalse(carriesStereotype(collaborator), name + " 不应是 Spring Bean(由门面按需创建)");
            assertEquals(1, collaborator.getDeclaredConstructors().length, name + " 只应有一个构造器");
            List<String> transactional = new ArrayList<>();
            for (Method method : collaborator.getDeclaredMethods()) {
                if (method.isAnnotationPresent(Transactional.class)) {
                    transactional.add(method.getName());
                }
            }
            assertTrue(transactional.isEmpty(), name + " 不应带 @Transactional(事务边界在门面的入口上): " + transactional);
        }
    }

    private static List<Method> publicEntries() {
        return Arrays.stream(ApprovalService.class.getDeclaredMethods())
                .filter(method -> Modifier.isPublic(method.getModifiers())).toList();
    }

    /** 每个公开方法一条「方法名(参数类型的简单名…): 返回类型的简单名」 */
    private static Set<String> publicSignatures() {
        Set<String> signatures = new TreeSet<>();
        for (Method entry : publicEntries()) {
            List<String> params = Arrays.stream(entry.getParameterTypes()).map(Class::getSimpleName).toList();
            signatures.add(entry.getName() + "(" + String.join(",", params) + "):" + entry.getReturnType().getSimpleName());
        }
        return signatures;
    }

    private static List<String> typeNames(Class<?>[] types) {
        return Arrays.stream(types).map(Class::getName).toList();
    }

    private static List<String> instanceFieldTypes() {
        List<String> types = new ArrayList<>();
        for (Field field : ApprovalService.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers())) {
                types.add(field.getType().getName());
            }
        }
        return types;
    }

    private static boolean carriesStereotype(Class<?> clazz) {
        for (Annotation annotation : clazz.getAnnotations()) {
            if (STEREOTYPES.contains(annotation.annotationType().getName())) {
                return true;
            }
        }
        return false;
    }

    /** 注解的每个属性都还是声明时的默认值 */
    private static boolean hasOnlyDefaultAttributes(Annotation annotation) {
        for (Method member : annotation.annotationType().getDeclaredMethods()) {
            if (!ObjectUtils.nullSafeEquals(member.getDefaultValue(), ReflectionUtils.invokeMethod(member, annotation))) {
                return false;
            }
        }
        return true;
    }
}
