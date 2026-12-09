<template>
  <el-tree-select
    :model-value="modelValue"
    :data="data"
    node-key="id"
    :props="ORG_TREE_PROPS"
    check-strictly
    :clearable="clearable"
    @update:model-value="onUpdate"
  />
</template>

<script setup>
// 【通用组件抽取合并计划 · 阶段 1b，2026-12-10】组织树下拉。
// 各个页面原来各写一份 el-tree-select，字段映射有的写全、有的漏了「节点值」那一项。这里把组织树的约定收到一处：
// 节点值取 id、名称取 deptName、子节点取 children、父子不联动（选谁就是谁）。
// 其余的用法（占位文字、能不能筛选、单选还是多选、尺寸、宽度、change 事件）由使用方照常写在标签上，原样透传。
// 数据也由使用方传：各处的组织树范围不一样（全量、客户数据范围内、固定名单），组件自己不取数。
defineOptions({ name: 'OrgTreeSelect' })

defineProps({
  /** 选中的组织 ID；多选时是 ID 数组 */
  modelValue: { type: null, default: undefined },
  /** 组织树，节点有 id、deptName、children */
  data: { type: Array, default: () => [] },
  /** 右侧的清空按钮，默认有；必填的地方写 :clearable="false" */
  clearable: { type: Boolean, default: true },
  // 下面三项只是占位：组织树的约定由组件定，页面写了也不生效。
  // （不占位的话，它们会作为属性落到里面的下拉上，把约定盖掉。）
  props: { type: Object, default: undefined },
  nodeKey: { type: String, default: undefined },
  checkStrictly: { type: Boolean, default: undefined },
})

// change 不在这里声明：页面写的 @change 作为属性直接落到里面的 el-tree-select 上，只触发一次
const emit = defineEmits(['update:modelValue'])

/** 组织树的字段映射 */
const ORG_TREE_PROPS = Object.freeze({ label: 'deptName', value: 'id', children: 'children' })

const onUpdate = (/** @type {any} */ value) => emit('update:modelValue', value)
</script>
