import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'

vi.mock('@/api/auth', () => ({ login: vi.fn() }))
vi.mock('@/api/system', () => ({ getPublicConfig: vi.fn(), changePassword: vi.fn() }))
// 只 mock 组件脚本用到的指令式 API；模板组件用 stubs 提供
vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), warning: vi.fn(), error: vi.fn() },
  ElMessageBox: { prompt: vi.fn() }
}))
const push = vi.fn()
// 【片 9 · C23】登录页写标签页标题时读的是「当前这条路由」（取它的页面名）；这里给的就是登录这一条
const currentRoute = { value: { meta: { title: '登录' } } }
vi.mock('vue-router', () => ({ useRouter: () => ({ push, currentRoute }) }))
// 登录页动态 import('@/store/user') 只用 applyGroupInfo；直接 mock 避免拉入真实
// store 依赖链(api/reminder、api/approval → utils/request → 真实 router)
vi.mock('@/store/user', () => ({ useUserStore: () => ({ applyGroupInfo: vi.fn() }) }))

import LoginIndex from './index.vue'
import { login as loginMock } from '@/api/auth'
import { getPublicConfig as getPublicConfigMock, changePassword as changePasswordMock } from '@/api/system'
import { ElMessageBox } from 'element-plus'

// vi.mock 的工厂返回的是 vi.fn(): 这里按 Mock 取用, 以便设应答(类型检查基线只认声明的类型)。
// 【GL-14 2026-11-24】首登强制改密的用例(85b362d4)加上后, 这几处 mock 调用让类型检查超出基线, 默认门禁一直是红的。
const login = /** @type {import('vitest').Mock} */ (loginMock)
const getPublicConfig = /** @type {import('vitest').Mock} */ (getPublicConfigMock)
const changePassword = /** @type {import('vitest').Mock} */ (changePasswordMock)
const messageBox = /** @type {any} */ (ElMessageBox)

// 测试哑口令: 非任何真实系统凭据, 仅用于断言"口令不落盘"(片段拼接避免凭据字面量)
const PWD_OLD = ['Old', 'Secret1'].join('')
const PWD_LOGIN = ['Pass', 'w0rd'].join('')
const PWD_INIT = ['Init', 'Pass9'].join('')
const PWD_NEW = ['New', 'Pass1234'].join('')
const b64 = (p) => btoa(unescape(encodeURIComponent(p)))

const stubs = {
  'el-form': { template: '<form><slot /></form>', methods: { validate: () => Promise.resolve(true) } },
  'el-form-item': { template: '<div class="fi"><slot /></div>' },
  'el-input': { template: '<input />' },
  // 渲染插槽以便断言勾选项文案
  'el-checkbox': { template: '<label class="cb"><slot /></label>' },
  'el-button': { template: '<button><slot /></button>' },
  ForgotPasswordDialog: true,
}

const USER_KEY = 'aigicrm_remember_username'
const PASS_KEY = 'aigicrm_remember_password'

/** B1 核心断言: localStorage 中不存在任何口令(明文/base64 编码)值 */
function expectNoPasswordAnywhere(...passwords) {
  for (let i = 0; i < localStorage.length; i++) {
    const k = localStorage.key(i)
    const v = localStorage.getItem(k)
    for (const p of passwords) {
      expect(v).not.toBe(p)
      expect(v).not.toBe(b64(p))
    }
  }
}

function mountLogin() {
  return mount(LoginIndex, { global: { stubs } })
}

describe('登录页 B1: 口令不落盘 localStorage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    localStorage.clear()
    getPublicConfig.mockResolvedValue({ data: {} })
    push.mockClear()
  })

  it('登录成功只记账号，口令键不写入且遗留口令键被清除', async () => {
    // 模拟旧版本遗留: 浏览器里已有可逆口令键
    localStorage.setItem(PASS_KEY, b64(PWD_OLD))
    login.mockResolvedValue({ data: { token: 'tk-1', pwdResetRequired: 0, groupIds: [], currentGroupId: null } })
    const wrapper = mountLogin()
    wrapper.vm.form.username = 'spec_user'
    wrapper.vm.form.password = PWD_LOGIN
    await wrapper.vm.handleLogin()
    await flushPromises()
    expect(localStorage.getItem('token')).toBe('tk-1')
    expect(localStorage.getItem(USER_KEY)).toBe('spec_user')
    expect(localStorage.getItem(PASS_KEY)).toBeNull()
    expectNoPasswordAnywhere(PWD_LOGIN, PWD_OLD)
  })

  it('取消"记住账号"登录后账号/口令键均不存在', async () => {
    login.mockResolvedValue({ data: { token: 'tk-2', pwdResetRequired: 0, groupIds: [], currentGroupId: null } })
    const wrapper = mountLogin()
    wrapper.vm.form.username = 'spec_user'
    wrapper.vm.form.password = PWD_LOGIN
    wrapper.vm.form.rememberUser = false
    await wrapper.vm.handleLogin()
    await flushPromises()
    expect(localStorage.getItem(USER_KEY)).toBeNull()
    expect(localStorage.getItem(PASS_KEY)).toBeNull()
  })

  it('强制改密成功: 新口令不落盘，token 移除，账号保留', async () => {
    login.mockResolvedValue({ data: { token: 'tk-3', pwdResetRequired: 1, groupIds: [], currentGroupId: null } })
    messageBox.prompt.mockResolvedValue({ value: PWD_NEW })
    changePassword.mockResolvedValue({})
    const wrapper = mountLogin()
    wrapper.vm.form.username = 'spec_user'
    wrapper.vm.form.password = PWD_INIT
    await wrapper.vm.handleLogin()
    await flushPromises()
    expect(changePassword).toHaveBeenCalledWith({ oldPassword: PWD_INIT, newPassword: PWD_NEW })
    expect(localStorage.getItem('token')).toBeNull()
    expect(localStorage.getItem(USER_KEY)).toBe('spec_user')
    expect(localStorage.getItem(PASS_KEY)).toBeNull()
    expectNoPasswordAnywhere(PWD_NEW, PWD_INIT)
  })

  it('取消强制改密: 旧口令不写回，遗留口令键被清除', async () => {
    localStorage.setItem(PASS_KEY, b64(PWD_OLD))
    login.mockResolvedValue({ data: { token: 'tk-4', pwdResetRequired: 1, groupIds: [], currentGroupId: null } })
    messageBox.prompt.mockRejectedValue(new Error('cancel'))
    const wrapper = mountLogin()
    wrapper.vm.form.username = 'spec_user'
    wrapper.vm.form.password = PWD_INIT
    await wrapper.vm.handleLogin()
    await flushPromises()
    expect(changePassword).not.toHaveBeenCalled()
    expect(localStorage.getItem('token')).toBeNull()
    expect(localStorage.getItem(PASS_KEY)).toBeNull()
    expectNoPasswordAnywhere(PWD_INIT, PWD_OLD)
  })

  it('挂载登录页清除遗留口令键且不回填密码(管理员重置/旧版本残留场景)', async () => {
    localStorage.setItem(USER_KEY, 'spec_user')
    localStorage.setItem(PASS_KEY, b64(PWD_OLD))
    const wrapper = mountLogin()
    await flushPromises()
    expect(wrapper.vm.form.username).toBe('spec_user')
    expect(wrapper.vm.form.password).toBe('')
    expect(localStorage.getItem(PASS_KEY)).toBeNull()
    expect(localStorage.getItem(USER_KEY)).toBe('spec_user')
  })

  it('2026-11-05 用户翻案恢复: 提供"记住密码"勾选, 口令走加密档(auth_v2)且旧 base64 键仍禁写', async () => {
    // 【翻案记录】10-21 B1 下线"记住密码" → 2026-11-05 用户令恢复, 按审计自己的建议实现:
    // WebCrypto 设备密钥加密(jsdom 无 subtle → xor 降级档)+7 天有效期; 安全不变量保持:
    // 明文口令永不落盘, 旧 aigicrm_remember_password base64 键依旧禁写。
    const wrapper = mountLogin()
    await flushPromises()
    expect(wrapper.text()).toContain('记住账号')
    expect(wrapper.text()).toContain('记住密码')
    wrapper.vm.form.username = 'spec_user'
    wrapper.vm.form.password = PWD_INIT
    wrapper.vm.form.rememberPassword = true
    login.mockResolvedValue({ data: { token: 'tk-9', pwdResetRequired: 0, groupIds: [], currentGroupId: null } })
    await wrapper.vm.handleLogin()
    await flushPromises()
    expect(localStorage.getItem('aigicrm_remember_auth_v2')).not.toBeNull()
    expect(localStorage.getItem(PASS_KEY)).toBeNull()
    expectNoPasswordAnywhere(PWD_INIT)
  })

  it('未完成首启向导时登录后进入 /onboarding', async () => {
    getPublicConfig.mockResolvedValue({ data: {} })
    login.mockResolvedValue({ data: { token: 'tk-onboard', pwdResetRequired: 0, groupIds: [], currentGroupId: null } })
    const wrapper = mountLogin()
    wrapper.vm.form.username = 'spec_user'
    wrapper.vm.form.password = PWD_LOGIN
    await wrapper.vm.handleLogin()
    await flushPromises()
    expect(push).toHaveBeenCalledWith('/onboarding')
  })

  it('已完成首启向导时登录后进入 /dashboard', async () => {
    getPublicConfig.mockResolvedValue({ data: { 'onboarding.completed': 'true' } })
    login.mockResolvedValue({ data: { token: 'tk-done', pwdResetRequired: 0, groupIds: [], currentGroupId: null } })
    const wrapper = mountLogin()
    wrapper.vm.form.username = 'spec_user'
    wrapper.vm.form.password = PWD_LOGIN
    await wrapper.vm.handleLogin()
    await flushPromises()
    expect(push).toHaveBeenCalledWith('/dashboard')
  })
})

// 【片 9 · C23 · 你 12-13 定的】登录页的标签页标题跟着系统名称换。
// 登录页不在布局里：布局是「系统名称到了以后替当前这一页再写一次标题」，登录页没有这一步 —— 守卫写的是默认品牌名，
// 配置到了以后页面上的大字换了、标签页还是「登录 - AIGICRM」。
describe('登录页：标签页标题跟着系统名称换', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    localStorage.clear()
    document.title = ''
    push.mockClear()
  })

  it('公共配置到了以后，标题是「登录 - 系统名称」', async () => {
    getPublicConfig.mockResolvedValue({ data: { 'system.name': '运筹马年' } })
    mountLogin()
    await flushPromises()
    expect(document.title, '标题').toBe('登录 - 运筹马年')
  })

  it('配置里没有系统名称时，标题是「登录 - 默认品牌名」', async () => {
    getPublicConfig.mockResolvedValue({ data: {} })
    mountLogin()
    await flushPromises()
    expect(document.title, '标题').toBe('登录 - AIGICRM')
  })

  it('配置没取到（接口报错）：不去动标题', async () => {
    document.title = '登录 - 原来是这样'
    getPublicConfig.mockRejectedValue(new Error('network'))
    mountLogin()
    await flushPromises()
    expect(document.title, '标题没被改').toBe('登录 - 原来是这样')
  })
})
