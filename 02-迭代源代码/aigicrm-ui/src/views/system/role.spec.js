import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { readFileSync } from 'node:fs'
import { createPinia, setActivePinia } from 'pinia'

// 【PERM-SCOPE-DELTA-20261202】角色管理弹窗: "整角色一档"下拉下线, 只读展示兜底档位 + 去权限中心;
// 档位文案/默认档/哪些档要选组织 全部取后端下发的元数据, 组件不写档位码。

vi.mock('@/api/system', () => ({
  getRoleList: vi.fn(),
  getRole: vi.fn(),
  createRole: vi.fn(),
  updateRole: vi.fn(),
  deleteRole: vi.fn(),
  getMenuTree: vi.fn(),
  getDeptTree: vi.fn(),
  getRoleOrgs: vi.fn(),
  getPermissionMeta: vi.fn(),
}))
const push = vi.fn()
vi.mock('vue-router', () => ({ useRouter: () => ({ push }) }))
// 共享权限数据单例会引入 request 封装(内部再引 router), 本测试不走真实请求/路由
vi.mock('@/utils/request', () => ({ default: { get: vi.fn(), post: vi.fn() } }))
vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), error: vi.fn(), warning: vi.fn() },
}))

import RoleView from './role.vue'
import { getRoleList, getDeptTree, createRole, updateRole, getRoleOrgs } from '@/api/system'
import { useUserStore } from '@/store/user'
/** @type {import('vitest').Mock} */
const getRoleListMock = /** @type {any} */ (getRoleList)
/** @type {import('vitest').Mock} */
const getDeptTreeMock = /** @type {any} */ (getDeptTree)
/** @type {import('vitest').Mock} */
const createRoleMock = /** @type {any} */ (createRole)
/** @type {import('vitest').Mock} */
const updateRoleMock = /** @type {any} */ (updateRole)
/** @type {import('vitest').Mock} */
const getRoleOrgsMock = /** @type {any} */ (getRoleOrgs)

// 后端 /auth/info 下发的档位元数据夹具(与 DataScopeType 11 档同形)
const TIERS = [
  { value: 'all', label: '全公司（本集团）', anchorOptional: true, orgSelectable: false },
  { value: 'custom', label: '自定义组织', anchorOptional: true, orgSelectable: true },
  { value: 'region', label: '本大区及以下', anchorOptional: true, orgSelectable: false },
  { value: 'office', label: '本办事处及以下', anchorOptional: true, orgSelectable: false },
  { value: 'dept', label: '本部门及以下', anchorOptional: true, orgSelectable: false },
  { value: 'org', label: '本部门', anchorOptional: true, orgSelectable: false },
  { value: 'team', label: '本人及下级', anchorOptional: false, orgSelectable: false },
  { value: 'self', label: '仅本人', anchorOptional: false, orgSelectable: false },
]

const stubs = {
  'el-card': { template: '<div><slot /></div>' },
  'el-table': { template: '<div><slot /></div>' },
  'el-table-column': { template: '<div />' },
  'el-button': { template: '<button><slot /></button>' },
  'el-dialog': { template: '<div class="dialog"><slot /></div>' },
  'el-form': { template: '<form><slot /></form>', methods: { clearValidate() {}, validate: () => Promise.resolve(true) } },
  'el-form-item': { template: '<div class="form-item"><slot /></div>' },
  'el-input': { template: '<input />' },
  'el-input-number': { template: '<input />' },
  'el-select': { template: '<div class="select"><slot /></div>' },
  'el-option': { template: '<option />' },
  'el-divider': { template: '<div class="divider"><slot /></div>' },
  'el-checkbox': { template: '<label><slot /></label>' },
  'el-alert': { template: '<div><slot /></div>' },
  'el-tag': { template: '<span class="tag"><slot /></span>' },
  'el-tree': { template: '<div />' },
}

const flush = async () => { await flushPromises(); await flushPromises() }

async function mountView(permissions = ['system:role:add', 'system:role:edit']) {
  const wrapper = mount(RoleView, { global: { stubs } })
  const store = useUserStore()
  store.permissions = new Set(permissions)
  store.scopeTiers = TIERS.map((t) => ({ ...t }))
  store.scopeDefault = 'self'
  await flush()
  return wrapper
}

describe('角色管理: 兜底档位只读 + 档位元数据来自后端', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
    push.mockClear()
    getRoleListMock.mockResolvedValue({ data: [
      { id: 1, roleCode: 'sales', roleName: '销售员', dataScope: 'self', status: 1, sortOrder: 1 },
      { id: 2, roleCode: 'xteam', roleName: '自定义小组', dataScope: 'custom', status: 1, sortOrder: 2 },
    ] })
    getDeptTreeMock.mockResolvedValue({ data: [] })
    getRoleOrgsMock.mockResolvedValue({ data: [11, 12] })
    createRoleMock.mockResolvedValue({})
    updateRoleMock.mockResolvedValue({})
  })

  it('列表的兜底档位标签取后端清单; 新建弹窗没有"数据范围"下拉, 显示系统默认档', async () => {
    const wrapper = await mountView()
    const vm = /** @type {any} */ (wrapper.vm)
    // 列表列头改名"兜底档位"; 列内文案走 store 的清单查找(表格列桩不渲染作用域插槽, 这里钉文案源)
    expect(wrapper.text()).toContain('兜底档位')
    expect(vm.userStore.scopeLabelOf('self')).toBe('仅本人')
    expect(vm.userStore.scopeLabelOf('custom')).toBe('自定义组织')
    expect(vm.userStore.scopeLabelOf('nope')).toBe('nope')
    // 回归钉: 整角色一档的下拉不得复活
    const src = readFileSync('src/views/system/role.vue', 'utf-8')
    expect(src).not.toMatch(/prop="dataScope"/)
    expect(src).not.toMatch(/v-model="editForm\.dataScope"/)
    expect(src).not.toContain('onScopeChange')
    expect(src).not.toContain("'本大区及以下'")

    vm.openDialog()
    await flush()
    expect(vm.editForm.dataScope).toBeNull()
    // 弹窗里只剩"归属组织"一个下拉, 没有整角色数据范围下拉
    expect(wrapper.findAll('.dialog .select')).toHaveLength(1)
    expect(wrapper.find('.dialog').text()).toContain('系统默认：仅本人')
    expect(wrapper.find('.dialog').text()).toContain('去权限中心配置')
    // 兜底档位不再参与字段校验
    expect(vm.formRules.dataScope).toBeUndefined()
    wrapper.unmount()
  })

  it('新建角色保存时不带档位码(由后端/库默认兜底), PC 不写死默认档', async () => {
    const wrapper = await mountView()
    const vm = /** @type {any} */ (wrapper.vm)
    vm.openDialog()
    await flush()
    vm.editForm.roleName = '新角色'
    vm.editForm.roleCode = 'new_role'
    await vm.handleSave()
    expect(createRoleMock).toHaveBeenCalledTimes(1)
    const payload = createRoleMock.mock.calls[0][0]
    expect(payload.dataScope).toBeUndefined()
    // 【PERM-SCOPE-DELTA-20261206 R3】请求体只有弹窗能编辑的字段: 不带档位码、不带 orgIds(自定义组织集合只在权限中心维护)
    expect(Object.keys(payload).sort((a, b) => a.localeCompare(b))).toEqual(['description', 'id', 'orgId', 'roleCode', 'roleName', 'sortOrder'])
    expect(payload.orgIds).toBeUndefined()
    wrapper.unmount()
  })

  it('已有角色的自定义组织集合只读回显: 弹窗里没有可写勾选, 保存只带弹窗能编辑的字段', async () => {
    const wrapper = await mountView()
    const vm = /** @type {any} */ (wrapper.vm)
    const src = readFileSync('src/views/system/role.vue', 'utf-8')
    // 列表行带着集合、菜单、状态等只读字段(后端 /system/roles 会下发), 弹窗打开时会被整行并入表单
    vm.openDialog({
      id: 2, roleCode: 'xteam', roleName: '自定义小组', description: '小组', dataScope: 'custom', status: 1, sortOrder: 2,
      orgId: 5, groupId: 1, createdAt: '2026-12-06T00:00:00', updatedAt: '2026-12-06T00:00:00',
      orgIds: [11, 12], menuIds: [115, 146],
    })
    await flush()
    expect(getRoleOrgsMock).toHaveBeenCalledWith(2)
    const dialog = wrapper.find('.dialog')
    expect(dialog.text()).toContain('自定义组织')
    expect(dialog.text()).toContain('2 个组织')
    expect(dialog.text()).toContain('去权限中心维护')
    // 源码契约: 可写的组织勾选已迁到权限中心(OrgSetPicker), 角色弹窗不再有 toggleOrg/orgMatrix;
    // 保存请求体按"能编辑的字段"逐个挑出来, 不再整份表单发出
    expect(src).not.toContain('toggleOrg')
    expect(src).not.toContain('orgMatrix')
    expect(src).not.toMatch(/const payload = \{ \.\.\.editForm \}/)
    expect(src).toMatch(/const payload = \{ id, roleName, roleCode, description, orgId, sortOrder \}/)
    await vm.handleSave()
    // 【PERM-SCOPE-DELTA-20261206 R3】打开弹窗时读到的集合/菜单/状态/集团/兜底档位不能原样发回:
    // 否则弹窗开着的时候, 别处(权限中心)刚改过的集合或菜单会被旧值覆盖。后端对不带 orgIds / menuIds 的保存不动它们。
    expect(updateRoleMock).toHaveBeenCalledTimes(1)
    expect(updateRoleMock.mock.calls[0][0]).toBe(2)
    expect(updateRoleMock.mock.calls[0][1]).toEqual({
      id: 2, roleName: '自定义小组', roleCode: 'xteam', description: '小组', orgId: 5, sortOrder: 2,
    })
    wrapper.unmount()
  })

  it('任何角色都可能带自定义组织集合: 兜底档位不是自定义组织的角色也回显集合, 空则提示未勾选', async () => {
    const wrapper = await mountView()
    const vm = /** @type {any} */ (wrapper.vm)
    getRoleOrgsMock.mockResolvedValueOnce({ data: [] })
    vm.openDialog({ id: 1, roleCode: 'sales', roleName: '销售员', dataScope: 'self', status: 1, sortOrder: 1 })
    await flush()
    expect(getRoleOrgsMock).toHaveBeenCalledWith(1)
    const dialog = wrapper.find('.dialog')
    expect(dialog.text()).toContain('未勾选组织')
    expect(dialog.text()).toContain('按「仅本人」生效')
    wrapper.unmount()
  })

  it('档位标签颜色只看清单元数据: 最宽档红、可选组织锚点橙、按人档灰、未知码灰', async () => {
    const wrapper = await mountView()
    const vm = /** @type {any} */ (wrapper.vm)
    expect(vm.scopeTagType('all')).toBe('danger')
    expect(vm.scopeTagType('custom')).toBe('warning')
    expect(vm.scopeTagType('self')).toBe('info')
    expect(vm.scopeTagType('team')).toBe('info')
    expect(vm.scopeTagType('nope')).toBe('info')
    wrapper.unmount()
  })

  it('"去权限中心配置"关闭编辑弹窗并跳转权限中心页签', async () => {
    const wrapper = await mountView()
    const vm = /** @type {any} */ (wrapper.vm)
    vm.openDialog()
    await flush()
    vm.goPermCenterFromEdit()
    expect(vm.dialogVisible).toBe(false)
    expect(push).toHaveBeenCalledWith('/system/config')
    wrapper.unmount()
  })
})
