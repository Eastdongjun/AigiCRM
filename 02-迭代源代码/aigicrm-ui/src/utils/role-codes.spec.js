import { describe, it, expect } from 'vitest'
import { readdirSync, readFileSync, statSync } from 'node:fs'
import { join, relative, resolve } from 'node:path'
import { ROLE_CODES } from './role-codes'

// 【优化执行计划 S4-2，2026-12-10】角色码的值钉。值必须与库里 sys_role.role_code、后端 RoleCode 枚举一致，
// 把散写的 admin 判定换成常量的等值替换以这一条为准。
describe('role-codes（前端要认的角色码）', () => {
  it('管理员的角色码是 admin', () => {
    expect(ROLE_CODES.ADMIN).toBe('admin')
  })

  it('冻结住，不能被改写', () => {
    expect(Object.isFrozen(ROLE_CODES)).toBe(true)
  })

  it('目前只收了管理员。新增角色码要先在后端枚举的注释里写明是哪个角色，再回到这里登记', () => {
    expect(Object.keys(ROLE_CODES)).toEqual(['ADMIN'])
  })
})

// 【优化执行计划 S4-2，2026-12-10 · 防复发钉】按角色判定的地方只许读 ROLE_CODES，不许再散写角色码字面量。
// 认的是「拿角色码去比」的写法（roles.includes 里放字面量、roleCode 与字面量比较、roleCode.startsWith 里放字面量），
// 换成别的角色码字面量一样算。登录名 admin 是账号名不是角色码，不在此列。
//
// 放行清单每一条都写明为什么还留着；清单里的文件必须确实还有散写，否则就是过期，要删。

const SRC = resolve(process.cwd(), 'src')

// 判定的写法：名字给人看，正则给机器用
const BARE_ROLE_CHECKS = [
  { name: 'roles.includes 里放字面量', re: /\broles\b[^\n]{0,24}\bincludes\(\s*['"`]/ },
  { name: 'roleCode 与字面量比较', re: /\broleCode\s*[!=]==?\s*['"`]/ },
  { name: 'roleCode.startsWith 里放字面量', re: /\broleCode\b[^\n]{0,16}\.startsWith\(\s*['"`]/ },
]

/** 还散写着角色码做判定的文件 → 原因 */
const ALLOWED = {
  'src/composables/useIncentiveStats.js': '按销售员角色码 06 过滤客户排行的销售视图（2026-09-29 裁决）。常量模块还没收 06，收的时候一并换掉',
  'src/views/system/PermGrantDialog.vue': '按角色码前缀 incentive_ 挑出激励授权专用角色。这是一类动态建的角色，不是固定角色码，不收常量',
}

function collectFiles(/** @type {string} */ dir, /** @type {string[]} */ out = []) {
  for (const name of readdirSync(dir)) {
    const full = join(dir, name)
    if (statSync(full).isDirectory()) collectFiles(full, out)
    else if (/\.(vue|js|ts|jsx|tsx)$/.test(name) && !name.endsWith('.spec.js')) out.push(full)
  }
  return out
}

// api/ 是接口定义，test-helpers/ 是测试替身，utils/role-codes.js 是常量自己
const scanned = collectFiles(SRC)
  .map((f) => relative(SRC, f))
  .filter((rel) => !rel.startsWith('api/') && !rel.startsWith('test-helpers/') && rel !== 'utils/role-codes.js')
scanned.sort((a, b) => a.localeCompare(b))

/** 一段源码里命中的写法（带行号） */
function scanSource(/** @type {string} */ source) {
  const out = []
  source.split('\n').forEach((line, i) => {
    for (const rule of BARE_ROLE_CHECKS) if (rule.re.test(line)) out.push(`${rule.name} @${i + 1}`)
  })
  return out
}

/** 全仓：文件 → 命中 */
function scanTree() {
  /** @type {Record<string, string[]>} */
  const hits = {}
  for (const rel of scanned) {
    const found = scanSource(readFileSync(join(SRC, rel), 'utf8'))
    if (found.length) hits[`src/${rel}`] = found
  }
  return hits
}

describe('按角色判定只许读 ROLE_CODES（优化执行计划 S4-2 防复发钉）', () => {
  it('扫描确实覆盖到了页面、组件、store 和组合式函数', () => {
    expect(scanned.length).toBeGreaterThan(100)
    expect(scanned).toContain('store/user.js')
    expect(scanned).toContain('views/system/PermScopeManager.vue')
    expect(scanned).toContain('composables/useIncentiveStats.js')
    // 接口定义、测试、测试替身、常量自己不在范围
    expect(scanned).not.toContain('api/system.js')
    expect(scanned).not.toContain('store/user.spec.js')
    expect(scanned).not.toContain('test-helpers/element-stubs.js')
    expect(scanned).not.toContain('utils/role-codes.js')
  })

  it('放行清单之外，没有文件再散写角色码做判定', () => {
    const hits = scanTree()
    const offenders = Object.keys(hits).filter((file) => !ALLOWED[file])
    expect(offenders.map((file) => `${file}: ${hits[file].join(', ')}`)).toEqual([])
  })

  it('放行清单不过期：每一条都还留着散写、都写明了原因（换完就删，不许只加不删）', () => {
    const hits = scanTree()
    expect(Object.keys(ALLOWED).filter((file) => !hits[file])).toEqual([])
    expect(Object.keys(ALLOWED).filter((file) => !ALLOWED[file].trim())).toEqual([])
    // 放行清单里写错路径也等于过期
    expect(Object.keys(ALLOWED).every((file) => scanned.includes(file.replace(/^src\//, '')))).toBe(true)
  })

  it('负例子：几种散写角色码的判定都认得出来', () => {
    expect(scanSource("return this.roles.includes('admin') || this.username === 'admin'")).toEqual(['roles.includes 里放字面量 @1'])
    expect(scanSource("return currentRole.value.roleCode !== 'admin'")).toEqual(['roleCode 与字面量比较 @1'])
    expect(scanSource("!userStore.isAdmin() && (userStore.roles || []).includes('06')")).toEqual(['roles.includes 里放字面量 @1'])
    expect(scanSource('if (role.roleCode === "06") {')).toEqual(['roleCode 与字面量比较 @1'])
    expect(scanSource("if (role.roleCode != '06') {")).toEqual(['roleCode 与字面量比较 @1'])
    expect(scanSource("(r.roleCode || '').startsWith('incentive_')")).toEqual(['roleCode.startsWith 里放字面量 @1'])
    // 一行里两种写法都记
    expect(scanSource("a.roleCode === 'x' || b.roles.includes('y')")).toEqual(['roles.includes 里放字面量 @1', 'roleCode 与字面量比较 @1'])
  })

  it('正例子：读常量的判定、账号名、不是拿角色码去比的，都不算', () => {
    expect(scanSource("return this.roles.includes(ROLE_CODES.ADMIN) || this.username === 'admin'")).toEqual([])
    expect(scanSource('return currentRole.value.roleCode !== ROLE_CODES.ADMIN')).toEqual([])
    expect(scanSource('return `ROLE:${currentRole.value.roleCode}`')).toEqual([])
    expect(scanSource('return this.roles.includes(role)')).toEqual([])
    expect(scanSource("const label = snap.roleCode ? `(${snap.roleCode})` : ''")).toEqual([])
    expect(scanSource("const editable = !role.roleCode.startsWith(PREFIX)")).toEqual([])
  })
})
