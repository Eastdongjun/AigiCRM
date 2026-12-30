const request = require('../utils/request')

function getApprovalList(params) {
  return request({ url: '/api/approval/list', data: params || {} })
}

function approveApproval(id, data, extendDays) {
  const payload = Object.assign({}, data || {})
  // 【2026-12-30 双端对齐】延期审批可随通过提交调整后的天数（1~3650，后端仅 extend 单生效）
  if (extendDays !== undefined && extendDays !== null && extendDays !== '') payload.extendDays = String(extendDays)
  return request({ url: '/api/approval/' + id + '/approve', method: 'POST', data: payload })
}

function rejectApproval(id, data) {
  return request({ url: '/api/approval/' + id + '/reject', method: 'POST', data: data || {} })
}

function getApprovalStatistics() {
  return request({ url: '/api/approval/statistics' })
}

function getApprovalDetail(id) {
  return request({ url: '/api/approval/' + id })
}
// 【2026-12-30 双端对齐】管理员转交审批节点（对齐 PC PUT /approval/{id}/nodes/{nodeId}/transfer，权限 approval:transfer）
function transferApprovalNode(approvalId, nodeId, newApproverId) {
  return request({ url: `/api/approval/${approvalId}/nodes/${nodeId}/transfer`, method: 'PUT', data: { newApproverId } })
}
function submitApproval(data) { return request({ url: '/api/approval/submit', method: 'POST', data: data || {} }) }

module.exports = {
  getApprovalList,
  approveApproval,
  rejectApproval,
  getApprovalStatistics,
  getApprovalDetail,
  transferApprovalNode,
  submitApproval
}
