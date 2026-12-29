-- V2026.12.28.3 权限中心单一化补充：fabushi|file_view 旧槽登记新轨权限码 + 回填
-- 旧轨 role_perm_scope 有 (fabushi, file_view) 槽（FolderPermissionService.resolveModuleUsers(user,"fabushi","file_view") 消费），
-- 但 sys_action 无对应码 → 双轨守卫 actionCodeOf 返回 null 永远落旧轨。此迁移把该槽登记为 scope_required=1 的码
-- `fabushi:file_view`（slotActionOf 会得到 file_view，codeOf("fabushi","file_view") 即命中），并把旧槽存量行等值回填成 grant。
-- 会话变量 tenant(INV-MIG-001: 避免 WHERE 语境 tenant_id = 数字字面量)
SET @perm_tenant = 1;

-- 幂等；只加行。
INSERT INTO sys_action (resource_id, action_code, code, name, scope_required, view_like, audit_level, status)
SELECT r.id, 'file_view', 'fabushi:file_view', '法布施文件查看', 1, 1, 0, 1
FROM sys_resource r
WHERE r.module_code = 'fabushi' AND r.resource_code = 'fabushi'
  AND NOT EXISTS (SELECT 1 FROM sys_action a WHERE a.code = 'fabushi:file_view');

INSERT INTO sys_perm_grant (tenant_id, subject_type, subject_id, action_code, scope_type, scope_config, anchor, effect)
SELECT 1, ps.assignee_type, ps.assignee_key, 'fabushi:file_view',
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
WHERE ps.module = 'fabushi' AND ps.action = 'file_view'
  AND ps.assignee_type IN ('ROLE', 'USER', 'POSITION')
  AND NOT EXISTS (
    SELECT 1 FROM sys_perm_grant g
    WHERE g.tenant_id = @perm_tenant AND g.subject_type = ps.assignee_type
      AND g.subject_id = ps.assignee_key AND g.action_code = 'fabushi:file_view');
