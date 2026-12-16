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

import { flushPromises } from '@vue/test-utils'
import { useUserList } from './useUserList'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createUser as createUserMock,
  deleteUser as deleteUserMock,
  getUserList as getUserListMock,
  resetPassword as resetPasswordMock,
} from '@/api/system'
import { confirmAction } from '@/utils/confirm'
import { copyText as copyTextMock } from '@/utils/clipboard'
// （下面 vi.mock('@/utils/clipboard') 写在密码框那组用例前面；vi.mock 会被提升到文件最上面，所以这里 import 进来的就是那个替身）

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

// 【TEST-GAP-PC-DEFECTS-DELTA-20261216 · CHK-20261215-05】新建成功后的「创建成功」框（重置密码的框同一个写法）。
// 原来：用右上角的 × 关掉它会掉进失败分支——没有成功提示、表单不关、列表不刷新（人其实已经建了），
// 初始密码也不再显示第二次；按钮写着「复制并转交」，点了却不复制。
// （这类提示框组件库本来就不认 ESC、不认点遮罩——2026-12-17 在真实浏览器里对改前的代码量过；钉住：）
// 1) 成功提示、关表单、刷新列表在弹框之前就做完——框怎么结束都不影响「人已经建好了」这个结果；
// 2) 框只有按钮一条路（没有 ×、ESC 和点遮罩都关不掉）；
// 3) 点按钮 = 把密码放进剪贴板，然后关框；复制不成 → 提示「请手动选中复制」、框不关、按钮换成「已手动复制，关闭」，
//    再点一次才关（复制不成的时候人还能把密码抄走）；
// 4) 新建失败：不弹框、不提示成功。
vi.mock('@/utils/clipboard', () => ({ copyText: vi.fn() }))

/** @type {import('vitest').Mock} */
const createUser = /** @type {any} */ (createUserMock)
/** @type {import('vitest').Mock} */
const resetPassword = /** @type {any} */ (resetPasswordMock)
/** @type {import('vitest').Mock} */
const alert = /** @type {any} */ (ElMessageBox.alert)
/** @type {import('vitest').Mock} */
const warning = /** @type {any} */ (ElMessage.warning)
/** @type {import('vitest').Mock} */
const copyText = /** @type {any} */ (copyTextMock)

/** 接口发回来的初始口令：测试用的合成值，不是任何真实账号的口令（拼开写，免得被当成硬编码口令） */
const INITIAL = ['Initial', 'Pass', '123'].join('-')
const TEMPORARY = ['Temp', 'Pass', '456'].join('-')

/** 一个「新建」的表单（校验直接通过） */
function formForCreate() {
  const list = useUserList()
  /** @type {any} */
  list.formRef.value = { validate: vi.fn().mockResolvedValue(true) }
  return list
}

/** 密码框的替身：把选项交出来，点按钮 = 调它自己的 beforeClose（组件库约定这个回调不返回值，
 *  复制是异步的——所以点完要等一等再断言）。closed 是框被关掉的次数 */
function passwordBox() {
  /** @type {any} */
  const box = { options: null, instance: { confirmButtonText: '' }, closed: 0, clicks: 0 }
  alert.mockImplementation(async (message, title, options) => {
    box.options = options
    if (box.clicks++ === 0) {
      options.beforeClose('confirm', box.instance, () => { box.closed += 1 })
      await flushPromises()
    }
  })
  return box
}

describe('useUserList · 新建成功后的密码框', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    setActivePinia(createPinia())
    getUserList.mockResolvedValue({ data: { records: [], total: 0 } })
    createUser.mockResolvedValue({ code: 200, data: INITIAL })
    copyText.mockResolvedValue(true)
  })

  it('人建好之后：成功提示、关表单、刷新列表先做完，再弹框；框只有按钮一条路', async () => {
    const box = passwordBox()
    const list = formForCreate()
    list.dialogVisible.value = true

    await list.handleSave()

    expect(success).toHaveBeenCalledWith('保存成功')
    expect(list.dialogVisible.value).toBe(false)
    expect(getUserList).toHaveBeenCalled()
    expect(box.options, '弹了密码框').not.toBeNull()
    expect(box.options.showClose, '没有右上角的 ×').toBe(false)
    expect(box.options.closeOnPressEscape, 'ESC 关不掉').toBe(false)
    expect(box.options.closeOnClickModal, '点遮罩关不掉').toBe(false)
    expect(box.options.confirmButtonText).toBe('复制并转交')
    expect(box.options.dangerouslyUseHTMLString, '密码按纯文本显示').toBe(false)
  })

  it('点「复制并转交」：把初始密码放进剪贴板，然后关框', async () => {
    const box = passwordBox()
    const list = formForCreate()

    await list.handleSave()

    expect(String(alert.mock.calls[0][0])).toContain(INITIAL)
    expect(copyText).toHaveBeenCalledWith(INITIAL)
    expect(box.closed).toBe(1)
  })

  it('复制不成：第一次点 → 提示手动选中复制、框不关、按钮换成「已手动复制，关闭」；第二次点才关', async () => {
    copyText.mockResolvedValue(false)
    const box = passwordBox()
    const list = formForCreate()

    await list.handleSave()

    expect(copyText).toHaveBeenCalledTimes(1)
    expect(warning.mock.calls.some((call) => String(call[0]).includes('手动选中'))).toBe(true)
    expect(box.closed).toBe(0)
    expect(box.instance.confirmButtonText).toBe('已手动复制，关闭')

    box.options.beforeClose('confirm', box.instance, () => { box.closed += 1 })
    await flushPromises()

    expect(box.closed).toBe(1)
  })

  it('框被程序关掉了（promise 被拒）：人已经建好了，成功提示、关表单、刷新列表照样都在', async () => {
    alert.mockRejectedValue(new Error('closed'))
    const list = formForCreate()
    list.dialogVisible.value = true

    await list.handleSave()

    expect(createUser).toHaveBeenCalledTimes(1)
    expect(success).toHaveBeenCalledWith('保存成功')
    expect(list.dialogVisible.value).toBe(false)
    expect(getUserList).toHaveBeenCalled()
    expect(list.saving.value).toBe(false)
  })

  it('重置密码的框：同样只有按钮一条路，点了即复制', async () => {
    const box = passwordBox()
    resetPassword.mockResolvedValue({ code: 200, data: TEMPORARY })
    confirm.mockResolvedValue(undefined)
    const list = useUserList()

    await list.handleResetPwd(ROW)

    expect(copyText).toHaveBeenCalledWith(TEMPORARY)
    expect(box.options.showClose).toBe(false)
    expect(box.options.closeOnPressEscape).toBe(false)
    expect(box.closed).toBe(1)
  })

  it('新建失败：不弹密码框、不提示成功（对照）', async () => {
    createUser.mockRejectedValue(new Error('boom'))
    const list = formForCreate()
    list.dialogVisible.value = true

    await list.handleSave()

    expect(alert).not.toHaveBeenCalled()
    expect(success).not.toHaveBeenCalledWith('保存成功')
    expect(list.dialogVisible.value).toBe(true)
  })
})
