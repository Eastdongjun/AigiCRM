-- ============================================================
-- V2026.12.15.1__perm_code_tier_delta.sql
-- 【PERM-CODE-TIER-DELTA-20261215】权限一律「权限码 + 数据范围档位」: 用户 2026-12-15 裁决六件事。
-- 每个权限是一个可勾选的码; 有数据范围的码在权限中心有自己的档位下拉; 勾了、选了档位, 被勾的人立刻生效。
-- 不按角色写死谁能做, 不挂在「组织管理员」这个身份上, 不让一个码绕过数据范围。
--
-- 本迁移做四件事(只改配置与元数据, 不改表结构, 不动业务数据):
--   1. 权限点注册表 sys_permission_meta: 两个日期码、客户导入从「跟随 / 无范围」改成各有自己的档位;
--      用户新增 / 编辑 / 删除去掉「需组织管理员」; 激励排行查看指向独立档 rank_view; finance:manage 标废弃。
--   2. finance:manage 退役(方案甲): 动作注册表停用、从所有角色解绑、菜单行停用、新轨授予表存量行清掉。
--      录财务一律走「开票回款编辑」(customer:finance:edit) + 它的档位, 或 (客户编辑 ∧ 财务查看 + 编辑范围)。
--   3. 新档位槽的范围行(照 V2026.11.05.7 逐行拷贝 + 按持码补行, 全部幂等):
--      3.1 注册日 / 最近开票日: 每个角色 / 岗位 / 个人现有的「客户·编辑」那一行, 原样拷给这两个新档。
--      3.2 激励·排行: 每个角色 / 岗位 / 个人现有的「激励·统计」那一行, 原样拷给「激励·排行」。
--      3.3 客户导入: 持导入码的角色补 / 改成「本大区及以下(按组织)」——角色数据范围本就是全公司的保持全公司;
--          有个人级默认范围行(* *)的持码人另补一行个人级的同一个档(个人级压过角色级, 不补落不到人身上)。
--      3.4 用户管理: 持三个码中任一个的角色 → 角色数据范围是全公司的补「全公司」, 否则「本大区及以下(按组织)」;
--          有个人级默认范围行的持码人同样另补一行个人级的同一个档。
--      为什么不是一律「本大区及以下」: 销售总监(0)与系统管理员都挂在根部门下、没有大区, 配大区档范围会是空的。
--   4. 新档位槽对应的码在动作注册表里标成「参与数据范围」(scope_required=1), 末尾 perm_version 全员 +1(权限缓存自愈)。
--
-- 上线那一刻的行为(对照生产配置 2026-12-15 只读副本):
--   - 两个日期码: 所有持码人的新档 = 原「客户·编辑」的档, 行为不变(销售员仍只能改自己客户的)。
--   - 激励排行: 新档 = 原「激励·统计」的档, 行为不变。
--   - 客户导入: 行政(05)从「可以把客户导给任何人」变成「只能导给本大区及以下的人」; 销售总监 / 系统管理员不变(全公司)。
--   - 用户管理: 行政从「勾了码也用不了(不是组织管理员)」变成「能管本大区及以下的人」; 销售总监不变(全公司)。
--     组织管理员这个身份不再决定谁能管用户——生产唯一的组织管理员是销售总监, 由角色 0 的「全公司」行覆盖。
--     别的环境里如果有不持这三个码的组织管理员, 上线后不再自动能管用户, 需在权限中心给他勾码、选档。
--   - 客户财务管理: 销售员从「能给任何客户录财务」变成「只能录自己客户的」(开票回款编辑的档)。
--
-- 回滚(人工, 代码回滚后执行):
--   DELETE FROM role_perm_scope WHERE (module='customer' AND action IN ('date_edit','invoice_date_edit'))
--        OR (module='incentive' AND action='rank_view') OR (module='system' AND action='user_manage');
--   -- 3.3a 改过的旧行(customer, import)不自动还原: 改前是没人读的旧配置, 留着无害。
--   UPDATE sys_menu SET status=1 WHERE permission='finance:manage';
--   UPDATE sys_action SET status=1 WHERE code='finance:manage';
--   UPDATE sys_permission_meta SET scope_module=NULL, scope_action=NULL, scope_mode='INHERIT'
--    WHERE code IN ('customer:date:edit','customer:invoice-date:edit');
--   UPDATE sys_permission_meta SET scope_module=NULL, scope_action=NULL, scope_mode='NONE' WHERE code='customer:import';
--   UPDATE sys_permission_meta SET requires_org_admin=1, scope_module=NULL, scope_action=NULL, scope_mode='NONE'
--    WHERE code IN ('system:user:add','system:user:edit','system:user:delete');
--   UPDATE sys_permission_meta SET scope_action='stats_view' WHERE code='incentive:rank:view';
--   UPDATE sys_permission_meta SET deprecated=0 WHERE code='finance:manage';
--   UPDATE sys_action SET scope_required=0 WHERE code IN ('customer:date:edit','customer:invoice-date:edit','customer:import',
--        'system:user:add','system:user:edit','system:user:delete');
--   -- finance:manage 的角色绑定要按权限中心重新勾(按码解绑的, 回滚不自动恢复)。
--   UPDATE sys_user SET perm_version = perm_version + 1;
-- ============================================================

-- ============ 1. 权限点注册表 ============
-- 1.1 七个码挂上真实消费的 (module, action), 让权限中心显示档位下拉; 三个用户码去掉 requires_org_admin。
--     name / type / module / parent_code 取自 sys_menu(各环境菜单名可能不同, 不写死); 已有的行只改下面列出的四列。
INSERT INTO `sys_permission_meta`
  (`code`, `name`, `type`, `module`, `parent_code`, `scope_module`, `scope_action`, `scope_mode`,
   `admin_only`, `requires_org_admin`, `deprecated`, `no_endpoint`, `depends_on`)
SELECT m.`permission`, m.`menu_name`,
       CASE WHEN m.`permission` IN ('customer:date:edit','customer:invoice-date:edit') THEN 'FIELD'
            WHEN m.`menu_type` = 1 THEN 'MENU' ELSE 'BUTTON' END,
       SUBSTRING_INDEX(m.`permission`, ':', 1),
       NULLIF(p.`permission`, ''),
       CASE m.`permission`
         WHEN 'customer:date:edit'        THEN 'customer'
         WHEN 'customer:invoice-date:edit' THEN 'customer'
         WHEN 'customer:import'           THEN 'customer'
         WHEN 'incentive:rank:view'       THEN 'incentive'
         ELSE 'system'
       END,
       CASE m.`permission`
         WHEN 'customer:date:edit'        THEN 'date_edit'
         WHEN 'customer:invoice-date:edit' THEN 'invoice_date_edit'
         WHEN 'customer:import'           THEN 'import'
         WHEN 'incentive:rank:view'       THEN 'rank_view'
         ELSE 'user_manage'
       END,
       'DIRECT', 0, 0, 0, 0,
       CASE m.`permission`
         WHEN 'customer:date:edit'        THEN 'customer:edit'
         WHEN 'customer:invoice-date:edit' THEN 'customer:edit'
         ELSE NULL
       END
  FROM `sys_menu` m
  LEFT JOIN `sys_menu` p ON p.`id` = m.`parent_id`
 WHERE m.`permission` IN ('customer:date:edit','customer:invoice-date:edit','customer:import',
                          'system:user:add','system:user:edit','system:user:delete','incentive:rank:view')
   AND m.`status` = 1
 ON DUPLICATE KEY UPDATE
   `scope_module` = VALUES(`scope_module`),
   `scope_action` = VALUES(`scope_action`),
   `scope_mode` = VALUES(`scope_mode`),
   `requires_org_admin` = VALUES(`requires_org_admin`);

-- 1.2 finance:manage 标废弃(码不再被后端消费; 2.3 停用菜单行后权限中心也不再出现这一行)
UPDATE `sys_permission_meta` SET `deprecated` = 1 WHERE `code` = 'finance:manage';

-- ============ 2. finance:manage 退役(方案甲) ============
-- 2.1 动作注册表停用: 新轨(PermActionRegistry 只读 status=1)不再认这个码
UPDATE `sys_action` SET `status` = 0 WHERE `code` = 'finance:manage';

-- 2.2 从所有角色上解绑(按权限码定位, 不按行 id)
DELETE rm FROM `sys_role_menu` rm
  JOIN `sys_menu` m ON m.`id` = rm.`menu_id`
 WHERE m.`permission` = 'finance:manage';

-- 2.3 菜单行停用: 权限中心、角色授权树都不再出现这一行(SysMenuService 只取 status=1)
UPDATE `sys_menu` SET `status` = 0 WHERE `permission` = 'finance:manage';

-- 2.4 新轨授予表里的存量行(V2026.11.13.3 回填)一并清掉
DELETE FROM `sys_perm_grant` WHERE `action_code` = 'finance:manage';

-- ============ 3. 新档位槽的范围行 ============
-- 3.1 注册日 / 最近开票日: 原样拷「客户·编辑」的档(含 role_code 列——该列 NOT NULL 无默认, 按源行原样复制)
INSERT INTO role_perm_scope (role_code, assignee_type, assignee_key, module, action, scope_level, anchor)
SELECT src.role_code, src.assignee_type, src.assignee_key, 'customer', 'date_edit', src.scope_level, src.anchor
  FROM role_perm_scope src
 WHERE src.module = 'customer' AND src.action = 'edit'
   AND NOT EXISTS (
     SELECT 1 FROM role_perm_scope x
      WHERE x.assignee_type = src.assignee_type AND x.assignee_key = src.assignee_key
        AND x.module = 'customer' AND x.action = 'date_edit');

INSERT INTO role_perm_scope (role_code, assignee_type, assignee_key, module, action, scope_level, anchor)
SELECT src.role_code, src.assignee_type, src.assignee_key, 'customer', 'invoice_date_edit', src.scope_level, src.anchor
  FROM role_perm_scope src
 WHERE src.module = 'customer' AND src.action = 'edit'
   AND NOT EXISTS (
     SELECT 1 FROM role_perm_scope x
      WHERE x.assignee_type = src.assignee_type AND x.assignee_key = src.assignee_key
        AND x.module = 'customer' AND x.action = 'invoice_date_edit');

-- 3.2 激励·排行: 原样拷「激励·统计」的档(两个码此后各选各的档)
INSERT INTO role_perm_scope (role_code, assignee_type, assignee_key, module, action, scope_level, anchor)
SELECT src.role_code, src.assignee_type, src.assignee_key, 'incentive', 'rank_view', src.scope_level, src.anchor
  FROM role_perm_scope src
 WHERE src.module = 'incentive' AND src.action = 'stats_view'
   AND NOT EXISTS (
     SELECT 1 FROM role_perm_scope x
      WHERE x.assignee_type = src.assignee_type AND x.assignee_key = src.assignee_key
        AND x.module = 'incentive' AND x.action = 'rank_view');

-- 3.3 客户导入: 模板里指定的负责人必须在导入人的这一档内(以前只看码)
-- 3.3a 已有的旧配置行: 这个档以前没人读(死配置), 现在生效——数据范围不是全公司的持码角色改成「本大区及以下(按组织)」
UPDATE role_perm_scope r
  JOIN sys_role sr ON sr.`role_code` = r.`assignee_key`
   SET r.`scope_level` = 'region', r.`anchor` = 'ORG'
 WHERE r.`assignee_type` = 'ROLE' AND r.`module` = 'customer' AND r.`action` = 'import'
   AND sr.`data_scope` <> 'all'
   AND EXISTS (
     SELECT 1 FROM sys_role_menu rm
       JOIN sys_menu m ON m.`id` = rm.`menu_id`
      WHERE rm.`role_id` = sr.`id` AND m.`permission` = 'customer:import');

-- 3.3a' 数据范围本就是全公司的持码角色: 库里如果留着这个档的旧行(以前没人读, 可能是很窄的档), 档位一律摆回「全公司」——
--       不然这个档一开始生效, 全公司的角色反而被一行死配置收窄。锚点不动(全公司档与锚点无关, 已经是「全公司」的行保持原样)
UPDATE role_perm_scope r
  JOIN sys_role sr ON sr.`role_code` = r.`assignee_key`
   SET r.`scope_level` = 'all'
 WHERE r.`assignee_type` = 'ROLE' AND r.`module` = 'customer' AND r.`action` = 'import'
   AND sr.`data_scope` = 'all'
   AND EXISTS (
     SELECT 1 FROM sys_role_menu rm
       JOIN sys_menu m ON m.`id` = rm.`menu_id`
      WHERE rm.`role_id` = sr.`id` AND m.`permission` = 'customer:import');

-- 3.3b 还没有行的持码角色补一行(全公司数据范围的角色不补: 没单独配时本来就回落到全公司)
INSERT INTO role_perm_scope (role_code, assignee_type, assignee_key, module, action, scope_level, anchor)
SELECT sr.`role_code`, 'ROLE', sr.`role_code`, 'customer', 'import', 'region', 'ORG'
  FROM sys_role sr
 WHERE sr.`data_scope` <> 'all'
   AND EXISTS (
     SELECT 1 FROM sys_role_menu rm
       JOIN sys_menu m ON m.`id` = rm.`menu_id`
      WHERE rm.`role_id` = sr.`id` AND m.`permission` = 'customer:import')
   AND NOT EXISTS (
     SELECT 1 FROM role_perm_scope x
      WHERE x.`assignee_type` = 'ROLE' AND x.`assignee_key` = sr.`role_code`
        AND x.`module` = 'customer' AND x.`action` = 'import');

-- 3.3c 有个人级默认范围行(* *)的持码人: 个人级压过角色级, 各补一行个人级的同一个档
INSERT INTO role_perm_scope (role_code, assignee_type, assignee_key, module, action, scope_level, anchor)
SELECT w.`role_code`, 'USER', w.`assignee_key`, 'customer', 'import',
       CASE WHEN EXISTS (
              SELECT 1 FROM sys_user_role ur
                JOIN sys_role sr ON sr.`id` = ur.`role_id`
               WHERE ur.`user_id` = w.`assignee_key` AND sr.`data_scope` = 'all')
            THEN 'all' ELSE 'region' END,
       'ORG'
  FROM role_perm_scope w
 WHERE w.`assignee_type` = 'USER' AND w.`module` = '*' AND w.`action` = '*'
   AND EXISTS (
     SELECT 1 FROM sys_user_role ur
       JOIN sys_role_menu rm ON rm.`role_id` = ur.`role_id`
       JOIN sys_menu m ON m.`id` = rm.`menu_id`
      WHERE ur.`user_id` = w.`assignee_key` AND m.`permission` = 'customer:import')
   AND NOT EXISTS (
     SELECT 1 FROM role_perm_scope x
      WHERE x.`assignee_type` = 'USER' AND x.`assignee_key` = w.`assignee_key`
        AND x.`module` = 'customer' AND x.`action` = 'import');

-- 3.4 用户管理: 用户新增 / 编辑 / 删除(以及挂在用户编辑上的交接、调动、回滚)按这一档判
-- 3.4a 持三个码中任一个的启用角色: 数据范围是全公司的补「全公司」, 否则「本大区及以下(按组织)」
INSERT INTO role_perm_scope (role_code, assignee_type, assignee_key, module, action, scope_level, anchor)
SELECT sr.`role_code`, 'ROLE', sr.`role_code`, 'system', 'user_manage',
       CASE WHEN sr.`data_scope` = 'all' THEN 'all' ELSE 'region' END,
       'ORG'
  FROM sys_role sr
 WHERE sr.`status` = 1 AND sr.`role_code` IS NOT NULL
   AND EXISTS (
     SELECT 1 FROM sys_role_menu rm
       JOIN sys_menu m ON m.`id` = rm.`menu_id`
      WHERE rm.`role_id` = sr.`id`
        AND m.`permission` IN ('system:user:add','system:user:edit','system:user:delete'))
   AND NOT EXISTS (
     SELECT 1 FROM role_perm_scope x
      WHERE x.`assignee_type` = 'ROLE' AND x.`assignee_key` = sr.`role_code`
        AND x.`module` = 'system' AND x.`action` = 'user_manage');

-- 3.4b 有个人级默认范围行(* *)的持码人: 各补一行个人级的同一个档
INSERT INTO role_perm_scope (role_code, assignee_type, assignee_key, module, action, scope_level, anchor)
SELECT w.`role_code`, 'USER', w.`assignee_key`, 'system', 'user_manage',
       CASE WHEN EXISTS (
              SELECT 1 FROM sys_user_role ur
                JOIN sys_role sr ON sr.`id` = ur.`role_id`
               WHERE ur.`user_id` = w.`assignee_key` AND sr.`data_scope` = 'all')
            THEN 'all' ELSE 'region' END,
       'ORG'
  FROM role_perm_scope w
 WHERE w.`assignee_type` = 'USER' AND w.`module` = '*' AND w.`action` = '*'
   AND EXISTS (
     SELECT 1 FROM sys_user_role ur
       JOIN sys_role_menu rm ON rm.`role_id` = ur.`role_id`
       JOIN sys_menu m ON m.`id` = rm.`menu_id`
      WHERE ur.`user_id` = w.`assignee_key`
        AND m.`permission` IN ('system:user:add','system:user:edit','system:user:delete'))
   AND NOT EXISTS (
     SELECT 1 FROM role_perm_scope x
      WHERE x.`assignee_type` = 'USER' AND x.`assignee_key` = w.`assignee_key`
        AND x.`module` = 'system' AND x.`action` = 'user_manage');

-- ============ 4. 动作注册表 + 权限缓存自愈 ============
-- 4.1 新档位槽对应的码标成「参与数据范围」(激励排行查看自建表起就是 1)
UPDATE `sys_action` SET `scope_required` = 1
 WHERE `code` IN ('customer:date:edit','customer:invoice-date:edit','customer:import',
                  'system:user:add','system:user:edit','system:user:delete');

-- 4.2 权限缓存自愈(直改库, 登录态里的 scopeConfigs 靠版本比对自愈)
UPDATE sys_user SET perm_version = perm_version + 1;
