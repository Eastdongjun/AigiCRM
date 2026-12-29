#!/usr/bin/env node
// 发布页(小程序)·导航标题 / 九宫格预览地址 / 成功页文字·单元测试(2026-11-25, 先红后绿)
// 缘起: 用户裁决“小程序法布施界面按原型 v7 重做外观”, 发布页(pages/fabushi/upload/index.js)按原型 B2–B5 重排。
//   重排时发现一个老缺陷: 九宫格预览的地址里, 下载令牌的位置放的是整个应答对象(拼出来是 object Object), 选完图预览一直是裂图、放大也看不了。
//   录音、图片编辑、H5 回传另有测试(test-miniprogram-upload-handback.js / test-miniprogram-image-editor.js), 这里只管这三样。
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const BASE = 'https://api.test'
// 测试用的假下载票据(片段拼接: 不是任何真实票据)
const FAKE_DOWNLOAD_TOKEN = ['dl-token', 'for-test'].join('-')
const requests = []
const toasts = []
const titles = []
const previews = []     // wx.previewImage 放大的图片
const navigations = []  // wx.navigateTo 的目标
const uploads = []      // wx.uploadFile 收到的文件路径
let fixtures = {}
// 录音器的替身(【FABUSHI-DELTA-20261128 R3/S3】边看书边诵): start 只记下入参, 不自己触发 onStart——由用例决定什么时候“真的开始录了”
const recorderHandlers = {}
const recorderStarts = []
const recorder = {
  onStart: (cb) => { recorderHandlers.start = cb },
  onStop: (cb) => { recorderHandlers.stop = cb },
  onError: (cb) => { recorderHandlers.error = cb },
  start: (opts) => { recorderStarts.push(opts) },
  stop: () => { if (recorderHandlers.stop) recorderHandlers.stop({ duration: 3200, tempFilePath: 'wxfile://seg-1.mp3' }) },
}

function ok(data) { return { statusCode: 200, data: { code: 200, data } } }
function route(opts) {
  const url = opts.url || ''
  const method = opts.method || 'GET'
  if (/\/download-token/.test(url)) {
    if (fixtures.tokenFail) return opts.fail({ errMsg: 'request:fail' })
    return opts.success(ok(fixtures.tokenShape === 'string' ? FAKE_DOWNLOAD_TOKEN : { token: FAKE_DOWNLOAD_TOKEN }))
  }
  if (/\/fabushi\/books\/\d+\/sections$/.test(url)) return opts.success(ok({ sections: fixtures.sections || [] }))
  if (method === 'POST' && /\/fabushi\/books\/\d+\/sections\/self$/.test(url)) return opts.success(ok({ id: 9101, reused: false }))
  if (method === 'POST' && /\/fabushi\/posts$/.test(url)) return opts.success(ok({ id: 7701 }))
  if (method === 'POST' && /\/attachments$/.test(url)) return opts.success(ok(true))
  if (/\/fabushi\/books$/.test(url)) return opts.success(ok({ records: fixtures.books || [], total: (fixtures.books || []).length }))
  return opts.success(ok(null))
}

global.wx = {
  request: (opts) => { requests.push({ url: opts.url, method: opts.method || 'GET', data: opts.data }); route(opts) },
  getStorageSync: () => 'tok',
  setStorageSync: () => {},
  removeStorageSync: () => {},
  showToast: (opts) => toasts.push(opts && opts.title),
  showModal: () => {},
  setNavigationBarTitle: (opts) => titles.push(opts && opts.title),
  navigateTo: (opts) => navigations.push(opts.url),
  navigateBack: () => {},
  redirectTo: () => {},
  switchTab: () => {},
  vibrateShort: () => {},
  createInnerAudioContext: () => ({ stop() {}, play() {} }),
  previewImage: (opts) => previews.push(opts),
  getRecorderManager: () => recorder,
  uploadFile: (opts) => {
    uploads.push(opts.filePath)
    opts.success({ statusCode: 200, data: JSON.stringify({ code: 200, data: { id: 6000 + uploads.length } }) })
  },
}
const app = { globalData: { demoMode: false, apiBaseUrl: BASE, currentUser: { id: 7, username: 'admin', roles: ['admin'] }, permissions: [] } }
global.getApp = () => app
global.getCurrentPages = () => []
let pageConfig = null
global.Page = (config) => { pageConfig = config }

require('../aigicrm-miniprogram/pages/fabushi/upload/index.js')
assert.ok(pageConfig, '页面配置已捕获')

const settle = () => new Promise((resolve) => setTimeout(resolve, 40))
const pick = (value) => ({ detail: { value: String(value) } })
const tapValue = (value) => ({ currentTarget: { dataset: { value } } })
const BOOKS = [
  { id: 1, title: '论语', categoryCode: 'guoxue', categoryName: '国学建议书目', author: '杨伯峻', editionType: 'translation' },
  { id: 2, title: '《道德经》', categoryCode: 'guoxue', categoryName: '国学建议书目', author: '陈鼓应', editionType: 'annotated' }
]

function open(query) {
  requests.length = 0
  toasts.length = 0
  titles.length = 0
  const page = Object.create(pageConfig)
  page.data = JSON.parse(JSON.stringify(pageConfig.data))
  page.setData = function (patch, done) { Object.assign(this.data, patch); if (typeof done === 'function') done() }
  page.onLoad(query || {})
  return page
}

// 选到一本书: 类别 0 → 书目 titles 里的第 titlePos 本
async function chooseBook(page, title, extra) {
  page.onCategoryChange(pick(0))
  page.onTitleChange(pick(page.data.titles.indexOf(title)))
  await settle()
  if (extra) page.onEditionChange(pick(extra))
  await settle()
}

async function run() {
  let passed = 0
  const check = async (name, fn) => { await fn(); passed++; console.log('  ok  ' + name) }

  await check('导航标题随类型走: 进页面“发布 · 每日诵读”; 带类型进来、切换类型都会改', async () => {
    fixtures = { books: BOOKS }
    let page = open()
    await settle()
    assert.deepEqual(titles, ['发布 · 每日诵读'])
    page.onScope(tapValue('suishi'))
    assert.equal(titles.at(-1), '发布 · 每日随施')
    page.onScope(tapValue('zaidu'))
    assert.equal(titles.at(-1), '发布 · 再读一本')
    page = open({ scope: 'suishi' })
    await settle()
    assert.deepEqual({ scope: page.data.scopeType, title: titles.at(-1) }, { scope: 'suishi', title: '发布 · 每日随施' }, '从觉醒主卡“去随施”进来')
    page = open({ scope: 'nope' })
    await settle()
    assert.equal(page.data.scopeType, 'songdu', '认不出的类型回到每日诵读')
  })

  await check('九宫格预览: 格子里的小图走缩略图接口, 点开放大用原图; 地址带下载令牌(不是整个应答对象); 令牌接口给字符串也认; 接口失败时地址不带令牌但不报错; 没有图片不取令牌', async () => {
    fixtures = { books: BOOKS }
    let page = open({ scope: 'suishi' })
    await settle()
    page.setData({ attachments: [{ fileId: 6001, fileType: 'image', name: 'a.jpg' }, { fileId: 6002, fileType: 'audio', name: 'b.mp3' }, { fileId: 6003, fileType: 'image', name: 'c.jpg' }] })
    page.syncImageAttachments()
    await settle()
    // 格子里的小图取缩略图(此前取原图, FABUSHI-FEED-THUMBNAIL-DELTA-20261206); 放大用的 origin 仍是原图
    assert.deepEqual(page.data.imageAttachments.map((x) => x.preview),
      ['https://api.test/api/file/download/6001?thumbnail=1&token=' + FAKE_DOWNLOAD_TOKEN, 'https://api.test/api/file/download/6003?thumbnail=1&token=' + FAKE_DOWNLOAD_TOKEN],
      '只有图片进九宫格; 小图走缩略图接口; 地址带的是令牌本身')
    assert.deepEqual(page.data.imageAttachments.map((x) => x.origin),
      ['https://api.test/api/file/download/6001?token=' + FAKE_DOWNLOAD_TOKEN, 'https://api.test/api/file/download/6003?token=' + FAKE_DOWNLOAD_TOKEN],
      '点开放大用的是原图')
    assert.ok(!page.data.imageAttachments.some((x) => x.preview.includes('object') || x.origin.includes('object')), '地址里没有 object Object')
    page.previewImage({ currentTarget: { dataset: { index: 1 } } })
    assert.deepEqual(previews.splice(0).map((p) => [p.current, p.urls]), [[
      'https://api.test/api/file/download/6003?token=' + FAKE_DOWNLOAD_TOKEN,
      ['https://api.test/api/file/download/6001?token=' + FAKE_DOWNLOAD_TOKEN, 'https://api.test/api/file/download/6003?token=' + FAKE_DOWNLOAD_TOKEN]
    ]], '点第二张: 从第二张原图开始看, 左右翻的都是原图')

    fixtures.tokenShape = 'string'
    page.syncImageAttachments()
    await settle()
    assert.equal(page.data.imageAttachments[0].preview, 'https://api.test/api/file/download/6001?thumbnail=1&token=' + FAKE_DOWNLOAD_TOKEN, '令牌接口直接给字符串')

    fixtures = { books: BOOKS, tokenFail: true }
    page = open({ scope: 'suishi' })
    await settle()
    page.setData({ attachments: [{ fileId: 6001, fileType: 'image', name: 'a.jpg' }] })
    page.syncImageAttachments()
    await settle()
    assert.deepEqual({ previews: page.data.imageAttachments, toasts: toasts.length }, { previews: [], toasts: 0 }, '取不到令牌: 不出裂图地址(列表留空), 不弹错')

    requests.length = 0
    page.setData({ attachments: [{ fileId: 6002, fileType: 'audio', name: 'b.mp3' }] })
    page.syncImageAttachments()
    await settle()
    assert.deepEqual({ previews: page.data.imageAttachments, tokenCalls: requests.filter((r) => /\/download-token/.test(r.url)).length }, { previews: [], tokenCalls: 0 }, '没有图片附件: 不取令牌')
  })

  await check('成功页的文字(每日诵读): “每日诵读已发布”, 说明里写书名、语音段数、图片张数', async () => {
    fixtures = { books: BOOKS }
    const page = open()
    await settle()
    await chooseBook(page, '论语')
    page.setData({ attachments: [{ fileId: 6001, fileType: 'audio', name: 'a.mp3' }, { fileId: 6002, fileType: 'audio', name: 'b.mp3' }, { fileId: 6003, fileType: 'image', name: 'c.jpg' }] })
    page.onContent({ detail: { value: '学而时习之' } })
    page.submit()
    await settle(); await settle()
    assert.deepEqual({ success: page.data.success, title: page.data.successTitle, summary: page.data.successSummary },
      { success: true, title: '每日诵读已发布', summary: '《论语》，语音 2 段，图片 1 张，已存入我的觉醒，书友在认知广场可以复诵你的声音。' })
  })

  await check('成功页的文字(再读一本 · 自录章节 / 每日随施 · 无附件)', async () => {
    fixtures = { books: BOOKS }
    let page = open({ scope: 'zaidu' })
    await settle()
    await chooseBook(page, '《道德经》')
    page.toggleManualSection()
    page.onManualSection({ detail: { value: '第八章 · 上善若水' } })
    page.onContent({ detail: { value: '抄了三遍' } })
    page.submit()
    await settle(); await settle()
    assert.deepEqual({ success: page.data.success, title: page.data.successTitle, summary: page.data.successSummary },
      { success: true, title: '再读一本已发布', summary: '《道德经》第八章 · 上善若水，已存入我的觉醒，书友在认知广场可以给它点木鱼。' }, '书名去掉已有的书名号, 不重复套')

    // 随施不关联书目: 即使之前选过一本书(数据里还留着), 成功页的说明里也不写书名
    page = open({ scope: 'suishi' })
    await settle()
    page.onCategoryChange(pick(0))
    page.onTitleChange(pick(0))
    await settle()
    assert.equal(page.data.titles[page.data.titleIndex], '论语', '前提: 数据里确实留着一本选过的书')
    page.onContent({ detail: { value: '下班路上的晚霞' } })
    page.submit()
    await settle(); await settle()
    assert.deepEqual({ title: page.data.successTitle, summary: page.data.successSummary },
      { title: '每日随施已发布', summary: '已存入我的觉醒，书友在认知广场可以给它点木鱼。' }, '随施不关联书目; 没有附件就不写附件')
  })

  // 【FABUSHI-DELTA-20261212 R2】「选书选段」直接删掉：每日诵读只剩一条路——选书，然后写或传文字、图片，对着它朗读背诵。
  //   选书保留(后端规定每日诵读必须关联一本已审核的书，11-23 的裁决 Q4)；后端不用改，以前用 B 通道发的内容照常显示。
  await check('每日诵读没有通道页签、没有「具体段落」；选了书不拉章节（切到再读一本才拉）；提交不带章节', async () => {
    const wxml = fs.readFileSync(path.join(__dirname, '../aigicrm-miniprogram/pages/fabushi/upload/index.wxml'), 'utf8')
    const wxss = fs.readFileSync(path.join(__dirname, '../aigicrm-miniprogram/pages/fabushi/upload/index.wxss'), 'utf8')
    assert.ok(!/channel-tabs|onChannel|data-value="A"|data-value="B"/.test(wxml), '模板里没有通道页签')
    assert.ok(!/具体段落|请选择段落/.test(wxml), '模板里没有「具体段落」')
    assert.ok(!/channel-tabs/.test(wxss), '样式里没有通道页签那一组')
    assert.equal('channel' in pageConfig.data, false, '页面的数据里没有 channel')
    assert.equal(typeof pageConfig.onChannel, 'undefined', '没有切通道的处理函数')
    assert.ok(wxml.includes('选一本书，对着它朗读背诵；至少录一段语音'), '底部说明换成了新路子的说法')
    assert.ok(!wxml.includes('A 通道') && !wxml.includes('B 通道'), '底部说明里不再提通道')

    fixtures = { books: BOOKS, sections: [{ id: 11, title: '上篇', children: [{ id: 12, title: '第一章', children: [] }] }] }
    let p = open()
    await settle()
    requests.length = 0
    await chooseBook(p, '论语')
    assert.deepEqual(requests.filter((r) => /\/sections$/.test(r.url)), [], '每日诵读下选了书：不拉章节')
    // 数据里留着一个章节(以前用 B 发的、或者从别的类型切过来)：提交时也不带
    p.setData({ sections: [{ id: 12, path: '上篇 / 第一章' }], sectionNames: ['上篇 / 第一章'], sectionIndex: 0 })
    p.onContent({ detail: { value: '学而时习之' } })
    p.setData({ attachments: [{ fileId: 6001, fileType: 'audio', name: 'a.mp3' }] })
    p.submit()
    await settle(); await settle()
    const sent = requests.find((r) => r.method === 'POST' && /\/fabushi\/posts$/.test(r.url))
    assert.ok(sent, '发出去了')
    // 请求工具不传 null / undefined（没填的字段不进请求体），所以「不带章节」在请求里就是这个字段不存在
    assert.deepEqual({ scope: sent.data.scopeType, bookId: sent.data.bookId }, { scope: 'songdu', bookId: 1 }, '带着书')
    assert.strictEqual(sent.data.sectionId, undefined, '提交不带章节（请求体里没有这个字段）')
    assert.equal(p.data.successSummary, '《论语》，语音 1 段，已存入我的觉醒，书友在认知广场可以复诵你的声音。', '成功页的说明里不写段落')

    // 切到再读一本：章节照旧拉
    requests.length = 0
    p = open({ scope: 'zaidu' })
    await settle()
    await chooseBook(p, '论语')
    assert.deepEqual(p.data.sectionNames, ['上篇', '上篇 / 第一章'], '再读一本下选了书：章节照旧拉、拍平成路径')
    p.onSectionChange(pick(1))
    p.onContent({ detail: { value: '学而时习之，不亦说乎' } })
    p.submit()
    await settle(); await settle()
    const sentZaidu = requests.find((r) => r.method === 'POST' && /\/fabushi\/posts$/.test(r.url))
    assert.deepEqual({ scope: sentZaidu.data.scopeType, sectionId: sentZaidu.data.sectionId }, { scope: 'zaidu', sectionId: 12 }, '再读一本照旧带章节')
  })

  await check('「边看书边诵」还在（挪到选书下面、每日诵读下一直显示）：选中一本有电子书的书，点它时录音被启动、跳到阅读器并带上 mode=recite；回来自动停录并存成一段', async () => {
    const wxml = fs.readFileSync(path.join(__dirname, '../aigicrm-miniprogram/pages/fabushi/upload/index.wxml'), 'utf8')
    // 位置按两处真的会画出来的东西量：选书那张卡片、写内容那张卡片（不拿注释里的词当位置，注释挪了位置量不出来）
    const pickAt = wxml.indexOf('<view class="card select-card">')
    const reciteAt = wxml.indexOf('class="read-recite')
    const contentAt = wxml.indexOf('<view class="card composer"')
    assert.ok(pickAt >= 0 && contentAt > pickAt, '前提：选书卡片在内容卡片前面')
    assert.ok(reciteAt > pickAt && reciteAt < contentAt, '「边看书边诵」排在选书那一段的后面、内容卡片的前面')
    assert.ok(new RegExp('<view wx:if="\\{\\{scopeType === \'songdu\'\\}\\}" class="read-recite').test(wxml), '每日诵读下一直显示（不再挂在通道 B 上）')

    fixtures = { books: BOOKS.concat([{ id: 3, title: '了凡四训', categoryCode: 'guoxue', categoryName: '国学建议书目', author: '袁了凡', editionType: 'paper', pdfFileId: 9001, layoutType: 'scanned' }]) }
    const page = open()
    await settle()
    navigations.length = 0
    recorderStarts.length = 0
    toasts.length = 0
    page.openReaderWhileRecording()
    assert.deepEqual({ toasts: toasts.slice(), starts: recorderStarts.length, navigations: navigations.slice() }, { toasts: ['先在上方选一本书'], starts: 0, navigations: [] }, '没选书：只提示，不起录音、不跳页')
    await chooseBook(page, '了凡四训')
    page.openReaderWhileRecording()
    assert.deepEqual(recorderStarts.slice(), [{ format: 'mp3', duration: 300000, sampleRate: 44100, numberOfChannels: 1, encodeBitRate: 96000 }], '先起录音（5 分钟一段）')
    assert.deepEqual(navigations.slice(), ['/pages/fabushi/reader/index?bookId=3&pdfFileId=9001&layoutType=scanned&mode=recite'], '再跳阅读器，带上对照诵读的模式')
    assert.equal(page._reciteReading, true)
    // 真的开始录了（录音器的 onStart 晚一步才来）
    recorderHandlers.start()
    assert.equal(page.data.recording, true)
    // 从阅读器回到发布页: 自动停录，这一段走 onStop 入库
    uploads.length = 0
    page.onShow()
    assert.equal(page.data.recording, false, '回来就停录')
    await settle(); await settle()
    assert.deepEqual({ uploads: uploads.slice(), audio: page.data.attachments.filter((a) => a.fileType === 'audio').map((a) => ({ fileId: a.fileId, seconds: a.durationSeconds })), still: page._reciteReading },
      { uploads: ['wxfile://seg-1.mp3'], audio: [{ fileId: 6001, seconds: 3 }], still: false }, '这一段自动存成一条语音附件')
    assert.equal(page._recTimer, null, '计时的定时器清掉了')
  })

  // 【2026-11-26 按小程序原型 v7】原型 B4 的选书是一行合并的选择器(“国学建议 ·《道德经》· 陈鼓应注” + “换版本 ›”),
  // 重做外观时这一处留了三行下拉, 用户说“还有小程序的”之后补上: 一个三列选择器(类别 / 书目 / 版本) + 右侧“换版本”。
  await check('选书是一行合并的选择器: 三列是类别 / 书目 / 版本; 滚动前两列时后面的列跟着换; 确认后选中的是那一版', async () => {
    fixtures = { books: BOOKS.concat([
      { id: 3, title: '论语', categoryCode: 'guoxue', categoryName: '国学建议书目', author: '杨伯峻', editionType: 'paper' },
      { id: 4, title: '活法', categoryCode: 'manage', categoryName: '管理类', author: '稻盛和夫' }
    ]) }
    const page = open({ scope: 'zaidu' })
    await settle()
    assert.deepEqual(page.data.bookPicker.map((col) => col.slice()), [
      ['国学建议书目', '管理类'], ['论语', '《道德经》'], ['translation', 'paper']
    ], '三列: 类别 / 第一个类别下的书目 / 第一本书的各个版本')
    assert.deepEqual(page.data.bookSummary, '', '还没选: 摘要是空的')
    assert.equal(page.currentBookId(), null)

    // 滚第一列到“管理类”: 第二列换成该类别下的书目, 第三列换成那本书的版本
    page.onBookColumnChange({ detail: { column: 0, value: 1 } })
    assert.deepEqual(page.data.bookPicker.map((col) => col.slice()), [['国学建议书目', '管理类'], ['活法'], ['默认版本']])
    // 滚第二列: 第三列换成那本书的版本
    page.onBookColumnChange({ detail: { column: 0, value: 0 } })
    page.onBookColumnChange({ detail: { column: 1, value: 1 } })
    assert.deepEqual(page.data.bookPicker[2].slice(), ['annotated'], '《道德经》只有一个版本')
    assert.deepEqual({ c: page.data.categoryIndex, t: page.data.titleIndex }, { c: -1, t: -1 }, '只滚动、没确认: 页面的选择不变')

    // 确认: 国学建议书目 → 论语 → 第 2 个版本
    requests.length = 0
    page.onBookPicked({ detail: { value: [0, 0, 1] } })
    await settle()
    assert.deepEqual(
      { c: page.data.categoryIndex, t: page.data.titleIndex, e: page.data.editionIndex, id: page.currentBookId() },
      { c: 0, t: 0, e: 1, id: 3 })
    assert.equal(page.data.bookSummary, '国学建议书目 ·《论语》· paper')
    assert.deepEqual(page.data.bookPickerIndex.slice(), [0, 0, 1])
    assert.ok(requests.some((r) => /\/fabushi\/books\/3\/sections$/.test(r.url)), '章节按选中的那一版取')

    // 右侧“换版本”: 回到同一本书的第 1 个版本, 三列选择器也跟着对齐
    page.onEditionChange(pick(0))
    await settle()
    assert.deepEqual({ id: page.currentBookId(), summary: page.data.bookSummary }, { id: 1, summary: '国学建议书目 ·《论语》· translation' })
    assert.deepEqual(page.data.bookPickerIndex.slice(), [0, 0, 0])

    // 确认时给的值不完整 / 不是数字: 按第 0 个处理, 不抛错
    page.onBookPicked({ detail: { value: ['x'] } })
    await settle()
    assert.deepEqual({ c: page.data.categoryIndex, t: page.data.titleIndex, e: page.data.editionIndex }, { c: 0, t: 0, e: 0 })
  })

  console.log(`PASS: test-miniprogram-fabushi-upload-view (${passed} 条)`)
}

run().catch((err) => {
  console.error(err)
  process.exit(1)
})
