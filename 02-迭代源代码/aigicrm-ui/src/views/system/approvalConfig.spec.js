import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { PickerStub, pickerStubs, pick } from '@/test-helpers/picker-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】选人组件要替换的第 5 处: 审批流程配置「审批人=指定人员」。
// 【P4 已替换】指定人员用的是 PersonPicker: 「人员选项来自 /customer/users/simple」的断言按单子第四节的例外,
// 改成了「用的是组件、含本人、页面不再自己取人员」。这里钉的是页面怎么接线(角色选项来自角色接口、选了谁、保存时
// 载荷带什么), 控件本身用替身(见 test-helpers/picker-stubs.js)。

const state = vi.hoisted(() => ({
  approvalApi: {
    getApprovalConfigList: vi.fn(), createApprovalConfig: vi.fn(),
    updateApprovalConfig: vi.fn(), deleteApprovalConfig: vi.fn(),
  },
  systemApi: { getRoleList: vi.fn() },
  customerApi: { getSimpleUserList: vi.fn() },
  store: { hasPermission: vi.fn(() => true) },
  message: { success: vi.fn(), warning: vi.fn(), error: vi.fn() },
}))

vi.mock('@/api/approval', () => state.approvalApi)
vi.mock('@/api/system', () => state.systemApi)
vi.mock('@/api/customer', () => state.customerApi)
vi.mock('@/store/user', () => ({ useUserStore: () => state.store }))
vi.mock('element-plus', () => ({ ElMessage: state.message }))

import approvalConfig from './approvalConfig.vue'
import PersonPicker from '@/components/PersonPicker.vue'

// 输入桩: 输入即抛 update:modelValue, 与真实组件一致
const InputStub = {
  props: { modelValue: { type: [String, Number], default: '' } },
  emits: ['update:modelValue'],
  template: '<input class="el-stub el-input" :value="modelValue" @input="$emit(\'update:modelValue\', $event.target.value)" />',
}
// 单选桩: 点击选项按 DOM 冒泡到组根, 组按选项上的 data-radio-value 抛 update:modelValue
const RadioGroupStub = {
  props: { modelValue: { type: null, default: '' } },
  emits: ['update:modelValue', 'change'],
  methods: {
    onClick(/** @type {any} */ e) {
      const btn = e.target?.closest?.('[data-radio-value]') ?? null
      if (btn) this.$emit('update:modelValue', btn.getAttribute('data-radio-value'))
    },
  },
  template: '<div class="el-stub el-radio-group" :data-value="String(modelValue ?? \'\')" @click="onClick"><slot /></div>',
}
const RadioStub = {
  props: { value: { type: null, default: '' } },
  template: '<button type="button" class="el-radio-opt" :data-radio-value="String(value ?? \'\')"><slot /></button>',
}

const stubs = {
  ...pickerStubs,
  'el-dialog': { props: ['title', 'modelValue'], template: '<div class="dialog"><div class="dialog-title">{{ title }}</div><slot /><slot name="footer" /></div>' },
  'el-card': { template: '<div class="card"><slot /></div>' },
  'el-form': { template: '<form><slot /></form>' },
  'el-form-item': { props: ['label'], template: '<div class="form-item"><span class="label">{{ label }}</span><slot /></div>' },
  'el-input': InputStub,
  'el-input-number': true,
  'el-radio-group': RadioGroupStub,
  'el-radio': RadioStub,
  'el-divider': true,
  'el-alert': true,
  'el-table': { template: '<div class="table"><slot /></div>' },
  'el-table-column': { template: '<div />' },
  'el-tag': true,
  'el-popconfirm': true,
  'el-button': { template: '<button class="btn-stub"><slot /></button>' },
}

// 夹具: 角色接口给 roleName。名字都是编的
const ROLES = [{ id: 1, roleName: '销售员' }, { id: 2, roleName: '行政专员' }]

/** 挂页面并等挂载期的配置/选项加载完成。roles 是角色接口的应答函数, 默认正常返回 */
async function mountPage(roles = () => Promise.resolve({ data: ROLES })) {
  state.approvalApi.getApprovalConfigList.mockResolvedValue({ data: [] })
  state.approvalApi.createApprovalConfig.mockResolvedValue({ data: true })
  state.systemApi.getRoleList.mockImplementation(roles)
  const wrapper = mount(approvalConfig, { global: { stubs } })
  await flushPromises()
  return wrapper
}

const pickerByPlaceholder = (wrapper, placeholder) =>
  wrapper.findAllComponents(PickerStub).find(w => w.attributes('data-placeholder') === placeholder)
const optionsOf = (wrapper, placeholder) =>
  (pickerByPlaceholder(wrapper, placeholder)?.findAll('.opt') || []).map(o => o.text())
const itemContent = (wrapper, label) =>
  wrapper.findAll('.form-item').find(w => w.find('.label').text() === label)
const openDialog = async (wrapper) => {
  await wrapper.findAll('.btn-stub').find(b => b.text() === '新增流程')?.trigger('click')
  await flushPromises()
}
const clickRadio = async (wrapper, value) => {
  const radio = wrapper.findAll('.el-radio-opt').find(b => b.attributes('data-radio-value') === value)
  await radio?.trigger('click')
  await flushPromises()
}
const saveButton = (wrapper) => wrapper.findAll('.btn-stub').find(b => b.text() === '保存')

describe('system/approvalConfig.vue 审批流程配置的接线', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('挂载后只加载角色选项; 指定人员用的是多选的 PersonPicker(含本人), 页面不再自己取人员', async () => {
    const wrapper = await mountPage()
    expect(state.systemApi.getRoleList).toHaveBeenCalledTimes(1)
    expect(state.customerApi.getSimpleUserList).not.toHaveBeenCalled()
    // 默认审批人类型=指定人员: 是 PersonPicker(多选、含本人), 不是下拉
    const userPicker = wrapper.findComponent(PersonPicker)
    expect(userPicker.exists()).toBe(true)
    expect(userPicker.props('multiple')).toBe(true)
    expect(userPicker.props('includeSelf')).toBe(true)
    expect(userPicker.props('placeholder')).toBe('可多选')
    // 切到「指定角色」: 角色下拉渲染的是角色接口给的角色
    await clickRadio(wrapper, 'ROLE')
    expect(optionsOf(wrapper, '可多选')).toEqual(['销售员', '行政专员'])
  })

  it('审批人类型=指定人员时选两人回填多选, 保存载荷带所选人员编号', async () => {
    const wrapper = await mountPage()
    await openDialog(wrapper)
    await itemContent(wrapper, '流程名称')?.find('input')?.setValue('客户报备审批')
    pick(pickerByPlaceholder(wrapper, '选择流程类型'), 'claim')
    await flushPromises()
    pick(pickerByPlaceholder(wrapper, '可多选'), [21, 23])
    await flushPromises()
    expect(pickerByPlaceholder(wrapper, '可多选')?.attributes('data-value')).toBe('[21,23]')

    await saveButton(wrapper)?.trigger('click')
    await flushPromises()
    expect(state.approvalApi.createApprovalConfig).toHaveBeenCalledTimes(1)
    expect(state.approvalApi.createApprovalConfig).toHaveBeenCalledWith(expect.objectContaining({
      flowName: '客户报备审批', flowType: 'claim', approverType: 'USER', approverIds: '[21,23]',
    }))
    expect(state.message.success).toHaveBeenCalledWith('保存成功')
  })

  it('角色接口失败: 角色下拉为空、不抛错, 指定人员的选人组件与其余设置照常可用', async () => {
    const wrapper = await mountPage(() => Promise.reject(new Error('500')))
    expect(state.systemApi.getRoleList).toHaveBeenCalledTimes(1)
    // 指定人员的选人不受影响(它的候选由组件自己取)
    expect(wrapper.findComponent(PersonPicker).exists()).toBe(true)
    await clickRadio(wrapper, 'ROLE')
    expect(optionsOf(wrapper, '可多选')).toEqual([])
    // 签署方式这个无关设置仍可切换
    await clickRadio(wrapper, 'ALL')
    expect(wrapper.findAll('.el-radio-group').find(g => g.attributes('data-value') === 'ALL')).toBeTruthy()
    // 空审批人保存被拦下, 不发创建请求
    await saveButton(wrapper)?.trigger('click')
    await flushPromises()
    expect(state.message.warning).toHaveBeenCalled()
    expect(state.approvalApi.createApprovalConfig).not.toHaveBeenCalled()
  })
})
