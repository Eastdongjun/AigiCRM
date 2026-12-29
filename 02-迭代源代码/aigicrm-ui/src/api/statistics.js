import request from '@/utils/request'

export function getDashboardData() {
  return request.get('/statistics/dashboard')
}

export function getTeamActivities() {
  return request.get('/statistics/team-activities')
}

export function getWeeklyStats() {
  return request.get('/statistics/weekly-stats')
}

export function getDailyStats() {
  return request.get('/statistics/daily-stats')
}

export function getAnalysis(params) {
  return request.get('/statistics/analysis', { params })
}

export function getIndicatorStats() {
  return request.get('/statistics/indicator-stats')
}

export function getCustomerRankings(params) {
  return request.get('/statistics/customer-rankings', { params })
}

// 【2026-12-29 模块看板】文件看板 / 人员看板（统计页按模块展示）
export function getFileDashboard(params) {
  return request.get('/statistics/file-dashboard', { params })
}

export function getPersonnelDashboard() {
  return request.get('/statistics/personnel-dashboard')
}
