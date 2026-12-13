#!/usr/bin/env node
// 发布页(小程序)·语音附件的试听·单元测试(2026-12-13, 先测后搬: 给 C17 的纯重构兜底)
// 缘起: 【FABUSHI-DELTA-20261212 C17】把发布页里自己管的那个播放器抽成公共模块 utils/audio-player(详情页的语音条 C19 也要用)。
//   抽之前没有任何用例看着「试听」这一段(原有用例里播放器只是个空桩)。这一份先把现在的表现钉住, 再搬; 搬完这一份不改、原样全绿。
// 钉的是: 点一段开始放(地址带下载令牌)、这一段标成「在放」; 再点同一段 = 停; 点另一段换成那一段在放; 放完标记自己消失;
//   令牌取不到时提示一次、不放; 点的不是语音时什么都不做。
// 这里在 node 下驱动真实的页面脚本; wx.* 是桩, 播放器也是桩(记下地址、播了几次; 放完的回调由用例触发)。
const assert = require('node:assert/strict')

const BASE = 'https://api.test'
// 测试用的假下载票据(片段拼接: 不是任何真实票据)
const FAKE_DOWNLOAD_TOKEN = ['dl-token', 'for-test'].join('-')
const toasts = []
const audios = []
let tokenFail = false
function ok(data) { return { statusCode: 200, data: { code: 200, data } } }
function makeAudio() {
  const audio = { src: '', plays: 0, stops: 0, destroys: 0, endedHandler: null }
  audio.play = () => { audio.plays += 1 }
  audio.stop = () => { audio.stops += 1 }
  audio.destroy = () => { audio.destroys += 1 }
  audio.onEnded = (fn) => { audio.endedHandler = fn }
  // 【C19】公共播放器放一段时还会登记「放不出来」的回调(发布页的试听不关心它, 给个空的)
  audio.onError = () => {}
  audio.fireEnded = () => { if (audio.endedHandler) audio.endedHandler() }
  audios.push(audio)
  return audio
}
global.wx = {
  request: (opts) => {
    if (/download-token/.test(opts.url)) return tokenFail ? opts.fail({ errMsg: 'request:fail' }) : opts.success(ok({ token: FAKE_DOWNLOAD_TOKEN }))
    opts.success(ok(null))
  },
  getStorageSync: () => 'tok',
  setStorageSync: () => {},
  removeStorageSync: () => {},
  showToast: (opts) => toasts.push(opts && opts.title),
  showModal: () => {},
  setNavigationBarTitle: () => {},
  navigateTo: () => {},
  navigateBack: () => {},
  redirectTo: () => {},
  switchTab: () => {},
  createInnerAudioContext: () => makeAudio(),
}
global.getApp = () => ({ globalData: { demoMode: false, apiBaseUrl: BASE, currentUser: { id: 7, username: 'spec_user', roles: [] }, permissions: [] } })
global.getCurrentPages = () => []
let pageConfig = null
global.Page = (config) => { pageConfig = config }

require('../aigicrm-miniprogram/pages/fabushi/upload/index.js')
assert.ok(pageConfig, '页面配置已捕获')

const settle = () => new Promise((resolve) => setTimeout(resolve, 40))
const tap = (index) => ({ currentTarget: { dataset: { index } } })

async function run() {
  let passed = 0
  const check = async (name, fn) => { await fn(); passed++; console.log('  ok  ' + name) }

  const page = Object.create(pageConfig)
  page.data = JSON.parse(JSON.stringify(pageConfig.data))
  page.setData = function (patch, done) { Object.assign(this.data, patch); if (typeof done === 'function') done() }
  page.onLoad({})
  await settle()
  page.setData({ attachments: [
    { fileId: 6001, fileType: 'audio', name: 'a.mp3' },
    { fileId: 6002, fileType: 'image', name: 'b.jpg' },
    { fileId: 6003, fileType: 'audio', name: 'c.mp3' },
  ] })

  await check('点的不是语音(图片): 什么都不做', async () => {
    page.playAttachment(tap(1))
    await settle()
    assert.equal(audios.length, 0, '没有建播放器')
    assert.equal(page.data.playingIndex, -1, '没有标成在放')
  })

  await check('点一段语音: 开始放, 地址带下载令牌(不是整个应答对象); 这一段标成「在放」', async () => {
    page.playAttachment(tap(0))
    await settle()
    assert.equal(audios.length, 1, '建了一个播放器')
    assert.equal(audios[0].plays, 1, '开始播')
    assert.equal(audios[0].src, BASE + '/api/file/download/6001?token=' + FAKE_DOWNLOAD_TOKEN, '地址 = 下载地址 + 令牌')
    assert.equal(page.data.playingIndex, 0, '在放的是第 0 段')
  })

  await check('再点同一段 = 停: 标记消失', async () => {
    page.playAttachment(tap(0))
    await settle()
    assert.equal(audios[0].stops, 1, '停了一次')
    assert.equal(page.data.playingIndex, -1, '没有在放的了')
    assert.equal(audios.length, 1, '停的时候没有再建播放器')
  })

  await check('停了再点: 重新从头放这一段', async () => {
    page.playAttachment(tap(0))
    await settle()
    assert.equal(audios.length, 2, '重新建了一个播放器')
    assert.equal(audios[1].plays, 1, '开始播')
    assert.equal(page.data.playingIndex, 0, '在放的是第 0 段')
  })

  await check('点另一段: 换成那一段在放, 前一段的播放器销毁', async () => {
    page.playAttachment(tap(2))
    await settle()
    assert.equal(audios.length, 3, '给另一段建了播放器')
    assert.equal(audios[2].plays, 1, '另一段开始播')
    assert.equal(audios[2].src, BASE + '/api/file/download/6003?token=' + FAKE_DOWNLOAD_TOKEN, '另一段的地址')
    assert.equal(page.data.playingIndex, 2, '在放的标成第 2 段')
    assert.equal(audios[1].destroys, 1, '前一段的播放器销毁了')
  })

  await check('放完: 标记自己消失', async () => {
    audios[2].fireEnded()
    await settle()
    assert.equal(page.data.playingIndex, -1, '放完没有在放的了')
    page.playAttachment(tap(0))
    await settle()
    assert.equal(page.data.playingIndex, 0, '放完再点: 又在放第 0 段')
  })

  await check('令牌取不到: 点另一段时提示一次(请求层给的那句话), 不放、在放的那一段不变', async () => {
    tokenFail = true
    page._segToken = ''
    const before = audios.length
    toasts.length = 0
    page.playAttachment(tap(2))
    await settle()
    assert.equal(toasts.length, 1, '提示了一次')
    assert.ok(toasts[0], '提示有内容')
    assert.equal(audios.length, before, '没有建播放器')
    assert.equal(page.data.playingIndex, 0, '还在放第 0 段')
    tokenFail = false
    page._segToken = ''
  })

  console.log(`PASS: test-miniprogram-fabushi-upload-preview (${passed} 条)`)
}

run().catch((err) => {
  console.error(err)
  process.exit(1)
})
