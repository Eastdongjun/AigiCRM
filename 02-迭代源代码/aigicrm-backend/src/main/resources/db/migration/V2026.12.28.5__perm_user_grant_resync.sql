-- V2026.12.28.5 权限中心单一化：USER 级既有 grant 行按旧轨现行生效值重同步（ON DUPLICATE KEY UPDATE）
-- 原因：V2026.12.28.1 的 NOT EXISTS 跳过了 2026-11 WP2 回填留下的 USER 行（值已过期），且 28.4 只重同步 ROLE 行。
-- 覆盖：有 USER `* *` 通配行的用户 → 27 范围码 + system:base:scope + fabushi:file_view（精确 USER 行优先，否则通配）；
--       仅 USER 精确行（无通配）的用户 → 精确 (module,action) 映射到范围码（含 fabushi/file_view）。
-- 幂等可重放。
INSERT INTO sys_perm_grant (tenant_id, subject_type, subject_id, action_code, scope_type, scope_config, anchor, effect)
SELECT 1, 'USER', w.assignee_key, c.code,
  CASE COALESCE(
        (SELECT s.scope_level FROM role_perm_scope s
          WHERE s.assignee_type='USER' AND s.assignee_key=w.assignee_key AND s.module=c.m AND s.action=c.a ORDER BY s.id LIMIT 1),
        w.scope_level)
    WHEN 'all' THEN 'ALL' WHEN 'custom' THEN 'CUSTOM' WHEN 'region' THEN 'MY_REGION_SUB'
    WHEN 'region_only' THEN 'MY_REGION' WHEN 'office' THEN 'MY_OFFICE_SUB' WHEN 'office_only' THEN 'MY_OFFICE'
    WHEN 'dept' THEN 'MY_DEPT_SUB' WHEN 'org_and_children' THEN 'MY_DEPT_SUB' WHEN 'org' THEN 'MY_DEPT'
    WHEN 'team' THEN 'MY_TEAM' WHEN 'direct' THEN 'MY_DIRECT_REPORTS' ELSE 'SELF' END,
  CASE COALESCE(
        (SELECT s.scope_level FROM role_perm_scope s
          WHERE s.assignee_type='USER' AND s.assignee_key=w.assignee_key AND s.module=c.m AND s.action=c.a ORDER BY s.id LIMIT 1),
        w.scope_level)
    WHEN 'custom' THEN (
      SELECT JSON_ARRAYAGG(JSON_OBJECT('orgId', o.org_id, 'includeChildren', (o.include_children = 1)))
      FROM perm_scope_org o WHERE o.scope_id = COALESCE(
        (SELECT s.id FROM role_perm_scope s WHERE s.assignee_type='USER' AND s.assignee_key=w.assignee_key
          AND s.module=c.m AND s.action=c.a ORDER BY s.id LIMIT 1), w.id))
    ELSE NULL END,
  COALESCE(
        (SELECT s.anchor FROM role_perm_scope s
          WHERE s.assignee_type='USER' AND s.assignee_key=w.assignee_key AND s.module=c.m AND s.action=c.a ORDER BY s.id LIMIT 1),
        w.anchor, 'OWNER'),
  'ALLOW'
FROM role_perm_scope w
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
  UNION ALL SELECT 'fabushi:file_view', 'fabushi', 'file_view'
) c
WHERE w.assignee_type = 'USER' AND w.module = '*' AND w.action = '*'
ON DUPLICATE KEY UPDATE
  scope_type = VALUES(scope_type), scope_config = VALUES(scope_config), anchor = VALUES(anchor), effect = 'ALLOW';

INSERT INTO sys_perm_grant (tenant_id, subject_type, subject_id, action_code, scope_type, scope_config, anchor, effect)
SELECT DISTINCT 1, 'USER', u.assignee_key, m2.code,
  CASE u.scope_level
    WHEN 'all' THEN 'ALL' WHEN 'custom' THEN 'CUSTOM' WHEN 'region' THEN 'MY_REGION_SUB'
    WHEN 'region_only' THEN 'MY_REGION' WHEN 'office' THEN 'MY_OFFICE_SUB' WHEN 'office_only' THEN 'MY_OFFICE'
    WHEN 'dept' THEN 'MY_DEPT_SUB' WHEN 'org_and_children' THEN 'MY_DEPT_SUB' WHEN 'org' THEN 'MY_DEPT'
    WHEN 'team' THEN 'MY_TEAM' WHEN 'direct' THEN 'MY_DIRECT_REPORTS' ELSE 'SELF' END,
  CASE u.scope_level WHEN 'custom' THEN (
    SELECT JSON_ARRAYAGG(JSON_OBJECT('orgId', o.org_id, 'includeChildren', (o.include_children = 1)))
    FROM perm_scope_org o WHERE o.scope_id = u.id) ELSE NULL END,
  COALESCE(u.anchor, 'OWNER'), 'ALLOW'
FROM role_perm_scope u
JOIN (
  SELECT 'customer' AS m, 'view' AS a, 'customer:view' AS code
  UNION ALL SELECT 'customer', 'edit', 'customer:edit' UNION ALL SELECT 'customer', 'delete', 'customer:delete'
  UNION ALL SELECT 'customer', 'export', 'customer:export' UNION ALL SELECT 'customer', 'import', 'customer:import'
  UNION ALL SELECT 'customer', 'date_edit', 'customer:date:edit' UNION ALL SELECT 'customer', 'finance_edit', 'customer:finance:edit'
  UNION ALL SELECT 'customer', 'invoice_date_edit', 'customer:invoice-date:edit'
  UNION ALL SELECT 'system', 'user_manage', 'system:user:add' UNION ALL SELECT 'system', 'user_manage', 'system:user:edit'
  UNION ALL SELECT 'system', 'user_manage', 'system:user:delete'
  UNION ALL SELECT 'fabushi', 'file_view', 'fabushi:file_view'
) m2 ON m2.m = u.module AND m2.a = u.action
WHERE u.assignee_type = 'USER' AND NOT (u.module = '*' AND u.action = '*')
  AND NOT EXISTS (SELECT 1 FROM role_perm_scope w2 WHERE w2.assignee_type='USER' AND w2.assignee_key=u.assignee_key AND w2.module='*' AND w2.action='*')
ON DUPLICATE KEY UPDATE
  scope_type = VALUES(scope_type), scope_config = VALUES(scope_config), anchor = VALUES(anchor), effect = 'ALLOW';
