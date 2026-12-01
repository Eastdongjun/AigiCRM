-- ============================================================
-- V2026.11.27.1__triage_menu_codes.sql
-- 【P4.0 2026-11-27】菜单码三态登记落地：废弃/未实现码不再出现在可授权菜单。
--
-- 背景：P1 盘点发现 22 个菜单码不在权限码生成物（见
--   03-阶段/06-测试/02-证据/PERMISSION-MENU-CODES-TRIAGE-20261127.md）。
--   其中 4 个是纯前端门控（fabushi:book:view / fabushi:content:view /
--   incentive:person-rank:export / incentive:rank:export）→ 已补入生成器 FE_ONLY 白名单；
--   system:dept:add / system:dept:delete → 已接到 SysDeptController（add/delete 端点）；
--   其余 16 个为旧码/废弃码/未实现码，仍在 sys_menu 中可被勾选但前后端零消费。
--
-- 本迁移只停用这些菜单行并清角色绑定（不删行，保留字典与审计可追溯）。
-- 幂等：UPDATE 只改 status=1 的行；DELETE 按 permission 锚定，已删绑定自然落空。
-- 回滚：把对应 permission 行的 status 改回 1，并按需恢复角色绑定（不建议）。
-- ============================================================

-- 1) system:dept:add / system:dept:delete 曾被 V2026.11.02.1 当死码删除；
--    P4.0 已接到 SysDeptController，重新登记为可配置按钮码（父行按 permission 锚定，不写死 id）。
INSERT INTO `sys_menu` (`parent_id`, `menu_name`, `menu_type`, `path`, `component`, `permission`, `icon`, `sort_order`, `visible`, `status`, `created_at`)
SELECT p.`id`, '部门新增', 3, '', '', 'system:dept:add', '', 12, 1, 1, NOW()
FROM `sys_menu` p
WHERE p.`permission` = 'system:dept:edit' AND p.`menu_type` = 3
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` x WHERE x.`permission` = 'system:dept:add' AND x.`menu_type` = 3)
LIMIT 1;
INSERT INTO `sys_menu` (`parent_id`, `menu_name`, `menu_type`, `path`, `component`, `permission`, `icon`, `sort_order`, `visible`, `status`, `created_at`)
SELECT p.`id`, '部门删除', 3, '', '', 'system:dept:delete', '', 13, 1, 1, NOW()
FROM `sys_menu` p
WHERE p.`permission` = 'system:dept:edit' AND p.`menu_type` = 3
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` x WHERE x.`permission` = 'system:dept:delete' AND x.`menu_type` = 3)
LIMIT 1;
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`id`, m.`id` FROM `sys_role` r
    JOIN `sys_menu` m ON m.`permission` = 'system:dept:add' AND m.`menu_type` = 3
WHERE r.`role_code` = 'admin'
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` x WHERE x.`role_id` = r.`id` AND x.`menu_id` = m.`id`);
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`id`, m.`id` FROM `sys_role` r
    JOIN `sys_menu` m ON m.`permission` = 'system:dept:delete' AND m.`menu_type` = 3
WHERE r.`role_code` = 'admin'
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` x WHERE x.`role_id` = r.`id` AND x.`menu_id` = m.`id`);

-- 2) 停用废弃/未实现菜单行
UPDATE `sys_menu` m
    JOIN (
        SELECT 'contact:manage' AS permission
        UNION ALL SELECT 'customer:share'
        UNION ALL SELECT 'dashboard:view'
        UNION ALL SELECT 'file:manage'
        UNION ALL SELECT 'folder:create'
        UNION ALL SELECT 'folder:delete'
        UNION ALL SELECT 'folder:rename'
        UNION ALL SELECT 'incentive:delete'
        UNION ALL SELECT 'incentive:manage'
        UNION ALL SELECT 'incentive:view-all'
        UNION ALL SELECT 'incentive:view-shared'
        UNION ALL SELECT 'ranking:customer:view'
        UNION ALL SELECT 'score:ranking'
        UNION ALL SELECT 'sea:pool:delete'
        UNION ALL SELECT 'statistics:scoreboard'
        UNION ALL SELECT 'system:menu:edit'
    ) t ON t.permission = m.`permission`
SET m.`status` = 0
WHERE m.`status` = 1;

DELETE rm
FROM `sys_role_menu` rm
    JOIN `sys_menu` m ON m.`id` = rm.`menu_id`
    JOIN (
        SELECT 'contact:manage' AS permission
        UNION ALL SELECT 'customer:share'
        UNION ALL SELECT 'dashboard:view'
        UNION ALL SELECT 'file:manage'
        UNION ALL SELECT 'folder:create'
        UNION ALL SELECT 'folder:delete'
        UNION ALL SELECT 'folder:rename'
        UNION ALL SELECT 'incentive:delete'
        UNION ALL SELECT 'incentive:manage'
        UNION ALL SELECT 'incentive:view-all'
        UNION ALL SELECT 'incentive:view-shared'
        UNION ALL SELECT 'ranking:customer:view'
        UNION ALL SELECT 'score:ranking'
        UNION ALL SELECT 'sea:pool:delete'
        UNION ALL SELECT 'statistics:scoreboard'
        UNION ALL SELECT 'system:menu:edit'
    ) t ON t.permission = m.`permission`
WHERE m.`status` = 0;
