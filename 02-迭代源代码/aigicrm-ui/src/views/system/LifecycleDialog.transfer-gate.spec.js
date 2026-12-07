import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, config, flushPromises } from '@vue/test-utils'

// 【2026-12-01 硬编码清点 A3 防复发钉】转交门禁收口进 canTransfer():
// 模板裸写 userStore.isAdmin 缺调用括号曾致门禁恒真(全部用户可见转交按钮)。
// 本钉锁三件事: admin+pending 可转交 / 非 admin 不可 / 非 pending 不可。

function makeStore(isAdminValue) {
  // 真实 userStore.isAdmin 是方法(见 store/user.js)——mock 必须给函数, 布尔会复现"缺括号恒真"
  return { hasPermission: () => true, isAdmin: () => isAdminValue }
}

const store = { value: makeStore(true) }
// 人员下拉的选项(useUserList.userOptions = /customer/users/simple 的原始记录)。那个接口只给 id 与 realName,
// 不给账号——用例里按这个真实形状造数据, 不要凭想象多给一个 username 字段(12-08 就是这样漏掉了「姓名（undefined）」)。
const options = /** @type {any} */ ({ value: [] })
// 请求桩: 各用例按接口地址给应答
const { get } = vi.hoisted(() => ({ get: vi.fn() }))

vi.mock('@/composables/useUserList', () => ({
  injectUserList: () => ({ userStore: store.value, userOptions: options.value, deptTree: [] }),
}))
vi.mock('@/utils/request', () => ({ default: { get: /** @type {any} */ (get), post: vi.fn() } }))
vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), warning: vi.fn(), error: vi.fn() },
  ElMessageBox: { confirm: vi.fn() },
}))

import LifecycleDialog from './LifecycleDialog.vue'

config.global.stubs = {
  'el-dialog': { template: '<div class="dialog"><slot /></div>' },
  'el-tabs': { template: '<div><slot /></div>' },
  'el-tab-pane': { template: '<div><slot /></div>' },
  'el-table': { template: '<div class="table"><slot /></div>' },
  'el-table-column': { template: '<div />' },
  'el-button': { template: '<button><slot /></button>' },
  'el-form': { template: '<form><slot /></form>' },
  'el-form-item': { template: '<div><slot /></div>' },
  'el-select': { template: '<div class="select"><slot /></div>' },
  'el-option': { props: ['label', 'value'], template: '<div class="opt">{{ label }}</div>' },
  'el-input': true,
  'el-switch': true,
  'el-checkbox': true,
}

const mountDialog = () => {
  const wrapper = mount(LifecycleDialog)
  return wrapper
}

describe('system/LifecycleDialog.vue 转交门禁(canTransfer)', () => {
  it('admin + pending 行: 门禁为真', () => {
    store.value = makeStore(true)
    const wrapper = mountDialog()
    expect(/** @type {any} */ (wrapper.vm).canTransfer({ status: 'pending' })).toBe(true)
  })

  it('非 admin + pending 行: 门禁为假(修复前 isAdmin 缺括号恒为真)', () => {
    store.value = makeStore(false)
    const wrapper = mountDialog()
    expect(/** @type {any} */ (wrapper.vm).canTransfer({ status: 'pending' })).toBe(false)
  })

  it('admin 但非 pending 行: 门禁为假', () => {
    store.value = makeStore(true)
    const wrapper = mountDialog()
    expect(/** @type {any} */ (wrapper.vm).canTransfer({ status: 'approved' })).toBe(false)
  })
})

// 【FILTER-OPTIONS-DELTA-20261207】转交弹窗的"新审批人"下拉此前读 u.value / u.label —— 每个选项都是空白行。
// 修后与同文件另外三个人员下拉走同一个选项文字函数, 值是用户编号。
describe('system/LifecycleDialog.vue 人员下拉的选项', () => {
  it('选项自己带账号时显示「姓名（账号）」, 没有空白行', () => {
    store.value = makeStore(true)
    options.value = [{ id: 7, realName: '张三', username: 't007' }, { id: 8, realName: '李四', username: 't008' }]
    const wrapper = mountDialog()
    const texts = wrapper.findAll('.opt').map(w => w.text())
    // 离职人 / 继任人 / 组织调动人员 / 新审批人 四个下拉各一份(申请记录页的状态筛选另有 4 个固定选项)
    expect(texts.filter(t => t === '张三（t007）')).toHaveLength(4)
    expect(texts.filter(t => t === '李四（t008）')).toHaveLength(4)
    expect(texts.filter(t => t === '')).toHaveLength(0)
  })
})

// 【FILTER-OPTIONS-DELTA-20261207 补 2026-12-08】测试服真实页面上四个下拉都显示「姓名（undefined）」:
// /customer/users/simple 只返回 id 与 realName, 模板却直接拼 u.username。账号改从人员管理列表接口取。
describe('system/LifecycleDialog.vue 人员下拉的账号(选项来自只含 id 与 realName 的简单人员接口)', () => {
  beforeEach(() => {
    get.mockReset()
    store.value = makeStore(true)
  })

  it('账号从人员管理列表接口补上: 四个下拉都显示「姓名（账号）」', async () => {
    options.value = [{ id: 7, realName: '张三' }, { id: 8, realName: '李四' }]
    get.mockImplementation((/** @type {any} */ url) => Promise.resolve(String(url).startsWith('/system/users')
      ? { data: { records: [{ id: 7, username: 't007' }, { id: 8, username: 't008' }] } }
      : { data: [] }))
    const wrapper = mountDialog()
    await /** @type {any} */ (wrapper.vm).open()
    await flushPromises()
    const texts = wrapper.findAll('.opt').map(w => w.text())
    expect(texts.filter(t => t === '张三（t007）')).toHaveLength(4)
    expect(texts.filter(t => t === '李四（t008）')).toHaveLength(4)
    expect(texts.filter(t => /undefined/.test(t))).toHaveLength(0)
  })

  it('人员管理列表取不到(接口失败): 只显示姓名, 不出现 undefined, 也不是空白行', async () => {
    options.value = [{ id: 7, realName: '张三' }, { id: 8, realName: '李四' }]
    get.mockImplementation(() => Promise.reject(new Error('403')))
    const wrapper = mountDialog()
    await /** @type {any} */ (wrapper.vm).open()
    await flushPromises()
    const texts = wrapper.findAll('.opt').map(w => w.text())
    expect(texts.filter(t => t === '张三')).toHaveLength(4)
    expect(texts.filter(t => t === '李四')).toHaveLength(4)
    expect(texts.filter(t => /undefined/.test(t))).toHaveLength(0)
    expect(texts.filter(t => t === '')).toHaveLength(0)
  })

  it('人员管理列表里没有的人(不在可见范围)只显示姓名; 姓名为空时退到账号或编号, 不留空白行', async () => {
    options.value = [{ id: 7, realName: '张三' }, { id: 9, realName: '王五' }, { id: 11, realName: '' }, { id: 12, realName: '' }]
    get.mockImplementation((/** @type {any} */ url) => Promise.resolve(String(url).startsWith('/system/users')
      ? { data: { records: [{ id: 7, username: 't007' }, { id: 11, username: 't011' }] } }
      : { data: [] }))
    const wrapper = mountDialog()
    await /** @type {any} */ (wrapper.vm).open()
    await flushPromises()
    const texts = wrapper.findAll('.opt').map(w => w.text())
    expect(texts.filter(t => t === '张三（t007）')).toHaveLength(4)
    expect(texts.filter(t => t === '王五')).toHaveLength(4)
    expect(texts.filter(t => t === 't011')).toHaveLength(4)
    expect(texts.filter(t => t === '12')).toHaveLength(4)
    expect(texts.filter(t => /undefined/.test(t))).toHaveLength(0)
    expect(texts.filter(t => t === '')).toHaveLength(0)
  })
})
