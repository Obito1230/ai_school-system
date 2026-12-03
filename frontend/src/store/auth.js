import { reactive } from 'vue'

/**
 * 三端独立登录态。
 *
 * 原系统里学生端/适老端共用 token，而管理端用独立的 aic_token，管理端因此
 * 永远会先要求管理员登录。重构时三端合并成一份 aic_token，结果是任意一端
 * 登录后都会“顶替”另外两端：管理员打开 /app/ 会直接以管理员身份进入学生广场，
 * 看起来就像“管理后台没了、三端都是学生端”。
 *
 * 这里按端隔离存储，浏览器里可以同时存在三个登录态，互不影响：
 *   /app/   -> aic_token_app / aic_user_app    （仅 student）
 *   /elder/ -> aic_token_elder / aic_user_elder（仅 senior）
 *   /admin/ -> aic_token_admin / aic_user_admin（仅 admin）
 */

export const ENDS = ['app', 'elder', 'admin']

const STORAGE = {
  app: { token: 'aic_token_app', user: 'aic_user_app', label: '学生端' },
  elder: { token: 'aic_token_elder', user: 'aic_user_elder', label: '适老端' },
  admin: { token: 'aic_token_admin', user: 'aic_user_admin', label: '管理端' }
}

/** 旧版共用 key：加载时清理一次，避免历史会话继续串端。 */
function purgeLegacyKeys() {
  ;['aic_token', 'aic_user', 'token', 'user'].forEach((k) => localStorage.removeItem(k))
}
purgeLegacyKeys()

export function endFromPath(path) {
  if (String(path || '').startsWith('/admin')) return 'admin'
  if (String(path || '').startsWith('/elder')) return 'elder'
  return 'app'
}

function readUser(end) {
  try {
    return JSON.parse(localStorage.getItem(STORAGE[end].user) || 'null')
  } catch (e) {
    return null
  }
}

let currentEnd = endFromPath(window.location.pathname)

export const auth = reactive({
  end: currentEnd,
  token: localStorage.getItem(STORAGE[currentEnd].token) || '',
  user: readUser(currentEnd)
})

/** 路由切换前调用：把该端自己的登录态装载进 auth。 */
export function activateEnd(end) {
  const key = STORAGE[end] ? end : 'app'
  currentEnd = key
  auth.end = key
  auth.token = localStorage.getItem(STORAGE[key].token) || ''
  auth.user = readUser(key)
}

export function currentSessionEnd() {
  return currentEnd
}

export function setSession(token, user, end = currentEnd) {
  if (!STORAGE[end]) end = 'app'
  localStorage.setItem(STORAGE[end].token, token || '')
  localStorage.setItem(STORAGE[end].user, JSON.stringify(user || {}))
  if (end === currentEnd) {
    auth.token = token || ''
    auth.user = user || null
  }
}

export function updateUser(patch, end = currentEnd) {
  const next = { ...(readUser(end) || {}), ...(patch || {}) }
  localStorage.setItem(STORAGE[end].user, JSON.stringify(next))
  if (end === currentEnd) auth.user = next
}

export function clearSession(end = currentEnd) {
  if (!STORAGE[end]) return
  localStorage.removeItem(STORAGE[end].token)
  localStorage.removeItem(STORAGE[end].user)
  if (end === currentEnd) {
    auth.token = ''
    auth.user = null
  }
}

export function clearAllSessions() {
  ENDS.forEach((e) => clearSession(e))
}

export function isLoggedIn(end = currentEnd) {
  return !!localStorage.getItem(STORAGE[end].token)
}

export function isAdmin(end = currentEnd) {
  const u = end === currentEnd ? auth.user : readUser(end)
  return !!u && u.role === 'admin'
}

/** 供入口导航页读取某端的登录态（不改变当前激活端）。 */
export function sessionOf(end) {
  if (!STORAGE[end]) return { token: '', user: null }
  return {
    token: localStorage.getItem(STORAGE[end].token) || '',
    user: readUser(end)
  }
}

export function endLabel(end) {
  return (STORAGE[end] && STORAGE[end].label) || end
}
