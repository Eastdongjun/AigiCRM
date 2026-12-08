-- 【MIGRATION-CHAIN-GAP-DELTA-20261208】把「生产库有、迁移链里没有」的索引和触发器补进迁移链
-- 背景：2026-12-08 用迁移链在空库上从头重放，与 12-07 的生产结构快照逐项比对（索引按列的组成比，不看名字），
--   发现下面 13 个对象只在生产库上有——历史上是手工执行的，没有留下迁移。后果：按迁移链建出来的库
--   （空库重放、持续集成、以后的新环境）比生产少 11 个索引和 2 个触发器：相关查询要全表扫，
--   操作日志表也没有「不可改、不可删」的保护。
-- 做法：
--   · 11 个索引：先到 information_schema 里按名字查，已存在就跳过，不存在才建。生产库上这 11 段什么都不做。
--   · 2 个触发器：MySQL 没有「不存在才建」的写法，也不支持把它放进预处理语句，所以照原脚本
--     （sql/migration/20260814/sys-log-immutable-triggers.sql，生产上这两个触发器就是执行它建出来的）先删后建。
--     生产库上它们会按一模一样的定义重建一次。应用没有任何改、删操作日志的代码路径（2026-12-08 逐处查过：
--     只有 LogAspect / SysLogService.log / ExportAuditService / RecycleService 往里写），先删后建之间的空档不会漏进写入。
--     仓库里另外两支触发器迁移（V2026.09.19.1、V2026.09.19.5）也是这个写法，上过生产。
-- 对象的名称、列的顺序、是否唯一、触发器里的话都照生产现状原样照搬，不带任何与数据有关的取值。
-- 有的索引与库里已有的索引列组成相同、只是名字不同（例如 biz_customer 的 idx_cust_dept 与 idx_biz_customer_dept_id）：
--   生产上就是这样，这里照样补齐，不在这里去重——去重要连生产库一起另行裁决（生产库体检 C7）。
-- 不在这一支里的 4 个列（biz_approval.applicant_dept_id / applicant_office_id、sys_dept.dept_level / dept_path）
--   和依赖 dept_path 的索引 idx_dept_path：加列会改变应用读写的内容，另行裁决（生产库体检 C4）。
-- 回滚：在按迁移链新建的库上如需撤销，删掉这 13 个对象即可——但操作日志会退回「可被改删」的状态，不建议。
--   生产库上不需要回滚（索引没动，触发器重建后与原先相同）。
-- 注意：三张组织关系表（sys_org_admin / sys_role_org / sys_user_org）建的是唯一索引，要求表里没有重复的归属行。
--   有重复时这一支会失败并停下，须先人工处理重复行——这是有意的，不自动删数据。

-- =====================================================================
-- 一、11 个索引（已存在就跳过）
-- =====================================================================

-- 1/11 审批节点：按单据取各节点（列表每页按单据编号批量查待办节点）
SET @idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_approval_node'
    AND INDEX_NAME = 'idx_node_approval_status');
SET @sql := IF(@idx = 0,
  'ALTER TABLE biz_approval_node ADD INDEX idx_node_approval_status (approval_id, status, node_order)',
  'SELECT ''idx_node_approval_status 已存在''');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

-- 2/11 审批节点：按审批人取待办（「待我审批」页签）
SET @idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_approval_node'
    AND INDEX_NAME = 'idx_node_approver_status');
SET @sql := IF(@idx = 0,
  'ALTER TABLE biz_approval_node ADD INDEX idx_node_approver_status (approver_id, status)',
  'SELECT ''idx_node_approver_status 已存在''');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

-- 3/11 客户：按归属部门取
SET @idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_customer'
    AND INDEX_NAME = 'idx_cust_dept');
SET @sql := IF(@idx = 0,
  'ALTER TABLE biz_customer ADD INDEX idx_cust_dept (dept_id, deleted)',
  'SELECT ''idx_cust_dept 已存在''');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

-- 4/11 客户：保护期 / 到期相关的扫描（未删除、按状态、按到期日）
SET @idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_customer'
    AND INDEX_NAME = 'idx_cust_expire');
SET @sql := IF(@idx = 0,
  'ALTER TABLE biz_customer ADD INDEX idx_cust_expire (deleted, status, expire_date)',
  'SELECT ''idx_cust_expire 已存在''');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

-- 5/11 客户：按办事处取
SET @idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_customer'
    AND INDEX_NAME = 'idx_cust_office');
SET @sql := IF(@idx = 0,
  'ALTER TABLE biz_customer ADD INDEX idx_cust_office (office_id, deleted)',
  'SELECT ''idx_cust_office 已存在''');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

-- 6/11 客户：按负责人取
SET @idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_customer'
    AND INDEX_NAME = 'idx_cust_owner');
SET @sql := IF(@idx = 0,
  'ALTER TABLE biz_customer ADD INDEX idx_cust_owner (owner_id, deleted)',
  'SELECT ''idx_cust_owner 已存在''');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

-- 7/11 公海池：按客户取在池记录
SET @idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_sea_pool'
    AND INDEX_NAME = 'idx_pool_customer_status');
SET @sql := IF(@idx = 0,
  'ALTER TABLE biz_sea_pool ADD INDEX idx_pool_customer_status (customer_id, status)',
  'SELECT ''idx_pool_customer_status 已存在''');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

-- 8/11 公海池：按池取在池记录（按入池日期）
SET @idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_sea_pool'
    AND INDEX_NAME = 'idx_pool_pool_status');
SET @sql := IF(@idx = 0,
  'ALTER TABLE biz_sea_pool ADD INDEX idx_pool_pool_status (pool_id, status, enter_date)',
  'SELECT ''idx_pool_pool_status 已存在''');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

-- 9/11 组织管理员：一个账号在一个组织只有一行
SET @idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_org_admin'
    AND INDEX_NAME = 'uk_org_admin');
SET @sql := IF(@idx = 0,
  'ALTER TABLE sys_org_admin ADD UNIQUE INDEX uk_org_admin (user_id, org_id)',
  'SELECT ''uk_org_admin 已存在''');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

-- 10/11 角色的组织范围：一个角色在一个组织只有一行
SET @idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role_org'
    AND INDEX_NAME = 'uk_role_org');
SET @sql := IF(@idx = 0,
  'ALTER TABLE sys_role_org ADD UNIQUE INDEX uk_role_org (role_id, org_id)',
  'SELECT ''uk_role_org 已存在''');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

-- 11/11 人员的组织归属：一个账号在一个组织只有一行
SET @idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user_org'
    AND INDEX_NAME = 'uk_user_org');
SET @sql := IF(@idx = 0,
  'ALTER TABLE sys_user_org ADD UNIQUE INDEX uk_user_org (user_id, org_id)',
  'SELECT ''uk_user_org 已存在''');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

-- =====================================================================
-- 二、操作日志不可变（先删后建，与 sql/migration/20260814/sys-log-immutable-triggers.sql 逐字相同）
--   单语句写法，不带 BEGIN...END / DELIMITER：带的话批量执行不报错但不落库（原脚本在生产上实测过）。
-- =====================================================================

DROP TRIGGER IF EXISTS trg_sys_log_no_upd;
CREATE TRIGGER trg_sys_log_no_upd BEFORE UPDATE ON sys_log FOR EACH ROW
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'sys_log 审计日志不可修改';

DROP TRIGGER IF EXISTS trg_sys_log_no_del;
CREATE TRIGGER trg_sys_log_no_del BEFORE DELETE ON sys_log FOR EACH ROW
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'sys_log 审计日志不可删除';
