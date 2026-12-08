import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { ref } from 'vue'
import { PickerStub, pickerStubs, pick } from '@/test-helpers/picker-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】选人组件要替换的第 1 处: 文件管理的「分享文件」。
// 这里钉的是页面怎么接线(候选人从哪来、选了谁、确认时调什么), 控件本身用替身(见 test-helpers/picker-stubs.js)。
// 换成 PersonPicker 之后, 这个文件一行不改, 应该照样全绿。

const state = vi.hoisted(() => ({
  page: /** @type {any} */ (null),
  api: { getSimpleUserList: vi.fn(), shareFile: vi.fn() },
  message: { success: vi.fn() },
}))

vi.mock('@/composables/useFilePage', () => ({ injectFilePage: () => state.page }))
vi.mock('@/api/customer', () => ({ getSimpleUserList: state.api.getSimpleUserList }))
vi.mock('@/api/file', () => ({ shareFile: state.api.shareFile }))
vi.mock('element-plus', () => ({ ElMessage: state.message }))

import ShareDialog from './ShareDialog.vue'

const stubs = {
  ...pickerStubs,
  'el-dialog': { template: '<div class="dialog"><slot name="header" /><slot /><slot name="footer" /></div>' },
  'el-button': { template: '<button class="btn-stub"><slot /></button>' },
}

// 夹具: 形状照 /customer/users/simple 的应答(只有 id 与 realName), 名字是编的
const USERS = [{ id: 21, realName: '成员甲' }, { id: 22, realName: '成员乙' }, { id: 23, realName: '成员丙' }]
const FILE = { id: 501, fileName: '报价单.pdf' }

/** 挂载弹窗并打开它, 等候选人请求返回。candidates 是候选人接口的应答函数, 默认正常返回 */
async function openDialog(candidates = () => Promise.resolve({ data: USERS })) {
  state.api.getSimpleUserList.mockImplementation(candidates)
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

  it('打开时请求候选人, 下拉里是接口给的人', async () => {
    const { wrapper } = await openDialog()
    expect(state.api.getSimpleUserList).toHaveBeenCalledTimes(1)
    expect(wrapper.findAll('.opt').map(o => o.text())).toEqual(['成员甲', '成员乙', '成员丙'])
    expect(wrapper.text()).toContain('报价单.pdf')
    // 刚打开时没有选中任何人
    expect(wrapper.findComponent(PickerStub).attributes('data-value')).toBe('[]')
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

  it('候选人接口失败: 弹窗照常打开, 下拉是空的, 不抛错', async () => {
    const { wrapper } = await openDialog(() => Promise.reject(new Error('500')))
    expect(state.api.getSimpleUserList).toHaveBeenCalledTimes(1)
    expect(wrapper.findAll('.opt')).toHaveLength(0)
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
