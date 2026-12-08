import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { PickerStub, pickerStubs, pick } from '@/test-helpers/picker-stubs'
import { buttonStub, dialogStub, emptyStub, passThrough, treeStub, findButton as btn, grantPermissions } from '@/test-helpers/element-stubs'

// 【阶段 0 · 先测后搬 · PERSON-PICKER-DELTA-20261208】公海池配置(SeaConfigManager.vue)的选角色接线:
// 「按角色引用」下拉选项来自 getRoleList; 编辑公海池时该池已配的角色从 CSV 回显(editRoleKeys),
// 勾选新角色保存后按 CSV(updateSeaConfig 载荷 editRoleIds)提交。
// 这里钉页面接线, 下拉/树用替身(test-helpers/picker-stubs.js)。
// 注: 盘点清单写的是"选角色后该角色的规则加载并回显", 实际组件里角色挂在公海池的权限区块上, 以代码为准。

const state = vi.hoisted(() => ({
  sea: {
    getSeaConfigs: vi.fn(),
    createSeaConfig: vi.fn(),
    updateSeaConfig: vi.fn(),
    deleteSeaConfig: vi.fn(),
    getOrgTree: vi.fn(),
  },
  api: { getRoleList: vi.fn() },
  message: { success: vi.fn(), warning: vi.fn(), error: vi.fn() },
}))

vi.mock('@/api/sea', () => state.sea)
vi.mock('@/api/system', () => state.api)
vi.mock('element-plus', () => ({
  ElMessage: state.message,
  ElMessageBox: { confirm: vi.fn(() => Promise.resolve('confirm')) },
}))

import SeaConfigManager from './SeaConfigManager.vue'

// 组织树的替身是共用的(treeStub): 页面通过 ref 调 setCheckedKeys/getCheckedKeys, 替身同名暴露
const stubs = {
  ...pickerStubs,
  'el-tree': treeStub,
  'el-button': buttonStub,
  'el-tag': passThrough,
  'el-row': passThrough,
  'el-col': passThrough,
  'el-card': passThrough,
  'el-icon': passThrough,
  'el-empty': emptyStub,
  'el-dialog': dialogStub,
  'el-form': passThrough,
  'el-form-item': passThrough,
  'el-input': true,
  'el-divider': passThrough,
  'el-collapse': passThrough,
  'el-collapse-item': passThrough,
  'el-switch': true,
  'el-input-number': true,
}

// 夹具: 池/角色/组织名都是编的; 树节点 id 带 d_/u_ 前缀(与池配置的 keys 口径一致)
const ROLES = [{ id: 1, roleName: '角色甲' }, { id: 2, roleName: '角色乙' }, { id: 3, roleName: '角色丙' }]
const ORG_TREE = [
  { id: 'd_1', label: '集团总部', children: [{ id: 'd_2', label: '部门A', children: [{ id: 'u_9', label: '成员甲 (t001)' }] }] },
]
const POOL = {
  id: 1, poolName: '公海池甲', status: 1, sortOrder: 1,
  visibleDeptIds: '1', visibleUserIds: '',
  editDeptIds: '', editUserIds: '', editRoleIds: '2',
  deleteDeptIds: '', deleteUserIds: '', deleteRoleIds: '',
  importDeptIds: '', importUserIds: '', importRoleIds: '',
  claimDeptIds: '', claimUserIds: '', claimRoleIds: '',
}

const rolePlaceholder = '勾选角色=其成员自动获得该权限（人员换届无需回来改名单）'

async function mountPanel() {
  grantPermissions('sea:config:edit')
  const wrapper = mount(SeaConfigManager, {
    global: {
      stubs,
      components: { OfficeBuilding: { template: '<i class="ico" />' }, User: { template: '<i class="ico" />' } },
    },
  })
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
  state.sea.getSeaConfigs.mockResolvedValue({ data: [POOL] })
  state.sea.getOrgTree.mockResolvedValue({ data: ORG_TREE })
  state.api.getRoleList.mockResolvedValue({ data: ROLES })
  state.sea.updateSeaConfig.mockResolvedValue({ data: true })
})

describe('system/SeaConfigManager.vue 的角色引用接线', () => {
  it('挂载即加载角色下拉(四个权限区块共用一份选项)', async () => {
    const wrapper = await mountPanel()
    expect(state.api.getRoleList).toHaveBeenCalledTimes(1)
    await btn(wrapper, '新增公海池').trigger('click')
    await flushPromises()
    expect(wrapper.find('.dialog[title="新增公海池"]').exists()).toBe(true)
    const rolePickers = wrapper.findAllComponents(PickerStub).filter(w => w.attributes('data-placeholder') === rolePlaceholder)
    expect(rolePickers.length).toBe(4)
    expect(rolePickers[0].findAll('.opt').map(o => o.text())).toEqual(['角色甲', '角色乙', '角色丙'])
  })

  it('编辑公海池: 已配角色回显到「按角色引用」下拉, 勾选新角色保存后按 CSV 提交', async () => {
    const wrapper = await mountPanel()
    expect(wrapper.text()).toContain('公海池甲')
    await btn(wrapper, '编辑').trigger('click')
    await flushPromises()
    expect(wrapper.find('.dialog[title="编辑公海池"]').exists()).toBe(true)
    // 该池 editRoleIds=2 → 「编辑权限」区块的角色下拉回显 [2]
    const rolePicker = wrapper.findAllComponents(PickerStub).find(w => w.attributes('data-value') === '[2]')
    expect(rolePicker).toBeTruthy()
    pick(rolePicker, [2, 3])
    await flushPromises()
    expect(rolePicker.attributes('data-value')).toBe('[2,3]')
    await btn(wrapper, '确定').trigger('click')
    await flushPromises()
    expect(state.sea.updateSeaConfig).toHaveBeenCalledTimes(1)
    expect(state.sea.updateSeaConfig).toHaveBeenCalledWith(1, expect.objectContaining({
      poolName: '公海池甲',
      editRoleIds: '2,3',
      visibleDeptIds: '1',
      visibleUserIds: '',
    }))
    expect(state.message.success).toHaveBeenCalledWith('保存成功')
  })

  it('公海配置接口失败: 显示空态说明, 不抛错, 其余加载(角色)不受影响', async () => {
    state.sea.getSeaConfigs.mockRejectedValue(new Error('500'))
    const wrapper = await mountPanel()
    expect(wrapper.findAll('.empty').some(e => e.text().includes('无权限查看公海配置'))).toBe(true)
    expect(state.api.getRoleList).toHaveBeenCalledTimes(1)
  })
})
