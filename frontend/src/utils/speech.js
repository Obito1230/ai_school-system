import { reactive } from 'vue'

const KEY = 'aic_speech_on'

/** 适老端语音播报：默认开启，用户可随时关掉，设置记在本地。 */
export const speech = reactive({
  supported: typeof window !== 'undefined' && 'speechSynthesis' in window,
  enabled: localStorage.getItem(KEY) !== '0'
})

export function toggleSpeech() {
  speech.enabled = !speech.enabled
  localStorage.setItem(KEY, speech.enabled ? '1' : '0')
  if (!speech.enabled && speech.supported) {
    window.speechSynthesis.cancel()
  }
}

export function speak(text) {
  if (!speech.enabled || !speech.supported || !text) {
    return
  }
  try {
    window.speechSynthesis.cancel()
    const utter = new SpeechSynthesisUtterance(String(text))
    utter.lang = 'zh-CN'
    utter.rate = 0.9
    utter.pitch = 1
    window.speechSynthesis.speak(utter)
  } catch (e) {
    // 播报失败不影响主流程
  }
}
