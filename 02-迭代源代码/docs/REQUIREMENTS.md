# AIGICRM 需求总册(中文)

> 版本 2026-09-24。本册是**全部需求的收拢入口**:业务背景→角色→功能全景→业务流程→规则数值→未决事项。分层阅读:本册=索引与摘要;[unified-feature-manifest.md](unified-feature-manifest.md)=功能/权限逐条清单;[business/](business/README.md)=流程与规则细节(每篇标注代码来源锚点)。历史英文版 blueprint(09-15)由本体系取代,留档 git。

## 1. 业务背景

艾志(南京)环保管接技术股份有限公司销售体系(山西/河北/内蒙古三办事处)的客户资源与激励管理。核心诉求:

- 客户资源公司化:负责人制+保护期+公海回收,防客户随人走;
- 四项服务的佐证化管理:成熟创新/突破开拓/铺垫宣传/新建改建扩建大修,记录带安装前/中/后文件佐证,分享制传阅;
- 三端一致:PC(Web)与微信小程序共用后端/账号/权限/数据,仅界面形态不同;
- 集团多租户隔离(fail-closed:无归属=不可见)。**【部署形态裁决 2026-10-04:单集团——当前及可预见期仅一个集团(主体:艾志南京),org 默认落主集团组织 1 是正确行为;跨集团相关能力(转移跨集团拦截/集团切换/第二集团引入时的 org 兜底重评)为架构预留,非本期需求】**

## 2. 角色与授权体系

| 角色 | 语义 | 数据范围默认 |
| --- | --- | --- |
| admin(系统管理员) | 平台超管,豁免租户/集团边界 | all |
| 0 销售总监 | 业务管理 | custom(自定义组织集) |
| 05 行政 | 行政管理(持系统用户管理等敏感码) | office |
| 06 销售员 | 一线 | team |

叠加三条独立授权轴:①用户级数据范围 override;②用户新增 / 编辑 / 删除的权限码 + 「用户管理」档位(【2026-12-15 PERM-CODE-TIER-DELTA-20261215】起不再挂「组织管理员」身份;**任何人不可操作 admin 账号**);③激励授权面板(按人四开关:查看分享/查看全部/编辑/删除他人记录)。新角色可经角色管理自建。

## 3. 功能全景(按模块,详见 manifest 逐条)

- **客户**:增删改查/高级筛选/导入导出;详情含联系人/财务/跟进/时间线/六项指标/客情评分;转移(审批制)/分享(即时)/释放入海。
- **待办任务**:本人任务列表/统计,管理方创建/完成/取消;工作台角标联动。
- **文件中心**:文件夹树+ACL;上传/替换/删除/分享;按人 10GB 配额;匿名公开下载通道(仅静态资源)。
- **激励(四项服务)**:分类树浏览/上传佐证/查询(分享制)/已读跟踪/统计三视图(统计表/客户排行/个人排行)/阅读统计与排行榜;记录编辑/删除按授权面板。
- **提醒**:六类(到期/开票超期/从未开票/三类分享);到期提醒每日物化跟进。
- **审批**:捞取/延期/转移/配额四类动作;配置流(串行阶段/或签会签)优先,兜底角色+直属领导。
- **公海**:按办事处配置池;释放/捞取(审批+原子锁)/池删除/池配置(PC)。
- **统计**:工作台仪表盘/统计页/积分排行页(客户排行三类口径)/指标页。
- **积分**:积分项定义/批量录入(Excel)/网格/公司级排行(**与激励分是两套体系**)。
- **法布施**:我的觉醒三板块(每日诵读/每日随施/再读一本)+认知广场三分区与按书下钻+朋友圈式发布(三类通道)+书架管理(想读/在读/已读完/置顶/分组)+PDF 阅读器(逐页进度/版式/书签)+复诵+统计看板;共读活动已下线(2026-11-22 裁决);详见 [manifest](unified-feature-manifest.md) 与 [业务完整性清单](fabushi-business-completeness-20261117.md)。
- **系统管理**:用户/角色/岗位/组织/配置/字典/日志(均 PC)。

## 4. 业务流程索引(business/ 逐篇)

| 领域 | 一句话流程 | 文档 |
| --- | --- | --- |
| 客户生命周期 | 创建→保护期(360天,开票滚动)→临期(30天)→到期→公海→捞取/转移/归档 | [customer-lifecycle.md](business/customer-lifecycle.md) |
| 审批 | 提交(取号/定节点)→串行阶段或签会签→通过执行四类动作 | [approval.md](business/approval.md) |
| 激励与分享 | 上传带佐证→分享制传阅→已读跟踪→三视图排行 | [incentive.md](business/incentive.md) |
| 提醒 | 凌晨物化+admin 手动补→pending 跟进→processed→次日循环 | [reminder.md](business/reminder.md) |
| 数据范围 | 十一档范围×集团推导×模块细化;集团归属与登录同口径;三类下拉分工与筛选项范围 | [visibility.md](business/visibility.md) |
| 认证会话 | 限流登录→JWT(jti 拉黑)→集团切换重签→找回密码三步 | [security-auth.md](business/security-auth.md) |
| 文件中心 | ACL 授权→上传(配额差额计扣)→分享/下载 | [file-center.md](business/file-center.md) |
| 积分 | 定义积分项→按期批量录入→公司级排行 | [score.md](business/score.md) |
| 任务 | 创建/指派→pending→完成/取消;超期筛选 | [task.md](business/task.md) |
| 财务 | 开票/回款记录→最近开票日驱动保护期→开票类提醒 | [finance.md](business/finance.md) |
| 系统管理 | admin/orgAdmin 双轨管人;角色勾选即时生效 | [system-admin.md](business/system-admin.md) |

## 5. 关键规则数值(生产现值,2026-11-02 口径批更新)

保护期 365 天(一年) / **捞取后短保护 180 天** / 临期窗口 30 天 / 延期一次 +365 天 / 开票超期 365 天 / 从未开票宽限 365 天(基准=注册日) / 登录限流 5 次(用户名)·20 次(IP)·锁 15 分钟 / 文件配额 10GB 每人 / 审批直属领导向上最多 5 层 / team 范围深度 ≤5。到期公式=三线取最晚(建档+365/开票+365/捞取+180)+累计延期,详见 [business/customer-lifecycle.md](business/customer-lifecycle.md) §3。完整表见 [business/README.md](business/README.md)。

## 6. 未决事项(截至 2026-09-24 晚)

> GPT 二轮整改清单(50 项)已并入台账:[REMEDIATION-20260924.md](REMEDIATION-20260924.md)——已上线 5 项/已裁决关闭 2 项/已验证无需改 2 项(P0-009 公开下载三重防线+匿名探针、P1-022 停用会话每请求校验+行为实证)/已修正 1 项(score 权限文档)。

| 事项 | 状态 |
| --- | --- |
| 菜单-权限码 1:1 治理(2026-11-12 T5 台账) | **契约已上(check-menu-code-uniqueness)**;存量多页面行白名单=有意多路由(statistics/score/customer/incentive/sea/file:view/fabushi:view)+隐藏字典行(system:user/dept:view)+时序重登记(system:log:view);**待产品裁决: system:config:view 3 页面行(配置组/字典/系统设置)是否合并**——功能歧义型真违例;2/3 混合(customer:add/incentive:stats:view/fabushi:view)历史形态保留; fabushi:view 为 2026-11-16 PC 社区页(内容流/书目浏览)+既有按钮行同码多路由 |
| 工作台菜单行 permission 恢复(任务卡T5.1默认恢复码) | **不采纳,已有用户裁决(2026-11-12 裁决A)**: dashboard:view 退役、菜单行 permission=NULL=菜单可见性与发码解耦, 路由守卫单键 statistics:view, 行政补绑已落地(design.md 已知问题#1) |
| 系统设置入口码 vs 页内接口码(2026-11-12 T6 台账) | **pane 级已门控**(PermCenter: 功能与范围=system:menu:view/公海池=sea:config:view/文件权限=file:acl:manage, 无码藏入口+默认域回退预览; 403 文案=PermissionHintService 自动按注解码);**待产品裁决: 入口路由码 system:config:view 是否并集放行(勾了 sea:config:view 但无入口码仍进不了系统设置页)**与日志页签拆出独立入口——涉及菜单语义不擅动 |
| T10 底座收敛台账(2026-11-12) | ①dataScopeOverride **非死路不删**(SysUserService:393/453 活调用——用户表单→validate→落库链路完整, D9"疑似死路"判断不成立) ②码↔范围键映射已双源契约锁(check-perm-scope-targets-parity, 12 对一致), **生成化(scope-targets.json)挂账待后续** ③退役码(dashboard:view/ranking:customer:view)字典重生成=**BLOCKED**(本机禁连库, 待生产部署后跑 gen-permission-dict.sh) ④新角色 file 默认档=self/OWNER 保守档已实现(T10.4), 若产品要"本部门"口径另令调整 |
| Go-Live 验收台账(2026-11-12 凌晨, 承接交付方方案) | 逐项核查后处置: B1 工作区冻结✅(0 项, HEAD 可冻结); B2 CI 接线已修(upload-artifact+四路径前缀+osv 假绿, **推送后首跑 CI 见真章**); B3 勾选不生效✅(T0-T10 全链, 28 用例行为矩阵); B5 性能基线已落盘(check-prod-perf rc=0 首页 117ms+安全头全过; k6 全量压测**待环境**, 引用 11-11 性能体检结论=系统无真实性能问题); B6 空库重放 artifact 已落(runs/golive-20261112/evidence/, rc=0); B7 MP 缺页(任务/学分/激励统计族)**待产品裁决: 补齐或登记 PC-only**; B4 Sonar 待 SONAR_TOKEN(用户动作)+覆盖率 57.4% 与 auth/score 补测计划待排; B8 矩阵 28 用例九模块✅+Playwright 5 主链 E2E 待排。**有条件放行项清单**: 覆盖率 57%/a11y 缺口/大服务类(CustomerService 2476 行)/死配置 19 组(A 步待令)/system:config:view 3 行(待裁决)/统计客户双 key(业务分层有意)——各需书面豁免+修复计划 |
| Go-Live 二轮复核处置(2026-11-12) | **P0 已修**: ①CI 三处(boot-smoke 补 setup-java@4 temurin21/empty-db-replay 断言码路径补前缀/新增 contracts job 把 168+ 契约纳入 quality-gate 汇总) ②**四契约负例自证补真**(check-file-perms-view=沙箱回退单词门控/check-menu-code-uniqueness=递归实例内存摘白名单 system:user:view/check-perm-scope-targets-parity=沙箱删 sea:view 映射/check-permission-config-consumption=变异改"全锚剥离"修 2→2 失效)——四者正例 rc=0/负例 rc=1, 证据=runs/golive-20261112/evidence/contract-negative-proof.log ③覆盖率固定产出=scripts/gen-coverage.sh(56.9%/分支 36.4%, 证据 coverage-report.log)。**交付物边界声明**: 仓库根 32 项未提交(00-项目管理原型/out/.workbuddy-ai)非交付代码, 交付物=02-迭代源代码/+.github/; 证据包根=~/东来/Agent/00-管理/项目执行/802fad80-*/runs/golive-20261112/evidence/(空库重放/性能基线/负例自证/覆盖率四件)。**仍待**: push 后 CI 首跑日志/UAT/备份恢复演练/可观测端点裁决/Sonar token/MP 缺页 |
| 外部审计 P0 处置(2026-11-12 SJ-AUDIT-01) | **P0-1 CRITICAL 已修**: assertDeletable 补 biz_customer_stage_amount 现行载体(legacy invoice/payment 对新建客户恒空致"有票款拒删"失效; 与 RecycleService 两口一致)+负例 delete_withStageAmountsOnly_rejected。**P0-2 HIGH 已修**: 休眠端点 GET /api/customer/rankings 整体退役(controller 端点+customerRankings 三段 SQL+groupCondition 死代码+PR-22 用例, 双端零引用; 现行入口=statistics/customer-rankings applyDataScope 收口)。**P0-3 已修**: Boot 4.1.0→4.1.2(Tomcat 11.0.27/Spring 7.0.10/netty 4.2.19)+jackson2-bom 2.21.7+jackson3 3.1.7+**传递依赖四覆盖(okhttp 4.12.0/okio 3.6.0/commons-compress 1.26.0/commons-io 2.14.0, mvn 992/992)**。**P0-4 裁决**: follow-redirects 3 High=axios Node 传输层依赖, 浏览器 bundle 不含(vite 打包纯 SPA); axios 升 1.21.1 被 npm 10.9.8 arborist bug(edgesOut null)阻断——**ACCEPTED+台账跟踪**, npm 修复后升级; @vue/server-renderer(无 SSR 暴露)/source-map-js(仅构建链)同类; CI npm audit 改带理由 allowlist 判级(未裁决项仍红); **osv 五跑实测两项 fixed=--(上游无修复版)**: bcprov-jdk15on 1.70(GHSA-wjxj 5.5)/ini4j 0.5.4(GHSA-jr6h 7.5)——ACCEPTED+跟踪上游。**P0-5 Sonar 待用户 token; P0-6 三修复已落库**。**【12-16 更新】P0-3 的依赖钉和 P0-4 里 bcprov、follow-redirects 两项的处置已随 `DEPENDENCY-CI-SCAN-DELTA-20261216` 重做, 见下一行** |
| 依赖与 CI 扫描(DEPENDENCY-CI-SCAN-DELTA-20261216) | **已做(2026-12-16, 随 r19)**: ①CI 漏洞判级那一行 `\d`→`[0-9]`(GNU grep 不认 `\d`, 这一步原先对前后端都无条件放行); Linux 容器重放 10 个场景=原样绿、注入 9.9 红、对照组绿。②后端 Excel 库 EasyExcel 3.3.4→FastExcel 1.3.0(带 POI 5.4.1), 28 个 Java 文件(主代码 16 + 测试 12)只换包名和门面类, 不动读写参数; `commons-compress` 1.26.0→1.27.1、`commons-io` 2.14.0→2.18.0(POI 5.4.1 按这两个版本编译)。③短信 SDK(dysmsapi 3.1.0)带的 BouncyCastle 从停更的 `*-jdk15on 1.70` 线换成 `bcpkix-jdk18on 1.87` 线——上一行 P0-4 里 bcprov「上游无修复版、ACCEPTED」一项销账; 钉=`DependencyLinePinTest`。④`ini4j 0.5.4`(阿里云 OSS SDK 带的, 上游 2015 年后无新版本)仍无修复版: CI 里按包名过滤, 是唯一一条放行、带理由。⑤电脑端锁文件用 npm 11 升一轮(72 处, 都在声明范围内), `vue` 声明范围 `^3.5.34`→`^3.5.47`。**结果(osv-scanner 2.7.1, 改前→改后)**: 后端 4 个包 9 条→1 个包 1 条(ini4j 7.5, 无修复版); 前端 12 个包 42 条(1 Critical/16 High/21 Medium/4 Low)→2 个包 4 条 Medium(全在 `(dev)` 测试工具链: `@vue/test-utils`→`js-beautify` 1.x→`glob`/`minimatch`, 修它要升大版本)。**验证**: 导出改前改后逐格比对 8 份工作簿 / 22 个页签 / 867 格全同(值、类型、显示格式、数字格式、列宽; 改一格即报出); 带「重名 zip 条目」的文件导入被拒、整份不入库、回一句说人话的提示(旧代码上这条断言是红的); 5000 行×28 列读写耗时同量级; 启动日志无 log4j 告警。**要知道的一处内部不同**: FastExcel(POI 5)写出的 xlsx, 条目的大小和校验值写在数据描述符里(ZIP64 的 8 字节写法); 按 zip 末尾目录读的都读得了(Excel、WPS、解压工具、Commons Compress、POI), JDK 自带的 `ZipInputStream`/`ZipFile` 在 JDK 21 上读不了——以后读 xlsx 只走 `FastExcel.read(...)` 或 POI(钉: `ExportedWorkbookReadersPinTest`)。 |
| 激励的「第二道闸」(INCENTIVE-SECOND-GATE-DELTA-20261216) | **已做(2026-12-16, 随 r19)**: 激励类别的增 / 改 / 删从「激励编辑」换成新码 `incentive:category:manage`「激励类别管理」(上线时绑系统管理员、销售总监、行政); 激励专项授权的授权 / 收回从「系统配置编辑」换成新码 `incentive:grant:manage`「激励专项授权」(只绑系统管理员)。为什么: 「激励编辑」生产上销售员 24 个账号都有, 等于谁都能改全局类别和分值(把分值调高再录一条, 分就高了); 「系统配置编辑」销售总监有, 等于可以给自己开「查看全部 + 编辑 + 删除」。**连带的退役**: `incentive:edit` 换码之后前后端都没有地方认它(录记录认 `incentive:add`, 改 / 删自己的记录认 `incentive:view` + 归属判定), 留着就是一个「勾了不生效」的码——迁移 `V2026.12.16.1` 里一并退役(照 12-15 退役 `finance:manage` 的四步: 注册表标废弃、动作注册表停用、从所有角色解绑、菜单行停用)。迁移只加行、只改配置; 两个新码都依附 `incentive:view`(只勾管理码、不勾查看码, 保存被拒: 400 `FIELD_PERM_REQUIRED`); 权限版本号全员 +1。**上线那一刻**: 销售员不能再改类别; 销售总监不能再开专项授权(要保留就在权限中心给他勾新码); 系统管理员、行政管类别照旧。**验证**: 真库用例 `IncentiveControllerFullEnvIT` 33 条(只有旧码的人 403、只有新码的人能做、四个真实角色各自的持码结果), `IncentiveSecondGateMigrationIT` 7 条(两个码登记在「四项激励」下、绑定、注册表行、旧码从各处摘干净、重跑幂等、绑定丢了会回来、照生产的样子摆回去再跑一遍)。**变异自证**: 改坏迁移两处 → 4 条红; 两个控制器改回旧码 → 2 条单元钉红, 真库「只有系统配置编辑的人授权」从 403 变成 200; 两个页面改回旧码 → 5 条页面用例红。 |
| 归档客户不入公海(SEA-ARCHIVED-REFUSE-DELTA-20261216, 裁决 `DEC-AIGICRM-030`) | **已做(2026-12-16, 随 r19; 裁决是 11-28 下的, 这是落地)**: 进公海的唯一口子 `SeaService.addToSea` 一进来就拒绝归档客户(提示「归档客户不入公海，请先恢复」), 手动释放 / 删除账号 / 到期任务 / 公海导入四个入口都经过它; 手动释放接口同步加前置校验(同一句)。**删除账号**时名下的归档客户不进公海——跳过、分享照清、账号照常删除, 接口把「没进公海的归档客户数」带回来(`DELETE /api/system/users/{id}` 原先不带数据, 现在是这个数, 0 就是照旧), 电脑端提示里说明几个、仍挂在该人员名下。小程序详情页对归档客户不显示「释放到公海」(电脑端列表本来就只给「恢复」)。**顺路**: 公海里的客户不能归档(提示「公海里的客户不能归档，请先捞取」)。不改库、不加迁移、不加权限码。**验证**: 先在旧行为上跑——正好 4 条新用例红(归档客户释放回 200、公海客户能归档、归档客户能进公海、删账号时归档客户照样进公海), 对照组绿; 实现后单元 7 条 + 真库 2 条(客户控制器 26 / 0、人员控制器 22 / 0)全绿; 变异自证三处闸改坏 → 3 条单元钉红、真库 2 条红; 到期任务去掉一处归档排除 → 防御钉红; 小程序一行还原 → 节点测试红; 电脑端提示写死 → 1 条红。细节见 `business/customer-lifecycle.md` 第 6 节、`business/system-admin.md` 人员管理一节。 |
| 行政(05)是否放开 statistics:view / task:view | **部分销账(2026-11-12 裁决A"给全")**: 行政已补绑 statistics 三菜单; task:view 仍待裁决(现况未绑) |
| 统计页客情/指标排行是否与激励同口径(公司级) | 待裁决;现况=G2 客户可见范围,矩阵回归钉住 |
| 提醒管理页取数并发化(6 请求 4 段串行+N+1) | **主体已实施(a4077ef1,2026-10-05)**:后端 N+1 批量化+串行段并发化、前端段内并发;残留=前端段间串行与 6 请求数,当前数据量无感知,聚合端点留作 V2(2026-10-08 更新) |
| 小程序 1.0.2 上传 | 已过时销账:当前 1.0.33(2026-11-02),上传通道正常,版本演进见 mp 后台 |
| 小程序正式发布最后一公里 | 用户在 mp 后台设体验版/提审;提审前确认合法域名含 https://www.aigicrm.com + **web-view 业务域名已配 www.aigicrm.com(2026-11-02 手机文件上传依赖)** |
| customer.adjust.days(180)确切用途 | **已核实销账(2026-11-02 用户裁决B)**:捞取后短保护期天数(捞取线=捞取日+180);原"调整日"展示字段同步改造为"捞取到期日" |
| org=1 静默兜底 | **已裁决(2026-10-04):单集团部署,维持现状**——默认落主集团即正确行为,不改 |
| 法布施 DELTA 2026-11-28 五切片(S1 录音 5 分钟/S5 复诵移除/S2 木鱼 SVG/S3 边看书边诵/S4 打开这本书)、P4 权限配置即时刻生效(2026-11-27)、权限审计批次(2026-11-30/12-01) | **已交付,随 r9 批次发布**;规则落档 manifest/business 速查表,接口见 api-list 353 个 |
| MP 2.0.1 体验版/提审/发布 | 用户人工(开发者工具 cli upload 后设体验版);提审前确认合法域名含 https://www.aigicrm.com |
| 冻结迁移注释含历史真实姓名(V2026.11.09.4 等 4 处) | **保留+登记(2026-12-01 用户拍板 D2)**——改注释破坏 Flyway 校验和,迁移链换代时一并脱敏;人员契约对 .sql 注释行放行即此裁决的执行 |
| 冒烟脚本以真实工号账号为主语(fabushi permission_phase2_smoke/role_smoke、mp_ty004_reader) | **待专用夹具账号建立后更换(2026-12-01 D3 登记)**;人员契约路径豁免中,豁免条目带复核条件 |
| sys_config 两键跨载体默认值冲突:perm.superior.see.subordinate / perm.org.leader.see.org(legacy 'true' vs 新链 'false') | **待裁决各环境现值与终值**(2026-12-01 清点发现);裁决后登记进 scripts/config-final-values.json |
| 花名册文档 sql/migration/20260807/org-data-maintenance-checklist.md(20+ 真实姓名入仓,PUBLIC 仓库) | **git rm + git 历史清除(2026-12-01 用户拍板 D1,filter-repo)**;新文档一律不入业务仓 |
| 硬编码全量清点(2026-12-01) | P0 三件随 r10 修(延期兜底 365/版本归档租户动态/转交门禁括号);双端漂移对齐(PC 录音 300s/MP 保护期 365 文案/MP demo 行业对表/trial 常量收敛);**契约上闸**:人员契约扩面(scripts/sql/迁移+P3 userId 规则)、新增配置兜底=裁决终值对账(check-config-fallback-parity+config-final-values.json) |
| 佐证文件槽去留(无书面需求出处,绑定计分公式) | 待裁;建议补记为正式需求 |
| 筛选框人员/组织选项(FILTER-OPTIONS-DELTA-20261207,2026-12-07) | **已实现,本地提交,待 push 与生产 GO(拟 r14)**,规则见 [business/visibility.md](business/visibility.md) §2、§3:①集团成员口径与登录逐人对齐——绑了岗位但岗位推不出集团的人此前被算成集团外、从所有选人下拉里消失,现已修复并有对账用例;②人员/部门筛选项按该模块的数据范围给,与该模块列表同一次解析,前端不比档位(此前客户高级筛选的负责人下拉只有"范围=全部"的账号才有选项);③部门树按数据范围给,不再按"是不是 admin 角色"收窄;④权限中心/按人配范围/组织管理员选人首屏取全;⑤转交审批人选项空白行修复。**另批待办**: 服务账号不进选人列表(需加标记字段)、小程序文件分享选人(操作菜单上限 6 项)与部门筛选带模块(需重打包)、角色编码字面量 3 处、任职口径三套合一、负责人筛选按姓名匹配(重名会混) |
| 导出明细页签裁剪 + 导出留痕(EXPORT-FIELD-SCOPE-DELTA-20261208,2026-12-08) | **已实现(六步优化方案第 0 步),本地提交,待 push 与生产 GO(拟 r15 后端)**,规则见 [business/visibility.md](business/visibility.md) §4.1:①客户导出、公海导出的明细页签跟随字段码——有 `contact:view` 才带联系人,有 `finance:view` 才带开票记录 / 回款记录 / 阶段金额(此前不看字段码,页面缺码返回空而文件里全有;生产 12-07 快照未暴露);②六个后端导出每次成功写一条操作日志(动作「导出」,只记筛选项名与各页签行数;此前导出是查询请求,操作日志不记)。不改库、不改小程序。**另批待办**: 两个激励排行导出留不了痕(前端生成文件)、手机号脱敏(用户裁决目前不打码) |
| 分页列表翻页漏行(LIST-ORDER-TIEBREAK-DELTA-20261208,BUG-20261208-002) | **已实现并提交,拟随 r15 后端发布**,规则见 [business/invariants.md](business/invariants.md) INV-13:9 个分页列表(客户列表与导出、操作日志、文件、分享给我、提醒、审批、公海捞取记录、法布施书目、法布施内容)的排序此前只按创建时间,同一秒写入的行一多,一页页翻到底会漏行、重行(真库实测 600 条同一秒:客户漏 180,另 8 个列表各漏 155~290),页面上显示的总数却是对的;现在排序都带上主键,对外仍是最新在前。不改库、不改前端。**生产现状没查**:提醒是批量生成的、创建时间相同,最可能现在就在漏,一条只读查询可确认 |
| 迁移链缺口(MIGRATION-CHAIN-GAP-DELTA-20261208) | **已实现并提交,随下一次带迁移的发布**,新增 `V2026.12.08.1`:把生产库有、迁移链里没有的 11 个索引和 2 个触发器(操作日志不可改删)补进迁移链,按迁移链新建的库从此与生产结构一致。生产库上索引一段都不动(已存在就跳过),两个触发器按原定义先删后建。**另批待裁决**: 4 个列(`biz_approval.applicant_dept_id` / `applicant_office_id`、`sys_dept.dept_level` / `dept_path`)与依赖它的索引——生产库体检 C8 剩下的部分;列组成相同的重复索引 21 个——体检 C7 |
| 集团成员查询不过滤停用/已删除账号(QUALITY-BASE-DELTA-20261208 S2-F2) | **已核对并用用例钉住,已提交**:口径定为「成员 = 归属,不看账号状态」,见 [business/visibility.md](business/visibility.md) §2;14 处调用方逐个核对,选人下拉与客户转移都已自己过滤在用账号。**待你定**: ①文件分享、联系人分享两个接口只验「同集团」,不验接收人是否在用(界面上选不到停用账号,只有直接调接口才会发生);②激励月度排行与平均已读率把停用账号也算进去;③按人筛选的筛选项里含停用账号(要不要标注或排除) |
| 统一选人接口 + 账号类型(PERSON-PICKER-DELTA-20261208,2026-12-08) | **后端已实现,本地未提交**,规则见 [business/visibility.md](business/visibility.md) §3 与 [business/system-admin.md](business/system-admin.md) §2:①`/api/common/picker/*` 三个接口(打开时的人数与部门树、候选与搜索、记「最近」)——候选集只有一种、在服务端定(当前集团成员里在用、未删除、不是服务账号,默认不含本人),不挂数据范围;带姓名 / 拼音搜索(拼音现算、不给人员表加列)、最近 / 同部门 / 我的下属页签、按编号回显(已停用、已删除的人也给姓名,标成不可再选);账号只下发给有权限看的人;记「最近」不写操作日志;②`sys_user.account_kind` 标记服务账号(监控、冒烟),只有管理员能定,服务账号不进选人(BUG-20261207-006 在接口层修掉);③编辑人员时直接上级不能是自己、不能成环。带一支迁移 `V2026.12.08.2`(加列、建「最近」表、给存量服务账号打标,都可重复执行)。**另批**: PC 选人组件与替换现有 14 处控件、小程序选人页、人员管理页面上的「服务账号」勾选框(在那之前只能靠迁移打标) |
| 法布施完善七条(FABUSHI-DELTA-20261212,2026-12-12) | **本批进行中(2026-12-13):后端部分和三处小改已实现、本地提交,未推送、未上测试服**;规则见 [business/README.md](business/README.md) 速查表与 manifest 的 fabushi 各行:①复诵、评论本人或内容管理员都能删——新增 `DELETE /api/fabushi/posts/{id}/comments/{cid}`,复诵删除的门从「仅发布权限」改成「发布权限或内容管理权限」;删别人的不填原因,审计里记是谁删的;录音进删除人的回收站;②内容列表接口加两个可选入参 `owner`(me / others)和 `order`(asc),不传和原来一样——给「我的觉醒只放自己的、认知广场只放别人的」和「再读一本前至后 / 后至前」用,**两端页面是本批后面的几笔**;③成员榜、个人统计多「诵读 / 随施 / 再读」三个天数(同人同一类一天算 1 天,只算已发布、未删除的),月度导出多三列;④系统名称支持占位符 `{生肖}`(公开配置读出来时按上海时区的当天换成当年的生肖,公历 1 月 1 日自己换)——各环境要在「基础设置」里把名称改成 `运筹{生肖}年` 才生效;⑤每日诵读删掉「选书选段」、随施拍摄 30 秒、内嵌上传页去掉文件类型限定。不改库、没有迁移。**另批待办**: 详情页的语音条和删除入口(等截图);小程序发版要人工提审 |
| 回填票路线维持 or 切"独立基准字段"(GPT 建议) | 建议维持(切换成本>收益) |
| **合同/合约模块** | **已裁决(2026-10-08 用户):不需要,不做**——系统无合同实体/接口/页面,E2E 业务链=客户→跟进→开票→回款→激励→提醒,以此为准;需求侧如出现"合同"字样均不构成待建项 |
| 两份英文 todolist 合并勾销 / PR24 csv 归档 / manifest 纳入新鲜度门禁 | 已提出方案,待令 |

## 7. 文档地图与维护规则

```
本册 REQUIREMENTS.md          需求收拢入口(背景/角色/全景/索引/未决)
├─ unified-feature-manifest.md 功能+权限清单层(唯一真源,中文)
├─ business/README.md          流程层索引+数值速查
│   └─ 11 篇领域文档            每篇含代码来源锚点
├─ function-permission-matrix.md 权限矩阵专题(英文,09-15)
├─ api/ database/ permission/   脚本自动生成(勿手改,重跑生成)
└─ system-functional-blueprint.md 历史英文总册(留档)
```

**维护规则**:功能交付若涉及数据/接口/权限/业务规则,必须同步更新 manifest 对应行与 business/ 对应篇(交付门禁);自动生成类重跑脚本;新增需求先在本册登记 feature key 与流程归属,再动代码。
