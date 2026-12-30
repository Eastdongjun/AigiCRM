# AIGICRM 统一功能清单(权威)

> 本清单是 PC 与微信小程序功能对齐的唯一工作真源(source of truth)。PC 与小程序必须共用同一套后端、数据库、账号、角色、岗位、权限与数据范围模型,允许差异的只有 UI 布局。
>
> 本清单回答"**有哪些功能、什么权限**"(清单层);业务流程/规则数值/边界分支(如保护期公式、审批流解析、分享制口径、提醒去重)在 [business/](business/README.md)(流程层),两层互链、交付时同步更新。
>
> **版本说明(2026-09-24)**:本文件由 09-15 英文版中文化重写而来,内容逐行对译;相对英文版新增或修正的位置以 ⟦补录 09-24⟧ / ⟦修正 09-24⟧ 标注,未标注行与英文版语义一致(英文版在 git 历史中)。

## 1. Feature Key 规则

- Feature Key 格式:`module.action`。
- 页面权限控制页面入口是否可见;按钮权限控制操作是否可见。
- 后端权限与数据范围校验是最终安全边界,前端显隐只是体验层。
- 小程序页面必须与 PC 页面映射到同一组 feature key。
- 首发只在 PC 提供的功能,也必须登记,移动端状态记为 `PC-only`。

## 2. 模块清单

| Feature Key | 模块 | PC 路由/页面 | 小程序页面 | 权限 | 数据范围 | 操作类型 | 移动端状态 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `auth.login` | 认证 | `/login` | `pages/login/index` | 公开 | 当前账号 | 登录 | 已实现 |
| `auth.passwordRecovery` | 认证 | PC 登录找回/人工支持流程 | `pages/login/forgot/index` | 公开 | 账号身份核验 | 重置本人密码 | 已实现 |
| `auth.currentUser` | 认证 | 布局/全局 store | 所有页面 | 登录即可 | 当前账号/集团 | 读取 | 已实现 |
| `auth.profile` | 认证/个人中心 | PC 用户菜单/个人页 | `pages/profile/index`、`pages/profile/password/index`、`pages/profile/scope/index` | 登录即可 | 当前账号/集团 | 读取/改本人密码/查看范围 | 已实现 |
| `auth.feedback` | 认证/个人中心 | PC 支持/联系兜底入口 | `pages/profile/index` 与 `pages/profile/feedback/index` | 登录即可 | 当前账号本地草稿 | 本地反馈草稿 | 已实现 |
| `auth.wechatBinding` | 认证/个人中心 | 预留微信账号绑定 | `pages/profile/index` 与 `pages/profile/wechat/index` | 登录即可 | 当前账号 | 仅绑定状态说明;OAuth/openid 绑定未接 | 已实现 |
| `auth.legalDocs` | 认证/个人中心 | 公开/法务文档 | `pages/profile/about/index`、`pages/profile/agreement/index`、`pages/profile/privacy/index` | 公开/登录 | 静态产品文档 | 读取 | 已实现 |
| `dashboard.view` | 工作台 | `/` | `pages/home/index` | `statistics:view` | 当前用户范围 | 读取/统计 | 已实现 |
| `app.launcher` | 小程序外壳 | PC 左侧菜单/应用导航 | `pages/app/index` | 登录即可 | 当前账号权限 | 导航至已授权模块 | 已实现 |
| `customer.list` | 客户 | `/customer` | `pages/customer/index` | `customer:view` | 统一客户数据范围;排序=创建时间倒序、编号倒序(2026-12-08 LIST-ORDER-TIEBREAK-DELTA-20261208:排序键必须唯一,否则同一秒创建的客户一多翻页会漏行;全系统分页列表同批修,见 [business/invariants.md](business/invariants.md) INV-13) | 读取 | 已实现 |
| `customer.detail` | 客户 | `/customer/detail/:id` | `pages/customer/detail/index` | `customer:view` | 负责人/分享/组织范围 | 读取(生命线事件；`incentive:view` 时展示该客户四项服务记录；已归档状态可 `customer:edit` 恢复) | 已实现 ⟦2026-12-30 双端对齐补生命线/四项服务/归档恢复⟧ |
| `customer.add` | 客户 | `/customer/add` | `pages/customer/form/index` | `customer:add` | 当前用户/集团 | 创建 | 已实现 |
| `customer.edit` | 客户 | `/customer/edit/:id`、详情编辑 | `pages/customer/form/index?id=:id` | `customer:edit`;叠加码:注册日 `customer:date:edit`(总监0/行政05/admin)、**最近开票日 `customer:invoice-date:edit`(2026-11-02 翻案纯推导裁决:人工设定=新基准清延期重算,后台角色管理勾选,目标=行政/销售总监/系统管理员)** | 可编辑客户范围 | 更新 | 已实现 |
| `customer.delete` | 客户 | 客户表格/详情删除 | `pages/customer/detail/index` 危险区删除 | `customer:delete` | 可编辑客户范围 | 删除 | 已实现 |
| `customer.release` | 客户/公海 | 客户表格/详情释放 | `pages/customer/detail/index` | `customer:edit` | 可编辑客户范围 | 工作流/更新 | 已实现 |
| `customer.transfer` | 客户 | 客户详情「转移客户」按钮,提交 transfer 审批 | 审批列表/详情可展示转移类单据;发起入口仅在 PC | 入口 `customer:edit` + 提交端 `approval:view`;执行侧校验接收人在册启用+同集团(admin 可跨集团) | 可编辑客户范围+同集团接收人 | 工作流/创建 | 发起 `PC-only`(审批展示已实现) ⟦补录 09-24⟧ |
| `customer.share` | 客户 | 客户详情分享 | `pages/customer/share/index` | 读 `customer:view`;新增/撤销 `customer:edit`(遗留码 `customer:share` 不作运行时门禁) | 负责人/可编辑范围 | 授予/读取分享 | 已实现 |
| `customer.finance` | 客户 | 客户详情财务页签 | `pages/customer/detail/index`、`pages/customer/finance/index`、`pages/customer/finance/form/index` | 读 `customer:view`+`finance:view`;增删 `customer:finance:edit`(+它的数据范围档位) 或(`customer:edit`+`finance:view`,按客户编辑的档位) ⟦修正 12-15:原文为"增删 `finance:manage` 或(`customer:edit`+`finance:view`)",`finance:manage`(持码不看范围)已由 V2026.12.15.1 废弃,见 PERM-CODE-TIER-DELTA-20261215⟧ | 同客户可见/可编辑范围 | 财务记录读取/创建/删除 | 已实现 |
| `customer.contact` | 客户 | 客户详情联系人页签 | `pages/customer/detail/index`、`pages/customer/contact/index`、`pages/customer/contact/form/index`、`pages/customer/contact/detail/index` | 读 `customer:view`+`contact:view`;增改删 `customer:edit` ⟦修正 2026-11-11:contact:manage 为零消费死码, 已由 V2026.11.08.1 删除(端点守卫本就是 customer:edit), 09-24"专职授权码"口径作废⟧ | 同客户可见/可编辑范围 | 联系人读取/创建/更新/删除 | 已实现 |
| `customer.log` | 客户 | 客户详情跟进记录页签 | `pages/customer/detail/index` 与 `pages/customer/log/index` | 读 `customer:view`;创建 `customer:edit`;⟦2026-12-16⟧同时生成下一步任务要 `task:manage`(没有这个码不显示这一项) | 同客户可见/可编辑范围 | 跟进记录读取/创建(⟦2026-12-16 CUSTOMER-LOG-TASK-TX-DELTA⟧可选同时生成下一步任务, 同一事务) | 已实现 |
| `customer.timeline` | 客户 | 客户详情跟进日志区块 | `pages/customer/detail/index` | `customer:view` | 同客户可见范围 | 跟进日志读取(⟦2026-10-26 用户令移除独立时间线页 `pages/customer/timeline/index`,详情页「跟进」入口与四项服务记录时间线随页退役⟧) | 已实现(降级) |
| `customer.indicator` | 客户 | 客户详情核心指标页签 | `pages/customer/detail/index` 与 `pages/customer/indicator/index` | 读 `customer:view`;保存 `customer:edit` | 同客户可见/可编辑范围 | 六项指标读取/更新 | 已实现 |
| `customer.relationship` | 客户 | 客户详情客情评分 | `pages/customer/detail/index` | `customer:edit` | 同客户可编辑范围 | 更新客情评分 | 已实现 |
| `customer.filter` | 客户 | 客户表格高级筛选 | `pages/customer/filter/index` | `customer:view` | 统一客户数据范围 | 筛选/搜索 | 已实现 |
| `customer.import` | 客户 | 客户工具栏导入 | 默认 `PC-only` | `customer:import` | 当前集团/导入范围 | 导入 | `PC-only` |
| `customer.export` | 客户 | 客户工具栏导出 | 默认 `PC-only` | `customer:export`;明细页签跟随字段码:有 `contact:view` 才带「联系人」,有 `finance:view` 才带开票记录 / 回款记录 / 阶段金额(2026-12-08 EXPORT-FIELD-SCOPE-DELTA-20261208;缺码的页签不生成、明细不查库,规则见 [business/visibility.md](business/visibility.md) §4.1) | 当前查询数据范围;每次导出写一条操作日志 | 导出 | `PC-only` |
| `task.view` | 待办任务 | `/task` 任务页;工作台任务统计角标 | `pages/home/index` 工作台任务区;`pages/task/index` 我的任务页(`/api/task/list`、`/api/task/statistics`) | `task:view` | 本人任务(管理范围见 task.manage) | 读取/统计 | 已实现 ⟦补录 09-24:英文版整模块缺失,模块 09-19 上线且为 V2026.09.23.1 权限事故主角;2026-11-16 MP 补任务页⟧ |
| `task.manage` | 待办任务 | 任务页创建/完成/取消/转交 | `pages/task/index` 创建/编辑/完成/取消/转交 | `task:manage` | 任务指派/管理范围 | 创建/完成/取消/编辑转交 | 已实现 ⟦2026-11-16 MP 补完成/取消/转交; 2026-12-30 MP 补新建/编辑⟧ |
| `file.list` | 文件 | `/file` | `pages/files/index` ⟦更正 10-07:旧 file 页及重定向壳随 1b3c865b 死页面清理删除,无存量导航可达⟧ | `file:view` | 文件夹 ACL+负责人/分享 | 读取 | 已实现 |
| `file.download` | 文件 | 文件列表/操作 | `pages/files/index`(2026-11-02 重锚: 一步打开预览+下载缓存, 原 detail 死页已删) | `file:view`+文件夹下载权 | 文件夹 ACL | 下载 | 已实现 |
| `file.textView` | 文件 | 文本类文件在线查看(txt/csv/md/log/json, utf-8+GBK 回退, 2MB 读取/500KB 渲染护栏) | `pages/files/textview/index`(2026-10-17 MP 在线查看补全新增, 文件页/详情页/激励附件/上传页四入口跳入) | `file:view`+文件夹下载权(与 file.download 同口径, 先落盘再读) | 文件夹 ACL | 读取 | 已实现 |
| `file.upload` | 文件 | 文件工具栏/弹窗 | `pages/files/index`(2026-11-02 三入口 actionSheet: 手机文件/从相册 chooseMedia/从聊天 chooseMessageFile)+`pages/files/picker/index`(web-view H5 `/mp-file-picker`, 微信无手机文件系统 API 经 H5 `<input type=file>` 调起手机文件选择器直传) | `file:upload`+文件夹 ACL | 文件夹 ACL | 上传 | 已实现 |
| `file.share` | 文件 | 文件行/弹窗分享 | `pages/files/index` 分享操作 | `file:share`+文件夹 ACL | 文件夹 ACL | 授予/分享 | 已实现 |
| `file.replace` | 文件 | 文件行替换 | PC `pages/files/index` FileTable 行内替换入口(2026-11-05 曾令全链删除, **同日用户翻案恢复**——端点/服务/双端入口/权限码全部还原, MP 通道仍无 UI 为有意现状); ⟦2026-11-06 用户令增补: 同码(`file:edit`)新增**文件重命名** `PUT /api/file/{id}/rename`(只改展示名, ossKey/类型/版本不动, 夹 P_EDIT 与 replace 同门)——MP「⋯」面板「重命名」弹层 + 后端端点; PC 端复用同接口可接⟧ | `file:edit`+文件夹 ACL | 文件夹 ACL | 更新 | 已实现 |
| `file.delete` | 文件 | 文件行删除 | `pages/files/index` 删除操作 | `file:delete`+类型默认授权(row.perms) | 类型默认授权+行级判定 | 删除 | 已实现 |
| `file.folderManage` | 文件 | 文件夹面板管理 | `pages/files/index` 与 `pages/files/folder-form/index` | `file:folder:manage`+folderActions | 类型默认授权(FOLDER 行) | 创建/更新/删除 | 已实现 |
| `file.permConfig` | 文件 | ⟦2026-11-12 J9 裁决A: 原"文件夹 ACL 弹窗"已退役(824bad90), 由"文件空间默认授权"(类型×角色×动作矩阵+整空间特批+夹级例外)取代; PC 权限中心→文件权限页签⟧⟦2026-12-06 PERM-SCOPE-DELTA-20261206: 授权的数据范围放开到「不限+全部档位」; DEC-020 私人空间不提供授权配置——面板分区移除、保存/续期直接报错、发布前已有的私人空间行标「已失效」只留删除⟧ | PC 权限中心→文件权限(FileSpaceDefaults) | `file:acl:manage` | 类型默认授权(biz_folder_type_default) | 授予/撤销/过期管理 | PC-only |
| `incentive.index` | 激励(四项激励) | `/incentive`(2026-10-23 拆分: 完整工作台不再是 tabBar 页,由应用中心「四项激励」组进入; 2026-11-05 用户令组名四项服务应用→四项激励) | `pages/incentive/index`、`pages/incentive/detail/index`、`pages/incentive/upload/index` | 读 `incentive:view`;上传 `incentive:add` | 激励分类/用户授权范围 | 读取/创建 | 已实现 |
| `incentive.home` | 激励(四项服务) | tabBar 轻量客户记录(2026-10-23 用户令拆分: 只显示客户与记录,无分类树/统计/排行/阅读;2026-10-26 用户令改拨盘展示: 点客户直达既有 detail 年/月/日转盘页,一次上传=一条记录,不进一客一册档案;records 平铺清单页退役) | `pages/incentive/home/index`(点客户跳既有 `pages/incentive/detail/index`) | 读 `incentive:view`;上传 `incentive:add` | 激励分享制(本人全部+他人已分享) | 读取/跳转 | 已实现 |
| `incentive.customerDetail` | 激励 | 客户激励档案页 ⟦2026-11-09 用户令移除⟧(2026-10-23 已令轻量页不得进档案界面;记录级操作/已读在拨盘详情页保留) | — | — | — | — | 已移除 |
| `incentive.legacyCasesAlias` | 激励 | 旧激励链接 | `pages/incentive/index` ⟦更正 10-07:cases 重定向壳随 1b3c865b 删除,兼容由历史路由表外无引用保证⟧ | `incentive:view` | 激励分类/用户授权范围 | 兼容导航 | 已实现 |
| `incentive.search` | 激励 | `/incentive/search` | `pages/incentive/index` | `incentive:view` | 激励分享制(本人全部+他人已分享) | 读取 | 已实现 |
| `incentive.markRead` | 激励 | 查询详情/已读 | `pages/incentive/index` | `incentive:view` | 可见激励记录 | 更新已读状态 | 已实现 |
| `incentive.readStats` | 激励 | 查询页已读统计面板 | `pages/incentive/index` | `incentive:read-stats` | 当前集团/月份 | 统计 | 已实现 |
| `incentive.readRanking` | 激励 | 系统设置→本月激励查询阅读排行榜页 | `pages/incentive/index` 阅读排行区块 | `incentive:read-ranking:view`(默认仅 admin,其他角色由管理员勾选) | 当前集团/月份 | 统计 | 已实现(权限内可见) ⟦补录 09-24:09-13 上线,英文版缺失⟧ |
| `incentive.upload` | 激励 | `/incentive` 上传弹窗 | `pages/incentive/upload/index` 佐证上传 | `incentive:add` | 当前用户/客户范围 | 创建/上传 | 已实现 |
| `incentive.recordEdit` | 激励 | 记录表格追加编辑 | `pages/incentive/detail/index`(含编辑/追加文件入口;customer-detail 载体 2026-11-09 退役) | 本人或授权 `canEdit` | 激励授权范围 | 更新 | 已实现 |
| `incentive.recordDelete` | 激励 | 记录表格删除 | `pages/incentive/index` 最新记录操作与 `pages/incentive/detail/index` 删除(customer-detail 载体 2026-11-09 退役) | 本人或授权 `canDelete` | 激励授权范围 | 删除 | 已实现 |
| `incentive.stats` | 激励 | `/incentive/stats`(激励统计表/客户排行 Tab;统计表下钻的激励明细页 IncentiveStatsDetail 自 2026-12-06 起分页 20 条/页 + 关键词筛选,此前整表铺开) | `pages/statistics/index` 与 `pages/ranking/index` | `incentive:view` | 激励授权/数据范围 | 统计 | 已实现 |
| `incentive.personRank` | 激励 | `/incentive/stats` 个人排行 Tab;导出按钮 | `pages/ranking/index` 排行中心·激励个人排行区块 | 数据 `incentive:view`(公司级聚合,含未分享);导出 `incentive:person-rank:export`(默认仅 admin,可勾选) | 公司级(按人聚合总积分降序) | 统计/导出 | 已实现 ⟦补录 09-24:09-23 上线,英文版缺失⟧ |
| `reminder.list` | 提醒 | `/reminder` | `pages/reminder/index` | `reminder:view` | 当前用户提醒 | 读取 | 已实现 |
| `reminder.notification` | 提醒/通知 | 提醒通知中心/详情 | `pages/reminder/index` ⟦更正 10-07:notification 两页随 1b3c865b 死页面清理删除,提醒由 reminder 模块+tabBar 角标承载⟧ | `reminder:view` | 当前用户提醒/客户可见范围 | 读取/处理通知 | 已实现 |
| `reminder.expiring` | 提醒 | `/reminder` 到期客户 | `pages/reminder/index` 到期客户 | `reminder:view` | 统一客户范围 | 读取 | 已实现 |
| `reminder.process` | 提醒 | 提醒行处理 | `pages/reminder/index` | `reminder:view` | 当前用户提醒 | 更新 | 已实现 |
| `approval.list` | 审批 | `/approval` | `pages/approval/index` | `approval:view` | 申请人/审批人/组织范围 | 读取 | 已实现 |
| `approval.detail` | 审批 | 审批行详情 | `pages/approval/index` 与 `pages/approval/detail/index` | `approval:view` | 申请人/审批人/组织范围 | 读取/时间线；待办节点转交(另需 `approval:transfer`) | 已实现 ⟦2026-12-30 MP 补节点转交⟧ |
| `approval.approve` | 审批 | 审批行/工作台批准 | `pages/approval/index` 与 `pages/approval/detail/index` | `approval:approve` | 当前审批节点 | 工作流/更新(延期单支持通过并调整 1~3650 天) | 已实现 ⟦2026-12-30 MP 补延期天数弹窗⟧ |
| `approval.reject` | 审批 | 审批行/工作台驳回 | `pages/approval/index` 与 `pages/approval/detail/index` | `approval:reject` | 当前审批节点 | 工作流/更新 | 已实现 |
| `approval.submit` | 审批 | 客户/公海/提醒等流程,`/api/approval/submit` | `pages/customer/detail/index` 与 `pages/sea/index` | 提交端 `approval:view`+来源操作权限 | 来源业务范围 | 工作流/创建 | 已实现 |
| `sea.list` | 公海 | `/sea` | `pages/sea/index` | `sea:view` | 可见池/数据范围 | 读取 | 已实现 |
| `sea.claim` | 公海 | 公海行捞取 | `pages/sea/index` 与 `pages/sea/claim-detail/index` | `sea:claim`+行 `canClaim` | 池/组织/用户规则 | 工作流/创建 | 已实现 |
| `sea.edit` | 公海 | 公海行编辑/客户表单 | `pages/sea/index` 至 `pages/customer/form/index?id=:id&from=sea` | `customer:edit`+行 `canEdit` | 池/客户编辑范围 | 更新 | 已实现 |
| `sea.import` | 公海 | 公海导入弹窗 | 默认 `PC-only` | `sea:import` | 池导入范围 | 导入 | `PC-only` |
| `sea.delete` | 公海 | 公海行删除,`/api/sea/pool/{id}` | `pages/sea/index` 行删除 | `sea:pool:delete`+行 `canDelete` 且 `available` 状态 | 池删除范围 | 删除 | 已实现 |
| `sea.config` | 公海 | 系统配置/公海池管理 | 默认 `PC-only` | `sea:config:view/edit` | 配置范围 | 配置增删改查 | `PC-only` |
| `statistics.dashboard` | 统计 | `/statistics`、`/indicator` | PC 仪表盘;`pages/home/index`、`pages/statistics/index`、`pages/statistics/detail/index`、`pages/indicator/index` | `statistics:view` 入口 + 各模块查看码（客户/文件/四项激励/法布施/人员/学分/公海/审批/任务/提醒） | 各模块数据范围 | 统计（10 个模块看板，小程序同口径） | 已实现 ⟦2026-12-30 双端对齐 10 看板⟧ |
| `statistics.customerRankings` | 统计 | `/ranking/customer`(考核与分析→客户排行:四项服务/客情/六项指标三类排行) | `pages/ranking/index` 排行中心 | `statistics:view` | 四项服务聚合=激励分享制;指标/客情=客户可见范围(口径差异系 G2 安全设计,待产品裁决是否统一) | 统计 | 已实现 ⟦补录 09-24:英文版未单列;口径注释反映 09-24 修复⟧ |
| `score.entry` | 积分 | `/score/entry` | 默认 `PC-only` | 页面 `score:entry`,**批量录入 `/score/entries/batch` 也是 `score:entry`**(积分项 CRUD 才是 `score:manage`) ⟦修正 09-24:原文"写 score:manage"为英文原文笔误,与代码不符;GPT 二轮审查 P1-013 抓出⟧ | 集团内积分可见集合 | 批量录入/创建更新 | `PC-only` |
| `score.ranking` | 积分 | `/score/ranking` | `pages/ranking/index`、`pages/ranking/detail/index`、`pages/customer/detail/index` 客户下钻 | `score:view` | 可见用户 | 读取/统计 | 已实现 |
| `system.user` | 系统 | `/system/user` | `PC-only` | `system:user:*` | 组织管理员/用户管理范围 | 账号增删改查 | `PC-only` |
| `system.role` | 系统 | `/system/role` | `PC-only` | `system:role:*` | 当前集团/全局配置 | 角色增删改查/授权 | `PC-only` |
| `system.position` | 系统 | `/system/position` | `PC-only` | `system:position:*` | 当前集团/组织配置 | 岗位增删改查/规则绑定 | `PC-only` |
| `system.dept` | 系统 | `/system/org` | `PC-only` | `system:dept:view/edit` | 当前集团/组织树 | 组织增删改查/管理员绑定 | `PC-only` |
| `system.config` | 系统 | `/system/config` | `PC-only` | `system:config:view/edit` | 当前集团/系统配置 | 配置增删改查 | `PC-only` |
| `system.log` | 系统 | `/system/log` | `PC-only` | `system:log:view` | 当前管理范围 | 审计读取 | `PC-only` |
| `system.recycle` | 系统 | `/system/recycle` 回收站(已删除客户/已删除人员/已删除文件,搜索+分页+详情抽屉) | `PC-only` | `system:recycle:view`(页面/列表/详情)+`system:recycle:restore`(恢复)+`system:recycle:purge`(彻底删除/清空文件回收站),默认仅系统管理员,其他角色由管理员在角色管理勾选 | 当前集团(客户/文件);人员为全局 | 读取已删除数据/详情/恢复/彻底删除(客户校验同名活跃卡/原负责人在册/公海无残留,彻底删除前校验发票回款激励指标日志阶段金额审批无关联;人员校验账号未占用/业务关联为零;文件删除先进回收站,保留期由 `file.recycle.retention.days` 控制(默认30天,0=不自动清理),恢复校验原文件夹/上传人/私有配额,彻底删除校验未被激励记录引用) | `PC-only` ⟦补录 10-18⟧ |

| `system.group` | 系统 | `/system/group` 集团管理 | `PC-only` | 读 `system:group:view`(迁移默认授予所有角色,只读);写 `system:group:add/edit/delete`(仅平台管理员,非 admin 持码也 403 ADMIN_ONLY) | 当前集团(单集团部署) | 集团只读查看/管理员编辑;仅系统无集团时管理员可创建(已有→400 SINGLE_GROUP_ONLY);编码不可改;唯一活跃集团不可禁用/删除 | `PC-only` ⟦补录 11-15⟧ |
| `system.permissionMeta` | 系统 | `/system/config` 权限中心 | `PC-only` | `system:menu:view`/`system:role:view`/`system:scope:grant` | 当前集团 | 权限点元数据(类型/父码/范围轴/scopeMode/adminOnly/requiresOrgAdmin/废弃/依赖),驱动矩阵标签、置灰与范围控件 | `PC-only` ⟦补录 11-15⟧ |
| `customer.fieldPermission` | 客户 | 客户编辑表单(注册日/最近开票日) | `PC-only` | 功能码 `customer:edit` + 字段码 `customer:date:edit`/`customer:invoice-date:edit`(从属码,必须同授;继承客户编辑范围) | 继承 `customer:edit` 数据范围 | 字段级编辑;缺字段码 → 400 FIELD_PERM_REQUIRED | 已实现 ⟦补录 11-15⟧ |
| `system.rule` | 系统 | `/system/rule` | `PC-only` | `system:rule:*` | 当前集团/系统配置 | 规则增删改查 | `PC-only` |
| `fabushi.browse` | 法布施 | `/fabushi/book`(书目管理页, fabushi:book:view 门) | `pages/fabushi/index`、`pages/fabushi/book/index` | `fabushi:view`(+`fabushi:book:view` PC 页面码) | 社区全员可见(无行级范围档; 团队统计走 `fabushi:stats:view`) | 读取 | 已实现 ⟦一期 2026-11-15⟧ |
| `fabushi.community` | 法布施 | `/fabushi/feed`、`/fabushi/library`、`/fabushi/detail/:id`、`/fabushi/read/:bookId`、`/fabushi/shelf` | `pages/fabushi/feed/index`、`pages/fabushi/detail/index`、`pages/fabushi/book/index`、`pages/fabushi/index` | `fabushi:view`/`fabushi:create` | 社区全员可见 | PC 认知广场/详情/评论/木鱼/复诵/已读/发布/书目浏览/PDF 在线阅读(员工端)；我的觉醒与书架并入 shelf 页；管理页另按 book/content/stats 码 | 已实现 ⟦2026-11-16 PC 社区页补齐; D4/D5/D7 命名与觉醒 2026-11-23 切片6⟧ |
| `fabushi.attachment` | 法布施 | `/fabushi/feed` 发布/`/fabushi/detail/:id` | `pages/fabushi/upload/index`、`pages/fabushi/image-editor/index`、`pages/fabushi/detail/index`、`pages/fabushi/uploader/index` | `fabushi:create` | 本人内容 | 图片/音频/视频附件上传/展示; 手机本地文件经 H5 票据通道(`/mp-fabushi-uploader`, 短时票 scope=upload∧scene=fabushi, 主 JWT 不进 URL); 小程序选图后可放大查看、裁剪、标注(划线/方框/圈, 可选颜色与粗细, 可撤销、清空; 标注随裁剪区域一起导出, 落在区域外的不导出; 导出长边不超过 1600, 可用原图) | 已实现 ⟦2026-11-16; F3a H5 手机文件通道+三入口 2026-11-19; GL-12 小程序图片编辑(放大查看+裁剪) 2026-11-24; GL-12 标注 2026-11-25⟧ |
| `fabushi.section` | 法布施 | `/fabushi/book`(章节弹窗) | `pages/fabushi/book/index` | 读 `fabushi:view`;写 `fabushi:book:manage` | 社区可见 | 章节树浏览/维护 | 已实现 ⟦2026-11-16⟧ |
| `fabushi.reading` | 法布施 | `/fabushi/shelf`(我的觉醒/我的内容/书架/记录/提醒)、`/fabushi/read/:bookId` | `pages/fabushi/index`(觉醒[含「我的内容」]/书架页签)、`pages/fabushi/reader/index`、`pages/fabushi/settings/index`、`pages/fabushi/records/index`(阅读记录/打卡日历)、`pages/fabushi/highlights/index`(我的书摘) | `fabushi:view` | 本人 | 我的觉醒三板块聚合/我的内容(自己发过的内容, 按类型看; 2026-12-13)/个人那边的本月诵读·随施·再读按天计不按条(2026-12-13 FABUSHI-DELTA-20261212 C15，两端；数字来自 C7 加的天数字段)/书架管理(想读·在读·已读完/置顶/分组/批量)/PDF 页码级进度/阅读记录/提醒设置/页码书签(小程序阅读器内可切书签、我的书摘按书归集)/阅读器版式(背景·缩放·对比度·裁边·单连续页·百分比) | 已实现 ⟦二期阅读链 2026-11-16; MP/PC H5 PDF.js 页码级 2026-11-16 P2/P3; D7/D20/D23 觉醒与书架 2026-11-23 切片6; D19/D24 批1 版式+书签 2026-11-23 切片7（重排/书内搜索留批2）; 2026-11-25 小程序按原型 v7 重做外观, 新增阅读记录页; FABUSHI-DELTA-20261212 C11 / C12 PC 与小程序的「我的内容」2026-12-13⟧ |
| `fabushi.create` | 法布施 | PC `/fabushi/feed` 发布弹窗（`?scope=` 直达三通道）+ 书目管理页提交弹窗 | `pages/fabushi/upload/index`（`?scope=`） | `fabushi:create`/`fabushi:content:manage` | 本人发布；删除：本人或内容管理员 | 三类上传：每日诵读（直接传/选书章节）、每日随施（免标题免书目）、再读一本（三级选书+章节自录）；评论/木鱼/复诵/提交书目；**本人或内容管理员可删复诵、评论（FABUSHI-DELTA-20261212 C10，2026-12-13；删别人的录音进删除人的回收站，不填原因、审计里记是谁删的）** | 已实现 ⟦一期 2026-11-15; 附件图/音/视 2026-11-16; D1/D8/D9/D10 三通道 2026-11-23 切片1-4; FABUSHI-DELTA-20261212 删除放宽 2026-12-13⟧ |
| `fabushi.bookManage` | 法布施 | `/fabushi/book`(审核/驳回/停用/挂PDF/删除) | `PC-only` | `fabushi:book:manage` | — | 书目审核/治理/软删(关联心得书架进度保留) | `PC-only` ⟦一期 2026-11-15; 删除(软删+审计留痕) 2026-11-16⟧ |
| `fabushi.contentManage` | 法布施 | `/fabushi/content`(下架/恢复留痕) | `PC-only` | `fabushi:content:manage` | — | 内容下架/恢复/治理 | `PC-only` ⟦一期 2026-11-15; 恢复 2026-11-16⟧ |
| `fabushi.stats` | 法布施 | `/fabushi/stats`(渐变 hero+图标 KPI+成员榜奖牌+部门进度+月度报告+类别热度+趋势) | `pages/fabushi/index`(工作台统计页签: 个人/团队/部门进度/月度简报)、`pages/statistics/index`(法布施看板) | `fabushi:stats:view`(独立数据范围档 fabushi/stats_view, 照激励拍板B模式; 月度导出 `fabushi:stats:export`) | 团队统计可见集(独立档) | 读取/统计；**月度报告「个人月统计（按天）」+ 统计页能切月份（2026-12-13 FABUSHI-DELTA-20261212 C14，两端；每行三个天数来自 C7 加的成员榜字段）；2026-12-30 小程序补周期看板(本周/本月)与团队累计，CSV 导出保持 PC-only** | 已实现 ⟦一期 2026-11-15; 看板聚合+CSV 导出 2026-11-16; 部门进度+月度报告 2026-11-16 P3; D28 视觉升级 2026-11-23 切片7（口径与接口零改动）⟧ |
| `fabushi.activity` | 法布施 | ~~`/fabushi/shelf`(共读活动页签)~~ | — | `fabushi:view`(+`fabushi:activity:manage` 发起/结束) | 社区全员可见 | **已下线（2026-11-22 裁决 D22）**：双端入口隐藏；接口冻结保留（`FabushiActivityController` 标注 `@Deprecated`），存量活动数据可查；权限码 `fabushi:activity:manage` 保留不回收 | 已移除 ⟦2026-11-22 D22⟧ |
| `fabushi.feed` | 法布施 | `/fabushi/feed`(认知广场) | `pages/fabushi/feed/index`、`pages/fabushi/detail/index`、`pages/fabushi/bybook/index` | `fabushi:view`/`fabushi:create` | 社区全员可见 | 认知广场三分区（每日诵读/每日随施/再读一本）+ 再读一本按书下钻（小程序“按书浏览”页）；朋友圈式信息流/详情/评论/木鱼/复诵/已读；发布/互动需 create；**认知广场只放别人发的（2026-12-13 FABUSHI-DELTA-20261212 C11 / C12：PC 和小程序的列表接口都带 owner=others，PC 页签角标同口径；自己发的去「我的觉醒 → 我的内容」看）**；**再读一本·按书浏览可切方向：后至前（默认，最新在前）/ 前至后（2026-12-13 FABUSHI-DELTA-20261212 C13，两端；选「前至后」时列表接口带 order=asc，从第 1 页重新取）**；**复诵、评论可由本人或内容管理员删除（S5 2026-11-28；2026-12-13 FABUSHI-DELTA-20261212 C10 从「仅发起人本人」放宽；行级软删，录音软删进删除人的回收站）**；**单段语音/复诵音频上限 5 分钟（S1，旧 60s）**；**双端信息流/详情/发布页的小图取缩略图、点开放大才取原图（2026-12-06；此前小图直接取原图，生产首屏 16 张图 4.9 MB）** | 已实现 ⟦一期 2026-11-15; D15/D21 三分区+按书浏览 2026-11-23 切片1-5; FABUSHI-DELTA-20261128 S1/S5/S4「打开这本书」2026-11-28; FABUSHI-FEED-THUMBNAIL-DELTA-20261206 小图走缩略图 2026-12-06⟧ |
| `profile.diagnostic` | 我的 | — | `pages/profile/diagnostic/index` | `authenticated` | 仅本人 | 权限诊断(用户/范围/epoch/权限码只读展示) | 已实现 ⟦2026-11-15⟧ |
| `common.personPicker` | 公共(选人控件) | 各页面的选人弹窗(统一选人组件,另一批接入;没有独立路由) | 选人页(另一批接入) | 登录即可(候选集在服务端强制,不挂数据范围) | 当前集团成员里在用、未删除、不是服务账号(`sys_user.account_kind`)的账号,默认不含本人;账号只下发给有 `system:user:view` / `system:org:admin` 或组织管理员的人 | 读取候选与搜索(姓名 / 拼音)、按编号回显、记「最近」(每人 10 个,不写操作日志) | 规划中 ⟦2026-12-08 PERSON-PICKER-DELTA-20261208:后端三个接口已实现并有用例钉住,PC 选人组件与小程序选人页另批⟧ |

## 3. 工程使用规则

- 小程序开发每次只认领一个待办 feature key。
- 每个 feature key 在 UI 完成前必须先过后端权限验证。
- 每个小程序页面必须使用 `/api/auth/info` 下发的权限集合,禁止自建独立角色规则。
- 新增后端端点后必须重跑 `scripts/gen-unified-feature-audit.py` 更新对账输出。
- 新增权限码必须先经迁移/数据库配置登记,再重新生成权限字典。
- 权限配置变更必须走 epoch+WS 实时通道(P4,2026-11-27):写点 bump、PC/MP 客户端订阅、1s 兜底;契约 `check-perm-realtime-contract.sh`;禁止绕过 epoch 直改缓存。
- 非超管编辑自身所属角色时,禁止移除调用者当前持有的权限码(防 403 自锁;`SysRoleService.assertNoSelfPrivilegeRemoval`,权限审计 2026-11-30)。
