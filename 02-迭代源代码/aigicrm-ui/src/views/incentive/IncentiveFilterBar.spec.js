import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { defineComponent, h, provide } from 'vue'
import { PickerStub, pickerStubs, pick } from '@/test-helpers/picker-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】激励页筛选条的部门树(el-tree-select 当下拉处理)。
// 钉的是页面怎么接线(树选项来自 /common/scope/depts、选部门后走 onDeptChange 把人员下拉切到该部门可见用户), 控件本身用替身。
// 共享状态用真实的 useIncentiveUpload(接口替身, 与 UploadDialog.spec.js 同款挂法): 换控件后本文件一行不改。

const { requestGet } = vi.hoisted(() => ({ requestGet: vi.fn() }))

vi.mock('@/api/incentive', () => ({
  getCategoryTree: vi.fn(),
  getRecords: vi.fn(),
  addRecord: vi.fn(),
  deleteRecord: vi.fn(),
  updateRecord: vi.fn(),
  removeRecordFile: vi.fn(),
  checkIncentivePermission: vi.fn(),
}))
vi.mock('@/api/customer', () => ({ getCustomerList: vi.fn() }))
vi.mock('@/api/system', () => ({ getDictData: vi.fn() }))
vi.mock('@/utils/token', () => ({
  getDownloadToken: vi.fn(() => 't'),
  refreshDownloadToken: vi.fn(() => Promise.resolve('t')),
}))
vi.mock('@/utils/confirm', () => ({ confirmAction: vi.fn() }))
vi.mock('@/utils/request', () => ({ default: { get: requestGet, post: vi.fn() } }))
vi.mock('element-plus', async (importOriginal) => ({
  ...await importOriginal(),
  ElMessage: { success: vi.fn(), error: vi.fn(), warning: vi.fn(), info: vi.fn() },
}))

import { useIncentiveUpload, IncentiveUploadKey } from '@/composables/useIncentiveUpload'
import IncentiveFilterBar from './IncentiveFilterBar.vue'

const stubs = {
  ...pickerStubs,
  'el-tree-select': PickerStub,
  'el-input': { props: ['modelValue', 'size', 'placeholder', 'clearable'], template: '<input />' },
  'el-date-picker': { props: ['modelValue'], template: '<div class="datepicker" />' },
  'el-tag': { props: ['closable', 'size', 'effect'], template: '<span class="tag"><slot /></span>' },
  'el-icon': { template: '<i><slot /></i>' },
}

// 夹具: 部门/人名都是编的; 树形状照 /common/scope/depts 应答(deptName + children)
const DEPTS = [{ id: 11, deptName: '部门A', children: [{ id: 12, deptName: '办事处B' }] }]
const ALL_USERS = [{ id: 21, realName: '成员甲' }, { id: 22, realName: '成员乙' }]
const DEPT_USERS = [{ id: 23, realName: '成员丙' }]
const RECORD = { id: 1, fileName: '文件一.pdf', createdAt: '2026-05-01 10:00:00', categoryId: 1 }

const findTree = (wrapper) => wrapper.findAllComponents(PickerStub)
  .find((w) => w.attributes('data-placeholder') === '选择部门（含全部子部门）')

let ctx

/** 与 incentive/index.vue 同款挂法: Host 实例化共享状态并 provide, 筛选条 inject 同一份 */
function mountBar() {
  const Host = defineComponent({
    setup() {
      ctx = useIncentiveUpload()
      provide(IncentiveUploadKey, ctx)
      return () => h(IncentiveFilterBar)
    },
  })
  const wrapper = mount(Host, { global: { stubs } })
  // 页面挂载时的编排动作(本该由 incentive/index.vue 的 onMounted 触发): 部门树/人员/记录
  ctx.loadDeptTree()
  ctx.loadUsers()
  ctx.records.value = [RECORD]
  return wrapper
}

describe('incentive/IncentiveFilterBar.vue 部门树筛选的接线', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
    requestGet.mockImplementation((/** @type {string} */ url) => {
      if (url === '/common/scope/depts') return Promise.resolve({ data: DEPTS })
      if (url === '/incentive/users') return Promise.resolve({ data: ALL_USERS })
      if (url === '/common/scope/users') return Promise.resolve({ data: DEPT_USERS })
      return Promise.resolve({ data: [] })
    })
  })

  it('筛选条渲染: 部门树来自范围接口, 人员选项来自全量人员接口, 文件计数来自过滤结果', async () => {
    const wrapper = mountBar()
    await flushPromises()

    expect(requestGet).toHaveBeenCalledWith('/common/scope/depts')
    expect(requestGet).toHaveBeenCalledWith('/incentive/users')
    const tree = findTree(wrapper)
    expect(tree).toBeTruthy()
    expect(tree.attributes('data-placeholder')).toBe('选择部门（含全部子部门）')
    expect(tree.attributes('data-value')).toBe('null')
    const optTexts = wrapper.findAll('.opt').map((o) => o.text())
    expect(optTexts).toContain('成员甲')
    expect(optTexts).toContain('成员乙')
    expect(wrapper.text()).toContain('1 个文件')
  })

  it('选部门后触发部门变更: 人员下拉切换为该部门可见用户, 清空部门恢复全量; 取人接口失败不抛错', async () => {
    const wrapper = mountBar()
    await flushPromises()
    const tree = findTree(wrapper)

    // 用户选了「部门A」: v-model 回填 + change 触发 onDeptChange(与真实树控件的顺序一致)
    pick(tree, 11)
    tree.vm.$emit('change', 11)
    await flushPromises()
    expect(tree.attributes('data-value')).toBe('11')
    expect(requestGet).toHaveBeenCalledWith('/common/scope/users', { params: { deptId: 11 } })
    const afterPick = wrapper.findAll('.opt').map((o) => o.text())
    expect(afterPick).toContain('成员丙')
    expect(afterPick).not.toContain('成员甲')

    // 清空部门 → 恢复全量数据源
    pick(tree, null)
    tree.vm.$emit('change', null)
    await flushPromises()
    expect(wrapper.findAll('.opt').map((o) => o.text())).toContain('成员甲')

    // 反向: 该部门取人接口失败 → 不抛错, 人员下拉保持原数据源
    requestGet.mockRejectedValueOnce(new Error('500'))
    pick(tree, 11)
    tree.vm.$emit('change', 11)
    await flushPromises()
    expect(wrapper.findAll('.opt').map((o) => o.text())).toContain('成员甲')
  })
})
