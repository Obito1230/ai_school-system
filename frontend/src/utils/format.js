export const STATUS_LABEL = {
  created: '已创建',
  ai_reviewing: 'AI 审核中',
  pending_manual_review: '待人工复核',
  blocked: '已拦截',
  published: '已发布',
  matching: '匹配中',
  accepted: '已接单',
  in_progress: '进行中',
  completed: '已完成',
  evaluated: '已评价',
  cancelled: '已取消'
}

export const EVENT_LABEL = {
  publish: '发布求助',
  accept: '接单互助',
  complete: '完成互助',
  rate: '获得评价',
  breach: '违约扣分',
  admin_adjust: '人工调整'
}

export const TASK_TYPES = ['学业答疑', '生活互助', '后勤服务', '代办跑腿', '设备维修', '搬运协助', '教室清扫', '讲座会务', '其他']
export const URGENCIES = ['低', '普通', '特急']

export function statusLabel(status) {
  return STATUS_LABEL[status] || status || '-'
}

export function formatTime(value) {
  if (!value) return '-'
  return String(value).replace('T', ' ').slice(0, 16)
}

/** 表格里用的紧凑时间：12-02 20:48，省出列宽给标题。 */
export function formatShort(value) {
  if (!value) return '-'
  const s = String(value).replace('T', ' ')
  return s.length >= 16 ? s.slice(5, 16) : s
}

/** 相对时间：刚刚 / 12 分钟前 / 3 小时前 / 2 天前，超过 7 天回落到日期。 */
export function timeAgo(value) {
  if (!value) return ''
  const t = new Date(String(value).replace('T', ' ').replace(/-/g, '/')).getTime()
  if (Number.isNaN(t)) return formatTime(value).slice(5, 16)
  const diff = Date.now() - t
  if (diff < 60 * 1000) return '刚刚'
  if (diff < 60 * 60 * 1000) return Math.floor(diff / 60000) + ' 分钟前'
  if (diff < 24 * 60 * 60 * 1000) return Math.floor(diff / 3600000) + ' 小时前'
  if (diff < 7 * 24 * 60 * 60 * 1000) return Math.floor(diff / 86400000) + ' 天前'
  const d = new Date(t)
  return d.getMonth() + 1 + '月' + d.getDate() + '日'
}


export function urgencyClass(urgency) {
  if (urgency === '特急') return 'is-high'
  if (urgency === '低') return 'is-low'
  return 'is-mid'
}

export function riskClass(level) {
  return level === 'L3' ? 'risk-l3' : level === 'L2' ? 'risk-l2' : 'risk-l1'
}

export function stars(score) {
  const n = Number(score) || 0
  return '★'.repeat(n) + '☆'.repeat(Math.max(0, 5 - n))
}

export function pct(value, digits = 0) {
  const n = Number(value) || 0
  return (n * 100).toFixed(digits) + '%'
}

/** 适老端用语：避免 L1/L2/L3、pending_manual_review 这类技术词。 */
const ELDER_STATUS = {
  created: '已提交',
  ai_reviewing: '学校审核中',
  pending_manual_review: '学校复核中',
  blocked: '需线下办理',
  published: '等人接单',
  matching: '正在找同学',
  accepted: '学生已接单',
  in_progress: '学生处理中',
  completed: '已完成',
  evaluated: '已评价',
  cancelled: '已取消'
}
export function elderStatus(status) {
  return ELDER_STATUS[status] || status || '-'
}

export function elderUrgency(urgency) {
  if (urgency === '特急') return '马上'
  if (urgency === '低') return '这两天'
  return '今天内'
}
