<template>
  <div class="claim-records">
    <div class="page-header">
      <div>
        <h2>捞取审批记录</h2>
        <p class="page-desc">查看客户捞取申请与审批结果</p>
      </div>
      <el-button @click="router.push('/sea')"><el-icon><Back /></el-icon> 公海池</el-button>
    </div>

    <!-- KPI 卡片 -->
    <el-row :gutter="16" class="stat-cards">
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-body">
            <el-icon :size="36" color="var(--el-color-primary)"><Document /></el-icon>
            <div>
              <div class="stat-value blue">{{ kpi.total || 0 }}</div>
              <div class="stat-label">总记录</div>
            </div>
          </div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-body">
            <el-icon :size="36" color="var(--el-color-success)"><CircleCheck /></el-icon>
            <div>
              <div class="stat-value green">{{ kpi.approved || 0 }}</div>
              <div class="stat-label">已通过</div>
            </div>
          </div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-body">
            <el-icon :size="36" color="var(--el-color-danger)"><CircleClose /></el-icon>
            <div>
              <div class="stat-value red">{{ kpi.rejected || 0 }}</div>
              <div class="stat-label">已驳回</div>
            </div>
          </div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-body">
            <el-icon :size="36" color="var(--el-color-warning)"><Clock /></el-icon>
            <div>
              <div class="stat-value orange">{{ kpi.pending || 0 }}</div>
              <div class="stat-label">待审批</div>
            </div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 筛选栏 -->
    <div class="toolbar">
      <div class="toolbar-left">
        <el-date-picker v-model="query.dateFrom" type="date" value-format="YYYY-MM-DD" placeholder="开始日期" size="small" style="width: 140px" @change="search" />
        <el-date-picker v-model="query.dateTo" type="date" value-format="YYYY-MM-DD" placeholder="结束日期" size="small" style="width: 140px" @change="search" />
        <el-select v-model="query.status" placeholder="全部状态" clearable size="small" style="width: 120px" @change="search">
          <el-option label="已通过" value="approved" />
          <el-option label="已驳回" value="rejected" />
          <el-option label="待审批" value="reviewing" />
        </el-select>
        <el-input v-model="query.keyword" placeholder="搜索客户/捞取人/审批人..." clearable prefix-icon="Search" size="small" style="width: 220px" @keyup.enter="search" @clear="search" />
      </div>
    </div>

    <!-- 表格区域 -->
    <div class="table-area">
      <div class="table-wrap" ref="tableWrapRef">
      <el-table v-loading="loading" :data="records" stripe style="width: 100%" size="small" :height="tableHeight">
        <el-table-column label="申请日期" min-width="110">
          <template #default="{ row }">
            <span style="color: var(--text-muted); font-size: 12px">{{ formatDate(row.applyDate) }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="customerName" label="客户名称" min-width="180" show-overflow-tooltip />
        <el-table-column label="行业" min-width="70" align="center">
          <template #default="{ row }">
            <el-tag size="small" v-if="row.industry" type="info">{{ row.industry }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="applicantName" label="捞取人" min-width="80" align="center" />
        <el-table-column prop="approverName" label="审批人" min-width="80" align="center" />
        <el-table-column label="状态" min-width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="getStatusType(row.status)" size="small" effect="dark" round>
              {{ getStatusText(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="审批时间" min-width="110">
          <template #default="{ row }">
            <span style="color: var(--text-muted); font-size: 12px">{{ formatDate(row.approveTime) }}</span>
          </template>
        </el-table-column>
      </el-table>
      </div>

      <div class="list-pager">
        <span>{{ total > 0 ? (query.current - 1) * query.size + 1 : 0 }}-{{ Math.min(query.current * query.size, total) }}条 / 共{{ total }}条</span>
        <el-pagination v-model:current-page="query.current" v-model:page-size="query.size" :total="total" :page-sizes="pageSizes(query.size)" layout="sizes, prev, pager, next, jumper" size="small" @change="loadData" @size-change="query.current = 1" />
      </div>
    </div>
  </div>
</template>

<script setup>
import { usePermissionRefresh } from '@/composables/usePermissionRefresh'
import { ref, reactive, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { Back } from '@element-plus/icons-vue'
import { getClaimRecords } from '@/api/sea'
import { pageSizes } from '@/utils/pagination'
// 【B7/C9 2026-10-08】审批状态映射收敛到 utils/status-maps.js 唯一来源（reviewing 与审批页页签统一叫「审批中」）
import { APPROVAL_STATUS, statusOf } from '@/utils/status-maps'
// 【D6 2026-10-04】表格高度统一走共享 composable（替代本页内联的 ResizeObserver 实现）
import { useTableHeight } from './useTableHeight'

const router = useRouter()
const records = ref([])
const total = ref(0)
const kpi = ref({})
const loading = ref(false)

const query = reactive({
  current: 1,
  size: 15,
  status: '',
  dateFrom: '',
  dateTo: '',
  keyword: ''
})

const search = () => { query.current = 1; loadData() }

const loadData = async () => {
  loading.value = true
  try {
    const res = await getClaimRecords(query)
    const data = res.data || {}
    records.value = data.records || []
    total.value = data.total || 0
    kpi.value = data.stats || {}
  } catch (e) {
  } finally {
    loading.value = false
  }
}

const formatDate = (dt) => {
  if (!dt) return '—'
  return String(dt).substring(0, 16).replace('T', ' ')
}

// 【B7/C9 2026-10-08】状态文案/配色统一走 utils/status-maps.js（与审批管理页同源）
const getStatusText = (s) => statusOf(APPROVAL_STATUS, s).text
const getStatusType = (s) => statusOf(APPROVAL_STATUS, s).type

// 表格高度：动态计算可用高度，保证分页器完整显示、不被裁切
// 【D6 2026-10-04】与 sea/index.vue 共用 useTableHeight（容器实测 + ResizeObserver）
const { tableWrapRef, tableHeight } = useTableHeight()

usePermissionRefresh(loadData)
onMounted(() => {
  loadData()
})
</script>

<style scoped>
.page-header { display: flex; align-items: center; justify-content: space-between; margin-bottom: 12px; }
.page-header h2 { font-size: 18px; font-weight: 600; color: #333; }
.page-desc { color: var(--text-muted); font-size: 13px; }
.stat-cards { margin-bottom: 12px; }
.stat-card { border-radius: 8px; }
.stat-body { display: flex; align-items: center; gap: 16px; }
/* 【B6 三轮 2026-10-09】大数字唯一档 --font-num-hero(30px)，收敛 32px 游离档 */
.stat-value { font-size: var(--font-num-hero); font-weight: bold; line-height: 1.2; }
.stat-value.blue { color: var(--el-color-primary); }
.stat-value.green { color: var(--el-color-success); }
.stat-value.red { color: var(--el-color-danger); }
.stat-value.orange { color: var(--el-color-warning); }
.stat-label { color: var(--text-muted); font-size: 12px; margin-top: 4px; }
.claim-records { height: calc(100vh - 100px); display: flex; flex-direction: column; }
.toolbar { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
.toolbar-left { display: flex; gap: 8px; }
.table-area {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}
.table-wrap { flex: 1; min-height: 0; }
.table-area :deep(.el-table td.el-table__cell),
.table-area :deep(.el-table th.el-table__cell) {
  height: 40px;
  padding: 4px 0;
  box-sizing: border-box;
}
.list-pager {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 10px 16px;
  border-top: 1px solid #f0f2f5;
  background: #fafbfc;
  color: var(--text-muted);
  font-size: 12px;
  flex-shrink: 0;
}
</style>
