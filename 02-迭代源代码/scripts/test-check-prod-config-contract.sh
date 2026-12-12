#!/usr/bin/env bash
# check-prod-config-contract.sh 的行为测试（2026-12-12，CORS_ORIGINS 一致性那一条）。
# 把契约脚本拷进临时目录，配一套最小的夹具（两份 compose、application.yml、deploy-lib.sh），逐个场景运行。
# 判定只认退出码和点名的提示文字——只看退出码的话，因为别的原因红了也会被算成「这个场景挡住了」。
# 钉的是「生产 compose 和部署脚本里的 CORS_ORIGINS 各写一处、两处相同」，不是把值写死：两边一起换成别的值，必须照旧通过。
# 全部在临时目录里进行，不依赖真实源码树；最后一个场景对真实源码树跑一次。不设 LC_ALL。
set -uo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
CONTRACT="$HERE/check-prod-config-contract.sh"
BASE="${TMPDIR:-/tmp}"
WORK="$BASE/prod-config-contract.$$"
mkdir -p "$WORK"
# 收尾只删自己建的那个目录：先确认变量有值、确实是目录，再删
trap '[ -n "$WORK" ] && [ -d "$WORK" ] && rm -rf -- "$WORK"' EXIT

PROD="$WORK/docker-compose.prod.yml"
BASE_YML="$WORK/docker-compose.yml"
DEPLOY_LIB="$WORK/scripts/deploy-lib.sh"

stage() {
  rm -rf "$WORK/scripts" "$WORK/aigicrm-backend" "$PROD" "$BASE_YML"
  mkdir -p "$WORK/scripts" "$WORK/aigicrm-backend/src/main/resources"
  cp "$CONTRACT" "$WORK/scripts/"
  cat > "$WORK/aigicrm-backend/src/main/resources/application.yml" <<'YML'
spring:
  datasource:
    password: ${DB_PASSWORD}
  jwt:
    secret: ${JWT_SECRET}
YML
  cat > "$PROD" <<'YML'
services:
  mysql:
    image: mysql:8.0.28
    environment:
      MYSQL_ROOT_PASSWORD: ${DB_PASSWORD:?DB_PASSWORD 未设置}
    ports:
      - "127.0.0.1:3306:3306"
  backend:
    environment:
      DB_USER: ${APP_DB_USER:?APP_DB_USER 未设置}
      DB_PASSWORD: ${APP_DB_PASSWORD:?APP_DB_PASSWORD 未设置}
      JWT_SECRET: ${JWT_SECRET:?JWT_SECRET 未设置}
      SPRING_PROFILES_ACTIVE: ${SPRING_PROFILES_ACTIVE:-prod}
      TENANT_ENABLE: ${TENANT_ENABLE:?TENANT_ENABLE 未设置}
      OSS_ACCESS_KEY_ID: ${OSS_ACCESS_KEY_ID:-}
      OSS_ACCESS_KEY_SECRET: ${OSS_ACCESS_KEY_SECRET:-}
      OSS_BUCKET_NAME: ${OSS_BUCKET_NAME:-}
      CORS_ORIGINS: https://one.example.test
    ports:
      - "127.0.0.1:8080:8080"
YML
  cat > "$BASE_YML" <<'YML'
services:
  backend:
    environment:
      OSS_ACCESS_KEY_ID: ${OSS_ACCESS_KEY_ID:-}
      OSS_ACCESS_KEY_SECRET: ${OSS_ACCESS_KEY_SECRET:-}
      OSS_BUCKET_NAME: ${OSS_BUCKET_NAME:-}
      CORS_ORIGINS: ${CORS_ORIGINS:-http://localhost:3000}
YML
  cat > "$DEPLOY_LIB" <<'SH'
#!/usr/bin/env bash
deploy_backend() {
  docker run -d --name app-backend \
    -e SPRING_PROFILES_ACTIVE=prod \
    -e CORS_ORIGINS=https://one.example.test \
    -e UPLOAD_DIR=/app/uploads \
    app-backend:1.0
}
SH
}

passed=0
failed=0
run_case() {
  local label="$1" expect="$2" expect_text="${3:-}" expect_note="" out rc ok=1
  [ -z "$expect_text" ] || expect_note="、提示里有「${expect_text}」"
  out="$(bash "$WORK/scripts/check-prod-config-contract.sh" 2>&1)"; rc=$?
  [ "$rc" -eq "$expect" ] || ok=0
  if [ -n "$expect_text" ] && ! printf '%s\n' "$out" | grep -qF -- "$expect_text"; then ok=0; fi
  if [ "$ok" = 1 ]; then
    passed=$((passed + 1)); echo "PASS ${label}"
  else
    failed=$((failed + 1)); echo "FAIL ${label} — 期望退出码 ${expect}${expect_note}, 实际退出码 ${rc}"; echo "$out" | sed 's/^/    /'
  fi
}
rewrite() {
  # 用 perl 做字面替换（不解释正则里的特殊字符）；替换后必须确实变了，否则这个场景不算数。
  # 原文和新文经环境变量传进去：当成参数传的话，以「-e」开头的那段（部署脚本里 -e CORS_ORIGINS=…）会被 perl 当成自己的选项
  local file="$1" from="$2" to="$3" before after
  before="$(cat "$file")"
  FROM="$from" TO="$to" perl -0pi -e 'BEGIN { ($from, $to) = @ENV{qw(FROM TO)} } s/\Q$from\E/$to/g' "$file"
  after="$(cat "$file")"
  [ "$before" != "$after" ] || { echo "场景没有生效: $file 里的 [$from] 没有被替换" >&2; exit 3; }
}

stage
run_case '① 两处各写一处、值相同：通过' 0

stage; rewrite "$PROD" 'CORS_ORIGINS: https://one.example.test' 'CORS_ORIGINS: https://two.example.test'
run_case '② 只改了 compose 里的值：不通过' 1 'must agree on CORS_ORIGINS'

stage; rewrite "$DEPLOY_LIB" '-e CORS_ORIGINS=https://one.example.test' '-e CORS_ORIGINS=https://two.example.test'
run_case '③ 只改了部署脚本里的值：不通过' 1 'must agree on CORS_ORIGINS'

stage; rewrite "$PROD" '      CORS_ORIGINS: https://one.example.test
' ''
run_case '④ compose 里没有 CORS_ORIGINS：不通过' 1 'production compose must define CORS_ORIGINS exactly once'

stage; rewrite "$PROD" '      CORS_ORIGINS: https://one.example.test' '      CORS_ORIGINS: https://one.example.test
      CORS_ORIGINS: https://two.example.test'
run_case '⑤ compose 里写了两处：不通过' 1 'production compose must define CORS_ORIGINS exactly once'

stage; rewrite "$DEPLOY_LIB" '    -e CORS_ORIGINS=https://one.example.test \
' ''
run_case '⑥ 部署脚本没有传 CORS_ORIGINS：不通过' 1 'exactly once'

stage
rewrite "$PROD" 'CORS_ORIGINS: https://one.example.test' 'CORS_ORIGINS: https://elsewhere.example.test,https://more.example.test'
rewrite "$DEPLOY_LIB" '-e CORS_ORIGINS=https://one.example.test' '-e CORS_ORIGINS=https://elsewhere.example.test,https://more.example.test'
run_case '⑦ 两边一起换成同一个新值（可以是一串）：照旧通过——钉的是一致，不是把值写死' 0

echo "通过 $passed 项, 未通过 $failed 项"
[ "$failed" -eq 0 ] || exit 1

# 最后对真实源码树跑一次（当前源码应当是合格的）
if out="$(bash "$CONTRACT" 2>&1)"; then
  echo "PASS ⑧ 真实源码树: $out"
else
  echo "FAIL ⑧ 真实源码树未通过契约: $out"; exit 1
fi
