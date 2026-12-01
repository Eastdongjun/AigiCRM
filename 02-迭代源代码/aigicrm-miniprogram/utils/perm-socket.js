// 【P4.3 2026-11-27】小程序权限版本实时通道。
// 主 JWT 只用于换 60s scope=ws ticket（不放 URL）；WS 不可用时 1s 轮询 /auth/perm-epoch。
// 收到新 epoch → refreshPermissions(true) → loadCurrentUser 内部 markChanged 通知当前页。
const request = require('./request')
const { getToken } = require('./auth')
const { getGlobalData, buildUrl } = require('./app-context')

const epochKey = () => {
  try {
    return request.permEpochStorageKey ? request.permEpochStorageKey() : 'permEpoch::anon'
  } catch (e) {
    return 'permEpoch::anon'
  }
}

let socketTask = null
let stopped = true
let connecting = false
let reconnectTimer = null
let pollTimer = null
let backoffMs = 1000
let lastEpoch = 0

function storedEpoch() {
  try {
    return Number(wx.getStorageSync(epochKey())) || 0
  } catch (e) {
    return 0
  }
}

function socketUrl(ticket) {
  const base = buildUrl(getGlobalData().apiBaseUrl || '', '/api/ws/perm')
  const ws = base.replace(/^http/i, 'ws')
  return ws + (ws.indexOf('?') >= 0 ? '&' : '?') + 'ticket=' + encodeURIComponent(ticket)
}

function applyEpoch(epoch) {
  const value = Number(epoch) || 0
  const current = Math.max(lastEpoch, storedEpoch())
  if (!value || value <= current) return
  lastEpoch = value
  const { refreshPermissions } = require('../api/auth')
  refreshPermissions(true).then((ok) => {
    // 刷新成功才推进本地 epoch；失败保留旧值，WS/轮询下一轮再试
    if (ok) {
      try { wx.setStorageSync(epochKey(), String(value)) } catch (e) { /* 存储失败不阻断 */ }
    }
  }).catch(() => {})
}

function stopPolling() {
  if (pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
}

function startPolling() {
  if (stopped || pollTimer) return
  pollTimer = setInterval(() => {
    if (stopped || !getToken()) return
    request({ url: '/api/auth/perm-epoch' }).then((epoch) => {
      applyEpoch(epoch)
    }).catch(() => { /* 轮询失败静默，下一轮继续 */ })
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

function connect() {
  if (stopped || connecting || !getToken() || typeof wx.connectSocket !== 'function') return
  connecting = true
  request({ url: '/api/auth/ws-ticket' }).then((data) => {
    const ticket = data && data.ticket
    if (!ticket || stopped) return
    const task = wx.connectSocket({ url: socketUrl(ticket) })
    socketTask = task
    task.onOpen(() => {
      backoffMs = 1000
      stopPolling()
    })
    task.onMessage((res) => {
      try {
        const msg = JSON.parse(res.data)
        if (msg && msg.type === 'perm') applyEpoch(msg.epoch)
      } catch (e) { /* 非 JSON 消息忽略 */ }
    })
    task.onError(() => { /* onClose 统一重连 */ })
    task.onClose(() => {
      if (socketTask === task) socketTask = null
      if (!stopped) {
        startPolling()
        scheduleReconnect()
      }
    })
  }).catch(() => {
    if (!stopped) {
      startPolling()
      scheduleReconnect()
    }
  }).finally(() => {
    connecting = false
  })
}

/** app.onShow / 登录后调用；幂等。 */
function startPermSocket() {
  if (!stopped || !getToken()) return
  stopped = false
  backoffMs = 1000
  connect()
}

/** app.onHide / 退出登录时调用。 */
function stopPermSocket() {
  stopped = true
  connecting = false
  if (reconnectTimer) {
    clearTimeout(reconnectTimer)
    reconnectTimer = null
  }
  stopPolling()
  if (socketTask) {
    const task = socketTask
    socketTask = null
    try { task.close({ code: 1000 }) } catch (e) { /* already closed */ }
  }
}

module.exports = { startPermSocket, stopPermSocket }
