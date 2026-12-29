import { describe, it, expect, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'

/**
 * 【2026-11-03 统一权限中心 + 2026-11-10 骨架 v3】页面最小契约:
 * - 单层六域导航(授权配置: 功能与范围/激励授权/公海池/文件权限 + 核对与审计: 生效预览/变更审计), 子组件打桩(各自有独立 spec)
 * - 生效预览: 选人 → 消费 /system/perm-center/preview → 人话渲染(范围行/公海池/激励开关)
 * - 变更审计: 消费 /system/rule-versions 分页表
 */
vi.mock('@/api/system', () => ({
  getRoleList: vi.fn().mockResolvedValue({ data: [] }),
  getUserList: vi.fn().mockResolvedValue({ data: { records: [
    { id: 87, username: 'wf1103', realName: '测试用户' }
  ] } }),
  getPermCenterPreview: vi.fn().mockResolvedValue({ data: {
    user: { userId: 87, username: 'wf1103', realName: '测试用户', roleCodes: ['06'], dataScope: 'region', admin: false },
    permissions: ['customer:view', 'customer:finance:edit'],
    scopes: [
      { module: 'customer', action: 'view', label: '客户·查看', scope: 'region', anchor: 'ORG', visibleUserCount: 38, visibleDeptCount: 5, visibleCustomerCount: 214 },
      { module: 'customer', action: 'finance_edit', label: '开票回款·编辑', scope: 'self', anchor: 'OWNER', visibleUserCount: 1 }
    ],
    seaPools: [{ poolId: 1, poolName: '内蒙池', status: 1, view: true, edit: true, delete: false, claim: false }],
    incentive: { canViewShared: true, canViewAll: false, canEdit: false, canDelete: false }
  } }),
  getRuleVersions: vi.fn().mockResolvedValue({ data: { total: 1, records: [
    { createdAt: '2026-11-03T10:00:00', ruleKey: 'perm_scope:ROLE:06:customer:view', oldValue: 'self/OWNER', newValue: 'region/ORG', operatorName: 'admin' }
  ] } }),
}))
vi.mock('@/api/sea', () => ({
  getSeaConfigs: vi.fn().mockResolvedValue({ data: [] }),
  getOrgTree: vi.fn().mockResolvedValue({ data: [] }),
  createSeaConfig: vi.fn(), updateSeaConfig: vi.fn(), deleteSeaConfig: vi.fn(),
}))
// 【2026-11-09 页签合并】文件权限并入专项权限大页签, FileSpaceDefaults 随 special 面板挂载
vi.mock('@/api/file', () => ({
  getFolderTypeDefaults: vi.fn().mockResolvedValue({ data: [] }),
  saveFolderTypeDefault: vi.fn(),
  removeFolderTypeDefault: vi.fn(),
  renewFolderTypeDefault: vi.fn(),
  getAclRoles: vi.fn().mockResolvedValue({ data: [] }),
  getFolderTree: vi.fn().mockResolvedValue({ data: [] }),
}))
// 【INCENTIVE-SECOND-GATE-DELTA-20261216】激励授权域的列表 / 撤销走 request 直连(/incentive/permission/list、/{id})
vi.mock('@/utils/request', () => ({
  default: {
    get: vi.fn().mockResolvedValue({ data: [] }),
    delete: vi.fn().mockResolvedValue({}),
  },
}))

import PermCenter from './PermCenter.vue'
import ElementPlus from 'element-plus'
import { useUserStore } from '@/store/user'
import { getUserList as getUserListMock, getPermCenterPreview as getPermCenterPreviewMock } from '@/api/system'
import request from '@/utils/request'
import { PICKER_PAGE_SIZE } from '@/utils/pagination'

/** @type {import('vitest').Mock} */
const getUserList = /** @type {any} */ (getUserListMock)
/** @type {any} */
const requestMock = /** @type {any} */ (request)

// 【T6 2026-11-12】mount 前注入权限集(pane 门控=system:menu:view/sea:config:view/file:acl:manage);
// 默认给三码=既有"六域齐备"用例语义不变
const PANE_CODES = ['system:menu:view', 'sea:config:view', 'file:acl:manage', 'system:role:grant']
const mountCenter = (permissions = PANE_CODES) => {
  const pinia = createPinia()
  setActivePinia(pinia)
  useUserStore().permissions = new Set(permissions)
  return mount(PermCenter, {
    global: {
      plugins: [ElementPlus, pinia],
      // 子面板各挂各的 API, 本 spec 只钉权限中心壳与预览/审计流, 子组件整体打桩
      stubs: { PermScopeManager: true, SeaConfigManager: true, PermGrantDialog: true },
    },
  })
}
/** 点开「激励授权」域(惰性挂载: 点了才渲染) */
const openIncentivePane = async (wrapper) => {
  const nav = wrapper.findAll('.pc-nav-item').find(w => w.text().includes('激励授权'))
  await nav.trigger('click')
  await flushPromises()
}
const buttonTexts = (wrapper) => wrapper.findAll('button').map(b => b.text())

describe('权限中心(2026-11-03 门面统一)', () => {
  it('【2026-11-10 骨架 v3 / PERM-CENTER-UNIFY-DELTA-20261228】单层导航齐备(授权配置5域: 含权限目录元数据 CRUD + 核对审计2域), 无二级分段', () => {
    const wrapper = mountCenter()
    const text = wrapper.text()
    const items = wrapper.findAll('.pc-nav-item').map(w => w.text())
    expect(items).toEqual(['功能与范围', '权限目录', '激励授权', '公海池', '文件权限', '生效预览', '变更审计'])
    expect(text).toContain('授权配置')
    expect(text).toContain('核对与审计')
    // 收口提示: 唯一配置入口
    expect(text).toContain('唯一配置入口')
    // 两级 chip 骨架不得复活
    expect(wrapper.findAll('.pc-chipbar')).toHaveLength(0)
    expect(wrapper.findAll('.pc-subchip')).toHaveLength(0)
  })

  it('【2026-11-10 骨架 v3】各域独立直达: 文件/公海/激励 pane 懒挂载', async () => {
    const wrapper = mountCenter()
    // 文件权限域 → 空间授权矩阵 + 激励指引指向左侧导航
    const fileNav = wrapper.findAll('.pc-nav-item').find(w => w.text().includes('文件权限'))
    await fileNav.trigger('click')
    await flushPromises()
    let text = wrapper.text()
    expect(text).toContain('文件权限')
    expect(text).toContain('组织矩阵')
    // 公海池域
    const seaNav = wrapper.findAll('.pc-nav-item').find(w => w.text().includes('公海池'))
    await seaNav.trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('公海池名单')
    // 激励域
    const incNav = wrapper.findAll('.pc-nav-item').find(w => w.text().includes('激励授权'))
    await incNav.trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('激励专项授权')
  })

  it('生效预览: 选人后渲染引擎算出的范围表/公海判定/激励开关', async () => {
    const wrapper = mountCenter()
    // lazy 页签: 先激活"生效预览"再驱动预览流
    const tab = wrapper.findAll('.pc-nav-item').find(w => w.text().includes('生效预览'))
    await tab.trigger('click')
    await flushPromises()
    const vm = wrapper.vm
    vm.previewUserId = 87
    await vm.loadPreview()
    await flushPromises()
    const text = wrapper.text()
    expect(text).toContain('客户·查看')
    expect(text).toContain('region')
    expect(text).toContain('按组织')
    expect(text).toContain('38 人')
    expect(text).toContain('214 户')
    expect(text).toContain('开票回款·编辑')
    expect(text).toContain('内蒙池')
    expect(text).toContain('查看分享: 开')
    expect(text).toContain('查看全部: 关')
  })

  it('生效预览: 统一文件授权表行渲染 DENY/范围/私人空间已失效', async () => {
    /** @type {import('vitest').Mock} */ const previewMock = /** @type {any} */ (getPermCenterPreviewMock)
    previewMock.mockResolvedValueOnce({ data: {
      user: { userId: 87, username: 'wf1103', realName: '测试用户', roleCodes: ['06'], admin: false },
      permissions: [], scopes: [], seaPools: [],
      incentive: { canViewShared: true, canViewAll: false, canEdit: false, canDelete: false },
      fileGrants: [
        { id: 1, objectType: 'SPACE', spaceType: 'public', action: 'view', effect: 'ALLOW', scopeMode: 'ANY', subjectName: '测试用户', expired: false, ineffective: false },
        { id: 2, objectType: 'FOLDER', folderId: 30, action: 'download', effect: 'DENY', scopeMode: 'SUBTREE', scopeOrgId: 10, subjectName: '测试用户', expired: false, ineffective: false },
        { id: 3, objectType: 'SPACE', spaceType: 'private', action: 'delete', effect: 'ALLOW', scopeMode: 'ANY', subjectName: '测试用户', expired: false, ineffective: true },
      ],
    } })
    const wrapper = mountCenter()
    const tab = wrapper.findAll('.pc-nav-item').find(w => w.text().includes('生效预览'))
    await tab.trigger('click')
    await flushPromises()
    const vm = wrapper.vm
    vm.previewUserId = 87
    await vm.loadPreview()
    await flushPromises()
    const text = wrapper.text()
    expect(text).toContain('测试用户·public空间·view·不限')
    expect(text).toContain('测试用户·文件夹·DENY:download·组织子树#10')
    expect(text).toContain('⛔已失效 测试用户·private空间·delete·不限')
  })

  it('变更审计: 消费 rule-versions 分页表(范围配置变更入册)', async () => {
    const wrapper = mountCenter()
    const tab = wrapper.findAll('.pc-nav-item').find(w => w.text().includes('变更审计'))
    await tab.trigger('click')
    await flushPromises()
    await wrapper.vm.loadAudit()
    await flushPromises()
    expect(wrapper.text()).toContain('perm_scope:ROLE:06:customer:view')
    expect(wrapper.text()).toContain('self/OWNER')
    expect(wrapper.text()).toContain('region/ORG')
    expect(wrapper.text()).toContain('admin')
  })

  it('【T6】配置域 pane 按接口码门控: 无码藏入口+默认域回退预览', () => {
    const wrapper = mountCenter(['customer:view']) // 无三码
    const items = wrapper.findAll('.pc-nav-item').map(w => w.text())
    expect(items).toEqual(['激励授权', '生效预览', '变更审计'])
    // scope 不可用 → 默认激活"生效预览"(以 DOM 激活态断言, 不触 vm 属性访问类型面)
    const active = wrapper.find('.pc-nav-item.active')
    expect(active.text()).toBe('生效预览')
  })

  it('【T6】勾了接口码即见对应配置面: sea:config:view 点亮公海池', () => {
    const wrapper = mountCenter(['sea:config:view'])
    const items = wrapper.findAll('.pc-nav-item').map(w => w.text())
    expect(items).toEqual(['激励授权', '公海池', '生效预览', '变更审计'])
  })

  it('【FILTER-OPTIONS-DELTA-20261207】生效预览选人: 首屏一次取全(页长=PICKER_PAGE_SIZE), 不用逐个搜索才找得到人', async () => {
    const wrapper = mountCenter()
    const tab = wrapper.findAll('.pc-nav-item').find(w => w.text().includes('生效预览'))
    await tab.trigger('click')
    await flushPromises()
    const vm = /** @type {any} */ (wrapper.vm)
    // 带关键字发起: 这一处的调用参数在全页里唯一(文件权限面板等处另有一次不带 keyword 的取人)
    await vm.searchPreviewUsers('张')
    expect(getUserList).toHaveBeenCalledWith({ current: 1, size: PICKER_PAGE_SIZE, keyword: '张' })
  })

  // 【INCENTIVE-SECOND-GATE-DELTA-20261216】「添加授权」「撤销」认「激励专项授权」(后端 grant / revoke 同码);
  // 原来认「系统配置编辑」——销售总监持那个码, 等于可以给自己开「查看全部 + 编辑 + 删除」
  it('【INCENTIVE-SECOND-GATE】只有「系统配置查看 + 编辑」: 激励授权域打得开, 但没有「添加授权」「撤销」', async () => {
    requestMock.get.mockResolvedValueOnce({ data: [
      { id: 87, userId: 87, username: 'wf1103', realName: '测试用户', canViewShared: 1, canViewAll: 1, canEdit: 0, canDelete: 0 },
    ] })
    const wrapper = mountCenter(['system:config:view', 'system:config:edit'])
    await openIncentivePane(wrapper)
    expect(wrapper.text()).toContain('激励专项授权')
    expect(wrapper.text()).toContain('测试用户')
    expect(buttonTexts(wrapper)).not.toContain('添加授权')
    expect(buttonTexts(wrapper)).not.toContain('撤销')
  })

  it('【INCENTIVE-SECOND-GATE】有「激励专项授权」: 「添加授权」在, 有授权的人那一行有「撤销」', async () => {
    requestMock.get.mockResolvedValueOnce({ data: [
      { id: 87, userId: 87, username: 'wf1103', realName: '测试用户', canViewShared: 1, canViewAll: 1, canEdit: 0, canDelete: 0 },
    ] })
    const wrapper = mountCenter(['system:config:view', 'incentive:grant:manage'])
    await openIncentivePane(wrapper)
    expect(buttonTexts(wrapper)).toContain('添加授权')
    expect(buttonTexts(wrapper)).toContain('撤销')
    expect(wrapper.text()).toContain('测试用户')
  })

  it('【INCENTIVE-SECOND-GATE】「添加授权」不再看「系统配置编辑」也不看「激励查看」: 两个码都给了还是没有', async () => {
    const wrapper = mountCenter(['incentive:view', 'system:config:edit'])
    await openIncentivePane(wrapper)
    expect(buttonTexts(wrapper)).not.toContain('添加授权')
    expect(buttonTexts(wrapper)).not.toContain('撤销')
  })
})
