package com.aigicrm.module.auth.dto;

import com.aigicrm.module.system.entity.SysMenu;
import lombok.Data;
import java.util.List;
import java.util.Set;

@Data
public class UserInfoResponse {
    private Long userId;
    private String username;
    private String realName;
    private String avatar;
    private String deptName;
    private String officeName;
    private List<String> roles;
    private String roleName;
    private String dataScope;
    private List<PositionSummary> positions;
    private List<Long> groupIds;
    private Long currentGroupId;
    /** 【2026-10-08】当前集团名(展示用; 修复前端渲染裸 ID) */
    private String currentGroupName;
    /** 【2026-10-08】集团 id→名称映射(切换器显示名字; 与 groupIds 对齐) */
    private java.util.Map<Long, String> groupNames;
    private Set<String> permissions;
    /** 【2026-11-15 UI 一致性】是否组织管理员(前端用户管理按钮显隐; 与后端 requiresOrgAdmin 同口径) */
    private Boolean orgAdmin;
    /** 【2026-11-15 小程序范围摘要】模块 -> 当前生效范围 code */
    private java.util.Map<String, String> moduleScopes;
    /** 模块 -> 生效范围的中文档位（后端翻译；含未下发的兼容档如组织管理员通道的 org_and_children） */
    private java.util.Map<String, String> moduleScopeLabels;
    /** 模块 -> 中文名（与 moduleScopes 同键同序） */
    private java.util.Map<String, String> scopeModuleLabels;
    /** 【PERM-SCOPE-DELTA-20261202 Q3】11 档清单(value/label/description/anchorOptional/orgSelectable), 后端枚举单一源, 双端据此渲染文案 */
    private List<java.util.Map<String, Object>> scopeTiers;
    /** 兜底档位码(新建角色/未配置时后端采用的档), 前端不自己写默认档位 */
    private String scopeDefault;
    /** 文件授权可选的相对范围(含"不限"; value/label/description/unlimited)——文件权限面板下拉用, 前端不写档位码 */
    private List<java.util.Map<String, Object>> fileRelativeLevels;
    /** 【PERM-SCOPE-DELTA-20261202 Q4】模块 -> 范围模型(tier=11档 / pool=公海池名单 / grant=激励专项授权) */
    private java.util.Map<String, String> scopeModels;
    /** 非 11 档模型的说明文案(给用户看"范围在哪配") */
    private java.util.Map<String, String> scopeModelLabels;
    /** 非 11 档模型的短标签(公海/激励/文件在"我的数据范围"里显示它) */
    private java.util.Map<String, String> scopeModelShortLabels;
    private List<SysMenu> menus;
    /** 【WP5 2026-11-13】权限版本号: 双端比对, 变更即拉新用户信息(菜单/按钮即时生效) */
    private Long permEpoch;
}
