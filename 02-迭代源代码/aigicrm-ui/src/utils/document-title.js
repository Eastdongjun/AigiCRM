// 标签页标题只有这一个出处，路由守卫和布局共用。
//
// 路由守卫每次导航写一次：先按默认品牌名，拿到系统名称以后再按名称写。
// 系统名称是布局挂载以后才从接口拿到的，所以整页打开内页（刷新、书签、直接输地址）时守卫写标题的那一刻名称还没到，
// 页面上的名字换了、标签页还是默认品牌名。名称一到，布局按当前这一页再写一次（见 layout/index.vue）。
// 登录页不在布局里：它的系统名称是页面自己取的公共配置，取到以后同样自己再写一次（见 views/login/index.vue）。

/** 登录前、系统名称到达前用的品牌名 */
export const BRAND_NAME = 'AIGICRM'

/**
 * 写标签页标题：「页面名 - 系统名称」。
 * 页面没有名字就只有系统名称；系统名称没传或是空串（还没到）就用默认品牌名。
 * @param {{ meta?: { [key: string]: unknown } }} [to] 当前路由
 * @param {string} [systemName] 系统名称，没有就用默认品牌名
 */
export function applyDocumentTitle(to, systemName) {
  // 路由可能没给、路由上可能没有 meta（没写 meta 的页面）：都按「没有页面名」处理
  const title = to?.meta?.title
  const pageTitle = typeof title === 'string' ? title + ' - ' : ''
  document.title = pageTitle + (systemName || BRAND_NAME)
}
