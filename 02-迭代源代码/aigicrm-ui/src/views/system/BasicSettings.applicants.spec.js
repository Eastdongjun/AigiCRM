import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { pickerStubs, pick } from '@/test-helpers/picker-stubs'
import { STORAGE_APPLY_USERS_KEY } from '@/utils/storage-apply'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】选人组件要替换的第 10 处:
// 基本设置「可申请人员」多选。
// 【P4 已替换】换成 PersonPicker(多选、含本人; 只读账号禁用): 候选、搜索在组件和统一选人接口里,
// 页面不再为此去调人员管理列表(旧写法要人员查看权限才拿得到人, 没有的账号这里永远是空的)。
// 这里钉的是页面怎么接线(用的是组件、传了什么、保存设置时名单写进配置), 控件本身用替身。
// 「人员请求发出、选项渲染」两条按单子第四节的例外, 改成了「组件的参数」; 「人员接口失败」那条随页面自己取人下线。

const state = vi.hoisted(() => ({
  req: { get: vi.fn(), post: vi.fn(), delete: vi.fn() },
  api: {
    getConfigList: vi.fn(), updateConfigs: vi.fn(),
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
import PersonPicker from '@/components/PersonPicker.vue'

// 夹具: 配置行的值都是编的。核心门槛两键必须在库里, 否则保存前的兜底校验会拦住保存(页面现状行为)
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

/** 「可申请人员」那个选人组件; 没有就当场报错, 用例算红 */
function applicants(wrapper) {
  const found = wrapper.findAllComponents(PersonPicker).find(w => w.props('placeholder') === '选择人员（可多选）')
  if (!found) throw new Error('页面上没有「可申请人员」的选人组件')
  return found
}

/** 挂载页面并等挂载期的配置加载完成。savedUsers 是库里已存的名单(JSON 数组字面量) */
async function mountSettings(savedUsers = '[]') {
  state.req.get.mockResolvedValue({ data: [] })
  state.api.getConfigList.mockResolvedValue({ data: CONFIGS.map(c => (c.configKey === STORAGE_APPLY_USERS_KEY ? { ...c, configValue: savedUsers } : { ...c })) })
  state.api.updateConfigs.mockResolvedValue({})
  const wrapper = mount(BasicSettings, { global: { stubs } })
  await flushPromises()
  return wrapper
}

const saveSettings = async (wrapper) => {
  await wrapper.findAll('.btn-stub').find(b => b.text() === '保存设置')?.trigger('click')
  await flushPromises()
}
const savedUsersValue = () => {
  const payload = state.api.updateConfigs.mock.calls[0][0]
  const row = payload.find(c => c.configKey === STORAGE_APPLY_USERS_KEY)
  return row ? row.configValue : undefined
}

describe('system/BasicSettings.vue 可申请人员的接线', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    state.store.hasPermission.mockReturnValue(true)
  })

  it('可申请人员是多选的 PersonPicker(含本人), 没选过人时是空的; 页面不再为它调人员管理接口', async () => {
    const wrapper = await mountSettings()
    expect(applicants(wrapper).props('multiple')).toBe(true)
    expect(applicants(wrapper).props('includeSelf')).toBe(true)
    expect(applicants(wrapper).props('modelValue')).toEqual([])
    expect(state.req.get).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('库里已有名单: 回显成已选; 再选人后点「保存设置」, 名单以 JSON 写进存储扩容人员配置', async () => {
    const wrapper = await mountSettings('[22]')
    expect(applicants(wrapper).props('modelValue')).toEqual([22])
    pick(applicants(wrapper), [22, 21])
    await flushPromises()
    await saveSettings(wrapper)
    expect(state.api.updateConfigs).toHaveBeenCalledTimes(1)
    expect(savedUsersValue()).toBe('[22,21]')
    expect(state.message.success).toHaveBeenCalledWith('设置已保存')
    wrapper.unmount()
  })

  it('没选人也能保存其余设置: 名单写成空数组', async () => {
    const wrapper = await mountSettings()
    await saveSettings(wrapper)
    expect(state.api.updateConfigs).toHaveBeenCalledTimes(1)
    expect(savedUsersValue()).toBe('[]')
    wrapper.unmount()
  })

  it('只读账号(没有系统设置编辑权限): 可申请人员禁用', async () => {
    state.store.hasPermission.mockReturnValue(false)
    const wrapper = await mountSettings()
    expect(applicants(wrapper).props('disabled')).toBe(true)
    wrapper.unmount()
  })
})
