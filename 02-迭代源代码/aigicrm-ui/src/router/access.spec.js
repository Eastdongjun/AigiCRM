import { describe, expect, it } from 'vitest'
import { firstAccessiblePath, hasRoutePermission } from './access'

const routes = [{
  path: '/',
  children: [
    { path: 'dashboard', meta: { permission: 'statistics:view' } },
    { path: 'customer', meta: { permission: 'customer:view' } },
    { path: 'incentive/stats', meta: { permissions: ['incentive:stats:view', 'incentive:rank:view'] } }
  ]
}]

describe('firstAccessiblePath', () => {
  it('prefers the first permitted route', () => {
    expect(firstAccessiblePath(routes, { hasPermission: permission => permission === 'statistics:view' }))
      .toBe('/dashboard')
  })

  it('falls through to another permitted module', () => {
    expect(firstAccessiblePath(routes, { hasPermission: permission => permission === 'customer:view' }))
      .toBe('/customer')
  })

  it('returns 403 when no business permission is available', () => {
    expect(firstAccessiblePath(routes, { hasPermission: () => false })).toBe('/403')
  })

  it('supports any-of meta.permissions for a route', () => {
    const route = routes[0].children[2]
    expect(hasRoutePermission(route.meta, { hasPermission: p => p === 'incentive:rank:view' })).toBe(true)
    expect(hasRoutePermission(route.meta, { hasPermission: p => p === 'incentive:stats:view' })).toBe(true)
    expect(hasRoutePermission(route.meta, { hasPermission: p => p === 'score:view' })).toBe(false)
  })
})
