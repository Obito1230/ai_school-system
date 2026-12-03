import { request } from './http'
import { auth } from '../store/auth'

export const api = {
  // ---- 账号 ----
  login: (username, password) => request('/users/login', { method: 'POST', body: { username, password } }),
  me: () => request('/users/me'),
  register: (body) => request('/users', { method: 'POST', body }),

  // ---- 工单 ----
  createOrder: (body) => request('/orders', { method: 'POST', body }),
  orders: (params = {}) => request('/orders?' + qs(params)),
  myOrders: (params = {}) => request('/orders/mine?' + qs(params)),
  order: (id) => request(`/orders/${id}`),
  confirmOrder: (id, body) => request(`/orders/${id}/confirm`, { method: 'POST', body }),
  acceptOrder: (id) => request(`/orders/${id}/accept`, { method: 'POST' }),
  completeOrder: (id, proof) => request(`/orders/${id}/complete`, { method: 'POST', body: { proof } }),
  rateOrder: (id, score, comment) => request(`/orders/${id}/rate`, { method: 'POST', body: { score, comment } }),
  matchOrder: (id, limit = 5) => request(`/orders/${id}/match?limit=${limit}`),
  orderTimeline: (id) => request(`/orders/${id}/timeline`),

  // ---- AI ----
  asr: (body) => request('/ai/asr', { method: 'POST', body }),
  parse: (text) => request('/ai/parse', { method: 'POST', body: { text } }),
  risk: (body) => request('/ai/risk', { method: 'POST', body }),
  vision: (body) => request('/ai/vision', { method: 'POST', body }),
  ask: (question) => request('/ai/ask', { method: 'POST', body: { question }, timeout: 90000 }),
  tools: () => request('/ai/tools/list'),
  callTool: (question) => request('/ai/tools/call', { method: 'POST', body: { question } }),

  // ---- 积分 ----
  credit: (userId) => request(`/credits/${userId}`),
  ledger: (userId, page = 1, size = 20) => request(`/credits/${userId}/ledger?page=${page}&size=${size}`),
  appeal: (ledgerId, reason) => request('/credits/appeal', { method: 'POST', body: { ledger_id: ledgerId, reason } }),

  // ---- 管理端 ----
  dashboard: () => request('/admin/dashboard'),
  reviewQueue: () => request('/admin/review-queue'),
  decideReview: (id, body) => request(`/admin/review-queue/${id}/decide`, { method: 'POST', body }),
  adminOrders: (params = {}) => request('/admin/orders?' + qs(params)),
  adminOrder: (id) => request(`/admin/orders/${id}`),
  adminCancel: (id, reason) => request(`/admin/orders/${id}/cancel`, { method: 'POST', body: { reason } }),
  adminCloseStale: (days = 30) => request(`/admin/orders/close-stale?days=${days}`, { method: 'POST' }),
  staleCount: (days = 30) => request(`/admin/orders/stale-count?days=${days}`),
  officialTasks: () => request('/admin/official-tasks'),
  createOfficial: (body) => request('/admin/official-tasks', { method: 'POST', body }),

  riskRules: () => request('/admin/risk-rules'),
  createRiskRule: (body) => request('/admin/risk-rules', { method: 'POST', body }),
  updateRiskRule: (id, body) => request(`/admin/risk-rules/${id}`, { method: 'PUT', body }),
  deleteRiskRule: (id) => request(`/admin/risk-rules/${id}`, { method: 'DELETE' }),
  previewRiskRule: (body, limit = 50) => request(`/admin/risk-rules/preview?limit=${limit}`, { method: 'POST', body }),

  appeals: (params = {}) => request('/admin/appeals?' + qs(params)),
  decideAppeal: (ledgerId, body) => request(`/admin/appeals/${ledgerId}/decide`, { method: 'POST', body }),

  creditRules: () => request('/admin/credit-rules'),
  createCreditRule: (body) => request('/admin/credit-rules', { method: 'POST', body }),
  updateCreditRule: (id, body) => request(`/admin/credit-rules/${id}`, { method: 'PUT', body }),
  deleteCreditRule: (id) => request(`/admin/credit-rules/${id}`, { method: 'DELETE' }),
  creditLedger: (params = {}) => request('/admin/credit-ledger?' + qs(params)),

  users: (params = {}) => request('/admin/users?' + qs(params)),
  createUser: (body) => request('/admin/users', { method: 'POST', body }),
  editUser: (id, body) => request(`/admin/users/${id}`, { method: 'PUT', body }),

  auditLogs: (params = {}) => request('/admin/audit-logs?' + qs(params)),

  // ---- 系统配置 ----
  aiConfig: () => request('/system/ai-config'),
  saveAiConfig: (body) => request('/system/ai-config', { method: 'PUT', body }),
  testAi: (body = {}) => request('/system/ai-config/test', { method: 'POST', body, timeout: 90000 }),
  aiLogs: (limit = 50) => request(`/system/ai-logs?limit=${limit}`),
  matchWeights: () => request('/system/match-weights'),
  saveMatchWeights: (body) => request('/system/match-weights', { method: 'PUT', body }),

  publicConfig: () => request('/system/public-config'),
  saveBrand: (body) => request('/system/brand', { method: 'PUT', body }),

  // ---- 导出（fetch + blob，需带当前端 token） ----
  exportOrdersUrl: (params = {}) => '/api/v1/admin/export/orders.csv?' + qs(params),
  exportAuditUrl: (params = {}) => '/api/v1/admin/export/audit.csv?' + qs(params)
}

/** 带鉴权下载 CSV：拿到 blob 后触发浏览器保存，失败抛可读错误。 */
export async function downloadCsv(path, fallbackName = 'export.csv') {
  const resp = await fetch(path, { headers: { Authorization: 'Bearer ' + auth.token } })
  if (!resp.ok) {
    throw new Error('导出失败（HTTP ' + resp.status + '）')
  }
  const blob = await resp.blob()
  const disposition = resp.headers.get('Content-Disposition') || ''
  const matched = disposition.match(/filename="([^"]+)"/)
  const name = matched ? matched[1] : fallbackName
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = name
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  window.setTimeout(() => URL.revokeObjectURL(url), 4000)
}

function qs(params) {
  const usp = new URLSearchParams()
  Object.entries(params || {}).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== '') usp.set(k, v)
  })
  return usp.toString()
}

/** SSE 流式问答：返回 reader 供视图逐帧消费。 */
export async function askStream(question, handlers = {}) {
  const resp = await fetch('/api/v1/ai/ask/stream', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Authorization: 'Bearer ' + auth.token
    },
    body: JSON.stringify({ question })
  })
  if (!resp.ok || !resp.body) {
    throw new Error('流式接口不可用（HTTP ' + resp.status + '）')
  }
  const reader = resp.body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''
  let event = ''
  while (true) {
    const { done, value } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })
    let idx
    while ((idx = buffer.indexOf('\n\n')) >= 0) {
      const frame = buffer.slice(0, idx)
      buffer = buffer.slice(idx + 2)
      for (const line of frame.split('\n')) {
        if (line.startsWith('event:')) {
          event = line.slice(6).trim()
        } else if (line.startsWith('data:')) {
          const payload = line.slice(5).trim()
          if (!payload) continue
          let data
          try {
            data = JSON.parse(payload)
          } catch (e) {
            continue
          }
          if (handlers[event]) handlers[event](data)
        }
      }
    }
  }
}
