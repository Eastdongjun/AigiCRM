#!/usr/bin/env node
// check-mp-entry-contract.mjs 的行为测试（2026-12-18，BUG-20261218-002 / 003 防复发）。
// 在临时目录里搭一棵最小的小程序树，逐个场景运行契约脚本，判定只认退出码与输出里点名的词。
// 每条规则都有「改坏会红」的夹具和「不该红的写法」的对照组；最后对真实源码树跑一次。
// 用法: node scripts/test-check-mp-entry-contract.mjs
import fs from 'node:fs'
import path from 'node:path'
import os from 'node:os'
import { spawnSync } from 'node:child_process'
import { fileURLToPath } from 'node:url'

const HERE = path.dirname(fileURLToPath(import.meta.url))
const CONTRACT = path.join(HERE, 'check-mp-entry-contract.mjs')
const REAL_ROOT = path.resolve(HERE, '..', 'aigicrm-miniprogram')
const WORK = fs.mkdtempSync(path.join(os.tmpdir(), 'mp-entry-contract-'))

let passed = 0
let failed = 0
function runCase(label, expectExit, expectWords, root = WORK) {
  const result = spawnSync(process.execPath, [CONTRACT, '--root', root], { encoding: 'utf8' })
  const output = (result.stdout || '') + (result.stderr || '')
  const wordsFound = expectWords.every((word) => output.includes(word))
  if (result.status === expectExit && wordsFound) {
    passed++
    console.log(`PASS ${label}`)
  } else {
    failed++
    console.log(`FAIL ${label} — 期望退出码 ${expectExit}${expectWords.length ? `、输出含 [${expectWords.join(' ')}]` : ''}; 实际退出码 ${result.status}, 输出: ${output.trim().split('\n').slice(0, 4).join(' | ')}`)
  }
}

const APP_JSON = JSON.stringify({
  pages: ['pages/home/index', 'pages/app/index', 'pages/a/index', 'pages/a/detail/index'],
  tabBar: { list: [{ pagePath: 'pages/home/index' }, { pagePath: 'pages/app/index' }] }
})

// 合格的应用页：卡片清单、路由表、图标表、副标题表、分组清单五处一致
const APP_PAGE_GOOD = `const APP_ICONS = {
  home: '首',
  detail: '详'
}

const TILE_SUBTITLES = {
  home: '首页',
  detail: '详情'
}

const APP_MODULES = [
  { key: 'g1', title: '组一', subtitle: 'x', apps: ['home', 'detail'] }
]

Page({
  data: { apps: [] },
  computeApps() {
    const apps = [
      { key: 'home', title: '首页', subtitle: '首页', color: 'blue', permission: 'home:view' },
      { key: 'detail', title: '详情', subtitle: '详情', color: 'blue', permission: 'detail:view' }
    ]
    this.setData({ apps })
  },

  openApp(e) {
    const key = e.currentTarget.dataset.key
    const routes = { home: '/pages/home/index', detail: '/pages/a/detail/index' }
    const tabPages = ['/pages/home/index', '/pages/app/index']
    const url = routes[key]
    if (!url) return
    if (tabPages.indexOf(url) >= 0) {
      wx.switchTab({ url })
    } else {
      wx.navigateTo({ url })
    }
  }
})
`

const TABBAR_GOOD = `const TABS = [
  { key: 'home', title: '首页', permission: null },
  { key: 'app', title: '应用', permission: null }
]
const PATHS = [
  '/pages/home/index',
  '/pages/app/index'
]
`

const PAGE_A_GOOD = `const { alpha, beta } = require('./util')
const api = require('./api')
Page({
  data: { rows: [] },
  noop() {},
  onTap(e) {
    this.setData({ rows: [] })
    this.load(e.currentTarget.dataset.id)
  },
  load(id) {
    return api.fetch(id) && alpha() && beta()
  },
  onAlias(e) {
    const dataset = e.currentTarget.dataset
    return dataset.name
  },
  onOptional(e) {
    const item = this.data.rows[Number(e.currentTarget.dataset.index) || 0]
    return item
  }
})
`

const PAGE_A_WXML_GOOD = `<view bindtap="onTap" data-id="1">a</view>
<view bindtap="onAlias" data-name="x">b</view>
<view catchtap="noop">c</view>
<view bindtap="onOptional" data-index="2">d</view>
`

function reset(overrides = {}) {
  fs.rmSync(WORK, { recursive: true, force: true })
  fs.mkdirSync(WORK, { recursive: true })
  const fixtures = Object.assign({
    'app.json': APP_JSON,
    'pages/home/index.js': "Page({ data: {}, onLoad() { wx.switchTab({ url: '/pages/app/index' }); wx.navigateTo({ url: '/pages/a/detail/index?id=1' }) } })\n",
    'pages/app/index.js': APP_PAGE_GOOD,
    'pages/a/index.js': PAGE_A_GOOD,
    'pages/a/index.wxml': PAGE_A_WXML_GOOD,
    'pages/a/util.js': "function alpha() {}\nmodule.exports = Object.assign(module.exports, { alpha })\nexports.beta = () => 1\n",
    'pages/a/api.js': "module.exports = require('./api2')\n",
    'pages/a/api2.js': 'module.exports = { fetch: () => 1 }\n',
    'custom-tab-bar/index.js': TABBAR_GOOD
  }, overrides)
  for (const [name, content] of Object.entries(fixtures)) {
    const target = path.join(WORK, name)
    fs.mkdirSync(path.dirname(target), { recursive: true })
    fs.writeFileSync(target, content)
  }
}

const replaceIn = (name, from, to) => {
  const file = path.join(WORK, name)
  const text = fs.readFileSync(file, 'utf8')
  if (!text.includes(from)) throw new Error(`夹具里找不到要替换的片段: ${name} / ${from}`)
  fs.writeFileSync(file, text.replace(from, to))
}

try {
  // ① 合格的最小树
  reset()
  runCase('合格的最小树通过', 0, ['PASS'])

  // ② [A] 写死的页面地址没登记
  reset()
  replaceIn('pages/home/index.js', '/pages/a/detail/index?id=1', '/pages/nowhere/index?id=1')
  runCase('[A] 页面地址没登记 → 红', 1, ['[A]', '/pages/nowhere/index'])

  // ③ [A] tabBar 页用 navigateTo / 非 tabBar 页用 switchTab
  reset()
  replaceIn('pages/home/index.js', "wx.switchTab({ url: '/pages/app/index' }); wx.navigateTo({ url: '/pages/a/detail/index?id=1' })", "wx.navigateTo({ url: '/pages/app/index' }); wx.switchTab({ url: '/pages/a/detail/index' })")
  runCase('[A] tabBar 页用 navigateTo、普通页用 switchTab → 红 2 项', 1, ['2 项', '要用 switchTab', '要用 navigateTo'])

  // ④ [A] pages/ 以外的目录也扫
  reset({ 'utils/nav.js': "function go() { wx.navigateTo({ url: '/pages/ghost/index' }) }\nmodule.exports = { go }\n" })
  runCase('[A] utils/ 里没登记的地址也认得出', 1, ['[A]', 'utils/nav.js', '/pages/ghost/index'])

  // ⑤ [B] 卡片在路由表里没有地址（法布施卡片那一个）
  reset()
  replaceIn('pages/app/index.js', "const routes = { home: '/pages/home/index', detail: '/pages/a/detail/index' }", "const routes = { home: '/pages/home/index' }")
  runCase('[B] 卡片没有路由 → 红', 1, ['[B]', '卡片「detail」在路由表里没有地址'])

  // ⑥ [B] 图标表 / 副标题表缺键（激励统计那一个）
  reset()
  replaceIn('pages/app/index.js', "  home: '首',\n", '')
  replaceIn('pages/app/index.js', "  home: '首页',\n", '')
  runCase('[B] 图标表、副标题表缺键 → 红 2 项', 1, ['[B]', 'APP_ICONS', 'TILE_SUBTITLES'])

  // ⑦ [B] 路由表指向没登记的页面 / tabBar 页不在 tabPages 里
  reset()
  replaceIn('pages/app/index.js', "detail: '/pages/a/detail/index'", "detail: '/pages/void/index'")
  replaceIn('pages/app/index.js', "const tabPages = ['/pages/home/index', '/pages/app/index']", "const tabPages = ['/pages/app/index']")
  runCase('[B] 路由指向没登记的页面、tab 页不在 tabPages 里 → 红 2 项', 1, ['[B]', '/pages/void/index', 'tabPages 清单里没有它'])

  // ⑧ [B] 分组清单引用了清单里没有的卡片
  reset()
  replaceIn('pages/app/index.js', "apps: ['home', 'detail']", "apps: ['home', 'detail', 'ghostTile']")
  runCase('[B] 分组引用了不存在的卡片 → 红', 1, ['[B]', 'ghostTile'])

  // ⑨ [C] 自定义 tabBar 的地址清单和 app.json 不一致
  reset()
  replaceIn('custom-tab-bar/index.js', "'/pages/app/index'", "'/pages/a/index'")
  runCase('[C] tabBar 地址清单不一致 → 红', 1, ['[C]', 'PATHS 清单和 app.json 的 tabBar.list 不一致'])

  // ⑩ [D] wxml 绑定了脚本里没有的处理函数
  reset()
  replaceIn('pages/a/index.wxml', 'bindtap="onTap"', 'bindtap="onTapMissing"')
  runCase('[D] 处理函数没定义 → 红', 1, ['[D]', 'bindtap="onTapMissing"'])

  // ⑪ [D] 把逗号放行首的方法写法认得出（不误报）
  reset({ 'pages/a/index.js': "Page({\n  data: {},\n  ,openForm() { wx.navigateTo({ url: '/pages/a/detail/index' }) }\n})\n", 'pages/a/index.wxml': '<view bindtap="openForm">a</view>\n' })
  runCase('[D] 逗号在行首的方法算已定义（不误报）', 0, ['PASS'])

  // ⑫ [E] 处理函数读了界面没传的参数
  reset()
  replaceIn('pages/a/index.wxml', 'data-id="1"', '')
  runCase('[E] 读了的参数界面没传 → 红', 1, ['[E]', 'dataset.id'])

  // ⑬ [E] 别名读法 + 可选读法 + 代码里合成事件传参（都不误报）
  reset()
  replaceIn('pages/a/index.js', '  onOptional(e) {', "  onSynthetic(e) {\n    return this.onTap({ currentTarget: { dataset: { id: 9 } } })\n  },\n  onOptional(e) {")
  runCase('[E] 别名、可选读法、合成事件都不误报', 0, ['PASS'])

  // ⑭ [F] this.xxx() 调了页面上没有的方法（激励上传 onShow 那一个）
  reset()
  replaceIn('pages/a/index.js', 'Page({', 'function currentUserId() { return 1 }\nPage({')
  replaceIn('pages/a/index.js', '  noop() {},', '  noop() {\n    this.currentUserId()\n  },')
  runCase('[F] this.调用了文件里的普通函数 → 红', 1, ['[F]', 'this.currentUserId()'])

  // ⑮ [F] 页面方法、挂到 this 上的属性、实例自带方法都不误报
  reset()
  replaceIn('pages/a/index.js', '  noop() {},', '  noop() {\n    this._pick = () => 1\n    this._pick()\n    this.selectComponent("#x")\n  },')
  runCase('[F] 页面方法 / 挂上去的属性 / 实例自带方法不误报', 0, ['PASS'])

  // ⑯ [G] 解构出来的名字模块没导出
  reset()
  replaceIn('pages/a/util.js', 'exports.beta = () => 1', 'exports.gamma = () => 1')
  runCase('[G] 解构了没导出的名字 → 红', 1, ['[G]', './util 解构 beta'])

  // ⑰ [G] 别名.名字() 没导出（api.js 是再导出 api2 的，名字要顺着查到 api2）
  reset()
  replaceIn('pages/a/index.js', 'api.fetch(id)', 'api.remove(id)')
  runCase('[G] 别名调了没导出的名字 → 红', 1, ['[G]', 'api.remove()', './api 没有导出'])

  // ⑱ [G] 形状认不出的模块不查（module.exports = 函数）
  reset({ 'pages/a/api.js': 'module.exports = function fetch() {}\n' })
  runCase('[G] 导出形状认不出的模块不误报', 0, ['PASS'])

  // ⑲ 目录不对 → 退出码 2
  reset()
  fs.rmSync(path.join(WORK, 'app.json'))
  runCase('缺 app.json → 退出码 2', 2, ['不是小程序目录'])

  // ⑳ 真实源码树
  runCase('真实源码树通过', 0, ['PASS'], REAL_ROOT)
} finally {
  fs.rmSync(WORK, { recursive: true, force: true })
}

console.log(`\n${passed} PASS / ${failed} FAIL`)
process.exit(failed === 0 ? 0 : 1)
