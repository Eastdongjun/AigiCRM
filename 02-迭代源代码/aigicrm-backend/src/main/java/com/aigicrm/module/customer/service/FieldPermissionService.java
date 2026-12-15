package com.aigicrm.module.customer.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.security.SecurityUtils;

/**
 * 客户字段级权限统一入口(2026-11-15 权限体系收口)。
 *
 * <p>字段码(customer:date:edit / customer:invoice-date:edit)是 customer:edit 的从属码:
 * 方法级仍要求 customer:edit, 这里只判定“本次是否允许修改受控字段”。</p>
 *
 * <p>【PERM-CODE-TIER-DELTA-20261215】两个码自 2026-12-15 起各有自己的数据范围档位
 * (customer×date_edit / customer×invoice_date_edit), 本类只判码, 「这个客户在不在这个码的档位里」
 * 由 CustomerAccessService.assertCanEditRegisterDate / assertCanEditInvoiceDate 判。</p>
 *
 * <p>字段码缺失统一抛 400 + FIELD_PERM_REQUIRED, 与功能码缺失(403 PERM_DENIED)区分,
 * 前端/测试可按 errorCode 分支, 不再靠文案猜测。</p>
 */
public final class FieldPermissionService {

    private static final String LIT_CONTACT_VIEW = "contact:view";
    private static final String LIT_FINANCE_VIEW = "finance:view";
    private static final String LIT_FIELD_PERM_REQUIRED = "FIELD_PERM_REQUIRED";

    private FieldPermissionService() {
    }

    /** 【EXPORT-FIELD-SCOPE-DELTA-20261208】导出里能不能带「联系人」页签：与联系人接口同一个码
     *  （页面缺码返回空列表，导出缺码不生成页签，两边口径一致）。 */
    public static boolean canExportContacts() {
        return SecurityUtils.hasAuthority(LIT_CONTACT_VIEW);
    }

    /** 【EXPORT-FIELD-SCOPE-DELTA-20261208】导出里能不能带「财务类」页签（开票记录 / 回款记录 / 阶段金额）：
     *  与三个财务接口同一个码 finance:view。 */
    public static boolean canExportFinance() {
        return SecurityUtils.hasAuthority(LIT_FINANCE_VIEW);
    }

    /** 注册日(registerDate)是否可维护。
     *  码写成字面量: check-permission-code-consumption.sh 靠 SecurityUtils.hasAuthority("码") 的字面量认「后端确实查了这个码」 */
    public static boolean canEditRegisterDate() {
        return SecurityUtils.hasAuthority("customer:date:edit");
    }

    /** 最近开票日(lastInvoiceDate)是否可人工维护 */
    public static boolean canEditInvoiceDate() {
        return SecurityUtils.hasAuthority("customer:invoice-date:edit");
    }

    public static void requireRegisterDate() {
        if (!canEditRegisterDate()) {
            throw new BusinessException(400, LIT_FIELD_PERM_REQUIRED,
                    "注册日录入后，只有被授予「修改客户保护日期」权限的人可以修改");
        }
    }

    public static void requireInvoiceDate() {
        if (!canEditInvoiceDate()) {
            throw new BusinessException(400, LIT_FIELD_PERM_REQUIRED,
                    "最近开票日由开票记录自动推导，只有被授予「最近开票日编辑」权限的人可以修改");
        }
    }
}
