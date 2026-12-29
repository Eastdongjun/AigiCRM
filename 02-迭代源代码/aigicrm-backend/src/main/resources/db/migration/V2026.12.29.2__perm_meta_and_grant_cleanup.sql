-- V2026.12.29.2 权限中心收尾：补齐缺失元数据 + 清理无意义 grant 噪音（幂等）
-- 1) sys_permission_meta 补齐 5 个在 sys_action 有行但元数据缺失的码（权限目录/依赖校验/adminOnly 读取用）
INSERT IGNORE INTO sys_permission_meta (code, name, type, module, scope_mode, admin_only, requires_org_admin, deprecated, no_endpoint)
VALUES
  ('fabushi:file_view', '法布施文件查看', 'BUTTON', 'fabushi', 'DIRECT', 0, 0, 0, 0),
  ('fabushi:file:delete', '法布施文件删除', 'BUTTON', 'fabushi', 'DIRECT', 0, 0, 0, 0),
  ('sea:export', '公海导出', 'BUTTON', 'sea', 'NONE', 0, 0, 0, 0),
  ('system:base:scope', '基础数据范围', 'BUTTON', 'system', 'NONE', 0, 0, 0, 0),
  ('system:dept:add', '部门新增', 'BUTTON', 'system', 'NONE', 0, 0, 0, 0),
  ('system:dept:delete', '部门删除', 'BUTTON', 'system', 'NONE', 0, 0, 0, 0);
UPDATE sys_permission_meta SET depends_on = 'fabushi:view' WHERE code = 'fabushi:file:delete' AND (depends_on IS NULL OR depends_on = '');
-- 2) 清理非范围码的 grant 行（scope_required=0 的码 scope 语义恒 ALL/no-op，落行只会制造噪音并挡住权限目录删除）
DELETE g FROM sys_perm_grant g JOIN sys_action a ON a.code = g.action_code WHERE a.scope_required <> 1;
-- 3) 清理已不存在角色（删除角色的历史残余）的孤儿 ROLE grant 行
DELETE g FROM sys_perm_grant g WHERE g.subject_type = 'ROLE'
  AND NOT EXISTS (SELECT 1 FROM sys_role r WHERE r.role_code = g.subject_id);
