import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { h, ref, watch } from 'vue'
import { readFileSync } from 'node:fs'
import { ElMessage, formItemContextKey } from 'element-plus'

// 【PERSON-PICKER-DELTA-20261208 P3】统一选人组件的行为。
// 候选集、搜索、各页签的范围都在服务端定(/common/picker/*), 这里钉的是组件自己怎么做:
//   单选点一下即选定并关闭; 多选先记草稿、点「确定」才发出去; 上限; 含不含本人、排除谁只负责传参;
//   搜索防抖; 空的快捷页签不显示; 回显不丢值; 接口失败有提示而不是静默变成空列表; 键盘可用; 焦点;
//   多选时按部门整体选、全选只动草稿; 小号触发框 24 高。
// 测试里的人名都是占位的, 不对应真实人员。

vi.mock('@/api/picker', () => ({
  getPickerContext: vi.fn(),
  getPickerUsers: vi.fn(),
  recordPickerRecent: vi.fn(),
}))

import PersonPicker from './PersonPicker.vue'
import { getPickerContext, getPickerUsers, recordPickerRecent } from '@/api/picker'
import { buttonStub, findButton, focusableInputStub, treeStub } from '@/test-helpers/element-stubs'

/** @type {import('vitest').Mock} */
const contextMock = /** @type {any} */ (getPickerContext)
/** @type {import('vitest').Mock} */
const usersMock = /** @type {any} */ (getPickerUsers)
/** @type {import('vitest').Mock} */
const recentMock = /** @type {any} */ (recordPickerRecent)

const PEOPLE = [
  { id: 11, realName: '赵一', deptId: 101, deptName: '销售一部', username: 'zhaoyi', selectable: true },
  { id: 12, realName: '钱二', deptId: 101, deptName: '销售一部', selectable: true },
  { id: 13, realName: '孙三', deptId: 102, deptName: '销售二部', username: 'sun.san', selectable: true },
  { id: 15, realName: '周五', deptId: 102, deptName: '销售二部', selectable: true },
]
const TREE = [
  { id: 100, parentId: null, name: '总部', children: [
    { id: 101, parentId: 100, name: '销售一部', children: [] },
    { id: 102, parentId: 100, name: '销售二部', children: [] },
  ] },
]

/** @type {import('@vue/test-utils').VueWrapper<any> | undefined} */
let wrapper
/** 候选列表这一轮返回的人 */
let listRows
/** 候选列表还有没有下一页 */
let hasMore
/** 回显返回的人 */
let echoRows
/** @type {import('vitest').Mock} */
let warning

const pageOf = (/** @type {any[]} */ records) => ({ data: { records, total: records.length, current: 1, size: 50, hasMore } })
const contextOf = (counts, deptTree = TREE) => ({ data: { showUsername: true, counts, deptTree } })

// 浮层替身: 点参照物开/关, 打开时把内容渲染出来, 并像真实组件那样在进场后发 after-enter
const popoverStub = {
  props: { visible: { type: Boolean, default: false } },
  emits: ['update:visible', 'after-enter'],
  setup(/** @type {any} */ props, /** @type {any} */ ctx) {
    watch(() => props.visible, (/** @type {boolean} */ open) => { if (open) ctx.emit('after-enter') })
    return () => h('div', { class: 'pop-stub' }, [
      h('div', { class: 'pop-reference', onClick: () => ctx.emit('update:visible', !props.visible) }, ctx.slots.reference?.()),
      props.visible ? h('div', { class: 'pop-body' }, ctx.slots.default?.()) : null,
    ])
  },
}

const stubs = {
  'el-popover': popoverStub,
  'el-input': focusableInputStub,
  'el-button': buttonStub,
  'el-tree': treeStub,
  'el-icon': { template: '<i class="icon-stub"><slot /></i>' },
}

enableAutoUnmount(afterEach)

beforeEach(() => {
  vi.clearAllMocks()
  listRows = PEOPLE
  hasMore = false
  echoRows = []
  warning = /** @type {any} */ (vi.spyOn(ElMessage, 'warning'))
  warning.mockImplementation(() => {})
  contextMock.mockResolvedValue(contextOf({ recent: 2, dept: 2, sub: 0 }))
  usersMock.mockImplementation((/** @type {any} */ params) => Promise.resolve(params.ids ? pageOf(echoRows) : pageOf(listRows)))
  recentMock.mockResolvedValue({ code: 200, data: true })
})

afterEach(() => {
  document.body.innerHTML = ''
})

async function mountPicker(props = {}) {
  wrapper = mount(PersonPicker, { props, attachTo: document.body, global: { stubs } })
  await flushPromises()
  return wrapper
}

async function openPicker() {
  await wrapper.find('.pop-reference').trigger('click')
  await flushPromises()
}

const isOpen = () => wrapper.find('.pop-body').exists()
const rowAt = (/** @type {number} */ i) => wrapper.findAll('.pp-row')[i]
const rowNames = () => wrapper.findAll('.pp-row').map((r) => r.find('.pp-row-name').text())
const listCalls = () => usersMock.mock.calls.map((c) => c[0]).filter((/** @type {any} */ p) => !p.ids)
const totalCalls = () => usersMock.mock.calls.length
const tabTexts = () => wrapper.findAll('.pp-tab').map((t) => t.text())
const findTab = (/** @type {string} */ label) => wrapper.findAll('.pp-tab').find((t) => t.text().startsWith(label))
/** 触发框上标签的文字 */
const triggerTagTexts = () => wrapper.findAll('.pp-trigger .pp-tag').map((t) => t.text())
/** 触发框是普通元素（带 tabindex），聚焦要用 DOM 的方法 */
const triggerElement = () => /** @type {HTMLElement} */ (wrapper.find('.pp-trigger').element)

/** 一个先欠着、以后再兑现的结果(给要等一等的接口应答用) */
const deferred = () => {
  const box = {
    resolve: /** @type {(value: any) => void} */ (() => {}),
    promise: /** @type {Promise<any>} */ (Promise.resolve(/** @type {any} */ (null))),
  }
  box.promise = new Promise((resolve) => { box.resolve = resolve })
  return box
}

describe('PersonPicker 统一选人组件（PERSON-PICKER-DELTA-20261208 P3）', () => {
  describe('单选', () => {
    it('点一下即选定并关闭: 发 update:modelValue 和 change, 记一次「最近」; 点开浮层本身不记', async () => {
      await mountPicker()
      expect(recentMock).not.toHaveBeenCalled()
      await openPicker()
      expect(contextMock).toHaveBeenCalledWith({ includeSelf: false, excludeIds: undefined })
      expect(usersMock).toHaveBeenCalledWith({ includeSelf: false, excludeIds: undefined, tab: 'all', deptId: undefined, keyword: undefined, current: 1, size: 50 })
      expect(rowNames()).toEqual(['赵一', '钱二', '孙三', '周五'])
      expect(recentMock).not.toHaveBeenCalled()

      await rowAt(1).trigger('click')
      expect(wrapper.emitted('update:modelValue')).toEqual([[12]])
      expect(wrapper.emitted('change')).toEqual([[12]])
      expect(recentMock).toHaveBeenCalledTimes(1)
      expect(recentMock).toHaveBeenCalledWith([12])
      expect(isOpen()).toBe(false)
    })

    it('每行是「姓名 · 部门」, 有权限的人多一个账号; 部门名被截断时鼠标停上去有全称', async () => {
      await mountPicker()
      await openPicker()
      expect(rowAt(0).find('.pp-row-meta').text()).toBe('销售一部 · zhaoyi')
      expect(rowAt(1).find('.pp-row-meta').text()).toBe('销售一部')
      expect(rowAt(0).attributes('title')).toBe('销售一部 · zhaoyi')
      expect(rowAt(1).attributes('title')).toBe('销售一部')
    })

    it('搜索框的提示跟着「能不能看账号」走', async () => {
      contextMock.mockResolvedValue({ data: { showUsername: false, counts: {}, deptTree: [] } })
      await mountPicker()
      await openPicker()
      expect(wrapper.find('.pop-body input').attributes('data-placeholder')).toBe('搜索姓名、拼音')
    })

    it('已选的人再打开时打勾', async () => {
      echoRows = [PEOPLE[1]]
      await mountPicker({ modelValue: 12 })
      await openPicker()
      expect(rowAt(1).classes()).toContain('is-selected')
      expect(rowAt(0).classes()).not.toContain('is-selected')
    })
  })

  describe('回显', () => {
    it('带着已选的编号进来: 按编号查姓名和部门, 显示在触发框上(不打开浮层就查)', async () => {
      echoRows = [PEOPLE[1]]
      await mountPicker({ modelValue: '12' })
      expect(usersMock).toHaveBeenCalledTimes(1)
      expect(usersMock).toHaveBeenCalledWith(expect.objectContaining({ ids: '12' }))
      const trigger = wrapper.find('.pp-trigger')
      expect(trigger.find('.pp-value').text()).toBe('钱二')
      expect(trigger.find('.pp-meta').text()).toBe('销售一部')
      expect(isOpen()).toBe(false)
    })

    it('回显不退化: 已选的人已不在可选范围内, 照样显示姓名', async () => {
      echoRows = [{ id: 14, realName: '李四', deptName: '已停用', selectable: false }]
      await mountPicker({ modelValue: 14 })
      expect(wrapper.find('.pp-value').text()).toBe('李四')
      expect(wrapper.find('.pp-single').attributes('title')).toContain('不在可选范围')
    })

    it('回显查不到、或接口失败: 显示「已选择」, 编号原样保留, 不抛错', async () => {
      usersMock.mockRejectedValue(new Error('network'))
      await mountPicker({ modelValue: 99 })
      await flushPromises()
      expect(wrapper.find('.pp-placeholder').text()).toBe('已选择')
      expect(wrapper.emitted('update:modelValue')).toBeUndefined()
    })

    it('列表里见过的人不用再查; 没见过的编号才按编号查', async () => {
      echoRows = [PEOPLE[0]]
      await mountPicker({ modelValue: 11 })
      expect(totalCalls()).toBe(1)
      await openPicker()
      expect(totalCalls()).toBe(2)

      // 孙三在刚才的列表里出现过
      await wrapper.setProps({ modelValue: 13 })
      await flushPromises()
      expect(totalCalls()).toBe(2)
      expect(wrapper.find('.pp-value').text()).toBe('孙三')

      await wrapper.setProps({ modelValue: 99 })
      await flushPromises()
      expect(totalCalls()).toBe(3)
      expect(usersMock).toHaveBeenLastCalledWith(expect.objectContaining({ ids: '99' }))
    })
  })

  describe('多选', () => {
    it('一个都没选时显示占位文字; 只剩查不到姓名的编号时显示「+N」', async () => {
      await mountPicker({ multiple: true, placeholder: '请选择接收人' })
      expect(wrapper.find('.pp-trigger .pp-placeholder').text()).toBe('请选择接收人')
      expect(triggerTagTexts()).toEqual([])

      await wrapper.setProps({ modelValue: [99, 98] })
      await flushPromises()
      expect(wrapper.find('.pp-trigger .pp-placeholder').exists()).toBe(false)
      expect(triggerTagTexts()).toEqual(['+2'])
    })

    it('浮层里先记草稿, 点「确定」才发出去并记「最近」; 再点一下已选的行是取消', async () => {
      await mountPicker({ multiple: true })
      await openPicker()
      expect(wrapper.findAll('.pp-row .pp-box')).toHaveLength(4)

      await rowAt(0).trigger('click')
      await rowAt(2).trigger('click')
      expect(wrapper.emitted('update:modelValue')).toBeUndefined()
      expect(recentMock).not.toHaveBeenCalled()
      expect(wrapper.find('.pp-footer-count').text()).toBe('已选 2')
      expect(wrapper.findAll('.pp-footer-tags .pp-tag-text').map((t) => t.text())).toEqual(['赵一', '孙三'])
      expect(rowAt(0).classes()).toContain('is-selected')

      await rowAt(0).trigger('click')
      expect(wrapper.find('.pp-footer-count').text()).toBe('已选 1')
      await rowAt(0).trigger('click')

      await findButton(wrapper, '确定').trigger('click')
      // 顺序跟着点选的先后走
      expect(wrapper.emitted('update:modelValue')).toEqual([[[13, 11]]])
      expect(wrapper.emitted('change')).toEqual([[[13, 11]]])
      expect(recentMock).toHaveBeenCalledWith([13, 11])
      expect(isOpen()).toBe(false)
    })

    it('直接关掉等于放弃: 草稿不发出去, 再打开时草稿从已选的值重新开始', async () => {
      await mountPicker({ multiple: true, modelValue: [13] })
      await openPicker()
      await rowAt(0).trigger('click')
      expect(wrapper.find('.pp-footer-count').text()).toBe('已选 2')

      await wrapper.find('.pop-reference').trigger('click')
      await flushPromises()
      expect(wrapper.emitted('update:modelValue')).toBeUndefined()
      expect(recentMock).not.toHaveBeenCalled()

      await openPicker()
      expect(wrapper.find('.pp-footer-count').text()).toBe('已选 1')
      expect(wrapper.findAll('.pp-footer-tags .pp-tag-text').map((t) => t.text())).toEqual(['孙三'])
    })

    it('底部的已选标签能单个删, 「清空」清掉全部草稿; 确定一个都没选时发空数组、不记「最近」', async () => {
      await mountPicker({ multiple: true })
      await openPicker()
      await rowAt(0).trigger('click')
      await rowAt(1).trigger('click')
      await wrapper.findAll('.pp-footer-tags .pp-tag-close')[0].trigger('click')
      expect(wrapper.find('.pp-footer-count').text()).toBe('已选 1')
      await findButton(wrapper, '清空').trigger('click')
      expect(wrapper.find('.pp-footer-count').text()).toBe('已选 0')
      expect(wrapper.find('.pp-footer-tags').exists()).toBe(false)

      await findButton(wrapper, '确定').trigger('click')
      expect(wrapper.emitted('update:modelValue')).toEqual([[[]]])
      expect(recentMock).not.toHaveBeenCalled()
    })

    it('触发框上的标签能直接删; 选得多时只摆前三个, 其余折成「+N」', async () => {
      const five = [...PEOPLE, { id: 16, realName: '吴六', deptId: 102, deptName: '销售二部', selectable: true }]
      echoRows = five
      await mountPicker({ multiple: true, modelValue: [11, 12, 13, 15, 16] })
      expect(triggerTagTexts()).toEqual(['赵一', '钱二', '孙三', '+2'])
      expect(wrapper.find('.pp-tag-more').attributes('title')).toBe('周五、吴六')

      // 只多出一个时不折叠, 直接摆出来
      await wrapper.setProps({ modelValue: [11, 12, 13, 15] })
      await flushPromises()
      expect(triggerTagTexts()).toEqual(['赵一', '钱二', '孙三', '周五'])

      await wrapper.findAll('.pp-trigger .pp-tag-close')[0].trigger('click')
      expect(wrapper.emitted('update:modelValue')).toEqual([[[12, 13, 15]]])
      expect(recentMock).not.toHaveBeenCalled()
      expect(isOpen()).toBe(false)
    })

    it('触发框窄的时候少摆几个标签、多出来的并进「+N」, 不把名字截成半个', async () => {
      echoRows = [...PEOPLE, { id: 16, realName: '吴六', deptId: 102, deptName: '销售二部', selectable: true }]
      await mountPicker({ multiple: true, modelValue: [11, 12, 13, 15, 16] })
      // jsdom 不排版: 假装触发框有 200 像素宽, 每个标签连间距占 90 像素
      const tagsEl = /** @type {any} */ (wrapper.find('.pp-tags').element)
      Object.defineProperty(tagsEl, 'clientWidth', { configurable: true, get: () => 200 })
      Object.defineProperty(tagsEl, 'scrollWidth', { configurable: true, get: () => tagsEl.querySelectorAll('.pp-tag').length * 90 })
      await wrapper.setProps({ maxCollapseTags: 5 })
      await new Promise((resolve) => setTimeout(resolve, 120))
      // 全摆 450 → 3 个加「+2」360 → 2 个加「+3」270, 都超出 200; 1 个加「+4」180, 摆得下
      expect(wrapper.findAll('.pp-trigger .pp-tag').map((t) => t.text())).toEqual(['赵一', '+4'])
      expect(wrapper.find('.pp-tag-more').attributes('title')).toBe('钱二、孙三、周五、吴六')
    })

    it('上限: 选满后其余的行不能再选, 再点会提示; 已选的还能取消, 取消后又能选', async () => {
      await mountPicker({ multiple: true, max: 2 })
      await openPicker()
      await rowAt(0).trigger('click')
      await rowAt(1).trigger('click')
      expect(wrapper.find('.pp-footer-count').text()).toBe('已选 2 / 2')
      expect(rowAt(2).classes()).toContain('is-disabled')
      expect(rowAt(0).classes()).not.toContain('is-disabled')

      await rowAt(2).trigger('click')
      expect(warning).toHaveBeenCalledTimes(1)
      expect(warning).toHaveBeenCalledWith('最多只能选择 2 个')
      expect(wrapper.find('.pp-footer-count').text()).toBe('已选 2 / 2')
      expect(wrapper.emitted('update:modelValue')).toBeUndefined()

      await rowAt(0).trigger('click')
      expect(wrapper.find('.pp-footer-count').text()).toBe('已选 1 / 2')
      expect(rowAt(2).classes()).not.toContain('is-disabled')
    })
  })

  describe('范围参数只负责传', () => {
    it('含不含本人、排除谁: 原样传给两个接口', async () => {
      await mountPicker({ multiple: true, includeSelf: true, excludeIds: [12, 14] })
      await openPicker()
      expect(contextMock).toHaveBeenCalledWith({ includeSelf: true, excludeIds: '12,14' })
      expect(usersMock).toHaveBeenCalledWith(expect.objectContaining({ includeSelf: true, excludeIds: '12,14' }))
    })

    it('浮层开着时排除名单变了: 按新的范围重取', async () => {
      await mountPicker({ multiple: true, excludeIds: [12] })
      await openPicker()
      expect(listCalls()).toHaveLength(1)
      await wrapper.setProps({ excludeIds: [12, 13] })
      await flushPromises()
      expect(contextMock).toHaveBeenLastCalledWith({ includeSelf: false, excludeIds: '12,13' })
      expect(listCalls()).toHaveLength(2)
      expect(listCalls()[1]).toEqual(expect.objectContaining({ excludeIds: '12,13' }))
    })
  })

  describe('搜索', () => {
    it('防抖: 连续输入只发最后一次, 停下 300 毫秒才发; 关键字和当前页签一起带', async () => {
      vi.useFakeTimers()
      try {
        wrapper = mount(PersonPicker, { attachTo: document.body, global: { stubs } })
        await vi.advanceTimersByTimeAsync(0)
        await wrapper.find('.pop-reference').trigger('click')
        await vi.advanceTimersByTimeAsync(0)
        expect(listCalls()).toHaveLength(1)

        const input = wrapper.find('.pop-body input')
        await input.setValue('张')
        await input.setValue('张三')
        await vi.advanceTimersByTimeAsync(0)
        expect(listCalls()).toHaveLength(1)
        await vi.advanceTimersByTimeAsync(299)
        expect(listCalls()).toHaveLength(1)
        await vi.advanceTimersByTimeAsync(1)
        expect(listCalls()).toHaveLength(2)
        expect(listCalls()[1]).toEqual(expect.objectContaining({ keyword: '张三', tab: 'all', current: 1 }))

        await findTab('同部门').trigger('click')
        await vi.advanceTimersByTimeAsync(0)
        await input.setValue('李')
        await vi.advanceTimersByTimeAsync(300)
        expect(listCalls()).toHaveLength(4)
        expect(listCalls()[3]).toEqual(expect.objectContaining({ keyword: '李', tab: 'dept' }))
      } finally {
        vi.useRealTimers()
      }
    })

    it('搜不到时说明是没匹配到关键字, 不是笼统的「没有人」', async () => {
      listRows = []
      await mountPicker()
      await openPicker()
      expect(wrapper.find('.pp-state').text()).toBe('没有可选的人')
      await wrapper.find('.pop-body input').setValue('王')
      await new Promise((resolve) => setTimeout(resolve, 350))
      await flushPromises()
      expect(wrapper.find('.pp-state').text()).toBe('没有匹配「王」的人')
    })

    it('回车时关键字还停在防抖里: 先搜出来, 不当成选中', async () => {
      listRows = []
      await mountPicker()
      await openPicker()
      const input = wrapper.find('.pop-body input')
      await input.setValue('孙')
      await wrapper.find('.pp-panel').trigger('keydown', { key: 'Enter' })
      await flushPromises()
      expect(listCalls()).toHaveLength(2)
      expect(listCalls()[1]).toEqual(expect.objectContaining({ keyword: '孙' }))
      expect(wrapper.emitted('update:modelValue')).toBeUndefined()
      expect(isOpen()).toBe(true)
    })
  })

  describe('页签', () => {
    it('空的快捷页签不显示, 有人的带人数', async () => {
      await mountPicker()
      await openPicker()
      expect(tabTexts()).toEqual(['全部', '最近2', '同部门2', '组织'])
      await findTab('同部门').trigger('click')
      await flushPromises()
      expect(usersMock).toHaveBeenLastCalledWith(expect.objectContaining({ tab: 'dept' }))
      expect(findTab('同部门').classes()).toContain('is-active')
    })

    it('三个快捷页签都空、部门树也空: 只剩「全部」, 整行页签不显示, 列表照常能用', async () => {
      contextMock.mockResolvedValue(contextOf({ recent: 0, dept: 0, sub: 0 }, []))
      await mountPicker()
      await openPicker()
      expect(wrapper.find('.pp-tabs').exists()).toBe(false)
      expect(rowNames()).toHaveLength(4)
    })

    it('「组织」页签: 左边部门树, 默认看第一个部门; 点别的部门按它取人', async () => {
      await mountPicker()
      await openPicker()
      expect(wrapper.find('.tree-stub').exists()).toBe(false)

      await findTab('组织').trigger('click')
      await flushPromises()
      expect(wrapper.findAll('.tree-node').map((n) => n.text())).toEqual(['总部', '销售一部', '销售二部'])
      expect(usersMock).toHaveBeenLastCalledWith(expect.objectContaining({ tab: 'org', deptId: 100 }))

      await wrapper.find('.tree-node[data-key="102"]').trigger('click')
      await flushPromises()
      expect(usersMock).toHaveBeenLastCalledWith(expect.objectContaining({ tab: 'org', deptId: 102 }))
    })
  })

  describe('接口失败', () => {
    it('候选接口失败: 显示「候选加载失败」和重试, 不静默当成空列表; 重试成功后人出来', async () => {
      usersMock.mockRejectedValueOnce(new Error('network'))
      await mountPicker()
      await openPicker()
      const state = wrapper.find('.pp-state-error')
      expect(state.text()).toContain('候选加载失败')
      expect(wrapper.findAll('.pp-row')).toHaveLength(0)
      // 不是笼统的「没有人」
      expect(wrapper.findAll('.pp-state:not(.pp-state-error)')).toHaveLength(0)

      await state.find('.pp-link').trigger('click')
      await flushPromises()
      expect(rowNames()).toEqual(['赵一', '钱二', '孙三', '周五'])
    })

    it('页签接口失败: 标出来并给重试, 「全部」照常能用; 重试后页签出来', async () => {
      contextMock.mockRejectedValueOnce(new Error('network'))
      await mountPicker()
      await openPicker()
      expect(wrapper.find('.pp-inline-error').text()).toBe('快捷页签加载失败')
      expect(rowNames()).toHaveLength(4)

      await wrapper.find('.pp-tabs .pp-link').trigger('click')
      await flushPromises()
      expect(wrapper.find('.pp-inline-error').exists()).toBe(false)
      expect(tabTexts()).toEqual(['全部', '最近2', '同部门2', '组织'])
    })
  })

  describe('键盘与焦点', () => {
    it('触发框是原生按钮(type=button): 点一下打开(回车、空格是浏览器自带的「点」), 打开后搜索框自动聚焦', async () => {
      await mountPicker()
      const trigger = wrapper.find('.pp-trigger')
      expect(trigger.element.tagName).toBe('BUTTON')
      expect(trigger.attributes('type')).toBe('button')
      expect(trigger.attributes('aria-haspopup')).toBe('true')
      expect(trigger.attributes('aria-expanded')).toBe('false')
      // 候选行也是原生按钮, 但不进 Tab 顺序
      expect(wrapper.findAll('.pp-row')).toHaveLength(0)
      await trigger.trigger('click')
      await flushPromises()
      expect(isOpen()).toBe(true)
      expect(trigger.attributes('aria-expanded')).toBe('true')
      expect(trigger.attributes('aria-controls')).toBe(wrapper.find('.pp-panel').attributes('id'))
      expect(rowAt(0).element.tagName).toBe('BUTTON')
      expect(rowAt(0).attributes('tabindex')).toBe('-1')
      expect(rowAt(0).attributes('aria-pressed')).toBe('false')
      expect(document.activeElement).toBe(wrapper.find('.pop-body input').element)
    })

    it('上下键在能选的行之间移动(到头停住), 回车选中并关闭, 焦点回到触发框', async () => {
      await mountPicker()
      const trigger = wrapper.find('.pp-trigger')
      triggerElement().focus()
      await trigger.trigger('keydown', { key: 'ArrowDown' })
      await flushPromises()
      const panel = wrapper.find('.pp-panel')

      await panel.trigger('keydown', { key: 'ArrowDown' })
      expect(rowAt(0).classes()).toContain('is-active')
      await panel.trigger('keydown', { key: 'ArrowDown' })
      expect(rowAt(0).classes()).not.toContain('is-active')
      expect(rowAt(1).classes()).toContain('is-active')
      await panel.trigger('keydown', { key: 'ArrowUp' })
      await panel.trigger('keydown', { key: 'ArrowUp' })
      await panel.trigger('keydown', { key: 'ArrowUp' })
      expect(rowAt(0).classes()).toContain('is-active')
      expect(rowAt(3).classes()).not.toContain('is-active')

      await panel.trigger('keydown', { key: 'ArrowDown' })
      await panel.trigger('keydown', { key: 'Enter' })
      await flushPromises()
      expect(wrapper.emitted('update:modelValue')).toEqual([[12]])
      expect(isOpen()).toBe(false)
      expect(document.activeElement).toBe(triggerElement())
    })

    it('上到上限的行键盘也跳过去', async () => {
      await mountPicker({ multiple: true, max: 1 })
      await openPicker()
      await rowAt(0).trigger('click')
      const panel = wrapper.find('.pp-panel')
      await panel.trigger('keydown', { key: 'ArrowDown' })
      // 其余三行都不能选了, 能走的只有已选的那一行
      expect(rowAt(0).classes()).toContain('is-active')
      await panel.trigger('keydown', { key: 'ArrowDown' })
      expect(rowAt(0).classes()).toContain('is-active')
    })

    it('输入法组字时的回车是上屏, 不当成选中', async () => {
      await mountPicker()
      await openPicker()
      const panel = wrapper.find('.pp-panel')
      await panel.trigger('keydown', { key: 'ArrowDown' })
      await panel.trigger('keydown', { key: 'Enter', isComposing: true })
      await panel.trigger('keydown', { key: 'Enter', keyCode: 229 })
      await flushPromises()
      expect(wrapper.emitted('update:modelValue')).toBeUndefined()
      expect(isOpen()).toBe(true)
    })

    it('Esc 关闭: 不发任何值, 草稿不生效; 焦点回到触发框', async () => {
      await mountPicker({ multiple: true })
      await openPicker()
      await rowAt(0).trigger('click')
      await wrapper.find('.pp-panel').trigger('keydown', { key: 'Escape' })
      await flushPromises()
      expect(isOpen()).toBe(false)
      expect(wrapper.emitted('update:modelValue')).toBeUndefined()
      expect(recentMock).not.toHaveBeenCalled()
      expect(document.activeElement).toBe(wrapper.find('.pp-trigger').element)
    })

    // 组件放进弹窗里用(P4): 组件库的弹窗在 document 上监听 keydown, 收到 Esc 就关弹窗。
    // 浮层开着的时候按 Esc 只应该关浮层, 这一下不能传到 document。返回 document 上的监听听到了几次
    const escHeardOutside = async (/** @type {import('@vue/test-utils').DOMWrapper<Element>} */ target) => {
      const heard = vi.fn()
      document.addEventListener('keydown', heard)
      try {
        await target.trigger('keydown', { key: 'Escape' })
        await flushPromises()
        return heard.mock.calls.length
      } finally {
        document.removeEventListener('keydown', heard)
      }
    }
    it('浮层开着时在浮层里按 Esc: 只关浮层, 这一下不传到外面的弹窗', async () => {
      await mountPicker({ multiple: true })
      await openPicker()
      await rowAt(0).trigger('click')
      expect(await escHeardOutside(wrapper.find('.pp-panel'))).toBe(0)
      expect(isOpen()).toBe(false)
      expect(wrapper.emitted('update:modelValue')).toBeUndefined()
    })
    it('浮层开着、焦点还在触发框上时按 Esc(刚点开、焦点还没进搜索框): 同样只关浮层', async () => {
      await mountPicker()
      await openPicker()
      expect(await escHeardOutside(wrapper.find('.pp-trigger'))).toBe(0)
      expect(isOpen()).toBe(false)
      expect(wrapper.emitted('update:modelValue')).toBeUndefined()
    })
    it('浮层没开时, 触发框上的 Esc 照常往外传(外面的弹窗还得能关)', async () => {
      await mountPicker()
      expect(await escHeardOutside(wrapper.find('.pp-trigger'))).toBe(1)
      expect(isOpen()).toBe(false)
    })

    // 焦点挪完要等一帧, 组件才判断焦点还在不在选人控件里
    const settleFocus = () => new Promise((resolve) => setTimeout(resolve, 80))
    it('焦点用键盘离开了选人控件(到了外面的元素上): 关浮层, 不把焦点抢回来, 草稿不生效', async () => {
      const outside = document.createElement('button')
      document.body.appendChild(outside)
      await mountPicker({ multiple: true })
      await openPicker()
      await rowAt(0).trigger('click')
      outside.focus()
      await wrapper.find('.pp-panel').trigger('focusout')
      await settleFocus()
      expect(isOpen()).toBe(false)
      expect(wrapper.emitted('update:modelValue')).toBeUndefined()
      expect(document.activeElement).toBe(outside)
    })
    it('焦点还在选人控件里挪(浮层里、触发框上): 不关', async () => {
      await mountPicker()
      await openPicker()
      // 打开后焦点在浮层的搜索框里
      expect(wrapper.find('.pp-panel').element.contains(document.activeElement)).toBe(true)
      await wrapper.find('.pp-panel').trigger('focusout')
      await settleFocus()
      expect(isOpen()).toBe(true)
      triggerElement().focus()
      await wrapper.find('.pp-panel').trigger('focusout')
      await settleFocus()
      expect(isOpen()).toBe(true)
    })

    it('点浮层外面关掉的: 不把焦点抢回来', async () => {
      await mountPicker()
      await openPicker()
      document.body.dispatchEvent(new Event('pointerdown', { bubbles: true }))
      await flushPromises()
      expect(isOpen()).toBe(false)
      expect(document.activeElement).not.toBe(wrapper.find('.pp-trigger').element)
    })
    it('按在浮层外面的那一刻浮层就关了(不等松开): 放进弹窗里时, 浮层一定先于弹窗关', async () => {
      await mountPicker({ multiple: true })
      await openPicker()
      await rowAt(0).trigger('click')
      document.body.dispatchEvent(new Event('pointerdown', { bubbles: true }))
      await flushPromises()
      expect(isOpen()).toBe(false)
      expect(wrapper.emitted('update:modelValue')).toBeUndefined()
    })
  })

  describe('浮层的高度', () => {
    // 测试环境里量不出大小、位置。按类名给元素记上: 触发框摆在窗口的哪里(getBoundingClientRect),
    // 浮层、列表各有多高(offsetHeight / scrollHeight)
    const heights = new Map()
    const tops = new Map()
    const known = ['pp-trigger', 'pp-panel', 'pp-body', 'pp-list']
    const kindOf = (/** @type {Element} */ el) => known.find((c) => el.classList.contains(c))
    /** @type {import('vitest').Mock} */
    let raf
    let restore = () => {}
    beforeEach(() => {
      raf = vi.fn((/** @type {() => void} */ cb) => setTimeout(cb, 0))
      vi.stubGlobal('requestAnimationFrame', raf)
      vi.stubGlobal('cancelAnimationFrame', (/** @type {any} */ id) => clearTimeout(id))
      const spies = [
        vi.spyOn(Element.prototype, 'getBoundingClientRect').mockImplementation(function () {
          const top = tops.get(kindOf(this)) || 0
          return /** @type {DOMRect} */ ({ top, bottom: top + 32, left: 0, right: 0, width: 0, height: 32, x: 0, y: top })
        }),
        vi.spyOn(HTMLElement.prototype, 'offsetHeight', 'get').mockImplementation(function () {
          return heights.get(kindOf(this)) || 0
        }),
        vi.spyOn(Element.prototype, 'scrollHeight', 'get').mockImplementation(function () {
          return heights.get(kindOf(this)) || 0
        }),
      ]
      restore = () => {
        for (const s of spies) s.mockRestore()
        vi.unstubAllGlobals()
      }
    })
    afterEach(() => { restore() })

    /** 摆好窗口和浮层各部分的大小(像素), 再打开浮层。多选的浮层 444 高、其中列表 320, 是真实浏览器里量到的 */
    const layout = async ({ innerHeight, triggerTop, panel = 444, body = 320, content = 600, multiple = true }) => {
      vi.stubGlobal('innerHeight', innerHeight)
      tops.set('pp-trigger', triggerTop)
      heights.set('pp-panel', panel)
      heights.set('pp-body', body)
      heights.set('pp-list', content)
      await mountPicker({ multiple })
      await openPicker()
    }
    const bodyMaxOf = () => /** @type {HTMLElement} */ (wrapper.find('.pp-body').element).style.maxHeight
    /** 等几帧过去 */
    const settleFrames = () => new Promise((resolve) => setTimeout(resolve, 40))

    it('触发框下面放不下: 取上、下两边里宽裕的一边, 扣掉搜索、页签、底部, 剩下的给列表', async () => {
      await layout({ innerHeight: 800, triggerTop: 357 })
      // 下面 411、上面 357, 取 411; 搜索、页签、底部 444 - 320 = 124; 411 - 124 - 20 = 267
      expect(bodyMaxOf()).toBe('267px')
    })
    it('触发框在窗口下半: 按上面的空当算', async () => {
      await layout({ innerHeight: 800, triggerTop: 600 })
      // 下面 168、上面 600, 取 600; 600 - 124 - 20 = 456, 列表到顶 320 就够
      expect(bodyMaxOf()).toBe('320px')
    })
    it('窗口够高: 列表保持最高的 320', async () => {
      await layout({ innerHeight: 950, triggerTop: 100 })
      expect(bodyMaxOf()).toBe('320px')
    })
    it('怎么都放不下: 列表保底 120(在里面滚动)', async () => {
      await layout({ innerHeight: 500, triggerTop: 250 })
      // 下面 218、上面 250, 取 250; 250 - 124 - 20 = 106, 不到保底
      expect(bodyMaxOf()).toBe('120px')
    })
    it('单选没有底部: 同样的空当, 列表比多选高', async () => {
      await layout({ innerHeight: 800, triggerTop: 357, panel: 401, multiple: false })
      // 411 - (401 - 320) - 20 = 310
      expect(bodyMaxOf()).toBe('310px')
    })
    it('列表本来就矮、放得下: 不收窄', async () => {
      await layout({ innerHeight: 800, triggerTop: 357, content: 200 })
      // 列表里的内容只要 200, 空当 267 够用
      expect(bodyMaxOf()).toBe('320px')
    })
    it('开着的时候窗口变矮、页面滚动: 跟着重量', async () => {
      await layout({ innerHeight: 950, triggerTop: 100 })
      expect(bodyMaxOf()).toBe('320px')
      // 窗口变矮(触发框在弹窗里, 跟着落到 357)
      vi.stubGlobal('innerHeight', 700)
      tops.set('pp-trigger', 357)
      await settleFrames()
      // 下面 311、上面 357, 取 357; 357 - 124 - 20 = 213
      expect(bodyMaxOf()).toBe('213px')
      // 弹窗里滚动了一格, 触发框挪到 300
      tops.set('pp-trigger', 300)
      await settleFrames()
      // 下面 368、上面 300, 取 368; 368 - 124 - 20 = 224
      expect(bodyMaxOf()).toBe('224px')
    })
    it('关掉以后不再一帧一帧地量', async () => {
      await layout({ innerHeight: 800, triggerTop: 357 })
      expect(bodyMaxOf()).toBe('267px')
      await wrapper.find('.pop-reference').trigger('click')
      await flushPromises()
      expect(isOpen()).toBe(false)
      await settleFrames()
      const frames = raf.mock.calls.length
      await settleFrames()
      expect(raf.mock.calls.length).toBe(frames)
    })
    /** 一个能把它撤掉的壳: shown 为假时壳不渲染它, 组件就卸载。渲染函数单独定义, 不和 setup 的箭头函数套在一起 */
    const shellRender = (/** @type {import('vue').Ref<boolean>} */ shown) => () => (shown.value ? h(PersonPicker, { multiple: true }) : null)
    it('组件卸载以后不再一帧一帧地量', async () => {
      const shown = ref(true)
      wrapper = mount({ setup: () => shellRender(shown) }, { attachTo: document.body, global: { stubs } })
      await flushPromises()
      await openPicker()
      await settleFrames()
      shown.value = false
      await flushPromises()
      await settleFrames()
      const frames = raf.mock.calls.length
      await settleFrames()
      expect(raf.mock.calls.length).toBe(frames)
    })
  })

  describe('放在表单项里', () => {
    // 组件库的表单项给下面控件的一份上下文, 这里只给得到用到的 validate
    /** @type {any} */
    let formItem
    const mountInFormItem = async (props = {}) => {
      wrapper = mount(PersonPicker, { props, attachTo: document.body, global: { stubs, provide: { [formItemContextKey]: formItem } } })
      await flushPromises()
      return wrapper
    }
    const validations = () => formItem.validate.mock.calls

    beforeEach(() => {
      formItem = { validate: vi.fn(() => Promise.resolve(true)) }
    })

    it('单选选定: 请表单项校验一次(change)——必填的红字当场消掉', async () => {
      await mountInFormItem()
      await openPicker()
      await rowAt(0).trigger('click')
      expect(validations()).toEqual([['change']])
    })

    it('多选: 点了人还没点「确定」不算改了值, 不校验; 点了「确定」校验一次', async () => {
      await mountInFormItem({ multiple: true })
      await openPicker()
      await rowAt(0).trigger('click')
      expect(validations()).toHaveLength(0)
      await findButton(wrapper, '确定').trigger('click')
      expect(validations()).toEqual([['change']])
    })

    it('删掉触发框上的一个标签、点清空: 各校验一次', async () => {
      echoRows = PEOPLE
      await mountInFormItem({ multiple: true, modelValue: [11, 12], clearable: true })
      await wrapper.findAll('.pp-trigger .pp-tag-close')[0].trigger('click')
      await wrapper.find('.pp-clear').trigger('click')
      expect(validations()).toEqual([['change'], ['change']])
    })

    it('表单项校验不过(比如清空了必填的): 它给的是一个被拒绝的 Promise, 接住, 不留未处理的拒绝', async () => {
      // validate 这里不用替身函数: 替身函数会自己去接返回的那个 Promise(为了记下它的结果), 未处理的拒绝就观察不到了
      const calls = []
      formItem.validate = (/** @type {string} */ trigger) => {
        calls.push(trigger)
        return Promise.reject(new Error('请选择'))
      }
      echoRows = PEOPLE
      await mountInFormItem({ modelValue: 12, clearable: true })
      const unhandled = []
      const onUnhandled = (/** @type {any} */ reason) => unhandled.push(reason)
      process.on('unhandledRejection', onUnhandled)
      try {
        await wrapper.find('.pp-clear').trigger('click')
        await flushPromises()
        expect(calls).toEqual(['change'])
        expect(unhandled).toEqual([])
      } finally {
        process.off('unhandledRejection', onUnhandled)
      }
    })
  })

  describe('按部门整体选、全选（PERSON-PICKER-P4 第 12、13 处用）', () => {
    /** @type {import('vitest').Mock} */
    let success
    /** @type {import('vitest').Mock} */
    let info
    /** @type {import('vitest').Mock} */
    let error
    beforeEach(() => {
      success = /** @type {any} */ (vi.spyOn(ElMessage, 'success'))
      info = /** @type {any} */ (vi.spyOn(ElMessage, 'info'))
      error = /** @type {any} */ (vi.spyOn(ElMessage, 'error'))
      success.mockImplementation(() => {})
      info.mockImplementation(() => {})
      error.mockImplementation(() => {})
    })

    /** 假数据服务: 「组织」页签按部门给人, 「全部」页签给 listRows; 一页最多给 cap 个(比要的少), 模拟人多的部门要翻页 */
    const serveByDept = (/** @type {Record<number, any[]>} */ byDept, /** @type {number} */ cap = 2) => {
      usersMock.mockImplementation((/** @type {any} */ params) => {
        if (params.ids) return Promise.resolve(pageOf(echoRows))
        const all = params.tab === 'org' ? (byDept[params.deptId] || []) : listRows
        const size = Math.min(cap, params.size || 50)
        const from = (params.current - 1) * size
        const records = all.slice(from, from + size)
        return Promise.resolve({ data: { records, total: all.length, current: params.current, size, hasMore: from + records.length < all.length } })
      })
    }
    /** 多选打开浮层、切到「组织」页签(默认看第一个部门 100) */
    const openOrgTab = async (props = {}) => {
      await mountPicker({ multiple: true, ...props })
      await openPicker()
      await findTab('组织').trigger('click')
      await flushPromises()
    }
    const toolButtons = () => wrapper.findAll('.pp-dept-tools button')
    const toolButton = (/** @type {string} */ label) => toolButtons().find((b) => b.text() === label)
    const footerTagTexts = () => wrapper.findAll('.pp-footer-tags .pp-tag-text').map((t) => t.text())
    /** 成批取人的那几次请求(一次要一页 200) */
    const bulkCalls = () => usersMock.mock.calls.map((c) => c[0]).filter((/** @type {any} */ p) => p.size === 200)
    /** 让「成批取人」的请求(一次要一页 200 的那种)悬着, 等到返回的函数被调用才把 page 交出去; 其余请求照常给一页候选 */
    const holdBulk = (/** @type {any[]} */ page) => {
      const held = deferred()
      usersMock.mockImplementation((/** @type {any} */ params) => (params.size === 200 ? held.promise : Promise.resolve(pageOf(listRows))))
      return () => held.resolve(pageOf(page))
    }

    it('多选的「组织」页签里有「选中本部门全部」「取消本部门全部」; 别的页签、正在搜索时不显示; 没开 selectAll 就没有底部的「全选」', async () => {
      await mountPicker({ multiple: true })
      await openPicker()
      expect(wrapper.find('.pp-dept-tools').exists()).toBe(false)
      expect(findButton(wrapper, '全选')).toBeUndefined()
      await findTab('组织').trigger('click')
      await flushPromises()
      expect(toolButtons().map((b) => b.text())).toEqual(['选中本部门全部', '取消本部门全部'])

      // 搜索是挑单个人用的, 这两个操作不看搜索框里的字: 搜索时不显示
      await wrapper.find('.pop-body input').setValue('赵')
      await flushPromises()
      expect(wrapper.find('.pp-dept-tools').exists()).toBe(false)
      await wrapper.find('.pop-body input').setValue('')
      await flushPromises()
      expect(wrapper.find('.pp-dept-tools').exists()).toBe(true)
    })

    it('单选没有这两个操作, 开了 selectAll 也不显示底部的「全选」', async () => {
      await mountPicker({ selectAll: true })
      await openPicker()
      await findTab('组织').trigger('click')
      await flushPromises()
      expect(wrapper.find('.pp-dept-tools').exists()).toBe(false)
      expect(findButton(wrapper, '全选')).toBeUndefined()
    })

    it('「选中本部门全部」: 当前部门(含下级)的人一页一页取齐, 全部加进草稿, 已经选过的不重复; 点「确定」才发出去', async () => {
      serveByDept({ 100: [PEOPLE[0], PEOPLE[1], PEOPLE[2]] })
      await openOrgTab()
      // 先手动选一个
      await rowAt(0).trigger('click')
      await toolButton('选中本部门全部').trigger('click')
      await flushPromises()
      // 一页最多给 2 个, 取了两页才取齐
      expect(bulkCalls()).toEqual([
        expect.objectContaining({ tab: 'org', deptId: 100, current: 1, size: 200 }),
        expect.objectContaining({ tab: 'org', deptId: 100, current: 2, size: 200 }),
      ])
      // 不带搜索框里的字
      expect(bulkCalls().every((/** @type {any} */ p) => p.keyword === undefined)).toBe(true)
      expect(footerTagTexts()).toEqual(['赵一', '钱二', '孙三'])
      expect(wrapper.find('.pp-footer-count').text()).toBe('已选 3')
      expect(success).toHaveBeenCalledWith('已选中 2 人')
      // 只动草稿
      expect(wrapper.emitted('update:modelValue')).toBeUndefined()
      expect(recentMock).not.toHaveBeenCalled()

      await findButton(wrapper, '确定').trigger('click')
      expect(wrapper.emitted('update:modelValue')).toEqual([[[11, 12, 13]]])
      expect(recentMock).toHaveBeenCalledWith([11, 12, 13])
    })

    it('这个部门里的人都已经选上了: 不重复加, 如实说明', async () => {
      serveByDept({ 100: [PEOPLE[0]] })
      await openOrgTab({ modelValue: [11] })
      await toolButton('选中本部门全部').trigger('click')
      await flushPromises()
      expect(wrapper.find('.pp-footer-count').text()).toBe('已选 1')
      expect(success).not.toHaveBeenCalled()
      expect(info).toHaveBeenCalledWith('这个部门里的人都已经选上了')
    })

    it('不能再选的人(回显时标了不可选的, 比如已停用)不加进去', async () => {
      serveByDept({ 100: [PEOPLE[0], { id: 14, realName: '李四', deptId: 100, deptName: '总部', selectable: false }] })
      await openOrgTab()
      await toolButton('选中本部门全部').trigger('click')
      await flushPromises()
      expect(footerTagTexts()).toEqual(['赵一'])
    })

    it('有上限时选到上限为止, 并提示最多能选几个', async () => {
      serveByDept({ 100: PEOPLE })
      await openOrgTab({ max: 3 })
      await toolButton('选中本部门全部').trigger('click')
      await flushPromises()
      expect(footerTagTexts()).toEqual(['赵一', '钱二', '孙三'])
      expect(wrapper.find('.pp-footer-count').text()).toBe('已选 3 / 3')
      expect(warning).toHaveBeenCalledWith('最多只能选择 3 个')
    })

    it('「取消本部门全部」: 把当前部门的人从草稿里去掉, 别的部门选的不受影响', async () => {
      serveByDept({ 101: [PEOPLE[0], PEOPLE[1]] })
      echoRows = PEOPLE
      await openOrgTab({ modelValue: [11, 15] })
      await wrapper.find('.tree-node[data-key="101"]').trigger('click')
      await flushPromises()
      await toolButton('取消本部门全部').trigger('click')
      await flushPromises()
      expect(bulkCalls()[0]).toEqual(expect.objectContaining({ tab: 'org', deptId: 101, size: 200 }))
      expect(bulkCalls().every((/** @type {any} */ p) => p.keyword === undefined)).toBe(true)
      expect(footerTagTexts()).toEqual(['周五'])
      expect(wrapper.find('.pp-footer-count').text()).toBe('已选 1')
      expect(success).toHaveBeenCalledWith('已取消 1 人')
      expect(wrapper.emitted('update:modelValue')).toBeUndefined()
    })

    it('这个部门里的人都没有选: 取消不改草稿, 如实说明', async () => {
      serveByDept({ 101: [] })
      echoRows = PEOPLE
      await openOrgTab({ modelValue: [15] })
      await wrapper.find('.tree-node[data-key="101"]').trigger('click')
      await flushPromises()
      await toolButton('取消本部门全部').trigger('click')
      await flushPromises()
      expect(footerTagTexts()).toEqual(['周五'])
      expect(info).toHaveBeenCalledWith('这个部门里的人都没有选')
    })

    it('取人失败: 提示失败, 草稿不变, 按钮恢复可点', async () => {
      usersMock.mockImplementation((/** @type {any} */ params) => (params.size === 200
        ? Promise.reject(new Error('network'))
        : Promise.resolve(pageOf(listRows))))
      await openOrgTab()
      await rowAt(0).trigger('click')
      await toolButton('选中本部门全部').trigger('click')
      await flushPromises()
      expect(error).toHaveBeenCalledWith('取人失败了，请重试')
      expect(footerTagTexts()).toEqual(['赵一'])
      expect(toolButton('选中本部门全部').classes()).not.toContain('is-busy')
    })

    it('取齐之前浮层关掉了: 不动草稿、不发值', async () => {
      const release = holdBulk([PEOPLE[1], PEOPLE[2]])
      await openOrgTab()
      await toolButton('选中本部门全部').trigger('click')
      // 取人还没回来就关掉浮层(等于放弃草稿), 再打开时草稿从已选的值重新开始
      await wrapper.find('.pop-reference').trigger('click')
      await flushPromises()
      release()
      await flushPromises()
      // 浮层已经关了: 草稿不动, 也不提示「已选中」
      expect(success).not.toHaveBeenCalled()
      await openPicker()
      expect(wrapper.find('.pp-footer-count').text()).toBe('已选 0')
      expect(wrapper.emitted('update:modelValue')).toBeUndefined()
    })

    it('连点不重复发请求: 取人没回来之前这几个操作都是灰的', async () => {
      const release = holdBulk([PEOPLE[0]])
      await openOrgTab({ selectAll: true })
      await toolButton('选中本部门全部').trigger('click')
      await flushPromises()
      expect(toolButton('选中本部门全部').classes()).toContain('is-busy')
      expect(toolButton('取消本部门全部').classes()).toContain('is-busy')
      expect(findButton(wrapper, '全选').classes()).toContain('is-busy')
      // 只是变灰, 不是 disabled: 按钮一被禁用, 浏览器会把焦点从它上面拿走, 组件会以为焦点走出了控件而关掉浮层
      // (jsdom 里禁用不会让焦点离开, 这条在 jsdom 里看不出来, 真实浏览器里的核对见运行记录)
      expect(toolButton('选中本部门全部').attributes('disabled')).toBeUndefined()
      expect(findButton(wrapper, '全选').attributes('disabled')).toBeUndefined()
      // 取人没回来之前再点: setBulk 自己挡住, 不会再发请求
      await toolButton('选中本部门全部').trigger('click')
      await toolButton('取消本部门全部').trigger('click')
      await findButton(wrapper, '全选').trigger('click')
      await flushPromises()
      expect(bulkCalls()).toHaveLength(1)
      release()
      await flushPromises()
      expect(wrapper.find('.pp-footer-count').text()).toBe('已选 1')
      expect(toolButton('选中本部门全部').classes()).not.toContain('is-busy')
    })

    it('开了 selectAll: 底部多一个「全选」, 把全部候选(不分页签、不看搜索框里的字)加进草稿', async () => {
      serveByDept({})
      await openOrgTab({ selectAll: true })
      await wrapper.find('.pop-body input').setValue('赵')
      await flushPromises()
      expect(findButton(wrapper, '全选')).toBeTruthy()
      await findButton(wrapper, '全选').trigger('click')
      await flushPromises()
      // 全部 4 个人, 一页最多给 2 个, 取了两页; 不限部门、不带搜索框里的字
      expect(bulkCalls()).toEqual([
        expect.objectContaining({ tab: 'all', current: 1, size: 200 }),
        expect.objectContaining({ tab: 'all', current: 2, size: 200 }),
      ])
      expect(bulkCalls().every((/** @type {any} */ p) => p.deptId === undefined && p.keyword === undefined)).toBe(true)
      expect(footerTagTexts()).toEqual(['赵一', '钱二', '孙三', '周五'])
      expect(wrapper.find('.pp-footer-count').text()).toBe('已选 4')
    })

    it('全选受上限约束', async () => {
      serveByDept({})
      await openOrgTab({ selectAll: true, max: 2 })
      await findButton(wrapper, '全选').trigger('click')
      await flushPromises()
      expect(footerTagTexts()).toEqual(['赵一', '钱二'])
      expect(warning).toHaveBeenCalledWith('最多只能选择 2 个')
    })
  })

  describe('尺寸', () => {
    it('小号触发框真的 24 高(组件库的小号输入框就是 24); 默认、大号的内容也不会把框撑得比标称的高', () => {
      // 按样式规则算: 内容行高 + 上下边框 + 上下内边距。真实浏览器里量出来的数见运行记录
      const source = readFileSync('src/components/PersonPicker.vue', 'utf-8')
      /** 某条规则里的一项声明, 按空白拆开后逐个取数值(像素) */
      const px = (/** @type {string} */ selector, /** @type {string} */ name) => {
        const start = source.indexOf(selector + ' {')
        if (start < 0) throw new Error(`样式里找不到 ${selector}`)
        // 声明可能跟选择器写在同一行, 从大括号后面开始取
        const open = source.indexOf('{', start)
        let rule = ''
        for (const d of source.slice(open + 1, source.indexOf('}', open)).split(';')) {
          if (d.trim().startsWith(name + ':')) rule = d.trim()
        }
        if (!rule) throw new Error(`${selector} 里找不到 ${name}`)
        const values = rule.slice(name.length + 1).trim().split(/\s+/)
        const out = /** @type {number[]} */ ([])
        for (const v of values) out.push(parseFloat(v))
        return out
      }
      /** 这一号触发框的内容要占多高 */
      const contentHeight = (/** @type {string} */ selector) => {
        const pad = px(selector, 'padding')
        return px('.pp-trigger', 'line-height')[0] + px('.pp-trigger', 'border')[0] * 2 + pad[0] + pad[2]
      }
      expect(px('.pp-trigger--small', 'min-height')[0]).toBe(24)
      expect(contentHeight('.pp-trigger--small')).toBe(24)
      for (const selector of ['.pp-trigger', '.pp-trigger--large']) {
        expect(contentHeight(selector)).toBeLessThanOrEqual(px(selector, 'min-height')[0])
      }
    })
  })

  describe('清空、禁用、分页', () => {
    it('清空按钮: 有值才显示, 点了发空值(单选 null / 多选 []), 不记「最近」, 也不会把浮层点开', async () => {
      await mountPicker({ clearable: true })
      expect(wrapper.find('.pp-clear').exists()).toBe(false)
      await wrapper.setProps({ modelValue: 12 })
      await flushPromises()
      expect(wrapper.find('.pp-clear').exists()).toBe(true)

      await wrapper.find('.pp-clear').trigger('click')
      expect(wrapper.emitted('update:modelValue')).toEqual([[null]])
      expect(wrapper.emitted('change')).toEqual([[null]])
      expect(recentMock).not.toHaveBeenCalled()
      expect(isOpen()).toBe(false)
    })

    it('禁用: 用的是原生按钮的禁用, 鼠标和键盘都打不开, 也不发请求', async () => {
      await mountPicker({ disabled: true })
      const trigger = wrapper.find('.pp-trigger')
      expect(trigger.attributes('disabled')).toBeDefined()
      // 原生按钮禁用后不会派发点击和按键(替身的参照物包在外面, 那一层仍会被点到, 所以组件自己还要拦一道)
      await wrapper.find('.pop-reference').trigger('click')
      await trigger.trigger('keydown', { key: 'ArrowDown' })
      await flushPromises()
      expect(isOpen()).toBe(false)
      expect(contextMock).not.toHaveBeenCalled()
    })

    it('人多时分页: 有下一页显示「加载更多」, 点了取下一页并接在后面', async () => {
      hasMore = true
      await mountPicker()
      await openPicker()
      expect(wrapper.find('.pp-more').text()).toBe('加载更多')

      hasMore = false
      await wrapper.find('.pp-more').trigger('click')
      await flushPromises()
      expect(usersMock).toHaveBeenLastCalledWith(expect.objectContaining({ current: 2 }))
      expect(rowNames()).toEqual(['赵一', '钱二', '孙三', '周五', '赵一', '钱二', '孙三', '周五'])
      expect(wrapper.find('.pp-more').exists()).toBe(false)
    })
  })
})
