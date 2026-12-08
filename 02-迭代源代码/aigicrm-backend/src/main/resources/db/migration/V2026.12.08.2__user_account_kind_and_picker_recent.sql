-- 【PERSON-PICKER-DELTA-20261208】服务账号标记 + 选人「最近」小表
-- 背景：系统里有给监控和冒烟用的服务账号（svc_monitor、smoke_sales），它们和真人混在一起出现在所有选人下拉里
--   （BUG-20261207-006）。人员表没有「是不是服务账号」的标记。另外，通用选人组件有「最近」页签，要一张小表记「谁最近选过谁」。
-- 做法：
--   · sys_user 加 account_kind（normal=普通账号 / service=服务账号），默认 normal，存量全部是 normal；
--   · 按账号名把两个服务账号标成 service（按账号名定位，不写行编号；这两个账号名是固定的环境账号）；
--   · 新建 sys_user_pick_recent（谁、选了谁、什么时候；(user_id, picked_user_id) 唯一；每人留几个由应用自己维护）。
-- 加列先到 information_schema 里查，已存在就跳过（与 V2026.12.08.1 同一个写法）。
-- 回滚：DROP TABLE sys_user_pick_recent; ALTER TABLE sys_user DROP COLUMN account_kind。
--   回滚后带 account_kind 字段的应用一查人员表就会报 Unknown column——只能连应用一起回退，不要只回滚库。

-- 一、服务账号标记
SET @col := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND COLUMN_NAME = 'account_kind');
SET @sql := IF(@col = 0,
  'ALTER TABLE sys_user ADD COLUMN account_kind VARCHAR(16) NOT NULL DEFAULT ''normal'' COMMENT ''账号类型：normal=普通账号，service=服务账号（监控、冒烟等，不进选人下拉）''',
  'SELECT ''sys_user.account_kind 已存在''');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

UPDATE sys_user SET account_kind = 'service'
WHERE username IN ('svc_monitor', 'smoke_sales') AND account_kind <> 'service';

-- 二、「最近」小表
CREATE TABLE IF NOT EXISTS `sys_user_pick_recent` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT NOT NULL COMMENT '谁选的（sys_user.id）',
  `picked_user_id` BIGINT NOT NULL COMMENT '被选的人（sys_user.id）',
  `picked_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最近一次选中并确认的时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_pick_recent` (`user_id`, `picked_user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='选人组件「最近」页签：谁最近选过谁（每人留几个由应用自己维护）';
