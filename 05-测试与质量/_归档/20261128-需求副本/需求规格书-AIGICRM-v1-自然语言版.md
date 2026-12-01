# AIGICRM 需求规格书（自然语言版）

> 日期：2026-11-28 ｜ 状态：Draft（静态还原，运行态未验）｜ Owner：dongjun
> 写法：每条需求先用自然语言说清“谁、在什么条件下、做什么、系统怎么反应、数据落到哪、出错怎么办”，再附一张逐条核对表和验收要点。
> 依据：`docs/REQUIREMENTS.md`、`docs/business/*.md`、`REQUIREMENT-DELTA-20261122.md`、56 个行为场景、351/352 个接口、783 个字段、42 条裁决。
> 边界：本文件不替代结构化规格书和台账；0 条 ALIGNED，L4 运行态 BLOCKED。

---

## 0. 这份文档怎么读

这份文档不是字段清单，而是按场景逐条讲清楚需求。每一条都尽量回答七个问题：这个场景属于哪个模块、谁在操作、触发前要满足什么、系统按什么顺序处理、数据写到哪里、出错和越权怎么处理、代码和证据在哪里。

每条需求后面有一张“逐条核对”表。它把来源条款、行为场景、功能点、接口、表、代码锚点和裁决逐项列出来，最后给一个结论。结论只有三种：静态一致、静态部分（有缺口）、条款缺口。无论哪一种，只要没有 L4 运行态证据，就不能写成 ALIGNED。

文档里会反复出现“未定位”“索引缺口”“BLOCKED”。这不是偷懒的占位，而是当前证据的真实状态：实体字段的 Feature Key 覆盖不全，部分场景无法从字段索引反查到表；测试环境不可达，运行态无法验收。把这些缺口显式写出来，比用“基本一致”抹平更可靠。

## 1. 系统与角色

AIGICRM 是一套客户资源管理系统，覆盖 PC Web 和微信小程序。两端共用同一套后端、账号、权限和数据，只允许界面布局不同。系统的主线是：身份与进入、权限与范围加载、客户获客与建档、客户经营、保护期与到期提醒、公海释放、捞取与审批、转移分享再分配、统计排行、权限变更与审计。

角色不是硬编码的。系统把“功能码、数据范围、对象/行级授权、字段级权限、租户边界”分开判断：功能码决定能不能做这个动作，数据范围决定能看到哪些数据，对象授权决定这一条记录能不能动，字段级权限决定某个字段能不能看或改，租户边界要求无集团归属的数据不可见。admin 的数据范围最广，但动作仍然需要真实功能码。

数据范围有七档业务口径：总部、大区、办事处、部门、本部门及以下、直接下级、个人；代码里对应 all、region、office、dept、team、self、custom 等技术档。七档与代码的映射仍有开放问题（DEC-015），所以本文件只写“按模块范围”，不把未裁决的映射当成事实。

权限的最终边界在后端。前端隐藏按钮只是体验，后端必须再校验一次。DENY 优先于允许；多角色默认取并集；文件模块还要过“全局码 + 对象/夹 ACL”双门，private 空间只允许上传者本人。

## 2. 业务链

从全局看，系统有十条主链和四条支线。主链从登录开始，经过权限加载、客户建档、客户经营、保护期、公海、审批、转移分享、统计，最后回到权限变更与审计。支线分别是文件、四项激励、法布施和回收站/数据治理。每条支线都不是孤立的：文件被客户和激励引用，激励影响统计和排行，法布施的附件也走文件模块，删除动作最终落到回收站和审计。

模块之间最关键的几条交接是：客户到期或释放会进入公海；公海捞取要提交审批；审批通过后又回写客户归属、捞取日期和 180 天保护期；客户和激励的附件走文件双门；权限变更通过缓存 epoch、WebSocket 和 1 秒轮询影响所有已打开页面。这些交接点就是差异最容易出现的地方，后面的逐条需求会反复引用。

## 3. 逐条需求（56 条）

### 3.1 认证与账号

认证模块回答的是“谁进来了、进来后能做什么”。它把登录、找回密码、当前用户与登出串成一条会话链，所有后续模块的权限判断都以这里的身份和权限快照为起点。

#### REQ-AUTH-001 登录

REQ-AUTH-001 对应认证与账号的“登录”场景。所有员工会输入账号+口令，点登录。它服务于“账号与权限体系：同一账号、同一权限，PC/MP 一致”。

触发之前，前置条件必须成立：公开；失败限流（用户名+IP 5次、IP 20次/15分钟）。这条需求相关的功能码是 公开；数据范围按 当前账号；公开端点只做凭据与限流；对象授权按账号/JWT（jti）。

系统收到请求后，依次完成：先校验凭据；接着检查账号状态；然后解析岗位/组织/集团；再签发含 jti、当前集团的 JWT；最后返回用户/权限/permEpoch。完成后，成功：跳首页/工作台；失败：中性“账号或密码错误”；账号停用/改密后旧 token 失效。

数据上，涉及表按人工核对是 4 张：sys_user、sys_role、sys_perm_grant、sys_perm_epoch。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，权限的permEpoch从N到N+1。消息方面，登录审计；无业务通知。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。客户端权限刷新≤1秒 BLOCKED；找回密码枚举 DEC-039。

代码入口是 AuthController.java:/login；AuthService.login；JwtAuthFilter；SecurityConfig。按当前映射，这条场景对应 4 个接口，例如 POST /api/auth/login、GET /api/auth/info、GET /api/auth/perm-epoch。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-security-auth-S03、REQ-AIGICRM-security-auth-S01、REQ-AIGICRM-security-auth-S04；场景是 AUTH-01；功能点是 auth.login、auth.currentUser；接口 4 条；涉及表 4 张；代码锚点 8 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-security-auth-S03（3. 密码策略）；REQ-AIGICRM-security-auth-S01（1. 登录与限流）；REQ-AIGICRM-security-auth-S04（4. 端点暴露面(与探活)） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S01 | 功能全景/流程索引，仅作背景 |
| 行为场景 | AUTH-01（登录） | 行为剧本工作簿 场景总表 |
| 功能点 | auth.login、auth.currentUser | scene_features.yaml（人工核对） |
| 直接接口 | 4 条：/api/auth/login、/api/auth/info、/api/auth/perm-epoch | 原子级探测 接口动作 |
| 涉及表 | 4 张：sys_user、sys_role、sys_perm_grant | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | sys_user、sys_role、sys_perm_grant、sys_perm_epoch | 数据表列（按模块）/人工映射 |
| 代码锚点 | 8 个：aigicrm-backend/src/main/java/com/aigicrm/module/auth/controller/AuthController.java、aigicrm-backend/src/main/java/com/aigicrm/module/auth/service/AuthService.java | feat.yaml anchors |
| 权限码 | 公开 | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-039 找回密码账号枚举口径 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-016 权限变化时限 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“公开；失败限流（用户名+IP 5次、IP 20次/15分钟）”的前提下，当用户输入账号+口令，点登录时，系统应当成功：跳首页/工作台；失败：中性“账号或密码错误”；账号停用/改密后旧 token 失效。
- 登录/找回密码是公开端点，不做登录态功能码校验；但仍受失败限流、账号状态和 token 失效约束。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“客户端权限刷新≤1秒 BLOCKED；找回密码枚举 DEC-039”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-AUTH-002 找回密码

REQ-AUTH-002 对应认证与账号的“找回密码”场景。忘记密码的员工会输入用户名→获取验证码→重置密码。它服务于“账号与权限体系：同一账号、同一权限，PC/MP 一致”。

触发之前，前置条件必须成立：公开；lookup/send-code/reset 三段限流；手机号/邮箱二选一（邮箱发送被拒）。这条需求相关的功能码是 公开；数据范围按 当前账号；公开端点只做凭据与限流；对象授权按账号/JWT（jti）。

系统收到请求后，依次完成：先lookup 返回是否有手机/邮箱及掩码；接着send-code 5分钟/5次；然后reset 校验验证码；再写 pwd_changed_at；最后撤销旧会话。完成后，成功：提示重置成功并回登录；不存在/停用账号中性返回；验证码错误/过期 400。

数据上，涉及表按人工核对是 2 张：sys_user、sys_token_blacklist。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，用户的sys_user.pwd_changed_at从旧值到新值。消息方面，重置成功审计；旧 token 失效。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。lookup 可枚举账号绑定状态（DEC-039）；密码手册 6-30 vs 代码 8-30（DEC-040）。

代码入口是 AuthController.java:/forgot-password/*；AuthService.lookupUser/sendResetCode/resetPassword；PasswordPolicy。按当前映射，这条场景对应 3 个接口，例如 POST /api/auth/forgot-password/lookup、POST /api/auth/forgot-password/send-code、POST /api/auth/forgot-password/reset。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-security-auth-S02；场景是 AUTH-02；功能点是 auth.passwordRecovery；接口 3 条；涉及表 2 张；代码锚点 5 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-security-auth-S02（2. JWT 与会话） | links.yaml：REQ ↔ FEAT |
| 总览条款 | — | 功能全景/流程索引，仅作背景 |
| 行为场景 | AUTH-02（找回密码） | 行为剧本工作簿 场景总表 |
| 功能点 | auth.passwordRecovery | scene_features.yaml（人工核对） |
| 直接接口 | 3 条：/api/auth/forgot-password/lookup、/api/auth/forgot-password/send-code、/api/auth/forgot-password/reset | 原子级探测 接口动作 |
| 涉及表 | 2 张：sys_user、sys_token_blacklist | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | sys_user、sys_token_blacklist | 数据表列（按模块）/人工映射 |
| 代码锚点 | 5 个：aigicrm-backend/src/main/java/com/aigicrm/module/auth/controller/AuthController.java、aigicrm-backend/src/main/java/com/aigicrm/module/auth/service/AuthService.java | feat.yaml anchors |
| 权限码 | 公开 | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-039 找回密码账号枚举口径、DEC-AIGICRM-040 找回密码密码规则手册过期 | 场景缺口文本 |
| 相关裁决（背景） | 无 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“公开；lookup/send-code/reset 三段限流；手机号/邮箱二选一（邮箱发送被拒）”的前提下，当用户输入用户名→获取验证码→重置密码时，系统应当成功：提示重置成功并回登录；不存在/停用账号中性返回；验证码错误/过期 400。
- 登录/找回密码是公开端点，不做登录态功能码校验；但仍受失败限流、账号状态和 token 失效约束。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“lookup 可枚举账号绑定状态（DEC-039）；密码手册 6-30 vs 代码 8-30（DEC-040）”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-AUTH-003 个人中心

REQ-AUTH-003 对应认证与账号的“个人中心”场景。登录用户会查看个人资料→改本人密码→查看数据范围→登出。它服务于“账号与权限体系：同一账号、同一权限，PC/MP 一致”。

触发之前，前置条件必须成立：登录即可；改密需旧密码；登出按 jti 撤销。这条需求相关的功能码是 登录即可；数据范围按 当前账号；公开端点只做凭据与限流；对象授权按账号/JWT（jti）。

系统收到请求后，依次完成：先当前用户信息含菜单/权限/数据范围/集团/permEpoch；接着改密写 pwd_changed_at 并撤销旧会话；最后登出拉黑 jti。完成后，成功：改密后强制重新登录；登出回登录页；无权限 401。

数据上，涉及表按人工核对是 4 张：sys_user、sys_perm_grant、sys_user_role、sys_token_blacklist。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，权限的permEpoch从N到N+1；用户的sys_user.pwd_changed_at从旧值到新值。消息方面，改密/登出审计；无业务通知。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。无。

代码入口是 AuthController.java:/info,/logout,/change-password；AuthService；PC store/user.js。按当前映射，这条场景对应 3 个接口，例如 GET /api/auth/info、POST /api/auth/logout、POST /api/system/users/change-password。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-security-auth-S02、REQ-AIGICRM-security-auth-S03、REQ-AIGICRM-security-auth-S04；场景是 AUTH-03；功能点是 auth.profile、auth.currentUser；接口 3 条；涉及表 4 张；代码锚点 8 个。静态一致（L2）；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-security-auth-S02（2. JWT 与会话）；REQ-AIGICRM-security-auth-S03（3. 密码策略）；REQ-AIGICRM-security-auth-S04（4. 端点暴露面(与探活)） | links.yaml：REQ ↔ FEAT |
| 总览条款 | — | 功能全景/流程索引，仅作背景 |
| 行为场景 | AUTH-03（个人中心） | 行为剧本工作簿 场景总表 |
| 功能点 | auth.profile、auth.currentUser | scene_features.yaml（人工核对） |
| 直接接口 | 3 条：/api/auth/info、/api/auth/logout、/api/system/users/change-password | 原子级探测 接口动作 |
| 涉及表 | 4 张：sys_user、sys_perm_grant、sys_user_role | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | sys_user、sys_perm_grant、sys_user_role、sys_token_blacklist | 数据表列（按模块）/人工映射 |
| 代码锚点 | 8 个：aigicrm-backend/src/main/java/com/aigicrm/module/auth/controller/AuthController.java、aigicrm-backend/src/main/java/com/aigicrm/module/auth/service/AuthService.java | feat.yaml anchors |
| 权限码 | 登录即可 | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-040 找回密码密码规则手册过期、DEC-AIGICRM-016 权限变化时限 | decisions.yaml affected |
| 核对结论 | 静态一致（L2）；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“登录即可；改密需旧密码；登出按 jti 撤销”的前提下，当用户查看个人资料→改本人密码→查看数据范围→登出时，系统应当成功：改密后强制重新登录；登出回登录页；无权限 401。
- 如果用户没有 登录即可 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“无”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

### 3.2 工作台

工作台是经营入口的一屏聚合，本身不拥有业务数据；它把客户、任务、审批、提醒的计数和快捷入口按当前用户的权限与范围拼在一起。

#### REQ-DASH-001 工作台

REQ-DASH-001 对应工作台的“工作台”场景。登录用户会打开工作台。它服务于“工作台是经营入口：客户/提醒/任务/审批/统计一屏”。

触发之前，前置条件必须成立：statistics:view（PC）；MP 另需 task:view/reminder:view 加载对应卡片。这条需求相关的功能码是 approval:view、customer:view、reminder:view、statistics:view、task:view；数据范围按 登录人的权限 + 7 档范围；对象授权按聚合视图（按模块）。

系统收到请求后，依次完成：先按当前用户数据范围聚合客户/保护期/到期/任务/提醒/待审批；最后PC 有团队动态/待审批面板，MP 有个人统计/待办/临期。完成后，返回统计卡、快捷入口、待办/待审批计数；无权限的卡片不显示。

数据上，涉及表按人工核对是 4 张：biz_customer、biz_task、biz_approval、biz_reminder。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，审批待办计数；提醒角标；无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。PC/MP 面板差异需产品确认（DEC-038）。

代码入口是 StatisticsQueryService；dashboard/index.vue；home/index.js；ReminderController；TaskController。按当前映射，这条场景对应 5 个接口，例如 GET /api/approval/statistics、GET /api/customer/statistics、GET /api/reminder/pending-count。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-task-S04、REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S01、REQ-AIGICRM-invariants-S12；场景是 DASH-01；功能点是 dashboard.view；接口 5 条；涉及表 4 张；代码锚点 7 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-task-S04（4. 工作台联动）；REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S01（〇、Q 裁决记录（2026-11-22/23 用户逐项拍板））；REQ-AIGICRM-invariants-S12（INV-12 指标口径三处一致） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S06 | 功能全景/流程索引，仅作背景 |
| 行为场景 | DASH-01（工作台） | 行为剧本工作簿 场景总表 |
| 功能点 | dashboard.view | scene_features.yaml（人工核对） |
| 直接接口 | 5 条：/api/approval/statistics、/api/customer/statistics、/api/reminder/pending-count | 原子级探测 接口动作 |
| 涉及表 | 4 张：biz_customer、biz_task、biz_approval | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_customer、biz_task、biz_approval、biz_reminder | 数据表列（按模块）/人工映射 |
| 代码锚点 | 7 个：aigicrm-ui/src/views/dashboard/index.vue、aigicrm-backend/src/main/java/com/aigicrm/module/statistics/controller/StatisticsController.java | feat.yaml anchors |
| 权限码 | approval:view、customer:view、reminder:view、statistics:view、task:view | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-038 工作台跨端范围与权限诊断覆盖 | 场景缺口文本 |
| 相关裁决（背景） | 无 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“statistics:view（PC）；MP 另需 task:view/reminder:view 加载对应卡片”的前提下，当用户打开工作台时，系统应当返回统计卡、快捷入口、待办/待审批计数；无权限的卡片不显示。
- 如果用户没有 approval:view、customer:view、reminder:view、statistics:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“PC/MP 面板差异需产品确认（DEC-038）”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

### 3.3 客户管理

客户模块是 AIGICRM 的主线：获客、建档、经营、保护期、公海再分配都在这里闭环。它的每条需求几乎都会牵动提醒、审批、公海和统计。

#### REQ-CUST-001 客户列表

REQ-CUST-001 对应客户管理的“客户列表”场景。销售员/总监/行政/admin会打开列表，输入关键词/行业/部门/状态/保护期筛选，点查询/导出。它服务于“客户资源公司化：负责人制+保护期+公海回收”。

触发之前，前置条件必须成立：customer:view；数据范围（7档）+集团租户；导出另需 customer:export。这条需求相关的功能码是 customer:view、customer:export；数据范围按 7 档 + 集团边界 + 负责人/分享/公海对象授权；对象授权按负责人/分享关系/公海池行。

系统收到请求后，依次完成：先服务端分页+筛选；接着统计卡/列表/导出同口径；然后范围在 SQL 层应用；最后导出>5万行截断只记日志。完成后，返回分页列表、统计卡、行按钮权限；导出 Excel；越权返回空/403。

数据上，涉及表按人工核对是 2 张：biz_customer、biz_customer_share。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，客户的biz_customer.status从normal到warning；客户的biz_customer.status从warning到expired。消息方面，无。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。导出 5万行静默截断（DEC-035）；范围/按钮一致性。

代码入口是 CustomerController.java:/list,/export；CustomerService；CustomerQueryService；customer/list.vue。按当前映射，这条场景对应 5 个接口，例如 GET /api/customer/list、GET /api/customer/list/counts-by-filter、GET /api/customer/list/counts。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-customer-lifecycle-S02、REQ-AIGICRM-invariants-S04、REQ-AIGICRM-reminder-S07；场景是 CUST-01；功能点是 customer.list、customer.filter、customer.export；接口 5 条；涉及表 2 张；代码锚点 11 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-customer-lifecycle-S02（1. 状态机）；REQ-AIGICRM-invariants-S04（INV-03 开票日纯推导）；REQ-AIGICRM-reminder-S07（7. 提醒管理页取数结构(2026-10-08 更新:主体优化已实施)） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S01；REQ-AIGICRM-requirements-S03 | 功能全景/流程索引，仅作背景 |
| 行为场景 | CUST-01（客户列表） | 行为剧本工作簿 场景总表 |
| 功能点 | customer.list、customer.filter、customer.export | scene_features.yaml（人工核对） |
| 直接接口 | 5 条：/api/customer/list、/api/customer/list/counts-by-filter、/api/customer/list/counts | 原子级探测 接口动作 |
| 涉及表 | 2 张：biz_customer、biz_customer_share | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_customer、biz_customer_indicator、biz_customer_log、biz_customer_share | 数据表列（按模块）/人工映射 |
| 代码锚点 | 11 个：aigicrm-backend/src/main/java/com/aigicrm/module/customer/controller/CustomerController.java、aigicrm-ui/src/views/customer/AdvFilterDialog.vue | feat.yaml anchors |
| 权限码 | customer:view、customer:export | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-035 客户导出结果上限 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-014 客户状态建模、DEC-AIGICRM-015 七档业务范围与代码映射 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“customer:view；数据范围（7档）+集团租户；导出另需 customer:export”的前提下，当用户打开列表，输入关键词/行业/部门/状态/保护期筛选，点查询/导出时，系统应当返回分页列表、统计卡、行按钮权限；导出 Excel；越权返回空/403。
- 如果用户没有 customer:view、customer:export 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“导出 5万行静默截断（DEC-035）；范围/按钮一致性”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-CUST-002 新增客户

REQ-CUST-002 对应客户管理的“新增客户”场景。销售员/总监/行政/admin（持 customer:add）会点“+ 新客户”→填客户全称/开发类型/行业/负责人/区域/联系人→提交。它服务于“客户资源公司化：负责人制+保护期+公海回收”。

触发之前，前置条件必须成立：customer:add；负责人/部门在可管理范围；集团边界；注册日字段码 customer:date:edit。这条需求相关的功能码是 customer:add、customer:view、customer:date:edit；数据范围按 7 档 + 集团边界 + 负责人/分享/公海对象授权；对象授权按负责人/分享关系/公海池行。

系统收到请求后，依次完成：先名称非空；接着归一化查重；然后生成客户编码；再负责人部门同步；随后注册日空则当天；随后保护期 365/180；随后status normal/protection active；最后写 created 事件+审计。完成后，成功 Result.ok(id)，回列表/详情；重名/缺名 400；无权限 403。

数据上，涉及表按人工核对是 3 张：biz_customer、biz_customer_event、biz_contact。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，无审批/无通知；导入时缺注册日按行 warning。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。导入模板少第四类型/最近开票日清空/超限部分提交（DEC-032/033）。

代码入口是 CustomerController.java:175 create；CustomerService.create；CustomerWriteService；BizCustomer/BizCustomerEvent。按当前映射，这条场景对应 3 个接口，例如 POST /api/customer/add、POST /api/customer/full、GET /api/customer/check-name。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-customer-lifecycle-S03、REQ-AIGICRM-customer-lifecycle-S04、REQ-AIGICRM-invariants-S02；场景是 CUST-02；功能点是 customer.add、customer.contact、customer.fieldPermission；接口 3 条；涉及表 3 张；代码锚点 16 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-customer-lifecycle-S03（2. 创建与归属）；REQ-AIGICRM-customer-lifecycle-S04（3. 保护期与到期日(唯一公式)）；REQ-AIGICRM-invariants-S02（INV-01 保护期承诺不可被缩短 ⭐） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03 | 功能全景/流程索引，仅作背景 |
| 行为场景 | CUST-02（新增客户） | 行为剧本工作簿 场景总表 |
| 功能点 | customer.add、customer.contact、customer.fieldPermission | scene_features.yaml（人工核对） |
| 直接接口 | 3 条：/api/customer/add、/api/customer/full、/api/customer/check-name | 原子级探测 接口动作 |
| 涉及表 | 3 张：biz_customer、biz_customer_event、biz_contact | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_customer、biz_customer_indicator、biz_customer_log、biz_customer_share | 数据表列（按模块）/人工映射 |
| 代码锚点 | 16 个：aigicrm-ui/src/views/customer/add.vue、aigicrm-ui/src/views/customer/BasicSection.vue | feat.yaml anchors |
| 权限码 | customer:add、customer:view、customer:date:edit | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-032 导入模板与客户主档规则不一致、DEC-AIGICRM-033 客户/公海导入超限后的部分提交 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-011 客户新增表单、DEC-AIGICRM-012 客户别名/集团名语义 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“customer:add；负责人/部门在可管理范围；集团边界；注册日字段码 customer:date:edit”的前提下，当用户点“+ 新客户”→填客户全称/开发类型/行业/负责人/区域/联系人→提交时，系统应当成功 Result.ok(id)，回列表/详情；重名/缺名 400；无权限 403。
- 如果用户没有 customer:add、customer:view、customer:date:edit 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“导入模板少第四类型/最近开票日清空/超限部分提交（DEC-032/033）”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-CUST-003 客户详情

REQ-CUST-003 对应客户管理的“客户详情”场景。客户可见人会打开详情→看联系人/跟进/时间线/指标/客情/财务/分享。它服务于“客户资源公司化：负责人制+保护期+公海回收”。

触发之前，前置条件必须成立：customer:view + 客户对象可见性；子资源另需 contact:view 等。这条需求相关的功能码是 customer:view、customer:edit、customer:delete、finance:manage|customer:finance:edit|customer:edit|finance:view、contact:view；数据范围按 7 档 + 集团边界 + 负责人/分享/公海对象授权；对象授权按负责人/分享关系/公海池行。

系统收到请求后，依次完成：先详情聚合主档/联系人/财务阶段额/五项指标/跟进日志/事件时间线/分享/生命周期动作；最后无权限 404 不泄露。完成后，返回详情 JSON 与按钮权限；越权 404；子资源按权限隐藏。

数据上，涉及表按人工核对是 9 张：biz_customer、biz_contact、biz_customer_log、biz_customer_event。其中 2 张也能从实体字段索引反查到；其余按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，分享/转移产生提醒或待办；无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。跟进日志长度/跨端任务（DEC-036/037）。

代码入口是 CustomerController.java:GET /{id}；CustomerAccessService.assertCanView；CustomerService；detail.vue。按当前映射，这条场景对应 17 个接口，例如 GET /api/customer/{id}、PUT /api/customer/{id}、DELETE /api/customer/{id}。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-finance-S05、REQ-AIGICRM-finance-S01、REQ-AIGICRM-finance-S02；场景是 CUST-03；功能点是 customer.detail、customer.contact、customer.timeline、customer.indicator、customer.finance、customer.relationship；接口 17 条；涉及表 9 张；代码锚点 18 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-finance-S05（5. 已核实(原"待核实"段, 2026-10-12 收口)）；REQ-AIGICRM-finance-S01（1. 数据模型）；REQ-AIGICRM-finance-S02（2. 权限） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S01；REQ-AIGICRM-requirements-S03 | 功能全景/流程索引，仅作背景 |
| 行为场景 | CUST-03（客户详情） | 行为剧本工作簿 场景总表 |
| 功能点 | customer.detail、customer.contact、customer.timeline、customer.indicator、customer.finance、customer.relationship | scene_features.yaml（人工核对） |
| 直接接口 | 17 条：/api/customer/{id}、/api/customer/{id}、/api/customer/{id} | 原子级探测 接口动作 |
| 涉及表 | 9 张：biz_customer、biz_contact、biz_customer_log | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_customer、biz_customer_indicator、biz_customer_log、biz_customer_share | 数据表列（按模块）/人工映射 |
| 代码锚点 | 18 个：aigicrm-backend/src/main/java/com/aigicrm/module/customer/controller/CustomerController.java、aigicrm-backend/src/main/java/com/aigicrm/common/engine/CustomerAccessService.java | feat.yaml anchors |
| 权限码 | customer:view、customer:edit、customer:delete、finance:manage\|customer:finance:edit\|customer:edit\|finance:view、contact:view | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-036 客户跟进日志关联待办跨端差异、DEC-AIGICRM-037 客户跟进记录长度校验 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-013 客户保护期规则、DEC-AIGICRM-014 客户状态建模、DEC-AIGICRM-021 客户财务阶段录入与历史台账 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“customer:view + 客户对象可见性；子资源另需 contact:view 等”的前提下，当用户打开详情→看联系人/跟进/时间线/指标/客情/财务/分享时，系统应当返回详情 JSON 与按钮权限；越权 404；子资源按权限隐藏。
- 如果用户没有 customer:view、customer:edit、customer:delete、finance:manage|customer:finance:edit|customer:edit|finance:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“跟进日志长度/跨端任务（DEC-036/037）”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-CUST-004 财务/指标/客情

REQ-CUST-004 对应客户管理的“财务/指标/客情”场景。客户可见/可编辑人会录 H1/H2/FY 开票/回款；维护五项指标/客情评分。它服务于“客户资源公司化：负责人制+保护期+公海回收”。

触发之前，前置条件必须成立：customer:view+finance:view；编辑 customer:finance:edit 或 customer:edit+finance:view；指标 customer:edit。这条需求相关的功能码是 customer:view、finance:manage|customer:finance:edit|customer:edit|finance:view、customer:edit、finance:view、customer:finance:edit；数据范围按 7 档 + 集团边界 + 负责人/分享/公海对象授权；对象授权按负责人/分享关系/公海池行。

系统收到请求后，依次完成：先阶段金额保存；接着年度金额判核心类型；然后开票额>0 推进最近开票日；再重算保护期；随后清旧提醒/重建；最后客情 0-3 保存后重算核心三态。完成后，成功刷新详情/统计；金额非法 400；越权 403。

数据上，涉及表按人工核对是 5 张：biz_customer_stage_amount、biz_customer_indicator、biz_invoice、biz_payment。其中 1 张也能从实体字段索引反查到；其余按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，财务变化触发提醒重建；无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。360 vs 365 文档冲突（DEC-013）；历史逐笔只读。

代码入口是 CustomerController.java:/stage-amounts；CustomerFinanceService；CustomerIndicatorService；FinanceTab.vue。按当前映射，这条场景对应 7 个接口，例如 GET /api/customer/{id}/invoices、GET /api/customer/{id}/stage-amounts、POST /api/customer/{id}/stage-amounts。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-finance-S05、REQ-AIGICRM-finance-S01、REQ-AIGICRM-finance-S02；场景是 CUST-04；功能点是 customer.finance、customer.indicator、customer.relationship；接口 7 条；涉及表 5 张；代码锚点 11 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-finance-S05（5. 已核实(原"待核实"段, 2026-10-12 收口)）；REQ-AIGICRM-finance-S01（1. 数据模型）；REQ-AIGICRM-finance-S02（2. 权限） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-requirements-S05 | 功能全景/流程索引，仅作背景 |
| 行为场景 | CUST-04（财务/指标/客情） | 行为剧本工作簿 场景总表 |
| 功能点 | customer.finance、customer.indicator、customer.relationship | scene_features.yaml（人工核对） |
| 直接接口 | 7 条：/api/customer/{id}/invoices、/api/customer/{id}/stage-amounts、/api/customer/{id}/stage-amounts | 原子级探测 接口动作 |
| 涉及表 | 5 张：biz_customer_stage_amount、biz_customer_indicator、biz_invoice | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_customer、biz_customer_indicator、biz_customer_log、biz_customer_share | 数据表列（按模块）/人工映射 |
| 代码锚点 | 11 个：aigicrm-backend/src/main/java/com/aigicrm/module/customer/entity/BizCustomerStageAmount.java、aigicrm-backend/src/main/java/com/aigicrm/module/customer/controller/CustomerController.java | feat.yaml anchors |
| 权限码 | customer:view、finance:manage\|customer:finance:edit\|customer:edit\|finance:view、customer:edit、finance:view、customer:finance:edit | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-013 客户保护期规则 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-021 客户财务阶段录入与历史台账、DEC-AIGICRM-026 财务数据录入载体 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“customer:view+finance:view；编辑 customer:finance:edit 或 customer:edit+finance:view；指标 customer:edit”的前提下，当用户录 H1/H2/FY 开票/回款；维护五项指标/客情评分时，系统应当成功刷新详情/统计；金额非法 400；越权 403。
- 如果用户没有 customer:view、finance:manage|customer:finance:edit|customer:edit|finance:view、customer:edit、finance:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“360 vs 365 文档冲突（DEC-013）；历史逐笔只读”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-CUST-005 编辑客户/字段权限

REQ-CUST-005 对应客户管理的“编辑客户/字段权限”场景。客户可编辑人会改客户资料；改注册日/最近开票日。它服务于“客户资源公司化：负责人制+保护期+公海回收”。

触发之前，前置条件必须成立：customer:edit；注册日 customer:date:edit；最近开票日 customer:invoice-date:edit；公海客户禁改 owner/status。这条需求相关的功能码是 customer:view、customer:edit、customer:delete、customer:date:edit、customer:invoice-date:edit；数据范围按 7 档 + 集团边界 + 负责人/分享/公海对象授权；对象授权按负责人/分享关系/公海池行。

系统收到请求后，依次完成：先服务端重读客户；接着校验可编辑范围；然后名称查重；再冻结系统派生字段；随后字段码校验；随后部门同步；最后写审计。完成后，成功刷新；缺字段码 400 FIELD_PERM_REQUIRED；越权 403。

数据上，涉及表按人工核对是 2 张：biz_customer、biz_customer_event。其中 1 张也能从实体字段索引反查到；其余按代码复核。状态方面，公海池的biz_sea_pool.status从pending_approval到claimed。消息方面，无。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。字段权限/公海编辑边界。

代码入口是 CustomerController.java:PUT /{id}/full；CustomerWriteService；FieldPermissionService；add.vue。按当前映射，这条场景对应 6 个接口，例如 GET /api/customer/{id}、PUT /api/customer/{id}、PUT /api/customer/{id}/full。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-customer-lifecycle-S04、REQ-AIGICRM-invariants-S02、REQ-AIGICRM-customer-lifecycle-S03；场景是 CUST-05；功能点是 customer.edit、customer.fieldPermission；接口 6 条；涉及表 2 张；代码锚点 8 个。静态一致（L2）；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-customer-lifecycle-S04（3. 保护期与到期日(唯一公式)）；REQ-AIGICRM-invariants-S02（INV-01 保护期承诺不可被缩短 ⭐）；REQ-AIGICRM-customer-lifecycle-S03（2. 创建与归属） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S01；REQ-AIGICRM-requirements-S03 | 功能全景/流程索引，仅作背景 |
| 行为场景 | CUST-05（编辑客户/字段权限） | 行为剧本工作簿 场景总表 |
| 功能点 | customer.edit、customer.fieldPermission | scene_features.yaml（人工核对） |
| 直接接口 | 6 条：/api/customer/{id}、/api/customer/{id}、/api/customer/{id}/full | 原子级探测 接口动作 |
| 涉及表 | 2 张：biz_customer、biz_customer_event | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_customer、biz_customer_indicator、biz_customer_log、biz_customer_share | 数据表列（按模块）/人工映射 |
| 代码锚点 | 8 个：aigicrm-backend/src/main/java/com/aigicrm/module/customer/controller/CustomerController.java、aigicrm-backend/src/main/java/com/aigicrm/module/customer/service/CustomerWriteService.java | feat.yaml anchors |
| 权限码 | customer:view、customer:edit、customer:delete、customer:date:edit、customer:invoice-date:edit | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-012 客户别名/集团名语义、DEC-AIGICRM-013 客户保护期规则、DEC-AIGICRM-017 小程序已打开页面权限撤销响应 | decisions.yaml affected |
| 核对结论 | 静态一致（L2）；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“customer:edit；注册日 customer:date:edit；最近开票日 customer:invoice-date:edit；公海客户禁改 owner/status”的前提下，当用户改客户资料；改注册日/最近开票日时，系统应当成功刷新；缺字段码 400 FIELD_PERM_REQUIRED；越权 403。
- 如果用户没有 customer:view、customer:edit、customer:delete、customer:date:edit 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“字段权限/公海编辑边界”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-CUST-006 转移客户

REQ-CUST-006 对应客户管理的“转移客户”场景。发起：销售员（customer:edit+approval:view）；审批人：节点配置会点“转移客户”→选接收人→提交转移审批。它服务于“客户转移必须走审批，不能由普通编辑直改负责人”。

触发之前，前置条件必须成立：客户可编辑；非公海池；接收人在册/启用/同集团。这条需求相关的功能码是 approval:view；数据范围按 7 档 + 集团边界 + 负责人/分享/公海对象授权；对象授权按负责人/分享关系/公海池行。

系统收到请求后，依次完成：先validateTransferSubmit；接着创建 transfer 审批（P2026-NNN,reviewing）；然后实例化节点；最后当前节点 pending。完成后，提交成功提示“已提交审批”；审批人待审批出现；通过后 owner/dept/transfer_date 更新；驳回退回。

数据上，涉及表按人工核对是 4 张：biz_customer、biz_customer_transfer、biz_approval、biz_approval_node。其中 2 张也能从实体字段索引反查到；其余按代码复核。状态方面，公海池的biz_sea_pool.status从available到pending_approval；审批单的biz_approval.status从reviewing到approved。消息方面，审批人待办（无站内信/推送）；申请人看审批状态。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。审批空范围 P1 DEC-024；跨端 BLOCKED；转移发起 PC-only；审批消息缺失。

代码入口是 InfoTab.vue confirmTransfer；ApprovalController.java:44；ApprovalService.submit:261/validateTransferSubmit:421；applyTransferChange:1032。按当前映射，这条场景对应 3 个接口，例如 GET /api/approval/list、GET /api/approval/{id}、POST /api/approval/submit。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-approval-S01、REQ-AIGICRM-approval-S06、REQ-AIGICRM-customer-lifecycle-S08；场景是 CUST-06；功能点是 customer.transfer、approval.submit、approval.list；接口 3 条；涉及表 4 张；代码锚点 11 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-approval-S01（1. 单据模型）；REQ-AIGICRM-approval-S06（5. 提交侧校验(以 claim 为例)）；REQ-AIGICRM-customer-lifecycle-S08（7. 转移(2026-09-19 PR-09 上线,09-24 补 fail-fast)） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-requirements-S04 | 功能全景/流程索引，仅作背景 |
| 行为场景 | CUST-06（转移客户） | 行为剧本工作簿 场景总表 |
| 功能点 | customer.transfer、approval.submit、approval.list | scene_features.yaml（人工核对） |
| 直接接口 | 3 条：/api/approval/list、/api/approval/{id}、/api/approval/submit | 原子级探测 接口动作 |
| 涉及表 | 4 张：biz_customer、biz_customer_transfer、biz_approval | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_customer、biz_customer_indicator、biz_customer_log、biz_customer_share | 数据表列（按模块）/人工映射 |
| 代码锚点 | 11 个：aigicrm-backend/src/main/java/com/aigicrm/module/approval/controller/ApprovalController.java、aigicrm-backend/src/main/java/com/aigicrm/module/approval/service/ApprovalService.java | feat.yaml anchors |
| 权限码 | approval:view | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-024 审批空范围下列表/统计可能失去过滤 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-015 七档业务范围与代码映射 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“客户可编辑；非公海池；接收人在册/启用/同集团”的前提下，当用户点“转移客户”→选接收人→提交转移审批时，系统应当提交成功提示“已提交审批”；审批人待审批出现；通过后 owner/dept/transfer_date 更新；驳回退回。
- 如果用户没有 approval:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“审批空范围 P1 DEC-024；跨端 BLOCKED；转移发起 PC-only；审批消息缺失”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-CUST-007 客户分享

REQ-CUST-007 对应客户管理的“客户分享”场景。客户可见人（分享需 customer:edit）会选集团成员→确认分享→可撤销。它服务于“客户资源公司化：负责人制+保护期+公海回收”。

触发之前，前置条件必须成立：读 customer:view；写 customer:edit；接收人同集团。这条需求相关的功能码是 customer:view、customer:edit；数据范围按 7 档 + 集团边界 + 负责人/分享/公海对象授权；对象授权按负责人/分享关系/公海池行。

系统收到请求后，依次完成：先创建分享关系；接着接收人即时只读可见；然后生成分享提醒；最后撤销清理可见/待办。完成后，成功提示；接收人列表/详情出现客户；撤销后消失。

数据上，涉及表按人工核对是 1 张：biz_customer_share。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，分享提醒；无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。撤销清理运行态未测。

代码入口是 CustomerContactShareService；CustomerVisibilityService；ReminderService；customer/share。按当前映射，这条场景对应 3 个接口，例如 GET /api/customer/{id}/shares、POST /api/customer/{id}/shares、DELETE /api/customer/{id}/shares/{userId}。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-customer-lifecycle-S09、REQ-AIGICRM-finance-S01、REQ-AIGICRM-finance-S02；场景是 CUST-07；功能点是 customer.share、customer.detail；接口 3 条；涉及表 1 张；代码锚点 7 个。静态一致（L2）；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-customer-lifecycle-S09（8. 分享）；REQ-AIGICRM-finance-S01（1. 数据模型）；REQ-AIGICRM-finance-S02（2. 权限） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S01；REQ-AIGICRM-requirements-S03 | 功能全景/流程索引，仅作背景 |
| 行为场景 | CUST-07（客户分享） | 行为剧本工作簿 场景总表 |
| 功能点 | customer.share、customer.detail | scene_features.yaml（人工核对） |
| 直接接口 | 3 条：/api/customer/{id}/shares、/api/customer/{id}/shares、/api/customer/{id}/shares/{userId} | 原子级探测 接口动作 |
| 涉及表 | 1 张：biz_customer_share | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_customer、biz_customer_indicator、biz_customer_log、biz_customer_share | 数据表列（按模块）/人工映射 |
| 代码锚点 | 7 个：aigicrm-miniprogram/pages/customer/share/index.js、aigicrm-backend/src/main/java/com/aigicrm/module/customer/controller/CustomerController.java | feat.yaml anchors |
| 权限码 | customer:view、customer:edit | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-013 客户保护期规则、DEC-AIGICRM-014 客户状态建模 | decisions.yaml affected |
| 核对结论 | 静态一致（L2）；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“读 customer:view；写 customer:edit；接收人同集团”的前提下，当用户选集团成员→确认分享→可撤销时，系统应当成功提示；接收人列表/详情出现客户；撤销后消失。
- 如果用户没有 customer:view、customer:edit 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“撤销清理运行态未测”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-CUST-008 客户释放

REQ-CUST-008 对应客户管理的“客户释放”场景。客户可编辑人会点“释放”→确认入公海。它服务于“客户资源公司化：负责人制+保护期+公海回收”。

触发之前，前置条件必须成立：customer:edit；池配置有效；无在途审批；非归档（待裁决）。这条需求相关的功能码是 customer:edit、sea:view；数据范围按 7 档 + 集团边界 + 负责人/分享/公海对象授权；对象授权按负责人/分享关系/公海池行。

系统收到请求后，依次完成：先客户入办事处公海池；接着池行 available；然后客户 status sea；最后清理分享/待办。完成后，成功提示；列表/公海出现；负责人/池信息更新。

数据上，涉及表按人工核对是 3 张：biz_customer、biz_customer_event、biz_sea_pool。其中 1 张也能从实体字段索引反查到；其余按代码复核。状态方面，客户的biz_customer.status从warning到expired；客户的biz_customer.status从expired到sea。消息方面，无审批（释放本身）；后续捞取走审批。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。归档释放 DEC-030 open；配置 API 弱 DEC-007。

代码入口是 CustomerController release；SeaService.addToSea；CustomerContactShareService。按当前映射，这条场景对应 2 个接口，例如 POST /api/customer/{id}/release、GET /api/sea/list。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-customer-lifecycle-S07、REQ-AIGICRM-customer-lifecycle-S10、REQ-AIGICRM-approval-S04；场景是 CUST-08；功能点是 customer.release、sea.list；接口 2 条；涉及表 3 张；代码锚点 9 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-customer-lifecycle-S07（6. 公海池）；REQ-AIGICRM-customer-lifecycle-S10（9. 编辑边界）；REQ-AIGICRM-approval-S04（4. 审批通过后的执行动作(applyApprovalAction)） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-requirements-S04 | 功能全景/流程索引，仅作背景 |
| 行为场景 | CUST-08（客户释放） | 行为剧本工作簿 场景总表 |
| 功能点 | customer.release、sea.list | scene_features.yaml（人工核对） |
| 直接接口 | 2 条：/api/customer/{id}/release、/api/sea/list | 原子级探测 接口动作 |
| 涉及表 | 3 张：biz_customer、biz_customer_event、biz_sea_pool | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_customer、biz_customer_indicator、biz_customer_log、biz_customer_share | 数据表列（按模块）/人工映射 |
| 代码锚点 | 9 个：aigicrm-backend/src/main/java/com/aigicrm/module/customer/controller/CustomerController.java、aigicrm-backend/src/main/java/com/aigicrm/module/customer/service/CustomerWriteService.java | feat.yaml anchors |
| 权限码 | customer:edit、sea:view | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-030 归档客户手动释放入公海、DEC-AIGICRM-007 公海池配置API校验弱于管理界面 | 场景缺口文本 |
| 相关裁决（背景） | 无 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“customer:edit；池配置有效；无在途审批；非归档（待裁决）”的前提下，当用户点“释放”→确认入公海时，系统应当成功提示；列表/公海出现；负责人/池信息更新。
- 如果用户没有 customer:edit、sea:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“归档释放 DEC-030 open；配置 API 弱 DEC-007”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-CUST-009 客户导入/导出

REQ-CUST-009 对应客户管理的“客户导入/导出”场景。持 customer:import/export 的人会下载模板→填 Excel→导入；列表筛选后导出。它服务于“客户资源公司化：负责人制+保护期+公海回收”。

触发之前，前置条件必须成立：customer:import/export；模板/行数/文件大小限制；集团边界。这条需求相关的功能码是 customer:import、customer:export；数据范围按 7 档 + 集团边界 + 负责人/分享/公海对象授权；对象授权按负责人/分享关系/公海池行。

系统收到请求后，依次完成：先导入：xlsx/xls 5MB/5000 行；接着名称查重；然后负责人固定导入人；再注册日空按当天 warning；最后导出复用列表范围，>5万行截断。完成后，导入返回成功/失败/警告行汇总；导出下载 Excel；超限报错/截断。

数据上，涉及表按人工核对是 3 张：biz_customer、biz_customer_event、biz_contact。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，客户的biz_customer.status从normal到warning；客户的biz_customer.status从warning到expired。消息方面，导入警告行级提示；无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。模板少第四类型/最近开票日清空/超限部分提交（DEC-032/033）；导出截断（DEC-035）。

代码入口是 CustomerController.java:/import,/export；CustomerImportListener；ImportGuard；CustomerQueryService。按当前映射，这条场景对应 3 个接口，例如 POST /api/customer/import、GET /api/customer/import/template、GET /api/customer/export。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-customer-lifecycle-S02、REQ-AIGICRM-invariants-S04、REQ-AIGICRM-reminder-S07；场景是 CUST-09；功能点是 customer.import、customer.export、customer.list；接口 3 条；涉及表 3 张；代码锚点 14 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-customer-lifecycle-S02（1. 状态机）；REQ-AIGICRM-invariants-S04（INV-03 开票日纯推导）；REQ-AIGICRM-reminder-S07（7. 提醒管理页取数结构(2026-10-08 更新:主体优化已实施)） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S01；REQ-AIGICRM-requirements-S03 | 功能全景/流程索引，仅作背景 |
| 行为场景 | CUST-09（客户导入/导出） | 行为剧本工作簿 场景总表 |
| 功能点 | customer.import、customer.export、customer.list | scene_features.yaml（人工核对） |
| 直接接口 | 3 条：/api/customer/import、/api/customer/import/template、/api/customer/export | 原子级探测 接口动作 |
| 涉及表 | 3 张：biz_customer、biz_customer_event、biz_contact | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_customer、biz_customer_indicator、biz_customer_log、biz_customer_share | 数据表列（按模块）/人工映射 |
| 代码锚点 | 14 个：aigicrm-backend/src/main/java/com/aigicrm/module/customer/controller/CustomerController.java、aigicrm-backend/src/main/java/com/aigicrm/common/util/ImportGuard.java | feat.yaml anchors |
| 权限码 | customer:import、customer:export | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-032 导入模板与客户主档规则不一致、DEC-AIGICRM-033 客户/公海导入超限后的部分提交、DEC-AIGICRM-035 客户导出结果上限 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-014 客户状态建模、DEC-AIGICRM-015 七档业务范围与代码映射 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“customer:import/export；模板/行数/文件大小限制；集团边界”的前提下，当用户下载模板→填 Excel→导入；列表筛选后导出时，系统应当导入返回成功/失败/警告行汇总；导出下载 Excel；超限报错/截断。
- 如果用户没有 customer:import、customer:export 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“模板少第四类型/最近开票日清空/超限部分提交（DEC-032/033）；导出截断（DEC-035）”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

### 3.4 待办任务

待办任务把“谁在什么时候要做什么”从业务事件里抽出来，既是独立列表，也是工作台角标的来源。

#### REQ-TASK-001 我的任务

REQ-TASK-001 对应待办任务的“我的任务”场景。持 task:view/manage 的人会打开任务列表；管理方创建任务并指派。它服务于“任务管理：本人任务+管理方创建/完成/取消/转交”。

触发之前，前置条件必须成立：task:view 列表；task:manage 创建/编辑/完成/取消/转交；责任人可见范围。这条需求相关的功能码是 task:view、task:manage；数据范围按 7 档 + 指派/参与人；对象授权按指派/参与。

系统收到请求后，依次完成：先按本人/任务范围过滤 assignee；接着创建校验标题/责任人/客户/跟进日志；最后状态 pending。完成后，返回任务列表/详情；创建成功；越权 403。

数据上，涉及表按人工核对是 1 张：biz_task。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，任务的biz_task.status从pending到completed；任务的biz_task.status从pending到cancelled；任务的biz_task.status从pending到pending(转交)。消息方面，指派后责任人任务列表/工作台角标；无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。admin 默认范围 DEC-023；文档 PC-only 冲突 DEC-022。

代码入口是 TaskController；TaskService.page/create/transfer；task/index.vue。按当前映射，这条场景对应 4 个接口，例如 GET /api/task/list、POST /api/task/、PUT /api/task/{id}。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-task-S01、REQ-AIGICRM-task-S02、REQ-AIGICRM-task-S03；场景是 TASK-01；功能点是 task.view、task.manage；接口 4 条；涉及表 1 张；代码锚点 3 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-task-S01（1. 权限与操作面）；REQ-AIGICRM-task-S02（2. 可见性(含 IDOR 收口)）；REQ-AIGICRM-task-S03（3. 状态机与超期） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-requirements-S04 | 功能全景/流程索引，仅作背景 |
| 行为场景 | TASK-01（我的任务） | 行为剧本工作簿 场景总表 |
| 功能点 | task.view、task.manage | scene_features.yaml（人工核对） |
| 直接接口 | 4 条：/api/task/list、/api/task/、/api/task/{id} | 原子级探测 接口动作 |
| 涉及表 | 1 张：biz_task | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_task | 数据表列（按模块）/人工映射 |
| 代码锚点 | 3 个：aigicrm-ui/src/router/index.js、aigicrm-miniprogram/pages/home/index.js | feat.yaml anchors |
| 权限码 | task:view、task:manage | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-023 任务列表admin默认范围与规格不一致、DEC-AIGICRM-022 任务管理端权限与文档版本 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-036 客户跟进日志关联待办跨端差异 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“task:view 列表；task:manage 创建/编辑/完成/取消/转交；责任人可见范围”的前提下，当用户打开任务列表；管理方创建任务并指派时，系统应当返回任务列表/详情；创建成功；越权 403。
- 如果用户没有 task:view、task:manage 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“admin 默认范围 DEC-023；文档 PC-only 冲突 DEC-022”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-TASK-002 任务处理

REQ-TASK-002 对应待办任务的“任务处理”场景。责任人/管理方会完成任务（填结果）/取消（填原因）/转交（选人）。它服务于“任务管理：本人任务+管理方创建/完成/取消/转交”。

触发之前，前置条件必须成立：task:manage；任务关系/责任人；终态不可重复。这条需求相关的功能码是 task:manage；数据范围按 7 档 + 指派/参与人；对象授权按指派/参与。

系统收到请求后，依次完成：先pending；接着completed/cancelled；然后转交改 assignee；最后写完成时间/说明/审计。完成后，成功刷新列表/角标；重复操作 400。

数据上，涉及表按人工核对是 1 张：biz_task。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，任务的biz_task.status从pending到completed；任务的biz_task.status从pending到cancelled；任务的biz_task.status从pending到pending(转交)。消息方面，工作台角标联动；无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。跨端任务入口/非原子副作用（DEC-036）。

代码入口是 TaskService.complete/cancel/transfer；TaskController。按当前映射，这条场景对应 5 个接口，例如 PUT /api/task/{id}、POST /api/task/{id}/complete、POST /api/task/{id}/cancel。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-task-S01、REQ-AIGICRM-task-S02、REQ-AIGICRM-task-S03；场景是 TASK-02；功能点是 task.manage、task.view；接口 5 条；涉及表 1 张；代码锚点 3 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-task-S01（1. 权限与操作面）；REQ-AIGICRM-task-S02（2. 可见性(含 IDOR 收口)）；REQ-AIGICRM-task-S03（3. 状态机与超期） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-requirements-S04 | 功能全景/流程索引，仅作背景 |
| 行为场景 | TASK-02（任务处理） | 行为剧本工作簿 场景总表 |
| 功能点 | task.manage、task.view | scene_features.yaml（人工核对） |
| 直接接口 | 5 条：/api/task/{id}、/api/task/{id}/complete、/api/task/{id}/cancel | 原子级探测 接口动作 |
| 涉及表 | 1 张：biz_task | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_task | 数据表列（按模块）/人工映射 |
| 代码锚点 | 3 个：aigicrm-miniprogram/pages/task/index.js、aigicrm-ui/src/router/index.js | feat.yaml anchors |
| 权限码 | task:manage | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-036 客户跟进日志关联待办跨端差异 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-022 任务管理端权限与文档版本、DEC-AIGICRM-023 任务列表admin默认范围与规格不一致 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“task:manage；任务关系/责任人；终态不可重复”的前提下，当用户完成任务（填结果）/取消（填原因）/转交（选人）时，系统应当成功刷新列表/角标；重复操作 400。
- 如果用户没有 task:manage 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“跨端任务入口/非原子副作用（DEC-036）”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

### 3.5 文件管理

文件模块的核心不是上传，而是双门授权：全局功能码加对象/文件夹 ACL，再叠加 private 与配额。

#### REQ-FILE-001 上传

REQ-FILE-001 对应文件管理的“上传”场景。持 file:upload 的人会选空间/文件夹→上传文件；MP 可从相册/聊天/手机文件。它服务于“文件双门：全局功能码+对象/夹授权”。

触发之前，前置条件必须成立：file:upload；夹 ACL/对象授权；配额；private 仅本人。这条需求相关的功能码是 file:upload；数据范围按 7 档 + 文件对象/夹 ACL + private（仅上传者）；对象授权按文件对象/文件夹 ACL/private。

系统收到请求后，依次完成：先校验类型/大小/配额；接着落 OSS/本地；然后写 biz_file；再归属/夹/租户快照；最后H5 走 5 分钟票。完成后，成功返回文件行；超配额/类型/大小 400；无权限 403。

数据上，涉及表按人工核对是 3 张：biz_file、biz_file_folder、biz_upload_session。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，无；H5 票撤权是缺口。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。private 边界 P1 DEC-020；H5 票撤权 P1 DEC-018。

代码入口是 FileController.java:/upload；FileService.upload；FabushiH5UploadService；files/index.js。按当前映射，这条场景对应 6 个接口，例如 POST /api/file/upload、POST /api/file/chunk/init、POST /api/file/chunk/{uploadId}。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-file-center-S01、REQ-AIGICRM-file-center-S02、REQ-AIGICRM-file-center-S08；场景是 FILE-01；功能点是 file.upload、file.folderManage；接口 6 条；涉及表 3 张；代码锚点 7 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-file-center-S01（1. 权限码与操作面）；REQ-AIGICRM-file-center-S02（2. 文件夹 ACL 模型(【更正 2026-10-08 需求对齐】按实际实现记录)）；REQ-AIGICRM-file-center-S08（5. 文件与客户关联(ADR-20260909)） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-requirements-S04 | 功能全景/流程索引，仅作背景 |
| 行为场景 | FILE-01（上传） | 行为剧本工作簿 场景总表 |
| 功能点 | file.upload、file.folderManage | scene_features.yaml（人工核对） |
| 直接接口 | 6 条：/api/file/upload、/api/file/chunk/init、/api/file/chunk/{uploadId} | 原子级探测 接口动作 |
| 涉及表 | 3 张：biz_file、biz_file_folder、biz_upload_session | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_file、biz_file_folder、biz_file_permission、biz_file_share | 数据表列（按模块）/人工映射 |
| 代码锚点 | 7 个：aigicrm-miniprogram/pages/files/index.js、aigicrm-miniprogram/pages/files/picker/index.js | feat.yaml anchors |
| 权限码 | file:upload | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-020 private空间读取隔离、DEC-AIGICRM-018 文件中心H5上传票的权限撤销时效 | 场景缺口文本 |
| 相关裁决（背景） | 无 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“file:upload；夹 ACL/对象授权；配额；private 仅本人”的前提下，当用户选空间/文件夹→上传文件；MP 可从相册/聊天/手机文件时，系统应当成功返回文件行；超配额/类型/大小 400；无权限 403。
- 如果用户没有 file:upload 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“private 边界 P1 DEC-020；H5 票撤权 P1 DEC-018”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-FILE-002 列表/下载/预览

REQ-FILE-002 对应文件管理的“列表/下载/预览”场景。持 file:view 的人会打开文件树/列表；预览图片/PDF/视频/文本；下载。它服务于“文件双门：全局功能码+对象/夹授权”。

触发之前，前置条件必须成立：file:view/file:download；对象/夹 ACL；private 仅本人。这条需求相关的功能码是 file:download、file:view；数据范围按 7 档 + 文件对象/夹 ACL + private（仅上传者）；对象授权按文件对象/文件夹 ACL/private。

系统收到请求后，依次完成：先列表按 scope/夹/对象授权过滤；接着下载双门；然后文本预览限 2MB 读取/500KB 渲染；最后短时 download token。完成后，返回文件树/列表/预览/下载；越权 403/404。

数据上，涉及表按人工核对是 4 张：biz_file、biz_file_folder、biz_file_grant、biz_file_share。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，文件的biz_file.deleted从1到0。消息方面，无。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。private 边界 DEC-020；公开下载通道需白名单。

代码入口是 FileController.java:/list,/download-token；FileQueryService；FileQueryService；textview。按当前映射，这条场景对应 8 个接口，例如 GET /api/file/download-token、GET /api/file/list、POST /api/file/batch-download。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-file-center-S01、REQ-AIGICRM-invariants-S18、REQ-AIGICRM-fabushi-business-completeness-20261117-S03；场景是 FILE-02；功能点是 file.list、file.download、file.textView；接口 8 条；涉及表 4 张；代码锚点 5 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-file-center-S01（1. 权限码与操作面）；REQ-AIGICRM-invariants-S18（附: 验证方式汇总）；REQ-AIGICRM-fabushi-business-completeness-20261117-S03（三、仍存在的完整性缺口（如实披露）） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S01；REQ-AIGICRM-requirements-S03 | 功能全景/流程索引，仅作背景 |
| 行为场景 | FILE-02（列表/下载/预览） | 行为剧本工作簿 场景总表 |
| 功能点 | file.list、file.download、file.textView | scene_features.yaml（人工核对） |
| 直接接口 | 8 条：/api/file/download-token、/api/file/list、/api/file/batch-download | 原子级探测 接口动作 |
| 涉及表 | 4 张：biz_file、biz_file_folder、biz_file_grant | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_file、biz_file_folder、biz_file_permission、biz_file_share | 数据表列（按模块）/人工映射 |
| 代码锚点 | 5 个：aigicrm-ui/src/router/index.js、aigicrm-miniprogram/pages/files/index.js | feat.yaml anchors |
| 权限码 | file:download、file:view | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-020 private空间读取隔离 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-015 七档业务范围与代码映射、DEC-AIGICRM-019 文件授权与private、DEC-AIGICRM-017 小程序已打开页面权限撤销响应 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“file:view/file:download；对象/夹 ACL；private 仅本人”的前提下，当用户打开文件树/列表；预览图片/PDF/视频/文本；下载时，系统应当返回文件树/列表/预览/下载；越权 403/404。
- 如果用户没有 file:download、file:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“private 边界 DEC-020；公开下载通道需白名单”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-FILE-003 分享/替换/删除/恢复

REQ-FILE-003 对应文件管理的“分享/替换/删除/恢复”场景。文件可管理人会行操作分享/替换/删除；回收站恢复/彻底删除。它服务于“文件双门：全局功能码+对象/夹授权”。

触发之前，前置条件必须成立：file:share/edit/delete/purge；对象授权；软删/回收站。这条需求相关的功能码是 file:delete|fabushi:file:delete、file:edit、file:view、file:edit|file:version:rollback、file:share、file:delete；数据范围按 7 档 + 文件对象/夹 ACL + private（仅上传者）；对象授权按文件对象/文件夹 ACL/private。

系统收到请求后，依次完成：先分享写 biz_file_share；接着替换保留版本；然后删除软删+审计+激励解绑；再恢复校验原夹/上传人/配额；最后彻底删除校验引用。完成后，成功刷新；无权限 403；引用中拒删。

数据上，涉及表按人工核对是 4 张：biz_file、biz_file_version、biz_file_share、biz_recycle_bin。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，文件的biz_file.deleted从0到1；文件的biz_file.deleted从1到0。消息方面，回收站保留期清理；无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。private 边界；回收站运行态未测。

代码入口是 FileMutationService；FileShareService；RecycleService；FileRecycleController。按当前映射，这条场景对应 12 个接口，例如 DELETE /api/file/{id}、POST /api/file/{id}/replace、GET /api/file/{id}/versions。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-file-center-S01、REQ-AIGICRM-file-center-S07、REQ-AIGICRM-customer-lifecycle-S01；场景是 FILE-03；功能点是 file.share、file.replace、file.delete、system.recycle；接口 12 条；涉及表 4 张；代码锚点 7 个。静态一致（L2）；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-file-center-S01（1. 权限码与操作面）；REQ-AIGICRM-file-center-S07（4. 分享与下载）；REQ-AIGICRM-customer-lifecycle-S01（0. 三态不变量(裁决 2026-09-24)） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-requirements-S06 | 功能全景/流程索引，仅作背景 |
| 行为场景 | FILE-03（分享/替换/删除/恢复） | 行为剧本工作簿 场景总表 |
| 功能点 | file.share、file.replace、file.delete、system.recycle | scene_features.yaml（人工核对） |
| 直接接口 | 12 条：/api/file/{id}、/api/file/{id}/replace、/api/file/{id}/versions | 原子级探测 接口动作 |
| 涉及表 | 4 张：biz_file、biz_file_version、biz_file_share | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_file、biz_file_folder、biz_file_permission、biz_file_share | 数据表列（按模块）/人工映射 |
| 代码锚点 | 7 个：aigicrm-miniprogram/pages/files/index.js、aigicrm-backend/src/main/java/com/aigicrm/module/system/controller/RecycleController.java | feat.yaml anchors |
| 权限码 | file:delete\|fabushi:file:delete、file:edit、file:view、file:edit\|file:version:rollback、file:share、file:delete | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-019 文件授权与private、DEC-AIGICRM-020 private空间读取隔离 | decisions.yaml affected |
| 核对结论 | 静态一致（L2）；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“file:share/edit/delete/purge；对象授权；软删/回收站”的前提下，当用户行操作分享/替换/删除；回收站恢复/彻底删除时，系统应当成功刷新；无权限 403；引用中拒删。
- 如果用户没有 file:delete|fabushi:file:delete、file:edit、file:view、file:edit|file:version:rollback 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“private 边界；回收站运行态未测”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-FILE-004 文件夹/ACL/配额

REQ-FILE-004 对应文件管理的“文件夹/ACL/配额”场景。持 file:folder:manage/file:acl:manage/file:view会建/改名/删文件夹；配置空间默认授权；查看配额/申请扩容。它服务于“文件双门：全局功能码+对象/夹授权”。

触发之前，前置条件必须成立：file:folder:manage；file:acl:manage；file:view；storage 审批。这条需求相关的功能码是 file:view、file:folder:create|file:folder:manage、file:acl:manage、file:folder:manage；数据范围按 7 档 + 文件对象/夹 ACL + private（仅上传者）；对象授权按文件对象/文件夹 ACL/private。

系统收到请求后，依次完成：先文件夹树/ACL/类型授权；接着配额 10GB；然后storage 申请走审批；最后通过更新 quota。完成后，成功刷新树/授权/配额；超配额提示；无权限 403。

数据上，涉及表按人工核对是 5 张：biz_file_folder、biz_folder_acl、biz_folder_type_default、biz_file_grant。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，storage 审批待办；无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。公海配置/ACL 运行态未测；storage 并发未测。

代码入口是 FileFolderService；FolderAclService；FileGrantService；StorageApprovalService。按当前映射，这条场景对应 15 个接口，例如 GET /api/file/folders、POST /api/file/folders、GET /api/file/storage。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-file-center-S01、REQ-AIGICRM-file-center-S02、REQ-AIGICRM-file-center-S08；场景是 FILE-04；功能点是 file.folderManage、file.permConfig、file.upload；接口 15 条；涉及表 5 张；代码锚点 11 个。静态一致（L2）；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-file-center-S01（1. 权限码与操作面）；REQ-AIGICRM-file-center-S02（2. 文件夹 ACL 模型(【更正 2026-10-08 需求对齐】按实际实现记录)）；REQ-AIGICRM-file-center-S08（5. 文件与客户关联(ADR-20260909)） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-requirements-S04 | 功能全景/流程索引，仅作背景 |
| 行为场景 | FILE-04（文件夹/ACL/配额） | 行为剧本工作簿 场景总表 |
| 功能点 | file.folderManage、file.permConfig、file.upload | scene_features.yaml（人工核对） |
| 直接接口 | 15 条：/api/file/folders、/api/file/folders、/api/file/storage | 原子级探测 接口动作 |
| 涉及表 | 5 张：biz_file_folder、biz_folder_acl、biz_folder_type_default | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_file、biz_file_folder、biz_file_permission、biz_file_share | 数据表列（按模块）/人工映射 |
| 代码锚点 | 11 个：aigicrm-backend/src/main/java/com/aigicrm/module/file/controller/FileController.java、aigicrm-backend/src/main/java/com/aigicrm/module/file/service/FileFolderService.java | feat.yaml anchors |
| 权限码 | file:view、file:folder:create\|file:folder:manage、file:acl:manage、file:folder:manage | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-019 文件授权与private、DEC-AIGICRM-020 private空间读取隔离、DEC-AIGICRM-018 文件中心H5上传票的权限撤销时效 | decisions.yaml affected |
| 核对结论 | 静态一致（L2）；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“file:folder:manage；file:acl:manage；file:view；storage 审批”的前提下，当用户建/改名/删文件夹；配置空间默认授权；查看配额/申请扩容时，系统应当成功刷新树/授权/配额；超配额提示；无权限 403。
- 如果用户没有 file:view、file:folder:create|file:folder:manage、file:acl:manage、file:folder:manage 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“公海配置/ACL 运行态未测；storage 并发未测”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

### 3.6 四项激励

四项激励把客户服务过程中的佐证材料变成可计分、可分享、可排行的记录，附件和客户是它的两个锚点。

#### REQ-INC-001 激励上传

REQ-INC-001 对应四项激励的“激励上传”场景。持 incentive:add 的人会选客户/分类/产品→填周期/说明→上传前中后/跟踪附件→提交。它服务于“四项服务佐证化：上传/计分/分享/已读/排行”。

触发之前，前置条件必须成立：incentive:add；客户/分类/产品可见；附件 file:upload。这条需求相关的功能码是 incentive:view、incentive:edit、incentive:add、file:upload；数据范围按 7 档 + 分享制 + 客户可见；对象授权按客户/分类/附件/分享对象。

系统收到请求后，依次完成：先按分类完整性计分；接着附件槽绑定 fileId；然后shared 控制可见；最后写记录/附件/积分。完成后，成功返回记录；缺附件/分类 400；越权 403。

数据上，涉及表按人工核对是 3 张：biz_incentive_record、biz_incentive_category、biz_file。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，分享给可见人；无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。100人上限/排行口径 DEC-003/004。

代码入口是 IncentiveController.java:/records；IncentiveService；UploadDialog.vue。按当前映射，这条场景对应 6 个接口，例如 GET /api/incentive/categories、POST /api/incentive/categories、GET /api/incentive/records。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-file-center-S08、REQ-AIGICRM-incentive-S01、REQ-AIGICRM-incentive-S07；场景是 INC-01；功能点是 incentive.upload、incentive.index；接口 6 条；涉及表 3 张；代码锚点 6 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-file-center-S08（5. 文件与客户关联(ADR-20260909)）；REQ-AIGICRM-incentive-S01（1. 分类体系）；REQ-AIGICRM-incentive-S07（6. 上传） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S01；REQ-AIGICRM-requirements-S03 | 功能全景/流程索引，仅作背景 |
| 行为场景 | INC-01（激励上传） | 行为剧本工作簿 场景总表 |
| 功能点 | incentive.upload、incentive.index | scene_features.yaml（人工核对） |
| 直接接口 | 6 条：/api/incentive/categories、/api/incentive/categories、/api/incentive/records | 原子级探测 接口动作 |
| 涉及表 | 3 张：biz_incentive_record、biz_incentive_category、biz_file | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_incentive_record、biz_incentive_grant、biz_incentive_category、biz_incentive_permission | 数据表列（按模块）/人工映射 |
| 代码锚点 | 6 个：aigicrm-ui/src/router/index.js、aigicrm-miniprogram/pages/incentive/upload/index.js | feat.yaml anchors |
| 权限码 | incentive:view、incentive:edit、incentive:add、file:upload | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-003 激励阅读统计的成员上限、DEC-AIGICRM-004 个人排行规格与当前范围过滤实现不一致 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-027 激励分类与客户开发类型 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“incentive:add；客户/分类/产品可见；附件 file:upload”的前提下，当用户选客户/分类/产品→填周期/说明→上传前中后/跟踪附件→提交时，系统应当成功返回记录；缺附件/分类 400；越权 403。
- 如果用户没有 incentive:view、incentive:edit、incentive:add、file:upload 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“100人上限/排行口径 DEC-003/004”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-INC-002 激励查询/已读

REQ-INC-002 对应四项激励的“激励查询/已读”场景。有 incentive:view 的人会按客户/行业/分类/产品/关键词筛选；打开详情；标记已读。它服务于“四项服务佐证化：上传/计分/分享/已读/排行”。

触发之前，前置条件必须成立：incentive:view；分享制可见（本人+他人已分享）；专项 can_view_all。这条需求相关的功能码是 incentive:view、incentive:edit、incentive:add；数据范围按 7 档 + 分享制 + 客户可见；对象授权按客户/分类/附件/分享对象。

系统收到请求后，依次完成：先查询先按组织范围/本人上传过滤，再筛条件；最后markRead 先 canViewRecord，唯一键 upsert。完成后，返回记录/详情/已读状态；未授权 404。

数据上，涉及表按人工核对是 4 张：biz_incentive_record、biz_incentive_read、biz_incentive_permission、biz_incentive_grant。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，激励记录的biz_incentive_record.shared从0到1。消息方面，已读跟踪；无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。分享制与组织范围冲突 DEC-005。

代码入口是 IncentiveStatsService.getCustomerRecords/markRead；IncentiveAccessService。按当前映射，这条场景对应 8 个接口，例如 GET /api/incentive/categories、POST /api/incentive/categories、GET /api/incentive/records。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-incentive-S04、REQ-AIGICRM-incentive-S01、REQ-AIGICRM-incentive-S06；场景是 INC-02；功能点是 incentive.search、incentive.markRead、incentive.customerDetail；接口 8 条；涉及表 4 张；代码锚点 6 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-incentive-S04（3. 分享制可见性(激励模块独立于数据范围体系)）；REQ-AIGICRM-incentive-S01（1. 分类体系）；REQ-AIGICRM-incentive-S06（5. 阅读跟踪） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S01；REQ-AIGICRM-requirements-S03 | 功能全景/流程索引，仅作背景 |
| 行为场景 | INC-02（激励查询/已读） | 行为剧本工作簿 场景总表 |
| 功能点 | incentive.search、incentive.markRead、incentive.customerDetail | scene_features.yaml（人工核对） |
| 直接接口 | 8 条：/api/incentive/categories、/api/incentive/categories、/api/incentive/records | 原子级探测 接口动作 |
| 涉及表 | 4 张：biz_incentive_record、biz_incentive_read、biz_incentive_permission | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_incentive_record、biz_incentive_grant、biz_incentive_category、biz_incentive_permission | 数据表列（按模块）/人工映射 |
| 代码锚点 | 6 个：aigicrm-backend/src/main/java/com/aigicrm/module/incentive/controller/IncentiveController.java、aigicrm-backend/src/main/java/com/aigicrm/module/incentive/service/IncentiveStatsService.java | feat.yaml anchors |
| 权限码 | incentive:view、incentive:edit、incentive:add | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-005 激励查询分享制与组织范围查询实现冲突 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-027 激励分类与客户开发类型 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“incentive:view；分享制可见（本人+他人已分享）；专项 can_view_all”的前提下，当用户按客户/行业/分类/产品/关键词筛选；打开详情；标记已读时，系统应当返回记录/详情/已读状态；未授权 404。
- 如果用户没有 incentive:view、incentive:edit、incentive:add 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“分享制与组织范围冲突 DEC-005”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-INC-003 激励统计/排行

REQ-INC-003 对应四项激励的“激励统计/排行”场景。持 incentive:stats:view/rank:view会看分类统计/客户排行/个人排行/阅读排行；导出。它服务于“四项服务佐证化：上传/计分/分享/已读/排行”。

触发之前，前置条件必须成立：incentive:stats:view；person-rank:export 单独码。这条需求相关的功能码是 incentive:view、incentive:stats:view|incentive:rank:view、incentive:read-stats、incentive:read-ranking:view、incentive:stats:view、person-rank:export；数据范围按 7 档 + 分享制 + 客户可见；对象授权按客户/分类/附件/分享对象。

系统收到请求后，依次完成：先分类统计按分类树聚合；接着客户排行/个人排行按范围/分享口径；最后阅读统计按月聚合（LIMIT 100）。完成后，返回统计表/排行/导出；无权限 403。

数据上，涉及表按人工核对是 3 张：biz_incentive_record、biz_incentive_read、biz_incentive_category。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，无。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。100人上限 DEC-003；个人排行口径 DEC-004。

代码入口是 IncentiveStatsService.computeScoreboard/monthlyReadAggregate；stats.vue。按当前映射，这条场景对应 6 个接口，例如 GET /api/incentive/score/customer/{customerId}、GET /api/incentive/scoreboard、GET /api/incentive/ranking。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-incentive-S05、REQ-AIGICRM-incentive-S04；场景是 INC-03；功能点是 incentive.stats、incentive.readStats、incentive.readRanking、incentive.personRank；接口 6 条；涉及表 3 张；代码锚点 8 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-incentive-S05（4. 排行口径(三处,注意差异)）；REQ-AIGICRM-incentive-S04（3. 分享制可见性(激励模块独立于数据范围体系)） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03 | 功能全景/流程索引，仅作背景 |
| 行为场景 | INC-03（激励统计/排行） | 行为剧本工作簿 场景总表 |
| 功能点 | incentive.stats、incentive.readStats、incentive.readRanking、incentive.personRank | scene_features.yaml（人工核对） |
| 直接接口 | 6 条：/api/incentive/score/customer/{customerId}、/api/incentive/scoreboard、/api/incentive/ranking | 原子级探测 接口动作 |
| 涉及表 | 3 张：biz_incentive_record、biz_incentive_read、biz_incentive_category | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_incentive_record、biz_incentive_grant、biz_incentive_category、biz_incentive_permission | 数据表列（按模块）/人工映射 |
| 代码锚点 | 8 个：aigicrm-backend/src/main/java/com/aigicrm/module/incentive/controller/IncentiveController.java、aigicrm-backend/src/main/java/com/aigicrm/module/incentive/service/IncentiveStatsService.java | feat.yaml anchors |
| 权限码 | incentive:view、incentive:stats:view\|incentive:rank:view、incentive:read-stats、incentive:read-ranking:view、incentive:stats:view、person-rank:export | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-003 激励阅读统计的成员上限、DEC-AIGICRM-004 个人排行规格与当前范围过滤实现不一致 | 场景缺口文本 |
| 相关裁决（背景） | 无 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“incentive:stats:view；person-rank:export 单独码”的前提下，当用户看分类统计/客户排行/个人排行/阅读排行；导出时，系统应当返回统计表/排行/导出；无权限 403。
- 如果用户没有 incentive:view、incentive:stats:view|incentive:rank:view、incentive:read-stats、incentive:read-ranking:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“100人上限 DEC-003；个人排行口径 DEC-004”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-INC-004 激励编辑/删除

REQ-INC-004 对应四项激励的“激励编辑/删除”场景。本人/授权 can_edit/can_delete会编辑记录/分享开关；删除记录；移除附件。它服务于“四项服务佐证化：上传/计分/分享/已读/排行”。

触发之前，前置条件必须成立：incentive:view + 本人/admin/can_edit/can_delete；新附件须本人上传。这条需求相关的功能码是 incentive:view；数据范围按 7 档 + 分享制 + 客户可见；对象授权按客户/分类/附件/分享对象。

系统收到请求后，依次完成：先编辑他人不可改 shared；接着附件移除解绑并重算积分/统计缓存；最后删除软删+清理已读+回收站。完成后，成功刷新/重算；越权 403。

数据上，涉及表按人工核对是 3 张：biz_incentive_record、biz_incentive_read、biz_file。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，文件的biz_file.deleted从0到1；激励记录的biz_incentive_record.deleted从0到1；激励记录的biz_incentive_record.shared从0到1。消息方面，无。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。附件重算运行态未测。

代码入口是 IncentiveService.updateRecord/deleteRecord；FileMutationService。按当前映射，这条场景对应 3 个接口，例如 PUT /api/incentive/records/{id}、POST /api/incentive/records/{id}/remove-file、DELETE /api/incentive/records/{id}。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-incentive-S02、REQ-AIGICRM-incentive-S06；场景是 INC-04；功能点是 incentive.recordEdit、incentive.recordDelete；接口 3 条；涉及表 3 张；代码锚点 2 个。静态一致（L2）；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-incentive-S02（2. 分值与佐证）；REQ-AIGICRM-incentive-S06（5. 阅读跟踪） | links.yaml：REQ ↔ FEAT |
| 总览条款 | — | 功能全景/流程索引，仅作背景 |
| 行为场景 | INC-04（激励编辑/删除） | 行为剧本工作簿 场景总表 |
| 功能点 | incentive.recordEdit、incentive.recordDelete | scene_features.yaml（人工核对） |
| 直接接口 | 3 条：/api/incentive/records/{id}、/api/incentive/records/{id}/remove-file、/api/incentive/records/{id} | 原子级探测 接口动作 |
| 涉及表 | 3 张：biz_incentive_record、biz_incentive_read、biz_file | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_incentive_record、biz_incentive_grant、biz_incentive_category、biz_incentive_permission | 数据表列（按模块）/人工映射 |
| 代码锚点 | 2 个：aigicrm-miniprogram/pages/incentive/detail/index.js、aigicrm-miniprogram/pages/incentive/index.js | feat.yaml anchors |
| 权限码 | incentive:view | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | 无 | decisions.yaml affected |
| 核对结论 | 静态一致（L2）；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“incentive:view + 本人/admin/can_edit/can_delete；新附件须本人上传”的前提下，当用户编辑记录/分享开关；删除记录；移除附件时，系统应当成功刷新/重算；越权 403。
- 如果用户没有 incentive:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“附件重算运行态未测”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

### 3.7 提醒管理

提醒模块把到期、开票、分享等业务事件物化成待办，要求可去重、可处理、可清理，不能留下死提醒。

#### REQ-REM-001 提醒列表/角标

REQ-REM-001 对应提醒管理的“提醒列表/角标”场景。持 reminder:view 的人会打开提醒列表，按类型/负责人/部门筛选；看角标。它服务于“提醒是业务事件的待办，不是独立消息中心”。

触发之前，前置条件必须成立：reminder:view；负责人数据范围。这条需求相关的功能码是 reminder:view；数据范围按 7 档 + 提醒接收人/分享对象；对象授权按接收人/客户/分享。

系统收到请求后，依次完成：先六类提醒（到期/开票超期/从未开票/三类分享）；接着列表/详情/角标同口径；最后去重键防重。完成后，返回提醒列表/计数；越权 403。

数据上，涉及表按人工核对是 1 张：biz_reminder。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，列表/角标；无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。定时/运行态未测。

代码入口是 ReminderController；ReminderService.page/expiringPage；reminder/index.vue。按当前映射，这条场景对应 3 个接口，例如 GET /api/reminder/expiring-list、GET /api/reminder/list、GET /api/reminder/pending-count。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-reminder-S02、REQ-AIGICRM-reminder-S01、REQ-AIGICRM-customer-lifecycle-S06；场景是 REM-01；功能点是 reminder.list、reminder.notification；接口 3 条；涉及表 1 张；代码锚点 5 个。静态一致（L2）；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-reminder-S02（2. 物化与去重(09-24 统一判据)）；REQ-AIGICRM-reminder-S01（1. 提醒类型(六种)）；REQ-AIGICRM-customer-lifecycle-S06（5. 每日凌晨检查(2:00,CustomerExpireTask)） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-requirements-S04 | 功能全景/流程索引，仅作背景 |
| 行为场景 | REM-01（提醒列表/角标） | 行为剧本工作簿 场景总表 |
| 功能点 | reminder.list、reminder.notification | scene_features.yaml（人工核对） |
| 直接接口 | 3 条：/api/reminder/expiring-list、/api/reminder/list、/api/reminder/pending-count | 原子级探测 接口动作 |
| 涉及表 | 1 张：biz_reminder | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_reminder | 数据表列（按模块）/人工映射 |
| 代码锚点 | 5 个：aigicrm-backend/src/main/java/com/aigicrm/module/reminder/controller/ReminderController.java、aigicrm-backend/src/main/java/com/aigicrm/module/reminder/service/ReminderService.java | feat.yaml anchors |
| 权限码 | reminder:view | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-015 七档业务范围与代码映射 | decisions.yaml affected |
| 核对结论 | 静态一致（L2）；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“reminder:view；负责人数据范围”的前提下，当用户打开提醒列表，按类型/负责人/部门筛选；看角标时，系统应当返回提醒列表/计数；越权 403。
- 如果用户没有 reminder:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“定时/运行态未测”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-REM-002 提醒处理/删除

REQ-REM-002 对应提醒管理的“提醒处理/删除”场景。提醒可见人会标记完成/删除提醒。它服务于“提醒是业务事件的待办，不是独立消息中心”。

触发之前，前置条件必须成立：reminder:view；assertVisible 防猜 ID。这条需求相关的功能码是 reminder:view；数据范围按 7 档 + 提醒接收人/分享对象；对象授权按接收人/客户/分享。

系统收到请求后，依次完成：先process 仅 pending；接着processed 幂等；然后删除进回收站；最后清理死 pending。完成后，成功刷新列表/角标；重复处理幂等。

数据上，涉及表按人工核对是 1 张：biz_reminder。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，无。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。死 pending 清理运行态未测。

代码入口是 ReminderService.process/delete；ReminderController。按当前映射，这条场景对应 3 个接口，例如 GET /api/reminder/{id}、POST /api/reminder/{id}/process、DELETE /api/reminder/{id}。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-reminder-S03、REQ-AIGICRM-finance-S04、REQ-AIGICRM-reminder-S05；场景是 REM-02；功能点是 reminder.process；接口 3 条；涉及表 1 张；代码锚点 1 个。静态一致（L2）；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-reminder-S03（3. 跟进语义）；REQ-AIGICRM-finance-S04（4. 与提醒的联动）；REQ-AIGICRM-reminder-S05（5. 可见性） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-invariants-S06 | 功能全景/流程索引，仅作背景 |
| 行为场景 | REM-02（提醒处理/删除） | 行为剧本工作簿 场景总表 |
| 功能点 | reminder.process | scene_features.yaml（人工核对） |
| 直接接口 | 3 条：/api/reminder/{id}、/api/reminder/{id}/process、/api/reminder/{id} | 原子级探测 接口动作 |
| 涉及表 | 1 张：biz_reminder | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_reminder | 数据表列（按模块）/人工映射 |
| 代码锚点 | 1 个：aigicrm-miniprogram/pages/reminder/index.js | feat.yaml anchors |
| 权限码 | reminder:view | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | 无 | decisions.yaml affected |
| 核对结论 | 静态一致（L2）；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“reminder:view；assertVisible 防猜 ID”的前提下，当用户标记完成/删除提醒时，系统应当成功刷新列表/角标；重复处理幂等。
- 如果用户没有 reminder:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“死 pending 清理运行态未测”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-REM-003 提醒生成/去重

REQ-REM-003 对应提醒管理的“提醒生成/去重”场景。系统任务/业务事件会客户到期/开票/分享事件触发，物化提醒。它服务于“提醒是业务事件的待办，不是独立消息中心”。

触发之前，前置条件必须成立：系统任务；业务事务后置。这条需求相关的功能码是 reminder:view、reminder:ensure、system:task:run；数据范围按 7 档 + 提醒接收人/分享对象；对象授权按接收人/客户/分享。

系统收到请求后，依次完成：先按统一业务键去重；接着到期 30 天含边界；然后财务变化清旧提醒/重建；最后分享生成 share_to。完成后，生成/清理提醒；失败记日志。

数据上，涉及表按人工核对是 2 张：biz_reminder、biz_customer。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，客户的biz_customer.status从normal到warning。消息方面，提醒列表/角标；无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。定时任务/运行态未测；360/365 文档冲突。

代码入口是 CustomerExpireTask；ReminderService；CustomerFinanceService。按当前映射，这条场景对应 3 个接口，例如 GET /api/reminder/expiring-list、POST /api/reminder/ensure-expiring、POST /api/system/task/check-expire。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-reminder-S01、REQ-AIGICRM-customer-lifecycle-S06、REQ-AIGICRM-reminder-S02；场景是 REM-03；功能点是 reminder.expiring、reminder.notification；接口 3 条；涉及表 2 张；代码锚点 5 个。静态部分：待运行/未决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-reminder-S01（1. 提醒类型(六种)）；REQ-AIGICRM-customer-lifecycle-S06（5. 每日凌晨检查(2:00,CustomerExpireTask)）；REQ-AIGICRM-reminder-S02（2. 物化与去重(09-24 统一判据)） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-requirements-S05 | 功能全景/流程索引，仅作背景 |
| 行为场景 | REM-03（提醒生成/去重） | 行为剧本工作簿 场景总表 |
| 功能点 | reminder.expiring、reminder.notification | scene_features.yaml（人工核对） |
| 直接接口 | 3 条：/api/reminder/expiring-list、/api/reminder/ensure-expiring、/api/system/task/check-expire | 原子级探测 接口动作 |
| 涉及表 | 2 张：biz_reminder、biz_customer | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_reminder | 数据表列（按模块）/人工映射 |
| 代码锚点 | 5 个：aigicrm-backend/src/main/java/com/aigicrm/module/reminder/controller/ReminderController.java、aigicrm-backend/src/main/java/com/aigicrm/module/reminder/service/ReminderService.java | feat.yaml anchors |
| 权限码 | reminder:view、reminder:ensure、system:task:run | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-013 客户保护期规则 | decisions.yaml affected |
| 核对结论 | 静态部分：待运行/未决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“系统任务；业务事务后置”的前提下，当用户客户到期/开票/分享事件触发，物化提醒时，系统应当生成/清理提醒；失败记日志。
- 如果用户没有 reminder:view、reminder:ensure、system:task:run 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“定时任务/运行态未测；360/365 文档冲突”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

### 3.8 审批管理

审批模块是一条通用工作流：提交时定节点，节点上通过或驳回，末节点执行领域动作并留审计。claim、transfer、extend、storage 都走这条链。

#### REQ-APR-001 提交审批

REQ-APR-001 对应审批管理的“提交审批”场景。申请人（持 approval:view + 业务码）会在客户/公海/存储入口发起 claim/transfer/extend/storage。它服务于“审批闭环：提交→节点→通过/驳回→执行→审计”。

触发之前，前置条件必须成立：approval:view + 业务码；客户/池/接收人校验；storage 资格。这条需求相关的功能码是 approval:view；数据范围按 7 档 + 节点参与（我的/我发起）；对象授权按审批节点参与。

系统收到请求后，依次完成：先normalize 类型；接着校验业务；然后取号 P2026-NNN；再创建 reviewing；随后实例化节点；最后当前节点 pending。完成后，成功返回提交成功；类型不支持/无权限/客户不合法 400/403。

数据上，涉及表按人工核对是 4 张：biz_approval、biz_approval_node、biz_approval_flow、biz_approval_config。其中 2 张也能从实体字段索引反查到；其余按代码复核。状态方面，公海池的biz_sea_pool.status从available到pending_approval。消息方面，审批人待办（无站内信/推送）；申请人看状态。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。审批空范围 P1 DEC-024；无审批消息。

代码入口是 ApprovalController.java:44；ApprovalService.submit:261；validateClaimSubmit/validateTransferSubmit；BizApproval/Node。按当前映射，这条场景对应 1 个接口，例如 POST /api/approval/submit。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-approval-S01、REQ-AIGICRM-approval-S02、REQ-AIGICRM-approval-S05；场景是 APR-01；功能点是 approval.submit；接口 1 条；涉及表 4 张；代码锚点 7 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-approval-S01（1. 单据模型）；REQ-AIGICRM-approval-S02（2. 审批流解析(提交时定节点)）；REQ-AIGICRM-approval-S05（4.1 storage 存储空间申请(D1=A 2026-10-18)） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-requirements-S04 | 功能全景/流程索引，仅作背景 |
| 行为场景 | APR-01（提交审批） | 行为剧本工作簿 场景总表 |
| 功能点 | approval.submit | scene_features.yaml（人工核对） |
| 直接接口 | 1 条：/api/approval/submit | 原子级探测 接口动作 |
| 涉及表 | 4 张：biz_approval、biz_approval_node、biz_approval_flow | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_approval、biz_approval_config、biz_approval_flow、biz_approval_node | 数据表列（按模块）/人工映射 |
| 代码锚点 | 7 个：aigicrm-backend/src/main/java/com/aigicrm/module/approval/entity/BizApproval.java、aigicrm-backend/src/main/java/com/aigicrm/module/approval/entity/BizApprovalNode.java | feat.yaml anchors |
| 权限码 | approval:view | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-024 审批空范围下列表/统计可能失去过滤 | 场景缺口文本 |
| 相关裁决（背景） | 无 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“approval:view + 业务码；客户/池/接收人校验；storage 资格”的前提下，当用户在客户/公海/存储入口发起 claim/transfer/extend/storage时，系统应当成功返回提交成功；类型不支持/无权限/客户不合法 400/403。
- 如果用户没有 approval:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“审批空范围 P1 DEC-024；无审批消息”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-APR-002 审批列表/详情

REQ-APR-002 对应审批管理的“审批列表/详情”场景。审批人/申请人会看待审批/我发起/全部；打开详情；看节点时间线。它服务于“审批闭环：提交→节点→通过/驳回→执行→审计”。

触发之前，前置条件必须成立：approval:view；数据范围；详情需申请人/节点审批人/范围内。这条需求相关的功能码是 approval:view；数据范围按 7 档 + 节点参与（我的/我发起）；对象授权按审批节点参与。

系统收到请求后，依次完成：先列表按 scope+本人参与过滤；接着详情 canViewApproval；最后节点状态/当前审批人。完成后，返回列表/详情/计数；越权 404/403。

数据上，涉及表按人工核对是 2 张：biz_approval、biz_approval_node。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，待审批计数；无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。空范围列表 fail-open P1 DEC-024；列表/详情一致性待运行。

代码入口是 ApprovalController.java:/list,/statistics,/{id}；ApprovalService.page/applyDataScope/canViewApproval。按当前映射，这条场景对应 3 个接口，例如 GET /api/approval/list、GET /api/approval/{id}、GET /api/approval/statistics。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-approval-S01、REQ-AIGICRM-approval-S07、REQ-AIGICRM-approval-S03；场景是 APR-02；功能点是 approval.list、approval.detail；接口 3 条；涉及表 2 张；代码锚点 6 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-approval-S01（1. 单据模型）；REQ-AIGICRM-approval-S07（6. 数据范围）；REQ-AIGICRM-approval-S03（3. 审批人操作） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-file-center-S04 | 功能全景/流程索引，仅作背景 |
| 行为场景 | APR-02（审批列表/详情） | 行为剧本工作簿 场景总表 |
| 功能点 | approval.list、approval.detail | scene_features.yaml（人工核对） |
| 直接接口 | 3 条：/api/approval/list、/api/approval/{id}、/api/approval/statistics | 原子级探测 接口动作 |
| 涉及表 | 2 张：biz_approval、biz_approval_node | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_approval、biz_approval_config、biz_approval_flow、biz_approval_node | 数据表列（按模块）/人工映射 |
| 代码锚点 | 6 个：aigicrm-backend/src/main/java/com/aigicrm/module/approval/controller/ApprovalController.java、aigicrm-backend/src/main/java/com/aigicrm/module/approval/service/ApprovalService.java | feat.yaml anchors |
| 权限码 | approval:view | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-024 审批空范围下列表/统计可能失去过滤 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-015 七档业务范围与代码映射 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“approval:view；数据范围；详情需申请人/节点审批人/范围内”的前提下，当用户看待审批/我发起/全部；打开详情；看节点时间线时，系统应当返回列表/详情/计数；越权 404/403。
- 如果用户没有 approval:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“空范围列表 fail-open P1 DEC-024；列表/详情一致性待运行”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-APR-003 审批通过

REQ-APR-003 对应审批管理的“审批通过”场景。当前节点审批人会打开待审批→填意见→通过（可调延期天数）。它服务于“审批闭环：提交→节点→通过/驳回→执行→审计”。

触发之前，前置条件必须成立：节点审批人匹配；条件更新 pending→approved；申请人不得自审。这条需求相关的功能码是 approval:approve；数据范围按 7 档 + 节点参与（我的/我发起）；对象授权按审批节点参与。

系统收到请求后，依次完成：先阶段内 ANY/ALL；接着阶段完成激活下一阶段；然后末节点 finalize；最后执行 claim/transfer/extend/storage。完成后，成功刷新；重复处理 400“该审批已处理”；越权 403。

数据上，涉及表按人工核对是 2 张：biz_approval、biz_approval_node。其中 2 张也能从实体字段索引反查到；其余按代码复核。状态方面，公海池的biz_sea_pool.status从pending_approval到claimed；审批单的biz_approval.status从reviewing到approved；审批节点的biz_approval_node.status从pending到approved。消息方面，执行结果：改 owner/claim_date/quota；无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。执行动作/运行态未测；空范围风险。

代码入口是 ApprovalService.approve:639；advanceApproval；finalizeApproval；applyApprovalAction。按当前映射，这条场景对应 1 个接口，例如 POST /api/approval/{id}/approve。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-approval-S02、REQ-AIGICRM-approval-S03、REQ-AIGICRM-approval-S05；场景是 APR-03；功能点是 approval.approve；接口 1 条；涉及表 2 张；代码锚点 6 个。静态部分：待运行/未决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-approval-S02（2. 审批流解析(提交时定节点)）；REQ-AIGICRM-approval-S03（3. 审批人操作）；REQ-AIGICRM-approval-S05（4.1 storage 存储空间申请(D1=A 2026-10-18)） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-requirements-S04 | 功能全景/流程索引，仅作背景 |
| 行为场景 | APR-03（审批通过） | 行为剧本工作簿 场景总表 |
| 功能点 | approval.approve | scene_features.yaml（人工核对） |
| 直接接口 | 1 条：/api/approval/{id}/approve | 原子级探测 接口动作 |
| 涉及表 | 2 张：biz_approval、biz_approval_node | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_approval、biz_approval_config、biz_approval_flow、biz_approval_node | 数据表列（按模块）/人工映射 |
| 代码锚点 | 6 个：aigicrm-backend/src/main/java/com/aigicrm/module/approval/controller/ApprovalController.java、aigicrm-backend/src/main/java/com/aigicrm/module/approval/service/ApprovalService.java | feat.yaml anchors |
| 权限码 | approval:approve | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | 无 | decisions.yaml affected |
| 核对结论 | 静态部分：待运行/未决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“节点审批人匹配；条件更新 pending→approved；申请人不得自审”的前提下，当用户打开待审批→填意见→通过（可调延期天数）时，系统应当成功刷新；重复处理 400“该审批已处理”；越权 403。
- 如果用户没有 approval:approve 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“执行动作/运行态未测；空范围风险”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-APR-004 驳回/转交/超时

REQ-APR-004 对应审批管理的“驳回/转交/超时”场景。审批人/管理员会驳回（填意见）；管理员转交节点；超时任务解锁。它服务于“审批闭环：提交→节点→通过/驳回→执行→审计”。

触发之前，前置条件必须成立：节点审批人；approval:reject；approval:transfer（管理员）。这条需求相关的功能码是 approval:transfer、approval:reject、system:task:run；数据范围按 7 档 + 节点参与（我的/我发起）；对象授权按审批节点参与。

系统收到请求后，依次完成：先驳回；接着节点/整单 rejected；然后作废其他 pending/waiting；再释放 claim 锁；随后转交改 approver；最后超时释放池行+作废 claim。完成后，成功刷新；重复操作 400；越权 403。

数据上，涉及表按人工核对是 2 张：biz_approval、biz_approval_node。其中 2 张也能从实体字段索引反查到；其余按代码复核。状态方面，公海池的biz_sea_pool.status从pending_approval到claimed；公海池的biz_sea_pool.status从pending_approval到available；审批单的biz_approval.status从reviewing到approved。消息方面，申请人看驳回；无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。超时/并发运行态未测。

代码入口是 ApprovalService.reject:816/transferNode:603；CustomerExpireTask 超时。按当前映射，这条场景对应 3 个接口，例如 PUT /api/approval/{id}/nodes/{nodeId}/transfer、POST /api/approval/{id}/reject、POST /api/system/task/check-expire。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-approval-S02、REQ-AIGICRM-approval-S03、REQ-AIGICRM-approval-S05；场景是 APR-04；功能点是 approval.reject、approval.approve；接口 3 条；涉及表 2 张；代码锚点 6 个。静态一致（L2）；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-approval-S02（2. 审批流解析(提交时定节点)）；REQ-AIGICRM-approval-S03（3. 审批人操作）；REQ-AIGICRM-approval-S05（4.1 storage 存储空间申请(D1=A 2026-10-18)） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-requirements-S04 | 功能全景/流程索引，仅作背景 |
| 行为场景 | APR-04（驳回/转交/超时） | 行为剧本工作簿 场景总表 |
| 功能点 | approval.reject、approval.approve | scene_features.yaml（人工核对） |
| 直接接口 | 3 条：/api/approval/{id}/nodes/{nodeId}/transfer、/api/approval/{id}/reject、/api/system/task/check-expire | 原子级探测 接口动作 |
| 涉及表 | 2 张：biz_approval、biz_approval_node | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_approval、biz_approval_config、biz_approval_flow、biz_approval_node | 数据表列（按模块）/人工映射 |
| 代码锚点 | 6 个：aigicrm-backend/src/main/java/com/aigicrm/module/approval/controller/ApprovalController.java、aigicrm-backend/src/main/java/com/aigicrm/module/approval/service/ApprovalService.java | feat.yaml anchors |
| 权限码 | approval:transfer、approval:reject、system:task:run | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | 无 | decisions.yaml affected |
| 核对结论 | 静态一致（L2）；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“节点审批人；approval:reject；approval:transfer（管理员）”的前提下，当用户驳回（填意见）；管理员转交节点；超时任务解锁时，系统应当成功刷新；重复操作 400；越权 403。
- 如果用户没有 approval:transfer、approval:reject、system:task:run 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“超时/并发运行态未测”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-APR-005 审批消息/待办

REQ-APR-005 对应审批管理的“审批消息/待办”场景。审批人/申请人会查看待审批/我发起；工作台待审批计数。它服务于“审批闭环：提交→节点→通过/驳回→执行→审计”。

触发之前，前置条件必须成立：approval:view；数据范围。这条需求相关的功能码是 approval:view、reminder:view；数据范围按 7 档 + 节点参与（我的/我发起）；对象授权按审批节点参与。

系统收到请求后，依次完成：先当前代码只创建 pending 节点；接着审批人靠列表/工作台计数发现；最后WS 只做权限刷新。完成后，返回待审批列表/计数；无站内信/推送。

数据上，涉及表按人工核对是 2 张：biz_approval、biz_approval_node。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，GAP：无审批站内信/推送；无“审批人消息”实体。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。若需求要求审批消息，这是缺失功能。

代码入口是 ApprovalService.submit/instantiateApprovalNodes；ApprovalController.statistics；WS PermEpochService。按当前映射，这条场景对应 3 个接口，例如 GET /api/approval/list、GET /api/approval/statistics、GET /api/reminder/pending-count。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-approval-S01、REQ-AIGICRM-approval-S07、REQ-AIGICRM-approval-S03；场景是 APR-05；功能点是 approval.list、approval.detail；接口 3 条；涉及表 2 张；代码锚点 6 个。静态部分：待运行/未决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-approval-S01（1. 单据模型）；REQ-AIGICRM-approval-S07（6. 数据范围）；REQ-AIGICRM-approval-S03（3. 审批人操作） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-file-center-S04 | 功能全景/流程索引，仅作背景 |
| 行为场景 | APR-05（审批消息/待办） | 行为剧本工作簿 场景总表 |
| 功能点 | approval.list、approval.detail | scene_features.yaml（人工核对） |
| 直接接口 | 3 条：/api/approval/list、/api/approval/statistics、/api/reminder/pending-count | 原子级探测 接口动作 |
| 涉及表 | 2 张：biz_approval、biz_approval_node | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_approval、biz_approval_config、biz_approval_flow、biz_approval_node | 数据表列（按模块）/人工映射 |
| 代码锚点 | 6 个：aigicrm-backend/src/main/java/com/aigicrm/module/approval/controller/ApprovalController.java、aigicrm-backend/src/main/java/com/aigicrm/module/approval/service/ApprovalService.java | feat.yaml anchors |
| 权限码 | approval:view、reminder:view | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-015 七档业务范围与代码映射、DEC-AIGICRM-024 审批空范围下列表/统计可能失去过滤 | decisions.yaml affected |
| 核对结论 | 静态部分：待运行/未决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“approval:view；数据范围”的前提下，当用户查看待审批/我发起；工作台待审批计数时，系统应当返回待审批列表/计数；无站内信/推送。
- 如果用户没有 approval:view、reminder:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“若需求要求审批消息，这是缺失功能”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

### 3.9 公海管理

公海模块负责客户回收与再分配：释放入池、池内可见、捞取申请、审批通过后归属生效。

#### REQ-SEA-001 公海池/捞取

REQ-SEA-001 对应公海管理的“公海池/捞取”场景。持 sea:view/claim 的人会筛选池/部门/行业/状态；看卡；点“捞取”申请。它服务于“公海回收：释放→池→捞取审批→再分配”。

触发之前，前置条件必须成立：sea:view；池级 claim 权限；客户可见；池 available。这条需求相关的功能码是 approval:view、sea:view；数据范围按 7 档 + 池级 claim 授权；对象授权按池级授权 + 池行锁。

系统收到请求后，依次完成：先原子锁 available；接着pending_approval；然后提交 claim 审批；最后通过改 owner/claim_date/180天/清零延期。完成后，成功提示“已提交”；池行审批中；审批人待办；驳回/超时回 available。

数据上，涉及表按人工核对是 2 张：biz_sea_pool、biz_sea_config。其中 1 张也能从实体字段索引反查到；其余按代码复核。状态方面，客户的biz_customer.status从warning到expired；客户的biz_customer.status从expired到sea；公海池的biz_sea_pool.status从available到pending_approval。消息方面，审批人待办；无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。审批空范围 P1；捞取锁超时运行态未测。

代码入口是 SeaController/SeaService；ApprovalService.validateClaimSubmit；sea/index.vue。按当前映射，这条场景对应 3 个接口，例如 POST /api/approval/submit、GET /api/sea/list、GET /api/sea/claim-records。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-invariants-S03、REQ-AIGICRM-system-admin-S05、REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S06；场景是 SEA-01；功能点是 sea.list、sea.claim；接口 3 条；涉及表 2 张；代码锚点 10 个。静态部分：待运行/未决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-invariants-S03（INV-02 客户三态与终态保护）；REQ-AIGICRM-system-admin-S05（4.1 回收站(已删除客户/已删除人员,2026-10-18)）；REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S06（四、明确不改（U，防顺手重构）） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-requirements-S04 | 功能全景/流程索引，仅作背景 |
| 行为场景 | SEA-01（公海池/捞取） | 行为剧本工作簿 场景总表 |
| 功能点 | sea.list、sea.claim | scene_features.yaml（人工核对） |
| 直接接口 | 3 条：/api/approval/submit、/api/sea/list、/api/sea/claim-records | 原子级探测 接口动作 |
| 涉及表 | 2 张：biz_sea_pool、biz_sea_config | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_sea_config、biz_sea_pool、biz_sea_config_region、biz_sea_config_scope | 数据表列（按模块）/人工映射 |
| 代码锚点 | 10 个：aigicrm-backend/src/main/java/com/aigicrm/module/sea/controller/SeaController.java、aigicrm-backend/src/main/java/com/aigicrm/module/sea/service/SeaService.java | feat.yaml anchors |
| 权限码 | approval:view、sea:view | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-030 归档客户手动释放入公海 | decisions.yaml affected |
| 核对结论 | 静态部分：待运行/未决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“sea:view；池级 claim 权限；客户可见；池 available”的前提下，当用户筛选池/部门/行业/状态；看卡；点“捞取”申请时，系统应当成功提示“已提交”；池行审批中；审批人待办；驳回/超时回 available。
- 如果用户没有 approval:view、sea:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“审批空范围 P1；捞取锁超时运行态未测”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-SEA-002 释放入海

REQ-SEA-002 对应公海管理的“释放入海”场景。客户可编辑人会点释放→确认。它服务于“公海回收：释放→池→捞取审批→再分配”。

触发之前，前置条件必须成立：customer:edit；池配置有效；无在途审批。这条需求相关的功能码是 customer:edit、sea:view；数据范围按 7 档 + 池级 claim 授权；对象授权按池级授权 + 池行锁。

系统收到请求后，依次完成：先加池行 available；接着客户 status sea；最后清理分享/待办。完成后，成功提示；公海出现。

数据上，涉及表按人工核对是 3 张：biz_customer、biz_customer_event、biz_sea_pool。其中 1 张也能从实体字段索引反查到；其余按代码复核。状态方面，客户的biz_customer.status从warning到expired；客户的biz_customer.status从expired到sea。消息方面，无。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。归档释放 DEC-030 open。

代码入口是 CustomerController release；SeaService.addToSea。按当前映射，这条场景对应 2 个接口，例如 POST /api/customer/{id}/release、GET /api/sea/list。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-customer-lifecycle-S07、REQ-AIGICRM-customer-lifecycle-S10、REQ-AIGICRM-approval-S04；场景是 SEA-02；功能点是 customer.release、sea.list；接口 2 条；涉及表 3 张；代码锚点 9 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-customer-lifecycle-S07（6. 公海池）；REQ-AIGICRM-customer-lifecycle-S10（9. 编辑边界）；REQ-AIGICRM-approval-S04（4. 审批通过后的执行动作(applyApprovalAction)） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-requirements-S04 | 功能全景/流程索引，仅作背景 |
| 行为场景 | SEA-02（释放入海） | 行为剧本工作簿 场景总表 |
| 功能点 | customer.release、sea.list | scene_features.yaml（人工核对） |
| 直接接口 | 2 条：/api/customer/{id}/release、/api/sea/list | 原子级探测 接口动作 |
| 涉及表 | 3 张：biz_customer、biz_customer_event、biz_sea_pool | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_sea_config、biz_sea_pool、biz_sea_config_region、biz_sea_config_scope | 数据表列（按模块）/人工映射 |
| 代码锚点 | 9 个：aigicrm-backend/src/main/java/com/aigicrm/module/customer/controller/CustomerController.java、aigicrm-backend/src/main/java/com/aigicrm/module/customer/service/CustomerWriteService.java | feat.yaml anchors |
| 权限码 | customer:edit、sea:view | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-030 归档客户手动释放入公海 | 场景缺口文本 |
| 相关裁决（背景） | 无 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“customer:edit；池配置有效；无在途审批”的前提下，当用户点释放→确认时，系统应当成功提示；公海出现。
- 如果用户没有 customer:edit、sea:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“归档释放 DEC-030 open”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-SEA-003 公海配置

REQ-SEA-003 对应公海管理的“公海配置”场景。管理员/持 sea:config:edit会建池/编辑可见部门/人员/领取/编辑/删除/导入。它服务于“公海回收：释放→池→捞取审批→再分配”。

触发之前，前置条件必须成立：sea:config:view/edit；池级授权。这条需求相关的功能码是 sea:view、sea:import、sea:config:view、sea:config:edit；数据范围按 7 档 + 池级 claim 授权；对象授权按池级授权 + 池行锁。

系统收到请求后，依次完成：先池按办事处配置；接着名称/可见主体 UI 必填；然后服务端 create 未等价校验；最后变更推 epoch。完成后，成功刷新配置；非法 400；无权限 403。

数据上，涉及表按人工核对是 4 张：biz_sea_config、biz_sea_config_region、biz_sea_config_scope、biz_sea_pool。其中 1 张也能从实体字段索引反查到；其余按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，无。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。配置 API 弱 DEC-007；注释 admin 恒有 vs 代码。

代码入口是 SeaConfigService；SeaConfigManager.vue。按当前映射，这条场景对应 8 个接口，例如 DELETE /api/sea/pool/{id}、POST /api/sea/import、GET /api/sea/configs。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-customer-lifecycle-S07、REQ-AIGICRM-invariants-S03、REQ-AIGICRM-system-admin-S05；场景是 SEA-03；功能点是 sea.config、sea.edit、sea.import、sea.delete；接口 8 条；涉及表 4 张；代码锚点 17 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-customer-lifecycle-S07（6. 公海池）；REQ-AIGICRM-invariants-S03（INV-02 客户三态与终态保护）；REQ-AIGICRM-system-admin-S05（4.1 回收站(已删除客户/已删除人员,2026-10-18)） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-requirements-S06 | 功能全景/流程索引，仅作背景 |
| 行为场景 | SEA-03（公海配置） | 行为剧本工作簿 场景总表 |
| 功能点 | sea.config、sea.edit、sea.import、sea.delete | scene_features.yaml（人工核对） |
| 直接接口 | 8 条：/api/sea/pool/{id}、/api/sea/import、/api/sea/configs | 原子级探测 接口动作 |
| 涉及表 | 4 张：biz_sea_config、biz_sea_config_region、biz_sea_config_scope | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_sea_config、biz_sea_pool、biz_sea_config_region、biz_sea_config_scope | 数据表列（按模块）/人工映射 |
| 代码锚点 | 17 个：aigicrm-backend/src/main/java/com/aigicrm/module/sea/controller/SeaController.java、aigicrm-backend/src/main/java/com/aigicrm/module/sea/service/SeaConfigService.java | feat.yaml anchors |
| 权限码 | sea:view、sea:import、sea:config:view、sea:config:edit | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-007 公海池配置API校验弱于管理界面 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-008 公海管理员隐式权限注释与执行不一致、DEC-AIGICRM-006 公海编辑与客户编辑权限双门、DEC-AIGICRM-033 客户/公海导入超限后的部分提交 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“sea:config:view/edit；池级授权”的前提下，当用户建池/编辑可见部门/人员/领取/编辑/删除/导入时，系统应当成功刷新配置；非法 400；无权限 403。
- 如果用户没有 sea:view、sea:import、sea:config:view、sea:config:edit 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“配置 API 弱 DEC-007；注释 admin 恒有 vs 代码”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

### 3.10 统计分析

统计模块不生产数据，只负责按与列表同源的范围和口径聚合；口径不一致就是缺陷。

#### REQ-STAT-001 统计页

REQ-STAT-001 对应统计分析的“统计页”场景。持 statistics:view 的人会打开统计页，看分类统计/经营信号/保护期雷达。它服务于“统计口径必须与业务列表同源”。

触发之前，前置条件必须成立：statistics:view；统一客户可见范围。这条需求相关的功能码是 statistics:view；数据范围按 7 档 + 统计口径同列表；对象授权按查询范围（同列表）。

系统收到请求后，依次完成：先按客户范围聚合；接着排除公海/归档；然后过期按 expire_date<今日；最后分类/二级钻取。完成后，返回统计卡/图表/明细；越权 403。

数据上，涉及表按人工核对是 4 张：biz_customer、biz_customer_stage_amount、biz_invoice、biz_reminder。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，无。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。运行态未测；口径分裂风险。

代码入口是 StatisticsQueryService；StatisticsController；statistics/index.vue。按当前映射，这条场景对应 5 个接口，例如 GET /api/statistics/dashboard、GET /api/statistics/daily-stats、GET /api/statistics/weekly-stats。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-finance-S03、REQ-AIGICRM-invariants-S05、REQ-AIGICRM-invariants-S12；场景是 STAT-01；功能点是 statistics.dashboard；接口 5 条；涉及表 4 张；代码锚点 5 个。静态部分：待运行/未决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-finance-S03（3. 与保护期的联动(核心业务规则)）；REQ-AIGICRM-invariants-S05（INV-04 作废不产生效力但留痕）；REQ-AIGICRM-invariants-S12（INV-12 指标口径三处一致） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-visibility-S04 | 功能全景/流程索引，仅作背景 |
| 行为场景 | STAT-01（统计页） | 行为剧本工作簿 场景总表 |
| 功能点 | statistics.dashboard | scene_features.yaml（人工核对） |
| 直接接口 | 5 条：/api/statistics/dashboard、/api/statistics/daily-stats、/api/statistics/weekly-stats | 原子级探测 接口动作 |
| 涉及表 | 4 张：biz_customer、biz_customer_stage_amount、biz_invoice | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_customer、biz_customer_stage_amount、biz_invoice、biz_reminder | 数据表列（按模块）/人工映射 |
| 代码锚点 | 5 个：aigicrm-ui/src/router/index.js、aigicrm-miniprogram/pages/home/index.js | feat.yaml anchors |
| 权限码 | statistics:view | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-015 七档业务范围与代码映射 | decisions.yaml affected |
| 核对结论 | 静态部分：待运行/未决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“statistics:view；统一客户可见范围”的前提下，当用户打开统计页，看分类统计/经营信号/保护期雷达时，系统应当返回统计卡/图表/明细；越权 403。
- 如果用户没有 statistics:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“运行态未测；口径分裂风险”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-STAT-002 客户排行

REQ-STAT-002 对应统计分析的“客户排行”场景。持 statistics:view 的人会看四项服务/客情/六项指标三类排行；导出。它服务于“统计口径必须与业务列表同源”。

触发之前，前置条件必须成立：statistics:view；排行口径按类型。这条需求相关的功能码是 statistics:view；数据范围按 7 档 + 统计口径同列表；对象授权按查询范围（同列表）。

系统收到请求后，依次完成：先四项服务=激励分享制；接着客情/指标=客户可见范围；最后范围外办事处比较限制可见客户。完成后，返回排行/明细/导出；越权 403。

数据上，涉及表按人工核对是 3 张：biz_customer、biz_incentive_record、biz_customer_indicator。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，无。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。三类口径差异需产品确认；运行态未测。

代码入口是 StatisticsQueryService；ScoreService；ranking 页。按当前映射，这条场景对应 1 个接口，例如 GET /api/statistics/customer-rankings。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-invariants-S05；场景是 STAT-02；功能点是 statistics.customerRankings；接口 1 条；涉及表 3 张；代码锚点 2 个。静态一致（L2）；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-invariants-S05（INV-04 作废不产生效力但留痕） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03 | 功能全景/流程索引，仅作背景 |
| 行为场景 | STAT-02（客户排行） | 行为剧本工作簿 场景总表 |
| 功能点 | statistics.customerRankings | scene_features.yaml（人工核对） |
| 直接接口 | 1 条：/api/statistics/customer-rankings | 原子级探测 接口动作 |
| 涉及表 | 3 张：biz_customer、biz_incentive_record、biz_customer_indicator | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_customer、biz_incentive_record、biz_customer_indicator | 数据表列（按模块）/人工映射 |
| 代码锚点 | 2 个：aigicrm-ui/src/router/index.js、aigicrm-miniprogram/pages/ranking/index.js | feat.yaml anchors |
| 权限码 | statistics:view | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | 无 | decisions.yaml affected |
| 核对结论 | 静态一致（L2）；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“statistics:view；排行口径按类型”的前提下，当用户看四项服务/客情/六项指标三类排行；导出时，系统应当返回排行/明细/导出；越权 403。
- 如果用户没有 statistics:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“三类口径差异需产品确认；运行态未测”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-STAT-003 核心客户六项指标

REQ-STAT-003 对应统计分析的“核心客户六项指标”场景。持 statistics:view 的人会看六项指标网格/客户排行。它服务于“统计口径必须与业务列表同源”。

触发之前，前置条件必须成立：statistics:view；客户可见范围。这条需求相关的功能码是 statistics:view；数据范围按 7 档 + 统计口径同列表；对象授权按查询范围（同列表）。

系统收到请求后，依次完成：五项客情指标评分+核心三态（按开票/回款金额门槛，不由五项分数决定）。完成后，返回指标/排名/客户排行。

数据上，涉及表按人工核对是 3 张：biz_customer_indicator、biz_customer、biz_customer_stage_amount。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，无。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。评分/核心判定口径需核对。

代码入口是 CustomerIndicatorService；indicator 页。按当前映射，这条场景对应 2 个接口，例如 GET /api/statistics/indicator-stats、GET /api/statistics/customer-rankings。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-invariants-S05；场景是 STAT-03；功能点是 customer.indicator、statistics.customerRankings；接口 2 条；涉及表 3 张；代码锚点 4 个。静态一致（L2）；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-invariants-S05（INV-04 作废不产生效力但留痕） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03 | 功能全景/流程索引，仅作背景 |
| 行为场景 | STAT-03（核心客户六项指标） | 行为剧本工作簿 场景总表 |
| 功能点 | customer.indicator、statistics.customerRankings | scene_features.yaml（人工核对） |
| 直接接口 | 2 条：/api/statistics/indicator-stats、/api/statistics/customer-rankings | 原子级探测 接口动作 |
| 涉及表 | 3 张：biz_customer_indicator、biz_customer、biz_customer_stage_amount | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_customer_indicator、biz_customer、biz_customer_stage_amount | 数据表列（按模块）/人工映射 |
| 代码锚点 | 4 个：aigicrm-miniprogram/pages/customer/detail/index.js、aigicrm-miniprogram/pages/customer/indicator/index.js | feat.yaml anchors |
| 权限码 | statistics:view | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | 无 | decisions.yaml affected |
| 核对结论 | 静态一致（L2）；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“statistics:view；客户可见范围”的前提下，当用户看六项指标网格/客户排行时，系统应当返回指标/排名/客户排行。
- 如果用户没有 statistics:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“评分/核心判定口径需核对”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

### 3.11 积分管理

积分模块是独立的学分体系，与四项激励分开：录入、网格、排行、导出。

#### REQ-SCORE-001 学分录入

REQ-SCORE-001 对应积分管理的“学分录入”场景。持 score:entry 的人会选人员/大类/产品→打分→保存。它服务于“积分是独立体系：录入/网格/排行”。

触发之前，前置条件必须成立：score:entry；参与者在本模块可见人员集。这条需求相关的功能码是 score:manage、score:view、score:entry；数据范围按 7 档 + 录入组织；对象授权按录入组织/本人。

系统收到请求后，依次完成：先批量写入逐人校验可见范围/积分项/分值；接着upsert；最后排行缓存刷新。完成后，成功刷新网格/排行；越权 403；分值越界 400。

数据上，涉及表按人工核对是 3 张：biz_score_entry、biz_score_item、biz_score_participant。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，无。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。manifest 与主规格排行口径冲突 DEC-025。

代码入口是 ScoreController.java:/grid,/entries/batch；ScoreService；score/entry.vue。按当前映射，这条场景对应 5 个接口，例如 POST /api/score/items、PUT /api/score/items/{id}、DELETE /api/score/items/{id}。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-score-S01、REQ-AIGICRM-score-S02、REQ-AIGICRM-score-S04；场景是 SCORE-01；功能点是 score.entry；接口 5 条；涉及表 3 张；代码锚点 3 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-score-S01（1. 三层模型）；REQ-AIGICRM-score-S02（2. 权限与操作面）；REQ-AIGICRM-score-S04（4. 页面入口） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03 | 功能全景/流程索引，仅作背景 |
| 行为场景 | SCORE-01（学分录入） | 行为剧本工作簿 场景总表 |
| 功能点 | score.entry | scene_features.yaml（人工核对） |
| 直接接口 | 5 条：/api/score/items、/api/score/items/{id}、/api/score/items/{id} | 原子级探测 接口动作 |
| 涉及表 | 3 张：biz_score_entry、biz_score_item、biz_score_participant | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_score_entry、biz_score_item、biz_score_participant | 数据表列（按模块）/人工映射 |
| 代码锚点 | 3 个：aigicrm-backend/src/main/java/com/aigicrm/module/score/controller/ScoreController.java、aigicrm-backend/src/main/java/com/aigicrm/module/score/service/ScoreService.java | feat.yaml anchors |
| 权限码 | score:manage、score:view、score:entry | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-025 积分排行数据范围三份规格口径不一致 | 场景缺口文本 |
| 相关裁决（背景） | 无 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“score:entry；参与者在本模块可见人员集”的前提下，当用户选人员/大类/产品→打分→保存时，系统应当成功刷新网格/排行；越权 403；分值越界 400。
- 如果用户没有 score:manage、score:view、score:entry 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“manifest 与主规格排行口径冲突 DEC-025”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-SCORE-002 学分排行

REQ-SCORE-002 对应积分管理的“学分排行”场景。持 score:view 的人会看个人榜/部门榜；下钻；导出。它服务于“积分是独立体系：录入/网格/排行”。

触发之前，前置条件必须成立：score:view；排行公司级全员（主规格）；导出 score:manage。这条需求相关的功能码是 score:view、score:manage；数据范围按 7 档 + 录入组织；对象授权按录入组织/本人。

系统收到请求后，依次完成：先ranking/dept-members/stats 共用全员聚合；最后网格/录入/导出按可见范围。完成后，返回排行/明细/导出；越权 403。

数据上，涉及表按人工核对是 2 张：biz_score_entry、biz_score_item。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，无。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。manifest 写可见用户、代码公司级（DEC-025）。

代码入口是 ScoreService.ranking；ScoreController；ranking.vue。按当前映射，这条场景对应 4 个接口，例如 GET /api/score/ranking、GET /api/score/ranking/stats、GET /api/score/ranking/dept-members。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-score-S03、REQ-AIGICRM-score-S04；场景是 SCORE-02；功能点是 score.ranking；接口 4 条；涉及表 2 张；代码锚点 6 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-score-S03（3. 可见性口径）；REQ-AIGICRM-score-S04（4. 页面入口） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03 | 功能全景/流程索引，仅作背景 |
| 行为场景 | SCORE-02（学分排行） | 行为剧本工作簿 场景总表 |
| 功能点 | score.ranking | scene_features.yaml（人工核对） |
| 直接接口 | 4 条：/api/score/ranking、/api/score/ranking/stats、/api/score/ranking/dept-members | 原子级探测 接口动作 |
| 涉及表 | 2 张：biz_score_entry、biz_score_item | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_score_entry、biz_score_item、biz_score_participant | 数据表列（按模块）/人工映射 |
| 代码锚点 | 6 个：aigicrm-backend/src/main/java/com/aigicrm/module/score/controller/ScoreController.java、aigicrm-backend/src/main/java/com/aigicrm/module/score/service/ScoreService.java | feat.yaml anchors |
| 权限码 | score:view、score:manage | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-025 积分排行数据范围三份规格口径不一致 | 场景缺口文本 |
| 相关裁决（背景） | 无 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“score:view；排行公司级全员（主规格）；导出 score:manage”的前提下，当用户看个人榜/部门榜；下钻；导出时，系统应当返回排行/明细/导出；越权 403。
- 如果用户没有 score:view、score:manage 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“manifest 写可见用户、代码公司级（DEC-025）”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

### 3.12 系统管理

系统管理管的是组织、人员、角色、岗位、配置、日志和回收站，是权限与数据的源头。

#### REQ-SYS-001 人员管理

REQ-SYS-001 对应系统管理的“人员管理”场景。系统管理员/组织管理员会新增/编辑/删除用户；重置密码；启停；分配角色。它服务于“系统管理：用户/角色/岗位/组织/配置/日志/回收站”。

触发之前，前置条件必须成立：system:user:* 或 system:org:admin；组织边界；admin 目标保护。这条需求相关的功能码是 system:user:view|system:org:admin、system:user:add|system:org:admin、system:user:edit|system:org:admin、system:user:delete|system:org:admin、system:user、system:org:admin；数据范围按 组织边界 + 权限子集 + 集团；对象授权按组织/角色/岗位/用户边界。

系统收到请求后，依次完成：先校验必填/组织/可管理范围/权限子集；接着生成临时密码；然后改密撤销会话；最后写审计。完成后，成功刷新列表；越权 403；非法 400。

数据上，涉及表按人工核对是 6 张：sys_user、sys_user_role、sys_user_org、sys_user_position。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，用户的sys_user.status从1到0。消息方面，审计日志；无业务推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。组织管理员边界/字段校验需运行验证。

代码入口是 SysUserController；SysUserService；OrgAdminService；system/user.vue。按当前映射，这条场景对应 7 个接口，例如 GET /api/system/users/、GET /api/system/users/{id}、POST /api/system/users/。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-system-admin-S01、REQ-AIGICRM-file-center-S05、REQ-AIGICRM-invariants-S11；场景是 SYS-01；功能点是 system.user；接口 7 条；涉及表 6 张；代码锚点 5 个。静态一致（L2）；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-system-admin-S01（1. 管理边界:admin 与组织管理员(orgAdmin)）；REQ-AIGICRM-file-center-S05（3.2 申请资格(不新增权限码)）；REQ-AIGICRM-invariants-S11（INV-11 术语单一出处） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S02；REQ-AIGICRM-requirements-S03 | 功能全景/流程索引，仅作背景 |
| 行为场景 | SYS-01（人员管理） | 行为剧本工作簿 场景总表 |
| 功能点 | system.user | scene_features.yaml（人工核对） |
| 直接接口 | 7 条：/api/system/users/、/api/system/users/{id}、/api/system/users/ | 原子级探测 接口动作 |
| 涉及表 | 6 张：sys_user、sys_user_role、sys_user_org | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | sys_user、sys_config、sys_dept、sys_dict_data | 数据表列（按模块）/人工映射 |
| 代码锚点 | 5 个：aigicrm-backend/src/main/java/com/aigicrm/module/system/controller/SysUserController.java、aigicrm-backend/src/main/java/com/aigicrm/module/system/service/SysUserService.java | feat.yaml anchors |
| 权限码 | system:user:view\|system:org:admin、system:user:add\|system:org:admin、system:user:edit\|system:org:admin、system:user:delete\|system:org:admin、system:user、system:org:admin | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-015 七档业务范围与代码映射 | decisions.yaml affected |
| 核对结论 | 静态一致（L2）；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“system:user:* 或 system:org:admin；组织边界；admin 目标保护”的前提下，当用户新增/编辑/删除用户；重置密码；启停；分配角色时，系统应当成功刷新列表；越权 403；非法 400。
- 如果用户没有 system:user:view|system:org:admin、system:user:add|system:org:admin、system:user:edit|system:org:admin、system:user:delete|system:org:admin 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“组织管理员边界/字段校验需运行验证”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-SYS-002 角色/权限中心

REQ-SYS-002 对应系统管理的“角色/权限中心”场景。系统管理员/授权管理员会建角色；勾功能码/数据范围/文件对象授权；保存。它服务于“系统管理：用户/角色/岗位/组织/配置/日志/回收站”。

触发之前，前置条件必须成立：system:role:*；授权不得超调用者权限子集；admin 授予需 system:role:grant。这条需求相关的功能码是 system:menu:view|system:role:view|system:scope:grant、system:config:view、system:scope:grant、system:role:view、system:role:edit、system:role:add；数据范围按 组织边界 + 权限子集 + 集团；对象授权按组织/角色/岗位/用户边界。

系统收到请求后，依次完成：先保存角色/范围；接着清缓存；然后permEpoch+1；再WS/1s轮询；随后客户端重取；最后文件授权写 biz_file_grant。完成后，成功刷新；越权 403；非法范围 400。

数据上，涉及表按人工核对是 6 张：sys_role、sys_role_menu、sys_role_org、sys_role_rule。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，权限的permEpoch从N到N+1。消息方面，权限变更通知客户端；无业务推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。七档映射 DEC-015；≤1s BLOCKED；MP 撤权不统一。

代码入口是 SysRoleService；PermEpochService；PermissionCacheService；role.vue/PermScopeManager.vue。按当前映射，这条场景对应 11 个接口，例如 GET /api/system/perm-center/meta、GET /api/system/perm-center/preview、GET /api/system/perm-scopes/{roleCode}。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-system-admin-S02、REQ-AIGICRM-visibility-S01、REQ-AIGICRM-approval-S07；场景是 SYS-02；功能点是 system.role、system.permissionMeta；接口 11 条；涉及表 6 张；代码锚点 9 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-system-admin-S02（2. 用户管理规则）；REQ-AIGICRM-visibility-S01（1. 数据范围七档(DataScopeType 有效值, 2026-10-12 核对)）；REQ-AIGICRM-approval-S07（6. 数据范围） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S02；REQ-AIGICRM-requirements-S03 | 功能全景/流程索引，仅作背景 |
| 行为场景 | SYS-02（角色/权限中心） | 行为剧本工作簿 场景总表 |
| 功能点 | system.role、system.permissionMeta | scene_features.yaml（人工核对） |
| 直接接口 | 11 条：/api/system/perm-center/meta、/api/system/perm-center/preview、/api/system/perm-scopes/{roleCode} | 原子级探测 接口动作 |
| 涉及表 | 6 张：sys_role、sys_role_menu、sys_role_org | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | sys_user、sys_config、sys_dept、sys_dict_data | 数据表列（按模块）/人工映射 |
| 代码锚点 | 9 个：aigicrm-backend/src/main/java/com/aigicrm/module/system/controller/SysRoleController.java、aigicrm-backend/src/main/java/com/aigicrm/module/system/service/SysRoleService.java | feat.yaml anchors |
| 权限码 | system:menu:view\|system:role:view\|system:scope:grant、system:config:view、system:scope:grant、system:role:view、system:role:edit、system:role:add | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-015 七档业务范围与代码映射 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-016 权限变化时限 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“system:role:*；授权不得超调用者权限子集；admin 授予需 system:role:grant”的前提下，当用户建角色；勾功能码/数据范围/文件对象授权；保存时，系统应当成功刷新；越权 403；非法范围 400。
- 如果用户没有 system:menu:view|system:role:view|system:scope:grant、system:config:view、system:scope:grant、system:role:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“七档映射 DEC-015；≤1s BLOCKED；MP 撤权不统一”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-SYS-003 组织/部门/集团

REQ-SYS-003 对应系统管理的“组织/部门/集团”场景。系统管理员/组织管理员会维护部门树/集团；绑定组织管理员。它服务于“系统管理：用户/角色/岗位/组织/配置/日志/回收站”。

触发之前，前置条件必须成立：system:dept:*；system:group:*（写仅平台 admin）；集团边界。这条需求相关的功能码是 system:dept:edit|system:dept:add、system:dept:edit、system:dept:edit|system:dept:delete、system:dept:view、system:group:view、system:group:add；数据范围按 组织边界 + 权限子集 + 集团；对象授权按组织/角色/岗位/用户边界。

系统收到请求后，依次完成：先部门树按集团/祖先链过滤；接着删除校验子部门/用户；然后集团单活跃/编码不可改；最后变更清缓存。完成后，成功刷新；跨集团 403；有子部门拒删。

数据上，涉及表按人工核对是 5 张：sys_dept、sys_org_closure、sys_org_admin、sys_group。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，审计；无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。单集团/集团写边界需运行验证。

代码入口是 SysDeptService；SysGroupService；GroupScopeUtil。按当前映射，这条场景对应 11 个接口，例如 GET /api/system/depts/tree、GET /api/system/depts/、POST /api/system/depts/。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-visibility-S02、REQ-AIGICRM-system-admin-S03、REQ-AIGICRM-file-center-S05；场景是 SYS-03；功能点是 system.dept、system.group；接口 11 条；涉及表 5 张；代码锚点 7 个。静态一致（L2）；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-visibility-S02（2. 集团归属链(fail-closed)）；REQ-AIGICRM-system-admin-S03（3. 角色与权限管理）；REQ-AIGICRM-file-center-S05（3.2 申请资格(不新增权限码)） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S01；REQ-AIGICRM-requirements-S02 | 功能全景/流程索引，仅作背景 |
| 行为场景 | SYS-03（组织/部门/集团） | 行为剧本工作簿 场景总表 |
| 功能点 | system.dept、system.group | scene_features.yaml（人工核对） |
| 直接接口 | 11 条：/api/system/depts/tree、/api/system/depts/、/api/system/depts/ | 原子级探测 接口动作 |
| 涉及表 | 5 张：sys_dept、sys_org_closure、sys_org_admin | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | sys_user、sys_config、sys_dept、sys_dict_data | 数据表列（按模块）/人工映射 |
| 代码锚点 | 7 个：aigicrm-backend/src/main/java/com/aigicrm/module/system/controller/SysDeptController.java、aigicrm-backend/src/main/java/com/aigicrm/module/system/service/SysDeptService.java | feat.yaml anchors |
| 权限码 | system:dept:edit\|system:dept:add、system:dept:edit、system:dept:edit\|system:dept:delete、system:dept:view、system:group:view、system:group:add | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | 无 | decisions.yaml affected |
| 核对结论 | 静态一致（L2）；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“system:dept:*；system:group:*（写仅平台 admin）；集团边界”的前提下，当用户维护部门树/集团；绑定组织管理员时，系统应当成功刷新；跨集团 403；有子部门拒删。
- 如果用户没有 system:dept:edit|system:dept:add、system:dept:edit、system:dept:edit|system:dept:delete、system:dept:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“单集团/集团写边界需运行验证”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-SYS-004 岗位/规则

REQ-SYS-004 对应系统管理的“岗位/规则”场景。系统管理员/授权管理员会建岗位；绑定权限规则；配置规则。它服务于“系统管理：用户/角色/岗位/组织/配置/日志/回收站”。

触发之前，前置条件必须成立：system:position:*；system:rule:*；含规则岗位分配需 user:assign。这条需求相关的功能码是 system:rule:view、system:rule:add、system:rule:edit、system:rule:delete、system:position:view、system:position:add；数据范围按 组织边界 + 权限子集 + 集团；对象授权按组织/角色/岗位/用户边界。

系统收到请求后，依次完成：先岗位按集团过滤；接着规则变更清缓存/bump perm_version；最后岗位分配校验目标可见。完成后，成功刷新；越权 403；重复编码 400。

数据上，涉及表按人工核对是 5 张：sys_position、sys_position_role、sys_position_rule、sys_permission_rule。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，权限版本失效；无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。规则/岗位运行态未测。

代码入口是 SysPositionService；SysPermissionRuleService；position.vue。按当前映射，这条场景对应 11 个接口，例如 GET /api/system/rules/、POST /api/system/rules/、PUT /api/system/rules/{id}。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-system-admin-S04、REQ-AIGICRM-system-admin-S02；场景是 SYS-04；功能点是 system.position、system.rule；接口 11 条；涉及表 5 张；代码锚点 8 个。静态一致（L2）；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-system-admin-S04（4. 岗位/组织/配置/字典/日志）；REQ-AIGICRM-system-admin-S02（2. 用户管理规则） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03 | 功能全景/流程索引，仅作背景 |
| 行为场景 | SYS-04（岗位/规则） | 行为剧本工作簿 场景总表 |
| 功能点 | system.position、system.rule | scene_features.yaml（人工核对） |
| 直接接口 | 11 条：/api/system/rules/、/api/system/rules/、/api/system/rules/{id} | 原子级探测 接口动作 |
| 涉及表 | 5 张：sys_position、sys_position_role、sys_position_rule | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | sys_user、sys_config、sys_dept、sys_dict_data | 数据表列（按模块）/人工映射 |
| 代码锚点 | 8 个：aigicrm-backend/src/main/java/com/aigicrm/module/system/controller/SysPositionController.java、aigicrm-backend/src/main/java/com/aigicrm/module/system/service/SysPositionService.java | feat.yaml anchors |
| 权限码 | system:rule:view、system:rule:add、system:rule:edit、system:rule:delete、system:position:view、system:position:add | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | 无 | decisions.yaml affected |
| 核对结论 | 静态一致（L2）；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“system:position:*；system:rule:*；含规则岗位分配需 user:assign”的前提下，当用户建岗位；绑定权限规则；配置规则时，系统应当成功刷新；越权 403；重复编码 400。
- 如果用户没有 system:rule:view、system:rule:add、system:rule:edit、system:rule:delete 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“规则/岗位运行态未测”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-SYS-005 配置/日志

REQ-SYS-005 对应系统管理的“配置/日志”场景。系统管理员/持码人员会改系统配置；查审计/登录日志。它服务于“系统管理：用户/角色/岗位/组织/配置/日志/回收站”。

触发之前，前置条件必须成立：system:config:*；system:log:view。这条需求相关的功能码是 system:log:view、system:config:view、system:config:edit、system:config；数据范围按 组织边界 + 权限子集 + 集团；对象授权按组织/角色/岗位/用户边界。

系统收到请求后，依次完成：先核心客户阈值校验/触发重算；接着日志按用户范围/集团过滤；最后配置 public/logo 公开。完成后，成功刷新；非法 400；越权 403。

数据上，涉及表按人工核对是 3 张：sys_config、sys_log、sys_audit_log。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，审计日志；无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。quality-gate N/A P3；日志 detail 空 工作簿 L7。

代码入口是 SysConfigService；SysLogService；config.vue/log.vue。按当前映射，这条场景对应 5 个接口，例如 GET /api/system/audit-logs/、GET /api/system/configs/、PUT /api/system/configs/。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-invariants-S07、REQ-AIGICRM-system-admin-S06；场景是 SYS-05；功能点是 system.config、system.log；接口 5 条；涉及表 3 张；代码锚点 9 个。静态一致（L2）；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-invariants-S07（INV-06 租户 fail-closed）；REQ-AIGICRM-system-admin-S06（5. 已知待裁决口径(非缺陷,产品决定)） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03 | 功能全景/流程索引，仅作背景 |
| 行为场景 | SYS-05（配置/日志） | 行为剧本工作簿 场景总表 |
| 功能点 | system.config、system.log | scene_features.yaml（人工核对） |
| 直接接口 | 5 条：/api/system/audit-logs/、/api/system/configs/、/api/system/configs/ | 原子级探测 接口动作 |
| 涉及表 | 3 张：sys_config、sys_log、sys_audit_log | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | sys_user、sys_config、sys_dept、sys_dict_data | 数据表列（按模块）/人工映射 |
| 代码锚点 | 9 个：aigicrm-backend/src/main/java/com/aigicrm/module/system/controller/SysConfigController.java、aigicrm-backend/src/main/java/com/aigicrm/module/system/service/SysConfigService.java | feat.yaml anchors |
| 权限码 | system:log:view、system:config:view、system:config:edit、system:config | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | 无 | decisions.yaml affected |
| 核对结论 | 静态一致（L2）；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“system:config:*；system:log:view”的前提下，当用户改系统配置；查审计/登录日志时，系统应当成功刷新；非法 400；越权 403。
- 如果用户没有 system:log:view、system:config:view、system:config:edit、system:config 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“quality-gate N/A P3；日志 detail 空 工作簿 L7”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-SYS-006 回收站

REQ-SYS-006 对应系统管理的“回收站”场景。系统管理员/持 system:recycle:*会看已删客户/人员/文件；恢复/彻底删除。它服务于“系统管理：用户/角色/岗位/组织/配置/日志/回收站”。

触发之前，前置条件必须成立：system:recycle:view/restore/purge；恢复/彻底删除再 requireAdmin。这条需求相关的功能码是 system:recycle:view；数据范围按 组织边界 + 权限子集 + 集团；对象授权按组织/角色/岗位/用户边界。

系统收到请求后，依次完成：先恢复校验同名/原负责人/公海残留/原夹/配额；接着彻底删除校验关联；最后保留期清理。完成后，成功恢复/删除；校验失败 400；越权 403。

数据上，涉及表按人工核对是 2 张：biz_recycle_bin、biz_recycle_export。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，文件的biz_file.deleted从1到0。消息方面，审计；无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。运行态未测；彻底删除关联校验。

代码入口是 RecycleController；RecycleService；RecycleBinService；recycle.vue。按当前映射，这条场景对应 8 个接口，例如 GET /api/system/recycle/customers、GET /api/system/recycle/users、GET /api/system/recycle/tasks。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-customer-lifecycle-S01、REQ-AIGICRM-system-admin-S05；场景是 SYS-06；功能点是 system.recycle；接口 8 条；涉及表 2 张；代码锚点 6 个。静态一致（L2）；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-customer-lifecycle-S01（0. 三态不变量(裁决 2026-09-24)）；REQ-AIGICRM-system-admin-S05（4.1 回收站(已删除客户/已删除人员,2026-10-18)） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03 | 功能全景/流程索引，仅作背景 |
| 行为场景 | SYS-06（回收站） | 行为剧本工作簿 场景总表 |
| 功能点 | system.recycle | scene_features.yaml（人工核对） |
| 直接接口 | 8 条：/api/system/recycle/customers、/api/system/recycle/users、/api/system/recycle/tasks | 原子级探测 接口动作 |
| 涉及表 | 2 张：biz_recycle_bin、biz_recycle_export | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | sys_user、sys_config、sys_dept、sys_dict_data | 数据表列（按模块）/人工映射 |
| 代码锚点 | 6 个：aigicrm-backend/src/main/java/com/aigicrm/module/system/controller/RecycleController.java、aigicrm-backend/src/main/java/com/aigicrm/module/system/service/RecycleService.java | feat.yaml anchors |
| 权限码 | system:recycle:view | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | 无 | decisions.yaml affected |
| 核对结论 | 静态一致（L2）；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“system:recycle:view/restore/purge；恢复/彻底删除再 requireAdmin”的前提下，当用户看已删客户/人员/文件；恢复/彻底删除时，系统应当成功恢复/删除；校验失败 400；越权 403。
- 如果用户没有 system:recycle:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“运行态未测；彻底删除关联校验”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

### 3.13 法布施

法布施是社区阅读与发布模块：书目、章节、书架、阅读进度、三通道发布、认知广场互动和统计。

#### REQ-FAB-001 书目/章节

REQ-FAB-001 对应法布施的“书目/章节”场景。所有登录用户/治理者会浏览类别/书目/章节；管理端审核/挂 PDF。它服务于“法布施：书目/阅读/发布/互动/治理/统计”。

触发之前，前置条件必须成立：fabushi:view；管理端 fabushi:book:manage。这条需求相关的功能码是 fabushi:view、fabushi:create、fabushi:book:manage；数据范围按 登录用户 + 书目/内容状态 + 分享；对象授权按书目状态/内容归属。

系统收到请求后，依次完成：先书目默认 approved；接着非 approved 详情 404；然后章节树只查书存在（状态门缺口）；最后管理动作覆盖 status。完成后，返回书目/章节；无权限 404/403。

数据上，涉及表按人工核对是 2 张：biz_fabushi_book、biz_fabushi_section。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，法布施书目的biz_fabushi_book.status从approved到disabled。消息方面，无。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。章节树状态门 P2 DEC-001；书目审核状态机 P2 DEC-002。

代码入口是 FabushiBookService；FabushiSectionService；library.vue/book.vue。按当前映射，这条场景对应 7 个接口，例如 GET /api/fabushi/books/、GET /api/fabushi/books/{id}、POST /api/fabushi/books/。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-fabushi-business-completeness-20261117-S04、REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S02、REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S07；场景是 FAB-01；功能点是 fabushi.browse、fabushi.section；接口 7 条；涉及表 2 张；代码锚点 8 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-fabushi-business-completeness-20261117-S04（四、门禁与清单的衔接）；REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S02（一、变更总览（一句话））；REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S07（五、影响面初判（T2 细化）） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03 | 功能全景/流程索引，仅作背景 |
| 行为场景 | FAB-01（书目/章节） | 行为剧本工作簿 场景总表 |
| 功能点 | fabushi.browse、fabushi.section | scene_features.yaml（人工核对） |
| 直接接口 | 7 条：/api/fabushi/books/、/api/fabushi/books/{id}、/api/fabushi/books/ | 原子级探测 接口动作 |
| 涉及表 | 2 张：biz_fabushi_book、biz_fabushi_section | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_fabushi_book、biz_fabushi_section、biz_fabushi_post、biz_fabushi_post_attachment | 数据表列（按模块）/人工映射 |
| 代码锚点 | 8 个：aigicrm-backend/src/main/java/com/aigicrm/module/fabushi/controller/FabushiBookController.java、aigicrm-backend/src/main/java/com/aigicrm/module/fabushi/service/FabushiBookService.java | feat.yaml anchors |
| 权限码 | fabushi:view、fabushi:create、fabushi:book:manage | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-001 法布施章节树未复用书目状态门、DEC-AIGICRM-002 法布施书目审核状态迁移未定义/未限制 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-028 法布施专项规格裁决与实现 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“fabushi:view；管理端 fabushi:book:manage”的前提下，当用户浏览类别/书目/章节；管理端审核/挂 PDF时，系统应当返回书目/章节；无权限 404/403。
- 如果用户没有 fabushi:view、fabushi:create、fabushi:book:manage 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“章节树状态门 P2 DEC-001；书目审核状态机 P2 DEC-002”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-FAB-002 阅读/书架

REQ-FAB-002 对应法布施的“阅读/书架”场景。登录用户会加入书架→阅读 PDF→记进度/书签→版式设置→阅读记录。它服务于“法布施：书目/阅读/发布/互动/治理/统计”。

触发之前，前置条件必须成立：fabushi:view；本人书架/进度。这条需求相关的功能码是 fabushi:view；数据范围按 登录用户 + 书目/内容状态 + 分享；对象授权按书目状态/内容归属。

系统收到请求后，依次完成：先书架三态（想读/在读/已读完）；接着PDF 页码进度；然后书签/版式按书记忆；最后阅读记录/提醒。完成后，返回书架/进度/书签/记录；无权限 403。

数据上，涉及表按人工核对是 6 张：biz_fabushi_shelf、biz_fabushi_shelf_group、biz_fabushi_reading_progress、biz_fabushi_bookmark。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，阅读提醒（设置）；无推送/订阅消息未实现。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。D11 订阅消息未实现；D12/D24 未验。

代码入口是 FabushiReadingService；FabushiBookmarkService；reader.vue。按当前映射，这条场景对应 15 个接口，例如 GET /api/fabushi/bookmarks/、POST /api/fabushi/bookmarks/、POST /api/fabushi/reads/mark。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S09、REQ-AIGICRM-fabushi-business-completeness-20261117-S04、REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S02；场景是 FAB-02；功能点是 fabushi.reading；接口 15 条；涉及表 6 张；代码锚点 7 个。静态部分：待运行/未决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S09（已裁决（微信读书借鉴范围，2026-11-22 用户两轮拍板））；REQ-AIGICRM-fabushi-business-completeness-20261117-S04（四、门禁与清单的衔接）；REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S02（一、变更总览（一句话）） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-fabushi-business-completeness-20261117-S01 | 功能全景/流程索引，仅作背景 |
| 行为场景 | FAB-02（阅读/书架） | 行为剧本工作簿 场景总表 |
| 功能点 | fabushi.reading | scene_features.yaml（人工核对） |
| 直接接口 | 15 条：/api/fabushi/bookmarks/、/api/fabushi/bookmarks/、/api/fabushi/reads/mark | 原子级探测 接口动作 |
| 涉及表 | 6 张：biz_fabushi_shelf、biz_fabushi_shelf_group、biz_fabushi_reading_progress | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_fabushi_book、biz_fabushi_section、biz_fabushi_post、biz_fabushi_post_attachment | 数据表列（按模块）/人工映射 |
| 代码锚点 | 7 个：aigicrm-miniprogram/pages/fabushi/bybook/index.js、aigicrm-ui/src/router/index.js | feat.yaml anchors |
| 权限码 | fabushi:view | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-017 小程序已打开页面权限撤销响应、DEC-AIGICRM-028 法布施专项规格裁决与实现、DEC-AIGICRM-029 法布施未完成/未实测项 | decisions.yaml affected |
| 核对结论 | 静态部分：待运行/未决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“fabushi:view；本人书架/进度”的前提下，当用户加入书架→阅读 PDF→记进度/书签→版式设置→阅读记录时，系统应当返回书架/进度/书签/记录；无权限 403。
- 如果用户没有 fabushi:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“D11 订阅消息未实现；D12/D24 未验”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-FAB-003 三通道发布

REQ-FAB-003 对应法布施的“三通道发布”场景。持 fabushi:create 的人会选每日诵读/每日随施/再读一本→填内容/附件→提交。它服务于“法布施：书目/阅读/发布/互动/治理/统计”。

触发之前，前置条件必须成立：fabushi:create；songdu/zaidu 需已审核书目+章节；suishi 免标题免书目。这条需求相关的功能码是 fabushi:view、fabushi:create；数据范围按 登录用户 + 书目/内容状态 + 分享；对象授权按书目状态/内容归属。

系统收到请求后，依次完成：先类型归一；接着附件图/音/视限制；然后suishi 图最多9张；再章节自录走 book:manage/self；最后写 post/附件。完成后，成功返回帖子；缺书/章节 400；越权 403。

数据上，涉及表按人工核对是 3 张：biz_fabushi_post、biz_fabushi_post_attachment、biz_file。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，社区可见；无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。D11/D12/D24 未实现/未验；旧 Q 标记。

代码入口是 FabushiPostService.create/validateScopeTarget；FabushiScopeType；upload/index.js。按当前映射，这条场景对应 5 个接口，例如 GET /api/fabushi/posts/、POST /api/fabushi/posts/、POST /api/fabushi/posts/{id}/attachments。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S01、REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S02、REQ-AIGICRM-fabushi-business-completeness-20261117-S06；场景是 FAB-03；功能点是 fabushi.create、fabushi.attachment；接口 5 条；涉及表 3 张；代码锚点 9 个。静态部分：待运行/未决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S01（〇、Q 裁决记录（2026-11-22/23 用户逐项拍板））；REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S02（一、变更总览（一句话））；REQ-AIGICRM-fabushi-business-completeness-20261117-S06（六、2026-11-23 需求变更（D1–D28）落地状态） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S04 | 功能全景/流程索引，仅作背景 |
| 行为场景 | FAB-03（三通道发布） | 行为剧本工作簿 场景总表 |
| 功能点 | fabushi.create、fabushi.attachment | scene_features.yaml（人工核对） |
| 直接接口 | 5 条：/api/fabushi/posts/、/api/fabushi/posts/、/api/fabushi/posts/{id}/attachments | 原子级探测 接口动作 |
| 涉及表 | 3 张：biz_fabushi_post、biz_fabushi_post_attachment、biz_file | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_fabushi_book、biz_fabushi_section、biz_fabushi_post、biz_fabushi_post_attachment | 数据表列（按模块）/人工映射 |
| 代码锚点 | 9 个：aigicrm-backend/src/main/java/com/aigicrm/module/fabushi/FabushiScopeType.java、aigicrm-backend/src/main/java/com/aigicrm/module/fabushi/service/FabushiPostService.java | feat.yaml anchors |
| 权限码 | fabushi:view、fabushi:create | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-028 法布施专项规格裁决与实现、DEC-AIGICRM-018 文件中心H5上传票的权限撤销时效、DEC-AIGICRM-029 法布施未完成/未实测项 | decisions.yaml affected |
| 核对结论 | 静态部分：待运行/未决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“fabushi:create；songdu/zaidu 需已审核书目+章节；suishi 免标题免书目”的前提下，当用户选每日诵读/每日随施/再读一本→填内容/附件→提交时，系统应当成功返回帖子；缺书/章节 400；越权 403。
- 如果用户没有 fabushi:view、fabushi:create 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“D11/D12/D24 未实现/未验；旧 Q 标记”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-FAB-004 认知广场互动

REQ-FAB-004 对应法布施的“认知广场互动”场景。登录用户会浏览三分区；木鱼/评论/复诵/已读；按书下钻。它服务于“法布施：书目/阅读/发布/互动/治理/统计”。

触发之前，前置条件必须成立：fabushi:view；评论/复诵/木鱼按本人。这条需求相关的功能码是 fabushi:view、fabushi:create；数据范围按 登录用户 + 书目/内容状态 + 分享；对象授权按书目状态/内容归属。

系统收到请求后，依次完成：先三分区+按书聚合；接着评论三类型；然后复诵独立实体；再已读 upsert；最后木鱼计数。完成后，返回信息流/详情/互动结果；越权 404。

数据上，涉及表按人工核对是 5 张：biz_fabushi_post、biz_fabushi_comment、biz_fabushi_like、biz_fabushi_recitation。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，法布施内容的biz_fabushi_post.status从published到offline。消息方面，无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。D14 复诵已实现；运行态未验。

代码入口是 FabushiPostService；FabushiRecitationService；feed.vue/detail.vue。按当前映射，这条场景对应 11 个接口，例如 GET /api/fabushi/posts/、GET /api/fabushi/posts/{id}、POST /api/fabushi/posts/。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S07、REQ-AIGICRM-fabushi-business-completeness-20261117-S04、REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S01；场景是 FAB-04；功能点是 fabushi.feed、fabushi.community；接口 11 条；涉及表 5 张；代码锚点 9 个。静态一致（L2）；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S07（五、影响面初判（T2 细化））；REQ-AIGICRM-fabushi-business-completeness-20261117-S04（四、门禁与清单的衔接）；REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S01（〇、Q 裁决记录（2026-11-22/23 用户逐项拍板）） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-fabushi-business-completeness-20261117-S01 | 功能全景/流程索引，仅作背景 |
| 行为场景 | FAB-04（认知广场互动） | 行为剧本工作簿 场景总表 |
| 功能点 | fabushi.feed、fabushi.community | scene_features.yaml（人工核对） |
| 直接接口 | 11 条：/api/fabushi/posts/、/api/fabushi/posts/{id}、/api/fabushi/posts/ | 原子级探测 接口动作 |
| 涉及表 | 5 张：biz_fabushi_post、biz_fabushi_comment、biz_fabushi_like | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_fabushi_book、biz_fabushi_section、biz_fabushi_post、biz_fabushi_post_attachment | 数据表列（按模块）/人工映射 |
| 代码锚点 | 9 个：aigicrm-backend/src/main/java/com/aigicrm/module/fabushi/service/FabushiPostService.java、aigicrm-backend/src/main/java/com/aigicrm/module/fabushi/controller/FabushiRecitationController.java | feat.yaml anchors |
| 权限码 | fabushi:view、fabushi:create | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-028 法布施专项规格裁决与实现 | decisions.yaml affected |
| 核对结论 | 静态一致（L2）；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“fabushi:view；评论/复诵/木鱼按本人”的前提下，当用户浏览三分区；木鱼/评论/复诵/已读；按书下钻时，系统应当返回信息流/详情/互动结果；越权 404。
- 如果用户没有 fabushi:view、fabushi:create 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“D14 复诵已实现；运行态未验”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-FAB-005 书目/内容治理

REQ-FAB-005 对应法布施的“书目/内容治理”场景。fabushi:book:manage/content:manage会审核/驳回/停用书目；挂 PDF；下架/恢复内容。它服务于“法布施：书目/阅读/发布/互动/治理/统计”。

触发之前，前置条件必须成立：fabushi:book:manage；fabushi:content:manage。这条需求相关的功能码是 fabushi:book:manage、fabushi:content:manage；数据范围按 登录用户 + 书目/内容状态 + 分享；对象授权按书目状态/内容归属。

系统收到请求后，依次完成：先approve/reject/disable 直接覆盖 status（无前态）；接着下架原因必填/审计；最后恢复需 offline。完成后，成功刷新；无权限 403；非法状态待裁决。

数据上，涉及表按人工核对是 3 张：biz_fabushi_book、biz_fabushi_post、biz_fabushi_section。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，法布施书目的biz_fabushi_book.status从pending到approved；法布施书目的biz_fabushi_book.status从pending到rejected；法布施书目的biz_fabushi_book.status从approved到disabled。消息方面，审计；无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。书目审核状态机 P2 DEC-002。

代码入口是 FabushiBookService；FabushiPostService；content.vue。按当前映射，这条场景对应 7 个接口，例如 GET /api/fabushi/books/pending、PUT /api/fabushi/books/{id}/approve、PUT /api/fabushi/books/{id}/reject。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-fabushi-business-completeness-20261117-S05；场景是 FAB-05；功能点是 fabushi.bookManage、fabushi.contentManage；接口 7 条；涉及表 3 张；代码锚点 6 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-fabushi-business-completeness-20261117-S05（五、2026-11-17 T5 补测发现的上传边界缺口 → ✅ 已修复（同日，待生产发布）） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03 | 功能全景/流程索引，仅作背景 |
| 行为场景 | FAB-05（书目/内容治理） | 行为剧本工作簿 场景总表 |
| 功能点 | fabushi.bookManage、fabushi.contentManage | scene_features.yaml（人工核对） |
| 直接接口 | 7 条：/api/fabushi/books/pending、/api/fabushi/books/{id}/approve、/api/fabushi/books/{id}/reject | 原子级探测 接口动作 |
| 涉及表 | 3 张：biz_fabushi_book、biz_fabushi_post、biz_fabushi_section | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_fabushi_book、biz_fabushi_section、biz_fabushi_post、biz_fabushi_post_attachment | 数据表列（按模块）/人工映射 |
| 代码锚点 | 6 个：aigicrm-backend/src/main/java/com/aigicrm/module/fabushi/controller/FabushiBookController.java、aigicrm-backend/src/main/java/com/aigicrm/module/fabushi/service/FabushiBookService.java | feat.yaml anchors |
| 权限码 | fabushi:book:manage、fabushi:content:manage | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-002 法布施书目审核状态迁移未定义/未限制 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-028 法布施专项规格裁决与实现 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“fabushi:book:manage；fabushi:content:manage”的前提下，当用户审核/驳回/停用书目；挂 PDF；下架/恢复内容时，系统应当成功刷新；无权限 403；非法状态待裁决。
- 如果用户没有 fabushi:book:manage、fabushi:content:manage 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“书目审核状态机 P2 DEC-002”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-FAB-006 统计/我的觉醒

REQ-FAB-006 对应法布施的“统计/我的觉醒”场景。持 fabushi:stats:view/登录用户会看个人/团队/部门统计；月度报告/导出；我的觉醒三板块。它服务于“法布施：书目/阅读/发布/互动/治理/统计”。

触发之前，前置条件必须成立：fabushi:stats:view；导出 fabushi:stats:export。这条需求相关的功能码是 fabushi:view、fabushi:stats:view、fabushi:stats:export；数据范围按 登录用户 + 书目/内容状态 + 分享；对象授权按书目状态/内容归属。

系统收到请求后，依次完成：先按 songdu/suishi/zaidu/复诵独立计数；接着团队范围；然后月度聚合；最后觉醒三板块+书架+记录。完成后，返回统计卡/榜单/进度/导出；越权 403。

数据上，涉及表按人工核对是 4 张：biz_fabushi_read_status、biz_fabushi_reading_progress、biz_fabushi_post、biz_fabushi_shelf。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，无推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。统计运行态未测。

代码入口是 FabushiStatsService；FabushiReadingService；stats.vue。按当前映射，这条场景对应 7 个接口，例如 GET /api/fabushi/awaken/status、GET /api/fabushi/stats/team、GET /api/fabushi/stats/dashboard。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S09、REQ-AIGICRM-fabushi-business-completeness-20261117-S04、REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S02；场景是 FAB-06；功能点是 fabushi.stats、fabushi.reading；接口 7 条；涉及表 4 张；代码锚点 10 个。静态一致（L2）；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S09（已裁决（微信读书借鉴范围，2026-11-22 用户两轮拍板））；REQ-AIGICRM-fabushi-business-completeness-20261117-S04（四、门禁与清单的衔接）；REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S02（一、变更总览（一句话）） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S03；REQ-AIGICRM-fabushi-business-completeness-20261117-S01 | 功能全景/流程索引，仅作背景 |
| 行为场景 | FAB-06（统计/我的觉醒） | 行为剧本工作簿 场景总表 |
| 功能点 | fabushi.stats、fabushi.reading | scene_features.yaml（人工核对） |
| 直接接口 | 7 条：/api/fabushi/awaken/status、/api/fabushi/stats/team、/api/fabushi/stats/dashboard | 原子级探测 接口动作 |
| 涉及表 | 4 张：biz_fabushi_read_status、biz_fabushi_reading_progress、biz_fabushi_post | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | biz_fabushi_book、biz_fabushi_section、biz_fabushi_post、biz_fabushi_post_attachment | 数据表列（按模块）/人工映射 |
| 代码锚点 | 10 个：aigicrm-backend/src/main/java/com/aigicrm/module/fabushi/service/FabushiStatsService.java、aigicrm-backend/src/main/java/com/aigicrm/module/fabushi/service/FabushiDashboardService.java | feat.yaml anchors |
| 权限码 | fabushi:view、fabushi:stats:view、fabushi:stats:export | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-028 法布施专项规格裁决与实现、DEC-AIGICRM-029 法布施未完成/未实测项、DEC-AIGICRM-017 小程序已打开页面权限撤销响应 | decisions.yaml affected |
| 核对结论 | 静态一致（L2）；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“fabushi:stats:view；导出 fabushi:stats:export”的前提下，当用户看个人/团队/部门统计；月度报告/导出；我的觉醒三板块时，系统应当返回统计卡/榜单/进度/导出；越权 403。
- 如果用户没有 fabushi:view、fabushi:stats:view、fabushi:stats:export 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“统计运行态未测”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

### 3.14 个人中心

个人中心是入口延伸：个人资料、改密、数据范围、反馈、微信绑定、法务文档和权限诊断。

#### REQ-PROF-001 应用中心

REQ-PROF-001 对应个人中心的“应用中心”场景。登录用户会打开应用中心，点模块卡片。它服务于“小程序是 PC 的入口延伸，不引入独立权限模型”。

触发之前，前置条件必须成立：登录即可；按当前权限过滤入口；单码/any-of。这条需求相关的功能码是 登录即可；数据范围按 本人；对象授权按本人。

系统收到请求后，依次完成：先按权限 Ready 构造入口；接着权限变化重算；最后tab 用 switchTab，普通页 navigateTo。完成后，返回可见模块卡片；无权限不显示。

数据上，涉及表按人工核对是 2 张：sys_menu、sys_resource。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，没有显式状态迁移，状态变化以主流程为准。消息方面，无。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。入口权限映射需核对。

代码入口是 app/index.js APP_MODULES/computeApps/onPermissionChanged；permission-ready.js。按当前映射，这条场景对应 1 个接口，例如 GET /api/auth/info。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 无；场景是 PROF-01；功能点是 app.launcher；接口 1 条；涉及表 2 张；代码锚点 3 个。静态部分：条款缺口；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | 无（条款缺口） | links.yaml：REQ ↔ FEAT |
| 总览条款 | — | 功能全景/流程索引，仅作背景 |
| 行为场景 | PROF-01（应用中心） | 行为剧本工作簿 场景总表 |
| 功能点 | app.launcher | scene_features.yaml（人工核对） |
| 直接接口 | 1 条：/api/auth/info | 原子级探测 接口动作 |
| 涉及表 | 2 张：sys_menu、sys_resource | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | sys_menu、sys_resource | 数据表列（按模块）/人工映射 |
| 代码锚点 | 3 个：aigicrm-miniprogram/pages/app/index.js、aigicrm-miniprogram/utils/permission-ready.js | feat.yaml anchors |
| 权限码 | 登录即可 | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-017 小程序已打开页面权限撤销响应、DEC-AIGICRM-038 工作台跨端范围与权限诊断覆盖 | decisions.yaml affected |
| 核对结论 | 静态部分：条款缺口；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“登录即可；按当前权限过滤入口；单码/any-of”的前提下，当用户打开应用中心，点模块卡片时，系统应当返回可见模块卡片；无权限不显示。
- 如果用户没有 登录即可 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“入口权限映射需核对”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-PROF-002 个人中心/反馈/微信/法务

REQ-PROF-002 对应个人中心的“个人中心/反馈/微信/法务”场景。登录用户会看个人资料/范围；提交反馈草稿；看微信绑定状态；看法务文档。它服务于“小程序是 PC 的入口延伸，不引入独立权限模型”。

触发之前，前置条件必须成立：登录即可；反馈本地草稿；微信绑定仅占位；法务静态。这条需求相关的功能码是 登录即可；数据范围按 本人；对象授权按本人。

系统收到请求后，依次完成：先反馈按 userId/username 本地隔离，最多2000字；接着微信绑定不请求身份；最后法务静态页。完成后，返回个人资料/草稿/说明页；无服务端提交。

数据上，涉及表按人工核对是 2 张：sys_user、sys_token_blacklist。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，用户的sys_user.pwd_changed_at从旧值到新值。消息方面，无。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。反馈无服务端工单；微信绑定未接。

代码入口是 profile/index.js/feedback/wechat/legal；feedback-draft.js。按当前映射，这条场景对应 3 个接口，例如 GET /api/auth/info、POST /api/auth/logout、POST /api/system/users/change-password。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-security-auth-S02、REQ-AIGICRM-security-auth-S04；场景是 PROF-02；功能点是 auth.profile、auth.feedback、auth.wechatBinding、auth.legalDocs；接口 3 条；涉及表 2 张；代码锚点 15 个。静态一致（L2）；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-security-auth-S02（2. JWT 与会话）；REQ-AIGICRM-security-auth-S04（4. 端点暴露面(与探活)） | links.yaml：REQ ↔ FEAT |
| 总览条款 | — | 功能全景/流程索引，仅作背景 |
| 行为场景 | PROF-02（个人中心/反馈/微信/法务） | 行为剧本工作簿 场景总表 |
| 功能点 | auth.profile、auth.feedback、auth.wechatBinding、auth.legalDocs | scene_features.yaml（人工核对） |
| 直接接口 | 3 条：/api/auth/info、/api/auth/logout、/api/system/users/change-password | 原子级探测 接口动作 |
| 涉及表 | 2 张：sys_user、sys_token_blacklist | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | sys_user、sys_token_blacklist | 数据表列（按模块）/人工映射 |
| 代码锚点 | 15 个：aigicrm-backend/src/main/java/com/aigicrm/module/auth/controller/AuthController.java、aigicrm-backend/src/main/java/com/aigicrm/module/auth/service/AuthService.java | feat.yaml anchors |
| 权限码 | 登录即可 | Controller @PreAuthorize / 场景 |
| 显式差异 | 无 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-040 找回密码密码规则手册过期 | decisions.yaml affected |
| 核对结论 | 静态一致（L2）；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“登录即可；反馈本地草稿；微信绑定仅占位；法务静态”的前提下，当用户看个人资料/范围；提交反馈草稿；看微信绑定状态；看法务文档时，系统应当返回个人资料/草稿/说明页；无服务端提交。
- 如果用户没有 登录即可 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“反馈无服务端工单；微信绑定未接”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-PROF-003 权限诊断

REQ-PROF-003 对应个人中心的“权限诊断”场景。登录用户会打开诊断页，看权限码/范围/epoch；刷新/复制。它服务于“小程序是 PC 的入口延伸，不引入独立权限模型”。

触发之前，前置条件必须成立：登录即可；仅本人。这条需求相关的功能码是 登录即可；数据范围按 本人；对象授权按本人。

系统收到请求后，依次完成：先读取当前账号权限码/基础范围/permVersion/本地 permEpoch；最后模块范围标签不全。完成后，返回诊断信息；可复制权限串。

数据上，涉及表按人工核对是 3 张：sys_user、sys_perm_grant、sys_perm_epoch。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，权限的permEpoch从N到N+1。消息方面，无。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。诊断范围覆盖不全 DEC-038。

代码入口是 diagnostic/index.js；api/auth.js。按当前映射，这条场景对应 3 个接口，例如 GET /api/auth/info、GET /api/auth/perm-epoch、GET /api/auth/permission-explain。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-security-auth-S03；场景是 PROF-03；功能点是 profile.diagnostic、auth.currentUser；接口 3 条；涉及表 3 张；代码锚点 7 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-security-auth-S03（3. 密码策略） | links.yaml：REQ ↔ FEAT |
| 总览条款 | — | 功能全景/流程索引，仅作背景 |
| 行为场景 | PROF-03（权限诊断） | 行为剧本工作簿 场景总表 |
| 功能点 | profile.diagnostic、auth.currentUser | scene_features.yaml（人工核对） |
| 直接接口 | 3 条：/api/auth/info、/api/auth/perm-epoch、/api/auth/permission-explain | 原子级探测 接口动作 |
| 涉及表 | 3 张：sys_user、sys_perm_grant、sys_perm_epoch | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | sys_user、sys_perm_grant、sys_perm_epoch | 数据表列（按模块）/人工映射 |
| 代码锚点 | 7 个：aigicrm-miniprogram/pages/profile/diagnostic/index.js、aigicrm-ui/src/api/auth.js | feat.yaml anchors |
| 权限码 | 登录即可 | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-038 工作台跨端范围与权限诊断覆盖 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-016 权限变化时限 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“登录即可；仅本人”的前提下，当用户打开诊断页，看权限码/范围/epoch；刷新/复制时，系统应当返回诊断信息；可复制权限串。
- 如果用户没有 登录即可 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“诊断范围覆盖不全 DEC-038”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

### 3.15 权限与范围

权限与范围不是独立页面，而是贯穿所有模块的约束：功能码、数据范围、对象授权、字段级和租户边界。

#### REQ-PERM-001 权限变更→生效

REQ-PERM-001 对应权限与范围的“权限变更→生效”场景。管理员/被调整用户会管理员改角色/用户/范围/文件授权→保存；用户端自动刷新。它服务于“权限配置必须在线生效：目标≤1秒，含已打开页面”。

触发之前，前置条件必须成立：管理员持 system:role/user/config 等；服务端最终裁决。这条需求相关的功能码是 system:menu:view|system:role:view|system:scope:grant、system:config:view、system:scope:grant、system:role:view、system:role:add、system:user:view|system:org:admin；数据范围按 7 档 + 对象/字段 + DENY；对象授权按功能码 + 范围 + 对象 + 字段。

系统收到请求后，依次完成：先保存；接着清缓存；然后permEpoch+1；再WS广播/1s轮询；随后客户端重取权限；随后dirty 表单保留提示；随后列表/详情重拉；最后撤权页面退出。完成后，管理员保存成功；用户端按钮/菜单/页面更新；撤权后 1s 内退出。

数据上，涉及表按人工核对是 9 张：sys_role、sys_perm_grant、sys_perm_epoch、sys_user_role。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，权限的permEpoch从N到N+1；用户的sys_user.status从1到0。消息方面，权限刷新通知（WS）；无业务推送。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。客户端≤1s BLOCKED；MP 撤权 DEC-017。

代码入口是 PermEpochService；PermWebSocketHandler；PC store/user.js；MP permission-refresh.js。按当前映射，这条场景对应 11 个接口，例如 GET /api/auth/info、GET /api/auth/perm-epoch、GET /api/auth/ws-ticket。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-visibility-S01、REQ-AIGICRM-file-center-S05、REQ-AIGICRM-invariants-S11；场景是 PERM-01；功能点是 system.role、system.user、system.permissionMeta、auth.currentUser；接口 11 条；涉及表 9 张；代码锚点 18 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-visibility-S01（1. 数据范围七档(DataScopeType 有效值, 2026-10-12 核对)）；REQ-AIGICRM-file-center-S05（3.2 申请资格(不新增权限码)）；REQ-AIGICRM-invariants-S11（INV-11 术语单一出处） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S02；REQ-AIGICRM-requirements-S03 | 功能全景/流程索引，仅作背景 |
| 行为场景 | PERM-01（权限变更→生效） | 行为剧本工作簿 场景总表 |
| 功能点 | system.role、system.user、system.permissionMeta、auth.currentUser | scene_features.yaml（人工核对） |
| 直接接口 | 11 条：/api/auth/info、/api/auth/perm-epoch、/api/auth/ws-ticket | 原子级探测 接口动作 |
| 涉及表 | 9 张：sys_role、sys_perm_grant、sys_perm_epoch | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | sys_role、sys_perm_grant、sys_perm_epoch、sys_user_role | 数据表列（按模块）/人工映射 |
| 代码锚点 | 18 个：aigicrm-backend/src/main/java/com/aigicrm/module/system/controller/SysRoleController.java、aigicrm-backend/src/main/java/com/aigicrm/module/system/service/SysRoleService.java | feat.yaml anchors |
| 权限码 | system:menu:view\|system:role:view\|system:scope:grant、system:config:view、system:scope:grant、system:role:view、system:role:add、system:user:view\|system:org:admin | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-017 小程序已打开页面权限撤销响应 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-015 七档业务范围与代码映射、DEC-AIGICRM-016 权限变化时限 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“管理员持 system:role/user/config 等；服务端最终裁决”的前提下，当用户管理员改角色/用户/范围/文件授权→保存；用户端自动刷新时，系统应当管理员保存成功；用户端按钮/菜单/页面更新；撤权后 1s 内退出。
- 如果用户没有 system:menu:view|system:role:view|system:scope:grant、system:config:view、system:scope:grant、system:role:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“客户端≤1s BLOCKED；MP 撤权 DEC-017”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

#### REQ-PERM-002 数据范围可见性

REQ-PERM-002 对应权限与范围的“数据范围可见性”场景。所有角色会打开任意业务列表/统计。它服务于“数据范围必须落到查询层：7档+集团边界”。

触发之前，前置条件必须成立：按模块范围（7档）+集团租户+对象权限。这条需求相关的功能码是 approval:view、customer:view、file:view、reminder:view、statistics:view；数据范围按 7 档 + 对象/字段 + DENY；对象授权按功能码 + 范围 + 对象 + 字段。

系统收到请求后，依次完成：先resolveModuleUsers；接着可见用户/部门集合；然后SQL wrapper；再列表/详情/统计/导出同口径；最后空范围 fail-closed。完成后，返回范围内数据；越权空/403；admin 全量。

数据上，涉及表按人工核对是 4 张：role_perm_scope、perm_scope_org、perm_scope_field、sys_perm_grant。实体字段索引没有直接覆盖这些表，需按代码复核。状态方面，客户的biz_customer.status从normal到warning；客户的biz_customer.status从warning到expired。消息方面，无。

异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。七档映射 DEC-015；审批空范围 P1 DEC-024。

代码入口是 OrgScopeResolver；AuthorizationService；GroupScopeUtil；各模块 Service。按当前映射，这条场景对应 5 个接口，例如 GET /api/approval/list、GET /api/customer/list、GET /api/file/list。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。

逐条核对的结论：来源条款是 REQ-AIGICRM-visibility-S04、REQ-AIGICRM-finance-S03、REQ-AIGICRM-invariants-S05；场景是 PERM-02；功能点是 customer.list、approval.list、statistics.dashboard；接口 5 条；涉及表 4 张；代码锚点 13 个。静态部分：有差异/裁决；运行态未验。

**逐条核对**

| 核对项 | 事实 | 证据 |
|---|---|---|
| 来源条款 | REQ-AIGICRM-visibility-S04（4. 各模块可见性口径对照(易混淆,逐个记)）；REQ-AIGICRM-finance-S03（3. 与保护期的联动(核心业务规则)）；REQ-AIGICRM-invariants-S05（INV-04 作废不产生效力但留痕） | links.yaml：REQ ↔ FEAT |
| 总览条款 | REQ-AIGICRM-requirements-S01；REQ-AIGICRM-requirements-S03 | 功能全景/流程索引，仅作背景 |
| 行为场景 | PERM-02（数据范围可见性） | 行为剧本工作簿 场景总表 |
| 功能点 | customer.list、approval.list、statistics.dashboard | scene_features.yaml（人工核对） |
| 直接接口 | 5 条：/api/approval/list、/api/customer/list、/api/file/list | 原子级探测 接口动作 |
| 涉及表 | 4 张：role_perm_scope、perm_scope_org、perm_scope_field | scene_features.yaml（人工核对）+ 实体字段 |
| 候选表 | role_perm_scope、perm_scope_org、perm_scope_field、sys_perm_grant | 数据表列（按模块）/人工映射 |
| 代码锚点 | 13 个：aigicrm-backend/src/main/java/com/aigicrm/module/customer/controller/CustomerController.java、aigicrm-ui/src/views/customer/AdvFilterDialog.vue | feat.yaml anchors |
| 权限码 | approval:view、customer:view、file:view、reminder:view、statistics:view | Controller @PreAuthorize / 场景 |
| 显式差异 | DEC-AIGICRM-015 七档业务范围与代码映射、DEC-AIGICRM-024 审批空范围下列表/统计可能失去过滤 | 场景缺口文本 |
| 相关裁决（背景） | DEC-AIGICRM-014 客户状态建模 | decisions.yaml affected |
| 核对结论 | 静态部分：有差异/裁决；运行态未验 | 本条逐项比对 |
| 证据等级 | L2 静态；L3/L4 BLOCKED | 不伪造运行态 |

**验收要点**

- 在满足“按模块范围（7档）+集团租户+对象权限”的前提下，当用户打开任意业务列表/统计时，系统应当返回范围内数据；越权空/403；admin 全量。
- 如果用户没有 approval:view、customer:view、file:view、reminder:view 或超出数据范围，应当返回 403，并且不泄露对象是否存在。
- 如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。
- 对于“七档映射 DEC-015；审批空范围 P1 DEC-024”，还需要在运行态补测；当前只有静态证据，不能写成已验证。
- 运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。

---

## 4. 非功能需求

### NFR-PERF-001 性能

权限变更要在 1 秒内生效，包括已经打开的页面。当前只有静态实现（缓存 epoch、WebSocket、1 秒轮询），运行态计时没有做，状态 BLOCKED。

### NFR-SEC-001 安全

private 空间只允许上传者本人读取，admin 也不能看别人的 private。这条已经裁决（DEC-020），但代码仍允许 admin/上级链进入，属于“已裁决但代码不符”。

### NFR-SEC-002 安全

文件动作要过双门：全局功能码加对象/文件夹 ACL。静态代码能看到两层校验，但完整矩阵没有跑，状态是部分。

### NFR-DATA-001 数据

租户 fail-closed：没有集团归属的数据不可见。静态查询能看到租户条件，运行态没有用无集团账号验证，状态是已核 L2。

### NFR-AUDIT-001 审计

软删、回收站、审计留痕、激励重算不能关闭。删除和恢复链路存在，但完整运行态没跑，状态是部分。

### NFR-COMPAT-001 兼容

PC 和小程序共用后端、账号、权限、数据，只允许布局不同。静态能确认同源，真机对照没做，状态是部分。

### NFR-PERF-002 性能

列表、统计、导出必须同范围同口径，范围要在查询层拼。当前没有同筛选对照，状态 BLOCKED。

### NFR-MSG-001 消息

审批提交、通过、驳回要有通知。当前没有站内信和推送，审批人靠待审批页签和工作台计数，状态是 GAP。

## 5. 数据与接口

当前索引到的数据表共 105 张，字段列 1081 个，实体字段 783 个。实体字段的 Feature Key 只能直接反查到 11 个场景的表；其余 45 个场景的涉及表是人工按模块数据模型补的（见 `scene_features.yaml`），需要按代码复核。这不是说这些场景不写数据，而是说字段级 Feature Key 覆盖不足。

接口侧，源码头注解重新提取后共有 352 个端点，其中 325 个有明确权限码；原子级探测工作簿原有 351 个端点，权限列有 146 个与源码不符，已按 `@PreAuthorize` 回填并补入漏掉的 `/api/system/task/check-expire`。这件事说明：接口文档不能只信自动匹配，必须回到控制器注解。

接口的详细契约在结构化规格书 7.1 和登记册「API契约」页；本文件只在每条需求的核对表里列直接相关的端点，避免把整个模块的接口都堆给一条需求。

## 6. 权限与安全

权限判断的顺序是：先认证，再看 DENY，再看功能码，再看数据范围，再看对象/行级授权，最后看字段级。任何一层不通过都不能放行。admin 的数据范围是全通，但动作仍然需要真实功能码；这条在客户、文件、审批、系统管理里都适用。

文件模块是最容易出错的地方：它同时有全局码、对象/文件夹 ACL、private、配额四层。private 的原始需求是“仅上传者本人，admin 不看他人 private”，但当前代码在 admin 分支上先放行，和需求冲突（DEC-020）。H5 上传票在撤权后还能用到票据 TTL 结束（DEC-018），这也是授权残留窗口。

七档数据范围与代码技术档的映射还没有最终裁决（DEC-015）。本文件不把“总部=all、部门=dept 子树”这类推断写成事实，只写“按模块范围 + 集团边界 + 对象授权”。

## 7. 风险、差异与未决

当前 42 条差异/裁决里，38 条已决、3 条 open、1 条 blocked。最需要盯的是：审批空范围可能让列表/统计失去过滤（DEC-024，P1）；private 边界已裁决但代码不符（DEC-020）；H5 上传票撤权时效（DEC-018）；生产发布仍被 DEC-042 阻断。

逐条核对暴露了两类结构性缺口。第一类是条款缺口：1 个场景没有对应的条款级需求（PROF-01），说明行为需求存在但需求文档没回写。第二类是表索引缺口：实体字段索引只能直接覆盖 11 个场景，其余 45 个场景的涉及表是人工补的，仍需按代码复核。接口侧没有缺口，所有 56 个场景都能定位到至少一个直接接口。

还有一条工程治理问题：quality-gate 在诊断桥不可用时记 N/A 仍可能 PASS（P3-3），这和“诊断缺失不能算通过”的口径冲突。它不影响本条需求的功能描述，但会影响发布证据的可信度。

## 8. 证据与追溯

56 个场景全部能定位到功能点和代码锚点；0 个场景没有直接接口；1 个场景没有条款级需求；0 个场景未定位涉及表（经人工映射后为 0）。所有场景的证据等级都停在 L2，L3 测试和 L4 运行态没有取得，L4 记为 BLOCKED。

下面这张表是逐条核对的汇总。详细理由在每条需求的“逐条核对”表里；条款级 106 条的逐条核对见附录 A。

| 需求 | 场景 | 模块 | 条款数 | 功能点 | 接口 | 直接表 | 锚点 | 裁决 | 结论 |
|---|---|---|---|---|---|---|---|---|---|
| REQ-AUTH-001 | AUTH-01 | 认证与账号 | 3 | 2 | 4 | 4 | 8 | 2 | 静态部分：有差异/裁决；运行态未验 |
| REQ-AUTH-002 | AUTH-02 | 认证与账号 | 1 | 1 | 3 | 2 | 5 | 2 | 静态部分：有差异/裁决；运行态未验 |
| REQ-AUTH-003 | AUTH-03 | 认证与账号 | 3 | 2 | 3 | 4 | 8 | 2 | 静态一致（L2）；运行态未验 |
| REQ-DASH-001 | DASH-01 | 工作台 | 3 | 1 | 5 | 4 | 7 | 1 | 静态部分：有差异/裁决；运行态未验 |
| REQ-CUST-001 | CUST-01 | 客户管理 | 3 | 3 | 5 | 2 | 11 | 3 | 静态部分：有差异/裁决；运行态未验 |
| REQ-CUST-002 | CUST-02 | 客户管理 | 3 | 3 | 3 | 3 | 16 | 4 | 静态部分：有差异/裁决；运行态未验 |
| REQ-CUST-003 | CUST-03 | 客户管理 | 3 | 6 | 17 | 9 | 18 | 6 | 静态部分：有差异/裁决；运行态未验 |
| REQ-CUST-004 | CUST-04 | 客户管理 | 3 | 3 | 7 | 5 | 11 | 3 | 静态部分：有差异/裁决；运行态未验 |
| REQ-CUST-005 | CUST-05 | 客户管理 | 3 | 2 | 6 | 2 | 8 | 4 | 静态一致（L2）；运行态未验 |
| REQ-CUST-006 | CUST-06 | 客户管理 | 3 | 3 | 3 | 4 | 11 | 2 | 静态部分：有差异/裁决；运行态未验 |
| REQ-CUST-007 | CUST-07 | 客户管理 | 3 | 2 | 3 | 1 | 7 | 2 | 静态一致（L2）；运行态未验 |
| REQ-CUST-008 | CUST-08 | 客户管理 | 3 | 2 | 2 | 3 | 9 | 2 | 静态部分：有差异/裁决；运行态未验 |
| REQ-CUST-009 | CUST-09 | 客户管理 | 3 | 3 | 3 | 3 | 14 | 5 | 静态部分：有差异/裁决；运行态未验 |
| REQ-TASK-001 | TASK-01 | 待办任务 | 3 | 2 | 4 | 1 | 3 | 3 | 静态部分：有差异/裁决；运行态未验 |
| REQ-TASK-002 | TASK-02 | 待办任务 | 3 | 2 | 5 | 1 | 3 | 3 | 静态部分：有差异/裁决；运行态未验 |
| REQ-FILE-001 | FILE-01 | 文件管理 | 3 | 2 | 6 | 3 | 7 | 2 | 静态部分：有差异/裁决；运行态未验 |
| REQ-FILE-002 | FILE-02 | 文件管理 | 3 | 3 | 8 | 4 | 5 | 4 | 静态部分：有差异/裁决；运行态未验 |
| REQ-FILE-003 | FILE-03 | 文件管理 | 3 | 4 | 12 | 4 | 7 | 2 | 静态一致（L2）；运行态未验 |
| REQ-FILE-004 | FILE-04 | 文件管理 | 3 | 3 | 15 | 5 | 11 | 3 | 静态一致（L2）；运行态未验 |
| REQ-INC-001 | INC-01 | 四项激励 | 3 | 2 | 6 | 3 | 6 | 3 | 静态部分：有差异/裁决；运行态未验 |
| REQ-INC-002 | INC-02 | 四项激励 | 3 | 3 | 8 | 4 | 6 | 2 | 静态部分：有差异/裁决；运行态未验 |
| REQ-INC-003 | INC-03 | 四项激励 | 2 | 4 | 6 | 3 | 8 | 2 | 静态部分：有差异/裁决；运行态未验 |
| REQ-INC-004 | INC-04 | 四项激励 | 2 | 2 | 3 | 3 | 2 |  | 静态一致（L2）；运行态未验 |
| REQ-REM-001 | REM-01 | 提醒管理 | 3 | 2 | 3 | 1 | 5 | 1 | 静态一致（L2）；运行态未验 |
| REQ-REM-002 | REM-02 | 提醒管理 | 3 | 1 | 3 | 1 | 1 |  | 静态一致（L2）；运行态未验 |
| REQ-REM-003 | REM-03 | 提醒管理 | 3 | 2 | 3 | 2 | 5 | 1 | 静态部分：待运行/未决；运行态未验 |
| REQ-APR-001 | APR-01 | 审批管理 | 3 | 1 | 1 | 4 | 7 | 1 | 静态部分：有差异/裁决；运行态未验 |
| REQ-APR-002 | APR-02 | 审批管理 | 3 | 2 | 3 | 2 | 6 | 2 | 静态部分：有差异/裁决；运行态未验 |
| REQ-APR-003 | APR-03 | 审批管理 | 3 | 1 | 1 | 2 | 6 |  | 静态部分：待运行/未决；运行态未验 |
| REQ-APR-004 | APR-04 | 审批管理 | 3 | 2 | 3 | 2 | 6 |  | 静态一致（L2）；运行态未验 |
| REQ-APR-005 | APR-05 | 审批管理 | 3 | 2 | 3 | 2 | 6 | 2 | 静态部分：待运行/未决；运行态未验 |
| REQ-SEA-001 | SEA-01 | 公海管理 | 3 | 2 | 3 | 2 | 10 | 1 | 静态部分：待运行/未决；运行态未验 |
| REQ-SEA-002 | SEA-02 | 公海管理 | 3 | 2 | 2 | 3 | 9 | 1 | 静态部分：有差异/裁决；运行态未验 |
| REQ-SEA-003 | SEA-03 | 公海管理 | 3 | 4 | 8 | 4 | 17 | 5 | 静态部分：有差异/裁决；运行态未验 |
| REQ-STAT-001 | STAT-01 | 统计分析 | 3 | 1 | 5 | 4 | 5 | 1 | 静态部分：待运行/未决；运行态未验 |
| REQ-STAT-002 | STAT-02 | 统计分析 | 1 | 1 | 1 | 3 | 2 |  | 静态一致（L2）；运行态未验 |
| REQ-STAT-003 | STAT-03 | 统计分析 | 1 | 2 | 2 | 3 | 4 |  | 静态一致（L2）；运行态未验 |
| REQ-SCORE-001 | SCORE-01 | 积分管理 | 3 | 1 | 5 | 3 | 3 | 1 | 静态部分：有差异/裁决；运行态未验 |
| REQ-SCORE-002 | SCORE-02 | 积分管理 | 2 | 1 | 4 | 2 | 6 | 1 | 静态部分：有差异/裁决；运行态未验 |
| REQ-SYS-001 | SYS-01 | 系统管理 | 3 | 1 | 7 | 6 | 5 | 1 | 静态一致（L2）；运行态未验 |
| REQ-SYS-002 | SYS-02 | 系统管理 | 3 | 2 | 11 | 6 | 9 | 2 | 静态部分：有差异/裁决；运行态未验 |
| REQ-SYS-003 | SYS-03 | 系统管理 | 3 | 2 | 11 | 5 | 7 |  | 静态一致（L2）；运行态未验 |
| REQ-SYS-004 | SYS-04 | 系统管理 | 2 | 2 | 11 | 5 | 8 |  | 静态一致（L2）；运行态未验 |
| REQ-SYS-005 | SYS-05 | 系统管理 | 2 | 2 | 5 | 3 | 9 |  | 静态一致（L2）；运行态未验 |
| REQ-SYS-006 | SYS-06 | 系统管理 | 2 | 1 | 8 | 2 | 6 |  | 静态一致（L2）；运行态未验 |
| REQ-FAB-001 | FAB-01 | 法布施 | 3 | 2 | 7 | 2 | 8 | 3 | 静态部分：有差异/裁决；运行态未验 |
| REQ-FAB-002 | FAB-02 | 法布施 | 3 | 1 | 15 | 6 | 7 | 3 | 静态部分：待运行/未决；运行态未验 |
| REQ-FAB-003 | FAB-03 | 法布施 | 3 | 2 | 5 | 3 | 9 | 3 | 静态部分：待运行/未决；运行态未验 |
| REQ-FAB-004 | FAB-04 | 法布施 | 3 | 2 | 11 | 5 | 9 | 1 | 静态一致（L2）；运行态未验 |
| REQ-FAB-005 | FAB-05 | 法布施 | 1 | 2 | 7 | 3 | 6 | 2 | 静态部分：有差异/裁决；运行态未验 |
| REQ-FAB-006 | FAB-06 | 法布施 | 3 | 2 | 7 | 4 | 10 | 3 | 静态一致（L2）；运行态未验 |
| REQ-PROF-001 | PROF-01 | 个人中心 |  | 1 | 1 | 2 | 3 | 2 | 静态部分：条款缺口；运行态未验 |
| REQ-PROF-002 | PROF-02 | 个人中心 | 2 | 4 | 3 | 2 | 15 | 1 | 静态一致（L2）；运行态未验 |
| REQ-PROF-003 | PROF-03 | 个人中心 | 1 | 2 | 3 | 3 | 7 | 2 | 静态部分：有差异/裁决；运行态未验 |
| REQ-PERM-001 | PERM-01 | 权限与范围 | 3 | 4 | 11 | 9 | 18 | 3 | 静态部分：有差异/裁决；运行态未验 |
| REQ-PERM-002 | PERM-02 | 权限与范围 | 3 | 3 | 5 | 4 | 13 | 3 | 静态部分：有差异/裁决；运行态未验 |

## 附录 A：条款级需求逐条核对（106 条）

说明：条款级需求是文档章节级来源，不是可直接验收的行为。这里的“覆盖场景”是指通过 Feature Key 链接到的行为场景；没有场景的条款要么是文档/约束，要么是尚未行为化。

| 条款ID | 文档/章节 | 类型 | FEAT | 覆盖场景 | 接口 | 表 | 锚点 | 核对结论 |
|---|---|---|---|---|---|---|---|---|
| REQ-AIGICRM-requirements-S01 | docs/REQUIREMENTS.md#1. 业务背景 | functional | 9 | 11 | 62 | 1 | 30 | 被 11 个场景覆盖（L2）；有裁决 DEC-005,DEC-012,DEC-013 |
| REQ-AIGICRM-requirements-S02 | docs/REQUIREMENTS.md#2. 角色与授权体系 | functional | 4 | 4 | 14 |  | 17 | 被 4 个场景覆盖（L2）；有裁决 DEC-015,DEC-016 |
| REQ-AIGICRM-requirements-S03 | docs/REQUIREMENTS.md#3. 功能全景(按模块,详见 manifest 逐条) | functional | 65 | 48 | 252 | 7 | 148 | 总览条款；被 48 个场景覆盖（L2）；有裁决 DEC-001,DEC-002,DEC-003 |
| REQ-AIGICRM-requirements-S04 | docs/REQUIREMENTS.md#4. 业务流程索引(business/ 逐篇) | functional | 9 | 16 | 44 | 2 | 28 | 总览条款；被 16 个场景覆盖（L2）；有裁决 DEC-014,DEC-015,DEC-018 |
| REQ-AIGICRM-requirements-S05 | docs/REQUIREMENTS.md#5. 关键规则数值(生产现值,2026-11-02 口径批更新) | functional | 4 | 5 | 37 | 2 | 20 | 被 5 个场景覆盖（L2）；有裁决 DEC-012,DEC-013,DEC-014 |
| REQ-AIGICRM-requirements-S06 | docs/REQUIREMENTS.md#6. 未决事项(截至 2026-09-24 晚) | non-functional | 5 | 6 | 23 | 1 | 18 | 被 6 个场景覆盖（L2）；有裁决 DEC-008,DEC-009,DEC-030 |
| REQ-AIGICRM-requirements-S07 | docs/REQUIREMENTS.md#7. 文档地图与维护规则 | non-functional |  |  |  |  |  | 无功能链接（文档/约束） |
| REQ-AIGICRM-approval-S01 | docs/business/approval.md#1. 单据模型 | functional | 3 | 5 | 7 | 2 | 11 | 被 5 个场景覆盖（L2）；有裁决 DEC-015,DEC-024 |
| REQ-AIGICRM-approval-S02 | docs/business/approval.md#2. 审批流解析(提交时定节点) | functional | 3 | 4 | 7 | 2 | 9 | 被 4 个场景覆盖（L2） |
| REQ-AIGICRM-approval-S03 | docs/business/approval.md#3. 审批人操作 | functional | 3 | 4 | 7 | 2 | 7 | 被 4 个场景覆盖（L2）；有裁决 DEC-024 |
| REQ-AIGICRM-approval-S04 | docs/business/approval.md#4. 审批通过后的执行动作(applyApprovalAction) | functional | 4 | 6 | 7 | 2 | 15 | 被 6 个场景覆盖（L2）；有裁决 DEC-030 |
| REQ-AIGICRM-approval-S05 | docs/business/approval.md#4.1 storage 存储空间申请(D1=A 2026-10-18) | functional | 3 | 6 | 7 | 2 | 11 | 被 6 个场景覆盖（L2）；有裁决 DEC-018 |
| REQ-AIGICRM-approval-S06 | docs/business/approval.md#5. 提交侧校验(以 claim 为例) | functional | 3 | 3 | 7 | 2 | 12 | 被 3 个场景覆盖（L2）；有裁决 DEC-030 |
| REQ-AIGICRM-approval-S07 | docs/business/approval.md#6. 数据范围 | functional | 3 | 6 | 9 |  | 10 | 被 6 个场景覆盖（L2）；有裁决 DEC-015,DEC-016,DEC-024 |
| REQ-AIGICRM-customer-lifecycle-S01 | docs/business/customer-lifecycle.md#0. 三态不变量(裁决 2026-09-24) | functional | 4 | 7 | 68 |  | 13 | 被 7 个场景覆盖（L2）；有裁决 DEC-014,DEC-015,DEC-030 |
| REQ-AIGICRM-customer-lifecycle-S02 | docs/business/customer-lifecycle.md#1. 状态机 | functional | 3 | 6 | 37 |  | 13 | 被 6 个场景覆盖（L2）；有裁决 DEC-013,DEC-014,DEC-015 |
| REQ-AIGICRM-customer-lifecycle-S03 | docs/business/customer-lifecycle.md#2. 创建与归属 | functional | 2 | 2 | 30 | 1 | 12 | 被 2 个场景覆盖（L2）；有裁决 DEC-011,DEC-012,DEC-013 |
| REQ-AIGICRM-customer-lifecycle-S04 | docs/business/customer-lifecycle.md#3. 保护期与到期日(唯一公式) | functional | 5 | 6 | 37 | 2 | 21 | 被 6 个场景覆盖（L2）；有裁决 DEC-012,DEC-013,DEC-014 |
| REQ-AIGICRM-customer-lifecycle-S05 | docs/business/customer-lifecycle.md#4. 延期流程 | functional | 3 | 5 | 37 | 3 | 16 | 被 5 个场景覆盖（L2）；有裁决 DEC-012,DEC-013,DEC-017 |
| REQ-AIGICRM-customer-lifecycle-S06 | docs/business/customer-lifecycle.md#5. 每日凌晨检查(2:00,CustomerExpireTask) | functional | 2 | 2 | 7 |  | 5 | 被 2 个场景覆盖（L2）；有裁决 DEC-013,DEC-015 |
| REQ-AIGICRM-customer-lifecycle-S07 | docs/business/customer-lifecycle.md#6. 公海池 | functional | 7 | 4 | 9 | 2 | 23 | 被 4 个场景覆盖（L2）；有裁决 DEC-006,DEC-007,DEC-008 |
| REQ-AIGICRM-customer-lifecycle-S08 | docs/business/customer-lifecycle.md#7. 转移(2026-09-19 PR-09 上线,09-24 补 fail-fast) | functional | 3 | 4 | 7 | 2 | 10 | 被 4 个场景覆盖（L2） |
| REQ-AIGICRM-customer-lifecycle-S09 | docs/business/customer-lifecycle.md#8. 分享 | functional | 1 | 1 |  |  | 1 | 被 1 个场景覆盖（L2） |
| REQ-AIGICRM-customer-lifecycle-S10 | docs/business/customer-lifecycle.md#9. 编辑边界 | functional | 2 | 3 | 30 | 1 | 9 | 被 3 个场景覆盖（L2）；有裁决 DEC-012,DEC-013,DEC-017 |
| REQ-AIGICRM-file-center-S01 | docs/business/file-center.md#1. 权限码与操作面 | functional | 8 | 4 | 36 |  | 14 | 被 4 个场景覆盖（L2）；有裁决 DEC-015,DEC-017,DEC-018 |
| REQ-AIGICRM-file-center-S02 | docs/business/file-center.md#2. 文件夹 ACL 模型(【更正 2026-10-08 需求对齐】按实际实现记录) | functional | 2 | 2 | 33 |  | 10 | 被 2 个场景覆盖（L2）；有裁决 DEC-019,DEC-020 |
| REQ-AIGICRM-file-center-S04 | docs/business/file-center.md#3.1 配额与计费 | functional | 3 | 7 | 7 | 2 | 11 | 被 7 个场景覆盖（L2）；有裁决 DEC-015,DEC-024 |
| REQ-AIGICRM-file-center-S05 | docs/business/file-center.md#3.2 申请资格(不新增权限码) | functional | 3 | 4 | 12 |  | 13 | 被 4 个场景覆盖（L2）；有裁决 DEC-015,DEC-016 |
| REQ-AIGICRM-file-center-S06 | docs/business/file-center.md#3.3 申请与审批 | functional | 3 | 7 | 7 | 2 | 11 | 被 7 个场景覆盖（L2）；有裁决 DEC-015,DEC-024 |
| REQ-AIGICRM-file-center-S07 | docs/business/file-center.md#4. 分享与下载 | functional | 2 | 2 |  |  | 1 | 被 2 个场景覆盖（L2）；有裁决 DEC-019,DEC-020 |
| REQ-AIGICRM-file-center-S08 | docs/business/file-center.md#5. 文件与客户关联(ADR-20260909) | functional | 2 | 3 |  |  | 4 | 被 3 个场景覆盖（L2）；有裁决 DEC-018,DEC-027 |
| REQ-AIGICRM-finance-S01 | docs/business/finance.md#1. 数据模型 | functional | 2 | 3 | 30 | 1 | 11 | 被 3 个场景覆盖（L2）；有裁决 DEC-013,DEC-014,DEC-021 |
| REQ-AIGICRM-finance-S02 | docs/business/finance.md#2. 权限 | functional | 2 | 3 | 30 | 1 | 11 | 被 3 个场景覆盖（L2）；有裁决 DEC-013,DEC-014,DEC-021 |
| REQ-AIGICRM-finance-S03 | docs/business/finance.md#3. 与保护期的联动(核心业务规则) | functional | 2 | 4 |  | 1 | 12 | 被 4 个场景覆盖（L2）；有裁决 DEC-013,DEC-015,DEC-021 |
| REQ-AIGICRM-finance-S04 | docs/business/finance.md#4. 与提醒的联动 | functional | 3 | 3 | 7 |  | 5 | 被 3 个场景覆盖（L2）；有裁决 DEC-013,DEC-015 |
| REQ-AIGICRM-finance-S05 | docs/business/finance.md#5. 已核实(原"待核实"段, 2026-10-12 收口) | functional | 5 | 7 | 31 | 2 | 20 | 被 7 个场景覆盖（L2）；有裁决 DEC-012,DEC-013,DEC-014 |
| REQ-AIGICRM-incentive-S01 | docs/business/incentive.md#1. 分类体系 | functional | 2 | 2 | 15 |  | 7 | 被 2 个场景覆盖（L2）；有裁决 DEC-005,DEC-027 |
| REQ-AIGICRM-incentive-S02 | docs/business/incentive.md#2. 分值与佐证 | functional | 3 | 2 |  |  | 4 | 被 2 个场景覆盖（L2）；有裁决 DEC-027 |
| REQ-AIGICRM-incentive-S03 | docs/business/incentive.md#2.1 佐证槽位体系(2026-10-18 决策5 补记转正) | functional | 4 | 4 | 3 |  | 4 | 被 4 个场景覆盖（L2）；有裁决 DEC-015,DEC-018,DEC-019 |
| REQ-AIGICRM-incentive-S04 | docs/business/incentive.md#3. 分享制可见性(激励模块独立于数据范围体系) | functional | 3 | 2 | 15 |  | 6 | 被 2 个场景覆盖（L2）；有裁决 DEC-003,DEC-005,DEC-027 |
| REQ-AIGICRM-incentive-S05 | docs/business/incentive.md#4. 排行口径(三处,注意差异) | functional | 2 | 1 |  |  | 7 | 被 1 个场景覆盖（L2）；有裁决 DEC-004 |
| REQ-AIGICRM-incentive-S06 | docs/business/incentive.md#5. 阅读跟踪 | functional | 4 | 3 | 15 |  | 8 | 被 3 个场景覆盖（L2）；有裁决 DEC-005,DEC-027 |
| REQ-AIGICRM-incentive-S07 | docs/business/incentive.md#6. 上传 | functional | 2 | 3 |  |  | 4 | 被 3 个场景覆盖（L2）；有裁决 DEC-018,DEC-027 |
| REQ-AIGICRM-invariants-S02 | docs/business/invariants.md#INV-01 保护期承诺不可被缩短 ⭐ | non-functional | 5 | 6 | 39 | 2 | 17 | 被 6 个场景覆盖（L2）；有裁决 DEC-008,DEC-009,DEC-012 |
| REQ-AIGICRM-invariants-S03 | docs/business/invariants.md#INV-02 客户三态与终态保护 | non-functional | 4 | 4 | 39 | 1 | 14 | 被 4 个场景覆盖（L2）；有裁决 DEC-008,DEC-009,DEC-030 |
| REQ-AIGICRM-invariants-S04 | docs/business/invariants.md#INV-03 开票日纯推导 | non-functional | 3 | 6 | 31 | 1 | 14 | 被 6 个场景覆盖（L2）；有裁决 DEC-012,DEC-013,DEC-014 |
| REQ-AIGICRM-invariants-S05 | docs/business/invariants.md#INV-04 作废不产生效力但留痕 | non-functional | 2 | 4 |  |  | 6 | 被 4 个场景覆盖（L2）；有裁决 DEC-015 |
| REQ-AIGICRM-invariants-S06 | docs/business/invariants.md#INV-05 死提醒零容忍 | non-functional | 5 | 8 | 37 | 1 | 18 | 被 8 个场景覆盖（L2）；有裁决 DEC-012,DEC-013,DEC-014 |
| REQ-AIGICRM-invariants-S07 | docs/business/invariants.md#INV-06 租户 fail-closed | non-functional | 1 | 1 | 2 |  | 5 | 被 1 个场景覆盖（L2） |
| REQ-AIGICRM-invariants-S08 | docs/business/invariants.md#INV-07 迁移禁硬编码 id | non-functional |  |  |  |  |  | 无功能链接（文档/约束） |
| REQ-AIGICRM-invariants-S10 | docs/business/invariants.md#INV-10 指引可达性 ⭐ | non-functional |  |  |  |  |  | 无功能链接（文档/约束） |
| REQ-AIGICRM-invariants-S11 | docs/business/invariants.md#INV-11 术语单一出处 | non-functional | 3 | 4 | 12 |  | 13 | 被 4 个场景覆盖（L2）；有裁决 DEC-015,DEC-016 |
| REQ-AIGICRM-invariants-S12 | docs/business/invariants.md#INV-12 指标口径三处一致 | non-functional | 5 | 7 | 23 | 1 | 20 | 被 7 个场景覆盖（L2）；有裁决 DEC-008,DEC-009,DEC-015 |
| REQ-AIGICRM-invariants-S14 | docs/business/invariants.md#INV-20 批量替换审例外 | non-functional |  |  |  |  |  | 无功能链接（文档/约束） |
| REQ-AIGICRM-invariants-S15 | docs/business/invariants.md#INV-21 边界数据双向验证 | non-functional |  |  |  |  |  | 无功能链接（文档/约束） |
| REQ-AIGICRM-invariants-S16 | docs/business/invariants.md#INV-22 语义级断言 | non-functional |  |  |  |  |  | 无功能链接（文档/约束） |
| REQ-AIGICRM-invariants-S17 | docs/business/invariants.md#INV-23 干净态出包 | non-functional |  |  |  |  |  | 无功能链接（文档/约束） |
| REQ-AIGICRM-invariants-S18 | docs/business/invariants.md#附: 验证方式汇总 | non-functional | 3 | 3 | 3 |  | 3 | 被 3 个场景覆盖（L2）；有裁决 DEC-015,DEC-018,DEC-019 |
| REQ-AIGICRM-reminder-S01 | docs/business/reminder.md#1. 提醒类型(六种) | functional | 3 | 2 | 7 |  | 5 | 被 2 个场景覆盖（L2）；有裁决 DEC-013,DEC-015 |
| REQ-AIGICRM-reminder-S02 | docs/business/reminder.md#2. 物化与去重(09-24 统一判据) | functional | 2 | 2 | 6 |  | 5 | 被 2 个场景覆盖（L2）；有裁决 DEC-015 |
| REQ-AIGICRM-reminder-S03 | docs/business/reminder.md#3. 跟进语义 | functional | 2 | 2 | 6 |  | 5 | 被 2 个场景覆盖（L2）；有裁决 DEC-015 |
| REQ-AIGICRM-reminder-S04 | docs/business/reminder.md#4. 角标 | functional | 5 | 8 | 37 | 1 | 18 | 被 8 个场景覆盖（L2）；有裁决 DEC-012,DEC-013,DEC-014 |
| REQ-AIGICRM-reminder-S05 | docs/business/reminder.md#5. 可见性 | functional | 3 | 3 | 7 |  | 5 | 被 3 个场景覆盖（L2）；有裁决 DEC-013,DEC-015 |
| REQ-AIGICRM-reminder-S06 | docs/business/reminder.md#6. 死 pending 清理(常驻钩子 + 历史清偿) | functional | 5 | 8 | 37 | 1 | 18 | 被 8 个场景覆盖（L2）；有裁决 DEC-012,DEC-013,DEC-014 |
| REQ-AIGICRM-reminder-S07 | docs/business/reminder.md#7. 提醒管理页取数结构(2026-10-08 更新:主体优化已实施) | functional | 3 | 6 | 31 | 1 | 14 | 被 6 个场景覆盖（L2）；有裁决 DEC-012,DEC-013,DEC-014 |
| REQ-AIGICRM-score-S01 | docs/business/score.md#1. 三层模型 | functional | 1 | 1 | 8 |  | 3 | 被 1 个场景覆盖（L2） |
| REQ-AIGICRM-score-S02 | docs/business/score.md#2. 权限与操作面 | functional | 1 | 1 | 8 |  | 3 | 被 1 个场景覆盖（L2） |
| REQ-AIGICRM-score-S03 | docs/business/score.md#3. 可见性口径 | functional | 1 | 1 | 8 |  | 6 | 被 1 个场景覆盖（L2）；有裁决 DEC-025 |
| REQ-AIGICRM-score-S04 | docs/business/score.md#4. 页面入口 | functional | 5 | 8 | 39 | 1 | 18 | 被 8 个场景覆盖（L2）；有裁决 DEC-012,DEC-013,DEC-014 |
| REQ-AIGICRM-security-auth-S01 | docs/business/security-auth.md#1. 登录与限流 | functional | 1 | 1 | 11 |  | 6 | 被 1 个场景覆盖（L2） |
| REQ-AIGICRM-security-auth-S02 | docs/business/security-auth.md#2. JWT 与会话 | functional | 2 | 3 | 9 |  | 11 | 被 3 个场景覆盖（L2）；有裁决 DEC-039,DEC-040 |
| REQ-AIGICRM-security-auth-S03 | docs/business/security-auth.md#3. 密码策略 | functional | 2 | 4 | 11 |  | 8 | 被 4 个场景覆盖（L2）；有裁决 DEC-016 |
| REQ-AIGICRM-security-auth-S04 | docs/business/security-auth.md#4. 端点暴露面(与探活) | functional | 2 | 3 | 11 |  | 11 | 被 3 个场景覆盖（L2）；有裁决 DEC-040 |
| REQ-AIGICRM-security-auth-S05 | docs/business/security-auth.md#5. 越权防护要点 | non-functional |  |  |  |  |  | 无功能链接（文档/约束） |
| REQ-AIGICRM-system-admin-S01 | docs/business/system-admin.md#1. 管理边界:admin 与组织管理员(orgAdmin) | functional | 1 | 2 | 4 |  | 5 | 被 2 个场景覆盖（L2）；有裁决 DEC-015 |
| REQ-AIGICRM-system-admin-S02 | docs/business/system-admin.md#2. 用户管理规则 | functional | 3 | 3 | 7 |  | 13 | 被 3 个场景覆盖（L2）；有裁决 DEC-015,DEC-016 |
| REQ-AIGICRM-system-admin-S03 | docs/business/system-admin.md#3. 角色与权限管理 | functional | 1 | 1 | 5 |  | 5 | 被 1 个场景覆盖（L2） |
| REQ-AIGICRM-system-admin-S04 | docs/business/system-admin.md#4. 岗位/组织/配置/字典/日志 | functional | 1 | 1 | 4 |  | 5 | 被 1 个场景覆盖（L2） |
| REQ-AIGICRM-system-admin-S05 | docs/business/system-admin.md#4.1 回收站(已删除客户/已删除人员,2026-10-18) | functional | 4 | 6 | 46 | 1 | 16 | 被 6 个场景覆盖（L2）；有裁决 DEC-008,DEC-009,DEC-030 |
| REQ-AIGICRM-system-admin-S06 | docs/business/system-admin.md#5. 已知待裁决口径(非缺陷,产品决定) | functional | 1 | 1 | 35 |  | 5 | 被 1 个场景覆盖（L2） |
| REQ-AIGICRM-task-S01 | docs/business/task.md#1. 权限与操作面 | functional | 2 | 2 |  |  | 3 | 被 2 个场景覆盖（L2）；有裁决 DEC-022,DEC-023,DEC-036 |
| REQ-AIGICRM-task-S02 | docs/business/task.md#2. 可见性(含 IDOR 收口) | functional | 1 | 2 |  |  | 3 | 被 2 个场景覆盖（L2）；有裁决 DEC-023,DEC-036 |
| REQ-AIGICRM-task-S03 | docs/business/task.md#3. 状态机与超期 | functional | 1 | 2 |  |  | 1 | 被 2 个场景覆盖（L2）；有裁决 DEC-022,DEC-023,DEC-036 |
| REQ-AIGICRM-task-S04 | docs/business/task.md#4. 工作台联动 | functional | 2 | 3 | 14 |  | 8 | 被 3 个场景覆盖（L2）；有裁决 DEC-023,DEC-036,DEC-038 |
| REQ-AIGICRM-task-S05 | docs/business/task.md#5. 权限行登记状态 | non-functional |  |  |  |  |  | 无功能链接（文档/约束） |
| REQ-AIGICRM-visibility-S01 | docs/business/visibility.md#1. 数据范围七档(DataScopeType 有效值, 2026-10-12 核对) | functional | 3 | 3 | 9 |  | 13 | 被 3 个场景覆盖（L2）；有裁决 DEC-015,DEC-016 |
| REQ-AIGICRM-visibility-S02 | docs/business/visibility.md#2. 集团归属链(fail-closed) | functional | 2 | 1 | 7 |  | 7 | 被 1 个场景覆盖（L2） |
| REQ-AIGICRM-visibility-S03 | docs/business/visibility.md#3. 两类"选人/筛选"下拉的分工(09-24 定型) | functional | 2 | 2 |  |  | 4 | 被 2 个场景覆盖（L2） |
| REQ-AIGICRM-visibility-S04 | docs/business/visibility.md#4. 各模块可见性口径对照(易混淆,逐个记) | functional | 6 | 10 | 62 |  | 22 | 被 10 个场景覆盖（L2）；有裁决 DEC-005,DEC-014,DEC-015 |
| REQ-AIGICRM-visibility-S05 | docs/business/visibility.md#5. 排查姿势(沉淀自三次实战) | non-functional |  |  |  |  |  | 无功能链接（文档/约束） |
| REQ-AIGICRM-fabushi-business-completeness-20261117-S01 | docs/fabushi-business-completeness-20261117.md#一、业务流与验证状态 | non-functional | 5 | 6 | 8 |  | 17 | 被 6 个场景覆盖（L2）；有裁决 DEC-013,DEC-015,DEC-017 |
| REQ-AIGICRM-fabushi-business-completeness-20261117-S02 | docs/fabushi-business-completeness-20261117.md#二、2026-11-17 修复项 | non-functional |  |  |  |  |  | 无功能链接（文档/约束） |
| REQ-AIGICRM-fabushi-business-completeness-20261117-S03 | docs/fabushi-business-completeness-20261117.md#三、仍存在的完整性缺口（如实披露） | non-functional | 3 | 3 | 3 |  | 3 | 被 3 个场景覆盖（L2）；有裁决 DEC-015,DEC-018,DEC-019 |
| REQ-AIGICRM-fabushi-business-completeness-20261117-S04 | docs/fabushi-business-completeness-20261117.md#四、门禁与清单的衔接 | non-functional | 3 | 4 | 35 |  | 17 | 被 4 个场景覆盖（L2）；有裁决 DEC-001,DEC-002,DEC-017 |
| REQ-AIGICRM-fabushi-business-completeness-20261117-S05 | docs/fabushi-business-completeness-20261117.md#五、2026-11-17 T5 补测发现的上传边界缺口 → ✅ 已修复（同日，待生产发布） | non-functional | 4 | 4 | 11 |  | 6 | 被 4 个场景覆盖（L2）；有裁决 DEC-002,DEC-015,DEC-018 |
| REQ-AIGICRM-fabushi-business-completeness-20261117-S06 | docs/fabushi-business-completeness-20261117.md#六、2026-11-23 需求变更（D1–D28）落地状态 | non-functional | 5 | 8 | 35 | 1 | 23 | 被 8 个场景覆盖（L2）；有裁决 DEC-012,DEC-013,DEC-014 |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S01 | 03-阶段/02-需求/REQUIREMENT-DELTA-20261122.md#〇、Q 裁决记录（2026-11-22/23 用户逐项拍板） | functional | 3 | 3 | 18 |  | 16 | 被 3 个场景覆盖（L2）；有裁决 DEC-028,DEC-038 |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S02 | 03-阶段/02-需求/REQUIREMENT-DELTA-20261122.md#一、变更总览（一句话） | functional | 4 | 5 | 35 |  | 19 | 被 5 个场景覆盖（L2）；有裁决 DEC-001,DEC-002,DEC-017 |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S03 | 03-阶段/02-需求/REQUIREMENT-DELTA-20261122.md#二、现状基线核验（证据） | functional | 5 | 6 | 4 |  | 15 | 被 6 个场景覆盖（L2）；有裁决 DEC-015,DEC-017,DEC-018 |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S04 | 03-阶段/02-需求/REQUIREMENT-DELTA-20261122.md#三、变更表（D1–D17） | functional | 5 | 9 | 11 | 2 | 20 | 被 9 个场景覆盖（L2）；有裁决 DEC-015,DEC-024,DEC-028 |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S05 | 03-阶段/02-需求/REQUIREMENT-DELTA-20261122.md#原 20261011 需求对照（本批不新增开发，仅核对差距） | functional | 5 | 5 | 10 |  | 13 | 被 5 个场景覆盖（L2）；有裁决 DEC-013,DEC-015,DEC-028 |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S06 | 03-阶段/02-需求/REQUIREMENT-DELTA-20261122.md#四、明确不改（U，防顺手重构） | functional | 4 | 6 | 9 | 1 | 17 | 被 6 个场景覆盖（L2）；有裁决 DEC-008,DEC-009,DEC-017 |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S07 | 03-阶段/02-需求/REQUIREMENT-DELTA-20261122.md#五、影响面初判（T2 细化） | functional | 4 | 4 | 35 |  | 17 | 被 4 个场景覆盖（L2）；有裁决 DEC-001,DEC-002,DEC-017 |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S08 | 03-阶段/02-需求/REQUIREMENT-DELTA-20261122.md#六、分期建议（待用户裁决） | functional | 5 | 6 | 8 |  | 16 | 被 6 个场景覆盖（L2）；有裁决 DEC-013,DEC-015,DEC-017 |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S09 | 03-阶段/02-需求/REQUIREMENT-DELTA-20261122.md#已裁决（微信读书借鉴范围，2026-11-22 用户两轮拍板） | functional | 1 | 2 |  |  | 7 | 被 2 个场景覆盖（L2）；有裁决 DEC-017,DEC-028,DEC-029 |
| REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S10 | 03-阶段/02-需求/REQUIREMENT-DELTA-20261122.md#七、待确认问题（Q1–Q12） | functional | 5 | 5 | 11 |  | 14 | 被 5 个场景覆盖（L2）；有裁决 DEC-013,DEC-015,DEC-028 |

## 附录 B：场景—功能—接口映射（56 条）

这张表是人工核对过的映射源，保存在 `alignment/scene_features.yaml`。它不按模块粗分，而是逐场景列直接相关的功能点和接口。

| 场景 | 需求 | 功能点 | 条款 | 接口数 | 接口样例 | 直接表 | 结论 |
|---|---|---|---|---|---|---|---|
| AUTH-01 | REQ-AUTH-001 | auth.login、auth.currentUser | REQ-AIGICRM-security-auth-S03、REQ-AIGICRM-security-auth-S01、REQ-AIGICRM-security-auth-S04 | 4 | /api/auth/login、/api/auth/info | 4 | 静态部分：有差异/裁决；运行态未验 |
| AUTH-02 | REQ-AUTH-002 | auth.passwordRecovery | REQ-AIGICRM-security-auth-S02 | 3 | /api/auth/forgot-password/lookup、/api/auth/forgot-password/send-code | 2 | 静态部分：有差异/裁决；运行态未验 |
| AUTH-03 | REQ-AUTH-003 | auth.profile、auth.currentUser | REQ-AIGICRM-security-auth-S02、REQ-AIGICRM-security-auth-S03、REQ-AIGICRM-security-auth-S04 | 3 | /api/auth/info、/api/auth/logout | 4 | 静态一致（L2）；运行态未验 |
| DASH-01 | REQ-DASH-001 | dashboard.view | REQ-AIGICRM-task-S04、REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S01、REQ-AIGICRM-invariants-S12 | 5 | /api/approval/statistics、/api/customer/statistics | 4 | 静态部分：有差异/裁决；运行态未验 |
| CUST-01 | REQ-CUST-001 | customer.list、customer.filter、customer.export | REQ-AIGICRM-customer-lifecycle-S02、REQ-AIGICRM-invariants-S04、REQ-AIGICRM-reminder-S07 | 5 | /api/customer/list、/api/customer/list/counts-by-filter | 2 | 静态部分：有差异/裁决；运行态未验 |
| CUST-02 | REQ-CUST-002 | customer.add、customer.contact、customer.fieldPermission | REQ-AIGICRM-customer-lifecycle-S03、REQ-AIGICRM-customer-lifecycle-S04、REQ-AIGICRM-invariants-S02 | 3 | /api/customer/add、/api/customer/full | 3 | 静态部分：有差异/裁决；运行态未验 |
| CUST-03 | REQ-CUST-003 | customer.detail、customer.contact、customer.timeline、customer.indicator、customer.finance、customer.relationship | REQ-AIGICRM-finance-S05、REQ-AIGICRM-finance-S01、REQ-AIGICRM-finance-S02 | 17 | /api/customer/{id}、/api/customer/{id} | 9 | 静态部分：有差异/裁决；运行态未验 |
| CUST-04 | REQ-CUST-004 | customer.finance、customer.indicator、customer.relationship | REQ-AIGICRM-finance-S05、REQ-AIGICRM-finance-S01、REQ-AIGICRM-finance-S02 | 7 | /api/customer/{id}/invoices、/api/customer/{id}/stage-amounts | 5 | 静态部分：有差异/裁决；运行态未验 |
| CUST-05 | REQ-CUST-005 | customer.edit、customer.fieldPermission | REQ-AIGICRM-customer-lifecycle-S04、REQ-AIGICRM-invariants-S02、REQ-AIGICRM-customer-lifecycle-S03 | 6 | /api/customer/{id}、/api/customer/{id} | 2 | 静态一致（L2）；运行态未验 |
| CUST-06 | REQ-CUST-006 | customer.transfer、approval.submit、approval.list | REQ-AIGICRM-approval-S01、REQ-AIGICRM-approval-S06、REQ-AIGICRM-customer-lifecycle-S08 | 3 | /api/approval/list、/api/approval/{id} | 4 | 静态部分：有差异/裁决；运行态未验 |
| CUST-07 | REQ-CUST-007 | customer.share、customer.detail | REQ-AIGICRM-customer-lifecycle-S09、REQ-AIGICRM-finance-S01、REQ-AIGICRM-finance-S02 | 3 | /api/customer/{id}/shares、/api/customer/{id}/shares | 1 | 静态一致（L2）；运行态未验 |
| CUST-08 | REQ-CUST-008 | customer.release、sea.list | REQ-AIGICRM-customer-lifecycle-S07、REQ-AIGICRM-customer-lifecycle-S10、REQ-AIGICRM-approval-S04 | 2 | /api/customer/{id}/release、/api/sea/list | 3 | 静态部分：有差异/裁决；运行态未验 |
| CUST-09 | REQ-CUST-009 | customer.import、customer.export、customer.list | REQ-AIGICRM-customer-lifecycle-S02、REQ-AIGICRM-invariants-S04、REQ-AIGICRM-reminder-S07 | 3 | /api/customer/import、/api/customer/import/template | 3 | 静态部分：有差异/裁决；运行态未验 |
| TASK-01 | REQ-TASK-001 | task.view、task.manage | REQ-AIGICRM-task-S01、REQ-AIGICRM-task-S02、REQ-AIGICRM-task-S03 | 4 | /api/task/list、/api/task/ | 1 | 静态部分：有差异/裁决；运行态未验 |
| TASK-02 | REQ-TASK-002 | task.manage、task.view | REQ-AIGICRM-task-S01、REQ-AIGICRM-task-S02、REQ-AIGICRM-task-S03 | 5 | /api/task/{id}、/api/task/{id}/complete | 1 | 静态部分：有差异/裁决；运行态未验 |
| FILE-01 | REQ-FILE-001 | file.upload、file.folderManage | REQ-AIGICRM-file-center-S01、REQ-AIGICRM-file-center-S02、REQ-AIGICRM-file-center-S08 | 6 | /api/file/upload、/api/file/chunk/init | 3 | 静态部分：有差异/裁决；运行态未验 |
| FILE-02 | REQ-FILE-002 | file.list、file.download、file.textView | REQ-AIGICRM-file-center-S01、REQ-AIGICRM-invariants-S18、REQ-AIGICRM-fabushi-business-completeness-20261117-S03 | 8 | /api/file/download-token、/api/file/list | 4 | 静态部分：有差异/裁决；运行态未验 |
| FILE-03 | REQ-FILE-003 | file.share、file.replace、file.delete、system.recycle | REQ-AIGICRM-file-center-S01、REQ-AIGICRM-file-center-S07、REQ-AIGICRM-customer-lifecycle-S01 | 12 | /api/file/{id}、/api/file/{id}/replace | 4 | 静态一致（L2）；运行态未验 |
| FILE-04 | REQ-FILE-004 | file.folderManage、file.permConfig、file.upload | REQ-AIGICRM-file-center-S01、REQ-AIGICRM-file-center-S02、REQ-AIGICRM-file-center-S08 | 15 | /api/file/folders、/api/file/folders | 5 | 静态一致（L2）；运行态未验 |
| INC-01 | REQ-INC-001 | incentive.upload、incentive.index | REQ-AIGICRM-file-center-S08、REQ-AIGICRM-incentive-S01、REQ-AIGICRM-incentive-S07 | 6 | /api/incentive/categories、/api/incentive/categories | 3 | 静态部分：有差异/裁决；运行态未验 |
| INC-02 | REQ-INC-002 | incentive.search、incentive.markRead、incentive.customerDetail | REQ-AIGICRM-incentive-S04、REQ-AIGICRM-incentive-S01、REQ-AIGICRM-incentive-S06 | 8 | /api/incentive/categories、/api/incentive/categories | 4 | 静态部分：有差异/裁决；运行态未验 |
| INC-03 | REQ-INC-003 | incentive.stats、incentive.readStats、incentive.readRanking、incentive.personRank | REQ-AIGICRM-incentive-S05、REQ-AIGICRM-incentive-S04 | 6 | /api/incentive/score/customer/{customerId}、/api/incentive/scoreboard | 3 | 静态部分：有差异/裁决；运行态未验 |
| INC-04 | REQ-INC-004 | incentive.recordEdit、incentive.recordDelete | REQ-AIGICRM-incentive-S02、REQ-AIGICRM-incentive-S06 | 3 | /api/incentive/records/{id}、/api/incentive/records/{id}/remove-file | 3 | 静态一致（L2）；运行态未验 |
| REM-01 | REQ-REM-001 | reminder.list、reminder.notification | REQ-AIGICRM-reminder-S02、REQ-AIGICRM-reminder-S01、REQ-AIGICRM-customer-lifecycle-S06 | 3 | /api/reminder/expiring-list、/api/reminder/list | 1 | 静态一致（L2）；运行态未验 |
| REM-02 | REQ-REM-002 | reminder.process | REQ-AIGICRM-reminder-S03、REQ-AIGICRM-finance-S04、REQ-AIGICRM-reminder-S05 | 3 | /api/reminder/{id}、/api/reminder/{id}/process | 1 | 静态一致（L2）；运行态未验 |
| REM-03 | REQ-REM-003 | reminder.expiring、reminder.notification | REQ-AIGICRM-reminder-S01、REQ-AIGICRM-customer-lifecycle-S06、REQ-AIGICRM-reminder-S02 | 3 | /api/reminder/expiring-list、/api/reminder/ensure-expiring | 2 | 静态部分：待运行/未决；运行态未验 |
| APR-01 | REQ-APR-001 | approval.submit | REQ-AIGICRM-approval-S01、REQ-AIGICRM-approval-S02、REQ-AIGICRM-approval-S05 | 1 | /api/approval/submit | 4 | 静态部分：有差异/裁决；运行态未验 |
| APR-02 | REQ-APR-002 | approval.list、approval.detail | REQ-AIGICRM-approval-S01、REQ-AIGICRM-approval-S07、REQ-AIGICRM-approval-S03 | 3 | /api/approval/list、/api/approval/{id} | 2 | 静态部分：有差异/裁决；运行态未验 |
| APR-03 | REQ-APR-003 | approval.approve | REQ-AIGICRM-approval-S02、REQ-AIGICRM-approval-S03、REQ-AIGICRM-approval-S05 | 1 | /api/approval/{id}/approve | 2 | 静态部分：待运行/未决；运行态未验 |
| APR-04 | REQ-APR-004 | approval.reject、approval.approve | REQ-AIGICRM-approval-S02、REQ-AIGICRM-approval-S03、REQ-AIGICRM-approval-S05 | 3 | /api/approval/{id}/nodes/{nodeId}/transfer、/api/approval/{id}/reject | 2 | 静态一致（L2）；运行态未验 |
| APR-05 | REQ-APR-005 | approval.list、approval.detail | REQ-AIGICRM-approval-S01、REQ-AIGICRM-approval-S07、REQ-AIGICRM-approval-S03 | 3 | /api/approval/list、/api/approval/statistics | 2 | 静态部分：待运行/未决；运行态未验 |
| SEA-01 | REQ-SEA-001 | sea.list、sea.claim | REQ-AIGICRM-invariants-S03、REQ-AIGICRM-system-admin-S05、REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S06 | 3 | /api/approval/submit、/api/sea/list | 2 | 静态部分：待运行/未决；运行态未验 |
| SEA-02 | REQ-SEA-002 | customer.release、sea.list | REQ-AIGICRM-customer-lifecycle-S07、REQ-AIGICRM-customer-lifecycle-S10、REQ-AIGICRM-approval-S04 | 2 | /api/customer/{id}/release、/api/sea/list | 3 | 静态部分：有差异/裁决；运行态未验 |
| SEA-03 | REQ-SEA-003 | sea.config、sea.edit、sea.import、sea.delete | REQ-AIGICRM-customer-lifecycle-S07、REQ-AIGICRM-invariants-S03、REQ-AIGICRM-system-admin-S05 | 8 | /api/sea/pool/{id}、/api/sea/import | 4 | 静态部分：有差异/裁决；运行态未验 |
| STAT-01 | REQ-STAT-001 | statistics.dashboard | REQ-AIGICRM-finance-S03、REQ-AIGICRM-invariants-S05、REQ-AIGICRM-invariants-S12 | 5 | /api/statistics/dashboard、/api/statistics/daily-stats | 4 | 静态部分：待运行/未决；运行态未验 |
| STAT-02 | REQ-STAT-002 | statistics.customerRankings | REQ-AIGICRM-invariants-S05 | 1 | /api/statistics/customer-rankings | 3 | 静态一致（L2）；运行态未验 |
| STAT-03 | REQ-STAT-003 | customer.indicator、statistics.customerRankings | REQ-AIGICRM-invariants-S05 | 2 | /api/statistics/indicator-stats、/api/statistics/customer-rankings | 3 | 静态一致（L2）；运行态未验 |
| SCORE-01 | REQ-SCORE-001 | score.entry | REQ-AIGICRM-score-S01、REQ-AIGICRM-score-S02、REQ-AIGICRM-score-S04 | 5 | /api/score/items、/api/score/items/{id} | 3 | 静态部分：有差异/裁决；运行态未验 |
| SCORE-02 | REQ-SCORE-002 | score.ranking | REQ-AIGICRM-score-S03、REQ-AIGICRM-score-S04 | 4 | /api/score/ranking、/api/score/ranking/stats | 2 | 静态部分：有差异/裁决；运行态未验 |
| SYS-01 | REQ-SYS-001 | system.user | REQ-AIGICRM-system-admin-S01、REQ-AIGICRM-file-center-S05、REQ-AIGICRM-invariants-S11 | 7 | /api/system/users/、/api/system/users/{id} | 6 | 静态一致（L2）；运行态未验 |
| SYS-02 | REQ-SYS-002 | system.role、system.permissionMeta | REQ-AIGICRM-system-admin-S02、REQ-AIGICRM-visibility-S01、REQ-AIGICRM-approval-S07 | 11 | /api/system/perm-center/meta、/api/system/perm-center/preview | 6 | 静态部分：有差异/裁决；运行态未验 |
| SYS-03 | REQ-SYS-003 | system.dept、system.group | REQ-AIGICRM-visibility-S02、REQ-AIGICRM-system-admin-S03、REQ-AIGICRM-file-center-S05 | 11 | /api/system/depts/tree、/api/system/depts/ | 5 | 静态一致（L2）；运行态未验 |
| SYS-04 | REQ-SYS-004 | system.position、system.rule | REQ-AIGICRM-system-admin-S04、REQ-AIGICRM-system-admin-S02 | 11 | /api/system/rules/、/api/system/rules/ | 5 | 静态一致（L2）；运行态未验 |
| SYS-05 | REQ-SYS-005 | system.config、system.log | REQ-AIGICRM-invariants-S07、REQ-AIGICRM-system-admin-S06 | 5 | /api/system/audit-logs/、/api/system/configs/ | 3 | 静态一致（L2）；运行态未验 |
| SYS-06 | REQ-SYS-006 | system.recycle | REQ-AIGICRM-customer-lifecycle-S01、REQ-AIGICRM-system-admin-S05 | 8 | /api/system/recycle/customers、/api/system/recycle/users | 2 | 静态一致（L2）；运行态未验 |
| FAB-01 | REQ-FAB-001 | fabushi.browse、fabushi.section | REQ-AIGICRM-fabushi-business-completeness-20261117-S04、REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S02、REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S07 | 7 | /api/fabushi/books/、/api/fabushi/books/{id} | 2 | 静态部分：有差异/裁决；运行态未验 |
| FAB-02 | REQ-FAB-002 | fabushi.reading | REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S09、REQ-AIGICRM-fabushi-business-completeness-20261117-S04、REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S02 | 15 | /api/fabushi/bookmarks/、/api/fabushi/bookmarks/ | 6 | 静态部分：待运行/未决；运行态未验 |
| FAB-03 | REQ-FAB-003 | fabushi.create、fabushi.attachment | REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S01、REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S02、REQ-AIGICRM-fabushi-business-completeness-20261117-S06 | 5 | /api/fabushi/posts/、/api/fabushi/posts/ | 3 | 静态部分：待运行/未决；运行态未验 |
| FAB-04 | REQ-FAB-004 | fabushi.feed、fabushi.community | REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S07、REQ-AIGICRM-fabushi-business-completeness-20261117-S04、REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S01 | 11 | /api/fabushi/posts/、/api/fabushi/posts/{id} | 5 | 静态一致（L2）；运行态未验 |
| FAB-05 | REQ-FAB-005 | fabushi.bookManage、fabushi.contentManage | REQ-AIGICRM-fabushi-business-completeness-20261117-S05 | 7 | /api/fabushi/books/pending、/api/fabushi/books/{id}/approve | 3 | 静态部分：有差异/裁决；运行态未验 |
| FAB-06 | REQ-FAB-006 | fabushi.stats、fabushi.reading | REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S09、REQ-AIGICRM-fabushi-business-completeness-20261117-S04、REQ-AIGICRM-REQUIREMENT-DELTA-20261122-S02 | 7 | /api/fabushi/awaken/status、/api/fabushi/stats/team | 4 | 静态一致（L2）；运行态未验 |
| PROF-01 | REQ-PROF-001 | app.launcher | 无 | 1 | /api/auth/info | 2 | 静态部分：条款缺口；运行态未验 |
| PROF-02 | REQ-PROF-002 | auth.profile、auth.feedback、auth.wechatBinding、auth.legalDocs | REQ-AIGICRM-security-auth-S02、REQ-AIGICRM-security-auth-S04 | 3 | /api/auth/info、/api/auth/logout | 2 | 静态一致（L2）；运行态未验 |
| PROF-03 | REQ-PROF-003 | profile.diagnostic、auth.currentUser | REQ-AIGICRM-security-auth-S03 | 3 | /api/auth/info、/api/auth/perm-epoch | 3 | 静态部分：有差异/裁决；运行态未验 |
| PERM-01 | REQ-PERM-001 | system.role、system.user、system.permissionMeta、auth.currentUser | REQ-AIGICRM-visibility-S01、REQ-AIGICRM-file-center-S05、REQ-AIGICRM-invariants-S11 | 11 | /api/auth/info、/api/auth/perm-epoch | 9 | 静态部分：有差异/裁决；运行态未验 |
| PERM-02 | REQ-PERM-002 | customer.list、approval.list、statistics.dashboard | REQ-AIGICRM-visibility-S04、REQ-AIGICRM-finance-S03、REQ-AIGICRM-invariants-S05 | 5 | /api/approval/list、/api/customer/list | 4 | 静态部分：有差异/裁决；运行态未验 |

## 附录 C：差异与裁决（45 条）

| 编号 | 级别 | 类型 | 差异点 | 影响功能 | 建议/下一步 | 状态 |
|---|---|---|---|---|---|---|
| DEC-AIGICRM-001 | P2 | 实现偏差 | 法布施章节树未复用书目状态门 | fabushi.section, fabushi.browse | 章节树复用书目详情的状态门；或明确章节元数据可公开并让书目详情规则一致。以未授权pending/disabled书目ID做接口负例验证。 | 已记录/已裁决 |
| DEC-AIGICRM-002 | P2 | 实现偏差 | 法布施书目审核状态迁移未定义/未限制 | fabushi.bookManage, fabushi.browse | 在需求中明确pending→approved/rejected、approved↔disabled等状态迁移；按裁决加入状态前置条件、并发条… | 已记录/已裁决 |
| DEC-AIGICRM-003 | P2 | 容量风险 | 激励阅读统计的成员上限 | incentive.readStats | 明确统计仅展示前100成员，或改为不丢成员的分页/聚合方案；补充超限提示和总数。 | 已记录/已裁决 |
| DEC-AIGICRM-004 | P2 | 规格冲突 | 个人排行规格与当前范围过滤实现不一致 | incentive.personRank | 检索并引用2026-11-04后是否有更新的用户裁决；有则同步REQUIREMENTS/business/manifest，否则恢复公司级聚… | 已记录/已裁决 |
| DEC-AIGICRM-005 | P2 | 规格冲突 | 激励查询分享制与组织范围查询实现冲突 | incentive.search | 修订分享制规则/manifest以反映组织范围+本人例外，或按后续有效裁决恢复分享制过滤；同时复核客户排行、阅读标记入口与已读统计采用的口径… | 已记录/已裁决 |
| DEC-AIGICRM-006 | P2 | 实现偏差 | 公海编辑与客户编辑权限双门 | sea.edit | 产品/权限配置需确认池编辑权限是否默认应伴随customer:edit；若维持双门，行操作按钮也组合检查功能码并明确无权原因。 | 已记录/已裁决 |
| DEC-AIGICRM-007 | P2 | 实现偏差 | 公海池配置API校验弱于管理界面 | sea.config | 把名称、可见主体、主体ID/层级和长度约束收敛到服务端，明确是否允许仅按人员可见；添加服务层约束以覆盖非UI调用。 | 已记录/已裁决 |
| DEC-AIGICRM-008 | P2 | 文档/注释冲突 | 公海管理员隐式权限注释与执行不一致 | sea.config, sea.delete | 修正文档和注释，明确admin的池级操作策略；若刻意禁止隐式放行，保持实现与测试并同步需求文档。 | 已记录/已裁决 |
| DEC-AIGICRM-009 | 文档 | 文档冲突 | 公海删除文档权限码过期 | sea.delete | 更新业务流程文档，描述入口功能码与池级删除授权双层机制，并说明仅available池记录可删除及客户/池行一致性约束。 | 已记录/已裁决 |
| DEC-AIGICRM-010 | 信息 | 基线说明 | 全系统源基线 | — | 不是独立Word/PDF源规格；在仓库文件树中未发现全项目专用规格书。 | 已记录/已裁决 |
| DEC-AIGICRM-011 | 一致 | 已核对 | 客户新增表单 | customer.add | 必填为客户全称、开发类型、行业、第一负责人；代码验证到UI规则与创建服务。 | 已记录/已裁决 |
| DEC-AIGICRM-012 | 一致 | 术语说明 | 客户别名/集团名语义 | customer.add, customer.edit | 需求表述须区分“客户所属集团名称”和“系统租户集团”。 | 已记录/已裁决 |
| DEC-AIGICRM-013 | 文档 | 文档冲突 | 客户保护期规则 | customer.detail, customer.edit, customer.finance, … | 旧章节出现360天描述，需求基线应清理旧文本；当前代码执行值需进一步逐分支验算。 | 已记录/已裁决 |
| DEC-AIGICRM-014 | 文档 | 术语冲突 | 客户状态建模 | customer.list, customer.detail | 规格书不能用单个“状态”覆盖 normal/warning/expired/archived/sea 与 active/expiring/e… | 已记录/已裁决 |
| DEC-AIGICRM-015 | 待裁决 | 规格冲突 | 七档业务范围与代码映射 | system.role, system.permissionMeta, system.user, c… | 建议 A，并明确：总部=本集团 all；部门=dept 子树；本部门及以下=dept 子树（与部门同义时合并）；直接下级=team 递归 5… | 待裁决 |
| DEC-AIGICRM-016 | 证据缺口 | 运行态未验 | 权限变化时限 | auth.currentUser, system.role, system.permissionMe… | 不能据服务端事件PASS推导PC/MP端到端目标PASS。 | 已记录/已裁决 |
| DEC-AIGICRM-017 | P2 | 实现偏差 | 小程序已打开页面权限撤销响应 | app.launcher, customer.edit, customer.log, file.te… | 为每个页面明确页面访问码与动作码撤销响应；表单草稿保留并提示保存后刷新，撤销动作码应禁用受限操作，敏感只读页面清空或退出。 | 已记录/已裁决 |
| DEC-AIGICRM-018 | P1 | 实现偏差 | 文件中心H5上传票的权限撤销时效 | file.upload, fabushi.attachment | 需把上传票与权限epoch/权限变更撤销机制关联，或消费时重新验证当前权限；再验证上传过程中撤权的边界。 | 已记录/已裁决 |
| DEC-AIGICRM-019 | P1 | 实现偏差 | 文件授权与private | file.list, file.download, file.delete, file.share,… | 用户要求private仅上传者本人且admin不得看他人private。需收紧私有列表、目录、预览/下载、授权管理等所有通路；验证不会被上级… | 已记录/已裁决 |
| DEC-AIGICRM-020 | P1 | 实现偏差 | private空间读取隔离 | file.list, file.download, file.delete, file.share,… | 执行 A：列表/预览/下载/删除/分享/ACL 全部先判“是否上传者本人”，再做管理员/上级链分支；补 private 读写矩阵回归。 | 已裁决/代码不符 |
| DEC-AIGICRM-021 | 一致 | 基本一致 | 客户财务阶段录入与历史台账 | customer.finance | 后续应审明细对跨年度重叠阶段的校验与并发写入、保存后保护期/提醒一致性；未执行接口行为测试。 | 已记录/已裁决 |
| DEC-AIGICRM-022 | 文档 | 文档冲突 | 任务管理端权限与文档版本 | task.manage | 将task.md更新到最新裁决，说明PC/MP差异、何种任务可转交、移动端操作边界；核对剩余更新/删除能力是否应暴露MP。 | 已记录/已裁决 |
| DEC-AIGICRM-023 | P2 | 实现偏差 | 任务列表admin默认范围与规格不一致 | task.view, task.manage | 确认admin默认页是否应全量；若应全量，代码需要明确admin分支并限制统计/分页一致；若默认我的任务是新裁决，同步修改task.md，避… | 已记录/已裁决 |
| DEC-AIGICRM-024 | P1 | 实现偏差 | 审批空范围下列表/统计可能失去过滤 | approval.list, approval.detail | 补回归场景：perm.read.approval=new、approval:view入口授权存在但范围grant为空、用户无参与单；列表/统… | 已记录/已裁决 |
| DEC-AIGICRM-025 | 文档 | 规格冲突 | 积分排行数据范围三份规格口径不一致 | score.ranking | 将manifest score.ranking的数据范围改为“公司级全员可见”；与积分录入候选/导出可见范围分开描述，避免以后按该行误改排行… | 已记录/已裁决 |
| DEC-AIGICRM-026 | 一致 | 基本一致 | 财务数据录入载体 | customer.finance | CustomerFinanceService仍有逐笔处理代码，需继续检查是否有API/客户端可达写入口。 | 已记录/已裁决 |
| DEC-AIGICRM-027 | 文档 | 术语说明 | 激励分类与客户开发类型 | incentive.search, incentive.upload | 旧需求总册“四项服务”是业务概念，不等于激励记录四大父分类。 | 已记录/已裁决 |
| DEC-AIGICRM-028 | 文档 | 文档冲突 | 法布施专项规格裁决与实现 | fabushi.browse, fabushi.feed, fabushi.reading, fab… | 需求文档内部陈旧：delta §七仍标题“待确认问题”且末尾仍要求逐条回复；页面清单仍有❓标记，和头部裁决冲突。修正文档状态；剩余差异按批准… | 已记录/已裁决 |
| DEC-AIGICRM-029 | 缺口 | 实现/验收缺口 | 法布施未完成/未实测项 | fabushi.reading, fabushi.attachment, fabushi.stats | 规格书逐项标为平台受限/未实现/未验证；结合最新Q裁决更新页面清单旧标记，保存专项手工验收范围。 | 已记录/已裁决 |
| DEC-AIGICRM-030 | 待裁决 | 产品语义 | 归档客户手动释放入公海 | customer.release, sea.list, sea.claim, customer.ed… | 建议 A：归档是终态，入池会重新进入分配链；如确有离职交接，走“恢复→转移”而非直接释放。 | 待裁决 |
| DEC-AIGICRM-031 | 文档 | 文档冲突 | 规格版本/更新时间 | — | 将REQUIREMENTS.md §3 与 invariants.md INV-01改成当前365/180唯一公式，并在文档地图声明裁决优先… | 已记录/已裁决 |
| DEC-AIGICRM-032 | P2 | 实现偏差 | 导入模板与客户主档规则不一致 | customer.import | 同步模板与四类开发类型；移除导入模板中不可生效的最近开票日列，或为导入定义并审计一条明确的最近开票日维护路径；明确模板数据范围及字段支持清单… | 已记录/已裁决 |
| DEC-AIGICRM-033 | P2 | 实现偏差 | 客户/公海导入超限后的部分提交 | customer.import, sea.import | 在需求中定义导入原子性/部分成功契约；采用全文件事务回滚、批次可恢复/明确成功计数，或行级事务保证客户与入池同事务；超行数先在解析前拒绝并返… | 已记录/已裁决 |
| DEC-AIGICRM-034 | P2 | 实现偏差 | 公海导入缺少注册日兜底告警 | sea.import | 公海导入同样返回缺失注册日warning，或在共享模板/页面明确告知默认日期，避免用户不知道保护期基准已自动设置。 | 已记录/已裁决 |
| DEC-AIGICRM-035 | P2 | 容量/提示 | 客户导出结果上限 | customer.export | 明确50,000行上限和截断提示；或者改流式导出/异步分片，并在文件元数据中报告实际/截断行数。 | 已记录/已裁决 |
| DEC-AIGICRM-036 | 待裁决 | 跨端一致性 | 客户跟进日志关联待办跨端差异 | customer.log, task.view, task.manage | 建议 A：先明确 PC-only；若保留，日志保存与任务创建需同一事务或明确失败补偿。 | 待裁决 |
| DEC-AIGICRM-037 | P3 | 实现偏差 | 客户跟进记录长度校验 | customer.log | 确认1000字是否为业务上限；若是应后端同值校验并补错误提示，若仅移动端体验限制则在规格中写明PC/API策略。 | 已记录/已裁决 |
| DEC-AIGICRM-038 | P3 | 实现偏差 | 工作台跨端范围与权限诊断覆盖 | dashboard.view, app.launcher, profile.diagnostic | 在功能规格标明PC与MP各自首页卡片/面板集合；权限诊断补全所有已配置moduleScopes或注明只读展示白名单。核对MP不展示团队/审批… | 已记录/已裁决 |
| DEC-AIGICRM-039 | P2 | 安全/规格冲突 | 找回密码账号枚举口径 | auth.passwordRecovery | 确认lookup是否应统一返回中性响应；若保留掩码展示，修订安全文档，明确匿名接口披露账号有效性及联系方式绑定状态，并核对前端是否需要分步展… | 已记录/已裁决 |
| DEC-AIGICRM-040 | 文档 | 文档冲突 | 找回密码密码规则手册过期 | auth.passwordRecovery, auth.profile | 将手册更正为8-30位并包含字母和数字；补充说明PC/MP最终均由服务器统一校验，避免小程序端仅长度提示造成体验差异。 | 已记录/已裁决 |
| DEC-AIGICRM-041 | 信息 | 范围说明 | 已知不纳入范围 | — | 不应从旧材料或遗留接口重新推导为新功能需求。 | 已记录/已裁决 |
| DEC-AIGICRM-042 | 阻塞 | 发布约束 | 生产与发布约束 | — | 保持 BLOCKED；生产操作需单独授权，不在对齐台账内解决。 | BLOCKED |
| P3-1 | P3 | 工程治理 | 接口守卫白名单陈旧 2 条 | — | 移除两条并复跑；已修复 | 已修复（2026-11-28） |
| P3-2 | P3 | 工程治理 | 旧式 native SQL 豁免 4 个文件 | — | 改为 [7]/[3]/[71]/[65]；已修复 | 已修复（2026-11-28） |
| P3-3 | P3 | 工程治理 | quality-gate 诊断 N/A 仍可能 PASS | — | 加 STRICT_DIAG=1 或默认阻断；先 WARN | 已核实/待修（治理） |

---

> 本文件是自然语言版，不替代结构化规格书（`需求规格书-AIGICRM-v1.md`）与登记册（`需求登记册-AIGICRM-v1.xlsx`）。三者的数据同源；冲突以 `alignment/decisions.yaml` 的 DEC 为准。
