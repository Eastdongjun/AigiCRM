#!/bin/bash
# ============================================================
# 真库集成测试的入口（QUALITY-BASE-DELTA-20261208 S2）—— 2026-12-08 新增
#
# 【是什么】起容器化的 MySQL 8.0 与 Redis，应用按生产档启动，连真库跑 aigicrm-backend 里的 *IT.java。
#   它不在 gate.sh / quality-gate.sh / 推送前钩子里：那三个照旧不需要 Docker。
#   每个发布候选定稿前单独跑一次并留证据；主场在 CI（integration-tests 任务，空库）。
#
# 【取数方式】环境变量 AIGI_IT_MODE，不设就是空库（CI 忘了设也碰不到任何真实数据）：
#   empty      重放仓库里的迁移链建库，没有任何业务数据
#   prodcopy   本机留存的生产副本，再跑还没上线的迁移（只在本机用；副本不进仓库、不进日志）
#
# 【用法】
#   bash scripts/it/run-it.sh              # 完整：单元测试 + 打包 + 集成测试 + 覆盖率检查。结论以它为准
#   bash scripts/it/run-it.sh --it-only    # 只跑集成测试，改用例时快速反馈；不算交付证据（不跑覆盖率检查）
#   AIGI_IT_MODE=prodcopy bash scripts/it/run-it.sh
#
# 【退出码】0=全过；1=有用例失败；2=环境不具备（有别的构建在跑、Docker 没起来、参数不对）
#   库起不来是用例红，不是跳过，所以这里不对起不来做任何兜底。
#
# 【不在别的构建旁边跑】与 gate.sh 同一台机器上并发会互相拖慢、造成超时假红，开头先看有没有在跑的。
# 行为测试(不联网): scripts/test-it-run-it.sh
# ============================================================
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
BACKEND="$(cd "$SCRIPT_DIR/../../aigicrm-backend" && pwd)"
MODE="${AIGI_IT_MODE:-empty}"
usage_error() { echo "用法: bash scripts/it/run-it.sh [--it-only]   （取数方式经 AIGI_IT_MODE=empty|prodcopy 指定）" >&2; exit 2; }

case "$MODE" in
  empty|prodcopy) ;;
  *) echo "❌ AIGI_IT_MODE 只能是 empty 或 prodcopy，当前为: $MODE" >&2; usage_error ;;
esac

IT_ONLY=0
for arg in "$@"; do
  case "$arg" in
    --it-only) IT_ONLY=1 ;;
    *) echo "❌ 不认识的参数: $arg" >&2; usage_error ;;
  esac
done

if pgrep -f "org.apache.maven|sonar-scanner|@sonar/scan|gate.sh|quality-gate.sh|dev-verify.sh|vitest" > /dev/null 2>&1; then
  echo "❌ 有别的构建、门禁或扫描在跑，先等它结束（并发的 Maven 会互相拖慢，造成超时假红）" >&2
  exit 2
fi

# 只看套接字在不在，不去调 Docker 自己的命令：真起不来由用例报出来
if [ ! -S "${HOME}/.docker/run/docker.sock" ] && [ ! -S /var/run/docker.sock ]; then
  echo "❌ Docker 没起来（找不到 ${HOME}/.docker/run/docker.sock 与 /var/run/docker.sock）" >&2
  exit 2
fi

echo "=== 真库集成测试  $(date '+%F %T')  取数方式=$MODE  $( [ "$IT_ONLY" = 1 ] && echo '只跑集成测试（不算交付证据）' || echo '完整' )"
echo "提交: $(git -C "$BACKEND/.." rev-parse --short=8 HEAD 2>/dev/null || echo 未知)   后端工作区改动数: $(git -C "$BACKEND/.." status --short -- aigicrm-backend | wc -l | tr -d ' ')"

START=$(date +%s)
RC=0
if [ "$IT_ONLY" = 1 ]; then
  # 单元测试不跑，也就没有覆盖率可言；只把探针挂上（failsafe 的 argLine 依赖它）
  ( cd "$BACKEND" && mvn -B test-compile jacoco:prepare-agent failsafe:integration-test failsafe:verify -Pit ) || RC=$?
else
  ( cd "$BACKEND" && mvn -B verify -Pit ) || RC=$?
fi
ELAPSED=$(( $(date +%s) - START ))

SUMMARY="$BACKEND/target/failsafe-reports/failsafe-summary.xml"
if [ -f "$SUMMARY" ]; then
  LINE="$(tr -d '\n' < "$SUMMARY")"
  COMPLETED="$(printf '%s' "$LINE" | sed -nE 's/.*<completed>([0-9]+)<\/completed>.*/\1/p')"
  ERRORS="$(printf '%s' "$LINE" | sed -nE 's/.*<errors>([0-9]+)<\/errors>.*/\1/p')"
  FAILURES="$(printf '%s' "$LINE" | sed -nE 's/.*<failures>([0-9]+)<\/failures>.*/\1/p')"
  SKIPPED="$(printf '%s' "$LINE" | sed -nE 's/.*<skipped>([0-9]+)<\/skipped>.*/\1/p')"
  echo "集成测试汇总: 共 ${COMPLETED:-?} 条, 错误 ${ERRORS:-?}, 失败 ${FAILURES:-?}, 跳过 ${SKIPPED:-?}   （逐条结果在 aigicrm-backend/target/failsafe-reports/）"
  if [ "${SKIPPED:-0}" != 0 ]; then
    echo "⚠️  有用例被跳过——真库集成测试不允许静默跳过，去看 failsafe-reports 里的原因"
  fi
else
  echo "⚠️  没有生成 failsafe 汇总（${SUMMARY}）——构建在集成测试之前就失败了"
fi
echo "Maven 退出码 $RC   用时 $ELAPSED 秒   $(date '+%H:%M:%S')"
exit "$RC"
