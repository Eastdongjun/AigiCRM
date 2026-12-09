// 页面级测试里用来代替「选人 / 下拉」控件的替身。
// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】阶段 1 会把各页面手写的 el-select + el-option
// 换成 PersonPicker 组件。这里把新旧两个名字都指到同一个替身: 页面测试只写「这个页面怎么接线」
// (数据从哪来、选了谁、确认时调什么), 控件本身的行为由 PersonPicker.spec.js 单独测。
// 换实现前后, 引用了 pickerStubs 的页面测试一行不用改。
//
// 用法:
//   mount(Page, { global: { stubs: { ...pickerStubs, 'el-button': … } } })
//   const picker = wrapper.findComponent(PickerStub)      // 或按 placeholder 找: wrapper.find('[data-placeholder="选择用户..."]')
//   picker.vm.$emit('update:modelValue', [21, 23])        // 相当于用户选了两个人

/** 下拉 / 选人控件的替身: 渲染插槽, 把 modelValue 写到 data-value 上方便断言 */
export const PickerStub = {
  name: 'PickerStub',
  props: {
    modelValue: { type: null, default: undefined },
    placeholder: { type: String, default: '' },
    multiple: { type: Boolean, default: false },
    disabled: { type: Boolean, default: false },
    filterable: { type: Boolean, default: false },
    // 【P4】组件的参数在这里也声明了, 页面测试可以断言页面传了什么(含不含本人、排除谁、最多几个)
    includeSelf: { type: Boolean, default: false },
    excludeIds: { type: Array, default: () => [] },
    max: { type: Number, default: 0 },
    clearable: { type: Boolean, default: false },
    size: { type: String, default: 'default' },
    // 【P4】底部带不带「全选」
    selectAll: { type: Boolean, default: false },
  },
  emits: ['update:modelValue', 'change'],
  template: '<div class="el-stub el-picker" :data-placeholder="placeholder" :data-multiple="multiple ? \'\' : null" :data-value="JSON.stringify(modelValue ?? null)"><slot /></div>',
}

/** 选项的替身: 一行文字一个类名, 值写到 data-value 上 */
export const OptionStub = {
  name: 'OptionStub',
  props: {
    label: { type: [String, Number], default: '' },
    value: { type: null, default: undefined },
    disabled: { type: Boolean, default: false },
  },
  template: '<div class="opt" :data-value="typeof value === \'object\' ? JSON.stringify(value) : value" :data-disabled="disabled ? \'\' : null">{{ label }}</div>',
}

/** 挂载页面时展开进 global.stubs。新旧两个控件名都指向同一个替身。 */
export const pickerStubs = {
  'el-select': PickerStub,
  'el-option': OptionStub,
  // 阶段 1 之后的控件名(script setup 组件按文件名注册), 现在先登记着, 换实现时不用回来改测试
  PersonPicker: PickerStub,
}

/** 相当于用户在下拉里选了值: 走 v-model 的 update:modelValue */
export function pick(picker, value) {
  picker.vm.$emit('update:modelValue', value)
}
