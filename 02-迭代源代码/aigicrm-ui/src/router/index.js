import { createRouter, createWebHistory } from 'vue-router'
import { isTokenValid, clearToken } from '@/utils/token'
import { applyDocumentTitle } from '@/utils/document-title'
import { firstAccessiblePath, hasRoutePermission } from './access'

const routes = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/login/index.vue'),
    meta: { title: '登录' }
  },
  {
    path: '/403',
    name: 'NoPermission',
    component: () => import('@/views/error/403.vue'),
    meta: { title: '无权限' }
  },
  // 【手机文件上传 2026-11-02】小程序 web-view 容器页: 微信小程序无法直接访问手机文件系统,
  // 经本 H5 页 <input type="file"> 调起手机文件选择器后直传后端。
  // 鉴权自治: 登录 token 由小程序 URL 参数带入(见下方守卫白名单), 不依赖 PC 端 localStorage。
  {
    path: '/mp-file-picker',
    name: 'MpFilePicker',
    component: () => import('@/views/mp/FilePicker.vue'),
    meta: { title: '手机文件上传' }
  },
  // 【2026-11-16 P2 方案A】法布施 H5 PDF.js 阅读器(MP web-view 容器页):
  // 翻页自动回传 /api/fabushi/progress, 替代 MP openDocument(无页码回传能力)。
  // 鉴权同 /mp-file-picker 先例: token 由小程序 URL 带入, 直连后端。
  {
    path: '/mp-fabushi-reader',
    name: 'MpFabushiReader',
    component: () => import('@/views/mp/FabushiReader.vue'),
    meta: { title: '在线阅读' }
  },
  // 【F3a 2026-11-19 spec v2 GAP-B】法布施 H5 上传页(MP web-view 容器页):
  // 手机本地任意文件(PDF 等)经 <input type=file> 多选直传; 鉴权=短时上传票(5min/
  // scope=upload/scene=fabushi, 发票走主 JWT header), 主 JWT 绝不进 URL(与
  // /mp-file-picker 的 URL 主 JWT 模式刻意不同——那是 MP-TOKEN-001 待修弱点)。
  {
    path: '/mp-fabushi-uploader',
    name: 'MpFabushiUploader',
    component: () => import('@/views/mp/FabushiUploader.vue'),
    meta: { title: '手机文件上传' }
  },
  // 【B1 S6.2】首启向导：独立全屏页，已登录即可访问；完成后写 onboarding.completed
  {
    path: '/onboarding',
    name: 'Onboarding',
    component: () => import('@/views/onboarding/index.vue'),
    meta: { title: '首次启动向导' }
  },
  // 【C12 2026-10-08 二轮】404 兜底：深链错误路径不再白屏（catchAll 放最后，不拦截已定义路由）
  {
    path: '/:pathMatch(.*)*',
    name: 'NotFound',
    component: () => import('@/views/error/NotFound.vue'),
    meta: { title: '页面不存在' }
  },
  {
    path: '/',
    component: () => import('@/layout/index.vue'),
    redirect: '/dashboard',
    children: [
      {
        path: 'dashboard',
        name: 'Dashboard',
        component: () => import('@/views/dashboard/index.vue'),
        // 【2026-11-12 裁决A】统计单键统一: dashboard:view 退役, 工作台路由门禁改 statistics:view
        // (角色可见集不变——V2026.11.12.2 已给原 dashboard:view 持有者补绑 statistics:view)
        meta: { title: '工作台', icon: 'Monitor', permission: 'statistics:view' }
      },
      // 客户管理
      // 【A1 三轮 2026-10-09】客户组四条路由补 parentTitle「客户管理」：此前客户列表/新增客户面包屑只有两级，
      // 而同构的公海池/激励统计/统计分析为三级，同构页面信息路径深浅不一
      {
        path: 'customer',
        name: 'CustomerList',
        component: () => import('@/views/customer/list.vue'),
        meta: { title: '客户列表', parentTitle: '客户管理', icon: 'User', permission: 'customer:view' }
      },
      {
        path: 'customer/add',
        name: 'CustomerAdd',
        component: () => import('@/views/customer/add.vue'),
        // 【A1 三轮】侧栏「新增客户」常驻菜单项已隐藏（与列表页「+ 新客户」主按钮完全重复，动作型入口不入导航），
        // 路由保留作页面载体；进入时高亮归位到客户列表
        meta: { title: '新增客户', parentTitle: '客户管理', activeMenu: '/customer', permission: 'customer:add' }
      },
      {
        path: 'customer/edit/:id',
        name: 'CustomerEdit',
        component: () => import('@/views/customer/add.vue'),
        // activeMenu：详情/编辑类路由不在侧栏菜单中，高亮归位到所属列表菜单（layout 按 meta.activeMenu 计算当前态）
        meta: { title: '编辑客户', parentTitle: '客户管理', activeMenu: '/customer', permission: 'customer:edit' }
      },
      {
        path: 'customer/detail/:id',
        name: 'CustomerDetail',
        component: () => import('@/views/customer/detail.vue'),
        meta: { title: '客户详情', parentTitle: '客户管理', activeMenu: '/customer', permission: 'customer:view' }
      },
      // 文件管理
      {
        path: 'file',
        name: 'FileManage',
        component: () => import('@/views/file/index.vue'),
        meta: { title: '文件管理', icon: 'Folder', permission: 'file:view' }
      },
      // 激励模块
      {
        path: 'incentive',
        name: 'Incentive',
        component: () => import('@/views/incentive/index.vue'),
        // 【2026-09-13 口径统一】本路由即「激励上传」页：菜单码、后端上传接口 @PreAuthorize、
        // 小程序上传入口用的都是 incentive:add（此前路由写 incentive:view，与菜单码不一致）
        // 【A1 三轮 2026-10-09】meta.title 四项服务→激励上传：生产侧栏菜单项名为「激励上传」（菜单名来自后端 menuName，
        // 不受此影响），原 title 使面包屑显示「首页/四项服务」与高亮菜单项不同词；补 parentTitle 与激励查询/统计同构三级
        // 【2026-11-05 用户令"PC端还是叫四项激励"】parentTitle 归位四项激励(V2026.11.05.1 组名纠偏)
        meta: { title: '激励上传', parentTitle: '四项激励', icon: 'Trophy', permission: 'incentive:add' }
      },
      {
        path: 'incentive/stats',
        name: 'IncentiveStats',
        component: () => import('@/views/incentive/stats.vue'),
        // 【2026-11-04 逐功能建码+拆组归位】激励统计=四项激励模块: 菜单节点(sys_menu /incentive/stats)已改绑
        // incentive:stats:view(V2026.11.04.1), 此处路由守卫同步归位(存量角色已由迁移回填, 无人失权);
        // parentTitle 四项服务→四项激励(侧栏拆组 V2026.11.04.2, 面包屑与侧栏高亮组同词)
        // 【2026-12-30 双端对齐】统计/排行双 pane：与 PC 页面 canStats/canRank、小程序 incentive-panes 一致，任一码可进入
        meta: { title: '激励统计', parentTitle: '四项激励', icon: 'TrendCharts', permissions: ['incentive:stats:view', 'incentive:rank:view'] }
      },
      {
        // 【2026-09-13】激励统计表格行的下钻明细页（子页面）；侧边栏来自后端菜单树，本路由不会出现在菜单里
        path: 'incentive/stats/detail/:childId',
        name: 'IncentiveStatsDetail',
        component: () => import('@/views/incentive/StatsDetail.vue'),
        // 【2026-11-04 归位】下钻明细页跟主页同码 incentive:stats:view(原 incentive:view 为 11-04 拆码前的旧口径)
        meta: { title: '激励明细', parentTitle: '激励统计', activeMenu: '/incentive/stats', icon: 'Document', permission: 'incentive:stats:view' }
      },
      {
        path: 'incentive/search',
        name: 'IncentiveSearch',
        component: () => import('@/views/incentive/search.vue'),
        // 【2026-11-05 用户令"PC端还是叫四项激励"】parentTitle 归位四项激励(V2026.11.05.1 组名纠偏)
        meta: { title: '激励查询', parentTitle: '四项激励', icon: 'Search', permission: 'incentive:view' }
      },
      // 【2026-11-16】PC 员工端与小程序同功能：内容流 / 详情 / 书目浏览
      // 【2026-11-26 按 PC 原型 v8】法布施各页 meta.bareShell = true：原型里这些页面是“灰画布上直接摆卡片”，
      //   不套全局的白色整体容器（layout/index.vue 里按这个标记去掉白底、换成原型的内边距）。其它页面不变。
      {
        path: 'fabushi/feed',
        name: 'FabushiFeed',
        component: () => import('@/views/fabushi/feed.vue'),
        meta: { title: '认知广场', parentTitle: '法布施', icon: 'ChatDotRound', permission: 'fabushi:view', bareShell: true }
      },
      {
        path: 'fabushi/detail/:id',
        name: 'FabushiDetail',
        component: () => import('@/views/fabushi/detail.vue'),
        meta: { title: '内容详情', parentTitle: '认知广场', activeMenu: '/fabushi/feed', icon: 'Document', permission: 'fabushi:view', bareShell: true }
      },
      {
        path: 'fabushi/library',
        name: 'FabushiLibrary',
        component: () => import('@/views/fabushi/library.vue'),
        meta: { title: '书目浏览', parentTitle: '法布施', icon: 'Reading', permission: 'fabushi:view', bareShell: true }
      },
      {
        path: 'fabushi/shelf',
        name: 'FabushiShelf',
        component: () => import('@/views/fabushi/shelf.vue'),
        meta: { title: '我的觉醒', parentTitle: '法布施', icon: 'Reading', permission: 'fabushi:view', bareShell: true }
      },
      {
        // 【P9B 2026-11-23】原型是独立屏，此前只是 shelf 里的弹窗
        path: 'fabushi/highlights',
        name: 'FabushiHighlights',
        component: () => import('@/views/fabushi/highlights.vue'),
        meta: { title: '我的书摘', parentTitle: '我的觉醒', activeMenu: '/fabushi/shelf', icon: 'Notebook', permission: 'fabushi:view', bareShell: true }
      },
      {
        path: 'fabushi/read/:bookId',
        name: 'FabushiRead',
        component: () => import('@/views/fabushi/read.vue'),
        meta: { title: '在线阅读', parentTitle: '书目浏览', activeMenu: '/fabushi/library', icon: 'Reading', permission: 'fabushi:view', bareShell: true }
      },
      {
        path: 'fabushi/book',
        name: 'FabushiBook',
        component: () => import('@/views/fabushi/book.vue'),
        meta: { title: '书目管理', parentTitle: '法布施', icon: 'Collection', permission: 'fabushi:book:view', bareShell: true }
      },
      {
        path: 'fabushi/content',
        name: 'FabushiContent',
        component: () => import('@/views/fabushi/content.vue'),
        meta: { title: '内容管理', parentTitle: '法布施', icon: 'Document', permission: 'fabushi:content:view', bareShell: true }
      },
      {
        path: 'fabushi/stats',
        name: 'FabushiStats',
        component: () => import('@/views/fabushi/stats.vue'),
        meta: { title: '统计看板', parentTitle: '法布施', icon: 'TrendCharts', permission: 'fabushi:stats:view', bareShell: true }
      },
      {
        // 【2026-11-05 用户令"四项服务的定位是给客户展示案例库的"】PC 端四项服务=案例库:
        // 照片墙案例展示面(照片墙卡片+筛选+大图预览), 数据走 /incentive/customer-records
        // (incentive:view 同码守护, 三方同源零新码零接口改动); 菜单节点由 V2026.11.05.1 seed
        path: 'case-library',
        name: 'CaseLibrary',
        component: () => import('@/views/incentive/case-library.vue'),
        meta: { title: '案例库', parentTitle: '四项服务', icon: 'Picture', permission: 'incentive:view' }
      },
      {
        path: 'incentive/ranking',
        name: 'LegacyIncentiveRanking',
        component: () => import('@/views/score/ranking.vue'),
        meta: { title: '学分排行', parentTitle: '学分管理', activeMenu: '/score/ranking', icon: 'Medal', permission: 'score:view' }
      },
      // 提醒管理
      {
        path: 'task',
        name: 'TaskList',
        component: () => import('@/views/task/index.vue'),
        meta: { title: '我的任务', parentTitle: '流程协同', icon: 'List', requiresAuth: true, permission: 'task:view' }
      },
      {
        path: 'reminder',
        name: 'Reminder',
        component: () => import('@/views/reminder/index.vue'),
        meta: { title: '提醒管理', parentTitle: '流程协同', icon: 'Bell', permission: 'reminder:view' }
      },
      {
        // 【2026-09-13】提醒管理列表行的下钻详情页（子页面）；侧边栏来自后端菜单树，本路由不会出现在菜单里
        path: 'reminder/detail/:id',
        name: 'ReminderDetail',
        component: () => import('@/views/reminder/detail.vue'),
        meta: { title: '提醒详情', parentTitle: '提醒管理', activeMenu: '/reminder', icon: 'Document', permission: 'reminder:view' }
      },
      // 公海管理
      {
        path: 'sea',
        name: 'SeaPool',
        component: () => import('@/views/sea/index.vue'),
        meta: { title: '公海池', parentTitle: '公海管理', icon: 'Ship', permission: 'sea:view' }
      },
      {
        path: 'sea/records',
        name: 'SeaRecords',
        component: () => import('@/views/sea/records.vue'),
        meta: { title: '捞取记录', parentTitle: '公海管理', icon: 'Ship', permission: 'sea:view' }
      },
      // 审批管理
      {
        path: 'approval',
        name: 'Approval',
        component: () => import('@/views/approval/index.vue'),
        meta: { title: '审批管理', parentTitle: '流程协同', icon: 'CircleCheck', permission: 'approval:view' }
      },
      // 统计分析
      {
        path: 'statistics',
        name: 'Statistics',
        component: () => import('@/views/statistics/index.vue'),
        // 【A1 2026-10-08 二轮】补 parentTitle：与学分录入/学分排行同挂「考核与分析」组，同组面包屑深度一致
        meta: { title: '统计分析', parentTitle: '统计分析', icon: 'TrendCharts', permission: 'statistics:view' }
      },
      {
        path: 'score/entry',
        name: 'ScoreEntry',
        component: () => import('@/views/score/entry.vue'),
        meta: { title: '学分录入', parentTitle: '学分管理', icon: 'Edit', permission: 'score:entry' }
      },
      {
        path: 'score/ranking',
        name: 'ScoreRanking',
        component: () => import('@/views/score/ranking.vue'),
        meta: { title: '学分排行', parentTitle: '学分管理', icon: 'Medal', permission: 'score:view' }
      },
      {
        path: 'ranking/customer',
        name: 'CustomerRanking',
        component: () => import('@/views/ranking/customer.vue'),
        // 【A1 2026-10-08 二轮】parentTitle 校正：原写「统计分析」是把同组兄弟页当父级展示，
        // 统一改挂后端菜单组「考核与分析」，同组页面面包屑深度一致
        meta: { title: '客户排行', parentTitle: '客户管理', icon: 'DataLine', permission: 'statistics:view' }
      },
      // 核心客户六项指标
      // 标题统一为「核心客户六项指标」：生产菜单(id=108)与页面 <h3> 均用此名，
      // 原 meta.title 写作「统计总览」会造成"点进去看到的和菜单不一致"。
      {
        path: 'indicator',
        name: 'Indicator',
        component: () => import('@/views/indicator/index.vue'),
        meta: { title: '核心客户六项指标', parentTitle: '客户管理', icon: 'Aim', permission: 'statistics:view' }
      },
      // 【2026-11-05 用户令模块归属对齐】核心客户六项指标/客户排行→客户管理; 学分录入/排行→学分管理(新组);
// 统计分析→独立「统计分析」组; 考核与分析组撤销(V2026.11.05.4)。parentTitle 与菜单树同词。
// 系统管理
      {
        path: 'system/user',
        name: 'UserManage',
        component: () => import('@/views/system/user.vue'),
        meta: { title: '人员管理', icon: 'UserFilled', permission: 'system:user:view' }
      },
      {
        path: 'system/org',
        name: 'DeptManage',
        component: () => import('@/views/system/dept.vue'),
        meta: { title: '组织架构', icon: 'OfficeBuilding', permission: 'system:dept:view' }
      },
      // 兼容旧菜单、旧书签与历史审计链接：真实菜单已切到 system/org，但旧路径仍应打开同一组织页面。
      // 这不是侧边栏入口，只是让已下发过的 legacy route 可自愈。
      {
        path: 'system/dept',
        name: 'LegacyDeptManage',
        component: () => import('@/views/system/dept.vue'),
        meta: { title: '组织架构', activeMenu: '/system/org', icon: 'OfficeBuilding', permission: 'system:dept:view' }
      },
      {
        path: 'system/role',
        name: 'RoleManage',
        component: () => import('@/views/system/role.vue'),
        meta: { title: '角色管理', icon: 'Key', permission: 'system:role:view' }
      },
      {
        path: 'system/position',
        name: 'PositionManage',
        component: () => import('@/views/system/position.vue'),
        meta: { title: '岗位管理', icon: 'Avatar', permission: 'system:position:view' }
      },
      {
        path: 'system/config',
        name: 'SystemConfig',
        component: () => import('@/views/system/config.vue'),
        meta: { title: '系统设置', icon: 'Tools', permission: 'system:config:view' }
      },
      // 【统一权限配置中心 2026-11-03 收口单入口 → 2026-11-05 用户令"权限中心收敛到系统设置里面"】
      // 权限中心不再是独立侧栏菜单(库节点已删 V2026.11.05.1), 页面转为 系统设置 内「权限中心」页签;
      // 本路由仅作旧链接自愈重定向(旧书签/历史审计链接/外部直达), 侧栏不再出现。
      // meta 仅保证路由块结构完整(审计抽取器要求每块带 meta, 无 meta 会吞并下一路由块);
      // vue-router 重定向后守卫读的是目标路由(/system/config)的 meta, 此处不参与鉴权。
      {
        path: 'system/perm-center',
        name: 'PermCenterLegacy',
        redirect: '/system/config',
        meta: { title: '权限中心(旧)', permission: 'system:config:view' }
      },
      // 【2026-11-05 用户令"日志管理也放到系统设置里面"】日志管理不再是独立侧栏菜单
      // (库节点已删 V2026.11.05.2), 页面转为 系统设置 内「日志管理」页签(码仍=system:log:view);
      // 本路由仅作旧链接自愈重定向(旧书签/历史审计链接), 侧栏不再出现。
      // meta 仅保证路由块结构完整(审计抽取器要求每块带 meta), 重定向后守卫读目标路由 meta。
      {
        path: 'system/log',
        name: 'SystemLogLegacy',
        redirect: '/system/config',
        meta: { title: '日志管理(旧)', permission: 'system:log:view' }
      },
      // 【回收站 2026-10-18】已删除客户/人员查看与恢复：独立页面，默认仅系统管理员可见，
      // 其他角色由管理员在角色管理勾选 system:recycle:view / system:recycle:restore 后可见
      {
        path: 'system/recycle',
        name: 'SystemRecycle',
        component: () => import('@/views/system/recycle.vue'),
        meta: { title: '回收站', icon: 'Delete', permission: 'system:recycle:view' }
      },
      // 【数据字典 2026-12-01】DictManager 页接入路由(此前为孤儿页面未挂载)；菜单种子
      // sql/migration-sys-dict-status-seed-20261201.sql，权限沿用系统配置查看码，
      // 编辑/删除按钮页内再按 system:config:edit 收敛
      {
        path: 'system/dict',
        name: 'SystemDict',
        component: () => import('@/views/system/DictManager.vue'),
        meta: { title: '数据字典', icon: 'Collection', permission: 'system:config:view' }
      },
      {
        path: 'system/rule',
        name: 'PermissionRule',
        component: () => import('@/views/system/rule.vue'),
        meta: { title: '权限规则', icon: 'SetUp', permission: 'system:rule:view' }
      },
      {
        // 【2026-09-13】本月激励查询阅读排行榜：入口在系统设置下，默认只绑系统管理员角色，
        // 管理员在「角色管理 → 权限分配」勾选该菜单后其它角色才可见（菜单/路由/接口同一权限码）
        path: 'system/incentive-read-ranking',
        name: 'IncentiveReadRanking',
        component: () => import('@/views/system/incentive-read-ranking.vue'),
        meta: {
          title: '本月激励查询阅读排行榜',
          parentTitle: '系统设置',
          icon: 'DataAnalysis',
          permission: 'incentive:read-ranking:view'
        }
      },
      {
        path: 'system/group',
        name: 'GroupManage',
        component: () => import('@/views/system/group.vue'),
        meta: { title: '集团管理', icon: 'OfficeBuilding', permission: 'system:group:view' }
      }
    ]
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

// 路由守卫
// 品牌名与标题的写法在 utils/document-title.js（唯一来源：登录前用默认品牌；登录后跟随 userStore.systemName，
// 由后端配置下发，见 store/user.js loadSystemConfig）
// 【2026-10-13】品牌回归 'AIGICRM'（A4 三轮曾统一为运筹马年·市场资源管理系统，已按用户指令撤销）
// 【FABUSHI-DELTA-20261212 片 8 · 缺陷③】系统名称晚于导航到达时由布局再写一次标题，所以两处共用那一个出处
const isPublicPath = (to) =>
  to.path === '/login' || to.path === '/mp-file-picker' || to.path === '/mp-fabushi-reader' ||
  to.path === '/mp-fabushi-uploader' // 【F3a】短时上传票鉴权, 无 PC 登录态

const ensureUserLoaded = async (userStore, next) => {
  if (userStore.userId && userStore.permissions.size > 0) return true
  try {
    await userStore.fetchUserInfo(true)
    return true
  } catch (e) {
    clearToken()
    next('/login')
    return false
  }
}

const checkRoutePermission = (to, userStore, next) => {
  if (hasRoutePermission(to.meta, userStore)) return true
  const fallback = firstAccessiblePath(routes, userStore)
  next(to.path === fallback ? '/403' : fallback)
  return false
}

router.beforeEach(async (to, from, next) => {
  applyDocumentTitle(to)
  // /mp-file-picker、/mp-fabushi-reader 为小程序 web-view 容器页(鉴权自治: URL 带 token 直连后端), 不走 PC 登录态
  if (isPublicPath(to)) {
    next()
    return
  }
  if (!isTokenValid()) {
    // token 缺失或已过期：提前清掉，避免带坏 token 进入页面触发一堆 403
    clearToken()
    next('/login')
    return
  }
  // 【修复 2026-08-10 P1-09】页面级权限在守卫层检查(此前在 layout onMounted 才检查,
  // 页面已渲染后才踢回; 且多数模块路由无 meta.permission 完全无前端门控)。
  // 动态 import 避免 router ↔ store 循环依赖。
  const { useUserStore } = await import('@/store/user')
  const userStore = useUserStore()
  if (userStore.systemName) applyDocumentTitle(to, userStore.systemName)
  if (!(await ensureUserLoaded(userStore, next))) return
  if (!checkRoutePermission(to, userStore, next)) return
  next()
})

// 【需求】旧版页面自愈(FEAT 0804):浏览器停留在旧版时,点击菜单动态加载已删除的 chunk 会失败
// (表现:点击没反应/内容空白)。捕获懒加载失败后强制刷新——no-cache 保证刷新加载新版,无需用户清缓存
router.onError((error) => {
  if (String(error).includes('Failed to fetch dynamically imported module')
      || String(error).includes('dynamically imported module')
      || String(error).includes('Importing a module script failed')) {
    try { localStorage.removeItem('app_version') } catch (e) {}
    location.reload()
  }
})

export default router
