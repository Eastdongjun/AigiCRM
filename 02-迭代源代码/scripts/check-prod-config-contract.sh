#!/usr/bin/env bash
# Guard production-sensitive configuration against weak defaults.

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
APP_CONFIG="$ROOT/aigicrm-backend/src/main/resources/application.yml"
COMPOSE="$ROOT/docker-compose.prod.yml"
BASE_COMPOSE="$ROOT/docker-compose.yml"

fail() {
  echo "FAIL: $*" >&2
  exit 1
}

grep -Fq 'password: ${DB_PASSWORD}' "$APP_CONFIG" \
  || fail 'application.yml must require DB_PASSWORD without a fallback'
! grep -Fq '${DB_PASSWORD:' "$APP_CONFIG" \
  || fail 'application.yml must not define a DB_PASSWORD fallback'
grep -Fq 'secret: ${JWT_SECRET}' "$APP_CONFIG" \
  || fail 'application.yml must require JWT_SECRET without a fallback'
! grep -Fq '${JWT_SECRET:' "$APP_CONFIG" \
  || fail 'application.yml must not define a JWT_SECRET fallback'

grep -Fq 'MYSQL_ROOT_PASSWORD: ${DB_PASSWORD:?DB_PASSWORD 未设置' "$COMPOSE" \
  || fail 'production compose must require DB_PASSWORD for the MySQL root password'
grep -Fq 'DB_USER: ${APP_DB_USER:?APP_DB_USER 未设置' "$COMPOSE" \
  || fail 'production compose must require APP_DB_USER for the backend application account'
grep -Fq 'DB_PASSWORD: ${APP_DB_PASSWORD:?APP_DB_PASSWORD 未设置' "$COMPOSE" \
  || fail 'production compose must require APP_DB_PASSWORD for the backend application account'
grep -Fq 'JWT_SECRET: ${JWT_SECRET:?JWT_SECRET 未设置}' "$COMPOSE" \
  || fail 'production compose must require JWT_SECRET'
grep -Fq 'SPRING_PROFILES_ACTIVE: ${SPRING_PROFILES_ACTIVE:-prod}' "$COMPOSE" \
  || fail 'production compose must default SPRING_PROFILES_ACTIVE to prod'
grep -Fq 'TENANT_ENABLE: ${TENANT_ENABLE:?' "$COMPOSE" \
  || fail 'production compose must require TENANT_ENABLE explicitly (no silent false default; backend fail-closed in prod)'
grep -Fq 'OSS_ACCESS_KEY_ID: ${OSS_ACCESS_KEY_ID:-}' "$COMPOSE" \
  || fail 'production compose must not ship an OSS access key placeholder default'
grep -Fq 'OSS_ACCESS_KEY_SECRET: ${OSS_ACCESS_KEY_SECRET:-}' "$COMPOSE" \
  || fail 'production compose must not ship an OSS access secret placeholder default'
grep -Fq 'OSS_BUCKET_NAME: ${OSS_BUCKET_NAME:-}' "$COMPOSE" \
  || fail 'production compose must not ship an OSS bucket placeholder default'
! grep -Eq 'your-(key|secret|bucket)' "$COMPOSE" \
  || fail 'production compose must not contain OSS placeholder defaults'
grep -Fq '"127.0.0.1:3306:3306"' "$COMPOSE" \
  || fail 'production MySQL port must bind to loopback only'
grep -Fq '"127.0.0.1:8080:8080"' "$COMPOSE" \
  || fail 'production backend port must bind to loopback only'

# 基础 compose（测试服 / 本地开发）：默认值同样不得带占位密钥，来源名单的默认值里不得写死 IP 地址。
# 空默认的断言带上收尾的 "}"：不带的话，"${X:-占位值}" 也算匹配，钉不住。
grep -Fq 'OSS_ACCESS_KEY_ID: ${OSS_ACCESS_KEY_ID:-}' "$BASE_COMPOSE" \
  || fail 'base compose must not ship an OSS access key placeholder default'
grep -Fq 'OSS_ACCESS_KEY_SECRET: ${OSS_ACCESS_KEY_SECRET:-}' "$BASE_COMPOSE" \
  || fail 'base compose must not ship an OSS access secret placeholder default'
grep -Fq 'OSS_BUCKET_NAME: ${OSS_BUCKET_NAME:-}' "$BASE_COMPOSE" \
  || fail 'base compose must not ship an OSS bucket placeholder default'
! grep -Eq 'your-(key|secret|bucket)' "$BASE_COMPOSE" \
  || fail 'base compose must not contain OSS placeholder defaults'
! grep -Eq '^[[:space:]]*CORS_ORIGINS:.*[0-9]{1,3}(\.[0-9]{1,3}){3}' "$BASE_COMPOSE" \
  || fail 'base compose must not hardcode an IP address in the CORS_ORIGINS default'

# 【2026-12-12】允许跨域的来源写了两处：生产 compose 里一处，部署脚本起生产后端时传的 -e CORS_ORIGINS 又一处
# （生产后端由 scripts/deploy-lib.sh 用 docker run 起，不经过 compose）。两处必须一样：哪一边改了、另一边没跟上，
# 按 compose 起出来的和按部署脚本起出来的就不一致，跨域预检时灵时不灵。这里只钉「各写一处、两处相同」，不把值写死。
DEPLOY_LIB="$ROOT/scripts/deploy-lib.sh"
COMPOSE_CORS="$(grep -E '^[[:space:]]*CORS_ORIGINS:' "$COMPOSE" | sed -E 's/^[[:space:]]*CORS_ORIGINS:[[:space:]]*//' | sort -u || true)"
DEPLOY_CORS="$(grep -oE -- '-e CORS_ORIGINS=[^[:space:]\\]+' "$DEPLOY_LIB" | sed -E 's/^-e CORS_ORIGINS=//' | sort -u || true)"
[ "$(printf '%s\n' "$COMPOSE_CORS" | grep -c .)" = 1 ] \
  || fail 'production compose must define CORS_ORIGINS exactly once'
[ "$(printf '%s\n' "$DEPLOY_CORS" | grep -c .)" = 1 ] \
  || fail 'deploy-lib.sh must pass CORS_ORIGINS to the production backend exactly once'
[ "$COMPOSE_CORS" = "$DEPLOY_CORS" ] \
  || fail "production compose and deploy-lib.sh must agree on CORS_ORIGINS (compose: '$COMPOSE_CORS', deploy-lib: '$DEPLOY_CORS')"

echo 'PASS: production config requires explicit secrets and loopback-only internal ports, and compose agrees with deploy-lib.sh on CORS_ORIGINS.'
