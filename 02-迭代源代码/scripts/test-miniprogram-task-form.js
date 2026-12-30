#!/usr/bin/env node
// 小程序任务页新建/编辑（2026-12-30 双端对齐 Phase 3.1）：
// task:manage 控制入口与提交；创建/编辑载荷与 PC 一致；校验、防重复提交、撤权关闭表单。

const assert = require('node:assert/strict')

const calls = []
const users = [
  { id: 7, realName: '测试员', username: 'tester' },
  { id: 8, realName: '李四', username: 'lisi' }
]
let nextError = null

function stub(modulePath, names) {
  const abs = require.resolve(modulePath)
  const exports = {}
  for (const name of names) {
    exports[name] = (...args) => {
      calls.push({ name, args })
      if (name === 'getCustomerSimpleUsers') return Promise.resolve(users)
      if (nextError) {
        const error = nextError
        nextError = null
        return Promise.reject(error)
      }
      if (name === 'getTaskStatistics') return Promise.resolve({ pending: 0, todayDue: 0, overdue: 0, completedThisMonth: 0 })
      if (name === 'getTaskList') return Promise.resolve({ records: [], total: 0 })
      return Promise.resolve({ id: 99 })
    }
  }
  require.cache[abs] = { id: abs, filename: abs, loaded: true, exports }
}

stub('../aigicrm-miniprogram/api/task.js', ['getTaskList', 'getTaskStatistics', 'createTask', 'updateTask', 'completeTask', 'cancelTask', 'transferTask'])
stub('../aigicrm-miniprogram/api/customer.js', ['getCustomerSimpleUsers'])

const globalData = {
  demoMode: false,
  permissionsLoaded: true,
  permissions: [],
  currentUser: { id: 7, roles: [], username: 'tester', realName: '测试员' },
  apiBaseUrl: ''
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
  navigateBack: () => {},
  navigateTo: () => {}
}

let pageConfig = null
global.Page = (config) => { pageConfig = config }
require('../aigicrm-miniprogram/pages/task/index.js')

function newPage(permissions, tasks = []) {
  globalData.permissions = permissions
  globalData.permissionsLoaded = true
  const page = Object.create(pageConfig)
  page.data = JSON.parse(JSON.stringify(pageConfig.data))
  page.setData = function (patch) { Object.assign(this.data, patch) }
  page.data.canManage = permissions.includes('task:manage')
  page.data.tasks = tasks
  page.data.total = tasks.length
  return page
}

async function main() {
  // 1) 无 task:manage：不打开表单、不能提交
  calls.length = 0
  const viewer = newPage(['task:view'])
  await viewer.openCreate()
  assert.equal(viewer.data.formVisible, false, '无 task:manage 不能打开新建表单')
  viewer.setData({ formTitle: 'x', formAssigneeId: 8 })
  await viewer.submitForm()
  assert.equal(calls.some((c) => c.name === 'createTask' || c.name === 'updateTask'), false)

  // 2) 新建：默认责任人为当前用户，可选择他人；载荷与 PC 对齐
  calls.length = 0
  const creator = newPage(['task:view', 'task:manage'])
  await creator.openCreate()
  assert.equal(creator.data.formVisible, true)
  assert.equal(creator.data.formAssigneeId, 7, '新建默认责任人为当前用户')
  assert.equal(creator.data.formAssigneeText, '测试员')
  creator.onFormTitleInput({ detail: { value: '  提交方案  ' } })
  creator.onFormDetailInput({ detail: { value: '补充说明' } })
  creator.onFormDueDateChange({ detail: { value: '2026-12-31' } })
  creator.onFormAssigneeInput({ detail: { value: '李四' } })
  assert.equal(creator.data.filteredFormAssignees.length, 1)
  creator.selectFormAssignee({ currentTarget: { dataset: { index: 0 } } })
  assert.equal(creator.data.formAssigneeId, 8)
  await creator.submitForm()
  const createCall = calls.find((c) => c.name === 'createTask')
  assert.ok(createCall, '创建调用 createTask')
  assert.deepEqual(createCall.args[0], { title: '提交方案', detail: '补充说明', assigneeId: 8, dueDate: '2026-12-31' })
  assert.ok(calls.some((c) => c.name === 'getTaskList'), '创建成功后刷新列表')
  assert.equal(creator.data.formVisible, false)

  // 3) 标题/责任人校验；空标题不发请求
  calls.length = 0
  const validator = newPage(['task:view', 'task:manage'])
  await validator.openCreate()
  validator.onFormTitleInput({ detail: { value: '   ' } })
  await validator.submitForm()
  assert.equal(calls.some((c) => c.name === 'createTask'), false, '空标题不提交')
  validator.onFormTitleInput({ detail: { value: '标题' } })
  validator.setData({ formAssigneeId: null })
  await validator.submitForm()
  assert.equal(calls.some((c) => c.name === 'createTask'), false, '无责任人不提交')

  // 4) 编辑：仅 pending 可编辑；载荷带任务 id；旧响应错误恢复可提交
  calls.length = 0
  const task = { id: 31, title: '旧标题', detail: '旧说明', assigneeId: 8, assigneeName: '李四', dueDate: '2026-12-20', status: 'pending' }
  const doneTask = { id: 32, title: '已完成', status: 'completed' }
  const editor = newPage(['task:view', 'task:manage'], [task, doneTask])
  await editor.openEdit({ currentTarget: { dataset: { index: 1 } } })
  assert.equal(editor.data.formVisible, false, '已完成任务不可编辑')
  await editor.openEdit({ currentTarget: { dataset: { index: 0 } } })
  assert.equal(editor.data.formMode, 'edit')
  assert.equal(editor.data.editingId, 31)
  assert.equal(editor.data.formTitle, '旧标题')
  assert.equal(editor.data.formDueDate, '2026-12-20')
  editor.onFormTitleInput({ detail: { value: '新标题' } })
  nextError = new Error('更新失败')
  await editor.submitForm()
  assert.equal(editor.data.submitting, false, '失败后恢复可提交')
  assert.equal(editor.data.formVisible, true, '失败保留表单')
  await editor.submitForm()
  const updateCall = calls.filter((c) => c.name === 'updateTask').pop()
  assert.ok(updateCall, '编辑调用 updateTask')
  assert.equal(updateCall.args[0], 31)
  assert.deepEqual(updateCall.args[1], { title: '新标题', detail: '旧说明', assigneeId: 8, dueDate: '2026-12-20' })

  // 5) 防重复提交
  calls.length = 0
  const busy = newPage(['task:view', 'task:manage'])
  await busy.openCreate()
  busy.onFormTitleInput({ detail: { value: '并发' } })
  busy.setData({ submitting: true })
  await busy.submitForm()
  assert.equal(calls.some((c) => c.name === 'createTask'), false, '提交中再次点击不重复发请求')

  // 6) 表单打开期间收回 task:manage：关闭表单且不能再提交
  calls.length = 0
  const revoked = newPage(['task:view', 'task:manage'])
  await revoked.openCreate()
  revoked.onFormTitleInput({ detail: { value: '将被撤权' } })
  globalData.permissions = ['task:view']
  revoked._loadedOnce = true
  revoked.onPermissionChanged()
  assert.equal(revoked.data.canManage, false)
  assert.equal(revoked.data.formVisible, false, '撤权后关闭表单')
  await revoked.submitForm()
  assert.equal(calls.some((c) => c.name === 'createTask'), false, '撤权后不能提交')

  console.log('PASS: mobile task create/edit follows task:manage and PC payload contract')
}

main().catch((error) => {
  console.error(error)
  process.exit(1)
})
