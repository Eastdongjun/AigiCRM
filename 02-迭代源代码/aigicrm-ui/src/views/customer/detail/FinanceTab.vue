<template>
  <div>
    <!-- 【2026-11-02 用户令】最近开票日在开票回款页签可维护: 持 customer:invoice-date:edit(或 admin)可改,
         人工设定=新基准(清零已批延期+三线公式重算保护期+生命线留痕); 无码只读展示(后端同码硬校验) -->
    <div class="invoice-date-bar">
      <div class="idb-info">
        <span class="idb-label">最近开票日</span>
        <span class="idb-value">{{ customer?.lastInvoiceDate || '尚未开票' }}</span>
        <span class="idb-sub">保护期到期 {{ customer?.expireDate || '—' }}</span>
      </div>
      <div class="idb-edit" v-if="canEditInvoiceDate">
        <el-date-picker v-model="invoiceDateDraft" type="date" value-format="YYYY-MM-DD"
          :placeholder="customer?.lastInvoiceDate || '选择日期'" size="small" style="width:140px" />
        <el-button size="small" type="primary" :loading="invoiceDateSaving" @click="saveInvoiceDate">更新</el-button>
        <span class="idb-hint">人工设定=新基准：清零已批延期并重算保护期</span>
      </div>
    </div>

    <!-- 【裁决 2026-10-10】主体: 阶段性开票回款(半年/全年总额录入制) -->
    <div class="finance-card">
      <div class="fin-head">
        <div class="fin-title"><el-icon><Document /></el-icon> 阶段性开票回款</div>
        <div class="fin-summary">
          <span v-if="stageSummary.baseYear">
            按 <b>{{ stageSummary.baseYear }}</b> 年度：
            开票 <b class="red">{{ fmtWan(stageSummary.annualInvoiceAmount) }}</b> 万 ·
            回款 <b class="red">{{ fmtWan(stageSummary.annualPaymentAmount) }}</b> 万
          </span>
          <el-tag size="small" :type="coreType === 'core' ? 'success' : coreType === 'quasi' ? 'warning' : 'info'" effect="dark">{{ coreTypeLabel }}</el-tag>
          <!-- 【裁决 2026-11-02】财务写入口不再被 readonly(公海/共享只读入口)锁定: 只读锁客户资料编辑,
               不锁财务代录(行政/财务专责代非本人客户录开票回款)——与后端代录口径
               对齐, 此前"后端放、前端藏"两头不一致。
               【PERM-CODE-TIER-DELTA-20261215】录财务 = 「开票回款编辑」+ 它的数据范围, 或 客户编辑 + 财务查看;
               finance:manage(不看范围)已废弃, 这里不再认 -->
          <el-button v-if="canWriteFinance" size="small" type="primary" @click="openStageDialog(null)">+ 录入阶段数据</el-button>
        </div>
      </div>
      <el-table :data="stageRows" stripe size="small" v-if="stageRows.length">
        <el-table-column prop="periodLabel" label="周期" min-width="110">
          <template #default="{row}"><b>{{ row.periodLabel }}</b></template>
        </el-table-column>
        <el-table-column label="阶段内开票额(万)" min-width="120" align="right">
          <template #default="{row}">
            <template v-if="hasAmount(row.invoiceAmount)"><b>{{ formatWan(row.invoiceAmount) }}</b>万</template>
            <span v-else>—</span>
          </template>
        </el-table-column>
        <el-table-column label="阶段性回款额(万)" min-width="120" align="right">
          <template #default="{row}">
            <template v-if="hasAmount(row.paymentAmount)"><b>{{ formatWan(row.paymentAmount) }}</b>万</template>
            <span v-else>—</span>
          </template>
        </el-table-column>
        <el-table-column label="阶段差额(开票−回款)" min-width="120" align="right">
          <template #default="{row}">
            <span :class="stageGap(row) < 0 ? 'gap-neg' : ''">{{ formatWan(stageGap(row)) }}万</span>
          </template>
        </el-table-column>
        <el-table-column label="更新" min-width="150">
          <template #default="{row}">
            <span class="upd-meta">{{ row.updatedByName || '—' }} · {{ fmtStamp(row.updatedAt) }}</span>
          </template>
        </el-table-column>
        <el-table-column v-if="canWriteFinance" label="操作" width="80" align="center">
          <template #default="{row}">
            <el-button link type="primary" size="small" @click="openStageDialog(row)">编辑</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-else class="empty-text">暂无阶段数据，点击右上角「录入阶段数据」开始记录（半年末 / 年末录入总额）</div>
      <div class="ledger-note">
        录入口径：半年末录「上半年 / 下半年」总额，年末录「全年」总额；全年行与上/下半年行独立录入，核心判定优先取全年行（未录时按上半年+下半年合计）。
        <!-- 【2026-11-03 门槛配置化】门槛数字随摘要接口回传(管理员可改), 不落死值 -->
        真核心 = 判定年度开票、回款均 ≥ {{ coreMajorWan }} 万；争核心 = 均达到争核心门槛({{ coreMinorWan }} 万)未双达标；否则非核心。录入开票额 &gt; 0 的阶段会刷新保护期起算日（按阶段末日期计，未到期的阶段按当天计，只延长不缩短），保护期 = 起算日 + 保护天数 + 已批准延期。
      </div>
    </div>

    <!-- 历史逐笔明细(只读): 2026-10-10 前录入的发票/回款流水, 保留可查 -->
    <el-collapse class="history-collapse">
      <el-collapse-item name="history">
        <template #title>
          <span class="history-title"><el-icon><FolderOpened /></el-icon> 历史逐笔明细（只读）</span>
          <span class="history-count">开票 {{ invoiceSummary.totalCount || 0 }} 笔 · 回款 {{ paymentSummary.totalCount || 0 }} 笔</span>
        </template>

        <div class="finance-card history-card">
          <div class="fin-head">
            <div class="fin-title"><el-icon><Document /></el-icon> 开票记录</div>
            <div class="fin-summary">
              <span>累计 <b>{{ invoiceSummary.totalCount }}</b> 次</span>
              <span>有效总额 <b class="red">{{ formatWan(invoiceSummary.totalAmount || 0) }}</b> 万</span>
            </div>
          </div>
          <el-table :data="invoices" stripe size="small" v-if="invoices.length" :row-class-name="ledgerRowClass">
            <el-table-column prop="invoiceDate" label="日期" width="105" />
            <el-table-column prop="invoiceNumber" label="发票号" min-width="170" show-overflow-tooltip :formatter="dashIfEmpty" />
            <el-table-column prop="invoiceType" label="类型" width="100">
              <template #default="{row}"><el-tag size="small">{{ row.invoiceType }}</el-tag></template>
            </el-table-column>
            <el-table-column prop="invoiceCompany" label="开票单位" min-width="130" show-overflow-tooltip :formatter="dashIfEmpty" />
            <el-table-column prop="amount" label="金额(万)" width="85" align="right">
              <template #default="{row}">
                <template v-if="hasAmount(row.amount)"><b>{{ formatWan(row.amount) }}</b>万</template>
                <span v-else>—</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="96">
              <template #default="{row}">
                <el-tooltip v-if="row.status === 'voided'" :content="'作废原因: ' + (row.voidedReason || '未填写')" placement="top">
                  <el-tag size="small" :type="financeStatus(row.status).type">{{ financeStatus(row.status).text }}</el-tag>
                </el-tooltip>
                <el-tag v-else size="small" :type="financeStatus(row.status).type">{{ financeStatus(row.status).text }}</el-tag>
              </template>
            </el-table-column>
          </el-table>
          <div v-else class="empty-text">暂无历史开票记录</div>
        </div>

        <div class="finance-card history-card">
          <div class="fin-head">
            <div class="fin-title"><el-icon color="var(--el-color-success)"><Money /></el-icon> 回款记录</div>
            <div class="fin-summary">
              <span>累计 <b>{{ paymentSummary.totalCount }}</b> 次</span>
              <span>有效总额 <b class="red">{{ formatWan(paymentSummary.totalAmount || 0) }}</b> 万</span>
            </div>
          </div>
          <el-table :data="payments" stripe size="small" v-if="payments.length" :row-class-name="ledgerRowClass">
            <el-table-column prop="paymentDate" label="日期" width="105" />
            <el-table-column prop="paymentAmount" label="金额(万)" width="85" align="right">
              <template #default="{row}">
                <template v-if="hasAmount(row.paymentAmount)"><b>{{ formatWan(row.paymentAmount) }}</b>万</template>
                <span v-else>—</span>
              </template>
            </el-table-column>
            <el-table-column prop="paymentMethod" label="方式" width="95" :formatter="dashIfEmpty" />
            <el-table-column prop="remark" label="备注" min-width="130" show-overflow-tooltip :formatter="dashIfEmpty" />
            <el-table-column label="状态" width="96">
              <template #default="{row}">
                <el-tooltip v-if="row.status === 'voided'" :content="'作废原因: ' + (row.voidedReason || '未填写')" placement="top">
                  <el-tag size="small" :type="financeStatus(row.status).type">{{ financeStatus(row.status).text }}</el-tag>
                </el-tooltip>
                <el-tag v-else size="small" :type="financeStatus(row.status).type">{{ financeStatus(row.status).text }}</el-tag>
              </template>
            </el-table-column>
          </el-table>
          <div v-else class="empty-text">暂无历史回款记录</div>
        </div>
        <div class="ledger-note">历史明细为 2026-10-10 逐笔录入制时期的台账（只读留痕）；已作废记录置灰悬停可查原因，不计入有效总额。</div>
      </el-collapse-item>
    </el-collapse>

    <!-- 阶段数据录入/编辑弹窗 -->
    <el-dialog v-model="showStageDialog" :title="isEditingStage ? '修改阶段数据' : '录入阶段数据'" width="500px" :close-on-click-modal="false">
      <el-form :model="stageForm" label-width="130px">
        <el-form-item label="周期" required>
          <div class="period-picker">
            <el-input-number v-model="stageForm.periodYear" :min="2000" :max="maxYear" controls-position="right" style="width:110px" />
            <span class="period-join">年</span>
            <el-select v-model="stageForm.periodType" style="flex:1">
              <el-option label="上半年" value="H1" />
              <el-option label="下半年" value="H2" />
              <el-option label="全年" value="FY" />
            </el-select>
          </div>
        </el-form-item>
        <el-form-item label="阶段内开票额(万)">
          <el-input-number v-model="stageForm.invoiceAmount" :min="0" :precision="2" :controls="false" placeholder="未开票可留空" style="width:100%" />
        </el-form-item>
        <el-form-item label="阶段性回款额(万)">
          <el-input-number v-model="stageForm.paymentAmount" :min="0" :precision="2" :controls="false" placeholder="未回款可留空" style="width:100%" />
        </el-form-item>
        <div class="dialog-tip">两项至少填一项且大于 0；同一周期重复保存即覆盖修改（改动留审计痕迹）。全年行年末录入，可与上/下半年合计不相等——判定优先取全年行。</div>
      </el-form>
      <template #footer>
        <el-button @click="showStageDialog=false">取消</el-button>
        <el-button type="primary" @click="handleSaveStageAmount">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { injectCustomerDetail } from '@/composables/useCustomerDetail'
import { useUserStore } from '@/store/user'
// 【字面量收敛第一批 2026-11-12】权限码走生成物单源, 禁止手写字面量(365契约钉已同步常量形态)
import { PERMISSION_CODES } from '@/generated/permission-codes'
import { formatWan, dashIfEmpty } from '@/utils/format'
import { FINANCE_LEDGER_STATUS, statusOf } from '@/utils/status-maps'
import { updateCustomer } from '@/api/customer'

const {
  invoices, invoiceSummary, payments, paymentSummary,
  stageSummary, showStageDialog, stageForm, openStageDialog, handleSaveStageAmount,
  coreType, coreTypeLabel, coreMinorWan, coreMajorWan, customer, isAdmin, loadAll,
} = injectCustomerDetail()

// 【2026-11-02 用户令】最近开票日页签内维护(与 InfoTab 卡片/编辑表单同码三入口):
// customer:invoice-date:edit(后台角色管理勾选)或 admin; 后端 protectCustomerDateFields 同码硬校验
const canEditInvoiceDate = computed(() => userStore.hasPermission(PERMISSION_CODES.CUSTOMER_INVOICE_DATE_EDIT))
const invoiceDateDraft = ref('')
const invoiceDateSaving = ref(false)
const saveInvoiceDate = async () => {
  if (!invoiceDateDraft.value || invoiceDateSaving.value) return
  invoiceDateSaving.value = true
  try {
    await updateCustomer(customer.value.id, { lastInvoiceDate: invoiceDateDraft.value })
    ElMessage.success('最近开票日已更新，保护期按新基准重算')
    invoiceDateDraft.value = ''
    await loadAll()
  } catch (e) {
    // 错误提示由 request 拦截器处理(无权限 400 文案指明授权)
  } finally { invoiceDateSaving.value = false }
}

// 【2026-11-01 审计修复】财务写门控统一为后端口径(原仅判 readonly, 只持 finance:view 者可见可点、保存必 403)
// 【裁决 2026-11-02】readonly(公海/共享只读入口)不再参与财务写门控——只读锁客户资料编辑不锁财务代录,
// 与后端代录口径对齐; 组件不再消费 readonly。
// 【T3 2026-11-11 审计整改】补第三通道 customer:finance:edit(2026-11-03 拆码, 开票回款编辑,
// 行政生产配置=finance:view+本码)——此前漏掉导致只持该码者无录入按钮;
// 与 CustomerController saveStageAmount 的 @PreAuthorize、MP finance/index.js 同口径。
// 【PERM-CODE-TIER-DELTA-20261215 方案甲】finance:manage(持码不看范围)退役, 只剩两通道:
// 「开票回款编辑」+ 它的数据范围, 或 (客户编辑 ∧ 财务查看 + 编辑范围)。
const userStore = useUserStore()
const canWriteFinance = computed(() =>
  userStore.hasPermission(PERMISSION_CODES.CUSTOMER_FINANCE_EDIT)
  || (userStore.hasPermission(PERMISSION_CODES.CUSTOMER_EDIT) && userStore.hasPermission(PERMISSION_CODES.FINANCE_VIEW)))

const stageRows = computed(() => stageSummary.value.rows || [])
const maxYear = new Date().getFullYear() + 1
// 弹窗标题: 该周期已有行 = 修改
const isEditingStage = computed(() => stageRows.value.some(
  (r) => r.periodYear === Number(stageForm.periodYear) && r.periodType === stageForm.periodType))

// 已作废历史行置灰(留痕展示, 金额不计入口径)
const ledgerRowClass = ({ row }) => (row.status === 'voided' ? 'ledger-voided-row' : '')
// 金额空值判定：仅 null/undefined/'' 算无数据；0 是有效金额
const hasAmount = (v) => v !== null && v !== undefined && v !== ''
const stageGap = (row) => (Number(row.invoiceAmount) || 0) - (Number(row.paymentAmount) || 0)
const fmtWan = (v) => formatWan(v)
const fmtStamp = (t) => (!t ? '—' : String(t).replace('T', ' ').slice(0, 16))
const financeStatus = (s) => statusOf(FINANCE_LEDGER_STATUS, s)
</script>

<style scoped>
.finance-card { background:#fafbfc; border-radius: var(--radius-md); padding:18px 20px; margin-bottom:14px; border:1px solid #f0f1f3 }
.fin-head { display:flex; justify-content:space-between; align-items:center; margin-bottom:14px; flex-wrap:wrap; gap:10px }
.fin-title { display:flex; align-items:center; gap:6px; font-size:14px; font-weight:600; color:#333 }
.fin-summary { display:flex; align-items:center; gap:14px; font-size:13px; color:#666; flex-wrap:wrap }
.fin-summary b { color:#333 }.fin-summary .red { color:var(--el-color-danger); font-size:15px }
.empty-text { color: var(--text-placeholder); text-align:center; padding:24px 0; font-size:13px }
.ledger-note { color:var(--el-color-info); font-size:12px; padding:2px 4px 0 }
.upd-meta { color:#999; font-size:12px }
.gap-neg { color: var(--el-color-danger) }
:deep(.ledger-voided-row) { color:#b9bcc2; text-decoration:line-through }
:deep(.ledger-voided-row .el-tag) { text-decoration:none }

.history-collapse { margin-bottom:14px; background:#fff; border:1px solid #f0f1f3; border-radius: var(--radius-md) }
.history-collapse :deep(.el-collapse-item__header) { padding:0 20px; background:transparent; border-bottom-color:#f0f1f3 }
.history-collapse :deep(.el-collapse-item__wrap) { background:transparent }
.history-collapse :deep(.el-collapse-item__content) { padding:14px 20px }
.history-title { display:flex; align-items:center; gap:6px; font-size:14px; font-weight:600; color:#333 }
.history-count { font-size:12px; color:var(--el-color-info); margin-left:12px }
.history-card { margin-bottom:0 }
.history-card + .history-card { margin-top:12px }

.period-picker { display:flex; align-items:center; gap:8px; width:100% }
.period-join { color:#666; font-size:13px }
.dialog-tip { color:var(--el-color-info); font-size:12px; line-height:1.7; padding:4px 2px 0 }
/* 【2026-11-02】最近开票日维护条 */
.invoice-date-bar { display:flex; align-items:center; justify-content:space-between; gap:12px; flex-wrap:wrap;
  background:#f5f8ff; border:1px solid #dbe6ff; border-radius:10px; padding:10px 14px; margin-bottom:12px }
.idb-info { display:flex; align-items:center; gap:10px; flex-wrap:wrap }
.idb-label { font-size:13px; color:var(--el-color-info) }
.idb-value { font-size:15px; font-weight:600; color:var(--el-color-primary) }
.idb-sub { font-size:12px; color:var(--el-color-info) }
.idb-edit { display:flex; align-items:center; gap:8px; flex-wrap:wrap }
.idb-hint { font-size:12px; color:var(--el-color-info) }
</style>
