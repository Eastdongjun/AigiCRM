import { defineStore } from 'pinia'
import { getUserInfo, logout as apiLogout } from '@/api/auth'
import { getPendingCount } from '@/api/reminder'
import { getApprovalStatistics } from '@/api/approval'
import { getPublicConfig } from '@/api/system'
// 【B1 安全修复 2026-10-21】登录页共享的"记住账号/口令"键常量与清理函数
import { clearRememberedPassword } from '@/views/login/remembered-auth'
import { ROLE_CODES } from '@/utils/role-codes'

/** 【P4.3 2026-11-27】epoch 拉新单飞：WS/轮询/响应头可能同时触发，只允许一个在途。 */
let permRefreshPromise = null

export const useUserStore = defineStore('user', {
  state: () => ({
    userId: null,
    username: '',
    realName: '',
    avatar: '',
    deptName: '',
    officeName: '',
    roles: [],
    roleName: '',
    /** 角色级兜底档位码(兼容字段; 展示与筛选请读 moduleScope/moduleScopeLabel)——加载前为空, 不写死档位码 */
    dataScope: '',
    permissions: new Set(),
    /** 【PERM-SCOPE-DELTA-20261202 Q3/Q4】按权限码生效的模块级范围(后端 /auth/info 下发, 文案/模型同源):
     *  moduleScopes 模块→范围码; moduleScopeLabels 模块→中文档位(后端翻译, 含兼容档); scopeModuleLabels 模块→中文名;
     *  scopeTiers 11 档清单(value/label/description/anchorOptional/orgSelectable, 由宽到窄); scopeDefault 兜底档位码;
     *  scopeModels 模块或"模块:动作"→模型(tier/pool/grant/folder); scopeModelLabels 非档位模型的说明。 */
    moduleScopes: /** @type {Record<string, string>} */ ({}),
    moduleScopeLabels: /** @type {Record<string, string>} */ ({}),
    scopeModuleLabels: /** @type {Record<string, string>} */ ({}),
    /** @type {Array<{ value: string, label: string, description?: string, anchorOptional: boolean, orgSelectable?: boolean }>} */
    scopeTiers: [],
    scopeDefault: '',
    scopeModels: /** @type {Record<string, string>} */ ({}),
    scopeModelLabels: /** @type {Record<string, string>} */ ({}),
    /** 非 11 档模型的短标签(按公海池名单/按激励专项授权/按文件夹权限): "我的数据范围"一行文字用 */
    scopeModelShortLabels: /** @type {Record<string, string>} */ ({}),
    /** 文件授权可选的相对范围(value/label/description/unlimited; 文件域=经典 4 档+不限), 文件权限面板下拉用 */
    /** @type {Array<{ value: string, label: string, description?: string, unlimited: boolean }>} */
    fileRelativeLevels: [],
    /** 【P4.3】最近一次已生效的权限版本；只增不减，防止乱序响应把旧权限盖回来。 */
    permEpoch: 0,
    orgAdmin: false,
    menus: [],
    // 侧边栏角标
    badgeReminder: 0,
    badgeApproval: 0,
    // 系统配置
    // 【2026-10-13】品牌回归 'AIGICRM'（A4 三轮曾统一为运筹马年·市场资源管理系统，已按用户指令撤销）
    // 生产由后端 system.name 配置覆写，此处仅影响配置加载前的首帧与 document.title 跟随
    systemName: 'AIGICRM',
    systemLogo: '',
    // 【批④ 2026-08-10 多集团会话】
    groupIds: [],
    currentGroupId: null,
    // 【2026-10-08】集团名(展示用): 顶栏"集团:{{id}}"渲染裸数字的根修
    groupNames: {},
    currentGroupName: '',
    // 公共配置缓存（布局级：避免每页重复请求 configs/public）
    publicConfig: null,
    _userLoadedAt: 0,
    _configLoadedAt: 0
  }),
  getters: {
    // 多集团用户才显示切换入口
    canSwitchGroup: (state) => (state.groupIds || []).length > 1,
    /** 范围码 → 中文档位(标签来自后端枚举单一源; 未命中回退原码, 不在前端写字面量) */
    scopeLabelOf: (state) => (code) => {
      const tier = (state.scopeTiers || []).find(t => t.value === code)
      return tier ? tier.label : (code || '')
    },
    /** 范围码 → 档位元数据(label/description/anchorOptional/orgSelectable); 未命中 null */
    scopeTierOf: (state) => (code) => (state.scopeTiers || []).find(t => t.value === code) || null,
    /** 清单首位/末位的档位=最宽档(全公司)/最窄档(仅本人); 清单为空时为 undefined(下标写法兼容当前 tsconfig lib) */
    widestTier: (state) => {
      const tiers = state.scopeTiers || []
      return tiers.length ? tiers[0].value : undefined
    },
    narrowestTier: (state) => {
      const tiers = state.scopeTiers || []
      return tiers.length ? tiers[tiers.length - 1].value : undefined
    },
  },
  actions: {
    async fetchUserInfo(force = false) {
      // 布局级缓存：30s 内重复调用直接复用（页面共用 auth/info，避免每页重复请求）
      const now = Date.now()
      if (!force && this._userLoadedAt && now - this._userLoadedAt < 30000 && this.userId) return
      const res = await getUserInfo()
      const data = res.data
      this.userId = data.userId
      this.username = data.username
      this.realName = data.realName
      this.avatar = data.avatar
      this.deptName = data.deptName
      this.officeName = data.officeName
      this.roles = data.roles
      this.roleName = data.roleName
      this.applyScopeMeta(data)
      this.permissions = new Set(data.permissions)
      // 【P4.3】以服务端版本号为准，但只前进不后退（并发旧响应不回滚新权限）。
      const epoch = Number(data.permEpoch || 0)
      if (epoch > this.permEpoch) {
        this.permEpoch = epoch
        try { localStorage.setItem('permEpoch', String(epoch)) } catch (e) { /* 隐私模式 */ }
      }
      this.orgAdmin = data.orgAdmin === true
      this.menus = data.menus
      this.applyGroupInfo(data.groupIds, data.currentGroupId, data.groupNames, data.currentGroupName)
      this._userLoadedAt = now
    },
    /** 回填 /auth/info 下发的角色级兜底档与范围元数据(缺项按空值落, 不在前端写档位码) */
    applyScopeMeta(data) {
      this.dataScope = data.dataScope || data.scopeDefault || ''
      // 【PERM-SCOPE-DELTA-20261202】按码生效的模块范围与档位元数据(后端单一源)。PC 的个人信息/工作台/
      // 筛选可见性此后读 moduleScopes, 不再只看角色级 dataScope(按码配了"仅本人"时旧字段仍显示"本大区")。
      this.moduleScopes = data.moduleScopes || {}
      this.moduleScopeLabels = data.moduleScopeLabels || {}
      this.scopeModuleLabels = data.scopeModuleLabels || {}
      this.scopeTiers = Array.isArray(data.scopeTiers) ? data.scopeTiers : []
      this.scopeDefault = data.scopeDefault || ''
      this.scopeModels = data.scopeModels || {}
      this.scopeModelLabels = data.scopeModelLabels || {}
      this.scopeModelShortLabels = data.scopeModelShortLabels || {}
      this.fileRelativeLevels = Array.isArray(data.fileRelativeLevels) ? data.fileRelativeLevels : []
    },
    /**
     * 【P4.3 2026-11-27】收到新 epoch 后单调拉新用户信息并广播页面刷新事件。
     * 单飞 + 失败不推进：失败后本地 epoch 保持旧值，WS/轮询下一次还会重试。
     */
    async refreshForEpoch(epoch) {
      const target = Number(epoch) || 0
      if (!target || target <= this.permEpoch) return false
      if (permRefreshPromise) {
        await permRefreshPromise
        return this.permEpoch >= target ? false : this.refreshForEpoch(target)
      }
      permRefreshPromise = (async () => {
        await this.fetchUserInfo(true)
        this.permEpoch = Math.max(this.permEpoch, target)
        try { localStorage.setItem('permEpoch', String(this.permEpoch)) } catch (e) { /* 隐私模式 */ }
        if (typeof window !== 'undefined') {
          window.dispatchEvent(new CustomEvent('aigicrm:permission-changed', { detail: { epoch: this.permEpoch } }))
        }
        return true
      })()
      try {
        return await permRefreshPromise
      } finally {
        permRefreshPromise = null
      }
    },
    async loadSystemConfig(force = false) {
      // 布局级缓存：60s 内重复调用直接复用（登录页/客户列表等共用 configs/public）
      const now = Date.now()
      if (!force && this._configLoadedAt && now - this._configLoadedAt < 60000 && this.publicConfig) return
      try {
        const res = await getPublicConfig()
        this.publicConfig = res.data || {}
        const cfg = this.publicConfig
        if (cfg['system.name']) this.systemName = cfg['system.name']
        if (cfg['system.logo']) this.systemLogo = '/api/system/configs/logo?t=' + Date.now()
        this._configLoadedAt = now
      } catch {}
    },
    async refreshBadges() {
      try {
        const res = await getPendingCount()
        this.badgeReminder = res.data || 0
      } catch (e) {}
      try {
        const res = await getApprovalStatistics()
        this.badgeApproval = res.data?.pending || 0
      } catch (e) {}
    },
    hasPermission(permission) {
      // 【2026-12-30 双端对齐】admin 旁路与小程序 utils/auth.hasPermission、后端 admin 语义一致；
      // 测试服 admin /auth/info.permissions 已是全码，此处只兜底新码尚未绑到 admin 角色的窗口期。
      return this.isAdmin() || this.permissions.has(permission)
    },
    /** 某模块当前生效的范围码(按权限码配置; 未下发时回退角色级 dataScope, 再回退后端兜底档位) */
    moduleScope(module) {
      return this.moduleScopes?.[module] || this.dataScope || this.scopeDefault || ''
    },
    /** 某模块当前生效范围的中文: 走档位的模块=后端翻译的中文档位; 公海/激励/文件=模型短标签(旧后端没下发短标签时用长说明) */
    moduleScopeLabel(module) {
      const model = this.scopeModelOf(module)
      if (model !== 'tier') {
        return this.scopeModelShortLabels?.[model] || this.scopeModelLabels?.[model] || this.moduleScopeLabels?.[module] || ''
      }
      return this.moduleScopeLabels?.[module] || this.scopeLabelOf(this.moduleScope(module))
    },
    /** 非档位模型的完整说明(放 tooltip); 走档位的模块返回空 */
    scopeModelHintOf(module) {
      const model = this.scopeModelOf(module)
      return model === 'tier' ? '' : (this.scopeModelLabels?.[model] || '')
    },
    /** 某模块的中文名; 未下发回模块码 */
    scopeModuleLabel(module) {
      return this.scopeModuleLabels?.[module] || module
    },
    /** 范围模型: tier(11 档) / pool(公海池名单) / grant(激励专项授权) / folder(文件夹权限)。
     *  先查档位槽(module:action, 同一模块不同码可走不同模型), 再查模块层; 未下发按 tier */
    scopeModelOf(module, action) {
      const models = this.scopeModels || {}
      if (action && models[`${module}:${action}`]) return models[`${module}:${action}`]
      return models[module] || 'tier'
    },
    // 【批④】从登录响应写入集团信息(2026-10-08 起带名称: 展示层不再渲染裸 ID)
    applyGroupInfo(groupIds, currentGroupId, groupNames, currentGroupName) {
      this.groupIds = groupIds || []
      this.currentGroupId = currentGroupId ?? null
      this.groupNames = groupNames || {}
      this.currentGroupName = currentGroupName || this.groupNames[this.currentGroupId] || ''
    },
    // 【批④】切换当前集团(重签 token 后强制刷新用户信息)
    async switchGroup(groupId) {
      const { switchGroup: api } = await import('@/api/auth')
      const res = await api(groupId)
      localStorage.setItem('token', res.data.token)
      this.applyGroupInfo(res.data.groupIds, res.data.currentGroupId, res.data.groupNames, res.data.currentGroupName)
      await this.fetchUserInfo(true)
    },
    isOrgAdmin() {
      return this.orgAdmin
    },
    isAdmin() {
      return this.roles.includes(ROLE_CODES.ADMIN) || this.username === 'admin'
    },
    logout() {
      // 【工作流复核确认修复】先调后端 /auth/logout 注销拉黑当前 token(原只本地清除,
      // 后端"注销即拉黑"机制成死代码, rememberMe 7 天有效期内退出的 token 服务端仍可用)
      // fire-and-forget: 本地清理不因注销请求失败而阻塞
      apiLogout().catch(() => {})
      this.$reset()
      localStorage.removeItem('token')
      localStorage.removeItem('permEpoch')
      // 【B1 安全修复 2026-10-21】退出/普通改密(layout submitPassword → logout)统一清除
      // 旧版本遗留的口令键；"记住账号"键保留(记住账号功能不变)
      clearRememberedPassword()
    }
  }
})
