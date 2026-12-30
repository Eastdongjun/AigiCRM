/** 路由权限：单码 meta.permission 或任一码数组 meta.permissions（页面支持多码任一进入时用） */
export function hasRoutePermission(meta, userStore) {
  if (!meta) return true
  if (Array.isArray(meta.permissions) && meta.permissions.length) {
    return meta.permissions.some(permission => userStore.hasPermission(permission))
  }
  return !meta.permission || userStore.hasPermission(meta.permission)
}

export function firstAccessiblePath(routes, userStore) {
  const main = routes.find(route => route.path === '/')
  const children = main?.children || []
  const hit = children.find(route => {
    const meta = route.meta || {}
    const gated = Boolean(meta.permission) || (Array.isArray(meta.permissions) && meta.permissions.length > 0)
    return gated && hasRoutePermission(meta, userStore)
  })
  return hit ? `/${hit.path}` : '/403'
}
