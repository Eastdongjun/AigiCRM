import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { PickerStub, pickerStubs, pick } from '@/test-helpers/picker-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】数据概览页的部门树筛选。
// 钉的是页面怎么接线(树选项来自 getScopeDepts({module:'customer'})、选了部门后重新查询并带上所选部门), 树控件用替身。

const state = vi.hoisted(() => ({
  store: { hasPermission: vi.fn() },
  push: vi.fn(),
  api: { getAnalysis: vi.fn(), getScoreRanking: vi.fn(), getScopeDepts: vi.fn() },
}))

vi.mock('@/store/user', () => ({ useUserStore: () => state.store }))
vi.mock('vue-router', () => ({ useRouter: () => ({ push: state.push }) }))
// 30s 轮询/聚焦重拉与页面接线无关, mock 掉免得测试进程里挂着定时器
vi.mock('@/composables/useLiveRefresh', () => ({ useLiveRefresh: vi.fn() }))
vi.mock('@/api/statistics', () => ({ getAnalysis: state.api.getAnalysis }))
vi.mock('@/api/score', () => ({ getScoreRanking: state.api.getScoreRanking }))
vi.mock('@/api/system', () => ({ getScopeDepts: state.api.getScopeDepts }))

import StatisticsIndex from './index.vue'

const stubs = {
  ...pickerStubs,
  'el-tree-select': PickerStub,
  'el-button': { props: ['disabled', 'size', 'type'], template: '<button class="btn-stub"><slot /></button>' },
  'el-icon': { template: '<i><slot /></i>' },
}

// 夹具: 部门名是编的; 树形状照 /common/scope/depts 应答(deptName + children)
const DEPTS = [{ id: 11, deptName: '部门A', children: [{ id: 12, deptName: '办事处B' }] }]

const findTree = (wrapper) => wrapper.findAllComponents(PickerStub)
  .find((w) => w.attributes('data-placeholder') === '选择部门（含全部子部门）')

async function openPage() {
  const wrapper = mount(StatisticsIndex, { global: { stubs, directives: { loading: {} } } })
  await flushPromises()
  return wrapper
}

describe('statistics/index.vue 部门树筛选的接线', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    state.store.hasPermission.mockReturnValue(false)
    state.api.getAnalysis.mockResolvedValue({ data: {} })
    state.api.getScoreRanking.mockResolvedValue({ data: [] })
    state.api.getScopeDepts.mockResolvedValue({ data: DEPTS })
  })

  it('部门树渲染: 选项来自 getScopeDepts({module:customer}); 无 score:view 不发学分排名请求; 树接口失败不抛错', async () => {
    const wrapper = await openPage()
    // 统计按客户查看范围取数: 部门树带 customer 模块, 与分析接口同一次范围解析
    expect(state.api.getScopeDepts).toHaveBeenCalledWith({ module: 'customer' })
    expect(state.api.getAnalysis).toHaveBeenCalledTimes(1)
    expect(state.api.getScoreRanking).not.toHaveBeenCalled()
    const tree = findTree(wrapper)
    expect(tree).toBeTruthy()
    expect(tree.attributes('data-value')).toBe('null')
    wrapper.unmount()

    // 反向: 树接口失败 → 不抛错, 树控件照常渲染
    state.api.getScopeDepts.mockRejectedValueOnce(new Error('500'))
    const wrapper2 = await openPage()
    expect(findTree(wrapper2)).toBeTruthy()
  })

  it('选部门后触发查询: 请求带上所选部门', async () => {
    const wrapper = await openPage()
    const tree = findTree(wrapper)

    // 用户在部门树下拉里选了「部门A」: 走 v-model + change 两条线(与真实树控件的顺序一致)
    pick(tree, 11)
    tree.vm.$emit('change', 11)
    await flushPromises()
    expect(tree.attributes('data-value')).toBe('11')

    expect(state.api.getAnalysis).toHaveBeenCalledTimes(2)
    expect(state.api.getAnalysis.mock.lastCall[0]).toMatchObject({ deptId: 11, officeId: null })
  })
})
