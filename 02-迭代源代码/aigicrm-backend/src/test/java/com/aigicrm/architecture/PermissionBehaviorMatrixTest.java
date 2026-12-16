package com.aigicrm.architecture;

import com.aigicrm.common.engine.CustomerAccessService;
import com.aigicrm.common.idempotency.IdempotencyService;
import com.aigicrm.module.customer.controller.CustomerController;
import com.aigicrm.module.customer.service.CustomerEventService;
import com.aigicrm.module.customer.service.CustomerService;
import com.aigicrm.module.sea.service.SeaService;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 【底座收敛 P2 第一步 2026-11-11】权限行为矩阵(@WebMvcTest 级, 评估报告"0 个 Spring 上下文
 * 测试"的首批): 用真实 Spring Security 上下文求值 @PreAuthorize —— 角色(权限码组合) × 端点 ×
 * 预期(401/403/200)。此前权限只有 Mockito 级单测与源码字符串契约, 注解表达式本身的求值行为
 * (or/and 组合、三通道)从未被 Spring 真实执行过。
 *
 * 范围界定: 本矩阵只测**注解层**(功能码门)——Service 层对象级/范围判定(三通道落库后的
 * assertCanManageFinance、T2 的 incentive:add 服务层门)各有单测覆盖; 全量 SecurityConfig
 * 链(401 入口点/审计/审计顺序)另有守卫契约。此处用最小测试安全配置(anyRequest authenticated
 * + @EnableMethodSecurity), 不引入 JwtAuthFilter/@Lazy 依赖环。
 */
@SpringBootTest(classes = PermissionBehaviorMatrixTest.Ctx.class)
@AutoConfigureMockMvc
class PermissionBehaviorMatrixTest {

    /**
     * 自控上下文(放弃 @WebMvcTest 切片: Boot 4 切片把 mapper/filter 全拖进装配, 逐个 mock
     * 打地鼠): 空壳 @SpringBootConfiguration 阻断对主应用的组件扫描, 只显式装配被测
     * controller + 最小安全配置 —— 行为矩阵的语义本就是"注解求值面", 装配面越小越准。
     */
    @org.springframework.boot.SpringBootConfiguration
    @org.springframework.web.servlet.config.annotation.EnableWebMvc // 默认 converters(Jackson 在 classpath)
    @Import({MinimalMethodSecurityConfig.class,
            CustomerController.class,
            com.aigicrm.module.file.controller.FileController.class,
            com.aigicrm.module.statistics.controller.StatisticsController.class,
            com.aigicrm.module.task.controller.TaskController.class,
            // 【B8 扩面 2026-11-12】approval / incentive / sea / reminder / system(menu)
            com.aigicrm.module.approval.controller.ApprovalController.class,
            com.aigicrm.module.incentive.controller.IncentiveController.class,
            com.aigicrm.module.sea.controller.SeaController.class,
            com.aigicrm.module.reminder.controller.ReminderController.class,
            com.aigicrm.module.system.controller.SysMenuController.class,
            // 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210】菜单控制器改依赖门面：门面要装配进来，它用的服务还是下面那个替身
            com.aigicrm.module.system.service.SysMenuFacade.class,
            // 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210】提醒控制器改依赖门面：门面要装配进来，它用的服务还是下面那个替身
            com.aigicrm.module.reminder.service.ReminderFacade.class,
            // 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210】文件控制器改依赖门面：门面要装配进来，它用的服务还是下面那两个替身
            com.aigicrm.module.file.service.FileFacade.class,
            // 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批】审批控制器改依赖门面：门面要装配进来，它用的服务还是下面那个替身
            com.aigicrm.module.approval.service.ApprovalFacade.class,
            // 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批】公海控制器改依赖门面：门面要装配进来，它用的两个服务还是下面那两个替身
            com.aigicrm.module.sea.service.SeaFacade.class,
            // 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批】激励控制器改依赖门面：门面要装配进来，它用的服务还是下面那个替身
            com.aigicrm.module.incentive.service.IncentiveFacade.class,
            // 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批】客户控制器改依赖门面：门面要装配进来，它用的三个服务还是下面那三个替身
            com.aigicrm.module.customer.service.CustomerFacade.class,
            // 【法布施一期 2026-11-15】统计+书目+内容端点入行为矩阵(401/403/200 + 错码负例)
            com.aigicrm.module.fabushi.controller.FabushiStatsController.class,
            com.aigicrm.module.fabushi.controller.FabushiBookController.class,
            com.aigicrm.module.fabushi.controller.FabushiPostController.class,
            com.aigicrm.module.fabushi.controller.FabushiReadController.class,
            // 【FABUSHI-DELTA-20261212 C10】复诵移除放宽成「发布权限或内容管理权限」: 复诵控制器入行为矩阵
            com.aigicrm.module.fabushi.controller.FabushiRecitationController.class})
    static class Ctx {
    }

    /** 最小安全配置: 认证门 + 方法级注解求值(不装载生产 SecurityConfig 的 filter 链/审计面) */
    @EnableWebSecurity
    @EnableMethodSecurity
    static class MinimalMethodSecurityConfig {
        @Bean
        SecurityFilterChain chain(HttpSecurity http) throws Exception {
            return http.csrf(c -> c.ignoringRequestMatchers("/**"))
                    .authorizeHttpRequests(a -> a.anyRequest().authenticated())
                    // 401=未认证 / 403=已认证无权(对齐生产 SecurityConfig 的语义归位)
                    .exceptionHandling(e -> e.authenticationEntryPoint(
                            (req, res, ex) -> res.sendError(401)))
                    .build();
        }
    }

    @Autowired MockMvc mockMvc;
    @MockitoBean CustomerService customerService;
    @MockitoBean SeaService seaService;
    // 【SEA-EXPORT-DELTA-20261201】/sea/export 后 SeaController 构造注入新增参数(瘦上下文 Mock 供给)
    @MockitoBean com.aigicrm.module.sea.service.SeaExportService seaExportService;
    @MockitoBean IdempotencyService idempotencyService;
    @MockitoBean CustomerAccessService accessService;
    @MockitoBean CustomerEventService customerEventService;
    // 【客户导出变更单 2026-12-01】/export 多 sheet 打包后 CustomerController 构造注入新增参数(瘦上下文 Mock 供给)
    @MockitoBean com.aigicrm.module.customer.service.CustomerDetailExportService customerDetailExportService;
    // 【EXPORT-FIELD-SCOPE-DELTA-20261208】导出留痕后 CustomerController / FabushiStatsController 构造注入新增参数
    @MockitoBean com.aigicrm.common.engine.ExportAuditService exportAuditService;
    @MockitoBean com.aigicrm.security.PermissionHintService permissionHintService;
    // File 组
    @MockitoBean com.aigicrm.module.file.service.FileService fileService;
    @MockitoBean com.aigicrm.security.JwtTokenProvider jwtTokenProvider;
    @MockitoBean com.aigicrm.module.system.service.SysUserService sysUserService;
    @MockitoBean com.aigicrm.module.approval.service.ApprovalService approvalService;
    // 【FILE-FABU-FOLDER-001】FileController 构造注入新增参数(瘦上下文 Mock 供给)
    @MockitoBean com.aigicrm.module.file.service.FabushiFolderService fabushiFolderService;
    // 【S2229 2026-11-23】批量删除拆出独立 bean 后, FileController 构造注入新增参数
    @MockitoBean com.aigicrm.module.file.service.FileBatchDeleteService fileBatchDeleteService;
    // Statistics 组
    @MockitoBean com.aigicrm.module.statistics.service.StatisticsQueryService statisticsQueryService;
    // Task 组
    @MockitoBean com.aigicrm.module.task.service.TaskService taskService;
    @MockitoBean com.aigicrm.module.task.service.TaskCommandService taskCommandService;
    @MockitoBean com.aigicrm.module.task.service.TaskViewService taskViewService;
    // 【B8 扩面】五模块依赖(SeaService/ApprovalService 已在上方既有声明)
    @MockitoBean com.aigicrm.module.incentive.service.IncentiveService incentiveService;
    @MockitoBean com.aigicrm.module.reminder.service.ReminderService reminderService;
    @MockitoBean com.aigicrm.module.system.service.SysMenuService sysMenuService;
    // 【法布施一期 2026-11-15】
    @MockitoBean com.aigicrm.module.fabushi.service.FabushiStatsService fabushiStatsService;
    @MockitoBean com.aigicrm.module.fabushi.service.FabushiDashboardService fabushiDashboardService;
    @MockitoBean com.aigicrm.module.fabushi.service.FabushiReadingService fabushiReadingService;
    @MockitoBean com.aigicrm.module.fabushi.service.FabushiSectionService fabushiSectionService;
    @MockitoBean com.aigicrm.module.fabushi.service.FabushiActivityService fabushiActivityService;
    @MockitoBean com.aigicrm.module.fabushi.service.FabushiBookService fabushiBookService;
    @MockitoBean com.aigicrm.module.fabushi.service.FabushiPostService fabushiPostService;
    // 【FABUSHI-DELTA-20261212 C10】复诵控制器、内容控制器的「删评论」用的两个服务(瘦上下文 Mock 供给)
    @MockitoBean com.aigicrm.module.fabushi.service.FabushiRecitationService fabushiRecitationService;
    @MockitoBean com.aigicrm.module.fabushi.service.FabushiCommentService fabushiCommentService;
    @MockitoBean com.aigicrm.module.sea.service.SeaConfigService seaConfigService;
    @MockitoBean com.aigicrm.module.approval.mapper.BizApprovalMapper bizApprovalMapper;
    @MockitoBean com.aigicrm.module.approval.mapper.BizApprovalNodeMapper bizApprovalNodeMapper;
    @MockitoBean com.aigicrm.module.customer.mapper.BizCustomerMapper bizCustomerMapper;
    @MockitoBean com.aigicrm.module.system.mapper.SysUserMapper matrixSysUserMapper;
    @MockitoBean com.aigicrm.common.scope.OrgScopeResolver orgScopeResolver;
    // 【2026-12-09 分层收口】捞取记录的查询搬进 SeaClaimRecordService 后 SeaController 构造注入换了这个参数(瘦上下文 Mock 供给)
    @MockitoBean com.aigicrm.module.sea.service.SeaClaimRecordService seaClaimRecordService;

    private static final String STAGE_URL = "/api/customer/1/stage-amounts";
    private static final String STAGE_BODY = "{\"periodYear\":2026,\"periodType\":\"H1\",\"invoiceAmount\":10}";


    /** 请求级认证注入: user("名字").authorities(码...) —— 不依赖 WithMockUser 的监听桥
     *  (Boot 4.1 + 自控上下文场景实测监听桥不把 TestContext 传给 MockMvc, auth=null;
     *   请求级 post-processor 是 spring-security-test 最稳路径)。 */
    private static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.UserRequestPostProcessor as(String... authorities) {
        // Security 7 重载: authorities(GrantedAuthority...) —— 字符串码包 SimpleGrantedAuthority
        return user("matrix-user").authorities(java.util.Arrays.stream(authorities)
                .map(org.springframework.security.core.authority.SimpleGrantedAuthority::new)
                .toArray(org.springframework.security.core.GrantedAuthority[]::new));
    }

    // ==================== 矩阵 A: 客户列表(单码门) ====================

    @Test
    void list_unauthenticated_401() throws Exception {
        mockMvc.perform(get("/api/customer/list").accept(MediaType.APPLICATION_JSON)).andExpect(status().isUnauthorized());
    }

    @Test
    void list_withCode_200() throws Exception {
        mockMvc.perform(get("/api/customer/list").accept(MediaType.APPLICATION_JSON).with(as("customer:view"))).andExpect(status().isOk());
    }

    @Test
    void list_wrongCode_403() throws Exception { // 有别的码但无 view → 403(非 401)
        mockMvc.perform(get("/api/customer/list").accept(MediaType.APPLICATION_JSON).with(as("customer:edit"))).andExpect(status().isForbidden());
    }

    // ==================== 矩阵 B: 阶段总额写(三通道 or 组合, 最复杂的注解表达式) ====================

    @Test
    void stageAmounts_unauthenticated_401() throws Exception {
        mockMvc.perform(post(STAGE_URL).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(STAGE_BODY))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void stageAmounts_noFinanceChannel_403() throws Exception { // 三通道一支不占 → 403, service 不被触达
        mockMvc.perform(post(STAGE_URL).with(csrf()).accept(MediaType.APPLICATION_JSON).with(as("customer:view"))
                        .contentType(MediaType.APPLICATION_JSON).content(STAGE_BODY))
                .andExpect(status().isForbidden());
        verifyNoInteractions(customerService);
    }

    @Test
    void stageAmounts_retiredFinanceManageCode_403() throws Exception {
        // 【PERM-CODE-TIER-DELTA-20261215 方案甲】finance:manage(持码不看范围)退役: 只持它 → 403, service 不被触达
        mockMvc.perform(post(STAGE_URL).with(csrf()).accept(MediaType.APPLICATION_JSON).with(as("finance:manage"))
                        .contentType(MediaType.APPLICATION_JSON).content(STAGE_BODY))
                .andExpect(status().isForbidden());
        verifyNoInteractions(customerService);
    }

    @Test
    void stageAmounts_channel2_financeEdit_200() throws Exception {
        // 2026-11-03 拆码的第三通道(行政生产配置)——T3 曾漏此通道致行政无按钮, 此处钉住注解侧
        mockMvc.perform(post(STAGE_URL).with(csrf()).accept(MediaType.APPLICATION_JSON).with(as("customer:finance:edit"))
                        .contentType(MediaType.APPLICATION_JSON).content(STAGE_BODY))
                .andExpect(status().isOk());
    }

    @Test
    void stageAmounts_channel3_editAndView_200() throws Exception {
        mockMvc.perform(post(STAGE_URL).with(csrf()).accept(MediaType.APPLICATION_JSON).with(as("customer:edit", "finance:view"))
                        .contentType(MediaType.APPLICATION_JSON).content(STAGE_BODY))
                .andExpect(status().isOk());
    }

    @Test
    void stageAmounts_halfOfChannel3_403() throws Exception { // 通道三只占一半 → 403(and 不得短路放行)
        mockMvc.perform(post(STAGE_URL).with(csrf()).accept(MediaType.APPLICATION_JSON).with(as("customer:edit"))
                        .contentType(MediaType.APPLICATION_JSON).content(STAGE_BODY))
                .andExpect(status().isForbidden());
        verifyNoInteractions(customerService);
    }

    // ==================== 矩阵 C: 文件(单码门 × 写动作, multipart) ====================

    @Test
    void fileUpload_withoutCode_403() throws Exception {
        org.springframework.mock.web.MockMultipartFile mf =
                new org.springframework.mock.web.MockMultipartFile("file", "a.png", "image/png", new byte[]{1});
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .multipart("/api/file/upload").file(mf).param("scope", "private")
                        .with(as("file:view")).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());
        verifyNoInteractions(fileService);
    }

    @Test
    void fileUpload_withCode_reachesService_200() throws Exception {
        org.springframework.mock.web.MockMultipartFile mf =
                new org.springframework.mock.web.MockMultipartFile("file", "a.png", "image/png", new byte[]{1});
        org.mockito.Mockito.when(fileService.upload(any(), any(), any())).thenReturn(new com.aigicrm.module.file.entity.BizFile());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .multipart("/api/file/upload").file(mf).param("scope", "private")
                        .with(as("file:upload")).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());
        verify(fileService).upload(any(), any(), any());
    }

    @Test
    void fileDelete_withoutCode_403() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/file/9").with(csrf()).accept(MediaType.APPLICATION_JSON).with(as("file:view")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(fileService);
    }

    // ==================== 矩阵 D: 统计(hasAnyAuthority 组合) ====================

    @Test
    void dashboard_withStatisticsView_200() throws Exception {
        org.mockito.Mockito.when(statisticsQueryService.dashboard()).thenReturn(java.util.Map.of());
        mockMvc.perform(get("/api/statistics/dashboard").accept(MediaType.APPLICATION_JSON).with(as("statistics:view")))
                .andExpect(status().isOk());
    }

    @Test
    void dashboard_withRetiredDashboardView_403() throws Exception {
        // 【2026-11-12 裁决A】dashboard:view 已退役: 持它(且无 statistics:view)访问统计端点应 403
        mockMvc.perform(get("/api/statistics/dashboard").accept(MediaType.APPLICATION_JSON).with(as("dashboard:view")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(statisticsQueryService);
    }

    @Test
    void dashboard_withNeither_403() throws Exception {
        mockMvc.perform(get("/api/statistics/dashboard").accept(MediaType.APPLICATION_JSON).with(as("customer:view")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(statisticsQueryService);
    }

    // ==================== 矩阵 E: 任务(view 读 / manage 写分离) ====================

    @Test
    void taskList_withoutView_403() throws Exception {
        mockMvc.perform(get("/api/task/list").accept(MediaType.APPLICATION_JSON).with(as("task:manage")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(taskService);
    }

    @Test
    void taskCreate_withoutManage_403() throws Exception {
        mockMvc.perform(post("/api/task").with(csrf()).accept(MediaType.APPLICATION_JSON).with(as("task:view"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(taskService);
    }

    @Test
    void taskCreate_withManage_200() throws Exception {
        org.mockito.Mockito.when(taskCommandService.createFromMap(any())).thenReturn(java.util.Map.of());
        // toRow 是 static 方法(实例引用调 static), 不可 mock——真实现处理空 BizTask 安全返回
        mockMvc.perform(post("/api/task").with(csrf()).accept(MediaType.APPLICATION_JSON).with(as("task:manage"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());
        verify(taskCommandService).createFromMap(any());
    }

    // ==================== 【B8 扩面 2026-11-12】approval / incentive / sea / reminder / system 五模块 ====================
    // 每模块钉两格: 无码(或错码)=403 且 service 零触达 / 正码=200 到达 service。

    // ==================== 【SEA-EXPORT-DELTA-20261201】公海导出(sea:export 新码) ====================

    @Test
    void seaExport_withViewOnly_403() throws Exception {
        // sea:view(能看公海)≠能导出——导出独立成码, 用户拍板(2026-12-01)
        mockMvc.perform(get("/api/sea/export").accept(MediaType.APPLICATION_JSON).with(as("sea:view")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(seaExportService);
    }

    @Test
    void seaExport_withExportCode_200() throws Exception {
        mockMvc.perform(get("/api/sea/export").accept(MediaType.APPLICATION_JSON).with(as("sea:export")))
                .andExpect(status().isOk());
        verify(seaExportService).writeExport(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.isNull());
    }

    @Test
    void seaExport_withoutAnyCode_401() throws Exception {
        mockMvc.perform(get("/api/sea/export").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(seaExportService);
    }

    @Test
    void approvalList_withoutView_403() throws Exception {
        mockMvc.perform(get("/api/approval/list").accept(MediaType.APPLICATION_JSON).with(as("task:view")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(approvalService);
    }

    @Test
    void approvalList_withView_200() throws Exception {
        org.mockito.Mockito.when(approvalService.page(org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt(),
                        any(), any(), any(), any(), any()))
                .thenReturn(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>());
        try (org.mockito.MockedStatic<com.aigicrm.security.SecurityUtils> ms =
                     org.mockito.Mockito.mockStatic(com.aigicrm.security.SecurityUtils.class)) {
            ms.when(com.aigicrm.security.SecurityUtils::getCurrentUserId).thenReturn(1L);
            mockMvc.perform(get("/api/approval/list").accept(MediaType.APPLICATION_JSON).with(as("approval:view")))
                    .andExpect(status().isOk());
        }
        verify(approvalService).page(org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt(),
                any(), any(), any(), any(), any());
    }

    @Test
    void incentiveCategories_withoutView_403() throws Exception {
        // 【INCENTIVE-SECOND-GATE-DELTA-20261216】拿「激励类别管理」当那个「不是查看」的码: 类别树是录记录时要选的, 只认 incentive:view
        mockMvc.perform(get("/api/incentive/categories").accept(MediaType.APPLICATION_JSON).with(as("incentive:category:manage")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(incentiveService);
    }

    @Test
    void incentiveCategories_withView_200() throws Exception {
        org.mockito.Mockito.when(incentiveService.getCategoryTree()).thenReturn(java.util.Collections.emptyList());
        mockMvc.perform(get("/api/incentive/categories").accept(MediaType.APPLICATION_JSON).with(as("incentive:view")))
                .andExpect(status().isOk());
        verify(incentiveService).getCategoryTree();
    }

    @Test
    void seaList_withoutView_403() throws Exception {
        mockMvc.perform(get("/api/sea/list").accept(MediaType.APPLICATION_JSON).with(as("sea:claim")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(seaService);
    }

    @Test
    void seaList_withView_200() throws Exception {
        org.mockito.Mockito.when(seaService.page(org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt(),
                        any(), any(), any(), any(), any(), any()))
                .thenReturn(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>());
        mockMvc.perform(get("/api/sea/list").accept(MediaType.APPLICATION_JSON).with(as("sea:view")))
                .andExpect(status().isOk());
        verify(seaService).page(org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt(),
                any(), any(), any(), any(), any(), any());
    }

    @Test
    void reminderList_withoutView_403() throws Exception {
        mockMvc.perform(get("/api/reminder/list").accept(MediaType.APPLICATION_JSON).with(as("task:view")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(reminderService);
    }

    @Test
    void reminderList_withView_200() throws Exception {
        org.mockito.Mockito.when(reminderService.page(org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt(),
                        any(), any(), any(), any(), any(), any()))
                .thenReturn(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>());
        mockMvc.perform(get("/api/reminder/list").accept(MediaType.APPLICATION_JSON).with(as("reminder:view")))
                .andExpect(status().isOk());
        verify(reminderService).page(org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt(),
                any(), any(), any(), any(), any(), any());
    }

    @Test
    void menuTree_withoutMenuView_403() throws Exception {
        mockMvc.perform(get("/api/system/menus/tree").accept(MediaType.APPLICATION_JSON).with(as("system:config:view")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(sysMenuService);
    }

    @Test
    void menuTree_withMenuView_200() throws Exception {
        org.mockito.Mockito.when(sysMenuService.tree()).thenReturn(java.util.Collections.emptyList());
        mockMvc.perform(get("/api/system/menus/tree").accept(MediaType.APPLICATION_JSON).with(as("system:menu:view")))
                .andExpect(status().isOk());
        verify(sysMenuService).tree();
    }

    // ==================== 矩阵 I: 法布施统计(2026-11-15 一期) ====================

    @Test
    void fabushiTeamStats_unauthenticated_401() throws Exception {
        mockMvc.perform(get("/api/fabushi/stats/team").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(fabushiStatsService);
    }

    /** 负例: 持入口码 fabushi:view 不能过团队统计门(独立码, 无越权)。 */
    @Test
    void fabushiTeamStats_withEntryCodeOnly_403() throws Exception {
        mockMvc.perform(get("/api/fabushi/stats/team").accept(MediaType.APPLICATION_JSON).with(as("fabushi:view")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(fabushiStatsService);
    }

    @Test
    void fabushiTeamStats_withStatsView_200() throws Exception {
        org.mockito.Mockito.when(fabushiStatsService.team()).thenReturn(java.util.Collections.emptyMap());
        mockMvc.perform(get("/api/fabushi/stats/team").accept(MediaType.APPLICATION_JSON).with(as("fabushi:stats:view")))
                .andExpect(status().isOk());
        verify(fabushiStatsService).team();
    }

    @Test
    void fabushiPersonalStats_withEntryCode_200() throws Exception {
        org.mockito.Mockito.when(fabushiStatsService.personal()).thenReturn(java.util.Collections.emptyMap());
        mockMvc.perform(get("/api/fabushi/stats/personal").accept(MediaType.APPLICATION_JSON).with(as("fabushi:view")))
                .andExpect(status().isOk());
        verify(fabushiStatsService).personal();
    }

    // ==================== 矩阵 J: 法布施书目/内容(2026-11-15 一期卡2) ====================

    /** 负例: 提交书目必须 fabushi:create——只持 view 不能发(防"能看不能发"越权)。 */
    @Test
    void fabushiBookSubmit_withViewOnly_403() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/fabushi/books").accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"x\"}")
                        .with(as("fabushi:view")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(fabushiBookService);
    }

    @Test
    void fabushiBookSubmit_withCreate_200() throws Exception {
        org.mockito.Mockito.when(fabushiBookService.submitData(any()))
                .thenReturn(java.util.Collections.emptyMap());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/fabushi/books").accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"x\"}")
                        .with(as("fabushi:create")))
                .andExpect(status().isOk());
        verify(fabushiBookService).submitData(any());
    }

    /** 负例: 审核是 book:manage 专用——持 create 不能审(发布/治理分权)。 */
    @Test
    void fabushiBookApprove_withCreateOnly_403() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/fabushi/books/1/approve").accept(MediaType.APPLICATION_JSON)
                        .with(as("fabushi:create")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(fabushiBookService);
    }

    @Test
    void fabushiBookApprove_withManage_200() throws Exception {
        org.mockito.Mockito.doNothing().when(fabushiBookService).approve(1L);
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/fabushi/books/1/approve").accept(MediaType.APPLICATION_JSON)
                        .with(as("fabushi:book:manage")))
                .andExpect(status().isOk());
        verify(fabushiBookService).approve(1L);
    }

    /** 负例: 内容下架是治理码——发布者本人也不能下架(治理与创作分权, 需求 A4)。 */
    @Test
    void fabushiPostOffline_withCreateOnly_403() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/fabushi/posts/1/offline").accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"x\"}")
                        .with(as("fabushi:create")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(fabushiPostService);
    }

    @Test
    void fabushiPostOffline_withContentManage_200() throws Exception {
        org.mockito.Mockito.doNothing().when(fabushiPostService).offline(org.mockito.ArgumentMatchers.eq(1L), any());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/fabushi/posts/1/offline").accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"x\"}")
                        .with(as("fabushi:content:manage")))
                .andExpect(status().isOk());
        verify(fabushiPostService).offline(org.mockito.ArgumentMatchers.eq(1L), any());
    }

    /** 已读标记=浏览行为, view 码即可(POST 但非创作)。 */
    @Test
    void fabushiMarkRead_withView_200() throws Exception {
        org.mockito.Mockito.doNothing().when(fabushiPostService)
                .markRead(org.mockito.ArgumentMatchers.eq(1L), any());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/fabushi/reads/mark").accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"postId\":1}")
                        .with(as("fabushi:view")))
                .andExpect(status().isOk());
        verify(fabushiPostService).markRead(org.mockito.ArgumentMatchers.eq(1L), any());
    }

    // ==================== 矩阵 J-2: 删评论 / 删复诵——发布权限或内容管理权限（FABUSHI-DELTA-20261212 C10） ====================
    // 「能删别人的」交给服务层的 manageAllowed 去判; 这里只看门: 两个码各占其一就放行, 并把「有没有管理权」如实交给服务。

    private static final String REMOVE_COMMENT = "/api/fabushi/posts/1/comments/2";
    private static final String REMOVE_RECITATION = "/api/fabushi/posts/1/recitations/2";

    @Test
    void fabushiRemoveComment_withCreateOnly_200() throws Exception {
        org.mockito.Mockito.when(fabushiCommentService.removeData(org.mockito.ArgumentMatchers.eq(1L),
                        org.mockito.ArgumentMatchers.eq(2L), org.mockito.ArgumentMatchers.anyBoolean()))
                .thenReturn(java.util.Collections.emptyMap());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete(REMOVE_COMMENT).with(csrf()).with(as("fabushi:create")))
                .andExpect(status().isOk());
        verify(fabushiCommentService).removeData(org.mockito.ArgumentMatchers.eq(1L), org.mockito.ArgumentMatchers.eq(2L),
                org.mockito.ArgumentMatchers.eq(false));
    }

    @Test
    void fabushiRemoveComment_withContentManage_200() throws Exception {
        org.mockito.Mockito.when(fabushiCommentService.removeData(org.mockito.ArgumentMatchers.eq(1L),
                        org.mockito.ArgumentMatchers.eq(2L), org.mockito.ArgumentMatchers.anyBoolean()))
                .thenReturn(java.util.Collections.emptyMap());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete(REMOVE_COMMENT).with(csrf()).with(as("fabushi:content:manage")))
                .andExpect(status().isOk());
        verify(fabushiCommentService).removeData(org.mockito.ArgumentMatchers.eq(1L), org.mockito.ArgumentMatchers.eq(2L),
                org.mockito.ArgumentMatchers.eq(true));
    }

    @Test
    void fabushiRemoveComment_withViewOnly_403() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete(REMOVE_COMMENT).with(csrf()).with(as("fabushi:view")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(fabushiCommentService);
    }

    /** 这一条是先红后绿的落点: 改之前只有发布权限能过门, 持内容管理权限的人删复诵是 403。 */
    @Test
    void fabushiRemoveRecitation_withContentManageOnly_200() throws Exception {
        org.mockito.Mockito.when(fabushiRecitationService.removeData(org.mockito.ArgumentMatchers.eq(1L),
                        org.mockito.ArgumentMatchers.eq(2L), org.mockito.ArgumentMatchers.anyBoolean()))
                .thenReturn(java.util.Collections.emptyMap());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete(REMOVE_RECITATION).with(csrf()).with(as("fabushi:content:manage")))
                .andExpect(status().isOk());
        verify(fabushiRecitationService).removeData(org.mockito.ArgumentMatchers.eq(1L), org.mockito.ArgumentMatchers.eq(2L),
                org.mockito.ArgumentMatchers.eq(true));
    }

    @Test
    void fabushiRemoveRecitation_withViewOnly_403() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete(REMOVE_RECITATION).with(csrf()).with(as("fabushi:view")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(fabushiRecitationService);
    }

    // ==================== 矩阵 K: 导出——明细页签按字段码裁剪 + 导出留痕（EXPORT-FIELD-SCOPE-DELTA-20261208） ====================
    // 字段码在真实安全上下文里求值, 再把文件读回来看页签。有客户导出码但缺字段码的账号, 响应 200 且文件里没有对应的明细页签。
    // 缺导出码的账号响应 403, 不触达装配, 也不留痕。被裁掉的明细不查库这一点, 由装配侧的单测来钉。

    private static com.aigicrm.module.customer.dto.CustomerExportDetailRows exportDetail(boolean contacts,
                                                                                         boolean finance) {
        com.aigicrm.module.customer.dto.CustomerExportDetailRows d =
                new com.aigicrm.module.customer.dto.CustomerExportDetailRows();
        d.setIncludeContacts(contacts);
        d.setIncludeFinance(finance);
        return d;
    }

    /** 明细装配的替身按传入的开关回明细对象(模拟真实装配: 标记 = 开关); 主表为空。 */
    private void stubCustomerExport() {
        org.mockito.Mockito.when(customerDetailExportService.buildRows(any(),
                        org.mockito.ArgumentMatchers.anyBoolean(), org.mockito.ArgumentMatchers.anyBoolean()))
                .thenAnswer(inv -> exportDetail(inv.getArgument(1), inv.getArgument(2)));
        org.mockito.Mockito.when(customerService.exportList(any())).thenReturn(new java.util.ArrayList<>());
    }

    private static List<String> exportedSheetNames(org.springframework.test.web.servlet.MvcResult result) throws Exception {
        byte[] workbook = result.getResponse().getContentAsByteArray();
        try (cn.idev.excel.ExcelReader reader = cn.idev.excel.FastExcel
                .read(new java.io.ByteArrayInputStream(workbook)).build()) {
            return reader.excelExecutor().sheetList().stream()
                    .map(cn.idev.excel.read.metadata.ReadSheet::getSheetName).toList();
        }
    }

    private static final String FINANCE_TRIMMED = "页签已按权限裁剪（不含：开票记录、回款记录、阶段金额）";
    private static final String CONTACT_TRIMMED = "页签已按权限裁剪（不含：联系人）";

    @Test
    void customerExport_withoutFinanceView_200AndNoFinanceSheets() throws Exception {
        stubCustomerExport();

        org.springframework.test.web.servlet.MvcResult result = mockMvc
                .perform(get("/api/customer/export").param("keyword", "甲").with(as("customer:export", "contact:view")))
                .andExpect(status().isOk()).andReturn();

        verify(customerDetailExportService).buildRows(any(), org.mockito.ArgumentMatchers.eq(true),
                org.mockito.ArgumentMatchers.eq(false));
        assertEquals(List.of("客户列表", "联系人"), exportedSheetNames(result), "缺 finance:view: 文件里不生成财务类页签");
        verify(exportAuditService).recordExport(org.mockito.ArgumentMatchers.eq("客户"),
                org.mockito.ArgumentMatchers.eq("客户导出"), org.mockito.ArgumentMatchers.eq(List.of("keyword")),
                any(), org.mockito.ArgumentMatchers.eq(FINANCE_TRIMMED));
    }

    @Test
    void customerExport_withoutContactView_200AndNoContactSheet() throws Exception {
        stubCustomerExport();

        org.springframework.test.web.servlet.MvcResult result = mockMvc
                .perform(get("/api/customer/export").with(as("customer:export", "finance:view")))
                .andExpect(status().isOk()).andReturn();

        verify(customerDetailExportService).buildRows(any(), org.mockito.ArgumentMatchers.eq(false),
                org.mockito.ArgumentMatchers.eq(true));
        assertEquals(List.of("客户列表", "开票记录", "回款记录", "阶段金额"), exportedSheetNames(result),
                "缺 contact:view: 文件里不生成联系人页签, 财务类页签序号顺排前移");
        verify(exportAuditService).recordExport(org.mockito.ArgumentMatchers.eq("客户"),
                org.mockito.ArgumentMatchers.eq("客户导出"),
                org.mockito.ArgumentMatchers.argThat(java.util.Collection::isEmpty),
                any(), org.mockito.ArgumentMatchers.eq(CONTACT_TRIMMED));
    }

    @Test
    void customerExport_withAllCodes_keepsFiveSheetsAndLogsUntrimmed() throws Exception {
        stubCustomerExport();

        org.springframework.test.web.servlet.MvcResult result = mockMvc
                .perform(get("/api/customer/export").with(as("customer:export", "contact:view", "finance:view")))
                .andExpect(status().isOk()).andReturn();

        assertEquals(List.of("客户列表", "联系人", "开票记录", "回款记录", "阶段金额"), exportedSheetNames(result),
                "权限齐全: 与裁剪前逐页签一致");
        verify(exportAuditService).recordExport(org.mockito.ArgumentMatchers.eq("客户"),
                org.mockito.ArgumentMatchers.eq("客户导出"),
                org.mockito.ArgumentMatchers.argThat(java.util.Collection::isEmpty),
                any(), org.mockito.ArgumentMatchers.isNull());
    }

    @Test
    void customerExport_withoutExportCode_403NotReachedNotLogged() throws Exception {
        // 能看客户、两个字段码都有, 但没有导出码 → 403; 装配与留痕都不触达
        mockMvc.perform(get("/api/customer/export").with(as("customer:view", "contact:view", "finance:view")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(customerDetailExportService, exportAuditService, customerService);
    }

    @Test
    void fabushiStatsExport_withExportCode_200AndLogsRankingRows() throws Exception {
        org.mockito.Mockito.when(fabushiDashboardService.dashboard("week")).thenReturn(java.util.Map.<String, Object>of(
                "ranking", java.util.List.of(java.util.Map.of("userName", "甲"), java.util.Map.of("userName", "乙")),
                "bookRanking", java.util.List.of(java.util.Map.of("title", "书")),
                "categoryReads", java.util.List.of()));

        mockMvc.perform(get("/api/fabushi/stats/export").with(as("fabushi:stats:export"))).andExpect(status().isOk());

        org.mockito.ArgumentCaptor<com.aigicrm.common.engine.ExportAuditService.RowCounts> counts =
                org.mockito.ArgumentCaptor.forClass(com.aigicrm.common.engine.ExportAuditService.RowCounts.class);
        verify(exportAuditService).recordExport(org.mockito.ArgumentMatchers.eq("系统"),
                org.mockito.ArgumentMatchers.eq("法布施统计导出"), org.mockito.ArgumentMatchers.eq(List.of("period")),
                counts.capture());
        assertEquals(Map.of("成员榜", 2, "书目阅读榜", 1, "阅读类别分布", 0), counts.getValue().asMap());
    }

    @Test
    void fabushiMonthlyExport_withExportCode_200AndLogsBlockRows() throws Exception {
        org.mockito.Mockito.when(fabushiDashboardService.monthly("2026-11")).thenReturn(java.util.Map.<String, Object>of(
                "month", "2026-11",
                "deptProgress", java.util.List.of(java.util.Map.of("deptName", "甲部门")),
                "ranking", java.util.List.of(java.util.Map.of("userName", "甲"), java.util.Map.of("userName", "乙")),
                "bookRanking", java.util.List.of(),
                "categoryReads", java.util.List.of(java.util.Map.of("categoryName", "类别"))));

        mockMvc.perform(get("/api/fabushi/stats/monthly/export").param("month", "2026-11")
                .with(as("fabushi:stats:export"))).andExpect(status().isOk());

        org.mockito.ArgumentCaptor<com.aigicrm.common.engine.ExportAuditService.RowCounts> counts =
                org.mockito.ArgumentCaptor.forClass(com.aigicrm.common.engine.ExportAuditService.RowCounts.class);
        verify(exportAuditService).recordExport(org.mockito.ArgumentMatchers.eq("系统"),
                org.mockito.ArgumentMatchers.eq("法布施月报导出"), org.mockito.ArgumentMatchers.eq(List.of("month")),
                counts.capture());
        assertEquals(Map.of("部门进度", 1, "活跃榜", 2, "书目阅读榜", 0, "阅读类别分布", 1), counts.getValue().asMap());
    }

    @Test
    void fabushiStatsExport_withoutExportCode_403NotLogged() throws Exception {
        mockMvc.perform(get("/api/fabushi/stats/export").with(as("fabushi:stats:view"))).andExpect(status().isForbidden());
        verifyNoInteractions(exportAuditService, fabushiDashboardService);
    }
}
