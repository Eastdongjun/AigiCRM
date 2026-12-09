<template>
  <div class="position-manage">
    <div class="page-header">
      <h2>岗位管理</h2>
      <el-button v-if="canAddPosition" type="primary" :icon="Plus" @click="openDialog()">新增岗位</el-button>
    </div>

    <el-card shadow="never">
      <el-table :data="positions" stripe border>
        <el-table-column prop="name" label="岗位名称" width="180" />
        <el-table-column prop="code" label="岗位编码" width="150" />
        <el-table-column prop="description" label="描述" min-width="200" show-overflow-tooltip />
        <el-table-column label="所属组织" width="150">
          <template #default="{ row }">
            {{ row.deptName || '-' }}
          </template>
        </el-table-column>
        <el-table-column label="权限规则" width="100" align="center">
          <template #default="{ row }">
            <el-tag size="small" type="warning">{{ row.ruleCount || 0 }} 条规则</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="80" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'danger'" size="small">
              {{ row.status === 1 ? '启用' : '禁用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="sort" label="排序" width="80" align="center" />
        <el-table-column label="操作" width="200" align="center">
          <template #default="{ row }">
            <el-button v-if="canEditPosition" link type="primary" size="small" @click="openDialog(row)">编辑</el-button>
            <!-- 【2026-11-08 审计修复】岗位规则保存后端 admin-only（SysPositionController updateRules:
                 system:position:edit 之外再硬校验 isAdmin, "仅系统管理员可修改岗位权限规则"）——
                 非 admin 持 system:position:edit 时按钮可见但保存必 403, 显隐对齐为超管可见 -->
            <span class="org-hint">规则请在权限中心配置</span>
            <el-button v-if="canDeletePosition" link type="danger" size="small" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <!-- 编辑对话框 -->
    <el-dialog v-model="dialogVisible" :title="editForm.id ? '编辑岗位' : '新增岗位'" width="500px">
<!-- 【UI 整改 2026-10-08】字段级校验：:rules + required 星标，报错落在字段下方 -->
      <el-form ref="formRef" :model="editForm" :rules="formRules" label-width="90px">
        <el-form-item label="岗位名称" prop="name">
          <el-input v-model="editForm.name" placeholder="如：华东大区经理" maxlength="50" />
        </el-form-item>
        <el-form-item label="岗位编码" prop="code">
          <el-input v-model="editForm.code" :disabled="!!editForm.id" placeholder="如：east_manager" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="editForm.description" type="textarea" :rows="2" placeholder="岗位职责说明" />
        </el-form-item>
        <el-form-item label="所属组织">
          <!-- 【2026-12-10】组织树下拉改用 OrgTreeSelect: 节点键在组件里定了, 编辑时下拉会展开并高亮已选组织 -->
          <OrgTreeSelect
            v-model="editForm.orgId"
            :data="orgOptions"
            placeholder="选择组织（可选）"
            style="width:100%"
          />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="editForm.sort" :min="0" />
        </el-form-item>
        <el-form-item label="状态">
          <el-switch v-model="editForm.status" :active-value="1" :inactive-value="0" active-text="启用" inactive-text="禁用" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="handleSave">保存</el-button>
      </template>
    </el-dialog>

  </div>
</template>

<script setup>
import { ref, reactive, onMounted, computed, nextTick } from 'vue'
import { Plus } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { confirmAction } from '@/utils/confirm'
import OrgTreeSelect from '@/components/OrgTreeSelect.vue'
import { getPositionList, createPosition, updatePosition, deletePosition, getRuleList, getPositionRules, updatePositionRules, getDeptTree } from '@/api/system'
import { useUserStore } from '@/store/user'

const userStore = useUserStore()
const canAddPosition = computed(() => userStore.hasPermission('system:position:add'))
const canEditPosition = computed(() => userStore.hasPermission('system:position:edit'))
const canDeletePosition = computed(() => userStore.hasPermission('system:position:delete'))
// 【2026-11-08 审计修复】岗位规则保存（updateRules）后端 admin-only，"规则"入口按钮按超管显隐
const isAdmin = computed(() => userStore.isAdmin())

const positions = ref([])
const allRules = ref([])
const orgOptions = ref([])
const dialogVisible = ref(false)
const ruleDialogVisible = ref(false)
const checkedRuleIds = ref([])
const currentPosition = ref(null)

const editForm = reactive({
  id: null, name: '', code: '', description: '',
  orgId: null, sort: 0, status: 1
})
// 【UI 整改 2026-10-08】名称类必填字段级校验（与 customer 表单同规范）
const formRef = ref(null)
const formRules = {
  name: [{ required: true, message: '请输入岗位名称', trigger: 'blur' }],
  code: [
    { required: true, message: '请输入岗位编码', trigger: 'blur' },
    { pattern: /^[a-zA-Z][a-zA-Z0-9_]*$/, message: '编码须为字母开头的字母/数字/下划线', trigger: 'blur' },
  ],
}

/** 规则类型标签 */
const ruleTypeMap = {
  column_filter:  { label: '字段过滤', tag: 'primary' },
  org_filter:     { label: '组织过滤', tag: 'success' },
  field_visible:  { label: '字段可见', tag: 'warning' },
  action_control: { label: '操作控制', tag: 'danger' },
  time_range:     { label: '时间范围', tag: 'info' }
}
const ruleTypeLabel = (type) => ruleTypeMap[type]?.label || type
const ruleTypeTag = (type) => ruleTypeMap[type]?.tag || 'info'

const loadData = async () => {
  try {
    const res = await getPositionList()
    positions.value = res.data || []
  } catch (e) {}
}

const loadRules = async () => {
  try {
    const res = await getRuleList()
    allRules.value = res.data || []
  } catch (e) {}
}

const loadOrgs = async () => {
  try {
    const res = await getDeptTree()
    orgOptions.value = res.data || []
  } catch (e) {}
}

const openDialog = (row) => {
  if (row) {
    Object.assign(editForm, {
      id: row.id, name: row.name, code: row.code,
      description: row.description || '', orgId: row.orgId,
      sort: row.sort || 0, status: row.status
    })
  } else {
    Object.assign(editForm, {
      id: null, name: '', code: '', description: '',
      orgId: null, sort: 0, status: 1
    })
  }
  dialogVisible.value = true
  // 打开弹窗清掉上一次校验残留的红字
  nextTick(() => formRef.value?.clearValidate())
}

const handleSave = async () => {
  // 【UI 整改 2026-10-08】先走字段级校验，报错定位到字段
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  try {
    if (editForm.id) {
      await updatePosition(editForm.id, editForm)
    } else {
      await createPosition(editForm)
    }
    ElMessage.success('保存成功')
    dialogVisible.value = false
    loadData()
  } catch (e) {
    ElMessage.error('保存失败')
  }
}

const handleDelete = async (row) => {
  try {
    // 【UI 整改 2026-10-08】删除类确认走 confirmAction：红色确认钮 + 取消左置
    await confirmAction(`确定删除岗位「${row.name}」？删除后不可恢复。`, '删除确认', { confirmText: '删除' })
    await deletePosition(row.id)
    ElMessage.success('删除成功')
    loadData()
  } catch (e) {}
}

const openRuleDialog = async (row) => {
  currentPosition.value = row
  try {
    const res = await getPositionRules(row.id)
    checkedRuleIds.value = (res.data || []).map(r => r.ruleId || r.id)
  } catch (e) {
    checkedRuleIds.value = []
  }
  ruleDialogVisible.value = true
}

const handleSaveRules = async () => {
  try {
    await updatePositionRules(currentPosition.value.id, checkedRuleIds.value)
    ElMessage.success('规则保存成功')
    ruleDialogVisible.value = false
    loadData()
  } catch (e) {
    ElMessage.error('规则保存失败')
  }
}

onMounted(() => {
  loadData()
  loadRules()
  loadOrgs()
})
</script>

<style scoped>
.page-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px; }
.page-header h2 { font-size: 20px; }
.rule-item { padding: 8px 12px; border: 1px solid #e5e5e5; border-radius: var(--radius-sm); }
.rule-item:hover { background: #f5f7fa; }
</style>
