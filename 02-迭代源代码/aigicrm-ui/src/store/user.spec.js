import { describe, it, expect, beforeEach, vi } from 'vitest'

vi.mock('@/api/auth', () => ({ getUserInfo: vi.fn(), logout: vi.fn().mockResolvedValue({}) }))
vi.mock('@/api/reminder', () => ({ getPendingCount: vi.fn() }))
vi.mock('@/api/approval', () => ({ getApprovalStatistics: vi.fn() }))
vi.mock('@/api/system', () => ({ getPublicConfig: vi.fn() }))

import { createPinia, setActivePinia } from 'pinia'
import { useUserStore } from './user'
import { getUserInfo as getUserInfoApi } from '@/api/auth'
/** @type {import('vitest').Mock} */
const getUserInfo = /** @type {any} */ (getUserInfoApi)

describe('user store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    localStorage.clear()
  })

  it('hasPermission 基于权限集合判断', () => {
    const store = useUserStore()
    expect(store.hasPermission('customer:view')).toBe(false)
    store.permissions = new Set(['customer:view', 'customer:add'])
    expect(store.hasPermission('customer:view')).toBe(true)
    expect(store.hasPermission('customer:delete')).toBe(false)
  })

  it('admin 角色拥有全部权限（与小程序/后端 admin 旁路同口径）', () => {
    const store = useUserStore()
    store.username = 'admin'
    store.roles = ['admin']
    store.permissions = new Set()
    expect(store.hasPermission('incentive:rank:view')).toBe(true)
    store.username = 'u'
    store.roles = ['06']
    expect(store.hasPermission('incentive:rank:view')).toBe(false)
  })

  it('fetchUserInfo 将后端权限数组转为 Set', async () => {
    getUserInfo.mockResolvedValue({ data: {
      userId: 1, username: 'admin', realName: '管理员', avatar: '',
      deptName: '总部', officeName: '',
      roles: ['admin'], roleName: '管理员', dataScope: 'dept',
      permissions: ['a:view', 'a:add'], menus: []
    } })
    const store = useUserStore()
    await store.fetchUserInfo()
    expect(store.username).toBe('admin')
    expect(store.dataScope).toBe('dept')
    expect(store.permissions).toBeInstanceOf(Set)
    expect(store.hasPermission('a:add')).toBe(true)
  })

  it('fetchUserInfo 同步当前集团上下文', async () => {
    getUserInfo.mockResolvedValue({ data: {
      userId: 2, username: 'multi-group', realName: '多集团用户', avatar: '',
      deptName: '总部', officeName: '', roles: [], roleName: '业务员', dataScope: 'self',
      permissions: [], menus: [], groupIds: [3, 7], currentGroupId: 7
    } })
    const store = useUserStore()
    await store.fetchUserInfo()
    expect(store.groupIds).toEqual([3, 7])
    expect(store.currentGroupId).toBe(7)
    expect(store.canSwitchGroup).toBe(true)
  })

  it('fetchUserInfo 记录服务端权限版本并持久化（P4.3）', async () => {
    getUserInfo.mockResolvedValue({ data: {
      userId: 1, username: 'admin', roles: ['admin'], permissions: [], menus: [], permEpoch: 12
    } })
    const store = useUserStore()
    await store.fetchUserInfo()
    expect(store.permEpoch).toBe(12)
    expect(localStorage.getItem('permEpoch')).toBe('12')
  })

  it('refreshForEpoch 单调拉新并广播事件，重复/旧版本不重复请求（P4.3）', async () => {
    getUserInfo.mockResolvedValue({ data: {
      userId: 1, username: 'u', roles: [], permissions: ['a:view'], menus: [], permEpoch: 12
    } })
    const store = useUserStore()
    const listener = vi.fn()
    window.addEventListener('aigicrm:permission-changed', listener)

    await store.refreshForEpoch(10)
    expect(store.permEpoch).toBe(12)
    expect(store.hasPermission('a:view')).toBe(true)
    expect(listener).toHaveBeenCalledTimes(1)

    getUserInfo.mockClear()
    expect(await store.refreshForEpoch(11)).toBe(false)
    expect(getUserInfo).not.toHaveBeenCalled()
    window.removeEventListener('aigicrm:permission-changed', listener)
  })

  it('refreshForEpoch 拉新失败不推进版本（P4.3）', async () => {
    const store = useUserStore()
    store.permEpoch = 5
    getUserInfo.mockRejectedValueOnce(new Error('network'))
    await expect(store.refreshForEpoch(6)).rejects.toThrow('network')
    expect(store.permEpoch).toBe(5)
    expect(localStorage.getItem('permEpoch')).toBeNull()
  })

  it('logout 重置状态并清除 token', () => {
    localStorage.setItem('token', 'abc')
    const store = useUserStore()
    store.username = 'admin'
    store.permissions = new Set(['x'])
    store.logout()
    expect(store.username).toBe('')
    expect(store.permissions.size).toBe(0)
    expect(localStorage.getItem('token')).toBeNull()
  })

  // 【B1】普通改密(layout submitPassword → userStore.logout)与退出登录统一走此清理
  it('logout 清除口令遗留键，保留"记住账号"键（B1）', () => {
    localStorage.setItem('token', 'abc')
    localStorage.setItem('aigicrm_remember_username', 'spec_user')
    localStorage.setItem('aigicrm_remember_password', btoa(['legacy', '-enc'].join('')))
    const store = useUserStore()
    store.logout()
    expect(localStorage.getItem('token')).toBeNull()
    expect(localStorage.getItem('aigicrm_remember_password')).toBeNull()
    expect(localStorage.getItem('aigicrm_remember_username')).toBe('spec_user')
  })
})

// 【PERM-SCOPE-DELTA-20261202 Q3/Q4】数据范围元数据: 全部来自后端 /auth/info 下发, store 只做存取与查找, 不写档位码与文案
describe('user store 数据范围元数据（后端单一源）', () => {
  const TIERS = [
    { value: 'all', label: '全公司（本集团）', description: '', anchorOptional: true, orgSelectable: false },
    { value: 'custom', label: '自定义组织', description: '', anchorOptional: true, orgSelectable: true },
    { value: 'region', label: '本大区及以下', description: '', anchorOptional: true, orgSelectable: false },
    { value: 'region_only', label: '本大区', description: '', anchorOptional: true, orgSelectable: false },
    { value: 'office', label: '本办事处及以下', description: '', anchorOptional: true, orgSelectable: false },
    { value: 'office_only', label: '本办事处', description: '', anchorOptional: true, orgSelectable: false },
    { value: 'dept', label: '本部门及以下', description: '', anchorOptional: true, orgSelectable: false },
    { value: 'org', label: '本部门', description: '', anchorOptional: true, orgSelectable: false },
    { value: 'team', label: '本人及下级', description: '', anchorOptional: false, orgSelectable: false },
    { value: 'direct', label: '本人及直接下级', description: '', anchorOptional: false, orgSelectable: false },
    { value: 'self', label: '仅本人', description: '', anchorOptional: false, orgSelectable: false },
  ]
  const PAYLOAD = {
    userId: 1, username: 'u', roles: ['sales'], roleName: '销售', permissions: [], menus: [],
    dataScope: 'region',
    moduleScopes: { customer: 'region_only', reminder: 'self', approval: 'team', task: 'self', score: 'self', statistics: 'region_only', file: 'self', sea: 'all', incentive: 'self' },
    moduleScopeLabels: { customer: '本大区', reminder: '仅本人', approval: '本人及下级', task: '仅本人', score: '仅本人', statistics: '本大区', file: '仅本人', sea: '全公司（本集团）', incentive: '仅本人' },
    scopeModuleLabels: { customer: '客户', reminder: '提醒', approval: '审批', task: '任务', score: '学分', statistics: '统计看板', file: '文件', sea: '公海', incentive: '激励' },
    scopeTiers: TIERS,
    scopeDefault: 'self',
    scopeModels: { customer: 'tier', reminder: 'tier', approval: 'tier', task: 'tier', score: 'tier', statistics: 'tier', file: 'folder', sea: 'pool', incentive: 'grant', 'incentive:stats_view': 'tier' },
    scopeModelLabels: { pool: '按公海池名单', grant: '按激励专项授权', folder: '按文件夹权限' },
    fileRelativeLevels: [
      { value: 'all', label: '全公司（本集团）', description: '', unlimited: true },
      { value: 'region', label: '本大区及以下', description: '', unlimited: false },
    ],
  }
  const loaded = async () => {
    getUserInfo.mockResolvedValue({ data: PAYLOAD })
    const store = useUserStore()
    await store.fetchUserInfo()
    return store
  }

  beforeEach(() => {
    setActivePinia(createPinia())
    localStorage.clear()
  })

  it('fetchUserInfo 原样接收后端下发的模块范围/中文档位/档位清单/模型', async () => {
    const store = await loaded()
    expect(store.moduleScopes.customer).toBe('region_only')
    expect(store.moduleScopeLabels.customer).toBe('本大区')
    expect(store.scopeModuleLabels.customer).toBe('客户')
    expect(store.scopeTiers).toHaveLength(11)
    expect(store.scopeDefault).toBe('self')
    expect(store.scopeModels.incentive).toBe('grant')
    expect(store.scopeModels['incentive:stats_view']).toBe('tier')
    expect(store.scopeModelLabels.pool).toBe('按公海池名单')
    expect(store.fileRelativeLevels).toHaveLength(2)
  })

  it('按码生效的模块范围优先于角色级 dataScope（配了"仅本人"时旧字段仍是"本大区"的老问题）', async () => {
    const store = await loaded()
    expect(store.dataScope).toBe('region')
    expect(store.moduleScope('customer')).toBe('region_only')
    expect(store.moduleScopeLabel('customer')).toBe('本大区')
    expect(store.moduleScopeLabel('reminder')).toBe('仅本人')
    expect(store.scopeModuleLabel('sea')).toBe('公海')
  })

  it('scopeLabelOf/scopeTierOf 从清单查档位; 清单里没有的码原样返回', async () => {
    const store = await loaded()
    expect(store.scopeLabelOf('office_only')).toBe('本办事处')
    expect(store.scopeLabelOf('nope')).toBe('nope')
    expect(store.scopeLabelOf('')).toBe('')
    expect(store.scopeTierOf('custom')?.orgSelectable).toBe(true)
    expect(store.scopeTierOf('self')?.anchorOptional).toBe(false)
    expect(store.scopeTierOf('nope')).toBeNull()
  })

  it('widestTier/narrowestTier = 清单首末位(由宽到窄), 清单为空时为 undefined', async () => {
    const store = await loaded()
    expect(store.widestTier).toBe('all')
    expect(store.narrowestTier).toBe('self')
    // 另一个空 store(新 pinia): 清单未下发时两端档位都是 undefined, 调用方据此不启用依赖档位的判断
    setActivePinia(createPinia())
    const empty = useUserStore()
    expect(empty.widestTier).toBeUndefined()
    expect(empty.narrowestTier).toBeUndefined()
  })

  it('scopeModelOf 先查档位槽(module:action)再查模块层; 未下发按档位', async () => {
    const store = await loaded()
    expect(store.scopeModelOf('sea', 'view')).toBe('pool')
    expect(store.scopeModelOf('incentive', 'stats_view')).toBe('tier')
    expect(store.scopeModelOf('incentive', 'view')).toBe('grant')
    expect(store.scopeModelOf('file')).toBe('folder')
    expect(store.scopeModelOf('customer')).toBe('tier')
    expect(useUserStore().scopeModelOf('anything', 'x')).toBe('tier')
  })

  it('非档位模块(公海/激励/文件)显示模型短标签而不是档位名; 走档位的模块显示后端翻译的档位', async () => {
    const store = await loaded()
    // PAYLOAD 没下发短标签 → 用模型长说明
    expect(store.moduleScopeLabel('sea')).toBe('按公海池名单')
    expect(store.moduleScopeLabel('customer')).toBe('本大区')
    store.scopeModelShortLabels = { pool: '按公海池名单', grant: '按激励专项授权', folder: '按文件夹权限' }
    expect(store.moduleScopeLabel('sea')).toBe('按公海池名单')
    expect(store.moduleScopeLabel('incentive')).toBe('按激励专项授权')
    expect(store.moduleScopeLabel('file')).toBe('按文件夹权限')
    expect(store.scopeModelHintOf('sea')).toBe('按公海池名单')
    expect(store.scopeModelHintOf('customer')).toBe('')
    // 旧后端没下发模型清单: 一律按档位文案
    getUserInfo.mockResolvedValue({ data: {
      userId: 1, permissions: [], menus: [], dataScope: 'self', moduleScopes: { sea: 'all' }, moduleScopeLabels: { sea: '全公司（本集团）' },
    } })
    await store.fetchUserInfo(true)
    expect(store.moduleScopeLabel('sea')).toBe('全公司（本集团）')
  })

  it('旧后端未下发元数据: 范围回退角色级 dataScope, 再回退后端兜底档位; 标签回原码', async () => {
    getUserInfo.mockResolvedValue({ data: {
      userId: 1, username: 'u', roles: [], permissions: [], menus: [], dataScope: 'team',
    } })
    const store = useUserStore()
    await store.fetchUserInfo()
    expect(store.moduleScope('customer')).toBe('team')
    expect(store.moduleScopeLabel('customer')).toBe('team')
    expect(store.scopeTiers).toEqual([])
    expect(store.fileRelativeLevels).toEqual([])
    expect(store.scopeDefault).toBe('')
    // 什么都没有: 不写死档位码, 返回空串由调用方兜底
    getUserInfo.mockResolvedValue({ data: { userId: 1, permissions: [], menus: [] } })
    await store.fetchUserInfo(true)
    expect(store.dataScope).toBe('')
    expect(store.moduleScope('customer')).toBe('')
  })

  // 【优化执行计划 S4-2，2026-12-10 先测后换】isAdmin 的口径此前没有用例钉。把散写的角色码换成常量之前先钉住：
  // 有 admin 角色、或登录名是 admin，都算管理员（登录名那一条是账号名的兜底，不是角色码）。
  describe('isAdmin', () => {
    it('角色里有 admin：是管理员', () => {
      const store = useUserStore()
      store.username = 'u'
      store.roles = ['admin']
      expect(store.isAdmin()).toBe(true)
    })

    it('没有 admin 角色、登录名是 admin：也是管理员（既有的账号名兜底）', () => {
      const store = useUserStore()
      store.username = 'admin'
      store.roles = ['06']
      expect(store.isAdmin()).toBe(true)
    })

    it('既没有 admin 角色、登录名也不是 admin：不是管理员', () => {
      const store = useUserStore()
      store.username = 'u'
      store.roles = ['06']
      expect(store.isAdmin()).toBe(false)
    })
  })
})
