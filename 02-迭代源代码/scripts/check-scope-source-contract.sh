#!/bin/bash
# 【2026-12-29 Phase1】权限码范围来源标注契约：
#   sys_permission_meta.scope_source（TIER/FOLLOW/POOL/GRANT/FOLDER/SELF/ADMIN/FLOW/NONE）
#   + scope_follow_code：权限中心树四态显示（独立档位/跟随已有范围/专项固定/无数据范围），
#   且非 TIER 码不得经统一保存单独写 scopes。
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
BE="$ROOT/aigicrm-backend/src/main/java/com/aigicrm"
UI="$ROOT/aigicrm-ui/src"
MIG="$ROOT/aigicrm-backend/src/main/resources/db/migration/V2026.12.29.8__perm_scope_source_annotation.sql"
fail() { echo "FAIL: $*" >&2; exit 1; }
pass() { echo "PASS: $*"; }

[ -f "$MIG" ] || fail '缺迁移 V2026.12.29.8__perm_scope_source_annotation.sql'
grep -Fq 'ADD COLUMN scope_source' "$MIG" || fail '迁移缺 scope_source 列'
grep -Fq 'ADD COLUMN scope_follow_code' "$MIG" || fail '迁移缺 scope_follow_code 列'
for needle in \
  "scope_source='FOLLOW', scope_follow_code='task:view'" \
  "scope_source='FOLLOW', scope_follow_code='score:view'" \
  "scope_source='FOLLOW', scope_follow_code='reminder:view'" \
  "scope_source='FOLLOW', scope_follow_code='file:view'" \
  "scope_source='FOLLOW', scope_follow_code='file:folder:manage'" \
  "scope_source='FOLLOW', scope_follow_code='file:delete'" \
  "scope_source='FOLLOW', scope_follow_code='system:base:scope'" \
  "scope_source='FOLLOW', scope_follow_code='fabushi:stats:view'" \
  "scope_source='FOLLOW', scope_follow_code='incentive:rank:view'" \
  "scope_source='GRANT'" \
  "scope_source='POOL'" \
  "scope_source='SELF'" \
  "scope_source='ADMIN'" \
  "scope_source='FLOW'"; do
  grep -Fq "$needle" "$MIG" || fail "迁移缺范围来源标注: $needle"
done
grep -Fq "WHERE pm.scope_source = 'NONE'" "$MIG" || fail '迁移缺 scope_required=1 兜底 TIER 标注'

grep -Fq 'COALESCE(pm.scope_source' "$BE/module/system/service/PermCenterGrantService.java" || fail 'tree() 未读 scope_source'
grep -Fq 'item.put("scopeSource", scopeSource)' "$BE/module/system/service/PermCenterGrantService.java" || fail 'tree() 未透出 scopeSource'
grep -Fq 'item.put("scopeFollows", followCode)' "$BE/module/system/service/PermCenterGrantService.java" || fail 'tree() 未透出 scopeFollows'
grep -Fq 'assertScopeSourceWritable(code)' "$BE/module/system/service/PermCenterGrantService.java" || fail 'saveGrant 未守卫非 TIER 码写 scopes'
grep -Fq '不能在授权树单独配置' "$BE/module/system/service/PermCenterGrantService.java" || fail 'saveGrant 缺非 TIER 范围拒绝文案'
grep -Fq 'scope_source' "$BE/module/system/service/PermMetaService.java" || fail 'PermMetaService 新建动作未写 scope_source'

grep -Fq "item.scopeSource === 'FOLLOW'" "$UI/views/system/PermGrantTree.vue" || fail 'PermGrantTree 未渲染 FOLLOW'
grep -Fq 'SPECIAL_SOURCE_TEXT' "$UI/views/system/PermGrantTree.vue" || fail 'PermGrantTree 未渲染 SPECIAL 专项'
grep -Fq '全局/配置动作' "$UI/views/system/PermGrantTree.vue" || fail 'PermGrantTree 缺 NONE 提示文案'
grep -Fq 'specialScopePanel' "$UI/views/system/PermGrantTree.vue" || fail 'PermGrantTree 缺专项面板直达'
pass '权限码范围来源标注 + 权限中心四态显示契约一致'
exit 0
