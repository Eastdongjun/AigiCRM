-- V2026.12.28.8 权限目录元数据归组：联系人(contact) / 财务(finance) 并入客户管理模块(customer)
-- 依据（用户 2026-12-28）：联系人属于客户管理模块的权限；财务·客户的财务查看属于客户管理模块。
-- 仅改模块归属（sys_resource.module_code / sys_permission_meta.module），不改权限码（contact:view / finance:view 不变）、
-- 不改任何授权行、不动 sys_action（仍挂各自 resource_id）。
UPDATE sys_resource SET module_code = 'customer' WHERE module_code IN ('contact', 'finance');
UPDATE sys_permission_meta SET module = 'customer' WHERE module IN ('contact', 'finance');
DELETE FROM sys_perm_module WHERE module_code IN ('contact', 'finance');
