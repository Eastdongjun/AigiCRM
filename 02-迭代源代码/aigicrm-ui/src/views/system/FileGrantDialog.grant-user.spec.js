import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { PickerStub, pickerStubs, pick } from '@/test-helpers/picker-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】选人组件要替换的第 11 处:
// 权限中心「统一授权」内层「新增统一授权」弹窗的主体=人员下拉(取人员管理列表, size 1000)。
// 这里钉的是页面怎么接线(人员选项从哪个接口来、选了谁、保存时主体带不带所选编号),
// 控件本身用替身(见 test-helpers/picker-stubs.js)。换成 PersonPicker 之后, 这个文件一行不改, 应该照样全绿。

const state = vi.hoisted(() => ({
  req: { get: vi.fn(), post: vi.fn(), delete: vi.fn() },
  fileApi: { getAclRoles: vi.fn() },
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

// 夹具: 人员管理列表行带账号, 授权行主体标签用「姓名（账号）」。名字与账号都是编的
const USERS = [
  { id: 21, realName: '成员甲', username: 't001' },
  { id: 22, realName: '成员乙', username: 't002' },
]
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

/** 打开外层授权弹窗(走真实暴露的 open, 触发授权行与角色/人员选项加载) */
async function mountGrantDialog(users = () => Promise.resolve({ data: { records: USERS } })) {
  state.req.get.mockResolvedValue({ data: [] })
  state.req.post.mockResolvedValue({})
  state.fileApi.getAclRoles.mockResolvedValue({ data: ACL_ROLES })
  state.systemApi.getUserList.mockImplementation(users)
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
const pickerByPlaceholder = (wrapper, placeholder) =>
  wrapper.findAllComponents(PickerStub).find(w => w.attributes('data-placeholder') === placeholder)
const saveButton = (wrapper) => wrapper.findAll('.btn-stub').find(b => b.text() === '保存')

describe('system/FileGrantDialog.vue 内层「新增统一授权」的人员接线', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('内层弹窗渲染且人员选项已加载: 请求人员管理列表(页长 1000), 选项是「姓名（账号）」', async () => {
    const wrapper = await mountGrantDialog()
    await openAddDialog(wrapper)
    const titles = wrapper.findAll('.dialog-title').map(t => t.text())
    expect(titles).toContain('新增统一授权')
    expect(state.systemApi.getUserList).toHaveBeenCalledWith({ current: 1, size: 1000 })
    const subjectPicker = itemContent(wrapper, '主体 ID')?.findComponent(PickerStub)
    expect(subjectPicker?.findAll('.opt').map(o => o.text())).toEqual(['成员甲（t001）', '成员乙（t002）'])
    wrapper.unmount()
  })

  it('选人后主体回填所选编号, 随保存一起提交给授权接口', async () => {
    const wrapper = await mountGrantDialog()
    await openAddDialog(wrapper)
    const subjectPicker = itemContent(wrapper, '主体 ID')?.findComponent(PickerStub)
    pick(subjectPicker, 21)
    await flushPromises()
    expect(subjectPicker?.attributes('data-value')).toBe('21')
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

  it('人员接口失败: 主体下拉为空、不抛错, 内层弹窗照常可用且保存被空主体拦住', async () => {
    const wrapper = await mountGrantDialog(() => Promise.reject(new Error('500')))
    await openAddDialog(wrapper)
    expect(state.systemApi.getUserList).toHaveBeenCalledTimes(1)
    const subjectPicker = itemContent(wrapper, '主体 ID')?.findComponent(PickerStub)
    expect(subjectPicker?.findAll('.opt') || []).toHaveLength(0)
    await saveButton(wrapper)?.trigger('click')
    await flushPromises()
    expect(state.message.warning).toHaveBeenCalledWith('请选择主体与动作')
    expect(state.req.post).not.toHaveBeenCalled()
    wrapper.unmount()
  })
})
