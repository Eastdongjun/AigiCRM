#!/usr/bin/env node
// 小程序「我的书摘」页（2026-12-30 双端对齐 Phase 5）：
// 复用 getMyFabushiBookmarks / removeFabushiBookmark；按书分组、关键词筛选、删除、跳书目、撤权离开。

const assert = require('node:assert/strict')

const calls = []
let bookmarks = [
  { id: 1, bookId: 3, bookTitle: '道德经', page: 12, note: '上善若水', createdAt: '2026-12-29T09:30:00' },
  { id: 2, bookId: 3, bookTitle: '道德经', page: 36, note: null, createdAt: '2026-12-28T09:30:00' },
  { id: 3, bookId: 8, bookTitle: '了凡四训', page: 5, note: '命由己作', createdAt: '2026-12-27T09:30:00' }
]

function stub(modulePath, names) {
  const abs = require.resolve(modulePath)
  const exports = {}
  for (const name of names) {
    exports[name] = (...args) => {
      calls.push({ name, args })
      if (name === 'getMyFabushiBookmarks') return Promise.resolve(bookmarks.slice())
      if (name === 'removeFabushiBookmark') {
        bookmarks = bookmarks.filter((h) => String(h.id) !== String(args[0]))
        return Promise.resolve({})
      }
      return Promise.resolve({})
    }
  }
  require.cache[abs] = { id: abs, filename: abs, loaded: true, exports }
}

stub('../aigicrm-miniprogram/api/fabushi.js', ['getMyFabushiBookmarks', 'removeFabushiBookmark'])

const globalData = {
  demoMode: false,
  permissionsLoaded: true,
  permissions: [],
  currentUser: { id: 7, roles: [], username: 'tester' },
  apiBaseUrl: ''
}
global.getApp = () => ({ globalData })
const toasts = []
const navigations = []
let backCount = 0
global.wx = {
  request: () => {},
  getStorageSync: () => 'tok',
  setStorageSync: () => {},
  removeStorageSync: () => {},
  showToast: (opts) => { toasts.push(opts.title) },
  showModal: (opts) => { if (opts.success) opts.success({ confirm: true }) },
  navigateBack: () => { backCount += 1 },
  navigateTo: (opts) => { navigations.push(opts.url) },
  switchTab: (opts) => { navigations.push(opts.url) }
}
global.getCurrentPages = () => [{}]

let pageConfig = null
global.Page = (config) => { pageConfig = config }
require('../aigicrm-miniprogram/pages/fabushi/highlights/index.js')

function newPage(permissions) {
  globalData.permissions = permissions
  globalData.permissionsLoaded = true
  const page = Object.create(pageConfig)
  page.data = JSON.parse(JSON.stringify(pageConfig.data))
  page.setData = function (patch) { Object.assign(this.data, patch) }
  return page
}
const tick = () => new Promise((resolve) => setTimeout(resolve, 10))

async function main() {
  // 1) 加载并按书分组（组头 + 条目平铺行），无 note 显示占位
  const page = newPage(['fabushi:view'])
  await page.onLoad()
  await tick()
  assert.equal(page.data.view.summaryText, '共 3 条 · 2 本书')
  assert.equal(page.data.view.rows.length, 5, '2 个组头 + 3 条书摘')
  assert.equal(page.data.view.rows[0].isGroup, true)
  assert.equal(page.data.view.rows[0].bookTitle, '道德经')
  assert.equal(page.data.view.rows[0].countText, '2 条')
  assert.equal(page.data.view.rows[1].pageText, '第 12 页')
  assert.equal(page.data.view.rows[1].noteText, '上善若水')
  assert.equal(page.data.view.rows[2].noteText, '（无备注，只有页码书签）')
  assert.equal(page.data.view.showEmpty, false)

  // 2) 关键词筛选书名 / 备注；无匹配显示 noMatch
  page.onKeywordInput({ detail: { value: '了凡' } })
  assert.equal(page.data.view.summaryText, '匹配 1 条 · 1 本书')
  assert.equal(page.data.view.rows.length, 2)
  page.onKeywordInput({ detail: { value: '上善' } })
  assert.equal(page.data.view.summaryText, '匹配 1 条 · 1 本书')
  page.onKeywordInput({ detail: { value: '不存在' } })
  assert.equal(page.data.view.showNoMatch, true)
  assert.equal(page.data.view.rows.length, 0)
  page.clearKeyword()
  assert.equal(page.data.view.rows.length, 5)

  // 3) 删除：确认后调 removeFabushiBookmark，再加载列表
  const before = calls.filter((c) => c.name === 'getMyFabushiBookmarks').length
  page.removeBookmark({ currentTarget: { dataset: { id: 3 } } })
  await tick()
  const removeCall = calls.find((c) => c.name === 'removeFabushiBookmark')
  assert.ok(removeCall, '删除调用 removeFabushiBookmark')
  assert.deepEqual(removeCall.args, [3])
  assert.equal(calls.filter((c) => c.name === 'getMyFabushiBookmarks').length, before + 1, '删除后刷新列表')
  assert.equal(page.data.view.summaryText, '共 2 条 · 1 本书')
  assert.ok(toasts.includes('已删除'))

  // 4) 继续阅读跳书目页
  page.openBook({ currentTarget: { dataset: { bookId: 3 } } })
  assert.equal(navigations.at(-1), '/pages/fabushi/book/index?id=3')

  // 5) 权限撤回：离开页面
  page._loadedOnce = true
  globalData.permissions = []
  page.onPermissionChanged()
  await new Promise((resolve) => setTimeout(resolve, 350))
  assert.equal(backCount, 1, '无 fabushi:view 返回上一页')

  // 6) 无权限进入：不请求书摘，回首页
  calls.length = 0
  const denied = newPage([])
  await denied.onLoad()
  await tick()
  assert.equal(calls.some((c) => c.name === 'getMyFabushiBookmarks'), false)
  assert.equal(navigations.includes('/pages/home/index'), true)

  console.log('PASS: mobile highlights groups bookmarks by book, filters, deletes, and navigates')
}

main().catch((error) => {
  console.error(error)
  process.exit(1)
})
