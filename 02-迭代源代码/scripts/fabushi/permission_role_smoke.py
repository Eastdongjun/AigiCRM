#!/usr/bin/env python3
"""法布施 9 码定向权限冒烟：超管 / 销售总监(role 0) / 行政(role 05) / 销售员(role 06) 四个主语 + 真实数据 ID。
人员账号从环境变量 FABUSHI_SMOKE_USERS（JSON）读取，脚本内不写死任何员工账号（人员契约 check-no-hardcoded-persons.py）：
  FABUSHI_SMOKE_USERS='{"admin":{"uid":1,"username":"<超管账号>"},"director":{"uid":<总监id>,"username":"<总监账号>"},"admin_staff":{"uid":<行政id>,"username":"<行政账号>"},"sales":{"uid":<销售员id>,"username":"<销售员账号>"}}'
未设置/字段不齐则报用法并退出 2。"""
import json, os, time, urllib.request, urllib.error, sys
from pathlib import Path
import jwt

BASE=os.environ.get('AIGI_BASE_URL','').rstrip('/')
SECRET_FILE=os.environ.get('AIGICRM_JWT_SECRET_FILE','').strip()
SECRET=''
ROLES=('admin','director','admin_staff','sales')

def load_users():
    raw=os.environ.get('FABUSHI_SMOKE_USERS','').strip()
    if not raw:
        print('缺少环境变量 FABUSHI_SMOKE_USERS（JSON：admin/director/admin_staff/sales → {uid,username}）', file=sys.stderr)
        sys.exit(2)
    try:
        data=json.loads(raw)
    except Exception as e:
        print(f'FABUSHI_SMOKE_USERS 不是合法 JSON: {e}', file=sys.stderr)
        sys.exit(2)
    users={}
    for role in ROLES:
        item=data.get(role)
        if not isinstance(item,dict) or not isinstance(item.get('uid'),int) or not str(item.get('username') or '').strip():
            print(f'FABUSHI_SMOKE_USERS 缺少角色 {role} 的 {{uid,username}}', file=sys.stderr)
            sys.exit(2)
        users[role]=(item['uid'], str(item['username']).strip())
    return users

def tok(uid, name):
    n=int(time.time())
    return jwt.encode({'jti':f'role-smoke-{uid}-{n}','sub':str(uid),'username':name,'iat':n,'exp':n+3600},SECRET,algorithm='HS256')

def call(method,path,token=None,body=None):
    h={}
    if token: h['Authorization']='Bearer '+token
    data=None
    if body is not None:
        h['Content-Type']='application/json'; data=json.dumps(body).encode()
    req=urllib.request.Request(BASE+path,data=data,headers=h,method=method)
    try:
        with urllib.request.urlopen(req,timeout=10) as r: return r.status, r.read(400)
    except urllib.error.HTTPError as e: return e.code, e.read(200)
    except Exception as e: return f'ERR:{type(e).__name__}', b''

def main():
    global SECRET
    if not BASE:
        print('缺少环境变量 AIGI_BASE_URL（被测环境地址，如 http://<测试服host>）', file=sys.stderr); return 2
    if not SECRET_FILE:
        print('缺少环境变量 AIGICRM_JWT_SECRET_FILE（JWT 密钥文件路径）', file=sys.stderr); return 2
    SECRET=Path(SECRET_FILE).read_text().strip()
    users=load_users()
    rows=[]; failures=[]
    # 不含路径变量的端点：权限码断言最干净
    no_path=[
        ('GET','/api/fabushi/books',{'200'}),
        ('GET','/api/fabushi/books?status=all',{'200'}),
        ('GET','/api/fabushi/books/pending',{'admin'}),  # admin 200; others 403
        ('GET','/api/fabushi/posts?current=1&size=5',{'200'}),
        ('GET','/api/fabushi/stats/personal',{'200'}),
        ('GET','/api/fabushi/stats/team',{'admin','director'}),
        ('GET','/api/fabushi/stats/dashboard?period=week',{'admin','director'}),
        ('POST','/api/fabushi/posts',{'200','400'}),
        ('POST','/api/fabushi/books',{'200','400'}),
    ]
    # 路径变量/管理动作：用真实/不存在 ID 验证权限门
    path_cases=[
        ('GET','/api/fabushi/books/3',{'200'},None),
        ('GET','/api/fabushi/books/1',{'admin'},None),  # disabled 仅 manage
        ('PUT','/api/fabushi/posts/999999/offline',{'admin'},{}),
        ('PUT','/api/fabushi/posts/999999/restore',{'admin'},{}),
        ('PUT','/api/fabushi/books/999999/approve',{'admin'},{}),
        ('POST','/api/fabushi/books/999999/pdf',{'admin'},{'fileId':999999}),
    ]
    run_no_path_cases(users, no_path, rows, failures)
    run_path_cases(users, path_cases, rows, failures)
    print(json.dumps({'cases':len(rows),'failures':failures,'sample':rows[:8]},ensure_ascii=False,indent=1))
    Path('test-results/permission-matrix/fabushi-role-smoke.json').write_text(json.dumps({'cases':len(rows),'failures':failures,'rows':rows},ensure_ascii=False,indent=1),encoding='utf-8')
    return 0 if not failures else 1


def run_no_path_cases(users, no_path, rows, failures):
    for role,(uid,name) in users.items():
        token=tok(uid,name)
        # 拿真实权限集合，避免猜
        st,body=call('GET','/api/auth/info',token)  # noqa: F841
        perms=parse_perms(body)
        for method,path,allow in no_path:  # noqa: B007
            st,_=call(method,path,token, {} if method=='POST' else None)
            ok=no_path_ok(path, method, role, st)
            rows.append({'role':role,'user':name,'method':method,'path':path,'status':st,'perms':sorted(perms)[:5]})
            if not ok: failures.append(rows[-1])


def run_path_cases(users, path_cases, rows, failures):
    for role,(uid,name) in users.items():
        token=tok(uid,name)
        for method,path,allowed,body in path_cases:  # noqa: B007
            st,_=call(method,path,token,body)
            ok=path_ok(path, role, st)
            rows.append({'role':role,'user':name,'method':method,'path':path,'status':st})
            if not ok: failures.append(rows[-1])

def parse_perms(body):
    try: return set(json.loads(body)['data'].get('permissions') or [])
    except Exception: return set()

def no_path_ok(path, method, role, st):
    # pending/team/dashboard 的期望：admin/总监(0) 有码；行政(05)/销售员(06) 无码
    if path.endswith('/pending'):
        allowed = role=='admin'
        return (st==200) if allowed else (st in (401,403))
    if '/stats/team' in path or '/stats/dashboard' in path:
        allowed = role in ('admin','director')
        return (st==200) if allowed else (st in (401,403))
    if path == '/api/fabushi/books?status=all':
        # 非 manage 仍 200，但只返回 approved；管理端含 disabled
        return st==200
    return (st in (200,400)) if method in ('POST',) else st==200

def path_ok(path, role, st):
    if path == '/api/fabushi/books/3':
        return st == 200  # approved 全员可读
    if role!='admin':
        return st in (401,403,404)  # 404 也允许(不暴露对象)
    return st not in (401,403)

if __name__=='__main__': raise SystemExit(main())
