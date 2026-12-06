package com.aigicrm.common.enums;

import lombok.Getter;

/**
 * 数据范围档位（PERM-SCOPE-DELTA-20261202 定稿：11 档，Owner 用语；三端文案的单一源）
 *
 * <p>每个权限码单独配一档；"本级"档（本大区/本办事处/本部门）= 只看直接挂在该层级部门上的人，
 * "及以下"档 = 该层级整棵子树；以"人"为锚的档位（仅本人/本人及直接下级/本人及下级）固定按负责人解析。</p>
 *
 * 声明序即宽松度降序（rank() = ordinal，多角色叠加取最小时最宽松）：
 * all &lt; custom &lt; 本大区及以下 &lt; 本大区 &lt; 本办事处及以下 &lt; 本办事处 &lt; 本部门及以下 &lt; 本部门
 * &lt; 本人及下级(≤5层) &lt; 本人及直接下级(1层) &lt; 仅本人。
 * （@Deprecated 的 ORG_AND_CHILDREN 只作历史数据兼容，夹在 DEPT 与 ORG 之间，不影响有效档位之间的相对顺序。）
 * 新增档位必须插在正确的宽松度位置，不得追加到末尾。
 * 注意: 档位之间并非严格嵌套(如"本大区·本级"与"本办事处及以下"互不包含)，rank 只是用于"不得授出比自己宽的档"
 * 这类保守判断的近似全序；多角色/多配置行叠加按并集解析(configuredScopeCodes → resolveUnion)，不靠 rank 取舍。
 *
 * 兼容说明: ORG_AND_CHILDREN 为旧值遗留常量（@Deprecated），自 PERM-SCOPE-DELTA-20261206 起不再有代码产生它，
 * 只为读出库存配置保留（解析器仍认这个码），删除前不得移除。
 * 前端(PC/小程序)的档位文案由 scripts/gen-scope-tiers.py 从本枚举生成，不各自手写。
 */
@Getter
public enum DataScopeType {

    /** 全公司（本集团） */
    ALL("all", "全公司（本集团）", "本集团全部数据，不受组织限制", true),

    /** 自定义组织（sys_role_org 配置的组织集合） */
    CUSTOM("custom", "自定义组织", "管理员手工勾选的组织集合", true),

    /** 本大区及以下（全部办事处→部门→人） */
    REGION("region", "本大区及以下", "本人所在大区及其下属办事处、部门里的所有人", true),

    /** 本大区（本级：只看直接挂在大区部门上的人） */
    REGION_ONLY("region_only", "本大区", "只看直接挂在大区这个部门上的人（不含下属办事处、部门）", true),

    /** 本办事处及以下（全部部门→人） */
    OFFICE("office", "本办事处及以下", "本人所在办事处及其下属部门里的所有人", true),

    /** 本办事处（本级：只看直接挂在办事处部门上的人） */
    OFFICE_ONLY("office_only", "本办事处", "只看直接挂在办事处这个部门上的人（不含下属部门）", true),

    /** 本部门及以下（含子部门） */
    DEPT("dept", "本部门及以下", "本人所在部门及其全部下级部门", true),

    /**
     * @deprecated 不再作为可选档位下发（activeTiers 已排除），也不再由代码产生——
     * PERM-SCOPE-DELTA-20261206 R2 收掉了组织管理员通道的档位提升（托管组织只用于管人，可见范围只来自权限中心的档位）。
     * 保留只为读出库存配置里的这个码（OrgScopeResolver 仍可解析：本人部门树 ∪ 托管组织子树）。标签要可读——它可能作为"当前生效范围"展示。
     */
    @Deprecated
    ORG_AND_CHILDREN("org_and_children", "本部门及托管组织", "本人部门及下级 + 组织管理员托管的组织", true),

    /** 本部门（本级：不含下级部门） */
    ORG("org", "本部门", "本人所在部门的人，不含下级部门", true),

    /** 本人及下级（manager_id 递归限 5 层） */
    TEAM("team", "本人及下级", "本人 + 整条汇报链上的下级（最多 5 层）", false),

    /** 本人及直接下级（只 1 层） */
    DIRECT("direct", "本人及直接下级", "本人 + 直接汇报给本人的人（只 1 层）", false),

    /** 仅本人（严格：不含任何其他人） */
    SELF("self", "仅本人", "只有本人负责的数据", false);

    private final String code;
    private final String label;
    private final String description;
    /** 是否允许选"按组织"锚点；以人为锚的档位恒按负责人解析 */
    private final boolean anchorOptional;

    DataScopeType(String code, String label, String description, boolean anchorOptional) {
        this.code = code;
        this.label = label;
        this.description = description;
        this.anchorOptional = anchorOptional;
    }

    /**
     * 根据 code 获取枚举，null 或未知值默认返回 SELF。
     *
     * 【2026-09-11 修复口径分裂】旧值 {@code dept_and_children} 在
     * {@code OrgScopeResolver} 里是按 {@code dept} 处理的（见其 switch 的
     * {@code case "dept": case "dept_and_children": case "org_and_children":}），
     * 但本方法此前不认它 → 命中末尾 {@code return SELF} 静默降级为"仅本人"。
     * 这会造成两处错误后果：
     *   1) {@code UserDetailsServiceImpl} 多角色并集取最宽松时，把该角色误算成最窄；
     *   2) {@code SysUserService}/{@code SysRoleService} 的提权防护用 {@code rank()} 比较，
     *      误判为最窄会使防护被绕过（允许授出实际范围更宽的角色）。
     * 故在此显式做等价映射。
     */
    public static DataScopeType fromCode(String code) {
        if (code == null) return SELF;
        if ("dept_and_children".equals(code)) return DEPT;
        for (DataScopeType type : values()) {
            if (type.code.equals(code)) return type;
        }
        return SELF;
    }

    /** 有效档位（排除 @Deprecated 遗留常量），声明序即宽松度降序——权限中心下拉与 /auth/info 文案都用它 */
    public static DataScopeType[] activeTiers() {
        return java.util.Arrays.stream(values())
                .filter(t -> !t.isDeprecated())
                .toArray(DataScopeType[]::new);
    }

    private boolean isDeprecated() {
        try {
            return DataScopeType.class.getField(name()).isAnnotationPresent(Deprecated.class);
        } catch (NoSuchFieldException e) {
            return false;
        }
    }

    /**
     * 获取优先级（数字越小越宽松，权限越大）
     * 用于多角色叠加时取最高权限
     */
    public int rank() {
        return this.ordinal();
    }

    /**
     * 是否需要递归查询子组织
     */
    public boolean needChildren() {
        return this == ORG_AND_CHILDREN;
    }
}
