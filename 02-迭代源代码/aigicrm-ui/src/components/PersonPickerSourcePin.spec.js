import { describe, it, expect } from 'vitest'
import { readdirSync, readFileSync, statSync } from 'node:fs'
import { join, relative, resolve } from 'node:path'

// 【PERSON-PICKER-DELTA-20261208 P3 · 防复发钉】选人下拉的数据源只许是统一选人接口(src/api/picker.js)。
// 以前各页面手写「el-select + 人员接口」当选人下拉, 三种数据源各有各的口径(要有客户查看权限、一次只取
// 一页、混进停用账号), 小程序的文件分享因此是坏的。这里钉: 放行清单之外, 页面、组件、组合式函数里不许再拿
// /customer/users/simple、/system/users(getUserList / getSimpleUserList)当选人下拉的数据源。
//
// 认的是「数据源」而不是下拉的样子: 新写一个选人下拉, 只要数据来自统一选人接口或 PersonPicker, 就不违规;
// 哪怕没有下拉, 只要又去调这两个旧接口, 也算。
//
// 放行清单每一条都写明为什么还留着。P4 把 14 处换成 PersonPicker 时换一处删一条;
// 最后只留「人员管理页」和「按人筛选」两类(那是列人、不是选人)。

const SRC = resolve(process.cwd(), 'src')

// 旧数据源的写法。接口定义本身(src/api/)不在扫描范围, 所以这里只认「调用」和「路径字面量」
const OLD_SOURCES = [
  { name: 'getSimpleUserList(', re: /\bgetSimpleUserList\s*\(/ },
  { name: '/customer/users/simple', re: /['"`]\/customer\/users\/simple['"`]/ },
  { name: 'getUserList(', re: /\bgetUserList\s*\(/ },
  { name: '/system/users', re: /['"`]\/system\/users['"`]/ },
]

/** 还留着旧数据源的文件 → 原因 */
const ALLOWED = {
  // —— 还没换成 PersonPicker(P4): 换一处删一条 ——
  'src/views/file/ShareDialog.vue': '分享接收人, P4 业务选人',
  'src/views/system/LifecycleDialog.vue': '离职交接的目标审批人, P4 业务选人',
  'src/views/approval/index.vue': '审批转交, P4 业务选人',
  'src/views/system/approvalConfig.vue': '审批流程配置的审批人, P4 管理页选人',
  'src/views/system/FileGrantDialog.vue': '授权弹窗, P4 管理页选人',
  'src/views/system/FileSpaceDefaults.vue': '文件夹默认授权的可申请人员, P4 管理页选人',
  'src/views/system/PermCenter.vue': '权限中心选人, P4 管理页选人',
  'src/views/system/PermScopeManager.vue': '权限中心选人, P4 管理页选人',
  'src/views/system/dept.vue': '组织管理页的负责人等, P4 管理页选人',
  // 激励授权的人员树(直接写路径调人员管理接口)。按函数名盘点时漏过它, 是这颗钉第一遍跑出来的
  'src/composables/usePermissionData.js': '激励授权的人员树, P4 管理页选人(复选树换成组件多选)',
  'src/composables/useCustomerDetail.js': '客户详情的分享, P4 业务选人',
  'src/composables/useCustomerForm.js': '客户表单的负责人 / 管理上级, P4 业务选人',
  // —— 选人和「列人」混在同一批文件里, P4 替换完收窄 ——
  'src/composables/useUserList.js': '人员管理页列表 + 人员筛选条(列人, 不在本钉范围); 其中借作选人的部分随 P4 处理',
}

function collectFiles(/** @type {string} */ dir, /** @type {string[]} */ out = []) {
  for (const name of readdirSync(dir)) {
    const full = join(dir, name)
    if (statSync(full).isDirectory()) collectFiles(full, out)
    else if (/\.(vue|js|ts|jsx|tsx)$/.test(name) && !name.endsWith('.spec.js')) out.push(full)
  }
  return out
}

// api/ 是接口定义本身, test-helpers/ 是测试替身
const scanned = collectFiles(SRC).map((f) => relative(SRC, f)).filter((rel) => !rel.startsWith('api/') && !rel.startsWith('test-helpers/'))
scanned.sort((a, b) => a.localeCompare(b))

/** 一段源码里命中的旧数据源(带行号) */
function scanSource(/** @type {string} */ source) {
  const out = []
  source.split('\n').forEach((line, i) => {
    for (const rule of OLD_SOURCES) if (rule.re.test(line)) out.push(`${rule.name} @${i + 1}`)
  })
  return out
}

/** 全仓: 文件 → 命中 */
function scanTree() {
  /** @type {Record<string, string[]>} */
  const hits = {}
  for (const rel of scanned) {
    const found = scanSource(readFileSync(join(SRC, rel), 'utf8'))
    if (found.length) hits[`src/${rel}`] = found
  }
  return hits
}

describe('选人下拉的数据源只许是统一选人接口（PERSON-PICKER-DELTA-20261208 P3）', () => {
  it('扫描确实覆盖到了页面、组件和组合式函数', () => {
    expect(scanned.length).toBeGreaterThan(100)
    expect(scanned).toContain('views/file/ShareDialog.vue')
    expect(scanned).toContain('components/PersonPicker.vue')
    expect(scanned).toContain('composables/useCustomerForm.js')
    // 接口定义、测试、测试替身不在范围
    expect(scanned).not.toContain('api/system.js')
    expect(scanned).not.toContain('views/file/ShareDialog.spec.js')
    expect(scanned).not.toContain('test-helpers/element-stubs.js')
  })

  it('放行清单之外, 没有文件再拿旧的人员接口当选人下拉的数据源', () => {
    const hits = scanTree()
    const offenders = Object.keys(hits).filter((file) => !ALLOWED[file])
    expect(offenders.map((file) => `${file}: ${hits[file].join(', ')}`)).toEqual([])
  })

  it('放行清单不过期: 每一条都还留着旧数据源(换完就删, 不许只加不删)', () => {
    const hits = scanTree()
    const stale = Object.keys(ALLOWED).filter((file) => !hits[file])
    expect(stale).toEqual([])
    // 放行清单里写错路径也等于过期
    expect(Object.keys(ALLOWED).every((file) => scanned.includes(file.replace(/^src\//, '')))).toBe(true)
  })

  it('负例子: 几种写法的旧数据源都认得出来', () => {
    expect(scanSource("const res = await getSimpleUserList()")).toEqual(['getSimpleUserList( @1'])
    expect(scanSource("const res = await import('@/api/system').then(m => m.getUserList({ size: 500 }))")).toEqual(['getUserList( @1'])
    expect(scanSource("const res = await request.get('/customer/users/simple')")).toEqual(['/customer/users/simple @1'])
    expect(scanSource('return request.get("/system/users", { params })')).toEqual(['/system/users @1'])
    // 注释里提到的不放过: 清单收窄时要把注释一起清掉, 否则「过期」检查过不了
    expect(scanSource('// 旧实现: getSimpleUserList() 取全部人')).toEqual(['getSimpleUserList( @1'])
  })

  it('正例子: 用统一选人接口、用组件、按人筛选, 都不算', () => {
    expect(scanSource("import { getPickerUsers } from '@/api/picker'")).toEqual([])
    expect(scanSource("import PersonPicker from '@/components/PersonPicker.vue'")).toEqual([])
    expect(scanSource("const options = await getScopeUsers({ module: 'customer' })")).toEqual([])
    expect(scanSource("const res = await request.get('/common/picker/users', { params })")).toEqual([])
    expect(scanSource("const res = await getUserListDetail(id)")).toEqual([])
    // 相近但不是这两个接口的路径
    expect(scanSource("request.get('/system/users/simple')")).toEqual([])
  })
})
