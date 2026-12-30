#!/usr/bin/env node
// 小程序审批详情：节点转交（approval:transfer）与延期审批通过并调整天数（approval:approve）
// 2026-12-30 双端对齐 Phase 3.2。

const assert = require('node:assert/strict')

const calls = []
let approvalFixture = null
const users = [
  { id: 7, realName: '经理甲', username: 'mgr' },
  { id: 8, realName: '李四', username: 'lisi' }
]

function stub(modulePath, names) {
  const abs = require.resolve(modulePath)
  const exports = {}
  for (const name of names) {
    exports[name] = (...args) => {
      calls.push({ name, args })
      if (name === 'getApprovalDetail') {
        return Promise.resolve({ approval: approvalFixture, nodes: approvalFixture.nodes || [] })
      }
      if (name === 'getCustomerSimpleUsers') return Promise.resolve(users)
      return Promise.resolve({})
    }
  }
  require.cache[abs] = { id: abs, filename: abs, loaded: true, exports }
}

stub('../aigicrm-miniprogram/api/approval.js', ['approveApproval', 'getApprovalDetail', 'rejectApproval', 'transferApprovalNode'])
stub('../aigicrm-miniprogram/api/customer.js', ['getCustomerSimpleUsers'])

const globalData = {
  demoMode: false,
  permissionsLoaded: true,
  permissions: [],
  currentUser: { id: 1, roles: [], username: 'tester' },
  apiBaseUrl: ''
}
global.getApp = () => ({ globalData })
const toasts = []
let backCount = 0
global.wx = {
  request: () => {},
  getStorageSync: () => 'tok',
  setStorageSync: () => {},
  removeStorageSync: () => {},
  showToast: (opts) => { toasts.push(opts.title) },
  showModal: () => {},
  navigateBack: () => { backCount += 1 },
  navigateTo: () => {}
}

let pageConfig = null
global.Page = (config) => { pageConfig = config }
require('../aigicrm-miniprogram/pages/approval/detail/index.js')

function newPage(permissions, approval) {
  globalData.permissions = permissions
  globalData.permissionsLoaded = true
  approvalFixture = approval
  const page = Object.create(pageConfig)
  page.data = JSON.parse(JSON.stringify(pageConfig.data))
  page.setData = function (patch) { Object.assign(this.data, patch) }
  page.setApprovalData({ id: '501' })
  page.applyPermissionState()
  return page
}

const tick = () => new Promise((resolve) => setTimeout(resolve, 0))

function extendApproval() {
  return {
    id: 501,
    approvalType: 'extend',
    status: 'reviewing',
    currentApprover: true,
    customerName: '甲客户',
    extraData: '{"extendDays":30}',
    applicantName: '销售员',
    createdAt: '2026-12-29T10:00:00',
    updatedAt: '2026-12-29T10:00:00',
    nodes: [
      { id: 5, nodeOrder: 1, approverName: '经理甲', status: 'pending' },
      { id: 6, nodeOrder: 2, approverName: '总监乙', status: 'approved' }
    ]
  }
}

async function main() {
  // 1) 延期审批：通过并延期弹窗默认申请值；校验 1~3650 与意见；提交 extendDays 字符串
  calls.length = 0
  const extendPage = newPage(['approval:view', 'approval:approve', 'approval:transfer'], extendApproval())
  await extendPage.loadDetail()
  assert.equal(extendPage.data.approvalView.showApproveAction, true)
  assert.equal(extendPage.data.approvalView.approveActionText, '通过并延期')
  assert.equal(extendPage.data.approvalView.nodes[0].showTransferAction, true, 'pending 节点可转交')
  assert.equal(extendPage.data.approvalView.nodes[1].showTransferAction, false, '已通过节点不可转交')

  extendPage.approve()
  assert.equal(extendPage.data.extendVisible, true, '延期单点击通过打开延期弹窗')
  assert.equal(extendPage.data.extendDays, '30', '默认取申请延期天数')
  extendPage.onExtendDaysInput({ detail: { value: '0' } })
  await extendPage.confirmExtendApprove()
  assert.equal(calls.some((c) => c.name === 'approveApproval'), false, '0 天不提交')
  extendPage.onExtendDaysInput({ detail: { value: '3651' } })
  await extendPage.confirmExtendApprove()
  assert.equal(calls.some((c) => c.name === 'approveApproval'), false, '超过 3650 天不提交')
  extendPage.onExtendDaysInput({ detail: { value: '45' } })
  extendPage.onExtendCommentInput({ detail: { value: '   ' } })
  await extendPage.confirmExtendApprove()
  assert.equal(calls.some((c) => c.name === 'approveApproval'), false, '空审批意见不提交')
  extendPage.onExtendCommentInput({ detail: { value: '同意延期' } })
  await extendPage.confirmExtendApprove()
  const approveCall = calls.find((c) => c.name === 'approveApproval')
  assert.ok(approveCall, '有效延期调用 approveApproval')
  assert.deepEqual(approveCall.args, [501, { comment: '同意延期', extendDays: '45' }])
  assert.equal(extendPage.data.extendVisible, false)
  assert.ok(toasts.includes('审批通过'))
  await new Promise((resolve) => setTimeout(resolve, 550))
  assert.equal(backCount, 1, '审批成功后返回')

  // 2) 节点转交：approval:transfer 才显示；选人后调用 transferApprovalNode 并刷新详情
  calls.length = 0
  const transferPage = newPage(['approval:view', 'approval:transfer'], extendApproval())
  await transferPage.loadDetail()
  await transferPage.openTransfer({ currentTarget: { dataset: { id: 5 } } })
  assert.equal(transferPage.data.transferVisible, true)
  assert.equal(transferPage.data.transferNodeText, '1. 经理甲')
  assert.equal(transferPage.data.filteredTransferUsers.length, 2)
  transferPage.onTransferKeywordInput({ detail: { value: '李四' } })
  assert.equal(transferPage.data.filteredTransferUsers.length, 1, '搜索审批人')
  transferPage.selectTransferTarget({ currentTarget: { dataset: { index: 0 } } })
  assert.equal(transferPage.data.transferTargetId, 8)
  const detailCallsBefore = calls.filter((c) => c.name === 'getApprovalDetail').length
  await transferPage.confirmTransfer()
  const transferCall = calls.find((c) => c.name === 'transferApprovalNode')
  assert.ok(transferCall, '转交调用 transferApprovalNode')
  assert.deepEqual(transferCall.args, [501, 5, 8])
  assert.equal(transferPage.data.transferVisible, false)
  assert.equal(calls.filter((c) => c.name === 'getApprovalDetail').length, detailCallsBefore + 1, '转交成功后刷新详情')
  assert.ok(toasts.includes('已转交'))

  // 3) 无 approval:transfer：不显示转交按钮、openTransfer 不弹窗
  calls.length = 0
  const noTransfer = newPage(['approval:view'], extendApproval())
  await noTransfer.loadDetail()
  assert.equal(noTransfer.data.approvalView.nodes[0].showTransferAction, false)
  await noTransfer.openTransfer({ currentTarget: { dataset: { id: 5 } } })
  assert.equal(noTransfer.data.transferVisible, false)
  assert.equal(calls.some((c) => c.name === 'getCustomerSimpleUsers'), false)

  // 4) 表单/弹窗打开期间撤权：立即关闭且不再提交
  calls.length = 0
  const revokeTransfer = newPage(['approval:view', 'approval:transfer'], extendApproval())
  await revokeTransfer.loadDetail()
  await revokeTransfer.openTransfer({ currentTarget: { dataset: { id: 5 } } })
  revokeTransfer.selectTransferTarget({ currentTarget: { dataset: { index: 0 } } })
  globalData.permissions = ['approval:view']
  revokeTransfer.applyPermissionState()
  assert.equal(revokeTransfer.data.transferVisible, false, '撤权关闭转交弹窗')
  await revokeTransfer.confirmTransfer()
  assert.equal(calls.some((c) => c.name === 'transferApprovalNode'), false, '撤权后不能转交')

  const revokeApprove = newPage(['approval:view', 'approval:approve'], extendApproval())
  await revokeApprove.loadDetail()
  revokeApprove.approve()
  assert.equal(revokeApprove.data.extendVisible, true)
  globalData.permissions = ['approval:view']
  revokeApprove.applyPermissionState()
  assert.equal(revokeApprove.data.extendVisible, false, '撤权关闭延期弹窗')
  revokeApprove.onExtendDaysInput({ detail: { value: '30' } })
  await revokeApprove.confirmExtendApprove()
  assert.equal(calls.some((c) => c.name === 'approveApproval'), false, '撤权后不能审批')

  // 5) 非延期单保持原「通过」路径（不弹延期窗）
  calls.length = 0
  const normal = newPage(['approval:view', 'approval:approve'], {
    ...extendApproval(),
    approvalType: 'claim',
    extraData: ''
  })
  await normal.loadDetail()
  normal.onCommentInput({ detail: { value: '同意' } })
  assert.equal(normal.data.approvalView.approveActionText, '通过')
  normal.approve()
  await tick()
  const normalApprove = calls.find((c) => c.name === 'approveApproval')
  assert.ok(normalApprove, '普通审批仍直接通过')
  assert.deepEqual(normalApprove.args, [501, { comment: '同意' }])

  console.log('PASS: mobile approval detail supports node transfer and extend-days approve')
}

main().catch((error) => {
  console.error(error)
  process.exit(1)
})
