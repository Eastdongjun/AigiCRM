package com.aigicrm.config;

import com.aigicrm.module.approval.dto.ApprovalConfigRequest;
import com.aigicrm.module.customer.entity.BizContact;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.file.dto.BizFileFolderRequest;
import com.aigicrm.module.file.entity.BizFile;
import com.aigicrm.module.incentive.entity.BizIncentiveCategory;
import com.aigicrm.module.incentive.entity.BizIncentiveRecord;
import com.aigicrm.module.logprobe.controller.WriteEndpointProbe;
import com.aigicrm.module.score.entity.BizScoreItem;
import com.aigicrm.module.sea.entity.BizSeaConfig;
import com.aigicrm.module.system.dto.SysDeptRequest;
import com.aigicrm.module.system.dto.SysDictDataRequest;
import com.aigicrm.module.system.dto.SysDictTypeRequest;
import com.aigicrm.module.system.dto.SysGroupRequest;
import com.aigicrm.module.system.dto.SysPermissionRuleRequest;
import com.aigicrm.module.system.dto.SysPositionRequest;
import com.aigicrm.module.system.dto.SysRoleRequest;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.service.SysLogService;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * LogAspect 单元测试（纯 mock，无 Spring 上下文）：
 * - 失败操作(写方法抛异常)也必须写 sys_log——安全审计闭环；
 * - @AigicrmLog 注解值覆盖 URL 推断的 module/action。
 * - 【OPERATION-LOG-DETAIL-FIX-DELTA-20261212】详情从入参里取名字：名单上的取值方法各一条（入参用写接口真实收到的类型），
 *   没有的 / 抛异常的跳过接着找，名单顺序就是优先级；Map 键、文件名、「ID:编号」兜底不变。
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

    // ==================== 切点：PUT、DELETE 也记（TEST-GAP-PC-DEFECTS-DELTA-20261216 · CHK-20261215-04） ====================

    /** 经 AspectJ 的代理去调：切点表达式真的参与挑选。上面几条是直接调通知方法，验不到切点 */
    private WriteEndpointProbe proxiedProbe() {
        org.springframework.aop.aspectj.annotation.AspectJProxyFactory factory =
                new org.springframework.aop.aspectj.annotation.AspectJProxyFactory(new WriteEndpointProbe());
        factory.addAspect(aspect);
        return factory.getProxy();
    }

    @Test
    void putAndDelete_areLoggedThroughThePointcut_onSuccess() {
        WriteEndpointProbe probe = proxiedProbe();
        when(request.getRequestURI()).thenReturn("/api/customer/5");

        when(request.getMethod()).thenReturn("PUT");
        assertEquals("updated", probe.update(5L, Map.of("customerName", "甲公司")));
        verify(logService).log(eq("客户"), eq("编辑"), isNull(), isNull(), eq("甲公司"), any());

        when(request.getMethod()).thenReturn("DELETE");
        probe.remove(5L);
        verify(logService).log(eq("客户"), eq("删除"), isNull(), isNull(), eq("ID:5"), any());
    }

    @Test
    void putAndDelete_areLoggedThroughThePointcut_onFailure() {
        WriteEndpointProbe probe = proxiedProbe();
        when(request.getRequestURI()).thenReturn("/api/customer/5");

        when(request.getMethod()).thenReturn("PUT");
        assertThrows(IllegalStateException.class, () -> probe.updateAndFail(5L));
        verify(logService).log(eq("客户"), eq("编辑"), isNull(), isNull(),
                startsWith("失败 IllegalStateException: 改不了"), any());

        when(request.getMethod()).thenReturn("DELETE");
        assertThrows(IllegalStateException.class, () -> probe.removeAndFail(5L));
        verify(logService).log(eq("客户"), eq("删除"), isNull(), isNull(),
                startsWith("失败 IllegalStateException: 删不了"), any());
    }

    /** 对照：POST 照样记；GET 本来就不在切点里 */
    @Test
    void postIsLoggedThroughThePointcut_andGetIsNot() {
        WriteEndpointProbe probe = proxiedProbe();
        when(request.getRequestURI()).thenReturn("/api/customer");
        when(request.getMethod()).thenReturn("POST");

        probe.create(Map.of("customerName", "乙公司"));

        verify(logService).log(eq("客户"), eq("创建"), isNull(), isNull(), eq("乙公司"), any());

        when(request.getRequestURI()).thenReturn("/api/customer/5");
        when(request.getMethod()).thenReturn("GET");
        assertEquals("read", probe.read(5L));
        verify(logService, times(1)).log(any(), any(), any(), any(), any(), any());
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

    // ==================== 详情：从入参里取名字（OPERATION-LOG-DETAIL-FIX-DELTA-20261212） ====================

    /** 这次写操作记下的详情 */
    private String detailOf(Object... args) {
        aspect.logWriteOperation(joinPoint(args));

        ArgumentCaptor<String> detail = ArgumentCaptor.forClass(String.class);
        verify(logService).log(any(), any(), isNull(), isNull(), detail.capture(), any());
        return detail.getValue();
    }

    /** 名单上的取值方法各一条，入参用写接口真实收到的类型（请求类 / 实体）：以后哪个类型把名字字段改了名，这里会红 */
    static Stream<Arguments> namedArgs() {
        BizCustomer customer = new BizCustomer();
        customer.setCustomerName("夹具-客户");
        BizIncentiveRecord incentive = new BizIncentiveRecord();
        incentive.setCustomerName("夹具-激励记录");
        BizFile file = new BizFile();
        file.setFileName("夹具-文件.txt");
        SysUser user = new SysUser();
        user.setRealName("夹具-姓名");
        SysRoleRequest role = new SysRoleRequest();
        role.setRoleName("夹具-角色");
        SysDeptRequest dept = new SysDeptRequest();
        dept.setDeptName("夹具-部门");
        SysDictTypeRequest dictType = new SysDictTypeRequest();
        dictType.setDictName("夹具-字典类型");
        BizIncentiveCategory category = new BizIncentiveCategory();
        category.setCategoryName("夹具-激励分类");
        BizScoreItem scoreItem = new BizScoreItem();
        scoreItem.setCategoryName("夹具-评分项的分类");
        SysGroupRequest group = new SysGroupRequest();
        group.setGroupName("夹具-集团");
        BizFileFolderRequest folder = new BizFileFolderRequest();
        folder.setFolderName("夹具-文件夹");
        ApprovalConfigRequest approval = new ApprovalConfigRequest();
        approval.setFlowName("夹具-审批流程");
        SysDictDataRequest dictData = new SysDictDataRequest();
        dictData.setDictLabel("夹具-字典标签");
        BizSeaConfig sea = new BizSeaConfig();
        sea.setPoolName("夹具-公海池");
        SysPositionRequest position = new SysPositionRequest();
        position.setName("夹具-岗位");
        SysPermissionRuleRequest rule = new SysPermissionRuleRequest();
        rule.setName("夹具-规则");
        BizContact contact = new BizContact();
        contact.setName("夹具-联系人");
        return Stream.of(
                Arguments.of("客户", customer, "夹具-客户"),
                Arguments.of("激励记录", incentive, "夹具-激励记录"),
                Arguments.of("文件", file, "夹具-文件.txt"),
                Arguments.of("人员", user, "夹具-姓名"),
                Arguments.of("角色", role, "夹具-角色"),
                Arguments.of("部门", dept, "夹具-部门"),
                Arguments.of("字典类型", dictType, "夹具-字典类型"),
                Arguments.of("激励分类", category, "夹具-激励分类"),
                Arguments.of("评分项", scoreItem, "夹具-评分项的分类"),
                Arguments.of("集团", group, "夹具-集团"),
                Arguments.of("文件夹", folder, "夹具-文件夹"),
                Arguments.of("审批配置", approval, "夹具-审批流程"),
                Arguments.of("字典数据", dictData, "夹具-字典标签"),
                Arguments.of("公海配置", sea, "夹具-公海池"),
                Arguments.of("岗位", position, "夹具-岗位"),
                Arguments.of("权限规则", rule, "夹具-规则"),
                Arguments.of("联系人", contact, "夹具-联系人"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("namedArgs")
    void theDetail_isTheNameOfTheThing(String what, Object arg, String expected) {
        when(request.getRequestURI()).thenReturn("/api/system/roles");

        assertEquals(expected, detailOf(arg), what + "：详情应是它的名字");
    }

    @Test
    void whenTheArgHasSeveralNames_theFirstOnTheListWins() {
        when(request.getRequestURI()).thenReturn("/api/system/roles");
        BizCustomer customer = new BizCustomer();
        customer.setCustomerName("夹具-客户");
        customer.setDeptName("夹具-部门");
        customer.setGroupName("夹具-集团");

        assertEquals("夹具-客户", detailOf(customer), "名单的顺序就是优先级：客户名称排在部门、集团前面");
    }

    @Test
    void anEmptyName_isSkipped_andTheNextOneOnTheListIsUsed() {
        when(request.getRequestURI()).thenReturn("/api/system/roles");
        BizCustomer customer = new BizCustomer();
        customer.setCustomerName("");
        customer.setDeptName("夹具-部门");

        assertEquals("夹具-部门", detailOf(customer), "客户名称是空串：跳过，取名单上的下一个");
    }

    @Test
    void aGetterThatThrows_isSkipped_andTheSearchGoesOn() {
        when(request.getRequestURI()).thenReturn("/api/system/roles");

        assertEquals("夹具-角色", detailOf(new ThrowsOnCustomerName()), "第一个取值方法抛了异常：跳过，取到角色名");
    }

    @Test
    void aMap_isReadByItsKeys() {
        when(request.getRequestURI()).thenReturn("/api/system/roles");

        assertEquals("夹具-客户", detailOf(Map.of("customerName", "夹具-客户")), "Map 入参按键取");
    }

    @Test
    void anUploadedFile_isNamedByItsOriginalName() {
        when(request.getRequestURI()).thenReturn("/api/system/roles");

        assertEquals("合同.txt", detailOf(new MockMultipartFile("file", "合同.txt", "text/plain", new byte[]{1})), "上传取文件的原始名");
    }

    @Test
    void whenNoArgHasAName_theDetailFallsBackToTheLastNumberInTheAddress() {
        when(request.getRequestURI()).thenReturn("/api/system/roles/5");

        assertEquals("ID:5", detailOf(5L, new SysRoleRequest()), "入参里没有名字可取：地址上最后一个数字");
    }

    @Test
    void whenNoArgHasAName_andTheAddressHasNoNumber_theDetailIsEmpty() {
        when(request.getRequestURI()).thenReturn("/api/system/roles");

        assertEquals("", detailOf(new SysRoleRequest()), "没有名字、地址里也没有数字：空串");
    }

    /** 替身入参：名单上第一个取值方法抛异常、第二个没有、第三个有。要公开，切面才调得动它的方法 */
    public static final class ThrowsOnCustomerName {
        public String getCustomerName() {
            throw new IllegalStateException("夹具：这个取不到");
        }

        public String getRoleName() {
            return "夹具-角色";
        }
    }
}
