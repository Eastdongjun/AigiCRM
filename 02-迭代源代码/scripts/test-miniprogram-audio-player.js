#!/usr/bin/env node
// 「放一段录音」的公共做法（小程序 utils/audio-player.js）·单元测试（2026-12-13，C17 纯重构）
// 缘起: 12-12 晚反馈「语音附件，每个人复诵的显示栏如何漂亮些」。详情页的语音条（C19）和发布页的试听要的是同一样东西：
//   同一个时间只放一段。这一份是把发布页里原来自己管的播放器抽成公共模块，页面的表现不变。
// 这里在 node 下驱动真实的模块；wx.createInnerAudioContext 是桩（记下地址、播了几次、停了几次、销毁了几次，放完的回调由用例触发）。
// 发布页试听那一段「改前改后表现不变」由 test-miniprogram-fabushi-upload-view.js 盯着。
const assert = require('node:assert/strict')

const made = []
global.wx = {
  createInnerAudioContext: () => {
    /** @type {any} */
    const audio = { src: '', plays: 0, stops: 0, destroys: 0, endedHandler: null }
    audio.play = () => { audio.plays += 1 }
    audio.stop = () => { audio.stops += 1 }
    audio.destroy = () => { audio.destroys += 1 }
    audio.onEnded = (fn) => { audio.endedHandler = fn }
    audio.fireEnded = () => { if (audio.endedHandler) audio.endedHandler() }
    made.push(audio)
    return audio
  },
}
const player = require('../aigicrm-miniprogram/utils/audio-player')
const last = () => made[made.length - 1]

let passed = 0
const check = (name, fn) => { fn(); passed++; console.log('  ok  ' + name) }

check('放一段: 只建一个播放器、给它地址、开始播, 并告诉页面在放的是哪一段', () => {
  const seen = []
  player.play('https://file.test/1.mp3', 2, (id) => seen.push(id))
  assert.equal(made.length, 1, '放一段只建一个播放器')
  assert.equal(last().src, 'https://file.test/1.mp3', '地址给了播放器')
  assert.equal(last().plays, 1, '开始播')
  assert.deepEqual(seen, [2], '开始放的时候告诉页面: 在放的是 2')
  assert.equal(player.isPlaying(2), true, '现在在放的是 2')
  assert.equal(player.isPlaying(3), false, '别的段不算在放')
  player.stop()
})

check('点同一段 = 停: 停掉、销毁, 告诉页面现在没有在放的了; 再点不重复通知', () => {
  const seen = []
  player.play('https://file.test/2.mp3', 5, (id) => seen.push(id))
  const audio = last()
  player.stop()
  assert.deepEqual({ stops: audio.stops, destroys: audio.destroys }, { stops: 1, destroys: 1 }, '停了一次、销毁了一次')
  assert.deepEqual(seen, [5, null], '开始放一次、停掉一次(带 null)')
  assert.equal(player.isPlaying(5), false, '停了以后不在放')
  player.stop()
  assert.deepEqual(seen, [5, null], '没有在放的时再停: 什么都不做')
  assert.deepEqual({ stops: audio.stops, destroys: audio.destroys }, { stops: 1, destroys: 1 }, '也不会再停一遍、再销毁一遍')
})

check('放完: 这一段销毁、不再算在放, 页面收到一次「没有在放的了」', () => {
  const seen = []
  player.play('https://file.test/3.mp3', 7, (id) => seen.push(id))
  const audio = last()
  audio.fireEnded()
  assert.deepEqual(seen, [7, null], '开始放一次、放完一次')
  assert.equal(audio.destroys, 1, '放完把播放器销毁')
  assert.equal(player.isPlaying(7), false, '放完不在放')
  player.stop()
})

check('再放一段时前一段被停掉并销毁; 两段各自通知各的页面', () => {
  const first = []
  const second = []
  player.play('https://file.test/4.mp3', 1, (id) => first.push(id))
  const one = last()
  player.play('https://file.test/5.mp3', 2, (id) => second.push(id))
  const two = last()
  assert.deepEqual({ stops: one.stops, destroys: one.destroys }, { stops: 1, destroys: 1 }, '前一段被停掉、销毁')
  assert.deepEqual(first, [1, null], '前一段: 开始放一次、被停掉一次')
  assert.deepEqual(second, [2], '后一段: 开始放一次')
  assert.equal(two.plays, 1, '后一段在播')
  assert.equal(player.isPlaying(2), true, '现在在放的是后一段')
  player.stop()
})

check('前一段「放完」的回调晚到了(它已经被换掉): 不动现在在放的这一段', () => {
  const first = []
  const second = []
  player.play('https://file.test/6.mp3', 1, (id) => first.push(id))
  const one = last()
  player.play('https://file.test/7.mp3', 2, (id) => second.push(id))
  const two = last()
  one.fireEnded()
  assert.equal(player.isPlaying(2), true, '现在在放的还是后一段')
  assert.deepEqual(second, [2], '后一段的页面没有收到多余的通知')
  assert.equal(two.destroys, 0, '后一段的播放器没被销毁')
  assert.deepEqual(first, [1, null], '前一段只在被换掉时通知过一次')
  player.stop()
})

check('不给回调也能放、能停、能放完(不报错)', () => {
  player.play('https://file.test/8.mp3', 9)
  assert.equal(player.isPlaying(9), true, '在放')
  player.play('https://file.test/9.mp3', 10)
  assert.equal(player.isPlaying(10), true, '换了一段')
  last().fireEnded()
  assert.equal(player.isPlaying(10), false, '放完')
  player.play('https://file.test/10.mp3', 11)
  player.stop()
  assert.equal(player.isPlaying(11), false, '停了')
})

check('编号各认各的: 发布页用下标(数字), 详情页用带前缀的编号(字符串), 不会串', () => {
  player.play('https://file.test/11.mp3', 'rec-2', null)
  assert.equal(player.isPlaying('rec-2'), true, '在放的是 rec-2')
  assert.equal(player.isPlaying('cmt-2'), false, '不是 cmt-2')
  assert.equal(player.isPlaying(2), false, '不是下标 2')
  player.stop()
  assert.equal(player.isPlaying('rec-2'), false, '停了')
})

console.log(`PASS: test-miniprogram-audio-player (${passed} 条)`)
