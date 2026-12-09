import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { PickerStub, pickerStubs, pick } from '@/test-helpers/picker-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】审批中心的「转交审批节点」选人(单选)与部门树筛选。
// 【P4 已替换】转交给谁换成 PersonPicker(单选、含本人): 候选、搜索在组件和统一选人接口里, 页面不再借用人员管理接口
// (旧写法打开弹窗要拉一遍人员管理列表, 没有人员查看权限的账号打开是空的)。
// 这里钉的是页面怎么接线(用的是组件、传了什么、选了谁、确认时带哪个节点与目标用户编号), 控件本身用替身
// (见 test-helpers/picker-stubs.js)。「候选人从哪来」那条按单子第四节的例外, 改成了「用的是组件、页面不再自己取候选人」。

const state = vi.hoisted(() => ({
  store: { hasPermission: vi.fn(), isAdmin: vi.fn(), refreshBadges: vi.fn() },
  push: vi.fn(),
  api: {
    getApprovalList: vi.fn(),
    getApprovalDetail: vi.fn(),
    approve: vi.fn(),
    reject: vi.fn(),
    getApprovalStatistics: vi.fn(),
    transferApprovalNode: vi.fn(),
    getUserList: vi.fn(),
  },
  http: { get: vi.fn() },
  message: { success: vi.fn(), error: vi.fn(), warning: vi.fn() },
  box: { prompt: vi.fn(), confirm: vi.fn() },
}))

vi.mock('@/store/user', () => ({ useUserStore: () => state.store }))
vi.mock('vue-router', () => ({ useRouter: () => ({ push: state.push }) }))
vi.mock('element-plus', () => ({ ElMessage: state.message, ElMessageBox: state.box }))
vi.mock('@/api/approval', () => ({
  getApprovalList: state.api.getApprovalList,
  getApprovalDetail: state.api.getApprovalDetail,
  approve: state.api.approve,
  reject: state.api.reject,
  getApprovalStatistics: state.api.getApprovalStatistics,
  transferApprovalNode: state.api.transferApprovalNode,
}))
// 页面已经不引这个模块了; 留着替身是为了断言「不再借用人员管理接口取候选人」
vi.mock('@/api/system', () => ({ getUserList: state.api.getUserList }))
vi.mock('@/utils/request', () => ({ default: { get: state.http.get } }))

import ApprovalIndex from './index.vue'
import PersonPicker from '@/components/PersonPicker.vue'

// Element Plus 桩: 渲染插槽
const SLOT = { template: '<div class="el-stub"><slot name="header" /><slot /><slot name="footer" /></div>' }
const BUTTON = {
  props: ['disabled', 'loading', 'type', 'size', 'link', 'circle', 'plain'],
  template: '<button class="btn-stub" :disabled="disabled"><slot /></button>',
}
const stubs = {
  ...pickerStubs,
  'el-tree-select': PickerStub,
  'el-tabs': SLOT, 'el-tab-pane': SLOT, 'el-input': { template: '<input />' },
  'el-table': { template: '<div class="table"><slot /></div>' }, 'el-table-column': { template: '<div />' },
  'el-tag': { template: '<span><slot /></span>' }, 'el-pagination': { template: '<div class="pager" />' },
  'el-drawer': SLOT, 'el-skeleton': { props: ['loading', 'rows', 'animated'], template: '<div><slot /></div>' },
  'el-descriptions': SLOT, 'el-descriptions-item': { props: ['label'], template: '<div class="desc-item">{{ label }}<slot /></div>' },
  'el-timeline': SLOT, 'el-timeline-item': { props: ['timestamp', 'type'], template: '<div class="node"><slot /></div>' },
  'el-button': BUTTON, 'el-icon': { template: '<i><slot /></i>' }, 'el-dialog': SLOT,
  'el-form': SLOT, 'el-form-item': SLOT, 'el-input-number': { template: '<div />' },
  // 模板里的图标走全局注册, 测试里没人注册, 统一给桩
  CircleCheck: { template: '<i />' }, Check: { template: '<i />' }, Close: { template: '<i />' },
}

// 夹具: 人名/客户名都是编的
const APPROVAL = { id: 501, approvalCode: 'P2026-001', approvalType: 'transfer', customerName: '测试客户丙', status: 'pending' }
const NODE = { id: 7, approvalId: 501, nodeOrder: 2, status: 'pending', approverName: '成员甲', operatedAt: null }
const DEPTS = [{ id: 11, deptName: '部门A', children: [{ id: 12, deptName: '办事处B' }] }]

const findTree = (wrapper) => wrapper.findAllComponents(PickerStub)
  .find((w) => w.attributes('data-placeholder') === '选择部门（含全部子部门）')
const btnByText = (wrapper, text) => wrapper.findAll('.btn-stub').find((b) => b.text() === text)
const transferTarget = (wrapper) => wrapper.findComponent(PersonPicker)

/** 挂载审批页并等首屏请求返回 */
async function openPage() {
  const wrapper = mount(ApprovalIndex, { global: { stubs, directives: { loading: {} } } })
  await flushPromises()
  return wrapper
}

/** 打开审批详情抽屉并点「转交」: 表格行链接在真实 el-table 里才有行上下文, 桩拿不到, 故直接调用页面的打开入口 */
async function openTransferDialog(wrapper) {
  await /** @type {any} */ (wrapper.vm).openDetail(APPROVAL)
  await flushPromises()
  const btn = btnByText(wrapper, '转交')
  expect(btn).toBeTruthy()
  await btn.trigger('click')
  await flushPromises()
}

describe('approval/index.vue 转交审批节点的接线', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    state.store.hasPermission.mockImplementation((p) => ['approval:transfer', 'approval:approve', 'approval:reject'].includes(p))
    state.store.isAdmin.mockReturnValue(false)
    state.api.getApprovalList.mockResolvedValue({ data: { records: [], total: 0 } })
    state.api.getApprovalStatistics.mockResolvedValue({ data: { pending: 0, mine: 0 } })
    state.api.getApprovalDetail.mockResolvedValue({ data: { approval: APPROVAL, nodes: [NODE] } })
    state.api.transferApprovalNode.mockResolvedValue({ data: true })
    state.http.get.mockResolvedValue({ data: DEPTS })
  })

  it('转交弹窗里是单选的选人组件(含本人), 刚打开没选人; 部门树筛选来自 approval 模块的范围接口', async () => {
    const wrapper = await openPage()
    // 部门树筛选: 选项来自 /common/scope/depts?module=approval(与列表同一次范围解析)
    expect(state.http.get).toHaveBeenCalledWith('/common/scope/depts', { params: { module: 'approval' } })
    const tree = findTree(wrapper)
    expect(tree).toBeTruthy()
    expect(tree.attributes('data-value')).toBe('null')

    await openTransferDialog(wrapper)
    expect(transferTarget(wrapper).exists()).toBe(true)
    expect(transferTarget(wrapper).props('multiple')).toBe(false)
    expect(transferTarget(wrapper).props('includeSelf')).toBe(true)
    expect(wrapper.text()).toContain('当前审批人：成员甲（第 2 级）')
    // 刚打开没选任何人
    expect(transferTarget(wrapper).props('modelValue')).toBeNull()
    wrapper.unmount()
  })

  it('页面不再借用人员管理接口取候选人(候选由组件自己取)', async () => {
    const wrapper = await openPage()
    await openTransferDialog(wrapper)
    expect(state.api.getUserList).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('没选人就点确认: 按钮不可用, 转交接口不被调', async () => {
    const wrapper = await openPage()
    await openTransferDialog(wrapper)
    const confirm = btnByText(wrapper, '确认转交')
    expect(confirm.attributes('disabled')).toBe('')
    await confirm.trigger('click')
    await flushPromises()
    expect(state.api.transferApprovalNode).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('选人后确认转交: 以所选目标用户与当前节点调转交接口, 提示成功并刷新列表与详情', async () => {
    const wrapper = await openPage()
    await openTransferDialog(wrapper)

    // 选「成员乙」→ 值回填, 确认按钮可点
    pick(transferTarget(wrapper), 22)
    await flushPromises()
    expect(transferTarget(wrapper).props('modelValue')).toBe(22)
    expect(btnByText(wrapper, '确认转交').attributes('disabled')).toBeUndefined()

    await btnByText(wrapper, '确认转交').trigger('click')
    await flushPromises()
    // 接口参数 = 审批单编号 + 节点编号 + 目标用户编号
    expect(state.api.transferApprovalNode).toHaveBeenCalledTimes(1)
    expect(state.api.transferApprovalNode).toHaveBeenCalledWith(501, 7, 22)
    expect(state.message.success).toHaveBeenCalledWith('已转交')
    // 转交成功后刷新列表与详情轨迹(挂载时各一次 + 成功后各一次)
    expect(state.api.getApprovalList).toHaveBeenCalledTimes(2)
    expect(state.api.getApprovalDetail).toHaveBeenCalledTimes(2)
    wrapper.unmount()
  })

  it('关掉转交弹窗再打开: 上一次选的人清掉', async () => {
    const wrapper = await openPage()
    await openTransferDialog(wrapper)
    pick(transferTarget(wrapper), 22)
    await flushPromises()
    expect(transferTarget(wrapper).props('modelValue')).toBe(22)

    const vm = /** @type {any} */ (wrapper.vm)
    vm.transferVisible = false
    await flushPromises()
    await openTransferDialog(wrapper)
    expect(transferTarget(wrapper).props('modelValue')).toBeNull()
    wrapper.unmount()
  })
})
