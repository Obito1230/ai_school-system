import { reactive } from 'vue'

/** 全局轻提示队列，AppToast 统一渲染。 */
export const toasts = reactive([])

let seq = 0

export function toast(message, type = 'info', duration = 2800) {
  const id = ++seq
  toasts.push({ id, message: String(message ?? ''), type })
  window.setTimeout(() => {
    const idx = toasts.findIndex((t) => t.id === id)
    if (idx >= 0) toasts.splice(idx, 1)
  }, duration)
}

export function toastError(err) {
  toast(err && err.message ? err.message : String(err), 'error', 3600)
}
