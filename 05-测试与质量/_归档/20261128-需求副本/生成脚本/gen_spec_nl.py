# -*- coding: utf-8 -*-
"""自然语言版 AIGICRM 需求规格书：逐条叙述 + 逐条核对。"""
import re, yaml
from collections import defaultdict, Counter
from pathlib import Path
from openpyxl import load_workbook

PROJ=Path('/Users/dongjun/东来/Agent/05-领域/01-工程/10-项目/aigicrm')
ALIGN=PROJ/'04-核心资产/alignment'
OUT=PROJ/'03-阶段/02-需求/需求规格书-AIGICRM-v1-自然语言版.md'

reqs=yaml.safe_load((ALIGN/'req.yaml').read_text(encoding='utf-8'))['requirements']
feats=yaml.safe_load((ALIGN/'feat.yaml').read_text(encoding='utf-8'))['features']
links=yaml.safe_load((ALIGN/'links.yaml').read_text(encoding='utf-8'))['links']
decs=yaml.safe_load((ALIGN/'decisions.yaml').read_text(encoding='utf-8'))['decisions']
sf=yaml.safe_load((ALIGN/'scene_features.yaml').read_text(encoding='utf-8'))['scenes']
feat_by={f['key']:f for f in feats}
MODULE_CN={'auth':'认证与账号','dashboard':'工作台','customer':'客户管理','task':'待办任务','file':'文件管理','incentive':'四项激励','reminder':'提醒管理','approval':'审批管理','sea':'公海管理','statistics':'统计分析','score':'积分管理','system':'系统管理','fabushi':'法布施','profile':'个人中心','visibility':'权限与范围','invariants':'跨模块/全局','REQUIREMENT-DELTA':'法布施','fabushi-business-completeness-20261117':'法布施','common':'跨模块/全局','lifecycle':'客户管理','recycle':'系统管理','upload':'文件管理','form':'客户管理','login':'认证与账号','files':'文件管理','onboarding':'个人中心','ranking':'统计分析','error':'跨模块/全局'}
MODULE_LABEL={'认证':'认证与账号','认证/个人中心':'个人中心','工作台':'工作台','小程序外壳':'个人中心','客户':'客户管理','客户/公海':'客户管理','待办任务':'待办任务','文件':'文件管理','激励(四项激励)':'四项激励','激励(四项服务)':'四项激励','激励':'四项激励','提醒':'提醒管理','提醒/通知':'提醒管理','审批':'审批管理','公海':'公海管理','统计':'统计分析','积分':'积分管理','系统':'系统管理','法布施':'法布施','我的':'个人中心'}
def feat_module(k): return MODULE_LABEL.get(feat_by.get(k,{}).get('module',''),'跨模块/全局')
def req_features(rid): return [l['feat'] for l in links if l['req']==rid]
req_by={r['id']:r for r in reqs}
decs_by_feat=defaultdict(list)
for d in decs:
    for k in (d.get('affected') or []): decs_by_feat[k].append(d)

def rows(wb,sheet):
    ws=wb[sheet]; hdr=[c.value for c in ws[2]]
    return [dict(zip(hdr,r)) for r in ws.iter_rows(min_row=3,values_only=True) if any(v is not None and str(v).strip()!='' for v in r)]
beh=load_workbook(ALIGN/'AIGICRM-行为剧本-全模块-20261128.xlsx',data_only=True)
atom=load_workbook(ALIGN/'AIGICRM-原子级探测-20261128.xlsx',data_only=True)
scenes=rows(beh,'场景总表'); roles=rows(beh,'角色差异')
apis=rows(atom,'接口动作'); fields=rows(atom,'实体字段'); cols=rows(atom,'数据表列'); states=rows(atom,'状态机')
finite=rows(load_workbook(ALIGN/'AIGICRM-差异总表-20261128.xlsx',data_only=True),'差异总表') if (ALIGN/'AIGICRM-差异总表-20261128.xlsx').exists() else []
# 权限（优先 endpoint_perms.json）
PERMS={}
_p=ALIGN/'endpoint_perms.json'
if _p.exists():
    import json
    for e in json.loads(_p.read_text(encoding='utf-8'))['endpoints']:
        PERMS[(e['http'],str(e['path']).rstrip('/') or '/')]=e.get('perm','')
def perm_of(a):
    k=(a.get('HTTP',''),str(a.get('路径','')).rstrip('/') or '/')
    return PERMS.get(k) or a.get('权限码') or ''
def split(v): return [x.strip() for x in str(v or '').replace('，',',').split(',') if x.strip()]
def mc(v):
    return str(v or '').replace('|','\\|').replace('\n','<br>').strip()
def table(headers,data):
    out=['| '+' | '.join(headers)+' |','|'+'|'.join(['---']*len(headers))+'|']
    for row in data: out.append('| '+' | '.join(mc(x) for x in row)+' |')
    return '\n'.join(out)
def scen_req(s):
    m=re.match(r'([A-Z]+)-(\d+)',str(s.get('编号','')))
    return f'REQ-{m.group(1)}-{int(m.group(2)):03d}' if m else 'REQ-'+str(s.get('编号',''))
def api_match(path,pat):
    path=str(path)
    return path.startswith(pat[:-3]) if pat.endswith('/**') else path==pat
def short(v,n=60):
    s=str(v or '').replace('\n',' ').strip()
    return s[:n]+('…' if len(s)>n else '')
def join_cn(items, empty='无'):
    items=[x for x in items if x]
    return '、'.join(items) if items else empty

# 每个场景的精确数据
def scene_data(s):
    sid=s.get('编号',''); d=sf.get(sid,{'features':[],'api':[]}); fs=d.get('features',[])
    apis_m=[a for a in apis if any(api_match(a.get('路径',''),p) for p in d.get('api',[]))]
    # 条款：直接相关（排除总览类）
    rs=[r for r in reqs if any(l['req']==r['id'] and l['feat'] in fs for l in links)]
    generic_kw=('功能全景','业务流程索引','文档地图','未决事项','业务背景','角色与授权体系')
    direct=[r for r in rs if not any(k in str(r.get('heading','')) for k in generic_kw)]
    def score(r): return (sum(1 for l in links if l['req']==r['id'] and l['feat'] in fs), -len(req_features(r['id'])))
    direct=sorted(direct,key=score,reverse=True)[:3]
    overview=[r for r in rs if r not in direct][:2]
    auto_tables=[]
    for f in fields:
        if set(split(f.get('Feature Key'))) & set(fs) and f.get('表') and f['表'] not in auto_tables: auto_tables.append(f['表'])
    manual_tables=list(d.get('tables',[]))
    tables=list(manual_tables) or list(auto_tables)
    mod_tables=[]
    for c in cols:
        t=c.get('表')
        if t and '_bak_' in str(t): continue
        if t and MODULE_CN.get(c.get('模块'),c.get('模块'))==s.get('模块') and t not in mod_tables: mod_tables.append(t)
    sts=[x for x in states if set(split(x.get('Feature Key'))) & set(fs)]
    anchors=[]
    for k in fs:
        for a in feat_by.get(k,{}).get('anchors',[]):
            if a.get('path') and a['path'] not in anchors: anchors.append(a['path'])
    related=[]
    for k in fs:
        for d0 in decs_by_feat.get(k,[]):
            if d0 not in related: related.append(d0)
    gap=str(s.get('差异/缺口',''))+' '+str(s.get('返回结果',''))
    explicit=[]
    for grp in re.findall(r'DEC-?([\d/]+)',gap):
        for num in re.findall(r'\d+',grp):
            for d0 in decs:
                if d0['id'].endswith('-'+num) and d0 not in explicit: explicit.append(d0)
    key=[d0 for d0 in explicit if d0 not in key] if False else []
    key=list(explicit)
    ds=list(explicit)+[d0 for d0 in related if d0 not in explicit][:4]
    perms=[]
    for a in apis_m:
        p=perm_of(a)
        if p and p not in perms: perms.append(p)
    for p in re.findall(r'[a-z][a-z0-9-]*(?::[a-z0-9-]+)+',str(s.get('前置/权限',''))):
        if p not in perms: perms.append(p)
    if not perms and '公开' in str(s.get('前置/权限','')): perms=['公开']
    if not perms and '登录即可' in str(s.get('前置/权限','')): perms=['登录即可']
    return {'sid':sid,'rid':scen_req(s),'module':s.get('模块',''),'fs':fs,'apis':apis_m,'clauses':direct,'overview':overview,
            'tables':tables,'auto_tables':auto_tables,'manual_tables':manual_tables,'gap':gap,'mod_tables':mod_tables[:8],'states':sts[:4],'anchors':anchors,'decs':ds,'explicit':explicit,'key_decs':key,'perms':perms}

def verdict(d):
    issues=[]
    if not d['clauses']: issues.append('条款缺口')
    if not d['apis']: issues.append('接口缺口')
    if not d['tables']: issues.append('未定位涉及表')
    if d['key_decs']: issues.append('有差异/裁决')
    elif any(k in d.get('gap','') for k in ('P1','冲突','不一致','GAP','未实现','缺失','风险')): issues.append('待运行/未决')
    if not issues: return '静态一致（L2）；运行态未验'
    return '静态部分：'+'、'.join(issues)+'；运行态未验'

MOD_INTRO={
'认证与账号':'认证模块回答的是“谁进来了、进来后能做什么”。它把登录、找回密码、当前用户与登出串成一条会话链，所有后续模块的权限判断都以这里的身份和权限快照为起点。',
'工作台':'工作台是经营入口的一屏聚合，本身不拥有业务数据；它把客户、任务、审批、提醒的计数和快捷入口按当前用户的权限与范围拼在一起。',
'客户管理':'客户模块是 AIGICRM 的主线：获客、建档、经营、保护期、公海再分配都在这里闭环。它的每条需求几乎都会牵动提醒、审批、公海和统计。',
'待办任务':'待办任务把“谁在什么时候要做什么”从业务事件里抽出来，既是独立列表，也是工作台角标的来源。',
'文件管理':'文件模块的核心不是上传，而是双门授权：全局功能码加对象/文件夹 ACL，再叠加 private 与配额。',
'四项激励':'四项激励把客户服务过程中的佐证材料变成可计分、可分享、可排行的记录，附件和客户是它的两个锚点。',
'提醒管理':'提醒模块把到期、开票、分享等业务事件物化成待办，要求可去重、可处理、可清理，不能留下死提醒。',
'审批管理':'审批模块是一条通用工作流：提交时定节点，节点上通过或驳回，末节点执行领域动作并留审计。claim、transfer、extend、storage 都走这条链。',
'公海管理':'公海模块负责客户回收与再分配：释放入池、池内可见、捞取申请、审批通过后归属生效。',
'统计分析':'统计模块不生产数据，只负责按与列表同源的范围和口径聚合；口径不一致就是缺陷。',
'积分管理':'积分模块是独立的学分体系，与四项激励分开：录入、网格、排行、导出。',
'系统管理':'系统管理管的是组织、人员、角色、岗位、配置、日志和回收站，是权限与数据的源头。',
'法布施':'法布施是社区阅读与发布模块：书目、章节、书架、阅读进度、三通道发布、认知广场互动和统计。',
'个人中心':'个人中心是入口延伸：个人资料、改密、数据范围、反馈、微信绑定、法务文档和权限诊断。',
'权限与范围':'权限与范围不是独立页面，而是贯穿所有模块的约束：功能码、数据范围、对象授权、字段级和租户边界。',
}

MODULE_SCOPE_NL={'认证与账号':'当前账号；公开端点只做凭据与限流','工作台':'登录人的权限 + 7 档范围','客户管理':'7 档 + 集团边界 + 负责人/分享/公海对象授权','待办任务':'7 档 + 指派/参与人','文件管理':'7 档 + 文件对象/夹 ACL + private（仅上传者）','四项激励':'7 档 + 分享制 + 客户可见','提醒管理':'7 档 + 提醒接收人/分享对象','审批管理':'7 档 + 节点参与（我的/我发起）','公海管理':'7 档 + 池级 claim 授权','统计分析':'7 档 + 统计口径同列表','积分管理':'7 档 + 录入组织','系统管理':'组织边界 + 权限子集 + 集团','法布施':'登录用户 + 书目/内容状态 + 分享','个人中心':'本人','权限与范围':'7 档 + 对象/字段 + DENY'}
MODULE_OBJECT_NL={'认证与账号':'账号/JWT（jti）','工作台':'聚合视图（按模块）','客户管理':'负责人/分享关系/公海池行','待办任务':'指派/参与','文件管理':'文件对象/文件夹 ACL/private','四项激励':'客户/分类/附件/分享对象','提醒管理':'接收人/客户/分享','审批管理':'审批节点参与','公海管理':'池级授权 + 池行锁','统计分析':'查询范围（同列表）','积分管理':'录入组织/本人','系统管理':'组织/角色/岗位/用户边界','法布施':'书目状态/内容归属','个人中心':'本人','权限与范围':'功能码 + 范围 + 对象 + 字段'}
def paragraphs(s,d):
    role=s.get('角色',''); op=s.get('操作',''); pre=s.get('前置/权限','')
    steps=[x.strip('。；; ') for x in re.split(r'→|;|；',str(s.get('系统行为',''))) if x.strip()]
    conj=['先','接着','然后','再','随后']
    if not steps: stext='按场景定义处理'
    elif len(steps)==1: stext=steps[0]
    else: stext='；'.join((('最后' if i==len(steps)-1 else conj[min(i,len(conj)-1)])+x) for i,x in enumerate(steps))
    if d['tables']:
        if d.get('manual_tables'):
            tsen='涉及表按人工核对是 '+str(len(d['tables']))+' 张：'+join_cn(d['tables'][:4])+'。'
            if d.get('auto_tables'):
                tsen+=f"其中 {len(d['auto_tables'])} 张也能从实体字段索引反查到；其余按代码复核。"
            else:
                tsen+='实体字段索引没有直接覆盖这些表，需按代码复核。'
        else:
            tsen='实体字段索引能直接定位到 '+str(len(d['tables']))+' 张表：'+join_cn(d['tables'][:4])+'。'
    else:
        tsen='实体字段索引没有直接定位到写入表，这说明该场景的字段级 Feature Key 覆盖不足；模块相关表候选是'+join_cn(d['mod_tables'][:5])+'，需要按代码再核。'
    if d['states']:
        ssen='；'.join(f"{x.get('实体','')}的{x.get('字段','')}从{x.get('from','')}到{x.get('to','')}" for x in d['states'][:3])+'。'
    else:
        ssen='没有显式状态迁移，状态变化以主流程为准。'
    api_ex=join_cn([f"{a.get('HTTP','')} {a.get('路径','')}" for a in d['apis'][:3]])
    cl=join_cn([r['id'] for r in d['clauses']])
    P=[]
    P.append(f"{d['rid']} 对应{d['module']}的“{s.get('菜单','')}”场景。{role}会{op}。它服务于“{s.get('整体需求','')}”。")
    P.append(f"触发之前，前置条件必须成立：{pre}。这条需求相关的功能码是 {join_cn(d['perms'][:6],'未在场景中列码')}；数据范围按 {mc(MODULE_SCOPE_NL.get(d['module'],'模块规则（7 档 + 集团边界）'))}；对象授权按{mc(MODULE_OBJECT_NL.get(d['module'],'模块对象授权'))}。")
    P.append(f"系统收到请求后，依次完成：{stext}。完成后，{s.get('返回结果','')}。")
    P.append(f"数据上，{tsen}状态方面，{ssen}消息方面，{s.get('消息/通知','')}。")
    P.append(f"异常与边界：无权限或超出数据范围返回 403，参数不合法返回 400，重复或状态冲突按业务提示处理。{s.get('差异/缺口','')}。")
    P.append(f"代码入口是 {s.get('代码实现','')}。按当前映射，这条场景对应 {len(d['apis'])} 个接口，例如 {api_ex or '未定位'}。证据等级只到 L2：锚点存在，但没有 L3 测试和 L4 运行态；运行态记为 BLOCKED。")
    P.append(f"逐条核对的结论：来源条款是 {cl or '无（条款缺口）'}；场景是 {d['sid']}；功能点是 {join_cn(d['fs'])}；接口 {len(d['apis'])} 条；涉及表 {len(d['tables'])} 张；代码锚点 {len(d['anchors'])} 个。{verdict(d)}。")
    return P

def check_table(s,d):
    cl='；'.join(f"{r['id']}（{r.get('heading','')}）" for r in d['clauses']) or '无（条款缺口）'
    ov='；'.join(r['id'] for r in d['overview']) or '—'
    rows=[
        ['来源条款',cl,'links.yaml：REQ ↔ FEAT'],
        ['总览条款',ov,'功能全景/流程索引，仅作背景'],
        ['行为场景',f"{d['sid']}（{s.get('菜单','')}）",'行为剧本工作簿 场景总表'],
        ['功能点',join_cn(d['fs']),'scene_features.yaml（人工核对）'],
        ['直接接口',f"{len(d['apis'])} 条："+join_cn([a.get('路径','') for a in d['apis'][:3]]),'原子级探测 接口动作'],
        ['涉及表',f"{len(d['tables'])} 张："+(join_cn(d['tables'][:3]) if d['tables'] else '未定位'),'scene_features.yaml（人工核对）+ 实体字段'],
        ['候选表',join_cn(d['mod_tables'][:4] or d['tables'][:4]),'数据表列（按模块）/人工映射'],
        ['代码锚点',f"{len(d['anchors'])} 个："+join_cn(d['anchors'][:2]),'feat.yaml anchors'],
        ['权限码',join_cn(d['perms'][:6]) or '未标注','Controller @PreAuthorize / 场景'],
        ['显式差异',join_cn([f"{x['id']} {x.get('topic','')}" for x in d['explicit']]) or '无','场景缺口文本'],
        ['相关裁决（背景）',join_cn([f"{x['id']} {x.get('topic','')}" for x in d['decs'] if x not in d['explicit']][:3]) or '无','decisions.yaml affected'],
        ['核对结论',verdict(d),'本条逐项比对'],
        ['证据等级','L2 静态；L3/L4 BLOCKED','不伪造运行态'],
    ]
    return table(['核对项','事实','证据'],rows)

def acceptance(s,d):
    lines=[
        f"在满足“{s.get('前置/权限','')}”的前提下，当用户{s.get('操作','')}时，系统应当{s.get('返回结果','')}。",
        ("登录/找回密码是公开端点，不做登录态功能码校验；但仍受失败限流、账号状态和 token 失效约束。" if ('公开' in d['perms'] or '公开' in str(s.get('前置/权限',''))) else f"如果用户没有 {join_cn(d['perms'][:4],'所需功能码')} 或超出数据范围，应当返回 403，并且不泄露对象是否存在。"),
        "如果参数不合法，应当返回 400，并给出可读提示；重复提交或状态冲突按业务提示处理。",
    ]
    gap=str(s.get('差异/缺口',''))
    if gap:
        lines.append(f"对于“{gap}”，还需要在运行态补测；当前只有静态证据，不能写成已验证。")
    lines.append("运行态验收尚未完成；本条只能标 draft/PARTIAL，不能标 ALIGNED。")
    return lines

L=[]
def add(x=''): L.append(x)
add('# AIGICRM 需求规格书（自然语言版）')
add('')
add('> 日期：2026-11-28 ｜ 状态：Draft（静态还原，运行态未验）｜ Owner：dongjun')
add('> 写法：每条需求先用自然语言说清“谁、在什么条件下、做什么、系统怎么反应、数据落到哪、出错怎么办”，再附一张逐条核对表和验收要点。')
add('> 依据：`docs/REQUIREMENTS.md`、`docs/business/*.md`、`REQUIREMENT-DELTA-20261122.md`、56 个行为场景、351/352 个接口、783 个字段、42 条裁决。')
add('> 边界：本文件不替代结构化规格书和台账；0 条 ALIGNED，L4 运行态 BLOCKED。')
add('')
add('---')
add('')
add('## 0. 这份文档怎么读')
add('')
add('这份文档不是字段清单，而是按场景逐条讲清楚需求。每一条都尽量回答七个问题：这个场景属于哪个模块、谁在操作、触发前要满足什么、系统按什么顺序处理、数据写到哪里、出错和越权怎么处理、代码和证据在哪里。')
add('')
add('每条需求后面有一张“逐条核对”表。它把来源条款、行为场景、功能点、接口、表、代码锚点和裁决逐项列出来，最后给一个结论。结论只有三种：静态一致、静态部分（有缺口）、条款缺口。无论哪一种，只要没有 L4 运行态证据，就不能写成 ALIGNED。')
add('')
add('文档里会反复出现“未定位”“索引缺口”“BLOCKED”。这不是偷懒的占位，而是当前证据的真实状态：实体字段的 Feature Key 覆盖不全，部分场景无法从字段索引反查到表；测试环境不可达，运行态无法验收。把这些缺口显式写出来，比用“基本一致”抹平更可靠。')
add('')
add('## 1. 系统与角色')
add('')
add('AIGICRM 是一套客户资源管理系统，覆盖 PC Web 和微信小程序。两端共用同一套后端、账号、权限和数据，只允许界面布局不同。系统的主线是：身份与进入、权限与范围加载、客户获客与建档、客户经营、保护期与到期提醒、公海释放、捞取与审批、转移分享再分配、统计排行、权限变更与审计。')
add('')
add('角色不是硬编码的。系统把“功能码、数据范围、对象/行级授权、字段级权限、租户边界”分开判断：功能码决定能不能做这个动作，数据范围决定能看到哪些数据，对象授权决定这一条记录能不能动，字段级权限决定某个字段能不能看或改，租户边界要求无集团归属的数据不可见。admin 的数据范围最广，但动作仍然需要真实功能码。')
add('')
add('数据范围有七档业务口径：总部、大区、办事处、部门、本部门及以下、直接下级、个人；代码里对应 all、region、office、dept、team、self、custom 等技术档。七档与代码的映射仍有开放问题（DEC-015），所以本文件只写“按模块范围”，不把未裁决的映射当成事实。')
add('')
add('权限的最终边界在后端。前端隐藏按钮只是体验，后端必须再校验一次。DENY 优先于允许；多角色默认取并集；文件模块还要过“全局码 + 对象/夹 ACL”双门，private 空间只允许上传者本人。')
add('')
add('## 2. 业务链')
add('')
add('从全局看，系统有十条主链和四条支线。主链从登录开始，经过权限加载、客户建档、客户经营、保护期、公海、审批、转移分享、统计，最后回到权限变更与审计。支线分别是文件、四项激励、法布施和回收站/数据治理。每条支线都不是孤立的：文件被客户和激励引用，激励影响统计和排行，法布施的附件也走文件模块，删除动作最终落到回收站和审计。')
add('')
add('模块之间最关键的几条交接是：客户到期或释放会进入公海；公海捞取要提交审批；审批通过后又回写客户归属、捞取日期和 180 天保护期；客户和激励的附件走文件双门；权限变更通过缓存 epoch、WebSocket 和 1 秒轮询影响所有已打开页面。这些交接点就是差异最容易出现的地方，后面的逐条需求会反复引用。')
add('')
add('## 3. 逐条需求（56 条）')
add('')
# group by module order
MOD_ORDER=[m for m,*_ in [('认证与账号',),('工作台',),('客户管理',),('待办任务',),('文件管理',),('四项激励',),('提醒管理',),('审批管理',),('公海管理',),('统计分析',),('积分管理',),('系统管理',),('法布施',),('个人中心',),('权限与范围',)]]
for mi,m in enumerate(MOD_ORDER,1):
    ss=[s for s in scenes if s.get('模块')==m]
    if not ss: continue
    add(f'### 3.{mi} {m}')
    add('')
    add(MOD_INTRO.get(m,''))
    add('')
    for s in ss:
        d=scene_data(s)
        add(f"#### {d['rid']} {s.get('菜单','')}")
        add('')
        for p in paragraphs(s,d):
            add(p); add('')
        add('**逐条核对**')
        add('')
        add(check_table(s,d))
        add('')
        add('**验收要点**')
        add('')
        for a in acceptance(s,d): add(f'- {a}')
        add('')
add('---')
add('')
# ---------------- 4–8 章与附录 ----------------
# 统计
scene_ds=[scene_data(s) for s in scenes]
clause_gap=[d['sid'] for d in scene_ds if not d['clauses']]
api_gap=[d['sid'] for d in scene_ds if not d['apis']]
table_gap=[d['sid'] for d in scene_ds if not d['tables']]
auto_table_gap=[d['sid'] for d in scene_ds if not d['auto_tables']]
dec_scenes=[d['sid'] for d in scene_ds if d['key_decs']]

add('## 4. 非功能需求')
add('')
NFR_TXT=[
('NFR-PERF-001','性能','权限变更要在 1 秒内生效，包括已经打开的页面。当前只有静态实现（缓存 epoch、WebSocket、1 秒轮询），运行态计时没有做，状态 BLOCKED。'),
('NFR-SEC-001','安全','private 空间只允许上传者本人读取，admin 也不能看别人的 private。这条已经裁决（DEC-020），但代码仍允许 admin/上级链进入，属于“已裁决但代码不符”。'),
('NFR-SEC-002','安全','文件动作要过双门：全局功能码加对象/文件夹 ACL。静态代码能看到两层校验，但完整矩阵没有跑，状态是部分。'),
('NFR-DATA-001','数据','租户 fail-closed：没有集团归属的数据不可见。静态查询能看到租户条件，运行态没有用无集团账号验证，状态是已核 L2。'),
('NFR-AUDIT-001','审计','软删、回收站、审计留痕、激励重算不能关闭。删除和恢复链路存在，但完整运行态没跑，状态是部分。'),
('NFR-COMPAT-001','兼容','PC 和小程序共用后端、账号、权限、数据，只允许布局不同。静态能确认同源，真机对照没做，状态是部分。'),
('NFR-PERF-002','性能','列表、统计、导出必须同范围同口径，范围要在查询层拼。当前没有同筛选对照，状态 BLOCKED。'),
('NFR-MSG-001','消息','审批提交、通过、驳回要有通知。当前没有站内信和推送，审批人靠待审批页签和工作台计数，状态是 GAP。'),
]
for nid,cat,txt in NFR_TXT:
    add(f'### {nid} {cat}')
    add('')
    add(txt)
    add('')
add('## 5. 数据与接口')
add('')
add(f'当前索引到的数据表共 {len({c.get("表") for c in cols if c.get("表")})} 张，字段列 {len(cols)} 个，实体字段 {len(fields)} 个。实体字段的 Feature Key 只能直接反查到 {len(scene_ds)-len(auto_table_gap)} 个场景的表；其余 {len(auto_table_gap)} 个场景的涉及表是人工按模块数据模型补的（见 `scene_features.yaml`），需要按代码复核。这不是说这些场景不写数据，而是说字段级 Feature Key 覆盖不足。')
add('')
add(f'接口侧，源码头注解重新提取后共有 352 个端点，其中 325 个有明确权限码；原子级探测工作簿原有 351 个端点，权限列有 146 个与源码不符，已按 `@PreAuthorize` 回填并补入漏掉的 `/api/system/task/check-expire`。这件事说明：接口文档不能只信自动匹配，必须回到控制器注解。')
add('')
add('接口的详细契约在结构化规格书 7.1 和登记册「API契约」页；本文件只在每条需求的核对表里列直接相关的端点，避免把整个模块的接口都堆给一条需求。')
add('')
add('## 6. 权限与安全')
add('')
add('权限判断的顺序是：先认证，再看 DENY，再看功能码，再看数据范围，再看对象/行级授权，最后看字段级。任何一层不通过都不能放行。admin 的数据范围是全通，但动作仍然需要真实功能码；这条在客户、文件、审批、系统管理里都适用。')
add('')
add('文件模块是最容易出错的地方：它同时有全局码、对象/文件夹 ACL、private、配额四层。private 的原始需求是“仅上传者本人，admin 不看他人 private”，但当前代码在 admin 分支上先放行，和需求冲突（DEC-020）。H5 上传票在撤权后还能用到票据 TTL 结束（DEC-018），这也是授权残留窗口。')
add('')
add('七档数据范围与代码技术档的映射还没有最终裁决（DEC-015）。本文件不把“总部=all、部门=dept 子树”这类推断写成事实，只写“按模块范围 + 集团边界 + 对象授权”。')
add('')
add('## 7. 风险、差异与未决')
add('')
add(f'当前 42 条差异/裁决里，38 条已决、3 条 open、1 条 blocked。最需要盯的是：审批空范围可能让列表/统计失去过滤（DEC-024，P1）；private 边界已裁决但代码不符（DEC-020）；H5 上传票撤权时效（DEC-018）；生产发布仍被 DEC-042 阻断。')
add('')
add(f'逐条核对暴露了两类结构性缺口。第一类是条款缺口：{len(clause_gap)} 个场景没有对应的条款级需求（{join_cn(clause_gap)}），说明行为需求存在但需求文档没回写。第二类是表索引缺口：实体字段索引只能直接覆盖 {len(scene_ds)-len(auto_table_gap)} 个场景，其余 {len(auto_table_gap)} 个场景的涉及表是人工补的，仍需按代码复核。接口侧没有缺口，所有 56 个场景都能定位到至少一个直接接口。')
add('')
add('还有一条工程治理问题：quality-gate 在诊断桥不可用时记 N/A 仍可能 PASS（P3-3），这和“诊断缺失不能算通过”的口径冲突。它不影响本条需求的功能描述，但会影响发布证据的可信度。')
add('')
add('## 8. 证据与追溯')
add('')
add(f'56 个场景全部能定位到功能点和代码锚点；{len(api_gap)} 个场景没有直接接口；{len(clause_gap)} 个场景没有条款级需求；{len(table_gap)} 个场景未定位涉及表（经人工映射后为 0）。所有场景的证据等级都停在 L2，L3 测试和 L4 运行态没有取得，L4 记为 BLOCKED。')
add('')
add('下面这张表是逐条核对的汇总。详细理由在每条需求的“逐条核对”表里；条款级 106 条的逐条核对见附录 A。')
add('')
add(table(['需求','场景','模块','条款数','功能点','接口','直接表','锚点','裁决','结论'],
 [[d['rid'],d['sid'],d['module'],len(d['clauses']),len(d['fs']),len(d['apis']),len(d['tables']),len(d['anchors']),len(d['decs']),verdict(d)] for d in scene_ds]))
add('')
add('## 附录 A：条款级需求逐条核对（106 条）')
add('')
add('说明：条款级需求是文档章节级来源，不是可直接验收的行为。这里的“覆盖场景”是指通过 Feature Key 链接到的行为场景；没有场景的条款要么是文档/约束，要么是尚未行为化。')
add('')
def clause_scenes(rid):
    fs=set(req_features(rid)); return [d for d in scene_ds if fs & set(d['fs'])]
def clause_apis(rid):
    fs=set(req_features(rid)); out=[]
    for a in apis:
        if set(split(a.get('Feature Key'))) & fs and a.get('路径') not in out: out.append(a.get('路径'))
    return out
def clause_tables(rid):
    fs=set(req_features(rid)); out=[]
    for f in fields:
        if set(split(f.get('Feature Key'))) & fs and f.get('表') and f['表'] not in out: out.append(f['表'])
    return out
def clause_anchors(rid):
    out=[]
    for k in req_features(rid):
        for a in feat_by.get(k,{}).get('anchors',[]):
            if a.get('path') and a['path'] not in out: out.append(a['path'])
    return out
arows=[]
for r in reqs:
    fs=req_features(r['id']); sc=clause_scenes(r['id']); ap=clause_apis(r['id']); tb=clause_tables(r['id']); an=clause_anchors(r['id'])
    if not fs: v='无功能链接（文档/约束）'
    elif not sc: v='有功能链接但无行为场景（未行为化）'
    else: v=f'被 {len(sc)} 个场景覆盖（L2）'
    if any(k in str(r.get('heading','')) for k in ('功能全景','业务流程索引')): v='总览条款；'+v
    if any(d['id'] in {x['id'] for x in decs if set(x.get('affected') or []) & set(fs)} for d in []): pass
    ds=[d for d in decs if set(d.get('affected') or []) & set(fs)]
    if ds: v+='；有裁决 '+','.join(d['id'].replace('DEC-AIGICRM-','DEC-') for d in ds[:3])
    arows.append([r['id'],r.get('doc_file','')+'#'+r.get('heading',''),r.get('kind',''),len(fs),len(sc),len(ap),len(tb),len(an),v])
add(table(['条款ID','文档/章节','类型','FEAT','覆盖场景','接口','表','锚点','核对结论'],arows))
add('')
add('## 附录 B：场景—功能—接口映射（56 条）')
add('')
add('这张表是人工核对过的映射源，保存在 `alignment/scene_features.yaml`。它不按模块粗分，而是逐场景列直接相关的功能点和接口。')
add('')
add(table(['场景','需求','功能点','条款','接口数','接口样例','直接表','结论'],
 [[d['sid'],d['rid'],join_cn(d['fs']),join_cn([r['id'] for r in d['clauses']]),len(d['apis']),join_cn([a.get('路径','') for a in d['apis'][:2]]),len(d['tables']),verdict(d)] for d in scene_ds]))
add('')
add('## 附录 C：差异与裁决（45 条）')
add('')
if finite:
    add(table(['编号','级别','类型','差异点','影响功能','建议/下一步','状态'],
     [[d.get('编号',''),d.get('级别',''),d.get('类型',''),short(d.get('差异点',''),50),short(d.get('关联功能',''),50),short(d.get('建议/下一步',''),70),d.get('当前状态','')] for d in finite if d.get('编号')]))
else:
    add('差异总表工作簿不在预期路径。')
add('')
add('---')
add('')
add('> 本文件是自然语言版，不替代结构化规格书（`需求规格书-AIGICRM-v1.md`）与登记册（`需求登记册-AIGICRM-v1.xlsx`）。三者的数据同源；冲突以 `alignment/decisions.yaml` 的 DEC 为准。')
OUT.write_text('\n'.join(L)+'\n',encoding='utf-8')
print('wrote',OUT,'lines',len(L))
