const { requireLogin, hasPermission } = require('../../utils/auth')
const { whenPermissionsReady } = require('../../utils/permission-ready')
const { showError } = require('../../utils/feedback')
const { getTaskList, getTaskStatistics, createTask, updateTask, completeTask, cancelTask, transferTask } = require('../../api/task')
const { getCustomerSimpleUsers } = require('../../api/customer')

const STATUS_TABS = [
  { key: '', label: '全部' },
  { key: 'pending', label: '待办' },
  { key: 'completed', label: '已完成' },
  { key: 'cancelled', label: '已取消' }
]

function normalizeUserList(users, currentUser) {
  const list = (Array.isArray(users) ? users : [])
    .filter((u) => u && u.id != null)
    .map((u) => ({
      id: u.id,
      realName: u.realName || u.username || `用户#${u.id}`,
      username: u.username || ''
    }))
  if (currentUser && currentUser.id != null && !list.some((u) => String(u.id) === String(currentUser.id))) {
    list.unshift({
      id: currentUser.id,
      realName: currentUser.realName || currentUser.username || '我',
      username: currentUser.username || ''
    })
  }
  return list
}

function filterUsers(list, keyword) {
  const key = String(keyword || '').trim()
  if (!key) return list
  return list.filter((u) => String(u.realName || '').indexOf(key) >= 0 || String(u.username || '').indexOf(key) >= 0)
}

Page({
  data: {
    tabs: STATUS_TABS,
    status: '',
    overdueOnly: false,
    tasks: [],
    total: 0,
    page: 1,
    pageSize: 10,
    loading: false,
    stats: { pending: 0, todayDue: 0, overdue: 0, completedThisMonth: 0 },
    canManage: false,
    actionVisible: false,
    actionType: '',
    actionTask: null,
    actionTitle: '',
    actionPlaceholder: '',
    actionText: '',
    submitting: false,
    transferVisible: false,
    assignees: [],
    assigneeKeyword: '',
    filteredAssignees: [],
    formVisible: false,
    formMode: 'create',
    editingId: null,
    formTitle: '',
    formDetail: '',
    formAssigneeId: null,
    formAssigneeText: '',
    formDueDate: '',
    formDueDateText: '选择截止日期（可选）',
    formAssigneeKeyword: '',
    formAssignees: [],
    filteredFormAssignees: []
  },

  onLoad() {
    if (!requireLogin()) return
    return whenPermissionsReady(() => {
      if (!hasPermission('task:view')) {
        wx.showToast({ title: '没有任务查看权限', icon: 'none' })
        setTimeout(() => wx.navigateBack(), 300)
        return
      }
      this.setData({ canManage: hasPermission('task:manage') })
      this.loadStats()
      this.loadList(true)
      this._loadedOnce = true
    })
  },

  onShow() {
    return whenPermissionsReady(() => {
      if (!getApp().globalData.demoMode && !hasPermission('task:view') && this.data.tasks.length) {
        wx.showToast({ title: '没有任务查看权限', icon: 'none' })
        setTimeout(() => wx.navigateBack(), 300)
        return
      }
      const canManage = hasPermission('task:manage')
      this.setData({ canManage })
      if (!canManage && this.data.formVisible) this.forceCloseForm()
    })
  },

  onPermissionChanged() {
    // 【BUG-MP-TABBAR-PERM-RACE-20261127 第二批】冷启动回填也会触发本回调: 页面未初始化时交给 onLoad 统一取数, 避免双拉。
    if (!this._loadedOnce) return
    if (!hasPermission('task:view')) {
      wx.showToast({ title: '没有任务查看权限', icon: 'none' })
      setTimeout(() => wx.navigateBack(), 300)
      return
    }
    const canManage = hasPermission('task:manage')
    this.setData({ canManage })
    if (!canManage && this.data.formVisible) this.forceCloseForm()
    this.loadStats()
    this.loadList(true)
  },

  onPullDownRefresh() {
    Promise.all([this.loadStats(), this.loadList(true)]).finally(() => wx.stopPullDownRefresh())
  },

  onReachBottom() {
    if (this.data.loading || this.data.tasks.length >= this.data.total) return
    this.loadList(false)
  },

  onTabTap(e) {
    const status = e.currentTarget.dataset.key || ''
    if (status === this.data.status) return
    this.setData({ status })
    this.loadList(true)
  },

  toggleOverdue() {
    this.setData({ overdueOnly: !this.data.overdueOnly })
    this.loadList(true)
  },

  loadStats() {
    return getTaskStatistics().then((res) => {
      this.setData({ stats: res || {} })
    }).catch((err) => {
      showError(err, '任务统计加载失败')
    })
  },

  loadList(reset) {
    const page = reset ? 1 : this.data.page
    const params = { current: page, size: this.data.pageSize }
    if (this.data.status) params.status = this.data.status
    if (this.data.overdueOnly) params.overdue = true
    // 【2026-12-29 P2】请求序号守卫：快切 tab/筛选时丢弃过期响应，防旧列表覆盖当前页
    const seq = (this._taskListSeq = (this._taskListSeq || 0) + 1)
    this.setData({ loading: true })
    return getTaskList(params).then((res) => {
      if (seq !== this._taskListSeq) return
      const data = res || {}
      const records = data.records || []
      this.setData({
        tasks: reset ? records : this.data.tasks.concat(records),
        total: Number(data.total) || 0,
        page: page + 1,
        loading: false
      })
    }).catch((err) => {
      if (seq !== this._taskListSeq) return
      this.setData({ loading: false })
      showError(err, '任务列表加载失败')
    })
  },

  forceCloseForm() {
    this.setData({
      formVisible: false,
      formMode: 'create',
      editingId: null,
      formTitle: '',
      formDetail: '',
      formAssigneeId: null,
      formAssigneeText: '',
      formDueDate: '',
      formDueDateText: '选择截止日期（可选）',
      formAssigneeKeyword: '',
      formAssignees: [],
      filteredFormAssignees: []
    })
  },

  loadFormAssignees(preselectId) {
    const currentUser = getApp().globalData.currentUser || {}
    const finish = (users) => {
      const list = normalizeUserList(users, currentUser)
      const selectedId = preselectId != null ? preselectId : this.data.formAssigneeId
      const selected = list.find((u) => String(u.id) === String(selectedId))
      this.setData({
        formAssignees: list,
        filteredFormAssignees: filterUsers(list, this.data.formAssigneeKeyword),
        formAssigneeId: selected ? selected.id : (selectedId != null ? selectedId : null),
        formAssigneeText: selected ? selected.realName : this.data.formAssigneeText
      })
    }
    if (getApp().globalData.demoMode) {
      finish([
        { id: 1, realName: '张三', username: 'zhangsan' },
        { id: 2, realName: '李四', username: 'lisi' }
      ])
      return Promise.resolve()
    }
    return getCustomerSimpleUsers().then(finish).catch((err) => {
      showError(err, '责任人列表加载失败')
      finish([])
    })
  },

  openCreate() {
    if (!this.data.canManage) return
    const currentUser = getApp().globalData.currentUser || {}
    const assigneeId = currentUser.id != null ? currentUser.id : null
    this.setData({
      formVisible: true,
      formMode: 'create',
      editingId: null,
      formTitle: '',
      formDetail: '',
      formAssigneeId: assigneeId,
      formAssigneeText: assigneeId != null ? (currentUser.realName || currentUser.username || '我') : '',
      formDueDate: '',
      formDueDateText: '选择截止日期（可选）',
      formAssigneeKeyword: '',
      formAssignees: [],
      filteredFormAssignees: []
    })
    return this.loadFormAssignees(assigneeId)
  },

  openEdit(e) {
    if (!this.data.canManage) return Promise.resolve()
    const task = this.data.tasks[Number(e.currentTarget.dataset.index)]
    if (!task || task.status !== 'pending') return Promise.resolve()
    this.setData({
      formVisible: true,
      formMode: 'edit',
      editingId: task.id,
      formTitle: task.title || '',
      formDetail: task.detail || '',
      formAssigneeId: task.assigneeId != null ? task.assigneeId : null,
      formAssigneeText: task.assigneeName || '',
      formDueDate: task.dueDate || '',
      formDueDateText: task.dueDate || '选择截止日期（可选）',
      formAssigneeKeyword: '',
      formAssignees: [],
      filteredFormAssignees: []
    })
    return this.loadFormAssignees(task.assigneeId)
  },

  onFormTitleInput(e) { this.setData({ formTitle: e.detail.value }) },
  onFormDetailInput(e) { this.setData({ formDetail: e.detail.value }) },
  onFormDueDateChange(e) {
    const value = e.detail.value || ''
    this.setData({ formDueDate: value, formDueDateText: value || '选择截止日期（可选）' })
  },
  onFormAssigneeInput(e) {
    const keyword = (e.detail.value || '').trim()
    this.setData({ formAssigneeKeyword: keyword, filteredFormAssignees: filterUsers(this.data.formAssignees, keyword) })
  },
  selectFormAssignee(e) {
    const user = this.data.filteredFormAssignees[Number(e.currentTarget.dataset.index)]
    if (!user || this.data.submitting) return
    this.setData({ formAssigneeId: user.id, formAssigneeText: user.realName })
  },
  closeForm() {
    if (this.data.submitting) return
    this.forceCloseForm()
  },
  submitForm() {
    if (!this.data.canManage || this.data.submitting) return Promise.resolve()
    const title = (this.data.formTitle || '').trim()
    if (!title) {
      wx.showToast({ title: '请填写任务标题', icon: 'none' })
      return Promise.resolve()
    }
    if (this.data.formAssigneeId == null || this.data.formAssigneeId === '') {
      wx.showToast({ title: '请选择责任人', icon: 'none' })
      return Promise.resolve()
    }
    const payload = {
      title,
      detail: this.data.formDetail || '',
      assigneeId: Number(this.data.formAssigneeId),
      dueDate: this.data.formDueDate || null
    }
    const editingId = this.data.editingId
    if (getApp().globalData.demoMode) {
      if (editingId) {
        const tasks = this.data.tasks.map((item) => String(item.id) === String(editingId)
          ? { ...item, title: payload.title, detail: payload.detail, assigneeId: payload.assigneeId, assigneeName: this.data.formAssigneeText, dueDate: payload.dueDate || '' }
          : item)
        this.setData({ tasks })
        wx.showToast({ title: '任务已更新', icon: 'success' })
      } else {
        const newTask = {
          id: `demo-${Date.now()}`,
          title: payload.title,
          detail: payload.detail,
          assigneeId: payload.assigneeId,
          assigneeName: this.data.formAssigneeText,
          dueDate: payload.dueDate || '',
          status: 'pending'
        }
        this.setData({ tasks: [newTask, ...this.data.tasks], total: this.data.total + 1 })
        wx.showToast({ title: '任务已创建', icon: 'success' })
      }
      this.forceCloseForm()
      return Promise.resolve()
    }
    this.setData({ submitting: true })
    const action = editingId ? updateTask(editingId, payload) : createTask(payload)
    return action.then(() => {
      wx.showToast({ title: editingId ? '任务已更新' : '任务已创建', icon: 'success' })
      this.setData({ submitting: false })
      this.forceCloseForm()
      this.loadStats()
      this.loadList(true)
    }).catch((err) => {
      this.setData({ submitting: false })
      showError(err, editingId ? '任务更新失败' : '任务创建失败')
    })
  },

  openComplete(e) {
    if (!this.data.canManage) return
    const task = this.data.tasks[Number(e.currentTarget.dataset.index)]
    if (!task) return
    this.setData({
      actionVisible: true, actionType: 'complete', actionTask: task,
      actionTitle: '完成任务', actionPlaceholder: '完成结果（必填，不是简单勾掉）', actionText: ''
    })
  },

  openCancel(e) {
    if (!this.data.canManage) return
    const task = this.data.tasks[Number(e.currentTarget.dataset.index)]
    if (!task) return
    this.setData({
      actionVisible: true, actionType: 'cancel', actionTask: task,
      actionTitle: '取消任务', actionPlaceholder: '取消原因（必填）', actionText: ''
    })
  },

  onActionInput(e) { this.setData({ actionText: e.detail.value }) },

  closeAction() {
    if (this.data.submitting) return
    this.setData({ actionVisible: false, actionTask: null, actionText: '' })
  },

  submitAction() {
    const text = (this.data.actionText || '').trim()
    const task = this.data.actionTask
    if (!task || !text) {
      wx.showToast({ title: this.data.actionType === 'complete' ? '请填写完成结果' : '请填写取消原因', icon: 'none' })
      return
    }
    if (this.data.submitting) return
    this.setData({ submitting: true })
    const action = this.data.actionType === 'complete'
      ? completeTask(task.id, text)
      : cancelTask(task.id, text)
    action.then(() => {
      wx.showToast({ title: this.data.actionType === 'complete' ? '已完成' : '已取消', icon: 'success' })
      this.setData({ actionVisible: false, actionTask: null, actionText: '', submitting: false })
      this.loadStats()
      this.loadList(true)
    }).catch((err) => {
      this.setData({ submitting: false })
      showError(err, '操作失败')
    })
  },

  openTransfer(e) {
    if (!this.data.canManage) return
    const task = this.data.tasks[Number(e.currentTarget.dataset.index)]
    if (!task) return
    getCustomerSimpleUsers().then((users) => {
      const list = (Array.isArray(users) ? users : []).filter((u) => u && u.id != null && String(u.id) !== String(task.assigneeId))
      this.setData({
        actionTask: task, transferVisible: true, assignees: list,
        assigneeKeyword: '', filteredAssignees: list
      })
    }).catch((err) => showError(err, '责任人列表加载失败'))
  },

  onAssigneeInput(e) {
    const keyword = (e.detail.value || '').trim()
    const list = keyword
      ? this.data.assignees.filter((u) => String(u.realName || u.username || '').indexOf(keyword) >= 0)
      : this.data.assignees
    this.setData({ assigneeKeyword: keyword, filteredAssignees: list })
  },

  closeTransfer() {
    if (this.data.submitting) return
    this.setData({ transferVisible: false, actionTask: null, assignees: [], filteredAssignees: [] })
  },

  selectAssignee(e) {
    const task = this.data.actionTask
    const assignee = this.data.filteredAssignees[Number(e.currentTarget.dataset.index)]
    if (!task || !assignee || this.data.submitting) return
    this.setData({ submitting: true })
    transferTask(task.id, assignee.id).then(() => {
      wx.showToast({ title: '已转交', icon: 'success' })
      this.setData({ transferVisible: false, actionTask: null, filteredAssignees: [], submitting: false })
      this.loadStats()
      this.loadList(true)
    }).catch((err) => {
      this.setData({ submitting: false })
      showError(err, '转交失败')
    })
  },

  noop() {}
})
