import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, config, flushPromises } from '@vue/test-utils'
import { PickerStub, pick } from '@/test-helpers/picker-stubs'

// 【2026-12-01 硬编码清点 A3 防复发钉】转交门禁收口进 canTransfer():
// 模板裸写 userStore.isAdmin 缺调用括号曾致门禁恒真(全部用户可见转交按钮)。
// 本钉锁三件事: admin+pending 可转交 / 非 admin 不可 / 非 pending 不可。
//
// 【PERSON-PICKER-DELTA-20261208 P4】四个选人处(离职人、继任人、组织调动的人员、转交的新审批人)已换成 PersonPicker。
// 此前这里钉「选项文字是姓名（账号）」的四条用例(账号另从人员管理列表接口补)随旧下拉下线: 候选、账号显示都在组件和
// 统一选人接口里(账号只对有人员查看权限的人下发, 口径同人员管理列表)。现在钉的是页面怎么接线: 四处都是单选的组件、
// 含本人、页面不再自己取人、选了谁提交时就是那个编号。控件用替身(见 test-helpers/picker-stubs.js)。

function makeStore(isAdminValue) {
  // 真实 userStore.isAdmin 是方法(见 store/user.js)——mock 必须给函数, 布尔会复现"缺括号恒真"
  return { hasPermission: () => true, isAdmin: () => isAdminValue }
}

const store = { value: makeStore(true) }
// 请求桩: 各用例按接口地址给应答
const { get, post } = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn() }))
/** 提交时交给接口的载荷(表单对象提交之后会被原样重置, 所以在调用的那一刻抄一份) */
const sent = []

vi.mock('@/composables/useUserList', () => ({
  // 页面不该再从共享上下文里取候选人: 取了就报错
  injectUserList: () => new Proxy({ userStore: store.value, deptTree: [] }, {
    get: (target, key) => {
      if (key === 'userOptions') throw new Error('页面不该再从共享上下文取候选人')
      return target[/** @type {keyof typeof target} */ (key)]
    },
  }),
}))
vi.mock('@/utils/request', () => ({ default: { get: /** @type {any} */ (get), post: /** @type {any} */ (post) } }))
vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), warning: vi.fn(), error: vi.fn() },
  ElMessageBox: { confirm: vi.fn() },
}))

import LifecycleDialog from './LifecycleDialog.vue'
import PersonPicker from '@/components/PersonPicker.vue'

config.global.stubs = {
  'el-dialog': { template: '<div class="dialog"><slot /></div>' },
  'el-tabs': { template: '<div><slot /></div>' },
  'el-tab-pane': { template: '<div><slot /></div>' },
  'el-table': { template: '<div class="table"><slot /></div>' },
  'el-table-column': { template: '<div />' },
  'el-button': { template: '<button><slot /></button>' },
  'el-form': { template: '<form><slot /></form>' },
  'el-form-item': { template: '<div><slot /></div>' },
  'el-select': { template: '<div class="select"><slot /></div>' },
  'el-option': { props: ['label', 'value'], template: '<div class="opt">{{ label }}</div>' },
  'el-input': true,
  'el-switch': true,
  'el-checkbox': true,
  PersonPicker: PickerStub,
}

const mountDialog = () => {
  const wrapper = mount(LifecycleDialog)
  return wrapper
}

const pickersOf = (wrapper) => wrapper.findAllComponents(PersonPicker)
const byPlaceholder = (wrapper, placeholder) => pickersOf(wrapper).find(w => w.props('placeholder') === placeholder)

describe('system/LifecycleDialog.vue 转交门禁(canTransfer)', () => {
  it('admin + pending 行: 门禁为真', () => {
    store.value = makeStore(true)
    const wrapper = mountDialog()
    expect(/** @type {any} */ (wrapper.vm).canTransfer({ status: 'pending' })).toBe(true)
  })

  it('非 admin + pending 行: 门禁为假(修复前 isAdmin 缺括号恒为真)', () => {
    store.value = makeStore(false)
    const wrapper = mountDialog()
    expect(/** @type {any} */ (wrapper.vm).canTransfer({ status: 'pending' })).toBe(false)
  })

  it('admin 但非 pending 行: 门禁为假', () => {
    store.value = makeStore(true)
    const wrapper = mountDialog()
    expect(/** @type {any} */ (wrapper.vm).canTransfer({ status: 'approved' })).toBe(false)
  })
})

describe('system/LifecycleDialog.vue 四个选人处的接线', () => {
  beforeEach(() => {
    get.mockReset()
    post.mockReset()
    sent.length = 0
    get.mockResolvedValue({ data: [] })
    post.mockImplementation((/** @type {string} */ url, /** @type {any} */ data) => {
      sent.push({ url, data: { ...data } })
      return Promise.resolve({ data: true })
    })
    store.value = makeStore(true)
  })

  it('离职人、继任人、组织调动的人员、转交的新审批人是四个单选的 PersonPicker(都含本人), 占位文字照旧', () => {
    const wrapper = mountDialog()
    // 替身不按「显示没显示」折叠内容: 离职交接两个、组织调动一个、转交弹窗一个, 都在
    expect(pickersOf(wrapper)).toHaveLength(4)
    for (const p of pickersOf(wrapper)) {
      expect(p.props('multiple')).toBe(false)
      expect(p.props('includeSelf')).toBe(true)
    }
    expect(byPlaceholder(wrapper, '选择离职人员')).toBeTruthy()
    expect(byPlaceholder(wrapper, '可跨区选择继任人')).toBeTruthy()
    expect(byPlaceholder(wrapper, '选择人员')).toBeTruthy()
    // 转交弹窗的新审批人原来是没有占位文字的下拉: 页面照旧不传占位文字, 用组件自己的默认值(替身不替组件定默认值)
    expect(pickersOf(wrapper)[3].props('placeholder')).toBe('')
    wrapper.unmount()
  })

  it('申请记录里的状态筛选不是选人, 还是下拉', () => {
    const wrapper = mountDialog()
    expect(wrapper.findAll('.opt').map(w => w.text())).toEqual(['待审批', '已通过', '已驳回', '已回滚'])
    wrapper.unmount()
  })

  it('弹窗打开时页面不再自己调人员接口(候选、账号都由组件取), 只拉了申请记录', async () => {
    const wrapper = mountDialog()
    await /** @type {any} */ (wrapper.vm).open()
    await flushPromises()
    expect(get.mock.calls.map(c => String(c[0]))).toEqual(['/system/lifecycle/requests'])
    wrapper.unmount()
  })

  it('提交离职交接: 载荷里的离职人、继任人是选中的编号', async () => {
    const wrapper = mountDialog()
    pick(byPlaceholder(wrapper, '选择离职人员'), 7)
    pick(byPlaceholder(wrapper, '可跨区选择继任人'), 8)
    await flushPromises()
    await /** @type {any} */ (wrapper.vm).submitHandover()
    expect(sent).toMatchObject([{ url: '/system/lifecycle/handover', data: { fromUserId: 7, toUserId: 8 } }])
    wrapper.unmount()
  })

  it('提交组织调动: 载荷里的人员是选中的编号', async () => {
    const wrapper = mountDialog()
    const vm = /** @type {any} */ (wrapper.vm)
    pick(byPlaceholder(wrapper, '选择人员'), 9)
    vm.move.toDeptId = 3
    await flushPromises()
    await vm.submitMove()
    expect(sent).toMatchObject([{ url: '/system/lifecycle/org-move', data: { userId: 9, toDeptId: 3 } }])
    wrapper.unmount()
  })

  it('转交审批人: 确认时载荷里的新审批人是选中的编号', async () => {
    const wrapper = mountDialog()
    const vm = /** @type {any} */ (wrapper.vm)
    vm.openTransfer({ id: 501, status: 'pending', approver_id: 1, approver_name: '甲' })
    pick(pickersOf(wrapper)[3], 5)
    await flushPromises()
    await vm.submitTransfer()
    expect(sent).toMatchObject([{ url: '/system/lifecycle/requests/501/transfer-approver', data: { newApproverId: 5 } }])
    wrapper.unmount()
  })
})
