import { describe, expect, it } from 'vitest'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'

const source = readFileSync(resolve(process.cwd(), 'src/router/index.js'), 'utf8')

/**
 * 【数据字典 2026-12-01】DictManager.vue 此前为孤儿页面(未接路由未进菜单, 2026-11-16 建成即搁置)。
 * 本契约钉住三件事: 路由存在、权限码沿用系统配置查看、菜单种子与路由路径一致——
 * 防止再次出现"页面写了但永远可达性为零"的断点。
 */
describe('system dict route contract', () => {
  it('mounts DictManager under /system/dict gated by system:config:view', () => {
    expect(source).toContain("path: 'system/dict'")
    expect(source).toContain("name: 'SystemDict'")
    expect(source).toContain("component: () => import('@/views/system/DictManager.vue')")
    expect(source).toContain("permission: 'system:config:view'")
  })

  it('keeps dict route path in sync with menu seed migration', () => {
    const sql = readFileSync(
      resolve(process.cwd(), '../sql/migration-sys-dict-status-seed-20261201.sql'),
      'utf8',
    )
    expect(sql).toContain("'/system/dict'")
    expect(sql).toContain("system:config:view")
  })

  it('dict page is a live view file (not a dangling import)', () => {
    const view = readFileSync(resolve(process.cwd(), 'src/views/system/DictManager.vue'), 'utf8')
    expect(view).toContain('dict-layout')
    expect(view).toContain("hasPermission('system:config:edit')")
  })
})
