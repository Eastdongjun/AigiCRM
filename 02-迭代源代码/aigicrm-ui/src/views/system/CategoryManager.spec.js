import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { pick } from '@/test-helpers/picker-stubs'
import { pageStubs, passThrough, emptyStub, findButton as btn, findPicker as pickerByPlaceholder, grantPermissions } from '@/test-helpers/element-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】激励类别管理(CategoryManager.vue)的树接线:
// 类目树来自 getCategoryTree(顶级分组+子项表格); 编辑弹窗里「上级类别」el-tree-select 只列顶级类目,
// 选择后回填 parentId 并随保存提交。这里钉页面接线, 控件用共用的替身(test-helpers/)。
// 注: 盘点清单写的是"组织树筛选后列表联动", 实际组件里没有组织筛选, 唯一的树选是「上级类别」, 以代码为准。

const state = vi.hoisted(() => ({
  api: {
    getCategoryTree: vi.fn(),
    createCategory: vi.fn(),
    updateCategory: vi.fn(),
    deleteCategory: vi.fn(),
  },
  message: { success: vi.fn(), warning: vi.fn(), error: vi.fn() },
}))

vi.mock('@/api/incentive', () => state.api)
vi.mock('element-plus', () => ({
  ElMessage: state.message,
  ElMessageBox: { confirm: vi.fn(() => Promise.resolve('confirm')) },
}))

import CategoryManager from './CategoryManager.vue'

const stubs = pageStubs({ 'el-form': passThrough, 'el-icon': passThrough, 'el-empty': emptyStub })

// 夹具: 类目名/编码都是编的
const TREE = [{
  id: 1, categoryName: '类目甲', categoryCode: 'cat_a', status: 1,
  children: [{ id: 11, categoryName: '子类甲', categoryCode: 'sub_a', score: 3, sortOrder: 1, status: 1 }],
}]

/** @param {any} [tree] 类目树；传 Error 时模拟接口失败 @param {string[]} [codes] 页面拿到的权限码 */
async function mountPage(tree = TREE, codes = ['incentive:view', 'incentive:category:manage']) {
  grantPermissions(...codes)
  if (tree instanceof Error) state.api.getCategoryTree.mockRejectedValue(tree)
  else state.api.getCategoryTree.mockResolvedValue({ data: tree })
  state.api.createCategory.mockResolvedValue({ data: true })
  const wrapper = mount(CategoryManager, { global: { stubs } })
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
})

describe('system/CategoryManager.vue 的类目树接线', () => {
  it('类目树渲染: 顶级分组与子项表格都来自 getCategoryTree', async () => {
    const wrapper = await mountPage()
    expect(state.api.getCategoryTree).toHaveBeenCalledTimes(1)
    expect(wrapper.text()).toContain('类目甲')
    expect(wrapper.text()).toContain('cat_a')
    expect(wrapper.text()).toContain('1 个子项')
    expect(wrapper.text()).toContain('子类甲')
    expect(wrapper.text()).toContain('sub_a')
    expect(wrapper.text()).toContain('3 分')
  })

  it('新增类别: 「上级类别」树选只列顶级类目, 选择后回填 parentId 并随保存提交', async () => {
    const wrapper = await mountPage()
    await btn(wrapper, '新增类别').trigger('click')
    await flushPromises()
    expect(wrapper.find('.dialog[title="新增类别"]').exists()).toBe(true)
    const parentTree = pickerByPlaceholder(wrapper, '无（作为顶级类别）')
    expect(parentTree).toBeTruthy()
    // 上级选项只列顶级(三级小类不在管理页呈现, 由页面 computed 派生)
    expect(/** @type {any} */ (parentTree.vm).$attrs.data).toEqual([{ id: 1, categoryName: '类目甲' }])
    pick(parentTree, 1)
    await flushPromises()
    expect(parentTree.attributes('data-value')).toBe('1')
    await wrapper.find('[data-placeholder="如：外出参观、涂层类"]').setValue('类目乙')
    await btn(wrapper, '保存').trigger('click')
    await flushPromises()
    expect(state.api.createCategory).toHaveBeenCalledTimes(1)
    expect(state.api.createCategory).toHaveBeenCalledWith(expect.objectContaining({ parentId: 1, categoryName: '类目乙' }))
    expect(state.message.success).toHaveBeenCalledWith('保存成功')
  })

  it('类目接口失败: 显示无权限/失败说明条, 不抛错', async () => {
    const wrapper = await mountPage(new Error('403'))
    expect(wrapper.find('.cat-error').exists()).toBe(true)
    expect(wrapper.text()).toContain('无权限查看激励类别')
    expect(wrapper.text()).not.toContain('类目甲')
  })
})

// 【INCENTIVE-SECOND-GATE-DELTA-20261216】新增 / 编辑 / 子项 / 删除认「激励类别管理」(原来认「激励编辑」, 销售员人人都有)
describe('system/CategoryManager.vue 的按钮按「激励类别管理」显隐', () => {
  it('有「激励类别管理」: 新增类别、顶级的编辑/子项/删除、子项的编辑/删除都在', async () => {
    const wrapper = await mountPage()
    expect(btn(wrapper, '新增类别')).toBeTruthy()
    for (const label of ['编辑', '子项', '删除']) {
      // 顶级一行 + 子项表格一行(子项没有「子项」按钮)
      const count = label === '子项' ? 1 : 2
      expect(wrapper.findAll('.btn-stub').filter(b => b.text() === label)).toHaveLength(count)
    }
  })

  it('只有「激励查看」: 类目树照常显示, 一个操作按钮都没有', async () => {
    const wrapper = await mountPage(TREE, ['incentive:view'])
    expect(wrapper.text()).toContain('类目甲')
    expect(wrapper.text()).toContain('子类甲')
    expect(wrapper.findAll('.btn-stub').filter(b => ['新增类别', '编辑', '子项', '删除'].includes(b.text()))).toHaveLength(0)
  })

  it('只持有已退役的「激励编辑」: 不算数, 类目树照常显示但没有操作按钮', async () => {
    const wrapper = await mountPage(TREE, ['incentive:view', 'incentive:edit'])
    expect(wrapper.text()).toContain('类目甲')
    expect(btn(wrapper, '新增类别')).toBeUndefined()
    expect(wrapper.findAll('.btn-stub').filter(b => b.text() === '删除')).toHaveLength(0)
  })
})
