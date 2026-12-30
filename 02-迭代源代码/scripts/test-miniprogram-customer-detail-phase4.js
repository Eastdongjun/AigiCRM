#!/usr/bin/env node
// 小程序客户详情（2026-12-30 双端对齐 Phase 4.1）：
// 生命线事件、四项服务记录（incentive:view 门控，无权限不请求不渲染）、
// 已归档客户明确提示与恢复入口（customer:edit + 后端 restore 守卫）。

const assert = require('node:assert/strict')

const calls = []
let customerStatus = 'normal'
let modalConfirm = true
let failEvents = false
let failIncentive = false

function stub(modulePath, names) {
  const abs = require.resolve(modulePath)
  const exports = {}
  for (const name of names) {
    exports[name] = (...args) => {
      calls.push({ name, args })
      if (name === 'getCustomer') {
        return Promise.resolve({ id: 501, customerName: '测试客户', status: customerStatus, industry: '煤矿' })
      }
      if (name === 'getCustomerContacts' || name === 'getCustomerLogs') return Promise.resolve([])
      if (name === 'getCustomerStageAmounts') return Promise.resolve({ rows: [], baseYear: 0, annualInvoiceAmount: 0, annualPaymentAmount: 0 })
      if (name === 'getCustomerIndicator') return Promise.resolve({})
      if (name === 'getCustomerEvents') {
        if (failEvents) return Promise.reject(new Error('events down'))
        return Promise.resolve([
          { id: 1, eventType: 'created', eventDate: '2026-01-01', detail: '客户建档', oldValue: '', newValue: '新建', createdByName: '张三', createdAt: '2026-01-01 09:00:00' },
          { id: 2, eventType: 'extend', eventDate: '2026-06-01', detail: '保护期延长', oldValue: '2026-06-01', newValue: '2026-12-01', createdByName: '李四', createdAt: '2026-06-01 10:00:00' }
        ])
      }
      if (name === 'getRecords') {
        if (failIncentive) return Promise.reject(new Error('incentive down'))
        return Promise.resolve([
          { id: 11, categoryName: '技术交流', score: 10, period: '2026全年', userName: '张三', createdAt: '2026-08-12 10:00:00', specificProduct: '示例产品' }
        ])
      }
      return Promise.resolve({})
    }
  }
  require.cache[abs] = { id: abs, filename: abs, loaded: true, exports }
}

stub('../aigicrm-miniprogram/api/customer.js', [
  'deleteCustomer', 'getCustomer', 'getCustomerContacts', 'getCustomerLogs', 'getCustomerIndicator',
  'getCustomerStageAmounts', 'getCustomerEvents', 'restoreCustomer', 'saveCustomerRelationship',
  'releaseCustomer', 'archiveCustomer'
])
stub('../aigicrm-miniprogram/api/incentive.js', ['getRecords'])
stub('../aigicrm-miniprogram/api/approval.js', ['submitApproval'])
stub('../aigicrm-miniprogram/api/system.js', ['getDictData'])

const globalData = {
  demoMode: false,
  permissionsLoaded: true,
  permissions: [],
  currentUser: { id: 7, roles: [], username: 'tester' },
  apiBaseUrl: ''
}
global.getApp = () => ({ globalData })
const toasts = []
global.wx = {
  request: () => {},
  getStorageSync: () => '',
  setStorageSync: () => {},
  removeStorageSync: () => {},
  showToast: (opts) => { toasts.push(opts.title) },
  showModal: (opts) => { if (opts.success) opts.success({ confirm: modalConfirm }) },
  showLoading: () => {},
  hideLoading: () => {},
  navigateBack: () => {},
  navigateTo: () => {},
  redirectTo: () => {},
  switchTab: () => {}
}

let pageConfig = null
global.Page = (config) => { pageConfig = config }
require('../aigicrm-miniprogram/pages/customer/detail/index.js')

function newPage(permissions, status = 'normal') {
  globalData.permissions = permissions
  globalData.permissionsLoaded = true
  customerStatus = status
  const page = Object.create(pageConfig)
  page.data = JSON.parse(JSON.stringify(pageConfig.data))
  page.setData = function (patch) { Object.assign(this.data, patch) }
  page.setDetailData({ id: '501', from: '' })
  page.applyPermissionState()
  return page
}

const names = () => calls.map((c) => c.name)

async function main() {
  // 1) 有 incentive:view：生命线和四项服务都加载并归一化
  calls.length = 0
  const full = newPage(['customer:view', 'customer:edit', 'contact:view', 'finance:view', 'incentive:view'])
  await full.loadDetail()
  assert.ok(names().includes('getCustomerEvents'), '加载生命线事件')
  const incCall = calls.find((c) => c.name === 'getRecords')
  assert.ok(incCall, '有 incentive:view 时加载客户四项服务记录')
  assert.deepEqual(incCall.args[0], { customerId: '501' })
  const view = full.data.detailView
  assert.equal(view.showEventsSection, true)
  assert.equal(view.eventRows.length, 2)
  assert.equal(view.eventRows[1].typeLabel, '延期')
  assert.equal(view.eventRows[1].showChange, true)
  assert.equal(view.eventRows[1].changeText, '变更前：2026-06-01 · 变更后：2026-12-01')
  assert.equal(view.showIncentiveSection, true)
  assert.equal(view.incentiveRows.length, 1)
  assert.equal(view.incentiveRows[0].categoryText, '技术交流')
  assert.equal(view.incentiveRows[0].scoreText, '+10分')
  assert.equal(view.incentiveRows[0].detailText.includes('具体产品：示例产品'), true)

  // 2) 无 incentive:view：不请求客户四项服务记录，且不渲染该区块；生命线仍加载
  calls.length = 0
  const noInc = newPage(['customer:view', 'contact:view', 'finance:view'])
  await noInc.loadDetail()
  assert.equal(names().some((n) => n === 'getRecords'), false, '无 incentive:view 不请求激励记录')
  assert.ok(names().includes('getCustomerEvents'), '无激励权限不影响生命线')
  assert.equal(noInc.data.detailView.showIncentiveSection, false)
  assert.equal(noInc.data.detailView.showEventsSection, true)
  assert.equal(noInc.data.detailView.showRestoreSection, false, '未归档客户不显示恢复')

  // 3) 已归档 + customer:edit：提示归档状态并显示恢复入口；确认后调用 restore 并刷新
  calls.length = 0
  const archived = newPage(['customer:view', 'customer:edit', 'contact:view', 'finance:view'], 'archived')
  await archived.loadDetail()
  assert.equal(archived.data.detailView.isArchived, true)
  assert.equal(archived.data.detailView.statusText, '已归档')
  assert.equal(archived.data.detailView.showRestoreSection, true)
  assert.equal(archived.data.detailView.showReleaseSection, false)
  assert.equal(archived.data.detailView.showArchiveSection, false)
  archived.restoreCurrentCustomer()
  await new Promise((resolve) => setTimeout(resolve, 10))
  const restoreCall = calls.find((c) => c.name === 'restoreCustomer')
  assert.ok(restoreCall, '恢复调用 restoreCustomer')
  assert.deepEqual(restoreCall.args, ['501'])
  assert.ok(calls.filter((c) => c.name === 'getCustomer').length >= 2, '恢复成功后刷新详情')
  assert.ok(toasts.includes('客户已恢复'))

  // 4) 已归档但无 customer:edit：不显示恢复入口，方法也不调用接口
  calls.length = 0
  const archivedReadonly = newPage(['customer:view', 'contact:view', 'finance:view'], 'archived')
  await archivedReadonly.loadDetail()
  assert.equal(archivedReadonly.data.detailView.showRestoreSection, false)
  archivedReadonly.restoreCurrentCustomer()
  await new Promise((resolve) => setTimeout(resolve, 10))
  assert.equal(calls.some((c) => c.name === 'restoreCustomer'), false)

  // 5) 生命线/激励记录单路失败降级，不拖垮基础详情
  calls.length = 0
  failEvents = true
  failIncentive = true
  const degraded = newPage(['customer:view', 'contact:view', 'finance:view', 'incentive:view'])
  await degraded.loadDetail()
  failEvents = false
  failIncentive = false
  assert.equal(degraded.data.detailView.hasDetail, true, '生命线失败不拖垮基础详情')
  assert.equal(degraded.data.detailView.showEventsEmpty, true)
  assert.equal(degraded.data.detailView.eventsEmptyText, '生命线加载失败，请稍后重试')
  assert.equal(degraded.data.detailView.showIncentiveSection, true, '有 incentive:view 仍渲染区块')
  assert.equal(degraded.data.detailView.incentiveEmptyText, '四项服务记录加载失败，请稍后重试')

  console.log('PASS: mobile customer detail adds events, gated incentive records, and archived restore')
}

main().catch((error) => {
  console.error(error)
  process.exit(1)
})
