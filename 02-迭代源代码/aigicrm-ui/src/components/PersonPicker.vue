<template>
  <span class="pp-root" @focusout="onFocusOut">
    <el-popover
      v-model:visible="visible"
      :trigger="disabled ? [] : 'click'"
      placement="bottom-start"
      :width="POPOVER_WIDTH"
      popper-class="pp-popper"
      @after-enter="focusSearch"
    >
      <template #reference>
        <!-- 触发框用原生按钮: 回车、空格、禁用都是浏览器自带的行为, 读屏软件也认得, 不用再自己补 -->
        <button
          ref="triggerRef"
          type="button"
          class="pp-trigger"
          :class="[`pp-trigger--${size}`, { 'is-open': visible, 'can-clear': showClear }]"
          :disabled="disabled"
          aria-haspopup="true"
          :aria-expanded="visible ? 'true' : 'false'"
          :aria-controls="visible ? panelId : undefined"
          @keydown.down.prevent="openByKeyboard"
          @keydown.esc="onTriggerEsc"
        >
          <span v-if="multiple" ref="tagsRef" class="pp-tags">
            <template v-if="selectedIds.length">
              <span v-for="p in shownTags" :key="p.id" class="pp-tag" :title="metaOf(p) || null">
                <span class="pp-tag-text">{{ p.realName }}</span>
                <el-icon v-if="!disabled" class="pp-tag-close" @click.stop="removeOne(p.id)"><Close /></el-icon>
              </span>
              <span v-if="hiddenCount" class="pp-tag pp-tag-more" :title="hiddenTitle || null">+{{ hiddenCount }}</span>
            </template>
            <span v-else class="pp-placeholder">{{ placeholder }}</span>
          </span>
          <span v-else-if="singlePerson" class="pp-single" :title="singleTitle">
            <span class="pp-value">{{ singlePerson.realName }}</span>
            <span v-if="metaOf(singlePerson)" class="pp-meta">{{ metaOf(singlePerson) }}</span>
          </span>
          <span v-else class="pp-placeholder">{{ singleSelected ? '已选择' : placeholder }}</span>
          <!-- 清空按钮和箭头画在同一个位置：鼠标移上去、聚焦、打开时显示清空，其余时候显示箭头 -->
          <el-icon v-if="showClear" class="pp-clear" title="清空" @click.stop="clearSelection"><CircleClose /></el-icon>
          <el-icon class="pp-arrow" :class="{ 'is-open': visible }"><ArrowDown /></el-icon>
        </button>
      </template>

      <div ref="panelRef" :id="panelId" class="pp-panel" @keydown="onKeydown" @focusout="onFocusOut">
        <div class="pp-search">
          <el-input ref="searchRef" v-model="keyword" :placeholder="searchPlaceholder" clearable>
            <template #prefix><el-icon><Search /></el-icon></template>
          </el-input>
        </div>

        <div v-if="tabs.length > 1 || contextStatus === 'error'" class="pp-tabs" role="tablist">
          <button
            v-for="t in tabs"
            :key="t.key"
            type="button"
            class="pp-tab"
            :class="{ 'is-active': tab === t.key }"
            role="tab"
            :aria-selected="tab === t.key ? 'true' : 'false'"
            @click="switchTab(t.key)"
          >{{ t.label }}<span v-if="t.count" class="pp-tab-count">{{ t.count }}</span></button>
          <template v-if="contextStatus === 'error'">
            <span class="pp-inline-error">快捷页签加载失败</span>
            <button type="button" class="pp-link" @click="loadContext">重试</button>
          </template>
        </div>

        <div ref="bodyRef" class="pp-body" :style="{ maxHeight: bodyMax + 'px' }">
          <div v-if="tab === ORG_TAB" class="pp-tree-wrap">
            <el-tree
              class="pp-tree"
              :data="deptTree"
              node-key="id"
              :props="TREE_PROPS"
              default-expand-all
              highlight-current
              :current-node-key="deptId"
              :expand-on-click-node="false"
              @node-click="onDeptClick"
            >
              <!-- 部门名长了会被截断: 鼠标停上去看全称 -->
              <template #default="{ data }"><span class="pp-tree-label" :title="data.name">{{ data.name }}</span></template>
            </el-tree>
          </div>
          <div class="pp-list">
            <!-- 【PERSON-PICKER-P4】按部门整体选(多选): 当前部门(含下级)的人一页一页取齐, 全部选上 / 全部取消。
                 正在搜索时不显示: 搜索是挑单个人用的, 这两个操作不看搜索框里的字 -->
            <div v-if="multiple && tab === ORG_TAB && !keyword.trim()" class="pp-dept-tools">
              <!-- 取人期间不用 disabled：按钮一被禁用，浏览器会把焦点从它上面拿走，组件会以为焦点走出了控件而关掉浮层。
                   改成变灰，连点由 setBulk 自己挡 -->
              <button type="button" class="pp-link" :class="{ 'is-busy': bulkBusy }" @mousedown.prevent @click="setBulk('dept', true)">选中本部门全部</button>
              <button type="button" class="pp-link" :class="{ 'is-busy': bulkBusy }" @mousedown.prevent @click="setBulk('dept', false)">取消本部门全部</button>
            </div>
            <!-- 候选行也是原生按钮, 但不进 Tab 顺序(在搜索框里用上下键走); 点下去不抢搜索框的焦点 -->
            <button
              v-for="(p, i) in rows"
              :id="optionId(p.id)"
              :key="p.id"
              type="button"
              tabindex="-1"
              class="pp-row"
              :class="{ 'is-selected': isSelected(p.id), 'is-active': i === activeIndex, 'is-disabled': !isRowEnabled(p) }"
              :aria-pressed="isSelected(p.id) ? 'true' : 'false'"
              :aria-disabled="isRowEnabled(p) ? null : 'true'"
              :title="rowTitle(p)"
              @mousedown.prevent
              @click="onRowClick(p)"
              @mousemove="activeIndex = i"
            >
              <span v-if="multiple" class="pp-box" :class="{ 'is-on': isSelected(p.id) }">
                <el-icon v-if="isSelected(p.id)"><Check /></el-icon>
              </span>
              <span class="pp-row-main">
                <span class="pp-row-name">{{ p.realName }}</span>
                <span v-if="metaOf(p)" class="pp-row-meta">{{ metaOf(p) }}</span>
              </span>
              <el-icon v-if="!multiple && isSelected(p.id)" class="pp-row-check"><Check /></el-icon>
            </button>
            <div v-if="listStatus === 'loading'" class="pp-state">加载中…</div>
            <div v-else-if="listStatus === 'error'" class="pp-state pp-state-error">
              候选加载失败
              <button type="button" class="pp-link" @click="loadList(false)">重试</button>
            </div>
            <div v-else-if="listStatus === 'ready' && !rows.length" class="pp-state">{{ emptyText }}</div>
            <button v-if="hasMore" type="button" class="pp-more" :disabled="listStatus === 'loading-more'" @click="loadList(true)">
              {{ listStatus === 'loading-more' ? '加载中…' : '加载更多' }}
            </button>
          </div>
        </div>

        <div v-if="multiple" class="pp-footer">
          <div v-if="draft.length" class="pp-footer-tags">
            <span v-for="id in draft" :key="id" class="pp-tag">
              <span class="pp-tag-text">{{ nameOf(id) }}</span>
              <el-icon class="pp-tag-close" @click.stop="removeDraft(id)"><Close /></el-icon>
            </span>
          </div>
          <div class="pp-footer-bar">
            <span class="pp-footer-count">已选 {{ draft.length }}<template v-if="max"> / {{ max }}</template></span>
            <div class="pp-footer-actions">
              <!-- 【PERSON-PICKER-P4】开了 selectAll 才有: 全部候选(不分页签、不看搜索框里的字)加进草稿 -->
              <el-button v-if="selectAll" size="small" :class="{ 'is-busy': bulkBusy }" @click="setBulk('all', true)">全选</el-button>
              <el-button size="small" @click="clearDraft">清空</el-button>
              <el-button size="small" type="primary" @click="confirmDraft">确定</el-button>
            </div>
          </div>
        </div>
      </div>
    </el-popover>
  </span>
</template>

<script setup>
import { computed, inject, nextTick, onBeforeUnmount, ref, useId, watch } from 'vue'
import { ElMessage, formItemContextKey } from 'element-plus'
import { ArrowDown, Check, CircleClose, Close, Search } from '@element-plus/icons-vue'
import { getPickerContext, getPickerUsers, recordPickerRecent } from '@/api/picker'

/**
 * 统一选人组件。【PERSON-PICKER-DELTA-20261208 P3】
 * 候选集、搜索、各页签的范围都在服务端定（/common/picker/*），这里不带任何业务条件；
 * 使用点只定五件事：单选还是多选（multiple）、最多几个（max）、含不含本人（includeSelf）、排除谁（excludeIds），
 * 多选时要不要底部的「全选」（selectAll）。
 *
 * 契约：v-model 单选是人员编号（清空给 null），多选是编号数组（清空给 []）；选定的瞬间发 change（单选点一下、多选点「确定」）。
 * 多选在浮层里先记草稿，点「确定」才发出去；直接关掉等于放弃。
 * 【PERSON-PICKER-P4】多选时「组织」页签里可以把当前部门（含下级）的人整体选上 / 取消，开了 selectAll 时底部有「全选」；都只动草稿。
 * 「最近」只在发 change 且选了人时记一次，点开浮层不记。
 *
 * 注意：组件库是按模板自动引入的，这里只能写 <el-xxx> 标签，不要在脚本里显式引入组件，否则样式不会跟着注入。
 *
 * 候选人（接口 /common/picker/users 的一行）
 * @typedef {object} PickerPerson
 * @property {number} id
 * @property {string} realName
 * @property {number} [deptId]
 * @property {string} [deptName]
 * @property {string} [username] 只对有权限看账号的人下发
 * @property {boolean} [selectable] 回显时才可能是 false（已停用、服务账号、本人等）：照常显示姓名，但不能再选
 */

const props = defineProps({
  /** 单选是人员编号，多选是编号数组 */
  modelValue: { type: [Number, String, Array], default: undefined },
  multiple: { type: Boolean, default: false },
  /** 多选最多选几个；0 表示不限 */
  max: { type: Number, default: 0 },
  /** 含不含本人（候选集默认去掉本人） */
  includeSelf: { type: Boolean, default: false },
  /** 要排除的人（比如转移客户时排除现任负责人） */
  excludeIds: { type: Array, default: () => [] },
  placeholder: { type: String, default: '请选择人员' },
  disabled: { type: Boolean, default: false },
  /** 有值时显示清空按钮 */
  clearable: { type: Boolean, default: false },
  /** 多选时触发框只摆前几个标签，其余折成「+N」（鼠标停上去看名单） */
  collapseTags: { type: Boolean, default: true },
  maxCollapseTags: { type: Number, default: 3 },
  /** 多选时底部多一个「全选」：把全部候选（不分页签、不看搜索框里的字）加进草稿。要整公司、整部门授权的地方用 */
  selectAll: { type: Boolean, default: false },
  size: { type: String, default: 'default', validator: (/** @type {string} */ v) => ['default', 'small', 'large'].includes(v) },
})

const emit = defineEmits(['update:modelValue', 'change'])

// 放在组件库的表单项里用的时候, 值一变就请表单项校验一次: 必填的「请选择…」红字才会在选了人之后当场消掉
// (组件库自己的输入类控件都是这么做的)。不在表单项里时取不到, 什么都不做
const formItem = inject(formItemContextKey, undefined)

const POPOVER_WIDTH = 440
const PAGE_SIZE = 50
const SEARCH_DEBOUNCE_MS = 300
/** 回显时一次最多传给接口的编号个数（接口的上限） */
const ECHO_CHUNK = 200
const TREE_PROPS = { label: 'name', children: 'children' }
/** 默认落点。单子里只列了三个快捷页签和组织：三个快捷页签都空、又没有部门的人打开后没有落脚点，所以补一个「全部」 */
const ALL_TAB = { key: 'all', label: '全部', empty: '没有可选的人' }
const ORG_TAB = 'org'
const QUICK_TABS = [
  { key: 'recent', label: '最近', empty: '还没有最近选过的人' },
  { key: 'dept', label: '同部门', empty: '你的部门里没有其他可选的人' },
  { key: 'sub', label: '我的下属', empty: '你还没有下属' },
]

const panelId = `pp-panel-${useId()}`
const triggerRef = /** @type {import('vue').Ref<HTMLButtonElement | null>} */ (ref(null))
const searchRef = /** @type {import('vue').Ref<import('element-plus').InputInstance | null>} */ (ref(null))

const opened = ref(false)
/** 禁用是在浮层开着的时候才变的话，原生按钮拦不住已经点开的那一下，所以这里再拦一道 */
const visible = computed({
  get: () => opened.value,
  set: (/** @type {boolean} */ value) => { opened.value = value && !props.disabled },
})
const tab = ref(ALL_TAB.key)
const deptId = ref(/** @type {number | null} */ (null))
const keyword = ref('')
const showUsername = ref(false)
const counts = ref(/** @type {Record<string, number>} */ ({}))
const deptTree = ref(/** @type {any[]} */ ([]))
const contextStatus = ref('idle')
const rows = ref(/** @type {PickerPerson[]} */ ([]))
const listStatus = ref('idle')
const hasMore = ref(false)
const page = ref(1)
/** 键盘上下键停在的这一行 */
const activeIndex = ref(-1)
/** 多选的草稿：点「确定」才发出去 */
const draft = ref(/** @type {number[]} */ ([]))
/** 编号 → 人。列表里见过的和回显查到的都记在这里，触发框和已选标签从这里取姓名 */
const people = ref(/** @type {Record<string, PickerPerson>} */ ({}))
/** 这次关闭要不要把焦点留在别处：点了浮层外面，或者焦点已经用键盘走到了选人控件之外 */
let focusMovedAway = false
let searchTimer = /** @type {any} */ (null)
let listSeq = 0
let contextSeq = 0

const toId = (/** @type {any} */ value) => {
  const n = Number(value)
  return Number.isFinite(n) ? n : null
}
const joinIds = (/** @type {any[]} */ ids) => (ids || []).map(toId).filter((/** @type {any} */ id) => id !== null).join(',')
const scopeParams = () => ({ includeSelf: props.includeSelf, excludeIds: joinIds(props.excludeIds) || undefined })

const selectedIds = computed(() => {
  let raw = /** @type {any[]} */ ([])
  if (props.multiple) {
    raw = Array.isArray(props.modelValue) ? props.modelValue : []
  } else if (props.modelValue !== undefined && props.modelValue !== null && props.modelValue !== '') {
    raw = [props.modelValue]
  }
  return raw.map(toId).filter((/** @type {any} */ id) => id !== null)
})
const personOf = (/** @type {number} */ id) => people.value[id]
const metaOf = (/** @type {PickerPerson} */ p) => [p.deptName, p.username].filter(Boolean).join(' · ')
const selectedPeople = computed(() => selectedIds.value.map(personOf).filter((/** @type {any} */ p) => !!p))
const singlePerson = computed(() => (props.multiple ? null : selectedPeople.value[0] || null))
const singleSelected = computed(() => !props.multiple && selectedIds.value.length > 0)
const singleTitle = computed(() => {
  if (!singlePerson.value) return null
  if (singlePerson.value.selectable === false) return '这个人已不在可选范围内'
  return metaOf(singlePerson.value) || null
})
const showClear = computed(() => props.clearable && !props.disabled && selectedIds.value.length > 0)

/** 触发框里最多摆几个标签。摆不下时逐个往回减（见 fitTags），多出来的并进「+N」——不把名字截成半个 */
const fitCount = ref(Math.max(1, props.maxCollapseTags))
const collapseLimit = computed(() => (props.collapseTags ? fitCount.value : Infinity))
// 只多出一个的时候不折叠，直接摆出来
const shownTags = computed(() => (selectedPeople.value.length <= collapseLimit.value + 1 ? selectedPeople.value : selectedPeople.value.slice(0, collapseLimit.value)))
const hiddenCount = computed(() => selectedIds.value.length - shownTags.value.length)
const hiddenTitle = computed(() => selectedPeople.value.filter((/** @type {PickerPerson} */ p) => !shownTags.value.includes(p)).map((/** @type {PickerPerson} */ p) => p.realName).join('、'))
const tagsRef = /** @type {import('vue').Ref<HTMLElement | null>} */ (ref(null))
let fitFrame = /** @type {any} */ (0)

const nextFrame = (/** @type {() => void} */ fn) => {
  if (typeof requestAnimationFrame === 'function') return requestAnimationFrame(fn)
  return setTimeout(fn, 0)
}
const cancelFrame = (/** @type {any} */ frame) => {
  if (typeof cancelAnimationFrame === 'function') cancelAnimationFrame(frame)
  clearTimeout(frame)
}

/** DOM 更新之后量一下：标签超出触发框就少摆一个，再量 */
const fitTags = () => {
  fitFrame = 0
  const el = tagsRef.value
  if (el && fitCount.value > 1 && el.scrollWidth > el.clientWidth + 1) {
    fitCount.value -= 1
    fitFrame = nextFrame(fitTags)
  }
}
/** 标签个数、能摆的上限、可用宽度变了：先按上限摆，再由 fitTags 往回减 */
const resetFit = () => {
  fitCount.value = Math.max(1, props.maxCollapseTags)
  nextTick(() => {
    cancelFrame(fitFrame)
    fitFrame = nextFrame(fitTags)
  })
}
watch(() => [selectedPeople.value.length, props.maxCollapseTags, props.collapseTags], resetFit, { flush: 'post' })
// 触发框出现、变宽、变窄：按上限重新摆一遍，再由 fitTags 往回减
let tagsObserver = /** @type {ResizeObserver | null} */ (null)
watch(tagsRef, (el, old) => {
  if (old && tagsObserver) tagsObserver.unobserve(old)
  if (!el) return
  if (typeof ResizeObserver !== 'undefined') {
    if (!tagsObserver) tagsObserver = new ResizeObserver(resetFit)
    tagsObserver.observe(el)
  }
  resetFit()
})

// 浮层里列表的高度上限。平时到顶; 窗口矮、或者触发框落在窗口中间的时候按窗口里的空当收窄, 见 fitPanel
const panelRef = /** @type {import('vue').Ref<HTMLElement | null>} */ (ref(null))
const bodyRef = /** @type {import('vue').Ref<HTMLElement | null>} */ (ref(null))
/** 列表最高多少(和样式里 .pp-body 的 max-height 一致) */
const BODY_MAX = 320
/** 窗口再矮, 列表也留这么高、在里面滚动(和样式里 .pp-body 的 min-height 一致) */
const BODY_MIN = 120
/** 浮层和窗口边之间留的空, 含浮层离开触发框的那一段 */
const PANEL_MARGIN = 20
const bodyMax = ref(BODY_MAX)

/**
 * 浮层开在触发框下面, 下面放不下会翻到上面; 两边都放不下(触发框落在窗口中间、窗口又矮)的时候, 底部会被窗口
 * 下沿截掉——多选的「确定」按不到, 弹窗开着时页面又不能滚动。所以按上、下两边里宽裕的那一边算: 扣掉搜索、
 * 页签、底部占的高度, 剩下的给列表(列表在里面滚动)。列表本来就这么矮、放得下的不动。
 */
const fitPanel = () => {
  const trigger = triggerRef.value
  const panel = panelRef.value
  const body = bodyRef.value
  if (!trigger || !panel || !body) return
  const triggerRect = trigger.getBoundingClientRect()
  const room = Math.max(window.innerHeight - triggerRect.bottom, triggerRect.top)
  // 搜索、页签、底部一共占多少 = 浮层的高度 - 列表的高度
  const rest = panel.offsetHeight - body.offsetHeight
  // 列表里的内容一共要多高(不是现在被限住以后的那个高度)
  let wanted = 0
  for (const el of body.children) wanted = Math.max(wanted, el.scrollHeight)
  const fit = room - rest - PANEL_MARGIN
  bodyMax.value = fit >= Math.min(BODY_MAX, wanted) ? BODY_MAX : Math.max(BODY_MIN, Math.round(fit))
}

// 开着的时候每帧对一次: 浮层自己会变高变矮(候选到了、底部已选的标签变多), 触发框也会挪(页面滚动、窗口变大小、
// 弹窗打开时带着表单动、上面晚到的内容把表单往下挤)。只是读几个数, 算出来和现在一样就不动
let panelFrame = /** @type {any} */ (0)
let fitting = false
const fitLoop = () => {
  if (!fitting) return
  fitPanel()
  panelFrame = nextFrame(fitLoop)
}
const stopFit = () => {
  fitting = false
  cancelFrame(panelFrame)
}

const tabs = computed(() => {
  const out = [ALL_TAB]
  for (const t of QUICK_TABS) {
    const count = Number(counts.value[t.key] || 0)
    // 快捷页签是空的就不显示
    if (count > 0) out.push({ ...t, count })
  }
  if (deptTree.value.length) out.push({ key: ORG_TAB, label: '组织', empty: '这个部门里没有可选的人' })
  return out
})
const currentTab = computed(() => tabs.value.find((/** @type {any} */ t) => t.key === tab.value) || ALL_TAB)
const emptyText = computed(() => {
  const word = keyword.value.trim()
  return word ? `没有匹配「${word}」的人` : currentTab.value.empty
})
const searchPlaceholder = computed(() => (showUsername.value ? '搜索姓名、拼音、账号' : '搜索姓名、拼音'))

const isSelected = (/** @type {number} */ id) => (props.multiple ? draft.value : selectedIds.value).includes(id)
const reachedMax = computed(() => props.multiple && props.max > 0 && draft.value.length >= props.max)
const isRowEnabled = (/** @type {PickerPerson} */ p) => p.selectable !== false && (!reachedMax.value || isSelected(p.id))
const rowTitle = (/** @type {PickerPerson} */ p) => {
  if (p.selectable === false) return '这个人已不在可选范围内'
  // 行里的部门名会被截断: 提示里给全称(和触发框、标签一个做法)
  return metaOf(p) || null
}
const optionId = (/** @type {number} */ id) => `${panelId}-opt-${id}`
const nameOf = (/** @type {number} */ id) => personOf(id)?.realName || `#${id}`

const remember = (/** @type {PickerPerson[]} */ list) => {
  const next = { ...people.value }
  for (const p of list) next[p.id] = p
  people.value = next
}

/** 回显：已选的人不在本组件见过的列表里（编辑时带进来的）就按编号查姓名。查不到也照常留着这个编号 */
const ensureEcho = async () => {
  const missing = selectedIds.value.filter((/** @type {number} */ id) => !personOf(id))
  if (!missing.length) return
  // 查不到（接口失败、编号已不存在）的编号照常留着：触发框显示「已选择」，不会把人家的选择弄丢
  // 接口一次最多认 200 个编号，多了分批查
  const chunks = []
  for (let i = 0; i < missing.length; i += ECHO_CHUNK) chunks.push(missing.slice(i, i + ECHO_CHUNK))
  const results = await Promise.all(chunks.map((ids) => getPickerUsers({ ...scopeParams(), ids: ids.join(',') }).catch(() => null)))
  for (const res of results) {
    if (res) remember((res.data && res.data.records) || [])
  }
}

const loadContext = async () => {
  const seq = ++contextSeq
  contextStatus.value = 'loading'
  try {
    const res = await getPickerContext(scopeParams())
    if (seq !== contextSeq) return
    const data = res.data || {}
    showUsername.value = !!data.showUsername
    counts.value = data.counts || {}
    deptTree.value = data.deptTree || []
    // 正停着的页签如果这次没有了（比如页签接口先成功、后来重试回来的人数变了），回到「全部」
    if (!tabs.value.some((/** @type {any} */ t) => t.key === tab.value)) {
      tab.value = ALL_TAB.key
      loadList(false)
    }
    contextStatus.value = 'ready'
  } catch (e) {
    if (seq !== contextSeq) return
    contextStatus.value = 'error'
  }
}

/**
 * 取候选列表。append=true 是「加载更多」接着上一页
 * @param {boolean} append
 */
const loadList = async (append) => {
  const seq = ++listSeq
  const current = append ? page.value + 1 : 1
  // 重新取的时候先把旧列表清掉：不然切页签、搜索时会先看到上一次的人，底下再跟着一行「加载中」
  if (!append) {
    rows.value = []
    hasMore.value = false
  }
  listStatus.value = append ? 'loading-more' : 'loading'
  try {
    const res = await getPickerUsers({
      ...scopeParams(),
      tab: tab.value,
      deptId: tab.value === ORG_TAB ? deptId.value || undefined : undefined,
      keyword: keyword.value.trim() || undefined,
      current,
      size: PAGE_SIZE,
    })
    if (seq !== listSeq) return
    const data = res.data || {}
    const list = data.records || []
    remember(list)
    rows.value = append ? [...rows.value, ...list] : list
    page.value = current
    hasMore.value = !!data.hasMore
    listStatus.value = 'ready'
  } catch (e) {
    if (seq !== listSeq) return
    listStatus.value = 'error'
  }
}

const reloadAll = () => {
  loadContext()
  loadList(false)
}

const resetPanel = () => {
  draft.value = [...selectedIds.value]
  activeIndex.value = -1
  page.value = 1
  rows.value = []
  hasMore.value = false
  tab.value = ALL_TAB.key
  deptId.value = null
}

const firstRootId = () => (deptTree.value.length ? deptTree.value[0].id : null)

const switchTab = (/** @type {string} */ key) => {
  if (tab.value === key) return
  tab.value = key
  activeIndex.value = -1
  // 「组织」页签默认看第一个部门
  if (key === ORG_TAB && !deptId.value) deptId.value = firstRootId()
  loadList(false)
}

const onDeptClick = (/** @type {any} */ node) => {
  if (deptId.value === node.id) return
  deptId.value = node.id
  activeIndex.value = -1
  loadList(false)
}

/** 停在防抖里的搜索立刻发出去；返回是不是真有待发的 */
const flushSearch = () => {
  if (!searchTimer) return false
  clearTimeout(searchTimer)
  searchTimer = null
  loadList(false)
  return true
}

const emitChange = (/** @type {number | number[] | null} */ value) => {
  emit('update:modelValue', value)
  emit('change', value)
  // 校验不过的时候表单项给的是一个被拒绝的 Promise, 接住(组件库自己的控件也是这么做的)
  Promise.resolve(formItem?.validate?.('change')).catch(() => {})
}

const close = () => {
  opened.value = false
}

const onRowClick = (/** @type {PickerPerson} */ p) => {
  if (!isRowEnabled(p)) {
    if (p.selectable !== false && reachedMax.value) ElMessage.warning(`最多只能选择 ${props.max} 个`)
    return
  }
  if (!props.multiple) {
    emitChange(p.id)
    recordPickerRecent([p.id]).catch(() => {})
    close()
    return
  }
  draft.value = isSelected(p.id) ? draft.value.filter((/** @type {number} */ id) => id !== p.id) : [...draft.value, p.id]
}

const confirmDraft = () => {
  const next = [...draft.value]
  emitChange(next)
  if (next.length) recordPickerRecent(next).catch(() => {})
  close()
}

const removeDraft = (/** @type {number} */ id) => {
  draft.value = draft.value.filter((/** @type {number} */ x) => x !== id)
}

const clearDraft = () => {
  draft.value = []
}

const removeOne = (/** @type {number} */ id) => {
  emitChange(selectedIds.value.filter((/** @type {number} */ x) => x !== id))
}

const clearSelection = () => {
  emitChange(props.multiple ? [] : null)
}

/** 成批取人的时候一次要一页多少（接口一页的上限） */
const BULK_PAGE_SIZE = 200
/** 正在成批取人：这几个操作先灰掉，连点由 setBulk 自己挡住（不用 disabled，见模板里的说明） */
const bulkBusy = ref(false)

/**
 * 把某一范围内的候选取齐，返回编号。列表是一页一页给的，这里一页一页取到没有下一页为止；不看搜索框里的字。
 * @param {{ tab: string, deptId?: number }} range 页签、部门
 * @returns {Promise<number[]>}
 */
const fetchAllIds = async (range) => {
  const out = []
  let current = 1
  for (;;) {
    const res = await getPickerUsers({ ...scopeParams(), ...range, current, size: BULK_PAGE_SIZE })
    const data = res.data || {}
    const list = /** @type {PickerPerson[]} */ (data.records || [])
    remember(list)
    // 不能再选的人（回显时标出来的，比如已停用）照常记下姓名，但不往草稿里加
    for (const p of list) if (p.selectable !== false) out.push(p.id)
    // 接口说还有下一页却又没给东西：就此打住，不死循环
    if (!data.hasMore || !list.length) return out
    current++
  }
}

/**
 * 【PERSON-PICKER-P4】多选时成批地改草稿（对应原来两处「组织 → 人员」复选树的「勾一个部门选中全部门」「全选」）：
 * 「组织」页签里把当前部门（含下级）的人全部选上 / 全部取消；开了 selectAll 时底部的「全选」是全部候选。
 * 只动草稿，点「确定」才发出去；选的时候受上限约束
 * @param {'dept' | 'all'} scope
 * @param {boolean} select true 是选上，false 是取消
 */
const setBulk = async (scope, select) => {
  if (bulkBusy.value) return
  bulkBusy.value = true
  try {
    const range = scope === 'dept' ? { tab: ORG_TAB, deptId: deptId.value || undefined } : { tab: ALL_TAB.key }
    const ids = await fetchAllIds(range)
    // 取的时候浮层关掉了：草稿下次打开会从已选的值重新开始，不用再动
    if (!opened.value) return
    if (select) addBulk(ids, scope)
    else removeBulk(ids, scope)
  } catch (e) {
    ElMessage.error('取人失败了，请重试')
  } finally {
    bulkBusy.value = false
  }
}

/** 成批选上：已经选过的不重复；有上限时选到上限为止，并如实提示 */
const addBulk = (/** @type {number[]} */ ids, /** @type {'dept' | 'all'} */ scope) => {
  const fresh = ids.filter((/** @type {number} */ id) => !draft.value.includes(id))
  const room = props.max > 0 ? Math.max(0, props.max - draft.value.length) : fresh.length
  const add = fresh.slice(0, room)
  draft.value = [...draft.value, ...add]
  if (room < fresh.length) ElMessage.warning(`最多只能选择 ${props.max} 个`)
  else if (add.length) ElMessage.success(`已选中 ${add.length} 人`)
  else ElMessage.info(scope === 'dept' ? '这个部门里的人都已经选上了' : '能选的人都已经选上了')
}

/** 成批取消：只去掉这次取到的范围里的人 */
const removeBulk = (/** @type {number[]} */ ids, /** @type {'dept' | 'all'} */ scope) => {
  const inScope = new Set(ids)
  const removed = draft.value.filter((/** @type {number} */ id) => inScope.has(id)).length
  draft.value = draft.value.filter((/** @type {number} */ id) => !inScope.has(id))
  if (removed) ElMessage.success(`已取消 ${removed} 人`)
  else if (scope === 'dept') ElMessage.info('这个部门里的人都没有选')
}

const enabledIndexes = computed(() => rows.value.map((p, i) => (isRowEnabled(p) ? i : -1)).filter((/** @type {number} */ i) => i >= 0))

const scrollActiveIntoView = () => {
  const id = rows.value[activeIndex.value]?.id
  nextTick(() => {
    if (id === undefined) return
    const el = document.getElementById(optionId(id))
    el?.scrollIntoView?.({ block: 'nearest' })
  })
}

const moveActive = (/** @type {number} */ step) => {
  const list = enabledIndexes.value
  if (!list.length) return
  const pos = list.indexOf(activeIndex.value)
  let next = list[Math.min(list.length - 1, Math.max(0, pos + step))]
  // 一行都没停过：往下从第一行起，往上从最后一行起
  if (pos === -1) next = step > 0 ? list[0] : list[list.length - 1]
  activeIndex.value = next
  scrollActiveIntoView()
}

const onKeydown = (/** @type {KeyboardEvent} */ e) => {
  if (e.key === 'Escape') {
    // 只关浮层。这一下不再往外传: 组件放进弹窗里用时, 组件库的弹窗在 document 上听着 Esc,
    // 传过去会把弹窗一起关掉
    e.preventDefault()
    e.stopPropagation()
    close()
    return
  }
  // 输入法正在组字时的回车是在上屏，不能当成「选中」
  if (e.isComposing || e.keyCode === 229) return
  // 焦点在页签、「清空」「确定」这些按钮上时，回车和空格交给按钮自己
  const onButton = e.target instanceof Element && !!e.target.closest('button')
  if (e.key === 'ArrowDown') {
    e.preventDefault()
    moveActive(1)
  } else if (e.key === 'ArrowUp') {
    e.preventDefault()
    moveActive(-1)
  } else if (e.key === 'Enter' && !onButton) {
    e.preventDefault()
    const p = rows.value[activeIndex.value]
    if (p) onRowClick(p)
    // 刚输入的关键字还停在防抖里：先搜出来再选，不当成「确定」
    else if (!flushSearch() && props.multiple) confirmDraft()
  }
}

const focusSearch = () => {
  nextTick(() => searchRef.value?.focus())
}

const openByKeyboard = () => {
  visible.value = true
}

/** 浮层开着、焦点还在触发框上时按 Esc(刚点开、焦点还没进搜索框, 或者按 Tab 转回了触发框): 只关浮层, 不往外传 */
const onTriggerEsc = (/** @type {KeyboardEvent} */ e) => {
  if (!opened.value) return
  e.preventDefault()
  e.stopPropagation()
  close()
}

const onPointerDown = (/** @type {Event} */ e) => {
  const target = /** @type {Node | null} */ (e.target)
  const panel = document.getElementById(panelId)
  const inTrigger = !!triggerRef.value && !!target && triggerRef.value.contains(target)
  const inPanel = !!panel && !!target && panel.contains(target)
  focusMovedAway = !inTrigger && !inPanel
  // 按在外面就当场关，不等组件库的「点击外面」再关：组件放进弹窗里时，这一下按到的可能是弹窗的遮罩或
  // 弹窗里的按钮，弹窗会跟着关。浮层必须先于弹窗关，不然组件库的焦点栈会留下一个暂停的状态，
  // 弹窗下次打开后按 Esc 关不掉
  if (focusMovedAway) close()
}

/** 焦点离开了选人控件（触发框和浮层之外，比如按 Tab 走到了后面弹窗的按钮上）：关浮层，不把焦点抢回来 */
const onFocusOut = () => {
  if (!opened.value) return
  // focusout 刚发出来的时候焦点还没挪完，等一帧再看焦点落在了哪里
  nextFrame(() => {
    const el = document.activeElement
    const panel = document.getElementById(panelId)
    const inTrigger = !!triggerRef.value && !!el && triggerRef.value.contains(el)
    const inPanel = !!panel && !!el && panel.contains(el)
    if (opened.value && !inTrigger && !inPanel) {
      focusMovedAway = true
      close()
    }
  })
}

watch(opened, (/** @type {boolean} */ open) => {
  if (open) {
    focusMovedAway = false
    document.addEventListener('pointerdown', onPointerDown, true)
    resetPanel()
    reloadAll()
    // 打开以后每帧量一次, 关掉的时候停(见 fitLoop)
    fitting = true
    nextTick(fitLoop)
    return
  }
  clearTimeout(searchTimer)
  searchTimer = null
  document.removeEventListener('pointerdown', onPointerDown, true)
  stopFit()
  keyword.value = ''
  // 键盘关掉、或者在里面选完关掉：焦点回到触发框。点外面关掉的、焦点已经走到别处的，不抢焦点
  if (!focusMovedAway) triggerRef.value?.focus()
})

watch(keyword, () => {
  activeIndex.value = -1
  if (!opened.value) return
  clearTimeout(searchTimer)
  searchTimer = setTimeout(() => {
    searchTimer = null
    loadList(false)
  }, SEARCH_DEBOUNCE_MS)
})

// 含不含本人、排除谁变了：浮层开着就重取，已经选好的人重新回显（能不能选可能变了）
watch(() => `${props.includeSelf}|${joinIds(props.excludeIds)}`, () => {
  // 已经选好的人从缓存里拿掉，下面的回显会按新的范围重新查（能不能选可能变了）
  const keep = Object.fromEntries(Object.entries(people.value).filter(([id]) => !selectedIds.value.includes(Number(id))))
  people.value = keep
  if (opened.value) reloadAll()
  ensureEcho()
})

watch(() => props.disabled, (/** @type {boolean} */ disabled) => {
  if (disabled) close()
})

watch(selectedIds, ensureEcho, { immediate: true })

onBeforeUnmount(() => {
  clearTimeout(searchTimer)
  cancelFrame(fitFrame)
  if (tagsObserver) tagsObserver.disconnect()
  stopFit()
  document.removeEventListener('pointerdown', onPointerDown, true)
})

defineExpose({
  focus: () => triggerRef.value?.focus(),
  open: openByKeyboard,
  close,
})
</script>

<style>
/* 浮层的根节点是组件库自己渲染、挂到 body 下的，这个样式块不能带 scoped */
.pp-popper.el-popover {
  padding: 0;
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-pop);
}
</style>

<style scoped>
.pp-root {
  display: inline-block;
  width: 100%;
  min-width: 0;
  vertical-align: middle;
}

/* 触发框：照输入框的样子（先把原生按钮自己的样式清掉） */
.pp-trigger {
  position: relative;
  display: flex;
  align-items: center;
  appearance: none;
  box-sizing: border-box;
  width: 100%;
  min-height: 32px;
  margin: 0;
  padding: 1px 30px 1px 11px;
  border: 1px solid var(--el-border-color, #dcdfe6);
  border-radius: var(--el-border-radius-base, 4px);
  background: var(--el-fill-color-blank, #fff);
  color: var(--el-text-color-regular, #606266);
  font-family: inherit;
  font-size: var(--el-font-size-base, 14px);
  line-height: 22px;
  text-align: left;
  cursor: pointer;
  outline: none;
  transition: border-color 0.2s;
}

/* 小号要真的 24 高(组件库的小号输入框就是 24): 内容行高 22 + 上下边框各 1, 上下内边距不能再加。
   原来上下各 1 像素, 实际 26: 第一次在真实页面里用小号(文件权限面板)时, 比旁边的小号下拉高出 2 像素 */
.pp-trigger--small { min-height: 24px; padding: 0 26px 0 7px; }
.pp-trigger--large { min-height: 40px; padding: 1px 32px 1px 13px; }

/* 触发框里放内容的那一格：占满、可以缩，文字超长时出省略号 */
.pp-single,
.pp-placeholder,
.pp-tags {
  flex: 1 1 auto;
  min-width: 0;
}

/* 悬停的边框不让过「打开」状态(鼠标还停在触发框上时, 打开也要看得出是打开的) */
.pp-trigger:not(:disabled):hover:not(.is-open) { border-color: var(--el-border-color-hover, #c0c4cc); }
.pp-trigger:not(:disabled):focus-visible,
.pp-trigger.is-open { border-color: var(--el-color-primary, #409eff); }
.pp-trigger:not(:disabled):focus-visible { box-shadow: 0 0 0 2px var(--el-color-primary-light-8, #d2dcf7); }

.pp-trigger:disabled {
  background: var(--el-disabled-bg-color, #f5f7fa);
  border-color: var(--el-disabled-border-color, #e4e7ed);
  color: var(--el-disabled-text-color, #a8abb2);
  cursor: not-allowed;
}

.pp-placeholder {
  overflow: hidden;
  color: var(--el-text-color-placeholder, #a8abb2);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pp-trigger:disabled .pp-placeholder { color: var(--el-disabled-text-color, #a8abb2); }

.pp-single {
  display: flex;
  align-items: baseline;
  min-width: 0;
}

.pp-value {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pp-meta {
  margin-left: 6px;
  overflow: hidden;
  color: var(--el-text-color-secondary, #909399);
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pp-trigger:disabled .pp-meta { display: none; }

/* 触发框里的标签只摆一行。标签不缩短（名字不截成半个），摆不下时由脚本少摆几个、多出来的并进「+N」 */
.pp-tags {
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
  gap: 4px;
  overflow: hidden;
}

/* 标签：照 el-tag 的样子 */
.pp-tag {
  display: inline-flex;
  flex: none;
  align-items: center;
  box-sizing: border-box;
  max-width: 100%;
  min-width: 0;
  height: 22px;
  padding: 0 4px 0 7px;
  border: 1px solid var(--el-color-primary-light-8, #d9ecff);
  border-radius: 4px;
  background: var(--el-color-primary-light-9, #ecf5ff);
  color: var(--el-color-primary, #409eff);
  font-size: 12px;
  line-height: 18px;
  white-space: nowrap;
}

/* 多选还没选人时的占位文字也在 .pp-tags 里 */
.pp-tags .pp-placeholder { flex: 0 1 auto; }

.pp-tag-more { padding: 0 7px; }

.pp-tag-text {
  flex: 0 1 auto;
  overflow: hidden;
  max-width: 120px;
  min-width: 0;
  text-overflow: ellipsis;
}

.pp-tag-close {
  flex: none;
  margin-left: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary, #909399);
  cursor: pointer;
  border-radius: 50%;
}

.pp-tag-close:hover { color: var(--el-text-color-regular, #606266); }

.pp-arrow,
.pp-clear {
  position: absolute;
  top: 50%;
  right: 8px;
  display: flex;
  align-items: center;
  transform: translateY(-50%);
  color: var(--el-text-color-secondary, #909399);
  font-size: 14px;
  transition: transform 0.3s, opacity 0.15s;
}

.pp-trigger:disabled .pp-arrow { color: var(--el-disabled-text-color, #a8abb2); }
.pp-arrow.is-open { transform: translateY(-50%) rotate(180deg); }

/* 清空按钮只在鼠标移上去、键盘聚焦、浮层打开时显示；它出来时箭头让位。
   两个图标画在同一个位置，清空按钮要压在箭头上面，不然点下去被箭头接走、变成打开浮层 */
.pp-clear { z-index: 1; opacity: 0; color: var(--el-text-color-placeholder, #a8abb2); cursor: pointer; pointer-events: none; }
.pp-clear:hover { color: var(--el-text-color-secondary, #909399); }
.pp-trigger.can-clear:hover .pp-clear,
.pp-trigger.can-clear:focus-visible .pp-clear,
.pp-trigger.can-clear.is-open .pp-clear { opacity: 1; pointer-events: auto; }
.pp-trigger.can-clear:hover .pp-arrow,
.pp-trigger.can-clear:focus-visible .pp-arrow,
.pp-trigger.can-clear.is-open .pp-arrow { opacity: 0; }

/* 浮层 */
.pp-panel { display: flex; flex-direction: column; }

.pp-search { padding: 10px 12px 6px; }

.pp-tabs {
  display: flex;
  align-items: center;
  gap: 2px;
  padding: 0 10px;
  border-bottom: 1px solid var(--el-border-color-lighter, #ebeef5);
}

.pp-tab {
  height: 30px;
  padding: 0 8px;
  border: none;
  border-bottom: 2px solid transparent;
  background: none;
  color: var(--el-text-color-regular, #606266);
  font-size: 13px;
  cursor: pointer;
}

.pp-tab:hover { color: var(--el-color-primary, #409eff); }

.pp-tab.is-active {
  border-bottom-color: var(--el-color-primary, #409eff);
  color: var(--el-color-primary, #409eff);
  font-weight: 600;
}

.pp-tab-count {
  display: inline-block;
  margin-left: 4px;
  padding: 0 5px;
  border-radius: 8px;
  background: var(--el-fill-color-light, #f5f7fa);
  color: var(--el-text-color-secondary, #909399);
  font-size: 12px;
  font-weight: 400;
  line-height: 16px;
}

.pp-inline-error {
  margin-left: auto;
  color: var(--el-color-danger, #f56c6c);
  font-size: 12px;
}

.pp-link {
  padding: 0 4px;
  border: none;
  background: none;
  color: var(--el-color-primary, #409eff);
  font-size: 12px;
  cursor: pointer;
}

/* 最高 320、最矮 120, 和脚本里的 BODY_MAX、BODY_MIN 一致; 窗口里放不下时由 fitPanel 按空当收窄(列表在里面滚动) */
.pp-body {
  display: flex;
  min-height: 120px;
  max-height: 320px;
}

.pp-tree-wrap {
  flex: none;
  box-sizing: border-box;
  /* 真实的部门名有三层、七八个字，再窄深层节点就要截断 */
  width: 190px;
  padding: 6px 4px;
  overflow: auto;
  border-right: 1px solid var(--el-border-color-lighter, #ebeef5);
}

.pp-tree {
  --el-tree-node-content-height: 30px;
  --el-tree-node-hover-bg-color: transparent;
  font-size: 13px;
}

.pp-tree :deep(.el-tree-node__content) { border-radius: var(--radius-sm); }
.pp-tree :deep(.el-tree-node.is-current > .el-tree-node__content) { background: var(--el-fill-color-light, #f5f7fa); color: var(--el-color-primary, #409eff); font-weight: 600; }
.pp-tree-label {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pp-list {
  position: relative;
  flex: 1;
  min-width: 0;
  padding: 4px 6px;
  overflow-y: auto;
}

/* 「组织」页签里按部门整体选的那一行：贴在列表顶上，列表滚动时不动。
   右边这一栏只有 250 像素左右宽(浮层 440 减去左边的部门树), 这一行只放得下两个按钮, 别再加文字 */
.pp-dept-tools {
  position: sticky;
  top: -4px;
  z-index: 1;
  display: flex;
  align-items: center;
  gap: 8px;
  margin: -4px -6px 4px;
  padding: 4px 10px;
  border-bottom: 1px solid var(--el-border-color-lighter, #ebeef5);
  background: var(--el-bg-color, #fff);
  font-size: 12px;
  white-space: nowrap;
}

/* 成批取人期间：变灰、鼠标点不进去，键盘和程序触发的连点由脚本挡。
   不用 disabled —— 按钮一被禁用，浏览器会把焦点从它上面拿走，组件会以为焦点走出了控件而关掉浮层 */
.is-busy {
  color: var(--el-text-color-placeholder, #a8abb2);
  cursor: progress;
  pointer-events: none;
}

/* 候选行：原生按钮，先把按钮自己的样式清掉 */
.pp-row {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  height: 34px;
  margin: 0;
  padding: 0 8px;
  border: none;
  border-radius: var(--radius-sm);
  background: none;
  color: var(--el-text-color-regular, #606266);
  font-family: inherit;
  font-size: 14px;
  text-align: left;
  cursor: pointer;
  user-select: none;
}

.pp-row.is-active { background: var(--el-fill-color-light, #f5f7fa); }
.pp-row.is-selected .pp-row-name { color: var(--el-color-primary, #409eff); font-weight: 600; }

.pp-row.is-disabled {
  color: var(--el-text-color-placeholder, #a8abb2);
  cursor: not-allowed;
}

/* 不能选的行鼠标移上去不高亮（点上去仍会提示原因） */
.pp-row.is-disabled.is-active { background: none; }

.pp-row-main { display: flex; align-items: baseline; min-width: 0; }

.pp-row-name { flex: none; }

.pp-row-meta {
  margin-left: 8px;
  overflow: hidden;
  color: var(--el-text-color-secondary, #909399);
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pp-row.is-disabled .pp-row-meta { color: var(--el-text-color-placeholder, #a8abb2); }

.pp-row-check {
  flex: none;
  margin-left: auto;
  color: var(--el-color-primary, #409eff);
  font-size: 14px;
}

.pp-box {
  display: inline-flex;
  flex: none;
  align-items: center;
  justify-content: center;
  box-sizing: border-box;
  width: 14px;
  height: 14px;
  border: 1px solid var(--el-border-color-darker, #cdd0d6);
  border-radius: 2px;
  color: #fff;
  font-size: 12px;
}

.pp-box.is-on {
  border-color: var(--el-color-primary, #409eff);
  background: var(--el-color-primary, #409eff);
}

.pp-state {
  padding: 28px 8px;
  color: var(--el-text-color-secondary, #909399);
  font-size: 13px;
  text-align: center;
}

.pp-state-error { color: var(--el-color-danger, #f56c6c); }
.pp-state-error .pp-link { font-size: 13px; }

.pp-more {
  display: block;
  width: 100%;
  height: 32px;
  border: none;
  background: none;
  color: var(--el-color-primary, #409eff);
  font-size: 13px;
  cursor: pointer;
}

.pp-more:disabled { color: var(--el-text-color-secondary, #909399); cursor: default; }

.pp-footer {
  padding: 8px 12px 10px;
  border-top: 1px solid var(--el-border-color-lighter, #ebeef5);
}

.pp-footer-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  max-height: 78px;
  margin-bottom: 8px;
  overflow-y: auto;
}

.pp-footer-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.pp-footer-count { color: var(--el-text-color-secondary, #909399); font-size: 13px; }
.pp-footer-actions { display: flex; gap: 8px; }
</style>
