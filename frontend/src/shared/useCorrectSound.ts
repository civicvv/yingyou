import { onScopeDispose } from 'vue'

export function useCorrectSound() {
  let context: AudioContext | undefined
  let disposed = false

  // 在点击或按键时先激活音频，避免异步判分返回后浏览器拦截播放。
  function prepare() {
    if (disposed || typeof AudioContext === 'undefined') return
    try {
      context ??= new AudioContext()
      if (context.state !== 'running') void context.resume().catch(() => {})
    } catch {
      // 设备不支持音频时仍正常判分、切题。
    }
  }

  function play() {
    prepare()
    const audio = context
    if (!audio || disposed) return
    try {
      // C5 → E5 → G5，轻柔起音并快速衰减，约 0.45 秒结束。
      const start = audio.currentTime
      for (const [index, frequency] of [523.25, 659.25, 783.99].entries()) {
        const at = start + index * 0.085
        const note = audio.createOscillator()
        const envelope = audio.createGain()
        note.frequency.value = frequency
        envelope.gain.setValueAtTime(0, at)
        envelope.gain.linearRampToValueAtTime(0.09, at + 0.012)
        envelope.gain.exponentialRampToValueAtTime(0.0001, at + 0.28)
        note.connect(envelope).connect(audio.destination)
        note.start(at)
        note.stop(at + 0.29)
      }
    } catch {
      // 音频设备中断不影响已提交的答案。
    }
  }

  onScopeDispose(() => {
    disposed = true
    void context?.close().catch(() => {})
  })

  return { prepare, play }
}
