const { getFolders, getStorageInfo, getStorageApplyInfo, getSharedToMe, getSharedToMeCount, getFileList, uploadFile, deleteFile, renameFile, deleteFolder, shareFile: shareFileApi, getDownloadUrl, getDownloadToken, createFolder } = require('../../api/file')
// 【2026-10-26 用户令"默认下载缓存"】预览文件本地缓存(同版本秒开, LRU 200MB 上限)
const fileCache = require('../../utils/file-cache')
const { getCustomerRecords } = require('../../api/incentive')
const { buildIncentiveFiles } = require('../../utils/incentive-files')
const { getPickerUsers } = require('../../api/picker')
const { submitApproval } = require('../../api/approval')
const { showError, showErrorWithRetry } = require('../../utils/feedback')
const { hasPermission, requireLogin, getToken, isAdmin } = require('../../utils/auth')
const permissionRefresh = require('../../utils/permission-refresh')
const { readDemoFolders, removeDemoFolder } = require('../../utils/demo-folders')
const { isTextFileName, openTextView } = require('../../utils/attachment')
const { whenAuthReady } = require('./permission-ready')

const demoFiles = [
  { id: 'file-001', name: '华东智能制造集团项目方案.pdf', type: 'PDF', size: '8.6 MB', folder: '激励资料', uploaderName: '张三', updatedAt: '今天 10:24', tone: 'red' },
  { id: 'file-002', name: '客户需求调研记录.docx', type: 'DOC', size: '2.4 MB', folder: '客户文档', uploaderName: '李四', updatedAt: '昨天 16:40', tone: 'blue' },
  { id: 'file-003', name: 'Q3 激励复盘.xlsx', type: 'XLS', size: '1.1 MB', folder: '团队共享', uploaderName: '销售运营', updatedAt: '08-28 09:12', tone: 'green' },
  { id: 'file-004', name: '激励佐证图片素材.zip', type: 'ZIP', size: '24.8 MB', folder: '激励资料', uploaderName: '服务工程师', updatedAt: '08-26 18:05', tone: 'orange' }
]

const demoCapacity = { used: '3.8 GB', total: '10 GB', percent: 38, hint: '演示空间，真实账号登录后同步' }

function bytesToSize(value) {
  const bytes = Number(value || 0)
  if (!Number.isFinite(bytes) || bytes <= 0) return '0 B'
  const units = ['B', 'KB', 'MB', 'GB', 'TB']
  let size = bytes
  let index = 0
  while (size >= 1024 && index < units.length - 1) {
    size /= 1024
    index += 1
  }
  const fixed = size >= 10 || index === 0 ? 0 : 1
  return `${size.toFixed(fixed)} ${units[index]}`
}

/** 四项服务记录 → 可检索文件行：客户名/上传人/记录时间来自激励记录，文件来自各槽位 */
function buildIncentiveFileRows(groups) {
  const map = new Map()
  ;(groups || []).forEach((group) => {
    const customerName = group.customerName || group.name || '未命名客户'
    ;(group.records || []).forEach((record) => {
      const recordTime = record.createdAt || record.createTime || ''
      const files = buildIncentiveFiles(record)
      files.forEach((file) => {
        if (!file || !file.id) return
        const name = file.name || file.fileName || '未命名文件'
        const extension = name.includes('.') ? name.split('.').pop().toUpperCase() : 'FILE'
        const uploaderName = record.userName || record.updatedByName || ''
        const recordCategory = record.categoryName || record.category || ''
        // 【P4.1 2026-11-27】后端 withFilePerms=true 时回填的 fileAccess（key=biz_file.id）：
        // uploaderId 用真实文件上传人（不是记录归属人），perms 与 PC /file/list 行级同源。
        const fileAccess = record.fileAccess && record.fileAccess[file.id]
        const row = {
          id: file.id,
          name,
          type: extension,
          // 【2026-10-26 图片墙】保留 buildIncentiveFiles 的媒体分类(image/video/其他),
          // 四项服务 tab 的墙瓦片按它出缩略/播放/文档面
          fileType: file.type || '',
          size: typeof file.size === 'number' ? bytesToSize(file.size) : (file.size || '-'),
          folder: customerName,
          customerName,
          uploaderName,
          // P4.1：行级权限/上传人；旧后端不返回 fileAccess 时保持 undefined，按钮回退只读
          uploaderId: fileAccess && fileAccess.uploaderId != null ? fileAccess.uploaderId : undefined,
          perms: fileAccess && Array.isArray(fileAccess.perms) ? fileAccess.perms : undefined,
          updatedAt: recordTime,
          fileScope: 'incentive',
          canDownload: true,
          recordCategory,
          tag: file.tag || '',
          ossKey: file.ossKey || '',
          fileUrl: file.fileUrl || '',
          // 【性能 2026-10-27】检索小写索引随行预建: 每键过滤只做 includes, 不再每次拼整串
          // (行数 ~1700, 名/客户/上传人/分类/标签/时间同口径)
          _search: `${name} ${customerName} ${uploaderName} ${recordCategory} ${file.tag || ''} ${recordTime} ${formatDateTimeText(recordTime)}`.toLowerCase()
        }
        const existing = map.get(file.id)
        if (!existing || String(recordTime) > String(existing.updatedAt)) map.set(file.id, row)
      })
    })
  })
  return Array.from(map.values()).sort((a, b) => String(b.updatedAt).localeCompare(String(a.updatedAt)))
}

// 【2026-10-26 图片墙→列表小图】<image> 标签无法携带 Authorization 头, 行缩略 URL 追加短时效
// 下载 token(1h, scope=download, 登出随主 token 联动撤销——非一次性, 1h 内可复用)
function withDownloadToken(url, token) {
  if (!url || !token) return ''
  const sep = url.indexOf('?') >= 0 ? '&' : '?'
  return url + sep + 'token=' + encodeURIComponent(token)
}

// 【2026-11-08 图片预览可靠性】dlToken 缓存时效窗: 后端 JwtTokenProvider
// DOWNLOAD_TOKEN_TTL_MS=3600000(1h), 命中超 50 分钟(留 10 分钟余量)即视为失效重取
const DL_TOKEN_FRESH_MS = 50 * 60 * 1000

const IMAGE_EXTS = ['JPG', 'JPEG', 'PNG', 'GIF', 'WEBP', 'BMP']

/** 图片行判定: fileType 媒体分类优先, 扩展名兜底(四项服务列表行的缩略小图/类型色块分流) */
function isImageRow(item) {
  return item.fileType === 'image' || IMAGE_EXTS.includes(String(item.type || '').toUpperCase())
}

// 【D1-A】配额展示保留一位小数(10.5 GB 不能显示成 11 GB);文件大小仍走上面的既有口径
function formatQuotaSize(value) {
  const bytes = Number(value || 0)
  if (!Number.isFinite(bytes) || bytes <= 0) return '0 B'
  const units = ['B', 'KB', 'MB', 'GB', 'TB']
  let size = bytes
  let index = 0
  while (size >= 1024 && index < units.length - 1) {
    size /= 1024
    index += 1
  }
  return `${size.toFixed(Number.isInteger(size) ? 0 : 1)} ${units[index]}`
}

function normalizeCapacity(info) {
  const used = Number(info && info.used) || 0
  const quota = Number(info && info.quota) || 0
  const percent = quota > 0 ? Math.min(100, Math.round((used / quota) * 100)) : 0
  return {
    used: (info && info.usedFormatted) || bytesToSize(used),
    total: (info && info.quotaFormatted) || (quota > 0 ? bytesToSize(quota) : '未配置'),
    percent,
    hint: quota > 0 ? `已使用 ${percent}%，剩余 ${bytesToSize(Math.max(quota - used, 0))}` : '暂未配置存储配额'
  }
}

const GB_BYTES = 1024 * 1024 * 1024

function toFiniteNumber(value) {
  if (value === null || value === undefined || value === '') return null
  const number = Number(value)
  return Number.isFinite(number) ? number : null
}

// 【D1-A 2026-10-18】扩容申请信息(bytes):只有 canApply 才露出入口,
// 不可申请原因(未授权/在途/已上限)按后端 reason 原样展示, 缺失时给短兜底
function normalizeStorageApplyInfo(info) {
  const source = info || {}
  const enabled = source.enabled !== false
  // enabled 是管理端开关原值: 管理员不受开关限制, 资格只认后端 canApply
  const canApply = source.canApply === true
  const quota = toFiniteNumber(source.quota)
  const maxQuota = toFiniteNumber(source.maxQuota)
  let reason = String(source.reason || '').trim()
  if (!reason && !canApply) reason = enabled ? '当前暂不可申请' : '扩容申请未启用'
  return {
    enabled,
    canApply,
    reason,
    used: toFiniteNumber(source.used) || 0,
    quota: quota == null ? 0 : quota,
    maxQuota: maxQuota == null ? 0 : maxQuota,
    allowDecrease: source.allowDecrease === true
  }
}

function buildStorageApplyView(data) {
  const info = (data && data.storageApplyInfo) || {}
  const form = (data && data.storageApplyForm) || {}
  const reasonInput = String(form.reasonInput || '')
  const quota = Number(info.quota) || 0
  const maxQuota = Number(info.maxQuota) || 0
  return {
    showApplyAction: Boolean(info.canApply),
    showReason: !info.canApply && Boolean(info.reason),
    reasonText: info.reason || '',
    visible: Boolean(form.visible),
    submitting: Boolean(form.submitting),
    quotaInput: String(form.quotaInput || ''),
    reasonInput,
    reasonCountText: `${reasonInput.length}/200`,
    errorText: form.errorText || '',
    currentQuotaText: formatQuotaSize(quota),
    maxQuotaText: maxQuota > 0 ? formatQuotaSize(maxQuota) : '未配置',
    quotaHint: maxQuota > 0
      ? `需大于当前 ${formatQuotaSize(quota)}，且不超过上限 ${formatQuotaSize(maxQuota)}`
      : '扩容上限信息暂不可用',
    quotaPlaceholder: quota > 0 ? `例如 ${Math.ceil(quota / GB_BYTES + 1)}` : '请输入数字'
  }
}

// 申请的是"申请后总配额"(GB):必须为数字、大于当前配额、不超过上限;理由必填且 ≤200 字
function validateStorageApplyInput(form, info) {
  const quotaInput = String((form && form.quotaInput) || '').trim()
  const reason = String((form && form.reasonInput) || '').trim()
  if (!quotaInput) return { error: '请输入申请后的总配额' }
  if (!/^\d+(\.\d+)?$/.test(quotaInput) || Number(quotaInput) <= 0) return { error: '申请配额需为大于 0 的数字' }
  const maxQuota = toFiniteNumber(info && info.maxQuota)
  if (maxQuota == null || maxQuota <= 0) return { error: '扩容上限信息暂不可用，请稍后重试' }
  const currentQuota = toFiniteNumber(info && info.quota) || 0
  const quota = Math.round(Number(quotaInput) * GB_BYTES)
  if (quota <= currentQuota) return { error: `申请配额需大于当前 ${formatQuotaSize(currentQuota)}` }
  if (quota > maxQuota) return { error: `申请配额不能超过上限 ${formatQuotaSize(maxQuota)}` }
  if (!reason) return { error: '请填写申请理由' }
  if (reason.length > 200) return { error: '申请理由不能超过 200 字' }
  return { quota, reason }
}

// 【2026-11-05 用户令"小程序上没有权限设置的操作,拿掉"】文件夹权限只读弹窗整批退役:
// MP 从未具备权限设置实操作, 只读弹窗名实不符; PC 文件管理「权限设置」保留。
function pageRecords(response) {
  return response?.data?.records || response?.records || []
}

function pageTotal(response) {
  const value = response?.data?.total ?? response?.total
  return Number(value || 0)
}

const ALL_FOLDER_PERMS = ['view', 'upload', 'edit', 'delete', 'share', 'download']

function normalizeDownloadable(item) {
  if (item.canDownload === false) return false
  if (item.downloadable === 0 || item.downloadable === false) return false
  if (item.folderDownloadable === 0 || item.folderDownloadable === false) return false
  const perms = Array.isArray(item.perms) ? item.perms : String(item.perms || '').split(',').filter(Boolean)
  return !perms.length || perms.includes('download')
}

// 【需求A 2026-10-16】时间分组桶: 今天/本周/更早;解析失败一律归"更早"保证文件不丢
const FILE_GROUP_ORDER = ['今天', '本周', '更早']
function parseUpdatedBucket(text) {
  const raw = String(text || '')
  if (!raw) return '更早'
  if (raw.includes('今天')) return '今天'
  if (raw.includes('昨天')) return '本周'
  const match = raw.match(/(\d{4})[-/](\d{1,2})[-/](\d{1,2})/)
  if (match) {
    const d = new Date(Number(match[1]), Number(match[2]) - 1, Number(match[3]))
    if (!Number.isNaN(d.getTime())) {
      const now = new Date()
      const startOfToday = new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime()
      const diff = startOfToday - d.getTime()
      if (diff <= 0) return '今天'
      if (diff < 7 * 86400000) return '本周'
    }
  }
  return '更早'
}

// 【F2】后端 /file/list 与 /shared-to-me 只回 folderId(不回 folderName):
// 用已加载文件夹树的 rawName 反查真实夹名; 根目录才是"未分类",
// 引用了当前不可见/已删除的文件夹时显示明确占位, 不冒充"未分类"
function folderNameLookup(folders) {
  const lookup = {}
  ;(folders || []).forEach((folder) => {
    if (folder && folder.id !== undefined && folder.id !== null) {
      lookup[String(folder.id)] = folder.rawName || folder.name || ''
    }
  })
  return lookup
}

function resolveFolderText(folderId, folderNames) {
  if (!folderId) return '未分类'
  return (folderNames && folderNames[String(folderId)]) || '未知文件夹'
}

/** 接口时间 2026-08-28T16:44:34 → 2026-08-28 16:44；演示数据的「今天 10:24」原样保留 */
function formatDateTimeText(value) {
  const raw = String(value || '').trim()
  const match = raw.match(/^(\d{4})-(\d{1,2})-(\d{1,2})[T\s](\d{1,2}):(\d{2})/)
  if (!match) return raw || '-'
  const pad = (part) => String(part).padStart(2, '0')
  return `${match[1]}-${pad(match[2])}-${pad(match[3])} ${pad(match[4])}:${match[5]}`
}

function buildFileRowView(item, data) {
  // 【对齐 PC 2026-11-13】四项服务 tab 不再排除写动作——PC FileTable 四项服务 tab 有
  // 改名/删除/分享按钮(仅 share 排除 public/shared_to_me), 后端 checkFile 对激励附件
  // 按上级链/授权正常放行(生产 API 实证总监账号对附件返回全量 perms), MP 只读硬编码
  // 属显示层与 PC/后端不一致("勾了权限看不到")。分享给我 tab 保留只读(他人分享浏览)。
  const canMutateOwnTab = data.activeTab !== '分享给我'
  // 【mp-4 2026-10-17】行操作按当前文件夹 ACL + downloadable 收敛（与 PC FileTable 同口径）；
  // 后端列表不返回 canDownload/isEvidence，downloadable/perms 来自文件夹树（getFolderTree 逐夹回填）。
  const folderPerms = Array.isArray(data.folderPerms) ? data.folderPerms : []
  // 【T2-MP 2026-11-12】行级优先: /file/list 每行返回 perms(permsForFiles 与 checkFile 同源,
  // 类型级授权在公共根目录直接点亮行按钮)——存在即按行级判定, 缺失回退页级夹 perms(与 PC FileTable 同构)
  const rowPerms = Array.isArray(item.perms) ? item.perms : null
  const actionPerms = rowPerms || folderPerms
  const downloadable = data.folderDownloadable !== 0
  // 【2026-11-10 用户令"A"】上传者本人恒可管理自己上传的文件(改名/替换/删除/分享/下载)——
  // 行级 isOwn 与后端 checkFile 本人短路同口径, 夹权不再优先于上传人
  const cu = getApp().globalData.currentUser
  // 【2026-12-29 P1-8】/auth/info 的用户字段是 userId（没有 id）——原写 cu.id 恒 undefined → isOwn 恒 false
  const cuId = cu != null ? (cu.userId != null ? cu.userId : cu.id) : undefined
  const isOwn = item.uploaderId !== undefined && item.uploaderId !== null && item.uploaderId !== '' && cuId !== undefined && String(item.uploaderId) === String(cuId)
  // 行级 canDownload=false 仍然优先；再叠加当前文件夹的下载开关与 download 权限(∨ 是我传的)
  // 【2026-12-29】补全局码 file:download（与 PC FileTable / 后端 /api/file/download-token 同口径）
  const canDownloadGlobal = getApp().globalData.demoMode || hasPermission('file:download')
  const showDownload = canDownloadGlobal && (rowPerms
    ? (item.canDownload !== false && (rowPerms.includes('download') || isOwn))
    : ((item.canDownload !== false && downloadable && folderPerms.includes('download')) || isOwn))
  // 【2026-10-26 用户令"三个点不需要替换"】替换入口从操作面板移除(详情页与后端 API 不动)
  // 【2026-11-17】法布施文件删除走独立权限码；普通文件仍走 file:delete
  // 【2026-12-30 双端对齐】按 Tab 取权限；旧夹具未给 canDeleteFile/canDeleteFabushi 时回退 data.canDelete
  const canDeleteForTab = data.activeTab === '法布施'
    ? (data.canDeleteFabushi === undefined ? data.canDelete : data.canDeleteFabushi)
    : (data.canDeleteFile === undefined ? data.canDelete : data.canDeleteFile)
  const showDelete = data.activeTab === '法布施'
    ? Boolean(canDeleteForTab && canMutateOwnTab && (rowPerms ? rowPerms.includes('delete') : true))
    : Boolean(canDeleteForTab && canMutateOwnTab && (actionPerms.includes('delete') || isOwn))
  const showShare = Boolean(data.canShare && canMutateOwnTab && data.activeTab !== '公共' && (actionPerms.includes('share') || isOwn))
  // 【需求A】行内按钮全部收进「⋯」半屏面板;打开保留为整行首选操作(点行=打开)
  const sheetActions = [{ key: 'open', label: '打开' }]
  if (showDownload) sheetActions.push({ key: 'download', label: '下载' })
  // 【2026-11-06 用户令"加一个可以修改文件名称的"】重命名=file:edit+夹 edit(后端与 replace 同门
  // checkFile P_RENAME); 【11-08 审计项3】码前置; 【2026-11-10 用户令"A"】∨ 是我传的(本人短路)
  // 【修复 2026-11-11 验收发现】文件夹树回填 perms 是权限终版细词(rename/replace),
  // 此前只认旧 'edit' 伞词 → 勾了"改名"的夹里非本人文件的重命名入口恒不出现(仅 isOwn 兜底);
  // 兼容双词表: 'edit' ∨ 'rename' 均放行; 【T2-MP】行级 rowPerms 优先(公共根目录类型授权直达)
  if (data.canEditFile && (actionPerms.includes('edit') || actionPerms.includes('rename') || isOwn)) sheetActions.push({ key: 'rename', label: '重命名' })
  if (showShare) sheetActions.push({ key: 'share', label: '分享' })
  if (showDelete) sheetActions.push({ key: 'delete', label: '删除', danger: true })
  const sizePrefix = item.size && item.size !== '-' ? `${item.size} · ` : ''
  // 【2026-11-07 用户报障"上传里面的图片缺少预览"】行首缩略图原只在四项服务页签构建(10-26 批口径),
  //   公共/私人/分享给我页签的图片行永远只有类型色块——上传默认落公共/私人, 用户传完图看不到预览。
  //   改为全页签构建; dlToken 未就绪时 withDownloadToken 返空串=仍退化为类型色块(不破图)。
  //   token 装载前置见 loadFiles(ensureDlToken 后再渲染)。
  const rowThumbUrl = isImageRow(item)
    ? withDownloadToken(getDownloadUrl({ id: item.id, ossKey: item.ossKey || item.fileUrl }, true), data.dlToken || '')
    : ''
  // 【2026-11-08 图片预览可靠性】binderror 失败表: 该行缩略已加载失败(401/网络/坏图)时
  // 保持退化类型色块, 防止搜索/翻页重建视图后又闪一次破图(token 换新时失败表清空可自愈)
  const thumbFailed = Boolean(data.rowThumbFailed && item.id != null && data.rowThumbFailed[item.id])
  return {
    ...item,
    showRowThumb: Boolean(rowThumbUrl) && !thumbFailed,
    rowThumbUrl,
    typeText: item.type || 'FILE',
    nameText: item.name || '未命名文件',
    folderText: item.folder || '未分类',
    sizeText: item.size || '-',
    uploaderNameText: item.uploaderName || '—',
    updatedAtText: formatDateTimeText(item.updatedAt),
    // 【需求A】meta 拆两段: 行内只放 大小·时间(与名字同区), 文件夹·上传人放次要位
    metaBrief: `${sizePrefix}${formatDateTimeText(item.updatedAt)}`,
    metaExtra: `${item.folder || '未分类'} · ${item.uploaderName || '—'}`,
    bucket: parseUpdatedBucket(item.updatedAt),
    canDownload: showDownload,
    sheetActions
  }
}

/** 演示模式判定（页面模块级使用，app 未就绪时按非演示处理） */
function isDemoMode() {
  const app = typeof getApp === 'function' && getApp()
  return Boolean(app && app.globalData && app.globalData.demoMode)
}

// 【F3/F6】演示模式 Tab 归属规则: 列表过滤与 Tab 计数共用同一判定,
// 不再出现"公共计数 0 但列表明明有条目"。演示数据没有 scope/分享关系:
// 公共与私人共用非激励文件, 分享给我没有可展示的分享数据
function demoFileMatchesTab(item, activeTab) {
  if (activeTab === '四项服务') return item.folder === '激励资料'
  if (activeTab === '法布施') return false
  if (activeTab === '分享给我') return false
  return item.folder !== '激励资料'
}

function buildFileView(data) {
  const tabs = (data.tabs || []).map((item) => ({
    key: item,
    label: item,
    activeClass: data.activeTab === item ? 'active' : '',
    countText: String((data.tabCounts && data.tabCounts[item]) || 0)
  }))
  const files = (data.filteredFiles || []).map((item, index) => ({ ...buildFileRowView(item, data), flatIndex: index }))
  const folders = data.folders || []
  const hasActiveFolder = Boolean(data.activeFolderName)
  const hasManageFolders = folders.length > 0
  // 【mp-4】上传入口同样按当前夹 upload 权限收敛（后端 upload 会校验文件夹 P_UPLOAD）
  const showUploadAction = Boolean(data.canUpload && (data.folderPerms || []).includes('upload') && (data.activeTab === '公共' || data.activeTab === '私人'))
  const loading = Boolean(data.loading)
  // 【需求A】时间分组(今天/本周/更早),每组带 flatIndex 锚回 filteredFiles 供既有处理器复用
  const fileGroups = FILE_GROUP_ORDER.map((label) => {
    const groupFiles = files.filter((item) => item.bucket === label)
    return { key: label, label, count: groupFiles.length, files: groupFiles }
  }).filter((group) => group.count > 0)
  // 【分页 2026-10-18】条数优先用服务端 total；拿不到时退回本页条数
  const totalFiles = Number(data.total)
  const fileCount = Number.isFinite(totalFiles) && totalFiles > 0 ? totalFiles : files.length
  const isIncentiveTab = data.activeTab === '四项服务'
  const isFabushiTab = data.activeTab === '法布施'
  // 【FILE-FABU-FOLDER-001】法布施 tab 显示两个系统夹(书籍/分享心得, 只读浏览不可管理)
  const showFolderCard = !isIncentiveTab && data.activeTab !== '分享给我'
  return {
    showUploadAction,
    tabs,
    folderTitle: data.activeFolderName || '常用文件夹',
    folderCountText: `${folders.length} 个文件夹`,
    showFolderList: !hasActiveFolder,
    showClearFolder: hasActiveFolder,
    breadcrumbText: hasActiveFolder ? `全部文件 › ${data.activeFolderName}` : '',
    listTitle: isIncentiveTab ? '四项服务文件' : (hasActiveFolder ? '' : '最近文件'),
    showFolderCard,
    folders,
    // 【PR-04】兜底文件夹卡片（客户文档/团队共享）仅演示模式显示；真实模式空就是空
    showFallbackFolders: !folders.length && isDemoMode(),
    showManageFolders: hasManageFolders,
    showManageEmpty: !hasManageFolders,
    fileGroups,
    files,
    fileCountText: `共 ${fileCount} 个文件`,
    showFileList: files.length > 0,
    showEmpty: files.length === 0 && !data.previewVideoPath && !loading,
    // 首屏加载文案；翻页状态由 <pager loading> 承载
    showLoading: loading && files.length === 0,
    pagerLoading: loading,
    loadingText: '加载中...'
  }
}

Page({
  data: { keyword: '', activeTab: '公共', activeFolderId: '', activeFolderName: '', tabs: ['公共', '私人', '四项服务', '法布施', '分享给我'], tabCounts: { 公共: 0, 私人: 0, 四项服务: 0, 法布施: 0, 分享给我: 0 }, folders: [], files: [], filteredFiles: [], capacity: { used: '-', total: '-', percent: 0, hint: '存储统计加载中' }, canUpload: false, canDelete: false, canShare: false, canEditFile: false, canManageFolder: false, canDevUploadSmoke: false, uploading: false, loaded: false, loading: false, page: 1, pageSize: 10, total: 0, folderPerms: [], folderDownloadable: 1, previewing: false, dlToken: '', previewVideoPath: '', actionSheet: { visible: false, index: -1, name: '', actions: [] }, sharePicker: { visible: false, fileId: '', fileName: '', keyword: '', users: [], loading: false, submitting: false }, storageApplyInfo: { enabled: false, canApply: false, reason: '', used: 0, quota: 0, maxQuota: 0, allowDecrease: false }, storageApplyForm: { visible: false, submitting: false, quotaInput: '', reasonInput: '', errorText: '' }, storageApplyView: buildStorageApplyView({}), folderSelect: { visible: false, mode: 'album', folders: [], selectedId: '', selectedName: '根目录', rootLocked: false, rootLockText: '', emptyText: '当前分类暂无文件夹，将上传到根目录' }, renameModal: { visible: false, id: '', input: '' }, fileView: buildFileView({ tabs: ['公共', '私人', '四项服务', '法布施', '分享给我'], tabCounts: { 公共: 0, 私人: 0, 四项服务: 0, 法布施: 0, 分享给我: 0 }, folders: [], filteredFiles: [], activeTab: '公共', activeFolderName: '', previewVideoPath: '', total: 0 }) },

  setFileData(patch) {
    const nextData = { ...this.data, ...patch }
    // 【mp-4】文件夹 ACL/下载开关随数据一起回填到视图，行按钮只按这里的最终权限显隐
    const permissionState = this.resolveFolderPermissions(nextData)
    this.setData({
      ...patch,
      folderPerms: permissionState.perms,
      folderDownloadable: permissionState.downloadable,
      // 【2026-11-08 图片预览可靠性】行缩略失败表(页内实例态)随视图重建传入, 退化态跨重建保持
      fileView: buildFileView({ ...nextData, ...permissionState, rowThumbFailed: this._rowThumbFailed || {} }),
      storageApplyView: buildStorageApplyView(nextData)
    })
  },

  // 【D1-A】扩容弹窗表单/入口信息独立更新, 避免输入时重建整个文件列表视图
  setStorageApplyForm(patch) {
    const storageApplyForm = { ...this.data.storageApplyForm, ...patch }
    this.setData({
      storageApplyForm,
      storageApplyView: buildStorageApplyView({ ...this.data, storageApplyForm })
    })
  },

  setStorageApplyInfo(info) {
    const storageApplyInfo = normalizeStorageApplyInfo(info)
    this.setData({
      storageApplyInfo,
      storageApplyView: buildStorageApplyView({ ...this.data, storageApplyInfo })
    })
  },

  // 【D1-A】扩容资格独立加载: 不阻塞文件列表/文件夹树, 失败时隐藏入口(与 PC loadStorageApplyInfo 同口径)
  loadStorageApplyInfo() {
    if (getApp().globalData.demoMode) return
    return getStorageApplyInfo().then((info) => {
      if (info) this.setStorageApplyInfo(info)
    }).catch(() => { /* 无权限/接口异常: 不展示申请入口 */ })
  },

  /** 当前 Tab/文件夹的有效权限：根目录沿用 PC useFilePage 的默认口径，
   *  选中文件夹时使用 getFolderTree 返回的该夹 perms/downloadable（管理员 perms 为全量）。 */
  resolveFolderPermissions(data) {
    if (data.activeTab === '四项服务' || data.activeTab === '分享给我' || data.activeTab === '法布施') {
      return { perms: ['view', 'download'], downloadable: 1 }
    }
    if (!data.activeFolderId) {
      if (isDemoMode() || isAdmin()) return { perms: ALL_FOLDER_PERMS, downloadable: 1 }
      // 【11-08 审计项1】公共+根目录+非管理员: 上传预禁用——后端 FileService.upload 对该组合
      // 必拒(公共根目录文件仅管理员可上传), 根目录 perms 不再含 upload, 上传入口(含面板门禁)先收敛。
      return data.activeTab === '公共'
        ? { perms: ['view', 'download'], downloadable: 1 }
        : { perms: ALL_FOLDER_PERMS, downloadable: 1 }
    }
    if (isDemoMode()) return { perms: ALL_FOLDER_PERMS, downloadable: 1 }
    const folder = (data.folders || []).find((item) => String(item.id) === String(data.activeFolderId))
    return {
      perms: folder && Array.isArray(folder.perms) ? folder.perms : [],
      downloadable: folder && folder.downloadable === 0 ? 0 : 1
    }
  },

  hasFolderPermission(action) {
    return (this.data.folderPerms || []).includes(action)
  },

  // 【T2-MP 2026-11-12】行级优先判定(与 buildFileRowView 同构): 行 perms 存在即按行级,
  // 缺失回退页级夹 perms——公共根目录的类型授权对象不再被页级防御检查拦住(按钮亮而点击被拒)。
  hasRowPermission(item, action) {
    const src = Array.isArray(item && item.perms) ? item.perms : (this.data.folderPerms || [])
    return src.includes(action)
  },

  canDownloadItem(item) {
    // 【2026-12-29】全局码前置：与 PC FileTable、后端 download-token（file:download）同口径
    if (!(getApp().globalData.demoMode || hasPermission('file:download'))) return false
    // 【T2-MP】下载防御同步行级优先(行 perms 有判定时不再受页级夹开关/夹词误拦)
    if (Array.isArray(item && item.perms)) return item.perms.includes('download') && item.canDownload !== false
    if (this.data.folderDownloadable === 0 || !this.hasFolderPermission('download')) return false
    return !item || item.canDownload !== false
  },

  onLoad() {
    if (!requireLogin()) return
    // 【F5】冷启动 permissions 由 app.onShow 的 /auth/info 异步回填: 有在途请求先等它落地,
    // 否则 permission 尚未回填时直接判 file:view 会把合法用户误踢回首页
    whenAuthReady().then(() => this.initPage())
  },

  initPage() {
    if (!getApp().globalData.demoMode && !(isAdmin() || hasPermission('file:view'))) {
      wx.showToast({ title: '没有文件查看权限', icon: 'none' })
      wx.switchTab({ url: '/pages/home/index' })
      return
    }
    const globalData = getApp().globalData
    const apiBaseUrl = globalData.apiBaseUrl || ''
    // Dev-only smoke guard — runtime environment whitelist (fail-closed):
    // 1. non-demo mode
    // 2. local/intranet API address whitelist
    // 3. runtime envVersion === 'develop' only (via wx.getAccountInfoSync)
    //    trial / release / undefined / API missing → fail-closed (hidden)
    let isDevelopEnv = false
    try {
      const accountInfo = wx.getAccountInfoSync()
      isDevelopEnv = accountInfo && accountInfo.miniProgram && accountInfo.miniProgram.envVersion === 'develop'
    } catch (_) { /* API missing or unavailable → fail-closed */ }
    const isLocalApi = /^https?:\/\/(127\.0\.0\.1|localhost|192\.168\.|10\.|172\.(1[6-9]|2\d|3[0-1])\.)/.test(apiBaseUrl)
    const canDevUploadSmoke = !globalData.demoMode && isLocalApi && isDevelopEnv
    // 【2026-12-29】文件夹细码对齐后端/PC：create/rename/delete 各自 OR folder:manage（不再只认 manage）
    const folderAdmin = globalData.demoMode || isAdmin()
    const canCreateFolder = folderAdmin || hasPermission('file:folder:create') || hasPermission('file:folder:manage')
    const canRenameFolder = folderAdmin || hasPermission('file:folder:rename') || hasPermission('file:folder:manage')
    const canDeleteFolder = folderAdmin || hasPermission('file:folder:delete') || hasPermission('file:folder:manage')
    const canManageFolder = canCreateFolder || canRenameFolder || canDeleteFolder
    const canDeleteFile = !globalData.demoMode && (isAdmin() || hasPermission('file:delete'))
    const canDeleteFabushi = !globalData.demoMode && (isAdmin() || hasPermission('fabushi:file:delete'))
    this.setFileData({ canUpload: globalData.demoMode || isAdmin() || hasPermission('file:upload'), canDeleteFile, canDeleteFabushi, canDelete: !globalData.demoMode && (isAdmin() || hasPermission('file:delete') || hasPermission('fabushi:file:delete')), canShare: !globalData.demoMode && (isAdmin() || hasPermission('file:share')), canEditFile: globalData.demoMode || isAdmin() || hasPermission('file:edit'), canCreateFolder, canRenameFolder, canDeleteFolder, canManageFolder, canDevUploadSmoke })
    this._permVersion = permissionRefresh.getVersion()
    this.loadFiles()
    this.loadStorageApplyInfo()
  },

  onPermissionChanged() {
    this._lastShowTs = 0
    this.initPage()
  },

  onShow() {
    // 【2026-11-16 tabBar 调整】文件管理已移入应用中心，不再是 tab 页，无需同步 tabBar 选中态。
    if (this._permVersion !== permissionRefresh.getVersion()) {
      this._lastShowTs = 0
      this.initPage()
      return
    }
    // 【M20】onShow 防重入：列表请求进行中则跳过本次刷新，避免每次返回页面叠加并发请求
    // 【容量止血 2026-10-05】再加 30s 节流：回流 3 个请求的放大器之一；30s 内回流不重拉，
    // 上传/删除成功后的显式刷新路径不受影响（只拦 onShow 重入）。
    // 【PR-12 契约修复 2026-10-07】写后回流的强制刷新: folder-form 重命名成功后置
    // globalData.forceRefresh.files, 此处命中即清标记并把 _lastShowTs 归零 —— 绕过 30s 节流一次。
    // "写完回来立刻见结果"是 PR-12 契约, 节流只拦纯回流的流量放大,不拦写后回流。
    const forceRefresh = getApp().globalData.forceRefresh
    if (forceRefresh && forceRefresh.files) {
      forceRefresh.files = false
      this._lastShowTs = 0 // 归零使下方 throttled 判定为 false(绕过节流一次), 刷新后 _lastShowTs 重新起算
    }
    const now = Date.now()
    const throttled = now - (this._lastShowTs || 0) < 30000
    if (!throttled) this._lastShowTs = now
    if (this.data.loaded && !this._filesLoading && !throttled) this.loadFiles()
  },

  async loadFiles(options = {}) {
    // 【2026-12-29 P2】请求序号在入口就递增：切到四项服务(激励)分支也要让在途的普通列表响应作废
    const requestSeq = (this._filesReqSeq = (this._filesReqSeq || 0) + 1)
    // 【分页 2026-10-18】最近文件改为显式分页：默认回到第 1 页（筛选/上传/删除后刷新），
    // pager 翻页时显式传 page/pageSize；每次只替换当前页数据，不再触底追加。
    const requestedPage = Number(options.page)
    const page = Number.isFinite(requestedPage) && requestedPage > 0 ? Math.floor(requestedPage) : 1
    const requestedSize = Number(options.pageSize)
    const pageSize = Number.isFinite(requestedSize) && requestedSize > 0 ? Math.floor(requestedSize) : (Number(this.data.pageSize) || 10)
    if (getApp().globalData.demoMode) {
      const folders = readDemoFolders()
      // 演示模式没有服务端分页：先按当前文件夹/Tab/关键字过滤全量，再本地切当前页
      const baseFiles = this.data.activeFolderName
        ? demoFiles.filter((item) => item.folder === this.data.activeFolderName)
        : demoFiles
      const matched = this.filterFiles(baseFiles, this.data)
      const total = matched.length
      const totalPages = Math.max(1, Math.ceil(total / pageSize))
      const safePage = Math.min(page, totalPages)
      const start = (safePage - 1) * pageSize
      const files = matched.slice(start, start + pageSize)
      this.setFileData({ folders, files, filteredFiles: files, capacity: demoCapacity, tabCounts: this.demoTabCounts(demoFiles), loaded: true, loading: false, page: safePage, pageSize, total })
      return
    }
    // 四项服务 tab：文件行要带客户/人员/时间做检索，改用激励记录接口摊平文件；
    // 无 incentive:view 时退回通用文件接口（仅文件名检索），避免空 tab。
    if (this.data.activeTab === '四项服务' && hasPermission('incentive:view')) {
      return this.loadIncentiveFiles(page, pageSize)
    }
    // 【M20】请求序号守卫：Tab/筛选/翻页快速切换时，慢返回的旧响应直接丢弃，防止覆盖新列表
    this._filesLoading = true
    let folders = this.data.folders
    let files = []
    let total = 0
    let capacity = this.data.capacity
    let failed = false
    this.setFileData({ loading: true, page, pageSize })
    try {
      const folderScope = this.activeFileScope()
      const [folderResponse, storageInfo] = await Promise.all([
        // 【体检 P1 2026-10-12】带 scope 请求: 后端缺省只回公共树, 私人 Tab 此前恒空
        // 【FILE-FABU-FOLDER-001】法布施 tab 同样带 scope=fabushi(两系统夹)
        getFolders(this.data.activeTab === '公共' || this.data.activeTab === '私人' || this.data.activeTab === '法布施' ? folderScope : undefined),
        getStorageInfo().catch((error) => {
          showError(error, '存储统计加载失败')
          return null
        })
      ])
      if (storageInfo) capacity = normalizeCapacity(storageInfo)
      // request 已解包 Result.data；兼容数组与旧式 {data|records} 两种返回形态
      const rawFolders = Array.isArray(folderResponse) ? folderResponse : (folderResponse?.data || folderResponse?.records || [])
      // 【体检 P1 2026-10-12】树只映射顶层会丢子夹(公共子文件夹不可见)——递归展平为芯片列表,
      // 子夹名前加「·」标识层级, 点按仍按各自 id 进入
      // 【mp-4】保留每个夹的 perms/downloadable，选中夹后用于收敛行内操作
      const flattenFolders = (list, depth, out) => {
        (list || []).forEach((f) => {
          // 【F1】展示名(「· 」层级标记)与真实名分离: rawName 用于重命名提交,
          // 否则前缀会被当成名字发到接口, 后端只 trim 会永久落库脏名
          const rawName = f.name || f.folderName || '未命名文件夹'
          out.push({
            id: f.id,
            name: (depth > 0 ? '· ' : '') + rawName,
            rawName,
            perms: Array.isArray(f.perms) ? f.perms : [],
            downloadable: f.downloadable
          })
          if (f.children && f.children.length) flattenFolders(f.children, depth + 1, out)
        })
        return out
      }
      folders = (this.data.activeTab === '公共' || this.data.activeTab === '私人' || this.data.activeTab === '法布施')
        ? flattenFolders(rawFolders.filter((item) => item.folderType === folderScope), 0, [])
        : []
      const fileResponse = this.data.activeTab === '分享给我'
        ? await getSharedToMe(this.buildFileListParams({ current: page, size: pageSize }))
        : await getFileList(this.buildFileListParams({ current: page, size: pageSize }))
      files = pageRecords(fileResponse)
      total = pageTotal(fileResponse)
    } catch (error) {
      failed = true
      folders = []
      files = []
      // 【PR-04】真实模式失败：报错 + 空列表（空态样式），不再显示演示数据
      // 【M20】已被更新请求取代的旧失败不再弹错（新请求的结果会接管界面）
      capacity = { used: '-', total: '-', percent: 0, hint: '存储统计暂未同步' }
      if (requestSeq === this._filesReqSeq) {
        showErrorWithRetry(error, '文件加载失败，请重试', () => this.loadFiles({ page, pageSize }))
      }
    } finally {
      if (requestSeq === this._filesReqSeq) this._filesLoading = false
    }
    if (requestSeq !== this._filesReqSeq) return
    const folderNames = folderNameLookup(folders)
    const normalizedFiles = files.map((item, index) => this.normalizeFile(item, index, folderNames))
    // 【2026-11-07 缩略图全页签】公共/私人页签此前不装 dlToken(只在四项服务路径装载), 行首缩略 URL
    //   拿不到 token 恒退化色块——渲染前 ensureDlToken(缓存 promise 秒回; 失败返空=优雅退化不阻塞列表)
    await this.ensureDlToken().catch(() => '')
    if (requestSeq !== this._filesReqSeq) return
    // 分页替换语义：只保留当前页；flatIndex 由 buildFileView 按 filteredFiles 重新编号
    this.setFileData({ folders, files: normalizedFiles, filteredFiles: this.filterFiles(normalizedFiles), capacity, loaded: true, loading: false, page, pageSize, total: failed ? 0 : total })
    if (!failed && page === 1) this.loadTabCounts()
  },

  /** 四项服务文件：一次拉取激励记录，摊平为客户/人员/时间可检索的文件行；分页与搜索均在本地完成 */
  loadIncentiveFiles(page = 1, pageSize = this.data.pageSize || 10) {
    // 【2026-12-29 P2】与 loadFiles 共用同一个请求序号（切 tab 时两类路径互相作废）
    const requestSeq = (this._filesReqSeq = (this._filesReqSeq || 0) + 1)
    this._filesLoading = true
    this.setFileData({ loading: true, page: 1, folders: [] })
    // 【列表小图】行缩略 URL 需短时效下载 token(1h, <image> 无法带鉴权头), 与记录拉取并行
    const tokenReady = this.ensureDlToken()
    // 【P4.1 2026-11-27】四项服务页也要行级 perms：请后端在每条记录附 fileAccess（uploaderId+perms），
    // 否则 buildFileRowView 会把本页当只读，配置了改名/删除也不出现按钮。
    return getCustomerRecords({ withFilePerms: true }).then((groups) => {
      if (requestSeq !== this._filesReqSeq) return
      const rows = buildIncentiveFileRows(Array.isArray(groups) ? groups : [])
      this._incentiveFileRows = rows
      // 【性能 2026-10-27】行缓存时间戳: 页内 tab 切换在 30s 窗内复用, 不再每次全量重拉
      this._incentiveRowsTs = Date.now()
      // Tab 徽标与可检索文件行同口径，避免徽标 1727、列表 1829 的错位
      this.setFileData({ tabCounts: { ...this.data.tabCounts, '四项服务': rows.length } })
      return tokenReady.then(() => {
        if (requestSeq !== this._filesReqSeq) return
        this.applyIncentiveFileFilter(page, pageSize)
      })
    }).catch((error) => {
      if (requestSeq !== this._filesReqSeq) return
      this._incentiveFileRows = []
      this.setFileData({ loading: false, files: [], filteredFiles: [], total: 0, page: 1 })
      showErrorWithRetry(error, '四项服务文件加载失败', () => this.loadIncentiveFiles(1, pageSize))
    }).finally(() => {
      if (requestSeq === this._filesReqSeq) this._filesLoading = false
    })
  },

  /** 下载 token(列表行缩略 URL 用): 页内缓存, 失败返回空串=行首退化为类型色块(不阻塞)。
      【2026-10-27 深度检查修复】缓存加用户维度: tabBar 页实例常驻, 换号后 onLoad 不重跑,
      旧账号 token 会让缩略图整批 401——对齐轻量页口径(currentUser 变化即重取)。
      【2026-11-08 图片预览可靠性】缓存加时效: 命中超 50 分钟(DL_TOKEN_FRESH_MS, 后端
      TTL=1h 留 10 分钟余量)即视为失效重取——本页是 tabBar 常驻实例, 此前命中分支不判
      时效, 常驻超 1h 后行缩略/整组预览直链全 401; 重取期间与失败均保留 data 里的旧
      token(聊胜于无, 时间戳不刷新=下次动作仍会重试)。 */
  ensureDlToken() {
    if (getApp().globalData.demoMode) return Promise.resolve('')
    const user = getApp().globalData.currentUser
    const userId = user ? (user.id != null ? user.id : user.username) : null
    if (this._dlTokenUserId != null && this._dlTokenUserId !== userId) {
      this._dlTokenUserId = userId
      this._dlTokenPromise = null
      this._dlTokenIssuedAt = 0
      if (this.data.dlToken) this.setData({ dlToken: '' })
    } else if (this._dlTokenUserId == null) {
      this._dlTokenUserId = userId
    }
    if (this.data.dlToken && Date.now() - (this._dlTokenIssuedAt || 0) <= DL_TOKEN_FRESH_MS) {
      return Promise.resolve(this.data.dlToken)
    }
    if (this._dlTokenPromise) return this._dlTokenPromise
    this._dlTokenPromise = getDownloadToken().then((result) => {
      this._dlTokenPromise = null
      const token = (result && (result.token || (result.data && result.data.token))) || ''
      if (token) {
        this._dlTokenIssuedAt = Date.now()
        if (token !== this.data.dlToken) {
          // token 换新: 行缩略失败表清空, 重建的行带新 token 重试(此前 401 的缩略可自愈)
          this._rowThumbFailed = {}
          this.setData({ dlToken: token })
        }
        return token
      }
      // 空响应: 保留旧 token(聊胜于无), 不刷新时间戳(下次动作仍会重试)
      return this.data.dlToken || ''
    }).catch(() => {
      this._dlTokenPromise = null
      // 【2026-11-08 图片预览可靠性】请求失败保留旧 token(聊胜于无)
      return this.data.dlToken || ''
    })
    return this._dlTokenPromise
  },

  applyIncentiveFileFilter(page = 1, pageSize = this.data.pageSize || 10, keywordOverride) {
    const keyword = String(keywordOverride !== undefined ? keywordOverride : (this.data.keyword || '')).trim().toLowerCase()
    const all = this._incentiveFileRows || []
    // 【性能 2026-10-27】行进列时已预建 _search 小写索引, 键入只做 includes(原每键重拼 ~1700 行整串)
    const filtered = !keyword ? all : all.filter((item) => (item._search || '').includes(keyword))
    const size = pageSize > 0 ? pageSize : 10
    const total = filtered.length
    const totalPages = Math.max(1, Math.ceil(total / size))
    const safePage = Math.min(Math.max(1, page || 1), totalPages)
    const start = (safePage - 1) * size
    const rows = filtered.slice(start, start + size)
    this.setFileData({ folders: [], files: rows, filteredFiles: rows, loaded: true, loading: false, page: safePage, pageSize: size, total })
  },

  // 【分页 2026-10-18】翻页改由 <pager> 显式驱动，触底不再追加请求
  onReachBottom() {},

  // 【分页 2026-10-18】pager 事件 detail={page,pageSize}: 上一页/下一页/切换 10/30 条
  onPagerChange(event) {
    const detail = (event && event.detail) || {}
    const page = Math.max(1, Number(detail.page) || 1)
    const pageSize = Number(detail.pageSize) || this.data.pageSize || 10
    if (this.data.activeTab === '四项服务' && this._incentiveFileRows) {
      this.applyIncentiveFileFilter(page, pageSize)
      return
    }
    this.loadFiles({ page, pageSize })
  },

  activeFileScope() {
    // 【对齐 PC 2026-09-20】公共=public / 私人=private / 四项服务=incentive, 分享给我走独立接口
    if (this.data.activeTab === '公共') return 'public'
    if (this.data.activeTab === '四项服务') return 'incentive'
    if (this.data.activeTab === '法布施') return 'fabushi'
    return 'private'
  },

  buildFileListParams(extra = {}) {
    const params = {
      current: this.data.page || 1,
      size: this.data.pageSize || 10,
      keyword: this.data.keyword.trim() || undefined,
      ...extra
    }
    if (this.data.activeTab !== '分享给我') params.scope = this.activeFileScope()
    if (this.data.activeFolderId && (this.data.activeTab === '公共' || this.data.activeTab === '私人')) params.folderId = this.data.activeFolderId
    return params
  },

  demoTabCounts(files = demoFiles) {
    // 【F6】计数与 filterFiles 共用 demoFileMatchesTab, 保证"看到几条 = 显示几条"
    return (this.data.tabs || []).reduce((counts, tab) => {
      counts[tab] = files.filter((item) => demoFileMatchesTab(item, tab)).length
      return counts
    }, {})
  },

  async loadTabCounts() {
    if (getApp().globalData.demoMode) {
      // 【分页】Tab 计数始终按演示全量统计，不能只数当前页
      this.setFileData({ tabCounts: this.demoTabCounts(demoFiles) })
      return
    }
    try {
      const [publicFiles, privateFiles, incentiveFiles, fabushiFiles, sharedCount] = await Promise.all([
        getFileList({ current: 1, size: 1, scope: 'public' }),
        getFileList({ current: 1, size: 1, scope: 'private' }),
        getFileList({ current: 1, size: 1, scope: 'incentive' }),
        getFileList({ current: 1, size: 1, scope: 'fabushi' }),
        getSharedToMeCount()
      ])
      this.setFileData({
        tabCounts: {
          公共: pageTotal(publicFiles),
          私人: pageTotal(privateFiles),
          四项服务: pageTotal(incentiveFiles),
          法布施: pageTotal(fabushiFiles),
          分享给我: Number((sharedCount && (sharedCount.data ?? sharedCount)) || 0)
        }
      })
    } catch (error) {
      showError(error, '文件数量加载失败')
    }
  },

  normalizeFile(item, index, folderNames) {
    const name = item.name || item.fileName || '未命名文件'
    const extension = name.includes('.') ? name.split('.').pop().toUpperCase() : 'FILE'
    return {
      id: item.id || '',
      name,
      type: extension,
      size: typeof item.fileSize === 'number' ? bytesToSize(item.fileSize) : (item.fileSize || item.size || '-'),
      // 【F2】列表接口只回 folderId: 按已加载文件夹树反查真实夹名(缺失时给明确占位)
      folder: item.folderName || resolveFolderText(item.folderId, folderNames),
      folderId: item.folderId || '',
      fileScope: item.fileScope || '',
      uploaderId: item.uploaderId || '',
      uploaderName: item.uploaderName || item.uploader || item.createByName || '—',
      updatedAt: item.updateTime || item.updatedAt || '',
      ossKey: item.ossKey || item.fileKey || item.path || '',
      fileUrl: item.fileUrl || item.url || '',
      canDownload: normalizeDownloadable(item),
      // 【MP-PERMS-001 2026-11-18】保留行级 perms，视图/按钮与 PC 同源判定
      // 【2026-12-29 P1-8】服务端未给 perms（如「分享给我」行）时保留 undefined，让视图回退页级 folderPerms；不能强转成 [] 把默认权限盖掉
      perms: Array.isArray(item.perms) ? item.perms
        : (item.perms == null || item.perms === '' ? undefined : String(item.perms).split(',').filter(Boolean)),
      tone: extension === 'PDF' ? 'red' : extension === 'XLS' ? 'green' : 'blue',
      demoId: item.id || `file-${index}`
    }
  },

  filterFiles(files = this.data.files, context = this.data) {
    // 【2026-11-06 用户令"全局检索"】真实模式列表已按 scope+keyword 服务端全局过滤
    // (文件名∨上传人∨所在文件夹, FileService.applyGlobalKeyword), 本地不得按文字二次筛选——
    // 否则上传人/文件夹命中的服务端结果会被 name+folder 文字法筛掉; 文字法仅演示模式(无服务端)使用
    if (!getApp().globalData.demoMode) return files
    const keyword = String(context.keyword || '').trim().toLowerCase()
    return files.filter(item => {
      // 【F3】Tab/keyword 从 context 读取本次变更后的值: 直接读 this.data 会拿到旧值(慢一拍)
      const matchesTab = demoFileMatchesTab(item, context.activeTab)
      return matchesTab && (!keyword || `${item.name}${item.folder}`.toLowerCase().includes(keyword))
    })
  },

  onKeywordInput(event) {
    const keyword = event.detail.value
    if (this.data.activeTab === '四项服务' && this._incentiveFileRows) {
      // 四项服务：客户/人员/时间/文件名都在本地行上，输入即筛选
      this.setFileData({ keyword })
      this.applyIncentiveFileFilter(1, this.data.pageSize, keyword)
      return
    }
    if (getApp().globalData.demoMode) {
      // 【分页】演示模式本地分页: 关键字即时生效, 回到第 1 页按全量重算
      this.setFileData({ keyword })
      this.loadFiles({ page: 1 })
      return
    }
    // 【F3】用新关键词过滤当前页显示: 先 setData 再 filterFiles 会漏掉刚输入的最后一个字符;
    // 真实模式仍等「搜索」确认后再按关键字请求第 1 页
    this.setFileData({ keyword, filteredFiles: this.filterFiles(this.data.files, { ...this.data, keyword }) })
  },
  searchFiles() {
    if (this.data.activeTab === '四项服务' && this._incentiveFileRows) {
      this.applyIncentiveFileFilter(1, this.data.pageSize)
      return
    }
    // 【分页】查询条件变化：重置到第 1 页重新拉取（demo 模式在 loadFiles 内本地分页）
    this.loadFiles({ page: 1 })
  },
  onTabTap(event) {
    const activeTab = event.currentTarget.dataset.tab
    // 【分页】切换 Tab 属于筛选变化：清空文件夹并回到第 1 页
    this.setFileData({ activeTab, activeFolderId: '', activeFolderName: '', page: 1, ...(activeTab === '四项服务' ? { keyword: '' } : {}) })
    // 【性能 2026-10-27】四项服务 tab 页内切换在缓存窗内复用已拉取的全量行(只重放本地过滤分页),
    // 不再每次点 tab 都全量重拉(生产 ~1700 文件行); 刷新/重试/写后回流仍走全量
    if (activeTab === '四项服务' && this.consumeIncentiveRowsCache()) return
    this.loadFiles({ page: 1 })
  },

  /** 四项服务行缓存(30s 窗, 与 onShow 节流同窗): 新鲜即重放本地过滤返回 true。
      行来自激励记录——上传/删除记录置 forceRefresh.incentive(归轻量页消费, 此处只读击穿不清除),
      文件域写置 forceRefresh.files(本页消费即清); 任一命中或缓存过期都回 false 走全量。 */
  consumeIncentiveRowsCache() {
    const flags = getApp().globalData.forceRefresh
    if (flags && flags.incentive) this._incentiveRowsTs = 0
    if (flags && flags.files) {
      flags.files = false
      this._incentiveRowsTs = 0
    }
    if (!this._incentiveFileRows || !this._incentiveFileRows.length) return false
    if (Date.now() - (this._incentiveRowsTs || 0) >= 30000) return false
    this.ensureDlToken().then(() => this.applyIncentiveFileFilter(1, this.data.pageSize))
    return true
  },
  openFolder(event) {
    const rawFolderId = event.currentTarget.dataset.id
    const folderId = rawFolderId && rawFolderId !== 'undefined' && rawFolderId !== 'null' ? rawFolderId : ''
    const folderName = event.currentTarget.dataset.name || ''
    // 【分页】进入文件夹属于筛选变化：回到第 1 页（demo 模式按 activeFolderName 本地过滤后切页）
    this.setFileData({ activeFolderId: folderId, activeFolderName: folderName, page: 1 })
    this.loadFiles({ page: 1 })
  },
  clearFolder() { this.setFileData({ activeFolderId: '', activeFolderName: '', page: 1 }); this.loadFiles({ page: 1 }) },
  // 【D1-A 2026-10-18】容量卡「申请扩容」:页面内自绘弹窗承载 总配额 + 理由 两个字段,
  // 提交复用审批 submit(type=storage, extraData={quota,reason}); 客户端不传 oldQuota
  openStorageApply() {
    if (getApp().globalData.demoMode) return wx.showToast({ title: '演示模式暂不支持扩容申请', icon: 'none' })
    const info = this.data.storageApplyInfo || {}
    if (!info.canApply) return wx.showToast({ title: info.reason || '当前暂不可申请扩容', icon: 'none' })
    if (!info.maxQuota) return wx.showToast({ title: '扩容上限信息暂不可用', icon: 'none' })
    this.setStorageApplyForm({ visible: true, submitting: false, quotaInput: '', reasonInput: '', errorText: '' })
  },
  closeStorageApply() {
    if (this.data.storageApplyForm.submitting) return
    this.setStorageApplyForm({ visible: false, errorText: '' })
  },
  onStorageQuotaInput(event) {
    this.setStorageApplyForm({ quotaInput: event.detail.value, errorText: '' })
  },
  onStorageReasonInput(event) {
    this.setStorageApplyForm({ reasonInput: event.detail.value, errorText: '' })
  },
  submitStorageApply() {
    const form = this.data.storageApplyForm || {}
    if (form.submitting) return
    const info = this.data.storageApplyInfo || {}
    if (!info.canApply) {
      this.setStorageApplyForm({ visible: false })
      return wx.showToast({ title: info.reason || '当前暂不可申请扩容', icon: 'none' })
    }
    const validation = validateStorageApplyInput(form, info)
    if (validation.error) return this.setStorageApplyForm({ errorText: validation.error })
    if (getApp().globalData.demoMode) return wx.showToast({ title: '演示模式暂不支持扩容申请', icon: 'none' })
    this.setStorageApplyForm({ submitting: true, errorText: '' })
    submitApproval({
      type: 'storage',
      extraData: JSON.stringify({ quota: validation.quota, reason: validation.reason })
    }).then(() => {
      this.setStorageApplyForm({ visible: false, submitting: false, quotaInput: '', reasonInput: '', errorText: '' })
      wx.showToast({ title: '扩容申请已提交', icon: 'success' })
      this.refreshStorageOverview()
    }).catch((error) => {
      this.setStorageApplyForm({ submitting: false, errorText: (error && error.message) || '提交失败，请稍后重试' })
      showError(error, '扩容申请提交失败')
    })
  },
  refreshStorageOverview() {
    if (getApp().globalData.demoMode) return
    getStorageInfo().then((info) => {
      if (info) this.setFileData({ capacity: normalizeCapacity(info) })
    }).catch((error) => showError(error, '存储统计加载失败'))
    this.loadStorageApplyInfo()
  },
  // 【弹窗化 2026-09-20】新建文件夹不再跳整页表单, showModal editable 一步完成; folderType 跟随当前 tab(与 PC 同参)
  openFolderForm() {
    if (this.data.activeTab !== '公共' && this.data.activeTab !== '私人') {
      return wx.showToast({ title: '当前分类不支持文件夹', icon: 'none' })
    }
    if (!this.data.canCreateFolder) return wx.showToast({ title: '没有新建文件夹权限', icon: 'none' })
    if (getApp().globalData.demoMode) return wx.showToast({ title: '演示模式不可新建文件夹', icon: 'none' })
    wx.showModal({
      title: '新建文件夹',
      editable: true,
      placeholderText: '输入文件夹名称',
      success: (result) => {
        const name = String(result.content || '').trim()
        if (!result.confirm || !name) return
        wx.showLoading({ title: '创建中' })
        // 【体检 H3 2026-10-12】带当前文件夹上下文(与上传同参): 浏览夹内时建的是子夹;
        // 根级传 0, 后端已把 0 归一化为根级哨兵(此前恒传 0 被 403)
        createFolder({ folderName: name, folderType: this.activeFileScope(), parentId: this.data.activeFolderId || 0 }).then(() => {
          wx.hideLoading()
          wx.showToast({ title: '已创建', icon: 'success' })
          this.data.activeFolderId
            ? this.openFolder({ currentTarget: { dataset: { id: this.data.activeFolderId, name: this.data.activeFolderName } } })
            : this.loadFiles()
        }).catch((error) => {
          wx.hideLoading()
          showError(error, '新建文件夹失败')
        })
      }
    })
  },
  openFolderActions(event) {
    // 【2026-11-05 用户令】权限设置入口撤除(MP 无 ACL 设置实操作), 菜单只留 重命名/删除
    const dataset = event.currentTarget.dataset || {}
    const actions = []
    if (this.data.canRenameFolder) actions.push({ key: 'rename', label: '重命名' })
    if (this.data.canDeleteFolder) actions.push({ key: 'delete', label: '删除' })
    if (!actions.length) return wx.showToast({ title: '没有文件夹管理权限', icon: 'none' })
    wx.showActionSheet({
      itemList: actions.map((item) => item.label),
      success: (result) => {
        const action = actions[result.tapIndex]
        if (!action) return
        const forwarded = { currentTarget: { dataset } }
        if (action.key === 'rename') this.openFolderEdit(forwarded)
        if (action.key === 'delete') this.removeFolder(forwarded)
      }
    })
  },
  openFolderEdit(event) {
    // 【F1】只提交真实名(rawName): 列表 name 可能带「· 」层级前缀, 前缀仅用于视图
    if (!this.data.canRenameFolder) return wx.showToast({ title: '没有文件夹重命名权限', icon: 'none' })
    const dataset = event.currentTarget.dataset || {}
    const name = dataset.rawName ? dataset.rawName : (dataset.name || '')
    wx.navigateTo({ url: `/pages/files/folder-form/index?id=${dataset.id}&name=${encodeURIComponent(name)}` })
  },
  removeFolder(event) {
    if (!this.data.canDeleteFolder) return wx.showToast({ title: '没有文件夹删除权限', icon: 'none' })
    const id = event.currentTarget.dataset.id
    const name = event.currentTarget.dataset.name || '该文件夹'
    if (!id) return
    wx.showModal({ title: '删除文件夹', content: `确认删除“${name}”？请先确认其中没有需要保留的文件。`, success: (result) => {
      if (!result.confirm) return
      if (getApp().globalData.demoMode) {
        removeDemoFolder(id)
        wx.showToast({ title: '已删除', icon: 'success' })
        return this.loadFiles()
      }
      deleteFolder(id).then(() => { wx.showToast({ title: '已删除', icon: 'success' }); this.loadFiles() }).catch((error) => showError(error, '删除失败'))
    } })
  },
  noop() {},
  uploadFile() {
    if (!this.data.canUpload) return wx.showToast({ title: '没有文件上传权限', icon: 'none' })
    if (getApp().globalData.demoMode) return wx.showToast({ title: '演示模式暂不上传文件', icon: 'none' })
    if (this.data.uploading) return
    // 【手机文件上传 2026-11-02 用户令"调用上传手机文件的接口"】三入口:
    // 手机文件(web-view H5 文件选择器,调起手机文件管理器)/从相册(chooseMedia)/从聊天(chooseMessageFile 原通道)
    // 【2026-11-06 用户令×3"先选择权限范围内的文件夹,然后上传文件"】三入口统一先选文件夹再选文件
    wx.showActionSheet({
      itemList: ['手机文件', '从相册选择', '从聊天选择'],
      success: (res) => {
        if (res.tapIndex === 0) return this.openFolderSelect({ mode: 'device' })
        if (res.tapIndex === 1) return this.openFolderSelect({ mode: 'album' })
        this.openFolderSelect({ mode: 'chat' })
      },
      fail: () => { /* 用户取消 */ }
    })
  },

  // 【2026-11-06 用户令×3】第一步: 选目标文件夹(权限范围内)。
  // 权限范围=本页已加载的文件夹树(getFolders(scope), 后端按权限过滤), 根目录恒可选;
  // 【2026-11-06 整体检查 O2】逐夹再按 upload 权过滤(与 showUploadAction 的 folderPerms 口径一致,
  //   perms 空视为不限制): 可见≠可传, 不给无权夹制造"选完文件才报上传失败"的死路;
  // 默认=当前浏览文件夹(PC UploadDialog selectedFolderId 同口径)
  openFolderSelect(options = {}) {
    // 【2026-11-06 整体检查 P3】面板行显示带「· 」层级前缀的 name(父子夹不再平排难分),
    // 选中目标名仍取 rawName(不带前缀入 toast/上传目标)
    const folders = (this.data.folders || [])
      .filter((item) => {
        const perms = Array.isArray(item.perms) ? item.perms : String(item.perms || '').split(',').filter(Boolean)
        return !perms.length || perms.includes('upload')
      })
      .map((item) => ({ id: String(item.id), name: item.name || item.rawName || '未命名文件夹', rawName: item.rawName || item.name || '未命名文件夹' }))
    // 【11-08 审计项1】公共+根目录+非管理员预禁用: 后端对无夹 public 上传必拒 403
    // (公共根目录文件仅管理员可上传)。根目录行置灰+点选提示; 默认选中回退到第一个可传文件夹。
    const rootLocked = this.activeFileScope() === 'public' && !isAdmin() && !getApp().globalData.demoMode
    let selectedId = this.data.activeFolderId ? String(this.data.activeFolderId) : ''
    if (rootLocked && !selectedId && folders.length) selectedId = folders[0].id
    const selectedName = folders.find((item) => item.id === selectedId) ? folders.find((item) => item.id === selectedId).rawName : (this.data.activeFolderName || '根目录')
    this.setData({
      folderSelect: {
        visible: true,
        mode: options.mode || 'album',
        folders,
        selectedId,
        selectedName,
        rootLocked,
        rootLockText: rootLocked ? '仅管理员' : '',
        emptyText: rootLocked ? '当前分类暂无可上传文件夹' : '当前分类暂无文件夹，将上传到根目录'
      }
    })
  },

  selectFolderItem(event) {
    const dataset = event.currentTarget.dataset || {}
    // 【11-08 审计项1】公共根目录(非管理员)预禁用: 点选即提示, 不给"选完文件才吃 403"的死路
    if (!dataset.id && this.data.folderSelect.rootLocked) {
      return wx.showToast({ title: '公共根目录仅管理员可上传，请选择文件夹', icon: 'none' })
    }
    this.setData({ 'folderSelect.selectedId': dataset.id === undefined ? '' : String(dataset.id), 'folderSelect.selectedName': dataset.name || '根目录' })
  },

  cancelFolderSelect() {
    this.setData({ 'folderSelect.visible': false })
    this._uploadTarget = null
  },

  // 【2026-11-06 用户令×3】第二步: 文件夹定死后才进入选文件; 相册/聊天选完直传该文件夹
  confirmFolderSelect() {
    const { selectedId, selectedName, mode } = this.data.folderSelect
    // 【11-08 审计项1】兜底: 面板仍停在选择态时再拦一次(公共+根目录+非管理员必拒)
    if (!selectedId && this.data.folderSelect.rootLocked) {
      return wx.showToast({ title: '公共根目录仅管理员可上传，请选择文件夹', icon: 'none' })
    }
    this.setData({ 'folderSelect.visible': false })
    this._uploadTarget = { id: selectedId || null, name: selectedName || '根目录' }
    if (mode === 'device') {
      // 手机文件入口: 带选定文件夹进 H5 选传页(H5 直传该文件夹)
      wx.navigateTo({ url: '/pages/files/picker/index?folderId=' + (selectedId || '') + '&scope=' + this.activeFileScope() })
      return
    }
    if (mode === 'album') return this.pickFromAlbum()
    this.pickFromChat()
  },

  // 从相册选择: 图片/视频(chooseMedia, 含拍摄); 目标文件夹=已选定的 _uploadTarget
  pickFromAlbum() {
    wx.chooseMedia({
      count: 1, mediaType: ['image', 'video'], sourceType: ['album', 'camera'],
      success: (res) => {
        const f = res.tempFiles && res.tempFiles[0]
        if (f && f.tempFilePath) this.doUploadFile(f.tempFilePath)
      },
      fail: (error) => { if (error && error.errMsg && !error.errMsg.includes('cancel')) showError(error, '选择文件失败') }
    })
  },

  // 从聊天选择: chooseMessageFile 原通道(微信小程序无法直接访问手机文件系统前的唯一文档入口,保留)
  pickFromChat() {
    wx.chooseMessageFile({ count: 1, type: 'file', success: (result) => {
      const file = result.tempFiles && result.tempFiles[0]
      if (!file || !file.path) return
      this.doUploadFile(file.path)
    }, fail: (error) => { if (error && error.errMsg && !error.errMsg.includes('cancel')) showError(error, '选择文件失败') } })
  },

  // 统一上传段(相册/聊天共用; 手机文件走 H5 页直传不经此)
  // 【2026-11-06 用户令×3】目标文件夹=confirmFolderSelect 定下的 _uploadTarget(先选夹后选文件);
  // 无目标兜底=当前浏览文件夹(兼容直调)
  doUploadFile(filePath) {
    const target = this._uploadTarget || { id: this.data.activeFolderId || null, name: this.data.activeFolderName || '根目录' }
    // 【11-08 审计项1】深防: 公共+根目录+非管理员组合后端必拒 403, 发请求前先拦(不发必败请求)
    if (!target.id && this.activeFileScope() === 'public' && !isAdmin() && !getApp().globalData.demoMode) {
      return wx.showToast({ title: '公共根目录仅管理员可上传，请选择文件夹', icon: 'none' })
    }
    this.setData({ uploading: true })
    wx.showLoading({ title: '上传中' })
    // 【L17】loading 与 toast 共用原生单例：必须先 hideLoading 再 showToast，否则成功提示被 finally 里的 hideLoading 一并关掉
    uploadFile(filePath, target.id, this.activeFileScope()).then(() => { wx.hideLoading(); wx.showToast({ title: '上传成功', icon: 'success' }); target.id ? this.openFolder({ currentTarget: { dataset: { id: target.id, name: target.name } } }) : this.loadFiles() }).catch((error) => { wx.hideLoading(); showError(error, '上传失败') }).finally(() => { this.setData({ uploading: false }); this._uploadTarget = null })
  },
  runDevUploadSmoke() {
    if (!this.data.canDevUploadSmoke) return wx.showToast({ title: '仅本地开发可用', icon: 'none' })
    if (!this.data.canUpload) return wx.showToast({ title: '没有文件上传权限', icon: 'none' })
    if (this.data.uploading) return
    const fs = wx.getFileSystemManager()
    const filePath = `${wx.env.USER_DATA_PATH}/aigicrm-upload-smoke-${Date.now()}.txt`
    const content = `AIGICRM miniprogram upload smoke ${new Date().toISOString()}`
    this.setData({ uploading: true })
    wx.showLoading({ title: '自测上传中' })
    const cleanupTempFile = () => {
      try { fs.unlink({ filePath, fail: () => {} }) } catch (_) { /* ignore cleanup errors */ }
    }
    try {
      fs.writeFile({
        filePath,
        data: content,
        encoding: 'utf8',
        success: () => {
          // 【L17】先 hideLoading 再 showToast（共用原生单例，见 uploadFile 处注释）
          uploadFile(filePath, this.data.activeFolderId || null, this.activeFileScope())
            .then(() => { wx.hideLoading(); wx.showToast({ title: '自测上传成功', icon: 'success' }); this.data.activeFolderId ? this.openFolder({ currentTarget: { dataset: { id: this.data.activeFolderId, name: this.data.activeFolderName } } }) : this.loadFiles() })
            .catch((error) => { wx.hideLoading(); showError(error, '自测上传失败') })
            .finally(() => { cleanupTempFile(); this.setData({ uploading: false }) })
        },
        fail: (error) => { this.setData({ uploading: false }); wx.hideLoading(); showError(error, '自测文件创建失败') }
      })
    } catch (error) {
      this.setData({ uploading: false })
      wx.hideLoading()
      showError(error, '自测文件创建异常')
    }
  },
  openFile(event) {
    // 【2026-10-26 用户令"一次点击一步打开"】点行直接预览(图片/视频/文档/文本按类型分派),
    // 不再经过文件详情页; 操作面板「打开」同路; 缓存命中时秒开, 未命中下载后落缓存。
    this.previewFile(event)
  },
  findFile(event) {
    return this.data.filteredFiles[event.currentTarget.dataset.index]
  },
  previewFile(event) {
    const item = this.findFile(event)
    if (!item || ((!item.id || String(item.id).startsWith('file-')) && !item.ossKey && !item.fileUrl)) return wx.showToast({ title: '演示文件暂不可预览', icon: 'none' })
    // 【2026-10-27 深度检查修复】预览走下载管线, 与下载同门: 无下载权限提前拦(缓存命中更不许绕过),
    // 否则文件夹 downloadable=0/无 download ACL 时点行只会打到后端 403 报"文件下载失败"
    if (!this.canDownloadItem(item)) return wx.showToast({ title: '该文件夹已关闭下载', icon: 'none' })
    // 【2026-11-06 用户令"文件管理里图片可以预览的, 左右滑别忘了"】图片=当前视图内全部可下载图片
    // 的签名直链整组进原生预览(点哪张从哪张起, 左右滑连续看), 不再单张一下载;
    // dlToken 原本只在四项服务路径装载(公共/私人 tab 为空)→ 先 ensureDlToken(缓存 promise 秒回);
    // 视频/文档/文本仍走缓存下载管线(openDownloadedFile); 组装不出直链组时退回单张下载预览
    if (isImageRow(item) && item.id) {
      this.ensureDlToken().then(() => {
        const group = this.collectImagePreviewGroup(item)
        if (group.urls.length) {
          wx.previewImage({ urls: group.urls, current: group.current || group.urls[0], fail: (error) => showError(error, '图片预览失败') })
          return
        }
        this.fetchFile(item, 'preview')
      })
      return
    }
    this.fetchFile(item, 'preview')
  },
  // 同视图图片直链整组(与 thumb.wxs/四项服务行首小图同公式: dlToken 签名, 按行过下载权限)
  collectImagePreviewGroup(tapped) {
    const token = this.data.dlToken || ''
    const rows = (this.data.filteredFiles || []).filter((row) => row && row.id && isImageRow(row) && this.canDownloadItem(row))
    const urlOf = (row) => withDownloadToken(getDownloadUrl({ id: row.id, ossKey: row.ossKey || row.fileUrl }), token)
    const urls = rows.map(urlOf).filter(Boolean)
    const current = tapped && tapped.id ? urlOf(tapped) : ''
    return { urls, current }
  },
  // 【2026-11-08 图片预览可靠性】行缩略 <image> binderror(401/网络/坏图) → 该行退化既有
  // 类型色块(wx:else 的 file-type 色块, 不新建样式体系); id 记入页内失败表让重建视图保持
  // 退化, 同时对渲染路径做定向 setData 即时收掉破图。
  onRowThumbError(event) {
    const dataset = event.currentTarget.dataset || {}
    const id = dataset.thumbId
    if (id !== undefined && id !== null && id !== '') {
      this._rowThumbFailed = this._rowThumbFailed || {}
      if (this._rowThumbFailed[id]) return
      this._rowThumbFailed[id] = true
    }
    const groupIdx = Number(dataset.groupIdx)
    const fileIdx = Number(dataset.fileIdx)
    if (!Number.isInteger(groupIdx) || !Number.isInteger(fileIdx) || groupIdx < 0 || fileIdx < 0) return
    const groups = (this.data.fileView && this.data.fileView.fileGroups) || []
    const row = groups[groupIdx] && groups[groupIdx].files && groups[groupIdx].files[fileIdx]
    if (row && row.showRowThumb) {
      this.setData({ [`fileView.fileGroups[${groupIdx}].files[${fileIdx}].showRowThumb`]: false })
    }
  },
  downloadFile(event) {
    const item = this.findFile(event)
    if (!item || ((!item.id || String(item.id).startsWith('file-')) && !item.ossKey && !item.fileUrl)) return wx.showToast({ title: '演示文件暂不可下载', icon: 'none' })
    if (!this.canDownloadItem(item)) return wx.showToast({ title: '该文件夹已关闭下载', icon: 'none' })
    this.fetchFile(item, 'download')
  },
  removeFile(event) {
    const delItem = this.findFile(event)
    const canDeleteForTab = this.data.activeTab === '法布施'
      ? (this.data.canDeleteFabushi === undefined ? this.data.canDelete : this.data.canDeleteFabushi)
      : (this.data.canDeleteFile === undefined ? this.data.canDelete : this.data.canDeleteFile)
    if (!canDeleteForTab || !this.hasRowPermission(delItem, 'delete')) return wx.showToast({ title: '没有文件删除权限', icon: 'none' })
    const item = delItem
    if (!item || !item.id || String(item.id).startsWith('file-')) return wx.showToast({ title: '演示文件暂不可删除', icon: 'none' })
    wx.showModal({
      title: '删除文件',
      content: `确认删除“${item.name || '该文件'}”？`,
      success: (result) => {
        if (!result.confirm) return
        deleteFile(item.id).then(() => {
          wx.showToast({ title: '已删除', icon: 'success' })
          this.data.activeFolderId ? this.openFolder({ currentTarget: { dataset: { id: this.data.activeFolderId, name: this.data.activeFolderName } } }) : this.loadFiles()
        }).catch((error) => showError(error, '删除文件失败'))
      }
    })
  },
  // 【2026-11-06 用户令"加一个可以修改文件名称的"】重命名弹层: ⋯面板「重命名」进入
  // 【11-08 审计项3】file:edit 权限码前置: 无码用户不发必败请求(后端 rename 守 file:edit)
  // 【2026-11-08 用户令"改名不更改格式"】扩展名自动保留: 剥输入后缀拼回原扩展名(与后端同口径)
  openRenameModal(event) {
    if (!this.data.canEditFile) return wx.showToast({ title: '没有文件重命名权限', icon: 'none' })
    const item = this.findFile(event)
    if (!item || !item.id || String(item.id).startsWith('file-')) return wx.showToast({ title: '演示文件暂不可重命名', icon: 'none' })
    this.setData({ renameModal: { visible: true, id: item.id, input: item.name || '', originalName: item.name || '' } })
  },
  onRenameInput(e) { this.setData({ 'renameModal.input': e.detail.value }) },
  cancelRenameModal() { this.setData({ 'renameModal.visible': false }) },
  confirmRename() {
    const { id, input, originalName } = this.data.renameModal
    const name = String(input || '').trim()
    if (!name) return wx.showToast({ title: '文件名不能为空', icon: 'none' })
    if (name.length > 200) return wx.showToast({ title: '文件名过长（不超过 200 字符）', icon: 'none' })
    const extOf = (n) => { const i = (n || '').lastIndexOf('.'); return i > 0 && i < n.length - 1 ? n.slice(i) : '' }
    const origExt = extOf(originalName)
    const inExt = extOf(name)
    const main = inExt ? name.slice(0, name.length - inExt.length) : name
    if (!main) return wx.showToast({ title: '文件名不能为空', icon: 'none' })
    const finalName = origExt ? main + origExt : main
    if (finalName === originalName) return wx.showToast({ title: '新文件名与原文件名相同', icon: 'none' })
    this.setData({ 'renameModal.visible': false })
    renameFile(id, finalName).then(() => {
      wx.showToast({ title: '已重命名 ' + finalName, icon: 'none' })
      this.data.activeFolderId ? this.openFolder({ currentTarget: { dataset: { id: this.data.activeFolderId, name: this.data.activeFolderName } } }) : this.loadFiles()
    }).catch((error) => showError(error, '重命名失败'))
  },
  // 【2026-10-26 用户令"三个点不需要替换"】列表页替换处理器与状态位随面板替换入口一并移除;
  // 后端替换 API 与 PC 端能力不动, 详情页文件保留(契约仍钉其归一化字段与替换能力)。
  fetchFile(item, mode) {
    if (this.data.previewing) return
    // 【2026-10-26 默认缓存】预览先查本地缓存: 同版本文件(含被替换前的旧版)秒开不再请求
    if (mode === 'preview') {
      const cached = fileCache.lookup(item)
      if (cached) return this.openDownloadedFile(item, cached)
    }
    const downloadUrl = getDownloadUrl({ id: item.id, ossKey: item.ossKey || item.fileUrl })
    if (!downloadUrl) return showError(new Error('缺少下载地址'), '文件下载失败')
    this.setData({ previewing: true })
    // 【下载进度 2026-10-17】同 utils/attachment.js: 整包下载场景把百分比写进 loading,
    // done 守卫防迟到进度回调在 hideLoading 后重新顶出 loading
    let done = false
    wx.showLoading({ title: mode === 'download' ? '下载中' : '准备预览' })
    const task = wx.downloadFile({
      url: downloadUrl,
      header: getToken() ? { Authorization: 'Bearer ' + getToken() } : {},
      success: (result) => {
        if (result.statusCode !== 200) return showError(new Error('文件下载失败'), '文件下载失败')
        if (mode === 'download') return this.saveDownloadedFile(result.tempFilePath)
        // 【默认缓存】预览下载落地缓存(失败 fail-open 用临时路径), 下次同版本秒开
        const cached = fileCache.store(item, result.tempFilePath)
        this.openDownloadedFile(item, cached || result.tempFilePath)
      },
      fail: (error) => showError(error, '文件下载失败'),
      complete: () => { done = true; wx.hideLoading(); this.setData({ previewing: false }) }
    })
    if (task && typeof task.onProgressUpdate === 'function') {
      task.onProgressUpdate((res) => {
        if (done || !res || !res.progress) return
        wx.showLoading({ title: `${mode === 'download' ? '下载中' : '加载中'} ${Math.min(99, res.progress)}%` })
      })
    }
  },
  openDownloadedFile(item, tempFilePath) {
    const suffix = String(item.name || '').toLowerCase().split('.').pop()
    if (['png', 'jpg', 'jpeg', 'gif', 'webp', 'bmp'].includes(suffix)) {
      wx.previewImage({ urls: [tempFilePath], fail: (error) => showError(error, '图片预览失败') })
      return
    }
    if (['mp4', 'mov', 'm4v', 'webm'].includes(suffix)) {
      this.setData({ previewVideoPath: tempFilePath })
      return
    }
    if (['pdf', 'doc', 'docx', 'xls', 'xlsx', 'ppt', 'pptx'].includes(suffix)) {
      wx.openDocument({ filePath: tempFilePath, showMenu: true, fail: (error) => showError(error, '无法直接预览，可下载后查看') })
      return
    }
    // 【2026-10-17】txt/csv/md/log/json 走文本查看页(openDocument 不支持文本格式)
    if (isTextFileName(item.name)) return openTextView(tempFilePath, item.name)
    wx.showModal({ title: '无法直接打开', content: '当前格式暂不支持直接预览，可下载后查看。', showCancel: false })
  },
  saveDownloadedFile(tempFilePath) {
    const options = {
      tempFilePath,
      success: () => wx.showToast({ title: '已保存到本机', icon: 'success' }),
      fail: (error) => showError(error, '保存失败')
    }
    const fs = typeof wx.getFileSystemManager === 'function' ? wx.getFileSystemManager() : null
    if (fs && typeof fs.saveFile === 'function') return fs.saveFile(options)
    return wx.saveFile(options)
  },
  shareFile(event) {
    const shareItem = this.findFile(event)
    if (!this.data.canShare || this.data.activeTab === '分享给我' || this.data.activeTab === '公共' || !this.hasRowPermission(shareItem, 'share')) return
    const item = this.data.filteredFiles[event.currentTarget.dataset.index]
    if (!item || !item.id || String(item.id).startsWith('file-')) return wx.showToast({ title: '演示文件暂不可分享', icon: 'none' })
    this.openSharePicker(item)
  },
  /** 【2026-12-29 P1-9】分享选人改为页内搜索弹层：
   *  原 wx.showActionSheet itemList 上限 6 人（>6 直接 fail 且无回调 = 点了没反应）；
   *  选人数据改走统一选人接口 /api/common/picker/users（登录即可、带搜索分页，不再依赖 customer:view）。 */
  openSharePicker(item) {
    this._shareSeq = (this._shareSeq || 0) + 1
    this.setData({ sharePicker: { visible: true, fileId: item.id, fileName: item.name || '', keyword: '', users: [], loading: true, submitting: false } })
    this.searchShareUsers('')
  },
  closeSharePicker() {
    this._shareSeq = (this._shareSeq || 0) + 1
    this.setData({ 'sharePicker.visible': false, 'sharePicker.loading': false })
  },
  onShareKeywordInput(e) {
    const keyword = (e && e.detail && e.detail.value) || ''
    this.setData({ 'sharePicker.keyword': keyword })
    this.searchShareUsers(keyword)
  },
  searchShareUsers(keyword) {
    const seq = (this._shareSeq = (this._shareSeq || 0) + 1)
    this.setData({ 'sharePicker.loading': true })
    getPickerUsers({ keyword: keyword || undefined, includeSelf: false, current: 1, size: 50 }).then((res) => {
      if (seq !== this._shareSeq) return
      const rows = (res && (res.records || (res.data && res.data.records))) || []
      this.setData({
        'sharePicker.loading': false,
        'sharePicker.users': rows.map((u) => ({ id: u.id, realName: u.realName || u.username || ('用户' + u.id), deptName: u.deptName || '' }))
      })
    }).catch((error) => {
      if (seq !== this._shareSeq) return
      this.setData({ 'sharePicker.loading': false, 'sharePicker.users': [] })
      showError(error, '用户列表加载失败')
    })
  },
  pickShareUser(e) {
    const sp = this.data.sharePicker || {}
    if (sp.submitting || !sp.fileId) return
    const id = e && e.currentTarget && e.currentTarget.dataset && e.currentTarget.dataset.id
    if (id == null || id === '') return
    this.setData({ 'sharePicker.submitting': true })
    shareFileApi(sp.fileId, [Number(id)]).then(() => {
      this.setData({ 'sharePicker.submitting': false, 'sharePicker.visible': false })
      wx.showToast({ title: '分享成功', icon: 'success' })
    }).catch((error) => {
      this.setData({ 'sharePicker.submitting': false })
      showError(error, '分享失败')
    })
  },
  // 【需求A 2026-10-16】「⋯」/长按 → 自绘半屏操作面板;动作按权限显隐(buildFileRowView 已算好),
  // 分发复用既有处理器(合成 dataset.index 事件),权限/确认/刷新逻辑零改动
  openActionSheet(event) {
    const index = Number(event.currentTarget.dataset.index)
    const item = this.data.filteredFiles[index]
    if (!item) return
    const view = this.data.fileView.files[index] || {}
    this.setData({ actionSheet: { visible: true, index, name: item.name || '未命名文件', actions: view.sheetActions || [{ key: 'open', label: '打开' }] } })
  },
  closeActionSheet() { this.setData({ 'actionSheet.visible': false }) },
  onSheetAction(event) {
    const act = event.currentTarget.dataset.act
    const index = this.data.actionSheet.index
    this.setData({ 'actionSheet.visible': false })
    const synthetic = { currentTarget: { dataset: { index } } }
    if (act === 'open') return this.openFile(synthetic)
    if (act === 'download') return this.downloadFile(synthetic)
    if (act === 'rename') return this.openRenameModal(synthetic)
    if (act === 'share') return this.shareFile(synthetic)
    if (act === 'delete') return this.removeFile(synthetic)
  },
})
