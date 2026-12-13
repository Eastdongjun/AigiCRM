#!/usr/bin/env node
// 法布施详情页(小程序)·评论分页与复诵状态·单元测试(2026-11-24 GL-14, 先红后绿 + 变异自证)
// 在 node 下驱动真实的 pages/fabushi/detail/index.js(参照 test-miniprogram-customer-filter.js 的 Page 捕获模式),
// wx.request / wx.uploadFile / 录音管理器 / 播放器都是桩。
//
// 【已确认缝隙(缝由来: 已批准的《GO-LIVE-PLAN-20261124》GL-14 “小程序评论加载更多”与语音兜底)】
//   页面视图模型 —— 抓评论分页的推进与复位、复诵模式的状态流转;
//   抓不到: 触底事件是否真的接到 loadMoreComments(WXML 绑定, 由模板绑定契约与开发者工具走查负责)、真机录音。
// 【FABUSHI-DELTA-20261212 C19(2026-12-13)】加了: 删复诵 / 删评论按三种人(本人、内容管理员、都没有的)看入口和确认框;
//   语音条(正文附件、复诵、语音评论)点了放哪一段、放到哪儿了、同一时间只放一段。长相抓不到(靠开发者工具里的截图和样例并排看)。
const assert = require('node:assert/strict')

let post = { id: 501, userId: 7, title: '今日诵读', content: '内容' }   // 详情接口返回的作品(每个场景可以换)
// 测试用的假下载票据(片段拼接: 不是任何真实票据, 也不让凭据扫描把它当成字面量)
const FAKE_DOWNLOAD_TOKEN = ['dl-token', 'for-test'].join('-')
const requests = []      // wx.request 的调用: { url, method, data }
const uploads = []       // wx.uploadFile 的调用: { filePath, formData }
const toasts = []
const modals = []        // 确认框的标题
const modalBoxes = []    // 确认框的全部内容(标题、正文、按钮上的字)
const titles = []        // wx.setNavigationBarTitle 设过的标题
const pageScrolls = []   // wx.pageScrollTo 被调用的次数(应当一直是 0)
const previews = []      // wx.previewImage 放大的图片
const audios = []        // 播放器桩: 页面让放过的每一段
let modalConfirm = null  // wx.showModal 的 success 回调(用例里显式确认/取消)
let commentFeed = []     // 接口返回的评论列表(每个场景自己设)
let recitationFeed = []  // 接口返回的复诵列表(每个场景自己设)
let attachments = []     // 详情接口返回的附件(每个场景自己设)
let recorder = null
let uploadSeq = 0        // 上传序号(每个场景从 0 开始): 第 n 次上传得到的文件 id = 77000 + n

// 三种人(C19): 默认是管理员; 普通同事本人、只有内容管理权限的、既不是本人也没有权限的, 由场景指定。
//   这三种人都不是 admin 角色, 权限码要一个个给: 进详情页先要有查看权限
const ME = { userId: 7, username: 'spec_me', roles: [] }
const MANAGER = { userId: 9, username: 'spec_manager', roles: ['content_manager'] }
const OTHER = { userId: 9, username: 'spec_other', roles: [] }
const VIEW_CODES = ['fabushi:view']
const MANAGE_CODES = ['fabushi:content:manage']

function ok(data) { return { statusCode: 200, data: { code: 200, data } } }
function route(opts) {
  const url = opts.url || ''
  const method = opts.method || 'GET'
  if (/\/fabushi\/posts\/501$/.test(url)) return opts.success(ok({ post, attachments, likeCount: 0 }))
  if (/\/fabushi\/posts\/501\/comments$/.test(url)) {
    // 服务端收到评论后, 新评论排在列表最前(下次拉取就能看到)
    if (method === 'POST') commentFeed = [comment(99, { content: (opts.data && opts.data.content) || '语音评论', type: (opts.data && opts.data.type) || 'text' })].concat(commentFeed)
    return opts.success(ok(commentFeed))
  }
  if (/\/fabushi\/posts\/501\/recitations$/.test(url)) return opts.success(ok(method === 'POST' ? true : recitationFeed))
  if (/download-token/.test(url)) return opts.success(ok({ token: FAKE_DOWNLOAD_TOKEN }))
  return opts.success(ok(true))
}
function makeRecorder() {
  const handlers = {}
  const calls = { start: [], stop: 0 }
  recorder = {
    handlers,
    calls,
    onStart(fn) { handlers.start = fn },
    onStop(fn) { handlers.stop = fn },
    onError(fn) { handlers.error = fn },
    start(options) { calls.start.push(options) },
    stop() { calls.stop += 1 },
  }
  return recorder
}

function makeAudio() {
  // 播放器桩(C19): 记下地址、播了几次、先停了几次、停了几次、销毁了几次; 放完 / 放不出来 / 报进度由用例触发
  const audio = { src: '', plays: 0, pauses: 0, stops: 0, destroys: 0, currentTime: 0, duration: 0, endedHandler: null, errorHandler: null, timeHandler: null }
  audio.play = () => { audio.plays += 1 }
  audio.pause = () => { audio.pauses += 1 }
  audio.stop = () => { audio.stops += 1 }
  audio.destroy = () => { audio.destroys += 1 }
  audio.onEnded = (fn) => { audio.endedHandler = fn }
  audio.onError = (fn) => { audio.errorHandler = fn }
  audio.onTimeupdate = (fn) => { audio.timeHandler = fn }
  audio.fireEnded = () => { if (audio.endedHandler) audio.endedHandler() }
  audio.fireError = () => { if (audio.errorHandler) audio.errorHandler() }
  audio.fireTime = () => { if (audio.timeHandler) audio.timeHandler() }
  audios.push(audio)
  return audio
}

global.wx = {
  request: (opts) => { requests.push({ url: opts.url, method: opts.method || 'GET', data: opts.data }); route(opts) },
  uploadFile: (opts) => {
    uploads.push({ filePath: opts.filePath, formData: opts.formData })
    opts.success({ statusCode: 200, data: JSON.stringify({ code: 200, data: { id: 77000 + (++uploadSeq) } }) })
    return {}
  },
  getRecorderManager: () => recorder,
  getStorageSync: () => 'tok',
  setStorageSync: () => {},
  removeStorageSync: () => {},
  showToast: (opts) => toasts.push(opts && opts.title),
  showModal: (opts) => { modals.push(opts && opts.title); modalBoxes.push(opts); modalConfirm = opts && opts.success },
  setNavigationBarTitle: (opts) => titles.push(opts && opts.title),
  nextTick: (fn) => fn(),
  pageScrollTo: () => pageScrolls.push(1),   // 页面脚本不应该调用它(导航契约禁用): 调用了这里会记下来
  previewImage: (opts) => previews.push(opts),
  navigateBack: () => {},
  navigateTo: () => {},
  redirectTo: () => {},
  switchTab: () => {},
  createInnerAudioContext: () => makeAudio(),
}
// 接口域名给一个非空的值: 可播地址必须是完整的网络地址(小程序里相对路径放不出声音), 空域名下看不出差别
const app = { globalData: { demoMode: false, apiBaseUrl: 'https://api.test', currentUser: { userId: 7, username: 'admin', roles: ['admin'] }, permissions: [] } }
global.getApp = () => app
global.getCurrentPages = () => []
let pageConfig = null
global.Page = (config) => { pageConfig = config }

require('../aigicrm-miniprogram/pages/fabushi/detail/index.js')
assert.ok(pageConfig, '详情页配置已捕获')

const drain = () => new Promise((resolve) => setImmediate(resolve))
const settle = () => new Promise((resolve) => setTimeout(resolve, 40))   // 多步的 Promise 链(取令牌 → 取复诵列表 → 整理)都走完
const comment = (n, extra) => Object.assign({ id: n, type: 'text', content: `评论 ${n}`, userName: '同学' }, extra || {})
const commentPosts = () => requests.filter((r) => /\/comments$/.test(r.url) && r.method === 'POST')
const recitationPosts = () => requests.filter((r) => /\/recitations$/.test(r.url) && r.method === 'POST')
// 最近一个确认框的正文 / 按钮上的字
const lastModal = () => modalBoxes[modalBoxes.length - 1] || {}
// 发给某个地址(结尾那一段)的 DELETE
const deletesOf = (tail) => requests.filter((r) => r.method === 'DELETE' && r.url.slice(-tail.length) === tail)
const tapVoice = (key, src) => ({ currentTarget: { dataset: { key, src } } })
const tapRemove = (id) => ({ currentTarget: { dataset: { id } } })

async function openPage(comments, options, seed) {
  commentFeed = comments
  recitationFeed = (seed && seed.recitationFeed) || []
  attachments = (seed && seed.attachments) || []
  post = (seed && seed.post) || { id: 501, userId: 7, title: '今日诵读', content: '内容' }
  // 现在是谁(C19): 不指定 = 管理员(什么权限都有)
  app.globalData.currentUser = (seed && seed.user) || { userId: 7, username: 'admin', roles: ['admin'] }
  app.globalData.permissions = !seed || !seed.user ? [] : VIEW_CODES.concat(seed.user === MANAGER ? MANAGE_CODES : [])
  // 权限「已回填」: 非 admin 的人进页面前会等权限回填(真机上等的是 /auth/info), 这里直接说已经好了
  app.globalData.permissionsLoaded = true
  makeRecorder()
  uploadSeq = 0
  requests.length = 0
  uploads.length = 0
  toasts.length = 0
  modals.length = 0
  modalBoxes.length = 0
  titles.length = 0
  pageScrolls.length = 0
  previews.length = 0
  audios.length = 0
  const page = Object.create(pageConfig)
  page.data = JSON.parse(JSON.stringify(pageConfig.data))
  page.setData = function (patch, done) { Object.assign(this.data, patch); if (typeof done === 'function') done() }
  page.onLoad(Object.assign({ id: '501' }, options || {}))
  await drain()
  return page
}

async function run() {
  // ---- 1. 首屏 10 条; 逐页加载到尾; 到尾后再点不变 ----
  let page = await openPage(Array.from({ length: 25 }, (_, i) => comment(i + 1)))
  assert.deepStrictEqual(
    { shown: page.data.comments.length, total: page.data.commentsTotal, more: page.data.hasMoreComments },
    { shown: 10, total: 25, more: true },
    '首屏 10 条, 共 25 条, 还有更多')
  page.loadMoreComments()
  assert.deepStrictEqual({ shown: page.data.comments.length, more: page.data.hasMoreComments }, { shown: 20, more: true }, '第二次: 20 条')
  page.loadMoreComments()
  assert.deepStrictEqual({ shown: page.data.comments.length, more: page.data.hasMoreComments }, { shown: 25, more: false }, '第三次: 25 条, 没有更多了')
  page.loadMoreComments()
  assert.deepStrictEqual({ shown: page.data.comments.length, more: page.data.hasMoreComments }, { shown: 25, more: false }, '到尾后再点: 不变')
  assert.deepStrictEqual(page.data.comments.map((c) => c.id), Array.from({ length: 25 }, (_, i) => i + 1), '顺序与接口一致, 没有重复')

  // ---- 2. 不足一页: 一开始就没有“更多” ----
  page = await openPage(Array.from({ length: 4 }, (_, i) => comment(i + 1)))
  assert.deepStrictEqual({ shown: page.data.comments.length, more: page.data.hasMoreComments }, { shown: 4, more: false }, '只有 4 条: 全部显示')
  page = await openPage([])
  assert.deepStrictEqual({ shown: page.data.comments.length, total: page.data.commentsTotal, more: page.data.hasMoreComments }, { shown: 0, total: 0, more: false }, '没有评论')

  // ---- 3. 发完评论重新拉取: 回到第一页, 新评论在列表里; 之后的“加载更多”从第二页接着走 ----
  page = await openPage(Array.from({ length: 35 }, (_, i) => comment(i + 1)))
  page.loadMoreComments()
  assert.deepStrictEqual({ shown: page.data.comments.length, more: page.data.hasMoreComments }, { shown: 20, more: true }, '先加载到 20 条')
  page.setData({ commentText: '新写的一条' })
  const before = commentPosts().length
  page.submitComment()
  await drain()
  assert.strictEqual(commentPosts().length, before + 1, '发出一条评论')
  assert.deepStrictEqual(commentPosts().at(-1).data, { content: '新写的一条', type: 'text' }, '文字评论的载荷')
  assert.deepStrictEqual({ shown: page.data.comments.length, more: page.data.hasMoreComments }, { shown: 10, more: true }, '重新拉取后回到第一页 10 条')
  assert.strictEqual(page.data.comments[0].content, '新写的一条', '新评论排在最前')
  assert.strictEqual(page.data.commentText, '', '输入框已清空')
  page.loadMoreComments()
  assert.deepStrictEqual({ shown: page.data.comments.length, more: page.data.hasMoreComments }, { shown: 20, more: true }, '加载更多: 第二页 20 条(不是跳到第三页)')

  // ---- 4. 音频评论补可播地址(带下载票据); 文字评论不补 ----
  page = await openPage([comment(1), comment(2, { type: 'audio', audioFileId: 8801 })])
  assert.ok(page.data.comments[1].audioUrl.includes('/api/file/download/8801'), '音频评论有可播地址')
  assert.ok(page.data.comments[1].audioUrl.includes('token=' + FAKE_DOWNLOAD_TOKEN), '可播地址带下载票据')
  assert.strictEqual(page.data.comments[0].audioUrl, undefined, '文字评论不补')

  // ---- 5. 复诵成功: mp3 / 60 秒上限; 停录后上传并提交到复诵接口; 状态复位 ----
  page = await openPage([])
  assert.strictEqual(page.data.canCreate, true, '管理员可以互动')
  page.toggleRecite()
  assert.deepStrictEqual({ mode: page.data.reciteMode, flag: page._reciteMode }, { mode: true, flag: true }, '进入复诵模式')
  assert.strictEqual(recorder.calls.start.length, 1, '开始录音')
  assert.strictEqual(recorder.calls.start[0].format, 'mp3', '小程序端录 mp3')
  assert.strictEqual(recorder.calls.start[0].duration, 300000, '单段上限 5 分钟(R1 2026-11-28)')
  recorder.handlers.stop({ tempFilePath: 'wxfile://tmp/recite.mp3', duration: 5200 })
  await drain()
  assert.deepStrictEqual(uploads.map((u) => u.filePath), ['wxfile://tmp/recite.mp3'], '录完即上传')
  assert.deepStrictEqual(recitationPosts().map((r) => r.data), [{ audioFileId: 77001, durationSeconds: 5 }], '提交到复诵接口, 时长取整到秒')
  assert.deepStrictEqual({ mode: page.data.reciteMode, flag: page._reciteMode }, { mode: false, flag: false }, '提交后退出复诵模式')
  assert.ok(toasts.includes('复诵已挂到本内容下'), '提示成功')

  // ---- 6. 复诵不足 1 秒: 丢弃, 不上传 ----
  page = await openPage([])
  page.toggleRecite()
  recorder.handlers.stop({ tempFilePath: 'wxfile://tmp/short.mp3', duration: 400 })
  await drain()
  assert.strictEqual(uploads.length, 0, '不上传')
  assert.ok(toasts.includes('时长太短，已丢弃'), '提示已丢弃')
  assert.strictEqual(page.data.reciteMode, false, '退出复诵模式')

  // ---- 7. 复诵录音出错(没有麦克风权限): 状态复位; 之后录的语音评论仍按评论提交, 不会被当成复诵 ----
  page = await openPage([])
  page.toggleRecite()
  recorder.handlers.error({ errMsg: 'operateRecorder:fail auth deny' })
  assert.deepStrictEqual({ mode: page.data.reciteMode, flag: page._reciteMode, voice: page.data.voiceMode }, { mode: false, flag: false, voice: false }, '出错后三个状态都复位')
  assert.deepStrictEqual(modals, ['需要麦克风权限'], '引导去设置里开权限')

  page.enterVoice()
  assert.strictEqual(page.data.voiceMode, true, '接着录语音评论')
  recorder.handlers.stop({ tempFilePath: 'wxfile://tmp/voice-comment.mp3', duration: 3000 })
  await drain()
  assert.strictEqual(recitationPosts().length, 0, '没有提交到复诵接口')
  assert.deepStrictEqual(commentPosts().map((r) => r.data), [{ type: 'audio', audioFileId: 77001 }], '按语音评论提交')
  assert.ok(toasts.includes('已评论'), '提示已评论')

  // ---- 8. 【2026-11-25 修正】复诵列表的可播地址: 下载地址 + 下载令牌 ----
  //      原来是相对路径 "/api/file/download/…", 令牌的位置放的是整个应答对象(拼出来是 [object Object]) —— 一直播不出来。
  page = await openPage([], null, { recitationFeed: [
    { id: 1, userName: '李长青', audioFileId: 8802, durationSeconds: 58 },
    { id: 2, userName: '陈慧', audioFileId: 8803, durationSeconds: 62 }
  ] })
  await settle()
  assert.strictEqual(page.data.recitationCount, 2, '复诵条数')
  assert.deepStrictEqual(page.data.recitations.map((r) => r.url), [
    'https://api.test/api/file/download/8802?token=' + FAKE_DOWNLOAD_TOKEN,
    'https://api.test/api/file/download/8803?token=' + FAKE_DOWNLOAD_TOKEN
  ], '每条复诵都是可播地址(完整的下载地址 + 下载令牌)')
  assert.strictEqual(page.data.reciteText, '李长青 58s · 陈慧 62s —— 他人可直接诵读本段', '复诵条的小字: 前两位是谁、各多长')

  // ---- 9. 落点(认知广场的 ⋯ 菜单跳过来时可以指定): 滚到评论输入框 / 复诵条; 没指定就不滚 ----
  //      滚动靠页面里滚动容器的 scroll-into-view(页面数据里的 intoView), 不用 wx.pageScrollTo(导航契约禁用)。
  page = await openPage([], { focus: 'comment' })
  await settle()
  assert.strictEqual(page.data.intoView, 'comment-box', 'focus=comment: 滚到评论输入框')
  page = await openPage([], { focus: 'recite' })
  await settle()
  assert.strictEqual(page.data.intoView, 'recite-strip', 'focus=recite: 滚到复诵条')
  page = await openPage([])
  await settle()
  assert.strictEqual(page.data.intoView, '', '没指定落点: 不滚')
  page.focusComments()
  assert.strictEqual(page.data.intoView, 'comment-box', '点“评论”按钮: 滚到评论输入框')
  page.focusComments()
  assert.strictEqual(page.data.intoView, 'comment-box', '再点一次: 仍然滚到评论输入框(先清空再设)')
  assert.strictEqual(pageScrolls.length, 0, '页面脚本没有调用 wx.pageScrollTo(导航契约禁用它)')

  // ---- 10. 书页点击放大查看(原型 A4): 只把图片附件放进九宫格; 点第几张就从第几张开始看 ----
  page = await openPage([], null, { attachments: [
    { id: 1, fileId: 6001, fileType: 'image' },
    { id: 2, fileId: 6002, fileType: 'audio' },
    { id: 3, fileId: 6003, fileType: 'image' }
  ] })
  await settle()
  assert.deepStrictEqual(page.data.imageUrls.map((u) => u.split('?')[0]), ['https://api.test/api/file/download/6001', 'https://api.test/api/file/download/6003'], '九宫格里只有图片')
  assert.ok(page.data.imageUrls[0].endsWith('?token=' + FAKE_DOWNLOAD_TOKEN), '地址带下载令牌')
  // 九宫格里的书页小图(172×120rpx)走缩略图接口, 点开放大用的 imageUrls 仍是原图
  // (此前小图也取原图, FABUSHI-FEED-THUMBNAIL-DELTA-20261206)
  assert.deepStrictEqual(page.data.imageThumbs, [
    'https://api.test/api/file/download/6001?thumbnail=1&token=' + FAKE_DOWNLOAD_TOKEN,
    'https://api.test/api/file/download/6003?thumbnail=1&token=' + FAKE_DOWNLOAD_TOKEN
  ], '九宫格里的小图走缩略图接口, 顺序与书页一致')
  const wxml = require('node:fs').readFileSync(require('node:path').join(__dirname, '..', 'aigicrm-miniprogram', 'pages', 'fabushi', 'detail', 'index.wxml'), 'utf-8')
  assert.ok(wxml.includes('wx:for="{{imageThumbs}}" wx:key="*this" wx:for-index="imgIndex" class="attach-thumb" src="{{item}}"'), '九宫格画的是缩略图地址')
  page.previewImage({ currentTarget: { dataset: { index: 1 } } })
  assert.deepStrictEqual(previews.map((p) => p.current), [page.data.imageUrls[1]], '点第二张: 从第二张开始看(原图)')
  assert.deepStrictEqual(previews[0].urls, page.data.imageUrls, '左右翻的是全部书页原图')

  // ---- 11. 评论行: 头像首字与类型名(重点描述 / 语音诵读); 文字评论不带类型 ----
  page = await openPage([
    comment(1, { userName: '陈慧', userId: 3, type: 'highlight' }),
    comment(2, { userName: '李长青', userId: 4, type: 'audio', audioFileId: 8801 }),
    comment(3, { userName: '王晓兰', userId: 5 })
  ])
  await settle()
  assert.deepStrictEqual(
    page.data.comments.map((c) => [c.avatarText, c.typeLabel, c.typeClass]),
    [['陈', '重点描述', 'cyan'], ['李', '语音诵读', 'songdu'], ['王', '', '']], '头像首字与类型名')

  // ---- 12. 标题与来源条按类型: 再读一本 → “再读作品”; 没有类型 → “作品详情” ----
  //      (时间用往年的日期: 不管哪天跑, 结果都一样)
  page = await openPage([])
  assert.deepStrictEqual({ titles, label: page.data.typeLabel }, { titles: ['作品详情'], label: '内容' }, '没有类型: 通用标题')
  page = await openPage([], null, { post: { id: 501, userId: 7, scopeType: 'zaidu', title: '上善若水', content: '抄了三遍', bookTitle: '道德经', sectionTitle: '第八章', createdAt: '2025-01-01T07:50:00', isNew: true } })
  assert.deepStrictEqual(
    { titles, label: page.data.typeLabel, time: page.data.timeText, isNew: page.data.isNew },
    { titles: ['再读作品'], label: '再读一本', time: '2025-01-01', isNew: true }, '再读一本: 标题、类型名、时间、NEW')

  // ---- 13. 【FABUSHI-DELTA-20261128 R5】【C19】复诵移除: 三种人 —— 本人、内容管理员、都没有的 ----
  //      本人只有自己的行带入口; 内容管理员每一行都带(删别人的时候确认框换一句); 都没有的看不到入口、点了也不发请求
  const recitations = () => [
    { id: 12, userId: 7, userName: '我', durationSeconds: 30, audioFileId: 77001 },
    { id: 13, userId: 8, userName: '同事甲', durationSeconds: 122, audioFileId: 77002 },
  ]
  page = await openPage([], null, { user: ME, recitationFeed: recitations() })
  await settle()
  assert.strictEqual(page.data.canManage, false, '本人(普通同事): 没有内容管理权限')
  assert.deepStrictEqual(page.data.recitations.map((r) => r.canRemove), [true, false], '本人: 只有自己的复诵行带移除入口')
  assert.deepStrictEqual(page.data.recitations.map((r) => r.voiceKey), ['rec-12', 'rec-13'], '每一条是语音条: 是哪一段')
  assert.deepStrictEqual(page.data.recitations.map((r) => r.durText), ['0:30', '2:02'], '时长写成「分:秒」')
  assert.deepStrictEqual(page.data.recitations.map((r) => r.voiceName), ['我 · 我的复诵', '同事甲'], '自己那一条的名字后面带「· 我的复诵」')
  page.onRemoveRecitation(tapRemove(13))
  assert.deepStrictEqual(modals, [], '别人的复诵: 不弹确认、不发请求')
  page.onRemoveRecitation(tapRemove(12))
  assert.deepStrictEqual(modals, ['移除复诵'], '自己的复诵: 先弹确认')
  assert.deepStrictEqual(
    { content: lastModal().content, confirmText: lastModal().confirmText },
    { content: '移除后这段复诵录音将进入文件回收站，确定移除？', confirmText: '移除' }, '确认框写的是「移除」')
  assert.strictEqual(deletesOf('/recitations/12').length, 0, '未确认前不发 DELETE')
  modalConfirm({ confirm: true })
  await settle()
  assert.strictEqual(deletesOf('/recitations/12').length, 1, '确认后 DELETE /recitations/12')
  assert.ok(toasts.includes('已移除'), '提示成功')
  const recitationGets = requests.filter((r) => r.method === 'GET' && /\/recitations$/.test(r.url)).length
  assert.ok(recitationGets >= 2, '删除后重拉复诵列表')
  page.onRemoveRecitation(tapRemove(12))
  modalConfirm({ confirm: false })
  await drain()
  assert.strictEqual(deletesOf('/recitations/12').length, 1, '取消: 不发 DELETE')

  page = await openPage([], null, { user: MANAGER, recitationFeed: recitations() })
  await settle()
  assert.strictEqual(page.data.canManage, true, '内容管理员(不是 admin 角色): 有内容管理权限')
  assert.deepStrictEqual(page.data.recitations.map((r) => r.canRemove), [true, true], '内容管理员: 每一行都带移除入口(包括别人的)')
  assert.deepStrictEqual(page.data.recitations.map((r) => r.voiceName), ['我', '同事甲'], '都不是他自己的: 名字后面不带「我的复诵」')
  page.onRemoveRecitation(tapRemove(13))
  assert.deepStrictEqual(modals, ['移除复诵'], '内容管理员删别人的复诵: 先弹确认')
  assert.deepStrictEqual(
    { content: lastModal().content, confirmText: lastModal().confirmText },
    { content: '这是别人的复诵，删除后录音进入你的文件回收站', confirmText: '删除' }, '确认框换一句: 录音进的是删除人自己的回收站, 按钮写「删除」')
  modalConfirm({ confirm: true })
  await settle()
  assert.strictEqual(deletesOf('/recitations/13').length, 1, '确认后 DELETE /recitations/13')
  assert.ok(toasts.includes('已移除'), '提示成功')

  page = await openPage([], null, { user: OTHER, recitationFeed: recitations() })
  await settle()
  assert.deepStrictEqual(page.data.recitations.map((r) => r.canRemove), [false, false], '既不是本人、也没有内容管理权限: 没有入口')
  page.onRemoveRecitation(tapRemove(12))
  page.onRemoveRecitation(tapRemove(13))
  assert.deepStrictEqual(modals, [], '点了也不弹确认')
  assert.strictEqual(requests.filter((r) => r.method === 'DELETE').length, 0, '不发请求')

  // ---- 14. 【C19】删评论: 三种人 ----
  //      本人只有自己写的评论带「删除」; 内容管理员每条都带; 都没有的看不到入口、点了也不发请求
  const othersComments = () => [
    comment(21, { userId: 7, content: '我自己写的' }),
    comment(22, { userId: 8, content: '同事写的' }),
    comment(23, { userId: 8, type: 'audio', audioFileId: 8801, content: '' })
  ]
  page = await openPage(othersComments(), null, { user: ME })
  await settle()
  assert.deepStrictEqual(page.data.comments.map((c) => c.canRemove), [true, false, false], '本人: 只有自己写的评论带「删除」')
  assert.deepStrictEqual(page.data.comments.map((c) => c.voiceKey), ['cmt-21', 'cmt-22', 'cmt-23'], '每条评论是哪一段(语音评论的语音条用)')
  page.onRemoveComment(tapRemove(22))
  assert.deepStrictEqual(modals, [], '别人的评论: 不弹确认、不发请求')
  page.onRemoveComment(tapRemove(21))
  assert.deepStrictEqual(modals, ['删除评论'], '自己的评论: 先弹确认')
  assert.deepStrictEqual(
    { content: lastModal().content, confirmText: lastModal().confirmText },
    { content: '删除后这条评论不能找回（语音评论的录音进入你的文件回收站）。确定删除？', confirmText: '删除' }, '确认框的正文和按钮')
  assert.strictEqual(deletesOf('/comments/21').length, 0, '未确认前不发 DELETE')
  modalConfirm({ confirm: true })
  await settle()
  assert.strictEqual(deletesOf('/comments/21').length, 1, '确认后 DELETE /comments/21')
  assert.strictEqual(requests.find((r) => r.method === 'DELETE' && /\/comments\/21$/.test(r.url)).url.slice(0, -'/comments/21'.length), 'https://api.test/api/fabushi/posts/501', '地址是这条内容的评论')
  assert.ok(toasts.includes('已删除'), '提示成功')
  const commentGets = () => requests.filter((r) => r.method === 'GET' && /\/comments$/.test(r.url)).length
  assert.strictEqual(commentGets(), 2, '删除后重拉评论(标题上的评论数跟着变)')
  page.onRemoveComment(tapRemove(21))
  modalConfirm({ confirm: false })
  await drain()
  assert.strictEqual(deletesOf('/comments/21').length, 1, '取消: 不发 DELETE')

  page = await openPage(othersComments(), null, { user: MANAGER })
  await settle()
  assert.deepStrictEqual(page.data.comments.map((c) => c.canRemove), [true, true, true], '内容管理员: 每条评论都带「删除」')
  page.onRemoveComment(tapRemove(23))
  assert.deepStrictEqual(modals, ['删除评论'], '内容管理员删别人的语音评论: 先弹确认')
  assert.strictEqual(lastModal().content, '删除后这条评论不能找回（语音评论的录音进入你的文件回收站）。确定删除？', '确认框的正文')
  modalConfirm({ confirm: true })
  await settle()
  assert.strictEqual(deletesOf('/comments/23').length, 1, '确认后 DELETE /comments/23')

  page = await openPage(othersComments(), null, { user: OTHER })
  await settle()
  assert.deepStrictEqual(page.data.comments.map((c) => c.canRemove), [false, false, false], '既不是本人、也没有内容管理权限: 没有「删除」')
  page.onRemoveComment(tapRemove(21))
  page.onRemoveComment(tapRemove(22))
  assert.deepStrictEqual(modals, [], '点了也不弹确认')
  assert.strictEqual(requests.filter((r) => r.method === 'DELETE').length, 0, '不发请求')

  // ---- 15. 【C19】语音条: 正文附件、复诵、语音评论三处; 点圆钮放的就是这一行的地址; 同一个时间只放一段; 进度; 先停一下 / 接着放 ----
  page = await openPage(
    [comment(31, { userId: 8, type: 'audio', audioFileId: 8801 })], null, {
      user: ME,
      recitationFeed: [{ id: 41, userId: 8, userName: '同事甲', durationSeconds: 58, audioFileId: 8802 }],
      attachments: [{ id: 2, fileId: 6002, fileType: 'audio', durationSeconds: 75 }, { id: 3, fileId: 6003, fileType: 'video' }]
    })
  await settle()
  assert.deepStrictEqual(
    page.data.attachments.map((a) => [a.voiceKey, a.durText]),
    [['att-2', '1:15'], ['att-3', '']], '语音附件那一行: 是哪一段、时长(视频附件没有)')
  const rowUrl = (list, key) => list.find((x) => x.voiceKey === key).url
  const recUrl = rowUrl(page.data.recitations, 'rec-41')
  // 语音评论的可播地址在 audioUrl 上(文字评论没有)
  const cmtUrl = page.data.comments.find((x) => x.voiceKey === 'cmt-31').audioUrl
  const attUrl = rowUrl(page.data.attachments, 'att-2')
  assert.deepStrictEqual({ rec: recUrl.split('?')[0], cmt: cmtUrl.split('?')[0], att: attUrl.split('?')[0] }, {
    rec: 'https://api.test/api/file/download/8802', cmt: 'https://api.test/api/file/download/8801', att: 'https://api.test/api/file/download/6002'
  }, '三处的地址: 各是各的录音')
  assert.deepStrictEqual({ key: page.data.voiceKey, fill: page.data.voiceFill, made: audios.length }, { key: '', fill: '0%', made: 0 }, '还没点: 没有在放的, 没建播放器')

  page.onToggleVoice(tapVoice('rec-41', recUrl))
  assert.deepStrictEqual(audios.map((a) => a.src), [recUrl], '点复诵那一行: 播放器收到的就是这一行的地址')
  assert.deepStrictEqual({ key: page.data.voiceKey, fill: page.data.voiceFill }, { key: 'rec-41', fill: '0%' }, '页面记下: 在放的是这一段')
  audios[0].currentTime = 15
  audios[0].duration = 60
  audios[0].fireTime()
  assert.strictEqual(page.data.voiceFill, '25%', '进度: 15 秒 / 共 60 秒')
  audios[0].currentTime = 90
  audios[0].fireTime()
  assert.strictEqual(page.data.voiceFill, '100%', '进度不会超过 100%')

  page.onToggleVoice(tapVoice('cmt-31', cmtUrl))
  assert.deepStrictEqual({ stops: audios[0].stops, destroys: audios[0].destroys }, { stops: 1, destroys: 1 }, '点另一段: 前一段被停掉、销毁')
  assert.deepStrictEqual(audios.map((a) => a.src), [recUrl, cmtUrl], '放的是另一段的地址')
  assert.deepStrictEqual({ key: page.data.voiceKey, fill: page.data.voiceFill }, { key: 'cmt-31', fill: '0%' }, '在放的换成另一段, 进度从头')

  page.onToggleVoice(tapVoice('cmt-31', cmtUrl))
  assert.deepStrictEqual({ pauses: audios[1].pauses, stops: audios[1].stops, destroys: audios[1].destroys }, { pauses: 1, stops: 0, destroys: 0 }, '正在放的这一段再点一下: 先停一下(不销毁)')
  assert.deepStrictEqual({ key: page.data.voiceKey, fill: page.data.voiceFill }, { key: '', fill: '0%' }, '页面: 现在没有在放的了')
  page.onToggleVoice(tapVoice('cmt-31', cmtUrl))
  assert.deepStrictEqual({ plays: audios[1].plays, made: audios.length, key: page.data.voiceKey }, { plays: 2, made: 2, key: 'cmt-31' }, '再点一下: 接着放(同一个播放器)')

  audios[1].fireEnded()
  assert.deepStrictEqual({ key: page.data.voiceKey, destroys: audios[1].destroys }, { key: '', destroys: 1 }, '放完: 回到没在放')

  page.onToggleVoice(tapVoice('att-2', attUrl))
  assert.strictEqual(page.data.voiceKey, 'att-2', '点语音附件那一行: 在放的是它')
  audios[2].fireError()
  assert.strictEqual(page.data.voiceKey, '', '放不出来(地址失效、网络断了): 回到没在放')
  audios[2].fireEnded()
  assert.strictEqual(page.data.voiceKey, '', '放完的回调再来一次: 不变')

  // 删掉的正是正在放的那一段: 录音跟着停
  page.onToggleVoice(tapVoice('rec-41', recUrl))
  const playing = audios[audios.length - 1]
  page.onRemoveRecitation(tapRemove(41))   // 本人: 别人的复诵, 不弹确认
  assert.deepStrictEqual(modals, [], '没有入口的: 不弹确认, 录音不受影响')
  assert.deepStrictEqual({ stops: playing.stops, key: page.data.voiceKey }, { stops: 0, key: 'rec-41' }, '还在放')
  page.onUnload()
  assert.deepStrictEqual({ stops: playing.stops, destroys: playing.destroys }, { stops: 1, destroys: 1 }, '页面关掉: 正在放的那一段停掉、销毁')
  assert.strictEqual(page.data.voiceKey, '', '页面: 没有在放的了')

  page = await openPage([], null, { user: ME, recitationFeed: [{ id: 42, userId: 7, userName: '我', durationSeconds: 20, audioFileId: 77003 }] })
  await settle()
  const mineUrl = page.data.recitations[0].url
  page.onToggleVoice(tapVoice('rec-42', mineUrl))
  const mineAudio = audios[0]
  page.onRemoveRecitation(tapRemove(42))
  modalConfirm({ confirm: true })
  await settle()
  assert.deepStrictEqual({ stops: mineAudio.stops, destroys: mineAudio.destroys, key: page.data.voiceKey }, { stops: 1, destroys: 1, key: '' }, '删掉的正是正在放的那一条: 录音停掉、销毁')
  page.onUnload()

  // ---- 16. 【C19】模板和样式(源码钉): 三处用的是同一个语音条模板, 原来的系统播放器都换掉了; 「删除」只在有权限的行上 ----
  const wxmlNow = require('node:fs').readFileSync(require('node:path').join(__dirname, '..', 'aigicrm-miniprogram', 'pages', 'fabushi', 'detail', 'index.wxml'), 'utf-8')
  assert.ok(wxmlNow.includes('<template name="voice-bar">'), '有一个语音条模板')
  // 【片 9 · C21 · 你 12-13 定的】整条胶囊都能点: 点的事件绑在胶囊自己上(原来只绑在圆钮外面那一小块上)
  assert.ok(wxmlNow.includes(`<view class="voice-bar {{playing ? 'playing' : ''}}" aria-role="button" aria-label="{{playing ? '暂停' : '播放'}}" catchtap="onToggleVoice" data-key="{{voiceKey}}" data-src="{{src}}">`), '整条胶囊都能点: 点的事件绑在胶囊自己上, 带着是哪一段、地址; 读屏的只听到一个「播放 / 暂停」')
  assert.strictEqual((wxmlNow.match(/catchtap="onToggleVoice"/g) || []).length, 1, '模板里只有胶囊自己绑了点的事件 —— 圆钮上不再叠一层')
  assert.ok(!wxmlNow.includes('voice-hit'), '圆钮外面那一层「专门用来点的」已经不要了')
  assert.ok(wxmlNow.includes('<view class="voice-lead" aria-hidden="true">'), '圆钮那一块只是样子, 不单独报给读屏的')
  assert.ok(!/<audio[\s>]/.test(wxmlNow), '原来的系统播放器(<audio>)一处都不剩')
  assert.strictEqual((wxmlNow.match(/is="voice-bar"/g) || []).length, 3, '模板用在三处: 正文附件、复诵、语音评论')
  assert.ok(wxmlNow.includes(`is="voice-bar" data="{{ src: item.url, name: item.fileName || '语音附件', dur: item.durText, voiceKey: item.voiceKey,`), '正文附件那一处: 地址、名字、时长、是哪一段')
  assert.ok(wxmlNow.includes(`is="voice-bar" data="{{ src: item.url, name: item.voiceName, dur: item.durText, voiceKey: item.voiceKey,`), '复诵那一处')
  assert.ok(wxmlNow.includes(`is="voice-bar" data="{{ src: item.audioUrl, name: '语音评论', dur: '', voiceKey: item.voiceKey,`), '语音评论那一处')
  assert.ok(wxmlNow.includes(`playing: voiceKey === item.voiceKey, fill: voiceKey === item.voiceKey ? voiceFill : '0%'`), '在放的是哪一段、放到哪儿了, 三处读的是同一份页面数据')
  assert.ok(wxmlNow.includes(`wx:if="{{item.canRemove}}" class="recite-remove" catchtap="onRemoveRecitation" data-id="{{item.id}}"`), '复诵的「移除」: 只在带入口的行上')
  assert.strictEqual((wxmlNow.match(/catchtap="onRemoveComment" data-id="\{\{item\.id\}\}"[^>]*>删除/g) || []).length, 2, '评论的「删除」有两处入口: 文字评论在名字那一行, 语音评论在语音条旁边')
  assert.strictEqual((wxmlNow.match(/class="recite-remove comment-remove" catchtap="onRemoveComment"/g) || []).length, 2, '两处都带着 canRemove 这个条件')
  // 「移除 / 删除」三处（复诵 1 处、文字评论 1 处、语音评论 1 处）都必须带着 item.canRemove 这个条件：少一处，没权限的人就看得见入口
  assert.strictEqual((wxmlNow.match(/<text wx:if="\{\{item\.canRemove/g) || []).length, 3, '三处「移除 / 删除」都带着 canRemove 这个条件')
  const wxssNow = require('node:fs').readFileSync(require('node:path').join(__dirname, '..', 'aigicrm-miniprogram', 'pages', 'fabushi', 'detail', 'index.wxss'), 'utf-8')
  ;['attach-audio', 'recite-audio', 'comment-audio'].forEach((old) => {
    assert.ok(!wxssNow.includes('.' + old), '原来的播放器样式 .' + old + ' 已经拿掉')
  })
  assert.ok(wxssNow.includes('.fb-page .voice-bar { position: relative; display: flex;'), '语音条的样式在, 限定在 .fb-page 之下')
  assert.ok(wxssNow.includes('.fb-page .voice-lead { position: relative; display: flex; flex-shrink: 0; align-items: center; justify-content: center; width: 76rpx; height: 76rpx; }'), '圆钮还是在一块 76rpx 见方的格子里居中(样子不变); 能点的是整条胶囊')
  assert.ok(!wxssNow.includes('.voice-hit'), '「专门用来点的那一层」的样式也拿掉了')
  assert.ok(wxssNow.includes('margin: -16rpx 0 0; padding: 16rpx 0 16rpx 12rpx;'), '「移除 / 删除」可点的范围上下各多 16rpx, 版式不变')
}

run().then(() => {
  console.log('PASS: test-miniprogram-fabushi-detail')
}, (err) => {
  console.error(err)
  process.exit(1)
})
