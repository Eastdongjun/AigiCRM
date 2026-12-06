import { describe, it, expect, vi } from 'vitest'
import { mount, config } from '@vue/test-utils'
import { getConfigList, updateConfigs } from '@/api/system'

function flushPromises() {
  return new Promise((resolve) => setTimeout(resolve, 0))
}

vi.mock('@/api/system', () => ({
  getConfigList: vi.fn().mockResolvedValue({ data: [] }),
  updateConfigs: vi.fn(),
}))
vi.mock('@/store/user', () => ({ useUserStore: () => ({ hasPermission: () => true, loadSystemConfig: vi.fn() }) }))
vi.mock('@/composables/usePermissionData', async () => {
  const { ref } = await import('vue')
  return {
    usePermissionData: () => ({ allUsers: ref([]), loadAllUsers: vi.fn() }),
  }
})
vi.mock('vue-router', () => ({ useRouter: () => ({ push: vi.fn() }) }))

import BasicSettings from './BasicSettings.vue'

config.global.stubs = {
  'el-form': { template: '<div><slot /></div>' },
  'el-form-item': { template: '<div><slot /></div>' },
  'el-input': true,
  'el-input-number': true,
  'el-select': true,
  'el-option': true,
  'el-switch': true,
  'el-divider': { template: '<div><slot /></div>' },
  'el-upload': true,
  'el-button': { template: '<button><slot /></button>' },
}

describe('system/BasicSettings.vue 上传令牌（P2-6）', () => {
  it('上传 headers 走共享 getToken 且为渲染期活读, 不裸读/不快照 localStorage', async () => {
    localStorage.setItem('token', 'first-token')
    const wrapper = mount(BasicSettings)
    await flushPromises()
    expect(wrapper.vm.uploadHeaders().Authorization).toBe('Bearer first-token')

    // 令牌在挂载后更新(如另页签重登): 任一次重渲染后 headers 必须读到新值——
    // 裸读 const token = localStorage.getItem('token') 是 setup 时一次性快照, 永远发旧值
    localStorage.setItem('token', 'second-token')
    wrapper.vm.configMap['system.subtitle'] = '改个副标题触发重渲染'
    await flushPromises()
    expect(wrapper.vm.uploadHeaders().Authorization).toBe('Bearer second-token')

    localStorage.removeItem('token')
  })
})

describe('system/BasicSettings.vue 客户默认共享规则下线（PERM-SCOPE-DELTA-20261206）', () => {
  it('库里残留的 customer.auto_share 不进表单模型, 也不随「保存设置」提交', async () => {
    const listMock = /** @type {import('vitest').Mock} */ (getConfigList)
    const updateMock = /** @type {import('vitest').Mock} */ (updateConfigs)
    listMock.mockResolvedValueOnce({
      data: [
        { id: 1, configKey: 'customer.code.rule', configValue: 'region_date_seq', description: '' },
        { id: 4, configKey: 'customer.core.major.wan', configValue: '100', description: '' },
        { id: 5, configKey: 'customer.core.minor.wan', configValue: '50', description: '' },
        { id: 2, configKey: 'customer.auto_share', configValue: '{"superior":true,"admin":true,"roles":[],"users":[]}', description: '' },
        { id: 3, configKey: 'perm.superior.see.subordinate', configValue: 'false', description: '' },
      ],
    })
    updateMock.mockResolvedValueOnce({})
    const wrapper = mount(BasicSettings)
    await flushPromises()
    /** @type {any} */
    const vm = wrapper.vm

    expect(vm.configMap['customer.code.rule']).toBe('region_date_seq')
    expect(vm.configMap['customer.auto_share']).toBeUndefined()
    expect(vm.configMap['perm.superior.see.subordinate']).toBeUndefined()

    await vm.handleSave()
    const keys = updateMock.mock.calls[0][0].map((c) => c.configKey)
    expect(keys).toContain('customer.code.rule')
    expect(keys).not.toContain('customer.auto_share')
    expect(keys).not.toContain('perm.superior.see.subordinate')
  })
})
