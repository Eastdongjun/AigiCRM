<template>
  <el-dialog v-bind="$attrs" :model-value="modelValue" @update:model-value="onToggle">
    <slot />
    <template #footer>
      <div v-if="footerClass" v-bind="ownerScope" :class="footerClass">
        <slot name="footer-prefix" />
        <el-button v-if="cancelText" v-bind="ownerScope" :size="buttonSize" @click="onCancel">{{ cancelText }}</el-button>
        <el-button v-bind="ownerScope" :type="confirmType" :size="buttonSize" :loading="loading" :disabled="confirmDisabled"
          @click="emit('confirm')">{{ confirmText }}</el-button>
      </div>
      <template v-else>
        <slot name="footer-prefix" />
        <el-button v-if="cancelText" v-bind="ownerScope" :size="buttonSize" @click="onCancel">{{ cancelText }}</el-button>
        <el-button v-bind="ownerScope" :type="confirmType" :size="buttonSize" :loading="loading" :disabled="confirmDisabled"
          @click="emit('confirm')">{{ confirmText }}</el-button>
      </template>
    </template>
  </el-dialog>
</template>

<script setup>
// 【PAGE-SKELETON-PROTABLE-CRUDDIALOG-DELTA-20261212 · 批 0】带「取消 / 保存」底栏的表单弹窗。页面骨架三样里的「弹窗」那一处的公共写法。
// 只做外面这一层：弹窗的属性原样交给 el-dialog（宽度、标题、点遮罩关不关、各类事件都还是页面写）；表单本身还是页面写——
// 各页的校验规则不同，这里不包 el-form、也不替页面保存。底栏固定是「取消 + 一个主按钮」，按钮的文字、类型、是否保存中由页面给。
// 外观默认不动：以前底栏外面包了 div 的页面用 footer-class 把那个类名传进来，没包的就什么都不传——换前换后要逐像素一样。
// 底栏里排在按钮前面的东西（一行说明、「已选 N 人」、「上一步」这种按钮）写进 #footer-prefix 插槽。
// 页面 scoped 样式的标记会加到底栏那一层和两个按钮上（为什么这么做见 useOwnerScope）：页面里直接写的时候它们带着，换成组件后不能丢。

import { useOwnerScope } from '@/composables/useOwnerScope'

defineOptions({ name: 'CrudDialog', inheritAttrs: false })

defineProps({
  modelValue: { type: Boolean, default: false },
  /** 主按钮的文字 */
  confirmText: { type: String, default: '保存' },
  /** 另一个按钮的文字；给了空串就不显示这个按钮 */
  cancelText: { type: String, default: '取消' },
  /** 主按钮的类型（primary / warning / danger / success） */
  confirmType: { type: String, default: 'primary' },
  /** 主按钮是不是「保存中」 */
  loading: { type: Boolean, default: false },
  confirmDisabled: { type: Boolean, default: false },
  /** 两个按钮的尺寸；不给就是默认尺寸 */
  buttonSize: { type: String, default: undefined },
  /** 底栏外面包不包一层 div：给了类名就包，没给就不包（照页面原来的样子） */
  footerClass: { type: String, default: undefined },
})
const emit = defineEmits(['update:modelValue', 'cancel', 'confirm'])
const ownerScope = useOwnerScope()

// 页面上写的 width、title、close-on-click-modal、@close 等都经 $attrs 原样交给 el-dialog
const onToggle = (/** @type {boolean} */ open) => emit('update:modelValue', open)
const onCancel = () => {
  emit('update:modelValue', false)
  emit('cancel')
}
</script>
