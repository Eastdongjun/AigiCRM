import { beforeEach, afterEach, vi } from 'vitest'
import { mount, flushPromises, enableAutoUnmount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import { PickerStub } from '@/test-helpers/picker-stubs'
import { rowsTableStub, describePaging } from '@/test-helpers/pager-page'

// 【PAGE-SKELETON-PROTABLE-CRUDDIALOG-DELTA-20261212 · 第八节，2026-12-13】审批页的分页。
// 【先测后搬】换成 ProTable 之前先把现状钉住：底栏那一句话、翻页取数、改每页条数回到第 1 页且只取一次、筛选回到第 1 页。
// 这里的分页条挂的是真的 Element Plus（替身不会发事件，也看不出改条数以后页码是不是真的回到 1）；
// 表格、页签、抽屉照旧用替身（同 index.spec.js）。夹具里的编号和客户名都是编的。
// 五条判法是和公海池页共用的一份（test-helpers/pager-page.js 的 describePaging），这一页只登记自己不同的那几样。

enableAutoUnmount(afterEach)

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
  },
  http: { get: vi.fn() },
  message: { success: vi.fn(), error: vi.fn(), warning: vi.fn() },
  box: { prompt: vi.fn(), confirm: vi.fn() },
}))

vi.mock('@/store/user', () => ({ useUserStore: () => state.store }))
vi.mock('vue-router', () => ({ useRouter: () => ({ push: state.push }) }))
// 页面直接 import 的 ElMessage / ElMessageBox 换成替身；组件留着真的（分页条要用）
vi.mock('element-plus', async (importOriginal) => ({ ...(await importOriginal()), ElMessage: state.message, ElMessageBox: state.box }))
vi.mock('@/api/approval', () => ({
  getApprovalList: state.api.getApprovalList,
  getApprovalDetail: state.api.getApprovalDetail,
  approve: state.api.approve,
  reject: state.api.reject,
  getApprovalStatistics: state.api.getApprovalStatistics,
  transferApprovalNode: state.api.transferApprovalNode,
}))
vi.mock('@/utils/request', () => ({ default: { get: state.http.get } }))

import ApprovalIndex from './index.vue'

// Element Plus 桩：同 index.spec.js，只是分页条和下拉不桩（分页条里的「每页条数」是真的下拉）
const SLOT = { template: '<div class="el-stub"><slot name="header" /><slot /><slot name="footer" /></div>' }
const stubs = {
  PersonPicker: PickerStub,
  'el-tree-select': PickerStub,
  'el-tabs': SLOT, 'el-tab-pane': SLOT, 'el-input': { template: '<input />' },
  'el-table': rowsTableStub, 'el-table-column': { template: '<div />' },
  'el-tag': { template: '<span><slot /></span>' },
  'el-drawer': SLOT, 'el-skeleton': { props: ['loading', 'rows', 'animated'], template: '<div><slot /></div>' },
  'el-descriptions': SLOT, 'el-descriptions-item': { props: ['label'], template: '<div class="desc-item">{{ label }}<slot /></div>' },
  'el-timeline': SLOT, 'el-timeline-item': { props: ['timestamp', 'type'], template: '<div class="node"><slot /></div>' },
  'el-button': { props: ['disabled', 'loading', 'type', 'size', 'link', 'circle', 'plain'], template: '<button class="btn-stub" :disabled="disabled"><slot /></button>' },
  'el-icon': { template: '<i><slot /></i>' }, 'el-dialog': SLOT,
  'el-form': SLOT, 'el-form-item': SLOT, 'el-input-number': { template: '<div />' },
  CircleCheck: { template: '<i />' }, Check: { template: '<i />' }, Close: { template: '<i />' },
}

const TOTAL = 362
/** 接口按「第几页、每页几条」给这一页：编号从 (页码 - 1) × 每页条数 + 1 起，最后一页给剩下的 */
const rowsOf = (/** @type {{ current: number, size: number }} */ q) =>
  Array.from({ length: Math.max(0, Math.min(q.size, TOTAL - (q.current - 1) * q.size)) }, (_, i) => ({ id: (q.current - 1) * q.size + i + 1 }))

/** 挂审批页并等首屏请求返回 */
async function openPage() {
  const wrapper = mount(ApprovalIndex, { global: { plugins: [ElementPlus], stubs, directives: { loading: {} } } })
  await flushPromises()
  return wrapper
}
/** 列表接口被调时带的「第几页、每页几条」 */
const listCalls = () => state.api.getApprovalList.mock.calls.map((/** @type {[Record<string, any>]} */ [q]) => ({ current: q.current, size: q.size }))

beforeEach(() => {
  vi.clearAllMocks()
  state.store.hasPermission.mockReturnValue(false)
  state.store.isAdmin.mockReturnValue(false)
  state.api.getApprovalList.mockImplementation(async (/** @type {{ current: number, size: number }} */ q) => ({ data: { records: rowsOf(q), total: TOTAL } }))
  state.api.getApprovalStatistics.mockResolvedValue({ data: {} })
  state.http.get.mockResolvedValue({ data: [] })
})

describePaging({
  name: '审批页',
  pager: '.list-pager',
  filterTitle: '点查询、换页签走的是同一个 search',
  open: openPage,
  calls: listCalls,
  reset: () => { state.api.getApprovalList.mockClear() },
  filter: (/** @type {any} */ wrapper) => wrapper.vm.search(),
  range: (from, to) => `${from}-${to}条 / 共${TOTAL}条`,
})
