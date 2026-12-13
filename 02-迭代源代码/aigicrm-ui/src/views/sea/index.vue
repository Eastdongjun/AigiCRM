<template>
  <div class="sea-page">
    <!-- 头部 -->
    <div class="sea-hero">
      <div class="sea-hero-left">
        <h1>公海池</h1>
        <div class="sea-hero-sub">
          {{ currentPool ? `${currentPool.poolName} · ${currentPool.regionNames || '全部区域'}` : `可见公海池 ${pools.length} 个` }}
        </div>
      </div>
      <div class="sea-hero-right">
        <el-select v-model="selectedPool" placeholder="选择公海池" clearable style="width:240px" @change="search">
          <el-option v-for="p in pools" :key="p.id" :label="`${p.poolName} (${p.regionNames || ''})`" :value="p.id" />
        </el-select>
        <el-button @click="router.push('/sea/records')"><el-icon><Tickets /></el-icon> 捞取记录</el-button>
        <el-button v-if="canImport" type="primary" @click="showImportDialog=true"><el-icon><Upload /></el-icon> 批量导入</el-button>
        <!-- 【SEA-EXPORT-DELTA-20261201】公海列表导出(sea:export 新码, 导出所见即所得+明细 4 页签) -->
        <el-button v-if="canExport" @click="handleExport"><el-icon><Download /></el-icon> 导出</el-button>
      </div>
    </div>

    <!-- 统计 · 深蓝条（【C9 二轮 2026-10-08】收口为全局 MetricStrip 组件，与客户列表/审批管理同源） -->
    <MetricStrip
      :metrics="stripMetrics"
      :tip="`${currentPool ? currentPool.poolName : '全部公海池'} · ${currentPool ? (currentPool.regionNames || '全部区域') : pools.length + ' 个池'}`"
    />

    <!-- 筛选栏 -->
    <div class="sea-filter">
      <div class="sea-status-tabs">
        <span :class="['sea-tab',{active:statusFilter===''}]" @click="setStatus('')">全部</span>
        <span :class="['sea-tab',{active:statusFilter==='available'}]" @click="setStatus('available')">待捞取</span>
        <span :class="['sea-tab',{active:statusFilter==='pending_approval'}]" @click="setStatus('pending_approval')">审批中</span>
        <span :class="['sea-tab',{active:statusFilter==='claimed'}]" @click="setStatus('claimed')">已捞取</span>
      </div>
      <div class="sea-filters">
        <OrgTreeSelect
          v-model="query.deptId"
          :data="deptTree"
          placeholder="选择部门（含全部子部门）"
          class="f-dept"
          @change="search"
        />
        <el-select v-model="query.industry" placeholder="全行业" clearable class="f-sel" @change="search">
          <el-option v-for="i in industryOptions" :key="i" :label="i" :value="i" />
        </el-select>
        <el-select v-model="query.enterReason" placeholder="全部原因" clearable class="f-sel" @change="search">
          <el-option label="保护期满" value="保护期满" />
          <el-option label="放弃客户" value="放弃客户" />
          <el-option label="离职交接" value="离职交接" />
        </el-select>
        <el-input v-model="query.keyword" placeholder="搜索客户名称..." clearable prefix-icon="Search" class="f-kw" @keyup.enter="search" />
        <el-button :disabled="!hasFilters" @click="resetFilters">重置</el-button>
      </div>
    </div>

    <div v-if="hasFilters" class="filter-summary">
      <span>当前筛选</span>
      <el-tag v-if="statusFilter" size="small" closable @close="setStatus('')">{{ getStatusText(statusFilter) }}</el-tag>
      <el-tag v-if="currentPool" size="small" closable @close="clearPool">{{ currentPool.poolName }}</el-tag>
      <el-tag v-if="query.industry" size="small" closable @close="query.industry=''; search()">{{ query.industry }}</el-tag>
      <el-tag v-if="query.enterReason" size="small" closable @close="query.enterReason=''; search()">{{ getReasonText(query.enterReason) }}</el-tag>
      <el-tag v-if="query.keyword" size="small" closable @close="query.keyword=''; search()">{{ query.keyword }}</el-tag>
    </div>

    <!-- 表格 -->
    <!-- 【PAGE-SKELETON-PROTABLE-CRUDDIALOG-DELTA-20261212 · 第八节 · 2026-12-13】表格和分页条一起交给 ProTable（撑满摆法）：
         装表格的这一层是纵向排的 flex，表格占掉分页条以外的全部高度，不再拿脚本量；底栏的类名、里面的文字照旧 -->
    <div class="sea-table-wrap">
      <div class="sea-table-inner">
        <ProTable
          v-model:current-page="query.current"
          v-model:page-size="query.size"
          :total="total"
          :page-sizes="pageSizes(query.size)"
          layout="sizes, prev, pager, next, jumper"
          fill
          class="sea-table"
          :loading="listLoading"
          :data="tableData"
          stripe
          size="small"
          :empty-text="emptyTableText"
          pager-wrap-class="sea-pager"
          @change="loadData"
        >
          <el-table-column prop="customerCode" label="编号" width="140" />
          <el-table-column label="客户名称" min-width="180" show-overflow-tooltip>
            <template #default="{row}">
              <a class="sea-link" @click.stop="$router.push(`/customer/detail/${row.customerId}?from=sea`)">{{ row.customerName }}</a>
            </template>
          </el-table-column>
          <el-table-column label="行业" width="90">
            <template #default="{row}"><el-tag size="small" v-if="row.industry">{{ row.industry }}</el-tag></template>
          </el-table-column>
          <el-table-column prop="region" label="办事处" width="100" />
          <el-table-column prop="originalOwnerName" label="原负责人" width="90" />
          <el-table-column label="进入时间" width="100">
            <template #default="{row}">{{ row.enterDate?.substring(0,10) }}</template>
          </el-table-column>
          <el-table-column label="入池天数" width="80" align="right" header-align="right">
            <template #default="{row}"><span class="sea-days" :class="daysTone(row)">{{ getDays(row) }}天</span></template>
          </el-table-column>
          <el-table-column label="原因" width="90">
            <template #default="{row}">{{ getReasonText(row.enterReason) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="80" align="center">
            <template #default="{row}">
              <el-tag :type="getStatusType(row.status)" size="small">{{ getStatusText(row.status) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="176" align="center" fixed="right" class-name="sea-op-col">
            <template #default="{row}">
              <el-button
                v-if="row.status==='available'&&row.canClaim"
                type="primary"
                size="small"
                :loading="claimingId === row.id"
                @click="handleClaim(row)"
              >捞取</el-button>
              <el-button v-if="row.canEdit" link type="primary" size="small" @click="handleEdit(row)">编辑</el-button>
              <el-button v-if="row.canDelete&&row.status==='available'" link type="danger" size="small" @click="handleDelete(row)">删除</el-button>
            </template>
          </el-table-column>
          <template #pager-prefix>
            <span class="sea-pager-info">{{ total>0?(query.current-1)*query.size+1:0 }}-{{ Math.min(query.current*query.size,total) }} / 共 {{ total }} 条</span>
          </template>
        </ProTable>
      </div>
    </div>

    <el-dialog v-model="showImportDialog" title="批量导入到公海池" width="520px" :close-on-click-modal="false" @close="closeImportDialog">
      <div class="import-step"><div class="step-label">第一步：下载模板</div><el-button type="primary" link @click="handleDownloadTemplate"><el-icon><Download /></el-icon> 下载导入模板</el-button></div>
      <div class="import-step"><div class="step-label">第二步：填写数据后上传</div>
        <el-upload ref="uploadRef" :auto-upload="false" :limit="1" accept=".xlsx,.xls" :on-change="handleFileChange" :on-exceed="handleExceed" drag>
          <el-icon class="el-icon--upload"><Upload /></el-icon>
          <div class="el-upload__text">将Excel文件拖到此处，或<em>点击选择</em></div>
          <template #tip><div class="el-upload__tip">导入的客户将直接进入公海池（待捞取），客户名称为必填项</div></template>
        </el-upload>
      </div>
      <div v-if="importResult" class="import-result">
        <el-alert :title="`导入完成: 成功 ${importResult.successCount} 条，失败 ${importResult.failCount} 条，共 ${importResult.totalCount} 条`" :type="importResult.failCount===0?'success':'warning'" :closable="false" show-icon />
        <div v-if="importResult.failures?.length" class="fail-list">
          <div class="fail-header">失败详情：</div>
          <div v-for="f in importResult.failures" :key="f.rowNum" class="fail-item"><span class="fail-row">第{{ f.rowNum }}行</span><span class="fail-name">{{ f.customerName||'(空)' }}</span><span class="fail-reason">{{ f.reason }}</span></div>
        </div>
      </div>
      <template #footer><el-button @click="showImportDialog=false">{{ importResult?'关闭':'取消' }}</el-button><el-button v-if="!importResult" type="primary" :loading="importLoading" :disabled="!importFile" @click="handleImport">开始导入</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup>
// 【D5 2026-10-04】脚本按全项目常规多行风格展开（此前多语句挤单行、空 catch 无注释），
// 逻辑与展开前完全一致；空 catch 统一标注「错误已由 request 拦截器提示」（对齐 customer/ImportDialog 风格）
import { ref, reactive, computed, onMounted } from 'vue'
import { usePermissionRefresh } from '@/composables/usePermissionRefresh'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Upload, Tickets, Download } from '@element-plus/icons-vue'
import { getSeaList, getSeaStatistics, getVisibleSeaConfigs, deleteSeaPool, importSeaCustomers, exportSeaCustomers } from '@/api/sea'
import { downloadImportTemplate } from '@/api/customer'
import { getDictData, getScopeDepts } from '@/api/system'
import { INDUSTRY_FALLBACK_OPTIONS } from '@/utils/dict-fallback'
import { submitApproval } from '@/api/approval'
import { useUserStore } from '@/store/user'
import { pageSizes } from '@/utils/pagination'
import { confirmAction } from '@/utils/confirm'
import OrgTreeSelect from '@/components/OrgTreeSelect.vue'
// 【PAGE-SKELETON-PROTABLE-CRUDDIALOG-DELTA-20261212 · 第八节】表格 + 分页条交给 ProTable（撑满摆法）；
// 表格高度不再拿脚本量（原来的 useTableHeight，捞取记录页还在用，那个文件不动）
import ProTable from '@/components/ProTable.vue'
// 【B7/C9 2026-10-08】公海状态映射收敛到 utils/status-maps.js 唯一来源，删除本地副本
import { SEA_CLAIM_STATUS, statusOf } from '@/utils/status-maps'
// 【C9 二轮 2026-10-08】深蓝指标条全局组件
import MetricStrip from '@/components/MetricStrip.vue'

const router = useRouter()
const userStore = useUserStore()
const canImport = computed(() => userStore.hasPermission('sea:import'))
// 【SEA-EXPORT-DELTA-20261201】公海导出(新码 sea:export, 2026-08-05 设计今天落地)
const canExport = computed(() => userStore.hasPermission('sea:export'))
const emptyTableText = computed(() => pools.value.length
  ? '暂无符合条件的公海客户'
  : '当前账号暂无可见公海池，请联系管理员检查数据范围')

// ---- 批量导入弹窗 ----
const showImportDialog = ref(false)
const importFile = ref(null)
const importLoading = ref(false)
const importResult = ref(null)
const uploadRef = ref(null)
const handleFileChange = (file) => { importFile.value = file.raw }
const handleExceed = () => { ElMessage.warning('只能上传一个文件') }
const handleDownloadTemplate = async () => {
  try {
    await downloadImportTemplate()
    ElMessage.success('模板下载成功')
  } catch (e) {
    ElMessage.error('模板下载失败')
  }
}
// 【SEA-EXPORT-DELTA-20261201】导出所见即所得: 传当前全部筛选(不含分页)
const handleExport = async () => {
  try {
    await exportSeaCustomers({
      industry: query.industry,
      enterReason: query.enterReason,
      keyword: query.keyword,
      poolId: selectedPool.value,
      deptId: query.deptId,
      status: statusFilter.value
    })
    ElMessage.success('导出成功')
  } catch (e) {
    ElMessage.error('导出失败')
  }
}
const handleImport = async () => {
  if (!importFile.value) return
  importLoading.value = true
  importResult.value = null
  try {
    const res = await importSeaCustomers(importFile.value)
    importResult.value = res.data
    if (res.data.successCount > 0) {
      loadData()
      loadStats()
    }
  } catch (e) {
    // 错误已由 request 拦截器提示
  } finally {
    importLoading.value = false
  }
}
const closeImportDialog = () => {
  importFile.value = null
  importResult.value = null
  if (uploadRef.value) uploadRef.value.clearFiles()
}

// ---- 列表与筛选 ----
const tableData = ref([])
const total = ref(0)
const stats = ref({})
const pools = ref([])
const selectedPool = ref(null)
const statusFilter = ref('')
const industryOptions = ref([])
const deptTree = ref([])
const listLoading = ref(false)
const claimingId = ref(null)
const query = reactive({ current: 1, size: 15, industry: '', enterReason: '', keyword: '', deptId: null })
const currentPool = computed(() => pools.value.find(p => p.id === selectedPool.value))
// 【C9 二轮】指标条数据：待审批数>0 附琥珀徽标（数字不染红，对齐全站警示徽标手法）
const stripMetrics = computed(() => [
  { num: stats.value.total || 0, label: '池内待捞' },
  { num: stats.value.newThisMonth || 0, label: '本月入池' },
  { num: stats.value.pendingApproval || 0, label: '待审批捞取', chip: (stats.value.pendingApproval || 0) > 0 ? '待审批' : '' },
  { num: stats.value.claimedThisMonth || 0, label: '本月成功' },
])
const hasFilters = computed(() => Boolean(selectedPool.value || statusFilter.value || query.industry || query.enterReason || query.keyword || query.deptId))
const setStatus = (s) => { statusFilter.value = s; query.current = 1; loadData() }
const clearPool = () => { selectedPool.value = null; search() }
const resetFilters = () => {
  selectedPool.value = null
  statusFilter.value = ''
  query.industry = ''
  query.enterReason = ''
  query.keyword = ''
  query.deptId = null
  query.current = 1
  loadData()
}

const loadData = async () => {
  listLoading.value = true
  try {
    const res = await getSeaList({ ...query, poolId: selectedPool.value || undefined, status: statusFilter.value || undefined })
    tableData.value = res.data?.records || []
    total.value = res.data?.total || 0
  } catch (e) {
    // 错误已由 request 拦截器提示
  } finally {
    listLoading.value = false
  }
}
// 筛选变化回到第 1 页（分页 @change 仍用 loadData 保持当前页）
const search = () => { query.current = 1; loadData() }
const loadStats = async () => {
  try {
    const res = await getSeaStatistics()
    stats.value = res.data || {}
  } catch (e) {
    // 错误已由 request 拦截器提示
  }
}
const loadPools = async () => {
  try {
    const res = await getVisibleSeaConfigs()
    pools.value = res.data || []
  } catch (e) {
    // 错误已由 request 拦截器提示
  }
}

const handleClaim = async (row) => {
  try {
    // 【UI 整改 2026-10-08】确认弹窗收敛到 confirmAction（捞取非删除类，普通确认钮）
    await confirmAction(`确定捞取「${row.customerName}」？将发起审批申请`, '捞取确认', { danger: false, confirmText: '确认捞取' })
    claimingId.value = row.id
    await submitApproval({ type: 'claim', customerId: String(row.customerId), actionAfterApprove: '客户归属→本人' })
    ElMessage.success('捞取申请已提交，已为你切到「审批中」筛选')
    // 【UI 整改 2026-10-08】提交成功后自动切到「审批中」筛选，行状态翻转为「审批中」直接可见，不必手动切页签
    setStatus('pending_approval')
    loadStats()
    userStore.refreshBadges()
  } catch (e) {
    // 【修复 2026-08-09 B5】区分用户取消与后端 403/失败,不再静默吞错
    if (e !== 'cancel' && e !== 'close') {
      ElMessage.error(e?.response?.data?.message || e?.message || '捞取失败')
    }
  } finally {
    claimingId.value = null
  }
}
const handleEdit = (row) => router.push(`/customer/edit/${row.customerId}?from=sea`)
const handleDelete = async (row) => {
  try {
    // 【UI 整改 2026-10-08】删除类确认走 confirmAction：红色确认钮 + 取消左置
    await confirmAction(`确定删除「${row.customerName}」？删除后不可恢复。`, '删除确认', { confirmText: '删除' })
    await deleteSeaPool(row.id)
    ElMessage.success('已删除')
    loadData()
    loadStats()
  } catch (e) {
    // 用户取消（cancel/close）静默；其余错误已由 request 拦截器提示
  }
}

const getDays = (row) => {
  if (!row.enterDate) return 0
  return Math.floor((new Date() - new Date(row.enterDate)) / 86400000)
}
// 入池天数分档着色：>30 天红、>14 天橙、其余中性
const daysTone = (row) => {
  const d = getDays(row)
  return d > 30 ? 'over' : d > 14 ? 'warn' : ''
}
const getReasonText = (r) => ({ protection_expired: '保护期满', abandoned: '放弃客户', resignation: '离职交接' }[r] || r)
// 【B7/C9 2026-10-08】状态文案/配色统一走 utils/status-maps.js（与捞取记录页同源）
const getStatusText = (s) => statusOf(SEA_CLAIM_STATUS, s).text
const getStatusType = (s) => statusOf(SEA_CLAIM_STATUS, s).type

// 【第八节】表格的高度改由样式撑满（.sea-table-inner 是纵向排的 flex，ProTable 用 fill），这里不再量

usePermissionRefresh(loadData)

onMounted(async () => {
  loadPools()
  loadData()
  loadStats()
  try {
    const res = await getScopeDepts()
    deptTree.value = res.data || []
  } catch (e) {
    // 错误已由 request 拦截器提示
  }
  try {
    const res = await getDictData('industry')
    industryOptions.value = (res.data || []).map(d => d.dictValue)
  } catch (e) { industryOptions.value = INDUSTRY_FALLBACK_OPTIONS } // 【2026-11-01 兜底对表】并入共享常量(原5项私有副本同源漂移)
})
</script>

<style scoped>
.sea-page { height:calc(100vh - 124px); display:flex; flex-direction:column; gap:0 }

/* Hero */
.sea-hero { display:flex; justify-content:space-between; align-items:center; padding:0 0 16px; flex-shrink:0 }
.sea-hero-left h1 { font-size:20px; font-weight:700; color:#1f2329; margin:0 0 4px }
.sea-hero-sub { font-size:13px; color:var(--el-color-info) }
.sea-hero-right { display:flex; gap:8px; align-items:center }

/* Stats · 深蓝条已收口为全局 MetricStrip 组件（C9 二轮），本页不再保留条带样式 */

/* Filter */
.sea-filter { background:#fff; border-radius: var(--radius-md); padding:14px 18px; margin-bottom:12px; display:flex; justify-content:space-between; align-items:center; box-shadow:0 1px 3px rgba(0,0,0,.04); flex-shrink:0 }
.filter-summary { display:flex; align-items:center; gap:8px; margin:-4px 0 12px; color:var(--el-color-info); font-size:12px; flex-shrink:0 }
.sea-status-tabs { display:flex; gap:4px; background:#f2f4f7; padding:3px; border-radius:8px }
.sea-tab { padding:5px 16px; border-radius:7px; font-size:13px; cursor:pointer; color:#606266; transition:all .2s; font-weight:500 }
.sea-tab:hover { background:rgba(255,255,255,.6) }
.sea-tab.active { background:#fff; color:#1d4ed8; font-weight:600; box-shadow:0 1px 3px rgba(0,0,0,.08) }
.sea-filters { display:flex; gap:8px; align-items:center }
.f-sel { width:120px } .f-kw { width:200px } .f-dept { width:180px }

/* Table */
.sea-table-wrap { flex:1; min-height:0; display:flex; flex-direction:column; background:#fff; border-radius: var(--radius-md); box-shadow:0 1px 3px rgba(0,0,0,.04); overflow:hidden }
/* 【第八节】装表格的这一层改成纵向排的 flex：表格占掉分页条以外的全部高度（ProTable 的 fill），不再拿脚本量。
   原来这一层上面留 8px、左右各留 12px 的内边距（下面不留），只有表格在里面，分页条在它外面紧跟着。
   现在分页条进了这一层、排在最后：上面那 8px 还留在这一层上，左右各 12px 挪到表格自己的外边距上，位置和原来一样——
   包括原来的一个特点：表格的下沿比分页条的上沿低 8px，表格底下那 8px 被分页条盖着、看不见
   （原来表格的高度是连上面那 8px 内边距一起量的）。这次不改它，只保证换前换后一样 */
.sea-table-inner { flex:1; min-height:0; display:flex; flex-direction:column; padding-top:8px }
.sea-table { margin:0 12px -8px; width:auto }
.sea-page :deep(.el-table td.el-table__cell), .sea-page :deep(.el-table th.el-table__cell) { height:38px; padding:3px 0 }
.sea-link { color:var(--el-color-primary); cursor:pointer; font-weight:500 } .sea-link:hover { color:var(--el-color-primary-light-3); text-decoration:underline }
/* 入池天数按停留时长分档（此前一律橙色，与「待审批/超期」语义混用）；
   【B8】死变量 --ds-text-2 清除，改用 :root 的 --text-secondary */
.sea-days { font-weight:700; color: var(--text-secondary) }
.sea-days.warn { color:var(--el-color-warning) } .sea-days.over { color:var(--el-color-danger) }
:deep(.sea-op-col .cell) { white-space: nowrap }
.sea-pager { display:flex; justify-content:space-between; align-items:center; padding:10px 16px; border-top:1px solid #f0f2f5; color:var(--el-color-info); font-size:12px; flex-shrink:0; background:#fafbfc }
.sea-pager-info { color:var(--el-color-info); white-space:nowrap }

.import-step { margin-bottom:16px } .step-label { font-size:14px; font-weight:600; color:#333; margin-bottom:8px }
.import-result { margin-top:16px } .fail-list { max-height:200px; overflow-y:auto; margin-top:8px; border:1px solid #ebeef5; border-radius:4px; padding:8px; background:#fafafa }
.fail-header { font-size:13px; font-weight:600; color:#333; margin-bottom:4px }
.fail-item { font-size:12px; line-height:22px; display:flex; gap:8px }
.fail-row { color: var(--text-muted); width:60px; flex-shrink:0 } .fail-name { color:#333 } .fail-reason { color:var(--el-color-danger); flex:1 }
</style>
