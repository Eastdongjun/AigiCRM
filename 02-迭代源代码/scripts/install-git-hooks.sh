#!/usr/bin/env bash
# Install or remove repository-local Git hooks for AIGICRM.
# This only changes .git/config in the current checkout (and the executable bits of the hook scripts).

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"   # 源码目录（02-迭代源代码）
MODE="${1:-install}"
HOOKS_PATH="$ROOT/.githooks"
GATE_FLAG="aigicrm.prePushGate"

fail() {
  echo "FAIL: $*" >&2
  exit 1
}

# 【QUALITY-BASE-DELTA-20261208 S1】仓库根与源码目录隔着一层：git 按仓库根解析 core.hooksPath 的相对值，
# 而钩子在源码目录的 .githooks/ 下。两种装法都认：
#   forward —— core.hooksPath=.githooks（仓库根），根上的转调钩子再转给源码目录的钩子；
#              转调要本地配置 aigicrm.prePushGate=true 才生效（本脚本的 install 负责写）。
#   direct  —— core.hooksPath 直接指向源码目录的 .githooks（绝对路径，或相对仓库根的 02-迭代源代码/.githooks）。
repo_top() { (cd "$ROOT" && git rev-parse --show-toplevel); }
hooks_path_value() { (cd "$ROOT" && git config --local --get core.hooksPath || true); }
gate_flag_value() { (cd "$ROOT" && git config --local --get "$GATE_FLAG" || true); }

classify() {  # $1=core.hooksPath 的当前值 → none | forward | direct | other
  local current="$1" top rel
  [ -n "$current" ] || { echo none; return; }
  top="$(repo_top)"; rel="${ROOT#"$top"/}"
  case "$current" in
    "$HOOKS_PATH"|"$rel/.githooks") echo direct ;;
    .githooks|"$top/.githooks") echo forward ;;
    *) echo other ;;
  esac
}

install_hooks() {
  cd "$ROOT"
  git rev-parse --show-toplevel >/dev/null
  local top current kind
  top="$(repo_top)"; current="$(hooks_path_value)"; kind="$(classify "$current")"
  [ -f "$top/.githooks/pre-push" ] || fail "缺少仓库根的转调钩子 $top/.githooks/pre-push"
  chmod +x "$top/.githooks/pre-push" "$HOOKS_PATH/pre-push" "$ROOT/scripts/dev-verify.sh" "$ROOT/scripts/verify-sea-claim-matrix.sh"
  case "$kind" in
    none|forward)
      git config --local core.hooksPath .githooks
      git config --local "$GATE_FLAG" true
      echo "PASS: installed local Git hooks: $top/.githooks/pre-push -> $HOOKS_PATH/pre-push"
      ;;
    direct)
      echo "PASS: local Git hooks already installed at $HOOKS_PATH/pre-push (core.hooksPath=$current)"
      ;;
    other)
      fail "core.hooksPath is already set to '$current'; refusing to overwrite it"
      ;;
  esac
}

uninstall_hooks() {
  cd "$ROOT"
  local current kind
  current="$(hooks_path_value)"; kind="$(classify "$current")"
  if [ "$kind" = "other" ]; then
    echo "SKIP: core.hooksPath is not managed by this script ($current)"
    return
  fi
  [ "$(gate_flag_value)" = "" ] || git config --local --unset "$GATE_FLAG"
  [ -z "$current" ] || git config --local --unset core.hooksPath
  echo "PASS: removed local Git hooks"
}

status_hooks() {
  cd "$ROOT"
  local current kind active=no
  current="$(hooks_path_value)"; kind="$(classify "$current")"
  case "$kind" in
    forward) [ "$(gate_flag_value)" = "true" ] && active=yes ;;
    direct) active=yes ;;
  esac
  echo "core.hooksPath=${current:-<unset>}"
  echo "mode=$kind  pre-push gate active=$active"
}

case "$MODE" in
  install) install_hooks ;;
  uninstall) uninstall_hooks ;;
  status) status_hooks ;;
  *)
    fail "Usage: scripts/install-git-hooks.sh [install|uninstall|status]"
    ;;
esac
