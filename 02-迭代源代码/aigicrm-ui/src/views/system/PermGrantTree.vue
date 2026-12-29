<template>
  <div class="pgt">
    <div class="pgt-bar">
      <el-radio-group v-model="mode" size="small" @change="onModeChange">
        <el-radio-button value="ROLE">按角色</el-radio-button>
        <el-radio-button value="USER">按用户</el-radio-button>
      </el-radio-group>
      <el-select v-if="mode === 'ROLE'" v-model="roleKey" size="small" placeholder="选择角色" style="width: 220px" @change="onSubjectChange">
        <el-option v-for="r in roles" :key="r.roleCode" :label="r.roleName" :value="r.roleCode" />
      </el-select>
      <el-select v-else v-model="userKey" size="small" filterable remote :remote-method="searchUsers" :loading="userSearching"
                 placeholder="输入姓名 / 账号搜索" style="width: 280px" @change="onSubjectChange" @focus="searchUsers('')">
        <el-option v-for="u in userOptions" :key="u.id" :label="`${u.realName}（${u.username}）`" :value="String(u.id)" />
      </el-select>
      <span v-if="dirtyCount > 0" class="pgt-dirty">未保存 {{ dirtyCount }} 项</span>
      <el-button type="primary" size="small" :loading="saving" :disabled="dirtyCount === 0" @click="save">保存</el-button>
      <span v-if="loadErr" class="pgt-err">{{ loadErr }}</span>
    </div>

    <div v-if="!tree.length" class="pgt-empty">加载中…</div>
    <div v-else-if="currentSubjectKey" class="pgt-body">
      <aside class="pgt-mods">
        <button v-for="m in tree" :key="m.module" class="pgt-mod" :class="{ active: curModule === m.module }" @click="curModule = m.module">
          <span>{{ m.label }}</span>
          <span class="pgt-mod-count">{{ countOn(m) }}/{{ countAll(m) }}</span>
        </button>
      </aside>
      <section class="pgt-detail">
        <div class="pgt-head">
          <b>{{ curModuleObj?.label }}</b> · {{ mode === 'ROLE' ? '角色' : '用户' }}：{{ currentSubjectLabel }}
          <div class="pgt-hint">勾选 = 授予该动作；有范围语义的动作在右侧选数据范围；改完点「保存」一次生效。</div>
        </div>
        <template v-for="menu in curModuleObj?.menus || []" :key="menu.menu">
          <div class="pgt-menu-title">{{ menu.label }}</div>
          <template v-for="grp in groupedItems(menu.items)" :key="grp.cat">
            <div class="pgt-cat">{{ grp.label }}</div>
            <div v-for="item in grp.items" :key="item.code" class="pgt-row">
            <el-checkbox :model-value="isGranted(item.code)" :disabled="isItemDisabled(item)"
                         @change="(v) => toggle(item.code, v)" />
            <span class="pgt-name">{{ item.code === FILE_MANAGE_REP ? FILE_MANAGE_LABEL : item.label }}</span>
            <code class="pgt-code">{{ item.code }}</code>
            <span v-if="item.adminOnly" class="pgt-tag pgt-tag-danger" title="仅系统管理员角色/账号可授予">仅管理员</span>
            <span v-if="item.dependsOn" class="pgt-tag" :title="'授予前需先勾选 ' + item.dependsOn">需先勾 {{ item.dependsOn }}</span>
            <!-- 【2026-12-29 Phase1】范围来源四态：FOLLOW（跟随目标码）/ 专项（POOL/GRANT/FOLDER/SELF/ADMIN/FLOW）/
                 TIER（独立 11 档，可配）/ NONE（全局/配置动作，无数据范围） -->
            <template v-if="item.scopeSource === 'FOLLOW' || item.scopeFollows">
              <span class="pgt-na">跟随 {{ followLabel(item.scopeFollows) }}的数据范围</span>
            </template>
            <template v-else-if="isSpecialSource(item.scopeSource)">
              <span class="pgt-na">{{ specialScopeText(item.scopeSource) }}</span>
              <el-button v-if="specialScopePanel(item.scopeSource)" link type="primary" size="small"
                         @click="emit('goto-panel', specialScopePanel(item.scopeSource).pane)">{{ specialScopePanel(item.scopeSource).label }} →</el-button>
            </template>
            <template v-else-if="item.scopeRequired && isGranted(item.code)">
              <!-- 【2026-12-28】非 11 档模型（如 sea:view → 公海池名单按办事处划分）：不给档位下拉，显示控制面说明 + 直达专项面板 -->
              <template v-if="isNonTier(item)">
                <span class="pgt-na">{{ scopeModelText(item.scopeModel) }}</span>
                <el-button v-if="panelOfModel(item.scopeModel)" link type="primary" size="small"
                           @click="emit('goto-panel', panelOfModel(item.scopeModel).pane)">{{ panelOfModel(item.scopeModel).label }} →</el-button>
              </template>
              <template v-else>
                <el-select size="small" style="width: 170px" :disabled="!canScopeGrant" :model-value="displayScope(item.code)" @change="(v) => setScope(item.code, v)">
                  <el-option v-for="o in scopeOptions" :key="o.value" :label="o.label" :value="o.value" />
                </el-select>
                <el-select v-if="anchorOptional(displayScope(item.code))" size="small" style="width: 140px"
                           :disabled="!canScopeGrant" :model-value="displayAnchor(item.code)" @change="(v) => setAnchor(item.code, v)">
                  <el-option value="OWNER" label="按负责人" />
                  <el-option value="ORG" label="按客户归属组织" />
                </el-select>
                <!-- 自定义组织：组织架构树勾选（勾选即含下级）；旧写法是手输组织 ID -->
                <el-popover v-if="displayScope(item.code) === 'custom'" trigger="click" placement="bottom-start" :width="320">
                  <template #reference>
                    <el-button size="small" type="primary" plain :disabled="!canScopeGrant">{{ customCount(item.code) ? `已选 ${customCount(item.code)} 个组织` : '选择组织' }}</el-button>
                  </template>
                  <OrgSetPicker :model-value="customOrgIds(item.code)" @update:model-value="(ids) => setCustomOrgs(item.code, ids)" />
                </el-popover>
              </template>
              <span v-if="mode === 'USER' && !isPersonal(item.code)" class="pgt-src">随角色</span>
              <el-button v-if="mode === 'USER' && origScopeOverrides.has(item.code) && !item.scopeFollows" link type="primary" size="small"
                         @click="clearScopeOverride(item.code)">清除个人范围覆盖</el-button>
            </template>
            <span v-else class="pgt-na" :title="item.scopeRequired ? '' : '全局/配置动作，不按数据范围收窄'">
              {{ item.scopeRequired ? '—' : '—（无数据范围）' }}
            </span>
            </div>
          </template>
        </template>
      </section>
    </div>
    <el-empty v-else :description="mode === 'ROLE' ? '请选择角色' : '请选择用户'" />
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onBeforeUnmount } from 'vue'
import { ElMessage } from 'element-plus'
import { getRoleList, getPermCenterTree, getPermCenterSubject, savePermCenterGrant } from '@/api/system'
import { getPickerUsers } from '@/api/picker'
import { PICKER_PAGE_SIZE } from '@/utils/pagination'
import OrgSetPicker from '@/components/OrgSetPicker.vue'
import { useUserStore } from '@/store/user'

const emit = defineEmits(['goto-panel'])
const userStore = useUserStore()
// 【2026-12-29】按后端分项鉴权置灰控件：功能勾选需 role:grant|role:edit，范围/锚点需 scope:grant
const canRoleWrite = computed(() => userStore.hasPermission('system:role:grant') || userStore.hasPermission('system:role:edit'))
const canScopeGrant = computed(() => userStore.hasPermission('system:scope:grant'))
const subjectAdmin = ref(false)
// 【2026-12-28】非 11 档模型的控制面说明 / 直达专项面板（与后端 ModuleScopeModels 模型名对应）
const SCOPE_MODEL_TEXT = {
  pool: '按公海池名单（按办事处划分）控制',
  grant: '按激励专项授权控制',
  folder: '按文件夹权限控制'
}
const SCOPE_MODEL_PANEL = {
  pool: { pane: 'sea', label: '去公海池面板' },
  grant: { pane: 'incentive', label: '去激励授权面板' },
  folder: { pane: 'file', label: '去文件夹权限面板' }
}
const isNonTier = (item) => !!item.scopeModel && item.scopeModel !== 'tier'
const scopeModelText = (m) => SCOPE_MODEL_TEXT[m] || '由专项面板控制'
const panelOfModel = (m) => SCOPE_MODEL_PANEL[m] || null
// 【2026-12-29 Phase1】范围来源四态：FOLLOW=跟随目标码；POOL/GRANT/FOLDER=专项面板；SELF/ADMIN/FLOW=固定语义；NONE=全局/配置
const SPECIAL_SOURCE_TEXT = {
  POOL: '按公海池名单（按办事处/人员/角色）控制',
  GRANT: '按激励专项授权控制',
  FOLDER: '按文件夹权限控制',
  SELF: '仅本人（固定：只能操作本人数据）',
  ADMIN: '仅管理员（全局管理动作）',
  FLOW: '按审批流程节点身份（固定）'
}
const SPECIAL_SOURCE_PANEL = {
  POOL: { pane: 'sea', label: '去公海池面板' },
  GRANT: { pane: 'incentive', label: '去激励授权面板' },
  FOLDER: { pane: 'file', label: '去文件夹权限面板' }
}
const isSpecialSource = (s) => !!s && Object.prototype.hasOwnProperty.call(SPECIAL_SOURCE_TEXT, s)
const specialScopeText = (s) => SPECIAL_SOURCE_TEXT[s] || ''
const specialScopePanel = (s) => SPECIAL_SOURCE_PANEL[s] || null
// 跟随目标 label：优先取树内该码的动作名（含码），内部码不在树里时用固定中文名
const INTERNAL_FOLLOW_LABELS = { 'system:base:scope': '基础数据范围' }
function followLabel(code) {
  if (!code) return ''
  const internal = INTERNAL_FOLLOW_LABELS[code]
  if (internal) return `${internal}（${code}）`
  for (const m of tree.value) {
    for (const menu of m.menus || []) {
      for (const it of menu.items || []) {
        if (it.code === code) return `${it.label || code}（${code}）`
      }
    }
  }
  return code
}

// 【2026-12-29 修复】档位下拉不再在组件里写死 11 档文案：以后端 /auth/info 下发的 scopeTiers 单一源为准
// （新增/改名档位只改 DataScopeType 枚举）；元数据尚未加载（如单测/旧接口）时回落内置清单保持可用。
const FALLBACK_SCOPE_OPTIONS = [
  { value: 'all', label: '全公司' },
  { value: 'region', label: '本大区及以下' },
  { value: 'region_only', label: '本大区' },
  { value: 'office', label: '本办事处及以下' },
  { value: 'office_only', label: '本办事处' },
  { value: 'dept', label: '本部门及以下' },
  { value: 'org', label: '本部门' },
  { value: 'team', label: '本人及下级' },
  { value: 'direct', label: '本人及直接下级' },
  { value: 'self', label: '仅本人' },
  { value: 'custom', label: '自定义组织' }
]
const scopeOptions = computed(() => {
  const tiers = userStore.scopeTiers || []
  if (!tiers.length) return FALLBACK_SCOPE_OPTIONS
  return tiers.map((t) => ({ value: t.value, label: t.label }))
})
const tierMetaOf = (v) => (userStore.scopeTiers || []).find((t) => t.value === v) || null
const NEW2LEGACY = {
  ALL: 'all', SELF: 'self', MY_TEAM: 'team', MY_DIRECT_REPORTS: 'direct',
  MY_OFFICE_SUB: 'office', MY_OFFICE: 'office_only', MY_REGION_SUB: 'region',
  MY_REGION: 'region_only', MY_DEPT_SUB: 'dept', MY_DEPT: 'org', CUSTOM: 'custom'
}
const mapScopeOut = (s) => NEW2LEGACY[s] || (s ? String(s).toLowerCase() : 'self')
const parseScopeConfig = (v) => { if (!v) return null; try { const x = typeof v === 'string' ? JSON.parse(v) : v; return Array.isArray(x) ? x : null } catch { return null } }
const anchorOptional = (s) => {
  const t = tierMetaOf(s)
  if (t && typeof t.anchorOptional === 'boolean') return t.anchorOptional
  return !['self', 'team', 'direct'].includes(s)
}
// 【2026-12-29 修复】(file,manage) 共享槽合并行拆出 admin_only 的 file:acl:manage：
// admin_only 码打包进合并行会导致给非 admin 主体勾选整行即 400（且取消后无法勾回）；ACL 单独成行，
// 合并行只保留 4 个业务 manage 码，代表码用 file:upload（归属「文件」菜单，显示位置正确）。
const FILE_MANAGE_CODES = ['file:upload', 'file:edit', 'file:share', 'file:folder:manage']
const FILE_MANAGE_REP = 'file:upload'
const FILE_MANAGE_LABEL = '文件管理操作（上传/编辑/分享/文件夹管理）'
const visibleItems = (items) => (items || []).filter((it) => !(FILE_MANAGE_CODES.includes(it.code) && it.code !== FILE_MANAGE_REP))
// 【2026-12-29】按动作类型分组（查看/创建/更新/删除/分享/…；后端已按此序返回，连续同类合成一组）
const CATEGORY_LABELS = {
  view: '查看', create: '创建', update: '更新', delete: '删除', share: '分享',
  export: '导出', import: '导入', download: '下载', upload: '上传', manage: '管理', other: '其他'
}
const groupedItems = (items) => {
  const out = []
  let cur = null
  for (const it of visibleItems(items)) {
    const cat = it.category || 'other'
    if (!cur || cur.cat !== cat) {
      cur = { cat, label: it.categoryLabel || CATEGORY_LABELS[cat] || '其他', items: [] }
      out.push(cur)
    }
    cur.items.push(it)
  }
  return out
}

const tree = ref([])
const roles = ref([])
const mode = ref('ROLE')
const roleKey = ref('')
const userKey = ref('')
const userOptions = ref([])
const userSearching = ref(false)
const curModule = ref('')
const saving = ref(false)
const loadErr = ref('')
const epoch = ref(null)
const roleCodes = ref(new Set())
const origPersonal = ref(new Set())
// 【2026-12-29】用户级“仅范围覆盖”(grant_kind=SCOPE) 的码集合：清除按钮只清这些码的覆盖，不动个人功能授权
const origScopeOverrides = ref(new Set())
const roleBaseline = ref({})
const draftGranted = ref(new Set())
const draftScopes = ref({})
const origCodes = ref(new Set())
// 【2026-12-29】初值与空集 scopeSig()=JSON.stringify({})='{}' 对齐——否则未加载时 dirtyCount=1，
// 首次 loadSubject 会被「有未保存修改，确定切换？」确认框拦下（取消即整页全是未勾选，看着像没生效/没加载）
const origScopeSig = ref('{}')
const origScopes = ref({})
const loadedMode = ref('ROLE')
const loadedRoleKey = ref('')
const loadedUserKey = ref('')
const draftRemovals = ref(new Set())
const draftConfigs = ref({})

const currentSubjectKey = computed(() => (mode.value === 'ROLE' ? roleKey.value : userKey.value))
const currentSubjectLabel = computed(() => {
  if (mode.value === 'ROLE') return roles.value.find((r) => r.roleCode === roleKey.value)?.roleName || roleKey.value
  return userOptions.value.find((u) => String(u.id) === userKey.value)?.realName || userKey.value
})
const curModuleObj = computed(() => tree.value.find((m) => m.module === curModule.value))

// 【2026-12-29 修复】分母与渲染同口径（visibleItems）：原来用原始 items 数，文件模块显示 x/15 实际只渲染 12 行
const countAll = (m) => (m.menus || []).reduce((s, x) => s + visibleItems(x.items).length, 0)
const countOn = (m) => (m.menus || []).reduce((s, x) => s + visibleItems(x.items).filter((i) => isGranted(i.code)).length, 0)
const isGranted = (code) => (code === FILE_MANAGE_REP
  ? FILE_MANAGE_CODES.every((c) => draftGranted.value.has(c))
  : draftGranted.value.has(code))
const isRoleDerived = (code) => mode.value === 'USER' && roleCodes.value.has(code)
const isPersonal = (code) => origPersonal.value.has(code) || !roleCodes.value.has(code)
// 行禁用：adminOnly 且目标主体不是 admin；USER 模式下角色自带的码只读；调用者无功能写权限
function isItemDisabled(item) {
  if (item?.adminOnly && !subjectAdmin.value) return true
  if (mode.value === 'USER' && isRoleDerived(item?.code)) return true
  return !canRoleWrite.value
}
const defaultScope = (code) => {
  if (mode.value === 'USER' && roleBaseline.value[code]) return roleBaseline.value[code]
  return { scope: 'self', anchor: 'OWNER' }
}
const displayScope = (code) => { const k = code === FILE_MANAGE_REP && !draftScopes.value[code] ? (FILE_MANAGE_CODES.find((c) => draftScopes.value[c]) || code) : code; return (draftScopes.value[k] || defaultScope(k)).scope || 'self' }
const displayAnchor = (code) => { const k = code === FILE_MANAGE_REP && !draftScopes.value[code] ? (FILE_MANAGE_CODES.find((c) => draftScopes.value[c]) || code) : code; return (draftScopes.value[k] || defaultScope(k)).anchor || 'OWNER' }

// 【2026-12-29 P1-6】自定义组织集合的签名（orgId 升序；仅 custom 档位有意义）
const cfgSigOf = (code) => JSON.stringify(customOrgIds(code).slice().sort((a, b) => a - b))
const scopeSig = () => {
  const out = {}
  for (const m of tree.value) {
    for (const menu of m.menus || []) {
      for (const it of menu.items || []) {
        if (!it.scopeFollows && it.scopeRequired && draftGranted.value.has(it.code)) {
          const s = displayScope(it.code)
          out[it.code] = s + '|' + displayAnchor(it.code) + '|' + (s === 'custom' ? cfgSigOf(it.code) : '')
        }
      }
    }
  }
  return JSON.stringify(out)
}
const dirtyCount = computed(() => {
  const added = [...draftGranted.value].filter((c) => !origCodes.value.has(c)).length
  const removed = [...origCodes.value].filter((c) => !draftGranted.value.has(c)).length
  const scopeChanged = scopeSig() !== origScopeSig.value ? 1 : 0
  return added + removed + scopeChanged + draftRemovals.value.size
})

/** 【2026-12-29 P1-7】取消切换时把选择器回滚到「已加载的主体/模式」，避免下拉显示 B、草稿/epoch 还是 A */
function revertSelection() {
  mode.value = loadedMode.value
  roleKey.value = loadedRoleKey.value
  userKey.value = loadedUserKey.value
}

function onModeChange() {
  if (dirtyCount.value > 0 && !window.confirm('有未保存修改，确定切换？')) {
    mode.value = loadedMode.value
    return
  }
  resetDraft()
  if (currentSubjectKey.value) loadSubject()
}

async function onSubjectChange() {
  if (dirtyCount.value > 0 && !window.confirm('有未保存修改，确定切换？')) {
    revertSelection()
    return
  }
  resetDraft()
  await loadSubject()
}

function resetDraft() {
  origCodes.value = new Set()
  origPersonal.value = new Set()
  origScopeOverrides.value = new Set()
  subjectAdmin.value = false
  roleCodes.value = new Set()
  roleBaseline.value = {}
  draftGranted.value = new Set()
  draftScopes.value = {}
  draftRemovals.value = new Set()
  draftConfigs.value = {}
  origScopes.value = {}
  origScopeSig.value = '{}'
  epoch.value = null
  loadErr.value = ''
}

async function loadSubject() {
  if (!currentSubjectKey.value) return
  if (dirtyCount.value > 0 && !window.confirm('有未保存修改，确定切换？')) {
    revertSelection()
    return
  }
  loadErr.value = ''
  const reqMode = mode.value
  const reqKey = currentSubjectKey.value
  try {
    const res = await getPermCenterSubject(reqMode, reqKey)
    // 请求期间选择已变化：丢弃过期响应
    if (mode.value !== reqMode || currentSubjectKey.value !== reqKey) return
    applySubject(res.data || {})
  } catch (e) {
    if (mode.value !== reqMode || currentSubjectKey.value !== reqKey) return
    // 加载失败：清空草稿，不能拿上一个主体的草稿去保存新主体；记住本次选择以便取消时回滚
    resetDraft()
    loadErr.value = e?.message || '加载失败'
    loadedMode.value = reqMode
    if (reqMode === 'ROLE') loadedRoleKey.value = reqKey
    else loadedUserKey.value = reqKey
  }
}

/** 【2026-12-29 P2】重新选范围/重新勾选时，撤销该码之前的「清除个人覆盖」标记（否则同码既在 scopes 又在 scopeRemovals，后端先写后删） */
function unmarkRemoval(codes) {
  if (!draftRemovals.value.size) return
  const next = new Set(draftRemovals.value)
  let changed = false
  for (const c of codes) { if (next.delete(c)) changed = true }
  if (changed) draftRemovals.value = next
}

function toggle(code, checked) {
  const next = new Set(draftGranted.value)
  const scopes = { ...draftScopes.value }
  const codes = code === FILE_MANAGE_REP ? FILE_MANAGE_CODES : [code]
  if (checked) unmarkRemoval(codes)
  for (const c of codes) {
    if (checked) {
      next.add(c)
      const item = findItem(c)
      if (item?.scopeRequired && !scopes[c]) scopes[c] = defaultScope(c)
    } else {
      next.delete(c)
    }
  }
  draftGranted.value = next
  draftScopes.value = scopes
}

function findItem(code) {
  for (const m of tree.value) for (const menu of m.menus || []) for (const it of menu.items || []) if (it.code === code) return it
  return null
}
function setScope(code, v) {
  const targets = code === FILE_MANAGE_REP ? FILE_MANAGE_CODES : [code]
  unmarkRemoval(targets)
  // 【2026-12-28】自定义组织改为下方「选择组织」的 OrgSetPicker 组织架构树勾选（不再手输组织 ID）
  const next = { ...draftScopes.value }
  for (const c of targets) {
    const cur = draftScopes.value[c] || defaultScope(c)
    next[c] = { scope: v, anchor: anchorOptional(v) ? (cur.anchor || 'OWNER') : 'OWNER' }
  }
  draftScopes.value = next
}
// ---- 自定义组织集合（勾选即含下级：scopeConfig=[{orgId,includeChildren:true}]）----
const customBaseCode = (code) => {
  if (code !== FILE_MANAGE_REP) return code
  return FILE_MANAGE_CODES.find((c) => (draftConfigs.value[c] || []).length) || code
}
const customOrgIds = (code) => {
  const cfg = draftConfigs.value[customBaseCode(code)]
  return Array.isArray(cfg) ? cfg.map((x) => Number(x.orgId)).filter((n) => n > 0) : []
}
const customCount = (code) => customOrgIds(code).length
function setCustomOrgs(code, ids) {
  const targets = code === FILE_MANAGE_REP ? FILE_MANAGE_CODES : [code]
  unmarkRemoval(targets)
  const list = (ids || []).map((id) => ({ orgId: Number(id), includeChildren: true })).filter((x) => x.orgId > 0)
  const cfgs = { ...draftConfigs.value }
  for (const c of targets) cfgs[c] = list
  draftConfigs.value = cfgs
}
function setAnchor(code, v) {
  const targets = code === FILE_MANAGE_REP ? FILE_MANAGE_CODES : [code]
  unmarkRemoval(targets)
  const next = { ...draftScopes.value }
  for (const c of targets) {
    const cur = draftScopes.value[c] || defaultScope(c)
    next[c] = { scope: cur.scope || 'self', anchor: v }
  }
  draftScopes.value = next
}
// 【2026-12-29 修复】只清除「个人范围覆盖」（grant_kind=SCOPE）；个人动作授权（ACTION）的收回走取消勾选 revokes，
// 不再混用同一个按钮（旧实现会把 ACTION 行整行删掉 = 连功能授权一起撤销）。
function clearScopeOverride(code) {
  const targets = code === FILE_MANAGE_REP ? FILE_MANAGE_CODES : [code]
  const next = new Set(draftRemovals.value)
  const scopes = { ...draftScopes.value }
  for (const c of targets) {
    next.add(c)
    scopes[c] = roleBaseline.value[c] || { scope: 'self', anchor: 'OWNER' }
  }
  draftRemovals.value = next
  draftScopes.value = scopes
}

async function save() {
  if (dirtyCount.value === 0 || saving.value) return
  // 【2026-12-29】统一保存要求 expectedEpoch 必填（后端乐观锁）；未加载到版本号先刷新
  if (epoch.value == null) {
    ElMessage.warning('配置版本未加载，请刷新页面后重试')
    return
  }
  saving.value = true
  try {
    const grants = [...draftGranted.value].filter((c) => !origCodes.value.has(c))
    const revokes = [...origCodes.value].filter((c) => !draftGranted.value.has(c))
    const scopes = []
    const scopeRemovalsOut = new Set(draftRemovals.value)
    for (const m of tree.value) {
      for (const menu of m.menus || []) {
        for (const it of menu.items || []) {
          if (!it.scopeRequired || !draftGranted.value.has(it.code)) continue
          if (it.scopeFollows) continue // 视图别名码（customer:export → customer:view）不写自己的范围
          if (isNonTier(it)) continue // 非 11 档模型（公海→池名单）不写档位
          // 【2026-12-29】无 system:scope:grant 的调用者（如仅 role:edit）：不随勾选发 scopes，
          // 新勾范围码由后端 ensureRoleGrantRow 补默认 SELF；否则必 403（后端分项鉴权）
          if (!canScopeGrant.value) continue
          const cur = draftScopes.value[it.code] || defaultScope(it.code)
          if (cur.scope === 'custom' && customCount(it.code) === 0) {
            ElMessage.warning(`「${it.label}」选了自定义组织，请先点「选择组织」勾选组织`)
            return
          }
          let send = false
          if (mode.value === 'ROLE') {
            // 【2026-12-29 P1】只发有变化的范围（含自定义组织集合变化）；未改的码不再随单重写
            const orig = origScopes.value[it.code]
            send = !orig
              || cur.scope !== orig.scope || (cur.anchor || 'OWNER') !== orig.anchor
              || (cur.scope === 'custom' && cfgSigOf(it.code) !== orig.cfgSig)
          } else {
            const base = roleBaseline.value[it.code]
            const baseline = base || { scope: 'self', anchor: 'OWNER' }
            const wasPersonal = origPersonal.value.has(it.code) || !roleCodes.value.has(it.code)
            const hasOverride = origScopeOverrides.value.has(it.code)
            const atBaseline = cur.scope === baseline.scope && (cur.anchor || 'OWNER') === baseline.anchor
            // 【2026-12-29 修复】有个人范围覆盖、且改回与角色同值时：发 scopeRemovals 删掉 SCOPE 覆盖行（回落角色）
            if (!wasPersonal && hasOverride && atBaseline) {
              scopeRemovalsOut.add(it.code)
              send = false
            } else {
              send = wasPersonal || !atBaseline
            }
          }
          if (send) scopes.push({ actionCode: it.code, scopeType: cur.scope, anchor: cur.anchor || 'OWNER', scopeConfig: cur.scope === 'custom' ? (draftConfigs.value[it.code] || null) : null })
        }
      }
    }
    const payload = {
      subjectType: mode.value,
      subjectKey: currentSubjectKey.value,
      expectedEpoch: epoch.value,
      grants,
      revokes,
      scopes,
      scopeRemovals: mode.value === 'USER' ? [...scopeRemovalsOut] : []
    }
    await savePermCenterGrant(payload)
    ElMessage.success('已保存并生效')
    await loadSubjectForce()
  } catch (e) {
    // 【2026-12-29】错误提示统一由 request 拦截器弹出（含 400/403/409 与业务码），这里不再重复 toast
    loadErr.value = e?.response?.data?.message || e?.message || '保存失败'
  } finally {
    saving.value = false
  }
}

async function loadSubjectForce() {
  // 忽略 dirty 提示，强制重载服务器状态
  const res = await getPermCenterSubject(mode.value, currentSubjectKey.value)
  applySubject(res.data || {})
}

function applySubject(d) {
  epoch.value = d.epoch ?? null
  subjectAdmin.value = !!d.adminSubject
  const codes = new Set(d.codes || [])
  const personal = new Set(mode.value === 'USER' ? (d.personalCodes || []) : [])
  // 【2026-12-29】用户行按 grant_kind 区分：SCOPE=仅范围覆盖（有“清除个人范围覆盖”），ACTION=个人级动作授权
  const scopeOverrides = new Set()
  if (mode.value === 'USER') {
    for (const g of d.grants || []) {
      if (String(g.grant_kind || 'SCOPE').toUpperCase() === 'SCOPE') scopeOverrides.add(g.action_code)
    }
  }
  origScopeOverrides.value = scopeOverrides
  const grantMap = {}
  for (const g of d.grants || []) grantMap[g.action_code] = { scope: mapScopeOut(g.scope_type), anchor: g.anchor || 'OWNER', config: parseScopeConfig(g.scope_config) }
  const rb = {}
  for (const g of d.roleGrants || []) if (!rb[g.action_code]) rb[g.action_code] = { scope: mapScopeOut(g.scope_type), anchor: g.anchor || 'OWNER' }
  roleBaseline.value = rb
  roleCodes.value = new Set(d.roleCodes || [])
  origCodes.value = new Set(codes)
  origPersonal.value = new Set(personal)
  draftGranted.value = new Set(codes)
  draftRemovals.value = new Set()
  const sc = {}
  for (const code of codes) {
    if (mode.value === 'ROLE') {
      const g = grantMap[code]
      sc[code] = { scope: g?.scope || 'self', anchor: g?.anchor || 'OWNER' }
    } else {
      const g = grantMap[code]
      sc[code] = g ? { scope: g.scope, anchor: g.anchor } : (rb[code] || { scope: 'self', anchor: 'OWNER' })
    }
  }
  draftScopes.value = sc
  const _cf = {}; for (const code of codes) { const g = grantMap[code]; if (g?.config) _cf[code] = g.config }; draftConfigs.value = _cf
  const _os = {}
  for (const code of Object.keys(sc)) {
    _os[code] = { scope: sc[code].scope, anchor: sc[code].anchor || 'OWNER', cfgSig: sc[code].scope === 'custom' ? cfgSigOf(code) : '' }
  }
  origScopes.value = _os
  origScopeSig.value = scopeSig()
  loadedMode.value = mode.value
  if (mode.value === 'ROLE') loadedRoleKey.value = roleKey.value
  else loadedUserKey.value = userKey.value
}

const searchUsers = async (query) => {
  userSearching.value = true
  try {
    const res = await getPickerUsers({ keyword: query || undefined, size: 50, includeSelf: true })
    userOptions.value = res.data?.records || res.data || []
  } catch { /* 忽略搜索失败 */ } finally {
    userSearching.value = false
  }
}

/** 【PERM-CENTER-UNIFY-DELTA-20261228】权限目录（模块/菜单/动作项）增删改后，授权树就地重载（本组件在 v-show 页签里常驻） */
async function reloadTreeAfterMeta() {
  try {
    const tRes = await getPermCenterTree()
    tree.value = tRes.data || []
    if (tree.value.length && !tree.value.some((m) => m.module === curModule.value)) curModule.value = tree.value[0].module
    if (currentSubjectKey.value) await loadSubjectForce()
  } catch { /* 下次进入重新加载 */ }
}

onMounted(async () => {
  window.addEventListener('perm-meta-changed', reloadTreeAfterMeta)
  try {
    const [tRes, rRes] = await Promise.all([getPermCenterTree(), getRoleList()])
    tree.value = tRes.data || []
    roles.value = rRes.data || []
    if (tree.value.length) curModule.value = tree.value[0].module
    if (roles.value.length) {
      roleKey.value = roles.value[0].roleCode
      await loadSubject()
    }
  } catch (e) {
    loadErr.value = e?.message || '加载失败'
  }
})
onBeforeUnmount(() => window.removeEventListener('perm-meta-changed', reloadTreeAfterMeta))
</script>

<style scoped>
.pgt-bar { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; margin-bottom: 12px; }
.pgt-dirty { color: #c45656; font-size: 13px; }
.pgt-err { color: #c45656; font-size: 13px; }
.pgt-body { display: flex; gap: 14px; }
.pgt-mods { width: 168px; flex: none; display: flex; flex-direction: column; gap: 4px; }
.pgt-mod { display: flex; justify-content: space-between; align-items: center; padding: 7px 10px; border: 1px solid #e4e7ed; border-radius: 6px; background: #fff; cursor: pointer; font-size: 13px; }
.pgt-mod.active { border-color: #409eff; color: #409eff; background: #ecf5ff; }
.pgt-mod-count { font-size: 12px; color: #909399; }
.pgt-detail { flex: 1; min-width: 0; }
.pgt-head { font-size: 14px; margin-bottom: 8px; }
.pgt-hint { font-size: 12px; color: #909399; margin-top: 4px; }
.pgt-menu-title { font-weight: 600; font-size: 13px; color: #303133; margin: 12px 0 4px; padding-left: 4px; border-left: 3px solid #409eff; }
.pgt-cat { font-size: 12px; font-weight: 600; color: #909399; margin: 8px 0 2px 6px; }
.pgt-row { display: flex; align-items: center; gap: 8px; padding: 5px 6px; border-bottom: 1px solid #f2f3f5; flex-wrap: wrap; }
.pgt-name { min-width: 120px; font-size: 13px; }
.pgt-code { font-size: 12px; color: #909399; min-width: 170px; }
.pgt-na { font-size: 12px; color: #c0c4cc; }
.pgt-tag { font-size: 11px; color: #909399; border: 1px solid #e4e7ed; border-radius: 8px; padding: 0 6px; line-height: 16px; }
.pgt-tag-danger { color: #f56c6c; border-color: #fbc4c4; background: #fef0f0; }
.pgt-src { font-size: 12px; color: #909399; }
.pgt-empty { color: #909399; padding: 20px; }
</style>
