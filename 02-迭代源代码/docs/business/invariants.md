# AIGICRM 业务不变量清单(INV)

> **版本**: 2026-10-09 · **地位**: 高于一切代码/文档/裁决碎片——任何改动与本清单冲突即视为缺陷,先改清单(须事故复盘或用户裁决背书)再改代码。
> **用法**: ①写代码/改口径前过一遍 A/B 组;②评审 diff 时对照 C 组纪律;③每条不变量标注验证方式,自动钉随门禁跑。
> **变更流程**: 新增/修订须有事故复盘或用户裁决背书,同步补验证钉;删除须用户明示裁决。
> **来源**: 2026-10-09 三案复盘(公海死循环/显示已归档无效/停用断头路)+历史裁决沉淀。

---

## A. 业务数据不变量(违者=数据错乱/用户资产受损)

### INV-01 保护期承诺不可被缩短 ⭐
**表述**: 到期日基准日 = **MAX(最近开票日, 注册日)** + 保护天数 + 累计已批延期。捞取/延期给出的保护期承诺(捞取日+360)**不可被任何后续重算**(延期审批/开票增删改)缩短到过去;新开票晚于注册日照常刷新保护期,老票/补录旧票永远不得把基准拉到建客/最近捞取日之前。
**来源**: 2026-10-09 公海死循环(生产 302/303,legacy 老票把基准拖回 2015/2024,三轮"捞取→延期→凌晨任务踢海")。
**验证**: `CustomerServiceTest.recalc_legacyInvoiceBeforeRegister_keepsExpireAnchoredToRegister` + `ApprovalServiceTest.approve_extend_legacyInvoiceKeepsExpireAnchoredToRegister`(COALESCE 写法即刻红);文档锚点 finance.md §3。

### INV-02 客户三态与终态保护
**表述**: 客户名下(normal/sea)/公海/已删除三态;删除是**终态必须可追溯**(快照留痕)。有业务痕迹(开票/回款/在途审批,**含已作废**)一律拒删,停止跟进走归档。
**来源**: 议题五.3 裁决(2026-09-19)+PR-18。
**验证**: `delete_withInvoices_rejected`(含归档指引断言)/`delete_rejectsWhenActiveApprovalsExist`。

### INV-03 开票日纯推导
**表述**: `last_invoice_date = MAX(全部非作废开票的 invoice_date)`,任何角色(含 admin)不得经客户编辑直改;纠错一律走补录/作废,全程留痕。
**来源**: 2026-09-24 裁决(替换"总监/行政可改"双轨)。
**验证**: `update_rejectsManualLastInvoiceDateChange_evenForAdmin`/作废回算测试。

### INV-04 作废不产生效力但留痕
**表述**: voided 记录不计入统计/保护期/排行/累计金额,但行与原因保留可查,不物理抹除。
**来源**: PR-18 口径。
**验证**: 台账状态机测试群(FinanceTab.spec + 后端 void 系列)。

### INV-05 死提醒零容忍
**表述**: 客户进入终态或转移(删除/入海/捞取/归档/分享撤销)时,其关联 **pending** 提醒必须同批清理——悬挂提醒=列表整列「—」的死数据。processed 历史留痕不动。
**来源**: V2026.09.23.8(expiring 类)+2026-10-09 扩展(分享类)+2026-10-12 全量口径(四路径清全部类型,体检 P1)。
**验证**: `CustomerServiceTest` 死提醒清理钉(delete 双清理/归档全类型/单移除/入海口)+`CustomerStageAmountTest` 治愈回收钉+V2026.10.12.1 存量清偿。

### INV-06 租户 fail-closed
**表述**: 非 admin 用户无集团归属时全部租户表查询**恒空集**(tenant_id=NULL 恒假),不得静默放行或回退默认集团。
**来源**: 租户体系根修(fca0cf78)。
**验证**: 租户矩阵/架构钉。

### INV-07 迁移禁硬编码 id
**表述**: 迁移 SQL 按码/条件定位,零硬编码 id;幂等可重放。
**来源**: 2026-09-23 迁移错删事故(V2026.09.23.1 根修)。
**验证**: 迁移契约脚本群 + MIG 检查。

### INV-08 私人空间只属于本人 ⭐
**表述**: 私人空间(`file_scope=private`,含私人夹内的文件与私人夹本身)只有**上传者本人**(文件)与**夹主**(夹及其中文件)可见可管。admin、上级链、组织档位、权限中心配的授权(旧表 `biz_folder_type_default` 与统一授权引擎 `biz_file_grant`)在私人空间上一律不参与;私人列表不得并入下属集;权限中心不接受私人空间授权。唯一对外通路=上传者本人主动分享(`biz_file_share`:被分享者可看可下,不可删)。
**来源**: 用户裁决 2026-11-27(PERMISSION-DECISIONS-20261127 §2:private 个人空间仅个人、admin 不看他人 private、上级链不可读),取代 2026-11-14 拍板 A「本人∪上级链∪例外授权」;对齐台账 DEC-020、审计 AIGICRM-BCS-20261201-001。
**验证**: `FolderPrivateScopeTest`(8 例)+`FileServicePermissionTest` 私人列表 SQL/下载用例+`FolderTypeDefaultServiceTest`/`FileGrantServiceTest` 拒绝私人授权用例;契约 `scripts/check-private-space-ownership.py`(带负例自证,随门禁跑);测试服 `verify-file-perm-config-e2e.mjs`。

### INV-09 可见范围只来自显式档位
**表述**: 「仅本人」就是当前个人。客户可见范围**只**由数据范围档位决定,不得被任何隐式通道放大:「新客户默认共享规则」(`customer.auto_share`)已下线,组织管理员通道(`sys_org_admin`)不放大数据范围(2026-12-15 起它只管部门,连「谁能管用户」也改由权限码 + 「用户管理」档位决定,见 [system-admin.md](system-admin.md) §1)。无登录态或范围为空时 fail-closed(返回空,不是全部)。
**来源**: 用户裁决 2026-12-06(PERM-SCOPE-DELTA-20261206:共享规则下线、组织管理员通道只留管人)与 2026-11-27「仅本人=严格本人」。
**验证**: `CustomerServiceTest.customerList_selfScopeWithSubordinates_staysSelfOnly`/`customerList_emptyScope_failsClosed`/`countByScopeFor_usesSameChainAsList`;`UserDetailsServiceImplTest.orgAdmin_keepsDataScopeAndStillGetsManagedOrgs`;测试服 `verify-perm-scope-delta.sh`/`verify-perm-matrix.sh`。

### INV-13 分页列表的排序键必须唯一
**表述**: 任何分页列表的 `ORDER BY` 最后一列都必须是唯一的(例如主键)。只按创建时间排序不行——它只精确到秒,同一秒写入的行一多,数据库对并列行给出的先后会随页码变:一页页翻到底会漏行、重行,页面上显示的总数却是对的,用户看不出来。对外可见的顺序不变(仍是最新创建的在前),只是同一秒内由「不确定」变成「编号大的在前」。
**来源**: BUG-20261208-002(2026-12-08 六步优化方案第 2 步的真库用例抓出):客户列表 600 个同一秒创建的客户,每页 15 条翻到底只看到 420 个;另外 8 个分页列表(操作日志、文件、分享给我、提醒、审批、公海捞取记录、法布施书目、法布施内容)同批复现并修复(LIST-ORDER-TIEBREAK-DELTA-20261208)。并列得少不触发,所以只测几条数据发现不了。
**验证**: `StabilityInvariantTest.orderByCreatedAt_isFollowedByPrimaryKeyTieBreaker`(源码钉:按创建时间倒序后没有紧跟主键兜底就红,随 `gate.sh` [1] 跑,不需要 Docker);翻页到底漏不漏行的行为在真库上钉——`PagedListsStableOrderIT`(8 个列表各 600 条同一秒的数据,按电脑端与小程序各自的页长通过真实接口翻到底,去重计数 = 总数)与 `CustomerListExportParityIT.pagingShowsEveryCustomerCreatedInTheSameSecond`(每页 15 / 50 / 2 条),这两支只在 `mvn verify -Pit` 里跑。新增分页列表照此补一条。不分页的「取最近 N 条」不受此限(不会漏行),要进源码钉的放行清单须注明。

### INV-14 文件类型默认授权:一个动作项至多一行,等于同组旧行动作的并集
**表述**: 「文件权限」页上同一个主体(角色或人员)、同一个空间类型(或同一个定向夹)、同一个数据范围档位下的「文件动作」「文件夹动作」两行, 在文件引擎的新表 `biz_file_grant` 里必须收敛成**每个动作项至多一行**, 有哪几个动作项 = 这两行(以及同组的其它旧行)动作的并集。文件行的改名 / 替换和文件夹行的改名是同一个动作项 `edit`; 文件删除和文件夹删除是同一个动作项 `delete`。保存、续期、删除任何一行之后都不能留下重复的、缺失的、停在旧范围上的行; 同一主体的两个并行保存不能有一个因此失败。
**来源**: BUG-20261218-001(2026-12-18 生产 r18 上管理员保存 11 次报「数据访问异常」): 双写按「旧行编号 + 动作」认行, 共用的动作挂在另一行名下时后保存的那行去插入, 撞唯一键 `uk_file_grant_scope`; 删其中一行时会把另一行还要的动作一起删掉。存量迁移 `V2026.11.18.2` 本来就是按并集合并的, 双写没有同口径处理(FILE-TYPE-DEFAULT-DUAL-WRITE-FIX-DELTA-20261218)。
**验证**: `FileTypeDefaultDualWriteIT`(真库 + 唯一键 + 真登录调接口: 两组动作都带改名 / 删除、两请求并行、迁移存量原样再保存、单边取消、删一行、改范围、到期规则、定向到夹按人员授权; 没修的代码上前三条红)与 `LegacyFileGrantSyncServiceTest`(同组合并 / 按键找 / 改挂 / 到期规则, 用替身的单测, 随 `gate.sh` [1] 跑, 不需要 Docker)。

## B. 交互与文案不变量(违者=用户无路可走)

### INV-10 指引可达性 ⭐
**表述**: 拒绝性提示(报错/拦截)里指引用户去用的功能,**必须真实存在且在该端可达**;跨端指引(小程序说"请在电脑端X")须验证 PC 端确有该入口。
**来源**: 2026-10-09"停用"断头路(文案指向不存在的功能)+MP 无归档入口双断头。
**验证**: `scripts/check-invariants-contract.sh`(自动扫描后端指引文案与跨端指引,随门禁跑)。

### INV-11 术语单一出处
**表述**: 同一功能全系统一个名字(归档≠停用之训)。改功能名必须全链检索旧词:代码+文档+契约脚本+报错文案,一处不净即漂移。
**来源**: 2026-09-19/20 两次裁决用词漂移 + 2026-10-09 契约"财务摘要→开票回款"重钉。
**验证**: 契约脚本群(改名批必须同步重钉,git 归因后改)。

### INV-12 指标口径三处一致
**表述**: 同一指标(如「已超期」)在工作台/统计页/列表钻取与统计卡**同判据同数字**;两页数字不一致=缺陷。
**来源**: 2026-10-09 用户裁决(统一不含公海,实测 0=0=0)。
**验证**: `countExpiredByScope_dateCriteria_excludesSeaArchived` + `page_statusExpired_translatesToDateCriteria`。

### INV-15 小程序入口可达
**表述**: 小程序里每个入口(卡片 / 菜单 / 按钮 / 底部 tab)点了都必须到达一个已登记的页面, 或执行一段真实存在的处理函数。写死的页面地址必须在 `app.json` 里登记, tabBar 页只能 `switchTab`、其余页面不能; 按键查表的入口(应用中心)每张卡片的键必须在路由表里, 和它并行维护的图标表 / 副标题表 / 分组清单也要有这张卡片; 自定义 tabBar 的地址清单必须和 `app.json` 一致; wxml 绑定的处理函数必须存在, 它读的界面参数必须有地方传; 页面里 `this.xxx()` 的 `xxx` 必须是页面方法或挂上去的属性, 不能是文件里的普通函数; 解构引入的名字, 模块必须导出。
**来源**: BUG-20261218-002(「应用 → 法布施」卡片 2026-11-15 加进来时路由表就没补, 点了没反应, 线上 2.0.0 与 2.0.2-rc4 都有; 同一页的图标表缺「激励统计」)、BUG-20261218-003(激励上传页 `onShow` 调 `this.currentUserId()`, 一调就抛 `TypeError`, 「手机文件」回来后不挂载, 2026-11-04 起)。两个都是「代码看起来在、点了没反应」: 原有的导航契约只认写死的地址、只扫 `pages/`, 按键查表和页面方法这两种写法它看不见。
**验证**: `scripts/check-mp-entry-contract.mjs`(七条规则, 随 `dev-verify.sh contracts` 跑; 契约自身的行为测试 `scripts/test-check-mp-entry-contract.mjs` 同链)+ 行为测试 `scripts/test-miniprogram-app-center.js`(每张卡片点了恰好跳转一次、目标页已登记、tab 页走 `switchTab`、图标表 / 副标题表覆盖全部卡片)、`scripts/test-miniprogram-incentive-upload-handback.js`(页面 `onShow` 的回挂)。

## C. 变更纪律不变量(违者=回归事故)

### INV-20 批量替换审例外
**表述**: 机械批量改动(口径统一/重命名/依赖升级/正则替换)**必须逐处 diff 审语义例外**——"统一"恰恰最容易杀死刻意的特例(B5 批 31 处误伤 include_archived 之训)。
**验证**: 人工——批量 PR 必须附逐处清单;评审对照。

### INV-21 边界数据双向验证
**表述**: 公式/口径变更必须用**边界数据正反验证**(最老开票日 × 最新捞取日;空值;0),只验中位数据=没验。
**来源**: 10-08 对齐批只验"两路径同值"未验"老票受害者"。
**验证**: 人工——公式类提交必含边界用例钉。

### INV-22 语义级断言
**表述**: 测试钉"语义正确"而非"规则发生"——断言必须**能区分实现写法**(ne vs notIn/参数含 X 不等于不排除 X);改默认值/公式/口径类提交必含契约钉,防止假绿灯。
**来源**: 三案假绿灯共性(断言过弱,回归后照样绿)。
**验证**: 人工——评审时问"这个断言换个错误写法还会红吗"。

### INV-23 干净态出包
**表述**: 体验版上传/生产部署**必须从干净提交态**进行(或与部署物 md5 对账);工作区中途态禁止出包。
**来源**: 2026-10-09 MP 骨架卡死(上传带了冲刺中途态)+2026-10-06 生产陈旧 jar 事故。
**验证**: 部署脚本 md5 门禁(已有)+人工上传纪律。

---

## 附: 验证方式汇总

| 类型 | 载体 | 触发 |
|---|---|---|
| 自动钉 | 后端/前端测试类 | gate.sh [1][2] |
| 真库集成测试 | `src/test/java/com/aigicrm/it/`(INV-13 的翻页行为、INV-14 的授权同步、迁移链建出来的库的结构、操作日志只增) | `mvn verify -Pit`(本机 `bash scripts/it/run-it.sh`)/ CI `integration-tests` |
| 契约脚本 | scripts/check-invariants-contract.sh、scripts/check-private-space-ownership.py(INV-08)等 | gate.sh [5] |
| 人工清单 | INV-20/21/22/23 | 评审 checklist(本文件 C 组) |
