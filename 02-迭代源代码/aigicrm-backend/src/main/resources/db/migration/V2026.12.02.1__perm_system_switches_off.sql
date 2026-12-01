-- 【PERM-SCOPE-DELTA-20261202 Q1】两个系统级数据范围开关下线 + 新轨补「本人及直接下级」档位类型
-- 背景: 「上级看下属」(perm.superior.see.subordinate) 与「组织负责人看本组织」(perm.org.leader.see.org)
--   开着时, 任何查看类档位(含"仅本人")都会额外并入下属链/负责组织子树, 管理员配的"仅本人"不是仅本人
--   (深度检查 E1b-C1/C2 实测)。Owner 2026-12-02 拍板: 可见范围只来自显式配置的档位, 两个开关都关。
-- 代码侧: OrgScopeResolver/AuthorizationService 已不再读取这两键; 基本设置界面已移除开关;
--   本迁移把现值钉为 false(幂等), 并把变更逐键记进 sys_rule_version 审计。
-- 同时: 旧轨新增 direct(本人及直接下级, 1 层) 档, 双写新轨需要对应 scope_type, 补种 MY_DIRECT_REPORTS。
-- 幂等性: 审计只在现值≠false 时写一行(重放不重复); UPDATE 天然幂等; scope_type 用 NOT EXISTS 防重插。
-- 自然键锚定: config_key / code, 无硬编码行 id(INV-MIG-001)。

-- ① 变更前审计留痕(只对现值不是 false 的键写; remark 标明依据)
-- ⚠️ 比较两侧显式 COLLATE utf8mb4_general_ci: sys_rule_version 建表只钉 CHARSET 未钉 COLLATE(V2026.09.19.5),
-- MySQL 8 环境默认 0900_ai_ci, 与 sys_config.config_key 的 general_ci 比较会报 "Illegal mix of collations"
-- (2026-12-02 测试服首跑实测抓出, 同 V2026.11.13.1 的坑); 双侧显式钉死, 跨版本可移植。
INSERT INTO sys_rule_version (rule_key, old_value, new_value, remark, operator_name)
SELECT config_key,
       config_value,
       'false',
       'PERM-SCOPE-DELTA-20261202 Q1: 系统级数据范围开关下线, 可见范围只来自显式配置的档位',
       'flyway:V2026.12.02.1'
FROM sys_config
WHERE config_key IN ('perm.superior.see.subordinate', 'perm.org.leader.see.org')
  AND config_value <> 'false'
  AND NOT EXISTS (
    SELECT 1 FROM sys_rule_version rv
    WHERE rv.rule_key COLLATE utf8mb4_general_ci = sys_config.config_key COLLATE utf8mb4_general_ci
      AND rv.operator_name COLLATE utf8mb4_general_ci = 'flyway:V2026.12.02.1' COLLATE utf8mb4_general_ci
  );

-- ② 两键现值钉为 false(缺行不补插: 代码已不读取, 补插只会留下让人以为还能开的死配置)
UPDATE sys_config
SET config_value = 'false',
    description = '已下线(PERM-SCOPE-DELTA-20261202): 解析器不再读取; 可见范围只来自权限中心显式配置的档位'
WHERE config_key IN ('perm.superior.see.subordinate', 'perm.org.leader.see.org');

-- ③ 新轨档位类型: 本人及直接下级(只 1 层), 与旧轨 direct 一一对应
INSERT INTO sys_scope_type (code, name, sort_order)
SELECT 'MY_DIRECT_REPORTS', '本人及直接下级', 13
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_scope_type WHERE code = 'MY_DIRECT_REPORTS');
