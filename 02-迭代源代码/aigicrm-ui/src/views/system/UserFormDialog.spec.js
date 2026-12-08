import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { PickerStub, pickerStubs, pick } from '@/test-helpers/picker-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】选人组件要替换的第 7 处: 人员表单的「直接上级」。
// 这里钉的是页面怎么接线(三个下拉的选项从共享人员管理上下文来、选了谁、接口挂了有没有兜底),
// 控件本身用替身(见 test-helpers/picker-stubs.js)。换成 PersonPicker 之后, 这个文件一行不改, 应该照样全绿。

const state = vi.hoisted(() => ({
  api: {
    getUserList: vi.fn(), getUserById: vi.fn(), createUser: vi.fn(), updateUser: vi.fn(),
    resetPassword: vi.fn(), deleteUser: vi.fn(), getDeptList: vi.fn(), getRoleList: vi.fn(),
    getPositionList: vi.fn(), getUserPositions: vi.fn(), assignUserPositions: vi.fn(),
  },
  customerApi: { getSimpleUserList: vi.fn() },
  store: { hasPermission: vi.fn(() => true), isAdmin: vi.fn(() => true), userId: null },
}))

vi.mock('@/api/system', () => state.api)
vi.mock('@/api/customer', () => state.customerApi)
vi.mock('@/store/user', () => ({ useUserStore: () => state.store }))

import UserFormDialog from './UserFormDialog.vue'
import { UserListKey, useUserList } from '@/composables/useUserList'

const stubs = {
  ...pickerStubs,
  'el-dialog': { props: ['title', 'modelValue'], template: '<div class="dialog"><div class="dialog-title">{{ title }}</div><slot /><slot name="footer" /></div>' },
  'el-form': { template: '<form><slot /></form>' },
  'el-form-item': { props: ['label'], template: '<div class="form-item"><span class="label">{{ label }}</span><slot /></div>' },
  'el-row': { template: '<div><slot /></div>' },
  'el-col': { template: '<div><slot /></div>' },
  'el-cascader': { template: '<div class="el-stub el-cascader" />' },
  'el-input': true,
  'el-switch': true,
  'el-button': { template: '<button class="btn-stub"><slot /></button>' },
}

// 夹具: 形状照各接口应答。/customer/users/simple 只给 id 与 realName; 角色是 roleName; 岗位是 name。名字都是编的
const USERS = [{ id: 21, realName: '成员甲' }, { id: 22, realName: '成员乙' }]
const ROLES = [{ id: 1, roleName: '销售员' }, { id: 2, roleName: '行政专员' }]
const POSITIONS = [{ id: 11, name: '销售岗' }, { id: 12, name: '内勤岗' }]

/** 造好共享人员管理上下文(与 user.vue 同一工厂), 加载三个下拉的选项, 打开「新增用户」弹窗 */
async function openNewUserDialog(users = () => Promise.resolve({ data: USERS })) {
  state.customerApi.getSimpleUserList.mockImplementation(users)
  state.api.getRoleList.mockResolvedValue({ data: ROLES })
  state.api.getPositionList.mockResolvedValue({ data: POSITIONS })
  state.api.getDeptList.mockResolvedValue({ data: [] })
  const ctx = useUserList()
  await ctx.loadUserOptions()
  await ctx.loadRoles()
  await ctx.loadPositions()
  const wrapper = mount(UserFormDialog, { global: { stubs, provide: { [UserListKey]: ctx } } })
  ctx.openDialog()
  await flushPromises()
  return wrapper
}

const pickerByPlaceholder = (wrapper, placeholder) =>
  wrapper.findAllComponents(PickerStub).find(w => w.attributes('data-placeholder') === placeholder)
const optionsOf = (wrapper, placeholder) =>
  (pickerByPlaceholder(wrapper, placeholder)?.findAll('.opt') || []).map(o => o.text())

describe('system/UserFormDialog.vue 人员表单的下拉接线', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('打开新增弹窗: 直接上级 / 角色 / 岗位 三个下拉都已加载选项', async () => {
    const wrapper = await openNewUserDialog()
    expect(state.customerApi.getSimpleUserList).toHaveBeenCalledTimes(1)
    expect(wrapper.find('.dialog-title').text()).toBe('新增用户')
    expect(optionsOf(wrapper, '选择上级')).toEqual(['成员甲', '成员乙'])
    expect(optionsOf(wrapper, '选择角色(可多选)')).toEqual(['销售员', '行政专员'])
    expect(optionsOf(wrapper, '选择岗位(可多选, 第一个为主岗位)')).toEqual(['销售岗', '内勤岗'])
  })

  it('选直接上级后 managerId 回填为所选人员编号', async () => {
    const wrapper = await openNewUserDialog()
    const managerPicker = pickerByPlaceholder(wrapper, '选择上级')
    pick(managerPicker, 21)
    await flushPromises()
    expect(managerPicker?.attributes('data-value')).toBe('21')
  })

  it('候选人接口失败: 直接上级下拉为空、不抛错, 角色与岗位等其余字段照常可选', async () => {
    const wrapper = await openNewUserDialog(() => Promise.reject(new Error('500')))
    expect(state.customerApi.getSimpleUserList).toHaveBeenCalledTimes(1)
    expect(optionsOf(wrapper, '选择上级')).toEqual([])
    pick(pickerByPlaceholder(wrapper, '选择角色(可多选)'), [1])
    pick(pickerByPlaceholder(wrapper, '选择岗位(可多选, 第一个为主岗位)'), [11])
    await flushPromises()
    expect(pickerByPlaceholder(wrapper, '选择角色(可多选)')?.attributes('data-value')).toBe('[1]')
    expect(pickerByPlaceholder(wrapper, '选择岗位(可多选, 第一个为主岗位)')?.attributes('data-value')).toBe('[11]')
  })
})
