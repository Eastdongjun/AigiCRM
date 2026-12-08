import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { PickerStub, pickerStubs, pick } from '@/test-helpers/picker-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】公海池页的部门树筛选。
// 钉的是页面怎么接线(树选项来自 getScopeDepts、选了部门后重查列表并带上所选部门), 树控件用替身。

const state = vi.hoisted(() => ({
  store: { hasPermission: vi.fn(), refreshBadges: vi.fn() },
  push: vi.fn(),
  api: {
    getSeaList: vi.fn(),
    getSeaStatistics: vi.fn(),
    getVisibleSeaConfigs: vi.fn(),
    deleteSeaPool: vi.fn(),
    importSeaCustomers: vi.fn(),
    exportSeaCustomers: vi.fn(),
  },
  customerApi: { downloadImportTemplate: vi.fn() },
  systemApi: { getDictData: vi.fn(), getScopeDepts: vi.fn() },
  approvalApi: { submitApproval: vi.fn() },
  confirm: { confirmAction: vi.fn() },
  message: { success: vi.fn(), error: vi.fn(), warning: vi.fn() },
}))

vi.mock('@/store/user', () => ({ useUserStore: () => state.store }))
vi.mock('vue-router', () => ({ useRouter: () => ({ push: state.push }) }))
vi.mock('element-plus', () => ({ ElMessage: state.message }))
vi.mock('@/api/sea', () => ({
  getSeaList: state.api.getSeaList,
  getSeaStatistics: state.api.getSeaStatistics,
  getVisibleSeaConfigs: state.api.getVisibleSeaConfigs,
  deleteSeaPool: state.api.deleteSeaPool,
  importSeaCustomers: state.api.importSeaCustomers,
  exportSeaCustomers: state.api.exportSeaCustomers,
}))
vi.mock('@/api/customer', () => ({ downloadImportTemplate: state.customerApi.downloadImportTemplate }))
vi.mock('@/api/system', () => ({ getDictData: state.systemApi.getDictData, getScopeDepts: state.systemApi.getScopeDepts }))
vi.mock('@/api/approval', () => ({ submitApproval: state.approvalApi.submitApproval }))
vi.mock('@/utils/confirm', () => ({ confirmAction: state.confirm.confirmAction }))

import SeaIndex from './index.vue'

const stubs = {
  ...pickerStubs,
  'el-tree-select': PickerStub,
  'el-button': { props: ['disabled', 'loading', 'type', 'size', 'link'], template: '<button class="btn-stub"><slot /></button>' },
  'el-input': { template: '<input />' },
  'el-table': { template: '<div class="table"><slot /></div>' }, 'el-table-column': { template: '<div />' },
  'el-tag': { props: ['closable', 'size', 'type'], template: '<span class="tag"><slot /></span>' },
  'el-pagination': { template: '<div class="pager" />' },
  'el-dialog': { template: '<div class="el-stub"><slot name="header" /><slot /><slot name="footer" /></div>' },
  'el-upload': { template: '<div class="upload"><slot /><slot name="tip" /></div>' },
  'el-alert': { props: ['title', 'type'], template: '<div class="alert">{{ title }}</div>' },
  'el-icon': { template: '<i><slot /></i>' },
}

// 夹具: 部门/池名都是编的; 树形状照 /common/scope/depts 应答(deptName + children)
const DEPTS = [{ id: 11, deptName: '部门A', children: [{ id: 12, deptName: '办事处B' }] }]
const POOLS = [{ id: 5, poolName: '池A', regionNames: '' }]

const findTree = (wrapper) => wrapper.findAllComponents(PickerStub)
  .find((w) => w.attributes('data-placeholder') === '选择部门（含全部子部门）')

async function openPage() {
  const wrapper = mount(SeaIndex, { global: { stubs, directives: { loading: {} } } })
  await flushPromises()
  return wrapper
}

describe('sea/index.vue 部门树筛选的接线', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    state.store.hasPermission.mockReturnValue(false)
    state.api.getSeaList.mockResolvedValue({ data: { records: [], total: 0 } })
    state.api.getSeaStatistics.mockResolvedValue({ data: {} })
    state.api.getVisibleSeaConfigs.mockResolvedValue({ data: POOLS })
    state.systemApi.getScopeDepts.mockResolvedValue({ data: DEPTS })
    state.systemApi.getDictData.mockResolvedValue({ data: [] })
  })

  it('部门树渲染: 选项来自 getScopeDepts; 接口失败时不抛错、树控件仍在', async () => {
    const wrapper = await openPage()
    expect(state.systemApi.getScopeDepts).toHaveBeenCalledTimes(1)
    const tree = findTree(wrapper)
    expect(tree).toBeTruthy()
    expect(tree.attributes('data-placeholder')).toBe('选择部门（含全部子部门）')
    expect(tree.attributes('data-value')).toBe('null')
    wrapper.unmount()

    // 反向: 树接口失败 → 不抛错, 部门树占位照常渲染
    state.systemApi.getScopeDepts.mockRejectedValueOnce(new Error('500'))
    const wrapper2 = await openPage()
    expect(findTree(wrapper2)).toBeTruthy()
  })

  it('选部门后触发筛选重查: 请求带上所选部门并回到第 1 页', async () => {
    const wrapper = await openPage()
    const callsBefore = state.api.getSeaList.mock.calls.length

    // 用户在部门树下拉里选了「部门A」: 走 v-model + change 两条线(与真实树控件的顺序一致)
    const tree = findTree(wrapper)
    pick(tree, 11)
    tree.vm.$emit('change', 11)
    await flushPromises()
    expect(tree.attributes('data-value')).toBe('11')

    expect(state.api.getSeaList).toHaveBeenCalledTimes(callsBefore + 1)
    const lastQuery = state.api.getSeaList.mock.lastCall[0]
    expect(lastQuery.deptId).toBe(11)
    expect(lastQuery.current).toBe(1)
  })
})
