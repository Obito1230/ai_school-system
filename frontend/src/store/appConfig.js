import { reactive } from 'vue'
import { api } from '../api'

/** 公开品牌信息（校名、校内电话）。接口失败时回退默认值，不阻塞页面。 */
export const appConfig = reactive({
  brand_name: '济南大学',
  campus_phone: '',
  loaded: false
})

export async function loadPublicConfig() {
  try {
    const d = await api.publicConfig()
    appConfig.brand_name = d.brand_name || appConfig.brand_name
    appConfig.campus_phone = d.campus_phone || ''
    appConfig.loaded = true
  } catch (e) {
    // 保持默认值
  }
}
