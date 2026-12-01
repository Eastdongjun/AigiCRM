#!/usr/bin/env bash
# verify-perm-matrix.sh 解析失败守卫的行为测试（2026-12-01 补；此前这个脚本一跑就要连测试服，守卫没有任何行为测试）。
#
# 背景: tier_check 里判断"python 解析失败"的守卫原写作 [ "$GOT" = "PARSE_ERR:"* ]，
#       POSIX [ ] 里 * 是字面量，守卫永不触发（shellcheck SC2081），解析失败被报成"集合不一致"（失败仍会报，只是归因错）。
# 验什么: 从被测脚本原样抽出 parse_failed 函数——"PARSE_ERR:" 开头必须判为解析失败，其余输入必须放行；
#         再用修复前的写法跑同一组输入做负例自证：旧写法必须判不出，证明本测试在有人改回去时会红。
# 不联网、不读测试账号、不碰服务器。
set -uo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TARGET="$SCRIPT_DIR/verify-perm-matrix.sh"
TMP="$(mktemp -d "${TMPDIR:-/tmp}/aigicrm-pmx-guard-test.XXXXXX")"
trap 'rm -rf "$TMP"' EXIT
PASS=0; FAIL=0
ok()  { echo "PASS: $1"; PASS=$((PASS+1)); }
bad() { echo "FAIL: $1"; FAIL=$((FAIL+1)); }

[ -f "$TARGET" ] || { echo "BLOCKED: 找不到 $TARGET" >&2; exit 2; }

# ① tier_check 必须经 parse_failed 判定（而不是另起一份内联判断）
if grep -q 'if parse_failed "${GOT%%' "$TARGET"; then
  ok "tier_check 经 parse_failed 判定解析失败"
else
  bad "tier_check 未调用 parse_failed（守卫可能被改回内联判断）"
fi

# ② 原样抽出函数体（单行写法：本行以 } 收尾即止；多行写法：到第一个以 } 收尾的行为止）
awk '/^parse_failed\(\) \{/{p=1} p{print} p && /\}[[:space:]]*$/ && !/\{[[:space:]]*$/ {exit}' "$TARGET" > "$TMP/guard.txt"
[ -s "$TMP/guard.txt" ] || { echo "BLOCKED: 抽不出 parse_failed 函数" >&2; exit 2; }
# shellcheck source=/dev/null
source "$TMP/guard.txt"
if type parse_failed >/dev/null 2>&1; then ok "parse_failed 可加载"; else bad "parse_failed 不可加载"; fi

# ③ 修复前的写法，仅作负例（POSIX [ ] 下 * 是字面量）
cat > "$TMP/guard_old.txt" <<'EOF'
parse_failed_old() { [ "$1" = "PARSE_ERR:"* ]; }
EOF
# shellcheck source=/dev/null
source "$TMP/guard_old.txt"

detects() { local fn="$1" input="$2"; "$fn" "$input"; }   # 返回 0 = 判为解析失败
must_detect()    { detects "$1" "$2" && ok "$3: 判为解析失败"     || bad "$3: 应判为解析失败 [$2]"; }
must_not_detect() { detects "$1" "$2" && bad "$3: 不应判为解析失败 [$2]" || ok "$3: 正常应答放行"; }

must_detect     parse_failed "PARSE_ERR:Expecting value: line 1 column 1" "新写法·解析失败"
must_detect     parse_failed "PARSE_ERR:"                                  "新写法·空错误信息"
must_not_detect parse_failed "bot,d2,d21"                                   "新写法·正常集合"
must_not_detect parse_failed ""                                             "新写法·空输出"
must_not_detect parse_failed "PARSE_ERR"                                    "新写法·缺冒号不算"
must_not_detect parse_failed $'a,b\nPARSE_ERR:x'                            "新写法·非开头不算（与首行判定分工一致）"

# ④ 负例自证: 旧写法对同一输入判不出 → 上面 must_detect 的用例在守卫被改回去时必红
if detects parse_failed_old "PARSE_ERR:Expecting value: line 1 column 1"; then
  bad "负例自证失败: 旧写法竟然判出了解析失败, 本测试无法区分新旧写法"
else
  ok "负例自证: 旧写法判不出解析失败（SC2081 复现）, 本测试能抓到回退"
fi

echo "==> verify-perm-matrix 解析失败守卫: PASS=$PASS FAIL=$FAIL"
[ "$FAIL" = "0" ]
