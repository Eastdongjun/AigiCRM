import { describe, it, expect } from 'vitest'
import { ROLE_CODES } from './role-codes'

// 【优化执行计划 S4-2，2026-12-10】角色码的值钉。值必须与库里 sys_role.role_code、后端 RoleCode 枚举一致，
// 把散写的 admin 判定换成常量的等值替换以这一条为准。
describe('role-codes（前端要认的角色码）', () => {
  it('管理员的角色码是 admin', () => {
    expect(ROLE_CODES.ADMIN).toBe('admin')
  })

  it('冻结住，不能被改写', () => {
    expect(Object.isFrozen(ROLE_CODES)).toBe(true)
  })

  it('目前只收了管理员。新增角色码要先在后端枚举的注释里写明是哪个角色，再回到这里登记', () => {
    expect(Object.keys(ROLE_CODES)).toEqual(['ADMIN'])
  })
})
