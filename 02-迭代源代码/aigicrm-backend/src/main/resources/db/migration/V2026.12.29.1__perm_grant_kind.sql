-- V2026.12.29.1 权限授权行语义拆分：sys_perm_grant.grant_kind（ACTION=个人级动作授权 / SCOPE=仅数据范围覆盖）
-- 背景（2026-12-29 全量检查 P0-2）：
--   sys_perm_grant 的 USER 行既被用来存「个人级动作授权」（按用户页显式勾选动作项 → 拥有该功能码），
--   也被用来存「数据范围覆盖」（按用户改某码范围 → 写 USER 行）。UserDetailsServiceImpl / AuthService
--   把 USER 行 action_code 一律并入 permissions → 范围覆盖行也变成永久功能授权（角色收回该码也收不回）；
--   且 V2026.12.28.1/.5 把旧 role_perm_scope 的 USER `* *` 通配行按 27/29 码展开 → 7 个账号获得角色没有的功能码。
-- 处置：加 grant_kind 列；存量 USER 行全部来自旧轨范围配置的等值迁移/范围覆盖 → 一律 SCOPE；
--       仅 saveGrant 的 grants（按用户页显式勾选动作项）写 ACTION。permissions 只并入 ACTION 行，范围解析仍读全部行。
-- 幂等：加列先查 information_schema；UPDATE 只补 NULL。
SET @col := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_perm_grant' AND COLUMN_NAME = 'grant_kind');
SET @sql := IF(@col = 0,
  'ALTER TABLE sys_perm_grant ADD COLUMN grant_kind VARCHAR(16) NULL COMMENT ''USER 行语义：ACTION=个人级动作授权(计入权限码)，SCOPE=仅数据范围覆盖(不计入权限码)；ROLE 行为 NULL''',
  'SELECT ''sys_perm_grant.grant_kind 已存在''');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

UPDATE sys_perm_grant SET grant_kind = 'SCOPE'
 WHERE subject_type = 'USER' AND grant_kind IS NULL;
