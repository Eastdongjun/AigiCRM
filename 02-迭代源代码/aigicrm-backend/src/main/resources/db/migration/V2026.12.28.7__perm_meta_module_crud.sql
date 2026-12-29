-- V2026.12.28.7 权限中心「模块/菜单/动作项」元数据 CRUD：模块表 sys_perm_module
-- 用途：权限中心 模块 → 菜单(sys_resource) → 动作项(sys_action) 树的第一层（模块）可由管理员在页面维护；
--       菜单 / 动作项沿用既有 sys_resource / sys_action（动作项同时补一行 sys_menu 按钮行以便授权绑定生效）。
-- 仅新增一张表 + 幂等种子（现有 13 个模块名与展示顺序；原 PermCenterGrantService.MODULE_LABELS 常量并入本表作为单一来源）。
CREATE TABLE IF NOT EXISTS sys_perm_module (
  module_code VARCHAR(50) PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='权限模块(权限中心树第一层; 可运维维护)';

INSERT IGNORE INTO sys_perm_module (module_code, name, sort_order, status) VALUES
  ('approval', '审批', 10, 1),
  ('contact', '联系人', 20, 1),
  ('customer', '客户管理', 30, 1),
  ('fabushi', '法布施', 40, 1),
  ('file', '文件管理', 50, 1),
  ('finance', '财务', 60, 1),
  ('incentive', '四项激励', 70, 1),
  ('reminder', '提醒', 80, 1),
  ('score', '学分管理', 90, 1),
  ('sea', '公海管理', 100, 1),
  ('statistics', '统计分析', 110, 1),
  ('system', '系统管理', 120, 1),
  ('task', '任务', 130, 1);
