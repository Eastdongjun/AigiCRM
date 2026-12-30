const request = require('../utils/request')

function getReminderList(params) {
  return request({ url: '/api/reminder/list', data: params || {} })
}

function getExpiringList(params) {
  return request({ url: '/api/reminder/expiring-list', data: params || {} })
}
// 【2026-12-30 双端对齐 Phase 3.3】提醒详情包装（PC getReminderDetail 同端点）
function getReminderDetail(id) {
  return request({ url: '/api/reminder/' + id })
}

function ensureExpiring() {
  return request({ url: '/api/reminder/ensure-expiring', method: 'POST' })
}

function processReminder(id) {
  return request({ url: '/api/reminder/' + id + '/process', method: 'POST' })
}

function getPendingCount() {
  return request({ url: '/api/reminder/pending-count' })
}

module.exports = {
  getReminderList,
  getExpiringList,
  getReminderDetail,
  ensureExpiring,
  processReminder,
  getPendingCount
}
