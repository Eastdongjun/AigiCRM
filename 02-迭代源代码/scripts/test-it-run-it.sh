#!/usr/bin/env bash
# scripts/it/run-it.sh「真库集成测试入口」的行为测试(2026-12-08, QUALITY-BASE-DELTA-20261208 S2)
#
# 背景: 真库集成测试只在 it 档里由 failsafe 跑, 这个脚本是本机与 CI 共用的入口。
#   它自己不实现任何检查, 所以要钉住的是: 调的是不是对的 Maven 命令、环境不具备时是不是干脆地拒绝、
#   结论是不是如实转达(Maven 的退出码、跳过的条数)。库起不来必须是红不是跳过——这一条不在本测试里模拟
#   (需要真的连不上 Docker), 由沙箱挡掉套接字的负例取证覆盖。
#
# 验证(mvn / pgrep / git 都换成记录参数的替身, 不联网、不起容器):
#   ① 不认识的参数 → 2, 不调 Maven
#   ② AIGI_IT_MODE 不是 empty/prodcopy → 2, 不调 Maven
#   ③ 有别的构建在跑 → 2, 不调 Maven
#   ④ 默认完整模式: 在 aigicrm-backend 目录下调 `mvn -B verify -Pit`, 标题写明取数方式=empty, 汇总如实转达 → 0
#   ⑤ --it-only: 调的是只跑集成测试的那串目标, 标题注明不算交付证据
#   ⑥ AIGI_IT_MODE=prodcopy: 原样传给 Maven, 标题写明 prodcopy
#   ⑦ Maven 失败 → 退出码跟 Maven 一致, 汇总照样打印
#   ⑧ 汇总里有跳过 → 明确提示(真库集成测试不允许静默跳过)
#   ⑨ 没有汇总文件 → 明确提示, 退出码跟 Maven 一致
set -uo pipefail

SELF_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TARGET="$SELF_DIR/it/run-it.sh"
fail() { echo "FAIL: $*" >&2; exit 1; }
[ -f "$TARGET" ] || fail "缺少 $TARGET"
BACKEND="$(cd "$SELF_DIR/../aigicrm-backend" && pwd)"

T="$(mktemp -d "${TMPDIR:-/tmp}/aigicrm-it-run-it-test.XXXXXX")"
trap 'rm -rf "$T" "$BACKEND/target/failsafe-reports/failsafe-summary.xml"' EXIT
mkdir -p "$T/bin"

# 替身: mvn 记下工作目录、参数和取数方式, 按需写一份汇总, 再按指定退出码结束
cat > "$T/bin/mvn" <<'FAKE'
#!/usr/bin/env bash
{
  echo "cwd=$PWD"
  echo "mode=${AIGI_IT_MODE:-<未设>}"
  echo "args=$*"
} > "$FAKE_MVN_LOG"
if [ -n "${FAKE_SUMMARY:-}" ]; then
  mkdir -p target/failsafe-reports
  printf '%s\n' "$FAKE_SUMMARY" > target/failsafe-reports/failsafe-summary.xml
fi
exit "${FAKE_MVN_RC:-0}"
FAKE
# 替身: pgrep 用退出码告诉脚本「有没有别的构建在跑」
cat > "$T/bin/pgrep" <<'FAKE'
#!/usr/bin/env bash
exit "${FAKE_BUSY:-1}"
FAKE
# 替身: git 只负责报一个提交号
cat > "$T/bin/git" <<'FAKE'
#!/usr/bin/env bash
echo 0123abcd
FAKE
chmod +x "$T/bin/mvn" "$T/bin/pgrep" "$T/bin/git"
export PATH="$T/bin:$PATH"
export FAKE_MVN_LOG="$T/mvn.log"

MVN_WAS_CALLED=0
run_it() { # 输出进 $T/out, 退出码进 RC; Maven 被调用过记进 MVN_WAS_CALLED
  : > "$T/mvn.log"
  RC=0
  bash "$TARGET" "$@" > "$T/out" 2>&1 < /dev/null || RC=$?
  MVN_WAS_CALLED=0
  [ -s "$T/mvn.log" ] && MVN_WAS_CALLED=1
}
out() { cat "$T/out"; }
mvn_field() { sed -n "s/^$1=//p" "$T/mvn.log"; }
PASSED=0

# ---- ① 不认识的参数 ----
run_it --no-such-flag
[ "$RC" -eq 2 ] || fail "不认识的参数应退出 2, 实际 rc=${RC}; 输出: $(out)"
grep -q '不认识的参数' "$T/out" || fail "应说明是参数不对: $(out)"
[ "$MVN_WAS_CALLED" -eq 0 ] || fail "参数不对时不应调用 Maven: $(cat "$T/mvn.log")"
PASSED=$((PASSED + 1)); echo "  ok  ① 不认识的参数：退出 2, 没调 Maven"

# ---- ② 取数方式不对 ----
AIGI_IT_MODE=bogus run_it
[ "$RC" -eq 2 ] || fail "取数方式不对应退出 2, 实际 rc=${RC}; 输出: $(out)"
grep -q '只能是 empty 或 prodcopy' "$T/out" || fail "应说明取数方式不对: $(out)"
[ "$MVN_WAS_CALLED" -eq 0 ] || fail "取数方式不对时不应调用 Maven: $(cat "$T/mvn.log")"
PASSED=$((PASSED + 1)); echo "  ok  ② 取数方式不对：退出 2, 没调 Maven"

# ---- ③ 有别的构建在跑 ----
FAKE_BUSY=0 run_it
[ "$RC" -eq 2 ] || fail "有别的构建在跑应退出 2, 实际 rc=${RC}; 输出: $(out)"
grep -q '有别的构建' "$T/out" || fail "应说明是有别的构建在跑: $(out)"
[ "$MVN_WAS_CALLED" -eq 0 ] || fail "有别的构建在跑时不应调用 Maven: $(cat "$T/mvn.log")"
PASSED=$((PASSED + 1)); echo "  ok  ③ 有别的构建在跑：退出 2, 没调 Maven"

# ---- ④ 默认完整模式 ----
rm -f "$BACKEND/target/failsafe-reports/failsafe-summary.xml"
FAKE_SUMMARY='<failsafe-summary result="0" timeout="false"><completed>6</completed><errors>0</errors><failures>0</failures><skipped>0</skipped></failsafe-summary>' run_it
[ "$RC" -eq 0 ] || fail "完整模式 Maven 成功时应退出 0, 实际 rc=${RC}; 输出: $(out)"
[ "$(mvn_field cwd)" = "$BACKEND" ] || fail "应在 aigicrm-backend 目录下调 Maven, 实际: $(mvn_field cwd)"
[ "$(mvn_field args)" = "-B verify -Pit" ] || fail "完整模式的 Maven 参数不对, 实际: $(mvn_field args)"
[ "$(mvn_field mode)" = "<未设>" ] || fail "不设 AIGI_IT_MODE 时不该替它设上, 实际: $(mvn_field mode)"
grep -q '取数方式=empty' "$T/out" || fail "标题应写明取数方式=empty: $(out)"
grep -q '完整' "$T/out" || fail "标题应写明是完整模式: $(out)"
grep -q '共 6 条, 错误 0, 失败 0, 跳过 0' "$T/out" || fail "应如实转达汇总: $(out)"
grep -q 'Maven 退出码 0' "$T/out" || fail "应打印 Maven 的退出码: $(out)"
PASSED=$((PASSED + 1)); echo "  ok  ④ 默认完整模式：verify -Pit、汇总如实转达、退出 0"

# ---- ⑤ --it-only ----
FAKE_SUMMARY='<failsafe-summary result="0" timeout="false"><completed>6</completed><errors>0</errors><failures>0</failures><skipped>0</skipped></failsafe-summary>' run_it --it-only
[ "$RC" -eq 0 ] || fail "--it-only 在 Maven 成功时应退出 0, 实际 rc=${RC}; 输出: $(out)"
case "$(mvn_field args)" in
  *failsafe:integration-test*failsafe:verify*-Pit*) ;;
  *) fail "--it-only 应跑 failsafe 的两个目标, 实际: $(mvn_field args)" ;;
esac
grep -q '不算交付证据' "$T/out" || fail "--it-only 应注明不算交付证据: $(out)"
PASSED=$((PASSED + 1)); echo "  ok  ⑤ --it-only：只跑集成测试的目标, 注明不算交付证据"

# ---- ⑥ prodcopy 透传 ----
FAKE_SUMMARY='<failsafe-summary result="0" timeout="false"><completed>6</completed><errors>0</errors><failures>0</failures><skipped>0</skipped></failsafe-summary>' AIGI_IT_MODE=prodcopy run_it
[ "$RC" -eq 0 ] || fail "prodcopy 模式在 Maven 成功时应退出 0, 实际 rc=${RC}; 输出: $(out)"
[ "$(mvn_field mode)" = "prodcopy" ] || fail "AIGI_IT_MODE 应原样传给 Maven, 实际: $(mvn_field mode)"
grep -q '取数方式=prodcopy' "$T/out" || fail "标题应写明取数方式=prodcopy: $(out)"
PASSED=$((PASSED + 1)); echo "  ok  ⑥ AIGI_IT_MODE=prodcopy：原样传给 Maven"

# ---- ⑦ Maven 失败 ----
FAKE_MVN_RC=1 FAKE_SUMMARY='<failsafe-summary result="1" timeout="false"><completed>6</completed><errors>1</errors><failures>0</failures><skipped>0</skipped></failsafe-summary>' run_it
[ "$RC" -eq 1 ] || fail "Maven 失败时退出码应跟 Maven 一致(1), 实际 rc=${RC}; 输出: $(out)"
grep -q '共 6 条, 错误 1, 失败 0, 跳过 0' "$T/out" || fail "Maven 失败时也应打印汇总: $(out)"
PASSED=$((PASSED + 1)); echo "  ok  ⑦ Maven 失败：退出码跟 Maven 一致, 汇总照样打印"

# ---- ⑧ 有跳过 ----
FAKE_SUMMARY='<failsafe-summary result="254" timeout="false"><completed>6</completed><errors>0</errors><failures>0</failures><skipped>2</skipped></failsafe-summary>' run_it --it-only
grep -q '跳过 2' "$T/out" || fail "应转达跳过的条数: $(out)"
grep -q '有用例被跳过' "$T/out" || fail "有跳过时应明确提示: $(out)"
PASSED=$((PASSED + 1)); echo "  ok  ⑧ 汇总里有跳过：明确提示"

# ---- ⑨ 没有汇总文件 ----
rm -f "$BACKEND/target/failsafe-reports/failsafe-summary.xml"
FAKE_MVN_RC=1 run_it --it-only
[ "$RC" -eq 1 ] || fail "没有汇总时退出码应跟 Maven 一致(1), 实际 rc=${RC}; 输出: $(out)"
grep -q '没有生成 failsafe 汇总' "$T/out" || fail "没有汇总时应明确提示: $(out)"
PASSED=$((PASSED + 1)); echo "  ok  ⑨ 没有汇总文件：明确提示, 退出码跟 Maven 一致"

# ---- 参考: 「Docker 没起来」这一支 ----
if [ -S "${HOME}/.docker/run/docker.sock" ] || [ -S /var/run/docker.sock ]; then
  echo "  参考  本机有 Docker 套接字, 「Docker 没起来」那一支(退出 2)在这里不模拟; 由挡掉套接字的负例取证覆盖"
else
  run_it --it-only
  [ "$RC" -eq 2 ] || fail "Docker 没起来应退出 2, 实际 rc=${RC}; 输出: $(out)"
  grep -q 'Docker 没起来' "$T/out" || fail "应说明是 Docker 没起来: $(out)"
  PASSED=$((PASSED + 1)); echo "  ok  ⑩ Docker 没起来：退出 2, 没调 Maven"
fi

echo "通过 ${PASSED} 项"
