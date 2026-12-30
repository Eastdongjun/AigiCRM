const { loadCurrentUser } = require('../../api/auth')
const { getExpiringList, getPendingCount, getReminderList } = require('../../api/reminder')
const { getDashboardData, getTeamActivities, getWeeklyStats } = require('../../api/statistics')
const { getReadStats } = require('../../api/incentive')
const { approveApproval, getApprovalList, getApprovalStatistics, rejectApproval } = require('../../api/approval')
const { homeCards, reminderRecords, approvalRecords } = require('../../data/demo')
const { hasPermission, requireLogin } = require('../../utils/auth')
const { isAuthReady, ensurePermissionsReady } = require('../../utils/permission-ready')
const permissionRefresh = require('../../utils/permission-refresh')
// 【字面量收敛第一批 2026-11-12】权限码走生成物单源(statistics:view 两处保留字面量供 dashboard 契约钉)
const { PERMISSION_CODES } = require('../../generated/permission-codes')
const { approvalTypeLabel, pendingStatus } = require('../../utils/label-maps')
const { showError } = require('../../utils/feedback')
const { getTaskStatistics } = require('../../api/task')
// 系统名称跟着系统配置走（2026-12-18：和年份无关）
const { brandName } = require('../../utils/brand-name')

function formatToday(date = new Date()) {
  const weekdays = ['星期日', '星期一', '星期二', '星期三', '星期四', '星期五', '星期六']
  return {
    date: `${date.getMonth() + 1}月${date.getDate()}日`,
    weekday: weekdays[date.getDay()],
    greeting: date.getHours() < 12 ? '早上好' : date.getHours() < 18 ? '下午好' : '晚上好'
  }
}

function formatRelativeTime(time) {
  if (!time) return ''
  const raw = String(time)
  const iso = raw.endsWith('Z') ? raw : (raw.includes('T') ? `${raw}Z` : `${raw.replace(' ', 'T')}Z`)
  const ts = new Date(iso).getTime()
  if (!Number.isFinite(ts)) return raw
  const diff = Math.max(0, Date.now() - ts)
  const minutes = Math.floor(diff / 60000)
  if (minutes < 1) return '刚刚'
  if (minutes < 60) return `${minutes}分钟前`
  const hours = Math.floor(minutes / 60)
  if (hours < 24) return `${hours}小时前`
  const days = Math.floor(hours / 24)
  if (days === 1) return '昨天'
  if (days < 7) return `${days}天前`
  return new Date(ts).toLocaleDateString()
}

function reminderTypeText(type) {
  const key = String(type || '').toLowerCase()
  const labels = {
    expiring: '到期提醒',
    expire: '到期提醒',
    protect_expiring: '到期提醒',
    invoice: '开票提醒',
    invoice_overdue: '开票超期提醒',
    invoice_never: '待首次开票提醒',
    share_to: '客户已分享给你',
    share_by: '你分享了客户',
    share_owner: '你的客户被分享',
    follow: '跟进提醒'
  }
  return labels[key] || (type ? String(type) : '提醒')
}

function buildExpiringRow(item, index) {
  return {
    ...item,
    viewId: item.id || item.customerId || `expiring-${index}`,
    ownerExpireText: `${item.ownerName || '负责人'} · 到期 ${item.expireDate || '-'}`,
    remainingText: `剩 ${item.remainingDays || '--'} 天`
  }
}

function buildWeeklyBars(items) {
  const list = Array.isArray(items) ? items : []
  const max = Math.max(1, ...list.map((item) => Number(item && item.value) || 0))
  return list.map((item, index) => {
    const value = Number(item && item.value) || 0
    const label = (item && item.label) || `W${index + 1}`
    return {
      key: `${label}-${index}`,
      label,
      value,
      valueText: String(value),
      width: `${Math.round((value / max) * 1000) / 10}%`,
      currentClass: label === '本周' ? 'is-current' : ''
    }
  })
}

function buildApprovalSummaryRows(summary = {}) {
  return [
    { key: 'pending', label: '待我审批', valueText: String(Number(summary.pending) || 0) },
    { key: 'mine', label: '我发起的', valueText: String(Number(summary.mine) || 0) },
    { key: 'approvedThisMonth', label: '本月通过', valueText: String(Number(summary.approvedThisMonth) || 0) },
    { key: 'rejectedThisMonth', label: '本月驳回', valueText: String(Number(summary.rejectedThisMonth) || 0) }
  ]
}

function buildApprovalRows(items, state = {}) {
  return (Array.isArray(items) ? items : []).slice(0, 3).map((item, index) => {
    const status = item.status || item.approvalStatus || 'pending'
    const type = item.type || item.approvalType || 'unknown'
    const isPending = pendingStatus(status)
    const isCurrentApprover = item.currentApprover !== false
    const showApprove = Boolean(state.canApprove && isPending && isCurrentApprover)
    const showReject = Boolean(state.canReject && isPending && isCurrentApprover)
    return {
      key: item.id || `approval-${index}`,
      id: item.id,
      titleText: `${approvalTypeLabel(type)} · ${item.customerName || '—'}`,
      metaText: `${item.applicantName || item.createByName || item.creatorName || '申请人'} · ${formatRelativeTime(item.createdAt)}`,
      showApprove,
      showReject,
      showActions: showApprove || showReject
    }
  })
}

function buildHomeView(state = {}) {
  const expiringRows = (state.expiring || []).map(buildExpiringRow)
  const reminderRows = (state.pendingReminders || []).map((item, index) => {
    const type = item.type || item.reminderType || 'follow'
    return {
      key: item.id || item.reminderId || `reminder-${index}`,
      id: item.id || item.reminderId,
      customerId: item.customerId,
      titleText: item.customerName || (item.customer && item.customer.customerName) || item.title || '未命名提醒',
      metaText: `${reminderTypeText(type)} · ${formatRelativeTime(item.createdAt || item.createTime)}`,
      descText: item.content || item.remark || ''
    }
  })
  const activityRows = (state.teamActivities || []).map((item, index) => ({
    key: `activity-${index}`,
    titleText: item.title || '团队动态',
    metaText: [item.user, item.dept, formatRelativeTime(item.time)].filter(Boolean).join(' · ')
  }))
  const weeklyCustomerRows = buildWeeklyBars(state.weeklyCustomer)
  const weeklyFileRows = buildWeeklyBars(state.weeklyFile)
  const weeklyCustomerTotal = weeklyCustomerRows.reduce((total, item) => total + item.value, 0)
  const weeklyFileTotal = weeklyFileRows.reduce((total, item) => total + item.value, 0)
  const readRaw = state.readStats || {}
  const readCount = Number(readRaw.myReadCount) || 0
  const readTotal = Number(readRaw.myReadTotal) || 0
  const showWeeklyCustomer = Boolean(state.canViewCustomer && weeklyCustomerRows.length)
  const showWeeklyFile = Boolean(state.canViewFile && weeklyFileRows.length)
  const showReadStats = Boolean(state.canViewReadStats)
  const showApproval = Boolean(state.canViewApproval)
  const approvalRows = buildApprovalRows(state.approvalList, state)
  const showTeamActivities = Boolean(state.canViewTeam)
  const showReminderPanel = Boolean(state.canViewReminder)
  return {
    expiringRows,
    expiringCountText: String(expiringRows.length),
    showExpiringEmpty: expiringRows.length === 0,
    reminderRows,
    showReminderEmpty: reminderRows.length === 0,
    showReminderPanel,
    activityRows,
    showActivityEmpty: activityRows.length === 0,
    showTeamActivities,
    weeklyCustomerRows,
    weeklyFileRows,
    weeklyCustomerTotalText: String(weeklyCustomerTotal),
    weeklyFileTotalText: String(weeklyFileTotal),
    showWeeklyCustomer,
    showWeeklyFile,
    showWeeklySection: showWeeklyCustomer || showWeeklyFile,
    readStats: {
      readText: `${readCount}/${readTotal}`,
      hintText: '本月激励资料阅读（重复打开计一次）'
    },
    showReadStats,
    approvalSummaryRows: buildApprovalSummaryRows(state.approvalSummary),
    approvalRows,
    showApproval,
    showApprovalEmpty: approvalRows.length === 0
  }
}

/** 客户结构图：我的客户=总数，保护/即将到期/超期三段互斥，百分比相对总数 */
function buildOverview(cards) {
  const list = Array.isArray(cards) ? cards : []
  const total = Number(list[0] && list[0][0]) || 0
  const tones = ['primary', 'warn', 'danger']
  const rows = list.slice(1, 4).map((pair, index) => {
    const count = Number(pair && pair[0]) || 0
    const percent = total > 0 ? Math.round((count / total) * 1000) / 10 : 0
    return {
      label: (pair && pair[1]) || ['在保护期', '即将到期', '已超期'][index],
      valueText: String(count),
      percentText: `${percent}%`,
      barWidth: `${Math.min(100, percent)}%`,
      tone: tones[index],
      showBar: count > 0
    }
  })
  const protection = Number(list[1] && list[1][0]) || 0
  return {
    total,
    totalText: String(total),
    rows,
    protectionRate: total > 0 ? Math.round((protection / total) * 100) : 0,
    warnText: String(Number(list[2] && list[2][0]) || 0),
    expiredText: String(Number(list[3] && list[3][0]) || 0),
    todayExpiringText: String(Number(list[4] && list[4][0]) || 0)
  }
}

function emptyHomePatch() {
  return {
    cards: [],
    overview: buildOverview([]),
    taskSummary: '',
    pendingCount: 0,
    expiring: [],
    pendingReminders: [],
    weeklyCustomer: [],
    weeklyFile: [],
    readStats: {},
    teamActivities: [],
    approvalSummary: {},
    approvalList: []
  }
}

Page({
  data: {
    cards: homeCards,
    userName: '未登录',
    userInitial: '未',
    orgName: '',
    roleName: '',
    appName: brandName(),
    pendingCount: 0,
    taskSummary: '',
    expiring: [],
    pendingReminders: [],
    weeklyCustomer: [],
    weeklyFile: [],
    readStats: {},
    teamActivities: [],
    approvalSummary: {},
    approvalList: [],
    canViewDashboard: false,
    canViewCustomer: false,
    canViewFile: false,
    canViewTask: false,
    canViewReminder: false,
    canViewApproval: false,
    canApprove: false,
    canReject: false,
    canViewReadStats: false,
    canViewTeam: false,
    showDashboardCards: false,
    today: formatToday(),
    overview: buildOverview(homeCards),
    homeView: buildHomeView({})
  },

  applyState(patch) {
    const next = { ...this.data, ...patch }
    this.setData({ ...patch, overview: buildOverview(next.cards), homeView: buildHomeView(next) })
  },

  onLoad() {
    if (!requireLogin()) return
    const app = getApp()
    this.setData({ appName: app.globalData.appName || brandName() })
    if (app.globalData.demoMode) {
      const demoApprovals = approvalRecords.slice(0, 3)
      this.applyState({
        userName: '张三',
        userInitial: '张',
        orgName: '晋蒙业务部',
        roleName: '业务员',
        canViewDashboard: true,
        canViewCustomer: true,
        canViewFile: true,
        canViewTask: true,
        canViewReminder: true,
        canViewApproval: true,
        canApprove: true,
        canReject: true,
        canViewReadStats: true,
        canViewTeam: true,
        showDashboardCards: true,
        pendingCount: reminderRecords.filter((item) => item.status === 'pending').length,
        expiring: reminderRecords.filter((item) => item.expireDate),
        pendingReminders: reminderRecords.filter((item) => item.status === 'pending' && !item.expireDate),
        weeklyCustomer: [
          { label: 'W1', value: 2 }, { label: 'W2', value: 4 }, { label: 'W3', value: 3 }, { label: '本周', value: 5 }
        ],
        weeklyFile: [
          { label: 'W1', value: 6 }, { label: 'W2', value: 9 }, { label: 'W3', value: 7 }, { label: '本周', value: 8 }
        ],
        readStats: { myReadCount: 12, myReadTotal: 15 },
        teamActivities: [
          { title: '新增客户 · 山西晋能集团中阳煤业', user: '张三', dept: '晋蒙业务部', time: '2026-09-05T10:30:00' }
        ],
        approvalSummary: { pending: 1, mine: 2, approvedThisMonth: 3, rejectedThisMonth: 1 },
        approvalList: demoApprovals
      })
      return
    }
    this.loadHomeData()
  },

  // 系统名称是启动时异步读到的（也可能读得比这个页面晚）：读到以后这里被调一次，名称跟着换
  onBrandNameChanged() {
    this.setData({ appName: brandName() })
  },

  // 【2026-09-20 功能体检】tab 页数据仅 onLoad 加载一次, 处理提醒/任务后回首页全为旧数;
  // 对齐 incentive/approval 的 onShow 刷新模式(PR-12 首批同款): 首显后每次显示刷新
  onShow() {
    // 【2026-10-24 自定义 tabBar】每页独立实例, onShow 同步选中态(勿删, 否则选中滞留旧页)
    if (typeof this.getTabBar === 'function' && this.getTabBar()) this.getTabBar().setData({ selected: 0 })
    if (!this._loadedOnce) {
      this._loadedOnce = true
      this._permVersion = permissionRefresh.getVersion()
      return
    }
    if (this._permVersion !== permissionRefresh.getVersion()) {
      // 权限变化：绕过节流，立即刷新入口/看板
      this._permVersion = permissionRefresh.getVersion()
      this._lastShowTs = 0
    }
    // 【容量止血 2026-10-05】onShow 30s 节流：微信每次返回页面/切前台都触发 onShow，
    // 无节流时首页 4 个请求被高频放大(容量评估流量模型专项)；30s 内的回流不重拉，
    // 只拦 onShow 重入 —— 下拉刷新(onPullDownRefresh)是显式刷新路径, 不受限。
    const now = Date.now()
    if (now - (this._lastShowTs || 0) < 30000) return
    this._lastShowTs = now
    if (!getApp().globalData.demoMode) this.loadHomeData()
  },

  onPermissionChanged() {
    this._permVersion = permissionRefresh.getVersion()
    this._lastShowTs = 0
    if (!getApp().globalData.demoMode) this.loadHomeData()
  },

  // 【PM4 2026-10-07】首页节流后补手动刷新手段: 处理提醒/任务回来数据陈旧时下拉自救。
  // _lastShowTs 置 0 = 绕过 onShow 节流一次并重新起算(下拉后紧随的首次回流重拉,
  // 之后恢复节流);显式刷新不受 30s 节流限制(节流只拦 onShow 重入)。
  onPullDownRefresh() {
    this._lastShowTs = 0
    if (getApp().globalData.demoMode) {
      // 演示模式无接口可拉,数据在 onLoad 已固定,直接收起下拉动画
      wx.stopPullDownRefresh()
      return
    }
    this.loadHomeData().then(() => wx.stopPullDownRefresh())
  },

  loadHomeData() {
    // 【2026-11-12 裁决A】统计单键统一: dashboard:view 退役, 统计卡片门禁仅看 statistics:view
    const canViewDashboard = hasPermission('statistics:view')
    const canViewCustomer = hasPermission('customer:view')
    const canViewFile = hasPermission('file:view')
    const canViewTask = hasPermission('task:view')
    const canViewReminder = hasPermission('reminder:view')
    const canViewApproval = hasPermission('approval:view')
    const canApprove = hasPermission('approval:approve')
    const canReject = hasPermission('approval:reject')
    const canViewReadStats = hasPermission('incentive:read-stats')
    const canViewTeam = canViewDashboard
    const showDashboardCards = canViewDashboard && canViewCustomer
    const seq = (this._homeReqSeq = (this._homeReqSeq || 0) + 1)
    const isCurrent = () => seq === this._homeReqSeq
    this.applyState({
      ...emptyHomePatch(),
      canViewDashboard,
      canViewCustomer,
      canViewFile,
      canViewTask,
      canViewReminder,
      canViewApproval,
      canApprove,
      canReject,
      canViewReadStats,
      canViewTeam,
      showDashboardCards
    })
    // 【PM4 2026-10-07】各请求收进 tasks 并聚合返回: 下拉刷新(onPullDownRefresh)用它收尾
    // stopPullDownRefresh;各链路自带 catch(错误已在各自分支处理), 聚合结果恒 resolve
    const tasks = []
    if (showDashboardCards) {
      tasks.push(getDashboardData().then((dashboard) => {
        if (!isCurrent()) return
        this.applyState({ showDashboardCards: true, cards: [
          [dashboard.myCustomers || 0, '我的客户'],
          [dashboard.inProtection || 0, '在保护期'],
          [dashboard.expiring || 0, '即将到期'],
          [dashboard.expired || 0, '已超期'],
          [dashboard.todayExpiring || 0, '今日到期']
        ] })
      }).catch((error) => {
        if (!isCurrent()) return
        this.setData({ showDashboardCards: false })
        showError(error, '看板数据加载失败')
      }))
    }

    if (canViewDashboard && (canViewCustomer || canViewFile)) {
      tasks.push(getWeeklyStats().then((payload) => {
        if (!isCurrent()) return
        const weekly = payload || {}
        this.applyState({
          weeklyCustomer: canViewCustomer ? (weekly.customerWeeks || []) : [],
          weeklyFile: canViewFile ? (weekly.fileWeeks || []) : []
        })
      }).catch((error) => {
        if (!isCurrent()) return
        this.applyState({ weeklyCustomer: [], weeklyFile: [] })
        showError(error, '周统计加载失败')
      }))
    }

    if (canViewDashboard) {
      tasks.push(getTeamActivities().then((rows) => {
        if (!isCurrent()) return
        this.applyState({ teamActivities: Array.isArray(rows) ? rows : [] })
      }).catch((error) => {
        if (!isCurrent()) return
        this.applyState({ teamActivities: [] })
        showError(error, '团队动态加载失败')
      }))
    }

    // 【PR-10 前端】我的待办任务数量(首页显示,不加底部菜单)；后端要求 task:view
    if (canViewTask) {
      tasks.push(getTaskStatistics().then((stats) => {
        if (!isCurrent()) return
        const pending = (stats && stats.pending) || 0
        const overdue = (stats && stats.overdue) || 0
        this.setData({
          taskSummary: pending > 0
            ? (overdue > 0 ? `待办 ${pending} 件(逾期 ${overdue})` : `待办 ${pending} 件`)
            : ''
        })
      }).catch(() => {
        if (!isCurrent()) return
        this.setData({ taskSummary: '' })
      }))
    }

    const userPromise = loadCurrentUser().then((user) => {
      if (!isCurrent()) return user
      const userName = user.realName || user.username || '当前用户'
      this.setData({
        userName,
        userInitial: userName ? userName.slice(0, 1) : '用',
        orgName: user.deptName || '',
        roleName: user.roleName || ''
      })
      return user
    }).catch((error) => {
      if (!isCurrent()) return null
      this.setData({ userName: '未登录', userInitial: '未' })
      showError(error, '用户信息加载失败')
      return null
    })
    tasks.push(userPromise)

    if (canViewReadStats) {
      tasks.push(userPromise.then((user) => {
        if (!isCurrent() || !user) return null
        return getReadStats().then((rows) => {
          if (!isCurrent()) return
          const userId = user.id
          const list = Array.isArray(rows) ? rows : []
          const mine = list.find((row) => String(row.userId) === String(userId)) || {}
          this.applyState({
            readStats: {
              myReadCount: Number(mine.readCount) || 0,
              myReadTotal: Number(mine.publishedCount) || 0
            }
          })
        }).catch((error) => {
          if (!isCurrent()) return
          this.applyState({ readStats: {} })
          showError(error, '阅读统计加载失败')
        })
      }))
    }

    if (canViewReminder) {
      tasks.push(getPendingCount().then((count) => {
        if (isCurrent()) this.setData({ pendingCount: count || 0 })
      }).catch((error) => {
        if (isCurrent()) {
          this.setData({ pendingCount: 0 })
          showError(error, '提醒数量加载失败')
        }
      }))
      tasks.push(getExpiringList({ current: 1, size: 5 }).then((page) => {
        if (!isCurrent()) return
        this.applyState({ expiring: (page.records || page.list || page.rows || []).slice(0, 5) })
      }).catch((error) => {
        if (isCurrent()) showError(error, '到期提醒加载失败')
      }))
      tasks.push(getReminderList({ current: 1, size: 5, status: 'pending' }).then((page) => {
        if (!isCurrent()) return
        this.applyState({ pendingReminders: (page.records || page.list || page.rows || []).slice(0, 5) })
      }).catch((error) => {
        if (isCurrent()) showError(error, '待处理提醒加载失败')
      }))
    }

    if (canViewApproval) {
      tasks.push(getApprovalStatistics().then((stats) => {
        if (isCurrent()) this.applyState({ approvalSummary: stats || {} })
      }).catch((error) => {
        if (isCurrent()) {
          this.applyState({ approvalSummary: {} })
          showError(error, '审批统计加载失败')
        }
      }))
      tasks.push(getApprovalList({ current: 1, size: 3, tab: 'pending' }).then((page) => {
        if (!isCurrent()) return
        const rows = (page && (page.records || page.list || page.rows)) || []
        this.applyState({ approvalList: rows.slice(0, 3) })
      }).catch((error) => {
        if (isCurrent()) {
          this.applyState({ approvalList: [] })
          showError(error, '待审批加载失败')
        }
      }))
    }
    return Promise.all(tasks)
  },

  handleHomeApproval(e, action) {
    const id = e.currentTarget.dataset.id
    const item = (this.data.approvalList || []).find((row) => String(row.id) === String(id))
    if (!item) return Promise.resolve()
    if (action === 'approve' && !this.data.canApprove) return Promise.resolve()
    if (action === 'reject' && !this.data.canReject) return Promise.resolve()
    if (getApp().globalData.demoMode) {
      const approvalList = (this.data.approvalList || []).filter((row) => String(row.id) !== String(id))
      this.applyState({ approvalList })
      wx.showToast({ title: action === 'approve' ? '已通过' : '已驳回', icon: 'success' })
      return Promise.resolve()
    }
    const request = action === 'approve' ? approveApproval : rejectApproval
    return request(id, {}).then(() => {
      wx.showToast({ title: action === 'approve' ? '已通过' : '已驳回', icon: 'success' })
      return this.loadHomeData()
    }).catch((error) => showError(error, action === 'approve' ? '审批失败' : '驳回失败'))
  },

  approveHome(e) {
    return this.handleHomeApproval(e, 'approve')
  },

  rejectHome(e) {
    return this.handleHomeApproval(e, 'reject')
  },

  openApprovalDetail(e) {
    const id = e.currentTarget.dataset.id
    if (id) wx.navigateTo({ url: `/pages/approval/detail/index?id=${id}` })
  },

  openTask() {
    // 【BUG-MP-TABBAR-PERM-RACE-20261127 第二批】权限未回填时等回填再判, 避免冷启动误弹"没有权限"
    if (!isAuthReady()) return ensurePermissionsReady().then(() => this.openTask())
    if (!hasPermission('task:view') && !getApp().globalData.demoMode) {
      wx.showToast({ title: '没有任务查看权限', icon: 'none' })
      return
    }
    wx.navigateTo({ url: '/pages/task/index' })
  },

  openIncentive() {
    // 【BUG-MP-TABBAR-PERM-RACE-20261127 第二批】权限未回填时等回填再判, 避免冷启动误弹"没有权限"
    if (!isAuthReady()) return ensurePermissionsReady().then(() => this.openIncentive())
    if (!hasPermission(PERMISSION_CODES.INCENTIVE_VIEW) && !getApp().globalData.demoMode) {
      wx.showToast({ title: '没有四项服务查看权限', icon: 'none' })
      return
    }
    wx.switchTab({ url: '/pages/incentive/home/index' }) // tabBar 页必须 switchTab, navigateTo 会被微信拒绝(死按钮)【2026-10-23 拆分: tabBar=轻量客户记录】
  },

  openIncentiveUpload() {
    // 【BUG-MP-TABBAR-PERM-RACE-20261127 第二批】权限未回填时等回填再判, 避免冷启动误弹"没有权限"
    if (!isAuthReady()) return ensurePermissionsReady().then(() => this.openIncentiveUpload())
    if (!hasPermission(PERMISSION_CODES.INCENTIVE_ADD) && !getApp().globalData.demoMode) {
      wx.showToast({ title: '没有四项服务上传权限', icon: 'none' })
      return
    }
    wx.navigateTo({ url: '/pages/incentive/upload/index' })
  },

  openApproval() {
    // 【BUG-MP-TABBAR-PERM-RACE-20261127 第二批】权限未回填时等回填再判, 避免冷启动误弹"没有权限"
    if (!isAuthReady()) return ensurePermissionsReady().then(() => this.openApproval())
    if (!hasPermission(PERMISSION_CODES.APPROVAL_VIEW) && !getApp().globalData.demoMode) {
      wx.showToast({ title: '没有审批权限', icon: 'none' })
      return
    }
    wx.navigateTo({ url: '/pages/approval/index' })
  },

  openReminder() {
    // 【BUG-MP-TABBAR-PERM-RACE-20261127 第二批】权限未回填时等回填再判, 避免冷启动误弹"没有权限"
    if (!isAuthReady()) return ensurePermissionsReady().then(() => this.openReminder())
    if (!hasPermission(PERMISSION_CODES.REMINDER_VIEW) && !getApp().globalData.demoMode) {
      wx.showToast({ title: '没有提醒权限', icon: 'none' })
      return
    }
    wx.navigateTo({ url: '/pages/reminder/index' })
  },

  openSea() {
    // 【BUG-MP-TABBAR-PERM-RACE-20261127 第二批】权限未回填时等回填再判, 避免冷启动误弹"没有权限"
    if (!isAuthReady()) return ensurePermissionsReady().then(() => this.openSea())
    if (!hasPermission(PERMISSION_CODES.SEA_VIEW) && !getApp().globalData.demoMode) {
      wx.showToast({ title: '没有公海权限', icon: 'none' })
      return
    }
    wx.navigateTo({ url: '/pages/sea/index' })
  },

  openCustomer(e) {
    const item = this.data.homeView.expiringRows[e.currentTarget.dataset.index]
    if (item && item.customerId) wx.navigateTo({ url: '/pages/customer/detail/index?id=' + item.customerId + '&from=home' })
  },

  openNewCustomer() {
    // 【BUG-MP-TABBAR-PERM-RACE-20261127 第二批】权限未回填时等回填再判, 避免冷启动误弹"没有权限"
    if (!isAuthReady()) return ensurePermissionsReady().then(() => this.openNewCustomer())
    if (!hasPermission(PERMISSION_CODES.CUSTOMER_ADD) && !getApp().globalData.demoMode) {
      wx.showToast({ title: '没有新建客户权限', icon: 'none' })
      return
    }
    wx.navigateTo({ url: '/pages/customer/form/index' })
  },

  openStatistics() {
    // 【BUG-MP-TABBAR-PERM-RACE-20261127 第二批】权限未回填时等回填再判, 避免冷启动误弹"没有权限"
    if (!isAuthReady()) return ensurePermissionsReady().then(() => this.openStatistics())
    if (!hasPermission('statistics:view') && !getApp().globalData.demoMode) {
      wx.showToast({ title: '没有统计查看权限', icon: 'none' })
      return
    }
    wx.navigateTo({ url: '/pages/statistics/index' })
  },

  openAppCenter() {
    wx.switchTab({ url: '/pages/app/index' })
  }

  // 【11-08 审计项6·审计09章新发现7】死注册清理: logout 曾注册在 Page 配置但 WXML 全文无
  // bindtap="logout"(首页无退出入口, 出口在「我的」页), 连同 utils/auth 的死导入一并移除。
})
