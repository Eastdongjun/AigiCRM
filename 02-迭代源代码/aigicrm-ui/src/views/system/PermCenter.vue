<template>
  <!-- 【2026-11-10 用户令"整个权限中心UI好好设计"】主页骨架 v3: 头部条 + 左侧分组域导航 + 各域自带头部的内容区。
       与系统设置外壳(config.vue cfg-hero/cfg-nav)同一设计语言, 层级低一档(浅色头部替代深蓝hero):
       ①"专项权限"杂货铺拆解——激励授权/公海池/文件权限 升为一等域, 与 功能与范围 同级并列;
       ②弃两级 chip(顶级页签+子分段), 单层域导航零迷路; ③每域 pane 头部(标题+一句话+域动作)自描述;
       ④核对与审计分组(生效预览/变更审计)与配置分组分离。功能零增减, 六域与原内容一一对应;
       embedded 仅为兼容入参保留(全系统只有 系统设置 一处消费; 保存即生效口径常驻头部条)。 -->
  <div class="perm-center">
    <!-- 头部条: 标题 + 唯一入口口径(浅色, 不与外层深蓝 hero 抢层级) -->
    <div class="pc-head">
      <div>
        <h3 class="pc-title">权限中心</h3>
        <p class="pc-sub">功能授权 · 专项授权 · 核对审计 —— 全系统权限唯一配置入口 · 保存即生效（用户刷新页面即可见）</p>
      </div>
    </div>

    <div class="pc-body">
      <!-- 左侧分组域导航(cfg-nav 同语言: 分组 caption + pill 条目) -->
      <aside class="pc-nav">
        <div class="pc-nav-caption">授权配置</div>
        <!-- 【T6 2026-11-12】配置域 pane 按后端接口码门控: 勾了接口码才能看到/使用对应配置面
             (此前只勾 sea:config:view/file:acl:manage/system:menu:view 的用户 pane 打开即 403/空) -->
        <button v-if="canScopePane" class="pc-nav-item" :class="{ active: activePane === 'scope' }" @click="activePane = 'scope'">
          <el-icon><Grid /></el-icon>功能与范围
        </button>
        <button v-if="canMetaPane" class="pc-nav-item" :class="{ active: activePane === 'meta' }" @click="activePane = 'meta'">
          <el-icon><Files /></el-icon>权限目录
        </button>
        <button v-if="canPositionPane" class="pc-nav-item" :class="{ active: activePane === 'position' }" @click="activePane = 'position'">
          <el-icon><Setting /></el-icon>岗位规则
        </button>
        <button class="pc-nav-item" :class="{ active: activePane === 'incentive' }" @click="activePane = 'incentive'">
          <el-icon><Medal /></el-icon>激励授权
        </button>
        <button v-if="canSeaPane" class="pc-nav-item" :class="{ active: activePane === 'sea' }" @click="activePane = 'sea'">
          <el-icon><Location /></el-icon>公海池
        </button>
        <button v-if="canFilePane" class="pc-nav-item" :class="{ active: activePane === 'file' }" @click="activePane = 'file'">
          <el-icon><FolderOpened /></el-icon>文件权限
        </button>
        <div class="pc-nav-caption">核对与审计</div>
        <button class="pc-nav-item" :class="{ active: activePane === 'preview' }" @click="activePane = 'preview'">
          <el-icon><View /></el-icon>生效预览
        </button>
        <button class="pc-nav-item" :class="{ active: activePane === 'audit' }" @click="activePane = 'audit'">
          <el-icon><Notebook /></el-icon>变更审计
        </button>
      </aside>

      <!-- 内容区: 每域 pane 头部(标题+一句话)自描述; visited-once 惰性挂载(同 config 语义) -->
      <div class="pc-content">
        <div v-if="paneVisited.has('scope')" v-show="activePane === 'scope'">
          <div class="pc-pane-head">
            <div>
              <div class="pc-pane-title">功能与范围</div>
              <div class="pc-pane-hint">角色 × 功能开关 × 数据范围（客户 / 激励 / 学分 / 公海 / 统计…）—— 权限矩阵唯一写入口</div>
            </div>
          </div>
          <!-- 【一期 2026-11-17】锁定行的"去专项面板"直达: 子页签 emit → 切左侧导航 pane -->
          <PermGrantTree @goto-panel="activePane = $event" />
        </div>

        <!-- 【PERM-CENTER-UNIFY-DELTA-20261228】权限目录元数据 CRUD：模块 → 菜单(资源) → 动作项（权限码）本身的新增/编辑/删除 -->
        <div v-if="paneVisited.has('meta')" v-show="activePane === 'meta'">
          <div class="pc-pane-head">
            <div>
              <div class="pc-pane-title">权限目录</div>
              <div class="pc-pane-hint">模块 → 菜单 → 动作项（权限码）本身的新增 / 编辑 / 删除；「带数据范围」的动作项在「功能与范围」树里可选 11 档数据范围</div>
            </div>
          </div>
          <PermMetaManager />
        </div>

        <div v-if="paneVisited.has('position')" v-show="activePane === 'position'">
          <div class="pc-pane-head">
            <div>
              <div class="pc-pane-title">岗位规则</div>
              <div class="pc-pane-hint">岗位 × 规则绑定 · 勾选即授予、取消即收回 · 权限中心唯一写入口</div>
            </div>
          </div>
          <PositionRulePanel />
        </div>

        <div v-if="paneVisited.has('incentive')" v-show="activePane === 'incentive'">
          <div class="pc-pane-head">
            <div>
              <div class="pc-pane-title">激励专项授权</div>
              <div class="pc-pane-hint">查看分享 / 查看全部 / 编辑他人 / 删除他人 · 支持按角色批量（如"全员互看"= 勾三个角色）</div>
            </div>
            <el-button v-if="canGrant" type="primary" size="small" @click="openPermDialog">添加授权</el-button>
          </div>
          <el-table :data="permList" size="small" style="width:100%">
            <el-table-column prop="realName" label="人员" min-width="140">
              <template #default="scope">
                {{ scope?.row?.realName }} <span class="pc-muted">({{ scope?.row?.username }})</span>
                <span class="pc-muted"> · {{ scope?.row?.officeName || '—' }}</span>
              </template>
            </el-table-column>
            <el-table-column label="专项权限" min-width="220">
              <template #default="scope">
                <el-tag v-if="scope?.row?.canViewShared" size="small" type="info" class="pc-pill">已分享</el-tag>
                <el-tag v-if="scope?.row?.canViewAll" size="small" type="success" class="pc-pill">全部</el-tag>
                <el-tag v-if="scope?.row?.canEdit" size="small" type="warning" class="pc-pill">编辑</el-tag>
                <el-tag v-if="scope?.row?.canDelete" size="small" type="danger" class="pc-pill">删除</el-tag>
                <span v-if="!scope?.row?.canViewShared && !scope?.row?.canViewAll && !scope?.row?.canEdit && !scope?.row?.canDelete" class="pc-muted">仅本人</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="80" align="center">
              <template #default="scope">
                <el-button v-if="canGrant" link type="danger" size="small" @click="revokePerm(scope?.row?.id)">撤销</el-button>
              </template>
            </el-table-column>
          </el-table>
          <el-empty v-if="!permList.length" description="暂无授权人员，点击「添加授权」配置" :image-size="64" />
          <PermGrantDialog />
        </div>

        <div v-if="paneVisited.has('sea')" v-show="activePane === 'sea'">
          <div class="pc-pane-head">
            <div>
              <div class="pc-pane-title">公海池名单</div>
              <div class="pc-pane-hint">查看 / 编辑 / 删除 / 导入 / 捞取 · 名单可勾部门/人员/角色（勾角色=成员自动获得，换届免改）</div>
            </div>
          </div>
          <SeaConfigManager />
        </div>

        <div v-if="paneVisited.has('file')" v-show="activePane === 'file'">
          <div class="pc-pane-head">
            <div>
              <div class="pc-pane-title">文件权限</div>
              <div class="pc-pane-hint">默认=组织矩阵（全员可看 · 本部门可管 · 删仅本人，档位在「功能与范围」调）；需要给某人特别开权时在这里加——选夹 → 选人 → 点角色卡，勾选即生效、删除即收回；自己上传的本人恒可管</div>
            </div>
          </div>
          <FileSpaceDefaults :can-edit="canEdit" />
        </div>

        <div v-if="paneVisited.has('preview')" v-show="activePane === 'preview'">
          <div class="pc-pane-head">
            <div>
              <div class="pc-pane-title">生效预览</div>
              <div class="pc-pane-hint">选一个人，实时算出 TA 的全部真实权限（与真实请求同一套判定引擎）</div>
            </div>
          </div>
          <div class="pc-preview-bar">
            <el-select v-model="previewUserId" filterable remote :remote-method="searchPreviewUsers" :loading="userSearching"
                       placeholder="输入姓名 / 账号搜索" style="width:320px" @change="changePreviewUser" @focus="searchPreviewUsers('')">
              <el-option v-for="u in previewUserOptions" :key="u.id" :label="`${u.realName}（${u.username}）`" :value="u.id" />
            </el-select>
            <span class="pc-pane-hint">数字为范围口径（可见客户数不含运行时规则条件）</span>
          </div>
          <div v-if="previewLoading" v-loading="true" class="pc-preview-body" style="min-height:200px" />
          <div v-else-if="preview" class="pc-preview-body">
            <div class="pc-user-card">
              <b class="pc-user-name">{{ preview.user.realName }}</b>
              <span class="pc-muted">（{{ preview.user.username }}）</span>
              <el-tag size="small" type="info" class="pc-pill">{{ (preview.user.roleCodes || []).join(' / ') || '无角色' }}</el-tag>
              <el-tag v-if="preview.user.admin" size="small" type="danger" class="pc-pill">系统管理员(按码)</el-tag>
              <el-tag size="small" type="success" class="pc-pill">功能码 {{ (preview.permissions || []).length }} 项</el-tag>
              <!-- 【PERM-SCOPE-DELTA-20261202】范围按模块用中文展示(模块名/文案来自后端单一源): 走档位的模块=中文档位,
                   公海/激励/文件=模型短标签(后端 displayLabel), 长说明放 tooltip; 不再让人翻译裸码 -->
              <el-tooltip v-for="(label, module) in preview.user.moduleScopeLabels || {}" :key="module"
                          :content="scopeModelHintOf(module)" placement="top"
                          :disabled="!scopeModelHintOf(module)">
                <el-tag size="small" class="pc-pill" :type="preview.user.scopeModels?.[module] === 'tier' ? 'primary' : 'info'">{{ preview.user.scopeModuleLabels?.[module] || module }}：{{ label }}</el-tag>
              </el-tooltip>
            </div>
            <el-table :data="preview.scopes" size="small" border style="width:100%">
              <el-table-column prop="label" label="权限范围" min-width="150" />
              <el-table-column prop="scope" label="生效范围" min-width="150">
                <template #default="scope">
                  <span>{{ scope?.row?.scopeLabel || scope?.row?.scope }}</span>
                  <el-tooltip v-if="scope?.row?.scopeModel && scope.row.scopeModel !== 'tier'"
                              :content="preview.user.scopeModelLabels?.[scope.row.scopeModel] || ''" placement="top">
                    <el-tag size="small" type="warning" class="pc-pill">非档位</el-tag>
                  </el-tooltip>
                </template>
              </el-table-column>
              <el-table-column label="锚点" width="90">
                <template #default="scope">{{ scope?.row?.anchor == null ? '—' : (scope.row.anchor === 'ORG' ? '按组织' : '按人') }}</template>
              </el-table-column>
              <el-table-column label="可见人数" width="100">
                <template #default="scope">
                  <span v-if="scope?.row?.visibleUserCount == null" class="pc-muted">—</span>
                  <span v-else-if="scope.row.visibleUserCount === -1">全部</span>
                  <span v-else>{{ scope.row.visibleUserCount }} 人</span>
                </template>
              </el-table-column>
              <el-table-column label="可见部门" width="90">
                <template #default="scope">{{ scope?.row?.visibleDeptCount != null ? scope?.row?.visibleDeptCount + ' 个' : '—' }}</template>
              </el-table-column>
              <el-table-column label="可见客户" width="110">
                <template #default="scope">
                  <b v-if="scope?.row?.visibleCustomerCount != null" class="pc-hl">{{ scope?.row?.visibleCustomerCount }} 户</b>
                  <span v-else class="pc-muted">—</span>
                </template>
              </el-table-column>
            </el-table>
            <div class="pc-mini-sec">公海池判定</div>
            <div class="pc-chips">
              <span v-for="p in preview.seaPools" :key="p.poolId" class="pc-pool-chip">
                {{ p.poolName }}<template v-if="p.status !== 1">（禁用）</template>：
                <el-tag v-if="p.view" size="small" class="pc-pill">看</el-tag>
                <el-tag v-if="p.edit" size="small" type="warning" class="pc-pill">编</el-tag>
                <el-tag v-if="p.delete" size="small" type="danger" class="pc-pill">删</el-tag>
                <el-tag v-if="p.claim" size="small" type="success" class="pc-pill">捞</el-tag>
                <span v-if="!p.view && !p.edit && !p.delete && !p.claim" class="pc-muted">无权限</span>
              </span>
            </div>
            <div class="pc-mini-sec">四项服务专项授权</div>
            <div class="pc-chips">
              <el-tag :type="preview.incentive.canViewShared ? 'info' : 'danger'" size="small" class="pc-pill">查看分享: {{ preview.incentive.canViewShared ? '开' : '关' }}</el-tag>
              <el-tag :type="preview.incentive.canViewAll ? 'success' : 'info'" size="small" class="pc-pill">查看全部: {{ preview.incentive.canViewAll ? '开' : '关' }}</el-tag>
              <el-tag :type="preview.incentive.canEdit ? 'warning' : 'info'" size="small" class="pc-pill">编辑他人: {{ preview.incentive.canEdit ? '开' : '关' }}</el-tag>
              <el-tag :type="preview.incentive.canDelete ? 'danger' : 'info'" size="small" class="pc-pill">删除他人: {{ preview.incentive.canDelete ? '开' : '关' }}</el-tag>
            </div>
            <!-- 【T8 2026-11-12】预览补齐: 文件授权/菜单可见性/规则指纹(数据缺失容错=旧后端)
                 【DEC-020 2026-12-06】私人空间的授权行运行期不生效(后端 ineffective=true): 预览如实显示已失效 -->
            <div class="pc-mini-sec">文件授权（类型/夹例外）</div>
            <div class="pc-chips">
              <template v-if="preview.fileGrants?.length">
                <el-tag v-for="g in preview.fileGrants" :key="g.id != null ? 'g' + g.id : (g.objectType + (g.folderId ?? g.folderType) + g.subjectName)"
                        :type="g.ineffective ? 'info' : ((g.expired || String(g.effect || '').toUpperCase() === 'DENY') ? 'danger' : 'warning')" size="small" class="pc-pill">
                  {{ g.ineffective ? '⛔已失效 ' : (g.expired ? '⛔已过期 ' : '') }}{{ g.subjectName }}·{{ fileGrantTarget(g) }}·{{ fileGrantPerm(g) }}{{ fileGrantScope(g) ? '·' + fileGrantScope(g) : '' }}{{ g.expiresAt ? '·至' + String(g.expiresAt).slice(0, 10) : '' }}
                </el-tag>
              </template>
              <span v-else class="pc-muted">无文件类型/夹例外授权</span>
            </div>
            <div class="pc-mini-sec">菜单可见性（{{ preview.menuVisibility?.menuCount ?? 0 }} 项）</div>
            <div class="pc-chips">
              <template v-if="preview.menuVisibility?.menus?.length">
                <el-tag v-for="m in preview.menuVisibility.menus" :key="m.menu_name + (m.path || '')" size="small"
                        :type="m.menu_type === 2 ? 'info' : 'success'" class="pc-pill">{{ m.menu_name }}</el-tag>
              </template>
              <span v-else class="pc-muted">无可见菜单（仅按钮级权限）</span>
            </div>
            <div class="pc-mini-sec">规则引擎</div>
            <div class="pc-chips">
              <el-tag size="small" :type="(preview.ruleEngine?.boundRules ?? 0) > 0 ? 'warning' : 'info'" class="pc-pill">绑定规则: {{ preview.ruleEngine?.boundRules ?? 0 }} 条</el-tag>
              <span class="pc-muted">{{ preview.ruleEngine?.note || '规则条件不参与上方范围数字' }}</span>
            </div>
            <div v-if="preview.notCovered?.length" class="pc-mini-sec">未在预览计算（以实际页面为准）</div>
            <div v-if="preview.notCovered?.length" class="pc-chips">
              <span v-for="n in preview.notCovered" :key="n" class="pc-muted">· {{ n }}</span>
            </div>
          </div>
          <el-empty v-else description="搜索并选择一个人，实时查看 TA 的全部真实权限" :image-size="80" />
        </div>

        <div v-if="paneVisited.has('audit')" v-show="activePane === 'audit'">
          <div class="pc-pane-head">
            <div>
              <div class="pc-pane-title">变更审计</div>
              <div class="pc-pane-hint">权限相关配置的追加式流水（sys_rule_version），谁在什么时候改了什么</div>
            </div>
          </div>
          <!-- 【2026-12-12 方三 · 批 1，PAGE-SKELETON-PROTABLE-CRUDDIALOG-DELTA】表格 + 分页条换成公共写法 ProTable（服务端分页的用法）：
               多于一页才显示分页条；分页条原来的样子照旧（只有上一页 / 页码 / 下一页 / 总数，右对齐）。
               尺寸写空串 = 不指定，用组件库自己的默认尺寸（原来没写尺寸；写 default 会多出一个类，样式不变但 DOM 不一样） -->
          <ProTable :data="auditRecords" size="small" border style="width:100%" v-model:current-page="auditPage" :page-size="auditSize" :total="auditTotal"
                    :pager-visible="auditTotal > auditSize" layout="prev, pager, next, total" pager-size=""
                    pager-style="margin-top:12px;justify-content:flex-end" @current-change="loadAudit">
            <el-table-column prop="createdAt" label="时间" width="170" />
            <el-table-column prop="ruleKey" label="配置项" min-width="240">
              <template #default="scope"><code class="pc-code">{{ scope?.row?.ruleKey }}</code></template>
            </el-table-column>
            <el-table-column prop="oldValue" label="旧值" min-width="130" />
            <el-table-column prop="newValue" label="新值" min-width="130" />
            <el-table-column prop="operatorName" label="操作人" width="110" />
          </ProTable>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, watch } from 'vue'
import { Grid, Medal, Location, FolderOpened, View, Notebook, Setting, Files } from '@element-plus/icons-vue'
import PermGrantTree from './PermGrantTree.vue'
import PermMetaManager from './PermMetaManager.vue'
import PositionRulePanel from './PositionRulePanel.vue'
import SeaConfigManager from './SeaConfigManager.vue'
import PermGrantDialog from './PermGrantDialog.vue'
import FileSpaceDefaults from './FileSpaceDefaults.vue'
import ProTable from '@/components/ProTable.vue'
import { usePermissionData } from '@/composables/usePermissionData'
import { useUserStore } from '@/store/user'
import { PERMISSION_CODES } from '@/generated/permission-codes'
import { getUserList, getPermCenterPreview, getRuleVersions } from '@/api/system'
import { PICKER_PAGE_SIZE } from '@/utils/pagination'

// 【2026-11-05 用户令"权限中心收敛到系统设置里面"】embedded=true 时作为系统设置内页签挂载:
// 隐藏自带页头(避免与页签标题双重「权限中心」), 功能零变化
defineProps({ embedded: { type: Boolean, default: false } })

const userStore = useUserStore()
// 【2026-12-29 P2】文件权限面板的编辑权跟随后端写接口：file:acl:manage（原来错用 system:config:edit）
const canEdit = computed(() => userStore.hasPermission('file:acl:manage'))
// 【INCENTIVE-SECOND-GATE-DELTA-20261216】激励专项授权的「添加授权」「撤销」认自己的码(后端 /incentive/permission/grant、
// /{id} 同码)。原来认的是「系统配置编辑」——生产上销售总监持那个码, 等于可以给自己开「查看全部 + 编辑 + 删除」
const canGrant = computed(() => userStore.hasPermission(PERMISSION_CODES.INCENTIVE_GRANT_MANAGE))

// 【T6 2026-11-12】配置域 pane 按后端接口码门控(与各域接口 @PreAuthorize 同码):
// 功能与范围=权限树(system:menu:view) / 公海池(sea:config:view) / 文件权限(file:acl:manage)——
// 无码藏入口而非"可见即 403"; 403 侧由 PermissionHintService 自动按注解码生成"缺少XX请去开启"文案
const canScopePane = computed(() => userStore.hasPermission('system:menu:view'))
// 【2026-12-29 P0-3】权限目录写接口收权到 system:role:grant（仅系统管理员类授权）；无此码不给看/改入口
const canMetaPane = computed(() => userStore.hasPermission('system:role:grant'))
const canPositionPane = computed(() => userStore.hasPermission('system:position:view'))
const canSeaPane = computed(() => userStore.hasPermission('sea:config:view'))
const canFilePane = computed(() => userStore.hasPermission('file:acl:manage'))

// 【2026-11-10 骨架 v3】单层六域(scope/incentive/sea/file/preview/audit), 弃两级 chip;
// 惰性挂载: 各域首访才渲染(原 lazy 语义), 之后 v-show 保态
// 【T6】默认域回退: 无 system:menu:view 时 scope 不可用, 默认落"生效预览"(核对区不依赖配置码)
const activePane = ref(canScopePane.value ? 'scope' : 'preview')
const paneVisited = reactive(new Set([activePane.value]))
watch(activePane, (v) => { if (v) paneVisited.add(v) }, { immediate: true })

// ---- 激励专项授权(从系统设置 CategoryManager 收编, 复用共享 composable 单例) ----
const { permList, loadPermList, openPermDialog, revokePerm } = usePermissionData()
// 授权列表随域首访懒加载(不再整页 onMounted 拉全量)
watch(paneVisited, (v) => { if (v.has('incentive')) loadPermList() }, { immediate: true })

// ---- 生效预览 ----
const previewUserId = ref(null)
const previewUserOptions = ref([])
const userSearching = ref(false)
const preview = ref(null)
const previewLoading = ref(false)
// 【PERM-SCOPE-DELTA-20261202】用户卡上每个模块范围 tag 的提示: 走 11 档的说明去哪调; 公海/激励/文件说明"范围在哪配"(文案来自后端)
const scopeModelHintOf = (module) => {
  const model = preview.value?.user?.scopeModels?.[module] || 'tier'
  return model === 'tier'
    ? '按权限码配置的档位（在「功能与范围」里调整，保存即生效）'
    : (preview.value?.user?.scopeModelLabels?.[model] || '')
}

// 【2026-12-29】预览文件授权行文案：兼容旧表行(objectType/folderType/folderId/perms)与统一授权表行(effect/action/spaceType/scopeMode)
const fileGrantTarget = (g) => {
  // 统一授权表行带 action/effect 字段；旧表行按原口径（OBJECT 组 + folderType/folderId）展示
  const unified = Object.prototype.hasOwnProperty.call(g, 'action') || Object.prototype.hasOwnProperty.call(g, 'effect')
  if (unified) {
    if (g.objectType === 'FOLDER') return '文件夹'
    if (g.objectType === 'FILE') return '文件'
    if (g.objectType === 'SPACE') return `${g.spaceType || g.folderType || ''}空间`
  }
  return g.objectType === 'FOLDER' ? '文件夹' : (g.folderId ? '夹级' : `${g.folderType || ''}空间`)
}
const fileGrantPerm = (g) => {
  const perm = String(g.perms ?? g.action ?? '')
  const denied = String(g.effect || 'ALLOW').toUpperCase() === 'DENY'
  return denied && !perm.startsWith('DENY:') ? `DENY:${perm}` : perm
}
const fileGrantScope = (g) => {
  const mode = String(g.scopeMode || '').toUpperCase()
  if (mode === 'ANY') return '不限'
  if (mode === 'RELATIVE') return g.scopeLevel ? `相对:${g.scopeLevel}` : ''
  if (mode === 'EXACT') return g.scopeOrgId ? `精确组织#${g.scopeOrgId}` : ''
  if (mode === 'SUBTREE') return g.scopeOrgId ? `组织子树#${g.scopeOrgId}` : ''
  return ''
}

const searchPreviewUsers = async (query) => {  userSearching.value = true
  try {
    // 【FILTER-OPTIONS-DELTA-20261207】首屏一次取全（此前 20 条，人一多不搜索就找不到）；关键字远程搜索保留
    const res = await getUserList({ current: 1, size: PICKER_PAGE_SIZE, keyword: query || undefined })
    previewUserOptions.value = res.data?.records || []
  } catch (e) { /* 检索失败保留现有选项 */ }
  userSearching.value = false
}

const loadPreview = async () => {
  if (!previewUserId.value) { preview.value = null; return }
  previewLoading.value = true
  try {
    preview.value = (await getPermCenterPreview(previewUserId.value)).data
  } catch (e) { preview.value = null }
  previewLoading.value = false
}

// 换人=全新预览(清旧结果再拉, 避免残留上一人的判定闪现)
const changePreviewUser = () => {
  preview.value = null
  loadPreview()
}

// ---- 变更审计(sys_rule_version append-only) ----
const auditRecords = ref([])
const auditPage = ref(1)
const auditSize = 20
const auditTotal = ref(0)
const loadAudit = async () => {
  try {
    const res = await getRuleVersions({ current: auditPage.value, size: auditSize })
    auditRecords.value = (res.data?.records || []).map(r => ({
      createdAt: String(r.createdAt || r.created_at || '').replace('T', ' ').slice(0, 19),
      ruleKey: r.ruleKey || r.rule_key,
      oldValue: r.oldValue || r.old_value || '—',
      newValue: r.newValue || r.new_value || '—',
      operatorName: r.operatorName || r.operator_name || '—'
    }))
    auditTotal.value = Number(res.data?.total) || 0
  } catch (e) { auditRecords.value = [] }
}
// 审计同样随域首访懒加载
watch(paneVisited, (v) => { if (v.has('audit')) loadAudit() }, { immediate: true })
</script>

<style scoped>
.perm-center { display: flex; flex-direction: column; min-height: 0; }
/* 头部条: 浅色(层级低于外层深蓝 hero), 唯一入口口径常驻 */
.pc-head { padding: 2px 4px 12px; border-bottom: 1px solid #ebeef5; margin-bottom: 12px; }
.pc-title { margin: 0; font-size: 16px; font-weight: 700; color: #1f2d3d; }
.pc-sub { margin: 4px 0 0; font-size: 12px; color: var(--el-color-info); }

/* 卡体: 左分组域导航 + 内容区(与 config 外壳同语言, 一层白卡内嵌) */
.pc-body { background: #fff; border: 1px solid #e4e7ed; border-radius: 10px; flex: 1; min-height: 0; display: flex; overflow: hidden; }
.pc-nav { width: 168px; flex-shrink: 0; border-right: 1px solid #ebeef5; padding: 12px 10px; overflow-y: auto; }
.pc-nav-caption { font-size: 11px; color: #9aa3ad; letter-spacing: 1px; padding: 10px 12px 4px; }
.pc-nav-item { display: flex; align-items: center; gap: 8px; width: 100%; height: 38px; padding: 0 12px; margin: 3px 0; border: none; background: transparent; border-radius: 8px; font-size: 14px; color: #4b5563; cursor: pointer; transition: all .2s; text-align: left; }
.pc-nav-item:hover { color: var(--el-color-primary); background: #f5f7fa }
.pc-nav-item.active { background: var(--el-color-primary-light-9); color: var(--el-color-primary); font-weight: 600 }
.pc-nav-item .el-icon { font-size: 15px }

.pc-content { flex: 1; min-width: 0; overflow: auto; padding: 16px 20px }
/* 域 pane 头部: 标题+一句话+右侧域动作(如 添加授权) */
.pc-pane-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; padding-bottom: 10px; border-bottom: 1px solid #f0f2f5; margin-bottom: 14px; }
.pc-pane-title { font-size: 15px; font-weight: 600; color: #1f2d3d }
.pc-pane-hint { font-size: 12px; font-weight: 400; color: var(--el-color-info); margin-top: 3px }

.pc-muted { color: var(--el-color-info); font-size: 12px; }
.pc-pill { margin-right: 4px; }
.pc-preview-bar { display: flex; align-items: center; gap: 12px; margin-bottom: 14px; }
.pc-preview-body { display: flex; flex-direction: column; gap: 12px; }
.pc-user-card { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; padding: 10px 12px; background: var(--el-color-primary-light-9); border-radius: 8px; }
.pc-user-name { font-size: 15px; }
.pc-mini-sec { font-size: 13px; font-weight: 600; color: #4e5969; margin-top: 4px; }
.pc-chips { display: flex; flex-wrap: wrap; gap: 10px; }
.pc-pool-chip { font-size: 13px; color: #4e5969; }
.pc-code { background: #f4f4f5; padding: 1px 6px; border-radius: 4px; font-size: 12px; }
.pc-hl { color: var(--el-color-primary); font-size: 14px; }
</style>
