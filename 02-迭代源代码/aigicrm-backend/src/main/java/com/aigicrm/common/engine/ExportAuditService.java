package com.aigicrm.common.engine;

import com.aigicrm.module.customer.dto.CustomerExportDetailRows;
import com.aigicrm.module.system.service.SysLogService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 【EXPORT-FIELD-SCOPE-DELTA-20261208】导出留痕。导出是查询请求（GET），{@code LogAspect} 只记写操作，
 * 所以「谁导了什么、导了多少行」此前查不到。每个后端导出成功后由这里补一条操作日志（sys_log）：
 * 模块与日志页的页签一致，动作固定为「导出」，详情以导出类型开头（日志页按关键字搜「导出」能查到）。
 * <p>只记筛选项的名字、不记筛选值（用户裁决 D2）。写日志失败只告警，不影响已经完成的导出。</p>
 */
@Service
@RequiredArgsConstructor
public class ExportAuditService {

    /** 日志模块：与 {@code LogAspect.resolveModule} 对客户类接口的归法一致（公海也算客户） */
    public static final String MODULE_CUSTOMER = "客户";
    /** 日志模块：学分、法布施统计、回收站导出在日志页都归「系统日志」 */
    public static final String MODULE_SYSTEM = "系统";

    /** sys_log.action 的值 */
    static final String ACTION_EXPORT = "导出";
    /** sys_log.detail 是 varchar(1000)，超长会让整条写入失败，这里先截到安全长度 */
    static final int DETAIL_MAX_LENGTH = 1000;

    private static final Logger log = LoggerFactory.getLogger(ExportAuditService.class);

    private final SysLogService sysLogService;

    /** 记一条导出（没有台账对象时用这个）。参数含义见 {@link #recordExport(String, String, Long, Collection, RowCounts, String)}。 */
    public void recordExport(String module, String exportType, Collection<String> filterKeys, RowCounts rowCounts) {
        recordExport(module, exportType, filterKeys, rowCounts, null);
    }

    /** 记一条导出（没有台账对象、带附加说明时用这个）。 */
    public void recordExport(String module, String exportType, Collection<String> filterKeys, RowCounts rowCounts, String note) {
        recordExport(module, exportType, null, filterKeys, rowCounts, note);
    }

    /**
     * 记一条导出。
     *
     * @param module     日志模块（{@link #MODULE_CUSTOMER} / {@link #MODULE_SYSTEM}）
     * @param exportType 导出类型，如「客户导出」；同时作为日志的目标类型
     * @param targetId   导出台账的编号（回收站导出有，其余传 null）
     * @param filterKeys 用到的筛选项的名字，只有名字
     * @param rowCounts  各页签 / 各类型的行数，可为 null
     * @param note       附加说明，可为 null
     */
    public void recordExport(String module, String exportType, Long targetId, Collection<String> filterKeys,
                       RowCounts rowCounts, String note) {
        try {
            sysLogService.log(module, ACTION_EXPORT, exportType, targetId,
                    detail(exportType, filterKeys, rowCounts, note), currentRequest());
        } catch (Exception e) {
            log.warn("导出留痕写入失败(不影响导出) type={}", exportType, e);
        }
    }

    /** 日志详情：导出类型；筛选项：…；行数：…；附加说明。 */
    static String detail(String exportType, Collection<String> filterKeys, RowCounts rowCounts, String note) {
        StringBuilder sb = new StringBuilder(exportType);
        sb.append("；筛选项：")
                .append(filterKeys == null || filterKeys.isEmpty() ? "无" : String.join("、", filterKeys));
        if (rowCounts != null && !rowCounts.rows.isEmpty()) {
            sb.append("；行数：");
            boolean first = true;
            for (Map.Entry<String, Integer> e : rowCounts.rows.entrySet()) {
                sb.append(first ? "" : "、").append(e.getKey()).append(' ').append(e.getValue());
                first = false;
            }
        }
        if (note != null && !note.isBlank()) {
            sb.append('；').append(note);
        }
        return sb.length() > DETAIL_MAX_LENGTH ? sb.substring(0, DETAIL_MAX_LENGTH) : sb.toString();
    }

    /** 当前请求里出现的查询参数名（只取名、不取值），按字典序；不在请求线程里时为空列表。 */
    public static List<String> queryParameterNames() {
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return List.of();
        }
        List<String> names = new ArrayList<>(request.getParameterMap().keySet());
        Collections.sort(names);
        return names;
    }

    /** 客户 / 公海导出的附加说明：明细页签被字段码裁掉时点名被裁的页签；权限齐全返回 null。 */
    public static String trimmedNote(List<String> excludedSheets) {
        if (excludedSheets == null || excludedSheets.isEmpty()) {
            return null;
        }
        return "页签已按权限裁剪（不含：" + String.join("、", excludedSheets) + "）";
    }

    /** 客户 / 公海导出的明细行数：只列实际写出的页签（被裁掉的页签不列，由 {@link #trimmedNote} 点名）。 */
    public static RowCounts addDetailSheetCounts(RowCounts counts, CustomerExportDetailRows detail) {
        if (detail.isIncludeContacts()) {
            counts.add("联系人", detail.getContacts().size());
        }
        if (detail.isIncludeFinance()) {
            counts.add("开票记录", detail.getInvoices().size())
                    .add("回款记录", detail.getPayments().size())
                    .add("阶段金额", detail.getStageAmounts().size());
        }
        return counts;
    }

    private static HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            return attrs.getRequest();
        }
        return null;
    }

    /** 各页签 / 各类型的行数，按加入顺序写进详情。 */
    public static final class RowCounts {
        private final Map<String, Integer> rows = new LinkedHashMap<>();

        public RowCounts add(String name, int count) {
            rows.put(name, count);
            return this;
        }

        /** 按加入顺序的只读视图 */
        public Map<String, Integer> asMap() {
            return Collections.unmodifiableMap(rows);
        }
    }
}
