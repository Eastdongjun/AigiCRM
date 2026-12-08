#!/usr/bin/env bash
# Guard daily development automation against accidental remote or production actions.

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

targets=(
  ".githooks/pre-push"
  # 【QUALITY-BASE-DELTA-20261208 S1】仓库根的转调钩子(本目录的上一层)同样是会在 push 时自动执行的东西
  "../.githooks/pre-push"
  ".vscode/extensions.json"
  ".vscode/settings.json"
  ".vscode/tasks.json"
  "scripts/dev-evidence.sh"
  "scripts/dev-verify.sh"
  "scripts/install-git-hooks.sh"
  "scripts/verify-sea-claim-matrix.sh"
)

# 【审计 F1 2026-10-21】生产浏览器冒烟脚本(aigicrm-ui/*smoke*.mjs, 曾硬编码生产地址与账号口令)
#   纳入守卫目标: 跟踪+未忽略的冒烟脚本动态枚举, 新增脚本自动覆盖, 不必逐个登记。
while IFS= read -r rel; do
  [ -n "$rel" ] || continue
  targets+=("$rel")
done < <(
  git -C "$ROOT" -c core.quotePath=false ls-files --cached --others --exclude-standard -- aigicrm-ui 2>/dev/null |
    grep -E '^aigicrm-ui/[^/]*smoke[^/]*\.mjs$' || true
)

# 【2026-12-08 QUALITY-BASE-DELTA-20261208】两处更正。这份守卫从 12-01 起在主开发分支上一直是红的, 而它只在
#   dev-verify.sh changed(且要有脚本改动)里跑, 所以没人发现。现在它进了契约全集, 判定由
#   scripts/test-check-dev-automation-safety.sh 用夹具逐条钉住; 改这份守卫必须同时跑它。
#   ① deploy-(backend|frontend|db) 前面要求一个边界(见下方 forbidden)。dev-verify.sh 调用的两个**测试**脚本
#      test-deploy-backend-runtime.sh、test-deploy-db-postassert.sh 不是部署命令, 旧规则把名字里的
#      deploy-backend / deploy-db 当成了部署。边界字符排除字母、数字、下划线和连字符: 常见的真实调用
#      (scripts/deploy-db.sh、./deploy-backend.sh、行首) 仍然拦。
#   ② verify-sea-claim-matrix.sh 是对测试环境的验收脚本(人工执行, 或 dev-verify.sh sea-matrix 单独跑), 本来就要
#      ssh 到测试服查库、看容器日志。只对这一个脚本、只放行「测试服别名作为完整一词出现」的行; 它的其余行照查,
#      别的自动化脚本连测试服也照拦——钩子和门禁不应该依赖远程环境。
TEST_HOST_EXEMPT='scripts/verify-sea-claim-matrix.sh'
TEST_HOST_LINE='(^|[^[:alnum:]_.-])aigicrm-test([^[:alnum:]_.-]|$)'

forbidden='(^|[;&|[:space:]])(ssh|scp|rsync|mysql|flyway|docker([[:space:]]+compose)?|kubectl|helm)([[:space:]]|$)|git[[:space:]]+(push|commit|add|reset|checkout)|(^|[^[:alnum:]_-])deploy-(backend|frontend|db)|auto-pipeline|smoke-test\.sh[[:space:]]+prod|prod(uction)?[[:space:]]+(deploy|migration|smoke)'

status=0
for rel in "${targets[@]}"; do
  path="$ROOT/$rel"
  [ -f "$path" ] || continue

  # 【2026-09-12 加固】原写法 `grep -nE "$forbidden" || true` 把**两种**非零退出
  #   一律吞掉：exit 1 = 无匹配（正常），exit 2 = 正则/IO 错误（异常）。
  #   若 $forbidden 变成非法正则，grep 退 2 却被 `|| true` 掩盖 ⇒
  #   安全守卫**静默通过**（假绿）。实测当前 pattern 可编译（退 1 而非 2），
  #   故风险为 DORMANT；此处按 fail-closed 加固，避免日后变成真实缺陷。
  body="$(sed -E '/^[[:space:]]*#/d; s/#.*$//' "$path")"
  if [ "$rel" = "$TEST_HOST_EXEMPT" ]; then
    # 测试服别名的行只在验收脚本里放行; 别名后面还接着字符的(如 aigicrm-test.example.com)不算
    body="$(printf '%s\n' "$body" | { grep -vE "$TEST_HOST_LINE" || true; })"
  fi
  set +e
  matches="$(
    printf '%s\n' "$body" |
      grep -nE "$forbidden"
  )"
  rc=$?
  set -e
  if [ "$rc" -eq 2 ]; then
    echo "FAIL: 禁用模式正则/IO 错误（安全守卫无法执行，拒绝静默通过）: $rel" >&2
    status=1
    continue
  fi
  if [ -n "$matches" ]; then
    echo "FAIL: unsafe automation command pattern in $rel" >&2
    echo "$matches" >&2
    status=1
  fi
done

if [ "$status" -eq 0 ]; then
  echo "PASS: daily development automation contains no forbidden remote/deploy patterns."
fi

exit "$status"
