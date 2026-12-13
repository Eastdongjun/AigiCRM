import { describe, it, expect, vi, afterEach } from 'vitest'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { h, nextTick, ref, shallowReactive } from 'vue'
import { enableAutoUnmount, mount } from '@vue/test-utils'
import ElementPlus, { ElTableColumn } from 'element-plus'
import ProTable from './ProTable.vue'
import { PAGE_SIZES, PAGINATION_LAYOUT } from '@/utils/pagination'

// 【PAGE-SKELETON-PROTABLE-CRUDDIALOG-DELTA-20261212 · 批 0，2026-12-12】表格 + 分页条的用例。
// 页面换用它的时候页面用例一行不改（那里的 el-table / el-pagination 替身照样接得到）；这里只管组件自己的约定：
// 表格的属性原样交给 el-table、列照旧写在里面；分页条的属性交给 el-pagination、翻页和改条数照常通到页面；改每页条数回第 1 页；
// 前端切片时切好交给表格；分页条外面那层底栏照页面原来的样子。组件在真实浏览器里的样子是在仓外的样例页上对着旧写法比过的，经过见运行记录。

enableAutoUnmount(afterEach)

/** 里面的表格的替身：记下收到的属性和插槽，暴露一个方法给「页面经 ref 调表格」的用例用 */
const TableStub = {
  name: 'TableStub',
  inheritAttrs: false,
  props: { data: { type: Array, default: () => [] } },
  setup(/** @type {any} */ props, /** @type {any} */ ctx) {
    ctx.expose({ rowsInTable: () => props.data.length })
    // 类名要并在一起：attrs 直接展开在后面的话，页面（或撑满）写在表格上的类名会把替身自己的 table-stub 盖掉
    const { class: pageClass, ...rest } = ctx.attrs
    return () => h('div', { class: ['table-stub', pageClass], ...rest }, [
      h('span', { class: 'rows' }, String(props.data.length)),
      ctx.slots.empty ? ctx.slots.empty({ reason: '无数据' }) : null,
      ctx.slots.default?.(),
    ])
  },
}

/** 里面的分页条的替身：记下收到的属性。模拟用户翻页 / 改条数时对着它 $emit（顺序照 Element Plus 的来） */
const PagerStub = {
  name: 'PagerStub',
  inheritAttrs: false,
  props: {
    currentPage: { type: Number, default: undefined },
    pageSize: { type: Number, default: undefined },
    total: { type: Number, default: undefined },
    layout: { type: String, default: undefined },
    pageSizes: { type: Array, default: undefined },
    pagerCount: { type: Number, default: undefined },
    size: { type: String, default: undefined },
    background: { type: Boolean, default: undefined },
  },
  emits: ['update:current-page', 'update:page-size', 'current-change', 'size-change', 'change'],
  setup(/** @type {any} */ _props, /** @type {any} */ ctx) {
    return () => h('div', { class: 'pager-stub', ...ctx.attrs })
  },
}

/** 一列的替身：什么都不画，只是让「列写在里面」有东西可数 */
const ColumnStub = { props: ['label'], setup: (/** @type {any} */ p) => () => h('i', { class: 'column-stub' }, p.label) }

/** 组件里的 v-loading：这里不画转圈，占个位，免得 Vue 提示找不到指令 */
const loadingPlaceholder = {}

const globals = (/** @type {Record<string, any>} */ extra = {}) => ({
  stubs: { 'el-table': TableStub, 'el-table-column': ColumnStub, 'el-pagination': PagerStub },
  directives: { loading: loadingPlaceholder },
  ...extra,
})

const tableOf = (/** @type {any} */ wrapper) => /** @type {any} */ (wrapper.findComponent(TableStub))
const pagerOf = (/** @type {any} */ wrapper) => /** @type {any} */ (wrapper.findComponent(PagerStub))

/** 页面容器里从上到下画了哪些元素（按类名）：组件说「自己不另包一层」，从这里看 */
const laidOut = (/** @type {any} */ wrapper) => Array.from(tableOf(wrapper).element.parentElement.children).map(c => c.className)

/** 页面写在分页条上的事件处理函数（和页面里写 @update:current-page="…" 一样）。断言的是页面收到了什么 */
const handlers = () => ({
  'onUpdate:currentPage': vi.fn(), 'onUpdate:pageSize': vi.fn(), 'onCurrent-change': vi.fn(), 'onSize-change': vi.fn(), onChange: vi.fn(),
})

// 下面两个是配真的 Element Plus 用的页面。写在文件顶层、不写在 describe 里面：函数套函数超过 4 层 Sonar 会拦

/** 页面在第 startPage 页、每页 10 条，一共 250 条。像页面一样用 v-model 绑着页码和每页条数 */
const pagedHost = (/** @type {number} */ startPage) => {
  const page = ref(startPage)
  const size = ref(10)
  const host = {
    setup: () => ({ page, size }),
    render: () => h(ProTable, {
      'data': Array.from({ length: 10 }, (_, i) => ({ id: i })),
      'total': 250, 'currentPage': page.value, 'pageSize': size.value, 'layout': 'sizes, prev, pager, next',
      'pageSizes': [10, 50], 'onUpdate:currentPage': (/** @type {number} */ v) => { page.value = v },
      'onUpdate:pageSize': (/** @type {number} */ v) => { size.value = v },
    }),
  }
  return { page, wrapper: mount(host, { attachTo: document.body, global: { plugins: [ElementPlus] } }) }
}

/** 前端切片的页面：整份数组交给 ProTable，只有一列「编号」 */
const slicedHost = (/** @type {any} */ rows, /** @type {any} */ page) => ({
  setup: () => ({ rows, page }),
  render: () => h(ProTable, {
    'rows': rows.value, 'currentPage': page.value, 'pageSize': 20,
    'onUpdate:currentPage': (/** @type {number} */ v) => { page.value = v },
  }, { default: () => h(ElTableColumn, { prop: 'id', label: '编号' }) }),
})

/** 表格里每一行的文字 */
const cellsOf = (/** @type {any} */ wrapper) => wrapper.findAll('.el-table__body tbody tr').map(r => r.text())

/** 照页面的用法挂：页面里写的是 <ProTable v-bind="页面给它的" />，组件是页面的一颗子节点。
 *  组件是并排的几个根（表格、分页条或底栏），测试库直接挂它时只看得到第一个根，所以套一层页面、从页面上找；
 *  页面挂在 body 上，表格和分页条也就直接在 body 下面。
 *  返回的 set 用来改页面给它的属性（等价于页面里绑的值变了） */
const mountPage = (/** @type {Record<string, any>} */ bindings = {}, /** @type {Record<string, any>} */ slots = {}, /** @type {Record<string, any>} */ global = {}) => {
  const state = shallowReactive({ ...bindings })
  // 页面带着 scoped 样式的标记（和 <style scoped> 的页面编译出来一样），用来看它有没有传到里面的根元素上
  const page = { __scopeId: 'data-v-page', render: () => h(ProTable, { ...state }, slots) }
  const wrapper = mount(page, { attachTo: document.body, global: globals(global) })
  return {
    wrapper,
    set: async (/** @type {Record<string, any>} */ patch) => { Object.assign(state, patch); await nextTick() },
  }
}

describe('ProTable（表格 + 可选的分页条）', () => {
  it('表格的属性原样交给 el-table；不给 total / rows / pager 就只有表格，没有分页条', () => {
    const { wrapper } = mountPage({ data: [{ id: 1 }], stripe: '', size: 'small', height: '320px', emptyText: '还没有数据', border: '' })

    const table = tableOf(wrapper)
    expect(table.props('data')).toEqual([{ id: 1 }])
    expect(table.attributes('stripe')).toBe('')
    expect(table.attributes('size')).toBe('small')
    expect(table.attributes('height')).toBe('320px')
    expect(table.attributes('emptytext')).toBe('还没有数据')
    expect(table.attributes('border')).toBe('')
    expect(pagerOf(wrapper).exists()).toBe(false)
    expect(laidOut(wrapper)).toEqual(['table-stub'])  // 页面里只有表格这一样，组件自己不另包一层
  })

  it('列照旧写在里面：默认插槽原样交给表格', () => {
    const { wrapper } = mountPage({ data: [] }, { default: () => [h(ColumnStub, { label: '甲' }), h(ColumnStub, { label: '乙' })] })

    expect(tableOf(wrapper).findAll('.column-stub').map(c => c.text())).toEqual(['甲', '乙'])
  })

  it('页面在表格上写的事件照常通到 el-table', () => {
    const onRowClick = vi.fn()
    const { wrapper } = mountPage({ data: [], onRowClick })

    tableOf(wrapper).vm.$emit('rowClick', { id: 9 })

    expect(onRowClick).toHaveBeenCalledWith({ id: 9 })
  })

  it('「加载中」落在表格上（不是分页条上）', () => {
    /** @type {Array<[boolean, boolean]>} */
    const seen = []
    const loadingSpy = {
      mounted: (/** @type {any} */ el, /** @type {any} */ binding) => seen.push([el.classList.contains('table-stub'), binding.value]),
    }
    mountPage({ data: [], total: 30, loading: true }, {}, { directives: { loading: loadingSpy } })
    mountPage({ data: [], total: 30, loading: false }, {}, { directives: { loading: loadingSpy } })

    expect(seen).toEqual([[true, true], [true, false]])  // 两次挂载里只有表格带着 loading 指令
  })

  it('空的插槽：页面给了才转交给表格，不给就不给（给了空的进去，表格自己的「暂无数据」就没了）', () => {
    expect(tableOf(mountPage().wrapper).vm.$slots.empty).toBeUndefined()
    const withEmpty = mountPage({}, { empty: (/** @type {any} */ scope) => h('b', { class: 'my-empty' }, scope.reason) })
    expect(tableOf(withEmpty.wrapper).find('.my-empty').text()).toBe('无数据')
  })

  describe('服务端分页', () => {
    it('给了 total 就带分页条；属性按页面给的交给它，没给的用统一的布局和每页条数选项', () => {
      const { wrapper } = mountPage({ total: 95, currentPage: 3, pageSize: 10 })

      const pager = pagerOf(wrapper)
      expect(pager.exists()).toBe(true)
      expect(pager.props('currentPage')).toBe(3)
      expect(pager.props('pageSize')).toBe(10)
      expect(pager.props('total')).toBe(95)
      expect(pager.props('layout')).toBe(PAGINATION_LAYOUT)
      expect(pager.props('pageSizes')).toEqual(PAGE_SIZES)
      expect(pager.props('size')).toBe('small')
      expect(pager.props('background')).toBe(false)
      expect(laidOut(wrapper)).toEqual(['table-stub', 'pager-stub'])  // 表格和分页条并排，中间不另包一层
    })

    it('布局、每页条数选项、尺寸、背景、按钮个数、类名都可以按页面原来的样子换', () => {
      const { wrapper } = mountPage({ total: 95, layout: 'prev, pager, next', pageSizes: [15, 30], pagerSize: 'default', background: true, pagerCount: 5, pagerClass: 'my-pager', pagerStyle: 'margin-top:10px' })

      const pager = pagerOf(wrapper)
      expect(pager.props('layout')).toBe('prev, pager, next')
      expect(pager.props('pageSizes')).toEqual([15, 30])
      expect(pager.props('size')).toBe('default')
      expect(pager.props('background')).toBe(true)
      expect(pager.props('pagerCount')).toBe(5)
      expect(pager.attributes('class')).toBe('my-pager')
      expect(pager.attributes('style')).toMatch(/^margin-top:\s*10px;?$/)
    })

    it('翻页：页码和翻页事件原样告诉页面', () => {
      const on = handlers()
      const { wrapper } = mountPage({ total: 95, currentPage: 2, pageSize: 10, ...on })

      pagerOf(wrapper).vm.$emit('update:current-page', 3)
      pagerOf(wrapper).vm.$emit('current-change', 3)

      expect(on['onUpdate:currentPage']).toHaveBeenCalledWith(3)
      expect(on['onCurrent-change']).toHaveBeenCalledWith(3)
    })

    it('改每页条数：条数告诉页面，并且自动回第 1 页；size-change 照常通到页面', () => {
      const on = handlers()
      const { wrapper } = mountPage({ total: 95, currentPage: 4, pageSize: 10, ...on })

      pagerOf(wrapper).vm.$emit('update:page-size', 50)
      pagerOf(wrapper).vm.$emit('size-change', 50)

      expect(on['onUpdate:pageSize']).toHaveBeenCalledWith(50)
      expect(on['onUpdate:currentPage']).toHaveBeenCalledWith(1)
      expect(on['onSize-change']).toHaveBeenCalledWith(50)
    })

    it('本来就在第 1 页时改条数：只告诉条数，不再多发一次「回第 1 页」', () => {
      const on = handlers()
      const { wrapper } = mountPage({ total: 95, currentPage: 1, pageSize: 10, ...on })

      pagerOf(wrapper).vm.$emit('update:page-size', 50)

      expect(on['onUpdate:pageSize']).toHaveBeenCalledWith(50)
      expect(on['onUpdate:currentPage']).not.toHaveBeenCalled()
    })

    it('页面没有绑页码时不替它回第 1 页（没地方可回）', () => {
      const on = handlers()
      const { wrapper } = mountPage({ total: 95, pageSize: 10, ...on })

      pagerOf(wrapper).vm.$emit('update:page-size', 50)

      expect(on['onUpdate:pageSize']).toHaveBeenCalledWith(50)
      expect(on['onUpdate:currentPage']).not.toHaveBeenCalled()
    })

    it('分页条的 change 事件（页码、每页条数）原样告诉页面', () => {
      const on = handlers()
      const { wrapper } = mountPage({ total: 95, currentPage: 2, pageSize: 10, ...on })

      pagerOf(wrapper).vm.$emit('change', 2, 10)

      expect(on.onChange).toHaveBeenCalledWith(2, 10)
    })

    it('可以明说不要分页条，也可以让它这一刻不显示', () => {
      expect(pagerOf(mountPage({ total: 95, pager: false }).wrapper).exists()).toBe(false)
      expect(pagerOf(mountPage({ total: 95, pagerVisible: false }).wrapper).exists()).toBe(false)
      expect(pagerOf(mountPage({ total: 95, pager: true }).wrapper).exists()).toBe(true)
    })
  })

  it('页面用 scoped 样式时：表格、分页条、底栏的根元素照旧带着页面的 data-v-… 属性（页面里 .my-table {…} 这种规则靠它生效）', () => {
    const { wrapper } = mountPage({ total: 95, pagerWrapClass: 'list-pager' }, { 'pager-prefix': () => h('span', { class: 'range' }, 'x') })

    expect(tableOf(wrapper).attributes('data-v-page')).toBe('')
    expect(document.body.querySelector('.list-pager')?.getAttribute('data-v-page')).toBe('')
    expect(pagerOf(wrapper).attributes('data-v-page')).toBe('')
  })

  it('写在别的组件的插槽里时：插槽那一层页面的 scoped 标记（带 -s 的那个）也照样加到里面那几个根元素上', () => {
    const Box = { __scopeId: 'data-v-box', template: '<div class="box"><slot /></div>' }
    const page = { components: { ProTable, Box }, template: '<Box><ProTable :total="95" /></Box>' }
    const wrapper = mount(page, { global: globals() })

    expect(tableOf(wrapper).attributes('data-v-box-s')).toBe('')
    expect(pagerOf(wrapper).attributes('data-v-box-s')).toBe('')
  })

  describe('底栏（分页条外面页面自己包的那一层）', () => {
    const prefix = () => h('span', { class: 'range' }, '1-10 条 / 共 95 条')

    it('给了类名或内联样式，分页条就在这样一层 div 里；分页条前面还可以放文字（「共 N 条」）', () => {
      const { wrapper } = mountPage({ total: 95, pagerWrapClass: 'list-pager', pagerWrapStyle: 'padding: 0' }, { 'pager-prefix': prefix })

      const wrap = document.body.querySelector('.list-pager')
      expect(wrap).not.toBeNull()
      expect(wrap?.tagName).toBe('DIV')
      expect(wrap?.getAttribute('style')).toMatch(/^padding: 0(px)?;?$/)
      expect(laidOut(wrapper)).toEqual(['table-stub', 'list-pager'])  // 页面里是表格、底栏两样，底栏紧跟在表格后面
      expect(Array.from(wrap?.children ?? []).map(c => c.className)).toEqual(['range', 'pager-stub'])  // 底栏里：文字在前、分页条在后，别的没有
    })

    it('底栏只要内联样式、没有类名的写法也认', () => {
      const { wrapper } = mountPage({ total: 95, pagerWrapStyle: 'display:flex' })

      const wrap = pagerOf(wrapper).element.parentElement
      expect(wrap.tagName).toBe('DIV')
      expect(wrap.className).toBe('')
      expect(wrap.getAttribute('style')).toMatch(/^display: flex;?$/)
    })

      it('底栏这一刻不显示：连那层 div 和里面的文字一起不画', () => {
      mountPage({ total: 95, pagerVisible: false, pagerWrapClass: 'list-pager' }, { 'pager-prefix': prefix })

      expect(document.body.querySelector('.list-pager')).toBeNull()
      expect(document.body.textContent).not.toContain('共 95 条')
    })
  })

  describe('撑满父容器（fill）——【PAGE-SKELETON… 第八节，2026-12-13】表格包在「算高度」的容器里、分页条在容器外面的那几页（审批 / 提醒 / 公海）用它', () => {
    it('fill：里面的表格带上撑满的类名，height 替页面写成 100%；分页条和底栏照旧跟在后面，根的结构不变', () => {
      const { wrapper } = mountPage({ fill: true, total: 95, pagerWrapClass: 'list-pager' })

      expect(tableOf(wrapper).classes(), '撑满的类名').toContain('pro-table-fill')
      expect(tableOf(wrapper).attributes('height'), '页面没给 height：替它写成 100%').toBe('100%')
      // 根的结构不变：容器里还是「表格、底栏」两个，谁也没包住谁；表格上只是多了撑满的类名
      expect(laidOut(wrapper), '根的结构不变').toEqual(['table-stub pro-table-fill', 'list-pager'])
    })

    it('fill 且页面自己给了 height（数字、带单位的都算）：用页面给的，不替它写', () => {
      expect(tableOf(mountPage({ fill: true, height: 240 }).wrapper).attributes('height')).toBe('240')
      expect(tableOf(mountPage({ fill: true, height: '50vh' }).wrapper).attributes('height')).toBe('50vh')
    })

    it('fill 时页面写在表格上的类名照旧在，和撑满的类名并存', () => {
      const classes = tableOf(mountPage({ fill: true, class: 'my-table' }).wrapper).classes()

      expect(classes).toContain('my-table')
      expect(classes).toContain('pro-table-fill')
    })

    it('不给 fill、或者把它写成 false：表格上没有这个类名，也没有替页面写 height', () => {
      for (const bindings of [{ total: 95 }, { total: 95, fill: false }]) {
        const table = tableOf(mountPage(bindings).wrapper)

        expect(table.classes(), JSON.stringify(bindings)).not.toContain('pro-table-fill')
        expect(table.attributes('height'), JSON.stringify(bindings)).toBeUndefined()
      }
    })

    it('源码钉：撑满只有那两句样式、写在这个组件自己的 scoped 样式里（页面的规则盖不到它，它也盖不到页面）；开关的说明里写着容器要是纵向排的 flex', () => {
      const source = readFileSync(resolve(process.cwd(), 'src/components/ProTable.vue'), 'utf8')

      expect(source).toContain('.pro-table-fill { flex: 1 1 0; min-height: 0; }')
      expect(source).toContain('<style scoped>')
      expect(source).toContain('display: flex; flex-direction: column')
      // 样式块里只有这一条规则：多了别的，就不再是「不给表格加任何默认样式」
      const styleBlock = source.slice(source.indexOf('<style scoped>'))
      expect(styleBlock.match(/\.[a-z-]+\s*\{/g), '样式块里的规则').toEqual(['.pro-table-fill {'])
    })
  })

  describe('前端切片', () => {
    const rows = Array.from({ length: 105 }, (_, i) => ({ id: i + 1 }))

    it('页面给整份数组：表格拿到的只是当前这一页，分页条的总数是整份的条数', () => {
      const { wrapper } = mountPage({ rows, currentPage: 6, pageSize: 20 })

      expect(tableOf(wrapper).props('data').map(r => r.id)).toEqual([101, 102, 103, 104, 105])
      expect(pagerOf(wrapper).props('total')).toBe(105)
      expect(pagerOf(wrapper).props('currentPage')).toBe(6)
    })

    it('不给每页条数：默认 20 条，分页条也按 20 条算页数', () => {
      const { wrapper } = mountPage({ rows })

      expect(tableOf(wrapper).props('data')).toHaveLength(20)
      expect(pagerOf(wrapper).props('pageSize')).toBe(20)
    })

    it('页码翻过去之后数组变短了：分页条的总数跟着变，不存在的页切出来就是空的；页码回来之后显示的就是那一页', async () => {
      const { wrapper, set } = mountPage({ rows, currentPage: 6, pageSize: 20 })

      await set({ rows: rows.slice(0, 25) })
      // 第 6 页已经没有了（25 条只有 2 页）：这里不替页面猜显示哪一页。真实分页条会把页码收回最后一页，见下面配真实 Element Plus 的用例
      expect(pagerOf(wrapper).props('total')).toBe(25)
      expect(tableOf(wrapper).props('data')).toEqual([])

      await set({ currentPage: 2 })
      expect(tableOf(wrapper).props('data').map(r => r.id)).toEqual([21, 22, 23, 24, 25])
    })
  })

  it('页面在表格上写的 ref 照旧能用：拿到的还是里面那张表', () => {
    const host = {
      setup() {
        const table = ref(null)
        return { table, howMany: () => table.value?.rowsInTable() }
      },
      render: () => h(ProTable, { ref: 'table', data: [{ id: 1 }, { id: 2 }], stripe: '' }),
    }
    const wrapper = mount(host, { global: globals() })

    expect(/** @type {any} */ (wrapper.vm).howMany()).toBe(2)
  })

  describe('配真的 Element Plus（替身看不出它发事件的先后）', () => {
    it('配真的 Element Plus 也一样：表格和分页条的根元素带着页面的 data-v-… 属性', () => {
      const host = { __scopeId: 'data-v-page', render: () => h(ProTable, { data: [{ id: 1 }], total: 95, currentPage: 1, pageSize: 10 }) }
      const wrapper = mount(host, { attachTo: document.body, global: { plugins: [ElementPlus] } })

      expect(wrapper.find('.el-table').attributes('data-v-page')).toBe('')
      expect(wrapper.find('.el-pagination').attributes('data-v-page')).toBe('')
      expect(wrapper.find('.el-table').classes()).toContain('el-table')  // 属性落在它自己的根元素上，没有另包一层
    })

    it('撑满：配真的 Element Plus 时，表格自己的根元素带着撑满的类名和 height: 100%，并且带着组件的 scoped 标记（撑满那两句样式靠它生效）', async () => {
      const host = { render: () => h(ProTable, { fill: true, total: 95, currentPage: 1, pageSize: 20, pagerWrapClass: 'list-pager' }) }
      const wrapper = mount(host, { attachTo: document.body, global: { plugins: [ElementPlus] } })
      // Element Plus 的表格是在下一个 tick 才把 height 写到根元素上的（挂上去之前它还拿不到自己的根元素）
      await nextTick()

      const table = /** @type {HTMLElement} */ (wrapper.find('.el-table').element)
      expect(table.classList.contains('pro-table-fill'), '撑满的类名').toBe(true)
      expect(table.style.height, 'height').toBe('100%')
      // 组件自己的 scoped 标记：编号是构建时生成的，只认「带着一个 data-v- 开头的属性」。撑满那句样式写成了 scoped，靠它才落到表格上
      expect(Array.from(table.attributes).some((a) => /^data-v-[0-9a-f]+$/.test(a.name)), '带着组件的 scoped 标记').toBe(true)
      // 分页条照旧在表格后面（在底栏里），没有被包进表格里去；容器里就这两样，没有多包一层
      const siblings = Array.from(table.parentElement.children).map((c) => (c.classList.contains('el-table') ? 'el-table' : c.className))
      expect(siblings).toEqual(['el-table', 'list-pager'])
      wrapper.unmount()
    })

    it('用户在第 6 页把每页条数改成 50（一共只剩 5 页）：页码回到第 1 页，不是被挤到第 5 页；页码那一栏高亮的也是 1', async () => {
      const { page, wrapper } = pagedHost(6)
      // 对着分页条里那个「每页条数」的下拉发值，和用户选一下是一回事（下拉浮层本身在 jsdom 里点不开）。
      // 分页条听的是下拉的 change 事件
      wrapper.findComponent({ name: 'ElSelect' }).vm.$emit('change', 50)
      await nextTick(); await nextTick()

      expect(page.value).toBe(1)
      expect(wrapper.find('.el-pager li.is-active').text()).toBe('1')
    })

    it('用户翻到别的页：页码照常回到页面，没有被当成「改条数」', async () => {
      const { page, wrapper } = pagedHost(3)

      await wrapper.findAll('.el-pager li')[4].trigger('click')
      await nextTick()

      expect(page.value).toBe(5)
    })

    it('前端切片：数组变短、当前页已经不存在了——分页条把页码收回最后一页，表格跟着显示最后一页', async () => {
      const rows = ref(Array.from({ length: 105 }, (_, i) => ({ id: i + 1 })))
      const page = ref(6)
      const wrapper = mount(slicedHost(rows, page), { attachTo: document.body, global: { plugins: [ElementPlus] } })
      await nextTick(); await nextTick()

      expect(cellsOf(wrapper)).toEqual(['101', '102', '103', '104', '105'])  // 第 6 页

      rows.value = rows.value.slice(0, 25)
      await nextTick(); await nextTick(); await nextTick()

      expect(page.value).toBe(2)
      expect(wrapper.find('.el-pager li.is-active').text()).toBe('2')
      expect(cellsOf(wrapper)).toEqual(['21', '22', '23', '24', '25'])  // 第 2 页
    })
  })
})
