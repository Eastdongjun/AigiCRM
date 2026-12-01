import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'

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
vi.mock('vue-router', () => ({
  useRouter: () => ({ push }),
  useRoute: () => ({ path: '/dashboard', meta: {} })
}))

import LayoutIndex from './index.vue'
import { getUserInfo } from '@/api/auth'
import { changePassword } from '@/api/system'
/** @type {import('vitest').Mock} */
const getUserInfoMock = /** @type {any} */ (getUserInfo)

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
