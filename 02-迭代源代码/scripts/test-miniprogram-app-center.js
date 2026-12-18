#!/usr/bin/env node
// 【BUG-20261218-002 回归】应用中心：每张卡片点了都必须跳到一个已登记的页面（Node 桩，不依赖开发者工具）
//
// 缺陷: pages/app/index.js 的 openApp 靠 routes 路由表找地址，路由表里从来没有 fabushi（2026-11-15 加卡片时漏了），
// 点「法布施」卡片走到 `if (!url) return` 就静默返回。图标表 / 副标题表和卡片清单是三张并行维护的表，
// 两张表都只有 14 个键，「激励统计」的图标落到兜底圆点。线上 2.0.0 与 2.0.2-rc4 都有。
//
// 本测试钉住:
//   ①权限给全时每张卡片都在，每张点一下恰好触发一次跳转，目标页在 app.json 里登记过；
//   ②目标是底部 tab 页的走 switchTab，其余走 navigateTo；
//   ③「法布施」卡片 → switchTab /pages/fabushi/index；
//   ④图标表、副标题表覆盖全部卡片（图标不是兜底圆点，副标题不为空）；
//   ⑤每个分组都有卡片，每张卡片恰好属于一个分组；
//   ⑥只有法布施查看权限的账号：只看到法布施一张卡，点了照常跳转。
// 所有 wx.* 都是桩，不发真实请求；不依赖"今天"的日期。
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const MP_ROOT = path.join(__dirname, '..', 'aigicrm-miniprogram')
const PAGE_FILE = path.join(MP_ROOT, 'pages', 'app', 'index.js')

const navigations = []
let app

function resetApp(permissions, currentUser) {
  navigations.length = 0
  app = {
    globalData: {
      demoMode: false,
      apiBaseUrl: 'https://api.test',
      currentUser: currentUser || { id: 2, username: 'member', roles: ['0'] },
      permissions: permissions || [],
      permissionsLoaded: true,
      permissionRefreshPromise: null
    }
  }
  global.getApp = () => app
}

global.wx = {
  request(opts) {
    // 本页不靠网络；万一有请求，回一个最小的成功响应
    if (opts && typeof opts.success === 'function') {
      opts.success({ statusCode: 200, data: { code: 200, data: { permissions: [] } }, header: {} })
    }
  },
  getStorageSync: () => 'tok',
  setStorageSync: () => {},
  removeStorageSync: () => {},
  showToast: () => {},
  showModal: () => {},
  switchTab: (opts) => navigations.push({ api: 'switchTab', url: opts && opts.url }),
  redirectTo: (opts) => navigations.push({ api: 'redirectTo', url: opts && opts.url }),
  navigateTo: (opts) => navigations.push({ api: 'navigateTo', url: opts && opts.url }),
  navigateBack: () => {},
  getAccountInfoSync: () => ({ miniProgram: { envVersion: 'develop' } })
}
global.getCurrentPages = () => [{ route: 'pages/app/index' }]
global.Component = (cfg) => cfg

// ---- 抓取页面配置（字面量路径 require，与其它 test-miniprogram-*.js 同款）----
let config = null
global.Page = (cfg) => { config = cfg }
require('../aigicrm-miniprogram/pages/app/index.js')
assert.ok(config, '应用页配置已捕获')

const appJson = JSON.parse(fs.readFileSync(path.join(MP_ROOT, 'app.json'), 'utf8'))
const registered = new Set(appJson.pages)
const tabs = new Set(appJson.tabBar.list.map((item) => item.pagePath))
const pageSource = fs.readFileSync(PAGE_FILE, 'utf8')

function tableKeys(name) {
  let body = null
  for (const match of pageSource.matchAll(/const (APP_ICONS|TILE_SUBTITLES) = \{([\s\S]*?)\n\}/g)) {
    if (match[1] === name) body = match[2]
  }
  assert.ok(body !== null, '页面里应当有表 ' + name)
  return body.split('\n').map((line) => line.match(/^\s*([A-Za-z]+):/)).filter(Boolean).map((match) => match[1])
}

function buildPage() {
  return Object.assign({}, config, {
    data: JSON.parse(JSON.stringify(config.data)),
    setData(patch, callback) {
      Object.assign(this.data, patch)
      if (typeof callback === 'function') callback()
    }
  })
}

function tap(page, key) {
  navigations.length = 0
  page.openApp({ currentTarget: { dataset: { key } } })
  return navigations.slice()
}

async function main() {
  let passed = 0
  const ok = (name) => { passed++; console.log('PASS: ' + name) }

  // ---- 管理员：全部卡片可见 ----
  resetApp([], { id: 1, username: 'admin', roles: ['admin'] })
  let page = buildPage()
  page.computeApps()
  const tiles = page.data.apps
  const keys = tiles.map((tile) => tile.key)
  assert.ok(Array.isArray(tiles) && tiles.length >= 15, '管理员应当看到全部应用卡片（实际 ' + (tiles ? tiles.length : 0) + ' 张）')
  assert.equal(new Set(keys).size, keys.length, '卡片键不重复')
  assert.ok(keys.indexOf('fabushi') >= 0, '卡片清单里有法布施')

  for (const key of keys) {
    const navs = tap(page, key)
    assert.equal(navs.length, 1, '点「' + key + '」卡片应当恰好跳转一次（实际 ' + navs.length + ' 次）')
    const nav = navs[0]
    const base = String(nav.url || '').split('?')[0].replace(/^\//, '')
    assert.ok(registered.has(base), '「' + key + '」卡片跳向的页面 ' + nav.url + ' 没有在 app.json 里登记')
    const expectedApi = tabs.has(base) ? 'switchTab' : 'navigateTo'
    assert.equal(nav.api, expectedApi, '「' + key + '」卡片跳 ' + nav.url + ' 应当用 ' + expectedApi + '（实际 ' + nav.api + '）')
  }
  ok('① 权限给全时每张卡片点了都恰好跳转一次，目标页都已登记（' + keys.length + ' 张）')
  ok('② 底部 tab 页走 switchTab，其余走 navigateTo')

  assert.deepEqual(tap(page, 'fabushi'), [{ api: 'switchTab', url: '/pages/fabushi/index' }])
  ok('③ 「法布施」卡片 → switchTab /pages/fabushi/index')

  const entries = (page.data.appView && page.data.appView.entries) || []
  assert.equal(entries.length, keys.length, '视图里的卡片数应当等于清单里的卡片数')
  for (const entry of entries) {
    assert.ok(typeof entry.iconText === 'string' && entry.iconText.trim() && entry.iconText !== '•',
      '「' + entry.key + '」卡片的图标落到了兜底圆点（图标表 APP_ICONS 里没有它）')
    assert.ok(typeof entry.tileSubtitle === 'string' && entry.tileSubtitle.trim(), '「' + entry.key + '」卡片没有副标题')
  }
  for (const key of keys) {
    assert.ok(tableKeys('APP_ICONS').indexOf(key) >= 0, '图标表 APP_ICONS 里没有「' + key + '」')
    assert.ok(tableKeys('TILE_SUBTITLES').indexOf(key) >= 0, '副标题表 TILE_SUBTITLES 里没有「' + key + '」')
  }
  ok('④ 图标表、副标题表覆盖全部卡片，没有卡片落到兜底')

  const groups = (page.data.appView && page.data.appView.groups) || []
  assert.ok(groups.length >= 1, '至少有一个分组')
  for (const group of groups) {
    assert.ok(group.entries.length >= 1, '分组「' + group.title + '」里没有卡片')
  }
  const grouped = groups.reduce((all, group) => all.concat(group.entries.map((entry) => entry.key)), []).sort()
  assert.deepEqual(grouped, keys.slice().sort(), '每张卡片应当恰好出现在一个分组里')
  ok('⑤ 每个分组都有卡片，每张卡片恰好属于一个分组（' + groups.length + ' 个分组）')

  // ---- 普通账号：只有法布施查看权限 ----
  resetApp(['fabushi:view'])
  page = buildPage()
  page.computeApps()
  assert.deepEqual(page.data.apps.map((tile) => tile.key), ['fabushi'], '只有法布施查看权限时应当只看到法布施一张卡')
  assert.deepEqual(tap(page, 'fabushi'), [{ api: 'switchTab', url: '/pages/fabushi/index' }])
  ok('⑥ 只有法布施查看权限的账号：只见法布施卡片，点了照常跳转')

  console.log('PASS: test-miniprogram-app-center (' + passed + ' 条)')
}

main().catch((error) => {
  console.error('FAIL: test-miniprogram-app-center')
  console.error(error && error.stack ? error.stack : error)
  process.exit(1)
})
