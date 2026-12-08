import { describe, it, expect } from 'vitest'
import { mount } from '@vue/test-utils'
import { ref } from 'vue'
import { pickerStubs } from '@/test-helpers/picker-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】选人组件要替换的第 3 处:
// 客户详情「转移客户」的接收人下拉(候选=可分享人员里排除现任负责人, 排除逻辑在本页)。
// 这里钉的是页面怎么接线(弹窗开出来、候选名单长什么样), 控件本身用替身(见 test-helpers/picker-stubs.js)。
// 换成 PersonPicker 之后, 这个文件一行不改, 应该照样全绿。

import InfoTab from './InfoTab.vue'
import { CustomerDetailKey } from '@/composables/useCustomerDetail'

// 夹具: 现任负责人=成员甲(编号 9), 候选池里还有成员乙/成员丙。名字都是编的
const OWNER = { id: 9, realName: '成员甲', username: 't009' }
const OTHERS = [{ id: 21, realName: '成员乙', username: 't001' }, { id: 22, realName: '成员丙', username: 't002' }]

/** InfoTab 消费的全部注入键; 弹窗/候选相关的键由各用例给值 */
function makeCtx({ customer = {}, allUsers = [], showTransfer = false } = {}) {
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
    allUsers: ref(allUsers),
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
  it('转移弹窗渲染, 接收人候选不含现任负责人', () => {
    const ctx = makeCtx({
      customer: { customerName: '编造客户A', ownerId: OWNER.id },
      allUsers: [OWNER, ...OTHERS],
      showTransfer: true,
    })
    const wrapper = mountTransferTab(ctx)
    const titles = wrapper.findAll('.dialog-title').map(t => t.text())
    expect(titles).toContain('转移客户')
    const picker = wrapper.find('[data-placeholder="选择新负责人"]')
    const options = picker.findAll('.opt').map(o => o.text())
    expect(options).toEqual(['成员乙', '成员丙'])
    expect(options).not.toContain('成员甲')
    expect(wrapper.text()).toContain('提交转移审批')
    wrapper.unmount()
  })

  it('候选人员接口返回空: 弹窗照常渲染、候选为空、不抛错', () => {
    const ctx = makeCtx({
      customer: { customerName: '编造客户A', ownerId: OWNER.id },
      allUsers: [],
      showTransfer: true,
    })
    const wrapper = mountTransferTab(ctx)
    expect(wrapper.findAll('.dialog-title').map(t => t.text())).toContain('转移客户')
    expect(wrapper.find('[data-placeholder="选择新负责人"]').findAll('.opt')).toHaveLength(0)
    wrapper.unmount()
  })
})
