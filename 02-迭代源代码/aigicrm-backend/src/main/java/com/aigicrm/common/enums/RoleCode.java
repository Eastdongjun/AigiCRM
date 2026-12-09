package com.aigicrm.common.enums;

import lombok.Getter;

/**
 * 角色码（sys_role.role_code）里代码要认的那几个。
 *
 * <p>只收「代码拿它做判定」的角色码。生产的另外三个角色码是 "05"（行政）、"0"（销售总监）、"06"（销售员），
 * 代码里没有按它们判定的地方，就不替它们发明名字；以后要用时再加，并在注释里写明是哪个角色。</p>
 *
 * <p>【优化执行计划 S4-2】先建后用，2026-12-09 建。2026-12-10 批次 2b 起，代码里散写的管理员判定都读这个枚举，是值不变的等值替换，
 * 再散写字面量会被 RoleCodeUsagePinTest 在构建期拦住。</p>
 */
@Getter
public enum RoleCode {

    /** 系统管理员：跨集团管理，跳过租户条件（见 MybatisPlusConfig 的租户拦截器与 SecurityUtils.isAdmin） */
    ADMIN("admin", "系统管理员");

    private final String code;
    private final String label;

    RoleCode(String code, String label) {
        this.code = code;
        this.label = label;
    }
}
