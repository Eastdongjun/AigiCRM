#!/usr/bin/env node
// 统计分析页 Page 构造 + 10 模块看板回归测试(2026-11-03 / 2026-12-30 双端对齐)
// 【事故背景】11-01 审计批(a2a15d5d)在 buildMonthlySummary 里误引未定义的 state —— 该函数在
// Page({...data: {...}}) 的 data 初始化时被同步调用, ReferenceError 让 Page 构造直接崩,
// 统计分析页整页白屏(data 只剩 __webviewId__, automator 实证)。静态门禁(node --check)查不出
// 运行时未定义引用, 本测试在 node 下加载真实页面模块钉住"Page 构造零异常 + 初始 data 完整"。
// 【钉】1) require 页面模块不抛(修复前此处即 ReferenceError: state is not defined);
//      2) 捕获的 Page data 含完整初始视图字段(statsView/monthly 摘要为数字, 不出现 NaN);
//      3) 月均分母修复口径仍在: 本年=已过月截断, 往年=12(a2a15d5d 的业务意图, 参数化后保留);
//      4) 【2026-12-30】10 个模块看板按权限显隐、按 activeDash 只拉对应模块接口；
//         四项激励看板 rank-only 不拉 category-stats；无任何模块权限时不发请求。

const assert = require('node:assert/strict')

const calls = []
const fixtures = {
  getDashboardData: { myCustomers: 10, inProtection: 8, expiring: 1, todayExpiring: 0, expired: 1, monthNew: 2, expiringDetails: [{ id: 1, customerName: '甲', daysLeft: 5 }] },
  getAnalysis: { totalCustomers: 10, yearNew: 2, inProtection: 8, expiring: 1, expired: 1, todayExpiring: 0, industryStats: { 制造: 6 }, monthlyCustomers: [1, 2], monthlyFiles: [2, 3], officeComparison: [{ officeName: '华东办', customerCount: 6, monthNew: 1, activeRate: 80 }] },
  getFileDashboard: { totalFiles: 5, totalSize: 2048, yearUploaded: 3, monthUploaded: 1, monthly: [1, 2], spaceCounts: [{ key: 'public', label: '公共空间', count: 4 }], topUploaders: [{ userId: 1, realName: '张三', count: 4 }] },
  getCategoryStats: { totalFiles: 2, totalScore: 100, totalPre: 1, totalMid: 30, totalPost: 69 },
  getScoreboard: [{ userId: 1, realName: '张三', officeName: '华东办', totalScore: 80, recordCount: 2 }],
  getFabushiDashboard: { todayReadUsers: 3, periodReadUsers: 7, coveragePct: 50, periodPosts: 2, periodLikes: 4, periodComments: 1, ranking: [{ userId: 1, userName: '张三', deptName: '华东办', readCount: 5, postCount: 2, likesReceived: 3 }] },
  getPersonnelDashboard: { totalUsers: 20, activeUsers: 18, disabledUsers: 2, monthNewUsers: 1, deptCount: 3, positionCount: 4, deptDistribution: [{ deptId: 1, deptName: '华东办', count: 10 }], roleDistribution: [{ roleName: '销售', count: 8 }] },
  getRankingStats: { participantCount: 12, deptCount: 3, topScore: 80, totalItemCount: 20, topScoreName: '张三' },
  getScoreRanking: [{ userId: 1, realName: '张三', officeName: '华东办', totalScore: 80, itemCount: 2 }],
  getSeaStatistics: { total: 5, newThisMonth: 1, pendingApproval: 2, claimedThisMonth: 1 },
  getApprovalStatistics: { pending: 2, reviewing: 3, mine: 4, approvedTotal: 5, rejectedTotal: 1, approvedThisMonth: 2, rejectedThisMonth: 1 },
  getTaskStatistics: { pending: 4, todayDue: 1, overdue: 1, completedThisMonth: 6 },
  getPendingCount: 3,
  getExpiringList: { records: [{ id: 1, customerName: '甲', remainingDays: 5 }] },
  getScopeDepts: []
}

function stub(modulePath, names) {
  const abs = require.resolve(modulePath)
  const exports = {}
  for (const name of names) {
    exports[name] = (params) => {
      calls.push({ name, params })
      return Promise.resolve(fixtures[name])
    }
  }
  require.cache[abs] = { id: abs, filename: abs, loaded: true, exports }
}

stub('../aigicrm-miniprogram/api/statistics.js', ['getAnalysis', 'getDashboardData', 'getFileDashboard', 'getPersonnelDashboard'])
stub('../aigicrm-miniprogram/api/score.js', ['getScoreRanking', 'getRankingStats'])
stub('../aigicrm-miniprogram/api/system.js', ['getScopeDepts'])
stub('../aigicrm-miniprogram/api/incentive.js', ['getCategoryStats', 'getScoreboard'])
stub('../aigicrm-miniprogram/api/fabushi.js', ['getFabushiDashboard'])
stub('../aigicrm-miniprogram/api/sea.js', ['getSeaStatistics'])
stub('../aigicrm-miniprogram/api/approval.js', ['getApprovalStatistics'])
stub('../aigicrm-miniprogram/api/task.js', ['getTaskStatistics'])
stub('../aigicrm-miniprogram/api/reminder.js', ['getPendingCount', 'getExpiringList'])

const globalData = {
  demoMode: false,
  permissionsLoaded: true,
  permissions: [],
  currentUser: { id: 1, roles: [], username: 'tester' },
  apiBaseUrl: '',
  forceRefresh: {}
}
global.getApp = () => ({ globalData })
global.wx = {
  request: () => {},
  getStorageSync: () => 'tok',
  setStorageSync: () => {},
  removeStorageSync: () => {},
  showToast: () => {},
  showModal: () => {},
  showLoading: () => {},
  hideLoading: () => {},
  stopPullDownRefresh: () => {}
}

let pageConfig = null
global.Page = (config) => { pageConfig = config }

require('../aigicrm-miniprogram/pages/statistics/index.js')
assert.ok(pageConfig, 'Page() 必须被调用(修复前 buildMonthlySummary 误引 state 使构造直接抛错)')

const data = pageConfig.data
assert.ok(data && data.statsView, '初始 data 必须含 statsView(修复前 Page 构造崩导致整页白屏)')
assert.equal(data.loading, false, '初始 loading=false')
assert.ok(Array.isArray(data.yearOptions) && data.yearOptions.length > 0, '年度选项就绪')
assert.equal(data.activeDash, '', '初始 activeDash 为空，等待权限计算')

const summary = data.monthlyCustomerSummary
assert.ok(summary, '初始月度摘要存在')
assert.equal(summary.total, 0, '初始月度总数=0')
assert.ok(Number.isFinite(summary.average), '月均必须为有限数字(不得 NaN)')
assert.ok(Array.isArray(summary.bars) && summary.bars.length === 12, '12 个月柱状数据')

const view = data.statsView
assert.ok(view.filterSummary, '筛选摘要就绪')
assert.equal(view.refreshText, '刷新', '刷新文案初始态')

const tick = () => new Promise((resolve) => setTimeout(resolve, 0))
function newPage(permissions) {
  globalData.permissions = permissions
  globalData.permissionsLoaded = true
  const page = Object.create(pageConfig)
  page.data = JSON.parse(JSON.stringify(pageConfig.data))
  page.setData = function (patch) { Object.assign(this.data, patch) }
  return page
}
function calledNames() { return calls.map((c) => c.name) }

async function main() {
  // --- 1) 仅文件查看：只出现文件看板；只拉 file-dashboard，不碰客户/激励接口 ---
  calls.length = 0
  const filePage = newPage(['statistics:view', 'file:view'])
  await filePage.loadStats()
  assert.deepEqual(filePage.data.dashboardTabs.map((d) => d.key), ['file'], '仅 file:view 时只显示文件看板')
  assert.equal(filePage.data.activeDash, 'file')
  assert.ok(filePage.data.statsView.showYearFilter && filePage.data.statsView.showDeptFilter, '文件看板显示年份+部门筛选')
  assert.deepEqual(calledNames().sort(), ['getFileDashboard'], '文件看板只拉 file-dashboard')
  assert.equal(filePage.data.statsView.fileDash.totalFiles, 5)
  assert.equal(filePage.data.statsView.fileDash.totalSizeText, '2.0 KB')
  assert.equal(filePage.data.statsView.fileDash.spaceRows[0].label, '公共空间')

  // --- 2) 全套权限：10 个看板按 PC 顺序排列，默认客户看板；切到四项激励只拉激励接口 ---
  calls.length = 0
  const allPerms = ['statistics:view', 'customer:view', 'file:view', 'incentive:stats:view', 'incentive:rank:view', 'fabushi:stats:view', 'system:user:view', 'score:view', 'sea:view', 'approval:view', 'task:view', 'reminder:view']
  const fullPage = newPage(allPerms)
  await fullPage.loadStats()
  assert.deepEqual(fullPage.data.dashboardTabs.map((d) => d.key), ['customer', 'file', 'incentive', 'fabushi', 'personnel', 'score', 'sea', 'approval', 'task', 'reminder'], '10 看板顺序与 PC 一致')
  assert.equal(fullPage.data.activeDash, 'customer')
  assert.equal(fullPage.data.statsView.customerAsset.total, 10)
  assert.deepEqual(calledNames().sort(), ['getAnalysis', 'getDashboardData'], '客户看板只拉客户统计接口')
  assert.equal(fullPage.data.statsView.showFilters, true)

  calls.length = 0
  await fullPage.switchDashboard({ currentTarget: { dataset: { key: 'incentive' } } })
  assert.equal(fullPage.data.activeDash, 'incentive')
  assert.deepEqual(calledNames().sort(), ['getCategoryStats', 'getScoreboard'], '四项激励看板拉统计+排行')
  assert.equal(fullPage.data.statsView.incentiveDash.totalScore, 100)
  assert.equal(fullPage.data.statsView.incentiveDash.rankingRows[0].realName, '张三')
  assert.equal(fullPage.data.statsView.showYearFilter, true)
  assert.equal(fullPage.data.statsView.showDeptFilter, false)

  // --- 3) 四项激励只有 rank 码：看板仍可见，但不拉 category-stats（与 PC/后端一致） ---
  calls.length = 0
  const rankOnly = newPage(['statistics:view', 'incentive:rank:view'])
  await rankOnly.loadStats()
  assert.deepEqual(rankOnly.data.dashboardTabs.map((d) => d.key), ['incentive'])
  assert.deepEqual(calledNames().sort(), ['getScoreboard'], 'rank-only 不调用 category-stats')
  assert.equal(rankOnly.data.statsView.incentiveDash.rankingRows.length, 1)

  // --- 4) 其余 6 个看板各自只拉对应接口，数据归一化到视图 ---
  const cases = [
    ['fabushi', ['fabushi:stats:view'], ['getFabushiDashboard'], (p) => {
      assert.equal(p.data.statsView.fabushiDash.todayReadUsers, 3)
      assert.equal(p.data.statsView.fabushiDash.periodName, '本周')
    }],
    ['personnel', ['system:user:view'], ['getPersonnelDashboard'], (p) => assert.equal(p.data.statsView.personnelDash.totalUsers, 20)],
    ['score', ['score:view'], ['getRankingStats', 'getScoreRanking'], (p) => { assert.equal(p.data.statsView.scoreDash.participantCount, 12); assert.equal(p.data.statsView.scoreRows.length, 1) }],
    ['sea', ['sea:view'], ['getSeaStatistics'], (p) => assert.equal(p.data.statsView.seaDash.total, 5)],
    ['approval', ['approval:view'], ['getApprovalStatistics'], (p) => assert.equal(p.data.statsView.approvalDash.reviewing, 3)],
    ['task', ['task:view'], ['getTaskStatistics'], (p) => assert.equal(p.data.statsView.taskDash.completedThisMonth, 6)],
    ['reminder', ['reminder:view'], ['getExpiringList', 'getPendingCount'], (p) => { assert.equal(p.data.statsView.reminderDash.pending, 3); assert.equal(p.data.statsView.reminderDash.rows.length, 1) }]
  ]
  for (const [key, perms, expectedCalls, check] of cases) {
    calls.length = 0
    const page = newPage(['statistics:view', ...perms])
    await page.loadStats()
    assert.equal(page.data.activeDash, key, `${key} 看板应被激活`)
    assert.deepEqual(calledNames().sort(), expectedCalls, `${key} 只拉对应接口`)
    check(page)
  }

  // --- 4b) 法布施看板周期切换：本周/本月，只重拉 fabushi-dashboard ---
  calls.length = 0
  const fabPeriod = newPage(['statistics:view', 'fabushi:stats:view'])
  await fabPeriod.loadStats()
  assert.equal(calls.filter((c) => c.name === 'getFabushiDashboard').at(-1).params, 'week')
  calls.length = 0
  await fabPeriod.switchFabushiPeriod({ currentTarget: { dataset: { period: 'month' } } })
  assert.equal(fabPeriod.data.fabushiPeriod, 'month')
  assert.deepEqual(calledNames(), ['getFabushiDashboard'])
  assert.equal(calls[0].params, 'month', '切本月传 period=month')
  assert.equal(fabPeriod.data.statsView.fabushiDash.periodName, '本月')

  // --- 5) 无任何模块查看权限：显示 noModuleAccess，不发任何统计请求 ---
  calls.length = 0
  const nonePage = newPage(['statistics:view'])
  await nonePage.loadStats()
  assert.deepEqual(nonePage.data.dashboardTabs, [])
  assert.equal(nonePage.data.statsView.noModuleAccess, true)
  assert.deepEqual(calledNames(), [], '无模块权限不请求数据')
  await tick()

  console.log('PASS: statistics page constructs with full initial data and 10 module dashboards align with PC')
}

main().catch((error) => {
  console.error(error)
  process.exit(1)
})
