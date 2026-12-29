-- V2026.12.28.6 权限中心单一化：ROLE 级 fabushi:file_view 全量展开/重同步（含无旧行的角色按 data_scope 回落）
INSERT INTO sys_perm_grant (tenant_id, subject_type, subject_id, action_code, scope_type, scope_config, anchor, effect)
SELECT 1, 'ROLE', r.role_code, 'fabushi:file_view',
  CASE COALESCE(
        (SELECT s.scope_level FROM role_perm_scope s
          WHERE s.assignee_type='ROLE' AND s.assignee_key=r.role_code AND s.module='fabushi' AND s.action='file_view' ORDER BY s.id LIMIT 1),
        (SELECT s.scope_level FROM role_perm_scope s
          WHERE s.assignee_type='ROLE' AND s.assignee_key=r.role_code AND s.module='*' AND s.action='*' ORDER BY s.id LIMIT 1),
        r.data_scope, 'self')
    WHEN 'all' THEN 'ALL' WHEN 'custom' THEN 'CUSTOM' WHEN 'region' THEN 'MY_REGION_SUB'
    WHEN 'region_only' THEN 'MY_REGION' WHEN 'office' THEN 'MY_OFFICE_SUB' WHEN 'office_only' THEN 'MY_OFFICE'
    WHEN 'dept' THEN 'MY_DEPT_SUB' WHEN 'org_and_children' THEN 'MY_DEPT_SUB' WHEN 'org' THEN 'MY_DEPT'
    WHEN 'team' THEN 'MY_TEAM' WHEN 'direct' THEN 'MY_DIRECT_REPORTS' ELSE 'SELF' END,
  CASE COALESCE(
        (SELECT s.scope_level FROM role_perm_scope s
          WHERE s.assignee_type='ROLE' AND s.assignee_key=r.role_code AND s.module='fabushi' AND s.action='file_view' ORDER BY s.id LIMIT 1),
        (SELECT s.scope_level FROM role_perm_scope s
          WHERE s.assignee_type='ROLE' AND s.assignee_key=r.role_code AND s.module='*' AND s.action='*' ORDER BY s.id LIMIT 1),
        r.data_scope, 'self')
    WHEN 'custom' THEN (
      SELECT JSON_ARRAYAGG(JSON_OBJECT('orgId', o.org_id, 'includeChildren', (o.include_children = 1)))
      FROM perm_scope_org o WHERE o.scope_id = (SELECT s.id FROM role_perm_scope s
        WHERE s.assignee_type='ROLE' AND s.assignee_key=r.role_code AND s.module='fabushi' AND s.action='file_view' ORDER BY s.id LIMIT 1))
    ELSE NULL END,
  COALESCE(
        (SELECT s.anchor FROM role_perm_scope s
          WHERE s.assignee_type='ROLE' AND s.assignee_key=r.role_code AND s.module='fabushi' AND s.action='file_view' ORDER BY s.id LIMIT 1),
        (SELECT s.anchor FROM role_perm_scope s
          WHERE s.assignee_type='ROLE' AND s.assignee_key=r.role_code AND s.module='*' AND s.action='*' ORDER BY s.id LIMIT 1),
        'OWNER'),
  'ALLOW'
FROM sys_role r
WHERE 1 = 1
ON DUPLICATE KEY UPDATE
  scope_type = VALUES(scope_type), scope_config = VALUES(scope_config), anchor = VALUES(anchor), effect = 'ALLOW';
