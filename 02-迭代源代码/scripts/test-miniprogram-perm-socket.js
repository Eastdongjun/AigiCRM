#!/usr/bin/env node
// 【P4.3 2026-11-27】小程序实时权限通道桩测试：ticket 握手、epoch→refresh、断开/停止清理。
const assert = require('node:assert/strict')

const stub = (id, exports) => {
  require.cache[id] = { id, filename: id, loaded: true, exports }
}

let refreshCalls = 0
const storage = {}
let socketOptions = null
let opened = false
let closed = false
let onMessage = null

const fakeRequest = (options) => {
  if (options.url.includes('/ws-ticket')) return Promise.resolve({ ticket: 'one-time', expiresIn: 60 })
  if (options.url.includes('/perm-epoch')) return Promise.resolve(5)
  return Promise.resolve(null)
}
fakeRequest.permEpochStorageKey = () => 'permEpoch::1::test'

stub(require.resolve('../aigicrm-miniprogram/utils/request.js'), fakeRequest)
stub(require.resolve('../aigicrm-miniprogram/utils/auth.js'), { getToken: () => 'main-token' })
stub(require.resolve('../aigicrm-miniprogram/utils/app-context.js'), {
  getGlobalData: () => ({ apiBaseUrl: 'https://aigicrm.test' }),
  buildUrl: (base, p) => base + p
})
stub(require.resolve('../aigicrm-miniprogram/api/auth.js'), {
  refreshPermissions: () => { refreshCalls += 1; return Promise.resolve(true) }
})

global.wx = {
  getStorageSync(key) { return storage[key] || '' },
  setStorageSync(key, value) { storage[key] = value },
  connectSocket(opts) {
    socketOptions = opts
    return {
      onOpen(fn) { opened = true; fn && fn() },
      onMessage(fn) { onMessage = fn },
      onError() {},
      onClose() {},
      close() { closed = true }
    }
  }
}

const socket = require('../aigicrm-miniprogram/utils/perm-socket.js')
const flush = () => new Promise((resolve) => setImmediate(resolve))

;(async () => {
  socket.startPermSocket()
  await flush()
  assert.ok(socketOptions, 'start 后应发起 WS 握手')
  assert.equal(socketOptions.url, 'wss://aigicrm.test/api/ws/perm?ticket=one-time',
    '主 JWT 不进 URL，只带一次性 ticket')
  assert.equal(opened, true, 'onOpen 后应停止轮询（本桩只验证连接建立）')

  onMessage({ data: JSON.stringify({ type: 'perm', epoch: 9 }) })
  await flush()
  assert.equal(refreshCalls, 1, '收到新 epoch 必须拉新权限')
  assert.equal(storage['permEpoch::1::test'], '9', '刷新成功后才推进本地 epoch')

  onMessage({ data: JSON.stringify({ type: 'perm', epoch: 9 }) })
  await flush()
  assert.equal(refreshCalls, 1, '重复 epoch 不得重复拉新')

  socket.stopPermSocket()
  assert.equal(closed, true, 'stop 必须关闭 WS')

  console.log('PASS: 小程序实时权限通道（ticket 握手/epoch 拉新/去重/stop 清理）')
})().catch((e) => {
  console.error(e)
  process.exit(1)
})
