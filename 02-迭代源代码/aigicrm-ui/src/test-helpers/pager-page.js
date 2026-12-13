// 给「页面的分页怎么接线」这类页面级用例共用的小工具（【PAGE-SKELETON-PROTABLE-CRUDDIALOG-DELTA-20261212 · 第八节，2026-12-13】）。
// 分页条挂的是真的 Element Plus：替身不会发事件，也看不出改条数以后页码是不是真的回到 1。用法见 views/approval/pager.spec.js。
// 页面直接 import 的 ElMessage / ElMessageBox 要换成替身，组件留着——
//   vi.mock('element-plus', async (importOriginal) => ({ ...(await importOriginal()), ElMessage: …, ElMessageBox: … }))
import { describe, it, expect } from 'vitest'
import { flushPromises } from '@vue/test-utils'
import { h } from 'vue'

/** 点分页条上的某一页（和用户点一下是一回事）。页码那一格里只有数字 */
export async function goToPage(wrapper, page) {
  const li = wrapper.findAll('.el-pager li').find((el) => el.text() === String(page))
  if (!li) throw new Error(`分页条上没有第 ${page} 页`)
  await li.trigger('click')
  await flushPromises()
}

/** 把「每页条数」改成 size。下拉的浮层在 jsdom 里点不开，对着分页条里那个下拉发 change，和用户选一下是一回事（分页条听的就是它） */
export async function changePageSize(wrapper, size) {
  const pager = wrapper.find('.el-pagination')
  if (!pager.exists()) throw new Error('页面上没有分页条')
  pager.findComponent({ name: 'ElSelect' }).vm.$emit('change', size)
  await flushPromises()
}

/** 分页条上高亮的那一页 */
export function activePage(wrapper) {
  return wrapper.find('.el-pager li.is-active').text()
}

/** 底栏里排在分页条前面的那一句话（「a-b条 / 共N条」）。wrap 是底栏的选择器 */
export function rangeText(wrapper, wrap) {
  const el = /** @type {HTMLElement} */ (wrapper.find(wrap).element)
  return (el.firstElementChild?.textContent ?? '').replace(/\s+/g, ' ').trim()
}

/** 表格替身收到的行数（页面把接口给的这一页交给表格） */
export function rowsInTable(wrapper) {
  return Number(wrapper.find('.table-stub').attributes('data-rows'))
}

/** 表格的替身：只记下收到的行数，以及页面写在它上面的高度、类名（列不画）。
 *  类名要并在一起写：把 attrs 直接展开在后面的话，页面写在表格上的类名会把替身自己的 table-stub 盖掉，用例就找不到它了 */
export const rowsTableStub = {
  props: { data: { type: Array, default: () => [] } },
  inheritAttrs: false,
  setup(/** @type {any} */ props, /** @type {any} */ ctx) {
    // 「class」在 attrs 里就叫这个名字：先把它拿出来，剩下的（height、页面给的别的属性）原样放到替身上
    const { class: pageClass, ...rest } = ctx.attrs
    return () => h('div', { class: ['table-stub', pageClass], 'data-rows': String(props.data.length), ...rest }, [])
  },
}

/**
 * 「列表页的分页」的五条判法：刚打开、翻到第 2 页、第 2 页上改每页条数、本来就在第 1 页时改条数、翻到后面一页再筛选。
 * 审批页、公海池页这几件事的做法一样，只有「怎么打开页面、怎么读取了几次数、底栏那句话、筛选怎么触发」不同——所以判法写在这里一次，
 * 两页各把自己的那几样登记进来。（两页各写一遍的话，Sonar 会把这 25 行算成重复行。）
 * 提醒页的列表是六段拼起来的，取数的记法不一样，它的用例自己写。用例标题写在这里：变异自证按标题点名时，到这个文件里找。
 * @param {{
 *   name: string, pager: string, filterTitle: string,
 *   open: () => Promise<any>, calls: () => unknown, reset: () => void,
 *   filter: (wrapper: any) => any, range: (from: number, to: number) => string,
 * }} page
 *   pager = 底栏的选择器；calls = 到现在为止取过的「第几页、每页几条」；reset = 把记录清到这一步之前；filter = 触发一次筛选
 */
export function describePaging(page) {
  const pageOf = (/** @type {number} */ current, /** @type {number} */ size) => ({ current, size })
  describe(`${page.name}的分页（先测后搬：换成 ProTable 之前先把现状钉住）`, () => {
    it(`刚打开：取第 1 页、每页 15 条；表格里 15 行；底栏写「${page.range(1, 15)}」；高亮的是第 1 页`, async () => {
      const wrapper = await page.open()
      expect(page.calls(), '取数').toEqual([pageOf(1, 15)])
      expect(rowsInTable(wrapper), '表格里的行数').toBe(15)
      expect(rangeText(wrapper, page.pager), '底栏那一句话').toBe(page.range(1, 15))
      expect(activePage(wrapper), '高亮的页码').toBe('1')
    })

    it(`翻到第 2 页：按第 2 页取数、每页条数不变，只取一次；底栏写「${page.range(16, 30)}」；高亮的是第 2 页`, async () => {
      const wrapper = await page.open()
      await goToPage(wrapper, 2)
      expect(page.calls(), '取数').toEqual([pageOf(1, 15), pageOf(2, 15)])
      expect(rowsInTable(wrapper), '表格里的行数').toBe(15)
      expect(rangeText(wrapper, page.pager), '底栏那一句话').toBe(page.range(16, 30))
      expect(activePage(wrapper), '高亮的页码').toBe('2')
    })

    it(`在第 2 页上把每页条数改成 50：回到第 1 页、按 50 条取数，只取一次；底栏写「${page.range(1, 50)}」`, async () => {
      const wrapper = await page.open()
      await goToPage(wrapper, 2)
      page.reset()
      await changePageSize(wrapper, 50)
      expect(page.calls(), '只取一次、取的是第 1 页 50 条').toEqual([pageOf(1, 50)])
      expect(rowsInTable(wrapper), '表格里的行数').toBe(50)
      expect(rangeText(wrapper, page.pager), '底栏那一句话').toBe(page.range(1, 50))
      expect(activePage(wrapper), '高亮的页码').toBe('1')
    })

    it('本来就在第 1 页时改每页条数：只按新的条数取一次', async () => {
      const wrapper = await page.open()
      page.reset()
      await changePageSize(wrapper, 30)
      expect(page.calls(), '只取一次').toEqual([pageOf(1, 30)])
      expect(rowsInTable(wrapper), '表格里的行数').toBe(30)
      expect(activePage(wrapper), '高亮的页码').toBe('1')
    })

    it(`翻到后面一页再筛选（${page.filterTitle}）：回到第 1 页再取数——换之前就是连取两次，照实钉住`, async () => {
      const wrapper = await page.open()
      await goToPage(wrapper, 2)
      page.reset()
      await page.filter(wrapper)
      // 换之前就是这样，换前换后要一样：筛选那一下页面自己取一次；页码从 2 变回 1，分页条报一次「变了」，又取一次。
      // 两次取的是同一页，页面显示是对的，只是多一个请求。要收成一次是另一件事（这次只搬不改）
      expect(page.calls(), '两次都是第 1 页、每页 15 条').toEqual([pageOf(1, 15), pageOf(1, 15)])
      expect(activePage(wrapper), '高亮的页码').toBe('1')
    })
  })
}
