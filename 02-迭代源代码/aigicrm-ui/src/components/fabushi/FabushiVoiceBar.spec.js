import { describe, it, expect, vi, afterEach } from 'vitest'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { mount } from '@vue/test-utils'
import FabushiVoiceBar from './FabushiVoiceBar.vue'

// 【FABUSHI-DELTA-20261212 C18 · 片 7 A 圆角胶囊】语音条组件（详情页的正文附件、复诵、语音评论三处共用）。
// 这里在 jsdom 里挂真实的组件；<audio> 不会真的出声，play / pause 换成每一条自己的桩，开始播、暂停、放完、进度这些事件由用例发。
// 抓不到：长相和配色（靠仓外样例页的截图，和给你看的样例并排核对）。

const wrappers = []
const SRC = '/api/file/download/901?token=token-for-test'

function mountBar(props) {
  const wrapper = mount(FabushiVoiceBar, { props })
  wrappers.push(wrapper)
  return wrapper
}
const audioOf = (wrapper) => wrapper.find('audio').element
const fire = (el, type) => el.dispatchEvent(new Event(type))
/** 这一条上的进度（0% – 100%），写在样式变量里 */
const fillOf = (wrapper) => /** @type {HTMLElement} */ (wrapper.find('.fx-voice-bar').element).style.getPropertyValue('--fx-fill')
/** 这一条自己的 play / pause 桩 */
function armAudio(wrapper) {
  const el = audioOf(wrapper)
  const play = vi.fn()
  const pause = vi.fn()
  Object.defineProperty(el, 'play', { value: play, configurable: true })
  Object.defineProperty(el, 'pause', { value: pause, configurable: true })
  return { el, play, pause }
}
/** jsdom 的 <audio> 没有时长和进度：用例说多少就是多少 */
function setMedia(el, values) {
  for (const [key, value] of Object.entries(values)) Object.defineProperty(el, key, { value, configurable: true })
}
/** 一个由用例决定什么时候被拒的 play()：refuse(原因) 一调，play() 的结果就被拒 */
function controllablePlay() {
  /** @type {{ refuse: (reason: unknown) => void }} */
  const box = { refuse: () => {} }
  const promise = new Promise((resolve, reject) => { box.refuse = reject })
  return { promise, refuse: (reason) => box.refuse(reason) }
}

afterEach(() => {
  for (const wrapper of wrappers) wrapper.unmount()
  wrappers.length = 0
})

describe('FabushiVoiceBar：一条录音', () => {
  it('没在放时：胶囊、名字、时长；里面是一个不显示的系统播放器；没有地址时整条不显示', () => {
    const wrapper = mountBar({ src: SRC, name: '同学', duration: 23 })
    expect(wrapper.find('.fx-voice-bar').attributes('aria-label'), '胶囊的说明').toBe('播放')
    expect(wrapper.find('.fx-voice-name').text(), '名字').toBe('同学')
    expect(wrapper.find('.fx-voice-dur').text(), '时长按「分:秒」写').toBe('0:23')
    expect(mountBar({ src: SRC, name: '同学', duration: 5 }).find('.fx-voice-dur').text(), '不到 10 秒：秒数前面补 0').toBe('0:05')
    expect(wrapper.find('.fx-voice-bar').classes(), '还没开始放').not.toContain('playing')
    expect(wrapper.findAll('.fx-voice-wave i'), '声波装饰').toHaveLength(12)
    expect(audioOf(wrapper).getAttribute('src'), '里面的 audio 带着地址').toBe(SRC)
    expect(audioOf(wrapper).hasAttribute('controls'), '不显示系统播放器').toBe(false)
    expect(mountBar({ name: '没有地址' }).find('.fx-voice-bar').exists(), '没有地址：什么都不显示').toBe(false)
  })

  it('整条胶囊都能点（12-13 你定的）：胶囊自己是一个按钮，点名字、时长那一片也是放 / 暂停；圆钮不是第二个按钮', async () => {
    const wrapper = mountBar({ src: SRC, name: '同学', duration: 23 })
    const { el, play, pause } = armAudio(wrapper)
    const bar = wrapper.find('.fx-voice-bar')
    expect(bar.element.tagName, '胶囊是一个按钮').toBe('BUTTON')
    expect(bar.attributes('type'), '不会提交表单的按钮').toBe('button')
    expect(wrapper.findAll('button'), '整条里只有这一个按钮').toHaveLength(1)
    expect(wrapper.find('.fx-voice-btn').element.tagName, '圆钮只是一块样子').toBe('SPAN')
    expect(wrapper.find('.fx-voice-btn').attributes('aria-hidden'), '圆钮不单独报给读屏的').toBe('true')
    await wrapper.find('.fx-voice-name').trigger('click')
    expect(play, '点名字那一片：开始播').toHaveBeenCalledTimes(1)
    fire(el, 'play')
    await wrapper.vm.$nextTick()
    await wrapper.find('.fx-voice-dur').trigger('click')
    expect(pause, '点时长那一片：暂停').toHaveBeenCalledTimes(1)
    fire(el, 'pause')
    await wrapper.vm.$nextTick()
    await wrapper.find('.fx-voice-wave').trigger('click')
    expect(play, '点声波那一片：又开始播').toHaveBeenCalledTimes(2)
    fire(el, 'play')
    await wrapper.vm.$nextTick()
    await wrapper.find('span.fx-voice-btn').trigger('click')
    expect(pause, '点圆钮：暂停').toHaveBeenCalledTimes(2)
    // 圆钮上要是又叠了一层点的事件：点一下先暂停、冒泡到胶囊又接着播 —— 暂停的次数看不出，开始播的次数看得出
    expect(play, '点圆钮：只暂停，没有又接着播').toHaveBeenCalledTimes(2)
  })

  it('源码钉：胶囊写成按钮以后，字体和行高都跟着页面走（按钮自带的行高会让胶囊里的字上下差不到一个像素，12-13 截图对照时抓到过）', () => {
    const source = readFileSync(resolve(process.cwd(), 'src/components/fabushi/FabushiVoiceBar.vue'), 'utf8')
    const rule = source.match(/\n\.fx-voice-bar\s*\{[^}]*\}/)
    expect(rule?.[0], '.fx-voice-bar 那一条样式').toContain('font: inherit;')
    expect(rule?.[0], '行高跟着页面').toContain('line-height: inherit;')
    expect(rule?.[0], '不写回按钮自带的行高').not.toContain('line-height: normal')
  })

  it('点了开始播：按钮变成「暂停」、条上标着在放；再点一下暂停', async () => {
    const wrapper = mountBar({ src: SRC, name: '同学' })
    const { el, play, pause } = armAudio(wrapper)
    await wrapper.find('.fx-voice-bar').trigger('click')
    expect(play, '开始播').toHaveBeenCalledTimes(1)
    fire(el, 'play')
    await wrapper.vm.$nextTick()
    expect(wrapper.find('.fx-voice-bar').classes(), '浏览器说开始放了').toContain('playing')
    expect(wrapper.find('.fx-voice-bar').attributes('aria-label'), '胶囊的说明').toBe('暂停')
    await wrapper.find('.fx-voice-bar').trigger('click')
    expect(pause, '再点一下：暂停').toHaveBeenCalledTimes(1)
    expect(play, '没有重复开始').toHaveBeenCalledTimes(1)
  })

  it('放的时候进度从左往右走；放完回到没在放、进度归零', async () => {
    const wrapper = mountBar({ src: SRC, name: '同学' })
    const { el, play } = armAudio(wrapper)
    expect(fillOf(wrapper), '还没放：0%').toBe('0.0%')
    await wrapper.find('.fx-voice-bar').trigger('click')
    fire(el, 'play')
    setMedia(el, { duration: 60, currentTime: 15 })
    fire(el, 'timeupdate')
    await wrapper.vm.$nextTick()
    expect(fillOf(wrapper), '放到 15 秒 / 共 60 秒').toBe('25.0%')
    setMedia(el, { currentTime: 90 })
    fire(el, 'timeupdate')
    await wrapper.vm.$nextTick()
    expect(fillOf(wrapper), '进度不会超过 100%').toBe('100.0%')
    fire(el, 'ended')
    await wrapper.vm.$nextTick()
    expect(wrapper.find('.fx-voice-bar').classes(), '放完：没在放了').not.toContain('playing')
    expect(wrapper.find('.fx-voice-bar').attributes('aria-label'), '放完：按钮回到「播放」').toBe('播放')
    expect(fillOf(wrapper), '放完：进度归零').toBe('0.0%')
    expect(play).toHaveBeenCalledTimes(1)
  })

  it('两条里放第二条时第一条停（同一个时间只放一段）；之后第一条还能再放', async () => {
    const first = mountBar({ src: SRC, name: '第一条' })
    const second = mountBar({ src: SRC, name: '第二条' })
    const a = armAudio(first)
    const b = armAudio(second)
    await first.find('.fx-voice-bar').trigger('click')
    fire(a.el, 'play')
    await first.vm.$nextTick()
    expect(first.find('.fx-voice-bar').classes(), '第一条：在放').toContain('playing')
    await second.find('.fx-voice-bar').trigger('click')
    expect(b.play, '第二条开始播').toHaveBeenCalledTimes(1)
    expect(a.pause, '第一条被停').toHaveBeenCalledTimes(1)
    fire(a.el, 'pause')
    await first.vm.$nextTick()
    expect(first.find('.fx-voice-bar').classes(), '第一条：没在放了').not.toContain('playing')
    fire(b.el, 'play')
    await second.vm.$nextTick()
    expect(second.find('.fx-voice-bar').classes(), '第二条：在放').toContain('playing')
    await second.find('.fx-voice-bar').trigger('click')
    expect(b.pause, '第二条自己停下').toHaveBeenCalledTimes(1)
    expect(a.pause, '第二条自己停下时不再去停第一条').toHaveBeenCalledTimes(1)
    await first.find('.fx-voice-bar').trigger('click')
    expect(a.play, '第一条还能再放').toHaveBeenCalledTimes(2)
  })

  it('没给时长时用音频自己报的；超过一分钟写成「1:58」', async () => {
    const wrapper = mountBar({ src: SRC, name: '语音评论' })
    const { el } = armAudio(wrapper)
    expect(wrapper.find('.fx-voice-dur').exists(), '时长还不知道：不写').toBe(false)
    setMedia(el, { duration: 118 })
    fire(el, 'loadedmetadata')
    await wrapper.vm.$nextTick()
    expect(wrapper.find('.fx-voice-dur').text(), '音频报了时长').toBe('1:58')
    expect(mountBar({ src: SRC, name: '附件', duration: 58 }).find('.fx-voice-dur').text(), '给了时长就用给的').toBe('0:58')
  })

  it('浏览器说开始放了、随后又不让播（play 被拒）：回到没在放，不报错', async () => {
    const wrapper = mountBar({ src: SRC, name: '同学' })
    const { el, play } = armAudio(wrapper)
    const gate = controllablePlay()
    play.mockImplementation(() => gate.promise)
    await wrapper.find('.fx-voice-bar').trigger('click')
    fire(el, 'play')
    await wrapper.vm.$nextTick()
    expect(wrapper.find('.fx-voice-bar').classes(), '先说开始放了').toContain('playing')
    gate.refuse(new Error('NotAllowedError'))
    await wrapper.vm.$nextTick()
    await wrapper.vm.$nextTick()
    expect(wrapper.find('.fx-voice-bar').classes(), '被拒了：不算在放').not.toContain('playing')
    expect(wrapper.find('.fx-voice-bar').attributes('aria-label'), '按钮还是「播放」').toBe('播放')
  })
})
