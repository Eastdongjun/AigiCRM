// 【2026-11-15 权限生效修复】权限变化统一入口：
// 1) 版本号递增，页面可在 onShow 比对后主动重建权限相关 data；
// 2) 清理文件本地缓存，避免权限收窄/撤销后仍能离线打开已缓存文件；
// 3) 通知当前页面（实现 onPermissionChanged 的页面）立即刷新。
const fileCache = require('./file-cache')
const { hasPermission } = require('./auth')

// 【P4.3】当前页所需页面级码；撤权后立即离开（表单页的保存提示由页面自身 onPermissionChanged 处理）。
// 值可为单码、码数组（any-of）或函数(page)→单码/码数组（页面模式相关，如激励 query/stats 分流）。
const PAGE_PERMISSION = {
  'pages/incentive/home/index': 'incentive:view',
  'pages/incentive/index': (page) => {
    const mode = (page && page._tabMode) || (page && page.data && page.data.tabMode) || 'query'
    return mode === 'stats' ? ['incentive:stats:view', 'incentive:rank:view'] : ['incentive:view']
  },
  'pages/ranking/index': ['score:view', 'statistics:view', 'incentive:stats:view', 'incentive:rank:view'],
  'pages/fabushi/index': 'fabushi:view',
  'pages/fabushi/highlights/index': 'fabushi:view',
  'pages/statistics/index': 'statistics:view',
  'pages/reminder/index': 'reminder:view',
  'pages/task/index': 'task:view',
  'pages/sea/index': 'sea:view',
  'pages/approval/index': 'approval:view'
}

let version = 0

function getVersion() {
  return version
}

function markChanged(reason) {
  version += 1
  try {
    fileCache.clear()
  } catch (e) { /* 清缓存失败不阻断权限刷新 */ }
  const pages = typeof getCurrentPages === 'function' ? getCurrentPages() : []
  pages.forEach((page) => {
    try {
      const tabBar = page && typeof page.getTabBar === 'function' ? page.getTabBar() : null
      if (tabBar && typeof tabBar.refreshTabs === 'function') tabBar.refreshTabs()
    } catch (e) { /* tabBar 刷新失败不影响权限通知 */ }
    if (page && typeof page.onPermissionChanged === 'function') {
      try {
        page.onPermissionChanged(version, reason || 'permission-changed')
      } catch (e) { /* 单页刷新失败不影响其他页面 */ }
    }
  })
  enforceCurrentPage()
}

/** 【P4.3】当前页页面级码被撤 → 1s 内回首页；未回填/演示模式不判定。 */
function enforceCurrentPage() {
  const app = typeof getApp === 'function' ? getApp() : null
  const globalData = app && app.globalData
  if (!globalData || globalData.demoMode || !globalData.permissionsLoaded) return
  const pages = typeof getCurrentPages === 'function' ? getCurrentPages() : []
  const current = pages && pages.length ? pages[pages.length - 1] : null
  let required = current && PAGE_PERMISSION[current.route]
  if (typeof required === 'function') required = required(current)
  if (!required) return
  const perms = Array.isArray(required) ? required : [required]
  if (perms.some((permission) => hasPermission(permission))) return
  try {
    wx.showToast({ title: '权限已更新，返回首页', icon: 'none' })
    wx.switchTab({ url: '/pages/home/index' })
  } catch (e) { /* 跳转失败不阻断权限刷新 */ }
}

module.exports = { getVersion, markChanged }
