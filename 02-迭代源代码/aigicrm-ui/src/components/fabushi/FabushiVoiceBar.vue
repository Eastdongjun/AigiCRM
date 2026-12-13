<template>
  <!-- 【FABUSHI-DELTA-20261212 C18 · 片 7 · 你选的 A 圆角胶囊】一条录音：白色圆钮（播放 / 暂停）+ 名字 + 时长 + 一段声波装饰；
       放的时候左边亮起一层更浅的、底部一条浅绿的进度从左往右走。里面是一个不显示的 <audio>，不引第三方播放器。
       同一个页面里同时只放一段（见脚本）。没有地址时整条不显示。 -->
  <div v-if="src" class="fx-voice-bar" :class="{ playing }" :style="{ '--fx-fill': fill }">
    <button type="button" class="fx-voice-btn" :aria-label="playing ? '暂停' : '播放'" @click="toggle">
      <ElIcon :size="12"><VideoPause v-if="playing" /><VideoPlay v-else /></ElIcon>
    </button>
    <span class="fx-voice-main">
      <span class="fx-voice-name">{{ name }}</span>
      <span v-if="durationText" class="fx-voice-dur">{{ durationText }}</span>
    </span>
    <span class="fx-voice-wave" aria-hidden="true"><i v-for="(h, i) in WAVE" :key="i" :style="{ height: h + 'px' }" /></span>
    <span class="fx-voice-progress" aria-hidden="true" />
    <audio
      ref="audio"
      class="fx-voice-audio"
      :src="src"
      preload="none"
      @play="onPlay"
      @pause="onPause"
      @ended="onEnded"
      @timeupdate="onTime"
      @loadedmetadata="onMeta"
    />
  </div>
</template>

<script>
// 同一个时间只放一段：一个页面里有好几条语音条（正文附件、复诵、语音评论），一条开始放，正在放的别的那条要停。
// 这里记着「现在正在放的那一条的暂停办法」。必须写在普通的 <script> 里才是整个模块共用一份——
// <script setup> 里的顶层变量是每个组件实例各一份，互相看不见（「两条里放第二条时第一条停」那条用例抓到过）
/** @type {null | (() => void)} */
let playingBar = null
</script>

<script setup>
import { computed, onBeforeUnmount, ref } from 'vue'
import { ElIcon } from 'element-plus'
import { VideoPause, VideoPlay } from '@element-plus/icons-vue'

const props = defineProps({
  /** 录音地址；没有地址时整条不显示 */
  src: { type: String, default: '' },
  /** 名字：附件名、复诵人的名字、或「语音评论」 */
  name: { type: String, default: '' },
  /** 时长（秒）；没给就用音频自己报的 */
  duration: { type: Number, default: 0 },
})

/** @type {import('vue').Ref<HTMLAudioElement | null>} */
const audio = ref(null)
const playing = ref(false)
const progress = ref(0)
const mediaDuration = ref(0)
// 声波是固定的装饰（不代表真实波形），和给你看的那张样例是同一段
const WAVE = [4, 8, 12, 16, 12, 8, 5, 9, 13, 10, 6, 4]

const durationText = computed(() => {
  const total = Math.round(Number(props.duration) || Number(mediaDuration.value) || 0)
  if (!total) return ''
  return `${Math.floor(total / 60)}:${String(total % 60).padStart(2, '0')}`
})
const fill = computed(() => `${(progress.value * 100).toFixed(1)}%`)

const pause = () => { if (audio.value) audio.value.pause() }
const toggle = () => {
  const el = audio.value
  if (!el) return
  if (playing.value) { pause(); return }
  if (playingBar && playingBar !== pause) playingBar()
  const started = el.play()
  // 个别浏览器的 play() 不返回 Promise；被浏览器拒了（比如没先点页面）就不算在放
  started?.catch(() => { playing.value = false })
}
const onPlay = () => { playing.value = true; playingBar = pause }
const onPause = () => { playing.value = false }
const onEnded = () => {
  playing.value = false
  progress.value = 0
  if (playingBar === pause) playingBar = null
}
const onTime = () => {
  const el = audio.value
  progress.value = el?.duration ? Math.min(1, el.currentTime / el.duration) : 0
}
const onMeta = () => { if (audio.value?.duration) mediaDuration.value = audio.value.duration }

// 页面切走了：别的那条语音条不用再来停我
onBeforeUnmount(() => { if (playingBar === pause) playingBar = null })
</script>

<style scoped>
.fx-voice-bar {
  position: relative;
  display: flex;
  flex: 0 1 340px;
  align-items: center;
  gap: 10px;
  height: 40px;
  min-width: 0;
  padding: 0 14px 0 6px;
  overflow: hidden;
  box-sizing: border-box;
  border-radius: 999px;
  background: linear-gradient(135deg, #16337a 0%, #1d4ed8 60%, #2563eb 100%);
  color: #fff;
}
.fx-voice-btn, .fx-voice-main, .fx-voice-wave { position: relative; z-index: 1; }
.fx-voice-btn {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  padding: 0;
  border: 0;
  border-radius: 50%;
  background: #fff;
  color: #1d4ed8;
  box-shadow: 0 1px 3px rgba(22, 51, 122, .25);
  cursor: pointer;
  transition: transform .15s ease;
}
.fx-voice-btn:hover { transform: scale(1.06); }
.fx-voice-btn:focus-visible { outline: 2px solid #a7f3d0; outline-offset: 2px; }
.fx-voice-main { display: flex; flex: 1; align-items: baseline; gap: 6px; min-width: 0; }
.fx-voice-name { overflow: hidden; font-size: 12px; font-weight: 700; white-space: nowrap; text-overflow: ellipsis; }
.fx-voice-dur { flex-shrink: 0; font-size: 11px; font-variant-numeric: tabular-nums; color: rgba(255, 255, 255, .74); }
/* 声波：没在放时半透明白，放的时候全白 */
.fx-voice-wave { display: flex; flex-shrink: 0; align-items: center; gap: 2px; height: 16px; }
.fx-voice-wave i { width: 2.5px; border-radius: 2px; background: rgba(255, 255, 255, .5); }
.fx-voice-bar.playing .fx-voice-wave i { background: #fff; animation: fx-voice-wave .9s ease-in-out infinite alternate; }
.fx-voice-bar.playing .fx-voice-wave i:nth-child(2n) { animation-delay: .3s; }
.fx-voice-bar.playing .fx-voice-wave i:nth-child(3n) { animation-delay: .6s; }
/* 放的时候：左边亮起一层更浅的，底部一条浅绿的进度 */
.fx-voice-bar::before {
  content: "";
  position: absolute;
  inset: 0;
  z-index: 0;
  width: var(--fx-fill, 0%);
  background: rgba(255, 255, 255, .14);
}
.fx-voice-progress {
  position: absolute;
  z-index: 1;
  left: 0;
  bottom: 0;
  width: var(--fx-fill, 0%);
  height: 3px;
  background: linear-gradient(90deg, #5eead4, #a7f3d0);
  transition: width .2s linear;
}
.fx-voice-audio { display: none; }
@keyframes fx-voice-wave { from { transform: scaleY(.55); } to { transform: scaleY(1); } }
@media (prefers-reduced-motion: reduce) {
  .fx-voice-bar.playing .fx-voice-wave i { animation: none; }
  .fx-voice-btn { transition: none; }
}
</style>
