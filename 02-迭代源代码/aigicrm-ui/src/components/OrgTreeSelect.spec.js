import { describe, it, expect, vi } from 'vitest'
import { h } from 'vue'
import { mount } from '@vue/test-utils'
import OrgTreeSelect from './OrgTreeSelect.vue'

// 【通用组件抽取合并计划 · 阶段 1b，2026-12-10】组织树下拉的用例。
// 12 个页面换用它的时候页面用例一行不改（那里的 el-tree-select 替身照样接得到）；这里只管组件自己的约定：
// 组织树的字段映射收在一处、v-model 和 change 照常通到页面、其余用法原样透传。

/** 里面的下拉的替身：记下收到的属性。模拟用户选值时对着它 $emit（和页面用例对下拉替身的做法一样） */
const TreeSelectStub = {
  name: 'TreeSelectStub',
  inheritAttrs: false,
  props: {
    modelValue: { type: null, default: undefined },
    data: { type: Array, default: () => [] },
    clearable: { type: Boolean, default: undefined },
    nodeKey: { type: String, default: undefined },
    props: { type: Object, default: undefined },
    checkStrictly: { type: Boolean, default: undefined },
    placeholder: { type: String, default: undefined },
    filterable: { type: Boolean, default: undefined },
    multiple: { type: Boolean, default: undefined },
    showCheckbox: { type: Boolean, default: undefined },
    collapseTags: { type: Boolean, default: undefined },
    collapseTagsTooltip: { type: Boolean, default: undefined },
    defaultExpandAll: { type: Boolean, default: undefined },
    renderAfterExpand: { type: Boolean, default: undefined },
    size: { type: String, default: undefined },
  },
  emits: ['update:modelValue', 'change'],
  setup(/** @type {any} */ _props, /** @type {any} */ ctx) {
    return () => h('div', { class: 'ts-stub', ...ctx.attrs })
  },
}

const ORG_TREE = [{ id: 1, deptName: '总部', children: [{ id: 2, deptName: '华东大区', children: [] }] }]
const ORG_TREE_PROPS = { label: 'deptName', value: 'id', children: 'children' }

const mountIt = (/** @type {Record<string, any>} */ bindings = {}) =>
  mount(OrgTreeSelect, { props: bindings, global: { stubs: { 'el-tree-select': TreeSelectStub } } })

/** 挂好之后里面的替身（写成 any：断言的是它收到的属性和它发出来的事件，不用组件的类型） */
const innerOf = (/** @type {any} */ wrapper) => /** @type {any} */ (wrapper.findComponent(TreeSelectStub))

describe('OrgTreeSelect（组织树下拉）', () => {
  it('组织树的约定收在一处：节点值取 id、名称取 deptName、子节点取 children、父子不联动', () => {
    const inner = innerOf(mountIt())
    expect(inner.props('nodeKey')).toBe('id')
    expect(inner.props('props')).toEqual(ORG_TREE_PROPS)
    expect(inner.props('checkStrictly')).toBe(true)
  })

  it('默认带清空按钮，必填的地方可以关掉', () => {
    /** @type {Array<[Record<string, any>, boolean]>} */
    const cases = [
      [{}, true],
      [{ clearable: false }, false],
      [{ clearable: true }, true],
    ]
    for (const [bindings, expected] of cases) {
      expect(innerOf(mountIt(bindings)).props('clearable'), JSON.stringify(bindings)).toBe(expected)
    }
  })

  it('数据原样交给里面的下拉，不复制、不改（外面加了节点，里面跟着多）；没传就是空树', () => {
    /** @type {Array<{ id: number, deptName: string, children: any[] }>} */
    const tree = [{ id: 1, deptName: '总部', children: [] }]
    const inner = innerOf(mountIt({ data: tree }))
    tree[0].children.push({ id: 2, deptName: '华东大区' })
    expect(inner.props('data')).toEqual([{ id: 1, deptName: '总部', children: [{ id: 2, deptName: '华东大区' }] }])
    expect(innerOf(mountIt()).props('data')).toEqual([])
  })

  it('选了值：通过 v-model 报给页面，单选是 ID、多选是 ID 数组，清空也原样报', () => {
    /** @type {any[]} */
    const picks = [3, [3, 5], '', null, undefined]
    for (const picked of picks) {
      const wrapper = mountIt()
      innerOf(wrapper).vm.$emit('update:modelValue', picked)
      expect(wrapper.emitted('update:modelValue'), `选了 ${JSON.stringify(picked)}`).toEqual([[picked]])
    }
  })

  it('页面的 @change 只触发一次，带的就是下拉给的值', () => {
    const onChange = vi.fn()
    const wrapper = mountIt({ onChange })
    innerOf(wrapper).vm.$emit('change', 9)
    expect(onChange).toHaveBeenCalledExactlyOnceWith(9)
    expect(wrapper.emitted('change')).toBeUndefined()
  })

  it('标签上写的其余用法原样透传（占位、筛选、多选、复选框、折叠标签、展开、渲染时机、尺寸、类名、宽度）', () => {
    const inner = innerOf(mountIt({
      placeholder: '选择部门（含全部子部门）',
      filterable: true,
      multiple: true,
      showCheckbox: true,
      collapseTags: true,
      collapseTagsTooltip: true,
      defaultExpandAll: true,
      renderAfterExpand: false,
      size: 'small',
      class: 'f-dept',
      style: 'width: 180px',
    }))
    expect(inner.props()).toMatchObject({
      placeholder: '选择部门（含全部子部门）',
      filterable: true,
      multiple: true,
      showCheckbox: true,
      collapseTags: true,
      collapseTagsTooltip: true,
      defaultExpandAll: true,
      renderAfterExpand: false,
      size: 'small',
    })
    expect(inner.attributes('class')).toBe('f-dept')
    expect(inner.attributes('style')).toContain('width: 180px')
  })

  it('组织树的约定不从外面改：页面写了 props / node-key / check-strictly 也不生效', () => {
    const wrong = [
      { props: { label: 'categoryName' } },
      { nodeKey: 'code' },
      { 'node-key': 'code' },
      { checkStrictly: false },
      { 'check-strictly': false },
    ]
    for (const bindings of wrong) {
      const inner = innerOf(mountIt(/** @type {Record<string, any>} */ (bindings)))
      const wrote = Object.keys(bindings)[0]
      expect(inner.props('nodeKey'), wrote).toBe('id')
      expect(inner.props('props'), wrote).toEqual(ORG_TREE_PROPS)
      expect(inner.props('checkStrictly'), wrote).toBe(true)
    }
  })

  it('挂载时 Vue 不报警告：属性和事件都落到了里面的下拉上，没有丢掉的', () => {
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => {})
    try {
      mountIt({ modelValue: 1, data: ORG_TREE, placeholder: '选部门', class: 'c', style: 'width: 1px', onChange: () => {} })
      expect(warn).not.toHaveBeenCalled()
    } finally {
      warn.mockRestore()
    }
  })
})
