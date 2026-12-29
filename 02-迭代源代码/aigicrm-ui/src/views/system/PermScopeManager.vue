<template>
  <div class="psm">
    <!-- 【2026-11-03 权限中心重设计】骨架 = 给谁(主体chips) → 权限模块(左栏) → 权限明细(右栏行卡)。
         旧版 12模块×N角色 密格矩阵每格塞三控件、说明糊成一团, 已整体退役;
         数据链不变: 功能勾选 togglePerm→PUT /system/roles/{id}; 范围/锚点 perm-scopes 四函数。 -->
    <div class="psm-bar">
      <el-radio-group v-model="assigneeMode" size="small" @change="onModeChange">
        <el-radio-button value="ROLE">按角色</el-radio-button>
        <el-radio-button value="POSITION">按岗位</el-radio-button>
        <el-radio-button value="USER">按用户</el-radio-button>
      </el-radio-group>
      <el-select v-if="assigneeMode !== 'ROLE'" v-model="selectedKey" size="small" placeholder="选择岗位 / 用户"
                 style="width: 240px" filterable
                 :filter-method="assigneeMode === 'USER' ? searchUserOptions : undefined"
                 @change="loadScopesForSelected" @focus="assigneeMode === 'USER' && searchUserOptions('')">
        <el-option v-for="o in assigneeOptions" :key="o.key" :label="o.label" :value="o.key" />
      </el-select>
      <el-button size="small" @click="loadAll">刷新</el-button>
      <span v-if="!canEditScope" class="psm-readonly">当前账号只读：需 system:scope:grant 才能修改</span>
    </div>

    <!-- ① 给谁: 角色chips(仅ROLE模式) -->
    <div v-if="assigneeMode === 'ROLE'" class="psm-who">
      <button v-for="r in allRoles" :key="r.id" class="psm-who-chip" :class="{ active: currentRoleId === r.id }"
              @click="switchRole(r)">
        <span class="psm-who-name">{{ r.roleName }}</span>
        <span class="psm-who-count">{{ enabledTotalOf(r) }} 项</span>
      </button>
      <span v-if="!allRoles.length && !permLoadError" class="psm-who-empty">加载中…</span>
    </div>

    <div v-if="permLoadError" class="psm-empty">
      <el-empty description="无权限查看权限矩阵（缺少 system:menu:view / system:role:view）或加载失败" />
      <p class="psm-empty-hint">如需配置权限：请联系系统管理员为你勾选对应查看码，或以管理员账号进入 系统设置 → 权限中心 操作。</p>
    </div>
    <div v-else-if="currentAssignee" class="psm-main">
      <!-- ② 权限模块(左栏) -->
      <aside class="psm-mods">
        <div class="psm-mods-title">权限模块</div>
        <button v-for="m in modules" :key="m.name" class="psm-mod" :class="{ active: current === m.name }"
                @click="current = m.name">
          <span class="psm-mod-name">{{ m.name }}</span>
          <span class="psm-mod-count" :class="{ on: enabledCountOf(m) > 0 }">
            <b>{{ enabledCountOf(m) }}</b>/{{ m.items.length }}
          </span>
        </button>
      </aside>

      <!-- ③ 权限明细(右栏) -->
      <section class="psm-detail">
        <header class="psm-head">
          <div class="psm-head-text">
            <div class="psm-head-title">{{ curModule?.name }}<span class="psm-head-sub"> · {{ currentAssigneeLabel }} · 已启用 {{ curEnabledCount }}/{{ curModule?.items.length }}</span></div>
            <div class="psm-head-hint">勾选 = 能做什么 · 范围 = 对谁的数据 · 默认按负责人；"按客户归属组织"为可选项（按人的档位固定按负责人）</div>
          </div>
          <div v-if="canEditScope && isRoleMode" class="psm-head-actions">
            <el-button size="small" @click="toggleModuleAll(false)">全不勾</el-button>
            <el-button size="small" type="primary" plain @click="toggleModuleAll(true)">全勾</el-button>
            <el-button size="small" type="danger" plain @click="resetCurrent">恢复默认范围</el-button>
          </div>
        </header>

        <!-- 【PERM-SCOPE-DELTA-20261202】角色默认范围: 未单独配置的权限码都按它(写 role_perm_scope 的"模块通配+动作通配"行)。
             角色管理弹窗里"整个角色一档"的下拉已下线, 这里是唯一入口。说明文字放第二行, 不和两个下拉抢宽度。 -->
        <div v-if="isRoleMode && currentRole" class="psm-default-row">
          <div class="psm-default-main">
            <div class="psm-default-info">
              <span class="psm-default-name">默认范围</span>
              <span class="psm-default-desc">下面没有单独配置的权限码，都按这个范围</span>
            </div>
            <div class="psm-row-ctrl">
              <el-select :model-value="defaultScopeOf()" size="small" class="psm-scope"
                         :disabled="!canEditScope" @change="(s) => saveDefaultScope(s)">
                <el-option v-for="o in scopeOptions" :key="o.value" :label="o.label" :value="o.value" :disabled="o.disabled" />
              </el-select>
              <el-select v-if="anchorOptional(defaultScopeOf())" :model-value="defaultAnchorOf()" size="small" class="psm-anchor"
                         :disabled="!canEditScope" @change="(a) => saveDefaultScope(defaultScopeOf(), a)">
                <el-option value="OWNER" label="按负责人" />
                <el-option value="ORG" label="按客户归属组织" />
              </el-select>
              <span v-else class="psm-anchor-fixed">按负责人</span>
            </div>
          </div>
          <div class="psm-default-note">
            <span>等级由宽到窄</span>
            <span v-if="!defaultEntry" class="psm-default-inherit">未单独设置，沿用角色旧默认</span>
            <span v-else-if="defaultScopeOf() !== roleDefaultTier" class="psm-default-inherit">
              角色旧默认：{{ scopeLabelOf(roleDefaultTier) }}
            </span>
          </div>
        </div>

        <!-- 【PERM-SCOPE-DELTA-20261206 R3】自定义组织集合: 这个角色的组织集合(勾选即含下级), 任一权限码选「自定义组织」时按它解析。
             可写入口从角色管理弹窗迁到这里: 12-02 下线"整角色一档"后, 新建角色在弹窗里选不到自定义组织档, 集合没地方维护。 -->
        <div v-if="isRoleMode && currentRole" class="psm-orgset-row">
          <div class="psm-default-info">
            <span class="psm-default-name">自定义组织集合</span>
            <span class="psm-default-desc">任一权限码选「自定义组织」时，按这里勾选的组织（含下级）生效；要先勾组织才能保存这一档</span>
          </div>
          <div class="psm-orgset-state">
            <el-tag v-if="orgSetLoaded" :type="orgSet.length ? 'success' : 'info'" size="small">
              {{ orgSet.length ? `${orgSet.length} 个组织` : '未勾选组织' }}
            </el-tag>
            <el-button link type="primary" size="small" @click="openOrgSet">{{ canEditOrgSet ? '维护' : '查看' }}</el-button>
            <span v-if="orgSetEmptyForRole && usesOrgSelectableTier" class="psm-orgset-warn">
              有权限码选了「自定义组织」但还没勾组织，这些码当前按「仅本人」生效
            </span>
          </div>
        </div>

        <div class="psm-rows">
          <div v-for="item in curModule?.items" :key="item.id" class="psm-row" :class="{ off: !isEnabled(item) }">
            <el-checkbox class="psm-row-check" :model-value="isEnabled(item)"
                         :disabled="!isRoleMode || !canEditScope || dependencyMissing(item) || adminOnlyBlocked(item)"
                         @change="() => onToggle(item)" />
            <div class="psm-row-info">
              <span class="psm-row-name">{{ item.label }}</span>
              <el-tag v-if="item.isField" size="small" type="info">字段级</el-tag>
              <el-tag v-if="item.adminOnly" size="small" type="danger">仅管理员</el-tag>
              <el-tag v-else-if="item.requiresOrgAdmin" size="small" type="warning">需组织管理员</el-tag>
              <!-- 【一期 2026-11-17】依赖禁用不再无声: 灰掉的行直接告诉管理员"先勾什么" -->
              <el-tag v-if="dependencyMissing(item)" size="small" type="warning">需先勾选：{{ dependsLabel(item) }}</el-tag>
              <code class="psm-row-code">{{ item.permission }}</code>
              <!-- 【TEST-GAP-PC-DEFECTS-DELTA-20261216 · CHK-20261216-04】带档位下拉的行: 说明放在「?」气泡里(鼠标放上去出);
                   气泡限宽(popper-class), 长说明折成几行对着「?」——不限宽度是一条一千多像素宽的长条 -->
              <el-tooltip v-if="isScopeDriven(item) && rowNote(item)" :content="rowNote(item)" placement="top" popper-class="psm-row-note-popper">
                <span class="psm-row-note" :aria-label="'说明：' + rowNote(item)">?</span>
              </el-tooltip>
            </div>
            <div class="psm-row-ctrl">
              <template v-if="isScopeDriven(item)">
                <el-select :model-value="scopeOf(item)" size="small" class="psm-scope"
                           :disabled="!canEditScope" @change="(s) => saveScope(item, s)">
                  <el-option v-for="o in scopeOptions" :key="o.value" :label="o.label" :value="o.value" :disabled="o.disabled" />
                </el-select>
                <!-- 【PERM-SCOPE-DELTA-20261206 R3】选了「自定义组织」的行标出组织集合状态(没勾组织时该档按仅本人生效, 不让它静默) -->
                <el-tag v-if="orgSetTagOf(scopeOf(item))" size="small" :type="orgSetTagOf(scopeOf(item))[0]" class="psm-orgset-tag">
                  {{ orgSetTagOf(scopeOf(item))[1] }}
                </el-tag>
                <!-- 【PERM-SCOPE-DELTA-20261202 Q2】仅本人/本人及直接下级/本人及下级 固定按负责人, 不提供锚点选择 -->
                <el-select v-if="anchorOptional(scopeOf(item))" :model-value="anchorOf(item)" size="small" class="psm-anchor"
                           :disabled="!canEditScope" @change="(a) => saveScope(item, scopeOf(item), a)">
                  <el-option value="OWNER" label="按负责人" />
                  <el-option value="ORG" label="按客户归属组织" />
                </el-select>
                <span v-else class="psm-anchor-fixed">按负责人</span>
                <!-- 自己没单独配置: 档位与锚点都跟随上方"默认范围"行(在这里改选会写成这一行自己的配置) -->
                <el-tooltip v-if="inheritsDefault(item)"
                            content="这一行没有单独配置，档位和锚点都跟随上方的「默认范围」；在这里改选会写成这一行自己的配置" placement="top">
                  <span class="psm-inherit">随默认</span>
                </el-tooltip>
                <el-tooltip v-if="anchorOptional(scopeOf(item)) && anchorOf(item) === 'ORG'"
                            content="按客户记录上的归属组织过滤（客户归属组织与负责人所在组织不一致时结果会不同）" placement="top">
                  <span class="psm-rec">组织</span>
                </el-tooltip>
              </template>
              <template v-else>
                <span class="psm-na" :title="'该权限的数据范围' + scopeOwnerOf(item) + '，这里只配置功能开关'">
                  {{ scopeOwnerOf(item) }}
                </span>
                <!-- 【一期 2026-11-17】控制面在专项面板的码, 给出直达入口(不再让管理员自己找页签) -->
                <el-button v-if="panelLinkOf(item)" link type="primary" size="small"
                           @click="emit('goto-panel', panelLinkOf(item).pane)">{{ panelLinkOf(item).label }} →</el-button>
              </template>
            </div>
          </div>
        </div>

        <!-- 人话摘要: 配完一眼回读 -->
        <footer class="psm-summary">
          <b>{{ currentAssigneeLabel }}</b> 在「{{ curModule?.name }}」：
          <template v-if="summaryLines.length">
            <span v-for="(line, i) in summaryLines" :key="i" class="psm-sum-chip">{{ line }}</span>
          </template>
          <span v-else class="psm-sum-none">未启用任何权限项</span>
        </footer>
      </section>
    </div>
    <el-empty v-else :description="assigneeMode === 'ROLE' ? '暂无角色可配置' : '请先选择岗位 / 用户'" />

    <!-- 自定义组织集合维护弹窗: 组织树勾选(勾选即含下级), 保存 = 整体替换该角色的集合, 保存即生效 -->
    <el-dialog v-model="orgSetVisible" :title="orgSetTitle" width="600px">
      <OrgSetPicker v-if="orgSetVisible" v-model="orgSetDraft" />
      <template #footer>
        <el-button @click="orgSetVisible = false">{{ canEditOrgSet ? '取消' : '关闭' }}</el-button>
        <el-button v-if="canEditOrgSet" type="primary" :loading="orgSetSaving" @click="saveOrgSet">保存并生效</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { usePermissionData } from '@/composables/usePermissionData'
import { useUserStore } from '@/store/user'
import OrgSetPicker from '@/components/OrgSetPicker.vue'
import {
  getRolePermScopes, updateRolePermScopes,
  getAssigneePermScopes, updateAssigneePermScopes,
  getPositionList, getUserList, updateRole, getRoleOrgs, updateRoleOrgs,
} from '@/api/system'
import { PICKER_PAGE_SIZE } from '@/utils/pagination'
import { ROLE_CODES } from '@/utils/role-codes'
import request from '@/utils/request'
import './perm-common.css'

const {
  allRoles, permModules, menuTree, metaByCode, hasPerm, togglePerm, loadPermData, permLoadError,
} = usePermissionData()

const current = ref('')
const modules = computed(() => permModules.value)
const curModule = computed(() => modules.value.find(m => m.name === current.value))

// 【PERM-SCOPE-DELTA-20261202 Q3】档位清单不再写死在 PC: 来自后端 DataScopeType 枚举(/auth/info 下发),
// 当前 11 档——全公司(本集团)/本大区/本大区及以下/本办事处/本办事处及以下/本部门/本部门及以下/
// 本人及直接下级/本人及下级/仅本人/自定义组织; 新增档位只改后端枚举, 三端自动对齐。
const userStore = useUserStore()
/** 档位下拉清单。岗位没有独立的组织集合, 所以按岗位配置时「自定义组织」不给选(禁用而非删掉: 存量已选的行还要能回显档位名) */
const scopeOptions = computed(() =>
  (userStore.scopeTiers || []).map(t => ({
    value: t.value, label: t.label,
    disabled: assigneeMode.value === 'POSITION' && t.orgSelectable === true,
  })))
const scopeLabelOf = (v) => (userStore.scopeTiers || []).find(o => o.value === v)?.label || v
/** 该档位是否要勾选组织(自定义组织)——取后端档位元数据, 前端不认档位码 */
const isOrgSelectableTier = (code) => userStore.scopeTierOf(code)?.orgSelectable === true
/** 档位是否允许选"按客户归属组织"(以人为锚的档位固定按负责人; 未下发的档位按允许处理) */
const anchorOptional = (code) => {
  const tier = (userStore.scopeTiers || []).find(o => o.value === code)
  return tier ? tier.anchorOptional !== false : true
}

// ---- 主体三级: ROLE(默认, 角色chips) / POSITION / USER ----
const assigneeMode = ref('ROLE')
const selectedKey = ref('')
const assigneeOptions = ref([])
const positions = ref([])
const currentRoleId = ref(null)

// scopeMap['{TYPE}:{key}'][permission] = { scope, anchor }
const scopeMap = ref({})

const isRoleMode = computed(() => assigneeMode.value === 'ROLE')
const currentRole = computed(() => allRoles.value.find(r => r.id === currentRoleId.value))
const currentAssignee = computed(() => {
  if (isRoleMode.value) return currentRole.value || null
  return selectedKey.value ? { key: selectedKey.value } : null
})
const currentAssigneeLabel = computed(() => {
  if (isRoleMode.value) return currentRole.value?.roleName || ''
  const opt = assigneeOptions.value.find(o => o.key === selectedKey.value)
  return opt?.label || selectedKey.value
})
const assigneeScopeKey = computed(() => {
  if (isRoleMode.value) return currentRole.value ? `ROLE:${currentRole.value.roleCode}` : ''
  return selectedKey.value ? `${assigneeMode.value}:${selectedKey.value}` : ''
})

// 【2026-10-17 矩阵诚实化】权限码 → 后端运行时真实消费的 (module, action) 显式映射。
// 只对下列明确消费的权限项显示范围/锚点控件；其余权限码隐藏控件并标注实际控制面。
const PERMISSION_SCOPE_TARGETS = Object.freeze({
  'customer:view': { module: 'customer', action: 'view' },
  'customer:edit': { module: 'customer', action: 'edit' },
  'customer:delete': { module: 'customer', action: 'delete' },
  // 【2026-11-03 拆码】开票回款编辑带独立数据范围(行政管大区财务不碰客户资料的正解)
  'customer:finance:edit': { module: 'customer', action: 'finance_edit' },
  // 【PERM-CODE-TIER-DELTA-20261215】两个日期码、客户导入各有自己的档位(原: 跟随客户·编辑 / 只看码不看范围)。
  // 与后端 PermCenterService.SCOPE_TARGETS 的对应行 parity 同步, check-perm-scope-targets-parity.sh 双侧对账
  'customer:date:edit': { module: 'customer', action: 'date_edit' },
  'customer:invoice-date:edit': { module: 'customer', action: 'invoice_date_edit' },
  'customer:import': { module: 'customer', action: 'import' },
  'reminder:view': { module: 'reminder', action: 'view' },
  'approval:view': { module: 'approval', action: 'view' },
  'task:view': { module: 'task', action: 'view' },
  'sea:view': { module: 'sea', action: 'view' },
  'system:log:view': { module: 'system', action: 'view' },
  // 【PERM-CODE-TIER-DELTA-20261215】用户新增 / 编辑 / 删除共用「用户管理」档位(不再要求组织管理员身份)
  'system:user:add': { module: 'system', action: 'user_manage' },
  'system:user:edit': { module: 'system', action: 'user_manage' },
  'system:user:delete': { module: 'system', action: 'user_manage' },
  // 【2026-11-03 范围对账修复】摘 incentive:view/file:view(后端零消费的死配置:
  // 激励可见性=分享制+授权面板, 文件=文件夹权限);
  // 补 score(后端真实消费却没露出入口的漏配)。
  // 【WP1.5 2026-11-13 锁定决策#7】摘 statistics:view——(statistics,view) 数据范围档退役,
  // statistics:view 只做入口码, 统计项按来源动作(customer:view 等)过滤, 配置面不再露出该档
  'score:view': { module: 'score', action: 'view' },
  // 【2026-11-05 用户拍板 B"四项激励独立数据范围"】统计读 (incentive, stats_view) 独立档位, 与统计分析档位解耦;
  // 存量由 V2026.11.05.7 回填拷贝, 后端 IncentiveService.statsVisibleUserIds 同步改读
  'incentive:stats:view': { module: 'incentive', action: 'stats_view' },
  // 【PERM-CODE-TIER-DELTA-20261215】激励排行查看改读独立档 rank_view: 两个码各有一行下拉、各选各的档位
  // (存量由 V2026.12.15.1 从 stats_view 逐行拷贝回填)
  'incentive:rank:view': { module: 'incentive', action: 'rank_view' },
  // 【法布施一期 2026-11-15】团队统计独立档(与后端 PermCenterService.SCOPE_TARGETS 的
  // {fabushi, stats_view} 行 parity 同步, check-perm-scope-targets-parity.sh 双侧对账)
  'fabushi:stats:view': { module: 'fabushi', action: 'stats_view' },
})
const scopeTargetOf = (permission) =>
  (metaByCode.value[permission] && metaByCode.value[permission].scopeAxis) || PERMISSION_SCOPE_TARGETS[permission] || null

// 【一期 2026-11-17】依赖禁用提示: 灰掉的行告诉管理员"先勾哪个父功能"
const dependsLabel = (item) => {
  if (!item?.dependsOn) return ''
  const meta = metaByCode.value[item.dependsOn]
  return (meta && meta.name) || item.dependsOn
}
// 【一期 2026-11-17】控制面在专项面板的码 → 直达入口(pane key 与权限中心左侧导航一致)
const emit = defineEmits(['goto-panel'])
const PANEL_LINKS = [
  { prefix: 'incentive', pane: 'incentive', label: '去激励授权面板' },
  { prefix: 'file', pane: 'file', label: '去文件夹权限' },
  // 【PERM-SCOPE-DELTA-20261202 Q4】公海按池名单配可见范围, 不按组织档位
  { prefix: 'sea', pane: 'sea', label: '去公海池面板' },
]
const panelLinkOf = (item) => {
  const perm = item.permission || ''
  return PANEL_LINKS.find((l) => perm.startsWith(l.prefix + ':')) || null
}

// 未接入范围矩阵的模块: 标注真实控制面, 避免管理员误以为配置生效
const SCOPE_OWNER_HINTS = {
  // 【2026-11-03 明确化】开关码的灰字直接写跟随谁, 免得"模块自身规则"让人再问一遍
  // 【PERM-CODE-TIER-DELTA-20261215 方案甲】finance:manage(全集团代录、不看范围)已废弃: 录财务走「开票回款编辑」+ 档位
  finance: '跟随客户范围(查看类=客户·查看, 录入=开票回款编辑)',
  contact: '跟随客户范围(查看=客户·查看, 管理=客户·编辑)',
  incentive: '激励授权面板(分享制+授权表, 不走组织范围)',
  file: '文件夹权限',
  task: '按经办人',
  dashboard: '跟随各模块',
  indicator: '统计分析口径',
  // 【WP1.5 2026-11-13】statistics:view 只做入口码: 数据按来源动作过滤(客户域=客户·查看)
  statistics: '入口码(数据按来源动作, 如客户·查看)',
  score: '学分规则',
  // 【PERM-SCOPE-DELTA-20261202 Q4】公海的范围在公海池面板按池名单配置
  sea: '按公海池名单配置可见范围(不按组织档位)',
}
// 【PERM-SCOPE-DELTA-20261202 Q4】只对"走 11 档"的档位槽显示范围下拉; 公海(池名单)等模型显示说明+直达入口。
// 模型清单来自后端(/auth/info.scopeModels, 槽层 module:action 优先), 不在 PC 写死——
// 同一模块里不同码可走不同模型(如 incentive:stats:view 是独立档位, 激励记录本身是专项授权)。
const isScopeDriven = (item) => {
  const target = scopeTargetOf(item.permission)
  return target !== null && userStore.scopeModelOf(target.module, target.action) === 'tier'
}
// 按码覆盖提示优先(同前缀下不同码可属不同控制面, 如 incentive:stats:view≠incentive:view 的分享制)
const PERMISSION_HINT_OVERRIDES = {
  'incentive:stats:view': '四项激励独立数据范围(与统计分析档位解耦, 可分别勾选)',
  'incentive:rank:view': '四项激励·排行独立数据范围(与统计各选各的档位)',
}
// 【TEST-GAP-PC-DEFECTS-DELTA-20261216 · CHK-20261216-04】带档位下拉的行, 名字后面给一个「?」气泡放说明。
// 此前三句说明页面上看不到: 用户管理那句只写在旧矩阵页(已没人用)的一张卡片里;
// 激励统计 / 排行两句、字段级权限那句, scopeOwnerOf 只给「没有下拉」的行画——而这几行现在都有下拉。
const USER_MANAGE_NOTE = '用户新增 / 编辑 / 删除共用这一个档位：选哪一档，这个角色就能管到哪一片人'
  + '（按人的档位看汇报关系，按组织的档位看这个人所在部门）。组织架构里的「管理」只管组织架构，不决定这个。'
const PERMISSION_ROW_NOTES = {
  'system:user:add': USER_MANAGE_NOTE,
  'system:user:edit': USER_MANAGE_NOTE,
  'system:user:delete': USER_MANAGE_NOTE,
  ...PERMISSION_HINT_OVERRIDES,
}
/** 这一行「?」气泡里的说明; 没有特别要说的返回空串(不画「?」) */
const rowNote = (item) => {
  if (item?.isField) return '字段级权限(按这一行自己的档位)'
  return PERMISSION_ROW_NOTES[item?.permission || ''] || ''
}
const scopeOwnerOf = (item) => {
  if (item?.adminOnly) return '仅管理员可用'
  if (item?.requiresOrgAdmin) return '需组织管理员身份'
  if (item?.isField) return '字段级权限(按这一行自己的档位)'
  const perm = item.permission || ''
  if (PERMISSION_HINT_OVERRIDES[perm]) return PERMISSION_HINT_OVERRIDES[perm]
  return SCOPE_OWNER_HINTS[perm.split(':')[0]] || '由模块自身规则控制'
}

// 附属/字段码依赖: 父功能码未勾选时子码不可勾(防“勾了不生效”的死配置)
const codeIdMap = computed(() => {
  const m = {}
  const walk = (ns) => {
    for (const n of (ns || [])) {
      if (n.permission) m[n.permission] = n.id
      walk(n.children)
    }
  }
  walk(menuTree.value)
  return m
})
const adminOnlyBlocked = (item) => {
  if (!item?.adminOnly || !currentRole.value) return false
  // 仅管理员可用的码不允许授给非 admin 角色(授了也是运行期 403, 属于死配置)
  return currentRole.value.roleCode !== ROLE_CODES.ADMIN
}
const dependencyMissing = (item) => {
  if (!item?.dependsOn || !currentRole.value) return false
  const parentId = codeIdMap.value[item.dependsOn]
  if (parentId == null) return false
  return !(rolePermMap.value[currentRole.value.id] || new Set()).has(parentId)
}

// 后端配置以 (module, action) 为键; system:log:view 读写的都是 (system, view)
const scopeKeyOf = (permission) => {
  const target = scopeTargetOf(permission)
  return target ? `${target.module}:${target.action}` : permission
}
/** 兜底档位码: 后端下发(新建角色/未配置时后端采用的档); 未下发时取清单最末位(最窄档), PC 不写档位码 */
const defaultTier = computed(() => {
  if (userStore.scopeDefault) return userStore.scopeDefault
  const tiers = userStore.scopeTiers || []
  return tiers.length ? tiers[tiers.length - 1].value : ''
})

// ---- 角色默认范围(role_perm_scope 的"模块通配+动作通配"行): 未单独配置的权限码都按它 ----
const DEFAULT_ANCHOR = 'OWNER'
const DEFAULT_ENTRY_KEY = '*:*'
const defaultEntry = computed(() => scopeMap.value[assigneeScopeKey.value]?.[DEFAULT_ENTRY_KEY])
/** 角色的旧默认(sys_role.data_scope, 只读兼容); 没有时用后端兜底档位 */
const roleDefaultTier = computed(() => currentRole.value?.dataScope || defaultTier.value)
const defaultScopeOf = () => defaultEntry.value?.scope || roleDefaultTier.value
const defaultAnchorOf = () => {
  if (!anchorOptional(defaultScopeOf())) return DEFAULT_ANCHOR
  return defaultEntry.value?.anchor || DEFAULT_ANCHOR
}

// 某权限码自己的一行(没单独配置时为 undefined → 跟随默认范围行)
const ownEntryOf = (item) => scopeMap.value[assigneeScopeKey.value]?.[scopeKeyOf(item.permission)]
/** 这一行是否"随默认": 自己没配、而默认范围行设了明确的一档——界面标出来, 免得把继承来的当成这一行单独配的 */
const inheritsDefault = (item) => !ownEntryOf(item) && !!defaultEntry.value
// 行上显示的档位/锚点 = 自己的一行, 没有则跟随默认范围行(与后端解析同口径: 精确行优先 → 默认范围行 → 角色旧默认/兜底档)
// 【UI 端到端实测补】此前没单独配置的行恒显示兜底档位"仅本人", 而实际生效的是默认范围行的档位——配的和看的不一样
const scopeOf = (item) => ownEntryOf(item)?.scope || defaultScopeOf()
// 【PERM-SCOPE-DELTA-20261202】默认锚点=按负责人(Owner 拍板: "对谁的数据"默认按人; 按客户归属组织为可选项)。
// 以人为锚的档位(仅本人/直接下级/下级链)锚点恒 OWNER, 后端同样强制, 界面不再提供选择。
const anchorOf = (item) => {
  if (!anchorOptional(scopeOf(item))) return DEFAULT_ANCHOR
  return ownEntryOf(item)?.anchor || defaultAnchorOf()
}

const canEditScope = computed(() => userStore.hasPermission('system:scope:grant'))

// ---- 功能勾选(ROLE) ----
const isEnabled = (item) => (isRoleMode.value && currentRole.value ? hasPerm(currentRole.value, item) : false)
const enabledCountOf = (m) => m.items.filter(i => isEnabled(i)).length
const enabledTotalOf = (r) => modules.value.reduce((sum, m) => sum + m.items.filter(i => hasPerm(r, i)).length, 0)
const curEnabledCount = computed(() => (curModule.value ? enabledCountOf(curModule.value) : 0))

const onToggle = async (item) => {
  if (!isRoleMode.value || !currentRole.value) return
  // 【一期 2026-11-17】保存成功统一反馈"已保存并生效"(失败时 togglePerm 内部已 toast+回滚)
  const ok = await togglePerm(currentRole.value, item)
  if (ok) ElMessage.success(`已保存并生效：${item.label}（用户刷新页面后按钮同步）`)
}

// 模块级批量勾选: 单次 PUT 提交整个角色的 menuIds(旧逐项 toggle 会发 N 个请求)
const toggleModuleAll = async (enable) => {
  if (!isRoleMode.value || !currentRole.value || !curModule.value) return
  const set = new Set(usePermissionDataRoleIds(currentRole.value) || [])
  for (const item of curModule.value.items) {
    if (enable) set.add(item.id)
    else set.delete(item.id)
  }
  try {
    await updateRole(currentRole.value.id, { menuIds: [...set] })
    const inner = rolePermMapOf(currentRole.value)
    inner.clear()
    for (const id of set) inner.add(id)
    ElMessage.success(`${currentRole.value.roleName} · ${curModule.value.name} 已${enable ? '全勾' : '全不勾'}`)
  } catch (e) {
    ElMessage.error('批量保存失败，请重试')
  }
}
// rolePermMap 属共享单例, 这里取引用供批量回写(与 togglePerm 同一数据面)
const { rolePermMap } = usePermissionData()
const usePermissionDataRoleIds = (role) => [...(rolePermMap.value[role.id] || [])]
const rolePermMapOf = (role) => {
  if (!rolePermMap.value[role.id]) rolePermMap.value[role.id] = new Set()
  return rolePermMap.value[role.id]
}

// ---- 范围/锚点读写(ROLE/POSITION/USER 同链) ----
const loadScopesFor = async (assigneeType, assigneeKey) => {
  try {
    const res = assigneeType === 'ROLE'
      ? await getRolePermScopes(assigneeKey)
      : await getAssigneePermScopes(assigneeType, assigneeKey)
    const map = {}
    for (const cfg of (res.data || [])) {
      map[`${cfg.module}:${cfg.action}`] = { scope: cfg.scope_level, anchor: cfg.anchor || 'OWNER' }
    }
    scopeMap.value[`${assigneeType}:${assigneeKey}`] = map
  } catch { /* 读失败保持空(按默认语义展示) */ }
}

const resolveScopeContext = (item, anchor, targetOverride = null) => {
  if (!canEditScope.value) { ElMessage.warning('无权限修改权限范围（需 system:scope:grant）'); return null }
  const target = targetOverride || scopeTargetOf(item.permission)
  if (!target) { ElMessage.warning('该权限项未接入数据范围配置'); return null }
  const key = assigneeScopeKey.value
  if (!key) { ElMessage.warning('请先选择要配置的角色 / 岗位 / 用户'); return null }
  const entryKey = target.module === '*' && target.action === '*' ? DEFAULT_ENTRY_KEY : scopeKeyOf(item.permission)
  const scopeForAnchor = scopeMap.value[key]?.[entryKey]?.scope
  // 以人为锚的档位锚点恒 OWNER(后端同样强制); 其他档未手选按默认(按负责人)
  const finalAnchor = anchor || scopeMap.value[key]?.[entryKey]?.anchor || DEFAULT_ANCHOR
  const [type, assigneeKey] = key.split(':')
  const prev = scopeMap.value[key]?.[entryKey] || {
    scope: entryKey === DEFAULT_ENTRY_KEY ? roleDefaultTier.value : defaultTier.value,
    anchor: DEFAULT_ANCHOR,
  }
  return { target, key, entryKey, finalAnchor: anchorOptional(scopeForAnchor) ? finalAnchor : DEFAULT_ANCHOR, type, assigneeKey, prev }
}

const confirmHighRisk = async (item, scopeLevel) => {
  // 危险组合二次确认: 删除/财务类 × 全部数据
  try {
    await ElMessageBox.confirm(
      `正在授予「${currentAssigneeLabel.value} · ${item.label} = ${scopeLabelOf(scopeLevel)}」——全公司范围的高危组合，确认继续？`,
      '高危授权确认', { type: 'warning', confirmButtonText: '确认授予', cancelButtonText: '取消' }
    )
    return true
  } catch { return false }
}

/** 档位在清单里的位置(清单由宽到窄); 未登记返回 -1 */
const tierIndexOf = (code) => (userStore.scopeTiers || []).findIndex(t => t.value === code)
/** 是否"由宽档收窄到更窄的档": 两档都在清单里、从靠前的宽档改到靠后的窄档; 自定义组织(宽度取决于勾选)不参与判断 */
const isNarrowing = (prevScope, nextScope) => {
  const prevTier = userStore.scopeTierOf(prevScope)
  const nextTier = userStore.scopeTierOf(nextScope)
  if (!prevTier || !nextTier || prevTier.orgSelectable || nextTier.orgSelectable) return false
  return tierIndexOf(nextScope) > tierIndexOf(prevScope)
}

const confirmImpact = async (type, assigneeKey, scopeLevel, prev, item) => {
  // 【WP6 影响分析 2026-11-13】保存前计算受影响用户(规格 WP6); 由宽档收窄且人数超阈值须确认
  try {
    const res = await request.get(`/system/perm-scopes/impact/${type}/${assigneeKey}`)
    const { affectedUsers, confirmThreshold } = res.data || {}
    if (!(isNarrowing(prev.scope, scopeLevel) && affectedUsers >= (confirmThreshold || 20))) return true
    try {
      await ElMessageBox.confirm(
        `本次范围调整影响 ${affectedUsers} 人（${currentAssigneeLabel.value} · ${item.label}）——超 ${confirmThreshold} 人确认线，确定继续？`,
        '影响分析确认', { type: 'warning', confirmButtonText: '确认调整', cancelButtonText: '取消' }
      )
      return true
    } catch { return false }
  } catch { return true } // 影响分析端点不可用不阻断保存(既有高危确认仍在)
}

const saveScope = async (item, scopeLevel, anchor) => {
  const target = scopeTargetOf(item.permission)
  const ctx = resolveScopeContext({ permission: item.permission, label: item.label }, anchor, target)
  if (!ctx) return
  await persistScope({ ...ctx, item }, scopeLevel)
}

/** 角色默认范围(未单独配置的权限码都按它): 写 role_perm_scope 的"模块通配+动作通配"行(后端 2026-12-01 起放行 ROLE 级通配) */
const saveDefaultScope = async (scopeLevel, anchor) => {
  if (!isRoleMode.value || !currentRole.value) return
  const target = { module: '*', action: '*' }
  const ctx = resolveScopeContext({ permission: '', label: '默认范围' }, anchor, target)
  if (!ctx) return
  await persistScope({ ...ctx, item: { label: '默认范围' }, entryKey: DEFAULT_ENTRY_KEY }, scopeLevel)
}

const persistScope = async ({ target, key, entryKey, finalAnchor, type, assigneeKey, prev, item }, scopeLevel) => {
  // 【PERM-SCOPE-DELTA-20261206 R3】选「自定义组织」: 先过组织集合守卫(岗位不给选 / 角色集合为空要先去勾组织)
  if (isOrgSelectableTier(scopeLevel) && !(await confirmOrgSelectableTier())) return
  // 最宽档(清单首位=全公司) × 删除/财务类: 高危组合二次确认
  if (scopeLevel === userStore.scopeTiers?.[0]?.value && /delete|finance/.test(target.action)) {
    if (!(await confirmHighRisk(item, scopeLevel))) return
  }
  if (!(await confirmImpact(type, assigneeKey, scopeLevel, prev, item))) return
  // 以人为锚的档位无论请求带什么锚点都按负责人(与后端 saveScopeConfig 同口径)
  const effectiveAnchor = anchorOptional(scopeLevel) ? finalAnchor : DEFAULT_ANCHOR
  scopeMap.value[key] = { ...(scopeMap.value[key] || {}), [entryKey]: { scope: scopeLevel, anchor: effectiveAnchor } }
  try {
    const cfg = [{ module: target.module, action: target.action, scopeLevel, anchor: effectiveAnchor }]
    if (type === 'ROLE') await updateRolePermScopes(assigneeKey, cfg)
    else await updateAssigneePermScopes(type, assigneeKey, cfg)
    ElMessage.success(`${item.label} → ${scopeTextOf(scopeLevel)}（${effectiveAnchor === 'ORG' ? '按客户归属组织' : '按负责人'}）`)
  } catch (e) {
    scopeMap.value[key] = { ...(scopeMap.value[key] || {}), [entryKey]: prev }
    ElMessage.error(e?.response?.data?.message || '范围保存失败')
  }
}

const resetCurrent = async () => {
  if (!canEditScope.value) { ElMessage.warning('无权限修改权限范围'); return }
  if (isRoleMode.value && currentRole.value) {
    try {
      await updateRolePermScopes(currentRole.value.roleCode, [])
      scopeMap.value[`ROLE:${currentRole.value.roleCode}`] = {}
      ElMessage.success(`${currentRole.value.roleName} 的数据范围已恢复默认`)
    } catch (e) { ElMessage.error('恢复默认失败') }
  } else if (selectedKey.value) {
    try {
      await updateAssigneePermScopes(assigneeMode.value, selectedKey.value, [])
      scopeMap.value[`${assigneeMode.value}:${selectedKey.value}`] = {}
      ElMessage.success('数据范围已恢复默认')
    } catch (e) { ElMessage.error('恢复默认失败') }
  }
}

// ---- 自定义组织集合(角色)【PERM-SCOPE-DELTA-20261206 R3】----
// 组织集合 = 这个角色在任一权限码选「自定义组织」时用的组织(勾选即含下级)。与角色的兜底档位无关, 任何角色都可以有。
// 可写入口在这里(角色管理弹窗只读回显); 读走 GET /system/roles/{id}/orgs, 写走 PUT(整体替换, 后端自带缓存失效与版本递增)。
const orgSet = ref([])
const orgSetLoaded = ref(false)
const orgSetVisible = ref(false)
const orgSetDraft = ref([])
const orgSetSaving = ref(false)
// 【2026-12-29 P2】orgSet 请求序号 + 弹窗目标角色：快切角色时丢弃旧响应，保存只写打开弹窗时的那个角色
let orgSetSeq = 0
const orgSetTargetId = ref(null)
/** 维护集合走 PUT /system/roles/{id}/orgs, 需要 system:role:edit; 没有就只能查看 */
const canEditOrgSet = computed(() => userStore.hasPermission('system:role:edit'))
const orgSetTitle = computed(() => `${currentRole.value?.roleName || ''} · 自定义组织集合`)
const orgSetEmptyForRole = computed(() => isRoleMode.value && orgSetLoaded.value && !orgSet.value.length)
/** 当前主体有没有权限码(含默认范围行)选了「自定义组织」——用于"选了档却没勾组织"的提醒 */
const usesOrgSelectableTier = computed(() => {
  const map = scopeMap.value[assigneeScopeKey.value] || {}
  return Object.values(map).some(e => isOrgSelectableTier(e?.scope))
})
const loadOrgSet = async (role) => {
  const seq = ++orgSetSeq
  orgSet.value = []
  orgSetLoaded.value = false
  if (!role) return
  try {
    const res = await getRoleOrgs(role.id)
    // 【2026-12-29 P2】过期响应（已切到别的角色）丢弃，防把 A 的组织集合显示/写进 B
    if (seq !== orgSetSeq) return
    orgSet.value = (res.data || []).map(Number)
    orgSetLoaded.value = true
  } catch { /* 读失败按"未加载"展示, 不拿上一个角色的集合充数 */ }
}
const openOrgSet = () => {
  if (!currentRole.value) return
  orgSetDraft.value = [...orgSet.value]
  orgSetTargetId.value = currentRole.value.id
  orgSetVisible.value = true
}
const saveOrgSet = async () => {
  const targetId = orgSetTargetId.value != null ? orgSetTargetId.value : currentRole.value?.id
  if (targetId == null || !canEditOrgSet.value) return
  orgSetSaving.value = true
  try {
    await updateRoleOrgs(targetId, [...orgSetDraft.value])
    // 只有弹窗打开时的角色仍是当前角色才更新页面上的集合（快切角色后不串写）
    if (currentRole.value && currentRole.value.id === targetId) {
      orgSet.value = [...orgSetDraft.value]
      orgSetLoaded.value = true
    }
    orgSetVisible.value = false
    ElMessage.success(`${currentRole.value?.roleName || ''} 的自定义组织集合已保存并生效（${orgSetDraft.value.length} 个组织）`)
  } catch (e) {
    ElMessage.error(e?.response?.data?.message || '自定义组织集合保存失败')
  } finally {
    orgSetSaving.value = false
  }
}
/** 行上「自定义组织」档的集合状态标签 [type, 文案]; 档位不是自定义组织返回 null */
const orgSetTagOf = (code) => {
  if (!isOrgSelectableTier(code)) return null
  if (isRoleMode.value) {
    if (!orgSetLoaded.value) return ['info', '组织集合待加载']
    return orgSet.value.length ? ['success', `${orgSet.value.length} 个组织`] : ['warning', '未勾组织，按仅本人']
  }
  if (assigneeMode.value === 'POSITION') return ['warning', '岗位没有组织集合']
  return ['info', '用本人在用户管理里勾的组织']
}
/** 保存「自定义组织」档前的守卫。
 *  岗位没有独立组织集合 → 不给选；按人 → 集合在用户管理里勾；
 *  角色集合为空 → 后端不接受这一档(没有组织绑定的自定义范围是"存得下、不生效"的死配置, RolePermScopeService 保存即拒),
 *  所以这里不提供"照样保存": 确认框只负责把人引到维护弹窗, 两个按钮都不保存。
 *  「选了这一档但集合后来被清空」的状态仍然存在, 由集合条上的提醒说明它按仅本人生效。 */
const confirmOrgSelectableTier = async () => {
  if (assigneeMode.value === 'POSITION') {
    ElMessage.warning('岗位没有独立的组织集合：「自定义组织」请按角色配置，或到用户管理给个人勾组织')
    return false
  }
  if (assigneeMode.value === 'USER') {
    ElMessage.info('按人的「自定义组织」按这个人在「用户管理 → 编辑用户」里勾选的组织生效')
    return true
  }
  if (!orgSetEmptyForRole.value) return true
  try {
    await ElMessageBox.confirm(
      `「${currentAssigneeLabel.value}」还没有勾选自定义组织，需要先勾组织才能保存这一档。`,
      '还没勾组织', { type: 'warning', confirmButtonText: '去勾组织', cancelButtonText: '取消' }
    )
    openOrgSet()
  } catch { /* 取消: 不保存, 这一行留在原档位 */ }
  return false
}
/** 档位文案(摘要/保存提示用): 「自定义组织」在集合为空时带一句"未勾组织", 免得读起来像已经生效 */
const scopeTextOf = (code) => {
  const label = scopeLabelOf(code)
  return isOrgSelectableTier(code) && orgSetEmptyForRole.value ? `${label}（未勾组织，按仅本人）` : label
}

// ---- 人话摘要 ----
const summaryLines = computed(() => {
  if (!curModule.value) return []
  const lines = []
  for (const item of curModule.value.items) {
    if (!isEnabled(item)) continue
    if (isScopeDriven(item)) {
      lines.push(`${item.label} = ${scopeTextOf(scopeOf(item))}·${anchorOf(item) === 'ORG' ? '按客户归属组织' : '按负责人'}`)
    } else {
      lines.push(`${item.label} = 开`)
    }
  }
  return lines
})

// ---- 装载 ----
/** 角色的范围配置 + 自定义组织集合一起装载(切角色、刷新都走这里, 不会只刷新一半) */
const loadRoleContext = async (role) => {
  await loadScopesFor('ROLE', role.roleCode)
  await loadOrgSet(role)
}

const switchRole = async (role) => {
  currentRoleId.value = role.id
  await loadRoleContext(role)
  if (!curModule.value && modules.value.length) current.value = modules.value[0].name
}

const loadScopesForSelected = async () => {
  if (!selectedKey.value) return
  await loadScopesFor(assigneeMode.value, selectedKey.value)
}

async function ensureRoleMode() {
  if (!allRoles.value.length) await loadPermData()
  if (allRoles.value.length && !currentRoleId.value) await switchRole(allRoles.value[0])
  else if (currentRoleId.value) {
    await loadScopesFor('ROLE', currentRole.value?.roleCode)
    await loadOrgSet(currentRole.value)
  }
}

async function ensureAssigneeMode() {
  try {
    if (assigneeMode.value === 'POSITION') {
      if (!positions.value.length) positions.value = (await getPositionList()).data || []
      assigneeOptions.value = positions.value.map(p => ({ key: String(p.id), label: `${p.name}（岗位）` }))
    } else {
      await searchUserOptions('')
    }
  } catch { assigneeOptions.value = [] }
}

const onModeChange = async () => {
  selectedKey.value = ''
  if (assigneeMode.value === 'ROLE') {
    await ensureRoleMode()
  } else {
    await ensureAssigneeMode()
  }
}

// 【M1 2026-10-04】按用户: keyword 远程检索(后端只认 current/size/keyword), 已选中项钉首防回显退化
let usersPrev = []
const searchUserOptions = async (query) => {
  try {
    // 【FILTER-OPTIONS-DELTA-20261207】首屏一次取全（此前 50 条，人一多不搜索就找不到）；关键字远程检索保留
    const res = await getUserList({ current: 1, size: PICKER_PAGE_SIZE, keyword: query || undefined })
    const records = res.data?.records || []
    const opts = records.map(u => ({ key: String(u.id), label: `${u.realName || u.username}（用户）` }))
    if (selectedKey.value && !opts.some(o => o.key === selectedKey.value)) {
      const sel = usersPrev.find(o => o.key === selectedKey.value)
      if (sel) opts.unshift(sel)
    }
    usersPrev = opts
    assigneeOptions.value = opts
  } catch { /* 检索失败保留现有选项 */ }
}

const loadAll = async () => {
  await loadPermData()
  if (allRoles.value.length) {
    if (!currentRoleId.value || !allRoles.value.some(r => r.id === currentRoleId.value)) {
      await switchRole(allRoles.value[0])
    } else {
      await loadRoleContext(currentRole.value)
    }
  }
  if (selectedKey.value) await loadScopesForSelected()
  if (!current.value && modules.value.length) current.value = modules.value[0].name
}

onMounted(loadAll)
</script>

<style scoped>
.psm { height: 100%; display: flex; flex-direction: column; gap: 12px; }
.psm-bar { display: flex; align-items: center; gap: 10px; }
.psm-readonly { color: var(--el-color-warning); font-size: 12px; }

/* ① 给谁: 角色chips */
.psm-who { display: flex; gap: 8px; flex-wrap: wrap; }
.psm-who-chip { display: inline-flex; align-items: center; gap: 8px; padding: 8px 14px; border: 1px solid #dcdfe6;
  border-radius: 10px; background: #fff; cursor: pointer; transition: all .15s; }
.psm-who-chip:hover { border-color: var(--el-color-primary-light-5); }
.psm-who-chip.active { border-color: var(--el-color-primary); background: var(--el-color-primary-light-9);
  box-shadow: 0 0 0 1px var(--el-color-primary) inset; }
.psm-who-name { font-size: 14px; font-weight: 600; color: #303133; }
.psm-who-chip.active .psm-who-name { color: var(--el-color-primary); }
.psm-who-count { font-size: 12px; color: var(--el-color-info); }
.psm-who-empty { font-size: 13px; color: var(--el-color-info); align-self: center; }

/* ② + ③ 主体两栏 */
.psm-main { display: flex; gap: 14px; flex: 1; min-height: 0; align-items: stretch; }
.psm-mods { width: 200px; flex-shrink: 0; border: 1px solid #ebeef5; border-radius: 10px; padding: 8px;
  overflow-y: auto; background: #fafbfc; display: flex; flex-direction: column; gap: 2px; }
.psm-mods-title { font-size: 12px; color: var(--el-color-info); padding: 4px 8px 8px; }
.psm-mod { display: flex; align-items: center; justify-content: space-between; padding: 9px 10px; border: none;
  background: transparent; border-radius: 8px; cursor: pointer; font-size: 13px; color: #606266; text-align: left; }
.psm-mod:hover { background: #f0f2f5; }
.psm-mod.active { background: var(--el-color-primary); color: #fff; }
.psm-mod.active .psm-mod-count { color: rgba(255,255,255,.85); }
.psm-mod-count { font-size: 12px; color: var(--el-color-info); }
.psm-mod-count b { color: var(--el-color-primary); font-weight: 600; }
.psm-mod.active .psm-mod-count b { color: #fff; }

/* ③ 明细 */
.psm-detail { flex: 1; min-width: 0; border: 1px solid #ebeef5; border-radius: 10px; background: #fff;
  display: flex; flex-direction: column; overflow: hidden; }
.psm-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px;
  padding: 12px 16px; border-bottom: 1px solid #f0f2f5; }
.psm-head-title { font-size: 15px; font-weight: 700; color: #1f2d3d; }
.psm-head-sub { font-size: 12px; font-weight: 400; color: var(--el-color-info); }
.psm-head-hint { font-size: 12px; color: var(--el-color-info); margin-top: 4px; }
.psm-head-actions { display: flex; gap: 8px; flex-shrink: 0; }
/* 默认范围行: 与下方权限码行同列对齐, 浅底色区分"这是兜底不是某个码"。
   第一行=名称+两个下拉, 第二行=说明(不与下拉抢宽度; 面板宽度约 690px, 名称列 294 + 下拉 150+138 刚好放下) */
.psm-default-row { display: flex; flex-direction: column; gap: 3px; padding: 9px 26px 8px 20px;
  background: var(--el-color-primary-light-9); border-bottom: 1px solid #f0f2f5; }
.psm-default-main { display: flex; align-items: center; gap: 12px; }
.psm-default-info { width: 294px; flex-shrink: 0; display: flex; flex-direction: column; gap: 2px; min-width: 0; }
.psm-default-name { font-size: 13.5px; font-weight: 600; color: #303133; }
.psm-default-desc { font-size: 12px; color: var(--el-color-info); }
.psm-default-note { display: flex; gap: 12px; padding-left: 294px; font-size: 11px; color: var(--el-color-info); white-space: nowrap; }
.psm-default-inherit { color: var(--el-color-info); }
.psm-default-row .psm-scope, .psm-default-row .psm-anchor, .psm-default-row .psm-anchor-fixed { flex-shrink: 0; }
/* 自定义组织集合行: 与默认范围行同列(名称列 294px 对齐), 浅底色; 有权限码选了「自定义组织」却没勾组织时右侧给出提醒 */
.psm-orgset-row { display: flex; align-items: center; gap: 12px; padding: 8px 26px 8px 20px;
  background: var(--el-fill-color-lighter); border-bottom: 1px solid #f0f2f5; }
.psm-orgset-state { display: flex; align-items: center; gap: 10px; min-width: 0; flex-wrap: wrap; }
.psm-orgset-warn { font-size: 12px; color: var(--el-color-warning); }
.psm-orgset-tag { flex-shrink: 0; }
.psm-rows { flex: 1; overflow-y: auto; padding: 6px 10px; }
.psm-row { display: flex; align-items: center; gap: 12px; padding: 9px 10px; border-radius: 8px; }
.psm-row:hover { background: #f7f8fa; }
.psm-row.off .psm-row-name, .psm-row.off .psm-row-code, .psm-row.off .psm-row-ctrl { opacity: .45; }
.psm-row-check { flex-shrink: 0; }
/* 名称列 262px: 300px 时"档位+锚点+随默认"三个控件会顶出面板右缘; 名称/标签/码放不下时换行, 不再压到下拉上 */
.psm-row-info { width: 262px; flex-shrink: 0; display: flex; flex-wrap: wrap; align-items: center; gap: 2px 8px; min-width: 0; }
.psm-row-name { font-size: 13.5px; font-weight: 600; color: #303133; white-space: nowrap; }
.psm-row-code { font-size: 11.5px; color: #909399; background: #f4f4f5; padding: 1px 6px; border-radius: 4px; white-space: nowrap; }
.psm-row-ctrl { display: flex; align-items: center; gap: 6px; flex-shrink: 0; }
.psm-scope { width: 150px; }
/* 锚点下拉要放得下"按客户归属组织"(7 个字), 100px 会截成"按客户归…" */
.psm-anchor { width: 138px; }
.psm-anchor-fixed { width: 138px; display: inline-flex; align-items: center; font-size: 12px; color: #a8abb2; }
.psm-inherit { font-size: 11px; color: var(--el-color-info); border: 1px dashed var(--el-border-color); border-radius: 4px; padding: 0 4px; line-height: 16px; cursor: help; white-space: nowrap; flex-shrink: 0; }
/* 【TEST-GAP-PC-DEFECTS-DELTA-20261216】行上的「?」: 小圆圈, 鼠标放上去出说明气泡 */
.psm-row-note { display: inline-flex; align-items: center; justify-content: center; width: 15px; height: 15px; flex-shrink: 0; border: 1px solid var(--el-border-color); border-radius: 50%; color: var(--el-color-info); background: #fff; font-size: 11px; font-weight: 600; line-height: 1; cursor: help; }
.psm-row-note:hover { color: var(--el-color-primary); border-color: var(--el-color-primary-light-5); }
/* 气泡挂在 body 下、scoped 样式够不着: 宽度有上限, 长说明折成几行对着「?」(不限宽度时是一条 1074 像素宽的长条, 2026-12-17 真实浏览器里量过) */
:global(.psm-row-note-popper) { max-width: 420px; }
.psm-rec { font-size: 11px; color: var(--el-color-success); border: 1px solid var(--el-color-success-light-5);
  border-radius: 4px; padding: 0 4px; line-height: 16px; white-space: nowrap; }
.psm-na { font-size: 12px; color: #a8abb2; }

/* 人话摘要 */
.psm-summary { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; padding: 10px 16px;
  border-top: 1px solid #f0f2f5; background: #fafbfc; font-size: 12.5px; color: #4e5969; }
.psm-sum-chip { background: #eef2ff; color: #3b5bdb; border-radius: 6px; padding: 2px 8px; font-size: 12px; }
.psm-sum-none { color: var(--el-color-info); }

/* 【2026-11-05】无码空态卡: 说明+可执行建议, 不再裸空 */
.psm-empty { padding: 46px 0 30px; }
.psm-empty-hint { text-align: center; font-size: 12px; color: var(--el-color-info); margin: 0 0 18px; }
</style>
