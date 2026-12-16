#!/usr/bin/env node
// 发布页(小程序)· 附件随内容一次提交 —— 单元测试(2026-12-16, TEST-GAP-PC-DEFECTS-DELTA-20261216 5b)
// 缘起: 发布原来是「先发内容、再逐个挂附件」两个以上的请求。从第二个起任何一个失败(文件没了 / 不在法布施空间 /
//   超出分型限额 / 网络断), 内容已经发出去了, 留下一条没有附件(或缺几张)的内容; 用户看到「发布失败」再点一次,
//   又发一条重复的。后端现在允许发内容时一并带 attachments(同一个事务, 任何一个不合法整次回滚), 两端都换成一次请求。
// 钉的是:
//   带附件发布只发一个请求(/api/fabushi/posts, 附件在请求体里、顺序和选的一致、录的语音带时长), 不再调「事后追加附件」;
//   没有附件时 attachments 是空列表; 后端拒了——只提示一次、停在发布页、内容和附件都还在, 再点一次能发出去。
//   「事后追加附件」那个接口本身没动(这里只看发布这条路不再走它)。
// 这里在 node 下驱动真实的页面脚本; wx.* 是桩, 网络层记下每一个请求。

const assert = require('node:assert/strict')

const BASE = 'https://api.test'
const POSTS = BASE + '/api/fabushi/posts'
const requests = []
const toasts = []
const titles = []
let postsReply = { code: 200, data: { id: 314 } }

function ok(data) { return { statusCode: 200, data: { code: 200, data } } }
global.wx = {
  request: (opts) => {
    const url = String(opts.url)
    requests.push({ url, method: opts.method || 'GET', data: opts.data })
    if (url.startsWith(POSTS)) { opts.success({ statusCode: 200, data: postsReply }); return }
    opts.success(ok(null))
  },
  getStorageSync: () => 'tok',
  setStorageSync: () => {},
  removeStorageSync: () => {},
  showToast: (opts) => toasts.push(opts && opts.title),
  showModal: () => {},
  setNavigationBarTitle: (opts) => titles.push(opts && opts.title),
  navigateTo: () => {},
  navigateBack: () => {},
  redirectTo: () => {},
  switchTab: () => {},
  vibrateShort: () => {},
  createInnerAudioContext: () => {
    const audio = {}
    audio.play = () => {}
    audio.stop = () => {}
    audio.destroy = () => {}
    audio.onEnded = () => {}
    audio.onError = () => {}
    return audio
  },
}
global.getApp = () => ({ globalData: { demoMode: false, apiBaseUrl: BASE, currentUser: { id: 7, username: 'spec_user', roles: [] }, permissions: ['fabushi:create'] } })
global.getCurrentPages = () => []
let pageConfig = null
global.Page = (config) => { pageConfig = config }

require('../aigicrm-miniprogram/pages/fabushi/upload/index.js')
assert.ok(pageConfig, '页面配置已捕获')

const settle = () => new Promise((resolve) => setTimeout(resolve, 60))
const lastToast = () => toasts.at(-1)

function newPage() {
  const page = Object.create(pageConfig)
  page.data = JSON.parse(JSON.stringify(pageConfig.data))
  page.setData = function (patch, done) { Object.assign(this.data, patch); if (typeof done === 'function') done() }
  page.onLoad({})
  return page
}

const ATTACHMENTS = [
  { fileId: 6001, fileType: 'audio', name: '录音 12s', durationSeconds: 12 },
  { fileId: 6002, fileType: 'image', name: 'b.jpg' },
  { fileId: 6003, fileType: 'audio', name: '选进来的.mp3' },
]
// 发出去的请求体(按传输层的规矩: 顶层的 null 不带这个键——标题 / 书目 / 章节没填就没有; 附件项里的 null 照带)
const EXPECTED_BODY = {
  scopeType: 'suishi', content: '带图带语音',
  attachments: [
    { fileId: 6001, fileType: 'audio', durationSeconds: 12 },
    { fileId: 6002, fileType: 'image', durationSeconds: null },
    { fileId: 6003, fileType: 'audio', durationSeconds: null },
  ],
}

async function run() {
  let passed = 0
  const check = async (name, fn) => { await fn(); passed++; console.log('  ok  ' + name) }

  await check('带附件发布: 只发一个请求——发内容, 附件在请求体里(顺序同选的; 录的语音带时长, 别的不带)', async () => {
    const page = newPage()
    await settle()
    page.setData({ scopeType: 'suishi', content: '带图带语音', attachments: ATTACHMENTS.slice() })
    const before = requests.length
    page.submit()
    await settle()
    const sent = requests.slice(before)
    assert.strictEqual(sent.length, 1, '只发了一个请求, 实际: ' + JSON.stringify(sent.map((r) => r.method + ' ' + r.url)))
    assert.strictEqual(sent[0].method, 'POST', '方法是 POST')
    assert.strictEqual(sent[0].url, POSTS, '地址是发内容的接口')
    assert.deepStrictEqual(JSON.parse(JSON.stringify(sent[0].data)), EXPECTED_BODY, '请求体')
  })

  await check('带附件发布: 成功后进成功页(提交中复位、记下内容编号、标题改成「提交成功」)', async () => {
    const page = newPage()
    await settle()
    page.setData({ scopeType: 'suishi', content: '带图带语音', attachments: ATTACHMENTS.slice() })
    page.submit()
    assert.strictEqual(page.data.submitting, true, '提交中')
    await settle()
    assert.strictEqual(page.data.submitting, false, '提交中复位')
    assert.strictEqual(page.data.success, true, '进成功页')
    assert.strictEqual(page.data.publishedPostId, 314, '记下内容编号')
    assert.strictEqual(titles.at(-1), '提交成功', '导航标题')
  })

  await check('没有附件: 请求体里 attachments 是空列表, 照样发得出去', async () => {
    const page = newPage()
    await settle()
    page.setData({ scopeType: 'suishi', content: '只有一句话', attachments: [] })
    const before = requests.length
    page.submit()
    await settle()
    const sent = requests.slice(before)
    assert.strictEqual(sent.length, 1, '只发了一个请求')
    assert.deepStrictEqual(JSON.parse(JSON.stringify(sent[0].data)).attachments, [], 'attachments 是空列表')
    assert.strictEqual(page.data.success, true, '发成功')
  })

  await check('后端拒了(比如有一张图不在法布施空间): 提示一次、停在发布页、内容和附件都还在、没有发出去追加附件的请求', async () => {
    const page = newPage()
    await settle()
    page.setData({ scopeType: 'suishi', content: '会被拒', attachments: ATTACHMENTS.slice() })
    postsReply = { code: 400, message: '附件须上传到法布施空间' }
    const toastsBefore = toasts.length
    const before = requests.length
    page.submit()
    await settle()
    const sent = requests.slice(before)
    assert.strictEqual(sent.length, 1, '只发了一个请求(内容那一个), 没有逐个追加附件')
    assert.deepStrictEqual(toasts.slice(toastsBefore), ['附件须上传到法布施空间'], '只提示一次, 用的是后端给的那句')
    assert.strictEqual(page.data.success, false, '停在发布页')
    assert.strictEqual(page.data.submitting, false, '提交中复位')
    assert.strictEqual(page.data.content, '会被拒', '写的内容还在')
    assert.deepStrictEqual(page.data.attachments, ATTACHMENTS, '选的附件还在')
  })

  await check('被拒之后改一改再点一次: 这时才发出去, 还是只有一个请求', async () => {
    const page = newPage()
    await settle()
    page.setData({ scopeType: 'suishi', content: '会被拒', attachments: ATTACHMENTS.slice() })
    postsReply = { code: 400, message: '附件须上传到法布施空间' }
    page.submit()
    await settle()
    postsReply = { code: 200, data: { id: 315 } }
    page.setData({ attachments: ATTACHMENTS.slice(0, 2) })
    const before = requests.length
    page.submit()
    await settle()
    assert.strictEqual(requests.length - before, 1, '再点一次: 一个请求')
    assert.deepStrictEqual(JSON.parse(JSON.stringify(requests[before].data)).attachments, EXPECTED_BODY.attachments.slice(0, 2), '带的是删剩的那两个')
    assert.strictEqual(page.data.success, true, '这次发出去了')
    assert.strictEqual(page.data.publishedPostId, 315, '记下内容编号')
  })

  await check('全程没有调过「事后追加附件」那个接口', async () => {
    assert.deepStrictEqual(requests.filter((r) => r.url.includes('/attachments')), [], '发布这条路不再逐个追加')
  })

  console.log('passed=' + passed)
}

run().then(() => process.exit(0), (err) => { console.error(err && err.stack || err); process.exit(1) })
