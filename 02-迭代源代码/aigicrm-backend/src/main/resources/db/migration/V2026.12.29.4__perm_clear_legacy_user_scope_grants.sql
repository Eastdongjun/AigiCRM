-- V2026.12.29.4 权限中心单一化：清除旧轨迁移回填产生的 USER 级数据范围覆盖行（完全按角色生效）
-- 背景：
--   V2026.12.28.1/.5 把旧 role_perm_scope 的 USER `* *` 通配行 / 精确行按 27+2 个范围码等值展开成
--   sys_perm_grant 的 USER 级行（V2026.12.29.1 起这些存量 USER 行统一标 grant_kind='SCOPE'）。
--   USER 行优先级高于 ROLE（USER > POSITION > ROLE），因此这些旧轨个人覆盖会让角色在权限中心
--   勾选/改范围后对这些人不生效（"个人配置盖过角色配置"一类问题）。
--   2026-12-29 用户裁决（方案 A）：清除个人级数据范围覆盖，所有人完全跟随角色生效；
--   以后个人级配置只经权限中心「按用户」页显式保存产生（grant_kind='ACTION' 个人动作授权 /
--   grant_kind='SCOPE' 个人范围覆盖）。
-- 口径（通用规则、不点名任何账号）：
--   · 只删 USER 级且非个人动作授权的行（grant_kind IS NULL 或 'SCOPE' → 含迁移回填行与历史范围覆盖）；
--   · 不删 grant_kind='ACTION' 的个人动作授权，不动 ROLE / POSITION 行；
--   · 幂等：重复执行第二次无行可删（结果一致）。
DELETE FROM sys_perm_grant
 WHERE subject_type = 'USER'
   AND (grant_kind IS NULL OR grant_kind = 'SCOPE');
