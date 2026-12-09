import { describe, expect, it, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { readFileSync } from 'node:fs'
import { computed, h, inject, provide } from 'vue'

// 【DEC-020 2026-12-06】「统一授权」对话框(biz_file_grant): 私人空间仅上传者本人可访问——
// ① 指向私人空间的 ALLOW 行运行期不生效, 列表如实显示「已失效」(后端 ineffective=true);
// ② 新增授权时私人空间只有 DENY 能选(后端同口径拒绝 ALLOW);
// ③ 选了「DENY + 私人」后又把效果切回 ALLOW: 下拉里的私人项已禁用但值还在, 保存前要拦住。
const state = vi.hoisted(() => {
  /** @type {Record<string, any>[]} */
  const rows = []
  return { rows }
})
const rows = state.rows

vi.mock('@/utils/request', () => ({
  default: {
    get: vi.fn(async () => ({ data: rows.map(r => ({ ...r })) })),
    post: vi.fn(async () => ({})),
    delete: vi.fn(async () => ({}))
  }
}))
vi.mock('@/api/file', () => ({ getAclRoles: vi.fn(async () => ({ data: [] })) }))
vi.mock('@/api/system', () => ({ getUserList: vi.fn(async () => ({ data: { records: [] } })) }))
vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), error: vi.fn(), warning: vi.fn() },
  ElMessageBox: { confirm: vi.fn(() => Promise.reject(new Error('cancel'))) }
}))

import FileGrantDialog from './FileGrantDialog.vue'
import request from '@/utils/request'
import { ElMessage } from 'element-plus'
/** @type {import('vitest').Mock} */
const postMock = /** @type {any} */ (request.post)
/** @type {import('vitest').Mock} */
const warningMock = /** @type {any} */ (ElMessage.warning)

const pass = { template: '<div><slot /></div>' }
// 表格桩: 列插槽要拿到每行的 { row }——表格提供行集, 每一列自己逐行渲染单元格
const tableStub = {
  props: { data: { type: Array, default: () => [] } },
  setup(/** @type {any} */ props, /** @type {any} */ ctx) {
    const tableRows = computed(() => props.data || [])
    provide('tableRows', tableRows)
    return () => h('div', { class: 'table' }, ctx.slots.default?.())
  }
}
const columnStub = {
  setup(/** @type {any} */ _props, /** @type {any} */ ctx) {
    const tableRows = inject('tableRows', computed(() => []))
    return () => h('span', { class: 'col' },
      tableRows.value.map(row => h('span', { class: 'cell' }, ctx.slots.default?.({ row }))))
  }
}
const stubs = {
  'el-alert': { props: ['title'], template: '<div class="alert">{{ title }}</div>' },
  'el-button': { template: '<button><slot /></button>' },
  'el-table': tableStub,
  'el-table-column': columnStub,
  'el-tag': { props: ['type'], template: '<span class="tag" :data-type="type"><slot /></span>' },
  'el-dialog': { template: '<div class="dialog"><slot /><slot name="footer" /></div>' },
  'el-form': pass,
  'el-form-item': { props: ['label'], template: '<div class="form-item">{{ label }}<slot /></div>' },
  'el-radio-group': pass,
  'el-radio': { props: ['value'], template: '<label class="radio" :data-value="value"><slot /></label>' },
  'el-select': pass,
  'el-option': { props: ['value', 'disabled', 'label'], template: '<option class="option" :value="value" :data-disabled="String(!!disabled)">{{ label }}</option>' },
  'el-input': { template: '<input />' },
  'el-switch': true,
  'el-date-picker': true,
  // 【P4】主体 = 人员时是统一选人组件: 这份用例不测它, 换成空壳
  PersonPicker: { template: '<div />' }
}

beforeEach(() => {
  vi.clearAllMocks()
  rows.length = 0
})

async function mountDialog() {
  const wrapper = mount(FileGrantDialog, { props: { canEdit: true }, global: { stubs } })
  const vm = /** @type {any} */ (wrapper.vm)
  vm.open()
  await flushPromises()
  await flushPromises()
  return { wrapper, vm }
}

describe('统一授权对话框的私人空间口径（DEC-020）', () => {
  it('指向私人空间的 ALLOW 行显示「已失效」, 公共 ALLOW 与私人 DENY 照常显示效果', async () => {
    rows.push(
      { id: 1, subjectType: 'USER', subjectId: 2, objectType: 'SPACE', spaceType: 'private', action: 'view', effect: 'ALLOW', ineffective: true },
      { id: 2, subjectType: 'USER', subjectId: 2, objectType: 'SPACE', spaceType: 'public', action: 'view', effect: 'ALLOW', ineffective: false },
      { id: 3, subjectType: 'USER', subjectId: 2, objectType: 'SPACE', spaceType: 'private', action: 'view', effect: 'DENY', ineffective: false }
    )
    const { wrapper } = await mountDialog()
    expect(wrapper.findAll('.tag').map(e => e.text())).toEqual(['已失效', 'ALLOW', 'DENY'])
    expect(wrapper.find('.alert').text()).toContain('私人空间仅上传者本人可见')
    wrapper.unmount()
  })

  it('新增授权: 私人空间选项只有 DENY 时可选', async () => {
    const { wrapper, vm } = await mountDialog()
    vm.formVisible = true
    await flushPromises()
    const privateOption = wrapper.findAll('.option').find(e => e.attributes('value') === 'private')
    expect(privateOption).toBeTruthy()
    expect(privateOption?.attributes('data-disabled')).toBe('true')
    vm.form.effect = 'DENY'
    await flushPromises()
    expect(privateOption?.attributes('data-disabled')).toBe('false')
    wrapper.unmount()
  })

  it('「DENY + 私人」后把效果切回 ALLOW: 保存前拦住, 不发请求', async () => {
    const { wrapper, vm } = await mountDialog()
    Object.assign(vm.form, { subjectType: 'USER', subjectId: 2, objectType: 'SPACE', spaceType: 'private', action: 'view', effect: 'ALLOW' })
    await vm.save()
    expect(warningMock).toHaveBeenCalledWith(expect.stringContaining('不支持配置授权'))
    expect(postMock).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('公共空间的 ALLOW 照常提交', async () => {
    const { wrapper, vm } = await mountDialog()
    Object.assign(vm.form, { subjectType: 'USER', subjectId: 2, objectType: 'SPACE', spaceType: 'public', action: 'view', effect: 'ALLOW' })
    await vm.save()
    expect(postMock).toHaveBeenCalledWith('/file/grants', expect.objectContaining({ spaceType: 'public', effect: 'ALLOW' }))
    wrapper.unmount()
  })

  it('源码里私人空间选项挂了 DENY 才可用的条件, 提示语与后端同口径', () => {
    const src = readFileSync('src/views/system/FileGrantDialog.vue', 'utf-8')
    expect(src).toContain(`value="private" :disabled="form.effect !== 'DENY'"`)
    expect(src).toContain('私人空间仅上传者本人可见，不支持配置授权')
  })
})
