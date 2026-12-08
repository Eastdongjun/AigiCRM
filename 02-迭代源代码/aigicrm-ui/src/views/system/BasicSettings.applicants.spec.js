import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { PickerStub, pickerStubs, pick } from '@/test-helpers/picker-stubs'
import { STORAGE_APPLY_USERS_KEY } from '@/utils/storage-apply'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】选人组件要替换的第 10 处:
// 基本设置「可申请人员」多选(选项来自权限共享数据源的人员列表)。
// 这里钉的是页面怎么接线(人员请求发出、选项渲染、保存设置时名单写进配置), 控件本身用替身。
// 换成 PersonPicker 之后, 这个文件一行不改, 应该照样全绿。

const state = vi.hoisted(() => ({
  req: { get: vi.fn(), post: vi.fn(), delete: vi.fn() },
  api: {
    getConfigList: vi.fn(), updateConfigs: vi.fn(),
    getRoleList: vi.fn(), getMenuTree: vi.fn(), updateRole: vi.fn(), getPermissionMeta: vi.fn(),
  },
  store: { hasPermission: vi.fn(() => true), loadSystemConfig: vi.fn() },
  message: { success: vi.fn(), warning: vi.fn(), error: vi.fn(), info: vi.fn() },
}))

vi.mock('@/utils/request', () => ({ default: state.req }))
vi.mock('@/api/system', () => state.api)
vi.mock('@/store/user', () => ({ useUserStore: () => state.store }))
vi.mock('vue-router', () => ({ useRouter: () => ({ push: vi.fn() }) }))
vi.mock('element-plus', () => ({ ElMessage: state.message }))

import BasicSettings from './BasicSettings.vue'

// 夹具: /system/users 记录带 username(树/拼树用它), 这里下拉只用 realName。名字都是编的
const USERS = [
  { id: 21, realName: '成员甲', username: 't001', deptId: 2 },
  { id: 22, realName: '成员乙', username: 't002', deptId: 2 },
  { id: 23, realName: '成员丙', username: 't003', deptId: 3 },
]
// 核心门槛两键必须在库里, 否则保存前的兜底校验会拦住保存(页面现状行为)
const CONFIGS = [
  { id: 1, configKey: 'system.name', configValue: '市场资源管理系统', description: '' },
  { id: 2, configKey: 'customer.core.major.wan', configValue: '100', description: '' },
  { id: 3, configKey: 'customer.core.minor.wan', configValue: '50', description: '' },
  { id: 4, configKey: 'file.storage.apply.enabled', configValue: 'true', description: '' },
  { id: 5, configKey: 'file.storage.apply.users', configValue: '[]', description: '' },
  { id: 6, configKey: 'file.storage.max.quota', configValue: String(100 * 1024 * 1024 * 1024), description: '' },
]

const stubs = {
  ...pickerStubs,
  'el-form': { template: '<form><slot /></form>' },
  'el-form-item': { props: ['label'], template: '<div class="form-item"><span class="label">{{ label }}</span><slot /></div>' },
  'el-input': true,
  'el-input-number': true,
  'el-switch': true,
  'el-upload': true,
  'el-button': { template: '<button class="btn-stub"><slot /></button>' },
}

const pickerByPlaceholder = (wrapper, placeholder) =>
  wrapper.findAllComponents(PickerStub).find(w => w.attributes('data-placeholder') === placeholder)

/** 挂载页面并等挂载期的配置/人员加载完成。users 是人员接口(/system/users)的应答函数 */
async function mountSettings(users) {
  state.req.get.mockImplementation(users || ((/** @type {any} */ url) => {
    if (String(url).startsWith('/system/users')) return Promise.resolve({ data: { records: USERS } })
    return Promise.resolve({ data: [] })
  }))
  state.api.getConfigList.mockResolvedValue({ data: CONFIGS.map(c => ({ ...c })) })
  state.api.updateConfigs.mockResolvedValue({})
  const wrapper = mount(BasicSettings, { global: { stubs } })
  await flushPromises()
  return wrapper
}

const saveSettings = async (wrapper) => {
  await wrapper.findAll('.btn-stub').find(b => b.text() === '保存设置')?.trigger('click')
  await flushPromises()
}
const sentUsersValue = () => {
  const payload = state.api.updateConfigs.mock.calls[0][0]
  const row = payload.find(c => c.configKey === STORAGE_APPLY_USERS_KEY)
  return row ? row.configValue : undefined
}

describe('system/BasicSettings.vue 可申请人员的接线', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('人员接口失败: 可申请人员下拉为空、不抛错, 其余设置照常可保存', async () => {
    const wrapper = await mountSettings(() => Promise.reject(new Error('500')))
    expect(state.req.get).toHaveBeenCalled()
    expect(pickerByPlaceholder(wrapper, '选择人员（可多选）')?.findAll('.opt') || []).toHaveLength(0)
    await saveSettings(wrapper)
    expect(state.api.updateConfigs).toHaveBeenCalledTimes(1)
    expect(sentUsersValue()).toBe('[]')
    wrapper.unmount()
  })

  it('可申请人员下拉渲染, 选项来自人员管理接口的一次性全量请求', async () => {
    const wrapper = await mountSettings()
    expect(state.req.get).toHaveBeenCalledWith('/system/users', { params: { current: 1, size: 500 } })
    const picker = pickerByPlaceholder(wrapper, '选择人员（可多选）')
    expect(picker?.attributes('data-multiple')).toBe('')
    expect(picker?.findAll('.opt').map(o => o.text())).toEqual(['成员甲', '成员乙', '成员丙'])
    wrapper.unmount()
  })

  it('选人后点「保存设置」, 名单以 JSON 写进存储扩容人员配置', async () => {
    const wrapper = await mountSettings()
    pick(pickerByPlaceholder(wrapper, '选择人员（可多选）'), [21, 23])
    await flushPromises()
    await saveSettings(wrapper)
    expect(state.api.updateConfigs).toHaveBeenCalledTimes(1)
    expect(sentUsersValue()).toBe('[21,23]')
    expect(state.message.success).toHaveBeenCalledWith('设置已保存')
    wrapper.unmount()
  })
})
