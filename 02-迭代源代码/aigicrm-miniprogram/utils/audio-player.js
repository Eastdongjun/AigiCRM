// 法布施里「放一段录音」的公共做法（【FABUSHI-DELTA-20261212 C17】纯重构：从发布页的试听里抽出来；详情页的语音条（C19）也用它）。
// 管一个播放器：同一个时间只放一段——放新的之前先把旧的停掉并销毁。不引第三方播放器。
// wx.createInnerAudioContext 由运行环境给（用例里是桩）。

/**
 * 现在那一个播放器：{ audio, id, onChange, paused }；没有 = null。
 * paused = 先停一下（位置记着，resume 接着放）；只有详情页的语音条会用，发布页的试听只用放和停
 */
let current = null

/** 现在在放的是不是「id」这一段 */
function isPlaying(id) {
  return !!current && !current.paused && current.id === id
}

/** 「id」这一段是不是先停了一下、还没整个停掉 */
function isPaused(id) {
  return !!current && current.paused && current.id === id
}

/** 停掉那一个播放器（在放的或先停一下的，有的话）：停、销毁；在放的那一段告诉页面「现在没有在放的了」 */
function stop() {
  if (!current) return
  const was = current
  current = null
  was.audio.stop()
  was.audio.destroy()
  if (!was.paused) was.onChange(null)
}

/** 正在放的那一段先停一下：位置记着，告诉页面「现在没有在放的了」。播放器留着，resume 接着放 */
function pause() {
  if (!current || current.paused) return
  current.paused = true
  current.audio.pause()
  current.onChange(null)
}

/** 接着放先停一下的那一段 */
function resume() {
  if (!current?.paused) return
  current.paused = false
  current.audio.play()
  current.onChange(current.id)
}

/**
 * 放一段。那一个播放器（在放的、先停一下的）先停掉并销毁。
 * @param {string} src 录音地址
 * @param {string|number} id 是哪一段（发布页用下标，详情页用带前缀的编号）
 * @param {(id: string|number|null) => void} onChange 开始放的时候带着 id 调一次；放完、被停掉的时候带 null 调一次
 * @param {(current: number, duration: number) => void} [onProgress] 放到哪儿了（秒；C19 详情页的语音条用它画进度）。这一段已经停了或被换掉以后不再报
 */
function play(src, id, onChange, onProgress) {
  stop()
  const audio = wx.createInnerAudioContext()
  audio.src = src
  const notify = (value) => { if (onChange) onChange(value) }
  current = { audio, id, onChange: notify, paused: false }
  if (onProgress) {
    audio.onTimeupdate(() => {
      // 这一段先停了一下、已经停了、或被别的段换掉: 不报（播放器停下的那一下还会晚来一两次）
      if (!current || current.paused || current.audio !== audio) return
      onProgress(Number(audio.currentTime) || 0, Number(audio.duration) || 0)
    })
  }
  // 放完、或者放不出来（地址失效、网络断了）：都按放完处理 —— 这一段销毁、不再算在放，页面回到没在放的样子
  const finish = () => {
    // 回调晚到了（这一段已经被别的段换掉）：不动现在那一个
    if (!current || current.audio !== audio) return
    current = null
    audio.destroy()
    notify(null)
  }
  audio.onEnded(finish)
  audio.onError(finish)
  audio.play()
  notify(id)
}

module.exports = { play, stop, pause, resume, isPlaying, isPaused }
