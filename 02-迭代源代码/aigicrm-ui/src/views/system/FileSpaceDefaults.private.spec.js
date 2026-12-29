import { describe, expect, it, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { readFileSync } from 'node:fs'
import { createPinia, setActivePinia } from 'pinia'
import { computed, h, inject, provide } from 'vue'

// 【DEC-020 2026-12-06】私人空间只属于本人(用户裁决 2026-11-27): 文件权限面板不再提供私人空间的授权配置;
// 发布前已有的私人空间授权行运行期不生效(后端 ineffective=true), 面板如实显示「已失效」、只留删除入口。
// 这里挂载真实面板(接口全部打桩), 钉渲染结果与删除链; 判定/拒绝口径的后端用例见 FolderPrivateScopeTest。
const state = vi.hoisted(() => {
  /** @type {Record<string, any>[]} */
  const rows = []
  return { rows }
})
const rows = state.rows

vi.mock('@/api/file', () => ({
  getFolderTypeDefaults: vi.fn(async () => ({ data: rows.map(r => ({ ...r })) })),
  saveFolderTypeDefault: vi.fn(async () => ({})),
  removeFolderTypeDefault: vi.fn(async () => ({})),
  renewFolderTypeDefault: vi.fn(async () => ({})),
  getAclRoles: vi.fn(async () => ({ data: [] })),
  getFolderTree: vi.fn(async () => ({ data: [] }))
}))
vi.mock('@/api/system', () => ({
  getUserList: vi.fn(async () => ({ data: { records: [] } })),
  getRole: vi.fn(), getMenuTree: vi.fn(async () => ({ data: [] })),
  getPermCenterSubject: vi.fn(), savePermCenterGrant: vi.fn()
}))
vi.mock('@/utils/request', () => ({ default: { get: vi.fn(async () => ({ data: [] })) } }))
vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), error: vi.fn(), warning: vi.fn() },
  ElMessageBox: { confirm: vi.fn(() => Promise.reject(new Error('cancel'))) }
}))
// 「统一授权」对话框自身另有源码契约(FileGrantDialog.private.spec.js), 这里只验入口不炸
vi.mock('./FileGrantDialog.vue', () => ({ default: { template: '<div class="file-grant-dialog-stub" />' } }))

import FileSpaceDefaults from './FileSpaceDefaults.vue'
import { removeFolderTypeDefault, getFolderTree } from '@/api/file'
import { ElMessage, ElMessageBox } from 'element-plus'
/** @type {import('vitest').Mock} */
const removeFolderTypeDefaultMock = /** @type {any} */ (removeFolderTypeDefault)
/** @type {import('vitest').Mock} */
const getFolderTreeMock = /** @type {any} */ (getFolderTree)
/** @type {import('vitest').Mock} */
const confirmMock = /** @type {any} */ (ElMessageBox.confirm)

const pass = { template: '<div><slot /></div>' }
// 表格桩: 列插槽要拿到每行的 { row }——表格提供行集, 每一列自己逐行渲染单元格
const tableStub = {
  props: { data: { type: Array, default: () => [] } },
  setup(/** @type {any} */ props, /** @type {any} */ ctx) {
    const rows = computed(() => props.data || [])
    provide('tableRows', rows)
    return () => h('div', { class: 'table' }, ctx.slots.default?.())
  }
}
const columnStub = {
  setup(/** @type {any} */ _props, /** @type {any} */ ctx) {
    const rows = inject('tableRows', computed(() => []))
    return () => h('span', { class: 'col' },
      rows.value.map(row => h('span', { class: 'cell' }, ctx.slots.default?.({ row }))))
  }
}
const stubs = {
  'el-table': tableStub,
  'el-table-column': columnStub,
  'el-tag': { props: ['closable'], emits: ['close'], template: `<span class="tag"><slot /></span>` },
  'el-button': { template: '<button><slot /></button>' },
  'el-checkbox-group': pass,
  'el-checkbox': pass,
  'el-select': pass,
  'el-option': true,
  'el-radio-group': pass,
  'el-radio-button': { props: ['value'], template: '<div class="radio-button" :data-value="value"><slot /></div>' },
  'el-dialog': { template: '<div class="dialog"><slot /><slot name="footer" /></div>' },
  // 【P4】「按人员」是统一选人组件: 这份用例不测它, 换成空壳
  PersonPicker: { template: '<div />' },
  'el-scrollbar': pass,
  'el-collapse': pass,
  'el-collapse-item': pass,
  'el-date-picker': true
}

const publicRow = {
  id: 6, folderType: 'public', objectType: 'FILE', folderId: 100, folderName: '公告',
  subjectType: 'USER', subjectId: 9, subjectName: '李四', perms: ['view', 'download'], expired: false
}
const retiredPrivateRow = {
  id: 5, folderType: 'private', objectType: 'FILE', folderId: null,
  subjectType: 'USER', subjectId: 9, subjectName: '张三', perms: ['view', 'download'], expired: false, ineffective: true
}

async function mountPanel() {
  const wrapper = mount(FileSpaceDefaults, { global: { stubs } })
  await flushPromises()
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
  rows.length = 0
  setActivePinia(createPinia())
})

describe('文件权限面板的私人空间口径（DEC-020）', () => {
  it('没有失效行时: 只有公共空间与四项激励两个分区, 不出现私人空间块', async () => {
    rows.push(publicRow)
    const wrapper = await mountPanel()
    const titles = wrapper.findAll('.fsd-sec-title').map(e => e.text())
    expect(titles).toEqual(['📁 公共空间', '⭐ 四项激励'])
    expect(wrapper.find('[data-testid="fsd-retired-private"]').exists()).toBe(false)
    wrapper.unmount()
  })

  it('向导不再提供「整个私人空间」, 定向夹只加载公共夹', async () => {
    rows.push(publicRow)
    const wrapper = await mountPanel()
    const radioValues = wrapper.findAll('.radio-button').map(e => e.attributes('data-value'))
    // 对象一组只剩 文件夹/公共空间/四项激励; 后面是「给谁」「有效期」两组, 全部选项里都没有 private
    expect(radioValues.slice(0, 3)).toEqual(['folder', 'public', 'incentive'])
    expect(radioValues).not.toContain('private')
    expect(getFolderTreeMock).toHaveBeenCalledTimes(1)
    expect(getFolderTreeMock).toHaveBeenCalledWith('public')
    wrapper.unmount()
  })

  it('历史私人空间行显示为已失效, 不混进公共空间分区', async () => {
    rows.push(publicRow, retiredPrivateRow)
    const wrapper = await mountPanel()
    const retired = wrapper.find('[data-testid="fsd-retired-private"]')
    expect(retired.exists()).toBe(true)
    expect(retired.text()).toContain('⛔已失效·张三·查看者')
    expect(retired.text()).toContain('不提供授权')
    const sections = wrapper.findAll('.fsd-sec')
    expect(sections).toHaveLength(3)
    expect(sections[0].text()).toContain('公共空间')
    expect(sections[0].text()).toContain('李四')
    expect(sections[0].text()).not.toContain('张三')
    expect(sections[2].attributes('data-testid')).toBe('fsd-retired-private')
    wrapper.unmount()
  })

  it('删除失效行: 确认文案说明「只是清掉配置」, 成功提示不写「立即生效」', async () => {
    rows.push(retiredPrivateRow)
    const wrapper = await mountPanel()
    const vm = /** @type {any} */ (wrapper.vm)
    confirmMock.mockResolvedValueOnce('confirm')
    await vm.removeRow(5, true)
    await flushPromises()
    expect(confirmMock).toHaveBeenCalledWith(expect.stringContaining('已经失效'), '删除授权', expect.anything())
    expect(removeFolderTypeDefaultMock).toHaveBeenCalledWith(5)
    expect(ElMessage.success).toHaveBeenCalledWith('已删除')
    wrapper.unmount()
  })

  it('源码里没有私人空间授权选项、也不加载私人夹(后端同样拒绝保存)', () => {
    const src = readFileSync('src/views/system/FileSpaceDefaults.vue', 'utf-8')
    expect(src).not.toMatch(/<(el-radio-button|el-radio|el-option)\b[^>]*value="private"/)
    expect(src).not.toContain("getFolderTree('private')")
    const typesBlock = /const TYPES = \[(.*?)\n\]/s.exec(src)?.[1] || ''
    expect(typesBlock).not.toContain("value: 'private'")
    expect(typesBlock).toContain("value: 'public'")
    expect(typesBlock).toContain("value: 'incentive'")
  })
})
