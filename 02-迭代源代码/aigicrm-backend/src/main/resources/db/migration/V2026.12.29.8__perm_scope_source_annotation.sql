-- 【2026-12-29 Phase1】权限码范围来源标注（sys_permission_meta.scope_source / scope_follow_code）
-- 背景：权限中心树此前只有 scope_required 布尔值 → 所有非独立档位码都显示「—（无数据范围）」，
--       其中不少动作实际由另一个槽/专项模型控制（如 task:manage→task:view、file:download→file:view、
--       file:folder:delete→file:delete、score:entry→score:view、system:user:view→system:base:scope、
--       incentive:view→激励专项授权、sea:claim/import→池名单），显示与真实范围不一致。
-- 分类：
--   TIER   = 独立 11 档槽（kernel scope_required=1；树给档位下拉）
--   FOLLOW = 跟随 scope_follow_code 的范围（树显示「跟随 xxx 的数据范围」，不得单独写 scopes）
--   POOL/GRANT/FOLDER = 专项模型（公海池名单/激励专项授权/文件夹权限；树显示说明+直达面板）
--   SELF/ADMIN/FLOW   = 固定语义（仅本人/仅管理员/审批流程节点身份）
--   NONE   = 入口/全局配置/流程动作，无数据范围
ALTER TABLE sys_permission_meta
  ADD COLUMN scope_source varchar(20) NOT NULL DEFAULT 'NONE'
    COMMENT '范围来源：TIER=独立11档槽 FOLLOW=跟随 scope_follow_code POOL/GRANT/FOLDER/SELF/ADMIN/FLOW=专项固定 NONE=全局/配置动作' AFTER scope_mode,
  ADD COLUMN scope_follow_code varchar(100) DEFAULT NULL
    COMMENT 'FOLLOW 时跟随的权限码（如 task:view / system:base:scope）' AFTER scope_source;

-- 1) 独立 11 档槽（kernel scope_required=1 且非视图别名导出）
UPDATE sys_permission_meta SET scope_source='TIER', scope_follow_code=NULL
WHERE code IN (
  'approval:view',
  'customer:date:edit', 'customer:delete', 'customer:edit', 'customer:finance:edit',
  'customer:import', 'customer:invoice-date:edit', 'customer:view',
  'fabushi:file:delete', 'fabushi:file_view', 'fabushi:stats:view',
  'file:acl:manage', 'file:delete', 'file:edit', 'file:folder:manage',
  'file:share', 'file:upload', 'file:version:rollback', 'file:view',
  'incentive:rank:view', 'incentive:stats:view',
  'reminder:view',
  'score:view',
  'sea:view',
  'system:base:scope', 'system:log:view', 'system:user:add', 'system:user:delete', 'system:user:edit',
  'task:view'
);

-- 2) 跟随已有范围（FOLLOW）：树显示「跟随 xxx 的数据范围」，不得单独写 scopes
-- 客户：字段掩码/导出跟随客户查看
UPDATE sys_permission_meta SET scope_source='FOLLOW', scope_follow_code='customer:view'
WHERE code IN ('customer:export', 'contact:view', 'finance:view');
-- 公海：导出跟随公海查看
UPDATE sys_permission_meta SET scope_source='FOLLOW', scope_follow_code='sea:view'
WHERE code = 'sea:export';
-- 任务：管理（建/改/完成/转交/删）按 task:view 槽判
UPDATE sys_permission_meta SET scope_source='FOLLOW', scope_follow_code='task:view'
WHERE code = 'task:manage';
-- 学分：录入校验与导出都走 score:view 可见人员
UPDATE sys_permission_meta SET scope_source='FOLLOW', scope_follow_code='score:view'
WHERE code IN ('score:entry', 'score:manage');
-- 提醒：批量生成到期提醒按 reminder:view 范围过滤客户
UPDATE sys_permission_meta SET scope_source='FOLLOW', scope_follow_code='reminder:view'
WHERE code = 'reminder:ensure';
-- 文件：下载→file:view（叠加文件夹 ACL）；文件夹建/改→manage 槽；文件夹删→delete 槽
UPDATE sys_permission_meta SET scope_source='FOLLOW', scope_follow_code='file:view'
WHERE code = 'file:download';
UPDATE sys_permission_meta SET scope_source='FOLLOW', scope_follow_code='file:folder:manage'
WHERE code IN ('file:folder:create', 'file:folder:rename');
UPDATE sys_permission_meta SET scope_source='FOLLOW', scope_follow_code='file:delete'
WHERE code = 'file:folder:delete';
-- 系统：人员列表/详情、岗位指派沿用基础范围 system:base:scope
UPDATE sys_permission_meta SET scope_source='FOLLOW', scope_follow_code='system:base:scope'
WHERE code IN ('system:user:view', 'system:user:assign');
-- 法布施：统计导出跟随统计看板
UPDATE sys_permission_meta SET scope_source='FOLLOW', scope_follow_code='fabushi:stats:view'
WHERE code = 'fabushi:stats:export';
-- 激励：排行导出跟随激励排行查看
UPDATE sys_permission_meta SET scope_source='FOLLOW', scope_follow_code='incentive:rank:view'
WHERE code IN ('incentive:rank:export', 'incentive:person-rank:export');

-- 3) 专项/固定语义
UPDATE sys_permission_meta SET scope_source='GRANT', scope_follow_code=NULL
WHERE code = 'incentive:view';
UPDATE sys_permission_meta SET scope_source='POOL', scope_follow_code=NULL
WHERE code IN ('sea:claim', 'sea:import');
UPDATE sys_permission_meta SET scope_source='SELF', scope_follow_code=NULL
WHERE code IN ('file:purge', 'file:folder:restore');
UPDATE sys_permission_meta SET scope_source='ADMIN', scope_follow_code=NULL
WHERE code IN ('system:recycle:restore', 'system:recycle:purge', 'system:recycle:export');
UPDATE sys_permission_meta SET scope_source='FLOW', scope_follow_code=NULL
WHERE code IN ('approval:approve', 'approval:reject', 'approval:transfer');

-- 4) 兜底：仍为 NONE 的 scope_required=1 启用码一律记 TIER（防清单漏项；FOLLOW 导出别名已在上一步排除）
UPDATE sys_permission_meta pm
JOIN (SELECT DISTINCT code FROM sys_action WHERE status = 1 AND scope_required = 1) a ON a.code = pm.code
SET pm.scope_source = 'TIER'
WHERE pm.scope_source = 'NONE';
