import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { PickerStub, pickerStubs, pick } from '@/test-helpers/picker-stubs'

// 【2026-12-29 按模块看板】统计分析 = 按模块命名的看板集合（客户/文件/四项激励/法布施/人员/学分/公海/审批/任务/提醒），
// 每个看板按对应模块查看权限显隐与取数。钉的是：命名/数目/权限过滤/默认首个可见看板/切换懒加载/部门筛选接线。

const state = vi.hoisted(() => ({
  store: { hasPermission: vi.fn() },
  push: vi.fn(),
  api: {
    getAnalysis: vi.fn(),
    getFileDashboard: vi.fn(),
    getPersonnelDashboard: vi.fn(),
    getScoreRanking: vi.fn(),
    getScoreRankingStats: vi.fn(),
    getScopeDepts: vi.fn(),
    getCategoryStats: vi.fn(),
    getScoreboard: vi.fn(),
    getFabushiDashboard: vi.fn(),
    getSeaStatistics: vi.fn(),
    getApprovalStatistics: vi.fn(),
    getTaskStatistics: vi.fn(),
    getPendingCount: vi.fn(),
    getExpiringList: vi.fn(),
  },
}))

vi.mock('@/store/user', () => ({ useUserStore: () => state.store }))
vi.mock('vue-router', () => ({ useRouter: () => ({ push: state.push }) }))
vi.mock('@/composables/useLiveRefresh', () => ({ useLiveRefresh: vi.fn() }))
vi.mock('@/api/statistics', () => ({
  getAnalysis: state.api.getAnalysis,
  getFileDashboard: state.api.getFileDashboard,
  getPersonnelDashboard: state.api.getPersonnelDashboard,
}))
vi.mock('@/api/score', () => ({
  getScoreRanking: state.api.getScoreRanking,
  getScoreRankingStats: state.api.getScoreRankingStats,
}))
vi.mock('@/api/system', () => ({ getScopeDepts: state.api.getScopeDepts }))
vi.mock('@/api/incentive', () => ({
  getCategoryStats: state.api.getCategoryStats,
  getScoreboard: state.api.getScoreboard,
}))
vi.mock('@/api/fabushi', () => ({ getFabushiDashboard: state.api.getFabushiDashboard }))
vi.mock('@/api/sea', () => ({ getSeaStatistics: state.api.getSeaStatistics }))
vi.mock('@/api/approval', () => ({ getApprovalStatistics: state.api.getApprovalStatistics }))
vi.mock('@/api/task', () => ({ getTaskStatistics: state.api.getTaskStatistics }))
vi.mock('@/api/reminder', () => ({
  getPendingCount: state.api.getPendingCount,
  getExpiringList: state.api.getExpiringList,
}))

import StatisticsIndex from './index.vue'

const stubs = {
  ...pickerStubs,
  'el-tree-select': PickerStub,
  'el-button': { props: ['disabled', 'size', 'type'], template: '<button class="btn-stub"><slot /></button>' },
  'el-icon': { template: '<i><slot /></i>' },
}

const DEPTS = [{ id: 11, deptName: '部门A', children: [{ id: 12, deptName: '办事处B' }] }]
const ALL_PERMS = [
  'statistics:view', 'customer:view', 'file:view', 'incentive:stats:view', 'incentive:rank:view',
  'fabushi:stats:view', 'system:user:view', 'score:view', 'sea:view', 'approval:view', 'task:view', 'reminder:view'
]

const findTree = (wrapper) => wrapper.findAllComponents(PickerStub)
  .find((w) => w.attributes('data-placeholder') === '选择部门（含全部子部门）')
const tabLabels = (wrapper) => wrapper.findAll('.dash-tab').map((b) => b.text())
const clickTab = async (wrapper, label) => {
  const btn = wrapper.findAll('.dash-tab').find((b) => b.text() === label)
  await btn.trigger('click')
  await flushPromises()
}

async function openPage() {
  const wrapper = mount(StatisticsIndex, { global: { stubs, directives: { loading: {} } } })
  await flushPromises()
  return wrapper
}

describe('statistics/index.vue 按模块命名看板', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    state.store.hasPermission.mockImplementation((p) => p === 'customer:view' || p === 'file:view')
    state.api.getAnalysis.mockResolvedValue({ data: {} })
    state.api.getFileDashboard.mockResolvedValue({ data: {} })
    state.api.getPersonnelDashboard.mockResolvedValue({ data: {} })
    state.api.getScoreRanking.mockResolvedValue({ data: [] })
    state.api.getScoreRankingStats.mockResolvedValue({ data: {} })
    state.api.getScopeDepts.mockResolvedValue({ data: DEPTS })
    state.api.getCategoryStats.mockResolvedValue({ data: {} })
    state.api.getScoreboard.mockResolvedValue({ data: [] })
    state.api.getFabushiDashboard.mockResolvedValue({ data: {} })
    state.api.getSeaStatistics.mockResolvedValue({ data: {} })
    state.api.getApprovalStatistics.mockResolvedValue({ data: {} })
    state.api.getTaskStatistics.mockResolvedValue({ data: {} })
    state.api.getPendingCount.mockResolvedValue({ data: 0 })
    state.api.getExpiringList.mockResolvedValue({ data: { records: [] } })
  })

  it('客户/文件权限: 只出现对应看板标签，默认客户看板并接线部门树；切文件看板才请求文件看板接口', async () => {
    const wrapper = await openPage()
    expect(tabLabels(wrapper)).toEqual(['客户看板', '文件看板'])
    expect(state.api.getScopeDepts).toHaveBeenCalledWith({ module: 'customer' })
    expect(state.api.getAnalysis).toHaveBeenCalledTimes(1)
    expect(state.api.getFileDashboard).not.toHaveBeenCalled()
    expect(state.api.getPersonnelDashboard).not.toHaveBeenCalled()
    const tree = findTree(wrapper)
    expect(tree).toBeTruthy()
    expect(tree.attributes('data-value')).toBe('null')
    expect(wrapper.text()).toContain('月度新增客户')

    await clickTab(wrapper, '文件看板')
    expect(state.api.getFileDashboard).toHaveBeenCalledTimes(1)
    expect(state.api.getFileDashboard.mock.calls[0][0]).toMatchObject({ deptId: null, officeId: null })
    expect(wrapper.text()).toContain('月度文件上传')
    expect(wrapper.text()).not.toContain('月度新增客户')
    wrapper.unmount()

    // 树接口失败不阻断看板
    state.api.getScopeDepts.mockRejectedValueOnce(new Error('500'))
    const wrapper2 = await openPage()
    expect(findTree(wrapper2)).toBeTruthy()
    wrapper2.unmount()
  })

  it('选部门后触发查询: 客户看板请求带上所选部门', async () => {
    const wrapper = await openPage()
    const tree = findTree(wrapper)
    pick(tree, 11)
    tree.vm.$emit('change', 11)
    await flushPromises()
    expect(tree.attributes('data-value')).toBe('11')
    expect(state.api.getAnalysis).toHaveBeenCalledTimes(2)
    expect(state.api.getAnalysis.mock.lastCall[0]).toMatchObject({ deptId: 11, officeId: null })
    wrapper.unmount()
  })

  it('无任何看板权限: 页面给空态提示，不请求任何接口', async () => {
    state.store.hasPermission.mockReturnValue(false)
    const wrapper = await openPage()
    expect(wrapper.text()).toContain('当前账号未开通任何统计看板的查看权限')
    expect(wrapper.findAll('.dash-tab')).toHaveLength(0)
    expect(state.api.getAnalysis).not.toHaveBeenCalled()
    expect(state.api.getFileDashboard).not.toHaveBeenCalled()
    expect(state.api.getScopeDepts).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('全部权限: 10 个按模块命名的看板齐全，且各看板按需懒加载对应模块接口', async () => {
    state.store.hasPermission.mockReturnValue(true)
    const wrapper = await openPage()
    expect(tabLabels(wrapper)).toEqual([
      '客户看板', '文件看板', '四项激励看板', '法布施看板', '人员看板',
      '学分看板', '公海看板', '审批看板', '任务看板', '提醒看板'
    ])
    // 默认客户看板，其余模块接口尚未请求
    expect(state.api.getAnalysis).toHaveBeenCalledTimes(1)
    expect(state.api.getFabushiDashboard).not.toHaveBeenCalled()

    await clickTab(wrapper, '四项激励看板')
    expect(state.api.getScoreboard).toHaveBeenCalledTimes(1)
    expect(state.api.getCategoryStats).toHaveBeenCalledTimes(1)
    expect(wrapper.text()).toContain('四项激励看板')

    await clickTab(wrapper, '法布施看板')
    expect(state.api.getFabushiDashboard).toHaveBeenCalledWith('week')
    expect(wrapper.text()).toContain('法布施看板')

    await clickTab(wrapper, '人员看板')
    expect(state.api.getPersonnelDashboard).toHaveBeenCalledTimes(1)
    expect(wrapper.text()).toContain('人员看板')

    await clickTab(wrapper, '学分看板')
    expect(state.api.getScoreRankingStats).toHaveBeenCalledTimes(1)
    expect(state.api.getScoreRanking).toHaveBeenCalledTimes(1)
    expect(wrapper.text()).toContain('学分看板')

    await clickTab(wrapper, '公海看板')
    expect(state.api.getSeaStatistics).toHaveBeenCalledTimes(1)
    await clickTab(wrapper, '审批看板')
    expect(state.api.getApprovalStatistics).toHaveBeenCalledTimes(1)
    await clickTab(wrapper, '任务看板')
    expect(state.api.getTaskStatistics).toHaveBeenCalledTimes(1)
    await clickTab(wrapper, '提醒看板')
    expect(state.api.getPendingCount).toHaveBeenCalledTimes(1)
    expect(state.api.getExpiringList).toHaveBeenCalledTimes(1)
    wrapper.unmount()
  })

  it('只有文件查看权: 默认文件看板，只请求文件看板与通用部门树，不请求客户看板接口', async () => {
    state.store.hasPermission.mockImplementation((p) => p === 'file:view')
    const wrapper = await openPage()
    expect(tabLabels(wrapper)).toEqual(['文件看板'])
    expect(state.api.getFileDashboard).toHaveBeenCalledTimes(1)
    expect(state.api.getScopeDepts).toHaveBeenCalledWith({})
    expect(state.api.getAnalysis).not.toHaveBeenCalled()
    const text = wrapper.text()
    expect(text).toContain('月度文件上传')
    expect(text).not.toContain('月度新增客户')
    expect(text).not.toContain('客户总数')
    wrapper.unmount()
  })

  it('只有学分查看权: 默认学分看板，不请求客户/文件/部门树接口', async () => {
    state.store.hasPermission.mockImplementation((p) => p === 'score:view')
    const wrapper = await openPage()
    expect(tabLabels(wrapper)).toEqual(['学分看板'])
    expect(state.api.getAnalysis).not.toHaveBeenCalled()
    expect(state.api.getFileDashboard).not.toHaveBeenCalled()
    expect(state.api.getScopeDepts).not.toHaveBeenCalled()
    expect(state.api.getScoreRanking).toHaveBeenCalledTimes(1)
    expect(wrapper.text()).toContain('学分 · 个人排行 Top5')
    wrapper.unmount()
  })

  it('无 score:view / fabushi:stats:view 时不出现对应看板标签也不发请求', async () => {
    const wrapper = await openPage()
    expect(tabLabels(wrapper)).not.toContain('学分看板')
    expect(tabLabels(wrapper)).not.toContain('法布施看板')
    expect(tabLabels(wrapper)).not.toContain('人员看板')
    expect(state.api.getScoreRanking).not.toHaveBeenCalled()
    expect(state.api.getFabushiDashboard).not.toHaveBeenCalled()
    expect(state.api.getPersonnelDashboard).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('只有激励 rank 权限（无 stats）: 出现四项激励看板，只请求排行不请求统计表', async () => {
    state.store.hasPermission.mockImplementation((p) => p === 'incentive:rank:view')
    const wrapper = await openPage()
    expect(tabLabels(wrapper)).toEqual(['四项激励看板'])
    expect(state.api.getScoreboard).toHaveBeenCalledTimes(1)
    expect(state.api.getCategoryStats).not.toHaveBeenCalled()
    wrapper.unmount()
  })
})
