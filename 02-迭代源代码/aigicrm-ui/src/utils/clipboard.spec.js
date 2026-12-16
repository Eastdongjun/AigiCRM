// 【TEST-GAP-PC-DEFECTS-DELTA-20261216】copyText：有剪贴板接口走接口；没有（HTTP 下）走文本域兜底；两条都不成、或文本是空的，返回 false。
import { describe, it, expect, vi, afterEach } from 'vitest'
import { copyText } from './clipboard'

/** 给 navigator.clipboard 换一个替身（writeText 为空 = 没有这个接口）；afterEach 还原 */
function stubClipboard(writeText) {
  Object.defineProperty(navigator, 'clipboard', { value: writeText ? { writeText } : undefined, configurable: true })
}

/** jsdom 没有 document.execCommand：用例要验兜底时自己放一个，afterEach 拿掉 */
function stubExecCommand(returns) {
  /** @type {any} */
  const doc = document
  doc.execCommand = vi.fn().mockReturnValue(returns)
  return doc.execCommand
}

describe('utils/clipboard · copyText', () => {
  afterEach(() => {
    stubClipboard(null)
    /** @type {any} */
    const doc = document
    delete doc.execCommand
  })

  it('有剪贴板接口：写进去，返回 true', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined)
    stubClipboard(writeText)

    expect(await copyText('Initial-Pass-123')).toBe(true)
    expect(writeText).toHaveBeenCalledWith('Initial-Pass-123')
  })

  it('接口被拒绝：走文本域兜底，兜底成了也算成', async () => {
    stubClipboard(vi.fn().mockRejectedValue(new Error('NotAllowedError')))
    const execCommand = stubExecCommand(true)

    expect(await copyText('abc')).toBe(true)
    expect(execCommand).toHaveBeenCalledWith('copy')
    expect(document.querySelectorAll('textarea').length, '用完的文本域要拿掉').toBe(0)
  })

  it('没有剪贴板接口（HTTP 下用 IP 访问）、兜底也不成：返回 false，不抛', async () => {
    stubClipboard(null)

    expect(await copyText('abc')).toBe(false)
  })

  it('兜底说没复制成：返回 false', async () => {
    stubClipboard(null)
    stubExecCommand(false)

    expect(await copyText('abc')).toBe(false)
  })

  it('文本是空的：什么都不做，返回 false', async () => {
    const writeText = vi.fn()
    stubClipboard(writeText)

    expect(await copyText('')).toBe(false)
    expect(await copyText(null)).toBe(false)
    expect(writeText).not.toHaveBeenCalled()
  })
})
