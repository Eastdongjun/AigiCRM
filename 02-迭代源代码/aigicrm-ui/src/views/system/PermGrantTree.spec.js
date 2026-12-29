import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import ElementPlus, { ElMessage } from 'element-plus'

vi.mock('@/api/system', () => ({
  getRoleList: vi.fn(),
  getPermCenterTree: vi.fn(),
  getPermCenterSubject: vi.fn(),
  savePermCenterGrant: vi.fn(),
}))
vi.mock('@/api/picker', () => ({
  getPickerUsers: vi.fn().mockResolvedValue({ data: [{ id: 88, realName: '测试甲', username: 'u88' }] }),
}))

import PermGrantTree from './PermGrantTree.vue'
import { getRoleList, getPermCenterTree, getPermCenterSubject, savePermCenterGrant } from '@/api/system'
import { useUserStore } from '@/store/user'

/** @type {any} */ const treeMock = getPermCenterTree
/** @type {any} */ const rolesMock = getRoleList
/** @type {any} */ const subjectMock = getPermCenterSubject
/** @type {any} */ const saveMock = savePermCenterGrant

const TIERS = [
  { value: 'all', label: '全公司（本集团）', anchorOptional: true },
  { value: 'custom', label: '自定义组织', anchorOptional: true },
  { value: 'region', label: '本大区及以下', anchorOptional: true },
  { value: 'team', label: '本人及下级', anchorOptional: false },
  { value: 'self', label: '仅本人', anchorOptional: false },
]

const FILE_MANAGE = ['file:upload', 'file:edit', 'file:share', 'file:folder:manage']

const TREE = [
  {
    module: 'customer', label: '客户管理', menus: [{
      menu: 'customer', label: '客户', items: [
        { code: 'customer:view', label: '客户查看', scopeRequired: true, scopeModel: 'tier', category: 'view' },
        { code: 'customer:export', label: '客户导出', scopeRequired: true, scopeModel: 'tier', scopeFollows: 'customer:view', category: 'export' },
        { code: 'customer:edit', label: '客户编辑', scopeRequired: true, scopeModel: 'tier', category: 'update' },
        { code: 'customer:add', label: '客户新增', scopeRequired: false, category: 'create' },
      ],
    }],
  },
  {
    module: 'file', label: '文件管理', menus: [{
      menu: 'file', label: '文件', items: [
        { code: 'file:acl:manage', label: '文件授权管理', scopeRequired: true, scopeModel: 'tier', adminOnly: true, category: 'manage' },
        { code: 'file:upload', label: '文件上传', scopeRequired: true, scopeModel: 'tier', category: 'upload' },
        { code: 'file:edit', label: '文件编辑', scopeRequired: true, scopeModel: 'tier', category: 'update' },
        { code: 'file:share', label: '文件分享', scopeRequired: true, scopeModel: 'tier', category: 'share' },
        { code: 'file:folder:manage', label: '文件夹管理', scopeRequired: true, scopeModel: 'tier', category: 'manage' },
      ],
    }],
  },
  {
    module: 'sea', label: '公海管理', menus: [{
      menu: 'sea', label: '公海', items: [
        { code: 'sea:view', label: '公海查看', scopeRequired: true, scopeModel: 'pool', category: 'view' },
      ],
    }],
  },
]

const ROLE_SUBJECT = {
  epoch: 12,
  adminSubject: false,
  codes: ['customer:view', 'customer:export', ...FILE_MANAGE],
  grants: [
    { action_code: 'customer:view', scope_type: 'MY_REGION_SUB', anchor: 'ORG' },
    { action_code: 'file:upload', scope_type: 'SELF', anchor: 'OWNER' },
  ],
}

const USER_SUBJECT = {
  epoch: 12,
  adminSubject: false,
  codes: ['customer:view', 'customer:edit'],
  roleCodes: ['customer:view'],
  personalCodes: ['customer:edit'],
  roleGrants: [{ action_code: 'customer:view', scope_type: 'MY_REGION_SUB', anchor: 'ORG' }],
  grants: [
    { action_code: 'customer:view', scope_type: 'SELF', anchor: 'OWNER', grant_kind: 'SCOPE' },
    { action_code: 'customer:edit', scope_type: 'SELF', anchor: 'OWNER', grant_kind: 'ACTION' },
  ],
}

async function mountTree(permissions = ['system:role:grant', 'system:scope:grant', 'system:menu:view']) {
  const pinia = createPinia()
  setActivePinia(pinia)
  const store = useUserStore()
  store.permissions = new Set(permissions)
  store.scopeTiers = TIERS.map((t) => ({ ...t }))
  const wrapper = mount(PermGrantTree, {
    global: { plugins: [ElementPlus, pinia], stubs: { OrgSetPicker: true } },
  })
  await flushPromises()
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
  treeMock.mockResolvedValue({ data: JSON.parse(JSON.stringify(TREE)) })
  rolesMock.mockResolvedValue({ data: [{ roleCode: '06', roleName: '销售' }] })
  subjectMock.mockResolvedValue({ data: JSON.parse(JSON.stringify(ROLE_SUBJECT)) })
  saveMock.mockResolvedValue({ data: { saved: true } })
  vi.spyOn(ElMessage, 'success').mockImplementation(() => {})
  vi.spyOn(ElMessage, 'warning').mockImplementation(() => {})
  vi.spyOn(window, 'confirm').mockReturnValue(true)
})

describe('PermGrantTree 权限中心授权树', () => {
  it('档位下拉取后端 scopeTiers（不写死文案/锚点可选性），并渲染 adminOnly/合并行/视图别名提示', async () => {
    const wrapper = await mountTree()
    const vm = wrapper.vm
    expect(vm.scopeOptions.map((o) => o.label)).toEqual(TIERS.map((t) => t.label))
    expect(vm.anchorOptional('team')).toBe(false)
    expect(vm.anchorOptional('custom')).toBe(true)

    // 非 admin 主体：adminOnly 行禁用；普通行可勾
    expect(vm.isItemDisabled({ code: 'file:acl:manage', adminOnly: true })).toBe(true)
    expect(vm.isItemDisabled({ code: 'customer:view' })).toBe(false)
    // 视图别名提示（当前模块=客户管理；Phase1 起带目标动作中文名 + 码）
    expect(wrapper.text()).toContain('跟随 客户查看（customer:view）的数据范围')

    // 文件管理合并行：4 码全持有 → 勾选；取消代表码同步清 4 码
    expect(vm.isGranted('file:upload')).toBe(true)
    vm.toggle('file:upload', false)
    for (const c of FILE_MANAGE) expect(vm.isGranted(c)).toBe(false)
    vm.toggle('file:upload', true)
    for (const c of FILE_MANAGE) expect(vm.isGranted(c)).toBe(true)

    // 文件模块：adminOnly 标签 + 分母/渲染同口径（5 个动作项去重合并后只渲染 2 行：acl + 合并行）
    const fileMod = wrapper.findAll('.pgt-mod').find((b) => b.text().includes('文件管理'))
    await fileMod.trigger('click')
    expect(wrapper.text()).toContain('仅管理员')
    expect(wrapper.findAll('.pgt-row')).toHaveLength(2)
  })

  it('仅 role:edit（无 scope:grant）可勾选但保存不发 scopes；expectedEpoch 照传', async () => {
    const wrapper = await mountTree(['system:role:edit'])
    const vm = wrapper.vm
    expect(vm.canScopeGrant).toBe(false)
    vm.toggle('customer:edit', true)
    expect(vm.dirtyCount).toBeGreaterThan(0)
    await vm.save()
    await flushPromises()
    expect(saveMock).toHaveBeenCalledTimes(1)
    const payload = saveMock.mock.calls[0][0]
    expect(payload.grants).toContain('customer:edit')
    expect(payload.scopes).toEqual([])
    expect(payload.expectedEpoch).toBe(12)
  })

  it('缺少 epoch 时拒绝保存并提示刷新', async () => {
    const wrapper = await mountTree()
    const vm = wrapper.vm
    vm.epoch = null
    vm.toggle('customer:edit', true)
    await vm.save()
    expect(saveMock).not.toHaveBeenCalled()
    expect(ElMessage.warning).toHaveBeenCalled()
  })

  it('USER 模式：清除个人范围覆盖只进 scopeRemovals，不误删个人 ACTION 授权', async () => {
    subjectMock.mockResolvedValue({ data: JSON.parse(JSON.stringify(USER_SUBJECT)) })
    const wrapper = await mountTree()
    const vm = wrapper.vm
    vm.mode = 'USER'
    vm.userKey = '88'
    await vm.onSubjectChange()
    await flushPromises()
    expect(vm.origScopeOverrides.has('customer:view')).toBe(true)
    expect(vm.origScopeOverrides.has('customer:edit')).toBe(false)
    expect(wrapper.text()).toContain('清除个人范围覆盖')

    vm.clearScopeOverride('customer:view')
    expect(vm.dirtyCount).toBeGreaterThan(0)
    await vm.save()
    await flushPromises()
    const payload = saveMock.mock.calls[0][0]
    expect(payload.subjectType).toBe('USER')
    expect(payload.scopeRemovals).toContain('customer:view')
    expect(payload.revokes).not.toContain('customer:view')
    // 回落到角色基线（region/ORG）后不再发自己的 scopes
    expect(payload.scopes.find((s) => s.actionCode === 'customer:view')).toBeUndefined()
  })

  it('Phase1 范围来源四态：FOLLOW 跟随目标码 / SPECIAL 专项文案+直达面板 / NONE 无数据范围', async () => {
    const scopedTree = [
      {
        module: 'customer', label: '客户管理', menus: [{
          menu: 'customer', label: '客户', items: [
            { code: 'customer:view', label: '客户查看', scopeRequired: true, scopeModel: 'tier', scopeSource: 'TIER', category: 'view' },
            { code: 'contact:view', label: '联系人查看', scopeRequired: false, scopeSource: 'FOLLOW', scopeFollows: 'customer:view', category: 'view' },
            { code: 'customer:add', label: '客户新增', scopeRequired: false, scopeSource: 'NONE', category: 'create' },
          ],
        }],
      },
      {
        module: 'task', label: '任务', menus: [{
          menu: 'task', label: '任务', items: [
            { code: 'task:view', label: '任务查看', scopeRequired: true, scopeModel: 'tier', scopeSource: 'TIER', category: 'view' },
            { code: 'task:manage', label: '任务管理', scopeRequired: false, scopeSource: 'FOLLOW', scopeFollows: 'task:view', category: 'manage' },
          ],
        }],
      },
      {
        module: 'sea', label: '公海管理', menus: [{
          menu: 'sea', label: '公海', items: [
            { code: 'sea:claim', label: '公海捞取', scopeRequired: false, scopeSource: 'POOL', category: 'manage' },
          ],
        }],
      },
      {
        module: 'incentive', label: '四项激励', menus: [{
          menu: 'incentive', label: '四项激励', items: [
            { code: 'incentive:view', label: '四项激励', scopeRequired: false, scopeSource: 'GRANT', scopeModel: 'grant', category: 'view' },
          ],
        }],
      },
    ]
    treeMock.mockResolvedValue({ data: scopedTree })
    const wrapper = await mountTree()
    const vm = wrapper.vm
    // 客户模块默认：contact:view 虽未勾选也显示跟随；customer:add NONE 显示无数据范围（带 tooltip）
    expect(wrapper.text()).toContain('跟随 客户查看（customer:view）的数据范围')
    expect(wrapper.text()).toContain('—（无数据范围）')
    const noneSpan = wrapper.findAll('.pgt-na').find((s) => s.text().includes('—（无数据范围）'))
    expect(noneSpan.attributes('title')).toContain('全局/配置动作')

    // 任务模块：task:manage 未勾选也显示跟随 task:view
    const taskMod = wrapper.findAll('.pgt-mod').find((b) => b.text().includes('任务'))
    await taskMod.trigger('click')
    expect(wrapper.text()).toContain('跟随 任务查看（task:view）的数据范围')

    // 公海：POOL 专项文案 + 直达面板按钮
    const seaMod = wrapper.findAll('.pgt-mod').find((b) => b.text().includes('公海管理'))
    await seaMod.trigger('click')
    expect(wrapper.text()).toContain('按公海池名单')
    const seaBtn = wrapper.findAll('button').find((b) => b.text().includes('去公海池面板'))
    await seaBtn.trigger('click')
    expect(wrapper.emitted('goto-panel')?.[0]).toEqual(['sea'])

    // 四项激励：GRANT 专项文案 + 去激励授权面板
    const incMod = wrapper.findAll('.pgt-mod').find((b) => b.text().includes('四项激励'))
    await incMod.trigger('click')
    expect(wrapper.text()).toContain('按激励专项授权控制')
    expect(wrapper.findAll('button').some((b) => b.text().includes('去激励授权面板'))).toBe(true)

    // SELF / ADMIN / FLOW 固定语义文案
    expect(vm.specialScopeText('SELF')).toContain('仅本人')
    expect(vm.specialScopeText('ADMIN')).toContain('仅管理员')
    expect(vm.specialScopeText('FLOW')).toContain('审批流程')
  })
})
