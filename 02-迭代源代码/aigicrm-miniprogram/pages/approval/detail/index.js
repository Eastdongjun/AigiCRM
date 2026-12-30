const { approveApproval, getApprovalDetail, rejectApproval, transferApprovalNode } = require('../../../api/approval')
const { getCustomerSimpleUsers } = require('../../../api/customer')
const { approvalRecords } = require('../../../data/demo')
const { hasPermission, requireLogin } = require('../../../utils/auth')
const { whenPermissionsReady } = require('../../../utils/permission-ready')
const { showError } = require('../../../utils/feedback')
// 【E6 去重】审批类型/状态映射原与 approval/index 各复制一份, 收敛到 utils/label-maps
const { approvalStatusText, approvalTypeLabel, nodeStatusText, normalizeApprovalNode, pendingStatus } = require('../../../utils/label-maps')

function formatApprovalSupplement(value) {
  if (!value) return ''
  if (typeof value === 'object') return JSON.stringify(value, null, 2)
  const text = String(value)
  try {
    return JSON.stringify(JSON.parse(text), null, 2)
  } catch (e) {
    return text
  }
}

function bytesToSize(value) {
  const bytes = Number(value || 0)
  if (!Number.isFinite(bytes) || bytes <= 0) return '0 B'
  const units = ['B', 'KB', 'MB', 'GB', 'TB']
  let size = bytes
  let index = 0
  while (size >= 1024 && index < units.length - 1) {
    size /= 1024
    index += 1
  }
  const fixed = Number.isInteger(size) ? 0 : 1
  return `${size.toFixed(fixed)} ${units[index]}`
}

function toFiniteNumber(value) {
  if (value === null || value === undefined || value === '') return null
  const number = Number(value)
  return Number.isFinite(number) ? number : null
}

// 【D1-A 2026-10-18】storage 单解析: extraData={quota,oldQuota,reason}(bytes),
// 与 extend 同理把字段提成行展示, 不再在「申请补充」裸显原始 JSON
function parseStorageApply(extraData) {
  if (!extraData) return null
  let parsed = extraData
  if (typeof extraData === 'string') {
    try {
      parsed = JSON.parse(extraData)
    } catch (e) {
      return null
    }
  }
  if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) return null
  const quota = toFiniteNumber(parsed.quota)
  const oldQuota = toFiniteNumber(parsed.oldQuota)
  const reason = String(parsed.reason || '').trim()
  if (quota == null && oldQuota == null && !reason) return null
  const rest = { ...parsed }
  delete rest.quota
  delete rest.oldQuota
  delete rest.reason
  return {
    quota,
    oldQuota,
    reason,
    quotaText: oldQuota != null && quota != null
      ? `当前 ${bytesToSize(oldQuota)} → 申请 ${bytesToSize(quota)}`
      : (quota != null ? `申请 ${bytesToSize(quota)}` : '—'),
    showQuota: quota != null || oldQuota != null,
    restText: Object.keys(rest).length ? JSON.stringify(rest, null, 2) : ''
  }
}

function normalize(item) {
  const type = item.type || item.approvalType || 'unknown'
  const status = item.status || item.approvalStatus || 'pending'
  // 【延期B 2026-10-17】延期单天数进审批单:提取 extraData.extendDays 成行展示,
  // 申请补充区不再裸显 {"extendDays":N} 原始 JSON(其余键保留原展示)
  let extendDays = null
  let storageApply = null
  let supplementSource = item.extraData || item.reason || item.comment
  if (type === 'extend' && item.extraData) {
    try {
      const parsed = JSON.parse(item.extraData)
      const n = Number(parsed.extendDays)
      if (Number.isFinite(n) && n > 0) extendDays = n
      const rest = { ...parsed }
      delete rest.extendDays
      supplementSource = Object.keys(rest).length
        ? JSON.stringify(rest, null, 2)
        : (item.reason || item.comment || '')
    } catch (e) { /* 脏 extraData:天数保持 null(展示回退),原样走申请补充 */ }
  }
  // 【D1-A】storage 单解析: 配额调整/申请理由成行展示, 申请补充只保留未识别余键
  if (type === 'storage' && item.extraData) {
    const parsedStorage = parseStorageApply(item.extraData)
    if (parsedStorage) {
      // extraData 未带理由时回退单据 reason/comment, 避免只剩「暂无说明」
      parsedStorage.reason = parsedStorage.reason || String(item.reason || item.comment || '').trim()
      storageApply = parsedStorage
      supplementSource = parsedStorage.restText
    }
  }
  const supplement = formatApprovalSupplement(supplementSource)
  return {
    ...item,
    approvalCode: item.approvalCode || item.code || item.id || '',
    title: item.title || item.customerName || item.approvalType || item.type || '审批事项',
    type,
    typeLabel: approvalTypeLabel(type),
    customerId: item.customerId || item.customer_id || '',
    customerName: item.customerName || '',
    customerIndustry: item.customerIndustry || '',
    status,
    isPending: pendingStatus(status),
    statusLabel: approvalStatusText(status),
    applicant: item.applicantName || item.createByName || item.creatorName || '申请人',
    currentNode: item.currentNode || '',
    actionAfterApprove: item.actionAfterApprove || '',
    createdAt: item.createdAt || item.createTime || '',
    updatedAt: item.updatedAt || item.updateTime || '',
    extendDays,
    storageApply,
    supplementText: supplement,
    reason: supplement || '暂无说明',
    nodes: (item.nodes || []).map(normalizeApprovalNode)
  }
}

function nodePending(status) {
  return ['pending', 'waiting', 'PENDING', 'WAITING'].includes(String(status || ''))
}

function buildNodeView(node, index, state = {}, approval = null) {
  const order = node.nodeOrder || index + 1
  const approverName = node.approverName || '审批人'
  const statusText = node.statusLabel || nodeStatusText(node.status, node.action)
  const actionText = node.action ? ` ${node.action}` : ''
  const operatedAtText = node.operatedAt ? ` ${node.operatedAt}` : ''
  const ended = approval && ['approved', 'rejected'].includes(approval.status)
  return {
    ...node,
    key: node.id || `${order}-${approverName}`,
    titleText: `${order}. ${approverName}`,
    statusText: `${statusText}${actionText}${operatedAtText}`,
    // 【PR-03 残余 2026-09-19】审批人已停用/删除的待办节点:卡单可见性提示(后端 approverInvalid)
    showApproverInvalid: Boolean(node.approverInvalid),
    // 【2026-12-30 双端对齐】管理员手动转交（approval:transfer，仅待办节点且审批未结束）
    showTransferAction: Boolean(state.canTransfer && node.id != null && nodePending(node.status) && !ended),
    commentText: node.comment || '暂无意见'
  }
}

function buildApprovalView(approval, state = {}) {
  const loading = Boolean(state.loading)
  if (!approval) {
    return {
      showLoading: loading,
      loadingText: '加载中...',
      hasApproval: false,
      showEmpty: !loading,
      showNodes: false,
      showCustomer: false,
      showRejectReason: false,
      showRejectAction: false,
      showApproveAction: false,
      showStorageQuota: false,
      showStorageReason: false,
      showSupplement: false,
      showActions: false,
      nodes: []
    }
  }
  const customerNameText = approval.customerName || '-'
  const customerIndustryText = approval.customerIndustry || ''
  const storageApply = approval.storageApply || null
  // 【复查补漏 2026-11-08】非当前节点审批人隐藏操作按钮: 后端详情已回填 currentApprover
  // (ApprovalService.detail 同口径), undefined=旧后端兼容保持显示, false 才隐藏(与列表页一致)
  const isCurrentApprover = approval.currentApprover !== false
  const showRejectAction = Boolean(approval.isPending && state.canReject && isCurrentApprover)
  const showApproveAction = Boolean(approval.isPending && state.canApprove && isCurrentApprover)
  return {
    showLoading: loading,
    loadingText: '加载中...',
    showEmpty: false,
    hasApproval: true,
    titleText: approval.title || '审批事项',
    statusText: approval.statusLabel || approvalStatusText(approval.status),
    codeText: approval.approvalCode || approval.id || '-',
    applicantText: approval.applicant || '申请人',
    currentNodeText: approval.currentNode || '-',
    actionAfterApproveText: approval.actionAfterApprove || '-',
    // 【延期B 2026-10-17】延期单展示申请天数;调整入口在电脑端(小程序通过=按当前天数)
    showExtendDays: approval.type === 'extend',
    extendDaysText: approval.extendDays != null
      ? `${approval.extendDays} 天（通过时可调整）`
      : '以系统配置为准',
    // 【D1-A】storage 单: 当前配额 → 申请配额 + 申请理由; 无余键时折叠「申请补充」
    showStorageQuota: Boolean(storageApply && storageApply.showQuota),
    storageQuotaText: storageApply ? storageApply.quotaText : '',
    showStorageReason: Boolean(storageApply),
    storageReasonText: storageApply ? (storageApply.reason || '暂无说明') : '',
    showSupplement: !storageApply || Boolean(approval.supplementText),
    showCustomer: Boolean(approval.customerName || approval.customerIndustry),
    customerText: `${customerNameText} ${customerIndustryText}`.trim(),
    createdAtText: approval.createdAt || '-',
    updatedAtText: approval.updatedAt || '-',
    typeText: approval.typeLabel || approvalTypeLabel(approval.type),
    approveActionText: approval.type === 'extend' ? '通过并延期' : '通过',
    showCustomerAction: Boolean(approval.customerId),
    reasonText: approval.reason || '暂无说明',
    nodes: (approval.nodes || []).map((node, index) => buildNodeView(node, index, state, approval)),
    showNodes: Boolean(approval.nodes && approval.nodes.length),
    showRejectReason: showRejectAction,
    showRejectAction,
    showApproveAction,
    showActions: showRejectAction || showApproveAction
  }
}

Page({
  data: {
    id: '',
    approval: null,
    approvalView: buildApprovalView(null),
    loading: false,
    canApprove: false,
    canReject: false,
    canTransfer: false,
    comment: '',
    submitting: false,
    extendVisible: false,
    extendDays: '',
    extendComment: '同意',
    transferVisible: false,
    transferNode: null,
    transferNodeText: '',
    transferUsers: [],
    transferKeyword: '',
    filteredTransferUsers: [],
    transferTargetId: null,
    transferTargetText: '',
    transferSubmitting: false
  },
  setApprovalData(patch) {
    const nextApproval = Object.prototype.hasOwnProperty.call(patch, 'approval') ? patch.approval : this.data.approval
    this.setData({ ...patch, approvalView: buildApprovalView(nextApproval, { ...this.data, ...patch }) })
  },
  // 【2026-12-29 P2】权限派生按钮统一重算（onLoad 与权限变更回调共用，收权后按钮立即消失）
  applyPermissionState() {
    const demo = getApp().globalData.demoMode
    const canApprove = demo || hasPermission('approval:approve')
    const canReject = demo || hasPermission('approval:reject')
    const canTransfer = demo || hasPermission('approval:transfer')
    const patch = { canApprove, canReject, canTransfer }
    if (!canApprove && this.data.extendVisible) patch.extendVisible = false
    if (!canTransfer && this.data.transferVisible) {
      patch.transferVisible = false
      patch.transferNode = null
      patch.transferNodeText = ''
      patch.transferUsers = []
      patch.filteredTransferUsers = []
    }
    this.setApprovalData(patch)
  },
  onPermissionChanged() {
    if (getApp().globalData.demoMode) return
    // 【BUG-MP-TABBAR-PERM-RACE-20261127 第二批】冷启动回填也会触发本回调: 页面未初始化时跳过, 避免误踢/双拉。
    if (!this._loadedOnce) return
    if (!hasPermission('approval:view')) {
      wx.showToast({ title: '没有审批查看权限', icon: 'none' })
      setTimeout(() => wx.navigateBack(), 300)
      return
    }
    this.applyPermissionState()
    this.loadDetail()
  },

  onLoad(options) {
    if (!requireLogin()) return
    return whenPermissionsReady(() => {
      if (!getApp().globalData.demoMode && !hasPermission('approval:view')) {
        wx.showToast({ title: '没有审批查看权限', icon: 'none' })
        setTimeout(() => wx.navigateBack(), 500)
        return
      }
      this.setApprovalData({ id: options.id || '' })
      this.applyPermissionState()
      this.loadDetail()
      this._loadedOnce = true
    })
  },
  loadDetail() {
    this.setApprovalData({ loading: true })
    if (getApp().globalData.demoMode) {
      const item = approvalRecords.find((row) => String(row.id) === String(this.data.id)) || approvalRecords[0]
      this.setApprovalData({ approval: normalize(item), loading: false })
      return Promise.resolve()
    }
    return getApprovalDetail(this.data.id).then((detail) => this.setApprovalData({ approval: normalize({ ...(detail.approval || detail), nodes: detail.nodes || [] }) })).catch((error) => showError(error, '详情加载失败')).finally(() => this.setApprovalData({ loading: false }))
  },
  onCommentInput(e) { this.setData({ comment: e.detail.value }) },
  action(type) {
    const { approval } = this.data
    if (this.data.submitting) return
    if (!approval || !pendingStatus(approval.status) || (type === 'approve' ? !this.data.canApprove : !this.data.canReject)) return
    if (type === 'reject' && !this.data.comment.trim()) return wx.showToast({ title: '请填写驳回原因', icon: 'none' })
    if (getApp().globalData.demoMode) {
      const status = type === 'approve' ? 'approved' : 'rejected'
      this.setApprovalData({ approval: normalize({ ...approval, status }) })
      wx.showToast({ title: type === 'approve' ? '已通过' : '已驳回', icon: 'success' })
      return
    }
    this.setData({ submitting: true })
    const request = type === 'approve' ? approveApproval : rejectApproval
    // 【P2 修复 2026-11-02】通过时空意见传空串(原回退'移动端处理'文案, 时间线里显示误导); 驳回仍强制原因(上方校验)
    request(approval.id, { comment: this.data.comment.trim() }).then(() => {
      wx.showToast({ title: type === 'approve' ? '已通过' : '已驳回', icon: 'success' })
      setTimeout(() => wx.navigateBack(), 500)
    }).catch((error) => showError(error, '处理失败')).finally(() => this.setData({ submitting: false }))
  },
  approve() {
    const approval = this.data.approval
    if (!approval || !pendingStatus(approval.status) || !this.data.canApprove) return
    if (approval.type === 'extend') return this.openExtendApprove()
    return this.action('approve')
  },
  reject() { this.action('reject') },

  openExtendApprove() {
    const approval = this.data.approval
    if (!approval || !this.data.canApprove || this.data.submitting) return
    if (!pendingStatus(approval.status)) return
    const days = approval.extendDays != null ? approval.extendDays : 360
    this.setData({ extendVisible: true, extendDays: String(days), extendComment: '同意' })
  },
  onExtendDaysInput(e) { this.setData({ extendDays: e.detail.value }) },
  onExtendCommentInput(e) { this.setData({ extendComment: e.detail.value }) },
  closeExtend() {
    if (this.data.submitting) return
    this.setData({ extendVisible: false })
  },
  confirmExtendApprove() {
    const approval = this.data.approval
    if (!approval || !this.data.canApprove || this.data.submitting) return Promise.resolve()
    const days = Number(this.data.extendDays)
    if (!Number.isInteger(days) || days < 1 || days > 3650) {
      wx.showToast({ title: '延期天数须在 1~3650 天之间', icon: 'none' })
      return Promise.resolve()
    }
    const comment = (this.data.extendComment || '').trim()
    if (!comment) {
      wx.showToast({ title: '请填写审批意见', icon: 'none' })
      return Promise.resolve()
    }
    if (getApp().globalData.demoMode) {
      this.setApprovalData({ approval: normalize({ ...approval, status: 'approved' }) })
      this.setData({ extendVisible: false })
      wx.showToast({ title: '审批通过', icon: 'success' })
      return Promise.resolve()
    }
    this.setData({ submitting: true })
    return approveApproval(approval.id, { comment, extendDays: String(days) }).then(() => {
      wx.showToast({ title: '审批通过', icon: 'success' })
      this.setData({ extendVisible: false })
      setTimeout(() => wx.navigateBack(), 500)
    }).catch((error) => showError(error, '处理失败')).finally(() => this.setData({ submitting: false }))
  },

  openTransfer(e) {
    const nodeId = e.currentTarget.dataset.id
    const approval = this.data.approval
    if (!approval || !this.data.canTransfer || nodeId == null) return Promise.resolve()
    const node = (approval.nodes || []).find((item) => String(item.id) === String(nodeId))
    if (!node || !nodePending(node.status)) return Promise.resolve()
    const finish = (users) => {
      const list = (Array.isArray(users) ? users : [])
        .filter((u) => u && u.id != null)
        .map((u) => ({ id: u.id, realName: u.realName || u.username || `用户#${u.id}`, username: u.username || '' }))
      this.setData({
        transferVisible: true,
        transferNode: node,
        transferNodeText: `${node.nodeOrder || '-'}. ${node.approverName || '审批人'}`,
        transferUsers: list,
        transferKeyword: '',
        filteredTransferUsers: list,
        transferTargetId: null,
        transferTargetText: ''
      })
    }
    if (getApp().globalData.demoMode) {
      finish([{ id: 1, realName: '张三', username: 'zhangsan' }, { id: 2, realName: '李四', username: 'lisi' }])
      return Promise.resolve()
    }
    return getCustomerSimpleUsers().then(finish).catch((error) => showError(error, '审批人列表加载失败'))
  },
  onTransferKeywordInput(e) {
    const keyword = (e.detail.value || '').trim()
    const list = keyword
      ? this.data.transferUsers.filter((u) => String(u.realName || '').indexOf(keyword) >= 0 || String(u.username || '').indexOf(keyword) >= 0)
      : this.data.transferUsers
    this.setData({ transferKeyword: keyword, filteredTransferUsers: list })
  },
  selectTransferTarget(e) {
    const user = this.data.filteredTransferUsers[Number(e.currentTarget.dataset.index)]
    if (!user || this.data.transferSubmitting) return
    this.setData({ transferTargetId: user.id, transferTargetText: user.realName })
  },
  closeTransfer() {
    if (this.data.transferSubmitting) return
    this.setData({ transferVisible: false, transferNode: null, transferNodeText: '', transferUsers: [], filteredTransferUsers: [], transferTargetId: null, transferTargetText: '' })
  },
  confirmTransfer() {
    const approval = this.data.approval
    const node = this.data.transferNode
    if (!approval || !node || !this.data.canTransfer || this.data.transferSubmitting) return Promise.resolve()
    if (this.data.transferTargetId == null || this.data.transferTargetId === '') {
      wx.showToast({ title: '请选择新的审批人', icon: 'none' })
      return Promise.resolve()
    }
    if (getApp().globalData.demoMode) {
      const nodes = (approval.nodes || []).map((item) => String(item.id) === String(node.id)
        ? normalizeApprovalNode({ ...item, approverId: this.data.transferTargetId, approverName: this.data.transferTargetText })
        : item)
      this.setApprovalData({ approval: { ...approval, nodes } })
      this.setData({ transferVisible: false, transferNode: null, transferNodeText: '', transferUsers: [], filteredTransferUsers: [], transferTargetId: null, transferTargetText: '' })
      wx.showToast({ title: '已转交', icon: 'success' })
      return Promise.resolve()
    }
    this.setData({ transferSubmitting: true })
    return transferApprovalNode(approval.id, node.id, Number(this.data.transferTargetId)).then(() => {
      wx.showToast({ title: '已转交', icon: 'success' })
      this.setData({ transferVisible: false, transferNode: null, transferNodeText: '', transferUsers: [], filteredTransferUsers: [], transferTargetId: null, transferTargetText: '' })
      return this.loadDetail()
    }).catch((error) => showError(error, '转交失败')).finally(() => this.setData({ transferSubmitting: false }))
  },
  openCustomer() {
    const approval = this.data.approval
    if (!approval || !approval.customerId) return wx.showToast({ title: '未关联客户', icon: 'none' })
    wx.navigateTo({ url: `/pages/customer/detail/index?id=${approval.customerId}&from=approval` })
  },
  goBack() { wx.navigateBack() },
  noop() {}
})
