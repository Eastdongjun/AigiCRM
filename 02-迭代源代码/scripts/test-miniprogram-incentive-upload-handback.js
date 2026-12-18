#!/usr/bin/env node
// 【BUG-20261218-003 回归】激励上传：点「手机文件」选完回来，onShow 要把刚传的文件挂回槽位（Node 桩，不依赖开发者工具）
//
// 缺陷: pages/incentive/upload/index.js 的 onShow 里写的是 this.currentUserId()，而 currentUserId 是文件里的普通函数、
// 不是页面方法——从文件选择页回来那一行直接抛 TypeError，后面的轮询取文件、挂到槽位都不执行；
// 文件已经传到服务器的「四项服务」空间，却没挂到这条激励记录上。2026-11-04 加「手机文件」通道时就这样，
// 线上 2.0.0 与 2.0.2-rc4 都有。已有的 test-miniprogram-upload-handback.js 只测挑文件的纯函数，没碰页面的 onShow。
//
// 本测试钉住:
//   ①点「手机文件」（记下槽位）→ 回到页面 onShow：不报错；按「上传人 + 导航时间」从 /api/file/list 取回那一条，
//     挂到原来的槽位上；挂载之后标记清掉；
//   ②没有「刚从手机文件页回来」的标记时，onShow 不取文件、不挂载（对照组）；
//   ③取不到当前用户编号时不取文件、不报错（对照组）。
// wx.request 是桩：/api/file/list 直接回一条本人刚上传的记录。不依赖"今天"的日期。
const assert = require('node:assert/strict')

const requests = []          // 全部 wx.request 调用
const attached = []          // attachPreUploadedFile 被调用的记录（槽位键, 取回的文件行）
let listResponder = null     // () => ({ records, total })
let currentUser = { id: 7 }
let uploadPageConfig = null

global.wx = {
  request: (opts) => { requests.push(opts); route(opts) },
  getStorageSync: () => 'tok',
  setStorageSync: () => {},
  removeStorageSync: () => {},
  showToast: () => {},
  showModal: () => {},
  showLoading: () => {},
  hideLoading: () => {},
  navigateBack: () => {},
  navigateTo: () => {},
  redirectTo: () => {},
  switchTab: () => {},
  chooseMedia: () => {},
  chooseMessageFile: () => {},
  getAccountInfoSync: () => ({ miniProgram: { envVersion: 'develop' } })
}
global.getApp = () => ({ globalData: { demoMode: false, currentUser: currentUser, apiBaseUrl: '', forceRefresh: {} } })
global.getCurrentPages = () => [{ route: 'pages/incentive/upload/index' }]
global.Page = (config) => { uploadPageConfig = config }

function ok(data) { return { statusCode: 200, data: { code: 200, data }, header: {} } }
function route(opts) {
  const url = opts.url || ''
  if (url.indexOf('/api/file/list') >= 0) {
    return opts.success(ok(listResponder ? listResponder(opts.data || {}) : { records: [], total: 0 }))
  }
  return opts.success(ok(null))
}

// ---- 抓取页面配置（字面量路径 require，与其它 test-miniprogram-*.js 同款）----
require('../aigicrm-miniprogram/pages/incentive/upload/index.js')
assert.ok(uploadPageConfig, '激励上传页配置已捕获')

const flush = () => new Promise((resolve) => setTimeout(resolve, 20))

function buildPage() {
  const page = Object.assign({}, uploadPageConfig, {
    data: JSON.parse(JSON.stringify(uploadPageConfig.data)),
    setData(patch, callback) {
      Object.assign(this.data, patch)
      if (typeof callback === 'function') callback()
    }
  })
  // 真正的挂载会去改 fileSlots 并发请求；这里只记下「挂到了哪个槽位、挂的是哪一行」
  page.attachPreUploadedFile = (slotKey, record) => { attached.push({ slotKey, record }) }
  return page
}

async function main() {
  let passed = 0
  const okCase = (name) => { passed++; console.log('PASS: ' + name) }

  // ---- ① 点「手机文件」再回来 ----
  requests.length = 0
  attached.length = 0
  currentUser = { id: 7 }
  const record = { id: 901, uploaderId: 7, createdAt: new Date().toISOString(), name: '现场照.jpg' }
  listResponder = () => ({ records: [{ id: 899, uploaderId: 9, createdAt: new Date().toISOString() }, record], total: 2 })
  let page = buildPage()
  page._deviceSlotKey = 'filePreId'
  page._deviceNavTs = Date.now() - 1000
  page.onShow()
  await flush()
  const listRequests = requests.filter((req) => String(req.url || '').indexOf('/api/file/list') >= 0)
  assert.equal(listRequests.length, 1, '回到页面后应当取一次「四项服务」空间的文件列表（实际 ' + listRequests.length + ' 次）')
  assert.equal(listRequests[0].data.scope, 'incentive', '取文件时应当限定在 incentive 空间')
  assert.deepEqual(attached.map((item) => ({ slotKey: item.slotKey, id: item.record.id })), [{ slotKey: 'filePreId', id: 901 }],
    '只应当把本人刚传的那一条挂到原来的槽位上')
  assert.equal(page._deviceSlotKey, '', '挂载之后回挂标记要清掉')
  okCase('① 从手机文件页回来：取回本人刚传的那一条并挂到原来的槽位，不报错')

  // ---- ② 对照组：没有回挂标记 ----
  requests.length = 0
  attached.length = 0
  page = buildPage()
  page.onShow()
  await flush()
  assert.equal(requests.length, 0, '没有回挂标记时不应发请求')
  assert.equal(attached.length, 0, '没有回挂标记时不应挂载')
  okCase('② 没有回挂标记时 onShow 不取文件、不挂载')

  // ---- ③ 对照组：取不到当前用户编号 ----
  requests.length = 0
  attached.length = 0
  currentUser = {}
  page = buildPage()
  page._deviceSlotKey = 'filePreId'
  page._deviceNavTs = Date.now() - 1000
  page.onShow()
  await flush()
  assert.equal(requests.length, 0, '取不到当前用户编号时不应发请求')
  assert.equal(attached.length, 0, '取不到当前用户编号时不应挂载')
  okCase('③ 取不到当前用户编号时不取文件、不报错')

  console.log('PASS: test-miniprogram-incentive-upload-handback (' + passed + ' 条)')
}

main().catch((error) => {
  console.error('FAIL: test-miniprogram-incentive-upload-handback')
  console.error(error && error.stack ? error.stack : error)
  process.exit(1)
})
