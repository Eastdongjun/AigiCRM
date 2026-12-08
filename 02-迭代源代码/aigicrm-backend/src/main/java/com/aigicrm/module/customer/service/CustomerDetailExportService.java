package com.aigicrm.module.customer.service;

import com.aigicrm.module.customer.dto.CustomerContactExportRow;
import com.aigicrm.module.customer.dto.CustomerExportDetailRows;
import com.aigicrm.module.customer.dto.CustomerInvoiceExportRow;
import com.aigicrm.module.customer.dto.CustomerPaymentExportRow;
import com.aigicrm.module.customer.dto.CustomerStageAmountExportRow;
import com.aigicrm.module.customer.entity.BizContact;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.customer.entity.BizCustomerStageAmount;
import com.aigicrm.module.customer.entity.BizInvoice;
import com.aigicrm.module.customer.entity.BizPayment;
import com.aigicrm.module.customer.mapper.BizContactMapper;
import com.aigicrm.module.customer.mapper.BizCustomerStageAmountMapper;
import com.aigicrm.module.customer.mapper.BizInvoiceMapper;
import com.aigicrm.module.customer.mapper.BizPaymentMapper;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 【客户导出变更单 2026-12-01】客户导出多 sheet 打包(Q1)——联系人/开票/回款/阶段金额明细装配。
 *  <p>口径：明细客户集合=同一 filter 的主表结果（严格子集，由调用方传主表行保证）；
 *  软删由 @TableLogic 过滤；作废的开票/回款一并导出含作废原因（Q3=导出，对账流水完整）；
 *  customerId 分批 IN（每批 {@link #ID_BATCH_SIZE}）防 SQL 超长；单表熔断 {@link #SHEET_ROW_CAP}
 *  行截断 + WARN（Q4），不抛错。</p> */
@Service
@RequiredArgsConstructor
public class CustomerDetailExportService {

    /** 单 sheet 行数熔断值(Q4 2026-12-01 用户拍板): 超出截断并 WARN */
    static final int SHEET_ROW_CAP = 100_000;
    /** customerId 分批 IN 每批数量, 防 SQL IN 列表超长 */
    static final int ID_BATCH_SIZE = 500;

    private static final Logger log = LoggerFactory.getLogger(CustomerDetailExportService.class);

    private final BizContactMapper contactMapper;
    private final BizInvoiceMapper invoiceMapper;
    private final BizPaymentMapper paymentMapper;
    private final BizCustomerStageAmountMapper stageAmountMapper;
    private final SysUserMapper userMapper;
    /** 【客户导出中文化 2026-12-01】状态列标签单一源=数据字典(sys_dict, 管理员改完立即生效) */
    private final com.aigicrm.module.system.service.SysDictService dictService;

    /** 字典码: 客户开发状态 / 保护状态 / 台账状态(种子见 sql/migration-sys-dict-status-seed-20261201.sql);
     *  台账来源(补种见 sql/migration-sys-dict-status-seed2-20261201.sql) */
    public static final String DICT_CUSTOMER_STATUS = "customer_status";
    public static final String DICT_PROTECTION_STATUS = "protection_status";
    public static final String DICT_FINANCE_STATUS = "finance_status";
    public static final String DICT_LEDGER_SOURCE = "ledger_source";

    /** 【EXPORT-FIELD-SCOPE-DELTA-20261208】装配工作簿的明细行。入参=主表导出行（已过数据范围），明细客户集合与之严格一致。
     *  <p>两个开关由调用方按字段码显式传入（{@link FieldPermissionService#canExportContacts} /
     *  {@link FieldPermissionService#canExportFinance}）：为假时该类明细不查库，结果里的标记也为假，
     *  写出时不生成页签。旧的无开关签名已删除，靠编译器保证没有调用方漏传。</p> */
    public CustomerExportDetailRows buildRows(List<BizCustomer> customers, boolean includeContacts,
                                              boolean includeFinance) {
        CustomerExportDetailRows out = new CustomerExportDetailRows();
        out.setIncludeContacts(includeContacts);
        out.setIncludeFinance(includeFinance);
        if (customers == null || customers.isEmpty()) {
            return out;
        }
        Map<Long, BizCustomer> byId = new LinkedHashMap<>();
        for (BizCustomer c : customers) {
            if (c.getId() != null) {
                byId.putIfAbsent(c.getId(), c);
            }
        }
        if (byId.isEmpty()) {
            return out;
        }
        List<Long> ids = new ArrayList<>(byId.keySet());
        ids.sort(Long::compareTo);

        if (includeContacts) {
            List<BizContact> contacts = fetchCapped(ids, "联系人",
                    chunk -> contactMapper.selectList(new LambdaQueryWrapper<BizContact>()
                            .in(BizContact::getCustomerId, chunk)));
            out.getContacts().addAll(toContactRows(contacts, byId));
        }
        if (includeFinance) {
            List<BizInvoice> invoices = fetchCapped(ids, "开票记录",
                    chunk -> invoiceMapper.selectList(new LambdaQueryWrapper<BizInvoice>()
                            .in(BizInvoice::getCustomerId, chunk)));
            List<BizPayment> payments = fetchCapped(ids, "回款记录",
                    chunk -> paymentMapper.selectList(new LambdaQueryWrapper<BizPayment>()
                            .in(BizPayment::getCustomerId, chunk)));
            List<BizCustomerStageAmount> stageAmounts = fetchCapped(ids, "阶段金额",
                    chunk -> stageAmountMapper.selectList(new LambdaQueryWrapper<BizCustomerStageAmount>()
                            .in(BizCustomerStageAmount::getCustomerId, chunk)));
            Map<String, String> financeLabels = dictService.labelMapByCode(DICT_FINANCE_STATUS);
            out.getInvoices().addAll(toInvoiceRows(invoices, byId, financeLabels));
            out.getPayments().addAll(toPaymentRows(payments, byId, financeLabels));
            out.getStageAmounts().addAll(toStageRows(stageAmounts, byId));
        }
        return out;
    }

    /** 【客户导出中文化 2026-12-01】主表状态列经数据字典转中文(原对象就地改写, 行为导出前一步)。
     *  字典缺该码 → 原值透出; 管理员在数据字典页改标签立即生效。 */
    public void translateCustomers(List<BizCustomer> customers) {
        if (customers == null || customers.isEmpty()) {
            return;
        }
        Map<String, String> statusLabels = dictService.labelMapByCode(DICT_CUSTOMER_STATUS);
        Map<String, String> protectLabels = dictService.labelMapByCode(DICT_PROTECTION_STATUS);
        for (BizCustomer c : customers) {
            c.setStatus(labelOf(statusLabels, c.getStatus()));
            c.setProtectionStatus(labelOf(protectLabels, c.getProtectionStatus()));
        }
    }

    /** null 码保持 null; 字典缺码原样透出(不可用 Map.of 直接 getOrDefault——其拒 null 键) */
    private static String labelOf(Map<String, String> labels, String code) {
        if (code == null) {
            return null;
        }
        return labels.getOrDefault(code, code);
    }

    /** 分批 IN 查询 + 单表熔断。行数超 {@link #SHEET_ROW_CAP} 截断并 WARN（导出不抛错，保住主表可用性）。 */
    private <T> List<T> fetchCapped(List<Long> ids, String sheetLabel, Function<List<Long>, List<T>> query) {
        List<T> all = new ArrayList<>();
        for (int from = 0; from < ids.size(); from += ID_BATCH_SIZE) {
            all.addAll(query.apply(ids.subList(from, Math.min(from + ID_BATCH_SIZE, ids.size()))));
        }
        if (all.size() > SHEET_ROW_CAP) {
            log.warn("客户导出明细 sheet[{}] 命中 {} 行熔断, 截断至 {} 行(数据范围内明细超出导出上限)",
                    sheetLabel, all.size(), SHEET_ROW_CAP);
            return new ArrayList<>(all.subList(0, SHEET_ROW_CAP));
        }
        return all;
    }

    private List<CustomerContactExportRow> toContactRows(List<BizContact> list, Map<Long, BizCustomer> byId) {
        list.sort(Comparator.comparing(BizContact::getCustomerId, Comparator.nullsLast(Long::compareTo))
                .thenComparing(BizContact::getId, Comparator.nullsLast(Long::compareTo)));
        List<CustomerContactExportRow> rows = new ArrayList<>(list.size());
        for (BizContact e : list) {
            BizCustomer c = byId.get(e.getCustomerId());
            if (c == null) {
                continue; // 主表行已不可见(并发变更): 该客户明细不落单, 保证严格子集
            }
            CustomerContactExportRow r = new CustomerContactExportRow();
            r.setCustomerCode(c.getCustomerCode());
            r.setCustomerName(c.getCustomerName());
            r.setName(e.getName());
            r.setPosition(e.getPosition());
            r.setPhone(e.getPhone());
            r.setRemark(e.getRemark());
            rows.add(r);
        }
        return rows;
    }

    private List<CustomerInvoiceExportRow> toInvoiceRows(List<BizInvoice> list, Map<Long, BizCustomer> byId,
                                                         Map<String, String> financeLabels) {
        Map<Long, String> names = userRealNames(
                list.stream().map(BizInvoice::getCreatedBy).collect(Collectors.toList()));
        Map<String, String> sourceLabels = dictService.labelMapByCode(DICT_LEDGER_SOURCE);
        list.sort(Comparator.comparing(BizInvoice::getCustomerId, Comparator.nullsLast(Long::compareTo))
                .thenComparing(BizInvoice::getInvoiceDate, Comparator.nullsLast(java.time.LocalDate::compareTo))
                .thenComparing(BizInvoice::getId, Comparator.nullsLast(Long::compareTo)));
        List<CustomerInvoiceExportRow> rows = new ArrayList<>(list.size());
        for (BizInvoice e : list) {
            BizCustomer c = byId.get(e.getCustomerId());
            if (c == null) {
                continue;
            }
            CustomerInvoiceExportRow r = new CustomerInvoiceExportRow();
            r.setCustomerCode(c.getCustomerCode());
            r.setCustomerName(c.getCustomerName());
            r.setInvoiceDate(e.getInvoiceDate());
            r.setInvoiceNumber(e.getInvoiceNumber());
            r.setInvoiceType(e.getInvoiceType());
            r.setInvoiceCompany(e.getInvoiceCompany());
            r.setAmount(e.getAmount());
            // 【客户导出中文化 2026-12-01】台账状态出中文(标签来自数据字典, 缺码/null 原样透出)
            r.setStatus(labelOf(financeLabels, e.getStatus()));
            // 【客户导出中文化 2026-12-01 补种】来源列出中文(ledger_source 字典, 缺码/null 原样透出)
            r.setSource(labelOf(sourceLabels, e.getSource()));
            r.setCreatedByName(names.getOrDefault(e.getCreatedBy(), ""));
            r.setConfirmedAt(e.getConfirmedAt());
            r.setVoidedReason(e.getVoidedReason());
            rows.add(r);
        }
        return rows;
    }

    private List<CustomerPaymentExportRow> toPaymentRows(List<BizPayment> list, Map<Long, BizCustomer> byId,
                                                         Map<String, String> financeLabels) {
        Map<Long, String> names = userRealNames(
                list.stream().map(BizPayment::getCreatedBy).collect(Collectors.toList()));
        Map<String, String> sourceLabels = dictService.labelMapByCode(DICT_LEDGER_SOURCE);
        list.sort(Comparator.comparing(BizPayment::getCustomerId, Comparator.nullsLast(Long::compareTo))
                .thenComparing(BizPayment::getPaymentDate, Comparator.nullsLast(java.time.LocalDate::compareTo))
                .thenComparing(BizPayment::getId, Comparator.nullsLast(Long::compareTo)));
        List<CustomerPaymentExportRow> rows = new ArrayList<>(list.size());
        for (BizPayment e : list) {
            BizCustomer c = byId.get(e.getCustomerId());
            if (c == null) {
                continue;
            }
            CustomerPaymentExportRow r = new CustomerPaymentExportRow();
            r.setCustomerCode(c.getCustomerCode());
            r.setCustomerName(c.getCustomerName());
            r.setPaymentDate(e.getPaymentDate());
            r.setPaymentAmount(e.getPaymentAmount());
            r.setPaymentMethod(e.getPaymentMethod());
            // 【客户导出中文化 2026-12-01】台账状态出中文(标签来自数据字典, 缺码/null 原样透出)
            r.setStatus(labelOf(financeLabels, e.getStatus()));
            // 【客户导出中文化 2026-12-01 补种】来源列出中文(ledger_source 字典, 缺码/null 原样透出)
            r.setSource(labelOf(sourceLabels, e.getSource()));
            r.setCreatedByName(names.getOrDefault(e.getCreatedBy(), ""));
            r.setConfirmedAt(e.getConfirmedAt());
            r.setVoidedReason(e.getVoidedReason());
            r.setRemark(e.getRemark());
            rows.add(r);
        }
        return rows;
    }

    private List<CustomerStageAmountExportRow> toStageRows(List<BizCustomerStageAmount> list,
                                                           Map<Long, BizCustomer> byId) {
        list.sort(Comparator.comparing(BizCustomerStageAmount::getCustomerId, Comparator.nullsLast(Long::compareTo))
                .thenComparing(BizCustomerStageAmount::getId, Comparator.nullsLast(Long::compareTo)));
        List<CustomerStageAmountExportRow> rows = new ArrayList<>(list.size());
        for (BizCustomerStageAmount e : list) {
            BizCustomer c = byId.get(e.getCustomerId());
            if (c == null) {
                continue;
            }
            CustomerStageAmountExportRow r = new CustomerStageAmountExportRow();
            r.setCustomerCode(c.getCustomerCode());
            r.setCustomerName(c.getCustomerName());
            r.setPeriodYear(e.getPeriodYear());
            r.setPeriodType(e.getPeriodType());
            r.setPeriodLabel(periodLabelOf(e.getPeriodYear(), e.getPeriodType()));
            r.setInvoiceAmount(e.getInvoiceAmount());
            r.setPaymentAmount(e.getPaymentAmount());
            rows.add(r);
        }
        return rows;
    }

    /** 期间标签(与台账展示一致): H1=上半年 H2=下半年 FY=全年, 其余按实体注释原样兜底 */
    private String periodLabelOf(Integer year, String periodType) {
        if (year == null) {
            return "";
        }
        String p = periodType == null ? "" : periodType;
        return switch (p) {
            case "H1" -> year + "年上半年";
            case "H2" -> year + "年下半年";
            case "FY" -> year + "全年";
            default -> String.valueOf(year);
        };
    }

    /** 录入人姓名批量回填(对齐 CustomerFinanceService 的 realName 口径), 一次 selectBatchIds */
    private Map<Long, String> userRealNames(Collection<Long> userIds) {
        Map<Long, String> names = new HashMap<>();
        List<Long> distinct = userIds.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (distinct.isEmpty()) {
            return names;
        }
        for (SysUser u : userMapper.selectBatchIds(distinct)) {
            names.put(u.getId(), u.getRealName());
        }
        return names;
    }
}
