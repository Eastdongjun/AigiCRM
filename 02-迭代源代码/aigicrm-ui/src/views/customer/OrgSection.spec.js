import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { PickerStub, pickerStubs, pick } from '@/test-helpers/picker-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】选人组件要替换的第 14 处:
// 客户表单组织区块的「第一负责人」「管理上级」。
// 【P4 已替换】候选、搜索在 PersonPicker 和统一选人接口里。这里钉的是页面怎么接线(区块渲染出来、两个选人控件的参数、
// 选了谁回填到哪、公海池里的客户禁不禁用、大区选项从哪来), 控件本身用替身(见 test-helpers/picker-stubs.js)。
// 「候选人请求发出、选项渲染」的两条断言按单子第四节的例外, 改成了「用的是组件、含本人、表单不再自己取人」。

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
import PersonPicker from '@/components/PersonPicker.vue'
import { CustomerFormKey, useCustomerForm } from '@/composables/useCustomerForm'

const stubs = {
  ...pickerStubs,
  'el-form-item': { props: ['label'], template: '<div class="form-item"><span class="label">{{ label }}</span><slot /></div>' },
}

// 夹具: 部门是 deptType 2=大区 / 3=办事处; 编辑时加载的那一行客户各用例自己给。名字都是编的
const DEPTS = [
  { id: 2, deptName: '部门A', deptType: 2, parentId: 1 },
  { id: 3, deptName: '办事处B', deptType: 3, parentId: 2 },
]

const pickers = (wrapper) => wrapper.findAllComponents(PersonPicker)
const ownerOf = (wrapper) => pickers(wrapper).find(w => w.props('placeholder') === '请选择负责人')
const managerOf = (wrapper) => pickers(wrapper).find(w => w.props('placeholder') === '选择上级（选填）')
/** 区块里除了两个选人控件, 剩下的下拉(替身是同一个, 按元素认)各是什么 */
const otherSelects = (wrapper) => {
  const pickerEls = pickers(wrapper).map(w => w.element)
  return wrapper.findAllComponents(PickerStub).filter(w => !pickerEls.includes(w.element)).map(w => w.attributes('data-placeholder'))
}

/** 造真实客户表单上下文(与 add.vue 同一工厂), 加载选项(传 customer = 编辑这一行, 不传 = 新增), 挂载组织区块 */
async function mountOrgSection({ customer = null, userId = null } = {}) {
  state.systemApi.getDeptList.mockResolvedValue({ data: DEPTS })
  state.systemApi.getDictData.mockResolvedValue({ data: [] })
  state.customerApi.getCustomerGroupNames.mockResolvedValue({ data: [] })
  state.store.userId = userId
  if (customer) {
    state.routeParams.id = String(customer.id)
    state.customerApi.getCustomer.mockResolvedValue({ data: customer })
    state.customerApi.getContacts.mockResolvedValue({ data: [] })
    state.customerApi.getIndicator.mockResolvedValue({ data: null })
  }
  const ctx = useCustomerForm()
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
  afterEach(() => {
    state.routeParams.id = undefined
    state.store.userId = null
  })

  it('区块渲染: 第一负责人、管理上级是两个单选的 PersonPicker(都含本人、大号), 没有旧的下拉; 大区、办事处还是下拉', async () => {
    const { wrapper } = await mountOrgSection()
    expect(wrapper.find('.section-label').text()).toBe('归属与负责人')
    expect(pickers(wrapper)).toHaveLength(2)
    for (const p of pickers(wrapper)) {
      expect(p.props('multiple')).toBe(false)
      expect(p.props('includeSelf')).toBe(true)
      expect(p.props('size')).toBe('large')
      expect(p.props('disabled')).toBe(false)
    }
    // 第一负责人是必填, 不能清空; 管理上级选填, 能清空
    expect(ownerOf(wrapper).props('clearable')).toBe(false)
    expect(managerOf(wrapper).props('clearable')).toBe(true)
    expect(otherSelects(wrapper)).toEqual(['请选择大区', '请选择办事处'])
    wrapper.unmount()
  })

  it('表单加载选项时不再调旧的选人接口(候选由组件自己取)', async () => {
    await mountOrgSection()
    expect(state.customerApi.getSimpleUserList).not.toHaveBeenCalled()
  })

  it('新增时第一负责人默认是自己; 换人、选管理上级后回填到表单', async () => {
    const { wrapper, ctx } = await mountOrgSection({ userId: 7 })
    expect(ctx.form.ownerId).toBe(7)
    expect(ownerOf(wrapper).props('modelValue')).toBe(7)
    pick(ownerOf(wrapper), 21)
    pick(managerOf(wrapper), 22)
    await flushPromises()
    expect(ctx.form.ownerId).toBe(21)
    expect(ctx.form.managerId).toBe(22)
    wrapper.unmount()
  })

  it('编辑公海池里的客户: 第一负责人禁用、照旧回显现任负责人; 管理上级照常可选', async () => {
    const { wrapper, ctx } = await mountOrgSection({ customer: { id: 5, ownerId: 21, managerId: 22, status: 'sea' } })
    expect(ctx.isPoolCustomer.value).toBe(true)
    expect(ownerOf(wrapper).props('disabled')).toBe(true)
    expect(ownerOf(wrapper).props('modelValue')).toBe(21)
    expect(managerOf(wrapper).props('disabled')).toBe(false)
    expect(wrapper.text()).toContain('公海池内客户负责人不可修改')
    wrapper.unmount()
  })

  it('编辑不在公海池里的客户: 第一负责人可以改', async () => {
    const { wrapper } = await mountOrgSection({ customer: { id: 6, ownerId: 21, status: 'normal' } })
    expect(ownerOf(wrapper).props('disabled')).toBe(false)
    wrapper.unmount()
  })

  it('页面不再从共享上下文里取候选人(取了就报错)', async () => {
    const guarded = new Proxy(useCustomerForm(), {
      get: (target, key) => {
        if (key === 'users') throw new Error('页面不该再取候选人列表')
        return target[/** @type {keyof typeof target} */ (key)]
      },
    })
    const wrapper = mount(OrgSection, { global: { stubs, provide: { [CustomerFormKey]: guarded } } })
    expect(wrapper.find('.section-label').text()).toBe('归属与负责人')
    wrapper.unmount()
  })
})
