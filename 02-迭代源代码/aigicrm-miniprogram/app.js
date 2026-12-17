const config = require('./config/env')
const { getToken, purgeLegacyToken } = require('./utils/auth')
// 系统名称跟着系统配置走（2026-12-18 用户更正：和年份无关）：启动时读一次公共配置里的系统名称，页面都经 brandName() 取
const { brandName, loadBrandName, isBrandNameLoaded } = require('./utils/brand-name')

// 【全局转发 2026-10-27】微信规则: 页面未定义 onShareAppMessage 时, 右上角「…」菜单不出现
// 「转发」入口 —— 1.0.26 前全项目零定义, 手机上无从转发。这里在 app.js(先于所有页面加载)
// 包一层 Page, 给未自定义的页面注入默认转发; 落地页=登录页(已登录者由 login onShow 自动
// switchTab 回首页, 见 pages/login/index.js)。有意不注入 onShareTimeline: 朋友圈单页模式
// 无登录态, CRM 页面在单页模式下不可用。
;(function enableGlobalForward() {
  const originalPage = Page
  Page = function (options) {
    if (options && typeof options.onShareAppMessage !== 'function') {
      options.onShareAppMessage = function () {
        return {
          // 转发的时候才取（不是启动时存好的那一个）：系统配置里改了名称，下一次转发就是新的
          title: brandName(),
          path: '/pages/login/index'
        }
      }
    }
    return originalPage(options)
  }
})()

App({
  globalData: {
    appName: brandName(),
    apiBaseUrl: config.apiBaseUrl,
    demoMode: config.demoMode,
    currentUser: null,
    permissions: [],
    // 【BUG-MP-TABBAR-PERM-RACE-20261127】权限回填完成标志: false=尚未拉到 /auth/info
    // (permissions 为空不代表无权限), true=已回填(空数组才是真的无码)。登出时清回 false。
    permissionsLoaded: false,
    groupIds: [],
    currentGroupId: null,
    permissionRefreshPromise: null,
    // 【PR-12 契约修复 2026-10-07】写操作成功的强制刷新标记: 写页(激励上传/详情删除、文件夹重命名)
    // 成功回调按域置位(incentive/files), 对应列表页 onShow 消费后清零并把 _lastShowTs 归零,
    // 绕过 30s 节流一次 —— 保证"写完回来立刻见结果"(PR-12 契约);节流只拦纯回流的流量放大
    forceRefresh: { incentive: false, files: false },
    // 【F4a 法布施提醒】今日到点未读红点(custom-tab-bar 消费; 读完清零)
    fabushiUnread: false,
    // 【F3a 法布施 H5 上传】web-view 回传清单中转([{fileId,fileName,fileType}], 上传页 onShow 消费后清)
    fabushiUploadFiles: null
  },

  onLaunch() {
    // 【PR-04 令牌缓存隔离】清除旧版单键令牌（不迁移，当前环境重新登录）
    purgeLegacyToken()
    // 系统名称跟着系统配置走：启动时读一次（不用登录；演示档、没有接口地址时不请求；读不到就还用原来的名称）
    loadBrandName()
  },

  onShow() {
    // 上一次没读到系统名称（启动时离线等）：回到前台再读一次；读到以后不再重复请求
    if (!isBrandNameLoaded()) loadBrandName()
    if (this.globalData.demoMode || !getToken()) return
    // 【P4.3】前台恢复实时权限通道（WS 不可用自动 1s 轮询）
    require('./utils/perm-socket').startPermSocket()
    if (this.globalData.permissionRefreshPromise) return
    const { refreshPermissions } = require('./api/auth')
    this.globalData.permissionRefreshPromise = refreshPermissions().finally(() => {
      this.globalData.permissionRefreshPromise = null
    })
    // 【F4a 法布施提醒·在线自检】到点未读 → 弹窗+红点(storage 日去重, 失败静默)
    const { checkAndRemind } = require('./utils/fabushi-reminder')
    checkAndRemind()
  },

  onHide() {
    // 后台不维持长连接；回前台 onShow 重连并从 storage 比对 epoch。
    require('./utils/perm-socket').stopPermSocket()
  }
})
