<template>
  <el-table ref="table" v-bind="tableBindings" v-loading="loading">
    <slot />
    <template v-if="$slots.empty" #empty="scope">
      <slot name="empty" v-bind="scope || {}" />
    </template>
  </el-table>
  <div v-if="showPager && pagerWrapped" v-bind="ownerScope" :class="pagerWrapClass" :style="pagerWrapStyle">
    <slot name="pager-prefix" />
    <el-pagination v-bind="pagerBindings" />
  </div>
  <el-pagination v-else-if="showPager" v-bind="pagerBindings" />
</template>

<script>
// 【PAGE-SKELETON-PROTABLE-CRUDDIALOG-DELTA-20261212 · 批 0】表格 + 可选的分页条。页面骨架三样里的「表格」那一处的公共写法。
// 只做外面这一层：表格的属性原样交给 el-table（条纹、边框、高度、空文字、行点击……都还是页面说了算，这里不给表格加任何默认样式——
// 换前换后要逐像素一样）；列还是照旧写 el-table-column。不替页面发请求、不管筛选。
// 加载中写 :loading="loading"，不要写 v-loading：这个组件并排画着几样东西，指令落不到表格上、遮罩不会出来（骨架钉会拦）。
// 已经在用 usePagedList 的页面不用改成 :rows 的用法，照旧把切好的一页交给 :data、把总数交给 :total 就行。
// 分页两种用法：
//   服务端分页：页面照旧给 :data、:total、v-model:current-page、v-model:page-size，翻页 / 改条数时这里把事件原样告诉页面；
//   前端切片：页面给整份数组 :rows，这里用 utils/pagination 的 paginate 切好交给表格，总数不用给。
// 分页条的摆法照页面原来的样子：直接跟在表格下面，或者在页面自己的底栏里。底栏的类名、内联样式经 pager-wrap-class / pager-wrap-style
//   传进来（给了哪个就包一层 div，都不给就不包）；底栏里排在分页条前面的文字（「1-20 条 / 共 N 条」这种）写进 #pager-prefix 插槽；
//   底栏「多于一页才显示」的，用 :pager-visible。仓库里 41 个分页条，约 30 个是在底栏里的。
// 这里顺手做掉的只有一件：改每页条数自动回第 1 页（以前每个页面各写一遍，漏了就是「翻到后面再改条数，看到的是空页」）。
// 「筛选变了回第 1 页」不归这里——各页筛选的写法差太多，仍由页面自己回。
// 【第八节 · 2026-12-13】表格包在一层「算高度」的容器里、分页条在容器外面的页面（审批 / 提醒 / 公海）用 fill：
//   页面把装表格的那一层写成 display: flex; flex-direction: column，表格占掉分页条以外的全部高度（样式在文件末尾，只有那两句），
//   分页条跟着排在后面；页面不用再拿脚本量高度。页面没给 height 时这里替它写 height="100%"
//   （Element Plus 对字符串的 height 原样写进元素的 style，表格按自己实际的高度排表头和滚动区）。不给 fill 的页面不受影响。
//
// 这个组件用普通的 <script> + setup() 的写法，不用 script setup（仓库里别的组件都是 script setup）。原因：script setup 里
// 「取页面的属性」（useAttrs() 或模板里的 $attrs）和 defineExpose 同时存在时，类型检查（vue-tsc 3.3）就不再从模板里认插槽，
// 页面里一写 #pager-prefix 就报「Property 'pager-prefix' does not exist on type '{}'」——12-12 换第一批页面时类型基线抓到的，
// 用仓外的最小样例二分出来的。两种写法运行时一样。
// 外面也不再包一层 defineComponent(…)：契约脚本 scripts/check-vue-template-bindings.mjs 只认 export default { … }，
// 包一层它就一个名字都认不出（12-12 在分支尖上跑契约整套抓到的）；类型检查两种写法查到的一样（实测：同一个错别字报同一条）。
import { computed, ref } from 'vue'
import { PAGE_SIZES, PAGINATION_LAYOUT, paginate, totalOf } from '@/utils/pagination'
import { useOwnerScope } from '@/composables/useOwnerScope'

/** 不给每页条数时的默认值（和客户排行页一样取 20） */
const DEFAULT_PAGE_SIZE = 20

export default {
  name: 'ProTable',
  inheritAttrs: false,
  props: {
    /** 加载中：转成表格上的 v-loading（分页条上没有） */
    loading: { type: Boolean, default: false },
    /** 前端切片用法：整份数组。给了它就不再给 :data */
    rows: { type: Array, default: undefined },
    currentPage: { type: Number, default: undefined },
    pageSize: { type: Number, default: undefined },
    total: { type: Number, default: undefined },
    /** 表下面带不带分页条。不给就按「给了 total 或 rows 就带」 */
    pager: { type: Boolean, default: undefined },
    /** 分页条此刻显示不显示（例如「一页放得下就不显示」）；pager 管的是带不带，这个管的是显不显 */
    pagerVisible: { type: Boolean, default: true },
    layout: { type: String, default: PAGINATION_LAYOUT },
    pageSizes: { type: Array, default: () => PAGE_SIZES },
    /** 分页条的尺寸，默认 small（仓库里 41 个分页条里 23 个是 small） */
    pagerSize: { type: String, default: 'small' },
    pagerCount: { type: Number, default: undefined },
    background: { type: Boolean, default: false },
    pagerClass: { type: [String, Array, Object], default: undefined },
    pagerStyle: { type: [String, Object], default: undefined },
    /** 分页条外面再包一层 div（页面底栏原来的样子）：给了类名或内联样式就包，都不给就不包 */
    pagerWrapClass: { type: [String, Array, Object], default: undefined },
    pagerWrapStyle: { type: [String, Object], default: undefined },
    /** 撑满父容器：装表格的那一层是纵向排的 flex（页面写 display: flex; flex-direction: column）时用。
     *  表格占掉分页条以外的全部高度；页面没给 height 时替它写 100%。见文件开头【第八节】那一段 */
    fill: { type: Boolean, default: false },
  },
  emits: ['update:currentPage', 'update:pageSize', 'current-change', 'size-change', 'change'],
  setup(props, { attrs, emit, expose }) {
    // 页面 scoped 样式的标记：加到里面那几个根元素上，和页面里直接写时一样（为什么这么做见 useOwnerScope）
    const ownerScope = useOwnerScope()
    const paged = computed(() => props.pager ?? (props.total !== undefined || props.rows !== undefined))
    const showPager = computed(() => paged.value && props.pagerVisible)
    const pagerWrapped = computed(() => props.pagerWrapClass !== undefined || props.pagerWrapStyle !== undefined)
    const effectivePageSize = computed(() => props.pageSize ?? DEFAULT_PAGE_SIZE)
    const totalRows = computed(() => props.total ?? (props.rows ? totalOf(props.rows) : 0))
    const pageRows = computed(() => (props.rows ? paginate(props.rows, props.currentPage ?? 1, effectivePageSize.value) : undefined))
    /** 交给分页条的每页条数：前端切片时表格是按 effectivePageSize 切的，分页条算页数也得用同一个数
     *  （不给的话它按自己的 10 条算，两边对不上）；服务端分页照旧用页面给的，不给就是分页条自己的默认值 */
    const pagerPageSize = computed(() => (props.rows !== undefined ? effectivePageSize.value : props.pageSize))
    /** 撑满时交给 el-table 的两样：撑满的类名（页面自己写在表格上的类名照旧带着），和 height（页面给了就用页面的，没给替它写 100%） */
    const fillBindings = computed(() => (props.fill ? { class: [attrs.class, 'pro-table-fill'], height: attrs.height ?? '100%' } : {}))
    /** 交给 el-table 的属性：页面的全部照旧，前端切片时加上切好的那一页，撑满时加上撑满的那两样 */
    const tableBindings = computed(() => ({
      ...attrs,
      ...ownerScope,
      ...(pageRows.value ? { data: pageRows.value } : {}),
      ...fillBindings.value,
    }))

    const onUpdatePage = (/** @type {number} */ page) => emit('update:currentPage', page)
    const onUpdateSize = (/** @type {number} */ value) => {
      emit('update:pageSize', value)
      // 改每页条数回第 1 页。只在做「告诉页面改成 1」这一件事：分页条自己按总页数往后收的那一下，发生在这之后、看到的就是第 1 页，不会再收
      if (props.currentPage !== undefined && props.currentPage !== 1) emit('update:currentPage', 1)
    }
    const onCurrentChange = (/** @type {number} */ page) => emit('current-change', page)
    const onSizeChange = (/** @type {number} */ value) => emit('size-change', value)
    const onChange = (/** @type {number} */ page, /** @type {number} */ value) => emit('change', page, value)

    /** 交给分页条的：上面两种摆法（包不包一层）用的是同一份，模板里写两遍容易改漏一边。
     *  页面没给的就不放进去——放一个 undefined 进去，到了分页条那里会变成一个空的 style */
    const pagerBindings = computed(() => Object.fromEntries(Object.entries({
      ...ownerScope,
      currentPage: props.currentPage,
      pageSize: pagerPageSize.value,
      total: totalRows.value,
      layout: props.layout,
      pageSizes: props.pageSizes,
      pagerCount: props.pagerCount,
      size: props.pagerSize,
      background: props.background,
      class: props.pagerClass,
      style: props.pagerStyle,
      'onUpdate:currentPage': onUpdatePage,
      'onUpdate:pageSize': onUpdateSize,
      'onCurrentChange': onCurrentChange,
      'onSizeChange': onSizeChange,
      onChange,
    }).filter(([, value]) => value !== undefined)))

    // 页面在表格上写的 ref 照旧能用：拿到的还是里面那张表（清选中、重排布局这些方法都在它身上）
    const table = ref()
    expose(new Proxy(/** @type {any} */ ({}), {
      get: (_target, key) => {
        const inner = /** @type {any} */ (table.value)
        const value = inner?.[key]
        return typeof value === 'function' ? value.bind(inner) : value
      },
      has: (_target, key) => Boolean(table.value && key in /** @type {any} */ (table.value)),
    }))

    // 模板里 el-table 上写着 ref="table"：不是 script setup 了，setup 返回的东西里要带上它，那个 ref 才绑得上
    return { tableBindings, showPager, pagerWrapped, ownerScope, pagerBindings, table }
  },
}
</script>

<style scoped>
/* 【第八节 · 撑满父容器】页面把装表格的那一层写成 display: flex; flex-direction: column 以后，表格占掉分页条以外的全部高度，
   分页条（或底栏）跟着排在后面；height（100%）是上面替页面写在表格上的。这是这个组件唯一的一条样式：只有给了 fill 的表格才有这个类名，
   别的表格一个像素都不受影响。写成 scoped：这条规则只认这个组件自己画出来的表格，页面的规则盖不到它、它也盖不到页面 */
.pro-table-fill { flex: 1 1 0; min-height: 0; }
</style>
