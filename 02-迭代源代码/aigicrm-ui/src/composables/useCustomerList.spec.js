import { describe, expect, it, vi, beforeEach } from 'vitest'
import { readFileSync } from 'node:fs'
import { flushPromises } from '@vue/test-utils'

const state = vi.hoisted(() => ({
  routeQuery: {},
  userStore: {
    hasPermission: () => false,
    userId: 1,
    roleName: '',
    fetchUserInfo: vi.fn(),
  },
  api: {
    getScopeDepts: vi.fn(),
    getScopeUsers: vi.fn(),
    getDeptList: vi.fn().mockResolvedValue({ data: [] }),
    getDictData: vi.fn().mockResolvedValue({ data: [] }),
  },
}))

vi.mock('vue-router', () => ({
  useRouter: () => ({ replace: vi.fn().mockResolvedValue(undefined), push: vi.fn() }),
  useRoute: () => ({ query: state.routeQuery }),
}))
vi.mock('@/store/user', () => ({ useUserStore: () => state.userStore }))
vi.mock('@/api/system', () => state.api)
vi.mock('@/api/customer', () => ({
  getCustomerList: vi.fn().mockResolvedValue({ data: { records: [], total: 0 } }),
  getCustomerStatistics: vi.fn().mockResolvedValue({ data: {} }),
  getCustomerListCountsByFilter: vi.fn().mockResolvedValue({ data: {} }),
  releaseCustomer: vi.fn(),
  deleteCustomer: vi.fn(),
  archiveCustomer: vi.fn(),
  restoreCustomer: vi.fn(),
}))

import { CUSTOMER_LIST_DEFAULT_TAB, CUSTOMER_ALL_COLS, useCustomerList } from './useCustomerList'

// 【⑬A 2026-10-17 用户裁决】客户列表默认页签 'innovate'→'all' 钉：
// 成熟创新=0 的销售员(14/31)打开列表即空表(一线销售员反馈案例)，裁决默认展示全部。
// 此前无任何钉，历史设计"首屏展核心客户"悄悄存活至今——默认值变更按欠账七式①补钉。
describe('客户列表默认页签', () => {
  it("默认页签='all'（全部），不得回退 'innovate'", () => {
    expect(CUSTOMER_LIST_DEFAULT_TAB).toBe('all')
  })

  it('默认页签不是任何具体分类页签（首屏不得按 devType 收窄）', () => {
    expect(['innovate', 'break', 'found', 'engineering']).not.toContain(CUSTOMER_LIST_DEFAULT_TAB)
  })
})

// 【全局债务审计 B4 2026-10-20】列设置白名单一致性：
// MainTable 所有 vis('x') 门控列的 x 必须存在于白名单——
// 缺位=该列被 v-if 永久隐藏, 且列设置器只遍历白名单, 用户没有任何开关能打开。
describe('客户列表列设置白名单一致性', () => {
  it("MainTable 的每个 vis('x') 列都必须在白名单内", () => {
    const whitelist = new Set(CUSTOMER_ALL_COLS.map((c) => c.key))
    // vitest cwd = aigicrm-ui 根; jsdom 下 import.meta.url 非 file 协议, 用 cwd 相对路径
    const mainTableSrc = readFileSync('src/views/customer/MainTable.vue', 'utf-8')
    const usedKeys = [...new Set([...mainTableSrc.matchAll(/vis\('([a-zA-Z]+)'\)/g)].map((m) => m[1]))]
    expect(usedKeys.length).toBeGreaterThan(0)
    const missing = usedKeys.filter((k) => !whitelist.has(k))
    expect(missing, `白名单缺少列: ${missing.join(', ')}（对应列永久隐藏且设置器无开关）`).toEqual([])
  })

  it('负责人/上级两列在白名单内（B4 修复本体）', () => {
    const keys = CUSTOMER_ALL_COLS.map((c) => c.key)
    expect(keys).toContain('ownerName')
    expect(keys).toContain('managerName')
  })
})

// 范围树夹具：集团 → 办事处 → 销售部
const TREE = [{
  id: 1, deptName: '集团',
  children: [{ id: 11, deptName: '办事处', children: [{ id: 12, deptName: '销售部' }] }],
}]
const ONLY_OWN_DEPT = [{ id: 12, deptName: '销售部' }]
const people = (n) => Array.from({ length: n }, (_, i) => ({ id: i + 1, realName: `成员${i + 1}`, deptId: 11 }))

/** 建一份客户列表上下文并加载筛选项 */
async function newContext() {
  const ctx = /** @type {any} */ (useCustomerList())
  await ctx.loadFilterData()
  await flushPromises()
  return ctx
}

// 【FILTER-OPTIONS-DELTA-20261207】高级筛选的"负责人 / 人员 / 部门"选项按客户模块的数据范围给：
// 后端按列表同一次范围解析返回（/common/scope/*?module=customer），前端不再比档位、不读托管组织。
// 此前只有客户范围=全部才取人，其余 27 个账号是空下拉；全公司范围的非管理员部门树只有 1 个节点。
describe('客户列表高级筛选项按客户数据范围给', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    state.routeQuery = {}
    state.api.getDeptList.mockResolvedValue({ data: [] })
    state.api.getDictData.mockResolvedValue({ data: [] })
  })

  it('人员与部门取自范围感知接口，并带 customer 模块（与客户列表同一次范围解析）', async () => {
    state.api.getScopeDepts.mockResolvedValue({ data: TREE })
    state.api.getScopeUsers.mockResolvedValue({ data: people(30) })
    const ctx = await newContext()
    expect(state.api.getScopeDepts).toHaveBeenCalledWith({ module: 'customer' })
    expect(state.api.getScopeUsers).toHaveBeenCalledWith({ module: 'customer' })
    expect(ctx.canFilterByOrg.value).toBe(true)
    expect(ctx.canFilterByUsers.value).toBe(true)
    expect(ctx.filterUserOptions.value).toHaveLength(30)
  })

  it('范围内只有本人：负责人与人员下拉隐藏', async () => {
    state.api.getScopeDepts.mockResolvedValue({ data: TREE })
    state.api.getScopeUsers.mockResolvedValue({ data: people(1) })
    const ctx = await newContext()
    expect(ctx.canFilterByUsers.value).toBe(false)
  })

  it('范围内只有一个部门：部门筛选隐藏（筛谁都一样）', async () => {
    state.api.getScopeDepts.mockResolvedValue({ data: ONLY_OWN_DEPT })
    state.api.getScopeUsers.mockResolvedValue({ data: people(8) })
    const ctx = await newContext()
    expect(ctx.canFilterByOrg.value).toBe(false)
    expect(ctx.canFilterByUsers.value).toBe(true)
  })

  it('接口失败不抛错，筛选项保持隐藏', async () => {
    state.api.getScopeDepts.mockRejectedValue(new Error('500'))
    state.api.getScopeUsers.mockRejectedValue(new Error('500'))
    const ctx = await newContext()
    expect(ctx.canFilterByOrg.value).toBe(false)
    expect(ctx.canFilterByUsers.value).toBe(false)
  })

  it('统计页下钻带来的办事处名在范围内：展开为该组织及全部子部门', async () => {
    state.routeQuery = { office: '办事处' }
    state.api.getScopeDepts.mockResolvedValue({ data: TREE })
    state.api.getScopeUsers.mockResolvedValue({ data: people(8) })
    const ctx = await newContext()
    expect(ctx.advFilter.orgIds).toEqual([11, 12])
  })

  it('下钻的办事处不在范围内：静默放弃，不加筛选条件', async () => {
    state.routeQuery = { office: '范围外的办事处' }
    state.api.getScopeDepts.mockResolvedValue({ data: TREE })
    state.api.getScopeUsers.mockResolvedValue({ data: people(8) })
    const ctx = await newContext()
    expect(ctx.advFilter.orgIds).toEqual([])
  })

  it('权限变更后重取筛选项，与列表同时刷新', async () => {
    state.api.getScopeDepts.mockResolvedValue({ data: TREE })
    state.api.getScopeUsers.mockResolvedValue({ data: people(1) })
    const ctx = await newContext()
    expect(ctx.canFilterByUsers.value).toBe(false)
    state.api.getScopeUsers.mockResolvedValue({ data: people(8) })
    await ctx.onPermissionChanged()
    await flushPromises()
    expect(state.api.getScopeUsers).toHaveBeenCalledTimes(2)
    expect(ctx.canFilterByUsers.value).toBe(true)
  })

  it('下钻的办事处只解析一次：用户清掉筛选后，重取选项不会再把它加回去', async () => {
    state.routeQuery = { office: '办事处' }
    state.api.getScopeDepts.mockResolvedValue({ data: TREE })
    state.api.getScopeUsers.mockResolvedValue({ data: people(8) })
    const ctx = await newContext()
    expect(ctx.advFilter.orgIds).toEqual([11, 12])
    ctx.clearAdvFilter()
    await ctx.onPermissionChanged()
    await flushPromises()
    expect(ctx.advFilter.orgIds).toEqual([])
  })
})

// 【FILTER-OPTIONS-DELTA-20261207】源码钉：筛选项的门槛不在前端算——
// 不比档位（含 PERM-SCOPE-DELTA-20261202 的两条反钉）、不读 /auth/info 从不下发的托管组织、不取集团全量人员。
describe('客户列表筛选用到的数据范围', () => {
  it('loadFilterData 按客户模块的数据范围取人取部门，前端不比档位', () => {
    const src = readFileSync('src/composables/useCustomerList.js', 'utf-8')
    expect(src).toContain("getScopeDepts({ module: 'customer' })")
    expect(src).toContain("getScopeUsers({ module: 'customer' })")
    expect(src).not.toContain('userStore.managedOrgIds')
    expect(src).not.toMatch(/userStore\.(dataScope|moduleScope|widestTier)\b/)
    expect(src).not.toMatch(/ds === '(all|org_and_children)'/)
    expect(src).not.toContain('getSimpleUserList')
  })
})
