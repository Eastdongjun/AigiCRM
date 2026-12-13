// 法布施里「放一段录音」的公共做法（【FABUSHI-DELTA-20261212 C17】纯重构：从发布页的试听里抽出来；详情页的语音条（C19）也用它）。
// 管一个播放器：同一个时间只放一段——放新的之前先把旧的停掉并销毁。不引第三方播放器。
// wx.createInnerAudioContext 由运行环境给（用例里是桩）。

/** 正在放的那一段：{ audio, id, onChange }；没有在放的 = null */
let current = null

/** 现在在放的是不是「id」这一段 */
function isPlaying(id) {
  return !!current && current.id === id
}

/** 停掉正在放的那一段（有的话）：停、销毁，并告诉页面「现在没有在放的了」 */
function stop() {
  if (!current) return
  const was = current
  current = null
  was.audio.stop()
  was.audio.destroy()
  was.onChange(null)
}

/**
 * 放一段。正在放的别的段先停掉。
 * @param {string} src 录音地址
 * @param {string|number} id 是哪一段（发布页用下标，详情页用带前缀的编号）
 * @param {(id: string|number|null) => void} onChange 开始放的时候带着 id 调一次；放完、被停掉的时候带 null 调一次
 */
function play(src, id, onChange) {
  stop()
  const audio = wx.createInnerAudioContext()
  audio.src = src
  const notify = (value) => { if (onChange) onChange(value) }
  current = { audio, id, onChange: notify }
  audio.onEnded(() => {
    // 放完的回调晚到了（这一段已经被别的段换掉）：不动现在正在放的那一段
    if (!current || current.audio !== audio) return
    current = null
    audio.destroy()
    notify(null)
  })
  audio.play()
  notify(id)
}

module.exports = { play, stop, isPlaying }
