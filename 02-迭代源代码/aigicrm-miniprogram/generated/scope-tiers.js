// 由 scripts/gen-scope-tiers.py 自动生成——禁止手改; 权威源=后端 DataScopeType 枚举(声明序=宽松度由宽到窄)。
// MP(CommonJS): const { SCOPE_TIERS, SCOPE_DEFAULT } = require('../generated/scope-tiers')
// deprecated=true 的档位不可选, 只作为旧值兼容(如组织管理员通道的 org_and_children), 文案仍要能显示。
const SCOPE_TIERS = Object.freeze([
  Object.freeze({ value: 'all', label: '全公司（本集团）', description: '本集团全部数据，不受组织限制', anchorOptional: true, deprecated: false }),
  Object.freeze({ value: 'custom', label: '自定义组织', description: '管理员手工勾选的组织集合', anchorOptional: true, deprecated: false }),
  Object.freeze({ value: 'region', label: '本大区及以下', description: '本人所在大区及其下属办事处、部门里的所有人', anchorOptional: true, deprecated: false }),
  Object.freeze({ value: 'region_only', label: '本大区', description: '只看直接挂在大区这个部门上的人（不含下属办事处、部门）', anchorOptional: true, deprecated: false }),
  Object.freeze({ value: 'office', label: '本办事处及以下', description: '本人所在办事处及其下属部门里的所有人', anchorOptional: true, deprecated: false }),
  Object.freeze({ value: 'office_only', label: '本办事处', description: '只看直接挂在办事处这个部门上的人（不含下属部门）', anchorOptional: true, deprecated: false }),
  Object.freeze({ value: 'dept', label: '本部门及以下', description: '本人所在部门及其全部下级部门', anchorOptional: true, deprecated: false }),
  Object.freeze({ value: 'org_and_children', label: '本部门及托管组织', description: '本人部门及下级 + 组织管理员托管的组织', anchorOptional: true, deprecated: true }),
  Object.freeze({ value: 'org', label: '本部门', description: '本人所在部门的人，不含下级部门', anchorOptional: true, deprecated: false }),
  Object.freeze({ value: 'team', label: '本人及下级', description: '本人 + 整条汇报链上的下级（最多 5 层）', anchorOptional: false, deprecated: false }),
  Object.freeze({ value: 'direct', label: '本人及直接下级', description: '本人 + 直接汇报给本人的人（只 1 层）', anchorOptional: false, deprecated: false }),
  Object.freeze({ value: 'self', label: '仅本人', description: '只有本人负责的数据', anchorOptional: false, deprecated: false }),
])
const SCOPE_DEFAULT = 'self'
module.exports = { SCOPE_TIERS, SCOPE_DEFAULT }
