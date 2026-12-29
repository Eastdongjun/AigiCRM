<template>
  <div class="pmm">
    <div class="pmm-hint">
      维护权限目录本身：<b>模块 → 菜单 → 动作项（权限码）</b>。动作项「带数据范围」= 授权树里该行可选 11 档数据范围
      （全公司/大区/办事处/本部门/团队/仅本人/自定义组织）；保存后授权树即时生效。
    </div>
    <div v-if="loadErr" class="pmm-err">{{ loadErr }}</div>
    <div v-if="!modules.length" class="pmm-empty">加载中…</div>
    <div v-else class="pmm-body">
      <aside class="pmm-mods">
        <button v-for="m in modules" :key="m.moduleCode" class="pmm-mod" :class="{ active: curCode === m.moduleCode }"
                @click="curCode = m.moduleCode">
          <span class="pmm-mod-name">{{ m.name }}</span>
          <code class="pmm-mod-code">{{ m.moduleCode }}</code>
          <span v-if="m.status === 0" class="pmm-off">停用</span>
        </button>
        <el-button v-if="canWrite" size="small" type="primary" plain @click="openModuleForm()">+ 新增模块</el-button>
      </aside>

      <section v-if="curModule" class="pmm-detail">
        <div class="pmm-head">
          <b class="pmm-title">{{ curModule.name }}</b>
          <code class="pmm-code">{{ curModule.moduleCode }}</code>
          <span class="pmm-meta">排序 {{ curModule.sortOrder }} · {{ curModule.status === 1 ? '启用' : '停用' }}</span>
          <span class="pmm-actions">
            <el-button v-if="canWrite" size="small" @click="openModuleForm(curModule)">编辑模块</el-button>
            <el-button v-if="canWrite" size="small" type="danger" plain @click="removeModule(curModule)">删除模块</el-button>
            <el-button v-if="canWrite" size="small" type="primary" @click="openMenuForm()">+ 新增菜单</el-button>
          </span>
        </div>

        <!-- 模块表单（内联） -->
        <div v-if="moduleForm.open" class="pmm-form">
          <span class="pmm-form-title">{{ moduleForm.editing ? '编辑模块' : '新增模块' }}</span>
          <label class="pmm-field">模块编码
            <el-input v-model="moduleForm.moduleCode" size="small" :disabled="moduleForm.editing" placeholder="如 contract" style="width: 140px" />
          </label>
          <label class="pmm-field">模块名称
            <el-input v-model="moduleForm.name" size="small" placeholder="如 合同管理" style="width: 150px" />
          </label>
          <label class="pmm-field">排序
            <el-input-number v-model="moduleForm.sortOrder" size="small" :min="0" :max="9999" controls-position="right" style="width: 100px" />
          </label>
          <label class="pmm-field">启用
            <el-switch v-model="moduleForm.status" size="small" :active-value="1" :inactive-value="0" />
          </label>
          <el-button size="small" type="primary" :loading="saving" @click="saveModule">保存</el-button>
          <el-button size="small" @click="moduleForm.open = false">取消</el-button>
        </div>

        <!-- 菜单表单（内联）：新增时放在列表顶部，编辑时在对应菜单行 -->
        <div v-if="menuForm.open && menuForm.id === null" class="pmm-form">
          <span class="pmm-form-title">新增菜单</span>
          <label class="pmm-field">菜单编码
            <el-input v-model="menuForm.resourceCode" size="small" placeholder="如 contract_record" style="width: 160px" />
          </label>
          <label class="pmm-field">菜单名称
            <el-input v-model="menuForm.name" size="small" placeholder="如 合同记录" style="width: 150px" />
          </label>
          <label class="pmm-field">启用
            <el-switch v-model="menuForm.status" size="small" :active-value="1" :inactive-value="0" />
          </label>
          <el-button size="small" type="primary" :loading="saving" @click="saveMenu">保存</el-button>
          <el-button size="small" @click="menuForm.open = false">取消</el-button>
        </div>

        <div v-if="!curModule.menus.length" class="pmm-empty">该模块下暂无菜单，点上方「+ 新增菜单」添加。</div>

        <div v-for="menu in curModule.menus" :key="menu.id" class="pmm-menu">
          <div class="pmm-menu-head">
            <b>{{ menu.name }}</b>
            <code class="pmm-code">{{ menu.resourceCode }}</code>
            <span class="pmm-meta">{{ menu.status === 1 ? '启用' : '停用' }} · 动作项 {{ menu.actions.length }} 个</span>
            <span class="pmm-actions">
              <el-button v-if="canWrite" size="small" type="primary" plain @click="openActionForm(menu)">+ 新增动作项</el-button>
              <el-button v-if="canWrite" size="small" @click="openMenuForm(menu)">编辑</el-button>
              <el-button v-if="canWrite" size="small" type="danger" plain @click="removeMenu(menu)">删除</el-button>
            </span>
          </div>

          <!-- 编辑菜单表单（内联） -->
          <div v-if="menuForm.open && menuForm.id === menu.id" class="pmm-form">
            <span class="pmm-form-title">编辑菜单</span>
            <label class="pmm-field">菜单名称
              <el-input v-model="menuForm.name" size="small" style="width: 150px" />
            </label>
            <label class="pmm-field">启用
              <el-switch v-model="menuForm.status" size="small" :active-value="1" :inactive-value="0" />
            </label>
            <el-button size="small" type="primary" :loading="saving" @click="saveMenu">保存</el-button>
            <el-button size="small" @click="menuForm.open = false">取消</el-button>
          </div>

          <div v-if="!menu.actions.length" class="pmm-empty pmm-empty-sm">暂无动作项</div>
          <template v-for="grp in groupedActions(menu.actions)" :key="grp.cat">
            <div class="pmm-cat">{{ grp.label }}</div>
            <div v-for="a in grp.items" :key="a.id" class="pmm-row">
              <span class="pmm-name">{{ a.name }}</span>
              <code class="pmm-code">{{ a.code }}</code>
              <span class="pmm-flag" :class="{ on: a.scopeRequired }">{{ a.scopeRequired ? '带数据范围（11档）' : '无数据范围' }}</span>
              <span v-if="a.viewLike" class="pmm-flag">查看类</span>
              <span v-if="a.protected" class="pmm-flag on" title="系统内部维护码：授权树不展示，权限目录只读（停用会打瘫基础范围）">系统内部码</span>
              <span v-if="a.status === 0" class="pmm-off">停用</span>
              <span class="pmm-actions">
                <el-button v-if="canWrite && !a.protected" size="small" link type="primary" @click="openActionForm(menu, a)">编辑</el-button>
                <el-button v-if="canWrite && !a.protected" size="small" link type="danger" @click="removeAction(a)">删除</el-button>
              </span>
            </div>
          </template>

          <!-- 动作项表单（内联） -->
          <div v-if="actionForm.open && actionForm.resourceId === menu.id" class="pmm-form">
            <span class="pmm-form-title">{{ actionForm.editing ? '编辑动作项' : '新增动作项' }}</span>
            <label class="pmm-field">权限码
              <el-input v-model="actionForm.code" size="small" :disabled="actionForm.editing"
                        :placeholder="`如 ${menu.moduleCode}:view`" style="width: 190px"
                        @input="onCodeInput" />
            </label>
            <label class="pmm-field">名称
              <el-input v-model="actionForm.name" size="small" placeholder="如 查看" style="width: 130px" />
            </label>
            <label class="pmm-field">动作类型
              <el-select v-model="actionForm.category" size="small" style="width: 96px">
                <el-option v-for="c in CATEGORY_OPTIONS" :key="c.value" :label="c.label" :value="c.value" />
              </el-select>
            </label>
            <label v-if="!actionForm.editing" class="pmm-field">数据范围
              <el-switch v-model="actionForm.scopeRequired" size="small" :active-value="1" :inactive-value="0" active-text="带" inactive-text="无" />
            </label>
            <label class="pmm-field">查看类
              <el-switch v-model="actionForm.viewLike" size="small" :active-value="1" :inactive-value="0" />
            </label>
            <label class="pmm-field">启用
              <el-switch v-model="actionForm.status" size="small" :active-value="1" :inactive-value="0" />
            </label>
            <el-button size="small" type="primary" :loading="saving" @click="saveAction">保存</el-button>
            <el-button size="small" @click="actionForm.open = false">取消</el-button>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useUserStore } from '@/store/user'
import {
  getPermMetaOverview, createPermMetaModule, updatePermMetaModule, deletePermMetaModule,
  createPermMetaMenu, updatePermMetaMenu, deletePermMetaMenu,
  createPermMetaAction, updatePermMetaAction, deletePermMetaAction
} from '@/api/system'

const userStore = useUserStore()
// 【2026-12-29 P0-3】与后端权限目录写端点 @PreAuthorize 同码（收权到 system:role:grant）
const canWrite = computed(() => userStore.hasPermission('system:role:grant'))

// 【2026-12-29】按动作类型分组显示（查看/创建/更新/删除/分享/…；后端已按此序返回，连续同类合成一组）
const CATEGORY_LABELS = {
  view: '查看', create: '创建', update: '更新', delete: '删除', share: '分享',
  export: '导出', import: '导入', download: '下载', upload: '上传', manage: '管理', other: '其他'
}
const CATEGORY_OPTIONS = Object.entries(CATEGORY_LABELS).map(([value, label]) => ({ value, label }))
/** 新增动作项时按权限码猜动作类型（与后端 PermMetaService.categoryOf 同口径；可手动改） */
const guessCategory = (code) => {
  const parts = String(code || '').toLowerCase().split(':')
  const a = parts.length > 1 ? parts.slice(1).join('_') : (parts[0] || '')
  if (a.endsWith('view')) return 'view'
  if (a === 'add' || a === 'create' || a.endsWith('add') || a.endsWith('create')) return 'create'
  if (a === 'edit' || a.includes('rename') || a.endsWith('edit')) return 'update'
  if (a.endsWith('delete') || a.endsWith('purge')) return 'delete'
  if (a === 'share') return 'share'
  if (a.endsWith('export')) return 'export'
  if (a.endsWith('import')) return 'import'
  if (a === 'download') return 'download'
  if (a === 'upload' || a === 'replace') return 'upload'
  if (a === 'manage' || a.endsWith('manage')) return 'manage'
  return 'other'
}
function onCodeInput(v) {
  if (!actionForm.editing) actionForm.category = guessCategory(v)
}
const groupedActions = (actions) => {
  const out = []
  let cur = null
  for (const a of actions || []) {
    const cat = a.category || 'other'
    if (!cur || cur.cat !== cat) {
      cur = { cat, label: a.categoryLabel || CATEGORY_LABELS[cat] || '其他', items: [] }
      out.push(cur)
    }
    cur.items.push(a)
  }
  return out
}

const modules = ref([])
const curCode = ref('')
const loadErr = ref('')
const saving = ref(false)
const curModule = computed(() => modules.value.find((m) => m.moduleCode === curCode.value) || null)

const moduleForm = reactive({ open: false, editing: false, moduleCode: '', name: '', sortOrder: 0, status: 1 })
const menuForm = reactive({ open: false, id: null, resourceCode: '', name: '', status: 1 })
const actionForm = reactive({ open: false, editing: false, id: null, resourceId: null, code: '', name: '', category: 'other', scopeRequired: 0, viewLike: 0, status: 1 })

const errMsg = (e) => e?.response?.data?.message || e?.message || '操作失败'

async function load() {
  loadErr.value = ''
  try {
    const res = await getPermMetaOverview()
    modules.value = res.data || []
    if (modules.value.length && !modules.value.some((m) => m.moduleCode === curCode.value)) {
      curCode.value = modules.value[0].moduleCode
    }
  } catch (e) {
    loadErr.value = errMsg(e)
  }
}

function openModuleForm(m) {
  moduleForm.open = true
  moduleForm.editing = !!m
  moduleForm.moduleCode = m?.moduleCode || ''
  moduleForm.name = m?.name || ''
  moduleForm.sortOrder = m?.sortOrder ?? 0
  moduleForm.status = m?.status ?? 1
}
async function saveModule() {
  if (saving.value) return
  saving.value = true
  try {
    const payload = { moduleCode: moduleForm.moduleCode, name: moduleForm.name, sortOrder: moduleForm.sortOrder, status: moduleForm.status }
    if (moduleForm.editing) await updatePermMetaModule(moduleForm.moduleCode, payload)
    else await createPermMetaModule(payload)
    ElMessage.success('已保存')
    curCode.value = moduleForm.moduleCode
    moduleForm.open = false
    await load()
    window.dispatchEvent(new Event('perm-meta-changed'))
  } catch (e) { ElMessage.error(errMsg(e)) } finally { saving.value = false }
}
async function removeModule(m) {
  try {
    await ElMessageBox.confirm(`删除模块「${m.name}」（${m.moduleCode}）？模块下还有菜单时会被拒绝。`, '删除模块', { type: 'warning' })
  } catch { return }
  try {
    await deletePermMetaModule(m.moduleCode)
    ElMessage.success('已删除')
    if (curCode.value === m.moduleCode) curCode.value = ''
    await load()
    window.dispatchEvent(new Event('perm-meta-changed'))
  } catch (e) { ElMessage.error(errMsg(e)) }
}

function openMenuForm(menu) {
  menuForm.open = true
  menuForm.id = menu ? menu.id : null
  menuForm.resourceCode = menu?.resourceCode || ''
  menuForm.name = menu?.name || ''
  menuForm.status = menu?.status ?? 1
}
async function saveMenu() {
  if (saving.value || !curModule.value) return
  saving.value = true
  try {
    if (menuForm.id === null) {
      await createPermMetaMenu({ moduleCode: curModule.value.moduleCode, resourceCode: menuForm.resourceCode, name: menuForm.name, status: menuForm.status })
    } else {
      await updatePermMetaMenu(menuForm.id, { name: menuForm.name, status: menuForm.status })
    }
    ElMessage.success('已保存')
    menuForm.open = false
    await load()
    window.dispatchEvent(new Event('perm-meta-changed'))
  } catch (e) { ElMessage.error(errMsg(e)) } finally { saving.value = false }
}
async function removeMenu(menu) {
  try {
    await ElMessageBox.confirm(`删除菜单「${menu.name}」（${menu.resourceCode}）？菜单下还有动作项时会被拒绝。`, '删除菜单', { type: 'warning' })
  } catch { return }
  try {
    await deletePermMetaMenu(menu.id)
    ElMessage.success('已删除')
    await load()
    window.dispatchEvent(new Event('perm-meta-changed'))
  } catch (e) { ElMessage.error(errMsg(e)) }
}

function openActionForm(menu, a) {
  actionForm.open = true
  actionForm.editing = !!a
  actionForm.id = a?.id ?? null
  actionForm.resourceId = menu.id
  actionForm.code = a?.code || ''
  actionForm.name = a?.name || ''
  actionForm.category = a?.category || guessCategory(a?.code || '')
  actionForm.scopeRequired = a?.scopeRequired ? 1 : 0
  actionForm.viewLike = a?.viewLike ? 1 : 0
  actionForm.status = a?.status ?? 1
}
async function saveAction() {
  if (saving.value) return
  saving.value = true
  try {
    if (actionForm.editing) {
      await updatePermMetaAction(actionForm.id, {
        name: actionForm.name, category: actionForm.category,
        viewLike: actionForm.viewLike, status: actionForm.status
      })
    } else {
      await createPermMetaAction({
        resourceId: actionForm.resourceId, code: actionForm.code, name: actionForm.name, category: actionForm.category,
        scopeRequired: actionForm.scopeRequired, viewLike: actionForm.viewLike, status: actionForm.status
      })
    }
    ElMessage.success('已保存')
    actionForm.open = false
    await load()
    window.dispatchEvent(new Event('perm-meta-changed'))
  } catch (e) { ElMessage.error(errMsg(e)) } finally { saving.value = false }
}
async function removeAction(a) {
  try {
    await ElMessageBox.confirm(`删除动作项「${a.name}」（${a.code}）？已被授予/配置范围的动作项会被拒绝。`, '删除动作项', { type: 'warning' })
  } catch { return }
  try {
    await deletePermMetaAction(a.id)
    ElMessage.success('已删除')
    await load()
    window.dispatchEvent(new Event('perm-meta-changed'))
  } catch (e) { ElMessage.error(errMsg(e)) }
}

onMounted(load)
</script>

<style scoped>
.pmm-hint { font-size: 12px; color: #909399; margin-bottom: 10px; line-height: 1.6; }
.pmm-err { color: #c45656; font-size: 13px; margin-bottom: 8px; }
.pmm-empty { color: #909399; padding: 14px 6px; font-size: 13px; }
.pmm-empty-sm { padding: 6px 10px; }
.pmm-body { display: flex; gap: 14px; }
.pmm-mods { width: 180px; flex: none; display: flex; flex-direction: column; gap: 4px; }
.pmm-mod { display: flex; align-items: center; gap: 6px; padding: 7px 9px; border: 1px solid #e4e7ed; border-radius: 6px; background: #fff; cursor: pointer; font-size: 13px; text-align: left; }
.pmm-mod.active { border-color: #409eff; color: #409eff; background: #ecf5ff; }
.pmm-mod-name { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.pmm-mod-code { font-size: 11px; color: #909399; }
.pmm-detail { flex: 1; min-width: 0; }
.pmm-head, .pmm-menu-head { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; padding: 6px 4px; }
.pmm-head { border-bottom: 1px solid #ebeef5; margin-bottom: 8px; }
.pmm-title { font-size: 15px; }
.pmm-menu { border: 1px solid #ebeef5; border-radius: 8px; padding: 8px 10px; margin-bottom: 10px; }
.pmm-menu-head { background: #f7f9fc; border-radius: 6px; margin-bottom: 4px; }
.pmm-code { font-size: 12px; color: #909399; }
.pmm-meta { font-size: 12px; color: #909399; }
.pmm-actions { margin-left: auto; display: flex; gap: 4px; }
.pmm-cat { font-size: 12px; font-weight: 600; color: #909399; margin: 8px 0 2px 4px; }
.pmm-row { display: flex; align-items: center; gap: 10px; padding: 5px 4px; border-bottom: 1px solid #f2f3f5; font-size: 13px; flex-wrap: wrap; }
.pmm-name { min-width: 130px; }
.pmm-flag { font-size: 12px; color: #909399; }
.pmm-flag.on { color: #409eff; }
.pmm-off { font-size: 12px; color: #c45656; }
.pmm-form { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; padding: 8px; background: #f4f8ff; border: 1px dashed #a0cfff; border-radius: 6px; margin: 6px 0; }
.pmm-form-title { font-size: 13px; font-weight: 600; color: #409eff; }
.pmm-field { display: inline-flex; align-items: center; gap: 4px; font-size: 12px; color: #606266; }
</style>
