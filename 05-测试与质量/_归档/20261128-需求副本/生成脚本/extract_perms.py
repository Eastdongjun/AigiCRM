# -*- coding: utf-8 -*-
"""从 Spring Controller 注解提取端点权限码，修正原子级探测的权限列错位。只读源码。"""
import re, json
from pathlib import Path

ROOT=Path('/Users/dongjun/东来/Agent/05-领域/01-工程/10-项目/aigicrm/source/02-迭代源代码/aigicrm-backend/src/main/java')
OUT=Path('/Users/dongjun/东来/Agent/05-领域/01-工程/10-项目/aigicrm/04-核心资产/alignment/endpoint_perms.json')

HTTP_MAP={'GetMapping':'GET','PostMapping':'POST','PutMapping':'PUT','DeleteMapping':'DELETE','PatchMapping':'PATCH'}
def norm_path(p):
    p='/'+ '/'.join(x for x in str(p).split('/') if x!='')
    return p.rstrip('/') or '/'
def extract(path):
    text=path.read_text(encoding='utf-8',errors='ignore')
    lines=text.splitlines()
    # class prefix: first @RequestMapping before "public class"
    cls_idx=next((i for i,l in enumerate(lines) if re.search(r'\bpublic\s+class\b',l)), len(lines))
    prefix=''
    for l in lines[:cls_idx]:
        m=re.search(r'@RequestMapping\(\s*(?:value\s*=\s*)?["\']([^"\']+)["\']',l)
        if m: prefix=m.group(1); break
    out=[]
    anns=[]
    for i,l in enumerate(lines):
        s=l.strip()
        if not s or s.startswith('//') or s.startswith('*') or s.startswith('/*'):
            continue
        if s.startswith('@'):
            anns.append(s)
            continue
        if re.match(r'(public|protected|private)\s',s) and '(' in s:
            # method signature
            http=None; mpath=''
            for a in anns:
                m=re.match(r'@(Get|Post|Put|Delete|Patch)Mapping\b',a)
                if m:
                    http=HTTP_MAP[m.group(1)+'Mapping']
                    pm=re.search(r'["\']([^"\']*)["\']',a)
                    mpath=pm.group(1) if pm else ''
                    break
                if a.startswith('@RequestMapping'):
                    pm=re.search(r'["\']([^"\']*)["\']',a)
                    mpath=pm.group(1) if pm else ''
                    mm=re.search(r'RequestMethod\.(GET|POST|PUT|DELETE|PATCH)',a)
                    http=mm.group(1) if mm else 'ANY'
                    break
            if http:
                perms=[]
                for a in anns:
                    for pm in re.findall(r"hasAuthority\(\s*['\"]([^'\"]+)['\"]",a):
                        if pm not in perms: perms.append(pm)
                    for grp in re.findall(r"hasAnyAuthority\(([^)]*)\)",a):
                        for pm in re.findall(r"['\"]([^'\"]+)['\"]",grp):
                            if pm not in perms: perms.append(pm)
                out.append({'http':http,'path':norm_path(prefix+('/'+mpath if mpath else '')),'perm':'|'.join(perms)})
            anns=[]
            continue
        if s.startswith('}') or s.endswith(';'):
            anns=[]
    return out

rows=[]
for f in ROOT.rglob('*Controller.java'):
    rows+=extract(f)
# dedupe by method+path (keep first non-empty perm)
by={}
for r in rows:
    k=(r['http'],r['path'])
    if k not in by or (not by[k]['perm'] and r['perm']): by[k]=r
OUT.write_text(json.dumps({'version':1,'date':'2026-11-28','endpoints':list(by.values())},ensure_ascii=False,indent=1),encoding='utf-8')
print('controllers endpoints',len(rows),'unique',len(by),'with perm',sum(1 for r in by.values() if r['perm']))
print('sample', [r for r in by.values() if '/api/sea' in r['path']][:8])
