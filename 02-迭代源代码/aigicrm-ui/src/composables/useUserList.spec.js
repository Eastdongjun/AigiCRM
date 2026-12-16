// 【SEA-ARCHIVED-REFUSE-DELTA-20261216 · DEC-AIGICRM-030】人员管理页「删除用户」：名下的归档客户不进公海，
// 后端把没进公海的归档客户数带回来，页面按这个数说话。钉住：
// 1) 确认语里说明「已归档的除外」；
// 2) 数是 0（或旧后端不带数）→ 照旧一句；数大于 0 → 说明几个、还在谁名下、去哪处理；
// 3) 用户取消确认 → 不调接口、不提示。
import { describe, it, expect, vi, beforeEach } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'

vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), error: vi.fn(), warning: vi.fn() },
  ElMessageBox: { alert: vi.fn(), confirm: vi.fn() },
}))
vi.mock('@/api/system', () => ({
  getUserList: vi.fn(), getUserById: vi.fn(), createUser: vi.fn(), updateUser: vi.fn(), resetPassword: vi.fn(), deleteUser: vi.fn(),
  getDeptList: vi.fn(), getRoleList: vi.fn(), getPositionList: vi.fn(), getUserPositions: vi.fn(), assignUserPositions: vi.fn(),
}))
vi.mock('@/utils/confirm', () => ({ confirmAction: vi.fn(() => Promise.resolve()) }))

import { useUserList } from './useUserList'
import { ElMessage } from 'element-plus'
import { deleteUser as deleteUserMock, getUserList as getUserListMock } from '@/api/system'
import { confirmAction } from '@/utils/confirm'

/** @type {import('vitest').Mock} */
const deleteUser = /** @type {any} */ (deleteUserMock)
/** @type {import('vitest').Mock} */
const getUserList = /** @type {any} */ (getUserListMock)
/** @type {import('vitest').Mock} */
const confirm = /** @type {any} */ (confirmAction)
/** @type {import('vitest').Mock} */
const success = /** @type {any} */ (ElMessage.success)

const ROW = { id: 87, realName: '测试用户', username: 'wf1103' }

describe('useUserList · 删除用户的提示', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    setActivePinia(createPinia())
    confirm.mockResolvedValue(undefined)
    deleteUser.mockResolvedValue({ code: 200, data: 0 })
    // 删除成功后页面会重新拉一次列表
    getUserList.mockResolvedValue({ data: { records: [], total: 0 } })
  })

  it('名下没有归档客户：确认语说明已归档的除外，成功后还是原来那一句', async () => {
    const list = useUserList()
    await list.handleDelete(ROW)
    expect(confirm).toHaveBeenCalledTimes(1)
    expect(confirm.mock.calls[0][0]).toContain('已归档的除外')
    expect(deleteUser).toHaveBeenCalledWith(87)
    expect(success).toHaveBeenCalledTimes(1)
    expect(success.mock.calls[0][0]).toBe('用户已删除，客户已释放到公海')
  })

  it('名下有 2 个归档客户：成功提示说明几个、还在谁名下、去哪处理', async () => {
    deleteUser.mockResolvedValue({ code: 200, data: 2 })
    const list = useUserList()
    await list.handleDelete(ROW)
    expect(success).toHaveBeenCalledTimes(1)
    const text = /** @type {string} */ (success.mock.calls[0][0])
    expect(text).toContain('2 个归档客户没有进公海')
    expect(text).toContain('仍挂在该人员名下')
    expect(text).toContain('显示已归档')
    expect(text).not.toBe('用户已删除，客户已释放到公海')
  })

  it('旧后端不带数：按 0 算，不报错', async () => {
    deleteUser.mockResolvedValue({ code: 200, data: null })
    const list = useUserList()
    await list.handleDelete(ROW)
    expect(success.mock.calls[0][0]).toBe('用户已删除，客户已释放到公海')
  })

  it('用户取消确认：不调接口、不提示', async () => {
    confirm.mockRejectedValue(new Error('cancel'))
    const list = useUserList()
    await list.handleDelete(ROW)
    expect(deleteUser).not.toHaveBeenCalled()
    expect(success).not.toHaveBeenCalled()
  })
})
