import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount } from '@vue/test-utils'

// 【PERM-SCOPE-DELTA-20261206 R3】组织集合选择器: 由角色管理弹窗的组织矩阵抽出, 权限中心「自定义组织集合 · 维护」使用。
// 契约: v-model = 选中组织 ID 数组; 勾选即含下级(后端固定 include_children=1); 不改写入参的组织树节点。

vi.mock('@/api/system', () => ({
  getDeptTree: vi.fn(),
}))

import OrgSetPicker from './OrgSetPicker.vue'
import { getDeptTree } from '@/api/system'
/** @type {import('vitest').Mock} */
const getDeptTreeMock = /** @type {any} */ (getDeptTree)

const TREE = [
  { id: 1, deptName: '总部', children: [
    { id: 2, deptName: '华东大区', children: [{ id: 3, deptName: '上海办事处', children: [] }] },
  ] },
]

const stubs = {
  'el-alert': { template: '<div><slot /></div>' },
  // 复选框桩: 点击 = 切换一次勾选(checked 取反), 透出 data-checked 供断言
  'el-checkbox': {
    props: ['modelValue'],
    emits: ['change'],
    template: '<label class="osp-check" :data-checked="modelValue ? \'1\' : \'0\'" @click="$emit(\'change\', !modelValue)"><slot /></label>',
  },
  'el-empty': { props: ['description'], template: '<div class="empty">{{ description }}</div>' },
}

const flushPromises = () => new Promise((resolve) => setTimeout(resolve, 0))

async function mountPicker(modelValue = []) {
  const wrapper = mount(OrgSetPicker, { props: { modelValue }, global: { stubs } })
  await flushPromises()
  return wrapper
}

describe('OrgSetPicker 组织集合选择器（PERM-SCOPE-DELTA-20261206 R3）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    getDeptTreeMock.mockResolvedValue({ data: TREE })
  })

  it('把组织树拍平成行, 按层级缩进, 已选中的组织回显为勾选', async () => {
    const wrapper = await mountPicker([3])
    const rows = wrapper.findAll('.org-matrix-row')
    expect(rows.map((r) => r.text())).toEqual(['总部', '华东大区', '上海办事处'])
    // 层级缩进写在内层 span 的 padding-left 上(不改组织树节点)
    const pads = rows.map((r) => r.find('span').attributes('style'))
    expect(pads[0]).toContain('padding-left: 0px')
    expect(pads[2]).toContain('padding-left: 32px')
    expect(rows.map((r) => r.find('.osp-check').attributes('data-checked'))).toEqual(['0', '0', '1'])
    // 入参节点没有被塞进 _level 之类的展示字段
    expect(TREE[0]._level).toBeUndefined()
  })

  it('勾选/取消只发出新的 ID 数组(update:modelValue), 自己不改入参数组', async () => {
    const wrapper = await mountPicker([3])
    const rows = wrapper.findAll('.org-matrix-row')
    await rows[0].find('.osp-check').trigger('click')
    await rows[2].find('.osp-check').trigger('click')
    const emitted = wrapper.emitted('update:modelValue') || []
    expect(emitted[0]).toEqual([[3, 1]])
    expect(emitted[1]).toEqual([[]])
  })

  it('组织树加载失败: 显示失败提示而不是空白, 不抛错', async () => {
    getDeptTreeMock.mockRejectedValue(new Error('network'))
    const wrapper = await mountPicker()
    expect(wrapper.find('.empty').text()).toContain('组织树加载失败')
  })
})
