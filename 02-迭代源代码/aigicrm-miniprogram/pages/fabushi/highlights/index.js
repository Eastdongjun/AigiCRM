// 【2026-12-30 双端对齐 Phase 5】我的书摘：跨书本人书签/备注，按书分组（对齐 PC /fabushi/highlights）。
const { hasPermission, requireLogin } = require('../../../utils/auth')
const { whenPermissionsReady } = require('../../../utils/permission-ready')
const { getMyFabushiBookmarks, removeFabushiBookmark } = require('../../../api/fabushi')
const { showError } = require('../../../utils/feedback')

function formatTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : ''
}

function buildHighlightsView(state = {}) {
  const all = Array.isArray(state.bookmarks) ? state.bookmarks : []
  const keyword = String(state.keyword || '').trim().toLowerCase()
  const filtered = keyword
    ? all.filter((h) => String(h.bookTitle || '').toLowerCase().includes(keyword) || String(h.note || '').toLowerCase().includes(keyword))
    : all
  const buckets = new Map()
  for (const h of filtered) {
    const key = 'b' + (h.bookId || 0)
    if (!buckets.has(key)) buckets.set(key, { key, bookId: h.bookId, bookTitle: h.bookTitle || '—', list: [] })
    buckets.get(key).list.push(h)
  }
  const groups = Array.from(buckets.values())
  const rows = []
  for (const group of groups) {
    rows.push({
      key: 'group-' + group.key,
      isGroup: true,
      bookId: group.bookId,
      bookTitle: group.bookTitle,
      countText: `${group.list.length} 条`
    })
    for (const h of group.list) {
      rows.push({
        key: 'item-' + (h.id || `${group.key}-${h.page}`),
        isGroup: false,
        id: h.id,
        bookId: group.bookId,
        pageText: `第 ${Number(h.page) || 0} 页`,
        noteText: h.note || '（无备注，只有页码书签）',
        timeText: formatTime(h.createdAt)
      })
    }
  }
  const showNoMatch = Boolean(all.length) && groups.length === 0
  return {
    summaryText: keyword
      ? `匹配 ${filtered.length} 条 · ${groups.length} 本书`
      : `共 ${all.length} 条 · ${groups.length} 本书`,
    rows,
    showEmpty: all.length === 0,
    emptyText: '还没有书摘',
    showNoMatch,
    noMatchText: '没有匹配的书摘'
  }
}

Page({
  data: {
    bookmarks: [],
    keyword: '',
    loading: false,
    view: buildHighlightsView({})
  },

  applyState(patch) {
    const next = { ...this.data, ...patch }
    this.setData({ ...patch, view: buildHighlightsView(next) })
  },

  onLoad() {
    if (!requireLogin()) return
    return whenPermissionsReady(() => {
      if (!getApp().globalData.demoMode && !hasPermission('fabushi:view')) {
        wx.showToast({ title: '没有法布施查看权限', icon: 'none' })
        wx.switchTab({ url: '/pages/home/index' })
        return
      }
      this.loadBookmarks()
      this._loadedOnce = true
    })
  },

  onShow() {
    if (!this._didFirstShow) {
      this._didFirstShow = true
      return
    }
    if (this._loadedOnce && !this.data.loading) this.loadBookmarks()
  },

  onPermissionChanged() {
    if (getApp().globalData.demoMode) return
    if (!this._loadedOnce) return
    if (!hasPermission('fabushi:view')) {
      wx.showToast({ title: '没有法布施查看权限', icon: 'none' })
      setTimeout(() => wx.navigateBack(), 300)
      return
    }
    this.loadBookmarks()
  },

  loadBookmarks() {
    if (getApp().globalData.demoMode) {
      this.applyState({
        loading: false,
        bookmarks: [
          { id: 1, bookId: 3, bookTitle: '道德经', page: 12, note: '上善若水', createdAt: '2026-12-29T09:30:00' }
        ]
      })
      return Promise.resolve()
    }
    this.setData({ loading: true })
    const seq = (this._seq = (this._seq || 0) + 1)
    return getMyFabushiBookmarks().then((rows) => {
      if (seq !== this._seq) return
      this.applyState({ loading: false, bookmarks: Array.isArray(rows) ? rows : [] })
    }).catch((error) => {
      if (seq !== this._seq) return
      this.setData({ loading: false })
      showError(error, '书摘加载失败')
    })
  },

  onKeywordInput(e) {
    this.applyState({ keyword: e.detail.value })
  },

  clearKeyword() {
    this.applyState({ keyword: '' })
  },

  openBook(e) {
    const bookId = e.currentTarget.dataset.bookId
    if (!bookId) return wx.showToast({ title: '未关联书目', icon: 'none' })
    wx.navigateTo({ url: `/pages/fabushi/book/index?id=${bookId}` })
  },

  removeBookmark(e) {
    const id = e.currentTarget.dataset.id
    const bookmark = (this.data.bookmarks || []).find((h) => String(h.id) === String(id))
    if (!bookmark) return
    wx.showModal({
      title: '删除书摘',
      content: `删除《${bookmark.bookTitle || '书目'}》第 ${bookmark.page} 页的书摘？`,
      success: (res) => {
        if (!res.confirm) return
        if (getApp().globalData.demoMode) {
          this.applyState({ bookmarks: this.data.bookmarks.filter((h) => String(h.id) !== String(id)) })
          return wx.showToast({ title: '已删除', icon: 'success' })
        }
        removeFabushiBookmark(id).then(() => {
          wx.showToast({ title: '已删除', icon: 'success' })
          this.loadBookmarks()
        }).catch((error) => showError(error, '删除失败'))
      }
    })
  },

  goBack() {
    if (typeof getCurrentPages === 'function' && getCurrentPages().length > 1) wx.navigateBack()
    else wx.switchTab({ url: '/pages/fabushi/index' })
  }
})
