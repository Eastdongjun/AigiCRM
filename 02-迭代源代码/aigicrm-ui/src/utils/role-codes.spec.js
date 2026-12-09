import { describe, it, expect } from 'vitest'
import { resolve } from 'node:path'
import { ROLE_CODES } from './role-codes'
import { findInFiles, findInSource, listSourceFiles } from '../test-helpers/source-scan'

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

/** 还散写着角色码做判定的文件（相对 src）→ 原因 */
const ALLOWED = {
  'composables/useIncentiveStats.js': '按销售员角色码 06 过滤客户排行的销售视图（2026-09-29 裁决）。常量模块还没收 06，收的时候一并换掉',
  'views/system/PermGrantDialog.vue': '按角色码前缀 incentive_ 挑出激励授权专用角色。这是一类动态建的角色，不是固定角色码，不收常量',
}

// 不扫接口定义、测试替身和常量自己
const scanned = listSourceFiles(SRC, {
  exclude: (rel) => rel.startsWith('api/') || rel.startsWith('test-helpers/') || rel === 'utils/role-codes.js',
})

describe('按角色判定只许读 ROLE_CODES（优化执行计划 S4-2 防复发钉）', () => {
  it('扫描确实覆盖到了该扫的，也跳过了不该扫的', () => {
    expect(scanned.length).toBeGreaterThan(100)
    const inside = ['store/user.js', 'views/system/PermScopeManager.vue', 'composables/useIncentiveStats.js']
    const outside = ['api/system.js', 'store/user.spec.js', 'test-helpers/element-stubs.js', 'utils/role-codes.js']
    expect(inside.filter((file) => scanned.includes(file))).toEqual(inside)
    expect(outside.filter((file) => scanned.includes(file))).toEqual([])
  })

  it('放行清单之外，没有文件再散写角色码做判定', () => {
    const unlisted = Object.entries(findInFiles(SRC, scanned, BARE_ROLE_CHECKS)).filter(([file]) => !ALLOWED[file])
    expect(unlisted).toEqual([])
  })

  it('放行清单不过期：每一条都还留着散写、都写明了原因、路径也都在扫描范围里（换完就删，不许只加不删）', () => {
    const hits = findInFiles(SRC, scanned, BARE_ROLE_CHECKS)
    const problems = [
      ...Object.keys(ALLOWED).filter((file) => !hits[file]).map((file) => `${file} 已经不散写了，这一条登记要删`),
      ...Object.keys(ALLOWED).filter((file) => !ALLOWED[file].trim()).map((file) => `${file} 没写原因`),
      ...Object.keys(ALLOWED).filter((file) => !scanned.includes(file)).map((file) => `${file} 不在扫描范围里，路径写错了`),
    ]
    expect(problems).toEqual([])
  })

  it('负例子：几种散写角色码的判定都认得出来', () => {
    /** @type {Array<[string, string[]]>} */
    const cases = [
      ["return this.roles.includes('admin') || this.username === 'admin'", ['roles.includes 里放字面量 @1']],
      ["return currentRole.value.roleCode !== 'admin'", ['roleCode 与字面量比较 @1']],
      ["!userStore.isAdmin() && (userStore.roles || []).includes('06')", ['roles.includes 里放字面量 @1']],
      ['if (role.roleCode === "06") {', ['roleCode 与字面量比较 @1']],
      ["if (role.roleCode != '06') {", ['roleCode 与字面量比较 @1']],
      ["(r.roleCode || '').startsWith('incentive_')", ['roleCode.startsWith 里放字面量 @1']],
      // 一行里两种写法都记
      ["a.roleCode === 'x' || b.roles.includes('y')", ['roles.includes 里放字面量 @1', 'roleCode 与字面量比较 @1']],
    ]
    for (const [source, expected] of cases) {
      expect(findInSource(source, BARE_ROLE_CHECKS), source).toEqual(expected)
    }
  })

  it('正例子：读常量的判定、账号名、不是拿角色码去比的，都不算', () => {
    const fine = [
      "return this.roles.includes(ROLE_CODES.ADMIN) || this.username === 'admin'",
      'return currentRole.value.roleCode !== ROLE_CODES.ADMIN',
      'return `ROLE:${currentRole.value.roleCode}`',
      'return this.roles.includes(role)',
      "const label = snap.roleCode ? `(${snap.roleCode})` : ''",
      'const editable = !role.roleCode.startsWith(PREFIX)',
    ]
    expect(fine.filter((source) => findInSource(source, BARE_ROLE_CHECKS).length > 0)).toEqual([])
  })
})
