import request from '@/utils/request'

// 【PERSON-PICKER-DELTA-20261208 P3】统一选人接口。候选集（当前集团的在用成员，去掉服务账号）、搜索、
// 各页签的范围都在服务端定，这里只负责传参数。三个接口登录即可，不需要客户查看或人员查看权限。
// 唯一的调用方是 components/PersonPicker.vue；别的页面不要再手写下拉去调人员接口（有源码钉）。
// silent 是请求包装层自己的开关（失败时不弹全局提示），不是 axios 的参数，类型定义里没有它，所以这里标成 any。

/**
 * 打开选人时调一次：要不要显示账号（showUsername）、三个快捷页签各几个人（counts：recent / dept / sub）、组织树（deptTree）
 * @param {{ includeSelf?: boolean, excludeIds?: string }} params
 */
export function getPickerContext(params) {
  return request.get('/common/picker/context', /** @type {any} */ ({ params, silent: true }))
}

/**
 * 候选列表与回显。
 * @param {object} params
 * @param {string} [params.tab] all（默认）/ recent / dept / sub / org
 * @param {number} [params.deptId] tab=org 时看哪个部门（含下级）
 * @param {string} [params.keyword] 姓名、拼音；有权限的人还能用账号
 * @param {string} [params.ids] 逗号分隔的编号。带了就只做回显（编辑时已经选好的人），不返回候选列表
 * @param {string} [params.excludeIds] 要排除的人
 * @param {boolean} [params.includeSelf] 含不含本人
 * @param {number} [params.current]
 * @param {number} [params.size] 一页最多 200
 */
export function getPickerUsers(params) {
  return request.get('/common/picker/users', /** @type {any} */ ({ params, silent: true }))
}

/**
 * 记「最近」：点「确定」（单选是点选）才调，只写当前登录人自己的记录。失败不影响已选的结果，所以静默
 * @param {number[]} userIds
 */
export function recordPickerRecent(userIds) {
  return request.post('/common/picker/recent', { userIds }, /** @type {any} */ ({ silent: true }))
}
