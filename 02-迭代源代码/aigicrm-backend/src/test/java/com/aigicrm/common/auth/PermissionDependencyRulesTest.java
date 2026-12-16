package com.aigicrm.common.auth;

import com.aigicrm.common.BusinessException;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 字段/附属码依赖规则（2026-11-15）：只勾子码拒绝；取消父码自动剪子码。 */
class PermissionDependencyRulesTest {

    private static Map<Long, String> codeById() {
        Map<Long, String> m = new HashMap<>();
        m.put(41L, "customer:edit");
        m.put(128L, "customer:date:edit");
        m.put(144L, "customer:invoice-date:edit");
        return m;
    }

    @Test
    void childWithoutParent_isRejected() {
        Set<String> codes = new HashSet<>(Set.of("customer:date:edit"));
        Set<Long> ids = new HashSet<>(Set.of(128L));
        var codeMap = codeById();
        Set<String> noExtra = Set.of();
        BusinessException ex = assertThrows(BusinessException.class,
                () -> PermissionDependencyRules.resolve(codes, ids, noExtra, codeMap));
        assertEquals(400, ex.getCode());
        assertEquals("FIELD_PERM_REQUIRED", ex.getErrorCode());
        assertTrue(ex.getMessage().contains("customer:edit"));
    }

    @Test
    void childWithParent_isAllowed() {
        Set<String> codes = new HashSet<>(Set.of("customer:edit", "customer:date:edit"));
        Set<Long> ids = new HashSet<>(Set.of(41L, 128L));
        PermissionDependencyRules.resolve(codes, ids, Set.of(), codeById());
        assertEquals(2, codes.size());
        assertTrue(ids.contains(128L));
    }

    @Test
    void removingParent_prunesChild() {
        Set<String> codes = new HashSet<>(Set.of("customer:date:edit"));
        Set<Long> ids = new HashSet<>(Set.of(128L));
        // 旧绑定有父码 → 本次无父码 = 主动取消父码，子码一并移除
        PermissionDependencyRules.resolve(codes, ids, Set.of("customer:edit"), codeById());
        assertFalse(codes.contains("customer:date:edit"));
        assertFalse(ids.contains(128L));
    }

    @Test
    void contactViewRequiresCustomerView() {
        Set<String> codes = new HashSet<>(Set.of("contact:view"));
        var codeMap = codeById();
        Set<Long> noIds = Set.of();
        Set<String> noExtra = Set.of();
        BusinessException ex = assertThrows(BusinessException.class,
                () -> PermissionDependencyRules.resolve(codes, noIds, noExtra, codeMap));
        assertEquals(400, ex.getCode());
    }

    // ==================== 【INCENTIVE-SECOND-GATE-DELTA-20261216】激励的两个管理码依附「激励查看」 ====================

    /** 只勾管理码、没有查看码：拒绝（「激励类别管理」「激励专项授权」各验一遍） */
    @Test
    void incentiveManageCodesWithoutView_areRejected() {
        for (String code : Set.of("incentive:category:manage", "incentive:grant:manage")) {
            Set<String> codes = new HashSet<>(Set.of(code));
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> PermissionDependencyRules.resolve(codes, new HashSet<>(), Set.of(), new HashMap<>()), code);
            assertEquals(400, ex.getCode(), code);
            assertEquals("FIELD_PERM_REQUIRED", ex.getErrorCode(), code);
            assertTrue(ex.getMessage().contains("incentive:view"), code);
            assertTrue(codes.contains(code), code + " 被拒时提交集不应被改动");
        }
    }

    /** 管理码和查看码一起勾：放行，两个都留着 */
    @Test
    void incentiveManageCodesWithView_areAllowed() {
        for (String code : Set.of("incentive:category:manage", "incentive:grant:manage")) {
            Set<String> codes = new HashSet<>(Set.of(code, "incentive:view"));
            PermissionDependencyRules.resolve(codes, new HashSet<>(), Set.of(), new HashMap<>());
            assertEquals(Set.of(code, "incentive:view"), codes, code);
        }
    }

    /** 角色原来有查看码、这次把查看码取消了：管理码跟着一起摘掉，不阻断保存 */
    @Test
    void removingIncentiveView_prunesTheManageCodes() {
        Set<String> codes = new HashSet<>(Set.of("incentive:category:manage", "incentive:grant:manage"));
        Map<Long, String> codeById = new HashMap<>();
        codeById.put(901L, "incentive:category:manage");
        codeById.put(902L, "incentive:grant:manage");
        codeById.put(903L, "incentive:view");
        Set<Long> ids = new HashSet<>(Set.of(901L, 902L, 903L));

        PermissionDependencyRules.resolve(codes, ids, Set.of("incentive:view"), codeById);

        assertEquals(Set.of(), codes, "查看码取消后两个管理码都应被摘掉");
        assertEquals(Set.of(903L), ids, "菜单编号集合里管理码那两个也应被摘掉（查看码自己的编号留着，由保存逻辑按提交集处理）");
    }
}
