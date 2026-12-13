#!/usr/bin/env node
// 法布施小程序 · 视图字段整理(utils/fabushi-view-model.js)·单元测试(2026-11-25, 先红后绿)
// 缘起: 用户裁决“小程序法布施界面按原型 v7 重做外观”。原型上的文字(“今日 2/3”“今天 08:02 已诵…”
//   “第 8/81 章”“今天 09:30”)都要从接口数据算出来。这些换算集中放在一个纯函数模块里, 这里逐条钉住。
// 抓不到: WXML 有没有把这些字段画到正确的位置(由模拟器逐屏截图与原型并排来核对)。
const assert = require('node:assert/strict')

const vm = require('../aigicrm-miniprogram/utils/fabushi-view-model')

// 固定的“现在”: 2026-11-25 10:00(上海时间)。接口给的是不带时区的本地时间字符串。
const NOW = new Date(2026, 10, 25, 10, 0, 0)
let passed = 0
function check(name, fn) {
  fn()
  passed++
  console.log('  ok  ' + name)
}

console.log('封面文字')
check('去掉书名号, 最多 4 个字', () => {
  assert.equal(vm.coverText('《了凡四训》'), '了凡四训')
  assert.equal(vm.coverText('道德经陈鼓应注'), '道德经陈')
  assert.equal(vm.coverText('论'), '论')
})
check('没有书名时给“书”, 不是空白', () => {
  assert.equal(vm.coverText(null), '书')
  assert.equal(vm.coverText(''), '书')
  assert.equal(vm.coverText('《》'), '书')
})
check('封面颜色按编号稳定, 且都在规定的几种里', () => {
  const tones = ['navy', 'cyan', 'amber', 'teal', 'violet', 'gray']
  for (let id = 0; id < 50; id++) assert.ok(tones.includes(vm.coverTone(id)), `coverTone(${id})`)
  assert.equal(vm.coverTone(12), vm.coverTone(12))
  assert.equal(vm.coverTone(undefined), vm.coverTone(0))
  assert.ok(new Set([0, 1, 2, 3, 4, 5].map(vm.coverTone)).size >= 4, '前 6 个编号应当用到 4 种以上颜色')
})

console.log('时间')
check('今天 / 昨天 / 今年更早 / 往年', () => {
  assert.equal(vm.timeText('2026-11-25T09:30:00', NOW), '今天 09:30')
  assert.equal(vm.timeText('2026-11-24T18:40:00', NOW), '昨天 18:40')
  assert.equal(vm.timeText('2026-11-20 07:50:00', NOW), '11-20 07:50')
  assert.equal(vm.timeText('2025-12-31T23:00:00', NOW), '2025-12-31')
})
check('空值给空串; 认不出的格式原样返回', () => {
  assert.equal(vm.timeText('', NOW), '')
  assert.equal(vm.timeText(null, NOW), '')
  assert.equal(vm.timeText('前天', NOW), '前天')
})

console.log('阅读进度')
check('有总页数: 第 x/y 页 · 百分比', () => {
  assert.equal(vm.progressText({ lastPage: 15, totalPages: 300 }), '第 15/300 页 · 5%')
})
check('没有总页数: 读到第 x 页; 只有百分比: 已读 x%', () => {
  assert.equal(vm.progressText({ lastPage: 15 }), '读到第 15 页')
  assert.equal(vm.progressText({ progressPct: 52 }), '已读 52%')
  assert.equal(vm.progressText({}), '暂无进度')
})

console.log('觉醒三板块(原型 A1)')
check('一件都没做: 0/3, 主卡按钮是“去诵读”', () => {
  const view = vm.awakeningView({}, {}, null)
  assert.equal(view.doneToday, 0)
  assert.equal(view.nextScope, 'songdu')
  assert.equal(view.nextLabel, '去诵读')
  assert.equal(view.songduDone, false)
  assert.equal(view.suishiDone, false)
  assert.equal(view.zaiduDone, false)
  assert.equal(view.songduSub, '每天朗读背诵一小段经典')
  assert.equal(view.suishiSub, '随手传点儿东西 · 一句话/一页书/一张照片')
  assert.equal(view.zaiduSub, '挑一本书，按章节精读')
})
check('三件都做了: 3/3, 没有下一步按钮; 诵读写条数和连续天数', () => {
  const view = vm.awakeningView({ todayRecitations: 2, todayGifts: 1, todayPosts: 4 }, { myStreakDays: 4 }, null)
  assert.equal(view.doneToday, 3)
  assert.equal(view.nextScope, '')
  assert.equal(view.nextLabel, '')
  assert.equal(view.songduSub, '今天已诵 2 条 · 连续 4 天')
  assert.equal(view.suishiSub, '今天已施 1 条')
  assert.equal(view.zaiduDone, true)
})
check('只做了随施: 下一步仍是先诵读(顺序: 诵读 → 随施 → 再读)', () => {
  const view = vm.awakeningView({ todayRecitations: 0, todayGifts: 1, todayPosts: 1 }, {}, null)
  assert.equal(view.doneToday, 1)
  assert.equal(view.nextScope, 'songdu')
  assert.equal(view.nextLabel, '去诵读')
})
check('诵读、随施做了, 再读没做: 下一步是“去精读”', () => {
  const view = vm.awakeningView({ todayRecitations: 1, todayGifts: 1, todayPosts: 2 }, {}, { title: '了凡四训', lastPage: 15 })
  assert.equal(view.nextScope, 'zaidu')
  assert.equal(view.nextLabel, '去精读')
  assert.equal(view.zaiduSub, '《了凡四训》 · 读到第 15 页')
})
check('在读的书带书名号: 不重复套', () => {
  const view = vm.awakeningView({ todayRecitations: 1, todayGifts: 1, todayPosts: 2 }, {}, { title: '《了凡四训》', lastPage: 15, totalPages: 100 })
  assert.equal(view.zaiduSub, '《了凡四训》 · 第 15/100 页 · 15%')
})
check('今日总数小于诵读加随施(数据不一致)时, 再读按 0 算, 不出负数', () => {
  const view = vm.awakeningView({ todayRecitations: 3, todayGifts: 2, todayPosts: 1 }, {}, null)
  assert.equal(view.zaiduDone, false)
  assert.equal(view.doneToday, 2)
})
check('连续天数不足 2 天不写', () => {
  assert.equal(vm.awakeningView({ todayRecitations: 1 }, { myStreakDays: 1 }, null).songduSub, '今天已诵 1 条')
})

console.log('提醒卡')
check('开着: 频率 + 时间', () => {
  assert.deepEqual(vm.reminderView({ reminderEnabled: 1, freqCode: 'weekday', remindTime: '20:30' }), { on: true, text: '工作日 20:30' })
  assert.deepEqual(vm.reminderView({ reminderEnabled: 1, freqCode: 'weekend', remindTime: '09:00' }), { on: true, text: '休息日 09:00' })
})
check('关着, 或没有设置: 显示默认的每天 20:00', () => {
  assert.deepEqual(vm.reminderView({ reminderEnabled: 0 }), { on: false, text: '每天 20:00' })
  assert.deepEqual(vm.reminderView(null), { on: false, text: '每天 20:00' })
})

console.log('统计四格(原型 C5)')
check('三类的条数与被复诵次数 = 成员榜逐行相加; 没有数据时都是 0', () => {
  const monthly = { ranking: [
    { songduCount: 4, suishiCount: 2, zaiduCount: 0, recitationsReceived: 3 },
    { songduCount: 1, suishiCount: 1, zaiduCount: 1, recitationsReceived: 0 },
    { songduCount: '2', suishiCount: null, zaiduCount: undefined }
  ] }
  assert.deepEqual(vm.teamTotals(monthly), { songdu: 7, suishi: 3, zaidu: 1, recitations: 3 })
  assert.deepEqual(vm.teamTotals({}), { songdu: 0, suishi: 0, zaidu: 0, recitations: 0 })
  assert.deepEqual(vm.teamTotals(null), { songdu: 0, suishi: 0, zaidu: 0, recitations: 0 })
})
check('环比角标: 正数 ↑、负数 ↓; 没有数或正好是 0 不显示', () => {
  assert.equal(vm.trendBadge(12), '↑ 12%')
  assert.equal(vm.trendBadge(-5), '↓ 5%')
  assert.equal(vm.trendBadge(8.5), '↑ 8.5%')
  assert.equal(vm.trendBadge(0), '')
  assert.equal(vm.trendBadge(null), '')
  assert.equal(vm.trendBadge(undefined), '')
  assert.equal(vm.trendBadge('abc'), '')
})

console.log('作品详情页用到的两处文字')
check('复诵条的小字: 前两位是谁、各多长; 超过两位写“等 N 人”; 没有时说明可以直接诵读', () => {
  assert.equal(vm.reciteText([{ userName: '李长青', durationSeconds: 58 }, { userName: '陈慧', durationSeconds: 62 }, { userName: '王晓兰' }]),
    '李长青 58s · 陈慧 62s 等 3 人 —— 他人可直接诵读本段')
  assert.equal(vm.reciteText([{ userName: '陈慧' }]), '陈慧 —— 他人可直接诵读本段')
  assert.equal(vm.reciteText([]), '还没有人复诵 · 他人可以直接诵读本段')
  assert.equal(vm.reciteText(null), '还没有人复诵 · 他人可以直接诵读本段')
})
check('详情页标题按类型: 诵读作品 / 随施作品 / 再读作品', () => {
  assert.equal(vm.WORK_TITLE.songdu, '诵读作品')
  assert.equal(vm.WORK_TITLE.suishi, '随施作品')
  assert.equal(vm.WORK_TITLE.zaidu, '再读作品')
})

console.log('下载令牌与发布成功页')
check('下载令牌: 接口可能给 {token} / {data:{token}} / 字符串, 统一取成字符串; 没有就给空', () => {
  assert.equal(vm.downloadTokenOf({ token: 'a' }), 'a')
  assert.equal(vm.downloadTokenOf({ data: { token: 'b' } }), 'b')
  assert.equal(vm.downloadTokenOf('c'), 'c')
  assert.equal(vm.downloadTokenOf(null), '')
  assert.equal(vm.downloadTokenOf({}), '')
})
check('发布成功页: 标题按类型; 说明里写书名(不重复套书名号)、章节、语音段数、图片张数', () => {
  assert.deepEqual(vm.publishSuccessView('songdu', { bookTitle: '《论语》', sectionTitle: '学而第一', audioCount: 2 }),
    { title: '每日诵读已发布', summary: '《论语》学而第一，语音 2 段，已存入我的觉醒，书友在认知广场可以复诵你的声音。' })
  assert.deepEqual(vm.publishSuccessView('suishi', { imageCount: 3 }), { title: '每日随施已发布', summary: '图片 3 张，已存入我的觉醒，书友在认知广场可以给它点木鱼。' })
  assert.deepEqual(vm.publishSuccessView('zaidu', {}), { title: '再读一本已发布', summary: '已存入我的觉醒，书友在认知广场可以给它点木鱼。' })
  assert.deepEqual(vm.publishSuccessView('other', {}), { title: '内容已发布', summary: '已存入我的觉醒，书友在认知广场可以给它点木鱼。' }, '认不出的类型叫“内容”')
})

console.log('阅读记录页(原型 C3)')
const NOV25 = new Date(2026, 10, 25, 10, 0, 0)   // 2026-11-25 周三
// 【FABUSHI-DELTA-20261212 R7b】今天那一行右边的小字: 三项都做了写「每日精进」, 一项没做写「三省吾身」, 做了一两项照旧写「还差X」(D11)
const todayRight = (awake) => vm.recordsView('2026-11', {}, {}, awake, NOV25).timeline[0].right
check('今天那一行右边的小字: 三项都做了是「每日精进」; 一项没做是「三省吾身」; 做了一两项还是「还差X」', () => {
  assert.equal(todayRight({ todayRecitations: 1, todayGifts: 1, todayPosts: 3 }), '每日精进', '诵读、随施、再读各做了')
  assert.equal(todayRight({ todayRecitations: 2, todayGifts: 1, todayPosts: 5 }), '每日精进', '同一类做几条都算做了')
  assert.equal(todayRight({ todayRecitations: 0, todayGifts: 0, todayPosts: 0 }), '三省吾身', '一项也没做')
  assert.equal(todayRight({}), '三省吾身', '接口什么都没给: 按一项没做')
  assert.equal(todayRight(null), '三省吾身', '接口没回来: 按一项没做')
  assert.equal(todayRight({ todayRecitations: 1, todayGifts: 0, todayPosts: 1 }), '还差随施', '只做了诵读: 差的两项里先做随施')
  assert.equal(todayRight({ todayRecitations: 0, todayGifts: 0, todayPosts: 1 }), '还差诵读', '只做了再读')
  assert.equal(todayRight({ todayRecitations: 1, todayGifts: 1, todayPosts: 2 }), '还差精读', '做了两项')
  assert.equal(todayRight({ todayRecitations: 0, todayGifts: 1, todayPosts: 1 }), '还差诵读', '只做了随施')
  // 纯函数本身: 三种文字各走各的分支, 「连续 N 天」不归它管(在别处算)
  assert.equal(vm.todayProgressText({ doneToday: 3, nextLabel: '' }), '每日精进')
  assert.equal(vm.todayProgressText({ doneToday: 0, nextLabel: '去诵读' }), '三省吾身')
  assert.equal(vm.todayProgressText({ doneToday: 1, nextLabel: '去随施' }), '还差随施')
  assert.equal(vm.todayProgressText({ doneToday: 2, nextLabel: '去精读' }), '还差精读')
  assert.equal(vm.todayProgressText(null), '三省吾身', '没给进度: 按一项没做')
})
check('月份键: 前后挪月跨年也对', () => {
  assert.equal(vm.monthKey(new Date(2026, 0, 5)), '2026-01')
  assert.equal(vm.shiftMonth('2026-11', -1), '2026-10')
  assert.equal(vm.shiftMonth('2026-01', -1), '2025-12')
  assert.equal(vm.shiftMonth('2026-12', 1), '2027-01')
  assert.equal(vm.shiftMonth('不是月份', 1), vm.monthKey(), '认不出的月份回到当月')
})
check('打卡日历(当月): 周一起始、前后用邻月日期补位、今天 / 打卡 / 还没到的日子各有状态; 标题写已读几天; 还没到的日子即使接口里有记录也不算', () => {
  // 28 日还没到(今天 25 日), 接口里却有这一天的记录: 不能算进打卡
  const records = { month: '2026-11', days: [[2, 1], [3, 2], [4, 1], [6, 3], [7, 1], [9, 2], [10, 1], [11, 2], [24, 3], [28, 5], [31, 1]].map(([d, c]) => ({ date: `2026-11-${String(d).padStart(2, '0')}`, count: c })) }
  const view = vm.recordsView('2026-11', records, { myStreakDays: 4, myReadDays: 26, monthSongdu: 12, monthSuishi: 14 }, { todayRecitations: 1, todayGifts: 0, todayPosts: 2 }, NOV25)
  assert.deepEqual([view.monthKey, view.monthLabel, view.doneLabel, view.canNext], ['2026-11', '2026年11月', '已读 9/25 天', false])
  assert.equal(view.cells.length % 7, 0, '整周')
  assert.deepEqual(view.cells.slice(0, 6).map((c) => [c.day, c.state]), [[26, 'out'], [27, 'out'], [28, 'out'], [29, 'out'], [30, 'out'], [31, 'out']], '2026-11-01 是周日: 前面补 6 天十月')
  assert.deepEqual(view.cells.slice(6, 12).map((c) => [c.day, c.state]), [[1, ''], [2, 'done'], [3, 'done'], [4, 'done'], [5, ''], [6, 'done']])
  assert.deepEqual([view.cells[6 + 24], view.cells[6 + 25]], [{ key: 'c30', day: 25, state: 'today' }, { key: 'c31', day: 26, state: 'future' }], '25 日是今天; 26 日起还没到')
  assert.deepEqual(view.cells.slice(-6).map((c) => [c.day, c.state]), [[1, 'out'], [2, 'out'], [3, 'out'], [4, 'out'], [5, 'out'], [6, 'out']], '最后不满一周的用十二月补齐')
  assert.equal(new Set(view.cells.map((c) => c.key)).size, view.cells.length, '每一格的标识都不重复')
})
check('时间线与四格: 今天一行写三件套的进度和还差哪一件; 连续读了几天合成一行(写最后那天、一共几篇、连续几天; 今天 / 昨天 / 月-日)', () => {
  const records = { month: '2026-11', days: [[2, 1], [3, 2], [4, 1], [6, 3], [7, 1], [9, 2], [10, 1], [11, 2], [24, 3]].map(([d, c]) => ({ date: `2026-11-${String(d).padStart(2, '0')}`, count: c })) }
  // 条数(12 / 14)和天数(9 / 7)故意不一样: 四格里要的是天数（【FABUSHI-DELTA-20261212 C15 · D7】）
  const view = vm.recordsView('2026-11', records, { myStreakDays: 4, myReadDays: 26, monthSongdu: 12, monthSuishi: 14, monthSongduDays: 9, monthSuishiDays: 7 }, { todayRecitations: 1, todayGifts: 0, todayPosts: 2 }, NOV25)
  assert.deepEqual(view.timeline.map((row) => [row.left, row.right]), [
    ['今天已发布 · 诵读 1 · 随施 0 · 再读 1', '还差随施'],
    ['昨天 · 阅读 3 篇', '连续 1 天'],
    ['11-11 · 阅读 5 篇', '连续 3 天'],
    ['11-07 · 阅读 4 篇', '连续 2 天'],
    ['11-04 · 阅读 4 篇', '连续 3 天']
  ])
  assert.deepEqual(view.tiles.slice(0, 2), [
    { num: 4, unit: '天', label: '连续阅读' }, { num: 26, unit: '天', label: '累计打卡' }
  ])
  assert.deepEqual(view.tiles.slice(2), [
    { num: 9, unit: '天', label: '本月诵读' }, { num: 7, unit: '天', label: '本月随施' }
  ], '四格里「本月诵读 / 本月随施」是天数、单位「天」（不是条数）')
  assert.deepEqual(vm.recordsView('2026-11', records, { monthSongdu: 12, monthSuishi: 14 }, {}, NOV25).tiles.slice(2),
    [{ num: 0, unit: '天', label: '本月诵读' }, { num: 0, unit: '天', label: '本月随施' }], '接口没给天数的按 0(不拿条数顶)')
  const done = vm.recordsView('2026-11', records, {}, { todayRecitations: 1, todayGifts: 1, todayPosts: 3 }, NOV25)
  assert.equal(done.timeline[0].right, '每日精进')
  assert.equal(done.timeline[0].left, '今天已发布 · 诵读 1 · 随施 1 · 再读 1')
})
check('翻到别的月份: 没有今天这一行、不写还没到的日子、按整月算天数; 未来的月份不能再往后翻; 接口里别的月份的记录不算', () => {
  const records = { month: '2026-10', days: [{ date: '2026-10-03', count: 2 }, { date: '2026-10-04', count: 1 }, { date: '2026-11-02', count: 9 }] }
  const view = vm.recordsView('2026-10', records, {}, {}, NOV25)
  assert.deepEqual([view.monthLabel, view.doneLabel, view.canNext, view.readDays], ['2026年10月', '已读 2/31 天', true, 2])
  assert.deepEqual(view.cells.slice(0, 3).map((c) => c.day), [28, 29, 30], '2026-10-01 是周四: 前面补 3 天九月')
  assert.deepEqual(view.timeline.map((row) => [row.left, row.right]), [['10-04 · 阅读 3 篇', '连续 2 天']], '没有今天这一行; 3、4 两天连着, 合成一行')
  assert.equal(vm.recordsView('2026-12', {}, {}, {}, NOV25).canNext, false)
  assert.equal(vm.recordsView('', {}, {}, {}, NOV25).monthKey, '2026-11', '没给月份按当月')
  assert.deepEqual(vm.recordsView('2026-11', null, null, null, NOV25).timeline.map((row) => row.right), ['三省吾身'], '没有任何数据: 只有今天一行, 一项没做')
})

console.log('信息流条目')
check('时间、类型名、NEW 标记; 图片最多 3 张、小图走缩略图接口并带上下载令牌; 音频只计数', () => {
  const post = {
    id: 9, scopeType: 'suishi', title: null, content: '下班路上的晚霞', createdAt: '2026-11-25T09:30:00', isNew: true,
    attachments: [
      { id: 1, fileId: 101, fileType: 'image' },
      { id: 2, fileId: 102, fileType: 'image' },
      { id: 3, fileId: 103, fileType: 'image' },
      { id: 4, fileId: 104, fileType: 'image' },
      { id: 5, fileId: 105, fileType: 'audio' },
      { id: 6, fileId: 106, fileType: 'video' }
    ]
  }
  const view = vm.postView(post, 'tok en', NOW)
  assert.equal(view.typeLabel, '每日随施')
  assert.equal(view.timeText, '今天 09:30')
  assert.equal(view.isNew, true)
  assert.deepEqual(view.pics.map((pic) => pic.fileId), [101, 102, 103])
  // 小方块(52–66 像素)取缩略图, 不取原图: 此前取原图, 一页帖子就是好几 MB(FABUSHI-FEED-THUMBNAIL-DELTA-20261206)
  assert.equal(view.pics[0].url, '/api/file/download/101?thumbnail=1&token=tok%20en', '小图地址 = 缩略图接口 + 下载令牌')
  assert.equal(view.hasAudio, true)
  assert.equal(view.audioCount, 1)
  assert.equal(view.picCount, 4)
})
check('下载地址: 取小图时带 thumbnail=1; 令牌可缺; base 可缺; 不取小图时地址不变', () => {
  assert.equal(vm.downloadUrl(5, 't k', 'https://api.test'), 'https://api.test/api/file/download/5?token=t%20k')
  assert.equal(vm.downloadUrl(5, 't k', 'https://api.test', true), 'https://api.test/api/file/download/5?thumbnail=1&token=t%20k')
  assert.equal(vm.downloadUrl(5, '', 'https://api.test', true), 'https://api.test/api/file/download/5?thumbnail=1')
  assert.equal(vm.downloadUrl(5, null, undefined), '/api/file/download/5')
})
check('没有附件、认不出的类型、没有令牌', () => {
  const view = vm.postView({ id: 1, scopeType: 'other', createdAt: '2026-11-24T18:40:00' }, '', NOW)
  assert.equal(view.typeLabel, '内容')
  assert.deepEqual(view.pics, [])
  assert.equal(view.hasAudio, false)
  assert.equal(view.isNew, false)
  assert.equal(view.timeText, '昨天 18:40')
})
check('“谁点了木鱼”只保留前几个名字和总数(接口给的是已截好的文字)', () => {
  assert.equal(vm.postView({ likeNames: '王晓兰、陈慧 等 12 人' }, '', NOW).likerText, '王晓兰、陈慧 等 12 人')
  assert.equal(vm.postView({}, '', NOW).likerText, '')
})

console.log('书架条目')
check('封面文字、颜色、副标题', () => {
  const row = vm.shelfRowView({ id: 5, bookId: 12, title: '《了凡四训》', status: 'reading', lastPage: 15, totalPages: 100, progressPct: 15 }, 2)
  assert.equal(row.coverText, '了凡四训')
  assert.equal(row.coverTone, vm.coverTone(12))
  assert.equal(row.subText, '第 15/100 页 · 15%')
  assert.equal(row.statusText, '在读')
  assert.equal(row.checked, false)
})
check('想读 / 已读完 / 收藏; 未知状态按在读', () => {
  assert.equal(vm.shelfRowView({ status: 'wish' }, 0).statusText, '想读')
  assert.equal(vm.shelfRowView({ status: 'finished' }, 0).statusText, '已读完')
  assert.equal(vm.shelfRowView({ status: 'favorite' }, 0).statusText, '收藏')
  assert.equal(vm.shelfRowView({}, 0).statusText, '在读')
})
check('书架格子下面的小字: 已读完且没有页数写“读完”; 想读 / 收藏没有进度时写状态名; 有进度就写进度', () => {
  assert.equal(vm.shelfRowView({ status: 'finished' }, 0).subText, '读完')
  assert.equal(vm.shelfRowView({ status: 'finished', lastPage: 10 }, 0).subText, '读到第 10 页')
  assert.equal(vm.shelfRowView({ status: 'wish' }, 0).subText, '想读')
  assert.equal(vm.shelfRowView({ status: 'favorite' }, 0).subText, '收藏')
  assert.equal(vm.shelfRowView({ status: 'favorite', progressPct: 30 }, 0).subText, '已读 30%')
  assert.equal(vm.shelfRowView({ status: 'reading' }, 0).subText, '暂无进度')
})

console.log('语音条上的时长')
check('秒数写成「分:秒」: 和 PC 端语音条是同一个写法', () => {
  assert.equal(vm.voiceDurText(23), '0:23', '23 秒')
  assert.equal(vm.voiceDurText(118), '1:58', '超过一分钟')
  assert.equal(vm.voiceDurText(300), '5:00', '复诵的上限 5 分钟')
  assert.equal(vm.voiceDurText(61.6), '1:02', '四舍五入到秒')
})
check('没有时长: 什么都不显示(不是 0:00)', () => {
  assert.equal(vm.voiceDurText(null), '', '没有')
  assert.equal(vm.voiceDurText(0), '', '0')
  assert.equal(vm.voiceDurText('abc'), '', '不是数字')
})

console.log(`PASS: test-miniprogram-fabushi-view-model (${passed} 条)`)
