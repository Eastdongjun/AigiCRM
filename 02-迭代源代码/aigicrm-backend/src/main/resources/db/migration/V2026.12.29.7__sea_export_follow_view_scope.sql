-- 【2026-12-29】公海导出（sea:export）数据范围对齐客户导出：视图别名跟随 sea:view（公海池名单可见范围）
-- 背景：sea:export 此前 scope_required=0，权限中心树显示「—（无数据范围）」，看似没有范围控制；
--       实际导出走 SeaService.exportList → visiblePoolIds()（与公海列表同一可见池口径）。
-- 对齐 customer:export → customer:view 的既有视图别名设计：
--   ① 动作项置 scope_required=1（树里展示「跟随 sea:view 的数据范围」，不再给假下拉/误显示“无数据范围”）；
--   ② AuthorizationService.VIEW_ALIASES 增加 sea:export → sea:view（运行期范围解析恒读 sea:view 授权）；
--   ③ 给当前已持有 sea:export 的角色补齐与 sea:view 同值的 grant 行（无授权行的角色在权限中心勾选时由 saveGrant 自动补默认行）。
UPDATE sys_action SET scope_required = 1 WHERE code = 'sea:export' AND scope_required <> 1;

INSERT INTO sys_perm_grant (tenant_id, subject_type, subject_id, action_code, scope_type, scope_config, anchor, effect, grant_kind)
SELECT DISTINCT v.tenant_id, v.subject_type, v.subject_id, 'sea:export', v.scope_type, v.scope_config, v.anchor, v.effect, v.grant_kind
FROM sys_perm_grant v
JOIN sys_role r ON r.role_code = v.subject_id
WHERE v.subject_type = 'ROLE'
  AND v.action_code = 'sea:view'
  AND EXISTS (
      SELECT 1 FROM sys_role_menu rm
      JOIN sys_menu m ON m.id = rm.menu_id
      WHERE rm.role_id = r.id AND m.permission = 'sea:export'
  )
  AND NOT EXISTS (
      SELECT 1 FROM sys_perm_grant g
      WHERE g.tenant_id = v.tenant_id
        AND g.subject_type = 'ROLE'
        AND g.subject_id = v.subject_id
        AND g.action_code = 'sea:export'
  );
