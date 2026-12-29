# AIGICRM 数据字典(自动生成)

> 生成时间: 2026-12-29 | 来源: 生产 39.99.35.218 MySQL information_schema
> 共 97 张表。本文件由 scripts/gen-data-dictionary.sh 自动生成,**禁止手改**;库结构变更后重新运行脚本。

## biz_approval 审批记录

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |
| `approval_code` | varchar(30) | NO | NULL |  | 审批编号(P2024-001) |
| `approval_type` | varchar(50) | NO | NULL | MUL | 类型: claim/transfer/extend/storage |
| `applicant_id` | bigint | NO | NULL | MUL | 申请人ID |
| `customer_id` | bigint | YES | NULL | MUL | 关联客户ID |
| `current_node` | varchar(100) | YES | NULL |  | 当前审批节点 |
| `action_after_approve` | varchar(200) | YES | NULL |  | 通过后动作描述 |
| `extra_data` | json | YES | NULL |  | 扩展数据 |
| `status` | varchar(20) | YES | pending | MUL | 状态: pending/reviewing/approved/rejected |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP | MUL |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `applicant_dept_id` | bigint | YES | NULL |  | 提交时申请人部门快照(V10) |
| `applicant_office_id` | bigint | YES | NULL |  | 提交时申请人办事处快照(V10) |

## biz_approval_config 

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `flow_name` | varchar(100) | NO | NULL |  | 流程名称 |
| `flow_type` | varchar(50) | NO | NULL |  | 流程类型 |
| `approver_type` | varchar(20) | YES | NULL |  | 审批人类型 USER/ROLE/DEPT |
| `approver_ids` | varchar(500) | YES | NULL |  | 审批人ID列表 JSON |
| `sign_mode` | varchar(20) | YES | NULL |  | 签署模式 ALL/ANY |
| `sort_order` | int | YES | 0 |  |  |
| `status` | tinyint | YES | 1 |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |

## biz_approval_flow 审批流程定义

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `flow_type` | varchar(50) | NO | NULL |  | 类型: claim/transfer/extend/storage |
| `flow_name` | varchar(100) | YES | NULL |  | 流程名称 |
| `approver_role_id` | bigint | YES | NULL |  | 审批角色ID |
| `sort_order` | int | YES | 0 |  | 审批顺序(多级审批) |
| `status` | tinyint | YES | 1 |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |

## biz_approval_node 审批节点记录

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `approval_id` | bigint | NO | NULL | MUL |  |
| `approver_id` | bigint | NO | NULL | MUL | 审批人ID |
| `node_order` | int | YES | NULL |  | 节点顺序 |
| `action` | varchar(20) | YES | NULL |  | 操作: approve/reject |
| `comment` | varchar(500) | YES | NULL |  | 审批意见 |
| `operated_at` | datetime | YES | NULL |  | 操作时间 |
| `status` | varchar(20) | YES | pending |  | 状态 |
| `config_id` | bigint | YES | NULL |  |  |
| `sign_mode` | varchar(20) | YES | NULL |  |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |

## biz_contact 客户联系人

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `customer_id` | bigint | NO | NULL | MUL | 客户ID |
| `name` | varchar(50) | YES | NULL |  | 姓名 |
| `position` | varchar(50) | YES | NULL |  | 职位 |
| `phone` | varchar(30) | YES | NULL |  | 电话 |
| `remark` | varchar(200) | YES | NULL |  | 备注 |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `deleted` | tinyint | YES | 0 |  |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |

## biz_customer 客户表

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |
| `customer_code` | varchar(20) | NO | NULL |  | 客户编号(C001) |
| `customer_name` | varchar(200) | NO | NULL |  | 订货客户全称 |
| `invoice_name` | varchar(200) | YES | NULL |  | 开票名称 |
| `industry` | varchar(50) | YES | NULL | MUL | 行业 |
| `dev_type` | varchar(50) | YES | NULL |  | 开发类型(成熟/成熟创新/突破) |
| `group_name` | varchar(200) | YES | NULL |  | 所属集团 |
| `branch_company` | varchar(200) | YES | NULL |  | 所属分公司 |
| `unit_name` | varchar(200) | YES | NULL |  | 所属单位 |
| `capacity` | varchar(1024) | YES | NULL |  | 产能(万吨) |
| `province` | varchar(50) | YES | NULL |  | 省 |
| `city` | varchar(50) | YES | NULL |  | 市 |
| `district` | varchar(50) | YES | NULL |  | 区/县 |
| `address` | varchar(500) | YES | NULL |  | 厂址 |
| `has_terminal` | tinyint | YES | 0 |  | 是否终端 0否 1是 |
| `register_date` | date | YES | NULL |  | 注册日 |
| `last_invoice_date` | date | YES | NULL |  | 最近开票日 |
| `expire_date` | date | YES | NULL | MUL | 到期日(360天) |
| `adjust_date` | date | YES | NULL |  | 调整日(180天) |
| `transfer_date` | date | YES | NULL |  | 转移日 |
| `claim_date` | date | YES | NULL |  | 捞取日期(最近一次公海捞取成功日,从未捞取为NULL,多次捞取取最近) |
| `owner_id` | bigint | YES | NULL | MUL | 第一负责人ID |
| `manager_id` | bigint | YES | NULL |  | 管理上级ID |
| `office_id` | bigint | YES | NULL | MUL | 所属办事处ID |
| `dept_id` | bigint | YES | NULL | MUL | 所属部门(任意层级) |
| `region_id` | bigint | YES | NULL | MUL | 所属大区ID(dept_type=2) |
| `remark` | text | YES | NULL |  | 备注 |
| `status` | varchar(20) | YES | normal | MUL | 状态: normal/warning/expired/sea |
| `protection_status` | varchar(20) | YES | active |  | 保护状态: active/expiring/expired |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP | MUL |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `deleted` | tinyint | YES | 0 | MUL |  |
| `relationship_score` | int | YES | 0 |  |  |
| `is_core` | tinyint | YES | 0 |  |  |
| `tags` | varchar(500) | YES | NULL |  |  |
| `group_id` | bigint | YES | NULL |  |  |
| `legal_entity_id` | bigint | YES | NULL |  |  |
| `approved_extend_days` | int | NO | 0 |  | 累计已审批延期天数(只增不减;expireDate=开票推导+本值) |
| `alias` | varchar(200) | YES | NULL |  | 别名/简称/曾用名(搜索命中,查重提示口径同主名) |
| `name_norm` | varchar(100) | YES | NULL |  | 归一化客户名（NFKC/空格折叠/小写/括号统一） |
| `dup_exempt` | tinyint | NO | 0 |  | 1=历史同名豁免（祖父条款），不参与活跃唯一 |
| `deleted_at` | datetime | YES | NULL |  | 删除时间 |
| `deleted_by` | bigint | YES | NULL |  | 删除人 |
| `deleted_reason` | varchar(255) | YES | NULL |  | 删除原因 |
| `delete_source` | varchar(20) | YES | NULL |  | user/migration/system/cleanup |
| `active_name` | varchar(100) | YES | NULL |  | 活跃唯一名；已删/豁免为 NULL（MySQL 唯一索引允许多 NULL） |

## biz_customer_event 客户生命线事件(只增不改)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `tenant_id` | bigint | NO | 1 |  | 租户(插件维护,业务代码不读写) |
| `customer_id` | bigint | NO | NULL | MUL | 客户 |
| `event_type` | varchar(40) | NO | NULL |  | 事件类型 |
| `event_date` | date | NO | NULL |  | 业务日期 |
| `detail` | varchar(300) | YES | NULL |  | 事件说明 |
| `old_value` | varchar(100) | YES | NULL |  | 变更前值 |
| `new_value` | varchar(100) | YES | NULL |  | 变更后值 |
| `created_by` | bigint | YES | NULL |  | 操作人(系统自动事件为NULL) |
| `created_at` | datetime | NO | CURRENT_TIMESTAMP |  |  |

## biz_customer_indicator 

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `customer_id` | bigint | NO | NULL | UNI |  |
| `indicator_02` | int | YES | 0 |  |  |
| `indicator_03` | int | YES | 0 |  |  |
| `indicator_04` | int | YES | 0 |  |  |
| `indicator_05` | int | YES | 0 |  |  |
| `indicator_06` | int | YES | 0 |  |  |
| `is_core` | int | YES | 0 |  |  |
| `core_type` | varchar(8) | NO |  |  | core=真核心 quasi=争核心 空=非核心(2026-10-10 纯金额判定) |
| `relationship_score` | int | YES | 0 |  |  |
| `updated_by` | bigint | YES | NULL |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |

## biz_customer_log 客户跟进日志

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `customer_id` | bigint | NO | NULL | MUL |  |
| `user_id` | bigint | NO | NULL | MUL | 记录人 |
| `log_type` | varchar(50) | YES | NULL |  | 类型(终端考察/技术交流/产品试点报告/其他) |
| `content` | text | NO | NULL |  | 跟进内容 |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP | MUL |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |

## biz_customer_share 

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |
| `customer_id` | bigint | NO | NULL | MUL |  |
| `shared_to_user_id` | bigint | NO | NULL |  |  |
| `shared_by_user_id` | bigint | YES | NULL |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## biz_customer_stage_amount 客户开票回款阶段总额(半年/全年录入制, 2026-10-10 裁决)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |
| `customer_id` | bigint | NO | NULL | MUL |  |
| `period_year` | int | NO | NULL |  | 周期年份, 如 2026 |
| `period_type` | varchar(4) | NO | NULL |  | 周期类型: H1=上半年 H2=下半年 FY=全年 |
| `invoice_amount` | decimal(14,2) | NO | 0.00 |  | 阶段内开票额(万元) |
| `payment_amount` | decimal(14,2) | NO | 0.00 |  | 阶段性回款额(万元) |
| `created_by` | bigint | YES | NULL |  |  |
| `updated_by` | bigint | YES | NULL |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `deleted` | tinyint | YES | 0 |  |  |

## biz_customer_transfer 客户转移记录(离职/手动)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `from_user_id` | bigint | NO | NULL | MUL | 转移源用户 |
| `to_user_id` | bigint | NO | NULL | MUL | 接收用户 |
| `transfer_type` | varchar(20) | NO | NULL |  | leave=离职转移 / manual=手动转移 |
| `customer_count` | int | NO | 0 |  | 转移客户数 |
| `operator_id` | bigint | NO | NULL |  | 操作人 |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |

## biz_fabushi_activity 法布施共读活动

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `title` | varchar(200) | NO | NULL |  |  |
| `book_id` | bigint | NO | NULL | MUL | 共读书目 |
| `description` | varchar(1000) | YES | NULL |  |  |
| `start_date` | date | NO | NULL |  |  |
| `end_date` | date | NO | NULL |  |  |
| `status` | varchar(20) | NO | active | MUL | active进行中/ended已结束 |
| `created_by` | bigint | NO | NULL |  |  |
| `tenant_id` | bigint | NO | 1 |  | 集团隔离 |
| `deleted` | tinyint | NO | 0 |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## biz_fabushi_activity_join 法布施活动参与

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `activity_id` | bigint | NO | NULL | MUL |  |
| `user_id` | bigint | NO | NULL | MUL |  |
| `joined_at` | datetime | NO | CURRENT_TIMESTAMP |  |  |
| `tenant_id` | bigint | NO | 1 |  | 集团隔离 |

## biz_fabushi_book 法布施书目

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `category_code` | varchar(50) | NO | NULL | MUL | 类别(字典 fabushi_category.value) |
| `title` | varchar(200) | NO | NULL |  | 书名 |
| `author` | varchar(100) | YES | NULL |  | 作者 |
| `publisher` | varchar(100) | YES | NULL |  | 出版社/版本来源 |
| `edition_type` | varchar(50) | YES | NULL |  | 版本类型(字典 fabushi_edition_type.value) |
| `pages` | int | YES | NULL |  | 页数 |
| `pdf_file_id` | bigint | YES | NULL | MUL | 电子书PDF文件id(空=未挂载) |
| `layout_type` | varchar(20) | NO | scan |  | 版式标记 text=文本版 scan=影印版 |
| `status` | varchar(20) | NO | pending |  | pending待审核/approved通过/rejected驳回/disabled停用 |
| `reject_reason` | varchar(500) | YES | NULL |  | 驳回原因 |
| `created_by` | bigint | NO | NULL | MUL | 提交人 |
| `approved_by` | bigint | YES | NULL |  | 审核人 |
| `approved_at` | datetime | YES | NULL |  |  |
| `tenant_id` | bigint | NO | 1 |  | 集团隔离 |
| `deleted` | tinyint | NO | 0 |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## biz_fabushi_bookmark 法布施阅读器页码书签（批1：标记/跳转/管理）

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `user_id` | bigint | NO | NULL | MUL | 书签归属人 |
| `book_id` | bigint | NO | NULL | MUL | 法布施书目ID |
| `page` | int | NO | NULL |  | 页码（1 起） |
| `note` | varchar(200) | YES | NULL |  | 可选书签备注 |
| `deleted` | tinyint | NO | 0 |  | 逻辑删 0否 1是 |
| `tenant_id` | bigint | NO | 1 |  | 集团隔离 |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## biz_fabushi_comment 法布施统一评论

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `post_id` | bigint | NO | NULL | MUL |  |
| `user_id` | bigint | NO | NULL | MUL | 评论人 |
| `type` | varchar(20) | NO | text |  | text文字/highlight重点/audio语音跟读 |
| `content` | varchar(2000) | YES | NULL |  | 文字内容(text/highlight) |
| `audio_file_id` | bigint | YES | NULL | MUL | 语音文件id(audio) |
| `parent_comment_id` | bigint | YES | NULL |  | 父评论(0/NULL=顶级) |
| `status` | varchar(20) | NO | published |  | published/offline |
| `tenant_id` | bigint | NO | 1 |  | 集团隔离 |
| `deleted` | tinyint | NO | 0 |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## biz_fabushi_like 法布施木鱼点赞

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `post_id` | bigint | NO | NULL | MUL |  |
| `user_id` | bigint | NO | NULL |  | 点赞人 |
| `tenant_id` | bigint | NO | 1 |  | 集团隔离 |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## biz_fabushi_post 法布施统一内容(心得/诵读/正能量)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `scope_type` | varchar(20) | NO | NULL | MUL | 内容类型: songdu=每日诵读 suishi=每日随施 zaidu=再读一本 (D1 2026-11-23 重构, 原 heart/recitation/znl 已迁移) |
| `book_id` | bigint | YES | NULL | MUL | 关联书目(正能量可空) |
| `section_id` | bigint | YES | NULL |  | 关联章节(诵读挂结构, 通读可空) |
| `user_id` | bigint | NO | NULL | MUL | 发布人 |
| `title` | varchar(200) | YES | NULL |  | 标题(正能量流可空) |
| `content` | text | YES | NULL |  | 文字内容 |
| `status` | varchar(20) | NO | published |  | published已发布/offline已下架 |
| `offline_by` | bigint | YES | NULL |  | 下架操作人 |
| `offline_at` | datetime | YES | NULL |  |  |
| `offline_reason` | varchar(500) | YES | NULL |  | 下架原因(留痕) |
| `tenant_id` | bigint | NO | 1 |  | 集团隔离 |
| `deleted` | tinyint | NO | 0 |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## biz_fabushi_post_attachment 法布施内容附件

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `post_id` | bigint | NO | NULL | MUL |  |
| `file_type` | varchar(20) | NO | NULL |  | image/audio/video |
| `file_id` | bigint | NO | NULL | MUL | biz_file.id |
| `sort_order` | int | NO | 0 |  |  |
| `duration_seconds` | int | YES | NULL |  | 音/视频时长(秒) |
| `tenant_id` | bigint | NO | 1 |  | 集团隔离 |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## biz_fabushi_read_status 法布施内容已读记录

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `user_id` | bigint | NO | NULL | MUL |  |
| `post_id` | bigint | NO | NULL | MUL |  |
| `read_at` | datetime | NO | CURRENT_TIMESTAMP |  |  |
| `tenant_id` | bigint | NO | 1 |  | 集团隔离 |

## biz_fabushi_reading_progress 法布施阅读进度

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `user_id` | bigint | NO | NULL | MUL |  |
| `book_id` | bigint | NO | NULL | MUL |  |
| `last_page` | int | NO | 1 |  |  |
| `total_pages` | int | YES | NULL |  |  |
| `tenant_id` | bigint | NO | 1 |  | 集团隔离 |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## biz_fabushi_recitation 法布施复诵记录(D14 2026-11-23): 他人朗读/背诵他人内容, 不计入本人每日诵读完成度

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI | 主键 |
| `post_id` | bigint | NO | NULL | MUL | 被复诵的内容(biz_fabushi_post) |
| `user_id` | bigint | NO | NULL | MUL | 复诵人(sys_user) |
| `tenant_id` | bigint | NO | 1 |  | 集团隔离 |
| `audio_file_id` | bigint | NO | NULL | MUL | 复诵音频(biz_file, file_scope=fabushi) |
| `duration_seconds` | int | YES | NULL |  | 复诵时长(秒, ≤60; 未知暂放行沿 F1 口径) |
| `deleted` | tinyint | NO | 0 |  | 逻辑删除 |
| `created_at` | datetime | NO | CURRENT_TIMESTAMP |  | 创建时间 |
| `updated_at` | datetime | NO | CURRENT_TIMESTAMP |  | 更新时间 |

## biz_fabushi_section 法布施书目章节结构

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `book_id` | bigint | NO | NULL | MUL |  |
| `parent_id` | bigint | NO | 0 |  | 父章节(0=根) |
| `level_code` | varchar(50) | NO | NULL |  | 层级(字典 fabushi_section_level.value) |
| `title` | varchar(200) | NO | NULL |  |  |
| `sort_order` | int | NO | 0 |  |  |
| `tenant_id` | bigint | NO | 1 |  | 集团隔离 |
| `deleted` | tinyint | NO | 0 |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## biz_fabushi_shelf 法布施书架

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `user_id` | bigint | NO | NULL | MUL |  |
| `book_id` | bigint | NO | NULL | MUL |  |
| `status` | varchar(20) | NO | reading |  | wish/reading/finished/favorite |
| `pinned` | tinyint | NO | 0 |  | 是否置顶 0否 1是 |
| `sort_no` | int | NO | 0 |  | 手动排序号，越小越前 |
| `group_id` | bigint | YES | NULL |  | 自建分组ID；NULL=未分组/按类别自动归类 |
| `finished_at` | datetime | YES | NULL |  | 标记已读完的时刻（本月读完统计口径） |
| `last_section_id` | bigint | YES | NULL |  | 续读章节 |
| `tenant_id` | bigint | NO | 1 |  | 集团隔离 |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## biz_fabushi_shelf_group 法布施书架分组（自建组 + 10 大类型自动组模板）

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `user_id` | bigint | NO | NULL | MUL | 自建组=所属用户；自动模板组=0 |
| `name` | varchar(64) | NO | NULL |  | 分组名（自动组=类别字典 label） |
| `group_type` | varchar(20) | NO | custom |  | custom/auto |
| `category_code` | varchar(64) | YES | NULL |  | 自动组对应的 fabushi_category 字典 value |
| `sort_no` | int | NO | 0 |  |  |
| `tenant_id` | bigint | NO | 1 |  | 集团隔离 |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## biz_fabushi_user_setting 法布施个人设置

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `user_id` | bigint | NO | NULL | UNI |  |
| `reminder_enabled` | tinyint | NO | 0 |  | 缺卡提醒开关 |
| `freq_code` | varchar(50) | YES | daily |  | 频率(字典 fabushi_remind_freq.value) |
| `remind_time` | varchar(5) | NO | 20:00 |  | 提醒时间HH:mm |
| `sound_enabled` | tinyint | NO | 1 |  | 木鱼音效开关 |
| `tenant_id` | bigint | NO | 1 |  | 集团隔离 |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## biz_file 文件表

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |
| `folder_id` | bigint | YES | NULL | MUL | 所属目录ID |
| `file_name` | varchar(200) | NO | NULL |  | 文件名 |
| `file_size` | bigint | YES | NULL |  | 文件大小(字节) |
| `file_type` | varchar(20) | YES | NULL |  | 文件类型 |
| `oss_key` | varchar(500) | NO | NULL |  | OSS对象Key |
| `oss_url` | varchar(1000) | YES | NULL |  | OSS访问URL |
| `file_scope` | varchar(20) | YES | private | MUL | 范围: public/private/incentive |
| `uploader_id` | bigint | NO | NULL | MUL | 上传者ID |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP | MUL |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `deleted` | tinyint | YES | 0 | MUL |  |
| `deleted_at` | datetime | YES | NULL |  | 进回收站时间 |
| `deleted_by` | bigint | YES | NULL |  | 删除人(我的回收站归属口径) |
| `version` | int | NO | 1 |  | 版本号,覆盖替换+1 |
| `replace_by` | bigint | YES | NULL |  | 最近替换人 |
| `replaced_at` | datetime | YES | NULL |  | 最近替换时间 |
| `org_id` | bigint | YES | NULL | MUL | 归属组织快照(上传人当时组织节点) |
| `md5` | varchar(64) | YES | NULL |  |  |
| `deleted_reason` | varchar(255) | YES | NULL |  |  |
| `delete_source` | varchar(20) | YES | NULL |  |  |

## biz_file_folder 文件目录表

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |
| `parent_id` | bigint | YES | 0 | MUL | 父目录ID |
| `folder_name` | varchar(100) | NO | NULL |  | 目录名称 |
| `folder_type` | varchar(20) | YES | NULL |  | 类型: public/private/incentive |
| `owner_id` | bigint | YES | NULL | MUL | 所属用户ID(私人目录) |
| `sort_order` | int | YES | 0 |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `downloadable` | tinyint | NO | 1 |  | 下载开关:1=允许下载,0=仅预览 |
| `deleted` | int | NO | 0 | MUL | 0=在用 1=回收站(@TableLogic) |
| `deleted_at` | datetime | YES | NULL |  | 进回收站时间 |
| `deleted_by` | bigint | YES | NULL |  | 删除人(我的回收站归属口径) |
| `org_id` | bigint | YES | NULL | MUL | 归属组织快照(创建人当时组织节点; 存量公共夹归总部) |

## biz_file_grant 文件统一授权（空间/文件夹/文件 + 数据范围 + 继承）

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `tenant_id` | bigint | NO | 1 | MUL |  |
| `subject_type` | varchar(10) | NO | NULL |  | ROLE/POSITION/USER |
| `subject_id` | bigint | NO | NULL |  |  |
| `object_type` | varchar(10) | NO | NULL |  | SPACE/FOLDER/FILE |
| `object_id` | bigint | YES | NULL |  |  |
| `action` | varchar(30) | NO | NULL |  |  |
| `effect` | varchar(10) | NO | ALLOW |  |  |
| `inherit` | tinyint | NO | 1 |  |  |
| `scope_org_id` | bigint | YES | NULL |  |  |
| `scope_level` | varchar(20) | YES | NULL |  |  |
| `expire_at` | datetime | YES | NULL |  |  |
| `created_by` | bigint | YES | NULL |  |  |
| `created_at` | datetime | NO | CURRENT_TIMESTAMP |  |  |
| `space_type` | varchar(20) | YES | NULL |  | SPACE 空间类型 public/private/incentive/fabushi; NULL=任意空间(旧 blank 迁移行) |
| `legacy_ref` | varchar(120) | YES | NULL |  | 旧表迁移来源 ftd:<id>:<action> |
| `source` | varchar(20) | NO | manual |  | manual/legacy/dual_write/migration |
| `scope_mode` | varchar(10) | NO | SUBTREE |  | ANY/RELATIVE/EXACT/SUBTREE |
| `object_key` | bigint | YES | NULL |  |  |
| `scope_key` | varchar(200) | YES | NULL |  |  |

## biz_file_link 文件与业务对象统一引用

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `tenant_id` | bigint | NO | 1 | MUL |  |
| `file_id` | bigint | NO | NULL | MUL |  |
| `biz_type` | varchar(30) | NO | NULL |  | incentive_record/fabushi_post/fabushi_book/... |
| `biz_id` | bigint | NO | NULL |  |  |
| `slot` | varchar(30) | YES | NULL |  |  |
| `relation_type` | varchar(20) | NO | ATTACHMENT |  |  |
| `created_at` | datetime | NO | CURRENT_TIMESTAMP |  |  |

## biz_file_share 

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `file_id` | bigint | NO | NULL | MUL |  |
| `shared_to_user_id` | bigint | NO | NULL |  |  |
| `shared_by_user_id` | bigint | YES | NULL |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |

## biz_file_version 文件版本历史(replace 归档旧版本, 支持回滚)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `tenant_id` | bigint | NO | 1 | MUL |  |
| `file_id` | bigint | NO | NULL | MUL | 主文件 id(biz_file.id) |
| `version_no` | int | NO | NULL |  | 该版本对应的 file.version 值(被替换前主行的版本号) |
| `oss_key` | varchar(500) | NO | NULL | MUL | 该版本存储 key |
| `oss_url` | varchar(1000) | YES | NULL |  | 该版本下载 URL(与主行同方案) |
| `file_size` | bigint | YES | NULL |  |  |
| `file_type` | varchar(200) | YES | NULL |  |  |
| `file_name` | varchar(500) | YES | NULL |  | 该版本文件名快照(改名后仍可辨识) |
| `uploaded_by` | bigint | YES | NULL |  | 归档操作人(replace 执行人) |
| `created_at` | datetime | NO | CURRENT_TIMESTAMP | MUL | 归档时间 |
| `md5` | varchar(64) | YES | NULL |  |  |
| `change_reason` | varchar(255) | YES | NULL |  |  |
| `created_by` | bigint | YES | NULL |  |  |

## biz_folder_acl 文件夹-角色授权表

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `folder_id` | bigint | NO | NULL | MUL | 文件夹ID |
| `role_id` | bigint | NO | NULL |  | 角色ID |
| `perms` | varchar(128) | NO | NULL |  | 权限列表,逗号分隔:view,upload,edit,delete,share,download |
| `created_by` | bigint | YES | NULL |  |  |
| `created_at` | datetime | YES | NULL |  |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |

## biz_folder_type_default 文件空间类型默认权限(类型级默认+逐夹覆盖)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `folder_type` | varchar(20) | NO | NULL | MUL | 空间类型: public|private |
| `object_type` | varchar(10) | NO | FILE |  | 动作对象: FOLDER|FILE |
| `folder_id` | bigint | YES | NULL |  | 逐夹定向(NULL=该空间全部) |
| `scope_org_id` | bigint | YES | NULL |  | 授权组织范围(NULL=不限组织) |
| `scope_level` | varchar(20) | YES | NULL |  | 数据范围档位码: 与 DataScopeType 同一套(custom/region/region_only/office/office_only/dept/org/team/direct/self; NULL=不限) |
| `subject_type` | varchar(10) | NO | ROLE |  | 授权主体: ROLE=角色 | USER=人员 |
| `subject_id` | bigint | NO | NULL |  | 主体 id: sys_role.id | sys_user.id |
| `perms` | varchar(500) | NO | NULL |  | 权限 CSV: view,upload,edit,delete,share,download,create |
| `expires_at` | datetime | YES | NULL |  | 到期时间(可选; NULL=永久, 到期自动收回) |
| `created_by` | bigint | YES | NULL |  |  |
| `created_at` | datetime | NO | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | NO | CURRENT_TIMESTAMP |  |  |
| `tenant_id` | bigint | NO | 1 |  |  |

## biz_form_draft 表单草稿(7天保留,懒过期)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `user_id` | bigint | NO | NULL | MUL | 草稿归属用户 |
| `group_id` | bigint | NO | NULL |  | 集团隔离(切集团即不可见) |
| `draft_type` | varchar(50) | NO | NULL |  | 草稿类型(customer_form/incentive_upload 等) |
| `draft_data` | text | YES | NULL |  | 表单数据 JSON(敏感字段允许,裁决) |
| `version` | int | NO | 1 |  | 乐观锁版本号(冲突检测) |
| `created_at` | datetime | NO | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | NO | CURRENT_TIMESTAMP | MUL |  |

## biz_incentive_category 激励分类配置

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `parent_id` | bigint | YES | 0 |  | 父分类ID(0为四项大类) |
| `category_name` | varchar(100) | NO | NULL |  | 分类名称 |
| `category_code` | varchar(50) | YES | NULL |  | 分类编码 |
| `score` | int | YES | 0 |  | 分值 |
| `sort_order` | int | YES | 0 |  |  |
| `status` | tinyint | YES | 1 |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |

## biz_incentive_grant 激励专项授权(用户级, 替代载体角色模式)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `user_id` | bigint | NO | NULL | PRI | 用户ID |
| `can_view_shared` | tinyint | NO | 1 |  | 可查看他人已分享记录(默认开; 无记录=开; 0=收窄) |
| `can_view_all` | tinyint | NO | 0 |  | 可查看全部未分享记录(白名单, 默认关) |
| `can_edit` | tinyint | NO | 0 |  | 可编辑他人记录(白名单, 默认关) |
| `can_delete` | tinyint | NO | 0 |  | 可删除他人记录(白名单, 默认关) |
| `updated_by` | bigint | YES | NULL |  | 最后授权操作人ID |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  | 最后授权时间 |

## biz_incentive_read 激励查询用户阅读状态

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `user_id` | bigint | NO | NULL | MUL |  |
| `record_id` | bigint | NO | NULL | MUL |  |
| `read_at` | datetime | NO | CURRENT_TIMESTAMP |  |  |

## biz_incentive_record 激励上传记录

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |
| `user_id` | bigint | NO | NULL | MUL | 用户ID |
| `category_id` | bigint | NO | NULL | MUL | 分类ID |
| `customer_id` | bigint | YES | NULL | MUL |  |
| `period` | varchar(20) | YES | NULL | MUL | 周期(如2026上半年) |
| `industry` | varchar(50) | YES | NULL |  | 行业(取字典 industry) |
| `related_products` | varchar(1000) | YES | NULL |  | 相关产品(多行文本) |
| `specific_product` | varchar(200) | YES | NULL |  |  |
| `file_id` | varchar(500) | YES | NULL |  |  |
| `pre_install_question` | text | YES | NULL |  | 安装前问题 |
| `file_pre_id` | varchar(500) | YES | NULL |  |  |
| `file_mid_id` | varchar(500) | YES | NULL |  |  |
| `file_post_id` | varchar(500) | YES | NULL |  |  |
| `file_track_id` | varchar(500) | YES | NULL |  |  |
| `remark` | varchar(500) | YES | NULL |  | 备注 |
| `score` | int | YES | 0 |  | 得分 |
| `shared` | tinyint | YES | 0 |  |  |
| `updated_by` | bigint | YES | NULL |  | 最后修改人ID |
| `status` | varchar(20) | YES | uploaded |  | 状态 |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP | MUL |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `deleted` | tinyint | NO | 0 |  |  |
| `deleted_at` | datetime | YES | NULL |  |  |
| `deleted_by` | bigint | YES | NULL |  |  |
| `deleted_reason` | varchar(255) | YES | NULL |  |  |

## biz_invoice 

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `customer_id` | bigint | NO | NULL | MUL |  |
| `invoice_date` | date | YES | NULL |  |  |
| `amount` | decimal(12,2) | YES | NULL |  |  |
| `invoice_no` | varchar(100) | YES | NULL |  |  |
| `remark` | varchar(500) | YES | NULL |  |  |
| `deleted` | tinyint | YES | 0 |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `invoice_number` | varchar(100) | YES | NULL |  |  |
| `invoice_company` | varchar(200) | YES | NULL |  |  |
| `invoice_type` | varchar(50) | YES | NULL |  |  |
| `created_by` | bigint | YES | NULL |  |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |
| `status` | varchar(20) | NO | confirmed |  | 状态:pending=待核对/confirmed=已确认/voided=已作废(存量默认已确认) |
| `source` | varchar(20) | NO | manual |  | 来源:manual=手动录入/import=批量导入/sync=外部同步 |
| `confirmed_by` | bigint | YES | NULL |  | 确认人 |
| `confirmed_at` | datetime | YES | NULL |  | 确认时间 |
| `voided_reason` | varchar(500) | YES | NULL |  | 作废原因 |

## biz_lifecycle_item 交接/组织移动受影响行明细(精确回滚)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `tenant_id` | bigint | NO | 1 | MUL |  |
| `request_id` | bigint | NO | NULL | MUL |  |
| `biz_type` | varchar(30) | NO | NULL |  | customer/task/reminder/file/folder/approval/approval_node/user_role/customer_org/file_org/folder_org |
| `biz_id` | bigint | NO | NULL |  |  |
| `old_ref` | bigint | YES | NULL |  | 原归属人/原 dept_id/原 org_id |
| `new_ref` | bigint | YES | NULL |  | 新归属人/新 dept_id/新 org_id |
| `old_ref2` | bigint | YES | NULL |  | 客户组织移动: 原 office_id |
| `new_ref2` | bigint | YES | NULL |  | 客户组织移动: 新 office_id |
| `created_at` | datetime | NO | CURRENT_TIMESTAMP |  |  |

## biz_lifecycle_request 离职交接/组织移动一级审批请求

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `tenant_id` | bigint | NO | 1 | MUL |  |
| `request_type` | varchar(20) | NO | NULL |  | HANDOVER/ORG_MOVE |
| `applicant_id` | bigint | NO | NULL |  |  |
| `subject_user_id` | bigint | NO | NULL |  | 交接=离职人；组织移动=被移动人 |
| `target_user_id` | bigint | YES | NULL |  | 交接继任人 |
| `target_dept_id` | bigint | YES | NULL |  | 组织移动目标部门 |
| `reason` | varchar(500) | YES | NULL |  |  |
| `copy_roles` | tinyint | NO | 0 |  |  |
| `status` | varchar(20) | NO | pending |  | pending/approved/rejected/rolled_back |
| `approver_id` | bigint | NO | NULL |  |  |
| `approved_by` | bigint | YES | NULL |  |  |
| `approved_at` | datetime | YES | NULL |  |  |
| `rejected_by` | bigint | YES | NULL |  |  |
| `rejected_at` | datetime | YES | NULL |  |  |
| `reject_reason` | varchar(500) | YES | NULL |  |  |
| `snapshot_json` | json | YES | NULL |  | 组织移动=人员原 dept/office/org |
| `result_json` | json | YES | NULL |  | 各类型迁移行数 |
| `rolled_back_at` | datetime | YES | NULL |  |  |
| `created_at` | datetime | NO | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | NO | CURRENT_TIMESTAMP |  |  |
| `transfer_incentives` | tinyint | NO | 0 |  | 1=把离职人当前激励记录 user_id 转给继任人 |
| `transfer_reports` | tinyint | NO | 0 |  | 1=把 manager_id=离职人的直属下级改挂继任人 |
| `approver_snapshot_json` | json | YES | NULL |  | 创建时审批人解析快照: type/roleId/roleCode/userId/userName/source/resolvedAt |
| `approver_changed_by` | bigint | YES | NULL |  | 审批人转交操作人(仅 admin) |
| `approver_changed_at` | datetime | YES | NULL |  | 审批人转交时间 |
| `approver_change_reason` | varchar(255) | YES | NULL |  | 审批人转交原因 |

## biz_payment 回款记录

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `customer_id` | bigint | NO | NULL | MUL | 客户ID |
| `payment_date` | date | YES | NULL |  | 回款日期 |
| `payment_amount` | decimal(12,2) | YES | NULL |  | 回款金额(万元) |
| `payment_method` | varchar(50) | YES | NULL |  | 回款方式 |
| `remark` | varchar(500) | YES | NULL |  | 备注 |
| `created_by` | bigint | YES | NULL |  | 创建人 |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `deleted` | tinyint | YES | 0 |  |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |
| `status` | varchar(20) | NO | confirmed |  | 状态:pending/confirmed/voided |
| `source` | varchar(20) | NO | manual |  | 来源:manual/import/sync |
| `confirmed_by` | bigint | YES | NULL |  | 确认人 |
| `confirmed_at` | datetime | YES | NULL |  | 确认时间 |
| `voided_reason` | varchar(500) | YES | NULL |  | 作废原因 |

## biz_recycle_bin 统一回收站（主表软删 + 快照）

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `tenant_id` | bigint | NO | 1 | MUL |  |
| `biz_type` | varchar(20) | NO | NULL |  | customer/user/file/incentive/task/reminder |
| `biz_id` | bigint | NO | NULL |  |  |
| `snapshot_json` | json | YES | NULL |  |  |
| `snapshot_key` | varchar(255) | YES | NULL |  |  |
| `deleted_by` | bigint | YES | NULL |  |  |
| `deleted_at` | datetime | NO | NULL |  |  |
| `reason` | varchar(255) | YES | NULL |  |  |
| `source` | varchar(20) | YES | NULL |  |  |
| `restored_at` | datetime | YES | NULL |  |  |
| `purged_at` | datetime | YES | NULL |  |  |
| `status` | varchar(20) | NO | deleted |  |  |

## biz_recycle_export 回收站 ZIP 导出台账

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `tenant_id` | bigint | NO | 1 | MUL |  |
| `export_no` | varchar(40) | NO | NULL |  |  |
| `requested_by` | bigint | NO | NULL |  |  |
| `types_json` | json | NO | NULL |  | ["customer","user","file","task","incentive","reminder"] |
| `filter_json` | json | YES | NULL |  | deleted_at 范围/关键字 |
| `status` | varchar(20) | NO | pending | MUL | pending/running/ready/failed/expired |
| `file_path` | varchar(500) | YES | NULL |  |  |
| `file_size` | bigint | YES | NULL |  |  |
| `checksum_sha256` | char(64) | YES | NULL |  |  |
| `expires_at` | datetime | NO | NULL |  |  |
| `downloaded_at` | datetime | YES | NULL |  |  |
| `error_msg` | varchar(500) | YES | NULL |  |  |
| `created_at` | datetime | NO | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | NO | CURRENT_TIMESTAMP |  |  |

## biz_reminder 提醒记录表

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |
| `customer_id` | bigint | NO | NULL | MUL |  |
| `reminder_type` | varchar(50) | YES | NULL |  | 类型: invoice_overdue/expiring |
| `owner_id` | bigint | YES | NULL | MUL | 负责人ID |
| `office_id` | bigint | YES | NULL |  | 办事处ID |
| `overdue_days` | int | YES | NULL |  | 已超天数 |
| `status` | varchar(20) | YES | pending | MUL | 状态: pending/processed |
| `processed_at` | datetime | YES | NULL |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `deleted` | tinyint | NO | 0 |  |  |
| `deleted_at` | datetime | YES | NULL |  |  |
| `deleted_by` | bigint | YES | NULL |  |  |
| `deleted_reason` | varchar(255) | YES | NULL |  |  |

## biz_score_entry 

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `period` | varchar(20) | NO | NULL | MUL |  |
| `item_id` | bigint | NO | NULL |  |  |
| `user_id` | bigint | NO | NULL | MUL |  |
| `score` | int | YES | 0 |  |  |
| `scorer_id` | bigint | YES | NULL |  |  |
| `deleted` | tinyint | YES | 0 |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |

## biz_score_item 

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `category` | varchar(100) | NO | NULL |  |  |
| `product` | varchar(200) | NO | NULL |  |  |
| `score_min` | int | YES | 0 |  |  |
| `score_max` | int | YES | 5 |  |  |
| `sort_order` | int | YES | 0 |  |  |
| `deleted` | tinyint | YES | 0 |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |

## biz_score_participant 积分录入周期参与同事名单

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `period` | varchar(20) | NO | NULL | MUL | 周期，如 2026上半年 |
| `user_id` | bigint | NO | NULL |  | 参与同事的用户ID |
| `sort_order` | int | YES | 0 |  | 列顺序 |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |

## biz_sea_config 

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `pool_name` | varchar(100) | YES | NULL |  |  |
| `included_offices` | varchar(500) | YES | NULL |  |  |
| `visible_roles` | varchar(500) | YES | NULL |  |  |
| `sort_order` | int | YES | 0 |  |  |
| `deleted` | tinyint | YES | 0 |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `region_ids` | varchar(500) | YES | NULL |  |  |
| `view_role_ids` | varchar(500) | YES | NULL |  |  |
| `visible_dept_ids` | varchar(500) | YES | NULL |  | 可见部门ID(逗号分隔,dept_type=4) |
| `visible_user_ids` | varchar(500) | YES | NULL |  | 可见人员ID(逗号分隔) |
| `status` | int | YES | 1 |  |  |
| `edit_dept_ids` | varchar(500) | YES | NULL |  | 编辑权限-授权组织 |
| `edit_user_ids` | varchar(500) | YES | NULL |  | 编辑权限-授权人员 |
| `edit_role_ids` | varchar(500) | YES | NULL |  | 编辑角色ID(逗号分隔,命中角色成员即可编辑) |
| `delete_dept_ids` | varchar(500) | YES | NULL |  | 删除权限-授权组织 |
| `delete_user_ids` | varchar(500) | YES | NULL |  | 删除权限-授权人员 |
| `delete_role_ids` | varchar(500) | YES | NULL |  | 删除角色ID(逗号分隔) |
| `import_dept_ids` | varchar(500) | YES | NULL |  | 导入权限-授权组织 |
| `import_user_ids` | varchar(500) | YES | NULL |  | 导入权限-授权人员 |
| `import_role_ids` | varchar(500) | YES | NULL |  | 导入角色ID(逗号分隔) |
| `claim_dept_ids` | varchar(500) | YES | NULL |  | 捞取权限-授权组织 |
| `claim_user_ids` | varchar(500) | YES | NULL |  | 捞取权限-授权人员 |
| `claim_role_ids` | varchar(500) | YES | NULL |  | 捞取角色ID(逗号分隔) |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |

## biz_sea_config_region 公海池-办事处关联(V10，取代 biz_sea_config.region_ids 的 CSV 存储)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `tenant_id` | bigint | NO | 1 |  | 集团ID |
| `config_id` | bigint | NO | NULL | MUL | 公海池配置ID → biz_sea_config.id |
| `region_id` | bigint | NO | NULL | MUL | 办事处/大区部门ID → sys_dept.id |

## biz_sea_config_scope 公海池权限主体(V11，取代 biz_sea_config 的 10 个 CSV 列)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `tenant_id` | bigint | NO | 1 |  | 集团ID |
| `config_id` | bigint | NO | NULL | MUL | 公海池配置 → biz_sea_config.id |
| `perm_type` | varchar(10) | NO | NULL | MUL | 权限类型: VIEW/EDIT/DELETE/IMPORT/CLAIM |
| `target_type` | varchar(10) | NO | NULL |  | 主体类型: DEPT/USER |
| `target_id` | bigint | NO | NULL |  | DEPT→sys_dept.id / USER→sys_user.id |

## biz_sea_pool 公海池

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `tenant_id` | bigint | NO | 1 | MUL | 集团ID |
| `customer_id` | bigint | NO | NULL | MUL | 客户ID |
| `original_owner_id` | bigint | YES | NULL |  | 原负责人ID |
| `enter_reason` | varchar(50) | YES | NULL |  | 进入原因: protection_expired/abandoned/resignation |
| `enter_date` | datetime | YES | NULL |  | 进入时间 |
| `claim_user_id` | bigint | YES | NULL |  | 捞取人ID |
| `claim_date` | datetime | YES | NULL |  | 捞取时间 |
| `status` | varchar(20) | YES | available | MUL | 状态: available/pending_approval/claimed |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `pool_id` | bigint | YES | NULL | MUL |  |
| `active_flag` | bigint | YES | NULL |  | 未捞取时=customer_id，已捞取时=NULL；仅供唯一索引使用(V10) |

## biz_task 任务(跟进衔接的待办事项)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `customer_id` | bigint | YES | NULL | MUL | 关联客户(可空=通用任务) |
| `title` | varchar(200) | NO | NULL |  | 任务标题(如"提交选型方案") |
| `detail` | varchar(1000) | YES | NULL |  | 完成条件/详细说明 |
| `assignee_id` | bigint | NO | NULL | MUL | 责任人 |
| `due_date` | date | YES | NULL | MUL | 计划完成时间 |
| `status` | varchar(20) | NO | pending |  | pending/in_progress/completed/cancelled |
| `completed_at` | datetime | YES | NULL |  | 完成时间 |
| `completion_note` | varchar(1000) | YES | NULL |  | 完成结果(必须记录,不是简单勾掉) |
| `source_log_id` | bigint | YES | NULL |  | 来源跟进日志ID(点回去看上下文) |
| `created_by` | bigint | NO | NULL |  | 创建人 |
| `created_at` | datetime | NO | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | NO | CURRENT_TIMESTAMP |  |  |
| `deleted` | tinyint | NO | 0 |  |  |
| `tenant_id` | bigint | YES | NULL |  | 集团隔离 |
| `deleted_at` | datetime | YES | NULL |  |  |
| `deleted_by` | bigint | YES | NULL |  |  |
| `deleted_reason` | varchar(255) | YES | NULL |  |  |

## biz_upload_session 分片上传会话(断点续传/秒传)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `tenant_id` | bigint | NO | 1 | MUL |  |
| `upload_id` | varchar(40) | NO | NULL | UNI |  |
| `uploader_id` | bigint | NO | NULL |  |  |
| `file_name` | varchar(255) | NO | NULL |  |  |
| `file_size` | bigint | NO | NULL |  |  |
| `md5` | varchar(64) | YES | NULL |  |  |
| `file_scope` | varchar(20) | NO | NULL |  |  |
| `folder_id` | bigint | YES | NULL |  |  |
| `total_chunks` | int | NO | NULL |  |  |
| `received_chunks` | int | NO | 0 |  |  |
| `status` | varchar(20) | NO | uploading |  | uploading/completed/expired |
| `file_id` | bigint | YES | NULL |  |  |
| `created_at` | datetime | NO | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | NO | CURRENT_TIMESTAMP |  |  |

## flyway_schema_history 

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `installed_rank` | int | NO | NULL | PRI |  |
| `version` | varchar(50) | YES | NULL |  |  |
| `description` | varchar(200) | NO | NULL |  |  |
| `type` | varchar(20) | NO | NULL |  |  |
| `script` | varchar(1000) | NO | NULL |  |  |
| `checksum` | int | YES | NULL |  |  |
| `installed_by` | varchar(100) | NO | NULL |  |  |
| `installed_on` | timestamp | NO | CURRENT_TIMESTAMP |  |  |
| `execution_time` | int | NO | NULL |  |  |
| `success` | tinyint(1) | NO | NULL | MUL |  |

## perm_scope_field 字段级可见性(V11，建表留位；运行时接入待收敛切换后)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `tenant_id` | bigint | NO | 1 |  |  |
| `scope_id` | bigint | NO | NULL | MUL | 所属范围配置 → role_perm_scope.id |
| `field_name` | varchar(64) | NO | NULL | MUL | 实体字段名(驼峰)，如 revenue / invoiceAmount |
| `visible` | tinyint | NO | 0 |  | 0=对该范围隐藏 1=显式可见 |

## perm_scope_org scope=custom 时的授权组织清单(V11，取代 sys_role_org/sys_user_org)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `tenant_id` | bigint | NO | 1 |  | 集团ID |
| `scope_id` | bigint | NO | NULL | MUL | 所属范围配置 → role_perm_scope.id |
| `org_id` | bigint | NO | NULL | MUL | 授权组织 → sys_dept.id |
| `include_children` | tinyint | NO | 1 |  | 是否含下级组织 |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## perm_scope_shadow_diff 数据范围新旧模型影子比对结果(V11)；只有全量无差异才允许切换 ycmn.scope.use-unified=true

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `run_id` | varchar(40) | NO | NULL | MUL | 一次比对批次 |
| `user_id` | bigint | NO | NULL |  |  |
| `module` | varchar(50) | NO | NULL |  |  |
| `action` | varchar(50) | NO | NULL |  |  |
| `legacy_count` | int | NO | NULL |  | 旧模型解析出的可见主体数 |
| `new_count` | int | NO | NULL |  | 新模型解析出的可见主体数 |
| `only_legacy` | text | YES | NULL |  | 仅旧模型可见(切换后会丢可见性→业务停摆) |
| `only_new` | text | YES | NULL |  | 仅新模型可见(切换后会多可见性→数据泄露) |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## role_perm_scope 角色-模块-动作 数据范围

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `role_code` | varchar(50) | NO | NULL |  | 角色编码(sys_role.role_code) |
| `module` | varchar(50) | NO | NULL |  | 模块；* = 通配所有模块(用于承载角色/用户的全局默认范围) |
| `action` | varchar(50) | NO | NULL |  | 动作；* = 通配所有动作。解析优先级: (m,a) > (m,*) > (*,*) |
| `scope_level` | varchar(20) | NO | self |  | 数据范围 all全部 custom自定义 region本大区及以下 office本办事处及以下 dept本部门及以下 team本人及下级 self仅本人（兼容值 dept_and_children 等同 dept；org/org_and_children 已废弃） |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `assignee_type` | varchar(10) | NO | ROLE | MUL | 主体类型: ROLE/POSITION/USER |
| `assignee_key` | varchar(50) | NO | NULL |  | 主体键: ROLE=角色编码 / POSITION=岗位ID / USER=用户ID |
| `anchor` | varchar(10) | NO | OWNER |  | 范围锚点: OWNER=按负责人 / ORG=按客户归属组织(dept_id) |

## sys_action 动作注册表(code=现有权限码字符串, 一字不改)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `resource_id` | bigint | NO | NULL | MUL |  |
| `action_code` | varchar(50) | NO | NULL |  |  |
| `code` | varchar(150) | NO | NULL | UNI |  |
| `name` | varchar(100) | NO | NULL |  |  |
| `scope_required` | tinyint | NO | 1 |  |  |
| `view_like` | tinyint | NO | 0 |  |  |
| `audit_level` | tinyint | NO | 0 |  |  |
| `status` | tinyint | NO | 1 |  |  |

## sys_audit_log 安全审计日志(append-only)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `event_type` | varchar(50) | NO | NULL | MUL | LOGIN_FAILED/LOGIN_SUCCESS/ANON_PROBE/ACCESS_DENIED/PERMISSION_CHANGE/GROUP_SWITCH/SECURITY_ALERT/USER_ADMIN |
| `actor_id` | bigint | YES | NULL | MUL | 操作者用户 id(匿名事件为 NULL) |
| `actor_username` | varchar(64) | YES | NULL |  | 操作者/目标用户名(匿名探测记探测的用户名) |
| `detail` | varchar(1000) | YES | NULL |  | 结构化 k=v 明文(uri/action/roleId/from-to 等) |
| `ip` | varchar(64) | YES | NULL |  |  |
| `created_at` | datetime | NO | CURRENT_TIMESTAMP |  |  |

## sys_config 系统设置表

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `config_key` | varchar(100) | NO | NULL | UNI |  |
| `config_value` | varchar(500) | YES | NULL |  |  |
| `description` | varchar(200) | YES | NULL |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## sys_dept 组织架构表

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `parent_id` | bigint | YES | 0 |  | 父部门ID |
| `dept_name` | varchar(100) | NO | NULL |  | 部门名称 |
| `dept_code` | varchar(50) | YES | NULL |  |  |
| `dept_type` | tinyint | YES | NULL |  | 类型 1总部 2大区 3办事处 |
| `leader_id` | bigint | YES | NULL |  | 负责人ID |
| `sort_order` | int | YES | 0 |  |  |
| `status` | tinyint | YES | 1 |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `group_id` | bigint | YES | NULL |  |  |
| `legal_entity_id` | bigint | YES | NULL |  |  |
| `dept_path` | varchar(500) | YES | NULL | MUL | 物化路径 /1/2/5/ ，用于子树查询与环路检测(V11) |
| `dept_level` | tinyint | YES | NULL |  | 层级深度，根=1(V11) |

## sys_dict_data 

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `dict_type_id` | bigint | NO | NULL |  |  |
| `dict_label` | varchar(200) | NO | NULL |  |  |
| `dict_value` | varchar(200) | YES | NULL |  |  |
| `sort_order` | int | YES | 0 |  |  |
| `status` | int | YES | 1 |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## sys_dict_type 

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `dict_name` | varchar(100) | NO | NULL |  |  |
| `dict_code` | varchar(100) | NO | NULL | UNI |  |
| `module_code` | varchar(50) | NO | common | MUL |  |
| `status` | int | YES | 1 |  |  |
| `built_in` | tinyint | YES | 0 |  | 是否内置(1=内置不可删) |
| `remark` | varchar(500) | YES | NULL |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## sys_employment 任职表(多任职=范围并集, 锁定决策#2; 本部门=全部有效任职组织)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `user_id` | bigint | NO | NULL | MUL |  |
| `org_id` | bigint | NO | NULL | MUL |  |
| `position_id` | bigint | NO | 0 |  |  |
| `is_primary` | tinyint | NO | 0 |  |  |
| `valid_from` | date | YES | NULL |  |  |
| `valid_to` | date | YES | NULL |  |  |
| `status` | tinyint | NO | 1 |  |  |

## sys_group 集团表

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `group_name` | varchar(100) | NO | NULL |  |  |
| `group_code` | varchar(50) | NO | NULL | UNI |  |
| `description` | varchar(500) | YES | NULL |  |  |
| `sort_order` | int | YES | 0 |  |  |
| `status` | tinyint | YES | 1 |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## sys_legal_entity 法人公司表

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `entity_name` | varchar(100) | NO | NULL |  |  |
| `entity_code` | varchar(50) | NO | NULL | UNI |  |
| `group_id` | bigint | NO | NULL | MUL |  |
| `credit_code` | varchar(50) | YES | NULL |  |  |
| `description` | varchar(500) | YES | NULL |  |  |
| `sort_order` | int | YES | 0 |  |  |
| `status` | tinyint | YES | 1 |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## sys_log 操作日志表

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `user_id` | bigint | YES | NULL | MUL | 操作人 |
| `username` | varchar(50) | YES | NULL |  | 操作人账号 |
| `module` | varchar(50) | YES | NULL |  | 模块 |
| `action` | varchar(50) | YES | NULL |  | 操作类型 |
| `target_type` | varchar(50) | YES | NULL |  | 目标类型 |
| `target_id` | bigint | YES | NULL |  | 目标ID |
| `detail` | varchar(1000) | YES | NULL |  | 详情 |
| `ip` | varchar(50) | YES | NULL |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP | MUL |  |

## sys_menu 菜单权限表

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `parent_id` | bigint | YES | 0 |  | 父菜单ID |
| `menu_name` | varchar(50) | NO | NULL |  | 菜单名称 |
| `menu_type` | tinyint | YES | NULL |  | 类型 1目录 2菜单 3按钮 |
| `path` | varchar(200) | YES | NULL |  | 路由路径 |
| `component` | varchar(200) | YES | NULL |  | 组件路径 |
| `permission` | varchar(100) | YES | NULL |  | 权限标识 |
| `icon` | varchar(100) | YES | NULL |  | 图标 |
| `sort_order` | int | YES | 0 |  |  |
| `visible` | tinyint | YES | 1 |  |  |
| `status` | tinyint | YES | 1 |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## sys_org_admin 

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `org_id` | bigint | YES | NULL |  |  |
| `user_id` | bigint | YES | NULL | MUL |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## sys_org_closure 组织闭包(本部门/大区/办事处解析基建; 组织变更事件重建=WP5)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `ancestor_id` | bigint | NO | NULL | PRI |  |
| `descendant_id` | bigint | NO | NULL | PRI |  |
| `depth` | int | NO | NULL |  |  |

## sys_perm_epoch 权限版本号(保存即生效+双端刷新, WP5 消费)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | tinyint | NO | 1 | PRI |  |
| `epoch` | bigint | NO | 1 |  |  |

## sys_perm_grant 统一授权表(主体×动作×范围; effect 仅 ALLOW, 无 DENY=锁定决策#3)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `tenant_id` | bigint | NO | NULL | MUL |  |
| `subject_type` | varchar(10) | NO | NULL | MUL |  |
| `subject_id` | varchar(64) | NO | NULL |  |  |
| `action_code` | varchar(150) | NO | NULL | MUL |  |
| `scope_type` | varchar(24) | NO | SELF |  |  |
| `scope_config` | json | YES | NULL |  |  |
| `anchor` | varchar(10) | NO | OWNER |  |  |
| `effect` | varchar(10) | NO | ALLOW |  |  |
| `expire_at` | datetime | YES | NULL | MUL |  |
| `created_by` | bigint | YES | NULL |  |  |
| `created_at` | datetime | NO | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | NO | CURRENT_TIMESTAMP |  |  |

## sys_permission_meta 权限点注册表(2026-11-15)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `code` | varchar(100) | NO | NULL | PRI |  |
| `name` | varchar(100) | NO | NULL |  |  |
| `type` | varchar(20) | NO | NULL |  |  |
| `module` | varchar(30) | NO | NULL |  |  |
| `parent_code` | varchar(100) | YES | NULL |  |  |
| `scope_module` | varchar(30) | YES | NULL |  |  |
| `scope_action` | varchar(30) | YES | NULL |  |  |
| `scope_mode` | varchar(20) | NO | NONE |  |  |
| `admin_only` | tinyint | NO | 0 |  |  |
| `requires_org_admin` | tinyint | NO | 0 |  |  |
| `deprecated` | tinyint | NO | 0 |  |  |
| `no_endpoint` | tinyint | NO | 0 |  |  |
| `depends_on` | varchar(100) | YES | NULL |  |  |
| `updated_at` | datetime | NO | CURRENT_TIMESTAMP |  |  |

## sys_permission_rule 权限规则表

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `name` | varchar(100) | NO | NULL |  |  |
| `code` | varchar(100) | NO | NULL | UNI |  |
| `target_entity` | varchar(50) | NO | NULL | MUL |  |
| `rule_type` | varchar(30) | NO | NULL | MUL |  |
| `target_column` | varchar(100) | YES | NULL |  |  |
| `operator` | varchar(20) | YES | NULL |  |  |
| `rule_value` | text | YES | NULL |  |  |
| `extra_config` | text | YES | NULL |  |  |
| `description` | varchar(500) | YES | NULL |  |  |
| `priority` | int | YES | 0 |  |  |
| `status` | tinyint | YES | 1 |  |  |
| `create_time` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `update_time` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## sys_position 岗位表

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `name` | varchar(50) | NO | NULL |  |  |
| `code` | varchar(50) | NO | NULL | UNI |  |
| `description` | varchar(200) | YES | NULL |  |  |
| `org_id` | bigint | YES | NULL | MUL |  |
| `group_id` | bigint | NO | 1 | MUL | 集团ID |
| `status` | tinyint | YES | 1 |  |  |
| `sort` | int | YES | 0 |  |  |
| `create_time` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `update_time` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## sys_position_role 岗位-角色绑定(岗位身份动作来源)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `position_id` | bigint | NO | NULL | PRI |  |
| `role_id` | bigint | NO | NULL | PRI |  |

## sys_position_rule 岗位-权限规则关联表

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `position_id` | bigint | NO | NULL | MUL |  |
| `rule_id` | bigint | NO | NULL | MUL |  |

## sys_resource 权限资源注册表(WP2 规格书 §2.1)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `module_code` | varchar(50) | NO | NULL | MUL |  |
| `resource_code` | varchar(50) | NO | NULL |  |  |
| `name` | varchar(100) | NO | NULL |  |  |
| `owner_column` | varchar(64) | YES | NULL |  |  |
| `dept_column` | varchar(64) | YES | NULL |  |  |
| `region_column` | varchar(64) | YES | NULL |  |  |
| `office_column` | varchar(64) | YES | NULL |  |  |
| `tenant_column` | varchar(64) | NO | tenant_id |  |  |
| `default_anchor` | varchar(10) | NO | OWNER |  |  |
| `object_policy` | varchar(20) | NO | NONE |  |  |
| `status` | tinyint | NO | 1 |  |  |

## sys_role 角色表

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `group_id` | bigint | NO | 1 | MUL | 集团ID |
| `role_name` | varchar(50) | NO | NULL |  | 角色名称 |
| `role_code` | varchar(50) | NO | NULL | UNI | 角色编码 |
| `description` | varchar(200) | YES | NULL |  | 描述 |
| `data_scope` | varchar(20) | YES | self |  | 数据范围 all全部 custom自定义 region本大区及以下 office本办事处及以下 dept本部门及以下 team本人及下级 self仅本人（兼容值 dept_and_children 等同 dept；org/org_and_children 已废弃） |
| `sort_order` | int | YES | 0 |  |  |
| `status` | tinyint | YES | 1 |  |  |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `org_id` | bigint | YES | NULL |  |  |

## sys_role_menu 角色菜单关联表

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `role_id` | bigint | NO | NULL | MUL |  |
| `menu_id` | bigint | NO | NULL |  |  |

## sys_role_menu_admin_bak_20261114 

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `role_id` | bigint | NO | NULL |  |  |
| `menu_id` | bigint | NO | NULL |  |  |
| `backed_at` | datetime | NO | NULL |  |  |

## sys_role_org 角色-组织关联表

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `role_id` | bigint | NO | NULL | MUL |  |
| `org_id` | bigint | NO | NULL | MUL |  |
| `include_children` | tinyint | YES | 0 |  |  |

## sys_role_rule 角色-权限规则关联表

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `role_id` | bigint | NO | NULL | MUL |  |
| `rule_id` | bigint | NO | NULL | MUL |  |

## sys_rule_version 规则版本(append-only,防抵赖同 sys_audit_log)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `rule_key` | varchar(100) | NO | NULL | MUL | 规则键(=sys_config.config_key,如 customer.protection.days) |
| `old_value` | varchar(500) | YES | NULL |  | 变更前值 |
| `new_value` | varchar(500) | NO | NULL |  | 变更后值 |
| `operator_id` | bigint | YES | NULL |  | 操作者 |
| `operator_name` | varchar(64) | YES | NULL |  |  |
| `remark` | varchar(500) | YES | NULL |  | 变更说明(可选) |
| `created_at` | datetime | NO | CURRENT_TIMESTAMP |  |  |

## sys_scope_type 数据范围类型(12 档)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `code` | varchar(24) | NO | NULL | PRI |  |
| `name` | varchar(50) | NO | NULL |  |  |
| `sort_order` | int | NO | 0 |  |  |
| `status` | tinyint | NO | 1 |  |  |

## sys_token_blacklist token撤销黑名单(DB兜底)

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `jti` | varchar(64) | NO | NULL | UNI | JWT jti |
| `user_id` | bigint | NO | NULL |  |  |
| `expires_at` | datetime | NO | NULL | MUL | token 过期时刻(行可清理) |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## sys_user 用户表

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `username` | varchar(50) | NO | NULL | UNI | 登录账号 |
| `password` | varchar(200) | NO | NULL |  | 密码(BCrypt) |
| `real_name` | varchar(50) | NO | NULL |  | 真实姓名 |
| `phone` | varchar(20) | YES | NULL |  | 手机号 |
| `email` | varchar(100) | YES | NULL |  | 邮箱 |
| `wechat_openid` | varchar(128) | YES | NULL | UNI | 微信 openid（绑定后唯一） |
| `wechat_unionid` | varchar(128) | YES | NULL | UNI | 微信 unionid（可选，绑定后唯一） |
| `avatar` | varchar(500) | YES | NULL |  | 头像URL |
| `dept_id` | bigint | YES | NULL | MUL | 所属部门ID |
| `office_id` | bigint | YES | NULL | MUL | 所属办事处ID |
| `manager_id` | bigint | YES | NULL |  | 直接上级 |
| `data_scope_override` | varchar(20) | YES | NULL |  | 用户级数据范围覆盖(空=跟随角色；取值见 DataScopeType.code) |
| `storage_quota` | bigint | YES | 10737418240 |  | 私人存储空间配额(字节,默认10GB) |
| `storage_used` | bigint | YES | 0 |  | 已用存储空间(字节) |
| `status` | tinyint | YES | 1 |  | 状态 0禁用 1正常 |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `deleted` | tinyint | YES | 0 |  |  |
| `org_id` | bigint | YES | NULL |  |  |
| `leave_status` | varchar(20) | YES | NULL |  |  |
| `leave_date` | datetime | YES | NULL |  |  |
| `leave_reason` | varchar(500) | YES | NULL |  |  |
| `pwd_reset_required` | tinyint | NO | 0 |  | 1=必须先改密才能使用系统(首登/管理员重置后)(V10) |
| `pwd_changed_at` | datetime | YES | NULL |  | 改密时刻(token撤销依据,DB级) |
| `perm_version` | int | NO | 0 |  | 权限版本号(缓存自愈比对) |
| `deleted_at` | datetime | YES | NULL |  |  |
| `deleted_by` | bigint | YES | NULL |  |  |
| `deleted_reason` | varchar(255) | YES | NULL |  |  |
| `delete_source` | varchar(20) | YES | NULL |  |  |
| `account_kind` | varchar(16) | NO | normal |  | 账号类型：normal=普通账号，service=服务账号（监控、冒烟等，不进选人下拉） |

## sys_user_archive 

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `username` | varchar(50) | YES | NULL |  |  |
| `real_name` | varchar(100) | YES | NULL |  |  |
| `phone` | varchar(20) | YES | NULL |  |  |
| `email` | varchar(100) | YES | NULL |  |  |
| `dept_id` | bigint | YES | NULL |  |  |
| `office_id` | bigint | YES | NULL |  |  |
| `org_id` | bigint | YES | NULL |  |  |
| `manager_id` | bigint | YES | NULL |  |  |
| `role_names` | varchar(500) | YES | NULL |  |  |
| `data_scope` | varchar(50) | YES | NULL |  |  |
| `leave_status` | int | YES | NULL |  |  |
| `leave_date` | date | YES | NULL |  |  |
| `leave_reason` | varchar(500) | YES | NULL |  |  |
| `deleted_by` | bigint | YES | NULL |  |  |
| `deleted_reason` | varchar(500) | YES | NULL |  |  |
| `original_created_at` | datetime | YES | NULL |  |  |
| `deleted_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## sys_user_column_pref 用户表格列显示偏好

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `user_id` | bigint | NO | NULL | MUL | 用户ID |
| `page_key` | varchar(50) | NO | NULL |  | 页面标识(如 incentive-record) |
| `columns` | json | YES | NULL |  | 显示列 key 数组(JSON), null=使用默认 |
| `created_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |
| `updated_at` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## sys_user_org 用户级自定义授权组织

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `user_id` | bigint | NO | NULL | MUL |  |
| `org_id` | bigint | NO | NULL |  |  |
| `include_children` | tinyint | YES | 0 |  |  |

## sys_user_pick_recent 选人组件「最近」页签：谁最近选过谁（每人留几个由应用自己维护）

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `user_id` | bigint | NO | NULL | MUL | 谁选的（sys_user.id） |
| `picked_user_id` | bigint | NO | NULL |  | 被选的人（sys_user.id） |
| `picked_at` | datetime | NO | CURRENT_TIMESTAMP |  | 最近一次选中并确认的时间 |

## sys_user_position 用户-岗位关联表

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `user_id` | bigint | NO | NULL | MUL |  |
| `position_id` | bigint | NO | NULL | MUL |  |
| `is_primary` | tinyint | YES | 0 |  |  |
| `create_time` | datetime | YES | CURRENT_TIMESTAMP |  |  |

## sys_user_role 用户角色关联表

| 字段 | 类型 | 可空 | 默认 | 键 | 说明 |
|---|---|---|---|---|---|
| `id` | bigint | NO | NULL | PRI |  |
| `user_id` | bigint | NO | NULL | MUL |  |
| `role_id` | bigint | NO | NULL | MUL |  |
| `source` | varchar(10) | NO | MANUAL |  |  |
| `expire_at` | datetime | YES | NULL |  |  |
| `created_by` | bigint | YES | NULL |  |  |

