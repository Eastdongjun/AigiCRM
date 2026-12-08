#!/usr/bin/env bash
# check-dev-automation-safety.sh 的行为测试（2026-12-08，QUALITY-BASE-DELTA-20261208）。
# 守卫是对脚本做文本分析，错法有两个：把不该拦的拦了（误报）、把该拦的放过了（漏报）。
# 这里把守卫拷进一个临时仓库，按场景摆放夹具文件，逐个运行，判定看退出码与输出要点：
#   会自动执行的脚本里：调用 test-deploy-* 两个测试脚本不算部署命令（12-01 起的误报）；
#   真正的部署命令、远程命令、git push 必须拦下，钩子（含仓库根的转调钩子）和动态纳入的冒烟脚本都算；
#   测试环境的验收脚本：带测试服别名 aigicrm-test 的行放行，别的地址、git push、部署命令照拦；
#   测试服别名只对验收脚本放行，长得像别名但不是的也不放行。
# 全部在临时目录里进行，不连任何服务器；最后对真实源码树跑一次。
# 负例自证：GUARD=<改坏的守卫副本> bash scripts/test-check-dev-automation-safety.sh —— 对应用例应当变红。
set -uo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REAL_GUARD="$HERE/check-dev-automation-safety.sh"
GUARD="${GUARD:-$REAL_GUARD}"
BASE="${TMPDIR:-/tmp}"
WORK="$BASE/dev-automation-safety.$$"
REPO="$WORK/repo"
mkdir -p "$REPO/scripts"
trap 'rm -rf "$WORK"' EXIT

passed=0
failed=0

stage() {  # 每个场景一个全新的临时仓库，只放守卫
  rm -rf "$REPO" "$WORK/.githooks"
  mkdir -p "$REPO/scripts"
  cp "$GUARD" "$REPO/scripts/check-dev-automation-safety.sh"
  git -C "$REPO" init -q 2>/dev/null || true
}

put() {  # put <仓库内路径> <内容行…>
  local rel="$1"; shift
  mkdir -p "$REPO/$(dirname "$rel")"
  printf '%s\n' "$@" > "$REPO/$rel"
}

run_case() {  # run_case <名称> <期望退出码> <输出里必须出现的文字…>；以 ! 开头表示不得出现
  local name="$1" want="$2"; shift 2
  local out rc=0 problem="" needle
  out="$(cd "$REPO" && bash scripts/check-dev-automation-safety.sh 2>&1)" || rc=$?
  [ "$rc" -eq "$want" ] || problem="期望退出码 ${want}，实得 ${rc}"
  for needle in "$@"; do
    [ -z "$problem" ] || break
    case "$needle" in
      !*) if printf '%s' "$out" | grep -qF -- "${needle#!}"; then problem="输出里不该出现「${needle#!}」"; fi ;;
      *)  printf '%s' "$out" | grep -qF -- "$needle" || problem="输出里没有「${needle}」" ;;
    esac
  done
  if [ -z "$problem" ]; then
    passed=$((passed + 1)); echo "  ok  $name"
  else
    failed=$((failed + 1)); echo "  FAIL  ${name}：${problem}"
    printf '%s\n' "$out" | sed 's/^/        | /' | head -n 8
  fi
}

PASS_TEXT='PASS: daily development automation'

echo "一、会自动执行的脚本"
stage; put scripts/dev-verify.sh '#!/usr/bin/env bash' 'set -euo pipefail' \
  '# 不要在这里调 deploy-backend.sh，也不要 git push（注释不算）' 'bash scripts/check-secret-scan.sh'
run_case '① 没有违规内容、只在注释里提到部署命令：通过' 0 "$PASS_TEXT"

stage; put scripts/dev-verify.sh 'run bash "$ROOT/scripts/test-deploy-backend-runtime.sh"' \
  'run bash "$ROOT/scripts/test-deploy-db-postassert.sh"'
run_case '② 调用 test-deploy-* 两个测试脚本不算部署命令（12-01 起的误报）' 0 "$PASS_TEXT"

stage; put scripts/dev-verify.sh 'bash scripts/deploy-backend.sh'
run_case '③ 调用真正的部署脚本被拦：scripts/deploy-backend.sh' 1 'unsafe automation command pattern in scripts/dev-verify.sh' 'deploy-backend'

stage; put scripts/dev-verify.sh './deploy-db.sh'
run_case '④ 行首写法的部署命令被拦：./deploy-db.sh' 1 'deploy-db'

stage; put scripts/dev-verify.sh 'run "$ROOT/deploy-frontend.sh"'
run_case '⑤ 变量拼出来的部署命令被拦："$ROOT/deploy-frontend.sh"' 1 'deploy-frontend'

stage; put scripts/dev-verify.sh 'ssh aigicrm-test "docker ps"'
run_case '⑥ 测试服别名只对验收脚本放行：dev-verify.sh 里 ssh 测试服照拦' 1 'ssh aigicrm-test'

stage; put scripts/dev-verify.sh 'git push origin main'
run_case '⑦ git push 被拦' 1 'git push'

echo "二、钩子"
stage; put .githooks/pre-push 'git push'
run_case '⑧ 源码目录里的推送前钩子：git push 被拦' 1 'unsafe automation command pattern in .githooks/pre-push'

stage; put ../.githooks/pre-push 'scp dist/* ops@backup-host:/srv/'
run_case '⑨ 仓库根的转调钩子也在守卫范围里：scp 被拦' 1 '../.githooks/pre-push'

echo "三、动态纳入的冒烟脚本"
stage; put aigicrm-ui/prod-smoke.mjs 'execSync(`set -e; ssh ops@prod-web "curl -s localhost/health"`)'
run_case '⑩ aigicrm-ui 下的冒烟脚本自动纳入：ssh 被拦' 1 'aigicrm-ui/prod-smoke.mjs'

echo "四、测试环境的验收脚本"
stage; put scripts/verify-sea-claim-matrix.sh '#!/usr/bin/env bash' 'set -euo pipefail' \
  "    | ssh aigicrm-test 'set -a; . ~/aigicrm/.env; docker exec -e MYSQL_PWD=\"\$DB_PASSWORD\" -i shared-mysql mysql -uroot -N -B \"\$DB_NAME\"'" \
  "  ssh aigicrm-test \"docker logs --since '5m' ycmn-backend 2>&1\" | grep -F -- \"\$1\""
run_case '⑪ 带测试服别名的 ssh / docker / mysql 行放行（脚本现在的两处写法）' 0 "$PASS_TEXT"

stage; put scripts/verify-sea-claim-matrix.sh 'ssh prod-crm "docker ps"'
run_case '⑫ 验收脚本里连别的地址照拦' 1 'ssh prod-crm'

stage; put scripts/verify-sea-claim-matrix.sh 'ssh aigicrm-test "docker ps"' 'git push origin main'
run_case '⑬ 验收脚本里的 git push 照拦，同一文件里带别名的 ssh 行不报' 1 'git push' '!docker ps'

stage; put scripts/verify-sea-claim-matrix.sh "ssh aigicrm-test.example.com 'docker ps'"
run_case '⑭ 长得像测试服别名、实际是别的地址：不放行' 1 'ssh aigicrm-test.example.com'

stage; put scripts/verify-sea-claim-matrix.sh 'bash scripts/deploy-db.sh'
run_case '⑮ 验收脚本里的部署命令照拦' 1 'deploy-db'

echo
echo "通过 $passed 项, 未通过 $failed 项"
[ "$failed" -eq 0 ] || exit 1

# 最后对真实源码树跑一次（当前源码树应当是干净的）。指定了 GUARD 副本时不跑：副本不在源码树里，算不出正确的根目录。
if [ "$GUARD" != "$REAL_GUARD" ]; then
  echo "SKIP ⑯ 指定了 GUARD 副本，不对真实源码树跑"
else
  if out="$(bash "$REAL_GUARD" 2>&1)"; then
    echo "  ok  ⑯ 真实源码树: $out"
  else
    echo "  FAIL ⑯ 真实源码树没通过守卫:"; printf '%s\n' "$out" | sed 's/^/        | /'; exit 1
  fi
fi
