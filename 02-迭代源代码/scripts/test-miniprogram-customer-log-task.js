#!/usr/bin/env node
// 小程序「新增跟进记录」页：生成下一步任务（2026-12-16, CUSTOMER-LOG-TASK-TX-DELTA-20261216 · DEC-AIGICRM-036）。
// 在 node 下加载 pages/customer/log/index.js（接口模块换成假的，记下每次调用），钉住：
// 1) 「生成下一步任务」只对有「任务管理」码的人显示；
// 2) 填到一半这个码被收回：勾选自动取消，提交时不带任务；
// 3) 勾了任务：一次请求，请求体是 { content, task: { title, dueDate } }，责任人不传（后端默认当前登录人），成功提示「已记录，任务已创建」；
// 4) 没勾：请求体只有 content，和原来一样；
// 5) 勾了但没填任务标题：不发请求、提示一次；
// 6) 后端拒了：内容、任务标题、计划日期都留在表单里，提示一次，按钮恢复可点。

const assert = require('node:assert/strict')

const apiPath = require.resolve('../aigicrm-miniprogram/api/customer.js')
const calls = []
let nextResult = () => Promise.resolve({ code: 200 })
require.cache[apiPath] = {
  id: apiPath, filename: apiPath, loaded: true,
  exports: { addCustomerLog: (id, body) => { calls.push({ id, body }); return nextResult() } },
}

const toasts = []
/** 当前登录人的权限码（每条用例自己给；页面里的 hasPermission 读的是 globalData.permissions） */
let permissions = []
global.wx = {
  request: () => {},
  getStorageSync: () => 'tok',
  setStorageSync: () => {},
  removeStorageSync: () => {},
  showToast: (opts) => { toasts.push(opts.title) },
  showModal: () => {},
  navigateBack: () => {},
  navigateTo: () => {},
  redirectTo: () => {},
  switchTab: () => {}
}
global.getApp = () => ({
  globalData: {
    demoMode: false, apiBaseUrl: '', permissionsLoaded: true, permissions,
    currentUser: { id: 7, roles: [], username: 'someone', permissions }
  }
})

let pageConfig = null
global.Page = (config) => { pageConfig = config }
require('../aigicrm-miniprogram/pages/customer/log/index.js')
assert.ok(pageConfig, 'log page config captured')

function newPage(permissionCodes) {
  permissions = permissionCodes
  const page = Object.create(pageConfig)
  page.data = JSON.parse(JSON.stringify(pageConfig.data))
  page.setData = function (patch) { Object.assign(this.data, patch) }
  page.applyState({ id: '501', canCreateTask: permissionCodes.includes('task:manage') })
  return page
}

const tick = () => new Promise((resolve) => setTimeout(resolve, 0))

async function main() {
  // --- 1) 只有「任务管理」码的人看得到「生成下一步任务」 ---
  const withCode = newPage(['customer:view', 'customer:edit', 'task:manage'])
  assert.equal(withCode.data.logFormView.showTaskSection, true, '有任务管理码：显示任务那一块')
  const without = newPage(['customer:view', 'customer:edit'])
  assert.equal(without.data.logFormView.showTaskSection, false, '没有任务管理码：不显示任务那一块')

  // --- 2) 填到一半「任务管理」码被收回：勾选自动取消，提交时不带任务（后端不会 403 把表单拖住） ---
  const revoked = newPage(['customer:view', 'customer:edit', 'task:manage'])
  revoked._loadedOnce = true
  revoked.applyState({ content: '已沟通', generateTask: true, taskTitle: '提交方案' })
  permissions = ['customer:view', 'customer:edit']
  revoked.onPermissionChanged()
  assert.equal(revoked.data.logFormView.showTaskSection, false, '码被收回：任务那一块收起')
  assert.equal(revoked.data.generateTask, false, '码被收回：勾选自动取消')
  calls.length = 0
  revoked.submit()
  await tick(); await tick()
  assert.equal(calls.length, 1)
  assert.deepEqual(calls[0].body, { content: '已沟通' }, '码被收回后提交：请求体只有 content')

  // --- 3) 勾了任务：一次请求，请求体里带 task ---
  const withTask = newPage(['customer:view', 'customer:edit', 'task:manage'])
  withTask.applyState({ content: '已沟通，下周提交方案', generateTask: true, taskTitle: '提交选型方案', taskDueDate: '2026-12-31' })
  assert.equal(withTask.data.logFormView.submitText, '记录并建任务', '勾了任务，按钮文案跟着变')
  calls.length = 0
  toasts.length = 0
  withTask.submit()
  await tick(); await tick()
  assert.equal(calls.length, 1, '只发一次请求')
  assert.deepEqual(calls[0], {
    id: '501',
    body: { content: '已沟通，下周提交方案', task: { title: '提交选型方案', dueDate: '2026-12-31' } },
  })
  assert.deepEqual(toasts, ['已记录，任务已创建'])
  assert.equal(withTask.data.saving, false, '提交完按钮恢复')

  // --- 4) 没勾：请求体只有 content ---
  const plain = newPage(['customer:view', 'customer:edit', 'task:manage'])
  plain.applyState({ content: '只写日志' })
  assert.equal(plain.data.logFormView.submitText, '保存记录')
  calls.length = 0
  toasts.length = 0
  plain.submit()
  await tick(); await tick()
  assert.equal(calls.length, 1)
  assert.deepEqual(calls[0].body, { content: '只写日志' })
  assert.deepEqual(toasts, ['已记录'])

  // --- 5) 勾了但没填任务标题：不发请求、提示一次 ---
  const noTitle = newPage(['customer:view', 'customer:edit', 'task:manage'])
  noTitle.applyState({ content: '已沟通', generateTask: true, taskTitle: '  ' })
  calls.length = 0
  toasts.length = 0
  noTitle.submit()
  await tick()
  assert.equal(calls.length, 0, '没填任务标题不发请求')
  assert.deepEqual(toasts, ['请填写任务标题'])

  // --- 6) 后端拒了：内容都还在、提示一次 ---
  const refused = newPage(['customer:view', 'customer:edit', 'task:manage'])
  refused.applyState({ content: '已沟通', generateTask: true, taskTitle: '提交方案', taskDueDate: '2026-12-31' })
  calls.length = 0
  toasts.length = 0
  nextResult = () => Promise.reject({ message: '计划时间不能早于今天' })
  refused.submit()
  await tick(); await tick(); await tick()
  nextResult = () => Promise.resolve({ code: 200 })
  assert.equal(calls.length, 1)
  assert.equal(toasts.length, 1, '只提示一次')
  assert.ok(String(toasts[0]).includes('计划时间不能早于今天'), '提示的是后端那句话: ' + toasts[0])
  assert.equal(refused.data.content, '已沟通', '内容还在')
  assert.equal(refused.data.taskTitle, '提交方案', '任务标题还在')
  assert.equal(refused.data.taskDueDate, '2026-12-31', '计划日期还在')
  assert.equal(refused.data.generateTask, true, '勾选还在')
  assert.equal(refused.data.saving, false, '按钮恢复可点')

  console.log('PASS: 小程序新增跟进记录——生成下一步任务（6 组 / 25 断言）')
}

main().catch((error) => {
  console.error(error)
  process.exit(1)
})
