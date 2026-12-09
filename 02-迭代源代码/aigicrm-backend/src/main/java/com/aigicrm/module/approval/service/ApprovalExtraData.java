package com.aigicrm.module.approval.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.approval.entity.BizApproval;
import lombok.RequiredArgsConstructor;
import java.util.HashMap;
import java.util.Map;
import static com.aigicrm.module.approval.service.ApprovalService.LIT_EXTENDDAYS;

/**
 * 审批单 extraData(JSON)的解析、校验与合并, 以及延期天数的配置兜底。
 *
 * <p>【2026-12-09 拆分】从 {@link ApprovalService} 原样搬来: 方法体逐字不变, 日志名、异常文案都不变。
 * 不是 Spring Bean, 由门面按需创建; 事务边界留在门面的入口方法上, 这里的代码都在那个事务里跑。</p>
 */
@RequiredArgsConstructor
final class ApprovalExtraData {

    private final com.aigicrm.module.system.service.SysConfigService configService;

    int getConfigInt(String key, int defaultValue) {
        String val = configService.getValue(key);
        if (val != null) {
            try {
                return Integer.parseInt(val.trim());
            } catch (NumberFormatException ignored) {
                // 配置脏值回退默认值
            }
        }
        return defaultValue;
    }

    // ===== 【D1=A 2026-10-18】存储空间申请: extraData 解析/规范化 =====

    /** 提交侧/执行侧共用的 storage extraData 视图(quota=新总配额 bytes, reason=申请理由) */
    record StorageQuotaRequest(Long quota, String reason) {}

    /**
     * 解析 storage extraData 的 quota(整数 bytes, 必填且 >0)。缺失/小数/非数字均显式报错,
     * 不静默放行(提交侧拒绝; 执行侧随审批事务回滚)。oldQuota 仅展示用, 一律忽略客户端值。
     */
    StorageQuotaRequest parseStorageQuotaRequest(String extraData) {
        if (extraData == null || extraData.isBlank()) {
            throw new BusinessException("存储空间申请缺少配额信息，请重新发起");
        }
        Map<String, Object> data;
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> parsed = new com.fasterxml.jackson.databind.ObjectMapper()
                    .readValue(extraData, Map.class);
            data = parsed;
        } catch (Exception e) {
            throw new BusinessException("存储空间申请信息格式错误，请重新发起");
        }
        Object rawQuota = data != null ? data.get("quota") : null;
        if (rawQuota == null) {
            throw new BusinessException("存储空间申请缺少配额信息，请重新发起");
        }
        Long quota;
        try {
            if (rawQuota instanceof Number number) {
                double asDouble = number.doubleValue();
                if (!Double.isFinite(asDouble) || asDouble != Math.floor(asDouble)
                        || asDouble > Long.MAX_VALUE) {
                    throw new NumberFormatException("not an integer");
                }
                quota = number.longValue();
            } else {
                quota = Long.parseLong(String.valueOf(rawQuota).trim());
            }
        } catch (Exception e) {
            throw new BusinessException("存储空间申请配额格式错误，须为整数(bytes)");
        }
        if (quota == null || quota <= 0) {
            throw new BusinessException("存储空间申请配额必须是正整数(bytes)");
        }
        Object rawReason = data.get("reason");
        return new StorageQuotaRequest(quota, rawReason == null ? null : String.valueOf(rawReason));
    }

    /** 规范化 storage extraData: 仅保留 {quota(new), oldQuota(库内当前值), reason(trim 后)} */
    String buildStorageExtraData(Long newQuota, Long oldQuota, String reason) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("quota", newQuota);
        data.put("oldQuota", oldQuota);
        data.put("reason", reason);
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(data);
        } catch (Exception e) {
            throw new BusinessException("存储空间申请信息生成失败，请重试");
        }
    }

    // ===== 【延期B 2026-10-17】天数进审批单的三件辅助:提取/校验/合并 extraData =====

    /** 校验延期天数:1~3650 整数(3650=10年硬顶,防误输巨值把到期日推到不可预期纪元) */
    int validateExtendDays(Integer raw) {
        int d = raw;
        if (d < 1 || d > 3650) {
            throw new BusinessException("延期天数须在 1~3650 天之间");
        }
        return d;
    }

    /** 从 extraData JSON 提取 extendDays;无 extraData/无键/脏格式返回 null(调用方回退默认) */
    Integer extractExtendDaysOrNull(String extraData) {
        if (extraData == null || extraData.isBlank()) return null;
        try {
            Map<String, Object> data = new com.fasterxml.jackson.databind.ObjectMapper()
                    .readValue(extraData, Map.class);
            Object v = data.get(LIT_EXTENDDAYS);
            if (v == null) return null;
            return validateExtendDays(v instanceof Number n ? n.intValue()
                    : Integer.parseInt(String.valueOf(v).trim()));
        } catch (BusinessException be) {
            throw be;
        } catch (Exception e) {
            // extraData 非 JSON 或格式脏:按未携带处理(提交侧快照默认值),与转移解析的显式报错口径不同——
            // 延期 extraData 申请人不直接构造,脏值来源只有历史数据,不阻断主流程
            return null;
        }
    }

    /** 执行侧取延期天数:审批单 extraData.extendDays 优先,存量单无此键回退 sys_config(兜底 365=2026-11-02 裁决A 终值) */
    int resolveExtendDays(BizApproval approval) {
        Integer fromApproval = extractExtendDaysOrNull(approval.getExtraData());
        return fromApproval != null ? fromApproval : getConfigInt("customer.extend.days", 365);
    }

    /** 合并字段进 extraData JSON(保留其他键,如转移的 newOwnerId);输入脏 JSON 时以新对象重建 */
    String mergeExtraDataField(String extraData, String key, Object value) {
        try {
            Map<String, Object> data = (extraData == null || extraData.isBlank())
                    ? new java.util.HashMap<>()
                    : new com.fasterxml.jackson.databind.ObjectMapper().readValue(extraData, Map.class);
            data.put(key, value);
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(data);
        } catch (Exception e) {
            Map<String, Object> fresh = new java.util.HashMap<>();
            fresh.put(key, value);
            try {
                return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(fresh);
            } catch (Exception impossible) {
                return "{\"" + key + "\":" + value + "}";
            }
        }
    }

    /**
     * 解析转移审批 extraData 中的 newOwnerId(缺失/脏值显式报错,不静默放行到审批执行侧才失败)。
     * 与 applyApprovalAction transfer 分支的解析口径一致,仅位置前移。
     */
    Long parseTransferNewOwner(String extraData) {
        if (extraData == null || extraData.isBlank()) {
            throw new BusinessException("转移申请缺少接收人信息,请重新发起");
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> data = new com.fasterxml.jackson.databind.ObjectMapper()
                    .readValue(extraData, Map.class);
            Object v = data.get("newOwnerId");
            if (v == null || v.toString().isBlank()) {
                throw new BusinessException("转移申请缺少接收人信息,请重新发起");
            }
            return Long.valueOf(v.toString());
        } catch (BusinessException be) {
            throw be;
        } catch (Exception e) {
            throw new BusinessException("转移申请接收人信息格式错误,请重新发起");
        }
    }
}
