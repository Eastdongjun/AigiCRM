#!/usr/bin/env bash
# Validate the mobile approval submission contract without live credentials.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
API="$ROOT/aigicrm-miniprogram/api/approval.js"
PAGE="$ROOT/aigicrm-miniprogram/pages/approval/index.js"
WXML="$ROOT/aigicrm-miniprogram/pages/approval/index.wxml"
WXSS="$ROOT/aigicrm-miniprogram/pages/approval/index.wxss"
DETAIL_WXML="$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml"
DETAIL_WXSS="$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxss"
DEMO="$ROOT/aigicrm-miniprogram/data/demo.js"
CONTROLLER="$ROOT/aigicrm-backend/src/main/java/com/aigicrm/module/approval/controller/ApprovalController.java"
SEA_API="$ROOT/aigicrm-miniprogram/api/sea.js"
SEA_PAGE="$ROOT/aigicrm-miniprogram/pages/sea/index.js"
SEA_CONTROLLER="$ROOT/aigicrm-backend/src/main/java/com/aigicrm/module/sea/controller/SeaController.java"
AUTOMATOR_PACKAGE="$ROOT/scripts/miniprogram/package.json"
AUTOMATOR_SCRIPT="$ROOT/scripts/miniprogram/verify-approval-center.mjs"

fail() { echo "FAIL: $*" >&2; exit 1; }

grep -Fq "url: '/api/approval/submit'" "$API" || fail 'mobile API wrapper does not target approval submit'
grep -Fq "method: 'POST'" "$API" || fail 'mobile approval submit must use POST'
# 【2026-10-12 钉随体检H2】ff5f01a8 有意移除 MP『发起客户释放审批』死入口:
# 无出厂流程配置提交必 400, executeApprovalAction 无 customer_release 分支即便走完审批零业务生效;
# PC 释放走直连接口。钉随退役 + 防复活守卫
if rg -Fq "submitApproval({ type: 'customer_release'" "$PAGE"; then
  fail 'mobile must not revive the customer-release submit dead entry (H2: submit always 400, zero business effect; PC uses direct endpoint)'
fi
# 同上随 H2 退役(actionAfterApprove: release 属同一死入口)
grep -Fq "customerId: 1" "$DEMO" || fail 'demo approval records must link to customer archive'
grep -Fq "customerName: '山西晋能集团中阳煤业'" "$DEMO" || fail 'demo approval records must expose customer name'
grep -Fq "customerIndustry: '煤矿'" "$DEMO" || fail 'demo approval records must expose customer industry'
grep -Fq "approvalCode" "$PAGE" || fail 'mobile approval list must retain PC approval code'
grep -Fq "customerId: item.customerId || item.customer_id || ''" "$PAGE" || fail 'mobile approval list must retain linked customer id'
grep -Fq "openCustomer(e)" "$PAGE" || fail 'mobile approval list customer archive action is missing'
grep -Fq "/pages/customer/detail/index?id=\${item.customerId}&from=approval" "$PAGE" || fail 'mobile approval list must navigate to customer archive'
grep -Fq "buildApprovalParams" "$PAGE" || fail 'mobile approval list must build PC-parity query params'
grep -Fq "keyword: this.data.keyword.trim() || undefined" "$PAGE" || fail 'mobile approval keyword search does not reach backend like PC'
grep -Fq "params.type = type.value" "$PAGE" || fail 'mobile approval type filter is not sent to backend like PC'
grep -Fq "params.deptId = dept.id" "$PAGE" || fail 'mobile approval department filter is not sent to backend like PC'
grep -Fq "getDepts" "$PAGE" || fail 'mobile approval department filter does not load department tree'
grep -Fq "key: 'mine'" "$PAGE" || fail 'mobile approval mine tab is missing'
grep -Fq "key: 'reviewing'" "$PAGE" || fail 'mobile approval reviewing tab is missing'
grep -Fq "key: 'rejected'" "$PAGE" || fail 'mobile approval rejected tab is missing'
grep -Fq "currentNode" "$PAGE" || fail 'mobile approval list must retain PC current node'
grep -Fq "updatedAt" "$PAGE" || fail 'mobile approval list must retain PC updated time'
grep -Fq "approvalTypeLabel" "$PAGE" || fail 'mobile approval list must normalize approval type labels like PC'
grep -Fq "approvalStatusText" "$PAGE" || fail 'mobile approval list must normalize approval status text like PC'
# 【2026-09-30 锚点重钉】68947aee 去重正确移除列表页未用的 nodeStatusText 导入(行为不变);
# 节点状态文案归一的真实使用点在详情页 —— 钉随代码走到正确的文件, 断言语义不降
DETAIL="$ROOT/aigicrm-miniprogram/pages/approval/detail/index.js"
grep -Fq "nodeStatusText" "$DETAIL" || fail 'mobile approval detail must normalize node status text like PC'
grep -Fq "isPending: pendingStatus(status)" "$PAGE" || fail 'mobile approval list must normalize PC pending status variants before WXML'
grep -Fq "pendingStatus(status)" "$PAGE" || fail 'mobile approval list pending status helper is missing'
# 【2026-09-30 锚点重钉】E6 去重后状态映射收敛到共享模块 utils/label-maps —— 钉随代码移到共享模块
LABEL_MAPS="$ROOT/aigicrm-miniprogram/utils/label-maps.js"
# 【2026-10-09 钉随代码】2fe92ad7 UI冲刺有意统一 pending 文案「待提交」→「待审批」(与PC及页签一致), 钉随重锚
grep -Fq "PENDING: '待审批'" "$LABEL_MAPS" || fail 'mobile label-maps must display PC pending status variants as labels'
grep -Fq "WAITING: '待审批'" "$LABEL_MAPS" || fail 'mobile label-maps must display PC waiting status variants as labels'
grep -Fq "buildApprovalView" "$PAGE" || fail 'mobile approval list must normalize page view state before WXML'
grep -Fq "buildApprovalItemView" "$PAGE" || fail 'mobile approval list must normalize list rows before WXML'
grep -Fq "showRejectAction" "$PAGE" || fail 'mobile approval list must normalize reject action visibility before WXML'
grep -Fq "showApproveAction" "$PAGE" || fail 'mobile approval list must normalize approve action visibility before WXML'
grep -Fq "showCustomerAction" "$PAGE" || fail 'mobile approval list must normalize customer action visibility before WXML'
grep -Fq "buildApprovalStatsView" "$PAGE" || fail 'mobile approval stats must be normalized before WXML'
grep -Fq "buildApprovalTabs" "$PAGE" || fail 'mobile approval tabs must be normalized before WXML'
grep -Fq "refreshApprovalView" "$PAGE" || fail 'mobile approval view refresh helper is missing'
grep -Fq "refreshLoading" "$PAGE" || fail 'mobile approval list must expose normalized refresh loading state'
grep -Fq "refreshText" "$PAGE" || fail 'mobile approval list must expose normalized refresh label'
grep -Fq "showLoading" "$PAGE" || fail 'mobile approval list must expose normalized loading visibility'
grep -Fq "loadingText" "$PAGE" || fail 'mobile approval list must expose normalized loading text'
grep -Fq "typeText" "$PAGE" || fail 'mobile approval list must expose normalized type text'
grep -Fq "queueSummary" "$PAGE" || fail 'mobile approval list must expose normalized queue summary'
grep -Fq "queueChips" "$PAGE" || fail 'mobile approval list must expose normalized queue filter chips'
grep -Fq "queueResultText" "$PAGE" || fail 'mobile approval list must expose normalized queue result text'
grep -Fq "statusText" "$PAGE" || fail 'mobile approval list must expose normalized status text'
grep -Fq "codeText" "$PAGE" || fail 'mobile approval list must expose normalized approval code text'
grep -Fq "currentNodeText" "$PAGE" || fail 'mobile approval list must expose normalized current node text'
grep -Fq "approvalView.list" "$WXML" || fail 'mobile approval WXML must render normalized approval rows'
grep -Fq "approvalView.refreshLoading" "$WXML" || fail 'mobile approval refresh button must use normalized loading state'
grep -Fq "approvalView.refreshText" "$WXML" || fail 'mobile approval refresh button must use normalized label'
grep -Fq "approvalView.showLoading" "$WXML" || fail 'mobile approval loading card must use normalized visibility'
grep -Fq "approvalView.loadingText" "$WXML" || fail 'mobile approval loading card must use normalized copy'
grep -Fq "item.typeText" "$WXML" || fail 'mobile approval list must display normalized type label'
grep -Fq "item.statusText" "$WXML" || fail 'mobile approval list must display normalized status label'
grep -Fq "搜索编号、客户名、申请人" "$WXML" || fail 'mobile approval keyword search UI is missing'
grep -Fq "全部类型" "$PAGE" || fail 'mobile approval type filter UI fallback is missing'
grep -Fq "全部部门" "$PAGE" || fail 'mobile approval department filter UI fallback is missing'
grep -Fq "bindchange=\"chooseType\"" "$WXML" || fail 'mobile approval type picker binding is missing'
grep -Fq "bindchange=\"chooseDept\"" "$WXML" || fail 'mobile approval department picker binding is missing'
grep -Fq "approval-tab-count" "$WXML" || fail 'mobile approval tab counts are missing'
# 【2026-11-07 用户令"骨架优化 边框优化 字体优化"重锚】队列卡压缩单行(摘要左+结果徽标右):
# 原"当前审批队列"标题与 2×2 queueChips 迷你卡和页签/筛选信息重复, 一并退役;
# 规范化队列状态仍由 queueSummary/queueResultText 承载(PAGE 侧 queueChips 计算保留), 意图不变
grep -Fq "approvalView.queueSummary" "$WXML" || fail 'mobile approval queue summary must use normalized view state'
grep -Fq "approvalView.queueResultText" "$WXML" || fail 'mobile approval queue result text must use normalized view state'
grep -Fq "approval-queue-summary" "$WXSS" || fail 'mobile approval queue summary style is missing'
grep -Fq 'approvedThisMonth' "$PAGE" || fail 'mobile approval stats must show PC approved-this-month metric'
grep -Fq 'rejectedThisMonth' "$PAGE" || fail 'mobile approval stats must show PC rejected-this-month metric'
grep -Fq '本月通过' "$PAGE" || fail 'mobile approval stats must show PC approved label'
grep -Fq '本月驳回' "$PAGE" || fail 'mobile approval stats must show PC rejected label'
grep -Fq ".approval-search-btn" "$WXSS" || fail 'mobile approval search button is not compactly styled'
grep -Fq ".approval-queue-card" "$WXSS" || fail 'mobile approval queue summary style is missing'
grep -Fq "approval-action-row" "$WXML" || fail 'mobile approval actions must use compact local action row'
grep -Fq "approval-link-action" "$WXML" || fail 'mobile approval detail action must be compactly styled'
grep -Fq "客户档案" "$WXML" || fail 'mobile approval list customer archive button is missing'
grep -Fq 'bindtap="openCustomer"' "$WXML" || fail 'mobile approval list customer archive button is not bound'
grep -Fq "approval-reject-action" "$WXML" || fail 'mobile approval reject action must be compactly styled'
grep -Fq "approval-approve-action" "$WXML" || fail 'mobile approval approve action must be compactly styled'
# 【2026-09-30 钉随代码】selectedApproval 模态三钉随 D35 死代码删除(1b3c865b 证实弹窗永假); 列表行钉保留
# 【2026-09-30 锚点重钉】
grep -Fq "item.showRejectAction" "$WXML" || fail 'mobile approval list reject action must use normalized action visibility'
grep -Fq "item.showApproveAction" "$WXML" || fail 'mobile approval list approve action must use normalized action visibility'
! grep -Fq "canReject &&" "$WXML" || fail 'mobile approval WXML must not combine permission and status logic directly'
! grep -Fq "canApprove &&" "$WXML" || fail 'mobile approval WXML must not combine permission and status logic directly'
! grep -Fq "item.status==='pending'" "$WXML" || fail 'mobile approval list must not duplicate pending status variants in WXML'
! grep -Fq "stats.pending || 0" "$WXML" || fail 'mobile approval WXML must not compute stats fallbacks'
! grep -Fq "tab===item.key" "$WXML" || fail 'mobile approval WXML must not compute active tab state'
! grep -Fq "typeOptions[selectedTypeIndex]" "$WXML" || fail 'mobile approval WXML must not index type options directly'
! grep -Fq "deptOptions[selectedDeptIndex]" "$WXML" || fail 'mobile approval WXML must not index department options directly'
! grep -Fq "statusLabel ||" "$WXML" || fail 'mobile approval WXML must not duplicate status fallback logic'
! grep -Fq "approvalCode ||" "$WXML" || fail 'mobile approval WXML must not duplicate code fallback logic'
! grep -Fq "nodes.length" "$WXML" || fail 'mobile approval WXML must not inspect node array length directly'
! grep -Fq "{{loading}}" "$WXML" || fail 'mobile approval WXML must not bind raw loading state directly'
grep -Fq ".approval-action-row button" "$WXSS" || fail 'mobile approval action buttons must override oversized global button styles'
grep -Fq "height:50rpx" "$WXSS" || fail 'mobile approval action buttons must stay compact'
grep -Fq "actionAfterApprove" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.js" || fail 'mobile approval detail must retain post-approval action'
grep -Fq "approvalTypeLabel" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.js" || fail 'mobile approval detail must normalize approval type labels like PC'
grep -Fq "approvalStatusText" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.js" || fail 'mobile approval detail must normalize approval status text like PC'
grep -Fq "nodeStatusText" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.js" || fail 'mobile approval detail must normalize node status text like PC'
grep -Fq "customerId: item.customerId || item.customer_id || ''" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.js" || fail 'mobile approval detail must retain linked customer id'
grep -Fq "openCustomer()" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.js" || fail 'mobile approval detail customer navigation is missing'
grep -Fq "/pages/customer/detail/index?id=\${approval.customerId}&from=approval" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.js" || fail 'mobile approval detail must navigate to customer archive'
grep -Fq "approvalStatusText" "$DETAIL" || fail 'mobile approval detail must use shared approval status text helper'
# 状态字面量钉在共享模块 label-maps(见上方 LABEL_MAPS 两钉), 详情页经共享函数消费
grep -Fq "审批编号" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail must show approval code'
grep -Fq "当前节点" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail must show current node'
grep -Fq "通过后动作" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail must show post-approval action'
grep -Fq "更新时间" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail must show updated time'
grep -Fq "查看客户完整档案" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail must expose customer archive navigation'
grep -Fq 'bindtap="openCustomer"' "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail customer archive action is not bound'
grep -Fq "formatApprovalSupplement" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.js" || fail 'mobile approval detail must format PC extraData supplement'
grep -Fq "JSON.stringify(JSON.parse(text), null, 2)" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.js" || fail 'mobile approval detail must pretty-print JSON supplement like PC'
grep -Fq "isPending: pendingStatus(status)" "$DETAIL" || fail 'mobile approval detail must normalize PC pending status variants'
grep -Fq "buildApprovalView" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.js" || fail 'mobile approval detail must normalize view state before WXML'
grep -Fq "buildNodeView" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.js" || fail 'mobile approval detail node timeline must be normalized before WXML'
grep -Fq "setApprovalData" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.js" || fail 'mobile approval detail must refresh normalized view state with approval changes'
grep -Fq "showLoading" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.js" || fail 'mobile approval detail loading state must be normalized in JS'
grep -Fq "loadingText" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.js" || fail 'mobile approval detail loading text must be normalized in JS'
grep -Fq "showEmpty" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.js" || fail 'mobile approval detail empty state must be normalized in JS'
grep -Fq "showRejectAction" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.js" || fail 'mobile approval detail reject action visibility must be normalized before WXML'
grep -Fq "showApproveAction" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.js" || fail 'mobile approval detail approve action visibility must be normalized before WXML'
grep -Fq "approvalView.hasApproval" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail WXML must render normalized approval view'
grep -Fq "approvalView.showLoading" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail loading card must use normalized visibility'
grep -Fq "approvalView.loadingText" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail loading card must use normalized copy'
grep -Fq "approvalView.showEmpty" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail empty card must use normalized visibility'
grep -Fq "approvalView.codeText" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail must display normalized approval code text'
grep -Fq "approvalView.currentNodeText" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail must display normalized current node text'
grep -Fq "approvalView.showRejectReason" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail reject reason must use normalized permission-aware state'
grep -Fq "approvalView.showRejectAction" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail reject action must use normalized action visibility'
grep -Fq "approvalView.showApproveAction" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail approve action must use normalized action visibility'
grep -Fq "approvalView.showActions" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail actions must share normalized pending state'
grep -Fq "申请补充" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail must label approval supplement like PC'
grep -Fq "approval-node-comment" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail must show node approval comments'
! grep -Fq "canReject &&" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail WXML must not combine permission and status logic directly'
! grep -Fq 'wx:if="{{canReject}}"' "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail reject button must not bind raw permission state directly'
! grep -Fq 'wx:if="{{canApprove}}"' "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail approve button must not bind raw permission state directly'
! grep -Fq "approval.statusLabel || approval.status" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail WXML must not duplicate status fallback logic'
! grep -Fq "approval.approvalCode || approval.id" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail WXML must not duplicate code fallback logic'
! grep -Fq "approval.currentNode ||" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail WXML must not duplicate current-node fallback logic'
! grep -Fq "approval.nodes.length" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail WXML must not inspect node array length directly'
! grep -Fq "item.approverName ||" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail WXML must not duplicate node approver fallback logic'
! grep -Fq "item.comment ||" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail WXML must not duplicate node comment fallback logic'
! grep -Fq "{{loading}}" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.wxml" || fail 'mobile approval detail WXML must not bind raw loading state directly'
grep -Fq "approval-reject-action" "$DETAIL_WXML" || fail 'mobile approval detail reject button must use compact local style'
grep -Fq "approval-approve-action" "$DETAIL_WXML" || fail 'mobile approval detail approve button must use compact local style'
grep -Fq ".approval-detail-actions button" "$DETAIL_WXSS" || fail 'mobile approval detail actions must override oversized global button styles'
grep -Fq "height:52rpx" "$DETAIL_WXSS" || fail 'mobile approval detail action buttons must stay compact'
grep -Fq "@PostMapping(\"/submit\")" "$CONTROLLER" || fail 'backend submit route is missing'
grep -Fq "approval:view" "$CONTROLLER" || fail 'backend submit permission contract is missing'
grep -Fq 'params.get("actionAfterApprove")' "$CONTROLLER" || fail 'backend actionAfterApprove mapping is missing'
grep -Fq "if (getApp().globalData.demoMode)" "$PAGE" || fail 'demo approval write guard is missing'
grep -Fq "const status = action === 'approve' ? 'approved' : 'rejected'" "$PAGE" || fail 'demo approval state update is missing'
grep -Fq 'verify:approval-center' "$AUTOMATOR_PACKAGE" || fail 'approval center DevTools automator script is not exposed'
grep -Fq 'verifyApprovalCenterPage' "$AUTOMATOR_SCRIPT" || fail 'approval center DevTools automator does not verify page UI'
grep -Fq "approvedStatus === 'approved'" "$AUTOMATOR_SCRIPT" || fail 'approval center DevTools automator does not assert approve action'
grep -Fq "rejectedStatus === 'rejected'" "$AUTOMATOR_SCRIPT" || fail 'approval center DevTools automator does not assert reject action'
grep -Fq "submitReleaseApproval" "$AUTOMATOR_SCRIPT" || fail 'approval center DevTools automator does not verify release submission'
grep -Fq 'approval-center-actions.png' "$AUTOMATOR_SCRIPT" || fail 'approval center DevTools automator does not capture UI evidence'
grep -Fq 'AP-20260915-001' "$AUTOMATOR_SCRIPT" || fail 'approval center DevTools automator does not verify approval code'
grep -Fq '客户释放' "$AUTOMATOR_SCRIPT" || fail 'approval center DevTools automator does not verify type label'
grep -Fq '待提交' "$AUTOMATOR_SCRIPT" || fail 'approval center DevTools automator does not verify status label'
grep -Fq '当前节点 直属经理审批' "$AUTOMATOR_SCRIPT" || fail 'approval center DevTools automator does not verify current node'
grep -Fq '通过后动作 release' "$AUTOMATOR_SCRIPT" || fail 'approval center DevTools automator does not verify post-approval action'
grep -Fq "if (getApp().globalData.demoMode)" "$ROOT/aigicrm-miniprogram/pages/approval/detail/index.js" || fail 'demo approval detail write guard is missing'
grep -Fq "'/api/approval/' + id + '/approve'" "$ROOT/aigicrm-miniprogram/api/approval.js" || fail 'mobile approve route is missing'
grep -Fq "'/api/approval/' + id + '/reject'" "$ROOT/aigicrm-miniprogram/api/approval.js" || fail 'mobile reject route is missing'
# 【PR-02 2026-09-19】审计留痕改为条件流转持久化(pending→approved/rejected 条件更新,防重复点击)
# 【2026-12-09 钉随代码】通过 / 驳回的条件流转持久化从 ApprovalService 原样搬进 ApprovalStateMachine(门面只做委托, 事务边界不变);
# 「审计留痕靠条件流转持久化」这条约束跟着代码走, 钉随代码改指新位置, 断言语义不降
APPROVAL_STATE_MACHINE="$ROOT/aigicrm-backend/src/main/java/com/aigicrm/module/approval/service/ApprovalStateMachine.java"
grep -Fq '.set(BizApprovalNode::getAction, "approve")' "$APPROVAL_STATE_MACHINE" || fail 'approve audit action persistence is missing'
grep -Fq '.set(BizApprovalNode::getAction, "reject")' "$APPROVAL_STATE_MACHINE" || fail 'reject audit action persistence is missing'
grep -Fq '.set(BizApprovalNode::getComment, comment)' "$APPROVAL_STATE_MACHINE" || fail 'approval audit comment persistence is missing'
grep -Fq '.set(BizApprovalNode::getOperatedAt, LocalDateTime.now())' "$APPROVAL_STATE_MACHINE" || fail 'approval audit timestamp persistence is missing'

grep -Fq "url: '/api/sea/claim-records'" "$SEA_API" || fail 'mobile sea API does not target claim records'
grep -Fq "type: 'claim'" "$SEA_PAGE" || fail 'mobile sea page does not submit claim approval'
grep -Fq "actionAfterApprove: '客户归属→本人'" "$SEA_PAGE" || fail 'mobile sea claim post-approval action is missing'
grep -Fq '@GetMapping("/claim-records")' "$SEA_CONTROLLER" || fail 'backend claim records route is missing'
# 【2026-12-09 钉随代码】捞取记录的查询、拼行、统计从 SeaController 原样搬进 SeaClaimRecordService(控制器不再直查 Mapper);
# 「只列捞取申请」这条约束跟着查询走, 钉随代码改指新位置, 断言语义不降
SEA_CLAIM_SERVICE="$ROOT/aigicrm-backend/src/main/java/com/aigicrm/module/sea/service/SeaClaimRecordService.java"
grep -Fq 'BizApproval::getApprovalType' "$SEA_CLAIM_SERVICE" || fail 'backend claim records must filter approval type'

# 【2026-12-30 双端对齐 Phase 3.2】节点转交 + 延期审批通过并调整天数
grep -Fq "transferApprovalNode" "$API" || fail 'mobile approval API wrapper is missing transferApprovalNode'
grep -Fq "/nodes/\${nodeId}/transfer" "$API" || fail 'mobile approval transfer route is miswired'
grep -Fq "payload.extendDays = String(extendDays)" "$API" || fail 'mobile approveApproval must forward extendDays'
grep -Fq "transferApprovalNode" "$DETAIL" || fail 'mobile approval detail does not call transferApprovalNode'
grep -Fq "hasPermission('approval:transfer')" "$DETAIL" || fail 'mobile approval detail transfer permission gate is missing'
grep -Fq "hasPermission('approval:approve')" "$DETAIL" || fail 'mobile approval detail approve permission gate is missing'
grep -Fq "showTransferAction" "$DETAIL" || fail 'mobile approval detail node transfer action is not normalized'
grep -Fq "showTransferAction" "$DETAIL_WXML" || fail 'mobile approval detail WXML does not render node transfer action'
grep -Fq "openExtendApprove" "$DETAIL" || fail 'mobile approval detail extend approve entry is missing'
grep -Fq "confirmExtendApprove" "$DETAIL_WXML" || fail 'mobile approval detail WXML extend approve confirm is missing'
grep -Fq "通过并延期" "$DETAIL" || fail 'mobile approval detail extend approve label is missing'
grep -Fq "extendDays: String(days)" "$DETAIL" || fail 'mobile approval detail must submit adjusted extendDays'
grep -Fq "transferVisible" "$DETAIL_WXML" || fail 'mobile approval detail WXML transfer modal is missing'
grep -Fq "extendVisible" "$DETAIL_WXML" || fail 'mobile approval detail WXML extend modal is missing'
grep -Fq "approval-transfer-action" "$DETAIL_WXSS" || fail 'mobile approval detail transfer action style is missing'
grep -Fq "approval-modal-actions" "$DETAIL_WXSS" || fail 'mobile approval detail modal style is missing'
grep -Fq "createTask" "$ROOT/aigicrm-miniprogram/pages/task/index.js" || fail 'mobile task page create entry is missing'
grep -Fq "updateTask" "$ROOT/aigicrm-miniprogram/pages/task/index.js" || fail 'mobile task page update entry is missing'
grep -Fq "hasPermission('task:manage')" "$ROOT/aigicrm-miniprogram/pages/task/index.js" || fail 'mobile task manage gate is missing'
grep -Fq "getReminderDetail" "$ROOT/aigicrm-miniprogram/api/reminder.js" || fail 'mobile reminder detail wrapper is missing'

echo 'PASS: mobile approval submission contract is aligned.'
