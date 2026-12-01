import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest'

const getMock = vi.fn()
const refreshMock = vi.fn()

vi.mock('@/utils/request', () => ({ default: { get: (...args) => getMock(...args) } }))
vi.mock('@/utils/token', () => ({ getToken: () => 'main-token' }))
vi.mock('@/store/user', () => ({ useUserStore: () => ({ refreshForEpoch: refreshMock }) }))

import { startPermSocket, stopPermSocket } from './perm-socket'

class FakeWebSocket {
  static instances = []
  constructor(url) {
    this.url = url
    this.closed = false
    this.onopen = null
    this.onmessage = null
    this.onerror = null
    this.onclose = null
    FakeWebSocket.instances.push(this)
  }
  close() {
    this.closed = true
    if (this.onclose) this.onclose()
  }
}

const flush = async () => {
  await Promise.resolve()
  await Promise.resolve()
}

describe('perm-socket (P4.3)', () => {
  beforeEach(() => {
    getMock.mockReset()
    refreshMock.mockReset().mockResolvedValue(true)
    FakeWebSocket.instances = []
    window.WebSocket = /** @type {any} */ (FakeWebSocket)
    localStorage.clear()
  })

  afterEach(() => {
    stopPermSocket()
  })

  it('ticket 握手成功后按 epoch 拉新；主 JWT 不进 URL', async () => {
    getMock.mockResolvedValueOnce({ data: { ticket: 'one-time' } })
    startPermSocket()
    await flush()

    const ws = FakeWebSocket.instances[0]
    expect(ws).toBeTruthy()
    expect(ws.url).toContain('/api/ws/perm?ticket=one-time')
    expect(ws.url).not.toContain('main-token')

    ws.onopen()
    ws.onmessage({ data: JSON.stringify({ type: 'perm', epoch: 9 }) })
    await vi.waitFor(() => expect(refreshMock).toHaveBeenCalledWith(9))
  })

  it('ticket 获取失败落 1s 轮询（WS 不可用降级）', async () => {
    vi.useFakeTimers()
    try {
      getMock.mockImplementation((url) => {
        if (url.includes('/auth/ws-ticket')) return Promise.reject(new Error('ws down'))
        if (url.includes('/auth/perm-epoch')) return Promise.resolve({ data: 7 })
        return Promise.resolve({})
      })
      startPermSocket()
      await flush()
      await vi.advanceTimersByTimeAsync(1000)
      await flush()
      expect(refreshMock).toHaveBeenCalledWith(7)
    } finally {
      vi.useRealTimers()
    }
  })

  it('stop 关闭连接', async () => {
    getMock.mockResolvedValueOnce({ data: { ticket: 'one-time' } })
    startPermSocket()
    await flush()
    const ws = FakeWebSocket.instances[0]
    stopPermSocket()
    expect(ws.closed).toBe(true)
  })
})
