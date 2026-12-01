import { onMounted, onUnmounted } from 'vue'

/**
 * 【P4.3 2026-11-27】页面在权限版本变化后重拉数据。
 *
 * 与 useLiveRefresh 的 30s 轮询互补：管理员保存权限后 WS/1s 轮询推进 epoch，
 * 已打开的列表/详情立即重拉（不再等 30s）。表单页不应调用本组合式；
 * 若页面内有未保存输入，调用方或页面可置 window['__aigicrmFormDirty']=true 跳过自动刷新。
 */
export function usePermissionRefresh(refreshFn) {
  const handler = () => {
    if (typeof window !== 'undefined' && window['__aigicrmFormDirty'] === true) return
    try {
      Promise.resolve(refreshFn()).catch(() => {})
    } catch (e) {
      // 单页刷新失败不影响其他页面
    }
  }
  onMounted(() => {
    if (typeof window !== 'undefined') window.addEventListener('aigicrm:permission-changed', handler)
  })
  onUnmounted(() => {
    if (typeof window !== 'undefined') window.removeEventListener('aigicrm:permission-changed', handler)
  })
}
