import request from '@/utils/request'
import { getToken } from '@/utils/token'

/**
 * 【P4.3 2026-11-27】PC 权限版本实时通道。
 *
 * - 主 JWT 只用于换 60s scope=ws 一次性 ticket；WebSocket URL 里不出现主 JWT。
 * - 连接建立后服务端主动下发当前 epoch；权限写点再推新 epoch。
 * - WS 断开/握手失败/服务端开关关闭 → 1s 轮询 /auth/perm-epoch（流量换实时），
 *   指数退避重连；网络恢复/页面回到前台立即重连。
 */

let socket = null
let stopped = true
let connecting = false
let reconnectTimer = null
let pollTimer = null
let backoffMs = 1000
let storePromise = null

const isBrowser = () => typeof window !== 'undefined' && typeof document !== 'undefined'

function userStore() {
  if (!storePromise) storePromise = import('@/store/user').then(m => m.useUserStore())
  return storePromise
}

async function applyEpoch(epoch) {
  const value = Number(epoch)
  if (!value) return
  try {
    const store = await userStore()
    await store.refreshForEpoch(value)
  } catch (e) {
    // 拉新失败不推进本地 epoch；下一次 WS/轮询会重试
  }
}

function wsUrl(ticket) {
  const proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
  return `${proto}//${window.location.host}/api/ws/perm?ticket=${encodeURIComponent(ticket)}`
}

function stopPolling() {
  if (pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
}

function startPolling() {
  if (stopped || pollTimer) return
  pollTimer = setInterval(async () => {
    if (stopped || !getToken()) return
    if (document.visibilityState === 'hidden') return // 后台标签不轮询，回前台立即补一次
    try {
      const res = await request.get('/auth/perm-epoch', /** @type {any} */ ({ silent: true }))
      await applyEpoch(res?.data)
    } catch (e) {
      // 轮询失败静默；下一轮继续（401 由 request 统一处理）
    }
  }, 1000)
}

function scheduleReconnect() {
  if (stopped || reconnectTimer) return
  reconnectTimer = setTimeout(() => {
    reconnectTimer = null
    connect()
  }, backoffMs)
  backoffMs = Math.min(backoffMs * 2, 30000)
}

async function connect() {
  if (stopped || connecting || !getToken()) return
  if (!isBrowser() || typeof window.WebSocket !== 'function') {
    startPolling()
    return
  }
  connecting = true
  try {
    const res = await request.get('/auth/ws-ticket', /** @type {any} */ ({ silent: true }))
    const ticket = res?.data?.ticket
    if (!ticket || stopped) return
    const ws = new window.WebSocket(wsUrl(ticket))
    socket = ws
    ws.onopen = () => {
      backoffMs = 1000
      stopPolling()
    }
    ws.onmessage = (event) => {
      try {
        const msg = JSON.parse(event.data)
        if (msg && msg.type === 'perm') applyEpoch(msg.epoch)
      } catch (e) {
        // 非 JSON/未知消息忽略，不打断通道
      }
    }
    ws.onerror = () => {
      try { ws.close() } catch (e) { /* already closed */ }
    }
    ws.onclose = () => {
      if (socket === ws) socket = null
      if (!stopped) {
        startPolling()
        scheduleReconnect()
      }
    }
  } catch (e) {
    if (!stopped) {
      startPolling()
      scheduleReconnect()
    }
  } finally {
    connecting = false
  }
}

function onVisible() {
  if (stopped || document.visibilityState !== 'visible') return
  if (!socket) connect()
}

function onOnline() {
  if (stopped) return
  backoffMs = 1000
  if (!socket) connect()
}

/** 布局挂载时调用；重复调用幂等。 */
export function startPermSocket() {
  if (!isBrowser()) return
  if (!stopped) return
  stopped = false
  backoffMs = 1000
  document.addEventListener('visibilitychange', onVisible)
  window.addEventListener('online', onOnline)
  connect()
}

/** 布局卸载/退出登录时调用。 */
export function stopPermSocket() {
  stopped = true
  connecting = false
  if (reconnectTimer) {
    clearTimeout(reconnectTimer)
    reconnectTimer = null
  }
  stopPolling()
  if (socket) {
    const current = socket
    socket = null
    try { current.close() } catch (e) { /* already closed */ }
  }
  if (isBrowser()) {
    document.removeEventListener('visibilitychange', onVisible)
    window.removeEventListener('online', onOnline)
  }
}
