// 【TEST-GAP-PC-DEFECTS-DELTA-20261216 · CHK-20261215-05】把一段文本放进剪贴板。
// 能放进去返回 true；拿不到剪贴板接口、被浏览器或系统拒绝、文本是空的，都返回 false——由调用方决定怎么提示
// （比如「请手动选中复制」），不在这里弹提示。
//
// 两条路：
// 1) navigator.clipboard.writeText —— 只有 HTTPS / 本机地址下才有；
// 2) 兜底：放一个看不见的文本域、选中、document.execCommand('copy') —— HTTP 下（比如用 IP 访问）走这条。
export async function copyText(text) {
  const value = String(text ?? '')
  if (!value) return false
  if (navigator.clipboard && typeof navigator.clipboard.writeText === 'function') {
    try {
      await navigator.clipboard.writeText(value)
      return true
    } catch {
      // 被拒绝（没聚焦、权限不给）：接着试下面的兜底
    }
  }
  try {
    const area = document.createElement('textarea')
    area.value = value
    area.setAttribute('readonly', '')
    area.style.position = 'fixed'
    area.style.top = '0'
    area.style.opacity = '0'
    document.body.appendChild(area)
    area.select()
    const copied = typeof document.execCommand === 'function' ? document.execCommand('copy') : false
    document.body.removeChild(area)
    return copied === true
  } catch {
    return false
  }
}
