<template>
  <el-dialog v-model="dialogVisible" :title="editForm.id ? '编辑用户' : '新增用户'" width="680px" :close-on-click-modal="false">
    <el-form ref="formRef" :model="editForm" :rules="formRules" label-width="90px" class="user-form">
      <el-form-item label="所属组织">
        <el-cascader
          v-model="orgPath"
          :options="deptTree"
          :props="cascaderProps"
          placeholder="选择组织(总部 / 大区 / 办事处)"
          clearable filterable style="width:100%"
          @change="onOrgChange"
        />
        <div class="org-hint">
          <template v-if="editForm.officeId">已归属 {{ orgHintText }}</template>
          <template v-else>选到办事处层级才会归属公海池</template>
        </div>
      </el-form-item>
      <el-row :gutter="24">
        <el-col :span="12">
          <el-form-item label="账号" prop="username" v-if="!editForm.id">
            <div class="acct-hint" v-if="latestAccountHint">{{ latestAccountHint }}</div>
            <el-input v-model="editForm.username" placeholder="大区缩写+流水号" />
          </el-form-item>
          <el-form-item label="账号" v-else>
            <el-input :model-value="editForm.username" disabled />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="姓名" prop="realName">
            <el-input v-model="editForm.realName" placeholder="真实姓名" />
          </el-form-item>
        </el-col>
      </el-row>
      <el-row :gutter="24">
        <el-col :span="12">
          <el-form-item label="手机号" prop="phone">
            <el-input v-model="editForm.phone" placeholder="手机号" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <!-- 【工作流复核确认修复】挂 prop=email: useUserList 的 email 校验规则已定义但 form-item 未挂 prop 从未生效 -->
          <el-form-item label="邮箱" prop="email">
            <el-input v-model="editForm.email" placeholder="邮箱地址" />
          </el-form-item>
        </el-col>
      </el-row>
      <el-row :gutter="24">
        <el-col :span="12">
          <!-- 【WP1.1 2026-11-13 多角色并集】角色多选(动作并集+范围并集, 规格 WP1.1) -->
          <el-form-item label="角色" prop="roleIds">
            <el-select v-model="editForm.roleIds" multiple style="width:100%" placeholder="选择角色(可多选)">
              <el-option v-for="r in roles" :key="r.id" :label="r.roleName" :value="r.id" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <!-- 【PERSON-PICKER-DELTA-20261208 P4】用统一选人组件: 候选、搜索在组件里; 编辑时把正在编辑的人排除掉 -->
          <el-form-item label="直接上级">
            <PersonPicker v-model="editForm.managerId" include-self :exclude-ids="managerExcluded" placeholder="选择上级" clearable />
          </el-form-item>
        </el-col>
      </el-row>
      <!-- 【2026-08-11 岗位绑定】岗位多选(第一个为主岗位), 岗位数据范围经权限范围管理器"按岗位"配置 -->
      <!-- 【2026-11-08 审计修复】指派"携带权限规则的岗位"后端 admin-only（assignUserPositions 对非 admin
           硬校验"无权指派携带权限规则的岗位"），且岗位列表不回传规则携带信息、前端无法逐项区分——
           非 admin 一律禁改岗位（保留回显），避免可见可点但保存必 403 -->
      <el-form-item label="岗位">
        <el-select v-model="editForm.positionIds" multiple style="width:100%" :disabled="!canAssignPosition" placeholder="选择岗位(可多选, 第一个为主岗位)">
          <el-option v-for="p in allPositions" :key="p.id" :label="p.name" :value="p.id" />
        </el-select>
        <div class="org-hint" v-if="!canAssignPosition">岗位指派需要 system:user:assign 权限</div>
        <div class="org-hint" v-else>岗位数据范围请在「系统设置 → 权限管理 → 按岗位」配置</div>
      </el-form-item>
      <el-row :gutter="24">
        <el-col :span="12">
          <el-form-item label="数据范围">
            <div class="org-hint">
              额外可见范围/自定义组织已收口到「系统设置 → 权限中心 → 功能与范围 → 按人员」配置；此处仅跟随角色。
            </div>
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="状态">
            <el-switch v-model="editForm.status" :active-value="1" :inactive-value="0" active-text="正常" inactive-text="禁用" />
          </el-form-item>
        </el-col>
      </el-row>
    </el-form>
    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" @click="handleSave" :loading="saving">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed } from 'vue'
import { injectUserList } from '@/composables/useUserList'
import PersonPicker from '@/components/PersonPicker.vue'
import { useUserStore } from '@/store/user'

const {
  dialogVisible, editForm, formRules, formRef, orgPath, deptTree, cascaderProps,
  onOrgChange, orgHintText, latestAccountHint, roles, handleSave, saving,
  allPositions,
} = injectUserList()

// 【PERSON-PICKER-DELTA-20261208 P4】直接上级可以是任何人; 编辑时把正在编辑的这个人排除掉——上级不能是自己
const managerExcluded = computed(() => (editForm.id == null ? [] : [editForm.id]))

// 【2026-11-08 审计修复】岗位指派对齐后端超管门槛（携带权限规则的岗位仅 admin 可指派）
const userStore = useUserStore()
const isAdmin = computed(() => userStore.isAdmin())
const canAssignPosition = computed(() => userStore.hasPermission('system:user:assign'))
</script>

<style scoped>
.org-hint { font-size: 12px; color: var(--el-color-info); line-height: 1.5; margin-top: 2px; }
.acct-hint { font-size: 12px; color: var(--el-color-success); margin-bottom: 6px }
.user-form :deep(.el-form-item) { margin-bottom: 18px }
</style>
