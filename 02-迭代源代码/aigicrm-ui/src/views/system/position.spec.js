import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { pick } from '@/test-helpers/picker-stubs'
import { pageStubs, passThrough, findButton as btn, findPicker as pickerByPlaceholder, grantPermissions } from '@/test-helpers/element-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】岗位管理页(position.vue)的部门树:
// 弹窗里「所属组织」el-tree-select, 数据来自 getDeptTree; 新建岗位选组织后回填 orgId 并随保存提交。
// 这里钉页面接线, 控件用共用的替身(test-helpers/element-stubs.js、picker-stubs.js), 阶段 1 换 PersonPicker 后本文件一行不改。

const state = vi.hoisted(() => ({
  api: {
    getPositionList: vi.fn(),
    createPosition: vi.fn(),
    updatePosition: vi.fn(),
    deletePosition: vi.fn(),
    getRuleList: vi.fn(),
    getPositionRules: vi.fn(),
    updatePositionRules: vi.fn(),
    getDeptTree: vi.fn(),
  },
  message: { success: vi.fn(), warning: vi.fn(), error: vi.fn() },
}))

vi.mock('@/api/system', () => state.api)
vi.mock('element-plus', () => ({
  ElMessage: state.message,
  ElMessageBox: { confirm: vi.fn(() => Promise.resolve('confirm')) },
}))

import PositionPage from './position.vue'

const stubs = pageStubs({ 'el-card': passThrough })

// 夹具: 岗位/组织名都是编的
const POSITIONS = [{ id: 1, name: '岗位甲', code: 'pos_a', description: '', deptName: '部门A', ruleCount: 2, status: 1, sort: 1 }]
const ORG_TREE = [{ id: 1, deptName: '集团总部', children: [{ id: 11, deptName: '部门A' }] }]

beforeEach(() => {
  grantPermissions('system:position:add', 'system:position:edit', 'system:position:delete')
  vi.clearAllMocks()
  state.api.getPositionList.mockResolvedValue({ data: POSITIONS })
  state.api.getRuleList.mockResolvedValue({ data: [] })
  state.api.getDeptTree.mockResolvedValue({ data: ORG_TREE })
  state.api.createPosition.mockResolvedValue({ data: true })
})

describe('system/position.vue 的岗位列表与所属组织树接线', () => {
  it('岗位列表加载, 弹窗「所属组织」树来自 getDeptTree', async () => {
    const wrapper = mount(PositionPage, { global: { stubs } })
    await flushPromises()
    expect(state.api.getPositionList).toHaveBeenCalledTimes(1)
    expect(state.api.getDeptTree).toHaveBeenCalledTimes(1)
    expect(wrapper.text()).toContain('岗位甲')
    expect(wrapper.text()).toContain('部门A')
    expect(wrapper.text()).toContain('2 条规则')
    const orgTree = pickerByPlaceholder(wrapper, '选择组织（可选）')
    expect(orgTree).toBeTruthy()
    const treeData = /** @type {any} */ (orgTree.vm).$attrs.data
    expect(treeData[0].deptName).toBe('集团总部')
    expect(treeData[0].children.map(c => c.deptName)).toEqual(['部门A'])
  })

  it('新建岗位: 选组织后 orgId 回填, 保存随 createPosition 提交', async () => {
    const wrapper = mount(PositionPage, { global: { stubs } })
    await flushPromises()
    await btn(wrapper, '新增岗位').trigger('click')
    await flushPromises()
    expect(wrapper.find('.dialog[title="新增岗位"]').exists()).toBe(true)
    await wrapper.find('[data-placeholder="如：华东大区经理"]').setValue('岗位乙')
    await wrapper.find('[data-placeholder="如：east_manager"]').setValue('pos_b')
    const orgTree = pickerByPlaceholder(wrapper, '选择组织（可选）')
    pick(orgTree, 11)
    await flushPromises()
    expect(orgTree.attributes('data-value')).toBe('11')
    await btn(wrapper, '保存').trigger('click')
    await flushPromises()
    expect(state.api.createPosition).toHaveBeenCalledTimes(1)
    expect(state.api.createPosition).toHaveBeenCalledWith(expect.objectContaining({ name: '岗位乙', code: 'pos_b', orgId: 11 }))
    expect(state.message.success).toHaveBeenCalledWith('保存成功')
  })

  it('岗位列表接口失败: 页面不抛错, 其余加载(组织树)不受影响', async () => {
    state.api.getPositionList.mockRejectedValue(new Error('500'))
    const wrapper = mount(PositionPage, { global: { stubs } })
    await flushPromises()
    expect(wrapper.text()).toContain('岗位管理')
    expect(wrapper.text()).not.toContain('岗位甲')
    const orgTree = pickerByPlaceholder(wrapper, '选择组织（可选）')
    expect(/** @type {any} */ (orgTree.vm).$attrs.data).toEqual(ORG_TREE)
  })
})
