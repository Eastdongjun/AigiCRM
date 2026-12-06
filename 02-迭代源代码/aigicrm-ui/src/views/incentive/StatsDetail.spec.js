import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount } from '@vue/test-utils'

const back = vi.fn()
const route = {
  params: { childId: '30' },
  query: {
    parentId: '4',
    parentName: '产品试点',
    childName: '项目方案',
    score: '2',
    period: '2026全年',
  },
}

vi.mock('vue-router', async (importOriginal) => {
  const actual = /** @type {any} */ (await importOriginal())
  return { ...actual, useRoute: () => route, useRouter: () => ({ back }) }
})

vi.mock('@/api/incentive', () => ({
  getRecords: vi.fn(),
}))

vi.mock('@/utils/token', () => ({
  getDownloadToken: vi.fn(() => 'download-token'),
  getToken: vi.fn(() => 'access-token'),
  refreshDownloadToken: vi.fn(() => Promise.resolve()),
}))

vi.mock('@/utils/download', () => ({
  downloadFile: vi.fn(() => Promise.resolve()),
}))

import StatsDetail from './StatsDetail.vue'
import { getRecords } from '@/api/incentive'
import { downloadFile } from '@/utils/download'

// vi.mock 的工厂返回的是 vi.fn(): 这里按 Mock 取用, 以便设应答(类型检查基线只认声明的类型)
const getRecordsMock = /** @type {import('vitest').Mock} */ (/** @type {unknown} */ (getRecords))

// Element Plus 组件的桩：分页组件声明属性，好读它绑的页码 / 每页条数 / 总数；输入框的桩渲染一个真的 <input>
const PagerStub = {
  props: { currentPage: Number, pageSize: Number, total: Number, pageSizes: Array, layout: String },
  emits: ['update:currentPage', 'update:pageSize'],
  template: '<div class="el-pagination-stub" />',
}
const InputStub = {
  props: { modelValue: String, placeholder: String },
  emits: ['update:modelValue'],
  template: `<input class="el-input-stub" :value="modelValue" :placeholder="placeholder" @input="$emit('update:modelValue', $event.target.value)" />`,
}
const stubs = {
  'el-button': { template: '<button @click="$emit(`click`)"><slot /></button>' },
  'el-table': {
    props: ['data', 'emptyText'],
    template: `
      <div class="table">
        <div class="empty-text">{{ emptyText }}</div>
        <div v-for="row in data" :key="row.id" class="row">
          {{ row.customerName }} {{ row.userName }} {{ row.filePreName }} {{ row.remark }}
        </div>
      </div>
    `,
  },
  'el-table-column': true,
  'el-pagination': PagerStub,
  'el-input': InputStub,
}

function flushPromises() {
  return new Promise((resolve) => setTimeout(resolve, 0))
}

function rows() {
  return [
    {
      id: 1,
      categoryId: 30,
      customerName: '山西平阳重工',
      userName: '张销售',
      createdAt: '2026-09-13T11:20:38',
      score: 2,
      filePreIds: [11],
      filePreName: '安装前方案.pdf',
      remark: '已上传',
    },
    {
      id: 2,
      categoryId: 31,
      customerName: '不应展示客户',
      score: 8,
    },
  ]
}

// n 条都属于当前小类的记录；客户名补零到三位，免得“客户1”和“客户10”互相串
function many(n, extra) {
  return Array.from({ length: n }, (_, i) => {
    const no = String(i + 1).padStart(3, '0')
    return { id: i + 1, categoryId: 30, customerName: `客户${no}`, userName: `销售${(i % 5) + 1}`, createdAt: `2026-09-${String((i % 28) + 1).padStart(2, '0')}T08:00:00`, score: 1, ...(extra ? extra(i) : {}) }
  })
}

// <script setup> 组件默认不对外暴露内部绑定: 测试里按 any 读取
const vm = (wrapper) => /** @type {any} */ (wrapper.vm)
const pagerOf = (wrapper) => wrapper.findComponent(/** @type {any} */ (PagerStub))
const tableRows = (wrapper) => wrapper.findAll('.table .row')
const goToPage = async (wrapper, page) => {
  vm(pagerOf(wrapper)).$emit('update:currentPage', page)
  await flushPromises()
}
const setPageSize = async (wrapper, size) => {
  vm(pagerOf(wrapper)).$emit('update:pageSize', size)
  await flushPromises()
}
const search = async (wrapper, text) => {
  await wrapper.find('input.el-input-stub').setValue(text)
  await flushPromises()
}

describe('incentive/StatsDetail.vue', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    route.params.childId = '30'
    route.query = {
      parentId: '4',
      parentName: '产品试点',
      childName: '项目方案',
      score: '2',
      period: '2026全年',
    }
    getRecordsMock.mockResolvedValue({ data: rows() })
  })

  it('loads parent category records and renders only the selected child category details', async () => {
    const wrapper = mount(StatsDetail, { global: { stubs } })
    await flushPromises()

    // 这一行被 scripts/check-incentive-period-contract.sh 钉住(激励周期口径), 文本保持原样
    expect(getRecords).toHaveBeenCalledWith({ period: '2026全年', parentCategoryId: 4 })
    const text = wrapper.text()
    expect(text).toContain('项目方案 明细')
    expect(text).toContain('产品试点')
    expect(text).toContain('记录：1 条')
    expect(text).toContain('合计：2 分')
    expect(text).toContain('山西平阳重工')
    expect(text).toContain('安装前方案.pdf')
    expect(text).not.toContain('不应展示客户')
  })

  it('downloads slot attachments through the tokenized file endpoint', async () => {
    const wrapper = mount(StatsDetail, { global: { stubs } })
    await flushPromises()

    await vm(wrapper).download({ id: 11, name: '安装前方案.pdf' })

    expect(downloadFile).toHaveBeenCalledWith('/api/file/download/11?token=download-token', {
      name: '安装前方案.pdf',
      headers: { Authorization: 'Bearer access-token' },
    })
  })

  // ===== 分页（2026-12-06）：此前整张表一次铺开，生产上记录最多的小类是 272 行 =====

  it('记录很多时分页：默认每页 20 条，分页条写总数；翻到最后一页只剩余数', async () => {
    getRecordsMock.mockResolvedValue({ data: many(45) })
    const wrapper = mount(StatsDetail, { global: { stubs } })
    await flushPromises()

    expect(tableRows(wrapper)).toHaveLength(20)
    expect(tableRows(wrapper)[0].text()).toContain('客户001')
    expect(tableRows(wrapper)[19].text()).toContain('客户020')
    const pager = pagerOf(wrapper)
    expect(pager.props('total')).toBe(45)
    expect(pager.props('pageSize')).toBe(20)
    expect(pager.props('pageSizes')).toEqual([10, 20, 30, 50, 100])
    expect(pager.props('layout')).toBe('total, sizes, prev, pager, next, jumper')

    await goToPage(wrapper, 3)
    expect(tableRows(wrapper)).toHaveLength(5)
    expect(tableRows(wrapper)[0].text()).toContain('客户041')
  })

  it('切每页条数回到第 1 页；切到 100 条/页时 45 条一页放完，分页条仍在（还能切回来）', async () => {
    getRecordsMock.mockResolvedValue({ data: many(45) })
    const wrapper = mount(StatsDetail, { global: { stubs } })
    await flushPromises()
    await goToPage(wrapper, 2)

    await setPageSize(wrapper, 100)

    expect(tableRows(wrapper)).toHaveLength(45)
    expect(pagerOf(wrapper).props('currentPage')).toBe(1)
    expect(pagerOf(wrapper).exists()).toBe(true)
  })

  it('头部的记录数与合计按这个小类的全量算，不随翻页和筛选变化', async () => {
    getRecordsMock.mockResolvedValue({ data: many(45, (i) => ({ score: i < 5 ? 2 : 1 })) })
    const wrapper = mount(StatsDetail, { global: { stubs } })
    await flushPromises()
    expect(wrapper.text()).toContain('记录：45 条')
    expect(wrapper.text()).toContain('合计：50 分')

    await goToPage(wrapper, 3)
    expect(wrapper.text()).toContain('记录：45 条')
    expect(wrapper.text()).toContain('合计：50 分')

    await search(wrapper, '客户04')
    expect(tableRows(wrapper)).toHaveLength(6)
    expect(pagerOf(wrapper).props('total')).toBe(6)
    expect(wrapper.text()).toContain('记录：45 条')
    expect(wrapper.text()).toContain('合计：50 分')
  })

  it('关键词筛选：匹配客户 / 上传人 / 备注，去首尾空格、不区分大小写；结果数写进分页条', async () => {
    getRecordsMock.mockResolvedValue({ data: many(30, (i) => (i < 2 ? { remark: '已上传ABC方案' } : {})).map((row, i) => (i % 10 === 0 ? { ...row, userName: '张销售' } : row)) })
    const wrapper = mount(StatsDetail, { global: { stubs } })
    await flushPromises()
    const input = wrapper.find('input.el-input-stub')
    expect(input.attributes('placeholder')).toBe('搜索客户 / 上传人 / 备注')

    await search(wrapper, ' 张销售 ')
    expect(tableRows(wrapper)).toHaveLength(3)
    expect(pagerOf(wrapper).props('total')).toBe(3)

    await search(wrapper, 'abc')
    expect(tableRows(wrapper)).toHaveLength(2)

    await search(wrapper, '客户007')
    expect(tableRows(wrapper)).toHaveLength(1)
    expect(tableRows(wrapper)[0].text()).toContain('客户007')

    // 没有命中：换一句空状态文案，分页条不显示
    await search(wrapper, '不存在的词')
    expect(tableRows(wrapper)).toHaveLength(0)
    expect(wrapper.find('.table .empty-text').text()).toBe('没有匹配的记录')
    expect(pagerOf(wrapper).exists()).toBe(false)

    await search(wrapper, '')
    expect(tableRows(wrapper)).toHaveLength(20)
    expect(wrapper.find('.table .empty-text').text()).toBe('该细分暂无激励记录')
  })

  it('在第 3 页改关键词、或重新取数，都回到第 1 页', async () => {
    getRecordsMock.mockResolvedValue({ data: many(45) })
    const wrapper = mount(StatsDetail, { global: { stubs } })
    await flushPromises()
    await goToPage(wrapper, 3)
    expect(tableRows(wrapper)).toHaveLength(5)

    await search(wrapper, '客户04')
    expect(pagerOf(wrapper).props('currentPage')).toBe(1)
    expect(tableRows(wrapper)[0].text()).toContain('客户040')

    await search(wrapper, '')
    await goToPage(wrapper, 2)
    expect(tableRows(wrapper)[0].text()).toContain('客户021')

    getRecordsMock.mockResolvedValue({ data: many(10) })
    await vm(wrapper).load()
    await flushPromises()
    expect(pagerOf(wrapper).props('currentPage')).toBe(1)
    expect(tableRows(wrapper)).toHaveLength(10)
  })

  it('记录不超过一页时：没有翻页需求，但分页条照常显示（能切每页条数）；空结果不显示分页条', async () => {
    getRecordsMock.mockResolvedValue({ data: many(8) })
    let wrapper = mount(StatsDetail, { global: { stubs } })
    await flushPromises()
    expect(tableRows(wrapper)).toHaveLength(8)
    expect(pagerOf(wrapper).props('total')).toBe(8)

    getRecordsMock.mockResolvedValue({ data: [] })
    wrapper = mount(StatsDetail, { global: { stubs } })
    await flushPromises()
    expect(tableRows(wrapper)).toHaveLength(0)
    expect(pagerOf(wrapper).exists()).toBe(false)
  })
})
