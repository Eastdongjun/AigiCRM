-- 【PERM-SCOPE-DELTA-20261206 R4】「客户默认共享规则」(customer.auto_share) 下线
-- 背景: 开着 superior 时, 客户列表会把直接下级的客户并进任何档位(含"仅本人"), 与"仅本人=当前个人"冲突;
--   且它只作用于列表、不作用于客户详情/编辑/删除的判定(列表与详情两套口径)。
--   Owner 2026-12-06 拍板: 整张卡片下线, 客户可见范围只来自权限中心显式配置的档位。
-- 代码侧: CustomerScopeService 不再读取本键; 基本设置界面已移除该卡片(不展示、不保存)。
-- 本迁移不改配置值(原值留作留痕), 只把"下线"记进 sys_rule_version 审计, 并把说明改成已下线。
-- 幂等性: 审计只在尚未记录时写一行(NOT EXISTS 防重, 重放不重复); UPDATE 天然幂等。
-- 自然键锚定: config_key, 无硬编码行 id(INV-MIG-001); 不带任何 id 字面量(INV-MIG-002)。
-- ⚠️ 比较两侧显式 COLLATE utf8mb4_general_ci: sys_rule_version 建表只钉 CHARSET 未钉 COLLATE(V2026.09.19.5),
-- MySQL 8 环境默认 0900_ai_ci, 与 sys_config.config_key 的 general_ci 比较会报 "Illegal mix of collations"
-- (2026-12-02 测试服首跑实测抓到, 见 V2026.12.02.1); 双侧显式钉死, 跨版本可移植。

-- ① 审计留痕(只写一次; 现值原样留档)
INSERT INTO sys_rule_version (rule_key, old_value, new_value, remark, operator_name)
SELECT config_key,
       config_value,
       '已下线(后端不读取)',
       'PERM-SCOPE-DELTA-20261206 R4: 客户默认共享规则下线, 客户可见范围只来自权限中心显式配置的档位',
       'flyway:V2026.12.06.1'
FROM sys_config
WHERE config_key = 'customer.auto_share'
  AND NOT EXISTS (
    SELECT 1 FROM sys_rule_version rv
    WHERE rv.rule_key COLLATE utf8mb4_general_ci = sys_config.config_key COLLATE utf8mb4_general_ci
      AND rv.operator_name COLLATE utf8mb4_general_ci = 'flyway:V2026.12.06.1' COLLATE utf8mb4_general_ci
  );

-- ② 说明改成"已下线"(值不动)
UPDATE sys_config
SET description = '已下线(PERM-SCOPE-DELTA-20261206): 后端不再读取; 客户可见范围只来自权限中心显式配置的档位'
WHERE config_key = 'customer.auto_share';
