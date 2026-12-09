import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { ref } from 'vue'
import { PickerStub, pickerStubs, pick } from '@/test-helpers/picker-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】选人组件要替换的第 1 处: 文件管理的「分享文件」。
// 【P4 已替换】候选人、搜索在 PersonPicker 和统一选人接口里。这里钉的是页面怎么接线(用的是组件、传了什么参数、
// 选了谁、确认时调什么), 控件本身用替身(见 test-helpers/picker-stubs.js)。
// 「候选人从哪来」那两条按单子第四节的例外, 改成了「用的是组件、页面不再自己取候选人」; 其余断言没动。

const state = vi.hoisted(() => ({
  page: /** @type {any} */ (null),
  api: { getSimpleUserList: vi.fn(), shareFile: vi.fn() },
  message: { success: vi.fn() },
}))

vi.mock('@/composables/useFilePage', () => ({ injectFilePage: () => state.page }))
// 页面已经不引这个接口了; 留着替身是为了断言「不再调它」
vi.mock('@/api/customer', () => ({ getSimpleUserList: state.api.getSimpleUserList }))
vi.mock('@/api/file', () => ({ shareFile: state.api.shareFile }))
vi.mock('element-plus', () => ({ ElMessage: state.message }))

import ShareDialog from './ShareDialog.vue'
import PersonPicker from '@/components/PersonPicker.vue'

const stubs = {
  ...pickerStubs,
  'el-dialog': { template: '<div class="dialog"><slot name="header" /><slot /><slot name="footer" /></div>' },
  'el-button': { template: '<button class="btn-stub"><slot /></button>' },
}

const FILE = { id: 501, fileName: '报价单.pdf' }

/** 挂载弹窗并打开它 */
async function openDialog() {
  const visible = ref(false)
  state.page = { shareDialogVisible: visible, shareFileTarget: ref(FILE), loadTabCounts: vi.fn() }
  const wrapper = mount(ShareDialog, { global: { stubs } })
  visible.value = true
  await flushPromises()
  return { wrapper, visible }
}

const confirmButton = (wrapper) => wrapper.findAll('.btn-stub').find(b => b.text() === '确认分享')

describe('file/ShareDialog.vue 分享文件的接线', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    state.api.shareFile.mockResolvedValue({ data: true })
  })

  it('用的是多选的 PersonPicker, 不含本人(分享给其他用户); 页面不再自己取候选人', async () => {
    const { wrapper } = await openDialog()
    const picker = wrapper.findComponent(PersonPicker)
    expect(picker.exists()).toBe(true)
    expect(picker.props('multiple')).toBe(true)
    expect(picker.props('includeSelf')).toBe(false)
    expect(picker.props('placeholder')).toBe('选择用户...')
    expect(state.api.getSimpleUserList).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('报价单.pdf')
    // 刚打开时没有选中任何人
    expect(picker.attributes('data-value')).toBe('[]')
  })

  it('关掉再打开: 上一次的选择被清空', async () => {
    const { wrapper, visible } = await openDialog()
    pick(wrapper.findComponent(PersonPicker), [21])
    await flushPromises()
    visible.value = false
    await flushPromises()
    visible.value = true
    await flushPromises()
    expect(wrapper.findComponent(PersonPicker).attributes('data-value')).toBe('[]')
  })

  it('选两个人再确认: 用所选编号调分享接口, 提示成功, 关闭弹窗, 刷新页签计数', async () => {
    const { wrapper, visible } = await openDialog()
    pick(wrapper.findComponent(PickerStub), [21, 23])
    await flushPromises()
    expect(wrapper.findComponent(PickerStub).attributes('data-value')).toBe('[21,23]')

    await confirmButton(wrapper).trigger('click')
    await flushPromises()

    expect(state.api.shareFile).toHaveBeenCalledWith(501, [21, 23])
    expect(state.message.success).toHaveBeenCalledWith('文件已分享')
    expect(visible.value).toBe(false)
    expect(state.page.loadTabCounts).toHaveBeenCalledTimes(1)
  })

  it('一个都没选就点确认: 不调接口', async () => {
    const { wrapper } = await openDialog()
    await confirmButton(wrapper).trigger('click')
    await flushPromises()
    expect(state.api.shareFile).not.toHaveBeenCalled()
  })

  it('候选人加载失败不再由页面处理(失败提示和重试在组件里, 见 PersonPicker.spec.js): 弹窗照常打开', async () => {
    const { wrapper } = await openDialog()
    expect(state.api.getSimpleUserList).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('报价单.pdf')
  })

  it('分享接口失败: 弹窗不关, 不提示成功(错误提示由请求层负责)', async () => {
    state.api.shareFile.mockRejectedValue(new Error('500'))
    const { wrapper, visible } = await openDialog()
    pick(wrapper.findComponent(PickerStub), [22])
    await flushPromises()
    await confirmButton(wrapper).trigger('click')
    await flushPromises()
    expect(state.api.shareFile).toHaveBeenCalledWith(501, [22])
    expect(state.message.success).not.toHaveBeenCalled()
    expect(visible.value).toBe(true)
    expect(state.page.loadTabCounts).not.toHaveBeenCalled()
  })
})
