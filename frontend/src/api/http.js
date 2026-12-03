import { auth, clearSession } from '../store/auth'

const API = '/api/v1'

let unauthorizedHandler = null

/** 由 main.js 注册：401 时按当前入口跳回对应登录页。 */
export function onUnauthorized(fn) {
  unauthorizedHandler = fn
}

export class ApiError extends Error {
  constructor(message, status, code, payload) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.payload = payload
  }
}

/**
 * 统一请求封装：
 * - 自动带 Bearer
 * - 401 清理登录态并交给路由层跳转
 * - 后端错误统一 {detail, code}，这里归一化成 ApiError
 */
export async function request(path, options = {}) {
  const { method = 'GET', body, headers = {}, timeout = 60000 } = options
  const controller = new AbortController()
  const timer = window.setTimeout(() => controller.abort(), timeout)
  const h = { ...headers }
  if (body !== undefined) {
    h['Content-Type'] = 'application/json'
  }
  if (auth.token) {
    h.Authorization = 'Bearer ' + auth.token
  }

  let resp
  try {
    resp = await fetch(API + path, {
      method,
      headers: h,
      body: body === undefined ? undefined : JSON.stringify(body),
      signal: controller.signal
    })
  } catch (e) {
    window.clearTimeout(timer)
    if (e.name === 'AbortError') {
      throw new ApiError('请求超时，请检查后端服务或网络', 0, 'TIMEOUT')
    }
    throw new ApiError('网络异常，无法连接后端服务', 0, 'NETWORK')
  }
  window.clearTimeout(timer)

  let data = null
  try {
    data = await resp.json()
  } catch (e) {
    data = null
  }

  if (resp.status === 401) {
    clearSession()
    if (unauthorizedHandler) unauthorizedHandler()
    throw new ApiError((data && data.detail) || '登录已过期', 401, 'UNAUTHORIZED', data)
  }
  if (!resp.ok) {
    const message = (data && (data.detail || data.message)) || `请求失败（HTTP ${resp.status}）`
    throw new ApiError(message, resp.status, data && data.code, data)
  }
  return data
}
