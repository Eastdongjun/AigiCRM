package com.aigicrm.common.scope;

import com.aigicrm.common.enums.DataScopeType;
import com.aigicrm.module.system.service.PermCenterService;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 范围模型单一源（PERM-SCOPE-DELTA-20261202 Q3/Q4）：模块层/档位槽层模型、11 档清单、兜底档位、文件域相对范围词表。
 * 三端(PC/小程序/权限中心)都读这里下发的元数据，不再各自写死——本测试钉住形状与对账关系。
 */
class ModuleScopeModelsTest {

    @Test
    void tiers_followTheEnumInBreadthOrder() {
        List<Map<String, Object>> tiers = ModuleScopeModels.tiers();
        DataScopeType[] active = DataScopeType.activeTiers();
        assertEquals(active.length, tiers.size());
        for (int i = 0; i < active.length; i++) {
            Map<String, Object> m = tiers.get(i);
            assertEquals(active[i].getCode(), m.get("value"));
            assertEquals(active[i].getLabel(), m.get("label"));
            assertEquals(active[i].getDescription(), m.get("description"));
            assertEquals(active[i].isAnchorOptional(), m.get("anchorOptional"));
            assertEquals(i == 0, "all".equals(m.get("value")), "首档=全公司");
        }
        // 自定义组织档标记"要选组织"; 其余档不标
        for (Map<String, Object> m : tiers) {
            assertEquals(DataScopeType.CUSTOM.getCode().equals(m.get("value")), m.get("orgSelectable"));
        }
        // 每条都是 5 个固定键(前端按这些键渲染)
        for (Map<String, Object> m : tiers) {
            assertEquals(java.util.Set.of("value", "label", "description", "anchorOptional", "orgSelectable"), m.keySet());
        }
    }

    @Test
    void defaultTier_isTheNarrowestAndMatchesSysRoleColumnDefault() throws IOException {
        String def = ModuleScopeModels.defaultTier();
        assertEquals(DataScopeType.fromCode(null).getCode(), def);
        assertEquals(DataScopeType.SELF.getCode(), def, "兜底=仅本人(fail-closed)");
        // 新建角色不带档位时靠库默认落 self —— 库默认必须与枚举兜底同值, 否则"系统默认"的文案与实际不符
        Path migrationDir = Paths.get("src/main/resources/db/migration").toAbsolutePath().normalize();
        Pattern p = Pattern.compile("MODIFY\\s+COLUMN\\s+`data_scope`\\s+varchar\\(\\d+\\)[^;]*?DEFAULT\\s+'([a-z_]+)'", Pattern.CASE_INSENSITIVE);
        String dbDefault = null;
        try (Stream<Path> files = Files.list(migrationDir)) {
            for (Path f : files.filter(Files::isRegularFile).filter(x -> x.toString().endsWith(".sql")).sorted().toList()) {
                Matcher m = p.matcher(Files.readString(f, StandardCharsets.UTF_8));
                if (m.find()) dbDefault = m.group(1);
            }
        }
        assertNotNull(dbDefault, "迁移里找不到 sys_role.data_scope 的库默认(形态漂移?)");
        assertEquals(def, dbDefault, "sys_role.data_scope 库默认与枚举兜底档不一致");
    }

    @Test
    void moduleModels_coverTheDisplayListAndLabelsShareKeys() {
        Map<String, String> models = ModuleScopeModels.moduleModels();
        assertEquals(List.of("customer", "reminder", "approval", "task", "score", "statistics", "file", "sea", "incentive"),
                new ArrayList<>(models.keySet()));
        assertEquals(ModuleScopeModels.TIER, models.get("customer"));
        assertEquals(ModuleScopeModels.FOLDER, models.get("file"), "文件按文件夹权限, 不是组织档位");
        assertEquals(ModuleScopeModels.POOL, models.get("sea"), "公海按池名单");
        assertEquals(ModuleScopeModels.GRANT, models.get("incentive"), "激励记录按专项授权");
        assertEquals(models.keySet(), ModuleScopeModels.moduleLabels().keySet(), "模块中文名与模型清单同键同序");
        for (String label : ModuleScopeModels.moduleLabels().values()) {
            assertFalse(label.isBlank());
        }
        assertEquals("unknown-module", ModuleScopeModels.moduleLabel("unknown-module"), "未登记模块回模块码");
    }

    @Test
    void slotModel_overridesModuleModel() {
        // 四项激励统计是独立档位(槽层), 激励记录本身是专项授权(模块层)
        assertEquals(ModuleScopeModels.TIER, ModuleScopeModels.modelOf("incentive", "stats_view"));
        assertEquals(ModuleScopeModels.GRANT, ModuleScopeModels.modelOf("incentive", "view"));
        assertEquals(ModuleScopeModels.GRANT, ModuleScopeModels.modelOf("incentive"));
        assertEquals(ModuleScopeModels.TIER, ModuleScopeModels.modelOf("fabushi", "stats_view"));
        assertEquals(ModuleScopeModels.TIER, ModuleScopeModels.modelOf("fabushi"), "法布施只有统计槽走档位, 其余未登记按档位");
        assertEquals(ModuleScopeModels.POOL, ModuleScopeModels.modelOf("sea", "view"));
        assertEquals(ModuleScopeModels.POOL, ModuleScopeModels.modelOf("sea", "export"), "公海导出跟随公海列表的池名单模型");
        assertEquals(ModuleScopeModels.TIER, ModuleScopeModels.modelOf("customer", "finance_edit"));
        assertEquals(ModuleScopeModels.TIER, ModuleScopeModels.modelOf(null, "view"));
        assertEquals(ModuleScopeModels.TIER, ModuleScopeModels.modelOf("whatever", "x"));
    }

    /** 新增范围消费槽(PermCenterService.SCOPE_TARGETS)必须同时在槽层登记模型, 否则前端不知道给不给档位下拉 */
    @Test
    void everyScopeTarget_hasASlotModel() {
        String[][] targets = PermCenterService.scopeTargets();
        assertTrue(targets.length >= 10);
        for (String[] t : targets) {
            assertTrue(ModuleScopeModels.hasSlot(t[0], t[1]),
                    "范围槽 (" + t[0] + "," + t[1] + ") 未在 ModuleScopeModels 槽层登记模型");
        }
    }

    /** asMap 同时带模块键与槽键("module:action"), /auth/info 下发给双端 */
    @Test
    void asMap_containsModuleAndSlotKeys() {
        Map<String, String> flat = ModuleScopeModels.asMap();
        assertEquals(ModuleScopeModels.TIER, flat.get("customer"));
        assertEquals(ModuleScopeModels.TIER, flat.get("customer:finance_edit"));
        assertEquals(ModuleScopeModels.TIER, flat.get("incentive:stats_view"));
        assertEquals(ModuleScopeModels.GRANT, flat.get("incentive"));
        assertEquals(ModuleScopeModels.POOL, flat.get("sea:view"));
        assertEquals(ModuleScopeModels.TIER, flat.get("incentive:stats_view"), "槽键是 module:action, 不与模块键互相覆盖");
        assertEquals(ModuleScopeModels.GRANT, flat.get("incentive"));
    }

    @Test
    void labels_existOnlyForNonTierModels() {
        Map<String, String> labels = ModuleScopeModels.labels();
        assertEquals(java.util.Set.of(ModuleScopeModels.POOL, ModuleScopeModels.GRANT, ModuleScopeModels.FOLDER), labels.keySet());
        for (String l : labels.values()) assertFalse(l.isBlank());
        // 短标签与长说明同键, 且都是短句(给"我的数据范围"一行文字用)
        assertEquals(labels.keySet(), ModuleScopeModels.shortLabels().keySet());
        for (Map.Entry<String, String> e : ModuleScopeModels.shortLabels().entrySet()) {
            assertTrue(e.getValue().length() <= 8, "短标签要短: " + e.getValue());
            assertTrue(labels.get(e.getKey()).startsWith(e.getValue()), "短标签应是长说明的开头: " + e.getKey());
        }
    }

    /** 展示文案: 走档位的模块用中文档位; 公海/激励/文件用模型短标签(默认范围行的档位会按通配落到这些槽上, 不能当档位显示) */
    @Test
    void displayLabel_usesModelShortLabelForNonTierModules() {
        assertEquals("本大区及以下", ModuleScopeModels.displayLabel("customer", "view", "本大区及以下"));
        assertEquals("仅本人", ModuleScopeModels.displayLabel("customer", "finance_edit", "仅本人"));
        assertEquals("按公海池名单", ModuleScopeModels.displayLabel("sea", "view", "本大区及以下"));
        assertEquals("按激励专项授权", ModuleScopeModels.displayLabel("incentive", "view", "仅本人"));
        assertEquals("按文件夹权限", ModuleScopeModels.displayLabel("file", "view", "仅本人"));
        assertEquals("本部门", ModuleScopeModels.displayLabel("incentive", "stats_view", "本部门"), "独立档位槽仍是档位");
        assertEquals("本部门", ModuleScopeModels.displayLabel("whatever", "x", "本部门"), "未登记模型按档位");
    }

    /**
     * 文件域相对范围 = 不限(首项) + 全部档位里除"全公司"外的 10 档（PERM-SCOPE-DELTA-20261206 R1 放开）。
     * 词表从枚举派生、由宽到窄——新增档位只改枚举；解析与 11 档共用同一解析器, 所以文案直接取枚举标签。
     */
    @Test
    void fileRelativeLevels_followActiveTiersPlusUnlimited() {
        List<String> active = java.util.Arrays.stream(DataScopeType.activeTiers()).map(DataScopeType::getCode).toList();
        List<String> expected = active.stream()
                .filter(code -> !ModuleScopeModels.FILE_SCOPE_LEVEL_ALL.equals(code)).toList();
        assertEquals(expected, ModuleScopeModels.FILE_RELATIVE_LEVELS, "文件域词表 = 枚举活动档去掉全公司(顺序同枚举)");
        assertEquals(10, ModuleScopeModels.FILE_RELATIVE_LEVELS.size());
        assertFalse(ModuleScopeModels.FILE_RELATIVE_LEVELS.contains(DataScopeType.ORG_AND_CHILDREN.getCode()),
                "库存兼容档不进文件域词表");
        // 存量 4 档仍在(旧表里的 region/office/dept/self 行语义不变)
        assertTrue(ModuleScopeModels.FILE_RELATIVE_LEVELS.containsAll(List.of("region", "office", "dept", "self")));
        List<Map<String, Object>> opts = ModuleScopeModels.fileRelativeLevelOptions();
        assertEquals(ModuleScopeModels.FILE_RELATIVE_LEVELS.size() + 1, opts.size());
        assertEquals(ModuleScopeModels.FILE_SCOPE_LEVEL_ALL, opts.get(0).get("value"));
        assertEquals(DataScopeType.ALL.getLabel(), opts.get(0).get("label"));
        assertEquals(Boolean.TRUE, opts.get(0).get("unlimited"));
        for (int i = 1; i < opts.size(); i++) {
            DataScopeType t = DataScopeType.fromCode(ModuleScopeModels.FILE_RELATIVE_LEVELS.get(i - 1));
            assertEquals(t.getCode(), opts.get(i).get("value"));
            assertEquals(t.getLabel(), opts.get(i).get("label"));
            assertEquals(Boolean.FALSE, opts.get(i).get("unlimited"));
        }
        // 旧表 biz_folder_type_default.scope_level 自 V2026.12.06.2 起是 VARCHAR(20): 档位码必须放得下
        for (String code : ModuleScopeModels.FILE_RELATIVE_LEVELS) {
            assertTrue(code.length() <= 20, "文件域档位码超列宽(20): " + code);
        }
    }
}
