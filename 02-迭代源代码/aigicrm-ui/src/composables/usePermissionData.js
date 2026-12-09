// 权限相关共享状态（C4 架构重构 2026-08-09）
// **模块级单例**：状态定义在模块作用域，多个组件(settings 页各 tab)调用 usePermissionData()
// 拿到的是同一份 ref——跨组件共享 allRoles/allUsers/permList/showPermDialog 等，授权弹窗可跨组件联动。
//   allUsers 供权限矩阵按角色展开成员（基本设置的「可申请人员」已换成统一选人组件, 不再从这里取人）；permList/openPermDialog 被激励类别+权限共用。
import { ref, reactive, computed } from 'vue'
import { ElMessage } from 'element-plus'
import { getRoleList, getMenuTree, updateRole, getPermissionMeta } from '@/api/system'
import request from '@/utils/request'
import { confirmAction } from '@/utils/confirm'
import { useUserStore } from '@/store/user'

// ---- 模块级共享状态（单例） ----
const activeTab = ref('basic')
const permLoadError = ref(false)

const allRoles = ref([])
const menuTree = ref([])
const rolePermMap = ref({}) // roleId -> Set of menuIds
const permissionMeta = ref([]) // 权限点元数据(2026-11-15)
const metaByCode = computed(() => {
  const m = {}
  for (const x of permissionMeta.value) m[x.code] = x
  return m
})

// 【权限体系 2026-11-15】字段/附属码元数据(先前端常量, P1 改由后端 meta 下发)
const FIELD_CODES = new Set(['customer:date:edit', 'customer:invoice-date:edit'])
const PERMISSION_DEPENDS_ON = {
  'customer:date:edit': 'customer:edit',
  'customer:invoice-date:edit': 'customer:edit',
  'contact:view': 'customer:view',
  'finance:view': 'customer:view',
}

const permModules = computed(() => {
  const groups = [
    { name: '工作台', items: [] },
    { name: '客户管理', items: [] },
    { name: '文件管理', items: [] },
    // 【2026-11-05 用户令"四项激励里可按角色设置数据范围"】权限矩阵建「四项激励」模块组:
    // incentive 全家族码(view/add/edit/delete/统计/排行/导出/阅读)归位此组(与 PC 侧栏新组对齐),
    // 其中 incentive:stats:view/rank:view 带 (incentive,stats_view) 独立范围行(用户拍板 B)
    { name: '四项激励', items: [] },
    // 【2026-11-16 菜单收敛】提醒/审批/任务合并为「流程协同」显示组；权限码不变
    { name: '流程协同', items: [] },
    { name: '公海管理', items: [] },
    { name: '统计分析', items: [] },
    { name: '学分管理', items: [] },
    { name: '核心客户指标', items: [] },
    // 【法布施一期 2026-11-15】fabushi 9 码归组; fabushi:stats:view 带 (fabushi,stats_view) 独立范围行
    { name: '法布施', items: [] },
    { name: '系统管理', items: [] },
  ]
  const labelMap = {
    'dashboard': '工作台', 'customer': '客户管理', 'file': '文件管理', 'incentive': '四项激励',
    'reminder': '流程协同', 'sea': '公海管理', 'approval': '流程协同', 'statistics': '统计分析',
    'score': '学分管理', 'indicator': '核心客户指标', 'task': '流程协同', 'system': '系统管理',
    // 【法布施一期 2026-11-15】fabushi 前缀归「法布施」组, 防掉兜底"系统管理"组
    'fabushi': '法布施',
    // 【2026-11-03 权限中心修复】finance:*(客户财务查看/管理)与 contact:*(联系人)业务上属客户域,
    // 但权限码前缀不在上表 → 此前掉进兜底"系统管理"组, 管理员在客户管理里找不到这两个码
    'finance': '客户管理', 'contact': '客户管理',
    // 【2026-11-03 续修】ranking:customer:view(客户排行查看)同款孤儿前缀; 菜单树挂统计分析→客户排行, 归组随库
    'ranking': '统计分析',
  }
  const flatten = (nodes) => {
    for (const n of nodes) {
      if (n.permission) {
        const prefix = n.permission.split(':')[0]
        const group = groups.find(g => {
          for (const [k, v] of Object.entries(labelMap)) {
            if (prefix === k) return g.name === v
          }
          return false
        })
        const target = group || groups[groups.length - 1]
        const meta = metaByCode.value[n.permission] || {}
        target.items.push({
          id: n.id, label: n.menuName, permission: n.permission,
          isField: meta.type === 'FIELD' || FIELD_CODES.has(n.permission),
          dependsOn: meta.dependsOn || PERMISSION_DEPENDS_ON[n.permission] || null,
          adminOnly: !!meta.adminOnly,
          requiresOrgAdmin: !!meta.requiresOrgAdmin,
          scopeAxis: meta.scopeAxis || null,
          scopeMode: meta.scopeMode || null,
        })
      }
      if (n.children) flatten(n.children)
    }
  }
  flatten(menuTree.value)
  return groups.filter(g => g.items.length > 0)
})

// 【D2 2026-10-04】权限点总数从菜单树动态计算（旧文案写死"39 个"，菜单一变即失真）
const permPointCount = computed(() => permModules.value.reduce((sum, g) => sum + g.items.length, 0))

// 【D1 2026-10-04】权限总览文案对齐当前实现：
//  - 数据范围为 self/team/dept/office/region/all/custom 七档（与 role.vue、UserFormDialog.vue 选项一致），
//    旧文案"全部→本组织及下级→仅本组织→…"为过期层级；
//  - 激励专项自 2026-08-16 授权表化后编辑/删除为按人勾选（见 permForm 四开关），旧文案"由角色 admin∨销售总监 控制"已失真；
//  - 组织管理员数不再写死（后端仅有按组织查询接口，无汇总口径）。
// 数据权限说明里的档位摘要: 取登录用户信息里后端下发的档位清单(由宽到窄); 清单未加载/无 pinia 时只省略摘要, 不报错
const scopeTierSummary = () => {
  let tiers = []
  try { tiers = useUserStore().scopeTiers || [] } catch { tiers = [] }
  return tiers.length ? `，共 ${tiers.length} 档（由宽到窄）：${tiers.map(t => t.label).join(' → ')}` : ''
}

const permOverview = computed(() => [
  {
    icon: '📋', title: '菜单权限',
    tag: '角色管理 → 权限',
    tagType: 'primary',
    desc: `控制用户能看到哪些页面和功能。分配时勾选菜单树即可，共 ${permPointCount.value} 个权限点。`,
    buttons: [{ label: '前往配置 →', tab: 'perm' }]
  },
  {
    icon: '📊', title: '数据权限',
    tag: '权限中心 → 功能与范围',
    tagType: 'warning',
    // 【PERM-SCOPE-DELTA-20261202】档位清单与文案取后端下发的元数据(/auth/info.scopeTiers), 不在说明里手写档位
    desc: `控制用户能看到谁的数据。每个权限码单独配一档${scopeTierSummary()}；在「功能与范围」里按角色/岗位/人员配置，保存即生效。`,
    buttons: [{ label: '前往配置 →', tab: 'permCenter' }]
  },
  {
    icon: '✏️', title: '操作权限',
    tag: '系统内置',
    tagType: 'success',
    desc: '内置规则：每个人只能编辑/删除自己的客户和激励记录，管理员例外。无需手动配置。',
    buttons: []
  },
  {
    icon: '🏢', title: '组织管理权限',
    tag: '组织管理 → 管理',
    tagType: 'danger',
    desc: '指定组织的管理员，能管理该组织及下级的所有用户。在各组织的「管理」入口按组织配置。',
    buttons: [{ label: '前往配置 →', type: 'warning', href: '/system/org' }]
  },
  {
    icon: '⭐', title: '激励专项权限',
    tag: '激励类别与权限',
    tagType: 'warning',
    desc: '独立于菜单权限，按人勾选 查看已分享/查看全部/可编辑/可删除 四项开关。看全部=含未分享也可见。分享的记录对全员默认可见。',
    buttons: [{ label: '前往配置 →', type: 'warning', tab: 'incentiveCategory' }]
  }
])

const hasPerm = (role, item) => {
  const set = rolePermMap.value[role.id]
  return set ? set.has(item.id) : false
}

// 【P0 2026-08-12 对齐审计修复方向4】勾选权限点时只提交该真实权限载体(menu_type=2/3)自身,
// 不再自动补父菜单/目录行——父菜单(type=2 权限载体)须显式勾选, 目录行(type=1 锚点)由后端
// saveRoleMenus 闭包只补 type=1; 与 role.vue 权限弹窗同一契约, 杜绝"目录行入库→回显深传播"与静默授权。
const togglePerm = async (role, item) => {
  const set = rolePermMap.value[role.id]
  // 【M-3 2026-11-12 外部审计修复】加载失败(set=undefined)不再静默 no-op——管理员疯狂点却没任何反馈
  if (!set) {
    ElMessage.error('该角色的权限明细加载失败，请刷新页面后重试')
    return false
  }
  const had = set.has(item.id)
  // 【BUG-20261122-008 修复】OFF 方向按权限码整码撤除: 同码多菜单行(如 customer:view
  // = 客户管理/客户详情/客户列表 三个 menu 节点)只删一行时, 提交集仍含兄弟行 →
  // 后端 H-1 码级收敛保存时自动补回, 单行取消静默无效(界面报"已保存并生效"但权限仍在)。
  // ON 方向无需处理(H-1 会自动补全); removed 记录整码名单供失败回滚。
  const removed = []
  if (had) {
    const sameCode = permModules.value.flatMap(g => g.items)
      .filter(i => i.permission === item.permission).map(i => i.id)
    for (const id of sameCode) {
      if (set.delete(id)) removed.push(id)
    }
  } else {
    set.add(item.id)
  }
  // 【M-1 2026-11-12 外部审计修复】串行化: 前一个保存未完成时不提交下一次(防乱序覆盖丢勾选)
  if (permSaving.value) {
    for (const id of removed) set.add(id)
    ElMessage.warning('上一次保存仍在进行中，请稍候')
    return false
  }
  permSaving.value = true
  try {
    await updateRole(role.id, { menuIds: [...set] })
    // 【NEW-003 2026-11-12 GoLive 审计修复】保存成功后重读服务端终态——后端码级收敛会
    // 自动补全同码行(H-1), 前端不回读则矩阵显示与库不一致(看着少勾了但实际都生效)
    try {
      const r = await request.get(`/system/roles/${role.id}`)
      if (r.data?.menuIds) {
        rolePermMap.value[role.id] = new Set(r.data.menuIds)
      }
    } catch { /* 回读失败不阻断——本地 set 已是提交集的近似 */ }
    // 【一期 2026-11-17】返回保存结果供调用方反馈"已保存并生效"(向后兼容: 忽略返回值无害)
    return true
  } catch (e) {
    // 保存失败:回滚本地勾选状态,避免"界面已改、数据库没变"的假成功
    for (const id of removed) set.add(id)
    ElMessage.error(e?.response?.data?.message || '权限保存失败,已还原勾选')
    return false
  } finally {
    permSaving.value = false
  }
}
// 【M-1】保存互斥锁
const permSaving = ref(false)

const loadPermData = async () => {
  permLoadError.value = false
  try { const res = await getRoleList(); allRoles.value = res.data || [] } catch { permLoadError.value = true }
  try { const res = await getMenuTree(); menuTree.value = res.data || [] } catch { permLoadError.value = true }
  try { const res = await getPermissionMeta(); permissionMeta.value = res.data || [] } catch { permissionMeta.value = [] }
  // 加载每个角色的菜单权限
  // 【性能 2026-10-04】各角色的菜单绑定互不依赖，串行 for 改为 Promise.all 并发（参照 reminder 页 2026-08-08 改法）
  await Promise.all(allRoles.value.map(async (role) => {
    try {
      const r = await request.get(`/system/roles/${role.id}`)
      rolePermMap.value[role.id] = new Set(r.data?.menuIds || [])
    } catch {}
  }))
}

// 四项服务权限
const permList = ref([])
const showPermDialog = ref(false)
// 【2026-08-16 授权表化】编辑/删除恢复按人勾选（不再由角色判定）
// 【2026-11-05 公海式分区授权】编辑/删除拆独立折叠区(各自角色+人员名单, 对齐公海池级操作权限形态),
//   permForm 仅余可见性两开关; canEdit/canDelete 改由分区名单表达
const permForm = reactive({ canViewShared: true, canViewAll: true })
// 【2026-11-03 权限中心 P3】按角色批量授权: 勾角色=其启用成员全体获得该组开关(后端展开并集)
const grantRoleIds = ref([])
// 【2026-11-05 公海式分区授权】编辑/删除独立区块(默认折叠, 对齐公海 permOpenSections)
// ⚠️ 后端 /incentive/permission/grant 为四 flag 全量覆盖 upsert(ON DUPLICATE KEY UPDATE 全列),
//   分区提交不能按区直发 roleIds(整组覆盖会抹掉成员已有授权)——必须前端逐人合并终态再分组, 见 grantPerm
const permOpenSections = ref([])
const editRoleIds = ref([])
const deleteRoleIds = ref([])
const editUserTreeRef = ref(null)
const deleteUserTreeRef = ref(null)
const editUserCount = ref(0)
const deleteUserCount = ref(0)
const allUsers = ref([])
// 层级人员树：大区 → 办事处 → 部门 → 人员（节点 key: 'd'+orgId / 'u'+userId）
const orgUserTree = ref([])
const userTreeRef = ref(null)
const selectedUserCount = ref(0)
const loadPermList = async () => {
  try { const res = await request.get('/incentive/permission/list'); permList.value = res.data || [] } catch(e) {}
}
const loadAllUsers = async () => {
  try { const res = await request.get('/system/users', { params: { current:1, size:500 }}); allUsers.value = res.data?.records || [] } catch(e) {}
}
// 构建层级人员树（人员挂到 deptId 匹配的组织节点，其次 officeId，其余归"未分部门"）
const loadOrgUserTree = async () => {
  try {
    const [dRes, uRes] = await Promise.all([
      request.get('/common/scope/depts'),
      allUsers.value.length ? Promise.resolve({ data: { records: allUsers.value } }) : request.get('/system/users', { params: { current: 1, size: 500 } }),
    ])
    const depts = dRes.data || []
    const users = uRes.data?.records || allUsers.value || []
    const nodeIds = new Set()
    const collect = (nodes) => { for (const n of nodes) { nodeIds.add(n.id); collect(n.children || []) } }
    collect(depts)
    const attach = {}
    const orphans = []
    for (const u of users) {
      if (u.deptId && nodeIds.has(u.deptId)) (attach[u.deptId] ||= []).push(u)
      else if (u.officeId && nodeIds.has(u.officeId)) (attach[u.officeId] ||= []).push(u)
      else orphans.push(u)
    }
    const walk = (nodes) => nodes.map(n => {
      const children = [
        ...(attach[n.id] || []).map(u => ({ key: 'u' + u.id, label: `${u.realName} (${u.username})`, isUser: true })),
        ...walk(n.children || []),
      ]
      if (!children.length) return null
      return { key: 'd' + n.id, label: n.deptName || n.orgName || ('组织' + n.id), children }
    }).filter(Boolean)
    const tree = walk(depts)
    if (orphans.length) {
      tree.push({ key: 'd-orphan', label: '未分部门', children: orphans.map(u => ({ key: 'u' + u.id, label: `${u.realName} (${u.username})`, isUser: true })) })
    }
    orgUserTree.value = tree
  } catch (e) {}
}
const checkAllUsers = () => {
  if (!userTreeRef.value) return
  const keys = []
  const collect = (nodes) => { for (const n of nodes) { if (n.isUser) keys.push(n.key); collect(n.children || []) } }
  collect(orgUserTree.value)
  userTreeRef.value.setCheckedKeys(keys)
  selectedUserCount.value = keys.length
}
const clearUsers = () => {
  userTreeRef.value?.setCheckedKeys([])
  selectedUserCount.value = 0
}
const onTreeCheck = () => {
  selectedUserCount.value = (userTreeRef.value?.getCheckedKeys() || []).filter(k => String(k).startsWith('u')).length
}
// 【2026-11-05 公海式分区授权】编辑/删除区树计数与清空(仅统计人员节点, u 前缀; 部门节点勾选=级联其下人员)
const sectionUserIds = (treeRef) =>
  ((treeRef.value?.getCheckedKeys()) || []).filter(k => String(k).startsWith('u')).map(k => Number(String(k).slice(1)))
const onEditTreeCheck = () => { editUserCount.value = sectionUserIds(editUserTreeRef).length }
const onDeleteTreeCheck = () => { deleteUserCount.value = sectionUserIds(deleteUserTreeRef).length }
const clearEditUsers = () => { editUserTreeRef.value?.setCheckedKeys([]); editUserCount.value = 0 }
const clearDeleteUsers = () => { deleteUserTreeRef.value?.setCheckedKeys([]); deleteUserCount.value = 0 }
const openPermDialog = async () => {
  showPermDialog.value = true
  // allUsers 供角色→成员前端展开(分区提交不发 roleIds, 见 grantPerm)
  await Promise.all([loadOrgUserTree(), loadAllUsers()])
  clearUsers()
  editRoleIds.value = []
  deleteRoleIds.value = []
  clearEditUsers()
  clearDeleteUsers()
  permOpenSections.value = []
}
const grantPerm = async () => {
  // ---- 三个区块的名单(可见性=角色批量+人员; 编辑/删除=独立折叠区名单) ----
  const sharedUsers = sectionUserIds(userTreeRef)
  const editUsers = sectionUserIds(editUserTreeRef)
  const deleteUsers = sectionUserIds(deleteUserTreeRef)
  const sharedRoles = [...(grantRoleIds.value || [])]
  const editRoles = [...(editRoleIds.value || [])]
  const deleteRoles = [...(deleteRoleIds.value || [])]
  const anyPicked = [sharedUsers, editUsers, deleteUsers].some(a => a.length)
    || [sharedRoles, editRoles, deleteRoles].some(a => a.length)
  if (!anyPicked) { ElMessage.warning('请先在任一区块选择人员或角色'); return }
  // ---- 角色→成员前端展开(单角色制: 业务角色的 sys_user_role 行=主角色, SysUser.roleId 即精确成员;
  //      incentive_% 载体角色已在选项过滤, 此处不发 roleIds——后端按组展开会整组覆盖成员已有 flag) ----
  const membersOf = (rid) => (allUsers.value || []).filter(u => u.roleId === rid).map(u => u.id)
  // ---- 已有授权行做合并底座: grant 是四 flag 全量覆盖 upsert, 不带底座会把
  //      "只加编辑权限"写成 (1,0,1,0), 抹掉该用户已有的 查看全部/删除 等授权 ----
  const flag01 = (v) => (v === true || v === 1 || v === '1') ? 1 : 0
  const existing = new Map()
  for (const row of (permList.value || [])) existing.set(Number(row.userId), row)
  const intent = new Map()
  const touch = (uid) => {
    if (!intent.has(uid)) {
      const ex = existing.get(uid)
      intent.set(uid, {
        vs: ex ? flag01(ex.canViewShared) : 1, // 无记录=默认开(与后端 grantFlag defaultValue 同口径)
        va: ex ? flag01(ex.canViewAll) : 0,
        e: ex ? flag01(ex.canEdit) : 0,
        d: ex ? flag01(ex.canDelete) : 0,
      })
    }
    return intent.get(uid)
  }
  // 可见性区=显式意图: 两复选框按原值写入(保留"取消查看已分享=收窄"能力, IncentiveService.canViewShared 消费 0 为拒绝)
  for (const uid of [...sharedUsers, ...sharedRoles.flatMap(membersOf)]) {
    const t = touch(uid)
    t.vs = flag01(permForm.canViewShared)
    t.va = flag01(permForm.canViewAll)
  }
  // 编辑/删除区=∨ 合并(只加不减: 单独给某人编辑权限, 不动其可见性与已有删除权)
  for (const uid of [...editUsers, ...editRoles.flatMap(membersOf)]) { touch(uid).e = 1 }
  for (const uid of [...deleteUsers, ...deleteRoles.flatMap(membersOf)]) { touch(uid).d = 1 }
  // ---- 终态相同者合组, 每组一次调用(全部显式四 flag, 不发 roleIds) ----
  const groups = new Map()
  for (const [uid, t] of intent) {
    const key = `${t.vs},${t.va},${t.e},${t.d}`
    if (!groups.has(key)) groups.set(key, [])
    groups.get(key).push(uid)
  }
  try {
    let total = 0
    for (const [key, uids] of groups) {
      const [vs, va, e, d] = key.split(',').map(Number)
      await request.post('/incentive/permission/grant', {
        userIds: uids, canViewShared: vs, canViewAll: va, canEdit: e, canDelete: d,
      })
      total += uids.length
    }
    ElMessage.success(`已授权 ${total} 人`)
    showPermDialog.value = false
    grantRoleIds.value = []
    editRoleIds.value = []
    deleteRoleIds.value = []
    loadPermList()
  } catch(e) { ElMessage.error('授权失败') }
}
const revokePerm = async (id) => {
  try { await confirmAction('撤销后该人员将回到基础可见范围：只能看到已分享的记录与本人上传内容。', '撤销激励授权', { confirmText: '确认撤销' }); await request.delete('/incentive/permission/'+id); ElMessage.success('已撤销'); loadPermList() } catch(e) {}
}

export function usePermissionData() {
  return {
    activeTab,
    permOverview, allRoles, menuTree, rolePermMap, permissionMeta, metaByCode, permModules, hasPerm, togglePerm, loadPermData,
    permList, showPermDialog, permForm, grantRoleIds, allUsers, orgUserTree, userTreeRef, selectedUserCount,
    permOpenSections, editRoleIds, deleteRoleIds, editUserTreeRef, deleteUserTreeRef, editUserCount, deleteUserCount,
    loadPermList, loadAllUsers, loadOrgUserTree, checkAllUsers, clearUsers, onTreeCheck, openPermDialog, grantPerm, revokePerm,
    onEditTreeCheck, onDeleteTreeCheck, clearEditUsers, clearDeleteUsers,
    permLoadError,
  }
}
