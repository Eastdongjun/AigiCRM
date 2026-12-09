import { describe, it, expect } from 'vitest'
import { resolve } from 'node:path'
import { findInFiles, findInSource, listSourceFiles } from '../test-helpers/source-scan'

// 【通用组件抽取合并计划 · 阶段 1b，2026-12-10 · 防复发钉】组织树下拉只许用 OrgTreeSelect，不许再直接写 el-tree-select。
// 以前 12 个文件各写一份，字段映射有两种写法，其中一种漏了「节点值」，树节点的键取不到值。
// 这里钉：放行清单之外，不许直接写 <el-tree-select。
//
// 清单里两类：
//   长期留着——组件本体（里面就是 el-tree-select）、类目树（字段是 categoryName，不是组织树）；
//   换一处删一条——还没换成 OrgTreeSelect 的页面，最后一页换完时清空。
// 逐页替换的经过见 00-治理/项目执行/01-AIGICRM/runs/ 下的 report-2c.md。

const SRC = resolve(process.cwd(), 'src')

// 一行一行地认：开始标签单独成行（后面直接换行）的也算
const DIRECT_TREE_SELECT = { name: '直接写了 el-tree-select', re: /<el-tree-select(?=[\s/>]|$)/ }

/** 还直接写着 el-tree-select 的文件（相对 src）→ 原因 */
const ALLOWED = {
  // —— 长期留着 ——
  'components/OrgTreeSelect.vue': '组件本体，里面就是 el-tree-select',
  'views/system/CategoryManager.vue': '类目树里选上级类目，字段是 categoryName，不是组织树',
  // —— 还没换成 OrgTreeSelect，换一处删一条 ——
  'views/statistics/index.vue': '还没换',
  'views/system/position.vue': '还没换',
  'views/reminder/index.vue': '还没换',
  'views/system/dept.vue': '还没换',
  'views/system/UserFilterBar.vue': '还没换',
  'views/system/LifecycleDialog.vue': '还没换',
  'views/incentive/IncentiveFilterBar.vue': '还没换',
  'views/sea/index.vue': '还没换',
  'views/customer/AdvFilterDialog.vue': '还没换（这个文件里有两处）',
  'views/approval/index.vue': '还没换',
  'views/incentive/search.vue': '还没换',
}

const scanned = listSourceFiles(SRC)
const scan = () => findInFiles(SRC, scanned, [DIRECT_TREE_SELECT])

describe('组织树下拉只许用 OrgTreeSelect（通用组件抽取 · 阶段 1b 防复发钉）', () => {
  it('认得出直接写的 el-tree-select（单行、多行都算）；组件自己、别的树控件不算', () => {
    const direct = [
      '<el-tree-select v-model="query.deptId" :data="deptTree" />',
      '<el-tree-select',
      '<el-tree-select\n  v-model="a"\n/>',
    ]
    const notDirect = ['<OrgTreeSelect v-model="a" />', '<el-tree :data="rows" />', '<el-tree-select-v2 :data="rows" />']
    const hitsOf = (/** @type {string} */ source) => findInSource(source, [DIRECT_TREE_SELECT]).length > 0
    expect(direct.filter((source) => !hitsOf(source))).toEqual([])
    expect(notDirect.filter(hitsOf)).toEqual([])
  })

  it('放行清单之外的文件没有直接写 el-tree-select', () => {
    const offenders = Object.entries(scan()).filter(([file]) => !ALLOWED[file])
    expect(offenders).toEqual([])
  })

  it('放行清单里的每一处都还直接写着（换完就删，不许只加不删），也都写了原因', () => {
    const hits = scan()
    const problems = Object.keys(ALLOWED).flatMap((file) => {
      if (!hits[file]) return [`${file} 已经不直接写了，这一条要删`]
      if (!ALLOWED[file].trim()) return [`${file} 没写原因`]
      return []
    })
    expect(problems).toEqual([])
  })

  it('放行清单里的路径都在扫描范围里（写错路径等于没放行）；长期留着的两条一直在', () => {
    expect(Object.keys(ALLOWED).filter((file) => !scanned.includes(file))).toEqual([])
    expect(Object.keys(ALLOWED)).toEqual(expect.arrayContaining([
      'components/OrgTreeSelect.vue',
      'views/system/CategoryManager.vue',
    ]))
  })
})
