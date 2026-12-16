#!/bin/bash
# ============================================================
# scripts/test-check-nginx-security-headers.sh — 【NGINX-HEADER-HARDENING-DELTA-20261216】
# 「网关响应头契约」(check-nginx-security-headers.sh) 的负例自证：把两份配置逐样改坏，契约必须红；原样必须绿。
# 全程在临时目录里对着副本跑；静态那几条设 SKIP_NGINX_T=1（只验静态断言认不认得出来）。
# 另外三类也必须红：配置语法坏了（这一条要 docker，没有就明示跳过）；少了一个右括号；契约里的逐块程序自己报错
# （程序没跑成不等于「没发现问题」——这个契约的第一版就是这样，awk 一报错就全绿）。
# 不给参数 = 以仓库里那两份为底；给了参数（电脑端模板、生产配置）= 以给的两份为底。
# 退出码：0=自证通过（每个负例都红、原样和无关改动都绿、负例条数够）；1=有哪个负例没红、或原样不绿
# ============================================================
set -uo pipefail
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
CHECK="$SCRIPT_DIR/check-nginx-security-headers.sh"
UI_SRC="${1:-$REPO_ROOT/aigicrm-ui/nginx.conf.template}"
PROD_SRC="${2:-$REPO_ROOT/nginx/nginx-ssl.conf}"

WORK="$(mktemp -d /tmp/aigicrm-nginx-hdr-neg.XXXXXX)"
cleanup() { rm -rf "$WORK"; }
trap cleanup EXIT

FAIL=0
NEG_TOTAL=0   # 实际跑了几条负例（docker 不在时少一条）
NEG_RED=0     # 其中红了几条
bad() { echo "❌ $1" >&2; FAIL=$((FAIL+1)); }
ok()  { echo "✅ $1"; }

run_check() { SKIP_NGINX_T=1 bash "$CHECK" "$WORK/ui.conf" "$WORK/prod.conf" >/dev/null 2>&1; }

fresh_copies() { cp "$UI_SRC" "$WORK/ui.conf"; cp "$PROD_SRC" "$WORK/prod.conf"; }

# 「自某一行起」= 自第一个**原样包含**那段文字的行起（按子串找，不按正则——location 那几行里 ^ ~ * \ { 都是正则的特别字符，
# 交给 awk -v 再转一遍太容易错）；目标行按正则找。
insert_before() {  # insert_before <文件> <起始行里原样包含的文字> <目标行的正则> <要插入的整行>
  awk -v s="$2" -v t="$3" -v ins="$4" 'begin == 0 && index($0, s) > 0 { begin = 1 }
         begin == 1 && hit == 0 && $0 ~ t { print ins; hit = 1 } { print }' "$1" > "$1.new" && mv "$1.new" "$1"
}
# 删掉「自某一行起」的第一个匹配行
drop_first_after() {  # drop_first_after <文件> <起始行里原样包含的文字> <目标行的正则>
  awk -v s="$2" -v t="$3" 'begin == 0 && index($0, s) > 0 { begin = 1 }
         begin == 1 && hit == 0 && $0 ~ t { hit = 1; next } { print }' "$1" > "$1.new" && mv "$1.new" "$1"
}
replace_once() {  # replace_once <文件> <sed -E 表达式（只换第一处，不带 g）>
  sed -E "$2" "$1" > "$1.new" && mv "$1.new" "$1"
}

# ---- 正例 ----
fresh_copies
if run_check; then ok "原样：契约绿"; else bad "原样：契约不绿（先修契约或配置，再谈负例）"; fi
fresh_copies
printf '# 无关的一行注释\n' >> "$WORK/ui.conf"
if run_check; then ok "对照：只加一行注释，契约照样绿"; else bad "对照：只加一行注释，契约却红了（误报）"; fi
fresh_copies
replace_once "$WORK/ui.conf" "s|add_header Cache-Control \"public, max-age=2592000, immutable\";|add_header Cache-Control \"public, max-age=2592000, immutable\" always;|"
if run_check; then ok "对照：Cache-Control 加个 always，契约照样绿"; else bad "对照：Cache-Control 加个 always，契约却红了（误报）"; fi

# ---- 负例（每条只改一处）----
neg() {  # neg <名字> <ui|prod> <要执行的函数…>
  # bash 3.2 下 `local 甲="$1" 乙="$2"` 连着声明会报莫名的 unbound variable，分开写
  local name which
  name="$1"; which="$2"; shift 2
  NEG_TOTAL=$((NEG_TOTAL + 1))
  fresh_copies
  ( cd "$WORK" && "$@" "$which.conf" )
  if ! cmp -s "$WORK/$which.conf" "$([ "$which" = ui ] && echo "$UI_SRC" || echo "$PROD_SRC")"; then
    # 字符串里 $name 后面紧跟全角引号时，bash 3.2 会把那个字的第一个字节当成变量名的一部分（报 name\\xe3 unbound），所以写成 ${name}
    if run_check; then bad "负例「${name}」没有红（契约认不出这一处改坏）"; else ok "负例「${name}」红了"; NEG_RED=$((NEG_RED + 1)); fi
  else
    bad "负例「${name}」没改动任何东西（自证脚本自己的毛病）"
  fi
  rm -f "$WORK/ui.conf.new" "$WORK/prod.conf.new" 2>/dev/null || true
}

# 配置语法坏了：静态断言看不出来（那一行不是 add_header），要靠契约里的 nginx -t 把关。要 docker；没有就明示跳过、不计入。
neg_nginx_t() {  # neg_nginx_t <名字>
  local name out rc
  name="$1"
  if ! docker info >/dev/null 2>&1; then
    echo "ℹ️  docker 不可用，跳过负例「${name}」"
    return
  fi
  NEG_TOTAL=$((NEG_TOTAL + 1))
  fresh_copies
  m_nginx_t_broken "$WORK/ui.conf"
  out="$(bash "$CHECK" "$WORK/ui.conf" "$WORK/prod.conf" 2>&1)"; rc=$?
  if [ "$rc" -ne 0 ] && printf '%s' "$out" | grep -q 'nginx -t 不过'; then
    ok "负例「${name}」红了"; NEG_RED=$((NEG_RED + 1))
  else
    # （rc=…）里同样要写 ${rc}：$rc 后面紧跟全角括号时 bash 3.2 读错变量名
    bad "负例「${name}」没有红（rc=${rc}）"
  fi
}

# 契约自己坏了：把契约复制一份、改坏它的逐块程序，对着原样的两份配置跑——必须红，而且要说出是程序没跑成。
neg_contract() {  # neg_contract <名字>
  local name out rc
  name="$1"
  python3 -I "$WORK/weaken.py" "$CHECK" "$WORK/check-broken.sh" parser_error || { bad "负例「${name}」没生成出改坏的契约副本"; return; }
  NEG_TOTAL=$((NEG_TOTAL + 1))
  out="$(SKIP_NGINX_T=1 bash "$WORK/check-broken.sh" "$UI_SRC" "$PROD_SRC" 2>&1)"; rc=$?
  if [ "$rc" -ne 0 ] && printf '%s' "$out" | grep -q '逐块判断的程序没跑成'; then
    ok "负例「${name}」红了"; NEG_RED=$((NEG_RED + 1))
  else
    bad "负例「${name}」没有红（契约的程序报了错，却照样报绿）"
  fi
}

m_drop_server_tokens()   { replace_once "$1" 's/^[[:space:]]*server_tokens[[:space:]]+off;/# server_tokens off;/'; }
m_csp_unsafe_eval()      { replace_once "$1" "s/script-src 'self'; style-src/script-src 'self' 'unsafe-eval'; style-src/"; }
m_pp_value_changed()     { replace_once "$1" 's/microphone=\(self\)/microphone=(*)/'; }
m_pp_dropped_index()     { drop_first_after "$1" 'location = /index.html' '^ *add_header Permissions-Policy'; }
# 起始标记里别带反斜杠（awk -v 会把它吃掉）：用静态资源那一行里独一无二的 (js|css|png
m_expires_back()         { insert_before "$1" '(js|css|png' 'add_header Cache-Control "public, max-age=2592000, immutable";' '        expires 30d;'; }
m_hide_xcto_ws()         { drop_first_after "$1" 'location ^~ /api/ws/ {' '^ *proxy_hide_header X-Content-Type-Options;'; }

neg "去掉 server_tokens off" ui m_drop_server_tokens
neg "CSP 加回 unsafe-eval（电脑端模板第一处）" ui m_csp_unsafe_eval
neg "Permissions-Policy 的取值变了（麦克风放开）" ui m_pp_value_changed
neg "/index.html 那一块的 Permissions-Policy 没了" ui m_pp_dropped_index
neg "静态资源加回 expires 30d" ui m_expires_back
neg "/api/ws/ 少了 proxy_hide_header X-Content-Type-Options" ui m_hide_xcto_ws
neg "去掉 server_tokens off" prod m_drop_server_tokens
neg "Permissions-Policy 的取值变了（麦克风放开）" prod m_pp_value_changed
neg "/index.html 那一块的 Permissions-Policy 没了" prod m_pp_dropped_index
neg "静态资源加回 expires 30d" prod m_expires_back

m_csp_unsafe_eval_wx()   { replace_once "$1" "s/script-src 'self'\\\$wx_csp_extra;/script-src 'self' 'unsafe-eval'\$wx_csp_extra;/"; }
m_hide_xfo_api()         { drop_first_after "$1" 'location ^~ /api/ {' '^ *proxy_hide_header X-Frame-Options;'; }
neg "CSP 加回 unsafe-eval（生产配置 \$wx_csp_extra 那一处）" prod m_csp_unsafe_eval_wx
neg "/api/ 少了 proxy_hide_header X-Frame-Options" prod m_hide_xfo_api

# CSP 那一行另外两个条件（起头、always）和括号配对
m_csp_not_self_start()  { replace_once "$1" "s/script-src 'self'; style-src/script-src 'unsafe-inline' 'self'; style-src/"; }
m_csp_no_always()       { replace_once "$1" 's/(add_header Content-Security-Policy .*)" always;/\1";/'; }
m_unbalanced()          { drop_first_after "$1" 'location = /index.html {' '^    }$'; }
neg "CSP 不以 script-src 'self' 起头" ui m_csp_not_self_start
neg "CSP 少了 always" ui m_csp_no_always
neg "少了一个右括号（括号不配对）" ui m_unbalanced

# 要 docker 的那一条、契约自己坏了的那一条
m_nginx_t_broken()      { insert_before "$1" 'location = /index.html {' '^ *add_header ' '        r19_unknown_directive on;'; }
neg_nginx_t "配置语法坏了（nginx -t 不过）"
cat > "$WORK/weaken.py" <<'PY'
import sys
src, dst, variant = sys.argv[1], sys.argv[2], sys.argv[3]
text = open(src, encoding="utf-8").read()
# 把 awk 程序里的数组 expd 全部改回 exp（awk 的内建函数名）—— awk 编译不过
old, new = "expd[", "exp["
assert text.count(old) >= 1, "找不到要改坏的地方"
open(dst, "w", encoding="utf-8").write(text.replace(old, new))
PY
neg_contract "契约里的逐块程序报错（契约自己坏了）"

# 负例条数不够也算不过（防止「一条没跑、全绿」）
[ "$NEG_TOTAL" -ge 16 ] || bad "负例只跑了 ${NEG_TOTAL} 条（应有 16 条，docker 在时 17 条）"
echo "结果: $([ "$FAIL" -eq 0 ] && echo PASS || echo FAIL)（负例 ${NEG_RED} 条红 / 共 ${NEG_TOTAL} 条；正例 3 条都该绿）"
[ "$FAIL" -eq 0 ] || exit 1
exit 0
