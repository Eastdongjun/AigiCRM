import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises, enableAutoUnmount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import ElementPlus from 'element-plus'
import { PickerStub } from '@/test-helpers/picker-stubs'
import { goToPage, changePageSize, activePage, rangeText, rowsInTable, rowsTableStub } from '@/test-helpers/pager-page'

// 【PAGE-SKELETON-PROTABLE-CRUDDIALOG-DELTA-20261212 · 第八节，2026-12-13】提醒页的分页。
// 【先测后搬】换成 ProTable 之前先把现状钉住：底栏那一句话、翻页取数、改每页条数回到第 1 页且只取一次、筛选回到第 1 页。
// 这里的分页条挂的是真的 Element Plus（替身不会发事件，也看不出改条数以后页码是不是真的回到 1）；
// 表格、按钮照旧用替身（同 index.spec.js）。夹具里只有「分享给你」那一段有数据（共 450 条），其余五段是空的——
// 这样每取一次数，「到期」那一路的探测正好被调一次，拿它数「取了几次」。

enableAutoUnmount(afterEach)

const state = vi.hoisted(() => ({
  push: vi.fn(),
  reminderApi: { getExpiringList: vi.fn(), getReminderList: vi.fn(), processReminder: vi.fn(), ensureExpiring: vi.fn() },
  approvalApi: { submitApproval: vi.fn() },
  systemApi: { getScopeDepts: vi.fn(), getScopeUsers: vi.fn() },
  customerApi: { getSimpleUserList: vi.fn() },
  message: { success: vi.fn(), error: vi.fn(), warning: vi.fn() },
}))

vi.mock('@/api/reminder', () => ({
  getExpiringList: state.reminderApi.getExpiringList,
  getReminderList: state.reminderApi.getReminderList,
  processReminder: state.reminderApi.processReminder,
  ensureExpiring: state.reminderApi.ensureExpiring,
}))
vi.mock('@/api/approval', () => ({ submitApproval: state.approvalApi.submitApproval }))
vi.mock('@/api/system', () => ({ getScopeDepts: state.systemApi.getScopeDepts, getScopeUsers: state.systemApi.getScopeUsers }))
vi.mock('@/api/customer', () => ({ getSimpleUserList: state.customerApi.getSimpleUserList }))
// 部分 mock vue-router：保留 createRouter 真实现（utils/request 会 import 真实 router 实例），只替换 useRouter
vi.mock('vue-router', async (importOriginal) => ({ ...(await importOriginal()), useRouter: () => ({ push: state.push }) }))
// 页面直接 import 的 ElMessage 换成替身；组件留着真的（分页条要用）
vi.mock('element-plus', async (importOriginal) => ({ ...(await importOriginal()), ElMessage: state.message }))

import ReminderIndex from './index.vue'

// Element Plus 桩：同 index.spec.js，只是分页条和下拉不桩（分页条里的「每页条数」是真的下拉）
const stubs = {
  'el-input': { template: '<input />' },
  'el-tree-select': PickerStub,
  'el-button': { template: '<button><slot /></button>' },
  'el-table': rowsTableStub,
  // el-table-column 不渲染 slot：真实 el-table 通过作用域插槽传 row，替身没有 row 上下文
  'el-table-column': { template: '<div />' },
  'el-tag': { template: '<span><slot /></span>' },
}

const TOTAL = 450
/** 「分享给你」那一段按「第几页、每页几条」给这一页：编号从 (页码 - 1) × 每页条数 + 1 起 */
const rowsOf = (/** @type {{ current: number, size: number }} */ q) =>
  Array.from({ length: Math.max(0, Math.min(q.size, TOTAL - (q.current - 1) * q.size)) }, (_, i) => ({
    id: (q.current - 1) * q.size + i + 1, customerId: 9000 + (q.current - 1) * q.size + i, customerName: '客户甲', reminderType: 'share_to', ownerName: '负责人甲',
  }))

/** 挂提醒页并等首屏请求返回 */
async function openPage() {
  const wrapper = mount(ReminderIndex, { global: { plugins: [ElementPlus], stubs } })
  await flushPromises()
  return wrapper
}
/** 「到期」那一路被探测了几次 = 取了几次数 */
const loadCount = () => state.reminderApi.getExpiringList.mock.calls.length
/** 「分享给你」那一段被取过的「第几页、每页几条」 */
const shareCalls = () => state.reminderApi.getReminderList.mock.calls
  .map((/** @type {[Record<string, any>]} */ [q]) => ({ type: q.type, current: q.current, size: q.size }))
  .filter((q) => q.type === 'share_to' && q.size !== 1)
/** 这一段最后取的一次 */
const lastShareCall = () => { const calls = shareCalls(); return calls[calls.length - 1] }

describe('提醒页的分页（先测后搬：换成 ProTable 之前先把现状钉住）', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    localStorage.clear()
    vi.clearAllMocks()
    state.reminderApi.ensureExpiring.mockResolvedValue({})
    state.reminderApi.getExpiringList.mockResolvedValue({ data: { records: [], total: 0 } })
    state.reminderApi.getReminderList.mockImplementation((/** @type {{ current: number, size: number, type?: string }} */ p) =>
      (p.type === 'share_to' ? { data: { records: rowsOf(p), total: TOTAL } } : { data: { records: [], total: 0 } }))
    state.systemApi.getScopeDepts.mockResolvedValue({ data: [] })
    state.systemApi.getScopeUsers.mockResolvedValue({ data: [] })
  })

  it('刚打开：取一次；表格里 15 行；底栏写「1-15 / 共 450 条」；高亮的是第 1 页', async () => {
    const wrapper = await openPage()

    expect(loadCount(), '取数的次数').toBe(1)
    expect(shareCalls(), '这一段取的是第 1 页、每页 15 条').toEqual([{ type: 'share_to', current: 1, size: 15 }])
    expect(rowsInTable(wrapper), '表格里的行数').toBe(15)
    expect(rangeText(wrapper, '.rem-pager'), '底栏那一句话').toBe('1-15 / 共 450 条')
    expect(activePage(wrapper), '高亮的页码').toBe('1')
  })

  it('翻到第 2 页：只多取一次，这一段取的是第 2 页；底栏写「16-30 / 共 450 条」；高亮的是第 2 页', async () => {
    const wrapper = await openPage()

    await goToPage(wrapper, 2)

    expect(loadCount(), '取数的次数').toBe(2)
    expect(lastShareCall(), '这一段最后取的是第 2 页').toEqual({ type: 'share_to', current: 2, size: 15 })
    expect(rowsInTable(wrapper), '表格里的行数').toBe(15)
    expect(rangeText(wrapper, '.rem-pager'), '底栏那一句话').toBe('16-30 / 共 450 条')
    expect(activePage(wrapper), '高亮的页码').toBe('2')
  })

  it('在第 2 页上把每页条数改成 50：回到第 1 页、按 50 条取，只取一次；底栏写「1-50 / 共 450 条」', async () => {
    const wrapper = await openPage()
    await goToPage(wrapper, 2)

    await changePageSize(wrapper, 50)

    expect(loadCount(), '取数的次数').toBe(3)
    expect(lastShareCall(), '这一段最后取的是第 1 页、每页 50 条').toEqual({ type: 'share_to', current: 1, size: 50 })
    expect(rowsInTable(wrapper), '表格里的行数').toBe(50)
    expect(rangeText(wrapper, '.rem-pager'), '底栏那一句话').toBe('1-50 / 共 450 条')
    expect(activePage(wrapper), '高亮的页码').toBe('1')
  })

  it('本来就在第 1 页时改每页条数：只多取一次', async () => {
    const wrapper = await openPage()

    await changePageSize(wrapper, 30)

    expect(loadCount(), '取数的次数').toBe(2)
    expect(rowsInTable(wrapper), '表格里的行数').toBe(30)
    expect(rangeText(wrapper, '.rem-pager'), '底栏那一句话').toBe('1-30 / 共 450 条')
    expect(activePage(wrapper), '高亮的页码').toBe('1')
  })

  it('翻到后面一页再筛选：回到第 1 页、只多取一次', async () => {
    const wrapper = await openPage()
    await goToPage(wrapper, 2)

    await /** @type {any} */ (wrapper.vm).search()

    expect(loadCount(), '取数的次数').toBe(3)
    expect(lastShareCall(), '这一段最后取的是第 1 页').toEqual({ type: 'share_to', current: 1, size: 15 })
    expect(activePage(wrapper), '高亮的页码').toBe('1')
  })
})
