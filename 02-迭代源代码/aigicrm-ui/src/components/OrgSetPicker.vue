<template>
  <div class="osp">
    <el-alert type="info" :closable="false" style="margin-bottom:12px">
      勾选可访问的组织，勾选即包含其全部下级组织。
    </el-alert>
    <div v-if="flatOrgs.length" class="org-matrix">
      <div v-for="org in flatOrgs" :key="org.id" class="org-matrix-row">
        <el-checkbox
          :model-value="selected.has(org.id)"
          @change="(checked) => toggle(org.id, checked)">
          <span :style="{ paddingLeft: (org._level || 0) * 16 + 'px' }">{{ org.deptName }}</span>
        </el-checkbox>
      </div>
    </div>
    <el-empty v-else :description="loadFailed ? '组织树加载失败，请刷新后重试' : '组织树为空'" :image-size="48" />
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { getDeptTree } from '@/api/system'

/**
 * 组织集合选择器:「自定义组织」档位用的组织集合(由角色管理弹窗的组织矩阵抽出)。
 * 使用方: 权限中心「自定义组织集合 · 维护」。角色管理弹窗对同一集合只做只读回显。
 * 契约: v-model = 选中组织 ID 数组; 勾选即含下级——后端对每个组织固定写 include_children=1,
 * GET /system/roles/{id}/orgs 只回组织 ID, 没有逐组织的"是否含下级"回显通道。
 */
const props = defineProps({
  modelValue: { type: Array, default: () => [] },
})
const emit = defineEmits(['update:modelValue'])

const flatOrgs = ref([])
const loadFailed = ref(false)
const selected = computed(() => new Set((props.modelValue || []).map(Number)))

/** 递归拍平组织树并记下层级(缩进用); 不改写入参节点 */
const flatten = (nodes, level, out) => {
  for (const node of nodes || []) {
    out.push({ id: node.id, deptName: node.deptName, _level: level })
    if (node.children && node.children.length) flatten(node.children, level + 1, out)
  }
}

const toggle = (orgId, checked) => {
  const next = new Set(selected.value)
  if (checked) next.add(orgId)
  else next.delete(orgId)
  emit('update:modelValue', [...next])
}

onMounted(async () => {
  try {
    const res = await getDeptTree()
    const out = []
    flatten(res.data || [], 0, out)
    flatOrgs.value = out
  } catch (e) {
    loadFailed.value = true
  }
})
</script>

<style scoped>
.org-matrix { max-height: 320px; overflow-y: auto; border: 1px solid #e5e5e5; border-radius: var(--radius-sm); padding: 8px; }
.org-matrix-row { display: flex; align-items: center; padding: 4px 0; }
.org-matrix-row:hover { background: #f5f7fa; }
</style>
