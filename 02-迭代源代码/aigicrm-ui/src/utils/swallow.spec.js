import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { swallow } from './swallow'

describe('swallow（有意吞掉错误时用它，别写空的 catch）', () => {
  /** @type {import('vitest').MockInstance} */
  let warn

  beforeEach(() => {
    warn = vi.spyOn(console, 'warn').mockImplementation(() => {})
  })

  afterEach(() => {
    warn.mockRestore()
    vi.unstubAllEnvs()
  })

  it('开发环境下打一条告警：先说是在哪一步吞的，再带上错误本身', () => {
    const error = new Error('网络错误')
    swallow(error, '加载岗位下拉')
    expect(warn).toHaveBeenCalledTimes(1)
    expect(warn).toHaveBeenCalledWith('[swallow] 加载岗位下拉', error)
  })

  it('不返回任何东西：它是用来说明「这里有意不处理」的，不是用来兜底取值的', () => {
    expect(swallow(new Error('网络错误'), '加载岗位下拉')).toBeUndefined()
  })

  it('错误不是 Error 对象、或是空的，也不抛', () => {
    expect(() => swallow(undefined, '解析本地存储')).not.toThrow()
    expect(() => swallow('一段文字', '解析本地存储')).not.toThrow()
    expect(() => swallow(null, undefined)).not.toThrow()
    expect(warn).toHaveBeenCalledWith('[swallow] （没写是哪一步）', null)
  })

  it('生产构建里不输出', () => {
    vi.stubEnv('DEV', false)
    swallow(new Error('网络错误'), '加载岗位下拉')
    expect(warn).not.toHaveBeenCalled()
  })
})
