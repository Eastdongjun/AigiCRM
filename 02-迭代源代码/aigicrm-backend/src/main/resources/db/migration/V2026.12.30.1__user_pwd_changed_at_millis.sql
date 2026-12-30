-- 【AUTH-01 2026-12-30】改密时间改为毫秒精度：
-- 旧列 DATETIME(0) 只存到秒，同秒内改密时旧 token 的 iat（秒级）与新改密时刻取整后相等，
-- 导致旧 token 未被判失效。升为 DATETIME(3) 后配合 token 的 iat_ms 声明做毫秒比对：
-- 同秒改密旧 token 立即失效，同秒内改密后新登录的 token 不被误判。
ALTER TABLE sys_user
  MODIFY COLUMN pwd_changed_at DATETIME(3) NULL;
