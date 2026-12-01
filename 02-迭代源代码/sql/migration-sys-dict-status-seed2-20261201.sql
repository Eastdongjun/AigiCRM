-- =====================================================================
-- migration-sys-dict-status-seed2-20261201.sql
-- 【客户导出中文化·数据字典补种 2026-12-01】用户测试环境复检发现三处英文漏网：
--   1) 主表「状态」列: 公海客户 status='sea' 无字典条目 → 原样透出英文;
--   2) 主表「保护状态」列: 种子一只播了 active, 库里实际有
--      active/expired/expiring/normal 四种 → 其余三种透出英文;
--   3) 开票/回款 sheet「来源」列: source='manual' 无字典类型且代码未接翻译。
-- 本迁移补种字典; 「来源」列的代码接线随同批后端( CustomerDetailExportService
-- DICT_LEDGER_SOURCE )发布, 只跑迁移不出中文(缺码透出口径)。
-- 幂等性：全部语句带 WHERE NOT EXISTS，可重复执行；先跑种子一的前提下可直接执行。
-- 执行库：测试库/生产库均适用（发布窗口内经部署流程执行，禁止本地直连生产）。
-- =====================================================================

-- 1. customer_status 补 sea(公海)——状态列在公海客户行透出英文的根因
INSERT INTO sys_dict_data (dict_type_id, dict_label, dict_value, sort_order, status)
SELECT t.id, x.label, x.val, x.sort, 1
FROM sys_dict_type t
JOIN (SELECT 'sea' val, '公海' label, 5 sort) x
WHERE t.dict_code = 'customer_status'
  AND NOT EXISTS (SELECT 1 FROM sys_dict_data d WHERE d.dict_type_id = t.id AND d.dict_value = x.val);

-- 2. protection_status 补齐四种实际取值中的其余三种(active=保护期内 种子一已播)
INSERT INTO sys_dict_data (dict_type_id, dict_label, dict_value, sort_order, status)
SELECT t.id, x.label, x.val, x.sort, 1
FROM sys_dict_type t
JOIN (SELECT 'expiring' val, '即将到期' label, 2 sort UNION ALL
      SELECT 'expired', '已超期', 3 UNION ALL
      SELECT 'normal', '常规', 4) x
WHERE t.dict_code = 'protection_status'
  AND NOT EXISTS (SELECT 1 FROM sys_dict_data d WHERE d.dict_type_id = t.id AND d.dict_value = x.val);

-- 3. 新字典类型 ledger_source(开票/回款 sheet「来源」列标签源)
INSERT INTO sys_dict_type (dict_name, dict_code, module_code, status, built_in, remark)
SELECT '台账来源', 'ledger_source', 'customer', 1, 1, '开票/回款明细 sheet「来源」列标签源(manual=手工录入)；2026-12-01 客户导出中文化补种'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_code = 'ledger_source');

INSERT INTO sys_dict_data (dict_type_id, dict_label, dict_value, sort_order, status)
SELECT t.id, x.label, x.val, x.sort, 1
FROM sys_dict_type t
JOIN (SELECT 'manual' val, '手工录入' label, 1 sort) x
WHERE t.dict_code = 'ledger_source'
  AND NOT EXISTS (SELECT 1 FROM sys_dict_data d WHERE d.dict_type_id = t.id AND d.dict_value = x.val);

-- 4. 执行后断言（应各返回对应行数）
-- SELECT t.dict_code, d.dict_value, d.dict_label FROM sys_dict_data d JOIN sys_dict_type t ON t.id=d.dict_type_id
--   WHERE t.dict_code IN ('customer_status','protection_status','ledger_source') ORDER BY t.dict_code, d.sort_order;
-- 预期: customer_status 5 行(+sea)、protection_status 4 行、ledger_source 1 行(manual=手工录入)。
