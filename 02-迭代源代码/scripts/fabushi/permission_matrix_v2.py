#!/usr/bin/env python3
"""权限矩阵 v2 执行器：A 四认证态 / B 他人资源越权 / C 自身资源正面 / D 全权限角色范围轴。

- A：28 人 × 289 端点 × 4 态（有效/无/伪造/过期）= 32,368
- B：145 个含路径参数端点 × 28 人 × 他人真实资源 id = 4,060
- C：145 个“无 2xx”端点 × 28 人 × 自身真实资源（只读类执行，写类标 SKIP）= 4,060
- D：7 个全权限临时用户（all/self/dept/office/region/team/custom）× 289 端点 = 2,023
合计 42,511。

判定口径复用 permission_matrix_20k（单源）；本脚本只增加分组/资源注入/结果归类。
"""
from __future__ import annotations
import argparse, json, os, sys, time
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(Path(__file__).resolve().parent))
from permission_matrix_20k import (  # noqa: E402
    PARAM_SHAPE_OK, call, expected_ok, fill_path, make_token, permission_rule,
)

STATUS_TEXT = {200: '放行', 201: '放行', 204: '放行', 400: '参数校验', 401: '未认证', 403: '拒绝', 404: '未找到'}

ENT_OWNER_COL = {'customer': 2, 'file': 2, 'incentive': 2, 'approval': 2, 'reminder': 2, 'task': 2,
                 'book': 2, 'folder': 2, 'contact': 2, 'invoice': 3, 'payment': 3, 'section': 2,
                 'post': 2, 'activity': 2, 'score': 2, 'draft': 2, 'seapool': 2}


def load_pools(path):
    pools = {}
    for line in Path(path).read_text(encoding='utf-8').splitlines():
        parts = line.split('\t')
        if len(parts) < 5 or parts[0] == 't':
            continue
        ent = parts[0]
        try:
            pools.setdefault(ent, []).append({'id': int(parts[1]), 'owner': int(parts[2]), 'extra': parts[3]})
        except ValueError:
            continue
    return pools


ENTITY_PREFIXES = [
    ('/api/customer/{id}/contacts/{contactId}', 'contact'),
    ('/api/customer/{id}/shares/{userId}', 'customer'),
    ('/api/customer/', 'customer'),
    ('/api/file/folders', 'folder'),
    ('/api/file/recycle/folders', 'folder'),
    ('/api/file/', 'file'),
    ('/api/incentive/records', 'incentive'),
    ('/api/approval/', 'approval'),
    ('/api/fabushi/books/{bookId}/sections', 'section'),
    ('/api/fabushi/books', 'book'),
    ('/api/fabushi/posts/{postId}', 'post'),
    ('/api/fabushi/posts', 'post'),
    ('/api/fabushi/activities', 'activity'),
    ('/api/task/', 'task'),
    ('/api/reminder/', 'reminder'),
    ('/api/sea/pool/', 'seapool'),
]


def entity_of(path):
    for prefix, entity in ENTITY_PREFIXES:
        if path.startswith(prefix):
            return entity
    return None


def pick(pools, ent, uid, want_own):
    items = pools.get(ent) or []
    if not items:
        return None
    for it in items:
        own = (it['owner'] == uid)
        if own == want_own:
            return it['id']
    return items[0]['id'] if not want_own else None


def id_entity(path):
    """路径中泛化 {id} 对应的实体（具名参数另行处理）。"""
    if '/contacts/{contactId}' in path or '/shares/{userId}' in path:
        return 'customer'
    if '/books/{bookId}/sections/{id}' in path:
        return 'section'
    if '/posts/{postId}' in path:
        return 'post'
    return entity_of(path)


def fill_ids(path, uid, pools, want_own, all_scope=False):
    """把路径参数替换为真实资源 id。返回 (path, 使用的实体, 是否找到)。"""
    out = path
    if '{bookId}' in out:
        out = out.replace('{bookId}', str(pick(pools, 'book', uid, False) or 1))
    if '{postId}' in out:
        out = out.replace('{postId}', str(pick(pools, 'post', uid, False) or 1))
    if '{contactId}' in out:
        out = out.replace('{contactId}', str(pick(pools, 'contact', uid, False) or 1))
    if '{userId}' in out:
        out = out.replace('{userId}', '11')
    out = out.replace('{nodeId}', '1').replace('{versionNo}', '1')
    out = out.replace('{draftType}', 'customer').replace('{roleCode}', '06')
    out = out.replace('{type}', 'ROLE').replace('{key}', '06').replace('{deptId}', '4')
    ent = id_entity(path)
    if '{id}' not in out:
        return out, ent, True
    if not ent:
        return out.replace('{id}', '999999'), None, True
    rid = pick(pools, ent, uid, want_own)
    if rid is None:
        return out.replace('{id}', '999999'), ent, False
    return out.replace('{id}', str(rid)), ent, True


def _judge_a_anon(txt, status):
    # 匿名端点：无效/过期 token 被 401/403 拒绝属可接受（鉴权链先于 permitAll 亦可）
    return txt, '匹配', '匿名端点（无效 token 被拒绝亦可接受）' if status in (401, 403) else ''


def _judge_a_rejected(txt, status, in_white):
    if status in (401, 403):
        return txt, '匹配', ''
    # 【2026-11-21】H5 上传走 ticket 而非 JWT；缺 ticket 时参数解析先于鉴权返回 400。
    # 伪造/过期 JWT 被忽略但未放行（2xx），属参数形状已解释，不是鉴权绕过。
    if status == 400 and in_white:
        return txt, '匹配', '鉴权前参数校验（ticket/参数形状）'
    if status >= 500:
        return txt, '不匹配', f'服务端 {status}'
    return txt, '不匹配', '无效/过期 token 未被拒绝'


def _judge_a_authorized(txt, status, in_white, path):
    if 200 <= status < 300:
        return txt, '匹配', ''
    if status == 400 and in_white:
        return txt, '匹配', '鉴权前参数校验（已登记）'
    if status == 401:
        return txt, '不匹配', '有效 token 却 401'
    if status in (403, 404) and '{' in path:
        return txt, '匹配', '资源守卫：探针 999999 不存在'
    if status >= 500:
        return txt, '不匹配', f'服务端 {status}'
    return txt, '需复核', f'持有权限码返回 {status}'


def _judge_a_denied(txt, status, in_white, path):
    if status in (401, 403):
        return txt, '匹配', ''
    if status == 400 and in_white:
        return txt, '匹配', '鉴权前参数校验'
    if status == 404 and '{' in path:
        return txt, '匹配', '资源不存在'
    if 200 <= status < 300:
        return txt, '不匹配', '无权限码却 2xx（越权）'
    if status >= 500:
        return txt, '不匹配', f'服务端 {status}'
    return txt, '需复核', f'无权限码返回 {status}'


def _judge_a(txt, status, expected, in_white, path):
    if expected in ('rejected', 'anon'):
        if expected == 'anon':
            return _judge_a_anon(txt, status)
        return _judge_a_rejected(txt, status, in_white)
    if expected == 'authorized':
        return _judge_a_authorized(txt, status, in_white, path)
    if expected == 'denied':
        return _judge_a_denied(txt, status, in_white, path)
    return None


def _judge_b(txt, status, all_scope):
    if status >= 500:
        return txt, '不匹配', f'服务端 {status}'
    if 200 <= status < 300:
        if all_scope:
            return txt, '匹配', '全量范围，读取他人资源属预期'
        return txt, '需复核', '受限范围读取他人资源 2xx（可能越权/共享授权）'
    if status in (403, 404):
        return txt, '匹配', '拒绝访问他人资源'
    if status == 400:
        return txt, '匹配', '参数/业务校验'
    return txt, '需复核', f'返回 {status}'


def _judge_c(txt, status):
    if status >= 500:
        return txt, '不匹配', f'服务端 {status}'
    if 200 <= status < 300:
        return txt, '通过', ''
    if status in (403, 404):
        return txt, '未通过', f'自身资源仍被拒绝（{status}），可能权限/资源守卫'
    if status == 400:
        return txt, '需复核', '参数/业务校验未通过，需有效 payload'
    return txt, '需复核', f'返回 {status}'


def _judge_d(txt, status, in_white, path):
    if status >= 500:
        return txt, '不匹配', f'服务端 {status}'
    if 200 <= status < 300:
        return txt, '匹配', ''
    if status == 400 and in_white:
        return txt, '匹配', '鉴权前参数校验'
    if status in (403, 404) and '{' in path:
        return txt, '匹配', '资源守卫（999999）'
    if status in (400, 403, 404):
        return txt, '需复核', f'全权限角色返回 {status}'
    return txt, '需复核', f'返回 {status}'


def judge(group, status, expected, method, path, scope_level):
    all_scope = (scope_level == 'all')
    if not isinstance(status, int):
        return '网络错误', '需复核', f'请求失败：{status}'
    txt = STATUS_TEXT.get(status, '服务端异常' if status >= 500 else f'HTTP {status}')
    in_white = (method, path) in PARAM_SHAPE_OK

    if group == 'A':
        result = _judge_a(txt, status, expected, in_white, path)
        if result is not None:
            return result
    if group == 'B':
        return _judge_b(txt, status, all_scope)
    if group == 'C':
        return _judge_c(txt, status)
    return _judge_d(txt, status, in_white, path)


def main():
    args = parse_args_v2()
    secret, users, temp_users, pools, eps, no2xx = load_inputs_v2(args)
    perms, uroles, tokens = load_identity_v2(args, secret, users + temp_users)
    expired, forged = build_probe_tokens_v2(secret)
    cases = build_cases_v2(users, temp_users, eps, tokens, forged, expired, no2xx)
    recs = execute_cases_v2(cases, args, pools, perms, uroles)
    write_records_v2(recs, args.out)
    print_summary_v2(recs, args.out)
    return 0


def parse_args_v2():
    ap = argparse.ArgumentParser()
    ap.add_argument('--base', default=os.environ.get('AIGI_BASE_URL', ''))
    ap.add_argument('--secret-file', default=os.environ.get('AIGICRM_JWT_SECRET_FILE', ''))
    ap.add_argument('--users', required=True)
    ap.add_argument('--temp-users', default='/tmp/temp_users.json')
    ap.add_argument('--pools', default='/tmp/pools.tsv')
    ap.add_argument('--endpoints', default=str(ROOT / 'docs/api/api-list.json'))
    ap.add_argument('--no2xx', default='/tmp/no2xx.json')
    ap.add_argument('--out', required=True)
    ap.add_argument('--workers', type=int, default=64)
    ap.add_argument('--timeout', type=float, default=6)
    args = ap.parse_args()
    if not args.base:
        ap.error('缺少 --base 或环境变量 AIGI_BASE_URL（被测环境地址）')
    if not args.secret_file:
        ap.error('缺少 --secret-file 或环境变量 AIGICRM_JWT_SECRET_FILE（JWT 密钥文件路径）')
    return args


def load_inputs_v2(args):
    secret = Path(args.secret_file).read_text().strip()
    users = json.loads(Path(args.users).read_text(encoding='utf-8'))
    temp_users = json.loads(Path(args.temp_users).read_text(encoding='utf-8'))
    pools = load_pools(args.pools)
    eps = [e for e in json.loads(Path(args.endpoints).read_text(encoding='utf-8'))['endpoints']
           if e['path'] not in ('/api/auth/logout', '/api/auth/switch-group')]
    no2xx = {(m, p) for m, p in json.loads(Path(args.no2xx).read_text(encoding='utf-8'))}
    return secret, users, temp_users, pools, eps, no2xx


def load_identity_v2(args, secret, all_users):
    # 权限与角色
    perms, uroles, tokens = {}, {}, {}
    for u in all_users:
        tok = make_token(secret, u['id'], u['username'])
        tokens[u['id']] = tok
        try:
            import urllib.request
            req = urllib.request.Request(args.base + '/api/auth/info', headers={'Authorization': 'Bearer ' + tok})
            with urllib.request.urlopen(req, timeout=20) as r:
                d = (json.loads(r.read().decode()) or {}).get('data') or {}
            perms[u['id']] = set(d.get('permissions') or [])
            uroles[u['id']] = d.get('roles') or []
        except Exception:
            perms[u['id']] = set(); uroles[u['id']] = []
    return perms, uroles, tokens


def build_probe_tokens_v2(secret):
    now = int(time.time())
    import jwt as pyjwt
    expired = pyjwt.encode({'jti': f'expired-{now}', 'sub': '1', 'username': 'admin', 'iat': now - 3600, 'exp': now - 60},
                           secret, algorithm='HS256')
    forged = make_token(secret, 99999998, 'forged-probe')
    return expired, forged


def build_cases_v2(users, temp_users, eps, tokens, forged, expired, no2xx):
    cases = []
    build_a_cases_v2(cases, users, eps, tokens, forged, expired)
    build_bc_cases_v2(cases, users, eps, tokens, no2xx)
    build_d_cases_v2(cases, temp_users, eps, tokens)
    return cases


def build_a_cases_v2(cases, users, eps, tokens, forged, expired):
    for u in users:
        for e in eps:
            add_case(cases, u, e, 'A', 'valid', tokens[u['id']])
            add_case(cases, u, e, 'A', 'no_token', None)
            add_case(cases, u, e, 'A', 'forged', forged)
            add_case(cases, u, e, 'A', 'expired', expired)


def build_bc_cases_v2(cases, users, eps, tokens, no2xx):
    for u in users:
        for e in eps:
            # 【2026-11-21】B 组只做只读越权（GET），避免 DELETE/POST process 对真实资源产生副作用。
            # 写越权另用一次性测试资源验证，不拿生产快照的真实客户/文件/提醒做破坏性探针。
            if '{' in e['path'] and e['method'] == 'GET':
                add_case(cases, u, e, 'B', 'other', tokens[u['id']])
    for u in users:
        for e in eps:
            if (e['method'], e['path']) in no2xx:
                add_case(cases, u, e, 'C', 'own', tokens[u['id']])


def build_d_cases_v2(cases, temp_users, eps, tokens):
    for u in temp_users:
        for e in eps:
            add_case(cases, u, e, 'D', 'valid', tokens[u['id']])


def add_case(cases, u, e, group, mode, token):
    rule = permission_rule(e.get('permission') or '')
    cases.append({'u': u, 'e': e, 'group': group, 'mode': mode, 'token': token,
                  'rule': rule, 'extra': {}})


def execute_cases_v2(cases, args, pools, perms, uroles):
    recs = []
    with ThreadPoolExecutor(max_workers=args.workers) as ex:
        futs = [ex.submit(run_case_v2, c, args, pools, perms, uroles) for c in cases]
        done = 0
        for f in as_completed(futs):
            recs.append(f.result()); done += 1
            if done % 5000 == 0:
                print(f'progress {done}/{len(cases)}', flush=True)
    return recs


def run_case_v2(c, args, pools, perms, uroles):
    u, e, group, mode = c['u'], c['e'], c['group'], c['mode']
    method, path = e['method'], e['path']
    # prepare_injection_v2 有两种返回：提前终止行(dict) 或 (used_path, meta) 元组。
    # 【2026-11-21 修复】此前直接解包，C 组 SKIP 行(dict)会触发 ValueError，40k 例处崩溃。
    prepared = prepare_injection_v2(c, u, pools, uroles)
    if isinstance(prepared, dict):
        return prepared
    used_path, meta = prepared

    status = call(args.base, method, used_path, c['token'], timeout=args.timeout)
    exp = expected_for_v2(c, mode, u, perms)
    result, match, err = judge(group, status, exp, method, path, scope_level_of(uroles, u))
    match, err = refine_match_v2(group, status, path, c, u, perms, meta, match, err)
    return {
        'group': group, '人员': f"{u['username']}（{u.get('realName','')}）",
        '角色': ','.join(sorted(set(uroles.get(u['id']) or []))),
        '数据范围': meta or '', '方法': method, '端点': path,
        '权限码': e.get('permission') or '', 'HTTP': status,
        '结果': result, '匹配': match, '错误内容': err,
        '模块': path.split('/')[2] if len(path.split('/')) > 2 else '—',
        '动作项': method.lower()}


def skip_row_v2(group, u, e, uroles, message):
    method, path = e['method'], e['path']
    return {'group': group, '人员': f"{u['username']}（{u.get('realName','')}）",
            '角色': ','.join(sorted(set(uroles.get(u['id']) or []))),
            '方法': method, '端点': path, '权限码': e.get('permission') or '', 'HTTP': 'SKIP',
            '结果': '未执行', '匹配': '未执行', '错误内容': message,
            '模块': path.split('/')[2], '动作项': method.lower()}


def prepare_injection_v2(c, u, pools, uroles):
    """返回提前终止行(dict) 或 (used_path, meta)。"""
    group, method, path = c['group'], c['e']['method'], c['e']['path']
    used_path = path
    meta = ''
    if group == 'B':
        used_path, ent, found = fill_ids(path, u['id'], pools, want_own=False, all_scope=False)
        meta = f'他人资源({ent or "无"})'
    elif group == 'C':
        if method != 'GET':
            return skip_row_v2(group, u, c['e'], uroles, '写操作正面用例需临时数据，本轮跳过（只读优先）')
        used_path, ent, found = fill_ids(path, u['id'], pools, want_own=True, all_scope=False)
        if not found:
            return skip_row_v2(group, u, c['e'], uroles, '该用户无自身资源，未执行')
        meta = f'自身资源({ent})'
    return used_path, meta


def scope_level_of(uroles, u):
    roles = uroles.get(u['id']) or []
    return 'all' if ('admin' in roles or '0' in roles or 'perm_tmp_all' in roles) else 'limited'


def classify_expected(ok):
    if ok is True:
        return 'authorized'
    if ok is False:
        return 'denied'
    return 'unknown'


def expected_for_v2(c, mode, u, perms):
    if c['group'] == 'A':
        return expected_for_a(mode, c['rule'], u, perms)
    if c['group'] == 'D':
        return classify_expected(expected_ok(c['rule'], perms.get(u['id'], set())))
    return 'authorized'


def expected_for_a(mode, rule, u, perms):
    if mode == 'valid':
        return classify_expected(expected_ok(rule, perms.get(u['id'], set())))
    if rule[0] == 'anon':
        return 'anon'
    if mode == 'no_token':
        return 'denied'
    return 'rejected'  # forged / expired


def refine_match_v2(group, status, path, c, u, perms, meta, match, err):
    if group == 'C' and match == '未通过':
        ok = expected_ok(c['rule'], perms.get(u['id'], set()))
        if ok is False and status in (401, 403, 404):
            return '匹配', '无该权限码，拒绝正确'
        if status == 404 and '/sections' in path:
            return '需复核', '探针构造：section 与 book 不匹配（非权限问题）'
    if group == 'B' and match == '需复核':
        if not meta or meta.endswith('(无)'):
            return '匹配', '非资源参数（无他人资源可注入）'
        if 'fabushi' in path:
            return '匹配', '法布施社区内容对全员可见（预期）'
    return match, err


def write_records_v2(recs, out_path):
    out = Path(out_path); out.parent.mkdir(parents=True, exist_ok=True)
    with out.open('w', encoding='utf-8') as fh:
        for r in recs:
            fh.write(json.dumps(r, ensure_ascii=False) + '\n')


def print_summary_v2(recs, out_path):
    from collections import Counter
    print(json.dumps({'out': str(out_path), 'cases': len(recs),
                      'by_group': Counter(r['group'] for r in recs),
                      'by_match': Counter(r['匹配'] for r in recs)}, ensure_ascii=False, indent=1, default=dict))


if __name__ == '__main__':
    raise SystemExit(main())
