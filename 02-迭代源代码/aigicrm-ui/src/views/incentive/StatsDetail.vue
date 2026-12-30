<template>
  <div class="detail-page">
    <div class="card">
      <div class="detail-head">
        <div class="head-left">
          <el-button link type="primary" @click="goBack">← 返回激励统计</el-button>
          <span class="title">{{ childName }} 明细</span>
          <span v-if="parentName" class="subtitle">· {{ parentName }}</span>
        </div>
        <div class="meta">
          <span>周期：<b>{{ period || '全部' }}</b></span>
          <span>细分学分：<b>{{ score || '—' }}</b></span>
          <span>记录：<b>{{ records.length }}</b> 条</span>
          <span>合计：<b class="blue">{{ totalScore }}</b> 分</span>
        </div>
      </div>

      <div class="toolbar">
        <el-input v-model="keyword" clearable placeholder="搜索客户 / 上传人 / 备注" class="keyword" />
        <span class="order-note">按上传时间倒序</span>
      </div>

      <!-- 【2026-12-06】分页：此前整张表一次铺开，记录最多的小类有 272 行（INCENTIVE-DETAIL-PAGING-DELTA-20261206）。
           接口照旧一次取回整个父类的记录，这里切片显示；头部的记录数 / 合计仍是这个细分的全量 -->
      <!-- 【2026-12-12 方三 · 批 1，PAGE-SKELETON-PROTABLE-CRUDDIALOG-DELTA】表格 + 分页条换成公共写法 ProTable：
           筛选后的整份交给它（:rows）由它切片；头部的记录数 / 合计仍是这个细分的全量。
           有记录就显示分页条：除了翻页，还要能随时切每页条数（只在超过一页时显示的话，切到大页后就切不回来了） -->
      <ProTable
        :loading="loading"
        v-model:current-page="pageNum"
        v-model:page-size="pageSize"
        :rows="filteredRecords"
        :pager-visible="filteredRecords.length > 0"
        :page-sizes="pageSizes(pageSize)"
        :layout="PAGER_LAYOUT"
        pager-class="pager"
        pager-size="small"
        background
        stripe
        size="small"
        style="width:100%"
        :empty-text="keyword ? '没有匹配的记录' : '该细分暂无激励记录'"
      >
        <el-table-column label="客户" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">{{ row.customerName || '—' }}</template>
        </el-table-column>
        <el-table-column prop="userName" label="上传人" width="90" />
        <el-table-column label="上传时间" width="150">
          <template #default="{ row }">{{ formatDate(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="分" width="60" align="center">
          <template #default="{ row }">
            <span :style="{ color: scoreColor(row.score), fontWeight: 600 }">{{ row.score }}</span>
          </template>
        </el-table-column>
        <el-table-column v-for="slot in slots" :key="slot.key" :label="slot.label" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">
            <div class="files">
              <!-- 【文件阅读器 2026-10-16】点文件名=内嵌预览(此前只能下载), 下载移到行尾小图标 -->
              <span v-for="file in slotFiles(row, slot)" :key="`${slot.key}-${file.id}`" class="file-row">
                <span class="file-tag" :title="`预览 ${file.name}`" @click="openPreview(file)">{{ file.name }}</span>
                <el-icon class="file-dl" :title="`下载 ${file.name}`" @click.stop="download(file)"><Download /></el-icon>
              </span>
              <span v-if="!slotFiles(row, slot).length" class="empty">—</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="备注" min-width="120" show-overflow-tooltip>
          <template #default="{ row }">{{ row.remark || row.preInstallQuestion || '—' }}</template>
        </el-table-column>
      </ProTable>
    </div>
    <FilePreview v-model:visible="previewVisible" :url="previewUrl" type="doc" :file-name="previewName" />
  </div>
</template>

<script setup>
import { usePermissionRefresh } from '@/composables/usePermissionRefresh'
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Download } from '@element-plus/icons-vue'
import { getRecords } from '@/api/incentive'
import { periodQueryValue } from '@/utils/incentive-period'
import { SLOT_FIELDS, filterRecordsByCategory, slotFiles, sumScore } from '@/utils/incentive-detail'
import { getDownloadToken, getToken, refreshDownloadToken } from '@/utils/token'
import { downloadFile as downloadFileUtil } from '@/utils/download'
import { PAGINATION_LAYOUT, pageSizes } from '@/utils/pagination'
import FilePreview from '@/components/FilePreview.vue'
import ProTable from '@/components/ProTable.vue'

const route = useRoute()
const router = useRouter()

const childId = computed(() => route.params.childId)
const parentId = computed(() => route.query.parentId || null)
const parentName = computed(() => route.query.parentName || '')
const childName = computed(() => route.query.childName || '激励明细')
const score = computed(() => route.query.score || '')
const period = computed(() => route.query.period || '')
const slots = SLOT_FIELDS

const loading = ref(false)
const records = ref([])
const totalScore = computed(() => sumScore(records.value))

// ===== 分页与筛选（前端切片；数据量最大是一个父类几百条） =====
// 切片由 ProTable 做（整份 filteredRecords 交给它的 :rows），这里只管页码、每页条数和筛选
const DEFAULT_PAGE_SIZE = 20
const PAGER_LAYOUT = `total, ${PAGINATION_LAYOUT}`
const pageNum = ref(1)
const pageSize = ref(DEFAULT_PAGE_SIZE)
const keyword = ref('')
// 关键词匹配 客户 / 上传人 / 备注 / 预装问题；去首尾空格、不区分大小写
const filteredRecords = computed(() => {
  const text = keyword.value.trim().toLowerCase()
  if (!text) return records.value
  return records.value.filter((row) =>
    [row.customerName, row.userName, row.remark, row.preInstallQuestion]
      .some((field) => String(field || '').toLowerCase().includes(text))
  )
})
// 结果集变了（换了关键词或每页条数）就回到第 1 页，免得停在一个已经不存在的页码上
watch([keyword, pageSize], () => { pageNum.value = 1 })

function goBack() {
  router.back()
}

function formatDate(value) {
  if (!value) return '—'
  return String(value).replace('T', ' ').slice(0, 16)
}

function scoreColor(value) {
  const score = Number(value) || 0
  if (score >= 3) return 'var(--el-color-danger)'
  if (score >= 2) return 'var(--el-color-warning)'
  return 'var(--el-color-primary)'
}

function fileUrl(id) {
  const token = getDownloadToken()
  return token ? `/api/file/download/${id}?token=${token}` : `/api/file/download/${id}`
}

async function download(file) {
  if (!file?.id) return
  try {
    await refreshDownloadToken()
    await downloadFileUtil(fileUrl(file.id), {
      name: file.name,
      headers: { Authorization: 'Bearer ' + (getToken() || '') },
    })
  } catch (e) {
    ElMessage.error('文件下载失败')
  }
}

// 内嵌预览：种类由 FilePreview 按文件名判定(Word/Excel/PDF/图片/视频/文本), 不支持的格式在对话框里引导下载
const previewVisible = ref(false)
const previewUrl = ref('')
const previewName = ref('')
async function openPreview(file) {
  if (!file?.id) return
  await refreshDownloadToken()
  previewUrl.value = fileUrl(file.id)
  previewName.value = file.name || '文件'
  previewVisible.value = true
}

async function load() {
  loading.value = true
  try {
    // 后端 records 接口按 parentCategoryId 过滤，明细再按 categoryId 精确收敛
    const res = await getRecords({
      period: periodQueryValue(period.value),
      parentCategoryId: parentId.value ? Number(parentId.value) : null,
    })
    records.value = filterRecordsByCategory(res.data || [], childId.value)
    pageNum.value = 1
  } catch (e) {
    records.value = []
    ElMessage.error('激励明细加载失败')
  } finally {
    loading.value = false
  }
}

usePermissionRefresh(load)
onMounted(load)
</script>

<style scoped>
.detail-page { padding: 0 0 16px; }
.card { background: #fff; border: 1px solid #ebeef5; border-radius: 12px; padding: 20px 24px; }
.detail-head { display: flex; align-items: center; justify-content: space-between; gap: 16px; margin-bottom: 16px; flex-wrap: wrap; }
.title { font-size: 16px; font-weight: 600; color: #1d2129; }
.subtitle { font-size: 13px; color: var(--text-muted); margin-left: 6px; }
.meta { display: flex; align-items: center; gap: 18px; font-size: 13px; color: #4e5969; }
.meta b { color: #1d2129; }
.blue { color: var(--el-color-primary); }
.toolbar { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 12px; }
.keyword { width: 260px; }
.order-note { font-size: 12px; color: var(--text-muted); }
.pager { margin-top: 16px; justify-content: flex-end; }
.files { display: flex; flex-direction: column; gap: 2px; }
.file-row { display: inline-flex; align-items: center; gap: 6px; min-width: 0; }
.file-tag { color: var(--el-color-primary); cursor: pointer; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.file-tag:hover { text-decoration: underline; }
.file-dl { color: var(--el-text-color-secondary); cursor: pointer; flex-shrink: 0; font-size: 14px; }
.file-dl:hover { color: var(--el-color-primary); }
.empty { color: var(--text-placeholder); }
</style>
