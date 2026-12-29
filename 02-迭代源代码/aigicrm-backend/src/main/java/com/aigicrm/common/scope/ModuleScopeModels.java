package com.aigicrm.common.scope;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 数据范围模型 → 哪些模块/档位槽走哪种模型的单一源（PERM-SCOPE-DELTA-20261202 Q4）。
 *
 * <p>并非所有模块都走"11 档"：公海按池名单、激励记录按专项授权、文件按文件夹权限。
 * 同一模块里不同的码也可以走不同模型（四项激励统计 {@code incentive:stats_view} 是独立档位，
 * 激励记录本身却是专项授权），所以模型分两层登记：
 * <ul>
 *   <li>模块层 {@code MODEL_OF_MODULE}：给"我的数据范围"展示用（按模块的 view 档）；</li>
 *   <li>档位槽层 {@code MODEL_OF_SLOT}（module:action）：给权限中心按码决定"给不给档位下拉"，
 *       与 PermCenterService.SCOPE_TARGETS 一一对应（ModuleScopeModelsTest 对账）。</li>
 * </ul>
 * 前端(PC/小程序)渲染"我的数据范围"、权限中心决定某行给不给档位下拉，都以本类为准，不在各端写死模块清单。</p>
 */
public final class ModuleScopeModels {

    /** 走 11 档配置 */
    public static final String TIER = "tier";
    /** 按公海池名单（每个池单独配可见部门/角色/人） */
    public static final String POOL = "pool";
    /** 按激励专项授权（查看已分享/查看全部/可编辑/可删除，按人授权） */
    public static final String GRANT = "grant";
    /** 按文件夹权限（文件可见性由文件夹授权决定，不按组织档位） */
    public static final String FOLDER = "folder";

    /** 文件授权"不限数据范围"的档位码（旧表存 null，新表 RELATIVE 不收它） */
    public static final String FILE_SCOPE_LEVEL_ALL = "all";

    /**
     * 文件授权"相对范围"的档位词表（由宽到窄）。
     *
     * <p>【PERM-SCOPE-DELTA-20261206 R1】文件域的类型默认授权/例外授权放开到与其它模块同一套档位：
     * 11 档里除"全公司"外的 10 档（"全公司"单独作为 {@link #FILE_SCOPE_LEVEL_ALL}，旧表存 null）。
     * 清单从 {@code DataScopeType.activeTiers()} 派生——新增档位只改枚举，这里自动跟上；
     * 解析与 11 档共用同一个 OrgScopeResolver（同码同义），文案直接取枚举标签。存量行只有 region/office/dept/self，语义不变。
     * 旧表 biz_folder_type_default.scope_level 已由 V2026.12.06.2 加宽到 VARCHAR(20)（原先 10 个字符放不下 region_only）。</p>
     */
    public static final List<String> FILE_RELATIVE_LEVELS = java.util.Arrays.stream(
                    com.aigicrm.common.enums.DataScopeType.activeTiers())
            .map(com.aigicrm.common.enums.DataScopeType::getCode)
            .filter(code -> !FILE_SCOPE_LEVEL_ALL.equals(code))
            .toList();

    private static final Map<String, String> MODEL_OF_MODULE = new LinkedHashMap<>();
    private static final Map<String, String> MODEL_OF_SLOT = new LinkedHashMap<>();
    private static final Map<String, String> LABEL_OF_MODEL = new LinkedHashMap<>();
    /** 非 11 档模型的短标签（"我的数据范围"一行文字用；长说明在 LABEL_OF_MODEL） */
    private static final Map<String, String> SHORT_LABEL_OF_MODEL = new LinkedHashMap<>();
    /** 模块的中文名（"我的数据范围"按模块展示用，三端同源） */
    private static final Map<String, String> LABEL_OF_MODULE = new LinkedHashMap<>();

    // 模块名常量（同一模块在 模型/中文名/档位槽 三处登记，避免字面量重复）
    private static final String MOD_CUSTOMER = "customer";
    private static final String MOD_REMINDER = "reminder";
    private static final String MOD_APPROVAL = "approval";
    private static final String MOD_TASK = "task";
    private static final String MOD_SCORE = "score";
    private static final String MOD_STATISTICS = "statistics";
    private static final String MOD_FILE = "file";
    private static final String MOD_SEA = "sea";
    private static final String MOD_INCENTIVE = "incentive";
    private static final String MOD_FABUSHI = "fabushi";
    private static final String MOD_SYSTEM = "system";

    static {
        // 模块层(展示口径): 统计看板跟随客户查看的档(WP1.5: (statistics,view) 档已退役, 统计按来源动作过滤)
        MODEL_OF_MODULE.put(MOD_CUSTOMER, TIER);
        MODEL_OF_MODULE.put(MOD_REMINDER, TIER);
        MODEL_OF_MODULE.put(MOD_APPROVAL, TIER);
        MODEL_OF_MODULE.put(MOD_TASK, TIER);
        MODEL_OF_MODULE.put(MOD_SCORE, TIER);
        MODEL_OF_MODULE.put(MOD_STATISTICS, TIER);
        MODEL_OF_MODULE.put(MOD_FILE, FOLDER);
        MODEL_OF_MODULE.put(MOD_SEA, POOL);
        MODEL_OF_MODULE.put(MOD_INCENTIVE, GRANT);

        LABEL_OF_MODULE.put(MOD_CUSTOMER, "客户");
        LABEL_OF_MODULE.put(MOD_REMINDER, "提醒");
        LABEL_OF_MODULE.put(MOD_APPROVAL, "审批");
        LABEL_OF_MODULE.put(MOD_TASK, "任务");
        LABEL_OF_MODULE.put(MOD_SCORE, "学分");
        LABEL_OF_MODULE.put(MOD_STATISTICS, "统计看板");
        LABEL_OF_MODULE.put(MOD_FILE, "文件");
        LABEL_OF_MODULE.put(MOD_SEA, "公海");
        LABEL_OF_MODULE.put(MOD_INCENTIVE, "激励");

        // 档位槽层(配置口径): 与 PermCenterService.SCOPE_TARGETS 的 (module, action) 一一对应
        for (String action : new String[]{"view", "edit", "delete", "finance_edit"}) {
            MODEL_OF_SLOT.put(slot(MOD_CUSTOMER, action), TIER);
        }
        // 【PERM-CODE-TIER-DELTA-20261215】注册日 / 最近开票日各有独立档位(原先跟随客户·编辑)
        // 客户导入: 模板里指定的负责人必须落在这一档内(原先有码就能导给任何人)
        MODEL_OF_SLOT.put(slot(MOD_CUSTOMER, "date_edit"), TIER);
        MODEL_OF_SLOT.put(slot(MOD_CUSTOMER, "invoice_date_edit"), TIER);
        MODEL_OF_SLOT.put(slot(MOD_CUSTOMER, "import"), TIER);
        MODEL_OF_SLOT.put(slot(MOD_REMINDER, "view"), TIER);
        MODEL_OF_SLOT.put(slot(MOD_APPROVAL, "view"), TIER);
        MODEL_OF_SLOT.put(slot(MOD_TASK, "view"), TIER);
        MODEL_OF_SLOT.put(slot(MOD_SYSTEM, "view"), TIER);
        // 【PERM-CODE-TIER-DELTA-20261215】用户管理: 用户新增 / 编辑 / 删除按这一档判(原先还要求组织管理员身份)
        MODEL_OF_SLOT.put(slot(MOD_SYSTEM, "user_manage"), TIER);
        MODEL_OF_SLOT.put(slot(MOD_SCORE, "view"), TIER);
        // 【2026-11-05 用户拍板 B"四项激励独立数据范围"】两码共用 (incentive, stats_view) 独立档位
        MODEL_OF_SLOT.put(slot(MOD_INCENTIVE, "stats_view"), TIER);
        // 【PERM-CODE-TIER-DELTA-20261215】四项激励·排行独立档位: 激励排行查看(incentive:rank:view)
        // 不再和统计共用 stats_view, 权限中心两码各有一行下拉(存量由 V2026.12.15.1 原样拷贝, 行为不变)
        MODEL_OF_SLOT.put(slot(MOD_INCENTIVE, "rank_view"), TIER);
        // 【法布施一期 2026-11-15】团队统计独立档
        MODEL_OF_SLOT.put(slot(MOD_FABUSHI, "stats_view"), TIER);
        MODEL_OF_SLOT.put(slot(MOD_SEA, "view"), POOL);
        // 【2026-12-29】公海导出（sea:export）范围跟随 sea:view（视图别名），同属池名单模型（不展示 11 档下拉）
        MODEL_OF_SLOT.put(slot(MOD_SEA, "export"), POOL);

        LABEL_OF_MODEL.put(POOL, "按公海池名单（按办事处划分；在「公海池」面板按池配置可见部门/角色/人员）");
        LABEL_OF_MODEL.put(GRANT, "按激励专项授权（在「激励授权」面板按人配置）");
        LABEL_OF_MODEL.put(FOLDER, "按文件夹权限（在「文件夹权限」面板按文件夹配置）");

        // 短标签: 给"我的数据范围"那种只有一行文字的地方用(长说明放 tooltip); 与 LABEL_OF_MODEL 同键
        SHORT_LABEL_OF_MODEL.put(POOL, "按公海池名单");
        SHORT_LABEL_OF_MODEL.put(GRANT, "按激励专项授权");
        SHORT_LABEL_OF_MODEL.put(FOLDER, "按文件夹权限");
    }

    private ModuleScopeModels() {
    }

    private static String slot(String module, String action) {
        return module + ":" + action;
    }

    /**
     * 某档位槽的范围模型：槽层登记优先，其次模块层，都未登记按 11 档处理。
     * action 传 null 表示只问模块层（展示口径）。
     */
    public static String modelOf(String module, String action) {
        if (module == null) return TIER;
        String model = action == null ? null : MODEL_OF_SLOT.get(slot(module, action));
        if (model == null) model = MODEL_OF_MODULE.get(module);
        return model != null ? model : TIER;
    }

    /** 某模块的范围模型（展示口径） */
    public static String modelOf(String module) {
        return modelOf(module, null);
    }

    /** 该 (module, action) 是否在槽层显式登记——新增范围消费槽必须同时登记模型 */
    public static boolean hasSlot(String module, String action) {
        return module != null && action != null && MODEL_OF_SLOT.containsKey(slot(module, action));
    }

    /** 模块层 + 槽层 的扁平映射（键为模块名或 "module:action"；/auth/info 下发给双端） */
    public static Map<String, String> asMap() {
        Map<String, String> out = new LinkedHashMap<>(MODEL_OF_MODULE);
        out.putAll(MODEL_OF_SLOT);
        return out;
    }

    /** 模块层映射（"我的数据范围"按模块展示的清单与顺序） */
    public static Map<String, String> moduleModels() {
        return new LinkedHashMap<>(MODEL_OF_MODULE);
    }

    /** 模块 → 中文名（与 moduleModels() 同键同序） */
    public static Map<String, String> moduleLabels() {
        return new LinkedHashMap<>(LABEL_OF_MODULE);
    }

    /** 某模块的中文名；未登记回模块码 */
    public static String moduleLabel(String module) {
        String label = module == null ? null : LABEL_OF_MODULE.get(module);
        return label != null ? label : module;
    }

    /** 模型 → 给管理员看的说明（非 11 档模型才有） */
    public static Map<String, String> labels() {
        return new LinkedHashMap<>(LABEL_OF_MODEL);
    }

    /** 模型 → 短标签（非 11 档模型才有，与 labels() 同键）；公海/激励/文件在"我的数据范围"里显示它而不是一个档位名 */
    public static Map<String, String> shortLabels() {
        return new LinkedHashMap<>(SHORT_LABEL_OF_MODEL);
    }

    /**
     * 某模块范围的一句话文案：走 11 档的模块用后端翻译的中文档位；公海/激励/文件这类非档位模型用模型短标签
     * （给它们显示"本大区及以下"是把默认范围行的档位硬套上去，会误导——UI 端到端实测补）。
     */
    public static String displayLabel(String module, String action, String tierLabel) {
        String model = modelOf(module, action);
        if (TIER.equals(model)) return tierLabel;
        String shortLabel = SHORT_LABEL_OF_MODEL.get(model);
        return shortLabel != null ? shortLabel : tierLabel;
    }

    /** 11 档清单（声明序即宽松度降序），供权限中心下拉与双端文案使用；orgSelectable=该档位要勾选组织(自定义组织) */
    public static List<Map<String, Object>> tiers() {
        return java.util.Arrays.stream(com.aigicrm.common.enums.DataScopeType.activeTiers())
                .map(t -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("value", t.getCode());
                    m.put("label", t.getLabel());
                    m.put("description", t.getDescription());
                    m.put("anchorOptional", t.isAnchorOptional());
                    m.put("orgSelectable", t == com.aigicrm.common.enums.DataScopeType.CUSTOM);
                    return m;
                })
                .toList();
    }

    /**
     * 兜底档位码：未传/未知档位时后端解析采用的档（{@link com.aigicrm.common.enums.DataScopeType#fromCode}），
     * 须与 sys_role.data_scope 的库默认一致。新建角色不带档位时由它兜底，前端不自己写默认档位码。
     */
    public static String defaultTier() {
        return com.aigicrm.common.enums.DataScopeType.fromCode(null).getCode();
    }

    /** 文件授权可选的相对范围(含"不限")，由宽到窄；unlimited=true 表示不限数据范围(旧表落 null)。供文件权限面板下拉使用 */
    public static List<Map<String, Object>> fileRelativeLevelOptions() {
        List<Map<String, Object>> out = new ArrayList<>();
        out.add(levelOption(FILE_SCOPE_LEVEL_ALL, com.aigicrm.common.enums.DataScopeType.ALL, true));
        for (String code : FILE_RELATIVE_LEVELS) {
            out.add(levelOption(code, com.aigicrm.common.enums.DataScopeType.fromCode(code), false));
        }
        return out;
    }

    private static Map<String, Object> levelOption(String code, com.aigicrm.common.enums.DataScopeType tier, boolean unlimited) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("value", code);
        m.put("label", tier.getLabel());
        m.put("description", tier.getDescription());
        m.put("unlimited", unlimited);
        return m;
    }
}
