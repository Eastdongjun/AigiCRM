#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PACKAGE="$ROOT/scripts/miniprogram/package.json"
VERIFY="$ROOT/scripts/miniprogram/verify-mobile-shell.mjs"
HOME_JS="$ROOT/aigicrm-miniprogram/pages/home/index.js"
HOME_WXML="$ROOT/aigicrm-miniprogram/pages/home/index.wxml"
APP_JS="$ROOT/aigicrm-miniprogram/pages/app/index.js"
APP_WXML="$ROOT/aigicrm-miniprogram/pages/app/index.wxml"
APP_ROOT_JS="$ROOT/aigicrm-miniprogram/app.js"
MATRIX="$ROOT/docs/function-permission-matrix.md"

fail() { echo "FAIL: $*" >&2; exit 1; }
require_line() {
  local expected="$1"
  local file="$2"
  grep -Fq "$expected" "$file" || fail "$file missing: $expected"
}
reject_line() {
  local unexpected="$1"
  local file="$2"
  ! grep -Fq "$unexpected" "$file" || fail "$file contains stale line: $unexpected"
}

require_line '"verify:mobile-shell": "node verify-mobile-shell.mjs"' "$PACKAGE"
require_line 'verifyHomePage' "$VERIFY"
require_line 'verifyHomePermissionDenials' "$VERIFY"
require_line 'verifyAppCenter' "$VERIFY"
require_line 'mobile-shell-home.png' "$VERIFY"
require_line 'mobile-shell-app-center.png' "$VERIFY"
require_line '/pages/incentive/upload/index' "$VERIFY"
require_line '没有四项服务上传权限' "$VERIFY"
require_line '暂无可用应用' "$VERIFY"
require_line 'openIncentiveUpload' "$HOME_JS"
# 【字面量收敛第一批 2026-11-12】home 门控已改生成物常量形态
require_line "hasPermission(PERMISSION_CODES.INCENTIVE_ADD)" "$HOME_JS"
require_line "wx.navigateTo({ url: '/pages/incentive/upload/index' })" "$HOME_JS"
require_line 'bindtap="openIncentiveUpload"' "$HOME_WXML"
require_line '激励上传' "$HOME_WXML"
# 【2026-11-04 统一命名】首页宫格入口名对齐 PC 菜单权威名(新增客户/激励上传/提醒管理/统计分析)
require_line '新增客户' "$HOME_WXML"
require_line '提醒管理' "$HOME_WXML"
require_line '统计分析' "$HOME_WXML"
reject_line '激励上报' "$HOME_WXML"
require_line 'hasPermission(item.permission)' "$APP_JS"
require_line "permission: 'incentive:add'" "$APP_JS"
require_line "title: '激励上传'" "$APP_JS"
# 【2026-10-23 重锚】拆分批(a9bacef1)应用中心入口更名「四项服务」→「四项服务应用」,
# 副标题同步改「分类树、统计、排行与一客一册」; tabBar 轻量页在 pages/incentive/home/index
require_line "title: '激励查询'" "$APP_JS"
require_line "subtitle: '客户记录 · 分类 · 阅读'" "$APP_JS"
require_line "permission: 'statistics:view'" "$APP_JS"
require_line "routes = { customer: '/pages/customer/index'" "$APP_JS"
require_line "incentiveUpload: '/pages/incentive/upload/index'" "$APP_JS"
require_line 'buildAppView' "$APP_JS"
require_line 'iconText' "$APP_JS"
require_line 'appView.groups' "$APP_WXML"
require_line 'appView.showEmpty' "$APP_WXML"
require_line 'bindtap="openApp"' "$APP_WXML"
require_line '暂无可用应用' "$APP_WXML"
reject_line "item.key === 'customer'" "$APP_WXML"
reject_line 'apps.length===0' "$APP_WXML"
require_line '| Mobile Shell | `pages/app/index` | Authenticated and per-entry permission gates from `/api/auth/info` | No extra business API; navigates to registered mobile pages | Mobile counterpart of the PC left menu/application navigation; hides unauthorized app entries |' "$MATRIX"
require_line '| Home | `pages/home/index` | Authenticated; `statistics:view` (dashboard/team/weekly), `customer:view` (customer hero/chart/weekly), `file:view` (file weekly), `task:view`, `reminder:view`, `approval:view` plus `approval:approve`/`approval:reject`, `incentive:read-stats` | `/api/auth/info`, `/api/statistics/dashboard`, `/api/statistics/weekly-stats`, `/api/statistics/team-activities`, `/api/incentive/read-stats`, `/api/task/statistics`, approval list/statistics/approve/reject, reminder pending/expiring/list APIs | Shows user, role, customer dashboard/weekly stats, read stats, team activities, approval summary with direct actions, reminder panel and quick entries when permitted; each block loads and degrades independently |' "$MATRIX"

# 【全局转发 2026-10-27】app.js 全局注入默认 onShareAppMessage: 删掉这段, 右上角「…」菜单
# 的「转发」入口会整体消失(微信只在页面定义了 onShareAppMessage 时才展示), 手机上无从转发。
require_line 'enableGlobalForward' "$APP_ROOT_JS"
require_line "typeof options.onShareAppMessage !== 'function'" "$APP_ROOT_JS"
require_line "path: '/pages/login/index'" "$APP_ROOT_JS"
require_line 'const originalPage = Page' "$APP_ROOT_JS"

echo 'PASS: mobile shell home/app-center contract is wired.'
