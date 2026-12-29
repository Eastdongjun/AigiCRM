# 架构技术债清单（ArchUnit 2026-08-03 全量扫描）

> 分层约束规则：Controller 不得依赖 Mapper/Entity（controller -> service -> mapper/entity）。
> 处置策略：**改到哪修到哪**——重构一个 Controller，就从本清单移除一个。

## 标准答案（已重构）

- **StatisticsController**（624 行 → 62 行薄壳 + StatisticsQueryService 602 行）✅ 已合规，作为后续重构模板
- **AuthController**（2026-12-09）✅ 已合规：登录日志的拼行与写库原样搬进 `SysLogService.recordLogin`，
  控制器不再查 Mapper、也不再直接用实体，两条分层规则都不再放行它
- **SysMenuController**（2026-12-10，CONTROLLER-ENTITY-CLEANUP-DELTA）✅ 已合规：只换类型、不改行为——
  出参由实体换成同字段的 `SysMenuResponse`，转换放在 `SysMenuFacade`（原 `SysMenuService` 不动）；
  URL、权限码、方法名、发出去的 JSON 都没变（`SysMenuControllerShapeTest` 在搬之前先钉、搬之后原样通过）
- **SysLogController**（2026-12-10，CONTROLLER-ENTITY-CLEANUP-DELTA）✅ 已合规：只换类型、不改行为——
  列表出参换成同字段的 `SysLogResponse`，在服务给的分页对象上换记录（分页对象本身原样发出）；转换放在 `SysLogFacade`
  （原 `SysLogService` 不动）；URL、权限码、方法名、发出去的 JSON 都没变（`SysLogControllerShapeTest` 同上）
- **SysGroupController**（2026-12-10，CONTROLLER-ENTITY-CLEANUP-DELTA）✅ 已合规：只换类型、不改行为——
  入参换成同字段的 `SysGroupRequest`、出参换成 `SysGroupResponse`；新增时的校验逐字从控制器搬进 `SysGroupFacade`
  （原 `SysGroupService` 不动）；URL、权限码、方法名、发出去的 JSON、被拒绝时的响应都没变（`SysGroupControllerShapeTest` 同上）
- **ApprovalConfigController**（2026-12-11，CONTROLLER-ENTITY-CLEANUP-DELTA）✅ 已合规：只换类型、不改行为——
  入参换成同字段的 `ApprovalConfigRequest`、出参换成 `ApprovalConfigResponse`，转换放在 `ApprovalConfigFacade`
  （原 `ApprovalConfigService` 不动；控制器里原本没有校验，流程类型的白名单一直在服务里）；
  URL、权限码、方法名、发出去的 JSON、操作日志都没变（`ApprovalConfigControllerShapeTest`、
  `ApprovalConfigControllerFullEnvIT` 在搬之前先钉、搬之后原样通过）
- **SysPermissionRuleController**（2026-12-11，CONTROLLER-ENTITY-CLEANUP-DELTA）✅ 已合规：只换类型、不改行为——
  入参换成同字段的 `SysPermissionRuleRequest`、出参换成 `SysPermissionRuleResponse`；新增时四个必填项的校验逐字从控制器
  搬进 `SysPermissionRuleFacade`（原 `SysPermissionRuleService` 不动）；URL、权限码、方法名、发出去的 JSON、
  操作日志、被动作守卫拦下时的响应都没变（`SysPermissionRuleControllerShapeTest`、`SysPermissionRuleControllerFullEnvIT` 同上）
- **SysConfigController**（2026-12-11，CONTROLLER-ENTITY-CLEANUP-DELTA）✅ 已合规：只换类型、不改行为——
  入参换成同字段的 `SysConfigRequest`、出参换成 `SysConfigResponse`；整表保存的校验（改 logo 要管理员且只能指到 public 下的文件、
  核心客户双门槛）逐字从控制器搬进 `SysConfigFacade`（原 `SysConfigService` 不动；上传目录仍由控制器持有、保存时传给门面）；
  公开配置的白名单留在控制器里（权限矩阵那条读源码的钉不用动），门面只多给一个不含实体的「键 → 值」；
  URL、权限码、方法名、发出去的 JSON、操作日志、匿名接口的边界都没变（`SysConfigControllerShapeTest`、
  `SysConfigControllerFullEnvIT` 同上）
- **SysRoleController**（2026-12-11，CONTROLLER-ENTITY-CLEANUP-DELTA）✅ 已合规：只换类型、不改行为——
  入参换成同字段的 `SysRoleRequest`、出参换成 `SysRoleResponse`；新增时的校验逐字从控制器搬进 `SysRoleFacade`
  （原 `SysRoleService` 不动）；URL、权限码、方法名、发出去的 JSON、操作日志、被动作守卫拦下时的响应都没变
  （`SysRoleControllerShapeTest`、`SysRoleControllerFullEnvIT` 同上）
- **SysDeptController**（2026-12-11，CONTROLLER-ENTITY-CLEANUP-DELTA）✅ 已合规：只换类型、不改行为——
  入参换成同字段的 `SysDeptRequest`、出参换成同字段的 `SysDeptResponse`（树和列表的子节点逐层换）；新增、修改时
  「部门名称不能为空」的校验逐字从控制器搬进 `SysDeptFacade`（原 `SysDeptService` 不动）；组织管理员的三个接口
  本来就不碰实体、原样留在控制器；URL、权限码、方法名、发出去的 JSON、操作日志、被动作守卫拦下时的响应都没变
  （`SysDeptControllerShapeTest`、`SysDeptControllerFullEnvIT` 同上）
- **SysPositionController**（2026-12-11，CONTROLLER-ENTITY-CLEANUP-DELTA）✅ 已合规：只换类型、不改行为——
  入参换成同字段的 `SysPositionRequest`、列表和「用户的岗位」的出参换成 `SysPositionResponse`（不入库的 ruleIds 一栏也在），
  「岗位的规则」读接口的出参换成已有的 `SysPermissionRuleResponse`；新增时名称、编码两个必填项的校验，
  和「指派带规则的岗位要 `system:user:assign`」的提权防护逐字从控制器搬进 `SysPositionFacade`（原 `SysPositionService` 不动）；
  URL、权限码、方法名、发出去的 JSON、操作日志、被动作守卫拦下时的响应都没变
  （`SysPositionControllerShapeTest`、`SysPositionControllerFullEnvIT` 同上）
- **SysDictController**（2026-12-11，CONTROLLER-ENTITY-CLEANUP-DELTA）✅ 已合规：只换类型、不改行为——
  字典类型的入参换成 `SysDictTypeRequest`、出参换成 `SysDictTypeResponse`，字典数据的入参换成 `SysDictDataRequest`、
  出参换成 `SysDictDataResponse`（字段都逐个同名同类型）；新建、编辑时名称 / 编码 / 所属类型 / 标签的校验逐字从控制器
  搬进 `SysDictFacade`（原 `SysDictService` 不动）；模块下拉那一个接口不碰实体，照旧直接问服务；
  URL、权限码、方法名、发出去的 JSON、操作日志、被动作守卫拦下时的响应都没变
  （`SysDictControllerShapeTest`、`SysDictControllerFullEnvIT` 同上）
- **ReminderController**（2026-12-11，CONTROLLER-ENTITY-CLEANUP-DELTA）✅ 已合规：只换类型、不改行为——
  提醒列表的出参换成同字段的 `BizReminderResponse`（不入库的客户名、负责人姓名、部门名、最近开票日期也在），
  就在服务给的分页对象上把记录换掉（分页对象本身原样发出），转换放在 `ReminderFacade`（原 `ReminderService` 不动）；
  其余六个接口本来就不碰实体，照旧直接问服务；URL、权限码、方法名、发出去的 JSON、操作日志、
  被动作守卫拦下时的响应都没变（`ReminderControllerShapeTest`、`ReminderControllerFullEnvIT` 同上）
- **FileController**（2026-12-11，CONTROLLER-ENTITY-CLEANUP-DELTA）✅ 已合规：只换类型、不改行为——
  上传、替换、回滚、分片上传完成、文件列表、「分享给我的」、按存储键取到的文件，出参换成同字段的 `BizFileResponse`；
  文件夹树的出参换成 `BizFileFolderResponse`、建夹的入参换成 `BizFileFolderRequest`（子夹逐层换）；
  上传时法布施空间的落夹规则、上传和替换的空文件兜底逐字从控制器搬进 `FileFacade`（原 `FileService` 不动），
  控制器不再直接依赖 `FabushiFolderService`；按存储键取文件改成门面回一个不含实体的「文件 + 这个人能不能下载」，
  下载和匿名下载里的路径校验、404 / 403 的判定原样留在控制器；其余接口本来就不碰实体，照旧直接问服务；
  URL、权限码、方法名、发出去的 JSON、操作日志、被动作守卫拦下时的响应都没变
  （`FileControllerShapeTest`、`FileDownloadShapeTest`、`FileControllerFullEnvIT` 在搬之前先钉、搬之后原样通过）
- **ScoreController**（2026-12-12，CONTROLLER-ENTITY-CLEANUP-DELTA · 高风险批）✅ 已合规：只换类型、不改行为——
  学分项新增、编辑的入参换成同字段的 `ScoreItemRequest`、新增的出参换成 `ScoreItemResponse`（不入库的大类显示名、逻辑删除标记也在）；
  新增时类别 / 产品两个必填项的校验逐字从控制器搬进 `ScoreFacade`（原 `ScoreService` 不动，连排序号默认排到最后的那段一起留在服务里）；
  表格、批量保存、排行、导出本来就不碰实体，经门面原样转给服务；URL、权限码、方法名、发出去的 JSON、操作日志、
  被动作守卫拦下时的响应都没变（`ScoreControllerShapeTest`、`ScoreControllerFullEnvIT` 在搬之前先钉、搬之后原样通过）
- **SysUserController**（2026-12-12，CONTROLLER-ENTITY-CLEANUP-DELTA · 高风险批）✅ 已合规：只换类型、不改行为——
  新增、编辑的入参换成同字段的 `SysUserRequest`，分页的记录和详情的出参换成 `SysUserResponse`；口令和两个微信编号在这两个类上
  照旧标着 `@JsonIgnore`（请求体里带了也不绑、发出去的 JSON 里没有）——登记簿的字段对账钉逐个比 Jackson 注解，少一个就红；
  入口上「新增只许平台管理员或组织管理员」「编辑 / 重置密码 / 删除先看管不管得了这个人」两道判定原样留在控制器（权限矩阵有读源码的钉；
  **2026-12-15 起「新增」不再要求组织管理员身份**：改成目标部门 / 办事处 / 组织要落在操作人「用户管理」档位的范围内，三道判定都按档位算，
  见 PERM-CODE-TIER-DELTA-20261215）；
  重置密码、本人改密、删除本来就不碰实体，经门面原样转给服务；URL、权限码、方法名、发出去的 JSON、操作日志、
  被动作守卫拦下时的响应都没变（`SysUserControllerShapeTest`、`SysUserControllerFullEnvIT` 在搬之前先钉、搬之后原样通过）
- **ApprovalController**（2026-12-12，CONTROLLER-ENTITY-CLEANUP-DELTA · 高风险批）✅ 已合规：只换类型、不改行为——
  七个接口里只有分页的记录是实体，换成同字段的 `ApprovalResponse`（不入库的申请人姓名、客户姓名、「当前该不该我审」也在），
  就在服务给的分页对象上把记录换掉（分页对象本身原样发出），转换放在 `ApprovalFacade`（原 `ApprovalService` 不动）；
  其余六个接口的入参出参本来就是 Map / 基本类型，照旧直接问服务；
  URL、权限码、方法名、发出去的 JSON、操作日志、被动作守卫拦下时的响应都没变
  （`ApprovalControllerShapeTest`、`ApprovalControllerFullEnvIT` 在搬之前先钉、搬之后原样通过）
- **SeaController**（2026-12-12，CONTROLLER-ENTITY-CLEANUP-DELTA · 高风险批）✅ 已合规：只换类型、不改行为——
  十二个接口里碰实体的五处换了类型：公海列表的记录换成同字段的 `SeaPoolResponse`（不入库的客户名、原负责人姓名、
  「能不能改 / 删 / 捞」也在），池配置的两个列表换成 `SeaConfigResponse`（不入库的展示用名称也在），新建 / 编辑的请求体换成 `SeaConfigRequest`；
  编辑时「公海池名称不能为空」的校验逐字从控制器搬进 `SeaFacade`（原 `SeaService`、`SeaConfigService` 不动；新建照旧不校验，这是既有行为）；
  其余接口本来就不碰实体，照旧直接问服务；URL、权限码、方法名、发出去的 JSON、操作日志、被动作守卫拦下时的响应都没变
  （`SeaControllerShapeTest`、`SeaControllerFullEnvIT` 在搬之前先钉、搬之后原样通过）
- **IncentiveController**（2026-12-12，CONTROLLER-ENTITY-CLEANUP-DELTA · 高风险批）✅ 已合规：只换类型、不改行为——
  十八个接口里碰实体的六处换了类型：类别树换成同字段的 `IncentiveCategoryResponse`（子类别一层层也是它、角标记录数也在），
  记录列表换成 `IncentiveRecordResponse`（服务回填的姓名、文件名、文件行级权限这些不入库的也在），类别和记录的新建 / 编辑的请求体换成
  `IncentiveCategoryRequest`、`IncentiveRecordRequest`（实体上那五对「编号列表 ↔ 编号串」的设值 / 取值方法两边都有，读写用实体上同一份实现，
  实体上那两个方法为此改成公开静态）；新建时「类别名称不能为空」的校验逐字从控制器搬进 `IncentiveFacade`（原 `IncentiveService` 不动）；
  控制器判「是不是本人的记录」时读的那条记录改从门面拿（转成出参）——归属判定、两处 403、授权快速通道都还在控制器里，一行没动；
  其余接口本来就不碰实体，照旧直接问服务；URL、权限码、方法名、发出去的 JSON、操作日志、被动作守卫拦下时的响应都没变
  （`IncentiveControllerShapeTest`、`IncentiveControllerFullEnvIT` 在搬之前先钉、搬之后原样通过）
- **CustomerController**（2026-12-12，CONTROLLER-ENTITY-CLEANUP-DELTA · 高风险批，清单里最后一个）✅ 已合规：只换类型、不改行为——
  三十八个接口里碰实体的换了类型：列表（在服务给的分页对象上原地换记录）、详情和释放时读的那一条换成同字段的 `CustomerResponse`
  （不入库的负责人、管理上级、办事处、大区、部门名称也在），跟进日志、生命线、客情指标、分享、联系人、开票记录、回款记录换成各自的 Response，
  新建 / 编辑、组合提交（原来控制器里的嵌套类搬成 `CustomerWithIndicatorRequest`）、跟进日志、指标、联系人的请求体换成各自的 Request；
  新建时「客户名称不能为空」的校验逐字从控制器搬进 `CustomerFacade`（原几个服务不动）；导出的查行、按字段码裁明细、字典转中文、写工作簿
  四步也搬进门面（先后没变），留痕还在控制器；访问校验、归属判定、「跟进内容不能为空」那道校验（排在访问校验前面，先后不能变）、
  没有财务码 / 联系人码时不问服务、幂等都原样留在控制器（权限矩阵和四个契约脚本有读源码的钉）；
  其余接口本来就不碰实体，照旧直接问服务；URL、权限码、方法名、发出去的 JSON、操作日志、被动作守卫拦下时的响应都没变
  （`CustomerControllerShapeTest`、`CustomerControllerFullEnvIT` 在搬之前先钉、搬之后原样通过）

**到这里 2026-12-09 核对的 18 个控制器全部清完：`ArchitectureTest` 的两份放行清单都是空的，控制器再直接用实体或直查 Mapper 就会红。**

## 只清掉一半的

（2026-12-12 起没有：公海控制器把实体那一半也清了，移到上面「标准答案」。）

## 待重构清单（2026-12-09 核对 18 个；此后按 CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 清一个减一个，行号不重排）

> SysOrgController 已删除（2026-08-09 sys_dept/sys_org 双表收口）、
> SysLegalEntityController 已删除（2026-08-13 孤儿端点清理），从清单移除。
> AuthController 已于 2026-12-09、SeaController 已于 2026-12-12、CustomerController 已于 2026-12-12 重构完成，都移到上面「标准答案」。

| # | Controller | 模块 | 风险等级 |
|---|-----------|------|---------|

（2026-12-12 起没有：客户控制器也清完了，清单清零。）

## 重构模板（照 StatisticsController 做）

1. 新建 `XxxQueryService`（注入 mapper，搬入查询+组装逻辑，写 5 要素注释）
2. Controller 瘦身为路由壳（@PreAuthorize + Result.ok(service.xxx())）
3. 从 ArchitectureTest.java 的放行清单移除该类名。2026-12-09 起两条规则各有一份：`TECH_DEBT_MAPPER`
   （仍直查 Mapper）与 `TECH_DEBT_ENTITY`（仍直接用实体）；只清掉一类就只从那一份里移除
4. `mvn -Dtest=ArchitectureTest test` 必须绿

## 检查命令

```bash
cd aigicrm-backend && mvn -q -Dtest=ArchitectureTest test
```

## 三脚本交叉核对发现（2026-08-03 完整检查）

> CI 中三脚本为必跑步骤；以下问题需修复后 CI 才能绿。

### 1. Schema/Entity 漂移（12+ 处）— aigicrm_database_test.sql 落后于实体

- SQL 缺表：biz_approval_config、sys_group、sys_legal_entity、sys_org、sys_org_admin、sys_permission_rule、sys_position、sys_position_rule
- SQL 缺列：biz_approval_node.config_id/sign_mode、biz_customer.group_id/legal_entity_id
- 处置：确认是否有对应迁移脚本（sql/migration-*.sql）；有则并入测试 SQL，无则补迁移

### 2. API Wiring 缺口（12 个 PUT 接口）

- /api/system/depts|dict|groups|legal-entities|menus|positions|roles|rules|users/{id} 等后端存在但前端 api 封装缺失
- 处置：前端补封装或确认前端使用方式后排除

### 3. 权限码未同步（system:rule:*、system:user:delete）

- SysPermissionRuleController / SysUserController 的 @PreAuthorize 权限码在 SQL 权限表中无对应记录
- 风险：与历史权限 403 事故同类（score:view 未绑角色）
- 处置：SQL 权限表补记录 + 绑定角色，测试环境验证

## 三脚本修复进展（2026-08-03 第二轮）

- ✅ 权限码：27 个缺失权限码已全部补入 sys_menu（含 score:view 历史 403 事故码）+ admin 角色绑定
- ✅ Schema：8 张缺表 + 2 表补列 + sys_org/sys_permission_rule 列名修正 + 3 张关联表，0 错误
- ⏳ API：剩 2 个（GET/PUT /system/roles/{roleId}/orgs）——**后端无此端点**，前端调用了不存在的接口，需业务确认（删前端或补后端）
- ℹ️ 5 个警告：sys_dept/sys_user_bak_wll_0721 为备份表无实体（正常噪音）

## 剩余问题闭环（2026-08-03 第三轮）

- ✅ role-orgs 2 个接口已补齐（SysRoleController GET/PUT /{id}/orgs + SysRoleService.updateOrgs）
- ✅ check_api_wiring 158/158 全匹配
- ✅ mvn 全量测试通过

## role-orgs 端到端验证（2026-08-03 第四轮）

- ✅ 后端接口已部署到测试环境（jar 替换 + 重启，健康检查 200）
- ✅ 冒烟测试 21/21 全过（含 role-orgs GET 断言，role=10 返回 200）
- ✅ 真实库无需迁移（新表与权限码均已存在）

## 权限体系扩展性结论（2026-08-03 实测）

- ✅ 新增角色机制正常：创建角色→分配菜单→绑定用户→权限即时生效（403/200 正确）
- ⚠️ **数据范围口径待业务确认**：org/org_and_children 当前按"客户负责人所属组织"过滤。
  客户 578 属大区48办事处49 但负责人是 admin（不在大区48）→ 大区经理不可见。
  若业务要求"按客户所属组织（officeId→大区）"过滤，需改 CustomerService.applyDataScope 口径。
- ⚠️ **org_id 维护要求**：管理角色（org/org_and_children）生效前提是用户维护 org_id；
  为空时自动降级"仅本人"（安全方向正确，不越权不 500）。
  新增管理岗用户时需在用户管理设置组织字段。

## 历史备份表清理（2026-08-16）

- ✅ 8 张 `*_bak_*` 历史快照表已归档 NAS `backup/archive/bak-tables-20260816/`（每表独立 .sql）后从生产删除（生产 63→55 表；其中 2 张空表）。
- ✅ 删除已版本化：`V19__drop_backup_tables.sql`（DROP IF EXISTS，幂等）——防止空库按 V1 重建时 bak 表复活；本文件尚未部署到生产（生产表已手删，下次常规部署时 V19 自动生效）。
- ✅ 数据字典已重生成（55 表，bak 表章节清零）；审查基准 dump 已重导出（55 表，无 bak 噪音）。

## 租户白名单登记漂移（2026-11-23 评审登记 · CODE-REVIEW-20261123 R1-01 / R2-01）

> 契约：`scripts/check-tenant-table-registry.sh`（2026-11-23 新增，已接入 `dev-verify.sh contracts`）
> 现状（2026-11-23 收口后）：迁移内存活 `biz_*` 表 28 张，`MybatisPlusConfig.TENANT_TABLES` 登记 **52 张**，
> 豁免 2 张（`biz_form_draft` / `biz_incentive_read`，理由见文末），**`PENDING_FIX` 已清空，脚本零 WARN**。

**本次新增代码引入（R1-01）—— ✅ 2026-11-23 已闭合**

**处置结论：单集团模式**（用户 2026-11-23 确认）。系统只服务一个集团，`tenant_id` 恒为 1。

| 表 | 原问题 | 处置 |
|---|---|---|
| `biz_fabushi_recitation` | 无 `tenant_id` 列 + 未登记 | **`V2026.11.23.5` 补列**（`bigint NOT NULL DEFAULT '1'`，位于 `user_id` 之后），随后登记白名单 |
| `biz_fabushi_shelf_group` | 有 `tenant_id`，未登记 | **已登记**。单集团下 10 个 `user_id=0` 模板行 `tenant_id=1`，可见性正确 |
| `biz_fabushi_bookmark` | 有 `tenant_id`，未登记 | **已登记** |

**为什么单集团也要登记**：不登记 = 写入靠 `DEFAULT 1` 兜、查询完全不过滤，属**隐式契约**；登记后插件自动补 `tenant_id=1`、查询自动过滤，单集团下结果集不变但契约显式。既有 12 张 `biz_fabushi_*` 表全部登记，新 3 张不登记会造成范式断裂，下一个人会照抄错的那个。

**补列成本说明**：本表尚未上生产（生产实测落后 5 个迁移 / 缺 3 张新表，见部署文档 §2），此刻补列**零回填**；若等生产上线后再补，就要 ALTER 有数据的表。

**验证**：163 迁移在 `utf8mb4_general_ci` 与 `utf8mb4_0900_ai_ci` 两种库下各重放一次全成功；52 张白名单表 `tenant_id` 列齐全（等价于生产 `verifyTenantColumns` 启动自检通过）。

---

### 单集团假设：开通第二集团前的阻断项（2026-11-23 登记）

> 当前架构假定 **单集团**（`tenant_id` 恒 1）。这不是"暂时没配第二个"，而是**有代码依赖这个前提**。
>
> **实证（2026-11-23 直连生产）**：53 张含 `tenant_id` 的表、共 **5764 行**，
> `tenant_id` **只有 `1` 一个值，零例外**。详见 `03-阶段/06-测试/02-证据/PROD-BASELINE-20261123.md` §二。
>
> 开通第二集团前，以下四项必须先处理，否则会静默产生错误行为：

| # | 位置 | 问题 | 后果 |
|---|---|---|---|
| MG-1 | `biz_fabushi_shelf_group` 的 10 个自动组模板行（`user_id=0, tenant_id=1`） | 模板行只有一份，不会按集团复制 | 集团 2 的用户**看不到任何自动分组**，书架功能残缺 |
| MG-2 | `biz_fabushi_shelf_group` 唯一键 `uk_fb_shelf_group_user_name (user_id, name)` | **不含 `tenant_id`** | 集团 2 插入同名自动组时**唯一键冲突**，迁移/初始化直接失败。需改为 `(tenant_id, user_id, name)` |
| MG-3 | 全库 `tenant_id` 均无单独索引（既有 12 张 `biz_fabushi_*` 亦如此） | 单集团下选择性为 0，建索引无意义 | 多集团后租户过滤列无索引，大表全扫。需按访问路径补 `(tenant_id, ...)` 复合索引 |
| MG-4 | 权限中心裸 SQL 硬编码 `tenant_id = 1`（`PermCenterGrantService` 13 处 + 类头锚注释已登记；`PermCenterService`、`SysUserService`、`RecycleService`、`SysRoleService`、`RolePermScopeService` 等存量） | 绕过租户插件，`sys_perm_grant` / `sys_perm_epoch` / `sys_perm_module` 等新表与相关读写不区分租户 | 第二集团上线后会跨集团读写权限授权；开通前必须把批量裸 SQL 改为动态租户（`PermCenterGrantService` 类头已留锚注释指向本条） |

**关闭条件**：确定要支持多集团时，把本节升为独立需求，MG-1~MG-4 逐项落地后才可开通第二集团。

---

**既有漂移（R2-01）—— ✅ 2026-11-23 已闭合（12 张全部收口）**

12 张逐表取证后分两类处置。取证方法：迁移块级判定（`CREATE TABLE`/`ALTER TABLE` 块内是否有
`tenant_id`）＋ 测试库 `information_schema` 列定义 ＋ 行数据 `tenant_id` 分布 ＋ 代码访问路径盘点。

| 表 | 库中 tenant_id | 存量行数 / 取值 | 访问路径 | 处置 |
|---|---|---|---|---|
| `biz_file_grant` | `NOT NULL DEFAULT 1` | 178 行 / 仅 `1` | MP 实体 + 注解 SQL；业务层另显式过滤 | **登记** |
| `biz_file_link` | `NOT NULL DEFAULT 1` | 0 行 | **代码零引用** | **登记**（防照抄） |
| `biz_file_version` | `NOT NULL DEFAULT 1` | 0 行 | MP 实体 + 3 条平铺 `@Select` | **登记** |
| `biz_folder_type_default` | `NOT NULL DEFAULT 1` | 62 行 / 仅 `1` | MP 实体 | **登记** |
| `biz_lifecycle_item` | `NOT NULL DEFAULT 1` | 0 行 | JdbcTemplate（`LifecycleService`） | **登记** |
| `biz_lifecycle_request` | `NOT NULL DEFAULT 1` | 0 行 | JdbcTemplate（`LifecycleService`） | **登记** |
| `biz_recycle_bin` | `NOT NULL DEFAULT 1` | 29 行 / 仅 `1` | JdbcTemplate（`RecycleBinService`/`RecycleService`） | **登记** |
| `biz_sea_config_region` | `NOT NULL DEFAULT 1` | 4 行 / 仅 `1` | **代码零引用**（已被带 JSON 列的 `biz_sea_config` 取代） | **登记**（防照抄） |
| `biz_sea_config_scope` | `NOT NULL DEFAULT 1` | 175 行 / 仅 `1` | **代码零引用** | **登记**（防照抄） |
| `biz_upload_session` | `NOT NULL DEFAULT 1` | 0 行 | JdbcTemplate（`FileChunkUploadService`） | **登记** |
| `biz_form_draft` | **无此列**，租户维度是 `group_id` | 3 行 | MP 实体 + Mapper | **EXEMPT** |
| `biz_incentive_read` | **无此列** | 1632 行 | 仅 JdbcTemplate，无 MP 实体/Mapper/XML | **EXEMPT** |

**登记 10 张的安全性依据**：`tenant_id` 取值集合恒为 `{1}`，零 NULL、零其他集团 ⇒ 单集团前提下
插件追加 `tenant_id=1` 不改变结果集，**无数据可见性变化**。同时纳入 `verifyTenantColumns` 启动自检。
其中 3 张（`biz_file_link`、`biz_sea_config_region`、`biz_sea_config_scope`）当前无任何代码引用，
登记属"防下一个人照抄错范式"；确需清理应走 `DROP` 迁移，而不是留在灰区。

**豁免 2 张的理由（不是"不属租户维度"，而是"不适用该插件"）**：

- `biz_form_draft`：租户维度列是 `group_id`。MP 3.5.6 的 `TenantLineHandler#getTenantIdColumn()`
  是**全局单值**，无法按表切换列名，所以进不了白名单。隔离由业务层保证——
  `FormDraftService:39/61/104/119` 四处读写全部 `.eq(getGroupId, groupId)`，保存时 `:92 setGroupId`；
  `FormDraftController:32/40/57/67` 的 `groupId` 取自 `GroupScopeUtil.currentGroupOrNull()`（会话），
  不取客户端入参，无越权入口。**硬加一个平行 `tenant_id` 列会造出两个租户真相源，比现状更差。**
- `biz_incentive_read`：无 `tenant_id` 列，且**无任何 MyBatis-Plus 访问路径**（无 `@TableName` 实体、
  无 Mapper、无 XML、无注解 SQL）。6 处访问全在 JdbcTemplate（`IncentiveService:462/465/1675/1687/1807`、
  `RecycleService:290/729/1007/1017`），按 `user_id`/`record_id` 归属过滤，两者均来自已被租户隔离的上下文。
  ⚠️ **诚实说明**：`check-native-sql-tenant-scope.sh` 是**文件级**判定（文件内出现一次 `tenant_id`
  即整文件合格），`IncentiveService` 通过该门禁**不等于**上面几条语句被逐条限定；此处豁免依据是
  上面那条归属链路，不是那个脚本。该脚本的粗粒度本身是另一笔待改进项。

**验证**：`bash scripts/check-tenant-table-registry.sh` → `白名单表 52 张`，**零 WARN**，退出码 0；
新增参数化测试 `MybatisPlusConfigTest#r201DriftTablesAreTenantIsolated`（10 个表逐个断言
`SELECT` 会被追加 `tenant_id` 条件），防止后续被删回灰区。

**关闭条件**：✅ 已达成——`PENDING_FIX` 清空，`EXEMPT` 有理由与证据，脚本零 WARN。


---

## Sonar 质量门未清项（2026-11-23 阶段 5 登记 · R3-01…R3-08）

> **历史快照**：以下数字是 2026-11-23 18:27 的状态；21:30 的关闭记录见文末
> 「R3 关闭记录」与证据 `STAGE5-DEBT-R3-20261123.md`。

> 完整证据：`03-阶段/06-测试/02-证据/STAGE5-DEBT-20261123.md`
> 门禁项目：本地 SonarQube `127.0.0.1:19000`，key `Eastdongjun_AigiCRM-local`，门 `AIGICRM-P0-5`
> 现状（2026-11-23 18:27 复扫）：**ERROR**（`new_blocker_violations=0`、`new_bugs=2`、
> `new_major_violations=289`、`new_security_hotspots_reviewed=0.0`）。
> 阶段 5 首轮把 BLOCKER 5→1、CRITICAL 15→0、BUG 10→3；18:27 拆出
> `FileBatchDeleteService` 后 BLOCKER 1→0、S6809 11→10、new_bugs 3→2、new_major 290→289。
> 剩余 2 条 BUG 是 `FileController:316/373` 的明确 404（R3-06，不为消红改 HTTP 语义）。

| 单号 | 规则 | 数量 | 为什么不能批量修 |
|---|---|---|---|
| R3-01 | `java:S5778` | 129 | 测试 lambda 内多次可能抛异常的调用；需逐例判断哪一次才是被测目标，批量改会把断言目标改错 |
| R3-02 | `java:S6204` | 54 | `Stream.toList()` 返回**不可变**列表，下游有 `add/remove/sort` 会抛 `UnsupportedOperationException`，须逐处确认可变性 |
| R3-03 | `java:S1168` | 36 | null→空集合是**契约变更**，调用方现有 null 判断变死代码，须先确认每个调用方语义 |
| R3-04 | `java:S6809` | 10 | 分布在 ApprovalService / CustomerService(×4) / RecycleService / RolePermScopeService / SysPositionService / TaskService(×2)；与 God class 拆分同源但**不是同一处**。`FileService:1294` 的 S2229+S6809 已随 `FileBatchDeleteService` 拆分修复（2026-11-23 18:27）；剩余 10 处需逐类抽 bean，不能靠一次 FileService 拆分全消 |
| R3-05 | `java:S112` | 7 | 需定义专用异常类型并改调用方捕获，属 API 设计变更 |
| R3-06 | `java:S6863` | 2 | 命中点 `FileController:316/373` 是 `ResponseEntity.notFound().build()`——**明确 404，规则与语义不符**，为消红改 HTTP 语义会伤前端 |
| R3-07 | 项目 key 收敛 / 新增代码基线 | — | 三处 key 并存（`Eastdongjun_AigiCRM` @SonarCloud、`Eastdongjun_AigiCRM-local` @本地、`aigicrm-backend-local` 陈旧）；且 `new_code_period=PREVIOUS_VERSION` 却从未设 `sonar.projectVersion`，导致全项目存量被算作「新增」 |
| R3-08 | `java:S1874` `selectBatchIds` | 69 | 机械替换但需同步约 40 处测试 mock（否则 `when(...)` 打不中静默返回 null）；MINOR 不阻断 |
| R3-09 | `java:S6813` | 1（同一写法共 10 处字段） | 可选依赖用字段注入：`SysUserService:93` 的 `recycleBinService` 随 2026-12-10 优化批次 2b 进了新代码窗口，已在本机 Sonar 标「接受」。同一写法另有 9 处字段（`FileController:46`、`FolderPermissionService:80`、`IncentiveService:63`、`ReminderService:78`、`LifecycleService:57` 与 `:61`、`RecycleService:101` 与 `:105`、`TaskService:51`）。项目里已有先例是改成 setter 注入（`ApprovalConfigService.setPermEpochService`、`FileGrantService.setJdbc`），要逐类改装配、改到哪修到哪，不在等值替换的批次里动 |

**2026-12-10 追加 R3-09**（优化执行计划批次 2b 带出来的）：动到的文件整份算新代码，上面这条既有问题跟着进了窗口；同文件里能顺手安全修掉的嵌套三目（`java:S3358`）已经单独一笔摊平，字段注入这条按「改到哪修到哪」留着。

**关闭条件**：逐条给出「已修 / 确认误报并写明理由 / 升为独立需求」的结论后，从本表删除。

**已修不登记（供对照）**：`S3252`×7、`S3516`、`S2447`×3、`S1948`×3、`S2229`×2（`TaskService` 自调用）、
`S6857`、`S1452`、`S2259`×4、`S3776`、`S2699`、`S1192`×2，共 26 处，明细见证据文档 §2.3。
**2026-11-23 18:27 追加**：`S2229 FileService:1294` + `S6809`×1 随批量删除拆出
`FileBatchDeleteService` 修复（批量删除改为经注入代理调用 `deleteFile`，单条事务语义不变）；
BLOCKER 1→0、S6809 11→10、new_bugs 3→2、new_major 290→289。

**环境噪声（非缺陷）**：JaCoCo 0.8.16 对 `net.sf.jsqlparser.parser.CCJSqlParserTokenManager#jjMoveNfa_0`
报 `MethodTooLargeException`（第三方生成代码方法体超限），插桩跳过该类，影响覆盖率统计完整性。

---

## R3 关闭记录（2026-11-23 21:30 实测）

> 证据：`03-阶段/06-测试/02-证据/STAGE5-DEBT-R3-20261123.md`
> 门禁：`Eastdongjun_AigiCRM-local` / `AIGICRM-P0-5` → **status=OK**。

| 条件 | 结果 |
|---|---|
| new_blocker / new_critical / new_bugs / new_vulnerabilities | **0** |
| new_major_violations | **0** |
| new_security_hotspots_reviewed | **100%** |
| new_duplicated_lines_density | **0.0%** |

- 本表 R3-01（S5778 129→0）、R3-02（S6204 54→0）、R3-03（S1168 36→0）、
  R3-04（S6809 10→0，随 S5.3 抽 bean）、R3-05（S112 新代码 0）、R3-08（S1874 69→2 历史）
  已关闭；R3-06（S6863 2 条）已按明确 404 语义处理，当前全量池无 open。
- S107 4 / S6813 1 / S6206 1 已在本轮清零（`CustomerListQuery`/`PageQuery`/`GrantCommand` record；
  可选 `JdbcTemplate` setter 注入；`IndicatorContext` record + 门槛 `List<BigDecimal>`）。
- 全量 open 301 条 = 0 BLOCKER / 0 CRITICAL / 153 MAJOR / 140 MINOR / 8 INFO；
  其中 153 MAJOR 主要是历史代码（S125 注释、旧参数签名等），不是新代码门禁对象。
- 后端 `./mvnw -o test` → 1309 / 0 / 0；God class：545 / 782 / 782（目标 800）。
- **未 push、未重新打 RC tag、未部署生产**；RC r2 仍冻结在 `d2026429`。

---

## 响应字段过滤器的既有缺陷（2026-12-11 登记 · 同日已修，FIELD-FILTER-ADVICE-FIX-DELTA-20261211）

> 证据：登记时 `00-治理/项目执行/01-AIGICRM/runs/20261210-controller-entity-cleanup/`（走真实的过滤器逐种数据试过）；
> 修复与验证 `00-治理/项目执行/01-AIGICRM/runs/20261211-field-filter-fix/`。

`common/engine/FieldFilterAdvice`：登录人的权限规则里有 `field_visible`（隐藏字段 / 只可见字段）时才生效。修之前在真实链路上实测
（应用整个启动，一条启用的规则经岗位绑到登录人）：

| 数据 | 修之前 | 修之后 |
|---|---|---|
| 对象（或对象列表、分页对象）里带 `LocalDateTime` / `LocalDate` / `LocalTime`，且这个字段没被规则去掉 | **HTTP 400 + 业务码 500「响应数据处理异常」**。它用另一套默认配置的 Jackson 2 把对象转成 Map，日期时间被写成数字数组；接着它对所有集合递归，把数组里的数字当对象再转，转不了就按「宁可报错也不原样返回」抛 500 | 正常，按规则过滤 |
| 标量列表（如 `List<String>`）、标量数据 | 同样报错 | 正常 |
| 经消息转换器发文件的 7 个接口（文件下载、登录页 logo、法布施统计导出等） | 同样报错 | 原样放行 |
| `Map` 里直接放的对象 | **不过滤，该隐藏的字段还在**（登记时把「数据是 Map」记成了正常，不准确） | 过滤 |
| 数据是 Map、空列表、`Result.ok()`、没有日期时间的对象 | 正常，规则生效 | 相同 |
| 登录人没有字段规则 | 不处理，原样返回 | 相同 |

- **更正**：登记时写的是「接口 500」，不准确。全局异常处理把业务码 500 映射成 HTTP 400，实际是 HTTP 400 + 业务码 500。
- 影响面（12-11 查清）：只有配了 `field_visible` 规则的登录人才会碰到。迁移 `V2026.11.09.4` 把当时 5 条启用的规则全部停用；
  测试库只读计数：规则 10 条全部停用、角色绑定和岗位绑定各 0 行——**目前没人踩得到**。但规则管理接口（新建 / 启用）和岗位绑定的
  入口都在，配一条就复现。生产库没数。
- 修法：过滤改在 JSON 树上做，树由应用对外发 JSON 的那一个 `JsonMapper` 生成；消息转换器分 JSON / YAML / 原样放行 / 拒绝四类；
  第四枚钉（`DtoShapeChecks.fieldFilterKeepsTheSameJson`）改成带着日期时间一起比（去掉了 `withoutDateTimes`）。
- 没动、另议的三条：(1) 规则按字段名全局生效，不分实体、不分嵌在第几层；(2) 配「只可见」时，不在名单里的嵌套对象整个没了；
  (3) `GlobalExceptionHandler` 把业务码 500 一律映射成 HTTP 400，不止这一处。

---

## 动作守卫拦下调用时回给调用方的响应（2026-12-11 登记 · 2026-12-12 已修）

> 证据：`00-治理/项目执行/01-AIGICRM/runs/20261211-fullenv-pin/`（「完整环境的钉」在三个样板控制器上落地时在真实链路上碰到，
> 另用临时探针量了另外两种返回类型）。

`common/engine/ActionGuardAspect`：登录人的权限规则里有 `action_control`（按实体禁用某些动作）时才生效。它拦下调用时不抛异常，
而是直接返回一个 `ResponseEntity`（403 +「操作被禁止: 动作 权限不足」）。但控制器方法声明的返回类型各不相同，
应用套在控制器上的代理要把切面返回的值转回声明的类型。按 49 个控制器类的公开方法粗分，在真实链路上实测：

| 控制器方法声明的返回类型 | 被守卫拦下时的实际表现 | 设计中的样子 |
|---|---|---|
| `Result<…>`（342 个方法，绝大多数接口） | **HTTP 500 +「系统异常，支持编号 S-…」**：代理里抛 `ClassCastException: ResponseEntity cannot be cast to Result`，落到全局兜底；服务端日志每拒一次记一条带堆栈的 ERROR | 403 + 守卫的文案 |
| `void`（9 个：客户导出、模板下载、文件下载 / 预览等） | **HTTP 200、正文为空**——调用方以为成功了，拿到的是空文件 | 403 + 守卫的文案 |
| `ResponseEntity<…>`（6 个：法布施统计导出、文件下载、登录页 logo 等） | 403 +「操作被禁止: 动作 权限不足」 | 相同 |

- **拦是拦住了**：三种情况下被拦的动作都没有执行（`Result` 这一种实测库没变、也不进操作日志；`void` 的导出正文为空，说明没写文件）。错的是回给调用方的那一下。
- 影响面（12-11 查清）：只有登录人配了 `action_control` 规则才会碰到。测试库只读计数：规则 10 条全部停用、角色绑定和岗位绑定各 0 行——
  **目前没人踩得到**；规则管理接口（新建 / 启用）和岗位绑定的入口都在，配一条就复现。生产库没数。
- 为什么一直没发现：此前没有在真实链路上（切面 + 控制器代理一起）跑过的用例；`ControllerMethodPinTest` 只在源码层面钉它的匹配规则。
  完整环境的钉把现状钉住了（`AbstractControllerFullEnvIT.assertDeniedByGuard`，一处断言），修的时候改那一处。
- 修法（属于改行为，要出变更单）：守卫改成抛一个专门的异常、由 `GlobalExceptionHandler` 回 403，不再依赖控制器方法的返回类型；
  `void` 的那 9 个接口一并从「200 空正文」变成 403。
- **2026-12-12 已修**（你 12-11 晚答复「7 修」；`ACTION-GUARD-403-FIX-DELTA-20261212`）：守卫拦下时抛业务异常（403），由 `GlobalExceptionHandler`
  统一生成响应——不再看控制器方法声明的返回类型。三种返回类型现在都是 HTTP 403 + 业务码 403 + 错误码 `PERM_DENIED` +
  「操作被禁止: 动作 权限不足」（后面接的是全局异常处理给 403 业务异常统一追加的权限中心指引）、`data` 为空；服务端每拒一次记一条 WARN
  （业务异常的常规记法），不再是带堆栈的 ERROR。动作不执行、不进操作日志，这两点没变。
  钉：`AbstractControllerFullEnvIT.assertDeniedByGuard` 改成断言 403 那一段（9 个集成类里 34 处，含文件按编号 / 按版本 / 按存储键下载三个 void / ResponseEntity 的接口），
  新增单元 `ActionGuardAspectTest`。上面表格里「被守卫拦下时的实际表现」那一列是修之前的样子，留作对照。
  两条相邻的事没动、另议：守卫拒绝不留安全审计（`@PreAuthorize` 拒绝会留）；提示里的动作名是英文。

---

## 动作守卫盖不到的写接口（2026-12-12 登记 · 范围内的 14 个已标，其余 61 个等定）

> 证据：`00-治理/项目执行/01-AIGICRM/runs/20261211-controller-cleanup-mid/` §7.2（给清控制器补「完整环境的钉」时实测到
> 「配了守卫规则的人照样能改名 / 指派 / 处理」）；全量盘点、修复与验证 `00-治理/项目执行/01-AIGICRM/runs/20261212-action-guard-coverage/`。

`common/engine/ActionGuardAspect` 判断一个接口算哪个动作，原来**只看方法名的前缀**（create / add / save / insert、update / edit / modify、
delete / remove、export / download、import、upload）。名字不在这些前缀里的写接口，「操作控制」规则管不着——配了「禁止编辑」的人照样能改名、
指派、处理。影响面同上一节：只有登录人配了 `action_control` 规则才会碰到，目前没人踩得到。

**2026-12-12 的改动**（`ACTION-GUARD-COVERAGE-DELTA-20261212`）：

- 新增注解 `common/annotation/ActionGuard`：方法上标 `@ActionGuard("edit")` 这种，守卫以注解为准；不标的照旧按方法名前缀推。
  没有加新的方法名前缀——前缀对全部控制器生效，加一个 `rename → 编辑`，法布施的书架分组改名也跟着变。
- 「这个接口算哪个动作」只在 `ActionGuardAspect.resolveAction(Method)` 一处判定。
- 标了 14 个：文件 10（改文件名、改文件夹名、替换、回滚版本、分享 → 编辑；批量删除 → 删除；批量下载 → 导出；分片上传三步 → 上传）、
  岗位指派 → 编辑、提醒处理 → 编辑、生成到期提醒 → 新建、系统配置整表保存 → 编辑。
- 新增覆盖钉 `ActionGuardCoverageTest`（纯静态扫描）：每个写接口要么守卫认得、要么在登记过的清单里，清单与实际的缺口**必须恰好相等**
  （只许减不许增）；标了 `@ActionGuard` 的接口各算什么动作，逐个登记（动作只能是那 6 个）；GET 接口里会被守卫当成动作的也冻在清单里。

**还欠的账**（覆盖钉的 `KNOWN_GAPS`，共 61 个；每条「建议」只是我的归类，等你定）：

| 在哪里 | 接口（方法名） | 数量 | 建议标成 |
|---|---|---|---|
| 回收站（系统管理员）`RecycleController` | `restoreCustomer` / `restoreUser` / `restoreTask` / `restoreReminder` / `restoreIncentive` / `restoreFile` / `restoreFolder` / `restoreBook`；`hardDeleteCustomer` / `hardDeleteUser` / `hardDeleteTask` / `hardDeleteReminder` / `hardDeleteIncentive` / `hardDeleteFile` / `hardDeleteFolder` / `hardDeleteBook`；`purgeFiles` | 17 | 恢复 → 编辑；彻底删除、清空 → 删除 |
| 文件域的其余 | `FileRecycleController`：`restoreFile` / `restoreFolder` / `batchRestore`、`purgeFile` / `purgeFolder` / `batchPurge`；`FolderAclController`：`setDownloadable` / `renewTypeDefault` | 8 | 恢复、是否可下载、续期 → 编辑；彻底删除 → 删除 |
| 审批 | `ApprovalController`：`submit`、`transferNode` / `approve` / `reject` | 4 | 提交 → 新建；其余 → 编辑 |
| 离职交接、组织调动 | `LifecycleController`：`handover` / `orgMove` / `transferApprover` / `approve` / `reject` / `rollback` | 6 | **待定**（「交接」「审批」在规则里算哪个实体，要先看规则管理页怎么列） |
| 法布施 | `FabushiActivityController`：`join` / `end`；`FabushiBookController`：`submit` / `approve` / `reject` / `disable` / `attachPdf`；`FabushiPostController`：`restoreDeleted` / `offline` / `restore` / `toggleLike`；`FabushiReadController`：`markRead`；`FabushiReadingController`：`batchShelf` / `renameGroup`；`FabushiSectionController`：`selfCreate` | 15 | 投稿、挂 PDF、自助建章节、上架 → 新建；审核、下架、恢复、报名、点赞、已读、结束活动、书架分组改名 → 编辑 |
| 客户 | `CustomerController`：`archive` / `restore` / `release` | 3 | 归档、恢复 → 编辑；释放到公海 → 删除 |
| 任务 | `TaskController`：`complete` / `cancel` / `transfer` | 3 | 编辑 |
| 激励 / 评分 | `IncentiveController`：`markRead`；`IncentivePermissionController`：`grant` / `revoke`；`ScoreController`：`batchSave` | 4 | 授权 → 新建；撤销 → 删除；标记已读、批量保存 → 编辑 |
| 其它 | `OnboardingController`：`seedDemo` | 1 | 新建 |

**本来就不归守卫管的 10 个**（覆盖钉的 `OUTSIDE_THE_GUARD`）：登录、登出、切换集团、找回密码三步（`AuthController`）；改自己的密码、管理员给人重置密码
（`SysUserController`）；草稿强制保存（`FormDraftController.forceSave`）；选人「最近」（`PersonPickerController.recordRecent`）。

**被误伤的 12 个读接口**（覆盖钉的 `GUARDED_READS`，还没改）：`RecycleController` 的 11 个回收站列表 / 详情（`deletedCustomers` 这类方法名，
被算成「删除」）和法布施「已删帖子」页（`FabushiPostController.deletedPage`）。结果是：配了「禁止删除」规则的人**连回收站列表都看不了**，
而回收站里真正的恢复、彻底删除反而不受管。建议让守卫明确不管它们，等你定。

**怎么还一笔**：在方法上标 `@ActionGuard("…")` → 从 `ActionGuardCoverageTest.KNOWN_GAPS` 里删那一行 → 在同一个类的 `DECLARED_ACTIONS` 里加一行
（「哪个接口算什么动作」逐个登记；标错了动作，前两处发现不了）→ 改这里的表格。四处缺一处，覆盖钉就红。

---

## 操作日志的「详情」取不到名字（2026-12-12 登记 · 同日已修，剩三条另议）

> 证据：`00-治理/项目执行/01-AIGICRM/runs/20261211-controller-cleanup-mid/report.md` §7.2（给清控制器补钉时实测到）；
> 盘点、修复与验证 `00-治理/项目执行/01-AIGICRM/runs/20261212-operation-log-detail/report.md`。

`config/LogAspect` 从写接口的入参里取一个可读的名字当「详情」，按一张固定的取值方法名单挨个试。原来整个循环包在一个 try 里：
名单上第一个（`getCustomerName`）在入参类型上没有就直接停、返回空——所以只有「第一个就命中」的类型取得到名字（客户的新建 / 编辑、激励记录的新增 / 更新）。
反射扫全部写接口的入参：对象入参 50 处里，取得到名字的只有 4 处。表现是：新建角色 / 部门 / 岗位 / 字典 / 规则 / 审批配置的详情是空串，编辑是「ID:编号」。

- **2026-12-12 已修**（你 12-11 晚答复「5 修」；`OPERATION-LOG-DETAIL-FIX-DELTA-20261212`）：没有的取值方法跳过、接着找；名单补 6 个
  （`getGroupName`、`getFolderName`、`getFlowName`、`getDictLabel`、`getPoolName`、`getName`）。对象入参里取得到名字的从 4 处到 31 处，
  27 个写接口的详情变成名字（已有的日志行不动）。钉：`LogAspectTest` 按名单逐条（入参用真实的请求类 / 实体）；
  完整环境里原来断言「空串 / ID」的改成断言名字。
- 没动、另议的三条：(1) 评分项没有自己的名字字段，新增 / 编辑的详情取到的是它所属分类的名称；(2) 入参是 Map 的接口（任务、审批、法布施）按键取，
  键不在名单里就是空；(3) 没有加静态钉——以后新增一种带名字的入参类型却不在名单里，构建不会红。

---

## 视频预览接口对真的视频也回 503（2026-12-12 登记 · 同日代码已修，VIDEO-PREVIEW-FIX-DELTA-20261212；服务器上还差 ffmpeg）

> 证据：`00-治理/项目执行/01-AIGICRM/runs/20261212-file-preview-pins/report.md`（给视频预览补行为钉时在真实链路上碰到；
> 本机 ffmpeg 6.0 上用应用同一条命令、同一个输出文件名复现）；修复见 `runs/20261212-video-preview-fix/report.md`。

**症状（修之前）**：`FileService.writeVideoPreview`（`GET /api/file/{id}/preview`，2026-11-17「阶段三」视频 5 秒预览）让 ffmpeg 把转码结果写进
后缀是 `.tmp` 的临时文件，命令里**没有指定输出格式**。ffmpeg 靠扩展名猜输出格式，`.tmp` 猜不出来 → 退出码非 0 → 接口回 **503**、正文为空，
而且这一支不记日志。

**2026-12-12 修了什么（代码这一侧）**

- 临时文件的后缀改成 `.mp4`：ffmpeg 按后缀认输出格式。转码那条命令一个字没动。
- 「ffmpeg 跑了但没成功」那一支记一行告警，带上退出码和 ffmpeg 输出的末尾（报错就在里面）；ffmpeg 起不来时，告警里写明试的是哪个路径。
- ffmpeg 起不来、转码失败、挪动失败，都不再留临时文件（以前 ffmpeg 起不来会在缓存目录里留一个空文件，没有人清）。
- 钉改向：`FileControllerFullEnvIT` 现在断言 200、`video/mp4`、不超过 5 秒、没有音轨、再问一次发的是缓存的那一份。
- 转码有名额（同一笔变更单的配套，另一笔提交）：转码是同步的，同一时刻最多 2 个；名额满了不排队，回 503 并带 `Retry-After: 5`。
  已经有缓存的请求不占名额。
- 预览缓存有人管了：单独一个上限（200 份，不占缩略图的额度），超了按最旧清理；替换或删除文件时连它的预览一起清；
  正在转码的临时文件（`preview-tmp-` 开头）谁都不碰。以前预览缓存只增不减。

**还差的（没有做）**：测试服和生产的后端镜像用 `Dockerfile-run` 构建，里面**没有装 ffmpeg**（只有开发用的 `Dockerfile` 装。
2026-12-12 在测试服的容器里只读核对过，找不到 ffmpeg；生产是按部署脚本的构建方式推断的，没有上去看）。
所以在服务器上这个接口**仍然回 503**，只是现在日志里会写明原因。要让它真能用，得在部署镜像里装 ffmpeg：镜像会大几百 MB，构建时要连得上软件源；
生产那台机器的 Docker 较老，装包会不会受影响没有验证过。等前端真要接的时候再排进发布窗口。

- 影响面不变：按源码搜，PC 前端和小程序里**没有任何地方调这个接口**（搜的是 `/preview`、`file/…/preview`）；所以现在没有人踩得到。

## 学分排行：没有任何评分的周期回 500（2026-12-12 登记 · 同日已修，SCORE-RANKING-EMPTY-PERIOD-FIX-DELTA-20261212）

> 证据：`00-治理/项目执行/01-AIGICRM/runs/20261212-controller-cleanup-high/report.md`（清控制器·高风险批，给学分控制器写完整环境的钉时
> 在真实链路上碰到；当时由 `ScoreControllerFullEnvIT.theFourRankingReads_forAPeriodNobodyHasScored_areErrorsToday` 钉着现状）。

`ScoreService.ranking(period)` 把这个周期的评分明细汇总成「人 → 总分」，再拿这批人的编号去查姓名（`userMapper.selectByIds(userIds)`）。
这个周期**一条评分都没有**时编号集合是空的，拼出来的语句是 `… WHERE id IN () AND deleted = 0`，MySQL 报语法错 →
接口回 **HTTP 500、业务码 500「数据查询出错，支持编号 S-…」**。
`/api/score/ranking` 下的四个读接口都经过它——个人排行、部门排行（`type=dept`）、排行统计（`/ranking/stats`）、部门成员明细
（`/ranking/dept-members`）——对一个没有评分的周期**全部回 500**（完整环境的钉逐个实测过）。

- 影响面：PC「学分排行」页和小程序排行页调它时**必带周期**（默认当年「全年」，可选明年到前五年）。PC 上个人排行、部门排行、统计是一起发的，
  三个都失败、整页出不来；小程序上每个请求各自兜了错，会连着弹「个人学分排行加载失败」「部门学分排行加载失败」「学分统计加载失败」，三块都是空的。
  所以：选一个没有人评过分的年份（包括现在就选明年）就报错；**每年 1 月 1 日默认周期换成新的一年、第一笔评分存进去之前，排行页对新的一年整页报错**。
- 钉住的行为（`ScoreControllerFullEnvIT`）：没有评分的周期 → 四个接口都成功、数据和服务给的一样、并且是空的（修之前钉的是四个 500）；
  有评分的周期 → 和服务给的一样。
- **2026-12-12 已修**（你 12-12 中午答复「学分排行：修」；`SCORE-RANKING-EMPTY-PERIOD-FIX-DELTA-20261212`）：`ScoreService.userNames` 里
  编号集合为空时不去查，直接返回空表（一处）。四个接口对没有评分的周期回成功、数据是空列表 / 零；新增单元用例 `ScoreServiceRankingTest`
  （空集合不去查；有评分的周期照旧拿评过分的那些人的编号去查）。
