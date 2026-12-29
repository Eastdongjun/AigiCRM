-- V2026.12.28.2 权限中心单一化补充：专用「基础数据范围」码 system:base:scope
-- 目的：旧轨 resolveVisibleDeptIds / OrgScopeResolver.resolve(SecurityUser) 依赖的“默认数据范围”
--       （USER/ROLE 的 * * 通配行 → 否则 sys_role.data_scope）在单轨里没有全局默认；
--       新增此 scope_required=1 的专用码承接旧默认档，旧默认等值迁成每个角色（及有 USER 通配行的用户）的 grant。
-- 会话变量 tenant(INV-MIG-001: 避免 WHERE 语境 tenant_id = 数字字面量)
SET @perm_tenant = 1;

-- 幂等；只加行。
INSERT INTO sys_action (resource_id, action_code, code, name, scope_required, view_like, audit_level, status)
SELECT r.id, 'base_scope', 'system:base:scope', '基础数据范围', 1, 0, 0, 1
FROM sys_resource r
WHERE r.module_code = 'system' AND r.resource_code = 'system_admin'
  AND NOT EXISTS (SELECT 1 FROM sys_action a WHERE a.code = 'system:base:scope');

-- ROLE 级：旧角色默认（* * 通配行 → sys_role.data_scope → self）
INSERT INTO sys_perm_grant (tenant_id, subject_type, subject_id, action_code, scope_type, anchor, effect)
SELECT 1, 'ROLE', r.role_code, 'system:base:scope',
  CASE COALESCE(
        (SELECT s.scope_level FROM role_perm_scope s
          WHERE s.assignee_type = 'ROLE' AND s.assignee_key = r.role_code
            AND s.module = '*' AND s.action = '*' ORDER BY s.id LIMIT 1),
        r.data_scope, 'self')
    WHEN 'all' THEN 'ALL'
    WHEN 'custom' THEN 'CUSTOM'
    WHEN 'region' THEN 'MY_REGION_SUB'
    WHEN 'region_only' THEN 'MY_REGION'
    WHEN 'office' THEN 'MY_OFFICE_SUB'
    WHEN 'office_only' THEN 'MY_OFFICE'
    WHEN 'dept' THEN 'MY_DEPT_SUB'
    WHEN 'org_and_children' THEN 'MY_DEPT_SUB'
    WHEN 'org' THEN 'MY_DEPT'
    WHEN 'team' THEN 'MY_TEAM'
    WHEN 'direct' THEN 'MY_DIRECT_REPORTS'
    ELSE 'SELF'
  END,
  COALESCE(
        (SELECT s.anchor FROM role_perm_scope s
          WHERE s.assignee_type = 'ROLE' AND s.assignee_key = r.role_code
            AND s.module = '*' AND s.action = '*' ORDER BY s.id LIMIT 1),
        'OWNER'),
  'ALLOW'
FROM sys_role r
WHERE NOT EXISTS (
  SELECT 1 FROM sys_perm_grant g
  WHERE g.tenant_id = @perm_tenant AND g.subject_type = 'ROLE'
    AND g.subject_id = r.role_code AND g.action_code = 'system:base:scope');

-- USER 级：仅有 USER `* *` 通配行的用户（其默认档独立于角色）
INSERT INTO sys_perm_grant (tenant_id, subject_type, subject_id, action_code, scope_type, scope_config, anchor, effect)
SELECT 1, 'USER', w.assignee_key, 'system:base:scope',
  CASE w.scope_level
    WHEN 'all' THEN 'ALL'
    WHEN 'custom' THEN 'CUSTOM'
    WHEN 'region' THEN 'MY_REGION_SUB'
    WHEN 'region_only' THEN 'MY_REGION'
    WHEN 'office' THEN 'MY_OFFICE_SUB'
    WHEN 'office_only' THEN 'MY_OFFICE'
    WHEN 'dept' THEN 'MY_DEPT_SUB'
    WHEN 'org_and_children' THEN 'MY_DEPT_SUB'
    WHEN 'org' THEN 'MY_DEPT'
    WHEN 'team' THEN 'MY_TEAM'
    WHEN 'direct' THEN 'MY_DIRECT_REPORTS'
    ELSE 'SELF'
  END,
  CASE w.scope_level WHEN 'custom' THEN (
    SELECT JSON_ARRAYAGG(JSON_OBJECT('orgId', o.org_id, 'includeChildren', (o.include_children = 1)))
    FROM perm_scope_org o WHERE o.scope_id = w.id) ELSE NULL END,
  COALESCE(w.anchor, 'OWNER'),
  'ALLOW'
FROM role_perm_scope w
WHERE w.assignee_type = 'USER' AND w.module = '*' AND w.action = '*'
  AND NOT EXISTS (
    SELECT 1 FROM sys_perm_grant g
    WHERE g.tenant_id = @perm_tenant AND g.subject_type = 'USER'
      AND g.subject_id = w.assignee_key AND g.action_code = 'system:base:scope');
