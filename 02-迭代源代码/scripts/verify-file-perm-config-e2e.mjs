#!/usr/bin/env node
// 【P4.1 2026-11-27】四项服务文件删除/改名"配置即生效"E2E（测试环境专用，默认 SKIP）
//
// 用户口径：权限中心给任何人配了 rename/delete，目标用户（非上传者）就必须能操作；
// 撤销后立即失效；private 空间仍保持"仅上传者"不变量。
// 【DEC-020 2026-12-06】私人空间收紧为"只属于本人"：权限中心不再接受私人空间授权（保存即 400）、
// 管理员（码全有）也看不到别人上传的私人文件；唯一对外通路是上传者本人主动分享（被分享者可下载、不可删除）。
//
// 运行：
//   AIGI_FILE_PERM_E2E=1 AIGI_BASE=http://127.0.0.1:18080 AIGI_ADMIN_PASS=... \
//     node scripts/verify-file-perm-config-e2e.mjs
//   管理员账号缺省 admin；测试服 admin 口令不可用时，建一个 admin 角色的临时账号并设 AIGI_ADMIN_USER（【2026-12-05】）。
//
// 脚本自建临时角色/用户/激励文件/记录，finally 全清理；不输出任何口令。
const enabled = process.env.AIGI_FILE_PERM_E2E === '1'
const base = process.env.AIGI_BASE || ''
const adminPass = process.env.AIGI_ADMIN_PASS || ''
if (!enabled || !base || !adminPass) {
  console.log('SKIP: 设 AIGI_FILE_PERM_E2E=1 + AIGI_BASE + AIGI_ADMIN_PASS 才执行（会写测试环境夹具）')
  process.exit(0)
}

const ts = String(Date.now()).slice(-8)
const username = 'p4inc_' + ts
const tempPass = 'P4Inc' + ts
let adminToken = ''
let userToken = ''
let userId = null
let roleId = null
let grantId = null
let publicGrantId = null
let recordId = null
let fileId = null
let fileId2 = null
const publicFiles = []
const userPrivateFiles = []
let privateFileId = null

const api = async (path, { method = 'GET', token = adminToken, body } = {}) => {
  const opts = { method, headers: {} }
  if (token) opts.headers.Authorization = 'Bearer ' + token
  if (body !== undefined) {
    opts.headers['Content-Type'] = 'application/json'
    opts.body = JSON.stringify(body)
  }
  const res = await fetch(base + path, opts)
  return { http: res.status, ...(await res.json().catch(() => ({}))) }
}
const must = (r, label) => {
  if (r.code !== 200) throw new Error(label + ': http=' + r.http + ' code=' + r.code + ' ' + (r.message || ''))
  return r.data
}
const expectCode = (r, code, label) => {
  if (r.code !== code) throw new Error(label + ': expected ' + code + ' got http=' + r.http + ' code=' + r.code + ' ' + (r.message || ''))
}
const login = async (u, p) =>
  must(await api('/api/auth/login', { method: 'POST', token: '', body: { username: u, password: p } }), 'login').token

const cleanup = async () => {
  try {
    if (!adminToken) return
    if (grantId) await api('/api/file/folders/type-defaults/' + grantId, { method: 'DELETE' })
    if (publicGrantId) await api('/api/file/folders/type-defaults/' + publicGrantId, { method: 'DELETE' })
    // 别人上传的私人文件管理员删不了（DEC-020），清理由上传者本人做；放在删账号之前
    for (const id of userPrivateFiles) await api('/api/file/' + id, { method: 'DELETE', token: userToken })
    if (recordId) await api('/api/incentive/records/' + recordId, { method: 'DELETE' })
    if (fileId) await api('/api/file/' + fileId, { method: 'DELETE' })
    if (fileId2) await api('/api/file/' + fileId2, { method: 'DELETE' })
    for (const id of publicFiles) await api('/api/file/' + id, { method: 'DELETE' })
    if (privateFileId) await api('/api/file/' + privateFileId, { method: 'DELETE' })
    if (userId) await api('/api/system/users/' + userId, { method: 'DELETE' })
    if (roleId) await api('/api/system/roles/' + roleId, { method: 'DELETE' })
  } catch (e) {
    console.error('cleanup warning:', e.message)
  }
}

try {
  adminToken = await login(process.env.AIGI_ADMIN_USER || 'admin', adminPass)
  const adminId = must(await api('/api/auth/info'), 'admin info').userId
  const depts = must(await api('/api/system/depts'), 'depts')
  const dept = (depts.find(d => d.deptType === 3) || depts[0] || {}).id
  if (!dept) throw new Error('no dept for fixture')

  const menuTree = must(await api('/api/system/menus/tree'), 'menus')
  const menuIdByCode = {}
  const walkMenus = (nodes) => (nodes || []).forEach(n => {
    if (n.permission) menuIdByCode[n.permission] = n.id
    walkMenus(n.children)
  })
  walkMenus(menuTree)
  const menuIds = ['file:view', 'file:edit', 'file:delete', 'file:upload', 'file:share', 'file:download', 'incentive:view']
    .map(code => menuIdByCode[code]).filter(Boolean)
  must(await api('/api/system/roles', {
    method: 'POST',
    body: {
      roleName: 'P4 激励E2E', roleCode: 'p4inc_' + ts, dataScope: 'self', status: 1,
      menuIds
    }
  }), 'create role')
  roleId = (must(await api('/api/system/roles'), 'roles').find(r => r.roleCode === 'p4inc_' + ts) || {}).id
  if (!roleId) throw new Error('role id missing')

  const created = must(await api('/api/system/users', {
    method: 'POST',
    body: {
      username, realName: 'P4 INC E2E', phone: '138' + ts, deptId: dept, officeId: dept,
      status: 1, roleIds: [roleId]
    }
  }), 'create user')
  userId = (must(await api('/api/system/users?keyword=' + username), 'find user').records || [])[0]?.id
  if (!userId) throw new Error('user id missing')
  userToken = await login(username, created)
  must(await api('/api/system/users/change-password', {
    method: 'POST', token: userToken, body: { oldPassword: created, newPassword: tempPass }
  }), 'change password')
  userToken = await login(username, tempPass)
  console.log('fixture user=' + userId + ' role=' + roleId)

  const cats = must(await api('/api/incentive/categories'), 'categories')
  const categoryId = (cats.find(c => c.categoryCode === 'visit') || cats[0] || {}).id
  const customers = must(await api('/api/customer/list?current=1&size=1'), 'customers')
  const customerId = (customers.records || customers.list || [])[0]?.id
  if (!categoryId || !customerId) throw new Error('incentive category/customer missing')

  const uploadAs = async (token, name, scope) => {
    const fd = new FormData()
    fd.append('file', new Blob(['p4 incentive e2e ' + name], { type: 'text/plain' }), name)
    fd.append('scope', scope)
    const res = await fetch(base + '/api/file/upload', {
      method: 'POST', headers: { Authorization: 'Bearer ' + token }, body: fd
    })
    return must(await res.json(), 'upload ' + name).id
  }
  const upload = (name, scope) => uploadAs(adminToken, name, scope)
  const shareCode = async (id) => (await api('/api/file/' + id + '/share', {
    method: 'POST', token: userToken, body: { userIds: [adminId] }
  })).code
  const downloadHttpAs = async (token, id) => {
    const dl = must(await api('/api/file/download-token', { token }), 'download token').token
    return (await fetch(base + '/api/file/download/' + id + '?token=' + encodeURIComponent(dl))).status
  }
  const downloadHttp = (id) => downloadHttpAs(userToken, id)
  // —— 公共空间：对象授权前后 + 撤销 + private 边界 ——
  const pub1 = await upload('p4-public-rename.txt', 'public')
  const pub2 = await upload('p4-public-delete.txt', 'public')
  const pub3 = await upload('p4-public-revoke.txt', 'public')
  privateFileId = await upload('p4-public-private.txt', 'private')
  publicFiles.push(pub1, pub2, pub3)
  expectCode(await api('/api/file/' + pub1 + '/rename', {
    method: 'PUT', token: userToken, body: { fileName: 'pub-before.txt' }
  }), 403, 'public rename before grant')
  expectCode(await api('/api/file/' + pub2, { method: 'DELETE', token: userToken }), 403, 'public delete before grant')
  if (await shareCode(pub1) !== 403) throw new Error('public share before grant expected 403')

  must(await api('/api/file/folders/type-defaults', {
    method: 'POST',
    body: { folderType: 'public', objectType: 'FILE', subjectType: 'USER', subjectId: userId, perms: ['rename', 'delete', 'share', 'download'], scopeLevel: null }
  }), 'save public grant')
  const pubGrants = must(await api('/api/file/folders/type-defaults'), 'public grants')
  publicGrantId = (pubGrants.filter(g => g.subjectType === 'USER' && g.subjectId === userId
    && g.folderType === 'public' && g.objectType === 'FILE').pop() || {}).id
  expectCode(await api('/api/file/' + pub1 + '/rename', {
    method: 'PUT', token: userToken, body: { fileName: 'pub-after.txt' }
  }), 200, 'public rename after grant')
  expectCode(await api('/api/file/' + pub2, { method: 'DELETE', token: userToken }), 200, 'public delete after grant')
  if (await shareCode(pub1) !== 200) throw new Error('public share after grant expected 200')
  console.log('PASS: 公共空间配置 rename/delete/share 后非上传者可操作 = 200')

  // —— 私人空间（DEC-020 2026-12-06）：只属于本人 ——
  // ① 权限中心不再接受私人空间授权：保存即拒绝，报的是裁决口径
  const privateGrant = await api('/api/file/folders/type-defaults', {
    method: 'POST',
    body: { folderType: 'private', objectType: 'FILE', subjectType: 'USER', subjectId: userId, perms: ['delete'], scopeLevel: null }
  })
  if (privateGrant.code === 200) throw new Error('private grant must be rejected (DEC-020)')
  if (!String(privateGrant.message || '').includes('私人空间')) {
    throw new Error('private grant rejection must cite the ruling, got: ' + privateGrant.message)
  }
  expectCode(await api('/api/file/' + privateFileId, { method: 'DELETE', token: userToken }), 403, 'private delete stays uploader-only')
  console.log('PASS: 私人空间授权被拒绝(code=' + privateGrant.code + ')，非上传者删除私人文件 = 403')

  // ② 管理员码全有，也看不到别人上传的私人文件：下载 403、私人列表里不出现
  const userPrivateFileId = await uploadAs(userToken, 'p4-user-private.txt', 'private')
  userPrivateFiles.push(userPrivateFileId)
  if ([200, 206].includes(await downloadHttpAs(adminToken, userPrivateFileId))) {
    throw new Error('admin must not download others private file (DEC-020)')
  }
  const adminPrivateList = must(await api('/api/file/list?current=1&size=200&scope=private'), 'admin private list')
  const adminSees = (adminPrivateList.records || []).some(f => f.id === userPrivateFileId)
  if (adminSees) throw new Error('admin private list must not contain others private file (DEC-020)')
  expectCode(await api('/api/file/' + userPrivateFileId, { method: 'DELETE' }), 403, 'admin cannot delete others private file')
  console.log('PASS: 管理员对别人上传的私人文件：下载 403、列表不出现、删除 403')

  // ③ 唯一对外通路=上传者本人主动分享：被分享者可下载，但仍不可删除
  if ((await api('/api/file/' + privateFileId + '/share', { body: { userIds: [userId] } })).code !== 200) {
    throw new Error('uploader share own private file expected 200')
  }
  if (![200, 206].includes(await downloadHttp(privateFileId))) throw new Error('sharee download private file expected 200/206')
  expectCode(await api('/api/file/' + privateFileId, { method: 'DELETE', token: userToken }), 403, 'sharee cannot delete others private file')
  console.log('PASS: 上传者主动分享后，被分享者可下载、仍不可删除')

  must(await api('/api/file/folders/type-defaults/' + publicGrantId, { method: 'DELETE' }), 'revoke public grant')
  publicGrantId = null
  expectCode(await api('/api/file/' + pub3 + '/rename', {
    method: 'PUT', token: userToken, body: { fileName: 'pub-after-revoke.txt' }
  }), 403, 'public rename after revoke')
  console.log('PASS: 撤销后 public rename 立即回到 403')

  fileId = await upload('p4-incentive.txt', 'incentive')
  fileId2 = await upload('p4-incentive-2.txt', 'incentive')
  console.log('incentive files=' + fileId + ',' + fileId2)

  must(await api('/api/incentive/records', {
    method: 'POST',
    body: { categoryId, customerId, period: '2026-11', fileId: JSON.stringify([fileId, fileId2]) }
  }), 'create incentive record')
  const rows = must(await api('/api/incentive/records?customerId=' + customerId + '&parentCategoryId=' + categoryId), 'list records')
  recordId = (rows.filter(r => String(r.fileId || '').includes(String(fileId))).pop() || {}).id
  if (!recordId) throw new Error('record id missing')
  console.log('incentive record=' + recordId)

  expectCode(await api('/api/file/' + fileId + '/rename', {
    method: 'PUT', token: userToken, body: { fileName: 'inc-before.txt' }
  }), 403, 'incentive rename before grant')
  expectCode(await api('/api/file/' + fileId, { method: 'DELETE', token: userToken }), 403, 'incentive delete before grant')
  if (await shareCode(fileId) !== 403) throw new Error('incentive share before grant expected 403')
  if ([200, 206].includes(await downloadHttp(fileId))) throw new Error('incentive download before grant must be 403')
  console.log('PASS: 四项服务未配置时 rename/delete/share/download = 403')

  must(await api('/api/file/folders/type-defaults', {
    method: 'POST',
    body: {
      folderType: 'incentive', objectType: 'FILE', subjectType: 'USER', subjectId: userId,
      perms: ['rename', 'delete', 'share', 'download'], scopeLevel: null
    }
  }), 'save incentive grant')
  const grants = must(await api('/api/file/folders/type-defaults'), 'grants')
  grantId = (grants.filter(g => g.subjectType === 'USER' && g.subjectId === userId
    && g.folderType === 'incentive' && g.objectType === 'FILE').pop() || {}).id
  if (!grantId) throw new Error('incentive grant missing')

  expectCode(await api('/api/file/' + fileId + '/rename', {
    method: 'PUT', token: userToken, body: { fileName: 'inc-after.txt' }
  }), 200, 'incentive rename after grant')
  console.log('PASS: 四项服务配置 rename 后非上传者可改名 = 200')
  if (await shareCode(fileId) !== 200) throw new Error('incentive share after grant expected 200')
  if (![200, 206].includes(await downloadHttp(fileId))) throw new Error('incentive download after grant expected 200/206')
  console.log('PASS: 四项服务配置 share/download 后非上传者可分享/下载 = 200')
  expectCode(await api('/api/file/' + fileId, { method: 'DELETE', token: userToken }), 200, 'incentive delete after grant')
  console.log('PASS: 四项服务配置 delete 后非上传者可删除 = 200（含记录解绑）')

  const after = must(await api('/api/incentive/records?customerId=' + customerId + '&parentCategoryId=' + categoryId), 'records after delete')
  const rec = after.find(r => r.id === recordId)
  if (rec && String(rec.fileId || '').includes(String(fileId))) throw new Error('file not detached from incentive record')
  console.log('PASS: 删除后激励记录已解绑该文件')
  console.log('ALL PASS: incentive file delete/rename config effectiveness E2E')
} finally {
  await cleanup()
}
