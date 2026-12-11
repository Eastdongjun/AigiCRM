#!/usr/bin/env bash
# 校验"核心客户六项指标"契约在 UI / 后端 / 文档三处一致。
#
# 【2026-09-12 修正契约与权威文档的口径分歧】
#   原契约断言 `grep -Fq "indicator06" "$COMPOSABLE"`，失败信息为
#   "last scored indicator field is missing"。该断言**与权威口径矛盾**：
#
#   权威口径（docs/系统操作说明.md §12）：
#     所谓"六项指标" = **1 项硬性门槛（开票、回款均 ≥ 100 万）+ 5 项 1-3 分评分**，
#     "五项评分满分 15 分，核心客户要求五项合计至少 12 分"。
#   实现侧与之一致：
#     · 后端 StatisticsQueryService.java:69-71 indicatorScore()
#         = relationshipScore + indicator02 + indicator03 + indicator04 + indicator05
#       **不含 indicator06**（全仓仅实体字段声明，无任何读取点）
#     · 前端五项合计同样只加这 5 项（上限 15）
#     · IndicatorTab.vue 显示 '/ 15'
#   ⇒ 评分项就是 **5 项**，不是 6 项。
#
#   indicator_06 是**遗留列**：存在于 V1__baseline.sql:268 与实体
#   BizCustomerIndicator.java:23，生产 dump 22 行中 8 行有值（1~2），
#   但**代码从未读取**。
#
#   故本契约改为：断言 5 项评分字段齐全，并**显式断言 indicator06 不参与计分**，
#   把这个事实固化为可回归的约束，避免它日后被误当评分项重新启用。
#
# 【2026-09-13 权威定义位置收敛（断言未放宽，另加防漂移断言）】
#   新增/编辑客户表单也要录这 5 项评分，为避免"详情页一份、表单一份"两处标签漂移，
#   五项定义与合计公式收敛到唯一来源 aigicrm-ui/src/utils/customer-fields.js：
#     INDICATOR_FIELDS / sumIndicatorScore() / INDICATOR_MAX_SCORE / INDICATOR_CORE_THRESHOLD
#   客户详情（useCustomerDetail.js）改为消费该定义，不再自带一份。
#   因此本契约的断言对象从"详情 composable 里硬编码的 5 项"改为"共享定义文件"，
#   断言强度保持不变：仍要求恰好 5 项、上限 15、不含 indicator06；
#   并**新增**两条防漂移断言：详情页必须复用 sumIndicatorScore()、不得再复制一份标签口径。
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
UI="$ROOT/aigicrm-ui/src/views/customer/detail/IndicatorTab.vue"
FORM_SECTION="$ROOT/aigicrm-ui/src/views/customer/IndicatorSection.vue"
FIELDS="$ROOT/aigicrm-ui/src/utils/customer-fields.js"
COMPOSABLE="$ROOT/aigicrm-ui/src/composables/useCustomerDetail.js"
STATS="$ROOT/aigicrm-backend/src/main/java/com/aigicrm/module/statistics/service/StatisticsQueryService.java"
DOC="$ROOT/docs/系统操作说明.md"

fail() { echo "FAIL: $*" >&2; exit 1; }

# ---- 1) UI 必须显示 15 分上限（5 项 × 3 分）----
grep -Fq '/ 15' "$UI" || fail 'customer indicator UI must show a 15-point total (/ 15)'
grep -Eq 'INDICATOR_MAX_SCORE = 15' "$FIELDS" || fail 'shared indicator definition must pin the 15-point maximum'
grep -Fq 'INDICATOR_MAX_SCORE' "$FORM_SECTION" || fail 'customer form must show the 15-point maximum from the shared definition'

# ---- 2) 前端 5 项评分字段必须在唯一来源里齐全，且恰好 5 项 ----
for f in relationshipScore indicator02 indicator03 indicator04 indicator05; do
  grep -Fq "field: '$f'" "$FIELDS" || fail "scored indicator field missing in shared definition: $f"
done
field_count="$(grep -c "field: '" "$FIELDS" || true)"
[ "$field_count" = "5" ] || fail "shared definition must declare exactly 5 scored fields, found $field_count"

# ---- 3) 前端计分公式必须恰好由这 5 项求和 ----
grep -Fq 'INDICATOR_FIELDS.reduce' "$FIELDS" || fail 'shared total must sum INDICATOR_FIELDS (sumIndicatorScore)'
grep -Fq 'sumIndicatorScore(' "$COMPOSABLE" || fail 'customer detail must reuse the shared total (sumIndicatorScore)'
# 防漂移：详情页不得再**内联定义**指标/客情标签口径。c1f43a27 客情字典化后, 消费共享
# RELATIONSHIP_OPTIONS_FALLBACK 的 .dictLabel 字段是合法用法(单一来源仍是 customer-fields);
# 禁的是在本文件内出现 label/dictLabel 键值对字面量(第二份口径)
if grep -Eq "dictLabel: *'" "$COMPOSABLE"; then
  fail 'customer detail must not INLINE-define label definitions (consume shared utils/customer-fields.js; reading .dictLabel from shared constants is allowed)'
fi

# ---- 4) 后端计分公式必须恰好是这 5 项 ----
grep -Eq 'getRelationshipScore\(\)' "$STATS" || fail 'backend score must include relationshipScore'
for g in getIndicator02 getIndicator03 getIndicator04 getIndicator05; do
  grep -Fq "$g" "$STATS" || fail "backend score missing $g"
done

# ---- 5) 遗留列不得参与计分（把事实固化为约束）----
if grep -Fq 'indicator06' "$FIELDS"; then
  fail 'shared indicator definition must not include indicator06 (vestigial column; docs §12 says 5 scored items)'
fi
if grep -Fq 'indicator06' "$COMPOSABLE"; then
  fail 'UI total must not include indicator06 (vestigial column; docs §12 says 5 scored items)'
fi
# 后端 indicatorScore 方法体内不得出现 getIndicator06
if awk '/int indicatorScore|indicatorScore\(/,/^    }/' "$STATS" | grep -Fq 'getIndicator06'; then
  fail 'backend indicatorScore must not include getIndicator06 (vestigial column)'
fi

# ---- 6) 其余既有断言 ----
# 【2026-10-11 钉随裁决】2026-10-10 用户裁决: 判定金额源换 biz_customer_stage_amount(阶段总额制),
# 逐笔 invoice/payment mapper 不再用于判定——钉随重锚为阶段总额 mapper
grep -Fq 'BizCustomerStageAmountMapper' "$STATS" || fail 'statistics must load stage-amount totals (2026-10-10 ruling)'
grep -Fq 'coreTypeOf' "$STATS" || fail 'statistics must centralize core-customer threshold logic (coreTypeOf)'  # 【钉随裁决】三态化后入口=coreTypeOf(真核心/争核心)
# 【2026-11-03 门槛配置化】文档钉随重锚: 双门槛(真核心/争核心)措辞替代旧单门槛 100 万字面量
grep -Fq '开票、回款均 ≥ 真核心门槛' "$DOC" || fail 'operator documentation must state the dual financial thresholds (major/minor)'
grep -Fq '五项评分满分 15 分' "$DOC" || fail 'operator documentation must state the 5-item / 15-point rule'

# ---- 7) 【2026-11-03 用户令门槛配置化】双门槛不落死值: 配置键/管理入口/自动刷新全链正钉 + 硬编码反钉 ----
# 【2026-11-25 重锚】门槛的读取与核心判定自 d1672e06 起在 CustomerIndicatorService 里(CustomerService 只留
#   常量别名与转发)。正钉跟着指到它; 反钉改为对 customer service 目录递归, 下次再拆类也不会漏。
CS="$ROOT/aigicrm-backend/src/main/java/com/aigicrm/module/customer/service/CustomerService.java"
CSI="$ROOT/aigicrm-backend/src/main/java/com/aigicrm/module/customer/service/CustomerIndicatorService.java"
CSDIR="$ROOT/aigicrm-backend/src/main/java/com/aigicrm/module/customer/service"
# 【2026-12-11 钉随重锚】CONTROLLER-ENTITY-CLEANUP-DELTA-20261210: 整表保存的校验与「门槛变了才全量刷新」从
#   SysConfigController 逐字搬进 SysConfigFacade(控制器不再直接用实体)。这一条钉的是「保存门槛必须触发全量刷新」,
#   正钉跟着指到门面; 断言本身没有放宽。
CONFFACADE="$ROOT/aigicrm-backend/src/main/java/com/aigicrm/module/system/service/SysConfigFacade.java"
MIG="$ROOT/aigicrm-backend/src/main/resources/db/migration/V2026.11.03.1__core_threshold_config.sql"
BASIC="$ROOT/aigicrm-ui/src/views/system/BasicSettings.vue"
grep -Fq 'customer.core.minor.wan' "$MIG" || fail 'migration V2026.11.03.1 must seed customer.core.minor.wan'
grep -Fq 'customer.core.major.wan' "$MIG" || fail 'migration V2026.11.03.1 must seed customer.core.major.wan'
grep -Fq 'CORE_MINOR_WAN_KEY = "customer.core.minor.wan"' "$CSI" || fail 'CustomerIndicatorService must define the minor threshold config key'
grep -Fq 'CORE_MAJOR_WAN_KEY = "customer.core.major.wan"' "$CSI" || fail 'CustomerIndicatorService must define the major threshold config key'
grep -Fq 'configDecimal' "$CSI" || fail 'CustomerIndicatorService must read thresholds from sys_config (configDecimal)'
grep -Fq 'configDecimal' "$STATS" || fail 'StatisticsQueryService must read thresholds from sys_config (configDecimal)'
grep -Fq 'recalculateAllCoreStatuses' "$CSI" || fail 'CustomerIndicatorService must implement full core-status refresh (recalculateAllCoreStatuses)'
grep -Fq 'recalculateAllCoreStatuses' "$CS" || fail 'CustomerService must expose full core-status refresh (recalculateAllCoreStatuses; SysConfigFacade calls it here)'
grep -Fq 'recalculateAllCoreStatuses' "$CONFFACADE" || fail 'SysConfigFacade must trigger full refresh after threshold change (moved from SysConfigController)'
grep -Fq 'customer.core.major.wan' "$BASIC" || fail 'admin UI (BasicSettings) must bind the major threshold config key'
grep -Fq 'customer.core.minor.wan' "$BASIC" || fail 'admin UI (BasicSettings) must bind the minor threshold config key'
# 反钉: 判定服务不得再出现写死门槛常量(配置化后唯一来源=sys_config, 脏值回退默认仅作兜底)
if grep -rqF 'CORE_ANNUAL_THRESHOLD' "$CSDIR"; then
  fail 'customer services must not hardcode CORE_ANNUAL_THRESHOLD (config-driven since 2026-11-03)'
fi
if grep -Fq 'CORE_THRESHOLD' "$STATS"; then
  fail 'StatisticsQueryService must not hardcode CORE_THRESHOLD (config-driven since 2026-11-03)'
fi

echo 'PASS: 六项指标契约一致（1 硬门槛 + 5 项评分，上限 15 分；口径唯一来源 utils/customer-fields.js；indicator06 确认不参与计分；核心双门槛=系统配置不落死值，保存即全量刷新）'
