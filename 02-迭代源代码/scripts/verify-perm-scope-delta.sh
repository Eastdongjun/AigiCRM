#!/usr/bin/env bash
# 权限/数据范围收口运行态回归(PERM-SCOPE-DELTA-20261202; 12-02 深度检查的 E2/E1b 两组实验转常驻)
# 核对: A 元数据下发(11 档/中文档位/模型/兜底档位/文件域相对范围)
#       B 仅本人严格(角色级 self、按码 self/OWNER、存量脏锚点 self/ORG 都只看自己)
#       C 两个系统开关下线(有下属/是组织管理员时, 可见范围不因此变宽——组织管理员通道另见 C3 说明)
#       D 按码行优先于角色级(角色 region + 码 self → 只剩自己)
#       E 写入面(需管理员凭据): 按人档强制 OWNER / 三个新档位放行 / ROLE 通配放行 / USER 通配拒绝
# 用法: bash scripts/verify-perm-scope-delta.sh                                   (A–E; 夹具与管理员口令都运行期随机)
#       AIGI_TEST_USER=admin AIGI_TEST_PASS=... bash scripts/verify-perm-scope-delta.sh   (E 段改用真实管理员)
# 依赖: ssh 别名 aigicrm-test 免密; 服务器 ~/aigicrm/.env 提供 DB_PASSWORD/DB_NAME(不在本脚本出现)。
# 夹具前缀 pmd12_, trap 清理; 只读真实数据, 不改真实角色。
set -uo pipefail
BASE="${AIGI_BASE_URL:-http://111.229.37.220}"
API_USER="${AIGI_TEST_USER:-admin}"
API_PASS="${AIGI_TEST_PASS:-}"
SSH="ssh -o ConnectTimeout=20 -o BatchMode=yes aigicrm-test"
# 【T0 整改】夹具口令运行期随机生成(不出现口令字面量)
PW="PD$(date +%s)$RANDOM"
H=$(PW="$PW" python3 -c 'import bcrypt,os; print(bcrypt.hashpw(os.environ["PW"].encode(), bcrypt.gensalt(10, prefix=b"2a")).decode())')
TS=$(date +%s); ROLE="pmd12_role$TS"; PFX="pmd12-c-"
PASS=0; FAIL=0
ok()   { echo "PASS: $1"; PASS=$((PASS+1)); }
bad()  { echo "FAIL: $1"; FAIL=$((FAIL+1)); }
info() { echo "INFO: $1"; }
parse_failed() { case "$1" in PARSE_ERR:*) return 0 ;; esac; return 1; }

# 密钥只在服务器侧 .env 展开, 经 docker exec -e 注入容器; SQL 走 stdin, 不拼远程命令(与 verify-perm-matrix.sh 同通道)
# -N -B: 非批处理模式会把语句原样回显到输出, 计数断言就废了(12-02 首跑实测)
db() {
  printf 'SET NAMES utf8mb4;\n%s\n' "$1" \
    | $SSH 'set -a; . ~/aigicrm/.env; docker exec -e MYSQL_PWD="$DB_PASSWORD" -i shared-mysql mysql -uroot -N -B "$DB_NAME"' 2>/dev/null
}
cleanup() {
  db "DELETE FROM biz_customer WHERE customer_name LIKE '${PFX}%';
       DELETE FROM sys_user_role WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE 'pmd12\_%');
       DELETE FROM sys_org_admin WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE 'pmd12\_%');
       DELETE FROM role_perm_scope WHERE role_code='$ROLE' OR assignee_key='$ROLE' OR assignee_key='pmd12_bot';
       DELETE FROM sys_perm_grant WHERE subject_id='$ROLE' OR subject_id='pmd12_bot' OR subject_id LIKE 'pmd12\_admrole%';
       DELETE FROM sys_user WHERE username LIKE 'pmd12\_%';
       DELETE FROM sys_role_menu WHERE role_id IN (SELECT id FROM sys_role WHERE role_code='$ROLE' OR role_code LIKE 'pmd12\_admrole%');
       DELETE FROM sys_role WHERE role_code='$ROLE' OR role_code LIKE 'pmd12\_admrole%';
       DELETE FROM sys_dept WHERE dept_name LIKE 'pmd12\_%';" >/dev/null
  LEFT=$(db "SELECT (SELECT COUNT(*) FROM sys_user WHERE username LIKE 'pmd12\_%') + (SELECT COUNT(*) FROM sys_dept WHERE dept_name LIKE 'pmd12\_%') + (SELECT COUNT(*) FROM biz_customer WHERE customer_name LIKE '${PFX}%') + (SELECT COUNT(*) FROM sys_role WHERE role_code='$ROLE' OR role_code LIKE 'pmd12\_admrole%');" | tr -d '[:space:]')
  [ "$LEFT" = "0" ] && info "夹具清理干净(残留 0)" || bad "夹具残留 $LEFT"
}
trap cleanup EXIT

# ---- 0) 库指向守卫: .env 的库名必须等于后端容器实际连的库(12-01 曾把种子灌进错库) ----
ENV_DB=$($SSH 'set -a; . ~/aigicrm/.env; printf %s "$DB_NAME"' 2>/dev/null | tail -1)
LIVE_DB=$($SSH "docker inspect ycmn-backend --format '{{range .Config.Env}}{{println .}}{{end}}'" 2>/dev/null | grep '^DB_NAME=' | cut -d= -f2 | tail -1)
if [ -n "$LIVE_DB" ] && [ "$ENV_DB" != "$LIVE_DB" ]; then
  bad "库指向不一致: .env DB_NAME=$ENV_DB ≠ 后端容器 DB_NAME=$LIVE_DB(本脚本会写错库, 中止)"
  echo "==> 权限范围收口回归: PASS=$PASS FAIL=$FAIL"; exit 1
fi
info "库指向一致: $ENV_DB"

login() { curl -s -m 15 -X POST "$BASE/api/auth/login" -H "Origin: $BASE" -H 'Content-Type: application/json' -d "{\"username\":\"$1\",\"password\":\"$PW\"}" | python3 -c 'import json,sys; d=json.load(sys.stdin); print((d.get("data") or {}).get("token") or "")'; }
admin_token() { curl -s -m 15 -X POST "$BASE/api/auth/login" -H "Origin: $BASE" -H 'Content-Type: application/json' -d "{\"username\":\"$API_USER\",\"password\":\"$API_PASS\"}" | python3 -c 'import json,sys; d=json.load(sys.stdin); print((d.get("data") or {}).get("token") or "")'; }
names() { curl -s -m 20 "$BASE/api/customer/list?current=1&size=200&keyword=$PFX" -H "Authorization: Bearer $1" -H "Origin: $BASE" | python3 -c '
import json,sys
pfx=sys.argv[1]
try:
    d=json.load(sys.stdin); recs=(d.get("data") or {}).get("records") or []
    print(",".join(sorted(r["customerName"][len(pfx):] for r in recs if str(r.get("customerName","")).startswith(pfx))))
except Exception as e: print("PARSE_ERR:"+str(e))' "$PFX"; }
getjson() { curl -s -m 20 "$1" -H "Authorization: Bearer $2" -H "Origin: $BASE"; }
putjson() { curl -s -m 20 -o /dev/null -w '%{http_code}' -X PUT "$1" -H "Authorization: Bearer $2" -H "Origin: $BASE" -H 'Content-Type: application/json' -d "$3"; }

# ---- 夹具: 大区 rgn → 办事处 off → 部门 d2(bot/col 同部门) + 部门 d3(u3, 隔壁部门, 同办事处); 每人一条客户 ----
TG=$(db "SELECT id FROM sys_group WHERE id=1 AND status=1;" | tail -1); [ -n "$TG" ] || TG=1
G1=$(db "SELECT id FROM sys_dept WHERE group_id=1 AND parent_id=0 AND status=1 ORDER BY id LIMIT 1;" | tail -1)
MENU_VIEW=$(db "SELECT id FROM sys_menu WHERE permission='customer:view' AND status=1 LIMIT 1;" | tail -1)
db "INSERT INTO sys_dept (group_id, parent_id, dept_name, dept_type, status) VALUES ($TG,$G1,'pmd12_rgn',2,1);" >/dev/null
D_RGN=$(db "SELECT id FROM sys_dept WHERE dept_name='pmd12_rgn';" | tail -1)
db "INSERT INTO sys_dept (group_id, parent_id, dept_name, dept_type, status) VALUES ($TG,$D_RGN,'pmd12_off',3,1);" >/dev/null
D_OFF=$(db "SELECT id FROM sys_dept WHERE dept_name='pmd12_off';" | tail -1)
db "INSERT INTO sys_dept (group_id, parent_id, dept_name, dept_type, status) VALUES ($TG,$D_OFF,'pmd12_d2',4,1),($TG,$D_OFF,'pmd12_d3',4,1);" >/dev/null
D_D2=$(db "SELECT id FROM sys_dept WHERE dept_name='pmd12_d2';" | tail -1); D_D3=$(db "SELECT id FROM sys_dept WHERE dept_name='pmd12_d3';" | tail -1)
[ -n "$D_RGN" ] && [ -n "$D_OFF" ] && [ -n "$D_D2" ] && [ -n "$D_D3" ] || { bad "组织树夹具创建失败"; echo "==> 权限范围收口回归: PASS=$PASS FAIL=$FAIL"; exit 1; }
mkuser() { db "INSERT INTO sys_user (username, password, real_name, status, pwd_reset_required, org_id, dept_id) VALUES ('$1','$H','$1',1,0,$2,$2);" >/dev/null; }
mkuser pmd12_bot "$D_D2"; mkuser pmd12_col "$D_D2"; mkuser pmd12_u3 "$D_D3"
UB=$(db "SELECT id FROM sys_user WHERE username='pmd12_bot';" | tail -1)
UC=$(db "SELECT id FROM sys_user WHERE username='pmd12_col';" | tail -1)
U3=$(db "SELECT id FROM sys_user WHERE username='pmd12_u3';" | tail -1)
mkcust() { db "INSERT INTO biz_customer (customer_name, customer_code, tenant_id, owner_id, dept_id, office_id, region_id, status, deleted, created_at) VALUES ('${PFX}$1','PMD12-$1-$TS',$TG,$2,$3,$D_OFF,$D_RGN,'normal',0,NOW());" >/dev/null; }
mkcust bot "$UB" "$D_D2"; mkcust col "$UC" "$D_D2"; mkcust u3 "$U3" "$D_D3"
db "INSERT INTO sys_role (group_id, role_name, role_code, description, data_scope, status) VALUES ($TG,'PMD12ROLE$TS','$ROLE','范围收口回归,即删','self',1);" >/dev/null
RID=$(db "SELECT id FROM sys_role WHERE role_code='$ROLE';" | tail -1)
db "INSERT INTO sys_role_menu (role_id, menu_id) VALUES ($RID,$MENU_VIEW); INSERT INTO sys_user_role (user_id, role_id) VALUES ($UB,$RID);" >/dev/null
bump() { db "UPDATE sys_user SET perm_version=perm_version+1 WHERE id=$UB;" >/dev/null; }
run() { bump; local T; T=$(login pmd12_bot); names "$T"; }
clr()  { db "DELETE FROM role_perm_scope WHERE role_code='$ROLE' OR assignee_key='$ROLE';" >/dev/null; }
row()  { db "INSERT INTO role_perm_scope (role_code, module, action, scope_level, assignee_type, assignee_key, anchor) VALUES ('$ROLE','$1','$2','$3','ROLE','$ROLE','$4');" >/dev/null; }
setrole() { db "UPDATE sys_role SET data_scope='$1' WHERE id=$RID;" >/dev/null; }
expect() { # $1=标签 $2=实得 $3=期望
  if [ "$2" = "$3" ]; then ok "$1 → [$2]"; else bad "$1: 期望[$3] 实得[$2]"; fi; }

echo "--- A 元数据下发(登录用户信息) ---"
clr; setrole self; bump; T=$(login pmd12_bot); [ -n "$T" ] || { bad "夹具账号登录失败"; echo "==> 权限范围收口回归: PASS=$PASS FAIL=$FAIL"; exit 1; }
META_OUT=$(mktemp /tmp/pmd12-meta.XXXXXX)
getjson "$BASE/api/auth/info" "$T" | python3 -c '
import json,sys
d=json.load(sys.stdin).get("data") or {}
p=f=0
def ok(m):
    global p; p+=1; print("PASS: "+m)
def bad(m):
    global f; f+=1; print("FAIL: "+m)
tiers=d.get("scopeTiers") or []
codes=[t.get("value") for t in tiers if isinstance(t,dict)]
if len(tiers)==11 and codes[0]=="all" and codes[-1]=="self": ok("scopeTiers=11 档, 首档全公司、末档仅本人(%s)" % "/".join(codes))
else: bad("scopeTiers 形态不对: %s" % codes)
person=[t.get("value") for t in tiers if t.get("anchorOptional") is False]
if set(person)=={"team","direct","self"}: ok("按人锚的档位恰为 team/direct/self(不可选组织锚点)")
else: bad("按人锚档位集合不对: %s" % person)
missing=[t.get("value") for t in tiers if not (t.get("label") and t.get("description") is not None and "anchorOptional" in t and "orgSelectable" in t)]
if not missing: ok("每档都有 value/label/description/anchorOptional/orgSelectable")
else: bad("档位缺字段: %s" % missing)
custom=[t for t in tiers if t.get("orgSelectable")]
if len(custom)==1: ok("自定义组织档标记了要选组织(orgSelectable): %s" % custom[0].get("value"))
else: bad("orgSelectable 标记数不对: %d" % len(custom))
if d.get("scopeDefault")==codes[-1]: ok("scopeDefault=末档(%s)" % d.get("scopeDefault"))
else: bad("scopeDefault=%s 不等于最窄档" % d.get("scopeDefault"))
ms=d.get("moduleScopes") or {}; ml=d.get("moduleScopeLabels") or {}; mm=d.get("scopeModuleLabels") or {}; sm=d.get("scopeModels") or {}
lab={t.get("value"):t.get("label") for t in tiers}
if ms.get("customer") and ml.get("customer")==lab.get(ms.get("customer")): ok("客户范围码→中文档位由后端翻译: %s=%s" % (ms.get("customer"), ml.get("customer")))
else: bad("moduleScopeLabels.customer=%s 与 moduleScopes.customer=%s 对不上" % (ml.get("customer"), ms.get("customer")))
if list(mm.keys())==list(ms.keys()) and all(mm.values()): ok("模块中文名与模块清单同键同序(%d 个)" % len(mm))
else: bad("scopeModuleLabels 键集/中文名不全: %s" % list(mm.keys()))
if sm.get("sea")=="pool" and sm.get("incentive")=="grant" and sm.get("incentive:stats_view")=="tier" and sm.get("file")=="folder" and sm.get("customer")=="tier":
    ok("范围模型: 客户=档位 公海=池名单 激励记录=专项授权 四项激励统计=独立档位槽 文件=文件夹权限")
else: bad("范围模型不对: %s" % json.dumps(sm, ensure_ascii=False))
fl=d.get("fileRelativeLevels") or []
if len(fl)==5 and (fl[0].get("unlimited") is True) and all(x.get("unlimited") is False for x in fl[1:]):
    ok("文件授权相对范围=不限+经典 4 档(%s)" % "/".join(x.get("value") for x in fl))
else: bad("fileRelativeLevels 形态不对: %s" % [x.get("value") for x in fl])
print("META_PASS=%d" % p)
print("META_FAIL=%d" % f)' > "$META_OUT"
cat "$META_OUT"
MP=$(grep '^META_PASS=' "$META_OUT" | cut -d= -f2 | tr -d '[:space:]'); MF=$(grep '^META_FAIL=' "$META_OUT" | cut -d= -f2 | tr -d '[:space:]')
PASS=$((PASS + ${MP:-0})); FAIL=$((FAIL + ${MF:-1}))
rm -f "$META_OUT"

echo "--- B 仅本人严格 ---"
clr; setrole self; R=$(run); expect "S1 角色级 self, 无按码行" "$R" "bot"
clr; row '*' '*' self OWNER; R=$(run); expect "S2 按码 */* self/OWNER" "$R" "bot"
clr; row customer view self ORG; R=$(run); expect "S3 按码 customer:view=self/ORG(存量脏锚点, E2-S3)" "$R" "bot"
clr; row customer view direct ORG; R=$(run); expect "S3b 按码 customer:view=direct/ORG(本人及直接下级, 没有下级)" "$R" "bot"
clr; row customer view team ORG; R=$(run); expect "S3c 按码 customer:view=team/ORG(没有下级)" "$R" "bot"
clr; row customer view self OWNER; R=$(run); expect "S4 按码 customer:view=self/OWNER" "$R" "bot"

# ---- 管理员凭据(C 段的解析器层断言与 E 段写入面都要用): 优先用 AIGI_TEST_USER/AIGI_TEST_PASS; 没给就现造一个只带权限中心所需权限码的夹具管理员 ----
AT=""
if [ -n "$API_PASS" ]; then
  AT=$(admin_token); [ -n "$AT" ] || bad "管理员 $API_USER 登录失败(凭据失效?)"
else
  AROLE="pmd12_admrole$TS"
  db "INSERT INTO sys_role (group_id, role_name, role_code, description, data_scope, status) VALUES ($TG,'PMD12ADMROLE$TS','$AROLE','范围收口回归夹具管理员,即删','self',1);" >/dev/null
  ARID=$(db "SELECT id FROM sys_role WHERE role_code='$AROLE';" | tail -1)
  db "INSERT INTO sys_role_menu (role_id, menu_id) SELECT $ARID, id FROM sys_menu WHERE permission IN ('system:scope:grant','system:config:view','system:menu:view','system:role:view') AND status=1;
      INSERT INTO sys_user (username, password, real_name, status, pwd_reset_required, org_id, dept_id) VALUES ('pmd12_adm','$H','pmd12_adm',1,0,$D_D2,$D_D2);
      INSERT INTO sys_user_role (user_id, role_id) SELECT u.id, $ARID FROM sys_user u WHERE u.username='pmd12_adm';" >/dev/null
  AT=$(login pmd12_adm)
  [ -n "$AT" ] && info "未提供 AIGI_TEST_PASS: 使用夹具管理员(仅权限中心 4 个权限码, 运行后即删)" || bad "夹具管理员登录失败"
fi
# preview_count <bot的uid> → 权限中心生效预览里 (customer,view) 行的可见人数(解析器层, 不经客户列表的 auto_share); 解析失败输出 PARSE_ERR:
preview_count() {
  getjson "$BASE/api/system/perm-center/preview?userId=$1" "$AT" | python3 -c '
import json,sys
try:
    d=json.load(sys.stdin).get("data") or {}
    rows=[r for r in (d.get("scopes") or []) if r.get("module")=="customer" and r.get("action")=="view"]
    print(rows[0].get("visibleUserCount") if rows else "NOROW")
except Exception as e: print("PARSE_ERR:"+str(e))'
}

echo "--- C 两个系统开关下线(有下属/是组织管理员时可见范围不因此变宽) ---"
# 客户列表层还叠着一层"客户默认共享规则" customer.auto_share(B1-A 2026-11-18): superior=true 时直接上级在列表里看得到直属下级的客户,
# 这不是本次下线的两个系统开关, 但和 Q2「仅本人=当前个人」冲突——待 Owner 裁决(PERM-SCOPE-DELTA §8.3)。列表层断言按它开着/关着分别处理;
# 解析器层(权限中心生效预览的可见人数, 不经 auto_share)无论它开关都必须只含本人。
AS=$(db "SELECT config_value FROM sys_config WHERE config_key='customer.auto_share';" | tail -1)
AS_SUP=$(printf '%s' "$AS" | python3 -c 'import json,sys
try: print("on" if (json.load(sys.stdin) or {}).get("superior") is True else "off")
except Exception: print("off")')
info "customer.auto_share.superior=$AS_SUP ($AS)"
clr; setrole self
db "UPDATE sys_user SET manager_id=$UB WHERE id=$U3;" >/dev/null
bump; PC=$(preview_count "$UB")
if parse_failed "$PC"; then bad "C1 生效预览解析失败 $PC"; else expect "C1 解析器层: 角色级 self + 有直接下级 → (customer,view) 可见人数" "$PC" "1"; fi
R=$(run)
if [ "$AS_SUP" = "on" ]; then info "C1b 列表层: auto_share.superior 开着 → 角色级 self 看到 [$R]（直接上级看直属下级的共享规则在生效, 待 Owner 裁决）"
else expect "C1b 列表层: 角色级 self, u3 是 bot 的直接下级" "$R" "bot"; fi
setrole dept; bump; PC=$(preview_count "$UB")
if parse_failed "$PC"; then bad "C2 生效预览解析失败 $PC"; else expect "C2 解析器层: 角色级 dept + 直接下级在隔壁部门 → 可见人数" "$PC" "2"; fi
R=$(run)
if [ "$AS_SUP" = "on" ]; then info "C2b 列表层: auto_share.superior 开着 → 角色级 dept 看到 [$R]（待 Owner 裁决）"
else expect "C2b 列表层: 角色级 dept(本部门及以下), 直接下级 u3 在隔壁部门" "$R" "bot,col"; fi
setrole self; clr; row customer view org ORG; bump; PC=$(preview_count "$UB")
if parse_failed "$PC"; then bad "C2c 生效预览解析失败 $PC"; else expect "C2c 解析器层: 按码 customer:view=org/ORG + 直接下级在隔壁部门 → 可见部门数(部门 d2)" "$(getjson "$BASE/api/system/perm-center/preview?userId=$UB" "$AT" | python3 -c '
import json,sys
try:
    d=json.load(sys.stdin).get("data") or {}
    rows=[r for r in (d.get("scopes") or []) if r.get("module")=="customer" and r.get("action")=="view"]
    print(rows[0].get("visibleDeptCount") if rows else "NOROW")
except Exception as e: print("PARSE_ERR:"+str(e))')" "1"; fi
R=$(run)
if [ "$AS_SUP" = "on" ]; then info "C2d 列表层: auto_share.superior 开着 → 按码 org/ORG 看到 [$R]（待 Owner 裁决）"
else expect "C2d 列表层: 按码 customer:view=org/ORG(本部门·按组织), 直接下级 u3 在隔壁部门" "$R" "bot,col"; fi
db "UPDATE sys_user SET manager_id=NULL WHERE id=$U3;" >/dev/null
# C3 组织管理员通道(UserDetailsServiceImpl.applyOrgAdminUpgrade): 托管组织非空时档位被提升到 org_and_children(本部门及下级 ∪ 托管组织子树)。
# 这是 11-15 就有的独立通道(不是本次下线的两个开关), 是否只保留"管人"不放大"看数据"待 Owner 裁决——这里只如实记录, 不判 PASS/FAIL。
clr; setrole self
db "INSERT INTO sys_org_admin (user_id, org_id) VALUES ($UB,$D_OFF);" >/dev/null
R=$(run); info "C3 角色级 self + 组织管理员(托管办事处 off) → [$R]（当前实现: 组织管理员通道把档位提升到 org_and_children; 待裁决项）"
db "DELETE FROM sys_org_admin WHERE user_id=$UB;" >/dev/null

echo "--- D 按码行优先于角色级 ---"
clr; row customer view self OWNER; setrole region; R=$(run); expect "A3 角色级 region + 按码 customer:view=self/OWNER" "$R" "bot"
clr; row customer view region_only OWNER; R=$(run); expect "A4 角色级 region + 按码 customer:view=region_only(本大区·本级, 无大区直属人员)" "$R" "bot"
clr; row customer view office_only OWNER; R=$(run); expect "A5 按码 customer:view=office_only(本办事处·本级, 无办事处直属人员)" "$R" "bot"
clr; row customer view office OWNER; R=$(run); expect "A6 按码 customer:view=office(本办事处及以下)" "$R" "bot,col,u3"
clr; row customer view org OWNER; R=$(run); expect "A7 按码 customer:view=org(本部门, 不含下级)" "$R" "bot,col"

# ---- E 写入面 ----
echo "--- E 写入面 ---"
clr; setrole self
if [ -n "$AT" ]; then
    meta=$(getjson "$BASE/api/system/perm-center/scope-tiers" "$AT" | python3 -c '
import json,sys
try:
    d=json.load(sys.stdin).get("data") or {}
    t=d.get("tiers") or []
    print("%s|%s|%s|%s|%s" % (len(t), t[0].get("value") if t else "", t[-1].get("value") if t else "", d.get("default"), len(d.get("fileRelativeLevels") or [])))
except Exception as e: print("PARSE_ERR:"+str(e))')
    if parse_failed "$meta"; then bad "E0 /scope-tiers 解析失败 $meta"; else
      expect "E0 /scope-tiers 与登录信息同源(档数|首档|末档|兜底|文件域档数)" "$meta" "11|all|self|self|5"
    fi
    pv=$(getjson "$BASE/api/system/perm-center/preview?userId=$UB" "$AT" | python3 -c '
import json,sys
try:
    d=json.load(sys.stdin).get("data") or {}
    u=d.get("user") or {}; rows=d.get("scopes") or []
    sea=[r for r in rows if r.get("module")=="sea"]; inc=[r for r in rows if r.get("module")=="incentive"]
    unlabeled=[r.get("label") for r in rows if not r.get("scopeLabel")]
    print("%s|%s|%s|%s|%s" % (bool(u.get("moduleScopeLabels")), bool(u.get("scopeModuleLabels")), (sea[0].get("scopeModel") if sea else "-"), (inc[0].get("scopeModel") if inc else "-"), len(unlabeled)))
except Exception as e: print("PARSE_ERR:"+str(e))')
    if parse_failed "$pv"; then bad "E0 预览解析失败 $pv"; else
      expect "E0 生效预览带中文档位/模块名, 公海=池名单, 四项激励统计=独立档位槽, 无未翻译行" "$pv" "True|True|pool|tier|0"
    fi
    U="$BASE/api/system/perm-scopes/$ROLE"
    code=$(putjson "$U" "$AT" '[{"module":"customer","action":"view","scopeLevel":"direct","anchor":"ORG"}]')
    ANCH=$(db "SELECT anchor FROM role_perm_scope WHERE role_code='$ROLE' AND module='customer' AND action='view';" | tail -1)
    [ "$code" = "200" ] && [ "$ANCH" = "OWNER" ] && ok "E1 按人档(direct)带 ORG 保存 → 落库锚点被强制为 OWNER" || bad "E1 http=$code anchor=$ANCH(期望 200/OWNER)"
    R=$(run); expect "E1 生效: direct/ORG 存不进去, 仍只看自己" "$R" "bot"
    code=$(putjson "$U" "$AT" '[{"module":"customer","action":"view","scopeLevel":"region_only"},{"module":"customer","action":"view","scopeLevel":"office_only","anchor":"ORG"},{"module":"customer","action":"delete","scopeLevel":"org"}]')
    N=$(db "SELECT COUNT(*) FROM role_perm_scope WHERE role_code='$ROLE' AND scope_level IN ('region_only','office_only','org');" | tr -d '[:space:]')
    [ "$code" = "200" ] && [ "$N" = "2" ] && ok "E2 新档位 region_only/office_only/org 保存放行(同槽后者覆盖前者, 落库 2 行)" || bad "E2 http=$code rows=$N(期望 200/2)"
    code=$(putjson "$U" "$AT" '[{"module":"*","action":"*","scopeLevel":"dept"}]')
    N=$(db "SELECT COUNT(*) FROM role_perm_scope WHERE role_code='$ROLE' AND module='*' AND action='*' AND scope_level='dept';" | tr -d '[:space:]')
    [ "$code" = "200" ] && [ "$N" = "1" ] && ok "E3 角色默认范围行(ROLE 通配)保存放行" || bad "E3 http=$code rows=$N(期望 200/1)"
    code=$(putjson "$BASE/api/system/perm-scopes/assignee/USER/$UB" "$AT" '[{"module":"*","action":"*","scopeLevel":"team"}]')
    [ "$code" = "400" ] && ok "E4 用户级通配被拒(400, 会整体遮蔽角色模块级范围)" || bad "E4 http=$code(期望 400)"
    code=$(putjson "$U" "$AT" '[{"module":"customer","action":"view","scopeLevel":"galaxy"}]')
    case "$code" in
      200) bad "E5 未知档位码被放行(http=200)" ;;
      *)   ok "E5 未知档位码被拒(http=$code)" ;;
    esac
    clr
fi

echo "==> 权限范围收口回归: PASS=$PASS FAIL=$FAIL"
[ "$FAIL" = "0" ]
