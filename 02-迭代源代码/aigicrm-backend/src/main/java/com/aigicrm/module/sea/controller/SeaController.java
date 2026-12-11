package com.aigicrm.module.sea.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.aigicrm.common.Result;
import com.aigicrm.module.customer.dto.CustomerImportResult;
import com.aigicrm.module.sea.dto.SeaConfigRequest;
import com.aigicrm.module.sea.dto.SeaConfigResponse;
import com.aigicrm.module.sea.dto.SeaPoolResponse;
import com.aigicrm.module.sea.service.SeaClaimRecordService;
import com.aigicrm.module.sea.service.SeaConfigService;
import com.aigicrm.module.sea.service.SeaExportService;
import com.aigicrm.module.sea.service.SeaFacade;
import com.aigicrm.module.sea.service.SeaService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.*;

@RestController
@RequestMapping("/api/sea")
@RequiredArgsConstructor
public class SeaController {

    /** 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210】碰实体的五处（公海列表的记录、池配置的两个列表、池配置的新建 / 编辑）经这个门面转换；其余照旧直接问服务 */
    private final SeaFacade seaFacade;
    private final SeaService seaService;
    private final SeaConfigService seaConfigService;
    /** 【2026-12-09 分层收口】捞取记录的查询与统计原在控制器里直接查 Mapper，已原样搬进这个服务 */
    private final SeaClaimRecordService seaClaimRecordService;
    private final SeaExportService seaExportService;

    // ===== 公海池列表 =====

    // 【死码清理 2026-11-08】officeId 参数已删：service 函数体从未使用，PC/MP/scripts 全库无调用方传它。
    @PreAuthorize("hasAuthority('sea:view')")
    @GetMapping("/list")
    public Result<IPage<SeaPoolResponse>> page(
            @RequestParam(defaultValue = "1") int current,
            @RequestParam(defaultValue = "15") int size,
            @RequestParam(required = false) String industry,
            @RequestParam(required = false) Long deptId,
            @RequestParam(required = false) String enterReason,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long poolId,
            @RequestParam(required = false) String status) {
        return Result.ok(seaFacade.page(
                new SeaFacade.PageQuery(current, size, industry, enterReason, keyword, poolId, deptId, status)));
    }

    @PreAuthorize("hasAuthority('sea:view')")
    @GetMapping("/statistics")
    public Result<Map<String, Long>> statistics() {
        return Result.ok(seaService.statistics());
    }

    /** 删除公海池客户（仅待捞取状态可删，逻辑删客户+删公海记录） */
    @PreAuthorize("hasAuthority('sea:view')")
    @DeleteMapping("/pool/{id}")
    // 【2026-08-10 池级权限】sea:view 仅作公海入口门禁；池级删除权限在 SeaService.deletePool 内判定(admin 恒有)
    public Result<Void> deletePool(@PathVariable Long id) {
        seaService.deletePool(id);
        return Result.ok();
    }

    /** 公海池批量导入（模板同客户导入，导入即新建客户并直接入公海） */
    @PostMapping("/import")
    // 【权限修复 2026-08-09】统一导入权限码为 sea:import（0805 新增码），废弃旧的 sea:pool:import 双轨
    @PreAuthorize("hasAuthority('sea:import')")
    public Result<CustomerImportResult> importToSea(@RequestParam("file") MultipartFile file) {
        // 【六层验收 2026-11-08】空body 500 修复：非 multipart/缺 file part 由 GlobalExceptionHandler
        // 统一回 400(MultipartException/MissingServletRequestPartException)；空文件仍由下方 ImportGuard 拦截
        // 【BS-D 2026-09-19】导入资源上限统一收口(非空/扩展名/大小 5MB)
        com.aigicrm.common.util.ImportGuard.checkFile(file);
        return Result.ok(seaService.importToSea(file));
    }

    // ===== 公海列表导出（SEA-EXPORT-DELTA-20261201）=====

    /** 公海列表导出：主表「公海列表」11 列公海视角 + 明细 4 页签（联系人/开票记录/回款记录/阶段金额，
     *  列头与客户导出同一 Row 模型）。参数=列表同款筛选，所见即所得；数据范围=可见公海池。 */
    @PreAuthorize("hasAuthority('sea:export')")
    @GetMapping("/export")
    public void export(
            @RequestParam(required = false) String industry,
            @RequestParam(required = false) String enterReason,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long poolId,
            @RequestParam(required = false) Long deptId,
            @RequestParam(required = false) String status,
            jakarta.servlet.http.HttpServletResponse response) throws java.io.IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment;filename=" +
                java.net.URLEncoder.encode("公海客户导出.xlsx", StandardCharsets.UTF_8));
        seaExportService.writeExport(response.getOutputStream(), industry, enterReason, keyword, poolId, deptId, status);
    }

    // ===== 公海池配置 =====

    @PreAuthorize("hasAuthority('sea:config:view')")
    @GetMapping("/configs")
    public Result<List<SeaConfigResponse>> listConfigs() {
        return Result.ok(seaFacade.listConfigs());
    }

    /** 当前用户可见的公海池(公海池页面选择器/列表用)
     *  【修复 2026-08-10】sea:config:view → sea:view——此接口是公海页(销售员用)的池选择器,
     *  非配置管理; 原 sea:config:view 门槛使销售员(无配置权限)公海页池下拉 403/空 */
    @PreAuthorize("hasAuthority('sea:view')")
    @GetMapping("/configs/visible")
    public Result<List<SeaConfigResponse>> listVisibleConfigs() {
        return Result.ok(seaFacade.listVisibleConfigs());
    }

    /** 组织机构树(部门+人员可选,办事处/总部灰显),供"可见部门/人员"树选择器。
     *  【修复 2026-08-09 B3】仅公海配置编辑者可用——返回全组织+全人员,原 sea:view 会泄露给普通销售员 */
    @PreAuthorize("hasAuthority('sea:config:view')")
    @GetMapping("/org-tree")
    public Result<List<Map<String, Object>>> orgTree() {
        return Result.ok(seaConfigService.buildOrgTree());
    }

    @PreAuthorize("hasAuthority('sea:config:edit')")
    @PostMapping("/configs")
    public Result<Void> createConfig(@RequestBody SeaConfigRequest config) {
        seaFacade.createConfig(config);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('sea:config:edit')")
    @PutMapping("/configs/{id}")
    public Result<Void> updateConfig(@PathVariable Long id, @RequestBody SeaConfigRequest config) {
        // 【六层验收 2026-11-08】空body 500 修复的那道校验（「公海池名称不能为空」）原样搬进了 SeaFacade.updateConfig
        seaFacade.updateConfig(id, config);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('sea:config:edit')")
    @DeleteMapping("/configs/{id}")
    public Result<Void> deleteConfig(@PathVariable Long id) {
        seaConfigService.delete(id);
        return Result.ok();
    }

    // ===== 捞取记录 =====

    @PreAuthorize("hasAuthority('sea:view')")
    @GetMapping("/claim-records")
    public Result<Map<String, Object>> claimRecords(
            @RequestParam(defaultValue = "1") int current,
            @RequestParam(defaultValue = "15") int size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String dateFrom,
            @RequestParam(required = false) String dateTo,
            @RequestParam(required = false) String keyword) {
        return Result.ok(seaClaimRecordService.claimRecords(current, size, status, dateFrom, dateTo, keyword));
    }
}
