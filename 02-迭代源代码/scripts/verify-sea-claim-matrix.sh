#!/usr/bin/env bash
# scripts/verify-sea-claim-matrix.sh — 【全系统测试矩阵·14 公海捞取域】公海捞取真实链路回归(2026-12-05 补齐)
# 口径源: 全系统测试矩阵模板 14 表 + ApprovalService.submit/validateClaimSubmit/approve/reject/transferNode
#         + SeaService.completeClaim + CustomerLifecycleService.applyClaimReset 的真实实现。
# 覆盖(与矩阵 14 表用例号一一对应):
#   SC-01 池可见性: 可见人员看得到池与池内客户; 不可见人员看不到
#   SC-02 池级捞取权限: 池未授权且无 sea:claim 角色码 → 业务码 403「没有公海捞取权限」
#   SC-03 可见范围: 有捞取权但池不可见(非 all 档) → 「您没有该公海池的可见权限，无法捞取」
#   SC-04 不在公海: 私海客户发起捞取 → 「该客户不在公海中」; 三个负例都不动池行
#   SC-05 提交+原子锁定: 单据 claim/reviewing; 恰有一个待审节点且审批人=审批流程配置的审批人; 池行 pending_approval + 锁归申请人
#   SC-06 重复/并发双捞: 他人或本人再提交 → 「该客户已被他人申请捞取，正在审批中」, 锁不转移、不落单
#   SC-07 捞取记录: 本人 claim-records 可见(reviewing), 他人不可见
#   SC-08 自审/非审批人操作: 申请人自批、他人批 → 统一文案拒绝
#   SC-09 节点转交: 非管理员转交 → 403 且节点不变; 管理员(approval:transfer)转给临时审批人 → 节点审批人更新
#   SC-10 驳回释放锁: 整单 rejected + 意见落库; 池行回 available 且 claim_user_id/claim_date 清空; 记录状态 rejected; 客户不动;
#         池内原记录不变(池/原负责人/入库原因/入库时间——Owner 2026-12-05 口径: 驳回后客户留在公海, 保持原记录)
#   SC-11 驳回后他人可再捞: 第二人提交成功(锁归第二人、生成新单)并审批通过
#   SC-12 通过回写: 池行 claimed; 客户 owner=申请人/status=normal/protection=active/claim_date=当天/
#         expire_date=adjust_date=claim_date+customer.adjust.days/approved_extend_days=0/last_invoice_date=NULL; claimed 事件(操作人=申请人, 2026-12-05 Owner 裁决)
#   SC-13 通过后归属与隔离: 新负责人看得到客户, 原申请人看不到; 池内不再 available、对可见人员显示 claimed
#   SC-14 终态守卫: 通过后再通过/驳回 → 拒绝; 已驳回单再驳回 → 拒绝; 已结束的单不能转交
#   SC-15 审计留痕: approve/reject 在 sys_audit_log 留痕(不落=FAIL, 如实登记)
#   SC-16 锁超时释放(运行态, 2026-12-05 补): 过期锁(认领时间早于 sea.claim.lock.days)被到期批释放——池行回 available 且认领字段清空;
#         对应捞取单与待审节点置 rejected; 客户不动; 池内原记录不变; 日志记下这次释放且锁定时间非空
#   SC-17 未超时的锁不受影响(同一次触发的对照组): 池行仍 pending_approval、认领人/认领时间不变; 捞取单仍 reviewing; 节点仍 pending
#     SC-16 经管理员接口 POST /api/system/task/check-expire 触发——等同在测试库上同步跑一次凌晨任务链
#     (到期入海/临期提醒/开票超期提醒/悬挂提醒回收/锁超时释放), 与每天 02:00 自动执行的是同一件事; run 模式会触发它。
# 夹具: pmxs_ 前缀角色/用户/客户 + pmxs-pool 前缀公海池配置与池行(退出清理, 硬删); 临时账号随机口令。
#       角色菜单按权限码从码表取(不写死菜单 id)。不改任何既有公海池配置与审批流程配置——
#       审批人经「管理员转交节点」换成临时审批人。
# 安全: 只打测试环境——地址主机须命中本机/名字含 test|staging|dev/部署 env 的 TEST_HOST/AIGICRM_MATRIX_ALLOWED_HOSTS,
#       且绝不等于 PROD_HOST(部署 env 或 MATRIX_DENY_HOSTS, 判断先于一切放行); 写操作须显式 AIGICRM_MATRIX_ALLOW_MUTATION=1 且模式为 run。
# 用法:
#   preflight(默认): 只校验地址与开关, 不发请求、不写库
#   run:  AIGICRM_MATRIX_ALLOW_MUTATION=1 AIGICRM_MATRIX_BASE_URL=http://<测试服> \
#         AIGI_TEST_USER=<admin 角色账号> AIGI_TEST_PASS=<口令> bash scripts/verify-sea-claim-matrix.sh run
#   --self-test: 离线负例自证(断言函数改坏会红 / 生产地址被拒 / 未开写开关被拦), 不发请求、不连库;
#               SELF_TEST_BREAK=expect_eq|expect_ok|require_test_url|require_mutation 让指定函数失效, 自证必须变红
# 依赖: ssh 别名 aigicrm-test 免密; 服务器 ~/aigicrm/.env 提供 DB_PASSWORD。
# 退出码: 0=全部断言通过; 1=有断言失败; 2=BLOCKED(环境/输入缺失)
set -uo pipefail

MODE="${1:-preflight}"
PASS=0; FAIL=0
ok()  { echo "PASS: $1"; PASS=$((PASS+1)); }
bad() { echo "FAIL: $1"; FAIL=$((FAIL+1)); }
info() { echo "INFO: $1"; }
blocked() { echo "BLOCKED: $1" >&2; exit 2; }
finish() { echo "==> 公海捞取矩阵: PASS=$PASS FAIL=$FAIL"; [ "$FAIL" -eq 0 ]; }

# ---- 断言函数(run 与 --self-test 共用) ----
expect_eq() { # $1=标签 $2=期望 $3=实际
  if [ "${3:-}" = "$2" ]; then ok "$1: $3"; else bad "$1: 期望 '$2', 实际 '${3:-EMPTY/失败}'"; fi
}
expect_in() { # $1=标签 $2=应包含的片段 $3=实际
  case "$3" in *"$2"*) ok "$1";; *) bad "$1: 实际值不含 '$2' (实际: ${3:-EMPTY/失败})";; esac
}
expect_absent() { # $1=标签 $2=不应出现的 id $3=以空格分隔的 id 列表
  case " $3 " in *" $2 "*) bad "$1: 不应出现 $2 (实际: $3)";; *) ok "$1";; esac
}
code_of() { printf '%s' "$1" | awk '{print $2}'; }   # act 输出 "HTTP码 业务码 消息" 的第二列
expect_ok() { # $1=标签 $2=act 输出 → HTTP 200 且业务码 200
  case "$2" in "200 200 "*) ok "$1";; *) bad "$1: 应答 '$2' (期望 200 200)";; esac
}

# ---- 地址与写开关闸门 ----
host_of() { printf '%s' "$1" | sed -E 's#^[a-zA-Z][a-zA-Z0-9+.-]*://##; s#[/?#].*$##; s#^([^@]*@)##; s#:[0-9]+$##'; }
deploy_host() { # $1=变量名 → 只从部署 env 里读这一个主机名(不 source 整个文件, 不碰任何口令)
  [ -f "$HOME/.aigicrm-deploy.env" ] || return 0
  sed -n "s/^$1=//p" "$HOME/.aigicrm-deploy.env" | head -1 | tr -d "\"' \r"
}
require_test_url() { # $1=base url → BLOCKED, 除非命中允许名单; 生产主机显式拒绝(先于其它判断)
  local url="${1:-}" h prod
  [ -n "$url" ] || blocked "AIGICRM_MATRIX_BASE_URL is required"
  h="$(host_of "$url")"
  prod="${MATRIX_DENY_HOSTS:-$(deploy_host PROD_HOST)}"
  case ",$prod," in *",$h,"*) blocked "拒绝生产地址: $h" ;; esac
  case "$h" in *localhost*|*127.0.0.1*|*test*|*staging*|*dev*) return 0 ;; esac
  # MATRIX_TEST_HOSTS / AIGICRM_MATRIX_ALLOWED_HOSTS 一经设置(哪怕为空)就不再回落到部署 env, 便于隔离自证
  case ",${MATRIX_TEST_HOSTS-$(deploy_host TEST_HOST)}," in *",$h,"*) return 0 ;; esac
  case ",${AIGICRM_MATRIX_ALLOWED_HOSTS:-}," in *",$h,"*) return 0 ;; esac
  blocked "非测试地址(既不是本机, 也不是部署 env 的 TEST_HOST, 也不在 AIGICRM_MATRIX_ALLOWED_HOSTS): $h"
}
require_mutation() {
  [ "${AIGICRM_MATRIX_ALLOW_MUTATION:-0}" = "1" ] || blocked "未开写开关: 仅允许在安全的测试环境设 AIGICRM_MATRIX_ALLOW_MUTATION=1"
}

# ---- 离线负例自证: 新增/改动的断言必须先证明"改坏会红" ----
st_eq_green()  { PASS=0; FAIL=0; expect_eq t x x; finish; }
st_eq_red()    { PASS=0; FAIL=0; expect_eq t x y; finish; }
st_eq_empty()  { PASS=0; FAIL=0; expect_eq t x ""; finish; }
st_in_green()  { PASS=0; FAIL=0; expect_in t abc xabcd; finish; }
st_in_red()    { PASS=0; FAIL=0; expect_in t zz abc; finish; }
st_abs_red()   { PASS=0; FAIL=0; expect_absent t 9 "7 9 8"; finish; }
st_ok_green()  { PASS=0; FAIL=0; expect_ok t "200 200 操作成功"; finish; }
st_ok_red()    { PASS=0; FAIL=0; expect_ok t "200 403 没有公海捞取权限"; finish; }
st_url_prod()      { MATRIX_DENY_HOSTS=prod.internal require_test_url http://prod.internal:8080/x; }
st_url_prod_allow(){ MATRIX_DENY_HOSTS=prod.internal AIGICRM_MATRIX_ALLOWED_HOSTS=prod.internal require_test_url http://prod.internal; }
st_url_unknown()   { MATRIX_DENY_HOSTS=prod.internal MATRIX_TEST_HOSTS= AIGICRM_MATRIX_ALLOWED_HOSTS= require_test_url http://10.9.9.9; }
st_url_testhost()  { MATRIX_DENY_HOSTS=prod.internal MATRIX_TEST_HOSTS=10.0.0.9 AIGICRM_MATRIX_ALLOWED_HOSTS= require_test_url http://10.0.0.9:8080; }
st_url_name()      { MATRIX_DENY_HOSTS=prod.internal MATRIX_TEST_HOSTS= AIGICRM_MATRIX_ALLOWED_HOSTS= require_test_url https://crm-test.example.com; }
st_url_userinfo()  { MATRIX_DENY_HOSTS=prod.internal MATRIX_TEST_HOSTS=10.0.0.9 AIGICRM_MATRIX_ALLOWED_HOSTS= require_test_url "http://u:p@10.0.0.9:8080/api?x=1"; }
st_url_empty()     { require_test_url ""; }
st_mut_off()       { AIGICRM_MATRIX_ALLOW_MUTATION=0 require_mutation; }
st_mut_unset()     { unset AIGICRM_MATRIX_ALLOW_MUTATION; require_mutation; }
st_mut_on()        { AIGICRM_MATRIX_ALLOW_MUTATION=1 require_mutation; }
self_test() {
  local sp=0 sf=0 out rc
  probe() { # $1=说明 $2=期望输出片段 $3=期望退出码 $4=探针函数
    out="$("$4" 2>&1)"; rc=$?
    if [ "$rc" = "$3" ] && { [ -z "$2" ] || printf '%s' "$out" | grep -q -F -- "$2"; }; then sp=$((sp+1)); echo "PASS: $1"
    else sf=$((sf+1)); echo "FAIL: $1 (rc=$rc 期望 $3; 输出: $(printf '%s' "$out" | tr '\n' ' ' | cut -c1-170))"; fi
  }
  # 正向对照(必须先为绿, 否则本轮自证作废)
  probe "对照组: expect_eq 相等时 PASS 且退出 0" "PASS: t: x" 0 st_eq_green
  probe "对照组: expect_in 命中时 PASS" "PASS: t" 0 st_in_green
  probe "对照组: expect_ok 对 200/200 放行" "PASS: t" 0 st_ok_green
  # 负例: 断言必须会红
  probe "expect_eq 不等时 FAIL 且退出 1" "FAIL: t: 期望 'x', 实际 'y'" 1 st_eq_red
  probe "expect_eq 实际为空时 FAIL" "实际 'EMPTY/失败'" 1 st_eq_empty
  probe "expect_in 未命中时 FAIL" "FAIL: t: 实际值不含" 1 st_in_red
  probe "expect_absent 出现时 FAIL" "FAIL: t: 不应出现 9" 1 st_abs_red
  probe "expect_ok 对业务码非 200 的应答报 FAIL" "FAIL: t: 应答 '200 403" 1 st_ok_red
  # 地址闸门
  probe "地址闸门: 生产主机被拒" "拒绝生产地址" 2 st_url_prod
  probe "地址闸门: 生产主机即使写进允许名单也被拒" "拒绝生产地址" 2 st_url_prod_allow
  probe "地址闸门: 不认识的地址被拒" "非测试地址" 2 st_url_unknown
  probe "地址闸门: TEST_HOST 放行" "" 0 st_url_testhost
  probe "地址闸门: 名字含 test 的主机放行" "" 0 st_url_name
  probe "地址闸门: 带 userinfo/端口/路径/查询串时取的是主机" "" 0 st_url_userinfo
  probe "地址闸门: 空地址 BLOCKED" "is required" 2 st_url_empty
  # 写开关
  probe "写开关: 显式关闭时 BLOCKED" "未开写开关" 2 st_mut_off
  probe "写开关: 未设置时 BLOCKED" "未开写开关" 2 st_mut_unset
  probe "写开关: 显式开启放行" "" 0 st_mut_on
  echo "==> 公海捞取矩阵 自证: PASS=$sp FAIL=$sf"
  [ "$sf" -eq 0 ]
}
# 自证的自证(只在 --self-test 下生效): SELF_TEST_BREAK=<函数名> 让指定函数失效, 自证必须变红——证明自证不是空转。
self_test_break_hook() {
  case "${SELF_TEST_BREAK:-}" in
    "") ;;
    expect_eq) expect_eq() { ok "$1"; } ;;
    expect_ok) expect_ok() { ok "$1"; } ;;
    require_test_url) require_test_url() { [ -n "${1:-}" ] || blocked "AIGICRM_MATRIX_BASE_URL is required"; } ;;
    require_mutation) require_mutation() { :; } ;;
    *) echo "SELF_TEST_BREAK 只支持 expect_eq|expect_ok|require_test_url|require_mutation" >&2; exit 2 ;;
  esac
}

case "$MODE" in
--self-test) self_test_break_hook; self_test; exit $? ;;
preflight|run) ;;
*) echo "用法: verify-sea-claim-matrix.sh [preflight|run|--self-test]" >&2; exit 2 ;;
esac

BASE="${AIGICRM_MATRIX_BASE_URL:-${AIGI_BASE_URL:-}}"
require_test_url "$BASE"
if [ "$MODE" = "preflight" ]; then
  # preflight: 只校验, 不发请求
  [ "${AIGICRM_MATRIX_ALLOW_MUTATION:-0}" = "1" ] || blocked "preflight 通过(测试地址 $BASE), 但未开写开关; 仅在安全的测试环境设 AIGICRM_MATRIX_ALLOW_MUTATION=1 后以 run 模式执行"
  [ -n "${AIGI_TEST_PASS:-}" ] || blocked "run 模式需要 admin 角色账号: AIGI_TEST_USER / AIGI_TEST_PASS(经环境注入, 脚本无默认口令)"
  echo "PASS: 测试地址与写开关就绪, 可以 run。夹具全部自建(pmxs_ 前缀), 退出即清。"
  exit 0
fi
require_mutation
API_USER="${AIGI_TEST_USER:-admin}"
API_PASS="${AIGI_TEST_PASS:?run 模式缺少 AIGI_TEST_PASS}"
[ -n "$API_PASS" ] || blocked "AIGI_TEST_PASS 为空"

db() {
  printf 'SET NAMES utf8mb4;\n%s\n' "$1" \
    | ssh aigicrm-test 'set -a; . ~/aigicrm/.env; docker exec -e MYSQL_PWD="$DB_PASSWORD" -i shared-mysql mysql -uroot -N -B "$DB_NAME"'
}
login_token() { # $1=用户名 $2=口令 → token(空=失败); 口令只进请求体(经 stdin), 不进命令行
  LOGIN_U="$1" LOGIN_P="$2" python3 -c 'import json,os,sys; sys.stdout.write(json.dumps({"username": os.environ["LOGIN_U"], "password": os.environ["LOGIN_P"]}))' \
    | curl -s -m 15 -X POST "$BASE/api/auth/login" -H "Origin: $BASE" -H 'Content-Type: application/json' --data-binary @- \
    | python3 -c 'import json,sys
try:
    d=json.load(sys.stdin); print((d.get("data") or {}).get("token") or "")
except Exception: print("")'
}
act() { # $1=token $2=路径 $3=body(json或空) [$4=方法,缺省 POST] → 输出 "HTTP码 业务码 消息"; 慢接口用 ACT_MAX_TIME 放宽超时(秒, 缺省 20)
  local m="${4:-POST}" t="${ACT_MAX_TIME:-20}"
  { [ -n "${3:-}" ] && printf '%s' "$3" || true; } | curl -s -m "$t" -X "$m" "$BASE$2" -H "Authorization: Bearer $1" -H "Origin: $BASE" -H 'Content-Type: application/json' \
    --data-binary @- -w '\n%{http_code}' | python3 -c 'import json,sys
raw=sys.stdin.read(); body,code=raw.rsplit("\n",1)
try:
    j=json.loads(body) if body.strip() else {}; print(code, j.get("code"), (j.get("message") or "")[:70])
except Exception: print(code, "-", body[:70].replace("\n"," "))'
}
get_body() { # $1=token $2=路径 → 响应体
  curl -s -m 20 "$BASE$2" -H "Authorization: Bearer $1" -H "Origin: $BASE"
}
ids_in() { # $1=字段名(缺省 id); stdin=响应体 → data.records(或 data 本身是列表)里该字段, 空格分隔。公海列表是池行, 要取 customerId
  python3 -c 'import json,sys
field = sys.argv[1]
try:
    d=json.load(sys.stdin).get("data")
    rows = d.get("records") if isinstance(d, dict) else d
    print(" ".join(str(r.get(field)) for r in (rows or []) if isinstance(r, dict) and r.get(field) is not None))
except Exception: print("")' "${1:-id}"
}
status_of_record() { # $1=响应体 $2=记录 id → 该记录的 status(没有则空)
  printf '%s' "$1" | python3 -c 'import json,sys
want=sys.argv[1]
try:
    d=json.load(sys.stdin).get("data") or {}
    for r in d.get("records") or []:
        if str(r.get("id")) == want: print(r.get("status") or ""); break
except Exception: pass' "$2"
}

TS="$(date +%s)"
TMP_PW="PMxs${TS}${RANDOM}${RANDOM}"
HASH=$(PM_PW="$TMP_PW" python3 -c 'import bcrypt,os; print(bcrypt.hashpw(os.environ["PM_PW"].encode(), bcrypt.gensalt(10, prefix=b"2a")).decode())')
U_A="pmxs_a$TS"; U_B="pmxs_b$TS"; U_X="pmxs_x$TS"; U_V="pmxs_v$TS"; U_P="pmxs_p$TS"
ROLE_CODE="pmxs_role$TS"; POOL_NAME="pmxs-pool$TS"; C1_NAME="pmxs-c1-$TS"; C2_NAME="pmxs-c2-$TS"

cleanup() {
  # 【2026-12-10】夹具账号在库里存在期间, 组织/岗位/规则的全局改动会给它们补上任职行(派生表 sys_employment); 删账号不删任职行, 所以放在删账号之前
  db "DELETE n FROM biz_approval_node n JOIN biz_approval a ON a.id=n.approval_id WHERE a.applicant_id IN (SELECT id FROM sys_user WHERE username LIKE 'pmxs\_%');
      DELETE FROM biz_approval WHERE applicant_id IN (SELECT id FROM sys_user WHERE username LIKE 'pmxs\_%');
      DELETE FROM biz_sea_pool WHERE customer_id IN (SELECT id FROM biz_customer WHERE customer_name LIKE 'pmxs-c%');
      DELETE FROM biz_customer_event WHERE customer_id IN (SELECT id FROM biz_customer WHERE customer_name LIKE 'pmxs-c%');
      DELETE FROM biz_customer WHERE customer_name LIKE 'pmxs-c%';
      DELETE FROM biz_sea_config WHERE pool_name LIKE 'pmxs-pool%';
      DELETE FROM sys_user_role WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE 'pmxs\_%');
      DELETE FROM sys_employment WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE 'pmxs\_%');
      DELETE FROM sys_user WHERE username LIKE 'pmxs\_%';
      DELETE FROM sys_role_menu WHERE role_id IN (SELECT id FROM sys_role WHERE role_code LIKE 'pmxs\_role%');
      DELETE FROM sys_perm_grant WHERE subject_type='ROLE' AND subject_id LIKE 'pmxs\_role%';
      DELETE FROM sys_role WHERE role_code LIKE 'pmxs\_role%';" >/dev/null
}
trap cleanup EXIT
cleanup
LEFT="$(db "SELECT (SELECT COUNT(*) FROM sys_user WHERE username LIKE 'pmxs\_%') + (SELECT COUNT(*) FROM biz_sea_config WHERE pool_name LIKE 'pmxs-pool%') + (SELECT COUNT(*) FROM sys_role WHERE role_code LIKE 'pmxs\_role%') + (SELECT COUNT(*) FROM biz_customer WHERE customer_name LIKE 'pmxs-c%');" | tail -1)"
[ "${LEFT:-1}" = "0" ] || { bad "夹具前置: 上次残留未清干净(残留 ${LEFT:-?} 行), 不在脏数据上跑"; finish; exit 1; }

G1_DEPT=$(db "SELECT id FROM sys_dept WHERE group_id=1 AND parent_id=0 AND status=1 ORDER BY id LIMIT 1" | tail -1)
ID_ADM=$(db "SELECT id FROM sys_user WHERE username='$API_USER' AND deleted=0" | tail -1)
[ -n "$G1_DEPT" ] && [ -n "$ID_ADM" ] || { bad "夹具前置: 取不到根部门或管理员账号 $API_USER"; finish; exit 1; }
# 夹具角色: 按权限码从码表取全部菜单行(不写死菜单 id)——审批 查看/通过/驳回 + 公海查看 + 客户查看; data_scope=self(非 all)
db "INSERT INTO sys_role (group_id, role_name, role_code, description, data_scope, status) VALUES (1,'公海捞取矩阵','$ROLE_CODE','矩阵14域夹具,即删','self',1);" >/dev/null
RID=$(db "SELECT id FROM sys_role WHERE role_code='$ROLE_CODE'" | tail -1)
db "INSERT INTO sys_role_menu (role_id, menu_id) SELECT $RID, id FROM sys_menu WHERE status=1 AND permission IN ('approval:view','approval:approve','approval:reject','sea:view','customer:view');" >/dev/null
NBOUND=$(db "SELECT COUNT(*) FROM sys_role_menu WHERE role_id=$RID" | tail -1)
[ "${NBOUND:-0}" -ge 5 ] || { bad "夹具角色菜单绑定不足($NBOUND 行, 期望≥5): 码表里找不到所需权限码"; finish; exit 1; }
# 【PERM-CENTER-UNIFY-DELTA-20261228】权限中心单一化：数据范围唯一来源 sys_perm_grant（旧 sys_role.data_scope / role_perm_scope 不再反推新轨范围）
db "INSERT INTO sys_perm_grant (tenant_id, subject_type, subject_id, action_code, scope_type, anchor, effect) VALUES
    (1,'ROLE','$ROLE_CODE','approval:view','SELF','OWNER','ALLOW'),
    (1,'ROLE','$ROLE_CODE','sea:view','SELF','OWNER','ALLOW'),
    (1,'ROLE','$ROLE_CODE','customer:view','SELF','OWNER','ALLOW');" >/dev/null
# 五个用户: A/B=申请人, X=可见但无池级捞取权, V=有捞取权但池不可见, P=临时审批人
for U in "$U_A" "$U_B" "$U_X" "$U_V" "$U_P"; do
  db "INSERT INTO sys_user (username, password, real_name, status, pwd_reset_required, org_id, dept_id) VALUES ('$U','$HASH','$U',1,0,$G1_DEPT,$G1_DEPT);
      INSERT INTO sys_user_role (user_id, role_id) VALUES ((SELECT id FROM sys_user WHERE username='$U'), $RID);" >/dev/null
done
ID_A=$(db "SELECT id FROM sys_user WHERE username='$U_A'" | tail -1)
ID_B=$(db "SELECT id FROM sys_user WHERE username='$U_B'" | tail -1)
ID_X=$(db "SELECT id FROM sys_user WHERE username='$U_X'" | tail -1)
ID_V=$(db "SELECT id FROM sys_user WHERE username='$U_V'" | tail -1)
ID_P=$(db "SELECT id FROM sys_user WHERE username='$U_P'" | tail -1)
[ -n "$ID_A" ] && [ -n "$ID_B" ] && [ -n "$ID_X" ] && [ -n "$ID_V" ] && [ -n "$ID_P" ] || { bad "夹具用户创建失败"; finish; exit 1; }
# 公海池配置: 可见人员 A/B/X; 捞取人员 A/B/V(不含 X → SC-02; 含 V 但 V 不可见 → SC-03)
db "INSERT INTO biz_sea_config (pool_name, visible_dept_ids, visible_user_ids, claim_dept_ids, claim_user_ids, status, sort_order, deleted, tenant_id)
    VALUES ('$POOL_NAME','','$ID_A,$ID_B,$ID_X','','$ID_A,$ID_B,$ID_V',1,999,0,1);" >/dev/null
POOL_ID=$(db "SELECT id FROM biz_sea_config WHERE pool_name='$POOL_NAME'" | tail -1)
[ -n "$POOL_ID" ] || { bad "夹具公海池创建失败"; finish; exit 1; }
# 客户: C1 在池内(status=sea, 与 addToSea 入池后的口径一致); C2 私海(不在池内)
db "INSERT INTO biz_customer (customer_name, customer_code, tenant_id, owner_id, status, protection_status, deleted, created_at) VALUES
      ('$C1_NAME','PMXS1-$TS',1,$ID_ADM,'sea','expired',0,NOW()),
      ('$C2_NAME','PMXS2-$TS',1,$ID_A,'normal','active',0,NOW());
    INSERT INTO biz_sea_pool (tenant_id, customer_id, original_owner_id, enter_reason, enter_date, status, pool_id) VALUES (1,(SELECT id FROM biz_customer WHERE customer_name='$C1_NAME' AND deleted=0 LIMIT 1),$ID_ADM,'manual',DATE_SUB(NOW(), INTERVAL 10 DAY),'available',$POOL_ID);" >/dev/null
CID1=$(db "SELECT id FROM biz_customer WHERE customer_name='$C1_NAME'" | tail -1)
CID2=$(db "SELECT id FROM biz_customer WHERE customer_name='$C2_NAME'" | tail -1)
[ -n "$CID1" ] && [ -n "$CID2" ] || { bad "夹具客户创建失败"; finish; exit 1; }
ADJUST_DAYS=$(db "SELECT config_value FROM sys_config WHERE config_key='customer.adjust.days'" | tail -1 | tr -d '[:space:]')
case "$ADJUST_DAYS" in ''|*[!0-9]*) ADJUST_DAYS=180 ;; esac
CFG_APPROVER=$(db "SELECT approver_ids FROM biz_approval_config WHERE flow_type='claim' AND status=1 ORDER BY sort_order, id LIMIT 1" | tail -1 | tr -d '[] ' | cut -d, -f1)

T_ADM=$(login_token "$API_USER" "$API_PASS"); T_A=$(login_token "$U_A" "$TMP_PW"); T_B=$(login_token "$U_B" "$TMP_PW")
T_X=$(login_token "$U_X" "$TMP_PW"); T_V=$(login_token "$U_V" "$TMP_PW"); T_P=$(login_token "$U_P" "$TMP_PW")
if [ -n "$T_ADM" ] && [ -n "$T_A" ] && [ -n "$T_B" ] && [ -n "$T_X" ] && [ -n "$T_V" ] && [ -n "$T_P" ]; then ok "夹具: 六账号登录(管理员 + 申请人×2 + 无捞取权 + 不可见 + 审批人), 池级配置就位"
else bad "夹具登录失败"; finish; exit 1; fi

pool_state_of() { # $1=customer id → "status|claim_user_id|有无claim_date"(最近一条池行)
  db "SELECT CONCAT(IFNULL(status,'-'),'|',IFNULL(claim_user_id,'NULL'),'|',IFNULL(claim_date,'NULL') <> 'NULL') FROM biz_sea_pool WHERE customer_id=$1 ORDER BY id DESC LIMIT 1" | tail -1
}
pool_state() { pool_state_of "$CID1"; }
pool_record() { # $1=customer id → "pool_id|original_owner_id|enter_reason|enter_date": 释放锁不该动这些(Owner 2026-12-05: 驳回后保持原记录)
  db "SELECT CONCAT(IFNULL(pool_id,'-'),'|',IFNULL(original_owner_id,'-'),'|',IFNULL(enter_reason,'-'),'|',IFNULL(enter_date,'-')) FROM biz_sea_pool WHERE customer_id=$1 ORDER BY id DESC LIMIT 1" | tail -1
}
claim_date_of() { # $1=customer id → 该池行的认领时间原值
  db "SELECT IFNULL(claim_date,'NULL') FROM biz_sea_pool WHERE customer_id=$1 ORDER BY id DESC LIMIT 1" | tail -1
}
backend_log_lines() { # $1=片段 [$2=since, 缺省 5m] → 后端容器日志里含该片段的行(可能多行); 依赖测试服上的容器名 ycmn-backend
  ssh aigicrm-test "docker logs --since '${2:-5m}' ycmn-backend 2>&1" | grep -F -- "$1"
}
claim_body() { printf '{"type":"claim","customerId":"%s"}' "$1"; }
latest_approval() { db "SELECT id FROM biz_approval WHERE applicant_id=$1 AND customer_id=$CID1 ORDER BY id DESC LIMIT 1" | tail -1; }
node_of() { # $1=approval id → "nodeId:approverId:status" 列表
  db "SELECT CONCAT(id,':',IFNULL(approver_id,'-'),':',status) FROM biz_approval_node WHERE approval_id=$1 ORDER BY node_order, id" | tr '\n' ' '
}

# 池内原记录的基线: 在任何捞取动作之前取, SC-10 驳回释放后必须一字不差
REC1="$(pool_record "$CID1")"

# ---- SC-01 池可见性 ----
VIS_A="$(get_body "$T_A" /api/sea/configs/visible | ids_in)"
case " $VIS_A " in *" $POOL_ID "*) ok "SC-01 可见人员: 池选择器里有本池";; *) bad "SC-01 可见人员的池选择器里没有本池(实际: $VIS_A)";; esac
LIST_A="$(get_body "$T_A" "/api/sea/list?poolId=$POOL_ID&status=available&current=1&size=200" | ids_in customerId)"
case " $LIST_A " in *" $CID1 "*) ok "SC-01 可见人员: 公海列表看得到池内客户";; *) bad "SC-01 可见人员的公海列表里没有池内客户(实际客户: $LIST_A)";; esac
VIS_V="$(get_body "$T_V" /api/sea/configs/visible | ids_in)"
LIST_V="$(get_body "$T_V" "/api/sea/list?poolId=$POOL_ID&status=available&current=1&size=200" | ids_in customerId)"
expect_absent "SC-01 不可见人员: 池选择器里没有本池" "$POOL_ID" "$VIS_V"
expect_absent "SC-01 不可见人员: 公海列表里看不到池内客户" "$CID1" "$LIST_V"

# ---- SC-02 池级捞取权限 ----
R=$(act "$T_X" /api/approval/submit "$(claim_body "$CID1")")
expect_eq "SC-02 无池级捞取权且无 sea:claim: 业务码 403" "403" "$(code_of "$R")"
expect_in "SC-02 提示「没有公海捞取权限」" "没有公海捞取权限" "$R"
# ---- SC-03 可见范围 ----
R=$(act "$T_V" /api/approval/submit "$(claim_body "$CID1")")
expect_in "SC-03 有捞取权但池不可见: 「您没有该公海池的可见权限，无法捞取」" "您没有该公海池的可见权限，无法捞取" "$R"
# ---- SC-04 不在公海 ----
R=$(act "$T_A" /api/approval/submit "$(claim_body "$CID2")")
expect_in "SC-04 私海客户发起捞取: 「该客户不在公海中」" "该客户不在公海中" "$R"
expect_eq "SC-04 三个负例都没动池行" "available|NULL|0" "$(pool_state)"

# ---- SC-05 提交 + 原子锁定 ----
R=$(act "$T_A" /api/approval/submit "$(claim_body "$CID1")")
expect_ok "SC-05 A 提交捞取: 200" "$R"
AP1=$(latest_approval "$ID_A")
ST=$(db "SELECT CONCAT(approval_type,'|',status,'|',customer_id) FROM biz_approval WHERE id=$AP1" | tail -1)
expect_eq "SC-05 单据: claim/reviewing/客户=C1" "claim|reviewing|$CID1" "$ST"
expect_eq "SC-05 池行: pending_approval + 锁归 A + 有锁定时间" "pending_approval|$ID_A|1" "$(pool_state)"
NPEND=$(db "SELECT COUNT(*) FROM biz_approval_node WHERE approval_id=$AP1 AND status='pending'" | tail -1)
expect_eq "SC-05 节点: 恰有一个待审节点" "1" "$NPEND"
NS=$(node_of "$AP1")
NODE1="$(db "SELECT id FROM biz_approval_node WHERE approval_id=$AP1 ORDER BY node_order, id LIMIT 1" | tail -1)"
if [ -n "$CFG_APPROVER" ]; then
  expect_in "SC-05 节点审批人 = 审批流程配置的审批人(配置驱动)" "$NODE1:$CFG_APPROVER:pending" "$NS"
else
  info "SC-05 捞取无启用的流程配置(走旧版直属领导/角色兜底), 不比对具体审批人; 节点: $NS"
fi

# ---- SC-06 重复/并发双捞 ----
R=$(act "$T_B" /api/approval/submit "$(claim_body "$CID1")")
expect_in "SC-06 他人(B)再提交: 「已被他人申请捞取」" "该客户已被他人申请捞取，正在审批中" "$R"
R=$(act "$T_A" /api/approval/submit "$(claim_body "$CID1")")
expect_in "SC-06 本人(A)重复提交: 「已被他人申请捞取」" "该客户已被他人申请捞取，正在审批中" "$R"
expect_eq "SC-06 锁不转移: 仍是 A" "pending_approval|$ID_A|1" "$(pool_state)"
NB=$(db "SELECT COUNT(*) FROM biz_approval WHERE approval_type='claim' AND customer_id=$CID1 AND applicant_id<>$ID_A" | tail -1)
expect_eq "SC-06 被拒的提交没有落单" "0" "$NB"

# ---- SC-07 捞取记录 ----
REC_A="$(get_body "$T_A" "/api/sea/claim-records?current=1&size=50")"
expect_eq "SC-07 A 的捞取记录里有本单且为 reviewing" "reviewing" "$(status_of_record "$REC_A" "$AP1")"
REC_B="$(get_body "$T_B" "/api/sea/claim-records?current=1&size=50" | ids_in)"
expect_absent "SC-07 B 的捞取记录里看不到 A 的申请" "$AP1" "$REC_B"

# ---- SC-08 自审 / 非审批人 ----
R=$(act "$T_A" "/api/approval/$AP1/approve")
case "$R" in *"资源不存在或无权访问"*|*"申请人不能审批自己"*) ok "SC-08 申请人自批: 拒绝($R)";; *) bad "SC-08 申请人自批未拦: $R";; esac
R=$(act "$T_B" "/api/approval/$AP1/approve")
expect_in "SC-08 非审批人(B)操作: 统一文案拒绝" "资源不存在或无权访问" "$R"

# ---- SC-09 节点转交 ----
R=$(act "$T_A" "/api/approval/$AP1/nodes/$NODE1/transfer" "{\"newApproverId\":$ID_P}" PUT)
expect_eq "SC-09 非管理员转交: 业务码 403" "403" "$(code_of "$R")"
# 这里必须重新读库: 断言若拿 SC-05 时的旧值比自己, 被拒的转交其实改了节点也发现不了
if [ -n "$CFG_APPROVER" ]; then
  expect_in "SC-09 被拒的转交不改节点" "$NODE1:$CFG_APPROVER:pending" "$(node_of "$AP1") "
fi
R=$(act "$T_ADM" "/api/approval/$AP1/nodes/$NODE1/transfer" "{\"newApproverId\":$ID_P}" PUT)
expect_ok "SC-09 管理员转交给临时审批人: 200" "$R"
expect_in "SC-09 节点审批人已更新" "$NODE1:$ID_P:pending" "$(node_of "$AP1") "

# ---- SC-10 驳回释放锁 ----
R=$(act "$T_P" "/api/approval/$AP1/reject" '{"comment":"SC-10 材料不足驳回"}')
expect_ok "SC-10 审批人驳回: 200" "$R"
expect_eq "SC-10 整单: rejected" "rejected" "$(db "SELECT status FROM biz_approval WHERE id=$AP1" | tail -1)"
expect_eq "SC-10 池行释放: available 且 claim_user_id/claim_date 清空" "available|NULL|0" "$(pool_state)"
CM=$(db "SELECT IFNULL(comment,'') FROM biz_approval_node WHERE approval_id=$AP1 AND action='reject' ORDER BY id DESC LIMIT 1" | tail -1)
expect_in "SC-10 驳回意见落库" "材料不足驳回" "$CM"
REC_A="$(get_body "$T_A" "/api/sea/claim-records?current=1&size=50")"
expect_eq "SC-10 A 的捞取记录状态: rejected" "rejected" "$(status_of_record "$REC_A" "$AP1")"
CUST=$(db "SELECT CONCAT(owner_id,'|',status) FROM biz_customer WHERE id=$CID1" | tail -1)
expect_eq "SC-10 驳回不改客户归属/状态" "$ID_ADM|sea" "$CUST"
expect_eq "SC-10 驳回后客户仍在公海且池内原记录不变(池/原负责人/入库原因/入库时间)" "$REC1" "$(pool_record "$CID1")"

# ---- SC-11 驳回后他人可再捞 ----
R=$(act "$T_B" /api/approval/submit "$(claim_body "$CID1")")
expect_ok "SC-11 B 提交捞取: 200" "$R"
AP2=$(latest_approval "$ID_B")
expect_eq "SC-11 锁归 B" "pending_approval|$ID_B|1" "$(pool_state)"
if [ -n "$AP2" ] && [ "$AP2" != "$AP1" ]; then ok "SC-11 生成新单 $AP2(与被驳回的 $AP1 不同)"; else bad "SC-11 新单异常: AP1=$AP1 AP2=$AP2"; fi
NODE2="$(db "SELECT id FROM biz_approval_node WHERE approval_id=$AP2 ORDER BY node_order, id LIMIT 1" | tail -1)"
R=$(act "$T_ADM" "/api/approval/$AP2/nodes/$NODE2/transfer" "{\"newApproverId\":$ID_P}" PUT)
expect_ok "SC-11 管理员转交: 200" "$R"
R=$(act "$T_P" "/api/approval/$AP2/approve" '{"comment":"SC-11 同意捞取"}')
expect_ok "SC-11 审批人通过: 200" "$R"
expect_eq "SC-11 整单: approved" "approved" "$(db "SELECT status FROM biz_approval WHERE id=$AP2" | tail -1)"

# ---- SC-12 通过回写 ----
expect_eq "SC-12 池行: claimed + 捞取人=B + 有捞取时间" "claimed|$ID_B|1" "$(pool_state)"
CUST=$(db "SELECT CONCAT(owner_id,'|',status,'|',IFNULL(protection_status,'-'),'|',claim_date,'|',IFNULL(expire_date,'-'),'|',IFNULL(adjust_date,'-'),'|',IFNULL(approved_extend_days,'-'),'|',IFNULL(last_invoice_date,'NULL')) FROM biz_customer WHERE id=$CID1" | tail -1)
expect_in "SC-12 客户归属: owner=B, status=normal, protection=active" "$ID_B|normal|active|" "$CUST"
CL="${CUST#*active|}"; CD="${CL%%|*}"
expect_eq "SC-12 claim_date=当天(库日期)" "$(db 'SELECT CURDATE()' | tail -1)" "$CD"
EXPIRE_EXPECT="$(db "SELECT DATE_ADD('$CD', INTERVAL $ADJUST_DAYS DAY)" | tail -1)"
expect_in "SC-12 expire_date = adjust_date = claim_date + $ADJUST_DAYS, 已批延期清零, 最近开票日置空" "|$EXPIRE_EXPECT|$EXPIRE_EXPECT|0|NULL" "$CUST"
EV=$(db "SELECT CONCAT(COUNT(*),'|',IFNULL(MAX(created_by),'-'),'|',IFNULL(MAX(event_type),'-')) FROM biz_customer_event WHERE customer_id=$CID1 AND event_type='claimed'" | tail -1)
expect_eq "SC-12 claimed 事件: 落库且操作人=申请人(新负责人, 2026-12-05 Owner 裁决)" "1|$ID_B|claimed" "$EV"

# ---- SC-13 通过后归属与隔离 ----
OWN_B="$(get_body "$T_B" "/api/customer/list?current=1&size=50&keyword=pmxs-c1" | ids_in)"
case " $OWN_B " in *" $CID1 "*) ok "SC-13 新负责人(B)看得到客户";; *) bad "SC-13 新负责人看不到客户(实际: $OWN_B)";; esac
OWN_A="$(get_body "$T_A" "/api/customer/list?current=1&size=50&keyword=pmxs-c1" | ids_in)"
expect_absent "SC-13 原申请人(A)看不到客户" "$CID1" "$OWN_A"
LIST_A="$(get_body "$T_A" "/api/sea/list?poolId=$POOL_ID&status=available&current=1&size=200" | ids_in customerId)"
expect_absent "SC-13 池内不再 available" "$CID1" "$LIST_A"
LIST_B="$(get_body "$T_B" "/api/sea/list?poolId=$POOL_ID&status=claimed&current=1&size=200" | ids_in customerId)"
case " $LIST_B " in *" $CID1 "*) ok "SC-13 池内对可见人员显示 claimed";; *) bad "SC-13 池内 claimed 列表里没有该客户(实际: $LIST_B)";; esac

# ---- SC-14 终态守卫 ----
R=$(act "$T_P" "/api/approval/$AP2/approve")
expect_in "SC-14 已通过的单再通过: 拒绝" "资源不存在或无权访问" "$R"
R=$(act "$T_P" "/api/approval/$AP2/reject" '{"comment":"事后驳回"}')
expect_in "SC-14 已通过的单再驳回: 拒绝(防反向翻转)" "资源不存在或无权访问" "$R"
R=$(act "$T_P" "/api/approval/$AP1/reject" '{"comment":"重复驳回"}')
expect_in "SC-14 已驳回的单再驳回: 拒绝" "资源不存在或无权访问" "$R"
R=$(act "$T_ADM" "/api/approval/$AP2/nodes/$NODE2/transfer" "{\"newApproverId\":$ID_P}" PUT)
expect_in "SC-14 已结束的单不能转交" "审批不存在或已结束" "$R"
expect_eq "SC-14 终态后池行不变" "claimed|$ID_B|1" "$(pool_state)"

# ---- SC-15 审计留痕(不落=FAIL, 如实登记) ----
LOG1=$(db "SELECT COUNT(*) FROM sys_audit_log WHERE created_at > NOW() - INTERVAL 30 MINUTE AND (actor_username='$U_P' OR detail LIKE '%pmxs%')" | tail -1)
if [ "${LOG1:-0}" -ge 1 ] 2>/dev/null; then ok "SC-15 审批动作留痕(audit=$LOG1)"; else bad "SC-15 approve/reject 无任何审计留痕——登记问题单"; fi

# ---- SC-16 / SC-17 锁超时释放(运行态) ----
# 放在最后: 触发到期批会跑整条凌晨任务链, 夹具里不能留有会被它改动的数据(此时 C1 已 claimed、C2 在私海且无到期日)。
LOCK_DAYS=$(db "SELECT config_value FROM sys_config WHERE config_key='sea.claim.lock.days'" | tail -1 | tr -d '[:space:]')
case "$LOCK_DAYS" in ''|*[!0-9]*) LOCK_DAYS=3 ;; esac
if [ "$LOCK_DAYS" = "0" ]; then
  blocked "SC-16/SC-17 BLOCKED: 测试服 sea.claim.lock.days=0(锁超时释放未启用), 无法在运行态验证——环境缺失记 BLOCKED, 不算 PASS"
fi
  C3_NAME="pmxs-c3-$TS"; C4_NAME="pmxs-c4-$TS"
  db "INSERT INTO biz_customer (customer_name, customer_code, tenant_id, owner_id, status, protection_status, deleted, created_at) VALUES
        ('$C3_NAME','PMXS3-$TS',1,$ID_ADM,'sea','expired',0,NOW()),
        ('$C4_NAME','PMXS4-$TS',1,$ID_ADM,'sea','expired',0,NOW());
      INSERT INTO biz_sea_pool (tenant_id, customer_id, original_owner_id, enter_reason, enter_date, status, pool_id)
        SELECT 1, c.id, $ID_ADM, '保护期满', DATE_SUB(NOW(), INTERVAL 10 DAY), 'available', $POOL_ID FROM biz_customer c
        WHERE c.customer_name IN ('$C3_NAME','$C4_NAME') AND c.deleted=0;" >/dev/null
  CID3=$(db "SELECT id FROM biz_customer WHERE customer_name='$C3_NAME'" | tail -1)
  CID4=$(db "SELECT id FROM biz_customer WHERE customer_name='$C4_NAME'" | tail -1)
  [ -n "$CID3" ] && [ -n "$CID4" ] || { bad "SC-16 夹具客户 C3/C4 创建失败"; finish; exit 1; }
  # 两把在途的锁都走真实接口提交(单据/节点/锁定时间都由接口写), 只把 C3 的认领时间回拨成"过期"
  R=$(act "$T_A" /api/approval/submit "$(claim_body "$CID3")")
  expect_ok "SC-16 A 对 C3 提交捞取: 200" "$R"
  AP3=$(db "SELECT id FROM biz_approval WHERE applicant_id=$ID_A AND customer_id=$CID3 ORDER BY id DESC LIMIT 1" | tail -1)
  R=$(act "$T_B" /api/approval/submit "$(claim_body "$CID4")")
  expect_ok "SC-17 B 对 C4 提交捞取: 200" "$R"
  AP4=$(db "SELECT id FROM biz_approval WHERE applicant_id=$ID_B AND customer_id=$CID4 ORDER BY id DESC LIMIT 1" | tail -1)
  [ -n "$AP3" ] && [ -n "$AP4" ] || { bad "SC-16/17 夹具单据创建失败(AP3=$AP3 AP4=$AP4)"; finish; exit 1; }
  REC3="$(pool_record "$CID3")"
  db "UPDATE biz_sea_pool SET claim_date = DATE_SUB(NOW(), INTERVAL $((LOCK_DAYS + 1)) DAY) WHERE customer_id=$CID3 AND status='pending_approval';" >/dev/null
  CLAIM4="$(claim_date_of "$CID4")"
  STALE_FLAG=$(db "SELECT claim_date < DATE_SUB(NOW(), INTERVAL $LOCK_DAYS DAY) FROM biz_sea_pool WHERE customer_id=$CID3 ORDER BY id DESC LIMIT 1" | tail -1)
  expect_eq "SC-16 夹具自检: C3 的锁已早于超时阈值($LOCK_DAYS 天)" "1" "$STALE_FLAG"

  info "SC-16 以管理员触发到期批 POST /api/system/task/check-expire(等同在测试库上跑一次凌晨任务链)"
  R=$(ACT_MAX_TIME=240 act "$T_ADM" /api/system/task/check-expire)
  expect_ok "SC-16 触发到期批: 200" "$R"

  expect_eq "SC-16 过期锁被释放: 池行回 available 且 claim_user_id/claim_date 清空" "available|NULL|0" "$(pool_state_of "$CID3")"
  expect_eq "SC-16 对应捞取单: rejected(防释放后补批造成错误过户)" "rejected" "$(db "SELECT status FROM biz_approval WHERE id=$AP3" | tail -1)"
  ND3=$(db "SELECT CONCAT(IFNULL(status,'-'),'|',IFNULL(action,'-'),'|',IFNULL(comment,'-'),'|',IFNULL(operated_at,'NULL')<>'NULL') FROM biz_approval_node WHERE approval_id=$AP3 ORDER BY node_order, id LIMIT 1" | tail -1)
  expect_eq "SC-16 待审节点: rejected/reject/「捞取审批锁超时自动释放」/有操作时间" "rejected|reject|捞取审批锁超时自动释放|1" "$ND3"
  expect_eq "SC-16 客户不动(归属/状态)" "$ID_ADM|sea" "$(db "SELECT CONCAT(owner_id,'|',status) FROM biz_customer WHERE id=$CID3" | tail -1)"
  expect_eq "SC-16 释放后客户仍在公海且池内原记录不变(池/原负责人/入库原因/入库时间)" "$REC3" "$(pool_record "$CID3")"
  expect_in "SC-16 日志记下这次释放, 且锁定时间非空(修复前恒为 null)" "锁定于20" "$(backend_log_lines "公海锁超时释放: customerId=$CID3," | tail -1)"

  expect_eq "SC-17 未超时的锁: 池行仍 pending_approval 且锁归 B" "pending_approval|$ID_B|1" "$(pool_state_of "$CID4")"
  expect_eq "SC-17 未超时的锁: 认领时间不变" "$CLAIM4" "$(claim_date_of "$CID4")"
  expect_eq "SC-17 未超时的锁: 捞取单仍 reviewing" "reviewing" "$(db "SELECT status FROM biz_approval WHERE id=$AP4" | tail -1)"
  expect_eq "SC-17 未超时的锁: 节点仍 pending" "1" "$(db "SELECT COUNT(*) FROM biz_approval_node WHERE approval_id=$AP4 AND status='pending'" | tail -1)"
  expect_eq "SC-17 未超时的锁: 日志里没有它的释放记录" "0" "$(backend_log_lines "公海锁超时释放: customerId=$CID4," | wc -l | tr -d ' ')"

finish
