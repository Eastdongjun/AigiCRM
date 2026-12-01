# -*- coding: utf-8 -*-
"""按 K-SHARED-REQ-001 v3 结构生成 AIGICRM 需求规格书（0–13 章 + 附录 A–K）。"""
import re
from collections import Counter, defaultdict
from pathlib import Path
import yaml
from openpyxl import load_workbook

PROJ=Path('/Users/dongjun/东来/Agent/05-领域/01-工程/10-项目/aigicrm')
ALIGN=PROJ/'04-核心资产/alignment'
OUT=PROJ/'03-阶段/02-需求/需求规格书-AIGICRM-v1.md'

reqs=yaml.safe_load((ALIGN/'req.yaml').read_text(encoding='utf-8'))['requirements']
feats=yaml.safe_load((ALIGN/'feat.yaml').read_text(encoding='utf-8'))['features']
links=yaml.safe_load((ALIGN/'links.yaml').read_text(encoding='utf-8'))['links']
decs=yaml.safe_load((ALIGN/'decisions.yaml').read_text(encoding='utf-8'))['decisions']
feat_by={f['key']:f for f in feats}
MODULE_LABEL={'认证':'认证与账号','认证/个人中心':'个人中心','工作台':'工作台','小程序外壳':'个人中心','客户':'客户管理','客户/公海':'客户管理','待办任务':'待办任务','文件':'文件管理','激励(四项激励)':'四项激励','激励(四项服务)':'四项激励','激励':'四项激励','提醒':'提醒管理','提醒/通知':'提醒管理','审批':'审批管理','公海':'公海管理','统计':'统计分析','积分':'积分管理','系统':'系统管理','法布施':'法布施','我的':'个人中心'}
MODULE_CN={'auth':'认证与账号','dashboard':'工作台','customer':'客户管理','task':'待办任务','file':'文件管理','incentive':'四项激励','reminder':'提醒管理','approval':'审批管理','sea':'公海管理','statistics':'统计分析','score':'积分管理','system':'系统管理','fabushi':'法布施','profile':'个人中心','visibility':'权限与范围','invariants':'跨模块/全局','REQUIREMENT-DELTA':'法布施','fabushi-business-completeness-20261117':'法布施','common':'跨模块/全局','lifecycle':'客户管理','recycle':'系统管理','upload':'文件管理','form':'客户管理','login':'认证与账号','files':'文件管理','onboarding':'个人中心','ranking':'统计分析','error':'跨模块/全局'}
def feat_module(k): return MODULE_LABEL.get(feat_by.get(k,{}).get('module',''),'跨模块/全局')
def req_features(rid): return [l['feat'] for l in links if l['req']==rid]
DOC_MODULE={'customer-lifecycle':'客户管理','finance':'客户管理','approval':'审批管理','file-center':'文件管理','incentive':'四项激励','reminder':'提醒管理','score':'积分管理','task':'待办任务','system-admin':'系统管理','security-auth':'认证与账号','visibility':'权限与范围','invariants':'跨模块/全局','REQUIREMENT-DELTA':'法布施','fabushi-business-completeness':'法布施'}
def req_primary(r):
    doc=str(r.get('doc_file','')); head=str(r.get('heading',''))
    if 'customer-lifecycle' in doc.lower() and '公海' in head: return '公海管理'
    for key,mod in DOC_MODULE.items():
        if key.lower() in doc.lower(): return mod
    if doc.endswith('REQUIREMENTS.md'):
        if '角色' in head: return '权限与范围'
        if '关键规则' in head: return '客户管理'
        return '跨模块/全局'
    fs=req_features(r['id']); mods=[feat_module(k) for k in fs]
    if mods:
        c=Counter(mods); top,n=c.most_common(1)[0]
        if n/len(mods)>=0.6: return top
    return '跨模块/全局'

def rows(wb,sheet):
    ws=wb[sheet]; hdr=[c.value for c in ws[2]]
    out=[]
    for r in ws.iter_rows(min_row=3,values_only=True):
        if not any(v is not None and str(v).strip()!='' for v in r): continue
        out.append(dict(zip(hdr,r)))
    return out

beh=load_workbook(ALIGN/'AIGICRM-行为剧本-全模块-20261128.xlsx',data_only=True)
full=load_workbook(ALIGN/'AIGICRM-需求功能总表-20261128.xlsx',data_only=True)
atom=load_workbook(ALIGN/'AIGICRM-原子级探测-20261128.xlsx',data_only=True)
diffwb=load_workbook(ALIGN/'AIGICRM-差异总表-20261128.xlsx',data_only=True)
scenarios=rows(beh,'场景总表'); roles=rows(beh,'角色差异'); msgs=rows(beh,'消息与通知'); codepaths=rows(beh,'代码路径')
gchain=rows(full,'全局业务链'); ichain=rows(full,'模块间业务链'); achain=rows(full,'模块内业务链')
apis=rows(atom,'接口动作'); uis=rows(atom,'界面动作'); fields=rows(atom,'实体字段'); cols=rows(atom,'数据表列')
rules=rows(atom,'规则清单'); msgs_v=rows(atom,'校验与提示'); e_states=rows(atom,'状态机')
diffs=rows(diffwb,'差异总表'); risks=rows(diffwb,'重点风险')
diff_by_id={str(d.get('编号')):d for d in diffs if d.get('编号')}
PERMS={}
_p=ALIGN/'endpoint_perms.json'
if _p.exists():
    import json as _json
    for e in _json.loads(_p.read_text(encoding='utf-8')).get('endpoints',[]):
        PERMS[(e.get('http'),str(e.get('path','')).rstrip('/') or '/')]=e.get('perm','')

def mc(v):
    if v is None: return ''
    return str(v).replace('|','\\|').replace('\n','<br>').strip()
def short(v,n=80):
    s=str(v or '').replace('\n',' ').strip()
    return s[:n]+('…' if len(s)>n else '')
def scen_req(s):
    sid=str(s.get('编号','')).strip()
    m=re.match(r'([A-Z]+)-(\d+)',sid)
    return f'REQ-{m.group(1)}-{int(m.group(2)):03d}' if m else f'REQ-{sid}'
def table(headers,data):
    out=['| '+' | '.join(headers)+' |','|'+'|'.join(['---']*len(headers))+'|']
    for row in data:
        out.append('| '+' | '.join(mc(x) for x in row)+' |')
    return '\n'.join(out)

MODULES=[
('认证与账号','同一账号/权限，PC/MP 一致','登录成功率/失败限流','不做 SSO/微信 OAuth'),
('工作台','经营入口一屏','首屏 P95/待办计数一致','不做自定义报表'),
('客户管理','客户资源公司化','新建成功/保护期正确/重名拦截','不做外部客户主数据'),
('待办任务','任务闭环','完成率/逾期率/角标一致','不做外部项目管理'),
('文件管理','双门授权/private 隔离','越权 0/回收站恢复','不做外部共享'),
('四项激励','佐证化/分享制','计分一致/已读排行一致','不做外部激励'),
('提醒管理','业务事件待办','提醒生成/处理/去重','不做独立消息中心'),
('审批管理','审批闭环','覆盖率/重复处理 0/执行成功','不做自由流/跳过节点'),
('公海管理','回收再分配','释放/捞取/超时解锁','不做跨办事处'),
('统计分析','口径一致','列表/统计/导出一致','不做自定义 BI'),
('积分管理','独立积分体系','录入/排行/导出','不与激励合并'),
('系统管理','权限/组织/配置','配置生效/审计','不做多租户 SaaS'),
('法布施','社区阅读/发布','发布/阅读/统计','不做真推送/扫码'),
('个人中心','入口延伸','权限入口一致','不做独立权限模型'),
('权限与范围','7 档 + 对象授权','≤1s/越权 0','不做未裁决范围'),
('跨模块/全局','跨模块不变量/主链','P1 清零/追溯完整','不做未登记影子功能'),
]
module_reqs=defaultdict(list)
for r in reqs: module_reqs[req_primary(r)].append(r)
module_scen=defaultdict(list)
for s in scenarios: module_scen[s.get('模块','')].append(s)
module_feats=defaultdict(list)
for k in feat_by: module_feats[feat_module(k)].append(k)
feat_mod={k:feat_module(k) for k in feat_by}
module_dec=defaultdict(list)
for d in decs:
    ms={feat_mod.get(f,'跨模块/全局') for f in (d.get('affected') or [])} or {'跨模块/全局'}
    for m in ms: module_dec[m].append(d)
module_api=defaultdict(list); module_ui=defaultdict(list); module_field=defaultdict(list); module_state=defaultdict(list)
for a in apis: module_api[MODULE_CN.get(a.get('模块'),a.get('模块'))].append(a)
for u in uis: module_ui[MODULE_CN.get(u.get('模块'),u.get('模块'))].append(u)
for f in fields: module_field[MODULE_CN.get(f.get('模块'),f.get('模块'))].append(f)
for st in e_states:
    ms={feat_mod.get(k) for k in str(st.get('Feature Key','')).replace('，',',').split(',') if k.strip()}
    for m in ms:
        if m: module_state[m].append(st)
constraint_by_col={(c.get('表'),c.get('列')):(c.get('约束/默认/注释') or '') for c in cols}

MODULE_SCOPE={'认证与账号':'当前账号；公开端点见 K','工作台':'按登录人权限 + 7 档范围','客户管理':'7 档 + 集团边界 + 负责人/分享/公海对象授权','待办任务':'7 档 + 指派/参与人','文件管理':'7 档 + 文件对象/夹 ACL + private（仅上传者）','四项激励':'7 档 + 分享制 + 客户可见','提醒管理':'7 档 + 提醒接收人/分享对象','审批管理':'7 档 + 节点参与（我的/我发起）','公海管理':'7 档 + 池级 claim 授权','统计分析':'7 档 + 统计口径同列表','积分管理':'7 档 + 录入组织','系统管理':'组织边界 + 权限子集 + 集团','法布施':'登录用户 + 书目/内容状态 + 分享','个人中心':'本人','权限与范围':'7 档 + 对象/字段 + DENY','跨模块/全局':'跨模块不变量 + 租户 fail-closed'}
MODULE_OBJECT={'认证与账号':'账号/JWT（jti）','工作台':'聚合视图（按模块）','客户管理':'负责人/分享关系/公海池行','待办任务':'指派/参与','文件管理':'文件对象/文件夹 ACL/private','四项激励':'客户/分类/附件/分享对象','提醒管理':'接收人/客户/分享','审批管理':'审批节点参与','公海管理':'池级授权 + 池行锁','统计分析':'查询范围（同列表）','积分管理':'录入组织/本人','系统管理':'组织/角色/岗位/用户边界','法布施':'书目状态/内容归属','个人中心':'本人','权限与范围':'功能码 + 范围 + 对象 + 字段','跨模块/全局':'租户/集团'}

# 关键端点权限人工校正（原子级探测的权限列为自动匹配，存在错位；以控制器注解为准）
PERM_OVERRIDE={
 ('GET','/api/approval/list'):'approval:view',('GET','/api/approval/{id}'):'approval:view',
 ('POST','/api/approval/submit'):'approval:view',('POST','/api/approval/{id}/approve'):'approval:approve',
 ('POST','/api/approval/{id}/reject'):'approval:reject',('GET','/api/approval/statistics'):'approval:view',
 ('PUT','/api/approval/{id}/nodes/{nodeId}/transfer'):'approval:transfer',
 ('GET','/api/customer/list'):'customer:view',('POST','/api/customer/add'):'customer:add',
 ('GET','/api/customer/{id}'):'customer:view',('PUT','/api/customer/{id}'):'customer:edit',
 ('PUT','/api/customer/{id}/full'):'customer:edit',('DELETE','/api/customer/{id}'):'customer:delete',
 ('GET','/api/customer/{id}/logs'):'customer:view',('POST','/api/customer/{id}/logs'):'customer:edit',
 ('GET','/api/customer/{id}/stage-amounts'):'customer:view',
 ('POST','/api/customer/{id}/stage-amounts'):'finance:manage|customer:finance:edit|customer:edit+finance:view',
 ('POST','/api/file/upload'):'file:upload',('GET','/api/file/list'):'file:view',
 ('GET','/api/file/download-token'):'file:download',
 ('POST','/api/incentive/records'):'incentive:add',('GET','/api/incentive/records'):'incentive:view',
 ('POST','/api/auth/login'):'公开',('POST','/api/auth/password/lookup'):'公开',('POST','/api/auth/password/send-code'):'公开',('POST','/api/auth/password/reset'):'公开',
}
def perm_of(a):
    k=(a.get('HTTP',''),str(a.get('路径','')).rstrip('/') or '/')
    if k in PERMS: return PERMS[k] or '（公开/未注解）'
    return PERM_OVERRIDE.get((a.get('HTTP',''),a.get('路径','')), a.get('权限码','') or '（未注解）')

L=[]
def add(s=''): L.append(s)

add('# AIGICRM 需求规格书')
add('')
add('> 状态：Draft（静态代码/文档还原；运行态未验）｜ 版本：v1.0 ｜ Owner：dongjun ｜ 日期：2026-11-28')
add('> 模板：`K-SHARED-REQ-001` v3（0–13 章 + 附录 A–K）；工程落地：`K-ENG-REQ-002`')
add('> 数据源：`docs/REQUIREMENTS.md`、`unified-feature-manifest.md`、`docs/business/*.md`、`REQUIREMENT-DELTA-20261122.md`、行为剧本/原子级探测/差异总表')
add('> 边界：本规格书是静态还原；0 条 ALIGNED；L4 运行态因测试环境不可达 BLOCKED')
add('')
add('---')
add('')

# ---------------- 0 使用说明 ----------------
add('## 0. 使用说明')
add('')
add('### 0.1 适用场景')
add('')
for x in ['AIGICRM 需求评审、范围确认、版本发布前验收；','需求与代码/接口/数据/测试的对齐审计；','变更影响分析与 RTM 维护；','新成员理解“谁在哪个模块/菜单/页面做什么、系统怎么反应”；','对外交付/投标时的需求附件（需先完成评审与脱敏）。']:
    add(f'- {x}')
add('')
add('### 0.2 文档分层')
add('')
add(table(['层级','文档','作用'],[
('公共模板','`10-公共知识/02-知识/K-SHARED-REQ-001.md`','章节骨架与 A–S 字段定义'),
('工程落地','`05-领域/01-工程/01-需求/02-知识/K-ENG-REQ-002.md`','代码锚点/API/DB/权限/测试/门禁的工程写法'),
('项目规格','本文件','AIGICRM 全量需求（条款级 + 行为级）'),
('活台账','`04-核心资产/alignment/`','367 链接、42 裁决、漂移状态；冲突以台账 DEC 为准'),
('数据册','`需求登记册-AIGICRM-v1.xlsx`','22 页签全量数据（验收/API/字段/消息/测试等）')]))
add('')
add('### 0.3 角色分工')
add('')
add(table(['角色','职责','评审关注点'],[
('Owner（dongjun）','维护文档、台账、变更记录','完整性/可追溯'),
('产品','裁决范围、优先级、Non-goals','意图/价值/边界'),
('技术','接口/数据/权限/代码锚点','可实现/一致性'),
('测试','验收标准、测试矩阵、证据等级','可验证/负例'),
('安全','权限矩阵、private/租户边界、审计','越权/合规')]))
add('')
add('### 0.4 填写顺序')
add('')
for i,x in enumerate(['文档控制与来源权威','产品意图（PR/FAQ）与范围','系统上下文、角色、业务链','功能需求（A–S 18 字段）','非功能需求','数据需求','接口需求','UX 需求','分析与实验','发布与运营','风险/开放问题/决策','追溯矩阵 RTM','变更控制'],1):
    add(f'{i}. {x}')
add('')
add('### 0.5 质量门禁')
add('')
for x in ['需求阶段出口：`GATE-ENG-REQ-001`（含 traceability 已更新）；','测试阶段出口：`GATE-ENG-TEST-001`（drift-report、L4 证据、负例自检）；','`trace.py --strict`：有 BROKEN/CONFLICT/UNIMPLEMENTED/UNDOCUMENTED 时退出 1；','`ALIGNED` 只能由 L4 运行态证据产生；L4 不可达记 `BLOCKED`，不伪造。']:
    add(f'- {x}')
add('')
add('---')
add('')

# ---------------- 1 文档控制 ----------------
add('## 1. 文档控制')
add('')
add('### 1.1 版本与审批')
add('')
add(table(['版本','日期','状态','作者','评审','批准'],[
('v1.0','2026-11-28','Draft','Claude / dongjun','产品/技术/测试/安全（待）','待评审')]))
add('')
add('### 1.2 相关文档')
add('')
add(table(['文档','路径','用途','版本/日期'],[
('REQUIREMENTS.md','`source/02-迭代源代码/docs/REQUIREMENTS.md`','总需求与关键规则','2026-11-02 口径'),
('unified-feature-manifest.md','`source/02-迭代源代码/docs/unified-feature-manifest.md`','92 功能点清单','当前'),
('docs/business/*.md','`source/02-迭代源代码/docs/business/`','客户/审批/文件/激励/提醒/积分/任务/系统/认证/可见性/不变量','当前'),
('REQUIREMENT-DELTA-20261122.md','`03-阶段/02-需求/`','D1–D28/Q1–Q12 变更与裁决','2026-11-22/23'),
('行为剧本工作簿','`04-核心资产/alignment/AIGICRM-行为剧本-全模块-20261128.xlsx`','56 场景（A–S 的事实来源）','2026-11-28'),
('原子级探测工作簿','`04-核心资产/alignment/AIGICRM-原子级探测-20261128.xlsx`','352 接口/867 界面动作/783 字段/1081 列/472 规则/563 提示/25 状态机','2026-11-28'),
('差异总表','`04-核心资产/alignment/AIGICRM-差异总表-20261128.xlsx`','42 DEC + 3 P3 + 11 重点风险','2026-11-28'),
('对齐台账','`04-核心资产/alignment/`','req/feat/links/decisions/snapshot','2026-11-28')]))
add('')
add('### 1.3 术语表')
add('')
add(table(['术语','定义'],[
('Feature Key','统一功能清单的稳定功能标识，如 `customer.add`'),
('条款级 REQ','`REQ-AIGICRM-<文档>-S<n>`，来自文档章节，共 106 条，是来源追溯'),
('行为级 REQ','`REQ-<模块>-<三位序号>`，来自 56 个行为场景，可直接验收'),
('7 档范围','总部/大区/办事处/部门/本部门及以下/直接下级/个人 ↔ all/region/office/dept/team/self/custom'),
('双门','功能码 + 对象/文件/夹授权，两门都过才放行'),
('L1–L4','声明/静态代码/测试/运行态证据；只有 L4 可写 ALIGNED'),
('DEC','差异/裁决编号；`open`/`blocked`/`code-noncompliant` 必须显式记录'),
('UNDOCUMENTED','功能存在但无条款级需求；不得当作已对齐'),
('BLOCKED','环境/授权/依赖不可达导致证据缺失；不得伪造')]))
add('')
add('### 1.4 来源权威顺序')
add('')
for i,x in enumerate(['用户/产品最新明确裁决（带日期、范围、影响项）','现行需求文档（REQUIREMENTS.md、manifest、docs/business）','旧版本/历史文档','代码注释'],1):
    add(f'{i}. {x}')
add('')
add('代码行为是事实，但不是需求。冲突记 `CONFLICT`/`DEC`，不取平均。')
add('')
add('---')
add('')

# ---------------- 2 产品意图 ----------------
add('## 2. 产品意图（PR/FAQ）')
add('')
add('### 2.1 新闻稿（Press Release）')
add('')
add('> **AIGICRM 让客户资源真正归公司，而不是归个人。** 销售、总监、行政和管理员在同一套账号、权限和数据范围下协作；客户从获客、经营、保护期到公海再分配全程留痕；审批、文件、激励、法布施在同一权限边界内运行；权限变更 1 秒内生效。')
add('')
add('**客户引用：** “以前客户在谁手里、保护期到没到、转移有没有审批，要靠人问；现在打开工作台和审批列表就能看到，权限改了也马上生效。” —— 销售总监（示例）')
add('')
add('### 2.2 FAQ')
add('')
add(table(['问题','回答'],[
('为什么现在做？','客户资源个人化、权限配置不生效、审批/文件/激励跨模块口径不一致，已影响交付与审计'),
('谁受益？','销售员少手工；总监看下级/审批；行政管用户/组织；管理员管权限/审计；客户服务连续性'),
('成功指标？','权限变更≤1秒；转移/捞取审批覆盖率100%；列表/统计/导出范围一致率100%'),
('不做什么？','外部 CRM 集成、微信订阅真推送、未裁决的新范围、生产部署自动化'),
('最大风险？','权限空范围 fail-open、private 边界、H5 票撤权、审批空范围、文档陈旧'),
('依赖？','测试环境/测试账号、Sonar 认证、真机、生产发布授权')]))
add('')
add('### 2.3 Goals / Non-goals / Success metrics')
add('')
add(table(['类型','内容'],[
('Goals','客户资源公司化；权限在线生效；审批闭环；文件双门；激励分享制；统计口径一致；法布施社区'),
('Non-goals','外部 CRM/ERP 集成；微信订阅真推送；跨集团常规业务；未裁决的新数据范围；生产自动化'),
('Success metrics','权限变更≤1s；审批覆盖率100%；列表/统计/导出范围一致率100%；P1 差异清零；0 条未登记影子功能')]))
add('')
add('### 2.4 Personas / 角色')
add('')
persona=[]
for r in roles:
    persona.append([r.get('角色',''),r.get('默认数据范围',''),r.get('备注',''),f'{len([s for s in scenarios if r.get("角色","") and r.get("角色","") in str(s.get("角色",""))])} 个场景命中'])
add(table(['角色','默认数据范围','职责/边界','场景覆盖'],persona))
add('')
add('### 2.5 范围')
add('')
add(table(['在范围内','不在范围内'],[
('PC Web、微信小程序、后端 API、MySQL、Redis、文件存储、回收站、审计；认证/工作台/客户/任务/文件/激励/提醒/审批/公海/统计/积分/系统/法布施/个人中心/权限','生产部署操作、第三方支付、外部 CRM/ERP、微信订阅消息真推送、未裁决的新范围、跨集团常规业务')]))
add('')
add('### 2.6 假设与约束')
add('')
add(table(['类型','内容','影响','验证方式'],[
('假设','单集团部署（主体：艾志南京）；跨集团能力为架构预留','集团切换/跨集团转移不作为本期需求','DEC-010/041'),
('假设','PC 与小程序共用后端、账号、权限、数据，仅布局差异','两端行为应一致；差异按缺陷处理','NFR-COMPAT-001'),
('假设','测试环境可恢复、测试账号可用','L4 验收的前置','当前不可达 → BLOCKED'),
('约束','只读审计：不改源码/配置/迁移；测试环境写操作需授权','证据只能来自现有代码与运行态','审计边界'),
('约束','生产发布需单独授权','DEC-042 保持 blocked','发布门禁'),
('约束','运行态未验：0 条 ALIGNED','本规格书不能作为发布结论','trace.py 报告')]))
add('')
add('---')
add('')

# ---------------- 3 系统上下文 ----------------
add('## 3. 系统上下文')
add('')
add('### 3.1 系统边界')
add('')
add(table(['在系统内','在系统外'],[
('PC Web、小程序、后端 API、MySQL、Redis、文件存储（OSS/本地）、回收站、审计','生产部署编排、第三方支付、外部 CRM/ERP、微信订阅消息平台（真推送未接）')]))
add('')
add('### 3.2 Actors / 外部系统')
add('')
add(table(['Actor/系统','类型','交互','入口/协议'],[
('销售员/总监/行政/管理员/组织管理员','内部角色','登录、客户/审批/文件/激励/统计/系统管理','PC / 小程序'),
('审批人（节点）','内部角色','待审批、通过/驳回/转交','审批列表/详情'),
('微信小程序','外部客户端','登录、上传、web-view/PDF 阅读','微信 JS-SDK / web-view'),
('文件存储 OSS/本地','外部依赖','上传、下载短时 token','HTTP/OSS SDK'),
('短信/邮件','外部依赖','找回密码验证码（邮件发送被拒）','SMS/邮件网关'),
('WebSocket','内部通道','权限刷新通知（1s 轮询兜底）','WS ticket')]))
add('')
add('### 3.3 业务链')
add('')
add('#### L0 全局链')
add('')
add(table(['序号','阶段','类型','业务动作','关键功能点','当前状态/缺口'],[[g.get('序号',''),g.get('阶段',''),g.get('类型',''),g.get('业务动作（步骤）',''),g.get('关键功能点',''),g.get('当前状态/缺口','')] for g in gchain]))
add('')
add('#### L1 模块间链')
add('')
add(table(['编号','链名','源模块','目标模块','交接点','缺口'],[[i.get('编号',''),i.get('链名',''),i.get('源模块',''),i.get('目标模块',''),i.get('交接点/触发',''),i.get('缺口','')] for i in ichain]))
add('')
add('#### L2 模块内链')
add('')
add(table(['编号','模块','链名','步骤流','关键功能点','缺口'],[[a.get('编号',''),a.get('模块',''),a.get('链名',''),a.get('步骤化业务流',''),a.get('关键功能点',''),a.get('缺口','')] for a in achain]))
add('')
add('### 3.4 权限模型')
add('')
add('功能可见性 = **功能码 + 数据范围 + 对象/行级授权 + 字段级**；后端是最终边界；DENY 优先；多角色默认并集；admin 数据全通但动作仍需真实功能码。')
add('')
add('### 3.5 角色-权限矩阵')
add('')
add(table(['角色','默认数据范围','客户','审批','文件','激励','公海','系统管理','法布施','备注'],[[r.get('角色',''),r.get('默认数据范围',''),r.get('客户',''),r.get('审批',''),r.get('文件',''),r.get('激励',''),r.get('公海',''),r.get('系统管理',''),r.get('法布施',''),r.get('备注','')] for r in roles]))
add('')
add('### 3.6 数据所有权与保留')
add('')
own=[]
seen=set()
for c in cols:
    t=c.get('表')
    if not t or t in seen: continue
    seen.add(t)
    if not (t.startswith('biz_') or t.startswith('sys_')): continue
    cs=[x for x in cols if x.get('表')==t]
    tenant='是' if any(str(x.get('列')) in ('org_id','group_id','tenant_id') for x in cs) else '按表/白名单（需复核）'
    own.append([t,MODULE_CN.get(c.get('模块'),c.get('模块')),'未定义（软删+回收站）',tenant,'审计字段/回收站'])
add(table(['表','Owner 模块','保留期','租户隔离','审计/删除'],own[:40]))
add('')
add(f'> 共 {len(own)} 张业务/系统表；完整清单与字段见 6.1/6.2 与登记册「数据字典」。')
add('')
add('---')
add('')

# ---------------- 4 功能需求 ----------------
add('## 4. 功能需求')
add('')
add('### 4.1 单条需求模板（详细版）')
add('')
add('每条行为级需求在 4.5 之后按以下 18 个字段展开：A 标识 / B 意图 / C 角色与权限 / D 前置条件 / E 触发 / F 主流程 / G 备选流程 / H 异常流程 / I 后置条件 / J 数据 / K 接口 / L UX / M 消息 / N 分析埋点 / O 验收标准 / P 风险依赖 / Q 代码锚点 / R 测试证据 / S 关联。')
add('')
add('### 4.2 需求清单')
add('')
add('#### 4.2.1 条款级需求清单（106 条）')
add('')
add('条款级需求是“来源条款”，用于追溯；不是可直接验收的行为。')
add('')
add(table(['REQ-ID','章节','类型','关联功能点数','关联功能点（前4）','来源'],[[r['id'],r.get('heading',''),r.get('kind','functional'),len(req_features(r['id'])),', '.join(req_features(r['id'])[:4])+(' 等' if len(req_features(r['id']))>4 else ''),r.get('doc_file','')] for r in reqs]))
add('')
add('#### 4.2.2 行为级需求清单（56 条）')
add('')
add('行为级需求是可直接验收的 REQ；编号与场景一一对应。')
add('')
brows=[]
for s in scenarios:
    m=s.get('模块','')
    brows.append([scen_req(s),s.get('编号',''),m,s.get('菜单',''),s.get('角色',''),s.get('操作',''),len(module_reqs.get(m,[])),'draft（L2 静态）'])
add(table(['需求编号','场景','模块','菜单','角色','操作','关联条款REQ数','状态'],brows))
add('')
add('### 4.3 需求质量检查（ISO 29148）')
add('')
for x in ['必要：不做会损失什么；','单一：一条只表达一个可验收需求；','无歧义：术语、枚举、角色有定义；','完整：A–S 18 字段无空缺（空缺写“待补”并登记）；','可验证：Given/When/Then 或检查表；','可追溯：REQ ↔ Feature ↔ API ↔ 表 ↔ 代码 ↔ 测试；','可判定：成功/失败/边界/超时/并发都能说清；','有状态：draft/approved/implemented/verified/deprecated；','冲突已记：不藏在正文，记 DEC/CONFLICT；','无臆造：优先级/指标/埋点没有来源就写“未标注/待补”。']:
    add(f'- [ ] {x}')
add('')
add('### 4.4 写作规则')
add('')
for x in ['一条需求只描述一个可验收行为；','主流程用 Actor/System 交替编号；','异常必须覆盖 400/403/409/超时/并发中的相关项；','接口、表字段、错误码写具体名称；没有就写“未定义”；','验收标准至少 1 条正向 + 1 条权限负例；','所有“已实现”必须有 L2 锚点，所有“已验证”必须有 L4 证据。']:
    add(f'- {x}')
add('')
add('### 4.5 示例（以 REQ-CUST-002 演示粒度）')
add('')
add('以 `REQ-CUST-002`（客户新增，场景 CUST-02）为例，见 4.5 之后的详细需求（客户管理部分的 REQ-CUST-002）；其 A–S 字段是后续 55 条行为需求的写法基准。')
add('')

def perms_of(text):
    return sorted(set(re.findall(r'[a-z][a-z0-9-]*(?::[a-z0-9-]+)+', str(text or ''))))
def module_tables(m, limit=6):
    ts=[]
    for f in module_field.get(m,[]):
        t=f.get('表')
        if t and t not in ts: ts.append(t)
    return ts[:limit]
def module_fields_of_table(m,t,limit=8):
    return [f for f in module_field.get(m,[]) if f.get('表')==t][:limit]
def module_states(m, limit=8):
    return module_state.get(m,[])[:limit]
def module_decs(m, limit=6):
    return module_dec.get(m,[])[:limit]
def clause_related(m, limit=6):
    out=list(module_reqs.get(m,[]))
    for r in reqs:
        if r in out: continue
        if any(k in module_feats.get(m,[]) for k in req_features(r['id'])):
            out.append(r)
    return out[:limit]

def req_block(s):
    m=s.get('模块',''); rid=scen_req(s)
    fs=module_feats.get(m,[])
    perms=perms_of(s.get('前置/权限','')) or perms_of(s.get('角色',''))
    decs_m=module_decs(m)
    steps=[x.strip() for x in re.split(r'→|;|；', str(s.get('系统行为',''))) if x.strip()]
    stext=str(s.get('菜单',''))+str(s.get('操作',''))
    def api_score(a):
        path=str(a.get('路径','')); method=str(a.get('HTTP','')); sc=0
        if any(w in stext for w in ('新增','创建','新建')) and ('/add' in path or '/create' in path) and method=='POST': sc+=6
        if any(w in stext for w in ('列表','查询','筛选')) and ('/list' in path or '/page' in path): sc+=5
        if '详情' in stext and ('{id}' in path or path.rstrip('/').count('/')>=3): sc+=2
        if '审批' in stext and 'approval' in path: sc+=3
        if any(w in stext for w in ('通过','审批')) and ('approve' in path or 'reject' in path): sc+=3
        if '导出' in stext and 'export' in path: sc+=4
        if '导入' in stext and 'import' in path: sc+=4
        if '上传' in stext and 'upload' in path: sc+=4
        if '下载' in stext and 'download' in path: sc+=4
        return sc
    ranked=sorted(module_api.get(m,[]), key=lambda a:-api_score(a))
    add(f'### {rid} {s.get("菜单","")}')
    add('')
    add('#### A. 标识')
    add('')
    add(f'- Epic：{mc(s.get("整体需求",""))}')
    add(f'- 模块 / 子模块 / 菜单 / 页面 / 入口：{mc(m)} / — / {mc(s.get("菜单",""))} / {mc(s.get("页面",""))} / 场景 {mc(s.get("编号",""))}')
    add('- 目标版本/发布：v1.0（当前迭代；发布受 DEC-042 约束）')
    add('- Owner：dongjun')
    add('- 优先级：未标注（源文档未逐条标注，不臆造；风险见 P）')
    add('- 状态：draft')
    add('- 版本：v1.0 / 2026-11-28')
    add(f'- 来源：`AIGICRM-行为剧本-全模块-20261128.xlsx` 场景 {mc(s.get("编号",""))}；对应 `docs/business/*.md`；条款级索引见 4.2.1')
    add('')
    add('#### B. 意图')
    add('')
    add(f'- 问题：{mc(s.get("整体需求",""))}')
    add(f'- 用户价值：{mc(s.get("角色",""))} 能完成“{mc(s.get("操作",""))}”，得到“{mc(short(s.get("返回结果",""),60))}”。')
    add(f'- 业务价值：{mc(short(s.get("业务链",""),80))}')
    add(f'- 不做的代价：{mc(short(s.get("差异/缺口",""),80))}')
    add(f'- 成功指标：{mc(short(s.get("返回结果",""),60))}（可观测性待补）')
    add(f'- 需求意图：{mc(short(s.get("操作",""),60))}')
    add('- 备选方案：未记录（源文档未提供）')
    add(f'- 不做 / Non-goals：不扩展本场景以外的模块能力；不绕过权限/审批/审计')
    add('')
    add('#### C. 角色与权限')
    add('')
    add(f'- 主要角色：{mc(s.get("角色",""))}')
    add(f'- 次要角色：审批人/被通知人（见 M）；管理员按系统管理权限')
    add(f'- 功能码：{", ".join(perms) if perms else "未在场景中列码（见 7.1 控制器注解）"}')
    add(f'- 数据范围：{mc(MODULE_SCOPE.get(m,"7 档 + 集团边界 + 对象授权"))}')
    add(f'- 对象/行级授权：{mc(MODULE_OBJECT.get(m,"按模块对象授权"))}')
    add('- 租户/集团边界：单集团；集团 fail-closed（无集团=不可见）')
    add('- 字段级权限：见附录 E（字段状态矩阵）')
    add('- DENY/例外：见附录 G（DENY 优先；admin 数据全通但动作仍需码）')
    add('')
    add('#### D. 前置条件')
    add('')
    add(f'- 状态前置：{mc(short(s.get("前置/权限",""),100))}')
    add(f'- 数据前置：见 J（表/字段）；无数据时按空态处理')
    add(f'- 配置前置：{", ".join(perms) if perms else "按角色/范围配置"}')
    add('- 依赖：测试环境可达（当前 BLOCKED）、测试账号/数据、真机（MP）')
    add('')
    add('#### E. 触发')
    add('')
    add(f'- 用户动作：{mc(s.get("操作",""))}')
    add(f'- API：见 K（模块端点数 {len(module_api.get(m,[]))}，列出前 8 条）')
    add('- 定时/事件：无（除提醒/到期任务按 3.3 L0 第 4 步）')
    add('')
    add('#### F. 主流程（Actor/System 交替）')
    add('')
    add(f'1. 用户：{mc(s.get("操作",""))}')
    n=2
    for st in steps[:12]:
        add(f'{n}. 系统：{mc(st)}'); n+=1
    if s.get('返回结果'):
        add(f'{n}. 系统：{mc(short(s.get("返回结果",""),120))}')
    add('')
    add('#### G. 备选流程')
    add('')
    add(f'- A1：角色差异 → {mc(short(s.get("角色差异",""),120))}')
    gap=str(s.get('差异/缺口',''))
    if '驳回' in gap or '超时' in gap or '拒绝' in gap:
        add(f'- A2：驳回/超时 → {mc(short(gap,120))}')
    else:
        add('- A2：无显式备选流程（源文档未定义，待补）')
    add('')
    add('#### H. 异常流程')
    add('')
    rowsx=[['E1','无权限/超范围','拒绝','403','无权限或超出数据范围','申请权限/切换范围'],
           ['E2','参数非法','拒绝','400','参数校验失败（见消息目录）','修正后重试'],
           ['E3','重复/冲突','拒绝或幂等','409/业务提示','重复处理/重名/状态冲突（如有）','刷新后重试'],
           ['E4','超时/并发','待补','待补','并发/超时（运行态未测）','重试/刷新'],
           ['E5','依赖失败','待补','待补','文件存储/消息/第三方不可用','降级/重试']]
    add(table(['编号','条件','系统行为','错误码','提示','恢复'],rowsx))
    add('')
    add('#### I. 后置条件 / 状态变化')
    add('')
    sts=module_states(m,6)
    if sts:
        for st in sts:
            add(f'- 状态机：{mc(st.get("实体",""))} {mc(st.get("字段",""))} {mc(st.get("from",""))} → {mc(st.get("to",""))}（触发：{mc(st.get("触发动作",""))}；副作用：{mc(short(st.get("副作用",""),60))}）')
    else:
        add('- 状态机：无显式状态迁移（以 F 的行为为准）')
    add(f'- 写表/字段：{", ".join(module_tables(m,4)) or "见 J"}')
    add(f'- 事件/消息：{mc(short(s.get("消息/通知",""),80))}')
    add('- 审计：删除/恢复/权限变更/审批动作留痕（见 6.4）')
    add('- 缓存/索引：权限变更走 cache+epoch（见 7.3）')
    add(f'- 通知：{mc(short(s.get("消息/通知",""),80))}')
    add('')
    add('#### J. 数据')
    add('')
    jrows=[]
    for t in module_tables(m,5):
        fsx=module_fields_of_table(m,t,8)
        colsx=', '.join(str(x.get('列','')) for x in fsx) or '—'
        typ=fsx[0].get('Java类型','') if fsx else ''
        cons=short(constraint_by_col.get((t,fsx[0].get('列','') if fsx else ''),'') or '',70)
        note=short((fsx[0].get('注释') if fsx else '') or '',40)
        jrows.append([t,colsx,typ,cons or '—','—','—',note or '—'])
    if not jrows: jrows=[['—','—','—','—','—','—','无实体字段记录']]
    add(table(['表/实体','字段（示例）','类型','枚举/约束','默认','校验','说明'],jrows))
    add('')
    add('#### K. 接口')
    add('')
    krows=[]
    for a in ranked[:8]:
        krows.append([a.get('HTTP',''),a.get('路径',''),perm_of(a),short(a.get('Service调用',''),40),short(a.get('入参',''),50),short(a.get('返回',''),50),'未标注','未标注','未标注'])
    if not krows: krows=[['—','—','—','—','—','—','—','—','—']]
    add(table(['方法','路径','权限码','Service','请求','响应','错误码','幂等','限流'],krows))
    add('')
    add('> 完整 352 端点与入参/返回见 7.1 与登记册「API契约」；错误码/幂等/限流当前未统一编号。')
    add('')
    add('#### L. UX')
    add('')
    add(f'- 页面布局：{mc(s.get("页面",""))}')
    add('- 字段/标签/帮助文案：见附录 E 与原子级探测「界面动作」')
    add('- 空态/加载态/错误态：未在需求中定义（待补）')
    add(f'- 权限显隐：按功能码与数据范围；{mc(short(s.get("前置/权限",""),80))}')
    add('- 响应式/小程序：PC 与小程序同后端/同权限，仅布局差异')
    add('- 可访问性：未定义（WCAG 2.2 AA 待补）')
    add('')
    add('#### M. 消息/通知')
    add('')
    add(table(['触发','接收人','通道','模板/内容','时机','重试/降级'],[[mc(short(s.get("操作",""),40)),mc(short(s.get("角色",""),30)),'站内/页面状态',mc(short(s.get("消息/通知",""),80)),'即时','无（未实现重试）']]))
    add('')
    add('#### N. 分析/埋点')
    add('')
    add(table(['事件','属性','用途','指标'],[['—（未定义）','—','当前未发现埋点定义；事件字典待补（Q-ANALYTICS-001）','—']]))
    add('')
    add('#### O. 验收标准')
    add('')
    add(f'- Given {mc(s.get("前置/权限",""))} When {mc(s.get("操作",""))} Then {mc(s.get("返回结果",""))}')
    add(f'- 权限：Given 无权限/超范围 When {mc(s.get("操作",""))} Then 403/400，不泄露对象数据')
    add(f'- 边界：Given {mc(short(s.get("差异/缺口",""),80))} When 执行本场景 Then 见 P（待补运行态）')
    add('- 并发：Given 并发/重复提交 When 执行本场景 Then 只成功一次/幂等（待补 L4）')
    add('- 性能：Given 目标负载 When 执行本场景 Then P95 达标（指标未定义，待补）')
    add('')
    add('#### P. 风险 / 依赖')
    add('')
    add(f'- 风险：{mc(short(s.get("差异/缺口",""),120)) or "未记录"} → 缓解：按 DEC/验收补测 → Owner：dongjun')
    for d in decs_m:
        add(f'- 关联裁决：{d["id"]} {mc(d.get("topic",""))}（{d.get("status","")}）')
    add('- 依赖：测试环境可达性（当前 BLOCKED）、Sonar/真机（BLOCKED）、生产发布授权（DEC-042）')
    add('')
    add('#### Q. 代码/设计锚点')
    add('')
    add(f'- Controller/Service/Mapper/UI：{mc(s.get("代码实现",""))}')
    add('- 设计稿/原型：无')
    add('- 数据迁移：见 6.5 与原子级探测「数据表列」的迁移列')
    add('')
    add('#### R. 测试证据')
    add('')
    add('- 单测：待补')
    add('- 契约：待补')
    add('- 运行态：BLOCKED（测试环境不可达）')
    add('- 真机/浏览器：BLOCKED（无真机/DevTools）')
    add('- 证据链接：—（不得以静态代码冒充）')
    add('')
    add('#### S. 关联')
    add('')
    add(f'- 业务链：{mc(s.get("业务链",""))}')
    cs=clause_related(m,6)
    add(f'- 关联需求：{", ".join(r["id"] for r in cs) if cs else "无条款级 REQ（条款缺口，见 9/11）"}')
    add(f'- 关联裁决/差异：{", ".join(d["id"] for d in decs_m) if decs_m else "无"}')
    add('- 开放问题：Q-ANALYTICS-001（埋点未定义）、Q-ENV-001（L4 环境）')
    add('')

for m,*_ in MODULES:
    for s in module_scen.get(m,[]):
        req_block(s)
add('')
add('---')
add('')

# ---------------- 5 非功能需求 ----------------
NFR=[
('NFR-PERF-001','性能','权限变更目标≤1秒，含已打开页面','撤权后 1s 内按钮/页面更新','运行态计时（WebSocket/1s 轮询）','BLOCKED','测试环境不可达'),
('NFR-SEC-001','安全','private 仅上传者本人，admin 不看他人 private','非上传者列表/详情/下载 403/404','private 读写矩阵','冲突 DEC-020','已裁决但代码不符'),
('NFR-SEC-002','安全','文件动作双门：全局码 + 对象/夹授权','缺任一不放行','接口负例 + 对象矩阵','部分','静态已核，L4 待补'),
('NFR-DATA-001','数据','租户 fail-closed，无集团=不可见','无集团用户查询恒空','无集团账号查询','已核（L2）','运行态待补'),
('NFR-AUDIT-001','审计','软删/回收站/审计留痕/激励重算不可关闭','删除/恢复有审计和回收站','删除→回收站→恢复链路','部分','运行态待补'),
('NFR-COMPAT-001','兼容','PC/MP 共用后端/账号/权限/数据，仅布局差异','同账号两端权限一致','双端同账号对照','部分','真机 BLOCKED'),
('NFR-PERF-002','性能','列表/统计/导出口径一致，范围在查询层','同筛选下列表与统计一致','同筛选对照 + 导出抽样','BLOCKED','运行态未测'),
('NFR-MSG-001','消息','审批提交/通过/驳回的通知','审批人/申请人收到通知','审批全链路','GAP','当前无站内信/推送'),
]
add('## 5. 非功能需求')
add('')
add('### 5.1 类别与指标')
add('')
add(table(['类别','指标示例','本项目状态'],[
('性能','P95 延迟、吞吐、并发、容量','权限≤1s BLOCKED；列表/统计/导出口径 BLOCKED'),
('可用性','SLA、MTTR、故障恢复','未定义'),
('安全','认证、授权、加密、密钥、越权','双门/租户已核 L2；private 冲突 DEC-020'),
('隐私','最小化、保留、删除、脱敏','保留期未定义；软删+回收站'),
('兼容','浏览器/OS/小程序内核/API 版本','PC/MP 同后端；真机 BLOCKED'),
('可访问性','WCAG 2.2 AA、键盘、读屏','未定义（待补）'),
('可观测','日志、指标、追踪、告警','日志有；指标/告警未定义'),
('可维护','模块化、契约、文档','契约脚本已接门禁；P3-3 待治理'),
('国际化','文案、时区、货币、RTL','单语言（中文），未定义'),
('灾备','RPO/RTO、备份、恢复','未定义（生产未授权）')]))
add('')
add('### 5.2 NFR 模板')
add('')
add('字段：需求 / 指标 / 测量方法 / 验收标准 / 证据 / 状态。以下 8 条按此展开。')
add('')
for nid,cat,req,acc,measure,status,note in NFR:
    add(f'### {nid} {req}')
    add('')
    add(f'- 需求：{req}')
    add(f'- 指标：{acc}')
    add(f'- 测量方法：{measure}')
    add(f'- 验收标准：Given 目标环境/账号 When {measure} Then {acc}')
    add(f'- 证据：待补（{note}）')
    add(f'- 状态：{status}')
    add('')
add('---')
add('')

# ---------------- 6 数据需求 ----------------
table_info=defaultdict(lambda: {'module':'','cols':set(),'migs':set(),'tenant':False})
for c in cols:
    t=c.get('表')
    if not t: continue
    d=table_info[t]; d['module']=d['module'] or c.get('模块','')
    d['cols'].add(c.get('列'))
    if c.get('迁移'): d['migs'].add(c.get('迁移'))
    if str(c.get('列')) in ('org_id','group_id','tenant_id'): d['tenant']=True
add('## 6. 数据需求')
add('')
add('### 6.1 实体清单')
add('')
erows=[]
for t,d in sorted(table_info.items()):
    kind='业务表' if t.startswith('biz_') else ('系统/权限表' if t.startswith('sys_') else '其他')
    erows.append([t,f'{kind}；{len(d["cols"])} 列',MODULE_CN.get(d['module'],d['module']),'未定义（软删+回收站）','是' if d['tenant'] else '按表/白名单（需复核）'])
add(table(['实体/表','说明','Owner','保留期','租户隔离'],erows))
add('')
add('### 6.2 字段字典')
add('')
key_tables=['biz_customer','biz_customer_event','biz_customer_stage_amount','biz_customer_indicator','biz_approval','biz_approval_node','biz_sea_pool','biz_file','biz_file_grant','biz_incentive_record','biz_reminder','biz_task','biz_score_entry','sys_user','sys_role','sys_perm_grant','biz_fabushi_book','biz_fabushi_post']
frows=[]
for t in key_tables:
    for f in [x for x in fields if x.get('表')==t]:
        col=f.get('列',''); cons=constraint_by_col.get((t,col),'')
        up=str(cons).upper()
        nullable='否' if 'NOT NULL' in up else ('是' if 'DEFAULT NULL' in up else '未标注')
        m=re.search(r'DEFAULT\s+(\'?[^\s\']+\'?)',str(cons)); default=m.group(1) if m else '—'
        enum=short(cons,70) if ('ENUM' in up or 'COMMENT' in up) else '—'
        frows.append([t,col,f.get('Java类型',''),nullable,default,enum,'—',short(f.get('注释') or '',50)])
add(table(['表','字段','类型','可空','默认','枚举/约束','校验','说明'],frows))
add('')
add(f'> 以上 {len(frows)} 行为关键表字段；完整 1081 列见登记册「数据字典」，字段级状态见附录 E。')
add('')
add('### 6.3 枚举与状态机')
add('')
enum_map=defaultdict(set)
for st in e_states:
    k=(st.get('实体',''),st.get('字段',''))
    if st.get('from'): enum_map[k].add(str(st['from']))
    if st.get('to'): enum_map[k].add(str(st['to']))
add(table(['实体','字段','枚举（观测值）','说明'],[[k[0],k[1],' / '.join(sorted(v)),'来自状态机与代码常量'] for k,v in enum_map.items()]))
add('')
add(table(['实体','from','to','触发','守卫','副作用'],[[s.get('实体',''),s.get('from',''),s.get('to',''),s.get('触发动作',''),short(s.get('守卫/条件',''),60),short(s.get('副作用',''),60)] for s in e_states]))
add('')
add('### 6.4 生命周期/保留/审计')
add('')
for x in ['创建/更新：业务表统一审计字段（created_at/updated_at/created_by/updated_by，按表实际列）；','软删：`deleted` 逻辑删（MyBatis-Plus `@TableLogic`）；','回收站：删除→快照/审计→回收站→恢复/彻底删除；','保留期：未定义（需产品裁决）；','审计：审批/删除/恢复/权限变更/激励重算留痕，不允许关闭；','清理：死 pending 提醒/超时锁/过期 verification 有定时任务，运行态未测。']:
    add(f'- {x}')
add('')
add('### 6.5 迁移 / 回填')
add('')
mig=Counter()
for c in cols:
    if c.get('迁移'): mig[c['迁移']]+=1
add(f'- 迁移文件：{len(mig)} 个（Flyway，`aigicrm-backend/src/main/resources/db/migration/`）。')
add(f'- 回填：以迁移内 UPDATE/INSERT 为准；对账 SQL 未统一（待补）。')
add('- 空库重放：BLOCKED（无本地 MySQL/容器）。')
add('- 回滚：Flyway 前向迁移为主；回滚脚本未定义（发布 BLOCKED，DEC-042）。')
add('')
add('| 迁移 | 涉及列数 |')
add('|---|---|')
for k,v in sorted(mig.items())[:30]:
    add(f'| {mc(k)} | {v} |')
add('')
add(f'> 共 {len(mig)} 个迁移；其余见原子级探测「数据表列」迁移列。')
add('')
add('---')
add('')

# ---------------- 7 接口需求 ----------------
def short_src(p):
    s=str(p or '')
    s=re.sub(r'^.*/([^/]+)$',r'\1',s)
    return s
add('## 7. 接口需求')
add('')
add('### 7.1 API 契约')
add('')
add(table(['方法','路径','权限码','Service','Feature Key','来源'],[[a.get('HTTP',''),a.get('路径',''),perm_of(a),short(a.get('Service调用',''),40),short(a.get('Feature Key',''),50),short_src(a.get('来源',''))] for a in apis]))
add('')
add('> 权限码已按 Controller `@PreAuthorize` 重新提取（352 端点 / 325 有码），修正原自动匹配的 146 处错位；入参/返回/事务见登记册「API契约」；错误码/幂等/限流当前未统一编号。')
add('')
add('### 7.2 错误码目录')
add('')
add(table(['错误码','含义','HTTP','提示','恢复'],[
('400','参数非法/业务校验失败','400','具体 message（见消息目录）','修正后重试'),
('401','未登录/Token 失效','401','请重新登录','登录'),
('403','无功能码/超范围/对象授权失败','403','无权限或数据不存在','申请权限/切换范围'),
('404','对象不存在或不可见','404','数据不存在','刷新/返回'),
('409','重复/状态冲突（如重复审批）','409/业务提示','该审批已处理/重名','刷新后重试'),
('500','未预期异常','500','系统繁忙','重试/联系管理员')]))
add('')
mt=Counter(str(m.get('类型','')) for m in msgs_v)
add('校验/业务提示类型分布：'+ '；'.join(f'{k} {v} 条' for k,v in mt.most_common()))
add('')
add('### 7.3 认证/幂等/限流/重试')
add('')
for x in ['认证：JWT（含 jti、当前集团）；改密/停用后旧 token 失效；','权限刷新：cache+epoch → WebSocket ticket + 1 秒轮询兜底；','登录限流：用户名+IP 5 次、IP 20 次/15 分钟；找回密码 lookup/send-code/reset 三段限流；','幂等：未统一实现（重复审批靠条件更新/唯一约束，见 DEC-024 相关）；','限流：仅登录/验证码有明确阈值；业务接口未定义；','重试/熔断：未定义（文件存储/消息通道失败无统一降级）。']:
    add(f'- {x}')
add('')
add('### 7.4 事件/Webhook')
add('')
add(table(['事件','触发','载荷','消费方','重试/死信'],[
('权限刷新','角色/用户/部门/配置变更','permEpoch/功能码/范围','PC/MP 客户端','1 秒轮询兜底'),
('审批待办','提交/通过/驳回','审批ID/类型/节点','审批列表/工作台计数','无推送（GAP）'),
('外部 Webhook','无','—','—','未实现')]))
add('')
add('### 7.5 第三方依赖')
add('')
add(table(['依赖','用途','SLA','失败降级','Owner'],[
('微信小程序','登录/上传/web-view/PDF','平台 SLA','提示重试','产品/技术'),
('文件存储 OSS/本地','上传/下载/预览','未定义','本地/失败提示','技术'),
('短信/邮件','找回密码验证码','未定义','邮件发送被拒→手机号','技术'),
('WebSocket','权限刷新','未定义','1 秒轮询','技术')]))
add('')
add('---')
add('')

# ---------------- 8 UX 需求 ----------------
add('## 8. UX 需求')
add('')
add('### 8.1 页面清单')
add('')
prows=[]
for f in feats:
    prows.append([f.get('operation',''),f.get('pc','') or '—',f.get('mp','') or '—',feat_module(f['key']),f['key'],f.get('permission',''),f.get('scope','')])
add(table(['页面/动作','PC 入口','MP 入口','模块','Feature Key','权限','数据范围'],prows))
add('')
add(f'> 共 {len(prows)} 个功能入口；完整界面动作 {len(uis)} 条见原子级探测「界面动作」。')
add('')
add('### 8.2 字段级规格')
add('')
add('关键表单字段（客户/审批）如下；完整 783 字段见附录 E 与登记册「字段规格」。')
add('')
add(table(['页面/表单','字段','标签/注释','类型','必填','校验','默认','权限'],[
['客户新增/编辑','customer_name','客户全称','String','是（按业务）','非空/归一化查重','—','customer:add/edit'],
['客户新增/编辑','owner_id','负责人','Long','是','在可管理范围','当前用户','customer:add/edit'],
['客户新增/编辑','dept_id','部门','Long','是','在可管理范围','负责人部门','customer:add/edit'],
['客户新增/编辑','register_date','注册日','LocalDate','否','需 customer:date:edit 才能改','当天','字段级'],
['客户财务','stage_amount','阶段金额','Decimal','否','非负/阶段枚举','—','finance:manage 等'],
['审批提交','approval_type','审批类型','String','是','claim/transfer/extend/storage','—','approval:submit'],
['审批提交','reason','申请原因','String','是','长度/非空','—','approval:submit'],
['审批处理','comment','审批意见','String','否','长度','—','approval:approve/reject']]))
add('')
add('### 8.3 页面状态')
add('')
for x in ['空态：列表无数据/筛选无结果；','加载态：首屏/分页/提交中；','错误态：400/403/404/500 的提示与恢复；','无权限态：菜单隐藏、按钮禁用、直达 403；','只读态：分享/查看权限下不可编辑；','草稿态：权限变化时保留输入并提示保存（D17 要求）；','权限变化态：WS/轮询刷新按钮，已打开表单不丢输入。']:
    add(f'- {x}')
add('')
add('### 8.4 响应式/小程序')
add('')
add(table(['模块','PC 页面数','MP 页面数','说明'],[[m,len({str(f.get('pc','')) for f in feats if feat_module(f['key'])==m and f.get('pc')}),len({str(f.get('mp','')) for f in feats if feat_module(f['key'])==m and f.get('mp')}),'同后端/同权限，仅布局差异'] for m,*_ in MODULES]))
add('')
add('- 真机验收清单：登录、上传、web-view/PDF、tabBar、手势返回、弱网；当前 BLOCKED。')
add('')
add('### 8.5 可访问性/文案')
add('')
for x in ['目标：WCAG 2.2 AA（未验收）；','键盘/焦点/对比度/读屏：未定义；','文案风格：错误提示中性（账号或密码错误），不泄露对象存在性；','国际化：单语言（中文），未定义。']:
    add(f'- {x}')
add('')
add('---')
add('')

# ---------------- 9 分析与实验 ----------------
add('## 9. 分析与实验')
add('')
add('### 9.1 事件字典')
add('')
add(table(['事件','触发','属性','用途','Owner'],[['—（未定义）','—','—','当前代码/文档未发现埋点定义；登记 Q-ANALYTICS-001','产品/技术']]))
add('')
add('### 9.2 指标/漏斗')
add('')
add('- 北极星指标：客户资源公司化（负责人制/保护期/公海回收覆盖率）。')
add('- 护栏指标：越权 0、审批重复处理 0、列表/统计/导出口径一致率 100%。')
add('')
add(table(['模块','指标'],[[m,met] for m,_,met,_ in MODULES]))
add('')
add('### 9.3 实验设计')
add('')
add('- 无 A/B 实验；单集团部署，按版本发布/灰度（发布受 DEC-042 约束）。')
add('')
add('---')
add('')

# ---------------- 10 发布与运营 ----------------
add('## 10. 发布与运营')
add('')
add('### 10.1 发布计划')
add('')
add(table(['阶段','范围','时间','回滚','Owner'],[['全量','生产','未授权（DEC-042 blocked）','未定义','dongjun']]))
add('')
add('### 10.2 特性开关')
add('')
add('| 开关 | 默认 | 作用 | 清理计划 |')
add('|---|---|---|---|')
add('| —（未发现） | — | 代码/配置中未索引到特性开关 | — |')
add('')
add('### 10.3 监控/告警')
add('')
add(table(['指标','阈值','告警','处理'],[
('健康检查 `/actuator/health`','非 UP','未接告警','人工/容器重启（生产未授权）'),
('登录失败率','5 次/用户名、20 次/IP/15 分钟','限流','提示/封禁策略'),
('权限刷新延迟','目标 ≤1s','未接告警','WS/轮询排查')]))
add('')
add('### 10.4 回滚')
add('')
add('- 触发条件：发布后 P1/P0 故障、迁移失败、权限越权。')
add('- 回滚步骤：应用回滚 + Flyway 兼容（前向迁移）；数据回滚未定义。')
add('- 验证：健康检查、登录、客户列表、审批、文件下载。')
add('- 当前：生产未授权，发布/回滚均 BLOCKED。')
add('')
add('### 10.5 支持/培训')
add('')
add('- FAQ/培训材料/支持入口/升级路径：未定义（待补）。')
add('')
add('---')
add('')

# ---------------- 11 风险 / 开放问题 / 决策 ----------------
add('## 11. 风险 / 假设 / 开放问题 / 决策')
add('')
add('### 11.1 RAID')
add('')
rrows=[]
for r in risks:
    rrows.append(['Risk',short(r.get('风险/差异',''),60),short(r.get('影响/条件',''),80),short(r.get('建议验收',''),80),'dongjun',r.get('状态','')])
rrows.append(['Risk','原子级探测工作簿权限列错位','146/351 与源码注解不符，会误导接口权限文档','按 @PreAuthorize 重新提取并回填；原表备份为 pre-permfix','dongjun','已修复（2026-11-28）'])
rrows.append(['Dependency','测试环境/测试账号不可达','L4 无法验收','恢复环境或授权测试写操作','dongjun','open'])
rrows.append(['Dependency','Sonar/VS Code 桥不可用','质量门禁证据缺失','认证/修复桥','dongjun','open'])
add(table(['类型','内容','影响','缓解','Owner','状态'],rrows))
add('')
add('### 11.2 开放问题')
add('')
qrows=[]
for d in decs:
    if d.get('status')=='open':
        qrows.append([f'Q-{d["id"].replace("DEC-AIGICRM-","")}',d.get('topic',''),'产品/技术','待定','open'])
qrows.append(['Q-ANALYTICS-001','埋点/事件字典未定义','产品/技术','待定','open'])
qrows.append(['Q-ENV-001','L4 测试环境不可达','运维/技术','待定','blocked'])
add(table(['ID','问题','需要谁','截止','状态'],qrows))
add('')
add('### 11.3 决策记录')
add('')
add(table(['ID','决策','依据','影响','日期','决策人'],[[d['id'],short(d.get('topic',''),60),short(d.get('authority',''),30),len(d.get('affected') or []),d.get('decided_at','') or '—','dongjun'] for d in decs]))
add('')
add('---')
add('')

# ---------------- 12 RTM ----------------
def tables_for_req(rid):
    ts=[]
    for k in req_features(rid):
        for f in fields:
            if k in str(f.get('Feature Key','')) and f.get('表') and f['表'] not in ts: ts.append(f['表'])
    return ts[:6]
def apis_for_req(rid):
    out=[]
    for a in apis:
        if rid in str(a.get('关联REQ','')): out.append(a)
    return out
def anchors_for_req(rid):
    out=[]
    for k in req_features(rid):
        for a in feat_by.get(k,{}).get('anchors',[]):
            if a.get('path') and a['path'] not in out: out.append(a['path'])
    return out
add('## 12. 追溯矩阵（RTM）')
add('')
add('### 12.1 条款级 RTM（106 条）')
add('')
rrows=[]
for r in reqs:
    aa=apis_for_req(r['id']); ts=tables_for_req(r['id']); an=anchors_for_req(r['id'])
    rrows.append([r['id'],len(req_features(r['id'])),', '.join(req_features(r['id'])[:4])+(' 等' if len(req_features(r['id']))>4 else ''),
                  len(aa),', '.join(str(a.get('路径','')) for a in aa[:2]),', '.join(ts),len(an),short(an[0] if an else '—',60),'L2 静态；L3/L4 待补','PARTIAL' if req_features(r['id']) else '未链接'])
add(table(['REQ-ID','FEAT 数','Feature（前4）','接口数','接口（前2）','表','锚点数','锚点样例','测试/证据','状态'],rrows))
add('')
add('### 12.2 行为级 RTM（56 条）')
add('')
brows=[]
for s in scenarios:
    m=s.get('模块',''); aa=module_api.get(m,[]); ts=module_tables(m,4)
    brows.append([scen_req(s),s.get('页面',''),len(aa),', '.join(str(a.get('路径','')) for a in aa[:2]),', '.join(ts),short(s.get('代码实现',''),60),'L2 静态；L4 BLOCKED','draft'])
add(table(['REQ-ID','页面/入口','接口数','接口（前2）','表','代码锚点','测试/证据','状态'],brows))
add('')
add('---')
add('')

# ---------------- 13 变更控制 ----------------
add('## 13. 变更控制')
add('')
add('### 13.1 变更流程')
add('')
for i,x in enumerate(['提出变更（原因/范围/来源）；','影响分析（REQ/页面/API/表/测试/发布）；','评审与批准（用户/产品裁决优先）；','更新文档/RTM/测试/台账；','通知相关方并留痕。'],1):
    add(f'{i}. {x}')
add('')
add('- 变更必须产生新的 DEC 或更新旧 DEC；不得在正文静默改口径。')
add('- 任何“已实现/已验证”状态必须同时更新 12 章 RTM 与证据。')
add('')
add('### 13.2 变更记录')
add('')
add(table(['版本','日期','变更','影响 REQ','修改人/审批'],[
('v1.0','2026-11-28','按 K-SHARED-REQ-001 v3 重写：0–13 章 + 附录 A–K；106 条款级 + 56 行为级需求','全部','Claude / dongjun'),
('D1–D28','2026-11-22/23','法布施/客户/审批/任务/文件等需求变更与裁决','见 REQUIREMENT-DELTA','用户裁决')]))
add('')
add('---')
add('')

# ---------------- 附录 A–K（按 K-SHARED-REQ-001 v3 的附录结构） ----------------
add('## 附录 A：需求质量检查（ISO 29148）')
add('')
for x in ['必要（Necessary）','单一（Singular）','无歧义（Unambiguous）','完整（Complete）','一致（Consistent）','可验证（Verifiable）','可追溯（Traceable）','可判定（Decidable）','有优先级（Prioritized）','有状态（Stateful）']:
    add(f'- [ ] {x}')
add('')
add('## 附录 B：验收标准模式')
add('')
add('### B.1 Given/When/Then')
add('')
add('```text')
add('Given <前置/权限/状态> When <动作> Then <可观察结果>')
add('```')
add('')
add('### B.2 决策表')
add('')
add(table(['功能码','数据范围','对象授权','DENY','结果'],[['有','范围内','有','无','允许'],['有','范围内','无','无','403'],['有','范围外','—','无','403/空'],['无','—','—','无','403'],['admin','all','—','无','动作仍需码'],['有','范围内','有','有','拒绝（DENY 优先）']]))
add('')
add('### B.3 边界值')
add('')
add('- 名称空/超长、金额 0/负/超限、日期跨保护期、分页空/末页、并发重复提交、权限撤销瞬间。')
add('')
add('### B.4 状态迁移')
add('')
add('- 只能按 6.3 的 from→to 迁移；跳过/回退必须显式定义；并发用条件更新。')
add('')
add('### B.5 权限矩阵')
add('')
add('- 见附录 G；每个动作至少 1 条允许 + 1 条拒绝；对象/字段级另测。')
add('')
add('### B.6 并发/幂等')
add('')
add('- 审批处理用条件更新；捞取用原子锁；重复提交应只成功一次或幂等。')
add('')
add('## 附录 C：大厂模板对照')
add('')
add(table(['来源','核心','本规格书对应'],[
('Amazon PR/FAQ','新闻稿 + FAQ 先写','2.1/2.2'),
('Google Design Doc','Context/Goals/Non-goals/Alternatives','2.3/B 备选'),
('Atlassian PRD','目标/用户故事/验收','4/12'),
('Basecamp Shape Up','固定时间/范围裁剪','10 发布'),
('Stripe RFC','接口/错误/幂等/兼容','7'),
('ISO/IEC/IEEE 29148','需求质量/可验证/可追溯','4.3/附录 A'),
('DO-178C','证据等级/追溯','12/R')]))
add('')
add('## 附录 D：填写检查清单')
add('')
for x in ['每条 REQ 有 A–S 18 字段；','每个动作有 API + 表字段；','每个状态变化有 from→to/守卫/副作用；','每个权限动作有允许/拒绝两条路径；','每个导出/统计与列表同范围同口径；','每个迁移有版本/回填/对账/回滚；','每条验收有测试类型和证据等级；','每条差异有 DEC 编号/权威/状态；','没有“文档说已实现”当 L4 证据；','没有臆造优先级/指标/埋点。']:
    add(f'- [ ] {x}')
add('')
add('## 附录 E：字段级规格模板')
add('')
add('> 本附录按模板 E.1–E.5 结构填写 AIGICRM 实例。')
add('')
add('### E.1 字段清单')
add('')
add(table(['表','字段','类型','注解','注释/约束','Feature Key'],[[f.get('表',''),f.get('列',''),f.get('Java类型',''),short(f.get('注解',''),30),short(f.get('注释') or constraint_by_col.get((f.get('表'),f.get('列')),'') or '',70),short(f.get('Feature Key',''),40)] for f in fields if f.get('表') in key_tables][:220]))
add('')
add('> 完整 783 字段见登记册「字段规格」。')
add('')
add('### E.2 字段状态矩阵')
add('')
add(table(['字段','可见','可编辑','脱敏','依据'],[
['biz_customer.customer_name','范围内可见','customer:edit','否','客户读写矩阵'],
['biz_customer.owner_id','范围内可见','customer:edit/transfer','否','转移需审批'],
['biz_customer.register_date','范围内可见','customer:date:edit','否','字段级权限'],
['biz_customer.last_invoice_date','范围内可见','仅系统推导','否','INV-03 开票日纯推导'],
['biz_customer_stage_amount.amount','finance:view','finance:manage 等','按角色','财务字段码'],
['sys_user.phone','按权限','system:user:edit','是（列表掩码）','敏感字段'],
['biz_file.storage_path','仅授权对象','仅系统','—','private/对象 ACL'],
['biz_incentive_record.score','范围内可见','系统计算','否','激励重算']]))
add('')
add('> 字段状态矩阵当前未在代码中集中定义；上表为已知敏感字段，需按角色×字段复核（Q-FIELD-001）。')
add('')
add('### E.3 校验规则')
add('')
add(table(['规则ID','REQ','模块','规则原文','来源'],[[r.get('规则ID',''),r.get('REQ',''),r.get('模块',''),short(r.get('规则原文',''),90),short(r.get('来源',''),40)] for r in rules[:80]]))
add('')
add(f'> 共 {len(rules)} 条规则；完整见原子级探测「规则清单」。')
add('')
add('### E.4 错误文案目录')
add('')
add(table(['模块','类型','消息/提示','类.方法','来源'],[[m.get('模块',''),m.get('类型',''),short(m.get('消息/提示',''),70),short(str(m.get('类',''))+'.'+(str(m.get('方法')) if m.get('方法') else '—'),40),short_src(m.get('来源',''))] for m in msgs_v[:100]]))
add('')
add(f'> 共 {len(msgs_v)} 条校验/业务提示；完整见登记册「消息目录」。')
add('')
add('### E.5 字段级示例')
add('')
add(table(['项','内容'],[
('UI 标签','客户全称'),
('API 字段','customerName'),
('DB 列','biz_customer.customer_name'),
('类型','String'),
('必填','是（业务）'),
('默认','—'),
('校验','非空；归一化查重；超长拦截'),
('权限','customer:add / customer:edit'),
('错误文案','客户名称不能为空 / 已存在同名客户'),
('来源','CustomerService.create / CustomerController.java:175')]))
add('')
add('## 附录 F：API 契约模板')
add('')
add('> 本附录按模板 F.1–F.7 结构填写 AIGICRM 实例。')
add('')
add('### F.1 端点契约')
add('')
add(table(['HTTP','路径','权限码','控制器','Service','Feature Key'],[[a.get('HTTP',''),a.get('路径',''),perm_of(a),a.get('控制器',''),short(a.get('Service调用',''),40),short(a.get('Feature Key',''),50)] for a in apis[:60]]))
add('')
add('> 节选 60 条；完整 352 条见 7.1 与登记册「API契约」。')
add('')
add('### F.2 请求/响应 Schema')
add('')
add('```text')
add('POST /api/customer/add')
add('Request:  BizCustomer { customerName, devType, industry, ownerId, officeId, regionId, deptId, registerDate, contacts[] }')
add('Response: Result<Long> { code:200, message:"ok", data:<customerId> }')
add('')
add('POST /api/approval/{id}/approve')
add('Request:  { comment?: string, extendDays?: 1..3650 }')
add('Response: Result<Void> { code:200, message:"ok" }')
add('')
add('POST /api/file/upload')
add('Request:  multipart/form-data { file, folderId?, bizType?, bizId? }')
add('Response: Result<FileVO> { id, name, size, url, private }')
add('```')
add('')
add('> Schema 以接口实际入参/返回为准；完整请求/响应见登记册「API契约」的“请求参数/响应”列。')
add('')
add('### F.3 错误码目录')
add('')
add(table(['错误码','含义','HTTP','提示','恢复'],[
('400','参数非法/业务校验失败','400','具体 message（见消息目录）','修正后重试'),
('401','未登录/Token 失效','401','请重新登录','登录'),
('403','无功能码/超范围/对象授权失败','403','无权限或数据不存在','申请权限/切换范围'),
('404','对象不存在或不可见','404','数据不存在','刷新/返回'),
('409','重复/状态冲突（如重复审批）','409/业务提示','该审批已处理/重名','刷新后重试'),
('500','未预期异常','500','系统繁忙','重试/联系管理员')]))
add('')
add('### F.4 分页/排序/筛选')
add('')
add('- 分页：MyBatis-Plus `IPage`，参数名以各接口为准；未统一封装。')
add('- 排序：多按 `created_at desc`/业务字段；未统一白名单。')
add('- 筛选：客户列表支持关键词/行业/部门/状态/保护期；其他模块见页面与接口。')
add('')
add(table(['列表接口','分页','筛选（已知）'],[
['GET /api/customer/list','是','keyword/industry/dept/status/protection'],
['GET /api/file/list','是','folder/type/keyword'],
['GET /api/approval/list','是','type/status/scope'],
['GET /api/incentive/records','是','customer/category/period'],
['GET /api/fabushi/posts/','是','分区/作者/时间']]))
add('')
add('### F.5 并发/幂等/重试')
add('')
add('- 审批：节点条件更新 `pending→approved`，并发只成功一次；')
add('- 捞取：`available→pending_approval` 原子锁；')
add('- 重复提交：未统一幂等键；以唯一约束/条件更新兜底；')
add('- 重试：客户端重试未定义；服务端无统一退避/熔断。')
add('')
add('### F.6 事件/Webhook')
add('')
add(table(['事件','触发','载荷','消费方','重试/死信'],[
('权限刷新','角色/用户/部门/配置变更','permEpoch/功能码/范围','PC/MP 客户端','1 秒轮询兜底'),
('审批待办','提交/通过/驳回','审批ID/类型/节点','审批列表/工作台计数','无推送（GAP）'),
('外部 Webhook','无','—','—','未实现')]))
add('')
add('### F.7 兼容/废弃')
add('')
add('- API 版本：无 `/v1` 前缀，路径即契约；破坏性变更需 DEC。')
add('- 废弃字段：`biz_customer.group_id`、`biz_customer.legal_entity_id`（迁移加列但从未回填，全表 NULL；集团名/分公司名直接存字符串）。')
add('- 小程序 web-view 依赖需过内核兼容门（K-ENG-FE-001）。')
add('')
add('## 附录 G：权限矩阵模板')
add('')
add('> 本附录按模板 G.1–G.5 结构填写 AIGICRM 实例。')
add('')
add('### G.1 五个维度')
add('')
add(table(['维度','本项目实现','备注'],[
('功能码','`@PreAuthorize` + 权限码','如 customer:add'),
('数据范围','7 档 / 技术档（all/region/office/dept/team/self/custom）','DEC-015 待裁决'),
('对象/行级','负责人/分享/文件 ACL/private/审批节点/池级授权','按模块'),
('字段级','注册日/财务等字段码','矩阵待补'),
('租户/集团','单集团 fail-closed；无集团=不可见','跨集团为预留')]))
add('')
add('### G.2 决策优先级')
add('')
add(table(['顺序','规则','结果'],[['1','未认证','401'],['2','DENY/显式拒绝','403'],['3','无功能码','403'],['4','超出数据范围','403/空'],['5','对象授权不通过','403/404'],['6','字段级不可见','脱敏/隐藏'],['7','全部通过','允许']]))
add('')
add('### G.3 权限矩阵')
add('')
add(table(['角色','默认数据范围','客户','审批','文件','激励','公海','系统管理','法布施','备注'],[[r.get('角色',''),r.get('默认数据范围',''),r.get('客户',''),r.get('审批',''),r.get('文件',''),r.get('激励',''),r.get('公海',''),r.get('系统管理',''),r.get('法布施',''),r.get('备注','')] for r in roles]))
add('')
add('### G.4 权限测试矩阵')
add('')
add(table(['用例','角色','动作','预期'],[
['C1','销售员','看本人范围内客户','200'],
['C2','销售员','看他人未分享客户','403/空'],
['C3','销售员','新增客户（有码）','200'],
['C4','销售员','新增客户（无码）','403'],
['C5','总监','转移下级客户','200/走审批'],
['C6','行政','编辑客户（无 edit）','403'],
['C7','admin','看他人 private 文件','403/404（DEC-020）'],
['C8','外部/未登录','任意接口','401']]))
add('')
add('### G.5 规则')
add('')
add('- 后端是最终边界；前端显隐只是体验；')
add('- 数据范围在查询层拼 wrapper，导出/统计同源；')
add('- 对象/字段/租户逐层校验，DENY 优先；')
add('- 权限变更 ≤1s 生效（BLOCKED）。')
add('')
add('## 附录 H：消息目录模板')
add('')
add('> 本附录按模板 H.1–H.5 结构填写 AIGICRM 实例。')
add('')
add('### H.1 消息清单')
add('')
add(table(['触发','接收人','通道','消息/结果','代码/证据','状态'],[[m.get('触发',''),m.get('接收人',''),m.get('通道',''),m.get('消息/结果',''),short(m.get('代码/证据',''),50),m.get('状态','')] for m in msgs]))
add('')
add('### H.2 模板结构')
add('')
add(table(['字段','说明'],[('消息ID','唯一编号'),('触发','事件/动作'),('接收人','角色/用户'),('通道','站内/推送/邮件/IM'),('模板','标题/正文变量'),('时机','即时/汇总'),('重试/降级','失败策略')]))
add('')
add('### H.3 失败处理')
add('')
add('- 当前无统一消息重试/死信；审批无站内信/推送（GAP）；微信订阅消息未接（D11）。')
add('')
add('### H.4 示例')
add('')
add(table(['项','内容'],[('消息ID','MSG-APR-001'),('触发','提交审批'),('接收人','当前节点审批人'),('通道','站内待办 + 工作台计数'),('模板','待审批单：类型/申请人/客户/单号'),('时机','即时'),('重试/降级','无（未实现）')]))
add('')
add('### H.5 规则')
add('')
add('- 业务通知与校验提示分开登记；')
add('- 提示不得泄露对象存在性/敏感字段；')
add('- 每条消息有接收人、通道、时机；缺失记 GAP。')
add('')
add('## 附录 I：测试矩阵模板')
add('')
add('> 本附录按模板 I.1–I.5 结构填写 AIGICRM 实例。')
add('')
add('### I.1 测试清单')
add('')
trows=[]
for s in scenarios:
    gap=str(s.get('差异/缺口',''))
    status='GAP' if ('GAP' in gap or '缺失' in gap) else ('待补运行态' if ('BLOCKED' in gap or '运行态' in gap) else '静态已核')
    trows.append([f'T-{scen_req(s)}','场景',s.get('模块',''),s.get('菜单',''),short(s.get('返回结果',''),70),status])
for d in decs:
    dd=diff_by_id.get(d['id'],{})
    trows.append([f'T-{d["id"]}','差异',dd.get('模块',''),short(d.get('topic',''),40),short(dd.get('建议/下一步',''),70),'待验' if d.get('status')!='decided' else '已裁决/待运行'])
for nid,cat,req,acc,measure,status,note in NFR:
    trows.append([f'T-{nid}',cat,'全局',short(req,40),acc,status])
add(table(['测试ID','类型','模块','场景/主题','期望','状态'],trows))
add('')
add('### I.2 覆盖矩阵')
add('')
add(table(['模块','场景数','条款REQ数','FEAT 数','状态'],[
 [m,len(module_scen.get(m,[])),len(module_reqs.get(m,[])),len(module_feats.get(m,[])),'L2 静态；L4 BLOCKED'] for m,*_ in MODULES]))
add('')
add('### I.3 Gherkin 示例')
add('')
add('```gherkin')
add('Feature: 登录')
add('  Scenario: 正确凭据登录')
add('    Given 账号启用且密码正确')
add('    When 提交登录')
add('    Then 返回 JWT/用户/权限/permEpoch')
add('')
add('  Scenario: 连续失败限流')
add('    Given 同一用户名 5 次失败')
add('    When 再次登录')
add('    Then 触发限流提示')
add('```')
add('')
add('### I.4 必测类型')
add('')
add(table(['类型','范围','当前状态'],[
('单测','Service/规则','待补'),
('契约','352 接口/权限守卫','静态 PASS；L4 待补'),
('集成','审批→客户/公海/文件','BLOCKED'),
('E2E','PC/小程序关键链','BLOCKED'),
('性能','权限≤1s/列表/导出','BLOCKED'),
('安全','越权/private/租户/上传','部分 L2；L4 BLOCKED'),
('A11y','WCAG 2.2 AA','未定义')]))
add('')
add('### I.5 证据等级')
add('')
add(table(['等级','含义','可用于'],[
('L1','声明/文档','不得写 verified'),
('L2','静态代码/接口/表存在','PARTIAL'),
('L3','测试通过','implemented 的验证'),
('L4','运行态/真机证据','ALIGNED/verified')]))
add('')
add('## 附录 J：状态机 / ERD / 时序图模板')
add('')
add('> 本附录按模板 J.1–J.5 结构填写 AIGICRM 实例。')
add('')
add('### J.1 状态机表')
add('')
add(table(['实体','字段','from','to','触发','守卫','副作用','代码锚点'],[[s.get('实体',''),s.get('字段',''),s.get('from',''),s.get('to',''),s.get('触发动作',''),short(s.get('守卫/条件',''),50),short(s.get('副作用',''),50),short(s.get('代码锚点',''),40)] for s in e_states]))
add('')
add('### J.2 Mermaid 状态图')
add('')
add('```mermaid')
add('stateDiagram-v2')
add('  [*] --> normal: 新建/导入')
add('  normal --> warning: 到期日前30天')
add('  warning --> normal: 延期/开票')
add('  normal --> released: 释放/到期')
add('  warning --> released: 到期')
add('  released --> claimed: 捞取审批通过')
add('  claimed --> normal: 归属生效')
add('```')
add('')
add('### J.3 ERD 表')
add('')
add(table(['表','模块','列数','主键（推断）','外键列（_id 推断）'],[
 [t,MODULE_CN.get(d['module'],d['module']),len(d['cols']),'id',', '.join(sorted([c for c in d['cols'] if str(c).endswith('_id') and c!='id'])[:6])] for t,d in sorted(table_info.items())]))
add('')
add('### J.4 时序图')
add('')
add(table(['场景','UI','API','Controller','Service','表/实体','副作用/消息'],[[c.get('场景',''),short(c.get('UI',''),30),short(c.get('API',''),40),short(c.get('Controller',''),30),short(c.get('Service',''),30),short(c.get('表/实体',''),30),short(c.get('副作用/消息',''),50)] for c in codepaths]))
add('')
add('### J.5 规则')
add('')
add('- 状态机必须有 from/to/守卫/副作用；')
add('- ERD 主外键以 DDL 为准，推断列需复核；')
add('- 时序图描述静态调用链，运行态另测。')
add('')
add('## 附录 K：变更影响分析模板')
add('')
add('> 本附录按模板 K.1–K.4 结构填写 AIGICRM 实例。')
add('')
add('### K.1 变更单')
add('')
add(table(['字段','内容'],[
('Change-ID','CHG-DEC-020'),
('类型','权限/数据/代码'),
('描述','private 空间读取隔离：仅上传者本人；admin 不看他人 private'),
('影响 REQ','CUST-003/008、FILE-001/002/003/004'),
('影响页面','文件列表/详情/下载/分享/ACL'),
('影响 API','/api/file/*、/api/file/folders/*'),
('影响表','biz_file、biz_file_grant'),
('影响测试','private 读写矩阵、越权负例'),
('回滚','权限规则开关/回退版本（未定义）'),
('状态','已裁决/代码不符（DEC-020）')]))
add('')
add('### K.2 影响矩阵')
add('')
add(table(['Change-ID','级别','描述','影响功能','建议/下一步','状态'],[[d.get('编号',''),d.get('级别',''),short(d.get('差异点',''),50),short(d.get('关联功能',''),50),short(d.get('建议/下一步',''),80),d.get('当前状态','')] for d in diffs if d.get('编号')]))
add('')
add('### K.3 变更流程')
add('')
for i,x in enumerate(['提出变更（原因/范围/来源）；','影响分析（REQ/页面/API/表/测试/发布）；','评审与批准（用户/产品裁决优先）；','更新文档/RTM/测试/台账；','通知相关方并留痕。'],1):
    add(f'{i}. {x}')
add('')
add('### K.4 版本与废弃')
add('')
add('- 版本号：v<主>.<次>；破坏性变更升主版本并记 DEC；')
add('- 废弃：需求/字段/接口废弃保留历史与替代项，不得直接删除；')
add('- 追溯：旧链路保留在台账与 RTM 历史中。')
add('')
add('---')
add('')
add('> 本规格书为静态还原，不是发布结论；运行态、真机、生产发布需另行验收。')
OUT.write_text('\n'.join(L)+'\n',encoding='utf-8')
print('wrote',OUT,'lines',len(L))
