<template>
  <el-dialog v-model="shareDialogVisible" title="分享文件" width="450px">
    <p style="margin-bottom:12px;color: var(--text-muted);font-size:13px">
      分享 <b>{{ shareFileTarget?.fileName }}</b> 给其他用户（只读权限）
    </p>
    <!-- 【PERSON-PICKER-DELTA-20261208 P4】候选人、搜索在统一选人接口和组件里；分享给「其他」用户，所以不含本人 -->
    <PersonPicker v-model="shareUserIds" multiple placeholder="选择用户..." />
    <template #footer>
      <el-button @click="shareDialogVisible = false">取消</el-button>
      <el-button type="primary" @click="confirmShare">确认分享</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { shareFile } from '@/api/file'
import PersonPicker from '@/components/PersonPicker.vue'
import { injectFilePage } from '@/composables/useFilePage'

const { shareDialogVisible, shareFileTarget, loadTabCounts } = injectFilePage()
const shareUserIds = ref([])

// 打开时清空已选（【P4】候选人不再由页面取）
watch(shareDialogVisible, (v) => {
  if (v) shareUserIds.value = []
})

const confirmShare = async () => {
  if (!shareUserIds.value.length) return
  try {
    await shareFile(shareFileTarget.value.id, shareUserIds.value)
    ElMessage.success('文件已分享')
    shareDialogVisible.value = false
    loadTabCounts()
  } catch (e) {}
}
</script>
