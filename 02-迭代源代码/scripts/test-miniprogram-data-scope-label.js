#!/usr/bin/env node
// 【C8 2026-10-22 → PERM-SCOPE-DELTA-20261202 重写】数据范围文案钉。
// 原钉: MP 两页读不存在的 dataScopeName → 永远兜底; 修复= label-maps.dataScopeLabel 与 PC scopeMap 逐键同源(手写两份)。
// 新口径(Owner: 不要硬编码): 档位文案单一源=后端 DataScopeType 枚举——
//   运行期三端读登录用户信息里后端下发的中文档位与模型说明(MP 经 utils/scope-view.js 纯函数),
//   元数据缺失时回退 generated/scope-tiers(由枚举生成, check-scope-tiers-generated.py 把闸)。
// 本钉覆盖: 兜底映射与生成物逐档一致 / scope-view 的元数据优先与回退 / 三页不再各写一份模块中文名 / 说明页档位清单不写死。
const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const { join } = require('node:path')

const ROOT = join(__dirname, '..')
const MP = join(ROOT, 'aigicrm-miniprogram')
const maps = require('../aigicrm-miniprogram/utils/label-maps.js')
const scopeView = require('../aigicrm-miniprogram/utils/scope-view.js')
const generated = require('../aigicrm-miniprogram/generated/scope-tiers.js')

let failed = 0
function check(name, fn) {
  try {
    fn()
    console.log(`ok - ${name}`)
  } catch (e) {
    failed += 1
    console.error(`FAIL - ${name}\n  ${e.message}`)
  }
}

const FALLBACK = '按权限范围'

check('dataScopeLabel 已导出且为函数', () => {
  assert.equal(typeof maps.dataScopeLabel, 'function')
})

check('兜底映射与生成物逐档一致(含兼容档 org_and_children 也要有可读文案)', () => {
  assert.ok(generated.SCOPE_TIERS.length >= 12, '生成物档位数异常')
  for (const t of generated.SCOPE_TIERS) {
    assert.equal(maps.dataScopeLabel(t.value), t.label, `档位 ${t.value} 应为「${t.label}」`)
  }
  assert.equal(maps.dataScopeLabel('org_and_children'), '本部门及托管组织')
  // 旧别名归一到 dept(与后端 fromCode 同口径)
  assert.equal(maps.dataScopeLabel('dept_and_children'), maps.dataScopeLabel('dept'))
})

check('未知/缺失代码回退「按权限范围」(MP 既有文案契约)', () => {
  assert.equal(maps.dataScopeLabel('weird_scope'), FALLBACK)
  assert.equal(maps.dataScopeLabel(undefined), FALLBACK)
  assert.equal(maps.dataScopeLabel(''), FALLBACK)
  assert.equal(maps.dataScopeLabel(null), FALLBACK)
})

// 后端下发的元数据夹具(与 ModuleScopeModels 同形)
const META_USER = {
  dataScope: 'region',
  moduleScopes: { customer: 'region_only', reminder: 'self', approval: 'team', task: 'self', score: 'self', statistics: 'region_only', file: 'self', sea: 'all', incentive: 'self' },
  moduleScopeLabels: { customer: '本大区', reminder: '仅本人', approval: '本人及下级', task: '仅本人', score: '仅本人', statistics: '本大区', file: '仅本人', sea: '全公司（本集团）', incentive: '仅本人' },
  scopeModuleLabels: { customer: '客户', reminder: '提醒', approval: '审批', task: '任务', score: '学分', statistics: '统计看板', file: '文件', sea: '公海', incentive: '激励' },
  scopeModels: { customer: 'tier', reminder: 'tier', approval: 'tier', task: 'tier', score: 'tier', statistics: 'tier', file: 'folder', sea: 'pool', incentive: 'grant' },
  scopeModelLabels: { pool: '按公海池名单', grant: '按激励专项授权', folder: '按文件夹权限' }
}

check('scope-view: 模块顺序与键集跟后端下发的清单; 档位模块显示后端中文档位', () => {
  const rows = scopeView.buildScopeRows(META_USER)
  assert.deepEqual(rows.map((r) => r.key), Object.keys(META_USER.moduleScopeLabels))
  assert.deepEqual(rows.map((r) => r.label), Object.values(META_USER.scopeModuleLabels))
  const byKey = Object.fromEntries(rows.map((r) => [r.key, r.scopeText]))
  assert.equal(byKey.customer, '本大区')
  assert.equal(byKey.statistics, '本大区')
})

check('scope-view: 公海/激励/文件不走档位, 显示"范围在哪配"', () => {
  const byKey = Object.fromEntries(scopeView.buildScopeRows(META_USER).map((r) => [r.key, r.scopeText]))
  assert.equal(byKey.sea, '按公海池名单')
  assert.equal(byKey.incentive, '按激励专项授权')
  assert.equal(byKey.file, '按文件夹权限')
})

check('scope-view: 后端翻译优先于生成物(兼容档/改文案都不用等小程序发版)', () => {
  const rows = scopeView.buildScopeRows({ ...META_USER, moduleScopeLabels: { ...META_USER.moduleScopeLabels, customer: '本部门及托管组织' } })
  assert.equal(rows.find((r) => r.key === 'customer').scopeText, '本部门及托管组织')
})

check('scope-view: 非档位模块优先用模型短标签(一句话), 没有短标签才用长说明', () => {
  const withShort = scopeView.buildScopeRows({ ...META_USER, scopeModelShortLabels: { pool: '按公海池名单', grant: '按激励专项授权', folder: '按文件夹权限' } })
  const byKey = Object.fromEntries(withShort.map((r) => [r.key, r.scopeText]))
  assert.equal(byKey.sea, '按公海池名单')
  assert.equal(byKey.incentive, '按激励专项授权')
  assert.equal(byKey.file, '按文件夹权限')
  // 旧后端只给长说明: 仍显示长说明, 不落回档位名
  const longOnly = scopeView.buildScopeRows({ ...META_USER, scopeModelLabels: { pool: '按公海池名单（在「公海池」面板按池配置可见部门/角色/人员）' } })
  assert.equal(longOnly.find((r) => r.key === 'sea').scopeText, '按公海池名单（在「公海池」面板按池配置可见部门/角色/人员）')
})

check('scope-view: 旧后端未下发元数据时回退——模块=moduleScopes 的键, 文案=生成物', () => {
  const rows = scopeView.buildScopeRows({ dataScope: 'dept', moduleScopes: { customer: 'office_only', sea: 'region' } })
  assert.deepEqual(rows, [
    { key: 'customer', label: 'customer', scopeText: '本办事处' },
    { key: 'sea', label: 'sea', scopeText: '本大区及以下' }
  ])
  assert.equal(scopeView.joinScopeRows(rows), 'customer 本办事处 · sea 本大区及以下')
  assert.deepEqual(scopeView.buildScopeRows(null), [])
})

check('scope-view: 个人页 pill = 客户模块生效范围, 逐级回退到角色级基础范围/兜底文案', () => {
  assert.equal(scopeView.customerScopeText(META_USER), '本大区')
  assert.equal(scopeView.customerScopeText({ dataScope: 'team' }), '本人及下级')
  assert.equal(scopeView.customerScopeText({ moduleScopes: { customer: 'direct' } }), '本人及直接下级')
  assert.equal(scopeView.customerScopeText({}), FALLBACK)
})

check('scope-view: 档位清单优先用后端下发(排除兼容档), 未下发用生成物的可选档', () => {
  assert.deepEqual(scopeView.tierRows({ scopeTiers: [{ value: 'a', label: '甲', description: '一' }, { value: 'b', label: '乙', description: '二', deprecated: true }] }),
    [{ value: 'a', label: '甲', description: '一' }])
  const fromGenerated = scopeView.tierRows({})
  assert.equal(fromGenerated.length, generated.SCOPE_TIERS.filter((t) => !t.deprecated).length)
  assert.equal(fromGenerated.length, 11)
  assert.ok(!fromGenerated.some((t) => t.value === 'org_and_children'))
  // 由宽到窄: 全公司在前, 仅本人在末
  assert.equal(fromGenerated[0].value, 'all')
  assert.equal(fromGenerated[fromGenerated.length - 1].value, 'self')
})

check('三页不再读不存在的 dataScopeName', () => {
  for (const page of ['pages/profile/index.js', 'pages/profile/scope/index.js', 'pages/profile/diagnostic/index.js']) {
    const src = readFileSync(join(MP, page), 'utf-8')
    assert.ok(!src.includes('dataScopeName'), `${page} 不得再读 dataScopeName(后端无此字段)`)
  }
})

check('三页经 utils/scope-view 取范围文案, 不再各写一份模块中文名', () => {
  for (const page of ['pages/profile/index.js', 'pages/profile/scope/index.js', 'pages/profile/diagnostic/index.js']) {
    const src = readFileSync(join(MP, page), 'utf-8')
    assert.ok(src.includes("require('../../utils/scope-view')") || src.includes("require('../../../utils/scope-view')"), `${page} 应引入 utils/scope-view`)
    assert.ok(!/MODULE_LABELS\s*=/.test(src), `${page} 不得再手写模块中文名映射`)
  }
})

check('数据权限说明页: 档位清单按 tierRows 渲染, 不在模板里写死档位名', () => {
  const js = readFileSync(join(MP, 'pages/profile/scope/index.js'), 'utf-8')
  const wxml = readFileSync(join(MP, 'pages/profile/scope/index.wxml'), 'utf-8')
  assert.ok(js.includes('tierRows: tierRows(user)'), '说明页应下发 tierRows')
  assert.ok(js.includes('buildScopeRows(user)'), '说明页应经 buildScopeRows 下发 moduleRows')
  assert.ok(js.includes('moduleRows,'), '说明页应把 moduleRows 放进 setData')
  // 模板里的派生字段 item.scopeText 要在页面 JS 逐字产出(视图绑定守卫), 抽到 utils 后页面仍要显式映射一次
  for (const page of ['pages/profile/scope/index.js', 'pages/profile/diagnostic/index.js']) {
    const src = readFileSync(join(MP, page), 'utf-8')
    assert.ok(src.includes('scopeText: r.scopeText'), `${page} 应在本页产出 scopeText 字段`)
  }
  assert.ok(wxml.includes('wx:for="{{tierRows}}"'), '模板应按 tierRows 循环')
  assert.ok(wxml.includes('wx:for="{{moduleRows}}"'), '模板应按 moduleRows 循环')
  for (const literal of ['本人</text>', '本部门及以下</text>', '全部数据</text>', '常见范围']) {
    assert.ok(!wxml.includes(literal), `模板不得写死档位行: ${literal}`)
  }
})

if (failed > 0) {
  console.error(`\n${failed} 项未过`)
  process.exit(1)
}
console.log('PASS: 数据范围文案单一源(生成物兜底 + 后端元数据优先)与三页接入成立')
