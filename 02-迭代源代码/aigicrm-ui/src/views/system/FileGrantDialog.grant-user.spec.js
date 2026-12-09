import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { PickerStub, pickerStubs, pick } from '@/test-helpers/picker-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】选人组件要替换的第 11 处:
// 文件空间默认设置里「文件统一授权」的内层「新增统一授权」弹窗, 主体 = 人员。
// 【P4 已替换】换成 PersonPicker(单选、含本人): 候选、搜索在组件和统一选人接口里, 页面不再为此调人员管理列表
// (旧写法一次取 1000 条, 超过后端一页的上限, 人多了取不全)。
// 这里钉的是页面怎么接线(用的是组件、传了什么、选了谁、保存时主体带不带所选编号), 控件本身用替身
// (见 test-helpers/picker-stubs.js)。「人员选项从哪个接口来」那条按单子第四节的例外, 改成了「用的是组件、页面不再自己取人」。

const state = vi.hoisted(() => ({
  req: { get: vi.fn(), post: vi.fn(), delete: vi.fn() },
  fileApi: { getAclRoles: vi.fn() },
  // 页面已经不调它了; 留着替身是为了断言「不再借人员管理列表取人」
  systemApi: { getUserList: vi.fn() },
  message: { success: vi.fn(), error: vi.fn(), warning: vi.fn() },
}))

vi.mock('@/utils/request', () => ({ default: state.req }))
vi.mock('@/api/file', () => state.fileApi)
vi.mock('@/api/system', () => state.systemApi)
vi.mock('element-plus', () => ({
  ElMessage: state.message,
  ElMessageBox: { confirm: vi.fn(() => Promise.reject(new Error('cancel'))) },
}))

import FileGrantDialog from './FileGrantDialog.vue'
import PersonPicker from '@/components/PersonPicker.vue'

// 夹具: 角色行的形状照接口应答, 名字是编的
const ACL_ROLES = [{ id: 5, roleName: '销售员' }]

const stubs = {
  ...pickerStubs,
  'el-alert': { props: ['title'], template: '<div class="alert">{{ title }}</div>' },
  'el-button': { template: '<button class="btn-stub"><slot /></button>' },
  'el-table': { props: ['data'], template: '<div class="table"><slot /></div>' },
  'el-table-column': { template: '<div />' },
  'el-tag': { props: ['type'], template: '<span class="tag"><slot /></span>' },
  'el-dialog': { props: ['title', 'modelValue'], template: '<div class="dialog"><div class="dialog-title">{{ title }}</div><slot /><slot name="footer" /></div>' },
  'el-form': { template: '<form><slot /></form>' },
  'el-form-item': { props: ['label'], template: '<div class="form-item"><span class="label">{{ label }}</span><slot /></div>' },
  'el-radio-group': { props: ['modelValue'], emits: ['update:modelValue'], template: '<div class="el-stub el-radio-group" :data-value="String(modelValue ?? \'\')"><slot /></div>' },
  'el-radio': { props: ['value'], template: '<span class="radio-opt" :data-radio-value="String(value ?? \'\')"><slot /></span>' },
  'el-input': { template: '<input />' },
  'el-switch': true,
  'el-date-picker': true,
}

/** 打开外层授权弹窗(走真实暴露的 open, 触发授权行与角色选项加载) */
async function mountGrantDialog() {
  state.req.get.mockResolvedValue({ data: [] })
  state.req.post.mockResolvedValue({})
  state.fileApi.getAclRoles.mockResolvedValue({ data: ACL_ROLES })
  const wrapper = mount(FileGrantDialog, { props: { modelValue: true, canEdit: true }, global: { stubs } })
  const vm = /** @type {any} */ (wrapper.vm)
  vm.open()
  await flushPromises()
  await flushPromises()
  return wrapper
}

const openAddDialog = async (wrapper) => {
  await wrapper.findAll('.btn-stub').find(b => b.text() === '新增授权')?.trigger('click')
  await flushPromises()
}
const itemContent = (wrapper, label) =>
  wrapper.findAll('.form-item').find(w => w.find('.label').text() === label)
/** 「主体 ID」那一项里的选人组件; 没有就当场报错, 用例算红 */
function subjectPicker(wrapper) {
  const found = itemContent(wrapper, '主体 ID')?.findComponent(PersonPicker)
  if (!found || !found.exists()) throw new Error('「主体 ID」里没有选人组件')
  return found
}
const pickerByPlaceholder = (wrapper, placeholder) =>
  wrapper.findAllComponents(PickerStub).find(w => w.attributes('data-placeholder') === placeholder)
const saveButton = (wrapper) => wrapper.findAll('.btn-stub').find(b => b.text() === '保存')

describe('system/FileGrantDialog.vue 内层「新增统一授权」的人员接线', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('内层弹窗: 主体类型是「人员」时, 主体是单选的 PersonPicker(含本人); 页面不再借人员管理列表取人', async () => {
    const wrapper = await mountGrantDialog()
    await openAddDialog(wrapper)
    const titles = wrapper.findAll('.dialog-title').map(t => t.text())
    expect(titles).toContain('新增统一授权')
    expect(state.systemApi.getUserList).not.toHaveBeenCalled()
    const subject = subjectPicker(wrapper)
    expect(subject.props('multiple')).toBe(false)
    expect(subject.props('includeSelf')).toBe(true)
    expect(subject.props('modelValue')).toBeNull()
    wrapper.unmount()
  })

  it('主体类型切到「角色」: 选人组件收起, 换成角色的下拉, 选项照常来自角色接口', async () => {
    const wrapper = await mountGrantDialog()
    await openAddDialog(wrapper)
    const vm = /** @type {any} */ (wrapper.vm)
    vm.form.subjectType = 'ROLE'
    await flushPromises()
    expect(wrapper.findAllComponents(PersonPicker)).toHaveLength(0)
    expect(itemContent(wrapper, '主体 ID')?.findAll('.opt').map(o => o.text())).toEqual(['销售员'])
    wrapper.unmount()
  })

  it('选人后主体回填所选编号, 随保存一起提交给授权接口', async () => {
    const wrapper = await mountGrantDialog()
    await openAddDialog(wrapper)
    pick(subjectPicker(wrapper), 21)
    await flushPromises()
    expect(subjectPicker(wrapper).props('modelValue')).toBe(21)
    // 默认对象类型=空间: 空间类型必选, 选「公共」
    pick(pickerByPlaceholder(wrapper, 'public/incentive/fabushi'), 'public')
    await flushPromises()

    await saveButton(wrapper)?.trigger('click')
    await flushPromises()
    expect(state.req.post).toHaveBeenCalledTimes(1)
    expect(state.req.post).toHaveBeenCalledWith('/file/grants', expect.objectContaining({
      subjectType: 'USER', subjectId: 21, objectType: 'SPACE', spaceType: 'public', action: 'view',
    }))
    expect(state.message.success).toHaveBeenCalledWith('授权已保存')
    wrapper.unmount()
  })

  it('没选主体就保存: 被拦住、不发请求', async () => {
    const wrapper = await mountGrantDialog()
    await openAddDialog(wrapper)
    await saveButton(wrapper)?.trigger('click')
    await flushPromises()
    expect(state.message.warning).toHaveBeenCalledWith('请选择主体与动作')
    expect(state.req.post).not.toHaveBeenCalled()
    wrapper.unmount()
  })
})
