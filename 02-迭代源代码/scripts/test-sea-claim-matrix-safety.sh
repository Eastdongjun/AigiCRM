#!/usr/bin/env bash
# verify-sea-claim-matrix.sh 的安全闸门行为测试(不联网、不连库; 挂在 dev-verify.sh contracts 里):
#   地址闸门 / 写开关 / run 模式前置 必须拦住, 合法输入必须放行; 脚本自带的离线负例自证必须全绿,
#   且把断言或闸门改坏时自证必须变红(证明自证不是空转)。
# 【2026-12-05】随矩阵补齐同步更新: 原测试按"预检桩"的输入约定(AIGICRM_MATRIX_APPLICANT_USER 等)写,
#   这些变量从未被实现; 现约定 = 测试地址 + 显式写开关 + run 需要 admin 角色账号(AIGI_TEST_USER / AIGI_TEST_PASS)。
set -u

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
MATRIX="$ROOT/scripts/verify-sea-claim-matrix.sh"
fails=0
expect_blocked() { # $1=说明 其余=命令 → 必须以非 0 退出
  local label="$1"; shift
  if "$@" >/dev/null 2>&1; then echo "FAIL: $label should be blocked" >&2; fails=$((fails+1)); else echo "PASS: $label is blocked"; fi
}
expect_pass() { # $1=说明 其余=命令 → 必须以 0 退出
  local label="$1"; shift
  if "$@" >/dev/null 2>&1; then echo "PASS: $label"; else echo "FAIL: $label should pass" >&2; fails=$((fails+1)); fi
}
expect_selftest() { # $1=说明 $2=期望退出码 $3=SELF_TEST_BREAK 的值(空=不破坏)
  local out rc
  out="$(env SELF_TEST_BREAK="$3" bash "$MATRIX" --self-test 2>&1)"; rc=$?
  if [ "$rc" = "$2" ]; then echo "PASS: $1"; else echo "FAIL: $1 (rc=$rc 期望 $2)" >&2; printf '%s\n' "$out" >&2; fails=$((fails+1)); fi
}

# 隔离本机部署 env 的影响: 唯一的生产主机 = prod.internal, 不放行任何 TEST_HOST
ISOLATE=(MATRIX_DENY_HOSTS=prod.internal MATRIX_TEST_HOSTS= AIGICRM_MATRIX_ALLOWED_HOSTS=)
LOCAL="http://127.0.0.1:8080"

expect_blocked "missing base URL" env "${ISOLATE[@]}" bash "$MATRIX" preflight
expect_blocked "non-test base URL" env "${ISOLATE[@]}" AIGICRM_MATRIX_BASE_URL="https://production.example" bash "$MATRIX" preflight
expect_blocked "production host is refused even with every opt-in (run)" env "${ISOLATE[@]}" AIGICRM_MATRIX_BASE_URL="https://prod.internal" AIGICRM_MATRIX_ALLOW_MUTATION=1 AIGI_TEST_PASS=x bash "$MATRIX" run
expect_blocked "mutation without explicit opt-in (preflight)" env "${ISOLATE[@]}" AIGICRM_MATRIX_BASE_URL="$LOCAL" AIGI_TEST_PASS=x bash "$MATRIX" preflight
expect_blocked "mutation without explicit opt-in (run)" env "${ISOLATE[@]}" AIGICRM_MATRIX_BASE_URL="$LOCAL" AIGI_TEST_PASS=x bash "$MATRIX" run
expect_blocked "run without admin credential" env "${ISOLATE[@]}" AIGICRM_MATRIX_BASE_URL="$LOCAL" AIGICRM_MATRIX_ALLOW_MUTATION=1 bash "$MATRIX" preflight
expect_blocked "unknown mode" env "${ISOLATE[@]}" AIGICRM_MATRIX_BASE_URL="$LOCAL" AIGICRM_MATRIX_ALLOW_MUTATION=1 AIGI_TEST_PASS=x bash "$MATRIX" execute
expect_pass "local test URL passes preflight with explicit opt-in and admin credential" env "${ISOLATE[@]}" AIGICRM_MATRIX_BASE_URL="$LOCAL" AIGICRM_MATRIX_ALLOW_MUTATION=1 AIGI_TEST_PASS=x bash "$MATRIX" preflight

expect_selftest "script self-test is green" 0 ""
expect_selftest "self-test goes red when expect_eq is broken" 1 expect_eq
expect_selftest "self-test goes red when expect_ok is broken" 1 expect_ok
expect_selftest "self-test goes red when the URL gate is disabled" 1 require_test_url
expect_selftest "self-test goes red when the mutation gate is disabled" 1 require_mutation

if [ "$fails" -eq 0 ]; then
  echo "PASS: sea-claim matrix safety (fails=$fails)"
  exit 0
fi
echo "FAIL: sea-claim matrix safety (fails=$fails)" >&2
exit 1
