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
// 现在三个页签共用一个分页条。切片、选项、布局引的都是 utils/pagination；当时没有公共的分页条组件。
// 变更单 CUSTOMER-RANKING-PAGINATION-DELTA-20261212。
// 【2026-12-13 法布施七条 C11】分页 41 → 42（文件数不变）：views/fabushi/shelf.vue 多了「我的内容」页签，它的列表是服务端分页，
// 带一个分页条（每页条数选项和布局引的都是 utils/pagination）；这一页原来就有分页条，所以文件数不变。变更单 FABUSHI-DELTA-20261212。
// 【2026-12-13 法布施七条 C14】分页 42 → 43（文件数不变）：views/fabushi/stats.vue 的月度报告卡里多一张「个人月统计（按天）」的表，
// 月报接口一次给全、页面上本地分页，写法照本页另外两处（书目阅读榜、部门进度）；这一页原来就有分页条，所以文件数不变。
// 【2026-12-12 方三 · 批 0，PAGE-SKELETON-PROTABLE-CRUDDIALOG-DELTA-20261212】公共写法做出来了：ProTable（表格 + 可选的分页条）、
// CrudDialog（带取消 / 保存底栏的弹窗）。它们自己里面各有一个 el-table + el-pagination / el-dialog，那是它们的本分，不算手写，
// 从「手写」里放行。另加两行钉「页面里用它们的地方有多少处」：页面每换过去一处，手写那一行改小、这一行改大；这一行降下来不行。
// 还有一条：页面不许把 v-loading 写在 ProTable 上。它并排画着表格和分页条，Vue 的指令只落在「一个根」的组件上，
// 写了落不到表格上，加载遮罩不会出来（真实浏览器里试过，遮罩确实没有）。加载中要写它的 :loading 属性。
// 【2026-12-12 方三 · 批 1】五个页面换成了 ProTable（各一处表格 + 一处分页条）：incentive/StatsDetail、indicator/index、
// system/incentive-read-ranking、incentive/RecordTable、system/PermCenter（只换了「变更审计」那一处，另外两处表格还是手写的）。
// 表格 52 / 36 → 47 / 32，分页 43 / 31 → 38 / 26，ProTable 0 → 5。（分页的起点是 43 不是 41：上面 C11、C14 多的那两处也算在「手写」里。）
// 【2026-12-13 方三 · 第八节】三个「表格包在一层算高度的容器里、分页条在容器外面」的页面也换成了 ProTable（撑满摆法，各一处表格 + 一处分页条）：
// approval/index、reminder/index、sea/index。表格高度从「脚本量」改成「样式撑满」（ProTable 的 fill），页面里量高度的那些脚本一并拿掉。
// 表格 47 / 32 → 44 / 29，分页 38 / 26 → 35 / 23，ProTable 5 → 8。（三笔里每一笔改一次数，数字只往紧改。）

const SRC = resolve(process.cwd(), 'src')

/** 两个公共写法自己：里面的 el-table / el-pagination / el-dialog 不算页面手写的 */
const SHARED = ['components/ProTable.vue', 'components/CrudDialog.vue']

const BASELINE = [
  { name: '表格', re: /<el-table(?=[\s/>]|$)/, tags: 44, files: 29 },
  { name: '分页', re: /<el-pagination(?=[\s/>]|$)/, tags: 35, files: 23 },
  { name: '弹窗', re: /<el-dialog(?=[\s/>]|$)/, tags: 65, files: 48 },
]

/** 页面里用公共写法的地方 */
const VIA_SHARED = [
  { name: 'ProTable', re: /<ProTable(?=[\s/>]|$)/, tags: 8 },
  { name: 'CrudDialog', re: /<CrudDialog(?=[\s/>]|$)/, tags: 0 },
]

/** 写错的写法：一处都不许有（标签里先遇到 > 就不算了——属性里写 => 的那种写法这里认不出来，不过那种标签里也不会再接 v-loading） */
const LOADING_ON_PROTABLE = { name: 'v-loading 写在 ProTable 上', re: /<ProTable(?=[\s/>])[^>]*?\sv-loading(?=[\s/>=]|$)/, tags: 0 }

const pages = listSourceFiles(SRC).filter((rel) => rel.endsWith('.vue'))
const handWritten = pages.filter((rel) => !SHARED.includes(rel))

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

  it('数「手写」时不数两个公共写法自己：它们里面那几个 el-table / el-pagination / el-dialog 是它们的本分', () => {
    expect(SHARED.every((rel) => pages.includes(rel))).toBe(true)   // 文件名写错的话放行就是空的，所以先确认它们在
    expect(handWritten.some((rel) => SHARED.includes(rel))).toBe(false)
    expect(countInFiles(SRC, pages.filter((rel) => SHARED.includes(rel)), BASELINE[0])).toEqual({ tags: 1, files: 1 })
    // 分页条在 ProTable 里写了两个：外面那层底栏包不包，各写一个（同一个分页条不可能两个都画出来）
    expect(countInFiles(SRC, pages.filter((rel) => SHARED.includes(rel)), BASELINE[1])).toEqual({ tags: 2, files: 1 })
    expect(countInFiles(SRC, pages.filter((rel) => SHARED.includes(rel)), BASELINE[2])).toEqual({ tags: 1, files: 1 })
  })

  for (const row of BASELINE) {
    it(`${row.name}：现在手写 ${row.tags} 处、在 ${row.files} 个文件里。涨了要换成公共写法或来改数字，少了要把这里的数改小`, () => {
      expect(countInFiles(SRC, handWritten, row)).toEqual({ tags: row.tags, files: row.files })
    })
  }

  for (const row of VIA_SHARED) {
    it(`${row.name}：现在有 ${row.tags} 处页面在用。页面每换过去一处，把这里改大、把上面手写那一行改小；这里降下来不行`, () => {
      expect(countInFiles(SRC, pages, row).tags).toBe(row.tags)
    })
  }

  it('数法：「v-loading 写在 ProTable 上」只认 ProTable 的开始标签里带着它的；写 :loading 的、写在 el-table 上的都不算', () => {
    /** @type {Array<[string, number]>} */
    const samples = [
      ['<ProTable v-loading="loading" :data="rows" />', 1],
      ['<ProTable\n  :data="rows"\n  v-loading="loading"\n/>', 1],
      ['<ProTable :data="rows" v-loading />', 1],
      ['<ProTable :loading="loading" :data="rows" />', 0],
      ['<el-table v-loading="loading" />', 0],
      ['<CrudDialog v-loading="loading" />', 0],
      ['</ProTable>', 0],
    ]
    for (const [source, expected] of samples) {
      expect(countInSource(source, LOADING_ON_PROTABLE), JSON.stringify(source)).toBe(expected)
    }
  })

  it('没有页面把 v-loading 写在 ProTable 上（写了加载遮罩不会出来，要用 :loading）', () => {
    expect(countInFiles(SRC, pages, LOADING_ON_PROTABLE).tags).toBe(LOADING_ON_PROTABLE.tags)
  })
})
