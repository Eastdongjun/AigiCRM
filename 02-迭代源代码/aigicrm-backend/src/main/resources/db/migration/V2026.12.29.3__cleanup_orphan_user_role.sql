-- V2026.12.29.3 权限中心收尾：清理孤儿角色绑定（sys_user_role 指向已不存在用户的残余行）
-- 背景（2026-12-29 全量检查 · 测试库数据卫生）：测试库存在 user_id=501 的 2 行 sys_user_role，
--       对应 sys_user 已不存在（role 也早已删除），属历史夹具/删人未清绑定的残余。
-- 处置：按「用户不存在」精确清理；幂等（可重复执行），不触碰任何有效绑定。
DELETE ur FROM sys_user_role ur
LEFT JOIN sys_user u ON u.id = ur.user_id
WHERE u.id IS NULL;
