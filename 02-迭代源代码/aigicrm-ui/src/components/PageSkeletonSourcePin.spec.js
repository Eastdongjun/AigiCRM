import { describe, it, expect } from 'vitest'
import { resolve } from 'node:path'
import { countInFiles, countInSource, listSourceFiles } from '../test-helpers/source-scan'

// 【通用组件抽取合并计划 · 阶段 2，2026-12-10 · 基线钉】页面骨架三样（表格、分页、弹窗）手写的处数只许降，不许涨。
// 存量不一次性迁移（计划里定的是「顺路收口 + 新页面必须用」）。在收口用的 ProTable / CrudDialog 做出来之前，
// 先把现在的数钉住：哪个页面再手写一个，这里就红——要么用已有的公共写法，要么到这里来改数字（等于举手说明为什么）。
// 哪个页面顺路收掉了一处，就把这里的数改小（只往紧改）。
//
// 数的是开始标签（单独成行的也算）；列、收尾标签、名字相近的别的控件不算。
// 范围是 src 下全部 .vue（测试文件不在里面）。注释和字符串里写的也算——要删就连注释一起删。
// 基线是 2026-12-10 数出来的，和勘误复核时的「整文件匹配」一个数。
// 【2026-12-12 客户排行补分页】分页 40 / 30 → 41 / 31，多的这一处是 views/ranking/customer.vue：这一页原来没有分页，
// 现在三个页签共用一个分页条。切片、选项、布局引的都是 utils/pagination；现在没有公共的分页条组件（ProTable 等有页面真要用时再做），
// 为这一页去造一个才是重复造轮子。变更单 CUSTOMER-RANKING-PAGINATION-DELTA-20261212。
// 【2026-12-13 法布施七条 C11】分页 41 → 42（文件数不变）：views/fabushi/shelf.vue 多了「我的内容」页签，它的列表是服务端分页，
// 带一个分页条（每页条数选项和布局引的是 utils/pagination）；这一页原来就有分页条，所以文件数不变。变更单 FABUSHI-DELTA-20261212。
// 【2026-12-13 法布施七条 C14】分页 42 → 43（文件数不变）：views/fabushi/stats.vue 的月度报告卡里多一张「个人月统计（按天）」的表，
// 月报接口一次给全、页面上本地分页，写法照本页另外两处（书目阅读榜、部门进度）；这一页原来就有分页条，所以文件数不变。

const SRC = resolve(process.cwd(), 'src')

const BASELINE = [
  { name: '表格', re: /<el-table(?=[\s/>]|$)/, tags: 52, files: 36 },
  { name: '分页', re: /<el-pagination(?=[\s/>]|$)/, tags: 43, files: 31 },
  { name: '弹窗', re: /<el-dialog(?=[\s/>]|$)/, tags: 65, files: 48 },
]

const pages = listSourceFiles(SRC).filter((rel) => rel.endsWith('.vue'))

describe('页面骨架三样的手写处数不许涨（通用组件抽取 · 阶段 2 基线钉）', () => {
  it('数法：只数开始标签，列、收尾标签、名字相近的控件都不算；一行里两个算两个', () => {
    /** @type {Array<[string, number]>} */
    const samples = [
      ['<el-table :data="rows" />', 1],
      ['<el-table\n  :data="rows"\n/>', 1],
      ['<el-table-column prop="name" />', 0],
      ['</el-table>', 0],
      ['<el-table-v2 :data="rows" />', 0],
      ['<el-table :data="a" /><el-table :data="b" />', 2],
      ['<el-dialog v-model="open" />\n<el-table :data="a" />\n<el-table :data="b" />\n</el-table>', 2],
    ]
    for (const [source, expected] of samples) {
      expect(countInSource(source, BASELINE[0]), JSON.stringify(source)).toBe(expected)
    }
  })

  it('扫的是全部页面文件，测试文件不在里面', () => {
    expect(pages.length).toBeGreaterThan(100)
    expect(pages).toContain('views/customer/MainTable.vue')
    expect(pages).toContain('components/OrgTreeSelect.vue')
    expect(pages.some((rel) => rel.endsWith('.spec.js'))).toBe(false)
  })

  for (const row of BASELINE) {
    it(`${row.name}：现在手写 ${row.tags} 处、在 ${row.files} 个文件里。涨了要换成公共写法或来改数字，少了要把这里的数改小`, () => {
      expect(countInFiles(SRC, pages, row)).toEqual({ tags: row.tags, files: row.files })
    })
  }
})
