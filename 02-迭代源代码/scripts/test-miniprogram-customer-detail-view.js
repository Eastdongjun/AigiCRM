#!/usr/bin/env node
// 客户详情页视图字段(2026-12-16, SEA-ARCHIVED-REFUSE-DELTA-20261216 · DEC-AIGICRM-030)。
// 在 node 下加载 pages/customer/detail/index.js, 驱动页面自己的 setDetailData 重建 detailView, 钉住:
// 1) 已归档的客户不显示「释放到公海」(后端 addToSea / release 同步拒绝, 提示「归档客户不入公海，请先恢复」);
// 2) 对照: 没归档的客户两个入口都在; 从公海打开的两个都不在(原有口径不变)。
// MP 默认口径的列表本来就拉不到归档客户, 这条是把「碰不到」变成「不显示」。

const assert = require('node:assert/strict')

let pageConfig = null
global.Page = (config) => { pageConfig = config }
global.getApp = () => ({ globalData: { demoMode: false, currentUser: { id: 7 }, apiBaseUrl: '' } })
global.wx = {
  request: () => {},
  getStorageSync: () => '',
  setStorageSync: () => {},
  removeStorageSync: () => {},
  showToast: () => {},
  showModal: () => {},
  navigateBack: () => {},
  navigateTo: () => {},
  redirectTo: () => {},
  switchTab: () => {}
}

require('../aigicrm-miniprogram/pages/customer/detail/index.js')
assert.ok(pageConfig, 'detail page config captured')

/** 一个详情页实例: 给定客户状态、来源、有没有编辑权, 重建一次视图 */
function detailViewOf(status, from, canEdit) {
  const page = Object.create(pageConfig)
  page.data = JSON.parse(JSON.stringify(pageConfig.data))
  page.setData = function (patch) { Object.assign(this.data, patch) }
  page.data.detail = { id: 501, customerName: '夹具客户', status }
  page.data.from = from
  page.data.canEdit = canEdit
  page.setDetailData({})
  return page.data.detailView
}

// --- 1) 归档客户: 有详情、不是从公海打开、有编辑权, 也不显示「释放到公海」 ---
{
  const view = detailViewOf('archived', '', true)
  assert.equal(view.showReleaseSection, false, '归档客户不应显示「释放到公海」')
  assert.equal(view.showArchiveSection, false, '归档客户不应再显示「归档」')
  assert.equal(view.showEditAction, true, '对照: 归档不影响其它入口的判定')
}

// --- 2) 对照: 没归档的客户, 两个入口都在 ---
{
  const view = detailViewOf('normal', '', true)
  assert.equal(view.showReleaseSection, true, '没归档的客户照常显示「释放到公海」')
  assert.equal(view.showArchiveSection, true, '没归档的客户照常显示「归档」')
}

// --- 3) 原有口径不变: 从公海打开的两个都不在; 没有编辑权的两个都不在 ---
{
  const fromSea = detailViewOf('sea', 'sea', true)
  assert.equal(fromSea.showReleaseSection, false, '从公海打开的不显示「释放到公海」')
  assert.equal(fromSea.showArchiveSection, false, '从公海打开的不显示「归档」')
  const readOnly = detailViewOf('normal', '', false)
  assert.equal(readOnly.showReleaseSection, false, '没有编辑权的不显示「释放到公海」')
  assert.equal(readOnly.showArchiveSection, false, '没有编辑权的不显示「归档」')
}

console.log('PASS: 客户详情页视图字段——归档客户不显示「释放到公海」(3 组 / 9 断言)')
