import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { PickerStub, pickerStubs, pick } from '@/test-helpers/picker-stubs'
import { treeStub } from '@/test-helpers/element-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】选人组件要替换的第 13 处: 权限中心「激励专项授权」。
// 【P4 已替换】三个区(可见性、编辑、删除)的人员名单从「组织 → 人员」复选树换成 PersonPicker(多选、含本人; 可见性区带全选)。
// 这里钉的是弹窗怎么接线(用的是组件、传了什么、选了谁、三个区的已选人数、确认时按什么载荷提交),
// 选人控件用替身(test-helpers/picker-stubs.js)。人员列表照旧取一次, 但只用来把角色展开成成员, 不是选人。

const state = vi.hoisted(() => ({
  req: { get: vi.fn(), post: vi.fn(), delete: vi.fn() },
  api: { getRoleList: vi.fn(), getMenuTree: vi.fn(), updateRole: vi.fn(), getPermissionMeta: vi.fn() },
  message: { success: vi.fn(), warning: vi.fn(), error: vi.fn(), info: vi.fn() },
}))

vi.mock('@/utils/request', () => ({ default: state.req }))
vi.mock('@/api/system', () => state.api)
vi.mock('@/store/user', () => ({ useUserStore: () => ({ scopeTiers: [] }) }))
vi.mock('element-plus', () => ({ ElMessage: state.message }))

import PermGrantDialog from './PermGrantDialog.vue'
import PersonPicker from '@/components/PersonPicker.vue'
import { usePermissionData } from '@/composables/usePermissionData'

const stubs = {
  ...pickerStubs,
  'el-dialog': { props: ['modelValue'], template: '<div class="dialog"><slot name="header" /><slot /><slot name="footer" /></div>' },
  'el-icon': true,
  // 页面不该再出现「组织 → 人员」的树; 替身留着, 谁再拼一棵树用例就红
  'el-tree': treeStub,
  'el-collapse': { template: '<div class="collapse"><slot /></div>' },
  'el-collapse-item': { template: '<div class="collapse-item"><slot name="title" /><slot /></div>' },
  'el-tag': { props: ['type'], template: '<span class="tag"><slot /></span>' },
  'el-checkbox': true,
  'el-button': { template: '<button class="btn-stub"><slot /></button>' },
}

// 夹具: 人员(/system/users 形状, 带 roleId) + 角色列表。名字都是编的
const USERS = [
  { id: 21, realName: '成员甲', username: 't001', deptId: 5, roleId: 1 },
  { id: 22, realName: '成员乙', username: 't002', deptId: 5, roleId: 2 },
]
const ROLES = [
  { id: 1, roleName: '销售员', roleCode: 'sale' },
  { id: 2, roleName: '激励查看', roleCode: 'incentive_view' },
]

/** 打开授权弹窗(走真实入口 openPermDialog)并挂载。usersFail 传了就让人员列表接口失败。
 * 每条用例结束必须 wrapper.unmount(): usePermissionData 是模块级单例, 三份名单也是共享的 */
async function openPermGrantDialog(usersFail) {
  state.req.get.mockImplementation((/** @type {any} */ url) => {
    const u = String(url)
    if (u.startsWith('/system/users')) return usersFail ? usersFail() : Promise.resolve({ data: { records: USERS } })
    return Promise.resolve({ data: [] })
  })
  state.req.post.mockResolvedValue({})
  state.api.getRoleList.mockResolvedValue({ data: ROLES })
  const ctx = usePermissionData()
  await ctx.openPermDialog()
  const wrapper = mount(PermGrantDialog, { global: { stubs } })
  await flushPromises()
  return { wrapper, ctx }
}

/** 三个区里的选人组件: 0 可见性、1 编辑、2 删除; 不够三个就当场报错, 用例算红 */
function pickers(wrapper) {
  const found = wrapper.findAllComponents(PersonPicker)
  if (found.length !== 3) throw new Error(`弹窗里应该有 3 个选人组件, 实际 ${found.length} 个`)
  return found
}
/** 可见性区的角色下拉(按占位符找; 选人替身和它长得一样, 不能按类名找) */
const rolePicker = (wrapper) => wrapper.findAllComponents(PickerStub).find(w => String(w.attributes('data-placeholder')).includes('全员互看'))
const confirmButton = (wrapper) => wrapper.findAll('.btn-stub').find(b => b.text() === '确认授权')
// 这个工程的编译目标不到 es2021, 没有 replaceAll
const noSpace = (/** @type {string} */ s) => s.split(' ').join('')
/** 三个区工具行里的「已选 N 人」, 依次是可见性、编辑、删除 */
const counts = (wrapper) => wrapper.findAll('.perm-tree-count').map(n => noSpace(n.text()))
const footerCount = (wrapper) => noSpace(wrapper.find('.perm-grant-footer-count').text())
const grantPosts = () => state.req.post.mock.calls.filter(c => c[0] === '/incentive/permission/grant').map(c => c[1])

describe('system/PermGrantDialog.vue 激励专项授权的接线', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('三个区各是一个多选的选人组件(含本人), 可见性区带全选; 页面不再拼「组织 → 人员」树; 角色选项不含激励载体角色', async () => {
    const { wrapper } = await openPermGrantDialog()
    expect(wrapper.text()).toContain('添加激励专项授权')
    const found = pickers(wrapper)
    expect(found.map(w => [w.props('multiple'), w.props('includeSelf'), w.props('selectAll')])).toEqual([
      [true, true, true], [true, true, false], [true, true, false],
    ])
    expect(found.every(w => w.props('modelValue').length === 0)).toBe(true)
    // 不再为选人拼树: 不调部门范围接口、页面上没有树; 人员列表照旧取一次(只用来把角色展开成成员)
    expect(state.req.get).not.toHaveBeenCalledWith('/common/scope/depts')
    expect(wrapper.findAll('.tree-node')).toHaveLength(0)
    expect(state.req.get.mock.calls.filter(c => String(c[0]).startsWith('/system/users'))).toHaveLength(1)
    expect(state.req.get).toHaveBeenCalledWith('/system/users', { params: { current: 1, size: 500 } })
    // incentive_% 是内部载体角色, 不进批量授权的角色选项
    expect(rolePicker(wrapper).findAll('.opt').map(o => o.text())).toEqual(['销售员'])
    wrapper.unmount()
  })

  it('可见性区选了一名人员和一个角色后确认: 角色在前端展开成成员, 与选的人合并成一次提交; 已选人数跟着变', async () => {
    const { wrapper } = await openPermGrantDialog()
    const [vis] = pickers(wrapper)
    pick(vis, [22])
    await flushPromises()
    expect(counts(wrapper)).toEqual(['已选1人', '已选0人', '已选0人'])
    expect(footerCount(wrapper)).toBe('已选1人')
    pick(rolePicker(wrapper), [1])
    await flushPromises()

    await confirmButton(wrapper)?.trigger('click')
    await flushPromises()
    // 角色1的成员是成员甲(21): 没有显式选, 是角色展开进来的; 与显式选的成员乙终态相同, 合为一组一次提交
    expect(grantPosts()).toEqual([
      { userIds: [22, 21], canViewShared: 1, canViewAll: 1, canEdit: 0, canDelete: 0 },
    ])
    expect(state.message.success).toHaveBeenCalledWith('已授权 2 人')
    wrapper.unmount()
  })

  it('编辑区、删除区各自选人: 确认时按人合并终态, 终态相同的合为一组', async () => {
    const { wrapper } = await openPermGrantDialog()
    const [, edit, del] = pickers(wrapper)
    pick(edit, [21])
    pick(del, [22])
    await flushPromises()
    expect(counts(wrapper)).toEqual(['已选0人', '已选1人', '已选1人'])
    expect(footerCount(wrapper)).toBe('已选2人')

    await confirmButton(wrapper)?.trigger('click')
    await flushPromises()
    expect(grantPosts()).toEqual([
      { userIds: [21], canViewShared: 1, canViewAll: 0, canEdit: 1, canDelete: 0 },
      { userIds: [22], canViewShared: 1, canViewAll: 0, canEdit: 0, canDelete: 1 },
    ])
    expect(state.message.success).toHaveBeenCalledWith('已授权 2 人')
    wrapper.unmount()
  })

  it('三个区的「清空」各清各的; 关掉再打开从头来', async () => {
    const { wrapper, ctx } = await openPermGrantDialog()
    const found = pickers(wrapper)
    pick(found[0], [21])
    pick(found[1], [22])
    pick(found[2], [21])
    await flushPromises()
    const clears = wrapper.findAll('.perm-tree-tools .btn-stub')
    expect(clears.map(b => b.text())).toEqual(['清空', '清空', '清空'])
    // 每个区的清空只清自己这一区
    await clears[0].trigger('click')
    await flushPromises()
    expect(found.map(w => w.props('modelValue'))).toEqual([[], [22], [21]])
    await clears[2].trigger('click')
    await flushPromises()
    expect(found.map(w => w.props('modelValue'))).toEqual([[], [22], []])
    await clears[1].trigger('click')
    await flushPromises()
    expect(found.map(w => w.props('modelValue'))).toEqual([[], [], []])

    // 关掉再打开: 从头来
    pick(found[0], [21])
    await flushPromises()
    await ctx.openPermDialog()
    await flushPromises()
    expect(found.map(w => w.props('modelValue'))).toEqual([[], [], []])
    expect(footerCount(wrapper)).toBe('已选0人')
    wrapper.unmount()
  })

  it('一个人、一个角色都没选就确认: 提示先选, 不提交', async () => {
    const { wrapper } = await openPermGrantDialog()
    await confirmButton(wrapper)?.trigger('click')
    await flushPromises()
    expect(state.message.warning).toHaveBeenCalledWith('请先在任一区块选择人员或角色')
    expect(state.req.post).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('提交接口失败: 不提示成功, 走失败文案', async () => {
    const { wrapper } = await openPermGrantDialog()
    state.req.post.mockRejectedValue(new Error('500'))
    const [vis] = pickers(wrapper)
    pick(vis, [22])
    await flushPromises()
    await confirmButton(wrapper)?.trigger('click')
    await flushPromises()
    expect(grantPosts()).toEqual([expect.objectContaining({ userIds: [22] })])
    expect(state.message.error).toHaveBeenCalledWith('授权失败')
    expect(state.message.success).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('人员列表接口失败: 选人不受影响(候选由组件自己取), 明确选的人照常提交', async () => {
    const { wrapper } = await openPermGrantDialog(() => Promise.reject(new Error('500')))
    const [vis] = pickers(wrapper)
    pick(vis, [22])
    await flushPromises()
    expect(counts(wrapper)).toEqual(['已选1人', '已选0人', '已选0人'])

    await confirmButton(wrapper)?.trigger('click')
    await flushPromises()
    expect(grantPosts()).toEqual([expect.objectContaining({ userIds: [22], canViewShared: 1, canViewAll: 1 })])
    expect(state.message.success).toHaveBeenCalledWith('已授权 1 人')
    wrapper.unmount()
  })
})
