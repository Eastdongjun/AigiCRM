import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { PickerStub, pickerStubs, pick } from '@/test-helpers/picker-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】选人组件要替换的第 7 处: 人员表单的「直接上级」。
// 【P4 已替换】候选、搜索在 PersonPicker 和统一选人接口里; 「编辑时排除正在编辑的人」由页面传给组件(excludeIds)。
// 这里钉的是页面怎么接线(弹窗开出来、组件的参数是什么、选了谁、角色与岗位的选项从哪来), 控件本身用替身
// (见 test-helpers/picker-stubs.js)。「人员选项来自人员简单接口」的两条断言按单子第四节的例外, 改成了「组件的参数」。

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
import PersonPicker from '@/components/PersonPicker.vue'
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

// 夹具: 形状照各接口应答。角色是 roleName; 岗位是 name; 人员行是人员管理列表的形状。名字都是编的
const ROLES = [{ id: 1, roleName: '销售员' }, { id: 2, roleName: '行政专员' }]
const POSITIONS = [{ id: 11, name: '销售岗' }, { id: 12, name: '内勤岗' }]
const ROW = { id: 21, username: 't021', realName: '成员甲', phone: '13800000021', email: '', deptId: null, officeId: null, roleId: 1, managerId: 22, status: 1 }

/** 造好共享人员管理上下文(与 user.vue 同一工厂), 加载角色和岗位的选项, 打开弹窗(不传行 = 新增用户; 传行 = 编辑这个人) */
async function openUserDialog(row) {
  state.api.getRoleList.mockResolvedValue({ data: ROLES })
  state.api.getPositionList.mockResolvedValue({ data: POSITIONS })
  state.api.getDeptList.mockResolvedValue({ data: [] })
  state.api.getUserById.mockResolvedValue({ data: {} })
  state.api.getUserPositions.mockResolvedValue({ data: [] })
  const ctx = useUserList()
  await ctx.loadRoles()
  await ctx.loadPositions()
  const wrapper = mount(UserFormDialog, { global: { stubs, provide: { [UserListKey]: ctx } } })
  await ctx.openDialog(row)
  await flushPromises()
  return wrapper
}

// 直接上级是 PersonPicker, 角色 / 岗位还是下拉: 三个替身是同一个, 按占位文字找
const pickerByPlaceholder = (wrapper, placeholder) =>
  wrapper.findAllComponents(PickerStub).find(w => w.attributes('data-placeholder') === placeholder)
const optionsOf = (wrapper, placeholder) =>
  (pickerByPlaceholder(wrapper, placeholder)?.findAll('.opt') || []).map(o => o.text())

describe('system/UserFormDialog.vue 人员表单的下拉接线', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('打开新增弹窗: 直接上级是单选的 PersonPicker(含本人、不排除谁、可清空), 角色 / 岗位两个下拉照常加载选项', async () => {
    const wrapper = await openUserDialog()
    expect(wrapper.find('.dialog-title').text()).toBe('新增用户')
    const manager = wrapper.findComponent(PersonPicker)
    expect(manager.exists()).toBe(true)
    expect(manager.props('multiple')).toBe(false)
    expect(manager.props('includeSelf')).toBe(true)
    expect(manager.props('excludeIds')).toEqual([])
    expect(manager.props('placeholder')).toBe('选择上级')
    expect(manager.props('clearable')).toBe(true)
    expect(optionsOf(wrapper, '选择角色(可多选)')).toEqual(['销售员', '行政专员'])
    expect(optionsOf(wrapper, '选择岗位(可多选, 第一个为主岗位)')).toEqual(['销售岗', '内勤岗'])
    wrapper.unmount()
  })

  it('页面不再调旧的选人接口(候选由组件自己取)', async () => {
    await openUserDialog()
    expect(state.customerApi.getSimpleUserList).not.toHaveBeenCalled()
  })

  it('选直接上级后 managerId 回填为所选人员编号', async () => {
    const wrapper = await openUserDialog()
    const managerPicker = pickerByPlaceholder(wrapper, '选择上级')
    pick(managerPicker, 21)
    await flushPromises()
    expect(managerPicker?.attributes('data-value')).toBe('21')
    wrapper.unmount()
  })

  it('编辑已有用户: 回显现任上级, 排除正在编辑的这个人(上级不能是自己)', async () => {
    const wrapper = await openUserDialog(ROW)
    expect(wrapper.find('.dialog-title').text()).toBe('编辑用户')
    const manager = wrapper.findComponent(PersonPicker)
    expect(manager.props('modelValue')).toBe(22)
    expect(manager.props('excludeIds')).toEqual([21])
    wrapper.unmount()
  })

  it('页面不再从共享上下文里取候选人(取了就报错)', async () => {
    const guarded = new Proxy(useUserList(), {
      get: (target, key) => {
        if (key === 'userOptions') throw new Error('页面不该再取候选人列表')
        return target[/** @type {keyof typeof target} */ (key)]
      },
    })
    const wrapper = mount(UserFormDialog, { global: { stubs, provide: { [UserListKey]: guarded } } })
    expect(wrapper.find('.dialog-title').text()).toBe('新增用户')
    wrapper.unmount()
  })
})
