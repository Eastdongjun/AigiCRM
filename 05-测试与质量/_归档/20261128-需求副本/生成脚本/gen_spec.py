import re
from collections import Counter, defaultdict
from pathlib import Path
import yaml
from openpyxl import load_workbook

PROJ=Path('/Users/dongjun/东来/Agent/05-领域/01-工程/10-项目/aigicrm')
REQ=PROJ/'04-核心资产/alignment/req.yaml'
FEAT=PROJ/'04-核心资产/alignment/feat.yaml'
LINK=PROJ/'04-核心资产/alignment/links.yaml'
DEC=PROJ/'04-核心资产/alignment/decisions.yaml'
BEH=PROJ/'04-核心资产/alignment/AIGICRM-行为剧本-全模块-20261128.xlsx'
FULL=PROJ/'04-核心资产/alignment/AIGICRM-需求功能总表-20261128.xlsx'
ATOM=PROJ/'04-核心资产/alignment/AIGICRM-原子级探测-20261128.xlsx'
OUT=PROJ/'03-阶段/02-需求/需求规格书-AIGICRM-v1.md'

reqs=yaml.safe_load(REQ.read_text(encoding='utf-8'))['requirements']
feats=yaml.safe_load(FEAT.read_text(encoding='utf-8'))['features']
links=yaml.safe_load(LINK.read_text(encoding='utf-8'))['links']
decs=yaml.safe_load(DEC.read_text(encoding='utf-8'))['decisions']
feat_by={f['key']:f for f in feats}
MODULE_LABEL={'认证':'认证与账号','认证/个人中心':'个人中心','工作台':'工作台','小程序外壳':'个人中心','客户':'客户管理','客户/公海':'客户管理','待办任务':'待办任务','文件':'文件管理','激励(四项激励)':'四项激励','激励(四项服务)':'四项激励','激励':'四项激励','提醒':'提醒管理','提醒/通知':'提醒管理','审批':'审批管理','公海':'公海管理','统计':'统计分析','积分':'积分管理','系统':'系统管理','法布施':'法布施','我的':'个人中心'}
def feat_module(k): return MODULE_LABEL.get(feat_by.get(k,{}).get('module',''),'跨模块/全局')
def req_features(rid): return [l['feat'] for l in links if l['req']==rid]
DOC_MODULE={
 'customer-lifecycle':'客户管理','finance':'客户管理','approval':'审批管理','file-center':'文件管理',
 'incentive':'四项激励','reminder':'提醒管理','score':'积分管理','task':'待办任务',
 'system-admin':'系统管理','security-auth':'认证与账号','visibility':'权限与范围',
 'invariants':'跨模块/全局','REQUIREMENT-DELTA':'法布施','fabushi-business-completeness':'法布施',
}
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
        if not any(r): continue
        out.append(dict(zip(hdr,r)))
    return out
beh=load_workbook(BEH,data_only=True); full=load_workbook(FULL,data_only=True); atom=load_workbook(ATOM,data_only=True)
scenarios=rows(beh,'场景总表'); roles=rows(beh,'角色差异'); msgs=rows(beh,'消息与通知')
gchain=rows(full,'全局业务链'); ichain=rows(full,'模块间业务链'); achain=rows(full,'模块内业务链')
e_fields=rows(atom,'实体字段'); e_apis=rows(atom,'接口动作'); e_states=rows(atom,'状态机')

def mc(v):
    if v is None: return ''
    s=str(v).replace('|','\\|').replace('\n','<br>').strip()
    return s

def join_feat(v):
    if isinstance(v,list): return ', '.join(str(x) for x in v)
    return str(v or '')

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
feat_mod={k:feat_module(k) for k in feat_by}
module_dec=defaultdict(list)
for d in decs:
    ms={feat_mod.get(f,'跨模块/全局') for f in (d.get('affected') or [])}
    if not ms: ms={'跨模块/全局'}
    for m in ms: module_dec[m].append(d)

def req_table(rs):
    data=[]
    for r in rs:
        fs=req_features(r['id'])
        data.append([r['id'],r.get('heading',''),r.get('kind','functional'),len(fs),', '.join(fs[:4])+(' 等' if len(fs)>4 else ''),r.get('doc_file','')])
    return table(['REQ-ID','章节','类型','关联功能点数','关联功能点（前4）','来源'],data)

L=[]
def add(s=''): L.append(s)

add('# AIGICRM 需求规格书 v1')
add('')
add('> 状态：Draft（静态代码/文档还原；运行态未验）｜ 版本：v1.0 ｜ Owner：dongjun ｜ 日期：2026-11-28')
add('> 模板：K-SHARED-REQ-001 v3（PR/FAQ + SRS + 字段/API/权限/消息/测试/状态机/变更影响）')
add('> 数据源：`docs/REQUIREMENTS.md`、`unified-feature-manifest.md`、`docs/business/*.md`、`REQUIREMENT-DELTA-20261122.md`、行为剧本/原子级探测/差异表。')
add('> 边界：本规格书是静态还原；0 条 ALIGNED；L4 运行态因测试环境不可达 BLOCKED。')
add('')
add('---')
add('')
add('## 0. 文档控制')
add('')
add('| 项 | 内容 |')
add('|---|---|')
for k,v in [('文档名称','AIGICRM 需求规格书'),('版本','v1.0'),('状态','Draft'),('Owner','dongjun'),('评审人','产品/技术/测试/安全'),('生效日期','待评审通过'),('源需求','REQUIREMENTS.md；unified-feature-manifest.md；docs/business/*.md；REQUIREMENT-DELTA-20261122.md'),('变更记录','见第 11 章')]:
    add(f'| {mc(k)} | {mc(v)} |')
add('')
add('### 0.1 来源权威顺序')
add('')
for x in ['用户/产品最新明确裁决（带日期、范围、影响项）','现行需求文档（REQUIREMENTS.md、manifest、docs/business）','旧版本/历史文档','代码注释']:
    add(f'{["1","2","3","4"][len([y for y in L if y.startswith(("1.","2.","3.","4."))])%4] if False else ""}{x}')
# simpler list
L=L[:L.index('### 0.1 来源权威顺序')+2]
for i,x in enumerate(['用户/产品最新明确裁决（带日期、范围、影响项）','现行需求文档（REQUIREMENTS.md、manifest、docs/business）','旧版本/历史文档','代码注释'],1):
    add(f'{i}. {x}')
add('')
add('代码行为是事实，但不是需求。冲突记 `CONFLICT`，不取平均。')
add('')
add('### 0.2 REQ-ID 与状态')
add('')
add('本规格书有两级需求编号，二者都可追溯，不混用：')
add('')
add('- **条款级需求单元**：`REQ-AIGICRM-<文档>-S<序号>`，来自文档章节，共 106 条，落在第 5.0.1 索引；它是“来源条款”，不等于可执行行为。')
add('- **行为级需求**：`REQ-<模块>-<三位序号>`（如 `REQ-CUST-002`），来自 56 个行为场景，与场景 ID `CUST-02` 一一对应，落在第 5.0.2 索引与 5.x 场景块；这是可验收的规格需求。')
add('')
add('优先级 P0/P1/P2（源文档未逐条标注的不臆造）；状态 draft/approved/implemented/verified/deprecated；证据 L1-L4。`implemented` ≠ `verified`。')
add('')
add('---')
add('')
add('## 1. 引言')
add('')
add('### 1.1 目的')
add('')
add('把 AIGICRM 的实际需求整理成可评审、可验收、可追溯的规格书：谁在哪个模块/菜单/页面做什么，系统怎么反应，返回什么/通知谁，不同角色差异，代码怎么实现，怎么验收。')
add('')
add('### 1.2 范围')
add('')
add('PC + 微信小程序共用的后端、账号、权限、数据；只允许 UI 布局差异。覆盖认证、工作台、客户、任务、文件、激励、提醒、审批、公海、统计、积分、系统、法布施、个人中心、权限。')
add('')
add('### 1.3 术语')
add('')
add(table(['术语','定义'],[['Feature Key','统一功能清单的稳定功能标识'],['REQ-ID','本规格书需求编号'],['7 档范围','总部/大区/办事处/部门/本部门及以下/直接下级/个人'],['双门','功能码 + 对象/文件/夹授权'],['L2/L3/L4','静态代码/测试/运行态']]))
add('')
add('---')
add('')
add('## 2. 产品意图（PR/FAQ）')
add('')
add('### 2.1 新闻稿')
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
add('### 2.4 模块目标与指标')
add('')
add(table(['模块','目标','指标','Non-goals'],[[m,g,met,ng] for m,g,met,ng in MODULES]))
add('')
add('---')
add('')
add('## 3. 系统上下文与角色')
add('')
add('### 3.1 系统边界')
add('')
add(table(['在系统内','在系统外'],[['PC Web、小程序、后端 API、MySQL、Redis、文件存储、回收站、审计','生产部署、第三方支付、外部 CRM']]))
add('')
add('### 3.2 角色与默认数据范围')
add('')
add(table(['角色','默认数据范围','客户','审批','文件','激励','公海','系统管理','法布施','备注'],[[r.get('角色',''),r.get('默认数据范围',''),r.get('客户',''),r.get('审批',''),r.get('文件',''),r.get('激励',''),r.get('公海',''),r.get('系统管理',''),r.get('法布施',''),r.get('备注','')] for r in roles]))
add('')
add('### 3.3 权限模型')
add('')
add('功能可见性 = **功能码 + 数据范围 + 对象/行级授权 + 字段级**；后端是最终边界；DENY 优先；多角色默认并集；admin 数据全通但动作仍需码。')
add('')
add('---')
add('')
add('## 4. 业务链')
add('')
add('### 4.1 L0 全局主链')
add('')
add(table(['序号','阶段','类型','业务动作','关键功能点','当前状态/缺口'],[[g.get('序号',''),g.get('阶段',''),g.get('类型',''),g.get('业务动作（步骤）',''),g.get('关键功能点',''),g.get('当前状态/缺口','')] for g in gchain]))
add('')
add('### 4.2 L1 模块间链')
add('')
add(table(['编号','链名','源模块','目标模块','交接点','缺口'],[[i.get('编号',''),i.get('链名',''),i.get('源模块',''),i.get('目标模块',''),i.get('交接点/触发',''),i.get('缺口','')] for i in ichain]))
add('')
add('### 4.3 L2 模块内链')
add('')
add(table(['编号','模块','链名','步骤流','关键功能点','缺口'],[[a.get('编号',''),a.get('模块',''),a.get('链名',''),a.get('步骤化业务流',''),a.get('关键功能点',''),a.get('缺口','')] for a in achain]))
add('')
add('---')
add('')
add('## 5. 功能需求')
add('')
add('### 5.0 需求索引（106 条）')
add('')
add('#### 5.0.1 条款级需求单元（来自文档章节）')
add('')
add(req_table(reqs))
add('')
add('#### 5.0.2 行为级需求（56 条，REQ-<模块>-<序号> ↔ 场景）')
add('')
add('| 行为需求 | 场景 | 模块 | 菜单 | 角色 | 操作 | 前置/权限 | 验收状态 |')
add('|---|---|---|---|---|---|---|---|')
for s in scenarios:
    add(f'| {scen_req(s)} | {mc(s.get("编号",""))} | {mc(s.get("模块",""))} | {mc(s.get("菜单",""))} | {mc(s.get("角色",""))} | {mc(s.get("操作",""))} | {mc(s.get("前置/权限",""))} | 待运行验收 |')
add('')
for idx,(m,goal,metric,ng) in enumerate(MODULES,start=1):
    add(f'### 5.{idx} {m}')
    add('')
    add(f'- 目标：{goal}')
    add(f'- 指标：{metric}')
    add(f'- Non-goals：{ng}')
    add('')
    module_keys=sorted([k for k in feat_by if feat_module(k)==m])
    if module_keys:
        add('#### 功能点（Feature Key）')
        add('')
        add(table(['Feature Key','菜单/动作','页面（PC）','页面（MP）','权限码','数据范围','源状态','锚点数'],
            [[k,feat_by[k].get('operation',''),feat_by[k].get('pc',''),feat_by[k].get('mp',''),feat_by[k].get('permission',''),feat_by[k].get('scope',''),feat_by[k].get('source_status',''),len(feat_by[k].get('anchors') or [])] for k in module_keys]))
        add('')
    rs=module_reqs.get(m,[])
    if rs:
        add('#### 需求索引')
        add('')
        add(req_table(rs))
        add('')
    module_keys={k for k in feat_by if feat_module(k)==m}
    related=[]
    for r in reqs:
        if req_primary(r)==m: continue
        if any(k in module_keys for k in req_features(r['id'])): related.append(r)
    if related:
        add('#### 相关需求（按功能关联，最多 10 条）')
        add('')
        add(req_table(related[:10]))
        add('')
    ss=module_scen.get(m,[])
    if ss:
        add('#### 行为场景')
        add('')
        for s in ss:
            sid=s.get('编号',''); name=s.get('菜单',''); page=s.get('页面','')
            add(f'##### {scen_req(s)} {name}（场景 {sid}）')
            add('')
            add(f'- **需求编号**：{scen_req(s)}；**场景**：{sid}；**优先级**：未标注（源文档未逐条标注，不臆造）；**状态**：draft（静态还原，未运行验收）；**来源**：`AIGICRM-行为剧本-全模块-20261128.xlsx` + 对应 `docs/business/*.md`')
            add(f'- **A 标识**：{mc(m)} / {mc(name)} / {mc(page)} / {sid}')
            add(f'- **B 意图**：{mc(s.get("整体需求",""))}；{mc(s.get("操作",""))}')
            add(f'- **C 角色与权限**：{mc(s.get("角色",""))}；{mc(s.get("前置/权限",""))}')
            add(f'- **D 前置条件**：{mc(s.get("前置/权限",""))}')
            add(f'- **E 触发**：{mc(s.get("操作",""))}')
            add(f'- **F 主流程**：{mc(s.get("系统行为",""))}')
            add(f'- **G 备选/异常**：{mc(s.get("返回结果",""))}；{mc(s.get("差异/缺口",""))}')
            add(f'- **H 后置条件**：见 F 中的状态变化')
            add(f'- **I 数据**：见附录 E / 原子级探测')
            add(f'- **J 接口**：见附录 F / 原子级探测')
            add(f'- **K 消息/通知**：{mc(s.get("消息/通知",""))}')
            add(f'- **L 验收标准**：')
            add(f'  - Given {mc(s.get("前置/权限",""))} When {mc(s.get("操作",""))} Then {mc(s.get("返回结果",""))}')
            add(f'  - Given 无权限/非法输入 When {mc(s.get("操作",""))} Then 403/400/拒绝')
            add(f'  - Given {mc(s.get("差异/缺口",""))} Then 见差异/缺口')
            add(f'- **M 代码锚点**：{mc(s.get("代码实现",""))}')
            add(f'- **N 业务链**：{mc(s.get("业务链",""))}')
            add(f'- **O 角色差异**：{mc(s.get("角色差异",""))}')
            add(f'- **P 差异/缺口**：{mc(s.get("差异/缺口",""))}')
            add('')
    ds=module_dec.get(m,[])
    if ds:
        add('#### 模块差异/裁决')
        add('')
        add(table(['DEC-ID','主题','状态/符合性'],[ [d['id'],d.get('topic',''),(d.get('status','')+('/'+d.get('compliance')) if d.get('compliance') else '')] for d in ds]))
        add('')
add('---')
add('')
add('## 6. 非功能需求')
add('')
add(table(['NFR-ID','类别','需求','验收标准','状态'],[
('NFR-PERF-001','性能','权限变更目标≤1秒，含已打开页面','撤权后1s内按钮/页面更新','BLOCKED'),
('NFR-SEC-001','安全','private仅上传者本人，admin不看他人private','非上传者列表/详情/下载403/404','冲突DEC-020'),
('NFR-SEC-002','安全','文件动作双门：全局码+对象/夹授权','缺任一不放行','部分'),
('NFR-DATA-001','数据','租户fail-closed，无集团=不可见','无集团用户查询恒空','已核'),
('NFR-AUDIT-001','审计','软删/回收站/审计留痕/激励重算不可关闭','删除/恢复有审计和回收站','部分'),
('NFR-COMPAT-001','兼容','PC/MP共用后端/账号/权限/数据，仅布局差异','同账号两端权限一致','部分'),
('NFR-PERF-002','性能','列表/统计/导出口径一致，范围在查询层','同筛选下列表与统计一致','BLOCKED'),
('NFR-MSG-001','消息','审批提交/通过/驳回的通知','审批人/申请人收到通知','GAP')]))
add('')
add('---')
add('')
add('## 7. 数据需求')
add('')
add('关键表：`biz_customer`、`biz_customer_event`、`biz_customer_stage_amount`、`biz_customer_indicator`、`biz_approval`、`biz_approval_node`、`biz_sea_pool`、`biz_file`、`biz_file_grant`、`biz_incentive_record`、`biz_reminder`、`biz_task`、`biz_score_entry`、`sys_user`、`sys_role`、`sys_perm_grant`、`biz_fabushi_book`、`biz_fabushi_post`。')
add('')
add('完整字段见附录 E 与 `AIGICRM-原子级探测-20261128.xlsx` 的“实体字段/数据表列”。')
add('')
add('---')
add('')
add('## 8. 接口与消息')
add('')
add('接口摘要见附录 F；完整 351 端点见原子级探测。消息摘要见附录 H。')
add('')
add('---')
add('')
add('## 9. 验收与追溯')
add('')
add(f'- 需求：条款级 {len(reqs)} 条 + 行为级 {len(scenarios)} 条；REQ↔FEAT 链接：{len(links)} 条；差异/裁决：{len(decs)} 条。')
gapmods=[m for m,_,_,_ in MODULES if not module_reqs.get(m) and module_scen.get(m)]
if gapmods:
    add(f'- 条款覆盖缺口：{"、".join(gapmods)} 无条款级 REQ，仅由行为需求与功能点覆盖 → 需回写需求文档（UNDOCUMENTED 风险）。')
add('- 权限与范围/跨模块/全局为 NFR/约束类编号，不单独挂功能点；其约束通过各模块场景验收。')
add('- ALIGNED：0 条；全部停在 L2 静态代码；L4 运行态因测试环境不可达 BLOCKED。')
add('- 测试矩阵见附录 I；RTM 见附录 E/F/G/J 与需求索引。')
add('')
add('---')
add('')
add('## 10. 裁决与差异（42 条）')
add('')
add(table(['DEC-ID','主题','状态','符合性','影响功能数'],[[d['id'],d.get('topic',''),d.get('status',''),d.get('compliance',''),len(d.get('affected') or [])] for d in decs]))
add('')
add('---')
add('')
add('## 11. 变更记录')
add('')
add(table(['版本','日期','变更','修改人/审批'],[['v1.0','2026-11-28','按 K-SHARED-REQ-001 v3 重写；106 需求索引 + 56 行为场景 + 附录 A–K','Claude/dongjun']]))
add('')
add('---')
add('')
add('## 附录 A：需求质量检查（ISO 29148）')
add('')
for x in ['必要','单一','无歧义','完整','可行','可验证','正确','一致','可理解','有优先级','可追溯','有 Non-goals']:
    add(f'- [ ] {x}')
add('')
add('## 附录 B：验收标准模式')
add('')
add('```text\nGiven <前置条件>\nWhen <动作>\nThen <可观察结果>\n```')
add('')
add('补充：决策表、边界值、状态迁移、权限矩阵、并发/幂等（见模板 K-SHARED-REQ-001 附录 B）。')
add('')
add('## 附录 C：大厂模板对照')
add('')
add(table(['来源','文档','借什么'],[('Amazon','PR/FAQ','客户价值/新闻稿/FAQ'),('Google','Design Doc','Goals/Non-goals/Alternatives'),('Atlassian','PRD','Success metrics/User stories/Launch'),('Microsoft','Functional Spec + Threat Model','场景/安全/验收'),('Basecamp','Shape Up','Appetite/No-gos/Rabbit holes'),('Stripe','RFC','接口契约/错误码/兼容'),('ISO 29148','SRS','REQ-ID/可验证/追溯')]))
add('')
add('## 附录 D：填写检查清单')
add('')
for x in ['PR/FAQ 与 Goals/Non-goals','角色/权限/数据范围','L0/L1/L2 业务链','每条 REQ A–S','非功能/数据/接口/UX','验收/RTM/证据','裁决/变更记录']:
    add(f'- [ ] {x}')
add('')
add('## 附录 E：字段级规格（关键表，节选）')
add('')
key_tables={'biz_customer','biz_customer_event','biz_customer_stage_amount','biz_customer_indicator','biz_approval','biz_approval_node','biz_sea_pool','biz_file','biz_file_grant','biz_incentive_record','biz_reminder','biz_task','biz_score_entry','sys_user','sys_role','biz_fabushi_book','biz_fabushi_post'}
sel=[f for f in e_fields if f.get('表','') in key_tables]
add(table(['表','列','Java类型','注解','注释','Feature Key'],[[f.get('表',''),f.get('列',''),f.get('Java类型',''),f.get('注解',''),f.get('注释',''),join_feat(f.get('Feature Key'))] for f in sel[:120]]))
add('')
add('> 节选 120 行；完整 783 实体字段 / 1081 表列见 `AIGICRM-原子级探测-20261128.xlsx`。')
add('')
add('## 附录 F：API 契约（关键端点，节选）')
add('')
keys=['/api/customer/add','/api/customer/list','/api/customer/','/api/approval/submit','/api/approval/list','/api/approval/statistics','/approve','/reject','/api/file/upload','/api/file/list','/api/file/download','/api/incentive/records','/api/sea/','/api/system/role','/api/system/user','/api/fabushi/posts']
sel=[a for a in e_apis if any(k in str(a.get('路径','')) for k in keys)]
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
}
def perm_of(a):
    return PERM_OVERRIDE.get((a.get('HTTP',''),a.get('路径','')), a.get('权限码',''))
add(table(['HTTP','路径','权限码','控制器','Service调用','Feature Key','来源'],[[a.get('HTTP',''),a.get('路径',''),perm_of(a),a.get('控制器',''),a.get('Service调用',''),a.get('Feature Key',''),a.get('来源','')] for a in sel[:50]]))
add('')
add('> 权限码：关键端点已人工校正；未列入覆盖表的端点仍为自动匹配，需按控制器注解复核。')
add('')
add('> 节选 50 条；完整 351 接口见原子级探测“接口动作”。')
add('')
add('## 附录 G：权限矩阵')
add('')
add(table(['角色','默认数据范围','客户','审批','文件','激励','公海','系统管理','法布施','备注'],[[r.get('角色',''),r.get('默认数据范围',''),r.get('客户',''),r.get('审批',''),r.get('文件',''),r.get('激励',''),r.get('公海',''),r.get('系统管理',''),r.get('法布施',''),r.get('备注','')] for r in roles]))
add('')
add('## 附录 H：消息目录')
add('')
add(table(['触发','接收人','通道','消息/结果','代码/证据','状态'],[[m.get('触发',''),m.get('接收人',''),m.get('通道',''),m.get('消息/结果',''),m.get('代码/证据',''),m.get('状态','')] for m in msgs]))
add('')
add('> 完整消息目录见《需求登记册-AIGICRM-v1.xlsx》「消息目录」：11 条业务消息 + 563 条校验提示，共 574 行。')
add('')
add('## 附录 I：测试矩阵（56 场景）')
add('')
tdata=[]
for s in scenarios:
    gap=str(s.get('差异/缺口',''))
    status='GAP' if ('GAP' in gap or '缺失' in gap) else ('待补运行态' if ('BLOCKED' in gap or '运行态' in gap) else '静态已核')
    tdata.append([scen_req(s),s.get('模块',''),s.get('菜单',''),s.get('返回结果',''),status])
add(table(['测试ID','模块','场景','期望/证据','状态'],tdata))
add('')
add('> 完整测试矩阵见登记册「测试矩阵」：56 场景 + 42 裁决验证 + 8 NFR = 106 条；证据等级 L2 静态 / L3 测试 / L4 运行态。')
add('')
add('')
add('## 附录 J：状态机（25 条）')
add('')
add(table(['实体','字段','from','to','触发','守卫','副作用','代码锚点'],[[s.get('实体',''),s.get('字段',''),s.get('from',''),s.get('to',''),s.get('触发动作',''),s.get('守卫/条件',''),s.get('副作用',''),s.get('代码锚点','')] for s in e_states]))
add('')
add('## 附录 K：变更影响（关键裁决）')
add('')
key_dec={'DEC-AIGICRM-020','DEC-AIGICRM-024','DEC-AIGICRM-030','DEC-AIGICRM-036','DEC-AIGICRM-042','DEC-AIGICRM-013','DEC-AIGICRM-015','DEC-AIGICRM-023','DEC-AIGICRM-025','DEC-AIGICRM-039'}
sel=[d for d in decs if d['id'] in key_dec]
# 差异总表兜底：decisions.yaml 无 recommendation 的，用差异表的“建议/下一步”
DIFFX=PROJ/'04-核心资产/alignment/AIGICRM-差异总表-20261128.xlsx'
dj={}
if DIFFX.exists():
    dwb=load_workbook(DIFFX,data_only=True); dws=dwb['差异总表']
    dh=[c.value for c in dws[2]]
    for row in dws.iter_rows(min_row=3,values_only=True):
        rec=dict(zip(dh,row))
        if rec.get('编号'): dj[str(rec['编号'])]=rec
def dec_next(d):
    return d.get('recommendation') or (dj.get(d['id'],{}) or {}).get('建议/下一步') or ''
add(table(['DEC','主题','影响功能','风险/下一步','状态'],[[d['id'],d.get('topic',''),', '.join((d.get('affected') or [])[:6]),dec_next(d),d.get('status','')] for d in sel]))
add('')
add('---')
add('')
add('> 本规格书为静态还原，不是发布结论；按钮/文案/消息/运行态需真机与测试环境复核。')
OUT.write_text('\n'.join(L)+'\n',encoding='utf-8')
print('wrote',OUT,'lines',len(L))
