import { beforeEach, afterEach, vi } from 'vitest'
import { mount, flushPromises, enableAutoUnmount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import { state, pageStubs } from '@/test-helpers/sea-page'
import SeaIndex from './index.vue'
import { rowsTableStub, describePaging } from '@/test-helpers/pager-page'

// 【PAGE-SKELETON-PROTABLE-CRUDDIALOG-DELTA-20261212 · 第八节，2026-12-13】公海池页的分页。
// 【先测后搬】换成 ProTable 之前先把现状钉住：底栏那一句话、翻页取数、改每页条数回到第 1 页且只取一次、筛选回到第 1 页。
// 这里的分页条挂的是真的 Element Plus（替身不会发事件，也看不出改条数以后页码是不是真的回到 1）；
// 表格、按钮、弹窗照旧用替身（同 index.spec.js）。夹具里的池名、人名都是编的。
// 假接口和替身是和 index.spec.js 共用的一份（test-helpers/sea-page.js，要写在 import 页面的前面）；五条判法是和审批页共用的一份。

enableAutoUnmount(afterEach)

// Element Plus 桩：同 index.spec.js，只是分页条和下拉不桩（分页条里的「每页条数」是真的下拉）；表格的替身要记下收到的行数
const stubs = { ...pageStubs, 'el-table': rowsTableStub, 'el-table-column': { template: '<div />' } }

const TOTAL = 81
/** 接口按「第几页、每页几条」给这一页：编号从 (页码 - 1) × 每页条数 + 1 起 */
const rowsOf = (/** @type {{ current: number, size: number }} */ q) =>
  Array.from({ length: Math.max(0, Math.min(q.size, TOTAL - (q.current - 1) * q.size)) }, (_, i) => ({ id: (q.current - 1) * q.size + i + 1 }))

/** 挂公海池页并等首屏请求返回 */
async function openPage() {
  const wrapper = mount(SeaIndex, { global: { plugins: [ElementPlus], stubs, directives: { loading: {} } } })
  await flushPromises()
  return wrapper
}
/** 列表接口被调时带的「第几页、每页几条」 */
const listCalls = () => state.api.getSeaList.mock.calls.map((/** @type {[Record<string, any>]} */ [q]) => ({ current: q.current, size: q.size }))

beforeEach(() => {
  vi.clearAllMocks()
  state.store.hasPermission.mockReturnValue(false)
  state.api.getSeaList.mockImplementation(async (/** @type {{ current: number, size: number }} */ q) => ({ data: { records: rowsOf(q), total: TOTAL } }))
  state.api.getSeaStatistics.mockResolvedValue({ data: {} })
  state.api.getVisibleSeaConfigs.mockResolvedValue({ data: [] })
  state.systemApi.getScopeDepts.mockResolvedValue({ data: [] })
  state.systemApi.getDictData.mockResolvedValue({ data: [] })
})

describePaging({
  name: '公海池页',
  pager: '.sea-pager',
  filterTitle: '点状态页签',
  open: openPage,
  calls: listCalls,
  reset: () => { state.api.getSeaList.mockClear() },
  filter: (/** @type {any} */ wrapper) => wrapper.vm.setStatus('available'),
  range: (from, to) => `${from}-${to} / 共 ${TOTAL} 条`,
})
