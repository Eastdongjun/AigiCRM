// 角色码（sys_role.role_code）里前端要认的那几个。
//
// 后端对应 com.aigicrm.common.enums.RoleCode，两边的值必须一致：库里管理员的 role_code 是 admin。
// 只收「代码拿它做判定」的角色码。别的角色码（05 行政、0 销售总监、06 销售员）里，前端只有一处按 06 判定
// （useIncentiveStats 的客户排行销售视图），还没收进来，登记在 role-codes.spec.js 的放行清单里。
//
// 【优化执行计划 S4-2】先建后用，2026-12-10 落地：页面和 store 里散写的 admin 角色判定改读这里，值不变。
// 登录名 admin 是账号名，不是角色码，不走这里。

/**
 * 角色码，键是角色的英文名，值与 sys_role.role_code 一致
 * @type {Readonly<Record<string, string>>}
 */
export const ROLE_CODES = Object.freeze({
  /** 系统管理员：跨集团管理，跳过租户条件 */
  ADMIN: 'admin',
})
