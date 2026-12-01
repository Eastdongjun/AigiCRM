-- =====================================================================
-- migration-sys-dict-status-seed-20261201.sql
-- 【客户导出中文化·数据字典 2026-12-01】
-- 目的：
--   1) 补齐 sys_dict_type.module_code 列（2026-11-16 实体已加字段但迁移从未执行，
--      导致 listTypes selectList 带 module_code 直接 500——DictManager 页也因此
--      从未接路由/菜单，属存量断点，本迁移一并修复）；
--   2) 种子三个状态字典类型 + 8 行数据（客户导出状态列中文化的标签单一源）；
--   3) 种子「数据字典」页面菜单（系统管理下，复用 system:config:view 码）。
-- 执行前核对（项目惯例）：
--   SHOW CREATE TABLE sys_dict_type; SHOW CREATE TABLE sys_dict_data;
--   SELECT COUNT(*) FROM sys_menu WHERE path='/system/dict';
-- 幂等性：全部语句带 WHERE NOT EXISTS / INFORMATION_SCHEMA 守护，可重复执行。
-- 执行库：测试库/生产库均适用（发布窗口内经部署流程执行，禁止本地直连生产）。
-- =====================================================================

-- 1. 补 module_code 列（MySQL 8 无 ADD COLUMN IF NOT EXISTS，用 INFORMATION_SCHEMA 守护）
SET @col_exists := (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_dict_type' AND COLUMN_NAME = 'module_code');
SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE sys_dict_type ADD COLUMN module_code VARCHAR(32) NULL COMMENT ''字典模块分类(customer/file/incentive/service/sea/workflow/score/fabushi/statistics/system/common)'' AFTER dict_code',
    'SELECT ''module_code already exists, skip'' AS note');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 存量 13 个字典类型回填分类（按既有语义归类，空值补 'common' 之外的可归类项）
UPDATE sys_dict_type SET module_code = 'score' WHERE dict_code IN ('score_category','score_product','score_range') AND (module_code IS NULL OR module_code = '');
UPDATE sys_dict_type SET module_code = 'customer' WHERE dict_code IN ('dev_type','relationship_depth','industry') AND (module_code IS NULL OR module_code = '');
UPDATE sys_dict_type SET module_code = 'customer' WHERE dict_code LIKE 'core_indicator%' AND (module_code IS NULL OR module_code = '');

-- 2. 种子字典类型（built_in=1 内置，页面不允许删；幂等）
INSERT INTO sys_dict_type (dict_name, dict_code, module_code, status, built_in, remark)
SELECT '客户开发状态', 'customer_status', 'customer', 1, 1, '客户导出状态列标签源(normal/warning/expired/archived)；2026-12-01 客户导出中文化'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_code = 'customer_status');
INSERT INTO sys_dict_type (dict_name, dict_code, module_code, status, built_in, remark)
SELECT '保护状态', 'protection_status', 'customer', 1, 1, '保护状态导出标签源(active)；2026-12-01 客户导出中文化'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_code = 'protection_status');
INSERT INTO sys_dict_type (dict_name, dict_code, module_code, status, built_in, remark)
SELECT '台账状态', 'finance_status', 'customer', 1, 1, '开票/回款台账状态导出标签源(pending/confirmed/voided, PR-18 状态机)；2026-12-01 客户导出中文化'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_code = 'finance_status');

-- 3. 种子字典数据（status=1 启用；幂等：同类型同 dict_value 不重复插）
INSERT INTO sys_dict_data (dict_type_id, dict_label, dict_value, sort_order, status)
SELECT t.id, x.label, x.val, x.sort, 1
FROM sys_dict_type t
JOIN (SELECT 'normal' val, '正常' label, 1 sort UNION ALL
      SELECT 'warning', '预警', 2 UNION ALL
      SELECT 'expired', '已超期', 3 UNION ALL
      SELECT 'archived', '已归档', 4) x
WHERE t.dict_code = 'customer_status'
  AND NOT EXISTS (SELECT 1 FROM sys_dict_data d WHERE d.dict_type_id = t.id AND d.dict_value = x.val);

INSERT INTO sys_dict_data (dict_type_id, dict_label, dict_value, sort_order, status)
SELECT t.id, x.label, x.val, x.sort, 1
FROM sys_dict_type t
JOIN (SELECT 'active' val, '保护期内' label, 1 sort) x
WHERE t.dict_code = 'protection_status'
  AND NOT EXISTS (SELECT 1 FROM sys_dict_data d WHERE d.dict_type_id = t.id AND d.dict_value = x.val);

INSERT INTO sys_dict_data (dict_type_id, dict_label, dict_value, sort_order, status)
SELECT t.id, x.label, x.val, x.sort, 1
FROM sys_dict_type t
JOIN (SELECT 'pending' val, '待确认' label, 1 sort UNION ALL
      SELECT 'confirmed', '已确认', 2 UNION ALL
      SELECT 'voided', '已作废', 3) x
WHERE t.dict_code = 'finance_status'
  AND NOT EXISTS (SELECT 1 FROM sys_dict_data d WHERE d.dict_type_id = t.id AND d.dict_value = x.val);

-- 4. 种子「数据字典」页面菜单（系统管理 id=30 下；复用 system:config:view 码；幂等）
INSERT INTO sys_menu (parent_id, menu_name, menu_type, path, permission, icon, sort_order, visible, status)
SELECT 30, '数据字典', 2, '/system/dict', 'system:config:view', 'Collection', 8, 1, 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE path = '/system/dict' AND permission = 'system:config:view');

-- 5. 执行后断言（应各返回对应行数）
-- SELECT dict_code, module_code FROM sys_dict_type WHERE dict_code IN ('customer_status','protection_status','finance_status');
-- SELECT t.dict_code, d.dict_value, d.dict_label FROM sys_dict_data d JOIN sys_dict_type t ON t.id=d.dict_type_id
--   WHERE t.dict_code IN ('customer_status','protection_status','finance_status') ORDER BY t.dict_code, d.sort_order;
-- SELECT id, menu_name, path FROM sys_menu WHERE path='/system/dict';
