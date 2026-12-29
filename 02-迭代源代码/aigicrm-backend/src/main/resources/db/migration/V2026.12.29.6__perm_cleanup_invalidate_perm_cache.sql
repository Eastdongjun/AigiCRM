-- V2026.12.29.6 权限中心单一化收尾：旧轨配置清理后使缓存权限上下文失效（幂等）
-- 背景：V2026.12.29.5 直接清理 role_perm_scope / perm_scope_org / sys_user_org / data_scope_override 等旧配置
--       （迁移不经应用写点，不触发缓存失效），Redis 权限上下文 perm:ctx:* 仍携带清理前的 scopeConfigs /
--       dataScopeOverride，最长残留 TTL 10min（对账旧基线会读到旧范围，表现为清理后仍 diff）。
-- 处置：全量 sys_user.perm_version + 1 → UserDetailsServiceImpl.isCacheFresh 判旧失效，下次请求按新表重建缓存。
-- 幂等：可重复执行（仅再失效一次缓存，无副作用）。
UPDATE sys_user SET perm_version = perm_version + 1;
