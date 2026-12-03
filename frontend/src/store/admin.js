import { reactive } from 'vue'
import { api } from '../api'

/** 管理端跨页面状态：待复核角标。 */
export const adminState = reactive({ pending: 0 })

export async function refreshPending() {
  try {
    const d = await api.reviewQueue()
    adminState.pending = (d.items || []).length
  } catch (e) {
    adminState.pending = 0
  }
}
