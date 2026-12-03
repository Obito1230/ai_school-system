import { onUnauthorized } from './api/http'
import router, { loginPathFor } from './router'
import { clearSession, endFromPath } from './store/auth'
import { loadPublicConfig } from './store/appConfig'
import { createApp } from 'vue'
import App from './App.vue'
import './styles/base.css'
import './styles/student.css'
import './styles/elder.css'
import './styles/admin.css'

// 任意接口 401：只清当前端的登录态 + 跳当前入口的登录页（保留 redirect）
onUnauthorized(() => {
  const current = router.currentRoute.value
  clearSession(endFromPath(current.path))
  if (current.meta && current.meta.public) return
  router.replace({ path: loginPathFor(current.path), query: { redirect: current.fullPath } })
})

loadPublicConfig()
createApp(App).use(router).mount('#app')
