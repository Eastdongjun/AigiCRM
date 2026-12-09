package com.aigicrm.common.enums;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 【优化执行计划 S4-2 2026-12-09】角色码的值钉。枚举的值必须与库里 sys_role.role_code 的一致，
 * 换掉字面量 "admin" 的等价替换以这一条为准。
 */
class RoleCodeTest {

    @Test
    void adminIsTheOnlyRoleCodeTheCodeRecognizes() {
        assertEquals(1, RoleCode.values().length,
                "新增角色码要在这里登记，并在枚举的注释里写明是哪个角色");
        assertEquals("admin", RoleCode.ADMIN.getCode());
        assertEquals("系统管理员", RoleCode.ADMIN.getLabel());
    }
}
