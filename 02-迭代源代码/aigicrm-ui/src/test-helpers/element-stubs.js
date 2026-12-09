// 页面级用例共用的 Element Plus 组件替身（【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】）。
// 只保留「页面接线层可观察的行为」：按钮的文字、弹窗的插槽、表格逐行渲染单元格、输入框的占位符。
// 用法：const stubs = pageStubs({ 页面特有的替身，或要换掉的项 })；断言仍然写在各个用例里。
// 为什么要抽出来：22 个页面用例各写一份表格替身，Sonar 的重复行密度是 8.1%（门禁 3%）。
import { computed, h, inject, provide, ref } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import { PickerStub, pickerStubs } from './picker-stubs'
import { useUserStore } from '@/store/user'

/** 什么都不做、只把插槽透传出去 */
export const passThrough = { template: '<div><slot /></div>' }

/** 按钮：文字可读、可点 */
export const buttonStub = { template: '<button class="btn-stub"><slot /></button>' }

/** 弹窗：默认插槽和底部插槽都渲染出来（title 会落成属性，用 .dialog[title="…"] 找） */
export const dialogStub = { template: '<div class="dialog"><slot /><slot name="footer" /></div>' }

/** 空态：把说明文字渲染出来 */
export const emptyStub = { props: ['description'], template: '<div class="empty">{{ description }}</div>' }

/** 把树形的行（带 children）从头到尾展平；没有 children 的原样返回 */
function flattenRows(nodes) {
  const out = []
  const walk = (list) => (list || []).forEach(n => { out.push(n); walk(n.children) })
  walk(nodes)
  return out
}

/** 表格：把行集提供给列，每列自己逐行渲染单元格 */
export const tableStub = {
  props: { data: { type: Array, default: () => [] } },
  setup(/** @type {any} */ props, /** @type {any} */ ctx) {
    const rows = computed(() => flattenRows(props.data))
    provide('tableRows', rows)
    return () => h('div', { class: 'table' }, ctx.slots.default?.())
  },
}

/** 单元格内容：有插槽走插槽，否则按 prop 取字段 */
function cellContent(/** @type {any} */ props, /** @type {any} */ ctx, /** @type {any} */ row) {
  if (ctx.slots.default) return ctx.slots.default({ row })
  if (!props.prop) return ''
  return String(row[props.prop] ?? '')
}

export const columnStub = {
  props: { prop: { type: String, default: '' } },
  setup(/** @type {any} */ props, /** @type {any} */ ctx) {
    const rows = inject('tableRows', computed(() => []))
    return () => h('span', { class: 'col' }, rows.value.map(row =>
      h('span', { class: 'cell' }, cellContent(props, ctx, row))))
  },
}

/** 表单：页面保存走 formRef.validate()，替身按真实组件的应答形状暴露方法 */
export const formStub = {
  setup(/** @type {any} */ _props, /** @type {any} */ ctx) {
    ctx.expose({ validate: () => Promise.resolve(true), clearValidate: () => {} })
    return () => h('form', ctx.slots.default?.())
  },
}

/** 输入框：v-model 可写，占位符落到 data-placeholder 方便按字段找 */
export const inputStub = {
  props: { modelValue: { type: null, default: '' }, placeholder: { type: String, default: '' } },
  emits: ['update:modelValue'],
  template: `<input class="input-stub" :data-placeholder="placeholder" :value="modelValue"
    @input="$emit('update:modelValue', $event.target.value)" />`,
}

/** 可聚焦的输入框: 同 inputStub, 另外把 focus() 暴露出来 —— 测「打开后自动聚焦」这类焦点行为用(如 PersonPicker) */
export const focusableInputStub = {
  props: inputStub.props,
  emits: inputStub.emits,
  setup(/** @type {any} */ _props, /** @type {any} */ ctx) {
    const input = ref(null)
    ctx.expose({ focus: () => input.value?.focus() })
    return { input }
  },
  template: `<span class="input-wrap"><slot name="prefix" /><input ref="input" class="input-stub"
    :data-placeholder="placeholder" :value="modelValue" @input="$emit('update:modelValue', $event.target.value)" /></span>`,
}

/** 树：展平渲染节点(点节点=勾选)，并暴露 el-tree 的实例方法(页面经 ref 调用)。node-key 由页面传。
 *  点节点时另外发一个 node-click(el-tree 自己也有这个事件)：只点不勾的用法(如选人组件的组织页签)听这个 */
export const treeStub = {
  name: 'TreeStub',
  props: {
    data: { type: Array, default: () => [] },
    nodeKey: { type: String, default: 'id' },
    props: { type: Object, default: () => ({}) },
  },
  emits: ['check', 'node-click'],
  setup(/** @type {any} */ props, /** @type {any} */ ctx) {
    const checked = ref(/** @type {any} */ ([]))
    const labelKey = computed(() => props.props?.label || 'label')
    const childrenKey = computed(() => props.props?.children || 'children')
    const flat = computed(() => {
      const out = []
      const walk = (/** @type {any} */ nodes) => (nodes || []).forEach(n => { out.push(n); walk(n[childrenKey.value]) })
      walk(props.data)
      return out
    })
    const toggle = (/** @type {any} */ node) => {
      const key = node[props.nodeKey]
      checked.value = checked.value.includes(key) ? checked.value.filter(k => k !== key) : [...checked.value, key]
      ctx.emit('check', node, { checkedKeys: [...checked.value] })
      ctx.emit('node-click', node)
    }
    ctx.expose({
      getCheckedKeys: () => [...checked.value],
      setCheckedKeys: (/** @type {any} */ ks) => { checked.value = [...(ks || [])] },
    })
    return { flat, labelKey, toggle }
  },
  template: `<div class="tree-stub"><div v-for="n in flat" :key="n[nodeKey]" class="tree-node"
    :data-key="n[nodeKey]" @click="toggle(n)">{{ n[labelKey] }}</div></div>`,
}

/** 表格、按钮、弹窗、标签：带表格的页面几乎都要这几样（各用例按原来的用法自己拼，不多加别的替身） */
export const tableStubs = {
  'el-button': buttonStub,
  'el-table': tableStub,
  'el-table-column': columnStub,
  'el-tag': passThrough,
  'el-dialog': dialogStub,
}

/** 表单页常用的一组替身；页面特有的、或要换掉的，经 extra 传进来（后面的覆盖前面的） */
export function pageStubs(extra = {}) {
  return {
    ...pickerStubs,
    'el-tree-select': PickerStub,
    ...tableStubs,
    'el-form': formStub,
    'el-form-item': passThrough,
    'el-input': inputStub,
    'el-input-number': true,
    'el-switch': true,
    ...extra,
  }
}

/** 按文字找按钮（找不到返回 undefined） */
export function findButton(wrapper, text) {
  return wrapper.findAll('.btn-stub').find(b => b.text() === text)
}

/** 按占位符找下拉替身（找不到返回 undefined） */
export function findPicker(wrapper, placeholder) {
  return wrapper.findAllComponents(PickerStub).find(w => w.attributes('data-placeholder') === placeholder)
}

/** 建一个新的 store 并给当前账号发权限码（页面按钮的显隐靠它） */
export function grantPermissions(...codes) {
  setActivePinia(createPinia())
  useUserStore().permissions = new Set(codes)
}
