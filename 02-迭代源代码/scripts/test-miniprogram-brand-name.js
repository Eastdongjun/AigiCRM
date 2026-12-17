#!/usr/bin/env node
// 系统名称跟着系统配置走（小程序 utils/brand-name.js）·单元测试（2026-12-18 重写）
// 缘起: 12-18 用户更正「就是改个名字，和年份无关」「在系统配置里面改一下名称，PC 端和小程序的名字也会跟着变」。
//   12-13 那版把名称写在包里、按日期换生肖，这里原来测的就是那套；现在换成：启动时读一次公共配置
//   GET /api/system/configs/public，把 system.name 记下来，页面都经 brandName() 取名称——
//   这次启动读到的 > 本地缓存的（上次读到的）> 包里的默认名（首次启动、离线、演示档）。
//   这里在 node 下驱动真实的模块；wx.*（请求、存储、取 app）全是桩，请求不会真的发出去。
//   模块只加载一次、它记着「这次启动读到的名称」，所以用例按顺序跑：先都是「还没读到」的情形，最后才是读到的情形。
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const config = require('../aigicrm-miniprogram/config/env')
const brand = require('../aigicrm-miniprogram/utils/brand-name')

// 小程序源码目录里的一个文件（rel 是相对小程序源码目录的路径）
const sourceFile = (rel) => path.join(__dirname, '..', 'aigicrm-miniprogram', rel)
const read = (rel) => fs.readFileSync(sourceFile(rel), 'utf-8')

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

// 给一段用例装 wx / getApp / getCurrentPages 的桩。respond 决定这次请求怎么回（成功回 / 失败回）
function installRuntime(apiBaseUrl, respond) {
  const storage = {}
  const requests = []
  const state = { app: { globalData: { apiBaseUrl } }, pages: [] }
  global.wx = {
    request(options) {
      requests.push(options)
      // 真实环境里地址不完整（没拼上接口地址）的请求发不出去：桩也照此办，免得「取不到接口地址」的写法在桩里蒙混过去
      if (!/^https?:\/\//.test(String(options.url))) {
        setTimeout(() => options.fail({ errMsg: 'request:fail url not in domain list' }), 0)
        return
      }
      setTimeout(() => {
        try {
          respond(options, (res) => options.success(res), (err) => options.fail(err))
        } catch (e) {
          options.fail({ errMsg: 'request:fail ' + (e && e.message) })
        }
      }, 0)
    },
    getStorageSync(key) { return storage[key] },
    setStorageSync(key, value) { storage[key] = value },
    removeStorageSync(key) { delete storage[key] }
  }
  global.getApp = () => state.app
  global.getCurrentPages = () => state.pages
  return { storage, requests, state, uninstall() { global.wx = undefined; global.getApp = undefined; global.getCurrentPages = undefined } }
}

const okResponse = (data) => (options, success) => success({ statusCode: 200, header: {}, data: { code: 200, data } })
const failResponse = () => (options, success, fail) => fail({ errMsg: 'request:fail timeout' })
const BASE = 'https://example.invalid'

// 让「读公共配置」这条路真的走起来：接口地址取 config 里的（12-18 起不走 getApp）；而没有接口地址时 config 会把自己
// 判成演示档（demoMode）。所以接口地址和演示档标记两个都要设——只设地址的话，在没有本机覆盖档
// （config/env.local.js，不入库）的干净检出里 config 是演示档、一个请求都不发，断言就空过或稳定红。
// 返回一个还原函数，在 finally 里调。
function liveConfig() {
  const saved = { demoMode: config.demoMode, apiBaseUrl: config.apiBaseUrl }
  config.apiBaseUrl = BASE
  config.demoMode = false
  return () => { config.demoMode = saved.demoMode; config.apiBaseUrl = saved.apiBaseUrl }
}

let passed = 0
async function step(name, fn) { await fn(); passed++; console.log('  ok  ' + name) }

async function main() {
  // ---- 一、还没读到配置时
  await step('包里的默认名是「运筹羊年」，不带占位符；还没读到配置时 brandName() 就是它，不抛错', () => {
    assert.equal(config.appName, '运筹羊年', 'config.env.appName 是写死的默认名')
    assert.doesNotThrow(() => brand.brandName(), '没有 wx（node 下）也不抛错')
    assert.equal(brand.brandName(), '运筹羊年')
    assert.equal(brand.isBrandNameLoaded(), false, '还没从公共配置读到')
  })

  await step('loadBrandName：返回里没有 system.name、或它是空的 → 名称不变、不抛错；接口失败 → 名称不变、不抛错', async () => {
    const cases = [
      [okResponse({ 'system.subtitle': '市场资源管理系统' }), '没有 system.name'],
      [okResponse({ 'system.name': '   ' }), 'system.name 是空白'],
      [okResponse(null), '返回是空的'],
      [failResponse(), '请求失败']
    ]
    // 每个情形都要先让这条路真的走起来（见 liveConfig）——不设的话 loadBrandName 直接返回、一个请求都不发，下面几条断言就空过了
    const restore = liveConfig()
    try {
      for (const [respond, label] of cases) {
        const rt = installRuntime(BASE, respond)
        try {
          const name = await brand.loadBrandName()
          assert.equal(rt.requests.length, 1, label + '：确实发了一次请求')
          assert.equal(name, '运筹羊年', label + '：还是默认名')
          assert.equal(brand.brandName(), '运筹羊年', label)
          assert.equal(brand.isBrandNameLoaded(), false, label + '：没读到')
        } finally { rt.uninstall() }
      }
    } finally { restore() }
  })

  await step('loadBrandName：演示档、没有接口地址时不发请求', async () => {
    const saved = { demoMode: config.demoMode, apiBaseUrl: config.apiBaseUrl }
    try {
      config.apiBaseUrl = BASE
      config.demoMode = true
      let rt = installRuntime(BASE, okResponse({ 'system.name': '配置里的名字' }))
      try {
        assert.equal(await brand.loadBrandName(), '运筹羊年')
        assert.equal(rt.requests.length, 0, '演示档：有接口地址也不发请求')
        assert.equal(brand.isBrandNameLoaded(), false)
      } finally { rt.uninstall() }

      config.apiBaseUrl = ''
      config.demoMode = false
      rt = installRuntime('', okResponse({ 'system.name': '配置里的名字' }))
      try {
        assert.equal(await brand.loadBrandName(), '运筹羊年')
        assert.equal(rt.requests.length, 0, '没有接口地址：不是演示档也不发请求')
        assert.equal(brand.isBrandNameLoaded(), false)
      } finally { rt.uninstall() }
    } finally { config.demoMode = saved.demoMode; config.apiBaseUrl = saved.apiBaseUrl }
  })

  await step('loadBrandName：同时调两次只发一次请求', async () => {
    const restore = liveConfig()
    const rt = installRuntime(BASE, failResponse())
    try {
      await Promise.all([brand.loadBrandName(), brand.loadBrandName()])
      assert.equal(rt.requests.length, 1, '同时调两次只发一次请求')
      assert.equal(brand.isBrandNameLoaded(), false, '这次是失败应答，仍然没读到')
    } finally { rt.uninstall(); restore() }
  })

  // ---- 二、读到配置
  await step('取法：本地有上次缓存的名称、这次还没读到 → 用缓存的；读到以后 → 用这次读到的', async () => {
    const restore = liveConfig()
    const rt = installRuntime(BASE, okResponse({ 'system.name': '这次读到的' }))
    try {
      const key = 'AIGICRM_BRAND_NAME::' + BASE
      rt.storage[key] = '上次读到的'
      assert.equal(brand.brandName(), '上次读到的', '先用缓存的（还没读到）')
      assert.equal(await brand.loadBrandName(), '这次读到的')
      assert.equal(brand.brandName(), '这次读到的', '读到以后用读到的')
      assert.equal(rt.storage[key], '这次读到的', '缓存更新')
      assert.equal(brand.isBrandNameLoaded(), true)
    } finally { rt.uninstall(); restore() }
  })

  await step('loadBrandName：发的是 GET，地址 = 接口地址 + /api/system/configs/public；公开接口不带令牌', async () => {
    const restore = liveConfig()
    const rt = installRuntime(BASE, okResponse({ 'system.name': '又一次读到的' }))
    try {
      assert.equal(await brand.loadBrandName(), '又一次读到的')
      assert.equal(rt.requests.length, 1, '只发一次')
      assert.equal(rt.requests[0].url, BASE + '/api/system/configs/public')
      assert.equal(rt.requests[0].method, 'GET')
      assert.equal(rt.requests[0].header.Authorization, undefined, '公开接口不带 Authorization')
    } finally { rt.uninstall(); restore() }
  })

  await step('启动那一刻 getApp() 还拿不到：接口地址取 config 里的，请求照发、名称照读（12-18 开发者工具里实测过的问题）', async () => {
    const restore = liveConfig()
    const rt = installRuntime(BASE, okResponse({ 'system.name': '启动时读到的' }))
    try {
      global.getApp = undefined
      global.getCurrentPages = undefined
      assert.doesNotThrow(() => brand.loadBrandName(), 'getApp 不存在时不抛错')
      assert.equal(await brand.loadBrandName(), '启动时读到的')
      assert.equal(rt.requests.length, 1, '请求照发')
      assert.equal(rt.requests[0].url, BASE + '/api/system/configs/public', '地址用的是 config 里的接口地址')
      assert.equal(brand.brandName(), '启动时读到的')
    } finally { rt.uninstall(); restore() }
  })

  await step('applyBrandName：名称换成配置里的；首尾空白去掉；空串、空白、非字符串都不算，名称不变', () => {
    assert.equal(brand.applyBrandName('  配置里的名字  '), true)
    assert.equal(brand.brandName(), '配置里的名字', '首尾空白去掉')
    assert.equal(brand.isBrandNameLoaded(), true)
    for (const bad of ['', '   ', null, undefined, 123, { name: 'x' }]) {
      assert.equal(brand.applyBrandName(bad), false, '不算：' + String(bad))
      assert.equal(brand.brandName(), '配置里的名字', '名称不变：' + String(bad))
    }
  })

  await step('applyBrandName：写进本地缓存（键按接口地址分开）、更新 app.globalData.appName、让已打开的页面重新取一次', () => {
    const saved = config.apiBaseUrl
    const rt = installRuntime(BASE, okResponse({}))
    try {
      config.apiBaseUrl = BASE
      const notified = []
      rt.state.pages = [{ onBrandNameChanged() { notified.push('a') } }, { onBrandNameChanged() { notified.push('b') } }, {}]
      brand.applyBrandName('配置里的名字')
      assert.deepEqual(Object.keys(rt.storage), ['AIGICRM_BRAND_NAME::' + BASE], '缓存键按接口地址分开')
      assert.equal(rt.storage['AIGICRM_BRAND_NAME::' + BASE], '配置里的名字')
      assert.equal(rt.state.app.globalData.appName, '配置里的名字', 'app.globalData.appName 跟着变')
      assert.deepEqual(notified, ['a', 'b'], '有 onBrandNameChanged 的页面各调一次，没有的不报错')
    } finally { rt.uninstall(); config.apiBaseUrl = saved }
  })

  // ---- 三、接线：显示名称的地方都经 brandName()，启动时读一次
  await step('app.js：启动时调 loadBrandName()；回到前台、没读到时再读；启动时的名称与转发标题都经 brandName()', () => {
    const appJs = read('app.js')
    const importLine = appJs.split('\n').find((line) => line.includes("require('./utils/brand-name')"))
    assert.ok(importLine, 'app.js 引了 brand-name')
    for (const name of ['brandName', 'loadBrandName', 'isBrandNameLoaded']) assert.ok(importLine.includes(name), '引了 ' + name)
    const launch = appJs.slice(appJs.indexOf('onLaunch()'), appJs.indexOf('onShow()'))
    assert.ok(launch.includes('loadBrandName()'), 'onLaunch 里读一次')
    const show = appJs.slice(appJs.indexOf('onShow()'), appJs.indexOf('onHide()'))
    assert.ok(show.includes('if (!isBrandNameLoaded()) loadBrandName()'), 'onShow 里：没读到才再读')
    assert.equal(show.indexOf('loadBrandName()') < show.indexOf('if (this.globalData.demoMode || !getToken()) return'), true, '读名称在「没登录就返回」之前（登录页也要有名称）')
    assert.ok(appJs.includes('appName: brandName(),'), '启动时的名称')
    const share = appJs.slice(appJs.indexOf('onShareAppMessage = function'))
    assert.ok(share.includes('title: brandName()'), '转发标题在转发的时候取')
    assert.equal(appJs.includes('config.appName'), false, 'app.js 不直接拿 config 里的默认名当名称')
  })

  await step('首页：初值、进页面时都经 brandName()；读到配置以后 onBrandNameChanged 换成新的；页面里没有写死的名称', () => {
    const homeJs = read('pages/home/index.js')
    assert.ok(homeJs.includes('appName: brandName(),'), '首页的初值')
    assert.ok(homeJs.includes('appName: app.globalData.appName || brandName()'), '首页进页面时取名称')
    const changed = homeJs.slice(homeJs.indexOf('onBrandNameChanged()'))
    assert.ok(changed.includes('this.setData({ appName: brandName() })'), '读到配置以后换名称')
    assert.equal(homeJs.includes("'AIGICRM'"), false, '首页没有写死的名称')
    assert.equal(homeJs.includes('运筹'), false, '首页没有写死的名称（生肖名也没有）')
    assert.ok(read('pages/home/index.wxml').includes('<text class="hm-brand-name">{{appName}}</text>'), '首页标题读 appName')
  })

  await step('登录页：标题由 buildLoginView 经 brandName() 给；读到配置以后 onBrandNameChanged 重建；页面里没有写死的名称', () => {
    const loginJs = read('pages/login/index.js')
    const loginWxml = read('pages/login/index.wxml')
    assert.ok(loginJs.includes('brandName: brandName(),'), '登录页显示的文字由 buildLoginView 给')
    const changed = loginJs.slice(loginJs.indexOf('onBrandNameChanged()'))
    assert.ok(changed.includes('this.setData({ loginView: buildLoginView(this.data) })'), '读到配置以后重建')
    assert.equal(loginJs.includes('运筹'), false, '登录页没有写死的名称')
    assert.equal(loginWxml.includes('AIGICRM'), false, '登录页没有写死的名称')
    assert.equal(loginWxml.includes('运筹'), false, '登录页模板里没有写死的名称')
    assert.ok(loginWxml.includes('<view class="hero-title login-title">{{loginView.brandName}}</view>'), '登录页标题读 loginView.brandName')
    assert.equal(JSON.parse(read('app.json')).window.navigationBarTitleText, '市场资源管理系统', '导航栏默认标题是通称')
  })

  await step('按年换生肖的那套从小程序里拿掉了：源码里不再有占位符；「运筹羊年」只是 config/env.js 里的默认名；别的文件不直接读 config 里的 appName', () => {
    const files = sourceFiles(sourceFile(''))
    const contents = files.map((file) => [path.relative(sourceFile(''), file), fs.readFileSync(file, 'utf-8')])
    const withPlaceholder = contents.filter(([, text]) => text.includes('{生肖}')).map(([rel]) => rel)
    assert.deepEqual(withPlaceholder, [], '小程序源码里不再有占位符')
    const withDefaultName = contents.filter(([, text]) => text.includes("'运筹羊年'")).map(([rel]) => rel)
    assert.deepEqual(withDefaultName, ['config/env.js'], '「运筹羊年」只写在 config/env.js（默认名；别处出现就是有人把名字写死进了页面）')
    const rawReaders = contents.filter(([, text]) => text.includes('config.appName') || text.includes('env.appName')).map(([rel]) => rel)
    assert.deepEqual(rawReaders, ['utils/brand-name.js'], '别的文件不直接读 config 里的 appName')
    assert.deepEqual(Object.keys(brand).sort(), ['CONFIG_KEY', 'PUBLIC_CONFIG_PATH', 'applyBrandName', 'brandName', 'isBrandNameLoaded', 'loadBrandName'], '不再导出按日期换生肖的函数')
  })
}

main().then(() => {
  console.log(`PASS: test-miniprogram-brand-name (${passed} 条)`)
}).catch((e) => {
  console.error('FAIL: test-miniprogram-brand-name')
  console.error((e && e.stack) || e)
  process.exit(1)
})
