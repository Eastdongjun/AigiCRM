// 公海池页的用例共用的一份：页面挂起来要的假接口和 Element Plus 替身（【PAGE-SKELETON-PROTABLE-CRUDDIALOG-DELTA-20261212 · 第八节，2026-12-13】）。
// 公海池页有两份用例（index.spec.js 部门树筛选、pager.spec.js 分页），挂页面要的东西是一样的——各抄一遍的话 Sonar 会把它们算成重复行
// （本机门禁有「新代码重复行密度 > 3%」，12-13 就是这样被拦下的），所以放在这里。
// 用它的用例文件要把这个文件写在 import 页面之前：下面的 vi.mock 是在这个文件被加载的时候登记的，登记完了页面再去 import 那些接口，拿到的才是替身。
import { vi } from 'vitest'
import { PickerStub } from '@/test-helpers/picker-stubs'

/** 假接口、假的路由和登录状态。每个用例开头 vi.clearAllMocks() 清掉调用记录，实现留着 */
export const state = {
  store: { hasPermission: vi.fn(), refreshBadges: vi.fn() },
  push: vi.fn(),
  api: {
    getSeaList: vi.fn(),
    getSeaStatistics: vi.fn(),
    getVisibleSeaConfigs: vi.fn(),
    deleteSeaPool: vi.fn(),
    importSeaCustomers: vi.fn(),
    exportSeaCustomers: vi.fn(),
  },
  customerApi: { downloadImportTemplate: vi.fn() },
  systemApi: { getDictData: vi.fn(), getScopeDepts: vi.fn() },
  approvalApi: { submitApproval: vi.fn() },
  confirm: { confirmAction: vi.fn() },
  message: { success: vi.fn(), error: vi.fn(), warning: vi.fn() },
}

vi.mock('@/store/user', () => ({ useUserStore: () => state.store }))
vi.mock('vue-router', () => ({ useRouter: () => ({ push: state.push }) }))
// 页面直接 import 的 ElMessage 换成替身；组件留着真的（分页条的用例要用）
vi.mock('element-plus', async (importOriginal) => ({ ...(await importOriginal()), ElMessage: state.message }))
vi.mock('@/api/sea', () => ({
  getSeaList: state.api.getSeaList,
  getSeaStatistics: state.api.getSeaStatistics,
  getVisibleSeaConfigs: state.api.getVisibleSeaConfigs,
  deleteSeaPool: state.api.deleteSeaPool,
  importSeaCustomers: state.api.importSeaCustomers,
  exportSeaCustomers: state.api.exportSeaCustomers,
}))
vi.mock('@/api/customer', () => ({ downloadImportTemplate: state.customerApi.downloadImportTemplate }))
vi.mock('@/api/system', () => ({ getDictData: state.systemApi.getDictData, getScopeDepts: state.systemApi.getScopeDepts }))
vi.mock('@/api/approval', () => ({ submitApproval: state.approvalApi.submitApproval }))
vi.mock('@/utils/confirm', () => ({ confirmAction: state.confirm.confirmAction }))

/** Element Plus 替身里两份用例都一样的那些。表格、分页条两份用例要的不一样，各自写 */
export const pageStubs = {
  'el-tree-select': PickerStub,
  'el-button': { props: ['disabled', 'loading', 'type', 'size', 'link'], template: '<button class="btn-stub"><slot /></button>' },
  'el-input': { template: '<input />' },
  'el-tag': { props: ['closable', 'size', 'type'], template: '<span class="tag"><slot /></span>' },
  'el-dialog': { template: '<div class="el-stub"><slot name="header" /><slot /><slot name="footer" /></div>' },
  'el-upload': { template: '<div class="upload"><slot /><slot name="tip" /></div>' },
  'el-alert': { props: ['title', 'type'], template: '<div class="alert">{{ title }}</div>' },
  'el-icon': { template: '<i><slot /></i>' },
}
