#!/bin/bash
# 需求-功能对齐检查（WARN 默认；ALIGNMENT_BLOCK=1 时阻断）
# 台账与检查器在 Agent 治理工作区；本脚本只读调用，不改源码。
set -uo pipefail
AGENT_ROOT="${AIGICRM_AGENT_ROOT:-$HOME/东来/Agent}"
ALIGNMENT_PROJECT="${ALIGNMENT_PROJECT:-$AGENT_ROOT/05-领域/01-工程/10-项目/aigicrm/04-核心资产/alignment/project.yaml}"
TRACE_PY="${TRACE_PY:-$AGENT_ROOT/10-公共知识/01-技能/requirements-alignment/scripts/trace.py}"

if [ ! -f "$ALIGNMENT_PROJECT" ] || [ ! -f "$TRACE_PY" ]; then
  echo "⚠️  alignment 台账或 trace.py 不存在，跳过（不阻断）"
  exit 0
fi

LOG=/tmp/gate-alignment.log
python3 "$TRACE_PY" --project "$ALIGNMENT_PROJECT" > "$LOG" 2>&1
rc=$?
grep -E '^counts:' "$LOG" | tail -1 || true
if [ "$rc" -ne 0 ]; then
  echo "⚠️  alignment 检查器执行失败（不阻断；需排查 trace.py/台账）"
  exit 0
fi

if [ "${ALIGNMENT_BLOCK:-0}" = "1" ]; then
  python3 "$TRACE_PY" --project "$ALIGNMENT_PROJECT" --strict >/dev/null 2>&1
  exit $?
fi
exit 0
