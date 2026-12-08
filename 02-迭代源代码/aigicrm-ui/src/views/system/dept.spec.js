import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { pick } from '@/test-helpers/picker-stubs'
import { pageStubs, findButton as btn, findPicker as pickerByPlaceholder, grantPermissions } from '@/test-helpers/element-stubs'
import { PICKER_PAGE_SIZE } from '@/utils/pagination'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】组织管理页(dept.vue)的三处控件接线:
// ①编辑组织时「负责人」下拉(从 /system/users 整页取人); ②组织管理员「添加用户」的 keyword 检索;
// ③弹窗里「上级组织」el-tree-select。这里钉页面接线: 选项从哪个接口来、检索/选择怎么回填、保存调什么。
// 控件用共用的替身(test-helpers/), 阶段 1 换 PersonPicker 后本文件一行不改。

const state = vi.hoisted(() => ({
  api: {
    getDeptTree: vi.fn(),
    createDept: vi.fn(),
    updateDept: vi.fn(),
    deleteDept: vi.fn(),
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

const stubs = pageStubs({
  'el-input': true,
  'el-popconfirm': { template: '<span><slot name="reference" /></span>' },
})

// 夹具: 名字都是编的, 形状照接口应答
const DEPT = { id: 1, parentId: 0, deptName: '部门A', deptType: 1, status: 1, sortOrder: 1, groupId: 5, leaderId: 7, leaderName: '成员甲' }
const GROUPS = [{ id: 5, groupName: '集团甲' }]
const USERS = [{ id: 7, realName: '成员甲', roleName: '角色甲' }, { id: 8, realName: '成员乙', roleName: '角色乙' }]
const ADMINS = [{ id: 21, userName: '成员甲' }]

async function mountPage() {
  const wrapper = mount(DeptPage, { global: { stubs } })
  await flushPromises()
  return wrapper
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
  it('编辑组织: 负责人下拉已按整页口径加载, 编辑回填现有负责人', async () => {
    state.api.getUserList.mockResolvedValue({ data: { records: USERS } })
    const wrapper = await mountPage()
    expect(state.api.getUserList).toHaveBeenCalledWith({ current: 1, size: PICKER_PAGE_SIZE })
    const leader = pickerByPlaceholder(wrapper, '选择负责人')
    expect(leader).toBeTruthy()
    expect(leader.findAll('.opt').map(o => o.text())).toEqual(['成员甲', '成员乙'])
    await btn(wrapper, '编辑').trigger('click')
    await flushPromises()
    expect(wrapper.find('.dialog[title="编辑部门"]').exists()).toBe(true)
    expect(leader.attributes('data-value')).toBe('7')
  })

  it('编辑时改选负责人再保存: 提交的负责人是新选的人', async () => {
    state.api.getUserList.mockResolvedValue({ data: { records: USERS } })
    const wrapper = await mountPage()
    await btn(wrapper, '编辑').trigger('click')
    await flushPromises()
    const leader = pickerByPlaceholder(wrapper, '选择负责人')
    pick(leader, 8)
    await flushPromises()
    expect(leader.attributes('data-value')).toBe('8')
    await btn(wrapper, '保存').trigger('click')
    await flushPromises()
    expect(state.api.updateDept).toHaveBeenCalledWith(1, expect.objectContaining({ deptName: '部门A', leaderId: 8 }))
    expect(state.message.success).toHaveBeenCalledWith('保存成功')
  })

  it('组织管理员「添加用户」: 输入关键词后请求带上 keyword, 选项回填, 添加走 addDeptAdmin', async () => {
    const KEYWORD_USERS = [{ id: 21, realName: '成员甲' }, { id: 22, realName: '成员乙' }]
    state.api.getUserList.mockImplementation((/** @type {any} */ params) => {
      if (params && 'keyword' in params) {
        return Promise.resolve({ data: { records: params.keyword ? KEYWORD_USERS.filter(u => u.realName.includes(params.keyword)) : KEYWORD_USERS } })
      }
      return Promise.resolve({ data: { records: USERS } })
    })
    const wrapper = await mountPage()
    await wrapper.findAll('.btn-stub').find(b => b.text().startsWith('管理')).trigger('click')
    await flushPromises()
    expect(wrapper.find('.dialog[title="组织管理员"]').exists()).toBe(true)
    expect(wrapper.text()).toContain('成员甲')
    const search = pickerByPlaceholder(wrapper, '搜索用户')
    expect(search).toBeTruthy()
    // @focus 落到替身根节点(未声明在 emits 里): 相当于点开下拉, 先首屏取全
    await search.trigger('focus')
    await flushPromises()
    expect(state.api.getUserList).toHaveBeenLastCalledWith({ keyword: '', size: PICKER_PAGE_SIZE })
    expect(search.findAll('.opt').map(o => o.text())).toEqual(['成员甲', '成员乙'])
    // PickerStub 没声明 filter-method prop(公共替身不改): 检索函数经 $attrs 透传, 取出来当作"用户输入关键词"驱动
    const attrs = /** @type {any} */ (search.vm).$attrs
    const filterMethod = attrs['filter-method'] || attrs['filterMethod']
    await filterMethod('成员甲')
    await flushPromises()
    expect(state.api.getUserList).toHaveBeenLastCalledWith({ keyword: '成员甲', size: PICKER_PAGE_SIZE })
    expect(search.findAll('.opt').map(o => o.text())).toEqual(['成员甲'])
    pick(search, 21)
    await flushPromises()
    expect(search.attributes('data-value')).toBe('21')
    await btn(wrapper, '添加').trigger('click')
    await flushPromises()
    expect(state.api.addDeptAdmin).toHaveBeenCalledWith(1, 21)
    expect(state.message.success).toHaveBeenCalledWith('添加成功')
  })

  it('取人接口失败: 不抛错, 负责人下拉为空且可留空保存, 路径不受阻', async () => {
    state.api.getUserList.mockRejectedValue(new Error('500'))
    state.api.getDeptTree.mockResolvedValue({ data: [{ ...DEPT, leaderId: null, leaderName: '' }] })
    const wrapper = await mountPage()
    expect(wrapper.text()).toContain('组织架构')
    const leader = pickerByPlaceholder(wrapper, '选择负责人')
    expect(leader.findAll('.opt')).toHaveLength(0)
    await btn(wrapper, '编辑').trigger('click')
    await flushPromises()
    expect(leader.attributes('data-value')).toBe('null')
    await btn(wrapper, '保存').trigger('click')
    await flushPromises()
    expect(state.api.updateDept).toHaveBeenCalledTimes(1)
    expect(state.api.updateDept).toHaveBeenCalledWith(1, expect.objectContaining({ deptName: '部门A', leaderId: null }))
    expect(state.message.success).toHaveBeenCalledWith('保存成功')
    expect(state.message.warning).not.toHaveBeenCalled()
  })
})
