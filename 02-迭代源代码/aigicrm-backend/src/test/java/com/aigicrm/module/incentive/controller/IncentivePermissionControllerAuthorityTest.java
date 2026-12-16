package com.aigicrm.module.incentive.controller;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.reflect.Method;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 【INCENTIVE-SECOND-GATE-DELTA-20261216】给人开 / 收回「查看全部 + 编辑 + 删除」激励记录的能力，认「激励专项授权」。
 * 原来认的「系统配置编辑」落到销售总监角色上，等于可以给自己开。
 */
class IncentivePermissionControllerAuthorityTest {

    @Test
    void grantAndRevokeRequireIncentiveGrantManageAuthority() throws Exception {
        Method grant = IncentivePermissionController.class.getMethod("grant", Map.class);
        PreAuthorize grantPa = grant.getAnnotation(PreAuthorize.class);
        assertNotNull(grantPa, "POST /api/incentive/permission/grant 必须带 @PreAuthorize");
        assertEquals("hasAuthority('incentive:grant:manage')", grantPa.value());

        Method revoke = IncentivePermissionController.class.getMethod("revoke", Long.class);
        PreAuthorize revokePa = revoke.getAnnotation(PreAuthorize.class);
        assertNotNull(revokePa, "DELETE /api/incentive/permission/{id} 必须带 @PreAuthorize");
        assertEquals("hasAuthority('incentive:grant:manage')", revokePa.value());
    }

    /** 授权面板的列表只要有「系统配置查看」就能看（能进这个页面的人看得到现在谁有授权），收紧的只是开和收 */
    @Test
    void listStaysReadableWithSystemConfigViewAuthority() throws Exception {
        Method list = IncentivePermissionController.class.getMethod("list");
        PreAuthorize pa = list.getAnnotation(PreAuthorize.class);
        assertNotNull(pa, "GET /api/incentive/permission/list 必须带 @PreAuthorize");
        assertEquals("hasAuthority('system:config:view')", pa.value());
    }
}
