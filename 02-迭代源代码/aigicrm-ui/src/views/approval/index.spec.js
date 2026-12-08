import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { PickerStub, pickerStubs } from '@/test-helpers/picker-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】审批中心的「转交审批节点」选人(单选)与部门树筛选。
// 钉的是页面怎么接线(候选人从人员管理接口来、选了谁、确认时带哪个节点与目标用户编号), 控件本身用替身。
// 已知待修项(不钉死): 候选人借用 /system/users 接口, 无该权限的账号是空列表——换实现后本文件应一行不改照样全绿。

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
vi.mock('@/api/system', () => ({ getUserList: state.api.getUserList }))
vi.mock('@/utils/request', () => ({ default: { get: state.http.get } }))

import ApprovalIndex from './index.vue'

// Element Plus 桩: 渲染插槽; 单选组替身把所选值写到 data-value 上
const SLOT = { template: '<div class="el-stub"><slot name="header" /><slot /><slot name="footer" /></div>' }
const BUTTON = {
  props: ['disabled', 'loading', 'type', 'size', 'link', 'circle', 'plain'],
  template: '<button class="btn-stub" :disabled="disabled"><slot /></button>',
}
const RadioGroupStub = {
  name: 'RadioGroupStub',
  props: { modelValue: { type: null, default: null } },
  emits: ['update:modelValue', 'change'],
  provide() {
    const self = this
    return { transferPick: (v) => { self.$emit('update:modelValue', v); self.$emit('change', v) } }
  },
  template: '<div class="radio-group" :data-value="modelValue === null || modelValue === undefined ? \'\' : String(modelValue)"><slot /></div>',
}
const RadioStub = {
  name: 'RadioStub',
  props: { value: { type: null, default: null } },
  inject: { transferPick: { default: null } },
  emits: ['update:modelValue', 'change'],
  template: '<label class="radio-item" @click="transferPick && transferPick(value)"><slot /></label>',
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
  'el-radio-group': RadioGroupStub, 'el-radio': RadioStub,
  'el-empty': { props: ['description', 'imageSize'], template: '<div class="empty">{{ description }}</div>' },
  'el-form': SLOT, 'el-form-item': SLOT, 'el-input-number': { template: '<div />' },
  // 模板里的图标走全局注册, 测试里没人注册, 统一给桩
  CircleCheck: { template: '<i />' }, Check: { template: '<i />' }, Close: { template: '<i />' },
}

// 夹具: 人名/客户名都是编的; 候选人形状照 /system/users 应答(含 status, 页面按 status===1 过滤)
const APPROVAL = { id: 501, approvalCode: 'P2026-001', approvalType: 'transfer', customerName: '测试客户丙', status: 'pending' }
const NODE = { id: 7, approvalId: 501, nodeOrder: 2, status: 'pending', approverName: '成员甲', operatedAt: null }
const USERS = [
  { id: 21, realName: '成员甲', username: 't021', status: 1 },
  { id: 22, realName: '成员乙', username: 't022', status: 1 },
  { id: 23, realName: '成员丙', username: 't023', status: 0 },
]
const DEPTS = [{ id: 11, deptName: '部门A', children: [{ id: 12, deptName: '办事处B' }] }]

const findTree = (wrapper) => wrapper.findAllComponents(PickerStub)
  .find((w) => w.attributes('data-placeholder') === '选择部门（含全部子部门）')
const btnByText = (wrapper, text) => wrapper.findAll('.btn-stub').find((b) => b.text() === text)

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
    state.api.getUserList.mockResolvedValue({ data: { records: USERS } })
    state.http.get.mockResolvedValue({ data: DEPTS })
  })

  it('转交弹窗渲染出候选单选列表, 部门树筛选来自 approval 模块的范围接口', async () => {
    const wrapper = await openPage()
    // 部门树筛选: 选项来自 /common/scope/depts?module=approval(与列表同一次范围解析)
    expect(state.http.get).toHaveBeenCalledWith('/common/scope/depts', { params: { module: 'approval' } })
    const tree = findTree(wrapper)
    expect(tree).toBeTruthy()
    expect(tree.attributes('data-value')).toBe('null')

    await openTransferDialog(wrapper)
    // 候选来自人员管理接口(整页取 200 条), 停用人员被过滤
    expect(state.api.getUserList).toHaveBeenCalledWith({ current: 1, size: 200 })
    const labels = wrapper.findAll('.transfer-candidate').map((o) => o.text())
    expect(labels).toEqual(['成员甲', '成员乙'])
    expect(wrapper.text()).toContain('当前审批人：成员甲（第 2 级）')
    // 刚打开没选任何人
    expect(wrapper.find('.radio-group').attributes('data-value')).toBe('')
  })

  it('选候选人后确认转交: 以所选目标用户与当前节点调转交接口, 提示成功并刷新列表与详情', async () => {
    const wrapper = await openPage()
    await openTransferDialog(wrapper)

    // 点「成员乙」→ 单选值回填
    await wrapper.findAll('.transfer-candidate').find((o) => o.text() === '成员乙').trigger('click')
    await flushPromises()
    expect(wrapper.find('.radio-group').attributes('data-value')).toBe('22')

    await btnByText(wrapper, '确认转交').trigger('click')
    await flushPromises()
    // 接口参数 = 审批单编号 + 节点编号 + 目标用户编号
    expect(state.api.transferApprovalNode).toHaveBeenCalledTimes(1)
    expect(state.api.transferApprovalNode).toHaveBeenCalledWith(501, 7, 22)
    expect(state.message.success).toHaveBeenCalledWith('已转交')
    // 转交成功后刷新列表与详情轨迹(挂载时各一次 + 成功后各一次)
    expect(state.api.getApprovalList).toHaveBeenCalledTimes(2)
    expect(state.api.getApprovalDetail).toHaveBeenCalledTimes(2)
  })

  it('取候选人接口失败: 显示空态、确认按钮不可用, 不抛错', async () => {
    state.api.getUserList.mockRejectedValueOnce(new Error('500'))
    const wrapper = await openPage()
    await openTransferDialog(wrapper)

    expect(wrapper.find('.empty').text()).toContain('暂无可转交候选人')
    const confirm = btnByText(wrapper, '确认转交')
    expect(confirm.attributes('disabled')).toBe('')
    // 确认不可用 → 转交接口不被调
    await confirm.trigger('click')
    await flushPromises()
    expect(state.api.transferApprovalNode).not.toHaveBeenCalled()
  })
})
