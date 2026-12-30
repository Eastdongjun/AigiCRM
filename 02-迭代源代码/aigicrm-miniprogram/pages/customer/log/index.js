const { addCustomerLog } = require('../../../api/customer')
const { hasPermission, requireLogin } = require('../../../utils/auth')
const { whenPermissionsReady } = require('../../../utils/permission-ready')
const { showError } = require('../../../utils/feedback')
// 【D24 2026-10-04】返回兜底逻辑收敛到组内 shared(各表单共用同一份)
const { navigateBackWithFallback } = require('../shared')

const MAX_CONTENT_LENGTH = 1000
// 【CUSTOMER-LOG-TASK-TX-DELTA-20261216 · DEC-AIGICRM-036】任务标题的长度上限：biz_task.title 是 VARCHAR(200)
const MAX_TASK_TITLE_LENGTH = 200

/** 今天的日期(本机时区)，给日期选择器当最早可选的那天：计划时间不能早于今天（后端也校验） */
function today() {
  const d = new Date()
  const month = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${d.getFullYear()}-${month}-${day}`
}

/** 提交按钮上的字：保存中 / 勾了任务 / 只记日志 */
function submitTextOf(saving, generateTask) {
  if (saving) return '保存中...'
  return generateTask ? '记录并建任务' : '保存记录'
}

function buildLogFormView(data) {
  const content = data.content || ''
  const generateTask = Boolean(data.generateTask)
  const dueDate = data.taskDueDate || ''
  return {
    contentValue: content,
    contentMaxLength: MAX_CONTENT_LENGTH,
    placeholder: '请输入跟进内容，例如：已完成方案沟通，下一步确认商务条款',
    counterText: `${content.length} / ${MAX_CONTENT_LENGTH}`,
    submitText: submitTextOf(data.saving, generateTask),
    submitLoading: Boolean(data.saving),
    cancelText: '取消记录',
    cancelDisabled: Boolean(data.saving),
    // 【CUSTOMER-LOG-TASK-TX-DELTA-20261216 · DEC-AIGICRM-036】生成下一步任务：有「任务管理」码才显示（和电脑端同一个码）。
    // 这是小程序上第一个能建任务的入口：日志和任务一次请求，后端在同一事务里落库
    showTaskSection: Boolean(data.canCreateTask),
    generateTask,
    taskTitleValue: data.taskTitle || '',
    taskTitleMaxLength: MAX_TASK_TITLE_LENGTH,
    taskTitlePlaceholder: '任务标题，如：提交选型方案',
    taskDueValue: dueDate,
    taskDueStart: today(),
    taskDueText: dueDate || '计划日期（可不填）'
  }
}

Page({
  data: {
    id: '',
    content: '',
    saving: false,
    canCreateTask: false,
    generateTask: false,
    taskTitle: '',
    taskDueDate: '',
    logFormView: buildLogFormView({ content: '', saving: false })
  },
  onPermissionChanged() {
    if (getApp().globalData.demoMode) return
    // 【BUG-MP-TABBAR-PERM-RACE-20261127 第二批】冷启动回填也会触发本回调: 页面未初始化时跳过, 避免误踢/双拉。
    if (!this._loadedOnce) return
    if (!hasPermission('customer:view') || !hasPermission('customer:edit')) {
      wx.showToast({ title: '没有跟进记录权限', icon: 'none' })
      setTimeout(() => wx.navigateBack(), 300)
      return
    }
    // 权限一变，「生成下一步任务」显不显示跟着变；码没了就把勾选一并取消——否则带着任务提交会被后端拒，
    // 而勾选框已经看不到、没法取消
    const canCreateTask = hasPermission('task:manage')
    this.applyState({ canCreateTask, generateTask: canCreateTask && this.data.generateTask })
  },

  onLoad(options) {
    if (!requireLogin()) return
    return whenPermissionsReady(() => {
      if (!getApp().globalData.demoMode && (!hasPermission('customer:view') || !hasPermission('customer:edit'))) {
        wx.showToast({ title: '没有跟进记录权限', icon: 'none' })
        wx.navigateBack()
        return
      }
      this.applyState({ id: options.id || '', canCreateTask: hasPermission('task:manage') })
      this._loadedOnce = true
    })
  },
  applyState(patch, callback) {
    const next = { ...this.data, ...patch }
    this.setData({ ...patch, logFormView: buildLogFormView(next) }, callback)
  },
  onContentInput(e) { this.applyState({ content: e.detail.value }) },
  onGenerateTaskChange(e) { this.applyState({ generateTask: (e.detail.value || []).length > 0 }) },
  onTaskTitleInput(e) { this.applyState({ taskTitle: e.detail.value }) },
  onTaskDueChange(e) { this.applyState({ taskDueDate: e.detail.value || '' }) },
  submit() {
    const content = this.data.content.trim()
    if (!content || this.data.saving) return wx.showToast({ title: '请填写跟进内容', icon: 'none' })
    const taskTitle = (this.data.taskTitle || '').trim()
    const wantsTask = Boolean(this.data.canCreateTask && this.data.generateTask)
    if (wantsTask && !taskTitle) return wx.showToast({ title: '请填写任务标题', icon: 'none' })
    this.applyState({ saving: true })
    // 【CUSTOMER-LOG-TASK-TX-DELTA-20261216 · DEC-AIGICRM-036】勾了任务：日志和任务一次请求，后端同一事务里落库——
    // 任一步失败整单不落，内容留在表单里、提示一次，重试不会重复写日志。责任人不传就是当前登录人
    const task = wantsTask ? { title: taskTitle, dueDate: this.data.taskDueDate || undefined } : null
    const body = task ? { content, task } : { content }
    const action = getApp().globalData.demoMode ? Promise.resolve() : addCustomerLog(this.data.id, body)
    action.then(() => {
      wx.showToast({ title: task ? '已记录，任务已创建' : '已记录', icon: 'success' })
      setTimeout(() => wx.navigateBack(), 500)
    }).catch((error) => showError(error, '记录失败')).finally(() => this.applyState({ saving: false }))
  },
  goBack() {
    if (this.data.saving) return
    navigateBackWithFallback(`/pages/customer/detail/index?id=${this.data.id}`)
  }
})
