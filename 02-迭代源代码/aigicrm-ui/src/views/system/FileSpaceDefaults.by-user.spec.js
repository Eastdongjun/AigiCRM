import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { h, inject, provide } from 'vue'
import { pickerStubs, pick } from '@/test-helpers/picker-stubs'
import { tableStubs, passThrough, treeStub, findButton as btn, findPicker as pickerByPlaceholder } from '@/test-helpers/element-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】文件权限面板(FileSpaceDefaults.vue)「按人员」的
// 组织→人员拼树(两份拼树之一, 1b 要抽 useOrgUserTree 的那半边): 授权向导「给谁=按人员」时,
// 树来自两个接口(/common/scope/depts 组织树 + /system/users 人员 500 条); 勾选人员节点后
// 选中集合(u<id>)随「保存授权」按 subjectId 提交。树/下拉控件用替身(test-helpers/picker-stubs.js)。

const state = vi.hoisted(() => ({
  depts: /** @type {any} */ (null),
  users: /** @type {any} */ (null),
  get: vi.fn(),
  api: {
    getFolderTypeDefaults: vi.fn(),
    saveFolderTypeDefault: vi.fn(),
    removeFolderTypeDefault: vi.fn(),
    renewFolderTypeDefault: vi.fn(),
    getAclRoles: vi.fn(),
    getFolderTree: vi.fn(),
    getUserList: vi.fn(),
    getRole: vi.fn(),
    getMenuTree: vi.fn(),
    updateRole: vi.fn(),
  },
  message: { success: vi.fn(), warning: vi.fn(), error: vi.fn() },
  box: { confirm: vi.fn() },
}))

vi.mock('@/api/file', () => ({
  getFolderTypeDefaults: state.api.getFolderTypeDefaults,
  saveFolderTypeDefault: state.api.saveFolderTypeDefault,
  removeFolderTypeDefault: state.api.removeFolderTypeDefault,
  renewFolderTypeDefault: state.api.renewFolderTypeDefault,
  getAclRoles: state.api.getAclRoles,
  getFolderTree: state.api.getFolderTree,
}))
vi.mock('@/api/system', () => ({
  getUserList: state.api.getUserList,
  getRole: state.api.getRole,
  getMenuTree: state.api.getMenuTree,
  updateRole: state.api.updateRole,
}))
vi.mock('@/utils/request', () => ({ default: { get: state.get } }))
vi.mock('element-plus', () => ({ ElMessage: state.message, ElMessageBox: state.box }))
// 「统一授权」对话框另有专属 spec, 这里只验面板接线不炸
vi.mock('./FileGrantDialog.vue', () => ({ default: { template: '<div class="file-grant-dialog-stub" />' } }))

import FileSpaceDefaults from './FileSpaceDefaults.vue'

// 单选组桩: 组向按钮提供 select, 按钮点击走 v-model(与真实组件同序: update:modelValue → change)
const RadioGroupStub = {
  props: { modelValue: { type: null, default: undefined } },
  emits: ['update:modelValue', 'change'],
  setup(/** @type {any} */ props, /** @type {any} */ ctx) {
    provide('radioGroup', {
      select: (/** @type {any} */ v) => { ctx.emit('update:modelValue', v); ctx.emit('change', v) },
    })
    return () => h('div', { class: 'radio-group', 'data-value': JSON.stringify(props.modelValue ?? null) }, ctx.slots.default?.())
  },
}
const RadioButtonStub = {
  props: { value: { type: null, default: undefined } },
  setup(/** @type {any} */ props, /** @type {any} */ ctx) {
    const group = /** @type {any} */ (inject('radioGroup', null))
    return () => h('button', { type: 'button', class: 'radio-button', 'data-value': props.value,
      onClick: () => group?.select(props.value) }, ctx.slots.default?.())
  },
}

const stubs = {
  ...pickerStubs,
  ...tableStubs,
  'el-checkbox-group': passThrough,
  'el-checkbox': passThrough,
  'el-radio-group': RadioGroupStub,
  'el-radio-button': RadioButtonStub,
  'el-tree': treeStub,
  'el-scrollbar': passThrough,
  'el-collapse': passThrough,
  'el-collapse-item': passThrough,
  'el-date-picker': true,
}

// 夹具: 组织/人员名都是编的; 人员按 deptId 挂到组织节点下(与页面拼树口径一致)
const DEPTS = [{ id: 1, deptName: '部门A', children: [] }]
const USERS = [{ id: 21, realName: '成员甲', username: 't001', deptId: 1 }]

/** 挂载面板(可编辑)并等首屏四个加载全部完成 */
async function mountPanel() {
  setActivePinia(createPinia())
  const wrapper = mount(FileSpaceDefaults, { props: { canEdit: true }, global: { stubs } })
  await flushPromises()
  await flushPromises()
  await flushPromises()
  return wrapper
}

/** 打开授权向导(默认停在「按人员」给谁一步) */
async function openWizard(wrapper) {
  await btn(wrapper, '＋ 添加授权').trigger('click')
  await flushPromises()
}

beforeEach(() => {
  vi.clearAllMocks()
  state.api.getFolderTypeDefaults.mockResolvedValue({ data: [] })
  state.api.getAclRoles.mockResolvedValue({ data: [{ id: 5, roleName: '角色甲' }] })
  state.api.getFolderTree.mockResolvedValue({ data: [{ id: 100, name: '公共夹甲' }] })
  state.api.saveFolderTypeDefault.mockResolvedValue({ data: true })
  state.get.mockResolvedValue({ data: DEPTS })
  state.api.getUserList.mockResolvedValue({ data: { records: USERS } })
})

describe('文件权限面板「按人员」的组织→人员拼树接线', () => {
  it('切到「按人员」: 树渲染, 数据来自组织树与人员两个接口', async () => {
    const wrapper = await mountPanel()
    await openWizard(wrapper)
    // 先切到「按角色」: 树隐藏, 换成角色下拉
    await wrapper.find('[data-value="ROLE"]').trigger('click')
    await flushPromises()
    expect(wrapper.find('.fsd-tree-wrap').exists()).toBe(false)
    const rolePicker = pickerByPlaceholder(wrapper, '选择角色（可多选，成员自动获得）')
    expect(rolePicker.findAll('.opt').map(o => o.text())).toEqual(['角色甲'])
    // 再切回「按人员」: 树渲染, 组织节点挂人员叶子
    await wrapper.find('[data-value="USER"]').trigger('click')
    await flushPromises()
    expect(wrapper.find('.fsd-tree-wrap').exists()).toBe(true)
    expect(wrapper.find('[data-key="d1"]').text()).toBe('部门A')
    expect(wrapper.find('[data-key="u21"]').text()).toBe('成员甲 (t001)')
    // 树的两份数据源
    expect(state.get).toHaveBeenCalledWith('/common/scope/depts')
    expect(state.api.getUserList).toHaveBeenCalledWith({ current: 1, size: 500 })
  })

  it('勾选人员节点后保存: 选中集合按 subjectId 随 saveFolderTypeDefault 提交', async () => {
    const wrapper = await mountPanel()
    await openWizard(wrapper)
    // ①对什么授权: 选一个公共文件夹
    const folderPicker = pickerByPlaceholder(wrapper, '选择公共文件夹（可搜索）')
    expect(folderPicker.findAll('.opt').map(o => o.text())).toEqual(['公共 · 公共夹甲'])
    pick(folderPicker, 100)
    await flushPromises()
    expect(folderPicker.attributes('data-value')).toBe('100')
    // ②给谁: 勾选人员甲
    await wrapper.find('[data-key="u21"]').trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('已选 1 人')
    // ③④用默认(查看者/永久): 点保存
    await btn(wrapper, '保存授权').trigger('click')
    await flushPromises()
    await flushPromises()
    expect(state.api.saveFolderTypeDefault).toHaveBeenCalledTimes(1)
    expect(state.api.saveFolderTypeDefault).toHaveBeenCalledWith(expect.objectContaining({
      folderType: 'public',
      objectType: 'FILE',
      folderId: 100,
      subjectType: 'USER',
      subjectId: 21,
      perms: ['view', 'download'],
      scopeLevel: null,
    }))
    expect(state.message.warning).toHaveBeenCalledWith(expect.stringContaining('已授权 1 个主体'))
  })

  it('组织树与人员接口都失败: 树为空不抛错, 角色通道仍可用', async () => {
    state.get.mockRejectedValue(new Error('500'))
    state.api.getUserList.mockRejectedValue(new Error('500'))
    const wrapper = await mountPanel()
    expect(wrapper.findAll('.tree-node')).toHaveLength(0)
    expect(wrapper.text()).toContain('公共空间')
    expect(wrapper.text()).toContain('四项激励')
    await openWizard(wrapper)
    await wrapper.find('[data-value="ROLE"]').trigger('click')
    await flushPromises()
    const rolePicker = pickerByPlaceholder(wrapper, '选择角色（可多选，成员自动获得）')
    expect(rolePicker.findAll('.opt').map(o => o.text())).toEqual(['角色甲'])
    expect(state.api.saveFolderTypeDefault).not.toHaveBeenCalled()
  })
})
