import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { h, inject, provide } from 'vue'
import { pickerStubs, pick } from '@/test-helpers/picker-stubs'
import { tableStubs, passThrough, findButton as btn, findPicker as pickerByPlaceholder, treeStub } from '@/test-helpers/element-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】文件权限面板(FileSpaceDefaults.vue)授权向导「给谁」一步的接线。
// 【P4 已替换】「按人员」从「组织 → 人员」复选树换成 PersonPicker(多选、含本人、带全选), 候选、搜索在组件和统一选人接口里;
// 页面不再拼树、不再调部门范围接口。人员管理列表照旧取一次, 但只用来做「人员 → 角色」的换算(授权后自检全局功能码), 不是选人。
// 这里钉的是页面怎么接线(用的是组件、传了什么、选了谁、保存时按 subjectId 提交什么), 控件用替身(test-helpers/picker-stubs.js)。

const state = vi.hoisted(() => ({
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
    getPermCenterSubject: vi.fn(),
    savePermCenterGrant: vi.fn(),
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
  getPermCenterSubject: state.api.getPermCenterSubject,
  savePermCenterGrant: state.api.savePermCenterGrant,
}))
vi.mock('@/utils/request', () => ({ default: { get: state.get } }))
vi.mock('element-plus', () => ({ ElMessage: state.message, ElMessageBox: state.box }))
// 「统一授权」对话框另有专属 spec, 这里只验面板接线不炸
vi.mock('./FileGrantDialog.vue', () => ({ default: { template: '<div class="file-grant-dialog-stub" />' } }))

import FileSpaceDefaults from './FileSpaceDefaults.vue'
import PersonPicker from '@/components/PersonPicker.vue'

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
  // 页面不该再出现「组织 → 人员」的树; 替身留着, 谁再拼一棵树用例就红
  'el-tree': treeStub,
  'el-collapse': passThrough,
  'el-collapse-item': passThrough,
  'el-date-picker': true,
}

/** 挂载面板(可编辑)并等首屏的加载全部完成 */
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

/** 「给谁 = 按人员」的那个选人组件; 没有就当场报错, 用例算红 */
function userPicker(wrapper) {
  const found = wrapper.findAllComponents(PersonPicker).find(w => String(w.props('placeholder')).startsWith('选择人员'))
  if (!found) throw new Error('向导里没有「按人员」的选人组件')
  return found
}
const rolePicker = (wrapper) => pickerByPlaceholder(wrapper, '选择角色（可多选，成员自动获得）')

beforeEach(() => {
  vi.clearAllMocks()
  state.api.getFolderTypeDefaults.mockResolvedValue({ data: [] })
  state.api.getAclRoles.mockResolvedValue({ data: [{ id: 5, roleName: '角色甲' }] })
  state.api.getFolderTree.mockResolvedValue({ data: [{ id: 100, name: '公共夹甲' }] })
  state.api.saveFolderTypeDefault.mockResolvedValue({ data: true })
  state.get.mockResolvedValue({ data: [] })
  // 人员甲的角色是 5: 保存后的自检要拿它去查全局功能码
  state.api.getUserList.mockResolvedValue({ data: { records: [{ id: 21, realName: '成员甲', username: 't001', deptId: 1, roleId: 5 }] } })
  state.api.getMenuTree.mockResolvedValue({ data: [] })
  state.api.getRole.mockResolvedValue({ data: undefined })
})

describe('文件权限面板「按人员」的选人接线', () => {
  it('切到「按角色」: 选人控件收起, 换成角色下拉; 切回「按人员」: 是多选的 PersonPicker(含本人、带全选)', async () => {
    const wrapper = await mountPanel()
    await openWizard(wrapper)
    const picker = userPicker(wrapper)
    expect(picker.props('multiple')).toBe(true)
    expect(picker.props('includeSelf')).toBe(true)
    expect(picker.props('selectAll')).toBe(true)
    expect(picker.props('modelValue')).toEqual([])

    await wrapper.find('[data-value="ROLE"]').trigger('click')
    await flushPromises()
    expect(wrapper.find('.fsd-tree-wrap').exists()).toBe(false)
    expect(wrapper.findAllComponents(PersonPicker)).toHaveLength(0)
    expect(rolePicker(wrapper).findAll('.opt').map(o => o.text())).toEqual(['角色甲'])

    await wrapper.find('[data-value="USER"]').trigger('click')
    await flushPromises()
    expect(wrapper.find('.fsd-tree-wrap').exists()).toBe(true)
    expect(userPicker(wrapper).props('multiple')).toBe(true)
    wrapper.unmount()
  })

  it('页面不再为选人拼「组织 → 人员」树: 不调部门范围接口、页面上没有树; 人员列表照旧取一次, 只用来做「人员 → 角色」的换算', async () => {
    const wrapper = await mountPanel()
    expect(state.get).not.toHaveBeenCalledWith('/common/scope/depts')
    expect(wrapper.findAll('.tree-node')).toHaveLength(0)
    expect(state.api.getUserList).toHaveBeenCalledTimes(1)
    expect(state.api.getUserList).toHaveBeenCalledWith({ current: 1, size: 500 })
    wrapper.unmount()
  })

  it('选了人之后保存: 选中的人按 subjectId 随 saveFolderTypeDefault 提交, 已选人数跟着变; 自检拿的是所选人员的角色', async () => {
    const wrapper = await mountPanel()
    await openWizard(wrapper)
    // ①对什么授权: 选一个公共文件夹
    const folderPicker = pickerByPlaceholder(wrapper, '选择公共文件夹（可搜索）')
    expect(folderPicker.findAll('.opt').map(o => o.text())).toEqual(['公共 · 公共夹甲'])
    pick(folderPicker, 100)
    await flushPromises()
    expect(folderPicker.attributes('data-value')).toBe('100')
    // ②给谁: 选人员甲
    pick(userPicker(wrapper), [21])
    await flushPromises()
    expect(wrapper.text()).toContain('已选 1 人')
    expect(btn(wrapper, '保存授权').attributes('disabled')).toBeUndefined()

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
    // 保存后的自检: 人员 → 角色(甲的角色是 5), 查的是这个角色有没有全局功能码
    expect(state.api.getRole).toHaveBeenCalledWith(5)
    expect(state.message.success).toHaveBeenCalledWith(expect.stringContaining('已授权 1 个主体'))
    expect(state.message.success).toHaveBeenCalledWith(expect.stringContaining('目标角色已具备全局功能码'))
    wrapper.unmount()
  })

  it('所选人员在人员列表里查不到角色: 保存照常, 自检如实提示「无法确定目标人员角色」', async () => {
    state.api.getUserList.mockResolvedValue({ data: { records: [{ id: 21, realName: '成员甲', username: 't001', deptId: 1 }] } })
    const wrapper = await mountPanel()
    await openWizard(wrapper)
    pick(pickerByPlaceholder(wrapper, '选择公共文件夹（可搜索）'), 100)
    pick(userPicker(wrapper), [21])
    await flushPromises()
    await btn(wrapper, '保存授权').trigger('click')
    await flushPromises()
    await flushPromises()
    expect(state.api.saveFolderTypeDefault).toHaveBeenCalledTimes(1)
    expect(state.api.getRole).not.toHaveBeenCalled()
    expect(state.message.warning).toHaveBeenCalledWith(expect.stringContaining('无法确定目标人员角色'))
    wrapper.unmount()
  })

  it('关掉向导再打开: 从头来, 上次选的人不留下', async () => {
    const wrapper = await mountPanel()
    await openWizard(wrapper)
    pick(userPicker(wrapper), [21])
    await flushPromises()
    expect(wrapper.text()).toContain('已选 1 人')

    await btn(wrapper, '取消').trigger('click')
    await flushPromises()
    await openWizard(wrapper)
    expect(userPicker(wrapper).props('modelValue')).toEqual([])
    expect(wrapper.text()).toContain('已选 0 人')
    wrapper.unmount()
  })

  it('没选人时不能保存; 点「清空」把已选的人清掉', async () => {
    const wrapper = await mountPanel()
    await openWizard(wrapper)
    pick(pickerByPlaceholder(wrapper, '选择公共文件夹（可搜索）'), 100)
    await flushPromises()
    expect(wrapper.text()).toContain('已选 0 人')
    expect(btn(wrapper, '保存授权').attributes('disabled')).toBeDefined()

    pick(userPicker(wrapper), [21, 22])
    await flushPromises()
    expect(wrapper.text()).toContain('已选 2 人')
    expect(btn(wrapper, '保存授权').attributes('disabled')).toBeUndefined()

    await btn(wrapper, '清空').trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('已选 0 人')
    expect(btn(wrapper, '保存授权').attributes('disabled')).toBeDefined()
    wrapper.unmount()
  })

  it('按角色选了再切到按人员: 两份名单各管各的, 角色编号不会被当成人员编号', async () => {
    const wrapper = await mountPanel()
    await openWizard(wrapper)
    await wrapper.find('[data-value="ROLE"]').trigger('click')
    await flushPromises()
    pick(rolePicker(wrapper), [5])
    await flushPromises()

    await wrapper.find('[data-value="USER"]').trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('已选 0 人')
    pick(userPicker(wrapper), [21])
    await flushPromises()
    expect(wrapper.text()).toContain('已选 1 人')

    await wrapper.find('[data-value="ROLE"]').trigger('click')
    await flushPromises()
    expect(rolePicker(wrapper).attributes('data-value')).toBe('[5]')
    wrapper.unmount()
  })

  it('人员列表接口失败: 选人不受影响(候选由组件自己取), 角色通道照常可用', async () => {
    state.api.getUserList.mockRejectedValue(new Error('500'))
    const wrapper = await mountPanel()
    expect(wrapper.text()).toContain('公共空间')
    expect(wrapper.text()).toContain('四项激励')
    await openWizard(wrapper)
    expect(userPicker(wrapper).props('multiple')).toBe(true)

    await wrapper.find('[data-value="ROLE"]').trigger('click')
    await flushPromises()
    expect(rolePicker(wrapper).findAll('.opt').map(o => o.text())).toEqual(['角色甲'])
    expect(state.api.saveFolderTypeDefault).not.toHaveBeenCalled()
    wrapper.unmount()
  })
})
