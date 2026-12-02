// 【PERM-SCOPE-DELTA-20261202】"我的数据范围"视图模型(纯函数): 个人页 / 数据权限说明页 / 诊断页共用。
// 此前三页各自写一份模块中文名 + 档位文案, 与 PC、后端三套措辞——"配的和看的不一样"的来源之一。
// 现在模块清单、档位文案、模型说明全部取登录用户信息里后端下发的元数据(后端枚举单一源), 页面不写死;
// 旧后端未下发元数据时的回退: 模块 = moduleScopes 的键, 档位文案 = 生成物(generated/scope-tiers), 模型说明 = 档位文案。
const { SCOPE_TIERS } = require('../generated/scope-tiers')
const { dataScopeLabel } = require('./label-maps')

// 某模块的范围文案: 走档位的模块显示中文档位; 公海(池名单)/激励(专项授权)/文件(文件夹权限)显示模型短标签(长说明只在有地方放时用)
function scopeTextOf(user, module) {
  const u = user || {}
  const model = u.scopeModels?.[module] || 'tier'
  const short = u.scopeModelShortLabels?.[model]
  if (model !== 'tier' && short) return short
  const label = (u.moduleScopeLabels && u.moduleScopeLabels[module])
    || dataScopeLabel((u.moduleScopes && u.moduleScopes[module]))
  if (model === 'tier') return label
  return (u.scopeModelLabels && u.scopeModelLabels[model]) || label
}

// [{ key, label, scopeText }] —— 顺序与键集跟后端下发的模块清单一致
function buildScopeRows(user) {
  const u = user || {}
  const scopes = u.moduleScopes || {}
  const metaLabels = u.moduleScopeLabels || {}
  const metaKeys = Object.keys(metaLabels).filter((k) => scopes[k] || metaLabels[k])
  const keys = metaKeys.length ? metaKeys : Object.keys(scopes).filter((k) => scopes[k])
  return keys.map((k) => ({
    key: k,
    label: (u.scopeModuleLabels && u.scopeModuleLabels[k]) || k,
    scopeText: scopeTextOf(u, k)
  }))
}

function joinScopeRows(rows) {
  return (rows || []).map((r) => `${r.label} ${r.scopeText}`).join(' · ')
}

// 个人页的范围 pill: 客户模块当前生效的范围(按权限码配置); 未下发时回退角色级基础范围
function customerScopeText(user) {
  const u = user || {}
  const label = (u.moduleScopeLabels && u.moduleScopeLabels.customer)
    || dataScopeLabel((u.moduleScopes && u.moduleScopes.customer) || u.dataScope)
  return label || '按权限范围'
}

// 可选档位清单(由宽到窄): 数据权限说明页的"全部档位"; 优先用后端下发的清单, 未下发用生成物
function tierRows(user) {
  const tiers = user && Array.isArray(user.scopeTiers) && user.scopeTiers.length ? user.scopeTiers : SCOPE_TIERS
  return tiers
    .filter((t) => t && t.value && !t.deprecated)
    .map((t) => ({ value: t.value, label: t.label, description: t.description }))
}

module.exports = { scopeTextOf, buildScopeRows, joinScopeRows, customerScopeText, tierRows }
