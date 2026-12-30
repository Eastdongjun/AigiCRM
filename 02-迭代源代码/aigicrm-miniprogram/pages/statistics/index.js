const { getAnalysis, getDashboardData, getFileDashboard, getPersonnelDashboard } = require('../../api/statistics')
const { getScoreRanking, getRankingStats } = require('../../api/score')
const { getScopeDepts } = require('../../api/system')
const { getCategoryStats, getScoreboard } = require('../../api/incentive')
const { getFabushiDashboard } = require('../../api/fabushi')
const { getSeaStatistics } = require('../../api/sea')
const { getApprovalStatistics } = require('../../api/approval')
const { getTaskStatistics } = require('../../api/task')
const { getPendingCount, getExpiringList } = require('../../api/reminder')
const { requireLogin, hasPermission } = require('../../utils/auth')
const { whenPermissionsReady } = require('../../utils/permission-ready')
const { showErrorWithRetry } = require('../../utils/feedback')
// 【E6 去重】组织树构建原与 incentive applyOrgs / sea applyDepts 三处同构, 收敛到 utils/tree
const { buildDeptLevelOptions } = require('../../utils/tree')

const MONTH_LABELS = ['1月', '2月', '3月', '4月', '5月', '6月', '7月', '8月', '9月', '10月', '11月', '12月']
const CURRENT_YEAR = new Date().getFullYear()
const YEAR_OPTIONS = [CURRENT_YEAR, CURRENT_YEAR - 1, CURRENT_YEAR - 2].map(String)
const FALLBACK_DEPTS = [
  { id: 1, deptName: '内蒙古大区', deptType: 2, parentId: 0 },
  { id: 11, deptName: '内蒙办', deptType: 3, parentId: 1 },
  { id: 2, deptName: '山西大区', deptType: 2, parentId: 0 },
  { id: 21, deptName: '山西办', deptType: 3, parentId: 2 }
]

function sum(values = []) {
  return values.reduce((total, value) => total + Number(value || 0), 0)
}

function maxValue(values = []) {
  return Math.max(0, ...values.map((value) => Number(value || 0)))
}

function buildMonthlySummary(values = [], selectedYear) {
  const normalized = Array.from({ length: 12 }, (_, index) => Number(values[index] || 0))
  const max = maxValue(normalized)
  const peakIndex = normalized.findIndex((value) => value === max)
  return {
    total: sum(normalized),
    // 【2026-11-01 审计修复】月均分母: 当前年按已过月截断(原恒除以12, 未来月零值拉低当前年月均; 与 PC M9 同口径)
    // 【修复 2026-11-03】该批误引未定义的 state(ReferenceError)——Page 构造期 data 初始化即崩,
    // 统计分析页整页白屏; 改为显式 selectedYear 参数, 缺省=本年(与默认筛选口径一致)
    average: normalized.length ? Math.round(sum(normalized) / (Number(selectedYear || CURRENT_YEAR) === CURRENT_YEAR ? new Date().getMonth() + 1 : 12)) : 0,
    peak: peakIndex >= 0 && max > 0 ? MONTH_LABELS[peakIndex] : '-',
    bars: normalized.map((value, index) => ({
      label: MONTH_LABELS[index],
      value,
      height: max ? Math.max(10, Math.round((value / max) * 100)) : 10
    }))
  }
}

function displayNumber(value) {
  return Number(value || 0)
}

function percent(value, total) {
  if (!total) return 0
  return Math.round((Number(value || 0) / total) * 1000) / 10
}

function buildOfficeRows(rows = []) {
  return (Array.isArray(rows) ? rows : []).map((item, index) => ({
    id: item.id || item.officeName || `office-${index}`,
    officeName: item.officeName || item.name || '未命名办事处',
    summaryText: `本月新增 ${displayNumber(item.monthNew)} · 保护率 ${displayNumber(item.activeRate)}%`,
    customerText: `${displayNumber(item.customerCount)} 家`
  }))
}

function buildScoreRows(rows = []) {
  return (Array.isArray(rows) ? rows : []).map((item, index) => ({
    id: item.id || item.userId || item.realName || `score-${index}`,
    rank: index + 1,
    rankClass: `score-rank rank-${index + 1}`,
    realName: item.realName || item.userName || '未命名人员',
    scoreText: `${displayNumber(item.totalScore)} 分`
  }))
}

function buildExpiringRows(rows = []) {
  return (Array.isArray(rows) ? rows : []).map((item, index) => ({
    id: item.id || item.customerId || item.customerName || `expiring-${index}`,
    customerName: item.customerName || item.name || '未命名客户',
    countdownText: `剩 ${displayNumber(item.daysLeft)} 天`
  }))
}

function enrichDashboardStats(stats = {}, analysis = {}) {
  const myCustomers = Number(stats.myCustomers || analysis.totalCustomers || 0)
  const inProtection = Number(stats.inProtection || analysis.inProtection || 0)
  const expiring = Number(stats.expiring || analysis.expiring || 0)
  const todayExpiring = Number(stats.todayExpiring || analysis.todayExpiring || 0)
  const expired = Number(stats.expired || analysis.expired || 0)
  return {
    ...stats,
    myCustomers,
    inProtection,
    expiring,
    todayExpiring,
    expired,
    protectionRate: percent(inProtection, myCustomers),
    riskTotal: expiring + todayExpiring + expired
  }
}

function buildStatusRows(analysis = {}) {
  const total = Number(analysis.totalCustomers || 0)
  return [
    { key: 'inProtection', label: '保护中', value: Number(analysis.inProtection || 0), pct: percent(analysis.inProtection, total), tone: 'green' },
    { key: 'expiring', label: '即将到期', value: Number(analysis.expiring || 0), pct: percent(analysis.expiring, total), tone: 'orange' },
    { key: 'expired', label: '已超期', value: Number(analysis.expired || 0), pct: percent(analysis.expired, total), tone: 'red' }
  ]
}

function buildIndustryRows(analysis = {}) {
  const entries = Object.entries(analysis.industryStats || {})
    .sort((left, right) => Number(right[1] || 0) - Number(left[1] || 0))
  const total = entries.reduce((count, [, value]) => count + Number(value || 0), 0)
  return entries.map(([name, count], index) => ({
    name,
    count: Number(count || 0),
    pct: percent(count, total),
    rank: index + 1
  }))
}

// 【2026-12-30 双端对齐】PC 统计分析页 10 个模块看板（顺序/权限码与 PC statistics/index.vue 同源）
const DASHBOARDS = [
  { key: 'customer', label: '客户看板', permissions: ['customer:view'] },
  { key: 'file', label: '文件看板', permissions: ['file:view'] },
  { key: 'incentive', label: '四项激励看板', permissions: ['incentive:stats:view', 'incentive:rank:view'] },
  { key: 'fabushi', label: '法布施看板', permissions: ['fabushi:stats:view'] },
  { key: 'personnel', label: '人员看板', permissions: ['system:user:view'] },
  { key: 'score', label: '学分看板', permissions: ['score:view'] },
  { key: 'sea', label: '公海看板', permissions: ['sea:view'] },
  { key: 'approval', label: '审批看板', permissions: ['approval:view'] },
  { key: 'task', label: '任务看板', permissions: ['task:view'] },
  { key: 'reminder', label: '提醒看板', permissions: ['reminder:view'] }
]
const YEAR_FILTER_DASHES = ['customer', 'file', 'incentive', 'score']
const DEPT_FILTER_DASHES = ['customer', 'file']

function formatSize(bytes) {
  const n = Number(bytes || 0)
  if (n >= 1024 * 1024 * 1024) return `${(n / 1024 / 1024 / 1024).toFixed(1)} GB`
  if (n >= 1024 * 1024) return `${(n / 1024 / 1024).toFixed(1)} MB`
  if (n >= 1024) return `${(n / 1024).toFixed(1)} KB`
  return `${n} B`
}

function barPct(value, max) {
  const m = Number(max || 0)
  if (m <= 0) return 0
  return Math.min(100, Math.round((Number(value || 0) / m) * 1000) / 10)
}

function visibleDashTabs(flags, demo) {
  return DASHBOARDS.filter((d) => demo || d.permissions.some((code) => flags[code])).map((d) => ({ key: d.key, label: d.label }))
}

function buildTrendState(analysis = {}, selectedYear) {
  return {
    monthlyCustomerSummary: buildMonthlySummary(analysis.monthlyCustomers || [], selectedYear),
    monthlyFileSummary: buildMonthlySummary(analysis.monthlyFiles || [], selectedYear),
    statusRows: buildStatusRows(analysis),
    industryRows: buildIndustryRows(analysis)
  }
}

function buildStatsView(state = {}) {
  const stats = state.stats || {}
  const analysis = state.analysis || {}
  const approvalStats = state.approvalStats || stats.approvalStats || {}
  const yearOptions = state.yearOptions || YEAR_OPTIONS
  const deptOptions = state.deptOptions || []
  const loading = Boolean(state.loading)
  const yearLabel = yearOptions[state.selectedYearIndex] || '本年'
  const deptLabel = (deptOptions[state.selectedDeptIndex] && deptOptions[state.selectedDeptIndex].label) || '全部部门'
  const riskTotal = Number(stats.riskTotal || 0)
  const protectionRate = Number(stats.protectionRate || 0)
  const pendingApprovals = Number(approvalStats.pending || 0)
  const signalTone = riskTotal > 0 ? 'warning' : (protectionRate >= 70 ? 'stable' : 'watch')
  // 【2026-12-29 按模块权限对应展示】各模块按对应权限码显隐（默认 true：演示模式/未传参兼容旧调用）
  const canCustomer = state.canCustomer !== false
  const canFile = state.canFile !== false
  const canScore = state.canScore !== false
  const canApproval = state.canApproval !== false
  const canIncentive = Boolean(state.canIncentive)
  const canFabushi = Boolean(state.canFabushi)
  const canPersonnel = Boolean(state.canPersonnel)
  const canSea = Boolean(state.canSea)
  const canTask = Boolean(state.canTask)
  const canReminder = Boolean(state.canReminder)
  const hasAnalysis = canCustomer || canFile
  const dashboardTabs = Array.isArray(state.dashboardTabs) ? state.dashboardTabs : []
  const activeDash = state.activeDash || (dashboardTabs[0] && dashboardTabs[0].key) || ''
  const showYearFilter = state.showYearFilter !== undefined ? Boolean(state.showYearFilter) : YEAR_FILTER_DASHES.includes(activeDash)
  const showDeptFilter = state.showDeptFilter !== undefined ? Boolean(state.showDeptFilter) : DEPT_FILTER_DASHES.includes(activeDash)
  const showFilters = state.showFilters !== undefined ? Boolean(state.showFilters) : YEAR_FILTER_DASHES.includes(activeDash)
  const noModuleAccess = state.noModuleAccess !== undefined
    ? Boolean(state.noModuleAccess)
    : (!canCustomer && !canFile && !canScore && !canApproval && !canIncentive && !canFabushi && !canPersonnel && !canSea && !canTask && !canReminder && !dashboardTabs.length)
  // ---- 各模块看板归一化（WXML 只消费视图字段，不写回退/分支） ----
  const fileRaw = state.fileDashboard || {}
  const fileTotal = Number(fileRaw.totalFiles || 0)
  const fileSpaceRows = (fileRaw.spaceCounts || []).map((s) => ({ key: s.key, label: s.label || s.key, count: Number(s.count || 0), pct: barPct(s.count, fileTotal) }))
  const uploaderMax = Math.max(1, ...(fileRaw.topUploaders || []).map((u) => Number(u.count || 0)))
  const fileUploaderRows = (fileRaw.topUploaders || []).map((u, i) => ({ userId: u.userId, index: i + 1, realName: u.realName || ('用户#' + (u.userId || i)), count: Number(u.count || 0), pct: barPct(u.count, uploaderMax) }))
  const fileDash = {
    totalFiles: fileTotal,
    totalSizeText: formatSize(fileRaw.totalSize),
    yearUploaded: Number(fileRaw.yearUploaded || 0),
    monthUploaded: Number(fileRaw.monthUploaded || 0),
    spaceRows: fileSpaceRows,
    uploaderRows: fileUploaderRows,
    showSpaceEmpty: fileSpaceRows.length === 0,
    showUploaderEmpty: fileUploaderRows.length === 0
  }
  const incStats = state.incentiveCategoryStats || {}
  const incRanking = Array.isArray(state.incentiveRanking) ? state.incentiveRanking : []
  const incTop = incRanking.slice(0, 5)
  const incMax = Math.max(1, ...incTop.map((r) => Number(r.totalScore || 0)))
  const incentiveDash = {
    totalFiles: Number(incStats.totalFiles || 0),
    totalScore: Number(incStats.totalScore || 0),
    totalPre: Number(incStats.totalPre || 0),
    totalMid: Number(incStats.totalMid || 0),
    totalPost: Number(incStats.totalPost || 0),
    rankingRows: incTop.map((r, i) => ({
      key: r.userId || ('inc-' + i), index: i + 1, realName: r.realName || ('用户#' + (r.userId || i)),
      officeName: r.officeName || '', scoreText: `${Number(r.totalScore || 0)} 分`,
      extraText: `${Number(r.recordCount || 0)} 条`, pct: barPct(r.totalScore, incMax)
    })),
    showEmpty: incTop.length === 0,
    rankingCountText: `共 ${incRanking.length} 人`
  }
  const fab = state.fabushiDashboard || {}
  const fabTop = (fab.ranking || []).slice(0, 5)
  const fabMax = Math.max(1, ...fabTop.map((m) => Number(m.readCount || 0)))
  const fabushiPeriod = state.fabushiPeriod === 'month' ? 'month' : 'week'
  const fabushiDash = {
    period: fabushiPeriod,
    periodName: fabushiPeriod === 'month' ? '本月' : '本周',
    todayReadUsers: Number(fab.todayReadUsers || 0),
    periodReadUsers: Number(fab.periodReadUsers || 0),
    coverageText: fab.coveragePct == null ? '—' : `${fab.coveragePct}%`,
    periodPosts: Number(fab.periodPosts || 0),
    periodLikes: Number(fab.periodLikes || 0),
    periodComments: Number(fab.periodComments || 0),
    memberRows: fabTop.map((m, i) => ({
      key: m.userId || ('fab-' + i), index: i + 1, userName: m.userName || ('成员#' + (m.userId || i)),
      deptName: m.deptName || '', readText: `${Number(m.readCount || 0)} 次`, pct: barPct(m.readCount, fabMax),
      extraText: `发布 ${Number(m.postCount || 0)} · 木鱼 ${Number(m.likesReceived || 0)}`
    })),
    showEmpty: fabTop.length === 0
  }
  const personnelRaw = state.personnelDashboard || {}
  const pDept = personnelRaw.deptDistribution || []
  const pRole = personnelRaw.roleDistribution || []
  const pDeptMax = Math.max(1, ...pDept.map((d) => Number(d.count || 0)))
  const pRoleMax = Math.max(1, ...pRole.map((r) => Number(r.count || 0)))
  const personnelDash = {
    totalUsers: Number(personnelRaw.totalUsers || 0),
    activeUsers: Number(personnelRaw.activeUsers || 0),
    disabledUsers: Number(personnelRaw.disabledUsers || 0),
    monthNewUsers: Number(personnelRaw.monthNewUsers || 0),
    deptCount: Number(personnelRaw.deptCount || 0),
    positionCount: Number(personnelRaw.positionCount || 0),
    deptRows: pDept.map((d, i) => ({ key: d.deptId || ('dept-' + i), label: d.deptName || '未命名部门', count: Number(d.count || 0), pct: barPct(d.count, pDeptMax) })),
    roleRows: pRole.map((r, i) => ({ key: r.roleName || ('role-' + i), label: r.roleName || '未命名角色', count: Number(r.count || 0), pct: barPct(r.count, pRoleMax) })),
    showDeptEmpty: pDept.length === 0,
    showRoleEmpty: pRole.length === 0
  }
  const scoreDashRaw = state.scoreStats || {}
  const scoreTopRaw = Array.isArray(state.scoreTop5) ? state.scoreTop5 : []
  const scoreMax = Math.max(1, ...scoreTopRaw.map((r) => Number(r.totalScore || 0)))
  const scoreDash = {
    participantCount: Number(scoreDashRaw.participantCount || 0),
    deptCount: Number(scoreDashRaw.deptCount || 0),
    topScore: Number(scoreDashRaw.topScore || 0),
    totalItemCount: Number(scoreDashRaw.totalItemCount || 0),
    rankingRows: scoreTopRaw.map((r, i) => ({
      key: r.userId || ('score-' + i), index: i + 1, realName: r.realName || ('人员#' + (r.userId || i)),
      officeName: r.officeName || '', scoreText: `${Number(r.totalScore || 0)} 分`,
      extraText: `${Number(r.itemCount || 0)} 个文件`, pct: barPct(r.totalScore, scoreMax)
    })),
    showEmpty: scoreTopRaw.length === 0,
    topScoreNameText: scoreDashRaw.topScoreName ? `最高 ${scoreDashRaw.topScoreName}` : ''
  }
  const seaRaw = state.seaStats || stats.seaStats || {}
  const seaDash = {
    total: Number(seaRaw.total || 0), newThisMonth: Number(seaRaw.newThisMonth || 0),
    pendingApproval: Number(seaRaw.pendingApproval || 0), claimedThisMonth: Number(seaRaw.claimedThisMonth || 0)
  }
  const approvalDash = {
    pending: Number(approvalStats.pending || 0), reviewing: Number(approvalStats.reviewing || 0),
    mine: Number(approvalStats.mine || 0), approvedTotal: Number(approvalStats.approvedTotal ?? (approvalStats.approvedThisMonth || 0)),
    rejectedTotal: Number(approvalStats.rejectedTotal ?? (approvalStats.rejectedThisMonth || 0)),
    approvedThisMonth: Number(approvalStats.approvedThisMonth || 0), rejectedThisMonth: Number(approvalStats.rejectedThisMonth || 0)
  }
  const taskRaw = state.taskStats || {}
  const taskDash = {
    pending: Number(taskRaw.pending || 0), todayDue: Number(taskRaw.todayDue || 0),
    overdue: Number(taskRaw.overdue || 0), completedThisMonth: Number(taskRaw.completedThisMonth || 0)
  }
  const reminderRaw = state.reminderStats || {}
  const reminderRows = (reminderRaw.rows || []).slice(0, 5).map((r, i) => ({
    key: r.id || r.customerId || ('rem-' + i), index: i + 1, customerName: r.customerName || '客户',
    remainingText: r.remainingDays != null ? `剩余 ${r.remainingDays} 天` : ''
  }))
  const reminderDash = { pending: Number(reminderRaw.pending || 0), rows: reminderRows, showEmpty: reminderRows.length === 0 }
  const signalRows = []
  if (canCustomer) {
    signalRows.push(
      { key: 'monthNew', label: '本月新增', value: stats.monthNew || 0, tone: 'blue' },
      { key: 'protectionRate', label: '保护率', value: `${protectionRate}%`, tone: protectionRate >= 70 ? 'green' : 'orange' },
      { key: 'riskTotal', label: '风险合计', value: riskTotal, tone: riskTotal > 0 ? 'red' : 'green' }
    )
  }
  if (canApproval) {
    signalRows.push({ key: 'pending', label: '待审批', value: pendingApprovals, tone: pendingApprovals > 0 ? 'orange' : 'green' })
  }
  const signalTitle = canCustomer
    ? (riskTotal > 0 ? '风险优先处理' : (protectionRate >= 70 ? '经营状态稳定' : '保护率待提升'))
    : '审批待处理'
  return {
    refreshLoading: loading,
    refreshText: loading ? '刷新中' : '刷新',
    showLoading: loading,
    loadingText: '统计分析加载中...',
    canCustomer,
    canFile,
    canScore,
    canApproval,
    canIncentive,
    canFabushi,
    canPersonnel,
    canSea,
    canTask,
    canReminder,
    dashboardTabs,
    activeDash,
    showDashTabs: dashboardTabs.length > 0,
    showFilters,
    showYearFilter,
    showDeptFilter,
    hasAnalysis,
    noModuleAccess,
    fileDash,
    incentiveDash,
    fabushiDash,
    personnelDash,
    scoreDash,
    seaDash,
    approvalDash,
    taskDash,
    reminderDash,
    showSignal: signalRows.length > 0,
    // 【2026-10-26 骨架合理化】heroMetrics 胶囊随 hero 压单行移除(本月新增/待审批在经营信号区重复呈现)
    yearLabel,
    deptLabel,
    filterSummary: `${yearLabel} · ${deptLabel}`,
    filterChips: [
      { label: '统计年度', value: yearLabel },
      { label: '组织范围', value: deptLabel }
    ],
    signalSummary: {
      // 【2026-11-06 用户令骨架收口 A 案】删 subtitle(客户数/保护率/待审批 与 tiles+资产卡重复):
      // 信号卡=标题+四格动作数字; 客户数归资产卡大数字、保护期分布归雷达
      className: `stats-signal-card ${signalTone}`,
      title: signalTitle,
      rows: signalRows
    },
    // 【2026-11-06 A 案】资产卡=大数字+进度条(规模唯一出处); 删 badge/红盒/chips/insights——
    // 保护率/风险合计归信号 tile、即将到期/今日到期/保护期归雷达、已超期/年度新增归业务总览
    customerAsset: {
      total: stats.myCustomers || 0,
      protectionWidth: `${stats.protectionRate || 0}%`
    },
    riskTiles: [
      // 【2026-11-06 A 案】保护期分布三格(删「本月新增」格——与信号卡 tile 重复, 且不属保护期语义)
      { tone: 'blue', value: stats.inProtection || 0, label: '保护中' },
      { tone: 'orange', value: stats.expiring || 0, label: '即将到期' },
      { tone: 'red', value: stats.todayExpiring || 0, label: '今日到期' }
    ],
    analysisTiles: [
      { tone: 'blue', value: analysis.totalCustomers || 0, label: '客户总数' },
      { tone: 'green', value: analysis.yearNew || 0, label: '年度新增' },
      { tone: 'orange', value: analysis.expiring || 0, label: '即将到期' },
      { tone: 'red', value: analysis.expired || 0, label: '已超期' }
    ],
    approvalRows: [
      { className: 'pending', value: approvalStats.pending || 0, label: '待审批' },
      // 【体检 P1 2026-10-12】后端统计键是 approvedTotal/rejectedTotal(INV-12 已补全量口径),
      // 此前读 approved/rejected 后端从不写→恒 0; 兼容旧后端回退 ThisMonth(PC 同款 ?? 兜底)
      { className: 'approved', value: approvalStats.approvedTotal ?? (approvalStats.approvedThisMonth || 0), label: '已通过' },
      { className: 'rejected', value: approvalStats.rejectedTotal ?? (approvalStats.rejectedThisMonth || 0), label: '已驳回' }
    ],
    monthlyCustomer: {
      ...state.monthlyCustomerSummary,
      totalText: `全年 ${displayNumber(state.monthlyCustomerSummary && state.monthlyCustomerSummary.total)}`,
      footText: `月均 ${displayNumber(state.monthlyCustomerSummary && state.monthlyCustomerSummary.average)} · 峰值 ${(state.monthlyCustomerSummary && state.monthlyCustomerSummary.peak) || '-'}`
    },
    monthlyFile: {
      ...state.monthlyFileSummary,
      totalText: `全年 ${displayNumber(state.monthlyFileSummary && state.monthlyFileSummary.total)}`,
      footText: `月均 ${displayNumber(state.monthlyFileSummary && state.monthlyFileSummary.average)} · 峰值 ${(state.monthlyFileSummary && state.monthlyFileSummary.peak) || '-'}`
    },
    industryRows: state.industryRows || [],
    showIndustryEmpty: !(state.industryRows || []).length,
    officeRows: buildOfficeRows(state.officeComparison),
    showOfficeEmpty: !(state.officeComparison || []).length,
    scoreRows: buildScoreRows(state.scoreTop5),
    showScoreEmpty: !(state.scoreTop5 || []).length,
    expiringRows: buildExpiringRows(state.expiringDetails),
    showExpiringEmpty: !(state.expiringDetails || []).length
  }
}

Page({
  data: {
    loading: false,
    stats: {},
    yearOptions: YEAR_OPTIONS,
    selectedYearIndex: 0,
    deptOptions: [{ id: '', deptName: '全部部门', label: '全部部门' }],
    selectedDeptIndex: 0,
    deptId: '',
    dashboardTabs: [],
    activeDash: '',
    fabushiPeriod: 'week',
    canCustomer: true,
    canFile: true,
    canScore: true,
    canApproval: true,
    canIncentive: false,
    canFabushi: false,
    canPersonnel: false,
    canSea: false,
    canTask: false,
    canReminder: false,
    fileDashboard: {},
    incentiveCategoryStats: {},
    incentiveRanking: [],
    fabushiDashboard: {},
    personnelDashboard: {},
    scoreStats: {},
    seaStats: {},
    approvalStats: {},
    taskStats: {},
    reminderStats: {},
    analysis: { totalCustomers: 0, yearNew: 0, inProtection: 0, expiring: 0, expired: 0, todayExpiring: 0 },
    monthlyCustomerSummary: buildMonthlySummary([]),
    monthlyFileSummary: buildMonthlySummary([]),
    statusRows: buildStatusRows({}),
    industryRows: [],
    officeComparison: [],
    scoreTop5: [],
    expiringDetails: [],
    statsView: buildStatsView({
      yearOptions: YEAR_OPTIONS,
      selectedYearIndex: 0,
      deptOptions: [{ id: '', deptName: '全部部门', label: '全部部门' }],
      selectedDeptIndex: 0,
      monthlyCustomerSummary: buildMonthlySummary([]),
      monthlyFileSummary: buildMonthlySummary([]),
      industryRows: [],
      officeComparison: [],
      scoreTop5: [],
      expiringDetails: []
    })
  },

  // 【D32 2026-10-04】统一状态写法: 页面内所有状态变更一律走本方法(与指标页 applyState 同一模式),
  // 一次 setData 同时落补丁与重建 statsView, 不再混用裸 setData/嵌套回调等多种写法。
  // 方法名保留 setStatisticsData 不改 applyState: scripts/check-mobile-statistics-contract.sh
  // 与 scripts/miniprogram/verify-statistics-center.mjs 按此方法名做门禁/callMethod, 属对外契约
  setStatisticsData(patch) {
    const next = {
      ...patch,
      statsView: buildStatsView({
        ...this.data,
        ...patch
      })
    }
    this.setData(next)
  },

  onPermissionChanged() {
    // 【BUG-MP-TABBAR-PERM-RACE-20261127 第二批】冷启动回填也会触发本回调: 页面未初始化时交给 onLoad 统一取数, 避免双拉。
    if (!this._loadedOnce) return
    this.loadStats();
  },

  onLoad() {
    if (!requireLogin()) return
    return whenPermissionsReady(() => {
      if (!getApp().globalData.demoMode && !hasPermission('statistics:view')) {
        wx.showToast({ title: '没有统计查看权限', icon: 'none' })
        wx.switchTab({ url: '/pages/home/index' })
        return
      }
      this.loadDepts()
      this.loadStats()
      this._loadedOnce = true
    })
  },

  onPullDownRefresh() {
    this.loadStats().finally(() => wx.stopPullDownRefresh())
  },

  async loadStats() {
    const demo = Boolean(getApp().globalData.demoMode)
    if (demo) {
      const demoAnalysis = {
        totalCustomers: 128,
        yearNew: 36,
        inProtection: 86,
        expiring: 8,
        expired: 5,
        todayExpiring: 2,
        industryStats: { 制造业: 52, 能源: 31, 金融: 18, 政务: 12 },
        monthlyCustomers: [2, 4, 3, 5, 4, 6, 3, 5, 4, 2, 1, 0],
        monthlyFiles: [8, 12, 9, 14, 11, 16, 10, 13, 12, 7, 5, 3],
        officeComparison: [
          { officeName: '华东办事处', customerCount: 46, monthNew: 7, activeRate: 82.6 },
          { officeName: '北方办事处', customerCount: 31, monthNew: 4, activeRate: 77.4 },
          { officeName: '华南办事处', customerCount: 24, monthNew: 3, activeRate: 70.8 }
        ]
      }
      const dashboardTabs = DASHBOARDS.map((d) => ({ key: d.key, label: d.label }))
      const activeDash = dashboardTabs.some((d) => d.key === this.data.activeDash) ? this.data.activeDash : 'customer'
      this.setStatisticsData({
        stats: enrichDashboardStats({ myCustomers: 128, inProtection: 86, expiring: 8, expired: 5, todayExpiring: 2, monthNew: 12, seaStats: { total: 12, newThisMonth: 4, pendingApproval: 2, claimedThisMonth: 5 }, approvalStats: { pending: 3, reviewing: 1, mine: 2, approvedTotal: 8, rejectedTotal: 1, approvedThisMonth: 4, rejectedThisMonth: 1 } }, demoAnalysis),
        analysis: demoAnalysis,
        ...buildTrendState(demoAnalysis),
        officeComparison: demoAnalysis.officeComparison.slice(0, 3),
        scoreTop5: [{ realName: '张三', totalScore: 96 }, { realName: '李四', totalScore: 88 }, { realName: '王五', totalScore: 76 }, { realName: '赵六', totalScore: 63 }, { realName: '钱七', totalScore: 58 }],
        expiringDetails: [],
        canCustomer: true, canFile: true, canScore: true, canApproval: true,
        canIncentive: true, canFabushi: true, canPersonnel: true, canSea: true, canTask: true, canReminder: true,
        dashboardTabs, activeDash,
        noModuleAccess: false,
        showFilters: YEAR_FILTER_DASHES.includes(activeDash),
        showYearFilter: YEAR_FILTER_DASHES.includes(activeDash),
        showDeptFilter: DEPT_FILTER_DASHES.includes(activeDash),
        fileDashboard: { totalFiles: 48, totalSize: 268435456, yearUploaded: 36, monthUploaded: 6, monthly: demoAnalysis.monthlyFiles, spaceCounts: [{ key: 'public', label: '公共空间', count: 20 }, { key: 'private', label: '私人空间', count: 12 }, { key: 'incentive', label: '四项服务', count: 10 }, { key: 'fabushi', label: '法布施', count: 6 }], topUploaders: [{ userId: 1, realName: '张三', count: 12 }, { userId: 2, realName: '李四', count: 8 }] },
        incentiveCategoryStats: { totalFiles: 18, totalScore: 620, totalPre: 90, totalMid: 260, totalPost: 270 },
        incentiveRanking: [{ userId: 1, realName: '张三', officeName: '华东办', totalScore: 96, recordCount: 6 }, { userId: 2, realName: '李四', officeName: '北方办', totalScore: 88, recordCount: 5 }],
        fabushiDashboard: { todayReadUsers: 12, periodReadUsers: 26, coveragePct: 86, periodPosts: 8, periodLikes: 32, periodComments: 11, ranking: [{ userId: 1, userName: '张三', deptName: '华东办', readCount: 18, postCount: 3, likesReceived: 9 }] },
        personnelDashboard: { totalUsers: 29, activeUsers: 27, disabledUsers: 2, monthNewUsers: 1, deptCount: 6, positionCount: 8, deptDistribution: [{ deptId: 1, deptName: '华东大区', count: 12 }, { deptId: 2, deptName: '北方大区', count: 9 }], roleDistribution: [{ roleName: '销售员', count: 20 }, { roleName: '销售总监', count: 4 }] },
        scoreStats: { participantCount: 20, deptCount: 5, topScore: 96, totalItemCount: 36, topScoreName: '张三' },
        seaStats: { total: 12, newThisMonth: 4, pendingApproval: 2, claimedThisMonth: 5 },
        approvalStats: { pending: 3, reviewing: 1, mine: 2, approvedTotal: 8, rejectedTotal: 1, approvedThisMonth: 4, rejectedThisMonth: 1 },
        taskStats: { pending: 5, todayDue: 1, overdue: 0, completedThisMonth: 7 },
        reminderStats: { pending: 3, rows: [{ id: 1, customerName: '示例客户A', remainingDays: 12 }] }
      })
      return Promise.resolve()
    }
    this.setStatisticsData({ loading: true })
    const flags = {
      'customer:view': hasPermission('customer:view'),
      'file:view': hasPermission('file:view'),
      'incentive:stats:view': hasPermission('incentive:stats:view'),
      'incentive:rank:view': hasPermission('incentive:rank:view'),
      'fabushi:stats:view': hasPermission('fabushi:stats:view'),
      'system:user:view': hasPermission('system:user:view'),
      'score:view': hasPermission('score:view'),
      'sea:view': hasPermission('sea:view'),
      'approval:view': hasPermission('approval:view'),
      'task:view': hasPermission('task:view'),
      'reminder:view': hasPermission('reminder:view')
    }
    const canCustomer = flags['customer:view']
    const canFile = flags['file:view']
    const canIncentive = flags['incentive:stats:view'] || flags['incentive:rank:view']
    const canFabushi = flags['fabushi:stats:view']
    const canPersonnel = flags['system:user:view']
    const canScore = flags['score:view']
    const canSea = flags['sea:view']
    const canApproval = flags['approval:view']
    const canTask = flags['task:view']
    const canReminder = flags['reminder:view']
    const dashboardTabs = visibleDashTabs(flags, false)
    const activeDash = dashboardTabs.some((d) => d.key === this.data.activeDash) ? this.data.activeDash : ((dashboardTabs[0] && dashboardTabs[0].key) || '')
    const showFilters = YEAR_FILTER_DASHES.includes(activeDash)
    const patch = {
      canCustomer, canFile, canIncentive, canFabushi, canPersonnel, canScore, canSea, canApproval, canTask, canReminder,
      dashboardTabs, activeDash, noModuleAccess: dashboardTabs.length === 0,
      showFilters, showYearFilter: showFilters, showDeptFilter: DEPT_FILTER_DASHES.includes(activeDash)
    }
    this.setStatisticsData(patch)
    const safe = (promise, label) => Promise.resolve(promise).catch((error) => {
      showErrorWithRetry(error, label, () => this.loadStats())
      return null
    })
    try {
      const year = this.data.yearOptions[this.data.selectedYearIndex] || String(CURRENT_YEAR)
      const params = this.buildAnalysisParams()
      const period = `${year}全年`
      let dataPatch = {}
      if (activeDash === 'customer') {
        const [baseData, analysis] = await Promise.all([safe(getDashboardData(), '统计加载失败'), safe(getAnalysis(params), '经营分析加载失败')])
        const safeAnalysis = analysis || {}
        dataPatch = {
          stats: enrichDashboardStats(baseData || {}, safeAnalysis),
          analysis: safeAnalysis,
          ...buildTrendState(safeAnalysis, year),
          officeComparison: ((safeAnalysis && safeAnalysis.officeComparison) || []).slice(0, 3),
          expiringDetails: (baseData && baseData.expiringDetails) || []
        }
      } else if (activeDash === 'file') {
        const fileDashboard = await safe(getFileDashboard(params), '文件看板加载失败')
        const f = fileDashboard || {}
        dataPatch = { fileDashboard: f, monthlyFileSummary: buildMonthlySummary(f.monthly || [], year) }
      } else if (activeDash === 'incentive') {
        const [categoryStats, scoreboard] = await Promise.all([
          canIncentive && flags['incentive:stats:view'] ? safe(getCategoryStats({ period }), '激励统计加载失败') : Promise.resolve(null),
          safe(getScoreboard({ period }), '激励排行加载失败')
        ])
        dataPatch = { incentiveCategoryStats: categoryStats || {}, incentiveRanking: Array.isArray(scoreboard) ? scoreboard : [] }
      } else if (activeDash === 'fabushi') {
        dataPatch = { fabushiDashboard: (await safe(getFabushiDashboard(this.data.fabushiPeriod === 'month' ? 'month' : 'week'), '法布施看板加载失败')) || {} }
      } else if (activeDash === 'personnel') {
        dataPatch = { personnelDashboard: (await safe(getPersonnelDashboard(), '人员看板加载失败')) || {} }
      } else if (activeDash === 'score') {
        const [stats, ranking] = await Promise.all([
          safe(getRankingStats({ period }), '学分统计加载失败'),
          safe(getScoreRanking({ type: 'personal', period }), '学分排行加载失败')
        ])
        dataPatch = { scoreStats: stats || {}, scoreTop5: Array.isArray(ranking) ? ranking : [] }
      } else if (activeDash === 'sea') {
        dataPatch = { seaStats: (await safe(getSeaStatistics(), '公海看板加载失败')) || {} }
      } else if (activeDash === 'approval') {
        dataPatch = { approvalStats: (await safe(getApprovalStatistics(), '审批看板加载失败')) || {} }
      } else if (activeDash === 'task') {
        dataPatch = { taskStats: (await safe(getTaskStatistics(), '任务看板加载失败')) || {} }
      } else if (activeDash === 'reminder') {
        const [pending, expiring] = await Promise.all([
          safe(getPendingCount(), '提醒看板加载失败'),
          safe(getExpiringList({ current: 1, size: 5 }), '到期客户加载失败')
        ])
        const rows = Array.isArray(expiring) ? expiring : ((expiring && (expiring.records || expiring.rows || expiring.list)) || [])
        dataPatch = { reminderStats: { pending: Number(pending || 0), rows } }
      }
      this.setStatisticsData(dataPatch)
    } catch (error) {
      showErrorWithRetry(error, '统计加载失败', () => this.loadStats())
    } finally {
      this.setStatisticsData({ loading: false })
    }
  },

  switchFabushiPeriod(e) {
    const period = e.currentTarget.dataset.period === 'month' ? 'month' : 'week'
    if (period === this.data.fabushiPeriod) return Promise.resolve()
    this.setStatisticsData({ fabushiPeriod: period })
    return this.loadStats()
  },

  switchDashboard(e) {
    const key = e.currentTarget.dataset.key
    if (!key || key === this.data.activeDash) return
    const allowed = (this.data.dashboardTabs || []).some((item) => item.key === key)
    if (!allowed) return Promise.resolve()
    this.setStatisticsData({ activeDash: key })
    return this.loadStats()
  },

  buildAnalysisParams() {
    const year = this.data.yearOptions[this.data.selectedYearIndex] || String(CURRENT_YEAR)
    const dept = this.data.deptOptions[this.data.selectedDeptIndex]
    const params = { year }
    if (dept && dept.id) params.deptId = dept.id
    return params
  },

  loadDepts() {
    if (getApp().globalData.demoMode) {
      this.applyDepts(FALLBACK_DEPTS)
      return
    }
    // 【PR-04】真实模式接口失败：报错并只保留"全部部门"，不回退演示部门
    // 【2026-11-01 审计修复】改范围感知部门树(/common/scope/depts, 与 PC 同源)——
    // 原 /system/depts 全量, 用户可选到数据范围外部门(选了名义与实际统计不符且无提示)
    getScopeDepts().then((rows) => {
      this.applyDepts(rows || [])
    }).catch((error) => {
      showErrorWithRetry(error, '部门加载失败，请重试', () => this.loadDepts())
      this.applyDepts([])
    })
  },

  applyDepts(list) {
    // 组织树构建共用 utils/tree.js(incentive/sea/statistics 三处同构), statistics 侧用默认"全部部门"口径
    const result = buildDeptLevelOptions(list)
    const selectedDeptIndex = Math.min(this.data.selectedDeptIndex, result.length - 1)
    // 【D32】并入 setStatisticsData: 原先裸 setData + 回调里二次 setData 重建视图, 现一次完成
    this.setStatisticsData({ deptOptions: result, selectedDeptIndex })
  },

  chooseYear(e) {
    this.setStatisticsData({ selectedYearIndex: Number(e.detail.value) || 0 })
    this.loadStats()
  },

  chooseDept(e) {
    const index = Number(e.detail.value) || 0
    const dept = this.data.deptOptions[index]
    this.setStatisticsData({ selectedDeptIndex: index, deptId: dept && dept.id ? dept.id : '' })
    this.loadStats()
  },

  refresh() { this.loadStats() },
  openDetail() { wx.navigateTo({ url: '/pages/statistics/detail/index' }) }
})
