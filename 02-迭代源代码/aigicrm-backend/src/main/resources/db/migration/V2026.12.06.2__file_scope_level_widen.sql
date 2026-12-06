-- 【PERM-SCOPE-DELTA-20261206 R1】文件授权数据范围放开到 11 档: 加宽旧表的档位列
-- 背景: 类型默认授权/例外授权(biz_folder_type_default.scope_level)自 V2026.11.10.4 起只有 10 个字符,
--   放不下 region_only / office_only(11 字符), 所以 12-02 文件域词表停在经典 4 档。Owner 2026-12-06 拍板放开。
-- 现状: 2026-12-06 只读核对, 生产该列现值最长 6 个字符, 只有 region / self / NULL —— 纯加宽, 不改任何值。
-- 兼容: 新表 biz_file_grant.scope_level 自 V2026.11.17.1 起已是 VARCHAR(20); 加宽向后兼容, r12 及更早的代码照常可读。
-- 不带 WHERE、不带任何 id 字面量(INV-MIG-001/002); MODIFY 到同一类型可重放。

ALTER TABLE biz_folder_type_default
    MODIFY COLUMN scope_level VARCHAR(20) NULL
        COMMENT '数据范围档位码: 与 DataScopeType 同一套(custom/region/region_only/office/office_only/dept/org/team/direct/self; NULL=不限)';
