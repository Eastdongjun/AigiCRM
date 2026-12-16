// 【CUSTOMER-LOG-TASK-TX-DELTA-20261216 · DEC-AIGICRM-036】客户详情「跟进日志」页签的「生成下一步任务」：
// 勾了 → 日志和任务交给 submitLog 一次带走（后端同一事务）；失败 → 表单内容都在，重试不会重复写日志；
// 没勾 → 只写日志。原来这里是两次请求：先写日志，成功了再另发一次建任务——第二步失败被吞掉，日志已经入库、输入框已经清空。
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { reactive, ref } from 'vue'
import ElementPlus from 'element-plus'
import LogsTab from './LogsTab.vue'

// 响应式的：页面里 canCreateTask 是按权限码算出来的，权限一变界面要跟着变（真实应用里 store 的权限集也是响应式的）
const mockPermCodes = reactive(new Set(['task:manage']))
vi.mock('@/store/user', () => ({ useUserStore: () => ({ hasPermission: (code) => mockPermCodes.has(code) }) }))
import { CustomerDetailKey } from '@/composables/useCustomerDetail'

function mountLogsTab({ submitLog = vi.fn().mockResolvedValue(true) } = {}) {
  const newLog = ref('')
  const wrapper = mount(LogsTab, {
    global: {
      plugins: [ElementPlus],
      // 图标在应用里是全局注册的（main.js），这里替身掉，免得一串「解析不了组件」的警告盖住真正的输出
      stubs: { Promotion: true },
      provide: {
        [CustomerDetailKey]: {
          readonly: ref(false),
          newLog,
          logs: ref([]),
          submitLog,
        },
      },
    },
  })
  return { wrapper, newLog, submitLog }
}

const buttonByText = (wrapper, text) => wrapper.findAll('button').find(b => b.text().includes(text))

describe('customer/detail/LogsTab.vue 的「生成下一步任务」', () => {
  beforeEach(() => { mockPermCodes.clear(); mockPermCodes.add('task:manage') })

  it('有「任务管理」码才出现勾选框；没有就不出现', async () => {
    const { wrapper, newLog } = mountLogsTab()
    newLog.value = '写了内容'
    await flushPromises()
    expect(wrapper.text()).toContain('生成下一步任务')

    mockPermCodes.clear()
    const without = mountLogsTab()
    without.newLog.value = '写了内容'
    await flushPromises()
    expect(without.wrapper.text()).not.toContain('生成下一步任务')
  })

  it('勾了：只调一次 submitLog，任务标题和计划时间跟它一起走', async () => {
    const { wrapper, newLog, submitLog } = mountLogsTab()
    newLog.value = '已沟通'
    await flushPromises()
    await wrapper.find('input[type="checkbox"]').setValue(true)
    await flushPromises()
    await wrapper.find('input[placeholder="任务标题(如:提交选型方案)"]').setValue('提交选型方案')
    await buttonByText(wrapper, '记录').trigger('click')
    await flushPromises()

    expect(submitLog).toHaveBeenCalledTimes(1)
    expect(submitLog).toHaveBeenCalledWith({ title: '提交选型方案', dueDate: undefined })
  })

  it('勾了但没填任务标题：不提交、提示一次', async () => {
    const { wrapper, newLog, submitLog } = mountLogsTab()
    newLog.value = '已沟通'
    await flushPromises()
    await wrapper.find('input[type="checkbox"]').setValue(true)
    await buttonByText(wrapper, '记录').trigger('click')
    await flushPromises()

    expect(submitLog).not.toHaveBeenCalled()
    expect(document.body.textContent).toContain('请填写任务标题')
  })

  it('没勾：只写日志，不带任务', async () => {
    const { wrapper, newLog, submitLog } = mountLogsTab()
    newLog.value = '已沟通'
    await flushPromises()
    await buttonByText(wrapper, '记录').trigger('click')
    await flushPromises()

    expect(submitLog).toHaveBeenCalledTimes(1)
    expect(submitLog).toHaveBeenCalledWith(undefined)
  })

  it('后端拒了（比如计划时间早于今天）：内容、任务标题都还在表单里，任务那几项不清空', async () => {
    const submitLog = vi.fn().mockResolvedValue(false)
    const { wrapper, newLog } = mountLogsTab({ submitLog })
    newLog.value = '已沟通'
    await flushPromises()
    await wrapper.find('input[type="checkbox"]').setValue(true)
    await flushPromises()
    await wrapper.find('input[placeholder="任务标题(如:提交选型方案)"]').setValue('提交选型方案')
    await buttonByText(wrapper, '记录').trigger('click')
    await flushPromises()

    expect(submitLog).toHaveBeenCalledTimes(1)
    expect(newLog.value).toBe('已沟通')
    const taskTitleInput = /** @type {HTMLInputElement} */ (wrapper.find('input[placeholder="任务标题(如:提交选型方案)"]').element)
    expect(taskTitleInput.value).toBe('提交选型方案')
  })

  it('计划时间能选今天（后端只拒「早于今天」，小程序的选择器也是从今天起）', async () => {
    const { wrapper, newLog } = mountLogsTab()
    newLog.value = '写了内容'
    await flushPromises()
    await wrapper.find('input[type="checkbox"]').setValue(true)
    await flushPromises()
    const picker = wrapper.findComponent({ name: 'ElDatePicker' })
    expect(picker.exists()).toBe(true)
    const disabledDate = /** @type {(d: Date) => boolean} */ (picker.props('disabledDate'))
    const startOfToday = new Date()
    startOfToday.setHours(0, 0, 0, 0)
    const yesterday = new Date(startOfToday)
    yesterday.setDate(yesterday.getDate() - 1)
    expect(disabledDate(startOfToday)).toBe(false)
    expect(disabledDate(yesterday)).toBe(true)
  })

  it('填到一半「任务管理」权限被收回：勾选框消失，提交时不再带任务（不带任务照旧能写）', async () => {
    const { wrapper, newLog, submitLog } = mountLogsTab()
    newLog.value = '已沟通'
    await flushPromises()
    await wrapper.find('input[type="checkbox"]').setValue(true)
    await flushPromises()
    await wrapper.find('input[placeholder="任务标题(如:提交选型方案)"]').setValue('提交选型方案')

    mockPermCodes.clear()
    await flushPromises()
    expect(wrapper.text()).not.toContain('生成下一步任务')

    await buttonByText(wrapper, '记录').trigger('click')
    await flushPromises()
    expect(submitLog).toHaveBeenCalledTimes(1)
    expect(submitLog).toHaveBeenCalledWith(undefined)
  })
})
