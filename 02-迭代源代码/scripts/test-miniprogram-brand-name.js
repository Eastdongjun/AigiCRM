#!/usr/bin/env node
// 系统名称按年换生肖（小程序 utils/brand-name.js）·单元测试（2026-12-13，先红后绿）
// 缘起: 12-12 晚反馈「系统名字 有必要修改成运筹羊年了。PC端和微信小程序都改」。名称存成带「{生肖}」的模板，
//   显示时按当天换成当年的生肖——公历 1 月 1 日自己换，以后不用为了改名字发版本。
//   和后端 ZodiacNameResolver 是同一个算法（Java 那边另有单测）。这里在 node 下驱动真实的模块；日期都由用例给，不依赖「今天」。
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const brand = require('../aigicrm-miniprogram/utils/brand-name')
const config = require('../aigicrm-miniprogram/config/env')

// 小程序源码目录里的一个文件（rel 是相对小程序源码目录的路径）
const sourceFile = (rel) => path.join(__dirname, '..', 'aigicrm-miniprogram', rel)
const read = (rel) => fs.readFileSync(sourceFile(rel), 'utf-8')
const day = (year, month, date) => new Date(year, month - 1, date)

// 小程序源码目录下的 js / wxml / json（依赖包不算）
function sourceFiles(dir, out = []) {
  for (const name of fs.readdirSync(dir)) {
    if (name === 'node_modules' || name === 'miniprogram_npm') continue
    const full = path.join(dir, name)
    if (fs.statSync(full).isDirectory()) sourceFiles(full, out)
    else if (/\.(js|wxml|json)$/.test(name)) out.push(full)
  }
  return out
}

let passed = 0
const check = (name, fn) => { fn(); passed++; console.log('  ok  ' + name) }

check('生肖: 12 个年份轮一遍（2020 鼠 … 2031 猪），和后端 ZodiacNameResolver 同一张表', () => {
  const zodiac = ['鼠', '牛', '虎', '兔', '龙', '蛇', '马', '羊', '猴', '鸡', '狗', '猪']
  assert.deepEqual(zodiac.map((_, i) => brand.zodiacOf(day(2020 + i, 6, 1))), zodiac, '12 个年份轮一遍（2020 鼠 … 2031 猪）')
  assert.equal(brand.zodiacOf(day(2008, 1, 1)), '鼠', '更早的年份也对得上（2008 是鼠年）')
})

check('换年: 12-31 还是旧的一年，1 月 1 日就是新的一年（按公历，不看农历）', () => {
  assert.equal(brand.resolveName('运筹{生肖}年', day(2026, 12, 31)), '运筹马年', '换年: 12-31 还是旧的一年')
  assert.equal(brand.resolveName('运筹{生肖}年', day(2027, 1, 1)), '运筹羊年', '换年: 1 月 1 日就是新的一年')
})

check('模板里没有占位符的原样返回；占位符出现几次换几次；空值原样返回，不抛错', () => {
  assert.equal(brand.resolveName('市场资源管理系统', day(2027, 5, 1)), '市场资源管理系统', '模板里没有占位符的原样返回')
  assert.equal(brand.resolveName('{生肖}年 · {生肖}', day(2027, 5, 1)), '羊年 · 羊', '占位符出现几次换几次')
  assert.equal(brand.resolveName('', day(2027, 5, 1)), '', '空字符串原样返回')
  assert.equal(brand.resolveName(null, day(2027, 5, 1)), null, 'null 原样返回')
  assert.equal(brand.resolveName(undefined, day(2027, 5, 1)), undefined, 'undefined 原样返回')
})

check('小程序里的名称是带占位符的模板；brandName() 按日期换好；没给日期、或日期无效时按今天', () => {
  assert.equal(config.appName, '运筹{生肖}年', 'config.env.appName 是模板')
  assert.equal(brand.brandName(day(2026, 3, 1)), '运筹马年', 'brandName() 按日期换：2026 年')
  assert.equal(brand.brandName(day(2027, 3, 1)), '运筹羊年', 'brandName() 按日期换：2027 年')
  const now = new Date()
  // 没给日期、或日期无效: 先钉「不抛错」, 再钉「按今天」——直接断言相等的话, 抛出来的错会先于带说明的那一句, 输出里就说不清是哪一条
  assert.doesNotThrow(() => brand.brandName(), '没给日期按今天')
  assert.equal(brand.brandName(), brand.resolveName('运筹{生肖}年', now), '没给日期按今天')
  assert.doesNotThrow(() => brand.brandName(new Date('not a date')), '日期无效时按今天')
  assert.equal(brand.brandName(new Date('not a date')), brand.resolveName('运筹{生肖}年', now), '日期无效时按今天')
})

check('显示名称的地方都经 brandName()：启动时的名称与转发标题、首页、登录页；页面里没有写死的名称；导航栏默认标题是通称', () => {
  const appJs = read('app.js')
  assert.ok(appJs.includes("require('./utils/brand-name')"), 'app.js 引了 brand-name')
  assert.equal(appJs.includes('config.appName'), false, 'app.js 不再直接拿模板当名称')
  assert.ok(appJs.includes('appName: brandName(),'), '启动时的名称')
  const share = appJs.slice(appJs.indexOf('onShareAppMessage = function'))
  assert.ok(share.includes('title: brandName()'), '转发标题在转发的时候算')

  const homeJs = read('pages/home/index.js')
  assert.ok(homeJs.includes('appName: brandName(),'), '首页的初值')
  assert.ok(homeJs.includes('appName: app.globalData.appName || brandName()'), '首页进页面时取名称')
  assert.equal(homeJs.includes("'AIGICRM'"), false, '首页没有写死的名称')

  const loginJs = read('pages/login/index.js')
  const loginWxml = read('pages/login/index.wxml')
  assert.ok(loginJs.includes('brandName: brandName(),'), '登录页显示的文字由 buildLoginView 给')
  assert.ok(loginWxml.includes('<view class="hero-title login-title">{{loginView.brandName}}</view>'), '登录页标题读 loginView.brandName')
  assert.equal(loginWxml.includes('AIGICRM'), false, '登录页没有写死的名称')

  assert.equal(JSON.parse(read('app.json')).window.navigationBarTitleText, '市场资源管理系统', '导航栏默认标题')
})

check('带占位符的模板只写在 config/env.js 和 brand-name.js 两处；别的文件不再直接读 config 里的 appName', () => {
  const files = sourceFiles(sourceFile(''))
  const relative = (file) => path.relative(sourceFile(''), file)
  const contents = files.map((file) => [relative(file), fs.readFileSync(file, 'utf-8')])
  const byPath = (a, b) => a.localeCompare(b)
  const withTemplate = contents.filter(([, text]) => text.includes('{生肖}')).map(([rel]) => rel).sort(byPath)
  assert.deepEqual(withTemplate, ['config/env.js', 'utils/brand-name.js'], '带占位符的模板只写在两个文件里（别处出现就是有人把模板写死进了页面）')
  const rawReaders = contents.filter(([, text]) => text.includes('config.appName') || text.includes('env.appName')).map(([rel]) => rel).sort(byPath)
  assert.deepEqual(rawReaders, ['utils/brand-name.js'], '别的文件不再直接读模板')
})

console.log(`PASS: test-miniprogram-brand-name (${passed} 条)`)
