#!/usr/bin/env python3
"""二期阅读链/附件/章节/活动/导出的定向权限冒烟：超管 / 销售总监(role 0) / 行政(role 05) / 销售员(role 06) 四个主语。
人员账号从环境变量 FABUSHI_SMOKE_USERS（JSON）读取，脚本内不写死任何员工账号（人员契约 check-no-hardcoded-persons.py）：
  FABUSHI_SMOKE_USERS='{"admin":{"uid":1,"username":"<超管账号>"},"director":{"uid":<总监id>,"username":"<总监账号>"},"admin_staff":{"uid":<行政id>,"username":"<行政账号>"},"sales":{"uid":<销售员id>,"username":"<销售员账号>"}}'
未设置/字段不齐则报用法并退出 2。"""
import json,os,time,urllib.request,urllib.error,sys
from pathlib import Path
import jwt
BASE=os.environ.get('AIGI_BASE_URL','').rstrip('/'); SECRET_FILE=os.environ.get('AIGICRM_JWT_SECRET_FILE','').strip(); SECRET=''
ROLES=('admin','director','admin_staff','sales')
def load_users():
 raw=os.environ.get('FABUSHI_SMOKE_USERS','').strip()
 if not raw:
  print('缺少环境变量 FABUSHI_SMOKE_USERS（JSON：admin/director/admin_staff/sales → {uid,username}）',file=sys.stderr); sys.exit(2)
 try:
  data=json.loads(raw)
 except Exception as e:
  print(f'FABUSHI_SMOKE_USERS 不是合法 JSON: {e}',file=sys.stderr); sys.exit(2)
 users={}
 for role in ROLES:
  item=data.get(role)
  if not isinstance(item,dict) or not isinstance(item.get('uid'),int) or not str(item.get('username') or '').strip():
   print(f'FABUSHI_SMOKE_USERS 缺少角色 {role} 的 {{uid,username}}',file=sys.stderr); sys.exit(2)
  users[role]=(item['uid'],str(item['username']).strip())
 return users
def tok(uid,name):
 n=int(time.time()); return jwt.encode({'jti':f'p2-{uid}-{n}','sub':str(uid),'username':name,'iat':n,'exp':n+3600},SECRET,algorithm='HS256')
def call(method,path,token=None,body=None):
 h={};
 if token: h['Authorization']='Bearer '+token
 data=None
 if body is not None: h['Content-Type']='application/json'; data=json.dumps(body).encode()
 req=urllib.request.Request(BASE+path,data=data,headers=h,method=method)
 try:
  with urllib.request.urlopen(req,timeout=10) as r: return r.status
 except urllib.error.HTTPError as e: return e.code
 except Exception as e: return f'ERR:{type(e).__name__}'
def main():
 global SECRET
 if not BASE:
  print('缺少环境变量 AIGI_BASE_URL（被测环境地址，如 http://<测试服host>）',file=sys.stderr); return 2
 if not SECRET_FILE:
  print('缺少环境变量 AIGICRM_JWT_SECRET_FILE（JWT 密钥文件路径）',file=sys.stderr); return 2
 SECRET=Path(SECRET_FILE).read_text().strip()
 users=load_users()
 rows=[]; fails=[]
 ALL_ROLES=set(ROLES)
 # (method,path,body,allowed_roles)
 cases=[
  ('GET','/api/fabushi/shelf',None,ALL_ROLES),
  ('GET','/api/fabushi/settings',None,ALL_ROLES),
  ('GET','/api/fabushi/records',None,ALL_ROLES),
  ('GET','/api/fabushi/progress/3',None,ALL_ROLES),
  ('GET','/api/fabushi/posts/1',None,ALL_ROLES),
  ('GET','/api/fabushi/books/3/sections',None,ALL_ROLES),
  ('GET','/api/fabushi/activities',None,ALL_ROLES),
  ('GET','/api/fabushi/stats/export?period=week',None,{'admin'}),
  ('POST','/api/fabushi/activities',{}, {'admin'}),
  ('POST','/api/fabushi/books/3/sections',{}, {'admin'}),
  ('POST','/api/fabushi/posts/1/attachments',{}, {'admin'}),
  ('PUT','/api/fabushi/activities/999999/end',None,{'admin'}),
 ]
 for role,(uid,name) in users.items():
  token=tok(uid,name)
  for method,path,body,allowed in cases:
   st=call(method,path,token,body)
   ok = (st not in (401,403)) if role in allowed else (st in (401,403))
   row={'role':role,'user':name,'method':method,'path':path,'status':st,'allowed':role in allowed}
   rows.append(row)
   if not ok: fails.append(row)
 out={'cases':len(rows),'failures':fails,'rows':rows}
 Path('test-results/permission-matrix/phase2-role-smoke.json').write_text(json.dumps(out,ensure_ascii=False,indent=1),encoding='utf-8')
 print(json.dumps({'cases':len(rows),'failures':len(fails),'detail':fails},ensure_ascii=False,indent=1))
 return 0 if not fails else 1
if __name__=='__main__': raise SystemExit(main())
