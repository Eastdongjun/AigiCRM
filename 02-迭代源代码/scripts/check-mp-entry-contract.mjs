#!/usr/bin/env node
// 小程序入口可达性契约（2026-12-18，BUG-20261218-002 / 003 的防复发）。
// 「入口点了没反应」一共有六种成因，这里每种一条机器检查（纯文本扫描，零依赖，不连网）：
//   [A] 页面地址：写死的页面地址必须在 app.json 里登记；tabBar 页只能 switchTab，其余页面不能 switchTab
//       （check-mobile-navigation-contract.py 只扫 pages/ 目录，这里扫整个小程序目录）
//   [B] 应用中心（pages/app/index.js）：卡片清单、路由表、图标表、副标题表、分组清单五处并行维护，
//       每张卡片的键必须五处都有；路由表里的地址必须是已登记的页面
//   [C] 自定义 tabBar（custom-tab-bar/index.js）：地址清单必须和 app.json 的 tabBar.list 逐项一致
//   [D] 界面事件：wxml 里绑定的处理函数，必须在对应页面 / 组件的脚本里定义
//   [E] 界面参数：处理函数读的 dataset.X，绑定它的界面元素必须传 data-x（代码里合成事件时传的也算）
//   [F] 页面方法：this.xxx() 的 xxx 必须是页面 / 组件自己的方法或挂上去的属性，不能是文件里的普通函数
//   [G] 引入：const { a } = require('…') 解构出来的名字、别名.名字()，被引入的模块必须导出
// 用法：node scripts/check-mp-entry-contract.mjs [--root <小程序目录>] [--json]
// 退出码：0 = 通过；1 = 有违反项；2 = 参数 / 目录不对（fail-closed）。
// 契约自身的行为测试：scripts/test-check-mp-entry-contract.mjs（逐条规则的夹具 + 真实源码树）。
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const HERE = path.dirname(fileURLToPath(import.meta.url))
const DEFAULT_ROOT = path.resolve(HERE, '..', 'aigicrm-miniprogram')
const SKIP_DIRS = new Set(['node_modules', 'miniprogram_npm'])
// 页面实例自带的方法（微信小程序 Page / Component 实例），不是页面脚本里定义的
const BUILTIN_PAGE_METHODS = new Set(('setData getData selectComponent selectAllComponents createSelectorContext getTabBar ' +
  'createMapContext createCanvasContext createVideoContext createInnerAudioContext createCameraContext createLivePlayerContext ' +
  'createLivePusherContext getOpenerEventChannel animate clearAnimation setUpdatePerformanceListener getRelationNodes ' +
  'groupSetData getPageId getProvider triggerEvent selectOwnerComponent createIntersectionObserver').split(' '))

function usage() {
  return `Usage: node scripts/check-mp-entry-contract.mjs [options]

Options:
  --root <dir>   小程序根目录（默认: ../aigicrm-miniprogram）
  --json         输出机器可读 JSON
  -h, --help     显示帮助
`
}

function fail(message, code = 2) {
  process.stderr.write(`ERROR: ${message}\n`)
  process.exit(code)
}

function parseArgs(argv) {
  const options = { root: DEFAULT_ROOT, json: false }
  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i]
    if (arg === '-h' || arg === '--help') {
      process.stdout.write(usage())
      process.exit(0)
    } else if (arg === '--json') {
      options.json = true
    } else if (arg === '--root') {
      const value = argv[i + 1]
      if (!value || value.startsWith('--')) fail('missing value for --root')
      options.root = path.resolve(value)
      i++
    } else fail(`unknown argument: ${arg}\n\n${usage()}`)
  }
  return options
}

function listFiles(dir, out = []) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    if (entry.name.startsWith('.') || SKIP_DIRS.has(entry.name)) continue
    const full = path.join(dir, entry.name)
    if (entry.isDirectory()) listFiles(full, out)
    else out.push(full)
  }
  return out
}

const lineAt = (text, index) => text.slice(0, index).split('\n').length

// ---- 文本扫描的小工具：跳过字符串 / 模板字符串，括号配对，去注释（保持长度和行号不变）----
function skipString(text, i) {
  const quote = text[i]
  i++
  while (i < text.length) {
    if (text[i] === '\\') { i += 2; continue }
    if (text[i] === quote) return i + 1
    if (text[i] === '\n') return i
    i++
  }
  return i
}

function skipTemplate(text, i) {
  i++
  while (i < text.length) {
    if (text[i] === '\\') { i += 2; continue }
    if (text[i] === '`') return i + 1
    if (text[i] === '$' && text[i + 1] === '{') { i = blockEnd(text, i + 1); continue }
    i++
  }
  return i
}

// 返回与 text[open] 配对的右括号之后的位置（text 里不能有注释）
function blockEnd(text, open) {
  let depth = 0
  let i = open
  while (i < text.length) {
    const c = text[i]
    if (c === '\'' || c === '"') { i = skipString(text, i); continue }
    if (c === '`') { i = skipTemplate(text, i); continue }
    if (c === '{' || c === '[' || c === '(') depth++
    else if (c === '}' || c === ']' || c === ')') {
      depth--
      if (depth === 0) return i + 1
    }
    i++
  }
  return text.length
}

function blank(src, out, from, to) {
  for (let k = from; k < to && k < out.length; k++) if (out[k] !== '\n') out[k] = ' '
}

function stripJs(src) {
  const out = src.split('')
  let i = 0
  while (i < src.length) {
    const c = src[i]
    if (c === '\'' || c === '"') { i = skipString(src, i); continue }
    if (c === '`') { i = skipTemplate(src, i); continue }
    if (c === '/' && src[i + 1] === '/') {
      const end = src.indexOf('\n', i)
      const stop = end < 0 ? src.length : end
      blank(src, out, i, stop)
      i = stop
      continue
    }
    if (c === '/' && src[i + 1] === '*') {
      const end = src.indexOf('*/', i + 2)
      const stop = end < 0 ? src.length : end + 2
      blank(src, out, i, stop)
      i = stop
      continue
    }
    i++
  }
  return out.join('')
}

function stripWxml(src) {
  return src.replace(/<!--[\s\S]*?-->/g, (comment) => comment.replace(/[^\n]/g, ' '))
}

// text 里从 anchor（最后一个字符得是左括号）开始的整块内容
function blockAfter(text, anchor) {
  const at = text.indexOf(anchor)
  if (at < 0) return null
  const open = at + anchor.length - 1
  return text.slice(open + 1, blockEnd(text, open) - 1)
}

const stringsIn = (block) => Array.from(block.matchAll(/['"]([A-Za-z0-9_\-/]+)['"]/g), (m) => m[1])
const keysIn = (block) => Array.from(block.matchAll(/([A-Za-z_$][\w$]*)\s*:/g), (m) => m[1])

// ---- wxml：列出每个元素的属性行 ----
function parseWxml(src) {
  const text = stripWxml(src)
  const elements = []
  let i = 0
  while (i < text.length) {
    const lt = text.indexOf('<', i)
    if (lt < 0) break
    if (text[lt + 1] === '/') { i = text.indexOf('>', lt) + 1; continue }
    const head = text.slice(lt, lt + 200).match(/^<([a-zA-Z][\w\-:.]*)/)
    if (!head) { i = lt + 1; continue }
    const attrs = {}
    let j = lt + head[0].length
    while (j < text.length) {
      while (j < text.length && /\s/.test(text[j])) j++
      if (text[j] === '>') { j++; break }
      if (text[j] === '/' && text[j + 1] === '>') { j += 2; break }
      const attr = text.slice(j, j + 300).match(/^([\w:.\-]+)(\s*=\s*)?/)
      if (!attr) { j++; continue }
      const name = attr[1]
      j += attr[0].length
      if (!attr[2]) { attrs[name] = ''; continue }
      const quote = text[j]
      if (quote === '"' || quote === "'") {
        const end = text.indexOf(quote, j + 1)
        attrs[name] = text.slice(j + 1, end)
        j = end + 1
      } else {
        const stop = text.slice(j).search(/[\s>]/)
        const len = stop < 0 ? 0 : stop
        attrs[name] = text.slice(j, j + len)
        j += len
      }
    }
    elements.push({ line: lineAt(text, lt), attrs })
    i = j
  }
  return elements
}

const EVENT_ATTR = /^(?:bind|catch|mut-bind|capture-bind|capture-catch)[:\-]?[A-Za-z]+$/
// 方法定义有两种排版：`  name(e) {` 和把逗号放行首的 `  ,name(e) {`
const METHOD_DEF = /^[ \t]+,?(?:async[ \t]+)?([A-Za-z_$][\w$]*)[ \t]*\([^()\n]*\)[ \t]*\{/gm
const FN_PROP = /^[ \t]+,?([A-Za-z_$][\w$]*)[ \t]*:[ \t]*(?:async[ \t]+)?(?:function\b|\([^)\n]*\)[ \t]*=>|[A-Za-z_$][\w$]*[ \t]*=>)/gm
// const x = e.currentTarget.dataset（右侧到 .dataset 为止，后面不再取属性；可以带 `|| {}`）
const DATASET_ALIAS = /([A-Za-z_$][\w$]*)\s*=\s*[^;\n]*?\.dataset\b(?!\.)(?:\s*\|\|\s*\{\})?\s*(?:;|\n|$)/g
const DOT_PAIR = /([A-Za-z_$][\w$]*)\.([A-Za-z_]\w*)/g
const camelize = (name) => name.replace(/-([a-z])/g, (m, c) => c.toUpperCase())

// 页面 / 组件脚本里的「已定义名字」：对象上的方法、函数值属性、Page/Component 对象里的简写属性（如直接引入的 logout）
function definedNames(text) {
  const names = new Set()
  for (const m of text.matchAll(METHOD_DEF)) names.add(m[1])
  for (const m of text.matchAll(FN_PROP)) names.add(m[1])
  const page = text.match(/^(?:Page|Component)\([ \t]*\{/m)
  if (page) {
    const open = page.index + page[0].length - 1
    const body = text.slice(open, blockEnd(text, open))
    for (const m of body.matchAll(/^ {2}([A-Za-z_$][\w$]*)[ \t]*,?[ \t]*$/gm)) names.add(m[1])
  }
  return names
}

// 找到方法 name 的函数体（左花括号的位置）；找不到返回 -1
function methodBodyStart(text, name) {
  for (const m of text.matchAll(METHOD_DEF)) {
    if (m[1] === name) return m.index + m[0].length - 1
  }
  for (const m of text.matchAll(FN_PROP)) {
    if (m[1] === name) {
      const brace = text.indexOf('{', m.index)
      if (brace >= 0 && brace - m.index < 300) return brace
    }
  }
  return -1
}

// 读参数的地方是不是「可选读法」：!x、x ?、x || 、x === undefined / null / ''
function isOptionalRead(body, start, end) {
  const before = body.slice(Math.max(0, start - 3), start)
  const after = body.slice(end, end + 30)
  return /!\s*$/.test(before) || /^\s*\)?\s*(\|\||\?)/.test(after) || /^\s*(?:!==?|===?)\s*(?:undefined|null|'')/.test(after)
}

// 检查一棵小程序目录，返回违反项。命令行入口在下面的 main()；变异自证脚本 import 的就是这个函数。
export function inspect(root) {
  const app = JSON.parse(fs.readFileSync(path.join(root, 'app.json'), 'utf8'))
  const pages = new Set(Array.isArray(app.pages) ? app.pages : [])
  const tabs = Array.isArray(app.tabBar && app.tabBar.list) ? app.tabBar.list.map((item) => item.pagePath) : []
  const tabSet = new Set(tabs)
  if (pages.size === 0) fail('app.json 里没有页面登记')

  const files = listFiles(root).filter((f) => /\.(js|wxml|json)$/.test(f))
  const jsCount = files.filter((f) => f.endsWith('.js')).length
  if (jsCount === 0) fail('目录里没有脚本文件')

  const rel = (f) => path.relative(root, f).split(path.sep).join('/')
  const raw = new Map()
  const code = new Map()
  for (const f of files) {
    const text = fs.readFileSync(f, 'utf8')
    raw.set(rel(f), text)
    if (f.endsWith('.js')) code.set(rel(f), stripJs(text))
  }
  const violations = []
  const add = (rule, file, line, message) => violations.push({ rule, file, line, message })

  // ---------- [A] 页面地址 ----------
  const PAGE_LITERAL = /['"`](\/pages\/[A-Za-z0-9_\-/]+)/g
  const NAV_LITERAL = /wx\.(navigateTo|redirectTo|switchTab|reLaunch)\s*\(\s*\{\s*url:\s*(['"`])(\/pages\/[A-Za-z0-9_\-/]+)/g
  for (const [file, text] of raw) {
    if (file === 'app.json' || file === 'project.config.json') continue
    const source = file.endsWith('.js') ? code.get(file) : file.endsWith('.wxml') ? stripWxml(text) : text
    for (const m of source.matchAll(PAGE_LITERAL)) {
      const target = m[1].replace(/\/+$/, '')
      if (target === '/pages') continue
      if (!pages.has(target.slice(1))) add('A', file, lineAt(source, m.index), `页面地址没在 app.json 里登记: ${target}`)
    }
    if (!file.endsWith('.js')) continue
    for (const m of source.matchAll(NAV_LITERAL)) {
      // 分组: 1 = 接口名, 2 = 引号, 3 = 地址
      const target = m[3]
      const line = lineAt(source, m.index)
      if (!pages.has(target.slice(1))) continue
      if (tabSet.has(target.slice(1)) && (m[1] === 'navigateTo' || m[1] === 'redirectTo')) {
        add('A', file, line, `${target} 是 tabBar 页，wx.${m[1]} 跳它会被微信拒绝（要用 switchTab）`)
      } else if (!tabSet.has(target.slice(1)) && (m[1] === 'switchTab')) {
        add('A', file, line, `${target} 不是 tabBar 页，wx.switchTab 跳不了（要用 navigateTo）`)
      }
    }
  }

  // ---------- [B] 应用中心 ----------
  const APP_PAGE = 'pages/app/index.js'
  if (code.has(APP_PAGE)) {
    const text = code.get(APP_PAGE)
    const blocks = {
      '卡片清单 const apps = [': blockAfter(text, 'const apps = ['),
      '分组清单 const APP_MODULES = [': blockAfter(text, 'const APP_MODULES = ['),
      '路由表 const routes = {': blockAfter(text, 'const routes = {'),
      'tabBar 分流清单 const tabPages = [': blockAfter(text, 'const tabPages = ['),
      '图标表 const APP_ICONS = {': blockAfter(text, 'const APP_ICONS = {'),
      '副标题表 const TILE_SUBTITLES = {': blockAfter(text, 'const TILE_SUBTITLES = {')
    }
    for (const [label, block] of Object.entries(blocks)) {
      if (block === null) add('B', APP_PAGE, 1, `应用页里找不到「${label}」（结构变了，契约要跟着改）`)
    }
    if (Object.values(blocks).every((block) => block !== null)) {
      const tiles = Array.from(blocks['卡片清单 const apps = ['].matchAll(/\{[^{}]*\}/g), (m) => {
        const key = m[0].match(/\bkey:\s*'([A-Za-z]+)'/)
        return key ? key[1] : null
      }).filter(Boolean)
      if (tiles.length === 0) add('B', APP_PAGE, 1, '应用页的卡片清单里一张卡片都没解析出来（结构变了，契约要跟着改）')
      const routes = Array.from(blocks['路由表 const routes = {'].matchAll(/([A-Za-z_$][\w$]*)\s*:\s*'([^']+)'/g), (m) => ({ key: m[1], url: m[2] }))
      const routeKeys = new Set(routes.map((r) => r.key))
      const tabPages = stringsIn(blocks['tabBar 分流清单 const tabPages = ['])
      const iconKeys = new Set(keysIn(blocks['图标表 const APP_ICONS = {']))
      const subtitleKeys = new Set(keysIn(blocks['副标题表 const TILE_SUBTITLES = {']))
      const moduleTiles = Array.from(blocks['分组清单 const APP_MODULES = ['].matchAll(/\bapps:\s*\[([^\]]*)\]/g))
        .flatMap((m) => stringsIn(m[1]))
      const tileSet = new Set(tiles)
      for (const key of tiles) {
        if (!routeKeys.has(key)) add('B', APP_PAGE, 1, `卡片「${key}」在路由表里没有地址（点了没反应）`)
        if (!iconKeys.has(key)) add('B', APP_PAGE, 1, `卡片「${key}」在图标表 APP_ICONS 里没有（落到兜底圆点）`)
        if (!subtitleKeys.has(key)) add('B', APP_PAGE, 1, `卡片「${key}」在副标题表 TILE_SUBTITLES 里没有`)
      }
      for (const key of moduleTiles) {
        if (!tileSet.has(key)) add('B', APP_PAGE, 1, `分组清单里引用了卡片「${key}」，卡片清单里没有它`)
      }
      for (const route of routes) {
        const target = '/' + route.url.split('?')[0].replace(/^\//, '')
        const isTab = tabSet.has(target.slice(1))
        if (!pages.has(target.slice(1))) add('B', APP_PAGE, 1, `路由表里「${route.key}」指向没登记的页面 ${target}`)
        else if (isTab && tabPages.indexOf(target) < 0) add('B', APP_PAGE, 1, `路由表里「${route.key}」指向 tabBar 页 ${target}，但 tabPages 清单里没有它（会走 navigateTo 被拒）`)
        else if (!isTab && tabPages.indexOf(target) >= 0) add('B', APP_PAGE, 1, `tabPages 清单里的 ${target} 不是 tabBar 页`)
      }
      if (tabPages.join('|') !== tabs.map((t) => '/' + t).join('|')) add('B', APP_PAGE, 1, 'tabPages 清单和 app.json 的 tabBar.list 不一致')
    }
  }

  // ---------- [C] 自定义 tabBar ----------
  const TABBAR = 'custom-tab-bar/index.js'
  if (code.has(TABBAR)) {
    const text = code.get(TABBAR)
    const paths = blockAfter(text, 'const PATHS = [')
    const tabItems = blockAfter(text, 'const TABS = [')
    if (paths === null || tabItems === null) add('C', TABBAR, 1, '自定义 tabBar 里找不到 const PATHS / const TABS（结构变了，契约要跟着改）')
    else {
      const list = stringsIn(paths)
      if (list.join('|') !== tabs.map((t) => '/' + t).join('|')) add('C', TABBAR, 1, `PATHS 清单和 app.json 的 tabBar.list 不一致: [${list.join(', ')}]`)
      if (Array.from(tabItems.matchAll(/\bkey\s*:/g)).length !== list.length) add('C', TABBAR, 1, 'TABS 和 PATHS 的项数不一样')
    }
  }

  // ---------- [D] [E] [F] [G] 页面脚本 ----------
  const exportsCache = new Map()
  // 模块导出的名字；形状认不出来返回 null（表示不查）
  function exportedNames(file, depth = 0) {
    if (exportsCache.has(file)) return exportsCache.get(file)
    let result = null
    const text = code.get(file)
    if (text && depth < 4) {
      const names = new Set()
      let unknown = false
      for (const m of text.matchAll(/module\.exports\s*=\s*(?:Object\.freeze\()?\{([^}]*)\}/g)) {
        for (const entry of m[1].split(',')) {
          const name = entry.match(/^\s*(['"]?)([A-Za-z_$][\w$]*)\1\s*(?::|$)/)
          if (name) names.add(name[2])
        }
      }
      for (const m of text.matchAll(/Object\.assign\(\s*module\.exports\s*,\s*\{([^}]*)\}/g)) {
        for (const entry of m[1].split(',')) {
          const name = entry.match(/^\s*(['"]?)([A-Za-z_$][\w$]*)\1\s*(?::|$)/)
          if (name) names.add(name[2])
        }
      }
      for (const m of text.matchAll(/(?:module\.)?exports\.([A-Za-z_$][\w$]*)\s*=/g)) names.add(m[1])
      for (const m of text.matchAll(/module\.exports\s*=\s*require\(\s*(['"])(\.[^'"]+)\1\s*\)/g)) {
        const target = resolveRequire(file, m[2])
        const inner = target ? exportedNames(target, depth + 1) : null
        if (inner) for (const name of inner) names.add(name)
        else unknown = true
      }
      // module.exports = 函数 / 变量 之类形状认不出的，不查（fail-open 只针对这一个模块，不猜）。
      // 先把等号右边切出来再判，别用前瞻：等号后面有空格时前瞻会被回溯绕过去
      for (const statement of text.matchAll(/module\.exports\s*=\s*([^\n]+)/g)) {
        const right = statement[1]
        if (!/^(?:Object\.freeze\(|Object\.assign\(|require\(|\{)/.test(right)) unknown = true
      }
      if (names.size > 0 && !unknown) result = names
    }
    exportsCache.set(file, result)
    return result
  }
  function resolveRequire(fromFile, target) {
    if (!target.startsWith('.')) return null
    const base = path.posix.normalize(path.posix.join(path.posix.dirname(fromFile), target))
    for (const candidate of [base, base + '.js', base + '/index.js']) if (code.has(candidate)) return candidate
    return null
  }

  for (const file of Array.from(code.keys()).sort()) {
    const text = code.get(file)
    const names = definedNames(text)

    // [G] 引入的名字必须真的导出（分组: 解构处 1 = 花括号里的名字, 2 = 引号, 3 = 相对路径）
    for (const m of text.matchAll(/const\s*\{([^}]*)\}\s*=\s*require\(\s*(['"])(\.[^'"]+)\2\s*\)/g)) {
      const target = resolveRequire(file, m[3])
      const exported = target ? exportedNames(target) : null
      if (!exported) continue
      for (const entry of m[1].split(',')) {
        const name = entry.match(/^\s*([A-Za-z_$][\w$]*)\s*(:|$)/)
        if (name && !exported.has(name[1])) add('G', file, lineAt(text, m.index), `从 ${m[3]} 解构 ${name[1]}，该模块没有导出这个名字`)
      }
    }
    const aliases = new Map()
    for (const m of text.matchAll(/const\s+([A-Za-z_$][\w$]*)\s*=\s*require\(\s*(['"])(\.[^'"]+)\2\s*\)/g)) aliases.set(m[1], m[3])
    if (aliases.size > 0) {
      for (const [alias, target] of aliases) {
        const exported = exportedNames(resolveRequire(file, target) || '')
        if (!exported) continue
        for (const m of text.matchAll(DOT_PAIR)) {
          if (m[1] === alias && text[m.index + m[0].length] === '(' && !exported.has(m[2])) {
            add('G', file, lineAt(text, m.index), `${alias}.${m[2]}() —— ${target} 没有导出这个名字`)
          }
        }
      }
    }

    // [D] [E] wxml 事件绑定 + 界面参数
    const wxmlFile = file.replace(/\.js$/, '.wxml')
    if (raw.has(wxmlFile)) {
      const provided = new Map()
      for (const el of parseWxml(raw.get(wxmlFile))) {
        const handlers = Object.keys(el.attrs).filter((name) => EVENT_ATTR.test(name))
        if (handlers.length === 0) continue
        const datasetNames = Object.keys(el.attrs).filter((name) => name.startsWith('data-')).map((name) => camelize(name.slice(5)))
        for (const attr of handlers) {
          const handler = el.attrs[attr].replace(/^\{\{|\}\}$/g, '').trim()
          if (!handler || handler.includes('{{')) continue
          if (!names.has(handler)) add('D', wxmlFile, el.line, `${attr}="${handler}" —— 脚本里没有这个处理函数（点了没反应）`)
          if (!provided.has(handler)) provided.set(handler, new Set())
          for (const name of datasetNames) provided.get(handler).add(name)
        }
      }
      // 代码里合成事件传的参数
      for (const m of text.matchAll(/\.([A-Za-z_$][\w$]*)\(\{\s*currentTarget:\s*\{\s*dataset:\s*\{([^}]*)\}/g)) {
        const set = provided.get(m[1])
        if (!set) continue
        for (const piece of m[2].split(',')) {
          const name = piece.match(/^\s*([A-Za-z_$][\w$]*)\s*(:|$)/)
          if (name) set.add(name[1])
        }
      }
      for (const [handler, set] of provided) {
        const start = methodBodyStart(text, handler)
        if (start < 0) continue
        const body = text.slice(start, blockEnd(text, start))
        const aliasesDataset = Array.from(body.matchAll(DATASET_ALIAS), (m) => m[1])
        // 同一个参数只要有一处是可选读法（!x / x ? / x || / x === undefined），就按可选算
        const readNames = new Set()
        const optionalNames = new Set()
        for (const m of body.matchAll(DOT_PAIR)) {
          if (m[1] !== 'dataset' && aliasesDataset.indexOf(m[1]) < 0) continue
          readNames.add(m[2])
          if (set.has(m[2]) || isOptionalRead(body, m.index, m.index + m[0].length)) optionalNames.add(m[2])
        }
        for (const name of readNames) {
          if (optionalNames.has(name)) continue
          add('E', wxmlFile, 0, `处理函数 ${handler}（${file}）读了 dataset.${name}，绑定它的界面元素没有传 data-${name}（代码里合成事件也没传）`)
        }
      }
    }

    // [F] this.xxx() 必须是页面方法
    if (!/^(?:Page|Component)\(/m.test(text)) continue
    const known = new Set([...names, ...BUILTIN_PAGE_METHODS])
    for (const m of text.matchAll(/this\.([A-Za-z_$][\w$]*)\s*=[^=]/g)) known.add(m[1])
    for (const m of text.matchAll(/this\.([A-Za-z_$][\w$]*)\s*\(/g)) {
      if (!known.has(m[1])) add('F', file, lineAt(text, m.index), `this.${m[1]}() —— 页面上没有这个方法（文件里的普通函数要用名字直接调，或挂到 this 上）`)
    }
  }

  violations.sort((a, b) => a.rule.localeCompare(b.rule) || a.file.localeCompare(b.file) || a.line - b.line)
  return { violations, files: files.length, pages: pages.size }
}

function main() {
  const options = parseArgs(process.argv.slice(2))
  let root = options.root
  try {
    root = fs.realpathSync(options.root)
  } catch (error) {
    fail(`目录不存在: ${options.root}`)
  }
  if (!fs.statSync(root).isDirectory()) fail(`不是目录: ${options.root}`)
  if (!fs.existsSync(path.join(root, 'app.json'))) fail(`不是小程序目录（缺 app.json）: ${options.root}`)
  const { violations, files, pages } = inspect(root)
  if (options.json) {
    process.stdout.write(JSON.stringify({ ok: violations.length === 0, root, files, violations }, null, 2) + '\n')
  } else {
    for (const v of violations) console.log(`FAIL [${v.rule}] ${v.file}${v.line ? ':' + v.line : ''} ${v.message}`)
    if (violations.length === 0) {
      console.log(`PASS: check-mp-entry-contract —— ${files} 个文件 / ${pages} 个登记页面，入口都通向已登记的页面，界面事件、参数、页面方法、引入都对得上`)
    } else {
      console.log(`FAIL: check-mp-entry-contract —— ${violations.length} 项`)
    }
  }
  process.exit(violations.length === 0 ? 0 : 1)
}

// 直接运行（node scripts/check-mp-entry-contract.mjs）才执行；被别的脚本 import 时不执行
if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) main()
