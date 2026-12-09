import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { PickerStub } from '@/test-helpers/picker-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】组织调动的「目标部门」是部门树(el-tree-select,
// 部门树 13 处之一, 数据来自人员管理共享上下文的 deptTree)。选人处的接线在 transfer-gate 里钉, 这里只钉树:
// 树渲染出来、选了节点之后 move.toDeptId 回填。控件用替身, 换成新部门树组件后这个文件一行不改照样全绿。

const state = vi.hoisted(() => ({
  store: { hasPermission: vi.fn(() => true), isAdmin: vi.fn(() => true) },
  userOptions: /** @type {any} */ ([]),
  deptTree: /** @type {any} */ ([]),
  get: vi.fn(),
}))

vi.mock('@/composables/useUserList', () => ({
  injectUserList: () => ({ userStore: state.store, userOptions: state.userOptions, deptTree: state.deptTree }),
}))
vi.mock('@/utils/request', () => ({ default: { get: state.get, post: vi.fn() } }))
vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), warning: vi.fn(), error: vi.fn(), info: vi.fn() },
  ElMessageBox: { confirm: vi.fn(), prompt: vi.fn() },
}))

import LifecycleDialog from './LifecycleDialog.vue'

// 部门树替身: 平铺渲染节点, 点击即按 check-strictly 的单选行为回填该节点 id
const TreeSelectStub = {
  name: 'TreeSelectStub',
  props: {
    modelValue: { type: null, default: null },
    data: { type: Array, default: () => [] },
    placeholder: { type: String, default: '' },
  },
  emits: ['update:modelValue', 'change'],
  methods: {
    flat(/** @type {any} */ list) {
      const out = /** @type {any} */ ([])
      const walk = (/** @type {any} */ nodes) => { for (const n of nodes || []) { out.push(n); walk(n.children) } }
      walk(list)
      return out
    },
  },
  template: `<div class="el-stub el-tree-select" :data-placeholder="placeholder" :data-value="JSON.stringify(modelValue ?? null)">
    <button v-for="n in flat(data)" :key="n.id" type="button" class="tree-node" :data-key="n.id" @click="$emit('update:modelValue', n.id)">{{ n.deptName }}</button>
  </div>`,
}

const stubs = {
  'el-dialog': { props: ['title', 'modelValue'], template: '<div class="dialog"><div class="dialog-title">{{ title }}</div><slot /><slot name="footer" /></div>' },
  'el-tabs': { template: '<div><slot /></div>' },
  'el-tab-pane': { template: '<div><slot /></div>' },
  'el-tree-select': TreeSelectStub,
  // 【P4】四个选人处换成了 PersonPicker, 控件用替身
  PersonPicker: PickerStub,
  'el-table': { template: '<div class="table"><slot /></div>' },
  'el-table-column': { template: '<div />' },
  'el-button': { template: '<button class="btn-stub"><slot /></button>' },
  'el-form': { template: '<form><slot /></form>' },
  'el-form-item': { props: ['label'], template: '<div class="form-item"><span class="label">{{ label }}</span><slot /></div>' },
  'el-select': { template: '<div class="el-stub el-select"><slot /></div>' },
  'el-option': { props: ['label'], template: '<div class="opt">{{ label }}</div>' },
  'el-input': true,
  'el-switch': true,
  'el-tag': true,
  'el-tooltip': true,
}

// 夹具: 与人员管理 getDeptTree 同形状(id/parentId/deptName/children), 名字是编的
const TREE = [{ id: 1, deptName: '部门A', children: [{ id: 12, deptName: '办事处B', children: [] }] }]

/** 打开弹窗(真实入口 open, 触发申请记录与账号加载) */
async function openDialog() {
  state.get.mockImplementation((/** @type {any} */ url) => {
    if (String(url).startsWith('/system/users')) return Promise.resolve({ data: { records: [] } })
    return Promise.resolve({ data: [] })
  })
  const wrapper = mount(LifecycleDialog, { global: { stubs } })
  await /** @type {any} */ (wrapper.vm).open()
  await flushPromises()
  return wrapper
}

describe('system/LifecycleDialog.vue 组织调动的目标部门树', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    state.deptTree = []
  })

  it('目标部门树渲染组织与办事处节点, 选择后回填所选部门编号', async () => {
    state.deptTree = TREE
    const wrapper = await openDialog()
    const treeSelect = wrapper.find('[data-placeholder="选择目标部门/办事处"]')
    expect(treeSelect.attributes('data-value')).toBe('null')
    expect(wrapper.findAll('.tree-node').map(n => n.text())).toEqual(['部门A', '办事处B'])

    await wrapper.find('.tree-node[data-key="12"]').trigger('click')
    await flushPromises()
    expect(wrapper.find('[data-placeholder="选择目标部门/办事处"]').attributes('data-value')).toBe('12')
    wrapper.unmount()
  })

  it('部门树为空且接口失败: 树渲染为空、不抛错, 弹窗照常打开', async () => {
    state.get.mockRejectedValue(new Error('500'))
    const wrapper = await openDialog()
    expect(wrapper.findAll('.tree-node')).toHaveLength(0)
    expect(wrapper.find('[data-placeholder="选择目标部门/办事处"]').attributes('data-value')).toBe('null')
    expect(wrapper.findAll('.dialog-title').map(t => t.text())).toContain('离职交接 / 组织调动')
    wrapper.unmount()
  })
})
