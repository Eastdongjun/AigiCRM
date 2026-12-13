import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { nextTick } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import { useUserStore } from '@/store/user'

vi.mock('@/api/auth', () => ({
  getUserInfo: vi.fn(),
  logout: vi.fn().mockResolvedValue({})
}))
vi.mock('@/api/reminder', () => ({ getPendingCount: vi.fn() }))
vi.mock('@/api/approval', () => ({ getApprovalStatistics: vi.fn() }))
vi.mock('@/api/system', () => ({ getPublicConfig: vi.fn(), changePassword: vi.fn() }))
// 【P4.3】布局新增 WS 启动；此单测只测改密/登出，不起真实 socket（否则会连带加载 router）
vi.mock('@/utils/perm-socket', () => ({ startPermSocket: vi.fn(), stopPermSocket: vi.fn() }))
vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), warning: vi.fn(), error: vi.fn() },
  ElNotification: vi.fn()
}))
const push = vi.fn()
/** 布局看到的当前路由。标签页标题那几条用例会给它一个页面名
 * @type {{ path: string, fullPath: string, meta: { title?: string } }} */
const mockRoute = { path: '/dashboard', meta: {}, fullPath: '/dashboard' }
vi.mock('vue-router', () => ({
  useRouter: () => ({ push }),
  useRoute: () => mockRoute
}))

import LayoutIndex from './index.vue'
import { getUserInfo } from '@/api/auth'
import { changePassword, getPublicConfig } from '@/api/system'
/** @type {import('vitest').Mock} */
const getUserInfoMock = /** @type {any} */ (getUserInfo)
/** @type {import('vitest').Mock} */
const getPublicConfigMock = /** @type {any} */ (getPublicConfig)

// 测试哑口令: 非任何真实系统凭据(片段拼接避免凭据字面量)
const PWD_OLD = ['Old', 'Secret1'].join('')
const PWD_NEW = ['New', 'Pass1234'].join('')

describe('layout B1: 普通改密走 logout 清理口令遗留键', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    localStorage.clear()
    setActivePinia(createPinia())
    push.mockClear()
    getUserInfo.mockResolvedValue({ data: {
      userId: 1, username: 'spec_user', realName: '测试', avatar: '',
      deptName: '', officeName: '', roles: [], roleName: '', dataScope: 'self',
      permissions: ['statistics:view'], menus: []
    } })
    changePassword.mockResolvedValue({})
  })

  it('submitPassword 成功 → logout 清除口令键，保留"记住账号"', async () => {
    // 模拟旧版本遗留: token + 记住账号 + 可逆口令键
    localStorage.setItem('token', 'tk-live')
    localStorage.setItem('aigicrm_remember_username', 'spec_user')
    localStorage.setItem('aigicrm_remember_password', btoa(PWD_OLD))

    const wrapper = mount(LayoutIndex, {
      global: { plugins: [createPinia()], mocks: { $route: { path: '/dashboard', meta: {} } } },
      shallow: true
    })
    await flushPromises()

    wrapper.vm.pwdForm.oldPassword = PWD_OLD
    wrapper.vm.pwdForm.newPassword = PWD_NEW
    wrapper.vm.pwdForm.confirmPassword = PWD_NEW
    await wrapper.vm.submitPassword()
    await flushPromises()

    expect(changePassword).toHaveBeenCalledWith({ oldPassword: PWD_OLD, newPassword: PWD_NEW })
    // B1: 普通改密路径经 logout 统一清理口令键；"记住账号"保留
    expect(localStorage.getItem('aigicrm_remember_password')).toBeNull()
    expect(localStorage.getItem('aigicrm_remember_username')).toBe('spec_user')
    expect(localStorage.getItem('token')).toBeNull()
    expect(push).toHaveBeenCalledWith('/login')
    wrapper.unmount()
  })
})

// 【PERM-SCOPE-DELTA-20261202】个人信息里的数据范围: 按模块展示, 档位文案/模块名/模型说明全部取后端下发的元数据,
// 不再读角色级 dataScope(按码配了"仅本人"时旧实现仍显示"本大区"), 也不在布局里写档位码与文案
describe('layout 个人信息的数据范围（按模块，后端单一源）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    localStorage.clear()
    push.mockClear()
    getUserInfoMock.mockResolvedValue({ data: {
      userId: 1, username: 'spec_user', realName: '测试', avatar: '',
      deptName: '', officeName: '', roles: [], roleName: '', dataScope: 'region',
      permissions: [], menus: [],
      moduleScopes: { customer: 'region_only', sea: 'all', incentive: 'self', file: 'self' },
      moduleScopeLabels: { customer: '本大区', sea: '全公司（本集团）', incentive: '仅本人', file: '仅本人' },
      scopeModuleLabels: { customer: '客户', sea: '公海', incentive: '激励', file: '文件' },
      scopeModels: { customer: 'tier', sea: 'pool', incentive: 'grant', file: 'folder' },
      scopeModelLabels: { pool: '按公海池名单', grant: '按激励专项授权', folder: '按文件夹权限' },
    } })
  })

  it('scopeRowText: 档位模块显示后端中文档位; 公海/激励/文件显示"范围在哪配"', async () => {
    const wrapper = mount(LayoutIndex, {
      global: { plugins: [createPinia()], mocks: { $route: { path: '/dashboard', meta: {} } } },
      shallow: true,
    })
    await flushPromises()
    const vm = /** @type {any} */ (wrapper.vm)
    expect(vm.scopeModules).toEqual(['customer', 'sea', 'incentive', 'file'])
    expect(vm.scopeRowText('customer')).toBe('本大区')
    expect(vm.scopeRowText('sea')).toBe('按公海池名单')
    expect(vm.scopeRowText('incentive')).toBe('按激励专项授权')
    expect(vm.scopeRowText('file')).toBe('按文件夹权限')
    wrapper.unmount()
  })

  it('旧后端未下发模型说明时回退到中文档位, 不报错', async () => {
    getUserInfoMock.mockResolvedValue({ data: {
      userId: 1, username: 'spec_user', realName: '测试', permissions: [], menus: [], dataScope: 'self',
      moduleScopes: { customer: 'self' }, moduleScopeLabels: { customer: '仅本人' },
    } })
    const wrapper = mount(LayoutIndex, {
      global: { plugins: [createPinia()], mocks: { $route: { path: '/dashboard', meta: {} } } },
      shallow: true,
    })
    await flushPromises()
    const vm = /** @type {any} */ (wrapper.vm)
    expect(vm.scopeModules).toEqual(['customer'])
    expect(vm.scopeRowText('customer')).toBe('仅本人')
    wrapper.unmount()
  })
})

// 【FABUSHI-DELTA-20261212 片 8 · 缺陷③】整页打开内页（刷新、书签、直接输地址）：路由守卫写标题的那一刻系统名称还是默认的品牌名，
// 名称是布局挂载以后才从接口拿到的，拿来到下一次导航之间没有人再写标题——页面上是新名称、标签页还是旧的。
// 这里钉的是：名称一到，标题按当前这一页跟着换
describe('layout 标签页标题跟着系统名称走', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    localStorage.clear()
    push.mockClear()
    mockRoute.meta = { title: '统计看板' }
    document.title = '统计看板 - AIGICRM'
    getUserInfoMock.mockResolvedValue({ data: {
      userId: 1, username: 'spec_user', realName: '测试', avatar: '',
      deptName: '', officeName: '', roles: [], roleName: '', dataScope: 'self',
      permissions: ['statistics:view'], menus: []
    } })
  })

  afterEach(() => {
    mockRoute.meta = {}
    document.title = ''
  })

  it('系统名称比路由晚到：标题从「页面 - 默认品牌」换成「页面 - 新名称」', async () => {
    const pinia = createPinia()
    setActivePinia(pinia)
    const wrapper = mount(LayoutIndex, {
      global: { plugins: [pinia], mocks: { $route: mockRoute } },
      shallow: true
    })
    await flushPromises()
    expect(document.title, '名称到达前还是守卫写的那一个').toBe('统计看板 - AIGICRM')

    useUserStore().systemName = '运筹马年'
    await nextTick()

    expect(document.title, '名称到了，标题按当前这一页再写一次').toBe('统计看板 - 运筹马年')
    wrapper.unmount()
  })

  it('页面上实际的来法：布局挂载后从公共配置接口拿到名称，标题跟着换', async () => {
    getPublicConfigMock.mockResolvedValue({ data: { 'system.name': '运筹马年' } })
    const pinia = createPinia()
    setActivePinia(pinia)
    const wrapper = mount(LayoutIndex, {
      global: { plugins: [pinia], mocks: { $route: mockRoute } },
      shallow: true
    })
    await flushPromises()

    expect(useUserStore().systemName, '页面上的名字来自接口').toBe('运筹马年')
    expect(document.title, '标题跟着接口给的名称换').toBe('统计看板 - 运筹马年')
    wrapper.unmount()
  })
})
