#!/bin/bash
# 【P4.3 2026-11-27】权限实时通道契约：
# ① 服务端 WS 只在开关开启时注册，ticket=60s scope=ws 且绑定主 token pjti；
# ② 写点 epoch → 本机 WS + Redis Pub/Sub 扇出；
# ③ PC/MP 都有 WS 客户端 + 1s 轮询兜底，主 JWT 不进 URL；
# ④ nginx 必须升级 WS 且 CSP 允许同源 wss。
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
BE="$ROOT/aigicrm-backend/src/main/java/com/aigicrm"
UI="$ROOT/aigicrm-ui/src"
MP="$ROOT/aigicrm-miniprogram"
fail() { echo "FAIL: $*" >&2; exit 1; }

grep -q "spring-boot-starter-websocket" "$ROOT/aigicrm-backend/pom.xml" || fail "缺 websocket starter"
grep -q "@EnableWebSocket" "$BE/common/auth/PermRealtimeConfig.java" || fail "缺 WS 装配"
grep -q "PERM_REALTIME_ENABLED" "$ROOT/aigicrm-backend/src/main/resources/application.yml" \
  || fail "缺实时通道功能开关"
grep -q "ChannelTopic(PermEpochService.CHANNEL_PERM_CHANGED)" "$BE/common/auth/PermRealtimeConfig.java" \
  || fail "缺 Redis perm:changed 订阅"
grep -q "acceptBroadcast" "$BE/common/auth/PermEpochService.java" || fail "缺跨实例 epoch 接收"
grep -q "broadcastLocal(epoch)" "$BE/common/auth/PermEpochService.java" || fail "markChanged 未本机广播"
grep -Fq '"/api/ws/**"' "$BE/config/SecurityConfig.java" || fail "WS 握手路径未放行(由 ticket 拦截器鉴权)"
grep -q "isWsPath" "$BE/security/JwtAuthFilter.java" || fail "JWT 过滤器缺 ws 票路径限制"
grep -q "PermWsHandshakeInterceptor" "$BE/common/auth/PermRealtimeConfig.java" || fail "WS 未接握手拦截器"
grep -q '"ws".equals' "$BE/common/auth/PermWsHandshakeInterceptor.java" || fail "握手未校验 scope=ws"
grep -q "getParentJtiFromToken" "$BE/common/auth/PermWsHandshakeInterceptor.java" || fail "握手未校验主 token 注销联检"
grep -q '"/ws-ticket"' "$BE/module/auth/controller/AuthController.java" || fail "缺 /auth/ws-ticket"
grep -q '"/perm-epoch"' "$BE/module/auth/controller/AuthController.java" || fail "缺 1s 兜底轮询端点"
grep -q '"ws", "perm", 1' "$BE/module/auth/service/AuthService.java" || fail "WS 票不是 60s scope=ws"
grep -q "getScopeFromToken(token) != null" "$BE/module/auth/service/AuthService.java" || fail "未拒绝流转票二次换票"

grep -q "proxy_set_header Upgrade \$http_upgrade" "$ROOT/nginx/nginx-ssl.conf" || fail "生产 nginx 缺 WS 升级头"
grep -q "proxy_set_header Upgrade \$http_upgrade" "$ROOT/aigicrm-ui/nginx.conf.template" || fail "前端镜像 nginx 缺 WS 升级头"
grep -q "wss://www.aigicrm.com" "$ROOT/nginx/nginx-ssl.conf" || fail "生产 CSP 未放行 wss"
grep -q "wss://www.aigicrm.com" "$ROOT/aigicrm-ui/nginx.conf.template" || fail "前端镜像 CSP 未放行 wss"

[ -f "$UI/utils/perm-socket.js" ] || fail "缺 PC WS 客户端"
grep -q "new window.WebSocket" "$UI/utils/perm-socket.js" || fail "PC 客户端未建 WS"
grep -q "/auth/ws-ticket" "$UI/utils/perm-socket.js" || fail "PC 客户端未换票"
grep -q "ticket=" "$UI/utils/perm-socket.js" || fail "PC 客户端 URL 未带 ticket"
grep -q "setInterval" "$UI/utils/perm-socket.js" && grep -q "}, 1000)" "$UI/utils/perm-socket.js" \
  || fail "PC 客户端缺 1s 轮询兜底"
grep -q "refreshForEpoch" "$UI/store/user.js" || fail "PC store 缺 epoch 单调拉新"
grep -q "aigicrm:permission-changed" "$UI/store/user.js" || fail "PC store 未广播刷新事件"
grep -q "startPermSocket" "$UI/layout/index.vue" || fail "PC 布局未启动 WS"
grep -q "stopPermSocket" "$UI/layout/index.vue" || fail "PC 布局未清理 WS"
grep -q "__aigicrmFormDirty" "$UI/layout/index.vue" || fail "PC 表单未保存输入保护缺失（撤权不得丢输入）"

[ -f "$MP/utils/perm-socket.js" ] || fail "缺 MP WS 客户端"
grep -q "wx.connectSocket" "$MP/utils/perm-socket.js" || fail "MP 客户端未建 WS"
grep -q "/api/auth/ws-ticket" "$MP/utils/perm-socket.js" || fail "MP 客户端未换票"
grep -q "}, 1000)" "$MP/utils/perm-socket.js" || fail "MP 客户端缺 1s 轮询兜底"
grep -q "refreshPermissions(true)" "$MP/utils/perm-socket.js" || fail "MP 客户端收到 epoch 未拉新权限"
grep -q "startPermSocket" "$MP/app.js" || fail "MP app.onShow 未启动 WS"
grep -q "stopPermSocket" "$MP/app.js" || fail "MP app.onHide 未关闭 WS"
grep -q "startPermSocket" "$MP/pages/login/index.js" || fail "MP 登录成功未启动 WS(app.onShow 早于 token)"
grep -q "stopPermSocket" "$MP/utils/auth.js" || fail "MP 登出未关闭 WS"
grep -q "enforceCurrentPage" "$MP/utils/permission-refresh.js" || fail "MP 撤权当前页未回首页"

echo "PASS: 权限实时通道契约(WS ticket/Redis 扇出/PC+MP 客户端/1s 兜底/nginx+CSP)"
