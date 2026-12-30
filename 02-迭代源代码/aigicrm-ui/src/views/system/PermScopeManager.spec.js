import { describe, it, expect, vi, beforeEach } from 'vitest'
import { readFileSync } from 'node:fs'
import { mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'

const roles = [{ id: 1, roleCode: 'admin', roleName: '系统管理员' }, { id: 2, roleCode: '05', roleName: '行政' }]
const menuTree = [
  {
    id: 11, menuName: '客户管理', menuType: 2, permission: 'customer:view',
    children: [
      { id: 115, menuName: '客户列表', menuType: 2, permission: 'customer:view', children: [] },
      { id: 146, menuName: '开票回款编辑', menuType: 3, permission: 'customer:finance:edit', children: [] },
      { id: 88, menuName: '菜单查看', menuType: 3, permission: 'system:menu:view', children: [] },
    ],
  },
  {
    id: 90, menuName: '系统管理', menuType: 1, permission: null,
    children: [{ id: 91, menuName: '新增人员', menuType: 3, permission: 'system:user:add', children: [] }],
  },
]

vi.mock('@/api/system', () => ({
  getRoleList: vi.fn(),
  getMenuTree: vi.fn(),
  updateRole: vi.fn(),
  getRolePermScopes: vi.fn(),
  updateRolePermScopes: vi.fn(),
  getAssigneePermScopes: vi.fn(),
  updateAssigneePermScopes: vi.fn(),
  getPositionList: vi.fn(),
  getUserList: vi.fn(),
  getRoleOrgs: vi.fn(),
  updateRoleOrgs: vi.fn(),
  getDeptTree: vi.fn(),
}))
vi.mock('@/utils/request', () => ({
  default: { get: vi.fn().mockResolvedValue({ data: { menuIds: [] } }) },
}))
// ElMessageBox.confirm 默认按"取消"处理(与引入前 ElMessageBox 缺失时的效果一致: 确认类保存不放行); 需要放行的用例自己给一次 resolve
vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), error: vi.fn(), warning: vi.fn(), info: vi.fn() },
  ElMessageBox: { confirm: vi.fn(() => Promise.reject(new Error('cancel'))) },
}))

import PermScopeManager from './PermScopeManager.vue'
import { getRoleList, getMenuTree, getRolePermScopes, updateRolePermScopes, updateAssigneePermScopes, getRoleOrgs, updateRoleOrgs, getUserList as getUserListMock } from '@/api/system'
import { PICKER_PAGE_SIZE } from '@/utils/pagination'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useUserStore } from '@/store/user'
/** @type {import('vitest').Mock} */
const getUserList = /** @type {any} */ (getUserListMock)
/** @type {import('vitest').Mock} */
const getRolePermScopesMock = /** @type {any} */ (getRolePermScopes)
/** @type {import('vitest').Mock} */
const updateRolePermScopesMock = /** @type {any} */ (updateRolePermScopes)
/** @type {import('vitest').Mock} */
const getRoleOrgsMock = /** @type {any} */ (getRoleOrgs)
/** @type {import('vitest').Mock} */
const updateRoleOrgsMock = /** @type {any} */ (updateRoleOrgs)
/** @type {import('vitest').Mock} */
const confirmMock = /** @type {any} */ (ElMessageBox.confirm)
/** @type {import('vitest').Mock} */
const getMenuTreeMock = /** @type {any} */ (getMenuTree)

const stubs = {
  'el-radio-group': { template: '<div><slot /></div>' },
  'el-radio-button': { template: '<div><slot /></div>' },
  'el-select': { props: ['disabled'], template: '<div class="select"><slot /></div>' },
  'el-option': true,
  'el-checkbox': { template: '<div class="checkbox" />' },
  'el-button': { template: '<button><slot /></button>' },
  'el-link': { template: '<a><slot /></a>' },
  'el-empty': { props: ['description'], template: '<div class="empty">{{ description }}</div>' },
  // 气泡: 用例要读气泡里的文字（行上的「?」说明），所以把 content 原样放到属性上
  'el-tooltip': { props: ['content'], template: '<span class="tooltip" :data-content="content"><slot /></span>' },
  // 自定义组织集合弹窗: 组织树选择器用桩(组件自身另有 OrgSetPicker.spec.js), 这里只验入口与读写链
  'el-dialog': { template: '<div class="dialog"><slot /><slot name="footer" /></div>' },
  OrgSetPicker: { props: ['modelValue'], template: '<div class="org-set-picker-stub" />' },
}

const flushPromises = () => new Promise((resolve) => setTimeout(resolve, 0))

// 【PERM-SCOPE-DELTA-20261202】后端 /auth/info 下发的档位元数据夹具(与 DataScopeType 11 档同形):
// 组件不再自带档位清单/模型清单, 断言只认"来自 store"; 改这里的夹具就等于改后端枚举, 组件要跟着变才对。
const TIERS = [
  { value: 'all', label: '全公司（本集团）', anchorOptional: true, orgSelectable: false },
  { value: 'custom', label: '自定义组织', anchorOptional: true, orgSelectable: true },
  { value: 'region', label: '本大区及以下', anchorOptional: true, orgSelectable: false },
  { value: 'region_only', label: '本大区', anchorOptional: true, orgSelectable: false },
  { value: 'office', label: '本办事处及以下', anchorOptional: true, orgSelectable: false },
  { value: 'office_only', label: '本办事处', anchorOptional: true, orgSelectable: false },
  { value: 'dept', label: '本部门及以下', anchorOptional: true, orgSelectable: false },
  { value: 'org', label: '本部门', anchorOptional: true, orgSelectable: false },
  { value: 'team', label: '本人及下级', anchorOptional: false, orgSelectable: false },
  { value: 'direct', label: '本人及直接下级', anchorOptional: false, orgSelectable: false },
  { value: 'self', label: '仅本人', anchorOptional: false, orgSelectable: false },
]
// 模块层 + 档位槽层(module:action) 的范围模型(同 ModuleScopeModels.asMap 的形状)
const SCOPE_MODELS = {
  customer: 'tier', reminder: 'tier', approval: 'tier', task: 'tier', score: 'tier', statistics: 'tier',
  file: 'folder', sea: 'pool', incentive: 'grant',
  'incentive:stats_view': 'tier', 'fabushi:stats_view': 'tier',
  // 【PERM-CODE-TIER-DELTA-20261215】四个新档位槽 + 激励·排行独立档(同 ModuleScopeModels 的槽层登记)
  'customer:date_edit': 'tier', 'customer:invoice_date_edit': 'tier', 'customer:import': 'tier',
  'system:user_manage': 'tier', 'incentive:rank_view': 'tier',
}

function mockApi() {
  getRoleList.mockResolvedValue({ data: roles })
  getMenuTree.mockResolvedValue({ data: menuTree })
  getRolePermScopesMock.mockResolvedValue({
    data: [{ module: 'customer', action: 'view', scope_level: 'self', anchor: 'OWNER' }],
  })
  updateRolePermScopes.mockResolvedValue({})
  updateAssigneePermScopes.mockResolvedValue({})
  getRoleOrgsMock.mockResolvedValue({ data: [] })
  updateRoleOrgsMock.mockResolvedValue({})
}

/** 把后端下发的元数据写进 store(等价于一次 fetchUserInfo 赋值); withModels=false 模拟旧后端未下发模型 */
function seedScopeMeta(withModels = true) {
  const store = useUserStore()
  store.scopeTiers = TIERS.map((t) => ({ ...t }))
  store.scopeDefault = 'self'
  store.scopeModels = withModels ? { ...SCOPE_MODELS } : {}
  store.scopeModelLabels = withModels
    ? { pool: '按公海池名单', grant: '按激励专项授权', folder: '按文件夹权限' } : {}
}

async function mountWithPermissions(permissions, roleCodes = [], withModels = true) {
  const wrapper = mount(PermScopeManager, { global: { stubs } })
  useUserStore().permissions = new Set(permissions)
  useUserStore().roles = roleCodes
  seedScopeMeta(withModels)
  await flushPromises()
  await flushPromises()
  return wrapper
}

// 新骨架: 单主体视角(选中角色/岗位/用户), 权限项行卡
const itemView = { id: 1, label: '查看客户', permission: 'customer:view' }
const logItem = { id: 2, label: '操作日志', permission: 'system:log:view' }
const financeItem = { id: 146, label: '开票回款编辑', permission: 'customer:finance:edit' }

describe('PermScopeManager 新骨架(2026-11-03 权限中心: 给谁→模块→明细)', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    localStorage.clear()
    vi.clearAllMocks()
    mockApi()
  })

  it('骨架渲染: 角色 chips + 模块导航 + 明细行 + 人话摘要', async () => {
    const wrapper = await mountWithPermissions(['system:config:view'], ['admin'])
    const text = wrapper.text()
    // 角色 chips(两个角色都渲染, 第一个默认选中)
    expect(wrapper.findAll('.psm-who-chip').length).toBe(2)
    expect(text).toContain('系统管理员')
    expect(text).toContain('行政')
    // 模块导航(客户管理/系统管理 分组)
    expect(wrapper.findAll('.psm-mod').length).toBeGreaterThanOrEqual(2)
    // 明细行: 权限项名 + 权限码
    expect(text).toContain('开票回款编辑')
    expect(text).toContain('customer:finance:edit')
    // 人话摘要条
    expect(text).toContain('在「')
  })

  it('切换角色会加载对应范围配置', async () => {
    getRolePermScopesMock.mockClear()
    const wrapper = await mountWithPermissions(['system:config:view'], ['admin'])
    getRolePermScopesMock.mockClear()
    await wrapper.vm.switchRole(roles[1])
    await flushPromises()
    expect(getRolePermScopes).toHaveBeenCalledWith('05')
  })
})

// 【FILTER-OPTIONS-DELTA-20261207】按用户配范围的选人下拉: 首屏一次取全(页长=PICKER_PAGE_SIZE),
// 此前只取 50 条, 人一多不输入搜索就找不到人; 远程搜索保留
describe('PermScopeManager 选人下拉页长', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    localStorage.clear()
    vi.clearAllMocks()
    mockApi()
  })

  it('切到"按用户"时选人请求的页长 = PICKER_PAGE_SIZE', async () => {
    getUserList.mockResolvedValue({ data: { records: [] } })
    const wrapper = await mountWithPermissions(['system:config:view'], ['admin'])
    const vm = /** @type {any} */ (wrapper.vm)
    vm.assigneeMode = 'USER'
    await vm.onModeChange()
    // 带关键字搜一次: 调用参数在本组件里唯一
    await vm.searchUserOptions('李')
    expect(getUserList).toHaveBeenCalledWith({ current: 1, size: PICKER_PAGE_SIZE, keyword: '李' })
  })
})

describe('PermScopeManager 编辑门控（system:scope:grant）', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    localStorage.clear()
    vi.clearAllMocks()
    mockApi()
  })

  it('admin 且持有 system:scope:grant 时可保存角色权限范围', async () => {
    const wrapper = await mountWithPermissions(['system:config:view', 'system:scope:grant'], ['admin'])
    expect(wrapper.vm.canEditScope).toBe(true)

    await wrapper.vm.saveScope(itemView, 'office')
    await flushPromises()

    expect(updateRolePermScopes).toHaveBeenCalledWith('admin', [
      { module: 'customer', action: 'view', scopeLevel: 'office', anchor: 'OWNER' },
    ])
  })

  it('只有 system:config:view 时控件禁用、入口拦截并给出只读提示', async () => {
    const wrapper = await mountWithPermissions(['system:config:view'])
    expect(wrapper.vm.canEditScope).toBe(false)
    // 只读提示渲染
    expect(wrapper.text()).toContain('只读')

    await wrapper.vm.saveScope(itemView, 'office')
    await wrapper.vm.resetCurrent()
    await flushPromises()

    // 不再发出写入请求，也不再出现"界面已改、实际没变"的假成功
    expect(updateRolePermScopes).not.toHaveBeenCalled()
    expect(updateAssigneePermScopes).not.toHaveBeenCalled()
    expect(ElMessage.warning).toHaveBeenCalled()
  })

  it('非 admin 只有 system:config:edit、没有 system:scope:grant 时只读', async () => {
    const wrapper = await mountWithPermissions(['system:config:view', 'system:config:edit'], ['sales'])
    expect(wrapper.vm.canEditScope).toBe(false)

    await wrapper.vm.saveScope(itemView, 'office')
    await flushPromises()

    expect(updateRolePermScopes).not.toHaveBeenCalled()
    expect(ElMessage.warning).toHaveBeenCalled()
  })
})

describe('PermScopeManager 权限码 → 后端 (module, action) 显式映射', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    localStorage.clear()
    vi.clearAllMocks()
    mockApi()
  })

  it('只对真实消费、且走档位模型的权限码显示范围控件', async () => {
    const wrapper = await mountWithPermissions(['system:config:view'], ['admin'])
    const vm = /** @type {any} */ (wrapper.vm)
    // 【2026-11-03 范围对账】incentive:view/file:view 为死配置已摘; score 真消费已补
    // 【WP1.5 2026-11-13 锁定决策#7】statistics:view 数据范围档退役(只做入口码, 统计走 customer:view 单一源)
    // 【PERM-SCOPE-DELTA-20261202 Q4】公海按池名单、激励记录按专项授权 → 不给档位下拉;
    // 但四项激励统计/法布施团队统计是独立档位槽(module:action 槽层模型), 仍走档位
    // 【PERM-CODE-TIER-DELTA-20261215】两个日期码、客户导入、三个用户码各有自己的档位(权限一律「码 + 档位」)
    for (const p of ['customer:view', 'customer:edit', 'customer:delete', 'customer:finance:edit',
      'reminder:view', 'approval:view', 'task:view', 'system:log:view', 'score:view',
      'incentive:stats:view', 'incentive:rank:view', 'fabushi:stats:view',
      'customer:date:edit', 'customer:invoice-date:edit', 'customer:import',
      'system:user:add', 'system:user:edit', 'system:user:delete']) {
      expect(vm.isScopeDriven({ permission: p }), p).toBe(true)
    }
    // 【INCENTIVE-SECOND-GATE-DELTA-20261216】激励类别管理、激励专项授权是全公司配置, 不带档位(incentive:edit 已退役)
    for (const p of ['system:role:edit', 'sea:config', 'customer:export', 'customer:add', 'contact:view', 'finance:view',
      'sea:view', 'incentive:view', 'incentive:category:manage', 'incentive:grant:manage', 'file:view', 'system:menu:view', 'statistics:view']) {
      expect(vm.isScopeDriven({ permission: p }), p).toBe(false)
    }
    // 公海/激励记录/文件 行给直达入口而不是档位下拉
    expect(vm.panelLinkOf({ permission: 'sea:view' })?.pane).toBe('sea')
    expect(vm.panelLinkOf({ permission: 'incentive:view' })?.pane).toBe('incentive')
  })

  // 【PERM-CODE-TIER-DELTA-20261215】激励排行查看: 自己的一行下拉, 读写 (incentive, rank_view), 不再与统计共用 stats_view
  it('激励排行查看读写自己的档位 (incentive, rank_view), 与激励统计互不影响', async () => {
    getRolePermScopesMock.mockResolvedValue({
      data: [{ module: 'incentive', action: 'rank_view', scope_level: 'office', anchor: 'ORG' }],
    })
    const wrapper = await mountWithPermissions(['system:config:view', 'system:scope:grant'], ['admin'])
    const vm = /** @type {any} */ (wrapper.vm)
    const rankItem = { id: 21, label: '激励排行查看', permission: 'incentive:rank:view' }
    const statsItem = { id: 20, label: '激励统计查看', permission: 'incentive:stats:view' }
    // 已保存的排行档回显在排行这一行; 统计那一行没有自己的行, 仍回落角色旧默认(仅本人)
    expect(vm.scopeOf(rankItem)).toBe('office')
    expect(vm.anchorOf(rankItem)).toBe('ORG')
    expect(vm.scopeOf(statsItem)).toBe('self')

    updateRolePermScopesMock.mockClear()
    await vm.saveScope(rankItem, 'region')
    await flushPromises()
    // 只换档位、没另选锚点: 沿用这一行已保存的锚点(按组织)
    expect(updateRolePermScopes).toHaveBeenCalledWith('admin', [
      { module: 'incentive', action: 'rank_view', scopeLevel: 'region', anchor: 'ORG' },
    ])
    wrapper.unmount()
  })

  // 【PERM-CODE-TIER-DELTA-20261215】两个日期码、客户导入、三个用户码: 保存写到各自的档位槽; 已保存的档能回显
  it('两个日期码、客户导入、三个用户码各存各的档位槽', async () => {
    const wrapper = await mountWithPermissions(['system:config:view', 'system:scope:grant'], ['admin'])
    const vm = /** @type {any} */ (wrapper.vm)
    const rows = [
      [{ id: 31, label: '修改客户保护日期', permission: 'customer:date:edit' }, { module: 'customer', action: 'date_edit' }],
      [{ id: 32, label: '最近开票日编辑', permission: 'customer:invoice-date:edit' }, { module: 'customer', action: 'invoice_date_edit' }],
      [{ id: 33, label: '客户导入', permission: 'customer:import' }, { module: 'customer', action: 'import' }],
      [{ id: 34, label: '用户新增', permission: 'system:user:add' }, { module: 'system', action: 'user_manage' }],
      [{ id: 35, label: '用户编辑', permission: 'system:user:edit' }, { module: 'system', action: 'user_manage' }],
      [{ id: 36, label: '用户删除', permission: 'system:user:delete' }, { module: 'system', action: 'user_manage' }],
    ]
    for (const [row, slot] of rows) {
      updateRolePermScopesMock.mockClear()
      await vm.saveScope(row, 'region')
      await flushPromises()
      expect(updateRolePermScopes).toHaveBeenCalledWith('admin', [
        { module: slot.module, action: slot.action, scopeLevel: 'region', anchor: 'OWNER' },
      ])
    }
    wrapper.unmount()
  })

  it('已保存的「用户管理」档同时回显在用户新增 / 编辑 / 删除三行上; 日期档不串到客户·编辑', async () => {
    getRolePermScopesMock.mockResolvedValue({
      data: [
        { module: 'system', action: 'user_manage', scope_level: 'region', anchor: 'ORG' },
        { module: 'customer', action: 'date_edit', scope_level: 'self', anchor: 'OWNER' },
      ],
    })
    const wrapper = await mountWithPermissions(['system:config:view'], ['admin'])
    const vm = /** @type {any} */ (wrapper.vm)
    for (const permission of ['system:user:add', 'system:user:edit', 'system:user:delete']) {
      expect(vm.scopeOf({ permission }), permission).toBe('region')
      expect(vm.anchorOf({ permission }), permission).toBe('ORG')
    }
    expect(vm.scopeOf({ permission: 'customer:date:edit' })).toBe('self')
    // 客户·编辑自己没有配 → 回落角色旧默认, 不跟着日期档走
    expect(vm.scopeOf({ permission: 'customer:edit' })).toBe('self')
    expect(vm.scopeOf({ permission: 'customer:invoice-date:edit' })).toBe('self')
    wrapper.unmount()
  })

  it('旧后端未下发模型时按档位处理(回退口径不变)', async () => {
    const wrapper = await mountWithPermissions(['system:config:view'], ['admin'], false)
    const vm = /** @type {any} */ (wrapper.vm)
    expect(vm.isScopeDriven({ permission: 'sea:view' })).toBe(true)
    expect(vm.isScopeDriven({ permission: 'incentive:stats:view' })).toBe(true)
  })

  it('档位下拉清单来自后端下发的 11 档(由宽到窄), 组件不自带档位', async () => {
    const wrapper = await mountWithPermissions(['system:config:view'], ['admin'])
    const vm = /** @type {any} */ (wrapper.vm)
    expect(vm.scopeOptions.map((o) => o.value)).toEqual(TIERS.map((t) => t.value))
    expect(vm.scopeOptions).toHaveLength(11)
    expect(vm.scopeLabelOf('region_only')).toBe('本大区')
    // 自定义组织档的元数据标了"要选组织"(角色管理弹窗据此决定显示组织矩阵)
    expect(useUserStore().scopeTierOf('custom')?.orgSelectable).toBe(true)
  })

  it('默认锚点=按负责人; 按人的档位即使存量写了 ORG 也按负责人解析', async () => {
    const wrapper = await mountWithPermissions(['system:config:view'], ['admin'])
    const vm = /** @type {any} */ (wrapper.vm)
    // customer:view 存量 = self/OWNER
    expect(vm.anchorOf(itemView)).toBe('OWNER')
    expect(vm.anchorOptional('self')).toBe(false)
    expect(vm.anchorOptional('direct')).toBe(false)
    expect(vm.anchorOptional('team')).toBe(false)
    expect(vm.anchorOptional('office')).toBe(true)
    // 存量把"仅本人"存成 ORG(老 bug 的来源): 界面不再回显可选组织锚
    getRolePermScopesMock.mockResolvedValue({
      data: [{ module: 'customer', action: 'view', scope_level: 'self', anchor: 'ORG' }],
    })
    await vm.switchRole(roles[1])
    await flushPromises()
    expect(vm.anchorOf(itemView)).toBe('OWNER')
  })

  it('以人为锚的档位保存时锚点强制 OWNER', async () => {
    const wrapper = await mountWithPermissions(['system:config:view', 'system:scope:grant'], ['admin'])
    const vm = /** @type {any} */ (wrapper.vm)
    await vm.saveScope(itemView, 'direct', 'ORG')
    await flushPromises()
    expect(updateRolePermScopes).toHaveBeenCalledWith('admin', [
      { module: 'customer', action: 'view', scopeLevel: 'direct', anchor: 'OWNER' },
    ])
  })

  it('角色默认范围: 未单独设置时显示角色旧默认(兜底档位), 保存写 (*,*) 行且仅角色模式可写', async () => {
    const wrapper = await mountWithPermissions(['system:config:view', 'system:scope:grant'], ['admin'])
    const vm = /** @type {any} */ (wrapper.vm)
    // roles 夹具没带 dataScope → 回退后端兜底档位
    expect(vm.defaultScopeOf()).toBe('self')
    expect(vm.roleDefaultTier).toBe('self')

    await vm.saveDefaultScope('region')
    await flushPromises()
    expect(updateRolePermScopes).toHaveBeenCalledWith('admin', [
      { module: '*', action: '*', scopeLevel: 'region', anchor: 'OWNER' },
    ])
    expect(vm.defaultScopeOf()).toBe('region')

    updateRolePermScopesMock.mockClear()
    vm.assigneeMode = 'USER'
    await vm.saveDefaultScope('office')
    expect(updateRolePermScopes).not.toHaveBeenCalled()
  })

  /** UI 端到端实测补: 没单独配置的权限码, 行上显示的档位/锚点必须跟随默认范围行(后端就是这么解析的), 并标"随默认" */
  it('没单独配置的行跟随默认范围行(档位+锚点), 自己有配置的行不被默认行影响', async () => {
    getRolePermScopesMock.mockResolvedValue({
      data: [
        { module: '*', action: '*', scope_level: 'region', anchor: 'ORG' },
        { module: 'customer', action: 'edit', scope_level: 'self', anchor: 'ORG' },
      ],
    })
    const wrapper = await mountWithPermissions(['system:config:view'], ['admin'])
    const vm = /** @type {any} */ (wrapper.vm)
    const editItem = { id: 2, label: '客户编辑', permission: 'customer:edit' }
    // customer:view 没有自己的行 → 跟默认行: 本大区及以下 + 按客户归属组织
    expect(vm.scopeOf(itemView)).toBe('region')
    expect(vm.anchorOf(itemView)).toBe('ORG')
    expect(vm.inheritsDefault(itemView)).toBe(true)
    // customer:edit 自己配了仅本人(存量脏锚点 ORG) → 按人档恒按负责人, 且不算"随默认"
    expect(vm.scopeOf(editItem)).toBe('self')
    expect(vm.anchorOf(editItem)).toBe('OWNER')
    expect(vm.inheritsDefault(editItem)).toBe(false)
    wrapper.unmount()
  })

  it('没有默认范围行时, 没单独配置的行回落到角色旧默认/兜底档位, 不标"随默认"', async () => {
    const wrapper = await mountWithPermissions(['system:config:view'], ['admin'])
    const vm = /** @type {any} */ (wrapper.vm)
    expect(vm.scopeOf(itemView)).toBe('self')
    expect(vm.inheritsDefault(itemView)).toBe(false)
    wrapper.unmount()
  })

  it('已保存的 (system, view) 配置能回显到 system:log:view 行', async () => {
    getRolePermScopesMock.mockResolvedValue({
      data: [{ module: 'system', action: 'view', scope_level: 'office', anchor: 'ORG' }],
    })
    const wrapper = await mountWithPermissions(['system:config:view'], ['admin'])
    expect(wrapper.vm.scopeOf(logItem)).toBe('office')
    expect(wrapper.vm.anchorOf(logItem)).toBe('ORG')
  })

  it('system:log:view 保存为 (system, view) 而非死配置 (system, log)', async () => {
    const wrapper = await mountWithPermissions(['system:config:view', 'system:scope:grant'], ['admin'])
    await wrapper.vm.saveScope(logItem, 'office')
    await flushPromises()

    // 【PERM-SCOPE-DELTA-20261202】未显式选锚点 = 按负责人(Owner 拍板默认按人; 按客户归属组织为可选项)
    expect(updateRolePermScopes).toHaveBeenCalledWith('admin', [
      { module: 'system', action: 'view', scopeLevel: 'office', anchor: 'OWNER' },
    ])
  })

  it('未接入映射的权限码不写入范围配置', async () => {
    // 用户新增 2026-12-15 起已接入「用户管理」档位(见上面几条), 这里换一个确实没有档位的码
    const wrapper = await mountWithPermissions(['system:config:view', 'system:scope:grant'], ['admin'])
    await wrapper.vm.saveScope({ id: 3, label: '角色编辑', permission: 'system:role:edit' }, 'office')
    await flushPromises()

    expect(updateRolePermScopes).not.toHaveBeenCalled()
    expect(ElMessage.warning).toHaveBeenCalled()
  })
})

describe('PermScopeManager 自定义组织集合入口（PERM-SCOPE-DELTA-20261206 R3）', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    localStorage.clear()
    vi.clearAllMocks()
    mockApi()
  })

  it('R3a 角色模式读这个角色的组织集合; 有权限码选了「自定义组织」而集合为空时, 集合条与该行、摘要都给出提醒', async () => {
    getRolePermScopesMock.mockResolvedValue({
      data: [{ module: 'customer', action: 'view', scope_level: 'custom', anchor: 'OWNER' }],
    })
    const wrapper = await mountWithPermissions(['system:config:view'], ['admin'])
    expect(getRoleOrgs).toHaveBeenCalledWith(1)
    const text = wrapper.text()
    expect(text).toContain('自定义组织集合')
    expect(text).toContain('未勾选组织')
    expect(text).toContain('有权限码选了「自定义组织」但还没勾组织')
    expect(wrapper.findAll('.psm-orgset-tag').map(w => w.text())).toContain('未勾组织，按仅本人')
    // 摘要/保存提示用的档位文案同样带上"未勾组织"(摘要只列已启用的码, 这里直接验文案函数)
    expect(/** @type {any} */ (wrapper.vm).scopeTextOf('custom')).toBe('自定义组织（未勾组织，按仅本人）')
  })

  it('R3b 维护集合: 弹窗里改完保存 = 整体替换(PUT /system/roles/{id}/orgs), 集合条随之更新', async () => {
    getRoleOrgsMock.mockResolvedValue({ data: [11, 12] })
    const wrapper = await mountWithPermissions(['system:config:view', 'system:scope:grant', 'system:role:edit'], ['admin'])
    const vm = /** @type {any} */ (wrapper.vm)
    expect(wrapper.text()).toContain('2 个组织')
    vm.openOrgSet()
    await flushPromises()
    expect(wrapper.find('.dialog').text()).toContain('保存并生效')
    expect(wrapper.find('.dialog .org-set-picker-stub').exists()).toBe(true)
    vm.orgSetDraft = [11, 13, 14]
    await vm.saveOrgSet()
    await flushPromises()
    expect(updateRoleOrgs).toHaveBeenCalledWith(1, [11, 13, 14])
    expect(wrapper.text()).toContain('3 个组织')
    expect(vm.orgSetVisible).toBe(false)
  })

  it('R3c 没有 system:role:edit: 只能查看, 弹窗里没有保存按钮, 也不会写接口', async () => {
    // 【2026-12-30 双端对齐】admin 角色走全权限旁路；验证无码只读须用非 admin 角色
    const wrapper = await mountWithPermissions(['system:config:view', 'system:scope:grant'], ['05'])
    const vm = /** @type {any} */ (wrapper.vm)
    expect(wrapper.text()).toContain('查看')
    vm.openOrgSet()
    await flushPromises()
    expect(wrapper.find('.dialog').text()).not.toContain('保存并生效')
    await vm.saveOrgSet()
    expect(updateRoleOrgs).not.toHaveBeenCalled()
  })

  it('R3d 角色集合为空时选「自定义组织」: 后端不接受没有组织绑定的自定义范围, 所以不提供"照样保存"——确认框只把人引到维护弹窗, 两种选择都不写接口', async () => {
    const wrapper = await mountWithPermissions(['system:config:view', 'system:scope:grant', 'system:role:edit'], ['admin'])
    const vm = /** @type {any} */ (wrapper.vm)
    confirmMock.mockClear()

    // 「去勾组织」: 打开维护弹窗, 这一行不保存
    confirmMock.mockResolvedValueOnce('confirm')
    await vm.saveScope(itemView, 'custom')
    await flushPromises()
    expect(confirmMock).toHaveBeenCalledTimes(1)
    const [message, title, options] = confirmMock.mock.calls[0]
    expect(title).toBe('还没勾组织')
    expect(String(message)).toContain('先勾组织才能保存')
    expect(options.confirmButtonText).toBe('去勾组织')
    expect(options.cancelButtonText).toBe('取消')
    expect(vm.orgSetVisible).toBe(true)
    expect(updateRolePermScopes).not.toHaveBeenCalled()

    // 「取消」: 维护弹窗不开, 这一行也不保存
    vm.orgSetVisible = false
    confirmMock.mockRejectedValueOnce(new Error('cancel'))
    await vm.saveScope(itemView, 'custom')
    await flushPromises()
    expect(vm.orgSetVisible).toBe(false)
    expect(updateRolePermScopes).not.toHaveBeenCalled()
  })

  it('R3f 角色集合非空时选「自定义组织」: 不弹确认, 直接保存', async () => {
    getRoleOrgsMock.mockResolvedValue({ data: [11] })
    const wrapper = await mountWithPermissions(['system:config:view', 'system:scope:grant', 'system:role:edit'], ['admin'])
    const vm = /** @type {any} */ (wrapper.vm)
    confirmMock.mockClear()
    await vm.saveScope(itemView, 'custom')
    await flushPromises()
    expect(confirmMock).not.toHaveBeenCalled()
    expect(updateRolePermScopes).toHaveBeenCalledWith('admin', [
      { module: 'customer', action: 'view', scopeLevel: 'custom', anchor: 'OWNER' },
    ])
    expect(ElMessage.success).toHaveBeenCalledWith(expect.stringContaining('自定义组织'))
    expect(ElMessage.success).not.toHaveBeenCalledWith(expect.stringContaining('未勾组织'))
  })

  it('R3e 按岗位: 「自定义组织」在下拉里禁用; 仍强行保存被拦截且不写接口', async () => {
    const wrapper = await mountWithPermissions(['system:config:view', 'system:scope:grant'], ['admin'])
    const vm = /** @type {any} */ (wrapper.vm)
    expect(vm.scopeOptions.find((o) => o.value === 'custom').disabled).toBe(false)
    vm.assigneeMode = 'POSITION'
    vm.selectedKey = '7'
    await flushPromises()
    expect(vm.scopeOptions.find((o) => o.value === 'custom').disabled).toBe(true)
    expect(vm.scopeOptions.find((o) => o.value === 'dept').disabled).toBe(false)

    await vm.saveScope(itemView, 'custom')
    await flushPromises()
    expect(updateAssigneePermScopes).not.toHaveBeenCalled()
    expect(ElMessage.warning).toHaveBeenCalledWith(expect.stringContaining('岗位没有独立的组织集合'))
  })
})

// 【TEST-GAP-PC-DEFECTS-DELTA-20261216 · CHK-20261216-04】带档位下拉的行，名字后面给一个「?」气泡放说明。
// 此前三句说明页面上根本看不到：「用户归谁管在『用户新增 / 编辑 / 删除』的档位配」只写在旧矩阵页（已没人用）的一张卡片里；
// 激励统计 / 排行「独立数据范围」两句、字段级权限那句，代码里只给「没有下拉」的行画——而这几行现在都有下拉。
// 上一张变更单（PERM-CODE-TIER-DELTA-20261215）第三节「权限中心加一句」那条验收，在这里补上。
describe('PermScopeManager 带档位下拉的行上的说明（TEST-GAP-PC-DEFECTS-DELTA-20261216）', () => {
  const tree = [
    {
      id: 90, menuName: '系统管理', menuType: 1, permission: null,
      children: [
        { id: 91, menuName: '新增人员', menuType: 3, permission: 'system:user:add', children: [] },
        { id: 92, menuName: '编辑人员', menuType: 3, permission: 'system:user:edit', children: [] },
        { id: 93, menuName: '删除人员', menuType: 3, permission: 'system:user:delete', children: [] },
        { id: 97, menuName: '菜单查看', menuType: 3, permission: 'system:menu:view', children: [] },
      ],
    },
    {
      id: 20, menuName: '四项激励', menuType: 2, permission: null,
      children: [
        { id: 94, menuName: '激励统计查看', menuType: 3, permission: 'incentive:stats:view', children: [] },
        { id: 95, menuName: '激励排行查看', menuType: 3, permission: 'incentive:rank:view', children: [] },
        { id: 98, menuName: '激励记录查看', menuType: 3, permission: 'incentive:view', children: [] },
      ],
    },
    {
      id: 11, menuName: '客户管理', menuType: 2, permission: 'customer:view',
      children: [
        { id: 115, menuName: '客户列表', menuType: 2, permission: 'customer:view', children: [] },
        { id: 96, menuName: '修改客户保护日期', menuType: 3, permission: 'customer:date:edit', children: [] },
      ],
    },
  ]

  /** 逐个模块走一遍，收集每一行上「?」气泡里的说明：{ 权限码: 说明 }；这一行没有「?」就是空串 */
  async function notesOnEveryRow(wrapper, vm) {
    const found = {}
    for (const m of vm.modules) {
      vm.current = m.name
      await flushPromises()
      for (const row of wrapper.findAll('.psm-row')) {
        const code = row.find('.psm-row-code').text()
        const note = row.find('.psm-row-note')
        found[code] = note.exists() ? String(/** @type {any} */ (note.element.parentElement).getAttribute('data-content') || '') : ''
      }
    }
    return found
  }

  async function mountTheRows() {
    setActivePinia(createPinia())
    localStorage.clear()
    vi.clearAllMocks()
    mockApi()
    getMenuTreeMock.mockResolvedValue({ data: tree })
    const wrapper = await mountWithPermissions(['system:config:view'], ['admin'])
    const vm = /** @type {any} */ (wrapper.vm)
    return { wrapper, vm }
  }

  it('用户管理三个码、激励统计 / 排行两个码、字段级权限的行上有「?」，文字对得上', async () => {
    const { wrapper, vm } = await mountTheRows()

    const notes = await notesOnEveryRow(wrapper, vm)

    for (const code of ['system:user:add', 'system:user:edit', 'system:user:delete']) {
      expect(notes[code], code).toContain('用户新增 / 编辑 / 删除')
      expect(notes[code], code).toContain('档位')
      expect(notes[code], code).toContain('组织架构')
    }
    expect(notes['incentive:stats:view']).toBe('四项激励独立数据范围(与统计分析档位解耦, 可分别勾选)')
    expect(notes['incentive:rank:view']).toBe('四项激励·排行独立数据范围(与统计各选各的档位)')
    expect(notes['customer:date:edit']).toBe('字段级权限(按这一行自己的档位)')
    wrapper.unmount()
  })

  it('普通开关行、普通档位行、按专项授权的行都不加「?」（它们的说明本来就显示在行里，或者没有特别要说的）', async () => {
    const { wrapper, vm } = await mountTheRows()

    const notes = await notesOnEveryRow(wrapper, vm)

    expect(notes['system:menu:view']).toBe('')
    expect(notes['customer:view']).toBe('')
    expect(notes['incentive:view']).toBe('')
    wrapper.unmount()
  })

  it('气泡有宽度上限：长说明折成几行、对着「?」显示，不横着拉成一条（真实浏览器里量过，不限宽度是一条 1074 像素宽、顶到窗口左边的长条）', async () => {
    const { wrapper, vm } = await mountTheRows()
    vm.current = '系统管理'
    await flushPromises()

    const tips = wrapper.findAll('.psm-row .tooltip')
    expect(tips.length).toBe(3)
    for (const tip of tips) expect(tip.attributes('popper-class')).toBe('psm-row-note-popper')

    // 气泡挂在 body 下，组件的 scoped 样式够不着：要有全局规则（:global(.…) 或不带 scoped 的样式块）给它定宽度上限
    const source = readFileSync('src/views/system/PermScopeManager.vue', 'utf-8')
    expect(source).toMatch(/\.psm-row-note-popper\)?\s*\{[^}]*max-width:\s*\d+px/)
    wrapper.unmount()
  })
})
