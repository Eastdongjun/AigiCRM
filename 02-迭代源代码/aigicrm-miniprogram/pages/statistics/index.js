const { getAnalysis, getDashboardData } = require('../../api/statistics')
const { getScoreRanking } = require('../../api/score')
const { getScopeDepts } = require('../../api/system')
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
  const approvalStats = stats.approvalStats || {}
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
  const hasAnalysis = canCustomer || canFile
  const noModuleAccess = !canCustomer && !canFile && !canScore && !canApproval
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
    hasAnalysis,
    noModuleAccess,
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

  loadStats() {
    if (getApp().globalData.demoMode) {
      const demoAnalysis = {
        totalCustomers: 128,
        yearNew: 36,
        inProtection: 86,
        expiring: 8,
        expired: 5,
        todayExpiring: 2,
        industryStats: { 制造业: 52, 能源: 31, 金融: 18, 政务: 12 },
        monthlyCustomers: [2, 4, 3, 5, 4, 6, 3, 5, 4, 2, 1, 0],
        monthlyFiles: [8, 12, 9, 14, 11, 16, 10, 13, 12, 7, 5, 3]
      }
      this.setStatisticsData({
        stats: enrichDashboardStats({ myCustomers: 128, inProtection: 86, expiring: 8, expired: 5, todayExpiring: 2, monthNew: 12, seaStats: {}, approvalStats: { pending: 3, approvedTotal: 8, rejectedTotal: 1 } }, demoAnalysis),
        analysis: demoAnalysis,
        ...buildTrendState(demoAnalysis),
        officeComparison: [
          { officeName: '华东办事处', customerCount: 46, monthNew: 7, activeRate: 82.6 },
          { officeName: '北方办事处', customerCount: 31, monthNew: 4, activeRate: 77.4 },
          { officeName: '华南办事处', customerCount: 24, monthNew: 3, activeRate: 70.8 }
        ],
        scoreTop5: [
          { realName: '张三', totalScore: 96 },
          { realName: '李四', totalScore: 88 },
          { realName: '王五', totalScore: 76 },
          { realName: '赵六', totalScore: 63 },
          { realName: '钱七', totalScore: 58 }
        ],
        expiringDetails: []
      })
      return Promise.resolve()
    }
    this.setStatisticsData({ loading: true })
    // 【权限门控】各模块按对应查看权限码取数/展示；自定义角色可只授 statistics:view 或其中某几个模块
    const canCustomer = hasPermission('customer:view')
    const canFile = hasPermission('file:view')
    const canScore = hasPermission('score:view')
    const canApproval = hasPermission('approval:view')
    const hasAnalysis = canCustomer || canFile
    this.setStatisticsData({ canCustomer, canFile, canScore, canApproval })
    return Promise.all([
      getDashboardData(),
      hasAnalysis
        ? getAnalysis(this.buildAnalysisParams()).catch((error) => {
            showErrorWithRetry(error, '经营分析加载失败', () => this.loadStats())
            return {}
          })
        : Promise.resolve({}),
      canScore
        ? getScoreRanking({ type: 'personal' }).catch((error) => {
            showErrorWithRetry(error, '学分排行加载失败', () => this.loadStats())
            return []
          })
        : Promise.resolve([])
    ]).then(([data, analysis, ranking]) => this.setStatisticsData({
      stats: enrichDashboardStats(data || {}, analysis || {}),
      analysis: analysis || {},
      ...buildTrendState(analysis || {}, this.data.yearOptions[this.data.selectedYearIndex] || String(CURRENT_YEAR)),
      officeComparison: ((analysis && analysis.officeComparison) || []).slice(0, 3),
      scoreTop5: (ranking || []).slice(0, 5),
      expiringDetails: (data && data.expiringDetails) || []
    }))
      .catch((error) => showErrorWithRetry(error, '统计加载失败', () => this.loadStats()))
      .finally(() => this.setStatisticsData({ loading: false }))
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
