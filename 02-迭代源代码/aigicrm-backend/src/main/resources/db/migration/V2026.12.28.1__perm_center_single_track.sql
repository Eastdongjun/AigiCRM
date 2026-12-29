-- V2026.12.28.1 权限中心单一化（PERM-CENTER-UNIFY-DELTA-20261228）
-- 内容（只加行/改配置，不改表结构，不动 role_perm_scope / sys_role_menu）：
--   1) sys_action 补齐：sys_menu 里非空 permission 但 sys_action 无行的 23 个码（scope_required=0）
--   2) sys_perm_grant 全量等值回填（ROLE）：所有角色 × 27 个 scope_required 码，
--      值 = 旧轨现行生效值（角色精确行 → 角色 `* *` 通配行 → sys_role.data_scope → self）
--   3) sys_perm_grant 等值回填（USER）：
--      a) 有 USER 级 `* *` 通配行的用户：按 27 码展开（该用户精确行优先，否则通配行）
--      b) 无通配行但有 USER 精确行的用户：每个精确行按其 (module, action) 映射到范围码写入
--      CUSTOM 的范围写 scope_config（来自 perm_scope_org 原始行，含 includeChildren）
--   4) sys_config：perm.read.<module> = new（10 个有范围码的模块 + statistics）
-- 会话变量 tenant(INV-MIG-001: 避免 WHERE 语境 tenant_id = 数字字面量)
SET @perm_tenant = 1;

-- 幂等：所有 INSERT 前置 NOT EXISTS（按自然键），可重复执行。
-- 映射口径与只读预演一致（evidence 20261228-prod-full-check 29-mig-sim1）：5 角色 ×27=135 行、
-- 7 个 USER 通配 ×27=189 行、17 条 USER 精确行（11 的 7 条 + 43/61/62 各 3 条）。

-- ============ 1. sys_action 补齐（23 码） ============
INSERT INTO sys_action (resource_id, action_code, code, name, scope_required, view_like, audit_level, status)
SELECT r.id,
       REPLACE(REPLACE(SUBSTRING(m.permission, LOCATE(':', m.permission) + 1), ':', '_'), '-', '_'),
       m.permission,
       MIN(m.menu_name),
       0,
       CASE WHEN MIN(m.menu_type) = 2 THEN 1 ELSE 0 END,
       0,
       1
FROM sys_menu m
JOIN sys_resource r
  ON r.module_code = SUBSTRING_INDEX(m.permission, ':', 1)
 AND r.resource_code = CASE
       WHEN m.permission LIKE 'incentive:%' THEN 'incentive_record'
       WHEN m.permission LIKE 'sea:%' THEN 'sea_pool'
       WHEN m.permission LIKE 'score:%' THEN 'score_entry'
       WHEN m.permission LIKE 'file:folder:%' THEN 'folder'
       WHEN m.permission LIKE 'system:dept:%' THEN 'sys_dept'
       WHEN m.permission LIKE 'system:user:%' THEN 'sys_user'
       WHEN m.permission LIKE 'system:%' THEN 'system_admin'
       ELSE SUBSTRING_INDEX(m.permission, ':', 1)
     END
WHERE m.permission IS NOT NULL AND m.permission <> '' AND m.status = 1
  AND NOT EXISTS (SELECT 1 FROM sys_action a WHERE a.code = m.permission)
GROUP BY r.id, m.permission;

-- ============ 2. ROLE 级 sys_perm_grant 等值回填（全部角色 × 27 码） ============
INSERT INTO sys_perm_grant (tenant_id, subject_type, subject_id, action_code, scope_type, anchor, effect)
SELECT 1, 'ROLE', r.role_code, c.code,
  CASE COALESCE(
        (SELECT s.scope_level FROM role_perm_scope s
          WHERE s.assignee_type = 'ROLE' AND s.assignee_key = r.role_code
            AND s.module = c.m AND s.action = c.a ORDER BY s.id LIMIT 1),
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
            AND s.module = c.m AND s.action = c.a ORDER BY s.id LIMIT 1),
        (SELECT s.anchor FROM role_perm_scope s
          WHERE s.assignee_type = 'ROLE' AND s.assignee_key = r.role_code
            AND s.module = '*' AND s.action = '*' ORDER BY s.id LIMIT 1),
        'OWNER'),
  'ALLOW'
FROM sys_role r
CROSS JOIN (
  SELECT 'approval:view' AS code, 'approval' AS m, 'view' AS a
  UNION ALL SELECT 'customer:view', 'customer', 'view'
  UNION ALL SELECT 'customer:edit', 'customer', 'edit'
  UNION ALL SELECT 'customer:delete', 'customer', 'delete'
  UNION ALL SELECT 'customer:export', 'customer', 'export'
  UNION ALL SELECT 'customer:import', 'customer', 'import'
  UNION ALL SELECT 'customer:date:edit', 'customer', 'date_edit'
  UNION ALL SELECT 'customer:finance:edit', 'customer', 'finance_edit'
  UNION ALL SELECT 'customer:invoice-date:edit', 'customer', 'invoice_date_edit'
  UNION ALL SELECT 'fabushi:stats:view', 'fabushi', 'stats_view'
  UNION ALL SELECT 'file:view', 'file', 'view'
  UNION ALL SELECT 'file:upload', 'file', 'manage'
  UNION ALL SELECT 'file:edit', 'file', 'manage'
  UNION ALL SELECT 'file:share', 'file', 'manage'
  UNION ALL SELECT 'file:folder:manage', 'file', 'manage'
  UNION ALL SELECT 'file:acl:manage', 'file', 'manage'
  UNION ALL SELECT 'file:delete', 'file', 'delete'
  UNION ALL SELECT 'incentive:stats:view', 'incentive', 'stats_view'
  UNION ALL SELECT 'incentive:rank:view', 'incentive', 'rank_view'
  UNION ALL SELECT 'reminder:view', 'reminder', 'view'
  UNION ALL SELECT 'score:view', 'score', 'view'
  UNION ALL SELECT 'sea:view', 'sea', 'view'
  UNION ALL SELECT 'task:view', 'task', 'view'
  UNION ALL SELECT 'system:log:view', 'system', 'view'
  UNION ALL SELECT 'system:user:add', 'system', 'user_manage'
  UNION ALL SELECT 'system:user:edit', 'system', 'user_manage'
  UNION ALL SELECT 'system:user:delete', 'system', 'user_manage'
) c
WHERE NOT EXISTS (
  SELECT 1 FROM sys_perm_grant g
  WHERE g.tenant_id = @perm_tenant AND g.subject_type = 'ROLE'
    AND g.subject_id = r.role_code AND g.action_code = c.code);

-- ============ 3a. USER 级（有 `* *` 通配行）按 27 码展开 ============
INSERT INTO sys_perm_grant (tenant_id, subject_type, subject_id, action_code, scope_type, anchor, scope_config, effect)
SELECT 1, 'USER', w.assignee_key, c.code,
  CASE COALESCE(
        (SELECT s.scope_level FROM role_perm_scope s
          WHERE s.assignee_type = 'USER' AND s.assignee_key = w.assignee_key
            AND s.module = c.m AND s.action = c.a ORDER BY s.id LIMIT 1),
        w.scope_level)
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
          WHERE s.assignee_type = 'USER' AND s.assignee_key = w.assignee_key
            AND s.module = c.m AND s.action = c.a ORDER BY s.id LIMIT 1),
        w.anchor, 'OWNER'),
  CASE COALESCE(
        (SELECT s.scope_level FROM role_perm_scope s
          WHERE s.assignee_type = 'USER' AND s.assignee_key = w.assignee_key
            AND s.module = c.m AND s.action = c.a ORDER BY s.id LIMIT 1),
        w.scope_level)
    WHEN 'custom' THEN (
      SELECT JSON_ARRAYAGG(JSON_OBJECT(
               'orgId', o.org_id,
               'includeChildren', (o.include_children = 1)))
      FROM perm_scope_org o WHERE o.scope_id = w.id)
    ELSE NULL
  END,
  'ALLOW'
FROM role_perm_scope w
CROSS JOIN (
  SELECT 'approval:view' AS code, 'approval' AS m, 'view' AS a
  UNION ALL SELECT 'customer:view', 'customer', 'view'
  UNION ALL SELECT 'customer:edit', 'customer', 'edit'
  UNION ALL SELECT 'customer:delete', 'customer', 'delete'
  UNION ALL SELECT 'customer:export', 'customer', 'export'
  UNION ALL SELECT 'customer:import', 'customer', 'import'
  UNION ALL SELECT 'customer:date:edit', 'customer', 'date_edit'
  UNION ALL SELECT 'customer:finance:edit', 'customer', 'finance_edit'
  UNION ALL SELECT 'customer:invoice-date:edit', 'customer', 'invoice_date_edit'
  UNION ALL SELECT 'fabushi:stats:view', 'fabushi', 'stats_view'
  UNION ALL SELECT 'file:view', 'file', 'view'
  UNION ALL SELECT 'file:upload', 'file', 'manage'
  UNION ALL SELECT 'file:edit', 'file', 'manage'
  UNION ALL SELECT 'file:share', 'file', 'manage'
  UNION ALL SELECT 'file:folder:manage', 'file', 'manage'
  UNION ALL SELECT 'file:acl:manage', 'file', 'manage'
  UNION ALL SELECT 'file:delete', 'file', 'delete'
  UNION ALL SELECT 'incentive:stats:view', 'incentive', 'stats_view'
  UNION ALL SELECT 'incentive:rank:view', 'incentive', 'rank_view'
  UNION ALL SELECT 'reminder:view', 'reminder', 'view'
  UNION ALL SELECT 'score:view', 'score', 'view'
  UNION ALL SELECT 'sea:view', 'sea', 'view'
  UNION ALL SELECT 'task:view', 'task', 'view'
  UNION ALL SELECT 'system:log:view', 'system', 'view'
  UNION ALL SELECT 'system:user:add', 'system', 'user_manage'
  UNION ALL SELECT 'system:user:edit', 'system', 'user_manage'
  UNION ALL SELECT 'system:user:delete', 'system', 'user_manage'
) c
WHERE w.assignee_type = 'USER' AND w.module = '*' AND w.action = '*'
  AND NOT EXISTS (
    SELECT 1 FROM sys_perm_grant g
    WHERE g.tenant_id = @perm_tenant AND g.subject_type = 'USER'
      AND g.subject_id = w.assignee_key AND g.action_code = c.code);

-- ============ 3b. USER 级（仅精确行、无通配行）按 (module,action) 映射到范围码 ============
INSERT INTO sys_perm_grant (tenant_id, subject_type, subject_id, action_code, scope_type, anchor, scope_config, effect)
SELECT DISTINCT 1, 'USER', u.assignee_key, m2.code,
  CASE u.scope_level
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
  COALESCE(u.anchor, 'OWNER'),
  CASE u.scope_level WHEN 'custom' THEN (
    SELECT JSON_ARRAYAGG(JSON_OBJECT(
             'orgId', o.org_id,
             'includeChildren', (o.include_children = 1)))
    FROM perm_scope_org o WHERE o.scope_id = u.id) ELSE NULL END,
  'ALLOW'
FROM role_perm_scope u
JOIN (
  SELECT 'customer' AS m, 'view' AS a, 'customer:view' AS code
  UNION ALL SELECT 'customer', 'edit', 'customer:edit'
  UNION ALL SELECT 'customer', 'delete', 'customer:delete'
  UNION ALL SELECT 'customer', 'export', 'customer:export'
  UNION ALL SELECT 'customer', 'import', 'customer:import'
  UNION ALL SELECT 'customer', 'date_edit', 'customer:date:edit'
  UNION ALL SELECT 'customer', 'finance_edit', 'customer:finance:edit'
  UNION ALL SELECT 'customer', 'invoice_date_edit', 'customer:invoice-date:edit'
  UNION ALL SELECT 'system', 'user_manage', 'system:user:add'
  UNION ALL SELECT 'system', 'user_manage', 'system:user:edit'
  UNION ALL SELECT 'system', 'user_manage', 'system:user:delete'
) m2 ON m2.m = u.module AND m2.a = u.action
WHERE u.assignee_type = 'USER'
  AND NOT (u.module = '*' AND u.action = '*')
  AND NOT EXISTS (
    SELECT 1 FROM role_perm_scope w
    WHERE w.assignee_type = 'USER' AND w.assignee_key = u.assignee_key
      AND w.module = '*' AND w.action = '*')
  AND NOT EXISTS (
    SELECT 1 FROM sys_perm_grant g
    WHERE g.tenant_id = @perm_tenant AND g.subject_type = 'USER'
      AND g.subject_id = u.assignee_key AND g.action_code = m2.code);

-- ============ 4. 读开关：10 个范围模块 + statistics 切新轨 ============
INSERT INTO sys_config (config_key, config_value, description, updated_at)
SELECT t.k, 'new', '权限中心单一化：数据范围走内核授予表 sys_perm_grant（旧轨 role_perm_scope 已归档）', NOW()
FROM (
  SELECT 'perm.read.approval' AS k
  UNION ALL SELECT 'perm.read.customer'
  UNION ALL SELECT 'perm.read.fabushi'
  UNION ALL SELECT 'perm.read.file'
  UNION ALL SELECT 'perm.read.incentive'
  UNION ALL SELECT 'perm.read.reminder'
  UNION ALL SELECT 'perm.read.score'
  UNION ALL SELECT 'perm.read.sea'
  UNION ALL SELECT 'perm.read.system'
  UNION ALL SELECT 'perm.read.task'
  UNION ALL SELECT 'perm.read.statistics'
) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config c WHERE c.config_key = t.k);
