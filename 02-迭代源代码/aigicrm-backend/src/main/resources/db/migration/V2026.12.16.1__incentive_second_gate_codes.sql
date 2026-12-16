-- ============================================================
-- V2026.12.16.1__incentive_second_gate_codes.sql
-- 【INCENTIVE-SECOND-GATE-DELTA-20261216】激励的两个「第二道闸」各挂一个码(用户 2026-12-16 裁决):
--   1. incentive:category:manage「激励类别管理」: 激励类别的增 / 改 / 删。原来认的是「激励编辑」——那是录激励记录要用的码,
--      生产上销售员 24 个账号都有它, 等于谁都能改全局类别和分值(把类别分值调高再保存一条自己的记录, 分就高了)。
--   2. incentive:grant:manage「激励专项授权」: 给人开 / 收回「查看全部 + 编辑 + 删除」激励记录的能力。原来认的是
--      「系统配置编辑」——生产上销售总监有它, 等于可以给自己开。
-- 本迁移只加行、只改配置(不改表结构, 不动业务数据):
--   · 两个按钮码挂在「四项激励」下(和「激励编辑」同一个父菜单);
--   · 绑定角色: 「激励类别管理」给系统管理员、销售总监、行政(现在能改类别的角色里只去掉销售员);
--                「激励专项授权」只给系统管理员(代码注释本来就是这个意思);
--   · 权限点注册表各补一行(依附 incentive:view, 不需要组织管理员, 不是仅管理员, 不带数据范围档位);
--   · 「激励编辑」(incentive:edit)退役: 换码之后前后端都没有地方认它了(录记录认 incentive:add, 改 / 删自己的记录认
--     incentive:view + 归属判定), 留着一个勾了不生效的码会误导管理员——照 2026-11-27 盘点定的口径和 finance:manage 的做法处理;
--   · 权限版本号全员 +1(登录态里的权限靠版本比对自愈)。
-- 以后要给谁补上 / 收回, 在权限中心勾这个码即可, 立刻生效。
--
-- 上线那一刻(对照生产配置 2026-12-16 只读副本):
--   销售员: 不能再改类别(本次修复的就是这个); 销售总监: 不能再给人开激励专项授权(要保留就在权限中心给他勾);
--   系统管理员、行政: 类别照旧能管; 行政本来就不能开专项授权。
--   「激励编辑」这个码从权限中心消失(它已经不拦任何东西; 生产上 28 个账号持有它, 持有不持有都不影响能做什么)。
--
-- 回滚(人工, 代码回滚后执行):
--   DELETE rm FROM sys_role_menu rm JOIN sys_menu m ON m.id = rm.menu_id
--    WHERE m.permission IN ('incentive:category:manage','incentive:grant:manage');
--   DELETE FROM sys_menu WHERE permission IN ('incentive:category:manage','incentive:grant:manage');
--   DELETE FROM sys_permission_meta WHERE code IN ('incentive:category:manage','incentive:grant:manage');
--   UPDATE sys_menu SET status = 1 WHERE permission = 'incentive:edit';
--   UPDATE sys_action SET status = 1 WHERE code = 'incentive:edit';
--   UPDATE sys_permission_meta SET deprecated = 0 WHERE code = 'incentive:edit';
--   UPDATE sys_user SET perm_version = perm_version + 1;
--   (两处角色绑定都不自动恢复: incentive:edit 原来绑给哪些角色、上线后在权限中心另勾给别人的新码, 都要在权限中心重新勾。)
-- ============================================================

-- ============ 1. 两个按钮码 ============
-- 父菜单按自然键定位(不写数字编号): 「四项激励」这个菜单行本身就是 incentive:view 的载体
INSERT INTO `sys_menu` (`parent_id`, `menu_name`, `menu_type`, `path`, `component`, `permission`,
                        `icon`, `sort_order`, `visible`, `status`, `created_at`)
SELECT p.`id`, '激励类别管理', 3, '', '', 'incentive:category:manage', '', 92, 1, 1, NOW()
FROM `sys_menu` p
WHERE p.`menu_name` = '四项激励' AND p.`menu_type` = 2 AND p.`permission` = 'incentive:view'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` x WHERE x.`permission` = 'incentive:category:manage')
LIMIT 1;

INSERT INTO `sys_menu` (`parent_id`, `menu_name`, `menu_type`, `path`, `component`, `permission`,
                        `icon`, `sort_order`, `visible`, `status`, `created_at`)
SELECT p.`id`, '激励专项授权', 3, '', '', 'incentive:grant:manage', '', 93, 1, 1, NOW()
FROM `sys_menu` p
WHERE p.`menu_name` = '四项激励' AND p.`menu_type` = 2 AND p.`permission` = 'incentive:view'
  AND NOT EXISTS (SELECT 1 FROM `sys_menu` x WHERE x.`permission` = 'incentive:grant:manage')
LIMIT 1;

-- ============ 2. 绑定角色 ============
-- 角色按 role_code 取(不写数字编号); role_code 是文本, 销售总监是 '0'、行政是 '05'、系统管理员是 'admin'
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`id`, m.`id`
FROM `sys_role` r JOIN `sys_menu` m ON m.`permission` = 'incentive:category:manage' AND m.`status` = 1
WHERE r.`role_code` IN ('admin', '0', '05') AND r.`status` = 1
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` x WHERE x.`role_id` = r.`id` AND x.`menu_id` = m.`id`);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`id`, m.`id`
FROM `sys_role` r JOIN `sys_menu` m ON m.`permission` = 'incentive:grant:manage' AND m.`status` = 1
WHERE r.`role_code` = 'admin' AND r.`status` = 1
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` x WHERE x.`role_id` = r.`id` AND x.`menu_id` = m.`id`);

-- ============ 3. 权限点注册表 ============
-- 两个码都依附 incentive:view(勾了管理码必须同时有查看码); 不带数据范围档位(类别和专项授权是全公司的配置)
INSERT INTO `sys_permission_meta`
  (`code`, `name`, `type`, `module`, `parent_code`, `scope_module`, `scope_action`, `scope_mode`,
   `admin_only`, `requires_org_admin`, `deprecated`, `no_endpoint`, `depends_on`)
SELECT m.`permission`, m.`menu_name`, 'BUTTON', 'incentive', 'incentive:view',
       NULL, NULL, 'NONE', 0, 0, 0, 0, 'incentive:view'
FROM `sys_menu` m
WHERE m.`permission` IN ('incentive:category:manage', 'incentive:grant:manage') AND m.`status` = 1
ON DUPLICATE KEY UPDATE
  `parent_code` = VALUES(`parent_code`),
  `depends_on` = VALUES(`depends_on`),
  `admin_only` = VALUES(`admin_only`),
  `requires_org_admin` = VALUES(`requires_org_admin`),
  `deprecated` = VALUES(`deprecated`);

-- ============ 4. 「激励编辑」退役 ============
-- 换码之后前后端都没有地方认它了。照 V2026.12.15.1 退役 finance:manage 的四步: 注册表标废弃、动作注册表停用、
-- 从所有角色解绑(按权限码定位, 不按行编号)、菜单行停用(权限中心和角色授权树都不再出现), 新轨授予表里的存量行一并清掉
UPDATE `sys_permission_meta` SET `deprecated` = 1 WHERE `code` = 'incentive:edit';
UPDATE `sys_action` SET `status` = 0 WHERE `code` = 'incentive:edit';
DELETE rm FROM `sys_role_menu` rm JOIN `sys_menu` m ON m.`id` = rm.`menu_id` WHERE m.`permission` = 'incentive:edit';
UPDATE `sys_menu` SET `status` = 0 WHERE `permission` = 'incentive:edit';
DELETE FROM `sys_perm_grant` WHERE `action_code` = 'incentive:edit';

-- ============ 5. 权限缓存自愈 ============
-- 直改了角色的菜单绑定, 登录态里的权限靠版本比对自愈(V2026.12.15.1 同款)
UPDATE `sys_user` SET perm_version = perm_version + 1;
