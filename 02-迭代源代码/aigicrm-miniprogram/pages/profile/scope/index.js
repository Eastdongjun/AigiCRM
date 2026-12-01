const { requireLogin } = require('../../../utils/auth')
const { buildScopeRows, customerScopeText, tierRows } = require('../../../utils/scope-view')

const INTRO_TEXT = '这里显示的是各模块当前生效的数据范围，由管理员在权限中心按权限码配置（PC：系统设置 → 权限中心 → 功能与范围），保存即生效。页面隐藏入口不代表可以绕过服务端校验。'

Page({
  data: { scopeName: '按权限范围', introText: INTRO_TEXT, moduleRows: [], tierRows: [] },
  onPermissionChanged() {
    this.onLoad()
  },

  onLoad() {
    if (!requireLogin()) return
    const user = getApp().globalData.currentUser || {}
    // 【PERM-SCOPE-DELTA-20261202】模块清单/档位文案/模型说明全部来自后端下发的元数据(utils/scope-view), 页面不写死;
    // 模板里的派生字段(item.scopeText)在本页 JS 里逐字产出(视图绑定守卫要求同目录有产出证据)
    const moduleRows = buildScopeRows(user).map((r) => ({ key: r.key, label: r.label, scopeText: r.scopeText }))
    this.setData({
      scopeName: customerScopeText(user),
      moduleRows,
      tierRows: tierRows(user)
    })
  }
})
