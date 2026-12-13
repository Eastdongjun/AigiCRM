import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { PickerStub, pickerStubs, pick } from '@/test-helpers/picker-stubs'
// 【PAGE-SKELETON-PROTABLE-CRUDDIALOG-DELTA-20261212 · 第八节，2026-12-13】假接口和替身改成和 pager.spec.js 共用的一份
// （原来写在这里；公海池页多了一份分页的用例，两份各抄一遍 Sonar 会算成重复行）。要写在 import 页面的前面。
import { state, pageStubs } from '@/test-helpers/sea-page'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】公海池页的部门树筛选。
// 钉的是页面怎么接线(树选项来自 getScopeDepts、选了部门后重查列表并带上所选部门), 树控件用替身。

import SeaIndex from './index.vue'

const stubs = {
  ...pickerStubs,
  ...pageStubs,
  'el-table': { template: '<div class="table"><slot /></div>' }, 'el-table-column': { template: '<div />' },
  'el-pagination': { template: '<div class="pager" />' },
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
