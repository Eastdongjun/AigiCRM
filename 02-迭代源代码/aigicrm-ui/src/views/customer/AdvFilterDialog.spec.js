import { describe, expect, it, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'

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

import AdvFilterDialog from './AdvFilterDialog.vue'
import { CustomerListKey, useCustomerList } from '@/composables/useCustomerList'

// Element Plus 组件最小桩: 只保留"筛选项标签渲染出来没有"这一层可观察的行为
const stubs = {
  'el-dialog': { template: '<div><slot /></div>' },
  'el-tabs': { template: '<div><slot /></div>' },
  'el-tab-pane': { template: '<div><slot /></div>' },
  'el-form': { template: '<form><slot /></form>' },
  'el-form-item': { props: ['label'], template: '<div class="form-item"><span class="label">{{ label }}</span><slot /></div>' },
  'el-row': { template: '<div><slot /></div>' },
  'el-col': { template: '<div><slot /></div>' },
  'el-select': { template: '<div class="select"><slot /></div>' },
  'el-option': { template: '<div />' },
  'el-input': true,
  'el-date-picker': true,
  'el-divider': true,
  'el-tree-select': true,
  'el-empty': { template: '<div class="empty" />' },
}

const TREE = [{
  id: 1, deptName: '集团',
  children: [{ id: 11, deptName: '办事处', children: [{ id: 12, deptName: '销售部' }] }],
}]
const people = (n) => Array.from({ length: n }, (_, i) => ({ id: i + 1, realName: `成员${i + 1}`, deptId: 11 }))

/** 用真实的客户列表上下文(接口已替换)挂载高级筛选弹窗 */
async function mountDialog(userCount, tree) {
  state.api.getScopeDepts.mockResolvedValue({ data: tree })
  state.api.getScopeUsers.mockResolvedValue({ data: people(userCount) })
  const ctx = /** @type {any} */ (useCustomerList())
  await ctx.loadFilterData()
  await flushPromises()
  return mount(AdvFilterDialog, { global: { stubs, provide: { [CustomerListKey]: ctx } } })
}

// 【FILTER-OPTIONS-DELTA-20261207】高级筛选的"负责人"此前无条件显示: 选项只在客户范围=全部时才加载,
// 其余账号点开是一个空下拉。现在它与"人员"共用一组选项(范围内的人), 只有本人可选时两个下拉都不显示。
describe('customer/AdvFilterDialog.vue 筛选项的显示', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    state.routeQuery = {}
  })

  it('范围内有别人: 负责人 / 人员 / 部门 筛选项都显示', async () => {
    const wrapper = await mountDialog(30, TREE)
    const labels = wrapper.findAll('.form-item .label').map(w => w.text())
    expect(labels).toContain('负责人')
    expect(labels).toContain('人员')
    expect(labels).toContain('所属部门')
    expect(labels).toContain('组织')
    expect(wrapper.find('.empty').exists()).toBe(false)
  })

  it('范围内只有本人: 负责人与人员下拉不显示(此前"负责人"是个空下拉)', async () => {
    const wrapper = await mountDialog(1, TREE)
    const labels = wrapper.findAll('.form-item .label').map(w => w.text())
    expect(labels).not.toContain('负责人')
    expect(labels).not.toContain('人员')
    // 部门树有多个节点, 部门筛选仍在
    expect(labels).toContain('所属部门')
    expect(labels).toContain('组织')
  })

  it('范围内只有一个部门: 部门筛选也不显示, 给出说明', async () => {
    const wrapper = await mountDialog(1, [{ id: 12, deptName: '销售部' }])
    const labels = wrapper.findAll('.form-item .label').map(w => w.text())
    expect(labels).not.toContain('负责人')
    expect(labels).not.toContain('所属部门')
    expect(labels).not.toContain('组织')
    expect(wrapper.find('.empty').exists()).toBe(true)
  })
})
