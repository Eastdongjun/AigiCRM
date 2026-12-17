// 系统名称（首页、登录页、转发标题显示的名字）。页面都经 brandName() 取名称，别把名字写回页面。
//
// 名称跟着系统配置走：「系统管理 → 系统设置 → 基本设置 → 系统名称」，电脑端和小程序改一处两边都变，不用为了改名发版本。
//
// 2026-12-18 用户更正：「就是改个名字，和年份无关」「在系统配置里面改一下名称，PC 端和小程序的名字也会跟着变」。
// 此前（12-13）小程序的名称写在包里、按日期换生肖，既不读系统配置、也和年份绑在一起，现在拿掉：
// 启动时读一次公共配置（GET /api/system/configs/public，不用登录），把 system.name 记下来；
// brandName() 的取法——这次启动读到的 > 本地缓存的（上次读到的）> 包里的默认名 config.env.appName（首次启动、离线、演示档）。
// 名称里如果带了生肖占位符，后端读配置时就换好了（电脑端同一个接口），小程序拿到的直接是能显示的名字，自己不算。
// 法务三页（关于系统 / 用户协议 / 隐私政策）不跟：那里的名称是全称。
const config = require('../config/env')
const { buildUrl } = require('./app-context')

/** 公共配置里系统名称的键 */
const CONFIG_KEY = 'system.name'
/** 公共配置接口（匿名的）：和电脑端登录页读的是同一个 */
const PUBLIC_CONFIG_PATH = '/api/system/configs/public'
/** 名称是跟着接口地址走的（测试服、生产各有各的名称），缓存键按环境分开 */
const storageKey = () => 'AIGICRM_BRAND_NAME::' + (config.apiBaseUrl || 'demo')

let loadedName = null
let loadingPromise = null

function cachedName() {
  try {
    return typeof wx === 'undefined' ? '' : String(wx.getStorageSync(storageKey()) || '')
  } catch (e) {
    return ''
  }
}

/** 现在应该显示的系统名称 */
function brandName() {
  return loadedName || cachedName() || config.appName || '市场资源管理系统'
}

/** 这次启动有没有从公共配置读到名称 */
function isBrandNameLoaded() {
  return Boolean(loadedName)
}

/** 记下公共配置里的名称：空的、不是字符串的不算；顺手写进本地缓存，并让已经打开的页面重新取一次 */
function applyBrandName(name) {
  const text = typeof name === 'string' ? name.trim() : ''
  if (!text) return false
  loadedName = text
  try {
    wx.setStorageSync(storageKey(), text)
  } catch (e) {
    // 缓存写不进去不影响这次显示
  }
  const app = typeof getApp === 'function' ? getApp() : null
  if (app && app.globalData) app.globalData.appName = text
  const pages = typeof getCurrentPages === 'function' ? getCurrentPages() : []
  ;(pages || []).forEach((page) => {
    if (page && typeof page.onBrandNameChanged === 'function') page.onBrandNameChanged()
  })
  return true
}

/** 启动时读一次公共配置里的系统名称。演示档、没有接口地址时不请求；读不到就保持原来的名称，不报错、不打扰用户。
 *
 *  <p>这里直接用 wx.request、接口地址取 config 里的，不走 utils/request：启动那一刻 getApp() 还拿不到
 *  （12-18 在开发者工具里实测：走 utils/request 时取不到接口地址，请求发不出去、失败又被吞掉，名称一直是包里的默认名）；
 *  而且这一个请求是公开的，不用带令牌，也不用走权限版本号那套比对。</p> */
function loadBrandName() {
  if (config.demoMode || !config.apiBaseUrl || typeof wx === 'undefined') return Promise.resolve(brandName())
  if (!loadingPromise) {
    loadingPromise = new Promise((resolve) => {
      let settled = false
      const finish = (name) => {
        if (settled) return
        settled = true
        resolve(name)
      }
      try {
        wx.request({
          url: buildUrl(config.apiBaseUrl, PUBLIC_CONFIG_PATH),
          method: 'GET',
          timeout: 10000,
          header: { 'content-type': 'application/json' },
          success(res) {
            const body = (res && res.data) || {}
            if (res.statusCode >= 200 && res.statusCode < 300 && (body.code === undefined || body.code === 200)) {
              applyBrandName(body.data && body.data[CONFIG_KEY])
            }
            finish(brandName())
          },
          fail() {
            // 网络、网关、服务端的任何问题都只是「这次没读到」，用原来的名称
            finish(brandName())
          }
        })
      } catch (e) {
        finish(brandName())
      }
    }).then((name) => {
      loadingPromise = null
      return name
    })
  }
  return loadingPromise
}

module.exports = { CONFIG_KEY, PUBLIC_CONFIG_PATH, brandName, isBrandNameLoaded, applyBrandName, loadBrandName }
