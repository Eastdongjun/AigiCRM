import { describe, expect, it } from 'vitest'
import { readFileSync } from 'node:fs'

// 【PERM-SCOPE-DELTA-20261202】文件权限面板的"数据范围"下拉: 清单取后端下发的文件域相对范围
// (/auth/info.fileRelativeLevels: 不限 + 经典 4 档, 文案与 11 档同源——dept 显示"本部门及以下", 不再写成"本部门"),
// "不限"档按清单里的 unlimited 标记识别并在保存时落 null; 面板不写档位码与档位文案。
// 本面板挂载依赖十来个文件/系统接口, 这里按仓库惯例对源码钉契约(与 useCustomerList.spec 同做法)。
describe('文件权限面板的数据范围下拉（后端单一源）', () => {
  const src = readFileSync('src/views/system/FileSpaceDefaults.vue', 'utf-8')

  it('下拉清单来自 store.fileRelativeLevels, "不限"档按 unlimited 标记识别', () => {
    expect(src).toContain('computed(() => userStore.fileRelativeLevels || [])')
    expect(src).toContain('SCOPE_OPTS.value.find(o => o.unlimited)?.value')
    expect(src).toContain('isUnlimited(next.scopeLevel) ? null : next.scopeLevel')
    expect(src).toContain('isUnlimited(form.scopeLevel) ? null : form.scopeLevel')
  })

  it('面板里不再手写档位清单与档位文案', () => {
    expect(src).not.toMatch(/\{ value: '(all|region|office|dept|self)', label:/)
    expect(src).not.toContain("'本大区'")
    expect(src).not.toContain("'仅本人'")
    expect(src).not.toMatch(/scopeLevel === 'all'/)
    expect(src).not.toMatch(/scopeLevel: 'all'/)
  })
})
