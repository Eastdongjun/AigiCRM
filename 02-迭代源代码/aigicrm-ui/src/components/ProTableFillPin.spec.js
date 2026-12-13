import { describe, it } from 'vitest'
import { checkFillTag, checkNoHandwritten, checkNoMeasuring, checkWrapRule } from '@/test-helpers/fill-layout-pin'

// 【PAGE-SKELETON-PROTABLE-CRUDDIALOG-DELTA-20261212 · 第八节，2026-12-13】哪些页面把「表格 + 分页条」一起交给了 ProTable、高度由样式撑满，以及每一页的写法钉。
// 钉的是做法本身，换了写法这里就红；页面的行为（翻页、改每页条数、筛选）在各页自己的 pager.spec.js 里，换前换后都是绿的。
// 判法是各页共用的一份（test-helpers/fill-layout-pin.js），所以写在一个文件里：每一页只登记自己不同的那几样，再单独写它多出来的用例。
// 分页条的接法各页照旧、不统一，登记在每一页的 wiring 里。
const APPROVAL = { file: 'approval/index.vue', wrap: '.table-wrap', pagerClass: 'list-pager', wiring: ['@change="loadData"'] }
const REMINDER = {
  file: 'reminder/index.vue', wrap: '.table-wrap', pagerClass: 'rem-pager',
  wiring: ['@current-change="loadData"', '@size-change="handleSizeChange"'], noChange: true,
}

/**
 * 每一页都一样的四条（这一页多出来的用例写在它自己的 describe 里）
 * @param {{ file: string, wrap: string, pagerClass: string, wiring: string[], noChange?: boolean }} page
 */
const checks = (page) => {
  it('表格和分页条都在 ProTable 里：给了 fill、表格和底栏的类名照旧、翻页 / 改条数时还是去取数', () => { checkFillTag(page) })
  it('页面里不再手写表格和分页条', () => { checkNoHandwritten(page) })
  it('不再拿脚本量表格的高度', () => { checkNoMeasuring(page) })
  it('装表格的那一层是纵向排的 flex、自己不许被撑开，表格靠它撑满', () => { checkWrapRule(page) })
}

// 审批页听「变了」（change）——原来就是这么接的
describe('审批页：表格 + 分页条交给 ProTable（撑满摆法）的写法', () => { checks(APPROVAL) })

// 提醒页听「翻页」「改条数」、不听「变了」——换成听「变了」，筛选时会多取一次数（12-13 写的时候改错过一次，先测后搬的用例当场抓到）
describe('提醒页：表格 + 分页条交给 ProTable（撑满摆法）的写法', () => { checks(REMINDER) })
