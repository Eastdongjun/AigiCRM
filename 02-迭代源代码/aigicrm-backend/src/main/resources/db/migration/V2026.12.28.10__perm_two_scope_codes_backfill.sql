-- V2026.12.28.10 权限中心单一化收尾：fabushi:file:delete / file:version:rollback 补齐为 scope_required=1 + 旧 role_perm_scope 存量等值回填
-- 背景：V2026.11.17.2 已把「法布施文件删除」「文件版本回滚」定为「功能码 + 组织范围」并写入 role_perm_scope
--       （admin=all，其余角色=self）；但 V2026.12.28.1 统一补码时统一按 scope_required=0 插入 sys_action，
--       单轨后 AuthorizationService.scopeForUser 对 scope_required=0 直接返回 all → 范围控制失效、且旧范围行未迁。
-- 处置：置 scope_required=1，并把旧槽 (fabushi,file_delete)/(file,version_rollback) 的存量行按统一映射等值回填为 grant。
-- 幂等：UPDATE 可重复执行；INSERT 带 NOT EXISTS。
SET @perm_tenant = 1;

UPDATE sys_action SET scope_required = 1
 WHERE code IN ('fabushi:file:delete', 'file:version:rollback');

INSERT INTO sys_perm_grant (tenant_id, subject_type, subject_id, action_code, scope_type, scope_config, anchor, effect)
SELECT 1, ps.assignee_type, ps.assignee_key, 'fabushi:file:delete',
  CASE ps.scope_level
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
  CASE ps.scope_level WHEN 'custom' THEN (
    SELECT JSON_ARRAYAGG(JSON_OBJECT('orgId', o.org_id, 'includeChildren', (o.include_children = 1)))
    FROM perm_scope_org o WHERE o.scope_id = ps.id) ELSE NULL END,
  COALESCE(ps.anchor, 'OWNER'),
  'ALLOW'
FROM role_perm_scope ps
WHERE ps.module = 'fabushi' AND ps.action = 'file_delete'
  AND ps.assignee_type IN ('ROLE', 'USER', 'POSITION')
  AND NOT EXISTS (
    SELECT 1 FROM sys_perm_grant g
    WHERE g.tenant_id = @perm_tenant AND g.subject_type = ps.assignee_type
      AND g.subject_id = ps.assignee_key AND g.action_code = 'fabushi:file:delete');

INSERT INTO sys_perm_grant (tenant_id, subject_type, subject_id, action_code, scope_type, scope_config, anchor, effect)
SELECT 1, ps.assignee_type, ps.assignee_key, 'file:version:rollback',
  CASE ps.scope_level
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
  CASE ps.scope_level WHEN 'custom' THEN (
    SELECT JSON_ARRAYAGG(JSON_OBJECT('orgId', o.org_id, 'includeChildren', (o.include_children = 1)))
    FROM perm_scope_org o WHERE o.scope_id = ps.id) ELSE NULL END,
  COALESCE(ps.anchor, 'OWNER'),
  'ALLOW'
FROM role_perm_scope ps
WHERE ps.module = 'file' AND ps.action = 'version_rollback'
  AND ps.assignee_type IN ('ROLE', 'USER', 'POSITION')
  AND NOT EXISTS (
    SELECT 1 FROM sys_perm_grant g
    WHERE g.tenant_id = @perm_tenant AND g.subject_type = ps.assignee_type
      AND g.subject_id = ps.assignee_key AND g.action_code = 'file:version:rollback');
