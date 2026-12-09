import { describe, it, expect } from 'vitest'
import { mount } from '@vue/test-utils'
import { ref } from 'vue'
import { pickerStubs } from '@/test-helpers/picker-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】选人组件要替换的第 3 处:
// 客户详情「转移客户」的接收人下拉(候选=可分享人员里排除现任负责人, 排除逻辑在本页)。
// 【P4 已替换】候选、搜索在 PersonPicker 和统一选人接口里; 「排除现任负责人」照旧由页面传给组件(excludeIds)。
// 这里钉的是页面怎么接线(弹窗开出来、组件的参数是什么), 控件本身用替身(见 test-helpers/picker-stubs.js)。
// 「候选名单长什么样」那两条按单子第四节的例外, 改成了「组件的参数」; 「排除现任负责人」这条断言的实质没变。

import InfoTab from './InfoTab.vue'
import PersonPicker from '@/components/PersonPicker.vue'
import { CustomerDetailKey } from '@/composables/useCustomerDetail'

// 夹具: 现任负责人=成员甲(编号 9)。名字都是编的
const OWNER = { id: 9, realName: '成员甲', username: 't009' }

/** InfoTab 消费的全部注入键; 弹窗相关的键由各用例给值 */
function makeCtx({ customer = {}, showTransfer = false } = {}) {
  return {
    customer: ref(customer),
    readonly: ref(false),
    contacts: ref([]),
    editingContact: ref(null),
    contactForm: ref({ name: '', position: '', phone: '', remark: '' }),
    showContactDialog: ref(false),
    canViewContacts: ref(false),
    openEditContact: () => {},
    handleSaveContact: () => {},
    handleDeleteContact: () => {},
    relationshipOptions: ref([]),
    indicator: ref(null),
    selectRelationship: () => {},
    expireLevel: ref('blue'),
    statusLabel: ref('正常'),
    handleExtend: () => {},
    openTransfer: () => {},
    confirmTransfer: async () => {},
    showTransferDialog: ref(showTransfer),
    transferUserId: ref(null),
    indicatorDefs: [],
    indicatorForm: {},
    indicatorTotal: 0,
    coreType: 'none',
    coreMajorWan: 100,
    userStore: { hasPermission: () => false },
    isAdmin: ref(false),
    loadAll: async () => {},
  }
}

const stubs = {
  ...pickerStubs,
  'el-dialog': { props: ['title', 'modelValue'], template: '<div class="dialog"><div class="dialog-title">{{ title }}</div><slot /><slot name="footer" /></div>' },
  'el-form': { template: '<form><slot /></form>' },
  'el-form-item': { props: ['label'], template: '<div class="form-item"><span class="label">{{ label }}</span><slot /></div>' },
  'el-icon': true,
  'el-button': { template: '<button class="btn-stub"><slot /></button>' },
  'el-input': true,
  'el-date-picker': true,
}

function mountTransferTab(ctx) {
  return mount(InfoTab, { global: { stubs, provide: { [CustomerDetailKey]: ctx } } })
}

describe('customer/detail/InfoTab.vue 转移客户弹窗的接线', () => {
  it('转移弹窗渲染, 接收人用的是单选的 PersonPicker: 排除现任负责人、含本人', () => {
    const ctx = makeCtx({
      customer: { customerName: '编造客户A', ownerId: OWNER.id },
      showTransfer: true,
    })
    const wrapper = mountTransferTab(ctx)
    const titles = wrapper.findAll('.dialog-title').map(t => t.text())
    expect(titles).toContain('转移客户')
    const picker = wrapper.findComponent(PersonPicker)
    expect(picker.exists()).toBe(true)
    expect(picker.props('multiple')).toBe(false)
    expect(picker.props('excludeIds')).toEqual([OWNER.id])
    expect(picker.props('includeSelf')).toBe(true)
    expect(picker.props('placeholder')).toBe('选择新负责人')
    expect(wrapper.text()).toContain('提交转移审批')
    wrapper.unmount()
  })

  it('客户还没有负责人时: 不排除任何人', () => {
    const ctx = makeCtx({ customer: { customerName: '编造客户A' }, showTransfer: true })
    const wrapper = mountTransferTab(ctx)
    expect(wrapper.findComponent(PersonPicker).props('excludeIds')).toEqual([])
    wrapper.unmount()
  })

  it('页面不再从共享状态里取候选人(取了就报错)', () => {
    const ctx = makeCtx({ customer: { customerName: '编造客户A', ownerId: OWNER.id }, showTransfer: true })
    const guarded = new Proxy(ctx, {
      get: (target, key) => {
        if (key === 'allUsers') throw new Error('页面不该再取候选人列表')
        return target[/** @type {keyof typeof target} */ (key)]
      },
    })
    const wrapper = mountTransferTab(guarded)
    expect(wrapper.findAll('.dialog-title').map(t => t.text())).toContain('转移客户')
    wrapper.unmount()
  })
})
