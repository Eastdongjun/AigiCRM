<template>
  <div class="log-panel">
    <div class="log-write" v-if="!readonly">
      <el-input v-model="newLog" type="textarea" :rows="3" placeholder="输入跟进记录..." resize="vertical" />
      <!-- 【PR-10】跟进日志生成任务:明确承诺形成待办(总册口径);
           【体检 P1 2026-10-12】按 task:manage 门控(POST /api/task 要求该权限, 行政05等可写跟进
           但无任务权限的角色勾选后"日志已保存+任务创建403"部分成功) -->
      <div class="task-gen" v-if="newLog.trim() && canCreateTask">
        <el-checkbox v-model="generateTask" size="small">生成下一步任务</el-checkbox>
        <template v-if="generateTask">
          <el-input v-model="taskTitle" placeholder="任务标题(如:提交选型方案)" size="small" style="width:220px" />
          <el-date-picker v-model="taskDueDate" type="date" placeholder="截止时间" size="small"
            value-format="YYYY-MM-DD" :disabled-date="isBeforeToday" style="width:150px" />
        </template>
      </div>
      <div class="log-submit">
        <el-button type="primary" size="small" @click="handleSubmit" :loading="submitting">
          <el-icon><Promotion /></el-icon> 记录
        </el-button>
      </div>
    </div>
    <div class="timeline" v-if="logs.length">
      <div v-for="log in logs" :key="log.id" class="timeline-item">
        <div class="tl-dot"></div>
        <div class="tl-card">
          <div class="tl-text">{{ log.content }}</div>
          <div class="tl-meta"><span class="tl-user">{{ log.userName }}</span><span class="tl-time">{{ log.createdAt }}</span></div>
        </div>
      </div>
    </div>
    <div v-else class="empty-text">暂无跟进记录</div>
  </div>
</template>

<script setup>
import { ref, computed } from 'vue'
import { ElMessage } from 'element-plus'
import { injectCustomerDetail } from '@/composables/useCustomerDetail'
import { useUserStore } from '@/store/user'

const { readonly, newLog, logs, submitLog } = injectCustomerDetail()
const userStore = useUserStore()

// 【体检 P1 2026-10-12】POST /api/task 挂 task:manage(仅 admin/0/06), 无权限角色隐藏勾选项
// 防"日志已落库+任务创建 403"的部分成功
const canCreateTask = computed(() => userStore.hasPermission('task:manage'))

// 【PR-10】任务生成状态
const generateTask = ref(false)
const taskTitle = ref('')
const taskDueDate = ref('')
const submitting = ref(false)

// 【CUSTOMER-LOG-TASK-TX-DELTA-20261216】选择器给的是那一天的 0 点。原来写 d < new Date()，拿 0 点和「此刻」比，
// 今天整天都被禁掉了——后端只拒「早于今天」，小程序的选择器也是从今天起
const isBeforeToday = (d) => {
  const t = new Date()
  t.setHours(0, 0, 0, 0)
  return d.getTime() < t.getTime()
}

const handleSubmit = async () => {
  if (!newLog.value.trim() || submitting.value) return
  // 填到一半「任务管理」码被收回：勾选框会跟着消失，这里就只当没勾——否则带着任务提交会被后端拒，
  // 而用户已经看不到勾选框、没法取消
  const wantsTask = canCreateTask.value && generateTask.value
  if (wantsTask && !taskTitle.value.trim()) {
    ElMessage.warning('请填写任务标题')
    return
  }
  submitting.value = true
  try {
    // 【CUSTOMER-LOG-TASK-TX-DELTA-20261216 · DEC-AIGICRM-036】勾了「生成下一步任务」: 日志和任务一次请求, 后端在同一事务里落库。
    // 原来是先 submitLog 再另发一次 createTask, 第二步失败被当时的 catch 吞掉——日志已经入库、输入框已经清空, 没有「任务没建成」的提示。
    // 现在任一步失败都整单不落: 日志内容、任务标题、计划时间都留在表单里, 提示一次(submitLog 里弹), 重试不会重复写日志
    const withTask = wantsTask && taskTitle.value.trim()
    const saved = await submitLog(withTask
      ? { title: taskTitle.value.trim(), dueDate: taskDueDate.value || undefined }
      : undefined)
    if (!saved) return
    // 重置任务表单
    generateTask.value = false
    taskTitle.value = ''
    taskDueDate.value = ''
  } finally { submitting.value = false }
}
</script>

<style scoped>
.log-panel { }
.log-write { margin-bottom:16px }
.log-submit { display:flex; justify-content:flex-end; margin-top:8px }
.task-gen { display:flex; gap:8px; align-items:center; margin-top:8px; flex-wrap:wrap }
.timeline { padding-left:8px }
.timeline-item { position:relative; padding:0 0 18px 24px }
.tl-dot { position:absolute; left:-2px; top:8px; width:10px; height:10px; border-radius:50%; background:var(--el-color-primary); border:2px solid #fff; box-shadow:0 0 0 2px var(--el-color-primary) }
.timeline-item::before { content:''; position:absolute; left:2px; top:18px; bottom:0; width:2px; background:#e8e8e8 }
.timeline-item:last-child::before { display:none }
.tl-card { background:#fafbfc; border-radius:8px; padding:14px 16px; border:1px solid #f0f1f3 }
.tl-text { font-size:14px; color:#333; line-height:1.6; margin-bottom:6px }
.tl-meta { display:flex; gap:16px; font-size:12px }.tl-user { color:var(--el-color-primary) }.tl-time { color: var(--text-muted) }
.empty-text { color: var(--text-placeholder); text-align:center; padding:24px 0; font-size:13px }
</style>
