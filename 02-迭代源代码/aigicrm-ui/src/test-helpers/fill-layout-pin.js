// 「表格 + 分页条交给 ProTable（撑满摆法）」的写法钉——各页共用的一份判法
// （【PAGE-SKELETON-PROTABLE-CRUDDIALOG-DELTA-20261212 · 第八节，2026-12-13】）。钉的是做法本身，换了写法就红；
// 页面之间不同的地方（装表格的那一层的类名、底栏的类名、表格的类名、分页条的接法）由用例文件 components/ProTableFillPin.spec.js 里每一页的登记给。
// 用例的 it(…) 标题写在用例文件里，这里只放判法（变异自证是按标题点名的）。
import { expect } from 'vitest'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'

/**
 * 这一页的源码
 * @param {{ file: string }} page file = 相对 src/views 的路径
 * @returns {string}
 */
const sourceOf = (page) => readFileSync(resolve(process.cwd(), `src/views/${page.file}`), 'utf8')

/**
 * ProTable 的开始标签（属性值里带着 > 的不算标签结束）
 * @param {string} source
 * @returns {string}
 */
export const proTableTagOf = (source) => source.match(/<ProTable(?:[^>"']|"[^"]*"|'[^']*')*>/)?.[0] ?? ''

/**
 * 这一页样式表里某个选择器的那一条规则
 * @param {{ file: string }} page
 * @param {string} selector 类选择器，如 .table-wrap
 * @returns {string} 没有就返回空串
 */
export function styleRuleOf(page, selector) {
  const source = sourceOf(page)
  const style = source.slice(source.indexOf('<style'))
  return style.match(new RegExp(`\\${selector}\\s*\\{[^}]*\\}`))?.[0] ?? ''
}

/**
 * ① 表格和分页条都在 ProTable 里：给了 fill；表格 / 底栏的类名照旧；分页条的接法照旧；加载中写 :loading
 * @param {{ file: string, pagerClass: string, wiring: string[], tableClass?: string, noChange?: boolean }} page
 *   wiring = 分页条上应当原样留着的接法；noChange = 这一页不听「变了」（change）
 */
export function checkFillTag(page) {
  const tag = proTableTagOf(sourceOf(page))
  expect(tag, '页面里有一处 ProTable').not.toBe('')
  expect(tag, '撑满：表格占掉分页条以外的全部高度').toMatch(/\sfill(?=[\s/>])/)
  if (page.tableClass) expect(tag, '表格的类名（留白写在它身上）').toContain(`class="${page.tableClass}"`)
  expect(tag, '底栏的类名照旧').toContain(`pager-wrap-class="${page.pagerClass}"`)
  for (const text of page.wiring) expect(tag, `接法照旧：${text}`).toContain(text)
  if (page.noChange) expect(tag, '不听「变了」（听了的话筛选时会多取一次数）').not.toMatch(/@change=/)
  expect(tag, '加载中写 :loading（写在 ProTable 上的 v-loading 出不来遮罩）').toMatch(/:loading="/)
}

/**
 * ② 页面里不再手写表格和分页条
 * @param {{ file: string }} page
 */
export function checkNoHandwritten(page) {
  const source = sourceOf(page)
  expect(source).not.toMatch(/<el-table(?=[\s/>]|$)/)
  expect(source).not.toMatch(/<el-pagination(?=[\s/>]|$)/)
}

/**
 * ③ 不再拿脚本量表格的高度
 * @param {{ file: string }} page
 */
export function checkNoMeasuring(page) {
  const source = sourceOf(page)
  expect(source).not.toContain('ResizeObserver')
  expect(source).not.toMatch(/\b(wrapHeight|tableHeight|tableWrapRef)\b/)
  expect(source).not.toContain('useTableHeight(')
}

/**
 * ④ 装表格的那一层是纵向排的 flex、自己不许被撑开——表格的高度全靠这一条撑出来，少一句表格就只剩几行高
 * @param {{ file: string, wrap: string }} page wrap = 这一层的类选择器，如 .table-wrap
 * @returns {string} 这一条规则（这一页还有别的要查的，拿它接着查）
 */
export function checkWrapRule(page) {
  const rule = styleRuleOf(page, page.wrap)
  expect(rule, `${page.wrap} 那一条样式`).not.toBe('')
  expect(rule, '纵向排的 flex').toMatch(/display:\s*flex/)
  expect(rule, '纵向').toMatch(/flex-direction:\s*column/)
  expect(rule, '自己不许被撑开').toMatch(/min-height:\s*0/)
  return rule
}
