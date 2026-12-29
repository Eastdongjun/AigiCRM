// 人员管理页共享态（C4 拆组件 2026-08-09）
// 页面级 provide/inject（per-route）：system/user.vue 实例化一次并 provide，
// 筛选栏/表格/翻页/新增编辑弹窗 inject 同一上下文。
// 共享内容：查询参数与数据 + 部门树/角色/岗位下拉 + 弹窗表单态 + 加载/增删改动作。
// 表格高度机（tableWrapRef/tableHeight/ResizeObserver）留在 UserTable 组件内（本页模板真在用）。
import { ref, reactive, computed, inject, nextTick } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getUserList, getUserById, createUser, updateUser, resetPassword, deleteUser, getDeptList, getRoleList, getPositionList, getUserPositions, assignUserPositions } from '@/api/system'
import { useUserStore } from '@/store/user'
import { formatSize } from '@/utils/format'
import { confirmAction } from '@/utils/confirm'
import { copyText } from '@/utils/clipboard'

export const UserListKey = Symbol('userList')

/** 子组件注入父级 system/user.vue 提供的共享上下文 */
export function injectUserList() {
  const ctx = inject(UserListKey)
  if (!ctx) throw new Error('injectUserList 必须在 system/user.vue 的组件内使用')
  return ctx
}

export function useUserList() {
  const userStore = useUserStore()

  // ---- 数据态 ----
  const tableData = ref([])
  const total = ref(0)
  const depts = ref([])
  const deptTree = ref([])
  let deptMap = new Map()
  const roles = ref([])
  const allPositions = ref([]) // 岗位下拉选项

  // ---- 查询参数 ----
  const query = reactive({ current: 1, size: 30, keyword: '', deptId: null, status: null }) // 默认30/页与 UserPager page-sizes=[30,50,100] 一致

  // ---- 新增/编辑弹窗态 ----
  const dialogVisible = ref(false)
  const saving = ref(false)
  const formRef = ref(null)
  const orgPath = ref([])
  const cascaderProps = { label: 'deptName', value: 'id', children: 'children', checkStrictly: true, emitPath: true }
  // 【WP1.1 2026-11-13 多角色并集】角色改多选(roleIds); 保留 roleId 字段兼容旧提交载荷
  const editForm = reactive({ id: null, username: '', realName: '', phone: '', email: '', deptId: null, officeId: null, roleId: null, roleIds: [], managerId: null, dataScopeOverride: '', status: 1, orgIds: [], positionIds: [] })
  const formRules = {
    realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
    username: [{ required: true, message: '请输入账号', trigger: 'blur' }],
    roleIds: [{ required: true, type: 'array', min: 1, message: '请选择角色', trigger: 'change' }],
    phone: [{ required: true, message: '请输入手机号', trigger: 'blur' }],
    email: [
      { type: 'email', message: '邮箱格式不正确', trigger: 'blur' }
    ],
    // 【P1-9 修复 2026-11-13 并集语义】数据范围改"额外可见范围(可选, 只能加)":
    // 留空=跟随角色(合法), 不再 required 强制(后端 WP1.1 已退役该强制校验)
    dataScopeOverride: [],
  }

  // ---- 计算 ----
  const orgHintText = computed(() => {
    const node = deptMap.get(editForm.officeId)
    return node ? (node.deptCode || node.deptName) : ''
  })

  // 根据所选组织查找当前最大账号
  const latestAccountHint = computed(() => {
    const officeId = editForm.officeId || (orgPath.value?.length && orgPath.value[orgPath.value.length - 1])
    if (!officeId) return ''
    // 同级办事处的用户
    const sameOffice = tableData.value.filter(u => u.officeId === officeId && u.username)
    if (!sameOffice.length) return ''
    // 取第一个用户的账号前缀（去掉末尾数字）
    const sample = sameOffice[0].username
    const prefix = sample.replace(/\d+$/, '')
    if (!prefix) return ''
    // 找最大编号
    const nums = sameOffice
      .map(u => parseInt(u.username.replace(prefix, '')))
      .filter(n => !isNaN(n))
    const maxNum = nums.length > 0 ? Math.max(...nums) : 0
    const node = deptMap.get(officeId)
    const deptName = node?.deptName || ''
    return `当前 ${deptName} 最大账号: ${prefix}${String(maxNum).padStart(2, '0')}`
  })

  // ---- 工具 ----
  // 选中部门时匹配其自身 + 所有下级,便于按大区/办事处一键筛选整棵子树
  const descendantIds = (rootId) => {
    const ids = [rootId]
    const stack = [rootId]
    while (stack.length) {
      const cur = stack.pop()
      for (const d of depts.value) {
        if (Number(d.parentId) === Number(cur)) { ids.push(d.id); stack.push(d.id) }
      }
    }
    return ids
  }

  // 由扁平部门列表构建级联树(去掉空 children 以免出现空展开箭头)
  const buildTree = (list, parentId = 0) =>
    list
      .filter(d => Number(d.parentId) === Number(parentId))
      .sort((a, b) => (a.sortOrder || 0) - (b.sortOrder || 0))
      .map(d => {
        const children = buildTree(list, d.id)
        return children.length ? { ...d, children } : { ...d }
      })

  // 由 dept_id 沿 parentId 反推出级联路径 [总部, 大区, 办事处]
  const pathOf = (deptId) => {
    const path = []
    let cur = deptId
    let guard = 0
    while (cur != null && deptMap.has(cur) && guard++ < 20) {
      const node = deptMap.get(cur)
      path.unshift(node.id)
      cur = node.parentId
    }
    return path
  }

  // 从级联路径取办事处:路径中最浅的 type=3 节点(直属大区/总部的那个办事处)。
  // 子部门(无论 type=4 部门,还是被建成 type=3 的子办事处)都不覆盖顶层办事处,保证公海池路由稳定。
  const officeFromPath = (ids) => {
    for (const id of (ids || [])) {
      const node = deptMap.get(id)
      if (node && node.deptType === 3) return id
    }
    return null
  }

  // 【去重 2026-10-04】formatSize 统一提取到 utils/format.js：原先与文件管理页两份口径漂移
  // （空值 '0' vs '—'、无 B 档、取整无空格），现随统一口径展示（新契约见 utils/format.js 头注释）

  // 角色标签色：按角色名映射，未识别用默认
  const roleTagType = (name) => {
    if (!name) return 'info'
    if (name.includes('管理员')) return 'danger'
    if (name.includes('总监')) return 'success'
    if (name.includes('行政')) return 'warning'
    return 'primary'
  }

  // 存储使用率（0-100，上限 100）
  const storagePercent = (row) => {
    const used = row.storageUsed || 0
    const quota = row.storageQuota || 0
    if (!quota) return 0
    return Math.min(100, Math.round((used / quota) * 100))
  }
  const storageColor = (row) => {
    // 【B5 2026-10-08】语义色字面量改主题变量（el-progress color prop 落到内联样式，支持 CSS 变量）
    const p = storagePercent(row)
    if (p >= 90) return 'var(--el-color-danger)'
    if (p >= 70) return 'var(--el-color-warning)'
    return 'var(--el-color-success)'
  }

  // ---- 加载 ----
  // 【D13/C12 2026-10-08】30 行高频页补加载态与失败错误态：fetch 期间表格 v-loading，
  // 失败不再静默成"空列表"（UserTable 顶部错误条+重试按钮）
  const listLoading = ref(false)
  const listError = ref(false)
  const loadData = async () => {
    listLoading.value = true
    try {
      const params = { current: query.current, size: query.size, keyword: query.keyword, status: query.status }
      if (query.deptId != null) params.deptIds = descendantIds(query.deptId).join(',')
      const res = await getUserList(params)
      tableData.value = res.data?.records || []
      total.value = res.data?.total || 0
      listError.value = false
    } catch (e) {
      // 错误详情已由 request 拦截器提示；此处置页面级错误态供重试
      listError.value = true
    } finally {
      listLoading.value = false
    }
  }

  const loadDepts = async () => {
    try {
      const res = await getDeptList()
      depts.value = res.data || []
      deptMap = new Map(depts.value.map(d => [d.id, d]))
      deptTree.value = buildTree(depts.value)
    } catch (e) {}
  }

  const loadRoles = async () => {
    // 【D3 修复 2026-11-16】角色下拉是可选数据：无 system:role:view 时不应发起请求
    // （05 行政打开人员管理页会 403）；同时去掉原来的空 catch（吞异常）。
    if (!userStore.hasPermission('system:role:view')) {
      roles.value = []
      return
    }
    try {
      const res = await getRoleList()
      roles.value = res.data || []
    } catch (e) {
      console.error('加载角色列表失败', e)
      ElMessage.warning('角色列表加载失败，请刷新重试')
    }
  }

  /** 【2026-08-11 岗位绑定】加载岗位下拉选项 */
  const loadPositions = async () => {
    // 【D3 修复 2026-11-16】岗位下拉是可选数据：无 system:position:view 时不该发起请求，
    // 否则 05 行政等角色打开人员管理页会收到 403 提示（2026-11-16 审计 D3）。
    if (!userStore.hasPermission('system:position:view')) {
      allPositions.value = []
      return
    }
    try {
      const res = await getPositionList()
      allPositions.value = res.data || []
    } catch (e) {
      // 岗位下拉加载失败不应静默(禁止空 catch): 记录并提示, 编辑弹窗可看到岗位为空的原因
      console.error('加载岗位列表失败', e)
      ElMessage.warning('岗位列表加载失败，请刷新重试')
    }
  }

  // ---- 筛选/搜索 ----
  const onDeptFilterChange = () => {
    query.current = 1
    loadData()
  }
  // 搜索/状态筛选回到第 1 页（分页 @change 仍用 loadData 保持当前页）
  const search = () => { query.current = 1; loadData() }

  // ---- 弹窗动作 ----
  // 选择变化时派生:最深节点为部门(dept_id),办事处取路径中的办事处节点(office_id)
  const onOrgChange = (path) => {
    const ids = Array.isArray(path) ? path : []
    editForm.deptId = ids.length ? ids[ids.length - 1] : null
    editForm.officeId = officeFromPath(ids)
  }

  // 【2026-12-29 P2】回显成功标记：回显失败时保存不能把未回显的 roleIds/positionIds 当"清空"提交
  const rolesHydrated = ref(true)
  const positionsHydrated = ref(true)

  async function hydrateUserDetail(row) {
    // 2026-08-08 用户级 custom 授权：拉取个人授权组织回显
    // 【WP1.1】回显改为始终拉详情: roleIds(全部角色)+orgIds(custom 授权组织)同源回填
    rolesHydrated.value = false
    try {
      const res = await getUserById(row.id)
      const detail = res.data || {}
      if (Array.isArray(detail.roleIds) && detail.roleIds.length) editForm.roleIds = detail.roleIds
      if (row.dataScopeOverride === 'custom') editForm.orgIds = detail.orgIds || []
      rolesHydrated.value = true
    } catch (e) {
      console.error('回显用户详情失败', row.id, e)
      ElMessage.warning('角色/授权组织回显失败，请刷新后重试（本次保存将不会改动角色）')
    }
  }

  async function hydrateUserPositions(row) {
    // 【2026-08-11 岗位绑定】回显用户已绑岗位
    positionsHydrated.value = false
    try {
      const posRes = await getUserPositions(row.id)
      editForm.positionIds = (posRes.data || []).map(p => p.id)
      positionsHydrated.value = true
    } catch (e) {
      // 岗位回显失败不静默(禁止空 catch): 记录并提示, 避免用户误以为已绑岗位为空
      console.error('回显用户岗位失败', row.id, e)
      ElMessage.warning('岗位回显失败，请刷新后重试（本次保存将不会改动岗位）')
    }
  }

  function resetUserEditForm() {
    Object.assign(editForm, { id: null, username: '', realName: '', phone: '', email: '', deptId: null, officeId: null, roleId: null, roleIds: [], managerId: null, dataScopeOverride: '', status: 1, orgIds: [], positionIds: [] })
    orgPath.value = []
  }

  const openDialog = async (row) => {
    if (!row) {
      resetUserEditForm()
      dialogVisible.value = true
      return
    }
    rolesHydrated.value = true
    positionsHydrated.value = true
    Object.assign(editForm, { id: row.id, username: row.username, realName: row.realName, phone: row.phone, email: row.email || '', deptId: row.deptId, officeId: row.officeId, roleId: row.roleId, roleIds: row.roleId ? [row.roleId] : [], managerId: row.managerId || null, dataScopeOverride: row.dataScopeOverride || '', status: row.status, orgIds: row.orgIds || [], positionIds: [] })
    orgPath.value = pathOf(row.deptId)
    editForm.officeId = officeFromPath(orgPath.value)
    await hydrateUserDetail(row)
    await hydrateUserPositions(row)
    dialogVisible.value = true
  }

  /**
   * 【TEST-GAP-PC-DEFECTS-DELTA-20261216 · CHK-20261215-05】初始口令 / 临时口令只显示这一次的框。
   * 只有按钮一条路（没有 ×，ESC 和点遮罩都关不掉）——原来用右上角的 × 关掉它会走成「失败」：没有成功提示、
   * 表单不关、列表不刷新，而人其实已经建好了 / 密码已经重置了，口令也不再显示第二次。
   * （这种提示框组件库本来就不认 ESC、不认点遮罩——2026-12-17 在真实浏览器里对改前的代码量过；
   *   下面把这两项写成 false 是写明规矩，以后换个写法也不会悄悄变。）
   * 点按钮 = 把口令放进剪贴板，然后关框；复制不成（比如用 IP 访问、没有 HTTPS）→ 提示「请手动选中复制」、
   * 框不关、按钮换成「已手动复制，关闭」，再点一次才关——口令还在框里，人还能抄走。
   * 调用方在「已经保存好了」之后才调它：这个框怎么结束都不影响那个结果。
   */
  const showPasswordOnce = async (title, kind, password) => {
    let warned = false
    /** 点按钮之后的事（结果不交回组件库，在这里面自己收尾）：复制成了就关框；
     *  复制不成——第一回提示并换按钮上的字，第二回才关（口令还在框里，人还能抄） */
    const copyThenClose = async (instance, done) => {
      let copied = false
      try {
        copied = await copyText(password)
      } catch {
        // copyText 自己不抛；真抛了也按「没复制成」走
      }
      if (copied) {
        ElMessage.success('已复制到剪贴板')
        done()
      } else if (warned) {
        done()
      } else {
        warned = true
        instance.confirmButtonText = '已手动复制，关闭'
        ElMessage.warning('没能自动复制，请手动选中口令复制')
      }
    }
    try {
      await ElMessageBox.alert(`${kind}：${password}（首次登录必须修改）`, title, {
        confirmButtonText: '复制并转交',
        dangerouslyUseHTMLString: false,
        showClose: false,
        closeOnPressEscape: false,
        closeOnClickModal: false,
        // 组件库约定这个回调不返回值：复制是异步的，收尾写在上面那个函数里，这里不把 Promise 交出去
        beforeClose: (action, instance, done) => {
          copyThenClose(instance, done)
        },
      })
    } catch (e) {
      // 这个框只有按钮一条路；真被程序关掉了，也不影响已经保存的结果
    }
  }

  const handleSave = async () => {
    const valid = await formRef.value.validate().catch(() => false)
    if (!valid) {
      // 【C11 2026-10-08】校验失败自动定位：滚动到弹窗内首个错误字段（不只在底部 toast 提示）
      nextTick(() => {
        document.querySelector('.el-dialog .el-form-item.is-error')
          ?.scrollIntoView?.({ behavior: 'smooth', block: 'center' })
      })
      return
    }
    // 【P1-9 修复 2026-11-13 并集语义】数据范围改可选: 留空=跟随角色(后端归一 null), 不再强制
    let initialPassword = null
    saving.value = true
    try {
      if (editForm.id) {
        // 【2026-12-29 P2】回显失败的字段（角色/岗位）不提交：否则会用初值（主角色/空岗位）覆盖掉用户的次角色与全部岗位
        const payload = { ...editForm }
        if (!rolesHydrated.value) delete payload.roleIds
        await updateUser(editForm.id, payload)
        // 【2026-08-11 岗位绑定】用户岗位分配独立接口(清空重建, 第一个为主岗位)
        // 【2026-11-08 审计修复】岗位选择器对非 admin 已禁用(UserFormDialog), positionIds 恒为回显原值——
        // 跳过重复指派, 避免回显岗位携带权限规则时 assignUserPositions 对非 admin 硬校验必 403
        // (updateUser 已生效却报"保存失败"的半成功态), 端态不变(岗位未改动)。
        if (positionsHydrated.value && userStore.hasPermission('system:user:assign')) {
          await assignUserPositions(editForm.id, editForm.positionIds || [])
        }
      } else {
        const res = await createUser(editForm)
        // 【2026-08-14 安全 P0】初始密码为随机值，创建成功后展示一次，须转交用户并提醒首登改密
        initialPassword = res.data || ''
        // 新建用户岗位绑定: 创建成功后引导在列表编辑中配置(避免"按用户名反查 id"的竞态)
        if (editForm.positionIds && editForm.positionIds.length) {
          ElMessage.info('请再次编辑该用户以绑定所选岗位')
        }
      }
      ElMessage.success('保存成功')
      dialogVisible.value = false
      loadData()
    } catch (e) {} finally { saving.value = false }
    // 人已经建好了：口令框怎么结束都不影响上面的结果，所以放在保存流程之后
    if (initialPassword) await showPasswordOnce('创建成功', '初始密码', initialPassword)
  }

  const handleResetPwd = async (row) => {
    try {
      // 【UI 整改 2026-10-08】确认弹窗收敛到 confirmAction（重置密码影响登录凭据，红色确认钮）
      await confirmAction(`确定重置「${row.realName}」的密码？将生成随机临时密码并要求首登改密。`, '重置密码', { confirmText: '重置' })
      const res = await resetPassword(row.id)
      // 【2026-08-14 安全 P0】临时密码随机生成，展示一次供转交（框的规矩同新建：只有按钮一条路，点了即复制）
      if (res?.data) await showPasswordOnce('密码已重置', '临时密码', res.data)
    } catch (e) {}
  }

  const handleDelete = async (row) => {
    try {
      // 【UI 整改 2026-10-08】删除类确认走 confirmAction：红色确认钮 + 取消左置
      // 【SEA-ARCHIVED-REFUSE-DELTA-20261216 · DEC-AIGICRM-030】名下的归档客户不进公海（确认语里说一声，成功提示里带个数）
      await confirmAction(
        `确定删除用户「${row.realName}」？该用户名下的客户将自动释放到公海池（已归档的除外）。`,
        '删除用户',
        { confirmText: '确认删除' }
      )
      const res = await deleteUser(row.id)
      // 后端发出来的是「名下没进公海的归档客户数」；旧后端不带这个数，按 0 算
      const archivedLeftBehind = Number(res?.data) || 0
      ElMessage.success(archivedLeftBehind > 0
        ? `用户已删除。该人员名下有 ${archivedLeftBehind} 个归档客户没有进公海，仍挂在该人员名下；需要处理时到客户列表勾选「显示已归档」，恢复后转移。`
        : '用户已删除，客户已释放到公海')
      loadData()
    } catch (e) {}
  }

  return {
    userStore,
    tableData, total, depts, deptTree, roles, query, listLoading, listError,
    dialogVisible, saving, formRef, orgPath, cascaderProps, editForm, formRules,
    orgHintText, latestAccountHint,
    loadData, loadDepts, loadRoles, loadPositions, allPositions,
    onDeptFilterChange, search, onOrgChange, openDialog, handleSave, handleResetPwd, handleDelete,
    descendantIds, buildTree, pathOf, officeFromPath,
    formatSize, roleTagType, storagePercent, storageColor,
  }
}
