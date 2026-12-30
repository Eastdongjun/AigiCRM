#!/usr/bin/env node
// 文件库 scope 冒烟测试(2026-09-22 批次乙)
// 钉住: ①activeFileScope 四 tab 映射(公共=public/私人=private/四项服务=incentive, 分享给我走独立接口)
//      ②真实模式 filterFiles 不再按文件夹文字二次筛选(G2 修复); 演示模式保留文字法
//      ③上传按钮门控: 仅公共/私人 tab 显示(canUpload)

const assert = require('node:assert/strict')

let pageConfig = null
let demoMode = false
global.Page = (config) => { pageConfig = config }
global.getApp = () => ({ globalData: { demoMode, apiBaseUrl: '' } })
global.wx = { request: () => {}, getStorageSync: () => '', setStorageSync: () => {}, showToast: () => {}, showModal: () => {} }

const files = require('../aigicrm-miniprogram/pages/files/index.js')
assert.ok(pageConfig, 'page config captured')

function createPage() {
  const page = Object.create(pageConfig)
  page.data = JSON.parse(JSON.stringify(pageConfig.data))
  page.setData = function (patch) { Object.assign(this.data, patch) }
  return page
}

// ① 四 tab scope 映射
{
  const page = createPage()
  assert.equal((() => { page.data.activeTab = '公共'; return page.activeFileScope() })(), 'public')
  assert.equal((() => { page.data.activeTab = '私人'; return page.activeFileScope() })(), 'private')
  assert.equal((() => { page.data.activeTab = '四项服务'; return page.activeFileScope() })(), 'incentive')
  assert.equal((() => { page.data.activeTab = '分享给我'; return page.activeFileScope() })(), 'private', '分享给我不进 scope 参数(走独立接口)')
}

// ② 真实模式: folder='未分类' 的激励文件不被文字法筛空
{
  demoMode = false
  const page = createPage()
  page.data.activeTab = '四项服务'
  page.data.keyword = ''
  const rows = [{ name: 'a.png', folder: '未分类' }, { name: 'b.png', folder: '激励资料' }]
  const filtered = page.filterFiles(rows)
  assert.equal(filtered.length, 2, '真实模式信任服务端 scope, 不得按文件夹文字清空列表')
}

// ③ 演示模式: 文字法保留
{
  demoMode = true
  const page = createPage()
  page.data.activeTab = '四项服务'
  page.data.keyword = ''
  const rows = [{ name: 'a.png', folder: '未分类' }, { name: 'b.png', folder: '激励资料' }]
  const filtered = page.filterFiles(rows)
  assert.equal(filtered.length, 1, '演示模式保留 folder 文字法(无服务端)')
  assert.equal(filtered[0].folder, '激励资料')
}

// ④ 上传按钮门控在视图层(buildFileView 由源码静态断言: showUploadAction 含 tab 条件)
{
  const fs = require('node:fs')
  const src = fs.readFileSync(require.resolve('../aigicrm-miniprogram/pages/files/index.js'), 'utf-8')
  assert.ok(src.includes("data.activeTab === '公共' || data.activeTab === '私人'"), '上传按钮必须限定公共/私人 tab')
}

// ④ 【P4.1 2026-11-27】四项服务行级 perms：后端 fileAccess 落到行后，改名/删除按行权限出现；
//    没有行 perms 时保持只读（不因页级硬编码出现写按钮）。
{
  demoMode = false
  const page = createPage()
  page.data.activeTab = '四项服务'
  page.data.canDelete = true
  page.data.canShare = true
  page.data.canEditFile = true
  const row = {
    id: 1001, name: '证据.jpg', type: 'JPG', customerName: '客户A', updatedAt: '2026-01-01 10:00',
    uploaderId: 3, perms: ['view', 'rename', 'delete']
  }
  page.setFileData({ files: [row], filteredFiles: [row], page: 1, pageSize: 10, total: 1 })
  const actions = page.data.fileView.files[0].sheetActions.map((item) => item.key)
  assert.ok(actions.includes('rename'), '有行级 rename 时「⋯」面板应出现重命名')
  assert.ok(actions.includes('delete'), '有行级 delete 时「⋯」面板应出现删除')

  const noPerms = { ...row, id: 1002, name: '无权限.jpg', perms: undefined, uploaderId: undefined }
  page.setFileData({ files: [noPerms], filteredFiles: [noPerms], page: 1, pageSize: 10, total: 1 })
  const actions2 = page.data.fileView.files[0].sheetActions.map((item) => item.key)
  assert.ok(!actions2.includes('rename'), '无行级 perms 时不得出现重命名')
  assert.ok(!actions2.includes('delete'), '无行级 perms 时不得出现删除')
}

// ⑤ 【2026-12-30 双端对齐】删除按 Tab 分码：普通 tab 认 file:delete，法布施 tab 认 fabushi:file:delete
{
  demoMode = false
  const page = createPage()
  const row = { id: 2001, name: 'a.jpg', type: 'JPG', uploaderId: 9, perms: ['view', 'delete'] }
  page.data.activeTab = '公共'
  page.data.canDeleteFile = true
  page.data.canDeleteFabushi = false
  page.setFileData({ files: [row], filteredFiles: [row], page: 1, pageSize: 10, total: 1 })
  assert.ok(page.data.fileView.files[0].sheetActions.some((x) => x.key === 'delete'), '公共 tab 持 file:delete 应显示删除')
  page.data.activeTab = '法布施'
  page.setFileData({ files: [row], filteredFiles: [row], page: 1, pageSize: 10, total: 1 })
  assert.ok(!page.data.fileView.files[0].sheetActions.some((x) => x.key === 'delete'), '法布施 tab 仅有 file:delete 不应显示删除')
  page.data.canDeleteFile = false
  page.data.canDeleteFabushi = true
  page.setFileData({ files: [row], filteredFiles: [row], page: 1, pageSize: 10, total: 1 })
  assert.ok(page.data.fileView.files[0].sheetActions.some((x) => x.key === 'delete'), '法布施 tab 持 fabushi:file:delete 应显示删除')
}

console.log('PASS: files scope smoke — 四tab映射/真实模式不做文字二次筛/演示模式保留/上传门控/四项服务行级 perms/Tab分码删除')
