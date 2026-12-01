# -*- coding: utf-8 -*-
"""生成《需求逐条核对》工作簿：56 行为需求 + 106 条款需求，逐条给证据与结论。"""
import re, yaml
from collections import defaultdict, Counter
from pathlib import Path
from openpyxl import load_workbook, Workbook
from openpyxl.styles import Font, PatternFill, Alignment, Border, Side
from openpyxl.utils import get_column_letter

PROJ=Path('/Users/dongjun/东来/Agent/05-领域/01-工程/10-项目/aigicrm')
ALIGN=PROJ/'04-核心资产/alignment'
OUT=PROJ/'03-阶段/02-需求/需求逐条核对-AIGICRM-20261128.xlsx'

reqs=yaml.safe_load((ALIGN/'req.yaml').read_text(encoding='utf-8'))['requirements']
feats=yaml.safe_load((ALIGN/'feat.yaml').read_text(encoding='utf-8'))['features']
links=yaml.safe_load((ALIGN/'links.yaml').read_text(encoding='utf-8'))['links']
decs=yaml.safe_load((ALIGN/'decisions.yaml').read_text(encoding='utf-8'))['decisions']
sf=yaml.safe_load((ALIGN/'scene_features.yaml').read_text(encoding='utf-8'))['scenes']
feat_by={f['key']:f for f in feats}; req_by={r['id']:r for r in reqs}
def req_features(rid): return [l['feat'] for l in links if l['req']==rid]

def rows(wb,sheet):
    ws=wb[sheet]; hdr=[c.value for c in ws[2]]
    return [dict(zip(hdr,r)) for r in ws.iter_rows(min_row=3,values_only=True) if any(v is not None and str(v).strip()!='' for v in r)]
beh=load_workbook(ALIGN/'AIGICRM-行为剧本-全模块-20261128.xlsx',data_only=True)
atom=load_workbook(ALIGN/'AIGICRM-原子级探测-20261128.xlsx',data_only=True)
scenes=rows(beh,'场景总表'); apis=rows(atom,'接口动作'); fields=rows(atom,'实体字段')
diffs=rows(load_workbook(ALIGN/'AIGICRM-差异总表-20261128.xlsx',data_only=True),'差异总表')
PERMS={}
import json
for e in json.loads((ALIGN/'endpoint_perms.json').read_text(encoding='utf-8'))['endpoints']:
    PERMS[(e['http'],str(e['path']).rstrip('/') or '/')]=e.get('perm','')
def perm_of(a): return PERMS.get((a.get('HTTP',''),str(a.get('路径','')).rstrip('/') or '/')) or a.get('权限码') or ''
def split(v): return [x.strip() for x in str(v or '').replace('，',',').split(',') if x.strip()]
def scen_req(s):
    m=re.match(r'([A-Z]+)-(\d+)',str(s.get('编号','')))
    return f'REQ-{m.group(1)}-{int(m.group(2)):03d}' if m else 'REQ-'+str(s.get('编号',''))
def api_match(path,pat):
    return str(path).startswith(pat[:-3]) if pat.endswith('/**') else str(path)==pat
def join_cn(xs,empty='无'):
    xs=[x for x in xs if x]; return '、'.join(xs) if xs else empty
def short(v,n=80):
    s=str(v or '').replace('\n',' ').strip(); return s[:n]+('…' if len(s)>n else '')

decs_by_feat=defaultdict(list)
for d in decs:
    for k in (d.get('affected') or []): decs_by_feat[k].append(d)

def scene_data(s):
    sid=s.get('编号',''); d=sf.get(sid,{'features':[],'api':[],'tables':[]}); fs=d.get('features',[])
    apis_m=[a for a in apis if any(api_match(a.get('路径',''),p) for p in d.get('api',[]))]
    rs=[r for r in reqs if any(l['req']==r['id'] and l['feat'] in fs for l in links)]
    generic=('功能全景','业务流程索引','文档地图','未决事项','业务背景','角色与授权体系')
    direct=[r for r in rs if not any(k in str(r.get('heading','')) for k in generic)]
    direct=sorted(direct,key=lambda r:(sum(1 for l in links if l['req']==r['id'] and l['feat'] in fs),-len(req_features(r['id']))),reverse=True)[:3]
    auto=[]
    for f in fields:
        if set(split(f.get('Feature Key'))) & set(fs) and f.get('表') and f['表'] not in auto: auto.append(f['表'])
    tables=list(d.get('tables',[])) or auto
    anchors=[]
    for k in fs:
        for a in feat_by.get(k,{}).get('anchors',[]):
            if a.get('path') and a['path'] not in anchors: anchors.append(a['path'])
    gap=str(s.get('差异/缺口',''))+' '+str(s.get('返回结果',''))
    explicit=[]
    for grp in re.findall(r'DEC-?([\d/]+)',gap):
        for num in re.findall(r'\d+',grp):
            for d0 in decs:
                if d0['id'].endswith('-'+num) and d0 not in explicit: explicit.append(d0)
    related=[]
    for k in fs:
        for d0 in decs_by_feat.get(k,[]):
            if d0 not in related: related.append(d0)
    perms=[]
    for a in apis_m:
        p=perm_of(a)
        if p and p not in perms: perms.append(p)
    for p in re.findall(r'[a-z][a-z0-9-]*(?::[a-z0-9-]+)+',str(s.get('前置/权限',''))):
        if p not in perms: perms.append(p)
    if not perms and '公开' in str(s.get('前置/权限','')): perms=['公开']
    if not perms and '登录即可' in str(s.get('前置/权限','')): perms=['登录即可']
    issues=[]
    if not direct: issues.append('条款缺口')
    if not apis_m: issues.append('接口缺口')
    if not tables: issues.append('未定位涉及表')
    if explicit: issues.append('显式差异')
    elif any(k in str(s.get('差异/缺口','')) for k in ('P1','冲突','不一致','GAP','未实现','缺失','风险')): issues.append('待运行/未决')
    elif any(k in str(s.get('差异/缺口','')) for k in ('P1','冲突','不一致','GAP','未实现','缺失','风险')): issues.append('待运行/未决')
    verdict=('静态一致（L2）；运行态未验' if not issues else '静态部分：'+'、'.join(issues)+'；运行态未验')
    return {'sid':sid,'rid':scen_req(s),'module':s.get('模块',''),'scene':s,'fs':fs,'apis':apis_m,'clauses':direct,
            'tables':tables,'auto_tables':auto,'anchors':anchors,'explicit':explicit,'related':related,'perms':perms,'verdict':verdict}

scene_ds=[scene_data(s) for s in scenes]

# ---------- 样式 ----------
HDR_FILL=PatternFill('solid',fgColor='1F4E79'); HDR_FONT=Font(name='Arial',size=10,bold=True,color='FFFFFF')
TITLE_FONT=Font(name='Arial',size=14,bold=True,color='1F4E79'); BODY=Font(name='Arial',size=9)
BOLD=Font(name='Arial',size=9,bold=True); THIN=Side(style='thin',color='BFBFBF'); BORDER=Border(left=THIN,right=THIN,top=THIN,bottom=THIN)
WRAP=Alignment(wrap_text=True,vertical='top'); CENTER=Alignment(horizontal='center',vertical='center',wrap_text=True)
RED=Font(name='Arial',size=9,color='C00000'); GREEN=Font(name='Arial',size=9,color='2E7D32')
ALT=PatternFill('solid',fgColor='F2F7FB')

def add_sheet(wb,title,headers,data,widths,subtitle=None,note=None):
    ws=wb.create_sheet(title)
    ws.merge_cells(start_row=1,start_column=1,end_row=1,end_column=len(headers))
    c=ws.cell(1,1,subtitle or title); c.font=TITLE_FONT; ws.row_dimensions[1].height=24
    for j,h in enumerate(headers,1):
        c=ws.cell(2,j,h); c.font=HDR_FONT; c.fill=HDR_FILL; c.border=BORDER; c.alignment=CENTER
    ws.row_dimensions[2].height=30
    start=3
    if note:
        ws.merge_cells(start_row=3,start_column=1,end_row=3,end_column=len(headers))
        c=ws.cell(3,1,note); c.font=Font(name='Arial',size=9,color='595959'); c.alignment=Alignment(wrap_text=True,vertical='top')
        ws.row_dimensions[3].height=32; start=4
    for i,row in enumerate(data,start):
        for j,v in enumerate(row,1):
            c=ws.cell(i,j,v); c.font=BODY; c.border=BORDER; c.alignment=WRAP
            if i%2==0: c.fill=ALT
            if isinstance(v,str) and ('缺口' in v or 'BLOCKED' in v): c.font=RED
            elif isinstance(v,str) and '静态一致' in v: c.font=GREEN
    for j,w in enumerate(widths,1): ws.column_dimensions[get_column_letter(j)].width=w
    ws.freeze_panes='A3' if not note else 'A4'
    if data: ws.auto_filter.ref=f'A2:{get_column_letter(len(headers))}{start-1+len(data)}'
    return ws

wb=Workbook(); wb.remove(wb.active)
# 封面
ws=wb.create_sheet('封面与统计'); ws.sheet_view.showGridLines=False
ws.column_dimensions['A'].width=26; ws.column_dimensions['B'].width=90
ws['A1']='AIGICRM 需求逐条核对'; ws['A1'].font=Font(name='Arial',size=18,bold=True,color='1F4E79'); ws.row_dimensions[1].height=34
info=[('日期','2026-11-28'),('范围','56 条行为需求 + 106 条条款需求 + 45 条差异/契约发现'),('映射源','`alignment/scene_features.yaml`（56 场景逐个人工核对）'),('数据源','req.yaml / feat.yaml / links.yaml / decisions.yaml / 行为剧本 / 原子级探测 / 权限提取'),('结论口径','静态一致 / 静态部分（条款缺口、接口缺口、未定位表、显式差异）/ 运行态未验'),('边界','0 条 ALIGNED；L4 运行态 BLOCKED；不伪造证据')]
r=3
for k,v in info:
    ws.cell(r,1,k).font=BOLD; ws.cell(r,1).fill=PatternFill('solid',fgColor='D9E2F3'); ws.cell(r,1).border=BORDER
    ws.cell(r,2,v).font=BODY; ws.cell(r,2).border=BORDER; ws.cell(r,2).alignment=WRAP; r+=1
r+=1
ws.cell(r,1,'逐条统计').font=Font(name='Arial',size=11,bold=True,color='1F4E79'); r+=1
for j,h in enumerate(['指标','值'],1):
    c=ws.cell(r,j,h); c.font=HDR_FONT; c.fill=HDR_FILL; c.border=BORDER
r+=1
stats=[('行为需求',len(scene_ds)),('条款需求',len(reqs)),('有条款缺口的行为需求',sum(1 for d in scene_ds if not d['clauses'])),('有接口缺口的行为需求',sum(1 for d in scene_ds if not d['apis'])),('未定位涉及表的行为需求',sum(1 for d in scene_ds if not d['tables'])),('有显式差异的行为需求',sum(1 for d in scene_ds if d['explicit'])),('静态一致',sum(1 for d in scene_ds if d['verdict'].startswith('静态一致'))),('静态部分',sum(1 for d in scene_ds if d['verdict'].startswith('静态部分'))),('ALIGNED','0（L4 BLOCKED）')]
for k,v in stats:
    ws.cell(r,1,k).font=BOLD; ws.cell(r,1).border=BORDER
    ws.cell(r,2,v).font=BODY; ws.cell(r,2).border=BORDER; r+=1

# 行为需求核对
bh=[]
for d in scene_ds:
    s=d['scene']
    bh.append([d['rid'],d['sid'],d['module'],s.get('菜单',''),s.get('角色',''),short(s.get('操作',''),60),
               join_cn([r['id'] for r in d['clauses']]),join_cn(d['fs']),len(d['apis']),join_cn([a.get('路径','') for a in d['apis'][:3]]),
               len(d['tables']),join_cn(d['tables'][:4]),len(d['anchors']),join_cn(d['perms'][:6]),
               join_cn([x['id'].replace('DEC-AIGICRM-','DEC-') for x in d['explicit']]),join_cn([x['id'].replace('DEC-AIGICRM-','DEC-') for x in d['related'] if x not in d['explicit']][:4]),
               d['verdict'],'L2；L4 BLOCKED'])
add_sheet(wb,'行为需求核对',['需求编号','场景','模块','菜单','角色','操作','来源条款','功能点','接口数','接口样例','涉及表数','涉及表','锚点数','权限码','显式差异','相关裁决（背景）','核对结论','证据等级'],bh,
 [14,10,14,18,26,40,42,44,7,46,7,40,7,26,18,30,34,14],'行为需求逐条核对（56 条）','每一行都是一个场景：来源条款、功能点、接口、表、锚点、权限、差异逐项列出；结论只到 L2。')

# 条款需求核对
def clause_scenes(rid):
    fs=set(req_features(rid)); return [d for d in scene_ds if fs & set(d['fs'])]
ch=[]
for r in reqs:
    fs=req_features(r['id']); sc=clause_scenes(r['id'])
    apis_u=[]; tables_u=[]
    for d in sc:
        for a in d['apis']:
            if a.get('路径') not in apis_u: apis_u.append(a.get('路径'))
        for t in d['tables']:
            if t not in tables_u: tables_u.append(t)
    if not apis_u:
        for a in apis:
            if set(split(a.get('Feature Key'))) & set(fs) and a.get('路径') not in apis_u: apis_u.append(a.get('路径'))
    if not tables_u:
        for f in fields:
            if set(split(f.get('Feature Key'))) & set(fs) and f.get('表') and f['表'] not in tables_u: tables_u.append(f['表'])
    an=[]
    for k in fs:
        for a in feat_by.get(k,{}).get('anchors',[]):
            if a.get('path') and a['path'] not in an: an.append(a['path'])
    ds=[d for d in decs if set(d.get('affected') or []) & set(fs)]
    if not fs: v='无功能链接（文档/约束）'
    elif not sc: v='有功能链接但无行为场景（未行为化）'
    else: v=f'被 {len(sc)} 个场景覆盖（L2）'
    if any(k in str(r.get('heading','')) for k in ('功能全景','业务流程索引')): v='总览条款；'+v
    if ds: v+='；相关裁决 '+','.join(d['id'].replace('DEC-AIGICRM-','DEC-') for d in ds[:4])
    ch.append([r['id'],r.get('doc_file',''),r.get('heading',''),r.get('kind',''),len(fs),len(sc),join_cn([d['sid'] for d in sc]),len(apis_u),len(tables_u),len(an),v])
add_sheet(wb,'条款需求核对',['条款ID','文档','章节','类型','关联功能数','覆盖场景数','覆盖场景','接口数','表数','锚点数','核对结论'],ch,
 [40,34,40,12,8,8,30,7,6,6,50],'条款需求逐条核对（106 条）','条款级是来源；有功能链接但没有行为场景的，标“未行为化”。')

# 场景-功能-接口映射
mp=[]
for d in scene_ds:
    mp.append([d['sid'],d['rid'],join_cn(d['fs']),len(d['apis']),'\n'.join([f"{a.get('HTTP','')} {a.get('路径','')}" for a in d['apis']]),join_cn(d['tables']),len(d['anchors']),join_cn([x['id'].replace('DEC-AIGICRM-','DEC-') for x in d['explicit']])])
add_sheet(wb,'场景-功能-接口映射',['场景','需求','功能点','接口数','接口清单','涉及表','锚点数','显式差异'],mp,
 [10,14,44,7,60,40,7,18],'场景—功能—接口映射（56 条，人工核对）','映射源：alignment/scene_features.yaml；接口按路径逐条匹配，不用模块粗分。')

# 差异与未决
dh=[]
for d in diffs:
    if not d.get('编号'): continue
    dh.append([d.get('编号',''),d.get('级别',''),d.get('类型',''),d.get('差异点',''),d.get('关联功能',''),short(d.get('建议/下一步',''),100),d.get('当前状态','')])
add_sheet(wb,'差异与未决',['编号','级别','类型','差异点','关联功能','建议/下一步','状态'],dh,[14,6,12,50,40,70,20],'差异与未决（45 条）','来源：AIGICRM-差异总表-20261128.xlsx。')

wb.save(OUT)
print('saved',OUT,'sheets',len(wb.sheetnames))
for ws in wb.worksheets: print(' ',ws.title,ws.max_row,ws.max_column)
