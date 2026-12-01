-- 【SEA-EXPORT-DELTA-20261201】公海导出权限码登记 + 公海池状态字典
-- 1) sea:export 按钮权限码: 2026-08-05 设计(sql/migration-20260805-perm-codes.sql §1.3,
--    挂公海管理 parent_id=17 下)但从未在任何库落行; 本迁移走 flyway 正式落行,
--    使其进入双端权限绑定契约的注册表(check-dual-end-permission-binding-contract.sh)。
--    默认绑 admin 角色(1), 其余角色由管理员在权限中心勾选(配置即生效口径)。
-- 2) 公海池状态字典 sea_pool_status: 导出「池状态」列标签单一源,
--    文案与 PC utils/status-maps.js SEA_CLAIM_STATUS 同款(待捞取/审批中/已捞取)。
-- 幂等: 全部 WHERE NOT EXISTS / INSERT IGNORE, 可重复执行。

-- 1. sea:export 按钮权限行(menu_type=3; 父菜单按自然键定位——INV-MIG-001 禁硬编码 id,
--    0805 迁移硬编码 parent_id=17 正是历史教训; sort 98 排在导入 99 前)
INSERT INTO sys_menu (parent_id, menu_name, menu_type, path, permission, icon, sort_order, visible, status)
SELECT p.id, '公海导出', 3, '', 'sea:export', NULL, 98, 1, 1
FROM sys_menu p
WHERE p.menu_name = '公海管理' AND p.menu_type = 2 AND p.permission = 'sea:view'
  AND NOT EXISTS (SELECT 1 FROM sys_menu x WHERE x.permission = 'sea:export');

-- 2. 绑定 admin 角色(按 role_code='admin' 自然键; 绑定语句形状须能被
--    check-permission-binding-coverage.sh 识别——锚点=INSERT INTO sys_role_menu 起 10 行内含码)
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id
FROM sys_role r JOIN sys_menu m ON m.permission = 'sea:export'
WHERE r.role_code = 'admin'
  AND NOT EXISTS (SELECT 1 FROM sys_role_menu rm WHERE rm.role_id = r.id AND rm.menu_id = m.id);

-- 2. 字典类型 sea_pool_status(built_in=1)
INSERT INTO sys_dict_type (dict_name, dict_code, module_code, status, built_in, remark)
SELECT '公海池状态', 'sea_pool_status', 'sea', 1, 1, '公海导出「池状态」列标签源(available/pending_approval/claimed)；SEA-EXPORT-DELTA-20261201'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_code = 'sea_pool_status');

-- 3. 字典数据(与 status-maps.js SEA_CLAIM_STATUS 同文案)
INSERT INTO sys_dict_data (dict_type_id, dict_label, dict_value, sort_order, status)
SELECT t.id, x.label, x.val, x.sort, 1
FROM sys_dict_type t
JOIN (SELECT 'available' val, '待捞取' label, 1 sort UNION ALL
      SELECT 'pending_approval', '审批中', 2 UNION ALL
      SELECT 'claimed', '已捞取', 3) x
WHERE t.dict_code = 'sea_pool_status'
  AND NOT EXISTS (SELECT 1 FROM sys_dict_data d WHERE d.dict_type_id = t.id AND d.dict_value = x.val);
