import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { PickerStub, pickerStubs, pick } from '@/test-helpers/picker-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】选人组件要替换的第 13 处: 权限中心「激励专项授权」。
// 这里钉的是弹窗怎么接线(组织→人员拼树从哪两个接口拼、勾了谁、确认时按什么载荷提交),
// 人员树用替身渲染与勾选, 角色下拉用替身(见 test-helpers/picker-stubs.js)。
// 换成新树/选人组件之后, 这个文件一行不改, 应该照样全绿。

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
import { usePermissionData } from '@/composables/usePermissionData'

// 人员树替身: 平铺渲染节点, 点击即勾选/取消(带 u 前缀的人员键), 并按真实组件的时机抛 check
const TreeStub = {
  name: 'TreeStub',
  props: { data: { type: Array, default: () => [] } },
  emits: ['check'],
  data() { return { checked: /** @type {any} */ ([]) } },
  methods: {
    flat(/** @type {any} */ list) {
      const out = /** @type {any} */ ([])
      const walk = (/** @type {any} */ nodes) => { for (const n of nodes || []) { out.push(n); walk(n.children) } }
      walk(list)
      return out
    },
    getCheckedKeys() { return [...this.checked] },
    setCheckedKeys(/** @type {any} */ keys) { this.checked = [...(keys || [])] },
    onNodeClick(/** @type {any} */ node) {
      const i = this.checked.indexOf(node.key)
      if (i >= 0) this.checked.splice(i, 1); else this.checked.push(node.key)
      this.$emit('check', node, {})
    },
  },
  template: '<div class="el-stub el-tree"><button v-for="n in flat(data)" :key="n.key" type="button" class="tree-node" :data-key="n.key" @click="onNodeClick(n)">{{ n.label }}</button></div>',
}

const stubs = {
  ...pickerStubs,
  'el-dialog': { props: ['modelValue'], template: '<div class="dialog"><slot name="header" /><slot /><slot name="footer" /></div>' },
  'el-icon': true,
  'el-scrollbar': { template: '<div class="scrollbar"><slot /></div>' },
  'el-tree': TreeStub,
  'el-collapse': { template: '<div class="collapse"><slot /></div>' },
  'el-collapse-item': { template: '<div class="collapse-item"><slot name="title" /><slot /></div>' },
  'el-tag': { props: ['type'], template: '<span class="tag"><slot /></span>' },
  'el-checkbox': true,
  'el-button': { template: '<button class="btn-stub"><slot /></button>' },
}

// 夹具: 部门树 + 人员(/system/users 形状, 带 deptId/roleId) + 角色列表。名字都是编的
const DEPTS = [{ id: 5, deptName: '部门A', children: [] }]
const USERS = [
  { id: 21, realName: '成员甲', username: 't001', deptId: 5, roleId: 1 },
  { id: 22, realName: '成员乙', username: 't002', deptId: 5, roleId: 2 },
]
const ROLES = [
  { id: 1, roleName: '销售员', roleCode: 'sale' },
  { id: 2, roleName: '激励查看', roleCode: 'incentive_view' },
]

/** 打开授权弹窗(走真实入口 openPermDialog, 触发拼树与人员加载)并挂载。
 * 每条用例结束必须 wrapper.unmount(): usePermissionData 是模块级单例, 树的 ref 也是共享的,
 * 两个挂载实例并存时共享 ref 会指到重渲染出来的空替身。 */
async function openPermGrantDialog() {
  state.req.get.mockImplementation((/** @type {any} */ url) => {
    const u = String(url)
    if (u === '/common/scope/depts') return Promise.resolve({ data: DEPTS })
    if (u.startsWith('/system/users')) return Promise.resolve({ data: { records: USERS } })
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

const rolePicker = (wrapper) =>
  wrapper.findAllComponents(PickerStub).find(w => String(w.attributes('data-placeholder')).includes('全员互看'))
const confirmButton = (wrapper) => wrapper.findAll('.btn-stub').find(b => b.text() === '确认授权')

describe('system/PermGrantDialog.vue 激励专项授权的接线', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('弹窗渲染且人员树已加载: 组织与人员来自部门范围与人员两个接口, 角色选项不含激励载体角色', async () => {
    const { wrapper } = await openPermGrantDialog()
    expect(wrapper.text()).toContain('添加激励专项授权')
    expect(state.req.get).toHaveBeenCalledWith('/common/scope/depts')
    expect(state.req.get).toHaveBeenCalledWith('/system/users', { params: { current: 1, size: 500 } })
    const nodeTexts = wrapper.findAll('.tree-node').map(n => n.text())
    expect(nodeTexts).toContain('部门A')
    expect(nodeTexts).toContain('成员甲 (t001)')
    expect(nodeTexts).toContain('成员乙 (t002)')
    // incentive_% 是内部载体角色, 不进批量授权的角色选项
    expect(rolePicker(wrapper)?.findAll('.opt').map(o => o.text())).toEqual(['销售员'])
    wrapper.unmount()
  })

  it('勾选两名人员与一个角色后确认: 合并展开成一次提交, 载荷含所选人员集合', async () => {
    const { wrapper } = await openPermGrantDialog()
    await wrapper.find('.tree-node[data-key="u21"]').trigger('click')
    await wrapper.find('.tree-node[data-key="u22"]').trigger('click')
    await flushPromises()
    expect(wrapper.findAll('.perm-tree-count')[0].text()).toBe('已选 2 人')
    expect(wrapper.find('.perm-grant-footer-count').text()).toContain('已选 2 人')
    pick(rolePicker(wrapper), [1])
    await flushPromises()

    await confirmButton(wrapper)?.trigger('click')
    await flushPromises()
    // 角色1的成员(成员甲)与显式勾选并集后终态相同, 合为一组一次提交
    expect(state.req.post).toHaveBeenCalledTimes(1)
    expect(state.req.post).toHaveBeenCalledWith('/incentive/permission/grant', expect.objectContaining({
      userIds: [21, 22], canViewShared: 1, canViewAll: 1, canEdit: 0, canDelete: 0,
    }))
    expect(state.message.success).toHaveBeenCalledWith('已授权 2 人')
    wrapper.unmount()
  })

  it('提交接口失败: 不提示成功、不弹授权失败以外的错, 走失败文案', async () => {
    const { wrapper } = await openPermGrantDialog()
    state.req.post.mockRejectedValue(new Error('500'))
    await wrapper.find('.tree-node[data-key="u22"]').trigger('click')
    await flushPromises()
    await confirmButton(wrapper)?.trigger('click')
    await flushPromises()
    expect(state.req.post).toHaveBeenCalledWith('/incentive/permission/grant', expect.objectContaining({ userIds: [22] }))
    expect(state.message.error).toHaveBeenCalledWith('授权失败')
    expect(state.message.success).not.toHaveBeenCalled()
    wrapper.unmount()
  })
})
