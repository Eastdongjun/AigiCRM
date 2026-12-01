<template>
  <div class="role-manage">
    <div class="page-header">
      <h2>角色管理</h2>
      <el-button v-if="canAddRole" type="primary" :icon="Plus" @click="openDialog()">新增角色</el-button>
    </div>

    <el-card shadow="never">
      <el-table :data="roles" stripe border>
        <el-table-column prop="roleName" label="角色名称" width="150" />
        <el-table-column prop="roleCode" label="角色编码" width="150" />
        <el-table-column prop="description" label="描述" min-width="150" />
        <el-table-column label="兜底档位" width="150" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="scopeTagType(row.dataScope)">
              {{ userStore.scopeLabelOf(row.dataScope) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="sortOrder" label="排序" width="80" align="center" />
        <el-table-column label="状态" width="80" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'danger'" size="small">
              {{ row.status === 1 ? '正常' : '禁用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="160" align="center">
          <template #default="{ row }">
            <el-button v-if="canEditRole" link type="primary" size="small" @click="openDialog(row)">编辑</el-button>
            <el-button v-if="canEditRole" link type="primary" size="small" @click="openPermDialog(row)">权限</el-button>
            <el-button v-if="canDeleteRole" link type="danger" size="small" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <!-- 提示：角色管理=基本信息 + 自定义组织的组织集合；菜单勾选与按权限码的数据范围唯一可写入口是「权限中心」 -->
    <el-dialog v-model="dialogVisible" :title="editForm.id ? '编辑角色' : '新增角色'" width="600px">
<!-- 【UI 整改 2026-10-08】字段级校验：:rules + required 星标，报错落在字段下方，替代保存时静默失败 -->
      <el-form ref="formRef" :model="editForm" :rules="formRules" label-width="110px">
        <el-divider content-position="left">基本信息</el-divider>
        <el-form-item label="角色名称" prop="roleName">
          <el-input v-model="editForm.roleName" placeholder="如：大区经理" maxlength="20" show-word-limit />
        </el-form-item>
        <el-form-item label="角色编码" prop="roleCode">
          <el-input v-model="editForm.roleCode" :disabled="!!editForm.id" placeholder="英文标识，如：area_manager" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="editForm.description" type="textarea" :rows="2" placeholder="角色职责说明" />
        </el-form-item>

        <el-divider content-position="left">数据权限</el-divider>
        <!-- 【PERM-SCOPE-DELTA-20261202】"整角色一档"下拉下线: 每个权限码的范围在权限中心单独配, sys_role.data_scope
             只剩兜底语义(对权限中心未配置的权限码生效), 故这里只读展示 + 跳转; 档位文案取后端单一源 -->
        <el-form-item label="兜底档位">
          <div class="scope-readonly">
            <el-tag v-if="editForm.dataScope" size="small" :type="scopeTagType(editForm.dataScope)">
              {{ userStore.scopeLabelOf(editForm.dataScope) }}
            </el-tag>
            <el-tag v-else size="small" type="info">系统默认：{{ userStore.scopeLabelOf(userStore.scopeDefault) }}</el-tag>
            <el-button link type="primary" @click="goPermCenterFromEdit">去权限中心配置</el-button>
          </div>
          <div class="form-tip">
            每个权限码的范围在「权限中心 → 功能与范围」单独配置（保存即生效）；这里只显示未单独配置时的兜底档位，不再整角色设一档。
          </div>
        </el-form-item>

        <!-- 自定义组织 → 组织矩阵: 仅兜底档位为"自定义组织"的角色保留可写(后端只对这类角色落 sys_role_org);
             组织选择器迁入权限中心后下线(PERM-SCOPE-DELTA-20261202 切片 D) -->
        <template v-if="isOrgSelectableTier(editForm.dataScope)">
          <el-divider content-position="left">自定义组织的组织集合</el-divider>
          <el-alert type="info" :closable="false" style="margin-bottom:12px">
            勾选该角色可访问的组织，勾选即包含其全部下级组织。
          </el-alert>
          <div class="org-matrix">
            <div v-for="org in flatOrgs" :key="org.id" class="org-matrix-row">
              <el-checkbox
                :model-value="orgMatrix[org.id] !== undefined"
                @change="(checked) => toggleOrg(org.id, checked)">
                <span :style="{ paddingLeft: (org._level || 0) * 16 + 'px' }">{{ org.deptName }}</span>
              </el-checkbox>
            </div>
          </div>
        </template>

        <el-form-item label="归属组织">
          <el-select v-model="editForm.orgId" style="width:100%" clearable placeholder="留空=全局角色，不限组织">
            <el-option v-for="org in flatOrgs" :key="org.id" :label="org.deptName" :value="org.id" />
          </el-select>
          <div class="form-tip">选择后该角色只在指定组织范围内可用；留空则全局通用</div>
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="editForm.sortOrder" :min="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="handleSave" :loading="saving">保存</el-button>
      </template>
    </el-dialog>

    <!-- 权限分配对话框(2026-11-03 权限中心收口: 改只读展示 + 跳转, 可写入口唯一=权限中心) -->
    <el-dialog v-model="permDialogVisible" title="权限分配（只读）" width="500px">
      <el-alert type="info" :closable="false" style="margin-bottom:12px"
                title="功能勾选已收口至「权限中心」（系统设置内页签）"
                description="勾选/取消权限请前往 系统设置 → 权限中心 → 功能与范围（保存即生效）；此处仅查看该角色当前绑定的权限码。" />
      <el-tree
        :data="menuTree"
        :props="{ label: 'menuName', children: 'children' }"
        node-key="id"
        default-expand-all
        :default-checked-keys="checkedMenuIds"
      />
      <template #footer>
        <el-button @click="permDialogVisible = false">关闭</el-button>
        <el-button type="primary" @click="goPermCenter">去权限中心配置</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted, computed, nextTick } from 'vue'
import { useRouter } from 'vue-router'

const router = useRouter()
import { Plus } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { confirmAction } from '@/utils/confirm'
import { getRoleList, getRole, createRole, updateRole, deleteRole, getMenuTree, getDeptTree, getRoleOrgs } from '@/api/system'
import { useUserStore } from '@/store/user'
import { usePermissionData } from '@/composables/usePermissionData'

const userStore = useUserStore()
const { activeTab } = usePermissionData()
const canAddRole = computed(() => userStore.hasPermission('system:role:add'))
const canEditRole = computed(() => userStore.hasPermission('system:role:edit'))
const canDeleteRole = computed(() => userStore.hasPermission('system:role:delete'))

const roles = ref([])
const menuTree = ref([])
const orgTree = ref([])
const flatOrgs = ref([])
const dialogVisible = ref(false)
const permDialogVisible = ref(false)
const checkedMenuIds = ref([])
const currentRoleId = ref(null)
const saving = ref(false)

/** 组织矩阵: { [orgId]: 1 }  勾选的组织（含下级）
 *  【P1 2026-10-04 契约对齐】后端 saveRoleOrgs 对每个 org 固定写 include_children=1
 *  (SysRoleService.java:356)、GET /system/roles/{id}/orgs 只回 List<Long> 组织ID，
 *  "每组织是否含下级"无任何持久化/回显通道，故移除原"包含下级"勾选，勾选即含下级。
 */
const orgMatrix = reactive({})

// 新建角色不带 dataScope: 由后端/库默认(与后端 DataScopeType 默认档一致, 前端不写死档位码)
const editForm = reactive({ id: null, roleName: '', roleCode: '', description: '', dataScope: null, orgId: null, sortOrder: 0 })
// 【UI 整改 2026-10-08】名称类必填字段级校验（与 customer 表单同规范）
const formRef = ref(null)
const formRules = {
  roleName: [{ required: true, message: '请输入角色名称', trigger: 'blur' }],
  roleCode: [
    { required: true, message: '请输入角色编码', trigger: 'blur' },
    { pattern: /^[a-zA-Z][a-zA-Z0-9_]*$/, message: '编码须为字母开头的字母/数字/下划线', trigger: 'blur' },
  ],
}

/** 档位标签颜色纯展示: 最宽档(清单首位)红色提醒、可选"按组织"锚点的橙、按人锚点的灰; 清单来自后端, 不写档位码 */
const scopeTagType = (code) => {
  const tiers = userStore.scopeTiers || []
  const idx = tiers.findIndex(t => t.value === code)
  if (idx < 0) return 'info'
  if (idx === 0) return 'danger'
  return tiers[idx].anchorOptional ? 'warning' : 'info'
}
/** 该档位是否需要勾选组织(自定义组织)——取后端档位元数据, 前端不认档位码 */
const isOrgSelectableTier = (code) => userStore.scopeTierOf(code)?.orgSelectable === true

const loadData = async () => {
  try {
    const res = await getRoleList()
    roles.value = res.data || []
  } catch (e) {}
}

/** 加载组织树 */
const loadOrgs = async () => {
  try {
    const res = await getDeptTree()
    flattenOrg(res.data || [], 0)
  } catch (e) {}
}

/** 递归拍平组织树，添加 _level */
const flattenOrg = (nodes, level) => {
  for (const node of nodes) {
    node._level = level
    flatOrgs.value.push(node)
    if (node.children && node.children.length) {
      flattenOrg(node.children, level + 1)
    }
  }
}

const toggleOrg = (orgId, checked) => {
  if (checked) {
    orgMatrix[orgId] = 1 // 后端保存时固定 include_children=1（含下级）
  } else {
    delete orgMatrix[orgId]
  }
}

const openDialog = async (row) => {
  if (row) {
    Object.assign(editForm, row)
    // 兜底档位为"自定义组织"时加载已配置的组织矩阵
    if (isOrgSelectableTier(row.dataScope)) {
      // 先清空旧状态再加载：加载失败时不携带上一会话的残留勾选（所见即所存）
      Object.keys(orgMatrix).forEach(k => delete orgMatrix[k])
      try {
        // 【P1 2026-10-04 契约对齐】GET /system/roles/{id}/orgs 返回 List<Long> 组织ID（非对象数组），
        // 旧代码按 o.orgId 取值恒 undefined 导致编辑回显勾选全部丢失
        const res = await getRoleOrgs(row.id)
        const orgIds = res.data || []
        orgIds.forEach(id => { orgMatrix[id] = 1 })
      } catch (e) {}
    }
  } else {
    Object.assign(editForm, { id: null, roleName: '', roleCode: '', description: '', dataScope: null, orgId: null, sortOrder: 0 })
    Object.keys(orgMatrix).forEach(k => delete orgMatrix[k])
  }
  dialogVisible.value = true
  // 打开弹窗清掉上一次校验残留的红字
  nextTick(() => formRef.value?.clearValidate())
}

const handleSave = async () => {
  // 【UI 整改 2026-10-08】先走字段级校验，报错定位到字段
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    // 【P1 2026-10-04 组织矩阵静默丢失修复】后端 POST/PUT /system/roles 请求体支持 orgIds(List<Long>)，
    // create/update 内部同事务调用 saveRoleOrgs(SysRoleService.java:127/174)。
    // 旧链路有两个断点：
    //   1) 新增时 createRole 返回 Result<Void> 无新 id（SysRoleController.java:50），editForm.id 恒 null，
    //      后续 updateRoleOrgs 永不执行，勾选的组织静默丢失还提示"保存成功"；
    //   2) 编辑时单独调 updateRoleOrgs 传 [{orgId,includeChildren}]，与后端 List<Long> 契约不符必 400，
    //      且 update 先清空 role_org 再补写为两步非原子。
    // 现统一走请求体 orgIds 一次落库；非 custom 传空数组（后端 saveRoleOrgs 对非 custom 清空后直接返回）。
    const payload = { ...editForm, orgIds: Object.keys(orgMatrix).map(Number) }
    if (editForm.id) {
      await updateRole(editForm.id, payload)
    } else {
      await createRole(payload)
    }
    ElMessage.success('保存成功')
    dialogVisible.value = false
    loadData()
  } catch (e) {
    ElMessage.error('保存失败')
  } finally {
    saving.value = false
  }
}

const handleDelete = async (row) => {
  try {
    // 【UI 整改 2026-10-08】删除类确认走 confirmAction：红色确认钮 + 取消左置
    await confirmAction(`确定删除角色「${row.roleName}」？删除后不可恢复。`, '删除确认', { confirmText: '删除' })
    await deleteRole(row.id)
    ElMessage.success('删除成功')
    loadData()
  } catch (e) {}
}

// 【2026-11-03 权限中心收口】弹窗改只读: 只回显该角色当前绑定, 不再提供可写树
const openPermDialog = async (row) => {
  currentRoleId.value = row.id
  try {
    const res = await getRole(row.id)
    checkedMenuIds.value = res.data?.menuIds || []
  } catch (e) {}
  try {
    const res = await getMenuTree()
    menuTree.value = res.data || []
  } catch (e) {}
  permDialogVisible.value = true
}

// 跳权限中心功能与范围页签(唯一可写入口; 可写勾选链=矩阵 togglePerm → PUT /system/roles)
// 【2026-11-05 用户令"权限中心收敛到系统设置里面"】独立菜单已删(V2026.11.05.1),
// 改跳 系统设置(/system/config) 的「权限中心」页签: activeTab 为模块级单例, 置值后跳转即落在该页签
const goPermCenter = () => {
  permDialogVisible.value = false
  activeTab.value = 'permCenter'
  router.push('/system/config')
}

// 编辑弹窗里的"去权限中心配置": 关掉编辑弹窗(未保存的修改不落库)再跳
const goPermCenterFromEdit = () => {
  dialogVisible.value = false
  goPermCenter()
}

onMounted(() => {
  loadData()
  loadOrgs()
})
</script>

<style scoped>
.page-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px; }
.page-header h2 { font-size: 20px; }
.form-tip { font-size: 12px; color: var(--el-color-info); margin-top: 4px; line-height: 1.6; }
.scope-readonly { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.org-matrix { max-height: 320px; overflow-y: auto; border: 1px solid #e5e5e5; border-radius: var(--radius-sm); padding: 8px; }
.org-matrix-row { display: flex; align-items: center; padding: 4px 0; }
.org-matrix-row:hover { background: #f5f7fa; }
</style>
