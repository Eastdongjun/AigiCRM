# AIGICRM 需求规格书

> 状态：Draft（静态代码/文档还原；运行态未验）｜ 版本：v1.0 ｜ Owner：dongjun ｜ 日期：2026-11-28
> 模板：`K-SHARED-REQ-001` v3（0–13 章 + 附录 A–K）；工程落地：`K-ENG-REQ-002`
> 数据源：`docs/REQUIREMENTS.md`、`unified-feature-manifest.md`、`docs/business/*.md`、`REQUIREMENT-DELTA-20261122.md`、行为剧本/原子级探测/差异总表
> 边界：本规格书是静态还原；0 条 ALIGNED；L4 运行态因测试环境不可达 BLOCKED

---

## 0. 使用说明

### 0.1 适用场景

- AIGICRM 需求评审、范围确认、版本发布前验收；
- 需求与代码/接口/数据/测试的对齐审计；
- 变更影响分析与 RTM 维护；
- 新成员理解“谁在哪个模块/菜单/页面做什么、系统怎么反应”；
- 对外交付/投标时的需求附件（需先完成评审与脱敏）。

### 0.2 文档分层

| 层级 | 文档 | 作用 |
|---|---|---|
| 公共模板 | `10-公共知识/02-知识/K-SHARED-REQ-001.md` | 章节骨架与 A–S 字段定义 |
| 工程落地 | `05-领域/01-工程/01-需求/02-知识/K-ENG-REQ-002.md` | 代码锚点/API/DB/权限/测试/门禁的工程写法 |
| 项目规格 | 本文件 | AIGICRM 全量需求（条款级 + 行为级） |
| 活台账 | `04-核心资产/alignment/` | 367 链接、42 裁决、漂移状态；冲突以台账 DEC 为准 |
| 数据册 | `需求登记册-AIGICRM-v1.xlsx` | 22 页签全量数据（验收/API/字段/消息/测试等） |

### 0.3 角色分工

| 角色 | 职责 | 评审关注点 |
|---|---|---|
| Owner（dongjun） | 维护文档、台账、变更记录 | 完整性/可追溯 |
| 产品 | 裁决范围、优先级、Non-goals | 意图/价值/边界 |
| 技术 | 接口/数据/权限/代码锚点 | 可实现/一致性 |
| 测试 | 验收标准、测试矩阵、证据等级 | 可验证/负例 |
| 安全 | 权限矩阵、private/租户边界、审计 | 越权/合规 |

### 0.4 填写顺序

1. 文档控制与来源权威
2. 产品意图（PR/FAQ）与范围
3. 系统上下文、角色、业务链
4. 功能需求（A–S 18 字段）
5. 非功能需求
6. 数据需求
7. 接口需求
8. UX 需求
9. 分析与实验
10. 发布与运营
11. 风险/开放问题/决策
12. 追溯矩阵 RTM
13. 变更控制

### 0.5 质量门禁

- 需求阶段出口：`GATE-ENG-REQ-001`（含 traceability 已更新）；
- 测试阶段出口：`GATE-ENG-TEST-001`（drift-report、L4 证据、负例自检）；
- `trace.py --strict`：有 BROKEN/CONFLICT/UNIMPLEMENTED/UNDOCUMENTED 时退出 1；
- `ALIGNED` 只能由 L4 运行态证据产生；L4 不可达记 `BLOCKED`，不伪造。

---

## 1. 文档控制

### 1.1 版本与审批

| 版本 | 日期 | 状态 | 作者 | 评审 | 批准 |
|---|---|---|---|---|---|
| v1.0 | 2026-11-28 | Draft | Claude / dongjun | 产品/技术/测试/安全（待） | 待评审 |

### 1.2 相关文档

| 文档 | 路径 | 用途 | 版本/日期 |
|---|---|---|---|
| REQUIREMENTS.md | `source/02-迭代源代码/docs/REQUIREMENTS.md` | 总需求与关键规则 | 2026-11-02 口径 |
| unified-feature-manifest.md | `source/02-迭代源代码/docs/unified-feature-manifest.md` | 92 功能点清单 | 当前 |
| docs/business/*.md | `source/02-迭代源代码/docs/business/` | 客户/审批/文件/激励/提醒/积分/任务/系统/认证/可见性/不变量 | 当前 |
| REQUIREMENT-DELTA-20261122.md | `03-阶段/02-需求/` | D1–D28/Q1–Q12 变更与裁决 | 2026-11-22/23 |
| 行为剧本工作簿 | `04-核心资产/alignment/AIGICRM-行为剧本-全模块-20261128.xlsx` | 56 场景（A–S 的事实来源） | 2026-11-28 |
| 原子级探测工作簿 | `04-核心资产/alignment/AIGICRM-原子级探测-20261128.xlsx` | 352 接口/867 界面动作/783 字段/1081 列/472 规则/563 提示/25 状态机 | 2026-11-28 |
| 差异总表 | `04-核心资产/alignment/AIGICRM-差异总表-20261128.xlsx` | 42 DEC + 3 P3 + 11 重点风险 | 2026-11-28 |
| 对齐台账 | `04-核心资产/alignment/` | req/feat/links/decisions/snapshot | 2026-11-28 |

### 1.3 术语表

| 术语 | 定义 |
|---|---|
| Feature Key | 统一功能清单的稳定功能标识，如 `customer.add` |
| 条款级 REQ | `REQ-AIGICRM-<文档>-S<n>`，来自文档章节，共 106 条，是来源追溯 |
| 行为级 REQ | `REQ-<模块>-<三位序号>`，来自 56 个行为场景，可直接验收 |
| 7 档范围 | 总部/大区/办事处/部门/本部门及以下/直接下级/个人 ↔ all/region/office/dept/team/self/custom |
| 双门 | 功能码 + 对象/文件/夹授权，两门都过才放行 |
| L1–L4 | 声明/静态代码/测试/运行态证据；只有 L4 可写 ALIGNED |
| DEC | 差异/裁决编号；`open`/`blocked`/`code-noncompliant` 必须显式记录 |
| UNDOCUMENTED | 功能存在但无条款级需求；不得当作已对齐 |
| BLOCKED | 环境/授权/依赖不可达导致证据缺失；不得伪造 |

### 1.4 来源权威顺序

1. 用户/产品最新明确裁决（带日期、范围、影响项）
2. 现行需求文档（REQUIREMENTS.md、manifest、docs/business）
3. 旧版本/历史文档
4. 代码注释

代码行为是事实，但不是需求。冲突记 `CONFLICT`/`DEC`，不取平均。

---

## 2. 产品意图（PR/FAQ）

### 2.1 新闻稿（Press Release）

> **AIGICRM 让客户资源真正归公司，而不是归个人。** 销售、总监、行政和管理员在同一套账号、权限和数据范围下协作；客户从获客、经营、保护期到公海再分配全程留痕；审批、文件、激励、法布施在同一权限边界内运行；权限变更 1 秒内生效。

**客户引用：** “以前客户在谁手里、保护期到没到、转移有没有审批，要靠人问；现在打开工作台和审批列表就能看到，权限改了也马上生效。” —— 销售总监（示例）

### 2.2 FAQ

| 问题 | 回答 |
|---|---|
| 为什么现在做？ | 客户资源个人化、权限配置不生效、审批/文件/激励跨模块口径不一致，已影响交付与审计 |
| 谁受益？ | 销售员少手工；总监看下级/审批；行政管用户/组织；管理员管权限/审计；客户服务连续性 |
| 成功指标？ | 权限变更≤1秒；转移/捞取审批覆盖率100%；列表/统计/导出范围一致率100% |
| 不做什么？ | 外部 CRM 集成、微信订阅真推送、未裁决的新范围、生产部署自动化 |
| 最大风险？ | 权限空范围 fail-open、private 边界、H5 票撤权、审批空范围、文档陈旧 |
| 依赖？ | 测试环境/测试账号、Sonar 认证、真机、生产发布授权 |

### 2.3 Goals / Non-goals / Success metrics

| 类型 | 内容 |
|---|---|
| Goals | 客户资源公司化；权限在线生效；审批闭环；文件双门；激励分享制；统计口径一致；法布施社区 |
| Non-goals | 外部 CRM/ERP 集成；微信订阅真推送；跨集团常规业务；未裁决的新数据范围；生产自动化 |
| Success metrics | 权限变更≤1s；审批覆盖率100%；列表/统计/导出范围一致率100%；P1 差异清零；0 条未登记影子功能 |

### 2.4 Personas / 角色

| 角色 | 默认数据范围 | 职责/边界 | 场景覆盖 |
|---|---|---|---|
| admin | all（可跨集团） | 数据全通不等于动作全通 | 2 个场景命中 |
| 0 销售总监 | custom 自定义组织集 | 可看下级，但不是 admin | 0 个场景命中 |
| 05 行政 | office | 行政不等于系统管理员 | 0 个场景命中 |
| 06 销售员 | team | 一线角色，范围最小 | 0 个场景命中 |
| 组织管理员 orgAdmin | 授权组织 | 不是系统管理员 | 0 个场景命中 |
| 审批人（节点角色） | 按流程节点 | 审批人是节点分配，不是固定角色 | 0 个场景命中 |
| 普通员工 | self/team | 以权限码为准 | 0 个场景命中 |

### 2.5 范围

| 在范围内 | 不在范围内 |
|---|---|
| PC Web、微信小程序、后端 API、MySQL、Redis、文件存储、回收站、审计；认证/工作台/客户/任务/文件/激励/提醒/审批/公海/统计/积分/系统/法布施/个人中心/权限 | 生产部署操作、第三方支付、外部 CRM/ERP、微信订阅消息真推送、未裁决的新范围、跨集团常规业务 |

### 2.6 假设与约束

| 类型 | 内容 | 影响 | 验证方式 |
|---|---|---|---|
| 假设 | 单集团部署（主体：艾志南京）；跨集团能力为架构预留 | 集团切换/跨集团转移不作为本期需求 | DEC-010/041 |
| 假设 | PC 与小程序共用后端、账号、权限、数据，仅布局差异 | 两端行为应一致；差异按缺陷处理 | NFR-COMPAT-001 |
| 假设 | 测试环境可恢复、测试账号可用 | L4 验收的前置 | 当前不可达 → BLOCKED |
| 约束 | 只读审计：不改源码/配置/迁移；测试环境写操作需授权 | 证据只能来自现有代码与运行态 | 审计边界 |
| 约束 | 生产发布需单独授权 | DEC-042 保持 blocked | 发布门禁 |
| 约束 | 运行态未验：0 条 ALIGNED | 本规格书不能作为发布结论 | trace.py 报告 |

---

## 3. 系统上下文

### 3.1 系统边界

| 在系统内 | 在系统外 |
|---|---|
| PC Web、小程序、后端 API、MySQL、Redis、文件存储（OSS/本地）、回收站、审计 | 生产部署编排、第三方支付、外部 CRM/ERP、微信订阅消息平台（真推送未接） |

### 3.2 Actors / 外部系统

| Actor/系统 | 类型 | 交互 | 入口/协议 |
|---|---|---|---|
| 销售员/总监/行政/管理员/组织管理员 | 内部角色 | 登录、客户/审批/文件/激励/统计/系统管理 | PC / 小程序 |
| 审批人（节点） | 内部角色 | 待审批、通过/驳回/转交 | 审批列表/详情 |
| 微信小程序 | 外部客户端 | 登录、上传、web-view/PDF 阅读 | 微信 JS-SDK / web-view |
| 文件存储 OSS/本地 | 外部依赖 | 上传、下载短时 token | HTTP/OSS SDK |
| 短信/邮件 | 外部依赖 | 找回密码验证码（邮件发送被拒） | SMS/邮件网关 |
| WebSocket | 内部通道 | 权限刷新通知（1s 轮询兜底） | WS ticket |

### 3.3 业务链

#### L0 全局链

| 序号 | 阶段 | 类型 | 业务动作 | 关键功能点 | 当前状态/缺口 |
|---|---|---|---|---|---|
| 0 | 身份与进入 | 主线 | 登录/找回/首登改密 → JWT 签发 → 当前用户/权限下发 → 登出/改密撤销 | auth.login、auth.passwordRecovery、auth.currentUser、auth.profile | 静态已核；客户端≤1s运行态BLOCKED；找回密码枚举差异DEC-039 |
| 1 | 权限与范围加载 | 主线 | 角色/岗位/用户/部门 → 功能码+数据范围（7档） → 文件对象授权 → 菜单/按钮可见性 | system.role、system.permissionMeta、system.user、system.dept、system.group | 七档映射DEC-015 open；权限撤销≤1s BLOCKED |
| 2 | 客户获客/建档 | 主线 | 新建/导入客户 → 名称归一化查重 → 负责人/部门/集团 → 注册日兜底 → 保护期初始化 → 联系人 | customer.add、customer.import、customer.list、customer.detail、customer.contact、customer.fieldPermission | 导入模板/最近开票日/超限部分提交DEC-032/033 |
| 3 | 客户经营 | 主线 | 跟进日志 → 联系人 → 财务阶段额 → 六项指标 → 客情评分 → 文件/激励佐证 → 待办任务 | customer.log、customer.timeline、customer.finance、customer.indicator、customer.relationship、file.upload、incentive.upload、task.manage | 跟进日志长度/跨端任务DEC-036/037；激励排行口径DEC-004/005 |
| 4 | 保护期/到期提醒 | 主线 | 到期日=MAX(建档,开票,捞取)+已批延期 → 30天临期 → 到期入海/提醒 | customer.finance、customer.edit、customer.fieldPermission、reminder.expiring、reminder.notification、reminder.list | 360 vs 365 文档冲突DEC-013；定时任务运行态未测 |
| 5 | 公海释放 | 主线 | 负责人手动释放 → 办事处池 → available → 清理分享/待办 | customer.release、sea.list、sea.config、customer.share | 归档客户释放语义DEC-030 open；公海配置API校验弱DEC-007 |
| 6 | 捞取/审批 | 主线 | 池行申请 → 原子锁 available→pending_approval → 审批节点 → 通过改 owner/claim_date/180天/清零延期 → 驳回/超时解锁 | sea.claim、approval.submit、approval.list、approval.detail、approval.approve、approval.reject | 审批空范围P1 DEC-024；列表/详情一致性待运行 |
| 7 | 转移/分享/再分配 | 主线 | 选接收人 → transfer 审批 → 执行改 owner/dept/transfer_date；客户分享即时生效/撤销清理 | customer.transfer、customer.share、customer.edit、approval.submit、approval.approve | 跨端转移发起PC-only；分享/转移候选集团成员 |
| 8 | 统计/排行/工作台 | 主线 | 客户/财务/提醒/激励/积分聚合 → 工作台/统计/排行/指标 | statistics.dashboard、statistics.customerRankings、score.ranking、incentive.stats、incentive.personRank、dashboard.view | 激励排行三份口径冲突DEC-004/005/025；统计运行态未测 |
| 9 | 权限变更/审计 | 主线 | 管理员改权限/范围 → 清缓存+epoch → WS/1s轮询 → 客户端重取；dirty表单保留；审计日志 | system.role、system.permissionMeta、system.user、auth.currentUser、system.log | 客户端≤1s BLOCKED；quality-gate N/A P3；小程序页面撤权不统一DEC-017 |
| A | 文件链 | 支线 | 上传 → 全局码+对象/夹 ACL+配额 → 下载双门 → 分享/替换/软删/回收站/恢复 | file.list、file.upload、file.download、file.share、file.replace、file.delete、file.folderManage、file.permConfig、file.textView | private边界P1 DEC-020代码不符；H5票撤权P1 DEC-018 |
| B | 激励链 | 支线 | 选客户/分类 → 产品/周期/说明 → 前中后/跟踪附件 → 计分 → 分享/已读/统计/排行 → 编辑/删除重算 | incentive.upload、incentive.recordEdit、incentive.recordDelete、incentive.search、incentive.markRead、incentive.readStats、incentive.readRanking、incentive.stats、incentive.personRank | 阅读统计100上限DEC-003；个人排行口径DEC-004 |
| C | 法布施链 | 支线 | 书目/章节 → 书架/阅读进度 → 三通道发布 → 认知广场互动（木鱼/评论/复诵） → 治理 → 统计 | fabushi.browse、fabushi.section、fabushi.reading、fabushi.create、fabushi.attachment、fabushi.feed、fabushi.community、fabushi.bookManage、fabushi.contentManage、fabushi.stats、fabushi.activity | 章节树状态门P2 DEC-001；书目审核状态机P2 DEC-002；D11/D12/D24未实现/未验 |
| D | 回收站/数据治理 | 横切 | 删除 → 软删/快照/审计 → 回收站 → 恢复/彻底删除/保留期清理 | system.recycle、file.delete、customer.delete、incentive.recordDelete | 回收站运行态未测；彻底删除关联校验 |

#### L1 模块间链

| 编号 | 链名 | 源模块 | 目标模块 | 交接点 | 缺口 |
|---|---|---|---|---|---|
| X-01 | 身份/权限 → 全模块 | 认证与账号/系统管理 | 全部业务模块 | 登录 → JWT → 权限/范围 → 每个请求校验 | 客户端≤1s BLOCKED；七档映射DEC-015 |
| X-02 | 客户 → 提醒 | 客户管理 | 提醒管理 | 财务/保护期/到期日变化 → 生成临期/到期提醒 | 360/365文档冲突；定时运行态未测 |
| X-03 | 客户 → 公海 | 客户管理 | 公海管理 | 释放/到期 → addToSea → 池行available | 归档释放DEC-030 open；配置API弱DEC-007 |
| X-04 | 公海 → 审批 | 公海管理 | 审批管理 | 捞取申请 → 原子锁 available→pending_approval → 提交审批 | 审批空范围P1 DEC-024；运行态未测 |
| X-05 | 审批 → 客户/公海 | 审批管理 | 客户管理/公海管理 | 通过：改owner/claim_date/180天/清零延期；驳回/超时：解锁 | 运行态未测；并发/超时未实测 |
| X-06 | 客户 → 审批（转移/延期） | 客户管理 | 审批管理 | 转移/延期提交 → 创建transfer/extend审批 | 跨端体验BLOCKED；转移发起PC-only |
| X-07 | 审批 → 客户（执行） | 审批管理 | 客户管理 | 通过 → applyTransferChange / applyExtend | 运行态未测 |
| X-08 | 客户/激励 → 文件 | 客户管理/四项激励 | 文件管理 | 附件上传 → 文件实体 → 业务引用 | private边界P1；附件解绑重算 |
| X-09 | 文件 → 激励 | 文件管理 | 四项激励 | 文件删除/移除 → 激励槽解绑 → 重算得分 | 重算运行态未测 |
| X-10 | 审批 → 文件/用户（存储） | 审批管理 | 文件管理/系统用户 | storage审批通过 → 配额更新 | 并发/运行态未测 |
| X-11 | 法布施 → 文件 | 法布施 | 文件管理 | 帖子/书目附件 → 文件实体 | H5票撤权P1 DEC-018 |
| X-12 | 法布施 → 统计 | 法布施 | 统计分析/工作台 | 发布/阅读/复诵 → 个人/团队统计 | 统计运行态未测 |
| X-13 | 客户/文件/激励/法布施 → 回收站/审计 | 业务模块 | 系统管理/回收站 | 删除 → 软删/快照/审计 → 回收站 | 回收站运行态未测；彻底删除关联校验 |
| X-14 | 公海/客户/激励 → 工作台/统计 | 公海/客户/激励 | 统计分析/工作台 | 聚合 → 工作台/统计/排行/指标 | 排行口径冲突DEC-004/005/025；运行态未测 |
| X-15 | 系统管理 → 权限 → 全模块 | 系统管理 | 权限与范围/全模块 | 角色/用户/部门/配置变化 → 清缓存+epoch → WS/轮询 → 全模块生效 | ≤1s BLOCKED；quality-gate N/A P3；MP撤权不统一DEC-017 |

#### L2 模块内链

| 编号 | 模块 | 链名 | 步骤流 | 关键功能点 | 缺口 |
|---|---|---|---|---|---|
| AUTH-01 | 认证与账号 | 登录/会话 | 登录请求 → 限流/凭据校验 → JWT/jti → 当前用户/权限/集团 → 登出/改密撤销 | auth.login、auth.currentUser、auth.profile | 客户端≤1s BLOCKED；找回密码枚举DEC-039 |
| AUTH-02 | 认证与账号 | 找回密码 | lookup → send-code → reset → pwd_changed_at/旧会话撤销 | auth.passwordRecovery | 枚举口径/密码规则文档冲突DEC-039/040 |
| AUTH-03 | 个人中心 | 个人中心 | 个人资料 → 本人改密 → 查看范围 → 反馈/微信绑定/法务文档 | auth.profile、auth.feedback、auth.wechatBinding、auth.legalDocs | 微信绑定占位；反馈仅本地 |
| PERM-01 | 权限与范围 | 权限配置→在线生效 | 角色/用户/岗位/部门 → 功能码+范围 → 清缓存/epoch → WS/1s轮询 → 客户端重取 | system.role、system.permissionMeta、system.user、system.dept、system.group、auth.currentUser、app.launcher | 七档映射DEC-015 open；≤1s BLOCKED；MP撤权不统一DEC-017 |
| PERM-02 | 权限与范围 | 数据范围解析 | 用户 → 角色/岗位/部门 → 7档/12技术档 → 模块范围 → 查询wrapper | system.role、system.permissionMeta、system.dept、system.group、customer.list、file.list、reminder.list、approval.list、statistics.dashboard | 七档映射DEC-015；审批空范围P1 DEC-024 |
| CUST-01 | 客户管理 | 获客/建档 | 新建/导入客户 → 名称归一化查重 → 负责人/部门/集团 → 注册日兜底 → 保护期初始化 → 联系人 | customer.add、customer.import、customer.list、customer.detail、customer.contact、customer.fieldPermission | 导入模板/最近开票日/超限部分提交DEC-032/033 |
| CUST-02 | 客户管理 | 客户经营 | 详情 → 联系人 → 跟进日志 → 生命线 → 六项指标 → 客情评分 → 文件/激励/任务 | customer.detail、customer.contact、customer.log、customer.timeline、customer.indicator、customer.relationship、file.upload、incentive.upload、task.manage | 跟进日志长度/跨端任务DEC-036/037 |
| CUST-03 | 客户管理 | 财务/保护期 | 财务阶段额 → 核心判定 → 最近开票日 → 保护期重算 → 提醒重建 | customer.finance、customer.edit、customer.detail、customer.fieldPermission、reminder.expiring | 360 vs 365文档冲突DEC-013；DB运行态未验证 |
| CUST-04 | 客户管理 | 客户转移 | 选接收人 → transfer提交 → 审批节点 → 执行改owner/dept/transfer_date | customer.transfer、approval.submit、approval.list、approval.detail、approval.approve、approval.reject、customer.edit | 跨端体验BLOCKED；转移发起PC-only |
| CUST-05 | 客户管理 | 客户分享 | 选集团成员 → 创建分享关系 → 接收人只读可见 → 分享提醒 → 撤销清理 | customer.share、customer.detail、customer.list、reminder.notification | 撤销清理未运行 |
| TASK-01 | 待办任务 | 任务生命周期 | 创建 → 指派 → 完成/取消/转交 → 统计/工作台角标 | task.view、task.manage | admin默认范围DEC-023；文档PC-only冲突DEC-022 |
| FILE-01 | 文件管理 | 文件主链 | 上传 → 文件夹/ACL/配额 → 下载/预览 → 分享/替换 → 软删/回收站 → 恢复/彻底删除 | file.list、file.upload、file.download、file.textView、file.share、file.replace、file.delete、file.folderManage、file.permConfig、system.recycle | private边界P1 DEC-020；H5票撤权P1 DEC-018 |
| FILE-02 | 文件管理 | 配额/存储审批 | storage查询 → apply-info → submit storage审批 → approve → 配额更新 | file.upload、file.list、approval.submit、approval.approve | 并发/运行态未测 |
| INC-01 | 四项激励 | 激励主链 | 选客户/分类 → 产品/周期/说明 → 前中后/跟踪附件 → 计分 → 分享/已读 → 统计/排行 → 编辑/删除重算 | incentive.upload、incentive.recordEdit、incentive.recordDelete、incentive.search、incentive.markRead、incentive.readStats、incentive.readRanking、incentive.stats、incentive.personRank、file.upload | 100人上限DEC-003；个人排行DEC-004 |
| REM-01 | 提醒管理 | 提醒主链 | 生成（到期/开票超期/分享） → 去重 → 列表/角标 → 处理/删除 → 死pending清理 | reminder.list、reminder.notification、reminder.expiring、reminder.process | 定时/运行态未测 |
| APR-01 | 审批管理 | 审批主链 | 提交 → 流程解析/定节点 → 节点pending → 通过/驳回 → 执行领域动作 → 审计 | approval.submit、approval.list、approval.detail、approval.approve、approval.reject、customer.transfer、sea.claim、file.upload | 空范围P1 DEC-024；运行态未测 |
| SEA-01 | 公海管理 | 公海主链 | 配置池 → 释放 → available → 捞取原子锁 → 审批 → claimed；删除/导入 | sea.list、sea.claim、sea.edit、sea.import、sea.delete、sea.config、customer.release、approval.submit、approval.approve | 配置API弱DEC-007；归档释放DEC-030 open |
| STAT-01 | 统计分析 | 统计/排行 | 工作台/统计 → 客户排行 → 指标 → 积分/激励排行 | statistics.dashboard、statistics.customerRankings、score.ranking、incentive.stats、incentive.personRank、dashboard.view | 排行口径冲突DEC-004/005/025；运行态未测 |
| SCORE-01 | 积分管理 | 积分主链 | 积分项定义 → 批量录入 → 网格 → 排行 → 导出 | score.entry、score.ranking | manifest vs 主规格冲突DEC-025 |
| SYS-01 | 系统管理 | 用户/角色/岗位/组织 | 用户/角色/岗位/部门/集团 CRUD → 组织边界/权限子集 → 缓存/epoch | system.user、system.role、system.position、system.dept、system.group、system.permissionMeta | 部门/组织管理员口径；单集团 |
| SYS-02 | 系统管理 | 配置/日志/回收站/规则 | 配置批量保存 → 日志查询 → 回收站恢复/彻底删除 → 规则变更bump权限版本 | system.config、system.log、system.recycle、system.rule | 回收站运行态未测；quality-gate N/A P3 |
| FAB-01 | 法布施 | 阅读/书架 | 浏览书目/类别 → 加入书架 → 阅读进度/书签 → 阅读记录/提醒 | fabushi.browse、fabushi.section、fabushi.reading | 章节树状态门P2 DEC-001；D24未做 |
| FAB-02 | 法布施 | 发布/互动/治理/统计 | 三通道发布 → 附件 → 认知广场互动（木鱼/评论/复诵） → 治理 → 统计 | fabushi.create、fabushi.attachment、fabushi.feed、fabushi.community、fabushi.bookManage、fabushi.contentManage、fabushi.stats、fabushi.activity | 书目审核状态机P2 DEC-002；D11/D12/D24未实现/未验 |

### 3.4 权限模型

功能可见性 = **功能码 + 数据范围 + 对象/行级授权 + 字段级**；后端是最终边界；DENY 优先；多角色默认并集；admin 数据全通但动作仍需真实功能码。

### 3.5 角色-权限矩阵

| 角色 | 默认数据范围 | 客户 | 审批 | 文件 | 激励 | 公海 | 系统管理 | 法布施 | 备注 |
|---|---|---|---|---|---|---|---|---|---|
| admin | all（可跨集团） | 全部客户；动作需真实持码 | 全部审批；通过/驳回需码 | 全部文件；动作需码 | 全部激励 | 全部池；池级授权仍校验 | 全部系统管理 | 全部 | 数据全通不等于动作全通 |
| 0 销售总监 | custom 自定义组织集 | 组织集内客户；可转移/延期 | 可见下级/组织范围审批；按节点 | 组织集内文件；对象授权 | 组织集内激励；分享制 | 组织集内池 | 按授权码；默认非全量 | 按权限 | 可看下级，但不是 admin |
| 05 行政 | office | 办事处范围客户；无 customer:edit 不能改 | 按授权码/节点 | 办事处范围文件 | 按授权/分享 | 办事处范围池 | 持用户管理等敏感码 | 按权限 | 行政不等于系统管理员 |
| 06 销售员 | team | 本人/团队客户；可新建/编辑/发起审批 | 只看自己节点/自己申请 | 本人/团队文件 | 本人+已分享激励 | 可申请捞取 | 默认无 | 按权限 | 一线角色，范围最小 |
| 组织管理员 orgAdmin | 授权组织 | 按组织管人；不可操作 admin | 按授权 | 按授权 | 按授权 | 按授权 | 用户/组织管理子集 | 按权限 | 不是系统管理员 |
| 审批人（节点角色） | 按流程节点 | 不固定 | 只看当前 pending 节点；通过/驳回 | — | — | claim 审批 | — | — | 审批人是节点分配，不是固定角色 |
| 普通员工 | self/team | 按授权 | 按授权 | 按授权 | 按授权 | 按授权 | 无 | 按权限 | 以权限码为准 |

### 3.6 数据所有权与保留

| 表 | Owner 模块 | 保留期 | 租户隔离 | 审计/删除 |
|---|---|---|---|---|
| biz_incentive_record | 四项激励 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| sys_user | 系统管理 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_incentive_grant | 四项激励 | 未定义（软删+回收站） | 按表/白名单（需复核） | 审计字段/回收站 |
| biz_approval | 审批管理 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_approval_config | 审批管理 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_approval_flow | 审批管理 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_approval_node | 审批管理 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_contact | 跨模块/全局 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_customer | 客户管理 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_customer_bak_0624 | 客户管理 | 未定义（软删+回收站） | 按表/白名单（需复核） | 审计字段/回收站 |
| biz_customer_indicator | 客户管理 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_customer_log | 客户管理 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_customer_share | 客户管理 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_customer_transfer | 客户管理 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_file | 文件管理 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_file_folder | 文件管理 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_file_permission | 文件管理 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_file_share | 文件管理 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_folder_acl | 跨模块/全局 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_incentive_category | 四项激励 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_incentive_permission | 四项激励 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_invoice | 跨模块/全局 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_payment | 跨模块/全局 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_reminder | 提醒管理 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_score_entry | 积分管理 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_score_item | 积分管理 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_score_participant | 积分管理 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_sea_config | 公海管理 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_sea_config_bak_0624 | 公海管理 | 未定义（软删+回收站） | 按表/白名单（需复核） | 审计字段/回收站 |
| biz_sea_config_bak_0629 | 公海管理 | 未定义（软删+回收站） | 按表/白名单（需复核） | 审计字段/回收站 |
| biz_sea_pool | 公海管理 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| biz_sea_pool_bak_0624 | 公海管理 | 未定义（软删+回收站） | 按表/白名单（需复核） | 审计字段/回收站 |
| biz_sea_pool_bak_poolid_0721 | 公海管理 | 未定义（软删+回收站） | 按表/白名单（需复核） | 审计字段/回收站 |
| sys_config | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） | 审计字段/回收站 |
| sys_dept | 系统管理 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| sys_dict_data | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） | 审计字段/回收站 |
| sys_dict_type | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） | 审计字段/回收站 |
| sys_group | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） | 审计字段/回收站 |
| sys_legal_entity | 系统管理 | 未定义（软删+回收站） | 是 | 审计字段/回收站 |
| sys_log | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） | 审计字段/回收站 |

> 共 101 张业务/系统表；完整清单与字段见 6.1/6.2 与登记册「数据字典」。

---

## 4. 功能需求

### 4.1 单条需求模板（详细版）

每条行为级需求在 4.5 之后按以下 18 个字段展开：A 标识 / B 意图 / C 角色与权限 / D 前置条件 / E 触发 / F 主流程 / G 备选流程 / H 异常流程 / I 后置条件 / J 数据 / K 接口 / L UX / M 消息 / N 分析埋点 / O 验收标准 / P 风险依赖 / Q 代码锚点 / R 测试证据 / S 关联。

### 4.2 需求清单

#### 4.2.1 条款级需求清单（106 条）

条款级需求是“来源条款”，用于追溯；不是可直接验收的行为。

| REQ-ID | 章节 | 类型 | 关联功能点数 | 关联功能点（前4） | 来源 |
|---|---|---|---|---|---|
| REQ-AIGICRM-requirements-S01 | 1. 业务背景 | functional | 9 | customer.list, customer.detail, customer.edit, customer.share 等 | docs/REQUIREMENTS.md |
| REQ-AIGICRM-requirements-S02 | 2. 角色与授权体系 | functional | 4 | system.role, system.user, system.permissionMeta, system.dept | docs/REQUIREMENTS.md |
| REQ-AIGICRM-requirements-S03 | 3. 功能全景(按模块,详见 manifest 逐条) | functional | 65 | customer.list, customer.detail, customer.add, customer.edit 等 | docs/REQUIREMENTS.md |
| REQ-AIGICRM-requirements-S04 | 4. 业务流程索引(business/ 逐篇) | functional | 9 | customer.list, customer.release, sea.claim, approval.submit 等 | docs/REQUIREMENTS.md |
| REQ-AIGICRM-requirements-S05 | 5. 关键规则数值(生产现值,2026-11-02 口径批更新) | functional | 4 | customer.finance, customer.edit, customer.detail, reminder.expiring | docs/REQUIREMENTS.md |
| REQ-AIGICRM-requirements-S06 | 6. 未决事项(截至 2026-09-24 晚) | non-functional | 5 | sea.list, sea.claim, sea.delete, dashboard.view 等 | docs/REQUIREMENTS.md |
| REQ-AIGICRM-requirements-S07 | 7. 文档地图与维护规则 | non-functional | 0 |  | docs/REQUIREMENTS.md |
| REQ-AIGICRM-approval-S01 | 1. 单据模型 | functional | 3 | approval.submit, approval.list, approval.detail | docs/business/approval.md |
| REQ-AIGICRM-approval-S02 | 2. 审批流解析(提交时定节点) | functional | 3 | approval.submit, approval.approve, approval.reject | docs/business/approval.md |
| REQ-AIGICRM-approval-S03 | 3. 审批人操作 | functional | 3 | approval.approve, approval.reject, approval.detail | docs/business/approval.md |
| REQ-AIGICRM-approval-S04 | 4. 审批通过后的执行动作(applyApprovalAction) | functional | 4 | customer.transfer, customer.release, sea.claim, approval.approve | docs/business/approval.md |
| REQ-AIGICRM-approval-S05 | 4.1 storage 存储空间申请(D1=A 2026-10-18) | functional | 3 | approval.submit, approval.approve, file.upload | docs/business/approval.md |
| REQ-AIGICRM-approval-S06 | 5. 提交侧校验(以 claim 为例) | functional | 3 | approval.submit, sea.claim, customer.transfer | docs/business/approval.md |
| REQ-AIGICRM-approval-S07 | 6. 数据范围 | functional | 3 | approval.list, approval.detail, system.permissionMeta | docs/business/approval.md |
| REQ-AIGICRM-customer-lifecycle-S01 | 0. 三态不变量(裁决 2026-09-24) | functional | 4 | customer.delete, customer.release, customer.list, system.recycle | docs/business/customer-lifecycle.md |
| REQ-AIGICRM-customer-lifecycle-S02 | 1. 状态机 | functional | 3 | customer.list, customer.detail, reminder.expiring | docs/business/customer-lifecycle.md |
| REQ-AIGICRM-customer-lifecycle-S03 | 2. 创建与归属 | functional | 2 | customer.add, customer.edit | docs/business/customer-lifecycle.md |
| REQ-AIGICRM-customer-lifecycle-S04 | 3. 保护期与到期日(唯一公式) | functional | 5 | customer.detail, customer.edit, customer.finance, reminder.expiring 等 | docs/business/customer-lifecycle.md |
| REQ-AIGICRM-customer-lifecycle-S05 | 4. 延期流程 | functional | 3 | approval.submit, approval.approve, customer.edit | docs/business/customer-lifecycle.md |
| REQ-AIGICRM-customer-lifecycle-S06 | 5. 每日凌晨检查(2:00,CustomerExpireTask) | functional | 2 | reminder.expiring, reminder.list | docs/business/customer-lifecycle.md |
| REQ-AIGICRM-customer-lifecycle-S07 | 6. 公海池 | functional | 7 | sea.list, sea.claim, sea.delete, sea.config 等 | docs/business/customer-lifecycle.md |
| REQ-AIGICRM-customer-lifecycle-S08 | 7. 转移(2026-09-19 PR-09 上线,09-24 补 fail-fast) | functional | 3 | customer.transfer, approval.submit, approval.approve | docs/business/customer-lifecycle.md |
| REQ-AIGICRM-customer-lifecycle-S09 | 8. 分享 | functional | 1 | customer.share | docs/business/customer-lifecycle.md |
| REQ-AIGICRM-customer-lifecycle-S10 | 9. 编辑边界 | functional | 2 | customer.edit, customer.release | docs/business/customer-lifecycle.md |
| REQ-AIGICRM-file-center-S01 | 1. 权限码与操作面 | functional | 8 | file.list, file.upload, file.download, file.delete 等 | docs/business/file-center.md |
| REQ-AIGICRM-file-center-S02 | 2. 文件夹 ACL 模型(【更正 2026-10-08 需求对齐】按实际实现记录) | functional | 2 | file.permConfig, file.folderManage | docs/business/file-center.md |
| REQ-AIGICRM-file-center-S04 | 3.1 配额与计费 | functional | 3 | approval.list, approval.submit, approval.approve | docs/business/file-center.md |
| REQ-AIGICRM-file-center-S05 | 3.2 申请资格(不新增权限码) | functional | 3 | system.user, system.role, system.dept | docs/business/file-center.md |
| REQ-AIGICRM-file-center-S06 | 3.3 申请与审批 | functional | 3 | approval.list, approval.submit, approval.approve | docs/business/file-center.md |
| REQ-AIGICRM-file-center-S07 | 4. 分享与下载 | functional | 2 | file.download, file.share | docs/business/file-center.md |
| REQ-AIGICRM-file-center-S08 | 5. 文件与客户关联(ADR-20260909) | functional | 2 | file.upload, incentive.upload | docs/business/file-center.md |
| REQ-AIGICRM-finance-S01 | 1. 数据模型 | functional | 2 | customer.finance, customer.detail | docs/business/finance.md |
| REQ-AIGICRM-finance-S02 | 2. 权限 | functional | 2 | customer.finance, customer.detail | docs/business/finance.md |
| REQ-AIGICRM-finance-S03 | 3. 与保护期的联动(核心业务规则) | functional | 2 | customer.finance, statistics.dashboard | docs/business/finance.md |
| REQ-AIGICRM-finance-S04 | 4. 与提醒的联动 | functional | 3 | reminder.list, reminder.expiring, reminder.process | docs/business/finance.md |
| REQ-AIGICRM-finance-S05 | 5. 已核实(原"待核实"段, 2026-10-12 收口) | functional | 5 | customer.list, customer.detail, customer.edit, customer.finance 等 | docs/business/finance.md |
| REQ-AIGICRM-incentive-S01 | 1. 分类体系 | functional | 2 | incentive.search, incentive.upload | docs/business/incentive.md |
| REQ-AIGICRM-incentive-S02 | 2. 分值与佐证 | functional | 3 | incentive.upload, incentive.recordEdit, incentive.recordDelete | docs/business/incentive.md |
| REQ-AIGICRM-incentive-S03 | 2.1 佐证槽位体系(2026-10-18 决策5 补记转正) | functional | 4 | file.list, file.upload, file.download, incentive.upload | docs/business/incentive.md |
| REQ-AIGICRM-incentive-S04 | 3. 分享制可见性(激励模块独立于数据范围体系) | functional | 3 | incentive.search, incentive.markRead, incentive.readStats | docs/business/incentive.md |
| REQ-AIGICRM-incentive-S05 | 4. 排行口径(三处,注意差异) | functional | 2 | incentive.stats, incentive.personRank | docs/business/incentive.md |
| REQ-AIGICRM-incentive-S06 | 5. 阅读跟踪 | functional | 4 | incentive.search, incentive.upload, incentive.recordEdit, incentive.recordDelete | docs/business/incentive.md |
| REQ-AIGICRM-incentive-S07 | 6. 上传 | functional | 2 | incentive.upload, file.upload | docs/business/incentive.md |
| REQ-AIGICRM-invariants-S02 | INV-01 保护期承诺不可被缩短 ⭐ | non-functional | 5 | sea.list, sea.claim, sea.delete, customer.edit 等 | docs/business/invariants.md |
| REQ-AIGICRM-invariants-S03 | INV-02 客户三态与终态保护 | non-functional | 4 | sea.list, sea.claim, sea.delete, customer.delete | docs/business/invariants.md |
| REQ-AIGICRM-invariants-S04 | INV-03 开票日纯推导 | non-functional | 3 | customer.list, customer.detail, customer.edit | docs/business/invariants.md |
| REQ-AIGICRM-invariants-S05 | INV-04 作废不产生效力但留痕 | non-functional | 2 | statistics.dashboard, statistics.customerRankings | docs/business/invariants.md |
| REQ-AIGICRM-invariants-S06 | INV-05 死提醒零容忍 | non-functional | 5 | customer.list, customer.detail, customer.edit, reminder.process 等 | docs/business/invariants.md |
| REQ-AIGICRM-invariants-S07 | INV-06 租户 fail-closed | non-functional | 1 | system.log | docs/business/invariants.md |
| REQ-AIGICRM-invariants-S08 | INV-07 迁移禁硬编码 id | non-functional | 0 |  | docs/business/invariants.md |
| REQ-AIGICRM-invariants-S10 | INV-10 指引可达性 ⭐ | non-functional | 0 |  | docs/business/invariants.md |
| REQ-AIGICRM-invariants-S11 | INV-11 术语单一出处 | non-functional | 3 | system.user, system.role, system.dept | docs/business/invariants.md |
| REQ-AIGICRM-invariants-S12 | INV-12 指标口径三处一致 | non-functional | 5 | sea.list, sea.claim, sea.delete, dashboard.view 等 | docs/business/invariants.md |
| REQ-AIGICRM-invariants-S14 | INV-20 批量替换审例外 | non-functional | 0 |  | docs/business/invariants.md |
| REQ-AIGICRM-invariants-S15 | INV-21 边界数据双向验证 | non-functional | 0 |  | docs/business/invariants.md |
| REQ-AIGICRM-invariants-S16 | INV-22 语义级断言 | non-functional | 0 |  | docs/business/invariants.md |
| REQ-AIGICRM-invariants-S17 | INV-23 干净态出包 | non-functional | 0 |  | docs/business/invariants.md |
| REQ-AIGICRM-invariants-S18 | 附: 验证方式汇总 | non-functional | 3 | file.list, file.upload, file.download | docs/business/invariants.md |
| REQ-AIGICRM-reminder-S01 | 1. 提醒类型(六种) | functional | 3 | reminder.list, reminder.expiring, reminder.notification | docs/business/reminder.md |
| REQ-AIGICRM-reminder-S02 | 2. 物化与去重(09-24 统一判据) | functional | 2 | reminder.notification, reminder.list | docs/business/reminder.md |
| REQ-AIGICRM-reminder-S03 | 3. 跟进语义 | functional | 2 | reminder.process, reminder.list | docs/business/reminder.md |
| REQ-AIGICRM-reminder-S04 | 4. 角标 | functional | 5 | customer.list, customer.detail, customer.edit, reminder.list 等 | docs/business/reminder.md |
| REQ-AIGICRM-reminder-S05 | 5. 可见性 | functional | 3 | reminder.list, reminder.expiring, reminder.process | docs/business/reminder.md |
| REQ-AIGICRM-reminder-S06 | 6. 死 pending 清理(常驻钩子 + 历史清偿) | functional | 5 | customer.list, customer.detail, customer.edit, reminder.expiring 等 | docs/business/reminder.md |
| REQ-AIGICRM-reminder-S07 | 7. 提醒管理页取数结构(2026-10-08 更新:主体优化已实施) | functional | 3 | customer.list, customer.detail, customer.edit | docs/business/reminder.md |
| REQ-AIGICRM-score-S01 | 1. 三层模型 | functional | 1 | score.entry | docs/business/score.md |
| REQ-AIGICRM-score-S02 | 2. 权限与操作面 | functional | 1 | score.entry | docs/business/score.md |
| REQ-AIGICRM-score-S03 | 3. 可见性口径 | functional | 1 | score.ranking | docs/business/score.md |
| REQ-AIGICRM-score-S04 | 4. 页面入口 | functional | 5 | customer.list, customer.detail, customer.edit, score.ranking 等 | docs/business/score.md |
| REQ-AIGICRM-security-auth-S01 | 1. 登录与限流 | functional | 1 | auth.login | docs/business/security-auth.md |
| REQ-AIGICRM-security-auth-S02 | 2. JWT 与会话 | functional | 2 | auth.passwordRecovery, auth.profile | docs/business/security-auth.md |
| REQ-AIGICRM-security-auth-S03 | 3. 密码策略 | functional | 2 | auth.currentUser, auth.login | docs/business/security-auth.md |
| REQ-AIGICRM-security-auth-S04 | 4. 端点暴露面(与探活) | functional | 2 | auth.login, auth.profile | docs/business/security-auth.md |
| REQ-AIGICRM-security-auth-S05 | 5. 越权防护要点 | non-functional | 0 |  | docs/business/security-auth.md |
| REQ-AIGICRM-system-admin-S01 | 1. 管理边界:admin 与组织管理员(orgAdmin) | functional | 1 | system.user | docs/business/system-admin.md |
| REQ-AIGICRM-system-admin-S02 | 2. 用户管理规则 | functional | 3 | system.role, system.permissionMeta, system.rule | docs/business/system-admin.md |
| REQ-AIGICRM-system-admin-S03 | 3. 角色与权限管理 | functional | 1 | system.dept | docs/business/system-admin.md |
| REQ-AIGICRM-system-admin-S04 | 4. 岗位/组织/配置/字典/日志 | functional | 1 | system.position | docs/business/system-admin.md |
| REQ-AIGICRM-system-admin-S05 | 4.1 回收站(已删除客户/已删除人员,2026-10-18) | functional | 4 | sea.list, sea.claim, sea.delete, system.recycle | docs/business/system-admin.md |
| REQ-AIGICRM-system-admin-S06 | 5. 已知待裁决口径(非缺陷,产品决定) | functional | 1 | system.config | docs/business/system-admin.md |
| REQ-AIGICRM-task-S01 | 1. 权限与操作面 | functional | 2 | task.view, task.manage | docs/business/task.md |
| REQ-AIGICRM-task-S02 | 2. 可见性(含 IDOR 收口) | functional | 1 | task.view | docs/business/task.md |
| REQ-AIGICRM-task-S03 | 3. 状态机与超期 | functional | 1 | task.manage | docs/business/task.md |
| REQ-AIGICRM-task-S04 | 4. 工作台联动 | functional | 2 | dashboard.view, task.view | docs/business/task.md |
| REQ-AIGICRM-task-S05 | 5. 权限行登记状态 | non-functional | 0 |  | docs/business/task.md |
| REQ-AIGICRM-visibility-S01 | 1. 数据范围七档(DataScopeType 有效值, 2026-10-12 核对) | functional | 3 | system.role, system.permissionMeta, system.user | docs/business/visibility.md |
| REQ-AIGICRM-visibility-S02 | 2. 集团归属链(fail-closed) | functional | 2 | system.group, system.dept | docs/business/visibility.md |
| REQ-AIGICRM-visibility-S03 | 3. 两类"选人/筛选"下拉的分工(09-24 定型) | functional | 2 | customer.transfer, customer.share | docs/business/visibility.md |
| REQ-AIGICRM-visibility-S04 | 4. 各模块可见性口径对照(易混淆,逐个记) | functional | 6 | customer.list, file.list, reminder.list, approval.list 等 | docs/business/visibility.md |
| REQ-AIGICRM-visibility-S05 | 5. 排查姿势(沉淀自三次实战) | non-functional | 0 |  | docs/business/visibility.md |
| REQ-AIGICRM-fabushi-business-completeness-20261117-S01 | 一、业务流与验证状态 | non-functional | 5 | reminder.list, reminder.expiring, reminder.process, fabushi.community 等 | docs/fabushi-business-completeness-20261117.md |
| REQ-AIGICRM-fabushi-business-completeness-20261117-S02 | 二、2026-11-17 修复项 | non-functional | 0 |  | docs/fabushi-business-completeness-20261117.md |
| REQ-AIGICRM-fabushi-business-completeness-20261117-S03 | 三、仍存在的完整性缺口（如实披露） | non-functional | 3 | file.list, file.upload, file.download | docs/fabushi-business-completeness-20261117.md |
| REQ-AIGICRM-fabushi-business-completeness-20261117-S04 | 四、门禁与清单的衔接 | non-functional | 3 | fabushi.browse, fabushi.feed, fabushi.reading | docs/fabushi-business-completeness-20261117.md |
| REQ-AIGICRM-fabushi-business-completeness-20261117-S05 | 五、2026-11-17 T5 补测发现的上传边界缺口 → ✅ 已修复（同日，待生产发布） | non-functional | 4 | file.list, file.upload, file.download, fabushi.bookManage | docs/fabushi-business-completeness-20261117.md |
| REQ-AIGICRM-fabushi-business-completeness-20261117-S06 | 六、2026-11-23 需求变更（D1–D28）落地状态 | non-functional | 5 | customer.list, customer.detail, customer.edit, fabushi.create 等 | docs/fabushi-business-completeness-20261117.md |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S01 | 〇、Q 裁决记录（2026-11-22/23 用户逐项拍板） | functional | 3 | dashboard.view, fabushi.create, fabushi.feed | 03-阶段/02-需求/REQUIREMENT-DELTA-20261122.md |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S02 | 一、变更总览（一句话） | functional | 4 | fabushi.browse, fabushi.feed, fabushi.reading, fabushi.create | 03-阶段/02-需求/REQUIREMENT-DELTA-20261122.md |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S03 | 二、现状基线核验（证据） | functional | 5 | file.list, file.upload, file.download, fabushi.community 等 | 03-阶段/02-需求/REQUIREMENT-DELTA-20261122.md |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S04 | 三、变更表（D1–D17） | functional | 5 | approval.list, approval.submit, approval.approve, fabushi.feed 等 | 03-阶段/02-需求/REQUIREMENT-DELTA-20261122.md |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S05 | 原 20261011 需求对照（本批不新增开发，仅核对差距） | functional | 5 | reminder.list, reminder.expiring, reminder.process, fabushi.stats 等 | 03-阶段/02-需求/REQUIREMENT-DELTA-20261122.md |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S06 | 四、明确不改（U，防顺手重构） | functional | 4 | sea.list, sea.claim, sea.delete, fabushi.reading | 03-阶段/02-需求/REQUIREMENT-DELTA-20261122.md |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S07 | 五、影响面初判（T2 细化） | functional | 4 | fabushi.browse, fabushi.feed, fabushi.reading, fabushi.community | 03-阶段/02-需求/REQUIREMENT-DELTA-20261122.md |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S08 | 六、分期建议（待用户裁决） | functional | 5 | reminder.list, reminder.expiring, reminder.process, fabushi.reading 等 | 03-阶段/02-需求/REQUIREMENT-DELTA-20261122.md |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S09 | 已裁决（微信读书借鉴范围，2026-11-22 用户两轮拍板） | functional | 1 | fabushi.reading | 03-阶段/02-需求/REQUIREMENT-DELTA-20261122.md |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S10 | 七、待确认问题（Q1–Q12） | functional | 5 | reminder.list, reminder.expiring, reminder.process, fabushi.create 等 | 03-阶段/02-需求/REQUIREMENT-DELTA-20261122.md |

#### 4.2.2 行为级需求清单（56 条）

行为级需求是可直接验收的 REQ；编号与场景一一对应。

| 需求编号 | 场景 | 模块 | 菜单 | 角色 | 操作 | 关联条款REQ数 | 状态 |
|---|---|---|---|---|---|---|---|
| REQ-AUTH-001 | AUTH-01 | 认证与账号 | 登录 | 所有员工 | 输入账号+口令，点登录 | 5 | draft（L2 静态） |
| REQ-AUTH-002 | AUTH-02 | 认证与账号 | 找回密码 | 忘记密码的员工 | 输入用户名→获取验证码→重置密码 | 5 | draft（L2 静态） |
| REQ-AUTH-003 | AUTH-03 | 认证与账号 | 个人中心 | 登录用户 | 查看个人资料→改本人密码→查看数据范围→登出 | 5 | draft（L2 静态） |
| REQ-DASH-001 | DASH-01 | 工作台 | 工作台 | 登录用户 | 打开工作台 | 0 | draft（L2 静态） |
| REQ-CUST-001 | CUST-01 | 客户管理 | 客户列表 | 销售员/总监/行政/admin | 打开列表，输入关键词/行业/部门/状态/保护期筛选，点查询/导出 | 15 | draft（L2 静态） |
| REQ-CUST-002 | CUST-02 | 客户管理 | 新增客户 | 销售员/总监/行政/admin（持 customer:add） | 点“+ 新客户”→填客户全称/开发类型/行业/负责人/区域/联系人→提交 | 15 | draft（L2 静态） |
| REQ-CUST-003 | CUST-03 | 客户管理 | 客户详情 | 客户可见人 | 打开详情→看联系人/跟进/时间线/指标/客情/财务/分享 | 15 | draft（L2 静态） |
| REQ-CUST-004 | CUST-04 | 客户管理 | 财务/指标/客情 | 客户可见/可编辑人 | 录 H1/H2/FY 开票/回款；维护五项指标/客情评分 | 15 | draft（L2 静态） |
| REQ-CUST-005 | CUST-05 | 客户管理 | 编辑客户/字段权限 | 客户可编辑人 | 改客户资料；改注册日/最近开票日 | 15 | draft（L2 静态） |
| REQ-CUST-006 | CUST-06 | 客户管理 | 转移客户 | 发起：销售员（customer:edit+approval:view）；审批人：节点配置 | 点“转移客户”→选接收人→提交转移审批 | 15 | draft（L2 静态） |
| REQ-CUST-007 | CUST-07 | 客户管理 | 客户分享 | 客户可见人（分享需 customer:edit） | 选集团成员→确认分享→可撤销 | 15 | draft（L2 静态） |
| REQ-CUST-008 | CUST-08 | 客户管理 | 客户释放 | 客户可编辑人 | 点“释放”→确认入公海 | 15 | draft（L2 静态） |
| REQ-CUST-009 | CUST-09 | 客户管理 | 客户导入/导出 | 持 customer:import/export 的人 | 下载模板→填 Excel→导入；列表筛选后导出 | 15 | draft（L2 静态） |
| REQ-TASK-001 | TASK-01 | 待办任务 | 我的任务 | 持 task:view/manage 的人 | 打开任务列表；管理方创建任务并指派 | 5 | draft（L2 静态） |
| REQ-TASK-002 | TASK-02 | 待办任务 | 任务处理 | 责任人/管理方 | 完成任务（填结果）/取消（填原因）/转交（选人） | 5 | draft（L2 静态） |
| REQ-FILE-001 | FILE-01 | 文件管理 | 上传 | 持 file:upload 的人 | 选空间/文件夹→上传文件；MP 可从相册/聊天/手机文件 | 7 | draft（L2 静态） |
| REQ-FILE-002 | FILE-02 | 文件管理 | 列表/下载/预览 | 持 file:view 的人 | 打开文件树/列表；预览图片/PDF/视频/文本；下载 | 7 | draft（L2 静态） |
| REQ-FILE-003 | FILE-03 | 文件管理 | 分享/替换/删除/恢复 | 文件可管理人 | 行操作分享/替换/删除；回收站恢复/彻底删除 | 7 | draft（L2 静态） |
| REQ-FILE-004 | FILE-04 | 文件管理 | 文件夹/ACL/配额 | 持 file:folder:manage/file:acl:manage/file:view | 建/改名/删文件夹；配置空间默认授权；查看配额/申请扩容 | 7 | draft（L2 静态） |
| REQ-INC-001 | INC-01 | 四项激励 | 激励上传 | 持 incentive:add 的人 | 选客户/分类/产品→填周期/说明→上传前中后/跟踪附件→提交 | 7 | draft（L2 静态） |
| REQ-INC-002 | INC-02 | 四项激励 | 激励查询/已读 | 有 incentive:view 的人 | 按客户/行业/分类/产品/关键词筛选；打开详情；标记已读 | 7 | draft（L2 静态） |
| REQ-INC-003 | INC-03 | 四项激励 | 激励统计/排行 | 持 incentive:stats:view/rank:view | 看分类统计/客户排行/个人排行/阅读排行；导出 | 7 | draft（L2 静态） |
| REQ-INC-004 | INC-04 | 四项激励 | 激励编辑/删除 | 本人/授权 can_edit/can_delete | 编辑记录/分享开关；删除记录；移除附件 | 7 | draft（L2 静态） |
| REQ-REM-001 | REM-01 | 提醒管理 | 提醒列表/角标 | 持 reminder:view 的人 | 打开提醒列表，按类型/负责人/部门筛选；看角标 | 7 | draft（L2 静态） |
| REQ-REM-002 | REM-02 | 提醒管理 | 提醒处理/删除 | 提醒可见人 | 标记完成/删除提醒 | 7 | draft（L2 静态） |
| REQ-REM-003 | REM-03 | 提醒管理 | 提醒生成/去重 | 系统任务/业务事件 | 客户到期/开票/分享事件触发，物化提醒 | 7 | draft（L2 静态） |
| REQ-APR-001 | APR-01 | 审批管理 | 提交审批 | 申请人（持 approval:view + 业务码） | 在客户/公海/存储入口发起 claim/transfer/extend/storage | 7 | draft（L2 静态） |
| REQ-APR-002 | APR-02 | 审批管理 | 审批列表/详情 | 审批人/申请人 | 看待审批/我发起/全部；打开详情；看节点时间线 | 7 | draft（L2 静态） |
| REQ-APR-003 | APR-03 | 审批管理 | 审批通过 | 当前节点审批人 | 打开待审批→填意见→通过（可调延期天数） | 7 | draft（L2 静态） |
| REQ-APR-004 | APR-04 | 审批管理 | 驳回/转交/超时 | 审批人/管理员 | 驳回（填意见）；管理员转交节点；超时任务解锁 | 7 | draft（L2 静态） |
| REQ-APR-005 | APR-05 | 审批管理 | 审批消息/待办 | 审批人/申请人 | 查看待审批/我发起；工作台待审批计数 | 7 | draft（L2 静态） |
| REQ-SEA-001 | SEA-01 | 公海管理 | 公海池/捞取 | 持 sea:view/claim 的人 | 筛选池/部门/行业/状态；看卡；点“捞取”申请 | 1 | draft（L2 静态） |
| REQ-SEA-002 | SEA-02 | 公海管理 | 释放入海 | 客户可编辑人 | 点释放→确认 | 1 | draft（L2 静态） |
| REQ-SEA-003 | SEA-03 | 公海管理 | 公海配置 | 管理员/持 sea:config:edit | 建池/编辑可见部门/人员/领取/编辑/删除/导入 | 1 | draft（L2 静态） |
| REQ-STAT-001 | STAT-01 | 统计分析 | 统计页 | 持 statistics:view 的人 | 打开统计页，看分类统计/经营信号/保护期雷达 | 0 | draft（L2 静态） |
| REQ-STAT-002 | STAT-02 | 统计分析 | 客户排行 | 持 statistics:view 的人 | 看四项服务/客情/六项指标三类排行；导出 | 0 | draft（L2 静态） |
| REQ-STAT-003 | STAT-03 | 统计分析 | 核心客户六项指标 | 持 statistics:view 的人 | 看六项指标网格/客户排行 | 0 | draft（L2 静态） |
| REQ-SCORE-001 | SCORE-01 | 积分管理 | 学分录入 | 持 score:entry 的人 | 选人员/大类/产品→打分→保存 | 4 | draft（L2 静态） |
| REQ-SCORE-002 | SCORE-02 | 积分管理 | 学分排行 | 持 score:view 的人 | 看个人榜/部门榜；下钻；导出 | 4 | draft（L2 静态） |
| REQ-SYS-001 | SYS-01 | 系统管理 | 人员管理 | 系统管理员/组织管理员 | 新增/编辑/删除用户；重置密码；启停；分配角色 | 6 | draft（L2 静态） |
| REQ-SYS-002 | SYS-02 | 系统管理 | 角色/权限中心 | 系统管理员/授权管理员 | 建角色；勾功能码/数据范围/文件对象授权；保存 | 6 | draft（L2 静态） |
| REQ-SYS-003 | SYS-03 | 系统管理 | 组织/部门/集团 | 系统管理员/组织管理员 | 维护部门树/集团；绑定组织管理员 | 6 | draft（L2 静态） |
| REQ-SYS-004 | SYS-04 | 系统管理 | 岗位/规则 | 系统管理员/授权管理员 | 建岗位；绑定权限规则；配置规则 | 6 | draft（L2 静态） |
| REQ-SYS-005 | SYS-05 | 系统管理 | 配置/日志 | 系统管理员/持码人员 | 改系统配置；查审计/登录日志 | 6 | draft（L2 静态） |
| REQ-SYS-006 | SYS-06 | 系统管理 | 回收站 | 系统管理员/持 system:recycle:* | 看已删客户/人员/文件；恢复/彻底删除 | 6 | draft（L2 静态） |
| REQ-FAB-001 | FAB-01 | 法布施 | 书目/章节 | 所有登录用户/治理者 | 浏览类别/书目/章节；管理端审核/挂 PDF | 16 | draft（L2 静态） |
| REQ-FAB-002 | FAB-02 | 法布施 | 阅读/书架 | 登录用户 | 加入书架→阅读 PDF→记进度/书签→版式设置→阅读记录 | 16 | draft（L2 静态） |
| REQ-FAB-003 | FAB-03 | 法布施 | 三通道发布 | 持 fabushi:create 的人 | 选每日诵读/每日随施/再读一本→填内容/附件→提交 | 16 | draft（L2 静态） |
| REQ-FAB-004 | FAB-04 | 法布施 | 认知广场互动 | 登录用户 | 浏览三分区；木鱼/评论/复诵/已读；按书下钻 | 16 | draft（L2 静态） |
| REQ-FAB-005 | FAB-05 | 法布施 | 书目/内容治理 | fabushi:book:manage/content:manage | 审核/驳回/停用书目；挂 PDF；下架/恢复内容 | 16 | draft（L2 静态） |
| REQ-FAB-006 | FAB-06 | 法布施 | 统计/我的觉醒 | 持 fabushi:stats:view/登录用户 | 看个人/团队/部门统计；月度报告/导出；我的觉醒三板块 | 16 | draft（L2 静态） |
| REQ-PROF-001 | PROF-01 | 个人中心 | 应用中心 | 登录用户 | 打开应用中心，点模块卡片 | 0 | draft（L2 静态） |
| REQ-PROF-002 | PROF-02 | 个人中心 | 个人中心/反馈/微信/法务 | 登录用户 | 看个人资料/范围；提交反馈草稿；看微信绑定状态；看法务文档 | 0 | draft（L2 静态） |
| REQ-PROF-003 | PROF-03 | 个人中心 | 权限诊断 | 登录用户 | 打开诊断页，看权限码/范围/epoch；刷新/复制 | 0 | draft（L2 静态） |
| REQ-PERM-001 | PERM-01 | 权限与范围 | 权限变更→生效 | 管理员/被调整用户 | 管理员改角色/用户/范围/文件授权→保存；用户端自动刷新 | 6 | draft（L2 静态） |
| REQ-PERM-002 | PERM-02 | 权限与范围 | 数据范围可见性 | 所有角色 | 打开任意业务列表/统计 | 6 | draft（L2 静态） |

### 4.3 需求质量检查（ISO 29148）

- [ ] 必要：不做会损失什么；
- [ ] 单一：一条只表达一个可验收需求；
- [ ] 无歧义：术语、枚举、角色有定义；
- [ ] 完整：A–S 18 字段无空缺（空缺写“待补”并登记）；
- [ ] 可验证：Given/When/Then 或检查表；
- [ ] 可追溯：REQ ↔ Feature ↔ API ↔ 表 ↔ 代码 ↔ 测试；
- [ ] 可判定：成功/失败/边界/超时/并发都能说清；
- [ ] 有状态：draft/approved/implemented/verified/deprecated；
- [ ] 冲突已记：不藏在正文，记 DEC/CONFLICT；
- [ ] 无臆造：优先级/指标/埋点没有来源就写“未标注/待补”。

### 4.4 写作规则

- 一条需求只描述一个可验收行为；
- 主流程用 Actor/System 交替编号；
- 异常必须覆盖 400/403/409/超时/并发中的相关项；
- 接口、表字段、错误码写具体名称；没有就写“未定义”；
- 验收标准至少 1 条正向 + 1 条权限负例；
- 所有“已实现”必须有 L2 锚点，所有“已验证”必须有 L4 证据。

### 4.5 示例（以 REQ-CUST-002 演示粒度）

以 `REQ-CUST-002`（客户新增，场景 CUST-02）为例，见 4.5 之后的详细需求（客户管理部分的 REQ-CUST-002）；其 A–S 字段是后续 55 条行为需求的写法基准。

### REQ-AUTH-001 登录

#### A. 标识

- Epic：账号与权限体系：同一账号、同一权限，PC/MP 一致
- 模块 / 子模块 / 菜单 / 页面 / 入口：认证与账号 / — / 登录 / PC 登录页 / 小程序登录页 / 场景 AUTH-01
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 AUTH-01；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：账号与权限体系：同一账号、同一权限，PC/MP 一致
- 用户价值：所有员工 能完成“输入账号+口令，点登录”，得到“成功：跳首页/工作台；失败：中性“账号或密码错误”；账号停用/改密后旧 token 失效”。
- 业务价值：身份与集团边界
- 不做的代价：客户端权限刷新≤1秒 BLOCKED；找回密码枚举 DEC-039
- 成功指标：成功：跳首页/工作台；失败：中性“账号或密码错误”；账号停用/改密后旧 token 失效（可观测性待补）
- 需求意图：输入账号+口令，点登录
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：所有员工
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：未在场景中列码（见 7.1 控制器注解）
- 数据范围：当前账号；公开端点见 K
- 对象/行级授权：账号/JWT（jti）
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：公开；失败限流（用户名+IP 5次、IP 20次/15分钟）
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：按角色/范围配置
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：输入账号+口令，点登录
- API：见 K（模块端点数 11，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：输入账号+口令，点登录
2. 系统：校验凭据
3. 系统：检查账号状态
4. 系统：解析岗位/组织/集团
5. 系统：签发含 jti、当前集团的 JWT
6. 系统：返回用户/权限/permEpoch
7. 系统：成功：跳首页/工作台；失败：中性“账号或密码错误”；账号停用/改密后旧 token 失效

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员都走同一登录；差异只在登录后权限/范围
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：无显式状态迁移（以 F 的行为为准）
- 写表/字段：见 J
- 事件/消息：登录审计；无业务通知
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：登录审计；无业务通知

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| — | — | — | — | — | — | 无实体字段记录 |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| POST | /api/auth/login | （公开/未注解） | authService.login | @Valid @RequestBody LoginRequest request, HttpServ… | Result<LoginResponse> | 未标注 | 未标注 | 未标注 |
| GET | /api/auth/info | （公开/未注解） | authService.getUserInfo |  | Result<UserInfoResponse> | 未标注 | 未标注 | 未标注 |
| GET | /api/auth/perm-epoch | （公开/未注解） | authService.currentPermEpoch |  | Result<Long> | 未标注 | 未标注 | 未标注 |
| POST | /api/auth/logout | （公开/未注解） | authService.logout | HttpServletRequest httpRequest | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/auth/ws-ticket | （公开/未注解） | authService.issueWsTicket | HttpServletRequest httpRequest | Result<java.util.Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/auth/switch-group | （公开/未注解） | authService.switchGroup | @RequestBody java.util.Map<String, Object> body, | Result<LoginResponse> | 未标注 | 未标注 | 未标注 |
| POST | /api/auth/forgot-password/lookup | （公开/未注解） | authService.lookupRateLimited |  | Result<ForgotPasswordLookupResponse> | 未标注 | 未标注 | 未标注 |
| POST | /api/auth/forgot-password/send-code | （公开/未注解） | authService.sendResetCode |  | Result<Void> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC 登录页 / 小程序登录页
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；公开；失败限流（用户名+IP 5次、IP 20次/15分钟）
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 输入账号+口令，点登录 | 所有员工 | 站内/页面状态 | 登录审计；无业务通知 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given 公开；失败限流（用户名+IP 5次、IP 20次/15分钟） When 输入账号+口令，点登录 Then 成功：跳首页/工作台；失败：中性“账号或密码错误”；账号停用/改密后旧 token 失效
- 权限：Given 无权限/超范围 When 输入账号+口令，点登录 Then 403/400，不泄露对象数据
- 边界：Given 客户端权限刷新≤1秒 BLOCKED；找回密码枚举 DEC-039 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：客户端权限刷新≤1秒 BLOCKED；找回密码枚举 DEC-039 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-016 权限变化时限（decided）
- 关联裁决：DEC-AIGICRM-039 找回密码账号枚举口径（decided）
- 关联裁决：DEC-AIGICRM-040 找回密码密码规则手册过期（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：AuthController.java:/login；AuthService.login；JwtAuthFilter；SecurityConfig
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：身份与集团边界
- 关联需求：REQ-AIGICRM-security-auth-S01, REQ-AIGICRM-security-auth-S02, REQ-AIGICRM-security-auth-S03, REQ-AIGICRM-security-auth-S04, REQ-AIGICRM-security-auth-S05, REQ-AIGICRM-requirements-S01
- 关联裁决/差异：DEC-AIGICRM-016, DEC-AIGICRM-039, DEC-AIGICRM-040
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-AUTH-002 找回密码

#### A. 标识

- Epic：账号与权限体系：同一账号、同一权限，PC/MP 一致
- 模块 / 子模块 / 菜单 / 页面 / 入口：认证与账号 / — / 找回密码 / PC 忘记密码弹窗 / 小程序 forgot 页 / 场景 AUTH-02
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 AUTH-02；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：账号与权限体系：同一账号、同一权限，PC/MP 一致
- 用户价值：忘记密码的员工 能完成“输入用户名→获取验证码→重置密码”，得到“成功：提示重置成功并回登录；不存在/停用账号中性返回；验证码错误/过期 400”。
- 业务价值：身份与集团边界
- 不做的代价：lookup 可枚举账号绑定状态（DEC-039）；密码手册 6-30 vs 代码 8-30（DEC-040）
- 成功指标：成功：提示重置成功并回登录；不存在/停用账号中性返回；验证码错误/过期 400（可观测性待补）
- 需求意图：输入用户名→获取验证码→重置密码
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：忘记密码的员工
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：未在场景中列码（见 7.1 控制器注解）
- 数据范围：当前账号；公开端点见 K
- 对象/行级授权：账号/JWT（jti）
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：公开；lookup/send-code/reset 三段限流；手机号/邮箱二选一（邮箱发送被拒）
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：按角色/范围配置
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：输入用户名→获取验证码→重置密码
- API：见 K（模块端点数 11，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：输入用户名→获取验证码→重置密码
2. 系统：lookup 返回是否有手机/邮箱及掩码
3. 系统：send-code 5分钟/5次
4. 系统：reset 校验验证码
5. 系统：写 pwd_changed_at
6. 系统：撤销旧会话
7. 系统：成功：提示重置成功并回登录；不存在/停用账号中性返回；验证码错误/过期 400

#### G. 备选流程

- A1：角色差异 → 所有角色同一流程；无角色差异
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：无显式状态迁移（以 F 的行为为准）
- 写表/字段：见 J
- 事件/消息：重置成功审计；旧 token 失效
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：重置成功审计；旧 token 失效

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| — | — | — | — | — | — | 无实体字段记录 |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| POST | /api/auth/login | （公开/未注解） | authService.login | @Valid @RequestBody LoginRequest request, HttpServ… | Result<LoginResponse> | 未标注 | 未标注 | 未标注 |
| GET | /api/auth/info | （公开/未注解） | authService.getUserInfo |  | Result<UserInfoResponse> | 未标注 | 未标注 | 未标注 |
| GET | /api/auth/perm-epoch | （公开/未注解） | authService.currentPermEpoch |  | Result<Long> | 未标注 | 未标注 | 未标注 |
| POST | /api/auth/logout | （公开/未注解） | authService.logout | HttpServletRequest httpRequest | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/auth/ws-ticket | （公开/未注解） | authService.issueWsTicket | HttpServletRequest httpRequest | Result<java.util.Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/auth/switch-group | （公开/未注解） | authService.switchGroup | @RequestBody java.util.Map<String, Object> body, | Result<LoginResponse> | 未标注 | 未标注 | 未标注 |
| POST | /api/auth/forgot-password/lookup | （公开/未注解） | authService.lookupRateLimited |  | Result<ForgotPasswordLookupResponse> | 未标注 | 未标注 | 未标注 |
| POST | /api/auth/forgot-password/send-code | （公开/未注解） | authService.sendResetCode |  | Result<Void> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC 忘记密码弹窗 / 小程序 forgot 页
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；公开；lookup/send-code/reset 三段限流；手机号/邮箱二选一（邮箱发送被拒）
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 输入用户名→获取验证码→重置密码 | 忘记密码的员工 | 站内/页面状态 | 重置成功审计；旧 token 失效 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given 公开；lookup/send-code/reset 三段限流；手机号/邮箱二选一（邮箱发送被拒） When 输入用户名→获取验证码→重置密码 Then 成功：提示重置成功并回登录；不存在/停用账号中性返回；验证码错误/过期 400
- 权限：Given 无权限/超范围 When 输入用户名→获取验证码→重置密码 Then 403/400，不泄露对象数据
- 边界：Given lookup 可枚举账号绑定状态（DEC-039）；密码手册 6-30 vs 代码 8-30（DEC-040） When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：lookup 可枚举账号绑定状态（DEC-039）；密码手册 6-30 vs 代码 8-30（DEC-040） → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-016 权限变化时限（decided）
- 关联裁决：DEC-AIGICRM-039 找回密码账号枚举口径（decided）
- 关联裁决：DEC-AIGICRM-040 找回密码密码规则手册过期（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：AuthController.java:/forgot-password/*；AuthService.lookupUser/sendResetCode/resetPassword；PasswordPolicy
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：身份与集团边界
- 关联需求：REQ-AIGICRM-security-auth-S01, REQ-AIGICRM-security-auth-S02, REQ-AIGICRM-security-auth-S03, REQ-AIGICRM-security-auth-S04, REQ-AIGICRM-security-auth-S05, REQ-AIGICRM-requirements-S01
- 关联裁决/差异：DEC-AIGICRM-016, DEC-AIGICRM-039, DEC-AIGICRM-040
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-AUTH-003 个人中心

#### A. 标识

- Epic：账号与权限体系：同一账号、同一权限，PC/MP 一致
- 模块 / 子模块 / 菜单 / 页面 / 入口：认证与账号 / — / 个人中心 / PC 用户菜单/个人页；小程序 profile / 场景 AUTH-03
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 AUTH-03；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：账号与权限体系：同一账号、同一权限，PC/MP 一致
- 用户价值：登录用户 能完成“查看个人资料→改本人密码→查看数据范围→登出”，得到“成功：改密后强制重新登录；登出回登录页；无权限 401”。
- 业务价值：身份与集团边界
- 不做的代价：无
- 成功指标：成功：改密后强制重新登录；登出回登录页；无权限 401（可观测性待补）
- 需求意图：查看个人资料→改本人密码→查看数据范围→登出
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：登录用户
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：未在场景中列码（见 7.1 控制器注解）
- 数据范围：当前账号；公开端点见 K
- 对象/行级授权：账号/JWT（jti）
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：登录即可；改密需旧密码；登出按 jti 撤销
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：按角色/范围配置
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：查看个人资料→改本人密码→查看数据范围→登出
- API：见 K（模块端点数 11，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：查看个人资料→改本人密码→查看数据范围→登出
2. 系统：当前用户信息含菜单/权限/数据范围/集团/permEpoch
3. 系统：改密写 pwd_changed_at 并撤销旧会话
4. 系统：登出拉黑 jti
5. 系统：成功：改密后强制重新登录；登出回登录页；无权限 401

#### G. 备选流程

- A1：角色差异 → 所有角色只能操作本人；admin 也不能替他人改密（走用户管理重置）
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：无显式状态迁移（以 F 的行为为准）
- 写表/字段：见 J
- 事件/消息：改密/登出审计；无业务通知
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：改密/登出审计；无业务通知

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| — | — | — | — | — | — | 无实体字段记录 |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| POST | /api/auth/login | （公开/未注解） | authService.login | @Valid @RequestBody LoginRequest request, HttpServ… | Result<LoginResponse> | 未标注 | 未标注 | 未标注 |
| GET | /api/auth/info | （公开/未注解） | authService.getUserInfo |  | Result<UserInfoResponse> | 未标注 | 未标注 | 未标注 |
| GET | /api/auth/perm-epoch | （公开/未注解） | authService.currentPermEpoch |  | Result<Long> | 未标注 | 未标注 | 未标注 |
| POST | /api/auth/logout | （公开/未注解） | authService.logout | HttpServletRequest httpRequest | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/auth/ws-ticket | （公开/未注解） | authService.issueWsTicket | HttpServletRequest httpRequest | Result<java.util.Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/auth/switch-group | （公开/未注解） | authService.switchGroup | @RequestBody java.util.Map<String, Object> body, | Result<LoginResponse> | 未标注 | 未标注 | 未标注 |
| POST | /api/auth/forgot-password/lookup | （公开/未注解） | authService.lookupRateLimited |  | Result<ForgotPasswordLookupResponse> | 未标注 | 未标注 | 未标注 |
| POST | /api/auth/forgot-password/send-code | （公开/未注解） | authService.sendResetCode |  | Result<Void> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC 用户菜单/个人页；小程序 profile
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；登录即可；改密需旧密码；登出按 jti 撤销
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 查看个人资料→改本人密码→查看数据范围→登出 | 登录用户 | 站内/页面状态 | 改密/登出审计；无业务通知 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given 登录即可；改密需旧密码；登出按 jti 撤销 When 查看个人资料→改本人密码→查看数据范围→登出 Then 成功：改密后强制重新登录；登出回登录页；无权限 401
- 权限：Given 无权限/超范围 When 查看个人资料→改本人密码→查看数据范围→登出 Then 403/400，不泄露对象数据
- 边界：Given 无 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：无 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-016 权限变化时限（decided）
- 关联裁决：DEC-AIGICRM-039 找回密码账号枚举口径（decided）
- 关联裁决：DEC-AIGICRM-040 找回密码密码规则手册过期（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：AuthController.java:/info,/logout,/change-password；AuthService；PC store/user.js
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：身份与集团边界
- 关联需求：REQ-AIGICRM-security-auth-S01, REQ-AIGICRM-security-auth-S02, REQ-AIGICRM-security-auth-S03, REQ-AIGICRM-security-auth-S04, REQ-AIGICRM-security-auth-S05, REQ-AIGICRM-requirements-S01
- 关联裁决/差异：DEC-AIGICRM-016, DEC-AIGICRM-039, DEC-AIGICRM-040
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-DASH-001 工作台

#### A. 标识

- Epic：工作台是经营入口：客户/提醒/任务/审批/统计一屏
- 模块 / 子模块 / 菜单 / 页面 / 入口：工作台 / — / 工作台 / PC /dashboard；小程序 home / 场景 DASH-01
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 DASH-01；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：工作台是经营入口：客户/提醒/任务/审批/统计一屏
- 用户价值：登录用户 能完成“打开工作台”，得到“返回统计卡、快捷入口、待办/待审批计数；无权限的卡片不显示”。
- 业务价值：全局主链：统计/工作台
- 不做的代价：PC/MP 面板差异需产品确认（DEC-038）
- 成功指标：返回统计卡、快捷入口、待办/待审批计数；无权限的卡片不显示（可观测性待补）
- 需求意图：打开工作台
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：登录用户
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：reminder:view, statistics:view, task:view
- 数据范围：按登录人权限 + 7 档范围
- 对象/行级授权：聚合视图（按模块）
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：statistics:view（PC）；MP 另需 task:view/reminder:view 加载对应卡片
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：reminder:view, statistics:view, task:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：打开工作台
- API：见 K（模块端点数 0，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：打开工作台
2. 系统：按当前用户数据范围聚合客户/保护期/到期/任务/提醒/待审批
3. 系统：PC 有团队动态/待审批面板，MP 有个人统计/待办/临期
4. 系统：返回统计卡、快捷入口、待办/待审批计数；无权限的卡片不显示

#### G. 备选流程

- A1：角色差异 → admin 看全量；总监看组织集；行政看 office；销售员看 team；面板集合 PC/MP 不同
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：无显式状态迁移（以 F 的行为为准）
- 写表/字段：见 J
- 事件/消息：审批待办计数；提醒角标；无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：审批待办计数；提醒角标；无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| — | — | — | — | — | — | 无实体字段记录 |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| — | — | — | — | — | — | — | — | — |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /dashboard；小程序 home
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；statistics:view（PC）；MP 另需 task:view/reminder:view 加载对应卡片
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 打开工作台 | 登录用户 | 站内/页面状态 | 审批待办计数；提醒角标；无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given statistics:view（PC）；MP 另需 task:view/reminder:view 加载对应卡片 When 打开工作台 Then 返回统计卡、快捷入口、待办/待审批计数；无权限的卡片不显示
- 权限：Given 无权限/超范围 When 打开工作台 Then 403/400，不泄露对象数据
- 边界：Given PC/MP 面板差异需产品确认（DEC-038） When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：PC/MP 面板差异需产品确认（DEC-038） → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-038 工作台跨端范围与权限诊断覆盖（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：StatisticsQueryService；dashboard/index.vue；home/index.js；ReminderController；TaskController
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：全局主链：统计/工作台
- 关联需求：REQ-AIGICRM-requirements-S06, REQ-AIGICRM-invariants-S12, REQ-AIGICRM-task-S04, REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S01
- 关联裁决/差异：DEC-AIGICRM-038
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-CUST-001 客户列表

#### A. 标识

- Epic：客户资源公司化：负责人制+保护期+公海回收
- 模块 / 子模块 / 菜单 / 页面 / 入口：客户管理 / — / 客户列表 / PC /customer；小程序 customer/index / 场景 CUST-01
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 CUST-01；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：客户资源公司化：负责人制+保护期+公海回收
- 用户价值：销售员/总监/行政/admin 能完成“打开列表，输入关键词/行业/部门/状态/保护期筛选，点查询/导出”，得到“返回分页列表、统计卡、行按钮权限；导出 Excel；越权返回空/403”。
- 业务价值：客户获客→经营→保护期→公海
- 不做的代价：导出 5万行静默截断（DEC-035）；范围/按钮一致性
- 成功指标：返回分页列表、统计卡、行按钮权限；导出 Excel；越权返回空/403（可观测性待补）
- 需求意图：打开列表，输入关键词/行业/部门/状态/保护期筛选，点查询/导出
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：销售员/总监/行政/admin
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：customer:export, customer:view
- 数据范围：7 档 + 集团边界 + 负责人/分享/公海对象授权
- 对象/行级授权：负责人/分享关系/公海池行
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：customer:view；数据范围（7档）+集团租户；导出另需 customer:export
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：customer:export, customer:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：打开列表，输入关键词/行业/部门/状态/保护期筛选，点查询/导出
- API：见 K（模块端点数 38，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：打开列表，输入关键词/行业/部门/状态/保护期筛选，点查询/导出
2. 系统：服务端分页+筛选
3. 系统：统计卡/列表/导出同口径
4. 系统：范围在 SQL 层应用
5. 系统：导出>5万行截断只记日志
6. 系统：返回分页列表、统计卡、行按钮权限；导出 Excel；越权返回空/403

#### G. 备选流程

- A1：角色差异 → admin 全量；总监 custom；行政 office；销售员 team；行按钮还受对象权限
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：客户 biz_customer.status normal → warning（触发：到期日进入30天窗口/每日任务；副作用：生成临期提醒）
- 状态机：客户 biz_customer.status warning → expired（触发：到期日<=今天/每日任务；副作用：protection_status=expired；池行available）
- 状态机：客户 biz_customer.status expired → sea（触发：释放/到期入池；副作用：池行available；客户status=sea）
- 写表/字段：biz_contact, biz_customer, biz_customer_event, biz_customer_indicator
- 事件/消息：无
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：无

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_contact | id, customer_id, name, position, phone, remark, created_at, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer | id, customer_code, customer_name, name_norm, dup_exempt, deleted_at, deleted_by, deleted_reason | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer_event | id, customer_id, event_type, event_date, detail, old_value, new_value, created_by | Long | NOT NULL AUTO_INCREMENT PRIMARY KEY | — | — | 客户生命线事件(2026-11-02 裁决D: "客户日期需要记录追踪,后期能看… |
| biz_customer_indicator | id, customer_id, relationship_score, indicator_02, indicator_03, indicator_04, indicator_05, indicator_06 | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer_log | id, customer_id, user_id, log_type, content, created_at, user_name | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/customer/list | customer:view | customerService.pageList |  | Result<IPage<BizCustomer>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/list/counts-by-filter | customer:view | customerService.countByDevType |  | Result<Map<String, Long>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/list/counts | customer:view | customerService.listScopeCounts |  | Result<Map<String, Long>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/export | customer:export | customerService.exportList |  | void | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/group-names | customer:add\|customer:edit | customerService.listGroupNames |  | Result<List<String>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/{id} | customer:view | accessService.assertCanView | @PathVariable Long id | Result<BizCustomer> | 未标注 | 未标注 | 未标注 |
| POST | /api/customer/add | customer:add | customerService.create | @RequestBody BizCustomer customer | Result<Long> | 未标注 | 未标注 | 未标注 |
| PUT | /api/customer/{id} | customer:edit | accessService.assertCanEdit | @PathVariable Long id, @RequestBody BizCustomer cu… | Result<Void> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /customer；小程序 customer/index
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；customer:view；数据范围（7档）+集团租户；导出另需 customer:export
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 打开列表，输入关键词/行业/部门/状态/保护期筛选，点查询/导出 | 销售员/总监/行政/admin | 站内/页面状态 | 无 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given customer:view；数据范围（7档）+集团租户；导出另需 customer:export When 打开列表，输入关键词/行业/部门/状态/保护期筛选，点查询/导出 Then 返回分页列表、统计卡、行按钮权限；导出 Excel；越权返回空/403
- 权限：Given 无权限/超范围 When 打开列表，输入关键词/行业/部门/状态/保护期筛选，点查询/导出 Then 403/400，不泄露对象数据
- 边界：Given 导出 5万行静默截断（DEC-035）；范围/按钮一致性 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：导出 5万行静默截断（DEC-035）；范围/按钮一致性 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-011 客户新增表单（decided）
- 关联裁决：DEC-AIGICRM-012 客户别名/集团名语义（decided）
- 关联裁决：DEC-AIGICRM-013 客户保护期规则（decided）
- 关联裁决：DEC-AIGICRM-014 客户状态建模（decided）
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-017 小程序已打开页面权限撤销响应（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：CustomerController.java:/list,/export；CustomerService；CustomerQueryService；customer/list.vue
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：客户获客→经营→保护期→公海
- 关联需求：REQ-AIGICRM-requirements-S05, REQ-AIGICRM-customer-lifecycle-S01, REQ-AIGICRM-customer-lifecycle-S02, REQ-AIGICRM-customer-lifecycle-S03, REQ-AIGICRM-customer-lifecycle-S04, REQ-AIGICRM-customer-lifecycle-S05
- 关联裁决/差异：DEC-AIGICRM-011, DEC-AIGICRM-012, DEC-AIGICRM-013, DEC-AIGICRM-014, DEC-AIGICRM-015, DEC-AIGICRM-017
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-CUST-002 新增客户

#### A. 标识

- Epic：客户资源公司化：负责人制+保护期+公海回收
- 模块 / 子模块 / 菜单 / 页面 / 入口：客户管理 / — / 新增客户 / PC /customer/add；小程序 customer/form / 场景 CUST-02
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 CUST-02；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：客户资源公司化：负责人制+保护期+公海回收
- 用户价值：销售员/总监/行政/admin（持 customer:add） 能完成“点“+ 新客户”→填客户全称/开发类型/行业/负责人/区域/联系人→提交”，得到“成功 Result.ok(id)，回列表/详情；重名/缺名 400；无权限 403”。
- 业务价值：客户获客→经营→保护期
- 不做的代价：导入模板少第四类型/最近开票日清空/超限部分提交（DEC-032/033）
- 成功指标：成功 Result.ok(id)，回列表/详情；重名/缺名 400；无权限 403（可观测性待补）
- 需求意图：点“+ 新客户”→填客户全称/开发类型/行业/负责人/区域/联系人→提交
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：销售员/总监/行政/admin（持 customer:add）
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：customer:add, customer:date:edit
- 数据范围：7 档 + 集团边界 + 负责人/分享/公海对象授权
- 对象/行级授权：负责人/分享关系/公海池行
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：customer:add；负责人/部门在可管理范围；集团边界；注册日字段码 customer:date:edit
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：customer:add, customer:date:edit
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：点“+ 新客户”→填客户全称/开发类型/行业/负责人/区域/联系人→提交
- API：见 K（模块端点数 38，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：点“+ 新客户”→填客户全称/开发类型/行业/负责人/区域/联系人→提交
2. 系统：名称非空
3. 系统：归一化查重
4. 系统：生成客户编码
5. 系统：负责人部门同步
6. 系统：注册日空则当天
7. 系统：保护期 365/180
8. 系统：status normal/protection active
9. 系统：写 created 事件+审计
10. 系统：成功 Result.ok(id)，回列表/详情；重名/缺名 400；无权限 403

#### G. 备选流程

- A1：角色差异 → 所有持码角色可建；建后可见性由负责人/部门/分享/范围决定；admin 动作码仍需
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：客户 biz_customer.status normal → warning（触发：到期日进入30天窗口/每日任务；副作用：生成临期提醒）
- 状态机：客户 biz_customer.status warning → expired（触发：到期日<=今天/每日任务；副作用：protection_status=expired；池行available）
- 状态机：客户 biz_customer.status expired → sea（触发：释放/到期入池；副作用：池行available；客户status=sea）
- 写表/字段：biz_contact, biz_customer, biz_customer_event, biz_customer_indicator
- 事件/消息：无审批/无通知；导入时缺注册日按行 warning
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：无审批/无通知；导入时缺注册日按行 warning

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_contact | id, customer_id, name, position, phone, remark, created_at, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer | id, customer_code, customer_name, name_norm, dup_exempt, deleted_at, deleted_by, deleted_reason | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer_event | id, customer_id, event_type, event_date, detail, old_value, new_value, created_by | Long | NOT NULL AUTO_INCREMENT PRIMARY KEY | — | — | 客户生命线事件(2026-11-02 裁决D: "客户日期需要记录追踪,后期能看… |
| biz_customer_indicator | id, customer_id, relationship_score, indicator_02, indicator_03, indicator_04, indicator_05, indicator_06 | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer_log | id, customer_id, user_id, log_type, content, created_at, user_name | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| POST | /api/customer/add | customer:add | customerService.create | @RequestBody BizCustomer customer | Result<Long> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/list | customer:view | customerService.pageList |  | Result<IPage<BizCustomer>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/list/counts-by-filter | customer:view | customerService.countByDevType |  | Result<Map<String, Long>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/list/counts | customer:view | customerService.listScopeCounts |  | Result<Map<String, Long>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/group-names | customer:add\|customer:edit | customerService.listGroupNames |  | Result<List<String>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/{id} | customer:view | accessService.assertCanView | @PathVariable Long id | Result<BizCustomer> | 未标注 | 未标注 | 未标注 |
| PUT | /api/customer/{id} | customer:edit | accessService.assertCanEdit | @PathVariable Long id, @RequestBody BizCustomer cu… | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/customer/full | customer:add | customerService.createWithIndicator | @RequestBody CustomerWithIndicatorRequest body, | Result<Long> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /customer/add；小程序 customer/form
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；customer:add；负责人/部门在可管理范围；集团边界；注册日字段码 customer:date:edit
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 点“+ 新客户”→填客户全称/开发类型/行业/负责人/区域/联系人→提交 | 销售员/总监/行政/admin（持 customer:add… | 站内/页面状态 | 无审批/无通知；导入时缺注册日按行 warning | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given customer:add；负责人/部门在可管理范围；集团边界；注册日字段码 customer:date:edit When 点“+ 新客户”→填客户全称/开发类型/行业/负责人/区域/联系人→提交 Then 成功 Result.ok(id)，回列表/详情；重名/缺名 400；无权限 403
- 权限：Given 无权限/超范围 When 点“+ 新客户”→填客户全称/开发类型/行业/负责人/区域/联系人→提交 Then 403/400，不泄露对象数据
- 边界：Given 导入模板少第四类型/最近开票日清空/超限部分提交（DEC-032/033） When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：导入模板少第四类型/最近开票日清空/超限部分提交（DEC-032/033） → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-011 客户新增表单（decided）
- 关联裁决：DEC-AIGICRM-012 客户别名/集团名语义（decided）
- 关联裁决：DEC-AIGICRM-013 客户保护期规则（decided）
- 关联裁决：DEC-AIGICRM-014 客户状态建模（decided）
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-017 小程序已打开页面权限撤销响应（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：CustomerController.java:175 create；CustomerService.create；CustomerWriteService；BizCustomer/BizCustomerEvent
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：客户获客→经营→保护期
- 关联需求：REQ-AIGICRM-requirements-S05, REQ-AIGICRM-customer-lifecycle-S01, REQ-AIGICRM-customer-lifecycle-S02, REQ-AIGICRM-customer-lifecycle-S03, REQ-AIGICRM-customer-lifecycle-S04, REQ-AIGICRM-customer-lifecycle-S05
- 关联裁决/差异：DEC-AIGICRM-011, DEC-AIGICRM-012, DEC-AIGICRM-013, DEC-AIGICRM-014, DEC-AIGICRM-015, DEC-AIGICRM-017
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-CUST-003 客户详情

#### A. 标识

- Epic：客户资源公司化：负责人制+保护期+公海回收
- 模块 / 子模块 / 菜单 / 页面 / 入口：客户管理 / — / 客户详情 / PC customer/detail；小程序 customer/detail / 场景 CUST-03
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 CUST-03；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：客户资源公司化：负责人制+保护期+公海回收
- 用户价值：客户可见人 能完成“打开详情→看联系人/跟进/时间线/指标/客情/财务/分享”，得到“返回详情 JSON 与按钮权限；越权 404；子资源按权限隐藏”。
- 业务价值：客户获客→经营→保护期
- 不做的代价：跟进日志长度/跨端任务（DEC-036/037）
- 成功指标：返回详情 JSON 与按钮权限；越权 404；子资源按权限隐藏（可观测性待补）
- 需求意图：打开详情→看联系人/跟进/时间线/指标/客情/财务/分享
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：客户可见人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：contact:view, customer:view
- 数据范围：7 档 + 集团边界 + 负责人/分享/公海对象授权
- 对象/行级授权：负责人/分享关系/公海池行
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：customer:view + 客户对象可见性；子资源另需 contact:view 等
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：contact:view, customer:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：打开详情→看联系人/跟进/时间线/指标/客情/财务/分享
- API：见 K（模块端点数 38，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：打开详情→看联系人/跟进/时间线/指标/客情/财务/分享
2. 系统：详情聚合主档/联系人/财务阶段额/五项指标/跟进日志/事件时间线/分享/生命周期动作
3. 系统：无权限 404 不泄露
4. 系统：返回详情 JSON 与按钮权限；越权 404；子资源按权限隐藏

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员可见范围不同；行按钮按权限/对象规则
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：客户 biz_customer.status normal → warning（触发：到期日进入30天窗口/每日任务；副作用：生成临期提醒）
- 状态机：客户 biz_customer.status warning → expired（触发：到期日<=今天/每日任务；副作用：protection_status=expired；池行available）
- 状态机：客户 biz_customer.status expired → sea（触发：释放/到期入池；副作用：池行available；客户status=sea）
- 写表/字段：biz_contact, biz_customer, biz_customer_event, biz_customer_indicator
- 事件/消息：分享/转移产生提醒或待办；无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：分享/转移产生提醒或待办；无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_contact | id, customer_id, name, position, phone, remark, created_at, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer | id, customer_code, customer_name, name_norm, dup_exempt, deleted_at, deleted_by, deleted_reason | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer_event | id, customer_id, event_type, event_date, detail, old_value, new_value, created_by | Long | NOT NULL AUTO_INCREMENT PRIMARY KEY | — | — | 客户生命线事件(2026-11-02 裁决D: "客户日期需要记录追踪,后期能看… |
| biz_customer_indicator | id, customer_id, relationship_score, indicator_02, indicator_03, indicator_04, indicator_05, indicator_06 | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer_log | id, customer_id, user_id, log_type, content, created_at, user_name | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/customer/list | customer:view | customerService.pageList |  | Result<IPage<BizCustomer>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/list/counts-by-filter | customer:view | customerService.countByDevType |  | Result<Map<String, Long>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/list/counts | customer:view | customerService.listScopeCounts |  | Result<Map<String, Long>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/group-names | customer:add\|customer:edit | customerService.listGroupNames |  | Result<List<String>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/{id} | customer:view | accessService.assertCanView | @PathVariable Long id | Result<BizCustomer> | 未标注 | 未标注 | 未标注 |
| POST | /api/customer/add | customer:add | customerService.create | @RequestBody BizCustomer customer | Result<Long> | 未标注 | 未标注 | 未标注 |
| PUT | /api/customer/{id} | customer:edit | accessService.assertCanEdit | @PathVariable Long id, @RequestBody BizCustomer cu… | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/customer/full | customer:add | customerService.createWithIndicator | @RequestBody CustomerWithIndicatorRequest body, | Result<Long> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC customer/detail；小程序 customer/detail
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；customer:view + 客户对象可见性；子资源另需 contact:view 等
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 打开详情→看联系人/跟进/时间线/指标/客情/财务/分享 | 客户可见人 | 站内/页面状态 | 分享/转移产生提醒或待办；无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given customer:view + 客户对象可见性；子资源另需 contact:view 等 When 打开详情→看联系人/跟进/时间线/指标/客情/财务/分享 Then 返回详情 JSON 与按钮权限；越权 404；子资源按权限隐藏
- 权限：Given 无权限/超范围 When 打开详情→看联系人/跟进/时间线/指标/客情/财务/分享 Then 403/400，不泄露对象数据
- 边界：Given 跟进日志长度/跨端任务（DEC-036/037） When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：跟进日志长度/跨端任务（DEC-036/037） → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-011 客户新增表单（decided）
- 关联裁决：DEC-AIGICRM-012 客户别名/集团名语义（decided）
- 关联裁决：DEC-AIGICRM-013 客户保护期规则（decided）
- 关联裁决：DEC-AIGICRM-014 客户状态建模（decided）
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-017 小程序已打开页面权限撤销响应（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：CustomerController.java:GET /{id}；CustomerAccessService.assertCanView；CustomerService；detail.vue
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：客户获客→经营→保护期
- 关联需求：REQ-AIGICRM-requirements-S05, REQ-AIGICRM-customer-lifecycle-S01, REQ-AIGICRM-customer-lifecycle-S02, REQ-AIGICRM-customer-lifecycle-S03, REQ-AIGICRM-customer-lifecycle-S04, REQ-AIGICRM-customer-lifecycle-S05
- 关联裁决/差异：DEC-AIGICRM-011, DEC-AIGICRM-012, DEC-AIGICRM-013, DEC-AIGICRM-014, DEC-AIGICRM-015, DEC-AIGICRM-017
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-CUST-004 财务/指标/客情

#### A. 标识

- Epic：客户资源公司化：负责人制+保护期+公海回收
- 模块 / 子模块 / 菜单 / 页面 / 入口：客户管理 / — / 财务/指标/客情 / PC 客户详情财务页签/指标页签；小程序 finance / 场景 CUST-04
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 CUST-04；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：客户资源公司化：负责人制+保护期+公海回收
- 用户价值：客户可见/可编辑人 能完成“录 H1/H2/FY 开票/回款；维护五项指标/客情评分”，得到“成功刷新详情/统计；金额非法 400；越权 403”。
- 业务价值：客户经营→保护期→提醒
- 不做的代价：360 vs 365 文档冲突（DEC-013）；历史逐笔只读
- 成功指标：成功刷新详情/统计；金额非法 400；越权 403（可观测性待补）
- 需求意图：录 H1/H2/FY 开票/回款；维护五项指标/客情评分
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：客户可见/可编辑人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：customer:edit, customer:finance:edit, customer:view, finance:view
- 数据范围：7 档 + 集团边界 + 负责人/分享/公海对象授权
- 对象/行级授权：负责人/分享关系/公海池行
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：customer:view+finance:view；编辑 customer:finance:edit 或 customer:edit+finance:view；指标 customer:edit
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：customer:edit, customer:finance:edit, customer:view, finance:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：录 H1/H2/FY 开票/回款；维护五项指标/客情评分
- API：见 K（模块端点数 38，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：录 H1/H2/FY 开票/回款；维护五项指标/客情评分
2. 系统：阶段金额保存
3. 系统：年度金额判核心类型
4. 系统：开票额>0 推进最近开票日
5. 系统：重算保护期
6. 系统：清旧提醒/重建
7. 系统：客情 0-3 保存后重算核心三态
8. 系统：成功刷新详情/统计；金额非法 400；越权 403

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员按客户范围；财务码可单独授权
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：客户 biz_customer.status normal → warning（触发：到期日进入30天窗口/每日任务；副作用：生成临期提醒）
- 状态机：客户 biz_customer.status warning → expired（触发：到期日<=今天/每日任务；副作用：protection_status=expired；池行available）
- 状态机：客户 biz_customer.status expired → sea（触发：释放/到期入池；副作用：池行available；客户status=sea）
- 写表/字段：biz_contact, biz_customer, biz_customer_event, biz_customer_indicator
- 事件/消息：财务变化触发提醒重建；无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：财务变化触发提醒重建；无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_contact | id, customer_id, name, position, phone, remark, created_at, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer | id, customer_code, customer_name, name_norm, dup_exempt, deleted_at, deleted_by, deleted_reason | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer_event | id, customer_id, event_type, event_date, detail, old_value, new_value, created_by | Long | NOT NULL AUTO_INCREMENT PRIMARY KEY | — | — | 客户生命线事件(2026-11-02 裁决D: "客户日期需要记录追踪,后期能看… |
| biz_customer_indicator | id, customer_id, relationship_score, indicator_02, indicator_03, indicator_04, indicator_05, indicator_06 | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer_log | id, customer_id, user_id, log_type, content, created_at, user_name | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/customer/list | customer:view | customerService.pageList |  | Result<IPage<BizCustomer>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/list/counts-by-filter | customer:view | customerService.countByDevType |  | Result<Map<String, Long>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/list/counts | customer:view | customerService.listScopeCounts |  | Result<Map<String, Long>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/group-names | customer:add\|customer:edit | customerService.listGroupNames |  | Result<List<String>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/{id} | customer:view | accessService.assertCanView | @PathVariable Long id | Result<BizCustomer> | 未标注 | 未标注 | 未标注 |
| POST | /api/customer/add | customer:add | customerService.create | @RequestBody BizCustomer customer | Result<Long> | 未标注 | 未标注 | 未标注 |
| PUT | /api/customer/{id} | customer:edit | accessService.assertCanEdit | @PathVariable Long id, @RequestBody BizCustomer cu… | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/customer/full | customer:add | customerService.createWithIndicator | @RequestBody CustomerWithIndicatorRequest body, | Result<Long> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC 客户详情财务页签/指标页签；小程序 finance
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；customer:view+finance:view；编辑 customer:finance:edit 或 customer:edit+finance:view…
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 录 H1/H2/FY 开票/回款；维护五项指标/客情评分 | 客户可见/可编辑人 | 站内/页面状态 | 财务变化触发提醒重建；无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given customer:view+finance:view；编辑 customer:finance:edit 或 customer:edit+finance:view；指标 customer:edit When 录 H1/H2/FY 开票/回款；维护五项指标/客情评分 Then 成功刷新详情/统计；金额非法 400；越权 403
- 权限：Given 无权限/超范围 When 录 H1/H2/FY 开票/回款；维护五项指标/客情评分 Then 403/400，不泄露对象数据
- 边界：Given 360 vs 365 文档冲突（DEC-013）；历史逐笔只读 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：360 vs 365 文档冲突（DEC-013）；历史逐笔只读 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-011 客户新增表单（decided）
- 关联裁决：DEC-AIGICRM-012 客户别名/集团名语义（decided）
- 关联裁决：DEC-AIGICRM-013 客户保护期规则（decided）
- 关联裁决：DEC-AIGICRM-014 客户状态建模（decided）
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-017 小程序已打开页面权限撤销响应（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：CustomerController.java:/stage-amounts；CustomerFinanceService；CustomerIndicatorService；FinanceTab.vue
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：客户经营→保护期→提醒
- 关联需求：REQ-AIGICRM-requirements-S05, REQ-AIGICRM-customer-lifecycle-S01, REQ-AIGICRM-customer-lifecycle-S02, REQ-AIGICRM-customer-lifecycle-S03, REQ-AIGICRM-customer-lifecycle-S04, REQ-AIGICRM-customer-lifecycle-S05
- 关联裁决/差异：DEC-AIGICRM-011, DEC-AIGICRM-012, DEC-AIGICRM-013, DEC-AIGICRM-014, DEC-AIGICRM-015, DEC-AIGICRM-017
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-CUST-005 编辑客户/字段权限

#### A. 标识

- Epic：客户资源公司化：负责人制+保护期+公海回收
- 模块 / 子模块 / 菜单 / 页面 / 入口：客户管理 / — / 编辑客户/字段权限 / PC customer/edit；小程序 customer/form / 场景 CUST-05
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 CUST-05；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：客户资源公司化：负责人制+保护期+公海回收
- 用户价值：客户可编辑人 能完成“改客户资料；改注册日/最近开票日”，得到“成功刷新；缺字段码 400 FIELD_PERM_REQUIRED；越权 403”。
- 业务价值：客户经营
- 不做的代价：字段权限/公海编辑边界
- 成功指标：成功刷新；缺字段码 400 FIELD_PERM_REQUIRED；越权 403（可观测性待补）
- 需求意图：改客户资料；改注册日/最近开票日
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：客户可编辑人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：customer:date:edit, customer:edit, customer:invoice-date:edit
- 数据范围：7 档 + 集团边界 + 负责人/分享/公海对象授权
- 对象/行级授权：负责人/分享关系/公海池行
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：customer:edit；注册日 customer:date:edit；最近开票日 customer:invoice-date:edit；公海客户禁改 owner/status
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：customer:date:edit, customer:edit, customer:invoice-date:edit
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：改客户资料；改注册日/最近开票日
- API：见 K（模块端点数 38，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：改客户资料；改注册日/最近开票日
2. 系统：服务端重读客户
3. 系统：校验可编辑范围
4. 系统：名称查重
5. 系统：冻结系统派生字段
6. 系统：字段码校验
7. 系统：部门同步
8. 系统：写审计
9. 系统：成功刷新；缺字段码 400 FIELD_PERM_REQUIRED；越权 403

#### G. 备选流程

- A1：角色差异 → admin 可全量但字段码仍要；总监/行政/销售员按范围+字段码；公海客户只能走捞取/释放
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：客户 biz_customer.status normal → warning（触发：到期日进入30天窗口/每日任务；副作用：生成临期提醒）
- 状态机：客户 biz_customer.status warning → expired（触发：到期日<=今天/每日任务；副作用：protection_status=expired；池行available）
- 状态机：客户 biz_customer.status expired → sea（触发：释放/到期入池；副作用：池行available；客户status=sea）
- 写表/字段：biz_contact, biz_customer, biz_customer_event, biz_customer_indicator
- 事件/消息：无
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：无

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_contact | id, customer_id, name, position, phone, remark, created_at, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer | id, customer_code, customer_name, name_norm, dup_exempt, deleted_at, deleted_by, deleted_reason | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer_event | id, customer_id, event_type, event_date, detail, old_value, new_value, created_by | Long | NOT NULL AUTO_INCREMENT PRIMARY KEY | — | — | 客户生命线事件(2026-11-02 裁决D: "客户日期需要记录追踪,后期能看… |
| biz_customer_indicator | id, customer_id, relationship_score, indicator_02, indicator_03, indicator_04, indicator_05, indicator_06 | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer_log | id, customer_id, user_id, log_type, content, created_at, user_name | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/customer/list | customer:view | customerService.pageList |  | Result<IPage<BizCustomer>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/list/counts-by-filter | customer:view | customerService.countByDevType |  | Result<Map<String, Long>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/list/counts | customer:view | customerService.listScopeCounts |  | Result<Map<String, Long>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/group-names | customer:add\|customer:edit | customerService.listGroupNames |  | Result<List<String>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/{id} | customer:view | accessService.assertCanView | @PathVariable Long id | Result<BizCustomer> | 未标注 | 未标注 | 未标注 |
| POST | /api/customer/add | customer:add | customerService.create | @RequestBody BizCustomer customer | Result<Long> | 未标注 | 未标注 | 未标注 |
| PUT | /api/customer/{id} | customer:edit | accessService.assertCanEdit | @PathVariable Long id, @RequestBody BizCustomer cu… | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/customer/full | customer:add | customerService.createWithIndicator | @RequestBody CustomerWithIndicatorRequest body, | Result<Long> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC customer/edit；小程序 customer/form
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；customer:edit；注册日 customer:date:edit；最近开票日 customer:invoice-date:edit；公海客户禁改 own…
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 改客户资料；改注册日/最近开票日 | 客户可编辑人 | 站内/页面状态 | 无 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given customer:edit；注册日 customer:date:edit；最近开票日 customer:invoice-date:edit；公海客户禁改 owner/status When 改客户资料；改注册日/最近开票日 Then 成功刷新；缺字段码 400 FIELD_PERM_REQUIRED；越权 403
- 权限：Given 无权限/超范围 When 改客户资料；改注册日/最近开票日 Then 403/400，不泄露对象数据
- 边界：Given 字段权限/公海编辑边界 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：字段权限/公海编辑边界 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-011 客户新增表单（decided）
- 关联裁决：DEC-AIGICRM-012 客户别名/集团名语义（decided）
- 关联裁决：DEC-AIGICRM-013 客户保护期规则（decided）
- 关联裁决：DEC-AIGICRM-014 客户状态建模（decided）
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-017 小程序已打开页面权限撤销响应（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：CustomerController.java:PUT /{id}/full；CustomerWriteService；FieldPermissionService；add.vue
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：客户经营
- 关联需求：REQ-AIGICRM-requirements-S05, REQ-AIGICRM-customer-lifecycle-S01, REQ-AIGICRM-customer-lifecycle-S02, REQ-AIGICRM-customer-lifecycle-S03, REQ-AIGICRM-customer-lifecycle-S04, REQ-AIGICRM-customer-lifecycle-S05
- 关联裁决/差异：DEC-AIGICRM-011, DEC-AIGICRM-012, DEC-AIGICRM-013, DEC-AIGICRM-014, DEC-AIGICRM-015, DEC-AIGICRM-017
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-CUST-006 转移客户

#### A. 标识

- Epic：客户转移必须走审批，不能由普通编辑直改负责人
- 模块 / 子模块 / 菜单 / 页面 / 入口：客户管理 / — / 转移客户 / PC 客户详情 InfoTab 弹窗；MP 审批页展示 / 场景 CUST-06
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 CUST-06；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：客户转移必须走审批，不能由普通编辑直改负责人
- 用户价值：发起：销售员（customer:edit+approval:view）；审批人：节点配置 能完成“点“转移客户”→选接收人→提交转移审批”，得到“提交成功提示“已提交审批”；审批人待审批出现；通过后 owner/dept/transfer_date 更新；驳回退回”。
- 业务价值：客户转移；客户全生命周期
- 不做的代价：审批空范围 P1 DEC-024；跨端 BLOCKED；转移发起 PC-only；审批消息缺失
- 成功指标：提交成功提示“已提交审批”；审批人待审批出现；通过后 owner/dept/transfer_date 更新；驳回退回（可观测性待补）
- 需求意图：点“转移客户”→选接收人→提交转移审批
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：发起：销售员（customer:edit+approval:view）；审批人：节点配置
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：approval:view, customer:edit
- 数据范围：7 档 + 集团边界 + 负责人/分享/公海对象授权
- 对象/行级授权：负责人/分享关系/公海池行
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：客户可编辑；非公海池；接收人在册/启用/同集团
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：approval:view, customer:edit
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：点“转移客户”→选接收人→提交转移审批
- API：见 K（模块端点数 38，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：点“转移客户”→选接收人→提交转移审批
2. 系统：validateTransferSubmit
3. 系统：创建 transfer 审批（P2026-NNN,reviewing）
4. 系统：实例化节点
5. 系统：当前节点 pending
6. 系统：提交成功提示“已提交审批”；审批人待审批出现；通过后 owner/dept/transfer_date 更新；驳回退回

#### G. 备选流程

- A1：角色差异 → 销售员只能发起自己可见/可编辑客户；审批人只看自己节点；admin 可跨集团但需码；总监按 custom 看下级
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：客户 biz_customer.status normal → warning（触发：到期日进入30天窗口/每日任务；副作用：生成临期提醒）
- 状态机：客户 biz_customer.status warning → expired（触发：到期日<=今天/每日任务；副作用：protection_status=expired；池行available）
- 状态机：客户 biz_customer.status expired → sea（触发：释放/到期入池；副作用：池行available；客户status=sea）
- 写表/字段：biz_contact, biz_customer, biz_customer_event, biz_customer_indicator
- 事件/消息：审批人待办（无站内信/推送）；申请人看审批状态
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：审批人待办（无站内信/推送）；申请人看审批状态

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_contact | id, customer_id, name, position, phone, remark, created_at, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer | id, customer_code, customer_name, name_norm, dup_exempt, deleted_at, deleted_by, deleted_reason | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer_event | id, customer_id, event_type, event_date, detail, old_value, new_value, created_by | Long | NOT NULL AUTO_INCREMENT PRIMARY KEY | — | — | 客户生命线事件(2026-11-02 裁决D: "客户日期需要记录追踪,后期能看… |
| biz_customer_indicator | id, customer_id, relationship_score, indicator_02, indicator_03, indicator_04, indicator_05, indicator_06 | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer_log | id, customer_id, user_id, log_type, content, created_at, user_name | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/customer/list | customer:view | customerService.pageList |  | Result<IPage<BizCustomer>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/list/counts-by-filter | customer:view | customerService.countByDevType |  | Result<Map<String, Long>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/list/counts | customer:view | customerService.listScopeCounts |  | Result<Map<String, Long>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/group-names | customer:add\|customer:edit | customerService.listGroupNames |  | Result<List<String>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/{id} | customer:view | accessService.assertCanView | @PathVariable Long id | Result<BizCustomer> | 未标注 | 未标注 | 未标注 |
| POST | /api/customer/add | customer:add | customerService.create | @RequestBody BizCustomer customer | Result<Long> | 未标注 | 未标注 | 未标注 |
| PUT | /api/customer/{id} | customer:edit | accessService.assertCanEdit | @PathVariable Long id, @RequestBody BizCustomer cu… | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/customer/full | customer:add | customerService.createWithIndicator | @RequestBody CustomerWithIndicatorRequest body, | Result<Long> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC 客户详情 InfoTab 弹窗；MP 审批页展示
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；客户可编辑；非公海池；接收人在册/启用/同集团
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 点“转移客户”→选接收人→提交转移审批 | 发起：销售员（customer:edit+approval:… | 站内/页面状态 | 审批人待办（无站内信/推送）；申请人看审批状态 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given 客户可编辑；非公海池；接收人在册/启用/同集团 When 点“转移客户”→选接收人→提交转移审批 Then 提交成功提示“已提交审批”；审批人待审批出现；通过后 owner/dept/transfer_date 更新；驳回退回
- 权限：Given 无权限/超范围 When 点“转移客户”→选接收人→提交转移审批 Then 403/400，不泄露对象数据
- 边界：Given 审批空范围 P1 DEC-024；跨端 BLOCKED；转移发起 PC-only；审批消息缺失 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：审批空范围 P1 DEC-024；跨端 BLOCKED；转移发起 PC-only；审批消息缺失 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-011 客户新增表单（decided）
- 关联裁决：DEC-AIGICRM-012 客户别名/集团名语义（decided）
- 关联裁决：DEC-AIGICRM-013 客户保护期规则（decided）
- 关联裁决：DEC-AIGICRM-014 客户状态建模（decided）
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-017 小程序已打开页面权限撤销响应（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：InfoTab.vue confirmTransfer；ApprovalController.java:44；ApprovalService.submit:261/validateTransferSubmit:421；applyTransferChange:1032
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：客户转移；客户全生命周期
- 关联需求：REQ-AIGICRM-requirements-S05, REQ-AIGICRM-customer-lifecycle-S01, REQ-AIGICRM-customer-lifecycle-S02, REQ-AIGICRM-customer-lifecycle-S03, REQ-AIGICRM-customer-lifecycle-S04, REQ-AIGICRM-customer-lifecycle-S05
- 关联裁决/差异：DEC-AIGICRM-011, DEC-AIGICRM-012, DEC-AIGICRM-013, DEC-AIGICRM-014, DEC-AIGICRM-015, DEC-AIGICRM-017
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-CUST-007 客户分享

#### A. 标识

- Epic：客户资源公司化：负责人制+保护期+公海回收
- 模块 / 子模块 / 菜单 / 页面 / 入口：客户管理 / — / 客户分享 / PC 客户详情分享；小程序 customer/share / 场景 CUST-07
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 CUST-07；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：客户资源公司化：负责人制+保护期+公海回收
- 用户价值：客户可见人（分享需 customer:edit） 能完成“选集团成员→确认分享→可撤销”，得到“成功提示；接收人列表/详情出现客户；撤销后消失”。
- 业务价值：客户经营
- 不做的代价：撤销清理运行态未测
- 成功指标：成功提示；接收人列表/详情出现客户；撤销后消失（可观测性待补）
- 需求意图：选集团成员→确认分享→可撤销
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：客户可见人（分享需 customer:edit）
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：customer:edit, customer:view
- 数据范围：7 档 + 集团边界 + 负责人/分享/公海对象授权
- 对象/行级授权：负责人/分享关系/公海池行
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：读 customer:view；写 customer:edit；接收人同集团
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：customer:edit, customer:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：选集团成员→确认分享→可撤销
- API：见 K（模块端点数 38，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：选集团成员→确认分享→可撤销
2. 系统：创建分享关系
3. 系统：接收人即时只读可见
4. 系统：生成分享提醒
5. 系统：撤销清理可见/待办
6. 系统：成功提示；接收人列表/详情出现客户；撤销后消失

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员按客户范围；接收人必须集团成员
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：客户 biz_customer.status normal → warning（触发：到期日进入30天窗口/每日任务；副作用：生成临期提醒）
- 状态机：客户 biz_customer.status warning → expired（触发：到期日<=今天/每日任务；副作用：protection_status=expired；池行available）
- 状态机：客户 biz_customer.status expired → sea（触发：释放/到期入池；副作用：池行available；客户status=sea）
- 写表/字段：biz_contact, biz_customer, biz_customer_event, biz_customer_indicator
- 事件/消息：分享提醒；无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：分享提醒；无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_contact | id, customer_id, name, position, phone, remark, created_at, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer | id, customer_code, customer_name, name_norm, dup_exempt, deleted_at, deleted_by, deleted_reason | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer_event | id, customer_id, event_type, event_date, detail, old_value, new_value, created_by | Long | NOT NULL AUTO_INCREMENT PRIMARY KEY | — | — | 客户生命线事件(2026-11-02 裁决D: "客户日期需要记录追踪,后期能看… |
| biz_customer_indicator | id, customer_id, relationship_score, indicator_02, indicator_03, indicator_04, indicator_05, indicator_06 | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer_log | id, customer_id, user_id, log_type, content, created_at, user_name | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/customer/list | customer:view | customerService.pageList |  | Result<IPage<BizCustomer>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/list/counts-by-filter | customer:view | customerService.countByDevType |  | Result<Map<String, Long>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/list/counts | customer:view | customerService.listScopeCounts |  | Result<Map<String, Long>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/group-names | customer:add\|customer:edit | customerService.listGroupNames |  | Result<List<String>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/{id} | customer:view | accessService.assertCanView | @PathVariable Long id | Result<BizCustomer> | 未标注 | 未标注 | 未标注 |
| POST | /api/customer/add | customer:add | customerService.create | @RequestBody BizCustomer customer | Result<Long> | 未标注 | 未标注 | 未标注 |
| PUT | /api/customer/{id} | customer:edit | accessService.assertCanEdit | @PathVariable Long id, @RequestBody BizCustomer cu… | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/customer/full | customer:add | customerService.createWithIndicator | @RequestBody CustomerWithIndicatorRequest body, | Result<Long> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC 客户详情分享；小程序 customer/share
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；读 customer:view；写 customer:edit；接收人同集团
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 选集团成员→确认分享→可撤销 | 客户可见人（分享需 customer:edit） | 站内/页面状态 | 分享提醒；无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given 读 customer:view；写 customer:edit；接收人同集团 When 选集团成员→确认分享→可撤销 Then 成功提示；接收人列表/详情出现客户；撤销后消失
- 权限：Given 无权限/超范围 When 选集团成员→确认分享→可撤销 Then 403/400，不泄露对象数据
- 边界：Given 撤销清理运行态未测 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：撤销清理运行态未测 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-011 客户新增表单（decided）
- 关联裁决：DEC-AIGICRM-012 客户别名/集团名语义（decided）
- 关联裁决：DEC-AIGICRM-013 客户保护期规则（decided）
- 关联裁决：DEC-AIGICRM-014 客户状态建模（decided）
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-017 小程序已打开页面权限撤销响应（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：CustomerContactShareService；CustomerVisibilityService；ReminderService；customer/share
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：客户经营
- 关联需求：REQ-AIGICRM-requirements-S05, REQ-AIGICRM-customer-lifecycle-S01, REQ-AIGICRM-customer-lifecycle-S02, REQ-AIGICRM-customer-lifecycle-S03, REQ-AIGICRM-customer-lifecycle-S04, REQ-AIGICRM-customer-lifecycle-S05
- 关联裁决/差异：DEC-AIGICRM-011, DEC-AIGICRM-012, DEC-AIGICRM-013, DEC-AIGICRM-014, DEC-AIGICRM-015, DEC-AIGICRM-017
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-CUST-008 客户释放

#### A. 标识

- Epic：客户资源公司化：负责人制+保护期+公海回收
- 模块 / 子模块 / 菜单 / 页面 / 入口：客户管理 / — / 客户释放 / PC 客户详情/列表；小程序 customer/detail / 场景 CUST-08
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 CUST-08；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：客户资源公司化：负责人制+保护期+公海回收
- 用户价值：客户可编辑人 能完成“点“释放”→确认入公海”，得到“成功提示；列表/公海出现；负责人/池信息更新”。
- 业务价值：公海回收
- 不做的代价：归档释放 DEC-030 open；配置 API 弱 DEC-007
- 成功指标：成功提示；列表/公海出现；负责人/池信息更新（可观测性待补）
- 需求意图：点“释放”→确认入公海
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：客户可编辑人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：customer:edit
- 数据范围：7 档 + 集团边界 + 负责人/分享/公海对象授权
- 对象/行级授权：负责人/分享关系/公海池行
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：customer:edit；池配置有效；无在途审批；非归档（待裁决）
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：customer:edit
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：点“释放”→确认入公海
- API：见 K（模块端点数 38，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：点“释放”→确认入公海
2. 系统：客户入办事处公海池
3. 系统：池行 available
4. 系统：客户 status sea
5. 系统：清理分享/待办
6. 系统：成功提示；列表/公海出现；负责人/池信息更新

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员按范围；归档客户是否允许释放待裁决
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：客户 biz_customer.status normal → warning（触发：到期日进入30天窗口/每日任务；副作用：生成临期提醒）
- 状态机：客户 biz_customer.status warning → expired（触发：到期日<=今天/每日任务；副作用：protection_status=expired；池行available）
- 状态机：客户 biz_customer.status expired → sea（触发：释放/到期入池；副作用：池行available；客户status=sea）
- 写表/字段：biz_contact, biz_customer, biz_customer_event, biz_customer_indicator
- 事件/消息：无审批（释放本身）；后续捞取走审批
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：无审批（释放本身）；后续捞取走审批

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_contact | id, customer_id, name, position, phone, remark, created_at, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer | id, customer_code, customer_name, name_norm, dup_exempt, deleted_at, deleted_by, deleted_reason | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer_event | id, customer_id, event_type, event_date, detail, old_value, new_value, created_by | Long | NOT NULL AUTO_INCREMENT PRIMARY KEY | — | — | 客户生命线事件(2026-11-02 裁决D: "客户日期需要记录追踪,后期能看… |
| biz_customer_indicator | id, customer_id, relationship_score, indicator_02, indicator_03, indicator_04, indicator_05, indicator_06 | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer_log | id, customer_id, user_id, log_type, content, created_at, user_name | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/customer/list | customer:view | customerService.pageList |  | Result<IPage<BizCustomer>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/list/counts-by-filter | customer:view | customerService.countByDevType |  | Result<Map<String, Long>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/list/counts | customer:view | customerService.listScopeCounts |  | Result<Map<String, Long>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/group-names | customer:add\|customer:edit | customerService.listGroupNames |  | Result<List<String>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/{id} | customer:view | accessService.assertCanView | @PathVariable Long id | Result<BizCustomer> | 未标注 | 未标注 | 未标注 |
| POST | /api/customer/add | customer:add | customerService.create | @RequestBody BizCustomer customer | Result<Long> | 未标注 | 未标注 | 未标注 |
| PUT | /api/customer/{id} | customer:edit | accessService.assertCanEdit | @PathVariable Long id, @RequestBody BizCustomer cu… | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/customer/full | customer:add | customerService.createWithIndicator | @RequestBody CustomerWithIndicatorRequest body, | Result<Long> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC 客户详情/列表；小程序 customer/detail
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；customer:edit；池配置有效；无在途审批；非归档（待裁决）
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 点“释放”→确认入公海 | 客户可编辑人 | 站内/页面状态 | 无审批（释放本身）；后续捞取走审批 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given customer:edit；池配置有效；无在途审批；非归档（待裁决） When 点“释放”→确认入公海 Then 成功提示；列表/公海出现；负责人/池信息更新
- 权限：Given 无权限/超范围 When 点“释放”→确认入公海 Then 403/400，不泄露对象数据
- 边界：Given 归档释放 DEC-030 open；配置 API 弱 DEC-007 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：归档释放 DEC-030 open；配置 API 弱 DEC-007 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-011 客户新增表单（decided）
- 关联裁决：DEC-AIGICRM-012 客户别名/集团名语义（decided）
- 关联裁决：DEC-AIGICRM-013 客户保护期规则（decided）
- 关联裁决：DEC-AIGICRM-014 客户状态建模（decided）
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-017 小程序已打开页面权限撤销响应（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：CustomerController release；SeaService.addToSea；CustomerContactShareService
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：公海回收
- 关联需求：REQ-AIGICRM-requirements-S05, REQ-AIGICRM-customer-lifecycle-S01, REQ-AIGICRM-customer-lifecycle-S02, REQ-AIGICRM-customer-lifecycle-S03, REQ-AIGICRM-customer-lifecycle-S04, REQ-AIGICRM-customer-lifecycle-S05
- 关联裁决/差异：DEC-AIGICRM-011, DEC-AIGICRM-012, DEC-AIGICRM-013, DEC-AIGICRM-014, DEC-AIGICRM-015, DEC-AIGICRM-017
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-CUST-009 客户导入/导出

#### A. 标识

- Epic：客户资源公司化：负责人制+保护期+公海回收
- 模块 / 子模块 / 菜单 / 页面 / 入口：客户管理 / — / 客户导入/导出 / PC 客户列表工具栏 / 场景 CUST-09
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 CUST-09；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：客户资源公司化：负责人制+保护期+公海回收
- 用户价值：持 customer:import/export 的人 能完成“下载模板→填 Excel→导入；列表筛选后导出”，得到“导入返回成功/失败/警告行汇总；导出下载 Excel；超限报错/截断”。
- 业务价值：客户获客
- 不做的代价：模板少第四类型/最近开票日清空/超限部分提交（DEC-032/033）；导出截断（DEC-035）
- 成功指标：导入返回成功/失败/警告行汇总；导出下载 Excel；超限报错/截断（可观测性待补）
- 需求意图：下载模板→填 Excel→导入；列表筛选后导出
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：持 customer:import/export 的人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：customer:import
- 数据范围：7 档 + 集团边界 + 负责人/分享/公海对象授权
- 对象/行级授权：负责人/分享关系/公海池行
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：customer:import/export；模板/行数/文件大小限制；集团边界
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：customer:import
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：下载模板→填 Excel→导入；列表筛选后导出
- API：见 K（模块端点数 38，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：下载模板→填 Excel→导入；列表筛选后导出
2. 系统：导入：xlsx/xls 5MB/5000 行
3. 系统：名称查重
4. 系统：负责人固定导入人
5. 系统：注册日空按当天 warning
6. 系统：导出复用列表范围，>5万行截断
7. 系统：导入返回成功/失败/警告行汇总；导出下载 Excel；超限报错/截断

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员按码+范围；导入负责人固定本人
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：客户 biz_customer.status normal → warning（触发：到期日进入30天窗口/每日任务；副作用：生成临期提醒）
- 状态机：客户 biz_customer.status warning → expired（触发：到期日<=今天/每日任务；副作用：protection_status=expired；池行available）
- 状态机：客户 biz_customer.status expired → sea（触发：释放/到期入池；副作用：池行available；客户status=sea）
- 写表/字段：biz_contact, biz_customer, biz_customer_event, biz_customer_indicator
- 事件/消息：导入警告行级提示；无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：导入警告行级提示；无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_contact | id, customer_id, name, position, phone, remark, created_at, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer | id, customer_code, customer_name, name_norm, dup_exempt, deleted_at, deleted_by, deleted_reason | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer_event | id, customer_id, event_type, event_date, detail, old_value, new_value, created_by | Long | NOT NULL AUTO_INCREMENT PRIMARY KEY | — | — | 客户生命线事件(2026-11-02 裁决D: "客户日期需要记录追踪,后期能看… |
| biz_customer_indicator | id, customer_id, relationship_score, indicator_02, indicator_03, indicator_04, indicator_05, indicator_06 | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_customer_log | id, customer_id, user_id, log_type, content, created_at, user_name | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/customer/list | customer:view | customerService.pageList |  | Result<IPage<BizCustomer>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/list/counts-by-filter | customer:view | customerService.countByDevType |  | Result<Map<String, Long>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/list/counts | customer:view | customerService.listScopeCounts |  | Result<Map<String, Long>> | 未标注 | 未标注 | 未标注 |
| POST | /api/customer/import | customer:import | customerService.importCustomers | @RequestParam("file" | Result<CustomerImportResult> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/import/template | customer:import | customerService.exportList | HttpServletResponse response | void | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/export | customer:export | customerService.exportList |  | void | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/group-names | customer:add\|customer:edit | customerService.listGroupNames |  | Result<List<String>> | 未标注 | 未标注 | 未标注 |
| GET | /api/customer/{id} | customer:view | accessService.assertCanView | @PathVariable Long id | Result<BizCustomer> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC 客户列表工具栏
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；customer:import/export；模板/行数/文件大小限制；集团边界
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 下载模板→填 Excel→导入；列表筛选后导出 | 持 customer:import/export 的人 | 站内/页面状态 | 导入警告行级提示；无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given customer:import/export；模板/行数/文件大小限制；集团边界 When 下载模板→填 Excel→导入；列表筛选后导出 Then 导入返回成功/失败/警告行汇总；导出下载 Excel；超限报错/截断
- 权限：Given 无权限/超范围 When 下载模板→填 Excel→导入；列表筛选后导出 Then 403/400，不泄露对象数据
- 边界：Given 模板少第四类型/最近开票日清空/超限部分提交（DEC-032/033）；导出截断（DEC-035） When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：模板少第四类型/最近开票日清空/超限部分提交（DEC-032/033）；导出截断（DEC-035） → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-011 客户新增表单（decided）
- 关联裁决：DEC-AIGICRM-012 客户别名/集团名语义（decided）
- 关联裁决：DEC-AIGICRM-013 客户保护期规则（decided）
- 关联裁决：DEC-AIGICRM-014 客户状态建模（decided）
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-017 小程序已打开页面权限撤销响应（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：CustomerController.java:/import,/export；CustomerImportListener；ImportGuard；CustomerQueryService
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：客户获客
- 关联需求：REQ-AIGICRM-requirements-S05, REQ-AIGICRM-customer-lifecycle-S01, REQ-AIGICRM-customer-lifecycle-S02, REQ-AIGICRM-customer-lifecycle-S03, REQ-AIGICRM-customer-lifecycle-S04, REQ-AIGICRM-customer-lifecycle-S05
- 关联裁决/差异：DEC-AIGICRM-011, DEC-AIGICRM-012, DEC-AIGICRM-013, DEC-AIGICRM-014, DEC-AIGICRM-015, DEC-AIGICRM-017
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-TASK-001 我的任务

#### A. 标识

- Epic：任务管理：本人任务+管理方创建/完成/取消/转交
- 模块 / 子模块 / 菜单 / 页面 / 入口：待办任务 / — / 我的任务 / PC /task；小程序 task/index / 场景 TASK-01
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 TASK-01；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：任务管理：本人任务+管理方创建/完成/取消/转交
- 用户价值：持 task:view/manage 的人 能完成“打开任务列表；管理方创建任务并指派”，得到“返回任务列表/详情；创建成功；越权 403”。
- 业务价值：待办任务
- 不做的代价：admin 默认范围 DEC-023；文档 PC-only 冲突 DEC-022
- 成功指标：返回任务列表/详情；创建成功；越权 403（可观测性待补）
- 需求意图：打开任务列表；管理方创建任务并指派
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：持 task:view/manage 的人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：task:manage, task:view
- 数据范围：7 档 + 指派/参与人
- 对象/行级授权：指派/参与
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：task:view 列表；task:manage 创建/编辑/完成/取消/转交；责任人可见范围
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：task:manage, task:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：打开任务列表；管理方创建任务并指派
- API：见 K（模块端点数 8，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：打开任务列表；管理方创建任务并指派
2. 系统：按本人/任务范围过滤 assignee
3. 系统：创建校验标题/责任人/客户/跟进日志
4. 系统：状态 pending
5. 系统：返回任务列表/详情；创建成功；越权 403

#### G. 备选流程

- A1：角色差异 → admin 默认也只查本人（不传 assigneeId）；总监/行政/销售员按授权
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：任务 biz_task.status pending → completed（触发：完成；副作用：写完成时间/说明；审计）
- 状态机：任务 biz_task.status pending → cancelled（触发：取消；副作用：写取消原因；审计）
- 状态机：任务 biz_task.status pending → pending(转交)（触发：转交；副作用：改assignee；审计）
- 写表/字段：biz_task
- 事件/消息：指派后责任人任务列表/工作台角标；无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：指派后责任人任务列表/工作台角标；无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_task | id, customer_id, title, detail, assignee_id, due_date, status, completed_at | Long | NOT NULL AUTO_INCREMENT PRIMARY KEY | — | — | 【PR-10 2026-09-19】任务实体:跟进记录衔接的待办事项。 口径:提… |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/task/list | task:view | taskViewService.toPage |  | Result<IPage<Map<String, Object>>> | 未标注 | 未标注 | 未标注 |
| GET | /api/task/statistics | task:view | taskService.statistics |  | Result<Map<String, Long>> | 未标注 | 未标注 | 未标注 |
| POST | /api/task/ | task:manage | taskCommandService.createFromMap | @RequestBody Map<String, Object> body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| PUT | /api/task/{id} | task:manage | taskCommandService.updateFromMap | @PathVariable Long id, @RequestBody Map<String, Ob… | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/task/{id}/complete | task:manage | taskService.complete | @PathVariable Long id, @RequestBody Map<String, St… | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/task/{id}/cancel | task:manage | taskService.cancel | @PathVariable Long id, @RequestBody Map<String, St… | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/task/{id}/transfer | task:manage | taskService.transfer | @PathVariable Long id, @RequestBody Map<String, Lo… | Result<Void> | 未标注 | 未标注 | 未标注 |
| DELETE | /api/task/{id} | task:manage | taskService.delete | @PathVariable Long id, | Result<Void> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /task；小程序 task/index
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；task:view 列表；task:manage 创建/编辑/完成/取消/转交；责任人可见范围
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 打开任务列表；管理方创建任务并指派 | 持 task:view/manage 的人 | 站内/页面状态 | 指派后责任人任务列表/工作台角标；无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given task:view 列表；task:manage 创建/编辑/完成/取消/转交；责任人可见范围 When 打开任务列表；管理方创建任务并指派 Then 返回任务列表/详情；创建成功；越权 403
- 权限：Given 无权限/超范围 When 打开任务列表；管理方创建任务并指派 Then 403/400，不泄露对象数据
- 边界：Given admin 默认范围 DEC-023；文档 PC-only 冲突 DEC-022 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：admin 默认范围 DEC-023；文档 PC-only 冲突 DEC-022 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-022 任务管理端权限与文档版本（decided）
- 关联裁决：DEC-AIGICRM-023 任务列表admin默认范围与规格不一致（decided）
- 关联裁决：DEC-AIGICRM-036 客户跟进日志关联待办跨端差异（open）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：TaskController；TaskService.page/create/transfer；task/index.vue
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：待办任务
- 关联需求：REQ-AIGICRM-task-S01, REQ-AIGICRM-task-S02, REQ-AIGICRM-task-S03, REQ-AIGICRM-task-S04, REQ-AIGICRM-task-S05, REQ-AIGICRM-requirements-S03
- 关联裁决/差异：DEC-AIGICRM-022, DEC-AIGICRM-023, DEC-AIGICRM-036
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-TASK-002 任务处理

#### A. 标识

- Epic：任务管理：本人任务+管理方创建/完成/取消/转交
- 模块 / 子模块 / 菜单 / 页面 / 入口：待办任务 / — / 任务处理 / PC /task；小程序 task/index / 场景 TASK-02
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 TASK-02；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：任务管理：本人任务+管理方创建/完成/取消/转交
- 用户价值：责任人/管理方 能完成“完成任务（填结果）/取消（填原因）/转交（选人）”，得到“成功刷新列表/角标；重复操作 400”。
- 业务价值：待办任务
- 不做的代价：跨端任务入口/非原子副作用（DEC-036）
- 成功指标：成功刷新列表/角标；重复操作 400（可观测性待补）
- 需求意图：完成任务（填结果）/取消（填原因）/转交（选人）
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：责任人/管理方
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：task:manage
- 数据范围：7 档 + 指派/参与人
- 对象/行级授权：指派/参与
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：task:manage；任务关系/责任人；终态不可重复
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：task:manage
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：完成任务（填结果）/取消（填原因）/转交（选人）
- API：见 K（模块端点数 8，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：完成任务（填结果）/取消（填原因）/转交（选人）
2. 系统：pending
3. 系统：completed/cancelled
4. 系统：转交改 assignee
5. 系统：写完成时间/说明/审计
6. 系统：成功刷新列表/角标；重复操作 400

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员按任务范围；转交对象需可见
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：任务 biz_task.status pending → completed（触发：完成；副作用：写完成时间/说明；审计）
- 状态机：任务 biz_task.status pending → cancelled（触发：取消；副作用：写取消原因；审计）
- 状态机：任务 biz_task.status pending → pending(转交)（触发：转交；副作用：改assignee；审计）
- 写表/字段：biz_task
- 事件/消息：工作台角标联动；无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：工作台角标联动；无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_task | id, customer_id, title, detail, assignee_id, due_date, status, completed_at | Long | NOT NULL AUTO_INCREMENT PRIMARY KEY | — | — | 【PR-10 2026-09-19】任务实体:跟进记录衔接的待办事项。 口径:提… |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/task/list | task:view | taskViewService.toPage |  | Result<IPage<Map<String, Object>>> | 未标注 | 未标注 | 未标注 |
| GET | /api/task/statistics | task:view | taskService.statistics |  | Result<Map<String, Long>> | 未标注 | 未标注 | 未标注 |
| POST | /api/task/ | task:manage | taskCommandService.createFromMap | @RequestBody Map<String, Object> body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| PUT | /api/task/{id} | task:manage | taskCommandService.updateFromMap | @PathVariable Long id, @RequestBody Map<String, Ob… | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/task/{id}/complete | task:manage | taskService.complete | @PathVariable Long id, @RequestBody Map<String, St… | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/task/{id}/cancel | task:manage | taskService.cancel | @PathVariable Long id, @RequestBody Map<String, St… | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/task/{id}/transfer | task:manage | taskService.transfer | @PathVariable Long id, @RequestBody Map<String, Lo… | Result<Void> | 未标注 | 未标注 | 未标注 |
| DELETE | /api/task/{id} | task:manage | taskService.delete | @PathVariable Long id, | Result<Void> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /task；小程序 task/index
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；task:manage；任务关系/责任人；终态不可重复
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 完成任务（填结果）/取消（填原因）/转交（选人） | 责任人/管理方 | 站内/页面状态 | 工作台角标联动；无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given task:manage；任务关系/责任人；终态不可重复 When 完成任务（填结果）/取消（填原因）/转交（选人） Then 成功刷新列表/角标；重复操作 400
- 权限：Given 无权限/超范围 When 完成任务（填结果）/取消（填原因）/转交（选人） Then 403/400，不泄露对象数据
- 边界：Given 跨端任务入口/非原子副作用（DEC-036） When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：跨端任务入口/非原子副作用（DEC-036） → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-022 任务管理端权限与文档版本（decided）
- 关联裁决：DEC-AIGICRM-023 任务列表admin默认范围与规格不一致（decided）
- 关联裁决：DEC-AIGICRM-036 客户跟进日志关联待办跨端差异（open）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：TaskService.complete/cancel/transfer；TaskController
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：待办任务
- 关联需求：REQ-AIGICRM-task-S01, REQ-AIGICRM-task-S02, REQ-AIGICRM-task-S03, REQ-AIGICRM-task-S04, REQ-AIGICRM-task-S05, REQ-AIGICRM-requirements-S03
- 关联裁决/差异：DEC-AIGICRM-022, DEC-AIGICRM-023, DEC-AIGICRM-036
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-FILE-001 上传

#### A. 标识

- Epic：文件双门：全局功能码+对象/夹授权
- 模块 / 子模块 / 菜单 / 页面 / 入口：文件管理 / — / 上传 / PC /file；小程序 files/index；H5 手机文件 / 场景 FILE-01
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 FILE-01；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：文件双门：全局功能码+对象/夹授权
- 用户价值：持 file:upload 的人 能完成“选空间/文件夹→上传文件；MP 可从相册/聊天/手机文件”，得到“成功返回文件行；超配额/类型/大小 400；无权限 403”。
- 业务价值：文件链
- 不做的代价：private 边界 P1 DEC-020；H5 票撤权 P1 DEC-018
- 成功指标：成功返回文件行；超配额/类型/大小 400；无权限 403（可观测性待补）
- 需求意图：选空间/文件夹→上传文件；MP 可从相册/聊天/手机文件
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：持 file:upload 的人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：file:upload
- 数据范围：7 档 + 文件对象/夹 ACL + private（仅上传者）
- 对象/行级授权：文件对象/文件夹 ACL/private
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：file:upload；夹 ACL/对象授权；配额；private 仅本人
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：file:upload
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：选空间/文件夹→上传文件；MP 可从相册/聊天/手机文件
- API：见 K（模块端点数 49，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：选空间/文件夹→上传文件；MP 可从相册/聊天/手机文件
2. 系统：校验类型/大小/配额
3. 系统：落 OSS/本地
4. 系统：写 biz_file
5. 系统：归属/夹/租户快照
6. 系统：H5 走 5 分钟票
7. 系统：成功返回文件行；超配额/类型/大小 400；无权限 403

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员按夹/范围；private 仅本人（需求）
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：文件 biz_file.deleted 0 → 1（触发：删除；副作用：软删；进回收站；审计；激励解绑重算）
- 写表/字段：biz_file, biz_file_folder, biz_file_grant, biz_file_share
- 事件/消息：无；H5 票撤权是缺口
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：无；H5 票撤权是缺口

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_file | id, folder_id, file_name, file_size, file_type, oss_key, oss_url, file_scope | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_file_folder | id, parent_id, folder_name, folder_type, owner_id, org_id, sort_order, downloadable | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_file_grant | id, tenant_id, subject_type, subject_id, object_type, object_id, space_type, action | Long | NOT NULL AUTO_INCREMENT | — | — | 【2026-11-17 阶段二】文件统一授权行。 与 V2026.11.17.1… |
| biz_file_share | id, file_id, shared_to_user_id, shared_by_user_id, created_at, shared_to_user_name, file_name | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_file_version | id, tenant_id, file_id, version_no, oss_key, oss_url, file_size, file_type | Long | AUTO_INCREMENT PRIMARY KEY | — | — | 【V2026.11.14.1 版本历史】replace 归档的旧版本内容行。 主… |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| POST | /api/file/upload | file:upload | fabushiFolderService.shareFolderId |  | Result<BizFile> | 未标注 | 未标注 | 未标注 |
| POST | /api/file/chunk/{uploadId} | file:upload | fileChunkUploadService.uploadChunk | @PathVariable String uploadId, | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/file/chunk/{uploadId}/complete | file:upload | fileChunkUploadService.complete | @PathVariable String uploadId | Result<com.aigicrm.module.file.entity.BizFile> | 未标注 | 未标注 | 未标注 |
| GET | /api/file/upload-ticket | file:upload | h5UploadService.issueFileTicket | jakarta.servlet.http.HttpServletRequest request | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/file/upload/h5 | （公开/未注解） | h5UploadService.consumeFileUpload | @RequestParam("ticket" | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/file/download-token | file:download | fileService.getFolderTree | jakarta.servlet.http.HttpServletRequest request | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/file/folders | file:view | fileService.getFolderTree |  | Result<List<BizFileFolder>> | 未标注 | 未标注 | 未标注 |
| GET | /api/file/list | file:view | fileService.pageFiles |  | Result<IPage<BizFile>> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /file；小程序 files/index；H5 手机文件
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；file:upload；夹 ACL/对象授权；配额；private 仅本人
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 选空间/文件夹→上传文件；MP 可从相册/聊天/手机文件 | 持 file:upload 的人 | 站内/页面状态 | 无；H5 票撤权是缺口 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given file:upload；夹 ACL/对象授权；配额；private 仅本人 When 选空间/文件夹→上传文件；MP 可从相册/聊天/手机文件 Then 成功返回文件行；超配额/类型/大小 400；无权限 403
- 权限：Given 无权限/超范围 When 选空间/文件夹→上传文件；MP 可从相册/聊天/手机文件 Then 403/400，不泄露对象数据
- 边界：Given private 边界 P1 DEC-020；H5 票撤权 P1 DEC-018 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：private 边界 P1 DEC-020；H5 票撤权 P1 DEC-018 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-017 小程序已打开页面权限撤销响应（decided）
- 关联裁决：DEC-AIGICRM-018 文件中心H5上传票的权限撤销时效（decided）
- 关联裁决：DEC-AIGICRM-019 文件授权与private（decided）
- 关联裁决：DEC-AIGICRM-020 private空间读取隔离（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：FileController.java:/upload；FileService.upload；FabushiH5UploadService；files/index.js
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：文件链
- 关联需求：REQ-AIGICRM-file-center-S01, REQ-AIGICRM-file-center-S02, REQ-AIGICRM-file-center-S04, REQ-AIGICRM-file-center-S05, REQ-AIGICRM-file-center-S06, REQ-AIGICRM-file-center-S07
- 关联裁决/差异：DEC-AIGICRM-015, DEC-AIGICRM-017, DEC-AIGICRM-018, DEC-AIGICRM-019, DEC-AIGICRM-020
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-FILE-002 列表/下载/预览

#### A. 标识

- Epic：文件双门：全局功能码+对象/夹授权
- 模块 / 子模块 / 菜单 / 页面 / 入口：文件管理 / — / 列表/下载/预览 / PC /file；小程序 files/index/textview / 场景 FILE-02
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 FILE-02；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：文件双门：全局功能码+对象/夹授权
- 用户价值：持 file:view 的人 能完成“打开文件树/列表；预览图片/PDF/视频/文本；下载”，得到“返回文件树/列表/预览/下载；越权 403/404”。
- 业务价值：文件链
- 不做的代价：private 边界 DEC-020；公开下载通道需白名单
- 成功指标：返回文件树/列表/预览/下载；越权 403/404（可观测性待补）
- 需求意图：打开文件树/列表；预览图片/PDF/视频/文本；下载
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：持 file:view 的人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：file:download, file:view
- 数据范围：7 档 + 文件对象/夹 ACL + private（仅上传者）
- 对象/行级授权：文件对象/文件夹 ACL/private
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：file:view/file:download；对象/夹 ACL；private 仅本人
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：file:download, file:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：打开文件树/列表；预览图片/PDF/视频/文本；下载
- API：见 K（模块端点数 49，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：打开文件树/列表；预览图片/PDF/视频/文本；下载
2. 系统：列表按 scope/夹/对象授权过滤
3. 系统：下载双门
4. 系统：文本预览限 2MB 读取/500KB 渲染
5. 系统：短时 download token
6. 系统：返回文件树/列表/预览/下载；越权 403/404

#### G. 备选流程

- A1：角色差异 → admin 动作码仍需；上级链/授权可看下属（与 private 需求冲突）
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：文件 biz_file.deleted 0 → 1（触发：删除；副作用：软删；进回收站；审计；激励解绑重算）
- 写表/字段：biz_file, biz_file_folder, biz_file_grant, biz_file_share
- 事件/消息：无
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：无

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_file | id, folder_id, file_name, file_size, file_type, oss_key, oss_url, file_scope | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_file_folder | id, parent_id, folder_name, folder_type, owner_id, org_id, sort_order, downloadable | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_file_grant | id, tenant_id, subject_type, subject_id, object_type, object_id, space_type, action | Long | NOT NULL AUTO_INCREMENT | — | — | 【2026-11-17 阶段二】文件统一授权行。 与 V2026.11.17.1… |
| biz_file_share | id, file_id, shared_to_user_id, shared_by_user_id, created_at, shared_to_user_name, file_name | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_file_version | id, tenant_id, file_id, version_no, oss_key, oss_url, file_size, file_type | Long | AUTO_INCREMENT PRIMARY KEY | — | — | 【V2026.11.14.1 版本历史】replace 归档的旧版本内容行。 主… |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/file/list | file:view | fileService.pageFiles |  | Result<IPage<BizFile>> | 未标注 | 未标注 | 未标注 |
| GET | /api/file/download-token | file:download | fileService.getFolderTree | jakarta.servlet.http.HttpServletRequest request | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/file/{id}/versions/{versionNo}/download | file:download | fileService.downloadVersion | @PathVariable Long id, @PathVariable Integer versi… | void | 未标注 | 未标注 | 未标注 |
| POST | /api/file/batch-download | file:download | fileService.batchDownload | @RequestBody Map<String, List<Long>> body, | void | 未标注 | 未标注 | 未标注 |
| GET | /api/file/download/{id} | file:download | fileService.downloadById | @PathVariable Long id, | void | 未标注 | 未标注 | 未标注 |
| GET | /api/file/download/public/** | （公开/未注解） | fileService.getLocalFilePath | jakarta.servlet.http.HttpServletRequest request | ResponseEntity<Resource> | 未标注 | 未标注 | 未标注 |
| GET | /api/file/download/** | file:download | fileService.getLocalFilePath | jakarta.servlet.http.HttpServletRequest request | ResponseEntity<Resource> | 未标注 | 未标注 | 未标注 |
| PUT | /api/file/folders/{id}/downloadable | file:acl:manage | aclService.setDownloadable | @PathVariable Long id, @RequestBody java.util.Map<… | Result<Void> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /file；小程序 files/index/textview
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；file:view/file:download；对象/夹 ACL；private 仅本人
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 打开文件树/列表；预览图片/PDF/视频/文本；下载 | 持 file:view 的人 | 站内/页面状态 | 无 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given file:view/file:download；对象/夹 ACL；private 仅本人 When 打开文件树/列表；预览图片/PDF/视频/文本；下载 Then 返回文件树/列表/预览/下载；越权 403/404
- 权限：Given 无权限/超范围 When 打开文件树/列表；预览图片/PDF/视频/文本；下载 Then 403/400，不泄露对象数据
- 边界：Given private 边界 DEC-020；公开下载通道需白名单 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：private 边界 DEC-020；公开下载通道需白名单 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-017 小程序已打开页面权限撤销响应（decided）
- 关联裁决：DEC-AIGICRM-018 文件中心H5上传票的权限撤销时效（decided）
- 关联裁决：DEC-AIGICRM-019 文件授权与private（decided）
- 关联裁决：DEC-AIGICRM-020 private空间读取隔离（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：FileController.java:/list,/download-token；FileQueryService；FileQueryService；textview
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：文件链
- 关联需求：REQ-AIGICRM-file-center-S01, REQ-AIGICRM-file-center-S02, REQ-AIGICRM-file-center-S04, REQ-AIGICRM-file-center-S05, REQ-AIGICRM-file-center-S06, REQ-AIGICRM-file-center-S07
- 关联裁决/差异：DEC-AIGICRM-015, DEC-AIGICRM-017, DEC-AIGICRM-018, DEC-AIGICRM-019, DEC-AIGICRM-020
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-FILE-003 分享/替换/删除/恢复

#### A. 标识

- Epic：文件双门：全局功能码+对象/夹授权
- 模块 / 子模块 / 菜单 / 页面 / 入口：文件管理 / — / 分享/替换/删除/恢复 / PC /file；小程序 files/index / 场景 FILE-03
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 FILE-03；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：文件双门：全局功能码+对象/夹授权
- 用户价值：文件可管理人 能完成“行操作分享/替换/删除；回收站恢复/彻底删除”，得到“成功刷新；无权限 403；引用中拒删”。
- 业务价值：文件链
- 不做的代价：private 边界；回收站运行态未测
- 成功指标：成功刷新；无权限 403；引用中拒删（可观测性待补）
- 需求意图：行操作分享/替换/删除；回收站恢复/彻底删除
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：文件可管理人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：file:share
- 数据范围：7 档 + 文件对象/夹 ACL + private（仅上传者）
- 对象/行级授权：文件对象/文件夹 ACL/private
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：file:share/edit/delete/purge；对象授权；软删/回收站
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：file:share
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：行操作分享/替换/删除；回收站恢复/彻底删除
- API：见 K（模块端点数 49，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：行操作分享/替换/删除；回收站恢复/彻底删除
2. 系统：分享写 biz_file_share
3. 系统：替换保留版本
4. 系统：删除软删+审计+激励解绑
5. 系统：恢复校验原夹/上传人/配额
6. 系统：彻底删除校验引用
7. 系统：成功刷新；无权限 403；引用中拒删

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员按对象权限；上传者本人恒可管；private 删除仅本人
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：文件 biz_file.deleted 0 → 1（触发：删除；副作用：软删；进回收站；审计；激励解绑重算）
- 写表/字段：biz_file, biz_file_folder, biz_file_grant, biz_file_share
- 事件/消息：回收站保留期清理；无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：回收站保留期清理；无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_file | id, folder_id, file_name, file_size, file_type, oss_key, oss_url, file_scope | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_file_folder | id, parent_id, folder_name, folder_type, owner_id, org_id, sort_order, downloadable | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_file_grant | id, tenant_id, subject_type, subject_id, object_type, object_id, space_type, action | Long | NOT NULL AUTO_INCREMENT | — | — | 【2026-11-17 阶段二】文件统一授权行。 与 V2026.11.17.1… |
| biz_file_share | id, file_id, shared_to_user_id, shared_by_user_id, created_at, shared_to_user_name, file_name | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_file_version | id, tenant_id, file_id, version_no, oss_key, oss_url, file_size, file_type | Long | AUTO_INCREMENT PRIMARY KEY | — | — | 【V2026.11.14.1 版本历史】replace 归档的旧版本内容行。 主… |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/file/download-token | file:download | fileService.getFolderTree | jakarta.servlet.http.HttpServletRequest request | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/file/folders | file:view | fileService.getFolderTree |  | Result<List<BizFileFolder>> | 未标注 | 未标注 | 未标注 |
| GET | /api/file/list | file:view | fileService.pageFiles |  | Result<IPage<BizFile>> | 未标注 | 未标注 | 未标注 |
| POST | /api/file/upload | file:upload | fabushiFolderService.shareFolderId |  | Result<BizFile> | 未标注 | 未标注 | 未标注 |
| POST | /api/file/folders | file:folder:create\|file:folder:manage | fileService.createFolder | @RequestBody BizFileFolder folder | Result<Void> | 未标注 | 未标注 | 未标注 |
| PUT | /api/file/folders/{id} | file:folder:rename\|file:folder:manage | fileService.renameFolder | @PathVariable Long id, @RequestBody Map<String, St… | Result<Void> | 未标注 | 未标注 | 未标注 |
| DELETE | /api/file/folders/{id} | file:folder:delete\|file:folder:manage | fileService.deleteFolder | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| DELETE | /api/file/{id} | file:delete\|fabushi:file:delete | fileService.deleteFile | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /file；小程序 files/index
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；file:share/edit/delete/purge；对象授权；软删/回收站
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 行操作分享/替换/删除；回收站恢复/彻底删除 | 文件可管理人 | 站内/页面状态 | 回收站保留期清理；无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given file:share/edit/delete/purge；对象授权；软删/回收站 When 行操作分享/替换/删除；回收站恢复/彻底删除 Then 成功刷新；无权限 403；引用中拒删
- 权限：Given 无权限/超范围 When 行操作分享/替换/删除；回收站恢复/彻底删除 Then 403/400，不泄露对象数据
- 边界：Given private 边界；回收站运行态未测 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：private 边界；回收站运行态未测 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-017 小程序已打开页面权限撤销响应（decided）
- 关联裁决：DEC-AIGICRM-018 文件中心H5上传票的权限撤销时效（decided）
- 关联裁决：DEC-AIGICRM-019 文件授权与private（decided）
- 关联裁决：DEC-AIGICRM-020 private空间读取隔离（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：FileMutationService；FileShareService；RecycleService；FileRecycleController
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：文件链
- 关联需求：REQ-AIGICRM-file-center-S01, REQ-AIGICRM-file-center-S02, REQ-AIGICRM-file-center-S04, REQ-AIGICRM-file-center-S05, REQ-AIGICRM-file-center-S06, REQ-AIGICRM-file-center-S07
- 关联裁决/差异：DEC-AIGICRM-015, DEC-AIGICRM-017, DEC-AIGICRM-018, DEC-AIGICRM-019, DEC-AIGICRM-020
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-FILE-004 文件夹/ACL/配额

#### A. 标识

- Epic：文件双门：全局功能码+对象/夹授权
- 模块 / 子模块 / 菜单 / 页面 / 入口：文件管理 / — / 文件夹/ACL/配额 / PC /file 文件夹面板/权限中心 / 场景 FILE-04
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 FILE-04；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：文件双门：全局功能码+对象/夹授权
- 用户价值：持 file:folder:manage/file:acl:manage/file:view 能完成“建/改名/删文件夹；配置空间默认授权；查看配额/申请扩容”，得到“成功刷新树/授权/配额；超配额提示；无权限 403”。
- 业务价值：文件链
- 不做的代价：公海配置/ACL 运行态未测；storage 并发未测
- 成功指标：成功刷新树/授权/配额；超配额提示；无权限 403（可观测性待补）
- 需求意图：建/改名/删文件夹；配置空间默认授权；查看配额/申请扩容
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：持 file:folder:manage/file:acl:manage/file:view
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：file:acl:manage, file:folder:manage, file:view
- 数据范围：7 档 + 文件对象/夹 ACL + private（仅上传者）
- 对象/行级授权：文件对象/文件夹 ACL/private
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：file:folder:manage；file:acl:manage；file:view；storage 审批
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：file:acl:manage, file:folder:manage, file:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：建/改名/删文件夹；配置空间默认授权；查看配额/申请扩容
- API：见 K（模块端点数 49，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：建/改名/删文件夹；配置空间默认授权；查看配额/申请扩容
2. 系统：文件夹树/ACL/类型授权
3. 系统：配额 10GB
4. 系统：storage 申请走审批
5. 系统：通过更新 quota
6. 系统：成功刷新树/授权/配额；超配额提示；无权限 403

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员按码；ACL 仅 PC；MP 只读
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：文件 biz_file.deleted 0 → 1（触发：删除；副作用：软删；进回收站；审计；激励解绑重算）
- 写表/字段：biz_file, biz_file_folder, biz_file_grant, biz_file_share
- 事件/消息：storage 审批待办；无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：storage 审批待办；无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_file | id, folder_id, file_name, file_size, file_type, oss_key, oss_url, file_scope | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_file_folder | id, parent_id, folder_name, folder_type, owner_id, org_id, sort_order, downloadable | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_file_grant | id, tenant_id, subject_type, subject_id, object_type, object_id, space_type, action | Long | NOT NULL AUTO_INCREMENT | — | — | 【2026-11-17 阶段二】文件统一授权行。 与 V2026.11.17.1… |
| biz_file_share | id, file_id, shared_to_user_id, shared_by_user_id, created_at, shared_to_user_name, file_name | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_file_version | id, tenant_id, file_id, version_no, oss_key, oss_url, file_size, file_type | Long | AUTO_INCREMENT PRIMARY KEY | — | — | 【V2026.11.14.1 版本历史】replace 归档的旧版本内容行。 主… |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/file/download-token | file:download | fileService.getFolderTree | jakarta.servlet.http.HttpServletRequest request | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/file/folders | file:view | fileService.getFolderTree |  | Result<List<BizFileFolder>> | 未标注 | 未标注 | 未标注 |
| GET | /api/file/list | file:view | fileService.pageFiles |  | Result<IPage<BizFile>> | 未标注 | 未标注 | 未标注 |
| POST | /api/file/upload | file:upload | fabushiFolderService.shareFolderId |  | Result<BizFile> | 未标注 | 未标注 | 未标注 |
| POST | /api/file/folders | file:folder:create\|file:folder:manage | fileService.createFolder | @RequestBody BizFileFolder folder | Result<Void> | 未标注 | 未标注 | 未标注 |
| PUT | /api/file/folders/{id} | file:folder:rename\|file:folder:manage | fileService.renameFolder | @PathVariable Long id, @RequestBody Map<String, St… | Result<Void> | 未标注 | 未标注 | 未标注 |
| DELETE | /api/file/folders/{id} | file:folder:delete\|file:folder:manage | fileService.deleteFolder | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| DELETE | /api/file/{id} | file:delete\|fabushi:file:delete | fileService.deleteFile | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /file 文件夹面板/权限中心
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；file:folder:manage；file:acl:manage；file:view；storage 审批
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 建/改名/删文件夹；配置空间默认授权；查看配额/申请扩容 | 持 file:folder:manage/file:acl:… | 站内/页面状态 | storage 审批待办；无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given file:folder:manage；file:acl:manage；file:view；storage 审批 When 建/改名/删文件夹；配置空间默认授权；查看配额/申请扩容 Then 成功刷新树/授权/配额；超配额提示；无权限 403
- 权限：Given 无权限/超范围 When 建/改名/删文件夹；配置空间默认授权；查看配额/申请扩容 Then 403/400，不泄露对象数据
- 边界：Given 公海配置/ACL 运行态未测；storage 并发未测 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：公海配置/ACL 运行态未测；storage 并发未测 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-017 小程序已打开页面权限撤销响应（decided）
- 关联裁决：DEC-AIGICRM-018 文件中心H5上传票的权限撤销时效（decided）
- 关联裁决：DEC-AIGICRM-019 文件授权与private（decided）
- 关联裁决：DEC-AIGICRM-020 private空间读取隔离（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：FileFolderService；FolderAclService；FileGrantService；StorageApprovalService
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：文件链
- 关联需求：REQ-AIGICRM-file-center-S01, REQ-AIGICRM-file-center-S02, REQ-AIGICRM-file-center-S04, REQ-AIGICRM-file-center-S05, REQ-AIGICRM-file-center-S06, REQ-AIGICRM-file-center-S07
- 关联裁决/差异：DEC-AIGICRM-015, DEC-AIGICRM-017, DEC-AIGICRM-018, DEC-AIGICRM-019, DEC-AIGICRM-020
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-INC-001 激励上传

#### A. 标识

- Epic：四项服务佐证化：上传/计分/分享/已读/排行
- 模块 / 子模块 / 菜单 / 页面 / 入口：四项激励 / — / 激励上传 / PC /incentive；小程序 incentive/upload / 场景 INC-01
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 INC-01；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：四项服务佐证化：上传/计分/分享/已读/排行
- 用户价值：持 incentive:add 的人 能完成“选客户/分类/产品→填周期/说明→上传前中后/跟踪附件→提交”，得到“成功返回记录；缺附件/分类 400；越权 403”。
- 业务价值：激励链
- 不做的代价：100人上限/排行口径 DEC-003/004
- 成功指标：成功返回记录；缺附件/分类 400；越权 403（可观测性待补）
- 需求意图：选客户/分类/产品→填周期/说明→上传前中后/跟踪附件→提交
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：持 incentive:add 的人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：file:upload, incentive:add
- 数据范围：7 档 + 分享制 + 客户可见
- 对象/行级授权：客户/分类/附件/分享对象
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：incentive:add；客户/分类/产品可见；附件 file:upload
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：file:upload, incentive:add
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：选客户/分类/产品→填周期/说明→上传前中后/跟踪附件→提交
- API：见 K（模块端点数 22，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：选客户/分类/产品→填周期/说明→上传前中后/跟踪附件→提交
2. 系统：按分类完整性计分
3. 系统：附件槽绑定 fileId
4. 系统：shared 控制可见
5. 系统：写记录/附件/积分
6. 系统：成功返回记录；缺附件/分类 400；越权 403

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员按激励授权面板；分享制独立于数据范围
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：激励记录 biz_incentive_record.deleted 0 → 1（触发：删除；副作用：软删；清理已读；重算积分/排行缓存）
- 状态机：激励记录 biz_incentive_record.shared 0 → 1（触发：分享开关；副作用：可见性变化；排行/统计缓存）
- 写表/字段：biz_incentive_category, biz_incentive_record, file_row_access
- 事件/消息：分享给可见人；无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：分享给可见人；无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_incentive_category | id, parent_id, category_name, category_code, score, sort_order, status, created_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_incentive_record | id, user_id, category_id, customer_id, period, industry, related_products, specific_product | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| file_row_access | uploader_id, perms | Long | — | — | — | 【P4.1 2026-11-27】激励文件行级访问信息（非表字段）。 <p>仅在… |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/incentive/categories | incentive:view | incentiveService.getCategoryTree |  | Result<List<BizIncentiveCategory>> | 未标注 | 未标注 | 未标注 |
| POST | /api/incentive/categories | incentive:edit | incentiveService.createCategory | @RequestBody BizIncentiveCategory category | Result<Void> | 未标注 | 未标注 | 未标注 |
| PUT | /api/incentive/categories/{id} | incentive:edit | incentiveService.updateCategory | @PathVariable Long id, @RequestBody BizIncentiveCa… | Result<Void> | 未标注 | 未标注 | 未标注 |
| DELETE | /api/incentive/categories/{id} | incentive:edit | incentiveService.deleteCategory | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/incentive/records | incentive:view | incentiveService.getRecords |  | Result<List<BizIncentiveRecord>> | 未标注 | 未标注 | 未标注 |
| POST | /api/incentive/records | incentive:add | incentiveService.addRecord | @RequestBody BizIncentiveRecord record | Result<Void> | 未标注 | 未标注 | 未标注 |
| PUT | /api/incentive/records/{id} | incentive:view | incentiveService.updateRecord | @PathVariable Long id, @RequestBody BizIncentiveRe… | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/incentive/records/{id}/remove-file | incentive:view | incentiveService.removeFile | @PathVariable Long id, @RequestBody RemoveFileBody… | Result<Void> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /incentive；小程序 incentive/upload
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；incentive:add；客户/分类/产品可见；附件 file:upload
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 选客户/分类/产品→填周期/说明→上传前中后/跟踪附件→提交 | 持 incentive:add 的人 | 站内/页面状态 | 分享给可见人；无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given incentive:add；客户/分类/产品可见；附件 file:upload When 选客户/分类/产品→填周期/说明→上传前中后/跟踪附件→提交 Then 成功返回记录；缺附件/分类 400；越权 403
- 权限：Given 无权限/超范围 When 选客户/分类/产品→填周期/说明→上传前中后/跟踪附件→提交 Then 403/400，不泄露对象数据
- 边界：Given 100人上限/排行口径 DEC-003/004 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：100人上限/排行口径 DEC-003/004 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-003 激励阅读统计的成员上限（decided）
- 关联裁决：DEC-AIGICRM-004 个人排行规格与当前范围过滤实现不一致（decided）
- 关联裁决：DEC-AIGICRM-005 激励查询分享制与组织范围查询实现冲突（decided）
- 关联裁决：DEC-AIGICRM-027 激励分类与客户开发类型（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：IncentiveController.java:/records；IncentiveService；UploadDialog.vue
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：激励链
- 关联需求：REQ-AIGICRM-incentive-S01, REQ-AIGICRM-incentive-S02, REQ-AIGICRM-incentive-S03, REQ-AIGICRM-incentive-S04, REQ-AIGICRM-incentive-S05, REQ-AIGICRM-incentive-S06
- 关联裁决/差异：DEC-AIGICRM-003, DEC-AIGICRM-004, DEC-AIGICRM-005, DEC-AIGICRM-027
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-INC-002 激励查询/已读

#### A. 标识

- Epic：四项服务佐证化：上传/计分/分享/已读/排行
- 模块 / 子模块 / 菜单 / 页面 / 入口：四项激励 / — / 激励查询/已读 / PC /incentive/search；小程序 incentive/index / 场景 INC-02
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 INC-02；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：四项服务佐证化：上传/计分/分享/已读/排行
- 用户价值：有 incentive:view 的人 能完成“按客户/行业/分类/产品/关键词筛选；打开详情；标记已读”，得到“返回记录/详情/已读状态；未授权 404”。
- 业务价值：激励链
- 不做的代价：分享制与组织范围冲突 DEC-005
- 成功指标：返回记录/详情/已读状态；未授权 404（可观测性待补）
- 需求意图：按客户/行业/分类/产品/关键词筛选；打开详情；标记已读
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：有 incentive:view 的人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：incentive:view
- 数据范围：7 档 + 分享制 + 客户可见
- 对象/行级授权：客户/分类/附件/分享对象
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：incentive:view；分享制可见（本人+他人已分享）；专项 can_view_all
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：incentive:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：按客户/行业/分类/产品/关键词筛选；打开详情；标记已读
- API：见 K（模块端点数 22，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：按客户/行业/分类/产品/关键词筛选；打开详情；标记已读
2. 系统：查询先按组织范围/本人上传过滤，再筛条件
3. 系统：markRead 先 canViewRecord，唯一键 upsert
4. 系统：返回记录/详情/已读状态；未授权 404

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员按分享/授权；can_view_all 可看全部
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：激励记录 biz_incentive_record.deleted 0 → 1（触发：删除；副作用：软删；清理已读；重算积分/排行缓存）
- 状态机：激励记录 biz_incentive_record.shared 0 → 1（触发：分享开关；副作用：可见性变化；排行/统计缓存）
- 写表/字段：biz_incentive_category, biz_incentive_record, file_row_access
- 事件/消息：已读跟踪；无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：已读跟踪；无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_incentive_category | id, parent_id, category_name, category_code, score, sort_order, status, created_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_incentive_record | id, user_id, category_id, customer_id, period, industry, related_products, specific_product | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| file_row_access | uploader_id, perms | Long | — | — | — | 【P4.1 2026-11-27】激励文件行级访问信息（非表字段）。 <p>仅在… |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/incentive/permission/list | system:config:view |  |  | Result<List<Map<String, Object>>> | 未标注 | 未标注 | 未标注 |
| GET | /api/incentive/categories | incentive:view | incentiveService.getCategoryTree |  | Result<List<BizIncentiveCategory>> | 未标注 | 未标注 | 未标注 |
| POST | /api/incentive/categories | incentive:edit | incentiveService.createCategory | @RequestBody BizIncentiveCategory category | Result<Void> | 未标注 | 未标注 | 未标注 |
| PUT | /api/incentive/categories/{id} | incentive:edit | incentiveService.updateCategory | @PathVariable Long id, @RequestBody BizIncentiveCa… | Result<Void> | 未标注 | 未标注 | 未标注 |
| DELETE | /api/incentive/categories/{id} | incentive:edit | incentiveService.deleteCategory | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/incentive/records | incentive:view | incentiveService.getRecords |  | Result<List<BizIncentiveRecord>> | 未标注 | 未标注 | 未标注 |
| POST | /api/incentive/records | incentive:add | incentiveService.addRecord | @RequestBody BizIncentiveRecord record | Result<Void> | 未标注 | 未标注 | 未标注 |
| PUT | /api/incentive/records/{id} | incentive:view | incentiveService.updateRecord | @PathVariable Long id, @RequestBody BizIncentiveRe… | Result<Void> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /incentive/search；小程序 incentive/index
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；incentive:view；分享制可见（本人+他人已分享）；专项 can_view_all
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 按客户/行业/分类/产品/关键词筛选；打开详情；标记已读 | 有 incentive:view 的人 | 站内/页面状态 | 已读跟踪；无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given incentive:view；分享制可见（本人+他人已分享）；专项 can_view_all When 按客户/行业/分类/产品/关键词筛选；打开详情；标记已读 Then 返回记录/详情/已读状态；未授权 404
- 权限：Given 无权限/超范围 When 按客户/行业/分类/产品/关键词筛选；打开详情；标记已读 Then 403/400，不泄露对象数据
- 边界：Given 分享制与组织范围冲突 DEC-005 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：分享制与组织范围冲突 DEC-005 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-003 激励阅读统计的成员上限（decided）
- 关联裁决：DEC-AIGICRM-004 个人排行规格与当前范围过滤实现不一致（decided）
- 关联裁决：DEC-AIGICRM-005 激励查询分享制与组织范围查询实现冲突（decided）
- 关联裁决：DEC-AIGICRM-027 激励分类与客户开发类型（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：IncentiveStatsService.getCustomerRecords/markRead；IncentiveAccessService
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：激励链
- 关联需求：REQ-AIGICRM-incentive-S01, REQ-AIGICRM-incentive-S02, REQ-AIGICRM-incentive-S03, REQ-AIGICRM-incentive-S04, REQ-AIGICRM-incentive-S05, REQ-AIGICRM-incentive-S06
- 关联裁决/差异：DEC-AIGICRM-003, DEC-AIGICRM-004, DEC-AIGICRM-005, DEC-AIGICRM-027
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-INC-003 激励统计/排行

#### A. 标识

- Epic：四项服务佐证化：上传/计分/分享/已读/排行
- 模块 / 子模块 / 菜单 / 页面 / 入口：四项激励 / — / 激励统计/排行 / PC /incentive/stats；小程序 ranking / 场景 INC-03
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 INC-03；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：四项服务佐证化：上传/计分/分享/已读/排行
- 用户价值：持 incentive:stats:view/rank:view 能完成“看分类统计/客户排行/个人排行/阅读排行；导出”，得到“返回统计表/排行/导出；无权限 403”。
- 业务价值：激励链
- 不做的代价：100人上限 DEC-003；个人排行口径 DEC-004
- 成功指标：返回统计表/排行/导出；无权限 403（可观测性待补）
- 需求意图：看分类统计/客户排行/个人排行/阅读排行；导出
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：持 incentive:stats:view/rank:view
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：incentive:stats:view, person-rank:export
- 数据范围：7 档 + 分享制 + 客户可见
- 对象/行级授权：客户/分类/附件/分享对象
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：incentive:stats:view；person-rank:export 单独码
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：incentive:stats:view, person-rank:export
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：看分类统计/客户排行/个人排行/阅读排行；导出
- API：见 K（模块端点数 22，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：看分类统计/客户排行/个人排行/阅读排行；导出
2. 系统：分类统计按分类树聚合
3. 系统：客户排行/个人排行按范围/分享口径
4. 系统：阅读统计按月聚合（LIMIT 100）
5. 系统：返回统计表/排行/导出；无权限 403

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员按 stats_view 范围；个人排行代码按 statsVisibleUserIds 过滤（与主规格冲突）
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：激励记录 biz_incentive_record.deleted 0 → 1（触发：删除；副作用：软删；清理已读；重算积分/排行缓存）
- 状态机：激励记录 biz_incentive_record.shared 0 → 1（触发：分享开关；副作用：可见性变化；排行/统计缓存）
- 写表/字段：biz_incentive_category, biz_incentive_record, file_row_access
- 事件/消息：无
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：无

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_incentive_category | id, parent_id, category_name, category_code, score, sort_order, status, created_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_incentive_record | id, user_id, category_id, customer_id, period, industry, related_products, specific_product | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| file_row_access | uploader_id, perms | Long | — | — | — | 【P4.1 2026-11-27】激励文件行级访问信息（非表字段）。 <p>仅在… |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/incentive/categories | incentive:view | incentiveService.getCategoryTree |  | Result<List<BizIncentiveCategory>> | 未标注 | 未标注 | 未标注 |
| POST | /api/incentive/categories | incentive:edit | incentiveService.createCategory | @RequestBody BizIncentiveCategory category | Result<Void> | 未标注 | 未标注 | 未标注 |
| PUT | /api/incentive/categories/{id} | incentive:edit | incentiveService.updateCategory | @PathVariable Long id, @RequestBody BizIncentiveCa… | Result<Void> | 未标注 | 未标注 | 未标注 |
| DELETE | /api/incentive/categories/{id} | incentive:edit | incentiveService.deleteCategory | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/incentive/records | incentive:view | incentiveService.getRecords |  | Result<List<BizIncentiveRecord>> | 未标注 | 未标注 | 未标注 |
| POST | /api/incentive/records | incentive:add | incentiveService.addRecord | @RequestBody BizIncentiveRecord record | Result<Void> | 未标注 | 未标注 | 未标注 |
| PUT | /api/incentive/records/{id} | incentive:view | incentiveService.updateRecord | @PathVariable Long id, @RequestBody BizIncentiveRe… | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/incentive/records/{id}/remove-file | incentive:view | incentiveService.removeFile | @PathVariable Long id, @RequestBody RemoveFileBody… | Result<Void> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /incentive/stats；小程序 ranking
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；incentive:stats:view；person-rank:export 单独码
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 看分类统计/客户排行/个人排行/阅读排行；导出 | 持 incentive:stats:view/rank:vi… | 站内/页面状态 | 无 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given incentive:stats:view；person-rank:export 单独码 When 看分类统计/客户排行/个人排行/阅读排行；导出 Then 返回统计表/排行/导出；无权限 403
- 权限：Given 无权限/超范围 When 看分类统计/客户排行/个人排行/阅读排行；导出 Then 403/400，不泄露对象数据
- 边界：Given 100人上限 DEC-003；个人排行口径 DEC-004 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：100人上限 DEC-003；个人排行口径 DEC-004 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-003 激励阅读统计的成员上限（decided）
- 关联裁决：DEC-AIGICRM-004 个人排行规格与当前范围过滤实现不一致（decided）
- 关联裁决：DEC-AIGICRM-005 激励查询分享制与组织范围查询实现冲突（decided）
- 关联裁决：DEC-AIGICRM-027 激励分类与客户开发类型（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：IncentiveStatsService.computeScoreboard/monthlyReadAggregate；stats.vue
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：激励链
- 关联需求：REQ-AIGICRM-incentive-S01, REQ-AIGICRM-incentive-S02, REQ-AIGICRM-incentive-S03, REQ-AIGICRM-incentive-S04, REQ-AIGICRM-incentive-S05, REQ-AIGICRM-incentive-S06
- 关联裁决/差异：DEC-AIGICRM-003, DEC-AIGICRM-004, DEC-AIGICRM-005, DEC-AIGICRM-027
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-INC-004 激励编辑/删除

#### A. 标识

- Epic：四项服务佐证化：上传/计分/分享/已读/排行
- 模块 / 子模块 / 菜单 / 页面 / 入口：四项激励 / — / 激励编辑/删除 / PC /incentive/search 行操作；小程序 detail / 场景 INC-04
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 INC-04；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：四项服务佐证化：上传/计分/分享/已读/排行
- 用户价值：本人/授权 can_edit/can_delete 能完成“编辑记录/分享开关；删除记录；移除附件”，得到“成功刷新/重算；越权 403”。
- 业务价值：激励链
- 不做的代价：附件重算运行态未测
- 成功指标：成功刷新/重算；越权 403（可观测性待补）
- 需求意图：编辑记录/分享开关；删除记录；移除附件
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：本人/授权 can_edit/can_delete
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：incentive:view
- 数据范围：7 档 + 分享制 + 客户可见
- 对象/行级授权：客户/分类/附件/分享对象
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：incentive:view + 本人/admin/can_edit/can_delete；新附件须本人上传
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：incentive:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：编辑记录/分享开关；删除记录；移除附件
- API：见 K（模块端点数 22，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：编辑记录/分享开关；删除记录；移除附件
2. 系统：编辑他人不可改 shared
3. 系统：附件移除解绑并重算积分/统计缓存
4. 系统：删除软删+清理已读+回收站
5. 系统：成功刷新/重算；越权 403

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员按授权面板；can_edit 不等于 can_delete
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：激励记录 biz_incentive_record.deleted 0 → 1（触发：删除；副作用：软删；清理已读；重算积分/排行缓存）
- 状态机：激励记录 biz_incentive_record.shared 0 → 1（触发：分享开关；副作用：可见性变化；排行/统计缓存）
- 写表/字段：biz_incentive_category, biz_incentive_record, file_row_access
- 事件/消息：无
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：无

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_incentive_category | id, parent_id, category_name, category_code, score, sort_order, status, created_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_incentive_record | id, user_id, category_id, customer_id, period, industry, related_products, specific_product | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| file_row_access | uploader_id, perms | Long | — | — | — | 【P4.1 2026-11-27】激励文件行级访问信息（非表字段）。 <p>仅在… |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/incentive/categories | incentive:view | incentiveService.getCategoryTree |  | Result<List<BizIncentiveCategory>> | 未标注 | 未标注 | 未标注 |
| POST | /api/incentive/categories | incentive:edit | incentiveService.createCategory | @RequestBody BizIncentiveCategory category | Result<Void> | 未标注 | 未标注 | 未标注 |
| PUT | /api/incentive/categories/{id} | incentive:edit | incentiveService.updateCategory | @PathVariable Long id, @RequestBody BizIncentiveCa… | Result<Void> | 未标注 | 未标注 | 未标注 |
| DELETE | /api/incentive/categories/{id} | incentive:edit | incentiveService.deleteCategory | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/incentive/records | incentive:view | incentiveService.getRecords |  | Result<List<BizIncentiveRecord>> | 未标注 | 未标注 | 未标注 |
| POST | /api/incentive/records | incentive:add | incentiveService.addRecord | @RequestBody BizIncentiveRecord record | Result<Void> | 未标注 | 未标注 | 未标注 |
| PUT | /api/incentive/records/{id} | incentive:view | incentiveService.updateRecord | @PathVariable Long id, @RequestBody BizIncentiveRe… | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/incentive/records/{id}/remove-file | incentive:view | incentiveService.removeFile | @PathVariable Long id, @RequestBody RemoveFileBody… | Result<Void> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /incentive/search 行操作；小程序 detail
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；incentive:view + 本人/admin/can_edit/can_delete；新附件须本人上传
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 编辑记录/分享开关；删除记录；移除附件 | 本人/授权 can_edit/can_delete | 站内/页面状态 | 无 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given incentive:view + 本人/admin/can_edit/can_delete；新附件须本人上传 When 编辑记录/分享开关；删除记录；移除附件 Then 成功刷新/重算；越权 403
- 权限：Given 无权限/超范围 When 编辑记录/分享开关；删除记录；移除附件 Then 403/400，不泄露对象数据
- 边界：Given 附件重算运行态未测 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：附件重算运行态未测 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-003 激励阅读统计的成员上限（decided）
- 关联裁决：DEC-AIGICRM-004 个人排行规格与当前范围过滤实现不一致（decided）
- 关联裁决：DEC-AIGICRM-005 激励查询分享制与组织范围查询实现冲突（decided）
- 关联裁决：DEC-AIGICRM-027 激励分类与客户开发类型（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：IncentiveService.updateRecord/deleteRecord；FileMutationService
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：激励链
- 关联需求：REQ-AIGICRM-incentive-S01, REQ-AIGICRM-incentive-S02, REQ-AIGICRM-incentive-S03, REQ-AIGICRM-incentive-S04, REQ-AIGICRM-incentive-S05, REQ-AIGICRM-incentive-S06
- 关联裁决/差异：DEC-AIGICRM-003, DEC-AIGICRM-004, DEC-AIGICRM-005, DEC-AIGICRM-027
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-REM-001 提醒列表/角标

#### A. 标识

- Epic：提醒是业务事件的待办，不是独立消息中心
- 模块 / 子模块 / 菜单 / 页面 / 入口：提醒管理 / — / 提醒列表/角标 / PC /reminder；小程序 reminder/index；工作台角标 / 场景 REM-01
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 REM-01；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：提醒是业务事件的待办，不是独立消息中心
- 用户价值：持 reminder:view 的人 能完成“打开提醒列表，按类型/负责人/部门筛选；看角标”，得到“返回提醒列表/计数；越权 403”。
- 业务价值：客户保护期→提醒
- 不做的代价：定时/运行态未测
- 成功指标：返回提醒列表/计数；越权 403（可观测性待补）
- 需求意图：打开提醒列表，按类型/负责人/部门筛选；看角标
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：持 reminder:view 的人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：reminder:view
- 数据范围：7 档 + 提醒接收人/分享对象
- 对象/行级授权：接收人/客户/分享
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：reminder:view；负责人数据范围
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：reminder:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：打开提醒列表，按类型/负责人/部门筛选；看角标
- API：见 K（模块端点数 7，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：打开提醒列表，按类型/负责人/部门筛选；看角标
2. 系统：六类提醒（到期/开票超期/从未开票/三类分享）
3. 系统：列表/详情/角标同口径
4. 系统：去重键防重
5. 系统：返回提醒列表/计数；越权 403

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员按范围；负责人筛选用 /common/scope/users
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：无显式状态迁移（以 F 的行为为准）
- 写表/字段：biz_reminder
- 事件/消息：列表/角标；无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：列表/角标；无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_reminder | id, customer_id, reminder_type, owner_id, office_id, overdue_days, status, processed_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/reminder/list | reminder:view | reminderService.page |  | Result<IPage<BizReminder>> | 未标注 | 未标注 | 未标注 |
| GET | /api/reminder/expiring-list | reminder:view | reminderService.expiringPage |  | Result<IPage<Map<String, Object>>> | 未标注 | 未标注 | 未标注 |
| GET | /api/reminder/{id} | reminder:view | reminderService.detail | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/reminder/pending-count | reminder:view | reminderService.pendingCount |  | Result<Long> | 未标注 | 未标注 | 未标注 |
| POST | /api/reminder/ensure-expiring | reminder:ensure | reminderService.ensureExpiring |  | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/reminder/{id}/process | reminder:view | reminderService.process | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| DELETE | /api/reminder/{id} | reminder:view | reminderService.delete | @PathVariable Long id, | Result<Void> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /reminder；小程序 reminder/index；工作台角标
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；reminder:view；负责人数据范围
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 打开提醒列表，按类型/负责人/部门筛选；看角标 | 持 reminder:view 的人 | 站内/页面状态 | 列表/角标；无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given reminder:view；负责人数据范围 When 打开提醒列表，按类型/负责人/部门筛选；看角标 Then 返回提醒列表/计数；越权 403
- 权限：Given 无权限/超范围 When 打开提醒列表，按类型/负责人/部门筛选；看角标 Then 403/400，不泄露对象数据
- 边界：Given 定时/运行态未测 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：定时/运行态未测 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-013 客户保护期规则（decided）
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：ReminderController；ReminderService.page/expiringPage；reminder/index.vue
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：客户保护期→提醒
- 关联需求：REQ-AIGICRM-reminder-S01, REQ-AIGICRM-reminder-S02, REQ-AIGICRM-reminder-S03, REQ-AIGICRM-reminder-S04, REQ-AIGICRM-reminder-S05, REQ-AIGICRM-reminder-S06
- 关联裁决/差异：DEC-AIGICRM-013, DEC-AIGICRM-015
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-REM-002 提醒处理/删除

#### A. 标识

- Epic：提醒是业务事件的待办，不是独立消息中心
- 模块 / 子模块 / 菜单 / 页面 / 入口：提醒管理 / — / 提醒处理/删除 / PC /reminder；小程序 reminder/index / 场景 REM-02
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 REM-02；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：提醒是业务事件的待办，不是独立消息中心
- 用户价值：提醒可见人 能完成“标记完成/删除提醒”，得到“成功刷新列表/角标；重复处理幂等”。
- 业务价值：提醒链
- 不做的代价：死 pending 清理运行态未测
- 成功指标：成功刷新列表/角标；重复处理幂等（可观测性待补）
- 需求意图：标记完成/删除提醒
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：提醒可见人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：reminder:view
- 数据范围：7 档 + 提醒接收人/分享对象
- 对象/行级授权：接收人/客户/分享
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：reminder:view；assertVisible 防猜 ID
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：reminder:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：标记完成/删除提醒
- API：见 K（模块端点数 7，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：标记完成/删除提醒
2. 系统：process 仅 pending
3. 系统：processed 幂等
4. 系统：删除进回收站
5. 系统：清理死 pending
6. 系统：成功刷新列表/角标；重复处理幂等

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员按范围
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：无显式状态迁移（以 F 的行为为准）
- 写表/字段：biz_reminder
- 事件/消息：无
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：无

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_reminder | id, customer_id, reminder_type, owner_id, office_id, overdue_days, status, processed_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/reminder/expiring-list | reminder:view | reminderService.expiringPage |  | Result<IPage<Map<String, Object>>> | 未标注 | 未标注 | 未标注 |
| GET | /api/reminder/list | reminder:view | reminderService.page |  | Result<IPage<BizReminder>> | 未标注 | 未标注 | 未标注 |
| GET | /api/reminder/{id} | reminder:view | reminderService.detail | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/reminder/pending-count | reminder:view | reminderService.pendingCount |  | Result<Long> | 未标注 | 未标注 | 未标注 |
| POST | /api/reminder/ensure-expiring | reminder:ensure | reminderService.ensureExpiring |  | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/reminder/{id}/process | reminder:view | reminderService.process | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| DELETE | /api/reminder/{id} | reminder:view | reminderService.delete | @PathVariable Long id, | Result<Void> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /reminder；小程序 reminder/index
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；reminder:view；assertVisible 防猜 ID
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 标记完成/删除提醒 | 提醒可见人 | 站内/页面状态 | 无 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given reminder:view；assertVisible 防猜 ID When 标记完成/删除提醒 Then 成功刷新列表/角标；重复处理幂等
- 权限：Given 无权限/超范围 When 标记完成/删除提醒 Then 403/400，不泄露对象数据
- 边界：Given 死 pending 清理运行态未测 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：死 pending 清理运行态未测 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-013 客户保护期规则（decided）
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：ReminderService.process/delete；ReminderController
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：提醒链
- 关联需求：REQ-AIGICRM-reminder-S01, REQ-AIGICRM-reminder-S02, REQ-AIGICRM-reminder-S03, REQ-AIGICRM-reminder-S04, REQ-AIGICRM-reminder-S05, REQ-AIGICRM-reminder-S06
- 关联裁决/差异：DEC-AIGICRM-013, DEC-AIGICRM-015
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-REM-003 提醒生成/去重

#### A. 标识

- Epic：提醒是业务事件的待办，不是独立消息中心
- 模块 / 子模块 / 菜单 / 页面 / 入口：提醒管理 / — / 提醒生成/去重 / 每日凌晨任务；客户财务/保护期变化 / 场景 REM-03
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 REM-03；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：提醒是业务事件的待办，不是独立消息中心
- 用户价值：系统任务/业务事件 能完成“客户到期/开票/分享事件触发，物化提醒”，得到“生成/清理提醒；失败记日志”。
- 业务价值：客户→提醒
- 不做的代价：定时任务/运行态未测；360/365 文档冲突
- 成功指标：生成/清理提醒；失败记日志（可观测性待补）
- 需求意图：客户到期/开票/分享事件触发，物化提醒
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：系统任务/业务事件
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：未在场景中列码（见 7.1 控制器注解）
- 数据范围：7 档 + 提醒接收人/分享对象
- 对象/行级授权：接收人/客户/分享
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：系统任务；业务事务后置
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：按角色/范围配置
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：客户到期/开票/分享事件触发，物化提醒
- API：见 K（模块端点数 7，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：客户到期/开票/分享事件触发，物化提醒
2. 系统：按统一业务键去重
3. 系统：到期 30 天含边界
4. 系统：财务变化清旧提醒/重建
5. 系统：分享生成 share_to
6. 系统：生成/清理提醒；失败记日志

#### G. 备选流程

- A1：角色差异 → 对所有角色一致；可见性按负责人范围
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：无显式状态迁移（以 F 的行为为准）
- 写表/字段：biz_reminder
- 事件/消息：提醒列表/角标；无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：提醒列表/角标；无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_reminder | id, customer_id, reminder_type, owner_id, office_id, overdue_days, status, processed_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/reminder/expiring-list | reminder:view | reminderService.expiringPage |  | Result<IPage<Map<String, Object>>> | 未标注 | 未标注 | 未标注 |
| GET | /api/reminder/list | reminder:view | reminderService.page |  | Result<IPage<BizReminder>> | 未标注 | 未标注 | 未标注 |
| GET | /api/reminder/{id} | reminder:view | reminderService.detail | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/reminder/pending-count | reminder:view | reminderService.pendingCount |  | Result<Long> | 未标注 | 未标注 | 未标注 |
| POST | /api/reminder/ensure-expiring | reminder:ensure | reminderService.ensureExpiring |  | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/reminder/{id}/process | reminder:view | reminderService.process | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| DELETE | /api/reminder/{id} | reminder:view | reminderService.delete | @PathVariable Long id, | Result<Void> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：每日凌晨任务；客户财务/保护期变化
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；系统任务；业务事务后置
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 客户到期/开票/分享事件触发，物化提醒 | 系统任务/业务事件 | 站内/页面状态 | 提醒列表/角标；无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given 系统任务；业务事务后置 When 客户到期/开票/分享事件触发，物化提醒 Then 生成/清理提醒；失败记日志
- 权限：Given 无权限/超范围 When 客户到期/开票/分享事件触发，物化提醒 Then 403/400，不泄露对象数据
- 边界：Given 定时任务/运行态未测；360/365 文档冲突 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：定时任务/运行态未测；360/365 文档冲突 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-013 客户保护期规则（decided）
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：CustomerExpireTask；ReminderService；CustomerFinanceService
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：客户→提醒
- 关联需求：REQ-AIGICRM-reminder-S01, REQ-AIGICRM-reminder-S02, REQ-AIGICRM-reminder-S03, REQ-AIGICRM-reminder-S04, REQ-AIGICRM-reminder-S05, REQ-AIGICRM-reminder-S06
- 关联裁决/差异：DEC-AIGICRM-013, DEC-AIGICRM-015
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-APR-001 提交审批

#### A. 标识

- Epic：审批闭环：提交→节点→通过/驳回→执行→审计
- 模块 / 子模块 / 菜单 / 页面 / 入口：审批管理 / — / 提交审批 / PC 客户/公海/存储入口；小程序 customer/sea / 场景 APR-01
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 APR-01；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：审批闭环：提交→节点→通过/驳回→执行→审计
- 用户价值：申请人（持 approval:view + 业务码） 能完成“在客户/公海/存储入口发起 claim/transfer/extend/storage”，得到“成功返回提交成功；类型不支持/无权限/客户不合法 400/403”。
- 业务价值：审批链
- 不做的代价：审批空范围 P1 DEC-024；无审批消息
- 成功指标：成功返回提交成功；类型不支持/无权限/客户不合法 400/403（可观测性待补）
- 需求意图：在客户/公海/存储入口发起 claim/transfer/extend/storage
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：申请人（持 approval:view + 业务码）
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：approval:view
- 数据范围：7 档 + 节点参与（我的/我发起）
- 对象/行级授权：审批节点参与
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：approval:view + 业务码；客户/池/接收人校验；storage 资格
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：approval:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：在客户/公海/存储入口发起 claim/transfer/extend/storage
- API：见 K（模块端点数 11，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：在客户/公海/存储入口发起 claim/transfer/extend/storage
2. 系统：normalize 类型
3. 系统：校验业务
4. 系统：取号 P2026-NNN
5. 系统：创建 reviewing
6. 系统：实例化节点
7. 系统：当前节点 pending
8. 系统：成功返回提交成功；类型不支持/无权限/客户不合法 400/403

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员按业务码；审批人由流程配置/角色/直属领导决定
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：审批单 biz_approval.status reviewing → approved（触发：当前节点通过且无后续节点；副作用：执行领域动作；写审计）
- 状态机：审批单 biz_approval.status reviewing → rejected（触发：当前节点驳回；副作用：作废同单其他pending节点；释放claim锁）
- 状态机：审批节点 biz_approval_node.status pending → approved（触发：审批人通过；副作用：推进下一节点/执行动作）
- 状态机：审批节点 biz_approval_node.status pending → rejected（触发：审批人驳回/同单驳回；副作用：作废其他pending/waiting节点）
- 写表/字段：biz_approval, biz_approval_config, biz_approval_flow, biz_approval_node
- 事件/消息：审批人待办（无站内信/推送）；申请人看状态
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：审批人待办（无站内信/推送）；申请人看状态

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_approval | id, approval_code, approval_type, applicant_id, customer_id, current_node, action_after_approve, extra_data | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_approval_config | id, flow_name, flow_type, approver_type, approver_ids, sign_mode, sort_order, status | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_approval_flow | id, flow_type, flow_name, approver_role_id, sort_order, status, created_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_approval_node | id, approval_id, approver_id, node_order, action, comment, operated_at, config_id | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| POST | /api/approval/{id}/approve | approval:approve | approvalService.approve | @PathVariable Long id, @RequestBody(required = fal… | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/approval/{id}/reject | approval:reject | approvalService.reject | @PathVariable Long id, @RequestBody(required = fal… | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/approval/config/list | system:config:view | configService.list |  | Result<List<BizApprovalConfig>> | 未标注 | 未标注 | 未标注 |
| POST | /api/approval/config/ | system:config:edit | configService.create | @RequestBody BizApprovalConfig config | Result<BizApprovalConfig> | 未标注 | 未标注 | 未标注 |
| PUT | /api/approval/config/{id} | system:config:edit | configService.update | @PathVariable Long id, @RequestBody BizApprovalCon… | Result<Void> | 未标注 | 未标注 | 未标注 |
| DELETE | /api/approval/config/{id} | system:config:edit | configService.delete | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/approval/list | approval:view | approvalService.page |  | Result<IPage<BizApproval>> | 未标注 | 未标注 | 未标注 |
| GET | /api/approval/{id} | approval:view | approvalService.detail | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC 客户/公海/存储入口；小程序 customer/sea
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；approval:view + 业务码；客户/池/接收人校验；storage 资格
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 在客户/公海/存储入口发起 claim/transfer/extend/stor… | 申请人（持 approval:view + 业务码） | 站内/页面状态 | 审批人待办（无站内信/推送）；申请人看状态 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given approval:view + 业务码；客户/池/接收人校验；storage 资格 When 在客户/公海/存储入口发起 claim/transfer/extend/storage Then 成功返回提交成功；类型不支持/无权限/客户不合法 400/403
- 权限：Given 无权限/超范围 When 在客户/公海/存储入口发起 claim/transfer/extend/storage Then 403/400，不泄露对象数据
- 边界：Given 审批空范围 P1 DEC-024；无审批消息 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：审批空范围 P1 DEC-024；无审批消息 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-024 审批空范围下列表/统计可能失去过滤（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：ApprovalController.java:44；ApprovalService.submit:261；validateClaimSubmit/validateTransferSubmit；BizApproval/Node
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：审批链
- 关联需求：REQ-AIGICRM-approval-S01, REQ-AIGICRM-approval-S02, REQ-AIGICRM-approval-S03, REQ-AIGICRM-approval-S04, REQ-AIGICRM-approval-S05, REQ-AIGICRM-approval-S06
- 关联裁决/差异：DEC-AIGICRM-015, DEC-AIGICRM-024
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-APR-002 审批列表/详情

#### A. 标识

- Epic：审批闭环：提交→节点→通过/驳回→执行→审计
- 模块 / 子模块 / 菜单 / 页面 / 入口：审批管理 / — / 审批列表/详情 / PC /approval；小程序 approval/index / 场景 APR-02
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 APR-02；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：审批闭环：提交→节点→通过/驳回→执行→审计
- 用户价值：审批人/申请人 能完成“看待审批/我发起/全部；打开详情；看节点时间线”，得到“返回列表/详情/计数；越权 404/403”。
- 业务价值：审批链
- 不做的代价：空范围列表 fail-open P1 DEC-024；列表/详情一致性待运行
- 成功指标：返回列表/详情/计数；越权 404/403（可观测性待补）
- 需求意图：看待审批/我发起/全部；打开详情；看节点时间线
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：审批人/申请人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：approval:view
- 数据范围：7 档 + 节点参与（我的/我发起）
- 对象/行级授权：审批节点参与
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：approval:view；数据范围；详情需申请人/节点审批人/范围内
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：approval:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：看待审批/我发起/全部；打开详情；看节点时间线
- API：见 K（模块端点数 11，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：看待审批/我发起/全部；打开详情；看节点时间线
2. 系统：列表按 scope+本人参与过滤
3. 系统：详情 canViewApproval
4. 系统：节点状态/当前审批人
5. 系统：返回列表/详情/计数；越权 404/403

#### G. 备选流程

- A1：角色差异 → admin 全量；总监/组织负责人看下级；审批人只看自己节点；申请人看自己
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：审批单 biz_approval.status reviewing → approved（触发：当前节点通过且无后续节点；副作用：执行领域动作；写审计）
- 状态机：审批单 biz_approval.status reviewing → rejected（触发：当前节点驳回；副作用：作废同单其他pending节点；释放claim锁）
- 状态机：审批节点 biz_approval_node.status pending → approved（触发：审批人通过；副作用：推进下一节点/执行动作）
- 状态机：审批节点 biz_approval_node.status pending → rejected（触发：审批人驳回/同单驳回；副作用：作废其他pending/waiting节点）
- 写表/字段：biz_approval, biz_approval_config, biz_approval_flow, biz_approval_node
- 事件/消息：待审批计数；无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：待审批计数；无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_approval | id, approval_code, approval_type, applicant_id, customer_id, current_node, action_after_approve, extra_data | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_approval_config | id, flow_name, flow_type, approver_type, approver_ids, sign_mode, sort_order, status | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_approval_flow | id, flow_type, flow_name, approver_role_id, sort_order, status, created_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_approval_node | id, approval_id, approver_id, node_order, action, comment, operated_at, config_id | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/approval/config/list | system:config:view | configService.list |  | Result<List<BizApprovalConfig>> | 未标注 | 未标注 | 未标注 |
| GET | /api/approval/list | approval:view | approvalService.page |  | Result<IPage<BizApproval>> | 未标注 | 未标注 | 未标注 |
| POST | /api/approval/{id}/approve | approval:approve | approvalService.approve | @PathVariable Long id, @RequestBody(required = fal… | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/approval/{id}/reject | approval:reject | approvalService.reject | @PathVariable Long id, @RequestBody(required = fal… | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/approval/config/ | system:config:edit | configService.create | @RequestBody BizApprovalConfig config | Result<BizApprovalConfig> | 未标注 | 未标注 | 未标注 |
| PUT | /api/approval/config/{id} | system:config:edit | configService.update | @PathVariable Long id, @RequestBody BizApprovalCon… | Result<Void> | 未标注 | 未标注 | 未标注 |
| DELETE | /api/approval/config/{id} | system:config:edit | configService.delete | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/approval/{id} | approval:view | approvalService.detail | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /approval；小程序 approval/index
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；approval:view；数据范围；详情需申请人/节点审批人/范围内
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 看待审批/我发起/全部；打开详情；看节点时间线 | 审批人/申请人 | 站内/页面状态 | 待审批计数；无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given approval:view；数据范围；详情需申请人/节点审批人/范围内 When 看待审批/我发起/全部；打开详情；看节点时间线 Then 返回列表/详情/计数；越权 404/403
- 权限：Given 无权限/超范围 When 看待审批/我发起/全部；打开详情；看节点时间线 Then 403/400，不泄露对象数据
- 边界：Given 空范围列表 fail-open P1 DEC-024；列表/详情一致性待运行 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：空范围列表 fail-open P1 DEC-024；列表/详情一致性待运行 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-024 审批空范围下列表/统计可能失去过滤（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：ApprovalController.java:/list,/statistics,/{id}；ApprovalService.page/applyDataScope/canViewApproval
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：审批链
- 关联需求：REQ-AIGICRM-approval-S01, REQ-AIGICRM-approval-S02, REQ-AIGICRM-approval-S03, REQ-AIGICRM-approval-S04, REQ-AIGICRM-approval-S05, REQ-AIGICRM-approval-S06
- 关联裁决/差异：DEC-AIGICRM-015, DEC-AIGICRM-024
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-APR-003 审批通过

#### A. 标识

- Epic：审批闭环：提交→节点→通过/驳回→执行→审计
- 模块 / 子模块 / 菜单 / 页面 / 入口：审批管理 / — / 审批通过 / PC /approval；小程序 approval/detail / 场景 APR-03
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 APR-03；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：审批闭环：提交→节点→通过/驳回→执行→审计
- 用户价值：当前节点审批人 能完成“打开待审批→填意见→通过（可调延期天数）”，得到“成功刷新；重复处理 400“该审批已处理”；越权 403”。
- 业务价值：审批→客户/公海/文件
- 不做的代价：执行动作/运行态未测；空范围风险
- 成功指标：成功刷新；重复处理 400“该审批已处理”；越权 403（可观测性待补）
- 需求意图：打开待审批→填意见→通过（可调延期天数）
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：当前节点审批人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：未在场景中列码（见 7.1 控制器注解）
- 数据范围：7 档 + 节点参与（我的/我发起）
- 对象/行级授权：审批节点参与
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：节点审批人匹配；条件更新 pending→approved；申请人不得自审
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：按角色/范围配置
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：打开待审批→填意见→通过（可调延期天数）
- API：见 K（模块端点数 11，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：打开待审批→填意见→通过（可调延期天数）
2. 系统：阶段内 ANY/ALL
3. 系统：阶段完成激活下一阶段
4. 系统：末节点 finalize
5. 系统：执行 claim/transfer/extend/storage
6. 系统：成功刷新；重复处理 400“该审批已处理”；越权 403

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员按节点；admin 也需 approval:approve
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：审批单 biz_approval.status reviewing → approved（触发：当前节点通过且无后续节点；副作用：执行领域动作；写审计）
- 状态机：审批单 biz_approval.status reviewing → rejected（触发：当前节点驳回；副作用：作废同单其他pending节点；释放claim锁）
- 状态机：审批节点 biz_approval_node.status pending → approved（触发：审批人通过；副作用：推进下一节点/执行动作）
- 状态机：审批节点 biz_approval_node.status pending → rejected（触发：审批人驳回/同单驳回；副作用：作废其他pending/waiting节点）
- 写表/字段：biz_approval, biz_approval_config, biz_approval_flow, biz_approval_node
- 事件/消息：执行结果：改 owner/claim_date/quota；无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：执行结果：改 owner/claim_date/quota；无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_approval | id, approval_code, approval_type, applicant_id, customer_id, current_node, action_after_approve, extra_data | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_approval_config | id, flow_name, flow_type, approver_type, approver_ids, sign_mode, sort_order, status | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_approval_flow | id, flow_type, flow_name, approver_role_id, sort_order, status, created_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_approval_node | id, approval_id, approver_id, node_order, action, comment, operated_at, config_id | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| POST | /api/approval/{id}/approve | approval:approve | approvalService.approve | @PathVariable Long id, @RequestBody(required = fal… | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/approval/{id}/reject | approval:reject | approvalService.reject | @PathVariable Long id, @RequestBody(required = fal… | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/approval/config/list | system:config:view | configService.list |  | Result<List<BizApprovalConfig>> | 未标注 | 未标注 | 未标注 |
| POST | /api/approval/config/ | system:config:edit | configService.create | @RequestBody BizApprovalConfig config | Result<BizApprovalConfig> | 未标注 | 未标注 | 未标注 |
| PUT | /api/approval/config/{id} | system:config:edit | configService.update | @PathVariable Long id, @RequestBody BizApprovalCon… | Result<Void> | 未标注 | 未标注 | 未标注 |
| DELETE | /api/approval/config/{id} | system:config:edit | configService.delete | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/approval/list | approval:view | approvalService.page |  | Result<IPage<BizApproval>> | 未标注 | 未标注 | 未标注 |
| GET | /api/approval/{id} | approval:view | approvalService.detail | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /approval；小程序 approval/detail
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；节点审批人匹配；条件更新 pending→approved；申请人不得自审
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 打开待审批→填意见→通过（可调延期天数） | 当前节点审批人 | 站内/页面状态 | 执行结果：改 owner/claim_date/quota；无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given 节点审批人匹配；条件更新 pending→approved；申请人不得自审 When 打开待审批→填意见→通过（可调延期天数） Then 成功刷新；重复处理 400“该审批已处理”；越权 403
- 权限：Given 无权限/超范围 When 打开待审批→填意见→通过（可调延期天数） Then 403/400，不泄露对象数据
- 边界：Given 执行动作/运行态未测；空范围风险 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：执行动作/运行态未测；空范围风险 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-024 审批空范围下列表/统计可能失去过滤（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：ApprovalService.approve:639；advanceApproval；finalizeApproval；applyApprovalAction
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：审批→客户/公海/文件
- 关联需求：REQ-AIGICRM-approval-S01, REQ-AIGICRM-approval-S02, REQ-AIGICRM-approval-S03, REQ-AIGICRM-approval-S04, REQ-AIGICRM-approval-S05, REQ-AIGICRM-approval-S06
- 关联裁决/差异：DEC-AIGICRM-015, DEC-AIGICRM-024
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-APR-004 驳回/转交/超时

#### A. 标识

- Epic：审批闭环：提交→节点→通过/驳回→执行→审计
- 模块 / 子模块 / 菜单 / 页面 / 入口：审批管理 / — / 驳回/转交/超时 / PC /approval；小程序 approval/detail / 场景 APR-04
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 APR-04；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：审批闭环：提交→节点→通过/驳回→执行→审计
- 用户价值：审批人/管理员 能完成“驳回（填意见）；管理员转交节点；超时任务解锁”，得到“成功刷新；重复操作 400；越权 403”。
- 业务价值：审批链
- 不做的代价：超时/并发运行态未测
- 成功指标：成功刷新；重复操作 400；越权 403（可观测性待补）
- 需求意图：驳回（填意见）；管理员转交节点；超时任务解锁
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：审批人/管理员
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：approval:reject, approval:transfer
- 数据范围：7 档 + 节点参与（我的/我发起）
- 对象/行级授权：审批节点参与
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：节点审批人；approval:reject；approval:transfer（管理员）
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：approval:reject, approval:transfer
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：驳回（填意见）；管理员转交节点；超时任务解锁
- API：见 K（模块端点数 11，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：驳回（填意见）；管理员转交节点；超时任务解锁
2. 系统：驳回
3. 系统：节点/整单 rejected
4. 系统：作废其他 pending/waiting
5. 系统：释放 claim 锁
6. 系统：转交改 approver
7. 系统：超时释放池行+作废 claim
8. 系统：成功刷新；重复操作 400；越权 403

#### G. 备选流程

- A1：角色差异 → admin 可转交；审批人按节点；申请人不能驳回自己
- A2：驳回/超时 → 超时/并发运行态未测

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：审批单 biz_approval.status reviewing → approved（触发：当前节点通过且无后续节点；副作用：执行领域动作；写审计）
- 状态机：审批单 biz_approval.status reviewing → rejected（触发：当前节点驳回；副作用：作废同单其他pending节点；释放claim锁）
- 状态机：审批节点 biz_approval_node.status pending → approved（触发：审批人通过；副作用：推进下一节点/执行动作）
- 状态机：审批节点 biz_approval_node.status pending → rejected（触发：审批人驳回/同单驳回；副作用：作废其他pending/waiting节点）
- 写表/字段：biz_approval, biz_approval_config, biz_approval_flow, biz_approval_node
- 事件/消息：申请人看驳回；无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：申请人看驳回；无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_approval | id, approval_code, approval_type, applicant_id, customer_id, current_node, action_after_approve, extra_data | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_approval_config | id, flow_name, flow_type, approver_type, approver_ids, sign_mode, sort_order, status | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_approval_flow | id, flow_type, flow_name, approver_role_id, sort_order, status, created_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_approval_node | id, approval_id, approver_id, node_order, action, comment, operated_at, config_id | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/approval/config/list | system:config:view | configService.list |  | Result<List<BizApprovalConfig>> | 未标注 | 未标注 | 未标注 |
| POST | /api/approval/config/ | system:config:edit | configService.create | @RequestBody BizApprovalConfig config | Result<BizApprovalConfig> | 未标注 | 未标注 | 未标注 |
| PUT | /api/approval/config/{id} | system:config:edit | configService.update | @PathVariable Long id, @RequestBody BizApprovalCon… | Result<Void> | 未标注 | 未标注 | 未标注 |
| DELETE | /api/approval/config/{id} | system:config:edit | configService.delete | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/approval/list | approval:view | approvalService.page |  | Result<IPage<BizApproval>> | 未标注 | 未标注 | 未标注 |
| GET | /api/approval/{id} | approval:view | approvalService.detail | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/approval/submit | approval:view | approvalService.submit | @RequestBody Map<String, String> params | Result<Void> | 未标注 | 未标注 | 未标注 |
| PUT | /api/approval/{id}/nodes/{nodeId}/transfer | approval:transfer | approvalService.transferNode | @PathVariable Long id, @PathVariable Long nodeId, | Result<Void> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /approval；小程序 approval/detail
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；节点审批人；approval:reject；approval:transfer（管理员）
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 驳回（填意见）；管理员转交节点；超时任务解锁 | 审批人/管理员 | 站内/页面状态 | 申请人看驳回；无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given 节点审批人；approval:reject；approval:transfer（管理员） When 驳回（填意见）；管理员转交节点；超时任务解锁 Then 成功刷新；重复操作 400；越权 403
- 权限：Given 无权限/超范围 When 驳回（填意见）；管理员转交节点；超时任务解锁 Then 403/400，不泄露对象数据
- 边界：Given 超时/并发运行态未测 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：超时/并发运行态未测 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-024 审批空范围下列表/统计可能失去过滤（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：ApprovalService.reject:816/transferNode:603；CustomerExpireTask 超时
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：审批链
- 关联需求：REQ-AIGICRM-approval-S01, REQ-AIGICRM-approval-S02, REQ-AIGICRM-approval-S03, REQ-AIGICRM-approval-S04, REQ-AIGICRM-approval-S05, REQ-AIGICRM-approval-S06
- 关联裁决/差异：DEC-AIGICRM-015, DEC-AIGICRM-024
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-APR-005 审批消息/待办

#### A. 标识

- Epic：审批闭环：提交→节点→通过/驳回→执行→审计
- 模块 / 子模块 / 菜单 / 页面 / 入口：审批管理 / — / 审批消息/待办 / PC/MP 审批列表/工作台 / 场景 APR-05
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 APR-05；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：审批闭环：提交→节点→通过/驳回→执行→审计
- 用户价值：审批人/申请人 能完成“查看待审批/我发起；工作台待审批计数”，得到“返回待审批列表/计数；无站内信/推送”。
- 业务价值：审批链
- 不做的代价：若需求要求审批消息，这是缺失功能
- 成功指标：返回待审批列表/计数；无站内信/推送（可观测性待补）
- 需求意图：查看待审批/我发起；工作台待审批计数
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：审批人/申请人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：approval:view
- 数据范围：7 档 + 节点参与（我的/我发起）
- 对象/行级授权：审批节点参与
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：approval:view；数据范围
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：approval:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：查看待审批/我发起；工作台待审批计数
- API：见 K（模块端点数 11，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：查看待审批/我发起；工作台待审批计数
2. 系统：当前代码只创建 pending 节点
3. 系统：审批人靠列表/工作台计数发现
4. 系统：WS 只做权限刷新
5. 系统：返回待审批列表/计数；无站内信/推送

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员都靠列表；无角色专属消息
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：审批单 biz_approval.status reviewing → approved（触发：当前节点通过且无后续节点；副作用：执行领域动作；写审计）
- 状态机：审批单 biz_approval.status reviewing → rejected（触发：当前节点驳回；副作用：作废同单其他pending节点；释放claim锁）
- 状态机：审批节点 biz_approval_node.status pending → approved（触发：审批人通过；副作用：推进下一节点/执行动作）
- 状态机：审批节点 biz_approval_node.status pending → rejected（触发：审批人驳回/同单驳回；副作用：作废其他pending/waiting节点）
- 写表/字段：biz_approval, biz_approval_config, biz_approval_flow, biz_approval_node
- 事件/消息：GAP：无审批站内信/推送；无“审批人消息”实体
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：GAP：无审批站内信/推送；无“审批人消息”实体

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_approval | id, approval_code, approval_type, applicant_id, customer_id, current_node, action_after_approve, extra_data | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_approval_config | id, flow_name, flow_type, approver_type, approver_ids, sign_mode, sort_order, status | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_approval_flow | id, flow_type, flow_name, approver_role_id, sort_order, status, created_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_approval_node | id, approval_id, approver_id, node_order, action, comment, operated_at, config_id | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| POST | /api/approval/{id}/approve | approval:approve | approvalService.approve | @PathVariable Long id, @RequestBody(required = fal… | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/approval/{id}/reject | approval:reject | approvalService.reject | @PathVariable Long id, @RequestBody(required = fal… | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/approval/config/list | system:config:view | configService.list |  | Result<List<BizApprovalConfig>> | 未标注 | 未标注 | 未标注 |
| POST | /api/approval/config/ | system:config:edit | configService.create | @RequestBody BizApprovalConfig config | Result<BizApprovalConfig> | 未标注 | 未标注 | 未标注 |
| PUT | /api/approval/config/{id} | system:config:edit | configService.update | @PathVariable Long id, @RequestBody BizApprovalCon… | Result<Void> | 未标注 | 未标注 | 未标注 |
| DELETE | /api/approval/config/{id} | system:config:edit | configService.delete | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/approval/list | approval:view | approvalService.page |  | Result<IPage<BizApproval>> | 未标注 | 未标注 | 未标注 |
| GET | /api/approval/{id} | approval:view | approvalService.detail | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC/MP 审批列表/工作台
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；approval:view；数据范围
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 查看待审批/我发起；工作台待审批计数 | 审批人/申请人 | 站内/页面状态 | GAP：无审批站内信/推送；无“审批人消息”实体 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given approval:view；数据范围 When 查看待审批/我发起；工作台待审批计数 Then 返回待审批列表/计数；无站内信/推送
- 权限：Given 无权限/超范围 When 查看待审批/我发起；工作台待审批计数 Then 403/400，不泄露对象数据
- 边界：Given 若需求要求审批消息，这是缺失功能 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：若需求要求审批消息，这是缺失功能 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-024 审批空范围下列表/统计可能失去过滤（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：ApprovalService.submit/instantiateApprovalNodes；ApprovalController.statistics；WS PermEpochService
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：审批链
- 关联需求：REQ-AIGICRM-approval-S01, REQ-AIGICRM-approval-S02, REQ-AIGICRM-approval-S03, REQ-AIGICRM-approval-S04, REQ-AIGICRM-approval-S05, REQ-AIGICRM-approval-S06
- 关联裁决/差异：DEC-AIGICRM-015, DEC-AIGICRM-024
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-SEA-001 公海池/捞取

#### A. 标识

- Epic：公海回收：释放→池→捞取审批→再分配
- 模块 / 子模块 / 菜单 / 页面 / 入口：公海管理 / — / 公海池/捞取 / PC /sea；小程序 sea/index / 场景 SEA-01
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 SEA-01；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：公海回收：释放→池→捞取审批→再分配
- 用户价值：持 sea:view/claim 的人 能完成“筛选池/部门/行业/状态；看卡；点“捞取”申请”，得到“成功提示“已提交”；池行审批中；审批人待办；驳回/超时回 available”。
- 业务价值：客户生命周期→公海→审批→客户
- 不做的代价：审批空范围 P1；捞取锁超时运行态未测
- 成功指标：成功提示“已提交”；池行审批中；审批人待办；驳回/超时回 available（可观测性待补）
- 需求意图：筛选池/部门/行业/状态；看卡；点“捞取”申请
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：持 sea:view/claim 的人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：sea:view
- 数据范围：7 档 + 池级 claim 授权
- 对象/行级授权：池级授权 + 池行锁
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：sea:view；池级 claim 权限；客户可见；池 available
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：sea:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：筛选池/部门/行业/状态；看卡；点“捞取”申请
- API：见 K（模块端点数 11，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：筛选池/部门/行业/状态；看卡；点“捞取”申请
2. 系统：原子锁 available
3. 系统：pending_approval
4. 系统：提交 claim 审批
5. 系统：通过改 owner/claim_date/180天/清零延期
6. 系统：成功提示“已提交”；池行审批中；审批人待办；驳回/超时回 available

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员按池权限；池级部门/人员/角色授权
- A2：驳回/超时 → 审批空范围 P1；捞取锁超时运行态未测

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：公海池 biz_sea_pool.status available → pending_approval（触发：捞取申请；副作用：写claim_date；提交claim审批）
- 状态机：公海池 biz_sea_pool.status pending_approval → claimed（触发：审批通过；副作用：owner=申请人；claim_date；180天；清零延期；移出池）
- 状态机：公海池 biz_sea_pool.status pending_approval → available（触发：驳回/超时解锁；副作用：释放锁；清除claim_date）
- 写表/字段：biz_sea_config, biz_sea_pool
- 事件/消息：审批人待办；无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：审批人待办；无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_sea_config | id, pool_name, region_ids, view_role_ids, visible_dept_ids, visible_user_ids, edit_dept_ids, edit_user_ids | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_sea_pool | id, customer_id, pool_id, original_owner_id, enter_reason, enter_date, claim_user_id, claim_date | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/sea/list | sea:view | seaService.page |  | Result<IPage<BizSeaPool>> | 未标注 | 未标注 | 未标注 |
| GET | /api/sea/statistics | sea:view | seaService.statistics |  | Result<Map<String, Long>> | 未标注 | 未标注 | 未标注 |
| DELETE | /api/sea/pool/{id} | sea:view | seaService.deletePool | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/sea/import | sea:import | seaService.importToSea | @RequestParam("file" | Result<CustomerImportResult> | 未标注 | 未标注 | 未标注 |
| GET | /api/sea/configs | sea:config:view | seaConfigService.list |  | Result<List<BizSeaConfig>> | 未标注 | 未标注 | 未标注 |
| GET | /api/sea/configs/visible | sea:view | seaConfigService.listVisible |  | Result<List<BizSeaConfig>> | 未标注 | 未标注 | 未标注 |
| GET | /api/sea/org-tree | sea:config:view | seaConfigService.buildOrgTree |  | Result<List<Map<String, Object>>> | 未标注 | 未标注 | 未标注 |
| POST | /api/sea/configs | sea:config:edit | seaConfigService.create | @RequestBody BizSeaConfig config | Result<Void> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /sea；小程序 sea/index
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；sea:view；池级 claim 权限；客户可见；池 available
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 筛选池/部门/行业/状态；看卡；点“捞取”申请 | 持 sea:view/claim 的人 | 站内/页面状态 | 审批人待办；无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given sea:view；池级 claim 权限；客户可见；池 available When 筛选池/部门/行业/状态；看卡；点“捞取”申请 Then 成功提示“已提交”；池行审批中；审批人待办；驳回/超时回 available
- 权限：Given 无权限/超范围 When 筛选池/部门/行业/状态；看卡；点“捞取”申请 Then 403/400，不泄露对象数据
- 边界：Given 审批空范围 P1；捞取锁超时运行态未测 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：审批空范围 P1；捞取锁超时运行态未测 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-006 公海编辑与客户编辑权限双门（decided）
- 关联裁决：DEC-AIGICRM-007 公海池配置API校验弱于管理界面（decided）
- 关联裁决：DEC-AIGICRM-008 公海管理员隐式权限注释与执行不一致（decided）
- 关联裁决：DEC-AIGICRM-009 公海删除文档权限码过期（decided）
- 关联裁决：DEC-AIGICRM-030 归档客户手动释放入公海（open）
- 关联裁决：DEC-AIGICRM-033 客户/公海导入超限后的部分提交（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：SeaController/SeaService；ApprovalService.validateClaimSubmit；sea/index.vue
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：客户生命周期→公海→审批→客户
- 关联需求：REQ-AIGICRM-customer-lifecycle-S07, REQ-AIGICRM-requirements-S03, REQ-AIGICRM-requirements-S04, REQ-AIGICRM-requirements-S06, REQ-AIGICRM-approval-S04, REQ-AIGICRM-approval-S06
- 关联裁决/差异：DEC-AIGICRM-006, DEC-AIGICRM-007, DEC-AIGICRM-008, DEC-AIGICRM-009, DEC-AIGICRM-030, DEC-AIGICRM-033
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-SEA-002 释放入海

#### A. 标识

- Epic：公海回收：释放→池→捞取审批→再分配
- 模块 / 子模块 / 菜单 / 页面 / 入口：公海管理 / — / 释放入海 / PC 客户详情/列表；MP customer/detail / 场景 SEA-02
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 SEA-02；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：公海回收：释放→池→捞取审批→再分配
- 用户价值：客户可编辑人 能完成“点释放→确认”，得到“成功提示；公海出现”。
- 业务价值：公海回收
- 不做的代价：归档释放 DEC-030 open
- 成功指标：成功提示；公海出现（可观测性待补）
- 需求意图：点释放→确认
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：客户可编辑人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：customer:edit
- 数据范围：7 档 + 池级 claim 授权
- 对象/行级授权：池级授权 + 池行锁
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：customer:edit；池配置有效；无在途审批
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：customer:edit
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：点释放→确认
- API：见 K（模块端点数 11，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：点释放→确认
2. 系统：加池行 available
3. 系统：客户 status sea
4. 系统：清理分享/待办
5. 系统：成功提示；公海出现

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员按范围
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：公海池 biz_sea_pool.status available → pending_approval（触发：捞取申请；副作用：写claim_date；提交claim审批）
- 状态机：公海池 biz_sea_pool.status pending_approval → claimed（触发：审批通过；副作用：owner=申请人；claim_date；180天；清零延期；移出池）
- 状态机：公海池 biz_sea_pool.status pending_approval → available（触发：驳回/超时解锁；副作用：释放锁；清除claim_date）
- 写表/字段：biz_sea_config, biz_sea_pool
- 事件/消息：无
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：无

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_sea_config | id, pool_name, region_ids, view_role_ids, visible_dept_ids, visible_user_ids, edit_dept_ids, edit_user_ids | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_sea_pool | id, customer_id, pool_id, original_owner_id, enter_reason, enter_date, claim_user_id, claim_date | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/sea/list | sea:view | seaService.page |  | Result<IPage<BizSeaPool>> | 未标注 | 未标注 | 未标注 |
| GET | /api/sea/statistics | sea:view | seaService.statistics |  | Result<Map<String, Long>> | 未标注 | 未标注 | 未标注 |
| DELETE | /api/sea/pool/{id} | sea:view | seaService.deletePool | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/sea/import | sea:import | seaService.importToSea | @RequestParam("file" | Result<CustomerImportResult> | 未标注 | 未标注 | 未标注 |
| GET | /api/sea/configs | sea:config:view | seaConfigService.list |  | Result<List<BizSeaConfig>> | 未标注 | 未标注 | 未标注 |
| GET | /api/sea/configs/visible | sea:view | seaConfigService.listVisible |  | Result<List<BizSeaConfig>> | 未标注 | 未标注 | 未标注 |
| GET | /api/sea/org-tree | sea:config:view | seaConfigService.buildOrgTree |  | Result<List<Map<String, Object>>> | 未标注 | 未标注 | 未标注 |
| POST | /api/sea/configs | sea:config:edit | seaConfigService.create | @RequestBody BizSeaConfig config | Result<Void> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC 客户详情/列表；MP customer/detail
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；customer:edit；池配置有效；无在途审批
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 点释放→确认 | 客户可编辑人 | 站内/页面状态 | 无 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given customer:edit；池配置有效；无在途审批 When 点释放→确认 Then 成功提示；公海出现
- 权限：Given 无权限/超范围 When 点释放→确认 Then 403/400，不泄露对象数据
- 边界：Given 归档释放 DEC-030 open When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：归档释放 DEC-030 open → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-006 公海编辑与客户编辑权限双门（decided）
- 关联裁决：DEC-AIGICRM-007 公海池配置API校验弱于管理界面（decided）
- 关联裁决：DEC-AIGICRM-008 公海管理员隐式权限注释与执行不一致（decided）
- 关联裁决：DEC-AIGICRM-009 公海删除文档权限码过期（decided）
- 关联裁决：DEC-AIGICRM-030 归档客户手动释放入公海（open）
- 关联裁决：DEC-AIGICRM-033 客户/公海导入超限后的部分提交（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：CustomerController release；SeaService.addToSea
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：公海回收
- 关联需求：REQ-AIGICRM-customer-lifecycle-S07, REQ-AIGICRM-requirements-S03, REQ-AIGICRM-requirements-S04, REQ-AIGICRM-requirements-S06, REQ-AIGICRM-approval-S04, REQ-AIGICRM-approval-S06
- 关联裁决/差异：DEC-AIGICRM-006, DEC-AIGICRM-007, DEC-AIGICRM-008, DEC-AIGICRM-009, DEC-AIGICRM-030, DEC-AIGICRM-033
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-SEA-003 公海配置

#### A. 标识

- Epic：公海回收：释放→池→捞取审批→再分配
- 模块 / 子模块 / 菜单 / 页面 / 入口：公海管理 / — / 公海配置 / PC 系统配置→公海池管理 / 场景 SEA-03
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 SEA-03；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：公海回收：释放→池→捞取审批→再分配
- 用户价值：管理员/持 sea:config:edit 能完成“建池/编辑可见部门/人员/领取/编辑/删除/导入”，得到“成功刷新配置；非法 400；无权限 403”。
- 业务价值：公海管理
- 不做的代价：配置 API 弱 DEC-007；注释 admin 恒有 vs 代码
- 成功指标：成功刷新配置；非法 400；无权限 403（可观测性待补）
- 需求意图：建池/编辑可见部门/人员/领取/编辑/删除/导入
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：管理员/持 sea:config:edit
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：sea:config:view
- 数据范围：7 档 + 池级 claim 授权
- 对象/行级授权：池级授权 + 池行锁
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：sea:config:view/edit；池级授权
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：sea:config:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：建池/编辑可见部门/人员/领取/编辑/删除/导入
- API：见 K（模块端点数 11，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：建池/编辑可见部门/人员/领取/编辑/删除/导入
2. 系统：池按办事处配置
3. 系统：名称/可见主体 UI 必填
4. 系统：服务端 create 未等价校验
5. 系统：变更推 epoch
6. 系统：成功刷新配置；非法 400；无权限 403

#### G. 备选流程

- A1：角色差异 → admin/总监/行政按码；配置仅 PC
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：公海池 biz_sea_pool.status available → pending_approval（触发：捞取申请；副作用：写claim_date；提交claim审批）
- 状态机：公海池 biz_sea_pool.status pending_approval → claimed（触发：审批通过；副作用：owner=申请人；claim_date；180天；清零延期；移出池）
- 状态机：公海池 biz_sea_pool.status pending_approval → available（触发：驳回/超时解锁；副作用：释放锁；清除claim_date）
- 写表/字段：biz_sea_config, biz_sea_pool
- 事件/消息：无
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：无

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_sea_config | id, pool_name, region_ids, view_role_ids, visible_dept_ids, visible_user_ids, edit_dept_ids, edit_user_ids | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_sea_pool | id, customer_id, pool_id, original_owner_id, enter_reason, enter_date, claim_user_id, claim_date | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| POST | /api/sea/import | sea:import | seaService.importToSea | @RequestParam("file" | Result<CustomerImportResult> | 未标注 | 未标注 | 未标注 |
| GET | /api/sea/list | sea:view | seaService.page |  | Result<IPage<BizSeaPool>> | 未标注 | 未标注 | 未标注 |
| GET | /api/sea/statistics | sea:view | seaService.statistics |  | Result<Map<String, Long>> | 未标注 | 未标注 | 未标注 |
| DELETE | /api/sea/pool/{id} | sea:view | seaService.deletePool | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/sea/configs | sea:config:view | seaConfigService.list |  | Result<List<BizSeaConfig>> | 未标注 | 未标注 | 未标注 |
| GET | /api/sea/configs/visible | sea:view | seaConfigService.listVisible |  | Result<List<BizSeaConfig>> | 未标注 | 未标注 | 未标注 |
| GET | /api/sea/org-tree | sea:config:view | seaConfigService.buildOrgTree |  | Result<List<Map<String, Object>>> | 未标注 | 未标注 | 未标注 |
| POST | /api/sea/configs | sea:config:edit | seaConfigService.create | @RequestBody BizSeaConfig config | Result<Void> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC 系统配置→公海池管理
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；sea:config:view/edit；池级授权
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 建池/编辑可见部门/人员/领取/编辑/删除/导入 | 管理员/持 sea:config:edit | 站内/页面状态 | 无 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given sea:config:view/edit；池级授权 When 建池/编辑可见部门/人员/领取/编辑/删除/导入 Then 成功刷新配置；非法 400；无权限 403
- 权限：Given 无权限/超范围 When 建池/编辑可见部门/人员/领取/编辑/删除/导入 Then 403/400，不泄露对象数据
- 边界：Given 配置 API 弱 DEC-007；注释 admin 恒有 vs 代码 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：配置 API 弱 DEC-007；注释 admin 恒有 vs 代码 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-006 公海编辑与客户编辑权限双门（decided）
- 关联裁决：DEC-AIGICRM-007 公海池配置API校验弱于管理界面（decided）
- 关联裁决：DEC-AIGICRM-008 公海管理员隐式权限注释与执行不一致（decided）
- 关联裁决：DEC-AIGICRM-009 公海删除文档权限码过期（decided）
- 关联裁决：DEC-AIGICRM-030 归档客户手动释放入公海（open）
- 关联裁决：DEC-AIGICRM-033 客户/公海导入超限后的部分提交（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：SeaConfigService；SeaConfigManager.vue
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：公海管理
- 关联需求：REQ-AIGICRM-customer-lifecycle-S07, REQ-AIGICRM-requirements-S03, REQ-AIGICRM-requirements-S04, REQ-AIGICRM-requirements-S06, REQ-AIGICRM-approval-S04, REQ-AIGICRM-approval-S06
- 关联裁决/差异：DEC-AIGICRM-006, DEC-AIGICRM-007, DEC-AIGICRM-008, DEC-AIGICRM-009, DEC-AIGICRM-030, DEC-AIGICRM-033
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-STAT-001 统计页

#### A. 标识

- Epic：统计口径必须与业务列表同源
- 模块 / 子模块 / 菜单 / 页面 / 入口：统计分析 / — / 统计页 / PC /statistics；小程序 statistics / 场景 STAT-01
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 STAT-01；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：统计口径必须与业务列表同源
- 用户价值：持 statistics:view 的人 能完成“打开统计页，看分类统计/经营信号/保护期雷达”，得到“返回统计卡/图表/明细；越权 403”。
- 业务价值：统计/工作台
- 不做的代价：运行态未测；口径分裂风险
- 成功指标：返回统计卡/图表/明细；越权 403（可观测性待补）
- 需求意图：打开统计页，看分类统计/经营信号/保护期雷达
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：持 statistics:view 的人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：statistics:view
- 数据范围：7 档 + 统计口径同列表
- 对象/行级授权：查询范围（同列表）
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：statistics:view；统一客户可见范围
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：statistics:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：打开统计页，看分类统计/经营信号/保护期雷达
- API：见 K（模块端点数 7，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：打开统计页，看分类统计/经营信号/保护期雷达
2. 系统：按客户范围聚合
3. 系统：排除公海/归档
4. 系统：过期按 expire_date<今日
5. 系统：分类/二级钻取
6. 系统：返回统计卡/图表/明细；越权 403

#### G. 备选流程

- A1：角色差异 → admin 全量；总监 custom；行政 office；销售员 team
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：无显式状态迁移（以 F 的行为为准）
- 写表/字段：见 J
- 事件/消息：无
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：无

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| — | — | — | — | — | — | 无实体字段记录 |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/statistics/dashboard | statistics:view | statisticsQueryService.dashboard |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/statistics/daily-stats | statistics:view | statisticsQueryService.dailyStats |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/statistics/weekly-stats | statistics:view | statisticsQueryService.weeklyStats |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/statistics/indicator-stats | statistics:view | statisticsQueryService.indicatorStats |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/statistics/customer-rankings | statistics:view | statisticsQueryService.customerRankings | @RequestParam(required = false | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/statistics/analysis | statistics:view | statisticsQueryService.analysis | @RequestParam(defaultValue = "0" | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/statistics/team-activities | statistics:view | statisticsQueryService.teamActivities |  | Result<List<Map<String, Object>>> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /statistics；小程序 statistics
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；statistics:view；统一客户可见范围
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 打开统计页，看分类统计/经营信号/保护期雷达 | 持 statistics:view 的人 | 站内/页面状态 | 无 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given statistics:view；统一客户可见范围 When 打开统计页，看分类统计/经营信号/保护期雷达 Then 返回统计卡/图表/明细；越权 403
- 权限：Given 无权限/超范围 When 打开统计页，看分类统计/经营信号/保护期雷达 Then 403/400，不泄露对象数据
- 边界：Given 运行态未测；口径分裂风险 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：运行态未测；口径分裂风险 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：StatisticsQueryService；StatisticsController；statistics/index.vue
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：统计/工作台
- 关联需求：REQ-AIGICRM-requirements-S03, REQ-AIGICRM-finance-S03, REQ-AIGICRM-invariants-S05, REQ-AIGICRM-invariants-S12, REQ-AIGICRM-visibility-S04
- 关联裁决/差异：DEC-AIGICRM-015
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-STAT-002 客户排行

#### A. 标识

- Epic：统计口径必须与业务列表同源
- 模块 / 子模块 / 菜单 / 页面 / 入口：统计分析 / — / 客户排行 / PC /ranking/customer；小程序 ranking / 场景 STAT-02
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 STAT-02；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：统计口径必须与业务列表同源
- 用户价值：持 statistics:view 的人 能完成“看四项服务/客情/六项指标三类排行；导出”，得到“返回排行/明细/导出；越权 403”。
- 业务价值：统计/激励链
- 不做的代价：三类口径差异需产品确认；运行态未测
- 成功指标：返回排行/明细/导出；越权 403（可观测性待补）
- 需求意图：看四项服务/客情/六项指标三类排行；导出
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：持 statistics:view 的人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：statistics:view
- 数据范围：7 档 + 统计口径同列表
- 对象/行级授权：查询范围（同列表）
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：statistics:view；排行口径按类型
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：statistics:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：看四项服务/客情/六项指标三类排行；导出
- API：见 K（模块端点数 7，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：看四项服务/客情/六项指标三类排行；导出
2. 系统：四项服务=激励分享制
3. 系统：客情/指标=客户可见范围
4. 系统：范围外办事处比较限制可见客户
5. 系统：返回排行/明细/导出；越权 403

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员按各自范围
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：无显式状态迁移（以 F 的行为为准）
- 写表/字段：见 J
- 事件/消息：无
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：无

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| — | — | — | — | — | — | 无实体字段记录 |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/statistics/dashboard | statistics:view | statisticsQueryService.dashboard |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/statistics/daily-stats | statistics:view | statisticsQueryService.dailyStats |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/statistics/weekly-stats | statistics:view | statisticsQueryService.weeklyStats |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/statistics/indicator-stats | statistics:view | statisticsQueryService.indicatorStats |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/statistics/customer-rankings | statistics:view | statisticsQueryService.customerRankings | @RequestParam(required = false | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/statistics/analysis | statistics:view | statisticsQueryService.analysis | @RequestParam(defaultValue = "0" | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/statistics/team-activities | statistics:view | statisticsQueryService.teamActivities |  | Result<List<Map<String, Object>>> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /ranking/customer；小程序 ranking
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；statistics:view；排行口径按类型
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 看四项服务/客情/六项指标三类排行；导出 | 持 statistics:view 的人 | 站内/页面状态 | 无 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given statistics:view；排行口径按类型 When 看四项服务/客情/六项指标三类排行；导出 Then 返回排行/明细/导出；越权 403
- 权限：Given 无权限/超范围 When 看四项服务/客情/六项指标三类排行；导出 Then 403/400，不泄露对象数据
- 边界：Given 三类口径差异需产品确认；运行态未测 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：三类口径差异需产品确认；运行态未测 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：StatisticsQueryService；ScoreService；ranking 页
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：统计/激励链
- 关联需求：REQ-AIGICRM-requirements-S03, REQ-AIGICRM-finance-S03, REQ-AIGICRM-invariants-S05, REQ-AIGICRM-invariants-S12, REQ-AIGICRM-visibility-S04
- 关联裁决/差异：DEC-AIGICRM-015
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-STAT-003 核心客户六项指标

#### A. 标识

- Epic：统计口径必须与业务列表同源
- 模块 / 子模块 / 菜单 / 页面 / 入口：统计分析 / — / 核心客户六项指标 / PC /indicator / 场景 STAT-03
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 STAT-03；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：统计口径必须与业务列表同源
- 用户价值：持 statistics:view 的人 能完成“看六项指标网格/客户排行”，得到“返回指标/排名/客户排行”。
- 业务价值：客户经营→统计
- 不做的代价：评分/核心判定口径需核对
- 成功指标：返回指标/排名/客户排行（可观测性待补）
- 需求意图：看六项指标网格/客户排行
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：持 statistics:view 的人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：statistics:view
- 数据范围：7 档 + 统计口径同列表
- 对象/行级授权：查询范围（同列表）
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：statistics:view；客户可见范围
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：statistics:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：看六项指标网格/客户排行
- API：见 K（模块端点数 7，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：看六项指标网格/客户排行
2. 系统：五项客情指标评分+核心三态（按开票/回款金额门槛，不由五项分数决定）
3. 系统：返回指标/排名/客户排行

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员按范围
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：无显式状态迁移（以 F 的行为为准）
- 写表/字段：见 J
- 事件/消息：无
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：无

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| — | — | — | — | — | — | 无实体字段记录 |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/statistics/dashboard | statistics:view | statisticsQueryService.dashboard |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/statistics/daily-stats | statistics:view | statisticsQueryService.dailyStats |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/statistics/weekly-stats | statistics:view | statisticsQueryService.weeklyStats |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/statistics/indicator-stats | statistics:view | statisticsQueryService.indicatorStats |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/statistics/customer-rankings | statistics:view | statisticsQueryService.customerRankings | @RequestParam(required = false | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/statistics/analysis | statistics:view | statisticsQueryService.analysis | @RequestParam(defaultValue = "0" | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/statistics/team-activities | statistics:view | statisticsQueryService.teamActivities |  | Result<List<Map<String, Object>>> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /indicator
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；statistics:view；客户可见范围
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 看六项指标网格/客户排行 | 持 statistics:view 的人 | 站内/页面状态 | 无 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given statistics:view；客户可见范围 When 看六项指标网格/客户排行 Then 返回指标/排名/客户排行
- 权限：Given 无权限/超范围 When 看六项指标网格/客户排行 Then 403/400，不泄露对象数据
- 边界：Given 评分/核心判定口径需核对 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：评分/核心判定口径需核对 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：CustomerIndicatorService；indicator 页
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：客户经营→统计
- 关联需求：REQ-AIGICRM-requirements-S03, REQ-AIGICRM-finance-S03, REQ-AIGICRM-invariants-S05, REQ-AIGICRM-invariants-S12, REQ-AIGICRM-visibility-S04
- 关联裁决/差异：DEC-AIGICRM-015
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-SCORE-001 学分录入

#### A. 标识

- Epic：积分是独立体系：录入/网格/排行
- 模块 / 子模块 / 菜单 / 页面 / 入口：积分管理 / — / 学分录入 / PC /score/entry / 场景 SCORE-01
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 SCORE-01；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：积分是独立体系：录入/网格/排行
- 用户价值：持 score:entry 的人 能完成“选人员/大类/产品→打分→保存”，得到“成功刷新网格/排行；越权 403；分值越界 400”。
- 业务价值：积分链
- 不做的代价：manifest 与主规格排行口径冲突 DEC-025
- 成功指标：成功刷新网格/排行；越权 403；分值越界 400（可观测性待补）
- 需求意图：选人员/大类/产品→打分→保存
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：持 score:entry 的人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：score:entry
- 数据范围：7 档 + 录入组织
- 对象/行级授权：录入组织/本人
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：score:entry；参与者在本模块可见人员集
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：score:entry
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：选人员/大类/产品→打分→保存
- API：见 K（模块端点数 9，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：选人员/大类/产品→打分→保存
2. 系统：批量写入逐人校验可见范围/积分项/分值
3. 系统：upsert
4. 系统：排行缓存刷新
5. 系统：成功刷新网格/排行；越权 403；分值越界 400

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员按 score 范围；PC-only
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：无显式状态迁移（以 F 的行为为准）
- 写表/字段：biz_score_entry, biz_score_item, biz_score_participant
- 事件/消息：无
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：无

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_score_entry | id, period, item_id, user_id, score, scorer_id, deleted, created_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_score_item | id, category, product, score_min, score_max, sort_order, deleted, created_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_score_participant | id, period, user_id, sort_order, created_at | Long | NOT NULL AUTO_INCREMENT | — | — | 学分录入周期参与同事名单：持久化某周期表格里显示的同事列， 保证保存后重新打开时… |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| POST | /api/score/items | score:manage | scoreService.addItem | @RequestBody BizScoreItem item | Result<BizScoreItem> | 未标注 | 未标注 | 未标注 |
| PUT | /api/score/items/{id} | score:manage | scoreService.updateItem | @PathVariable Long id, @RequestBody BizScoreItem i… | Result<Void> | 未标注 | 未标注 | 未标注 |
| DELETE | /api/score/items/{id} | score:manage | scoreService.deleteItem | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/score/grid | score:view | scoreService.getGrid | @RequestParam String period | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/score/entries/batch | score:entry | scoreService.batchSave | @RequestBody Map<String, Object> body | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/score/ranking | score:view | scoreService.deptRanking |  | Result<List<Map<String, Object>>> | 未标注 | 未标注 | 未标注 |
| GET | /api/score/ranking/stats | score:view | scoreService.rankingStats |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/score/ranking/dept-members | score:view | scoreService.deptMembers |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /score/entry
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；score:entry；参与者在本模块可见人员集
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 选人员/大类/产品→打分→保存 | 持 score:entry 的人 | 站内/页面状态 | 无 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given score:entry；参与者在本模块可见人员集 When 选人员/大类/产品→打分→保存 Then 成功刷新网格/排行；越权 403；分值越界 400
- 权限：Given 无权限/超范围 When 选人员/大类/产品→打分→保存 Then 403/400，不泄露对象数据
- 边界：Given manifest 与主规格排行口径冲突 DEC-025 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：manifest 与主规格排行口径冲突 DEC-025 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-025 积分排行数据范围三份规格口径不一致（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：ScoreController.java:/grid,/entries/batch；ScoreService；score/entry.vue
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：积分链
- 关联需求：REQ-AIGICRM-score-S01, REQ-AIGICRM-score-S02, REQ-AIGICRM-score-S03, REQ-AIGICRM-score-S04, REQ-AIGICRM-requirements-S03
- 关联裁决/差异：DEC-AIGICRM-025
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-SCORE-002 学分排行

#### A. 标识

- Epic：积分是独立体系：录入/网格/排行
- 模块 / 子模块 / 菜单 / 页面 / 入口：积分管理 / — / 学分排行 / PC /score/ranking；小程序 ranking / 场景 SCORE-02
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 SCORE-02；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：积分是独立体系：录入/网格/排行
- 用户价值：持 score:view 的人 能完成“看个人榜/部门榜；下钻；导出”，得到“返回排行/明细/导出；越权 403”。
- 业务价值：积分链
- 不做的代价：manifest 写可见用户、代码公司级（DEC-025）
- 成功指标：返回排行/明细/导出；越权 403（可观测性待补）
- 需求意图：看个人榜/部门榜；下钻；导出
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：持 score:view 的人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：score:manage, score:view
- 数据范围：7 档 + 录入组织
- 对象/行级授权：录入组织/本人
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：score:view；排行公司级全员（主规格）；导出 score:manage
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：score:manage, score:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：看个人榜/部门榜；下钻；导出
- API：见 K（模块端点数 9，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：看个人榜/部门榜；下钻；导出
2. 系统：ranking/dept-members/stats 共用全员聚合
3. 系统：网格/录入/导出按可见范围
4. 系统：返回排行/明细/导出；越权 403

#### G. 备选流程

- A1：角色差异 → admin/总监/行政/销售员按码；排行范围与录入范围不同
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：无显式状态迁移（以 F 的行为为准）
- 写表/字段：biz_score_entry, biz_score_item, biz_score_participant
- 事件/消息：无
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：无

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_score_entry | id, period, item_id, user_id, score, scorer_id, deleted, created_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_score_item | id, category, product, score_min, score_max, sort_order, deleted, created_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_score_participant | id, period, user_id, sort_order, created_at | Long | NOT NULL AUTO_INCREMENT | — | — | 学分录入周期参与同事名单：持久化某周期表格里显示的同事列， 保证保存后重新打开时… |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/score/export/grid | score:manage | scoreService.exportGrid | @RequestParam String period, HttpServletResponse r… | void | 未标注 | 未标注 | 未标注 |
| POST | /api/score/items | score:manage | scoreService.addItem | @RequestBody BizScoreItem item | Result<BizScoreItem> | 未标注 | 未标注 | 未标注 |
| PUT | /api/score/items/{id} | score:manage | scoreService.updateItem | @PathVariable Long id, @RequestBody BizScoreItem i… | Result<Void> | 未标注 | 未标注 | 未标注 |
| DELETE | /api/score/items/{id} | score:manage | scoreService.deleteItem | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/score/grid | score:view | scoreService.getGrid | @RequestParam String period | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/score/entries/batch | score:entry | scoreService.batchSave | @RequestBody Map<String, Object> body | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/score/ranking | score:view | scoreService.deptRanking |  | Result<List<Map<String, Object>>> | 未标注 | 未标注 | 未标注 |
| GET | /api/score/ranking/stats | score:view | scoreService.rankingStats |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /score/ranking；小程序 ranking
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；score:view；排行公司级全员（主规格）；导出 score:manage
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 看个人榜/部门榜；下钻；导出 | 持 score:view 的人 | 站内/页面状态 | 无 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given score:view；排行公司级全员（主规格）；导出 score:manage When 看个人榜/部门榜；下钻；导出 Then 返回排行/明细/导出；越权 403
- 权限：Given 无权限/超范围 When 看个人榜/部门榜；下钻；导出 Then 403/400，不泄露对象数据
- 边界：Given manifest 写可见用户、代码公司级（DEC-025） When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：manifest 写可见用户、代码公司级（DEC-025） → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-025 积分排行数据范围三份规格口径不一致（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：ScoreService.ranking；ScoreController；ranking.vue
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：积分链
- 关联需求：REQ-AIGICRM-score-S01, REQ-AIGICRM-score-S02, REQ-AIGICRM-score-S03, REQ-AIGICRM-score-S04, REQ-AIGICRM-requirements-S03
- 关联裁决/差异：DEC-AIGICRM-025
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-SYS-001 人员管理

#### A. 标识

- Epic：系统管理：用户/角色/岗位/组织/配置/日志/回收站
- 模块 / 子模块 / 菜单 / 页面 / 入口：系统管理 / — / 人员管理 / PC /system/user / 场景 SYS-01
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 SYS-01；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：系统管理：用户/角色/岗位/组织/配置/日志/回收站
- 用户价值：系统管理员/组织管理员 能完成“新增/编辑/删除用户；重置密码；启停；分配角色”，得到“成功刷新列表；越权 403；非法 400”。
- 业务价值：系统管理→权限
- 不做的代价：组织管理员边界/字段校验需运行验证
- 成功指标：成功刷新列表；越权 403；非法 400（可观测性待补）
- 需求意图：新增/编辑/删除用户；重置密码；启停；分配角色
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：系统管理员/组织管理员
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：system:org:admin, system:user
- 数据范围：组织边界 + 权限子集 + 集团
- 对象/行级授权：组织/角色/岗位/用户边界
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：system:user:* 或 system:org:admin；组织边界；admin 目标保护
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：system:org:admin, system:user
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：新增/编辑/删除用户；重置密码；启停；分配角色
- API：见 K（模块端点数 108，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：新增/编辑/删除用户；重置密码；启停；分配角色
2. 系统：校验必填/组织/可管理范围/权限子集
3. 系统：生成临时密码
4. 系统：改密撤销会话
5. 系统：写审计
6. 系统：成功刷新列表；越权 403；非法 400

#### G. 备选流程

- A1：角色差异 → admin 全量；orgAdmin 仅授权组织且不可操作 admin；其他角色默认无
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：文件 biz_file.deleted 1 → 0（触发：恢复；副作用：恢复行；清回收站台账；审计）
- 状态机：权限 permEpoch N → N+1（触发：角色/用户/范围/规则变更；副作用：清缓存；WS广播；客户端重取）
- 状态机：用户 sys_user.status 1 → 0（触发：停用；副作用：撤销会话；权限缓存失效）
- 写表/字段：sys_audit_log, sys_config, sys_dept, sys_dict_data
- 事件/消息：审计日志；无业务推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：审计日志；无业务推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| sys_audit_log | id, event_type, actor_id, actor_username, detail, ip, created_at | Long | NOT NULL AUTO_INCREMENT PRIMARY KEY | — | — | 【BS-R 2026-09-19】安全审计日志(append-only:库层触发… |
| sys_config | id, config_key, config_value, description, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| sys_dept | id, parent_id, group_id, legal_entity_id, dept_name, dept_code, dept_type, leader_id | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| sys_dict_data | id, dict_type_id, dict_label, dict_value, sort_order, status, created_at, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| sys_dict_type | id, dict_name, dict_code, module_code, status, built_in, remark, created_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| POST | /api/system/lifecycle/handover | system:user:edit | lifecycleService.createHandover | @RequestBody HandoverRequest body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/org-move | system:user:edit | lifecycleService.createOrgMove | @RequestBody OrgMoveRequest body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/system/lifecycle/requests | system:user:edit\|approval:view | lifecycleService.list | @RequestParam(required = false | Result<List<Map<String, Object>>> | 未标注 | 未标注 | 未标注 |
| GET | /api/system/lifecycle/requests/{id} | system:user:edit\|approval:view | lifecycleService.detail | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/transfer-approver | system:user:edit | lifecycleService.transferApprover | @PathVariable Long id, | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/approve | system:user:edit\|approval:view | lifecycleService.approve | @PathVariable Long id, | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/reject | system:user:edit\|approval:view | lifecycleService.reject | @PathVariable Long id, | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/rollback | system:user:edit | lifecycleService.rollback | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /system/user
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；system:user:* 或 system:org:admin；组织边界；admin 目标保护
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 新增/编辑/删除用户；重置密码；启停；分配角色 | 系统管理员/组织管理员 | 站内/页面状态 | 审计日志；无业务推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given system:user:* 或 system:org:admin；组织边界；admin 目标保护 When 新增/编辑/删除用户；重置密码；启停；分配角色 Then 成功刷新列表；越权 403；非法 400
- 权限：Given 无权限/超范围 When 新增/编辑/删除用户；重置密码；启停；分配角色 Then 403/400，不泄露对象数据
- 边界：Given 组织管理员边界/字段校验需运行验证 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：组织管理员边界/字段校验需运行验证 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-016 权限变化时限（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：SysUserController；SysUserService；OrgAdminService；system/user.vue
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：系统管理→权限
- 关联需求：REQ-AIGICRM-system-admin-S01, REQ-AIGICRM-system-admin-S02, REQ-AIGICRM-system-admin-S03, REQ-AIGICRM-system-admin-S04, REQ-AIGICRM-system-admin-S05, REQ-AIGICRM-system-admin-S06
- 关联裁决/差异：DEC-AIGICRM-015, DEC-AIGICRM-016
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-SYS-002 角色/权限中心

#### A. 标识

- Epic：系统管理：用户/角色/岗位/组织/配置/日志/回收站
- 模块 / 子模块 / 菜单 / 页面 / 入口：系统管理 / — / 角色/权限中心 / PC /system/role；权限中心 / 场景 SYS-02
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 SYS-02；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：系统管理：用户/角色/岗位/组织/配置/日志/回收站
- 用户价值：系统管理员/授权管理员 能完成“建角色；勾功能码/数据范围/文件对象授权；保存”，得到“成功刷新；越权 403；非法范围 400”。
- 业务价值：系统管理→权限
- 不做的代价：七档映射 DEC-015；≤1s BLOCKED；MP 撤权不统一
- 成功指标：成功刷新；越权 403；非法范围 400（可观测性待补）
- 需求意图：建角色；勾功能码/数据范围/文件对象授权；保存
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：系统管理员/授权管理员
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：system:role, system:role:grant
- 数据范围：组织边界 + 权限子集 + 集团
- 对象/行级授权：组织/角色/岗位/用户边界
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：system:role:*；授权不得超调用者权限子集；admin 授予需 system:role:grant
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：system:role, system:role:grant
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：建角色；勾功能码/数据范围/文件对象授权；保存
- API：见 K（模块端点数 108，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：建角色；勾功能码/数据范围/文件对象授权；保存
2. 系统：保存角色/范围
3. 系统：清缓存
4. 系统：permEpoch+1
5. 系统：WS/1s轮询
6. 系统：客户端重取
7. 系统：文件授权写 biz_file_grant
8. 系统：成功刷新；越权 403；非法范围 400

#### G. 备选流程

- A1：角色差异 → admin 全量；总监/行政按码；orgAdmin 不可授 admin
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：文件 biz_file.deleted 1 → 0（触发：恢复；副作用：恢复行；清回收站台账；审计）
- 状态机：权限 permEpoch N → N+1（触发：角色/用户/范围/规则变更；副作用：清缓存；WS广播；客户端重取）
- 状态机：用户 sys_user.status 1 → 0（触发：停用；副作用：撤销会话；权限缓存失效）
- 写表/字段：sys_audit_log, sys_config, sys_dept, sys_dict_data
- 事件/消息：权限变更通知客户端；无业务推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：权限变更通知客户端；无业务推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| sys_audit_log | id, event_type, actor_id, actor_username, detail, ip, created_at | Long | NOT NULL AUTO_INCREMENT PRIMARY KEY | — | — | 【BS-R 2026-09-19】安全审计日志(append-only:库层触发… |
| sys_config | id, config_key, config_value, description, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| sys_dept | id, parent_id, group_id, legal_entity_id, dept_name, dept_code, dept_type, leader_id | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| sys_dict_data | id, dict_type_id, dict_label, dict_value, sort_order, status, created_at, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| sys_dict_type | id, dict_name, dict_code, module_code, status, built_in, remark, created_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| POST | /api/system/lifecycle/handover | system:user:edit | lifecycleService.createHandover | @RequestBody HandoverRequest body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/org-move | system:user:edit | lifecycleService.createOrgMove | @RequestBody OrgMoveRequest body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/system/lifecycle/requests | system:user:edit\|approval:view | lifecycleService.list | @RequestParam(required = false | Result<List<Map<String, Object>>> | 未标注 | 未标注 | 未标注 |
| GET | /api/system/lifecycle/requests/{id} | system:user:edit\|approval:view | lifecycleService.detail | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/transfer-approver | system:user:edit | lifecycleService.transferApprover | @PathVariable Long id, | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/approve | system:user:edit\|approval:view | lifecycleService.approve | @PathVariable Long id, | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/reject | system:user:edit\|approval:view | lifecycleService.reject | @PathVariable Long id, | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/rollback | system:user:edit | lifecycleService.rollback | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /system/role；权限中心
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；system:role:*；授权不得超调用者权限子集；admin 授予需 system:role:grant
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 建角色；勾功能码/数据范围/文件对象授权；保存 | 系统管理员/授权管理员 | 站内/页面状态 | 权限变更通知客户端；无业务推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given system:role:*；授权不得超调用者权限子集；admin 授予需 system:role:grant When 建角色；勾功能码/数据范围/文件对象授权；保存 Then 成功刷新；越权 403；非法范围 400
- 权限：Given 无权限/超范围 When 建角色；勾功能码/数据范围/文件对象授权；保存 Then 403/400，不泄露对象数据
- 边界：Given 七档映射 DEC-015；≤1s BLOCKED；MP 撤权不统一 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：七档映射 DEC-015；≤1s BLOCKED；MP 撤权不统一 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-016 权限变化时限（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：SysRoleService；PermEpochService；PermissionCacheService；role.vue/PermScopeManager.vue
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：系统管理→权限
- 关联需求：REQ-AIGICRM-system-admin-S01, REQ-AIGICRM-system-admin-S02, REQ-AIGICRM-system-admin-S03, REQ-AIGICRM-system-admin-S04, REQ-AIGICRM-system-admin-S05, REQ-AIGICRM-system-admin-S06
- 关联裁决/差异：DEC-AIGICRM-015, DEC-AIGICRM-016
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-SYS-003 组织/部门/集团

#### A. 标识

- Epic：系统管理：用户/角色/岗位/组织/配置/日志/回收站
- 模块 / 子模块 / 菜单 / 页面 / 入口：系统管理 / — / 组织/部门/集团 / PC /system/org,/system/group / 场景 SYS-03
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 SYS-03；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：系统管理：用户/角色/岗位/组织/配置/日志/回收站
- 用户价值：系统管理员/组织管理员 能完成“维护部门树/集团；绑定组织管理员”，得到“成功刷新；跨集团 403；有子部门拒删”。
- 业务价值：系统管理→权限/集团
- 不做的代价：单集团/集团写边界需运行验证
- 成功指标：成功刷新；跨集团 403；有子部门拒删（可观测性待补）
- 需求意图：维护部门树/集团；绑定组织管理员
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：系统管理员/组织管理员
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：system:dept, system:group
- 数据范围：组织边界 + 权限子集 + 集团
- 对象/行级授权：组织/角色/岗位/用户边界
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：system:dept:*；system:group:*（写仅平台 admin）；集团边界
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：system:dept, system:group
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：维护部门树/集团；绑定组织管理员
- API：见 K（模块端点数 108，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：维护部门树/集团；绑定组织管理员
2. 系统：部门树按集团/祖先链过滤
3. 系统：删除校验子部门/用户
4. 系统：集团单活跃/编码不可改
5. 系统：变更清缓存
6. 系统：成功刷新；跨集团 403；有子部门拒删

#### G. 备选流程

- A1：角色差异 → admin 全量；orgAdmin 仅授权组织；集团写仅平台管理员
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：文件 biz_file.deleted 1 → 0（触发：恢复；副作用：恢复行；清回收站台账；审计）
- 状态机：权限 permEpoch N → N+1（触发：角色/用户/范围/规则变更；副作用：清缓存；WS广播；客户端重取）
- 状态机：用户 sys_user.status 1 → 0（触发：停用；副作用：撤销会话；权限缓存失效）
- 写表/字段：sys_audit_log, sys_config, sys_dept, sys_dict_data
- 事件/消息：审计；无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：审计；无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| sys_audit_log | id, event_type, actor_id, actor_username, detail, ip, created_at | Long | NOT NULL AUTO_INCREMENT PRIMARY KEY | — | — | 【BS-R 2026-09-19】安全审计日志(append-only:库层触发… |
| sys_config | id, config_key, config_value, description, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| sys_dept | id, parent_id, group_id, legal_entity_id, dept_name, dept_code, dept_type, leader_id | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| sys_dict_data | id, dict_type_id, dict_label, dict_value, sort_order, status, created_at, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| sys_dict_type | id, dict_name, dict_code, module_code, status, built_in, remark, created_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| POST | /api/system/lifecycle/handover | system:user:edit | lifecycleService.createHandover | @RequestBody HandoverRequest body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/org-move | system:user:edit | lifecycleService.createOrgMove | @RequestBody OrgMoveRequest body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/system/lifecycle/requests | system:user:edit\|approval:view | lifecycleService.list | @RequestParam(required = false | Result<List<Map<String, Object>>> | 未标注 | 未标注 | 未标注 |
| GET | /api/system/lifecycle/requests/{id} | system:user:edit\|approval:view | lifecycleService.detail | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/transfer-approver | system:user:edit | lifecycleService.transferApprover | @PathVariable Long id, | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/approve | system:user:edit\|approval:view | lifecycleService.approve | @PathVariable Long id, | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/reject | system:user:edit\|approval:view | lifecycleService.reject | @PathVariable Long id, | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/rollback | system:user:edit | lifecycleService.rollback | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /system/org,/system/group
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；system:dept:*；system:group:*（写仅平台 admin）；集团边界
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 维护部门树/集团；绑定组织管理员 | 系统管理员/组织管理员 | 站内/页面状态 | 审计；无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given system:dept:*；system:group:*（写仅平台 admin）；集团边界 When 维护部门树/集团；绑定组织管理员 Then 成功刷新；跨集团 403；有子部门拒删
- 权限：Given 无权限/超范围 When 维护部门树/集团；绑定组织管理员 Then 403/400，不泄露对象数据
- 边界：Given 单集团/集团写边界需运行验证 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：单集团/集团写边界需运行验证 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-016 权限变化时限（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：SysDeptService；SysGroupService；GroupScopeUtil
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：系统管理→权限/集团
- 关联需求：REQ-AIGICRM-system-admin-S01, REQ-AIGICRM-system-admin-S02, REQ-AIGICRM-system-admin-S03, REQ-AIGICRM-system-admin-S04, REQ-AIGICRM-system-admin-S05, REQ-AIGICRM-system-admin-S06
- 关联裁决/差异：DEC-AIGICRM-015, DEC-AIGICRM-016
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-SYS-004 岗位/规则

#### A. 标识

- Epic：系统管理：用户/角色/岗位/组织/配置/日志/回收站
- 模块 / 子模块 / 菜单 / 页面 / 入口：系统管理 / — / 岗位/规则 / PC /system/position,/system/rule / 场景 SYS-04
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 SYS-04；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：系统管理：用户/角色/岗位/组织/配置/日志/回收站
- 用户价值：系统管理员/授权管理员 能完成“建岗位；绑定权限规则；配置规则”，得到“成功刷新；越权 403；重复编码 400”。
- 业务价值：系统管理→权限
- 不做的代价：规则/岗位运行态未测
- 成功指标：成功刷新；越权 403；重复编码 400（可观测性待补）
- 需求意图：建岗位；绑定权限规则；配置规则
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：系统管理员/授权管理员
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：system:position, system:rule, user:assign
- 数据范围：组织边界 + 权限子集 + 集团
- 对象/行级授权：组织/角色/岗位/用户边界
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：system:position:*；system:rule:*；含规则岗位分配需 user:assign
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：system:position, system:rule, user:assign
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：建岗位；绑定权限规则；配置规则
- API：见 K（模块端点数 108，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：建岗位；绑定权限规则；配置规则
2. 系统：岗位按集团过滤
3. 系统：规则变更清缓存/bump perm_version
4. 系统：岗位分配校验目标可见
5. 系统：成功刷新；越权 403；重复编码 400

#### G. 备选流程

- A1：角色差异 → admin 全量；总监/行政按码
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：文件 biz_file.deleted 1 → 0（触发：恢复；副作用：恢复行；清回收站台账；审计）
- 状态机：权限 permEpoch N → N+1（触发：角色/用户/范围/规则变更；副作用：清缓存；WS广播；客户端重取）
- 状态机：用户 sys_user.status 1 → 0（触发：停用；副作用：撤销会话；权限缓存失效）
- 写表/字段：sys_audit_log, sys_config, sys_dept, sys_dict_data
- 事件/消息：权限版本失效；无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：权限版本失效；无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| sys_audit_log | id, event_type, actor_id, actor_username, detail, ip, created_at | Long | NOT NULL AUTO_INCREMENT PRIMARY KEY | — | — | 【BS-R 2026-09-19】安全审计日志(append-only:库层触发… |
| sys_config | id, config_key, config_value, description, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| sys_dept | id, parent_id, group_id, legal_entity_id, dept_name, dept_code, dept_type, leader_id | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| sys_dict_data | id, dict_type_id, dict_label, dict_value, sort_order, status, created_at, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| sys_dict_type | id, dict_name, dict_code, module_code, status, built_in, remark, created_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| POST | /api/system/lifecycle/handover | system:user:edit | lifecycleService.createHandover | @RequestBody HandoverRequest body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/org-move | system:user:edit | lifecycleService.createOrgMove | @RequestBody OrgMoveRequest body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/system/lifecycle/requests | system:user:edit\|approval:view | lifecycleService.list | @RequestParam(required = false | Result<List<Map<String, Object>>> | 未标注 | 未标注 | 未标注 |
| GET | /api/system/lifecycle/requests/{id} | system:user:edit\|approval:view | lifecycleService.detail | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/transfer-approver | system:user:edit | lifecycleService.transferApprover | @PathVariable Long id, | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/approve | system:user:edit\|approval:view | lifecycleService.approve | @PathVariable Long id, | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/reject | system:user:edit\|approval:view | lifecycleService.reject | @PathVariable Long id, | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/rollback | system:user:edit | lifecycleService.rollback | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /system/position,/system/rule
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；system:position:*；system:rule:*；含规则岗位分配需 user:assign
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 建岗位；绑定权限规则；配置规则 | 系统管理员/授权管理员 | 站内/页面状态 | 权限版本失效；无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given system:position:*；system:rule:*；含规则岗位分配需 user:assign When 建岗位；绑定权限规则；配置规则 Then 成功刷新；越权 403；重复编码 400
- 权限：Given 无权限/超范围 When 建岗位；绑定权限规则；配置规则 Then 403/400，不泄露对象数据
- 边界：Given 规则/岗位运行态未测 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：规则/岗位运行态未测 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-016 权限变化时限（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：SysPositionService；SysPermissionRuleService；position.vue
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：系统管理→权限
- 关联需求：REQ-AIGICRM-system-admin-S01, REQ-AIGICRM-system-admin-S02, REQ-AIGICRM-system-admin-S03, REQ-AIGICRM-system-admin-S04, REQ-AIGICRM-system-admin-S05, REQ-AIGICRM-system-admin-S06
- 关联裁决/差异：DEC-AIGICRM-015, DEC-AIGICRM-016
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-SYS-005 配置/日志

#### A. 标识

- Epic：系统管理：用户/角色/岗位/组织/配置/日志/回收站
- 模块 / 子模块 / 菜单 / 页面 / 入口：系统管理 / — / 配置/日志 / PC /system/config,/system/log / 场景 SYS-05
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 SYS-05；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：系统管理：用户/角色/岗位/组织/配置/日志/回收站
- 用户价值：系统管理员/持码人员 能完成“改系统配置；查审计/登录日志”，得到“成功刷新；非法 400；越权 403”。
- 业务价值：系统管理
- 不做的代价：quality-gate N/A P3；日志 detail 空 工作簿 L7
- 成功指标：成功刷新；非法 400；越权 403（可观测性待补）
- 需求意图：改系统配置；查审计/登录日志
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：系统管理员/持码人员
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：system:config, system:log:view
- 数据范围：组织边界 + 权限子集 + 集团
- 对象/行级授权：组织/角色/岗位/用户边界
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：system:config:*；system:log:view
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：system:config, system:log:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：改系统配置；查审计/登录日志
- API：见 K（模块端点数 108，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：改系统配置；查审计/登录日志
2. 系统：核心客户阈值校验/触发重算
3. 系统：日志按用户范围/集团过滤
4. 系统：配置 public/logo 公开
5. 系统：成功刷新；非法 400；越权 403

#### G. 备选流程

- A1：角色差异 → admin 全量；总监/行政按码
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：文件 biz_file.deleted 1 → 0（触发：恢复；副作用：恢复行；清回收站台账；审计）
- 状态机：权限 permEpoch N → N+1（触发：角色/用户/范围/规则变更；副作用：清缓存；WS广播；客户端重取）
- 状态机：用户 sys_user.status 1 → 0（触发：停用；副作用：撤销会话；权限缓存失效）
- 写表/字段：sys_audit_log, sys_config, sys_dept, sys_dict_data
- 事件/消息：审计日志；无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：审计日志；无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| sys_audit_log | id, event_type, actor_id, actor_username, detail, ip, created_at | Long | NOT NULL AUTO_INCREMENT PRIMARY KEY | — | — | 【BS-R 2026-09-19】安全审计日志(append-only:库层触发… |
| sys_config | id, config_key, config_value, description, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| sys_dept | id, parent_id, group_id, legal_entity_id, dept_name, dept_code, dept_type, leader_id | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| sys_dict_data | id, dict_type_id, dict_label, dict_value, sort_order, status, created_at, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| sys_dict_type | id, dict_name, dict_code, module_code, status, built_in, remark, created_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| POST | /api/system/lifecycle/handover | system:user:edit | lifecycleService.createHandover | @RequestBody HandoverRequest body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/org-move | system:user:edit | lifecycleService.createOrgMove | @RequestBody OrgMoveRequest body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/system/lifecycle/requests | system:user:edit\|approval:view | lifecycleService.list | @RequestParam(required = false | Result<List<Map<String, Object>>> | 未标注 | 未标注 | 未标注 |
| GET | /api/system/lifecycle/requests/{id} | system:user:edit\|approval:view | lifecycleService.detail | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/transfer-approver | system:user:edit | lifecycleService.transferApprover | @PathVariable Long id, | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/approve | system:user:edit\|approval:view | lifecycleService.approve | @PathVariable Long id, | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/reject | system:user:edit\|approval:view | lifecycleService.reject | @PathVariable Long id, | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/rollback | system:user:edit | lifecycleService.rollback | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /system/config,/system/log
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；system:config:*；system:log:view
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 改系统配置；查审计/登录日志 | 系统管理员/持码人员 | 站内/页面状态 | 审计日志；无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given system:config:*；system:log:view When 改系统配置；查审计/登录日志 Then 成功刷新；非法 400；越权 403
- 权限：Given 无权限/超范围 When 改系统配置；查审计/登录日志 Then 403/400，不泄露对象数据
- 边界：Given quality-gate N/A P3；日志 detail 空 工作簿 L7 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：quality-gate N/A P3；日志 detail 空 工作簿 L7 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-016 权限变化时限（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：SysConfigService；SysLogService；config.vue/log.vue
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：系统管理
- 关联需求：REQ-AIGICRM-system-admin-S01, REQ-AIGICRM-system-admin-S02, REQ-AIGICRM-system-admin-S03, REQ-AIGICRM-system-admin-S04, REQ-AIGICRM-system-admin-S05, REQ-AIGICRM-system-admin-S06
- 关联裁决/差异：DEC-AIGICRM-015, DEC-AIGICRM-016
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-SYS-006 回收站

#### A. 标识

- Epic：系统管理：用户/角色/岗位/组织/配置/日志/回收站
- 模块 / 子模块 / 菜单 / 页面 / 入口：系统管理 / — / 回收站 / PC /system/recycle / 场景 SYS-06
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 SYS-06；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：系统管理：用户/角色/岗位/组织/配置/日志/回收站
- 用户价值：系统管理员/持 system:recycle:* 能完成“看已删客户/人员/文件；恢复/彻底删除”，得到“成功恢复/删除；校验失败 400；越权 403”。
- 业务价值：回收站/数据治理
- 不做的代价：运行态未测；彻底删除关联校验
- 成功指标：成功恢复/删除；校验失败 400；越权 403（可观测性待补）
- 需求意图：看已删客户/人员/文件；恢复/彻底删除
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：系统管理员/持 system:recycle:*
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：system:recycle:view
- 数据范围：组织边界 + 权限子集 + 集团
- 对象/行级授权：组织/角色/岗位/用户边界
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：system:recycle:view/restore/purge；恢复/彻底删除再 requireAdmin
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：system:recycle:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：看已删客户/人员/文件；恢复/彻底删除
- API：见 K（模块端点数 108，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：看已删客户/人员/文件；恢复/彻底删除
2. 系统：恢复校验同名/原负责人/公海残留/原夹/配额
3. 系统：彻底删除校验关联
4. 系统：保留期清理
5. 系统：成功恢复/删除；校验失败 400；越权 403

#### G. 备选流程

- A1：角色差异 → admin 默认；其他角色按勾选
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：文件 biz_file.deleted 1 → 0（触发：恢复；副作用：恢复行；清回收站台账；审计）
- 状态机：权限 permEpoch N → N+1（触发：角色/用户/范围/规则变更；副作用：清缓存；WS广播；客户端重取）
- 状态机：用户 sys_user.status 1 → 0（触发：停用；副作用：撤销会话；权限缓存失效）
- 写表/字段：sys_audit_log, sys_config, sys_dept, sys_dict_data
- 事件/消息：审计；无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：审计；无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| sys_audit_log | id, event_type, actor_id, actor_username, detail, ip, created_at | Long | NOT NULL AUTO_INCREMENT PRIMARY KEY | — | — | 【BS-R 2026-09-19】安全审计日志(append-only:库层触发… |
| sys_config | id, config_key, config_value, description, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| sys_dept | id, parent_id, group_id, legal_entity_id, dept_name, dept_code, dept_type, leader_id | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| sys_dict_data | id, dict_type_id, dict_label, dict_value, sort_order, status, created_at, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| sys_dict_type | id, dict_name, dict_code, module_code, status, built_in, remark, created_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| POST | /api/system/lifecycle/handover | system:user:edit | lifecycleService.createHandover | @RequestBody HandoverRequest body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/org-move | system:user:edit | lifecycleService.createOrgMove | @RequestBody OrgMoveRequest body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/system/lifecycle/requests | system:user:edit\|approval:view | lifecycleService.list | @RequestParam(required = false | Result<List<Map<String, Object>>> | 未标注 | 未标注 | 未标注 |
| GET | /api/system/lifecycle/requests/{id} | system:user:edit\|approval:view | lifecycleService.detail | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/transfer-approver | system:user:edit | lifecycleService.transferApprover | @PathVariable Long id, | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/approve | system:user:edit\|approval:view | lifecycleService.approve | @PathVariable Long id, | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/reject | system:user:edit\|approval:view | lifecycleService.reject | @PathVariable Long id, | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/system/lifecycle/requests/{id}/rollback | system:user:edit | lifecycleService.rollback | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /system/recycle
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；system:recycle:view/restore/purge；恢复/彻底删除再 requireAdmin
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 看已删客户/人员/文件；恢复/彻底删除 | 系统管理员/持 system:recycle:* | 站内/页面状态 | 审计；无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given system:recycle:view/restore/purge；恢复/彻底删除再 requireAdmin When 看已删客户/人员/文件；恢复/彻底删除 Then 成功恢复/删除；校验失败 400；越权 403
- 权限：Given 无权限/超范围 When 看已删客户/人员/文件；恢复/彻底删除 Then 403/400，不泄露对象数据
- 边界：Given 运行态未测；彻底删除关联校验 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：运行态未测；彻底删除关联校验 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-015 七档业务范围与代码映射（open）
- 关联裁决：DEC-AIGICRM-016 权限变化时限（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：RecycleController；RecycleService；RecycleBinService；recycle.vue
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：回收站/数据治理
- 关联需求：REQ-AIGICRM-system-admin-S01, REQ-AIGICRM-system-admin-S02, REQ-AIGICRM-system-admin-S03, REQ-AIGICRM-system-admin-S04, REQ-AIGICRM-system-admin-S05, REQ-AIGICRM-system-admin-S06
- 关联裁决/差异：DEC-AIGICRM-015, DEC-AIGICRM-016
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-FAB-001 书目/章节

#### A. 标识

- Epic：法布施：书目/阅读/发布/互动/治理/统计
- 模块 / 子模块 / 菜单 / 页面 / 入口：法布施 / — / 书目/章节 / PC /fabushi/book,/fabushi/library；MP fabushi/book / 场景 FAB-01
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 FAB-01；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：法布施：书目/阅读/发布/互动/治理/统计
- 用户价值：所有登录用户/治理者 能完成“浏览类别/书目/章节；管理端审核/挂 PDF”，得到“返回书目/章节；无权限 404/403”。
- 业务价值：法布施链
- 不做的代价：章节树状态门 P2 DEC-001；书目审核状态机 P2 DEC-002
- 成功指标：返回书目/章节；无权限 404/403（可观测性待补）
- 需求意图：浏览类别/书目/章节；管理端审核/挂 PDF
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：所有登录用户/治理者
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：fabushi:book:manage, fabushi:view
- 数据范围：登录用户 + 书目/内容状态 + 分享
- 对象/行级授权：书目状态/内容归属
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：fabushi:view；管理端 fabushi:book:manage
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：fabushi:book:manage, fabushi:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：浏览类别/书目/章节；管理端审核/挂 PDF
- API：见 K（模块端点数 65，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：浏览类别/书目/章节；管理端审核/挂 PDF
2. 系统：书目默认 approved
3. 系统：非 approved 详情 404
4. 系统：章节树只查书存在（状态门缺口）
5. 系统：管理动作覆盖 status
6. 系统：返回书目/章节；无权限 404/403

#### G. 备选流程

- A1：角色差异 → 全员可浏览；book:manage 治理者；普通用户不能维护章节树
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：法布施书目 biz_fabushi_book.status pending → approved（触发：审核通过；副作用：状态覆盖；审计）
- 状态机：法布施书目 biz_fabushi_book.status pending → rejected（触发：审核驳回；副作用：状态覆盖；审计）
- 状态机：法布施书目 biz_fabushi_book.status approved → disabled（触发：停用；副作用：状态覆盖；入口隐藏）
- 状态机：法布施内容 biz_fabushi_post.status published → offline（触发：下架；副作用：状态offline；审计；入口隐藏）
- 状态机：法布施内容 biz_fabushi_post.status offline → published（触发：恢复；副作用：清下架元数据；审计）
- 写表/字段：biz_fabushi_activity, biz_fabushi_activity_join, biz_fabushi_book, biz_fabushi_bookmark
- 事件/消息：无
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：无

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_fabushi_activity | id, title, book_id, description, start_date, end_date, status, created_by | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_fabushi_activity_join | id, activity_id, user_id, joined_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_fabushi_book | id, category_code, title, author, publisher, edition_type, pages, pdf_file_id | Long | NOT NULL AUTO_INCREMENT | — | — | 法布施书目(一期 2026-11-15): 类别=字典 fabushi_cate… |
| biz_fabushi_bookmark | id, user_id, book_id, page, note, deleted, created_at, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | 【D19/D24 切片 7】阅读器页码书签（批1：标记/跳转/管理）。 逻辑删复… |
| biz_fabushi_comment | id, post_id, user_id, type, content, audio_file_id, parent_comment_id, status | Long | NOT NULL AUTO_INCREMENT | — | — | 法布施统一评论(text文字/highlight重点/audio语音跟读 共用,… |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/fabushi/activities/ | fabushi:view | activityService.list |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/fabushi/activities/{id}/join | fabushi:view | activityService.join | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/fabushi/activities/ | fabushi:activity:manage | activityService.create | @RequestBody Map<String, Object> body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| PUT | /api/fabushi/activities/{id}/end | fabushi:activity:manage | activityService.end | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/fabushi/books/ | fabushi:view | bookService.pageData |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/fabushi/books/{id} | fabushi:view | bookService.detailData | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/fabushi/books/pending | fabushi:book:manage | bookService.pendingData |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/fabushi/books/ | fabushi:create | bookService.submitData | @RequestBody Map<String, Object> body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /fabushi/book,/fabushi/library；MP fabushi/book
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；fabushi:view；管理端 fabushi:book:manage
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 浏览类别/书目/章节；管理端审核/挂 PDF | 所有登录用户/治理者 | 站内/页面状态 | 无 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given fabushi:view；管理端 fabushi:book:manage When 浏览类别/书目/章节；管理端审核/挂 PDF Then 返回书目/章节；无权限 404/403
- 权限：Given 无权限/超范围 When 浏览类别/书目/章节；管理端审核/挂 PDF Then 403/400，不泄露对象数据
- 边界：Given 章节树状态门 P2 DEC-001；书目审核状态机 P2 DEC-002 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：章节树状态门 P2 DEC-001；书目审核状态机 P2 DEC-002 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-001 法布施章节树未复用书目状态门（decided）
- 关联裁决：DEC-AIGICRM-002 法布施书目审核状态迁移未定义/未限制（decided）
- 关联裁决：DEC-AIGICRM-017 小程序已打开页面权限撤销响应（decided）
- 关联裁决：DEC-AIGICRM-018 文件中心H5上传票的权限撤销时效（decided）
- 关联裁决：DEC-AIGICRM-028 法布施专项规格裁决与实现（decided）
- 关联裁决：DEC-AIGICRM-029 法布施未完成/未实测项（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：FabushiBookService；FabushiSectionService；library.vue/book.vue
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：法布施链
- 关联需求：REQ-AIGICRM-fabushi-business-completeness-20261117-S01, REQ-AIGICRM-fabushi-business-completeness-20261117-S02, REQ-AIGICRM-fabushi-business-completeness-20261117-S03, REQ-AIGICRM-fabushi-business-completeness-20261117-S04, REQ-AIGICRM-fabushi-business-completeness-20261117-S05, REQ-AIGICRM-fabushi-business-completeness-20261117-S06
- 关联裁决/差异：DEC-AIGICRM-001, DEC-AIGICRM-002, DEC-AIGICRM-017, DEC-AIGICRM-018, DEC-AIGICRM-028, DEC-AIGICRM-029
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-FAB-002 阅读/书架

#### A. 标识

- Epic：法布施：书目/阅读/发布/互动/治理/统计
- 模块 / 子模块 / 菜单 / 页面 / 入口：法布施 / — / 阅读/书架 / PC /fabushi/shelf,/fabushi/read/:bookId；MP fabushi/index/reader / 场景 FAB-02
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 FAB-02；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：法布施：书目/阅读/发布/互动/治理/统计
- 用户价值：登录用户 能完成“加入书架→阅读 PDF→记进度/书签→版式设置→阅读记录”，得到“返回书架/进度/书签/记录；无权限 403”。
- 业务价值：法布施链
- 不做的代价：D11 订阅消息未实现；D12/D24 未验
- 成功指标：返回书架/进度/书签/记录；无权限 403（可观测性待补）
- 需求意图：加入书架→阅读 PDF→记进度/书签→版式设置→阅读记录
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：登录用户
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：fabushi:view
- 数据范围：登录用户 + 书目/内容状态 + 分享
- 对象/行级授权：书目状态/内容归属
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：fabushi:view；本人书架/进度
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：fabushi:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：加入书架→阅读 PDF→记进度/书签→版式设置→阅读记录
- API：见 K（模块端点数 65，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：加入书架→阅读 PDF→记进度/书签→版式设置→阅读记录
2. 系统：书架三态（想读/在读/已读完）
3. 系统：PDF 页码进度
4. 系统：书签/版式按书记忆
5. 系统：阅读记录/提醒
6. 系统：返回书架/进度/书签/记录；无权限 403

#### G. 备选流程

- A1：角色差异 → 所有角色按本人；无角色差异
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：法布施书目 biz_fabushi_book.status pending → approved（触发：审核通过；副作用：状态覆盖；审计）
- 状态机：法布施书目 biz_fabushi_book.status pending → rejected（触发：审核驳回；副作用：状态覆盖；审计）
- 状态机：法布施书目 biz_fabushi_book.status approved → disabled（触发：停用；副作用：状态覆盖；入口隐藏）
- 状态机：法布施内容 biz_fabushi_post.status published → offline（触发：下架；副作用：状态offline；审计；入口隐藏）
- 状态机：法布施内容 biz_fabushi_post.status offline → published（触发：恢复；副作用：清下架元数据；审计）
- 写表/字段：biz_fabushi_activity, biz_fabushi_activity_join, biz_fabushi_book, biz_fabushi_bookmark
- 事件/消息：阅读提醒（设置）；无推送/订阅消息未实现
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：阅读提醒（设置）；无推送/订阅消息未实现

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_fabushi_activity | id, title, book_id, description, start_date, end_date, status, created_by | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_fabushi_activity_join | id, activity_id, user_id, joined_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_fabushi_book | id, category_code, title, author, publisher, edition_type, pages, pdf_file_id | Long | NOT NULL AUTO_INCREMENT | — | — | 法布施书目(一期 2026-11-15): 类别=字典 fabushi_cate… |
| biz_fabushi_bookmark | id, user_id, book_id, page, note, deleted, created_at, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | 【D19/D24 切片 7】阅读器页码书签（批1：标记/跳转/管理）。 逻辑删复… |
| biz_fabushi_comment | id, post_id, user_id, type, content, audio_file_id, parent_comment_id, status | Long | NOT NULL AUTO_INCREMENT | — | — | 法布施统一评论(text文字/highlight重点/audio语音跟读 共用,… |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/fabushi/activities/ | fabushi:view | activityService.list |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/fabushi/activities/{id}/join | fabushi:view | activityService.join | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/fabushi/activities/ | fabushi:activity:manage | activityService.create | @RequestBody Map<String, Object> body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| PUT | /api/fabushi/activities/{id}/end | fabushi:activity:manage | activityService.end | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/fabushi/books/ | fabushi:view | bookService.pageData |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/fabushi/books/{id} | fabushi:view | bookService.detailData | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/fabushi/books/pending | fabushi:book:manage | bookService.pendingData |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/fabushi/books/ | fabushi:create | bookService.submitData | @RequestBody Map<String, Object> body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /fabushi/shelf,/fabushi/read/:bookId；MP fabushi/index/reader
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；fabushi:view；本人书架/进度
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 加入书架→阅读 PDF→记进度/书签→版式设置→阅读记录 | 登录用户 | 站内/页面状态 | 阅读提醒（设置）；无推送/订阅消息未实现 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given fabushi:view；本人书架/进度 When 加入书架→阅读 PDF→记进度/书签→版式设置→阅读记录 Then 返回书架/进度/书签/记录；无权限 403
- 权限：Given 无权限/超范围 When 加入书架→阅读 PDF→记进度/书签→版式设置→阅读记录 Then 403/400，不泄露对象数据
- 边界：Given D11 订阅消息未实现；D12/D24 未验 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：D11 订阅消息未实现；D12/D24 未验 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-001 法布施章节树未复用书目状态门（decided）
- 关联裁决：DEC-AIGICRM-002 法布施书目审核状态迁移未定义/未限制（decided）
- 关联裁决：DEC-AIGICRM-017 小程序已打开页面权限撤销响应（decided）
- 关联裁决：DEC-AIGICRM-018 文件中心H5上传票的权限撤销时效（decided）
- 关联裁决：DEC-AIGICRM-028 法布施专项规格裁决与实现（decided）
- 关联裁决：DEC-AIGICRM-029 法布施未完成/未实测项（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：FabushiReadingService；FabushiBookmarkService；reader.vue
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：法布施链
- 关联需求：REQ-AIGICRM-fabushi-business-completeness-20261117-S01, REQ-AIGICRM-fabushi-business-completeness-20261117-S02, REQ-AIGICRM-fabushi-business-completeness-20261117-S03, REQ-AIGICRM-fabushi-business-completeness-20261117-S04, REQ-AIGICRM-fabushi-business-completeness-20261117-S05, REQ-AIGICRM-fabushi-business-completeness-20261117-S06
- 关联裁决/差异：DEC-AIGICRM-001, DEC-AIGICRM-002, DEC-AIGICRM-017, DEC-AIGICRM-018, DEC-AIGICRM-028, DEC-AIGICRM-029
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-FAB-003 三通道发布

#### A. 标识

- Epic：法布施：书目/阅读/发布/互动/治理/统计
- 模块 / 子模块 / 菜单 / 页面 / 入口：法布施 / — / 三通道发布 / PC /fabushi/feed 发布；MP fabushi/upload / 场景 FAB-03
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 FAB-03；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：法布施：书目/阅读/发布/互动/治理/统计
- 用户价值：持 fabushi:create 的人 能完成“选每日诵读/每日随施/再读一本→填内容/附件→提交”，得到“成功返回帖子；缺书/章节 400；越权 403”。
- 业务价值：法布施链
- 不做的代价：D11/D12/D24 未实现/未验；旧 Q 标记
- 成功指标：成功返回帖子；缺书/章节 400；越权 403（可观测性待补）
- 需求意图：选每日诵读/每日随施/再读一本→填内容/附件→提交
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：持 fabushi:create 的人
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：fabushi:create
- 数据范围：登录用户 + 书目/内容状态 + 分享
- 对象/行级授权：书目状态/内容归属
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：fabushi:create；songdu/zaidu 需已审核书目+章节；suishi 免标题免书目
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：fabushi:create
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：选每日诵读/每日随施/再读一本→填内容/附件→提交
- API：见 K（模块端点数 65，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：选每日诵读/每日随施/再读一本→填内容/附件→提交
2. 系统：类型归一
3. 系统：附件图/音/视限制
4. 系统：suishi 图最多9张
5. 系统：章节自录走 book:manage/self
6. 系统：写 post/附件
7. 系统：成功返回帖子；缺书/章节 400；越权 403

#### G. 备选流程

- A1：角色差异 → 所有发布者按 fabushi:create；治理者另可审
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：法布施书目 biz_fabushi_book.status pending → approved（触发：审核通过；副作用：状态覆盖；审计）
- 状态机：法布施书目 biz_fabushi_book.status pending → rejected（触发：审核驳回；副作用：状态覆盖；审计）
- 状态机：法布施书目 biz_fabushi_book.status approved → disabled（触发：停用；副作用：状态覆盖；入口隐藏）
- 状态机：法布施内容 biz_fabushi_post.status published → offline（触发：下架；副作用：状态offline；审计；入口隐藏）
- 状态机：法布施内容 biz_fabushi_post.status offline → published（触发：恢复；副作用：清下架元数据；审计）
- 写表/字段：biz_fabushi_activity, biz_fabushi_activity_join, biz_fabushi_book, biz_fabushi_bookmark
- 事件/消息：社区可见；无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：社区可见；无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_fabushi_activity | id, title, book_id, description, start_date, end_date, status, created_by | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_fabushi_activity_join | id, activity_id, user_id, joined_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_fabushi_book | id, category_code, title, author, publisher, edition_type, pages, pdf_file_id | Long | NOT NULL AUTO_INCREMENT | — | — | 法布施书目(一期 2026-11-15): 类别=字典 fabushi_cate… |
| biz_fabushi_bookmark | id, user_id, book_id, page, note, deleted, created_at, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | 【D19/D24 切片 7】阅读器页码书签（批1：标记/跳转/管理）。 逻辑删复… |
| biz_fabushi_comment | id, post_id, user_id, type, content, audio_file_id, parent_comment_id, status | Long | NOT NULL AUTO_INCREMENT | — | — | 法布施统一评论(text文字/highlight重点/audio语音跟读 共用,… |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/fabushi/activities/ | fabushi:view | activityService.list |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/fabushi/activities/{id}/join | fabushi:view | activityService.join | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/fabushi/activities/ | fabushi:activity:manage | activityService.create | @RequestBody Map<String, Object> body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| PUT | /api/fabushi/activities/{id}/end | fabushi:activity:manage | activityService.end | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/fabushi/books/ | fabushi:view | bookService.pageData |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/fabushi/books/{id} | fabushi:view | bookService.detailData | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/fabushi/books/pending | fabushi:book:manage | bookService.pendingData |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/fabushi/books/ | fabushi:create | bookService.submitData | @RequestBody Map<String, Object> body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /fabushi/feed 发布；MP fabushi/upload
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；fabushi:create；songdu/zaidu 需已审核书目+章节；suishi 免标题免书目
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 选每日诵读/每日随施/再读一本→填内容/附件→提交 | 持 fabushi:create 的人 | 站内/页面状态 | 社区可见；无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given fabushi:create；songdu/zaidu 需已审核书目+章节；suishi 免标题免书目 When 选每日诵读/每日随施/再读一本→填内容/附件→提交 Then 成功返回帖子；缺书/章节 400；越权 403
- 权限：Given 无权限/超范围 When 选每日诵读/每日随施/再读一本→填内容/附件→提交 Then 403/400，不泄露对象数据
- 边界：Given D11/D12/D24 未实现/未验；旧 Q 标记 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：D11/D12/D24 未实现/未验；旧 Q 标记 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-001 法布施章节树未复用书目状态门（decided）
- 关联裁决：DEC-AIGICRM-002 法布施书目审核状态迁移未定义/未限制（decided）
- 关联裁决：DEC-AIGICRM-017 小程序已打开页面权限撤销响应（decided）
- 关联裁决：DEC-AIGICRM-018 文件中心H5上传票的权限撤销时效（decided）
- 关联裁决：DEC-AIGICRM-028 法布施专项规格裁决与实现（decided）
- 关联裁决：DEC-AIGICRM-029 法布施未完成/未实测项（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：FabushiPostService.create/validateScopeTarget；FabushiScopeType；upload/index.js
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：法布施链
- 关联需求：REQ-AIGICRM-fabushi-business-completeness-20261117-S01, REQ-AIGICRM-fabushi-business-completeness-20261117-S02, REQ-AIGICRM-fabushi-business-completeness-20261117-S03, REQ-AIGICRM-fabushi-business-completeness-20261117-S04, REQ-AIGICRM-fabushi-business-completeness-20261117-S05, REQ-AIGICRM-fabushi-business-completeness-20261117-S06
- 关联裁决/差异：DEC-AIGICRM-001, DEC-AIGICRM-002, DEC-AIGICRM-017, DEC-AIGICRM-018, DEC-AIGICRM-028, DEC-AIGICRM-029
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-FAB-004 认知广场互动

#### A. 标识

- Epic：法布施：书目/阅读/发布/互动/治理/统计
- 模块 / 子模块 / 菜单 / 页面 / 入口：法布施 / — / 认知广场互动 / PC /fabushi/feed,/fabushi/detail；MP fabushi/feed/detail / 场景 FAB-04
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 FAB-04；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：法布施：书目/阅读/发布/互动/治理/统计
- 用户价值：登录用户 能完成“浏览三分区；木鱼/评论/复诵/已读；按书下钻”，得到“返回信息流/详情/互动结果；越权 404”。
- 业务价值：法布施链
- 不做的代价：D14 复诵已实现；运行态未验
- 成功指标：返回信息流/详情/互动结果；越权 404（可观测性待补）
- 需求意图：浏览三分区；木鱼/评论/复诵/已读；按书下钻
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：登录用户
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：fabushi:view
- 数据范围：登录用户 + 书目/内容状态 + 分享
- 对象/行级授权：书目状态/内容归属
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：fabushi:view；评论/复诵/木鱼按本人
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：fabushi:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：浏览三分区；木鱼/评论/复诵/已读；按书下钻
- API：见 K（模块端点数 65，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：浏览三分区；木鱼/评论/复诵/已读；按书下钻
2. 系统：三分区+按书聚合
3. 系统：评论三类型
4. 系统：复诵独立实体
5. 系统：已读 upsert
6. 系统：木鱼计数
7. 系统：返回信息流/详情/互动结果；越权 404

#### G. 备选流程

- A1：角色差异 → 所有角色按社区权限；治理者另可下架
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：法布施书目 biz_fabushi_book.status pending → approved（触发：审核通过；副作用：状态覆盖；审计）
- 状态机：法布施书目 biz_fabushi_book.status pending → rejected（触发：审核驳回；副作用：状态覆盖；审计）
- 状态机：法布施书目 biz_fabushi_book.status approved → disabled（触发：停用；副作用：状态覆盖；入口隐藏）
- 状态机：法布施内容 biz_fabushi_post.status published → offline（触发：下架；副作用：状态offline；审计；入口隐藏）
- 状态机：法布施内容 biz_fabushi_post.status offline → published（触发：恢复；副作用：清下架元数据；审计）
- 写表/字段：biz_fabushi_activity, biz_fabushi_activity_join, biz_fabushi_book, biz_fabushi_bookmark
- 事件/消息：无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_fabushi_activity | id, title, book_id, description, start_date, end_date, status, created_by | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_fabushi_activity_join | id, activity_id, user_id, joined_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_fabushi_book | id, category_code, title, author, publisher, edition_type, pages, pdf_file_id | Long | NOT NULL AUTO_INCREMENT | — | — | 法布施书目(一期 2026-11-15): 类别=字典 fabushi_cate… |
| biz_fabushi_bookmark | id, user_id, book_id, page, note, deleted, created_at, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | 【D19/D24 切片 7】阅读器页码书签（批1：标记/跳转/管理）。 逻辑删复… |
| biz_fabushi_comment | id, post_id, user_id, type, content, audio_file_id, parent_comment_id, status | Long | NOT NULL AUTO_INCREMENT | — | — | 法布施统一评论(text文字/highlight重点/audio语音跟读 共用,… |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/fabushi/activities/ | fabushi:view | activityService.list |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/fabushi/activities/{id}/join | fabushi:view | activityService.join | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/fabushi/activities/ | fabushi:activity:manage | activityService.create | @RequestBody Map<String, Object> body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| PUT | /api/fabushi/activities/{id}/end | fabushi:activity:manage | activityService.end | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/fabushi/books/ | fabushi:view | bookService.pageData |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/fabushi/books/{id} | fabushi:view | bookService.detailData | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/fabushi/books/pending | fabushi:book:manage | bookService.pendingData |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/fabushi/books/ | fabushi:create | bookService.submitData | @RequestBody Map<String, Object> body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /fabushi/feed,/fabushi/detail；MP fabushi/feed/detail
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；fabushi:view；评论/复诵/木鱼按本人
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 浏览三分区；木鱼/评论/复诵/已读；按书下钻 | 登录用户 | 站内/页面状态 | 无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given fabushi:view；评论/复诵/木鱼按本人 When 浏览三分区；木鱼/评论/复诵/已读；按书下钻 Then 返回信息流/详情/互动结果；越权 404
- 权限：Given 无权限/超范围 When 浏览三分区；木鱼/评论/复诵/已读；按书下钻 Then 403/400，不泄露对象数据
- 边界：Given D14 复诵已实现；运行态未验 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：D14 复诵已实现；运行态未验 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-001 法布施章节树未复用书目状态门（decided）
- 关联裁决：DEC-AIGICRM-002 法布施书目审核状态迁移未定义/未限制（decided）
- 关联裁决：DEC-AIGICRM-017 小程序已打开页面权限撤销响应（decided）
- 关联裁决：DEC-AIGICRM-018 文件中心H5上传票的权限撤销时效（decided）
- 关联裁决：DEC-AIGICRM-028 法布施专项规格裁决与实现（decided）
- 关联裁决：DEC-AIGICRM-029 法布施未完成/未实测项（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：FabushiPostService；FabushiRecitationService；feed.vue/detail.vue
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：法布施链
- 关联需求：REQ-AIGICRM-fabushi-business-completeness-20261117-S01, REQ-AIGICRM-fabushi-business-completeness-20261117-S02, REQ-AIGICRM-fabushi-business-completeness-20261117-S03, REQ-AIGICRM-fabushi-business-completeness-20261117-S04, REQ-AIGICRM-fabushi-business-completeness-20261117-S05, REQ-AIGICRM-fabushi-business-completeness-20261117-S06
- 关联裁决/差异：DEC-AIGICRM-001, DEC-AIGICRM-002, DEC-AIGICRM-017, DEC-AIGICRM-018, DEC-AIGICRM-028, DEC-AIGICRM-029
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-FAB-005 书目/内容治理

#### A. 标识

- Epic：法布施：书目/阅读/发布/互动/治理/统计
- 模块 / 子模块 / 菜单 / 页面 / 入口：法布施 / — / 书目/内容治理 / PC /fabushi/book,/fabushi/content / 场景 FAB-05
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 FAB-05；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：法布施：书目/阅读/发布/互动/治理/统计
- 用户价值：fabushi:book:manage/content:manage 能完成“审核/驳回/停用书目；挂 PDF；下架/恢复内容”，得到“成功刷新；无权限 403；非法状态待裁决”。
- 业务价值：法布施链
- 不做的代价：书目审核状态机 P2 DEC-002
- 成功指标：成功刷新；无权限 403；非法状态待裁决（可观测性待补）
- 需求意图：审核/驳回/停用书目；挂 PDF；下架/恢复内容
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：fabushi:book:manage/content:manage
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：fabushi:book:manage, fabushi:content:manage
- 数据范围：登录用户 + 书目/内容状态 + 分享
- 对象/行级授权：书目状态/内容归属
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：fabushi:book:manage；fabushi:content:manage
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：fabushi:book:manage, fabushi:content:manage
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：审核/驳回/停用书目；挂 PDF；下架/恢复内容
- API：见 K（模块端点数 65，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：审核/驳回/停用书目；挂 PDF；下架/恢复内容
2. 系统：approve/reject/disable 直接覆盖 status（无前态）
3. 系统：下架原因必填/审计
4. 系统：恢复需 offline
5. 系统：成功刷新；无权限 403；非法状态待裁决

#### G. 备选流程

- A1：角色差异 → 仅治理者；普通用户不可见管理页
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：法布施书目 biz_fabushi_book.status pending → approved（触发：审核通过；副作用：状态覆盖；审计）
- 状态机：法布施书目 biz_fabushi_book.status pending → rejected（触发：审核驳回；副作用：状态覆盖；审计）
- 状态机：法布施书目 biz_fabushi_book.status approved → disabled（触发：停用；副作用：状态覆盖；入口隐藏）
- 状态机：法布施内容 biz_fabushi_post.status published → offline（触发：下架；副作用：状态offline；审计；入口隐藏）
- 状态机：法布施内容 biz_fabushi_post.status offline → published（触发：恢复；副作用：清下架元数据；审计）
- 写表/字段：biz_fabushi_activity, biz_fabushi_activity_join, biz_fabushi_book, biz_fabushi_bookmark
- 事件/消息：审计；无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：审计；无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_fabushi_activity | id, title, book_id, description, start_date, end_date, status, created_by | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_fabushi_activity_join | id, activity_id, user_id, joined_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_fabushi_book | id, category_code, title, author, publisher, edition_type, pages, pdf_file_id | Long | NOT NULL AUTO_INCREMENT | — | — | 法布施书目(一期 2026-11-15): 类别=字典 fabushi_cate… |
| biz_fabushi_bookmark | id, user_id, book_id, page, note, deleted, created_at, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | 【D19/D24 切片 7】阅读器页码书签（批1：标记/跳转/管理）。 逻辑删复… |
| biz_fabushi_comment | id, post_id, user_id, type, content, audio_file_id, parent_comment_id, status | Long | NOT NULL AUTO_INCREMENT | — | — | 法布施统一评论(text文字/highlight重点/audio语音跟读 共用,… |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/fabushi/activities/ | fabushi:view | activityService.list |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/fabushi/activities/{id}/join | fabushi:view | activityService.join | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/fabushi/activities/ | fabushi:activity:manage | activityService.create | @RequestBody Map<String, Object> body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| PUT | /api/fabushi/activities/{id}/end | fabushi:activity:manage | activityService.end | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/fabushi/books/ | fabushi:view | bookService.pageData |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/fabushi/books/{id} | fabushi:view | bookService.detailData | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/fabushi/books/pending | fabushi:book:manage | bookService.pendingData |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/fabushi/books/ | fabushi:create | bookService.submitData | @RequestBody Map<String, Object> body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /fabushi/book,/fabushi/content
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；fabushi:book:manage；fabushi:content:manage
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 审核/驳回/停用书目；挂 PDF；下架/恢复内容 | fabushi:book:manage/content:ma… | 站内/页面状态 | 审计；无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given fabushi:book:manage；fabushi:content:manage When 审核/驳回/停用书目；挂 PDF；下架/恢复内容 Then 成功刷新；无权限 403；非法状态待裁决
- 权限：Given 无权限/超范围 When 审核/驳回/停用书目；挂 PDF；下架/恢复内容 Then 403/400，不泄露对象数据
- 边界：Given 书目审核状态机 P2 DEC-002 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：书目审核状态机 P2 DEC-002 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-001 法布施章节树未复用书目状态门（decided）
- 关联裁决：DEC-AIGICRM-002 法布施书目审核状态迁移未定义/未限制（decided）
- 关联裁决：DEC-AIGICRM-017 小程序已打开页面权限撤销响应（decided）
- 关联裁决：DEC-AIGICRM-018 文件中心H5上传票的权限撤销时效（decided）
- 关联裁决：DEC-AIGICRM-028 法布施专项规格裁决与实现（decided）
- 关联裁决：DEC-AIGICRM-029 法布施未完成/未实测项（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：FabushiBookService；FabushiPostService；content.vue
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：法布施链
- 关联需求：REQ-AIGICRM-fabushi-business-completeness-20261117-S01, REQ-AIGICRM-fabushi-business-completeness-20261117-S02, REQ-AIGICRM-fabushi-business-completeness-20261117-S03, REQ-AIGICRM-fabushi-business-completeness-20261117-S04, REQ-AIGICRM-fabushi-business-completeness-20261117-S05, REQ-AIGICRM-fabushi-business-completeness-20261117-S06
- 关联裁决/差异：DEC-AIGICRM-001, DEC-AIGICRM-002, DEC-AIGICRM-017, DEC-AIGICRM-018, DEC-AIGICRM-028, DEC-AIGICRM-029
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-FAB-006 统计/我的觉醒

#### A. 标识

- Epic：法布施：书目/阅读/发布/互动/治理/统计
- 模块 / 子模块 / 菜单 / 页面 / 入口：法布施 / — / 统计/我的觉醒 / PC /fabushi/stats,/fabushi/shelf；MP fabushi/index / 场景 FAB-06
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 FAB-06；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：法布施：书目/阅读/发布/互动/治理/统计
- 用户价值：持 fabushi:stats:view/登录用户 能完成“看个人/团队/部门统计；月度报告/导出；我的觉醒三板块”，得到“返回统计卡/榜单/进度/导出；越权 403”。
- 业务价值：法布施链
- 不做的代价：统计运行态未测
- 成功指标：返回统计卡/榜单/进度/导出；越权 403（可观测性待补）
- 需求意图：看个人/团队/部门统计；月度报告/导出；我的觉醒三板块
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：持 fabushi:stats:view/登录用户
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：fabushi:stats:export, fabushi:stats:view
- 数据范围：登录用户 + 书目/内容状态 + 分享
- 对象/行级授权：书目状态/内容归属
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：fabushi:stats:view；导出 fabushi:stats:export
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：fabushi:stats:export, fabushi:stats:view
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：看个人/团队/部门统计；月度报告/导出；我的觉醒三板块
- API：见 K（模块端点数 65，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：看个人/团队/部门统计；月度报告/导出；我的觉醒三板块
2. 系统：按 songdu/suishi/zaidu/复诵独立计数
3. 系统：团队范围
4. 系统：月度聚合
5. 系统：觉醒三板块+书架+记录
6. 系统：返回统计卡/榜单/进度/导出；越权 403

#### G. 备选流程

- A1：角色差异 → 统计按独立范围档；普通用户看本人/团队
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：法布施书目 biz_fabushi_book.status pending → approved（触发：审核通过；副作用：状态覆盖；审计）
- 状态机：法布施书目 biz_fabushi_book.status pending → rejected（触发：审核驳回；副作用：状态覆盖；审计）
- 状态机：法布施书目 biz_fabushi_book.status approved → disabled（触发：停用；副作用：状态覆盖；入口隐藏）
- 状态机：法布施内容 biz_fabushi_post.status published → offline（触发：下架；副作用：状态offline；审计；入口隐藏）
- 状态机：法布施内容 biz_fabushi_post.status offline → published（触发：恢复；副作用：清下架元数据；审计）
- 写表/字段：biz_fabushi_activity, biz_fabushi_activity_join, biz_fabushi_book, biz_fabushi_bookmark
- 事件/消息：无推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：无推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| biz_fabushi_activity | id, title, book_id, description, start_date, end_date, status, created_by | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_fabushi_activity_join | id, activity_id, user_id, joined_at | Long | NOT NULL AUTO_INCREMENT | — | — | — |
| biz_fabushi_book | id, category_code, title, author, publisher, edition_type, pages, pdf_file_id | Long | NOT NULL AUTO_INCREMENT | — | — | 法布施书目(一期 2026-11-15): 类别=字典 fabushi_cate… |
| biz_fabushi_bookmark | id, user_id, book_id, page, note, deleted, created_at, updated_at | Long | NOT NULL AUTO_INCREMENT | — | — | 【D19/D24 切片 7】阅读器页码书签（批1：标记/跳转/管理）。 逻辑删复… |
| biz_fabushi_comment | id, post_id, user_id, type, content, audio_file_id, parent_comment_id, status | Long | NOT NULL AUTO_INCREMENT | — | — | 法布施统一评论(text文字/highlight重点/audio语音跟读 共用,… |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| GET | /api/fabushi/stats/export | fabushi:stats:export | dashboardService.dashboard | @RequestParam(defaultValue = "week" | ResponseEntity<byte[]> | 未标注 | 未标注 | 未标注 |
| GET | /api/fabushi/stats/monthly/export | fabushi:stats:export | dashboardService.monthly | @RequestParam(required = false | ResponseEntity<byte[]> | 未标注 | 未标注 | 未标注 |
| GET | /api/fabushi/activities/ | fabushi:view | activityService.list |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| POST | /api/fabushi/activities/{id}/join | fabushi:view | activityService.join | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| POST | /api/fabushi/activities/ | fabushi:activity:manage | activityService.create | @RequestBody Map<String, Object> body | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| PUT | /api/fabushi/activities/{id}/end | fabushi:activity:manage | activityService.end | @PathVariable Long id | Result<Void> | 未标注 | 未标注 | 未标注 |
| GET | /api/fabushi/books/ | fabushi:view | bookService.pageData |  | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |
| GET | /api/fabushi/books/{id} | fabushi:view | bookService.detailData | @PathVariable Long id | Result<Map<String, Object>> | 未标注 | 未标注 | 未标注 |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC /fabushi/stats,/fabushi/shelf；MP fabushi/index
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；fabushi:stats:view；导出 fabushi:stats:export
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 看个人/团队/部门统计；月度报告/导出；我的觉醒三板块 | 持 fabushi:stats:view/登录用户 | 站内/页面状态 | 无推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given fabushi:stats:view；导出 fabushi:stats:export When 看个人/团队/部门统计；月度报告/导出；我的觉醒三板块 Then 返回统计卡/榜单/进度/导出；越权 403
- 权限：Given 无权限/超范围 When 看个人/团队/部门统计；月度报告/导出；我的觉醒三板块 Then 403/400，不泄露对象数据
- 边界：Given 统计运行态未测 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：统计运行态未测 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-001 法布施章节树未复用书目状态门（decided）
- 关联裁决：DEC-AIGICRM-002 法布施书目审核状态迁移未定义/未限制（decided）
- 关联裁决：DEC-AIGICRM-017 小程序已打开页面权限撤销响应（decided）
- 关联裁决：DEC-AIGICRM-018 文件中心H5上传票的权限撤销时效（decided）
- 关联裁决：DEC-AIGICRM-028 法布施专项规格裁决与实现（decided）
- 关联裁决：DEC-AIGICRM-029 法布施未完成/未实测项（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：FabushiStatsService；FabushiReadingService；stats.vue
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：法布施链
- 关联需求：REQ-AIGICRM-fabushi-business-completeness-20261117-S01, REQ-AIGICRM-fabushi-business-completeness-20261117-S02, REQ-AIGICRM-fabushi-business-completeness-20261117-S03, REQ-AIGICRM-fabushi-business-completeness-20261117-S04, REQ-AIGICRM-fabushi-business-completeness-20261117-S05, REQ-AIGICRM-fabushi-business-completeness-20261117-S06
- 关联裁决/差异：DEC-AIGICRM-001, DEC-AIGICRM-002, DEC-AIGICRM-017, DEC-AIGICRM-018, DEC-AIGICRM-028, DEC-AIGICRM-029
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-PROF-001 应用中心

#### A. 标识

- Epic：小程序是 PC 的入口延伸，不引入独立权限模型
- 模块 / 子模块 / 菜单 / 页面 / 入口：个人中心 / — / 应用中心 / 小程序 app/index / 场景 PROF-01
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 PROF-01；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：小程序是 PC 的入口延伸，不引入独立权限模型
- 用户价值：登录用户 能完成“打开应用中心，点模块卡片”，得到“返回可见模块卡片；无权限不显示”。
- 业务价值：小程序外壳
- 不做的代价：入口权限映射需核对
- 成功指标：返回可见模块卡片；无权限不显示（可观测性待补）
- 需求意图：打开应用中心，点模块卡片
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：登录用户
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：未在场景中列码（见 7.1 控制器注解）
- 数据范围：本人
- 对象/行级授权：本人
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：登录即可；按当前权限过滤入口；单码/any-of
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：按角色/范围配置
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：打开应用中心，点模块卡片
- API：见 K（模块端点数 0，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：打开应用中心，点模块卡片
2. 系统：按权限 Ready 构造入口
3. 系统：权限变化重算
4. 系统：tab 用 switchTab，普通页 navigateTo
5. 系统：返回可见模块卡片；无权限不显示

#### G. 备选流程

- A1：角色差异 → admin 显示全部；普通用户按权限；无独立模型
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：用户 sys_user.pwd_changed_at 旧值 → 新值（触发：改密/重置密码；副作用：旧token失效；强制重新登录）
- 写表/字段：见 J
- 事件/消息：无
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：无

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| — | — | — | — | — | — | 无实体字段记录 |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| — | — | — | — | — | — | — | — | — |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：小程序 app/index
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；登录即可；按当前权限过滤入口；单码/any-of
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 打开应用中心，点模块卡片 | 登录用户 | 站内/页面状态 | 无 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given 登录即可；按当前权限过滤入口；单码/any-of When 打开应用中心，点模块卡片 Then 返回可见模块卡片；无权限不显示
- 权限：Given 无权限/超范围 When 打开应用中心，点模块卡片 Then 403/400，不泄露对象数据
- 边界：Given 入口权限映射需核对 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：入口权限映射需核对 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-017 小程序已打开页面权限撤销响应（decided）
- 关联裁决：DEC-AIGICRM-038 工作台跨端范围与权限诊断覆盖（decided）
- 关联裁决：DEC-AIGICRM-040 找回密码密码规则手册过期（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：app/index.js APP_MODULES/computeApps/onPermissionChanged；permission-ready.js
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：小程序外壳
- 关联需求：REQ-AIGICRM-security-auth-S02, REQ-AIGICRM-security-auth-S04
- 关联裁决/差异：DEC-AIGICRM-017, DEC-AIGICRM-038, DEC-AIGICRM-040
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-PROF-002 个人中心/反馈/微信/法务

#### A. 标识

- Epic：小程序是 PC 的入口延伸，不引入独立权限模型
- 模块 / 子模块 / 菜单 / 页面 / 入口：个人中心 / — / 个人中心/反馈/微信/法务 / 小程序 profile/* / 场景 PROF-02
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 PROF-02；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：小程序是 PC 的入口延伸，不引入独立权限模型
- 用户价值：登录用户 能完成“看个人资料/范围；提交反馈草稿；看微信绑定状态；看法务文档”，得到“返回个人资料/草稿/说明页；无服务端提交”。
- 业务价值：个人中心
- 不做的代价：反馈无服务端工单；微信绑定未接
- 成功指标：返回个人资料/草稿/说明页；无服务端提交（可观测性待补）
- 需求意图：看个人资料/范围；提交反馈草稿；看微信绑定状态；看法务文档
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：登录用户
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：未在场景中列码（见 7.1 控制器注解）
- 数据范围：本人
- 对象/行级授权：本人
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：登录即可；反馈本地草稿；微信绑定仅占位；法务静态
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：按角色/范围配置
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：看个人资料/范围；提交反馈草稿；看微信绑定状态；看法务文档
- API：见 K（模块端点数 0，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：看个人资料/范围；提交反馈草稿；看微信绑定状态；看法务文档
2. 系统：反馈按 userId/username 本地隔离，最多2000字
3. 系统：微信绑定不请求身份
4. 系统：法务静态页
5. 系统：返回个人资料/草稿/说明页；无服务端提交

#### G. 备选流程

- A1：角色差异 → 所有角色本人；无角色差异
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：用户 sys_user.pwd_changed_at 旧值 → 新值（触发：改密/重置密码；副作用：旧token失效；强制重新登录）
- 写表/字段：见 J
- 事件/消息：无
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：无

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| — | — | — | — | — | — | 无实体字段记录 |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| — | — | — | — | — | — | — | — | — |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：小程序 profile/*
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；登录即可；反馈本地草稿；微信绑定仅占位；法务静态
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 看个人资料/范围；提交反馈草稿；看微信绑定状态；看法务文档 | 登录用户 | 站内/页面状态 | 无 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given 登录即可；反馈本地草稿；微信绑定仅占位；法务静态 When 看个人资料/范围；提交反馈草稿；看微信绑定状态；看法务文档 Then 返回个人资料/草稿/说明页；无服务端提交
- 权限：Given 无权限/超范围 When 看个人资料/范围；提交反馈草稿；看微信绑定状态；看法务文档 Then 403/400，不泄露对象数据
- 边界：Given 反馈无服务端工单；微信绑定未接 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：反馈无服务端工单；微信绑定未接 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-017 小程序已打开页面权限撤销响应（decided）
- 关联裁决：DEC-AIGICRM-038 工作台跨端范围与权限诊断覆盖（decided）
- 关联裁决：DEC-AIGICRM-040 找回密码密码规则手册过期（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：profile/index.js/feedback/wechat/legal；feedback-draft.js
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：个人中心
- 关联需求：REQ-AIGICRM-security-auth-S02, REQ-AIGICRM-security-auth-S04
- 关联裁决/差异：DEC-AIGICRM-017, DEC-AIGICRM-038, DEC-AIGICRM-040
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-PROF-003 权限诊断

#### A. 标识

- Epic：小程序是 PC 的入口延伸，不引入独立权限模型
- 模块 / 子模块 / 菜单 / 页面 / 入口：个人中心 / — / 权限诊断 / 小程序 profile/diagnostic / 场景 PROF-03
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 PROF-03；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：小程序是 PC 的入口延伸，不引入独立权限模型
- 用户价值：登录用户 能完成“打开诊断页，看权限码/范围/epoch；刷新/复制”，得到“返回诊断信息；可复制权限串”。
- 业务价值：个人中心
- 不做的代价：诊断范围覆盖不全 DEC-038
- 成功指标：返回诊断信息；可复制权限串（可观测性待补）
- 需求意图：打开诊断页，看权限码/范围/epoch；刷新/复制
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：登录用户
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：未在场景中列码（见 7.1 控制器注解）
- 数据范围：本人
- 对象/行级授权：本人
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：登录即可；仅本人
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：按角色/范围配置
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：打开诊断页，看权限码/范围/epoch；刷新/复制
- API：见 K（模块端点数 0，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：打开诊断页，看权限码/范围/epoch；刷新/复制
2. 系统：读取当前账号权限码/基础范围/permVersion/本地 permEpoch
3. 系统：模块范围标签不全
4. 系统：返回诊断信息；可复制权限串

#### G. 备选流程

- A1：角色差异 → 所有角色本人；诊断覆盖缺 task/score/fabushi
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：用户 sys_user.pwd_changed_at 旧值 → 新值（触发：改密/重置密码；副作用：旧token失效；强制重新登录）
- 写表/字段：见 J
- 事件/消息：无
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：无

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| — | — | — | — | — | — | 无实体字段记录 |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| — | — | — | — | — | — | — | — | — |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：小程序 profile/diagnostic
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；登录即可；仅本人
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 打开诊断页，看权限码/范围/epoch；刷新/复制 | 登录用户 | 站内/页面状态 | 无 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given 登录即可；仅本人 When 打开诊断页，看权限码/范围/epoch；刷新/复制 Then 返回诊断信息；可复制权限串
- 权限：Given 无权限/超范围 When 打开诊断页，看权限码/范围/epoch；刷新/复制 Then 403/400，不泄露对象数据
- 边界：Given 诊断范围覆盖不全 DEC-038 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：诊断范围覆盖不全 DEC-038 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 关联裁决：DEC-AIGICRM-017 小程序已打开页面权限撤销响应（decided）
- 关联裁决：DEC-AIGICRM-038 工作台跨端范围与权限诊断覆盖（decided）
- 关联裁决：DEC-AIGICRM-040 找回密码密码规则手册过期（decided）
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：diagnostic/index.js；api/auth.js
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：个人中心
- 关联需求：REQ-AIGICRM-security-auth-S02, REQ-AIGICRM-security-auth-S04
- 关联裁决/差异：DEC-AIGICRM-017, DEC-AIGICRM-038, DEC-AIGICRM-040
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-PERM-001 权限变更→生效

#### A. 标识

- Epic：权限配置必须在线生效：目标≤1秒，含已打开页面
- 模块 / 子模块 / 菜单 / 页面 / 入口：权限与范围 / — / 权限变更→生效 / PC/MP 所有页面；权限中心保存 / 场景 PERM-01
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 PERM-01；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：权限配置必须在线生效：目标≤1秒，含已打开页面
- 用户价值：管理员/被调整用户 能完成“管理员改角色/用户/范围/文件授权→保存；用户端自动刷新”，得到“管理员保存成功；用户端按钮/菜单/页面更新；撤权后 1s 内退出”。
- 业务价值：权限配置→在线生效
- 不做的代价：客户端≤1s BLOCKED；MP 撤权 DEC-017
- 成功指标：管理员保存成功；用户端按钮/菜单/页面更新；撤权后 1s 内退出（可观测性待补）
- 需求意图：管理员改角色/用户/范围/文件授权→保存；用户端自动刷新
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：管理员/被调整用户
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：system:role
- 数据范围：7 档 + 对象/字段 + DENY
- 对象/行级授权：功能码 + 范围 + 对象 + 字段
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：管理员持 system:role/user/config 等；服务端最终裁决
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：system:role
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：管理员改角色/用户/范围/文件授权→保存；用户端自动刷新
- API：见 K（模块端点数 0，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：管理员改角色/用户/范围/文件授权→保存；用户端自动刷新
2. 系统：保存
3. 系统：清缓存
4. 系统：permEpoch+1
5. 系统：WS广播/1s轮询
6. 系统：客户端重取权限
7. 系统：dirty 表单保留提示
8. 系统：列表/详情重拉
9. 系统：撤权页面退出
10. 系统：管理员保存成功；用户端按钮/菜单/页面更新；撤权后 1s 内退出

#### G. 备选流程

- A1：角色差异 → admin/总监/行政按码；被调整用户被动接收；MP 页面处理不统一
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：无显式状态迁移（以 F 的行为为准）
- 写表/字段：见 J
- 事件/消息：权限刷新通知（WS）；无业务推送
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：权限刷新通知（WS）；无业务推送

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| — | — | — | — | — | — | 无实体字段记录 |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| — | — | — | — | — | — | — | — | — |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：PC/MP 所有页面；权限中心保存
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；管理员持 system:role/user/config 等；服务端最终裁决
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 管理员改角色/用户/范围/文件授权→保存；用户端自动刷新 | 管理员/被调整用户 | 站内/页面状态 | 权限刷新通知（WS）；无业务推送 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given 管理员持 system:role/user/config 等；服务端最终裁决 When 管理员改角色/用户/范围/文件授权→保存；用户端自动刷新 Then 管理员保存成功；用户端按钮/菜单/页面更新；撤权后 1s 内退出
- 权限：Given 无权限/超范围 When 管理员改角色/用户/范围/文件授权→保存；用户端自动刷新 Then 403/400，不泄露对象数据
- 边界：Given 客户端≤1s BLOCKED；MP 撤权 DEC-017 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：客户端≤1s BLOCKED；MP 撤权 DEC-017 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：PermEpochService；PermWebSocketHandler；PC store/user.js；MP permission-refresh.js
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：权限配置→在线生效
- 关联需求：REQ-AIGICRM-requirements-S02, REQ-AIGICRM-visibility-S01, REQ-AIGICRM-visibility-S02, REQ-AIGICRM-visibility-S03, REQ-AIGICRM-visibility-S04, REQ-AIGICRM-visibility-S05
- 关联裁决/差异：无
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）

### REQ-PERM-002 数据范围可见性

#### A. 标识

- Epic：数据范围必须落到查询层：7档+集团边界
- 模块 / 子模块 / 菜单 / 页面 / 入口：权限与范围 / — / 数据范围可见性 / 所有列表/详情/统计/导出 / 场景 PERM-02
- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）
- Owner：dongjun
- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）
- 状态：draft
- 版本：v1.0 / 2026-11-28
- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 PERM-02；对应 `docs/business/*.md`；条款级索引见 4.2.1

#### B. 意图

- 问题：数据范围必须落到查询层：7档+集团边界
- 用户价值：所有角色 能完成“打开任意业务列表/统计”，得到“返回范围内数据；越权空/403；admin 全量”。
- 业务价值：身份/权限→全模块
- 不做的代价：七档映射 DEC-015；审批空范围 P1 DEC-024
- 成功指标：返回范围内数据；越权空/403；admin 全量（可观测性待补）
- 需求意图：打开任意业务列表/统计
- 备选方案：未记录（源文档未提供）
- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计

#### C. 角色与权限

- 主要角色：所有角色
- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限
- 功能码：未在场景中列码（见 7.1 控制器注解）
- 数据范围：7 档 + 对象/字段 + DENY
- 对象/行级授权：功能码 + 范围 + 对象 + 字段
- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）
- 字段级权限：见附录 E（字段状态矩阵）
- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）

#### D. 前置条件

- 状态前置：按模块范围（7档）+集团租户+对象权限
- 数据前置：见 J（表/字段）；无数据时按空态处理
- 配置前置：按角色/范围配置
- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）

#### E. 触发

- 用户动作：打开任意业务列表/统计
- API：见 K（模块端点数 0，列出前 8 条）
- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）

#### F. 主流程（Actor/System 交替）

1. 用户：打开任意业务列表/统计
2. 系统：resolveModuleUsers
3. 系统：可见用户/部门集合
4. 系统：SQL wrapper
5. 系统：列表/详情/统计/导出同口径
6. 系统：空范围 fail-closed
7. 系统：返回范围内数据；越权空/403；admin 全量

#### G. 备选流程

- A1：角色差异 → admin all；总监 custom；行政 office；销售员 team；多角色并集
- A2：无显式备选流程（源文档未定义，待补）

#### H. 异常流程

| 编号 | 条件 | 系统行为 | 错误码 | 提示 | 恢复 |
|---|---|---|---|---|---|
| E1 | 无权限/超范围 | 拒绝 | 403 | 无权限或超出数据范围 | 申请权限/切换范围 |
| E2 | 参数非法 | 拒绝 | 400 | 参数校验失败（见消息目录） | 修正后重试 |
| E3 | 重复/冲突 | 拒绝或幂等 | 409/业务提示 | 重复处理/重名/状态冲突（如有） | 刷新后重试 |
| E4 | 超时/并发 | 待补 | 待补 | 并发/超时（运行态未测） | 重试/刷新 |
| E5 | 依赖失败 | 待补 | 待补 | 文件存储/消息/第三方不可用 | 降级/重试 |

#### I. 后置条件 / 状态变化

- 状态机：无显式状态迁移（以 F 的行为为准）
- 写表/字段：见 J
- 事件/消息：无
- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）
- 缓存/索引：权限变更走 cache+epoch（见 7.3）
- 通知：无

#### J. 数据

| 表/实体 | 字段（示例） | 类型 | 枚举/约束 | 默认 | 校验 | 说明 |
|---|---|---|---|---|---|---|
| — | — | — | — | — | — | 无实体字段记录 |

#### K. 接口

| 方法 | 路径 | 权限码 | Service | 请求 | 响应 | 错误码 | 幂等 | 限流 |
|---|---|---|---|---|---|---|---|---|
| — | — | — | — | — | — | — | — | — |

> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。

#### L. UX

- 页面布局：所有列表/详情/统计/导出
- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」
- 空态/加载态/错误态：未在需求中定义（待补）
- 权限显隐：按功能码与数据范围；按模块范围（7档）+集团租户+对象权限
- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异
- 可访问性：未定义（WCAG 2.2 AA 待补）

#### M. 消息/通知

| 触发 | 接收人 | 通道 | 模板/内容 | 时机 | 重试/降级 |
|---|---|---|---|---|---|
| 打开任意业务列表/统计 | 所有角色 | 站内/页面状态 | 无 | 即时 | 无（未实现重试） |

#### N. 分析/埋点

| 事件 | 属性 | 用途 | 指标 |
|---|---|---|---|
| —（未定义） | — | 当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001） | — |

#### O. 验收标准

- Given 按模块范围（7档）+集团租户+对象权限 When 打开任意业务列表/统计 Then 返回范围内数据；越权空/403；admin 全量
- 权限：Given 无权限/超范围 When 打开任意业务列表/统计 Then 403/400，不泄露对象数据
- 边界：Given 七档映射 DEC-015；审批空范围 P1 DEC-024 When 执行本场景 Then 见 P（待补运行态）
- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）
- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）

#### P. 风险 / 依赖

- 风险：七档映射 DEC-015；审批空范围 P1 DEC-024 → 缓解：按 DEC/验收补测 → Owner：dongjun
- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）

#### Q. 代码/设计锚点

- Controller/Service/Mapper/UI：OrgScopeResolver；AuthorizationService；GroupScopeUtil；各模块 Service
- 设计稿/原型：无
- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列

#### R. 测试证据

- 单测：待补
- 契约：待补
- 运行态：BLOCKED（测试环境不可达）
- 真机/浏览器：BLOCKED（无真机/DevTools）
- 证据链接：—（不得以静态代码冒充）

#### S. 关联

- 业务链：身份/权限→全模块
- 关联需求：REQ-AIGICRM-requirements-S02, REQ-AIGICRM-visibility-S01, REQ-AIGICRM-visibility-S02, REQ-AIGICRM-visibility-S03, REQ-AIGICRM-visibility-S04, REQ-AIGICRM-visibility-S05
- 关联裁决/差异：无
- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）


---

## 5. 非功能需求

### 5.1 类别与指标

| 类别 | 指标示例 | 本项目状态 |
|---|---|---|
| 性能 | P95 延迟、吞吐、并发、容量 | 权限≤1s BLOCKED；列表/统计/导出口径 BLOCKED |
| 可用性 | SLA、MTTR、故障恢复 | 未定义 |
| 安全 | 认证、授权、加密、密钥、越权 | 双门/租户已核 L2；private 冲突 DEC-020 |
| 隐私 | 最小化、保留、删除、脱敏 | 保留期未定义；软删+回收站 |
| 兼容 | 浏览器/OS/小程序内核/API 版本 | PC/MP 同后端；真机 BLOCKED |
| 可访问性 | WCAG 2.2 AA、键盘、读屏 | 未定义（待补） |
| 可观测 | 日志、指标、追踪、告警 | 日志有；指标/告警未定义 |
| 可维护 | 模块化、契约、文档 | 契约脚本已接门禁；P3-3 待治理 |
| 国际化 | 文案、时区、货币、RTL | 单语言（中文），未定义 |
| 灾备 | RPO/RTO、备份、恢复 | 未定义（生产未授权） |

### 5.2 NFR 模板

字段：需求 / 指标 / 测量方法 / 验收标准 / 证据 / 状态。以下 8 条按此展开。

### NFR-PERF-001 权限变更目标≤1秒，含已打开页面

- 需求：权限变更目标≤1秒，含已打开页面
- 指标：撤权后 1s 内按钮/页面更新
- 测量方法：运行态计时（WebSocket/1s 轮询）
- 验收标准：Given 目标环境/账号 When 运行态计时（WebSocket/1s 轮询） Then 撤权后 1s 内按钮/页面更新
- 证据：待补（测试环境不可达）
- 状态：BLOCKED

### NFR-SEC-001 private 仅上传者本人，admin 不看他人 private

- 需求：private 仅上传者本人，admin 不看他人 private
- 指标：非上传者列表/详情/下载 403/404
- 测量方法：private 读写矩阵
- 验收标准：Given 目标环境/账号 When private 读写矩阵 Then 非上传者列表/详情/下载 403/404
- 证据：待补（已裁决但代码不符）
- 状态：冲突 DEC-020

### NFR-SEC-002 文件动作双门：全局码 + 对象/夹授权

- 需求：文件动作双门：全局码 + 对象/夹授权
- 指标：缺任一不放行
- 测量方法：接口负例 + 对象矩阵
- 验收标准：Given 目标环境/账号 When 接口负例 + 对象矩阵 Then 缺任一不放行
- 证据：待补（静态已核，L4 待补）
- 状态：部分

### NFR-DATA-001 租户 fail-closed，无集团=不可见

- 需求：租户 fail-closed，无集团=不可见
- 指标：无集团用户查询恒空
- 测量方法：无集团账号查询
- 验收标准：Given 目标环境/账号 When 无集团账号查询 Then 无集团用户查询恒空
- 证据：待补（运行态待补）
- 状态：已核（L2）

### NFR-AUDIT-001 软删/回收站/审计留痕/激励重算不可关闭

- 需求：软删/回收站/审计留痕/激励重算不可关闭
- 指标：删除/恢复有审计和回收站
- 测量方法：删除→回收站→恢复链路
- 验收标准：Given 目标环境/账号 When 删除→回收站→恢复链路 Then 删除/恢复有审计和回收站
- 证据：待补（运行态待补）
- 状态：部分

### NFR-COMPAT-001 PC/MP 共用后端/账号/权限/数据，仅布局差异

- 需求：PC/MP 共用后端/账号/权限/数据，仅布局差异
- 指标：同账号两端权限一致
- 测量方法：双端同账号对照
- 验收标准：Given 目标环境/账号 When 双端同账号对照 Then 同账号两端权限一致
- 证据：待补（真机 BLOCKED）
- 状态：部分

### NFR-PERF-002 列表/统计/导出口径一致，范围在查询层

- 需求：列表/统计/导出口径一致，范围在查询层
- 指标：同筛选下列表与统计一致
- 测量方法：同筛选对照 + 导出抽样
- 验收标准：Given 目标环境/账号 When 同筛选对照 + 导出抽样 Then 同筛选下列表与统计一致
- 证据：待补（运行态未测）
- 状态：BLOCKED

### NFR-MSG-001 审批提交/通过/驳回的通知

- 需求：审批提交/通过/驳回的通知
- 指标：审批人/申请人收到通知
- 测量方法：审批全链路
- 验收标准：Given 目标环境/账号 When 审批全链路 Then 审批人/申请人收到通知
- 证据：待补（当前无站内信/推送）
- 状态：GAP

---

## 6. 数据需求

### 6.1 实体清单

| 实体/表 | 说明 | Owner | 保留期 | 租户隔离 |
|---|---|---|---|---|
| biz_approval | 业务表；12 列 | 审批管理 | 未定义（软删+回收站） | 是 |
| biz_approval_config | 业务表；11 列 | 审批管理 | 未定义（软删+回收站） | 是 |
| biz_approval_flow | 业务表；8 列 | 审批管理 | 未定义（软删+回收站） | 是 |
| biz_approval_node | 业务表；11 列 | 审批管理 | 未定义（软删+回收站） | 是 |
| biz_contact | 业务表；10 列 | 跨模块/全局 | 未定义（软删+回收站） | 是 |
| biz_customer | 业务表；42 列 | 客户管理 | 未定义（软删+回收站） | 是 |
| biz_customer_bak_0624 | 业务表；32 列 | 客户管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| biz_customer_event | 业务表；10 列 | 客户管理 | 未定义（软删+回收站） | 是 |
| biz_customer_file | 业务表；7 列 | 客户管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| biz_customer_indicator | 业务表；14 列 | 客户管理 | 未定义（软删+回收站） | 是 |
| biz_customer_log | 业务表；7 列 | 客户管理 | 未定义（软删+回收站） | 是 |
| biz_customer_share | 业务表；6 列 | 客户管理 | 未定义（软删+回收站） | 是 |
| biz_customer_stage_amount | 业务表；12 列 | 客户管理 | 未定义（软删+回收站） | 是 |
| biz_customer_transfer | 业务表；8 列 | 客户管理 | 未定义（软删+回收站） | 是 |
| biz_fabushi_activity | 业务表；12 列 | 法布施 | 未定义（软删+回收站） | 是 |
| biz_fabushi_activity_join | 业务表；5 列 | 法布施 | 未定义（软删+回收站） | 是 |
| biz_fabushi_book | 业务表；18 列 | 法布施 | 未定义（软删+回收站） | 是 |
| biz_fabushi_bookmark | 业务表；9 列 | 法布施 | 未定义（软删+回收站） | 是 |
| biz_fabushi_comment | 业务表；12 列 | 法布施 | 未定义（软删+回收站） | 是 |
| biz_fabushi_like | 业务表；5 列 | 法布施 | 未定义（软删+回收站） | 是 |
| biz_fabushi_post | 业务表；15 列 | 法布施 | 未定义（软删+回收站） | 是 |
| biz_fabushi_post_attachment | 业务表；8 列 | 法布施 | 未定义（软删+回收站） | 是 |
| biz_fabushi_read_status | 业务表；5 列 | 法布施 | 未定义（软删+回收站） | 是 |
| biz_fabushi_reading_progress | 业务表；8 列 | 法布施 | 未定义（软删+回收站） | 是 |
| biz_fabushi_recitation | 业务表；9 列 | 法布施 | 未定义（软删+回收站） | 是 |
| biz_fabushi_section | 业务表；10 列 | 法布施 | 未定义（软删+回收站） | 是 |
| biz_fabushi_shelf | 业务表；9 列 | 法布施 | 未定义（软删+回收站） | 是 |
| biz_fabushi_shelf_group | 业务表；9 列 | 法布施 | 未定义（软删+回收站） | 是 |
| biz_fabushi_user_setting | 业务表；9 列 | 法布施 | 未定义（软删+回收站） | 是 |
| biz_file | 业务表；21 列 | 文件管理 | 未定义（软删+回收站） | 是 |
| biz_file_folder | 业务表；14 列 | 文件管理 | 未定义（软删+回收站） | 是 |
| biz_file_grant | 业务表；14 列 | 文件管理 | 未定义（软删+回收站） | 是 |
| biz_file_link | 业务表；8 列 | 文件管理 | 未定义（软删+回收站） | 是 |
| biz_file_permission | 业务表；6 列 | 文件管理 | 未定义（软删+回收站） | 是 |
| biz_file_share | 业务表；6 列 | 文件管理 | 未定义（软删+回收站） | 是 |
| biz_file_version | 业务表；14 列 | 文件管理 | 未定义（软删+回收站） | 是 |
| biz_folder_acl | 业务表；7 列 | 跨模块/全局 | 未定义（软删+回收站） | 是 |
| biz_folder_type_default | 业务表；10 列 | 跨模块/全局 | 未定义（软删+回收站） | 是 |
| biz_form_draft | 业务表；8 列 | 客户管理 | 未定义（软删+回收站） | 是 |
| biz_incentive_category | 业务表；10 列 | 四项激励 | 未定义（软删+回收站） | 是 |
| biz_incentive_grant | 业务表；7 列 | 四项激励 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| biz_incentive_permission | 业务表；8 列 | 四项激励 | 未定义（软删+回收站） | 是 |
| biz_incentive_read | 业务表；4 列 | 四项激励 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| biz_incentive_record | 业务表；23 列 | 四项激励 | 未定义（软删+回收站） | 是 |
| biz_invoice | 业务表；15 列 | 跨模块/全局 | 未定义（软删+回收站） | 是 |
| biz_lifecycle_item | 业务表；10 列 | 客户管理 | 未定义（软删+回收站） | 是 |
| biz_lifecycle_request | 业务表；23 列 | 客户管理 | 未定义（软删+回收站） | 是 |
| biz_payment | 业务表；12 列 | 跨模块/全局 | 未定义（软删+回收站） | 是 |
| biz_recycle_bin | 业务表；13 列 | 系统管理 | 未定义（软删+回收站） | 是 |
| biz_recycle_export | 业务表；15 列 | 系统管理 | 未定义（软删+回收站） | 是 |
| biz_reminder | 业务表；12 列 | 提醒管理 | 未定义（软删+回收站） | 是 |
| biz_score_entry | 业务表；10 列 | 积分管理 | 未定义（软删+回收站） | 是 |
| biz_score_item | 业务表；10 列 | 积分管理 | 未定义（软删+回收站） | 是 |
| biz_score_participant | 业务表；6 列 | 积分管理 | 未定义（软删+回收站） | 是 |
| biz_sea_config | 业务表；23 列 | 公海管理 | 未定义（软删+回收站） | 是 |
| biz_sea_config_bak_0624 | 业务表；11 列 | 公海管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| biz_sea_config_bak_0629 | 业务表；11 列 | 公海管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| biz_sea_config_region | 业务表；4 列 | 公海管理 | 未定义（软删+回收站） | 是 |
| biz_sea_config_scope | 业务表；6 列 | 公海管理 | 未定义（软删+回收站） | 是 |
| biz_sea_pool | 业务表；14 列 | 公海管理 | 未定义（软删+回收站） | 是 |
| biz_sea_pool_bak_0624 | 业务表；11 列 | 公海管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| biz_sea_pool_bak_poolid_0721 | 业务表；11 列 | 公海管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| biz_task | 业务表；16 列 | 待办任务 | 未定义（软删+回收站） | 是 |
| biz_upload_session | 业务表；15 列 | 文件管理 | 未定义（软删+回收站） | 是 |
| perm_scope_field | 其他；5 列 | 跨模块/全局 | 未定义（软删+回收站） | 是 |
| perm_scope_org | 其他；6 列 | 跨模块/全局 | 未定义（软删+回收站） | 是 |
| perm_scope_shadow_diff | 其他；10 列 | 跨模块/全局 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| role_perm_scope | 其他；11 列 | 跨模块/全局 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_action | 系统/权限表；9 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_audit_log | 系统/权限表；7 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_config | 系统/权限表；5 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_dept | 系统/权限表；12 列 | 系统管理 | 未定义（软删+回收站） | 是 |
| sys_dict_data | 系统/权限表；8 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_dict_type | 系统/权限表；9 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_employment | 系统/权限表；8 列 | 系统管理 | 未定义（软删+回收站） | 是 |
| sys_group | 系统/权限表；8 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_legal_entity | 系统/权限表；10 列 | 系统管理 | 未定义（软删+回收站） | 是 |
| sys_log | 系统/权限表；10 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_menu | 系统/权限表；12 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_org_admin | 系统/权限表；4 列 | 系统管理 | 未定义（软删+回收站） | 是 |
| sys_org_closure | 系统/权限表；3 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_perm_epoch | 系统/权限表；2 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_perm_grant | 系统/权限表；13 列 | 系统管理 | 未定义（软删+回收站） | 是 |
| sys_permission_meta | 系统/权限表；14 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_permission_rule | 系统/权限表；14 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_position | 系统/权限表；10 列 | 系统管理 | 未定义（软删+回收站） | 是 |
| sys_position_role | 系统/权限表；2 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_position_rule | 系统/权限表；3 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_resource | 系统/权限表；12 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_role | 系统/权限表；11 列 | 系统管理 | 未定义（软删+回收站） | 是 |
| sys_role_bak_20260808 | 系统/权限表；11 列 | 系统管理 | 未定义（软删+回收站） | 是 |
| sys_role_menu | 系统/权限表；3 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_role_org | 系统/权限表；4 列 | 系统管理 | 未定义（软删+回收站） | 是 |
| sys_role_org_bak_20260808 | 系统/权限表；4 列 | 系统管理 | 未定义（软删+回收站） | 是 |
| sys_role_rule | 系统/权限表；3 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_rule_version | 系统/权限表；8 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_scope_type | 系统/权限表；4 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_token_blacklist | 系统/权限表；5 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_user | 系统/权限表；28 列 | 系统管理 | 未定义（软删+回收站） | 是 |
| sys_user_archive | 系统/权限表；18 列 | 系统管理 | 未定义（软删+回收站） | 是 |
| sys_user_bak_wll_0721 | 系统/权限表；15 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_user_column_pref | 系统/权限表；6 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_user_org | 系统/权限表；4 列 | 系统管理 | 未定义（软删+回收站） | 是 |
| sys_user_position | 系统/权限表；5 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |
| sys_user_role | 系统/权限表；4 列 | 系统管理 | 未定义（软删+回收站） | 按表/白名单（需复核） |

### 6.2 字段字典

| 表 | 字段 | 类型 | 可空 | 默认 | 枚举/约束 | 校验 | 说明 |
|---|---|---|---|---|---|---|---|
| biz_customer | id | Long | 否 | — | — | — |  |
| biz_customer | customer_code | String | 否 | — | COLLATE utf8mb4_general_ci NOT NULL COMMENT '客户编号(C001)' | — |  |
| biz_customer | customer_name | String | 否 | — | COLLATE utf8mb4_general_ci NOT NULL COMMENT '订货客户全称' | — |  |
| biz_customer | name_norm | String | 否 | 0 | NULL COMMENT '归一化客户名（NFKC/空格折叠/小写/括号统一）',   ADD COLUMN `dup_exempt` TI… | — | 【2026-11-17 客户名称唯一】归一化名称（NFKC/空格折叠/大小写/中文括号）；用于唯一索… |
| biz_customer | dup_exempt | Integer | 未标注 | — | — | — | 1=历史同名豁免（祖父条款）：保留不参与活跃唯一索引；新建/改名一律 0 |
| biz_customer | deleted_at | LocalDateTime | 未标注 | — | — | — | 注销审计字段（客户表原先只有 deleted 标志，2026-11-17 补齐） |
| biz_customer | deleted_by | Long | 未标注 | — | — | — |  |
| biz_customer | deleted_reason | String | 未标注 | — | — | — |  |
| biz_customer | delete_source | String | 未标注 | — | — | — |  |
| biz_customer | alias | String | 未标注 | — | NULL     COMMENT '别名/简称/曾用名(搜索命中,查重提示口径同主名)' | — | 【议题五.1 裁决】别名/简称/曾用名(搜索命中) |
| biz_customer | invoice_name | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '开票名称' | — |  |
| biz_customer | industry | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '行业' | — |  |
| biz_customer | dev_type | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '开发类型(成熟/成熟创新/突破)' | — |  |
| biz_customer | group_name | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '所属集团' | — |  |
| biz_customer | group_id | Long | 是 | NULL | — | — | 集团ID外键（废弃：08-02迁移加列但从未回填，全表NULL；集团名直接存 group_name） |
| biz_customer | branch_company | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '所属分公司' | — |  |
| biz_customer | legal_entity_id | Long | 是 | NULL | — | — | 法人公司ID外键（废弃：从未回填；分公司名直接存 branch_company） |
| biz_customer | unit_name | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '所属单位' | — |  |
| biz_customer | capacity | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '产能(万吨)' | — |  |
| biz_customer | province | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '省' | — |  |
| biz_customer | city | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '市' | — |  |
| biz_customer | district | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '区/县' | — |  |
| biz_customer | address | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '厂址' | — |  |
| biz_customer | has_terminal | Integer | 未标注 | '0' | DEFAULT '0' COMMENT '是否终端 0否 1是' | — |  |
| biz_customer | register_date | LocalDate | 是 | NULL | DEFAULT NULL COMMENT '注册日' | — |  |
| biz_customer | last_invoice_date | LocalDate | 是 | NULL | DEFAULT NULL COMMENT '最近开票日' | — |  |
| biz_customer | expire_date | LocalDate | 是 | NULL | DEFAULT NULL COMMENT '到期日(360天)' | — |  |
| biz_customer | adjust_date | LocalDate | 是 | NULL | DEFAULT NULL COMMENT '调整日(180天)' | — | 【2026-10-18→2026-11-02 语义改造C】捞取到期日=捞取日+180,仅捞取客户有值… |
| biz_customer | transfer_date | LocalDate | 是 | NULL | DEFAULT NULL COMMENT '转移日' | — |  |
| biz_customer | claim_date | LocalDate | 未标注 | — | NULL COMMENT '捞取日期(最近一次公海捞取成功日,从未捞取为NULL,多次捞取取最近)' AFTER `transfer_dat… | — | 【2026-11-02 裁决B】捞取日期=最近一次公海捞取成功日;从未捞取为NULL,多次捞取取最近… |
| biz_customer | approved_extend_days | Integer | 否 | 0 | NOT NULL DEFAULT 0     COMMENT '累计已审批延期天数(只增不减 | — | 【议题一裁决 2026-09-19】累计已审批延期天数(只增不减);expireDate=开票推导+… |
| biz_customer | owner_id | Long | 是 | NULL | DEFAULT NULL COMMENT '第一负责人ID' | — |  |
| biz_customer | manager_id | Long | 是 | NULL | DEFAULT NULL COMMENT '管理上级ID' | — |  |
| biz_customer | office_id | Long | 是 | NULL | DEFAULT NULL COMMENT '所属办事处ID' | — |  |
| biz_customer | region_id | Long | 是 | NULL | DEFAULT NULL COMMENT '所属大区ID(dept_type=2)' | — |  |
| biz_customer | dept_id | Long | 是 | NULL | DEFAULT NULL COMMENT '所属部门(任意层级)' | — |  |
| biz_customer | dept_name | String | 未标注 | — | — | — | 所属部门名（列表展示用，非表字段） |
| biz_customer | remark | String | 未标注 | — | COLLATE utf8mb4_general_ci COMMENT '备注' | — |  |
| biz_customer | status | String | 未标注 | 'normal' | COLLATE utf8mb4_general_ci DEFAULT 'normal' COMMENT '状态: normal/warnin… | — |  |
| biz_customer | protection_status | String | 未标注 | 'active' | COLLATE utf8mb4_general_ci DEFAULT 'active' COMMENT '保护状态: active/expi… | — |  |
| biz_customer | created_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| biz_customer | updated_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| biz_customer | deleted | Integer | 未标注 | '0' | — | — |  |
| biz_customer | owner_name | String | 未标注 | — | — | — |  |
| biz_customer | manager_name | String | 未标注 | — | — | — |  |
| biz_customer | office_name | String | 未标注 | — | — | — |  |
| biz_customer | region_name | String | 未标注 | — | — | — |  |
| biz_customer_event | id | Long | 否 | — | — | — | 客户生命线事件(2026-11-02 裁决D: "客户日期需要记录追踪,后期能看到完整生命线")。 … |
| biz_customer_event | customer_id | Long | 否 | — | NOT NULL COMMENT '客户' | — |  |
| biz_customer_event | event_type | String | 否 | — | NOT NULL COMMENT '事件类型' | — |  |
| biz_customer_event | event_date | LocalDate | 否 | — | NOT NULL COMMENT '业务日期' | — |  |
| biz_customer_event | detail | String | 未标注 | — | NULL COMMENT '事件说明' | — |  |
| biz_customer_event | old_value | String | 未标注 | — | NULL COMMENT '变更前值' | — |  |
| biz_customer_event | new_value | String | 未标注 | — | NULL COMMENT '变更后值' | — |  |
| biz_customer_event | created_by | Long | 未标注 | — | NULL COMMENT '操作人(系统自动事件为NULL)' | — |  |
| biz_customer_event | created_at | LocalDateTime | 否 | CURRENT_TIMESTAMP | — | — |  |
| biz_customer_event | created_by_name | String | 未标注 | — | — | — |  |
| biz_customer_stage_amount | id | Long | 否 | — | — | — | 【裁决 2026-10-10】开票回款阶段总额(半年/全年录入制): 一客户一周期一行, 阶段内开票… |
| biz_customer_stage_amount | customer_id | Long | 否 | — | — | — |  |
| biz_customer_stage_amount | period_year | Integer | 否 | — | NOT NULL COMMENT '周期年份, 如 2026' | — |  |
| biz_customer_stage_amount | period_type | String | 否 | — | NOT NULL COMMENT '周期类型: H1=上半年 H2=下半年 FY=全年' | — | H1=上半年 H2=下半年 FY=全年(与上半年/下半年独立录入, 汇总值可能不相等, 判定全年行有… |
| biz_customer_stage_amount | invoice_amount | BigDecimal | 否 | '0.00' | NOT NULL DEFAULT '0.00' COMMENT '阶段内开票额(万元)' | — |  |
| biz_customer_stage_amount | payment_amount | BigDecimal | 否 | '0.00' | NOT NULL DEFAULT '0.00' COMMENT '阶段性回款额(万元)' | — |  |
| biz_customer_stage_amount | created_by | Long | 是 | NULL | — | — |  |
| biz_customer_stage_amount | updated_by | Long | 是 | NULL | — | — |  |
| biz_customer_stage_amount | created_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| biz_customer_stage_amount | updated_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| biz_customer_stage_amount | deleted | Integer | 未标注 | '0' | — | — |  |
| biz_customer_stage_amount | period_label | String | 未标注 | — | — | — | 展示用派生字段(如"2026年上半年"), 由 Service 填充, 不落库 |
| biz_customer_stage_amount | updated_by_name | String | 未标注 | — | — | — | 更新人姓名(展示用), 由 Service 填充 |
| biz_customer_indicator | id | Long | 否 | — | — | — |  |
| biz_customer_indicator | customer_id | Long | 否 | — | — | — |  |
| biz_customer_indicator | relationship_score | Integer | 未标注 | '0' | — | — |  |
| biz_customer_indicator | indicator_02 | Integer | 未标注 | '0' | — | — |  |
| biz_customer_indicator | indicator_03 | Integer | 未标注 | '0' | — | — |  |
| biz_customer_indicator | indicator_04 | Integer | 未标注 | '0' | — | — |  |
| biz_customer_indicator | indicator_05 | Integer | 未标注 | '0' | — | — |  |
| biz_customer_indicator | indicator_06 | Integer | 未标注 | '0' | — | — |  |
| biz_customer_indicator | is_core | Integer | 未标注 | '0' | — | — |  |
| biz_customer_indicator | core_type | String | 否 | — | NOT NULL DEFAULT '' COMMENT 'core=真核心 quasi=争核心 空=非核心(2026-10-10 纯金额判定… | — | 【裁决 2026-10-10】核心三态: core=真核心(年度开票回款双>=100万) quasi… |
| biz_customer_indicator | updated_by | Long | 是 | NULL | — | — |  |
| biz_customer_indicator | created_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| biz_customer_indicator | updated_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| biz_approval | id | Long | 否 | — | — | — |  |
| biz_approval | approval_code | String | 否 | — | COLLATE utf8mb4_general_ci NOT NULL COMMENT '审批编号(P2024-001)' | — |  |
| biz_approval | approval_type | String | 否 | — | COLLATE utf8mb4_general_ci NOT NULL COMMENT '类型: claim/transfer/extend… | — |  |
| biz_approval | applicant_id | Long | 否 | — | NOT NULL COMMENT '申请人ID' | — |  |
| biz_approval | customer_id | Long | 是 | NULL | DEFAULT NULL COMMENT '关联客户ID' | — |  |
| biz_approval | current_node | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '当前审批节点' | — |  |
| biz_approval | action_after_approve | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '通过后动作描述' | — |  |
| biz_approval | extra_data | String | 是 | NULL | DEFAULT NULL COMMENT '扩展数据' | — |  |
| biz_approval | status | String | 未标注 | 'pending' | COLLATE utf8mb4_general_ci DEFAULT 'pending' COMMENT '状态: pending/revi… | — |  |
| biz_approval | created_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| biz_approval | updated_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| biz_approval | applicant_name | String | 未标注 | — | — | — |  |
| biz_approval | customer_name | String | 未标注 | — | — | — |  |
| biz_approval | current_approver | Boolean | 未标注 | — | — | — | 【11-08 修复清单9】当前节点(状态=pending)审批人==登录用户; 列表与详情均填充, … |
| biz_approval_node | id | Long | 否 | — | — | — |  |
| biz_approval_node | approval_id | Long | 否 | — | — | — |  |
| biz_approval_node | approver_id | Long | 否 | — | NOT NULL COMMENT '审批人ID' | — |  |
| biz_approval_node | node_order | Integer | 是 | NULL | DEFAULT NULL COMMENT '节点顺序' | — |  |
| biz_approval_node | action | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '操作: approve/reject' | — |  |
| biz_approval_node | comment | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '审批意见' | — |  |
| biz_approval_node | operated_at | LocalDateTime | 是 | NULL | DEFAULT NULL COMMENT '操作时间' | — |  |
| biz_approval_node | config_id | Long | 是 | NULL | — | — |  |
| biz_approval_node | sign_mode | String | 是 | NULL | — | — |  |
| biz_approval_node | status | String | 未标注 | 'pending' | COLLATE utf8mb4_general_ci DEFAULT 'pending' COMMENT '状态' | — |  |
| biz_approval_node | approver_name | String | 未标注 | — | — | — |  |
| biz_approval_node | approver_invalid | Boolean | 未标注 | — | — | — | 【PR-03 2026-09-19】审批人已停用/删除(在途卡单可见性):pending/waiti… |
| biz_sea_pool | id | Long | 否 | — | — | — |  |
| biz_sea_pool | customer_id | Long | 否 | — | NOT NULL COMMENT '客户ID' | — |  |
| biz_sea_pool | pool_id | Long | 是 | NULL | — | — |  |
| biz_sea_pool | original_owner_id | Long | 是 | NULL | DEFAULT NULL COMMENT '原负责人ID' | — |  |
| biz_sea_pool | enter_reason | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '进入原因: protection_expi… | — |  |
| biz_sea_pool | enter_date | LocalDateTime | 是 | NULL | DEFAULT NULL COMMENT '进入时间' | — |  |
| biz_sea_pool | claim_user_id | Long | 是 | NULL | DEFAULT NULL COMMENT '捞取人ID' | — |  |
| biz_sea_pool | claim_date | LocalDateTime | 是 | NULL | DEFAULT NULL COMMENT '捞取时间' | — |  |
| biz_sea_pool | status | String | 未标注 | 'available' | COLLATE utf8mb4_general_ci DEFAULT 'available' COMMENT '状态: available/… | — |  |
| biz_sea_pool | created_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| biz_sea_pool | updated_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| biz_sea_pool | customer_name | String | 未标注 | — | — | — |  |
| biz_sea_pool | customer_code | String | 未标注 | — | — | — |  |
| biz_sea_pool | industry | String | 未标注 | — | — | — |  |
| biz_sea_pool | original_owner_name | String | 未标注 | — | — | — |  |
| biz_sea_pool | region | String | 未标注 | — | — | — |  |
| biz_sea_pool | can_edit | Boolean | 未标注 | — | — | — | 【2026-08-10 池级权限】当前用户对该池的操作权限(前端按钮用) |
| biz_sea_pool | can_delete | Boolean | 未标注 | — | — | — |  |
| biz_sea_pool | can_claim | Boolean | 未标注 | — | — | — |  |
| biz_file | id | Long | 否 | — | — | — |  |
| biz_file | folder_id | Long | 是 | NULL | DEFAULT NULL COMMENT '所属目录ID' | — |  |
| biz_file | file_name | String | 否 | — | COLLATE utf8mb4_general_ci NOT NULL COMMENT '文件名' | — |  |
| biz_file | file_size | Long | 是 | NULL | DEFAULT NULL COMMENT '文件大小(字节)' | — |  |
| biz_file | file_type | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '文件类型' | — |  |
| biz_file | oss_key | String | 否 | — | COLLATE utf8mb4_general_ci NOT NULL COMMENT 'OSS对象Key' | — |  |
| biz_file | oss_url | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT 'OSS访问URL' | — |  |
| biz_file | file_scope | String | 未标注 | 'private' | COLLATE utf8mb4_general_ci DEFAULT 'private' COMMENT '范围: public/priva… | — |  |
| biz_file | uploader_id | Long | 否 | — | NOT NULL COMMENT '上传者ID' | — |  |
| biz_file | org_id | Long | 未标注 | — | NULL COMMENT '归属组织快照(上传人当时组织节点)', ADD KEY idx_org (org_id) | — | 归属组织快照(上传时上传人组织节点, 转岗不漂移) |
| biz_file | created_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| biz_file | updated_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| biz_file | version | Integer | 否 | '1' | NOT NULL DEFAULT '1' COMMENT 'ç‰ˆæœ¬å·,è¦†ç›–æ›¿æ¢+1' | — |  |
| biz_file | replace_by | Long | 是 | NULL | DEFAULT NULL COMMENT 'æœ€è¿‘æ›¿æ¢äºº' | — |  |
| biz_file | replaced_at | LocalDateTime | 是 | NULL | DEFAULT NULL COMMENT 'æœ€è¿‘æ›¿æ¢æ—¶é—´' | — |  |
| biz_file | deleted | Integer | 未标注 | '0' | — | — |  |
| biz_file | deleted_at | java.time.LocalDateTime | 未标注 | — | NULL COMMENT ''进回收站时间'' AFTER deleted',   ' | — | 【V2026.11.14.1 我的回收站】删除人/删除时间(存量行 NULL=删除人未知, 仅 ad… |
| biz_file | deleted_by | Long | 未标注 | — | NULL COMMENT ''删除人(我的回收站归属口径)'' AFTER deleted_at',   ' | — |  |
| biz_file | md5 | String | 未标注 | — | — | — | 【2026-11-17 阶段三】秒传/完整性校验 + 删除审计 |
| biz_file | deleted_reason | String | 未标注 | — | — | — |  |
| biz_file | delete_source | String | 未标注 | — | — | — |  |
| biz_file | uploader_name | String | 未标注 | — | — | — |  |
| biz_file | perms | java.util.List<String> | 未标注 | — | — | — | 【T2 2026-11-12】行级按钮视图动作集(细词, permsForFiles 与 check… |
| biz_file_grant | id | Long | 否 | — | — | — | 【2026-11-17 阶段二】文件统一授权行。 与 V2026.11.17.1 的 biz_fil… |
| biz_file_grant | tenant_id | Long | 否 | 1 | — | — |  |
| biz_file_grant | subject_type | String | 否 | — | NOT NULL COMMENT 'ROLE/POSITION/USER' | — | ROLE/POSITION/USER |
| biz_file_grant | subject_id | Long | 否 | — | — | — |  |
| biz_file_grant | object_type | String | 否 | — | NOT NULL COMMENT 'SPACE/FOLDER/FILE' | — | SPACE/FOLDER/FILE |
| biz_file_grant | object_id | Long | 未标注 | — | — | — |  |
| biz_file_grant | space_type | String | 未标注 | — | — | — | SPACE 空间类型 public/private/incentive/fabushi；NULL=任… |
| biz_file_grant | action | String | 否 | — | — | — |  |
| biz_file_grant | effect | String | 否 | 'ALLOW' | — | — | ALLOW/DENY |
| biz_file_grant | inherit | Integer | 否 | 1 | — | — |  |
| biz_file_grant | scope_org_id | Long | 未标注 | — | — | — |  |
| biz_file_grant | scope_level | String | 未标注 | — | — | — | RELATIVE 档位 self/dept/office/region（相对当前查看人的数据范围，非… |
| biz_file_grant | scope_mode | String | 未标注 | — | — | — | ANY/RELATIVE/EXACT/SUBTREE；legacy 迁移行=ANY/RELATIVE… |
| biz_file_grant | expire_at | LocalDateTime | 未标注 | — | — | — |  |
| biz_file_grant | created_by | Long | 未标注 | — | — | — |  |
| biz_file_grant | created_at | LocalDateTime | 否 | CURRENT_TIMESTAMP | — | — |  |
| biz_file_grant | legacy_ref | String | 未标注 | — | — | — | 旧表迁移来源 ftd:<旧id>:<动作>，双写 upsert 幂等键；手工行为 NULL |
| biz_file_grant | source | String | 未标注 | — | — | — | manual/legacy/dual_write/migration |
| biz_incentive_record | id | Long | 否 | — | — | — |  |
| biz_incentive_record | user_id | Long | 否 | — | NOT NULL COMMENT '用户ID' | — |  |
| biz_incentive_record | category_id | Long | 否 | — | NOT NULL COMMENT '分类ID' | — |  |
| biz_incentive_record | customer_id | Long | 是 | NULL | — | — |  |
| biz_incentive_record | period | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '周期(如2026上半年)' | — |  |
| biz_incentive_record | industry | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '行业(取字典 industry)' | — |  |
| biz_incentive_record | related_products | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '相关产品(多行文本)' | — |  |
| biz_incentive_record | specific_product | String | 是 | NULL | — | — |  |
| biz_incentive_record | file_id | String | 是 | NULL | — | — |  |
| biz_incentive_record | pre_install_question | String | 未标注 | — | COLLATE utf8mb4_general_ci COMMENT '安装前问题' | — |  |
| biz_incentive_record | file_pre_id | String | 是 | NULL | — | — |  |
| biz_incentive_record | file_mid_id | String | 是 | NULL | — | — |  |
| biz_incentive_record | file_post_id | String | 是 | NULL | — | — |  |
| biz_incentive_record | file_track_id | String | 是 | NULL | — | — |  |
| biz_incentive_record | remark | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '备注' | — |  |
| biz_incentive_record | score | Integer | 未标注 | '0' | DEFAULT '0' COMMENT '得分' | — |  |
| biz_incentive_record | shared | Integer | 未标注 | '0' | — | — |  |
| biz_incentive_record | status | String | 未标注 | 'uploaded' | COLLATE utf8mb4_general_ci DEFAULT 'uploaded' COMMENT '状态' | — |  |
| biz_incentive_record | created_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| biz_incentive_record | updated_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| biz_incentive_record | updated_by | Long | 是 | NULL | DEFAULT NULL COMMENT '最后修改人ID' AFTER `shared` | — |  |
| biz_incentive_record | deleted | Integer | 否 | 0, | — | — | 【2026-11-17 阶段三】统一回收站：软删标志 + 审计字段 |
| biz_incentive_record | deleted_at | LocalDateTime | 未标注 | — | — | — |  |
| biz_incentive_record | deleted_by | Long | 未标注 | — | — | — |  |
| biz_incentive_record | deleted_reason | String | 未标注 | — | — | — |  |
| biz_incentive_record | user_name | String | 未标注 | — | — | — |  |
| biz_incentive_record | updated_by_name | String | 未标注 | — | — | — |  |
| biz_incentive_record | category_name | String | 未标注 | — | — | — |  |
| biz_incentive_record | file_name | String | 未标注 | — | — | — |  |
| biz_incentive_record | customer_name | String | 未标注 | — | — | — |  |
| biz_incentive_record | file_pre_name | String | 未标注 | — | — | — |  |
| biz_incentive_record | file_mid_name | String | 未标注 | — | — | — |  |
| biz_incentive_record | file_post_name | String | 未标注 | — | — | — |  |
| biz_incentive_record | file_track_name | String | 未标注 | — | — | — |  |
| biz_incentive_record | last_invoice_date | java.time.LocalDate | 未标注 | — | — | — |  |
| biz_incentive_record | overdue_days | Long | 未标注 | — | — | — |  |
| biz_incentive_record | unread | Boolean | 未标注 | — | — | — |  |
| biz_incentive_record | file_access | Map<Long, FileRowAccess> | 未标注 | — | — | — | 【P4.1 2026-11-27】文件行级访问信息（withFilePerms=true 时回填；k… |
| biz_reminder | id | Long | 否 | — | — | — |  |
| biz_reminder | customer_id | Long | 否 | — | — | — |  |
| biz_reminder | reminder_type | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '类型: invoice_overdue/e… | — |  |
| biz_reminder | owner_id | Long | 是 | NULL | DEFAULT NULL COMMENT '负责人ID' | — |  |
| biz_reminder | office_id | Long | 是 | NULL | DEFAULT NULL COMMENT '办事处ID' | — |  |
| biz_reminder | overdue_days | Integer | 是 | NULL | DEFAULT NULL COMMENT '已超天数' | — |  |
| biz_reminder | status | String | 未标注 | 'pending' | COLLATE utf8mb4_general_ci DEFAULT 'pending' COMMENT '状态: pending/proc… | — |  |
| biz_reminder | processed_at | LocalDateTime | 是 | NULL | — | — |  |
| biz_reminder | created_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| biz_reminder | updated_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| biz_reminder | deleted | Integer | 否 | 0, | — | — | 【2026-11-17 阶段三】统一回收站：软删 + 审计 |
| biz_reminder | deleted_at | LocalDateTime | 未标注 | — | — | — |  |
| biz_reminder | deleted_by | Long | 未标注 | — | — | — |  |
| biz_reminder | deleted_reason | String | 未标注 | — | — | — |  |
| biz_reminder | customer_name | String | 未标注 | — | — | — |  |
| biz_reminder | owner_name | String | 未标注 | — | — | — |  |
| biz_reminder | office_name | String | 未标注 | — | — | — |  |
| biz_reminder | last_invoice_date | java.time.LocalDate | 未标注 | — | — | — |  |
| biz_task | id | Long | 否 | — | — | — | 【PR-10 2026-09-19】任务实体:跟进记录衔接的待办事项。 口径:提醒已读 ≠ 任务完成… |
| biz_task | customer_id | Long | 未标注 | — | NULL COMMENT '关联客户(可空=通用任务)' | — |  |
| biz_task | title | String | 否 | — | NOT NULL COMMENT '任务标题(如"提交选型方案")' | — |  |
| biz_task | detail | String | 未标注 | — | NULL COMMENT '完成条件/详细说明' | — |  |
| biz_task | assignee_id | Long | 否 | — | NOT NULL COMMENT '责任人' | — |  |
| biz_task | due_date | LocalDate | 未标注 | — | NULL COMMENT '计划完成时间' | — |  |
| biz_task | status | String | 否 | 'pending' | NOT NULL DEFAULT 'pending' COMMENT 'pending/in_progress/completed/canc… | — |  |
| biz_task | completed_at | LocalDateTime | 未标注 | — | NULL COMMENT '完成时间' | — |  |
| biz_task | completion_note | String | 未标注 | — | NULL COMMENT '完成结果(必须记录,不是简单勾掉)' | — |  |
| biz_task | source_log_id | Long | 未标注 | — | NULL COMMENT '来源跟进日志ID(点回去看上下文)' | — |  |
| biz_task | created_by | Long | 否 | — | NOT NULL COMMENT '创建人' | — |  |
| biz_task | created_at | LocalDateTime | 否 | CURRENT_TIMESTAMP | — | — |  |
| biz_task | updated_at | LocalDateTime | 否 | CURRENT_TIMESTAMP | — | — |  |
| biz_task | deleted | Integer | 否 | 0 | — | — |  |
| biz_task | deleted_at | LocalDateTime | 未标注 | — | — | — | 【2026-11-17 阶段三】统一回收站审计字段 |
| biz_task | deleted_by | Long | 未标注 | — | — | — |  |
| biz_task | deleted_reason | String | 未标注 | — | — | — |  |
| biz_task | tenant_id | Long | 未标注 | — | NULL COMMENT '集团隔离' | — |  |
| biz_task | assignee_name | String | 未标注 | — | — | — |  |
| biz_task | customer_name | String | 未标注 | — | — | — |  |
| biz_task | overdue | Boolean | 未标注 | — | — | — |  |
| biz_score_entry | id | Long | 否 | — | — | — |  |
| biz_score_entry | period | String | 否 | — | — | — |  |
| biz_score_entry | item_id | Long | 否 | — | — | — |  |
| biz_score_entry | user_id | Long | 否 | — | — | — |  |
| biz_score_entry | score | Integer | 未标注 | '0' | — | — |  |
| biz_score_entry | scorer_id | Long | 是 | NULL | — | — |  |
| biz_score_entry | deleted | Integer | 未标注 | '0' | — | — |  |
| biz_score_entry | created_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| biz_score_entry | updated_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| sys_user | id | Long | 否 | — | — | — |  |
| sys_user | username | String | 否 | — | COLLATE utf8mb4_general_ci NOT NULL COMMENT '登录账号' | — |  |
| sys_user | password | String | 否 | — | COLLATE utf8mb4_general_ci NOT NULL COMMENT '密码(BCrypt)' | — |  |
| sys_user | real_name | String | 否 | — | COLLATE utf8mb4_general_ci NOT NULL COMMENT '真实姓名' | — |  |
| sys_user | phone | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '手机号' | — |  |
| sys_user | email | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '邮箱' | — |  |
| sys_user | wechat_openid | String | 未标注 | — | NULL COMMENT ''微信 openid（绑定后唯一）'' AFTER email',   ' | — |  |
| sys_user | wechat_unionid | String | 未标注 | — | NULL COMMENT ''微信 unionid（可选，绑定后唯一）'' AFTER wechat_openid',   ' | — |  |
| sys_user | avatar | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '头像URL' | — |  |
| sys_user | dept_id | Long | 是 | NULL | DEFAULT NULL COMMENT '所属部门ID' | — |  |
| sys_user | office_id | Long | 是 | NULL | DEFAULT NULL COMMENT '所属办事处ID' | — |  |
| sys_user | org_id | Long | 是 | NULL | — | — |  |
| sys_user | manager_id | Long | 是 | NULL | DEFAULT NULL COMMENT 'ç›´æŽ¥ä¸Šçº§' | — | 直接上级（team 数据范围按 manager_id 反向递归）。 updateStrategy=A… |
| sys_user | data_scope_override | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '用户级数据范围覆盖(空=跟随角色；取值见 … | — | 用户级数据范围覆盖（空/NULL=跟随角色默认；取值见 DataScopeType.code） up… |
| sys_user | leave_status | String | 是 | NULL | — | — | 离职状态（DB 列 varchar(20) 存中文标签如「离职」，工程门禁 G23 发现实体 Int… |
| sys_user | leave_date | LocalDate | 是 | NULL | — | — |  |
| sys_user | leave_reason | String | 是 | NULL | — | — |  |
| sys_user | pwd_changed_at | LocalDateTime | 是 | NULL | DEFAULT NULL COMMENT ''改密时刻：早于该时刻签发的 token 一律失效（DB 级 token 撤销依据，不依赖 Re… | — | 【2026-08-14 安全 P0】改密时刻：DB 级 token 撤销依据（早于该时刻签发的 to… |
| sys_user | perm_version | Integer | 否 | 0 | NOT NULL DEFAULT 0 COMMENT ''权限版本号：任一权限变更 +1；缓存命中时与 DB 比对，防 evict 漏网残留… | — | 【2026-08-14 缓存自愈】权限版本号：任一权限变更 +1；缓存命中时与 DB 比对，防 ev… |
| sys_user | pwd_reset_required | Integer | 否 | 0 | NOT NULL DEFAULT 0 COMMENT ''首次登录强制改密标记（1=需改密；配合随机初始口令消除硬编码 123456）'' … | — | 【2026-08-14 安全 P0】首次登录强制改密标记（1=需改密；配合随机初始口令消除硬编码默认… |
| sys_user | storage_quota | Long | 未标注 | '10737418240' | DEFAULT '10737418240' COMMENT '私人存储空间配额(字节,默认10GB)' | — |  |
| sys_user | storage_used | Long | 未标注 | '0' | DEFAULT '0' COMMENT '已用存储空间(字节)' | — |  |
| sys_user | status | Integer | 未标注 | '1' | DEFAULT '1' COMMENT '状态 0禁用 1正常' | — |  |
| sys_user | created_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| sys_user | updated_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| sys_user | deleted | Integer | 未标注 | '0' | — | — |  |
| sys_user | dept_name | String | 未标注 | — | — | — |  |
| sys_user | office_name | String | 未标注 | — | — | — |  |
| sys_user | role_name | String | 未标注 | — | — | — |  |
| sys_user | role_id | Long | 未标注 | — | — | — |  |
| sys_user | manager_name | String | 未标注 | — | — | — |  |
| sys_user | org_ids | List<Long> | 未标注 | — | — | — | 【2026-08-08 用户级 custom 授权】自定义数据范围时勾选的组织ID（瞬态，不入库） |
| sys_user | role_ids | List<Long> | 未标注 | — | — | — | 【WP1.1 2026-11-13 多角色并集】角色ID列表（瞬态，不入库）；空时回退单值 role… |
| sys_role | id | Long | 否 | — | — | — |  |
| sys_role | role_name | String | 否 | — | COLLATE utf8mb4_general_ci NOT NULL COMMENT '角色名称' | — |  |
| sys_role | role_code | String | 否 | — | COLLATE utf8mb4_general_ci NOT NULL COMMENT '角色编码' | — |  |
| sys_role | description | String | 是 | NULL | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '描述' | — |  |
| sys_role | data_scope | String | 未标注 | 'self' | COLLATE utf8mb4_general_ci DEFAULT 'self' COMMENT '数据范围 all全部 dept_and… | — |  |
| sys_role | org_id | Long | 是 | NULL | — | — |  |
| sys_role | group_id | Long | 否 | '1' | NOT NULL DEFAULT '1' COMMENT '集团ID' | — | 集团归属ID(默认1=主集团;列表按集团边界过滤) |
| sys_role | sort_order | Integer | 未标注 | '0' | — | — |  |
| sys_role | status | Integer | 未标注 | '1' | — | — |  |
| sys_role | created_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| sys_role | updated_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| sys_role | menu_ids | java.util.List<Long> | 未标注 | — | — | — |  |
| sys_role | org_ids | java.util.List<Long> | 未标注 | — | — | — | custom 类型时选中的组织ID列表 |
| biz_fabushi_book | id | Long | 否 | — | — | — | 法布施书目(一期 2026-11-15): 类别=字典 fabushi_category; 人人可提… |
| biz_fabushi_book | category_code | String | 否 | — | NOT NULL COMMENT '类别(字典 fabushi_category.value)' | — |  |
| biz_fabushi_book | title | String | 否 | — | NOT NULL COMMENT '书名' | — |  |
| biz_fabushi_book | author | String | 是 | NULL | DEFAULT NULL COMMENT '作者' | — |  |
| biz_fabushi_book | publisher | String | 是 | NULL | DEFAULT NULL COMMENT '出版社/版本来源' | — |  |
| biz_fabushi_book | edition_type | String | 是 | NULL | DEFAULT NULL COMMENT '版本类型(字典 fabushi_edition_type.value)' | — |  |
| biz_fabushi_book | pages | Integer | 是 | NULL | DEFAULT NULL COMMENT '页数' | — |  |
| biz_fabushi_book | pdf_file_id | Long | 是 | NULL | DEFAULT NULL COMMENT '电子书PDF文件id(空=未挂载)' | — |  |
| biz_fabushi_book | layout_type | String | 否 | 'scan' | NOT NULL DEFAULT 'scan' COMMENT '版式标记 text=文本版 scan=影印版' AFTER `pdf_fi… | — | 【D19 切片 7】版式标记：text=文本版（默认偏重排）/ scan=影印版（默认原样增强）。 |
| biz_fabushi_book | status | String | 否 | 'pending' | NOT NULL DEFAULT 'pending' COMMENT 'pending待审核/approved通过/rejected驳回/d… | — |  |
| biz_fabushi_book | reject_reason | String | 是 | NULL | DEFAULT NULL COMMENT '驳回原因' | — |  |
| biz_fabushi_book | created_by | Long | 否 | — | NOT NULL COMMENT '提交人' | — |  |
| biz_fabushi_book | approved_by | Long | 是 | NULL | DEFAULT NULL COMMENT '审核人' | — |  |
| biz_fabushi_book | approved_at | LocalDateTime | 是 | NULL | — | — |  |
| biz_fabushi_book | deleted | Integer | 否 | '0' | — | — |  |
| biz_fabushi_book | created_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| biz_fabushi_book | updated_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| biz_fabushi_book | submitter_name | String | 未标注 | — | — | — |  |
| biz_fabushi_book | category_name | String | 未标注 | — | — | — |  |
| biz_fabushi_book | post_count | Long | 未标注 | — | — | — |  |
| biz_fabushi_book | member_count | Long | 未标注 | — | — | — | 【P2 2026-11-23】该书参与人数（已发布内容的去重作者数），按书浏览左栏排序与「N 人」角… |
| biz_fabushi_book | heart_count | Long | 未标注 | — | — | — | 心得（=随施）条数。历史命名：小程序书目页（aigicrm-miniprogram/pages/fa… |
| biz_fabushi_book | recitation_count | Long | 未标注 | — | — | — | 诵读条数。历史命名，同 {@link #heartCount} 的成因：小程序按 recitatio… |
| biz_fabushi_book | songdu_count | Long | 未标注 | — | — | — | 【P1 2026-11-23】该书 D1 三类型内容条数，右栏「今日推荐书目」按原型展示 「诵读 N… |
| biz_fabushi_book | suishi_count | Long | 未标注 | — | — | — |  |
| biz_fabushi_book | zaidu_count | Long | 未标注 | — | — | — |  |
| biz_fabushi_book | zaidu_member_count | Long | 未标注 | — | — | — | 【P1 2026-11-23】正在「再读」本书的去重人数（原型文案「再读 N 人」按人计，不是条数）… |
| biz_fabushi_book | recitation_total | Long | 未标注 | — | — | — | 【P1 2026-11-23】该书全部内容的复诵总次数（他人对本书内容的复诵行数）。 |
| biz_fabushi_post | id | Long | 否 | — | — | — | 法布施统一内容(一期 2026-11-15; D1 2026-11-23 类型重构): 每日诵读so… |
| biz_fabushi_post | scope_type | String | 否 | — | NOT NULL COMMENT '内容类型: heart心得/recitation诵读/znl正能量' | — |  |
| biz_fabushi_post | book_id | Long | 是 | NULL | DEFAULT NULL COMMENT '关联书目(正能量可空)' | — |  |
| biz_fabushi_post | section_id | Long | 是 | NULL | DEFAULT NULL COMMENT '关联章节(诵读挂结构, 通读可空)' | — |  |
| biz_fabushi_post | user_id | Long | 否 | — | NOT NULL COMMENT '发布人' | — |  |
| biz_fabushi_post | title | String | 是 | NULL | DEFAULT NULL COMMENT '标题(正能量流可空)' | — |  |
| biz_fabushi_post | content | String | 未标注 | — | COMMENT '文字内容' | — |  |
| biz_fabushi_post | status | String | 否 | 'published' | NOT NULL DEFAULT 'published' COMMENT 'published已发布/offline已下架' | — |  |
| biz_fabushi_post | offline_by | Long | 是 | NULL | DEFAULT NULL COMMENT '下架操作人' | — |  |
| biz_fabushi_post | offline_at | LocalDateTime | 是 | NULL | — | — |  |
| biz_fabushi_post | offline_reason | String | 是 | NULL | DEFAULT NULL COMMENT '下架原因(留痕)' | — |  |
| biz_fabushi_post | deleted | Integer | 否 | '0' | — | — |  |
| biz_fabushi_post | created_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| biz_fabushi_post | updated_at | LocalDateTime | 未标注 | CURRENT_TIMESTAMP | — | — |  |
| biz_fabushi_post | user_name | String | 未标注 | — | — | — |  |
| biz_fabushi_post | book_title | String | 未标注 | — | — | — | 【P2 2026-11-23】关联书名。此前只声明未装配（恒 null，前端靠本地书目表兜底），fi… |
| biz_fabushi_post | section_title | String | 未标注 | — | — | — | 【P2 2026-11-23】关联章节标题（biz_fabushi_section.title），按… |
| biz_fabushi_post | like_count | Long | 未标注 | — | — | — |  |
| biz_fabushi_post | comment_count | Long | 未标注 | — | — | — |  |
| biz_fabushi_post | read_by_me | Boolean | 未标注 | — | — | — |  |
| biz_fabushi_post | liked_by_me | Boolean | 未标注 | — | — | — |  |
| biz_fabushi_post | is_new | Boolean | 未标注 | — | — | — | 【F1 2026-11-19 spec v2】"一月内上传显示 NEW"——30 天窗口, fill… |
| biz_fabushi_post | recitation_count | Long | 未标注 | — | — | — | 【D14 2026-11-23】复诵计数（biz_fabushi_recitation 行数, fi… |
| biz_fabushi_post | like_names | String | 未标注 | — | — | — | 【D21 2026-11-23】朋友圈式点赞人名单（前 8 位昵称+总数, fillInteract… |
| biz_fabushi_post | attachments | java.util.List<BizFabushiPostAttachment> | 未标注 | — | — | — | 【D21 2026-11-23】朋友圈式图片网格（pageData 批量组装, 仅 image 附件… |

> 以上 354 行为关键表字段；完整 1081 列见登记册「数据字典」，字段级状态见附录 E。

### 6.3 枚举与状态机

| 实体 | 字段 | 枚举（观测值） | 说明 |
|---|---|---|---|
| 客户 | biz_customer.status | expired / normal / sea / warning | 来自状态机与代码常量 |
| 公海池 | biz_sea_pool.status | available / claimed / pending_approval | 来自状态机与代码常量 |
| 审批单 | biz_approval.status | approved / rejected / reviewing | 来自状态机与代码常量 |
| 审批节点 | biz_approval_node.status | approved / pending / rejected | 来自状态机与代码常量 |
| 文件 | biz_file.deleted | 0 / 1 | 来自状态机与代码常量 |
| 激励记录 | biz_incentive_record.deleted | 0 / 1 | 来自状态机与代码常量 |
| 激励记录 | biz_incentive_record.shared | 0 / 1 | 来自状态机与代码常量 |
| 任务 | biz_task.status | cancelled / completed / pending / pending(转交) | 来自状态机与代码常量 |
| 法布施书目 | biz_fabushi_book.status | approved / disabled / pending / rejected | 来自状态机与代码常量 |
| 法布施内容 | biz_fabushi_post.status | offline / published | 来自状态机与代码常量 |
| 权限 | permEpoch | N / N+1 | 来自状态机与代码常量 |
| 用户 | sys_user.status | 0 / 1 | 来自状态机与代码常量 |
| 用户 | sys_user.pwd_changed_at | 新值 / 旧值 | 来自状态机与代码常量 |

| 实体 | from | to | 触发 | 守卫 | 副作用 |
|---|---|---|---|---|---|
| 客户 | normal | warning | 到期日进入30天窗口/每日任务 | protection_status=expiring | 生成临期提醒 |
| 客户 | warning | expired | 到期日<=今天/每日任务 | 有办事处池配置则入池 | protection_status=expired；池行available |
| 客户 | expired | sea | 释放/到期入池 | 池配置有效；无在途审批 | 池行available；客户status=sea |
| 公海池 | available | pending_approval | 捞取申请 | 池级claim权限；原子条件更新 | 写claim_date；提交claim审批 |
| 公海池 | pending_approval | claimed | 审批通过 | 审批人匹配；接收人有效/同集团 | owner=申请人；claim_date；180天；清零延期；移出池 |
| 公海池 | pending_approval | available | 驳回/超时解锁 | 超时=claim_date+lock.days；审批rejected | 释放锁；清除claim_date |
| 审批单 | reviewing | approved | 当前节点通过且无后续节点 | 节点审批人匹配；末节点 | 执行领域动作；写审计 |
| 审批单 | reviewing | rejected | 当前节点驳回 | 节点审批人匹配 | 作废同单其他pending节点；释放claim锁 |
| 审批节点 | pending | approved | 审批人通过 | 节点审批人匹配；条件更新 | 推进下一节点/执行动作 |
| 审批节点 | pending | rejected | 审批人驳回/同单驳回 | 节点审批人匹配/级联 | 作废其他pending/waiting节点 |
| 文件 | 0 | 1 | 删除 | file:delete+对象授权；未引用/允许解绑 | 软删；进回收站；审计；激励解绑重算 |
| 文件 | 1 | 0 | 恢复 | system:recycle:restore；原夹/上传人/配额校验 | 恢复行；清回收站台账；审计 |
| 激励记录 | 0 | 1 | 删除 | incentive:view+本人/admin/can_delete | 软删；清理已读；重算积分/排行缓存 |
| 激励记录 | 0 | 1 | 分享开关 | incentive:edit+本人/admin/can_edit | 可见性变化；排行/统计缓存 |
| 任务 | pending | completed | 完成 | task:manage；责任人/创建人 | 写完成时间/说明；审计 |
| 任务 | pending | cancelled | 取消 | task:manage；原因必填 | 写取消原因；审计 |
| 任务 | pending | pending(转交) | 转交 | task:manage；接收人可见 | 改assignee；审计 |
| 法布施书目 | pending | approved | 审核通过 | fabushi:book:manage | 状态覆盖；审计 |
| 法布施书目 | pending | rejected | 审核驳回 | fabushi:book:manage；原因必填 | 状态覆盖；审计 |
| 法布施书目 | approved | disabled | 停用 | fabushi:book:manage | 状态覆盖；入口隐藏 |
| 法布施内容 | published | offline | 下架 | fabushi:content:manage；原因必填 | 状态offline；审计；入口隐藏 |
| 法布施内容 | offline | published | 恢复 | fabushi:content:manage；当前offline | 清下架元数据；审计 |
| 权限 | N | N+1 | 角色/用户/范围/规则变更 | 保存成功 | 清缓存；WS广播；客户端重取 |
| 用户 | 1 | 0 | 停用 | system:user:edit；目标保护 | 撤销会话；权限缓存失效 |
| 用户 | 旧值 | 新值 | 改密/重置密码 | 旧密码校验/重置码 | 旧token失效；强制重新登录 |

### 6.4 生命周期/保留/审计

- 创建/更新：业务表统一审计字段（created_at/updated_at/created_by/updated_by，按表实际列）；
- 软删：`deleted` 逻辑删（MyBatis-Plus `@TableLogic`）；
- 回收站：删除→快照/审计→回收站→恢复/彻底删除；
- 保留期：未定义（需产品裁决）；
- 审计：审批/删除/恢复/权限变更/激励重算留痕，不允许关闭；
- 清理：死 pending 提醒/超时锁/过期 verification 有定时任务，运行态未测。

### 6.5 迁移 / 回填

- 迁移文件：44 个（Flyway，`aigicrm-backend/src/main/resources/db/migration/`）。
- 回填：以迁移内 UPDATE/INSERT 为准；对账 SQL 未统一（待补）。
- 空库重放：BLOCKED（无本地 MySQL/容器）。
- 回滚：Flyway 前向迁移为主；回滚脚本未定义（发布 BLOCKED，DEC-042）。

| 迁移 | 涉及列数 |
|---|---|
| V13__add_incentive_record_updated_by.sql | 1 |
| V16__add_sys_user_security_columns_and_menu_permissions.sql | 3 |
| V18__incentive_grant_table.sql | 7 |
| V1__baseline.sql | 594 |
| V2026.09.11.1__restore_v2_v11_gap_tables.sql | 36 |
| V2026.09.19.1__audit_log_append_only.sql | 7 |
| V2026.09.19.2__protection_extend_days.sql | 1 |
| V2026.09.19.3__form_draft.sql | 8 |
| V2026.09.19.4__customer_alias.sql | 1 |
| V2026.09.19.5__rule_version.sql | 8 |
| V2026.09.19.7__ledger_status.sql | 2 |
| V2026.09.19.8__task_module.sql | 15 |
| V2026.09.22.1__sea_pool_active_unique.sql | 2 |
| V2026.10.10.1__stage_amount_and_core_type.sql | 13 |
| V2026.10.18.4__role_perm_scope_anchor_unique.sql | 1 |
| V2026.11.02.4__claim_date_and_protection_365.sql | 1 |
| V2026.11.02.5__customer_lifecycle_events.sql | 10 |
| V2026.11.03.4__sea_pool_role_refs.sql | 1 |
| V2026.11.09.3__folder_type_default.sql | 8 |
| V2026.11.09.5__file_perm_subject_and_action_split.sql | 1 |
| V2026.11.10.1__file_perm_org_foundation.sql | 2 |
| V2026.11.10.4__file_grant_type_scope.sql | 1 |
| V2026.11.13.2__wp2_perm_meta_tables.sql | 54 |
| V2026.11.14.1__file_recycle_folder_softdelete_version_history.sql | 16 |
| V2026.11.14.2__file_recycle_retention_fix_version_uk.sql | 3 |
| V2026.11.14.4__file_version_cleanup_index.sql | 1 |
| V2026.11.15.3__sys_permission_meta_registry.sql | 14 |
| V2026.11.16.1__fabushi_module.sql | 114 |
| V2026.11.16.5__dict_type_module.sql | 1 |
| V2026.11.17.1__customer_unique_file_governance.sql | 42 |

> 共 44 个迁移；其余见原子级探测「数据表列」迁移列。

---

## 7. 接口需求

### 7.1 API 契约

| 方法 | 路径 | 权限码 | Service | Feature Key | 来源 |
|---|---|---|---|---|---|
| GET | /api/approval/config/list | system:config:view | configService.list | system.config | ApprovalConfigController.java:21 |
| POST | /api/approval/config/ | system:config:edit | configService.create | system.config | ApprovalConfigController.java:28 |
| PUT | /api/approval/config/{id} | system:config:edit | configService.update | system.config | ApprovalConfigController.java:35 |
| DELETE | /api/approval/config/{id} | system:config:edit | configService.delete | system.config | ApprovalConfigController.java:44 |
| GET | /api/approval/list | approval:view | approvalService.page | approval.list, approval.detail, approval.approve, … | ApprovalController.java:26 |
| GET | /api/approval/{id} | approval:view | approvalService.detail | approval.list, approval.detail, approval.approve, … | ApprovalController.java:38 |
| POST | /api/approval/submit | approval:view | approvalService.submit | approval.list, approval.detail, approval.approve, … | ApprovalController.java:44 |
| PUT | /api/approval/{id}/nodes/{nodeId}/transfer | approval:transfer | approvalService.transferNode | approval.list, approval.detail, approval.approve, … | ApprovalController.java:71 |
| POST | /api/approval/{id}/approve | approval:approve | approvalService.approve | approval.list, approval.detail, approval.approve, … | ApprovalController.java:79 |
| POST | /api/approval/{id}/reject | approval:reject | approvalService.reject | approval.list, approval.detail, approval.approve, … | ApprovalController.java:96 |
| GET | /api/approval/statistics | approval:view | approvalService.statistics | approval.list, approval.detail, approval.approve, … | ApprovalController.java:104 |
| POST | /api/auth/login | （公开/未注解） | authService.login | auth.login, auth.passwordRecovery, auth.currentUse… | AuthController.java:28 |
| GET | /api/auth/info | （公开/未注解） | authService.getUserInfo | auth.login, auth.passwordRecovery, auth.currentUse… | AuthController.java:65 |
| GET | /api/auth/perm-epoch | （公开/未注解） | authService.currentPermEpoch | auth.login, auth.passwordRecovery, auth.currentUse… | AuthController.java:71 |
| POST | /api/auth/logout | （公开/未注解） | authService.logout | auth.login, auth.passwordRecovery, auth.currentUse… | AuthController.java:76 |
| GET | /api/auth/ws-ticket | （公开/未注解） | authService.issueWsTicket | auth.login, auth.passwordRecovery, auth.currentUse… | AuthController.java:87 |
| POST | /api/auth/switch-group | （公开/未注解） | authService.switchGroup | auth.login, auth.passwordRecovery, auth.currentUse… | AuthController.java:95 |
| POST | /api/auth/forgot-password/lookup | （公开/未注解） | authService.lookupRateLimited | auth.login, auth.passwordRecovery, auth.currentUse… | AuthController.java:107 |
| POST | /api/auth/forgot-password/send-code | （公开/未注解） | authService.sendResetCode | auth.login, auth.passwordRecovery, auth.currentUse… | AuthController.java:120 |
| POST | /api/auth/forgot-password/reset | （公开/未注解） | authService.resetPassword | auth.login, auth.passwordRecovery, auth.currentUse… | AuthController.java:128 |
| GET | /api/auth/permission-explain | （公开/未注解） | explainService.explain | auth.login | PermissionExplainController.java:27 |
| GET | /api/auth/permission-explain/preview/{userId} | system:config:view | explainService.explainUser | auth.login | PermissionExplainController.java:34 |
| GET | /api/draft/{draftType} | （公开/未注解） | FormDraftService.toRow |  | FormDraftController.java:29 |
| PUT | /api/draft/{draftType} | （公开/未注解） | FormDraftService.toRow |  | FormDraftController.java:37 |
| PUT | /api/draft/{draftType}/force | （公开/未注解） | FormDraftService.toRow |  | FormDraftController.java:54 |
| DELETE | /api/draft/{draftType} | （公开/未注解） | draftService.deleteDraft |  | FormDraftController.java:64 |
| GET | /api/common/scope/users | （公开/未注解） | scopeService.visibleUsers |  | ScopeController.java:26 |
| GET | /api/common/scope/depts | （公开/未注解） | scopeService.visibleDeptTree |  | ScopeController.java:32 |
| GET | /api/customer/list | customer:view | customerService.pageList | customer.list, customer.detail, customer.add, cust… | CustomerController.java:47 |
| GET | /api/customer/list/counts-by-filter | customer:view | customerService.countByDevType | customer.list, customer.detail, customer.add, cust… | CustomerController.java:82 |
| GET | /api/customer/list/counts | customer:view | customerService.listScopeCounts | customer.list, customer.detail, customer.add, cust… | CustomerController.java:147 |
| GET | /api/customer/group-names | customer:add\|customer:edit | customerService.listGroupNames | customer.list, customer.detail, customer.add, cust… | CustomerController.java:158 |
| GET | /api/customer/{id} | customer:view | accessService.assertCanView | customer.list, customer.detail, customer.add, cust… | CustomerController.java:168 |
| POST | /api/customer/add | customer:add | customerService.create | customer.list, customer.detail, customer.add, cust… | CustomerController.java:175 |
| PUT | /api/customer/{id} | customer:edit | accessService.assertCanEdit | customer.list, customer.detail, customer.add, cust… | CustomerController.java:186 |
| POST | /api/customer/full | customer:add | customerService.createWithIndicator | customer.list, customer.detail, customer.add, cust… | CustomerController.java:206 |
| PUT | /api/customer/{id}/full | customer:edit | accessService.assertCanEdit | customer.list, customer.detail, customer.add, cust… | CustomerController.java:260 |
| POST | /api/customer/{id}/archive | customer:edit | customerService.archive | customer.list, customer.detail, customer.add, cust… | CustomerController.java:272 |
| POST | /api/customer/{id}/restore | customer:edit | customerService.restore | customer.list, customer.detail, customer.add, cust… | CustomerController.java:280 |
| DELETE | /api/customer/{id} | customer:delete | accessService.assertCanDelete | customer.list, customer.detail, customer.add, cust… | CustomerController.java:287 |
| GET | /api/customer/{id}/logs | customer:view | accessService.assertCanView | customer.list, customer.detail, customer.add, cust… | CustomerController.java:295 |
| GET | /api/customer/{id}/events | customer:view | accessService.assertCanView | customer.list, customer.detail, customer.add, cust… | CustomerController.java:304 |
| POST | /api/customer/{id}/logs | customer:edit | accessService.assertCanEdit | customer.list, customer.detail, customer.add, cust… | CustomerController.java:311 |
| GET | /api/customer/statistics | customer:view | customerService.getStatistics | customer.list, customer.detail, customer.add, cust… | CustomerController.java:324 |
| GET | /api/customer/{id}/invoices | customer:view | accessService.assertCanView | customer.list, customer.detail, customer.add, cust… | CustomerController.java:333 |
| GET | /api/customer/{id}/invoices/summary | customer:view | accessService.assertCanView | customer.list, customer.detail, customer.add, cust… | CustomerController.java:341 |
| GET | /api/customer/{id}/stage-amounts | customer:view | accessService.assertCanView | customer.list, customer.detail, customer.add, cust… | CustomerController.java:359 |
| POST | /api/customer/{id}/stage-amounts | finance:manage\|customer:finance:edit\|customer:edit\|finance:view | accessService.assertCanManageFinance | customer.list, customer.detail, customer.add, cust… | CustomerController.java:371 |
| GET | /api/customer/{id}/indicator | customer:view | accessService.assertCanView | customer.list, customer.detail, customer.add, cust… | CustomerController.java:387 |
| POST | /api/customer/{id}/indicator | customer:edit | accessService.assertCanEdit | customer.list, customer.detail, customer.add, cust… | CustomerController.java:394 |
| PUT | /api/customer/{id}/relationship | customer:edit | accessService.assertCanEdit | customer.list, customer.detail, customer.add, cust… | CustomerController.java:402 |
| GET | /api/customer/{id}/shares | customer:view | accessService.assertCanView | customer.list, customer.detail, customer.add, cust… | CustomerController.java:412 |
| POST | /api/customer/{id}/shares | customer:edit | accessService.assertCanEdit | customer.list, customer.detail, customer.add, cust… | CustomerController.java:419 |
| DELETE | /api/customer/{id}/shares/{userId} | customer:edit | accessService.assertCanEdit | customer.list, customer.detail, customer.add, cust… | CustomerController.java:427 |
| POST | /api/customer/{id}/release | customer:edit | accessService.assertCanEdit | customer.list, customer.detail, customer.add, cust… | CustomerController.java:438 |
| GET | /api/customer/users/simple | customer:view | customerService.getSimpleUserList | customer.list, customer.detail, customer.add, cust… | CustomerController.java:468 |
| GET | /api/customer/{id}/contacts | customer:view | accessService.assertCanView | customer.list, customer.detail, customer.add, cust… | CustomerController.java:476 |
| POST | /api/customer/{id}/contacts | customer:edit | accessService.assertCanEdit | customer.list, customer.detail, customer.add, cust… | CustomerController.java:486 |
| PUT | /api/customer/{id}/contacts/{contactId} | customer:edit | accessService.assertCanEdit | customer.list, customer.detail, customer.add, cust… | CustomerController.java:495 |
| DELETE | /api/customer/{id}/contacts/{contactId} | customer:edit | accessService.assertCanEdit | customer.list, customer.detail, customer.add, cust… | CustomerController.java:505 |
| GET | /api/customer/{id}/payments | customer:view | accessService.assertCanView | customer.list, customer.detail, customer.add, cust… | CustomerController.java:515 |
| GET | /api/customer/{id}/payments/summary | customer:view | accessService.assertCanView | customer.list, customer.detail, customer.add, cust… | CustomerController.java:523 |
| POST | /api/customer/import | customer:import | customerService.importCustomers | customer.list, customer.detail, customer.add, cust… | CustomerController.java:536 |
| GET | /api/customer/import/template | customer:import | customerService.exportList | customer.list, customer.detail, customer.add, cust… | CustomerController.java:546 |
| GET | /api/customer/export | customer:export | customerService.exportList | customer.list, customer.detail, customer.add, cust… | CustomerController.java:608 |
| GET | /api/customer/check-name | customer:view | customerService.existsByName | customer.list, customer.detail, customer.add, cust… | CustomerController.java:645 |
| GET | /api/fabushi/activities/ | fabushi:view | activityService.list | fabushi.activity | FabushiActivityController.java:25 |
| POST | /api/fabushi/activities/{id}/join | fabushi:view | activityService.join | fabushi.activity | FabushiActivityController.java:29 |
| POST | /api/fabushi/activities/ | fabushi:activity:manage | activityService.create | fabushi.activity | FabushiActivityController.java:33 |
| PUT | /api/fabushi/activities/{id}/end | fabushi:activity:manage | activityService.end | fabushi.activity | FabushiActivityController.java:37 |
| GET | /api/fabushi/books/ | fabushi:view | bookService.pageData | fabushi.browse, fabushi.bookManage | FabushiBookController.java:24 |
| GET | /api/fabushi/books/{id} | fabushi:view | bookService.detailData | fabushi.browse, fabushi.bookManage | FabushiBookController.java:36 |
| GET | /api/fabushi/books/pending | fabushi:book:manage | bookService.pendingData | fabushi.browse, fabushi.bookManage | FabushiBookController.java:43 |
| POST | /api/fabushi/books/ | fabushi:create | bookService.submitData | fabushi.browse, fabushi.bookManage | FabushiBookController.java:50 |
| PUT | /api/fabushi/books/{id}/approve | fabushi:book:manage | bookService.approve | fabushi.browse, fabushi.bookManage | FabushiBookController.java:57 |
| PUT | /api/fabushi/books/{id}/reject | fabushi:book:manage | bookService.reject | fabushi.browse, fabushi.bookManage | FabushiBookController.java:65 |
| PUT | /api/fabushi/books/{id}/disable | fabushi:book:manage | bookService.disable | fabushi.browse, fabushi.bookManage | FabushiBookController.java:73 |
| POST | /api/fabushi/books/{id}/pdf | fabushi:book:manage | bookService.attachPdf | fabushi.browse, fabushi.bookManage | FabushiBookController.java:81 |
| PUT | /api/fabushi/books/{id}/layout | fabushi:book:manage | bookService.updateLayoutType | fabushi.browse, fabushi.bookManage | FabushiBookController.java:90 |
| DELETE | /api/fabushi/books/{id} | fabushi:book:manage | bookService.deleteBook | fabushi.browse, fabushi.bookManage | FabushiBookController.java:98 |
| GET | /api/fabushi/bookmarks/ | fabushi:view | bookmarkService.list | fabushi.browse | FabushiBookmarkController.java:23 |
| GET | /api/fabushi/bookmarks/mine | fabushi:view | bookmarkService.listMine | fabushi.browse | FabushiBookmarkController.java:30 |
| POST | /api/fabushi/bookmarks/ | fabushi:view | bookmarkService.add | fabushi.browse | FabushiBookmarkController.java:36 |
| DELETE | /api/fabushi/bookmarks/{id} | fabushi:view | bookmarkService.remove | fabushi.browse | FabushiBookmarkController.java:59 |
| GET | /api/fabushi/posts/ | fabushi:view | postService.pageData | fabushi.contentManage | FabushiPostController.java:30 |
| GET | /api/fabushi/posts/{id} | fabushi:view | postService.detail | fabushi.contentManage | FabushiPostController.java:46 |
| POST | /api/fabushi/posts/ | fabushi:create | postService.createData | fabushi.contentManage | FabushiPostController.java:53 |
| PUT | /api/fabushi/posts/{id} | fabushi:create | postService.updateOwn | fabushi.contentManage | FabushiPostController.java:62 |
| DELETE | /api/fabushi/posts/{id} | fabushi:create | postService.deleteOwn | fabushi.contentManage | FabushiPostController.java:70 |
| GET | /api/fabushi/posts/deleted | fabushi:content:manage | postService.deletedPageData | fabushi.contentManage | FabushiPostController.java:78 |
| PUT | /api/fabushi/posts/{id}/restore-deleted | fabushi:content:manage | postService.restoreDeleted | fabushi.contentManage | FabushiPostController.java:87 |
| POST | /api/fabushi/posts/{id}/attachments | fabushi:create | postService.addAttachment | fabushi.contentManage | FabushiPostController.java:95 |
| DELETE | /api/fabushi/posts/{postId}/attachments/{attachmentId} | fabushi:create | postService.removeAttachment | fabushi.contentManage | FabushiPostController.java:101 |
| PUT | /api/fabushi/posts/{id}/offline | fabushi:content:manage | postService.offline | fabushi.contentManage | FabushiPostController.java:109 |
| PUT | /api/fabushi/posts/{id}/restore | fabushi:content:manage | postService.restore | fabushi.contentManage | FabushiPostController.java:117 |
| POST | /api/fabushi/posts/{id}/comments | fabushi:create | postService.addCommentData | fabushi.contentManage | FabushiPostController.java:125 |
| GET | /api/fabushi/posts/{id}/comments | fabushi:view | postService.commentData | fabushi.contentManage | FabushiPostController.java:132 |
| POST | /api/fabushi/posts/{id}/like | fabushi:create | postService.toggleLike | fabushi.contentManage | FabushiPostController.java:139 |
| POST | /api/fabushi/reads/mark | fabushi:view | postService.markRead | fabushi.browse | FabushiReadController.java:25 |
| GET | /api/fabushi/reads/today | fabushi:view | postService.hasReadToday | fabushi.browse | FabushiReadController.java:33 |
| GET | /api/fabushi/awaken/status | fabushi:view | readingService.awakenStatus | fabushi.browse | FabushiReadingController.java:21 |
| GET | /api/fabushi/shelf | fabushi:view | readingService.shelfData | fabushi.browse | FabushiReadingController.java:27 |
| POST | /api/fabushi/shelf | fabushi:view | readingService.addShelf | fabushi.browse | FabushiReadingController.java:31 |
| PUT | /api/fabushi/shelf/{id} | fabushi:view | readingService.updateShelf | fabushi.browse | FabushiReadingController.java:39 |
| DELETE | /api/fabushi/shelf/{id} | fabushi:view | readingService.removeShelf | fabushi.browse | FabushiReadingController.java:45 |
| POST | /api/fabushi/shelf/batch | fabushi:view | readingService.batchShelf | fabushi.browse | FabushiReadingController.java:50 |
| GET | /api/fabushi/shelf/groups | fabushi:view | readingService.groups | fabushi.browse | FabushiReadingController.java:58 |
| POST | /api/fabushi/shelf/groups | fabushi:view | readingService.createGroup | fabushi.browse | FabushiReadingController.java:64 |
| PUT | /api/fabushi/shelf/groups/{id} | fabushi:view | readingService.renameGroup | fabushi.browse | FabushiReadingController.java:70 |
| DELETE | /api/fabushi/shelf/groups/{id} | fabushi:view | readingService.deleteGroup | fabushi.browse | FabushiReadingController.java:78 |
| GET | /api/fabushi/progress/{bookId} | fabushi:view | readingService.progress | fabushi.browse | FabushiReadingController.java:84 |
| PUT | /api/fabushi/progress/{bookId} | fabushi:view | readingService.saveProgress | fabushi.browse | FabushiReadingController.java:88 |
| GET | /api/fabushi/records | fabushi:view | readingService.records | fabushi.browse | FabushiReadingController.java:94 |
| GET | /api/fabushi/settings | fabushi:view | readingService.settings | fabushi.browse | FabushiReadingController.java:98 |
| PUT | /api/fabushi/settings | fabushi:view | readingService.saveSettings | fabushi.browse | FabushiReadingController.java:102 |
| POST | /api/fabushi/posts/{id}/recitations/ | fabushi:create | recitationService.createData | fabushi.community, fabushi.feed | FabushiRecitationController.java:24 |
| GET | /api/fabushi/posts/{id}/recitations/ | fabushi:view | recitationService.listData | fabushi.community, fabushi.feed | FabushiRecitationController.java:31 |
| GET | /api/fabushi/books/{bookId}/sections/ | fabushi:view | sectionService.tree | fabushi.browse, fabushi.section, fabushi.create | FabushiSectionController.java:17 |
| POST | /api/fabushi/books/{bookId}/sections/ | fabushi:book:manage | sectionService.create | fabushi.browse, fabushi.section, fabushi.create | FabushiSectionController.java:21 |
| POST | /api/fabushi/books/{bookId}/sections/self | fabushi:create | sectionService.selfCreate | fabushi.browse, fabushi.section, fabushi.create | FabushiSectionController.java:29 |
| PUT | /api/fabushi/books/{bookId}/sections/{id} | fabushi:book:manage | sectionService.update | fabushi.browse, fabushi.section, fabushi.create | FabushiSectionController.java:36 |
| DELETE | /api/fabushi/books/{bookId}/sections/{id} | fabushi:book:manage | sectionService.delete | fabushi.browse, fabushi.section, fabushi.create | FabushiSectionController.java:40 |
| GET | /api/fabushi/stats/team | fabushi:stats:view | statsService.team | fabushi.browse | FabushiStatsController.java:40 |
| GET | /api/fabushi/stats/dashboard | fabushi:stats:view | dashboardService.dashboard | fabushi.browse | FabushiStatsController.java:47 |
| GET | /api/fabushi/stats/export | fabushi:stats:export | dashboardService.dashboard | fabushi.browse | FabushiStatsController.java:55 |
| GET | /api/fabushi/stats/monthly | fabushi:stats:view | dashboardService.monthly | fabushi.browse | FabushiStatsController.java:97 |
| GET | /api/fabushi/stats/monthly/export | fabushi:stats:export | dashboardService.monthly | fabushi.browse | FabushiStatsController.java:105 |
| GET | /api/fabushi/stats/personal | fabushi:view | statsService.personal | fabushi.browse | FabushiStatsController.java:175 |
| GET | /api/fabushi/upload-ticket | fabushi:create | h5UploadService.issueTicket | fabushi.browse | FabushiUploadTicketController.java:35 |
| GET | /api/fabushi/reader-ticket | fabushi:view | h5UploadService.consumeUpload | fabushi.browse | FabushiUploadTicketController.java:50 |
| POST | /api/fabushi/upload/h5 | （公开/未注解） | h5UploadService.consumeUpload | fabushi.browse | FabushiUploadTicketController.java:67 |
| GET | /api/file/download-token | file:download | fileService.getFolderTree | file.textView, file.folderManage | FileController.java:52 |
| GET | /api/file/folders | file:view | fileService.getFolderTree | file.textView, file.folderManage | FileController.java:65 |
| GET | /api/file/list | file:view | fileService.pageFiles | file.textView, file.folderManage | FileController.java:74 |
| POST | /api/file/upload | file:upload | fabushiFolderService.shareFolderId | file.textView, file.folderManage | FileController.java:85 |
| POST | /api/file/folders | file:folder:create\|file:folder:manage | fileService.createFolder | file.textView, file.folderManage | FileController.java:114 |
| PUT | /api/file/folders/{id} | file:folder:rename\|file:folder:manage | fileService.renameFolder | file.textView, file.folderManage | FileController.java:121 |
| DELETE | /api/file/folders/{id} | file:folder:delete\|file:folder:manage | fileService.deleteFolder | file.textView, file.folderManage | FileController.java:128 |
| DELETE | /api/file/{id} | file:delete\|fabushi:file:delete | fileService.deleteFile | file.textView, file.folderManage | FileController.java:135 |
| POST | /api/file/{id}/replace | file:edit | fileService.replaceFile | file.textView, file.folderManage | FileController.java:146 |
| GET | /api/file/{id}/versions | file:view | fileService.listVersions | file.textView, file.folderManage | FileController.java:160 |
| GET | /api/file/{id}/versions/{versionNo}/download | file:download | fileService.downloadVersion | file.textView, file.folderManage | FileController.java:167 |
| POST | /api/file/{id}/versions/{versionNo}/rollback | file:edit\|file:version:rollback | fileService.rollbackToVersion | file.textView, file.folderManage | FileController.java:175 |
| POST | /api/file/batch-delete | file:delete\|fabushi:file:delete | fileBatchDeleteService.batchDeleteFiles | file.textView, file.folderManage | FileController.java:182 |
| POST | /api/file/batch-download | file:download | fileService.batchDownload | file.textView, file.folderManage | FileController.java:189 |
| PUT | /api/file/{id}/rename | file:edit | fileService.renameFile | file.textView, file.folderManage | FileController.java:197 |
| GET | /api/file/storage | file:view | fileService.getStorageInfo | file.textView, file.folderManage | FileController.java:204 |
| GET | /api/file/storage/apply-info | file:view | userService.storageApplyInfo | file.textView, file.folderManage | FileController.java:215 |
| POST | /api/file/chunk/init | file:upload | fileChunkUploadService.init | file.textView, file.folderManage | FileController.java:232 |
| POST | /api/file/chunk/{uploadId} | file:upload | fileChunkUploadService.uploadChunk | file.textView, file.folderManage | FileController.java:245 |
| POST | /api/file/chunk/{uploadId}/complete | file:upload | fileChunkUploadService.complete | file.textView, file.folderManage | FileController.java:253 |
| GET | /api/file/{id}/preview | file:view | fileService.writeVideoPreview | file.textView, file.folderManage | FileController.java:260 |
| GET | /api/file/download/{id} | file:download | fileService.downloadById | file.textView, file.folderManage | FileController.java:266 |
| GET | /api/file/download/public/** | （公开/未注解） | fileService.getLocalFilePath | file.textView, file.folderManage | FileController.java:275 |
| GET | /api/file/download/** | file:download | fileService.getLocalFilePath | file.textView, file.folderManage | FileController.java:327 |
| POST | /api/file/{id}/share | file:share | fileService.shareFile | file.textView, file.folderManage | FileController.java:386 |
| GET | /api/file/shared-to-me | file:view | fileService.pageSharedToMe | file.textView, file.folderManage | FileController.java:393 |
| GET | /api/file/shared-to-me/count | file:view | fileService.countSharedToMe | file.textView, file.folderManage | FileController.java:402 |
| GET | /api/file/grants/ | file:acl:manage | fileGrantService.list | file.permConfig | FileGrantController.java:24 |
| POST | /api/file/grants/ | file:acl:manage | fileGrantService.save | file.permConfig | FileGrantController.java:31 |
| PUT | /api/file/grants/{id} | file:acl:manage | fileGrantService.save | file.permConfig | FileGrantController.java:37 |
| DELETE | /api/file/grants/{id} | file:acl:manage | fileGrantService.delete | file.permConfig | FileGrantController.java:43 |
| GET | /api/file/upload-ticket | file:upload | h5UploadService.issueFileTicket | file.list | FileH5UploadController.java:34 |
| POST | /api/file/upload/h5 | （公开/未注解） | h5UploadService.consumeFileUpload | file.list | FileH5UploadController.java:48 |
| GET | /api/file/reconciliation/ | file:reconcile\|file:folder:manage | reconciliationService.reconcile | file.list | FileReconciliationController.java:27 |
| GET | /api/file/recycle/files | file:delete | recycleService.deletedFilesBy | system.recycle | FileRecycleController.java:54 |
| GET | /api/file/recycle/folders | file:delete | recycleService.deletedFoldersBy | system.recycle | FileRecycleController.java:63 |
| POST | /api/file/recycle/files/{id}/restore | file:delete | recycleService.fileDeletedBy | system.recycle | FileRecycleController.java:72 |
| POST | /api/file/recycle/files/{id}/purge | file:purge | recycleService.fileDeletedBy | system.recycle | FileRecycleController.java:79 |
| POST | /api/file/recycle/folders/{id}/restore | file:folder:restore\|file:delete | recycleService.folderDeletedBy | system.recycle | FileRecycleController.java:86 |
| POST | /api/file/recycle/folders/{id}/purge | file:purge | recycleService.folderDeletedBy | system.recycle | FileRecycleController.java:93 |
| POST | /api/file/recycle/batch-restore | file:delete | recycleService.fileDeletedBy | system.recycle | FileRecycleController.java:101 |
| POST | /api/file/recycle/batch-purge | file:purge | recycleService.fileDeletedBy | system.recycle | FileRecycleController.java:137 |
| PUT | /api/file/folders/{id}/downloadable | file:acl:manage | aclService.setDownloadable | file.permConfig | FolderAclController.java:31 |
| GET | /api/file/folders/{id}/permissions | file:view | aclService.permissions | file.permConfig | FolderAclController.java:38 |
| GET | /api/file/folders/acl-roles | file:acl:manage | aclService.listAclRoles | file.permConfig | FolderAclController.java:50 |
| GET | /api/file/folders/type-defaults | file:acl:manage | grantService.listGrants | file.permConfig | FolderAclController.java:59 |
| POST | /api/file/folders/type-defaults | file:acl:manage | grantService.saveGrant | file.permConfig | FolderAclController.java:66 |
| PUT | /api/file/folders/type-defaults/{id}/renew | file:acl:manage | grantService.renewGrant | file.permConfig | FolderAclController.java:98 |
| DELETE | /api/file/folders/type-defaults/{id} | file:acl:manage | grantService.removeGrant | file.permConfig | FolderAclController.java:113 |
| GET | /api/incentive/categories | incentive:view | incentiveService.getCategoryTree | incentive.index, incentive.home, incentive.custome… | IncentiveController.java:26 |
| POST | /api/incentive/categories | incentive:edit | incentiveService.createCategory | incentive.index, incentive.home, incentive.custome… | IncentiveController.java:32 |
| PUT | /api/incentive/categories/{id} | incentive:edit | incentiveService.updateCategory | incentive.index, incentive.home, incentive.custome… | IncentiveController.java:43 |
| DELETE | /api/incentive/categories/{id} | incentive:edit | incentiveService.deleteCategory | incentive.index, incentive.home, incentive.custome… | IncentiveController.java:51 |
| GET | /api/incentive/records | incentive:view | incentiveService.getRecords | incentive.index, incentive.home, incentive.custome… | IncentiveController.java:58 |
| POST | /api/incentive/records | incentive:add | incentiveService.addRecord | incentive.index, incentive.home, incentive.custome… | IncentiveController.java:73 |
| PUT | /api/incentive/records/{id} | incentive:view | incentiveService.updateRecord | incentive.index, incentive.home, incentive.custome… | IncentiveController.java:88 |
| POST | /api/incentive/records/{id}/remove-file | incentive:view | incentiveService.removeFile | incentive.index, incentive.home, incentive.custome… | IncentiveController.java:103 |
| DELETE | /api/incentive/records/{id} | incentive:view | incentiveService.canDelete | incentive.index, incentive.home, incentive.custome… | IncentiveController.java:137 |
| GET | /api/incentive/score/customer/{customerId} | incentive:view | incentiveService.getScoreByCustomerId | incentive.index, incentive.home, incentive.custome… | IncentiveController.java:154 |
| GET | /api/incentive/scoreboard | incentive:stats:view\|incentive:rank:view | incentiveService.scoreboard | incentive.index, incentive.home, incentive.custome… | IncentiveController.java:161 |
| GET | /api/incentive/ranking | incentive:stats:view\|incentive:rank:view | incentiveService.deptRanking | incentive.index, incentive.home, incentive.custome… | IncentiveController.java:168 |
| GET | /api/incentive/customer-records | incentive:view | incentiveService.getCustomerRecords | incentive.index, incentive.home, incentive.custome… | IncentiveController.java:180 |
| POST | /api/incentive/records/{id}/read | incentive:view | incentiveService.markRead | incentive.index, incentive.home, incentive.custome… | IncentiveController.java:202 |
| GET | /api/incentive/read-stats | incentive:read-stats | incentiveService.readStats | incentive.index, incentive.home, incentive.custome… | IncentiveController.java:209 |
| GET | /api/incentive/read-ranking | incentive:read-ranking:view | incentiveService.readRanking | incentive.index, incentive.home, incentive.custome… | IncentiveController.java:222 |
| GET | /api/incentive/category-stats | incentive:stats:view | incentiveService.categoryStats | incentive.index, incentive.home, incentive.custome… | IncentiveController.java:230 |
| GET | /api/incentive/users | incentive:view | incentiveService.getUserList | incentive.index, incentive.home, incentive.custome… | IncentiveController.java:237 |
| GET | /api/incentive/permission/list | system:config:view |  | system.config | IncentivePermissionController.java:50 |
| POST | /api/incentive/permission/grant | system:config:edit | securityAuditService.incentiveGrantSaved | system.config | IncentivePermissionController.java:79 |
| DELETE | /api/incentive/permission/{id} | system:config:edit | incentiveService.canViewAll | system.config | IncentivePermissionController.java:171 |
| GET | /api/incentive/permission/check | （公开/未注解） | incentiveService.canViewAll | incentive.search | IncentivePermissionController.java:206 |
| GET | /api/reminder/expiring-list | reminder:view | reminderService.expiringPage | reminder.list, reminder.notification, reminder.exp… | ReminderController.java:21 |
| GET | /api/reminder/list | reminder:view | reminderService.page | reminder.list, reminder.notification, reminder.exp… | ReminderController.java:33 |
| GET | /api/reminder/{id} | reminder:view | reminderService.detail | reminder.list, reminder.notification, reminder.exp… | ReminderController.java:48 |
| GET | /api/reminder/pending-count | reminder:view | reminderService.pendingCount | reminder.list, reminder.notification, reminder.exp… | ReminderController.java:54 |
| POST | /api/reminder/ensure-expiring | reminder:ensure | reminderService.ensureExpiring | reminder.list, reminder.notification, reminder.exp… | ReminderController.java:62 |
| POST | /api/reminder/{id}/process | reminder:view | reminderService.process | reminder.list, reminder.notification, reminder.exp… | ReminderController.java:69 |
| DELETE | /api/reminder/{id} | reminder:view | reminderService.delete | reminder.list, reminder.notification, reminder.exp… | ReminderController.java:77 |
| POST | /api/score/items | score:manage | scoreService.addItem | score.entry, score.ranking | ScoreController.java:24 |
| PUT | /api/score/items/{id} | score:manage | scoreService.updateItem | score.entry, score.ranking | ScoreController.java:37 |
| DELETE | /api/score/items/{id} | score:manage | scoreService.deleteItem | score.entry, score.ranking | ScoreController.java:45 |
| GET | /api/score/grid | score:view | scoreService.getGrid | score.entry, score.ranking | ScoreController.java:54 |
| POST | /api/score/entries/batch | score:entry | scoreService.batchSave | score.entry, score.ranking | ScoreController.java:61 |
| GET | /api/score/ranking | score:view | scoreService.deptRanking | score.entry, score.ranking | ScoreController.java:86 |
| GET | /api/score/ranking/stats | score:view | scoreService.rankingStats | score.entry, score.ranking | ScoreController.java:97 |
| GET | /api/score/ranking/dept-members | score:view | scoreService.deptMembers | score.entry, score.ranking | ScoreController.java:106 |
| GET | /api/score/export/grid | score:manage | scoreService.exportGrid | score.entry, score.ranking | ScoreController.java:116 |
| GET | /api/sea/list | sea:view | seaService.page | sea.list, sea.import, sea.delete, sea.config | SeaController.java:50 |
| GET | /api/sea/statistics | sea:view | seaService.statistics | sea.list, sea.import, sea.delete, sea.config | SeaController.java:64 |
| DELETE | /api/sea/pool/{id} | sea:view | seaService.deletePool | sea.list, sea.import, sea.delete, sea.config | SeaController.java:71 |
| POST | /api/sea/import | sea:import | seaService.importToSea | sea.list, sea.import, sea.delete, sea.config | SeaController.java:79 |
| GET | /api/sea/configs | sea:config:view | seaConfigService.list | sea.list, sea.import, sea.delete, sea.config | SeaController.java:93 |
| GET | /api/sea/configs/visible | sea:view | seaConfigService.listVisible | sea.list, sea.import, sea.delete, sea.config | SeaController.java:102 |
| GET | /api/sea/org-tree | sea:config:view | seaConfigService.buildOrgTree | sea.list, sea.import, sea.delete, sea.config | SeaController.java:110 |
| POST | /api/sea/configs | sea:config:edit | seaConfigService.create | sea.list, sea.import, sea.delete, sea.config | SeaController.java:116 |
| PUT | /api/sea/configs/{id} | sea:config:edit | seaConfigService.update | sea.list, sea.import, sea.delete, sea.config | SeaController.java:123 |
| DELETE | /api/sea/configs/{id} | sea:config:edit | seaConfigService.delete | sea.list, sea.import, sea.delete, sea.config | SeaController.java:135 |
| GET | /api/sea/claim-records | sea:view |  | sea.list, sea.import, sea.delete, sea.config | SeaController.java:144 |
| GET | /api/statistics/dashboard | statistics:view | statisticsQueryService.dashboard | dashboard.view | StatisticsController.java:26 |
| GET | /api/statistics/daily-stats | statistics:view | statisticsQueryService.dailyStats | dashboard.view | StatisticsController.java:32 |
| GET | /api/statistics/weekly-stats | statistics:view | statisticsQueryService.weeklyStats | dashboard.view | StatisticsController.java:38 |
| GET | /api/statistics/indicator-stats | statistics:view | statisticsQueryService.indicatorStats | dashboard.view | StatisticsController.java:44 |
| GET | /api/statistics/customer-rankings | statistics:view | statisticsQueryService.customerRankings | dashboard.view | StatisticsController.java:50 |
| GET | /api/statistics/analysis | statistics:view | statisticsQueryService.analysis | dashboard.view | StatisticsController.java:56 |
| GET | /api/statistics/team-activities | statistics:view | statisticsQueryService.teamActivities | dashboard.view | StatisticsController.java:64 |
| POST | /api/system/lifecycle/handover | system:user:edit | lifecycleService.createHandover | system.config | LifecycleController.java:24 |
| POST | /api/system/lifecycle/org-move | system:user:edit | lifecycleService.createOrgMove | system.config | LifecycleController.java:32 |
| GET | /api/system/lifecycle/requests | system:user:edit\|approval:view | lifecycleService.list | system.config | LifecycleController.java:38 |
| GET | /api/system/lifecycle/requests/{id} | system:user:edit\|approval:view | lifecycleService.detail | system.config | LifecycleController.java:45 |
| POST | /api/system/lifecycle/requests/{id}/transfer-approver | system:user:edit | lifecycleService.transferApprover | system.config | LifecycleController.java:52 |
| POST | /api/system/lifecycle/requests/{id}/approve | system:user:edit\|approval:view | lifecycleService.approve | system.config | LifecycleController.java:65 |
| POST | /api/system/lifecycle/requests/{id}/reject | system:user:edit\|approval:view | lifecycleService.reject | system.config | LifecycleController.java:72 |
| POST | /api/system/lifecycle/requests/{id}/rollback | system:user:edit | lifecycleService.rollback | system.config | LifecycleController.java:79 |
| POST | /api/onboarding/seed-demo | system:config:edit | onboardingService.seedDemo | system.config | OnboardingController.java:21 |
| GET | /api/system/perm-center/meta | system:menu:view\|system:role:view\|system:scope:grant | permissionMetadataService.list | system.permissionMeta | PermCenterController.java:34 |
| GET | /api/system/perm-center/preview | system:config:view | permCenterService.preview | system.permissionMeta | PermCenterController.java:40 |
| GET | /api/system/recycle/customers | system:recycle:view | recycleService.deletedCustomers | system.recycle | RecycleController.java:41 |
| GET | /api/system/recycle/customers/{id} | system:recycle:view | recycleService.deletedCustomerDetail | system.recycle | RecycleController.java:50 |
| POST | /api/system/recycle/customers/{id}/restore | system:recycle:restore | recycleService.restoreCustomer | system.recycle | RecycleController.java:56 |
| POST | /api/system/recycle/customers/{id}/purge | system:recycle:purge | recycleService.hardDeleteCustomer | system.recycle | RecycleController.java:63 |
| GET | /api/system/recycle/users | system:recycle:view | recycleService.deletedUsers | system.recycle | RecycleController.java:70 |
| GET | /api/system/recycle/users/{id} | system:recycle:view | recycleService.deletedUserDetail | system.recycle | RecycleController.java:79 |
| POST | /api/system/recycle/users/{id}/restore | system:recycle:restore | recycleService.restoreUser | system.recycle | RecycleController.java:85 |
| POST | /api/system/recycle/users/{id}/purge | system:recycle:purge | recycleService.hardDeleteUser | system.recycle | RecycleController.java:92 |
| GET | /api/system/recycle/tasks | system:recycle:view | recycleService.deletedTasks | system.recycle | RecycleController.java:101 |
| POST | /api/system/recycle/tasks/{id}/restore | system:recycle:restore | recycleService.restoreTask | system.recycle | RecycleController.java:110 |
| POST | /api/system/recycle/tasks/{id}/purge | system:recycle:purge | recycleService.hardDeleteTask | system.recycle | RecycleController.java:117 |
| GET | /api/system/recycle/reminders | system:recycle:view | recycleService.deletedReminders | system.recycle | RecycleController.java:124 |
| POST | /api/system/recycle/reminders/{id}/restore | system:recycle:restore | recycleService.restoreReminder | system.recycle | RecycleController.java:133 |
| POST | /api/system/recycle/reminders/{id}/purge | system:recycle:purge | recycleService.hardDeleteReminder | system.recycle | RecycleController.java:140 |
| GET | /api/system/recycle/incentives | system:recycle:view | recycleService.deletedIncentives | system.recycle | RecycleController.java:147 |
| POST | /api/system/recycle/incentives/{id}/restore | system:recycle:restore | recycleService.restoreIncentive | system.recycle | RecycleController.java:156 |
| POST | /api/system/recycle/incentives/{id}/purge | system:recycle:purge | recycleService.hardDeleteIncentive | system.recycle | RecycleController.java:163 |
| GET | /api/system/recycle/files | system:recycle:view | recycleService.deletedFiles | system.recycle | RecycleController.java:170 |
| GET | /api/system/recycle/files/{id} | system:recycle:view | recycleService.deletedFileDetail | system.recycle | RecycleController.java:179 |
| GET | /api/system/recycle/files/{id}/content | system:recycle:view | recycleService.writeFileContent | system.recycle | RecycleController.java:186 |
| POST | /api/system/recycle/files/{id}/restore | system:recycle:restore | recycleService.restoreFile | system.recycle | RecycleController.java:192 |
| POST | /api/system/recycle/files/{id}/purge | system:recycle:purge | recycleService.hardDeleteFile | system.recycle | RecycleController.java:199 |
| GET | /api/system/recycle/folders | system:recycle:view | recycleService.deletedFolders | system.recycle | RecycleController.java:209 |
| POST | /api/system/recycle/folders/{id}/restore | system:recycle:restore | recycleService.restoreFolder | system.recycle | RecycleController.java:218 |
| POST | /api/system/recycle/folders/{id}/purge | system:recycle:purge | recycleService.hardDeleteFolder | system.recycle | RecycleController.java:225 |
| POST | /api/system/recycle/files/purge | system:recycle:purge | recycleService.purgeAllDeletedFiles | system.recycle | RecycleController.java:232 |
| GET | /api/system/recycle/books | system:recycle:view | recycleService.deletedBooks | system.recycle | RecycleController.java:248 |
| POST | /api/system/recycle/books/{id}/restore | system:recycle:restore | recycleService.restoreBook | system.recycle | RecycleController.java:257 |
| POST | /api/system/recycle/books/{id}/purge | system:recycle:purge | recycleService.hardDeleteBook | system.recycle | RecycleController.java:264 |
| POST | /api/system/recycle/exports/ | system:recycle:export | recycleExportService.create | system.config | RecycleExportController.java:31 |
| GET | /api/system/recycle/exports/ | system:recycle:export | recycleExportService.list | system.config | RecycleExportController.java:37 |
| GET | /api/system/recycle/exports/{id}/download | system:recycle:export | recycleExportService.download | system.config | RecycleExportController.java:43 |
| DELETE | /api/system/recycle/exports/{id} | system:recycle:export | recycleExportService.delete | system.config | RecycleExportController.java:60 |
| GET | /api/system/perm-scopes/{roleCode} | system:config:view | rolePermScopeService.getRoleScopes | system.config | RolePermScopeController.java:31 |
| PUT | /api/system/perm-scopes/{roleCode} | system:scope:grant | rolePermScopeService.updateScopes | system.config | RolePermScopeController.java:37 |
| GET | /api/system/perm-scopes/assignee/{type}/{key} | system:config:view | rolePermScopeService.getAssigneeScopes | system.config | RolePermScopeController.java:49 |
| PUT | /api/system/perm-scopes/assignee/{type}/{key} | system:scope:grant | rolePermScopeService.updateScopes | system.config | RolePermScopeController.java:56 |
| GET | /api/system/perm-scopes/impact/{type}/{key} | system:scope:grant | reconcileService.reconcile | system.config | RolePermScopeController.java:69 |
| GET | /api/system/perm-scopes/reconcile | system:scope:grant | reconcileService.reconcile | system.config | RolePermScopeController.java:104 |
| GET | /api/system/audit-logs/ | system:log:view | auditLogService.page | system.config | SysAuditLogController.java:27 |
| GET | /api/system/configs/ | system:config:view | configService.list | system.config | SysConfigController.java:49 |
| PUT | /api/system/configs/ | system:config:edit | configService.getValue | system.config | SysConfigController.java:55 |
| GET | /api/system/configs/public | （公开/未注解） | configService.list | system.config | SysConfigController.java:162 |
| GET | /api/system/configs/logo | （公开/未注解） | configService.getValue | system.config | SysConfigController.java:187 |
| GET | /api/system/depts/tree | （公开/未注解） | deptService.tree | system.dept | SysDeptController.java:27 |
| GET | /api/system/depts/ | （公开/未注解） | deptService.list | system.dept | SysDeptController.java:33 |
| POST | /api/system/depts/ | system:dept:edit\|system:dept:add | deptService.create | system.dept | SysDeptController.java:39 |
| PUT | /api/system/depts/{id} | system:dept:edit | deptService.update | system.dept | SysDeptController.java:52 |
| DELETE | /api/system/depts/{id} | system:dept:edit\|system:dept:delete | deptService.delete | system.dept | SysDeptController.java:64 |
| GET | /api/system/depts/{deptId}/admins | system:dept:view | orgAdminService.getOrgAdmins | system.dept | SysDeptController.java:73 |
| POST | /api/system/depts/{deptId}/admins | system:dept:edit | orgAdminService.addOrgAdmin | system.dept | SysDeptController.java:79 |
| DELETE | /api/system/depts/{deptId}/admins/{id} | system:dept:edit | orgAdminService.removeOrgAdmin | system.dept | SysDeptController.java:86 |
| GET | /api/system/dict/types | system:config:view | dictService.listTypes | system.config | SysDictController.java:22 |
| GET | /api/system/dict/modules | system:config:view | dictService.listModules | system.config | SysDictController.java:29 |
| POST | /api/system/dict/types | system:config:edit | dictService.createType | system.config | SysDictController.java:36 |
| PUT | /api/system/dict/types/{id} | system:config:edit | dictService.updateType | system.config | SysDictController.java:50 |
| DELETE | /api/system/dict/types/{id} | system:config:edit | dictService.deleteType | system.config | SysDictController.java:62 |
| GET | /api/system/dict/data/{dictCode} | （公开/未注解） | dictService.listDataByCode | system.config | SysDictController.java:77 |
| GET | /api/system/dict/data/type/{typeId} | （公开/未注解） | dictService.listDataByTypeId | system.config | SysDictController.java:83 |
| POST | /api/system/dict/data | system:config:edit | dictService.createData | system.config | SysDictController.java:89 |
| PUT | /api/system/dict/data/{id} | system:config:edit | dictService.updateData | system.config | SysDictController.java:103 |
| DELETE | /api/system/dict/data/{id} | system:config:edit | dictService.deleteData | system.config | SysDictController.java:115 |
| GET | /api/system/groups/ | system:group:view | groupService.list | system.group | SysGroupController.java:19 |
| POST | /api/system/groups/ | system:group:add | groupService.create | system.group | SysGroupController.java:27 |
| PUT | /api/system/groups/{id} | system:group:edit | groupService.update | system.group | SysGroupController.java:41 |
| DELETE | /api/system/groups/{id} | system:group:delete | groupService.delete | system.group | SysGroupController.java:50 |
| GET | /api/system/logs/ | system:log:view | logService.page | system.log | SysLogController.java:20 |
| GET | /api/system/logs/counts | system:log:view | logService.countByModule | system.log | SysLogController.java:33 |
| GET | /api/system/menus/tree | system:menu:view | menuService.tree | system.config | SysMenuController.java:20 |
| GET | /api/system/rules/ | system:rule:view | ruleService.list | system.rule | SysPermissionRuleController.java:21 |
| POST | /api/system/rules/ | system:rule:add | ruleService.create | system.rule | SysPermissionRuleController.java:27 |
| PUT | /api/system/rules/{id} | system:rule:edit | ruleService.update | system.rule | SysPermissionRuleController.java:47 |
| DELETE | /api/system/rules/{id} | system:rule:delete | ruleService.delete | system.rule | SysPermissionRuleController.java:56 |
| GET | /api/system/positions/ | system:position:view | positionService.list | system.position | SysPositionController.java:23 |
| POST | /api/system/positions/ | system:position:add | positionService.create | system.position | SysPositionController.java:29 |
| PUT | /api/system/positions/{id} | system:position:edit | positionService.update | system.position | SysPositionController.java:43 |
| DELETE | /api/system/positions/{id} | system:position:delete | positionService.delete | system.position | SysPositionController.java:52 |
| GET | /api/system/positions/{positionId}/rules | system:position:view | positionService.getRules | system.position | SysPositionController.java:60 |
| PUT | /api/system/positions/{positionId}/rules | system:position:rule:edit | positionService.saveRules | system.position | SysPositionController.java:66 |
| GET | /api/system/positions/users/{userId} | system:position:view\|system:user:view | positionService.getUserPositions | system.position | SysPositionController.java:76 |
| PUT | /api/system/positions/users/{userId} | system:user:edit\|system:user:assign | positionService.getRules | system.position | SysPositionController.java:82 |
| GET | /api/system/roles/ | system:role:view | roleService.list | system.role | SysRoleController.java:19 |
| GET | /api/system/roles/{id} | system:role:view | roleService.getById | system.role | SysRoleController.java:25 |
| GET | /api/system/roles/{id}/orgs | system:role:view | roleService.getById | system.role | SysRoleController.java:31 |
| PUT | /api/system/roles/{id}/orgs | system:role:edit | roleService.updateOrgs | system.role | SysRoleController.java:41 |
| POST | /api/system/roles/ | system:role:add | roleService.create | system.role | SysRoleController.java:48 |
| PUT | /api/system/roles/{id} | system:role:edit | roleService.update | system.role | SysRoleController.java:62 |
| DELETE | /api/system/roles/{id} | system:role:delete | roleService.delete | system.role | SysRoleController.java:71 |
| GET | /api/system/rule-versions/ | system:config:view | ruleVersionService.page | system.config | SysRuleVersionController.java:23 |
| GET | /api/system/users/ | system:user:view\|system:org:admin | userService.page | system.user | SysUserController.java:27 |
| GET | /api/system/users/{id} | system:user:view\|system:org:admin | userService.getById | system.user | SysUserController.java:38 |
| POST | /api/system/users/ | system:user:add\|system:org:admin | orgAdminService.canManageOrg | system.user | SysUserController.java:44 |
| PUT | /api/system/users/{id} | system:user:edit\|system:org:admin | orgAdminService.canManageUser | system.user | SysUserController.java:62 |
| POST | /api/system/users/{id}/reset-password | system:user:edit\|system:org:admin | orgAdminService.canManageUser | system.user | SysUserController.java:75 |
| POST | /api/system/users/change-password | （公开/未注解） | userService.changePassword | system.user | SysUserController.java:85 |
| DELETE | /api/system/users/{id} | system:user:delete\|system:org:admin | orgAdminService.canManageUser | system.user | SysUserController.java:93 |
| GET | /api/task/list | task:view | taskViewService.toPage | dashboard.view | TaskController.java:27 |
| GET | /api/task/statistics | task:view | taskService.statistics | dashboard.view | TaskController.java:40 |
| POST | /api/task/ | task:manage | taskCommandService.createFromMap | dashboard.view | TaskController.java:47 |
| PUT | /api/task/{id} | task:manage | taskCommandService.updateFromMap | dashboard.view | TaskController.java:53 |
| POST | /api/task/{id}/complete | task:manage | taskService.complete | dashboard.view | TaskController.java:61 |
| POST | /api/task/{id}/cancel | task:manage | taskService.cancel | dashboard.view | TaskController.java:68 |
| POST | /api/task/{id}/transfer | task:manage | taskService.transfer | dashboard.view | TaskController.java:75 |
| DELETE | /api/task/{id} | task:manage | taskService.delete | dashboard.view | TaskController.java:83 |
| POST | /api/system/task/check-expire | system:task:run | customerExpireTask.checkCustomerExpire | customer.list, reminder.expiring | ScheduledTaskController.java:27 |

> 权限码已按 Controller `@PreAuthorize` 重新提取（352 端点 / 325 有码），修正原自动匹配的 146 处错位；入参/返回/事务见登记册「API契约」；错误码/幂等/限流当前未统一编号。

### 7.2 错误码目录

| 错误码 | 含义 | HTTP | 提示 | 恢复 |
|---|---|---|---|---|
| 400 | 参数非法/业务校验失败 | 400 | 具体 message（见消息目录） | 修正后重试 |
| 401 | 未登录/Token 失效 | 401 | 请重新登录 | 登录 |
| 403 | 无功能码/超范围/对象授权失败 | 403 | 无权限或数据不存在 | 申请权限/切换范围 |
| 404 | 对象不存在或不可见 | 404 | 数据不存在 | 刷新/返回 |
| 409 | 重复/状态冲突（如重复审批） | 409/业务提示 | 该审批已处理/重名 | 刷新后重试 |
| 500 | 未预期异常 | 500 | 系统繁忙 | 重试/联系管理员 |

校验/业务提示类型分布：业务异常 554 条；参数校验 9 条

### 7.3 认证/幂等/限流/重试

- 认证：JWT（含 jti、当前集团）；改密/停用后旧 token 失效；
- 权限刷新：cache+epoch → WebSocket ticket + 1 秒轮询兜底；
- 登录限流：用户名+IP 5 次、IP 20 次/15 分钟；找回密码 lookup/send-code/reset 三段限流；
- 幂等：未统一实现（重复审批靠条件更新/唯一约束，见 DEC-024 相关）；
- 限流：仅登录/验证码有明确阈值；业务接口未定义；
- 重试/熔断：未定义（文件存储/消息通道失败无统一降级）。

### 7.4 事件/Webhook

| 事件 | 触发 | 载荷 | 消费方 | 重试/死信 |
|---|---|---|---|---|
| 权限刷新 | 角色/用户/部门/配置变更 | permEpoch/功能码/范围 | PC/MP 客户端 | 1 秒轮询兜底 |
| 审批待办 | 提交/通过/驳回 | 审批ID/类型/节点 | 审批列表/工作台计数 | 无推送（GAP） |
| 外部 Webhook | 无 | — | — | 未实现 |

### 7.5 第三方依赖

| 依赖 | 用途 | SLA | 失败降级 | Owner |
|---|---|---|---|---|
| 微信小程序 | 登录/上传/web-view/PDF | 平台 SLA | 提示重试 | 产品/技术 |
| 文件存储 OSS/本地 | 上传/下载/预览 | 未定义 | 本地/失败提示 | 技术 |
| 短信/邮件 | 找回密码验证码 | 未定义 | 邮件发送被拒→手机号 | 技术 |
| WebSocket | 权限刷新 | 未定义 | 1 秒轮询 | 技术 |

---

## 8. UX 需求

### 8.1 页面清单

| 页面/动作 | PC 入口 | MP 入口 | 模块 | Feature Key | 权限 | 数据范围 |
|---|---|---|---|---|---|---|
| 登录 | `/login` | `pages/login/index` | 认证与账号 | auth.login | 公开 | 当前账号 |
| 重置本人密码 | PC 登录找回/人工支持流程 | `pages/login/forgot/index` | 认证与账号 | auth.passwordRecovery | 公开 | 账号身份核验 |
| 读取 | 布局/全局 store | 所有页面 | 认证与账号 | auth.currentUser | 登录即可 | 当前账号/集团 |
| 读取/改本人密码/查看范围 | PC 用户菜单/个人页 | `pages/profile/index`、`pages/profile/password/index`、`pages/profile/scope/index` | 个人中心 | auth.profile | 登录即可 | 当前账号/集团 |
| 本地反馈草稿 | PC 支持/联系兜底入口 | `pages/profile/index` 与 `pages/profile/feedback/index` | 个人中心 | auth.feedback | 登录即可 | 当前账号本地草稿 |
| 仅绑定状态说明;OAuth/openid 绑定未接 | 预留微信账号绑定 | `pages/profile/index` 与 `pages/profile/wechat/index` | 个人中心 | auth.wechatBinding | 登录即可 | 当前账号 |
| 读取 | 公开/法务文档 | `pages/profile/about/index`、`pages/profile/agreement/index`、`pages/profile/privacy/index` | 个人中心 | auth.legalDocs | 公开/登录 | 静态产品文档 |
| 读取/统计 | `/` | `pages/home/index` | 工作台 | dashboard.view | `statistics:view` | 当前用户范围 |
| 导航至已授权模块 | PC 左侧菜单/应用导航 | `pages/app/index` | 个人中心 | app.launcher | 登录即可 | 当前账号权限 |
| 读取 | `/customer` | `pages/customer/index` | 客户管理 | customer.list | `customer:view` | 统一客户数据范围 |
| 读取 | `/customer/detail/:id` | `pages/customer/detail/index` | 客户管理 | customer.detail | `customer:view` | 负责人/分享/组织范围 |
| 创建 | `/customer/add` | `pages/customer/form/index` | 客户管理 | customer.add | `customer:add` | 当前用户/集团 |
| 更新 | `/customer/edit/:id`、详情编辑 | `pages/customer/form/index?id=:id` | 客户管理 | customer.edit | `customer:edit`;叠加码:注册日 `customer:date:edit`(总监0/行政05/admin)、**最近开票日 `customer:invoice-date:edit`(2026-11-02 翻案纯推导裁决:人工设定=新基准清延期重算,后台角色管理勾选,目标=行政/销售总监/系统管理员)** | 可编辑客户范围 |
| 删除 | 客户表格/详情删除 | `pages/customer/detail/index` 危险区删除 | 客户管理 | customer.delete | `customer:delete` | 可编辑客户范围 |
| 工作流/更新 | 客户表格/详情释放 | `pages/customer/detail/index` | 客户管理 | customer.release | `customer:edit` | 可编辑客户范围 |
| 工作流/创建 | 客户详情「转移客户」按钮,提交 transfer 审批 | 审批列表/详情可展示转移类单据;发起入口仅在 PC | 客户管理 | customer.transfer | 入口 `customer:edit` + 提交端 `approval:view`;执行侧校验接收人在册启用+同集团(admin 可跨集团) | 可编辑客户范围+同集团接收人 |
| 授予/读取分享 | 客户详情分享 | `pages/customer/share/index` | 客户管理 | customer.share | 读 `customer:view`;新增/撤销 `customer:edit`(遗留码 `customer:share` 不作运行时门禁) | 负责人/可编辑范围 |
| 财务记录读取/创建/删除 | 客户详情财务页签 | `pages/customer/detail/index`、`pages/customer/finance/index`、`pages/customer/finance/form/index` | 客户管理 | customer.finance | 读 `customer:view`+`finance:view`;增删 `finance:manage` 或(`customer:edit`+`finance:view`) ⟦修正 09-24:原文为"增删仅 customer:edit",V2026.09.23.4 起 finance:manage 为专职授权码⟧ | 同客户可见/可编辑范围 |
| 联系人读取/创建/更新/删除 | 客户详情联系人页签 | `pages/customer/detail/index`、`pages/customer/contact/index`、`pages/customer/contact/form/index`、`pages/customer/contact/detail/index` | 客户管理 | customer.contact | 读 `customer:view`+`contact:view`;增改删 `customer:edit` ⟦修正 2026-11-11:contact:manage 为零消费死码, 已由 V2026.11.08.1 删除(端点守卫本就是 customer:edit), 09-24"专职授权码"口径作废⟧ | 同客户可见/可编辑范围 |
| 跟进记录读取/创建 | 客户详情跟进记录页签 | `pages/customer/detail/index` 与 `pages/customer/log/index` | 客户管理 | customer.log | 读 `customer:view`;创建 `customer:edit` | 同客户可见/可编辑范围 |
| 跟进日志读取(⟦2026-10-26 用户令移除独立时间线页 `pages/customer/timeline/index`,详情页「跟进」入口与四项服务记录时间线随页退役⟧) | 客户详情跟进日志区块 | `pages/customer/detail/index` | 客户管理 | customer.timeline | `customer:view` | 同客户可见范围 |
| 六项指标读取/更新 | 客户详情核心指标页签 | `pages/customer/detail/index` 与 `pages/customer/indicator/index` | 客户管理 | customer.indicator | 读 `customer:view`;保存 `customer:edit` | 同客户可见/可编辑范围 |
| 更新客情评分 | 客户详情客情评分 | `pages/customer/detail/index` | 客户管理 | customer.relationship | `customer:edit` | 同客户可编辑范围 |
| 筛选/搜索 | 客户表格高级筛选 | `pages/customer/filter/index` | 客户管理 | customer.filter | `customer:view` | 统一客户数据范围 |
| 导入 | 客户工具栏导入 | 默认 `PC-only` | 客户管理 | customer.import | `customer:import` | 当前集团/导入范围 |
| 导出 | 客户工具栏导出 | 默认 `PC-only` | 客户管理 | customer.export | `customer:export` | 当前查询数据范围 |
| 读取/统计 | `/task` 任务页;工作台任务统计角标 | `pages/home/index` 工作台任务区;`pages/task/index` 我的任务页(`/api/task/list`、`/api/task/statistics`) | 待办任务 | task.view | `task:view` | 本人任务(管理范围见 task.manage) |
| 创建/完成/取消/编辑转交 | 任务页创建/完成/取消/转交 | `pages/task/index` 完成/取消/转交 | 待办任务 | task.manage | `task:manage` | 任务指派/管理范围 |
| 读取 | `/file` | `pages/files/index` ⟦更正 10-07:旧 file 页及重定向壳随 1b3c865b 死页面清理删除,无存量导航可达⟧ | 文件管理 | file.list | `file:view` | 文件夹 ACL+负责人/分享 |
| 下载 | 文件列表/操作 | `pages/files/index`(2026-11-02 重锚: 一步打开预览+下载缓存, 原 detail 死页已删) | 文件管理 | file.download | `file:view`+文件夹下载权 | 文件夹 ACL |
| 读取 | 文本类文件在线查看(txt/csv/md/log/json, utf-8+GBK 回退, 2MB 读取/500KB 渲染护栏) | `pages/files/textview/index`(2026-10-17 MP 在线查看补全新增, 文件页/详情页/激励附件/上传页四入口跳入) | 文件管理 | file.textView | `file:view`+文件夹下载权(与 file.download 同口径, 先落盘再读) | 文件夹 ACL |
| 上传 | 文件工具栏/弹窗 | `pages/files/index`(2026-11-02 三入口 actionSheet: 手机文件/从相册 chooseMedia/从聊天 chooseMessageFile)+`pages/files/picker/index`(web-view H5 `/mp-file-picker`, 微信无手机文件系统 API 经 H5 `<input type=file>` 调起手机文件选择器直传) | 文件管理 | file.upload | `file:upload`+文件夹 ACL | 文件夹 ACL |
| 授予/分享 | 文件行/弹窗分享 | `pages/files/index` 分享操作 | 文件管理 | file.share | `file:share`+文件夹 ACL | 文件夹 ACL |
| 更新 | 文件行替换 | PC `pages/files/index` FileTable 行内替换入口(2026-11-05 曾令全链删除, **同日用户翻案恢复**——端点/服务/双端入口/权限码全部还原, MP 通道仍无 UI 为有意现状); ⟦2026-11-06 用户令增补: 同码(`file:edit`)新增**文件重命名** `PUT /api/file/{id}/rename`(只改展示名, ossKey/类型/版本不动, 夹 P_EDIT 与 replace 同门)——MP「⋯」面板「重命名」弹层 + 后端端点; PC 端复用同接口可接⟧ | 文件管理 | file.replace | `file:edit`+文件夹 ACL | 文件夹 ACL |
| 删除 | 文件行删除 | `pages/files/index` 删除操作 | 文件管理 | file.delete | `file:delete`+类型默认授权(row.perms) | 类型默认授权+行级判定 |
| 创建/更新/删除 | 文件夹面板管理 | `pages/files/index` 与 `pages/files/folder-form/index` | 文件管理 | file.folderManage | `file:folder:manage`+folderActions | 类型默认授权(FOLDER 行) |
| 授予/撤销/过期管理 | ⟦2026-11-12 J9 裁决A: 原"文件夹 ACL 弹窗"已退役(824bad90), 由"文件空间默认授权"(类型×角色×动作矩阵+整空间特批+夹级例外)取代; PC 权限中心→文件权限页签⟧ | PC 权限中心→文件权限(FileSpaceDefaults) | 文件管理 | file.permConfig | `file:acl:manage` | 类型默认授权(biz_folder_type_default) |
| 读取/创建 | `/incentive`(2026-10-23 拆分: 完整工作台不再是 tabBar 页,由应用中心「四项激励」组进入; 2026-11-05 用户令组名四项服务应用→四项激励) | `pages/incentive/index`、`pages/incentive/detail/index`、`pages/incentive/upload/index` | 四项激励 | incentive.index | 读 `incentive:view`;上传 `incentive:add` | 激励分类/用户授权范围 |
| 读取/跳转 | tabBar 轻量客户记录(2026-10-23 用户令拆分: 只显示客户与记录,无分类树/统计/排行/阅读;2026-10-26 用户令改拨盘展示: 点客户直达既有 detail 年/月/日转盘页,一次上传=一条记录,不进一客一册档案;records 平铺清单页退役) | `pages/incentive/home/index`(点客户跳既有 `pages/incentive/detail/index`) | 四项激励 | incentive.home | 读 `incentive:view`;上传 `incentive:add` | 激励分享制(本人全部+他人已分享) |
| — | 客户激励档案页 ⟦2026-11-09 用户令移除⟧(2026-10-23 已令轻量页不得进档案界面;记录级操作/已读在拨盘详情页保留) | — | 四项激励 | incentive.customerDetail | — | — |
| 兼容导航 | 旧激励链接 | `pages/incentive/index` ⟦更正 10-07:cases 重定向壳随 1b3c865b 删除,兼容由历史路由表外无引用保证⟧ | 四项激励 | incentive.legacyCasesAlias | `incentive:view` | 激励分类/用户授权范围 |
| 读取 | `/incentive/search` | `pages/incentive/index` | 四项激励 | incentive.search | `incentive:view` | 激励分享制(本人全部+他人已分享) |
| 更新已读状态 | 查询详情/已读 | `pages/incentive/index` | 四项激励 | incentive.markRead | `incentive:view` | 可见激励记录 |
| 统计 | 查询页已读统计面板 | `pages/incentive/index` | 四项激励 | incentive.readStats | `incentive:read-stats` | 当前集团/月份 |
| 统计 | 系统设置→本月激励查询阅读排行榜页 | `pages/incentive/index` 阅读排行区块 | 四项激励 | incentive.readRanking | `incentive:read-ranking:view`(默认仅 admin,其他角色由管理员勾选) | 当前集团/月份 |
| 创建/上传 | `/incentive` 上传弹窗 | `pages/incentive/upload/index` 佐证上传 | 四项激励 | incentive.upload | `incentive:add` | 当前用户/客户范围 |
| 更新 | 记录表格追加编辑 | `pages/incentive/detail/index`(含编辑/追加文件入口;customer-detail 载体 2026-11-09 退役) | 四项激励 | incentive.recordEdit | 本人或授权 `canEdit` | 激励授权范围 |
| 删除 | 记录表格删除 | `pages/incentive/index` 最新记录操作与 `pages/incentive/detail/index` 删除(customer-detail 载体 2026-11-09 退役) | 四项激励 | incentive.recordDelete | 本人或授权 `canDelete` | 激励授权范围 |
| 统计 | `/incentive/stats`(激励统计表/客户排行 Tab) | `pages/statistics/index` 与 `pages/ranking/index` | 四项激励 | incentive.stats | `incentive:view` | 激励授权/数据范围 |
| 统计/导出 | `/incentive/stats` 个人排行 Tab;导出按钮 | `pages/ranking/index` 排行中心·激励个人排行区块 | 四项激励 | incentive.personRank | 数据 `incentive:view`(公司级聚合,含未分享);导出 `incentive:person-rank:export`(默认仅 admin,可勾选) | 公司级(按人聚合总积分降序) |
| 读取 | `/reminder` | `pages/reminder/index` | 提醒管理 | reminder.list | `reminder:view` | 当前用户提醒 |
| 读取/处理通知 | 提醒通知中心/详情 | `pages/reminder/index` ⟦更正 10-07:notification 两页随 1b3c865b 死页面清理删除,提醒由 reminder 模块+tabBar 角标承载⟧ | 提醒管理 | reminder.notification | `reminder:view` | 当前用户提醒/客户可见范围 |
| 读取 | `/reminder` 到期客户 | `pages/reminder/index` 到期客户 | 提醒管理 | reminder.expiring | `reminder:view` | 统一客户范围 |
| 更新 | 提醒行处理 | `pages/reminder/index` | 提醒管理 | reminder.process | `reminder:view` | 当前用户提醒 |
| 读取 | `/approval` | `pages/approval/index` | 审批管理 | approval.list | `approval:view` | 申请人/审批人/组织范围 |
| 读取/时间线 | 审批行详情 | `pages/approval/index` 与 `pages/approval/detail/index` | 审批管理 | approval.detail | `approval:view` | 申请人/审批人/组织范围 |
| 工作流/更新 | 审批行/工作台批准 | `pages/approval/index` 与 `pages/approval/detail/index` | 审批管理 | approval.approve | `approval:approve` | 当前审批节点 |
| 工作流/更新 | 审批行/工作台驳回 | `pages/approval/index` 与 `pages/approval/detail/index` | 审批管理 | approval.reject | `approval:reject` | 当前审批节点 |
| 工作流/创建 | 客户/公海/提醒等流程,`/api/approval/submit` | `pages/customer/detail/index` 与 `pages/sea/index` | 审批管理 | approval.submit | 提交端 `approval:view`+来源操作权限 | 来源业务范围 |
| 读取 | `/sea` | `pages/sea/index` | 公海管理 | sea.list | `sea:view` | 可见池/数据范围 |
| 工作流/创建 | 公海行捞取 | `pages/sea/index` 与 `pages/sea/claim-detail/index` | 公海管理 | sea.claim | `sea:claim`+行 `canClaim` | 池/组织/用户规则 |
| 更新 | 公海行编辑/客户表单 | `pages/sea/index` 至 `pages/customer/form/index?id=:id&from=sea` | 公海管理 | sea.edit | `customer:edit`+行 `canEdit` | 池/客户编辑范围 |
| 导入 | 公海导入弹窗 | 默认 `PC-only` | 公海管理 | sea.import | `sea:import` | 池导入范围 |
| 删除 | 公海行删除,`/api/sea/pool/{id}` | `pages/sea/index` 行删除 | 公海管理 | sea.delete | `sea:pool:delete`+行 `canDelete` 且 `available` 状态 | 池删除范围 |
| 配置增删改查 | 系统配置/公海池管理 | 默认 `PC-only` | 公海管理 | sea.config | `sea:config:view/edit` | 配置范围 |
| 统计 | `/statistics`、`/indicator` | PC 仪表盘;`pages/home/index`、`pages/statistics/index`、`pages/statistics/detail/index`、`pages/indicator/index` | 统计分析 | statistics.dashboard | `statistics:view` 或适用的 `dashboard:view` | 统一客户数据范围 |
| 统计 | `/ranking/customer`(考核与分析→客户排行:四项服务/客情/六项指标三类排行) | `pages/ranking/index` 排行中心 | 统计分析 | statistics.customerRankings | `statistics:view` | 四项服务聚合=激励分享制;指标/客情=客户可见范围(口径差异系 G2 安全设计,待产品裁决是否统一) |
| 批量录入/创建更新 | `/score/entry` | 默认 `PC-only` | 积分管理 | score.entry | 页面 `score:entry`,**批量录入 `/score/entries/batch` 也是 `score:entry`**(积分项 CRUD 才是 `score:manage`) ⟦修正 09-24:原文"写 score:manage"为英文原文笔误,与代码不符;GPT 二轮审查 P1-013 抓出⟧ | 集团内积分可见集合 |
| 读取/统计 | `/score/ranking` | `pages/ranking/index`、`pages/ranking/detail/index`、`pages/customer/detail/index` 客户下钻 | 积分管理 | score.ranking | `score:view` | 可见用户 |
| 账号增删改查 | `/system/user` | `PC-only` | 系统管理 | system.user | `system:user:*` | 组织管理员/用户管理范围 |
| 角色增删改查/授权 | `/system/role` | `PC-only` | 系统管理 | system.role | `system:role:*` | 当前集团/全局配置 |
| 岗位增删改查/规则绑定 | `/system/position` | `PC-only` | 系统管理 | system.position | `system:position:*` | 当前集团/组织配置 |
| 组织增删改查/管理员绑定 | `/system/org` | `PC-only` | 系统管理 | system.dept | `system:dept:view/edit` | 当前集团/组织树 |
| 配置增删改查 | `/system/config` | `PC-only` | 系统管理 | system.config | `system:config:view/edit` | 当前集团/系统配置 |
| 审计读取 | `/system/log` | `PC-only` | 系统管理 | system.log | `system:log:view` | 当前管理范围 |
| 读取已删除数据/详情/恢复/彻底删除(客户校验同名活跃卡/原负责人在册/公海无残留,彻底删除前校验发票回款激励指标日志阶段金额审批无关联;人员校验账号未占用/业务关联为零;文件删除先进回收站,保留期由 `file.recycle.retention.days` 控制(默认30天,0=不自动清理),恢复校验原文件夹/上传人/私有配额,彻底删除校验未被激励记录引用) | `/system/recycle` 回收站(已删除客户/已删除人员/已删除文件,搜索+分页+详情抽屉) | `PC-only` | 系统管理 | system.recycle | `system:recycle:view`(页面/列表/详情)+`system:recycle:restore`(恢复)+`system:recycle:purge`(彻底删除/清空文件回收站),默认仅系统管理员,其他角色由管理员在角色管理勾选 | 当前集团(客户/文件);人员为全局 |
| 集团只读查看/管理员编辑;仅系统无集团时管理员可创建(已有→400 SINGLE_GROUP_ONLY);编码不可改;唯一活跃集团不可禁用/删除 | `/system/group` 集团管理 | `PC-only` | 系统管理 | system.group | 读 `system:group:view`(迁移默认授予所有角色,只读);写 `system:group:add/edit/delete`(仅平台管理员,非 admin 持码也 403 ADMIN_ONLY) | 当前集团(单集团部署) |
| 权限点元数据(类型/父码/范围轴/scopeMode/adminOnly/requiresOrgAdmin/废弃/依赖),驱动矩阵标签、置灰与范围控件 | `/system/config` 权限中心 | `PC-only` | 系统管理 | system.permissionMeta | `system:menu:view`/`system:role:view`/`system:scope:grant` | 当前集团 |
| 字段级编辑;缺字段码 → 400 FIELD_PERM_REQUIRED | 客户编辑表单(注册日/最近开票日) | `PC-only` | 客户管理 | customer.fieldPermission | 功能码 `customer:edit` + 字段码 `customer:date:edit`/`customer:invoice-date:edit`(从属码,必须同授;继承客户编辑范围) | 继承 `customer:edit` 数据范围 |
| 规则增删改查 | `/system/rule` | `PC-only` | 系统管理 | system.rule | `system:rule:*` | 当前集团/系统配置 |
| 读取 | `/fabushi/book`(书目管理页, fabushi:book:view 门) | `pages/fabushi/index`、`pages/fabushi/book/index` | 法布施 | fabushi.browse | `fabushi:view`(+`fabushi:book:view` PC 页面码) | 社区全员可见(无行级范围档; 团队统计走 `fabushi:stats:view`) |
| PC 认知广场/详情/评论/木鱼/复诵/已读/发布/书目浏览/PDF 在线阅读(员工端)；我的觉醒与书架并入 shelf 页；管理页另按 book/content/stats 码 | `/fabushi/feed`、`/fabushi/library`、`/fabushi/detail/:id`、`/fabushi/read/:bookId`、`/fabushi/shelf` | `pages/fabushi/feed/index`、`pages/fabushi/detail/index`、`pages/fabushi/book/index`、`pages/fabushi/index` | 法布施 | fabushi.community | `fabushi:view`/`fabushi:create` | 社区全员可见 |
| 图片/音频/视频附件上传/展示; 手机本地文件经 H5 票据通道(`/mp-fabushi-uploader`, 短时票 scope=upload∧scene=fabushi, 主 JWT 不进 URL); 小程序选图后可放大查看、裁剪、标注(划线/方框/圈, 可选颜色与粗细, 可撤销、清空; 标注随裁剪区域一起导出, 落在区域外的不导出; 导出长边不超过 1600, 可用原图) | `/fabushi/feed` 发布/`/fabushi/detail/:id` | `pages/fabushi/upload/index`、`pages/fabushi/image-editor/index`、`pages/fabushi/detail/index`、`pages/fabushi/uploader/index` | 法布施 | fabushi.attachment | `fabushi:create` | 本人内容 |
| 章节树浏览/维护 | `/fabushi/book`(章节弹窗) | `pages/fabushi/book/index` | 法布施 | fabushi.section | 读 `fabushi:view`;写 `fabushi:book:manage` | 社区可见 |
| 我的觉醒三板块聚合/书架管理(想读·在读·已读完/置顶/分组/批量)/PDF 页码级进度/阅读记录/提醒设置/页码书签/阅读器版式(背景·缩放·对比度·裁边·单连续页·百分比) | `/fabushi/shelf`(我的觉醒/书架/记录/提醒)、`/fabushi/read/:bookId` | `pages/fabushi/index`(觉醒/书架页签)、`pages/fabushi/reader/index`、`pages/fabushi/settings/index`、`pages/fabushi/records/index`(阅读记录/打卡日历) | 法布施 | fabushi.reading | `fabushi:view` | 本人 |
| 三类上传：每日诵读（直接传/选书章节）、每日随施（免标题免书目）、再读一本（三级选书+章节自录）；评论/木鱼/复诵/提交书目 | PC `/fabushi/feed` 发布弹窗（`?scope=` 直达三通道）+ 书目管理页提交弹窗 | `pages/fabushi/upload/index`（`?scope=`） | 法布施 | fabushi.create | `fabushi:create` | 本人发布 |
| 书目审核/治理/软删(关联心得书架进度保留) | `/fabushi/book`(审核/驳回/停用/挂PDF/删除) | `PC-only` | 法布施 | fabushi.bookManage | `fabushi:book:manage` | — |
| 内容下架/恢复/治理 | `/fabushi/content`(下架/恢复留痕) | `PC-only` | 法布施 | fabushi.contentManage | `fabushi:content:manage` | — |
| 读取/统计 | `/fabushi/stats`(渐变 hero+图标 KPI+成员榜奖牌+部门进度+月度报告+类别热度+趋势) | `pages/fabushi/index`(工作台统计页签: 个人/团队/部门进度/月度简报) | 法布施 | fabushi.stats | `fabushi:stats:view`(独立数据范围档 fabushi/stats_view, 照激励拍板B模式; 月度导出 `fabushi:stats:export`) | 团队统计可见集(独立档) |
| **已下线（2026-11-22 裁决 D22）**：双端入口隐藏；接口冻结保留（`FabushiActivityController` 标注 `@Deprecated`），存量活动数据可查；权限码 `fabushi:activity:manage` 保留不回收 | ~~`/fabushi/shelf`(共读活动页签)~~ | — | 法布施 | fabushi.activity | `fabushi:view`(+`fabushi:activity:manage` 发起/结束) | 社区全员可见 |
| 认知广场三分区（每日诵读/每日随施/再读一本）+ 再读一本按书下钻（小程序“按书浏览”页）；朋友圈式信息流/详情/评论/木鱼/复诵/已读；发布/互动需 create | `/fabushi/feed`(认知广场) | `pages/fabushi/feed/index`、`pages/fabushi/detail/index`、`pages/fabushi/bybook/index` | 法布施 | fabushi.feed | `fabushi:view`/`fabushi:create` | 社区全员可见 |
| 权限诊断(用户/范围/epoch/权限码只读展示) | — | `pages/profile/diagnostic/index` | 个人中心 | profile.diagnostic | `authenticated` | 仅本人 |

> 共 92 个功能入口；完整界面动作 867 条见原子级探测「界面动作」。

### 8.2 字段级规格

关键表单字段（客户/审批）如下；完整 783 字段见附录 E 与登记册「字段规格」。

| 页面/表单 | 字段 | 标签/注释 | 类型 | 必填 | 校验 | 默认 | 权限 |
|---|---|---|---|---|---|---|---|
| 客户新增/编辑 | customer_name | 客户全称 | String | 是（按业务） | 非空/归一化查重 | — | customer:add/edit |
| 客户新增/编辑 | owner_id | 负责人 | Long | 是 | 在可管理范围 | 当前用户 | customer:add/edit |
| 客户新增/编辑 | dept_id | 部门 | Long | 是 | 在可管理范围 | 负责人部门 | customer:add/edit |
| 客户新增/编辑 | register_date | 注册日 | LocalDate | 否 | 需 customer:date:edit 才能改 | 当天 | 字段级 |
| 客户财务 | stage_amount | 阶段金额 | Decimal | 否 | 非负/阶段枚举 | — | finance:manage 等 |
| 审批提交 | approval_type | 审批类型 | String | 是 | claim/transfer/extend/storage | — | approval:submit |
| 审批提交 | reason | 申请原因 | String | 是 | 长度/非空 | — | approval:submit |
| 审批处理 | comment | 审批意见 | String | 否 | 长度 | — | approval:approve/reject |

### 8.3 页面状态

- 空态：列表无数据/筛选无结果；
- 加载态：首屏/分页/提交中；
- 错误态：400/403/404/500 的提示与恢复；
- 无权限态：菜单隐藏、按钮禁用、直达 403；
- 只读态：分享/查看权限下不可编辑；
- 草稿态：权限变化时保留输入并提示保存（D17 要求）；
- 权限变化态：WS/轮询刷新按钮，已打开表单不丢输入。

### 8.4 响应式/小程序

| 模块 | PC 页面数 | MP 页面数 | 说明 |
|---|---|---|---|
| 认证与账号 | 3 | 3 | 同后端/同权限，仅布局差异 |
| 工作台 | 1 | 1 | 同后端/同权限，仅布局差异 |
| 客户管理 | 18 | 14 | 同后端/同权限，仅布局差异 |
| 待办任务 | 2 | 2 | 同后端/同权限，仅布局差异 |
| 文件管理 | 9 | 9 | 同后端/同权限，仅布局差异 |
| 四项激励 | 13 | 11 | 同后端/同权限，仅布局差异 |
| 提醒管理 | 4 | 3 | 同后端/同权限，仅布局差异 |
| 审批管理 | 5 | 3 | 同后端/同权限，仅布局差异 |
| 公海管理 | 6 | 5 | 同后端/同权限，仅布局差异 |
| 统计分析 | 2 | 2 | 同后端/同权限，仅布局差异 |
| 积分管理 | 2 | 2 | 同后端/同权限，仅布局差异 |
| 系统管理 | 10 | 1 | 同后端/同权限，仅布局差异 |
| 法布施 | 11 | 10 | 同后端/同权限，仅布局差异 |
| 个人中心 | 6 | 6 | 同后端/同权限，仅布局差异 |
| 权限与范围 | 0 | 0 | 同后端/同权限，仅布局差异 |
| 跨模块/全局 | 0 | 0 | 同后端/同权限，仅布局差异 |

- 真机验收清单：登录、上传、web-view/PDF、tabBar、手势返回、弱网；当前 BLOCKED。

### 8.5 可访问性/文案

- 目标：WCAG 2.2 AA（未验收）；
- 键盘/焦点/对比度/读屏：未定义；
- 文案风格：错误提示中性（账号或密码错误），不泄露对象存在性；
- 国际化：单语言（中文），未定义。

---

## 9. 分析与实验

### 9.1 事件字典

| 事件 | 触发 | 属性 | 用途 | Owner |
|---|---|---|---|---|
| —（未定义） | — | — | 当前代码/文档未发现埋点定义；登记 Q-ANALYTICS-001 | 产品/技术 |

### 9.2 指标/漏斗

- 北极星指标：客户资源公司化（负责人制/保护期/公海回收覆盖率）。
- 护栏指标：越权 0、审批重复处理 0、列表/统计/导出口径一致率 100%。

| 模块 | 指标 |
|---|---|
| 认证与账号 | 登录成功率/失败限流 |
| 工作台 | 首屏 P95/待办计数一致 |
| 客户管理 | 新建成功/保护期正确/重名拦截 |
| 待办任务 | 完成率/逾期率/角标一致 |
| 文件管理 | 越权 0/回收站恢复 |
| 四项激励 | 计分一致/已读排行一致 |
| 提醒管理 | 提醒生成/处理/去重 |
| 审批管理 | 覆盖率/重复处理 0/执行成功 |
| 公海管理 | 释放/捞取/超时解锁 |
| 统计分析 | 列表/统计/导出一致 |
| 积分管理 | 录入/排行/导出 |
| 系统管理 | 配置生效/审计 |
| 法布施 | 发布/阅读/统计 |
| 个人中心 | 权限入口一致 |
| 权限与范围 | ≤1s/越权 0 |
| 跨模块/全局 | P1 清零/追溯完整 |

### 9.3 实验设计

- 无 A/B 实验；单集团部署，按版本发布/灰度（发布受 DEC-042 约束）。

---

## 10. 发布与运营

### 10.1 发布计划

| 阶段 | 范围 | 时间 | 回滚 | Owner |
|---|---|---|---|---|
| 全量 | 生产 | 未授权（DEC-042 blocked） | 未定义 | dongjun |

### 10.2 特性开关

| 开关 | 默认 | 作用 | 清理计划 |
|---|---|---|---|
| —（未发现） | — | 代码/配置中未索引到特性开关 | — |

### 10.3 监控/告警

| 指标 | 阈值 | 告警 | 处理 |
|---|---|---|---|
| 健康检查 `/actuator/health` | 非 UP | 未接告警 | 人工/容器重启（生产未授权） |
| 登录失败率 | 5 次/用户名、20 次/IP/15 分钟 | 限流 | 提示/封禁策略 |
| 权限刷新延迟 | 目标 ≤1s | 未接告警 | WS/轮询排查 |

### 10.4 回滚

- 触发条件：发布后 P1/P0 故障、迁移失败、权限越权。
- 回滚步骤：应用回滚 + Flyway 兼容（前向迁移）；数据回滚未定义。
- 验证：健康检查、登录、客户列表、审批、文件下载。
- 当前：生产未授权，发布/回滚均 BLOCKED。

### 10.5 支持/培训

- FAQ/培训材料/支持入口/升级路径：未定义（待补）。

---

## 11. 风险 / 假设 / 开放问题 / 决策

### 11.1 RAID

| 类型 | 内容 | 影响 | 缓解 | Owner | 状态 |
|---|---|---|---|---|---|
| Risk | 审批列表范围可能失效 | 仅当权限配置/开关能产生NONE范围且用户无参与记录；详情仍需另查 | 在允许配置下复现列表/统计是否返回跨用户记录；修复需基于明确权限语义 | dongjun | 静态确认语义冲突/需运行复现 |
| Risk | 私有文件空间边界与用户原始需求需核对 | 与“仅上传者本人，admin不看他人private”原始口径冲突；需对照完整权限分支 | 按上传者、普通用户、管理员、授权对象构造读写矩阵并确认需求优先级 | dongjun | 规格冲突/需运行验收 |
| Risk | 权限撤销对既发H5上传票的生效时效 | 若短时票据在撤权后仍可使用则形成授权残留窗口 | 签票后撤销权限，测票据拒绝时间与上传副作用，和业务≤1秒要求对照 | dongjun | 静态+待运行验证 |
| Risk | 法布施章节树未检查书目状态 | pending/disabled书目ID可读章节元数据的可能性 | 普通用户请求pending/disabled bookId，要求状态门一致 | dongjun | 静态事实已核/接口未跑 |
| Risk | 法布施书目审核动作未限制前态 | 非法状态跳转/并发治理操作需状态机规格确认 | 定义允许迁移矩阵并验证并发条件更新与审计 | dongjun | 规格待裁决 |
| Risk | 激励阅读统计固定最多100人 | 成员超过100时列表/排行可能截断 | 补总人数/分页或明确产品上限并用101人验证 | dongjun | 静态事实已核 |
| Risk | 激励个人排行的数据范围文档/代码矛盾 | 可能是后续范围令变更，需追溯2026-11-04之后的有效决定 | 确认最新裁决；用跨部门未分享记录对比预期排行 | dongjun | 需求冲突待裁决 |
| Risk | 公海配置创建API服务端约束较UI弱 | 调用API可绕过前端必填 | 接口负例验证并确认允许的默认值/字段约束 | dongjun | 静态差异已登记 |
| Risk | 接口守卫白名单陈旧 2 条 | 白名单与实际守卫不一致；后续端点漏挂的真实告警会被噪声淹没。不影响当前端点覆盖。 | 移除两条白名单并复跑脚本；把“陈旧白名单=0”纳入提交前检查。 | dongjun | 已修复（2026-11-28） |
| Risk | 旧式 native SQL 豁免 4 个文件（不带处数） | 以后在这些文件里新增原生 SQL 不会被追问，租户/范围拦截可能静默失效。 | 逐步改为 `native-sql-audit[N]:` 并核对处数；优先处理 RecycleService（4 处）。 | dongjun | 已修复（2026-11-28） |
| Risk | quality-gate 诊断 N/A 仍可能 PASS | 诊断缺失被当成通过；与项目“诊断缺失不能算通过”口径冲突 | 加 STRICT_DIAG=1（N/A→BLOCKED）或交付档默认阻断；先 WARN 观察 | dongjun | 已核实/待修（治理） |
| Risk | 原子级探测工作簿权限列错位 | 146/351 与源码注解不符，会误导接口权限文档 | 按 @PreAuthorize 重新提取并回填；原表备份为 pre-permfix | dongjun | 已修复（2026-11-28） |
| Dependency | 测试环境/测试账号不可达 | L4 无法验收 | 恢复环境或授权测试写操作 | dongjun | open |
| Dependency | Sonar/VS Code 桥不可用 | 质量门禁证据缺失 | 认证/修复桥 | dongjun | open |

### 11.2 开放问题

| ID | 问题 | 需要谁 | 截止 | 状态 |
|---|---|---|---|---|
| Q-015 | 七档业务范围与代码映射 | 产品/技术 | 待定 | open |
| Q-030 | 归档客户手动释放入公海 | 产品/技术 | 待定 | open |
| Q-036 | 客户跟进日志关联待办跨端差异 | 产品/技术 | 待定 | open |
| Q-ANALYTICS-001 | 埋点/事件字典未定义 | 产品/技术 | 待定 | open |
| Q-ENV-001 | L4 测试环境不可达 | 运维/技术 | 待定 | blocked |

### 11.3 决策记录

| ID | 决策 | 依据 | 影响 | 日期 | 决策人 |
|---|---|---|---|---|---|
| DEC-AIGICRM-001 | 法布施章节树未复用书目状态门 | FabushiBookService.java:detail… | 2 | — | dongjun |
| DEC-AIGICRM-002 | 法布施书目审核状态迁移未定义/未限制 | FabushiBookController.java:/ap… | 2 | — | dongjun |
| DEC-AIGICRM-003 | 激励阅读统计的成员上限 | IncentiveController.java:/read… | 1 | — | dongjun |
| DEC-AIGICRM-004 | 个人排行规格与当前范围过滤实现不一致 | REQUIREMENTS.md §30；docs/busin… | 1 | — | dongjun |
| DEC-AIGICRM-005 | 激励查询分享制与组织范围查询实现冲突 | docs/business/incentive.md §3；… | 1 | — | dongjun |
| DEC-AIGICRM-006 | 公海编辑与客户编辑权限双门 | unified-feature-manifest.md:se… | 1 | — | dongjun |
| DEC-AIGICRM-007 | 公海池配置API校验弱于管理界面 | SeaController.java:/configs；Se… | 1 | — | dongjun |
| DEC-AIGICRM-008 | 公海管理员隐式权限注释与执行不一致 | SeaConfigService.java:hasPoolP… | 2 | — | dongjun |
| DEC-AIGICRM-009 | 公海删除文档权限码过期 | docs/business/customer-lifecyc… | 1 | — | dongjun |
| DEC-AIGICRM-010 | 全系统源基线 | docs/REQUIREMENTS.md；docs/unif… | 0 | — | dongjun |
| DEC-AIGICRM-011 | 客户新增表单 | 当前PC Vue与CustomerController/Cu… | 1 | — | dongjun |
| DEC-AIGICRM-012 | 客户别名/集团名语义 | BizCustomer与BasicSection.vue | 2 | — | dongjun |
| DEC-AIGICRM-013 | 客户保护期规则 | REQUIREMENTS.md §5；customer-li… | 4 | — | dongjun |
| DEC-AIGICRM-014 | 客户状态建模 | BizCustomer.status/protectionS… | 2 | — | dongjun |
| DEC-AIGICRM-015 | 七档业务范围与代码映射 | 用户业务口径；docs/business/visibilit… | 8 | — | dongjun |
| DEC-AIGICRM-016 | 权限变化时限 | 用户口径 + 20261127-p4-perm-config… | 3 | — | dongjun |
| DEC-AIGICRM-017 | 小程序已打开页面权限撤销响应 | 用户口径第2/9/10条；utils/permission-… | 5 | — | dongjun |
| DEC-AIGICRM-018 | 文件中心H5上传票的权限撤销时效 | 用户原需求第2/10条（权限≤1秒含已打开页面/动作）；Fi… | 2 | — | dongjun |
| DEC-AIGICRM-019 | 文件授权与private | 用户口径；FileGrantController.java；… | 5 | — | dongjun |
| DEC-AIGICRM-020 | private空间读取隔离 | user-decision | 6 | 2026-11-27 | dongjun |
| DEC-AIGICRM-021 | 客户财务阶段录入与历史台账 | unified-feature-manifest.md cu… | 1 | — | dongjun |
| DEC-AIGICRM-022 | 任务管理端权限与文档版本 | docs/business/task.md §1；unifi… | 1 | — | dongjun |
| DEC-AIGICRM-023 | 任务列表admin默认范围与规格不一致 | docs/business/task.md §2；TaskS… | 2 | — | dongjun |
| DEC-AIGICRM-024 | 审批空范围下列表/统计可能失去过滤 | ApprovalService.java:95-123,89… | 2 | — | dongjun |
| DEC-AIGICRM-025 | 积分排行数据范围三份规格口径不一致 | docs/REQUIREMENTS.md:35,50；doc… | 1 | — | dongjun |
| DEC-AIGICRM-026 | 财务数据录入载体 | docs/business/finance.md + Biz… | 1 | — | dongjun |
| DEC-AIGICRM-027 | 激励分类与客户开发类型 | docs/business/incentive.md + B… | 2 | — | dongjun |
| DEC-AIGICRM-028 | 法布施专项规格裁决与实现 | 03-阶段/02-需求/REQUIREMENT-DELTA-… | 10 | — | dongjun |
| DEC-AIGICRM-029 | 法布施未完成/未实测项 | docs/fabushi-business-complete… | 3 | — | dongjun |
| DEC-AIGICRM-030 | 归档客户手动释放入公海 | CustomerController.java:439-46… | 4 | — | dongjun |
| DEC-AIGICRM-031 | 规格版本/更新时间 | docs/REQUIREMENTS.md:43, §5/§6… | 0 | — | dongjun |
| DEC-AIGICRM-032 | 导入模板与客户主档规则不一致 | CustomerController.java:/impor… | 1 | — | dongjun |
| DEC-AIGICRM-033 | 客户/公海导入超限后的部分提交 | ImportGuard.java:MAX_IMPORT_RO… | 2 | — | dongjun |
| DEC-AIGICRM-034 | 公海导入缺少注册日兜底告警 | SeaImportListener.java:invoke/… | 1 | — | dongjun |
| DEC-AIGICRM-035 | 客户导出结果上限 | CustomerQueryService.java:EXPO… | 1 | — | dongjun |
| DEC-AIGICRM-036 | 客户跟进日志关联待办跨端差异 | aigicrm-ui/src/views/customer/… | 3 | — | dongjun |
| DEC-AIGICRM-037 | 客户跟进记录长度校验 | pages/customer/log/index.js MA… | 1 | — | dongjun |
| DEC-AIGICRM-038 | 工作台跨端范围与权限诊断覆盖 | docs/系统操作说明.md §3；docs/unified… | 3 | — | dongjun |
| DEC-AIGICRM-039 | 找回密码账号枚举口径 | docs/business/security-auth.md… | 1 | — | dongjun |
| DEC-AIGICRM-040 | 找回密码密码规则手册过期 | docs/系统操作说明.md:56；PasswordPoli… | 2 | — | dongjun |
| DEC-AIGICRM-041 | 已知不纳入范围 | docs/REQUIREMENTS.md §6；法布施需求变… | 0 | — | dongjun |
| DEC-AIGICRM-042 | 生产与发布约束 | 用户提供当前业务口径；项目AGENTS.md；中央P4执行报… | 0 | — | dongjun |

---

## 12. 追溯矩阵（RTM）

### 12.1 条款级 RTM（106 条）

| REQ-ID | FEAT 数 | Feature（前4） | 接口数 | 接口（前2） | 表 | 锚点数 | 锚点样例 | 测试/证据 | 状态 |
|---|---|---|---|---|---|---|---|---|---|
| REQ-AIGICRM-requirements-S01 | 9 | customer.list, customer.detail, customer.edit, customer.share 等 | 37 | /api/auth/login, /api/auth/info | biz_customer | 30 | aigicrm-backend/src/main/java/com/aigicrm/module/customer/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-requirements-S02 | 4 | system.role, system.user, system.permissionMeta, system.dept | 24 | /api/system/perm-center/meta, /api/system/perm-center/preview |  | 17 | aigicrm-backend/src/main/java/com/aigicrm/module/system/cont… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-requirements-S03 | 65 | customer.list, customer.detail, customer.add, customer.edit 等 | 259 | /api/approval/config/list, /api/approval/config/ | biz_customer, biz_approval, biz_approval_node, biz_sea_pool, biz_sea_config, biz_customer_log | 148 | aigicrm-backend/src/main/java/com/aigicrm/module/customer/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-requirements-S04 | 9 | customer.list, customer.release, sea.claim, approval.submit 等 | 0 |  | biz_approval, biz_approval_node | 28 | aigicrm-backend/src/main/java/com/aigicrm/module/customer/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-requirements-S05 | 4 | customer.finance, customer.edit, customer.detail, reminder.expiring | 0 |  | biz_customer_stage_amount, biz_customer | 20 | aigicrm-backend/src/main/java/com/aigicrm/module/customer/en… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-requirements-S06 | 5 | sea.list, sea.claim, sea.delete, dashboard.view 等 | 26 | /api/sea/list, /api/sea/statistics | biz_sea_pool | 18 | aigicrm-backend/src/main/java/com/aigicrm/module/sea/control… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-requirements-S07 | 0 |  | 0 |  |  | 0 | — | L2 静态；L3/L4 待补 | 未链接 |
| REQ-AIGICRM-approval-S01 | 3 | approval.submit, approval.list, approval.detail | 7 | /api/approval/list, /api/approval/{id} | biz_approval, biz_approval_node | 11 | aigicrm-backend/src/main/java/com/aigicrm/module/approval/en… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-approval-S02 | 3 | approval.submit, approval.approve, approval.reject | 7 | /api/approval/list, /api/approval/{id} | biz_approval, biz_approval_node | 9 | aigicrm-backend/src/main/java/com/aigicrm/module/approval/en… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-approval-S03 | 3 | approval.approve, approval.reject, approval.detail | 7 | /api/approval/list, /api/approval/{id} | biz_approval, biz_approval_node | 7 | aigicrm-backend/src/main/java/com/aigicrm/module/approval/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-approval-S04 | 4 | customer.transfer, customer.release, sea.claim, approval.approve | 7 | /api/approval/list, /api/approval/{id} | biz_approval, biz_approval_node | 15 | aigicrm-backend/src/main/java/com/aigicrm/module/approval/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-approval-S05 | 3 | approval.submit, approval.approve, file.upload | 7 | /api/approval/list, /api/approval/{id} | biz_approval, biz_approval_node | 11 | aigicrm-backend/src/main/java/com/aigicrm/module/approval/en… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-approval-S06 | 3 | approval.submit, sea.claim, customer.transfer | 7 | /api/approval/list, /api/approval/{id} | biz_approval, biz_approval_node | 12 | aigicrm-backend/src/main/java/com/aigicrm/module/approval/en… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-approval-S07 | 3 | approval.list, approval.detail, system.permissionMeta | 9 | /api/approval/list, /api/approval/{id} |  | 10 | aigicrm-backend/src/main/java/com/aigicrm/module/approval/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-customer-lifecycle-S01 | 4 | customer.delete, customer.release, customer.list, system.recycle | 75 | /api/customer/list, /api/customer/list/counts-by-filter |  | 13 | aigicrm-backend/src/main/java/com/aigicrm/module/customer/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-customer-lifecycle-S02 | 3 | customer.list, customer.detail, reminder.expiring | 45 | /api/customer/list, /api/customer/list/counts-by-filter |  | 13 | aigicrm-backend/src/main/java/com/aigicrm/module/customer/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-customer-lifecycle-S03 | 2 | customer.add, customer.edit | 38 | /api/customer/list, /api/customer/list/counts-by-filter | biz_customer | 12 | aigicrm-ui/src/views/customer/add.vue | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-customer-lifecycle-S04 | 5 | customer.detail, customer.edit, customer.finance, reminder.expiring 等 | 45 | /api/customer/list, /api/customer/list/counts-by-filter | biz_customer, biz_customer_stage_amount | 21 | aigicrm-backend/src/main/java/com/aigicrm/module/customer/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-customer-lifecycle-S05 | 3 | approval.submit, approval.approve, customer.edit | 45 | /api/approval/list, /api/approval/{id} | biz_approval, biz_approval_node, biz_customer | 16 | aigicrm-backend/src/main/java/com/aigicrm/module/approval/en… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-customer-lifecycle-S06 | 2 | reminder.expiring, reminder.list | 8 | /api/reminder/expiring-list, /api/reminder/list |  | 5 | aigicrm-backend/src/main/java/com/aigicrm/module/reminder/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-customer-lifecycle-S07 | 7 | sea.list, sea.claim, sea.delete, sea.config 等 | 11 | /api/sea/list, /api/sea/statistics | biz_sea_pool, biz_sea_config | 23 | aigicrm-backend/src/main/java/com/aigicrm/module/sea/control… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-customer-lifecycle-S08 | 3 | customer.transfer, approval.submit, approval.approve | 7 | /api/approval/list, /api/approval/{id} | biz_approval, biz_approval_node | 10 | aigicrm-backend/src/main/java/com/aigicrm/module/approval/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-customer-lifecycle-S09 | 1 | customer.share | 0 |  |  | 1 | aigicrm-miniprogram/pages/customer/share/index.js | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-customer-lifecycle-S10 | 2 | customer.edit, customer.release | 38 | /api/customer/list, /api/customer/list/counts-by-filter | biz_customer | 9 | aigicrm-backend/src/main/java/com/aigicrm/module/customer/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-file-center-S01 | 8 | file.list, file.upload, file.download, file.delete 等 | 41 | /api/file/download-token, /api/file/folders |  | 14 | aigicrm-ui/src/router/index.js | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-file-center-S02 | 2 | file.permConfig, file.folderManage | 38 | /api/file/download-token, /api/file/folders |  | 10 | aigicrm-backend/src/main/java/com/aigicrm/module/file/contro… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-file-center-S04 | 3 | approval.list, approval.submit, approval.approve | 0 |  | biz_approval, biz_approval_node | 11 | aigicrm-backend/src/main/java/com/aigicrm/module/approval/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-file-center-S05 | 3 | system.user, system.role, system.dept | 22 | /api/system/depts/tree, /api/system/depts/ |  | 13 | aigicrm-backend/src/main/java/com/aigicrm/module/system/cont… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-file-center-S06 | 3 | approval.list, approval.submit, approval.approve | 0 |  | biz_approval, biz_approval_node | 11 | aigicrm-backend/src/main/java/com/aigicrm/module/approval/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-file-center-S07 | 2 | file.download, file.share | 0 |  |  | 1 | aigicrm-miniprogram/pages/files/index.js | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-file-center-S08 | 2 | file.upload, incentive.upload | 0 |  |  | 4 | aigicrm-miniprogram/pages/files/index.js | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-finance-S01 | 2 | customer.finance, customer.detail | 38 | /api/customer/list, /api/customer/list/counts-by-filter | biz_customer_stage_amount | 11 | aigicrm-backend/src/main/java/com/aigicrm/module/customer/en… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-finance-S02 | 2 | customer.finance, customer.detail | 38 | /api/customer/list, /api/customer/list/counts-by-filter | biz_customer_stage_amount | 11 | aigicrm-backend/src/main/java/com/aigicrm/module/customer/en… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-finance-S03 | 2 | customer.finance, statistics.dashboard | 0 |  | biz_customer_stage_amount | 12 | aigicrm-backend/src/main/java/com/aigicrm/module/customer/en… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-finance-S04 | 3 | reminder.list, reminder.expiring, reminder.process | 7 | /api/reminder/expiring-list, /api/reminder/list |  | 5 | aigicrm-backend/src/main/java/com/aigicrm/module/reminder/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-finance-S05 | 5 | customer.list, customer.detail, customer.edit, customer.finance 等 | 38 | /api/customer/list, /api/customer/list/counts-by-filter | biz_customer, biz_customer_stage_amount | 20 | aigicrm-backend/src/main/java/com/aigicrm/module/customer/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-incentive-S01 | 2 | incentive.search, incentive.upload | 19 | /api/incentive/categories, /api/incentive/categories |  | 7 | aigicrm-backend/src/main/java/com/aigicrm/module/incentive/c… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-incentive-S02 | 3 | incentive.upload, incentive.recordEdit, incentive.recordDelete | 0 |  |  | 4 | aigicrm-ui/src/router/index.js | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-incentive-S03 | 4 | file.list, file.upload, file.download, incentive.upload | 3 | /api/file/upload-ticket, /api/file/upload/h5 |  | 4 | aigicrm-ui/src/router/index.js | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-incentive-S04 | 3 | incentive.search, incentive.markRead, incentive.readStats | 19 | /api/incentive/categories, /api/incentive/categories |  | 6 | aigicrm-backend/src/main/java/com/aigicrm/module/incentive/c… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-incentive-S05 | 2 | incentive.stats, incentive.personRank | 0 |  |  | 7 | aigicrm-backend/src/main/java/com/aigicrm/module/incentive/c… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-incentive-S06 | 4 | incentive.search, incentive.upload, incentive.recordEdit, incentive.recordDelete | 19 | /api/incentive/categories, /api/incentive/categories |  | 8 | aigicrm-backend/src/main/java/com/aigicrm/module/incentive/c… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-incentive-S07 | 2 | incentive.upload, file.upload | 0 |  |  | 4 | aigicrm-ui/src/router/index.js | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-invariants-S02 | 5 | sea.list, sea.claim, sea.delete, customer.edit 等 | 11 | /api/sea/list, /api/sea/statistics | biz_sea_pool, biz_customer | 17 | aigicrm-backend/src/main/java/com/aigicrm/module/sea/control… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-invariants-S03 | 4 | sea.list, sea.claim, sea.delete, customer.delete | 11 | /api/sea/list, /api/sea/statistics | biz_sea_pool | 14 | aigicrm-backend/src/main/java/com/aigicrm/module/sea/control… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-invariants-S04 | 3 | customer.list, customer.detail, customer.edit | 0 |  | biz_customer | 14 | aigicrm-backend/src/main/java/com/aigicrm/module/customer/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-invariants-S05 | 2 | statistics.dashboard, statistics.customerRankings | 0 |  |  | 6 | aigicrm-ui/src/router/index.js | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-invariants-S06 | 5 | customer.list, customer.detail, customer.edit, reminder.process 等 | 7 | /api/reminder/expiring-list, /api/reminder/list | biz_customer | 18 | aigicrm-backend/src/main/java/com/aigicrm/module/customer/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-invariants-S07 | 1 | system.log | 2 | /api/system/logs/, /api/system/logs/counts |  | 5 | aigicrm-backend/src/main/java/com/aigicrm/module/system/cont… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-invariants-S08 | 0 |  | 0 |  |  | 0 | — | L2 静态；L3/L4 待补 | 未链接 |
| REQ-AIGICRM-invariants-S10 | 0 |  | 0 |  |  | 0 | — | L2 静态；L3/L4 待补 | 未链接 |
| REQ-AIGICRM-invariants-S11 | 3 | system.user, system.role, system.dept | 22 | /api/system/depts/tree, /api/system/depts/ |  | 13 | aigicrm-backend/src/main/java/com/aigicrm/module/system/cont… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-invariants-S12 | 5 | sea.list, sea.claim, sea.delete, dashboard.view 等 | 26 | /api/sea/list, /api/sea/statistics | biz_sea_pool | 20 | aigicrm-backend/src/main/java/com/aigicrm/module/sea/control… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-invariants-S14 | 0 |  | 0 |  |  | 0 | — | L2 静态；L3/L4 待补 | 未链接 |
| REQ-AIGICRM-invariants-S15 | 0 |  | 0 |  |  | 0 | — | L2 静态；L3/L4 待补 | 未链接 |
| REQ-AIGICRM-invariants-S16 | 0 |  | 0 |  |  | 0 | — | L2 静态；L3/L4 待补 | 未链接 |
| REQ-AIGICRM-invariants-S17 | 0 |  | 0 |  |  | 0 | — | L2 静态；L3/L4 待补 | 未链接 |
| REQ-AIGICRM-invariants-S18 | 3 | file.list, file.upload, file.download | 3 | /api/file/upload-ticket, /api/file/upload/h5 |  | 3 | aigicrm-ui/src/router/index.js | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-reminder-S01 | 3 | reminder.list, reminder.expiring, reminder.notification | 7 | /api/reminder/expiring-list, /api/reminder/list |  | 5 | aigicrm-backend/src/main/java/com/aigicrm/module/reminder/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-reminder-S02 | 2 | reminder.notification, reminder.list | 0 |  |  | 5 | aigicrm-backend/src/main/java/com/aigicrm/module/reminder/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-reminder-S03 | 2 | reminder.process, reminder.list | 0 |  |  | 5 | aigicrm-miniprogram/pages/reminder/index.js | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-reminder-S04 | 5 | customer.list, customer.detail, customer.edit, reminder.list 等 | 0 |  | biz_customer | 18 | aigicrm-backend/src/main/java/com/aigicrm/module/customer/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-reminder-S05 | 3 | reminder.list, reminder.expiring, reminder.process | 0 |  |  | 5 | aigicrm-backend/src/main/java/com/aigicrm/module/reminder/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-reminder-S06 | 5 | customer.list, customer.detail, customer.edit, reminder.expiring 等 | 0 |  | biz_customer | 18 | aigicrm-backend/src/main/java/com/aigicrm/module/customer/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-reminder-S07 | 3 | customer.list, customer.detail, customer.edit | 0 |  | biz_customer | 14 | aigicrm-backend/src/main/java/com/aigicrm/module/customer/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-score-S01 | 1 | score.entry | 9 | /api/score/items, /api/score/items/{id} |  | 3 | aigicrm-backend/src/main/java/com/aigicrm/module/score/contr… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-score-S02 | 1 | score.entry | 9 | /api/score/items, /api/score/items/{id} |  | 3 | aigicrm-backend/src/main/java/com/aigicrm/module/score/contr… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-score-S03 | 1 | score.ranking | 9 | /api/score/items, /api/score/items/{id} |  | 6 | aigicrm-backend/src/main/java/com/aigicrm/module/score/contr… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-score-S04 | 5 | customer.list, customer.detail, customer.edit, score.ranking 等 | 9 | /api/score/items, /api/score/items/{id} | biz_customer | 18 | aigicrm-backend/src/main/java/com/aigicrm/module/customer/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-security-auth-S01 | 1 | auth.login | 11 | /api/auth/login, /api/auth/info |  | 6 | aigicrm-backend/src/main/java/com/aigicrm/module/auth/contro… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-security-auth-S02 | 2 | auth.passwordRecovery, auth.profile | 9 | /api/auth/login, /api/auth/info |  | 11 | aigicrm-backend/src/main/java/com/aigicrm/module/auth/contro… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-security-auth-S03 | 2 | auth.currentUser, auth.login | 11 | /api/auth/login, /api/auth/info |  | 8 | aigicrm-backend/src/main/java/com/aigicrm/module/auth/contro… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-security-auth-S04 | 2 | auth.login, auth.profile | 11 | /api/auth/login, /api/auth/info |  | 11 | aigicrm-backend/src/main/java/com/aigicrm/module/auth/contro… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-security-auth-S05 | 0 |  | 0 |  |  | 0 | — | L2 静态；L3/L4 待补 | 未链接 |
| REQ-AIGICRM-system-admin-S01 | 1 | system.user | 7 | /api/system/users/, /api/system/users/{id} |  | 5 | aigicrm-backend/src/main/java/com/aigicrm/module/system/cont… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-system-admin-S02 | 3 | system.role, system.permissionMeta, system.rule | 13 | /api/system/perm-center/meta, /api/system/perm-center/preview |  | 13 | aigicrm-backend/src/main/java/com/aigicrm/module/system/cont… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-system-admin-S03 | 1 | system.dept | 8 | /api/system/depts/tree, /api/system/depts/ |  | 5 | aigicrm-backend/src/main/java/com/aigicrm/module/system/cont… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-system-admin-S04 | 1 | system.position | 8 | /api/system/positions/, /api/system/positions/ |  | 5 | aigicrm-backend/src/main/java/com/aigicrm/module/system/cont… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-system-admin-S05 | 4 | sea.list, sea.claim, sea.delete, system.recycle | 48 | /api/file/recycle/files, /api/file/recycle/folders | biz_sea_pool | 16 | aigicrm-backend/src/main/java/com/aigicrm/module/sea/control… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-system-admin-S06 | 1 | system.config | 43 | /api/approval/config/list, /api/approval/config/ |  | 5 | aigicrm-backend/src/main/java/com/aigicrm/module/system/cont… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-task-S01 | 2 | task.view, task.manage | 0 |  |  | 3 | aigicrm-ui/src/router/index.js | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-task-S02 | 1 | task.view | 0 |  |  | 3 | aigicrm-ui/src/router/index.js | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-task-S03 | 1 | task.manage | 0 |  |  | 1 | aigicrm-miniprogram/pages/task/index.js | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-task-S04 | 2 | dashboard.view, task.view | 15 | /api/statistics/dashboard, /api/statistics/daily-stats |  | 8 | aigicrm-ui/src/views/dashboard/index.vue | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-task-S05 | 0 |  | 0 |  |  | 0 | — | L2 静态；L3/L4 待补 | 未链接 |
| REQ-AIGICRM-visibility-S01 | 3 | system.role, system.permissionMeta, system.user | 16 | /api/system/perm-center/meta, /api/system/perm-center/preview |  | 13 | aigicrm-backend/src/main/java/com/aigicrm/module/system/cont… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-visibility-S02 | 2 | system.group, system.dept | 12 | /api/system/depts/tree, /api/system/depts/ |  | 7 | aigicrm-backend/src/main/java/com/aigicrm/module/system/cont… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-visibility-S03 | 2 | customer.transfer, customer.share | 0 |  |  | 4 | aigicrm-backend/src/main/java/com/aigicrm/module/approval/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-visibility-S04 | 6 | customer.list, file.list, reminder.list, approval.list 等 | 22 | /api/file/upload-ticket, /api/file/upload/h5 |  | 22 | aigicrm-backend/src/main/java/com/aigicrm/module/customer/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-visibility-S05 | 0 |  | 0 |  |  | 0 | — | L2 静态；L3/L4 待补 | 未链接 |
| REQ-AIGICRM-fabushi-business-completeness-20261117-S01 | 5 | reminder.list, reminder.expiring, reminder.process, fabushi.community 等 | 9 | /api/fabushi/posts/{id}/recitations/, /api/fabushi/posts/{id}/recitations/ |  | 17 | aigicrm-backend/src/main/java/com/aigicrm/module/reminder/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-fabushi-business-completeness-20261117-S02 | 0 |  | 0 |  |  | 0 | — | L2 静态；L3/L4 待补 | 未链接 |
| REQ-AIGICRM-fabushi-business-completeness-20261117-S03 | 3 | file.list, file.upload, file.download | 3 | /api/file/upload-ticket, /api/file/upload/h5 |  | 3 | aigicrm-ui/src/router/index.js | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-fabushi-business-completeness-20261117-S04 | 3 | fabushi.browse, fabushi.feed, fabushi.reading | 47 | /api/fabushi/books/, /api/fabushi/books/{id} |  | 17 | aigicrm-backend/src/main/java/com/aigicrm/module/fabushi/con… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-fabushi-business-completeness-20261117-S05 | 4 | file.list, file.upload, file.download, fabushi.bookManage | 13 | /api/fabushi/books/, /api/fabushi/books/{id} |  | 6 | aigicrm-ui/src/router/index.js | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-fabushi-business-completeness-20261117-S06 | 5 | customer.list, customer.detail, customer.edit, fabushi.create 等 | 45 | /api/customer/list, /api/customer/list/counts-by-filter | biz_customer | 23 | aigicrm-backend/src/main/java/com/aigicrm/module/customer/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S01 | 3 | dashboard.view, fabushi.create, fabushi.feed | 22 | /api/fabushi/posts/{id}/recitations/, /api/fabushi/posts/{id}/recitations/ |  | 16 | aigicrm-ui/src/views/dashboard/index.vue | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S02 | 4 | fabushi.browse, fabushi.feed, fabushi.reading, fabushi.create | 47 | /api/fabushi/books/, /api/fabushi/books/{id} |  | 19 | aigicrm-backend/src/main/java/com/aigicrm/module/fabushi/con… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S03 | 5 | file.list, file.upload, file.download, fabushi.community 等 | 2 | /api/fabushi/posts/{id}/recitations/, /api/fabushi/posts/{id}/recitations/ |  | 15 | aigicrm-ui/src/router/index.js | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S04 | 5 | approval.list, approval.submit, approval.approve, fabushi.feed 等 | 14 | /api/approval/list, /api/approval/{id} | biz_approval, biz_approval_node | 20 | aigicrm-backend/src/main/java/com/aigicrm/module/approval/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S05 | 5 | reminder.list, reminder.expiring, reminder.process, fabushi.stats 等 | 12 | /api/fabushi/books/{bookId}/sections/, /api/fabushi/books/{bookId}/sections/ |  | 13 | aigicrm-backend/src/main/java/com/aigicrm/module/reminder/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S06 | 4 | sea.list, sea.claim, sea.delete, fabushi.reading | 11 | /api/sea/list, /api/sea/statistics | biz_sea_pool | 17 | aigicrm-backend/src/main/java/com/aigicrm/module/sea/control… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S07 | 4 | fabushi.browse, fabushi.feed, fabushi.reading, fabushi.community | 47 | /api/fabushi/books/, /api/fabushi/books/{id} |  | 17 | aigicrm-backend/src/main/java/com/aigicrm/module/fabushi/con… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S08 | 5 | reminder.list, reminder.expiring, reminder.process, fabushi.reading 等 | 9 | /api/fabushi/posts/{id}/recitations/, /api/fabushi/posts/{id}/recitations/ |  | 16 | aigicrm-backend/src/main/java/com/aigicrm/module/reminder/co… | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S09 | 1 | fabushi.reading | 0 |  |  | 7 | aigicrm-miniprogram/pages/fabushi/bybook/index.js | L2 静态；L3/L4 待补 | PARTIAL |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S10 | 5 | reminder.list, reminder.expiring, reminder.process, fabushi.create 等 | 14 | /api/fabushi/posts/{id}/recitations/, /api/fabushi/posts/{id}/recitations/ |  | 14 | aigicrm-backend/src/main/java/com/aigicrm/module/reminder/co… | L2 静态；L3/L4 待补 | PARTIAL |

### 12.2 行为级 RTM（56 条）

| REQ-ID | 页面/入口 | 接口数 | 接口（前2） | 表 | 代码锚点 | 测试/证据 | 状态 |
|---|---|---|---|---|---|---|---|
| REQ-AUTH-001 | PC 登录页 / 小程序登录页 | 11 | /api/auth/login, /api/auth/info |  | AuthController.java:/login；AuthService.login；JwtAuthFilter；S… | L2 静态；L4 BLOCKED | draft |
| REQ-AUTH-002 | PC 忘记密码弹窗 / 小程序 forgot 页 | 11 | /api/auth/login, /api/auth/info |  | AuthController.java:/forgot-password/*；AuthService.lookupUse… | L2 静态；L4 BLOCKED | draft |
| REQ-AUTH-003 | PC 用户菜单/个人页；小程序 profile | 11 | /api/auth/login, /api/auth/info |  | AuthController.java:/info,/logout,/change-password；AuthServi… | L2 静态；L4 BLOCKED | draft |
| REQ-DASH-001 | PC /dashboard；小程序 home | 0 |  |  | StatisticsQueryService；dashboard/index.vue；home/index.js；Rem… | L2 静态；L4 BLOCKED | draft |
| REQ-CUST-001 | PC /customer；小程序 customer/index | 38 | /api/customer/list, /api/customer/list/counts-by-filter | biz_contact, biz_customer, biz_customer_event, biz_customer_indicator | CustomerController.java:/list,/export；CustomerService；Custom… | L2 静态；L4 BLOCKED | draft |
| REQ-CUST-002 | PC /customer/add；小程序 customer/form | 38 | /api/customer/list, /api/customer/list/counts-by-filter | biz_contact, biz_customer, biz_customer_event, biz_customer_indicator | CustomerController.java:175 create；CustomerService.create；Cu… | L2 静态；L4 BLOCKED | draft |
| REQ-CUST-003 | PC customer/detail；小程序 customer/detail | 38 | /api/customer/list, /api/customer/list/counts-by-filter | biz_contact, biz_customer, biz_customer_event, biz_customer_indicator | CustomerController.java:GET /{id}；CustomerAccessService.asse… | L2 静态；L4 BLOCKED | draft |
| REQ-CUST-004 | PC 客户详情财务页签/指标页签；小程序 finance | 38 | /api/customer/list, /api/customer/list/counts-by-filter | biz_contact, biz_customer, biz_customer_event, biz_customer_indicator | CustomerController.java:/stage-amounts；CustomerFinanceServic… | L2 静态；L4 BLOCKED | draft |
| REQ-CUST-005 | PC customer/edit；小程序 customer/form | 38 | /api/customer/list, /api/customer/list/counts-by-filter | biz_contact, biz_customer, biz_customer_event, biz_customer_indicator | CustomerController.java:PUT /{id}/full；CustomerWriteService；… | L2 静态；L4 BLOCKED | draft |
| REQ-CUST-006 | PC 客户详情 InfoTab 弹窗；MP 审批页展示 | 38 | /api/customer/list, /api/customer/list/counts-by-filter | biz_contact, biz_customer, biz_customer_event, biz_customer_indicator | InfoTab.vue confirmTransfer；ApprovalController.java:44；Appro… | L2 静态；L4 BLOCKED | draft |
| REQ-CUST-007 | PC 客户详情分享；小程序 customer/share | 38 | /api/customer/list, /api/customer/list/counts-by-filter | biz_contact, biz_customer, biz_customer_event, biz_customer_indicator | CustomerContactShareService；CustomerVisibilityService；Remind… | L2 静态；L4 BLOCKED | draft |
| REQ-CUST-008 | PC 客户详情/列表；小程序 customer/detail | 38 | /api/customer/list, /api/customer/list/counts-by-filter | biz_contact, biz_customer, biz_customer_event, biz_customer_indicator | CustomerController release；SeaService.addToSea；CustomerConta… | L2 静态；L4 BLOCKED | draft |
| REQ-CUST-009 | PC 客户列表工具栏 | 38 | /api/customer/list, /api/customer/list/counts-by-filter | biz_contact, biz_customer, biz_customer_event, biz_customer_indicator | CustomerController.java:/import,/export；CustomerImportListen… | L2 静态；L4 BLOCKED | draft |
| REQ-TASK-001 | PC /task；小程序 task/index | 8 | /api/task/list, /api/task/statistics | biz_task | TaskController；TaskService.page/create/transfer；task/index.v… | L2 静态；L4 BLOCKED | draft |
| REQ-TASK-002 | PC /task；小程序 task/index | 8 | /api/task/list, /api/task/statistics | biz_task | TaskService.complete/cancel/transfer；TaskController | L2 静态；L4 BLOCKED | draft |
| REQ-FILE-001 | PC /file；小程序 files/index；H5 手机文件 | 49 | /api/file/download-token, /api/file/folders | biz_file, biz_file_folder, biz_file_grant, biz_file_share | FileController.java:/upload；FileService.upload；FabushiH5Uplo… | L2 静态；L4 BLOCKED | draft |
| REQ-FILE-002 | PC /file；小程序 files/index/textview | 49 | /api/file/download-token, /api/file/folders | biz_file, biz_file_folder, biz_file_grant, biz_file_share | FileController.java:/list,/download-token；FileQueryService；F… | L2 静态；L4 BLOCKED | draft |
| REQ-FILE-003 | PC /file；小程序 files/index | 49 | /api/file/download-token, /api/file/folders | biz_file, biz_file_folder, biz_file_grant, biz_file_share | FileMutationService；FileShareService；RecycleService；FileRecy… | L2 静态；L4 BLOCKED | draft |
| REQ-FILE-004 | PC /file 文件夹面板/权限中心 | 49 | /api/file/download-token, /api/file/folders | biz_file, biz_file_folder, biz_file_grant, biz_file_share | FileFolderService；FolderAclService；FileGrantService；StorageA… | L2 静态；L4 BLOCKED | draft |
| REQ-INC-001 | PC /incentive；小程序 incentive/upload | 22 | /api/incentive/categories, /api/incentive/categories | biz_incentive_category, biz_incentive_record, file_row_access | IncentiveController.java:/records；IncentiveService；UploadDia… | L2 静态；L4 BLOCKED | draft |
| REQ-INC-002 | PC /incentive/search；小程序 incentive/index | 22 | /api/incentive/categories, /api/incentive/categories | biz_incentive_category, biz_incentive_record, file_row_access | IncentiveStatsService.getCustomerRecords/markRead；IncentiveA… | L2 静态；L4 BLOCKED | draft |
| REQ-INC-003 | PC /incentive/stats；小程序 ranking | 22 | /api/incentive/categories, /api/incentive/categories | biz_incentive_category, biz_incentive_record, file_row_access | IncentiveStatsService.computeScoreboard/monthlyReadAggregate… | L2 静态；L4 BLOCKED | draft |
| REQ-INC-004 | PC /incentive/search 行操作；小程序 detail | 22 | /api/incentive/categories, /api/incentive/categories | biz_incentive_category, biz_incentive_record, file_row_access | IncentiveService.updateRecord/deleteRecord；FileMutationServi… | L2 静态；L4 BLOCKED | draft |
| REQ-REM-001 | PC /reminder；小程序 reminder/index；工作台角标 | 7 | /api/reminder/expiring-list, /api/reminder/list | biz_reminder | ReminderController；ReminderService.page/expiringPage；reminde… | L2 静态；L4 BLOCKED | draft |
| REQ-REM-002 | PC /reminder；小程序 reminder/index | 7 | /api/reminder/expiring-list, /api/reminder/list | biz_reminder | ReminderService.process/delete；ReminderController | L2 静态；L4 BLOCKED | draft |
| REQ-REM-003 | 每日凌晨任务；客户财务/保护期变化 | 7 | /api/reminder/expiring-list, /api/reminder/list | biz_reminder | CustomerExpireTask；ReminderService；CustomerFinanceService | L2 静态；L4 BLOCKED | draft |
| REQ-APR-001 | PC 客户/公海/存储入口；小程序 customer/sea | 11 | /api/approval/config/list, /api/approval/config/ | biz_approval, biz_approval_config, biz_approval_flow, biz_approval_node | ApprovalController.java:44；ApprovalService.submit:261；valida… | L2 静态；L4 BLOCKED | draft |
| REQ-APR-002 | PC /approval；小程序 approval/index | 11 | /api/approval/config/list, /api/approval/config/ | biz_approval, biz_approval_config, biz_approval_flow, biz_approval_node | ApprovalController.java:/list,/statistics,/{id}；ApprovalServ… | L2 静态；L4 BLOCKED | draft |
| REQ-APR-003 | PC /approval；小程序 approval/detail | 11 | /api/approval/config/list, /api/approval/config/ | biz_approval, biz_approval_config, biz_approval_flow, biz_approval_node | ApprovalService.approve:639；advanceApproval；finalizeApproval… | L2 静态；L4 BLOCKED | draft |
| REQ-APR-004 | PC /approval；小程序 approval/detail | 11 | /api/approval/config/list, /api/approval/config/ | biz_approval, biz_approval_config, biz_approval_flow, biz_approval_node | ApprovalService.reject:816/transferNode:603；CustomerExpireTa… | L2 静态；L4 BLOCKED | draft |
| REQ-APR-005 | PC/MP 审批列表/工作台 | 11 | /api/approval/config/list, /api/approval/config/ | biz_approval, biz_approval_config, biz_approval_flow, biz_approval_node | ApprovalService.submit/instantiateApprovalNodes；ApprovalCont… | L2 静态；L4 BLOCKED | draft |
| REQ-SEA-001 | PC /sea；小程序 sea/index | 11 | /api/sea/list, /api/sea/statistics | biz_sea_config, biz_sea_pool | SeaController/SeaService；ApprovalService.validateClaimSubmit… | L2 静态；L4 BLOCKED | draft |
| REQ-SEA-002 | PC 客户详情/列表；MP customer/detail | 11 | /api/sea/list, /api/sea/statistics | biz_sea_config, biz_sea_pool | CustomerController release；SeaService.addToSea | L2 静态；L4 BLOCKED | draft |
| REQ-SEA-003 | PC 系统配置→公海池管理 | 11 | /api/sea/list, /api/sea/statistics | biz_sea_config, biz_sea_pool | SeaConfigService；SeaConfigManager.vue | L2 静态；L4 BLOCKED | draft |
| REQ-STAT-001 | PC /statistics；小程序 statistics | 7 | /api/statistics/dashboard, /api/statistics/daily-stats |  | StatisticsQueryService；StatisticsController；statistics/index… | L2 静态；L4 BLOCKED | draft |
| REQ-STAT-002 | PC /ranking/customer；小程序 ranking | 7 | /api/statistics/dashboard, /api/statistics/daily-stats |  | StatisticsQueryService；ScoreService；ranking 页 | L2 静态；L4 BLOCKED | draft |
| REQ-STAT-003 | PC /indicator | 7 | /api/statistics/dashboard, /api/statistics/daily-stats |  | CustomerIndicatorService；indicator 页 | L2 静态；L4 BLOCKED | draft |
| REQ-SCORE-001 | PC /score/entry | 9 | /api/score/items, /api/score/items/{id} | biz_score_entry, biz_score_item, biz_score_participant | ScoreController.java:/grid,/entries/batch；ScoreService；score… | L2 静态；L4 BLOCKED | draft |
| REQ-SCORE-002 | PC /score/ranking；小程序 ranking | 9 | /api/score/items, /api/score/items/{id} | biz_score_entry, biz_score_item, biz_score_participant | ScoreService.ranking；ScoreController；ranking.vue | L2 静态；L4 BLOCKED | draft |
| REQ-SYS-001 | PC /system/user | 108 | /api/system/lifecycle/handover, /api/system/lifecycle/org-move | sys_audit_log, sys_config, sys_dept, sys_dict_data | SysUserController；SysUserService；OrgAdminService；system/user… | L2 静态；L4 BLOCKED | draft |
| REQ-SYS-002 | PC /system/role；权限中心 | 108 | /api/system/lifecycle/handover, /api/system/lifecycle/org-move | sys_audit_log, sys_config, sys_dept, sys_dict_data | SysRoleService；PermEpochService；PermissionCacheService；role.… | L2 静态；L4 BLOCKED | draft |
| REQ-SYS-003 | PC /system/org,/system/group | 108 | /api/system/lifecycle/handover, /api/system/lifecycle/org-move | sys_audit_log, sys_config, sys_dept, sys_dict_data | SysDeptService；SysGroupService；GroupScopeUtil | L2 静态；L4 BLOCKED | draft |
| REQ-SYS-004 | PC /system/position,/system/rule | 108 | /api/system/lifecycle/handover, /api/system/lifecycle/org-move | sys_audit_log, sys_config, sys_dept, sys_dict_data | SysPositionService；SysPermissionRuleService；position.vue | L2 静态；L4 BLOCKED | draft |
| REQ-SYS-005 | PC /system/config,/system/log | 108 | /api/system/lifecycle/handover, /api/system/lifecycle/org-move | sys_audit_log, sys_config, sys_dept, sys_dict_data | SysConfigService；SysLogService；config.vue/log.vue | L2 静态；L4 BLOCKED | draft |
| REQ-SYS-006 | PC /system/recycle | 108 | /api/system/lifecycle/handover, /api/system/lifecycle/org-move | sys_audit_log, sys_config, sys_dept, sys_dict_data | RecycleController；RecycleService；RecycleBinService；recycle.v… | L2 静态；L4 BLOCKED | draft |
| REQ-FAB-001 | PC /fabushi/book,/fabushi/library；MP fabushi/book | 65 | /api/fabushi/activities/, /api/fabushi/activities/{id}/join | biz_fabushi_activity, biz_fabushi_activity_join, biz_fabushi_book, biz_fabushi_bookmark | FabushiBookService；FabushiSectionService；library.vue/book.vu… | L2 静态；L4 BLOCKED | draft |
| REQ-FAB-002 | PC /fabushi/shelf,/fabushi/read/:bookId；MP fabushi/index/reader | 65 | /api/fabushi/activities/, /api/fabushi/activities/{id}/join | biz_fabushi_activity, biz_fabushi_activity_join, biz_fabushi_book, biz_fabushi_bookmark | FabushiReadingService；FabushiBookmarkService；reader.vue | L2 静态；L4 BLOCKED | draft |
| REQ-FAB-003 | PC /fabushi/feed 发布；MP fabushi/upload | 65 | /api/fabushi/activities/, /api/fabushi/activities/{id}/join | biz_fabushi_activity, biz_fabushi_activity_join, biz_fabushi_book, biz_fabushi_bookmark | FabushiPostService.create/validateScopeTarget；FabushiScopeTy… | L2 静态；L4 BLOCKED | draft |
| REQ-FAB-004 | PC /fabushi/feed,/fabushi/detail；MP fabushi/feed/detail | 65 | /api/fabushi/activities/, /api/fabushi/activities/{id}/join | biz_fabushi_activity, biz_fabushi_activity_join, biz_fabushi_book, biz_fabushi_bookmark | FabushiPostService；FabushiRecitationService；feed.vue/detail.… | L2 静态；L4 BLOCKED | draft |
| REQ-FAB-005 | PC /fabushi/book,/fabushi/content | 65 | /api/fabushi/activities/, /api/fabushi/activities/{id}/join | biz_fabushi_activity, biz_fabushi_activity_join, biz_fabushi_book, biz_fabushi_bookmark | FabushiBookService；FabushiPostService；content.vue | L2 静态；L4 BLOCKED | draft |
| REQ-FAB-006 | PC /fabushi/stats,/fabushi/shelf；MP fabushi/index | 65 | /api/fabushi/activities/, /api/fabushi/activities/{id}/join | biz_fabushi_activity, biz_fabushi_activity_join, biz_fabushi_book, biz_fabushi_bookmark | FabushiStatsService；FabushiReadingService；stats.vue | L2 静态；L4 BLOCKED | draft |
| REQ-PROF-001 | 小程序 app/index | 0 |  |  | app/index.js APP_MODULES/computeApps/onPermissionChanged；per… | L2 静态；L4 BLOCKED | draft |
| REQ-PROF-002 | 小程序 profile/* | 0 |  |  | profile/index.js/feedback/wechat/legal；feedback-draft.js | L2 静态；L4 BLOCKED | draft |
| REQ-PROF-003 | 小程序 profile/diagnostic | 0 |  |  | diagnostic/index.js；api/auth.js | L2 静态；L4 BLOCKED | draft |
| REQ-PERM-001 | PC/MP 所有页面；权限中心保存 | 0 |  |  | PermEpochService；PermWebSocketHandler；PC store/user.js；MP pe… | L2 静态；L4 BLOCKED | draft |
| REQ-PERM-002 | 所有列表/详情/统计/导出 | 0 |  |  | OrgScopeResolver；AuthorizationService；GroupScopeUtil；各模块 Ser… | L2 静态；L4 BLOCKED | draft |

---

## 13. 变更控制

### 13.1 变更流程

1. 提出变更（原因/范围/来源）；
2. 影响分析（REQ/页面/API/表/测试/发布）；
3. 评审与批准（用户/产品裁决优先）；
4. 更新文档/RTM/测试/台账；
5. 通知相关方并留痕。

- 变更必须产生新的 DEC 或更新旧 DEC；不得在正文静默改口径。
- 任何“已实现/已验证”状态必须同时更新 12 章 RTM 与证据。

### 13.2 变更记录

| 版本 | 日期 | 变更 | 影响 REQ | 修改人/审批 |
|---|---|---|---|---|
| v1.0 | 2026-11-28 | 按 K-SHARED-REQ-001 v3 重写：0–13 章 + 附录 A–K；106 条款级 + 56 行为级需求 | 全部 | Claude / dongjun |
| D1–D28 | 2026-11-22/23 | 法布施/客户/审批/任务/文件等需求变更与裁决 | 见 REQUIREMENT-DELTA | 用户裁决 |

---

## 附录 A：需求质量检查（ISO 29148）

- [ ] 必要（Necessary）
- [ ] 单一（Singular）
- [ ] 无歧义（Unambiguous）
- [ ] 完整（Complete）
- [ ] 一致（Consistent）
- [ ] 可验证（Verifiable）
- [ ] 可追溯（Traceable）
- [ ] 可判定（Decidable）
- [ ] 有优先级（Prioritized）
- [ ] 有状态（Stateful）

## 附录 B：验收标准模式

### B.1 Given/When/Then

```text
Given <前置/权限/状态> When <动作> Then <可观察结果>
```

### B.2 决策表

| 功能码 | 数据范围 | 对象授权 | DENY | 结果 |
|---|---|---|---|---|
| 有 | 范围内 | 有 | 无 | 允许 |
| 有 | 范围内 | 无 | 无 | 403 |
| 有 | 范围外 | — | 无 | 403/空 |
| 无 | — | — | 无 | 403 |
| admin | all | — | 无 | 动作仍需码 |
| 有 | 范围内 | 有 | 有 | 拒绝（DENY 优先） |

### B.3 边界值

- 名称空/超长、金额 0/负/超限、日期跨保护期、分页空/末页、并发重复提交、权限撤销瞬间。

### B.4 状态迁移

- 只能按 6.3 的 from→to 迁移；跳过/回退必须显式定义；并发用条件更新。

### B.5 权限矩阵

- 见附录 G；每个动作至少 1 条允许 + 1 条拒绝；对象/字段级另测。

### B.6 并发/幂等

- 审批处理用条件更新；捞取用原子锁；重复提交应只成功一次或幂等。

## 附录 C：大厂模板对照

| 来源 | 核心 | 本规格书对应 |
|---|---|---|
| Amazon PR/FAQ | 新闻稿 + FAQ 先写 | 2.1/2.2 |
| Google Design Doc | Context/Goals/Non-goals/Alternatives | 2.3/B 备选 |
| Atlassian PRD | 目标/用户故事/验收 | 4/12 |
| Basecamp Shape Up | 固定时间/范围裁剪 | 10 发布 |
| Stripe RFC | 接口/错误/幂等/兼容 | 7 |
| ISO/IEC/IEEE 29148 | 需求质量/可验证/可追溯 | 4.3/附录 A |
| DO-178C | 证据等级/追溯 | 12/R |

## 附录 D：填写检查清单

- [ ] 每条 REQ 有 A–S 18 字段；
- [ ] 每个动作有 API + 表字段；
- [ ] 每个状态变化有 from→to/守卫/副作用；
- [ ] 每个权限动作有允许/拒绝两条路径；
- [ ] 每个导出/统计与列表同范围同口径；
- [ ] 每个迁移有版本/回填/对账/回滚；
- [ ] 每条验收有测试类型和证据等级；
- [ ] 每条差异有 DEC 编号/权威/状态；
- [ ] 没有“文档说已实现”当 L4 证据；
- [ ] 没有臆造优先级/指标/埋点。

## 附录 E：字段级规格模板

> 本附录按模板 E.1–E.5 结构填写 AIGICRM 实例。

### E.1 字段清单

| 表 | 字段 | 类型 | 注解 | 注释/约束 | Feature Key |
|---|---|---|---|---|---|
| biz_approval | id | Long | @TableId | NOT NULL AUTO_INCREMENT | approval.approve, approval.reject, appro… |
| biz_approval | approval_code | String |  | COLLATE utf8mb4_general_ci NOT NULL COMMENT '审批编号(P2024-001)' | approval.approve, approval.reject, appro… |
| biz_approval | approval_type | String |  | COLLATE utf8mb4_general_ci NOT NULL COMMENT '类型: claim/transfer/extend… | approval.approve, approval.reject, appro… |
| biz_approval | applicant_id | Long |  | NOT NULL COMMENT '申请人ID' | approval.approve, approval.reject, appro… |
| biz_approval | customer_id | Long |  | DEFAULT NULL COMMENT '关联客户ID' | approval.approve, approval.reject, appro… |
| biz_approval | current_node | String |  | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '当前审批节点' | approval.approve, approval.reject, appro… |
| biz_approval | action_after_approve | String |  | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '通过后动作描述' | approval.approve, approval.reject, appro… |
| biz_approval | extra_data | String |  | DEFAULT NULL COMMENT '扩展数据' | approval.approve, approval.reject, appro… |
| biz_approval | status | String |  | COLLATE utf8mb4_general_ci DEFAULT 'pending' COMMENT '状态: pending/revi… | approval.approve, approval.reject, appro… |
| biz_approval | created_at | LocalDateTime |  | DEFAULT CURRENT_TIMESTAMP | approval.approve, approval.reject, appro… |
| biz_approval | updated_at | LocalDateTime |  | DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP | approval.approve, approval.reject, appro… |
| biz_approval | applicant_name | String | @TableField |  | approval.approve, approval.reject, appro… |
| biz_approval | customer_name | String | @TableField |  | approval.approve, approval.reject, appro… |
| biz_approval | current_approver | Boolean | @TableField | 【11-08 修复清单9】当前节点(状态=pending)审批人==登录用户; 列表与详情均填充, 前端 MP 同批消费 | approval.approve, approval.reject, appro… |
| biz_approval_node | id | Long | @TableId | NOT NULL AUTO_INCREMENT | approval.approve, approval.reject, appro… |
| biz_approval_node | approval_id | Long |  | NOT NULL | approval.approve, approval.reject, appro… |
| biz_approval_node | approver_id | Long |  | NOT NULL COMMENT '审批人ID' | approval.approve, approval.reject, appro… |
| biz_approval_node | node_order | Integer |  | DEFAULT NULL COMMENT '节点顺序' | approval.approve, approval.reject, appro… |
| biz_approval_node | action | String |  | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '操作: approve/reject' | approval.approve, approval.reject, appro… |
| biz_approval_node | comment | String |  | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '审批意见' | approval.approve, approval.reject, appro… |
| biz_approval_node | operated_at | LocalDateTime |  | DEFAULT NULL COMMENT '操作时间' | approval.approve, approval.reject, appro… |
| biz_approval_node | config_id | Long |  | DEFAULT NULL | approval.approve, approval.reject, appro… |
| biz_approval_node | sign_mode | String |  | COLLATE utf8mb4_general_ci DEFAULT NULL | approval.approve, approval.reject, appro… |
| biz_approval_node | status | String |  | COLLATE utf8mb4_general_ci DEFAULT 'pending' COMMENT '状态' | approval.approve, approval.reject, appro… |
| biz_approval_node | approver_name | String | @TableField |  | approval.approve, approval.reject, appro… |
| biz_approval_node | approver_invalid | Boolean | @TableField | 【PR-03 2026-09-19】审批人已停用/删除(在途卡单可见性):pending/waiting 节点为 true 时, 该节点当前… | approval.approve, approval.reject, appro… |
| biz_customer | id | Long | @TableId,@Excel | NOT NULL AUTO_INCREMENT | customer.edit |
| biz_customer | customer_code | String | @Excel | COLLATE utf8mb4_general_ci NOT NULL COMMENT '客户编号(C001)' | customer.edit |
| biz_customer | customer_name | String | @Excel | COLLATE utf8mb4_general_ci NOT NULL COMMENT '订货客户全称' | customer.edit |
| biz_customer | name_norm | String | @Excel | 【2026-11-17 客户名称唯一】归一化名称（NFKC/空格折叠/大小写/中文括号）；用于唯一索引与查重 | customer.edit |
| biz_customer | dup_exempt | Integer | @Excel | 1=历史同名豁免（祖父条款）：保留不参与活跃唯一索引；新建/改名一律 0 | customer.edit |
| biz_customer | deleted_at | LocalDateTime | @Excel | 注销审计字段（客户表原先只有 deleted 标志，2026-11-17 补齐） | customer.edit |
| biz_customer | deleted_by | Long | @Excel |  | customer.edit |
| biz_customer | deleted_reason | String | @Excel |  | customer.edit |
| biz_customer | delete_source | String | @Excel |  | customer.edit |
| biz_customer | alias | String | @Excel | 【议题五.1 裁决】别名/简称/曾用名(搜索命中) | customer.edit |
| biz_customer | invoice_name | String | @Excel | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '开票名称' | customer.edit |
| biz_customer | industry | String | @Excel | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '行业' | customer.edit |
| biz_customer | dev_type | String | @Excel | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '开发类型(成熟/成熟创新/突破)' | customer.edit |
| biz_customer | group_name | String | @Excel | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '所属集团' | customer.edit |
| biz_customer | group_id | Long | @Excel | 集团ID外键（废弃：08-02迁移加列但从未回填，全表NULL；集团名直接存 group_name） | customer.edit |
| biz_customer | branch_company | String | @Excel | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '所属分公司' | customer.edit |
| biz_customer | legal_entity_id | Long | @Excel | 法人公司ID外键（废弃：从未回填；分公司名直接存 branch_company） | customer.edit |
| biz_customer | unit_name | String | @Excel | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '所属单位' | customer.edit |
| biz_customer | capacity | String | @Excel | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '产能(万吨)' | customer.edit |
| biz_customer | province | String | @Excel | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '省' | customer.edit |
| biz_customer | city | String | @Excel | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '市' | customer.edit |
| biz_customer | district | String | @Excel | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '区/县' | customer.edit |
| biz_customer | address | String | @Excel | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '厂址' | customer.edit |
| biz_customer | has_terminal | Integer | @Excel | DEFAULT '0' COMMENT '是否终端 0否 1是' | customer.edit |
| biz_customer | register_date | LocalDate | @Excel | DEFAULT NULL COMMENT '注册日' | customer.edit |
| biz_customer | last_invoice_date | LocalDate | @Excel | DEFAULT NULL COMMENT '最近开票日' | customer.edit |
| biz_customer | expire_date | LocalDate | @Excel | DEFAULT NULL COMMENT '到期日(360天)' | customer.edit |
| biz_customer | adjust_date | LocalDate | @Excel | 【2026-10-18→2026-11-02 语义改造C】捞取到期日=捞取日+180,仅捞取客户有值(原"调整日"=基准+180纯展示,无业… | customer.edit |
| biz_customer | transfer_date | LocalDate | @Excel | DEFAULT NULL COMMENT '转移日' | customer.edit |
| biz_customer | claim_date | LocalDate | @Excel | 【2026-11-02 裁决B】捞取日期=最近一次公海捞取成功日;从未捞取为NULL,多次捞取取最近。 参与到期公式捞取线(claim+18… | customer.edit |
| biz_customer | approved_extend_days | Integer | @Excel | 【议题一裁决 2026-09-19】累计已审批延期天数(只增不减);expireDate=开票推导+本值 | customer.edit |
| biz_customer | owner_id | Long | @Excel | DEFAULT NULL COMMENT '第一负责人ID' | customer.edit |
| biz_customer | manager_id | Long | @Excel | DEFAULT NULL COMMENT '管理上级ID' | customer.edit |
| biz_customer | office_id | Long | @Excel | DEFAULT NULL COMMENT '所属办事处ID' | customer.edit |
| biz_customer | region_id | Long | @Excel | DEFAULT NULL COMMENT '所属大区ID(dept_type=2)' | customer.edit |
| biz_customer | dept_id | Long | @Excel | DEFAULT NULL COMMENT '所属部门(任意层级)' | customer.edit |
| biz_customer | dept_name | String | @TableField,@Excel | 所属部门名（列表展示用，非表字段） | customer.edit |
| biz_customer | remark | String | @Excel | COLLATE utf8mb4_general_ci COMMENT '备注' | customer.edit |
| biz_customer | status | String | @Excel | COLLATE utf8mb4_general_ci DEFAULT 'normal' COMMENT '状态: normal/warnin… | customer.edit |
| biz_customer | protection_status | String | @Excel | COLLATE utf8mb4_general_ci DEFAULT 'active' COMMENT '保护状态: active/expi… | customer.edit |
| biz_customer | created_at | LocalDateTime | @TableField,@Excel | DEFAULT CURRENT_TIMESTAMP | customer.edit |
| biz_customer | updated_at | LocalDateTime | @TableField,@Excel | DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP | customer.edit |
| biz_customer | deleted | Integer | @TableLogic,@Excel | DEFAULT '0' | customer.edit |
| biz_customer | owner_name | String | @TableField,@Excel |  | customer.edit |
| biz_customer | manager_name | String | @TableField,@Excel |  | customer.edit |
| biz_customer | office_name | String | @TableField,@Excel |  | customer.edit |
| biz_customer | region_name | String | @TableField,@Excel |  | customer.edit |
| biz_customer_event | id | Long | @TableId | 客户生命线事件(2026-11-02 裁决D: "客户日期需要记录追踪,后期能看到完整生命线")。 只增不改的追加日志;租户列由 MyBat… | customer.timeline |
| biz_customer_event | customer_id | Long |  | NOT NULL COMMENT '客户' | customer.timeline |
| biz_customer_event | event_type | String |  | NOT NULL COMMENT '事件类型' | customer.timeline |
| biz_customer_event | event_date | LocalDate |  | NOT NULL COMMENT '业务日期' | customer.timeline |
| biz_customer_event | detail | String |  | NULL COMMENT '事件说明' | customer.timeline |
| biz_customer_event | old_value | String |  | NULL COMMENT '变更前值' | customer.timeline |
| biz_customer_event | new_value | String |  | NULL COMMENT '变更后值' | customer.timeline |
| biz_customer_event | created_by | Long |  | NULL COMMENT '操作人(系统自动事件为NULL)' | customer.timeline |
| biz_customer_event | created_at | LocalDateTime |  | NOT NULL DEFAULT CURRENT_TIMESTAMP | customer.timeline |
| biz_customer_event | created_by_name | String | @TableField |  | customer.timeline |
| biz_customer_indicator | id | Long | @TableId | NOT NULL AUTO_INCREMENT |  |
| biz_customer_indicator | customer_id | Long |  | NOT NULL |  |
| biz_customer_indicator | relationship_score | Integer |  | DEFAULT '0' |  |
| biz_customer_indicator | indicator_02 | Integer | @TableField | DEFAULT '0' |  |
| biz_customer_indicator | indicator_03 | Integer | @TableField | DEFAULT '0' |  |
| biz_customer_indicator | indicator_04 | Integer | @TableField | DEFAULT '0' |  |
| biz_customer_indicator | indicator_05 | Integer | @TableField | DEFAULT '0' |  |
| biz_customer_indicator | indicator_06 | Integer | @TableField | DEFAULT '0' |  |
| biz_customer_indicator | is_core | Integer |  | DEFAULT '0' |  |
| biz_customer_indicator | core_type | String |  | 【裁决 2026-10-10】核心三态: core=真核心(年度开票回款双>=100万) quasi=争核心(有数据未双达标) 空=非核心。… |  |
| biz_customer_indicator | updated_by | Long |  | DEFAULT NULL |  |
| biz_customer_indicator | created_at | LocalDateTime | @TableField | DEFAULT CURRENT_TIMESTAMP |  |
| biz_customer_indicator | updated_at | LocalDateTime | @TableField | DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP |  |
| biz_customer_stage_amount | id | Long | @TableId | 【裁决 2026-10-10】开票回款阶段总额(半年/全年录入制): 一客户一周期一行, 阶段内开票额与 阶段性回款额同行(单位万元)。编辑… | customer.finance |
| biz_customer_stage_amount | customer_id | Long |  | NOT NULL | customer.finance |
| biz_customer_stage_amount | period_year | Integer |  | NOT NULL COMMENT '周期年份, 如 2026' | customer.finance |
| biz_customer_stage_amount | period_type | String |  | H1=上半年 H2=下半年 FY=全年(与上半年/下半年独立录入, 汇总值可能不相等, 判定全年行有数据时优先) | customer.finance |
| biz_customer_stage_amount | invoice_amount | BigDecimal |  | NOT NULL DEFAULT '0.00' COMMENT '阶段内开票额(万元)' | customer.finance |
| biz_customer_stage_amount | payment_amount | BigDecimal |  | NOT NULL DEFAULT '0.00' COMMENT '阶段性回款额(万元)' | customer.finance |
| biz_customer_stage_amount | created_by | Long |  | DEFAULT NULL | customer.finance |
| biz_customer_stage_amount | updated_by | Long |  | DEFAULT NULL | customer.finance |
| biz_customer_stage_amount | created_at | LocalDateTime | @TableField | DEFAULT CURRENT_TIMESTAMP | customer.finance |
| biz_customer_stage_amount | updated_at | LocalDateTime | @TableField | DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP | customer.finance |
| biz_customer_stage_amount | deleted | Integer | @TableLogic | DEFAULT '0' | customer.finance |
| biz_customer_stage_amount | period_label | String | @TableField | 展示用派生字段(如"2026年上半年"), 由 Service 填充, 不落库 | customer.finance |
| biz_customer_stage_amount | updated_by_name | String | @TableField | 更新人姓名(展示用), 由 Service 填充 | customer.finance |
| biz_fabushi_book | id | Long | @TableId | 法布施书目(一期 2026-11-15): 类别=字典 fabushi_category; 人人可提交(pending), admin 审核… |  |
| biz_fabushi_book | category_code | String |  | NOT NULL COMMENT '类别(字典 fabushi_category.value)' |  |
| biz_fabushi_book | title | String |  | NOT NULL COMMENT '书名' |  |
| biz_fabushi_book | author | String |  | DEFAULT NULL COMMENT '作者' |  |
| biz_fabushi_book | publisher | String |  | DEFAULT NULL COMMENT '出版社/版本来源' |  |
| biz_fabushi_book | edition_type | String |  | DEFAULT NULL COMMENT '版本类型(字典 fabushi_edition_type.value)' |  |
| biz_fabushi_book | pages | Integer |  | DEFAULT NULL COMMENT '页数' |  |
| biz_fabushi_book | pdf_file_id | Long |  | DEFAULT NULL COMMENT '电子书PDF文件id(空=未挂载)' |  |
| biz_fabushi_book | layout_type | String |  | 【D19 切片 7】版式标记：text=文本版（默认偏重排）/ scan=影印版（默认原样增强）。 |  |
| biz_fabushi_book | status | String |  | NOT NULL DEFAULT 'pending' COMMENT 'pending待审核/approved通过/rejected驳回/d… |  |
| biz_fabushi_book | reject_reason | String |  | DEFAULT NULL COMMENT '驳回原因' |  |
| biz_fabushi_book | created_by | Long |  | NOT NULL COMMENT '提交人' |  |
| biz_fabushi_book | approved_by | Long |  | DEFAULT NULL COMMENT '审核人' |  |
| biz_fabushi_book | approved_at | LocalDateTime |  | DEFAULT NULL |  |
| biz_fabushi_book | deleted | Integer | @TableLogic | NOT NULL DEFAULT '0' |  |
| biz_fabushi_book | created_at | LocalDateTime | @TableField | DEFAULT CURRENT_TIMESTAMP |  |
| biz_fabushi_book | updated_at | LocalDateTime | @TableField | DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP |  |
| biz_fabushi_book | submitter_name | String | @TableField |  |  |
| biz_fabushi_book | category_name | String | @TableField |  |  |
| biz_fabushi_book | post_count | Long | @TableField |  |  |
| biz_fabushi_book | member_count | Long | @TableField | 【P2 2026-11-23】该书参与人数（已发布内容的去重作者数），按书浏览左栏排序与「N 人」角标用。 |  |
| biz_fabushi_book | heart_count | Long | @TableField | 心得（=随施）条数。历史命名：小程序书目页（aigicrm-miniprogram/pages/fabushi/book） 直接读 hear… |  |
| biz_fabushi_book | recitation_count | Long | @TableField | 诵读条数。历史命名，同 {@link #heartCount} 的成因：小程序按 recitationCount 取诵读数； 新代码请用 {… |  |
| biz_fabushi_book | songdu_count | Long | @TableField | 【P1 2026-11-23】该书 D1 三类型内容条数，右栏「今日推荐书目」按原型展示 「诵读 N · 随施 N · 再读 N 人 · 复… |  |
| biz_fabushi_book | suishi_count | Long | @TableField |  |  |
| biz_fabushi_book | zaidu_count | Long | @TableField |  |  |
| biz_fabushi_book | zaidu_member_count | Long | @TableField | 【P1 2026-11-23】正在「再读」本书的去重人数（原型文案「再读 N 人」按人计，不是条数）。 |  |
| biz_fabushi_book | recitation_total | Long | @TableField | 【P1 2026-11-23】该书全部内容的复诵总次数（他人对本书内容的复诵行数）。 |  |
| biz_fabushi_post | id | Long | @TableId | 法布施统一内容(一期 2026-11-15; D1 2026-11-23 类型重构): 每日诵读songdu/每日随施suishi/再读一本… |  |
| biz_fabushi_post | scope_type | String |  | NOT NULL COMMENT '内容类型: heart心得/recitation诵读/znl正能量' |  |
| biz_fabushi_post | book_id | Long |  | DEFAULT NULL COMMENT '关联书目(正能量可空)' |  |
| biz_fabushi_post | section_id | Long |  | DEFAULT NULL COMMENT '关联章节(诵读挂结构, 通读可空)' |  |
| biz_fabushi_post | user_id | Long |  | NOT NULL COMMENT '发布人' |  |
| biz_fabushi_post | title | String |  | DEFAULT NULL COMMENT '标题(正能量流可空)' |  |
| biz_fabushi_post | content | String |  | COMMENT '文字内容' |  |
| biz_fabushi_post | status | String |  | NOT NULL DEFAULT 'published' COMMENT 'published已发布/offline已下架' |  |
| biz_fabushi_post | offline_by | Long |  | DEFAULT NULL COMMENT '下架操作人' |  |
| biz_fabushi_post | offline_at | LocalDateTime |  | DEFAULT NULL |  |
| biz_fabushi_post | offline_reason | String |  | DEFAULT NULL COMMENT '下架原因(留痕)' |  |
| biz_fabushi_post | deleted | Integer | @TableLogic | NOT NULL DEFAULT '0' |  |
| biz_fabushi_post | created_at | LocalDateTime | @TableField | DEFAULT CURRENT_TIMESTAMP |  |
| biz_fabushi_post | updated_at | LocalDateTime | @TableField | DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP |  |
| biz_fabushi_post | user_name | String | @TableField |  |  |
| biz_fabushi_post | book_title | String | @TableField | 【P2 2026-11-23】关联书名。此前只声明未装配（恒 null，前端靠本地书目表兜底），fillInteractions 批量补。 |  |
| biz_fabushi_post | section_title | String | @TableField | 【P2 2026-11-23】关联章节标题（biz_fabushi_section.title），按书浏览表格「章节」列用；无章节=null… |  |
| biz_fabushi_post | like_count | Long | @TableField |  |  |
| biz_fabushi_post | comment_count | Long | @TableField |  |  |
| biz_fabushi_post | read_by_me | Boolean | @TableField |  |  |
| biz_fabushi_post | liked_by_me | Boolean | @TableField |  |  |
| biz_fabushi_post | is_new | Boolean | @TableField | 【F1 2026-11-19 spec v2】"一月内上传显示 NEW"——30 天窗口, fillInteractions 装配 |  |
| biz_fabushi_post | recitation_count | Long | @TableField | 【D14 2026-11-23】复诵计数（biz_fabushi_recitation 行数, fillInteractions 装配） |  |
| biz_fabushi_post | like_names | String | @TableField | 【D21 2026-11-23】朋友圈式点赞人名单（前 8 位昵称+总数, fillInteractions 装配） |  |
| biz_fabushi_post | attachments | java.util.List<BizFabushiPostAttachment> | @TableField | 【D21 2026-11-23】朋友圈式图片网格（pageData 批量组装, 仅 image 附件） |  |
| biz_file | id | Long | @TableId | NOT NULL AUTO_INCREMENT |  |
| biz_file | folder_id | Long |  | DEFAULT NULL COMMENT '所属目录ID' |  |
| biz_file | file_name | String |  | COLLATE utf8mb4_general_ci NOT NULL COMMENT '文件名' |  |
| biz_file | file_size | Long |  | DEFAULT NULL COMMENT '文件大小(字节)' |  |
| biz_file | file_type | String |  | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '文件类型' |  |
| biz_file | oss_key | String |  | COLLATE utf8mb4_general_ci NOT NULL COMMENT 'OSS对象Key' |  |
| biz_file | oss_url | String |  | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT 'OSS访问URL' |  |
| biz_file | file_scope | String |  | COLLATE utf8mb4_general_ci DEFAULT 'private' COMMENT '范围: public/priva… |  |
| biz_file | uploader_id | Long |  | NOT NULL COMMENT '上传者ID' |  |
| biz_file | org_id | Long |  | 归属组织快照(上传时上传人组织节点, 转岗不漂移) |  |
| biz_file | created_at | LocalDateTime | @TableField | DEFAULT CURRENT_TIMESTAMP |  |
| biz_file | updated_at | LocalDateTime | @TableField | DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP |  |
| biz_file | version | Integer |  | NOT NULL DEFAULT '1' COMMENT 'ç‰ˆæœ¬å·,è¦†ç›–æ›¿æ¢+1' |  |
| biz_file | replace_by | Long |  | DEFAULT NULL COMMENT 'æœ€è¿‘æ›¿æ¢äºº' |  |
| biz_file | replaced_at | LocalDateTime |  | DEFAULT NULL COMMENT 'æœ€è¿‘æ›¿æ¢æ—¶é—´' |  |
| biz_file | deleted | Integer | @TableLogic | DEFAULT '0' |  |
| biz_file | deleted_at | java.time.LocalDateTime |  | 【V2026.11.14.1 我的回收站】删除人/删除时间(存量行 NULL=删除人未知, 仅 admin 可恢复) |  |
| biz_file | deleted_by | Long |  | NULL COMMENT ''删除人(我的回收站归属口径)'' AFTER deleted_at',   ' |  |
| biz_file | md5 | String |  | 【2026-11-17 阶段三】秒传/完整性校验 + 删除审计 |  |
| biz_file | deleted_reason | String |  |  |  |
| biz_file | delete_source | String |  |  |  |
| biz_file | uploader_name | String | @TableField |  |  |
| biz_file | perms | java.util.List<String> | @TableField | 【T2 2026-11-12】行级按钮视图动作集(细词, permsForFiles 与 checkFile 同源)——PC 优先消费, 缺… |  |
| biz_file_grant | id | Long | @TableId | 【2026-11-17 阶段二】文件统一授权行。 与 V2026.11.17.1 的 biz_file_grant 表对应；ALLOW/DE… |  |
| biz_file_grant | tenant_id | Long |  | NOT NULL DEFAULT 1 |  |
| biz_file_grant | subject_type | String |  | ROLE/POSITION/USER |  |
| biz_file_grant | subject_id | Long |  | NOT NULL |  |
| biz_file_grant | object_type | String |  | SPACE/FOLDER/FILE |  |
| biz_file_grant | object_id | Long |  | NULL |  |
| biz_file_grant | space_type | String |  | SPACE 空间类型 public/private/incentive/fabushi；NULL=任意空间（兼容旧 blank 迁移行） |  |
| biz_file_grant | action | String |  | NOT NULL |  |
| biz_file_grant | effect | String |  | ALLOW/DENY |  |
| biz_file_grant | inherit | Integer |  | NOT NULL DEFAULT 1 |  |
| biz_file_grant | scope_org_id | Long |  | NULL |  |
| biz_file_grant | scope_level | String |  | RELATIVE 档位 self/dept/office/region（相对当前查看人的数据范围，非空间类型） |  |
| biz_file_grant | scope_mode | String |  | ANY/RELATIVE/EXACT/SUBTREE；legacy 迁移行=ANY/RELATIVE，手工新授权默认 SUBTREE |  |
| biz_file_grant | expire_at | LocalDateTime |  | NULL |  |
| biz_file_grant | created_by | Long |  | NULL |  |
| biz_file_grant | created_at | LocalDateTime |  | NOT NULL DEFAULT CURRENT_TIMESTAMP |  |
| biz_file_grant | legacy_ref | String |  | 旧表迁移来源 ftd:<旧id>:<动作>，双写 upsert 幂等键；手工行为 NULL |  |
| biz_file_grant | source | String |  | manual/legacy/dual_write/migration |  |
| biz_incentive_record | id | Long | @TableId | NOT NULL AUTO_INCREMENT |  |
| biz_incentive_record | user_id | Long |  | NOT NULL COMMENT '用户ID' |  |
| biz_incentive_record | category_id | Long |  | NOT NULL COMMENT '分类ID' |  |
| biz_incentive_record | customer_id | Long |  | DEFAULT NULL |  |
| biz_incentive_record | period | String |  | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '周期(如2026上半年)' |  |
| biz_incentive_record | industry | String |  | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '行业(取字典 industry)' |  |
| biz_incentive_record | related_products | String |  | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '相关产品(多行文本)' |  |
| biz_incentive_record | specific_product | String |  | COLLATE utf8mb4_general_ci DEFAULT NULL |  |
| biz_incentive_record | file_id | String |  | COLLATE utf8mb4_general_ci DEFAULT NULL |  |
| biz_incentive_record | pre_install_question | String |  | COLLATE utf8mb4_general_ci COMMENT '安装前问题' |  |
| biz_incentive_record | file_pre_id | String |  | COLLATE utf8mb4_general_ci DEFAULT NULL |  |
| biz_incentive_record | file_mid_id | String |  | COLLATE utf8mb4_general_ci DEFAULT NULL |  |
| biz_incentive_record | file_post_id | String |  | COLLATE utf8mb4_general_ci DEFAULT NULL |  |
| biz_incentive_record | file_track_id | String |  | COLLATE utf8mb4_general_ci DEFAULT NULL |  |
| biz_incentive_record | remark | String |  | COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '备注' |  |
| biz_incentive_record | score | Integer |  | DEFAULT '0' COMMENT '得分' |  |
| biz_incentive_record | shared | Integer |  | DEFAULT '0' |  |

> 完整 783 字段见登记册「字段规格」。

### E.2 字段状态矩阵

| 字段 | 可见 | 可编辑 | 脱敏 | 依据 |
|---|---|---|---|---|
| biz_customer.customer_name | 范围内可见 | customer:edit | 否 | 客户读写矩阵 |
| biz_customer.owner_id | 范围内可见 | customer:edit/transfer | 否 | 转移需审批 |
| biz_customer.register_date | 范围内可见 | customer:date:edit | 否 | 字段级权限 |
| biz_customer.last_invoice_date | 范围内可见 | 仅系统推导 | 否 | INV-03 开票日纯推导 |
| biz_customer_stage_amount.amount | finance:view | finance:manage 等 | 按角色 | 财务字段码 |
| sys_user.phone | 按权限 | system:user:edit | 是（列表掩码） | 敏感字段 |
| biz_file.storage_path | 仅授权对象 | 仅系统 | — | private/对象 ACL |
| biz_incentive_record.score | 范围内可见 | 系统计算 | 否 | 激励重算 |

> 字段状态矩阵当前未在代码中集中定义；上表为已知敏感字段，需按角色×字段复核（Q-FIELD-001）。

### E.3 校验规则

| 规则ID | REQ | 模块 | 规则原文 | 来源 |
|---|---|---|---|---|
| REQ-AIGICRM-requirements-S01-R02 | REQ-AIGICRM-requirements-S01 | docs/REQUIREMENTS.md | - 客户资源公司化:负责人制+保护期+公海回收,防客户随人走; | docs/REQUIREMENTS.md#1. 业务背景 |
| REQ-AIGICRM-requirements-S01-R03 | REQ-AIGICRM-requirements-S01 | docs/REQUIREMENTS.md | - 四项服务的佐证化管理:成熟创新/突破开拓/铺垫宣传/新建改建扩建大修,记录带安装前/中/后文件佐证,分享制传阅; | docs/REQUIREMENTS.md#1. 业务背景 |
| REQ-AIGICRM-requirements-S01-R04 | REQ-AIGICRM-requirements-S01 | docs/REQUIREMENTS.md | - 三端一致:PC(Web)与微信小程序共用后端/账号/权限/数据,仅界面形态不同; | docs/REQUIREMENTS.md#1. 业务背景 |
| REQ-AIGICRM-requirements-S01-R05 | REQ-AIGICRM-requirements-S01 | docs/REQUIREMENTS.md | - 集团多租户隔离(fail-closed:无归属=不可见)。**【部署形态裁决 2026-10-04:单集团——当前及可预见期仅一个集团(主体:艾志南京),org 默认落主集团组… | docs/REQUIREMENTS.md#1. 业务背景 |
| REQ-AIGICRM-requirements-S02-R01 | REQ-AIGICRM-requirements-S02 | docs/REQUIREMENTS.md | \| 角色 \| 语义 \| 数据范围默认 \| | docs/REQUIREMENTS.md#2. 角色与授权体系 |
| REQ-AIGICRM-requirements-S02-R03 | REQ-AIGICRM-requirements-S02 | docs/REQUIREMENTS.md | \| admin(系统管理员) \| 平台超管,豁免租户/集团边界 \| all \| | docs/REQUIREMENTS.md#2. 角色与授权体系 |
| REQ-AIGICRM-requirements-S02-R04 | REQ-AIGICRM-requirements-S02 | docs/REQUIREMENTS.md | \| 0 销售总监 \| 业务管理 \| custom(自定义组织集) \| | docs/REQUIREMENTS.md#2. 角色与授权体系 |
| REQ-AIGICRM-requirements-S02-R05 | REQ-AIGICRM-requirements-S02 | docs/REQUIREMENTS.md | \| 05 行政 \| 行政管理(持系统用户管理等敏感码) \| office \| | docs/REQUIREMENTS.md#2. 角色与授权体系 |
| REQ-AIGICRM-requirements-S02-R06 | REQ-AIGICRM-requirements-S02 | docs/REQUIREMENTS.md | \| 06 销售员 \| 一线 \| team \| | docs/REQUIREMENTS.md#2. 角色与授权体系 |
| REQ-AIGICRM-requirements-S02-R07 | REQ-AIGICRM-requirements-S02 | docs/REQUIREMENTS.md | 叠加三条独立授权轴:①用户级数据范围 override;②组织管理员 orgAdmin(按组织管人,**不可操作 admin 账号**);③激励授权面板(按人四开关:查看分享/查看… | docs/REQUIREMENTS.md#2. 角色与授权体系 |
| REQ-AIGICRM-requirements-S03-R01 | REQ-AIGICRM-requirements-S03 | docs/REQUIREMENTS.md | - **客户**:增删改查/高级筛选/导入导出;详情含联系人/财务/跟进/时间线/六项指标/客情评分;转移(审批制)/分享(即时)/释放入海。 | docs/REQUIREMENTS.md#3. 功能全景(按模块,详见 mani… |
| REQ-AIGICRM-requirements-S03-R02 | REQ-AIGICRM-requirements-S03 | docs/REQUIREMENTS.md | - **待办任务**:本人任务列表/统计,管理方创建/完成/取消;工作台角标联动。 | docs/REQUIREMENTS.md#3. 功能全景(按模块,详见 mani… |
| REQ-AIGICRM-requirements-S03-R03 | REQ-AIGICRM-requirements-S03 | docs/REQUIREMENTS.md | - **文件中心**:文件夹树+ACL;上传/替换/删除/分享;按人 10GB 配额;匿名公开下载通道(仅静态资源)。 | docs/REQUIREMENTS.md#3. 功能全景(按模块,详见 mani… |
| REQ-AIGICRM-requirements-S03-R04 | REQ-AIGICRM-requirements-S03 | docs/REQUIREMENTS.md | - **激励(四项服务)**:分类树浏览/上传佐证/查询(分享制)/已读跟踪/统计三视图(统计表/客户排行/个人排行)/阅读统计与排行榜;记录编辑/删除按授权面板。 | docs/REQUIREMENTS.md#3. 功能全景(按模块,详见 mani… |
| REQ-AIGICRM-requirements-S03-R05 | REQ-AIGICRM-requirements-S03 | docs/REQUIREMENTS.md | - **提醒**:六类(到期/开票超期/从未开票/三类分享);到期提醒每日物化跟进。 | docs/REQUIREMENTS.md#3. 功能全景(按模块,详见 mani… |
| REQ-AIGICRM-requirements-S03-R06 | REQ-AIGICRM-requirements-S03 | docs/REQUIREMENTS.md | - **审批**:捞取/延期/转移/配额四类动作;配置流(串行阶段/或签会签)优先,兜底角色+直属领导。 | docs/REQUIREMENTS.md#3. 功能全景(按模块,详见 mani… |
| REQ-AIGICRM-requirements-S03-R07 | REQ-AIGICRM-requirements-S03 | docs/REQUIREMENTS.md | - **公海**:按办事处配置池;释放/捞取(审批+原子锁)/池删除/池配置(PC)。 | docs/REQUIREMENTS.md#3. 功能全景(按模块,详见 mani… |
| REQ-AIGICRM-requirements-S03-R08 | REQ-AIGICRM-requirements-S03 | docs/REQUIREMENTS.md | - **统计**:工作台仪表盘/统计页/积分排行页(客户排行三类口径)/指标页。 | docs/REQUIREMENTS.md#3. 功能全景(按模块,详见 mani… |
| REQ-AIGICRM-requirements-S03-R09 | REQ-AIGICRM-requirements-S03 | docs/REQUIREMENTS.md | - **积分**:积分项定义/批量录入(Excel)/网格/公司级排行(**与激励分是两套体系**)。 | docs/REQUIREMENTS.md#3. 功能全景(按模块,详见 mani… |
| REQ-AIGICRM-requirements-S03-R10 | REQ-AIGICRM-requirements-S03 | docs/REQUIREMENTS.md | - **法布施**:我的觉醒三板块(每日诵读/每日随施/再读一本)+认知广场三分区与按书下钻+朋友圈式发布(三类通道)+书架管理(想读/在读/已读完/置顶/分组)+PDF 阅读器(… | docs/REQUIREMENTS.md#3. 功能全景(按模块,详见 mani… |
| REQ-AIGICRM-requirements-S03-R11 | REQ-AIGICRM-requirements-S03 | docs/REQUIREMENTS.md | - **系统管理**:用户/角色/岗位/组织/配置/字典/日志(均 PC)。 | docs/REQUIREMENTS.md#3. 功能全景(按模块,详见 mani… |
| REQ-AIGICRM-requirements-S04-R01 | REQ-AIGICRM-requirements-S04 | docs/REQUIREMENTS.md | \| 领域 \| 一句话流程 \| 文档 \| | docs/REQUIREMENTS.md#4. 业务流程索引(business/… |
| REQ-AIGICRM-requirements-S04-R03 | REQ-AIGICRM-requirements-S04 | docs/REQUIREMENTS.md | \| 客户生命周期 \| 创建→保护期(360天,开票滚动)→临期(30天)→到期→公海→捞取/转移/归档 \| [customer-lifecycle.md](business/cus… | docs/REQUIREMENTS.md#4. 业务流程索引(business/… |
| REQ-AIGICRM-requirements-S04-R04 | REQ-AIGICRM-requirements-S04 | docs/REQUIREMENTS.md | \| 审批 \| 提交(取号/定节点)→串行阶段或签会签→通过执行四类动作 \| [approval.md](business/approval.md) \| | docs/REQUIREMENTS.md#4. 业务流程索引(business/… |
| REQ-AIGICRM-requirements-S04-R05 | REQ-AIGICRM-requirements-S04 | docs/REQUIREMENTS.md | \| 激励与分享 \| 上传带佐证→分享制传阅→已读跟踪→三视图排行 \| [incentive.md](business/incentive.md) \| | docs/REQUIREMENTS.md#4. 业务流程索引(business/… |
| REQ-AIGICRM-requirements-S04-R06 | REQ-AIGICRM-requirements-S04 | docs/REQUIREMENTS.md | \| 提醒 \| 凌晨物化+admin 手动补→pending 跟进→processed→次日循环 \| [reminder.md](business/reminder.md) \| | docs/REQUIREMENTS.md#4. 业务流程索引(business/… |
| REQ-AIGICRM-requirements-S04-R07 | REQ-AIGICRM-requirements-S04 | docs/REQUIREMENTS.md | \| 数据范围 \| 五档范围×集团推导×模块细化;三类下拉分工 \| [visibility.md](business/visibility.md) \| | docs/REQUIREMENTS.md#4. 业务流程索引(business/… |
| REQ-AIGICRM-requirements-S04-R08 | REQ-AIGICRM-requirements-S04 | docs/REQUIREMENTS.md | \| 认证会话 \| 限流登录→JWT(jti 拉黑)→集团切换重签→找回密码三步 \| [security-auth.md](business/security-auth.md) \| | docs/REQUIREMENTS.md#4. 业务流程索引(business/… |
| REQ-AIGICRM-requirements-S04-R09 | REQ-AIGICRM-requirements-S04 | docs/REQUIREMENTS.md | \| 文件中心 \| ACL 授权→上传(配额差额计扣)→分享/下载 \| [file-center.md](business/file-center.md) \| | docs/REQUIREMENTS.md#4. 业务流程索引(business/… |
| REQ-AIGICRM-requirements-S04-R10 | REQ-AIGICRM-requirements-S04 | docs/REQUIREMENTS.md | \| 积分 \| 定义积分项→按期批量录入→公司级排行 \| [score.md](business/score.md) \| | docs/REQUIREMENTS.md#4. 业务流程索引(business/… |
| REQ-AIGICRM-requirements-S04-R11 | REQ-AIGICRM-requirements-S04 | docs/REQUIREMENTS.md | \| 任务 \| 创建/指派→pending→完成/取消;超期筛选 \| [task.md](business/task.md) \| | docs/REQUIREMENTS.md#4. 业务流程索引(business/… |
| REQ-AIGICRM-requirements-S04-R12 | REQ-AIGICRM-requirements-S04 | docs/REQUIREMENTS.md | \| 财务 \| 开票/回款记录→最近开票日驱动保护期→开票类提醒 \| [finance.md](business/finance.md) \| | docs/REQUIREMENTS.md#4. 业务流程索引(business/… |
| REQ-AIGICRM-requirements-S04-R13 | REQ-AIGICRM-requirements-S04 | docs/REQUIREMENTS.md | \| 系统管理 \| admin/orgAdmin 双轨管人;角色勾选即时生效 \| [system-admin.md](business/system-admin.md) \| | docs/REQUIREMENTS.md#4. 业务流程索引(business/… |
| REQ-AIGICRM-requirements-S05-R01 | REQ-AIGICRM-requirements-S05 | docs/REQUIREMENTS.md | 保护期 365 天(一年) / **捞取后短保护 180 天** / 临期窗口 30 天 / 延期一次 +365 天 / 开票超期 365 天 / 从未开票宽限 365 天(基准=… | docs/REQUIREMENTS.md#5. 关键规则数值(生产现值,2026… |
| REQ-AIGICRM-requirements-S06-R01 | REQ-AIGICRM-requirements-S06 | docs/REQUIREMENTS.md | > GPT 二轮整改清单(50 项)已并入台账:[REMEDIATION-20260924.md](REMEDIATION-20260924.md)——已上线 5 项/已裁决关闭 … | docs/REQUIREMENTS.md#6. 未决事项(截至 2026-09-… |
| REQ-AIGICRM-requirements-S06-R02 | REQ-AIGICRM-requirements-S06 | docs/REQUIREMENTS.md | \| 事项 \| 状态 \| | docs/REQUIREMENTS.md#6. 未决事项(截至 2026-09-… |
| REQ-AIGICRM-requirements-S06-R04 | REQ-AIGICRM-requirements-S06 | docs/REQUIREMENTS.md | \| 菜单-权限码 1:1 治理(2026-11-12 T5 台账) \| **契约已上(check-menu-code-uniqueness)**;存量多页面行白名单=有意多路由(s… | docs/REQUIREMENTS.md#6. 未决事项(截至 2026-09-… |
| REQ-AIGICRM-requirements-S06-R05 | REQ-AIGICRM-requirements-S06 | docs/REQUIREMENTS.md | \| 工作台菜单行 permission 恢复(任务卡T5.1默认恢复码) \| **不采纳,已有用户裁决(2026-11-12 裁决A)**: dashboard:view 退役、菜… | docs/REQUIREMENTS.md#6. 未决事项(截至 2026-09-… |
| REQ-AIGICRM-requirements-S06-R06 | REQ-AIGICRM-requirements-S06 | docs/REQUIREMENTS.md | \| 系统设置入口码 vs 页内接口码(2026-11-12 T6 台账) \| **pane 级已门控**(PermCenter: 功能与范围=system:menu:view/公海… | docs/REQUIREMENTS.md#6. 未决事项(截至 2026-09-… |
| REQ-AIGICRM-requirements-S06-R07 | REQ-AIGICRM-requirements-S06 | docs/REQUIREMENTS.md | \| T10 底座收敛台账(2026-11-12) \| ①dataScopeOverride **非死路不删**(SysUserService:393/453 活调用——用户表单→v… | docs/REQUIREMENTS.md#6. 未决事项(截至 2026-09-… |
| REQ-AIGICRM-requirements-S06-R08 | REQ-AIGICRM-requirements-S06 | docs/REQUIREMENTS.md | \| Go-Live 验收台账(2026-11-12 凌晨, 承接交付方方案) \| 逐项核查后处置: B1 工作区冻结✅(0 项, HEAD 可冻结); B2 CI 接线已修(upl… | docs/REQUIREMENTS.md#6. 未决事项(截至 2026-09-… |
| REQ-AIGICRM-requirements-S06-R09 | REQ-AIGICRM-requirements-S06 | docs/REQUIREMENTS.md | \| Go-Live 二轮复核处置(2026-11-12) \| **P0 已修**: ①CI 三处(boot-smoke 补 setup-java@4 temurin21/empty… | docs/REQUIREMENTS.md#6. 未决事项(截至 2026-09-… |
| REQ-AIGICRM-requirements-S06-R10 | REQ-AIGICRM-requirements-S06 | docs/REQUIREMENTS.md | \| 外部审计 P0 处置(2026-11-12 SJ-AUDIT-01) \| **P0-1 CRITICAL 已修**: assertDeletable 补 biz_custome… | docs/REQUIREMENTS.md#6. 未决事项(截至 2026-09-… |
| REQ-AIGICRM-requirements-S06-R11 | REQ-AIGICRM-requirements-S06 | docs/REQUIREMENTS.md | \| 行政(05)是否放开 statistics:view / task:view \| **部分销账(2026-11-12 裁决A"给全")**: 行政已补绑 statistics … | docs/REQUIREMENTS.md#6. 未决事项(截至 2026-09-… |
| REQ-AIGICRM-requirements-S06-R12 | REQ-AIGICRM-requirements-S06 | docs/REQUIREMENTS.md | \| 统计页客情/指标排行是否与激励同口径(公司级) \| 待裁决;现况=G2 客户可见范围,矩阵回归钉住 \| | docs/REQUIREMENTS.md#6. 未决事项(截至 2026-09-… |
| REQ-AIGICRM-requirements-S06-R13 | REQ-AIGICRM-requirements-S06 | docs/REQUIREMENTS.md | \| 提醒管理页取数并发化(6 请求 4 段串行+N+1) \| **主体已实施(a4077ef1,2026-10-05)**:后端 N+1 批量化+串行段并发化、前端段内并发;残留=… | docs/REQUIREMENTS.md#6. 未决事项(截至 2026-09-… |
| REQ-AIGICRM-requirements-S06-R14 | REQ-AIGICRM-requirements-S06 | docs/REQUIREMENTS.md | \| 小程序 1.0.2 上传 \| 已过时销账:当前 1.0.33(2026-11-02),上传通道正常,版本演进见 mp 后台 \| | docs/REQUIREMENTS.md#6. 未决事项(截至 2026-09-… |
| REQ-AIGICRM-requirements-S06-R15 | REQ-AIGICRM-requirements-S06 | docs/REQUIREMENTS.md | \| 小程序正式发布最后一公里 \| 用户在 mp 后台设体验版/提审;提审前确认合法域名含 https://www.aigicrm.com + **web-view 业务域名已配 w… | docs/REQUIREMENTS.md#6. 未决事项(截至 2026-09-… |
| REQ-AIGICRM-requirements-S06-R16 | REQ-AIGICRM-requirements-S06 | docs/REQUIREMENTS.md | \| customer.adjust.days(180)确切用途 \| **已核实销账(2026-11-02 用户裁决B)**:捞取后短保护期天数(捞取线=捞取日+180);原"调整日… | docs/REQUIREMENTS.md#6. 未决事项(截至 2026-09-… |
| REQ-AIGICRM-requirements-S06-R17 | REQ-AIGICRM-requirements-S06 | docs/REQUIREMENTS.md | \| org=1 静默兜底 \| **已裁决(2026-10-04):单集团部署,维持现状**——默认落主集团即正确行为,不改 \| | docs/REQUIREMENTS.md#6. 未决事项(截至 2026-09-… |
| REQ-AIGICRM-requirements-S06-R18 | REQ-AIGICRM-requirements-S06 | docs/REQUIREMENTS.md | \| 佐证文件槽去留(无书面需求出处,绑定计分公式) \| 待裁;建议补记为正式需求 \| | docs/REQUIREMENTS.md#6. 未决事项(截至 2026-09-… |
| REQ-AIGICRM-requirements-S06-R19 | REQ-AIGICRM-requirements-S06 | docs/REQUIREMENTS.md | \| 回填票路线维持 or 切"独立基准字段"(GPT 建议) \| 建议维持(切换成本>收益) \| | docs/REQUIREMENTS.md#6. 未决事项(截至 2026-09-… |
| REQ-AIGICRM-requirements-S06-R20 | REQ-AIGICRM-requirements-S06 | docs/REQUIREMENTS.md | \| **合同/合约模块** \| **已裁决(2026-10-08 用户):不需要,不做**——系统无合同实体/接口/页面,E2E 业务链=客户→跟进→开票→回款→激励→提醒,以此为… | docs/REQUIREMENTS.md#6. 未决事项(截至 2026-09-… |
| REQ-AIGICRM-requirements-S06-R21 | REQ-AIGICRM-requirements-S06 | docs/REQUIREMENTS.md | \| 两份英文 todolist 合并勾销 / PR24 csv 归档 / manifest 纳入新鲜度门禁 \| 已提出方案,待令 \| | docs/REQUIREMENTS.md#6. 未决事项(截至 2026-09-… |
| REQ-AIGICRM-requirements-S07-R10 | REQ-AIGICRM-requirements-S07 | docs/REQUIREMENTS.md | **维护规则**:功能交付若涉及数据/接口/权限/业务规则,必须同步更新 manifest 对应行与 business/ 对应篇(交付门禁);自动生成类重跑脚本;新增需求先在本册登… | docs/REQUIREMENTS.md#7. 文档地图与维护规则 |
| REQ-AIGICRM-approval-S01-R01 | REQ-AIGICRM-approval-S01 | docs/business/approval.md | - 单号 `P{年份}-NNN`(按租户分组取号,如 P2026-079)。 | docs/business/approval.md#1. 单据模型 |
| REQ-AIGICRM-approval-S01-R02 | REQ-AIGICRM-approval-S01 | docs/business/approval.md | - 状态机:`reviewing(审批中) → approved / rejected`;节点实例状态 `pending / waiting / ...`。 | docs/business/approval.md#1. 单据模型 |
| REQ-AIGICRM-approval-S01-R03 | REQ-AIGICRM-approval-S01 | docs/business/approval.md | - 单据携带:`applicant_id`、`customer_id`、`action_after_approve`(通过后动作)、`extra_data`(动作参数 JSON)。 | docs/business/approval.md#1. 单据模型 |
| REQ-AIGICRM-approval-S01-R04 | REQ-AIGICRM-approval-S01 | docs/business/approval.md | - **类型白名单(D1=A 2026-10-18)**:`claim / transfer / extend / storage`,提交入口未知类型一律 400,不落无法执行的脏… | docs/business/approval.md#1. 单据模型 |
| REQ-AIGICRM-approval-S02-R01 | REQ-AIGICRM-approval-S02 | docs/business/approval.md | 1. **优先走配置流** `biz_approval_config`(flow_type 匹配、status=1):多行=**串行阶段**,首阶段节点 pending、后续 wa… | docs/business/approval.md#2. 审批流解析(提交时定节… |
| REQ-AIGICRM-approval-S02-R02 | REQ-AIGICRM-approval-S02 | docs/business/approval.md | 2. 无配置时走**兜底流** `biz_approval_flow`:按角色+**直属领导**(沿部门树向上找 leader,最多 5 层防循环)。 | docs/business/approval.md#2. 审批流解析(提交时定节… |
| REQ-AIGICRM-approval-S02-R03 | REQ-AIGICRM-approval-S02 | docs/business/approval.md | 3. **配置了流程但解析不出任何有效审批人 → 拒绝提交并回滚**(PR-03:不产生无人可办的"审批中"假成功单据)。 | docs/business/approval.md#2. 审批流解析(提交时定节… |
| REQ-AIGICRM-approval-S03-R01 | REQ-AIGICRM-approval-S03 | docs/business/approval.md | - 批准 `approval:approve` / 驳回 `approval:reject`:仅当前节点审批人可操作。 | docs/business/approval.md#3. 审批人操作 |
| REQ-AIGICRM-approval-S03-R02 | REQ-AIGICRM-approval-S03 | docs/business/approval.md | - 节点转交 `transferNode`:**仅 admin**;终态单据不可转交。 | docs/business/approval.md#3. 审批人操作 |
| REQ-AIGICRM-approval-S04-R01 | REQ-AIGICRM-approval-S04 | docs/business/approval.md | \| 类型 \| 动作 \| 关键规则 \| | docs/business/approval.md#4. 审批通过后的执行动作(… |
| REQ-AIGICRM-approval-S04-R03 | REQ-AIGICRM-approval-S04 | docs/business/approval.md | \| `claim` 公海捞取 \| `completeClaim` 按 customerId 定位池内行 \| 提交时已原子锁池行;执行时客户已删会产生悬挂回写保护 \| | docs/business/approval.md#4. 审批通过后的执行动作(… |
| REQ-AIGICRM-approval-S04-R04 | REQ-AIGICRM-approval-S04 | docs/business/approval.md | \| `extend` 保护期延期 \| 累加 `customer.extend.days` 并按唯一公式重算到期日 \| 见 [customer-lifecycle.md](custo… | docs/business/approval.md#4. 审批通过后的执行动作(… |
| REQ-AIGICRM-approval-S04-R05 | REQ-AIGICRM-approval-S04 | docs/business/approval.md | \| `transfer` 客户转移 \| owner/部门/转移日落库 \| 双重校验(提交时+执行时):接收人在册/启用/未删+同集团,admin 豁免;解析失败显式报错随事务回滚,… | docs/business/approval.md#4. 审批通过后的执行动作(… |
| REQ-AIGICRM-approval-S04-R06 | REQ-AIGICRM-approval-S04 | docs/business/approval.md | \| `storage` 存储配额 \| `SysUserService.applyStorageQuota` 调整申请人配额 \| 锁申请人行重读当前配额,只升不降+上限复核;extr… | docs/business/approval.md#4. 审批通过后的执行动作(… |
| REQ-AIGICRM-approval-S05-R01 | REQ-AIGICRM-approval-S05 | docs/business/approval.md | - 申请资格:系统管理员(role_code=`admin`)始终可申请;非管理员须系统设置 `file.storage.apply.enabled=true` 且 userId … | docs/business/approval.md#4.1 storage 存储… |
| REQ-AIGICRM-approval-S05-R02 | REQ-AIGICRM-approval-S05 | docs/business/approval.md | - 提交 body:`{"type":"storage","extraData":"{\"quota\":<新总配额bytes>,\"reason\":\"...\"}"}`;不关… | docs/business/approval.md#4.1 storage 存储… |
| REQ-AIGICRM-approval-S05-R03 | REQ-AIGICRM-approval-S05 | docs/business/approval.md | - 提交侧:校验账户在册/启用、申请资格、quota 为正整数 bytes、**必须大于当前配额**、不超过 `file.storage.max.quota` 生效上限(默认 10… | docs/business/approval.md#4.1 storage 存储… |
| REQ-AIGICRM-approval-S05-R04 | REQ-AIGICRM-approval-S05 | docs/business/approval.md | - 落单前**忽略客户端 oldQuota**,从库重读当前配额,把 extraData 规范化为 `{"quota":new,"oldQuota":old,"reason":".… | docs/business/approval.md#4.1 storage 存储… |
| REQ-AIGICRM-approval-S05-R05 | REQ-AIGICRM-approval-S05 | docs/business/approval.md | - 审批流:`biz_approval_config` 预置 `flow_type='storage'`、审批人=admin 角色、ANY 或签;管理员可调整。旧 `biz_app… | docs/business/approval.md#4.1 storage 存储… |
| REQ-AIGICRM-approval-S05-R06 | REQ-AIGICRM-approval-S05 | docs/business/approval.md | - 执行侧:锁申请人行(`SELECT ... FOR UPDATE`)重读当前配额,复核只升不降与上限后更新;并写 `STORAGE_QUOTA_CHANGED` 审计(申请人/… | docs/business/approval.md#4.1 storage 存储… |
| REQ-AIGICRM-approval-S05-R07 | REQ-AIGICRM-approval-S05 | docs/business/approval.md | - 首版**只允许调高**,`allowDecrease=false`;降配不在本版本开放。 | docs/business/approval.md#4.1 storage 存储… |
| REQ-AIGICRM-approval-S06-R01 | REQ-AIGICRM-approval-S06 | docs/business/approval.md | - 客户必须在公海(available/pending_approval)且本人有池级捞取权限;非 all 范围用户必须**可见**该池(防绕过前端捞不可见池客户)。 | docs/business/approval.md#5. 提交侧校验(以 cla… |
| REQ-AIGICRM-approval-S06-R02 | REQ-AIGICRM-approval-S06 | docs/business/approval.md | - pending_approval 状态=他人已在申请中,拒绝。 | docs/business/approval.md#5. 提交侧校验(以 cla… |
| REQ-AIGICRM-approval-S06-R03 | REQ-AIGICRM-approval-S06 | docs/business/approval.md | - 审批中的转移单,接收人失效会在**审批人端**报错回滚(提交侧已前置拦截,执行侧为最终防线)。 | docs/business/approval.md#5. 提交侧校验(以 cla… |
| REQ-AIGICRM-approval-S07-R01 | REQ-AIGICRM-approval-S07 | docs/business/approval.md | - 审批列表按 申请人/审批人/组织 范围可见;statistics 接口按范围聚合。 | docs/business/approval.md#6. 数据范围 |

> 共 472 条规则；完整见原子级探测「规则清单」。

### E.4 错误文案目录

| 模块 | 类型 | 消息/提示 | 类.方法 | 来源 |
|---|---|---|---|---|
| approval | 业务异常 | 不支持的审批类型: | ApprovalService.normalizeApprovalType | ApprovalService.java:318 |
| approval | 业务异常 | 您已有进行中的存储空间申请，请等待审批完成后再提交 | ApprovalService.prepareStorageSubmit | ApprovalService.java:333 |
| approval | 业务异常 | 该客户不在公海中 | ApprovalService.validateClaimSubmit | ApprovalService.java:348 |
| approval | 业务异常 | 没有公海捞取权限 | ApprovalService.validateClaimSubmit | ApprovalService.java:353 |
| approval | 业务异常 | 您没有该公海池的可见权限，无法捞取 | ApprovalService.validateClaimSubmit | ApprovalService.java:359 |
| approval | 业务异常 | 该客户已被他人申请捞取，正在审批中 | ApprovalService.validateClaimSubmit | ApprovalService.java:362 |
| approval | 业务异常 | 该客户已被他人申请捞取，正在审批中 | ApprovalService.validateClaimSubmit | ApprovalService.java:375 |
| approval | 业务异常 | 客户已在公海池中，不能发起 | ApprovalService.validateCustomerGuard | ApprovalService.java:386 |
| approval | 业务异常 | 客户不存在, 无法发起保护期延期 | ApprovalService.validateExtendSubmit | ApprovalService.java:400 |
| approval | 业务异常 | 您没有该客户的查看权限, 无法发起保护期延期 | ApprovalService.validateExtendSubmit | ApprovalService.java:403 |
| approval | 业务异常 | 该客户已有进行中的保护期延期审批，请等待审批完成后再提交 | ApprovalService.validateExtendSubmit | ApprovalService.java:416 |
| approval | 业务异常 | 转移必须指定客户 | ApprovalService.validateTransferSubmit | ApprovalService.java:422 |
| approval | 业务异常 | 接收人不存在或已停用,转移失败;请转交后重试 | ApprovalService.validateTransferSubmit | ApprovalService.java:427 |
| approval | 业务异常 | 接收人不在当前集团 | ApprovalService.validateTransferSubmit | ApprovalService.java:434 |
| approval | 业务异常 | 客户不存在, 无法发起客户转移 | ApprovalService.validateTransferSubmit | ApprovalService.java:441 |
| approval | 业务异常 | 您没有该客户的查看权限, 无法发起客户转移 | ApprovalService.validateTransferSubmit | ApprovalService.java:444 |
| approval | 业务异常 | 审批流程解析出的审批人全部是申请人本人(自审自批已被禁止)，请联系管理员配置独立审批人后再提交 | ApprovalService.instantiateApprovalNodes | ApprovalService.java:480 |
| approval | 业务异常 | 审批流程已配置但无有效审批人，请联系管理员检查流程配置 | ApprovalService.instantiateFromConfig | ApprovalService.java:491 |
| approval | 业务异常 | 审批流程未配置或无有效审批人，请联系管理员配置后再提交 | ApprovalService.instantiateLegacyNodes | ApprovalService.java:517 |
| approval | 业务异常 | 无审批节点转交权限(approval:transfer) | ApprovalService.transferNode | ApprovalService.java:605 |
| approval | 业务异常 | 审批不存在或已结束,无法转交 | ApprovalService.transferNode | ApprovalService.java:610 |
| approval | 业务异常 | 审批节点不存在或不属于该审批单 | ApprovalService.transferNode | ApprovalService.java:614 |
| approval | 业务异常 | 仅待审批(pending/waiting)节点可转交 | ApprovalService.transferNode | ApprovalService.java:617 |
| approval | 业务异常 | 目标审批人不存在或已停用 | ApprovalService.transferNode | ApprovalService.java:622 |
| approval | 业务异常 | 申请人不能审批自己发起的申请(自审自批已被禁止)；请联系管理员转交审批节点 | ApprovalService.approve | ApprovalService.java:666 |
| approval | 业务异常 | 仅延期审批可调整延期天数 | ApprovalService.approve | ApprovalService.java:674 |
| approval | 业务异常 | 该审批已处理，请刷新后查看 | ApprovalService.approve | ApprovalService.java:691 |
| approval | 业务异常 | 该审批已处理，请刷新后查看 | ApprovalService.reject | ApprovalService.java:845 |
| approval | 业务异常 | 客户已进入公海，该延期审批不再适用；请驳回此单（捞取回私海后再发起） | ApprovalService.executeExtendAction | ApprovalService.java:989 |
| approval | 业务异常 | 审批通过后客户转移处理失败: | ApprovalService.executeTransferAction | ApprovalService.java:1021 |
| approval | 业务异常 | 客户已进入公海，该转移审批不再适用；请驳回此单（捞取回私海后再发起） | ApprovalService.applyTransferChange | ApprovalService.java:1037 |
| approval | 业务异常 | 接收人不存在或已停用,转移失败;请转交后重试 | ApprovalService.applyTransferChange | ApprovalService.java:1043 |
| approval | 业务异常 | 接收人不在当前集团 | ApprovalService.applyTransferChange | ApprovalService.java:1051 |
| approval | 业务异常 | 存储空间申请缺少配额信息，请重新发起 | ApprovalService.parseStorageQuotaRequest | ApprovalService.java:1124 |
| approval | 业务异常 | 存储空间申请信息格式错误，请重新发起 | ApprovalService.parseStorageQuotaRequest | ApprovalService.java:1133 |
| approval | 业务异常 | 存储空间申请缺少配额信息，请重新发起 | ApprovalService.parseStorageQuotaRequest | ApprovalService.java:1137 |
| approval | 业务异常 | 存储空间申请配额格式错误，须为整数(bytes) | ApprovalService.parseStorageQuotaRequest | ApprovalService.java:1152 |
| approval | 业务异常 | 存储空间申请配额必须是正整数(bytes) | ApprovalService.parseStorageQuotaRequest | ApprovalService.java:1155 |
| approval | 业务异常 | 存储空间申请信息生成失败，请重试 | ApprovalService.buildStorageExtraData | ApprovalService.java:1170 |
| approval | 业务异常 | 延期天数须在 1~3650 天之间 | ApprovalService.validateExtendDays | ApprovalService.java:1180 |
| approval | 业务异常 | 转移申请缺少接收人信息,请重新发起 | ApprovalService.parseTransferNewOwner | ApprovalService.java:1235 |
| approval | 业务异常 | 转移申请缺少接收人信息,请重新发起 | ApprovalService.parseTransferNewOwner | ApprovalService.java:1243 |
| approval | 业务异常 | 转移申请接收人信息格式错误,请重新发起 | ApprovalService.parseTransferNewOwner | ApprovalService.java:1249 |
| auth | 业务异常 | 操作太频繁，请稍后再试 | AuthController.forgotPasswordLookup | AuthController.java:115 |
| auth | 业务异常 | 生效预览仅系统管理员可用 | PermissionExplainController.preview | PermissionExplainController.java:38 |
| auth | 参数校验 | 用户名不能为空 | ForgotPasswordLookupRequest.— | ForgotPasswordLookupRequest.java:8 |
| auth | 参数校验 | 用户名不能为空 | ForgotPasswordResetRequest.— | ForgotPasswordResetRequest.java:9 |
| auth | 参数校验 | 验证码不能为空 | ForgotPasswordResetRequest.— | ForgotPasswordResetRequest.java:11 |
| auth | 参数校验 | 新密码不能为空 | ForgotPasswordResetRequest.— | ForgotPasswordResetRequest.java:13 |
| auth | 参数校验 | 密码长度8-30位 | ForgotPasswordResetRequest.— | ForgotPasswordResetRequest.java:14 |
| auth | 参数校验 | 用户名不能为空 | ForgotPasswordSendCodeRequest.— | ForgotPasswordSendCodeRequest.java:9 |
| auth | 参数校验 | 请选择验证方式 | ForgotPasswordSendCodeRequest.— | ForgotPasswordSendCodeRequest.java:11 |
| auth | 参数校验 | 用户名不能为空 | LoginRequest.— | LoginRequest.java:8 |
| auth | 参数校验 | 密码不能为空 | LoginRequest.— | LoginRequest.java:10 |
| auth | 业务异常 | 登录失败次数过多，请15分钟后再试 | AuthService.login | AuthService.java:85 |
| auth | 业务异常 | 登录尝试过于频繁，请稍后再试 | AuthService.login | AuthService.java:93 |
| auth | 业务异常 | 账号或密码错误 | AuthService.login | AuthService.java:118 |
| auth | 业务异常 | 无权切换到该集团 | AuthService.switchGroup | AuthService.java:185 |
| auth | 业务异常 | 登录已失效，请重新登录 | AuthService.issueWsTicket | AuthService.java:226 |
| auth | 业务异常 | 流转票不能换取实时权限票 | AuthService.issueWsTicket | AuthService.java:229 |
| auth | 业务异常 | 未登录 | AuthService.getUserInfo | AuthService.java:243 |
| auth | 业务异常 | 邮箱验证暂未开通，请使用手机验证 | AuthService.sendResetCode | AuthService.java:377 |
| auth | 业务异常 | 操作太频繁，请稍后再试 | AuthService.sendResetCode | AuthService.java:383 |
| auth | 业务异常 | 操作太频繁，请稍后再试 | AuthService.sendResetCode | AuthService.java:389 |
| auth | 业务异常 | 短信发送失败: | AuthService.sendResetCode | AuthService.java:424 |
| auth | 业务异常 | 短信发送失败，请稍后重试 | AuthService.sendResetCode | AuthService.java:431 |
| auth | 业务异常 | 验证码错误或已过期 | AuthService.resetPassword | AuthService.java:444 |
| auth | 业务异常 | 验证码错误次数过多，请15分钟后再试 | AuthService.resetPassword | AuthService.java:452 |
| auth | 业务异常 | 验证码错误或已过期 | AuthService.resetPassword | AuthService.java:464 |
| auth | 业务异常 | 用户不存在 | AuthService.findActiveUser | AuthService.java:487 |
| auth | 业务异常 | 账号已被禁用 | AuthService.findActiveUser | AuthService.java:490 |
| common | 业务异常 | 无有效集团归属 | FormDraftController.save | FormDraftController.java:41 |
| common | 业务异常 | 草稿内容不能为空 | FormDraftController.save | FormDraftController.java:43 |
| common | 业务异常 | 无有效集团归属 | FormDraftController.forceSave | FormDraftController.java:58 |
| common | 业务异常 | 草稿内容不能为空 | FormDraftController.forceSave | FormDraftController.java:60 |
| customer | 业务异常 | 客户名称不能为空 | CustomerController.create | CustomerController.java:179 |
| customer | 业务异常 | 缺少客户信息 | CustomerController.createFull | CustomerController.java:211 |
| customer | 业务异常 | 保存客情指标需要客户编辑权限 | CustomerController.createFull | CustomerController.java:215 |
| customer | 业务异常 | 缺少客户信息 | CustomerController.updateFull | CustomerController.java:263 |
| customer | 业务异常 | 跟进内容不能为空 | CustomerController.addLog | CustomerController.java:315 |
| customer | 业务异常 | 客户不存在或无权访问 | CustomerController.release | CustomerController.java:443 |
| customer | 业务异常 | 只有客户负责人才能释放客户 | CustomerController.release | CustomerController.java:448 |
| customer | 业务异常 | 该客户所属办事处未配置公海池，无法释放 | CustomerController.release | CustomerController.java:452 |
| customer | 业务异常 | 不能共享给其他集团用户（目标用户不在当前集团） | CustomerContactShareService.addShares | CustomerContactShareService.java:70 |
| customer | 业务异常 | 无有效集团归属，禁止共享 | CustomerContactShareService.addShares | CustomerContactShareService.java:73 |
| customer | 业务异常 | 联系人不存在或不属于该客户 | CustomerContactShareService.updateContac… | CustomerContactShareService.java:199 |
| customer | 业务异常 | 联系人不存在或不属于该客户 | CustomerContactShareService.deleteContac… | CustomerContactShareService.java:210 |
| customer | 业务异常 | 仅待核对状态可确认 | CustomerFinanceService.confirmInvoice | CustomerFinanceService.java:101 |
| customer | 业务异常 | 作废必须填写原因 | CustomerFinanceService.voidInvoice | CustomerFinanceService.java:114 |
| customer | 业务异常 | 该发票已作废 | CustomerFinanceService.voidInvoice | CustomerFinanceService.java:121 |
| customer | 业务异常 | 仅待核对状态可确认 | CustomerFinanceService.confirmPayment | CustomerFinanceService.java:138 |
| customer | 业务异常 | 作废必须填写原因 | CustomerFinanceService.voidPayment | CustomerFinanceService.java:151 |
| customer | 业务异常 | 该回款已作废 | CustomerFinanceService.voidPayment | CustomerFinanceService.java:158 |
| customer | 业务异常 | 请填写删除原因（财务记录删除必须留痕） | CustomerFinanceService.deleteInvoice | CustomerFinanceService.java:177 |
| customer | 业务异常 | 请填写删除原因（财务记录删除必须留痕） | CustomerFinanceService.deletePayment | CustomerFinanceService.java:299 |
| customer | 业务异常 | 五项指标分值须在 0-3 之间(每项四档) | CustomerIndicatorService.validateIndicat… | CustomerIndicatorService.java:68 |
| customer | 业务异常 | 客情·商务关系深度分值须在 0-3 之间 | CustomerIndicatorService.saveRelationshi… | CustomerIndicatorService.java:80 |
| customer | 业务异常 | 客户名称不能为空 | CustomerNameNormalizer.normalizeOrThrow | CustomerNameNormalizer.java:43 |
| customer | 业务异常 | 客户名称不能超过 | CustomerNameNormalizer.normalizeOrThrow | CustomerNameNormalizer.java:47 |
| customer | 业务异常 | 客户不存在或无权访问 | CustomerService.getById | CustomerService.java:159 |

> 共 563 条校验/业务提示；完整见登记册「消息目录」。

### E.5 字段级示例

| 项 | 内容 |
|---|---|
| UI 标签 | 客户全称 |
| API 字段 | customerName |
| DB 列 | biz_customer.customer_name |
| 类型 | String |
| 必填 | 是（业务） |
| 默认 | — |
| 校验 | 非空；归一化查重；超长拦截 |
| 权限 | customer:add / customer:edit |
| 错误文案 | 客户名称不能为空 / 已存在同名客户 |
| 来源 | CustomerService.create / CustomerController.java:175 |

## 附录 F：API 契约模板

> 本附录按模板 F.1–F.7 结构填写 AIGICRM 实例。

### F.1 端点契约

| HTTP | 路径 | 权限码 | 控制器 | Service | Feature Key |
|---|---|---|---|---|---|
| GET | /api/approval/config/list | system:config:view | ApprovalConfigController | configService.list | system.config |
| POST | /api/approval/config/ | system:config:edit | ApprovalConfigController | configService.create | system.config |
| PUT | /api/approval/config/{id} | system:config:edit | ApprovalConfigController | configService.update | system.config |
| DELETE | /api/approval/config/{id} | system:config:edit | ApprovalConfigController | configService.delete | system.config |
| GET | /api/approval/list | approval:view | ApprovalController | approvalService.page | approval.list, approval.detail, approval.approve, … |
| GET | /api/approval/{id} | approval:view | ApprovalController | approvalService.detail | approval.list, approval.detail, approval.approve, … |
| POST | /api/approval/submit | approval:view | ApprovalController | approvalService.submit | approval.list, approval.detail, approval.approve, … |
| PUT | /api/approval/{id}/nodes/{nodeId}/transfer | approval:transfer | ApprovalController | approvalService.transferNode | approval.list, approval.detail, approval.approve, … |
| POST | /api/approval/{id}/approve | approval:approve | ApprovalController | approvalService.approve | approval.list, approval.detail, approval.approve, … |
| POST | /api/approval/{id}/reject | approval:reject | ApprovalController | approvalService.reject | approval.list, approval.detail, approval.approve, … |
| GET | /api/approval/statistics | approval:view | ApprovalController | approvalService.statistics | approval.list, approval.detail, approval.approve, … |
| POST | /api/auth/login | （公开/未注解） | AuthController | authService.login | auth.login, auth.passwordRecovery, auth.currentUse… |
| GET | /api/auth/info | （公开/未注解） | AuthController | authService.getUserInfo | auth.login, auth.passwordRecovery, auth.currentUse… |
| GET | /api/auth/perm-epoch | （公开/未注解） | AuthController | authService.currentPermEpoch | auth.login, auth.passwordRecovery, auth.currentUse… |
| POST | /api/auth/logout | （公开/未注解） | AuthController | authService.logout | auth.login, auth.passwordRecovery, auth.currentUse… |
| GET | /api/auth/ws-ticket | （公开/未注解） | AuthController | authService.issueWsTicket | auth.login, auth.passwordRecovery, auth.currentUse… |
| POST | /api/auth/switch-group | （公开/未注解） | AuthController | authService.switchGroup | auth.login, auth.passwordRecovery, auth.currentUse… |
| POST | /api/auth/forgot-password/lookup | （公开/未注解） | AuthController | authService.lookupRateLimited | auth.login, auth.passwordRecovery, auth.currentUse… |
| POST | /api/auth/forgot-password/send-code | （公开/未注解） | AuthController | authService.sendResetCode | auth.login, auth.passwordRecovery, auth.currentUse… |
| POST | /api/auth/forgot-password/reset | （公开/未注解） | AuthController | authService.resetPassword | auth.login, auth.passwordRecovery, auth.currentUse… |
| GET | /api/auth/permission-explain | （公开/未注解） | PermissionExplainController | explainService.explain | auth.login |
| GET | /api/auth/permission-explain/preview/{userId} | system:config:view | PermissionExplainController | explainService.explainUser | auth.login |
| GET | /api/draft/{draftType} | （公开/未注解） | FormDraftController | FormDraftService.toRow |  |
| PUT | /api/draft/{draftType} | （公开/未注解） | FormDraftController | FormDraftService.toRow |  |
| PUT | /api/draft/{draftType}/force | （公开/未注解） | FormDraftController | FormDraftService.toRow |  |
| DELETE | /api/draft/{draftType} | （公开/未注解） | FormDraftController | draftService.deleteDraft |  |
| GET | /api/common/scope/users | （公开/未注解） | ScopeController | scopeService.visibleUsers |  |
| GET | /api/common/scope/depts | （公开/未注解） | ScopeController | scopeService.visibleDeptTree |  |
| GET | /api/customer/list | customer:view | CustomerController | customerService.pageList | customer.list, customer.detail, customer.add, cust… |
| GET | /api/customer/list/counts-by-filter | customer:view | CustomerController | customerService.countByDevType | customer.list, customer.detail, customer.add, cust… |
| GET | /api/customer/list/counts | customer:view | CustomerController | customerService.listScopeCounts | customer.list, customer.detail, customer.add, cust… |
| GET | /api/customer/group-names | customer:add\|customer:edit | CustomerController | customerService.listGroupNames | customer.list, customer.detail, customer.add, cust… |
| GET | /api/customer/{id} | customer:view | CustomerController | accessService.assertCanView | customer.list, customer.detail, customer.add, cust… |
| POST | /api/customer/add | customer:add | CustomerController | customerService.create | customer.list, customer.detail, customer.add, cust… |
| PUT | /api/customer/{id} | customer:edit | CustomerController | accessService.assertCanEdit | customer.list, customer.detail, customer.add, cust… |
| POST | /api/customer/full | customer:add | CustomerController | customerService.createWithIndicator | customer.list, customer.detail, customer.add, cust… |
| PUT | /api/customer/{id}/full | customer:edit | CustomerController | accessService.assertCanEdit | customer.list, customer.detail, customer.add, cust… |
| POST | /api/customer/{id}/archive | customer:edit | CustomerController | customerService.archive | customer.list, customer.detail, customer.add, cust… |
| POST | /api/customer/{id}/restore | customer:edit | CustomerController | customerService.restore | customer.list, customer.detail, customer.add, cust… |
| DELETE | /api/customer/{id} | customer:delete | CustomerController | accessService.assertCanDelete | customer.list, customer.detail, customer.add, cust… |
| GET | /api/customer/{id}/logs | customer:view | CustomerController | accessService.assertCanView | customer.list, customer.detail, customer.add, cust… |
| GET | /api/customer/{id}/events | customer:view | CustomerController | accessService.assertCanView | customer.list, customer.detail, customer.add, cust… |
| POST | /api/customer/{id}/logs | customer:edit | CustomerController | accessService.assertCanEdit | customer.list, customer.detail, customer.add, cust… |
| GET | /api/customer/statistics | customer:view | CustomerController | customerService.getStatistics | customer.list, customer.detail, customer.add, cust… |
| GET | /api/customer/{id}/invoices | customer:view | CustomerController | accessService.assertCanView | customer.list, customer.detail, customer.add, cust… |
| GET | /api/customer/{id}/invoices/summary | customer:view | CustomerController | accessService.assertCanView | customer.list, customer.detail, customer.add, cust… |
| GET | /api/customer/{id}/stage-amounts | customer:view | CustomerController | accessService.assertCanView | customer.list, customer.detail, customer.add, cust… |
| POST | /api/customer/{id}/stage-amounts | finance:manage\|customer:finance:edit\|customer:edit\|finance:view | CustomerController | accessService.assertCanManageFinance | customer.list, customer.detail, customer.add, cust… |
| GET | /api/customer/{id}/indicator | customer:view | CustomerController | accessService.assertCanView | customer.list, customer.detail, customer.add, cust… |
| POST | /api/customer/{id}/indicator | customer:edit | CustomerController | accessService.assertCanEdit | customer.list, customer.detail, customer.add, cust… |
| PUT | /api/customer/{id}/relationship | customer:edit | CustomerController | accessService.assertCanEdit | customer.list, customer.detail, customer.add, cust… |
| GET | /api/customer/{id}/shares | customer:view | CustomerController | accessService.assertCanView | customer.list, customer.detail, customer.add, cust… |
| POST | /api/customer/{id}/shares | customer:edit | CustomerController | accessService.assertCanEdit | customer.list, customer.detail, customer.add, cust… |
| DELETE | /api/customer/{id}/shares/{userId} | customer:edit | CustomerController | accessService.assertCanEdit | customer.list, customer.detail, customer.add, cust… |
| POST | /api/customer/{id}/release | customer:edit | CustomerController | accessService.assertCanEdit | customer.list, customer.detail, customer.add, cust… |
| GET | /api/customer/users/simple | customer:view | CustomerController | customerService.getSimpleUserList | customer.list, customer.detail, customer.add, cust… |
| GET | /api/customer/{id}/contacts | customer:view | CustomerController | accessService.assertCanView | customer.list, customer.detail, customer.add, cust… |
| POST | /api/customer/{id}/contacts | customer:edit | CustomerController | accessService.assertCanEdit | customer.list, customer.detail, customer.add, cust… |
| PUT | /api/customer/{id}/contacts/{contactId} | customer:edit | CustomerController | accessService.assertCanEdit | customer.list, customer.detail, customer.add, cust… |
| DELETE | /api/customer/{id}/contacts/{contactId} | customer:edit | CustomerController | accessService.assertCanEdit | customer.list, customer.detail, customer.add, cust… |

> 节选 60 条；完整 352 条见 7.1 与登记册「API契约」。

### F.2 请求/响应 Schema

```text
POST /api/customer/add
Request:  BizCustomer { customerName, devType, industry, ownerId, officeId, regionId, deptId, registerDate, contacts[] }
Response: Result<Long> { code:200, message:"ok", data:<customerId> }

POST /api/approval/{id}/approve
Request:  { comment?: string, extendDays?: 1..3650 }
Response: Result<Void> { code:200, message:"ok" }

POST /api/file/upload
Request:  multipart/form-data { file, folderId?, bizType?, bizId? }
Response: Result<FileVO> { id, name, size, url, private }
```

> Schema 以接口实际入参/返回为准；完整请求/响应见登记册「API契约」的“请求参数/响应”列。

### F.3 错误码目录

| 错误码 | 含义 | HTTP | 提示 | 恢复 |
|---|---|---|---|---|
| 400 | 参数非法/业务校验失败 | 400 | 具体 message（见消息目录） | 修正后重试 |
| 401 | 未登录/Token 失效 | 401 | 请重新登录 | 登录 |
| 403 | 无功能码/超范围/对象授权失败 | 403 | 无权限或数据不存在 | 申请权限/切换范围 |
| 404 | 对象不存在或不可见 | 404 | 数据不存在 | 刷新/返回 |
| 409 | 重复/状态冲突（如重复审批） | 409/业务提示 | 该审批已处理/重名 | 刷新后重试 |
| 500 | 未预期异常 | 500 | 系统繁忙 | 重试/联系管理员 |

### F.4 分页/排序/筛选

- 分页：MyBatis-Plus `IPage`，参数名以各接口为准；未统一封装。
- 排序：多按 `created_at desc`/业务字段；未统一白名单。
- 筛选：客户列表支持关键词/行业/部门/状态/保护期；其他模块见页面与接口。

| 列表接口 | 分页 | 筛选（已知） |
|---|---|---|
| GET /api/customer/list | 是 | keyword/industry/dept/status/protection |
| GET /api/file/list | 是 | folder/type/keyword |
| GET /api/approval/list | 是 | type/status/scope |
| GET /api/incentive/records | 是 | customer/category/period |
| GET /api/fabushi/posts/ | 是 | 分区/作者/时间 |

### F.5 并发/幂等/重试

- 审批：节点条件更新 `pending→approved`，并发只成功一次；
- 捞取：`available→pending_approval` 原子锁；
- 重复提交：未统一幂等键；以唯一约束/条件更新兜底；
- 重试：客户端重试未定义；服务端无统一退避/熔断。

### F.6 事件/Webhook

| 事件 | 触发 | 载荷 | 消费方 | 重试/死信 |
|---|---|---|---|---|
| 权限刷新 | 角色/用户/部门/配置变更 | permEpoch/功能码/范围 | PC/MP 客户端 | 1 秒轮询兜底 |
| 审批待办 | 提交/通过/驳回 | 审批ID/类型/节点 | 审批列表/工作台计数 | 无推送（GAP） |
| 外部 Webhook | 无 | — | — | 未实现 |

### F.7 兼容/废弃

- API 版本：无 `/v1` 前缀，路径即契约；破坏性变更需 DEC。
- 废弃字段：`biz_customer.group_id`、`biz_customer.legal_entity_id`（迁移加列但从未回填，全表 NULL；集团名/分公司名直接存字符串）。
- 小程序 web-view 依赖需过内核兼容门（K-ENG-FE-001）。

## 附录 G：权限矩阵模板

> 本附录按模板 G.1–G.5 结构填写 AIGICRM 实例。

### G.1 五个维度

| 维度 | 本项目实现 | 备注 |
|---|---|---|
| 功能码 | `@PreAuthorize` + 权限码 | 如 customer:add |
| 数据范围 | 7 档 / 技术档（all/region/office/dept/team/self/custom） | DEC-015 待裁决 |
| 对象/行级 | 负责人/分享/文件 ACL/private/审批节点/池级授权 | 按模块 |
| 字段级 | 注册日/财务等字段码 | 矩阵待补 |
| 租户/集团 | 单集团 fail-closed；无集团=不可见 | 跨集团为预留 |

### G.2 决策优先级

| 顺序 | 规则 | 结果 |
|---|---|---|
| 1 | 未认证 | 401 |
| 2 | DENY/显式拒绝 | 403 |
| 3 | 无功能码 | 403 |
| 4 | 超出数据范围 | 403/空 |
| 5 | 对象授权不通过 | 403/404 |
| 6 | 字段级不可见 | 脱敏/隐藏 |
| 7 | 全部通过 | 允许 |

### G.3 权限矩阵

| 角色 | 默认数据范围 | 客户 | 审批 | 文件 | 激励 | 公海 | 系统管理 | 法布施 | 备注 |
|---|---|---|---|---|---|---|---|---|---|
| admin | all（可跨集团） | 全部客户；动作需真实持码 | 全部审批；通过/驳回需码 | 全部文件；动作需码 | 全部激励 | 全部池；池级授权仍校验 | 全部系统管理 | 全部 | 数据全通不等于动作全通 |
| 0 销售总监 | custom 自定义组织集 | 组织集内客户；可转移/延期 | 可见下级/组织范围审批；按节点 | 组织集内文件；对象授权 | 组织集内激励；分享制 | 组织集内池 | 按授权码；默认非全量 | 按权限 | 可看下级，但不是 admin |
| 05 行政 | office | 办事处范围客户；无 customer:edit 不能改 | 按授权码/节点 | 办事处范围文件 | 按授权/分享 | 办事处范围池 | 持用户管理等敏感码 | 按权限 | 行政不等于系统管理员 |
| 06 销售员 | team | 本人/团队客户；可新建/编辑/发起审批 | 只看自己节点/自己申请 | 本人/团队文件 | 本人+已分享激励 | 可申请捞取 | 默认无 | 按权限 | 一线角色，范围最小 |
| 组织管理员 orgAdmin | 授权组织 | 按组织管人；不可操作 admin | 按授权 | 按授权 | 按授权 | 按授权 | 用户/组织管理子集 | 按权限 | 不是系统管理员 |
| 审批人（节点角色） | 按流程节点 | 不固定 | 只看当前 pending 节点；通过/驳回 | — | — | claim 审批 | — | — | 审批人是节点分配，不是固定角色 |
| 普通员工 | self/team | 按授权 | 按授权 | 按授权 | 按授权 | 按授权 | 无 | 按权限 | 以权限码为准 |

### G.4 权限测试矩阵

| 用例 | 角色 | 动作 | 预期 |
|---|---|---|---|
| C1 | 销售员 | 看本人范围内客户 | 200 |
| C2 | 销售员 | 看他人未分享客户 | 403/空 |
| C3 | 销售员 | 新增客户（有码） | 200 |
| C4 | 销售员 | 新增客户（无码） | 403 |
| C5 | 总监 | 转移下级客户 | 200/走审批 |
| C6 | 行政 | 编辑客户（无 edit） | 403 |
| C7 | admin | 看他人 private 文件 | 403/404（DEC-020） |
| C8 | 外部/未登录 | 任意接口 | 401 |

### G.5 规则

- 后端是最终边界；前端显隐只是体验；
- 数据范围在查询层拼 wrapper，导出/统计同源；
- 对象/字段/租户逐层校验，DENY 优先；
- 权限变更 ≤1s 生效（BLOCKED）。

## 附录 H：消息目录模板

> 本附录按模板 H.1–H.5 结构填写 AIGICRM 实例。

### H.1 消息清单

| 触发 | 接收人 | 通道 | 消息/结果 | 代码/证据 | 状态 |
|---|---|---|---|---|---|
| 提交审批（claim/transfer/extend/storage） | 当前节点审批人 | 站内待办（/approval 待审批页签 + 工作台计数） | 待审批单：类型/申请人/客户/单号 | ApprovalService.submit/instantiateApprovalNodes | 无站内信/推送；若需求要求“审批人消息”=GAP |
| 审批通过/驳回 | 申请人 | 审批列表状态（/approval 我发起） | 状态：已通过/已驳回；意见 | ApprovalService.finalizeApproval/reject | 无推送 |
| 审批节点转交 | 新审批人 | 待办节点 | 待审批单转交 | ApprovalService.transferNode | 无推送 |
| 客户到期/临期 | 客户负责人 | 提醒列表/工作台角标 | 到期/临期提醒 | CustomerExpireTask/ReminderService | 无外部推送 |
| 客户分享 | 接收人 | 分享提醒/客户可见 | 分享提醒 | CustomerContactShareService/ReminderService | 无推送 |
| 公海捞取申请 | 审批人 | 待办 | 捞取审批 | ApprovalService.validateClaimSubmit | 无推送 |
| 存储配额审批 | 审批人/申请人 | 待办/配额结果 | storage 审批/配额更新 | ApprovalService/SysUserService.applyStorageQuota | 无推送 |
| 权限变更 | 在线客户端 | WebSocket/1s轮询 | 权限/菜单/按钮更新 | PermEpochService/PermWebSocketHandler | 客户端≤1s BLOCKED |
| 任务指派 | 责任人 | 任务列表/工作台角标 | 我的任务+1 | TaskService | 无推送 |
| 法布施订阅提醒 | 用户 | 小程序订阅消息（未实现）/应用内 | 阅读/发布提醒 | D11 | 未实现；应用内降级 |
| 系统审计 | 管理员 | 日志页 | 登录/操作/权限审计 | SysLogService | 无推送 |

### H.2 模板结构

| 字段 | 说明 |
|---|---|
| 消息ID | 唯一编号 |
| 触发 | 事件/动作 |
| 接收人 | 角色/用户 |
| 通道 | 站内/推送/邮件/IM |
| 模板 | 标题/正文变量 |
| 时机 | 即时/汇总 |
| 重试/降级 | 失败策略 |

### H.3 失败处理

- 当前无统一消息重试/死信；审批无站内信/推送（GAP）；微信订阅消息未接（D11）。

### H.4 示例

| 项 | 内容 |
|---|---|
| 消息ID | MSG-APR-001 |
| 触发 | 提交审批 |
| 接收人 | 当前节点审批人 |
| 通道 | 站内待办 + 工作台计数 |
| 模板 | 待审批单：类型/申请人/客户/单号 |
| 时机 | 即时 |
| 重试/降级 | 无（未实现） |

### H.5 规则

- 业务通知与校验提示分开登记；
- 提示不得泄露对象存在性/敏感字段；
- 每条消息有接收人、通道、时机；缺失记 GAP。

## 附录 I：测试矩阵模板

> 本附录按模板 I.1–I.5 结构填写 AIGICRM 实例。

### I.1 测试清单

| 测试ID | 类型 | 模块 | 场景/主题 | 期望 | 状态 |
|---|---|---|---|---|---|
| T-REQ-AUTH-001 | 场景 | 认证与账号 | 登录 | 成功：跳首页/工作台；失败：中性“账号或密码错误”；账号停用/改密后旧 token 失效 | 待补运行态 |
| T-REQ-AUTH-002 | 场景 | 认证与账号 | 找回密码 | 成功：提示重置成功并回登录；不存在/停用账号中性返回；验证码错误/过期 400 | 静态已核 |
| T-REQ-AUTH-003 | 场景 | 认证与账号 | 个人中心 | 成功：改密后强制重新登录；登出回登录页；无权限 401 | 静态已核 |
| T-REQ-DASH-001 | 场景 | 工作台 | 工作台 | 返回统计卡、快捷入口、待办/待审批计数；无权限的卡片不显示 | 静态已核 |
| T-REQ-CUST-001 | 场景 | 客户管理 | 客户列表 | 返回分页列表、统计卡、行按钮权限；导出 Excel；越权返回空/403 | 静态已核 |
| T-REQ-CUST-002 | 场景 | 客户管理 | 新增客户 | 成功 Result.ok(id)，回列表/详情；重名/缺名 400；无权限 403 | 静态已核 |
| T-REQ-CUST-003 | 场景 | 客户管理 | 客户详情 | 返回详情 JSON 与按钮权限；越权 404；子资源按权限隐藏 | 静态已核 |
| T-REQ-CUST-004 | 场景 | 客户管理 | 财务/指标/客情 | 成功刷新详情/统计；金额非法 400；越权 403 | 静态已核 |
| T-REQ-CUST-005 | 场景 | 客户管理 | 编辑客户/字段权限 | 成功刷新；缺字段码 400 FIELD_PERM_REQUIRED；越权 403 | 静态已核 |
| T-REQ-CUST-006 | 场景 | 客户管理 | 转移客户 | 提交成功提示“已提交审批”；审批人待审批出现；通过后 owner/dept/transfer_date 更新；驳回退回 | GAP |
| T-REQ-CUST-007 | 场景 | 客户管理 | 客户分享 | 成功提示；接收人列表/详情出现客户；撤销后消失 | 待补运行态 |
| T-REQ-CUST-008 | 场景 | 客户管理 | 客户释放 | 成功提示；列表/公海出现；负责人/池信息更新 | 静态已核 |
| T-REQ-CUST-009 | 场景 | 客户管理 | 客户导入/导出 | 导入返回成功/失败/警告行汇总；导出下载 Excel；超限报错/截断 | 静态已核 |
| T-REQ-TASK-001 | 场景 | 待办任务 | 我的任务 | 返回任务列表/详情；创建成功；越权 403 | 静态已核 |
| T-REQ-TASK-002 | 场景 | 待办任务 | 任务处理 | 成功刷新列表/角标；重复操作 400 | 静态已核 |
| T-REQ-FILE-001 | 场景 | 文件管理 | 上传 | 成功返回文件行；超配额/类型/大小 400；无权限 403 | 静态已核 |
| T-REQ-FILE-002 | 场景 | 文件管理 | 列表/下载/预览 | 返回文件树/列表/预览/下载；越权 403/404 | 静态已核 |
| T-REQ-FILE-003 | 场景 | 文件管理 | 分享/替换/删除/恢复 | 成功刷新；无权限 403；引用中拒删 | 待补运行态 |
| T-REQ-FILE-004 | 场景 | 文件管理 | 文件夹/ACL/配额 | 成功刷新树/授权/配额；超配额提示；无权限 403 | 待补运行态 |
| T-REQ-INC-001 | 场景 | 四项激励 | 激励上传 | 成功返回记录；缺附件/分类 400；越权 403 | 静态已核 |
| T-REQ-INC-002 | 场景 | 四项激励 | 激励查询/已读 | 返回记录/详情/已读状态；未授权 404 | 静态已核 |
| T-REQ-INC-003 | 场景 | 四项激励 | 激励统计/排行 | 返回统计表/排行/导出；无权限 403 | 静态已核 |
| T-REQ-INC-004 | 场景 | 四项激励 | 激励编辑/删除 | 成功刷新/重算；越权 403 | 待补运行态 |
| T-REQ-REM-001 | 场景 | 提醒管理 | 提醒列表/角标 | 返回提醒列表/计数；越权 403 | 待补运行态 |
| T-REQ-REM-002 | 场景 | 提醒管理 | 提醒处理/删除 | 成功刷新列表/角标；重复处理幂等 | 待补运行态 |
| T-REQ-REM-003 | 场景 | 提醒管理 | 提醒生成/去重 | 生成/清理提醒；失败记日志 | 待补运行态 |
| T-REQ-APR-001 | 场景 | 审批管理 | 提交审批 | 成功返回提交成功；类型不支持/无权限/客户不合法 400/403 | 静态已核 |
| T-REQ-APR-002 | 场景 | 审批管理 | 审批列表/详情 | 返回列表/详情/计数；越权 404/403 | 静态已核 |
| T-REQ-APR-003 | 场景 | 审批管理 | 审批通过 | 成功刷新；重复处理 400“该审批已处理”；越权 403 | 待补运行态 |
| T-REQ-APR-004 | 场景 | 审批管理 | 驳回/转交/超时 | 成功刷新；重复操作 400；越权 403 | 待补运行态 |
| T-REQ-APR-005 | 场景 | 审批管理 | 审批消息/待办 | 返回待审批列表/计数；无站内信/推送 | GAP |
| T-REQ-SEA-001 | 场景 | 公海管理 | 公海池/捞取 | 成功提示“已提交”；池行审批中；审批人待办；驳回/超时回 available | 待补运行态 |
| T-REQ-SEA-002 | 场景 | 公海管理 | 释放入海 | 成功提示；公海出现 | 静态已核 |
| T-REQ-SEA-003 | 场景 | 公海管理 | 公海配置 | 成功刷新配置；非法 400；无权限 403 | 静态已核 |
| T-REQ-STAT-001 | 场景 | 统计分析 | 统计页 | 返回统计卡/图表/明细；越权 403 | 待补运行态 |
| T-REQ-STAT-002 | 场景 | 统计分析 | 客户排行 | 返回排行/明细/导出；越权 403 | 待补运行态 |
| T-REQ-STAT-003 | 场景 | 统计分析 | 核心客户六项指标 | 返回指标/排名/客户排行 | 静态已核 |
| T-REQ-SCORE-001 | 场景 | 积分管理 | 学分录入 | 成功刷新网格/排行；越权 403；分值越界 400 | 静态已核 |
| T-REQ-SCORE-002 | 场景 | 积分管理 | 学分排行 | 返回排行/明细/导出；越权 403 | 静态已核 |
| T-REQ-SYS-001 | 场景 | 系统管理 | 人员管理 | 成功刷新列表；越权 403；非法 400 | 静态已核 |
| T-REQ-SYS-002 | 场景 | 系统管理 | 角色/权限中心 | 成功刷新；越权 403；非法范围 400 | 待补运行态 |
| T-REQ-SYS-003 | 场景 | 系统管理 | 组织/部门/集团 | 成功刷新；跨集团 403；有子部门拒删 | 静态已核 |
| T-REQ-SYS-004 | 场景 | 系统管理 | 岗位/规则 | 成功刷新；越权 403；重复编码 400 | 待补运行态 |
| T-REQ-SYS-005 | 场景 | 系统管理 | 配置/日志 | 成功刷新；非法 400；越权 403 | 静态已核 |
| T-REQ-SYS-006 | 场景 | 系统管理 | 回收站 | 成功恢复/删除；校验失败 400；越权 403 | 待补运行态 |
| T-REQ-FAB-001 | 场景 | 法布施 | 书目/章节 | 返回书目/章节；无权限 404/403 | 静态已核 |
| T-REQ-FAB-002 | 场景 | 法布施 | 阅读/书架 | 返回书架/进度/书签/记录；无权限 403 | 静态已核 |
| T-REQ-FAB-003 | 场景 | 法布施 | 三通道发布 | 成功返回帖子；缺书/章节 400；越权 403 | 静态已核 |
| T-REQ-FAB-004 | 场景 | 法布施 | 认知广场互动 | 返回信息流/详情/互动结果；越权 404 | 待补运行态 |
| T-REQ-FAB-005 | 场景 | 法布施 | 书目/内容治理 | 成功刷新；无权限 403；非法状态待裁决 | 静态已核 |
| T-REQ-FAB-006 | 场景 | 法布施 | 统计/我的觉醒 | 返回统计卡/榜单/进度/导出；越权 403 | 待补运行态 |
| T-REQ-PROF-001 | 场景 | 个人中心 | 应用中心 | 返回可见模块卡片；无权限不显示 | 静态已核 |
| T-REQ-PROF-002 | 场景 | 个人中心 | 个人中心/反馈/微信/法务 | 返回个人资料/草稿/说明页；无服务端提交 | 静态已核 |
| T-REQ-PROF-003 | 场景 | 个人中心 | 权限诊断 | 返回诊断信息；可复制权限串 | 静态已核 |
| T-REQ-PERM-001 | 场景 | 权限与范围 | 权限变更→生效 | 管理员保存成功；用户端按钮/菜单/页面更新；撤权后 1s 内退出 | 待补运行态 |
| T-REQ-PERM-002 | 场景 | 权限与范围 | 数据范围可见性 | 返回范围内数据；越权空/403；admin 全量 | 静态已核 |
| T-DEC-AIGICRM-001 | 差异 | fabushi | 法布施章节树未复用书目状态门 | 章节树复用书目详情的状态门；或明确章节元数据可公开并让书目详情规则一致。以未授权pending/disabled书目ID做接口负例验证。 | 已裁决/待运行 |
| T-DEC-AIGICRM-002 | 差异 | fabushi | 法布施书目审核状态迁移未定义/未限制 | 在需求中明确pending→approved/rejected、approved↔disabled等状态迁移；按裁决加入状态前置条件、并发条… | 已裁决/待运行 |
| T-DEC-AIGICRM-003 | 差异 | incentive | 激励阅读统计的成员上限 | 明确统计仅展示前100成员，或改为不丢成员的分页/聚合方案；补充超限提示和总数。 | 已裁决/待运行 |
| T-DEC-AIGICRM-004 | 差异 | incentive | 个人排行规格与当前范围过滤实现不一致 | 检索并引用2026-11-04后是否有更新的用户裁决；有则同步REQUIREMENTS/business/manifest，否则恢复公司级聚… | 已裁决/待运行 |
| T-DEC-AIGICRM-005 | 差异 | incentive | 激励查询分享制与组织范围查询实现冲突 | 修订分享制规则/manifest以反映组织范围+本人例外，或按后续有效裁决恢复分享制过滤；同时复核客户排行、阅读标记入口与已读统计采用的口径… | 已裁决/待运行 |
| T-DEC-AIGICRM-006 | 差异 | sea | 公海编辑与客户编辑权限双门 | 产品/权限配置需确认池编辑权限是否默认应伴随customer:edit；若维持双门，行操作按钮也组合检查功能码并明确无权原因。 | 已裁决/待运行 |
| T-DEC-AIGICRM-007 | 差异 | sea | 公海池配置API校验弱于管理界面 | 把名称、可见主体、主体ID/层级和长度约束收敛到服务端，明确是否允许仅按人员可见；添加服务层约束以覆盖非UI调用。 | 已裁决/待运行 |
| T-DEC-AIGICRM-008 | 差异 | sea | 公海管理员隐式权限注释与执行不一致 | 修正文档和注释，明确admin的池级操作策略；若刻意禁止隐式放行，保持实现与测试并同步需求文档。 | 已裁决/待运行 |
| T-DEC-AIGICRM-009 | 差异 | sea | 公海删除文档权限码过期 | 更新业务流程文档，描述入口功能码与池级删除授权双层机制，并说明仅available池记录可删除及客户/池行一致性约束。 | 已裁决/待运行 |
| T-DEC-AIGICRM-010 | 差异 | 通用 | 全系统源基线 | 不是独立Word/PDF源规格；在仓库文件树中未发现全项目专用规格书。 | 已裁决/待运行 |
| T-DEC-AIGICRM-011 | 差异 | customer | 客户新增表单 | 必填为客户全称、开发类型、行业、第一负责人；代码验证到UI规则与创建服务。 | 已裁决/待运行 |
| T-DEC-AIGICRM-012 | 差异 | customer | 客户别名/集团名语义 | 需求表述须区分“客户所属集团名称”和“系统租户集团”。 | 已裁决/待运行 |
| T-DEC-AIGICRM-013 | 差异 | customer | 客户保护期规则 | 旧章节出现360天描述，需求基线应清理旧文本；当前代码执行值需进一步逐分支验算。 | 已裁决/待运行 |
| T-DEC-AIGICRM-014 | 差异 | customer | 客户状态建模 | 规格书不能用单个“状态”覆盖 normal/warning/expired/archived/sea 与 active/expiring/e… | 已裁决/待运行 |
| T-DEC-AIGICRM-015 | 差异 | system | 七档业务范围与代码映射 | 建议 A，并明确：总部=本集团 all；部门=dept 子树；本部门及以下=dept 子树（与部门同义时合并）；直接下级=team 递归 5… | 待验 |
| T-DEC-AIGICRM-016 | 差异 | auth | 权限变化时限 | 不能据服务端事件PASS推导PC/MP端到端目标PASS。 | 已裁决/待运行 |
| T-DEC-AIGICRM-017 | 差异 | app | 小程序已打开页面权限撤销响应 | 为每个页面明确页面访问码与动作码撤销响应；表单草稿保留并提示保存后刷新，撤销动作码应禁用受限操作，敏感只读页面清空或退出。 | 已裁决/待运行 |
| T-DEC-AIGICRM-018 | 差异 | file | 文件中心H5上传票的权限撤销时效 | 需把上传票与权限epoch/权限变更撤销机制关联，或消费时重新验证当前权限；再验证上传过程中撤权的边界。 | 已裁决/待运行 |
| T-DEC-AIGICRM-019 | 差异 | file | 文件授权与private | 用户要求private仅上传者本人且admin不得看他人private。需收紧私有列表、目录、预览/下载、授权管理等所有通路；验证不会被上级… | 已裁决/待运行 |
| T-DEC-AIGICRM-020 | 差异 | file | private空间读取隔离 | 执行 A：列表/预览/下载/删除/分享/ACL 全部先判“是否上传者本人”，再做管理员/上级链分支；补 private 读写矩阵回归。 | 已裁决/待运行 |
| T-DEC-AIGICRM-021 | 差异 | customer | 客户财务阶段录入与历史台账 | 后续应审明细对跨年度重叠阶段的校验与并发写入、保存后保护期/提醒一致性；未执行接口行为测试。 | 已裁决/待运行 |
| T-DEC-AIGICRM-022 | 差异 | task | 任务管理端权限与文档版本 | 将task.md更新到最新裁决，说明PC/MP差异、何种任务可转交、移动端操作边界；核对剩余更新/删除能力是否应暴露MP。 | 已裁决/待运行 |
| T-DEC-AIGICRM-023 | 差异 | task | 任务列表admin默认范围与规格不一致 | 确认admin默认页是否应全量；若应全量，代码需要明确admin分支并限制统计/分页一致；若默认我的任务是新裁决，同步修改task.md，避… | 已裁决/待运行 |
| T-DEC-AIGICRM-024 | 差异 | approval | 审批空范围下列表/统计可能失去过滤 | 补回归场景：perm.read.approval=new、approval:view入口授权存在但范围grant为空、用户无参与单；列表/统… | 已裁决/待运行 |
| T-DEC-AIGICRM-025 | 差异 | score | 积分排行数据范围三份规格口径不一致 | 将manifest score.ranking的数据范围改为“公司级全员可见”；与积分录入候选/导出可见范围分开描述，避免以后按该行误改排行… | 已裁决/待运行 |
| T-DEC-AIGICRM-026 | 差异 | customer | 财务数据录入载体 | CustomerFinanceService仍有逐笔处理代码，需继续检查是否有API/客户端可达写入口。 | 已裁决/待运行 |
| T-DEC-AIGICRM-027 | 差异 | incentive | 激励分类与客户开发类型 | 旧需求总册“四项服务”是业务概念，不等于激励记录四大父分类。 | 已裁决/待运行 |
| T-DEC-AIGICRM-028 | 差异 | fabushi | 法布施专项规格裁决与实现 | 需求文档内部陈旧：delta §七仍标题“待确认问题”且末尾仍要求逐条回复；页面清单仍有❓标记，和头部裁决冲突。修正文档状态；剩余差异按批准… | 已裁决/待运行 |
| T-DEC-AIGICRM-029 | 差异 | fabushi | 法布施未完成/未实测项 | 规格书逐项标为平台受限/未实现/未验证；结合最新Q裁决更新页面清单旧标记，保存专项手工验收范围。 | 已裁决/待运行 |
| T-DEC-AIGICRM-030 | 差异 | customer | 归档客户手动释放入公海 | 建议 A：归档是终态，入池会重新进入分配链；如确有离职交接，走“恢复→转移”而非直接释放。 | 待验 |
| T-DEC-AIGICRM-031 | 差异 | doc | 规格版本/更新时间 | 将REQUIREMENTS.md §3 与 invariants.md INV-01改成当前365/180唯一公式，并在文档地图声明裁决优先… | 已裁决/待运行 |
| T-DEC-AIGICRM-032 | 差异 | customer | 导入模板与客户主档规则不一致 | 同步模板与四类开发类型；移除导入模板中不可生效的最近开票日列，或为导入定义并审计一条明确的最近开票日维护路径；明确模板数据范围及字段支持清单… | 已裁决/待运行 |
| T-DEC-AIGICRM-033 | 差异 | customer | 客户/公海导入超限后的部分提交 | 在需求中定义导入原子性/部分成功契约；采用全文件事务回滚、批次可恢复/明确成功计数，或行级事务保证客户与入池同事务；超行数先在解析前拒绝并返… | 已裁决/待运行 |
| T-DEC-AIGICRM-034 | 差异 | sea | 公海导入缺少注册日兜底告警 | 公海导入同样返回缺失注册日warning，或在共享模板/页面明确告知默认日期，避免用户不知道保护期基准已自动设置。 | 已裁决/待运行 |
| T-DEC-AIGICRM-035 | 差异 | customer | 客户导出结果上限 | 明确50,000行上限和截断提示；或者改流式导出/异步分片，并在文件元数据中报告实际/截断行数。 | 已裁决/待运行 |
| T-DEC-AIGICRM-036 | 差异 | customer | 客户跟进日志关联待办跨端差异 | 建议 A：先明确 PC-only；若保留，日志保存与任务创建需同一事务或明确失败补偿。 | 待验 |
| T-DEC-AIGICRM-037 | 差异 | customer | 客户跟进记录长度校验 | 确认1000字是否为业务上限；若是应后端同值校验并补错误提示，若仅移动端体验限制则在规格中写明PC/API策略。 | 已裁决/待运行 |
| T-DEC-AIGICRM-038 | 差异 | dashboard | 工作台跨端范围与权限诊断覆盖 | 在功能规格标明PC与MP各自首页卡片/面板集合；权限诊断补全所有已配置moduleScopes或注明只读展示白名单。核对MP不展示团队/审批… | 已裁决/待运行 |
| T-DEC-AIGICRM-039 | 差异 | auth | 找回密码账号枚举口径 | 确认lookup是否应统一返回中性响应；若保留掩码展示，修订安全文档，明确匿名接口披露账号有效性及联系方式绑定状态，并核对前端是否需要分步展… | 已裁决/待运行 |
| T-DEC-AIGICRM-040 | 差异 | auth | 找回密码密码规则手册过期 | 将手册更正为8-30位并包含字母和数字；补充说明PC/MP最终均由服务器统一校验，避免小程序端仅长度提示造成体验差异。 | 已裁决/待运行 |
| T-DEC-AIGICRM-041 | 差异 | 通用 | 已知不纳入范围 | 不应从旧材料或遗留接口重新推导为新功能需求。 | 已裁决/待运行 |
| T-DEC-AIGICRM-042 | 差异 | release | 生产与发布约束 | 保持 BLOCKED；生产操作需单独授权，不在对齐台账内解决。 | 待验 |
| T-NFR-PERF-001 | 性能 | 全局 | 权限变更目标≤1秒，含已打开页面 | 撤权后 1s 内按钮/页面更新 | BLOCKED |
| T-NFR-SEC-001 | 安全 | 全局 | private 仅上传者本人，admin 不看他人 private | 非上传者列表/详情/下载 403/404 | 冲突 DEC-020 |
| T-NFR-SEC-002 | 安全 | 全局 | 文件动作双门：全局码 + 对象/夹授权 | 缺任一不放行 | 部分 |
| T-NFR-DATA-001 | 数据 | 全局 | 租户 fail-closed，无集团=不可见 | 无集团用户查询恒空 | 已核（L2） |
| T-NFR-AUDIT-001 | 审计 | 全局 | 软删/回收站/审计留痕/激励重算不可关闭 | 删除/恢复有审计和回收站 | 部分 |
| T-NFR-COMPAT-001 | 兼容 | 全局 | PC/MP 共用后端/账号/权限/数据，仅布局差异 | 同账号两端权限一致 | 部分 |
| T-NFR-PERF-002 | 性能 | 全局 | 列表/统计/导出口径一致，范围在查询层 | 同筛选下列表与统计一致 | BLOCKED |
| T-NFR-MSG-001 | 消息 | 全局 | 审批提交/通过/驳回的通知 | 审批人/申请人收到通知 | GAP |

### I.2 覆盖矩阵

| 模块 | 场景数 | 条款REQ数 | FEAT 数 | 状态 |
|---|---|---|---|---|
| 认证与账号 | 3 | 5 | 3 | L2 静态；L4 BLOCKED |
| 工作台 | 1 | 0 | 1 | L2 静态；L4 BLOCKED |
| 客户管理 | 9 | 15 | 18 | L2 静态；L4 BLOCKED |
| 待办任务 | 2 | 5 | 2 | L2 静态；L4 BLOCKED |
| 文件管理 | 4 | 7 | 9 | L2 静态；L4 BLOCKED |
| 四项激励 | 4 | 7 | 13 | L2 静态；L4 BLOCKED |
| 提醒管理 | 3 | 7 | 4 | L2 静态；L4 BLOCKED |
| 审批管理 | 5 | 7 | 5 | L2 静态；L4 BLOCKED |
| 公海管理 | 3 | 1 | 6 | L2 静态；L4 BLOCKED |
| 统计分析 | 3 | 0 | 2 | L2 静态；L4 BLOCKED |
| 积分管理 | 2 | 4 | 2 | L2 静态；L4 BLOCKED |
| 系统管理 | 6 | 6 | 10 | L2 静态；L4 BLOCKED |
| 法布施 | 6 | 16 | 11 | L2 静态；L4 BLOCKED |
| 个人中心 | 3 | 0 | 6 | L2 静态；L4 BLOCKED |
| 权限与范围 | 2 | 6 | 0 | L2 静态；L4 BLOCKED |
| 跨模块/全局 | 0 | 20 | 0 | L2 静态；L4 BLOCKED |

### I.3 Gherkin 示例

```gherkin
Feature: 登录
  Scenario: 正确凭据登录
    Given 账号启用且密码正确
    When 提交登录
    Then 返回 JWT/用户/权限/permEpoch

  Scenario: 连续失败限流
    Given 同一用户名 5 次失败
    When 再次登录
    Then 触发限流提示
```

### I.4 必测类型

| 类型 | 范围 | 当前状态 |
|---|---|---|
| 单测 | Service/规则 | 待补 |
| 契约 | 352 接口/权限守卫 | 静态 PASS；L4 待补 |
| 集成 | 审批→客户/公海/文件 | BLOCKED |
| E2E | PC/小程序关键链 | BLOCKED |
| 性能 | 权限≤1s/列表/导出 | BLOCKED |
| 安全 | 越权/private/租户/上传 | 部分 L2；L4 BLOCKED |
| A11y | WCAG 2.2 AA | 未定义 |

### I.5 证据等级

| 等级 | 含义 | 可用于 |
|---|---|---|
| L1 | 声明/文档 | 不得写 verified |
| L2 | 静态代码/接口/表存在 | PARTIAL |
| L3 | 测试通过 | implemented 的验证 |
| L4 | 运行态/真机证据 | ALIGNED/verified |

## 附录 J：状态机 / ERD / 时序图模板

> 本附录按模板 J.1–J.5 结构填写 AIGICRM 实例。

### J.1 状态机表

| 实体 | 字段 | from | to | 触发 | 守卫 | 副作用 | 代码锚点 |
|---|---|---|---|---|---|---|---|
| 客户 | biz_customer.status | normal | warning | 到期日进入30天窗口/每日任务 | protection_status=expiring | 生成临期提醒 | CustomerExpireTask |
| 客户 | biz_customer.status | warning | expired | 到期日<=今天/每日任务 | 有办事处池配置则入池 | protection_status=expired；池行available | CustomerExpireTask；SeaService.addToSea |
| 客户 | biz_customer.status | expired | sea | 释放/到期入池 | 池配置有效；无在途审批 | 池行available；客户status=sea | CustomerController release；SeaService.ad… |
| 公海池 | biz_sea_pool.status | available | pending_approval | 捞取申请 | 池级claim权限；原子条件更新 | 写claim_date；提交claim审批 | SeaService；ApprovalService.validateClaim… |
| 公海池 | biz_sea_pool.status | pending_approval | claimed | 审批通过 | 审批人匹配；接收人有效/同集团 | owner=申请人；claim_date；180天；清零延期；移出池 | ApprovalService.approve；SeaService.compl… |
| 公海池 | biz_sea_pool.status | pending_approval | available | 驳回/超时解锁 | 超时=claim_date+lock.days；审批rejected | 释放锁；清除claim_date | ApprovalService.reject；SeaService |
| 审批单 | biz_approval.status | reviewing | approved | 当前节点通过且无后续节点 | 节点审批人匹配；末节点 | 执行领域动作；写审计 | ApprovalService.approve/applyApprovalAct… |
| 审批单 | biz_approval.status | reviewing | rejected | 当前节点驳回 | 节点审批人匹配 | 作废同单其他pending节点；释放claim锁 | ApprovalService.reject |
| 审批节点 | biz_approval_node.status | pending | approved | 审批人通过 | 节点审批人匹配；条件更新 | 推进下一节点/执行动作 | ApprovalService.approve |
| 审批节点 | biz_approval_node.status | pending | rejected | 审批人驳回/同单驳回 | 节点审批人匹配/级联 | 作废其他pending/waiting节点 | ApprovalService.reject |
| 文件 | biz_file.deleted | 0 | 1 | 删除 | file:delete+对象授权；未引用/允许解绑 | 软删；进回收站；审计；激励解绑重算 | FileMutationService.deleteFile；RecycleSe… |
| 文件 | biz_file.deleted | 1 | 0 | 恢复 | system:recycle:restore；原夹/上传人/配额校验 | 恢复行；清回收站台账；审计 | RecycleService；FileRecycleController |
| 激励记录 | biz_incentive_record.deleted | 0 | 1 | 删除 | incentive:view+本人/admin/can_delete | 软删；清理已读；重算积分/排行缓存 | IncentiveService.deleteRecord |
| 激励记录 | biz_incentive_record.shared | 0 | 1 | 分享开关 | incentive:edit+本人/admin/can_edit | 可见性变化；排行/统计缓存 | IncentiveService.updateRecord |
| 任务 | biz_task.status | pending | completed | 完成 | task:manage；责任人/创建人 | 写完成时间/说明；审计 | TaskService.complete |
| 任务 | biz_task.status | pending | cancelled | 取消 | task:manage；原因必填 | 写取消原因；审计 | TaskService.cancel |
| 任务 | biz_task.status | pending | pending(转交) | 转交 | task:manage；接收人可见 | 改assignee；审计 | TaskService.transfer |
| 法布施书目 | biz_fabushi_book.status | pending | approved | 审核通过 | fabushi:book:manage | 状态覆盖；审计 | FabushiBookService.approve |
| 法布施书目 | biz_fabushi_book.status | pending | rejected | 审核驳回 | fabushi:book:manage；原因必填 | 状态覆盖；审计 | FabushiBookService.reject |
| 法布施书目 | biz_fabushi_book.status | approved | disabled | 停用 | fabushi:book:manage | 状态覆盖；入口隐藏 | FabushiBookService.disable |
| 法布施内容 | biz_fabushi_post.status | published | offline | 下架 | fabushi:content:manage；原因必填 | 状态offline；审计；入口隐藏 | FabushiPostService.offline |
| 法布施内容 | biz_fabushi_post.status | offline | published | 恢复 | fabushi:content:manage；当前offline | 清下架元数据；审计 | FabushiPostService.restore |
| 权限 | permEpoch | N | N+1 | 角色/用户/范围/规则变更 | 保存成功 | 清缓存；WS广播；客户端重取 | PermEpochService；PermWebSocketHandler |
| 用户 | sys_user.status | 1 | 0 | 停用 | system:user:edit；目标保护 | 撤销会话；权限缓存失效 | SysUserService.update |
| 用户 | sys_user.pwd_changed_at | 旧值 | 新值 | 改密/重置密码 | 旧密码校验/重置码 | 旧token失效；强制重新登录 | AuthService.changePassword/resetPassword |

### J.2 Mermaid 状态图

```mermaid
stateDiagram-v2
  [*] --> normal: 新建/导入
  normal --> warning: 到期日前30天
  warning --> normal: 延期/开票
  normal --> released: 释放/到期
  warning --> released: 到期
  released --> claimed: 捞取审批通过
  claimed --> normal: 归属生效
```

### J.3 ERD 表

| 表 | 模块 | 列数 | 主键（推断） | 外键列（_id 推断） |
|---|---|---|---|---|
| biz_approval | 审批管理 | 12 | id | applicant_id, customer_id, tenant_id |
| biz_approval_config | 审批管理 | 11 | id | tenant_id |
| biz_approval_flow | 审批管理 | 8 | id | approver_role_id, tenant_id |
| biz_approval_node | 审批管理 | 11 | id | approval_id, approver_id, config_id, tenant_id |
| biz_contact | 跨模块/全局 | 10 | id | customer_id, tenant_id |
| biz_customer | 客户管理 | 42 | id | dept_id, group_id, legal_entity_id, manager_id, office_id, owner_id |
| biz_customer_bak_0624 | 客户管理 | 32 | id | manager_id, office_id, owner_id |
| biz_customer_event | 客户管理 | 10 | id | customer_id, tenant_id |
| biz_customer_file | 客户管理 | 7 | id | customer_id, file_id |
| biz_customer_indicator | 客户管理 | 14 | id | customer_id, tenant_id |
| biz_customer_log | 客户管理 | 7 | id | customer_id, tenant_id, user_id |
| biz_customer_share | 客户管理 | 6 | id | customer_id, shared_by_user_id, shared_to_user_id, tenant_id |
| biz_customer_stage_amount | 客户管理 | 12 | id | customer_id, tenant_id |
| biz_customer_transfer | 客户管理 | 8 | id | from_user_id, operator_id, tenant_id, to_user_id |
| biz_fabushi_activity | 法布施 | 12 | id | book_id, tenant_id |
| biz_fabushi_activity_join | 法布施 | 5 | id | activity_id, tenant_id, user_id |
| biz_fabushi_book | 法布施 | 18 | id | pdf_file_id, tenant_id |
| biz_fabushi_bookmark | 法布施 | 9 | id | book_id, tenant_id, user_id |
| biz_fabushi_comment | 法布施 | 12 | id | audio_file_id, parent_comment_id, post_id, tenant_id, user_id |
| biz_fabushi_like | 法布施 | 5 | id | post_id, tenant_id, user_id |
| biz_fabushi_post | 法布施 | 15 | id | book_id, section_id, tenant_id, user_id |
| biz_fabushi_post_attachment | 法布施 | 8 | id | file_id, post_id, tenant_id |
| biz_fabushi_read_status | 法布施 | 5 | id | post_id, tenant_id, user_id |
| biz_fabushi_reading_progress | 法布施 | 8 | id | book_id, tenant_id, user_id |
| biz_fabushi_recitation | 法布施 | 9 | id | audio_file_id, post_id, tenant_id, user_id |
| biz_fabushi_section | 法布施 | 10 | id | book_id, parent_id, tenant_id |
| biz_fabushi_shelf | 法布施 | 9 | id | book_id, last_section_id, tenant_id, user_id |
| biz_fabushi_shelf_group | 法布施 | 9 | id | tenant_id, user_id |
| biz_fabushi_user_setting | 法布施 | 9 | id | tenant_id, user_id |
| biz_file | 文件管理 | 21 | id | folder_id, org_id, tenant_id, uploader_id |
| biz_file_folder | 文件管理 | 14 | id | org_id, owner_id, parent_id, tenant_id |
| biz_file_grant | 文件管理 | 14 | id | object_id, scope_org_id, subject_id, tenant_id |
| biz_file_link | 文件管理 | 8 | id | biz_id, file_id, tenant_id |
| biz_file_permission | 文件管理 | 6 | id | tenant_id, user_id |
| biz_file_share | 文件管理 | 6 | id | file_id, shared_by_user_id, shared_to_user_id, tenant_id |
| biz_file_version | 文件管理 | 14 | id | file_id, tenant_id |
| biz_folder_acl | 跨模块/全局 | 7 | id | folder_id, role_id, tenant_id |
| biz_folder_type_default | 跨模块/全局 | 10 | id | role_id, tenant_id |
| biz_form_draft | 客户管理 | 8 | id | group_id, user_id |
| biz_incentive_category | 四项激励 | 10 | id | parent_id, tenant_id |
| biz_incentive_grant | 四项激励 | 7 | id | user_id |
| biz_incentive_permission | 四项激励 | 8 | id | tenant_id, user_id |
| biz_incentive_read | 四项激励 | 4 | id | record_id, user_id |
| biz_incentive_record | 四项激励 | 23 | id | category_id, customer_id, file_id, file_mid_id, file_post_id, file_pre_id |
| biz_invoice | 跨模块/全局 | 15 | id | customer_id, tenant_id |
| biz_lifecycle_item | 客户管理 | 10 | id | biz_id, request_id, tenant_id |
| biz_lifecycle_request | 客户管理 | 23 | id | applicant_id, approver_id, subject_user_id, target_dept_id, target_user_id, tenant_id |
| biz_payment | 跨模块/全局 | 12 | id | customer_id, tenant_id |
| biz_recycle_bin | 系统管理 | 13 | id | biz_id, tenant_id |
| biz_recycle_export | 系统管理 | 15 | id | tenant_id |
| biz_reminder | 提醒管理 | 12 | id | customer_id, office_id, owner_id, tenant_id |
| biz_score_entry | 积分管理 | 10 | id | item_id, scorer_id, tenant_id, user_id |
| biz_score_item | 积分管理 | 10 | id | tenant_id |
| biz_score_participant | 积分管理 | 6 | id | tenant_id, user_id |
| biz_sea_config | 公海管理 | 23 | id | tenant_id |
| biz_sea_config_bak_0624 | 公海管理 | 11 | id |  |
| biz_sea_config_bak_0629 | 公海管理 | 11 | id |  |
| biz_sea_config_region | 公海管理 | 4 | id | config_id, region_id, tenant_id |
| biz_sea_config_scope | 公海管理 | 6 | id | config_id, target_id, tenant_id |
| biz_sea_pool | 公海管理 | 14 | id | claim_user_id, customer_id, original_owner_id, pool_id, tenant_id |
| biz_sea_pool_bak_0624 | 公海管理 | 11 | id | claim_user_id, customer_id, original_owner_id, pool_id |
| biz_sea_pool_bak_poolid_0721 | 公海管理 | 11 | id | claim_user_id, customer_id, original_owner_id, pool_id |
| biz_task | 待办任务 | 16 | id | assignee_id, customer_id, source_log_id, tenant_id |
| biz_upload_session | 文件管理 | 15 | id | file_id, folder_id, tenant_id, upload_id, uploader_id |
| perm_scope_field | 跨模块/全局 | 5 | id | scope_id, tenant_id |
| perm_scope_org | 跨模块/全局 | 6 | id | org_id, scope_id, tenant_id |
| perm_scope_shadow_diff | 跨模块/全局 | 10 | id | run_id, user_id |
| role_perm_scope | 跨模块/全局 | 11 | id |  |
| sys_action | 系统管理 | 9 | id | resource_id |
| sys_audit_log | 系统管理 | 7 | id | actor_id |
| sys_config | 系统管理 | 5 | id |  |
| sys_dept | 系统管理 | 12 | id | group_id, leader_id, legal_entity_id, parent_id |
| sys_dict_data | 系统管理 | 8 | id | dict_type_id |
| sys_dict_type | 系统管理 | 9 | id |  |
| sys_employment | 系统管理 | 8 | id | org_id, position_id, user_id |
| sys_group | 系统管理 | 8 | id |  |
| sys_legal_entity | 系统管理 | 10 | id | group_id |
| sys_log | 系统管理 | 10 | id | target_id, user_id |
| sys_menu | 系统管理 | 12 | id | parent_id |
| sys_org_admin | 系统管理 | 4 | id | org_id, user_id |
| sys_org_closure | 系统管理 | 3 | id | ancestor_id, descendant_id |
| sys_perm_epoch | 系统管理 | 2 | id |  |
| sys_perm_grant | 系统管理 | 13 | id | subject_id, tenant_id |
| sys_permission_meta | 系统管理 | 14 | id |  |
| sys_permission_rule | 系统管理 | 14 | id |  |
| sys_position | 系统管理 | 10 | id | group_id, org_id |
| sys_position_role | 系统管理 | 2 | id | position_id, role_id |
| sys_position_rule | 系统管理 | 3 | id | position_id, rule_id |
| sys_resource | 系统管理 | 12 | id |  |
| sys_role | 系统管理 | 11 | id | group_id, org_id |
| sys_role_bak_20260808 | 系统管理 | 11 | id | group_id, org_id |
| sys_role_menu | 系统管理 | 3 | id | menu_id, role_id |
| sys_role_org | 系统管理 | 4 | id | org_id, role_id |
| sys_role_org_bak_20260808 | 系统管理 | 4 | id | org_id, role_id |
| sys_role_rule | 系统管理 | 3 | id | role_id, rule_id |
| sys_rule_version | 系统管理 | 8 | id | operator_id |
| sys_scope_type | 系统管理 | 4 | id |  |
| sys_token_blacklist | 系统管理 | 5 | id | user_id |
| sys_user | 系统管理 | 28 | id | dept_id, manager_id, office_id, org_id |
| sys_user_archive | 系统管理 | 18 | id | dept_id, manager_id, office_id, org_id |
| sys_user_bak_wll_0721 | 系统管理 | 15 | id | dept_id, office_id |
| sys_user_column_pref | 系统管理 | 6 | id | user_id |
| sys_user_org | 系统管理 | 4 | id | org_id, user_id |
| sys_user_position | 系统管理 | 5 | id | position_id, user_id |
| sys_user_role | 系统管理 | 4 | id | role_id, user_id |

### J.4 时序图

| 场景 | UI | API | Controller | Service | 表/实体 | 副作用/消息 |
|---|---|---|---|---|---|---|
| CUST-02 新建客户 | add.vue/useCustomerForm | POST /api/customer/add | CustomerController.create:175 | CustomerService.create/Custome… | biz_customer/biz_customer_even… | 查重/保护期/事件/审计 |
| CUST-06 客户转移 | InfoTab.vue confirmTransfer | POST /api/approval/submit(type=transfer) | ApprovalController.submit:44 | ApprovalService.submit:261/val… | biz_approval/biz_approval_node… | 审批节点/owner/dept/transfer_date/事件 |
| APR-03 审批通过 | approval/index.vue | POST /api/approval/{id}/approve | ApprovalController.approve | ApprovalService.approve:639/ad… | biz_approval/biz_approval_node | 节点/整单/执行动作/审计 |
| SEA-01 公海捞取 | sea/index.vue | POST /api/approval/submit(type=claim) | ApprovalController.submit | ApprovalService.validateClaimS… | biz_sea_pool/biz_approval/biz_… | 原子锁/owner/claim_date/180天 |
| FILE-01 文件上传 | file/index.vue/files/index.js | POST /api/file/upload | FileController.upload | FileService.upload；FileGrantSe… | biz_file/biz_file_grant | 配额/扫描/归属/审计 |
| INC-01 激励上传 | incentive/index.vue/upload | POST /api/incentive/records | IncentiveController | IncentiveService.createRecord；… | biz_incentive_record/biz_file | 计分/附件/分享/缓存 |
| REM-03 提醒生成 | — | 定时任务 | CustomerExpireTask | ReminderService | biz_reminder/biz_customer | 去重/物化/清理 |
| PERM-01 权限生效 | role.vue/PermScopeManager.vue | POST /api/system/role/* | SysRoleController | SysRoleService；PermEpochServic… | sys_role/sys_perm_grant/redis | epoch/WS/客户端重取 |
| FAB-03 发布 | fabushi/upload | POST /api/fabushi/posts | FabushiPostController | FabushiPostService.create/vali… | biz_fabushi_post/biz_file | 类型/书目/附件/社区可见 |
| SYS-06 回收站 | system/recycle.vue | GET/POST /api/system/recycle/* | RecycleController | RecycleService/RecycleBinServi… | biz_recycle_bin/biz_customer/b… | 恢复/彻底删除/审计 |

### J.5 规则

- 状态机必须有 from/to/守卫/副作用；
- ERD 主外键以 DDL 为准，推断列需复核；
- 时序图描述静态调用链，运行态另测。

## 附录 K：变更影响分析模板

> 本附录按模板 K.1–K.4 结构填写 AIGICRM 实例。

### K.1 变更单

| 字段 | 内容 |
|---|---|
| Change-ID | CHG-DEC-020 |
| 类型 | 权限/数据/代码 |
| 描述 | private 空间读取隔离：仅上传者本人；admin 不看他人 private |
| 影响 REQ | CUST-003/008、FILE-001/002/003/004 |
| 影响页面 | 文件列表/详情/下载/分享/ACL |
| 影响 API | /api/file/*、/api/file/folders/* |
| 影响表 | biz_file、biz_file_grant |
| 影响测试 | private 读写矩阵、越权负例 |
| 回滚 | 权限规则开关/回退版本（未定义） |
| 状态 | 已裁决/代码不符（DEC-020） |

### K.2 影响矩阵

| Change-ID | 级别 | 描述 | 影响功能 | 建议/下一步 | 状态 |
|---|---|---|---|---|---|
| DEC-AIGICRM-001 | P2 | 法布施章节树未复用书目状态门 | fabushi.section, fabushi.browse | 章节树复用书目详情的状态门；或明确章节元数据可公开并让书目详情规则一致。以未授权pending/disabled书目ID做接口负例验证。 | 已记录/已裁决 |
| DEC-AIGICRM-002 | P2 | 法布施书目审核状态迁移未定义/未限制 | fabushi.bookManage, fabushi.browse | 在需求中明确pending→approved/rejected、approved↔disabled等状态迁移；按裁决加入状态前置条件、并发条件更新和审计预期。 | 已记录/已裁决 |
| DEC-AIGICRM-003 | P2 | 激励阅读统计的成员上限 | incentive.readStats | 明确统计仅展示前100成员，或改为不丢成员的分页/聚合方案；补充超限提示和总数。 | 已记录/已裁决 |
| DEC-AIGICRM-004 | P2 | 个人排行规格与当前范围过滤实现不一致 | incentive.personRank | 检索并引用2026-11-04后是否有更新的用户裁决；有则同步REQUIREMENTS/business/manifest，否则恢复公司级聚合。保留导出权限独立… | 已记录/已裁决 |
| DEC-AIGICRM-005 | P2 | 激励查询分享制与组织范围查询实现冲突 | incentive.search | 修订分享制规则/manifest以反映组织范围+本人例外，或按后续有效裁决恢复分享制过滤；同时复核客户排行、阅读标记入口与已读统计采用的口径。 | 已记录/已裁决 |
| DEC-AIGICRM-006 | P2 | 公海编辑与客户编辑权限双门 | sea.edit | 产品/权限配置需确认池编辑权限是否默认应伴随customer:edit；若维持双门，行操作按钮也组合检查功能码并明确无权原因。 | 已记录/已裁决 |
| DEC-AIGICRM-007 | P2 | 公海池配置API校验弱于管理界面 | sea.config | 把名称、可见主体、主体ID/层级和长度约束收敛到服务端，明确是否允许仅按人员可见；添加服务层约束以覆盖非UI调用。 | 已记录/已裁决 |
| DEC-AIGICRM-008 | P2 | 公海管理员隐式权限注释与执行不一致 | sea.config, sea.delete | 修正文档和注释，明确admin的池级操作策略；若刻意禁止隐式放行，保持实现与测试并同步需求文档。 | 已记录/已裁决 |
| DEC-AIGICRM-009 | 文档 | 公海删除文档权限码过期 | sea.delete | 更新业务流程文档，描述入口功能码与池级删除授权双层机制，并说明仅available池记录可删除及客户/池行一致性约束。 | 已记录/已裁决 |
| DEC-AIGICRM-010 | 信息 | 全系统源基线 | — | 不是独立Word/PDF源规格；在仓库文件树中未发现全项目专用规格书。 | 已记录/已裁决 |
| DEC-AIGICRM-011 | 一致 | 客户新增表单 | customer.add | 必填为客户全称、开发类型、行业、第一负责人；代码验证到UI规则与创建服务。 | 已记录/已裁决 |
| DEC-AIGICRM-012 | 一致 | 客户别名/集团名语义 | customer.add, customer.edit | 需求表述须区分“客户所属集团名称”和“系统租户集团”。 | 已记录/已裁决 |
| DEC-AIGICRM-013 | 文档 | 客户保护期规则 | customer.detail, customer.edit, customer.finance, … | 旧章节出现360天描述，需求基线应清理旧文本；当前代码执行值需进一步逐分支验算。 | 已记录/已裁决 |
| DEC-AIGICRM-014 | 文档 | 客户状态建模 | customer.list, customer.detail | 规格书不能用单个“状态”覆盖 normal/warning/expired/archived/sea 与 active/expiring/expired、ava… | 已记录/已裁决 |
| DEC-AIGICRM-015 | 待裁决 | 七档业务范围与代码映射 | system.role, system.permissionMeta, system.user, c… | 建议 A，并明确：总部=本集团 all；部门=dept 子树；本部门及以下=dept 子树（与部门同义时合并）；直接下级=team 递归 5 层；custom … | 待裁决 |
| DEC-AIGICRM-016 | 证据缺口 | 权限变化时限 | auth.currentUser, system.role, system.permissionMe… | 不能据服务端事件PASS推导PC/MP端到端目标PASS。 | 已记录/已裁决 |
| DEC-AIGICRM-017 | P2 | 小程序已打开页面权限撤销响应 | app.launcher, customer.edit, customer.log, file.te… | 为每个页面明确页面访问码与动作码撤销响应；表单草稿保留并提示保存后刷新，撤销动作码应禁用受限操作，敏感只读页面清空或退出。 | 已记录/已裁决 |
| DEC-AIGICRM-018 | P1 | 文件中心H5上传票的权限撤销时效 | file.upload, fabushi.attachment | 需把上传票与权限epoch/权限变更撤销机制关联，或消费时重新验证当前权限；再验证上传过程中撤权的边界。 | 已记录/已裁决 |
| DEC-AIGICRM-019 | P1 | 文件授权与private | file.list, file.download, file.delete, file.share,… | 用户要求private仅上传者本人且admin不得看他人private。需收紧私有列表、目录、预览/下载、授权管理等所有通路；验证不会被上级链、全空间授权或ad… | 已记录/已裁决 |
| DEC-AIGICRM-020 | P1 | private空间读取隔离 | file.list, file.download, file.delete, file.share,… | 执行 A：列表/预览/下载/删除/分享/ACL 全部先判“是否上传者本人”，再做管理员/上级链分支；补 private 读写矩阵回归。 | 已裁决/代码不符 |
| DEC-AIGICRM-021 | 一致 | 客户财务阶段录入与历史台账 | customer.finance | 后续应审明细对跨年度重叠阶段的校验与并发写入、保存后保护期/提醒一致性；未执行接口行为测试。 | 已记录/已裁决 |
| DEC-AIGICRM-022 | 文档 | 任务管理端权限与文档版本 | task.manage | 将task.md更新到最新裁决，说明PC/MP差异、何种任务可转交、移动端操作边界；核对剩余更新/删除能力是否应暴露MP。 | 已记录/已裁决 |
| DEC-AIGICRM-023 | P2 | 任务列表admin默认范围与规格不一致 | task.view, task.manage | 确认admin默认页是否应全量；若应全量，代码需要明确admin分支并限制统计/分页一致；若默认我的任务是新裁决，同步修改task.md，避免以角色名推断范围。 | 已记录/已裁决 |
| DEC-AIGICRM-024 | P1 | 审批空范围下列表/统计可能失去过滤 | approval.list, approval.detail | 补回归场景：perm.read.approval=new、approval:view入口授权存在但范围grant为空、用户无参与单；列表/统计必须仅本人或返回空… | 已记录/已裁决 |
| DEC-AIGICRM-025 | 文档 | 积分排行数据范围三份规格口径不一致 | score.ranking | 将manifest score.ranking的数据范围改为“公司级全员可见”；与积分录入候选/导出可见范围分开描述，避免以后按该行误改排行过滤。 | 已记录/已裁决 |
| DEC-AIGICRM-026 | 一致 | 财务数据录入载体 | customer.finance | CustomerFinanceService仍有逐笔处理代码，需继续检查是否有API/客户端可达写入口。 | 已记录/已裁决 |
| DEC-AIGICRM-027 | 文档 | 激励分类与客户开发类型 | incentive.search, incentive.upload | 旧需求总册“四项服务”是业务概念，不等于激励记录四大父分类。 | 已记录/已裁决 |
| DEC-AIGICRM-028 | 文档 | 法布施专项规格裁决与实现 | fabushi.browse, fabushi.feed, fabushi.reading, fab… | 需求文档内部陈旧：delta §七仍标题“待确认问题”且末尾仍要求逐条回复；页面清单仍有❓标记，和头部裁决冲突。修正文档状态；剩余差异按批准决策验收。旧2026… | 已记录/已裁决 |
| DEC-AIGICRM-029 | 缺口 | 法布施未完成/未实测项 | fabushi.reading, fabushi.attachment, fabushi.stats | 规格书逐项标为平台受限/未实现/未验证；结合最新Q裁决更新页面清单旧标记，保存专项手工验收范围。 | 已记录/已裁决 |
| DEC-AIGICRM-030 | 待裁决 | 归档客户手动释放入公海 | customer.release, sea.list, sea.claim, customer.ed… | 建议 A：归档是终态，入池会重新进入分配链；如确有离职交接，走“恢复→转移”而非直接释放。 | 待裁决 |
| DEC-AIGICRM-031 | 文档 | 规格版本/更新时间 | — | 将REQUIREMENTS.md §3 与 invariants.md INV-01改成当前365/180唯一公式，并在文档地图声明裁决优先级；本审计只登记，不… | 已记录/已裁决 |
| DEC-AIGICRM-032 | P2 | 导入模板与客户主档规则不一致 | customer.import | 同步模板与四类开发类型；移除导入模板中不可生效的最近开票日列，或为导入定义并审计一条明确的最近开票日维护路径；明确模板数据范围及字段支持清单。 | 已记录/已裁决 |
| DEC-AIGICRM-033 | P2 | 客户/公海导入超限后的部分提交 | customer.import, sea.import | 在需求中定义导入原子性/部分成功契约；采用全文件事务回滚、批次可恢复/明确成功计数，或行级事务保证客户与入池同事务；超行数先在解析前拒绝并返回可见提示，避免错误… | 已记录/已裁决 |
| DEC-AIGICRM-034 | P2 | 公海导入缺少注册日兜底告警 | sea.import | 公海导入同样返回缺失注册日warning，或在共享模板/页面明确告知默认日期，避免用户不知道保护期基准已自动设置。 | 已记录/已裁决 |
| DEC-AIGICRM-035 | P2 | 客户导出结果上限 | customer.export | 明确50,000行上限和截断提示；或者改流式导出/异步分片，并在文件元数据中报告实际/截断行数。 | 已记录/已裁决 |
| DEC-AIGICRM-036 | 待裁决 | 客户跟进日志关联待办跨端差异 | customer.log, task.view, task.manage | 建议 A：先明确 PC-only；若保留，日志保存与任务创建需同一事务或明确失败补偿。 | 待裁决 |
| DEC-AIGICRM-037 | P3 | 客户跟进记录长度校验 | customer.log | 确认1000字是否为业务上限；若是应后端同值校验并补错误提示，若仅移动端体验限制则在规格中写明PC/API策略。 | 已记录/已裁决 |
| DEC-AIGICRM-038 | P3 | 工作台跨端范围与权限诊断覆盖 | dashboard.view, app.launcher, profile.diagnostic | 在功能规格标明PC与MP各自首页卡片/面板集合；权限诊断补全所有已配置moduleScopes或注明只读展示白名单。核对MP不展示团队/审批是否产品预期。 | 已记录/已裁决 |
| DEC-AIGICRM-039 | P2 | 找回密码账号枚举口径 | auth.passwordRecovery | 确认lookup是否应统一返回中性响应；若保留掩码展示，修订安全文档，明确匿名接口披露账号有效性及联系方式绑定状态，并核对前端是否需要分步展示。 | 已记录/已裁决 |
| DEC-AIGICRM-040 | 文档 | 找回密码密码规则手册过期 | auth.passwordRecovery, auth.profile | 将手册更正为8-30位并包含字母和数字；补充说明PC/MP最终均由服务器统一校验，避免小程序端仅长度提示造成体验差异。 | 已记录/已裁决 |
| DEC-AIGICRM-041 | 信息 | 已知不纳入范围 | — | 不应从旧材料或遗留接口重新推导为新功能需求。 | 已记录/已裁决 |
| DEC-AIGICRM-042 | 阻塞 | 生产与发布约束 | — | 保持 BLOCKED；生产操作需单独授权，不在对齐台账内解决。 | BLOCKED |
| P3-1 | P3 | 接口守卫白名单陈旧 2 条 | — | 移除两条并复跑；已修复 | 已修复（2026-11-28） |
| P3-2 | P3 | 旧式 native SQL 豁免 4 个文件 | — | 改为 [7]/[3]/[71]/[65]；已修复 | 已修复（2026-11-28） |
| P3-3 | P3 | quality-gate 诊断 N/A 仍可能 PASS | — | 加 STRICT_DIAG=1 或默认阻断；先 WARN | 已核实/待修（治理） |

### K.3 变更流程

1. 提出变更（原因/范围/来源）；
2. 影响分析（REQ/页面/API/表/测试/发布）；
3. 评审与批准（用户/产品裁决优先）；
4. 更新文档/RTM/测试/台账；
5. 通知相关方并留痕。

### K.4 版本与废弃

- 版本号：v<主>.<次>；破坏性变更升主版本并记 DEC；
- 废弃：需求/字段/接口废弃保留历史与替代项，不得直接删除；
- 追溯：旧链路保留在台账与 RTM 历史中。

---

> 本规格书为静态还原，不是发布结论；运行态、真机、生产发布需另行验收。
