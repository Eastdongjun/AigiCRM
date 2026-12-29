#!/usr/bin/env bash
# 校验「统一权限配置中心」(2026-11-03 用户裁决: 门面统一 + 收口单入口 + 拆财务编辑码 + 公海/激励按角色) 契约。
#
# 核心约束:
#   A. 唯一可写入口: 权限配置只在 权限中心(2026-11-05 用户令"权限中心收敛到系统设置里面":
#      系统设置内「权限中心」页签, 独立侧栏菜单节点已删 V2026.11.05.1); 角色管理功能勾选弹窗只读
#   B. customer:finance:edit 拆码: 迁移 seed + 守卫两通道(finance:edit / edit∧view; finance:manage 2026-12-15 废弃) + 对象级 finance_edit 范围
#   C. 公海名单按角色引用: 四列 + isInScope 角色交集判定 + UI 角色多选
#   D. 激励授权按角色批量: grant 展开 roleIds 成员并集
#   E. 生效预览 + 审计: preview 端点复用引擎; 范围/激励授权变更记 sys_rule_version
#   G. 权限一律「权限码 + 数据范围档位」(PERM-CODE-TIER-DELTA-20261215): 四个新档位槽前后端成对; 用户管理不挂组织管理员身份
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
UI="$ROOT/aigicrm-ui/src"
BE="$ROOT/aigicrm-backend/src/main/java"
MIG="$ROOT/aigicrm-backend/src/main/resources/db/migration"
MP="$ROOT/aigicrm-miniprogram"

fail() { echo "FAIL: $*" >&2; exit 1; }

# ---- A. 唯一可写入口(2026-11-05 起入口位置=系统设置内「权限中心」页签) ----
# 【2026-11-05 骨架重排】config 弃 el-tabs 改自定义分组导航: 钉挂载形态+导航键(activeTab 语义不变)
grep -Fq "<PermCenter embedded />" "$UI/views/system/config.vue" || fail 'config must host PermCenter embedded (2026-11-05 收敛; v-show 由外层 wrapper div 承载, 兼容多根组件)'
grep -Fq "activeTab === 'permCenter'" "$UI/views/system/config.vue" || fail 'config nav must register permCenter item (activeTab key)'
grep -Fq "defineProps({ embedded: { type: Boolean, default: false } })" "$UI/views/system/PermCenter.vue" || fail 'PermCenter must support embedded mode (hide own header in tab)'
# 旧链接自愈: /system/perm-center 路由仅作重定向, 不得再直挂 PermCenter 组件(防独立页面回潮)
grep -Fq "redirect: '/system/config'" "$UI/router/index.js" || fail 'router /system/perm-center must redirect to /system/config'
if grep -Fq "views/system/PermCenter.vue" "$UI/router/index.js"; then
  fail 'router must not load PermCenter.vue directly (standalone perm-center page retired 2026-11-05)'
fi
grep -Fq "/system/perm-center" "$MIG/V2026.11.05.1__pc_menu_restructure_incentive_perm_center.sql" || fail 'migration must drop the standalone perm-center menu node'
grep -Fq "/system/perm-center" "$MIG/V2026.11.03.2__perm_center_menu.sql" || fail 'history: 11-03 seed migration must remain intact'
[ -f "$UI/views/system/PermCenter.vue" ] || fail 'PermCenter.vue must exist'
# 【PERM-CENTER-UNIFY-DELTA-20261228】权限中心单一化：tab-1 统一授权树改为 PermGrantTree（按角色/按用户同一棵树：模块→菜单→动作项→数据范围；旧 PermScopeManager 不再挂载）
grep -Fq "PermGrantTree" "$UI/views/system/PermCenter.vue" || fail 'PermCenter tab-1 must embed PermGrantTree (single-track grant tree)'
grep -Fq "SeaConfigManager" "$UI/views/system/PermCenter.vue" || fail 'PermCenter tab-2 must embed SeaConfigManager'
# 【2026-11-10 骨架 v3(用户令"整个权限中心UI好好设计")】单层六域导航(cfg-nav 同语言):
# 授权配置(功能与范围/激励授权/公海池/文件权限) + 核对与审计(生效预览/变更审计);
# FileSpaceDefaults 须以独立域('file')嵌入; 两级 chip 骨架(chipbar/subchip)不得复活。
grep -Fq "FileSpaceDefaults" "$UI/views/system/PermCenter.vue" || fail 'PermCenter must embed FileSpaceDefaults as the file domain (2026-11-10 骨架 v3)'
grep -Fq "activePane === 'file'" "$UI/views/system/PermCenter.vue" || fail 'PermCenter must carry an independent file domain pane (activePane file)'
grep -Fq "pc-nav-item" "$UI/views/system/PermCenter.vue" || fail 'PermCenter must use pc-nav grouped domain nav (骨架 v3)'
grep -Fq "授权配置" "$UI/views/system/PermCenter.vue" || fail 'PermCenter nav must group 授权配置 caption'
grep -Fq "核对与审计" "$UI/views/system/PermCenter.vue" || fail 'PermCenter nav must group 核对与审计 caption'
if grep -Eq "pc-chipbar|pc-subchip" "$UI/views/system/PermCenter.vue"; then
  fail '两级 chip 骨架已于 v3 退役(单层六域导航), 不得复活'
fi
grep -Fq "activeTab.value = 'permCenter'" "$UI/views/system/role.vue" || fail 'role.vue jump must land on 系统设置 permCenter tab'
# 日志管理同款收敛(2026-11-05 用户令"日志管理也放到系统设置里面"): 页签按注册码 system:log:view 显隐
grep -Fq "activeTab === 'log'" "$UI/views/system/config.vue" || fail 'config nav must register log item (日志管理收敛, activeTab key)'
grep -Fq "canViewLog" "$UI/views/system/config.vue" || fail 'config.vue log tab must gate by system:log:view (canViewLog)'
grep -Fq "defineProps({ embedded: { type: Boolean, default: false } })" "$UI/views/system/log.vue" || fail 'log.vue must support embedded mode (hide own header in tab)'
if grep -Fq "views/system/log.vue" "$UI/router/index.js"; then
  fail 'router must not load log.vue directly (standalone log page retired 2026-11-05)'
fi
[ -f "$MIG/V2026.11.05.2__merge_log_menu_into_settings.sql" ] || fail 'migration must drop the standalone log menu node'
# 日志查看码注册表回归(.05.2 删页面节点会连带删码唯一载体, .05.3 按按钮行先例回注册, 防矩阵掉行/页签死码)
grep -Fq "'system:log:view'" "$MIG/V2026.11.05.3__reregister_log_view_code.sql" || fail 'migration must re-register system:log:view as permission row'
grep -Fq "WHERE NOT EXISTS (SELECT 1 FROM \`sys_menu\` x WHERE x.permission = 'system:log:view')" "$MIG/V2026.11.05.3__reregister_log_view_code.sql" || fail 'log view code re-registration must be idempotent'
# 收口反钉: 系统设置页除权限中心整页收敛外, 不得零散承载权限/公海可写组件
if grep -Eq "PermScopeManager|PermMatrixManager|SeaConfigManager" "$UI/views/system/config.vue"; then
  fail 'config.vue must not host permission/sea config directly (only via embedded PermCenter)'
fi
# 收口反钉: 角色管理页不得再有可写功能勾选保存链
if grep -Fq "handleSavePerm" "$UI/views/system/role.vue"; then
  fail 'role.vue perm dialog must be read-only (no handleSavePerm; writable entry = PermCenter)'
fi
grep -Fq "去权限中心配置" "$UI/views/system/role.vue" || fail 'role.vue must offer jump to PermCenter'
# 【2026-12-29 D2】角色 CRUD API 封旧写通道：menuIds/orgIds/dataScope 400 拒收；旧 PUT /{id}/orgs 停用（不写 sys_role_org）
grep -Fq 'LEGACY_PERM_FIELDS_DISABLED' "$BE/com/aigicrm/module/system/service/SysRoleFacade.java" || fail 'SysRoleFacade 缺旧权限写字段拒绝文案'
grep -Fq 'role.getMenuIds() != null || role.getOrgIds() != null || role.getDataScope() != null' "$BE/com/aigicrm/module/system/service/SysRoleFacade.java" || fail 'SysRoleFacade 未拒绝 menuIds/orgIds/dataScope 旧写字段'
grep -Fq 'LEGACY_ORG_WRITE_DISABLED' "$BE/com/aigicrm/module/system/service/SysRoleFacade.java" || fail 'SysRoleFacade 未停用旧组织集合写入口'
if grep -Fq "roleService.updateOrgs(id, orgIds)" "$BE/com/aigicrm/module/system/service/SysRoleFacade.java"; then
  fail 'SysRoleFacade.updateOrgs 仍写旧表 sys_role_org（D2 已停用）'
fi
# 【2026-12-29 D1】新建模块必须自动写 perm.read.<module>=new 并清读模式缓存（否则运行期走旧轨、勾选范围不生效）
grep -Fq 'ensureReadModeNew(code)' "$BE/com/aigicrm/module/system/service/PermMetaService.java" || fail 'PermMetaService.createModule 未写读开关 new（D1）'
grep -Fq 'READ_SWITCH_PREFIX + moduleCode' "$BE/com/aigicrm/module/system/service/PermMetaService.java" || fail 'PermMetaService 未使用 READ_SWITCH_PREFIX 写 perm.read.<module>（D1）'
grep -Fq 'evictReadMode()' "$BE/com/aigicrm/module/system/service/PermMetaService.java" || fail 'PermMetaService 新建模块后未清读模式缓存（D1）'
# 收口反钉: CategoryManager 不再承载激励授权区块
if grep -Fq "revokePerm" "$UI/views/system/CategoryManager.vue"; then
  fail 'CategoryManager must not host incentive grant table (moved to PermCenter)'
fi

# ---- B. customer:finance:edit 拆码 ----
grep -Fq "customer:finance:edit" "$MIG/V2026.11.03.3__customer_finance_edit_permission.sql" || fail 'migration must seed customer:finance:edit'
grep -Fq "customer:finance:edit" "$BE/com/aigicrm/common/engine/CustomerAccessService.java" || fail 'AccessService must consume customer:finance:edit'
grep -Fq '"finance_edit"' "$BE/com/aigicrm/common/engine/CustomerAccessService.java" || fail 'finance branch must resolve scope via action finance_edit'
cnt=$(grep -c "hasAuthority('customer:finance:edit')" "$BE/com/aigicrm/module/customer/controller/CustomerController.java" || true)
# 【死码清理 2026-11-08】逐笔开票/回款 8 个休眠写端点删除后, 存活的财务写端点仅剩
# 阶段总额 POST /{id}/stage-amounts(1 处三通道注解); 下限 9 → 1
[ "$cnt" -ge 1 ] || fail "CustomerController stage-amounts endpoint must carry customer:finance:edit three-channel annotation, found $cnt"
grep -Fq "customer:finance:edit" "$MP/pages/customer/finance/form/index.js" || fail 'MP finance form gate must accept customer:finance:edit'
grep -Fq "customer:finance:edit" "$MP/pages/customer/finance/index.js" || fail 'MP finance page gate must accept customer:finance:edit'

# ---- C. 公海名单按角色引用 ----
grep -Fq "edit_role_ids" "$MIG/V2026.11.03.4__sea_pool_role_refs.sql" || fail 'migration must add sea role-ref columns'
grep -Fq "editRoleIds" "$BE/com/aigicrm/module/sea/entity/BizSeaConfig.java" || fail 'BizSeaConfig must map editRoleIds'
grep -Fq "selectRolesByUserId" "$BE/com/aigicrm/module/sea/service/SeaConfigService.java" || fail 'isInScope must match user roles (selectRolesByUserId)'
grep -Fq "getEditRoleIds" "$BE/com/aigicrm/module/sea/service/SeaConfigService.java" || fail 'hasPoolPerm must pass role ref columns'
grep -Fq "roleField" "$UI/views/system/SeaConfigManager.vue" || fail 'SeaConfigManager sections must carry roleField'
grep -Fq "按角色引用" "$UI/views/system/SeaConfigManager.vue" || fail 'SeaConfigManager must expose role multi-select'

# ---- D. 激励授权按角色批量 ----
grep -Fq 'body.get("roleIds")' "$BE/com/aigicrm/module/incentive/controller/IncentivePermissionController.java" || fail 'grant must expand roleIds to members'
grep -Fq "grantRoleIds" "$UI/composables/usePermissionData.js" || fail 'grant dialog state must carry grantRoleIds'

# ---- E. 生效预览 + 审计 ----
[ -f "$BE/com/aigicrm/module/system/controller/PermCenterController.java" ] || fail 'PermCenterController must exist'
grep -Fq "/preview" "$BE/com/aigicrm/module/system/controller/PermCenterController.java" || fail 'preview endpoint missing'
grep -Fq "loadUserByUsername" "$BE/com/aigicrm/module/system/service/PermCenterService.java" || fail 'preview must rebuild target user via UserDetailsServiceImpl (same chain as auth)'
grep -Fq "hasPoolPerm" "$BE/com/aigicrm/module/system/service/PermCenterService.java" || fail 'preview must include sea pool verdicts'
grep -Fq "countByScopeFor" "$BE/com/aigicrm/module/customer/service/CustomerService.java" || fail 'CustomerService must expose countByScopeFor(target)'
grep -Fq "recordScopeVersion" "$BE/com/aigicrm/module/system/service/RolePermScopeService.java" || fail 'scope changes must record sys_rule_version'
grep -Fq "recordGrantVersion" "$BE/com/aigicrm/module/incentive/controller/IncentivePermissionController.java" || fail 'grant/revoke must record sys_rule_version'

# ---- F. 四项激励独立数据范围(2026-11-05 用户拍板 B) ----
grep -Fq "'incentive:stats:view': { module: 'incentive', action: 'stats_view' }" "$UI/views/system/PermScopeManager.vue" || fail 'PermScopeManager must map incentive:stats:view to (incentive,stats_view) scope target'
# 【PERM-CODE-TIER-DELTA-20261215】排行改读独立档 rank_view(用户 12-15 答复第 5 条: 两个码各选各的档位), 不再与统计共用 stats_view
grep -Fq "'incentive:rank:view': { module: 'incentive', action: 'rank_view' }" "$UI/views/system/PermScopeManager.vue" || fail 'PermScopeManager must map incentive:rank:view to its own (incentive,rank_view) scope target'
grep -Fq "'incentive:rank:view': { module: 'incentive', action: 'stats_view' }" "$UI/views/system/PermScopeManager.vue" && fail 'PermScopeManager must not map incentive:rank:view to the shared stats_view target any more'
# 【2026-11-25 重锚】统计可见范围的解析自 3e53984e 起在 IncentiveStatsService 里, 钉跟着指过去
grep -Fq 'resolveModuleUsers(user, "incentive", "stats_view")' "$BE/com/aigicrm/module/incentive/service/IncentiveStatsService.java" || fail 'IncentiveStatsService stats scope must read (incentive,stats_view) independent action'
grep -Fq 'resolveModuleUsers(user, "incentive", "rank_view")' "$BE/com/aigicrm/module/incentive/service/IncentiveStatsService.java" || fail 'IncentiveStatsService rank scope must read (incentive,rank_view) independent action'
# 【PERM-CODE-TIER-DELTA-20261215 Sonar 清理】这两个模块名在类里是常量(重复字面量 java:S1192): 先钉常量的取值, 再钉用法
grep -Fq 'String LIT_INCENTIVE = "incentive";' "$BE/com/aigicrm/module/system/service/PermCenterService.java" || fail 'PermCenterService.LIT_INCENTIVE must stay "incentive"'
grep -Fq '{LIT_INCENTIVE, "stats_view"' "$BE/com/aigicrm/module/system/service/PermCenterService.java" || fail 'PermCenter preview must include (incentive,stats_view) scope row'
grep -Fq '{LIT_INCENTIVE, "rank_view"' "$BE/com/aigicrm/module/system/service/PermCenterService.java" || fail 'PermCenter preview must include (incentive,rank_view) scope row'
[ -f "$MIG/V2026.11.05.7__incentive_stats_scope_action_backfill.sql" ] || fail 'migration must backfill (statistics,view) rows to (incentive,stats_view)'

# ---- G. 权限一律「权限码 + 数据范围档位」(PERM-CODE-TIER-DELTA-20261215, 用户 12-15 批准开工) ----
# 四个新档位槽: 前端映射 ↔ 后端生效预览, 一一成对
for pair in \
  "'customer:date:edit': { module: 'customer', action: 'date_edit' }|{LIT_CUSTOMER, \"date_edit\"" \
  "'customer:invoice-date:edit': { module: 'customer', action: 'invoice_date_edit' }|{LIT_CUSTOMER, \"invoice_date_edit\"" \
  "'customer:import': { module: 'customer', action: 'import' }|{LIT_CUSTOMER, \"import\"" \
  "'system:user:add': { module: 'system', action: 'user_manage' }|{\"system\", \"user_manage\""; do
  fe="${pair%%|*}"
  be="${pair##*|}"
  grep -Fq "$fe" "$UI/views/system/PermScopeManager.vue" || fail "PermScopeManager must map $fe"
  grep -Fq "$be" "$BE/com/aigicrm/module/system/service/PermCenterService.java" || fail "PermCenter preview must include scope row $be"
done
grep -Fq "'system:user:edit': { module: 'system', action: 'user_manage' }" "$UI/views/system/PermScopeManager.vue" || fail 'PermScopeManager must map system:user:edit to (system,user_manage)'
grep -Fq "'system:user:delete': { module: 'system', action: 'user_manage' }" "$UI/views/system/PermScopeManager.vue" || fail 'PermScopeManager must map system:user:delete to (system,user_manage)'
# 用户管理不再挂「组织管理员」身份: 三个写入口只认功能码, 判定只按档位(按人 / 按部门两路)
grep -Fq "hasAuthority('system:user:add')" "$BE/com/aigicrm/module/system/controller/SysUserController.java" || fail 'create must require system:user:add only'
# 模块名、动作名在类里是常量(重复字面量 java:S1192): 先钉两个常量的取值, 再钉两条判定路径都读这两个常量
grep -Fq 'public static final String MODULE = "system";' "$BE/com/aigicrm/common/scope/UserManageScope.java" || fail 'UserManageScope.MODULE must stay "system"'
grep -Fq 'public static final String ACTION = "user_manage";' "$BE/com/aigicrm/common/scope/UserManageScope.java" || fail 'UserManageScope.ACTION must stay "user_manage"'
grep -Fq '.module(MODULE).action(ACTION)' "$BE/com/aigicrm/common/scope/UserManageScope.java" || fail 'UserManageScope must resolve the (system,user_manage) slot'
grep -Fq 'resolveModuleUsers(user, MODULE, ACTION)' "$BE/com/aigicrm/common/scope/UserManageScope.java" || fail 'UserManageScope person path must read (system,user_manage)'
# 客户导入: 模板里指定的负责人必须在导入人的「客户导入」档位内
grep -Fq 'private static final String LIT_CUSTOMER = "customer";' "$BE/com/aigicrm/common/engine/CustomerAccessService.java" || fail 'CustomerAccessService.LIT_CUSTOMER must stay "customer"'
grep -Fq 'resolveModuleUsers(SecurityUtils.getCurrentUser(), LIT_CUSTOMER, "import")' "$BE/com/aigicrm/common/engine/CustomerAccessService.java" || fail 'import range must read the (customer,import) slot for the current user'
grep -Fq 'assertImportOwnerInRange' "$BE/com/aigicrm/module/customer/listener/CustomerImportListener.java" || fail 'import listener must check the named owner against the importer tier'
# 客户财务管理(finance:manage, 持码不看范围)已废弃: 不得再回到任何入口的授权表达式里
grep -Fq "hasAuthority('finance:manage')" "$BE/com/aigicrm/module/customer/controller/CustomerController.java" && fail 'CustomerController must not grant on the retired code finance:manage'
grep -Fq "public static final Set<String> REQUIRES_ORG_ADMIN = Set.of();" "$BE/com/aigicrm/module/system/service/PermissionMetadataService.java" || fail 'no code may require the org-admin identity any more'
[ -f "$MIG/V2026.12.15.1__perm_code_tier_delta.sql" ] || fail 'migration V2026.12.15.1 (perm code + tier backfill) missing'

echo 'PASS: 统一权限中心契约一致（唯一可写入口=系统设置内权限中心页签/finance:edit 拆码两通道/公海与激励按角色/生效预览/审计入册/码 + 档位四新槽）'
