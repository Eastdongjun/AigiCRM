/**
 * 激励产品目录共享常量（2026-12-01 硬编码清点 B4 收敛）。
 * 之前「产品试点(trial)」的编码与名称在 3 个页面各自内联，改码需三处同步；
 * 现收口于此，与 PC 端 `aigicrm-ui/src/views/incentive/product-catalog.js` 的
 * TRIAL_CODES/TRIAL_NAMES 同源口径：分类编码优先，名称兜底防手改。
 */
const TRIAL_CODE = 'trial'
const TRIAL_NAMES = ['产品试点']

/** 判定一个分类树节点是否「产品试点」分支 */
function isTrialCategory(node) {
  if (!node) return false
  const code = String(node.categoryCode || '')
  if (code === TRIAL_CODE) return true
  const name = node.categoryName || node.name || ''
  return TRIAL_NAMES.indexOf(name) !== -1
}

module.exports = { TRIAL_CODE, TRIAL_NAMES, isTrialCategory }
