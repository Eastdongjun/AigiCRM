#!/usr/bin/env node
// 法布施主页(小程序)·页面逻辑·单元测试(2026-11-25, 先红后绿)
// 缘起: 用户裁决“小程序法布施界面按原型 v7 重做外观”, 主页(pages/fabushi/index.js)的取数与视图字段改动很大;
//   重做时还发现一个老缺陷 —— onShow 里加载提醒模块的路径多写了一级(11-19 起), 每次进页面都抛错, 提醒自检从没执行过。
// 做法: 在 node 下驱动真实的 pages/fabushi/index.js(参照 test-miniprogram-fabushi-detail.js 的 Page 捕获模式), wx.* 都是桩, 不联网。
// 抓不到: WXML 是否把这些字段画在正确位置(由开发者工具里逐屏截图与原型并排来核对)。
const assert = require('node:assert/strict')

// 测试用的假下载票据(片段拼接: 不是任何真实票据)
const FAKE_DOWNLOAD_TOKEN = ['dl-token', 'for-test'].join('-')
const requests = []        // wx.request 的调用: { url, method, data }
const toasts = []
const modals = []
const navigations = []     // navigateTo / switchTab / redirectTo
const actionSheets = []
const storage = {}
let fixtures = {}          // 每个场景自己设
// 【FABUSHI-DELTA-20261212 C12】被扣住、晚一点才回的请求: fixtures.hold 为真时, 内容列表的请求不立刻回, 由用例决定谁先回
const held = []
// 【FABUSHI-DELTA-20261212 C14】被扣住、晚一点才回的月报请求
const heldMonthly = []

function ok(data) { return { statusCode: 200, data: { code: 200, data } } }
function route(opts) {
  const url = opts.url || ''
  const pick = (name, fallback) => (Object.prototype.hasOwnProperty.call(fixtures, name) ? fixtures[name] : fallback)
  if (/\/fabushi\/awaken\/status/.test(url)) return opts.success(ok(pick('awake', {})))
  if (/\/fabushi\/stats\/personal/.test(url)) return opts.success(ok(pick('personal', {})))
  if (/\/fabushi\/settings/.test(url)) return opts.success(ok(pick('settings', {})))
  if (/\/fabushi\/books(\?|$)/.test(url)) return opts.success(ok(pick('books', { records: [], total: 0 })))
  if (/\/fabushi\/posts(\?|$)/.test(url)) {
    // 内容列表的夹具可以给固定值, 也可以给函数 (请求参数) => 返回值
    const posts = pick('posts', { records: [], total: 0 })
    return opts.success(ok(typeof posts === 'function' ? posts(opts.data || {}) : posts))
  }
  if (/\/fabushi\/posts\/\d+\/like$/.test(url)) return opts.success(ok(pick('like', { liked: true, likeCount: 5 })))
  if (/\/fabushi\/shelf\/groups/.test(url)) return opts.success(ok(pick('groups', [])))
  if (/\/fabushi\/shelf(\?|$)/.test(url)) return opts.success(ok(pick('shelf', { records: [], groups: [] })))
  if (/\/fabushi\/records/.test(url)) return opts.success(ok({ days: [], readDays: 0, readCount: 0 }))
  if (/\/fabushi\/stats\/team/.test(url)) return opts.success(ok(pick('team', {})))
  if (/\/fabushi\/stats\/dashboard/.test(url)) return opts.success(ok(pick('dashboard', {})))
  if (/\/fabushi\/stats\/monthly/.test(url)) {
    // 月报的夹具也可以给函数 (请求参数) => 返回值
    const monthly = pick('monthly', {})
    return opts.success(ok(typeof monthly === 'function' ? monthly(opts.data || {}) : monthly))
  }
  if (/download-token/.test(url)) return opts.success(ok({ token: FAKE_DOWNLOAD_TOKEN }))
  return opts.success(ok(true))
}

global.wx = {
  request: (opts) => {
    requests.push({ url: opts.url, method: opts.method || 'GET', data: opts.data })
    if (fixtures.hold && /\/fabushi\/posts(\?|$)/.test(opts.url || '')) { held.push(opts); return }
    // 【FABUSHI-DELTA-20261212 C14】月报的请求也可以被扣住(fixtures.holdMonthly)
    if (fixtures.holdMonthly && /\/fabushi\/stats\/monthly/.test(opts.url || '')) { heldMonthly.push(opts); return }
    route(opts)
  },
  getStorageSync: (key) => (Object.prototype.hasOwnProperty.call(storage, key) ? storage[key] : 'tok'),
  setStorageSync: (key, value) => { storage[key] = value },
  removeStorageSync: (key) => { delete storage[key] },
  showToast: (opts) => toasts.push(opts && opts.title),
  showModal: (opts) => modals.push(opts),
  showActionSheet: (opts) => actionSheets.push(opts),
  navigateTo: (opts) => navigations.push(opts.url),
  switchTab: (opts) => navigations.push(opts.url),
  redirectTo: (opts) => navigations.push(opts.url),
  navigateBack: () => {},
  getAccountInfoSync: () => ({ miniProgram: { envVersion: 'develop' } }),
}
const app = { globalData: { demoMode: false, apiBaseUrl: 'https://api.test', currentUser: { userId: 1, username: 'admin', roles: ['admin'] }, permissions: [] } }
global.getApp = () => app
global.getCurrentPages = () => []
let pageConfig = null
global.Page = (config) => { pageConfig = config }

require('../aigicrm-miniprogram/pages/fabushi/index.js')
assert.ok(pageConfig, '主页配置已捕获')

const settle = () => new Promise((resolve) => setTimeout(resolve, 30))   // 让“取令牌 → 整理条目”这类多步的 Promise 链都走完
const tap = (value) => ({ currentTarget: { dataset: { value } } })
// 【FABUSHI-DELTA-20261212 C12】「我的内容」那几次取数(请求带 owner=me; 广场页签那几次带的是 owner=others)
const mineCalls = () => requests.filter((r) => /\/fabushi\/posts(\?|$)/.test(r.url) && r.data && r.data.owner === 'me')
const minePosts = (ids) => ({ records: ids.map((id) => ({ id, scopeType: 'suishi', content: '我的内容' + id, createdAt: TODAY + 'T09:30:00', likeCount: 2, commentCount: 1 })), total: 23 })
/** 让被扣住的第 index 个请求现在回来(默认最早的那一个) */
const release = (index = 0) => { const opts = held.splice(index, 1)[0]; route(opts) }
/** 【FABUSHI-DELTA-20261212 C14】让被扣住的第 index 个月报请求现在回来(默认最早的那一个) */
const releaseMonthly = (index = 0) => { const opts = heldMonthly.splice(index, 1)[0]; route(opts) }
const monthlyCalls = () => requests.filter((r) => /\/fabushi\/stats\/monthly/.test(r.url))
// “今天 / 昨天”是相对运行当天算的: 夹具里的时间与期望都按运行当天生成, 结果不随日期变。
// (2026-11-26 修正: 原来写死了 11-25 的日期, 门禁跨过零点后就红了)
const pad2 = (n) => String(n).padStart(2, '0')
const dayKey = (d) => `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}`
const TODAY = dayKey(new Date())
const YESTERDAY = dayKey(new Date(new Date().getFullYear(), new Date().getMonth(), new Date().getDate() - 1))

function open() {
  requests.length = 0
  toasts.length = 0
  modals.length = 0
  navigations.length = 0
  actionSheets.length = 0
  held.length = 0
  heldMonthly.length = 0
  const page = Object.create(pageConfig)
  page.data = JSON.parse(JSON.stringify(pageConfig.data))
  page.setData = function (patch, done) { Object.assign(this.data, patch); if (typeof done === 'function') done() }
  page.onLoad()
  return page
}

async function run() {
  let passed = 0
  const check = async (name, fn) => { await fn(); passed++; console.log('  ok  ' + name) }

  await check('进页面不再抛错; 提醒自检真的会跑: 当天没发布、提醒开着 → 弹一次; 当天再进不重复弹', async () => {
    fixtures = { settings: { reminderEnabled: 1, freqCode: 'daily', remindTime: '00:00', soundEnabled: 1 }, awake: { todayPosts: 0, todayRecitations: 0, todayGifts: 0 } }
    const page = open()
    await settle()
    page.onShow()                                   // 修复前: 这里抛 MODULE_NOT_FOUND
    await settle()
    assert.equal(modals.filter((m) => m.title === '法布施提醒').length, 1, '弹了一次提醒')
    page.onShow()
    await settle()
    assert.equal(modals.filter((m) => m.title === '法布施提醒').length, 1, '同一天不重复弹')
  })

  await check('提醒关着, 或今天已经发布过: 不弹', async () => {
    fixtures = { settings: { reminderEnabled: 0 }, awake: { todayPosts: 0 } }
    let page = open()
    await settle()
    page.onShow()
    await settle()
    assert.equal(modals.length, 0, '提醒关着')
    fixtures = { settings: { reminderEnabled: 1, freqCode: 'daily', remindTime: '00:00' }, awake: { todayPosts: 2 } }
    page = open()
    await settle()
    page.onShow()
    await settle()
    assert.equal(modals.length, 0, '今天已发布')
  })

  await check('主卡与三板块: 数据到了之后重算 —— 三件都做了: 3/3、没有下一步按钮; 只做了随施: 下一步仍是去诵读', async () => {
    fixtures = { settings: { reminderEnabled: 0 }, awake: { todayRecitations: 2, todayGifts: 1, todayPosts: 4 }, personal: { myStreakDays: 4 } }
    let page = open()
    await settle()
    assert.deepEqual(
      { done: page.data.awakening.doneToday, next: page.data.awakening.nextScope, sub: page.data.awakening.songduSub },
      { done: 3, next: '', sub: '今天已诵 2 条 · 连续 4 天' })
    fixtures = { ...fixtures, awake: { todayRecitations: 0, todayGifts: 1, todayPosts: 1 } }
    page = open()
    await settle()
    assert.deepEqual({ done: page.data.awakening.doneToday, next: page.data.awakening.nextScope, label: page.data.awakening.nextLabel }, { done: 1, next: 'songdu', label: '去诵读' })

    // 不重开页面, 只把今天的诵读补上再回一次觉醒页签(重新取今日状态): 主卡要跟着变
    fixtures = { ...fixtures, awake: { todayRecitations: 2, todayGifts: 1, todayPosts: 4 } }
    page.loadAwaken()
    await settle()
    assert.deepEqual({ done: page.data.awakening.doneToday, next: page.data.awakening.nextScope }, { done: 3, next: '' }, '重新取数后重算')
  })

  await check('提醒卡: 接口的开关与时间 → “工作日 20:30 / 已开”', async () => {
    fixtures = { settings: { reminderEnabled: 1, freqCode: 'weekday', remindTime: '20:30' }, awake: {} }
    const page = open()
    await settle()
    assert.deepEqual(page.data.reminder, { on: true, text: '工作日 20:30' })
  })

  await check('在读的书: 进度 15/29 → 52%; 封面文字、带书名号的标题; 没有电子书进书目页, 有电子书直接进阅读器', async () => {
    fixtures = { shelf: { records: [{ id: 5, bookId: 12, title: '《了凡四训》', status: 'reading', lastPage: 15, totalPages: 29, pdfFileId: null }] } }
    let page = open()
    await settle()
    const book = page.data.readingBook
    assert.deepEqual({ progress: book.progress, cover: book.coverText, title: book.titleText, text: book.progressText, note: book.progressNote },
      { progress: 52, cover: '了凡四训', title: '《了凡四训》', text: '第 15/29 页 · 52%', note: '已读 52%' })
    page.goReadReading()
    assert.equal(navigations.at(-1), '/pages/fabushi/book/index?id=12', '没有电子书: 进书目页')
    fixtures = { shelf: { records: [{ id: 5, bookId: 12, title: '了凡四训', status: 'reading', lastPage: 15, totalPages: 29, pdfFileId: 77 }] } }
    page = open()
    await settle()
    assert.equal(page.data.readingBook.titleText, '《了凡四训》', '书名本身不带书名号时补上, 不重复套')
    page.goReadReading()
    assert.equal(navigations.at(-1), '/pages/fabushi/reader/index?bookId=12&pdfFileId=77', '有电子书: 直接进阅读器')

    // 书架里想读的排在前面: “当前精读”仍挑“在读”的那本; 一本在读的都没有时才退到第一本
    fixtures = { shelf: { records: [{ id: 7, bookId: 20, title: '活法', status: 'wish' }, { id: 5, bookId: 12, title: '了凡四训', status: 'reading', lastPage: 3 }] } }
    page = open()
    await settle()
    assert.deepEqual({ bookId: page.data.readingBook.bookId, text: page.data.readingBook.progressText }, { bookId: 12, text: '读到第 3 页' })
    fixtures = { shelf: { records: [{ id: 7, bookId: 20, title: '活法', status: 'wish' }] } }
    page = open()
    await settle()
    assert.equal(page.data.readingBook.bookId, 20, '没有在读的: 退到第一本')
  })

  await check('信息流: “全部”不传类型; 只看别人的(owner=others); 图片带下载令牌的地址; 类型名与时间; 搜索词原样传给接口', async () => {
    fixtures = { posts: { records: [
      { id: 9, scopeType: 'suishi', content: '下班路上的晚霞', createdAt: TODAY + 'T09:30:00', likeCount: 3, commentCount: 1,
        attachments: [{ id: 1, fileId: 101, fileType: 'image' }, { id: 2, fileId: 102, fileType: 'image' }, { id: 3, fileId: 103, fileType: 'image' }, { id: 4, fileId: 104, fileType: 'image' }] },
      { id: 10, scopeType: 'zaidu', title: '上善若水', createdAt: YESTERDAY + 'T07:50:00', attachments: [{ id: 5, fileId: 105, fileType: 'audio' }] }
    ], total: 2 } }
    const page = open()
    await settle()
    // GET 的查询参数是放在 data 里由 wx.request 带上的, 地址本身不带问号
    const listCalls = () => requests.filter((r) => /\/fabushi\/posts(\?|$)/.test(r.url))
    assert.equal(Object.prototype.hasOwnProperty.call(listCalls()[0].data, 'scopeType'), false, '“全部”不带类型参数')
    const [first, second] = page.data.posts
    // 小图地址走缩略图接口(此前取原图: 一页帖子就是好几 MB, FABUSHI-FEED-THUMBNAIL-DELTA-20261206)
    assert.deepEqual({ type: first.typeLabel, time: first.timeText, pics: first.pics.length, url: first.pics[0].url, picCount: first.picCount },
      { type: '每日随施', time: '今天 09:30', pics: 3, url: 'https://api.test/api/file/download/101?thumbnail=1&token=' + FAKE_DOWNLOAD_TOKEN, picCount: 4 })
    assert.deepEqual({ type: second.typeLabel, time: second.timeText, audio: second.audioCount, pics: second.pics.length }, { type: '再读一本', time: '昨天 07:50', audio: 1, pics: 0 })
    // 广场页签的小图懒加载: 写在页面模板里, 画面抓不到, 这里钉住源码
    const wxml = require('node:fs').readFileSync(require('node:path').join(__dirname, '..', 'aigicrm-miniprogram', 'pages', 'fabushi', 'index.wxml'), 'utf-8')
    assert.ok(wxml.includes('<image class="pic" src="{{pic.url}}" mode="aspectFill" lazy-load="{{true}}" />'), '广场页签小图带 lazy-load')

    page.onSearchInput({ detail: { value: ' 晚霞 ' } })
    page.onFeedTab(tap('zaidu'))
    assert.deepEqual({ tab: page.data.feedTab, keyword: page.data.searchKeyword }, { tab: 'zaidu', keyword: '' }, '切换类型清空搜索词')
    page.onSearchInput({ detail: { value: ' 晚霞 ' } })
    page.onSearch()
    await settle()
    assert.deepEqual(listCalls().at(-1).data, { current: 1, size: 20, owner: 'others', scopeType: 'zaidu', keyword: '晚霞' }, '搜索词去掉首尾空格后传给接口')
    // 【FABUSHI-DELTA-20261212 C12 · R1】广场页签只看别人的: 每一次取内容都带 owner=others(列表接口的可选入参; 旧版小程序不传, 看到的是所有人的)
    assert.deepEqual(listCalls().map((r) => r.data.owner), ['others', 'others', 'others'], '进页面、切类型、搜索三次取内容都带 owner=others')
  })

  await check('广场页签点“木鱼”: 调与详情页同一个接口, 就地只改这一条的木鱼数与“我点没点”; 没有发布权限时不发请求', async () => {
    fixtures = { like: { liked: true, likeCount: 5 }, posts: { records: [
      { id: 9, scopeType: 'suishi', content: '晚霞', likeCount: 4, likedByMe: false },
      { id: 10, scopeType: 'zaidu', title: '上善若水', likeCount: 1 }
    ], total: 2 } }
    let page = open()
    await settle()
    assert.deepEqual(page.data.posts.map((p) => [p.likeCount, p.likedByMe]), [[4, false], [1, false]])
    page.onFeedLike({ currentTarget: { dataset: { id: 9 } } })
    await settle()
    const writes = requests.filter((r) => r.method === 'POST')
    assert.deepEqual(writes.map((r) => r.url), ['https://api.test/api/fabushi/posts/9/like'], '对第 9 条发一次木鱼请求(请求层会在前面拼上接口域名)')
    assert.deepEqual(page.data.posts.map((p) => [p.likeCount, p.likedByMe]), [[5, true], [1, false]], '接口返回后只改了第 9 条')
    page.setData({ canCreate: false })
    page.onFeedLike({ currentTarget: { dataset: { id: 9 } } })
    await settle()
    assert.equal(requests.filter((r) => r.method === 'POST').length, 1, '没有发布权限: 不发请求')
  })

  // 【FABUSHI-DELTA-20261212 C12 · R1】我的内容(觉醒页签): 广场页签和认知广场只放别人的以后, 自己发过的内容在这里看
  await check('我的内容: 进页面就取(请求带 owner=me、「全部」不带类型、每页 10 条); 回到页面再取一次; 条目照广场的卡片整理; 点卡片进详情', async () => {
    fixtures = { posts: minePosts([31, 32]) }
    const page = open()
    await settle()
    // onLoad 只取广场页签那一份(owner=others); 「我的内容」是 onShow 和切回觉醒页签时取
    assert.equal(mineCalls().length, 0, '只 onLoad 时不取')
    page.onShow()
    await settle()
    assert.deepEqual(mineCalls().map((r) => r.data), [{ owner: 'me', current: 1, size: 10 }], '回到页面(进页面、从发布页回来都是 onShow)取一次自己的内容')
    assert.deepEqual({ ids: page.data.minePosts.map((p) => p.id), total: page.data.mineTotal, loading: page.data.mineLoading }, { ids: [31, 32], total: 23, loading: false })
    assert.deepEqual({ type: page.data.minePosts[0].typeLabel, time: page.data.minePosts[0].timeText, like: page.data.minePosts[0].likeCount },
      { type: '每日随施', time: '今天 09:30', like: 2 }, '条目照广场页签同一套整理出类型名、时间')
    page.onShow()
    await settle()
    assert.equal(mineCalls().length, 2, '再回到页面再取一次(刚发的马上能看到)')
    page.openPost({ currentTarget: { dataset: { id: 31 } } })
    assert.equal(navigations.at(-1), '/pages/fabushi/detail/index?id=31', '点卡片进详情')

    // 画面抓不到: 模板里「我的内容」的类型筛选、翻页条各接在哪个处理函数上、翻页条多于一页才出——钉住源码
    const wxml = require('node:fs').readFileSync(require('node:path').join(__dirname, '..', 'aigicrm-miniprogram', 'pages', 'fabushi', 'index.wxml'), 'utf-8')
    const mineBlock = wxml.slice(wxml.indexOf('class="filter-chips mine-chips"'), wxml.indexOf('class="card remind-card"'))
    assert.ok(wxml.includes('class="filter-chips mine-chips"') && mineBlock.length > 500, '觉醒页签里数字条后面有「我的内容」这一块')
    assert.ok(mineBlock.includes('bindtap="onMineType"') && mineBlock.includes('bindtap="openPost"'), '类型筛选接 onMineType、卡片接 openPost')
    assert.ok(mineBlock.includes('<pager wx:if="{{mineTotal > minePageSize}}"') && mineBlock.includes('bind:change="onMinePager"'), '翻页条多于一页才出, 接 onMinePager')
    assert.equal(typeof pageConfig.onMineType, 'function', '页面脚本里有 onMineType')
    assert.equal(typeof pageConfig.onMinePager, 'function', '页面脚本里有 onMinePager')
  })

  await check('我的内容: 切类型回第 1 页再取、请求带类型; 点已经选中的不重取; 翻页条翻页、换每页条数回第 1 页', async () => {
    fixtures = { posts: () => minePosts([31]) }
    const page = open()
    page.onTab(tap('square'))
    await settle()
    assert.equal(mineCalls().length, 0, '在广场页签时不取「我的内容」')
    page.onTab(tap('awaken'))
    await settle()
    assert.equal(mineCalls().length, 1, '切回觉醒页签时取')
    assert.deepEqual(mineCalls().at(-1).data, { owner: 'me', current: 1, size: 10 }, '切回觉醒页签时: 从第 1 页取')
    page.onMinePager({ detail: { page: 2, pageSize: 10 } })
    await settle()
    assert.deepEqual(mineCalls().at(-1).data, { owner: 'me', current: 2, size: 10 }, '翻到第 2 页')
    page.onMineType(tap('suishi'))
    await settle()
    assert.deepEqual(mineCalls().at(-1).data, { owner: 'me', current: 1, size: 10, scopeType: 'suishi' }, '切类型: 带上类型, 并回到第 1 页(不从第 2 页接着看)')
    const calls = mineCalls().length
    page.onMineType(tap('suishi'))
    await settle()
    assert.equal(mineCalls().length, calls, '点已经选中的类型不重取')
    page.onMinePager({ detail: { page: 3, pageSize: 10 } })
    await settle()
    assert.deepEqual(mineCalls().at(-1).data, { owner: 'me', current: 3, size: 10, scopeType: 'suishi' }, '翻到第 3 页, 类型不变')
    page.onMinePager({ detail: { page: 1, pageSize: 30 } })
    await settle()
    assert.deepEqual(mineCalls().at(-1).data, { owner: 'me', current: 1, size: 30, scopeType: 'suishi' }, '换每页条数: 用新的条数从第 1 页取')
  })

  await check('我的内容: 连着切类型时, 先发的请求晚回来不会盖掉后一次的结果', async () => {
    fixtures = { hold: true, posts: (params) => ({ records: [{ id: params.scopeType === 'suishi' ? 41 : 42, scopeType: params.scopeType || 'songdu', content: '内容' }], total: 1 }) }
    const page = open()
    page.onShow()
    while (held.length) release()            // 进页面时被扣住的两次(广场页签一份、「我的内容」一份)都放回来
    await settle()
    assert.deepEqual(page.data.minePosts.map((p) => p.id), [42], '第 1 次(全部)先回来')
    assert.equal(held.length, 0, '前提: 没有还扣着的请求')
    page.onMineType(tap('suishi'))
    page.onMineType(tap('zaidu'))
    assert.deepEqual(held.map((h) => h.data.scopeType), ['suishi', 'zaidu'], '两次取数都被扣住, 还没回')
    release(1)
    await settle()
    assert.deepEqual(page.data.minePosts.map((p) => p.id), [42], '后发的(再读)先回来: 显示它')
    release(0)
    await settle()
    assert.deepEqual(page.data.minePosts.map((p) => p.id), [42], '先发的(随施)晚回来: 不盖掉后一次的结果')
    assert.equal(page.data.mineLoading, false)
  })

  await check('书库页签: 书目带上封面文字(小方块里只放两个字)与底色', async () => {
    fixtures = { books: { records: [{ id: 3, title: '唐诗', categoryName: '诗歌类', memberCount: 0 }, { id: 4, title: '《竞争三部曲》', categoryName: '管理类' }], total: 2 } }
    const page = open()
    await settle()                                     // 先让首屏那次取数落定, 下面看到的才是“切到书库页签”那一次的结果
    page.onTab(tap('lib'))
    await settle()
    assert.deepEqual(page.data.books.map((b) => b.coverText), ['唐诗', '竞争'])
    assert.deepEqual(page.data.books.map((b) => b.coverTone), [3, 4].map((n) => require('../aigicrm-miniprogram/utils/fabushi-view-model').coverTone(n)))
  })

  await check('书架页签: 状态名、封面、小字; 管理模式下点封面按“书架记录编号”勾选, 再点取消; 平时点进书目页', async () => {
    fixtures = { shelf: { records: [
      { id: 5, bookId: 12, title: '《了凡四训》', status: 'reading', lastPage: 15, totalPages: 100, progressPct: 15 },
      { id: 6, bookId: 13, title: '活法', status: 'wish' }
    ] }, groups: [] }
    const page = open()
    page.onTab(tap('shelf'))
    await settle()
    assert.deepEqual(page.data.visibleShelf.map((r) => [r.statusText, r.coverText, r.titleText, r.subText]),
      [['在读', '了凡四训', '了凡四训', '第 15/100 页 · 15%'], ['想读', '活法', '活法', '想读']])

    page.onShelfTap({ currentTarget: { dataset: { id: 5, bookId: 12 } } })
    assert.equal(navigations.at(-1), '/pages/fabushi/book/index?id=12', '平时: 进书目页')

    page.toggleManage()
    assert.equal(page.data.manageMode, true, '进入管理模式')
    page.onShelfTap({ currentTarget: { dataset: { id: 5, bookId: 12 } } })
    assert.deepEqual({ selected: page.data.selected, first: page.data.visibleShelf[0].checked, second: page.data.visibleShelf[1].checked }, { selected: [5], first: true, second: false }, '按记录编号 5 勾选第一本')
    page.onShelfTap({ currentTarget: { dataset: { id: 5, bookId: 12 } } })
    assert.deepEqual({ selected: page.data.selected, first: page.data.visibleShelf[0].checked }, { selected: [], first: false }, '再点一次取消')
    page.onBatch({ currentTarget: { dataset: { action: 'pin' } } })
    assert.ok(toasts.includes('请先选择书目'), '没选就点批量: 提示先选')
    assert.equal(requests.filter((r) => r.method !== 'GET').length, 0, '没有发出任何写请求')
    page.onShelfTap({ currentTarget: { dataset: { id: 6, bookId: 13 } } })
    page.toggleManage()
    assert.deepEqual({ manage: page.data.manageMode, selected: page.data.selected }, { manage: false, selected: [] }, '退出管理模式时清空选择')
  })

  await check('点书架格子下面的状态: 弹出四个状态可选', async () => {
    const page = open()
    page.onTab(tap('shelf'))
    await settle()
    page.changeShelfStatus({ currentTarget: { dataset: { id: 6 } } })
    assert.equal(actionSheets.length, 1)
    assert.deepEqual(actionSheets[0].itemList, ['想读', '在读', '已读完', '收藏'])
  })

  await check('统计页签(团队): 取的是当月的月报、三类合计与复诵(按成员榜全量逐行加)、环比角标、榜单条宽按最大值折成百分比; 负数的人数不当人数显示; 可切到个人', async () => {
    // 成员榜有 9 行: 页面上只列前 8 行, 但四格的合计要按全量 9 行算
    const ranking = [
      { userId: 1, userName: '甲', postCount: 6, songduCount: 4, suishiCount: 2, zaiduCount: 0, recitationsReceived: 3 },
      { userId: 2, userName: '乙', postCount: 3, songduCount: 1, suishiCount: 1, zaiduCount: 1, recitationsReceived: 0 }
    ].concat(Array.from({ length: 7 }, (_, i) => ({ userId: 10 + i, userName: '成员' + i, postCount: 1, songduCount: 1, suishiCount: 0, zaiduCount: 0, recitationsReceived: 0 })))
    fixtures = {
      monthly: { month: '2026-11', posts: 6, likes: 29, comments: 6, readUsers: 3, memberCount: -1, prev: { postsPct: 12, likesPct: -5, commentsPct: 0, readUsersPct: null },
        ranking, categoryReads: [{ categoryCode: 'a', categoryName: '国学', readCount: 4 }, { categoryCode: 'b', categoryName: '管理', readCount: 1 }],
        bookRanking: [{ bookId: 1, title: '了凡四训', readCount: 2 }] },
      personal: { monthSongdu: 1, monthSuishi: 2, monthZaidu: 3, myStreakDays: 7 }
    }
    const now = new Date()
    const page = open()
    await settle()
    page.onTab(tap('stats'))
    await settle()
    assert.deepEqual({ can: page.data.canViewStats, scope: page.data.stats.scope, people: page.data.stats.memberCount },
      { can: true, scope: 'team', people: 0 })
    assert.equal('monthLabel' in page.data.stats, false, '月份不再塞在 stats 里(【C14】挪到自己的字段, 标题里不带了)')
    // 看的月份默认是当月; 页面标题不靠接口回的月份(夹具里回的是别的月份)
    assert.deepEqual({ month: page.data.statsMonth, label: page.data.statsMonthLabel },
      { month: `${now.getFullYear()}-${pad2(now.getMonth() + 1)}`, label: `${now.getFullYear()}年${now.getMonth() + 1}月` })
    assert.deepEqual(monthlyCalls().map((r) => r.data), [{ month: `${now.getFullYear()}-${pad2(now.getMonth() + 1)}` }], '月报按当月取')
    assert.deepEqual({ rows: page.data.monthlyRanking.length, totals: page.data.teamTotals }, { rows: 8, totals: { songdu: 12, suishi: 3, zaidu: 1, recitations: 3 } })
    assert.deepEqual(page.data.trend, { posts: '↑ 12%', likes: '↓ 5%', comments: '', readUsers: '' }, '环比: 没有数或正好是 0 时不显示角标')
    assert.deepEqual(page.data.monthlyRanking.slice(0, 2).map((r) => [r.userName, r.barPct]), [['甲', 100], ['乙', 50]], '成员榜只列前 8 行, 条宽按最大值折算')
    assert.ok(page.data.monthlyRanking.slice(2).every((r) => r.barPct === 17), '其余各 1 条: 1/6 ≈ 17%')
    assert.deepEqual(page.data.categoryBars.map((r) => [r.categoryName, r.barPct]), [['国学', 100], ['管理', 25]])
    assert.deepEqual(page.data.bookRows.map((r) => [r.title, r.barPct]), [['了凡四训', 100]])
    page.onStatsScope({ currentTarget: { dataset: { scope: 'personal' } } })
    assert.equal(page.data.stats.scope, 'personal')
    assert.deepEqual({ a: page.data.personal.monthSongdu, b: page.data.personal.monthZaidu }, { a: 1, b: 3 })
  })

  // 【FABUSHI-DELTA-20261212 C14 · R7a】统计页签能切月份(和阅读记录页一样: 上一个月重新取, 下个月只能回到当月为止)
  await check('统计页签: 切月份——点「上个月」按上一个月重新取月报; 当月时点「下个月」不动; 往前翻过以后能回到当月为止; 连着切时先发的晚回来不盖掉后一次的', async () => {
    const now = new Date()
    const lastMonth = new Date(now.getFullYear(), now.getMonth() - 1, 1)
    const twoMonthsAgo = new Date(now.getFullYear(), now.getMonth() - 2, 1)
    const key = (d) => `${d.getFullYear()}-${pad2(d.getMonth() + 1)}`
    const title = (d) => `${d.getFullYear()}年${d.getMonth() + 1}月`
    fixtures = { monthly: (params) => ({ month: params.month, ranking: [] }) }
    const page = open()
    await settle()
    page.onTab(tap('stats'))
    await settle()
    assert.equal(page.data.statsCanNext, false, '当月: 「下个月」不能点')
    page.onStatsNextMonth()
    await settle()
    assert.deepEqual({ month: page.data.statsMonth, calls: monthlyCalls().length }, { month: key(now), calls: 1 }, '当月点「下个月」: 不换月份、不取')
    page.onStatsPrevMonth()
    await settle()
    assert.deepEqual({ month: page.data.statsMonth, label: page.data.statsMonthLabel, canNext: page.data.statsCanNext, sent: monthlyCalls()[1].data },
      { month: key(lastMonth), label: title(lastMonth), canNext: true, sent: { month: key(lastMonth) } }, '上一个月: 月份、标题都换, 月报按上一个月取')
    page.onStatsNextMonth()
    await settle()
    assert.deepEqual({ month: page.data.statsMonth, canNext: page.data.statsCanNext, sent: monthlyCalls()[2].data },
      { month: key(now), canNext: false, sent: { month: key(now) } }, '下一个月: 回到当月为止')
    // 连着点两次「上个月」: 第一次的月报晚回来, 不能盖掉第二次的
    fixtures.holdMonthly = true
    page.onStatsPrevMonth()                                  // 上一个月(被扣住)
    page.onStatsPrevMonth()                                  // 上上个月(被扣住)
    assert.deepEqual(heldMonthly.map((r) => r.data.month), [key(lastMonth), key(twoMonthsAgo)], '两次月报都还没回')
    releaseMonthly(1)                                        // 后发的先回
    await settle()
    assert.deepEqual({ shown: page.data.monthly.month, month: page.data.statsMonth }, { shown: key(twoMonthsAgo), month: key(twoMonthsAgo) })
    releaseMonthly(0)                                        // 先发的后回
    await settle()
    assert.equal(page.data.monthly.month, key(twoMonthsAgo), '先发的那一次晚回来: 页面上还是上上个月的')
    assert.equal(page.data.stats.scope, 'team', '切月份不改团队 / 个人那一档')
  })

  // 【FABUSHI-DELTA-20261212 C14 · R7a】个人月统计: 月报成员榜里每人的三个「天数」(C7 加的), 按三项之和从多到少, 人多时翻页
  await check('统计页签: 「个人月统计」——每人这一月诵读 / 随施 / 再读各几天, 按三项之和从多到少, 并列时保持接口给的先后; 每页 10 行; 切月份回第 1 页; 没人发布时是空的', async () => {
    // 条数和天数故意给不一样的数: 行里要的是天数, 不是条数
    const row = (id, name, songduDays, suishiDays, zaiduDays) => ({ userId: id, userName: name, postCount: 9, songduCount: 30 - songduDays, suishiCount: 20 - suishiDays, zaiduCount: 10 - zaiduDays, songduDays, suishiDays, zaiduDays })
    // 共 12 人: 甲 6 天、丙 6 天(并列, 甲在丙前面)、乙 5 天、八位成员各 1 天、丁这一行接口没给天数(按 0)
    const ranking = [row(1, '甲', 3, 2, 1), row(2, '乙', 5, 0, 0), row(3, '丙', 0, 5, 1), { userId: 4, userName: '丁', postCount: 2 }]
      .concat(Array.from({ length: 8 }, (_, i) => row(10 + i, '成员' + i, 1, 0, 0)))
    fixtures = { monthly: { ranking, memberCount: 12 } }
    const page = open()
    await settle()
    page.onTab(tap('stats'))
    await settle()
    // 先按编号找行、不依赖先后: 三个数各取各的, 读的是天数(条数那三个键给的是别的数)。
    // 拿错了先后也会变, 但那样红在「按天数从多到少」那一句上, 说不清是哪一个数拿错了——所以这一句排在先后那一句前面
    const rowOf = (id) => page.data.monthDaysAll.find((r) => r.userId === id)
    assert.deepEqual([rowOf(1), rowOf(3)], [
      { userId: 1, userName: '甲', songduDays: 3, suishiDays: 2, zaiduDays: 1 },
      { userId: 3, userName: '丙', songduDays: 0, suishiDays: 5, zaiduDays: 1 }
    ], '三个数各取各的: 读的是天数, 不是条数')
    assert.deepEqual(page.data.monthDaysRows.map((r) => r.userName), ['甲', '丙', '乙', '成员0', '成员1', '成员2', '成员3', '成员4', '成员5', '成员6'], '第 1 页 10 行, 按天数从多到少')
    assert.deepEqual(page.data.monthDaysRows[0], { userId: 1, userName: '甲', songduDays: 3, suishiDays: 2, zaiduDays: 1 }, '一行只有编号、名字、三个天数')
    assert.deepEqual({ total: page.data.monthDaysTotal, page: page.data.monthDaysPage }, { total: 12, page: 1 })
    assert.equal(page.data.monthlyRanking.length, 8, '成员榜(按条数)照旧是原来的样子')
    page.onMonthDaysPager({ detail: { page: 2, pageSize: 10 } })
    assert.deepEqual(page.data.monthDaysRows.map((r) => r.userName), ['成员7', '丁'], '第 2 页是剩下的两行')
    assert.deepEqual(page.data.monthDaysRows[1], { userId: 4, userName: '丁', songduDays: 0, suishiDays: 0, zaiduDays: 0 }, '接口没给天数的那一行排在最后, 三个天数按 0')
    page.onStatsPrevMonth()
    await settle()
    assert.deepEqual({ page: page.data.monthDaysPage, rows: page.data.monthDaysRows.length }, { page: 1, rows: 10 }, '切月份回第 1 页')
    fixtures = { monthly: { ranking: [], memberCount: 0 } }
    page.onStatsPrevMonth()
    await settle()
    assert.deepEqual({ rows: page.data.monthDaysRows, total: page.data.monthDaysTotal, page: page.data.monthDaysPage }, { rows: [], total: 0, page: 1 }, '没人发布: 空的')
    // 模板: 月份切换那一行只在团队档显示、接在哪个处理函数上; 个人月统计每行写三个天数、人多于一页才出翻页条
    const wxml = require('node:fs').readFileSync(require('node:path').join(__dirname, '..', 'aigicrm-miniprogram', 'pages', 'fabushi', 'index.wxml'), 'utf-8')
    const statsBlock = wxml.slice(wxml.indexOf("<block wx:if=\"{{activeTab === 'stats'}}\">"))   // 统计页签是最后一个页签, 取到文件末尾
    assert.ok(statsBlock.length > 800, '找到统计页签这一块')
    assert.ok(statsBlock.includes('<view wx:if="{{canViewStats && stats.scope === \'team\'}}" class="cal-head stats-month">'), '月份切换那一行只在团队档显示')
    assert.ok(statsBlock.includes('<text class="mini-action secondary" bindtap="onStatsPrevMonth">‹ 上个月</text>'), '「上个月」接在 onStatsPrevMonth 上')
    assert.ok(statsBlock.includes('bindtap="onStatsNextMonth">下个月 ›</text>'), '「下个月」接在 onStatsNextMonth 上')
    assert.ok(statsBlock.includes('<view class="cal-title">{{statsMonthLabel}}</view>'), '月份标题用的是 statsMonthLabel')
    assert.ok(!statsBlock.includes('stats.monthLabel'), '标题里不再带月份')
    assert.ok(statsBlock.includes('<view wx:for="{{monthDaysRows}}" wx:key="userId"'), '个人月统计按 monthDaysRows 逐行画')
    assert.ok(statsBlock.includes('诵读 {{item.songduDays}} 天 · 随施 {{item.suishiDays}} 天 · 再读 {{item.zaiduDays}} 天'), '每行写三个天数')
    assert.ok(statsBlock.includes('<pager wx:if="{{monthDaysTotal > monthDaysPageSize}}"'), '人多于一页才出翻页条')
    assert.ok(statsBlock.includes('bind:change="onMonthDaysPager"'), '翻页条接在 onMonthDaysPager 上')
    assert.ok(statsBlock.includes('total="{{monthDaysTotal}}" unit="人" bind:change="onMonthDaysPager"'), '个人月统计的翻页条按「人」计（不写「条」）')
    // 共用的翻页条里, 每页条数的单位也跟着 unit 走(不传 unit 的页面还是「条」): 不然同一根翻页条上「共 12 人」和「10 条」对不上
    const pagerTpl = require('node:fs').readFileSync(require('node:path').join(__dirname, '..', 'aigicrm-miniprogram', 'components', 'pager', 'index.wxml'), 'utf-8')
    assert.ok(pagerTpl.includes('{{item.value}} {{unit}}') && !pagerTpl.includes('{{item.value}} 条'), '翻页条里每页条数的单位跟着 unit 走, 不写死「条」')
  })

  // 【FABUSHI-DELTA-20261212 C15 · D7】个人那边的「本月诵读 / 本月随施 / 本月再读」按天不按条。首页把接口数据原样放进页面数据,
  // 读的是哪个键只写在模板里(画面抓不到): 这里给的天数和条数不一样, 钉住模板读的是天数、单位是天
  await check('个人那边的本月数字按天: 数字条、个人档三格读的是接口给的天数, 单位是天(不是条数)', async () => {
    fixtures = { settings: { reminderEnabled: 0 }, awake: { todayRecitations: 1, todayGifts: 0, todayPosts: 1 },
      personal: { monthSongdu: 4, monthSuishi: 5, monthZaidu: 6, monthSongduDays: 2, monthSuishiDays: 3, monthZaiduDays: 1, myLikesReceived: 8, myComments: 9, myStreakDays: 7 } }
    const page = open()
    await settle()
    assert.deepEqual([page.data.personal.monthSongduDays, page.data.personal.monthSuishiDays, page.data.personal.monthZaiduDays], [2, 3, 1], '接口给的天数原样进了页面数据')
    const wxml = require('node:fs').readFileSync(require('node:path').join(__dirname, '..', 'aigicrm-miniprogram', 'pages', 'fabushi', 'index.wxml'), 'utf-8')
    assert.ok(wxml.includes('<text class="me-num">{{personal.monthSongduDays || 0}}</text><text class="me-label">本月诵读(天)</text>'), '数字条的「本月诵读」读的是天数、标着(天)')
    assert.ok(wxml.includes('<text class="me-num">{{personal.monthSuishiDays || 0}}</text><text class="me-label">本月随施(天)</text>'), '数字条的「本月随施」读的是天数、标着(天)')
    assert.ok(wxml.includes('<text class="stats-num">{{personal.monthSongduDays || 0}}<text class="stats-unit">天</text></text><text class="stats-label">本月诵读</text>'), '个人档「本月诵读」读的是天数、单位是天')
    assert.ok(wxml.includes('<text class="stats-num">{{personal.monthSuishiDays || 0}}<text class="stats-unit">天</text></text><text class="stats-label">本月随施</text>'), '个人档「本月随施」读的是天数、单位是天')
    assert.ok(wxml.includes('<text class="stats-num">{{personal.monthZaiduDays || 0}}<text class="stats-unit">天</text></text><text class="stats-label">本月再读</text>'), '个人档「本月再读」读的是天数、单位是天')
    // 条数那三个键不再出现在这个页面的模板里
    for (const key of ['monthSongdu', 'monthSuishi', 'monthZaidu']) {
      assert.equal(wxml.includes('{{personal.' + key + ' ||'), false, '页面上不再显示条数 ' + key)
    }
  })

  // 【FABUSHI-DELTA-20261212 片 8 · 缺陷②】觉醒页签数字条的「收评论」原来读的是 myComments, 那是「我发出去的评论」。
  // 接口另给一个「收到的评论」(commentsReceived), 模板改读它。两个数故意不一样: 一样的话读错了也看不出来
  await check('觉醒页签的「收评论」读的是收到的评论(commentsReceived), 不再读我发出的评论(myComments)', async () => {
    fixtures = { settings: { reminderEnabled: 0 }, awake: { todayRecitations: 1, todayGifts: 0, todayPosts: 1 },
      personal: { monthSongduDays: 2, monthSuishiDays: 3, myLikesReceived: 8, myComments: 9, commentsReceived: 4 } }
    const page = open()
    await settle()
    assert.deepEqual([page.data.personal.myComments, page.data.personal.commentsReceived], [9, 4], '接口数据原样进了页面数据')
    const wxml = require('node:fs').readFileSync(require('node:path').join(__dirname, '..', 'aigicrm-miniprogram', 'pages', 'fabushi', 'index.wxml'), 'utf-8')
    assert.ok(wxml.includes('<text class="me-num">{{personal.commentsReceived || 0}}</text><text class="me-label">收评论</text>'), '「收评论」读的是收到的评论')
    assert.equal(wxml.includes('{{personal.myComments'), false, '页面上不再拿「我发出的评论」当数显示')
  })

  // 【2026-12-30 Phase 5】统计页签补 PC 法布施看板：周期切换（本周/本月）+ 团队累计（getFabushiTeamStats）
  await check('统计页签补法布施周期看板与团队累计: getFabushiDashboard(week/month) / getFabushiTeamStats, 页面归一化展示', async () => {
    fixtures = {
      settings: { reminderEnabled: 0 }, monthly: { ranking: [], memberCount: 5 },
      dashboard: { period: 'week', memberCount: 5, todayReadUsers: 2, periodReadUsers: 4, periodCoveragePct: 80, dailyGoalRate: 50, periodPosts: 3, periodLikes: 6, periodComments: 1,
        ranking: [{ userId: 1, userName: '甲', deptName: '一部', readCount: 4 }, { userId: 2, userName: '乙', deptName: '二部', readCount: 2 }] },
      team: { memberCount: 5, totalPosts: 10, likesTotal: 20, commentsTotal: 5, todayReadUsers: 2, coveragePct: 40 }
    }
    const page = open()
    await settle()
    page.onTab(tap('stats'))
    await settle()
    const v = page.data.fabushiDashboardView
    assert.deepEqual({ period: v.periodName, people: v.periodReadUsers, cov: v.periodCoverageText, rows: v.rankingRows.length, pct: v.rankingRows[0].readPct },
      { period: '本周', people: 4, cov: '80%', rows: 2, pct: 100 })
    assert.deepEqual({ posts: page.data.fabushiTeamView.totalPosts, likes: page.data.fabushiTeamView.likesTotal, comments: page.data.fabushiTeamView.commentsTotal },
      { posts: 10, likes: 20, comments: 5 })
    const dashCalls = () => requests.filter((r) => /\/fabushi\/stats\/dashboard/.test(r.url))
    assert.deepEqual(dashCalls().at(-1).data, { period: 'week' })
    page.onStatsPeriod({ currentTarget: { dataset: { period: 'month' } } })
    await settle()
    assert.deepEqual(dashCalls().at(-1).data, { period: 'month' }, '切本月重新拉看板')
    const wxml = require('node:fs').readFileSync(require('node:path').join(__dirname, '..', 'aigicrm-miniprogram', 'pages', 'fabushi', 'index.wxml'), 'utf-8')
    assert.ok(wxml.includes('bindtap="onStatsPeriod"') && wxml.includes('fabushiDashboardView') && wxml.includes('fabushiTeamView'), '统计页签模板接入周期看板与团队累计')
    assert.ok(wxml.includes('bindtap="goHighlights"'), '书架页签有「我的书摘」入口')
  })

  console.log(`PASS: test-miniprogram-fabushi-home (${passed} 条)`)
}

run().catch((err) => {
  console.error(err)
  process.exit(1)
})
