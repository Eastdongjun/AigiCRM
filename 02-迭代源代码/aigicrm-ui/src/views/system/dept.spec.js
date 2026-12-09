import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { pick } from '@/test-helpers/picker-stubs'
import { pageStubs, findButton as btn, findPicker as pickerByPlaceholder, grantPermissions } from '@/test-helpers/element-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】组织管理页(dept.vue)的三处控件接线:
// ①编辑组织时「负责人」; ②组织管理员「添加用户」; ③弹窗里「上级组织」el-tree-select。
// 【P4 已替换】前两处换成 PersonPicker(都是单选、含本人): 候选、搜索在组件和统一选人接口里, 页面不再调人员管理列表。
// 这里钉页面接线: 用的是组件、传了什么、选了谁、保存调什么; 控件用共用的替身(test-helpers/)。
// 「选项从哪个接口来、关键词检索」那几条按单子第四节的例外, 改成了「用的是组件、页面不再自己取人」。

const state = vi.hoisted(() => ({
  api: {
    getDeptTree: vi.fn(),
    createDept: vi.fn(),
    updateDept: vi.fn(),
    deleteDept: vi.fn(),
    // 页面已经不调它了; 留着替身是为了断言「不再借人员管理列表取人」
    getUserList: vi.fn(),
    getGroupList: vi.fn(),
    getDeptAdmins: vi.fn(),
    addDeptAdmin: vi.fn(),
    removeDeptAdmin: vi.fn(),
  },
  message: { success: vi.fn(), warning: vi.fn(), error: vi.fn() },
}))

vi.mock('@/api/system', () => state.api)
vi.mock('element-plus', () => ({
  ElMessage: state.message,
  ElMessageBox: { confirm: vi.fn(() => Promise.resolve('confirm')) },
}))

import DeptPage from './dept.vue'
import PersonPicker from '@/components/PersonPicker.vue'

const stubs = pageStubs({
  'el-input': true,
  'el-popconfirm': { template: '<span><slot name="reference" /></span>' },
})

// 夹具: 名字都是编的, 形状照接口应答
const DEPT = { id: 1, parentId: 0, deptName: '部门A', deptType: 1, status: 1, sortOrder: 1, groupId: 5, leaderId: 7, leaderName: '成员甲' }
const GROUPS = [{ id: 5, groupName: '集团甲' }]
const ADMINS = [{ id: 21, userName: '成员甲' }]

async function mountPage() {
  const wrapper = mount(DeptPage, { global: { stubs } })
  await flushPromises()
  return wrapper
}

/** 页面上某个占位文字的选人组件(负责人、添加用户两个都是); 没有就当场报错, 用例算红 */
function personPicker(wrapper, placeholder) {
  const found = wrapper.findAllComponents(PersonPicker).find(w => w.props('placeholder') === placeholder)
  if (!found) throw new Error('页面上没有占位文字是「' + placeholder + '」的选人组件')
  return found
}

/** 打开「管理」弹窗(夹具里只有一行组织) */
async function openAdminDialog(wrapper) {
  await wrapper.findAll('.btn-stub').find(b => b.text().startsWith('管理')).trigger('click')
  await flushPromises()
  expect(wrapper.find('.dialog[title="组织管理员"]').exists()).toBe(true)
}

beforeEach(() => {
  grantPermissions('system:dept:edit', 'system:dept:add', 'system:dept:delete')
  vi.clearAllMocks()
  state.api.getDeptTree.mockResolvedValue({ data: [DEPT] })
  state.api.getDeptAdmins.mockResolvedValue({ data: ADMINS })
  state.api.getGroupList.mockResolvedValue({ data: GROUPS })
  state.api.updateDept.mockResolvedValue({ data: true })
  state.api.addDeptAdmin.mockResolvedValue({ data: true })
})

describe('system/dept.vue 组织管理的选人/部门树接线', () => {
  it('编辑组织: 负责人是单选的 PersonPicker(含本人、可清空), 回填现有负责人; 集团归属还是下拉、选项照常', async () => {
    const wrapper = await mountPage()
    await btn(wrapper, '编辑').trigger('click')
    await flushPromises()
    expect(wrapper.find('.dialog[title="编辑部门"]').exists()).toBe(true)
    const leader = personPicker(wrapper, '选择负责人')
    expect(leader.props('multiple')).toBe(false)
    expect(leader.props('includeSelf')).toBe(true)
    expect(leader.props('clearable')).toBe(true)
    expect(leader.props('modelValue')).toBe(7)
    expect(pickerByPlaceholder(wrapper, '选择所属集团').findAll('.opt').map(o => o.text())).toEqual(['集团甲'])
    wrapper.unmount()
  })

  it('编辑时改选负责人再保存: 提交的负责人是新选的人', async () => {
    const wrapper = await mountPage()
    await btn(wrapper, '编辑').trigger('click')
    await flushPromises()
    pick(personPicker(wrapper, '选择负责人'), 8)
    await flushPromises()
    expect(personPicker(wrapper, '选择负责人').props('modelValue')).toBe(8)
    await btn(wrapper, '保存').trigger('click')
    await flushPromises()
    expect(state.api.updateDept).toHaveBeenCalledWith(1, expect.objectContaining({ deptName: '部门A', leaderId: 8 }))
    expect(state.message.success).toHaveBeenCalledWith('保存成功')
    wrapper.unmount()
  })

  it('负责人可以留空: 没选负责人也能保存', async () => {
    state.api.getDeptTree.mockResolvedValue({ data: [{ ...DEPT, leaderId: null, leaderName: '' }] })
    const wrapper = await mountPage()
    await btn(wrapper, '编辑').trigger('click')
    await flushPromises()
    expect(personPicker(wrapper, '选择负责人').props('modelValue')).toBeNull()
    await btn(wrapper, '保存').trigger('click')
    await flushPromises()
    expect(state.api.updateDept).toHaveBeenCalledTimes(1)
    expect(state.api.updateDept).toHaveBeenCalledWith(1, expect.objectContaining({ deptName: '部门A', leaderId: null }))
    expect(state.message.success).toHaveBeenCalledWith('保存成功')
    expect(state.message.warning).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('编辑时改选上级部门再保存: 组织树来自 getDeptTree, 提交的上级是新选的组织', async () => {
    // 办事处(1)现在挂在大区乙(3)下。页面保存前有自己的层级校验(办事处只能挂在大区下), 所以改挂到另一个大区(4)
    state.api.getDeptTree.mockResolvedValue({ data: [
      { ...DEPT, deptName: '办事处甲', deptType: 3, parentId: 3 },
      { ...DEPT, id: 3, deptName: '大区乙', deptType: 2, parentId: 0, leaderId: null, leaderName: '' },
      { ...DEPT, id: 4, deptName: '大区丙', deptType: 2, parentId: 0, leaderId: null, leaderName: '' },
    ] })
    const wrapper = await mountPage()
    await btn(wrapper, '编辑').trigger('click')
    await flushPromises()
    const parent = pickerByPlaceholder(wrapper, '根节点')
    if (!parent) throw new Error('页面上没有占位文字是「根节点」的组织树下拉')
    const treeData = /** @type {any} */ (parent.vm).$attrs.data
    expect(treeData.map((d) => d.deptName)).toEqual(['办事处甲', '大区乙', '大区丙'])
    expect(parent.props('modelValue')).toBe(3)
    pick(parent, 4)
    await flushPromises()
    await btn(wrapper, '保存').trigger('click')
    await flushPromises()
    expect(state.api.updateDept).toHaveBeenCalledWith(1, expect.objectContaining({ deptName: '办事处甲', parentId: 4 }))
    wrapper.unmount()
  })

  it('页面不再借人员管理列表取人: 打开编辑、管理两个弹窗都不调它(候选由组件自己取)', async () => {
    const wrapper = await mountPage()
    await btn(wrapper, '编辑').trigger('click')
    await flushPromises()
    await openAdminDialog(wrapper)
    expect(state.api.getUserList).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('组织管理员「添加用户」: 是单选的 PersonPicker(含本人); 管理员名单照常显示', async () => {
    const wrapper = await mountPage()
    await openAdminDialog(wrapper)
    expect(wrapper.text()).toContain('成员甲')
    expect(personPicker(wrapper, '选择用户').props('multiple')).toBe(false)
    expect(personPicker(wrapper, '选择用户').props('includeSelf')).toBe(true)
    wrapper.unmount()
  })

  it('添加组织管理员: 选了人点「添加」走 addDeptAdmin, 添加后输入框清空', async () => {
    const wrapper = await mountPage()
    await openAdminDialog(wrapper)
    const add = personPicker(wrapper, '选择用户')
    pick(add, 21)
    await flushPromises()
    expect(add.props('modelValue')).toBe(21)
    await btn(wrapper, '添加').trigger('click')
    await flushPromises()
    expect(state.api.addDeptAdmin).toHaveBeenCalledWith(1, 21)
    expect(state.message.success).toHaveBeenCalledWith('添加成功')
    expect(add.props('modelValue')).toBeNull()
    wrapper.unmount()
  })

  it('没选人就点「添加」: 不调接口、不提示', async () => {
    const wrapper = await mountPage()
    await openAdminDialog(wrapper)
    await btn(wrapper, '添加').trigger('click')
    await flushPromises()
    expect(state.api.addDeptAdmin).not.toHaveBeenCalled()
    expect(state.message.success).not.toHaveBeenCalled()
    wrapper.unmount()
  })
})
