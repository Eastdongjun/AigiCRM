import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { h, inject, provide } from 'vue'
import { tableStubs, passThrough, findButton as btn, grantPermissions } from '@/test-helpers/element-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】岗位规则面板(PositionRulePanel.vue):
// 岗位清单来自 getPositionList / 规则清单来自 getRuleList 并发加载; 在某岗位上点「配置规则」→
// getPositionRules(岗位id) 回显勾选 → 保存走 updatePositionRules(岗位id, 勾选集)。
// 这里钉页面接线, 岗位勾选框用替身渲染。注: 盘点清单写的是"岗位下拉", 实际组件是岗位表格, 以代码为准。

const state = vi.hoisted(() => ({
  api: {
    getPositionList: vi.fn(),
    getRuleList: vi.fn(),
    getPositionRules: vi.fn(),
    updatePositionRules: vi.fn(),
  },
  message: { success: vi.fn(), warning: vi.fn(), error: vi.fn() },
}))

vi.mock('@/api/system', () => state.api)
vi.mock('element-plus', () => ({ ElMessage: state.message }))

import PositionRulePanel from './PositionRulePanel.vue'

// 勾选组桩: 把当前勾选集写到 data-value, 并向勾选框提供切换能力(走 v-model)
const CheckGroupStub = {
  props: { modelValue: { type: null, default: null } },
  emits: ['update:modelValue', 'change'],
  setup(/** @type {any} */ props, /** @type {any} */ ctx) {
    provide('checkGroup', {
      toggle: (/** @type {any} */ v) => {
        const next = (props.modelValue || []).includes(v)
          ? props.modelValue.filter((/** @type {any} */ x) => x !== v)
          : [...(props.modelValue || []), v]
        ctx.emit('update:modelValue', next)
        ctx.emit('change', next)
      },
    })
    return () => h('div', { class: 'check-group', 'data-value': JSON.stringify(props.modelValue ?? null) }, ctx.slots.default?.())
  },
}
const CheckboxStub = {
  props: { label: { type: null, default: undefined }, value: { type: null, default: undefined } },
  setup(/** @type {any} */ props, /** @type {any} */ ctx) {
    const group = /** @type {any} */ (inject('checkGroup', null))
    return () => h('label', { class: 'chk', onClick: () => group?.toggle(props.value ?? props.label) }, ctx.slots.default?.())
  },
}

const stubs = {
  ...tableStubs,
  'el-alert': passThrough,
  'el-checkbox-group': CheckGroupStub,
  'el-checkbox': CheckboxStub,
}

// 夹具: 岗位/规则名都是编的
const POSITIONS = [{ id: 1, name: '岗位甲', code: 'pos_a', ruleCount: 2 }]
const RULES = [
  { id: 101, name: '规则一', ruleType: 'org_filter', code: 'rule_a', targetEntity: 'CUSTOMER', description: '组织过滤规则' },
  { id: 102, name: '规则二', ruleType: 'field_visible', code: 'rule_b', targetEntity: 'CUSTOMER', description: '字段可见规则' },
]

async function mountPanel() {
  grantPermissions('system:position:edit')
  const wrapper = mount(PositionRulePanel, { global: { stubs, directives: { loading: {} } } })
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
  state.api.getPositionList.mockResolvedValue({ data: POSITIONS })
  state.api.getRuleList.mockResolvedValue({ data: RULES })
  state.api.getPositionRules.mockResolvedValue({ data: [{ ruleId: 101 }] })
  state.api.updatePositionRules.mockResolvedValue({ data: true })
})

describe('system/PositionRulePanel.vue 的岗位规则接线', () => {
  it('挂载后并发加载岗位与规则清单, 岗位表格渲染且「配置规则」可用', async () => {
    const wrapper = await mountPanel()
    expect(state.api.getPositionList).toHaveBeenCalledTimes(1)
    expect(state.api.getRuleList).toHaveBeenCalledTimes(1)
    expect(wrapper.text()).toContain('岗位甲')
    expect(wrapper.text()).toContain('pos_a')
    expect(wrapper.text()).toContain('2 条')
    expect(btn(wrapper, '配置规则')).toBeTruthy()
  })

  it('选岗位配置规则: 规则表加载并回显已勾集, 勾新规则后保存随 updatePositionRules 提交', async () => {
    const wrapper = await mountPanel()
    await btn(wrapper, '配置规则').trigger('click')
    await flushPromises()
    expect(state.api.getPositionRules).toHaveBeenCalledWith(1)
    expect(wrapper.find('.dialog[title="岗位规则分配"]').exists()).toBe(true)
    const group = wrapper.find('.check-group')
    expect(group.attributes('data-value')).toBe('[101]')
    expect(wrapper.find('.dialog').text()).toContain('岗位甲')
    await wrapper.findAll('.chk').find(c => c.text().includes('规则二')).trigger('click')
    await flushPromises()
    expect(group.attributes('data-value')).toBe('[101,102]')
    await btn(wrapper, '保存规则').trigger('click')
    await flushPromises()
    expect(state.api.updatePositionRules).toHaveBeenCalledWith(1, [101, 102])
    expect(state.message.success).toHaveBeenCalledWith('规则保存成功')
  })

  it('岗位规则接口失败: 弹窗照常打开且不预选任何规则, 不抛错', async () => {
    state.api.getPositionRules.mockRejectedValue(new Error('500'))
    const wrapper = await mountPanel()
    await btn(wrapper, '配置规则').trigger('click')
    await flushPromises()
    expect(state.api.getPositionRules).toHaveBeenCalledWith(1)
    expect(wrapper.find('.dialog[title="岗位规则分配"]').exists()).toBe(true)
    expect(wrapper.find('.check-group').attributes('data-value')).toBe('[]')
    expect(wrapper.find('.dialog').text()).toContain('规则一')
  })
})
