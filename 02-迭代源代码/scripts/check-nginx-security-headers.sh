#!/bin/bash
# ============================================================
# scripts/check-nginx-security-headers.sh — 【NGINX-HEADER-HARDENING-DELTA-20261216】网关响应头契约
#
# 两份 nginx 配置（生产 nginx/nginx-ssl.conf；测试服和本地电脑端镜像 aigicrm-ui/nginx.conf.template）
# 各自带着下面几样，少一样就红：
#   [1] server_tokens off; —— 不把 nginx 版本号给外面（Server: nginx，不带 /1.xx.x）
#   [2] CSP 里没有 'unsafe-eval'（只看非注释行）；每一条 CSP 都是 script-src 'self' 起头、带 always
#   [3] 每个自己写了 add_header 的块（server 或 location）都带 Permissions-Policy，取值是定好的那一句
#       —— nginx 的 add_header 不往「自己有 add_header 的」下级块里继承，所以 server 级和三个 location 要各写一遍
#   [4] 没有哪个块同时写 expires 和 add_header Cache-Control —— 静态资源原来会出两个 Cache-Control
#   [5] /api/、/api/ws/、/api/file/download/ 三段代理都隐掉上游的 X-Frame-Options 和 X-Content-Type-Options
#       —— 后端（Spring Security 默认）加一次、nginx 从 server 级继承又加一次，接口响应里各两个
#   [6] 运行时（可选，需本机 docker）：两份配置分别放进 nginx:1.25-alpine 跑 nginx -t。
#       生产那份要证书，用临时自签证书顶上（只验语法，不起服务）。docker 不在时跳过并明示（不算失败）。
# 用法：check-nginx-security-headers.sh [电脑端模板路径 生产配置路径]
#       不给参数查仓库里的两份；给了参数查给的那两份（负例自证 scripts/test-check-nginx-security-headers.sh 用）。
#       SKIP_NGINX_T=1 跳过 [6]。
# 退出码：0=通过；1=契约破坏
# ============================================================
set -uo pipefail
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
UI_CONF="${1:-$REPO_ROOT/aigicrm-ui/nginx.conf.template}"
PROD_CONF="${2:-$REPO_ROOT/nginx/nginx-ssl.conf}"
# 定好的取值（变更单第七节第 1 件的默认）：摄像头、定位、支付、USB 全关；麦克风和全屏只给本站
# （电脑端法布施发帖要录音；源码里没有用到摄像头）
PP_VALUE='camera=(), microphone=(self), geolocation=(), payment=(), usb=(), fullscreen=(self)'

FAIL=0
bad() { echo "❌ $1" >&2; FAIL=$((FAIL+1)); }
ok()  { echo "✅ $1"; }

# 逐块判断：把 { 和 } 各自当成单独的一段，块头是 { 的前一段；块「自己这一层」的指令算在块头上。
# （拆括号在 awk 里按字符做，不用 sed/tr：BSD 和 GNU 的 sed 对替换串里的换行写法不一样）
BLOCK_REPORT="$(cat <<'AWK'
function judge(d,   api) {
  if (hdr[d] == 1 && pp[d] == 0) print "NO_PP\t" start[d]
  if (badpp[d] == 1) print "BAD_PP\t" start[d]
  if (expd[d] == 1 && cc[d] == 1) print "EXPIRES_AND_CC\t" start[d]
  if (badcsp[d] == 1) print "BAD_CSP\t" start[d]
  api = (start[d] ~ /location[[:space:]]+\^~[[:space:]]+\/api\/(ws\/|file\/download\/)?[[:space:]]*$/)
  if (api && hxfo[d] == 0) print "NO_HIDE_XFO\t" start[d]
  if (api && hxcto[d] == 0) print "NO_HIDE_XCTO\t" start[d]
}
function feed(t) {
  if (t == "") return
  if (t == "{") {
    depth++; start[depth] = prev
    hdr[depth] = 0; pp[depth] = 0; badpp[depth] = 0; expd[depth] = 0; cc[depth] = 0
    hxfo[depth] = 0; hxcto[depth] = 0; badcsp[depth] = 0
    prev = ""
    return
  }
  if (t == "}") { judge(depth); depth--; prev = ""; return }
  sub(/^[[:space:]]+/, "", t)
  sub(/[[:space:]]+$/, "", t)
  if (t ~ /^add_header[[:space:]]/) {
    hdr[depth] = 1
    if (t ~ /Permissions-Policy/) { pp[depth] = 1; if (index(t, ppval) == 0) badpp[depth] = 1 }
    if (t ~ /Cache-Control/) cc[depth] = 1
    if (t ~ /Content-Security-Policy/) {
      if (index(t, "script-src 'self'") == 0 || index(t, "unsafe-eval") > 0 || t !~ /always;[[:space:]]*$/) badcsp[depth] = 1
    }
  }
  # exp 是 awk 的内建函数名，数组不能叫这个
  if (t ~ /^expires[[:space:]]/) expd[depth] = 1
  if (t ~ /^proxy_hide_header[[:space:]]+X-Frame-Options/) hxfo[depth] = 1
  if (t ~ /^proxy_hide_header[[:space:]]+X-Content-Type-Options/) hxcto[depth] = 1
  prev = t
}
{
  line = $0
  n = length(line)
  buf = ""
  for (i = 1; i <= n; i++) {
    ch = substr(line, i, 1)
    if (ch == "{" || ch == "}") { feed(buf); feed(ch); buf = "" } else { buf = buf ch }
  }
  feed(buf)
}
END { if (depth != 0) print "UNBALANCED\t括号不配对" }
AWK
)"

check_conf() {
  f="$1"; tag="$2"
  if [ ! -f "$f" ]; then bad "$tag: 文件不存在 $f"; return; fi
  # 正文 = 去掉整行注释和行尾注释（注释里提到 'unsafe-eval' 不算违约）
  body="$(sed -E 's/^[[:space:]]*#.*$//; s/[[:space:]]+#.*$//' "$f")"

  # [1]
  if printf '%s\n' "$body" | grep -qE '^[[:space:]]*server_tokens[[:space:]]+off;'; then
    ok "$tag: server_tokens off"
  else
    bad "$tag: 没有 server_tokens off（响应头会把 nginx 版本号给出去）"
  fi
  # [2]
  if printf '%s\n' "$body" | grep -q "unsafe-eval"; then
    bad "$tag: 正文里还有 unsafe-eval"
  else
    ok "$tag: 正文里没有 unsafe-eval"
  fi

  report="$(printf '%s\n' "$body" | awk -v ppval="$PP_VALUE" "$BLOCK_REPORT")" \
    || { bad "$tag: 逐块判断的程序没跑成（awk 报错，见上）"; return; }
  if [ -n "$report" ]; then
    # here-string 让循环留在当前壳里，bad() 的计数才带得出来
    while IFS="$(printf '\t')" read -r kind where; do
      case "$kind" in
        NO_PP) bad "$tag: 这一块自己加响应头、却没有 Permissions-Policy：$where" ;;
        BAD_PP) bad "$tag: Permissions-Policy 的取值和定好的不一样：$where" ;;
        EXPIRES_AND_CC) bad "$tag: expires 和 add_header Cache-Control 同时出现（会出两个 Cache-Control）：$where" ;;
        BAD_CSP) bad "$tag: CSP 那一行不对（要 script-src 'self' 起头、没有 unsafe-eval、带 always）：$where" ;;
        NO_HIDE_XFO) bad "$tag: 这一段代理没有 proxy_hide_header X-Frame-Options：$where" ;;
        NO_HIDE_XCTO) bad "$tag: 这一段代理没有 proxy_hide_header X-Content-Type-Options：$where" ;;
        UNBALANCED) bad "$tag: 括号不配对" ;;
      esac
    done <<< "$report"
  else
    ok "$tag: [3]～[5] 逐块都对（每个带 add_header 的块有 Permissions-Policy；没有 expires + Cache-Control 并存；三段代理都隐掉上游的两个头）"
  fi
}

echo "===== 网关响应头契约 ====="
check_conf "$UI_CONF" "电脑端模板"
check_conf "$PROD_CONF" "生产配置"

# [6] 运行时：nginx -t
if [ "${SKIP_NGINX_T:-0}" = "1" ]; then
  echo "ℹ️  SKIP_NGINX_T=1：跳过 nginx -t"
elif command -v docker >/dev/null 2>&1 && docker info >/dev/null 2>&1; then
  RT_DIR="$(mktemp -d /tmp/aigicrm-nginx-headers.XXXXXX)"
  cleanup_rt() { rm -rf "$RT_DIR"; }
  trap cleanup_rt EXIT
  sed 's/\${BACKEND_HOST}/127.0.0.1/g' "$UI_CONF" > "$RT_DIR/default.conf.ui"
  sed 's/\${BACKEND_HOST}/127.0.0.1/g' "$PROD_CONF" > "$RT_DIR/default.conf.prod"
  CERT_ARGS=()
  if command -v openssl >/dev/null 2>&1 \
     && openssl req -x509 -newkey rsa:2048 -nodes -days 2 -subj "/CN=nginx-t.local" \
          -keyout "$RT_DIR/www.aigicrm.com.key" -out "$RT_DIR/www.aigicrm.com.pem" >/dev/null 2>&1; then
    CERT_ARGS=(-v "$RT_DIR/www.aigicrm.com.pem":/etc/nginx/ssl/www.aigicrm.com.pem:ro
               -v "$RT_DIR/www.aigicrm.com.key":/etc/nginx/ssl/www.aigicrm.com.key:ro)
  fi
  for pair in "ui:电脑端模板" "prod:生产配置"; do
    name="${pair%%:*}"; tag="${pair#*:}"
    if [ "$name" = "prod" ] && [ "${#CERT_ARGS[@]}" -eq 0 ]; then
      echo "⚠️  没有临时证书（openssl 不可用），跳过生产配置的 nginx -t（不算失败）" >&2
      continue
    fi
    out="$(docker run --rm -v "$RT_DIR/default.conf.$name":/etc/nginx/conf.d/default.conf:ro \
             "${CERT_ARGS[@]+"${CERT_ARGS[@]}"}" nginx:1.25-alpine nginx -t 2>&1)"
    if [ $? -eq 0 ]; then ok "$tag: nginx -t 通过（nginx:1.25-alpine）"; else bad "$tag: nginx -t 不过：$(printf '%s' "$out" | tail -3 | tr '\n' ' ')"; fi
  done
else
  echo "⚠️  docker 不可用，跳过 nginx -t（静态断言仍生效；不算失败）" >&2
fi

echo "结果: $([ "$FAIL" -eq 0 ] && echo PASS || echo FAIL)"
[ "$FAIL" -eq 0 ] || exit 1
exit 0
