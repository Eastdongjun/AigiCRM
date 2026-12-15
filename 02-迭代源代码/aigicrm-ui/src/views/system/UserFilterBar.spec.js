import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { PickerStub, pickerStubs, pick } from '@/test-helpers/picker-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】人员管理筛选条(UserFilterBar.vue)的部门树:
// el-tree-select 从共享态(useUserList 组合式)拿树, 选部门后按整棵子树重查列表(deptIds)。
// 这里钉页面接线, 控件本身用替身; 真的组合式函数跑真数据流, 只 mock @/api 层。

const state = vi.hoisted(() => ({
  api: {
    getUserList: vi.fn(),
    getUserById: vi.fn(),
    createUser: vi.fn(),
    updateUser: vi.fn(),
    resetPassword: vi.fn(),
    deleteUser: vi.fn(),
    getDeptList: vi.fn(),
    getRoleList: vi.fn(),
    getPositionList: vi.fn(),
    getUserPositions: vi.fn(),
    assignUserPositions: vi.fn(),
  },
}))

vi.mock('@/api/system', () => state.api)
vi.mock('@/api/customer', () => ({ getSimpleUserList: vi.fn() }))
vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), warning: vi.fn(), info: vi.fn(), error: vi.fn() },
  ElMessageBox: { confirm: vi.fn(), alert: vi.fn() },
}))
// 筛选条只挂了离职交接/调动弹窗, 与本页测试无关, 打桩
vi.mock('./LifecycleDialog.vue', () => ({ default: { template: '<div class="lifecycle-stub" />' } }))

import UserFilterBar from './UserFilterBar.vue'
import { UserListKey, useUserList } from '@/composables/useUserList'
import { useUserStore } from '@/store/user'

const stubs = {
  ...pickerStubs,
  'el-tree-select': PickerStub,
  'el-button': { template: '<button class="btn-stub"><slot /></button>' },
  'el-input': true,
}

// 夹具: 部门名是编的, 形状照 getDeptList 应答(扁平列表, 由组合式建树)
const DEPTS = [
  { id: 1, parentId: 0, deptName: '集团总部', deptType: 1, sortOrder: 1 },
  { id: 11, parentId: 1, deptName: '部门A', deptType: 3, sortOrder: 1 },
  { id: 12, parentId: 11, deptName: '部门B', deptType: 4, sortOrder: 1 },
]

const treeStubOf = (wrapper) =>
  wrapper.findAllComponents(PickerStub).find(w => w.attributes('data-placeholder') === '全部部门')

/** 挂载筛选条: 组合式上下文由本测试实例化并 provide(与 user.vue 页面同一做法)。depts 传 Error 时模拟接口失败 */
/** @param {any} [depts] 部门列表；传 Error 时模拟接口失败 */
async function mountBar(depts = DEPTS) {
  setActivePinia(createPinia())
  const ctx = /** @type {any} */ (useUserList())
  if (depts instanceof Error) state.api.getDeptList.mockRejectedValue(depts)
  else state.api.getDeptList.mockResolvedValue({ data: depts })
  await ctx.loadDepts()
  await flushPromises()
  const wrapper = mount(UserFilterBar, { global: { stubs, provide: { [UserListKey]: ctx } } })
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
})

describe('system/UserFilterBar.vue 的部门筛选树接线', () => {
  it('部门树渲染组合式建好的树, 选择部门后按整棵子树触发筛选回调重查列表', async () => {
    const wrapper = await mountBar()
    const tree = treeStubOf(wrapper)
    expect(tree).toBeTruthy()
    // 树数据来自组合式的 deptTree(buildTree 建树后接到控件上)
    const treeData = /** @type {any} */ (tree.vm).$attrs.data
    expect(treeData).toHaveLength(1)
    expect(treeData[0].deptName).toBe('集团总部')
    expect(treeData[0].children.map(c => c.deptName)).toEqual(['部门A'])
    // 选「部门A」: 触发部门筛选回调 → 按部门及其下级(id 11,12)重查列表
    pick(tree, 11)
    tree.vm.$emit('change', 11)
    await flushPromises()
    expect(state.api.getUserList).toHaveBeenCalledTimes(1)
    expect(state.api.getUserList).toHaveBeenCalledWith({ current: 1, size: 30, keyword: '', status: null, deptIds: '11,12' })
  })

  it('部门接口失败: 筛选条照常渲染, 树为空, 不抛错', async () => {
    const wrapper = await mountBar(new Error('500'))
    const tree = treeStubOf(wrapper)
    expect(tree).toBeTruthy()
    expect(/** @type {any} */ (tree.vm).$attrs.data).toEqual([])
    expect(wrapper.text()).toContain('人员管理')
    expect(wrapper.text()).toContain('共 0 人')
  })
})

// 【PERM-CODE-TIER-DELTA-20261215】「新增用户」按钮看「用户新增」权限码, 不再要求组织管理员身份
// (权限一律「码 + 档位」: 能建在哪些部门由「用户管理」档位决定, 后端判; 按钮只看码)
describe('system/UserFilterBar.vue 的「新增用户」按钮门控', () => {
  /** 挂载筛选条并设好登录人的权限码 / 角色 / 组织管理员标记 */
  async function mountBarAs(permissions = [], roles = [], orgAdmin = false) {
    const wrapper = await mountBar()
    const store = useUserStore()
    store.permissions = new Set(permissions)
    store.roles = roles
    store.orgAdmin = orgAdmin
    await flushPromises()
    return wrapper
  }

  it('有「用户新增」码、既不是管理员也不是组织管理员: 按钮在', async () => {
    const wrapper = await mountBarAs(['system:user:add'], ['sales'], false)
    expect(wrapper.text()).toContain('新增用户')
  })

  it('是组织管理员、但没有「用户新增」码: 按钮不在(这个身份不再换来用户管理的入口)', async () => {
    const wrapper = await mountBarAs([], ['sales'], true)
    expect(wrapper.text()).not.toContain('新增用户')
  })

  it('系统管理员: 按钮在', async () => {
    const wrapper = await mountBarAs([], ['admin'], false)
    expect(wrapper.text()).toContain('新增用户')
  })

  it('只有「用户编辑」码: 没有新增按钮', async () => {
    const wrapper = await mountBarAs(['system:user:edit'], ['sales'], false)
    expect(wrapper.text()).not.toContain('新增用户')
  })
})
