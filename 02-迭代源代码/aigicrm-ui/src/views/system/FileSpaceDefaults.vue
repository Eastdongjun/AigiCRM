<template>
  <!-- 【2026-11-10 文件权限·三层定型(用户拍板)】类型(公共/四项激励)→文件夹→文件。
       每类型分区: ①类型默认=角色×数据范围×动作 勾选即存矩阵(拍板"以角色为主但要区分数据范围")
       ②该类型下文件夹的授权(夹行+加人=向导预填) ③整空间特批/四项激励只有文件动作。
       【DEC-020 2026-12-06】私人空间不在此配置: 私人文件只有上传者本人可见, 管理员/上级/授权都不生效。 -->
  <div class="fsd">
    <div class="fsd-head">
      <div>
        <div class="fsd-title">文件权限</div>
        <div class="fsd-hint">底座=组织矩阵（全员可看 · 本部门可管 · 删仅本人，「功能与范围」调档）；类型默认与夹级授权在此勾选即生效、删除即收回；私人空间仅本人可见，不在配置范围</div>
      </div>
      <div>
        <el-button v-if="canEdit" size="small" @click="grantRef?.open()">统一授权</el-button>
        <el-button v-if="canEdit" type="primary" size="small" @click="openAdd(null)">＋ 添加授权</el-button>
      </div>
    </div>

    <div v-for="t in TYPES" :key="t.value" class="fsd-sec">
      <div class="fsd-sec-head">
        <span class="fsd-sec-title">{{ t.icon }} {{ t.label }}</span>
        <span class="fsd-sec-hint">{{ t.hint }}</span>
      </div>

      <!-- ① 类型默认: 角色 × 范围 × 动作 矩阵 -->
      <el-table :data="defaultRows(t.value)" size="small" style="width:100%">
        <el-table-column label="角色" width="90">
          <template #default="scope">{{ scope?.row?.roleName }}</template>
        </el-table-column>
        <!-- 【PERM-SCOPE-DELTA-20261206 R1】数据范围放开到全部档位后文案变长(全公司（本集团）/本办事处及以下/本人及直接下级),
             列与下拉加宽, 否则档位名被截成"本办事处及…" -->
        <el-table-column label="数据范围" width="176">
          <template #default="scope">
            <el-select v-if="canEdit" :model-value="scope?.row?.scopeLevel" size="small" style="width:164px"
                       @change="v => onDefaultChange(t.value, scope?.row?.roleId, { scopeLevel: v })">
              <el-option v-for="o in SCOPE_OPTS" :key="o.value" :label="o.label" :value="o.value" />
            </el-select>
            <span v-else>{{ scopeLabel(scope?.row?.scopeLevel) }}</span>
          </template>
        </el-table-column>
        <el-table-column v-if="t.value !== 'incentive'" label="文件夹动作" width="190">
          <template #default="scope">
            <el-checkbox-group :model-value="scope?.row?.folderPerms" size="small" class="fsd-chks"
                               :disabled="!canEdit" @change="v => onDefaultChange(t.value, scope?.row?.roleId, { folderPerms: v })">
              <el-checkbox v-for="o in FOLDER_ACTIONS" :key="o.value" :value="o.value">{{ o.label }}</el-checkbox>
            </el-checkbox-group>
          </template>
        </el-table-column>
        <el-table-column label="文件动作">
          <template #default="scope">
            <el-checkbox-group :model-value="scope?.row?.filePerms" size="small" class="fsd-chks"
                               :disabled="!canEdit" @change="v => onDefaultChange(t.value, scope?.row?.roleId, { filePerms: v })">
              <el-checkbox v-for="o in FILE_ACTIONS" :key="o.value" :value="o.value">{{ o.label }}</el-checkbox>
            </el-checkbox-group>
          </template>
        </el-table-column>
      </el-table>

      <!-- ② 夹级授权 + 整空间特批 -->
      <div v-if="t.value !== 'incentive' && folderGrants(t.value).length" class="fsd-folders">
        <div v-for="fg in folderGrants(t.value)" :key="fg.folderId" class="fsd-folder-row">
          <span class="fsd-folder-name">📂 {{ fg.folderName }}</span>
          <!-- 【T7 2026-11-12】过期授权红标(后端 expired 字段此前 0 消费——过期行看着仍"勾着"误导配置) -->
          <el-tag v-for="g in fg.rows" :key="g.id" size="small" closable class="fsd-pill"
                  :type="g.expired ? 'danger' : (g.subjectType === 'USER' ? 'warning' : 'info')"
                  @close="removeRow(g.id)">{{ g.expired ? '⛔已过期·' : '' }}{{ g.subjectName }}·{{ presetNameOf(g) || '自定义' }}{{ g.expiresAt ? '·至' + shortDate(g.expiresAt) : '' }}</el-tag>
          <el-button v-if="canEdit" size="small" link type="primary" @click="openAdd(fg)">＋加人</el-button>
        </div>
      </div>
      <div v-if="spaceGrants(t.value).length" class="fsd-folders">
        <div class="fsd-folder-row">
          <span class="fsd-folder-name">⭐ 整空间特批</span>
          <el-tag v-for="g in spaceGrants(t.value)" :key="g.id" size="small" closable class="fsd-pill"
                  :type="g.expired ? 'danger' : (g.subjectType === 'USER' ? 'warning' : 'info')"
                  @close="removeRow(g.id)">{{ g.expired ? '⛔已过期·' : '' }}{{ g.subjectName }}·{{ presetNameOf(g) || '自定义' }}{{ g.expiresAt ? '·至' + shortDate(g.expiresAt) : '' }}</el-tag>
        </div>
      </div>
    </div>

    <!-- 【DEC-020 2026-12-06】私人空间仅上传者本人可访问, 不再提供授权配置(后端保存/续期直接报错)。
         发布前已有的私人空间行运行期不生效(后端 ineffective=true), 这里只留删除入口; 清完这块自动消失。 -->
    <div v-if="retiredRows.length" class="fsd-sec" data-testid="fsd-retired-private">
      <div class="fsd-sec-head">
        <span class="fsd-sec-title">🔒 私人空间（不提供授权）</span>
        <span class="fsd-sec-hint">私人文件只有上传者本人可见；管理员、上级、授权都不生效。下面的历史授权已失效，可删除</span>
      </div>
      <div class="fsd-folders">
        <div class="fsd-folder-row">
          <el-tag v-for="g in retiredRows" :key="g.id" size="small" closable type="info" class="fsd-pill"
                  @close="removeRow(g.id, true)">⛔已失效·{{ g.subjectName }}·{{ presetNameOf(g) || '自定义' }}</el-tag>
        </div>
      </div>
    </div>

    <!-- 向导(加人/特批): 对象优先四段, scopeType 预填 -->
    <el-dialog v-model="addVisible" title="添加授权" width="660px" top="5vh" :close-on-click-modal="false" destroy-on-close>
      <div class="fsd-step">
        <div class="fsd-step-no">①</div>
        <div class="fsd-step-body">
          <div class="fsd-step-title">对什么授权</div>
          <div class="fsd-row">
            <!-- 【DEC-020】「整个私人空间」选项已移除: 私人空间仅上传者本人可访问, 不提供授权配置 -->
            <el-radio-group v-model="form.scopeType" size="small">
              <el-radio-button value="folder">某个文件夹</el-radio-button>
              <el-radio-button value="public">整个公共空间</el-radio-button>
              <el-radio-button value="incentive">四项激励</el-radio-button>
            </el-radio-group>
            <el-select v-if="form.scopeType === 'folder'" v-model="form.folderId" filterable placeholder="选择公共文件夹（可搜索）" size="small" style="flex:1;min-width:200px">
              <el-option v-for="f in folderOptions" :key="f.id" :label="`公共 · ${f.name}`" :value="f.id" />
            </el-select>
          </div>
        </div>
      </div>
      <div class="fsd-step">
        <div class="fsd-step-no">②</div>
        <div class="fsd-step-body">
          <div class="fsd-step-title">给谁</div>
          <el-radio-group v-model="form.subjectType" size="small">
            <el-radio-button value="USER">按人员</el-radio-button>
            <el-radio-button value="ROLE">按角色</el-radio-button>
          </el-radio-group>
          <el-select v-if="form.subjectType === 'ROLE'" v-model="form.subjectIds" multiple collapse-tags collapse-tags-tooltip
                     placeholder="选择角色（可多选，成员自动获得）" size="small" style="width:100%;margin-top:8px">
            <el-option v-for="r in roleOptions" :key="r.id" :label="r.roleName" :value="r.id" />
          </el-select>
          <div v-else class="fsd-tree-wrap">
            <div class="fsd-tree-tools">
              <span class="fsd-tree-count">已选 <b>{{ userCount }}</b> 人</span>
              <el-button size="small" link type="primary" @click="checkAll">全选</el-button>
              <el-button size="small" link type="danger" style="margin-left:auto" @click="clearUsers">清空</el-button>
            </div>
            <el-scrollbar height="180px" class="fsd-tree-scroll">
              <el-tree ref="treeRef" :data="orgUserTree" show-checkbox node-key="key"
                       :props="{ label: 'label', children: 'children' }" :expand-on-click-node="false" default-expand-all
                       @check="onTreeCheck" />
            </el-scrollbar>
          </div>
        </div>
      </div>
      <div class="fsd-step">
        <div class="fsd-step-no">③</div>
        <div class="fsd-step-body">
          <div class="fsd-step-title">什么权限</div>
          <div class="fsd-preset-cards">
            <div v-for="ps in roleCards" :key="ps.key" class="fsd-preset-card" :class="{ active: preset === ps.key }" @click="choosePreset(ps.key)">
              <div class="fsd-preset-name">{{ ps.name }}</div>
              <div class="fsd-preset-desc">{{ ps.desc }}</div>
            </div>
            <div class="fsd-preset-card" :class="{ active: preset === 'custom' }" @click="choosePreset('custom')">
              <div class="fsd-preset-name">自定义</div>
              <div class="fsd-preset-desc">逐动作勾选（高级）</div>
            </div>
          </div>
          <el-collapse v-if="preset === 'custom'" class="fsd-adv">
            <el-collapse-item title="高级：逐动作自定义" name="adv">
              <template v-if="form.scopeType !== 'incentive'">
                <div class="fsd-adv-group">文件</div>
                <el-checkbox-group v-model="form.permsFile" size="small" class="fsd-perms">
                  <el-checkbox v-for="o in FILE_ACTIONS" :key="o.value" :value="o.value">{{ o.label }}</el-checkbox>
                </el-checkbox-group>
                <div class="fsd-adv-group">文件夹</div>
                <el-checkbox-group v-model="form.permsFolder" size="small" class="fsd-perms">
                  <el-checkbox v-for="o in FOLDER_ACTIONS" :key="o.value" :value="o.value">{{ o.label }}</el-checkbox>
                </el-checkbox-group>
              </template>
              <template v-else>
                <div class="fsd-adv-group">激励文件</div>
                <el-checkbox-group v-model="form.permsFile" size="small" class="fsd-perms">
                  <el-checkbox v-for="o in FILE_ACTIONS" :key="o.value" :value="o.value">{{ o.label }}</el-checkbox>
                </el-checkbox-group>
              </template>
            </el-collapse-item>
          </el-collapse>
        </div>
      </div>
      <div class="fsd-step">
        <div class="fsd-step-no">④</div>
        <div class="fsd-step-body">
          <div class="fsd-step-title">数据范围 与 有效期（均可选）</div>
          <div class="fsd-row">
            <el-select v-model="form.scopeLevel" size="small" style="width:170px" placeholder="数据范围">
              <el-option v-for="o in SCOPE_OPTS" :key="o.value" :label="o.label" :value="o.value" />
            </el-select>
            <el-radio-group v-model="expiryQuick" size="small" @change="applyExpiry">
              <el-radio-button value="forever">永久</el-radio-button>
              <el-radio-button value="30">30 天</el-radio-button>
              <el-radio-button value="90">90 天</el-radio-button>
              <el-radio-button value="1y">1 年</el-radio-button>
              <el-radio-button value="custom">自定义</el-radio-button>
            </el-radio-group>
            <el-date-picker v-if="expiryQuick === 'custom'" v-model="form.expiresAt" type="datetime" size="small"
                            placeholder="选择到期时间" value-format="YYYY-MM-DD HH:mm:ss" style="width:200px" />
          </div>
        </div>
      </div>
      <template #footer>
        <div class="fsd-foot">
          <span class="fsd-muted">{{ footSummary }}</span>
          <div>
            <el-button size="small" @click="addVisible = false">取消</el-button>
            <el-button type="primary" size="small" :disabled="!canSubmit" :loading="saving" @click="save">保存授权</el-button>
          </div>
        </div>
      </template>
    </el-dialog>
    <FileGrantDialog ref="grantRef" :can-edit="canEdit" />
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getFolderTypeDefaults, saveFolderTypeDefault, removeFolderTypeDefault, renewFolderTypeDefault, getAclRoles, getFolderTree } from '@/api/file'
import { getUserList, getRole, getMenuTree, updateRole } from '@/api/system'
import request from '@/utils/request'
import { useUserStore } from '@/store/user'
import FileGrantDialog from './FileGrantDialog.vue'

defineProps({ canEdit: { type: Boolean, default: false } })
const grantRef = ref(null)
const userStore = useUserStore()

// 【DEC-020 2026-12-06】私人空间不在配置范围(仅上传者本人可见), 分区只留公共空间与四项激励
const TYPES = [
  { value: 'public', icon: '📁', label: '公共空间', hint: '公司文件；文件夹动作=在此空间建夹/删夹/改名夹' },
  { value: 'incentive', icon: '⭐', label: '四项激励', hint: '激励附件（无文件夹层，只有文件动作）；记录可见性仍由「激励授权」管理' }
]
/** 数据范围下拉(类型默认授权/例外授权共用): 取后端下发的文件域相对范围清单(/auth/info.fileRelativeLevels)。
 *  清单是 不限 + 全部档位(11 项), 文案与 11 档同源(dept=本部门及以下, 不再写成"本部门"); PC 不写档位码与文案 */
const SCOPE_OPTS = computed(() => userStore.fileRelativeLevels || [])
/** "不限数据范围"的档位码(保存时落 null): 取清单里 unlimited 标记的档 */
const UNLIMITED = computed(() => SCOPE_OPTS.value.find(o => o.unlimited)?.value || '')
const asUnlimited = (v) => v || UNLIMITED.value
const isUnlimited = (v) => !v || v === UNLIMITED.value
const FILE_ACTIONS = [
  { value: 'view', label: '查看' }, { value: 'upload', label: '上传' }, { value: 'download', label: '下载' },
  { value: 'rename', label: '改名' }, { value: 'replace', label: '替换' }, { value: 'share', label: '分享' },
  { value: 'delete', label: '删除' }
]
const FOLDER_ACTIONS = [
  { value: 'create', label: '新建' }, { value: 'rename', label: '改名' }, { value: 'delete', label: '删除' }
]
const ROLES = {
  viewer: { name: '查看者', file: ['view', 'download'], folder: [] },
  editor: { name: '编辑者', file: ['view', 'download', 'upload', 'rename', 'replace', 'share'], folder: [] },
  manager: { name: '管理者', file: ['view', 'download', 'upload', 'rename', 'replace', 'share', 'delete'], folder: ['create', 'rename', 'delete'] }
}
const presetNameOf = (row) => {
  const perms = (row?.perms || []).join(',')
  const list = row?.objectType === 'FOLDER' ? { viewer: [], editor: [], manager: ROLES.manager.folder } : { viewer: ROLES.viewer.file, editor: ROLES.editor.file, manager: ROLES.manager.file }
  return Object.entries(list).find(([, arr]) => arr.join(',') === perms)?.[0] === 'manager' ? '管理者'
    : Object.entries(list).find(([, arr]) => arr.join(',') === perms)?.[0] === 'editor' ? '编辑者'
    : Object.entries(list).find(([, arr]) => arr.join(',') === perms)?.[0] === 'viewer' ? '查看者' : null
}
const scopeLabel = (v) => SCOPE_OPTS.value.find(o => o.value === asUnlimited(v))?.label || asUnlimited(v)

// 【P4.1d 2026-11-27】对象授权只是双门之一：目标角色还须持全局功能码，否则"勾了却不显示"。
// 码→菜单行来自 /system/menus/tree（菜单行的 permission 字段）；补勾走 PUT /system/roles
// （SysRoleService.update 已写 role_update 权限审计），不做静默自动授权。
const ACTION_GLOBAL_CODES = {
  file: {
    view: ['file:view'], upload: ['file:upload'], download: ['file:download'],
    rename: ['file:edit'], replace: ['file:edit'], share: ['file:share'],
    delete: ['file:delete', 'fabushi:file:delete']
  },
  folder: {
    create: ['file:folder:create', 'file:folder:manage'],
    rename: ['file:folder:rename', 'file:folder:manage'],
    delete: ['file:folder:delete', 'file:folder:manage']
  }
}
const CODE_LABEL = {
  'file:view': '查看', 'file:upload': '上传', 'file:download': '下载', 'file:edit': '改名/替换',
  'file:share': '分享', 'file:delete': '删除', 'file:folder:create': '文件夹新建',
  'file:folder:rename': '文件夹改名', 'file:folder:delete': '文件夹删除', 'file:folder:manage': '文件夹管理'
}
const rows = ref([])
const roleOptions = ref([])
const folderOptions = ref([])
const userRoleMap = ref({}) // userId → roleIds（用户列表只带主角色时按主角色兜底）
const menuCodeIndex = ref(null) // { byCode: Map, byId: Map } 菜单树惰性加载
const saving = ref(false)
const addVisible = ref(false)
const treeRef = ref(null)
const userCount = ref(0)
const orgUserTree = ref([])
const preset = ref('viewer')
const expiryQuick = ref('forever')
const form = reactive({
  scopeType: 'folder', folderId: null, subjectType: 'USER', subjectIds: [],
  permsFile: [], permsFolder: [], scopeLevel: null, expiresAt: ''
})

// ===== 类型默认矩阵推导: (type) → 每角色一行 {roleId, roleName, scopeLevel, filePerms, folderPerms} =====
const typeDefaultRows = (type) => rows.value.filter(r =>
  r.folderType === type && r.subjectType === 'ROLE' && (r.folderId == null) && !r.folderName)
const defaultRows = (type) => roleOptions.value.map(role => {
  const mine = typeDefaultRows(type).filter(r => r.subjectId === role.id)
  const fileRow = mine.find(r => r.objectType === 'FILE')
  const folderRow = mine.find(r => r.objectType === 'FOLDER')
  return {
    roleId: role.id, roleName: role.roleName,
    scopeLevel: asUnlimited((fileRow || folderRow)?.scopeLevel),
    filePerms: fileRow?.perms || [], folderPerms: folderRow?.perms || []
  }
})
const folderGrants = (type) => {
  const map = new Map()
  rows.value.filter(r => r.folderType === type && r.folderId != null).forEach(g => {
    if (!map.has(g.folderId)) map.set(g.folderId, { folderId: g.folderId, folderName: g.folderName || ('夹#' + g.folderId), rows: [] })
    map.get(g.folderId).rows.push(g)
  })
  return [...map.values()]
}
const spaceGrants = (type) => rows.value.filter(r =>
  r.folderType === type && r.folderId == null && r.subjectType === 'USER')
/** 【DEC-020】发布前已有的私人空间授权行: 后端标 ineffective=true(运行期不生效), 面板只留删除入口 */
const retiredRows = computed(() => rows.value.filter(r => r.ineffective === true))

// 本次保存涉及的全局功能码要求（同一动作多个满足码时任一即可，补勾优先第一个）
const requiredCodesFor = (filePerms = [], folderPerms = [], scopeType = 'public') => {
  const reqs = []
  const add = (type, action) => {
    const codes = ACTION_GLOBAL_CODES[type]?.[action]
    if (!codes?.length || reqs.some(r => r.codes[0] === codes[0])) return
    reqs.push({ codes, label: CODE_LABEL[codes[0]] || codes[0] })
  }
  filePerms.forEach(p => add('file', p))
  if (scopeType !== 'incentive') folderPerms.forEach(p => add('folder', p))
  return reqs
}

const loadMenuCodeIndex = async () => {
  if (menuCodeIndex.value) return menuCodeIndex.value
  const res = await getMenuTree()
  const byCode = new Map()
  const byId = new Map()
  const walk = (nodes) => (nodes || []).forEach(n => {
    if (n?.permission && n.id != null) {
      if (!byCode.has(n.permission)) byCode.set(n.permission, [])
      byCode.get(n.permission).push(n.id)
      byId.set(n.id, n.permission)
    }
    walk(n.children)
  })
  walk(res.data || [])
  menuCodeIndex.value = { byCode, byId }
  return menuCodeIndex.value
}

const targetRoleIds = (ids) => {
  const out = new Set()
  if (form.subjectType === 'ROLE') ids.forEach(id => out.add(Number(id)))
  else ids.forEach(id => (userRoleMap.value[id] || []).forEach(rid => out.add(Number(rid))))
  return [...out].filter(Boolean)
}

// 读目标角色明细（system:role:view）+ 菜单码索引；失败由调用方降级为文字提示
const inspectRoleCodes = async (roleIds, reqs) => {
  const { byId } = await loadMenuCodeIndex()
  const missing = []
  for (const roleId of roleIds) {
    const res = await getRole(roleId)
    const role = res.data
    if (!role) continue
    const held = new Set()
    for (const menuId of role.menuIds || []) {
      const code = byId.get(menuId)
      if (code) held.add(code)
    }
    const lacking = reqs.filter(r => !r.codes.some(c => held.has(c)))
    if (lacking.length) missing.push({ id: roleId, name: role.roleName || `角色#${roleId}`, menuIds: role.menuIds || [], lacking })
  }
  return missing
}

const grantMissingCodes = async (missing) => {
  const { byCode } = menuCodeIndex.value || {}
  let ok = 0
  let fail = 0
  const noMenu = new Set()
  for (const role of missing) {
    const menuIds = new Set(role.menuIds)
    for (const req of role.lacking) {
      const ids = byCode?.get(req.codes[0]) || []
      if (!ids.length) { noMenu.add(req.codes[0]); continue }
      ids.forEach(id => menuIds.add(id))
    }
    try {
      await updateRole(role.id, { menuIds: [...menuIds] })
      ok++
    } catch (e) { fail++ }
  }
  return { ok, fail, noMenu: [...noMenu] }
}

// 保存对象授权后的双门自检：缺码时询问并支持一键补勾；取消/无权限只提示，不阻断已保存的授权。
const guardGlobalCodes = async (roleIds, reqs, savedText) => {
  if (!reqs.length) { ElMessage.success(savedText); return }
  if (!roleIds.length) {
    ElMessage.warning(`${savedText}；无法确定目标人员角色，请确认其角色已具备 ${reqs.map(r => r.codes[0]).join(' / ')}`)
    return
  }
  let missing
  try {
    missing = await inspectRoleCodes(roleIds, reqs)
  } catch (e) {
    ElMessage.warning(`${savedText}；当前账号无权读取角色菜单明细，请确认目标角色已具备 ${reqs.map(r => r.codes[0]).join(' / ')}`)
    return
  }
  if (!missing.length) { ElMessage.success(`${savedText}；目标角色已具备全局功能码`); return }
  const roleNames = missing.map(r => r.name).join('、')
  const lacking = [...new Set(missing.flatMap(r => r.lacking.map(x => `${x.label}(${x.codes[0]})`)))].join('、')
  try {
    await ElMessageBox.confirm(
      `${savedText}。但角色「${roleNames}」缺少全局功能码：${lacking}。不补勾时目标用户看不到对应按钮。是否立即补勾？`,
      '对象授权已保存，还缺全局功能码',
      { type: 'warning', confirmButtonText: '一键补勾', cancelButtonText: '稍后手动配置' }
    )
  } catch (e) {
    ElMessage.warning(`${savedText}；未补全局功能码前，目标用户看不到对应按钮`)
    return
  }
  const result = await grantMissingCodes(missing)
  if (result.fail) ElMessage.warning(`已补勾 ${result.ok} 个角色，${result.fail} 个失败；请到角色管理手动处理`)
  else if (result.noMenu.length) ElMessage.warning(`已补勾 ${result.ok} 个角色；${result.noMenu.join(' / ')} 在菜单中不存在，无法自动补勾`)
  else ElMessage.success(`已补勾 ${result.ok} 个角色的全局功能码（已写权限审计），立即生效`)
}

// 勾选/换范围即存: 合成 FILE+FOLDER 两行(或删除)
const onDefaultChange = async (type, roleId, patch) => {
  const cur = defaultRows(type).find(r => r.roleId === roleId) || { scopeLevel: null, filePerms: [], folderPerms: [] }
  const next = { scopeLevel: asUnlimited(cur.scopeLevel), filePerms: cur.filePerms || [], folderPerms: cur.folderPerms || [], ...patch }
  const prevRows = typeDefaultRows(type).filter(r => r.subjectId === roleId)
  const tasks = []
  const mk = (objectType, perms) => ({ folderType: type, objectType, folderId: undefined, subjectType: 'ROLE', subjectId: roleId, perms, scopeLevel: isUnlimited(next.scopeLevel) ? null : next.scopeLevel, expiresAt: undefined })
  if (next.filePerms.length) tasks.push(saveFolderTypeDefault(mk('FILE', next.filePerms)))
  if (type !== 'incentive' && next.folderPerms.length) tasks.push(saveFolderTypeDefault(mk('FOLDER', next.folderPerms)))
  prevRows.forEach(r => { if (!tasks.length || (r.objectType === 'FILE' && !next.filePerms.length) || (r.objectType === 'FOLDER' && !next.folderPerms.length)) tasks.push(removeFolderTypeDefault(r.id)) })
  try {
    await Promise.all(tasks)
    // 【P4.1d】对象授权保存后自检全局码；缺码弹确认并支持一键补勾（写 role_update 审计）
    const granted = next.filePerms.length > 0 || (type !== 'incentive' && next.folderPerms.length > 0)
    await guardGlobalCodes([roleId], requiredCodesFor(next.filePerms, next.folderPerms, type),
      granted ? '对象授权已保存，立即生效' : '对象授权已收回，立即生效')
    await load()
  } catch (e) { /* 拦截器已提示 */ }
}

// ===== 向导 =====
const roleCards = computed(() => form.scopeType === 'incentive'
  ? [{ key: 'viewer', name: '查看者', desc: '可查看、下载' }, { key: 'editor', name: '编辑者', desc: '查看下载 + 上传、改名、替换、分享' }, { key: 'manager', name: '管理者', desc: '编辑者全部 + 删除' }]
  : [{ key: 'viewer', name: '查看者', desc: '可查看、下载' }, { key: 'editor', name: '编辑者', desc: '查看下载 + 上传、改名、替换、分享' }, { key: 'manager', name: '管理者', desc: '编辑者全部 + 删除文件 + 新建/改名/删除文件夹' }])
const choosePreset = (k) => {
  preset.value = k
  if (k === 'custom') return
  form.permsFile = [...ROLES[k].file]
  form.permsFolder = form.scopeType === 'incentive' ? [] : [...ROLES[k].folder]
}
const fmt = (d) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')} 23:59:59`
const applyExpiry = (v) => {
  form.expiresAt = (v === 'custom') ? '' : (v === 'forever') ? '' : fmt(new Date(Date.now() + (v === '1y' ? 365 : Number(v)) * 864e5))
}
const openAdd = (folderGroup) => {
  // 【Sonar javascript:S3923】原来写 folderGroup ? 'folder' : 'folder'（两个分支同值），这里就是固定 'folder'
  Object.assign(form, { scopeType: 'folder', folderId: folderGroup?.folderId || null, subjectType: 'USER', subjectIds: [], permsFile: [], permsFolder: [], scopeLevel: UNLIMITED.value, expiresAt: '' })
  preset.value = 'viewer'; choosePreset('viewer')
  expiryQuick.value = 'forever'; applyExpiry('forever')
  userCount.value = 0
  addVisible.value = true
}
const targetFolder = computed(() => folderOptions.value.find(f => f.id === form.folderId))
const scopeValid = computed(() => form.scopeType !== 'folder' || !!form.folderId)
const canSubmit = computed(() =>
  scopeValid.value && (form.permsFile.length > 0 || form.permsFolder.length > 0) &&
  (form.subjectType === 'ROLE' ? form.subjectIds.length > 0 : userCount.value > 0) &&
  (expiryQuick.value !== 'custom' || !!form.expiresAt))
const scopeText = computed(() => {
  if (form.scopeType === 'folder') { const f = targetFolder.value; return f ? `公共夹「${f.name}」` : '未选夹' }
  return { public: '整个公共空间', incentive: '四项激励' }[form.scopeType]
})
const footSummary = computed(() => {
  const n = form.subjectType === 'ROLE' ? form.subjectIds.length : userCount.value
  const unit = form.subjectType === 'ROLE' ? '个角色' : '人'
  const rl = preset.value === 'custom' ? '自定义' : ROLES[preset.value]?.name
  return `${scopeText.value} · ${n || '—'} ${unit} · ${rl} · ${scopeLabel(form.scopeLevel)} · ${form.expiresAt ? '至 ' + shortDate(form.expiresAt) : '永久'}`
})
const shortDate = (v) => String(v || '').replace('T', ' ').slice(5, 16)

const buildPayload = (id, folderType, folderId, objectType, perms, scopeLevel) => ({
  folderType,
  objectType,
  folderId,
  subjectType: form.subjectType,
  subjectId: id,
  perms,
  scopeLevel,
  expiresAt: form.expiresAt || undefined,
})

const buildPayloads = (ids, folderType, folderId) => {
  const payloads = []
  const scopeLevel = isUnlimited(form.scopeLevel) ? null : form.scopeLevel
  for (const id of ids) {
    if (form.permsFile.length) payloads.push(buildPayload(id, folderType, folderId, 'FILE', form.permsFile, scopeLevel))
    if (form.permsFolder.length) payloads.push(buildPayload(id, folderType, folderId, 'FOLDER', form.permsFolder, scopeLevel))
  }
  return payloads
}

const save = async () => {
  saving.value = true
  try {
    const ids = form.subjectType === 'USER' ? selectedUserIds() : [...form.subjectIds]
    const folderType = form.scopeType === 'folder' ? targetFolder.value?.folderType : form.scopeType
    const folderId = form.scopeType === 'folder' ? form.folderId : undefined
    const payloads = buildPayloads(ids, folderType, folderId)
    const results = await Promise.allSettled(payloads.map(p => saveFolderTypeDefault(p)))
    const ok = results.filter(r => r.status === 'fulfilled').length
    if (ok === payloads.length) {
      addVisible.value = false
      await load()
      // 【P4.1d】双门自检：人员授权按用户角色汇总，角色授权直接检查；缺码可一键补勾
      const reqs = requiredCodesFor(form.permsFile, form.permsFolder, form.scopeType)
      const savedText = `已授权 ${ids.length} 个主体，立即生效${form.expiresAt ? '（' + shortDate(form.expiresAt) + ' 到期自动收回）' : '（永久，删除即收回）'}`
      await guardGlobalCodes(targetRoleIds(ids), reqs, savedText)
    } else {
      ElMessage.warning(`授权：成功 ${ok} / 失败 ${payloads.length - ok}（请检查后重试）`)
      await load()
    }
  } finally {
    saving.value = false
  }
}

/** retired=true: 已失效的私人空间历史行(DEC-020)——删除只是清掉这条配置, 不会"收回"任何人的权限 */
const removeRow = async (id, retired = false) => {
  try {
    await ElMessageBox.confirm(retired ? '这条授权已经失效，删除只是清掉这条配置' : '删除后该授权立即收回', '删除授权', { type: 'warning' })
  } catch (e) { return }
  try { await removeFolderTypeDefault(id); ElMessage.success(retired ? '已删除' : '已删除，立即生效'); await load() } catch (e) { /* 拦截器已提示 */ }
}
const renewRow = async (id) => {
  const text = fmt(new Date(Date.now() + 365 * 864e5))
  try { await renewFolderTypeDefault(id, text); ElMessage.success('已续期一年'); await load() } catch (e) { /* 拦截器已提示 */ }
}

// ===== 数据加载 =====
const load = async () => {
  try { rows.value = (await getFolderTypeDefaults()).data || [] } catch (e) { rows.value = [] }
}
const loadFolders = async () => {
  try {
    const flat = []
    const walk = (nodes, type) => (nodes || []).forEach(n => { flat.push({ id: n.id, name: n.rawName || n.name, folderType: type }); walk(n.children, type) })
    // 【DEC-020】定向夹只提供公共夹: 私人夹只有夹主可见, 给它配授权没有意义(后端也会拒绝)
    walk((await getFolderTree('public')).data || [], 'public')
    folderOptions.value = flat
  } catch (e) { folderOptions.value = [] }
}
const loadOrgUserTree = async () => {
  try {
    const [dRes, uRes] = await Promise.all([request.get('/common/scope/depts'), getUserList({ current: 1, size: 500 })])
    const depts = dRes.data || []
    const users = uRes.data?.records || []
    // 人员→角色（列表接口只带主角色，多角色以主角色兜底；检查只提示不阻断）
    for (const u of users) {
      const roleIds = Array.isArray(u.roleIds) && u.roleIds.length ? u.roleIds : (u.roleId ? [u.roleId] : [])
      if (roleIds.length) userRoleMap.value[u.id] = roleIds.map(Number)
    }
    const nodeIds = new Set()
    const collect = (nodes) => { for (const n of nodes) { nodeIds.add(n.id); collect(n.children || []) } }
    collect(depts)
    const attach = {}; const orphans = []
    for (const u of users) {
      if (u.deptId && nodeIds.has(u.deptId)) (attach[u.deptId] ||= []).push(u)
      else if (u.officeId && nodeIds.has(u.officeId)) (attach[u.officeId] ||= []).push(u)
      else orphans.push(u)
    }
    const walk = (nodes) => nodes.map(n => {
      const children = [
        ...(attach[n.id] || []).map(u => ({ key: 'u' + u.id, label: `${u.realName} (${u.username})`, isUser: true })),
        ...walk(n.children || []),
      ]
      if (!children.length) return null
      return { key: 'd' + n.id, label: n.deptName || n.orgName || ('组织' + n.id), children }
    }).filter(Boolean)
    const tree = walk(depts)
    if (orphans.length) tree.push({ key: 'd-orphan', label: '未分部门', children: orphans.map(u => ({ key: 'u' + u.id, label: `${u.realName} (${u.username})`, isUser: true })) })
    orgUserTree.value = tree
  } catch (e) { /* 树加载失败保留空树, 角色通道仍可用 */ }
}
const selectedUserIds = () =>
  ((treeRef.value?.getCheckedKeys()) || []).filter(k => String(k).startsWith('u')).map(k => Number(String(k).slice(1)))
const onTreeCheck = () => { userCount.value = selectedUserIds().length }
const checkAll = () => {
  const keys = []
  const collect = (nodes) => { for (const n of nodes) { if (n.isUser) keys.push(n.key); collect(n.children || []) } }
  collect(orgUserTree.value)
  treeRef.value?.setCheckedKeys(keys)
  userCount.value = keys.length
}
const clearUsers = () => { treeRef.value?.setCheckedKeys([]); userCount.value = 0 }

onMounted(async () => {
  await load()
  try { roleOptions.value = (await getAclRoles()).data || [] } catch (e) { roleOptions.value = [] }
  loadFolders()
  loadOrgUserTree()
})
</script>

<style scoped>
.fsd-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 12px; }
.fsd-title { font-size: 14px; font-weight: 600; color: #1f2d3d; }
.fsd-hint { font-size: 12px; color: var(--el-color-info); margin-top: 2px; }
.fsd-sec + .fsd-sec { margin-top: 18px; }
.fsd-sec-head { display: flex; align-items: baseline; gap: 10px; margin-bottom: 8px; }
.fsd-sec-title { font-size: 14px; font-weight: 600; color: #1f2d3d; }
.fsd-sec-hint { font-size: 12px; color: var(--el-color-info); }
.fsd-muted { color: var(--el-color-info); font-size: 12px; }
.fsd-pill { margin: 0 4px 4px 0; }
.fsd-chks { display: flex; flex-wrap: wrap; gap: 0 6px; }
.fsd-chks :deep(.el-checkbox) { margin-right: 0; height: 22px; }
.fsd-folders { margin-top: 8px; padding: 8px 10px; background: #f7f8fa; border-radius: 8px; }
.fsd-folder-row { display: flex; align-items: center; flex-wrap: wrap; gap: 4px; padding: 2px 0; }
.fsd-folder-name { font-size: 13px; font-weight: 600; color: #4e5969; margin-right: 6px; }
/* 向导 */
.fsd-step { display: flex; gap: 10px; padding: 12px 0; border-bottom: 1px dashed #f0f2f5; }
.fsd-step:last-of-type { border-bottom: none; }
.fsd-step-no { width: 22px; height: 22px; border-radius: 50%; background: var(--el-color-primary-light-9); color: var(--el-color-primary); font-size: 12px; font-weight: 700; display: flex; align-items: center; justify-content: center; flex-shrink: 0; margin-top: 1px; }
.fsd-step-body { flex: 1; min-width: 0; }
.fsd-step-title { font-size: 13px; font-weight: 600; color: #4e5969; margin-bottom: 8px; }
.fsd-row { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.fsd-preset-cards { display: flex; gap: 8px; flex-wrap: wrap; }
.fsd-preset-card { flex: 1; min-width: 118px; border: 1px solid var(--el-border-color-lighter); border-radius: 8px; padding: 8px 10px; cursor: pointer; transition: all .15s; }
.fsd-preset-card:hover { border-color: var(--el-color-primary-light-5); }
.fsd-preset-card.active { border-color: var(--el-color-primary); background: var(--el-color-primary-light-9); }
.fsd-preset-name { font-size: 13px; font-weight: 600; color: #1f2d3d; }
.fsd-preset-card.active .fsd-preset-name { color: var(--el-color-primary); }
.fsd-preset-desc { font-size: 11px; color: var(--el-color-info); margin-top: 3px; line-height: 1.4; }
.fsd-adv { margin-top: 8px; border: none; }
.fsd-adv :deep(.el-collapse-item__header) { height: 30px; font-size: 12px; color: var(--el-color-info); }
.fsd-adv-group { font-size: 12px; color: var(--el-color-info); margin: 6px 0 2px; }
.fsd-perms { display: flex; flex-wrap: wrap; gap: 0 8px; }
.fsd-perms :deep(.el-checkbox) { margin-right: 0; height: 24px; }
.fsd-tree-wrap { border: 1px solid var(--el-border-color-lighter); border-radius: 6px; padding: 8px 10px; background: #fff; margin-top: 8px; }
.fsd-tree-tools { display: flex; align-items: center; gap: 4px; margin-bottom: 6px; }
.fsd-tree-count { font-size: 12px; color: #4e5969; }
.fsd-tree-count b { color: var(--el-color-primary); }
.fsd-foot { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
</style>
