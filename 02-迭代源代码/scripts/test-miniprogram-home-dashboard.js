#!/usr/bin/env node
// 小程序首页工作台（2026-12-30 双端对齐 Phase 2.2）：
// 客户主视觉/周统计、文件周统计、阅读统计、团队动态、审批摘要/待处理（直接审批）、提醒面板，
// 均按 PC 同码门控、各自独立 catch、权限变更后重算；无权限不发对应请求。

const assert = require('node:assert/strict')

const calls = []
const failures = {}
const fixtures = {
  getDashboardData: { myCustomers: 10, inProtection: 8, expiring: 1, todayExpiring: 0, expired: 1, monthNew: 2 },
  getWeeklyStats: {
    modules: { customer: true, file: true },
    customerWeeks: [{ label: 'W1', value: 2 }, { label: '本周', value: 5 }],
    fileWeeks: [{ label: 'W1', value: 6 }, { label: '本周', value: 8 }]
  },
  getTeamActivities: [{ title: '新增客户 · 甲', user: '张三', dept: '华东办', time: '2026-12-30T09:00:00' }],
  getTaskStatistics: { pending: 3, todayDue: 1, overdue: 1, completedThisMonth: 5 },
  getReadStats: [{ userId: 7, readCount: 12, publishedCount: 15 }, { userId: 8, readCount: 3, publishedCount: 15 }],
  getPendingCount: 4,
  getExpiringList: { records: [{ id: 1, customerId: 501, customerName: '甲客户', remainingDays: 5, expireDate: '2026-12-31' }] },
  getReminderList: { records: [{ id: 9, customerName: '乙客户', type: 'share_to', createdAt: '2026-12-30T08:00:00' }] },
  getApprovalStatistics: { pending: 2, mine: 3, approvedThisMonth: 4, rejectedThisMonth: 1 },
  getApprovalList: { records: [{ id: 11, type: 'extend', customerName: '丙客户', status: 'reviewing', applicantName: '李四', createdAt: '2026-12-30T07:00:00' }] },
  loadCurrentUser: { id: 7, username: 'tester', realName: '测试员', deptName: '销售部', roleName: '销售' }
}

function stub(modulePath, names) {
  const abs = require.resolve(modulePath)
  const exports = {}
  for (const name of names) {
    exports[name] = (params) => {
      calls.push({ name, params })
      if (failures[name]) return Promise.reject(new Error(failures[name]))
      return Promise.resolve(fixtures[name])
    }
  }
  require.cache[abs] = { id: abs, filename: abs, loaded: true, exports }
}

stub('../aigicrm-miniprogram/api/auth.js', ['loadCurrentUser'])
stub('../aigicrm-miniprogram/api/reminder.js', ['getExpiringList', 'getPendingCount', 'getReminderList'])
stub('../aigicrm-miniprogram/api/statistics.js', ['getDashboardData', 'getTeamActivities', 'getWeeklyStats'])
stub('../aigicrm-miniprogram/api/incentive.js', ['getReadStats'])
stub('../aigicrm-miniprogram/api/approval.js', ['approveApproval', 'getApprovalList', 'getApprovalStatistics', 'rejectApproval'])
stub('../aigicrm-miniprogram/api/task.js', ['getTaskStatistics'])

const globalData = {
  demoMode: false,
  permissionsLoaded: true,
  permissions: [],
  currentUser: { id: 7, roles: [], username: 'tester' },
  apiBaseUrl: '',
  forceRefresh: {}
}
global.getApp = () => ({ globalData })
const toasts = []
global.wx = {
  request: () => {},
  getStorageSync: () => 'tok',
  setStorageSync: () => {},
  removeStorageSync: () => {},
  showToast: (opts) => { toasts.push(opts.title) },
  showModal: () => {},
  showLoading: () => {},
  hideLoading: () => {},
  stopPullDownRefresh: () => {},
  navigateTo: () => {},
  switchTab: () => {}
}

let pageConfig = null
global.Page = (config) => { pageConfig = config }
require('../aigicrm-miniprogram/pages/home/index.js')

function newPage(permissions) {
  globalData.permissions = permissions
  globalData.permissionsLoaded = true
  const page = Object.create(pageConfig)
  page.data = JSON.parse(JSON.stringify(pageConfig.data))
  page.setData = function (patch) { Object.assign(this.data, patch) }
  return page
}
const names = () => calls.map((c) => c.name).sort()

async function main() {
  // 1) 只有 customer:view、无 statistics:view：不发任何工作台接口（不出现 403 假错）
  calls.length = 0
  const customerOnly = newPage(['customer:view'])
  await customerOnly.loadHomeData()
  assert.deepEqual(names(), ['loadCurrentUser'], '无 statistics/task/reminder/approval/read-stats 权限时不发对应业务请求')
  assert.equal(customerOnly.data.showDashboardCards, false)
  assert.equal(customerOnly.data.homeView.showWeeklySection, false)
  assert.equal(customerOnly.data.homeView.showApproval, false)
  assert.equal(customerOnly.data.homeView.showReminderPanel, false)
  assert.equal(customerOnly.data.homeView.showReadStats, false)

  // 2) 全量工作台权限（无 approval:reject）：各块独立拉取并归一化
  calls.length = 0
  const full = newPage([
    'statistics:view', 'customer:view', 'file:view', 'task:view', 'reminder:view',
    'approval:view', 'approval:approve', 'incentive:read-stats'
  ])
  await full.loadHomeData()
  assert.deepEqual(names(), [
    'getApprovalList', 'getApprovalStatistics', 'getDashboardData', 'getExpiringList',
    'getPendingCount', 'getReadStats', 'getReminderList', 'getTaskStatistics',
    'getTeamActivities', 'getWeeklyStats', 'loadCurrentUser'
  ], '各块只拉各自接口')
  assert.equal(full.data.showDashboardCards, true)
  assert.equal(full.data.taskSummary, '待办 3 件(逾期 1)')
  assert.equal(full.data.pendingCount, 4)
  assert.equal(full.data.homeView.expiringRows.length, 1)
  assert.equal(full.data.homeView.reminderRows.length, 1)
  assert.equal(full.data.homeView.reminderRows[0].titleText, '乙客户')
  assert.equal(full.data.homeView.activityRows[0].titleText, '新增客户 · 甲')
  assert.equal(full.data.homeView.activityRows[0].metaText.includes('张三'), true)
  assert.equal(full.data.homeView.weeklyCustomerRows[1].width, '100%')
  assert.equal(full.data.homeView.weeklyFileRows[0].valueText, '6')
  assert.equal(full.data.homeView.showWeeklyCustomer, true)
  assert.equal(full.data.homeView.showWeeklyFile, true)
  assert.equal(full.data.homeView.readStats.readText, '12/15')
  assert.equal(full.data.homeView.showReadStats, true)
  assert.equal(full.data.homeView.approvalSummaryRows[0].valueText, '2')
  assert.equal(full.data.homeView.approvalRows.length, 1)
  assert.equal(full.data.homeView.approvalRows[0].showApprove, true, 'approval:approve 显示通过')
  assert.equal(full.data.homeView.approvalRows[0].showReject, false, '无 approval:reject 不显示驳回')

  calls.length = 0
  await full.approveHome({ currentTarget: { dataset: { id: 11 } } })
  assert.ok(calls.some((c) => c.name === 'approveApproval'), '审批通过调用 approveApproval')
  assert.ok(calls.some((c) => c.name === 'getDashboardData'), '审批成功后刷新工作台')
  calls.length = 0
  await full.rejectHome({ currentTarget: { dataset: { id: 11 } } })
  assert.equal(calls.some((c) => c.name === 'rejectApproval'), false, '无 approval:reject 不调用 rejectApproval')

  // 3) 仅 file:view + statistics:view：只拉周统计/团队动态与用户信息，不拉客户/审批/提醒
  calls.length = 0
  const fileOnly = newPage(['statistics:view', 'file:view'])
  await fileOnly.loadHomeData()
  assert.deepEqual(names(), ['getTeamActivities', 'getWeeklyStats', 'loadCurrentUser'])
  assert.equal(fileOnly.data.showDashboardCards, false)
  assert.equal(fileOnly.data.homeView.showWeeklyCustomer, false)
  assert.equal(fileOnly.data.homeView.showWeeklyFile, true)

  // 4) 单块失败独立降级，不影响其他块
  calls.length = 0
  failures.getDashboardData = '看板挂了'
  failures.getReadStats = '阅读统计挂了'
  const degraded = newPage(['statistics:view', 'customer:view', 'reminder:view', 'incentive:read-stats'])
  await degraded.loadHomeData()
  assert.equal(degraded.data.showDashboardCards, false, '看板失败隐藏客户结构')
  assert.equal(degraded.data.homeView.expiringRows.length, 1, '提醒块不受看板失败影响')
  assert.equal(degraded.data.homeView.showReminderPanel, true)
  delete failures.getDashboardData
  delete failures.getReadStats

  // 5) 仅 approval:view：只拉审批统计/待办，无 approve/reject 码不显示动作
  calls.length = 0
  const approvalOnly = newPage(['approval:view'])
  await approvalOnly.loadHomeData()
  assert.deepEqual(names(), ['getApprovalList', 'getApprovalStatistics', 'loadCurrentUser'])
  assert.equal(approvalOnly.data.homeView.showApproval, true)
  assert.equal(approvalOnly.data.homeView.approvalRows[0].showActions, false)

  console.log('PASS: mobile home dashboard blocks follow PC permissions and degrade independently')
}

main().catch((error) => {
  console.error(error)
  process.exit(1)
})
