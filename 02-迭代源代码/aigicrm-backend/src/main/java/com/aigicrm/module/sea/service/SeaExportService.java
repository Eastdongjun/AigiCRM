package com.aigicrm.module.sea.service;

import com.aigicrm.common.engine.ExportAuditService;
import com.aigicrm.module.customer.dto.CustomerExportDetailRows;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.customer.mapper.BizCustomerMapper;
import com.aigicrm.module.customer.service.CustomerDetailExportService;
import com.aigicrm.module.customer.service.FieldPermissionService;
import com.aigicrm.module.sea.dto.SeaPoolExportRow;
import com.aigicrm.module.sea.entity.BizSeaPool;
import com.aigicrm.module.system.entity.SysDept;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.OutputStream;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** 【SEA-EXPORT-DELTA-20261201】公海列表导出装配（2026-12-01 用户拍板：方案 A + sheet 页）。
 *  <p>主表「公海列表」11 列公海视角 + 明细 4 页签复用客户导出装配
 *  （{@link CustomerDetailExportService#buildRows}，分批 IN + 10 万行熔断）。
 *  数据范围与筛选由 {@link SeaService#exportList} 保证（与列表同口径）；
 *  池状态中文化走数据字典 sea_pool_status（缺码/null 原样透出，R4 口径）；
 *  入池天数=导出当日−进入日期；入池原因库里已是中文原样导出。</p> */
@Service
@RequiredArgsConstructor
public class SeaExportService {

    /** 字典码: 公海池状态(种子见 sql/migration-sys-dict-sea-pool-status-20261201.sql) */
    public static final String DICT_SEA_POOL_STATUS = "sea_pool_status";

    private final SeaService seaService;
    private final CustomerDetailExportService customerDetailExportService;
    private final com.aigicrm.module.system.service.SysDictService dictService;
    private final BizCustomerMapper customerMapper;
    private final SysDeptMapper deptMapper;
    /** 【EXPORT-FIELD-SCOPE-DELTA-20261208】导出留痕(操作日志) */
    private final ExportAuditService exportAuditService;

    public void writeExport(OutputStream out, String industry, String enterReason, String keyword,
                            Long poolId, Long deptId, String status) {
        List<BizSeaPool> pools = seaService.exportList(industry, enterReason, keyword, poolId, deptId, status);

        List<Long> customerIds = pools.stream()
                .map(BizSeaPool::getCustomerId)
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        Map<Long, BizCustomer> customers = customerIds.isEmpty() ? Map.of()
                : customerMapper.selectBatchIds(customerIds).stream()
                        .collect(Collectors.toMap(BizCustomer::getId, c -> c, (a, b) -> a));
        Map<String, String> statusLabels = dictService.labelMapByCode(DICT_SEA_POOL_STATUS);
        LocalDate today = LocalDate.now();

        List<SeaPoolExportRow> rows = new ArrayList<>(pools.size());
        for (BizSeaPool sp : pools) {
            SeaPoolExportRow r = new SeaPoolExportRow();
            r.setCustomerCode(sp.getCustomerCode());
            r.setCustomerName(sp.getCustomerName());
            r.setIndustry(sp.getIndustry());
            r.setPoolName(sp.getPoolName());
            BizCustomer c = sp.getCustomerId() == null ? null : customers.get(sp.getCustomerId());
            if (c != null) {
                r.setOfficeName(deptName(c.getOfficeId()));
                r.setRegionName(deptName(c.getRegionId()));
            }
            r.setOriginalOwnerName(sp.getOriginalOwnerName());
            LocalDate enter = sp.getEnterDate() == null ? null : sp.getEnterDate().toLocalDate();
            r.setEnterDate(enter);
            r.setDaysInSea(enter == null ? null : (int) ChronoUnit.DAYS.between(enter, today));
            r.setEnterReason(sp.getEnterReason());
            // 【客户导出中文化同款】字典缺码/null 原样透出, 不可用 Map.of 直接 getOrDefault(其拒 null 键)
            r.setStatus(labelOf(statusLabels, sp.getStatus()));
            rows.add(r);
        }

        List<BizCustomer> detailCustomers = customerIds.isEmpty() ? List.of()
                : customerIds.stream().map(customers::get).filter(Objects::nonNull).collect(Collectors.toList());
        // 【EXPORT-FIELD-SCOPE-DELTA-20261208】明细页签按字段码裁剪(与客户导出同一口径): 有 contact:view
        // 才带联系人, 有 finance:view 才带开票/回款/阶段金额; 缺码的明细不查库、不生成页签。
        boolean includeContacts = FieldPermissionService.canExportContacts();
        boolean includeFinance = FieldPermissionService.canExportFinance();
        CustomerExportDetailRows detail = customerDetailExportService.buildRows(detailCustomers, includeContacts,
                includeFinance);
        SeaExportWorkbook.write(out, rows, detail);
        // 【EXPORT-FIELD-SCOPE-DELTA-20261208】导出留痕: 导出是查询请求, LogAspect 不记, 文件写出成功后补一条
        ExportAuditService.RowCounts counts = new ExportAuditService.RowCounts().add("公海列表", rows.size());
        ExportAuditService.addDetailSheetCounts(counts, detail);
        exportAuditService.recordExport(ExportAuditService.MODULE_CUSTOMER, "公海导出",
                ExportAuditService.queryParameterNames(), counts,
                ExportAuditService.trimmedNote(detail.excludedSheets()));
    }

    private String deptName(Long deptId) {
        if (deptId == null) {
            return null;
        }
        SysDept dept = deptMapper.selectById(deptId);
        return dept == null ? null : dept.getDeptName();
    }

    private static String labelOf(Map<String, String> labels, String code) {
        if (code == null) {
            return null;
        }
        return labels.getOrDefault(code, code);
    }
}
