const { requireLogin } = require('../../../utils/auth')
const { loadCurrentUser } = require('../../../api/auth')
const permissionRefresh = require('../../../utils/permission-refresh')
const { dataScopeLabel } = require('../../../utils/label-maps')
const { buildScopeRows } = require('../../../utils/scope-view')
const { showError } = require('../../../utils/feedback')

function buildView() {
  const app = getApp()
  const gd = app.globalData || {}
  const user = gd.currentUser || {}
  const perms = (gd.permissions || []).slice().sort()
  let epoch = ''
  try {
    const info = wx.getStorageInfoSync()
    const key = (info.keys || []).find((k) => String(k).indexOf('permEpoch::') === 0)
    if (key) epoch = String(wx.getStorageSync(key) || '')
  } catch (e) { /* 诊断页忽略存储异常 */ }
  return {
    userName: user.realName || user.username || '当前用户',
    permissionCount: perms.length,
    permissionsText: perms.join('、') || '无',
    // 诊断页如实展示: 角色级基础范围(兼容字段) + 各模块生效范围(按权限码配置, 文案与模型说明来自后端元数据);
    // 模板里的派生字段(item.scopeText)在本页 JS 里逐字产出(视图绑定守卫要求同目录有产出证据)
    baseScopeText: dataScopeLabel(user.dataScope) + '（基础范围）',
    moduleRows: buildScopeRows(user).map((r) => ({ key: r.key, label: r.label, scopeText: r.scopeText })),
    permVersion: permissionRefresh.getVersion(),
    permEpoch: epoch || '未记录'
  }
}

Page({
  data: { view: {} },
  onLoad() {
    if (!requireLogin()) return
    this.refresh()
  },
  onShow() {
    this.setData({ view: buildView() })
  },
  onPermissionChanged() {
    this.setData({ view: buildView() })
  },
  refresh() {
    if (getApp().globalData.demoMode) {
      this.setData({ view: buildView() })
      return
    }
    loadCurrentUser().then(() => this.setData({ view: buildView() })).catch((err) => {
      showError(err, '权限信息刷新失败，已显示本地缓存')
      this.setData({ view: buildView() })
    })
  },
  copyPermissions() {
    const text = this.data.view.permissionsText || ''
    wx.setClipboardData({ data: text })
  }
})
