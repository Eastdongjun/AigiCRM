const request = require('../utils/request')

function getIndicatorStats() {
  return request({ url: '/api/statistics/indicator-stats' })
}

function getDashboardData() {
  return request({ url: '/api/statistics/dashboard' })
}

function getAnalysis(params) {
  return request({ url: '/api/statistics/analysis', data: params || {} })
}

function getTeamActivities() {
  return request({ url: '/api/statistics/team-activities' })
}

function getDailyStats() {
  return request({ url: '/api/statistics/daily-stats' })
}

function getWeeklyStats() {
  return request({ url: '/api/statistics/weekly-stats' })
}

function getCustomerRankings(params) {
  return request({ url: '/api/statistics/customer-rankings', data: params || {} })
}

// 【2026-12-30 双端对齐】PC 统计分析页 10 看板：文件看板 / 人员看板
function getFileDashboard(params) {
  return request({ url: '/api/statistics/file-dashboard', data: params || {} })
}

function getPersonnelDashboard() {
  return request({ url: '/api/statistics/personnel-dashboard' })
}

module.exports = { getIndicatorStats, getDashboardData, getAnalysis, getTeamActivities, getDailyStats, getWeeklyStats, getCustomerRankings, getFileDashboard, getPersonnelDashboard }
