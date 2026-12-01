package com.aigicrm.common.enums;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 数据范围档位枚举（PERM-SCOPE-DELTA-20261202 定稿 11 档）。
 * rank() = 声明序 = 宽松度降序，只用于"不得授出比自己宽的档"这类保守判断（档位之间并非严格嵌套）。
 */
class DataScopeTypeTest {
    @Test
    void newLevelsRankByBreadth() {
        assertTrue(DataScopeType.ALL.rank() < DataScopeType.REGION.rank());
        assertTrue(DataScopeType.REGION.rank() < DataScopeType.OFFICE.rank());
        assertTrue(DataScopeType.OFFICE.rank() < DataScopeType.DEPT.rank());
        assertTrue(DataScopeType.DEPT.rank() < DataScopeType.TEAM.rank());
        assertTrue(DataScopeType.TEAM.rank() < DataScopeType.SELF.rank());
    }

    /** 11 档: "本级"档必须紧挨在对应"及以下"档之后(更窄), "直接下级"在"下级链"之后、在"仅本人"之前 */
    @Test
    void elevenTiers_rankInBreadthOrder() {
        assertTrue(DataScopeType.REGION.rank() < DataScopeType.REGION_ONLY.rank(), "本大区及以下 宽于 本大区");
        assertTrue(DataScopeType.REGION_ONLY.rank() < DataScopeType.OFFICE.rank());
        assertTrue(DataScopeType.OFFICE.rank() < DataScopeType.OFFICE_ONLY.rank(), "本办事处及以下 宽于 本办事处");
        assertTrue(DataScopeType.OFFICE_ONLY.rank() < DataScopeType.DEPT.rank());
        assertTrue(DataScopeType.DEPT.rank() < DataScopeType.ORG.rank(), "本部门及以下 宽于 本部门");
        assertTrue(DataScopeType.ORG.rank() < DataScopeType.TEAM.rank());
        assertTrue(DataScopeType.TEAM.rank() < DataScopeType.DIRECT.rank(), "本人及下级 宽于 本人及直接下级");
        assertTrue(DataScopeType.DIRECT.rank() < DataScopeType.SELF.rank());
    }

    @Test
    void fromCodeHandlesOldAndNew() {
        assertEquals(DataScopeType.DEPT, DataScopeType.fromCode("dept"));
        assertEquals(DataScopeType.TEAM, DataScopeType.fromCode("team"));
        assertEquals(DataScopeType.REGION, DataScopeType.fromCode("region"));
        assertEquals(DataScopeType.SELF, DataScopeType.fromCode(null));
        assertEquals(DataScopeType.SELF, DataScopeType.fromCode("unknown"));
    }

    @Test
    void fromCodeKnowsTheThreeNewTiers() {
        assertEquals(DataScopeType.REGION_ONLY, DataScopeType.fromCode("region_only"));
        assertEquals(DataScopeType.OFFICE_ONLY, DataScopeType.fromCode("office_only"));
        assertEquals(DataScopeType.DIRECT, DataScopeType.fromCode("direct"));
        assertEquals(DataScopeType.ORG, DataScopeType.fromCode("org"));
    }

    /**
     * 回归（2026-09-11 修复口径分裂）：旧值 dept_and_children 必须等价于 dept，
     * 不得静默降级为 SELF —— 否则多角色并集会把该角色误算成最窄，
     * 且 SysUserService/SysRoleService 的提权防护（用 rank() 比较）会被绕过。
     * 对应 OrgScopeResolver 的 case "dept_and_children"。
     */
    @Test
    void fromCodeMapsLegacyDeptAndChildrenToDept() {
        assertEquals(DataScopeType.DEPT, DataScopeType.fromCode("dept_and_children"));
        assertEquals(DataScopeType.DEPT.rank(), DataScopeType.fromCode("dept_and_children").rank());
        assertNotEquals(DataScopeType.SELF, DataScopeType.fromCode("dept_and_children"));
    }

    /**
     * 序不得漂移的金丝雀（PERM-SCOPE-DELTA-20261202 起的声明序）：
     * ALL(0) CUSTOM(1) REGION(2) REGION_ONLY(3) OFFICE(4) OFFICE_ONLY(5) DEPT(6)
     * ORG_AND_CHILDREN(7, 兼容) ORG(8) TEAM(9) DIRECT(10) SELF(11)。
     * 再加档位必须插在正确的宽松度位置并同步更新这里，不得追加到末尾。
     */
    @Test
    void legacyMappingDoesNotShiftOrdinals() {
        assertEquals(0, DataScopeType.ALL.rank());
        assertEquals(4, DataScopeType.OFFICE.rank());
        assertEquals(6, DataScopeType.DEPT.rank());
        assertEquals(9, DataScopeType.TEAM.rank());
        assertEquals(11, DataScopeType.SELF.rank());
        assertTrue(DataScopeType.DEPT.rank() < DataScopeType.TEAM.rank());
        assertTrue(DataScopeType.TEAM.rank() < DataScopeType.SELF.rank());
    }

    /** 下发给三端的可选档位: 11 档、声明序、排除兼容常量 */
    @Test
    void activeTiers_areElevenInOrderWithoutDeprecated() {
        DataScopeType[] tiers = DataScopeType.activeTiers();
        assertEquals(11, tiers.length);
        assertArrayEquals(new DataScopeType[]{
                DataScopeType.ALL, DataScopeType.CUSTOM, DataScopeType.REGION, DataScopeType.REGION_ONLY,
                DataScopeType.OFFICE, DataScopeType.OFFICE_ONLY, DataScopeType.DEPT, DataScopeType.ORG,
                DataScopeType.TEAM, DataScopeType.DIRECT, DataScopeType.SELF}, tiers);
    }

    /** 以"人"为锚的档位不可选"按组织"锚点(Q2: 仅本人严格=本人); 组织档位可选 */
    @Test
    void personScopedTiersHaveNoAnchorChoice() {
        for (DataScopeType t : new DataScopeType[]{DataScopeType.TEAM, DataScopeType.DIRECT, DataScopeType.SELF}) {
            assertFalse(t.isAnchorOptional(), t.getCode() + " 以人为锚, 不得提供组织锚点");
        }
        for (DataScopeType t : DataScopeType.activeTiers()) {
            if (t == DataScopeType.TEAM || t == DataScopeType.DIRECT || t == DataScopeType.SELF) continue;
            assertTrue(t.isAnchorOptional(), t.getCode() + " 是组织档位, 应允许选组织锚点");
        }
    }

    /** 每个档位码/标签唯一且非空——三端下拉与文案都以它为单一源 */
    @Test
    void codesAndLabelsAreUniqueAndNotBlank() {
        java.util.Set<String> codes = new java.util.HashSet<>();
        java.util.Set<String> labels = new java.util.HashSet<>();
        for (DataScopeType t : DataScopeType.values()) {
            assertNotNull(t.getCode());
            assertFalse(t.getLabel().isBlank(), t.name() + " 标签为空");
            assertFalse(t.getDescription().isBlank(), t.name() + " 说明为空");
            assertTrue(codes.add(t.getCode()), "档位码重复: " + t.getCode());
            assertTrue(labels.add(t.getLabel()), "档位标签重复: " + t.getLabel());
        }
    }
}
