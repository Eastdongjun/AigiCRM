#!/usr/bin/env bash
# 法布施小程序对齐契约（2026-12-30 Phase 5）：书签/我的书摘、统计看板、阅读器票据边界、PC-only 边界
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
API="$ROOT/aigicrm-miniprogram/api/fabushi.js"
MAIN_JS="$ROOT/aigicrm-miniprogram/pages/fabushi/index.js"
MAIN_WXML="$ROOT/aigicrm-miniprogram/pages/fabushi/index.wxml"
HL_JS="$ROOT/aigicrm-miniprogram/pages/fabushi/highlights/index.js"
HL_WXML="$ROOT/aigicrm-miniprogram/pages/fabushi/highlights/index.wxml"
READER="$ROOT/aigicrm-ui/src/views/mp/FabushiReader.vue"
STATS_JS="$ROOT/aigicrm-miniprogram/pages/statistics/index.js"
STATS_WXML="$ROOT/aigicrm-miniprogram/pages/statistics/index.wxml"
APPJSON="$ROOT/aigicrm-miniprogram/app.json"
PERM_REFRESH="$ROOT/aigicrm-miniprogram/utils/permission-refresh.js"
FILTER="$ROOT/aigicrm-backend/src/main/java/com/aigicrm/security/JwtAuthFilter.java"
BOOKMARK_CTRL="$ROOT/aigicrm-backend/src/main/java/com/aigicrm/module/fabushi/controller/FabushiBookmarkController.java"

fail() { echo "FAIL: $*" >&2; exit 1; }
grep -Fq "function getFabushiTeamStats()" "$API" || fail 'mobile fabushi API missing getFabushiTeamStats'
grep -Fq "function getFabushiBookmarks(bookId)" "$API" || fail 'mobile fabushi API missing getFabushiBookmarks'
grep -Fq "function getMyFabushiBookmarks()" "$API" || fail 'mobile fabushi API missing getMyFabushiBookmarks'
grep -Fq "function addFabushiBookmark(data)" "$API" || fail 'mobile fabushi API missing addFabushiBookmark'
grep -Fq "function removeFabushiBookmark(id)" "$API" || fail 'mobile fabushi API missing removeFabushiBookmark'
grep -Fq "'/api/fabushi/stats/team'" "$API" || fail 'mobile fabushi team stats route is miswired'
grep -Fq "'/api/fabushi/bookmarks'" "$API" || fail 'mobile fabushi bookmark route is miswired'
grep -Fq "'/api/fabushi/bookmarks/mine'" "$API" || fail 'mobile fabushi my bookmarks route is miswired'

# 我的书摘页 + 入口 + 权限刷新
grep -Fq 'pages/fabushi/highlights/index' "$APPJSON" || fail 'highlights page is not registered in app.json'
grep -Fq "'pages/fabushi/highlights/index': 'fabushi:view'" "$PERM_REFRESH" || fail 'highlights page permission refresh entry is missing'
grep -Fq "getMyFabushiBookmarks" "$HL_JS" || fail 'highlights page does not load my bookmarks'
grep -Fq "removeFabushiBookmark" "$HL_JS" || fail 'highlights page does not delete bookmarks'
grep -Fq "buildHighlightsView" "$HL_JS" || fail 'highlights page view state is not normalized'
grep -Fq "view.rows" "$HL_WXML" || fail 'highlights page WXML does not render grouped rows'
grep -Fq "goHighlights" "$MAIN_JS" || fail 'fabushi page has no highlights entry'
grep -Fq 'bindtap="goHighlights"' "$MAIN_WXML" || fail 'fabushi page WXML has no highlights entry'

# 阅读器书签（H5 用短时阅读票，主 JWT 不进 H5）+ 后端票面边界
grep -Fq "currentBookmarked" "$READER" || fail 'reader H5 has no bookmark state'
grep -Fq "toggleBookmark" "$READER" || fail 'reader H5 has no bookmark toggle'
grep -Fq "/api/fabushi/bookmarks" "$READER" || fail 'reader H5 does not call bookmark API'
grep -Fq "isReaderBookmarkPath" "$FILTER" || fail 'backend reader ticket bookmark path guard is missing'
grep -Fq "SCENE_FABUSHI_READER" "$FILTER" || fail 'backend reader ticket scene guard is missing'
grep -Fq '@RequestMapping("/api/fabushi/bookmarks")' "$BOOKMARK_CTRL" || fail 'backend bookmark controller route is missing'
grep -Fq "fabushi:view" "$BOOKMARK_CTRL" || fail 'backend bookmark controller permission guard is missing'

# 统计看板（周期切换 + 团队累计 + 月度报告沿用）
grep -Fq "getFabushiDashboard" "$MAIN_JS" || fail 'fabushi page stats does not load dashboard'
grep -Fq "getFabushiTeamStats" "$MAIN_JS" || fail 'fabushi page stats does not load team stats'
grep -Fq "onStatsPeriod" "$MAIN_JS" || fail 'fabushi page stats period switch handler is missing'
grep -Fq 'bindtap="onStatsPeriod"' "$MAIN_WXML" || fail 'fabushi page stats WXML period switch is missing'
grep -Fq "fabushiDashboardView" "$MAIN_WXML" || fail 'fabushi page stats WXML does not render dashboard view'
grep -Fq "getFabushiMonthly" "$MAIN_JS" || fail 'fabushi page monthly report must stay wired'
grep -Fq "switchFabushiPeriod" "$STATS_JS" || fail 'statistics overview fabushi period switch handler is missing'
grep -Fq 'bindtap="switchFabushiPeriod"' "$STATS_WXML" || fail 'statistics overview fabushi period switch UI is missing'

# PC-only 边界：CSV 导出与书目/内容后台保持 PC 端，小程序不得复制
! grep -Eq "stats/export|monthly/export|fabushi:stats:export|fabushi:book:manage|fabushi:content:manage" "$API" "$MAIN_JS" "$MAIN_WXML" "$HL_JS" "$STATS_JS" || fail 'mobile fabushi must keep CSV export and book/content management PC-only'
! grep -Fq "fabushi/book-manage" "$APPJSON" || fail 'mobile must not register fabushi book management page'
grep -Fq "test-miniprogram-fabushi-highlights.js" "$ROOT/scripts/dev-verify.sh" || fail 'highlights unit test is not wired into dev-verify'

echo "PASS: mobile fabushi bookmarks/highlights, stats dashboard, and PC-only boundary are aligned."
