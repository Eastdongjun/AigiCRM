-- V2026.12.28.9 动作项「动作类型」分类列 category（查看/创建/更新/删除/分享/导出/导入/下载/上传/管理/其他）
-- 依据（用户 2026-12-29）：权限目录 / 授权树按动作类型归类（查看/创建/更新/删除/分享…），每个模块都这样；
--   新增 / 编辑动作项时也可指定动作类型（默认按 action_code 推导，存量按同一规则回填）。
-- 加列先查 information_schema，已存在就跳过（与 V2026.12.08.2 同一写法）；可空 + 回填一次（既有分类值不覆盖）。
SET @col := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_action' AND COLUMN_NAME = 'category');
SET @sql := IF(@col = 0,
  'ALTER TABLE sys_action ADD COLUMN category VARCHAR(20) NULL COMMENT ''动作类型：view/create/update/delete/share/export/import/download/upload/manage/other''',
  'SELECT ''sys_action.category 已存在''');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

UPDATE sys_action SET category = CASE
  WHEN action_code LIKE '%view' THEN 'view'
  WHEN action_code IN ('add','create') OR action_code LIKE '%add' OR action_code LIKE '%create' THEN 'create'
  WHEN action_code = 'edit' OR action_code LIKE '%rename%' OR action_code LIKE '%edit' THEN 'update'
  WHEN action_code LIKE '%delete' OR action_code LIKE '%purge' THEN 'delete'
  WHEN action_code = 'share' THEN 'share'
  WHEN action_code LIKE '%export' THEN 'export'
  WHEN action_code LIKE '%import' THEN 'import'
  WHEN action_code = 'download' THEN 'download'
  WHEN action_code IN ('upload','replace') THEN 'upload'
  WHEN action_code = 'manage' OR action_code LIKE '%manage' THEN 'manage'
  ELSE 'other' END
WHERE category IS NULL;
