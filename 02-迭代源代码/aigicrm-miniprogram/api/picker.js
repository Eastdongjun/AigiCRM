const request = require('../utils/request')

// 【2026-12-29】统一选人接口（登录即可；候选集=当前集团在用成员、去服务账号；带搜索与分页，无 6 人上限）
function getPickerUsers(params) {
  return request({ url: '/api/common/picker/users', data: params || {} })
}

module.exports = { getPickerUsers }
