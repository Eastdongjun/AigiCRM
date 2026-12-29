#!/bin/bash
# 【WP9 新增契约 2026-11-13】权限内核契约(施工规格书 WP9: epoch 消费/开关只读/双轨守卫/双写四写点)
# 静态扫描 + 负例自证(AIGI_NEGATIVE=1 反向验证: 去掉守卫必须能测出, 防假绿)。
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
BE="$ROOT/aigicrm-backend/src/main/java/com/aigicrm"
UI="$ROOT/aigicrm-ui/src"
MP="$ROOT/aigicrm-miniprogram"
fail() { echo "FAIL: $1" >&2; exit 1; }
NEG="${AIGI_NEGATIVE:-0}"
pass() { echo "PASS: $1"; }

# ---- ① epoch 消费契约(规格 WP5): 后端回传+双端比对+写点汇聚 ----
grep -q "private Long permEpoch" "$BE/module/auth/dto/UserInfoResponse.java" || fail "① UserInfoResponse 缺 permEpoch"
grep -q "setPermEpoch(permEpochService.current())" "$BE/module/auth/service/AuthService.java" || fail "① AuthService 未回传 epoch"
[ -f "$BE/security/PermEpochHeaderFilter.java" ] || fail "① 缺 X-Perm-Epoch 过滤器"
grep -q "x-perm-epoch" "$UI/utils/request.js" && grep -q "x-perm-epoch" "$MP/utils/request.js" \
  || fail "① PC/MP 未消费 X-Perm-Epoch"
grep -q "markChanged" "$BE/security/PermissionCacheService.java" || fail "① evictAll 未汇聚 markChanged"
pass "① epoch 消费链(回传/响应头/双端比对/写点汇聚)"

# ---- ② 系统开关下线 + 以人为锚档位契约(PERM-SCOPE-DELTA-20261202 Q1/Q2, 取代原"开关只读"契约) ----
# 用户口径: 可见范围只来自权限中心显式配置的档位——"上级看下属/组织负责人看本组织"两个系统开关下线;
#          "仅本人/本人及直接下级/本人及下级"固定按负责人, 不得被 ORG 锚放大成"本部门"。
grep -q "ADMIN_ONLY_KEYS" "$BE/module/system/service/SysConfigService.java" || fail "② 缺 admin-only 键集(已下线开关的写入守卫)"
grep -q "该开关仅系统管理员可修改" "$BE/module/system/service/SysConfigService.java" || fail "② 缺 admin-only 拒绝"
grep -q "getBooleanValue(KEY_SUPERIOR_SEE_SUBORDINATE" "$BE/common/scope/OrgScopeResolver.java" \
  && fail "② 解析器仍在读取已下线的上级开关(开关复活)"
grep -q "appendSystemLevelScopes" "$BE/common/scope/OrgScopeResolver.java" \
  && fail "② 解析器仍有系统级开关并集入口(已下线)"
grep -q "switchFlags" "$BE/common/auth/AuthorizationService.java" \
  && fail "② 新轨仍在读取系统开关(已下线)"
grep -q "anyPersonScoped(scopeCodes(req))" "$BE/common/scope/OrgScopeResolver.java" \
  || fail "② resolveScopeLegacy 缺以人为锚档位的 ORG→OWNER 守卫(Q2; 并集里有一档按人即整体按负责人)"
grep -q "PERSON_SCOPES.contains(code)" "$BE/module/system/service/RolePermScopeService.java" \
  && grep -q "effectiveScopes(user, module, action)" "$BE/module/system/service/RolePermScopeService.java" \
  || fail "② anchorOf 缺以人为锚档位恒 OWNER 守卫(Q2)"
grep -q 'case LIT_DIRECT ->' "$BE/common/scope/OrgScopeResolver.java" \
  && grep -q 'case LIT_REGION_ONLY ->' "$BE/common/scope/OrgScopeResolver.java" \
  && grep -q 'case LIT_OFFICE_ONLY ->' "$BE/common/scope/OrgScopeResolver.java" \
  || fail "② 解析器缺 本大区/本办事处/本人及直接下级 三个新档位(Q3)"
# 基本设置不得再渲染这两个开关: 键名只允许出现在"下线剔除清单"那一行(旧配置回包时据此剔除, 不重新渲染)
retired_hits=$({ grep -n "perm.superior.see.subordinate\|perm.org.leader.see.org" "$UI/views/system/BasicSettings.vue" \
  | grep -v "RETIRED_SCOPE_SWITCHES = " || true; })
[ -z "$retired_hits" ] || fail "② 基本设置仍暴露已下线的系统开关: $retired_hits"
grep -q "RETIRED_SCOPE_SWITCHES.forEach(k => { delete configMap\[k\] })" "$UI/views/system/BasicSettings.vue" \
  || fail "② 基本设置缺已下线开关的剔除(旧配置回包会把开关重新渲染出来)"
pass "② 系统开关下线 + 仅本人/下级档固定按负责人(解析器/新轨/锚点/界面四处把口)"

# ---- ③ 双轨守卫契约(WP7): resolveModuleUsers 入口守卫 + 锚点保真 + ObjectProvider 断环 ----
grep -q "auth.isNewTrack(module)" "$BE/common/scope/OrgScopeResolver.java" || fail "③ resolveModuleUsers 缺双轨守卫"
grep -Eq 'auth\.isNewTrack\(("customer"|LIT_CUSTOMER)\)' "$BE/module/customer/service/CustomerVisibilityService.java" || fail "③ customer 可见性缺双轨守卫"
grep -q "legacyAnchor(module, action)" "$BE/common/auth/AuthorizationService.java" || fail "③ 旧轨缺锚点保真"
grep -q "ObjectProvider<com.aigicrm.common.auth.AuthorizationService>" "$BE/common/scope/OrgScopeResolver.java" \
  || fail "③ 缺 ObjectProvider 断环"
pass "③ 双轨守卫(入口守卫/锚点保真/断环)"

# ---- ④ 双写四写点契约(WP8): 保存/清空/删角色/改角色码 ----
grep -q "dualUpsertGrants(assigneeType, assigneeKey, module.toString()" "$BE/module/system/service/RolePermScopeService.java" \
  || fail "④ 保存缺授予表双写"
grep -c "dualDeleteGrants(" "$BE/module/system/service/RolePermScopeService.java" | grep -qE "^[2-9]" || fail "④ 双删点不足(清空/删角色)"
grep -q "SET subject_id=? WHERE tenant_id=1 AND subject_type='ROLE'" "$BE/module/system/service/RolePermScopeService.java" \
  || fail "④ 角色改名缺授予表迁移"
grep -q "codesOf(module, action)" "$BE/module/system/service/RolePermScopeService.java" || fail "④ 双写未覆盖一槽多码"
pass "④ 双写四写点(保存/清空/删角色/改码)+一槽多码"

# ---- ⑤ ScopeQuery fail-closed 三分支(规格 §3.3): 未注册码/空集→1=0, all→不加条件 ----
grep -q 'wrapper.apply("1=0")' "$BE/common/auth/ScopeQuery.java" || fail "⑤ ScopeQuery 缺恒空防线"
grep -q "isScopeRequired()" "$BE/common/auth/ScopeQuery.java" || fail "⑤ ScopeQuery 缺入口码 no-op"
pass "⑤ ScopeQuery fail-closed(未注册 1=0 / 入口码 no-op)"

# ---- ⑥ 文件 manage 槽修复契约(文件专项检查 P0): 五码 scope_required=1 + 槽覆盖五码 ----
MIG4="$ROOT/aigicrm-backend/src/main/resources/db/migration/V2026.11.13.4__wp2_file_manage_slot_fix.sql"
[ -f "$MIG4" ] || fail "⑥ 缺 V2026.11.13.4 修复迁移"
grep -q "'file:acl:manage', 'file:folder:manage', 'file:upload', 'file:edit', 'file:share'" "$MIG4" \
  || fail "⑥ 迁移缺五码 scope_required=1"
grep -q '"file|manage", List.of("file:acl:manage", "file:folder:manage",' "$BE/common/auth/PermActionRegistry.java" \
  || fail "⑥ Registry 缺 (file,manage) 槽五码覆盖"
grep -q 'case "file:upload":' "$BE/common/auth/AuthorizationService.java" \
  || fail "⑥ legacySlotAction 缺五码 manage 映射"
grep -q "grantsForSlot" "$BE/common/auth/AuthorizationService.java" || fail "⑥ 缺槽级授权聚合"
pass "⑥ 文件 manage 槽修复(五码 scope_required=1/槽覆盖/槽锚/槽聚合)"

# ---- ⑦ 锚点透传契约(文件专项复检 FILE-07 P0): 新轨不得丢调用方请求锚 ----
grep -q "scopeForUser(SecurityUser user, String actionCode," "$BE/common/auth/AuthorizationService.java" \
  || fail "⑦ 缺带锚点覆盖的 scopeForUser 重载"
grep -q "anchorOverride != null" "$BE/common/auth/AuthorizationService.java" \
  || fail "⑦ newTrackScope 缺请求锚优先逻辑"
grep -q "auth.scopeForUser(req.getUser(), code, requested)" "$BE/common/scope/OrgScopeResolver.java" \
  || fail "⑦ resolveScope 未透传请求锚点"
grep -q "auth.scopeForUser(user, code, ScopeRequest.AnchorType.OWNER)" "$BE/common/scope/OrgScopeResolver.java" \
  || fail "⑦ resolveModuleUsers 新轨未固定 OWNER 锚(旧轨同口径)"
pass "⑦ 锚点透传(resolveScope 请求锚/resolveModuleUsers 恒 OWNER/锚覆盖重载)"

# ---- ⑧ FILE-11/12 复检二补强: null 锚兜底 OWNER + 测试钉生产码/生产链 + 对账槽覆盖 ----
grep -q "req.getAnchor() != null" "$BE/common/scope/OrgScopeResolver.java" \
  && grep -q "? req.getAnchor() : ScopeRequest.AnchorType.OWNER" "$BE/common/scope/OrgScopeResolver.java" \
  || fail "⑧ resolveScope 缺 null 锚兜底 OWNER(FILE-11)"
grep -q '"file:acl:manage"' "$ROOT/aigicrm-backend/src/test/java/com/aigicrm/common/auth/KernelScopeTest.java" \
  || fail "⑧ 锚点用例未钉生产码 file:acl:manage(FILE-12, 不得用退役死码 file:manage)"
TEST_M="$ROOT/aigicrm-backend/src/test/java/com/aigicrm/module/file/service/FolderPermissionMatrixOrgChannelTest.java"
[ -f "$TEST_M" ] || fail "⑧ 缺 matrixDeptSet→check 生产链回归钉(FolderPermissionMatrixOrgChannelTest)"
grep -q 'new Slot("file", "manage"' "$BE/module/system/service/PermReconcileService.java" \
  && grep -q 'new Slot("file", "delete"' "$BE/module/system/service/PermReconcileService.java" \
  || fail "⑧ 对账 SLOTS 缺 file|manage / file|delete 槽(FILE-12)"
# 【FILE-13 P2 复检三】对账 ORG 通道: file manage/delete 必须有显式 ORG 锚槽行(与 matrixDeptSet 同源)
# 【PERM-CENTER-UNIFY-DELTA-20261228】槽清单扩到 27 码（Slot 第 5 参=显式码，一槽多码各一对），正则去尾括号兼容 4/5 参两种写法
grep -q 'new Slot("file", "manage", false, ScopeRequest.AnchorType.ORG' "$BE/module/system/service/PermReconcileService.java" \
  && grep -q 'new Slot("file", "delete", false, ScopeRequest.AnchorType.ORG' "$BE/module/system/service/PermReconcileService.java" \
  || fail "⑧ 对账槽缺 ORG 锚行(FILE-13, 否则 0 差异只覆盖 OWNER 通道)"
pass "⑧ 复检二/三补强(null 锚兜底/生产码用例/matrixDeptSet 生产链钉/对账槽覆盖+ORG 锚行)"

# ---- ⑨ P4.2 写点通知契约(2026-11-27): 运行期权限配置写后必须推进 epoch ----
# 用户口径: 管理员勾选后对被勾选人 ≤1s 生效(含已打开页面)。服务器鉴权虽实时读表,
# 但客户端要感知必须 bump epoch; 新增写点漏掉会让页面停留在旧权限。
check_write_point() {
  local file="$1" expect="$2" label="$3"
  [ -f "$file" ] || fail "⑨ 缺文件: $label"
  grep -q "PermEpochService" "$file" || fail "⑨ $label 未接 PermEpochService"
  grep -q "markPermissionChanged" "$file" || fail "⑨ $label 缺 markPermissionChanged"
  grep -q "AfterCommit.run" "$file" || fail "⑨ $label 未在事务提交后推进"
  local n
  n=$(grep -c "markPermissionChanged();" "$file")
  [ "$n" -ge "$expect" ] || fail "⑨ $label 写点只有 $n 处推进(期望 >=$expect)"
}
check_write_point "$BE/module/file/service/FileGrantService.java" 2 "文件统一授权 save/delete"
check_write_point "$BE/module/file/service/FolderTypeDefaultService.java" 3 "文件类型默认授权 save/remove/renew"
check_write_point "$BE/module/incentive/controller/IncentivePermissionController.java" 2 "激励专项授权 grant/revoke"
check_write_point "$BE/module/sea/service/SeaConfigService.java" 3 "公海池名单 create/update/delete"
check_write_point "$BE/module/approval/service/ApprovalConfigService.java" 3 "审批流程 create/update/delete"
check_write_point "$BE/module/file/service/FolderAclService.java" 1 "夹级下载开关"
grep -q "READ_SWITCH_PREFIX" "$BE/module/system/service/SysConfigService.java" \
  || fail "⑨ SysConfigService 未识别 perm.read.* 变更"
grep -q "evictReadMode()" "$BE/module/system/service/SysConfigService.java" \
  || fail "⑨ perm.read.* 变更未清读模式缓存"
# 【PERM-SCOPE-DELTA-20261202 Q1】范围开关缓存(evictSwitchCache)随开关下线一并移除, 不再是写点
pass "⑨ P4.2 写点通知(文件/激励/公海/审批/夹开关 + perm.read 缓存失效)"

# ---- 负例自证: 构造违规内容必须被本契约抓出(防扫描器假绿) ----
if [ "$NEG" = "1" ]; then
  TMP="$(mktemp -d)"
  cat > "$TMP/probe.java" <<'PROBE'
class Probe { String x = "x-perm-epoch"; }
PROBE
  # 反向验证 ①: 临时移走过滤器文件应使 ① 失败
  mv "$BE/security/PermEpochHeaderFilter.java" "$TMP/"
  if bash "$0" >/dev/null 2>&1; then
    mv "$TMP/PermEpochHeaderFilter.java" "$BE/security/"
    rm -rf "$TMP"
    fail "负例自证失败: 移除 epoch 过滤器未被契约抓出(扫描器假绿)"
  fi
  mv "$TMP/PermEpochHeaderFilter.java" "$BE/security/"
  rm -rf "$TMP"
  pass "负例自证(移除守卫可测出=扫描器有效)"
fi

pass "权限内核契约全绿"
