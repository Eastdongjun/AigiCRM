# -*- coding: utf-8 -*-
"""生成 AIGICRM 需求登记册 v1（20 页签，106 REQ 全量）。只读源数据，输出到 03-阶段/02-需求。"""
import re
from collections import Counter, defaultdict
from pathlib import Path
import yaml
from openpyxl import load_workbook
from openpyxl.styles import Font, PatternFill, Alignment, Border, Side
from openpyxl.utils import get_column_letter

PROJ = Path('/Users/dongjun/东来/Agent/05-领域/01-工程/10-项目/aigicrm')
ALIGN = PROJ / '04-核心资产/alignment'
OUT = PROJ / '03-阶段/02-需求/需求登记册-AIGICRM-v1.xlsx'

reqs = yaml.safe_load((ALIGN/'req.yaml').read_text(encoding='utf-8'))['requirements']
feats = yaml.safe_load((ALIGN/'feat.yaml').read_text(encoding='utf-8'))['features']
links = yaml.safe_load((ALIGN/'links.yaml').read_text(encoding='utf-8'))['links']
decs = yaml.safe_load((ALIGN/'decisions.yaml').read_text(encoding='utf-8'))['decisions']
feat_by = {f['key']: f for f in feats}

MODULE_LABEL = {'认证':'认证与账号','认证/个人中心':'个人中心','工作台':'工作台','小程序外壳':'个人中心',
 '客户':'客户管理','客户/公海':'客户管理','待办任务':'待办任务','文件':'文件管理',
 '激励(四项激励)':'四项激励','激励(四项服务)':'四项激励','激励':'四项激励','提醒':'提醒管理','提醒/通知':'提醒管理',
 '审批':'审批管理','公海':'公海管理','统计':'统计分析','积分':'积分管理','系统':'系统管理','法布施':'法布施','我的':'个人中心'}
MODULE_CN = {'auth':'认证与账号','dashboard':'工作台','customer':'客户管理','task':'待办任务','file':'文件管理',
 'incentive':'四项激励','reminder':'提醒管理','approval':'审批管理','sea':'公海管理','statistics':'统计分析',
 'score':'积分管理','system':'系统管理','fabushi':'法布施','profile':'个人中心','visibility':'权限与范围',
 'invariants':'跨模块/全局','REQUIREMENT-DELTA':'法布施','fabushi-business-completeness-20261117':'法布施'}

def feat_module(k): return MODULE_LABEL.get(feat_by.get(k,{}).get('module',''),'跨模块/全局')
def req_features(rid): return [l['feat'] for l in links if l['req']==rid]

DOC_MODULE = {'customer-lifecycle':'客户管理','finance':'客户管理','approval':'审批管理','file-center':'文件管理',
 'incentive':'四项激励','reminder':'提醒管理','score':'积分管理','task':'待办任务',
 'system-admin':'系统管理','security-auth':'认证与账号','visibility':'权限与范围',
 'invariants':'跨模块/全局','REQUIREMENT-DELTA':'法布施','fabushi-business-completeness':'法布施'}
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

def sheet_rows(wb,name,hdr_row=2):
    ws=wb[name]; hdr=[c.value for c in ws[hdr_row]]
    out=[]
    for row in ws.iter_rows(min_row=hdr_row+1,values_only=True):
        if not any(v is not None and str(v).strip()!='' for v in row): continue
        out.append(dict(zip(hdr,row)))
    return out

atom = load_workbook(ALIGN/'AIGICRM-原子级探测-20261128.xlsx',data_only=True)
beh = load_workbook(ALIGN/'AIGICRM-行为剧本-全模块-20261128.xlsx',data_only=True)
diffwb = load_workbook(ALIGN/'AIGICRM-差异总表-20261128.xlsx',data_only=True)

apis = sheet_rows(atom,'接口动作')
uis = sheet_rows(atom,'界面动作')
fields = sheet_rows(atom,'实体字段')
cols = sheet_rows(atom,'数据表列')
rules = sheet_rows(atom,'规则清单')
msgs_v = sheet_rows(atom,'校验与提示')
states = sheet_rows(atom,'状态机')
scen = sheet_rows(beh,'场景总表')
roles = sheet_rows(beh,'角色差异')
msgs_b = sheet_rows(beh,'消息与通知')
codepaths = sheet_rows(beh,'代码路径')
diffs = sheet_rows(diffwb,'差异总表')

def split_keys(v):
    if v is None: return []
    return [x.strip() for x in str(v).replace('，',',').split(',') if x.strip()]
def scen_req(s):
    sid=str(s.get('编号','')).strip()
    m=re.match(r'([A-Z]+)-(\d+)',sid)
    return f'REQ-{m.group(1)}-{int(m.group(2)):03d}' if m else f'REQ-{sid}'
def split_reqs(v):
    if v is None: return []
    return [x.strip() for x in str(v).replace('，',',').split(',') if x.strip()]

req_feat = {r['id']: req_features(r['id']) for r in reqs}
feat_reqs = defaultdict(list)
for rid, fs in req_feat.items():
    for k in fs: feat_reqs[k].append(rid)

# 索引：接口/界面按 REQ
api_by_req = defaultdict(list)
for a in apis:
    for rid in split_reqs(a.get('关联REQ')):
        api_by_req[rid].append(a)
ui_by_req = defaultdict(list)
for u in uis:
    for rid in split_reqs(u.get('关联REQ')):
        ui_by_req[rid].append(u)
rules_by_req = defaultdict(list)
for r in rules:
    if r.get('REQ'): rules_by_req[str(r['REQ']).strip()].append(r)
# 表：按 feature
tables_by_feat = defaultdict(set)
for f in fields:
    for k in split_keys(f.get('Feature Key')):
        if f.get('表'): tables_by_feat[k].add(f['表'])
# 裁决：按 feature
dec_by_feat = defaultdict(list)
for d in decs:
    for k in (d.get('affected') or []): dec_by_feat[k].append(d)
# 差异表级别
diff_by_id = {str(d.get('编号')): d for d in diffs if d.get('编号')}
LEVEL_RANK = {'P1':1,'P2':2,'P3':3,'P1候选':1}
def dec_level(dec_id):
    d = diff_by_id.get(dec_id) or {}
    return d.get('级别') or ''

# 字段约束 join
constraint_by_col = {}
for c in cols:
    key=(c.get('表'),c.get('列'))
    constraint_by_col[key]=c.get('约束/默认/注释') or ''

# ---------- 样式 ----------
HDR_FILL = PatternFill('solid', fgColor='1F4E79')
HDR_FONT = Font(name='Arial', size=10, bold=True, color='FFFFFF')
TITLE_FONT = Font(name='Arial', size=14, bold=True, color='1F4E79')
SUB_FONT = Font(name='Arial', size=9, color='595959')
BODY_FONT = Font(name='Arial', size=9)
BOLD_FONT = Font(name='Arial', size=9, bold=True)
THIN = Side(style='thin', color='BFBFBF')
BORDER = Border(left=THIN,right=THIN,top=THIN,bottom=THIN)
WRAP = Alignment(wrap_text=True, vertical='top')
CENTER = Alignment(horizontal='center', vertical='center', wrap_text=True)
ALT_FILL = PatternFill('solid', fgColor='F2F7FB')

wb_out = None
def new_wb():
    global wb_out
    from openpyxl import Workbook
    wb_out = Workbook()
    return wb_out

def add_sheet(title, headers, rows, widths, title_text=None, note=None, freeze='A3', autofilter=True):
    ws = wb_out.create_sheet(title)
    if title_text:
        ws.merge_cells(start_row=1,start_column=1,end_row=1,end_column=max(1,len(headers)))
        c=ws.cell(row=1,column=1,value=title_text); c.font=TITLE_FONT
        c.alignment=Alignment(vertical='center')
        ws.row_dimensions[1].height=24
    for j,h in enumerate(headers,1):
        c=ws.cell(row=2,column=j,value=h); c.font=HDR_FONT; c.fill=HDR_FILL
        c.alignment=CENTER; c.border=BORDER
    ws.row_dimensions[2].height=30
    start=3
    if note:
        ws.merge_cells(start_row=start,start_column=1,end_row=start,end_column=max(1,len(headers)))
        c=ws.cell(row=start,column=1,value=note); c.font=SUB_FONT
        c.alignment=Alignment(wrap_text=True, vertical='top')
        ws.row_dimensions[start].height=30
        start+=1
    for i,row in enumerate(rows,start):
        for j,v in enumerate(row,1):
            if isinstance(v,str) and len(v)>32000: v=v[:32000]
            c=ws.cell(row=i,column=j,value=v)
            c.font=BODY_FONT; c.alignment=WRAP; c.border=BORDER
            if i%2==0: c.fill=ALT_FILL
    for j,w in enumerate(widths,1):
        ws.column_dimensions[get_column_letter(j)].width=w
    if autofilter and rows:
        ws.auto_filter.ref=f'A2:{get_column_letter(len(headers))}{start-1+len(rows)}'
    ws.freeze_panes=freeze
    return ws

def sheet_note(headers, text, row):
    # 在指定行写跨列说明
    pass

NS = lambda v: '' if v is None else str(v)

# ---------- 1 封面与修订 ----------
from openpyxl import Workbook
wb_out=Workbook(); wb_out.remove(wb_out.active)
ws=wb_out.create_sheet('封面与修订')
ws.sheet_view.showGridLines=False
ws.column_dimensions['A'].width=22; ws.column_dimensions['B'].width=96
rows=[
 ('文档名称','AIGICRM 需求规格书 / 需求登记册（全量 v1）'),
 ('版本','v1.0（Draft）'),
 ('状态','Draft — 静态代码/文档还原；未运行验收'),
 ('Owner','dongjun'),
 ('日期','2026-11-28'),
 ('模板','K-SHARED-REQ-001 v3（PR/FAQ + SRS + 字段/API/权限/消息/测试/状态机/变更影响）'),
 ('工程落地法','K-ENG-REQ-002'),
 ('配套正文','需求规格书-AIGICRM-v1.md（严格按 K-SHARED-REQ-001 v3：0–13 章 + 附录 A–K；106 条款级 + 56 行为级需求，行为需求按 A–S 18 字段；92 功能点）'),
 ('需求来源','docs/REQUIREMENTS.md、unified-feature-manifest.md、docs/business/*.md、REQUIREMENT-DELTA-20261122.md、fabushi-*.md'),
 ('功能来源','92 个 Feature Key + 代码/路由/页面/权限/测试锚点（feat.yaml）'),
 ('差异来源','AIGICRM_需求规格书与代码逐项对照-20261128.xlsx 42 条差异账 + 3 条 P3 契约发现'),
 ('权威顺序','用户/产品最新裁决 > 现行文档 > 旧文档 > 代码注释；代码是事实但不是需求'),
 ('边界声明','只读审计产物；不含 PII；不修改源码/配置/迁移；不连接生产；L4 不可达记 BLOCKED，不伪造证据'),
]
ws.merge_cells('A1:B1'); c=ws['A1']; c.value='AIGICRM 需求登记册（全量 v1）'; c.font=Font(name='Arial',size=18,bold=True,color='1F4E79')
ws.row_dimensions[1].height=34
r=3
for k,v in rows:
    a=ws.cell(row=r,column=1,value=k); a.font=BOLD_FONT; a.fill=PatternFill('solid',fgColor='D9E2F3'); a.border=BORDER; a.alignment=WRAP
    b=ws.cell(row=r,column=2,value=v); b.font=BODY_FONT; b.border=BORDER; b.alignment=WRAP
    ws.row_dimensions[r].height=max(18, 15*(len(v)//60+1))
    r+=1
r+=1
ws.cell(row=r,column=1,value='统计快照（2026-11-28 生成时）').font=Font(name='Arial',size=11,bold=True,color='1F4E79'); r+=1
stats=[('REQ（条款级）',len(reqs)),('REQ（行为级）',len(scen)),('FEAT',len(feats)),('LINK',len(links)),('DEC',len(decs)),
       ('行为场景',len(scen)),('接口',len(apis)),('界面动作',len(uis)),('实体字段',len(fields)),
       ('数据表列',len(cols)),('规则',len(rules)),('校验提示',len(msgs_v)),('状态迁移',len(states)),
       ('ALIGNED','0（全部 L2 静态，L4 BLOCKED）')]
a=ws.cell(row=r,column=1,value='指标'); a.font=HDR_FONT; a.fill=HDR_FILL; a.border=BORDER
b=ws.cell(row=r,column=2,value='值'); b.font=HDR_FONT; b.fill=HDR_FILL; b.border=BORDER
r+=1
for k,v in stats:
    a=ws.cell(row=r,column=1,value=k); a.font=BOLD_FONT; a.border=BORDER; a.alignment=WRAP
    b=ws.cell(row=r,column=2,value=v); b.font=BODY_FONT; b.border=BORDER; b.alignment=WRAP
    r+=1
r+=1
ws.cell(row=r,column=1,value='版本记录').font=Font(name='Arial',size=11,bold=True,color='1F4E79'); r+=1
for h,col in [('版本',1),('日期',2)]:
    c=ws.cell(row=r,column=col,value=h); c.font=HDR_FONT; c.fill=HDR_FILL; c.border=BORDER
r+=1
for vv,dd in [('v1.0','2026-11-28')]:
    ws.cell(row=r,column=1,value=vv).font=BODY_FONT
    ws.cell(row=r,column=2,value=dd).font=BODY_FONT
    for col in (1,2): ws.cell(row=r,column=col).border=BORDER
    r+=1
ws.cell(row=r+1,column=1,value='变更说明').font=BOLD_FONT
ws.cell(row=r+1,column=2,value='按 K-SHARED-REQ-001 v3 全量重写：106 条款级需求 + 56 行为级需求 + 92 功能点 + 42 裁决全量入册；22 页签与正文附录 A–K 对应。').font=BODY_FONT

# ---------- 2 产品意图 ----------
intent_rows=[
 ('新闻稿','AIGICRM 让客户资源真正归公司，而不是归个人。销售、总监、行政和管理员在同一套账号、权限和数据范围下协作；客户从获客、经营、保护期到公海再分配全程留痕；审批、文件、激励、法布施在同一权限边界内运行；权限变更 1 秒内生效。'),
 ('客户引用','“以前客户在谁手里、保护期到没到、转移有没有审批，要靠人问；现在打开工作台和审批列表就能看到，权限改了也马上生效。” —— 销售总监（示例）'),
 ('FAQ-为什么现在做','客户资源个人化、权限配置不生效、审批/文件/激励跨模块口径不一致，已影响交付与审计'),
 ('FAQ-谁受益','销售员少手工；总监看下级/审批；行政管用户/组织；管理员管权限/审计；客户服务连续性'),
 ('FAQ-成功指标','权限变更≤1秒；转移/捞取审批覆盖率100%；列表/统计/导出范围一致率100%'),
 ('FAQ-不做什么','外部 CRM 集成、微信订阅真推送、未裁决的新范围、生产部署自动化'),
 ('FAQ-最大风险','权限空范围 fail-open、private 边界、H5 票撤权、审批空范围、文档陈旧'),
 ('FAQ-依赖','测试环境/测试账号、Sonar 认证、真机、生产发布授权'),
 ('Goals','客户资源公司化；权限在线生效；审批闭环；文件双门；激励分享制；统计口径一致；法布施社区'),
 ('Non-goals','外部 CRM/ERP 集成；微信订阅真推送；跨集团常规业务；未裁决的新数据范围；生产自动化'),
 ('Success metrics','权限变更≤1s；审批覆盖率100%；列表/统计/导出范围一致率100%；P1 差异清零；0 条未登记影子功能'),
]
ws=add_sheet('产品意图',['项','内容'],intent_rows,[22,120],'0. 产品意图（PR/FAQ + Goals/Non-goals + Success metrics）',freeze='A3',autofilter=False)
r=ws.max_row+2
ws.cell(row=r,column=1,value='模块目标与指标').font=Font(name='Arial',size=11,bold=True,color='1F4E79'); r+=1
for j,h in enumerate(['模块','目标','指标','Non-goals'],1):
    c=ws.cell(row=r,column=j,value=h); c.font=HDR_FONT; c.fill=HDR_FILL; c.border=BORDER; c.alignment=CENTER
r+=1
MODGOAL=[('认证与账号','同一账号/权限，PC/MP 一致','登录成功率/失败限流','不做 SSO/微信 OAuth'),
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
('跨模块/全局','跨模块不变量/主链','P1 清零/追溯完整','不做未登记影子功能')]
for m,g,k,n in MODGOAL:
    for j,v in enumerate([m,g,k,n],1):
        c=ws.cell(row=r,column=j,value=v); c.font=BODY_FONT; c.border=BORDER; c.alignment=WRAP
    r+=1
ws.column_dimensions['C'].width=40; ws.column_dimensions['D'].width=40

# ---------- 3 填表说明 ----------
notes=[
 ('REQ-ID','REQ-<模块>-<序号>；本册沿用文档章节级 ID（REQ-AIGICRM-<doc>-S<n>），与对齐台账 req.yaml 一致；一旦分配不改，废弃保留'),
 ('需求来源','必须写文档 + 章节 + 日期；用户裁决优先于文档；代码只作事实，不作需求'),
 ('状态','draft → approved → implemented → verified → deprecated；只有 L4 运行态证据才能写 verified'),
 ('覆盖状态','ALIGNED / STALE / PARTIAL / UNIMPLEMENTED / UNDOCUMENTED / BROKEN / CONFLICT / DECISION_PENDING / RETIRED / BLOCKED；本册全部 PARTIAL（仅 L2）'),
 ('证据等级','L1 声明 / L2 静态代码 / L3 测试 / L4 运行态；L4 未取得前不得写 ALIGNED'),
 ('优先级','源文档未逐条标注优先级，本册不臆造；以“关联裁决最高级别”反映风险，P0/P1 只在裁决页与风险页出现'),
 ('权限写法','功能码 + 数据范围（7 档 / 技术档）+ 对象/行级授权 + 字段级；后端为最终边界'),
 ('数据范围','总部/大区/办事处/部门/本部门及以下/直接下级/个人 ↔ all/region/office/dept/team/self/custom；映射待 DEC-015 裁决'),
 ('异常路径','每条需求至少写 400/403/409/超时/并发中的相关项；happy path 不算完整'),
 ('验收写法','Given/When/Then；场景级 + 规则级双层；规则级来自 472 条规则清单，逐条可勾'),
 ('追溯链','REQ ↔ Feature Key ↔ 接口 ↔ 表/字段 ↔ 代码锚点 ↔ 测试/证据；断链必须显式写“无”'),
 ('冲突处理','文档冲突/陈旧/待裁决 → 记 DEC，不取平均、不在正文抹平'),
 ('本册与正文','正文 需求规格书-AIGICRM-v1.md 是叙述版；本册是可筛选、可统计的全量数据版；两处同源'),
 ('禁止项','不把“清单已实现”当证据；不把 PARTIAL 写 ALIGNED；不复制 PII；不修改源码'),
]
add_sheet('填表说明',['项','规则'],notes,[16,130],'填表说明：ID、状态、证据等级、权限/范围写法',freeze='A3',autofilter=False)

# ---------- 4 角色与范围 ----------
roles_hdr=['角色','默认数据范围','客户','审批','文件','激励','公海','系统管理','法布施','备注']
role_rows=[[NS(x.get(h)) for h in roles_hdr] for x in roles]
add_sheet('角色与范围',roles_hdr,role_rows,[16,20,26,26,22,22,20,20,16,26],
 '角色与默认数据范围（实际以功能码 + 对象授权配置为准；admin 数据全通但动作仍需码）')

# ---------- 5 需求登记册 ----------
def summarize(t, n=260):
    s=re.sub(r'\s+',' ',str(t or '')).strip()
    return s[:n]+('…' if len(s)>n else '')
req_rows=[]
for r in reqs:
    fs=req_feat[r['id']]
    ds=[]; lv=''
    for k in fs:
        for d in dec_by_feat.get(k,[]):
            if d['id'] not in [x['id'] for x in ds]: ds.append(d)
    levels=[dec_level(d['id']) for d in ds if dec_level(d['id'])]
    if levels:
        lv=sorted(levels,key=lambda x: LEVEL_RANK.get(x,9))[0]
    anchors=[]
    for k in fs[:3]:
        for a in feat_by.get(k,{}).get('anchors',[])[:1]:
            if a.get('path'): anchors.append(a['path'])
    status='PARTIAL（L2 静态）' if fs else '未链接（待补）'
    if r.get('kind')=='non-functional': status='NFR/约束（'+('L2' if fs else '文档级')+'）'
    req_rows.append([r['id'],req_primary(r),r.get('heading',''),r.get('kind',''),r.get('doc_file',''),
        summarize(r.get('text')),len(fs),', '.join(fs) if fs else '',fs[0] if fs else '',
        status,'L2' if fs else '—',len(anchors),len(ds),lv,'未标注'])
add_sheet('需求登记册',['REQ-ID','模块','章节','类型','来源文档','需求摘要','关联功能数','关联功能点','主Feature','覆盖状态','证据等级','锚点数（首3功能）','关联裁决数','最高裁决级别/标注','优先级'],
 req_rows,[34,14,34,12,26,60,8,40,20,16,8,10,8,12,8],
 '需求登记册（106 条条款级需求，全量）：一行一条文档章节级需求；关联功能/裁决由 367 条链接与 42 条裁决计算；优先级源文档未逐条标注，不臆造')

# ---------- 5b 行为需求 ----------
beh_rows=[]
for s in scen:
    gap=NS(s.get('差异/缺口'))
    status='GAP' if ('GAP' in gap or '缺失' in gap) else ('运行态 BLOCKED' if ('BLOCKED' in gap or '运行态' in gap) else '待运行验收')
    beh_rows.append([scen_req(s),NS(s.get('编号')),NS(s.get('模块')),NS(s.get('菜单')),NS(s.get('页面')),
        NS(s.get('角色')),NS(s.get('操作')),NS(s.get('前置/权限')),NS(s.get('系统行为')),NS(s.get('返回结果')),
        NS(s.get('消息/通知')),NS(s.get('角色差异')),NS(s.get('代码实现')),NS(s.get('业务链')),gap,'draft（L2 静态）',status])
add_sheet('行为需求（56）',['需求编号','场景ID','模块','菜单','页面','角色','操作','前置/权限','系统行为','返回结果','消息/通知','角色差异','代码实现','业务链','差异/缺口','状态','验收状态'],
 beh_rows,[14,12,14,18,26,16,40,40,50,50,36,36,40,30,36,16,16],
 '行为级需求（56 条）：REQ-<模块>-<序号> 与场景 ID 一一对应；是可直接验收的规格需求，条款级 REQ 是它的来源')

# ---------- 5c 功能点清单 ----------
def feat_pages(f):
    return NS(f.get('pc')),NS(f.get('mp'))
feat_rows=[]
for f in feats:
    k=f['key']; rids=feat_reqs.get(k,[])
    pc,mp=feat_pages(f)
    verdict='已追溯（L2）' if rids else 'UNDOCUMENTED（无条款级REQ）'
    feat_rows.append([MODULE_CN.get(f.get('module'),MODULE_LABEL.get(f.get('module'),f.get('module'))),NS(f.get('module')),
        k,NS(f.get('operation')),pc,mp,NS(f.get('permission')),NS(f.get('scope')),len(rids),
        ', '.join(rids[:8])+(' 等' if len(rids)>8 else ''),len(f.get('anchors') or []),NS(f.get('source_status')),verdict])
ws=add_sheet('功能点清单（92）',['模块','模块码','Feature Key','菜单/动作','页面（PC）','页面（MP）','权限码','数据范围','关联REQ数','关联REQ','锚点数','源状态','覆盖判定'],
 feat_rows,[14,10,24,20,22,26,20,16,8,50,6,10,26],
 '功能点清单（92 条，全量）：与“需求登记册/行为需求”双向对照；0 条条款级 REQ 的功能点标 UNDOCUMENTED（见模块汇总）')
r=ws.max_row+2
ws.cell(row=r,column=1,value='模块汇总（功能点 × 条款REQ × 行为需求 × 裁决）').font=Font(name='Arial',size=11,bold=True,color='1F4E79'); r+=1
for j,h in enumerate(['模块','FEAT 数','关联条款REQ数','行为需求数','裁决数','覆盖判定','说明'],1):
    c=ws.cell(row=r,column=j,value=h); c.font=HDR_FONT; c.fill=HDR_FILL; c.border=BORDER; c.alignment=CENTER
r+=1
mod_feats=defaultdict(list); mod_reqs=defaultdict(set); mod_scen=Counter(); mod_dec=Counter()
for f in feats:
    m=MODULE_CN.get(f.get('module'),MODULE_LABEL.get(f.get('module'),f.get('module')))
    mod_feats[m].append(f['key'])
for rq in reqs:
    mod_reqs[req_primary(rq)].add(rq['id'])
for s in scen: mod_scen[s.get('模块','')]+=1
for d in decs:
    for k in (d.get('affected') or []):
        mod_dec[feat_module(k)]+=1
for m,goal,metric,ng in MODGOAL:
    nf=len(mod_feats.get(m,[])); nr=len(mod_reqs.get(m,set())); ns=mod_scen.get(m,0); nd=mod_dec.get(m,0)
    if nf==0 and nr>0: verdict='条款REQ/NFR（无独立功能点）'; note='跨模块约束或权限规则，不单独挂功能点'
    elif nr==0 and ns>0: verdict='行为需求覆盖/条款缺口'; note='有行为场景但无条款级 REQ，需回写文档'
    elif nr==0: verdict='UNDOCUMENTED'; note='无条款级 REQ；仅功能点存在'
    else: verdict='已追溯（L2）'; note='条款级 REQ 已链接功能点；L4 未验'
    vals=[m,nf,nr,ns,nd,verdict,note]
    for j,v in enumerate(vals,1):
        c=ws.cell(row=r,column=j,value=v); c.font=BODY_FONT; c.border=BORDER; c.alignment=WRAP
    r+=1

# ---------- 6 验收标准 ----------
acc_rows=[]
i=0
for s in scen:
    i+=1
    given=NS(s.get('前置/权限'))
    when=NS(s.get('操作'))
    then=(NS(s.get('系统行为'))+' → '+NS(s.get('返回结果'))).strip(' →')
    acc_rows.append([f'ACC-S{i:03d}',f'{scen_req(s)} / SC-{NS(s.get("编号"))}',NS(s.get('模块')),NS(s.get('菜单')),'场景级',given,when,then,
                     'E2E/接口+UI','待补（运行态 BLOCKED）','待验'])
i=0
for r in rules:
    i+=1
    acc_rows.append([f'ACC-R{i:03d}',NS(r.get('REQ')),NS(r.get('模块')),NS(r.get('章节')),'规则级',
                     f'来源 {NS(r.get("来源"))}',
                     '执行该规则对应的页面/接口动作',
                     NS(r.get('规则原文')),
                     '静态核对 + 运行态抽验','L2 静态已抽取','待验'])
add_sheet('验收标准',['验收ID','REQ/场景ID','模块','菜单/章节','层级','Given','When','Then','验证方法','证据','状态'],
 acc_rows,[14,34,14,28,10,40,36,60,18,20,8],
 '验收标准（56 场景级 + 472 规则级 = 528 条）：场景级可执行，规则级可逐条勾；运行态未取得前统一“待验”')

# ---------- 7 追溯矩阵 ----------
def tables_for(fs):
    ts=set()
    for k in fs: ts|=tables_by_feat.get(k,set())
    return sorted(ts)
trace_rows=[]
for r in reqs:
    fs=req_feat[r['id']]
    aa=[]
    for k in fs: aa+=api_by_req.get(r['id'],[])
    # 去重
    seen=set(); apis_u=[]
    for a in aa:
        key=a.get('路径')
        if key in seen: continue
        seen.add(key); apis_u.append(a)
    ts=tables_for(fs)
    anchors=[]
    for k in fs:
        for a in feat_by.get(k,{}).get('anchors',[]):
            if a.get('path') and a['path'] not in anchors: anchors.append(a['path'])
    trace_rows.append([r['id'],req_primary(r),', '.join(fs[:12])+(' 等' if len(fs)>12 else ''),
        len(apis_u),', '.join(NS(a.get('HTTP'))+' '+NS(a.get('路径')) for a in apis_u[:3]),
        ', '.join(ts[:8])+(' 等' if len(ts)>8 else ''),len(anchors),
        '; '.join(anchors[:2])+(' …' if len(anchors)>2 else ''),
        'L2 静态；L3/L4 待补','PARTIAL'])
add_sheet('追溯矩阵',['REQ-ID','模块','Feature Key','接口数','接口样例','表','锚点数','代码锚点样例','测试证据','状态'],
 trace_rows,[34,14,50,6,46,40,6,60,18,10],
 '追溯矩阵（REQ ↔ Feature ↔ API ↔ 表 ↔ 代码锚点）：367 条链接 + 352 接口 + 783 字段反查')

# ---------- 8 非功能需求 ----------
NFR=[('NFR-PERF-001','性能','权限变更目标≤1秒，含已打开页面','撤权后 1s 内按钮/页面更新','运行态','BLOCKED'),
('NFR-SEC-001','安全','private 仅上传者本人，admin 不看他人 private','非上传者列表/详情/下载 403/404','运行态','冲突 DEC-020'),
('NFR-SEC-002','安全','文件动作双门：全局码 + 对象/夹授权','缺任一不放行','静态+运行态','部分'),
('NFR-DATA-001','数据','租户 fail-closed，无集团=不可见','无集团用户查询恒空','静态','已核（L2）'),
('NFR-AUDIT-001','审计','软删/回收站/审计留痕/激励重算不可关闭','删除/恢复有审计和回收站','静态+运行态','部分'),
('NFR-COMPAT-001','兼容','PC/MP 共用后端/账号/权限/数据，仅布局差异','同账号两端权限一致','运行态','部分'),
('NFR-PERF-002','性能','列表/统计/导出口径一致，范围在查询层','同筛选下列表与统计一致','运行态','BLOCKED'),
('NFR-MSG-001','消息','审批提交/通过/驳回的通知','审批人/申请人收到通知','运行态','GAP')]
nfr_rows=[[a,b,c,d,e,f] for a,b,c,d,e,f in NFR]
for r in reqs:
    if r.get('kind')=='non-functional':
        nfr_rows.append([r['id'],'文档约束',summarize(r.get('text'),160),'按章节条款核对','L2 静态' if req_feat[r['id']] else '文档级',
                         'PARTIAL' if req_feat[r['id']] else '待补'])
add_sheet('非功能需求',['NFR-ID / REQ-ID','类别','需求','验收标准','证据','状态'],nfr_rows,[40,12,70,50,18,18],
 '非功能需求：8 条 NFR + 26 条文档级非功能 REQ（来自 req.yaml kind=non-functional）')

# ---------- 9 数据字典 ----------
col_rows=[[NS(c.get('模块')),NS(c.get('表')),NS(c.get('列')),NS(c.get('类型')),NS(c.get('约束/默认/注释')),NS(c.get('迁移')),NS(c.get('来源'))] for c in cols]
add_sheet('数据字典',['模块','表','列','类型','约束/默认/注释','迁移','来源'],col_rows,[14,34,26,14,60,30,70],
 '数据字典（1081 列，全量）：来自 Flyway 迁移与实体映射；完整字段级见“字段规格”页')

# ---------- 10 裁决与差异 ----------
dec_rows=[]
for d in decs:
    dd=diff_by_id.get(d['id'],{})
    dec_rows.append([d['id'],NS(d.get('topic')),NS(d.get('authority')),NS(d.get('conclusion')),
                     dd.get('级别',''),dd.get('类型',''),', '.join(d.get('affected') or []),NS(d.get('status')),
                     NS(d.get('decided_at')),dd.get('当前状态','')])
# P3 契约发现
dec_rows.append(['P3-1','接口守卫白名单陈旧（2 条）','scripts/check-endpoint-guard-coverage.sh','已移除 2 条陈旧白名单；352 端点/18 条白名单/陈旧 0','P3','契约治理','—','已修复','2026-11-28','复验 PASS'])
dec_rows.append(['P3-2','旧式 native SQL 豁免（4 文件无计数）','check-native-sql-tenant-scope 契约','改为带处数：[7]/[3]/[71]/[65]','P3','契约治理','—','已修复','2026-11-28','复验 PASS'])
dec_rows.append(['P3-3','quality-gate 诊断 N/A 仍可能 PASS','scripts/quality-gate.sh:110-112,152,173-182','N/A 不阻断，最终可 PASS；建议 STRICT_DIAG=1','P3','门禁 fail-open','—','已核实/待治理','2026-11-28','待修'])
add_sheet('裁决与差异',['DEC-ID','主题','权威来源','结论','级别','类型','影响功能','状态','裁决日期','当前状态'],
 dec_rows,[16,40,50,70,8,14,40,14,12,18],
 '裁决与差异（42 条 DEC + 3 条 P3 契约发现）；P1 候选见“重点风险”页')

# ---------- 11 变更记录 ----------
add_sheet('变更记录',['版本','日期','范围','变更内容','修改人/审批'],
 [['v1.0','2026-11-28','全量','按 K-SHARED-REQ-001 v3 重写：106 REQ + 56 场景 + 472 规则 + 42 裁决 + 附录 A–K','Claude/dongjun']],
 [10,12,12,90,20],'变更记录（每次修改追加一行，保留旧版本）',freeze='A3',autofilter=False)

# ---------- 12 字段规格 ----------
def camel(col):
    parts=str(col or '').split('_')
    return parts[0]+''.join(p.capitalize() for p in parts[1:])
field_rows=[]
for idx,f in enumerate(fields,1):
    table=f.get('表'); col=f.get('列')
    cons=constraint_by_col.get((table,col),'')
    required='是' if ('NOT NULL' in str(cons).upper() and 'DEFAULT' not in str(cons).upper()) else ''
    field_rows.append([f'F-{idx:04d}',NS(MODULE_CN.get(f.get('模块'),f.get('模块'))),NS(f.get('实体')),
        NS(f.get('注释')) or camel(col),camel(col),f'{NS(table)}.{NS(col)}',NS(f.get('Java类型')),
        required,'',NS(cons),NS(f.get('注解')),NS(f.get('Feature Key')),NS(f.get('来源'))])
add_sheet('字段规格',['字段ID','模块','实体','UI标签/注释','API字段','DB列','类型','必填（由NOT NULL推断）','默认值','约束/注释','注解','Feature Key','来源'],
 field_rows,[10,12,22,24,20,40,12,10,10,40,24,32,70],
 '附录 E：字段级规格（783 字段，全量）；必填/默认由迁移约束推断，空值表示迁移未声明，需人工复核')

# ---------- 13 API 契约 ----------
api_rows=[]
for i,a in enumerate(apis,1):
    code=NS(a.get('权限码'))
    api_rows.append([f'API-{i:04d}',NS(MODULE_CN.get(a.get('模块'),a.get('模块'))),NS(a.get('控制器')),
        NS(a.get('HTTP')),NS(a.get('路径')),'token（默认）' if code else '待复核',
        code or '（无注解/公开白名单）','',NS(a.get('入参')),NS(a.get('返回')),NS(a.get('Service调用')),
        NS(a.get('事务')),NS(a.get('Feature Key')),NS(a.get('关联REQ')),NS(a.get('来源'))])
add_sheet('API契约',['API-ID','模块','控制器','方法','路径','认证','权限码','数据范围','请求参数','响应','Service','事务','Feature Key','关联REQ','来源'],
 api_rows,[10,12,26,7,50,14,34,10,40,40,34,8,34,40,70],
 '附录 F：API 契约（352 端点，全量）：权限码取控制器注解；空值=未加注解或公开白名单，需按守卫脚本复核')

# ---------- 14 权限矩阵 ----------
ws=add_sheet('权限矩阵',roles_hdr,
 [[NS(x.get(h)) for h in roles_hdr] for x in roles],
 [16,20,26,26,22,22,20,20,16,26],
 '附录 G：权限矩阵（角色 × 模块默认范围 + 功能码清单）',autofilter=False)
r=ws.max_row+2
ws.cell(row=r,column=1,value='功能码清单（按模块，来自 352 端点注解；含复合表达式）').font=Font(name='Arial',size=11,bold=True,color='1F4E79'); r+=1
for j,h in enumerate(['模块','权限码','端点数','Feature Key 样例','路径样例'],1):
    c=ws.cell(row=r,column=j,value=h); c.font=HDR_FONT; c.fill=HDR_FILL; c.border=BORDER; c.alignment=CENTER
r+=1
code_map=defaultdict(lambda: {'n':0,'features':set(),'paths':[]})
for a in apis:
    code=NS(a.get('权限码')).strip()
    if not code: continue
    mod=MODULE_CN.get(a.get('模块'),a.get('模块'))
    d=code_map[(mod,code)]; d['n']+=1
    for k in split_keys(a.get('Feature Key')): d['features'].add(k)
    if len(d['paths'])<2: d['paths'].append(NS(a.get('HTTP'))+' '+NS(a.get('路径')))
for (mod,code),d in sorted(code_map.items(), key=lambda x:(str(x[0][0]),str(x[0][1]))):
    vals=[mod,code,d['n'],', '.join(sorted(d['features'])[:5]),'; '.join(d['paths'])]
    for j,v in enumerate(vals,1):
        c=ws.cell(row=r,column=j,value=v); c.font=BODY_FONT; c.border=BORDER; c.alignment=WRAP
    r+=1

# ---------- 15 消息目录 ----------
msg_rows=[]
for i,m in enumerate(msgs_b,1):
    msg_rows.append([f'MSG-B{i:03d}','业务消息/通知',NS(m.get('接收人')),NS(m.get('触发')),NS(m.get('通道')),
                     NS(m.get('消息/结果')),NS(m.get('代码/证据')),NS(m.get('状态'))])
for i,m in enumerate(msgs_v,1):
    msg_rows.append([f'MSG-V{i:04d}',NS(m.get('类型')),NS(m.get('模块')),NS(m.get('类'))+'.'+NS(m.get('方法')),
                     '接口/页面提示',NS(m.get('消息/提示')),NS(m.get('来源')),NS(m.get('Feature Key'))])
add_sheet('消息目录',['消息ID','类型','模块/接收人','触发/来源','通道','消息','证据/来源','状态/Feature'],
 msg_rows,[12,14,22,40,16,60,70,40],
 '附录 H：消息目录（11 条业务消息 + 563 条校验提示，全量）：校验提示是需求的一部分，不能只写 happy path')

# ---------- 16 测试矩阵 ----------
test_rows=[]
for s in scen:
    test_rows.append([f'T-{scen_req(s)}','场景/E2E',scen_req(s),NS(s.get('模块')),
        NS(s.get('前置/权限')),NS(s.get('操作')),NS(s.get('系统行为'))+' → '+NS(s.get('返回结果')),
        '待补（L4 BLOCKED）','待验'])
for d in decs:
    dd=diff_by_id.get(d['id'],{})
    test_rows.append([f'T-{d["id"]}','差异验证',d['id'],NS(dd.get('模块')),
        NS(dd.get('需求/规格口径（权威来源）'))[:200],
        '按差异点复现：'+NS(d.get('topic')),
        NS(dd.get('建议/下一步'))[:300],
        '静态+运行态','待验' if d.get('status')!='decided' else '已裁决，待运行确认'])
for n in NFR:
    test_rows.append([f'T-{n[0]}',n[1],n[0],'全局',n[2],'按验收标准执行',n[3],n[4],n[5]])
add_sheet('测试矩阵',['测试ID','类型','关联REQ/场景/DEC','模块','前置','步骤','期望','证据','状态'],
 test_rows,[18,12,34,14,46,46,60,18,16],
 '附录 I：测试矩阵（56 场景 + 42 裁决 + 8 NFR = 106 条）；证据等级 L2 静态 / L3 测试 / L4 运行态')

# ---------- 17 状态机 ----------
st_rows=[[NS(s.get('实体')),NS(s.get('字段')),NS(s.get('from')),NS(s.get('to')),NS(s.get('触发动作')),
          NS(s.get('守卫/条件')),NS(s.get('副作用')),NS(s.get('代码锚点')),NS(s.get('Feature Key')),NS(s.get('REQ'))] for s in states]
add_sheet('状态机',['实体','字段','from','to','触发动作','守卫/条件','副作用','代码锚点','Feature Key','REQ'],
 st_rows,[14,26,16,16,30,40,40,26,34,30],
 '附录 J：状态机（25 条迁移，全量）：每条必须有 from/to/守卫/副作用，缺一不可验收')

# ---------- 18 ERD ----------
table_info=defaultdict(lambda: {'module':'','cols':set(),'pk':set(),'fk':set(),'migs':set()})
for c in cols:
    t=c.get('表')
    if not t: continue
    d=table_info[t]; d['module']=d['module'] or NS(c.get('模块'))
    d['cols'].add(c.get('列'))
    if str(c.get('列'))=='id': d['pk'].add('id')
    if str(c.get('列')).endswith('_id') and str(c.get('列'))!='id': d['fk'].add(str(c.get('列')))
    if c.get('迁移'): d['migs'].add(c.get('迁移'))
erd_rows=[]
for t,d in sorted(table_info.items()):
    erd_rows.append([t,NS(MODULE_CN.get(d['module'],d['module'])),len(d['cols']),
        ', '.join(sorted(d['pk'])) or '（未声明 id）',', '.join(sorted(d['fk'])[:8]),len(d['migs']),
        '主数据/业务表' if t.startswith('biz_') else ('系统/权限' if t.startswith('sys_') else '其他')])
add_sheet('ERD',['表','模块','列数','主键（推断）','外键列（_id 推断）','迁移数','分类'],erd_rows,[34,14,8,14,50,8,14],
 '附录 J：ERD 实体清单（全量表，%d 张）；主外键由列名推断，正式约束以 DDL 为准' % len(table_info))

# ---------- 19 时序 ----------
seq_rows=[]
for s in codepaths:
    seq_rows.append([NS(s.get('场景')),NS(s.get('UI')),NS(s.get('API')),NS(s.get('Controller')),NS(s.get('Service')),NS(s.get('表/实体')),NS(s.get('副作用/消息'))])
GLOBAL=[('0 身份与进入','登录/找回/首登改密 → JWT 签发 → 当前用户/权限下发 → 登出/改密撤销'),
('1 权限与范围加载','角色/岗位/用户/部门 → 功能码+数据范围（7档） → 文件对象授权 → 菜单/按钮可见性'),
('2 客户获客/建档','新建/导入客户 → 名称归一化查重 → 负责人/部门/集团 → 注册日兜底 → 保护期初始化'),
('3 客户经营','跟进日志 → 联系人 → 财务阶段额 → 六项指标 → 客情评分 → 文件/激励佐证 → 待办任务'),
('4 保护期/到期提醒','到期日=MAX(建档,开票,捞取)+已批延期 → 30天临期 → 到期入海/提醒'),
('5 公海释放','负责人手动释放 → 办事处池 → available → 清理分享/待办'),
('6 捞取/审批','池行申请 → 原子锁 available→pending_approval → 审批节点 → 通过改 owner/claim_date/180天'),
('7 转移/分享/再分配','选接收人 → transfer 审批 → 执行改 owner/dept/transfer_date；分享即时生效'),
('8 统计/排行/工作台','客户/财务/提醒/激励/积分聚合 → 工作台/统计/排行/指标'),
('9 权限变更/审计','管理员改权限/范围 → 清缓存+epoch → WS/1s轮询 → 客户端重取；审计日志'),
('A 文件链','上传 → 双门 → 下载 → 分享/替换/软删/回收站/恢复'),
('B 激励链','选客户/分类 → 附件 → 计分 → 分享/已读/统计/排行 → 编辑/删除重算'),
('C 法布施链','书目/章节 → 书架/阅读进度 → 三通道发布 → 互动 → 治理 → 统计'),
('D 回收站/数据治理','删除 → 软删/快照/审计 → 回收站 → 恢复/彻底删除/保留期清理')]
for stage,flow in GLOBAL:
    seq_rows.append([stage,'各端页面','/api/*','Controller','Service','biz_*/sys_*',flow])
add_sheet('时序',['场景/阶段','UI/入口','API','Controller','Service','表/实体','步骤/副作用'],
 seq_rows,[22,24,30,26,26,30,80],
 '附录 J：时序骨架（12 条代码调用链 + 14 条全局业务链）；静态还原，运行时序待 L4')

# ---------- 20 变更影响 ----------
change_rows=[]
for d in diffs:
    did=NS(d.get('编号'))
    if not did: continue
    feats_affected=split_keys(d.get('关联功能'))
    rids=[]
    for k in feats_affected:
        for rid in feat_reqs.get(k,[]):
            if rid not in rids: rids.append(rid)
    pages=[]
    for k in feats_affected:
        f=feat_by.get(k,{})
        for key in ('pc','mp'):
            if f.get(key): pages.append(str(f[key]).strip('`'))
    apath=[]
    for a in apis:
        if any(k in split_keys(a.get('Feature Key')) for k in feats_affected):
            if a.get('路径') not in apath: apath.append(a.get('路径'))
    ts=set()
    for k in feats_affected: ts|=tables_by_feat.get(k,set())
    change_rows.append([did,NS(d.get('类型')) or NS(d.get('级别')),NS(d.get('差异点')),
        ', '.join(rids[:8])+(' 等' if len(rids)>8 else ''),
        ', '.join(pages[:4])+(' 等' if len(pages)>4 else ''),
        ', '.join(apath[:4])+(' 等' if len(apath)>4 else ''),
        ', '.join(sorted(ts)[:6])+(' 等' if len(ts)>6 else ''),
        f'T-{did}',NS(d.get('级别')),NS(d.get('建议/下一步'))[:300],NS(d.get('当前状态'))])
add_sheet('变更影响',['Change-ID','类型/级别','描述','影响REQ','影响页面','影响API','影响表','影响测试','风险级别','处置/建议','状态'],
 change_rows,[16,12,40,40,40,40,36,16,8,50,16],
 '附录 K：变更影响（45 条差异/契约发现，逐条映射 REQ/页面/API/表/测试/处置）')

wb_out.save(OUT)
print('saved', OUT)
print('sheets', len(wb_out.sheetnames))
for ws in wb_out.worksheets:
    print(f'  {ws.title}: {ws.max_row} x {ws.max_column}')
