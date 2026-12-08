// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】客户详情页「分享客户」的选人(多选)。
// 钉的是页面怎么接线(已分享的人来自 getShares、候选来自人员简单接口、确认时 addShares 带客户编号与所选编号、失败弹错不静默), 控件本身用替身。
// 共享状态走真实的 useCustomerDetail(detail.vue 实例化并 provide), 接口全部在 @/api/customer 模块层替换。
import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { PickerStub, pickerStubs, pick } from '@/test-helpers/picker-stubs'

const state = vi.hoisted(() => ({
  push: vi.fn(),
  api: {
    getCustomer: vi.fn(), getCustomerLogs: vi.fn(), addCustomerLog: vi.fn(),
    getInvoices: vi.fn(), getInvoiceSummary: vi.fn(),
    getPayments: vi.fn(), getPaymentSummary: vi.fn(),
    getContacts: vi.fn(), addContact: vi.fn(), updateContact: vi.fn(), deleteContact: vi.fn(),
    getIndicator: vi.fn(), saveIndicator: vi.fn(), saveRelationship: vi.fn(),
    getShares: vi.fn(), addShares: vi.fn(), removeShare: vi.fn(), getSimpleUserList: vi.fn(),
    getStageAmounts: vi.fn(), saveStageAmount: vi.fn(),
  },
  message: { success: vi.fn(), error: vi.fn(), warning: vi.fn() },
}))

vi.mock('vue-router', () => ({
  useRoute: () => ({ params: { id: '1' }, query: {} }),
  useRouter: () => ({ push: state.push }),
}))
vi.mock('element-plus', () => ({
  ElMessage: state.message,
  ElMessageBox: { confirm: vi.fn(), prompt: vi.fn() },
}))
vi.mock('@/api/customer', () => state.api)
vi.mock('@/api/system', () => ({ getDictData: vi.fn() }))
vi.mock('@/api/approval', () => ({ submitApproval: vi.fn() }))
vi.mock('@/api/incentive', () => ({ getScoreByCustomer: vi.fn(), getCategoryTree: vi.fn() }))
vi.mock('@/utils/request', () => ({ default: { get: vi.fn().mockResolvedValue({ data: [] }) } }))
vi.mock('@/utils/token', () => ({
  getDownloadToken: vi.fn(() => 't'),
  refreshDownloadToken: vi.fn(() => Promise.resolve('t')),
}))
vi.mock('@/utils/download', () => ({ downloadFile: vi.fn() }))

import Detail from './detail.vue'
import { useUserStore } from '@/store/user'

// 五个 tab 子组件整替; el-* 最小桩(替身渲染插槽, 按钮带类名好按文字找)
const stubs = {
  ...pickerStubs,
  InfoTab: true, FinanceTab: true, IndicatorTab: true, IncentiveTab: true, LogsTab: true, EventsTab: true,
  'el-tabs': { template: '<div class="tabs"><slot /></div>' },
  'el-tab-pane': { template: '<div><slot /></div>' },
  'el-dialog': { template: '<div class="dialog"><slot name="header" /><slot /><slot name="footer" /></div>' },
  'el-alert': { props: ['title'], template: '<div class="alert">{{ title }}<slot /></div>' },
  'el-button': { props: ['disabled', 'size', 'type', 'link'], template: '<button class="btn-stub"><slot /></button>' },
  'el-tag': { template: '<span class="tag"><slot /></span>' },
  'el-icon': { template: '<i><slot /></i>' },
  // 模板里的图标走全局注册, 测试里没人注册, 统一给桩
  ArrowLeft: { template: '<i />' }, Edit: { template: '<i />' }, Share: { template: '<i />' },
  OfficeBuilding: { template: '<i />' }, PriceTag: { template: '<i />' }, User: { template: '<i />' },
  Connection: { template: '<i />' }, Medal: { template: '<i />' }, Warning: { template: '<i />' },
  Trophy: { template: '<i />' }, StarFilled: { template: '<i />' }, TrendCharts: { template: '<i />' },
  CircleCheck: { template: '<i />' }, Money: { template: '<i />' },
}

// 夹具: 人名/客户名都是编的; 候选形状照 /customer/users/simple 应答(只有 id 与 realName)
const USERS = [{ id: 21, realName: '成员甲' }, { id: 22, realName: '成员乙' }, { id: 23, realName: '成员丙' }]
const CUSTOMER = { id: 1, customerName: '测试客户丙', ownerName: '成员甲', expireDate: '2026-12-31' }

const findSelect = (wrapper) => wrapper.findAllComponents(PickerStub)
  .find((w) => w.attributes('data-placeholder') === '选择用户...')
const btnByText = (wrapper, text) => wrapper.findAll('.btn-stub').find((b) => b.text() === text)

/** 挂载详情页等首屏返回, 再点「分享」打开弹窗 */
async function openShareDialog() {
  const wrapper = mount(Detail, { global: { stubs, directives: { loading: {} } } })
  await flushPromises()
  expect(wrapper.find('.hero-card').exists()).toBe(true)
  const shareBtn = btnByText(wrapper, '分享')
  expect(shareBtn).toBeTruthy()
  await shareBtn.trigger('click')
  await flushPromises()
  return wrapper
}

describe('customer/detail.vue 分享客户的接线', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
    // 有 customer:edit 且非 admin 才有分享入口(平台 admin 分享必 403, 入口隐藏)
    const store = useUserStore()
    store.$patch({ permissions: new Set(['customer:edit']), roles: [], username: 't001' })
    state.api.getCustomer.mockResolvedValue({ data: CUSTOMER })
    state.api.getCustomerLogs.mockResolvedValue({ data: [] })
    state.api.getIndicator.mockResolvedValue({ data: null })
    state.api.getShares.mockResolvedValue({ data: [] })
    state.api.getSimpleUserList.mockResolvedValue({ data: USERS })
    state.api.addShares.mockResolvedValue({ data: true })
  })

  it('打开分享弹窗: 渲染已分享的人, 候选下拉已加载(选项来自人员简单接口)', async () => {
    state.api.getShares.mockResolvedValue({ data: [{ id: 901, sharedToUserId: 21, sharedToUserName: '成员甲' }] })
    const wrapper = await openShareDialog()

    // 候选在打开弹窗前的首屏就加载(loadUsers)
    expect(state.api.getSimpleUserList).toHaveBeenCalledTimes(1)
    // 已分享的人渲染成可关标签
    const tags = wrapper.findAll('.tag').map((t) => t.text())
    expect(tags).toContain('成员甲')
    // 候选下拉: 多选、默认未选, 选项是接口给的人
    const select = findSelect(wrapper)
    expect(select).toBeTruthy()
    expect(select.attributes('data-multiple')).toBe('')
    expect(select.attributes('data-value')).toBe('[]')
    expect(select.findAll('.opt').map((o) => o.text())).toEqual(['成员甲', '成员乙', '成员丙'])
  })

  it('选人确认分享: addShares 以客户编号与所选编号调用, 提示成功并刷新分享列表、清空已选', async () => {
    state.api.getShares.mockResolvedValue({ data: [{ id: 901, sharedToUserId: 21, sharedToUserName: '成员甲' }] })
    const wrapper = await openShareDialog()
    const select = findSelect(wrapper)

    pick(select, [22])
    await flushPromises()
    expect(select.attributes('data-value')).toBe('[22]')

    await btnByText(wrapper, '确认分享').trigger('click')
    await flushPromises()
    // 客户编号来自路由参数, 目标用户编号是所选
    expect(state.api.addShares).toHaveBeenCalledTimes(1)
    expect(state.api.addShares).toHaveBeenCalledWith('1', [22])
    expect(state.message.success).toHaveBeenCalledWith('已分享')
    // 成功后拉最新分享列表回填, 已选清空、弹窗关闭
    expect(state.api.getShares).toHaveBeenCalledTimes(2)
    expect(findSelect(wrapper).attributes('data-value')).toBe('[]')
    // v-model 的关闭状态不在替身 DOM 上, 读页面 setup 态确认(仅此一处读内部变量)
    expect(/** @type {any} */ (wrapper.vm).showShareDialog).toBe(false)
  })

  it('分享接口失败: 弹错误提示不静默, 不提示成功、不刷新分享列表', async () => {
    state.api.addShares.mockRejectedValueOnce({ response: { data: { message: '无有效集团归属，禁止共享' } } })
    const wrapper = await openShareDialog()
    const select = findSelect(wrapper)

    pick(select, [22])
    await flushPromises()
    await btnByText(wrapper, '确认分享').trigger('click')
    await flushPromises()

    expect(state.api.addShares).toHaveBeenCalledWith('1', [22])
    expect(state.message.error).toHaveBeenCalledWith('无有效集团归属，禁止共享')
    expect(state.message.success).not.toHaveBeenCalled()
    expect(state.api.getShares).toHaveBeenCalledTimes(1)
  })
})
