-- V2026.12.28.4 权限中心单一化：ROLE/USER 既有 grant 行按旧轨现行生效值重同步（ON DUPLICATE KEY UPDATE）
-- 原因：V2026.12.28.1 的 NOT EXISTS 会跳过 2026-11 起已存在的 sys_perm_grant 行（旧 WP2 回填值），
--       导致旧轨已变更的范围（如 role 0 全量、role 06 incentive:rank:view 全量）在新轨仍是旧值。
-- 本迁移对 27 个 range 码 + system:base:scope 重算并覆盖；幂等可重放。只改 sys_perm_grant（不删行）。
INSERT INTO sys_perm_grant (tenant_id, subject_type, subject_id, action_code, scope_type, scope_config, anchor, effect)
SELECT 1, 'ROLE', r.role_code, c.code,
  CASE COALESCE(
        (SELECT s.scope_level FROM role_perm_scope s
          WHERE s.assignee_type = 'ROLE' AND s.assignee_key = r.role_code
            AND s.module = c.m AND s.action = c.a ORDER BY s.id LIMIT 1),
        (SELECT s.scope_level FROM role_perm_scope s
          WHERE s.assignee_type = 'ROLE' AND s.assignee_key = r.role_code
            AND s.module = '*' AND s.action = '*' ORDER BY s.id LIMIT 1),
        r.data_scope, 'self')
    WHEN 'all' THEN 'ALL' WHEN 'custom' THEN 'CUSTOM' WHEN 'region' THEN 'MY_REGION_SUB'
    WHEN 'region_only' THEN 'MY_REGION' WHEN 'office' THEN 'MY_OFFICE_SUB' WHEN 'office_only' THEN 'MY_OFFICE'
    WHEN 'dept' THEN 'MY_DEPT_SUB' WHEN 'org_and_children' THEN 'MY_DEPT_SUB' WHEN 'org' THEN 'MY_DEPT'
    WHEN 'team' THEN 'MY_TEAM' WHEN 'direct' THEN 'MY_DIRECT_REPORTS' ELSE 'SELF' END,
  CASE COALESCE(
        (SELECT s.scope_level FROM role_perm_scope s
          WHERE s.assignee_type = 'ROLE' AND s.assignee_key = r.role_code
            AND s.module = c.m AND s.action = c.a ORDER BY s.id LIMIT 1),
        (SELECT s.scope_level FROM role_perm_scope s
          WHERE s.assignee_type = 'ROLE' AND s.assignee_key = r.role_code
            AND s.module = '*' AND s.action = '*' ORDER BY s.id LIMIT 1),
        r.data_scope, 'self')
    WHEN 'custom' THEN (
      SELECT JSON_ARRAYAGG(JSON_OBJECT('orgId', o.org_id, 'includeChildren', (o.include_children = 1)))
      FROM perm_scope_org o WHERE o.scope_id = (
        SELECT s.id FROM role_perm_scope s WHERE s.assignee_type = 'ROLE' AND s.assignee_key = r.role_code
          AND s.module = c.m AND s.action = c.a ORDER BY s.id LIMIT 1))
    ELSE NULL END,
  COALESCE(
        (SELECT s.anchor FROM role_perm_scope s
          WHERE s.assignee_type = 'ROLE' AND s.assignee_key = r.role_code
            AND s.module = c.m AND s.action = c.a ORDER BY s.id LIMIT 1),
        (SELECT s.anchor FROM role_perm_scope s
          WHERE s.assignee_type = 'ROLE' AND s.assignee_key = r.role_code
            AND s.module = '*' AND s.action = '*' ORDER BY s.id LIMIT 1),
        'OWNER'),
  'ALLOW'
FROM sys_role r
CROSS JOIN (
  SELECT 'approval:view' AS code, 'approval' AS m, 'view' AS a
  UNION ALL SELECT 'customer:view', 'customer', 'view' UNION ALL SELECT 'customer:edit', 'customer', 'edit'
  UNION ALL SELECT 'customer:delete', 'customer', 'delete' UNION ALL SELECT 'customer:export', 'customer', 'export'
  UNION ALL SELECT 'customer:import', 'customer', 'import' UNION ALL SELECT 'customer:date:edit', 'customer', 'date_edit'
  UNION ALL SELECT 'customer:finance:edit', 'customer', 'finance_edit' UNION ALL SELECT 'customer:invoice-date:edit', 'customer', 'invoice_date_edit'
  UNION ALL SELECT 'fabushi:stats:view', 'fabushi', 'stats_view'
  UNION ALL SELECT 'file:view', 'file', 'view' UNION ALL SELECT 'file:upload', 'file', 'manage'
  UNION ALL SELECT 'file:edit', 'file', 'manage' UNION ALL SELECT 'file:share', 'file', 'manage'
  UNION ALL SELECT 'file:folder:manage', 'file', 'manage' UNION ALL SELECT 'file:acl:manage', 'file', 'manage'
  UNION ALL SELECT 'file:delete', 'file', 'delete'
  UNION ALL SELECT 'incentive:stats:view', 'incentive', 'stats_view' UNION ALL SELECT 'incentive:rank:view', 'incentive', 'rank_view'
  UNION ALL SELECT 'reminder:view', 'reminder', 'view' UNION ALL SELECT 'score:view', 'score', 'view'
  UNION ALL SELECT 'sea:view', 'sea', 'view' UNION ALL SELECT 'task:view', 'task', 'view'
  UNION ALL SELECT 'system:log:view', 'system', 'view'
  UNION ALL SELECT 'system:user:add', 'system', 'user_manage' UNION ALL SELECT 'system:user:edit', 'system', 'user_manage'
  UNION ALL SELECT 'system:user:delete', 'system', 'user_manage'
  UNION ALL SELECT 'system:base:scope', '*', '*'
) c
WHERE 1 = 1
ON DUPLICATE KEY UPDATE
  scope_type = VALUES(scope_type), scope_config = VALUES(scope_config), anchor = VALUES(anchor), effect = 'ALLOW';
