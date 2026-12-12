// 客户排行页补分页（CUSTOMER-RANKING-PAGINATION-DELTA-20261212）：三个页签共用一个分页条，排名是跨页连续的绝对榜次。
// 挂真实的 Element Plus（同组的指标页用例也是这样）：排名列取的是 $index，共用的列替身不给这个值，替身看不出排名对不对。
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { readFileSync } from 'node:fs'
import { nextTick } from 'vue'
import { resolve } from 'node:path'
import { flushPromises, mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import { getCustomerRankings } from '@/api/statistics'
import { useLiveRefresh } from '@/composables/useLiveRefresh'
import { PAGE_SIZES, PAGINATION_LAYOUT } from '@/utils/pagination'
import { pick, pickerStubs } from '@/test-helpers/picker-stubs'
import { countInSource } from '@/test-helpers/source-scan'
import CustomerRankingPage from './customer.vue'

vi.mock('@/api/statistics', () => ({ getCustomerRankings: vi.fn() }))
vi.mock('@/api/system', () => ({ getDictData: vi.fn().mockResolvedValue({ data: [] }) }))
// 30 秒轮询和窗口聚焦重拉：用例里不留定时器，只记下页面交过来的那个重拉函数（有一条用例要调它）
vi.mock('@/composables/useLiveRefresh', () => ({ useLiveRefresh: vi.fn() }))

// jsdom 没有 matchMedia，分页条内部会用到
if (!window.matchMedia) {
  window.matchMedia = /** @type {any} */ (() => ({ matches: false, addEventListener: () => {}, removeEventListener: () => {} }))
}

const TABS = { incentive: '四项服务客户排行', relationship: '客情商务关系深度排行', indicator: '核心客户六项指标排行' }
const SMALL_PERIOD = '2024全年'
const customerAt = (no) => ({ customerId: no, customerName: `客户${String(no).padStart(3, '0')}`, ownerName: '销售', industry: '煤矿' })
const rows = (count, rowOf) => Array.from({ length: count }, (_, i) => rowOf(i + 1))
const incentiveRow = (no) => ({ ...customerAt(no), totalScore: 100, recordCount: 3, byParent: {} })
const relationshipRow = (no) => ({ ...customerAt(no), relationshipScore: 10 })
/** 指标行的核心类型按原榜次给：前 40 个真核心、接着 50 个争核心、其余不算核心 */
const indicatorRow = (no) => ({
  ...customerAt(no),
  coreType: coreTypeOf(no - 1),
  invoiceTotal: 120,
  paymentTotal: 130,
  relationshipScore: 10,
  indicator02: 1,
  indicator03: 2,
  indicator04: 3,
  indicator05: 5,
  totalScore: 20,
})

function coreTypeOf(index) {
  if (index < 40) return 'core'
  if (index < 90) return 'quasi'
  return 'none'
}

const rankingOf = (incentive, relationship, indicator) => ({
  incentiveRanking: rows(incentive, incentiveRow),
  relationshipRanking: rows(relationship, relationshipRow),
  indicatorRanking: rows(indicator, indicatorRow),
  incentiveParents: [],
  coreMinorWan: 50,
  coreMajorWan: 100,
})
/** 「全部」周期下的榜单：三个页签的行数故意不一样（两页多 / 刚过一页 / 很多页） */
const fullRanking = () => rankingOf(45, 25, 125)
/** 三个页签都不够一页的榜单 */
const smallRanking = () => rankingOf(12, 0, 15)

const mounted = []
const mountPage = () => {
  const wrapper = mount(CustomerRankingPage, {
    attachTo: document.body,
    global: { plugins: [ElementPlus], stubs: { ...pickerStubs } },
  })
  mounted.push(wrapper)
  return wrapper
}

beforeEach(() => {
  vi.mocked(getCustomerRankings).mockImplementation(({ period }) =>
    Promise.resolve(/** @type {any} */ ({ data: period === SMALL_PERIOD ? smallRanking() : fullRanking() })))
})
afterEach(() => {
  mounted.splice(0).forEach((wrapper) => wrapper.unmount())
  vi.clearAllMocks()
})

const settle = async () => { await flushPromises(); await nextTick(); await flushPromises() }
const serial = (from, to) => Array.from({ length: to - from + 1 }, (_, i) => from + i)
const pagerOf = (wrapper) => wrapper.findComponent({ name: 'ElPagination' })
const rowCells = (wrapper) => wrapper.findAll('.el-table__row').map((row) => row.findAll('td'))
const ranks = (wrapper) => rowCells(wrapper).map((cells) => Number(cells[0].text()))
const names = (wrapper) => rowCells(wrapper).map((cells) => cells[1].text())
const nameList = (from, to) => serial(from, to).map((no) => customerAt(no).customerName)
const statNumbers = (wrapper) => wrapper.findAll('.stat-card .sc-num').map((card) => card.text())
const gotoPage = async (wrapper, page) => { pagerOf(wrapper).vm.$emit('update:current-page', page); await settle() }
const changeSize = async (wrapper, size) => { pagerOf(wrapper).vm.$emit('size-change', size); await settle() }
const clickTab = async (wrapper, text) => {
  await wrapper.findAll('.tab-item').find((tab) => tab.text() === text).trigger('click')
  await settle()
}
/** 真实的下拉是先更新 v-model、再发 change；页面的周期下拉靠 change 重拉数据 */
const choosePeriod = async (wrapper, value) => {
  const select = wrapper.findComponent('.period-select')
  pick(select, value)
  select.vm.$emit('change', value)
  await settle()
}
const chooseCoreFilter = async (wrapper, value) => { pick(wrapper.findComponent('.core-filter'), value); await settle() }
/** 页面交给 useLiveRefresh 的那个静默重拉函数（30 秒轮询、窗口聚焦走的就是它） */
const silentRefresh = () => vi.mocked(useLiveRefresh).mock.calls[0][0]

describe('客户排行页的分页', () => {
  it('默认只显示前 20 行、排名 1–20；分页条的总数是当前页签的行数', async () => {
    const wrapper = mountPage()
    await settle()
    expect(names(wrapper)).toEqual(nameList(1, 20))
    expect(ranks(wrapper)).toEqual(serial(1, 20))
    expect(pagerOf(wrapper).props()).toMatchObject({ total: 45, currentPage: 1, pageSize: 20, pageSizes: PAGE_SIZES, layout: PAGINATION_LAYOUT })
  })

  it('翻到第 2 页：显示第 21–40 行，排名从 21 开始（跨页连续的绝对榜次，不是页内序号）', async () => {
    const wrapper = mountPage()
    await settle()
    await gotoPage(wrapper, 2)
    expect(names(wrapper)).toEqual(nameList(21, 40))
    expect(ranks(wrapper)).toEqual(serial(21, 40))
    expect(pagerOf(wrapper).props('currentPage')).toBe(2)
  })

  it('切到别的页签：总数跟着当前页签走；六项指标、客情两个页签翻页后排名同样接着编', async () => {
    const wrapper = mountPage()
    await settle()
    await clickTab(wrapper, TABS.indicator)
    expect(pagerOf(wrapper).props('total')).toBe(125)
    await gotoPage(wrapper, 4)
    expect(names(wrapper)).toEqual(nameList(61, 80))
    expect(ranks(wrapper)).toEqual(serial(61, 80))
    await clickTab(wrapper, TABS.relationship)
    expect(pagerOf(wrapper).props('total')).toBe(25)
    await gotoPage(wrapper, 2)
    expect(names(wrapper)).toEqual(nameList(21, 25))
    expect(ranks(wrapper)).toEqual(serial(21, 25))
  })

  it('统计卡片上的数字是整份榜单的计数：翻页、改每页条数都不变', async () => {
    const wrapper = mountPage()
    await settle()
    await gotoPage(wrapper, 3)
    expect(statNumbers(wrapper)).toEqual(['45', '25', '125', '40', '50'])
    await changeSize(wrapper, 10)
    await gotoPage(wrapper, 5)
    expect(names(wrapper)).toEqual(nameList(41, 45))
    expect(statNumbers(wrapper)).toEqual(['45', '25', '125', '40', '50'])
  })

  it('切页签回到第 1 页', async () => {
    const wrapper = mountPage()
    await settle()
    await gotoPage(wrapper, 2)
    await clickTab(wrapper, TABS.indicator)
    expect(ranks(wrapper)).toEqual(serial(1, 20))
    await gotoPage(wrapper, 2)
    await clickTab(wrapper, TABS.incentive)
    expect(ranks(wrapper)).toEqual(serial(1, 20))
    expect(pagerOf(wrapper).props('currentPage')).toBe(1)
  })

  it('切周期回到第 1 页，并且按新周期重新拉数据', async () => {
    const wrapper = mountPage()
    await settle()
    await gotoPage(wrapper, 2)
    const period = '2025全年'
    await choosePeriod(wrapper, period)
    expect(getCustomerRankings).toHaveBeenLastCalledWith({ period })
    expect(names(wrapper)).toEqual(nameList(1, 20))
    expect(pagerOf(wrapper).props('currentPage')).toBe(1)
  })

  it('静默重拉（30 秒轮询、窗口聚焦）不回第 1 页：停在第 2 页重拉后还是第 21–40 行', async () => {
    const wrapper = mountPage()
    await settle()
    await gotoPage(wrapper, 2)
    await silentRefresh()()
    await settle()
    expect(getCustomerRankings).toHaveBeenCalledTimes(2)
    expect(names(wrapper)).toEqual(nameList(21, 40))
    expect(pagerOf(wrapper).props('currentPage')).toBe(2)
  })

  it('切核心类型回到第 1 页，总数是筛出来的行数；筛选后的排名仍在筛出来的名单里从 1 编号（现状，等定）', async () => {
    const wrapper = mountPage()
    await settle()
    await clickTab(wrapper, TABS.indicator)
    await gotoPage(wrapper, 3)
    await chooseCoreFilter(wrapper, 'core')
    expect(pagerOf(wrapper).props()).toMatchObject({ total: 40, currentPage: 1 })
    expect(ranks(wrapper)).toEqual(serial(1, 20))
    await gotoPage(wrapper, 2)
    await chooseCoreFilter(wrapper, 'quasi')
    expect(pagerOf(wrapper).props()).toMatchObject({ total: 50, currentPage: 1 })
    expect(names(wrapper)).toEqual(nameList(41, 60))
  })

  it('改每页条数回到第 1 页，之后按新的条数切', async () => {
    const wrapper = mountPage()
    await settle()
    await gotoPage(wrapper, 2)
    await changeSize(wrapper, 30)
    expect(pagerOf(wrapper).props()).toMatchObject({ currentPage: 1, pageSize: 30 })
    expect(names(wrapper)).toEqual(nameList(1, 30))
    expect(ranks(wrapper)).toEqual(serial(1, 30))
    await gotoPage(wrapper, 2)
    expect(names(wrapper)).toEqual(nameList(31, 45))
    expect(ranks(wrapper)).toEqual(serial(31, 45))
  })

  it('当前页签不超过一页时不显示分页条', async () => {
    const wrapper = mountPage()
    await settle()
    await choosePeriod(wrapper, SMALL_PERIOD)
    expect(names(wrapper)).toEqual(nameList(1, 12))
    expect(pagerOf(wrapper).exists()).toBe(false)
    await choosePeriod(wrapper, '')
    expect(pagerOf(wrapper).props('total')).toBe(45)
  })

  it('每页条数改到一页放得下：分页条收起，整份都在这一页里', async () => {
    const wrapper = mountPage()
    await settle()
    await clickTab(wrapper, TABS.relationship)
    await changeSize(wrapper, 50)
    expect(pagerOf(wrapper).exists()).toBe(false)
    expect(names(wrapper)).toEqual(nameList(1, 25))
    expect(ranks(wrapper)).toEqual(serial(1, 25))
  })
})

describe('客户排行页的分页用的是公共轮子（源码钉）', () => {
  const FROM_WHEEL = { name: '引用公共分页', re: /from '@\/utils\/pagination'/ }
  const HAND_SLICE = { name: '手写切片', re: /\.slice\(/ }

  it('这一页从 @/utils/pagination 引分页，没有自己手写切片', () => {
    const source = readFileSync(resolve(process.cwd(), 'src/views/ranking/customer.vue'), 'utf8')
    expect(countInSource(source, FROM_WHEEL)).toBe(1)
    expect(countInSource(source, HAND_SLICE)).toBe(0)
  })

  it('这枚钉认得出手写切片，也不会把别的写法当成手写切片', () => {
    expect(countInSource('const paged = computed(() => rows.value.slice(start, end))', HAND_SLICE)).toBe(1)
    expect(countInSource("import { paginate } from '@/utils/pagination'", HAND_SLICE)).toBe(0)
    expect(countInSource("import { paginate } from '@/utils/pagination'", FROM_WHEEL)).toBe(1)
  })
})
