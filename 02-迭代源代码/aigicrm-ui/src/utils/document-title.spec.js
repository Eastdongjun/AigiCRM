import { describe, it, expect, afterEach } from 'vitest'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { BRAND_NAME, applyDocumentTitle } from './document-title'

// 【FABUSHI-DELTA-20261212 片 8 · 缺陷③】标签页标题的写法从路由守卫里挪到这里，守卫和布局共用一个出处。
// 这里钉的是写出来的字：守卫原来怎么拼，现在还怎么拼（「页面名 - 系统名称」；没有页面名就只有系统名称；名称没到用默认品牌名）
describe('document-title：标签页标题的出处', () => {
  afterEach(() => { document.title = '' })

  it('有页面名、有系统名称：「页面名 - 系统名称」', () => {
    applyDocumentTitle({ meta: { title: '统计看板' } }, '运筹马年')
    expect(document.title, '有页面名、有系统名称').toBe('统计看板 - 运筹马年')
  })

  it('页面没有名字：只有系统名称', () => {
    applyDocumentTitle({ meta: {} }, '运筹马年')
    expect(document.title, '页面没有名字').toBe('运筹马年')
  })

  it('系统名称还没到（没传、空串）：用默认品牌名', () => {
    applyDocumentTitle({ meta: { title: '统计看板' } })
    expect(document.title, '没传系统名称').toBe('统计看板 - ' + BRAND_NAME)
    applyDocumentTitle({ meta: { title: '统计看板' } }, '')
    expect(document.title, '系统名称是空串').toBe('统计看板 - ' + BRAND_NAME)
    expect(BRAND_NAME, '默认品牌名').toBe('AIGICRM')
  })

  it('路由上没有 meta、或者没给路由：不报错，照常写', () => {
    applyDocumentTitle({}, '运筹马年')
    expect(document.title, '路由没有 meta').toBe('运筹马年')
    applyDocumentTitle(undefined, '运筹马年')
    expect(document.title, '没给路由').toBe('运筹马年')
  })
})

// 两处调用方钉源码（守卫和布局都加载不了单测：守卫带进整个路由表，布局在 layout/index.spec.js 里由行为用例盯）：
// 守卫进门的第一次写、拿到系统名称以后的第二次写、布局盯着系统名称的那一句，少了哪一句标题都会停在旧的名称上
describe('document-title：谁在写标题', () => {
  const routerSource = readFileSync(resolve(process.cwd(), 'src/router/index.js'), 'utf8')
  const layoutSource = readFileSync(resolve(process.cwd(), 'src/layout/index.vue'), 'utf8')

  it('路由守卫：进门先按默认品牌名写一次，拿到系统名称再按名称写一次；不再自己拼', () => {
    expect(routerSource, '守卫进门那一句').toContain('router.beforeEach(async (to, from, next) => {\n  applyDocumentTitle(to)\n')
    expect(routerSource, '拿到系统名称那一句').toContain('if (userStore.systemName) applyDocumentTitle(to, userStore.systemName)')
    expect(routerSource, '守卫里不再自己写 document.title').not.toContain('document.title')
  })

  it('布局：系统名称一变，按当前路由再写一次', () => {
    expect(layoutSource, '布局盯着系统名称的那一句').toContain('watch(() => userStore.systemName, (name) => applyDocumentTitle(route, name))')
  })

  // 【片 9 · C23 · 你 12-13 定的】登录页不在布局里，没人替它改标题：公共配置到了以后它自己按当前路由再写一次
  it('登录页：公共配置到了以后按当前路由再写一次；自己不拼', () => {
    const loginSource = readFileSync(resolve(process.cwd(), 'src/views/login/index.vue'), 'utf8')
    expect(loginSource, '配置到了以后写标题那一句').toContain('applyDocumentTitle(router.currentRoute.value, systemName.value)')
    expect(loginSource, '登录页里不自己写 document.title').not.toContain('document.title')
  })
})
