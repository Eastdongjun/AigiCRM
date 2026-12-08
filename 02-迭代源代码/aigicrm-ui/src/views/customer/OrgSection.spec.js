import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { PickerStub, pickerStubs } from '@/test-helpers/picker-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】选人组件要替换的第 14 处:
// 客户表单组织区块的「第一负责人」(以及共用水源的「管理上级」), 候选来自客户表单共享上下文。
// 这里钉的是页面怎么接线(区块渲染出来、候选人请求发出、选项渲染), 控件本身用替身(见 test-helpers/picker-stubs.js)。
// 换成 PersonPicker 之后, 这个文件一行不改, 应该照样全绿。

const state = vi.hoisted(() => ({
  customerApi: {
    getCustomer: vi.fn(), saveCustomerWithIndicator: vi.fn(), updateCustomerWithIndicator: vi.fn(),
    getSimpleUserList: vi.fn(), getContacts: vi.fn(), addContact: vi.fn(), updateContact: vi.fn(),
    deleteContact: vi.fn(), getIndicator: vi.fn(), getCustomerGroupNames: vi.fn(),
  },
  systemApi: { getDeptList: vi.fn(), getDictData: vi.fn() },
  store: { hasPermission: vi.fn(() => true), userId: null },
  routeParams: /** @type {any} */ ({}),
}))

vi.mock('@/api/customer', () => state.customerApi)
vi.mock('@/api/system', () => state.systemApi)
vi.mock('@/store/user', () => ({ useUserStore: () => state.store }))
vi.mock('vue-router', () => ({
  useRouter: () => ({ push: vi.fn(), replace: vi.fn() }),
  useRoute: () => ({ params: state.routeParams, query: {} }),
  // utils/request 会把 @/router 一并拉进来, 这里补齐它的最小面(守卫/错误钩子等一律空函数)
  createRouter: () => {
    const stubRouter = { push: vi.fn(), replace: vi.fn() }
    return new Proxy(stubRouter, { get: (/** @type {any} */ target, /** @type {any} */ key) => (key in target ? target[key] : vi.fn()) })
  },
  createWebHistory: () => ({}),
}))

import OrgSection from './OrgSection.vue'
import { CustomerFormKey, useCustomerForm } from '@/composables/useCustomerForm'

const stubs = {
  ...pickerStubs,
  'el-form-item': { props: ['label'], template: '<div class="form-item"><span class="label">{{ label }}</span><slot /></div>' },
}

// 夹具: /customer/users/simple 只给 id 与 realName; 部门是 deptType 2=大区 / 3=办事处。名字都是编的
const USERS = [{ id: 21, realName: '成员甲' }, { id: 22, realName: '成员乙' }, { id: 23, realName: '成员丙' }]
const DEPTS = [
  { id: 2, deptName: '部门A', deptType: 2, parentId: 1 },
  { id: 3, deptName: '办事处B', deptType: 3, parentId: 2 },
]

const pickerByPlaceholder = (wrapper, placeholder) =>
  wrapper.findAllComponents(PickerStub).find(w => w.attributes('data-placeholder') === placeholder)
const optionsOf = (wrapper, placeholder) =>
  (pickerByPlaceholder(wrapper, placeholder)?.findAll('.opt') || []).map(o => o.text())

/** 造真实客户表单上下文(与 add.vue 同一工厂), 加载部门/人员选项, 挂载组织区块 */
async function mountOrgSection(users = () => Promise.resolve({ data: USERS })) {
  state.customerApi.getSimpleUserList.mockImplementation(users)
  state.systemApi.getDeptList.mockResolvedValue({ data: DEPTS })
  state.systemApi.getDictData.mockResolvedValue({ data: [] })
  state.customerApi.getCustomerGroupNames.mockResolvedValue({ data: [] })
  const ctx = useCustomerForm()
  // 选项加载走真实入口 loadFormData(新增场景 = loadOptions + 字典; 编辑数据此处不触发)
  await ctx.loadFormData()
  await flushPromises()
  const wrapper = mount(OrgSection, { global: { stubs, provide: { [CustomerFormKey]: ctx } } })
  await flushPromises()
  return { wrapper, ctx }
}

describe('customer/OrgSection.vue 归属与负责人区块的接线', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('区块渲染且第一负责人候选已加载: 候选人请求发出、选项渲染, 管理上级同源', async () => {
    const { wrapper } = await mountOrgSection()
    expect(wrapper.find('.section-label').text()).toBe('归属与负责人')
    expect(state.customerApi.getSimpleUserList).toHaveBeenCalledTimes(1)
    expect(optionsOf(wrapper, '请选择负责人')).toEqual(['成员甲', '成员乙', '成员丙'])
    expect(optionsOf(wrapper, '选择上级（选填）')).toEqual(['成员甲', '成员乙', '成员丙'])
    wrapper.unmount()
  })

  it('候选人接口失败: 负责人下拉为空、不抛错, 大区选项照常来自部门接口', async () => {
    const { wrapper } = await mountOrgSection(() => Promise.reject(new Error('500')))
    expect(state.customerApi.getSimpleUserList).toHaveBeenCalledTimes(1)
    expect(optionsOf(wrapper, '请选择负责人')).toEqual([])
    expect(optionsOf(wrapper, '请选择大区')).toEqual(['部门A'])
    expect(wrapper.find('.section-label').text()).toBe('归属与负责人')
    wrapper.unmount()
  })
})
