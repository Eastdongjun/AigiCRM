import { describe, it, expect, vi } from 'vitest'
import { h } from 'vue'
import { mount } from '@vue/test-utils'
import CrudDialog from './CrudDialog.vue'
import { dialogStub } from '@/test-helpers/element-stubs'

// 【PAGE-SKELETON-PROTABLE-CRUDDIALOG-DELTA-20261212 · 批 0，2026-12-12】带「取消 / 保存」底栏的表单弹窗的用例。
// 页面换用它的时候页面用例一行不改（弹窗替身照旧把底栏插槽画出来、按钮替身照旧是 .btn-stub）；这里只管组件自己的约定：
// 底栏固定「取消 + 一个主按钮」、文字 / 类型 / 保存中可以换、点取消关掉、点保存只告诉页面；弹窗的属性原样交给 el-dialog；
// 底栏外面包不包一层 div 照页面原来的样子。组件在真实浏览器里的样子是在仓外的样例页上对着旧写法比过的，经过见运行记录。

/** 按钮的替身：文字可读、可点，另外把 type / loading 记成 data- 属性。
 *  type 不能原样落到 <button> 上——浏览器只认 submit / reset / button 三个值，别的会被改回 submit。
 *  不声明 click 事件：页面写的 @click 留在属性里，原样落到 <button> 上才点得动 */
const ButtonStub = {
  inheritAttrs: false,
  props: { type: { type: String, default: undefined }, loading: { type: Boolean, default: undefined } },
  setup(/** @type {any} */ props, /** @type {any} */ ctx) {
    return () => h('button', { class: 'btn-stub', 'data-type': props.type, 'data-loading': String(!!props.loading), ...ctx.attrs },
      ctx.slots.default?.())
  },
}

const stubs = () => ({ 'el-dialog': dialogStub, 'el-button': ButtonStub })

const mountIt = (/** @type {Record<string, any>} */ options = {}) =>
  mount(CrudDialog, { props: { modelValue: true }, ...options, global: { stubs: stubs(), ...options.global } })

/** 底栏里的按钮，按文字 */
const buttonsOf = (/** @type {any} */ wrapper) => wrapper.findAll('.dialog button.btn-stub')

describe('CrudDialog（带取消 / 保存底栏的表单弹窗）', () => {
  it('默认底栏是「取消」和一个 primary 的「保存」', () => {
    const buttons = buttonsOf(mountIt())

    expect(buttons.map(b => b.text())).toEqual(['取消', '保存'])
    expect(buttons[0].attributes('data-type')).toBeUndefined()
    expect(buttons[1].attributes('data-type')).toBe('primary')
    expect(buttons[1].attributes('data-loading')).toBe('false')
  })

  it('点取消：关掉弹窗，另外告诉页面一声；点保存：只告诉页面，关不关由页面定', async () => {
    const wrapper = mountIt({ props: { 'onUpdate:modelValue': vi.fn(), onCancel: vi.fn(), onConfirm: vi.fn() } })
    const buttons = buttonsOf(wrapper)

    await buttons[0].trigger('click')
    expect(wrapper.emitted('update:modelValue')).toEqual([[false]])
    expect(wrapper.emitted('cancel')).toHaveLength(1)

    await buttons[1].trigger('click')
    expect(wrapper.emitted('confirm')).toHaveLength(1)
    expect(wrapper.emitted('update:modelValue')).toHaveLength(1)  // 保存不会自己把弹窗关掉
  })

  it('主按钮的文字、类型可以换；可以「保存中」、可以禁用；另一个按钮可以不显示', () => {
    const wrapper = mountIt({ props: { confirmText: '确认释放', confirmType: 'warning', loading: true, confirmDisabled: true, cancelText: '' } })

    const buttons = buttonsOf(wrapper)
    expect(buttons.map(b => b.text())).toEqual(['确认释放'])
    expect(buttons[0].attributes('data-type')).toBe('warning')
    expect(buttons[0].attributes('data-loading')).toBe('true')
    expect(buttons[0].attributes('disabled')).toBe('')
  })

  it('另一个按钮的文字也可以换', () => {
    expect(buttonsOf(mountIt({ props: { cancelText: '关闭' } })).map(b => b.text())).toEqual(['关闭', '保存'])
  })

  it('两个按钮的尺寸可以换；不给就是组件库自己的默认尺寸', () => {
    expect(buttonsOf(mountIt({ props: { buttonSize: 'small' } })).map(b => b.attributes('size'))).toEqual(['small', 'small'])
    expect(buttonsOf(mountIt()).map(b => b.attributes('size'))).toEqual([undefined, undefined])
  })

  it('弹窗的属性原样交给 el-dialog，事件照常通到页面；点右上角的叉关掉时页面照常收到', () => {
    const onClose = vi.fn()
    const wrapper = mountIt({ attrs: { width: '440px', title: '转交审批节点', closeOnClickModal: false, onClose } })

    const dialog = wrapper.find('.dialog')
    expect(dialog.attributes('width')).toBe('440px')
    expect(dialog.attributes('title')).toBe('转交审批节点')
    expect(dialog.attributes('closeonclickmodal')).toBe('false')
    wrapper.findComponent(dialogStub).vm.$emit('update:modelValue', false)
    wrapper.findComponent(dialogStub).vm.$emit('close')
    expect(wrapper.emitted('update:modelValue')).toEqual([[false]])
    expect(onClose).toHaveBeenCalled()
  })

  it('开 / 关照页面给的：页面说关着就是关着的', () => {
    expect(mountIt().find('.dialog').attributes('model-value')).toBe('true')
    expect(mountIt({ props: { modelValue: false } }).find('.dialog').attributes('model-value')).toBe('false')
  })

  it('表单照旧写在里面', () => {
    const wrapper = mountIt({ slots: { default: () => h('form', { class: 'the-form' }) } })

    expect(wrapper.find('.dialog .the-form').exists()).toBe(true)
  })

  it('底栏外面包不包一层 div 照页面原来的样子：给了类名就包，不给就不包', () => {
    expect(mountIt().find('.dialog-footer').exists()).toBe(false)
    expect(buttonsOf(mountIt())[0].element.parentElement?.className).toBe('dialog')  // 按钮直接在弹窗替身的底栏插槽里

    const wrapped = mountIt({ props: { footerClass: 'dialog-footer' } })
    expect(wrapped.findAll('.dialog-footer .btn-stub').map(b => b.text())).toEqual(['取消', '保存'])
  })

  it('底栏前面还可以放别的按钮（例如「清空全部」），排在取消前面', () => {
    const wrapper = mountIt({ slots: { 'footer-prefix': () => h('button', { class: 'btn-stub' }, '清空全部') } })

    expect(buttonsOf(wrapper).map(b => b.text())).toEqual(['清空全部', '取消', '保存'])
  })

  it('页面用 scoped 样式时：底栏那一层和两个按钮照旧带着页面的 data-v-… 属性（页面里直接写的时候它们带着，不能丢）', () => {
    const page = { __scopeId: 'data-v-page', render: () => h(CrudDialog, { modelValue: true, footerClass: 'dialog-footer' }) }
    const wrapper = mount(page, { global: { stubs: stubs() } })

    expect(wrapper.find('.dialog-footer').attributes('data-v-page')).toBe('')
    expect(buttonsOf(wrapper).map(b => b.attributes('data-v-page'))).toEqual(['', ''])
  })
})
