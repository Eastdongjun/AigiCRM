-- V2026.12.29.5 权限中心单一化收尾：清理已失效的旧轨权限配置（权限配置唯一源 = 权限中心：sys_role_menu + sys_perm_grant）
-- 背景：单轨切换（perm.read.*=new）后旧轨配置不再参与运行时鉴权；2026-12-29 用户口径：
--   「权限都通过权限中心配置；之前旧的、已失效的配置去掉」。
-- 清理（通用规则、不点名任何账号/角色；幂等）：
--   1) 旧轨用户级范围覆盖 role_perm_scope(assignee_type='USER' / 非 ROLE) 及其挂接的 perm_scope_org 行
--      （用户已裁决方案 A：清除个人级范围覆盖，全员随角色；新轨个人配置只经权限中心按用户保存写入 sys_perm_grant）；
--   2) 旧轨角色级行中不再对应任何现行范围码槽位的退役旧码行（customer:add / dashboard:view / score:entry 等）——
--      保留现行范围码的角色行（对账旧基线）与 `* *` 通配行；
--   3) 旧「用户级 custom 授权组织」：sys_user.data_scope_override 置空、sys_user_org / sys_role_org 清空
--      （新轨 CUSTOM 只认 sys_perm_grant.scope_config；生产/测试均无文件授权使用旧 custom 档位）；
--   4) 全部停用且无任何角色/岗位绑定的 sys_permission_rule 旧规则行（sys_role_rule / sys_position_rule 均无绑定）。
-- 不动：sys_role_menu / sys_perm_grant / sys_role.data_scope（/auth/info.dataScope 展示口径）/
--       sys_permission_meta 退役码字典行 / sys_rule_version 审计流水。

DELETE FROM perm_scope_org
 WHERE scope_id IN (SELECT id FROM role_perm_scope WHERE assignee_type <> 'ROLE')
    OR scope_id NOT IN (SELECT id FROM role_perm_scope);

DELETE FROM role_perm_scope WHERE assignee_type <> 'ROLE';

DELETE FROM role_perm_scope
 WHERE assignee_type = 'ROLE'
   AND (COALESCE(module, ''), COALESCE(action, '')) NOT IN (
     ('*', '*'),
     ('customer', 'view'), ('customer', 'edit'), ('customer', 'delete'), ('customer', 'export'),
     ('customer', 'import'), ('customer', 'date_edit'), ('customer', 'finance_edit'), ('customer', 'invoice_date_edit'),
     ('file', 'view'), ('file', 'manage'), ('file', 'delete'), ('file', 'version_rollback'),
     ('fabushi', 'file_delete'), ('fabushi', 'stats_view'), ('fabushi', 'file_view'),
     ('approval', 'view'), ('reminder', 'view'), ('sea', 'view'),
     ('incentive', 'stats_view'), ('incentive', 'rank_view'),
     ('task', 'view'), ('score', 'view'),
     ('system', 'view'), ('system', 'base_scope'), ('system', 'user_manage')
   );

UPDATE sys_user SET data_scope_override = NULL WHERE data_scope_override IS NOT NULL;
DELETE FROM sys_user_org;
DELETE FROM sys_role_org;

DELETE r FROM sys_permission_rule r
 WHERE r.status = 0
   AND NOT EXISTS (SELECT 1 FROM sys_role_rule rr WHERE rr.rule_id = r.id)
   AND NOT EXISTS (SELECT 1 FROM sys_position_rule pr WHERE pr.rule_id = r.id);
