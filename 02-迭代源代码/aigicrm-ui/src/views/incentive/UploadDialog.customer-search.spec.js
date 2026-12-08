import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { defineComponent, h, provide } from 'vue'
import { PickerStub, pickerStubs, pick } from '@/test-helpers/picker-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】激励上传弹窗的「关联客户」远程搜索下拉(el-select remote)。
// 钉的是页面怎么接线(打开弹窗先按空关键词取候选、输入关键词走 remote-method 重新取、选中后客户编号回填), 控件本身用替身。
// 共享状态用真实的 useIncentiveUpload(接口替身, 与 UploadDialog.spec.js 同款挂法)。

const { getCustomerList } = vi.hoisted(() => ({ getCustomerList: vi.fn() }))

vi.mock('@/api/incentive', () => ({
  getCategoryTree: vi.fn(),
  getRecords: vi.fn(),
  addRecord: vi.fn(),
  deleteRecord: vi.fn(),
  updateRecord: vi.fn(),
  removeRecordFile: vi.fn(),
  checkIncentivePermission: vi.fn(),
}))
vi.mock('@/api/customer', () => ({ getCustomerList }))
vi.mock('@/api/system', () => ({ getDictData: vi.fn() }))
vi.mock('@/utils/token', () => ({
  getDownloadToken: vi.fn(() => 't'),
  refreshDownloadToken: vi.fn(() => Promise.resolve('t')),
}))
vi.mock('@/utils/confirm', () => ({ confirmAction: vi.fn() }))
vi.mock('@/utils/request', () => ({ default: { get: vi.fn(), post: vi.fn() } }))
vi.mock('element-plus', async (importOriginal) => ({
  ...await importOriginal(),
  ElMessage: { success: vi.fn(), error: vi.fn(), warning: vi.fn(), info: vi.fn() },
}))

import { useIncentiveUpload, IncentiveUploadKey } from '@/composables/useIncentiveUpload'
import UploadDialog from './UploadDialog.vue'

// 全局注册的图标组件在测试里没人注册, 统一给桩
const ICONS = ['ArrowLeft', 'ArrowRight', 'Close', 'Document', 'Edit', 'InfoFilled', 'Notebook', 'Picture', 'Plus', 'User', 'VideoPlay']
const SLOT = { template: '<div class="el-stub"><slot name="header" /><slot /><slot name="footer" /></div>' }
const stubs = {
  ...pickerStubs,
  'el-dialog': SLOT, 'el-icon': SLOT, 'el-button': SLOT, 'el-input': { props: ['modelValue', 'type', 'rows', 'size', 'placeholder', 'maxlength', 'showWordLimit', 'clearable'], template: '<input />' },
  'el-switch': { props: ['modelValue', 'disabled'], template: '<div class="switch" />' },
  'el-tag': { props: ['size', 'effect', 'type'], template: '<span class="tag"><slot /></span>' },
  ...Object.fromEntries(ICONS.map((name) => [name, { template: '<i />' }])),
}

// 夹具: 客户名是编的; 形状照 /customer/list 应答(records)
const CUSTOMERS = [
  { id: 301, customerName: '测试客户丙', industry: '行业甲' },
  { id: 302, customerName: '测试客户丁' },
]
const CHILD = { id: 4, parentId: 3, categoryCode: 'trial_seal', categoryName: '密封试点', score: 3 }

const findCustomerSelect = (wrapper) => wrapper.findAllComponents(PickerStub)
  .find((w) => w.attributes('data-placeholder') === '搜索客户名称...')

let ctx
const Host = defineComponent({
  setup() {
    ctx = useIncentiveUpload()
    provide(IncentiveUploadKey, ctx)
    return () => h(UploadDialog)
  },
})

/** 打开上传弹窗(trial 子类 → 三槽)并等首屏客户候选返回 */
async function openFor() {
  const wrapper = mount(Host, { global: { stubs } })
  ctx.startUpload(CHILD)
  await flushPromises()
  return wrapper
}

describe('incentive/UploadDialog.vue 关联客户的远程搜索', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
    getCustomerList.mockImplementation((/** @type {any} */ params) => {
      if (params?.scope === 'shared_to_me') return Promise.resolve({ data: { records: [] } })
      const kw = params?.keyword || ''
      const hits = kw ? CUSTOMERS.filter((c) => c.customerName.includes(kw)) : CUSTOMERS
      return Promise.resolve({ data: { records: hits, total: hits.length } })
    })
    vi.stubGlobal('URL', { ...globalThis.URL, createObjectURL: vi.fn(() => 'blob:fake'), revokeObjectURL: vi.fn() })
  })

  it('打开弹窗首屏加载客户候选: 按空关键词取一页候选, 默认未选', async () => {
    const wrapper = await openFor()

    expect(getCustomerList).toHaveBeenCalledWith({ current: 1, size: 200, keyword: '' })
    expect(wrapper.text()).toContain('上传激励文件')
    const select = findCustomerSelect(wrapper)
    expect(select).toBeTruthy()
    expect(select.attributes('data-value')).toBe('null')
    const optTexts = select.findAll('.opt').map((o) => o.text())
    expect(optTexts).toEqual(['测试客户丙', '测试客户丁'])
  })

  it('输入关键词触发远程搜索并回填选中的客户: 请求带 keyword, 选项随结果刷新, 选中后显示客户名', async () => {
    const wrapper = await openFor()
    const select = findCustomerSelect(wrapper)

    // 用户在远程搜索框输入关键词: 页面把 searchCustomers 绑在 remote-method 上,
    // 替身没有声明这个 prop, 从替身 $attrs 取出绑定的函数来模拟这次输入
    const remoteMethod = /** @type {any} */ (select.vm.$attrs)['remote-method']
    expect(typeof remoteMethod).toBe('function')
    await remoteMethod('丙')
    await flushPromises()

    expect(getCustomerList).toHaveBeenLastCalledWith({ current: 1, size: 200, keyword: '丙' })
    // 选项随搜索结果刷新: 只剩命中的那一条
    expect(select.findAll('.opt').map((o) => o.text())).toEqual(['测试客户丙'])

    // 选中「测试客户丙」→ 客户编号回填, 弹窗里显示所选客户名
    pick(select, 301)
    await flushPromises()
    expect(select.attributes('data-value')).toBe('301')
    expect(wrapper.text()).toContain('✅ 测试客户丙')
  })
})
